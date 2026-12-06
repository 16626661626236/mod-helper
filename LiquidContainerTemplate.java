package newtest;

/**
 * 11/13 经济系列（用户要求）：储液器 = 原版 liquid-container（引擎类 LiquidRouter，extends LiquidBlock）；
 * 1×1 小号那版是液体路由器 liquid-router，本模板取 2×2 大容量储液版（若需 1×1 版另建模板）。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5）：
 *  - LiquidRouter 构造器默认：solid=true、noUpdateDisabled=true、canOverdrive=false、floating=true；
 *    liquidPadding 默认 0；updateTile 只做 dumpLiquid(current)（把液体平均倒向相邻可接受方块），
 *    acceptLiquid 只认同种液体或「存量 < 0.2」的空罐。
 *  - LiquidRouterBuild.draw 顺序：先画 bottomRegion（<name>-bottom，暗色底），
 *    再按 liquidPadding 铺液体帧（引擎按当前液体颜色着色），最后画 region（主体框架）。
 *    ⇒ 只有 -bottom 是必须生成的额外槽位（liquidRegion / topRegion 虽被 ContentRegions 加载但本类不画）。
 *  - 原版 liquid-container 实测（Blocks.java）：size=2、liquidCapacity=700、solid=true、
 *    requirements titanium×10 + metaglass×15；health 未覆写 ⇒ 40×(2×2)=160。
 *  - LiquidRouter 一族（liquid-router 1×1 / liquid-container 2×2 / liquid-tank 3×3）同为一个引擎类，
 *    只能按内容 json 区分贴图前缀 ⇒ BlockSpriteGroups.vanillaBaseFor 依 research / size 选族，
 *    否则 2×2 的储液器会拉来 1×1 的液体路由器贴图（同理 LiquidBridge 两族的坑）。
 *  - category 必须是 liquid。
 */
public class LiquidContainerTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "储液器 Liquid Container";
   }

   @Override
   public String fileName() {
      return "liquid-container.json";
   }

   @Override
   public String vanillaRegion() {
      return "liquid-container";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"newtest.LumTank\",\n  \"name\": \"储液器\",\n  \"size\": 2,\n"
         + "  \"liquidCapacity\": 700,\n"
         + "  \"solid\": true,\n  \"floating\": true,\n"
         + "  \"canOverdrive\": false,\n  \"noUpdateDisabled\": true,\n"
         + "  \"update\": true,\n  \"rotate\": false,\n"
         + "  \"health\": 160,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"titanium\", \"amount\": 10 },\n"
         + "    { \"item\": \"metaglass\", \"amount\": 15 }\n"
         + "  ],\n  \"category\": \"liquid\",\n  \"research\": \"liquid-container\"\n}\n";
   }
}
