package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Angles;
import mindustry.entities.Effect;
import mindustry.entities.bullet.ContinuousBulletType;
import mindustry.gen.Bullet;

/**
 * 火焰射线弹药：一个「空」子弹射线 + 一簇密度/颜色/射程可调的小圆粒子特效。
 *
 * 引擎实证（CFR 反编译 Mindustry.jar）：
 *  - ContinuousBulletType 构造：speed=0 / collides=false / hittable=false /
 *    shootEffect=Fx.none / despawnEffect=Fx.none / pierce=true —— 本体不绘制、不移动、不碰撞，
 *    即用户所说的「空子弹」；它是射线类，不是弹丸。
 *  - ContinuousBulletType.applyDamage(): Damage.collideLine(b, team, x, y, rotation,
 *    currentLength(b), ...) —— length 就是射击/判伤距离（calculateRange() 同样返回 length）。
 *    所以「射出长度」直接编辑 length，而不是 speed×lifetime，也不是另造一个粒子群长度字段。
 *  - continuous=false 时 init(Bullet) 里 applyDamage 判伤一次、update() 直接返回 → 一次性射击。
 *  - 同一族的原版 ContinuousFlameBulletType.draw() 用
 *      realLength = Damage.findLength(b, length * mult, ...);
 *      Drawf.flame(..., realLength * lengthWidthPans[i*3], ...);
 *    即 length 同时决定「判伤距离」和「可见火焰长度」。本类的可见火焰是粒子群，
 *    因此同样让粒子群的铺开距离 = length，否则就会出现「判伤变长、显示仍是固定长度」。
 *  - 枪口粒子群原本是 Fx.shootSmallFlame（Fx.java:1717）：
 *      Draw.color(Pal.lightFlame, Pal.darkFlame, Color.gray, e.fin());
 *      Angles.randLenVectors(e.id, 12, e.finpow()*60f, e.rotation, 10f, ...);
 *    密度写死 12、扩散距离写死 60 世界单位、颜色写死三色，完全不读参数；Weapon.java:430
 *    只把 bullet.hitColor 传进 e.color，也无法单独控制三色渐变。
 *
 * 本类把密度、三色、铺开长度做成可编辑/可跟随字段，shootEffect 的 renderer 每次都读取
 * 字段当前值（不是捕获构造时的常量），所以编辑器里改 length / flameParticles /
 * flameColor* 后，游玩时喷出的特效立即跟着变。
 *
 * 注意：json 里千万不要写 shootEffect（例如 "shootSmallFlame"），否则引擎反序列化会把本类
 * 构造设好的 Effect 覆盖回原版硬编码版本，密度/颜色又会失效。
 */
public class FlameRayBulletType extends ContinuousBulletType {

   /** 一次喷出的小圆粒子个数（密度）。原版 Fx.shootSmallFlame 固定 12。 */
   public int flameParticles = 12;
   /** 粒子三色渐变（由近到远 / 由生到灭）：原版固定 lightFlame / darkFlame / gray。十六进制，可带 alpha。 */
   public String flameColorFrom = "ffdd55";
   public String flameColorMid = "db401c";
   public String flameColorTo = "b4b4b4";

   /** 当前帧粒子群应铺开的最大世界距离。
    *  length 决定射程（判伤 + 显示），finpow() 只是原版 Fx.shootSmallFlame 的出场动画进度。
    *  预览与运行时校验共用此公式，保证「改 length → 判伤和显示一起改」。 */
   public static float flameSpreadLength(float length, float finpow) {
      float p = finpow < 0.0f ? 0.0f : (finpow > 1.0f ? 1.0f : finpow);
      return Math.max(1.0f, length) * p;
   }

   /** 特效创建/绘制的裁剪范围必须覆盖整条射线，否则长火焰在枪口离屏时会被整体裁掉
    *  （Effect.create() 用 clip 判断相机范围，EffectState.clipSize() 也返回它）。 */
   public static float flameClip(float length) {
      return Math.max(80.0f, Math.max(1.0f, length) * 1.05f);
   }

   public FlameRayBulletType() {
      // 一次性空射线：init() 判伤一次，update() 不再持续判伤；length 即「射出长度」。
      this.continuous = false;
      this.length = 60.0f;
      this.lifetime = 10.0f;

      this.shootEffect = new Effect(32.0f, 80.0f, e -> {
         Color from = safeColor(this.flameColorFrom, "ffdd55");
         Color mid = safeColor(this.flameColorMid, "db401c");
         Color to = safeColor(this.flameColorTo, "b4b4b4");
         Draw.color(from, mid, to, e.fin());

         int count = Math.max(1, this.flameParticles);
         // 与原版同构：沿发射方向 ±10° 扇形扩散。第三个参数由写死的 60 改为 length ——
         // length 既是 Damage.collideLine 的判伤距离，也是可见火焰的喷射长度。
         Angles.randLenVectors(e.id, count, flameSpreadLength(this.length, e.finpow()),
            e.rotation, 10.0f,
            (x, y) -> Fill.circle(e.x + x, e.y + y, 0.65f + e.fout() * 1.5f));
         Draw.color();
      }).followParent(false);
   }

   /** Bullet.add() 会调用 type.init(b)（Bullet.java:737），且发生在 Weapon.java:430
    *  创建 shootEffect 之前，所以在这里按最新 length 调整裁剪范围最稳妥。
    *  内联 JSON 弹药不会走 ContentLoader 的无参 init()（ContentParser 只注册根内容），
    *  因此不能把这段逻辑放进 init()。 */
   @Override
   public void init(Bullet b) {
      super.init(b);
      if (this.shootEffect != null) {
         this.shootEffect.clip = flameClip(this.length);
      }
   }

   /** 12/3(17) 射线类统一关掉引擎圆光：ContinuousBulletType 没覆写 drawLight，
    *  默认会沿飞行轨迹发一圈 Pal.powerLight（冷白）圆光，和火焰的颜色对不上，也不受面板控制。 */
   @Override
   public void drawLight(Bullet b) {
   }

   private static Color safeColor(String hex, String def) {
      // arc 的 Color.valueOf 对非法 hex 不抛异常：Character.digit 返回 -1 会算出负颜色分量，
      // 所以必须先自己校验格式，否则 try/catch 兜不住，粒子群会变成黑色/怪色。
      String h = hex == null ? "" : hex.trim();
      if (h.startsWith("#")) h = h.substring(1);
      boolean ok = h.length() == 6 || h.length() == 8;
      if (ok) {
         for (int i = 0; i < h.length(); i++) {
            if (Character.digit(h.charAt(i), 16) < 0) {
               ok = false;
               break;
            }
         }
      }
      try {
         return Color.valueOf(ok ? h : def);
      } catch (Throwable ignored) {
         return Color.valueOf(def);
      }
   }
}
