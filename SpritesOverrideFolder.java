package newtest;

public class SpritesOverrideFolder extends AssetFolder {
   @Override
   public String name() {
      return "覆盖贴图 sprites-override";
   }

   @Override
   public String subDir() {
      return "sprites-override";
   }

   @Override
   public String usage() {
      return "把与原版同名的 png 放在这里，即可覆盖原版贴图。";
   }

   @Override
   public String importLabel() {
      return "导入图片";
   }
}
