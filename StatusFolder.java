package newtest;

public class StatusFolder extends ModFolder {
   @Override
   public String name() {
      return "状态 content/status";
   }

   @Override
   public String subDir() {
      return "content/status";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return new StatusTemplate().sampleJson();
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{new StatusTemplate()};
   }
}
