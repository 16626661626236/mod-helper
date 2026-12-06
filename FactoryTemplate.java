package newtest;

/**
 * 11/13 经济系列（用户要求）：工厂 = 产物品 + 发电，用来替代已删除的「发电厂」模板。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar 实证，非推测）：
 *  - 纯 json 的 GenericCrafter 不可能发电：GenericCrafter 没有 powerProduction 字段，
 *    而 ContentParser.ignoreUnknownFields=true ⇒ json 写 powerProduction 只会告警并【静默无效】；
 *    发电量真正的出口是 Building.getPowerProduction()，只有 PowerGenerator 系的建筑体才覆写它。
 *  - 因此 type 换成工具自带的 newtest.CraftGenerator（extends GenericCrafter，
 *    只多一个 powerProduction 字段 + 一个覆写 getPowerProduction() 的建筑体），
 *    GenericCrafter 的原版能力（craftTime / outputItems / consumes / 特效 / 效率）全部保留。
 *  - 打包时 ModMaker 会把 newtest/CraftGenerator 的 class 一起打进生成的模组 jar（同 AnimWall 机制）。
 *
 * 默认值对齐被删除的原版「发电机」模板：powerProduction=1.0（发电厂原本就是 1.0）。
 *  - 只当发电机：把 consumes.power 去掉、outputItems 留空；
 *  - 只当工厂：把 powerProduction 设 0（= 与原版 GenericCrafter 完全一致）。
 */
public class FactoryTemplate extends ContentTemplate {
   @Override
   public String name() {
      // 11/13 用户要求：删掉按钮下方的灰色字介绍（"产物品+发电 GenericCrafter/CraftGenerator(渲染器+工作/完成特效)"
      // 在 200×50 按钮里会折成 4 行、压到下面的按钮上）→ 只留 中文名 + 英文名，与其他按钮一致。
      return "工厂 Factory";
   }

   @Override
   public String fileName() {
      return "factory.json";
   }


   @Override
   public String vanillaRegion() {
      return "silicon-smelter";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  // 工作特效=updateEffect（工作时持续出现）；完成特效=craftEffect（每次出产品瞬间）。\n"
         + "  // 特效名想换就换（如 \"smeltsmoke\"/\"smoke\"/\"fire\"），不想要就填 \"none\"。\n"
         + "  // 本方块 = GenericCrafter + 发电（type 用工具自带的 newtest.CraftGenerator）：\n"
         + "  //   outputItems = 产出物品；powerProduction = 发电功率（每游戏秒的电力，0 = 不发电）。\n"
         + "  //   发电量随工厂效率缩放：没原料 / 产物堆满 / 被禁用时工厂停摆 ⇒ 不发电。\n"
         + "  \"type\": \"newtest.CraftGenerator\",\n"
         + "  \"name\": \"工厂\",\n"
         + "  \"size\": 2,\n"
         + "  \"health\": 100,\n"
         + "  \"armor\": 0,\n"
         + "  \"craftTime\": 60,\n"
         + "  \"powerProduction\": 1.0,\n"
         + "  \"hasPower\": true,\n"
         + "  \"craftEffect\": \"smeltsmoke\",\n"
         + "  \"updateEffect\": \"smoke\",\n"
         + "  \"updateEffectChance\": 0.05,\n"
         + "  \"outputItems\": [\n    { \"item\": \"copper\", \"amount\": 2 }\n  ],\n"
         + "  \"drawer\": {\n    \"type\": \"DrawMulti\",\n    \"drawers\": [\n      { \"type\": \"DrawDefault\" },\n      { \"type\": \"DrawFlame\" }\n    ]\n  },\n"
         + "  \"consumes\": {\n    \"items\": [ { \"item\": \"lead\", \"amount\": 1 } ],\n    \"power\": 1.0\n  },\n"
         + "  \"update\": true,\n"
         + "  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 30 },\n    { \"item\": \"lead\", \"amount\": 20 }\n  ],\n"
         + "  \"category\": \"crafting\",\n  \"research\": \"silicon-smelter\"\n}\n";
   }
}
