package newtest;

public class FlyingTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "飞行单位 Flying";
   }

   @Override
   public String fileName() {
      return "flying.json";
   }

   // 11/14 模板贴图：原版星辉(flare，飞行一级)。飞行单位只有一张身体图，没有腿/关节槽位
   @Override
   public String vanillaRegion() {
      return "flare";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"flying\",\n  \"name\": \"飞行单位\",\n  \"speed\": 2.0,\n  \"drag\": 0.1,\n  \"accel\": 0.2,\n  \"rotateSpeed\": 3.0,\n  \"health\": 200,\n  \"armor\": 1,\n  \"hitSize\": 8,\n  \"flying\": true,\n  \"createWreck\": false,\n  \"canDrown\": false,\n  \"engineSize\": 0.0,\n  \"weapons\": [],\n  \"engineOffset\": 8.0\n}\n";
   }
}
