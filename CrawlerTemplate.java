package newtest;

public class CrawlerTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "爬行者 Crawler(无腿)";
   }

   @Override
   public String fileName() {
      return "crawler.json";
   }

   // 11/14 模板贴图：原版爬虫(crawler)。爬行类只有一张身体图，没有腿/关节槽位
   @Override
   public String vanillaRegion() {
      return "crawler";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"crawl\",\n  \"name\": \"爬行者\",\n  \"speed\": 1.8,\n  \"accel\": 0.5,\n  \"drag\": 0.1,\n  \"rotateSpeed\": 3.0,\n  \"baseRotateSpeed\": 3.0,\n  \"health\": 120,\n  \"armor\": 1,\n  \"hitSize\": 6,\n  \"flying\": false,\n  \"targetAir\": false,\n  \"targetGround\": true,\n  \"faceTarget\": true,\n  \"treadFrames\": 0,\n  \"engineOffset\": 4.0,\n  \"engineSize\": 2.0,\n  \"engines\": [\n    {\"x\": -12, \"y\": 0, \"radius\": 2}\n  ],\n  \"research\": \"crawler\",\n  \"weapons\": [\n    {\n      \"name\": \"crawlerGun\",\n      \"reload\": 10,\n      \"x\": 3,\n      \"y\": 0,\n      \"mirror\": false,\n      \"bullet\": {\n        \"type\": \"LaserBulletType\",\n        \"damage\": 8,\n        \"lifetime\": 20,\n        \"hitEffect\": \"hitLaser\"\n      }\n    }\n  ]\n}\n";
   }
}
