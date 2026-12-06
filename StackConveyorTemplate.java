package newtest;

public class StackConveyorTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "叠加传送带 StackConveyor";
   }

   @Override
   public String fileName() {
      return "stackconveyor.json";
   }


   @Override
   public String vanillaRegion() {
      return "surge-conveyor";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"StackConveyor\",\n  \"name\": \"叠加传送带\",\n  \"size\": 1,\n  \"speed\": 0.06,\n  \"glowColor\": \"cccccc\",\n  \"glowAlpha\": 0.25,\n  \"baseEfficiency\": 0.85,\n  \"recharge\": 0.05,\n  \"outputRouter\": true,\n  \"health\": 90,\n  \"hasItems\": true,\n  \"update\": true,\n  \"rotate\": true,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 3 },\n    { \"item\": \"lead\", \"amount\": 3 }\n  ],\n  \"category\": \"distribution\",\n  \"research\": \"conveyor\"\n}\n";
   }
}
