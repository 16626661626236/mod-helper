package newtest;

public class NavalTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "海军单位 Naval";
   }

   @Override
   public String fileName() {
      return "naval.json";
   }

   // 11/14 模板贴图：原版飞鲨(minke，海军一级)。海军单位只有一张身体图，没有腿/关节槽位
   @Override
   public String vanillaRegion() {
      return "minke";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"naval\",\n  \"name\": \"海军单位\",\n  \"speed\": 1.8,\n  \"drag\": 0.2,\n  \"accel\": 0.3,\n  \"rotateSpeed\": 1.5,\n  \"health\": 250,\n  \"armor\": 2,\n  \"hitSize\": 8,\n  \"range\": 0,\n  \"mineSpeed\": 0,\n  \"mineTier\": 0,\n  \"buildSpeed\": 0,\n  \"itemCapacity\": 40,\n  \"flying\": false,\n  \"targetAir\": true,\n  \"targetGround\": true,\n  \"faceTarget\": true,\n  \"naval\": true,\n  \"createWreck\": false,\n  \"engines\": [\n    {\"x\": -18, \"y\": 0, \"radius\": 3}\n  ],\n  \"weapons\": [\n    {\n      \"name\": \"turret\",\n      \"reload\": 10,\n      \"rotateSpeed\": 3,\n      \"inaccuracy\": 2,\n      \"recoil\": 2,\n      \"shootSound\": \"shootArtillery\",\n      \"mirror\": false,\n      \"bullet\": {\n        \"type\": \"ArtilleryBulletType\",\n        \"damage\": 15,\n        \"speed\": 3,\n        \"lifetime\": 80,\n        \"width\": 8,\n        \"height\": 10,\n        \"hitEffect\": \"explosion\"\n      }\n    }\n  ],\n  \"research\": \"corvus\"\n}\n";
   }
}
