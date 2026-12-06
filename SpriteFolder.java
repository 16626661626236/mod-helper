package newtest;

public class SpriteFolder extends AssetFolder {
   @Override
   public String name() {
      return "贴图 sprites";
   }

   @Override
   public String subDir() {
      return "sprites";
   }

   @Override
   public String usage() {
      return "存放方块/单位/物品等贴图图片(png)。图片文件名需与对应 mod.json 中的 name 一致。";
   }

   @Override
   public String importLabel() {
      return "导入图片";
   }
}
