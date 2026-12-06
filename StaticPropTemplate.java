package newtest;

public class StaticPropTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "装饰巨石 StaticProp";
   }

   @Override
   public String fileName() {
      return "staticprop.json";
   }


   /** 原版巨石第一张 boulder1（图集里没有无编号的 boulder；实测 boulder1/2 为 46×46，装饰类保持原尺寸不缩放）。 */
   @Override
   public String vanillaRegion() {
      return "boulder1";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   /** 新建即生成两张变体 &lt;名字&gt;1..2 + 图标（原版 boulder1/2 正好两张）。 */
   @Override
   public boolean autoGenerateVariantTex() {
      return true;
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"StaticProp\",\n  \"name\": \"装饰巨石\",\n  \"variants\": 2,\n  \"size\": 1,\n  \"layer\": 1.0,\n  \"solid\": true,\n  \"hasShadow\": true,\n  \"breakable\": true,\n  \"destructible\": true,\n  \"targetable\": false,\n  \"health\": 40,\n  \"update\": false,\n  \"breakEffect\": \"breakProp\",\n  \"placeableOn\": false,\n  \"placeableLiquid\": true,\n  \"playerUnmineable\": true\n}\n";
   }
}
