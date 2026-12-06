package newtest;

public class PropTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "自然地板 Prop";
   }

   @Override
   public String fileName() {
      return "prop.json";
   }


   /**
    * 原版松树 pine（实测 48×48，图集里没有 pine1/2/3 编号变体）：装饰类保持原尺寸不缩放，
    * 引擎按 variants 找 &lt;名字&gt;1..3 时族内没有编号图，生成器会退回同一张 pine（三张同图，可各自再编辑）。
    */
   @Override
   public String vanillaRegion() {
      return "pine";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   /** 新建即生成 &lt;名字&gt;1..3 变体 + 图标（Prop 必须有 &lt;名字&gt;1..N 才会被绘制）。 */
   @Override
   public boolean autoGenerateVariantTex() {
      return true;
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"Prop\",\n  \"name\": \"示例自然地板\",\n  \"variants\": 3,\n  \"layer\": 1.0,\n  \"solid\": true,\n  \"hasShadow\": true,\n  \"targetable\": false,\n  \"breakable\": true,\n  \"destructible\": true,\n  \"health\": 50,\n  \"size\": 1,\n  \"itemDrop\": \"sand\"\n}\n";
   }
}
