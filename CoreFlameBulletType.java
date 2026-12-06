package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.entities.Damage;
import mindustry.entities.bullet.ContinuousFlameBulletType;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;

/**
 * 12/3：持续火焰射线的可控绘制版（原版 ContinuousFlameBulletType 的三处写死颜色）。
 *
 * 引擎实证（_re_tf/ContinuousFlameBulletType.java）：
 *   L107 `Draw.color(colors[i].write(Tmp.c1).mul(0.9f).mul(1f + Mathf.absin(Time.time, 1f, 0.1f)))`
 *     —— 每层先乘 0.9 再乘 1.0~1.1，写死；浅色层被乘到 255 ⇒ 白，面板改 colors 改不掉；
 *   L115 `Draw.color()` —— 火舌内芯直接重置成纯白，没有任何字段能改；
 *   L122 `Drawf.light(线, lightStroke, lightColor, lightOpacity)` —— 加法光照叠加，多条同向火焰叠成白。
 *
 * 本类：层色只认 colors[]（含 alpha），脉动由 pulseAmount 控制（默认 0），内芯色可编辑（flareInnerColor），
 * 光晕改 BeamGlow 普通混合逐层描边（颜色 lightColor，可关闭）。
 * 形状参数全部沿用父类：width / length / lengthInterp / lengthWidthPans / divisions / oscScl / oscMag /
 * flare* 系列 / lightStroke / lightOpacity / lightColor。
 */
public class CoreFlameBulletType extends ContinuousFlameBulletType {
   /** 亮度脉动幅度，0 = 完全不脉动（原版写死 0.1）。 */
   public float pulseAmount = 0.0F;
   /** 脉动频率（秒）。 */
   public float pulseSpeed = 1.0F;
   /** 是否绘制光晕。 */
   public boolean glow = true;
   /** 光晕层数。 */
   public int glowLayers = 8;
   /** 火舌内芯颜色（原版 L115 写死 Draw.color() = 纯白）。 */
   public Color flareInnerColor = Color.white.cpy();

   @Override
   public void draw(Bullet b) {
      float mult = b.fin(this.lengthInterp);
      float realLength = Damage.findLength(b, this.length * mult, this.laserAbsorb, this.pierceCap);
      float sin = Mathf.sin(Time.time, this.oscScl, this.oscMag);
      int n = this.colors == null ? 0 : this.colors.length;

      for (int i = 0; i < n && i * 3 + 2 < this.lengthWidthPans.length; i++) {
         Color c = Tmp.c1.set(this.colors[i]);
         if (this.pulseAmount > 1.0E-4F) {
            c.mul(1.0F + Mathf.absin(Time.time, this.pulseSpeed <= 0.0F ? 1.0F : this.pulseSpeed, this.pulseAmount));
         }
         Draw.color(c);
         Drawf.flame(b.x, b.y, this.divisions, b.rotation(),
            realLength * this.lengthWidthPans[i * 3] * (1.0F - sin),
            this.width * this.lengthWidthPans[i * 3 + 1] * mult * (1.0F + sin),
            this.lengthWidthPans[i * 3 + 2]);
      }

      if (this.drawFlare) {
         Draw.color(this.flareColor);
         Draw.z(this.flareLayer);
         float angle = Time.time * this.flareRotSpeed + (this.rotateFlare ? b.rotation() : 0.0F);
         for (int i = 0; i < 4; i++) {
            Drawf.tri(b.x, b.y, this.flareWidth, this.flareLength * (mult + sin), (float)(i * 90 + 45) + angle);
         }
         Draw.color(this.flareInnerColor);
         for (int i = 0; i < 4; i++) {
            Drawf.tri(b.x, b.y, this.flareWidth * this.flareInnerScl,
               this.flareLength * this.flareInnerLenScl * (mult + sin), (float)(i * 90 + 45) + angle);
         }
      }

      if (this.glow) {
         Color gc = this.lightColor == null ? (n > 0 ? this.colors[n - 1] : Color.white) : this.lightColor;
         BeamGlow.draw(b.x, b.y, b.rotation(), realLength, this.width * 2.0F, this.glowLayers,
            this.lightStroke, this.lightOpacity, gc);
      }

      Draw.reset();
   }

   /** 光晕已改普通混合自绘，关掉引擎光照缓冲（避免加法叠加饱和）。 */
   @Override
   public void drawLight(Bullet b) {
   }
}
