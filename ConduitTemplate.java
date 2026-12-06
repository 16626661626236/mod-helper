package newtest;

/**
 * 11/13 经济系列（用户要求）：水导管 = 原版 conduit（引擎类 Conduit，extends LiquidBlock，implements Autotiler）。
 *
 * 与物品侧「传送带」(ConveyorTemplate → conveyor) 一一平行的液体输送方块：1×1、不耗电、靠液体自流前推。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5）：
 *  - Conduit 构造器默认：rotate=true、solid=false、floating=true、underBullets=true、
 *    conveyorPlacement=true、noUpdateDisabled=true、canOverdrive=false、drawCached=true、botColor=565656。
 *  - ConduitBuild.updateTile 只在液体量 > 1e-4 时 moveLiquidForward(leaks, current)；leaks 默认 true
 *    ⇒ 被摧毁会把管内液体漏到地上（原版行为）。
 *  - Conduit.init：junctionReplacement 缺省取 Blocks.liquidJunction、bridgeReplacement 取 Blocks.bridgeConduit
 *    ⇒ 拖线建造时自动把交叉处换成流体交叉器、跨格换成导管桥，无需本模板额外配置。
 *  - 贴图槽位（ContentRegions 实证）：botRegions[0..4] = <name>-bottom-0..4（缺时回退 conduit-bottom-N）、
 *    topRegions[0..4] = <name>-top-0..4（无回退）；这 10 张图由 BlockSpriteGroups.CONDUIT 整套生成，不写进 json。
 *  - 原版 atlas 里【没有】单独的 conduit 主图和 conduit-cap（实测 _game_sprites.aatls 区域名）：
 *    Conduit.icons() 用 Core.atlas.find("conduit-bottom") + topRegions[0]，
 *    capRegion 缺失时 Core.atlas.find 返回 error 区而被 capRegion.found()（TextureRegion.found()
 *    = Core.atlas.error != this）挡住不画 ⇒ 甩模板主体图用 conduit-bottom、且不生成 -cap，不会出红框。
 *  - 原版 conduit 实测（Blocks.java）：requirements metaglass×1、liquidCapacity=20、health=45、
 *    flammabilityScale=0.5、explosivenessScale=0.5；liquidPressure 未覆写 ⇒ 1.0。
 *  - category 必须是 liquid（原版导管属「液体」页）；写成 distribution 会跑到「传送带」页签。
 */
public class ConduitTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "水导管 Conduit";
   }

   @Override
   public String fileName() {
      return "conduit.json";
   }

   @Override
   public String vanillaRegion() {
      return "conduit-bottom";
   }

   /**
    * 11/13：主体贴图 = 原版「普通运输的导管」外观 —— conduit-bottom（暗色管壁）上叠 conduit-top-0（管顶）。
    * 原版 Conduit.icons() 就是这么合成的（{conduit-bottom, topRegions[0]}），所以建造菜单图标长这样；
    * 单导入 conduit-bottom 只能得到那块灰蓝底板。
    */
   @Override
   public String[] vanillaMainParts() {
      return new String[]{"conduit-bottom", "conduit-top-0"};
   }

   /** 11/13：10 张瓦片（bottom-0..4 / top-0..4）并入「多贴图（合成层）」列表，保留各自编辑能力。 */
   @Override
   public boolean autoGenerateConduitTiles() {
      return true;
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      // 参数全部对齐原版 conduit。research 写原版方块名：BlockSpriteGroups 的自愈与
      // 贴图面板都按 type=Conduit 取 conduit 一族的前缀。
      return "{\n  \"type\": \"newtest.LumConduit\",\n  \"name\": \"水导管\",\n  \"size\": 1,\n"
         + "  \"liquidCapacity\": 20,\n  \"liquidPressure\": 1.0,\n"
         + "  \"flammabilityScale\": 0.5,\n  \"explosivenessScale\": 0.5,\n"
         + "  \"solid\": false,\n  \"floating\": true,\n  \"underBullets\": true,\n"
         + "  \"canOverdrive\": false,\n  \"conveyorPlacement\": true,\n  \"noUpdateDisabled\": true,\n"
         + "  \"update\": true,\n  \"rotate\": true,\n"
         + "  \"health\": 45,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"metaglass\", \"amount\": 1 }\n"
         + "  ],\n  \"category\": \"liquid\",\n  \"research\": \"conduit\"\n}\n";
   }
}
