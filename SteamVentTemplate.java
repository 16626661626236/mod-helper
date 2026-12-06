package newtest;

public class SteamVentTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "蒸汽口 SteamVent";
   }

   @Override
   public String fileName() {
      return "steamvent.json";
   }


   /**
    * 原版玄武岩蒸汽口第一张 basalt-vent1（图集里没有无编号的 basalt-vent；实测 basalt-vent1/2 为 96×96，
    * 而本方块是 1 格地面 → 生成时由变体生成器等比缩到 32×32，避免一张图盖住 3×3 格）。
    */
   @Override
   public String vanillaRegion() {
      return "basalt-vent1";
   }

   // SteamVent 是 Floor 子类，绘制同样过 FloorRenderer 的地板缓存，贴图必须进 environment 页
   // （原版 basalt-vent1 就在 environment 页 sprites4.png）；放 sprites/blocks/ 会画成 env-error。
   @Override
   public String spriteSubDir() {
      return "blocks/environment";
   }

   /** variants=0 ⇒ 引擎只认 <名字>.png 一张，生成器写单图（地面类缩到 32×32）。 */
   @Override
   public boolean autoGenerateVariantTex() {
      return true;
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"SteamVent\",\n  \"name\": \"蒸汽口\",\n  \"parent\": \"basalt-vent\",\n  \"effect\": \"ventSteam\",\n  \"effectColor\": \"ffffff\",\n  \"effectSpacing\": 14.0,\n  \"attributes\": { \"heat\": 0.5 },\n  \"variants\": 0,\n  \"blendGroup\": \"stone\",\n  \"speedMultiplier\": 1.0,\n  \"dragMultiplier\": 1.0,\n  \"damageTaken\": 0.0\n}\n";
   }
}
