package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.entities.bullet.PointLaserBulletType;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;

/**
 * 12/3：点激光（定点持续照射）的可控绘制版。
 *
 * 引擎实证（_re_tf/PointLaserBulletType.java）：
 *   L45 `public Color color = Color.white;` —— 默认整条光束纯白，不改就是一条白线；
 *   L83 `Drawf.light(线, 宽, lightColor, lightOpacity)` —— 线光源进光照缓冲按加法叠加，
 *        多条同向点激光叠成白，且整条光晕只有一个颜色（默认 Pal.powerLight 偏白）。
 *
 * 本类：光束色只认 color（贴图 tint），光晕改 BeamGlow 普通混合逐层描边，颜色显式 lightColor 否则跟随 color，
 * 可由 glow=false 或 lightOpacity=0 关闭；宽度参数 lightStroke 可编辑。
 */
public class CorePointLaserBulletType extends PointLaserBulletType {
   /** 光晕宽度（世界单位，单边外扩）。 */
   public float lightStroke = 30.0F;
   /** 是否绘制光晕。 */
   public boolean glow = true;
   /** 光晕层数。 */
   public int glowLayers = 8;

   @Override
   public void draw(Bullet b) {
      Draw.color(this.color);
      Drawf.laser(this.laser, this.laserEnd, b.x, b.y, b.aimX, b.aimY,
         b.fslope() * (1.0F - this.oscMag + Mathf.absin(Time.time, this.oscScl, this.oscMag)));
      Draw.reset();

      if (this.glow) {
         float dx = b.aimX - b.x;
         float dy = b.aimY - b.y;
         float len = (float)Math.sqrt(dx * dx + dy * dy);
         float rot = Mathf.angle(dx, dy);
         Color gc = this.lightColor;
         if (gc == null || gc == Pal.powerLight) {
            gc = this.color;
         }
         BeamGlow.draw(b.x, b.y, rot, len, 0.5F, this.glowLayers, this.lightStroke, this.lightOpacity, gc);
      }
   }

   @Override
   public void drawLight(Bullet b) {
   }
}
