package newtest;

import arc.Events;
import arc.graphics.g2d.Draw;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.Mover;
import mindustry.entities.Units;
import mindustry.entities.bullet.MissileBulletType;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.Bullet;
import mindustry.gen.Entityc;
import mindustry.gen.Sounds;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.type.UnitType;

/**
 * 兵工厂 —— 一件「贴图为空、不耗任何资源、从生成起就不受控制地开始制造」的武器，
 * 功能上照抄单位制造厂（UnitFactory / Reconstructor），但**不是方块**，是挂在单位身上的 weapons[] 项。
 *
 * 用户定性（11/14 → 11/15，最后一次最关键）：
 *   ① 它不算弹药，更像没有贴图的单位制造厂；
 *   ② 参数只要两个：制造单位（spawnUnit）、制造速率（武器行「制造速率(帧)」= weapon.reload）；
 *   ③ 不是射击武器、不需要开火，是从生成开始就不断制造单位的工厂武器；
 *   ④ **不是当帧就出货**：一开始就在制造，但"制造出一个单位需要时间" —— 这段时间就是 buildTime，
 *      期间画和单位制造厂一样的制造过程动画（Drawf.construct），造完了单位才出现在炮口。
 *      所谓"没有延迟"指的是不等目标、不等指令、不等资源，出生即动工；不是"点一下就立刻出货"。
 *
 * 「不等目标、一直造」靠武器节点 alwaysShooting:true + controllable:false
 *   （见 AmmoEditorUI.applyArmoryWeaponFlags，打包兜底 ModMaker.ensureArmoryWeapons）：
 *   引擎实证（反编译游戏真 jar jre/desktop.jar 的 mindustry/type/Weapon.java）
 *     · L70  public boolean alwaysShooting = false;
 *     · L309 if (alwaysShooting) mount.shoot = true;                     ← 每帧压掉目标判定
 *     · L355 开火条件里 (alwaysShooting || Angles.within(...shootCone))  ← 绕过射界要求
 *   UnitEntity.update 每帧无条件 mount.weapon.update(this, mount) → 单位一出生武器就按 reload 帧持续动工。
 *
 * 「不耗资源」：它是武器不是方块，本身没有任何物品/电力消耗（原版 UnitFactory 才要铜/硅）。
 *
 * 「贴图为空」：武器没有 sprite 就什么都不画；子弹这边也**必须**返回一颗非 null 的载体子弹，
 *   因为 Weapon.bullet() 拿 create() 的返回直接喂 handleBullet()，旧版 spawnUnit 分支 return null
 *   时若武器带 continuous:true 就会 `bullet.aimX = ...` 空指针崩游戏
 *   （用户崩溃日志：Cannot assign field "aimX" because "bullet" is null / Weapon.handleBullet:546）。
 *   这颗载体子弹就是"正在制造中的那一个件"：不碰撞、不伤害、无声、不移动，寿命 = buildTime。
 *
 * 「制造过程动画」：draw() 用 Drawf.construct（= 原版 Reconstructor / UnitSpawnAbility 用的同一函数，
 *   Shaders.build）画建造圈 + 被造单位图标，进度 = 已制造时间 / buildTime。
 *   动画走完（子弹寿命到点）→ engine 调 despawned() → 单位真正出场，一个件的节奏由此确定。
 *
 * 兼容：类名与构造不变 —— 已生成的 111111111-bullet_*.json 里 type 写的就是本类名。
 */
public class SpawnUnitBulletType extends MissileBulletType {
   /** 单件制造时间，帧。默认 20 帧 ≈ 0.33 秒；可在弹药 json 里手填 "buildTime"。制造动画就用这个时长。 */
   public float buildTime = 20.0F;

   /** 反序列化入口：ContentParser.make(Class) 固定取无参构造（ContentParser.java L1298-1302），必须保留。 */
   public SpawnUnitBulletType() {
      this(3.0F, 10.0F);
   }

   public SpawnUnitBulletType(float speed, float damage) {
      super(speed, damage, "missile");
      // 载体子弹只代表"正在制造的那一件"：不碰撞、不移动、不伤害、不出声、不留尾迹
      this.collides = false;
      this.collidesAir = false;
      this.collidesGround = false;
      this.absorbable = false;
      this.hitSize = 0.0F;
      this.hitEffect = Fx.none;
      this.despawnEffect = Fx.none;
      this.shootEffect = Fx.none;
      this.smokeEffect = Fx.none;
      this.hitSound = Sounds.none;
      this.keepVelocity = false;
      this.homingPower = 0.0F;
      this.trailChance = 0.0F;
      this.scaleLife = false;
      this.lifetime = 20.0F;
   }

   /**
    * 开火 = 动工：返回一颗代表本件产品的载体子弹，寿命 = buildTime。
    * 单位不在这里出现（用户 11/15：制造出单位还需要时间），造完在 despawned() 里出货。
    * 没填制造单位时什么都不做（返回 null = 这个类型等于空）。
    */
   @Override
   public Bullet create(Entityc owner, Entityc shooter, Team team, float x, float y, float angle, float damage,
                        float velocityScl, float lifetimeScl, Object data, Mover mover, float aimX, float aimY, Teamc target) {
      UnitType toSpawn = this.spawnUnit;
      if (toSpawn == null) {
         return null;
      }

      // 把 spawnUnit 临时摘掉，让父类走正常子弹创建流程（否则父类 spawnUnit 分支直接 return null → 崩溃）
      Bullet bullet;
      this.spawnUnit = null;
      try {
         bullet = super.create(owner, shooter, team, x, y, angle, 0.0F, velocityScl, lifetimeScl, data, mover, aimX, aimY, target);
      } finally {
         this.spawnUnit = toSpawn;
      }
      if (bullet == null) {
         return null;
      }
      bullet.time = 0.0F;
      bullet.lifetime = Math.max(this.buildTime, 1.0F);
      bullet.keepAlive = false;
      return bullet;
   }

   /** 制造过程动画：原版单位制造厂/UnitSpawnAbility 的同款 Drawf.construct，进度 = 已造时间 / buildTime。 */
   @Override
   public void draw(Bullet b) {
      UnitType toSpawn = this.spawnUnit;
      if (toSpawn == null || b == null) {
         return;
      }
      final float life = Math.max(b.lifetime, 1.0F);
      final float progress = Math.min(b.time / life, 1.0F);
      final float time = b.time;
      Draw.draw(Draw.z(), () -> Drawf.construct(b.x, b.y, toSpawn.fullIcon, b.rotation() - 90.0F, progress, 1.0F, time));
   }

   /**
    * 制造完成：子弹寿命到点被引擎移除（Bullet.remove L843 会调 despawned）→ 单位真正出场。
    * 写法与引擎原生 spawnUnit 分支一致（BulletType.create L783-806）：
    * create → set → rotation → vel → Events.UnitCreateEvent → add → Units.notifyUnitSpawn。
    */
   @Override
   public void despawned(Bullet b) {
      super.despawned(b);
      UnitType toSpawn = this.spawnUnit;
      if (toSpawn == null || b == null || Vars.net.client()) {
         return;
      }
      Unit spawned = toSpawn.create(b.team);
      spawned.set(b.x, b.y);
      spawned.rotation = b.rotation();
      if (toSpawn.missileAccelTime <= 0.0F) {
         spawned.vel.trns(b.rotation(), toSpawn.speed);
      }
      Events.fire(new EventType.UnitCreateEvent(spawned, null, null));
      spawned.add();
      Units.notifyUnitSpawn(spawned);
   }
}
