package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import mindustry.entities.Effect;
import mindustry.entities.bullet.RailBulletType;
import mindustry.graphics.Drawf;

/**
 * 可换色、菱形不重叠的瞬时光束（周期菱形光迹 / 厄兆同类）。
 *
 * 引擎实证（CFR 反编译 mindustry/content/Fx.java:910-920 与 entities/bullet/RailBulletType.java:58-78）：
 *  - RailBulletType.init() 把 trailColor 通过 pointEffect.at(x, y, rot, trailColor) 传给 Effect，
 *    Effect.at(...,Color) 会把它放进 e.color（Effect.java:132）。
 *  - 但原版 Fx.instTrail 的 renderer 里写死 Draw.color(i==0 ? Pal.bulletYellowBack : Pal.bulletYellow)，
 *    **完全没有读 e.color** —— 这就是「改 trailColor 在预览和游玩时都毫无意义」的根因。
 *  - 同一个 renderer 每点画 2 组、每组 2 个反向 Drawf.tri，长边 (30 + randomSeedRange(id,15)) ≈ 30~45，
 *    而 foreshadow 原版 pointEffectSpace=20（Blocks.java:4860），间距远小于菱形长度 → 相邻菱形必然重叠。
 *
 * 本类按原版同样的「成对反向三角 = 菱形」画法重建 pointEffect，但：
 *  ① 用 e.color（即 trailColor）上色，改颜色立即生效；
 *  ② 菱形尺寸按 pointEffectSpace 自适应，总长 = 2 * 0.42 * spacing = 0.84 * spacing < spacing，
 *     相邻菱形不再重叠；spacing 可在编辑器里调整，菱形会自动跟着变。
 *
 * 注意：json 里不要再写 pointEffect="instTrail"，否则引擎反序列化会把本类构造设好的 Effect 覆盖回
 * 原版硬编码黄色的 Fx.instTrail。
 */
public class ColoredRailBulletType extends RailBulletType {

   public ColoredRailBulletType() {
      // clipsize 给足，避免用户把 pointEffectSpace 调大后菱形被视锥裁掉
      this.pointEffect = new Effect(30.0f, 200.0f, e -> {
         float spacing = Math.max(4.0f, this.pointEffectSpace);
         float f = e.fout();
         Color c = e.color == null ? Color.white : e.color;

         // 外层大菱形（半透明），两个反向三角共底边 → 菱形
         Draw.color(c, 0.45f * f);
         float w = spacing * 0.34f * f;
         float len = spacing * 0.42f * f;
         Drawf.tri(e.x, e.y, w, len, e.rotation);
         Drawf.tri(e.x, e.y, w, len, e.rotation + 180.0f);

         // 内层亮色小菱形，形成层次（呼应原版 i=0/1 双层）
         Draw.color(c, f);
         float w2 = spacing * 0.16f * f;
         float len2 = spacing * 0.24f * f;
         Drawf.tri(e.x, e.y, w2, len2, e.rotation);
         Drawf.tri(e.x, e.y, w2, len2, e.rotation + 180.0f);

         Draw.reset();
      });
   }

   /** 12/3(17) 射线类统一关掉引擎圆光（BulletType.drawLight 默认 Pal.powerLight 冷白圆光，
    *  半径 max(18, hitSize*5) 不可控）：本类的光全部走上面按 trailColor 上色的菱形光迹。 */
   @Override
   public void drawLight(mindustry.gen.Bullet b) {
   }
}
