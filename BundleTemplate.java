package newtest;

public class BundleTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "本地化 bundle.properties";
   }

   @Override
   public String fileName() {
      return "bundle.properties";
   }

   @Override
   public String sampleJson() {
      return "mod.display-name = myMod\nmod.description = 我的自定义mod\nblock.示例方块.name = 示例方块\n";
   }
}
