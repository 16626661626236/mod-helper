package newtest;

import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.util.Log;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.type.Liquid;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.blocks.defense.turrets.Turret.TurretBuild;
import mindustry.world.draw.DrawTurret;

/**
 * 多炮管 + 动画分贴图绘制器。
 *
 * 【统一层级轴】所有部件共用一把尺子：层级 = 浮点数值，直接比大小（不限于正整数）。
 * 三个锚点取【原版 DrawTurret 的实测位置】（javap + Mindustry.jar 源码双重核实，不是推测）：
 *   底座 base  = -1   <name>-base，原版 DrawTurret.draw() 最先画，且不随炮塔旋转
 *   主体 body  =  0   var1.region（内容名.png），随炮塔旋转
 *   炮管 top   = +1   <name>-top，原版 drawTurret() 在 region 之后画，随炮塔旋转
 *
 * 【11/7 内建分贴图】用户要求「底座贴图并入新建的分贴图，炮管及镜像也是分贴图的一个」：
 *   这三条现在登记为 texLayers 里带 builtin 标记的记录，默认层级就是上面三个锚点，
 *   但【可以再改】。存在内建层时本类切到「统一路径」：
 *     - draw(Building) 把引擎的 this.base 临时换成 1x1 透明 region（只在这一帧），
 *       让底座改由 drawTurret() 按 layer 数值绘制；
 *     - drawTurret() 不再固定位置画 this.top，而是把所有层（含 base/barrel/mirror/用户层）
 *       按 layer 升序分两段画，主体插在 layer=0 的位置；
 *     - mirror 层复用同一张 -top.png，AnimWall.parseSpec 已把它关于 Y 轴翻转，
 *       并按层上的 tint 乘法着色（还原原版 duo 一暗一亮的两根炮管）。
 *   ⇒ 层级数值改动真实生效，预览画布 / 烘焙 / 游玩同源。
 *
 * 【零回归】spec 里没有任何内建层时（老内容、没打开过编辑器的 json），完全走原版路径：
 *   引擎自己画 base/top，本类只按 <0 / 0~1 / >=1 三段画用户合成层，行为与 11/7 之前逐字一致。
 *
 * 动画分贴图层复用 AnimWall 的解析/求值（animSpec 格式与 AnimWall 相同），
 * 但坐标变换用炮塔版：层的 (x,y) 偏移按炮塔方向旋转后叠加到炮塔中心。
 *
 * 【11/8 旋转一致性】用户反馈「主体旋转和武器旋转相反，旋转会让主体和武器分开」：
 * 原版所有炮塔部件都用 +drawrot()，旧 drawBand 却给层用 -(drawrot()+l.rot)；
 * 且层偏移角多减了 90°。现统一为：绘制角 turretLayerDrawRot(drawrot, l.rot, animRot)
 * = drawrot - l.rot - animRot，偏移角 = drawrot（与 drawEngineTop / weaponFire 同源）。
 * 层自身 rot 仍取负（编辑器 y 向下 → 世界 y 向上，与 AnimWall.worldXform 一致），
 * 底座 fixed 层传 drawrot=0 表示不随炮塔旋转。阴影/heat/parts 路径完全不动。
 */
public class DrawTurretBarrel extends DrawTurret {

   /** 旧路径分层：主体之下 / 主体之上·炮管之下 / 炮管之上 */
   private static final int BAND_BELOW = 0, BAND_MID = 1, BAND_ABOVE = 2;
   /** 统一路径分层：所有 layer&lt;0 / 所有 layer&gt;=0（内建层与用户层混排） */
   private static final int BAND_ALL_BELOW = 3, BAND_ALL_ABOVE = 4;

   /**
    * 解析结果缓存：animSpec 编译后的分层（含每帧的动画帧表）。
    * 原实现每帧重新解析 JSON，且不预计算帧表；改用 AnimWall.parseSpec 后会预计算帧表，
    * 故必须缓存，否则每帧多算 frames 次 animState（性能回归）。
    * 缓存键 = animSpec 文本，内容变了自动重解析（打包/热重载场景）。
    */
   private String cachedSpecText;
   private AnimWall.Spec cachedSpec;

   /** 1x1 全透明 region，仅用于临时屏蔽 DrawTurret.draw() 里的 Draw.rect(this.base)。 */
   private static TextureRegion blankRegion;
   private static TextureRegion blankRegion() {
      if (blankRegion == null) {
         try {
            Pixmap p = new Pixmap(1, 1);
            p.fill(0);   // RGBA 全 0 = 透明，画上去等于没画
            blankRegion = new TextureRegion(new Texture(p));
            p.dispose();
         } catch (Throwable t) {
            return null;
         }
      }
      return blankRegion;
   }

   /**
    * 只有 spec 里确实存在内建底座层时才接管 base。
    * 没有内建层的老内容直接 super.draw(build)：原版 base → 阴影 → 主体 → 热辉光 → parts
    * 的顺序一点不变。临时替换在同一帧内 try/finally 还原，drawer 实例仍可安全复用。
    */
   @Override
   public void draw(Building build) {
      AnimWall.Layer[] ls = parseLayers(build);
      if (findBuiltin(ls, AnimWall.BUILTIN_BASE) == null) { super.draw(build); return; }
      TextureRegion blank = blankRegion();
      if (blank == null) { super.draw(build); return; }
      TextureRegion saved = this.base;
      this.base = blank;
      try {
         super.draw(build);
      } finally {
         this.base = saved;
      }
   }

   @Override
   public void drawTurret(Turret var1, TurretBuild var2) {
      float rot = var2.drawrot();

      // 一次解析出全部层（AnimWall.parseSpec 已按层级升序排好，镜像层已完成 Y 轴翻转）
      AnimWall.Layer[] ls = parseLayers(var2);

      if (hasBuiltin(ls)) {
         // ===== 统一路径：所有部件按 layer 数值排序，主体是 layer=0 的锚点 =====
         drawBand(ls, var2, rot, BAND_ALL_BELOW);   // ① 底座及所有"主体之下"的层
         drawBody(var1, var2, rot);                  // ② 主体 + 液体
         drawBand(ls, var2, rot, BAND_ALL_ABOVE);    // ③ 炮管 / 镜像 / 用户层
         // ④ 兜底：有内建层但引擎 -top 未被登记（例如只补登记了底座却存在 -top 贴图）时仍按原版画
         if (findBuiltin(ls, AnimWall.BUILTIN_BARREL) == null
            && findBuiltin(ls, AnimWall.BUILTIN_MIRROR) == null) {
            drawEngineTop(var1, var2, rot);
         }
         drawHeatRegion(var1, var2, rot);
         return;
      }

      // ===== 旧路径（零回归）：原版顺序 底座(引擎画) → 主体 → 炮管 → 热辉光 =====
      drawBand(ls, var2, rot, BAND_BELOW);       // ① 主体之下（层级 < 0）
      drawBody(var1, var2, rot);                 // ② 主体 + 液体
      drawBand(ls, var2, rot, BAND_MID);         // ③ 主体之上、炮管之下（0 <= 层级 < 1）
      drawEngineTop(var1, var2, rot);            // ④ 引擎 -top 槽位（多炮管/镜像）
      drawHeatRegion(var1, var2, rot);           // ⑤ 热辉光
      drawBand(ls, var2, rot, BAND_ABOVE);       // ⑥ 炮管之上（层级 >= 1）
   }

   /** 主体（旋转层）+ 液体：与原版 DrawTurret.drawTurret() 前半段一致。 */
   private void drawBody(Turret var1, TurretBuild var2, float rot) {
      if (var1.region.found()) {
         Draw.rect(var1.region, var2.x + var2.recoilOffset.x, var2.y + var2.recoilOffset.y, rot);
      }
      if (this.liquid.found()) {
         Liquid var4 = this.liquidDraw != null ? this.liquidDraw : var2.liquids.current();
         Draw.color(var4.color);
         Draw.rect(this.liquid, var2.x + var2.recoilOffset.x, var2.y + var2.recoilOffset.y);
         Draw.color();
      }
   }

   /** 引擎原生 -top 槽位（barrelCount / barrelSpread / barrelMirror）。统一路径下由内建层接管。 */
   private void drawEngineTop(Turret var1, TurretBuild var2, float rot) {
      if (!this.top.found()) return;
      // 多炮管参数只有 TurretBarrel（物品炮塔）有；能量/激光炮塔沿用原版 DrawTurret 的默认
      // （1 根、不镜像），因此把它们的 drawer 换成本类也不会引入视觉回归。
      int count = 1;
      float spread = 12.0F, barrelY = 0.0F, rotAdd = 0.0F, offX0 = 0.0F, offY0 = 0.0F;
      boolean mirror = false;
      if (var1 instanceof TurretBarrel tb) {
         count = Math.max(1, tb.barrelCount);
         spread = tb.barrelSpread;
         barrelY = tb.barrelY;
         rotAdd = tb.barrelRotate;
         offX0 = tb.barrelOffsetX;
         offY0 = tb.barrelOffsetY;
         mirror = tb.barrelMirror;
      }
      float var6 = (count - 1) / 2.0F * spread;
      float offX = Angles.trnsx(var2.rotation - 90.0F, offX0, offY0);
      float offY = Angles.trnsy(var2.rotation - 90.0F, offX0, offY0);
      for (int i = 0; i < count; i++) {
         float dx = (float) i * spread - var6;
         float bx = var2.x + var2.recoilOffset.x + offX + dx;
         float by = var2.y + var2.recoilOffset.y + offY + barrelY;
         Draw.rect(this.top, bx, by, rot + rotAdd);
         if (mirror) {
            Draw.rect(this.top, var2.x + var2.recoilOffset.x + offX - dx, by, rot + rotAdd);
         }
      }
   }

   /** 热辉光（与原版 DrawTurret.drawHeat 相同）。 */
   private void drawHeatRegion(Turret var1, TurretBuild var2, float rot) {
      if (var2.heat > 1.0E-5f && this.heat.found()) {
         Drawf.additive(this.heat, var1.heatColor.write(arc.util.Tmp.c1).a(var2.heat),
               var2.x + var2.recoilOffset.x, var2.y + var2.recoilOffset.y, rot, this.heatLayer);
      }
   }

   /** spec 里是否存在内建分贴图（决定走统一路径还是旧路径）。 */
   private static boolean hasBuiltin(AnimWall.Layer[] ls) {
      if (ls == null) return false;
      for (AnimWall.Layer l : ls) {
         if (l != null && !l.builtin.isEmpty()) return true;
      }
      return false;
   }

   /** 找指定类型的内建层；region 找不到时 parseSpec 会跳过该层，正好自动退回旧路径。 */
   private static AnimWall.Layer findBuiltin(AnimWall.Layer[] ls, String kind) {
      if (ls == null) return null;
      for (AnimWall.Layer l : ls) {
         if (l != null && kind.equals(l.builtin)) return l;
      }
      return null;
   }

   /**
    * 解析 animSpec 里的合成层（复用 AnimWall.parseSpec：已按层级升序，且与墙/方块链完全同源）。
    * 结果按 animSpec 文本缓存，避免每帧重复解析 + 重复预计算动画帧表。
    * 解析失败返回空数组（不中断绘制）。
    */
   /**
    * 三种炮塔运行时类（TurretBarrel / TurretPowerBarrel / TurretLaserBarrel）各自声明 animSpec，
    * 没有共同基类可强转（旧实现硬转 TurretBarrel 会让能量炮塔 ClassCastException）。
    * 按 class 缓存一次 Field，之后每帧只做一次 get()，没有重复反射开销。
    */
   private static final java.util.Map<Class<?>, java.lang.reflect.Field> specFields = new java.util.HashMap<>();
   private static String specOf(Building build) {
      try {
         Object blk = build.block;
         java.lang.reflect.Field f = specFields.get(blk.getClass());
         if (f == null) {
            f = blk.getClass().getField("animSpec");
            specFields.put(blk.getClass(), f);
         }
         Object v = f.get(blk);
         return v instanceof String ? (String) v : "";
      } catch (Throwable t) {
         return "";
      }
   }

   private AnimWall.Layer[] parseLayers(Building build) {
      try {
         String spec = specOf(build);
         if (cachedSpec == null || !spec.equals(cachedSpecText)) {
            cachedSpecText = spec;
            cachedSpec = spec.trim().isEmpty()
               ? new AnimWall.Spec()
               : AnimWall.parseSpec(AnimWall.modOf(build.block.name), spec);
         }
         return cachedSpec.layers;
      } catch (Throwable t) {
         Log.err("[DrawTurretBarrel] animSpec 解析失败", t);
         return new AnimWall.Layer[0];
      }
   }

   /**
    * 11/8 旋转一致性修复：层绘制角 = 主体 drawrot() 叠加层自身旋转。
    * 原版 DrawTurret.drawTurret() 里 region / top / heat / shadow 一律用 +drawrot()；
    * 本类旧实现却给层用 -(drawrot()+l.rot)，炮塔一转向，主体与炮管就朝相反方向转、彼此分开。
    * 层自身 rot 沿用 AnimWall.worldXform 的 -(brot+rot) 约定（编辑器 y 向下 → 世界 y 向上），
    * 所以是「主体 +drawrot()」再「-l.rot/-animRot」，不是把整体角度取负。
    * 无炮塔整体旋转时退化为 -(lrot+animRot)，与墙/方块链逐字一致 ⇒ 零回归。
    */
   public static float turretLayerDrawRot(float turretRot, float lrot, float animRot) {
      return turretRot - lrot - animRot;
   }

   /**
    * 层偏移旋转（数值验证用）：角度就是 drawrot()，与 drawEngineTop 的
    * Angles.trnsx(rotation-90,...) 和 TurretBarrel.weaponFire 的 base 完全同源。
    * 旧实现在这里又多减了 90°，层位置与开火点会错开四分之一圈。
    */
   public static float[] turretLayerOffset(float turretRot, float lx, float ly) {
      double a = Math.toRadians(turretRot);
      float c = (float) Math.cos(a), s = (float) Math.sin(a);
      return new float[]{lx * 0.25f * c - ly * 0.25f * s, lx * 0.25f * s + ly * 0.25f * c};
   }

   /** 画指定层段的合成层。层坐标按炮塔方向旋转后叠加到炮塔中心（角度与主体/射弹同源）。 */
   private void drawBand(AnimWall.Layer[] ls, TurretBuild build, float turretRot, int band) {
      if (ls == null) return;
      int ticks = ticksOf(build);
      float ang = turretRot * (float) Math.PI / 180f;
      float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
      for (AnimWall.Layer l : ls) {
         if (l.region == null || !l.region.found()) continue;
         float lv = l.layer;
         boolean want = band == BAND_BELOW || band == BAND_ALL_BELOW ? lv < 0f
               : band == BAND_MID ? (lv >= 0f && lv < 1f)
               : band == BAND_ABOVE ? lv >= 1f
               : lv >= 0f;   // BAND_ALL_ABOVE
         if (!want) continue;

         // 固定层（底座）：原版 Draw.rect(base,x,y) 不随炮塔旋转，x/y 也不按炮塔方向旋转。
         if (l.fixed) {
            // 乘法着色（缺省 1,1,1）：与 AnimWall / 编辑器预览完全同源
            Draw.color(l.tintR, l.tintG, l.tintB, l.alpha);
            Draw.rect(l.region, build.x + l.x * 0.25f, build.y + l.y * 0.25f,
                  l.region.width * 0.25f * l.sx, l.region.height * 0.25f * l.sy,
                  turretLayerDrawRot(0f, l.rot, 0f));
            Draw.color();
            continue;
         }

         // 层偏移按炮塔方向旋转（像素 → 世界单位：1px = 0.25unit）。
         // ang = drawrot()，与 drawEngineTop / weaponFire 同一把尺子（旧实现多减 90°）。
         float rx = l.x * 0.25f * cos - l.y * 0.25f * sin;
         float ry = l.x * 0.25f * sin + l.y * 0.25f * cos;
         float px = build.x + build.recoilOffset.x + rx;
         float py = build.y + build.recoilOffset.y + ry;

         if (l.anim != null) {
            int f = l.anim.auto ? AnimWall.frameFor(l.anim.loop, l.anim.frames, l.anim.step, ticks) : 0;
            float[] st = l.anim.state(f);
            float mx = st[0], my = st[1], sx = st[2], sy = st[3], rot = st[4];
            float cr = st[5], cg = st[6], cb = st[7], ca = st[8];
            // 动画自身的位移同样按炮塔方向旋转
            float ax = mx * 0.25f * cos - my * 0.25f * sin;
            float ay = mx * 0.25f * sin + my * 0.25f * cos;
            Draw.color(cr * l.tintR, cg * l.tintG, cb * l.tintB, ca * l.alpha);
            Draw.rect(l.region, px + ax, py + ay, l.region.width * 0.25f * sx, l.region.height * 0.25f * sy,
                  turretLayerDrawRot(turretRot, l.rot, rot));
            Draw.color();
         } else {
            Draw.color(l.tintR, l.tintG, l.tintB, l.alpha);
            Draw.rect(l.region, px, py, l.region.width * 0.25f * l.sx, l.region.height * 0.25f * l.sy,
                  turretLayerDrawRot(turretRot, l.rot, 0f));
            Draw.color();
         }
      }
   }

   /** 动画帧 tick：与 TurretBarrelBuild.animTicks 同源（Time.time 单位即 tick）。 */
   private static int ticksOf(TurretBuild build) {
      try {
         TurretBarrel.TurretBarrelBuild tb = (TurretBarrel.TurretBarrelBuild)build;
         return (int) Math.max(0, tb.animTicks);
      } catch (Throwable t) {
         return 0;
      }
   }
}
