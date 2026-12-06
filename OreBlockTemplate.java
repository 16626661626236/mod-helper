package newtest;

public class OreBlockTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "矿物 OreBlock";
   }

   @Override
   public String fileName() {
      return "ore.json";
   }


   /**
    * 11/8：原来这里是 "copper-wall"（一整块不透明的墙贴图）——矿物被当成实体方块画，
    * 既不透地面、也看不出「覆盖地面」的效果。矿物的正确样子是原版 ore-copper 那种
    * 透明底矿脉图（32×32，只有几颗矿粒），所以示例图改用 ore-copper1。
    */
   @Override
   public String vanillaRegion() {
      return "ore-copper1";
   }

   // 矿物是 OverlayFloor 子类，drawBase 走 FloorRenderer 的地板缓存 ⇒ 贴图必须在 environment 页；
   // 原版 ore-copper1 在 environment 页（sprites4.png）也有一份，正是这个原因。
   @Override
   public String spriteSubDir() {
      return "blocks/environment";
   }

   /** 矿物三变体（&lt;name&gt;1/2/3）一起生成，避免引擎按 variants 找到缺图回退 error 贴图。 */
   @Override
   public boolean autoGenerateOreParts() {
      return true;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  // 矿物 = 覆盖在地面上的矿脉（原版 ore-copper 那种），不是实体方块：\n"
         + "  //   · 类型 OreBlock 继承 OverlayFloor ⇒ 画在地面之上、建筑之下（建筑会盖住它）。\n"
         + "  //   · 贴图必须是【透明底矿脉图】，文件名 <名字>1 / <名字>2 / <名字>3 三张变体（引擎随机取一张）。\n"
         + "  //   · itemDrop = 开采后得到的物品；该物品的 hardness 就是「矿物等级」，\n"
         + "  //     引擎判定：Drill 只能挖 itemDrop.hardness <= Drill.tier 的矿（见 Drill.java:185）。\n"
         + "  \"type\": \"OreBlock\",\n"
         + "  \"name\": \"示例矿物\",\n"
         + "  \"variants\": 3,\n"
         + "  \"itemDrop\": \"copper\",\n"
         + "  \"oreDefault\": false,\n"
         + "  \"oreScale\": 24.0,\n"
         + "  \"oreThreshold\": 0.828,\n"
         + "  \"useColor\": true,\n"
         + "  \"blendGroup\": \"stone\",\n"
         + "  \"wallOre\": false,\n"
         + "  \"playerUnmineable\": false\n"
         + "}\n";
   }
}
