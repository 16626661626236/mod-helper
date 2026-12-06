package newtest;

/**
 * 11/12 经济系列修复：普通「导管桥」= 原版 bridge-conduit（引擎类 LiquidBridge，extends ItemBridge）。
 *
 * 与物品侧「传送带桥」(ItemBridgeTemplate → bridge-conveyor / BufferedItemBridge) 平行的一套：
 * 普通级桥 —— 不耗电、短射程、贴图取 bridge-conduit。相织布级另见 LiquidBridgeTemplate(phase-conduit)。
 * 两块方块在引擎里同为 LiquidBridge（同一类），只能靠【贴图前缀】与参数区分，切勿再合并成一个模板。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5）：
 *  - LiquidBridge extends ItemBridge：构造器 hasItems=false、hasLiquids=true、outputsLiquid=true、
 *    canOverdrive=false、group=liquids；而 hasPower 继承 ItemBridge 默认 true
 *    ⇒ 普通导管桥必须显式 hasPower=false，否则会变成「要电的桥」。
 *  - 原版 bridge-conduit 实测（Blocks.java）：requirements graphite×4 + metaglass×8、floating=true、
 *    moveArrows=false、fadeIn=false、arrowSpacing=6、range=4、hasPower=false、liquidCapacity=100、
 *    noAcceptDisabled=true；health 未覆写 ⇒ Block.scaledHealth 默认 40（1×1 = 40）。
 *  - 贴图槽位：bridge-conduit（主体）/ -end（两端）/ -bridge（桥身）/ -arrow（箭头）。
 *    ContentRegions 按文件名加载，四张在 sprites 图集实测存在。
 *  - LiquidBridgeBuild.updateTransport 用 moveLiquid，不走 ItemBridge 的 transportCounter 循环
 *    ⇒ transportTime 对本类无效，写 0（与原版一致，也不会多出「物品/秒」统计项）。
 */
public class LiquidConduitTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "导管桥 Liquid Conduit Bridge";
   }

   @Override
   public String fileName() {
      return "liquid-bridge.json";
   }

   @Override
   public String vanillaRegion() {
      return "bridge-conduit";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      // 参数全部对齐原版 bridge-conduit（不耗电、range 4）：这是「普通级」定位，
      // 相织布级（耗电、range 12）在 LiquidBridgeTemplate，两者不再共用数值。
      // research 写原版方块名：BlockSpriteGroups.vanillaBaseFor 靠它区分两族贴图。
      // category 必须是 liquid（原版 bridge-conduit 属「液体/水管」页）：写成 distribution 会让
      // 这个桥出现在「传送带」页签里（用户实测反馈），物品桥才用 distribution。
      return "{\n  \"type\": \"LiquidBridge\",\n  \"name\": \"导管桥\",\n  \"size\": 1,\n"
         + "  \"range\": 4,\n  \"transportTime\": 0,\n"
         + "  \"fadeIn\": false,\n  \"moveArrows\": false,\n  \"pulse\": false,\n  \"linkSameType\": true,\n"
         + "  \"arrowSpacing\": 6,\n  \"arrowPeriod\": 0.4,\n  \"arrowTimeScl\": 6.2,\n  \"arrowOffset\": 2,\n"
         + "  \"bridgeWidth\": 6.5,\n  \"noAcceptDisabled\": true,\n"
         + "  \"hasLiquids\": true,\n  \"hasItems\": false,\n  \"hasPower\": false,\n"
         + "  \"floating\": true,\n  \"liquidCapacity\": 100,\n"
         + "  \"health\": 40,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n"
         + "  \"update\": true,\n  \"rotate\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"graphite\", \"amount\": 4 },\n"
         + "    { \"item\": \"metaglass\", \"amount\": 8 }\n"
         + "  ],\n  \"category\": \"liquid\",\n  \"research\": \"bridge-conduit\"\n}\n";
   }
}
