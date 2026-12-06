package newtest;

import arc.Core;
import arc.math.Angles;
import arc.math.Mathf;
import arc.scene.ui.layout.Table;
import arc.struct.ObjectIntMap;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.io.Reads;
import arc.util.io.Writes;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import mindustry.Vars;
import mindustry.gen.Posc;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.entities.Mover;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.gen.Unit;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.ui.MultiReqImage;
import mindustry.ui.ReqImage;
import mindustry.ui.Styles;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;
import mindustry.world.meta.StatValues;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.blocks.defense.turrets.ItemTurret.ItemTurretBuild;
import mindustry.world.blocks.defense.turrets.ItemTurret.ItemEntry;
import mindustry.world.blocks.defense.turrets.Turret.AmmoEntry;
import mindustry.world.consumers.Consume;
import mindustry.world.consumers.ConsumeItemFilter;
import mindustry.world.modules.ItemModule;
import mindustry.world.modules.LiquidModule;
import mindustry.world.modules.PowerModule;

/**
 * 多炮管炮塔 + 动画分贴图系统。
 *
 * animSpec 格式与 AnimWall 相同（{"layers":[...]}）。
 * layers 中每层可带 "fires":true = 该层是开火炮管：
 *   - fireX/fireY：开火点（像素，1px=0.25 世界单位，与绘图层同坐标系）
 *   - mirror：是否左右镜像再开一炮
 *   - recoil：后坐
 *   每层开火点复用炮塔"当前弹药"弹种（复制粘贴式：同一弹体在各炮口各生成一发）。
 * 无 fires 层时回退旧 barrelCount/barrelSpread/barrelMirror 行为（向后兼容）。
 *
 * 11/7 多武器：animSpec 里两种武器来源会合并成同一份列表，各自独立计时：
 *   - animSpec.layers[i].weapon  = 绑定某个分贴图层的一门独立武器（11/7 初版）
 *   - animSpec.weapons[]         = 不绑定分贴图的独立武器列表（11/7 扩展）
 *   WeaponDef 字段：ammo / reload / shots / fireX / fireY / mirror / ammoPerShot
 *                   / bulletIndex / resource / resourceType。
 *   - 【11/7 再扩：每门独立子弹】编辑器给武器写 bullet（子弹定义 json），AnimEditUI 编译时
 *     按武器顺序收集到顶层 weaponBullets[]，animSpec 的 weapon 节点只留 bulletIndex。
 *     引擎 ContentParser 的 classParsers 注册过 BulletType（且 MultiBulletType 本身就走
 *     readValue(BulletType[].class, ...)），所以 weaponBullets[] 会被解析成真实 BulletType 对象。
 *     resolveBullet 优先取它 → 每门武器射自己那颗子弹；未配置或越界才退回旧 ammoTypes / peekAmmo。
 *   - ammo：引用 ammoTypes（ItemTurret）或自定义 ammoTypes（能量炮塔）里的物品名；
 *     BulletType 未注册为 content，不能按名字 new；留空 = 跟随主炮塔当前装填（peekAmmo）。
 *   - 【11/7 再扩：独立资源】resource + resourceType 与弹种键 ammo 解耦：
 *     resourceType = item(默认) / liquid / power，resource 留空时回退用 ammo 当物品名（旧内容兼容）。
 *     ammoPerShot = 每次触发扣除数量；0 = 不消耗。扣不足本门停火且不重置冷却。
 *     item → ItemModule.remove；liquid → LiquidModule.remove(Liquid,float)；
 *     power → PowerGraph.getBatteryStored()/useBatteries(float)（从电网电池储量扣）。
 *
 * 【11/7 扩：主弹药解耦】javap 实证 TurretBuild.updateTile() 字节码 680 行：
 *   hasAmmo() 为 false 时整块 goto 1011，findTarget / turnToTarget / updateShooting 全都不执行。
 *   所以初版把额外武器挂在 updateShooting() 覆盖里会被"主弹药耗尽"一并拖停。
 *   现在统一改由 update()（每 tick 必跑）驱动；主弹药耗尽且有独立武器时补一次
 *   findTarget()/validateTarget()，让带自身弹药的武器仍能瞄准开火。
 *   update() 每 tick 只调用一次，也规避了 alwaysShooting 时 updateShooting 可能被调两次的边界。
 *   【11/8 崩溃修复】这条补瞄恰好在 peekAmmo()==null 时进入原版 findEnemy()，而原版无条件
 *   读 ammo.unitSort ⇒ 配了独立武器又没装主弹药的炮塔一进图就 NPE 崩服。现由
 *   TurretBarrelBuild.findEnemy(float) 覆写：有主弹药 super 原版、无主弹药走等价 null-safe 索敌。
 *
 * 无 weapon 节点时整条链只有一次空遍历，行为与旧版完全一致。
 */
public class TurretBarrel extends ItemTurret {
   public int barrelCount = 1;
   public float barrelSpread = 12.0F;
   public float barrelY = 0.0F;
   public boolean barrelMirror = true;
   public float barrelOffsetX = 0.0F;
   public float barrelOffsetY = 0.0F;
   public float barrelRotate = 0.0F;

   /**
    * 12/4 用户需求：炮塔「探测范围」——以炮塔为圆心、该值为半径（世界单位）的索敌半径。
    * 探测范围内的敌人算「被识别到」（会瞄准、会转向）；能不能开火还要再过一道「这门武器的弹药打不打得到」。
    * 0 = 不启用（沿用原版 range() 索敌，老内容零变化）。
    */
   public float detectRange = 0f;

   /**
    * 12/4：探测范围是否跟随「当前弹药的最大射程」。
    * 开 = 忽略 detectRange，探测半径取本炮塔当前可发射弹药里最远的那颗（多种弹药多种射程时随配置走）；
    * 关 = 用 detectRange。
    */
   public boolean detectRangeByAmmo = false;

   /** 探测范围功能是否启用（某个值/开关非空）。两者都关 = 原版行为逐字不变。 */
   public boolean detectEnabled() {
      return detectRange > 0f || detectRangeByAmmo;
   }

   /**
    * 12/4(2) 用户需求：固定射程 —— 把这座炮塔「所有弹药」的最终射程统一改写成这个值
    * （世界单位，1 格 = 8）；0 = 关闭。三种炮塔运行时类同口径。
    */
   public float fixAmmoRange = 0f;

   /**
    * 12/4(2)：「是否固定所有弹药射程」开关。开关开 + fixAmmoRange > 0 才生效（值 0 视为没填，不接管）。
    */
   public boolean fixAmmoRangeEnabled = false;

   /**
    * 固定射程是否生效。生效时它是「最终射程」的最高优先级来源：
    * 炮塔 range() 直接返回该值，不再叠加弹药数据在炮塔处的进一步更新
    * （原版 range() = 顶层 range + peekAmmo().rangeChange），也不再看本门武器的射程超控。
    */
   public boolean fixRangeOn() {
      return fixAmmoRangeEnabled && fixAmmoRange > 0f;
   }

   /** 动画描述 JSON（与 AnimWall.animSpec 同格式），由 AnimEditUI 编辑 */
   public String animSpec = "";

   /** layerWeaponsAllInline() 的缓存：hasAmmo 每 tick 都会问，不能每 tick 重新解析 animSpec。 */
   private boolean inlineWeaponsCached, inlineWeaponsOnly;

   /** layerWeaponsPoolFree() 的缓存（同上：hasAmmo/init 都要问）。 */
   private boolean poolFreeCached, poolFreeOnly;
   /** layerWeaponsUnbound() 的缓存（裸 ammoTypes 是否按表驱动）。 */
   private boolean unboundCached, unboundOnly;
   /** layerWeaponsAnyFree() 的缓存（门禁剔除用）。 */
   private boolean anyFreeCached, anyFreeOnly;

   /**
    * 11/7 再扩：各门独立武器的子弹定义数组。由 ContentParser 解析（BulletType.class 有 classParser），
    * 索引与 AnimEditUI.collectWeaponBullets() 生成的 animSpec weapon.bulletIndex 一一对应。
    * 不配独立子弹时保持空数组，旧内容完全不受影响。
    */
   public BulletType[] weaponBullets = new BulletType[0];

   /**
    * 11/30：液体/气体弹药表（炮塔顶层 liquidAmmoTypes，键=液体名、值=子弹）。
    * 引擎的 ammoTypes 是 ObjectMap&lt;Item,BulletType&gt;，只认物品，液体塞进去会报
    * 「No item found with name 'water'」；所以液体/气体并列存这张表，结构照抄 ammoTypes。
    * 键用 String，零依赖内容表解析（子弹照常按 type 生成）。
    */
   public ObjectMap<String, BulletType> liquidAmmoTypes = new ObjectMap<>();

   /**
    * 11/30(2)：「资源=空」的免费弹药行（固体弹药表里按表内顺序排列的一维数组）。
    * 引擎 ammoTypes 的键必须是真实物品名，空资源行塞不进去（No item found with name ''），
    * 所以单列这张数组表：下标 0 = 生效的那一条，下标 1.. = 休眠（永不发射，界面灰字标注）。
    * 运行时只给「本门既没有自带子弹、也没有弹种名」的武器兜底，已配置弹种的武器一律不受影响。
    */
   public BulletType[] freeAmmoTypes = new BulletType[0];

   /**
    * 12/1(6)：免费弹药（资源=空）每条的使用方式，与 freeAmmoTypes 下标一一对应：
    * ""=不使用（默认）/ seq=依次 / sim=同时 / rand=随机。数组缺省或过短一律按「不使用」。
    */
   public String[] freeAmmoModes = new String[0];

   /** 12/1(7)：免费弹药每条的「每发电力/热量」，与 freeAmmoTypes 同序（缺省/短了 = 0）。 */
   public float[] freeAmmoPower = new float[0];
   public float[] freeAmmoHeat = new float[0];

   /**
    * 12/1(8)：自动选弹要用的每行数量（编辑器 compileAmmoRows 已写出，之前运行时没字段、被当成未知键跳过）。
    * 键=物品名，值=「1 个资源能打多少发」（缺省 1）。
    */
   public ObjectIntMap<String> ammoShots = new ObjectIntMap<>();
   /** 键=液体/气体名，值=「每发扣多少单位」（缺省 1）。 */
   public ObjectIntMap<String> liquidAmmoAmounts = new ObjectIntMap<>();

   /**
    * 12/1(9)：整张弹药表逐行下发（含主行与同资源的第 2 条起），不再依赖武器节点 ammo 是否绑到资源。
    * 编辑器按表内顺序写，五张数组同下标：资源名（""=空）/子弹/使用方式/每发电力/每发热量。
    * 运行时按当前挑中的资源筛出本资源的行，用同一套四档派发 —— 武器没绑 ammo 时也不会丢行。
    */
   public String[] ammoTableRes = new String[0];
   public BulletType[] ammoTableBullets = new BulletType[0];
   public String[] ammoTableModes = new String[0];
   public float[] ammoTablePower = new float[0];
   public float[] ammoTableHeat = new float[0];
   /** 12/2：每行归属的武器（与 ammoTableBullets 同序）。空串 = 炮塔级共用，老内容零变化；
    *  非空 = 该武器的 key（图层名，如 "top" 或 "top#barrel"），只有这门武器能选这一行（每门武器各自一张独立弹药表）。 */
   public String[] ammoTableOwner = new String[0];
   /** 12/2：每行的「1 个资源给多少发 / 每发多少单位」原始值（与 ammoTableBullets 同序）；
    *  缺省 = 回退 ammoShots / liquidAmmoAmounts（老内容零变化）。 */
   public int[] ammoTableCount = new int[0];

   /** 是否配了「编辑器弹药表」—— 以逐行下发数组或液体/空资源表为准。
    *  旧内容只有裸 ammoTypes（没走编辑器弹药表）时：若层武器全都没绑子弹/资源
    *  （只剩 useRes 开关、弹种名丢失），仍按表驱动 —— 否则 0 资源时被原版门禁卡死，正是「空弹条不打」。 */
   public boolean hasTableAmmo() {
      return (ammoTableBullets != null && ammoTableBullets.length > 0)
         || liquidAmmoTypes.size > 0
         || (freeAmmoTypes != null && freeAmmoTypes.length > 0)
         || (ammoTypes.size > 0 && layerWeaponsUnbound());
   }

   /** 层武器存在、但没有任何一门绑了内联子弹或弹种名（资源/子弹配置全空）→ 使用炮塔级弹药表。 */
   private boolean layerWeaponsUnbound() {
      if (unboundCached) return unboundOnly;
      unboundCached = true;
      unboundOnly = false;
      if (animSpec == null || animSpec.trim().isEmpty()) return false;
      WeaponRuntime rt = WeaponRuntime.parse(animSpec);
      if (rt.weapons.size == 0) return false;
      for (int i = 0; i < rt.weapons.size; i++) {
         WeaponDef w = rt.weapons.get(i);
         if (w.bulletIndex >= 0) return false;
         if (w.ammo != null && !w.ammo.trim().isEmpty()) return false;
      }
      unboundOnly = true;
      return true;
   }

   /** 是否任一層武器自己配了资源/弹种名（详情页要按门列资源，而不是只列炮塔级 ammoTypes）。 */
   private boolean layerWeaponsCustomAmmo() {
      if (animSpec == null || animSpec.trim().isEmpty()) return false;
      WeaponRuntime rt = WeaponRuntime.parse(animSpec);
      for (int i = 0; i < rt.weapons.size; i++) {
         WeaponDef w = rt.weapons.get(i);
         if (w.resource != null && !w.resource.trim().isEmpty()) return true;
         if (w.ammo != null && !w.ammo.trim().isEmpty()) return true;
      }
      return false;
   }

   /** 表里是否有「不借主弹药池」的行（液体/气体/空资源）—— 有就不该再显示主弹药条。 */
   public boolean tableHasOptionalAmmo() {
      return liquidAmmoTypes.size > 0 || (freeAmmoTypes != null && freeAmmoTypes.length > 0);
   }

   public TurretBarrel(String var1) {
      super(var1);
      this.drawer = new DrawTurretBarrel();
      this.buildType = () -> new TurretBarrelBuild();
   }

   /**
    * 11/8 §18.27：内联子弹（weaponBullets[]）必须自己 init/load。
    *
    * 反编译实证：ContentLoader 只会对「注册进 Vars.content 的内容」调用 init()/load()；
    * weaponBullets 是 TurretBarrel 的普通字段，里面的 BulletType 不进内容表 ⇒ 原版永远不会
    * 碰它们。后果有两个：
    *   ① ContinuousBulletType 的 range 在 init() 里由 length 推出，不 init 就是 0
    *      ⇒ bullet() 里的 lifeScl / 判伤距离全部失真；
    *   ② 与单位 Weapon 的内联子弹相比少了一次 init/load，行为不可预期。
    * 这里按原版时机（Block.init / Block.load）把它们补上，与原生内容完全同一条路径。
    */
   @Override
   public void init() {
      // 12/1(15)：需要「每发扣电」的炮塔必须真的具备通电能力，否则一发都打不出去。
      // 原版 PowerTurret 在构造里就写 hasPower = true（PowerTurret.java:15-18）；Building.create()
      // 只有 hasPower 才建 power 模块并挂进电网（Building.java:417-419），PowerNode 的连接校验也要求
      // link.block.hasPower && link.block.connectedPower（PowerNode.java:358）。缺了这两样，
      // TurretBarrelBuild.consume() 里 power == null ⇒ 每发电力判定恒失败。
      // 电力消费者按 usage = 0 注册：只负责「能接电 + 出原版『电力』条 + 让 power.status 由电网给」，
      // 实际扣电仍走每发 consume()（getBatteryStored），不重复计费。
      // 必须在 super.init() 之前 —— Block.init 才把 consumeBuilder 固化成 consumers /
      // nonOptionalConsumers / optionalConsumers / updateConsumers（Block.java:1233-1237）。
      if (usesPowerPerShot()) {
         hasPower = true;
         consumePower(0f);
      }
      super.init();
      initBullets(weaponBullets, false);
      // 11/30：液体/气体弹药表里的子弹同样是普通字段，必须自己 init（否则 range/特效/寿命失真）。
      initLiquidBullets(false);
      // 11/30(2)：免费弹药行（资源=空）同属普通字段，同样要自己 init。
      initBullets(freeAmmoTypes, false);
      // 12/1(9)：整张表的逐行子弹（含物品/液体/空资源的全部行）也要 init。
      initBullets(ammoTableBullets, false);
      // 11/30：液体/气体弹药要能在实战里真的被扣，炮塔必须自己有液体缓冲 + 允许管道灌入。
      // 反编译实证（_re_tf）：Building.moveLiquid() 按 next.block.liquidCapacity 截断，且要求
      // next.acceptLiquid() 为 true；Building.acceptLiquid 默认 = block.hasLiquids && block.consumesLiquid(liq)，
      // 而 consumesLiquid 只认标准液体消费者（持续抽取，和「每发扣 N」是两回事）⇒ 容量在这里开，
      // acceptLiquid 在 build 里按弹药表放行（见 TurretBarrelBuild.acceptLiquid）。
      if (liquidAmmoTypes.size > 0) {
         hasLiquids = true;
         if (liquidCapacity <= 0f) liquidCapacity = 60f;
      }
      // 11/30：ItemTurret.init() 会注册一个 ConsumeItemFilter（弹药不足时 efficiency=0）。
      // 它让 canConsume() 在空弹药时恒为 false —— hasAmmo()/暖机/索敌全部被它卡死，
      // 这才是「炮塔没弹药就不打」的引擎侧根。所有武器都不借主弹药池时（自带子弹 / 液体气体表 /
      // 免费弹药行 / 数量=0），把它们从消费者数组里剔除：
      // 主弹药池不再参与效率/门禁，炮塔无弹药也照常索敌开火；其余基础消耗（电/液/热）原样保留。
      // 12/1(8)：配了弹药表（哪怕只有液体/气体）时同样剔除 —— 否则空池效率=0，气体弹药永远开不了火。
      // 12/1(12)：不能把这条 ConsumeItemFilter 从 consumers 里删掉 —— Building.displayConsumption
      // （Building.java:1744-1749）只读 block.consumers 并调它的 build()，而 ItemTurret.init()
      // （ItemTurret.java:73-105）那个匿名子类的 build() 正是原版唯一「缺哪种弹药资源」的提示：
      // MultiReqImage 里每颗弹药一枚 ReqImage 图标，当前装填的那颗高亮，一颗都没有时由
      // MultiReqImage.act 按 1 秒依次循环显示。
      // 弹药门禁只由 nonOptionalConsumers / optionalConsumers 决定（Building.java:2410-2419），
      // 所以只清这三个数组，consumers 原样留给面板。
      // 炮塔不调用 Building.consume()（全库只在 Accelerator/LaunchPad/GenericCrafter 等处），保留不会误扣物品。
      // 12/1(14)：consumers 里的 ConsumeItemFilter 一律不剔除 —— 面板上那块「空位」正是它产生的：
      // ItemTurret.init() 的匿名 build() 是**无条件** table.add(image).size(32f)（ItemTurret.java:77-89），
      // 一颗物品都没匹配到（纯液体/气体/免费弹药表/能接电的炮塔）时 MultiReqImage 为空，照样占 32px。
      // 这就是原版炮塔面板的空位，必须原样保留；hasConsumers 仍按剔除后口径算，运行时行为不变。
      if (layerWeaponsAnyFree() || hasTableAmmo()) {
         optionalConsumers = withoutAmmoFilter(optionalConsumers);
         nonOptionalConsumers = withoutAmmoFilter(nonOptionalConsumers);
         updateConsumers = withoutAmmoFilter(updateConsumers);
         hasConsumers = withoutAmmoFilter(consumers).length > 0;
      }
      // 12/1(13)：模组特有的液体/气体弹药与每发电力，补进「面板消耗行」（只显示，见 ammoDisplayConsume）。
      // 故意不动 hasConsumers：它只决定 Building.updateConsumption 是否走门禁计算，
      // 保持原值 = 这些炮塔的运行时效率路径与加本条之前逐字节一致，本条只影响面板。
      Consume ammoDisplay = ammoDisplayConsume();
      if (ammoDisplay != null) {
         Consume[] withDisplay = java.util.Arrays.copyOf(consumers, consumers.length + 1);
         withDisplay[consumers.length] = ammoDisplay;
         consumers = withDisplay;
      }
   }

   /**
    * 12/1(13)：面板消耗行必须覆盖「模组特有」的液体/气体弹药与每发电力，原版口径如下（反编译实证）：
    *   · 物品弹药 —— ItemTurret.init() 那条 ConsumeItemFilter 的 build()：MultiReqImage + 每颗一枚
    *     ReqImage(物品图标)，当前装填那颗高亮；全缺时 MultiReqImage.act 每 1 秒轮换一枚。
    *     （留在 consumers 里，见 init 里的说明，本方法不重复画物品。）
    *   · 液体/气体 —— ConsumeLiquid.build()：ReqImage(liquid.uiIcon, () -> liquids.get(liquid) > 0)。
    *   · 电力 —— 原版没有电力图标（ConsumePower.java 全文无 build，只有 apply/efficiency/display(Stats)），
    *     能接电的炮塔面板上，「电力」条之外那块 32px 空位来自 ItemTurret 的 ConsumeItemFilter
    *     无条件 table.add(image).size(32f)（ItemTurret.java:77-89）。所以电力一栏既不自造图标、
    *     也不额外加格 —— 空位由那条原版过滤器原样产生（见 init 说明）。
    * 图标塞进同一个 MultiReqImage：缺哪个哪个带红叉（ReqImage 的 Pal.remove 斜叉），全缺按原版节奏轮换。
    */
   private Consume ammoDisplayConsume() {
      final Seq<String> keys = ammoDisplayKeys();
      if (keys.size == 0) return null;
      return new Consume() {
         @Override
         public void build(Building build, Table table) {
            MultiReqImage image = new MultiReqImage();
            for (String key : keys) {
               Liquid lq = Vars.content.liquid(key.substring(2));
               if (lq != null) {
                  image.add(new ReqImage(lq.uiIcon, () -> build.liquids != null && build.liquids.get(lq) > 0f));
               }
            }
            // 与 ConsumeLiquid.build() / ItemTurret 的 ConsumeItemFilter.build() 同一条写法：无条件占一格 32px。
            // 没有可画的图标时这一格就是原版那块「空位」，不许为了好看把它去掉。
            table.add(image).size(32f);
         }

         // 纯显示：不进 nonOptional/optional/update 三个门禁数组（那三个在 Block.init 里已由 consumeBuilder 固化），
         // 不抽液、不扣电、不影响效率 —— 开火仍走 TurretBarrelBuild 自己的 consume()。
         @Override public boolean ignore() {
            return true;
         }

         @Override public float efficiency(Building build) {
            return 1f;
         }

         @Override public float efficiencyMultiplier(Building build) {
            return 1f;
         }
      };
   }

   /** 面板消耗行要补的资源键：液体/气体写 "l:名字"（去重，按弹药表顺序）。电力不补 —— 见 ammoDisplayConsume 的说明。 */
   private Seq<String> ammoDisplayKeys() {
      Seq<String> out = new Seq<>();
      if (ammoTableBullets != null) {
         for (int i = 0; i < ammoTableBullets.length; i++) {
            if (ammoTableBullets[i] == null) continue;
            String res = i < ammoTableRes.length && ammoTableRes[i] != null ? ammoTableRes[i].trim() : "";
            if (res.isEmpty() || Vars.content.item(res) != null) continue;   // 物品弹种交给原版那条过滤器
            Liquid lq = Vars.content.liquid(res);
            if (lq != null && Math.max(0, liquidAmmoAmounts.get(res, 1)) > 0 && !out.contains("l:" + lq.name)) {
               out.add("l:" + lq.name);
            }
         }
      }
      for (ObjectMap.Entry<String, BulletType> e : liquidAmmoTypes.entries()) {
         Liquid lq = e.key == null ? null : Vars.content.liquid(e.key);
         if (lq != null && Math.max(0, liquidAmmoAmounts.get(e.key, 1)) > 0 && !out.contains("l:" + lq.name)) {
            out.add("l:" + lq.name);
         }
      }
      return out;
   }

   /** 该炮塔是否存在「每发扣电」：弹药表逐行电力、免费行电力，或武器节点的 powerPerShot / ammoAltPower。
    *  只要有一处 > 0，这块炮塔就必须能被电力节点连接（见 init 里的 hasPower + consumePower(0)）。 */
   private boolean usesPowerPerShot() {
      if (ammoTablePower != null) {
         for (float f : ammoTablePower) if (f > 0f) return true;
      }
      if (freeAmmoPower != null) {
         for (float f : freeAmmoPower) if (f > 0f) return true;
      }
      WeaponRuntime rt = WeaponRuntime.parse(animSpec);
      for (int i = 0; i < rt.weapons.size; i++) {
         WeaponDef d = rt.weapons.get(i);
         if (d == null || !d.usePower) continue;
         if (d.powerPerShot > 0f) return true;
         if (d.ammoAltPower != null) {
            for (float f : d.ammoAltPower) if (f > 0f) return true;
         }
      }
      return false;
   }

   /** 该炮塔是否存在「每发热量成本」：弹药表逐行热量、免费行热量，或武器节点的 heatPerShot / ammoAltHeat。
    *  只要有一处 > 0，判定热量时就必须按真实热源供给算（见 TurretBarrelBuild.heatSupply()），
    *  否则没配 heatRequirement 时 heatReq 恒 0，热量行永远付不起、永远退回零成本行。 */
   private boolean usesHeatPerShot() {
      if (ammoTableHeat != null) {
         for (float f : ammoTableHeat) if (f > 0f) return true;
      }
      if (freeAmmoHeat != null) {
         for (float f : freeAmmoHeat) if (f > 0f) return true;
      }
      WeaponRuntime rt = WeaponRuntime.parse(animSpec);
      for (int i = 0; i < rt.weapons.size; i++) {
         WeaponDef d = rt.weapons.get(i);
         if (d == null || !d.useHeat) continue;
         if (d.heatPerShot > 0f) return true;
         if (d.ammoAltHeat != null) {
            for (float f : d.ammoAltHeat) if (f > 0f) return true;
         }
      }
      return false;
   }

   /** 把所有液体/气体弹药送进原版 initBullets（与 weaponBullets 同一条路径）。 */
   private void initLiquidBullets(boolean load) {
      if (liquidAmmoTypes.size == 0) return;
      BulletType[] arr = new BulletType[liquidAmmoTypes.size];
      int i = 0;
      for (BulletType b : liquidAmmoTypes.values()) arr[i++] = b;
      initBullets(arr, load);
   }

   /** 所有层武器是否都声明了内联子弹（bulletIndex >= 0，不依赖数组是否已解析）。结果缓存。 */
   private boolean layerWeaponsAllInline() {
      if (inlineWeaponsCached) return inlineWeaponsOnly;
      if (animSpec == null || animSpec.trim().isEmpty()) return false;
      inlineWeaponsCached = true;
      inlineWeaponsOnly = false;
      WeaponRuntime rt = WeaponRuntime.parse(animSpec);
      if (rt.weapons.size == 0) return false;
      for (int i = 0; i < rt.weapons.size; i++) {
         if (rt.weapons.get(i).bulletIndex < 0) return false;
      }
      inlineWeaponsOnly = true;
      return true;
   }

   /**
    * 所有层武器是否「不借主弹药池」——自带子弹 / 命中液体气体弹药表 / 物品数量=0（免费）/
    * 没配弹种但有免费弹药行兜底。任一武器仍要借池就返回 false，主弹药门禁原样保留。
    * 结果缓存（init/hasAmmo/setBars 都会问）。
    */
   private boolean layerWeaponsPoolFree() {
      if (poolFreeCached) return poolFreeOnly;
      if (animSpec == null || animSpec.trim().isEmpty()) return false;
      poolFreeCached = true;
      poolFreeOnly = false;
      WeaponRuntime rt = WeaponRuntime.parse(animSpec);
      if (rt.weapons.size == 0) return false;
      for (int i = 0; i < rt.weapons.size; i++) {
         if (weaponNeedsPool(rt.weapons.get(i))) return false;
      }
      poolFreeOnly = true;
      return true;
   }

   /** 至少一门武器不借主弹药池 ⇒ 空池也要让整座炮塔照常索敌（各门再按 consume() 各自判定）。 */
   private boolean layerWeaponsAnyFree() {
      if (anyFreeCached) return anyFreeOnly;
      if (animSpec == null || animSpec.trim().isEmpty()) return false;
      anyFreeCached = true;
      anyFreeOnly = false;
      WeaponRuntime rt = WeaponRuntime.parse(animSpec);
      for (int i = 0; i < rt.weapons.size; i++) {
         if (!weaponNeedsPool(rt.weapons.get(i))) { anyFreeOnly = true; return true; }
      }
      return false;
   }

   /** 单门武器是否必须借主弹药池（= 要池里塞物品才能真正开火）。 */
   private boolean weaponNeedsPool(WeaponDef w) {
      if (w == null) return false;
      if (w.bulletIndex >= 0) return false;                                  // 自带子弹
      if (w.ammo != null && !w.ammo.isEmpty()) {
         if (liquidAmmoTypes != null && liquidAmmoTypes.containsKey(w.ammo.trim())) return false;  // 液体/气体表
         if (w.shotsPerItem == 0) return false;                              // 固体数量=0 ⇒ 免费
         return true;                                                        // 借 ammoTypes 的物品
      }
      // 没配弹种：有免费弹药行就吃免费行，否则回退主弹药池。
      return !(freeAmmoTypes != null && freeAmmoTypes.length > 0);
   }

   private static Consume[] withoutAmmoFilter(Consume[] arr) {
      if (arr == null || arr.length == 0) return arr;
      int n = 0;
      Consume[] out = new Consume[arr.length];
      for (Consume c : arr) {
         if (!(c instanceof ConsumeItemFilter)) out[n++] = c;
      }
      if (n == arr.length) return arr;
      return java.util.Arrays.copyOf(out, n);
   }

   // 12/1(11)：游玩界面（setBars）不再有任何自造条。
   // 原版 ItemTurret.setBars 的弹药条就是：文本恒 stat.ammo、颜色恒 Pal.ammo、填充 totalAmmo/maxAmmo；
   // 反编译 _decomp_br\...\ItemTurret.java:66-69 实证，没有「缺少X」这种缺料文案，也没有每种资源一条库存条。
   // 这里整块覆写（含 ammoRes-* / missingReason / resourceLabel 等）已删除，直接走原版两条（血量 + 弹药，有热量需求时再加热量）。
   // 免费弹药（资源=空）只多「池空也能开火」这一个行为差异，界面上不额外画任何东西。

   /**
    * 12/1(8)：详情页「弹药」栏补齐 —— 原版只按 ammoTypes（物品表）生成，
    * 液体/气体弹药和空资源（免费）弹药在游玩界面完全看不到所需资源。
    * 这里重写 Stat.ammo：物品表照原版渲染，液体/气体按同一套弹药行样式补上，免费行单列一行。
    */
   @Override
   public void setStats() {
      super.setStats();
      boolean hasTable = hasTableAmmo();
      boolean weaponAmmo = layerWeaponsCustomAmmo();
      if (!hasTable && !weaponAmmo) return;
      // 弹药表 / 层武器自带资源都不吃原版「弹药容量 N 发」。
      stats.remove(Stat.ammoCapacity);
      if (!hasTable) {
         // 旧内容（如 turret-1）：详情页原来只列炮塔级 ammoTypes，完全看不到层武器真正消耗的液体/气体。
         // 这里按 animSpec 每门武器实际配置的资源逐条列出。
         stats.remove(Stat.ammo);
         stats.add(Stat.ammo, (Table table2) -> {
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            Table box = new Table();
            box.background(Styles.grayPanel);
            box.left().top();
            WeaponRuntime rt = WeaponRuntime.parse(animSpec);
            for (int i = 0; i < rt.weapons.size; i++) {
               WeaponDef w = rt.weapons.get(i);
               String res = w.resource == null ? "" : w.resource.trim();
               if (res.isEmpty() && w.ammo != null) res = w.ammo.trim();
               if (res.isEmpty()) continue;
               String type = w.resourceType == null || w.resourceType.isEmpty() ? "item" : w.resourceType;
               if (!seen.add(type + ":" + res)) continue;
               Item it = Vars.content.item(res);
               Liquid lq = Vars.content.liquid(res);
               if (it == null && lq == null) continue;
               int units = Math.max(0, w.ammoPerShot);
               BulletType b = w.bulletIndex >= 0 && w.bulletIndex < weaponBullets.length
                  ? weaponBullets[w.bulletIndex] : null;
               addAmmoStatRow(box, it, lq, units, b, 0f, 0f);
            }
            if (box.getChildren().size > 0) table2.add(box).left().top().padBottom(4f);
         });
         return;
      }
      if (!tableHasOptionalAmmo()) return;
      stats.remove(Stat.ammo);
      stats.add(Stat.ammo, (Table table) -> {
         // 12/1(10)：整张弹药列表放进同一个 grayPanel 容器，所有行共用同一组列宽，
         // 图标列固定 28px、文字列同 x，资源行/液体行/免费行不会再各自居中错位。
         Table box = new Table();
         box.background(Styles.grayPanel);
         box.left().top();
         if (ammoTableBullets != null && ammoTableBullets.length > 0) {
            for (int i = 0; i < ammoTableBullets.length; i++) {
               BulletType b = ammoTableBullets[i];
               if (b == null) continue;
               String res = i < ammoTableRes.length && ammoTableRes[i] != null ? ammoTableRes[i].trim() : "";
               Item it = res.isEmpty() ? null : Vars.content.item(res);
               Liquid lq = it == null && !res.isEmpty() ? Vars.content.liquid(res) : null;
               // 12/2：行自己的数量优先（每门武器独立表后，同一资源在不同武器下可配不同数量）。
               int units = it != null ? Math.max(0, WeaponRuntime.rowCount(this, i, ammoShots.get(it.name, 1)))
                  : lq != null ? Math.max(0, WeaponRuntime.rowCount(this, i, liquidAmmoAmounts.get(res, 1))) : 0;
               float pw = i < ammoTablePower.length ? Math.max(0f, ammoTablePower[i]) : 0f;
               float ht = i < ammoTableHeat.length ? Math.max(0f, ammoTableHeat[i]) : 0f;
               addAmmoStatRow(box, it, lq, units, b, pw, ht);
            }
            if (box.getChildren().size > 0) table.add(box).left().top().padBottom(4f);
            return;
         }
         if (ammoTypes.size > 0) StatValues.ammo(ammoTypes, name).display(table);
         if (liquidAmmoTypes.size > 0) {
            for (ObjectMap.Entry<String, BulletType> e : liquidAmmoTypes.entries()) {
               if (e.key == null || e.value == null) continue;
               Liquid liq = Vars.content.liquid(e.key);
               if (liq == null) continue;
               int units = Math.max(0, liquidAmmoAmounts.get(e.key, 1));
               float[] rc = ammoRowCost(e.key);
               addAmmoStatRow(box, null, liq, units, e.value, rc[0], rc[1]);
            }
         }
         if (freeAmmoTypes != null) {
            int fi = 0;
            for (BulletType b : freeAmmoTypes) {
               if (b == null) { fi++; continue; }
               float pw = fi < freeAmmoPower.length ? Math.max(0f, freeAmmoPower[fi]) : 0f;
               float ht = fi < freeAmmoHeat.length ? Math.max(0f, freeAmmoHeat[fi]) : 0f;
               addAmmoStatRow(box, null, null, 0, b, pw, ht);
               fi++;
            }
         }
         if (box.getChildren().size > 0) table.add(box).left().top().padBottom(4f);
      });
   }

   /**
    * 12/1(10)：详情页弹药行统一网格。图标列固定 24px（资源行放图标，空资源行放等宽空白），
    * 文本列从同一 x 起：资源名/单位 → 伤害 → 「消耗电力：⚡N 电力/发」/「消耗热量：N 热量/发」。
    * 不再写「空（不消耗资源）」或「不消耗物品/液体」——没有的消耗不占文字。
    */
   private static void addAmmoStatRow(Table table, Item item, Liquid liq, int units,
                                      BulletType b, float pw, float ht) {
      // 文字全部塞进同一个 Label：资源名/数量一行，伤害与附加消耗同一行；
      // 左侧固定 24px 图标列（空资源行用等宽空白），保证「免费」行与物品/液体行文字同 x 起。
      String title = "";
      if (item != null) title = item.localizedName;
      else if (liq != null) title = liq.localizedName;
      StringBuilder sb = new StringBuilder();
      if (!title.isEmpty()) {
         sb.append(title).append(" [lightgray]");
         if (units > 0) sb.append("[stat]").append(units).append(" [lightgray]")
            .append(item != null ? "个/发" : "单位/发");
         sb.append("[]");
      }
      boolean free = item == null && liq == null && pw <= 0f && ht <= 0f;
      String dmg = (b != null && b.damage > 0f) ? Core.bundle.format("bullet.damage", b.damage) : "";
      if (!dmg.isEmpty()) {
         if (sb.length() > 0) sb.append("\n");
         if (free) sb.append("[lightgray]免费[]");
         sb.append(dmg);
      }
      if (pw > 0f || ht > 0f) {
         if (sb.length() > 0) sb.append("    ");
         if (pw > 0f) {
            sb.append("[lightgray]").append(Stat.powerUse.localized()).append("：[]")
              .append(StatUnit.powerUnits.icon).append("[stat]").append(fmtCost(pw)).append("[] [lightgray]")
              .append(Core.bundle.get("stat.powershot")).append("[]");
         }
         if (ht > 0f) {
            if (pw > 0f) sb.append("    ");
            sb.append("[lightgray]消耗").append(Core.bundle.get("bar.heat")).append("：[]")
              .append(StatUnit.heatUnits.icon).append("[stat]").append(fmtCost(ht)).append("[] [lightgray]")
              .append(Core.bundle.get("bar.heat")).append("/发[]");
         }
      }
      table.left().top();
      if (item != null) table.image(item.uiIcon).size(24f).padRight(4f).top();
      else if (liq != null) table.image(liq.uiIcon).size(24f).padRight(4f).top();
      else table.add().width(28f).height(24f).top();   // 等宽空白占位
      table.add(sb.toString()).left().top().padTop(2f);
      table.row();
   }

   /** 弹药表里该资源第一行的「每发电力/热量」（没有逐行数组或没配资源时返回 0/0）。 */
   private float[] ammoRowCost(String res) {
      String want = res == null ? "" : res.trim();
      if (ammoTableBullets != null) {
         for (int i = 0; i < ammoTableBullets.length; i++) {
            if (ammoTableBullets[i] == null) continue;
            String r = i < ammoTableRes.length && ammoTableRes[i] != null ? ammoTableRes[i].trim() : "";
            if (!want.equals(r)) continue;
            return new float[]{
               i < ammoTablePower.length ? Math.max(0f, ammoTablePower[i]) : 0f,
               i < ammoTableHeat.length ? Math.max(0f, ammoTableHeat[i]) : 0f};
         }
      }
      return new float[]{0f, 0f};
   }

   private static String fmtCost(float v) {
      return Math.abs(v - Math.round(v)) < 0.001f ? String.valueOf(Math.round(v))
         : String.format(java.util.Locale.ROOT, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
   }

   @Override
   public void load() {
      super.load();
      initBullets(weaponBullets, true);
      initLiquidBullets(true);
      initBullets(freeAmmoTypes, true);
      initBullets(ammoTableBullets, true);
   }

   private void initBullets(BulletType[] arr, boolean load) {
      if (arr == null) return;
      for (BulletType b : arr) {
         if (b == null) continue;
         try {
            if (load) b.load(); else b.init();
         } catch (Throwable t) {
            Log.err("[TurretBarrel] 内联子弹 @ 初始化失败（@）", b.getClass().getSimpleName(),
               load ? "load" : "init", t);
         }
      }
   }

   /** 单个炮口：{fireX, fireY, recoil, mirror(1/0)}，像素坐标 */
   static class Muzzle {
      float x, y, recoil;
      boolean mirror;
      Muzzle(float x, float y, float recoil, boolean mirror) {
         this.x = x; this.y = y; this.recoil = recoil; this.mirror = mirror;
      }
   }

   /**
    * 一门独立武器。字段对齐单位 Weapon（每门武器完全独立），不再「全炮塔共用」。
    * 与 AnimEditUI.buildOneWeaponSpec 编译出的 spec 节点一一对应：spec 里有的扁平键都会被解析进来。
    */
   static class WeaponDef {
      String ammo = "";              // ammoTypes 的物品名；留空=跟随主炮塔当前装填
      float reload = 0.0F;           // 独立装填 tick；0=跟随炮塔 reload
      int shots = 1;                 // 每次触发发数
      float fireX = 0.0F, fireY = 0.0F;  // 炮口像素坐标（与绘图层同坐标系）
      boolean mirror = false;        // 左右镜像再发一组
      int ammoPerShot = 0;           // 每次触发扣除的资源数；0=不消耗
      int bulletIndex = -1;          // >=0 = 使用 weaponBullets[index] 的本门独立子弹
      String resource = "";          // 消耗资源名（物品名/液体名）；留空=回退用 ammo
      String resourceType = "";      // item(默认) / liquid / power(旧内容) / heat(旧内容)
      // 11/30 附加消耗：电力和热量与原「消耗资源」并列，各自独立开关 + 独立每发数值。
      // 开关写进 json（useRes/usePower/useHeat），关掉即整条消耗链跳过，防止填错数值导致「失控」。
      float powerPerShot = 0.0F;     // 每发耗电（电力缓冲）
      float heatPerShot = 0.0F;      // 每发热量需求（本帧热源供给判定，不扣库存）
      int shotsPerItem = 1;          // 11/30 装填 1 个资源能给多少发：>1 时改为每 N 发扣 1 个
      int shotCounter = 0;           // 运行时发数计数（只跑在内存里，不进 json）
      // 12/1(4) 同资源多弹药：本门 ammo 命中的资源，第 2 条起的弹药行按行内模式参与发射。
      // 子弹本体由编辑器编译进顶层 weaponBullets[]（与内联子弹同一条 ContentParser/init 路径），这里只存下标。
      int[] ammoAltIndices = new int[0];     // 额外弹药在 weaponBullets[] 的下标
      String[] ammoAltModes = new String[0]; // 与下标一一对应：seq=依次 / sim=同时 / rand=随机（空=不使用）
      // 12/1(7) 附加消耗下放到弹药行：额外弹药各自的「每发电力/热量」，与 ammoAltIndices 同序（缺省=0）。
      float[] ammoAltPower = new float[0];
      float[] ammoAltHeat = new float[0];
      int ammoCycle = 0;             // 依次射击的轮次计数（只跑在内存里）
      boolean useRes = true;         // 资源（物品/液体/气体）消耗总开关
      boolean usePower = true;       // 电力消耗开关
      boolean useHeat = true;        // 热量消耗开关
      // === 11/7 全参数独立：以下全部按门武器独立（对齐单位 Weapon）===
      float firstShotDelay = 0.0F;   // 首射延迟（叠加在冷却上，轻量实现）
      float shotDelay = 0.0F;        // 连射间隔（存储，运行时按门生效）
      float inaccuracy = 0.0F;       // 精度（偏差角）
      float recoil = 0.0F;           // 后坐像素
      int recoils = 1;               // 后坐段数
      float recoilTime = 0.0F;       // 后坐时长
      float recoilPow = 1.0F;        // 后坐幂
      float shake = 0.0F;            // 抖动
      float shootCone = 0.0F;        // 扩散角
      float shootX = 0.0F, shootY = 0.0F; // 额外射击偏移
      float xRand = 0.0F, yRand = 0.0F;   // 弹道随机偏移
      float velocityRnd = 0.0F;      // 弹速随机
      boolean predictTarget = false; // 预判目标
      float rotateSpeed = 0.0F;      // 武器转速（0=跟随炮塔）
      float minWarmup = 0.0F;        // 最小预热
      float shootWarmupSpeed = 0.0F; // 预热速度
      boolean linearWarmup = false;  // 线性预热
      float cooldownTime = 0.0F;     // 冷却时长
      float aimChangeSpeed = 0.0F;   // 瞄准变速
      float rotationLimit = 0.0F;    // 转角限制
      float baseRotation = 0.0F;     // 基础角度
      boolean alternate = false;     // 交替射击
      boolean ignoreRotation = false;// 忽略旋转
      float range = 0.0F;            // 本门射程（0=用子弹射程/炮塔射程）
      float minRange = 0.0F;         // 最小射程
      int maxAmmo = 0;               // 最大弹药（0=用炮塔缓冲）
      boolean targetAir = true;       // 打空中
      boolean targetGround = true;    // 打地面
      float targetInterval = 0.0F;   // 索敌间隔
      boolean alwaysShooting = false;// 常射
      boolean noAttack = false;       // 不攻击
      float extraVelocity = 0.0F;     // 附加弹速
      float extraLife = 0.0F;        // 附加存活
      float lifeRnd = 0.0F;          // 存活随机
      float minShootVelocity = 0.0F; // 最小弹速
      float maxShootVelocity = 0.0F; // 最大弹速
      float soundPitchMin = 0.8F;    // 音高下限
      float soundPitchMax = 1.2F;    // 音高上限
      float shootSoundVolume = 1.0F; // 射击音量
      boolean continuous = false;     // 持续武器
      boolean alwaysContinuous = false; // 常驻持续
      boolean top = false;            // 置顶绘制
      // === 11/8 镜像射击：层镜像在 spec 里展开成第二条层 ⇒ 解析出第二门武器，两门是一对 ===
      int mirrorOf = -1;             // >=0 = 本门是镜像副本，配对源门下标（本门由源门统一派发，不单独开火）
      int mirrorPartner = -1;        // >=0 = 本门有镜像副本，值=镜像门下标
      boolean mirrorAlternate = true;// true=交替射击（原版 duo 双管）；false=左右同帧齐射（旧行为）
      // 12/2：每门武器各自一张弹药表 —— 本门武器在编辑器里的 key（图层名，可能是 "name#builtin"），
      // 由 AnimEditUI 编译进 animSpec；弹药行按这个 key 归属，空 = 不按武器筛（老内容）。
      String ownerKey = "";
   }

   /** 运行时宿主：由 ItemTurret / PowerTurret / LaserTurret 三个 Build 类各自实现，驱动逻辑共用。 */
   public interface WeaponHost {
      boolean weaponHasTarget();
      float weaponStep();
      float weaponBasePeriod();
      /** 当前目标对本门武器是否有效（按本门 range/targetAir/targetGround/minRange 独立过滤）。 */
      boolean weaponTargetValid(WeaponDef w);
      /** 返回 false = 本门本轮未开火（弹药不足等），冷却不重置、下一 tick 继续尝试。 */
      boolean weaponFire(WeaponDef w);
   }

   /** 解析 + 驱动：三个运行时炮塔类共用，避免 Java 单继承导致逻辑复制。 */
   public static class WeaponRuntime {
      Seq<WeaponDef> weapons = new Seq<>();
      float[] weaponReloads = new float[0];

      /** 从 animSpec 解析 layers[i].weapon 与顶层 weapons[]，两者合并。 */
      public static WeaponRuntime parse(String spec) {
         WeaponRuntime rt = new WeaponRuntime();
         if (spec == null || spec.trim().isEmpty()) return rt;
         try {
            JsonValue root = new JsonReader().parse(spec);
            JsonValue arr = root.get("layers");
            if (arr != null) {
               // 11/8 镜像射击：层镜像在 spec 里展开成「源层 + mirror 层」相邻两条，两者各自带 weapon。
               // 镜像层的标记 = mirror:true 且没有 builtin（老 builtin=mirror 行不是展开副本，不参与配对）。
               // 配对后：镜像门由源门统一派发（同时/交替两种模式），自身不再单独开火。
               int lastWeapon = -1;
               for (JsonValue layer : arr) {
                  JsonValue w = layer.get("weapon");
                  if (w == null) continue;
                  WeaponDef d = parseWeaponDef(w);
                  boolean mirrorLayer = layer.getBoolean("mirror", false)
                     && (layer.get("builtin") == null || layer.getString("builtin", "").isEmpty());
                  if (mirrorLayer && lastWeapon >= 0 && lastWeapon < rt.weapons.size) {
                     d.mirrorOf = lastWeapon;
                     WeaponDef src = rt.weapons.get(lastWeapon);
                     src.mirrorPartner = rt.weapons.size;
                     // 模式取源门配置（镜像副本由 mirroredWeaponSpec 复制全部字段，两边一致）；
                     // 缺省 true = 交替，与用户「原版双管就是交替射击」一致。
                     src.mirrorAlternate = w.getBoolean("mirrorAlternate", true);
                     d.mirrorAlternate = src.mirrorAlternate;
                  } else if (!mirrorLayer) {
                     lastWeapon = rt.weapons.size;
                  }
                  rt.weapons.add(d);
               }
            }
            JsonValue list = root.get("weapons");
            if (list != null) {
               for (JsonValue w : list) {
                  if (w != null) rt.weapons.add(parseWeaponDef(w));
               }
            }
         } catch (Throwable t) {
            Log.err("[TurretBarrel] 解析独立武器失败", t);
         }
         rt.weaponReloads = new float[rt.weapons.size];
         // 11/7 全参数独立：每门武器自己的首射延迟，作为初始冷却偏移（负偏移=延后首发）。
         for (int i = 0; i < rt.weapons.size; i++) {
            rt.weaponReloads[i] = -rt.weapons.get(i).firstShotDelay;
         }
         return rt;
      }

      /**
       * 诊断（11/8）：层武器写了 bulletIndex 但顶层 weaponBullets 缺失/越界时告警一次。
       * 这种情况会静默回退成主弹药，表现为「配了子弹却打铜弹」，是最难自查的一类。
       */
      public static void warnMissingBullets(String spec, BulletType[] custom) {
         if (spec == null || spec.trim().isEmpty()) return;
         try {
            JsonValue root = new JsonReader().parse(spec);
            int need = 0;
            JsonValue arr = root.get("layers");
            if (arr != null) {
               for (JsonValue l : arr) {
                  JsonValue w = l.get("weapon");
                  if (w != null) need = Math.max(need, w.getInt("bulletIndex", -1) + 1);
               }
            }
            JsonValue list = root.get("weapons");
            if (list != null) {
               for (JsonValue w : list) {
                  if (w != null) need = Math.max(need, w.getInt("bulletIndex", -1) + 1);
               }
            }
            int have = custom == null ? 0 : custom.length;
            if (need > have) {
               Log.warn("[TurretBarrel] 层武器引用内置子弹 #@，但 weaponBullets 只有 @ 颗 —— 越界那门会退回主弹药",
                  need - 1, have);
            }
         } catch (Throwable ignored) {
         }
      }

      private static WeaponDef parseWeaponDef(JsonValue w) {
         WeaponDef d = new WeaponDef();
         d.ammo = w.getString("ammo", "");
         d.reload = w.getFloat("reload", 0.0F);
         d.shots = Math.max(1, w.getInt("shots", 1));
         d.fireX = w.getFloat("fireX", 0.0F);
         d.fireY = w.getFloat("fireY", 0.0F);
         d.mirror = w.getBoolean("mirror", false);
         // 12/2：本门武器在编辑器的归属 key（弹药行按它分表）；缺省空 = 老内容，所有行可共用。
         d.ownerKey = w.getString("ammoOwner", "");
         d.ammoPerShot = Math.max(0, w.getInt("ammoPerShot", 0));
         d.bulletIndex = w.getInt("bulletIndex", -1);
         d.resource = w.getString("resource", "");
         d.resourceType = w.getString("resourceType", "");
         // 11/30：附加消耗（电力/热量）+ 三条独立开关；缺省 true = 老内容行为不变。
         d.powerPerShot = Math.max(0.0F, w.getFloat("powerPerShot", 0.0F));
         d.heatPerShot = Math.max(0.0F, w.getFloat("heatPerShot", 0.0F));
         d.useRes = w.getBoolean("useRes", true);
         d.usePower = w.getBoolean("usePower", true);
         d.useHeat = w.getBoolean("useHeat", true);
         d.shotsPerItem = Math.max(0, w.getInt("shotsPerItem", 1));
         // 11/30 单链归一：「每 N 发扣 1 个」与「每发扣 N 个」是同一件事的两种记法，
         // 同时存在会变成两个真值来源（consume 里 shotsPerItem 静默覆盖 ammoPerShot）。
         // 读入时只留一种：shotsPerItem>1 生效就清掉 ammoPerShot，避免旧 json 两者共存时行为不可预测。
         if (d.shotsPerItem > 1 || d.shotsPerItem == 0) d.ammoPerShot = 0;
         // 11/7 全参数独立：逐键解析每门武器自己的武器参数（对齐单位 Weapon）
         d.firstShotDelay = w.getFloat("firstShotDelay", 0.0F);
         d.shotDelay = w.getFloat("shotDelay", 0.0F);
         d.inaccuracy = w.getFloat("inaccuracy", 0.0F);
         d.recoil = w.getFloat("recoil", 0.0F);
         d.recoils = w.getInt("recoils", 1);
         d.recoilTime = w.getFloat("recoilTime", 0.0F);
         d.recoilPow = w.getFloat("recoilPow", 1.0F);
         d.shake = w.getFloat("shake", 0.0F);
         d.shootCone = w.getFloat("shootCone", 0.0F);
         d.shootX = w.getFloat("shootX", 0.0F);
         d.shootY = w.getFloat("shootY", 0.0F);
         d.xRand = w.getFloat("xRand", 0.0F);
         d.yRand = w.getFloat("yRand", 0.0F);
         d.velocityRnd = w.getFloat("velocityRnd", 0.0F);
         d.predictTarget = w.getBoolean("predictTarget", false);
         d.rotateSpeed = w.getFloat("rotateSpeed", 0.0F);
         d.minWarmup = w.getFloat("minWarmup", 0.0F);
         d.shootWarmupSpeed = w.getFloat("shootWarmupSpeed", 0.0F);
         d.linearWarmup = w.getBoolean("linearWarmup", false);
         d.cooldownTime = w.getFloat("cooldownTime", 0.0F);
         d.aimChangeSpeed = w.getFloat("aimChangeSpeed", 0.0F);
         d.rotationLimit = w.getFloat("rotationLimit", 0.0F);
         d.baseRotation = w.getFloat("baseRotation", 0.0F);
         d.alternate = w.getBoolean("alternate", false);
         d.ignoreRotation = w.getBoolean("ignoreRotation", false);
         d.range = w.getFloat("range", 0.0F);
         d.minRange = w.getFloat("minRange", 0.0F);
         d.maxAmmo = w.getInt("maxAmmo", 0);
         d.targetAir = w.getBoolean("targetAir", true);
         d.targetGround = w.getBoolean("targetGround", true);
         d.targetInterval = w.getFloat("targetInterval", 0.0F);
         d.alwaysShooting = w.getBoolean("alwaysShooting", false);
         d.noAttack = w.getBoolean("noAttack", false);
         d.extraVelocity = w.getFloat("extraVelocity", 0.0F);
         d.extraLife = w.getFloat("extraLife", 0.0F);
         d.lifeRnd = w.getFloat("lifeRnd", 0.0F);
         d.minShootVelocity = w.getFloat("minShootVelocity", 0.0F);
         d.maxShootVelocity = w.getFloat("maxShootVelocity", 0.0F);
         d.soundPitchMin = w.getFloat("soundPitchMin", 0.8F);
         d.soundPitchMax = w.getFloat("soundPitchMax", 1.2F);
         d.shootSoundVolume = w.getFloat("shootSoundVolume", 1.0F);
         d.continuous = w.getBoolean("continuous", false);
         d.alwaysContinuous = w.getBoolean("alwaysContinuous", false);
         d.top = w.getBoolean("top", false);
         // 11/8 镜像射击模式：缺省交替（原版 duo 双管），显式 false 才是同时齐射。
         d.mirrorAlternate = w.getBoolean("mirrorAlternate", true);
         // 12/1(4)：同资源多弹药 —— 额外子弹下标 + 各自模式（编辑器把子弹收进顶层 weaponBullets[]）。
         JsonValue altIdx = w.get("ammoAltIndices");
         if (altIdx != null && altIdx.isArray() && altIdx.size > 0) {
            d.ammoAltIndices = new int[altIdx.size];
            int ai = 0;
            for (JsonValue it = altIdx.child; it != null; it = it.next) {
               d.ammoAltIndices[ai++] = it.isNumber() ? it.asInt() : -1;
            }
         }
         JsonValue altModes = w.get("ammoAltModes");
         if (altModes != null && altModes.isArray() && altModes.size > 0) {
            d.ammoAltModes = new String[altModes.size];
            int mi = 0;
            for (JsonValue it = altModes.child; it != null; it = it.next) {
               d.ammoAltModes[mi++] = it.isString() ? it.asString() : "";
            }
         }
         // 12/1(7)：额外弹药各自的每发电力/热量（与 ammoAltIndices 同序，短了就按 0）。
         JsonValue altPow = w.get("ammoAltPower");
         if (altPow != null && altPow.isArray() && altPow.size > 0) {
            d.ammoAltPower = new float[altPow.size];
            int pj = 0;
            for (JsonValue it = altPow.child; it != null; it = it.next) {
               d.ammoAltPower[pj++] = it.isNumber() ? Math.max(0f, it.asFloat()) : 0f;
            }
         }
         JsonValue altHeat = w.get("ammoAltHeat");
         if (altHeat != null && altHeat.isArray() && altHeat.size > 0) {
            d.ammoAltHeat = new float[altHeat.size];
            int hj = 0;
            for (JsonValue it = altHeat.child; it != null; it = it.next) {
               d.ammoAltHeat[hj++] = it.isNumber() ? Math.max(0f, it.asFloat()) : 0f;
            }
         }
         return d;
      }

      /**
       * 弹种解析（三个 Build 共用）：优先本门独立子弹 weaponBullets[bulletIndex]，
       * 未配置或下标越界才退回 ammo → ammoTypes → fallback(peekAmmo)。
       * 独立子弹让每门武器拥有自己的 BulletType，不再只能借用主炮塔弹药表。
       */
      public static BulletType resolveBullet(WeaponDef w, BulletType[] custom,
                                             ObjectMap<Item, BulletType> ammoTypes, BulletType fallback) {
         if (w.bulletIndex >= 0 && custom != null && w.bulletIndex < custom.length
             && custom[w.bulletIndex] != null) return custom[w.bulletIndex];
         if (w.ammo == null || w.ammo.isEmpty() || ammoTypes == null) return fallback;
         final BulletType[] found = { null };
         ammoTypes.each((item, type) -> {
            if (item != null && w.ammo.equals(item.name)) found[0] = type;
         });
         return found[0] != null ? found[0] : fallback;
      }

      /**
       * 液体/气体弹药解析（11/30）：本门 ammo 命中 liquidAmmoTypes 的键就用那颗子弹。
       * 未命中返回 null，调用方继续走 resolveBullet（物品/内联子弹），两条链互不干扰。
       */
      public static BulletType liquidBullet(WeaponDef w, ObjectMap<String, BulletType> liquidAmmo) {
         if (w == null || w.ammo == null || w.ammo.isEmpty() || liquidAmmo == null || liquidAmmo.size == 0) {
            return null;
         }
         BulletType b = liquidAmmo.get(w.ammo.trim());
         return b;
      }

      /**
       * 免费弹药（11/30(2)）：固体弹药表里「资源=空 / 数量=0」的那批行按表内顺序排成数组，
       * 只有下标 0 生效；下标 1.. 是休眠行，永远不参与解析（界面灰字标注，不动任何贴图）。
       */
      public static BulletType freeBullet(BulletType[] freeAmmo) {
         if (freeAmmo == null || freeAmmo.length == 0) return null;
         return freeAmmo[0];
      }

      /** 弹药表里以字符串带出的整数（解析失败退回缺省）。 */
      public static int toInt(String s, int def) {
         if (s == null || s.isEmpty()) return def;
         try {
            return Integer.parseInt(s.trim());
         } catch (Throwable t) {
            return def;
         }
      }

      /**
       * 12/1(8)：自动选弹 —— 武器没绑弹种（ammo 留空）时，按弹药表的「资源是否真的够用」挑一颗：
       * 物品行（按表序，池内有货）→ 液体/气体行（罐内够本发单位）→ 空资源行（免费，永远可用）。
       * 这样「没资源」照样能用免费行开火，「有资源」时自动打资源弹并按粒扣费，而不是被免费行整座顶掉。
       *
       * @param out 长度 >= 4：[0]=资源名（""=免费） [1]=item/liquid/"" [2]=本发单位数 [3]=物品「1 个打几发」
       * @return null = 表里没有任何可打的弹（无资源且无免费行）
       */
      public static BulletType pickAmmo(TurretBarrel block, AmmoPool pool, ItemModule items,
                                        LiquidModule liquids, String[] out) {
         return pickAmmo(block, pool, items, liquids, out, -1f, -1f);
      }

      /** 表内与 res 同资源、模式=同时射击的行数（下标 1 起，与 freeShotBullets 的 sims 口径一致）。 */
      public static int simRows(TurretBarrel block, String res) {
         return simRows(block, res, "");
      }

      /** 12/2：只数属于本门武器（owner 匹配）的同资源同时射击行。 */
      public static int simRows(TurretBarrel block, String res, String ownerKey) {
         if (block == null || block.ammoTableBullets == null) return 0;
         String want = res == null ? "" : res;
         int n = 0;
         for (int i = 1; i < block.ammoTableBullets.length; i++) {
            if (block.ammoTableBullets[i] == null) continue;
            if (!rowOwnedBy(block, i, ownerKey)) continue;
            String r = i < block.ammoTableRes.length && block.ammoTableRes[i] != null ? block.ammoTableRes[i] : "";
            if (want.equals(r) && "sim".equals(freeMode(block.ammoTableModes, i))) n++;
         }
         return n;
      }

      /** 表第 i 行的每发电力成本（越界/未写 = 0）。 */
      public static float tableRowPower(TurretBarrel block, int i) {
         return block != null && block.ammoTablePower != null && i >= 0 && i < block.ammoTablePower.length
            ? block.ammoTablePower[i] : 0f;
      }

      /** 表第 i 行的每发热量成本（越界/未写 = 0）。 */
      public static float tableRowHeat(TurretBarrel block, int i) {
         return block != null && block.ammoTableHeat != null && i >= 0 && i < block.ammoTableHeat.length
            ? block.ammoTableHeat[i] : 0f;
      }

      /** 行成本是否付得起（<0 = 不判该项）；与 freeShotBullets 挑主弹位、consume 校验同一判据。 */
      public static boolean rowAffordable(float p, float h, float availPower, float availHeat) {
         return (p <= 0f || availPower < 0f || availPower >= p)
             && (h <= 0f || availHeat < 0f || availHeat >= h);
      }

      /** 12/2：该行是否属于这门武器。owner 缺省/空串 = 炮塔级共用（老内容零变化）；ownerKey 空 = 不按武器筛。 */
      public static boolean rowOwnedBy(TurretBarrel block, int i, String ownerKey) {
         if (block == null || i < 0) return false;
         if (block.ammoTableOwner == null || i >= block.ammoTableOwner.length) return true;
         String o = block.ammoTableOwner[i];
         o = o == null ? "" : o.trim();
         String k = ownerKey == null ? "" : ownerKey.trim();
         return o.isEmpty() || k.isEmpty() || o.equals(k);
      }

      /** 12/2：该行自己的数量（行内 ammoTableCount 优先，缺省回退传入的 ammoShots/liquidAmmoAmounts 值）。 */
      public static int rowCount(TurretBarrel block, int i, int fallback) {
         if (block == null || block.ammoTableCount == null || i < 0 || i >= block.ammoTableCount.length) return fallback;
         return Math.max(0, block.ammoTableCount[i]);
      }

      /**
       * 12/2：免费池（表内空资源行 + 块级 freeAmmo）当前付得起的最高等级。
       * 空资源行没有基础资源，等级 = 电(>0)+热(>0)，纯免费行=0；付不起的行跳过。
       * 无任何付得起的行回 -1（调用方据此放弃免费池，不白打）。
       */
      private static int freePoolRank(TurretBarrel block, float availPower, float availHeat) {
         return freePoolRank(block, availPower, availHeat, "");
      }

      /** 12/2：只统计属于本门武器（owner 匹配）的空资源行；块级 freeAmmo* 是炮塔级共用行，照旧入池。 */
      private static int freePoolRank(TurretBarrel block, float availPower, float availHeat, String ownerKey) {
         int rank = -1;
         for (int i = 0; i < block.ammoTableBullets.length; i++) {
            if (block.ammoTableBullets[i] == null) continue;
            if (!rowOwnedBy(block, i, ownerKey)) continue;
            String r = i < block.ammoTableRes.length && block.ammoTableRes[i] != null
               ? block.ammoTableRes[i].trim() : "";
            if (!r.isEmpty()) continue;
            float p = tableRowPower(block, i), h = tableRowHeat(block, i);
            if (!rowAffordable(p, h, availPower, availHeat)) continue;
            rank = Math.max(rank, (p > 0f ? 1 : 0) + (h > 0f ? 1 : 0));
         }
         if (block.freeAmmoTypes != null) {
            for (int j = 0; j < block.freeAmmoTypes.length; j++) {
               if (block.freeAmmoTypes[j] == null) continue;
               float p = block.freeAmmoPower != null && j < block.freeAmmoPower.length
                  ? Math.max(0f, block.freeAmmoPower[j]) : 0f;
               float h = block.freeAmmoHeat != null && j < block.freeAmmoHeat.length
                  ? Math.max(0f, block.freeAmmoHeat[j]) : 0f;
               if (!rowAffordable(p, h, availPower, availHeat)) continue;
               rank = Math.max(rank, (p > 0f ? 1 : 0) + (h > 0f ? 1 : 0));
            }
         }
         return rank;
      }

      /**
       * 12/1(17)：挑弹时必须同时满足「资源 + 电力 + 热量」三条件 —— 资源够但电/热付不起的行跳过，
       * 继续找下一个三项全满足的行（最后才回落到免费行/空放），避免挑中付不起的行导致整塔停火。
       * @param availPower &lt;0 / availHeat &lt;0 = 该项不判（老调用保持原口径）。
       */
      public static BulletType pickAmmo(TurretBarrel block, AmmoPool pool, ItemModule items,
                                        LiquidModule liquids, String[] out,
                                        float availPower, float availHeat) {
         return pickAmmo(block, pool, items, liquids, out, availPower, availHeat, "");
      }

      /** 12/2：按武器挑行 —— ownerKey 非空时只看「本门武器行 + 炮塔级共用行（owner 为空）」，
       *  每门武器的弹药表互不影响；"" = 老口径（所有行都可选）。 */
      public static BulletType pickAmmo(TurretBarrel block, AmmoPool pool, ItemModule items,
                                        LiquidModule liquids, String[] out,
                                        float availPower, float availHeat, String ownerKey) {         if (out != null && out.length >= 4) {
            out[0] = ""; out[1] = ""; out[2] = "0"; out[3] = "1";
         }
         if (block == null) return null;
         // 12/1(9)：整表逐行下发时，按「编辑器表内顺序」挑第一个有货的资源 ——
         // 不再依赖 ammoTypes 的哈希遍历顺序，表里谁在前谁优先，与编辑器所见一致。
         if (block.ammoTableBullets != null && block.ammoTableBullets.length > 0) {
            BulletType freeCand = null;
            int freeFirstIdx = -1;
            // 12/1(18)：等级 = 该行消耗的资源种类数（电 / 热 / 固体 / 液体各算 1 种，气体按液体计 +1）。
            // 等级高者优先；同级内「同一资源」再比单发总需求（大者优先），其余按生成顺序（表序）。
            // 剩余量 < 单发需求的行一律休眠（不参与比较，绝不进入扣费）。
            int bestIdx = -1, bestRank = -1;
            String bestRes = null;
            float bestQty = -1f;
            for (int i = 0; i < block.ammoTableBullets.length; i++) {
               BulletType b = block.ammoTableBullets[i];
               if (b == null) continue;
               if (!rowOwnedBy(block, i, ownerKey)) continue;
               String res = i < block.ammoTableRes.length && block.ammoTableRes[i] != null
                  ? block.ammoTableRes[i].trim() : "";
               if (res.isEmpty()) {
                  if (freeCand == null) { freeCand = b; freeFirstIdx = i; }
                  continue;
               }
               float p = tableRowPower(block, i), h = tableRowHeat(block, i);
               if (!rowAffordable(p, h, availPower, availHeat)) continue;
               int rank = (p > 0f ? 1 : 0) + (h > 0f ? 1 : 0) + 1;   // +1 = 这一行本身带资源
               float qty;
               Item it = Vars.content.item(res);
               if (it != null) {
                  int avail = pool == null ? -1 : pool.count(it);
                  if (avail < 0 && items != null) avail = items.get(it);
                  int need = Math.max(0, rowCount(block, i, block.ammoShots.get(it.name, 1)));
                  int needUnits = 1 * (1 + simRows(block, res, ownerKey));
                  if (need > 0 && avail < needUnits) continue;         // 剩余量不足一发 → 休眠
                  qty = needUnits;
               } else {
                  Liquid lq = Vars.content.liquid(res);
                  if (lq == null || liquids == null) continue;
                  int units = Math.max(0, rowCount(block, i, block.liquidAmmoAmounts.get(res, 1)));
                  int needUnits = units <= 0 ? 0 : units * (1 + simRows(block, res, ownerKey));
                  if (units > 0 && liquids.get(lq) < needUnits) continue;
                  qty = needUnits;
               }
               if (rank > bestRank
                  || (rank == bestRank && bestRes != null && bestRes.equals(res) && qty > bestQty)) {
                  bestIdx = i; bestRank = rank; bestRes = res; bestQty = qty;
               }
            }
            if (freeCand == null && block.freeAmmoTypes != null) {
               for (BulletType b : block.freeAmmoTypes) {
                  if (b != null) { freeCand = b; break; }   // 表内没有空资源行时，块级 0 级行照样进同一个池
               }
            }
            // 12/2：免费池（空资源行+块级 freeAmmo）按真实消耗计数 —— 电/热各算 1 种，纯免费=0 级；
            // 取池内当前付得起的最高等级，与资源行同场比较（同级按生成位置，表序在前优先）。
            int freePos = freeFirstIdx >= 0 ? freeFirstIdx : block.ammoTableBullets.length;
            int freeRank = freeCand == null ? -1 : freePoolRank(block, availPower, availHeat, ownerKey);
            boolean takeFree;
            if (bestIdx < 0) takeFree = freeRank >= 0;
            else if (freeRank < 0) takeFree = false;
            else takeFree = freeRank > bestRank || (freeRank == bestRank && freePos < bestIdx);
            if (bestIdx >= 0 && !takeFree) {
               BulletType b = block.ammoTableBullets[bestIdx];
               String res = block.ammoTableRes[bestIdx] == null ? "" : block.ammoTableRes[bestIdx].trim();
               Item it = Vars.content.item(res);
               if (it != null) {
                  int need = Math.max(0, rowCount(block, bestIdx, block.ammoShots.get(it.name, 1)));
                  if (out != null && out.length >= 4) {
                     out[0] = it.name; out[1] = "item"; out[2] = "1";
                     out[3] = String.valueOf(need);
                  }
               } else {
                  int units = Math.max(0, rowCount(block, bestIdx, block.liquidAmmoAmounts.get(res, 1)));
                  if (out != null && out.length >= 4) {
                     out[0] = res; out[1] = "liquid"; out[2] = String.valueOf(units); out[3] = "1";
                  }
               }
               return b;
            }
            if (freeCand != null && takeFree) {
               if (out != null && out.length >= 4) {
                  out[0] = ""; out[1] = ""; out[2] = "0"; out[3] = "1";
               }
               return freeCand;
            }
            // 一条都打不了：表内第一颗弹空放（不扣资源），保证 0 资源也能攻击。
            for (int i = 0; i < block.ammoTableBullets.length; i++) {
               BulletType b = block.ammoTableBullets[i];
               if (b == null) continue;
               if (!rowOwnedBy(block, i, ownerKey)) continue;
               if (out != null && out.length >= 4) {
                  out[0] = ""; out[1] = "none"; out[2] = "0"; out[3] = "1";
               }
               return b;
            }
         }
         for (ObjectMap.Entry<Item, BulletType> e : block.ammoTypes.entries()) {
            if (e.key == null || e.value == null) continue;
            int avail = pool == null ? -1 : pool.count(e.key);
            if (avail < 0 && items != null) avail = items.get(e.key);
            int need = Math.max(0, block.ammoShots.get(e.key.name, 1));
            if (need <= 0 || avail > 0) {
               if (out != null && out.length >= 4) {
                  out[0] = e.key.name; out[1] = "item"; out[2] = "1";
                  out[3] = String.valueOf(need);
               }
               return e.value;
            }
         }
         if (liquids != null) {
            for (ObjectMap.Entry<String, BulletType> e : block.liquidAmmoTypes.entries()) {
               if (e.key == null || e.value == null) continue;
               Liquid liq = Vars.content.liquid(e.key);
               if (liq == null) continue;
               int units = Math.max(0, block.liquidAmmoAmounts.get(e.key, 1));
               if (units <= 0 || liquids.get(liq) >= units) {
                  if (out != null && out.length >= 4) {
                     out[0] = e.key; out[1] = "liquid"; out[2] = String.valueOf(units); out[3] = "1";
                  }
                  return e.value;
               }
            }
         }
         BulletType free = freeBullet(block.freeAmmoTypes);
         if (free != null) {
            if (out != null && out.length >= 4) {
               out[0] = ""; out[1] = ""; out[2] = "0"; out[3] = "1";
            }
            return free;
         }
         // 12/1(8)：一条都打不了（没资源、也没免费行）时，仍用表里第一颗弹空放 ——
         // 用户要求「完全没资源也要能攻击」；有资源时前面的分支优先，照常按行扣。
         for (BulletType b : block.ammoTypes.values()) {
            if (b == null) continue;
            if (out != null && out.length >= 4) {
               out[0] = ""; out[1] = "none"; out[2] = "0"; out[3] = "1";
            }
            return b;
         }
         for (BulletType b : block.liquidAmmoTypes.values()) {
            if (b == null) continue;
            if (out != null && out.length >= 4) {
               out[0] = ""; out[1] = "none"; out[2] = "0"; out[3] = "1";
            }
            return b;
         }
         return null;
      }

      /** 免费弹药第 i 条的使用方式（越界/未写 = 不使用）。 */
      public static String freeMode(String[] modes, int i) {
         if (modes == null || i < 0 || i >= modes.length) return "";
         String m = modes[i];
         return m == null ? "" : m.trim().toLowerCase();
      }

      /**
       * 12/1(6)：免费弹药（资源=空）一次触发要打出去的弹种 —— 语义与「同资源多弹药」完全一致：
       * 下标 0 = 第一条（主弹位），下标 1.. 由各自的模式决定：不使用=不参与、依次=与主弹轮转、
       * 同时=每发跟主弹一起打、随机=与主弹等概率。cycle 由炮塔自己持有（块级一份，按发射次数推进）。
       */
      public static BulletType[] freeShotBullets(BulletType[] freeAmmo, String[] modes, int[] cycle) {
         return freeShotBullets(freeAmmo, modes, cycle, null, null, null);
      }

      /**
       * 12/1(7)：免费弹药也带附加消耗输出 —— power[]/heat[] 与 freeAmmo 同序（缺省 0），
       * cost[0]=本次触发电力、cost[1]=热量：打哪颗按哪颗，同时射击逐颗累加。
       */
      public static BulletType[] freeShotBullets(BulletType[] freeAmmo, String[] modes, int[] cycle,
                                                 float[] power, float[] heat, float[] cost) {
         return freeShotBullets(freeAmmo, modes, cycle, power, heat, cost, -1f, -1f);
      }

      /**
       * 12/1(16)：免费弹药行之间也要讲成本顺序 —— 接入电力/有热源时，先打「带电力或热量成本且当前付得起」
       * 的那一行，付不起再回落到零成本行。否则主弹位恒为下标 0 的零成本行，电力/热量永远不结算
       * （用户口径：接电后应优先消耗电力，而不是无限免费弹药）。
       * availPower &lt; 0 = 不判电力，availHeat &lt; 0 = 不判热量（老调用路径保持原口径）。
       */
      public static BulletType[] freeShotBullets(BulletType[] freeAmmo, String[] modes, int[] cycle,
                                                 float[] power, float[] heat, float[] cost,
                                                 float availPower, float availHeat) {
         if (freeAmmo == null || freeAmmo.length == 0) return NO_BULLETS;
         int nonSim = 0, seqCnt = 0, randCnt = 0;
         for (int i = 1; i < freeAmmo.length; i++) {
            String m = freeMode(modes, i);
            if ("sim".equals(m)) continue;
            if (!"seq".equals(m) && !"rand".equals(m)) continue;
            nonSim++;
            if ("rand".equals(m)) randCnt++;
            else seqCnt++;
         }
         int mainIdx = 0;
         if (nonSim > 0) {
            int pick = 0;
            if (randCnt > 0) {
               pick = Mathf.random(nonSim + 1);
            } else if (seqCnt > 0) {
               int c = cycle == null ? 0 : Math.max(0, cycle[0]);
               pick = c % (nonSim + 1);
               if (cycle != null) cycle[0] = (c + 1) & 0x3FFFF;
            }
            if (pick > 0) {
               int seen = 0;
               for (int i = 1; i < freeAmmo.length; i++) {
                  String m = freeMode(modes, i);
                  if (!"seq".equals(m) && !"rand".equals(m)) continue;
                  seen++;
                  if (seen == pick) { mainIdx = i; break; }
               }
            }
         } else if (availPower >= 0f || availHeat >= 0f) {
            // 没有任何 依次/随机 行时，主弹位按「先烧电/热、付不起再白嫖」挑。
            int zeroIdx = -1;
            boolean charged = false;
            for (int i = 0; i < freeAmmo.length; i++) {
               if (freeAmmo[i] == null) continue;
               float p = altCost(power, i, 0f), h = altCost(heat, i, 0f);
               if (p > 0f || h > 0f) {
                  if (rowAffordable(p, h, availPower, availHeat)) { mainIdx = i; charged = true; break; }
               } else if (zeroIdx < 0) {
                  zeroIdx = i;
               }
            }
            if (!charged) mainIdx = zeroIdx >= 0 ? zeroIdx : 0;
         }
         int sims = 0;
         for (int i = 1; i < freeAmmo.length; i++) if ("sim".equals(freeMode(modes, i))) sims++;
         if (cost != null) {
            // 老内容（没有 freeAmmoPower/freeAmmoHeat）保持原口径：本门每发 × 颗数，由 consume 自己乘。
            boolean perRow = (power != null && power.length > 0) || (heat != null && heat.length > 0);
            if (!perRow) {
               cost[0] = -1f;
               cost[1] = -1f;
            } else {
               float sp = altCost(power, mainIdx, 0f), sh = altCost(heat, mainIdx, 0f);
               for (int i = 1; i < freeAmmo.length; i++) {
                  if (!"sim".equals(freeMode(modes, i))) continue;
                  sp += altCost(power, i, 0f);
                  sh += altCost(heat, i, 0f);
               }
               cost[0] = sp;
               cost[1] = sh;
            }
         }
         if (sims == 0) return new BulletType[]{freeAmmo[mainIdx]};
         BulletType[] out = new BulletType[1 + sims];
         out[0] = freeAmmo[mainIdx];
         int k = 1;
         for (int i = 1; i < freeAmmo.length; i++) {
            if ("sim".equals(freeMode(modes, i))) out[k++] = freeAmmo[i];
         }
         return out;
      }

      static final BulletType[] NO_BULLETS = new BulletType[0];

      /**
       * 12/1(9)：按「整张表逐行下发」的数组取本资源的一组行（主行+同资源额外行），
       * 再走与免费行完全相同的四档派发。武器没绑 ammo 也照样拿得到额外弹/模式/每行电力热量。
       * @return null = 老内容没有逐行数组 / 该资源在表里没有行（调用方回退旧路径）
       */
      /** 旧 4 参口径：不判电力/热量存量（保持既有调用方二进制兼容）。 */
      public static BulletType[] tableRowBullets(TurretBarrel block, String res, int[] cycle, float[] cost) {
         return tableRowBullets(block, res, cycle, cost, -1f, -1f);
      }

      public static BulletType[] tableRowBullets(TurretBarrel block, String res, int[] cycle, float[] cost,
                                                 float availPower, float availHeat) {
         return tableRowBullets(block, res, cycle, cost, availPower, availHeat, "");
      }

      /** 12/2：按武器取行 —— ownerKey 非空时只取「本门武器自己的行 + 炮塔级共用行（owner 为空）」，
       *  每门武器的弹药表互不影响；"" = 老口径（所有行都取）。 */
      public static BulletType[] tableRowBullets(TurretBarrel block, String res, int[] cycle, float[] cost,
                                                 float availPower, float availHeat, String ownerKey) {
         if (block == null || block.ammoTableBullets == null || block.ammoTableBullets.length == 0) return null;
         String want = res == null ? "" : res;
         // 12/1(19)：0 级完全平行 —— 表内空资源行与块级 freeAmmo* 并成同一个池，
         // 块级那几条接在表内行之后，模式/依次/同时/随机/轮转全部一套，不再分两个入口。
         boolean freePool = want.isEmpty();
         int n = 0;
         for (int i = 0; i < block.ammoTableBullets.length; i++) {
            if (block.ammoTableBullets[i] == null) continue;
            if (!rowOwnedBy(block, i, ownerKey)) continue;
            String r = i < block.ammoTableRes.length && block.ammoTableRes[i] != null ? block.ammoTableRes[i] : "";
            if (want.equals(r)) n++;
         }
         // 12/2：compileAmmoRows 会把「空资源行」同时写进 ammoTableRes 与 freeAmmoTypes（同一批行两份）。
         // 整表已经有空资源行时，块级 freeAmmoTypes 就是这批行的镜像，再接一次会让同一行入池两次
         // （表现：配了 3 颗弹，其中一颗一次打两发、另一颗永远不打 —— 多弹药整体错位）。
         // 只在整表没有空资源行时（老内容：仅有块级 freeAmmo*）才把块级那几条接进同一个池。
         boolean tableHasFree = false;
         if (freePool) {
            for (int i = 0; i < block.ammoTableBullets.length; i++) {
               if (block.ammoTableBullets[i] == null) continue;
               if (!rowOwnedBy(block, i, ownerKey)) continue;
               String r = i < block.ammoTableRes.length && block.ammoTableRes[i] != null ? block.ammoTableRes[i] : "";
               if (want.equals(r)) { tableHasFree = true; break; }
            }
         }
         if (freePool && !tableHasFree && block.freeAmmoTypes != null) {
            for (BulletType b : block.freeAmmoTypes) if (b != null) n++;
         }
         if (n == 0) return null;
         BulletType[] bs = new BulletType[n];
         String[] ms = new String[n];
         float[] pw = new float[n];
         float[] ht = new float[n];
         int k = 0;
         for (int i = 0; i < block.ammoTableBullets.length; i++) {
            BulletType b = block.ammoTableBullets[i];
            if (b == null) continue;
            if (!rowOwnedBy(block, i, ownerKey)) continue;
            String r = i < block.ammoTableRes.length && block.ammoTableRes[i] != null ? block.ammoTableRes[i] : "";
            if (!want.equals(r)) continue;
            bs[k] = b;
            ms[k] = i < block.ammoTableModes.length ? block.ammoTableModes[i] : "";
            pw[k] = i < block.ammoTablePower.length ? block.ammoTablePower[i] : 0f;
            ht[k] = i < block.ammoTableHeat.length ? block.ammoTableHeat[i] : 0f;
            k++;
         }
         if (freePool && !tableHasFree && block.freeAmmoTypes != null) {
            for (int j = 0; j < block.freeAmmoTypes.length; j++) {
               BulletType b = block.freeAmmoTypes[j];
               if (b == null) continue;
               bs[k] = b;
               ms[k] = j < block.freeAmmoModes.length ? block.freeAmmoModes[j] : "";
               pw[k] = j < block.freeAmmoPower.length ? block.freeAmmoPower[j] : 0f;
               ht[k] = j < block.freeAmmoHeat.length ? block.freeAmmoHeat[j] : 0f;
               k++;
            }
         }
         return freeShotBullets(bs, ms, cycle, pw, ht, cost, availPower, availHeat);
      }

      /** 本门额外弹药的模式（越界/未写 = 不使用）。 */
      private static String altMode(WeaponDef w, int i) {
         if (w == null || w.ammoAltModes == null || i < 0 || i >= w.ammoAltModes.length) return "";
         String m = w.ammoAltModes[i];
         return m == null ? "" : m.trim().toLowerCase();
      }

      /** 把 ammoAltIndices 解析成真实子弹（下标越界 / weaponBullets 缺位的一律跳过）。 */
      public static BulletType[] altBullets(WeaponDef w, BulletType[] custom) {
         if (w == null || custom == null || w.ammoAltIndices == null || w.ammoAltIndices.length == 0) {
            return NO_BULLETS;
         }
         int n = 0;
         for (int i = 0; i < w.ammoAltIndices.length; i++) {
            int id = w.ammoAltIndices[i];
            if (id >= 0 && id < custom.length && custom[id] != null) n++;
         }
         if (n == 0) return NO_BULLETS;
         BulletType[] out = new BulletType[n];
         int k = 0;
         for (int i = 0; i < w.ammoAltIndices.length; i++) {
            int id = w.ammoAltIndices[i];
            if (id >= 0 && id < custom.length && custom[id] != null) out[k++] = custom[id];
         }
         return out;
      }

      /**
       * 同资源多弹药（12/1(4)）：「这一发」的主弹位实际弹种。
       * 规则（每行各选一种使用方式，行内开关决定）：
       *   · 不使用：不参与，主弹位仍是主弹；
       *   · 依次射击：与主弹轮转（主弹 → 依次行 1 → 依次行 2 → 主弹…），按本门发射次数推进；
       *   · 随机射击：与主弹等概率随机取一颗（存在随机行时优先按随机走）；
       *   · 同时射击：不占主弹位，见 simBullets()，每发跟主弹一起打出去。
       * 没有额外弹药或全是「同时」时直接返回主弹，老内容行为不变。
       */
      public static BulletType shotBullet(WeaponDef w, BulletType base, BulletType[] custom) {
         int pick = shotBulletIndex(w, custom);
         if (pick < 0) return base;
         BulletType[] alts = altBullets(w, custom);
         return pick < alts.length && alts[pick] != null ? alts[pick] : base;
      }

      /** 主弹位这一发实际选中 alts[] 的哪一个（-1 = 主弹）。会推进「依次射击」的轮次。 */
      public static int shotBulletIndex(WeaponDef w, BulletType[] custom) {
         BulletType[] alts = altBullets(w, custom);
         if (alts.length == 0) return -1;
         int nonSim = 0, seqCnt = 0, randCnt = 0;
         for (int i = 0; i < alts.length; i++) {
            String m = altMode(w, i);
            if ("sim".equals(m)) continue;
            if (!"seq".equals(m) && !"rand".equals(m)) continue;   // 不使用/未识别：不参与任何一组
            nonSim++;
            if ("rand".equals(m)) randCnt++;
            else seqCnt++;
         }
         if (nonSim == 0) return -1;                         // 只有「同时射击」：主弹位不变
         int pick;
         if (randCnt > 0) {
            pick = Mathf.random(nonSim + 1);                 // 0 = 主弹，1..nonSim = 候选行（等概率）
         } else if (seqCnt > 0) {
            int span = nonSim + 1;
            pick = Math.max(0, w.ammoCycle) % span;
            w.ammoCycle = (w.ammoCycle + 1) & 0x3FFFF;
         } else {
            return -1;
         }
         if (pick <= 0) return -1;
         int seen = 0;
         for (int i = 0; i < alts.length; i++) {
            String m = altMode(w, i);
            if (!"seq".equals(m) && !"rand".equals(m)) continue;
            seen++;
            if (seen == pick) return i;
         }
         return -1;
      }

      /** 同时射击：每发要和主弹一起打出去的子弹（可能多颗）。 */
      public static BulletType[] simBullets(WeaponDef w, BulletType[] custom) {
         BulletType[] alts = altBullets(w, custom);
         if (alts.length == 0) return NO_BULLETS;
         int c = 0;
         for (int i = 0; i < alts.length; i++) if ("sim".equals(altMode(w, i))) c++;
         if (c == 0) return NO_BULLETS;
         BulletType[] out = new BulletType[c];
         int k = 0;
         for (int i = 0; i < alts.length; i++) {
            if ("sim".equals(altMode(w, i))) out[k++] = alts[i];
         }
         return out;
      }

      /** 一次触发要打出去的完整弹种列表：[主弹, 同时射击的额外弹...]。没有额外弹药时只含主弹。 */
      public static BulletType[] shotBullets(WeaponDef w, BulletType base, BulletType[] custom) {
         return shotBullets(w, base, custom, null);
      }

      /** 额外弹药第 i 颗的每发电力/热量（数组短了就按 def）。 */
      private static float altCost(float[] arr, int i, float def) {
         if (arr == null || i < 0 || i >= arr.length) return def;
         return Math.max(0f, arr[i]);
      }

      /**
       * 12/1(7)：附加消耗下放到弹药行 —— cost[0] = 本次触发本门要扣的电力，cost[1] = 热量。
       * 打哪颗按哪颗算：主弹位被替换成额外弹药就用那颗的值；同时射击逐颗累加（不再乘「弹数」）。
       */
      public static BulletType[] shotBullets(WeaponDef w, BulletType base, BulletType[] custom, float[] cost) {
         BulletType[] alts = altBullets(w, custom);
         int pick = shotBulletIndex(w, custom);
         BulletType main = pick < 0 ? base : alts[pick];
         float pw = pick < 0 ? w.powerPerShot : altCost(w.ammoAltPower, pick, 0f);
         float ht = pick < 0 ? w.heatPerShot : altCost(w.ammoAltHeat, pick, 0f);
         int sims = 0;
         for (int i = 0; i < alts.length; i++) if ("sim".equals(altMode(w, i))) sims++;
         if (cost != null) {
            // 老内容（没有 ammoAltPower/ammoAltHeat 数组）保持原口径：本门每发 × 颗数，由 consume 自己乘；
            // 新内容（编辑器行内写了值）才按「打哪颗扣哪颗」逐颗累加。
            boolean perRow = alts.length == 0
                || (w.ammoAltPower != null && w.ammoAltPower.length > 0)
                || (w.ammoAltHeat != null && w.ammoAltHeat.length > 0);
            if (!perRow) {
               cost[0] = -1f;
               cost[1] = -1f;
            } else {
               float sp = 0f, sh = 0f;
               for (int i = 0; i < alts.length; i++) {
                  if (!"sim".equals(altMode(w, i))) continue;
                  sp += altCost(w.ammoAltPower, i, 0f);
                  sh += altCost(w.ammoAltHeat, i, 0f);
               }
               cost[0] = pw + sp;
               cost[1] = ht + sh;
            }
         }
         if (sims == 0) return new BulletType[]{main};
         BulletType[] out = new BulletType[sims + 1];
         out[0] = main;
         int k = 1;
         for (int i = 0; i < alts.length; i++) {
            if ("sim".equals(altMode(w, i))) out[k++] = alts[i];
         }
         return out;
      }

      /**
       * 炮塔自有弹药池（11/8 修：「设了子弹却打不出去」的根因）。
       *
       * 反编译实证：本版本 ItemTurret 的弹药存在 Turret$TurretBuild.ammo（Seq&lt;AmmoEntry&gt;，
       * 每个 ItemEntry 带 item/amount + totalAmmo 计数），【不在】建筑的 ItemModule items 里 ——
       * 炮塔的 handleItem 走的是 ammo 序列。所以旧实现用 items.get(copper) 判资源永远为 0，
       * consume() 恒 false ⇒ 层武器一枪不放。
       */
      public interface AmmoPool {
         /** 池内该物品可用数量；返回 -1 = 本池不认这个物品（调用方回退普通 ItemModule）。 */
         int count(Item item);
         /** 扣掉 n 个（调用前已确认可用数量足够）。 */
         void drain(Item item, int n);
      }

      /**
       * 本门武器是否「自带弹药」：配了内联子弹（weaponBullets[bulletIndex] 有效）。
       *
       * 11/8 关键语义（用户：配了子弹却打不出去）：内联子弹就是这门武器自己的弹药，
       * 不需要炮塔主弹药池，也不该再吃 ammoPerShot/resource 那道门槛 —— 否则玩家在
       * 「消耗资源」里顺手选了 copper、又没往炮塔塞铜时，这门武器会永远停在 consume 失败。
       * 想用「打完就停」的弹药机制时，别配内联子弹，改用 ammo 借用 ammoTypes。
       */
      public static boolean selfAmmo(WeaponDef w, BulletType[] custom) {
         return w != null && w.bulletIndex >= 0 && custom != null
            && w.bulletIndex < custom.length && custom[w.bulletIndex] != null;
      }

      /**
       * 资源消耗（三个 Build 共用）：resourceType = item / liquid / power，与弹种键 ammo 解耦。
       * 返回 false = 资源不足本门本轮停火（drive 不会重置冷却，补给后下一 tick 立刻发射）。
       * API 均由 javap 实证：ItemModule.get/remove、LiquidModule.get/remove(Liquid,float)、
       * PowerGraph.getBatteryStored()/useBatteries(float)、ContentLoader.item/liquid(String)。
       */
      public static boolean consume(WeaponDef w, ItemModule items, LiquidModule liquids, PowerModule power) {
         return consume(w, null, items, liquids, power, false);
      }

      /** 无炮塔弹药池版本（能量/激光炮塔用），infinite = 作弊/沙盒只判不扣；heatAvailable 见下。 */
      public static boolean consume(WeaponDef w, ItemModule items, LiquidModule liquids, PowerModule power,
                                    boolean infinite, float heatAvailable) {
         return consume(w, null, items, liquids, power, infinite, heatAvailable);
      }

      /** 无炮塔弹药池版本（能量/激光炮塔用），infinite = 作弊/沙盒只判不扣。 */
      public static boolean consume(WeaponDef w, ItemModule items, LiquidModule liquids, PowerModule power,
                                    boolean infinite) {
         return consume(w, null, items, liquids, power, infinite, -1f);
      }

      /** 同上，但物品优先从炮塔自有弹药池扣（ItemTurret 必须走这条，否则永远判不足）。 */
      public static boolean consume(WeaponDef w, AmmoPool pool, ItemModule items,
                                    LiquidModule liquids, PowerModule power) {
         return consume(w, pool, items, liquids, power, false);
      }

      /**
       * @param infinite 作弊/沙盒模式：与原版 useAmmo() 的 `if(cheating()) return peekAmmo();` 一致 ——
       *                 只判能不能打（不扣），否则沙盒里炮塔自带的 1 发主弹药被扣光后层武器就永久停火。
       */
      public static boolean consume(WeaponDef w, AmmoPool pool, ItemModule items,
                                    LiquidModule liquids, PowerModule power, boolean infinite) {
         return consume(w, pool, items, liquids, power, infinite, -1f);
      }

      /**
       * @param infinite 作弊/沙盒模式：与原版 useAmmo() 的 `if(cheating()) return peekAmmo();` 一致 ——
       *                 只判能不能打（不扣），否则沙盒里炮塔自带的 1 发主弹药被扣光后层武器就永久停火。
       * @param heatAvailable 炮塔本帧可用热量（heatReq）；<0 = 该炮塔没配置 heatRequirement，热量类型不做门槛。
       *                 热量在引擎里是持续热源供给，不是可扣库存，所以 heat 只判「本帧供给 >= 每发需求」，不扣。
       */
      public static boolean consume(WeaponDef w, AmmoPool pool, ItemModule items,
                                    LiquidModule liquids, PowerModule power, boolean infinite,
                                    float heatAvailable) {
         return consume(w, pool, items, liquids, power, infinite, heatAvailable, 1);
      }

      /**
       * 12/1(4)：同一发触发打出多颗弹（同时射击）时，资源按颗数叠加扣除。
       * @param times 本发实际打出去的弹数（1 = 老行为完全不变）。
       */
      public static boolean consume(WeaponDef w, ItemModule items, LiquidModule liquids, PowerModule power,
                                    boolean infinite, float heatAvailable, int times) {
         return consume(w, null, items, liquids, power, infinite, heatAvailable, times);
      }

      /**
       * 12/1(4)：同一发触发打出多颗弹（同时射击）时，资源按颗数叠加扣除。
       * @param times 本发实际打出去的弹数（1 = 老行为完全不变）。
       */
      public static boolean consume(WeaponDef w, AmmoPool pool, ItemModule items,
                                    LiquidModule liquids, PowerModule power, boolean infinite,
                                    float heatAvailable, int times) {
         return consume(w, pool, items, liquids, power, infinite, heatAvailable, times, -1f, -1f);
      }

      /**
       * 12/1(7)：附加消耗下放到弹药行 —— 电力/热量不再按「本门每发 × 弹数」算，
       * 而是由调用方按「这次实际打出去的每颗子弹」累加好再传进来。
       * @param pwShot 本次触发要扣的电力（<0 = 用老口径：powerPerShot × 弹数）
       * @param htShot 本次触发要扣的热量（<0 = 用老口径：heatPerShot × 弹数）
       */
      public static boolean consume(WeaponDef w, ItemModule items, LiquidModule liquids, PowerModule power,
                                    boolean infinite, float heatAvailable, int times,
                                    float pwShot, float htShot) {
         return consume(w, null, items, liquids, power, infinite, heatAvailable, times, pwShot, htShot);
      }

      /**
       * 12/1(7)：同上；物品从炮塔自有弹药池扣。
       */
      public static boolean consume(WeaponDef w, AmmoPool pool, ItemModule items,
                                    LiquidModule liquids, PowerModule power, boolean infinite,
                                    float heatAvailable, int times, float pwShot, float htShot) {
         return consume(w, pool, items, liquids, power, infinite, heatAvailable, times, pwShot, htShot,
            null, null, 0);
      }

      /**
       * 12/1(8)：自动选弹路径 —— 本发用「弹药表里挑中的那一行」而不是本门固定字段扣费。
       * @param resName  非 null = 覆盖资源名（""=免费，不扣资源）
       * @param resType  item / liquid
       * @param resUnits 本发要扣的资源单位数（液体=每发单位；物品=1 或「每 N 发」窗口算出的 0/1）
       */
      public static boolean consume(WeaponDef w, AmmoPool pool, ItemModule items,
                                    LiquidModule liquids, PowerModule power, boolean infinite,
                                    float heatAvailable, int times, float pwShot, float htShot,
                                    String resName, String resType, int resUnits) {
         int mul = Math.max(1, times);
         boolean override = resName != null;
         int n;
         String type;
         String name;
         if (override) {
            name = resName;
            type = resType == null || resType.isEmpty() ? "item" : resType.toLowerCase();
            n = Math.max(0, resUnits);
         } else {
            n = w.ammoPerShot;
            type = w.resourceType == null || w.resourceType.isEmpty()
               ? "item" : w.resourceType.toLowerCase();
            name = (w.resource == null || w.resource.isEmpty()) ? w.ammo : w.resource;
            if (name == null) name = "";
         }
         // 旧内容兼容：resourceType=power/heat 是 11/30 之前「电力/热量也走资源槽」的写法，
         // 那时数量存在 ammoPerShot 里；现在电力/热量各有独立字段，缺省就沿用旧数量。
         boolean legacyPower = !override && type.equals("power");
         boolean legacyHeat = !override && type.equals("heat");
         // 11/30「装填 1 个资源能给多少发」：shotsPerItem>1 时每 N 发只扣 1 个。
         // 这里只做判断，不推进计数：计数必须在本次消耗全部校验通过、真要发射时才 ++（见末尾），
         // 否则一次失败（电力/资源不足）就把「该扣的那发」顶过去，白打一发且扣费节奏与发射数错位。
         boolean shotsMode = !override && w.useRes && !legacyPower && !legacyHeat
            && w.shotsPerItem > 1 && !name.isEmpty();
         if (shotsMode) n = (w.shotCounter % w.shotsPerItem) == 0 ? 1 : 0;
         // 11/30(2)「物品 1 个 = 1 发」：固体弹药表里数量=1（缺省）就是每发扣 1 个。
         // 旧实现只有 shotsPerItem>1 才扣，数量=1 时 n=0 ⇒ 永不扣（与「一一对应」相反）。
         // 只补物品链，且必须满足：有资源名、开了资源开关、不是液体/气体（单位/发）、不是旧 power/heat，
         // 数量显式=0（不消耗）时保持免费。
         boolean itemLike = !type.equals("liquid") && !legacyPower && !legacyHeat;
         if (!override && !shotsMode && itemLike && w.useRes && n <= 0 && w.shotsPerItem >= 1 && !name.isEmpty()) n = 1;
         float pw = w.powerPerShot > 0.0F ? w.powerPerShot : (legacyPower ? n : 0.0F);
         float ht = w.heatPerShot > 0.0F ? w.heatPerShot : (legacyHeat ? n : 0.0F);
         // 本次触发要扣的资源单位数：一般 = 每发单位 × 弹数；「每 N 发扣 1 个」按子弹数精确记账
         // （窗口 [counter, counter+mul) 内落在 N 的整数倍上的子弹数，第 1 发仍然要扣，与旧节奏一致）。
         int costUnits;
         if (shotsMode) {
            int k = w.shotsPerItem;
            int c = w.shotCounter;
            costUnits = Math.max(0, (c + mul - 1) / k - (c + k - 1) / k + 1);
         } else {
            costUnits = n * mul;
         }
         // 12/1(7)：显式传进来的每颗累加值优先；老调用（<0）仍按「本门每发 × 弹数」。
         float pwCost = pwShot >= 0f ? pwShot : pw * mul;
         float htCost = htShot >= 0f ? htShot : ht * mul;
         // 三条消耗各受自己的开关管辖：开关关掉 = 整条跳过（不扣、不卡发射），与填了多少数值无关。
         boolean needRes = w.useRes && !legacyPower && !legacyHeat && costUnits > 0;
         boolean needPower = w.usePower && pwCost > 0.0F;
         boolean needHeat = w.useHeat && htCost > 0.0F;
         if (!needRes && !needPower && !needHeat) {
            if (shotsMode) w.shotCounter += mul;
            return true;
         }

         // ---- 先全部校验（不过就一门都不扣，避免扣了资源又因电力不足白丢） ----
         Liquid liq = null;
         if (needRes && type.equals("liquid")) {
            if (!name.isEmpty()) {
               liq = Vars.content.liquid(name);
               if (liq == null || liquids == null || liquids.get(liq) < costUnits) return false;
            }
         }
         Item item = null;
         boolean fromPool = false;
         int poolAvail = -1;
         if (needRes && !type.equals("liquid")) {
            if (!name.isEmpty()) {          // 旧内容兼容：只填 ammoPerShot 没填资源名 = 不扣、照常开火
               item = Vars.content.item(name);
               if (item == null) return false;
               if (pool != null) {
                  int avail = pool.count(item);
                  if (avail >= 0) {          // 本池认这个物品 ⇒ 只扣池内，不误判成「不足」
                     fromPool = true;
                     poolAvail = avail;
                     if (avail < costUnits) return false;
                  }
               }
               if (!fromPool && (items == null || items.get(item) < costUnits)) return false;
            }
         }
         if (needPower && (power == null || power.graph == null || power.graph.getBatteryStored() < pwCost)) {
            return false;
         }
         if (needHeat && heatAvailable >= 0.0F && heatAvailable < htCost) return false;

         // ---- 再逐项扣减（热量是引擎持续热源供给，不是可扣库存，只判不扣） ----
         if (needRes) {
            if (type.equals("liquid")) {
               if (liq != null && !infinite) liquids.remove(liq, (float) costUnits);
            } else if (item != null) {
               if (!infinite) {
                  if (fromPool) pool.drain(item, costUnits);
                  else items.remove(item, costUnits);
               }
            }
         }
         if (needPower && !infinite) power.graph.useBatteries(pwCost);
         if (shotsMode) w.shotCounter += mul;
         return true;
      }

      /** 每门武器独立：计算本次触发各发角度（含 shootCone 扩散 + inaccuracy 随机），纯函数可单测。 */
      public static float[] shotAngles(WeaponDef w, float baseAngle) {
         int n = Math.max(1, w.shots);
         float[] out = new float[n];
         float spreadStep = w.shootCone > 0.0001f ? w.shootCone : 0f;
         for (int s = 0; s < n; s++) {
            float spread = spreadStep * (s - (n - 1) / 2f);
            out[s] = baseAngle + spread + Mathf.range(w.inaccuracy);
         }
         return out;
      }

      /** 每门武器独立：后坐把炮口沿炮塔方向回拉（像素→世界单位 0.25）。 */
      public static float recoilPullback(WeaponDef w) { return w.recoil * 0.25f; }

      /** 每门武器独立：当前目标对该门武器是否有效（射程/索敌类型/最小射程），纯函数可单测。 */
      public static boolean targetValid(WeaponDef w, Posc target, float dist, BulletType sample) {
         return targetValid(w, target, dist, sample, 0f);
      }

      /**
       * 12/4(2)：带「炮塔固定射程」优先级的重载。
       * overrideRange > 0 = 炮塔侧固定射程：直接以它判够不够得到，压过本门射程超控与弹药自身射程
       * （否则固定射程开大了，远处目标会在这里被本门原生射程判成无效 → 一门都不打）。
       */
      public static boolean targetValid(WeaponDef w, Posc target, float dist, BulletType sample, float overrideRange) {
         if (target == null) return false;
         boolean flying = target instanceof Unit && ((Unit) target).isFlying();
         if (flying && !w.targetAir) return false;
         if (!flying && !w.targetGround) return false;
         float wRange = overrideRange > 0f ? overrideRange
            : (w.range > 0 ? w.range : (sample != null ? sample.range : 0f));
         if (wRange > 0 && dist > wRange) return false;
         if (w.minRange > 0 && dist < w.minRange) return false;
         return true;
      }

      /**
       * 12/4(2)：固定射程的「飞行层」—— 算出「让这颗弹真的飞到 fixed 距离」需要的 lifetime。
       * 返回 <= 0 = 不改飞行（射程不来自飞行：召唤/撤回单位弹、静止光束），只做判定层。
       * 只返回值，不改对象：调用方在 create 期间临时套用、创建完立刻还原，避免污染全局共享的 BulletType。
       * 与 BulletType.calculateRange() 同式反解：range(t) = v*(1-(1-d)^t)/d（d=0 退化成 v*t）。
       */
      public static float fixedFlightLifetime(BulletType t, float fixed) {
         if (t == null || fixed <= 0f) return -1f;
         if (t.spawnUnit != null || t.despawnUnit != null) return -1f;
         float v = t.speed;
         if (v <= 0.01f) return -1f;
         float d = Mathf.zero(t.drag) ? 0f : t.drag;
         float life;
         if (d <= 0f) {
            life = fixed / v;
         } else {
            float k = 1f - fixed * d / v;      // 终端速度 v/d：k<=0 表示再久也飞不到
            if (k <= 0.0001f) return -1f;
            life = (float)(Math.log(k) / Math.log(1f - d));
         }
         if (life <= 0f || Float.isNaN(life) || Float.isInfinite(life)) return -1f;
         return life;
      }

   /** 一次触发要发射的一个炮口：用哪门武器、局部坐标（像素×0.25，x=右 / y=前）。 */
   public static class Shot {
      public final WeaponDef w;
      public final float x, y;
      Shot(WeaponDef w, float x, float y) { this.w = w; this.x = x; this.y = y; }
   }

   /** 交替射击半周期：每次 planShot() 翻转一次 ⇒ 同一次触发内所有配对武器同侧开火。
    *  初值 true，首次翻转后为 false ⇒ 第一枪从「源门（右炮管）」开始，与视觉顺序一致。 */
   boolean mirrorHalf = true;

   /**
    * 11/8 镜像射击模式：把「层镜像」派生出的成对武器展开成本次触发的炮口序列。
    *  · mirrorAlternate=true（缺省，原版 duo 双管就是交替）→ 每次触发只开一侧，左右轮流；
    *  · mirrorAlternate=false → 两侧同帧齐射（本功能之前的旧行为）。
    * 非成对武器每门各发一次；WeaponDef.mirror（老字段，独立武器列表）照旧在同门 -x 再发一组。
    * 除 mirrorHalf 的一次翻转外无副作用 —— 单测连续调用即可断言左右轮换。
    */
   public Seq<Shot> planShot() {
      Seq<Shot> out = new Seq<>();
      mirrorHalf = !mirrorHalf;
      for (int i = 0; i < weapons.size; i++) {
         WeaponDef w = weapons.get(i);
         if (w.mirrorOf >= 0) continue;                    // 镜像副本由源门统一派发，自身不单独开火
         float wx = (w.fireX + w.shootX) * 0.25f;
         float wy = (w.fireY + w.shootY) * 0.25f;
         boolean pair = w.mirrorPartner >= 0 && w.mirrorPartner < weapons.size;
         if (pair && w.mirrorAlternate) {
            WeaponDef pick = mirrorHalf ? weapons.get(w.mirrorPartner) : w;
            out.add(new Shot(pick, (pick.fireX + pick.shootX) * 0.25f, (pick.fireY + pick.shootY) * 0.25f));
            continue;
         }
         out.add(new Shot(w, wx, wy));
         if (w.mirror) out.add(new Shot(w, -wx, wy));
         if (pair) {
            WeaponDef m = weapons.get(w.mirrorPartner);
            out.add(new Shot(m, (m.fireX + m.shootX) * 0.25f, (m.fireY + m.shootY) * 0.25f));
         }
      }
      return out;
   }

   /** 每 tick 驱动一次；没有武器时只有一次判空返回，与旧版行为一致。 */
   public void drive(WeaponHost host) {
         if (weapons == null || weapons.size == 0) return;
         if (weaponReloads == null || weaponReloads.length != weapons.size) {
            weaponReloads = new float[weapons.size];
         }
         if (!host.weaponHasTarget()) return;
         float step = host.weaponStep();
         for (int i = 0; i < weapons.size; i++) {
            WeaponDef w = weapons.get(i);
            if (!host.weaponTargetValid(w)) continue;   // 目标对该门武器无效→不发射（冷却保留，待有效目标出现即射）
            float period = w.reload > 0.0F ? w.reload : host.weaponBasePeriod();
            if (period <= 0.0F) continue;
            weaponReloads[i] += step;
            if (weaponReloads[i] >= period && host.weaponFire(w)) {
               weaponReloads[i] %= period;
            }
         }
      }
   }

   public class TurretBarrelBuild extends ItemTurretBuild implements WeaponHost {
      float curBx = 0.0F;
      float curBy = 0.0F;
      /** 资源不足只提示一次（诊断用，避免每 tick 刷日志）。 */
      boolean warnedNoRes = false;
      /** 12/1(8)：自动选弹的物品「1 个打 N 发」按资源名计数（只跑在内存，每座炮塔一份）。 */
      ObjectIntMap<String> autoCounters = new ObjectIntMap<>();

      /**
       * 11/8：把「消耗资源」接到炮塔真正的弹药池上（ItemTurret 的弹药在 ammo 序列里）。
       * 认得的物品返回池内数量；不认得的返回 -1，交给通用 ItemModule 分支（兼容非弹种物品）。
       */
      private final WeaponRuntime.AmmoPool ammoPool = new WeaponRuntime.AmmoPool() {
         @Override
         public int count(Item item) {
            if (!((TurretBarrel) block).ammoTypes.containsKey(item)) return -1;
            for (int i = 0; i < ammo.size; i++) {
               AmmoEntry e = ammo.get(i);
               if (e instanceof ItemEntry && ((ItemEntry) e).item == item) return e.amount;
            }
            return 0;   // 是本炮塔的弹种但当前没有存量
         }

         @Override
         public void drain(Item item, int n) {
            for (int i = 0; i < ammo.size; i++) {
               AmmoEntry e = ammo.get(i);
               if (e instanceof ItemEntry && ((ItemEntry) e).item == item) {
                  e.amount -= n;
                  totalAmmo = Math.max(0, totalAmmo - n);
                  if (e.amount <= 0) ammo.remove(i);
                  return;
               }
            }
         }
      };

      /**
       * 层武器发射口（11/8 修复两处致命问题）：
       * ① 原版 TurretBuild.bullet() 的 xOffset/yOffset 是【炮塔局部坐标】（内部再按 rotation-90 旋转），
       *    angleOffset 是【相对 rotation 的角】。旧实现把世界坐标和绝对角传进去 ⇒ 旋转两次，
       *    开火点一偏离中心就打偏/打歪。
       * ② 原版 bullet() 开头有 `!consumeAmmoOnce && !hasAmmo()` 就 return —— 层武器有自己的子弹与
       *    资源规则，不该被「主弹药空」拖停。发射瞬间把 consumeAmmoOnce 置 true 即可原样复用
       *    原版弹道（lifeScl / 命中特效 / 音效 / 后坐 / heat）而不查主弹药、也不额外 useAmmo()。
       */
      private void weaponShoot(BulletType type, float xOffset, float yOffset, float angleOffset) {
         TurretBarrel block = (TurretBarrel) this.block;
         boolean prev = block.consumeAmmoOnce;
         block.consumeAmmoOnce = true;
         try {
            this.bullet(type, xOffset, yOffset, angleOffset, null);
         } finally {
            block.consumeAmmoOnce = prev;
         }
      }

      /** 动画时间轴（tick），可正可负；负值=反向回退中 */
      public float animTicks = 0f;

      /** fires:true 层的炮口缓存；null=尚未解析，空=无开火层(回退旧逻辑) */
      Seq<Muzzle> muzzles;
      boolean muzzlesResolved = false;
      /** 独立武器运行时（层武器 + 独立列表合并） */
      WeaponRuntime weaponRuntime;

      /** 从 animSpec.layers 解析所有 fires:true 炮口（仅解析一次）。 */
      private void ensureMuzzles() {
         if (muzzlesResolved) return;
         muzzlesResolved = true;
         muzzles = new Seq<>();
         String spec = ((TurretBarrel) this.block).animSpec;
         if (spec == null || spec.trim().isEmpty()) return;
         try {
            JsonValue root = new JsonReader().parse(spec);
            JsonValue arr = root.get("layers");
            if (arr != null) {
               for (JsonValue layer : arr) {
                  if (layer.getBoolean("fires", false)) {
                     muzzles.add(new Muzzle(
                        layer.getFloat("fireX", 0f),
                        layer.getFloat("fireY", 0f),
                        layer.getFloat("recoil", 0f),
                        layer.getBoolean("mirror", false)));
                  }
               }
            }
         } catch (Throwable t) {
            Log.err("[TurretBarrel] 解析开火层失败", t);
         }
      }

      private WeaponRuntime ensureWeapons() {
         if (weaponRuntime == null) {
            TurretBarrel block = (TurretBarrel) this.block;
            weaponRuntime = WeaponRuntime.parse(block.animSpec);
            WeaponRuntime.warnMissingBullets(block.animSpec, block.weaponBullets);
            // 11/8 可诊断性：进图后 first_log 里能直接看到「这门炮塔到底认出了几门武器、子弹从哪来」，
            // 免得再靠猜「是不是没生效」。
            if (weaponRuntime.weapons.size > 0) {
               StringBuilder sb = new StringBuilder();
               for (int i = 0; i < weaponRuntime.weapons.size; i++) {
                  WeaponDef w = weaponRuntime.weapons.get(i);
                  boolean self = WeaponRuntime.selfAmmo(w, block.weaponBullets);
                  if (i > 0) sb.append(", ");
                  sb.append('#').append(i).append(self ? " 自带子弹#" + w.bulletIndex : " 借弹药池")
                    .append(" 装填").append(w.reload > 0 ? w.reload : block.reload);
               }
               Log.info("[TurretBarrel] @ 层武器 @ 门：@", block.name, weaponRuntime.weapons.size, sb);
            }
         }
         return weaponRuntime;
      }

      /**
       * 12/4：探测半径（世界单位）。0 = 未启用新逻辑，索敌完全走原版。
       * 只读 block 上的两个新字段，不写任何状态，纯函数式，便于反复调用（range()/findTarget() 都问它）。
       */
      float detectRadius() {
         TurretBarrel block = (TurretBarrel) this.block;
         if (block.detectRangeByAmmo) return maxAmmoRange();
         return block.detectRange > 0f ? block.detectRange : 0f;
      }

      /**
       * 12/4：本炮塔「当前弹药」的最大射程（世界单位，0 = 现在一颗能打的弹都没有）。
       * 「当前弹药」= 此刻真正能打出去的那几颗，不是「配置里配过的所有弹药」：
       *   ① 主弹药池里装着且还有余量的（ItemTurret 的 ammo 序列，amount>0）；
       *   ② 各门武器此刻手里的弹：自带子弹 / 绑定的物品弹种 / 绑定的液体弹 / 本门弹药表按现有资源挑中的那一行；
       *   ③ 不耗资源的那颗免费弹（永远可用）。
       *   + 各门武器自己填了 range（超控射程）的按它算，否则「看得到」会比「打得到」窄。
       * 弹药换了、某种弹药打光了、某行资源断了 ⇒ 这个值当场跟着变（这就是「当前」）。
       * 不看电/热：那是供能，不是弹药；付不起电/热的行仍按弹药算（真开火时另有供电闸）。
       */
      float maxAmmoRange() {
         TurretBarrel block = (TurretBarrel) this.block;
         // 12/4(2)：固定射程生效时，「所有弹药的最大射程」就是那个固定值
         //（探测范围=当前弹药最大射程 也跟着它走，不会去问各自的原生射程）。
         if (block.fixRangeOn()) return block.fixAmmoRange;
         float max = 0f;
         // ① 主弹药池：只算还没打光的那几种
         for (int i = 0; i < this.ammo.size; i++) {
            AmmoEntry e = this.ammo.get(i);
            if (e == null || e.amount <= 0) continue;
            BulletType b = e.type();
            if (b != null) max = Math.max(max, b.range);
         }
         // ② 逐门武器此刻手里的那颗
         WeaponRuntime rt = ensureWeapons();
         if (rt != null && rt.weapons != null) {
            for (int i = 0; i < rt.weapons.size; i++) {
               WeaponDef w = rt.weapons.get(i);
               if (w.range > 0f) max = Math.max(max, w.range);
               BulletType own = WeaponRuntime.liquidBullet(w, block.liquidAmmoTypes);
               if (own == null) own = WeaponRuntime.resolveBullet(w, block.weaponBullets, block.ammoTypes, null);
               if (own == null && block.hasTableAmmo()) {
                  // 本门弹药表「现在挑中的那一行」（纯读取，和开火时同一套挑行规则；电/热这里不判）
                  own = WeaponRuntime.pickAmmo(block, ammoPool, this.items, this.liquids,
                     new String[4], -1f, -1f, w.ownerKey == null ? "" : w.ownerKey);
               }
               // 借主弹药池的门：当前就是池里装填的那一颗（用原版 peekAmmo，不走本类的兜底，
               // 免得把「配过但池里没有」的弹种算成当前弹药）
               if (own == null) own = super.peekAmmo();
               if (own != null) max = Math.max(max, own.range);
            }
         }
         // ③ 唯一生效的那颗免费弹
         BulletType free = WeaponRuntime.freeBullet(block.freeAmmoTypes);
         if (free != null) max = Math.max(max, free.range);
         return max;
      }

      /**
       * 12/4：原版 findTarget() 就是「拿 range() 当半径找目标」，这里把半径换成探测半径。
       * 目标在探测范围内 ⇒ 被识别（记录为目标 → 原版转向/瞄准），但能不能真开火仍由 canShoot 判，
       * 而 canShoot 用的 range() 已被下面的覆写改成「弹药真实射程」⇒ 超程只识别不射击。
       * 未启用（detectRadius()==0）时逐字走原版，含 trackingRange 补瞄与治疗目标分支。
       */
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

      /**
       * 12/4：启用探测范围后，「打不打得到」改用弹药真实射程，不再用顶层 range 字段。
       * 原版 canShoot = within(target, range() + hitSize/1.9)，range() 原本 = 顶层 range + 弹药 rangeChange；
       * 本工具是多弹药多射程，顶层 range 既不显示也不该统一口径，所以这里取「顶层值」与「当前弹药最大射程」的较大者：
       *   · 目标在探测范围内、但在弹药射程外 ⇒ canShoot=false ⇒ 只识别不射击；
       *   · 目标在弹药射程内 ⇒ 正常开火，再由 shoot() 逐门按各自弹药射程过滤。
       * 未启用时返回 super.range()，老内容零变化。
       */
      @Override
      public float range() {
         TurretBarrel block = (TurretBarrel) this.block;
         // 12/4(2) 优先级最高：炮塔侧「固定射程」直接接管最终射程。
         // 原版 range() = 顶层 range + peekAmmo().rangeChange（= 弹药数据在炮塔处的进一步更新），
         // 固定射程生效时这一层被整体压掉，也不再看探测范围/当前弹药最大射程。
         if (block.fixRangeOn()) return block.fixAmmoRange;
         float base = super.range();
         if (!block.detectEnabled()) return base;
         return Math.max(base, maxAmmoRange());
      }

      /**
       * 12/4(2)：这一门武器「够不够得到」用的最终射程，一条链定优先级：
       *   ① 炮塔固定射程（fixRangeOn）—— 最高，压过下面两项；
       *   ② 本门武器自己填的射程超控（weapon.range）；
       *   ③ 本门这一发弹药自身的射程（BulletType.range）。
       */
      float reachOf(WeaponDef w, BulletType bt) {
         TurretBarrel block = (TurretBarrel) this.block;
         if (block.fixRangeOn()) return block.fixAmmoRange;
         if (w != null && w.range > 0f) return w.range;
         return bt != null ? bt.range : 0f;
      }

      /**
       * 11/8 崩溃修复（crash-report-11_08_2026_00_38_46.txt）：
       * 原版 Turret$TurretBuild.findEnemy(float) 开头就是
       *   BulletType ammo = peekAmmo();  Units.Sortf sort = ammo.unitSort != ... ? ... : Turret.unitSort;
       * 没有判空 —— 因为引擎 updateTile() 只在 hasAmmo()==true 时才会调 findTarget()。
       * 我们为了让「主弹药耗尽但仍带自身弹药的独立武器」也能瞄准，在 update() 里主动补了一次
       * findTarget()，恰好踩中 peekAmmo()==null ⇒ NullPointer 崩服（Turret.java:643）。
       *
       * 修复：有主弹药时完全 super（原版 unitSort / targetBlocks / targetMissiles 语义一字不改，
       * 零回归）；无主弹药时按原版同样的索敌条件自己找目标，排序退化成炮塔自身 unitSort ——
       * 这正是原版 ammo.unitSort == UnitSorts.closest 时取 Turret.unitSort 的那条分支。
       * 不碰阴影 / 绘制，也不改 hasAmmo() 门禁。
       */
      @Override
      protected Posc findEnemy(float range) {
         if (peekAmmo() != null) return super.findEnemy(range);
         TurretBarrel block = (TurretBarrel) this.block;
         Units.Sortf sort = block.unitSort;
         if (block.targetAir && !block.targetGround) {
            return Units.bestEnemy(team, x, y, range,
               u -> !u.dead() && !u.isGrounded() && block.unitFilter.get(u), sort);
         }
         // ammo == null 时原版 buildings 条件恒为 targetGround && targetBlocks，missiles 恒 true
         // （故 !missiles && e instanceof TimedKillc 恒 false），下面按原版等价式精简。
         boolean buildings = block.targetGround && block.targetBlocks;
         return Units.bestTarget(team, x, y, range,
            u -> !(u.dead() || !block.unitFilter.get(u)
               || !u.isGrounded() && !block.targetAir
               || u.isGrounded() && !block.targetGround),
            b -> buildings && block.buildingFilter.get(b), sort);
      }

      /** 12/2：持续射线逐帧跟随炮塔（根因与规则见 BeamTracker）。 */
      final BeamTracker beams = new BeamTracker();

      @Override
      protected void handleBullet(Bullet bullet, float offsetX, float offsetY, float angleOffset) {
         super.handleBullet(bullet, offsetX, offsetY, angleOffset);
         beams.track(bullet, offsetX, offsetY, angleOffset);
      }

      /** 12/3：炮塔被拆 / 被毁时收掉还在场上的光柱。寿命按配置可达上千帧，没人收就会留在原地
       *  按最后的姿态继续判伤（原版 LaserTurret 是靠 bullets 表在 updateTile 里清 owner 失效的子弹，
       *  本类的 update() 随建筑一起停，必须在这里收尾）。 */
      @Override
      public void onRemoved() {
         for (int i = 0; i < beams.beams.size; i++) {
            Bullet b = beams.beams.get(i).bullet;
            if (b != null && b.isAdded()) b.remove();
         }
         beams.beams.clear();
         super.onRemoved();
      }

      @Override
      public void update() {
         super.update();
         // 动画驱动：有目标→正向，无目标→反向回退
         if (this.target != null) {
            animTicks += 1f;
         } else {
            animTicks -= 2f; // 反向速度稍快
            if (animTicks < 0f) animTicks = 0f;
         }
         // 12/2：原版 ItemTurretBuild 没有 LaserTurretBuild 那套 bullets 表（handleBullet 是空实现），
         //   speed=0 的连续光束生成后就定格。这里按 LaserTurretBuild 的同一套公式每帧钉回炮口。
         beams.update((TurretBarrel) this.block, this, x, y, rotation);
      }

      /**
       * 11/8 §18.28（决定性简化）：**不再自己驱动射击**，改成「偷换子弹」——
       * 把层武器第 1 门的子弹通过 peekAmmo() 交给原版，其余门在 shoot() 里追加。
       *
       * 为什么这样一定有效：原版 Turret$TurretBuild.updateTile() 的开火链是
       *   validateTarget → (hasAmmo? timer 索敌 → targetPosition → turnToTarget
       *                     → 角度<shootCone && canShoot → updateShooting)
       *   updateShooting() → shoot(peekAmmo()) → bullet(type, x, y, angle, mover)
       * 之前几版都在「另起一条时间线」（自己索敌/自己算冷却/自己发射），任何一环判据和原版有偏差
       * 就表现成「一枪不放」，而且日志里只能看到自己那套状态。用户实测原版通道是通的（铜弹能射），
       * 所以这里把整条链 100% 让给原版，只替换「射什么子弹」这一个变量：
       *   - peekAmmo()  → 第 1 门武器的内联子弹（原版照常用它索敌/算 range/算 DPS/判距）
       *   - shoot(type) → 逐门武器各用自己那颗子弹、自己的开火点，仍调原版 bullet()
       * 索敌、转向、冷却、角度判定、特效、后座、弹药扣除全部原版，代码里不再有第二套判据。
       *
       * 11/30：主弹药池只对「借主弹药」的武器参与判定。所有层武器都带内联子弹时，
       * hasAmmo() 直接放行 —— 子弹自带、消耗为 0，不需要炮塔里塞任何弹种物品。
       */
      // 12/1(11)：缺料文案（missingReason）与每种资源的库存条取值（resourceItem/Liquid/Need/Stock/
      // Capacity/Label/Color/Fraction）随自造条一并删除 —— 原版没有这套显示，缺料就只体现成空弹药条。

      @Override
      public boolean hasAmmo() {
         WeaponRuntime rt = ensureWeapons();
         TurretBarrel block = (TurretBarrel) this.block;
         if (rt != null && rt.weapons.size > 0 && (layerWeaponsAnyFree() || block.hasTableAmmo())) {
            if (!canConsume() || peekAmmo() == null) return false;
            // 没配弹药表的纯内联子弹炮塔：维持老口径（有子弹就能打）。
            if (!block.hasTableAmmo()) return true;
            // 12/1(8)：表里既没免费行、也没资源可扣时，别让炮塔空转索敌（原版「没弹药不打」）。
            String[] tmp = new String[4];
            return WeaponRuntime.pickAmmo(block, ammoPool, this.items, this.liquids, tmp) != null;
         }
         return super.hasAmmo();
      }

      /** 有任何一门武器的 ammo 命中了液体/气体弹药表 ⇒ 这门炮塔不吃主弹药池也能开火。 */
      private boolean hasLiquidAmmoWeapon(WeaponRuntime rt) {
         TurretBarrel block = (TurretBarrel) this.block;
         if (block.liquidAmmoTypes.size == 0) return false;
         for (int i = 0; i < rt.weapons.size; i++) {
            WeaponDef w = rt.weapons.get(i);
            if (w.ammo != null && block.liquidAmmoTypes.containsKey(w.ammo)) return true;
         }
         return false;
      }

      /**
       * 11/30：只收自己弹药表里声明过的液体/气体，且罐没满。
       * 引擎默认 acceptLiquid = block.hasLiquids && block.consumesLiquid(liq)，后者只认标准液体消费者，
       * 与本工具的「每发扣 N」不是同一套东西 ⇒ 必须在这里按表放行，否则管道/泵永远灌不进来。
       */
      @Override
      public boolean acceptLiquid(Building source, Liquid liquid) {
         TurretBarrel block = (TurretBarrel) this.block;
         return liquid != null && block.hasLiquids && block.liquidCapacity > 0f
            && block.liquidAmmoTypes.containsKey(liquid.name)
            && liquids.get(liquid) < block.liquidCapacity;
      }

      @Override
      public BulletType peekAmmo() {
         WeaponRuntime rt = ensureWeapons();
         if (rt != null && rt.weapons.size > 0) {
            TurretBarrel block = (TurretBarrel) this.block;
            // 12/1(8)：表优先 —— 第 1 门没绑弹种时按弹药表的资源可用性挑（有资源=资源弹，没资源=免费行）。
            if (block.hasTableAmmo()
                && (rt.weapons.first().ammo == null || rt.weapons.first().ammo.isEmpty())) {
               String[] pick = new String[4];
               BulletType picked = WeaponRuntime.pickAmmo(block, ammoPool, this.items, this.liquids, pick);
               if (picked != null) return picked;
            }
            // 第 1 门优先（保持原版索敌/装填倍率基准）；它没子弹时再依次找后面的门。
            // 液体/气体弹药的武器同样要有子弹交给原版索敌，否则 hasAmmo() 恒 false、整座炮塔索敌都不跑。
            BulletType bt = WeaponRuntime.liquidBullet(rt.weapons.first(), block.liquidAmmoTypes);
            if (bt == null) bt = WeaponRuntime.resolveBullet(rt.weapons.first(), block.weaponBullets, block.ammoTypes, null);
            if (bt != null) return bt;
            for (int i = 1; i < rt.weapons.size; i++) {
               bt = WeaponRuntime.liquidBullet(rt.weapons.get(i), block.liquidAmmoTypes);
               if (bt == null) bt = WeaponRuntime.resolveBullet(rt.weapons.get(i), block.weaponBullets, block.ammoTypes, null);
               if (bt != null) return bt;
            }
            // 免费弹药（资源=空）那条生效；其余同类型行维持休眠，不参与任何一门武器的解析。
            BulletType free = WeaponRuntime.freeBullet(block.freeAmmoTypes);
            if (free != null) return free;
            // 无内联子弹也没有弹种名时，用炮塔弹药表的第一颗子弹兜底（保证原版索敌/暖机不空指针）。
            if (block.ammoTypes.size > 0) {
               for (BulletType b : block.ammoTypes.values()) {
                  if (b != null) return b;
               }
            }
         }
         return super.peekAmmo();
      }

      /** 层武器累计开火门次（诊断用）。 */
      int layerShots = 0;
      /** 12/1(6)：免费弹药（资源=空）多条的轮次（依次射击用），块级一份。 */
      int[] freeCycle = {0};
      /** 12/1(9)：整张表逐行下发后，每个资源各自的四档轮次（同资源多行依次用），块级一份。 */
      ObjectMap<String, int[]> ammoTableCycles = new ObjectMap<>();
      /** 诊断计时。 */
      float diagTimer = 0f;
      boolean diagFiringLogged = false;

      /** 每种炮塔最多打几条诊断，避免玩家基地里几十座炮塔刷屏。 */
      private static final ObjectMap<String, Integer> DIAG_COUNT = new ObjectMap<>();
      private static final ObjectMap<String, Boolean> FIRING_LOGGED = new ObjectMap<>();

      /**
       * 诊断（低频，不影响性能）：
       *  - 第一次真正打出子弹时打一条 info —— 日志里出现 = 运行时确实开火了；
       *  - 每 180 tick 如果一次没打，打一条带状态的 info —— 能直接看出卡在哪一步。
       * 同种炮塔各只打一次/两条，不会刷屏。用户给一份 last_log.txt 就能定位。
       */
      private void diag(TurretBarrel block, WeaponRuntime rt, String reason) {
         if (diagFiringLogged) return;
         String key = block.name == null ? "?" : block.name;
         int used = DIAG_COUNT.get(key, 0);
         if (used >= 2) return;
         diagTimer += 1f;
         if (diagTimer >= 180f) {
            diagTimer = 0f;
            DIAG_COUNT.put(key, used + 1);
            Log.info("[TurretBarrel] @ 未开火：@（层武器 @ 门，hasAmmo=@，转向=@，射程=@）",
               key, reason, rt.weapons.size, hasAmmo(), (int) this.rotation, (int) range());
         }
      }

      /** weaponFire 成功后调用：首次开火自证（同种炮塔只记一次）。 */
      private void noteFired(TurretBarrel block, WeaponRuntime rt) {
         layerShots++;
         if (diagFiringLogged) return;
         diagFiringLogged = true;
         String key = block.name == null ? "?" : block.name;
         if (FIRING_LOGGED.get(key, false)) return;
         FIRING_LOGGED.put(key, true);
         Log.info("[TurretBarrel] @ 层武器开始射击：共 @ 门（每门按自身冷却独立发射）", key, rt.weapons.size);
      }

      // 11/8 §18.28：updateShooting() 覆写已删除 —— 100% 用原版的
      //   `if(reloadCounter >= reload && !charging() && shootWarmup >= minWarmup){ shoot(peekAmmo()); reloadCounter %= reload; }`
      // 子弹由上面的 peekAmmo() 换成层武器子弹，射速/冷却/charge 时序全部原版。

      /**
       * 11/8 §18.28：原版 updateTile() 用 reloadCounter += delta * ammoReloadMultiplier() 推进冷却，
       * 而 ammoReloadMultiplier() = peekAmmo().reloadMultiplier。现在 peekAmmo() 换成了玩家配的内联子弹，
       * 若那颗子弹的 reloadMultiplier 被配成 0（模板里误填），冷却就永远不增长 ⇒ 又一枪不放。
       * 这里给一个下限，保证「子弹换了也不会把射速锁死」。
       */
      @Override
      protected float ammoReloadMultiplier() {
         float m = super.ammoReloadMultiplier();
         return m > 0.0001f ? m : 1f;
      }

      @Override
      public boolean weaponHasTarget() {
         return this.target != null;
      }

      @Override
      public float weaponStep() {
         // 11/8：baseReloadSpeed() 里含 efficiency，效率为 0（未供电/未供液/被禁用/无热）时
         // 原版整门炮塔停火是对的，但层武器用的是自带子弹、自己的资源规则，不该被连带归零 ——
         // 表现就是「炮塔一枪不放且冷却条完全不动」。这里给效率一个下限 1。
         float speed = baseReloadSpeed();
         if (speed <= 0.0001f) speed = 1f;
         return delta() * speed * ammoReloadMultiplier();
      }

      @Override
      public float weaponBasePeriod() {
         return ((TurretBarrel) this.block).reload;
      }

      /** 每门武器独立：按本门 range/targetAir/targetGround/minRange 过滤当前共享目标。 */
      @Override
      public boolean weaponTargetValid(WeaponDef w) {
         TurretBarrel block = (TurretBarrel) this.block;
         BulletType b = WeaponRuntime.liquidBullet(w, block.liquidAmmoTypes);
         if (b == null) {
            b = WeaponRuntime.resolveBullet(w, block.weaponBullets, block.ammoTypes, peekAmmo());
         }
         return WeaponRuntime.targetValid(w, this.target, this.dst(this.target), b,
            block.fixRangeOn() ? block.fixAmmoRange : 0f);
      }

      /** 发一门独立武器：炮口用【局部坐标】（x=右、y=前，像素×0.25），角度用【相对角】，
       *  与原版 TurretBuild.bullet() 完全同源；并应用本门独立的 inaccuracy / shootCone / recoil。 */
      /** 本帧可用热量（与引擎同源）：
       *  - 配了 heatRequirement 的原版热炮塔 → 直接用 TurretBuild.heatReq（updateTile 已按 Building.calculateHeat 算好，口径完全一致）；
       *  - 没配 heatRequirement 但弹药行/武器带热量成本 → 现算一次 calculateHeat(sideHeat)（邻接热源供给量）；
       *  - 完全没有热量成本 → -1（不判热量，老口径完全不变）。 */
      private float heatSupply() {
         TurretBarrel block = (TurretBarrel) this.block;
         if (block == null) return -1f;
         if (block.heatRequirement > 0f) return heatReq;
         return block.usesHeatPerShot() ? calculateHeat(sideHeat) : -1f;
      }

      @Override
      public boolean weaponFire(WeaponDef w) {
         if (w.noAttack) return false;
         TurretBarrel block = (TurretBarrel) this.block;
         BulletType type = WeaponRuntime.liquidBullet(w, block.liquidAmmoTypes);
         if (type == null) {
            type = WeaponRuntime.resolveBullet(w, block.weaponBullets, block.ammoTypes, peekAmmo());
         }
         if (type == null) return false;
         // 12/1(4)：同资源多弹药 —— 依次/随机选这一发的主弹，同时射击的额外弹同帧跟发（先算弹数再扣资源）。
         // 12/1(7)：附加消耗随弹药行走 —— 顺带带出本次触发这颗/这几颗要扣的电力与热量。
         float[] cost = new float[2];
         BulletType[] types = WeaponRuntime.shotBullets(w, type, block.weaponBullets, cost);
         // 11/8：内联子弹=自带弹药，不再过 ammoPerShot/resource 这一关（用户配了 copper 又没塞铜就永远打不出去）；
         // 沙盒/作弊模式与原版 useAmmo 一致，只判不扣。
         // 11/30：但「这门武器的 ammo 命中液体/气体弹药表」时子弹取自那张表，就不是自带弹药了，必须照扣。
         boolean selfBullet = WeaponRuntime.selfAmmo(w, block.weaponBullets)
            && WeaponRuntime.liquidBullet(w, block.liquidAmmoTypes) == null;
         if (!selfBullet
             && !WeaponRuntime.consume(w, ammoPool, this.items, this.liquids, this.power, cheating(),
                heatSupply(), types.length, cost[0], cost[1])) {
            if (!warnedNoRes) {   // 每座炮塔只提示一次，避免每 tick 刷屏
               warnedNoRes = true;
               Log.warn("[TurretBarrel] @: 层武器资源不足（@ @/发），暂停开火；补给后自动恢复",
                  block.name, w.ammoPerShot, w.resource == null || w.resource.isEmpty() ? w.ammo : w.resource);
            }
            return false;
         }
         float wx = (w.fireX + w.shootX) * 0.25f;
         float wy = (w.fireY + w.shootY) * 0.25f - WeaponRuntime.recoilPullback(w);
         float[] angs = WeaponRuntime.shotAngles(w, 0.0F);   // 相对角：0 = 正前方
         for (float a : angs) {
            for (BulletType bt : types) {
               if (bt == null) continue;
               weaponShoot(bt, wx, wy, a);
               if (w.mirror) weaponShoot(bt, -wx, wy, a);
            }
         }
         noteFired(block, ensureWeapons());
         return true;
      }

      @Override
      protected void bullet(BulletType var1, float var2, float var3, float var4, Mover var5) {
         // 12/3：持续光束的「持续时间」必须等于弹药行里配的 lifetime。
         // 原版 TurretBuild.bullet() 在 type.scaleLife 时会算
         //   lifeScl = clamp((baseLife + scaleLifetimeOffset) * dst(炮口→目标) / type.range,
         //                   minRange()/type.range, range()/type.range)
         // 子弹实际寿命 = lifetime * lifeScl，而持续子弹的 type.range = max(length, maxRange)：
         //   turret-2 第一门 length=200、炮塔 range=120 → 上限 0.6；其它门 length=2000 → 上限 0.06，
         //   于是玩家配的寿命被强行按 0.06 倍截断（1200 只剩 72 tick ≈ 1.2s），长度越大越短、离目标越近越短。
         // 层武器是「一门武器一张弹药表」，持续时长是显式配置值，不该再被「子弹长度 / 目标距离」二次缩放：
         // 只在本次创建期间关掉 scaleLife（lifeScl 退回 baseLife，原版 lifeRnd/extraLife 随机照旧），创建完立即还原。
         // 非静止光柱（普通子弹 / LaserBulletType / LightningBulletType / 火焰射线 FlameRayBulletType）完全不受影响：
         //   只认 BeamTracker.isBeam(type) —— ContinuousBulletType 且 continuous 且 speed<=0.01。
         //   火焰射线虽然也 extends ContinuousBulletType，但 continuous=false、speed=4，是飞行弹，
         //   必须继续按原版「距离缩放寿命」，否则射程会变成定长。
         if (var1 == null) {
            // 与未加本覆写时逐字一致：空弹种交给原版（原版自己判 dead / 弹药后直接 return）
            super.bullet(var1, var2 + this.curBx, var3 + this.curBy, var4, var5);
            return;
         }
         boolean prevScaleLife = var1.scaleLife;
         if (BeamTracker.isBeam(var1)) var1.scaleLife = false;
         // 12/4(2) 固定射程的飞行层：判定层已把射程统一成固定值，这里让弹药真的飞得到那么远。
         // 只临时改 lifetime/range（create() 会把数值抄进子弹实例），创建完立刻还原 ——
         // BulletType 是全局共享对象，直接改会连累别的炮塔和同弹种内容（做法同上面的 scaleLife）。
         TurretBarrel fixBlock = (TurretBarrel) this.block;
         boolean fixFlight = fixBlock.fixRangeOn();
         float prevLifetime = Float.NaN, prevBulletRange = 0f;
         if (fixFlight) {
            float want = WeaponRuntime.fixedFlightLifetime(var1, fixBlock.fixAmmoRange);
            if (want > 0f) {
               prevBulletRange = var1.range;
               prevLifetime = var1.lifetime;
               var1.lifetime = want;
               var1.range = fixBlock.fixAmmoRange;
            }
         }
         try {
            super.bullet(var1, var2 + this.curBx, var3 + this.curBy, var4, var5);
         } finally {
            var1.scaleLife = prevScaleLife;
            if (!Float.isNaN(prevLifetime)) {
               var1.lifetime = prevLifetime;
               var1.range = prevBulletRange;
            }
         }
      }

      @Override
      protected void shoot(BulletType type) {
         TurretBarrel block = (TurretBarrel) this.block;

         // 11/8 §18.28：有层武器时，一次 shoot 把所有门都打出去 —— 每门用【自己那颗子弹】+
         // 【自己的开火点】，仍然走原版 bullet()（局部坐标 x=右/y=前、角度相对 rotation）。
         // 冷却/装填/角度判定/特效/后座全部由原版 updateShooting() 管，这里只负责「打哪几门、打什么」。
         WeaponRuntime rt = ensureWeapons();
         if (rt.weapons.size > 0) {
            curBx = 0f; curBy = 0f;
            int fired = 0;
            // 12/1(8)：走弹药表的炮塔由本方法自己按行扣资源，发射时要绕开原版 bullet() 里的
            // 「!consumeAmmoOnce && !hasAmmo() 就不生成」二次门禁与 useAmmo() 二次扣费；
            // 没配弹药表的旧内容保持原样（原版 useAmmo 照旧生效）。
            boolean prevOnce = block.consumeAmmoOnce;
            if (block.hasTableAmmo()) block.consumeAmmoOnce = true;
            // 11/8：炮口计划统一由 WeaponRuntime.planShot() 给出 —— 成对镜像武器在这里按
            // 「同时射击 / 交替射击」展开（交替=每次只开一侧，原版 duo 双管行为）；
            // 本方法只负责逐炮口用各门自己的子弹走原版 bullet()。
            // 11/30：这里【不能】调原版 useAmmo()。它按炮塔顶层 ammoPerShot（内容 json 默认 1）
            // 从主弹药池无条件扣 1 个弹种物品（默认铜），与每门武器「消耗（资源）」无关。
            // 层武器的消耗只由本门配置决定：内联子弹=自带弹药（免费）；借主弹药时按
            // 「消耗（资源）/每射出1发」扣除，0 或留空 = 免费。
            Seq<WeaponDef> charged = new Seq<>();
            Seq<WeaponDef> blocked = new Seq<>();
            // 12/1(4)：本发实际弹种按「源门」算一次 —— 镜像两门/多炮口共用同一次选择，
            // 依次/随机的轮次不被重复推进，扣资源也按这颗数叠加。
            ObjectMap<WeaponDef, BulletType[]> typeCache = new ObjectMap<>();
            // 12/1(7)：本次触发该门要扣的电力/热量（按实际打出去的那颗/那几颗累加）也按源门缓存一次。
            ObjectMap<WeaponDef, float[]> costCache = new ObjectMap<>();
            // 11/30(2)：本门没有自带子弹/弹种名时，先用免费弹药行，再退回主池当前装填。
            // 池里的弹种只认「主池」自己，不再借用其它门武器的子弹（各门互不牵扯）。
            // 12/1(6)：免费弹药多条时按各自的使用方式派发（依次/同时/随机），轮次块级一份。
            boolean hasFree = block.freeAmmoTypes != null && block.freeAmmoTypes.length > 0;
            BulletType free = hasFree ? block.freeAmmoTypes[0] : null;
            BulletType poolBullet = super.peekAmmo();
            // 12/2：弹药表按「每门武器各自一张」挑 —— 每次挑行都带本门武器下标（镜像取源门），
            // 不同武器互不影响；挑出的行/资源/数量按 cost 门缓存，镜像两门仍只挑一次、只扣一次。
            ObjectMap<WeaponDef, BulletType> tablePickCache = new ObjectMap<>();
            ObjectMap<WeaponDef, String[]> tableOutCache = new ObjectMap<>();
            ObjectMap<WeaponDef, float[]> tableMetaCache = new ObjectMap<>();
            String[] tablePick = new String[4];
            BulletType tableBullet = null;
            boolean tableFree = false;
            int tableUnits = 0, tablePerItem = 1;
            // 12/1(16)：本次触发「付得起多少电/热」—— 挑选行、挑主弹位、扣费三处共用同一判据。
            float availP = this.power != null && this.power.graph != null ? this.power.graph.getBatteryStored() : 0f;
            float availH = heatSupply();
            for (WeaponRuntime.Shot s : rt.planShot()) {
               // 成对镜像的两门共用源门的消耗配置，一次触发只扣一次（弹数按源门的弹种数算）。
               WeaponDef cost = s.w.mirrorOf >= 0 && s.w.mirrorOf < rt.weapons.size
                  ? rt.weapons.get(s.w.mirrorOf) : s.w;
               String widx = cost.ownerKey == null ? "" : cost.ownerKey;
               String[] tPick = tableOutCache.get(cost);
               if (tPick == null) {
                  tPick = new String[4];
                  BulletType tb = block.hasTableAmmo()
                     ? WeaponRuntime.pickAmmo(block, ammoPool, this.items, this.liquids, tPick,
                        availP, availH, widx) : null;
                  float[] meta = new float[3];
                  meta[2] = tb != null && (tPick[1] == null || tPick[1].isEmpty()) ? 1f : 0f;
                  meta[0] = meta[2] > 0f ? 0f : WeaponRuntime.toInt(tPick[2], 1);
                  meta[1] = meta[2] > 0f ? 1f : Math.max(0, WeaponRuntime.toInt(tPick[3], 1));
                  tablePickCache.put(cost, tb);
                  tableOutCache.put(cost, tPick);
                  tableMetaCache.put(cost, meta);
               }
               tablePick = tPick;
               tableBullet = tablePickCache.get(cost);
               float[] tmeta = tableMetaCache.get(cost);
               tableFree = tmeta != null && tmeta[2] > 0f;
               tableUnits = tmeta == null ? 0 : (int) tmeta[0];
               tablePerItem = tmeta == null ? 1 : (int) tmeta[1];
               // 12/1(9)：整表逐行下发后，表就是唯一口径 —— 所有武器（含旧内容里绑过 ammo 的）
               // 都按表挑中的那一行打并按行扣；只有「没逐行数组、仅液体/空资源旧表」才保留
               // 「武器绑了 ammo 就自己打」的旧行为。
               boolean flatTable = block.ammoTableBullets != null && block.ammoTableBullets.length > 0;
               boolean useTable = tableBullet != null
                  && (flatTable || s.w.ammo == null || s.w.ammo.isEmpty());
               BulletType bt = null;
               boolean fromFree = false;
               if (useTable) {
                  bt = tableBullet;
                  fromFree = tableFree;
               } else {
                  bt = WeaponRuntime.liquidBullet(s.w, block.liquidAmmoTypes);
                  if (bt == null) {
                     bt = WeaponRuntime.resolveBullet(s.w, block.weaponBullets, block.ammoTypes, null);
                  }
               }
               if (bt == null && free != null) { bt = free; fromFree = true; }
               if (bt == null) bt = poolBullet;
               if (bt == null) continue;
               // 12/4：探测范围启用后，「命中条件」按这一门自己的弹药射程独立判 ——
               // 目标在探测范围内、但超出本门弹药能飞的距离 ⇒ 这一门不打（其它打得到的门照常打）。
               // 多弹药多射程就靠这一条：同一座炮塔既能识别远处目标，又不会用短射程弹药去够它。
               // 放在扣资源之前，跳过的那门不扣任何东西。
               if (block.fixRangeOn() || block.detectEnabled()) {
                  float reach = reachOf(cost, bt);
                  if (reach > 0f && Mathf.dst(this.x, this.y, this.targetPos.x, this.targetPos.y) > reach) continue;
               }
               BulletType[] types = typeCache.get(cost);
               float[] costPair = costCache.get(cost);
               if (types == null) {
                  costPair = new float[2];
                  // 12/1(9)：整张表逐行下发优先 —— 按当前挑中的资源取该资源的全部行（主行+额外行），
                  // 四档/每行电力热量一并生效，不要求武器节点绑 ammo；没下发数组的老内容回退旧路径。
                  String resKey = null;
                  if (useTable) {
                     resKey = "none".equals(tablePick[1]) ? null : (fromFree ? "" : tablePick[0]);
                  } else if (fromFree) {
                     resKey = "";
                  }
                  if (resKey != null) {
                     // 12/2：轮转/同时的顺序按「本门武器 + 本资源」各存一份 —— 两道武器用同一资源时互不推进对方。
                     String cycleKey = resKey + "\u0000" + widx;
                     int[] cyc = ammoTableCycles.get(cycleKey);
                     if (cyc == null) { cyc = new int[]{0}; ammoTableCycles.put(cycleKey, cyc); }
                     types = WeaponRuntime.tableRowBullets(block, resKey, cyc, costPair, availP, availH, widx);
                  }
                  if (types == null) {
                     types = fromFree
                        ? WeaponRuntime.freeShotBullets(block.freeAmmoTypes, block.freeAmmoModes, freeCycle,
                           block.freeAmmoPower, block.freeAmmoHeat, costPair, availP, availH)
                        : WeaponRuntime.shotBullets(cost, bt, block.weaponBullets, costPair);
                  }
                  typeCache.put(cost, types);
                  costCache.put(cost, costPair);
               }
               if (!charged.contains(cost, true)) {
                  charged.add(cost);
                  boolean tableCost = useTable && !tableFree;
                  float heat = availH;
                  float pw = costPair == null ? -1f : costPair[0];
                  float ht = costPair == null ? -1f : costPair[1];
                  boolean ok = true;
                  if (tableCost) {
                     // 物品「1 个打 N 发」按发射次数记账：只有落在 N 的整数倍上的那发扣 1 个。
                     // 12/2：计数按「本门武器 + 本资源」各记一份 —— 两道武器用同一资源时不会互相打乱 N 的节奏。
                     int units = tableUnits;
                     String cntKey = tablePick[0] + "\u0000" + widx;
                     if ("item".equals(tablePick[1])) {
                        int c = autoCounters.get(cntKey, 0);
                        // 0 = 不消耗；1 = 每发 1 个；N>1 = 每 N 发扣 1 个。
                        units = tablePerItem <= 0 ? 0
                           : (tablePerItem == 1 || c % tablePerItem == 0) ? 1 : 0;
                     }
                     ok = WeaponRuntime.consume(cost, ammoPool, this.items, this.liquids, this.power, cheating(),
                        heat, types.length, pw, ht, tablePick[0], tablePick[1], units);
                     if (ok) autoCounters.increment(cntKey, types.length);
                  } else if (fromFree) {
                     // 免费行也要扣它自己那行配的电力/热量（资源=0）。
                     ok = WeaponRuntime.consume(cost, ammoPool, this.items, this.liquids, this.power, cheating(),
                        heat, types.length, pw, ht, "", "", 0);
                  } else if (!WeaponRuntime.selfAmmo(cost, block.weaponBullets)
                      && WeaponRuntime.liquidBullet(cost, block.liquidAmmoTypes) == null) {
                     ok = WeaponRuntime.consume(cost, ammoPool, this.items, this.liquids, this.power, cheating(),
                        heat, types.length, pw, ht);
                  }
                  if (!ok) blocked.add(cost);
               }
               if (blocked.contains(cost, true)) continue;
               // 12/1(4)：同资源多弹药按行内模式派发（依次/随机换主弹，同时射击跟发额外弹）。
               for (BulletType one : types) {
                  if (one == null) continue;
                  this.bullet(one, s.x, s.y, 0f, null);
               }
               fired++;
            }
            block.consumeAmmoOnce = prevOnce;
            if (fired > 0) noteFired(block, rt);
            return;
         }

         ensureMuzzles();

         // 无层武器、但有 fires 层 → 每个开火点独立发弹（各自 fireX/fireY/mirror）
         if (muzzles != null && muzzles.size > 0) {
            curBx = 0f; curBy = 0f;
            for (Muzzle m : muzzles) {
               // 像素→世界单位(0.25)：传【局部坐标】，旋转交给原版 bullet()（11/8 修：原先预旋转一次 ⇒ 转两次）
               float wx = m.x * 0.25f, wy = m.y * 0.25f;
               this.bullet(type, wx, wy, 0f, null);
               if (m.mirror) {
                  this.bullet(type, -wx, wy, 0f, null);
               }
            }
            if (block.consumeAmmoOnce) {
               this.useAmmo();
            }
            return;
         }

         // 无 fires 层 → 旧 barrelCount/barrelSpread/barrelMirror 行为（向后兼容）
         float var3 = this.rotation - 90.0F;
         int var4 = Math.max(1, block.barrelCount);
         float var5 = block.barrelSpread;
         float var6 = (float) (var4 - 1) / 2.0F * var5;
         float baseOffX = Angles.trnsx(var3, block.barrelOffsetX, block.barrelOffsetY);
         float baseOffY = Angles.trnsy(var3, block.barrelOffsetX, block.barrelOffsetY);
         // 修复：原先这里设了 curBy=barrelY，但下方循环内两次用 curBy=baseOffY 覆盖掉，
         // 导致 barrelY 参数完全失效（SimPlayTest H3 判据实测 6 发全是 0.0）。
         // DrawTurretBarrel 绘制炮管用的是 offY + barrelY，开火偏移必须与之对齐，
         // 否则会出现「炮管画在上面、子弹从原位发出」的视觉/弹道错位。
         this.curBy = baseOffY + block.barrelY;
         if (block.shoot.firstShotDelay > 0.0F) {
            float var7 = this.x + Angles.trnsx(var3, block.shootX, block.shootY);
            float var8 = this.y + Angles.trnsy(var3, block.shootX, block.shootY);
            block.chargeSound.at(var7, var8, Mathf.random(block.soundPitchMin, block.soundPitchMax));
            if (type.chargeEffect != null) {
               type.chargeEffect.at(var7, var8, this.rotation);
            }
         }

         mindustry.entities.pattern.ShootPattern var10 = type.shootPattern != null ? type.shootPattern : block.shoot;

         for (int var11 = 0; var11 < var4; var11++) {
            float var9 = (float) var11 * var5 - var6;
            this.curBx = var9 + baseOffX;
            this.curBy = baseOffY + block.barrelY;
            var10.shoot(this.barrelCounter, (var2x, var3x, var4x, var5x, var6x) -> this.bullet(type, var2x, var3x, var4x, var6x), () -> this.barrelCounter++);
            if (block.barrelMirror) {
               this.curBx = -var9 + baseOffX;
               this.curBy = baseOffY + block.barrelY;
               var10.shoot(this.barrelCounter, (var2x, var3x, var4x, var5x, var6x) -> this.bullet(type, var2x, var3x, var4x, var6x), () -> this.barrelCounter++);
            }
         }

         this.curBx = 0.0F;
         this.curBy = 0.0F;
         if (block.consumeAmmoOnce) {
            this.useAmmo();
         }
      }

      @Override
      public byte version() {
         return super.version();
      }

      @Override
      public void write(Writes write) {
         super.write(write);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
      }
   }
}
