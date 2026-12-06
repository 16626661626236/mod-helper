package newtest;

import arc.Core;
import arc.Events;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.GL20;
import arc.graphics.Gl;
import arc.graphics.g2d.Draw;
import arc.graphics.gl.FrameBuffer;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.Tmp;
import mindustry.game.EventType;
import mindustry.graphics.Shaders;

/**
 * 12/5(13) 光束光渲染的独立层（碰撞箱与光渲染彻底分离的那一半）。
 *
 * 【为什么要有这一层】
 * 光束由两件互不相干的东西组成：
 *   ① 碰撞箱：width / pierceCap / laserAbsorb … 只管打到谁、打多宽（见 WidthLaserBulletType.applyDamage）；
 *   ② 光渲染：只管看起来怎样（本条 + BeamTextureGlow）。
 * 以前 ② 是直接画进主帧的，于是它必须服从主帧当下的混合状态与 z 排序，还要吃 bloom 的
 * 二值门限（r+g+b>1.5）+ rgb/max 归一化 ⇒ 边缘被洗出一条浅色带。这是"光渲染不能自主"的根。
 *
 * 【现在怎么跑】
 * 绘制阶段只收集参数（位置 / 朝向 / 半宽 / 颜色 / 浓度），一个像素都不写。
 * 世界绘制全部结束（Trigger.postDraw）后，在**私有离屏缓冲**里整层画出来，只做两件事：
 *   · 层内用 alpha 混合（dst = src·a + dst·(1−a)）：从清空的层里画起，FBO 的 rgb 就是
 *     "预乘了 alpha 的颜色" ⇒ 贴图带的柔光梯度原样保留；同一像素多画几次只收敛到最亮那条，
 *     不会加法叠白。（早期这里用叠0 覆盖写，连 alpha 一起覆写，把柔光抹成了实心块 —— 已修，见 LAYER 注释。）
 *   · 最后整层一次性加法贴回屏幕 ⇒ 底下地形/方块原色都在，只是被这层色光提亮。
 * 合成发生在 bloom 之后，所以这一层不经过 alpha_threshold / alpha_bloom，
 * 浅色硬边那条路彻底不经过，而不是压住。
 *
 * 与引擎 Lights / LumLight 的关系：同一套 begin→画→end→blit 的顶层调用方式，
 * FrameBuffer.begin()/end() 内部各自 Draw.flush()，所以不会在批次 flush 循环里递归。
 */
public final class BeamGlowLayer {

   /**
    * 层内：alpha 混合（dst = src*a + dst*(1−a)，alpha 同样走 ONE / ONE_MINUS_SRC_ALPHA）。
    *
    * 12/5(14) 修正：这里原来是叠0（ONE/ZERO）——dst 直接取源色。叠0 连 alpha 一起覆写，
    * 而贴图带是一条 alpha 从 1 渐到 0 的软边贴图，后画的 quad（含它外侧 alpha≈0 的像素）
    * 会把先画好的柔光整片覆写成"满色 + alpha 0"，于是柔光被抹平，只剩一块实心大矩形。
    * alpha 混合是凸组合：从清空的层里画起，FBO 的 rgb 自然等于"预乘了 alpha 的颜色"，
    * 柔光梯度原样保留，同一像素多画几次也只会收敛到最亮那条，不会加法叠白。
    *
    * 12/5(17) 这一条就是「原版强制叠加 RGB 影响为零」的那一环：一条光束每次只投一个颜色、
    * 每像素只收敛一次，绝不做 rgb 累加 ⇒ 纯色光束进图还是同一个纯色。所以带上的顶点色
    * 必须整条一致（不要按横截面染色），否则等于把混色又搬回来了。
    */
   private static final Blending LAYER = new Blending(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA,
      GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
   /** 合成：整层加法贴上（加法 = 打光，不吞底下原色）。 */
   private static final Blending ADD = new Blending(GL20.GL_ONE, GL20.GL_ONE);
   /** GL 混合方程常量（与引擎 LightRenderer 同一组，十进制：32774 = FUNC_ADD）。 */
   private static final int BLEND_ADD = 32774;
   /** 离屏缩放：1 = 全分辨率（光束边缘要清楚，不做 1/2 或 1/4 降采样）。 */
   private static final int BUFFER_SCALE = 1;

   private static final Seq<Glow> items = new Seq<>(Glow.class);
   private static FrameBuffer buffer;
   private static int count;
   /** 合成一旦失败（驱动/着色器不支持），本局不再重试，只是少这一层光。 */
   private static boolean failed;

   static {
      Events.run(EventType.Trigger.postDraw, BeamGlowLayer::flush);
   }

   private BeamGlowLayer() {
   }

   /** 一条待画的光带。只存参数，不存任何引用对象；颜色整条唯一。 */
   private static class Glow {
      float x, y, x2, y2, backLen, tipLen, halfWidth, r, g, b, a;
      /** 12/5(20) 渐变带的横截面采样表（每点 RAMP_STRIDE 个 float）；rampN < 3 = 走单色。 */
      float[] ramp;
      int rampN;
      /** 渐变带的底色：渐变段以外（渗光区、缩小轮廓外）用它画。 */
      float br, bg, bb;
   }

   /**
    * 收集一条光带。绘制阶段调用，只记录，不出像素。
    *
    * 12/5(15) 新增 backLen（起始端圆头沿轴向的长度）：以前起点圆头是按 halfWidth 往后伸，
    * 端帽长度跟着光晕宽度跑；现在与面板预览同一口径 —— 本体带 backLength、光晕带 backLength + 渗距。
    */
   public static void add(float x, float y, float x2, float y2, float backLen, float tipLen, float halfWidth,
      Color tint, float alpha) {
      if (failed || halfWidth <= 0.001F || alpha <= 0.001F) {
         return;
      }
      Glow gl;
      if (count < items.size) {
         gl = items.get(count);
      } else {
         gl = new Glow();
         items.add(gl);
      }
      gl.x = x;
      gl.y = y;
      gl.x2 = x2;
      gl.y2 = y2;
      gl.backLen = backLen;
      gl.tipLen = tipLen;
      gl.halfWidth = halfWidth;
      gl.r = tint.r;
      gl.g = tint.g;
      gl.b = tint.b;
      gl.a = alpha;
      gl.rampN = 0;                                   // 单色：清掉上一帧可能留下的渐变采样
      count++;
   }

   /**
    * 12/5(20) 收集一条**带渐变**的光带：几何与 {@link #add} 完全相同，只是带上横截面采样表与底色。
    *
    * 采样表在这里**拷进本项自己的缓冲**：一个 BulletType 只有一份参数数组，
    * 同屏多发子弹同帧提交时会互相覆盖，必须各自留一份（缓冲按需增长，长期复用，不每帧分配）。
    *
    * 渐变只体现在顶点色上：分片互不重叠 ⇒ 每像素仍只被画一次，层内混合、浓度剖面、
    * 整层加法合成与单色带一模一样，不新增任何混合状态。
    * 底色 base 只用于「渐变范围以外」那些顶点（渗光区 / 缩小轮廓之外），一像素都不重叠。
    */
   public static void addRamp(float x, float y, float x2, float y2, float backLen, float tipLen, float halfWidth,
      float[] ramp, int n, Color base, float alpha) {
      if (failed || halfWidth <= 0.001F || alpha <= 0.001F || ramp == null || n < 3
         || ramp.length < n * BeamTextureGlow.RAMP_STRIDE) {
         return;
      }
      add(x, y, x2, y2, backLen, tipLen, halfWidth, Color.white, alpha);
      if (count == 0) {
         return;                                      // add 被拒（理论上不会走到这）
      }
      Glow gl = items.get(count - 1);
      int need = n * BeamTextureGlow.RAMP_STRIDE;
      if (gl.ramp == null || gl.ramp.length < need) {
         gl.ramp = new float[need];
      }
      System.arraycopy(ramp, 0, gl.ramp, 0, need);
      gl.rampN = n;
      gl.br = base.r;
      gl.bg = base.g;
      gl.bb = base.b;
   }

   /** 本帧是否有东西要合成（供测试与调试查询）。 */
   public static int pending() {
      return count;
   }

   private static void flush() {
      if (count == 0) {
         return;
      }
      if (failed) {
         count = 0;
         return;
      }
      try {
         int w = Math.max(2, Core.graphics.getWidth() / BUFFER_SCALE);
         int h = Math.max(2, Core.graphics.getHeight() / BUFFER_SCALE);
         if (buffer == null) {
            buffer = new FrameBuffer();
         }
         buffer.resize(w, h);

         Draw.color();
         buffer.begin(Color.clear);
         try {
            Gl.blendEquationSeparate(BLEND_ADD, BLEND_ADD);
            // 层内 alpha 混合（不是叠0：叠0 会把软边贴图的 alpha 一起覆写，柔光被抹平）
            LAYER.apply();
            Draw.blend(LAYER);
            for (int i = 0; i < count; i++) {
               Glow gl = items.get(i);
               if (gl.rampN >= 3 && gl.ramp != null) {
                  // 12/5(20) 渐变带：颜色全在顶点里（横截面分片），仍是同一条带、同一次提交
                  Tmp.c1.set(gl.br, gl.bg, gl.bb, 1.0F);
                  BeamTextureGlow.drawRamp(gl.x, gl.y, gl.x2, gl.y2, gl.backLen, gl.tipLen, gl.halfWidth,
                     gl.ramp, gl.rampN, Tmp.c1, gl.a);
               } else {
                  Tmp.c1.set(gl.r, gl.g, gl.b, 1.0F);
                  BeamTextureGlow.draw(gl.x, gl.y, gl.x2, gl.y2, gl.backLen, gl.tipLen, gl.halfWidth, Tmp.c1, gl.a);
               }
            }
            Draw.reset();
         } finally {
            buffer.end();
         }

         if (Shaders.screenspace == null) {
            count = 0;
            return;
         }
         ADD.apply();
         buffer.blit(Shaders.screenspace);
         Blending.normal.apply();
         Draw.blend(Blending.normal);
      } catch (Throwable t) {
         failed = true;
         Log.err("[166test] 光束光渲染层合成失败，本局改用无此层：@", t.toString());
      } finally {
         count = 0;
      }
   }
}
