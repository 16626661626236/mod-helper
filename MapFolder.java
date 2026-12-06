package newtest;

public class MapFolder extends AssetFolder {
   @Override
   public String name() {
      return "地图 maps";
   }

   @Override
   public String subDir() {
      return "maps";
   }

   @Override
   public String usage() {
      return "存放自定义地图(.msav 文件)。";
   }

   @Override
   public String importLabel() {
      return "导入地图(游戏存储)";
   }
}
