package newtest;

public class PowerNodeTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "能量节点 PowerNode";
   }

   @Override
   public String fileName() {
      return "powernode.json";
   }


   @Override
   public String vanillaRegion() {
      return "power-node";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"PowerNode\",\n  \"name\": \"能量节点\",\n  \"size\": 1,\n  \"health\": 60,\n  \"maxNodes\": 10,\n  \"laserRange\": 8.0,\n  \"hasPower\": true,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 20 },\n    { \"item\": \"lead\", \"amount\": 10 }\n  ],\n  \"category\": \"power\",\n  \"research\": \"power-node\"\n}\n";
   }
}
