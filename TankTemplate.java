package newtest;

public class TankTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "坦克单位 Tank";
   }

   @Override
   public String fileName() {
      return "tank.json";
   }

   /**
    * 11/14 模板贴图：原版围护(stell)的身体图。
    * 履带 <name>-treads / <name>-treads{r}-{i} 是原版按 treadFrames×treadRects 切好的帧，
    * 帧数和本模板不同（围护 18 帧、模板写 5 帧），硬拷会帧错位，所以这里只给身体图。
    */
   @Override
   public String vanillaRegion() {
      return "stell";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"tank\",\n  \"name\": \"坦克单位\",\n  \"speed\": 0.9,\n  \"drag\": 0.15,\n  \"accel\": 0.2,\n  \"rotateSpeed\": 1.6,\n  \"baseRotateSpeed\": 1.6,\n  \"health\": 700,\n  \"armor\": 6,\n  \"hitSize\": 11,\n  \"range\": 0,\n  \"itemCapacity\": 60,\n  \"flying\": false,\n  \"targetAir\": true,\n  \"targetGround\": true,\n  \"faceTarget\": true,\n  \"treadFrames\": 5,\n  \"treadPullOffset\": 2,\n  \"treadRects\": [\n    {\"x\": -18, \"y\": -8, \"width\": 34, \"height\": 8},\n    {\"x\": -18, \"y\": 8, \"width\": 34, \"height\": 8}\n  ],\n  \"engineOffset\": 8.0,\n  \"engineSize\": 3.5,\n  \"engines\": [\n    {\"x\": -20, \"y\": -6, \"radius\": 3},\n    {\"x\": -20, \"y\": 6, \"radius\": 3}\n  ],\n  \"weapons\": [\n    {\n      \"name\": \"tankCannon\",\n      \"reload\": 40,\n      \"rotateSpeed\": 2.5,\n      \"inaccuracy\": 0,\n      \"recoil\": 3,\n      \"shootSound\": \"shootArtillery\",\n      \"mirror\": false,\n      \"x\": 8,\n      \"y\": 0,\n      \"shootX\": 12,\n      \"shootY\": 0,\n      \"bullet\": {\n        \"type\": \"ArtilleryBulletType\",\n        \"damage\": 60,\n        \"speed\": 5,\n        \"lifetime\": 80,\n        \"width\": 12,\n        \"height\": 14,\n        \"splashDamage\": 40,\n        \"splashDamageRadius\": 24,\n        \"hitEffect\": \"explosion\"\n      }\n    }\n  ],\n  \"research\": \"stell\"\n}\n";
   }
}
