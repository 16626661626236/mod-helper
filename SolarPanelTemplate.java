package newtest;

/**
 * 11/13 经济系列（用户要求）：太阳能板 = 原版「大型太阳能板」solar-panel-large
 * （引擎类 mindustry.world.blocks.power.SolarGenerator，extends PowerGenerator）。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar + Blocks.java 实证，非推测）：
 *  - SolarGenerator 构造器只做两件事：flags 清空（连 generator 标记都不带）、envEnabled = -1；
 *    其余全部沿用 PowerGenerator：sync = true、baseExplosiveness = 5.0，
 *    以及 PowerDistributor 的 outputsPower = true、consumesPower = false；
 *    drawer 仍是 DrawDefault ⇒ 引擎只要一张主体图，没有 -top / -rotator 之类固定槽位。
 *  - 发电量 = powerProduction × productionEfficiency，其中 productionEfficiency 每帧由
 *    SolarGeneratorBuild.updateTile() 重算：
 *    state.rules.solarMultiplier × maxZero(Attribute.light.env() + (开光照 ? 1 - 环境光 alpha : 1))
 *    ⇒ 白天满功率、夜里归零，与电池不同（电池靠 consumes.powerBuffered 储电）。
 *  - 原版数值（Blocks.java 实证）：size 3、powerProduction 1.6（打表 1.6×60 = 96 电力/秒）、
 *    requirements lead×60 + silicon×70 + phase-fabric×15、category power；
 *    health 未显式赋值 ⇒ 由 Block.init 按 size²×40×材料 healthScaling 计算，
 *    这里同样不写 health，让引擎算出的值与同名原版方块一致。
 *  - 主体贴图取原版 solar-panel-large（sprites.atlas 实证 96×96 px = 3×3 瓦片），
 *    DrawDefault 直接画这一整张，不需要任何额外的 <name>-xxx.png。
 */
public class SolarPanelTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "太阳能板 SolarPanel(光照发电)";
   }

   @Override
   public String fileName() {
      return "solar-panel.json";
   }

   /** 主体图取原版 largeSolarPanel（3×3，96×96）。 */
   @Override
   public String vanillaRegion() {
      return "solar-panel-large";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      return "{\n  // 太阳能板 = 光照发电：功率随地图光照（Attribute.light）× 规则 solarMultiplier 变化，入夜自动归零。\n"
         + "  // 参数对齐原版「大型太阳能板」(solar-panel-large)：3×3 占地、1.6 电力/帧（打表 96 电力/秒）。\n"
         + "  // 想改大小时请连 powerProduction 一起改（原版 1×1 小太阳能板是 0.12）。\n"
         + "  \"type\": \"SolarGenerator\",\n  \"name\": \"太阳能板\",\n  \"size\": 3,\n"
         + "  \"powerProduction\": 1.6,\n"
         + "  \"requirements\": [\n    { \"item\": \"lead\", \"amount\": 60 },\n    { \"item\": \"silicon\", \"amount\": 70 },\n    { \"item\": \"phase-fabric\", \"amount\": 15 }\n  ],\n"
         + "  \"category\": \"power\",\n  \"research\": \"solar-panel-large\"\n}\n";
   }
}
