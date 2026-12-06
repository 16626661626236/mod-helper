package newtest;

public class BlockFolder extends ModFolder {
   @Override
   public String name() {
      return "方块 content/blocks";
   }

   @Override
   public String subDir() {
      return "content/blocks";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return "{\n  \"type\": \"Wall\",\n  \"name\": \"示例方块\",\n  \"health\": 100,\n  \"size\": 1,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 5 }\n  ],\n  \"category\": \"defense\",\n  \"research\": \"copper-wall\"\n}\n";
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{
         new WallTemplate(),
         new TurretTemplate(),
         new ConveyorTemplate(),
         new DrillTemplate(),
         // 11/18 用户要求：水泵（Pump，原版 mechanical-pump 参数；液体系列里与「钻机」平行的提取类方块）
         new PumpTemplate(),
         // 11/13 用户要求：删除「发电厂/发电机」模板 —— 工厂(CraftGenerator) 已同时具备发电参数，
         // 新增「电池 Battery」进经济系列（储电/配电，原版数值）。
         new BatteryTemplate(),
         // 11/13 经济系列（用户要求）：太阳能板 = 原版大型太阳能板 solar-panel-large
         // （SolarGenerator 光照发电，3×3、1.6 电力/帧 = 96 电力/秒）。
         new SolarPanelTemplate(),
         new FactoryTemplate(),
         new StorageTemplate(),
         new BuffTemplate(),
         new CoreTemplate(),
         new UnloaderTemplate(),
         new UnitFactoryTemplate(),
         new StackConveyorTemplate(),
         new RouterTemplate(),
         new JunctionTemplate(),
         new ArmoredConveyorTemplate(),
         new ItemBridgeTemplate(),
         new BufferedItemBridgeTemplate(),
         // 11/13 液体系列（用户要求）：水导管(conduit) / 储液器(liquid-container) / 导管交叉器(liquid-junction)
         // 与物品侧「传送带 / 路由器·仓库 / 交叉器」一一平行，同属「液体」页（json category=liquid）
         new ConduitTemplate(),
         new LiquidContainerTemplate(),
         new LiquidJunctionTemplate(),
         // 11/12 液体桥与物品桥一一平行：导管桥(bridge-conduit) / 相织布水导管桥(phase-conduit)
         new LiquidConduitTemplate(),
         new LiquidBridgeTemplate(),
         new MassDriverTemplate(),
         // 11/25 用户要求：发射台 / 接收台（与质量驱动器同属跨区块物流，各一个独立按钮）
         new LaunchPadTemplate(),
         new LandingPadTemplate(),
         new FloorTemplate(),
         new PropTemplate(),
         new OreBlockTemplate(),
         new StaticWallTemplate(),
         new StaticPropTemplate(),
         new ShallowLiquidTemplate(),
         new SteamVentTemplate()
      };
   }

   // 三大部分分组：战斗（炮塔/防御墙/单位制造/核心/辅助方块）
   public ContentTemplate[] combatTemplates() {
      return new ContentTemplate[]{
         new TurretTemplate(),
         new WallTemplate(),
         new UnitFactoryTemplate(),
         new CoreTemplate(),
         new BuffTemplate()
      };
   }

   // 11/13 用户要求：经济内容太多，平均拆成「经济1 / 经济2」两列（方块页由 3 列变 4 列）。
   //   经济1 = 物品 + 液体的「输送」类（路由器/交叉器/物品桥与传送带桥/导管/储液器/导管交叉器/导管桥）
   //   经济2 = 「生产 · 电力 · 物流」类（装卸/工厂/电池/太阳能板/钻头/仓库/节点/加成）
   // 拆分原则：两列内容量尽量均衡（10 / 9），原有按钮一个不丢、不重复。
   // 经济1（输送系列：物品传送带类 + 液体导管类）
   public ContentTemplate[] economyTemplates1() {
      return new ContentTemplate[]{
         // [临时隐藏] 暂时隐藏“传送带 / Conveyor”按钮，需要时取消注释本行恢复
         // new ConveyorTemplate(),
         // [临时隐藏] 暂时隐藏“叠加传送带 / StackConveyor”按钮，需要时取消注释本行恢复
         // new StackConveyorTemplate(),
         new RouterTemplate(),
         new JunctionTemplate(),
         new ArmoredConveyorTemplate(),
         // 11/12 经济系列（用户二次修正）：传送带桥 = BufferedItemBridge（bridge-conveyor）；
         // 相织布桥 = ItemBridge（phase-conveyor），重建为 BufferedItemBridgeTemplate 并重新出按钮。
         // 两座桥参数/外观不同，分两个按钮，不再合并。
         new ItemBridgeTemplate(),
         new BufferedItemBridgeTemplate(),
        // 11/13 经济系列（用户第三次要求）：液体输送三件套，与物品侧平行、按原版参数与贴图
        //   水导管     = conduit        / Conduit         （1×1、不耗电、自动接交叉器与导管桥）
        //   储液器     = liquid-container / LiquidRouter  （2×2、储液 700、向四周平均输出）
        //   导管交叉器 = liquid-junction / LiquidJunction （1×1、两条垂直导管各走各的）
        new ConduitTemplate(),
        new LiquidContainerTemplate(),
        new LiquidJunctionTemplate(),
        // 11/12 经济系列：液体系列桥与物品系列一一平行，两族各一个按钮、各一套参数与贴图：
        //   导管桥     = bridge-conduit  / LiquidBridge（原版普通导管桥：不耗电、range 4）
        //   相织布水导管桥 = phase-conduit / LiquidBridge（原版相织布导管桥：耗电 0.3、range 12）
        // 两者引擎类同为 LiquidBridge，此前共用过一个模板（名字相织布、贴图却取 bridge-conduit），
        // 正是「水导管桥 / 相织布水导管桥」混淆的根源；现按用户要求拆成两个。
        // 注：DirectionLiquidBridgeTemplate（高级导管桥）已按用户要求彻底移除，不再在模板注册。
        new LiquidConduitTemplate(),
        new LiquidBridgeTemplate()
      };
   }

   // 经济2（生产 / 电力 / 物流辅助：装卸、工厂、电池、太阳能板、钻头、仓库、能量节点、加成）
   public ContentTemplate[] economyTemplates2() {
      return new ContentTemplate[]{
        new MassDriverTemplate(),
         // 11/25 用户要求：发射台(Launch Pad) / 接收台(Landing Pad) —— 原版战役跨区块物流的两个
         // 独立方块（LaunchPad / LandingPad 两个不同引擎类），紧跟在同为跨图物流的质量驱动器后面。
         new LaunchPadTemplate(),
         new LandingPadTemplate(),
         new UnloaderTemplate(),
         new FactoryTemplate(),
         new BatteryTemplate(),
         // 11/13 经济系列（用户要求）：太阳能板（SolarGenerator，原版大型太阳能板参数与贴图）
         new SolarPanelTemplate(),
         new DrillTemplate(),
         // 11/18 用户要求：水泵（Pump）—— 液体提取，与同列的钻机（物品提取）一一平行
         new PumpTemplate(),
         new StorageTemplate(),
         new PowerNodeTemplate(),
         new BuffTemplate()
      };
   }

   // 环境（自然生成类方块）
   public ContentTemplate[] environmentTemplates() {
      return new ContentTemplate[]{
         new FloorTemplate(),
         new PropTemplate(),
         new OreBlockTemplate(),
         new StaticWallTemplate(),
         new StaticPropTemplate(),
         new ShallowLiquidTemplate(),
         new SteamVentTemplate()
      };
   }
}
