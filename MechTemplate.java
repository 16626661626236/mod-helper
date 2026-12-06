package newtest;

public class MechTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "地面单位 Mech(走地)";
   }

   @Override
   public String fileName() {
      return "mech.json";
   }

   // 11/14 模板贴图：新建单位直接用原版尖刀(dagger)的身体图，不再落白框
   @Override
   public String vanillaRegion() {
      return "dagger";
   }

   // 机甲走路动画画的是 <name>-leg（UnitType.drawMech 实证），所以腿图要一起生成
   @Override
   public String[] vanillaSubParts() {
      return new String[]{"-leg", "dagger-leg"};
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"mech\",\n  \"name\": \"地面单位\",\n  \"speed\": 1.5,\n  \"drag\": 0.4,\n  \"accel\": 0.5,\n  \"rotateSpeed\": 2.0,\n  \"baseRotateSpeed\": 2.0,\n  \"health\": 100,\n  \"armor\": 0,\n  \"hitSize\": 6,\n  \"range\": 0,\n  \"mineSpeed\": 1.0,\n  \"mineTier\": 1,\n  \"buildSpeed\": 1.0,\n  \"itemCapacity\": 20,\n  \"flying\": false,\n  \"createWreck\": false,\n  \"targetAir\": false,\n  \"targetGround\": true,\n  \"faceTarget\": true,\n  \"canBoost\": false,\n  \"engineOffset\": 5.0,\n  \"engineSize\": 3.0,\n  \"engines\": [\n    {\"x\": -12, \"y\": -5, \"radius\": 2},\n    {\"x\": -12, \"y\": 5, \"radius\": 2}\n  ],\n  \"weapons\": [\n    {\n      \"name\": \"gun\",\n      \"reload\": 8,\n      \"rotateSpeed\": 5,\n      \"inaccuracy\": 0,\n      \"recoil\": 1,\n      \"shootSound\": \"shoot\",\n      \"mirror\": false,\n      \"bullet\": {\n        \"type\": \"BasicBulletType\",\n        \"damage\": 5,\n        \"speed\": 4,\n        \"lifetime\": 50,\n        \"width\": 5,\n        \"height\": 7,\n        \"hitEffect\": \"hitBulletSmall\"\n      }\n    }\n  ],\n  \"research\": \"dagger\"\n}\n";
   }
}
