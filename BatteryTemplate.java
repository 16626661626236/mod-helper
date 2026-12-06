package newtest;

/**
 * 11/13 经济系列（用户要求）：电池 = 原版 Battery（引擎类 mindustry.world.blocks.power.Battery，extends PowerDistributor）。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar 实证，非推测）：
 *  - 储电量来自 consumes.powerBuffered（ConsumePower.buffered=true，capacity=该值）：
 *    PowerGraph 把「outputsPower && consumesPower && consPower.buffered」的建筑归进 batteries，
 *    电池就是电网的缓冲池（无 update 也能用，Battery 构造器里 update=false）。
 *  - Battery 构造器默认：outputsPower=true、consumesPower=true、canOverdrive=false、
 *    flags=battery、destructible=true、update=false；方块自带电量条与充放电。
 *  - Battery.checkDrawDefault：drawer=DrawMulti(DrawDefault, DrawPower(@emptyLightColor/#f8c266, @fullLightColor/#fb9567), DrawRegion("-top"))
 *    ⇒ 引擎除主体图外还要 <name>-top.png；DrawRegion.load 用 Core.atlas.find 且 draw() 不判 found()，
 *    缺图会把 atlas 的 error 贴图画在方块上（红白方块），故模板打开 autoGenerateBatteryTop 生成顶图。
 *  - 原版数值（Blocks.java 实证）：size 1、requirements copper×5 + lead×20、consumePowerBuffered 4000、
 *    baseExplosiveness 1.0；health 未显式赋值 ⇒ 由 Block.init 按 size²×40×材料 healthScaling 计算，
 *    这里同样不写 health，让引擎算出的值与同名原版方块一致。
 */
public class BatteryTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "电池 Battery(储电/配电)";
   }

   @Override
   public String fileName() {
      return "battery.json";
   }

   /** 主体图取原版 battery（1×1，32×32）。 */
   @Override
   public String vanillaRegion() {
      return "battery";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   /** 引擎需要的 <name>-top.png（Battery.checkDrawDefault 的 DrawRegion("-top")），缺图会画 error 贴图。 */
   @Override
   public boolean autoGenerateBatteryTop() {
      return true;
   }

   @Override
   public String sampleJson() {
      return "{\n  // 电池 = 电网缓冲池：电力盈余时存、缺电时放。储电量 = consumes.powerBuffered（电力单位）。\n"
         + "  // 想改大小就把 size 与储电量一起改（储电量与体积无关，2×2 的储电方块请自己给大一点的值）。\n"
         + "  \"type\": \"Battery\",\n  \"name\": \"电池\",\n  \"size\": 1,\n"
         + "  \"baseExplosiveness\": 1.0,\n"
         + "  \"update\": false,\n"
         + "  \"consumes\": {\n    \"powerBuffered\": 4000.0\n  },\n"
         + "  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 5 },\n    { \"item\": \"lead\", \"amount\": 20 }\n  ],\n"
         + "  \"category\": \"power\",\n  \"research\": \"battery\"\n}\n";
   }
}
