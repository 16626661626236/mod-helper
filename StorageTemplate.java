package newtest;

public class StorageTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "仓库 StorageBlock";
   }

   @Override
   public String fileName() {
      return "storage.json";
   }


   @Override
   public String vanillaRegion() {
      return "container";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"StorageBlock\",\n  \"name\": \"仓库\",\n  \"size\": 2,\n  \"health\": 100,\n  \"armor\": 0,\n  \"itemCapacity\": 100,\n  \"coreMerge\": false,\n  \"hasItems\": true,\n  \"solid\": true,\n  \"update\": false,\n  \"destructible\": true,\n  \"canOverdrive\": true,\n  \"variants\": 0,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 20 }\n  ],\n  \"category\": \"distribution\",\n  \"research\": \"container\"\n}\n";
   }
}
