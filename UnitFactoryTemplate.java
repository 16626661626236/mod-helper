package newtest;

public class UnitFactoryTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "单位制造厂 UnitFactory";
   }

   @Override
   public String fileName() {
      return "unitfactory.json";
   }


   @Override
   public String vanillaRegion() {
      return "ground-factory";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      // type 用动画类 newtest.AnimUnitFactory（extends UnitFactory）：继承造单位逻辑，
      // 但面板不再画那排「出厂单位的命令」图标 —— 单位制造厂只有制造功能。
      return "{\n  \"type\": \"newtest.AnimUnitFactory\",\n  \"name\": \"单位制造厂\",\n  \"size\": 3,\n  \"health\": 320,\n  \"hasPower\": true,\n  \"hasItems\": true,\n  \"plans\": [\n    { \"unit\": \"dagger\", \"time\": 400, \"requirements\": [ { \"item\": \"copper\", \"amount\": 12 } ] }\n  ],\n  \"consumes\": {\n    \"power\": 2.0\n  },\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 100 },\n    { \"item\": \"lead\", \"amount\": 50 }\n  ],\n  \"category\": \"units\",\n  \"research\": \"ground-factory\"\n}\n";
   }
}
