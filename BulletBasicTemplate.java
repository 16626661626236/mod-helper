package newtest;

public class BulletBasicTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "基础弹药 Basic";
   }

   @Override
   public String fileName() {
      return "bullet_basic.json";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"BasicBulletType\",\n  \"damage\": 10,\n  \"speed\": 4,\n  \"lifetime\": 50,\n  \"width\": 5,\n  \"height\": 7,\n  \"hitEffect\": \"hitBulletSmall\"\n}\n";
   }
}
