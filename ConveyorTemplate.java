package newtest;

public class ConveyorTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "传送带 Conveyor";
   }

   @Override
   public String fileName() {
      return "conveyor.json";
   }


   @Override
   public String vanillaRegion() {
      return "conveyor";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"Conveyor\",\n  \"name\": \"传送带\",\n  \"size\": 1,\n  \"speed\": 0.05,\n  \"displayedSpeed\": 5,\n  \"health\": 60,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n  \"displayFlow\": true,\n  \"hasItems\": true,\n  \"update\": true,\n  \"rotate\": true,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 1 }\n  ],\n  \"category\": \"distribution\",\n  \"research\": \"conveyor\"\n}\n";
   }
}
