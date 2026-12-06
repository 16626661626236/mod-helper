package newtest;

public class CoreTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "核心方块 CoreBlock";
   }

   @Override
   public String fileName() {
      return "core.json";
   }


   @Override
   public String vanillaRegion() {
      return "core-shard";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      // 11/19：不再写 isFirstTier —— 它只是原版「首个核心(出生点)」的内部标记，容易被误读成核心等级/层级限制；
      // 核心的层级与占地由 size 决定，模板按普通核心生成。
      // type 用本 Mod 核心标签类 ModCoreBlock：它重写了 canPlaceOn / canReplace / bounds，
      // 覆盖判定不再受占地大小与目标方块类型限制（同尺寸、升级、降级、盖传送带/工厂/炮塔都放行），
      // 其余原版规则（地面、水位、暗度、队伍、材料、单位重叠、放置上限）保持原样。
      // 11/19：默认单位改为初代阿尔法 alpha —— 与原版首个核心 core-shard 的 unitType 一致。
      return "{\n  \"type\": \"newtest.ModCoreBlock\",\n  \"name\": \"核心\",\n  \"size\": 3,\n  \"health\": 5000,\n  \"itemCapacity\": 4000,\n  \"unitType\": \"alpha\",\n  \"allowSpawn\": true,\n  \"thrusterLength\": 1.4,\n  \"requiresCoreZone\": false,\n  \"incinerateNonBuildable\": true,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 1000 }\n  ],\n  \"category\": \"effect\",\n  \"research\": \"core-shard\"\n}\n";
   }
}
