package newtest;

public class LiquidFolder extends ModFolder {
   @Override
   public String name() {
      return "液体 content/liquids";
   }

   @Override
   public String subDir() {
      return "content/liquids";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return "{\n  \"type\": \"liquid\",\n  \"name\": \"示例液体\",\n  \"color\": \"ff0000\",\n  \"heatCapacity\": 0.5\n}\n";
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{new LiquidTemplate()};
   }
}
