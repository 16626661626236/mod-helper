package newtest;

import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.ObjectMap;
import mindustry.entities.Mover;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.gen.Bullet;
import mindustry.type.Item;
import mindustry.world.blocks.defense.turrets.PowerTurret;
import mindustry.world.blocks.defense.turrets.PowerTurret.PowerTurretBuild;

/**
 * 11/7 扩展：能量炮塔（PowerTurret 系）多武器运行时类。
 *
 * 原生 PowerTurret 只有 shootType 一个弹种、一个武器；本类让 animSpec 里的
 * layers[i].weapon 与 weapons[] 合并成多门独立武器（各自装填 / 炮口 / 发数 / 物品消耗）。
 * 驱动逻辑复用 TurretBarrel.WeaponRuntime（Java 单继承，只能靠接口 + 组合共用）。
 *
 * 【11/7 内建分贴图】DrawTurretBarrel 已泛化（不再强转 TurretBarrel，animSpec 通过
 * 反射按 class 缓存取），故本类也用它作 drawer ⇒ 底座/炮管/镜像的层级改动对能量炮塔
 * 同样生效。javap/源码实证：PowerTurret 原本就只用 Turret 构造里的 new DrawTurret()，
 * 没有额外 parts/basePrefix，换 drawer 不会丢原版渲染；无内建层时绘制路径逐字保持旧顺序。
 *
 * ammoTypes 是可选字段：与 ItemTurret.ammoTypes 同类型同结构，ContentParser 可按
 * ObjectMap<Item,BulletType> 解析；填了它，各门武器才能用 ammo 名取到不同 BulletType。
 * 未配置时所有武器退回 peekAmmo()（PowerTurretBuild 返回 shootType）。
 */
public class TurretPowerBarrel extends PowerTurret {
   public String animSpec = "";
   /** 可选：给每门独立武器配不同弹种（物品名 → BulletType）。 */
   public ObjectMap<Item, BulletType> ammoTypes = new ObjectMap<>();
   /** 11/7 再扩：每门武器自带的独立子弹（ContentParser 解析 BulletType[]），索引 = animSpec weapon.bulletIndex。 */
   public BulletType[] weaponBullets = new BulletType[0];

   /** 12/4 用户需求：探测范围（世界单位，以炮塔为圆心的索敌半径）；0 = 不启用，沿用原版 range() 索敌。 */
   public float detectRange = 0f;
   /** 12/4：探测范围是否跟随当前弹药的最大射程（开 = 忽略 detectRange，取本炮塔当前弹药最远的那颗）。 */
   public boolean detectRangeByAmmo = false;

   /** 探测范围功能是否启用（两者都关 = 原版行为逐字不变）。 */
   public boolean detectEnabled() {
      return detectRange > 0f || detectRangeByAmmo;
   }

   /** 12/4(2)：固定射程（世界单位，1 格 = 8），0 = 关闭；与 TurretBarrel 同口径。 */
   public float fixAmmoRange = 0f;
   /** 12/4(2)：「是否固定所有弹药射程」开关（开 + 值 > 0 才生效）。 */
   public boolean fixAmmoRangeEnabled = false;

   /** 固定射程是否生效（最终射程的最高优先级来源，压过弹药数据在炮塔处的进一步更新）。 */
   public boolean fixRangeOn() {
      return fixAmmoRangeEnabled && fixAmmoRange > 0f;
   }

   public TurretPowerBarrel(String name) {
      super(name);
      this.drawer = new DrawTurretBarrel();
      this.buildType = () -> new TurretPowerBarrelBuild();
   }

   public class TurretPowerBarrelBuild extends PowerTurretBuild implements TurretBarrel.WeaponHost {
      TurretBarrel.WeaponRuntime weaponRuntime;

      private TurretBarrel.WeaponRuntime weapons() {
         if (weaponRuntime == null) {
            TurretPowerBarrel block = (TurretPowerBarrel) this.block;
            weaponRuntime = TurretBarrel.WeaponRuntime.parse(block.animSpec);
            TurretBarrel.WeaponRuntime.warnMissingBullets(block.animSpec, block.weaponBullets);
         }
         return weaponRuntime;
      }

      /** 12/2：持续射线逐帧跟随炮塔（根因与规则见 BeamTracker）。 */
      final BeamTracker beams = new BeamTracker();

      @Override
      protected void handleBullet(Bullet bullet, float offsetX, float offsetY, float angleOffset) {
         super.handleBullet(bullet, offsetX, offsetY, angleOffset);
         beams.track(bullet, offsetX, offsetY, angleOffset);
      }

      /** 12/3：拆 / 毁时收掉还在场上的光柱（寿命按配置可达上千帧，否则原地继续判伤）。 */
      @Override
      public void onRemoved() {
         for (int i = 0; i < beams.beams.size; i++) {
            Bullet b = beams.beams.get(i).bullet;
            if (b != null && b.isAdded()) b.remove();
         }
         beams.beams.clear();
         super.onRemoved();
      }

      /** 12/3：同 TurretBarrel —— 持续光束的寿命必须等于弹药行里配的 lifetime。
       *  原版 bullet() 在 scaleLife 时会按「子弹长度 / 目标距离」二次缩放寿命，持续子弹的
       *  type.range = max(length, maxRange)，长度越长缩放越小（见 TurretBarrel.bullet 注释）。
       *  这里只对「静止光柱」（BeamTracker.isBeam：continuous 且 speed<=0.01）在创建期间关掉，创建完立即还原；普通子弹、LaserBulletType、火焰射线（FlameRayBulletType，飞行弹）完全不受影响。 */
      @Override
      protected void bullet(BulletType var1, float var2, float var3, float var4, Mover var5) {
         if (var1 == null) {
            // 与未加本覆写时逐字一致：空弹种交给原版（原版自己判 dead / 弹药后直接 return）
            super.bullet(var1, var2, var3, var4, var5);
            return;
         }
         boolean prevScaleLife = var1.scaleLife;
         if (BeamTracker.isBeam(var1)) var1.scaleLife = false;
         // 12/4(2) 固定射程的飞行层：判定层已统一成固定值，这里让弹药真的飞得到那么远；
         // 只在本次 create 期间临时改 lifetime/range，创建完立刻还原（BulletType 全局共享，不能真改）。
         TurretPowerBarrel fixBlock = (TurretPowerBarrel) this.block;
         boolean fixFlight = fixBlock.fixRangeOn();
         float prevLifetime = Float.NaN, prevBulletRange = 0f;
         if (fixFlight) {
            float want = TurretBarrel.WeaponRuntime.fixedFlightLifetime(var1, fixBlock.fixAmmoRange);
            if (want > 0f) {
               prevBulletRange = var1.range;
               prevLifetime = var1.lifetime;
               var1.lifetime = want;
               var1.range = fixBlock.fixAmmoRange;
            }
         }
         try {
            super.bullet(var1, var2, var3, var4, var5);
         } finally {
            var1.scaleLife = prevScaleLife;
            if (!Float.isNaN(prevLifetime)) {
               var1.lifetime = prevLifetime;
               var1.range = prevBulletRange;
            }
         }
      }

      /** PowerTurretBuild.hasAmmo() 恒 true（javap 实证），引擎不会跳过瞄准；这里只保留动画计时。 */
      @Override
      public void update() {
         super.update();
         // 12/2：原版 PowerTurretBuild 同样没有 LaserTurretBuild 那套 bullets 表，连续光束生成后定格。
         beams.update((TurretPowerBarrel) this.block, this, x, y, rotation);
      }

      // 11/8 §18.28：与 TurretBarrel 同步 —— updateShooting() 覆写已删除，100% 原版时序；
      // 子弹通过 peekAmmo() 换成层武器子弹，其余门在 shoot() 里追加。

      /**
       * 11/8 §18.28：把「射哪颗子弹」这一个变量交给原版，其余（索敌/转向/冷却/特效）全原版。
       * PowerTurretBuild.peekAmmo() 原本返回 shootType，这里优先返回第 1 门层武器的内联子弹。
       */
      @Override
      public BulletType peekAmmo() {
         TurretBarrel.WeaponRuntime rt = weapons();
         if (rt != null && rt.weapons.size > 0) {
            TurretPowerBarrel block = (TurretPowerBarrel) this.block;
            BulletType bt = TurretBarrel.WeaponRuntime.resolveBullet(
               rt.weapons.first(), block.weaponBullets, block.ammoTypes, null);
            if (bt != null) return bt;
         }
         return super.peekAmmo();
      }

      /** 一次 shoot 打所有门：每门自己那颗子弹 + 自己的开火点，仍走原版 bullet()。
       *  11/8：炮口序列由 WeaponRuntime.planShot() 统一展开（成对镜像武器按同时/交替射击）。 */
      @Override
      protected void shoot(BulletType type) {
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         TurretBarrel.WeaponRuntime rt = weapons();
         if (rt == null || rt.weapons.size == 0) {
            super.shoot(type);
            return;
         }
         for (TurretBarrel.WeaponRuntime.Shot s : rt.planShot()) {
            BulletType bt = TurretBarrel.WeaponRuntime.resolveBullet(
               s.w, block.weaponBullets, block.ammoTypes, type);
            if (bt != null) {
               // 12/4：探测范围/固定射程启用后，这一门的弹药够不到目标就不打（其它够得到的门照常打）。
               if (block.fixRangeOn() || block.detectEnabled()) {
                  float reach = reachOf(s.w, bt);
                  if (reach > 0f && Mathf.dst(this.x, this.y, this.targetPos.x, this.targetPos.y) > reach) continue;
               }
               this.bullet(bt, s.x, s.y, 0f, null);
            }
         }
      }

      /** 11/8 §18.28：内联子弹的 reloadMultiplier 若为 0，会让原版冷却永不增长（同 TurretBarrel）。 */
      @Override
      protected float ammoReloadMultiplier() {
         float m = super.ammoReloadMultiplier();
         return m > 0.0001f ? m : 1f;
      }

      /** 12/4：探测半径（世界单位）。0 = 未启用，索敌走原版。 */
      float detectRadius() {
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         if (block.detectRangeByAmmo) return maxAmmoRange();
         return block.detectRange > 0f ? block.detectRange : 0f;
      }

      /**
       * 12/4：本炮塔「当前弹药」的最大射程（世界单位，0 = 现在一颗能打的弹都没有）。
       * 「当前」= 此刻真正能打出去的那颗：主弹位（第一门内联子弹 / shootType）+ 各门武器此刻手里的弹
       * （自带子弹 / 绑定的物品弹种 / 绑定的液体弹），不把「配过但没在用」的弹药算进来。
       * 各门武器自己填了 range（超控射程）的按它算。能量/激光炮塔不消耗弹药，所以这些弹恒为当前。
       */
      float maxAmmoRange() {
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         // 12/4(2)：固定射程生效时，所有弹药的最大射程就是那个固定值。
         if (block.fixRangeOn()) return block.fixAmmoRange;
         float max = 0f;
         BulletType peek = peekAmmo();
         if (peek != null) max = peek.range;
         TurretBarrel.WeaponRuntime rt = weapons();
         if (rt != null && rt.weapons != null) {
            for (int i = 0; i < rt.weapons.size; i++) {
               TurretBarrel.WeaponDef w = rt.weapons.get(i);
               if (w.range > 0f) max = Math.max(max, w.range);
               BulletType own = TurretBarrel.WeaponRuntime.resolveBullet(w, block.weaponBullets, block.ammoTypes, null);
               if (own == null) own = peek;
               if (own != null) max = Math.max(max, own.range);
            }
         }
         return max;
      }

      /** 12/4：索敌半径改用探测半径；未启用时逐字走原版（含 trackingRange 补瞄/治疗分支）。 */
      @Override
      protected void findTarget() {
         float det = detectRadius();
         if (det <= 0f) {
            super.findTarget();
            return;
         }
         this.target = findEnemy(det);
         if (this.target == null && this.canHeal()) {
            this.target = Units.findAllyTile(this.team, this.x, this.y, det, b -> b.damaged() && b != this);
         }
      }

      /** 12/4：启用后 canShoot 改用弹药真实射程 → 探测范围内但超出弹药射程时只识别不射击。 */
      @Override
      public float range() {
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         // 12/4(2)：固定射程优先级最高 —— 直接接管最终射程，压过弹药 rangeChange 与探测范围口径。
         if (block.fixRangeOn()) return block.fixAmmoRange;
         float base = super.range();
         if (!block.detectEnabled()) return base;
         return Math.max(base, maxAmmoRange());
      }

      /** 12/4(2)：这一门武器的最终射程 —— ① 炮塔固定射程 > ② 本门射程超控 > ③ 本门弹药射程。 */
      float reachOf(TurretBarrel.WeaponDef w, BulletType bt) {
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         if (block.fixRangeOn()) return block.fixAmmoRange;
         if (w != null && w.range > 0f) return w.range;
         return bt != null ? bt.range : 0f;
      }

      @Override
      public boolean weaponHasTarget() {
         return this.target != null;
      }

      @Override
      public float weaponStep() {
         return delta() * baseReloadSpeed() * ammoReloadMultiplier();
      }

      @Override
      public float weaponBasePeriod() {
         return ((TurretPowerBarrel) this.block).reload;
      }

      @Override
      public boolean weaponTargetValid(TurretBarrel.WeaponDef w) {
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         BulletType b = TurretBarrel.WeaponRuntime.resolveBullet(
            w, block.weaponBullets, block.ammoTypes, peekAmmo());
         return TurretBarrel.WeaponRuntime.targetValid(w, this.target, this.dst(this.target), b,
            block.fixRangeOn() ? block.fixAmmoRange : 0f);
      }

      /**
       * 层武器发射口：局部坐标 + 相对角（与原版 TurretBuild.bullet 同源），
       * 并临时置 consumeAmmoOnce 以绕开「主弹药为空就不发射」的原版门禁。
       */
      private void weaponShoot(BulletType type, float xOffset, float yOffset, float angleOffset) {
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         boolean prev = block.consumeAmmoOnce;
         block.consumeAmmoOnce = true;
         try {
            this.bullet(type, xOffset, yOffset, angleOffset, null);
         } finally {
            block.consumeAmmoOnce = prev;
         }
      }

      @Override
      public boolean weaponFire(TurretBarrel.WeaponDef w) {
         if (w.noAttack) return false;
         TurretPowerBarrel block = (TurretPowerBarrel) this.block;
         BulletType type = TurretBarrel.WeaponRuntime.resolveBullet(
            w, block.weaponBullets, block.ammoTypes, peekAmmo());
         if (type == null) return false;
         // 12/1(4)：同时射击按颗数叠加扣资源 —— 先算本发弹种，再按弹数消耗。
         // 12/1(7)：附加消耗随弹药行走 —— 顺带带出这颗/这几颗要扣的电力与热量。
         float[] cost = new float[2];
         BulletType[] types = TurretBarrel.WeaponRuntime.shotBullets(w, type, block.weaponBullets, cost);
         // 内联子弹=自带弹药，不吃资源门槛；作弊模式只判不扣（同原版 useAmmo）。
         if (!TurretBarrel.WeaponRuntime.selfAmmo(w, block.weaponBullets)
             && !TurretBarrel.WeaponRuntime.consume(w, this.items, this.liquids, this.power, cheating(),
                block.heatRequirement > 0f ? this.heatReq : -1f, types.length, cost[0], cost[1])) {
            return false;
         }
         float wx = (w.fireX + w.shootX) * 0.25f;
         float wy = (w.fireY + w.shootY) * 0.25f - TurretBarrel.WeaponRuntime.recoilPullback(w);
         float[] angs = TurretBarrel.WeaponRuntime.shotAngles(w, 0.0F);
         for (float a : angs) {
            for (BulletType bt : types) {
               if (bt == null) continue;
               weaponShoot(bt, wx, wy, a);
               if (w.mirror) weaponShoot(bt, -wx, wy, a);
            }
         }
         return true;
      }

   }
}
