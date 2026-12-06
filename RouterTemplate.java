package newtest;

public class RouterTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "路由器 Router";
   }

   @Override
   public String fileName() {
      return "router.json";
   }


   @Override
   public String vanillaRegion() {
      return "router";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }
   @Override
   public String sampleJson() {
      // 11/12：Router.speed 是「物品在路由器内停留多少帧后转发」的运输速度（CFR 实证
      // RouterBuild.updateTile(): time += 1/speed*delta; time>=1 才把物品交给下一个方块）。
      // 引擎默认 8（原版 router 未覆写），旧模板 0.05 会让 time 一帧就到 1（等于瞬间转发），
      // 与「速度」语义完全相反，故改回 8。
      return "{\n  \"type\": \"Router\",\n  \"name\": \"路由器\",\n  \"size\": 1,\n  \"speed\": 8,\n  \"health\": 40,\n  \"hasItems\": true,\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 3 }\n  ],\n  \"category\": \"distribution\",\n  \"research\": \"router\"\n}\n";
   }
}
