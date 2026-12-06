package newtest;

import arc.Core;
import arc.Events;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.Gl;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.gl.FrameBuffer;
import arc.math.geom.Rect;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.graphics.Shaders;
import mindustry.type.Liquid;
import mindustry.world.Block;

/**
 * 液体自定义光照（11/29 十一改定稿：照亮 = 显现原本的颜色，颜色透明度 = 额外加的那点颜色）。
 *
 * 【照亮交给引擎光照缓冲，不自己涂色】
 * 引擎 light.frag：out.rgb = mix(ambient, 光色, a)、out.a = ambient.a - a，再按 out.a 盖到世界上 ——
 * 没光的地方世界被一层近不透明的 ambient 暗色盖住；灯心 a→1 时 out.a→0，世界的[原本颜色]完整露出来。
 * 这才是"照亮"：不是把地皮涂成液体色，而是把压暗的幕布扎个洞。所以照亮这一半交给引擎：
 *   每帧 Trigger.preDraw 里 Vars.renderer.lights.add(方块, 半径 = 亮度×8 世界单位,
 *                                             颜色 = rules.ambientLight（中性，不加色相）, 强度 = 功率)。
 * 曲线、1/4 分辨率、合成公式都是原版那一套，观感与引擎灯一致；alpha 通道是 FUNC_MAX，
 * 所以同一处叠多少块 alpha 都只到 1 —— 照亮不叠加。
 *
 * 【额外颜色单独一层（引擎缓冲做不到）】
 * 引擎缓冲的 RGB 是相加的，密集管道会把 RGB 一路加满（叠白）；光色进缓冲时又被乘一次 alpha，
 * 单像素色相最多只占 ~15%。所以"这束光额外的颜色"单独画：Trigger.postDraw 把所有灯画进离屏缓冲，
 * RGB 用 GL_MAX（逐像素取最亮，不做加法 ⇒ 叠多少块都不会更浓），再整层[加法]贴到屏幕上。
 * 加法就是打光：底下地形/方块自己的颜色仍然在，只是被这层色光提亮。
 *
 * 【现在只有两个参数】（用户 11/29 定稿）
 *  - 亮度 lightMul（0..1 存盘 = 16 格刻度，可大于 1）：就是这盏灯照亮多远、照亮多强。
 *    照亮半径 R = 亮度 × 16 格（不封顶）；照亮强度（引擎的 light opacity）= min(亮度, 1)。
 *  - 颜色透明度 lightAlpha（0..1，UI 0~100%，默认 50%）：数值越大越透明 —— 只控制这束光[额外加]的颜色量
 *    k = 1 − 颜色透明度，与照亮强度 / 亮度 / 半径 / 衰减曲线完全无关（11/29 十改、十一改定稿）：
 *      0% = 满色加成；100% = 一点颜色都不加，只剩纯照亮（世界原色）。
 *  颜色浓度 lightChroma 固定 1（= 纯颜色，色相不动、饱和到顶），UI 已隐藏，只留给旧 json 兼容。
 *  衰减三项 lightStart/lightSpeed/lightAccel 已并入亮度：字段仍被解析（旧 json 不会报错），但不再参与绘制。
 *
 * 【原版光晕必须关掉】
 * Building.drawLiquidLight 写死 radius = block.size*30 世界单位（1×1 = 3.75 格）、贴图固定 circle-shadow，
 * 只有 alpha 可调 —— 半径按参数改不了。所以 LumLiquid.init() 把 lightColor.a 置 0 让那条写死的灯闭嘴，
 * 照亮改由本类按亮度自己喂进同一个光照缓冲（同一条合成公式，只是半径是我们算的）。
 *
 * 适用范围：所有装了该液体的方块（管道 / 桥 / 泵 / 储液器 / 工厂 / 发射台 …），不依赖方块类是否重写
 * drawLiquidLight —— 每帧 preDraw 喂照亮、postDraw 加颜色。原版液体不是 LumLiquid，一条都不发，行为零变化。
 */
public final class LumLight {
   /** 亮度 1.0 对应的照亮半径（格）。只是存盘刻度，不是上限：lightMul 可以大于 1。 */
   public static final float MAX_TILES = 16f;
   /** 亮度输入的实际保护上限（格）：防手滑输入天文数字把贴图/坐标算炸，远大于任何地图尺寸。 */
   public static final float HARD_MAX_TILES = 1000f;
   /** 纯色层在世界绘制全部结束之后整层合成（管它 z，都在场景之上；见 drawAll 的说明）。 */
   private static final float OVERLAY_Z = 141f;
   /** 预烘贴图边长：纯色层是屏幕分辨率，128 足够平滑。 */
   private static final int TEX = 128;
   /** 纯色平台阈值：调色程度 ≥ 此值的像素直接抬满到 1（核心区等于光色）。 */
   public static final float SOLID = 0.9f;
   /** 离屏缓冲缩放：1/2 屏，比原版光缓冲（1/4）细一档，方块那圈洞不会被糊掉。 */
   private static final int BUFFER_SCALE = 2;

   /** GL 混合方程常量（与原版 LightRenderer 同一组，原版直接写十进制：32774 = FUNC_ADD、32776 = MAX）。 */
   private static final int BLEND_ADD = 32774, BLEND_MAX = 32776;
   /** 额外颜色层：贴图按 alpha 预乘、整层加法贴上去（加法 = 打光，不吞掉底下的原色）。 */
   private static final Blending ADD = new Blending(1, 1);

   private static final ObjectMap<Liquid, Entry[]> cache = new ObjectMap<>();
   private static final Rect view = new Rect();
   private static final Seq<Light> lights = new Seq<>(Light.class);
   /** 被替换下来的旧贴图：延到下一帧的收集之前再 dispose，避免本帧已收集的灯引用到已销毁的贴图。 */
   private static final Seq<Texture> trash = new Seq<>(Texture.class);
   private static int count;
   private static FrameBuffer buffer;
   /** 离屏合成一旦失败（驱动不支持 GL_MAX / 着色器缺失），本局不再重试，只少一层光。 */
   private static boolean failed;

   static {
      // 照亮：必须在 preDraw —— 引擎的 LightRenderer.draw() 在 z=140 由 Draw.draw 排队执行，
      // 它的 lights 列表在那一帧结束时才 clear()，所以在 preDraw 往里塞，这一帧的合成就能带上我们。
      Events.run(EventType.Trigger.preDraw, LumLight::shed);
      // 额外颜色：世界绘制全部结束后整层加法贴上（此时 begin/end/blit 都是顶层调用，不会在 batch 的 flush 里递归）。
      Events.run(EventType.Trigger.postDraw, LumLight::drawAll);
   }

   private LumLight() {}

   /** 一帧里的一条灯（位置/直径/贴图），收集阶段填，绘制阶段用。 */
   private static class Light {
      float x, y, dia;
      TextureRegion reg;
   }

   /** 一盏灯的预烘贴图：参数变了就重烘。 */
   private static class Entry {
      float radius, cr, cg, cb, alpha;
      Texture tex;
      TextureRegion region;
   }

   /** 灯的功率（颜色深浅）：0 = 纯黑不发光，1 = 最亮；超过 1 只加半径，颜色不再变亮。 */
   public static float power(LumLiquid l) {
      return l.lightMul > 1f ? 1f : (l.lightMul > 0f ? l.lightMul : 0f);
   }

   /** 照亮半径（格）：亮度 1.0 ⇒ 16 格，2.0 ⇒ 32 格，0 ⇒ 不发光（不封顶）。 */
   public static float tiles(LumLiquid l) {
      float t = l.lightMul > 0f ? l.lightMul : 0f;
      t *= MAX_TILES;
      return t > HARD_MAX_TILES ? HARD_MAX_TILES : t;
   }

   /** 实际绘制半径（格）：与 tiles 一致。 */
   public static float drawTiles(LumLiquid l) {
      return tiles(l);
   }

   /** 颜色量 = 1 − 颜色透明度（lightAlpha 越大越透明）：0 = 一点颜色都不加，1 = 满色加成。
    *  只决定"额外颜色"这一层的浓淡，不参与照亮 ⇒ 与照亮强度、亮度、半径完全无关。 */
   public static float opacity(LumLiquid l) {
      float t = l.lightAlpha;
      if (Float.isNaN(t)) return 1f;
      return 1f - Math.min(1f, Math.max(0f, t));
   }

   /** 这个方块这一束光的半径（格）：与方块尺寸无关，只由亮度决定。 */
   public static float radiusTiles(LumLiquid l, int blockSize) {
      return tiles(l);
   }

   /**
    * 调色：浓度把主体色推到"纯颜色"（色相不动、最亮通道不变）；
    * 亮度是"从无光时的黑到有光时的颜色"的程度 —— 直接把纯颜色按亮度整体乘上去：
    * 0 = 纯黑（不发光），1 = 该纯颜色满色，中间就是变暗的同一种颜色（不做加白）。
    */
   public static void grade(Color out, float r, float g, float b, float lightMul, float lightChroma) {
      float w = Math.min(Math.max(lightMul, 0f), 1f);
      float c = Math.min(Math.max(lightChroma, 0f), 1f);
      float rr = r, gg = g, bb = b;
      float mx = Math.max(r, Math.max(g, b));
      float mn = Math.min(r, Math.min(g, b));
      float span = mx - mn;
      if (mx > 1e-4f && span > 1e-5f) {
         // 往纯色：色相不动（最亮通道保持 mx），饱和度 s0 → s0 + (1-s0)·c，c=1 时到纯颜色
         float s0 = span / mx;
         float s = s0 + (1f - s0) * c;
         float base = mx * (1f - s), gain = mx * s / span;
         rr = base + (r - mn) * gain;
         gg = base + (g - mn) * gain;
         bb = base + (b - mn) * gain;
      }
      // 亮度：黑 → 该颜色，按比例变暗/变亮
      out.set(rr * w, gg * w, bb * w, out.a);
   }

   /** 调色程度 a(d)（0..1）：d 与 R 均为格。用原版灯那一族的曲线 (1-r²)^1.4（实测 0.5R→0.67、0.625R→0.50、0.75R→0.31）。 */
   public static float envelope(LumLiquid l, float d, float R) {
      if (R <= 1e-5f) return 0f;
      float r = d / R;
      if (r >= 1f) return 0f;
      float b = 1f - r * r;
      return (float) Math.pow(b, 1.4f);
   }

   /**
    * 纯色层在距离 d（格）处的 alpha：衰减曲线 + 平顶（纯色）+ "方块本体不打色"的洞。
    * d ≤ 方块半宽 ⇒ 0；方块半宽 → 再 0.125 格渐入到纯色。
    * 曲线值 ≥ SOLID 一律为 1（核心区是纯光色像素）；以下按 a/SOLID 接续，削顶处连续。
    */
   public static float sample(LumLiquid l, float d, float R, int blockSize) {
      float a = envelope(l, d, R);
      if (a <= 0f) return 0f;
      a = a >= SOLID ? 1f : a / SOLID;
      float hole = Math.max(1, blockSize) * 0.5f;
      return a * Math.min(1f, Math.max(0f, (d - hole) / 0.125f));
   }

   /**
    * 照亮（每帧 preDraw 跑）：把每盏灯按「半径 = 亮度 × 8 世界单位、颜色 = rules.ambientLight（中性）、
    * 强度 = 功率（min(亮度,1)）」喂进引擎光照缓冲。引擎 light.frag 会把压暗的幕布扎洞、露出世界原本的颜色；
    * 缓冲 alpha 是 FUNC_MAX，所以同一处叠多少块都不会更亮（照亮不叠加）。
    */
   public static void shed() {
      if (Vars.state == null || Vars.renderer == null || !Vars.enableLight) return;
      if (!Vars.renderer.lights.enabled()) return;
      Color amb = Vars.state.rules.ambientLight;
      Groups.build.each(b -> shedOne(b, amb));
   }

   private static void shedOne(Building b, Color amb) {
      if (b == null) return;
      Block block = b.block;
      if (block == null || !block.hasLiquids || !block.drawLiquidLight) return;

      Liquid liq = block.lightLiquid != null ? block.lightLiquid : b.liquids.current();
      if (!(liq instanceof LumLiquid)) return;
      if (b.liquids.get(liq) < 0.01f) return;

      LumLiquid l = (LumLiquid) liq;
      float R = tiles(l);
      if (R <= 1e-3f) return;
      float p = power(l);
      if (p <= 0.01f) return;

      Vars.renderer.lights.add(b.x, b.y, R * Vars.tilesize, amb, p);
   }

   /**
    * 额外颜色（每帧 postDraw 跑）：收集所有装着 LumLiquid 的方块，整层离屏合成后一次性加法贴到屏幕上。
    * 挂在 Trigger.postDraw（Renderer.draw 末尾、世界几何已 Draw.flush() 完），
    * 所以这里的 buffer.begin() / end() / blit 都是顶层调用，不会在 batch 的 flush 循环里递归。
    */
   public static void drawAll() {
      if (failed) return;
      if (Vars.state == null || Vars.renderer == null || !Vars.renderer.lights.enabled()) return;
      // 上一帧换下来的贴图，这一帧才真正销毁（本帧还没开始收集，不可能被引用）
      for (int i = 0; i < trash.size; i++) trash.get(i).dispose();
      trash.clear();
      Core.camera.bounds(view);
      count = 0;
      Groups.build.each(LumLight::queue);
      if (count > 0) {
         flush();
      }
      Draw.z(30f);
   }

   private static void queue(Building b) {
      if (b == null) return;
      Block block = b.block;
      if (block == null || !block.hasLiquids || !block.drawLiquidLight) return;

      Liquid liq = block.lightLiquid != null ? block.lightLiquid : b.liquids.current();
      if (!(liq instanceof LumLiquid)) return;

      // 原版光晕已关（LumLiquid.init 里 lightColor.a = 0 ⇒ Building.drawLight 直接 return），
      // visualLiquid 不再被引擎更新，所以这里直接读液体存量占满与否。
      float amount = b.liquids.get(liq) >= 0.01f ? 1f : 0f;
      if (amount <= 0.01f) return;

      Color color = liq.lightColor;
      if (color.r + color.g + color.b < 0.004f) return;

      // 颜色量：只决定"额外颜色"这层加多少；0 = 不加颜色（只剩照亮）
      if (opacity((LumLiquid) liq) <= 0.01f) return;

      LumLiquid l = (LumLiquid) liq;
      float R = radiusTiles(l, block.size);
      if (R <= 1e-3f) return;

      float rad = R * Vars.tilesize;
      float x = b.x, y = b.y;
      if (x + rad < view.x || x - rad > view.x + view.width || y + rad < view.y || y - rad > view.y + view.height) {
         return;
      }

      TextureRegion reg = region(l, R, block.size);
      if (reg == null) return;

      Light lt;
      if (count < lights.size) {
         lt = lights.get(count);
      } else {
         lt = new Light();
         lights.add(lt);
      }
      lt.x = x;
      lt.y = y;
      lt.dia = rad * 2f;
      lt.reg = reg;
      count++;
   }

   /**
    * 把所有灯先画进离屏缓冲（GL_MAX：逐像素取最亮，不叠加），再整层合成一次。
    * 与引擎 LightRenderer 同一套：begin → 画 → end → blit；但这里是在 postDraw 顶层调用，
    * 不能出现 Draw.sort(...) 这类会顺手触发 flush 的调用（sort 状态由 Renderer 自己管）。
    */
   private static void flush() {
      try {
         int w = Math.max(1, Core.graphics.getWidth() / BUFFER_SCALE);
         int h = Math.max(1, Core.graphics.getHeight() / BUFFER_SCALE);
         if (buffer == null) buffer = new FrameBuffer();
         buffer.resize(w, h);

         Draw.color();
         buffer.begin(Color.clear);
         try {
            Gl.blendEquationSeparate(BLEND_MAX, BLEND_MAX);
            // 混合必须真的开着（方程 MAX 时忽略系数，但不能是 disabled，否则会直接覆盖缓冲）
            Draw.blend(Blending.normal);
            Blending.normal.apply();
            Draw.color(1f, 1f, 1f, 1f);
            for (int i = 0; i < count; i++) {
               Light lt = lights.get(i);
               Draw.rect(lt.reg, lt.x, lt.y, lt.dia, lt.dia);
            }
            Draw.reset();
         } finally {
            buffer.end();
            Gl.blendEquationSeparate(BLEND_ADD, BLEND_ADD);
         }

         if (Shaders.screenspace == null) return;
         ADD.apply();
         buffer.blit(Shaders.screenspace);
         Blending.normal.apply();
         Draw.blend(Blending.normal);
         Draw.color();
      } catch (Throwable t) {
         failed = true;
         Gl.blendEquationSeparate(BLEND_ADD, BLEND_ADD);
         Blending.normal.apply();
         Draw.blend(Blending.normal);
         Draw.color();
         Log.err("[LumLight] 光照合成失败，本局不再绘制这层光: @", t);
      }
   }

   /**
    * 按（半径, 方块尺寸, 光色, 颜色量）烘一张径向渐变贴图；参数没变就复用。
    * 贴图 A = 衰减曲线（亮度/半径决定），RGB = 光色 × 颜色量 × A（预乘）：整层加法贴上去时，
    * 加进屏幕的值就是「光色 × 颜色量 × 衰减」，一 px 只加一份（MAX 取最亮，叠灯不会更浓）。
    */
   private static TextureRegion region(LumLiquid l, float R, int blockSize) {
      // 贴图里烘了"方块本体范围不打色"的洞，洞大小跟方块尺寸走 ⇒ 按尺寸分贴图。
      int key = Math.max(1, Math.min(blockSize, 15));
      Entry[] arr = cache.get(l);
      if (arr == null) {
         if (cache.size >= 64) {
            for (Entry[] old : cache.values()) {
               for (Entry e : old) {
                  if (e != null && e.tex != null) trash.add(e.tex);
               }
            }
            cache.clear();
         }
         arr = new Entry[16];
         cache.put(l, arr);
      }

      Color color = l.lightColor;
      float cr = color.r, cg = color.g, cb = color.b;
      // 颜色量（不是 alpha）：只决定额外颜色加多少
      float ca = opacity(l);

      Entry e = arr[key];
      if (e != null && e.region != null && e.radius == R && e.cr == cr && e.cg == cg && e.cb == cb && e.alpha == ca) {
         return e.region;
      }
      if (e == null) {
         e = new Entry();
         arr[key] = e;
      }

      float half = TEX / 2f;
      Pixmap p = new Pixmap(TEX, TEX);
      for (int py = 0; py < TEX; py++) {
         for (int px = 0; px < TEX; px++) {
            float dx = (px + 0.5f - half) / half, dy = (py + 0.5f - half) / half;
            float rn = (float) Math.sqrt(dx * dx + dy * dy);
            float a = rn >= 1f ? 0f : sample(l, rn * R, R, blockSize);
            // 预乘：加进屏幕的就是 光色×颜色量×衰减（加法贴图，不动底下的原色）
            p.set(px, py, Color.rgba8888(cr * ca * a, cg * ca * a, cb * ca * a, a));
         }
      }

      Texture tex = new Texture(p);
      tex.setFilter(Texture.TextureFilter.linear);
      p.dispose();

      if (e.tex != null) trash.add(e.tex);
      e.tex = tex;
      e.region = new TextureRegion(tex);
      e.radius = R;
      e.cr = cr;
      e.cg = cg;
      e.cb = cb;
      e.alpha = ca;
      return e.region;
   }
}
