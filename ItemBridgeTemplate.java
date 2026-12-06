package newtest;

/**
 * 11/12 经济系列修复：「传送带桥」单按钮 = 普通传送带桥 BufferedItemBridge。
 *
 * 用户口径：原「高级传送带桥（相织布桥 phase-conveyor / ItemBridge）」与「普通传送带桥
 * （bridge-conveyor / BufferedItemBridge）」参数几乎一致，合并为一类，固定用参数更全的
 * BufferedItemBridge（继承 ItemBridge + speed / bufferCapacity / displayedSpeed）。
 * 另一模板 BufferedItemBridgeTemplate 已从经济栏移除，仅保留兼容。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5）：
 *  - ItemBridge 字段：range / transportTime / fadeIn / moveArrows / pulse / linkSameType /
 *    arrowSpacing / arrowOffset / arrowPeriod / arrowTimeScl / bridgeWidth / noAcceptDisabled。
 *  - BufferedItemBridge 追加：speed / bufferCapacity / displayedSpeed（默认 40 / 50 / 11）。
 *  - 原版 bridge-conveyor：range 4 / speed 74 / bufferCapacity 14 / arrowSpacing 6 /
 *    fadeIn=false / moveArrows=false / crushFragile=true。
 *  - ContentRegions.loadRegions 按文件名加载 &lt;name&gt;-end（两端方块）/ -bridge（桥身）/
 *    -arrow（传输箭头动画）；ItemBridgeBuild.draw() 依次画两端、Lines.line 拉伸桥身、按
 *    arrowSpacing/arrowPeriod/arrowTimeScl 循环画箭头。缺一张 = error 贴图。
 */
public class ItemBridgeTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "传送带桥 Bridge Conveyor";
   }

   @Override
   public String fileName() {
      return "bridge-conveyor.json";
   }

   @Override
   public String vanillaRegion() {
      return "bridge-conveyor";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      // size=1：CFR 实证原版 bridge-conveyor 未覆写 Block.size（默认 1），旧模板写 3 会变成 3x3 大方块。
      return "{\n  \"type\": \"BufferedItemBridge\",\n  \"name\": \"传送带桥\",\n  \"size\": 1,\n"
         + "  \"range\": 4,\n  \"speed\": 74,\n  \"displayedSpeed\": 11,\n  \"bufferCapacity\": 14,\n"
         + "  \"transportTime\": 0,\n"
         + "  \"fadeIn\": false,\n  \"moveArrows\": true,\n  \"pulse\": false,\n  \"linkSameType\": true,\n"
         + "  \"arrowSpacing\": 6,\n  \"arrowPeriod\": 0.4,\n  \"arrowTimeScl\": 6.2,\n  \"arrowOffset\": 2,\n"
         + "  \"bridgeWidth\": 6.5,\n  \"noAcceptDisabled\": false,\n"
         + "  \"itemCapacity\": 10,\n  \"hasPower\": false,\n  \"canOverdrive\": true,\n  \"crushFragile\": true,\n"
         + "  \"health\": 60,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n"
         + "  \"hasItems\": true,\n  \"update\": true,\n  \"rotate\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"copper\", \"amount\": 3 },\n"
         + "    { \"item\": \"lead\", \"amount\": 3 }\n"
         + "  ],\n  \"category\": \"distribution\",\n  \"research\": \"bridge-conveyor\"\n}\n";
   }
}
