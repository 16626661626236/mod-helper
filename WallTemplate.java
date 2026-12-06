package newtest;

public class WallTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "防御墙 Wall";
   }

   @Override
   public String fileName() {
      return "wall.json";
   }


   @Override
   public String vanillaRegion() {
      return "copper-wall";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"Wall\",\n  \"name\": \"墙\",\n  \"size\": 1,\n  \"health\": 100,\n  \"armor\": 4,\n  \"buildCostMultiplier\": 1.0,\n  \"conductivePower\": false,\n  \"absorbLasers\": false,\n  \"insulated\": false,\n  \"canOverdrive\": true,\n  \"destructible\": true,\n  \"breakable\": true,\n  \"rebuildable\": true,\n  \"solid\": true,\n  \"update\": false,\n  \"targetable\": true,\n  \"hasShadow\": true,\n  \"fillsTile\": false,\n  \"placeableLiquid\": true,\n  \"destroyEffect\": \"pulverize\",\n  \"variants\": 0,\n  \"lightningChance\": 0.0,\n  \"lightningDamage\": 0.0,\n  \"lightningLength\": 0,\n  \"chanceDeflect\": 0.0,\n  \"flashHit\": false,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 5 }\n  ],\n  \"category\": \"defense\",\n  \"research\": \"copper-wall\"\n}\n";
   }
}
