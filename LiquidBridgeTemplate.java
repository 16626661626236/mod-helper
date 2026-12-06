package newtest;

/**
 * 11/12 经济系列修复：相织布「水导管桥」= 原版 phase-conduit（引擎类 LiquidBridge，extends ItemBridge）。
 *
 * 与物品侧「高级传送带桥（相织布）」(BufferedItemBridgeTemplate → phase-conveyor / ItemBridge) 平行的一套：
 * 强化级桥 —— 耗电、远射程、贴图取 phase-conduit。
 * 普通级（不耗电、range 4、bridge-conduit）另见 LiquidConduitTemplate。
 * 两族在引擎里同为 LiquidBridge，只靠【贴图前缀 + 参数】区分；本类此前误取 bridge-conduit 贴图，
 * 正是「水导管桥 / 相织布水导管桥」混淆的根源，现已改正。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5，Blocks.phaseConduit）：
 *  - 类型同样 LiquidBridge（hasItems=false / hasLiquids=true / outputsLiquid=true / canOverdrive=false）。
 *  - 原版 phase-conduit 实测：range=12、arrowPeriod=0.9、arrowTimeScl=2.75、hasPower=true、
 *    pulse=true、liquidCapacity=100、noAcceptDisabled=true、consumePower(0.3)、floating=true；
 *    requirements 相织物×5 + 硅×7 + 玻璃×20 + 钛×10；health 未覆写 ⇒ 40（1×1）。
 *  - 未覆写的项沿用 ItemBridge 默认：fadeIn=true、moveArrows=true、arrowSpacing=4、arrowOffset=2、
 *    bridgeWidth=6.5、linkSameType=true。
 *  - 贴图槽位：phase-conduit（主体）/ -end / -bridge / -arrow（图集实测存在）。
 *  - LiquidBridgeBuild.updateTransport 用 moveLiquid，transportTime 对本类无效 ⇒ 写 0。
 */
public class LiquidBridgeTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "相织布水导管桥 Woven Liquid Conduit Bridge";
   }

   @Override
   public String fileName() {
      return "phase-conduit.json";
   }

   @Override
   public String vanillaRegion() {
      return "phase-conduit";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      // 参数全部对齐原版 phase-conduit（耗电 0.3、range 12）：这是「强化级」定位。
      // research 写原版方块名：BlockSpriteGroups.vanillaBaseFor 靠它区分两族贴图。
      // category 必须是 liquid（原版 phase-conduit 属「液体/水管」页）：写成 distribution 会让
      // 这个桥出现在「传送带」页签里（用户实测反馈），物品桥才用 distribution。
      return "{\n  \"type\": \"LiquidBridge\",\n  \"name\": \"相织布水导管桥\",\n  \"size\": 1,\n"
         + "  \"range\": 12,\n  \"transportTime\": 0,\n"
         + "  \"fadeIn\": true,\n  \"moveArrows\": true,\n  \"pulse\": true,\n  \"linkSameType\": true,\n"
         + "  \"arrowSpacing\": 4,\n  \"arrowPeriod\": 0.9,\n  \"arrowTimeScl\": 2.75,\n  \"arrowOffset\": 2,\n"
         + "  \"bridgeWidth\": 6.5,\n  \"noAcceptDisabled\": true,\n"
         + "  \"hasLiquids\": true,\n  \"hasItems\": false,\n  \"hasPower\": true,\n  \"consumes\": { \"power\": 0.3 },\n"
         + "  \"floating\": true,\n  \"liquidCapacity\": 100,\n"
         + "  \"health\": 40,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n"
         + "  \"update\": true,\n  \"rotate\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"phase-fabric\", \"amount\": 5 },\n"
         + "    { \"item\": \"silicon\", \"amount\": 7 },\n"
         + "    { \"item\": \"metaglass\", \"amount\": 20 },\n"
         + "    { \"item\": \"titanium\", \"amount\": 10 }\n"
         + "  ],\n  \"category\": \"liquid\",\n  \"research\": \"phase-conduit\"\n}\n";
   }
}
