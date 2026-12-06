package newtest;

/**
 * 11/12 经济系列修复：「高级传送带」按用户要求改为塑钢型 StackConveyor。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5）：
 *  - 原版 plastanium-conveyor = StackConveyor（speed 0.06666667 / health 90 / itemCapacity 10）。
 *  - StackConveyor 不是帧图型传送带：ContentRegions.loadRegions 按文件名加载
 *    &lt;name&gt;-0 / -1 / -2 / -edge / -stack / -glow / -edge-glow；
 *    StackConveyorBuild 用 regions[state] 画普通运输(0)/起点装载(1)/终点卸载(2)，
 *    四方向补 -edge（转弯/边缘），移动中的物品堆画 -stack。
 *  - 这些贴图槽位由 BlockSpriteGroups + ContentUI.doGenerate / ContentPreviewUI 整套生成，
 *    不写进 json。
 */
public class ArmoredConveyorTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "高级传送带 Stack Conveyor";
   }

   @Override
   public String fileName() {
      return "stack-conveyor.json";
   }

   @Override
   public String vanillaRegion() {
      return "plastanium-conveyor";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"StackConveyor\",\n  \"name\": \"高级传送带\",\n  \"size\": 1,\n"
         + "  \"speed\": 0.06666667,\n"
         + "  \"health\": 90,\n  \"armor\": 0,\n  \"itemCapacity\": 10,\n"
         + "  \"recharge\": 2,\n  \"baseEfficiency\": 0,\n  \"outputRouter\": true,\n"
         + "  \"glowColor\": \"cccccc\",\n  \"glowAlpha\": 0.25,\n"
         + "  \"loadEffect\": \"conveyorPoof\",\n  \"unloadEffect\": \"conveyorPoof\",\n"
         + "  \"buildCostMultiplier\": 1.0,\n"
         + "  \"hasItems\": true,\n  \"update\": true,\n  \"rotate\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"copper\", \"amount\": 2 },\n"
         + "    { \"item\": \"lead\", \"amount\": 2 },\n"
         + "    { \"item\": \"titanium\", \"amount\": 1 }\n"
         + "  ],\n  \"category\": \"distribution\",\n  \"research\": \"plastanium-conveyor\"\n}\n";
   }
}
