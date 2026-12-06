package newtest;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.entities.part.DrawPart;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.type.UnitType;

/**
 * 自造「引擎灯」part（替代原版 RegionPart 的静态灯）。
 *
 * 原版能力对照（javap/CFR 核实）：
 *  - UnitType.cellColor(Unit)：hf=clamp(healthf())；Tmp.c1.set(black).lerp(team.color, hf + absin(Time.time, max(1,hf*5), 1-hf))
 *    → 满血纯队伍色不闪，血量越低黑↔队伍色摆幅越大，这是原版唯一「随队伍色 + 低血闪烁」的灯。
 *  - UnitType.applyColor(Unit) 首条 Draw.color() 复位白 → 原版 parts 槽位的灯是白乘算：不随队伍色、不闪。
 *  - UnitType.drawCell：cell 固定画在 unit.x/unit.y（无 x/y 偏移）。
 *
 * 本类把上面那条公式搬到「位置自由」的灯上，并补四项原版没有的：
 *  - 灯位置/旋转/放缩照旧跟随编辑器引擎行的 x/y/rotation/xScl/yScl；
 *  - 纹路层（pattern）单独用白色绘制：只让底色层随队伍色，纹路保持原色；
 *  - 显示级别：在 UnitType.draw 的 parts 阶段绘制（该阶段在 drawTrail/drawEngines/drawBody 之后），
 *    并把 z 抬到「本单位自身绘制层 + 0.5」→ 不被本单位主体、引擎尾焰、拖尾遮挡，仍在 overlayUI(120) 之下，
 *    同时高于黑暗层(Layer.darkness=80)，黑夜调色不影响灯；并按 UnitType.lightRadius 在灯的坐标上投光。
 *
 * 绘制时机：DrawPart.draw(PartParams) 拿不到 Unit（PartParams 只有 x/y/rotation），
 * 所以按 params.x/y/rotation 在 Groups.unit 里反查正在绘制的那个单位（同一帧位置恒定），
 * 拿到 Unit 才能取 team.color 与 healthf()。投光在 Trigger.draw 里逐单位补（灯层早于 LightRenderer，当帧生效）。
 *
 * JSON 用法（单位 content 的 parts 里）：
 *   {"type": "newtest.LampPart", "name": "<打包后的灯 region>", "x": 12.8, "y": -8,
 *    "rotation": 0, "xScl": 4.04, "yScl": 4.04, "pattern": "<纹路 region，可空>"}
 *
 * 注意：type 里必须带包名（带点号）——ContentParser.resolve 只对带点号的类型名走 Class.forName，
 * 短名只会查 ClassMap 的 vanilla 类型表。
 */
public class LampPart extends DrawPart {
   /** 灯层下限：高于 drawDarkness(Layer.darkness=80)，夜里不被调色；实际绘制时再抬到「本单位自身绘制层」之上。 */
   public static final float layerZ = 84f;

   /** 灯底色 region 名（打包后的绝对名）。 */
   public String name = "";
   /** 纹路层 region 名；非空时单独用白色绘制，不参与队伍色/闪烁。 */
   public String pattern = "";
   /** 灯位置（单位本地坐标，与引擎行一致）。 */
   public float x;
   public float y;
   /** 灯自转（度）。 */
   public float rotation;
   /** 灯放缩（等价 RegionPart.xScl/yScl）。 */
   public float xScl = 1.0f;
   public float yScl = 1.0f;
   /** 是否随队伍色并低血闪烁（默认开）。 */
   public boolean teamTint = true;

   protected TextureRegion region;
   protected TextureRegion patternRegion;

   /** 反查缓存：同一单位的多个灯连续绘制，先试上次那个。 */
   protected static Unit lastUnit;

   static {
      Events.run(EventType.Trigger.draw, () -> {
         if (Vars.headless) return;
         Draw.draw(layerZ, LampPart::drawLights);
      });
   }

   /** UnitType.load 会按单位名回调；name 已给绝对名时直接用。 */
   @Override
   public void load(String unitName) {
      String real = (name == null || name.isEmpty()) ? unitName + "-engine" : name;
      region = Core.atlas.find(real);
      patternRegion = (pattern == null || pattern.isEmpty()) ? null : Core.atlas.find(pattern);
   }

   /** 单位自己的 parts 阶段：主体、引擎尾焰、拖尾都已画完，灯落在这里就是本单位最高一层。 */
   @Override
   public void draw(PartParams params) {
      if (Vars.headless || region == null || !region.found()) return;
      Unit unit = unitAt(params.x, params.y, params.rotation);
      if (unit == null) return;

      float prevZ = Draw.z();
      Draw.z(lampZ(unit));
      sprite(unit, params.x, params.y);
      Draw.z(prevZ);
   }

   /** 灯在本单位里的显示级别：抬到本单位自身绘制层之上 0.5，不被主体与尾焰遮挡。
    *  取层复刻 UnitType.draw：处于飞行/空中（elevation>0.5 或 flying 且 dead）取 flyingLayer，
    *  其余取 groundLayer + hitSize 微调；再用 layerZ 兜底，保证永远高于 darkness(80)。 */
   protected static float lampZ(Unit unit) {
      UnitType t = unit.type;
      float base = layerZ;
      if (t != null) {
         if (unit.elevation > 0.5f || (t.flying && unit.dead)) {
            base = t.flyingLayer > 0f ? t.flyingLayer : 115f;
         } else {
            base = t.groundLayer + Mathf.clamp(t.hitSize / 4000f, 0f, 0.01f);
         }
         // 类型自定义了引擎层（UnitType.engineLayer>0）时，尾焰在此层，灯也要压过它。
         if (t.engineLayer > 0f) {
            base = Math.max(base, t.engineLayer);
         }
      }
      return Math.max(layerZ, base + 0.5f);
   }

   /** 按 PartParams 给的单位世界坐标反查正在绘制的单位（同一帧位置与朝向不变）。 */
   protected static Unit unitAt(float px, float py, float prot) {
      Unit cached = lastUnit;
      if (cached != null && sameAt(cached, px, py, prot)) {
         return cached;
      }
      Unit[] hit = {null};
      Groups.unit.each(u -> {
         if (hit[0] == null && sameAt(u, px, py, prot)) {
            hit[0] = u;
         }
      });
      lastUnit = hit[0];
      return hit[0];
   }

   protected static boolean sameAt(Unit u, float px, float py, float prot) {
      if (u == null || u.type == null) return false;
      if (Math.abs(u.x - px) > 0.05f || Math.abs(u.y - py) > 0.05f) return false;
      float d = Math.abs(u.rotation - prot) % 360f;
      return d < 0.05f || d > 359.95f;
   }

   /** 逐单位补投光：灯层在 LightRenderer 之前，当帧生效。 */
   private static void drawLights() {
      if (!Vars.state.isGame() || Vars.headless) return;
      Groups.unit.each(unit -> {
         if (unit.type == null || unit.type.parts == null || unit.type.parts.isEmpty()) return;
         for (DrawPart part : unit.type.parts) {
            if (part instanceof LampPart lamp) lamp.light(unit);
         }
      });
      Draw.reset();
   }

   /** 灯的自发光：复用单位页「灯光」三行，位置在灯坐标上。 */
   protected void light(Unit unit) {
      UnitType type = unit.type;
      if (type == null || type.lightRadius <= 0f) return;

      Tmp.v1.set(x, y).rotateRadExact((unit.rotation - 90f) * Mathf.degRad);
      float rx = unit.x + Tmp.v1.x;
      float ry = unit.y + Tmp.v1.y;
      float k = tint(unit);
      Tmp.c2.set(Color.black).lerp(unit.team.color, k);
      Drawf.light(rx, ry, type.lightRadius, type.lightColor == null ? Tmp.c2 : type.lightColor, type.lightOpacity);
   }

   /** 原版 cellColor 公式：满血 = 纯队伍色不闪；越低血摆幅越大、频率越低。 */
   protected float tint(Unit unit) {
      if (!teamTint) return 1.0f;
      float hf = Mathf.clamp(unit.healthf());
      return Mathf.clamp(hf + Mathf.absin(Time.time, Math.max(1f, hf * 5f), 1f - hf));
   }

   /** 底色层（乘队伍色+闪烁）→ 纹路层（白、不染）。ux/uy 为单位世界坐标。 */
   protected void sprite(Unit unit, float ux, float uy) {
      Tmp.c1.set(Color.black).lerp(unit.team.color, tint(unit));

      // 与 RegionPart 同一套摆放：偏移按 (unit.rotation - 90) 旋转，贴图同角度。
      Tmp.v1.set(x, y).rotateRadExact((unit.rotation - 90f) * Mathf.degRad);
      float rx = ux + Tmp.v1.x;
      float ry = uy + Tmp.v1.y;
      float rot = rotation + unit.rotation - 90f;
      // 灯贴图按 LAMP_SS 倍超采样生成（放缩不再出现像素颗粒）；按同倍数归一，世界尺寸与旧版一致。
      // 用户自己塞进来的普通分辨率灯图不会被归一（倍数只在尺寸完全匹配时生效）。
      float texNorm = (region.width == ContentPreviewUI.LAMP_W * ContentPreviewUI.LAMP_SS
         && region.height == ContentPreviewUI.LAMP_H * ContentPreviewUI.LAMP_SS) ? (float)ContentPreviewUI.LAMP_SS : 1f;
      float w = region.width * region.scl() * xScl / texNorm;
      float h = region.height * region.scl() * yScl / texNorm;

      Draw.color(Tmp.c1);
      Draw.rect(region, rx, ry, w, h, w / 2f, h / 2f, rot);

      // 纹路层：白色绘制，不吃队伍色，也不参与闪烁。
      if (patternRegion != null && patternRegion.found()) {
         Draw.color(Color.white);
         float pw = patternRegion.width * patternRegion.scl() * xScl;
         float ph = patternRegion.height * patternRegion.scl() * yScl;
         Draw.rect(patternRegion, rx, ry, pw, ph, pw / 2f, ph / 2f, rot);
      }
   }
}
