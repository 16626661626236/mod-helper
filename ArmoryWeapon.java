package newtest;

import arc.Events;
import arc.graphics.g2d.Draw;
import arc.math.Angles;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.EmptyBulletType;
import mindustry.entities.units.WeaponMount;
import mindustry.game.EventType;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.type.UnitType;
import mindustry.type.Weapon;

/**
 * 兵工厂 —— 一件「贴图为空、不耗资源、出生即开始制造」的**武器**，不是弹药，也不是方块。
 *
 * 用户 11/15 定性：
 *   「不是方块，这是武器的一种，借鉴了单位制造厂的功能」
 *   「一开始就制造，制造出单位还需要时间」「这里不存在制造速率 / 为什么还有弹药标签」
 *   → 参数只要两个：制造单位 + 制造速率；制造速率(帧) 就是"造出一件要花多少帧"，
 *     这段时间里画的就是制造过程动画，走完正好出货。
 *
 * 为什么不再用 BulletType.spawnUnit（旧方案，已否决）：
 *   spawnUnit 是"子弹把单位生出来"——必须有一颗弹药/弹体，于是弹药页里多出一条"弹药"、
 *   弹药配置页里出现 伤害/寿命/击中效果 这些和制造毫无关系的参数，制造速率还落在武器行。
 *   原版把"不发射东西的武器"做成一类独立的 Weapon 子类，照这个来：
 *     · mindustry/type/weapons/BuildWeapon      —— 建造武器（不开火，只干活）
 *     · mindustry/type/weapons/MineWeapon       —— 挖矿武器
 *     · mindustry/type/weapons/RepairBeamWeapon —— 维修光束武器
 *   它们都没有"弹药"，参数是自己的字段。本类同样，weapons[] 里写：
 *     { "type": "newtest.ArmoryWeapon", "x": 8, "y": 0, "reload": 40, "spawnUnit": "toxopid" }
 *   没有 bullet、没有弹药文件、没有贴图。
 *
 * 引擎事实（反编译游戏真 jar jre/desktop.jar）：
 *   · UnitEntity.update 每帧 mount.mounts → mount.weapon.update(this, mount)（无条件调用，不看目标/指令）
 *   · Weapon.update / draw / drawOutline 都是 public 可覆写（javap 实证）
 *   · WeaponMount 有 reload、heat（float）可用
 *   · Drawf.construct(x,y,region,rotation,progress,alpha,time) 走 Shaders.build，
 *     = 原版 Reconstructor / UnitSpawnAbility 的建造动画
 *
 * 节奏：出生当帧就开工（mount.heat=0 开始累积），走满 reload 帧造出一件，
 *       然后立刻开始下一件（逐件连续制造），全程不看目标、不看指令、不耗资源。
 */
public class ArmoryWeapon extends Weapon {
   /** 制造出来的单位。 */
   public UnitType spawnUnit;

   /**
    * 11/15 新增（纯加法）：武器行右侧那一格「快捷键」字符，json 字段名就是 hotkey。
    * 桌面按下这个键、或在聊天里只打这一个字符（手机版）→ 翻转 {@link #holdSpawn}。
    * 是普通 String 字段，引擎 ContentParser 的 readFields 会按字段名自动读，不需要自定义解析。
    */
   public String hotkey = "";

   /**
    * 11/15 新增（纯加法）：暂停出货开关（本队所有兵工厂武器共用，默认关）。
    * 只拦"最后生成单位"这一步：制造速率、制造进度、制造特效全部照常跑完再清零重来，
    * 就是不把单位放进世界（用户原话："不直接阻止制造"）。范围见 {@link #spawnHeld}。
    */
   public static boolean holdSpawn;

   public ArmoryWeapon() {
      super();
      setup();
   }

   public ArmoryWeapon(String name) {
      super(name);
      setup();
   }

   private void setup() {
      // 没有贴图、没有弹药：既不画炮管，也不发射任何弹体。
      this.display = true;          // 仍要被 draw 调用，好画制造过程动画
      this.rotate = false;           // 不跟目标转
      this.controllable = false;     // 不接受玩家/控制器指令
      this.mirror = false;
      this.autoTarget = false;
      this.useAttackRange = false;
      this.alwaysShooting = false;   // 不需要：update 被完全覆写，根本不看目标
      this.continuous = false;       // 绝不带 continuous（旧方案崩溃根因）
      // 11/15 补：reload 必须给个像样的默认值。Weapon 基类默认 reload = 1 帧，
      // 兵工厂若没写速率就会**每帧造一台**（看起来「没有建造速率」）。默认 60 帧 = 1 秒 1 台。
      this.reload = 60.0f;
      this.x = 0.0f;
      this.y = 0.0f;
      this.shootX = 0.0f;
      this.shootY = 0.0f;
      // 占位弹体：引擎个别地方会读 weapon.bullet（统计/兜底），给个占位防 NPE。
      // 11/15 实测修正：BulletType 构造会往 Vars.content.bullets() 自注册，每 new 一次就给「弹药」列表
      // 多塞一条无名弹药（探针 JP1 实测 213→214）。所以这里借用原版 Bullets.placeholder，
      // 绝不新增内容；只有在内容还没加载（placeholder 为 null）时才退化成一枚进程内共享的空弹体。
      this.bullet = placeholderBullet();
      // 11/15 新增（纯加法）：装上「暂停出货」快捷键监听（幂等，只挂一次；桌面按键 + 手机版聊天字符）。
      ArmoryHotkey.install();
   }

   /** 引擎个别地方会读 weapon.bullet（统计/兜底）：借用原版 placeholder，绝不在 Vars.content 里新增弹药。 */
   private static BulletType fallbackBullet;

   private static BulletType placeholderBullet() {
      if (mindustry.content.Bullets.placeholder != null) {
         return mindustry.content.Bullets.placeholder;
      }
      if (fallbackBullet == null) {
         fallbackBullet = new EmptyBulletType();
      }
      return fallbackBullet;
   }

   /** 不受控制地一直制造：不看目标、不看射界、不看指令。制造速率 = reload（造一件要多少帧）。 */
   @Override
   public void update(Unit unit, WeaponMount mount) {
      UnitType toSpawn = this.spawnUnit;
      if (toSpawn == null) {
         mount.heat = 0.0f;
         mount.warmup = 0.0f;
         mount.reload = 0.0f;
         return;
      }

      mount.rotation = unit.rotation;   // 无贴图，只用它算炮口坐标

      // 本件已经造了多少帧（heat）；造满 reload 帧就出一件，然后从 0 开始下一件。
      mount.heat += Time.delta;
      float total = Math.max(this.reload, 1.0f);
      mount.warmup = Math.min(mount.heat / total, 1.0f);
      mount.reload = 0.0f;

      if (mount.heat >= total) {
         mount.heat = 0.0f;
         mount.warmup = 0.0f;
         // 11/15 新增（纯加法）：暂停出货时只跳过"放进世界"这一步，heat 清零、下一件从头开始造，
         // 所以制造过程/特效完全不受影响，只是不出货。
         if (!spawnHeld(unit)) {
            spawn(unit, mount, toSpawn);
         }
      }
   }

   /**
    * 该不该在这最后一步扣住单位：开关打开 + 这台单位属于玩家自己所在的队伍。
    *
    * 严格条件（11/15 用户确认"仅限该玩家"）：
    *   · 没有本机玩家（服务器/无玩家上下文）时一律**不抑制**，宁可不生效也不误伤别人；
    *   · 只有 {@code unit.team == Vars.player.team()} 才抑制，别的队伍（AI、其它玩家队伍）完全不受影响。
    * 粒度说明：引擎的单位只带 team，没有"这单位属于哪个玩家"的归属字段，
    *   所以"仅限该玩家"在本引擎能表达的最大精度就是"该玩家所在队伍"，同队其它玩家的兵工厂也会一起停。
    */
   public static boolean spawnHeld(Unit unit) {
      if (!holdSpawn) return false;
      if (Vars.player == null || unit == null) return false;
      return unit.team == Vars.player.team();
   }

   /** 造完出货：写法与引擎 UnitSpawnAbility 一致（create → set → rotation → add → notifyUnitSpawn）。 */
   protected void spawn(Unit unit, WeaponMount mount, UnitType toSpawn) {
      if (Vars.net.client()) {
         return;
      }
      Unit spawned = toSpawn.create(unit.team);
      spawned.set(muzzleX(unit, mount), muzzleY(unit, mount));
      spawned.rotation = mount.rotation;
      Events.fire(new EventType.UnitCreateEvent(spawned, null, null));
      spawned.add();
      Units.notifyUnitSpawn(spawned);
   }

   /**
    * 制造过程动画（纯视觉）：进度 = 本件已造帧数 / 制造速率，走完正好出货。
    * 与引擎原版的两处"造单位特效"逐参数对齐（反编译实证）：
    *   · 单位制造厂 UnitFactory.draw：Drawf.construct(建筑, plan.unit, rotdeg()-90, progress/plan.time, speedScl, time)
    *   · 单位生成能力 UnitSpawnAbility.draw：Draw.draw(Draw.z(), () -> Drawf.construct(x, y, unit.fullIcon,
    *     unit.rotation-90, timer/spawnTime, 1.0f, timer))
    * 本类走的是后者（挂在单位身上的"随身制造能力"），只是把 timer/spawnTime 换成 heat/reload，
    * 所以炮口上出现的组装动画/扫描线/淡入，与原版单位制造厂是同一个 Shaders.build 着色器。
    */
   @Override
   public void draw(Unit unit, WeaponMount mount) {
      UnitType toSpawn = this.spawnUnit;
      // fullIcon 是 UnitType 加载后才生成的图标；内容加载失败时它会是 null，
      // 没有它就进 Drawf.construct 的 Draw.rect(region) 会 NPE（只在渲染层炸，很难查），先挡掉。
      if (toSpawn == null || toSpawn.fullIcon == null) {
         return;
      }
      final float px = muzzleX(unit, mount);
      final float py = muzzleY(unit, mount);
      final float rot = mount.rotation;
      final float progress = Math.min(mount.heat / Math.max(this.reload, 1.0f), 1.0f);
      final float time = Time.time;
      Draw.draw(Draw.z(), () -> Drawf.construct(px, py, toSpawn.fullIcon, rot - 90.0f, progress, 1.0f, time));
   }

   /** 没有贴图，所以不画描边（否则会去读空的 region）。 */
   @Override
   public void drawOutline(Unit unit, WeaponMount mount) {
   }

   float muzzleX(Unit unit, WeaponMount mount) {
      return unit.x + Angles.trnsx(mount.rotation - 90.0f, this.x + this.shootX, this.y + this.shootY);
   }

   float muzzleY(Unit unit, WeaponMount mount) {
      return unit.y + Angles.trnsy(mount.rotation - 90.0f, this.x + this.shootX, this.y + this.shootY);
   }
}
