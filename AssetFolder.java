package newtest;

public abstract class AssetFolder extends ModFolder {
   public abstract String usage();

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return this.usage() + "\n将文件直接放在此文件夹即可。\n";
   }
}
