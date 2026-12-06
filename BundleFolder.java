package newtest;

public class BundleFolder extends ModFolder {
   @Override
   public String name() {
      return "本地化 bundles";
   }

   @Override
   public String subDir() {
      return "bundles";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{new BundleTemplate()};
   }
}
