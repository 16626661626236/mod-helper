package newtest;

public class MassDriverTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "质量驱动器 Mass Driver";
   }

   @Override
   public String fileName() {
      return "mass-driver.json";
   }


   @Override
   public String vanillaRegion() {
      return "mass-driver";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"MassDriver\",\n  \"name\": \"质量驱动器\",\n  \"size\": 3,\n  \"itemCapacity\": 40,\n  \"range\": 20,\n  \"rotateSpeed\": 2,\n  \"translation\": 10,\n  \"minDistribute\": 10,\n  \"knockback\": 4,\n  \"reload\": 90,\n  \"bulletSpeed\": 5,\n  \"bulletLifetime\": 6,\n  \"health\": 600,\n  \"buildCostMultiplier\": 1.0,\n  \"hasItems\": true,\n  \"hasPower\": true,\n  \"consumes\": {\n    \"power\": 0.7\n  },\n  \"requirements\": [\n    { \"item\": \"titanium\", \"amount\": 100 },\n    { \"item\": \"lead\", \"amount\": 100 },\n    { \"item\": \"silicon\", \"amount\": 75 },\n    { \"item\": \"thorium\", \"amount\": 50 }\n  ],\n  \"category\": \"distribution\",\n  \"research\": \"mass-driver\"\n}\n";
   }
}
