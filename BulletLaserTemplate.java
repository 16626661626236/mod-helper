package newtest;

public class BulletLaserTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "激光弹药 Laser";
   }

   @Override
   public String fileName() {
      return "bullet_laser.json";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"LaserBulletType\",\n  \"damage\": 8,\n  \"lifetime\": 20,\n  \"hitEffect\": \"hitLaser\",\n  \"length\": 140,\n  \"width\": 5,\n  \"colors\": [\"ff4444\", \"ff6666\", \"ff8888\"]\n}\n";
   }
}
