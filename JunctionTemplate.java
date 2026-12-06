package newtest;

public class JunctionTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "交叉器 Junction";
   }

   @Override
   public String fileName() {
      return "junction.json";
   }


   @Override
   public String vanillaRegion() {
      return "junction";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"Junction\",\n  \"name\": \"交叉器\",\n  \"size\": 1,\n  \"speed\": 13.0,\n  \"capacity\": 4,\n  \"displayedSpeed\": 10,\n  \"health\": 40,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 2 },\n    { \"item\": \"lead\", \"amount\": 2 }\n  ],\n  \"category\": \"distribution\",\n  \"research\": \"junction\"\n}\n";
   }
}
