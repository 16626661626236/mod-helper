package newtest;

/**
 * 11/12 经济系列新增：高级导管桥 = 原版 reinforced-bridge-conduit（引擎类 DirectionLiquidBridge，extends DirectionBridge）。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5）：
 *  - DirectionBridge 贴图系统异于传送带桥：主 region + dirRegion(-dir) + bridgeRegion(-bridge) +
 *    bridgeBotRegion(-bridge-bot) + bridgeLiquidRegion(-bridge-liquid) + arrowRegion(-arrow)；
 *    DirectionLiquidBridge 另追加 bottomRegion(-bottom)（drawCached 底层绘制）。
 *    故 BlockSpriteGroups.DIRECTION_LIQUID_BRIDGE 列出全部 7 个槽位自愈。
 *  - 构造器：liquidPadding=1.0f、liquidCapacity=20.0f；speed 字段默认 0（其 updateTile 用 moveLiquid，
 *    不跑 speed 死循环，但给个 5.0 以便 stats 显示/未来扩展）。
 *  - hasLiquids=true、hasItems=false（搬液体）；range 默认 4，本模板给 6。
 *  - DirectionLiquidBridgeBuild.updateTile 用 moveLiquid，无 transportTime/speed 死循环，放置不会卡死。
 */
public class DirectionLiquidBridgeTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "高级导管桥 Phase Conduit Bridge";
   }

   @Override
   public String fileName() {
      return "direction-liquid-bridge.json";
   }

   @Override
   public String vanillaRegion() {
      return "reinforced-bridge-conduit";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      // 原版 reinforced-bridge-conduit（v160.5 实测 atlas 名，DirectionLiquidBridge）：
      // requirements graphite×8 + beryllium×20、health=250、liquidCapacity=120、range=4、
      // hasPower=false、floating=true、underBullets=true、liquidPadding=1、bridgeBotRegion=-liquid。
      // 引擎 bridgeBotRegion 槽名是 -bridge-bot，原版贴图叫 -liquid ⇒ BlockSpriteGroups.vanillaSuffix 已重映射。
      // 本模板沿用相织布桥的 range=6 以便跨更远（原版为 4）；其余参数对齐原版。
      // 注意：高级导管桥(DirectionLiquidBridge) 与本 Mod 的「相织布水导管桥」(LiquidBridge) 是两块不同方块，
      // 耗电参数只加在相织布水导管桥上，高级导管桥保持原版无电。
      return "{\n  \"type\": \"DirectionLiquidBridge\",\n  \"name\": \"高级导管桥\",\n  \"size\": 1,\n"
         + "  \"range\": 6,\n  \"speed\": 5.0,\n  \"liquidCapacity\": 120.0,\n  \"liquidPadding\": 1.0,\n"
         + "  \"hasLiquids\": true,\n  \"hasItems\": false,\n  \"hasPower\": false,\n  \"floating\": true,\n  \"underBullets\": true,\n"
         + "  \"health\": 250,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n"
         + "  \"update\": true,\n  \"rotate\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"graphite\", \"amount\": 8 },\n"
         + "    { \"item\": \"beryllium\", \"amount\": 20 }\n"
         + "  ],\n  \"category\": \"distribution\"\n}\n";
   }
}
