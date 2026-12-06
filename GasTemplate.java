package newtest;

import mindustry.content.Liquids;

public class GasTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "气体 Gas";
   }

   @Override
   public String fileName() {
      return "gas.json";
   }

   // 气体本质也是液体（Mindustry 里 gas=true 的 Liquid），写到 content/liquids
   @Override
   public String outSubDir() {
      return "content/liquids";
   }

   // 气体只用颜色，不需要贴图
   @Override
   public boolean needsTexture() {
      return false;
   }

   // 以原版"氢气"为模板默认生成（gas=true）
   @Override
   public String sampleJson() {
      return LiquidTemplate.liquidJson(Liquids.hydrogen, true);
   }
}
