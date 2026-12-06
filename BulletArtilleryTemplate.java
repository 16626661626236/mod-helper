package newtest;

public class BulletArtilleryTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "炮弹弹药 Artillery";
   }

   @Override
   public String fileName() {
      return "bullet_artillery.json";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"ArtilleryBulletType\",\n  \"damage\": 15,\n  \"speed\": 3,\n  \"lifetime\": 60,\n  \"width\": 8,\n  \"height\": 8,\n  \"hitEffect\": \"explosion\"\n}\n";
   }
}
