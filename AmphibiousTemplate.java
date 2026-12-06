package newtest;

public class AmphibiousTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "陆空单位 Amphibious";
   }

   @Override
   public String fileName() {
      return "amphibious.json";
   }

   // 11/14 模板贴图：原版战锤(mace，机甲类二级)，带同族腿图（机甲走路画 <name>-leg）
   @Override
   public String vanillaRegion() {
      return "mace";
   }

   @Override
   public String[] vanillaSubParts() {
      return new String[]{"-leg", "mace-leg"};
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"mech\",\n  \"name\": \"两栖单位\",\n  \"speed\": 2.0,\n  \"drag\": 0.3,\n  \"accel\": 0.4,\n  \"rotateSpeed\": 2.5,\n  \"baseRotateSpeed\": 2.5,\n  \"health\": 150,\n  \"armor\": 1,\n  \"hitSize\": 7,\n  \"range\": 0,\n  \"mineSpeed\": 1.0,\n  \"mineTier\": 1,\n  \"buildSpeed\": 1.0,\n  \"itemCapacity\": 25,\n  \"flying\": true,\n  \"lowAltitude\": true,\n  \"createWreck\": false,\n  \"targetAir\": false,\n  \"targetGround\": true,\n  \"faceTarget\": true,\n  \"canHeal\": true,\n  \"healColor\": \"98ffa9\",\n  \"healFlash\": true,\n  \"mineFloor\": true,\n  \"engineOffset\": 5.0,\n  \"engineSize\": 2.5,\n  \"engineColorInner\": \"ffffff\",\n  \"useEngineElevation\": true,\n  \"engines\": [\n    {\"x\": -12, \"y\": 0, \"radius\": 2},\n    {\"x\": -12, \"y\": 0, \"radius\": 2}\n  ],\n  \"weapons\": [\n    {\n      \"name\": \"healGun\",\n      \"reload\": 20,\n      \"rotateSpeed\": 5,\n      \"inaccuracy\": 0,\n      \"recoil\": 0,\n      \"shootSound\": \"beamHeal\",\n      \"mirror\": false,\n      \"bullet\": {\n        \"type\": \"LaserBulletType\",\n        \"damage\": 0,\n        \"healPercent\": 8,\n        \"speed\": 8,\n        \"lifetime\": 30,\n        \"hitEffect\": \"hitLaser\"\n      }\n    }\n  ],\n  \"research\": \"mender\"\n}\n";
   }
}
