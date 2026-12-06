package newtest;

public class SchematicFolder extends AssetFolder {
   @Override
   public String name() {
      return "蓝图 schematics";
   }

   @Override
   public String subDir() {
      return "schematics";
   }

   @Override
   public String usage() {
      return "存放蓝图文件。";
   }

   @Override
   public String importLabel() {
      return "导入蓝图(游戏存储)";
   }
}
