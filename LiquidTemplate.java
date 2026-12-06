package newtest;

import mindustry.content.Liquids;
import mindustry.type.Liquid;

public class LiquidTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "液体 Liquid";
   }

   @Override
   public String fileName() {
      return "liquid.json";
   }

   // 液体写到 content/liquids 才能被游戏当液体加载
   @Override
   public String outSubDir() {
      return "content/liquids";
   }

   // 液体只用颜色，不需要贴图
   @Override
   public boolean needsTexture() {
      return false;
   }

   // 以原版"水"为模板默认生成（gas=false）
   @Override
   public String sampleJson() {
      return liquidJson(Liquids.water, false);
   }

   // 液体/气体共用：以某个原版 Liquid 为模板，gas 决定是否是气体。
   // 气体沿用液体的通用物理字段（温度/比热容/可燃/爆炸/接触效果），但不带液体专属的
   // viscosity(粘度) 与 coolant(冷却剂)——这两项对气体无意义，属于"液体模板参数"。
   static String liquidJson(Liquid src, boolean gas) {
      try {
         return "{\n"
            + "  \"type\": \"newtest.LumLiquid\",\n"
            + "  \"name\": \"" + (gas ? "气体" : "液体") + "\",\n"
            + "  \"color\": \"" + hex(src.color) + "\",\n"
            + "  \"lightColor\": \"" + hex(src.lightColor) + "\",\n"
            + "  \"temperature\": " + fmt(src.temperature) + ",\n"
            + "  \"heatCapacity\": " + fmt(src.heatCapacity) + ",\n"
            + "  \"flammability\": " + fmt(src.flammability) + ",\n"
            + "  \"explosiveness\": " + fmt(src.explosiveness) + ",\n"
            + (gas ? "" : "  \"viscosity\": " + fmt(src.viscosity) + ",\n")
            + "  \"gas\": " + gas + ",\n"
            + (gas ? "" : "  \"coolant\": " + src.coolant + ",\n")
            + "  \"lightMul\": 0.5,\n  \"lightChroma\": 1,\n  \"lightAlpha\": 0.5,\n  \"lightStart\": 0,\n  \"lightSpeed\": 0,\n  \"lightAccel\": 0,\n"
            + "  \"effect\": \"none\"\n"
            + "}\n";
      } catch (Throwable t) {
         return "{\n  \"type\": \"newtest.LumLiquid\",\n  \"name\": \"" + (gas ? "气体" : "液体") + "\",\n  \"color\": \"ff0000\",\n  \"lightColor\": \"ff0000\",\n  \"temperature\": 0.5,\n  \"heatCapacity\": 0.5,\n  \"flammability\": 0.0,\n  \"explosiveness\": 0.0,\n"
            + (gas ? "" : "  \"viscosity\": 0.5,\n")
            + "  \"gas\": " + gas + ",\n"
            + (gas ? "" : "  \"coolant\": true,\n")
            + "  \"lightMul\": 0.5,\n  \"lightChroma\": 1,\n  \"lightAlpha\": 0.5,\n  \"lightStart\": 0,\n  \"lightSpeed\": 0,\n  \"lightAccel\": 0,\n"
            + "  \"effect\": \"none\"\n}\n";
      }
   }
}
