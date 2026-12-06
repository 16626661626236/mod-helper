package newtest;

public class LegsTemplate extends ContentTemplate {
   // 11/23 模板英文名：Legs → Spider（引擎类型串仍是 "legs"，只是给人看的英文标签）
   @Override
   public String name() {
      return "蜘蛛单位 Spider(多腿)";
   }

   @Override
   public String fileName() {
      return "legs.json";
   }

   // 11/14 模板贴图：原版血蛭(spiroct，6 条腿，与模板 legCount=6 对得上)
   @Override
   public String vanillaRegion() {
      return "spiroct";
   }

   /**
    * 蜘蛛的腿在引擎里是【分贴图】，不是一张图：UnitType.load 分别取
    * <name>-leg（腿主段）/ <name>-leg-base（细腿段，缺了回退 -leg）/ <name>-foot（脚）
    * / <name>-joint（膝关节）/ <name>-joint-base（关节底座）。血蛭这套图齐全（leg/leg-base/foot/joint），
    * 缺任何一张对应部件直接不画 —— 这就是"只留一个贴图空位"时腿脚缺失的原因。
    */
   @Override
   public String[] vanillaSubParts() {
      return new String[]{
         "-leg", "spiroct-leg",
         "-leg-base", "spiroct-leg-base",
         "-foot", "spiroct-foot",
         "-joint", "spiroct-joint"
      };
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"legs\",\n  \"name\": \"蜘蛛单位\",\n  \"speed\": 1.4,\n  \"drag\": 0.2,\n  \"accel\": 0.4,\n  \"rotateSpeed\": 3.0,\n  \"baseRotateSpeed\": 3.0,\n  \"health\": 80,\n  \"armor\": 0,\n  \"hitSize\": 6,\n  \"range\": 0,\n  \"mineSpeed\": 1.0,\n  \"mineTier\": 1,\n  \"buildSpeed\": 1.0,\n  \"itemCapacity\": 20,\n  \"flying\": false,\n  \"createWreck\": false,\n  \"targetAir\": false,\n  \"targetGround\": true,\n  \"faceTarget\": true,\n  \"legCount\": 6,\n  \"legLength\": 3.0,\n  \"legMinLength\": 0.5,\n  \"legMaxLength\": 3.0,\n  \"legMoveSpace\": 1.2,\n  \"legSpeed\": 1.0,\n  \"legGroupSize\": 1,\n  \"legPairOffset\": 0.0,\n  \"stepShake\": 0.5,\n  \"allowLegStep\": true,\n  \"legContinuousMove\": false,\n  \"engineOffset\": 5.0,\n  \"engineSize\": 2.5,\n  \"engines\": [\n    {\"x\": -14, \"y\": -6, \"radius\": 2},\n    {\"x\": -14, \"y\": 6, \"radius\": 2}\n  ],\n  \"weapons\": [\n    {\n      \"name\": \"gun\",\n      \"reload\": 8,\n      \"rotateSpeed\": 5,\n      \"inaccuracy\": 0,\n      \"recoil\": 1,\n      \"shootSound\": \"shoot\",\n      \"mirror\": false,\n      \"bullet\": {\n        \"type\": \"BasicBulletType\",\n        \"damage\": 5,\n        \"speed\": 4,\n        \"lifetime\": 50,\n        \"width\": 5,\n        \"height\": 7,\n        \"hitEffect\": \"hitBulletSmall\"\n      }\n    }\n  ],\n  \"research\": \"crawler\"\n}\n";
   }
}
