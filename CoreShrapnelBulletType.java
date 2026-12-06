package newtest;

import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.util.Tmp;
import mindustry.entities.bullet.ShrapnelBulletType;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;

/**
 * 12/3：破片射线的可控绘制版。
 *
 * 引擎实证（_re_tf/ShrapnelBulletType.java）：
 *   L20 `public Color fromColor = Color.white;` —— 默认根部纯白，不改就是白发白尾；
 *   L96 `Drawf.light(线, width * 2.5, toColor, lightOpacity)` —— 加法光照叠加，多条同向叠成白。
 *
 * 本类：几何/锯齿参数全沿用父类（length / width / serrations / serration* / fromColor / toColor），
 * 光晕改 BeamGlow 普通混合（颜色 toColor，可关闭、宽度可调）。
 */
public class CoreShrapnelBulletType extends ShrapnelBulletType {
   /** 光晕宽度（世界单位，单边外扩）；<=0 时用父类口径 width*2.5。 */
   public float lightStroke = 0.0F;
   /** 是否绘制光晕。 */
   public boolean glow = true;
   /** 光晕层数。 */
   public int glowLayers = 8;

   @Override
   public void draw(Bullet b) {
      float realLength = b.fdata;
      float rot = b.rotation();
      Draw.color(this.fromColor, this.toColor, b.fin());
      int count = (int)((float)this.serrations * realLength / this.length);
      for (int i = 0; i < count; i++) {
         Tmp.v1.trns(rot, (float)i * this.serrationSpacing);
         float sl = Mathf.clamp(b.fout() - this.serrationFadeOffset)
            * (this.serrationSpaceOffset - (float)i * this.serrationLenScl);
         Drawf.tri(b.x + Tmp.v1.x, b.y + Tmp.v1.y, this.serrationWidth, sl, b.rotation() + 90.0F);
         Drawf.tri(b.x + Tmp.v1.x, b.y + Tmp.v1.y, this.serrationWidth, sl, b.rotation() - 90.0F);
      }
      Drawf.tri(b.x, b.y, this.width * b.fout(), realLength + 4.0F, b.rotation());
      Drawf.tri(b.x, b.y, this.width * b.fout(), 10.0F, b.rotation() + 180.0F);
      Draw.reset();

      if (this.glow) {
         float w = this.lightStroke > 0.0F ? this.lightStroke : this.width * 2.5F;
         BeamGlow.draw(b.x, b.y, rot, realLength, this.width * b.fout(), this.glowLayers, w,
            this.lightOpacity, this.toColor);
      }
   }

   @Override
   public void drawLight(Bullet b) {
   }
}
