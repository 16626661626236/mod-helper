package newtest;

/**
 * 经济系列「引擎固定贴图槽位」表（纯数据，无游戏依赖，可离线单测）。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5 的 mindustry/gen/ContentRegions.loadRegions）：
 *  - StackConveyor：&lt;name&gt;-0 / -1 / -2 / -edge / -stack（另有可选 -glow / -edge-glow）。
 *    StackConveyorBuild.drawCached() 按 state 取 regions[0..2]：0=普通运输、1=装载(起点)、2=卸载(终点)；
 *    四方向按 blendprox 补画 -edge(转弯/边缘)；draw() 里移动的物品堆画 -stack。
 *  - ItemBridge / BufferedItemBridge：&lt;name&gt;-end / -bridge / -arrow。
 *    ItemBridgeBuild.draw() 画两端 -end，Lines.line 拉伸 -bridge 当桥身，按 arrowSpacing/Period 循环画 -arrow 箭头。
 *
 * 这些槽位全部按【文件名】查找，不写进 json；缺任意一张时 Core.atlas.find 回退 48x48 error 贴图。
 * 新建内容时整套生成，打开旧内容时只补缺（不覆盖用户画过的图）。
 */
public final class BlockSpriteGroups {
   /** 塑钢/叠加传送带（StackConveyor）的 5 个固定状态贴图。 */
   public static final String[] STACK_CONVEYOR = {"-0", "-1", "-2", "-edge", "-stack"};
   /** 传送带桥（ItemBridge / BufferedItemBridge）的 3 个部件贴图。 */
   public static final String[] ITEM_BRIDGE = {"-end", "-bridge", "-arrow"};

   /** 含主体图（后缀 ""）的完整清单：默认贴图「完整性自愈」用，主体图的边框也会被工具覆盖。 */
   public static final String[] STACK_CONVEYOR_ALL = {"", "-0", "-1", "-2", "-edge", "-stack"};
   public static final String[] ITEM_BRIDGE_ALL = {"", "-end", "-bridge", "-arrow"};
   /** 质量驱动器（MassDriver）的底座贴图（baseRegion，固定底层不旋转）。 */
   public static final String[] MASS_DRIVER = {"-base"};
   public static final String[] MASS_DRIVER_ALL = {"", "-base"};
   /**
    * 11/25 发射台（LaunchPad，ContentRegions.java:213 实证）的两个槽位：
    *  -pod（吊舱，LaunchPadBuild.draw 最后 Draw.rect(podRegion) 叠在主体上；缺失回退 launchpod）
    *  -light（进度灯，按装载/计时进度逐格点亮；lightRegion.found() 守卫，缺失不画不报错）。
    * 主体图 &lt;name&gt; 由模板 vanillaRegion 导入，-preview 缺失时 ContentRegions 回退 &lt;name&gt;（图标正常）。
    */
   public static final String[] LAUNCH_PAD = {"-pod", "-light"};
   public static final String[] LAUNCH_PAD_ALL = {"", "-pod", "-light"};
   /**
    * 11/25 接收台（LandingPad，ContentRegions.java:210 实证）的吊舱槽位：
    * podRegion = find(&lt;name&gt;-pod, "advanced-launch-pad-pod") ⇒ 原版 landing-pad 自己没有 -pod 图，
    * 用的就是 advanced-launch-pad-pod；这里按同名生成，保证落地动画的吊舱可编辑、且顶掉原版 fallback。
    */
   public static final String[] LANDING_PAD = {"-pod"};
   public static final String[] LANDING_PAD_ALL = {"", "-pod"};
   /** 导管桥（LiquidBridge，extends ItemBridge）的 3 个部件贴图（同 -end/-bridge/-arrow）。 */
   public static final String[] LIQUID_BRIDGE = {"-end", "-bridge", "-arrow"};
   public static final String[] LIQUID_BRIDGE_ALL = {"", "-end", "-bridge", "-arrow"};
   /**
    * 水导管（Conduit）的 10 个槽位：5 段管顶 + 5 段管底（ContentRegions 实证）。
    * 原版 atlas 里【没有】单独的 conduit / conduit-cap 图（实测 _game_sprites.aatls 区域名）：
    *  - 导管本体只有 conduit-bottom + conduit-top-0..4 拼出来，故模板主体图取 conduit-bottom（同原版 icons() 第一层）；
    *  - capRegion 缺失时 Core.atlas.find 返回 error 区，ConduitBuild 用 capRegion.found() 守卫，
    *    而 TextureRegion.found() = (Core.atlas.error != this) ⇒ 缺图不画、不会画出红框，无需生成 -cap。
    */
   public static final String[] CONDUIT = {"-top-0", "-top-1", "-top-2", "-top-3", "-top-4",
                                           "-bottom-0", "-bottom-1", "-bottom-2", "-bottom-3", "-bottom-4"};
   public static final String[] CONDUIT_ALL = {"", "-top-0", "-top-1", "-top-2", "-top-3", "-top-4",
                                               "-bottom-0", "-bottom-1", "-bottom-2", "-bottom-3", "-bottom-4"};
   /** 储液方块（LiquidRouter 一族）的底座贴图：液体层由引擎按液体颜色动态铺，藏在 -bottom 之上。 */
   public static final String[] LIQUID_ROUTER = {"-bottom"};
   public static final String[] LIQUID_ROUTER_ALL = {"", "-bottom"};
   /** 高级导管桥（DirectionLiquidBridge，extends DirectionBridge）的 7 个槽位。 */
   public static final String[] DIRECTION_LIQUID_BRIDGE = {"-dir", "-bridge", "-bridge-bot", "-bridge-liquid", "-arrow", "-bottom"};
   public static final String[] DIRECTION_LIQUID_BRIDGE_ALL = {"", "-dir", "-bridge", "-bridge-bot", "-bridge-liquid", "-arrow", "-bottom"};
   /**
    * 11/18 水泵（Pump）的液体填充层 -liquid（CFR 实证 mindustry/world/draw/DrawPumpLiquid.load）：
    * liquid = Core.atlas.find(block.name + "-liquid")，draw() 不判 found() ⇒ 缺图会直接画 atlas 的
    * 48×48 error 贴图（红白块）。原版 mechanical-pump / rotary-pump / impulse-pump 都有同名 -liquid 图。
    */
   public static final String[] PUMP = {"-liquid"};
   public static final String[] PUMP_ALL = {"", "-liquid"};
   /**
    * 11/26 核心（CoreBlock）的三张「引擎按文件名加载」的分贴图（CFR 实证两份源码）：
    *  - -team（队伍色蒙版）：Block.load() 里 teamRegion = Core.atlas.find(name + "-team")，
    *    【没有 fallback】⇒ 缺图时 teamRegion = atlas 的 48×48 "error" 贴图（红字 oh no）。
    *    平时不显形，因为 Building.drawTeamTop() 开头有 teamRegion.found() 守卫；
    *    但 CoreBlock.CoreBuild.drawLanding()（战役里发射核心到下一区块 / 降落到新区块时的下落动画）
    *    没有这个守卫：直接 Drawf.spinSprite(teamRegions[team.id], ...)，于是红字 oh no 旋转着盖在核心上。
    *  - -thruster1 / -thruster2（升空/降落时四向喷出的火焰）：ContentRegions.loadRegions() 里
    *    thruster1 = find(name + "-thruster1", "clear-effect")、thruster2 同理 ⇒ 缺图时是 1×1 全透明图，
    *    动画里不报错但「看不到火焰」，与用户说的「贴图不全」一致。
    * 原版五个核心（core-shard/foundation/bastion/citadel/nucleus/acropolis）三张图都齐。
    * 尺寸（sprites.aatls 实证）：-team = 主体同尺寸（size×32 正方形）；
    * -thruster1/2 在 core-shard（96px 主体）是 126×60，即每个世界格 42×20 px。
    */
   public static final String[] CORE = {"-team", "-thruster1", "-thruster2"};
   public static final String[] CORE_ALL = {"", "-team", "-thruster1", "-thruster2"};
   /**
    * 11/26 工厂（newtest.CraftGenerator）的火焰亮斑层 -top。
    *
    * 用户反馈：工厂「工作时存在一个没有贴图的特效（左侧）」——截图里那块白底红字「oh no」就是 atals 的
    * error 区（48×48）。根因（DrawFlame.java 逐行实证）：
    *   load() 里 top = Core.atlas.find(block.name + "-top")；
    *   draw() 只在 build.warmup() &gt; 0（= 工厂正在工作/刚工作过）时执行，且【不判 found()】，
    *   直接 Draw.rect(top, build.x, build.y) ⇒ 缺这张图时，工作期间每帧把 error 贴图画在方块正中，
    *   停工时 warmup=0 就整块消失（所以只在「工作时」看得到）。
    * 原版 silicon-smelter 用的就是同一套 drawer（DrawMulti(DrawDefault, DrawFlame)），
    * 它在图集里的 -top 是 18×18 的淡黄火焰亮斑（sprites.aatls 实测，非整块 64×64）。
    * DrawFlame.draw 之后还会画两层 Fill.circle 火苗（模板 json 里的橙圈就是它），
    * 因此只要补上这张 -top，视觉即与原版熔炉一致，不需要改 drawer、也不动任何数值。
    */
   public static final String[] FACTORY_FLAME = {"-top"};
   /** 工厂不做「主体图纯白还原」自愈（主体图是用户自己画的），只补 -top 这一张。 */
   public static final String[] FACTORY_FLAME_ALL = {"-top"};

   private BlockSpriteGroups() {}

   /** 工厂一族：工具自带 newtest.CraftGenerator（extends GenericCrafter，只多 powerProduction 一个出口）。 */
   public static boolean isFactorySpriteType(String type) {
      return "CraftGenerator".equals(simpleType(type));
   }

   /**
    * 11/26 核心分贴图的输出像素尺寸（纯函数，可离线单测）。
    *  - -team：与主体同尺寸 n×32（正方形，核心按 1px=0.25 世界单位绘制）；
    *  - -thruster1/2：按原版 core-shard 的比例（126×60 @ size 3）⇒ 每格 42×20。
    * 引擎事实：Draw.rect(region, x, y) / Drawf.spinSprite 都按 region 自身像素尺寸绘制，
    * 尺寸不对的后果是火焰/队伍色比核心小一圈或大一圈（不是不画）。
    */
   public static int[] coreSpriteSize(String suffix, int size) {
      int n = Math.max(1, size);
      if ("-team".equals(suffix)) return new int[]{n * 32, n * 32};
      return new int[]{42 * n, 20 * n};
   }

   /**
    * 11/13 环境类（自然地面 Floor / 自然地板 Prop / 自然石墙 StaticWall / 装饰巨石 StaticProp /
    * 蒸汽口 SteamVent / 矿物 OreBlock / 水面 ShallowLiquid）：它们的贴图槽位不是固定后缀，
    * 而是按 json 的 variants 走 &lt;name&gt;1..N（Block.load：variants!=0 → variantRegions[i]=find(name+(i+1))，
    * 且 region=variantRegions[0] ⇒ 此时单独一张 &lt;name&gt;.png 根本不参与绘制）。
    */
   public static boolean isEnvVariantType(String type) {
      String t = simpleType(type).toLowerCase();
      return t.equals("floor") || t.equals("shallowliquid") || isOreType(t) || t.equals("overlayfloor")
         || t.equals("prop") || t.equals("staticwall") || t.equals("staticprop") || t.equals("steamvent")
         || t.equals("animwaterfloor");
   }

   /** 地面类（Floor 一族）：瓦片必须与 1 个世界格对齐（32×32），原版图若不是 32 需等比缩到 32。 */
   public static boolean isFloorishEnvType(String type) {
      String t = simpleType(type).toLowerCase();
      return t.equals("floor") || t.equals("shallowliquid") || isOreType(t) || t.equals("overlayfloor")
         || t.equals("steamvent") || t.equals("animwaterfloor");
   }

   /**
    * 环境类生成贴图用的原版「贴图族」前缀（sprites.aatls 实测存在）：
    *  stone→stone1/2/3(32px) · stone-wall→stone-wall1/2(32px)+-large(64px) · pine(48px，无编号变体)
    *  boulder→boulder1/2(46px) · basalt-vent→basalt-vent1/2(96px) · ore-copper→ore-copper1/2/3(32px)
    *  shallow-water(32px)。取族内编号图（base+i），没有编号图就退回 base 本身。
    */
   public static String envVanillaBase(String type) {
      // 注意大小写：Mindustry json 里地面类写的是小写 "floor"（Prop/StaticWall 等才是驼峰），
      // 这里必须忽略大小写匹配，否则地面永远匹配不到族名（旧版本就栽在这个细节上）。
      String t = simpleType(type).toLowerCase();
      if (t.equals("floor")) return "stone";
      if (t.equals("prop")) return "pine";
      if (t.equals("staticwall")) return "stone-wall";
      if (t.equals("staticprop")) return "boulder";
      if (t.equals("steamvent")) return "basalt-vent";
      if (isOreType(t) || t.equals("overlayfloor")) return "ore-copper";
      if (t.equals("shallowliquid")) return "shallow-water";
      if (t.equals("animwaterfloor")) return "shallow-water";
      return null;
   }

   /** 环境类分组标题。 */
   public static String envTitle(String type) {
      String t = simpleType(type).toLowerCase();
      if (t.equals("floor")) return "地面变体贴图 Floor variants（<名字>1..N）";
      if (t.equals("prop")) return "地板装饰变体贴图 Prop variants（<名字>1..N）";
      if (t.equals("staticwall")) return "石墙变体贴图 StaticWall variants（<名字>1..N）";
      if (t.equals("staticprop")) return "装饰变体贴图 StaticProp variants（<名字>1..N）";
      if (t.equals("steamvent")) return "蒸汽口贴图 SteamVent（单张 <名字>）";
      if (isOreType(t) || t.equals("overlayfloor")) return "矿物变体贴图 OreBlock variants（<名字>1..3）";
      if (t.equals("shallowliquid")) return "水面贴图 ShallowLiquid（按主色生成）";
      return "环境类贴图 Environment textures";
   }

   /** 简单类名（兼容带包名的 type）。 */
   public static String simpleType(String type) {
      if (type == null) return "";
      String t = type.trim();
      int dot = t.lastIndexOf('.');
      t = dot >= 0 ? t.substring(dot + 1) : t;
      // 11/25 亮度系列（用户要求）：newtest.LumConduit / newtest.LumTank 与引擎 Conduit / LiquidRouter
      // 是同一个方块的两种写法（子类只把"画液体"换成亮度版）。贴图槽位、分组标题、导管瓦片判定
      // 全部按原版类名走，所以在这里统一折回原版名，避免每处 type 比较都漏掉一遍。
      if ("LumConduit".equals(t)) return "Conduit";
      if ("LumTank".equals(t)) return "LiquidRouter";
      return t;
   }

   /**
    * 质量驱动器一族：原版 MassDriver 与工具运行时 newtest.AnimMassDriver 是同一个方块的两种写法
    * （后者只多了多贴图分层动画）。贴图槽位（-base）与"质量驱动器贴图"分组标题必须两边都认，
    * 否则按任何模板新建出来的同类内容都拿不到 -base.png，进图底座会退回 block-&lt;size&gt;。
    */
   private static boolean isMassDriverType(String t) {
      return "MassDriver".equals(t) || "AnimMassDriver".equals(t);
   }

   /**
    * 11/25 接收台一族：原版 LandingPad 与工具运行时 newtest.TransferLandingPad
    * （多了「物品传出效率」与降落动画的火焰/蒸汽颜色）是同一个方块的两种写法，贴图槽位（-pod）与分组标题必须两边都认。
    */
   private static boolean isLandingPadType(String t) {
      return "LandingPad".equals(t) || "TransferLandingPad".equals(t);
   }

   /**
    * 11/25 发射台一族：原版 LaunchPad 与工具运行时 newtest.AscentLaunchPad（升空动画可定制）是同一个方块的
    * 两种写法，贴图槽位（-pod / -light）与分组标题必须两边都认。
    */
   private static boolean isLaunchPadType(String t) {
      return "LaunchPad".equals(t) || "AscentLaunchPad".equals(t);
   }

   /**
    * 矿物（OreBlock）判定：只认「类名正好是 OreBlock，或以 OreBlock 结尾」的类型。
    * 不能用 contains("oreblock") —— CoreBlock 的类名里同样含这个子串
    * （"coreblock".contains("oreblock") == true），会把核心误判成矿物：
    * 参数页凭空多出整块「矿物参数」，贴图预览也会走矿物三变体。
    * 工具自带的 newtest.ColorOreBlock（每个矿自带颜色）仍是矿物，必须命中。
    */
   public static boolean isOreType(String type) {
      String t = simpleType(type).toLowerCase();
      return t.equals("oreblock") || (t.endsWith("oreblock") && !t.endsWith("coreblock"));
   }

   /** 核心（CoreBlock 一族）：CoreBlock / newtest.ModCoreBlock / newtest.AnimCoreBlock。 */
   public static boolean isCoreType(String type) {
      return simpleType(type).toLowerCase().endsWith("coreblock");
   }

   /** 发射台一族（原版 LaunchPad / 运行时 newtest.AscentLaunchPad）：11/25 动画三项（升空+降落）的归属方。 */
   public static boolean isLaunchPadFamily(String type) {
      return isLaunchPadType(simpleType(type));
   }

   /** 接收台一族（原版 LandingPad / 运行时 newtest.TransferLandingPad）：动画参数由发射台页一条线管到底。 */
   public static boolean isLandingPadFamily(String type) {
      return isLandingPadType(simpleType(type));
   }

   /** 发射台 + 接收台（一对收发端）：动画相关编辑在「贴图音频动画」页统一出现。 */
   public static boolean isPadFamily(String type) {
      String t = simpleType(type);
      return isLaunchPadType(t) || isLandingPadType(t);
   }

   /** 该 type 需要补齐的贴图后缀；无额外槽位返回 null。 */
   public static String[] forType(String type) {
      String t = simpleType(type);
      if (t.equals("StackConveyor")) return STACK_CONVEYOR;
      if (t.equals("ItemBridge") || t.equals("BufferedItemBridge")) return ITEM_BRIDGE;
      if (isMassDriverType(t)) return MASS_DRIVER;
      if (t.equals("LiquidBridge")) return LIQUID_BRIDGE;
      if (t.equals("Conduit")) return CONDUIT;
      if (t.equals("LiquidRouter")) return LIQUID_ROUTER;
      if (t.equals("DirectionLiquidBridge")) return DIRECTION_LIQUID_BRIDGE;
      if (t.equals("Pump")) return PUMP;
      if (isLaunchPadType(t)) return LAUNCH_PAD;
      if (isLandingPadType(t)) return LANDING_PAD;
      if (isCoreType(t)) return CORE;
      if (isFactorySpriteType(t)) return FACTORY_FLAME;
      return null;
   }

   /** 含主体图的完整槽位清单（默认贴图完整性自愈用）。 */
   public static String[] forTypeWithMain(String type) {
      String t = simpleType(type);
      if (t.equals("StackConveyor")) return STACK_CONVEYOR_ALL;
      if (t.equals("ItemBridge") || t.equals("BufferedItemBridge")) return ITEM_BRIDGE_ALL;
      if (isMassDriverType(t)) return MASS_DRIVER_ALL;
      if (t.equals("LiquidBridge")) return LIQUID_BRIDGE_ALL;
      if (t.equals("Conduit")) return CONDUIT_ALL;
      if (t.equals("LiquidRouter")) return LIQUID_ROUTER_ALL;
      if (t.equals("DirectionLiquidBridge")) return DIRECTION_LIQUID_BRIDGE_ALL;
      if (t.equals("Pump")) return PUMP_ALL;
      if (isLaunchPadType(t)) return LAUNCH_PAD_ALL;
      if (isLandingPadType(t)) return LANDING_PAD_ALL;
      if (isCoreType(t)) return CORE_ALL;
      if (isFactorySpriteType(t)) return FACTORY_FLAME_ALL;
      return null;
   }

   /**
    * 纯函数：判断一张默认贴图是否被「纯白占位覆盖」弄丢了边框。
    *
    * 11/12 实证：工程里 111111111-stack-conveyor.png / -0.png 顶部原版黄绿色边框
    * (156,182,100)/(206,215,138) 被整块写成纯白 0xFFFFFFFF，其余像素与原版逐像素一致，
    * 表现为游戏里传送带「缺少上边框」。
    *
    * 判定极其保守，只认工具误写、绝不误伤用户创作：
    *  - 所有差异像素必须是「当前纯白不透明 & 原版不是纯白」；
    *  - 只要有任何一处其它改动（用户自己画的任意非白像素），立即返回 false；
    *  - 差异数量 >= 8（排除零散噪点）且不超过总像素 1/3（排除整图刷白）。
    *
    * @param cur 当前工程图像素（Pixmap.get），行主序
    * @param van 原版 atlas 像素（同格式），行主序
    */
   public static boolean isVanillaWhiteOverlay(int[] cur, int[] van, int w, int h) {
      if (cur == null || van == null || w <= 0 || h <= 0) return false;
      if (cur.length != van.length || cur.length != w * h) return false;
      int whiteDiff = 0;
      for (int i = 0; i < cur.length; i++) {
         if (cur[i] == van[i]) continue;
         if (cur[i] == 0xFFFFFFFF && van[i] != 0xFFFFFFFF) {
            whiteDiff++;
         } else {
            return false;   // 有用户创作痕迹，一律不动
         }
      }
      return whiteDiff >= 8 && whiteDiff <= cur.length / 3;
   }

   /**
    * 该 type 生成时使用的原版贴图前缀（图集 sprites.aatls 实证存在）。
    *  - StackConveyor → plastanium-conveyor（塑钢传送带）
    *  - ItemBridge → phase-conveyor（相织布桥）
    *  - BufferedItemBridge → bridge-conveyor（普通传送带桥）
    *  - LiquidBridge → bridge-conduit（普通导管桥；相织布版请用 vanillaBaseFor(type, json) 区分）
    */
   public static String vanillaBase(String type) {
      String t = simpleType(type);
      if (t.equals("StackConveyor")) return "plastanium-conveyor";
      if (t.equals("ItemBridge")) return "phase-conveyor";
      if (t.equals("BufferedItemBridge")) return "bridge-conveyor";
      if (isMassDriverType(t)) return "mass-driver";
      if (t.equals("LiquidBridge")) return "bridge-conduit";
      if (t.equals("Conduit")) return "conduit";
      if (t.equals("LiquidRouter")) return "liquid-router";
      if (t.equals("LiquidJunction")) return "liquid-junction";
      if (t.equals("DirectionLiquidBridge")) return "reinforced-bridge-conduit";
      if (t.equals("Pump")) return "mechanical-pump";
      // 11/25 发射台/接收台：两族的 -pod 在 sprites.aatls 里只有 advanced-launch-pad-pod 这一张
      // （ContentRegions 对 LaunchPad 的 fallback 是 launchpod、对 LandingPad 是 advanced-launch-pad-pod），
      // 统一取 advanced-launch-pad 族：-pod / -light 都能命中，主体图另由模板 vanillaRegion 决定。
      if (isLaunchPadType(t)) return "advanced-launch-pad";
      if (isLandingPadType(t)) return "advanced-launch-pad";
      // 11/26 核心：三张分贴图都取原版 core-shard（96px 主体那一档，尺寸规则见 coreSpriteSize）。
      // 主体图由模板 vanillaRegion 决定（CoreTemplate 就是 core-shard），本表只补引擎原生槽位。
      if (isCoreType(t)) return "core-shard";
      // 11/26 工厂：模板 vanillaRegion 也是 silicon-smelter，-top 取同一族（18×18 火焰亮斑）。
      if (isFactorySpriteType(t)) return "silicon-smelter";
      return null;
   }

   /**
    * 按「内容 json」解析原版贴图前缀，解决 LiquidBridge 一个引擎类对应两族贴图的问题。
    *
    * 引擎事实：bridge-conduit（普通导管桥）与 phase-conduit（相织布导管桥）都由 LiquidBridge 实例化，
    * 只按 type 判断必然把相织布版拉成普通导管桥的图（混淆根源）。这里按 json 里的来源线索区分：
    *  1) research：本工具两个模板分别写 "bridge-conduit" / "phase-conduit"，最可靠；
    *  2) consumes.power>0 或 pulse=true：原版相织布导管桥必耗电且 pulse 开，普通导管桥两者皆无；
    *  3) 都判不出时退回普通导管桥（与原版同名方块一致，不作臆测）。
    * 其它 type 直接走 vanillaBase，行为不变。
    */
   public static String vanillaBaseFor(String type, arc.util.serialization.JsonValue root) {
      String t = simpleType(type);
      if (t.equals("LiquidRouter")) return vanillaRouterBase(root);
      if (t.equals("Pump")) return vanillaPumpBase(root);
      if (!t.equals("LiquidBridge")) return vanillaBase(type);
      if (root != null) {
         String research = root.getString("research", "");
         if (research != null) {
            String r = research.trim();
            if (r.startsWith("phase-conduit")) return "phase-conduit";
            if (r.startsWith("bridge-conduit")) return "bridge-conduit";
         }
         arc.util.serialization.JsonValue cons = root.get("consumes");
         boolean consumesPower = cons != null && cons.getFloat("power", 0f) > 0f;
         if (consumesPower || root.getBoolean("pulse", false)) return "phase-conduit";
      }
      return "bridge-conduit";
   }

   /**
    * 11/18 Pump 一族（同为一个引擎类，三族原版方块）的贴图前缀：
    *  - mechanical-pump（1×1，不耗电）/ rotary-pump（2×2，耗电 0.3）/ impulse-pump（3×3，耗电 1.3），
    *    三者主体图与 -liquid 尺寸各不相同（32/64/96 px），拉错族 = 贴图与占地错位（与 LiquidRouter 同类的坑）。
    * 区分顺序：research（本工具模板写原版方块名）→ size（2 取回转泵、3 取脉冲泵）→ 兜底 1×1 机械泵。
    */
   public static String vanillaPumpBase(arc.util.serialization.JsonValue root) {
      if (root != null) {
         String research = root.getString("research", "");
         if (research != null) {
            String r = research.trim();
            if (r.startsWith("rotary-pump")) return "rotary-pump";
            if (r.startsWith("impulse-pump")) return "impulse-pump";
            if (r.startsWith("mechanical-pump")) return "mechanical-pump";
         }
         int size = root.getInt("size", 1);
         if (size >= 3) return "impulse-pump";
         if (size == 2) return "rotary-pump";
      }
      return "mechanical-pump";
   }

   /**
    * LiquidRouter 一族（同为一个引擎类，三族原版方块）的贴图前缀：
    *  - liquid-router（1×1，储 120）/ liquid-container（2×2，储 700）/ liquid-tank（3×3，储 1800），
    *    三者的主体图与 -bottom 尺寸各不相同（32/64/96 px），拉错族 = 贴图缩放错乱（与 LiquidBridge 同类的坑）。
    * 区分顺序：research（本工具模板写原版方块名）→ size（2 取容器、3 取储罐）→ 兜底 1×1 路由器。
    */
   public static String vanillaRouterBase(arc.util.serialization.JsonValue root) {
      if (root != null) {
         String research = root.getString("research", "");
         if (research != null) {
            String r = research.trim();
            if (r.startsWith("liquid-container")) return "liquid-container";
            if (r.startsWith("liquid-tank")) return "liquid-tank";
            if (r.startsWith("liquid-router")) return "liquid-router";
         }
         int size = root.getInt("size", 1);
         if (size >= 3) return "liquid-tank";
         if (size == 2) return "liquid-container";
      }
      return "liquid-router";
   }

   /**
    * 原版 region 后缀重映射：mod 引擎槽位名 → 原版 atlas 真实后缀。
    * 例如 DirectionLiquidBridge 引擎 bridgeBotRegion 槽名为 -bridge-bot，
    * 但原版 reinforced-bridge-conduit 的这张贴图名为 -liquid；
    * 自愈拉原版贴图时必须用 -liquid 才能命中，写进工程的文件名仍是 -bridge-bot（引擎运行时认的槽名）。
    */
   public static String vanillaSuffix(String type, String suffix) {
      String t = simpleType(type);
      if (t.equals("DirectionLiquidBridge") && "-bridge-bot".equals(suffix)) return "-liquid";
      return suffix;
   }

   /** 分组标题。 */
   public static String title(String type) {
      String t = simpleType(type);
      if (t.equals("StackConveyor")) return "传送带状态贴图（含边框）StackConveyor textures";
      if (t.equals("ItemBridge") || t.equals("BufferedItemBridge")) return "传送带桥贴图 ItemBridge textures";
      if (isMassDriverType(t)) return "质量驱动器贴图 MassDriver textures";
      if (t.equals("LiquidBridge")) return "导管桥贴图 LiquidBridge textures";
      if (t.equals("Conduit")) return "水导管贴图 Conduit textures";
      if (t.equals("LiquidRouter")) return "储液方块贴图 LiquidRouter textures（液体层由引擎着色）";
      if (t.equals("LiquidJunction")) return "导管交叉器贴图 LiquidJunction textures（单张主体图）";
      if (t.equals("DirectionLiquidBridge")) return "高级导管桥贴图 DirectionLiquidBridge textures";
      if (t.equals("Pump")) return "水泵贴图 Pump textures（液体填充层）";
      if (isLaunchPadType(t)) return "发射台贴图 LaunchPad textures（吊舱 -pod / 进度灯 -light）";
      if (isLandingPadType(t)) return "接收台贴图 LandingPad textures（吊舱 -pod）";
      if (isCoreType(t)) return "核心贴图 CoreBlock textures（队伍色 -team / 升空降落火焰 -thruster1·2）";
      if (isFactorySpriteType(t)) return "工厂火焰贴图 Factory flame textures（工作时的 -top 亮斑）";
      return "";
   }

   /** 每个槽位的中文用途说明。 */
   public static String label(String type, String suffix) {
      String t = simpleType(type);
      if (t.equals("StackConveyor")) {
         switch (suffix) {
            case "-0": return "普通运输（移动态）";
            case "-1": return "起点（装载态）";
            case "-2": return "终点（卸载态）";
            case "-edge": return "边框 / 转弯（四方向拼接）";
            case "-stack": return "物品堆（运输动画）";
            default: return suffix;
         }
      }
      if (t.equals("ItemBridge") || t.equals("BufferedItemBridge") || t.equals("LiquidBridge")) {
         switch (suffix) {
            case "-end": return "桥两端方块";
            case "-bridge": return "桥身（拉伸）";
            case "-arrow": return "箭头（传输动画）";
            default: return suffix;
         }
      }
      if (t.equals("DirectionLiquidBridge")) {
         switch (suffix) {
            case "-dir": return "方向指示";
            case "-bridge": return "桥身（拉伸）";
            case "-bridge-bot": return "桥底（暗色底层）";
            case "-bridge-liquid": return "液体桥身（着色）";
            case "-arrow": return "箭头（传输动画）";
            case "-bottom": return "底座（底层，固定不旋转）";
            default: return suffix;
         }
      }
      if (isMassDriverType(t)) {
         switch (suffix) {
            case "-base": return "底座（底层，固定不旋转，先于主体绘制）";
            default: return suffix;
         }
      }
      if (t.equals("Conduit")) {
         if (suffix.startsWith("-top-")) return "管顶（连通形态 " + suffix.substring(5) + "，引擎按相邻导管自动选图）";
         if (suffix.startsWith("-bottom-")) return "管底（暗色管壁，形态 " + suffix.substring(8) + "，须与管顶同号成对）";
         return suffix;
      }
      if (t.equals("LiquidRouter")) {
         switch (suffix) {
            case "-bottom": return "底座（液体层之下的暗色底板，液体按颜色铺在其上）";
            default: return suffix;
         }
      }
      if (t.equals("Pump")) {
         switch (suffix) {
            case "-liquid": return "液体填充层（引擎按当前液体颜色平铺，须是透明底）";
            default: return suffix;
         }
      }
      if (isLaunchPadType(t)) {
         switch (suffix) {
            case "-pod": return "发射物贴图（方块上的吊舱 + 升空动画里的飞行体，两处共用这一张）";
            case "-light": return "进度灯（按装载/计时进度逐格点亮，缺图则不画）";
            default: return suffix;
         }
      }
      if (isLandingPadType(t)) {
         switch (suffix) {
            case "-pod": return "吊舱（降落动画中的飞船，画在主体之上）";
            default: return suffix;
         }
      }
      if (isFactorySpriteType(t)) {
         switch (suffix) {
            case "-top": return "工作火焰层（工厂运行时叠在主体上的淡黄火焰亮斑；缺图 = 工作期间显示白底红字 oh no 的 error 方块）";
            default: return suffix;
         }
      }
      if (isCoreType(t)) {
         switch (suffix) {
            case "-team": return "队伍色蒙版（平时叠在核心上；发射/降落动画里旋转绘制，缺它 = 旋转的红字 oh no）";
            case "-thruster1": return "升空/降落火焰 1（下落动画四向喷射的其中两侧）";
            case "-thruster2": return "升空/降落火焰 2（另外两侧）";
            default: return suffix;
         }
      }
      return suffix;
   }
}
