package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.LaserBulletType;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;

/**
 * 12/2(8) 瞬时激光（开火点→目标，一击命中）的自绘版。
 *
 * 原版 LaserBulletType.draw()（_re_tf/mindustry/entities/bullet/LaserBulletType.java L101-123）有三处不受数据控制：
 *   1. L107 进 colors 循环之前先 `Lines.lineAngle(b.x, b.y, b.rotation(), baseLen)` ——
 *      用的是「上一次绘制残留的 Draw 颜色 + 残留线宽」，没有任何字段能设，常常是一笔白色。
 *   2. L108 循环里 `Draw.color(color)` 直接用 colors[i]（本类保留），但没有任何亮度/脉动控制。
 *   3. L122 光晕写死 `this.colors[0]`、`width * 1.4f`、`0.6f` —— 颜色/强度都改不动；
 *      而 BulletType.lightColor 的默认值 Pal.powerLight 本身也偏白，所以内芯再改也看不出来。
 *
 * 本类把 draw 整段写成自己的：去掉 L107 那笔残留线；光晕改用本类的 lightColor
 * （没显式设过 = 跟随内芯 colors[last]）/ lightOpacity / width*1.4，且可整体关闭。
 * 形状参数仍沿用父类：length / width / lengthFalloff / sideWidth / sideLength / sideAngle。
 * 撞判伤完全不变（不覆写 collideLine / applyDamage）。
 */
public class CoreLaserShotBulletType extends LaserBulletType {
   /** 亮度脉动幅度（0 = 完全不脉动）。 */
   public float pulseAmount = 0.0F;
   /** 脉动频率。 */
   public float pulseSpeed = 1.0F;
   /** 是否绘制光晕。 */
   public boolean glow = true;
   /** 光晕层数（自绘渐变，画在光束底下，不走引擎光照缓冲）。 */
   public int glowLayers = 8;
   /** 光晕向外扩的宽度（世界单位，单边）。LaserBulletType 本身没有这个字段，这里补一个同名参数给面板用。 */
   public float lightStroke = 30.0F;

   // ────────────────────────── 12/4 柔光（把持续射线的柔光设置搬到射线上） ──────────────────────────
   /**
    * 「是否应用柔光」开关。
    *   false（默认，老内容不变）= 下面 draw 里那套像素画风：硬边分层 + 叉刺 + 枪口圆；
    *   true = 整条光束改由持续射线那套渲染器画（分层柔和、逐层渗光、渐变色、两端端帽），
    *          也就是「以持续光束形式渲染」。字段写在 JSON 里是 softGlow。
    */
   public boolean softGlow = false;
   /** 柔光形式的渐变色标串（格式同持续射线 innerGradient：变色半径,比例相对位置,终点色,加速度;...）。 */
   public String innerGradient = "";
   /** 柔光形式的逐层「光芒散布」开关（"1,1,0"，第 i 位对应 colors[i]；空 = 每层都发）。 */
   public String colorGlow = "";
   /** 柔光形式的逐层「受渐变色控制」开关（"1,1,0"；空 = 每层都受控）。 */
   public String colorGrad = "";
   /** 柔光形式的层宽比：第 i 层线宽 = width × lerp(strokeFrom, strokeTo, i/(n-1))（与持续射线同口径）。 */
   public float strokeFrom = 2.0F;
   public float strokeTo = 0.5F;
   /** 柔光形式的末端尖三角长度 / 起始端半椭圆长度 / 尖端逐层缩放（与持续射线同口径）。 */
   public float frontLength = 35.0F;
   public float backLength = 7.0F;
   public float pointyScaling = 0.75F;
   /** 12/4 渲染强度（0~2，1 = 原样）：只控制外侧散光浓度，勾了柔光时直接转发给持续射线渲染器，与持续射线同一个键。 */
   public float renderIntensity = 1.0F;

   /** 柔光路径的渗光/渐变平滑步数：写死 96 = 持续射线的默认值（像素画风那一套仍按 glowLayers）。 */
   private static final int SOFT_GLOW_LAYERS = 96;

   /**
    * 柔光渲染器：勾了「是否应用柔光」就把整段绘制交给它 —— 与持续射线是同一个类、同一份 draw，
    * 所以「勾柔光后进图看到的」就是持续射线进图后的同一张画面，不存在两套代码画歪。
    * 唯一覆写：淡出系数取子弹自己的 b.fout()（瞬时子弹没有持续光柱那套 fadeTime 语义，
    * 直接用父类的换算会在 life 末段除出 0/0，整根光柱直接不显示）。
    */
   private final GradientLaserBulletType softRenderer = unregisterSoftRenderer(new GradientLaserBulletType() {
      @Override
      protected float fadeOut(Bullet b) {
         return b.fout();
      }
   });

   /**
    * 摘掉画笔的内容登记：Content 构造器（_re_tf/mindustry/ctype/Content.java L22-25）会自动把 new 出来的对象
    * append 进 bullet 内容表（Vars.content.handleContent），而这个渲染器只是一支「借来的画笔」、不是真正的子弹，
    * 留在表里等于往 Vars.content.bullets() 里塞一条无名子弹内容（还会被 ContentLoader 当内容跑 init/load）。
    * 只弹掉刚 append 的那一个（peek 校验），不动别的表项、也不影响 id 分配。
    */
   private static GradientLaserBulletType unregisterSoftRenderer(GradientLaserBulletType var0) {
      try {
         Seq<BulletType> var1 = Vars.content.bullets();
         if (var1.size > 0 && var1.peek() == var0) {
            var1.pop();
         }
      } catch (Throwable var2) {
      }
      return var0;
   }

   @Override
   public void draw(Bullet var1) {
      if (this.softGlow) {
         this.drawSoftGlow(var1);
         return;
      }
      float var2 = var1.fdata * Mathf.curve(var1.fin(), 0.0F, 0.2F);
      float var3 = this.width;
      float var4 = 1.0F;
      int var5 = this.colors == null ? 0 : this.colors.length;

      // 12/2(9)：先铺渐变光晕（自绘、可控），再画光束本体
      if (this.glow && var5 > 0) {
         Color var9 = this.lightColor;
         if (var9 == Pal.powerLight && this.colors[var5 - 1] != null) {
            var9 = this.colors[var5 - 1];
         }
         // 12/4(2) 尖端外延三角：光晕在光束末端再收一个三角（顶点伸到 len + 本层线宽×2 + width/2），
         //   不再在末端切一刀方边 —— 与预览 drawLaserShotPreview 的 gTip 同一口径（1 格 = 8 单位）。
         float varTip = this.width * this.lengthFalloff * var1.fout() * 2.0F + this.width / 2.0F;
         BeamGlow.draw(
            var1.x, var1.y, var1.rotation(), var2, this.width * this.lengthFalloff * var1.fout(),
            this.glowLayers, this.lightStroke, this.lightOpacity, var9, varTip
         );
      }

      for (int var6 = 0; var6 < var5; var6++) {
         Color var7 = Tmp.c1.set(this.colors[var6]);
         if (this.pulseAmount > 1.0E-4F) {
            var7.mul(1.0F + Mathf.absin(Time.time, this.pulseSpeed <= 0.0F ? 1.0F : this.pulseSpeed, this.pulseAmount));
         }
         Draw.color(var7);
         Lines.stroke((var3 *= this.lengthFalloff) * var1.fout());
         Lines.lineAngle(var1.x, var1.y, var1.rotation(), var2, false);
         Tmp.v1.trns(var1.rotation(), var2);
         Drawf.tri(var1.x + Tmp.v1.x, var1.y + Tmp.v1.y, Lines.getStroke(), var3 * 2.0F + this.width / 2.0F, var1.rotation());
         Fill.circle(var1.x, var1.y, var3 * var1.fout());
         for (int var8 : Mathf.signs) {
            Drawf.tri(var1.x, var1.y, this.sideWidth * var1.fout() * var3, this.sideLength * var4, var1.rotation() + this.sideAngle * (float)var8);
         }
         var4 *= this.lengthFalloff;
      }

      Draw.reset();
   }

   /**
    * 12/4 柔光绘制：把本条光束的参数灌进持续射线那套渲染器再画一遍。
    *
    * 口径（与面板预览 drawContinuousBeamPreview 逐项对齐，预览=游玩同源）：
    *   · 长度 length、线宽 width、层色 colors、两端端帽 frontLength / backLength / pointyScaling、
    *     层宽比 strokeFrom / strokeTo、渐变色 innerGradient、逐层开关 colorGlow / colorGrad、光晕 lightStroke / lightOpacity；
    *   · 可见长度仍按瞬时版本的老口径 = 命中长度 b.fdata × 前 20% 的生长曲线（刚出膛那两三帧从枪口长出去）；
    *   · 线宽照旧随 b.fout() 收细（和像素画风、和持续射线的淡出同一手感）。
    *     渲染器内部还会把长度再乘一次 fout，所以这里先除回去，让「收细」只发生在线宽上、光柱不跟着往回缩；
    *     端帽长度也一起乘 fout，末段才不会被单独留下来一根越缩越细的尖三角。
    */
   private void drawSoftGlow(Bullet var1) {
      float var2 = var1.fdata * Mathf.curve(var1.fin(), 0.0F, 0.2F);
      float var3 = Math.max(var1.fout(), 0.02F);
      GradientLaserBulletType var4 = this.softRenderer;
      var4.length = Math.max(0.01F, var2 / var3);
      var4.width = this.width;
      var4.colors = this.colors;
      var4.strokeFrom = this.strokeFrom;
      var4.strokeTo = this.strokeTo;
      // 端帽不能比光束本身还长：刚出膛那一两帧长度只有几个单位，否则会先顶出一枚比光柱还长的尖三角
      var4.frontLength = Math.min(this.frontLength * var3, var4.length * 0.45F);
      var4.backLength = Math.min(this.backLength * var3, var4.length * 0.2F);
      var4.pointyScaling = this.pointyScaling;
      var4.renderIntensity = this.renderIntensity;
      // 12/5 本体外沿的「随柔光透明」只属于持续光束：瞬时射线借这套渲染器绘制时关掉，
      //   保持它原来的实边外观 —— 不因为共享渲染器被顺带改掉。
      var4.fadeWithGlow = false;
      // 12/4：射击动态渲染强度只属于持续光束（面板开关也只在持续光束类上出现）。
      //   瞬时射线借这套渲染器绘制时显式关掉，保持它原来的静态外观 —— 不因为共享渲染器被顺带改掉。
      var4.shootDynIntensity = false;
      var4.innerGradient = this.innerGradient;
      var4.colorGlow = this.colorGlow;
      var4.colorGrad = this.colorGrad;
      var4.glowLayers = SOFT_GLOW_LAYERS;
      var4.lightStroke = this.lightStroke;
      var4.lightOpacity = this.lightOpacity;
      var4.laserAbsorb = this.laserAbsorb;
      var4.pierceCap = this.pierceCap;
      var4.draw(var1);
      // 12/4(3) 柔光渲染器只画光柱本体（两端是 frontLength / backLength 的尖帽与弧帽），
      //   射线本体那两个「起始端记号」——枪口圆 + 上下叉刺——它不画，于是勾柔光后就消失了。
      //   这里补回来，叠在本体之上（与像素画风同一层次：圆和叉刺盖住光束根部）。
      this.drawMuzzleCap(var1);
   }

   /**
    * 12/4(3) 起始端端帽：枪口圆 + 上下叉刺（只在柔光路径单独调用，像素画风那条 draw() 里已有同款两笔）。
    *
    * 口径（与预览 drawShotMuzzleCap 逐项一致，预览=游玩）：
    *   · 内圈半径 = 本层线宽的一半 —— 柔光本体的层宽是 width×lerp(strokeFrom, strokeTo, i/(n−1))，
    *     圆就贴在这条外沿上，光束越粗圆越大；
    *   · 叉刺根部宽 = sideWidth × 本层线宽，长度 = sideLength × lengthFalloff^i（sideLength 是绝对长度，不随粗细放大）；
    *   · 颜色/脉动与同层本体一致。
    */
   private void drawMuzzleCap(Bullet var1) {
      int var2 = this.colors == null ? 0 : this.colors.length;
      if (var2 <= 0 || var1.fout() <= 0.01F) {
         return;
      }

      for (int var3 = 0; var3 < var2; var3++) {
         float var4 = var2 <= 1 ? this.strokeFrom : Mathf.lerp(this.strokeFrom, this.strokeTo, (float)var3 / (float)(var2 - 1));
         float var5 = this.width * var4 * var1.fout();
         Color var6 = Tmp.c1.set(this.colors[var3]);
         if (this.pulseAmount > 1.0E-4F) {
            var6.mul(1.0F + Mathf.absin(Time.time, this.pulseSpeed <= 0.0F ? 1.0F : this.pulseSpeed, this.pulseAmount));
         }
         Draw.color(var6);
         Fill.circle(var1.x, var1.y, var5 * 0.5F);
         if (this.sideLength > 0.0F && this.sideWidth > 0.0F) {
            // 12/4(4) 用户要求「上下两侧三角太矮，再增高一倍」：叉刺长度 ×2（宽不变），与预览同口径
            float var7 = this.sideLength * 2.0F * Mathf.pow(this.lengthFalloff, (float)var3);
            for (int var8 : Mathf.signs) {
               Drawf.tri(var1.x, var1.y, this.sideWidth * var5, var7, var1.rotation() + this.sideAngle * (float)var8);
            }
         }
      }

      Draw.reset();
   }

   @Override
   public void drawLight(Bullet var1) {
   }
}
