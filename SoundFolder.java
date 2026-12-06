package newtest;

public class SoundFolder extends AssetFolder {
   @Override
   public String name() {
      return "背景音乐 music";
   }

   @Override
   public String subDir() {
      return "music";
   }

   @Override
   public String usage() {
      return "背景音乐：music/ 目录放 .ogg，游戏自动注册为音乐；可在管理界面绑定到指定地图/行星播放。";
   }

   @Override
   public String importLabel() {
      return "导入背景音乐";
   }
}
