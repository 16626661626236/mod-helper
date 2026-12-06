package newtest;

/**
 * 11/12 经济系列修复：重建「相织布桥 / 高级传送带桥」= 原版 phase-conveyor（引擎类 ItemBridge）。
 *
 * 之前两座桥被合并为单按钮「传送带桥」(BufferedItemBridge)，导致真正的相织布桥(ItemBridge)丢失，
 * 本类原先是 BufferedItemBridge 的兼容占位(已损坏)。现按用户要求重建为相织布桥，
 * 并重新加入经济(Economy)按钮列（11/13 经济拆列后位于 BlockFolder.economyTemplates1 输送列）。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5 的 mindustry.world.blocks.distribution.ItemBridge）：
 *  - ItemBridge 字段：range / transportTime / fadeIn / moveArrows / pulse / linkSameType /
 *    arrowSpacing / arrowOffset / arrowPeriod / arrowTimeScl / bridgeWidth / noAcceptDisabled。
 *   注意：ItemBridge 本身【没有】speed（speed 是 BufferedItemBridge 追加的），故本模板不写 speed。
 *  - ContentRegions.loadRegions 按文件名加载 <name>-end（两端方块）/ -bridge（桥身）/
 *    -arrow（传输箭头动画）；ItemBridgeBuild.draw() 依次画两端、Lines.line 拉伸桥身、按
 *    arrowSpacing/arrowPeriod/arrowTimeScl 循环画箭头。缺一张 = error 贴图。
 *  - 原版 phase-conveyor 的 atlas 前缀即 "phase-conveyor"（vanillaRegion 取它，
 *    BlockSpriteGroups.vanillaBase("ItemBridge") 亦返回 "phase-conveyor"），
 *    默认贴图自愈会据此补齐 -end/-bridge/-arrow。
 */
public class BufferedItemBridgeTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "高级传送带桥（相织布） Phase Bridge";
   }

   @Override
   public String fileName() {
      return "phase-conveyor.json";
   }

   @Override
   public String vanillaRegion() {
      return "phase-conveyor";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      // size=1：phase-conveyor 未覆写 Block.size（默认 1），旧模板写 3 会变成 3x3 大方块。
      // 不写 speed：ItemBridge 引擎类无此字段（speed 属 BufferedItemBridge），写上会被游戏静默忽略。
      // transportTime 必须 >0：ItemBridge 基类的 updateTransport 跑 while(transportCounter>=transportTime)，
      // 若=0 则永不终止，桥一连上伙伴就死循环卡死游戏（旧模板=0 正是“放置后未响应”的根因）。
      return "{\n  \"type\": \"ItemBridge\",\n  \"name\": \"高级传送带桥\",\n  \"size\": 1,\n"
         + "  \"range\": 6,\n  \"transportTime\": 0.1,\n"
         + "  \"fadeIn\": false,\n  \"moveArrows\": true,\n  \"pulse\": false,\n  \"linkSameType\": true,\n"
         + "  \"arrowSpacing\": 6,\n  \"arrowPeriod\": 0.4,\n  \"arrowTimeScl\": 6.2,\n  \"arrowOffset\": 2,\n"
         + "  \"bridgeWidth\": 6.5,\n  \"noAcceptDisabled\": false,\n"
         + "  \"itemCapacity\": 10,\n  \"hasItems\": true,\n  \"health\": 60,\n  \"armor\": 0,\n"
         + "  \"buildCostMultiplier\": 1.0,\n  \"update\": true,\n  \"rotate\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"copper\", \"amount\": 3 },\n"
         + "    { \"item\": \"lead\", \"amount\": 3 }\n"
         + "  ],\n  \"category\": \"distribution\",\n  \"research\": \"phase-conveyor\"\n}\n";
   }
}
