package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.geom.Position;
import arc.util.Tmp;
import mindustry.entities.bullet.SapBulletType;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;

/**
 * 12/3：吸取射线的可控绘制版。
 *
 * 引擎实证（_re_tf/SapBulletType.java）：
 *   L28 `public Color color = Color.white.cpy();` —— 默认白光束，不改就是白的；
 *   L76 `Drawf.light(线, 15f, lightColor, lightOpacity)` —— 宽度 15 写死、加法光照叠加。
 *
 * 本类：光束色只认 color，光晕改 BeamGlow 普通混合（颜色 lightColor，默认 Pal.sap，可改/可关），宽度可调。
 */
public class CoreSapBulletType extends SapBulletType {
   /** 光晕宽度（世界单位，单边外扩）；原版写死 15。 */
   public float lightStroke = 15.0F;
   /** 是否绘制光晕。 */
   public boolean glow = true;
   /** 光晕层数。 */
   public int glowLayers = 8;

   @Override
   public void draw(Bullet b) {
      Object o = b.data;
      if (o instanceof Position) {
         Position data = (Position)o;
         Tmp.v1.set(data).lerp(b, b.fin());
         Draw.color(this.color);
         Drawf.laser(this.laserRegion, this.laserEndRegion, b.x, b.y, Tmp.v1.x, Tmp.v1.y, this.width * b.fout());
         Draw.reset();

         if (this.glow) {
            float dx = Tmp.v1.x - b.x;
            float dy = Tmp.v1.y - b.y;
            float len = (float)Math.sqrt(dx * dx + dy * dy);
            float rot = (float)(Math.atan2(dy, dx) * 180.0 / Math.PI);
            Color gc = this.lightColor;
            BeamGlow.draw(b.x, b.y, rot, len, 0.5F, this.glowLayers, this.lightStroke, this.lightOpacity, gc);
         }
      }
   }

   @Override
   public void drawLight(Bullet b) {
   }
}
