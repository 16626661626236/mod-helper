package newtest;

public class UnloaderTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "装卸器 Unloader";
   }

   @Override
   public String fileName() {
      return "unloader.json";
   }


   @Override
   public String vanillaRegion() {
      return "unloader";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"Unloader\",\n  \"name\": \"装卸器\",\n  \"size\": 1,\n  \"speed\": 1.0,\n  \"health\": 60,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 25 },\n    { \"item\": \"lead\", \"amount\": 25 }\n  ],\n  \"category\": \"distribution\",\n  \"research\": \"unloader\"\n}\n";
   }
}
