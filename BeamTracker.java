package newtest;

import arc.math.Angles;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.ContinuousBulletType;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.world.blocks.defense.turrets.Turret;

/**
 * 12/2：炮塔「持续射线」逐帧锚定。
 *
 * 【根因】引擎只在 ContinuousTurret$ContinuousTurretBuild（第 109-142 行 updateTile/updateBullet）
 * 和 LaserTurret$LaserTurretBuild（第 75-91 行）里维护 bullets 表、每帧把光束钉回炮口并按
 * TurretBuild.rotation 重新定向；Turret$TurretBuild.handleBullet 是空实现，ItemTurret /
 * PowerTurret 的 Build 完全没有这套表。而 ContinuousBulletType 在构造里就把 speed 设为 0
 * （ContinuousBulletType.java:28），子弹自己永远不动 ⇒ 生成时那一刻的 x/y/rotation 就是它的
 * 全部生命周期姿态：炮塔转向时光束停在原地不跟，只会隔一个 reload 多留下一根新的定格光束。
 *
 * 【做法】完全照抄 LaserTurretBuild 的同一套规则（不改原版任何判据）：
 *   handleBullet 记下 (offsetX, offsetY, angleOffset)；
 *   每帧 update 时用 x/y + Angles.trns(rotation - 90, shootX + offsetX, shootY + offsetY)
 *   把子弹放回炮口，rotation 置为 rotation + angleOffset。
 *
 * 只认「停在炮口的持续光束」：ContinuousBulletType 的子类且 continuous=true 且 speed<=0.01。
 * 火焰射线（newtest.FlameRayBulletType：continuous=false、speed=4）是飞行弹，speed>0 时钉住
 * 会让它永远离不开炮口，必须排除。
 */
public class BeamTracker {
   public final Seq<Turret.BulletEntry> beams = new Seq<>();

   /** 只认「停在炮口的持续光束」：continuous=true 且 speed<=0.01。
    *  火焰射线（newtest.FlameRayBulletType 也 extends ContinuousBulletType，但 continuous=false、speed=4）
    *  是飞行弹，绝不能算光束 —— 它必须保持原版按距离缩放寿命，否则射程会变成定长。 */
   public static boolean isBeam(BulletType type) {
      if (!(type instanceof ContinuousBulletType)) return false;
      ContinuousBulletType c = (ContinuousBulletType) type;
      return c.continuous && c.speed <= 0.01F;
   }

   public static boolean isBeam(Bullet bullet) {
      return bullet != null && isBeam(bullet.type);
   }

   public void track(Bullet bullet, float offsetX, float offsetY, float angleOffset) {
      if (!isBeam(bullet)) return;
      // 12/3：同一门武器只留最新一发。持续光束的寿命改成「弹药行里配的 lifetime」之后（可达上千 tick），
      //   reload 期间会同时挂着十几根完全重合的光柱：亮度相加（外沿光晕最明显）、判伤也会成倍叠加。
      //   这里把「更早帧留下的、同一炮口」的旧光柱撤掉；同一帧内的多发（多炮口 / 交替射击）全部保留。
      //   出生时刻记在 BulletEntry.life 上（本类不做原版 shootDuration 倒计时，该字段原本空闲）。
      for (int i = beams.size - 1; i >= 0; i--) {
         Turret.BulletEntry e = beams.get(i);
         if (e.x == offsetX && e.y == offsetY && e.bullet.type == bullet.type && e.life < Time.time) {
            if (e.bullet.isAdded()) e.bullet.remove();
            beams.remove(i);
         }
      }
      beams.add(new Turret.BulletEntry(bullet, offsetX, offsetY, angleOffset, Time.time));
   }

   /** 与 LaserTurretBuild.updateTile 的子弹段逐行同构（不含 shootDuration 倒计时）。 */
   public void update(Turret block, Building owner, float px, float py, float rotation) {
      if (beams.isEmpty()) return;
      beams.removeAll(e -> !e.bullet.isAdded() || e.bullet.type == null || e.bullet.owner != owner);
      for (int i = 0; i < beams.size; i++) {
         Turret.BulletEntry e = beams.get(i);
         float bx = px + Angles.trnsx(rotation - 90F, block.shootX + e.x, block.shootY + e.y);
         float by = py + Angles.trnsy(rotation - 90F, block.shootX + e.x, block.shootY + e.y);
         e.bullet.rotation(rotation + e.rotation);
         e.bullet.set(bx, by);
      }
   }
}
