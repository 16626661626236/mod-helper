package newtest;

import arc.files.Fi;
import arc.scene.ui.layout.Table;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class ImportUI {
   private static void importTo(ModState var0, String var1, String[] var2, String var3) {
      FilePick.pickFile(var3, var2, "支持的文件", var4 -> {
         if (var4 != null && !var4.trim().isEmpty()) {
            try {
               File var5 = new File(var4);
               if (!var5.isFile()) {
                  Vars.ui.showInfoToast("未选择文件", 2.0F);
                  return;
               }

               Path var6 = ModManager.projectRoot(var0).resolve(var1);
               Files.createDirectories(var6);
               Path var7 = var6.resolve(var5.getName());
               if (Files.exists(var7)) {
                  Vars.ui.showInfoToast("已存在 " + var5.getName() + "，请重命名源文件后重试", 2.5F);
                  return;
               }

               Files.copy(var5.toPath(), var7);
               Vars.ui.showInfoToast("已导入 " + var5.getName() + " → " + var1, 2.0F);
            } catch (Throwable var8) {
               Vars.ui.showInfoToast("导入失败: " + var8, 3.0F);
            }
         } else {
            if (!FilePick.nativeAvailable()) {
               PickFileUI.show(var0, var1, var2, var3);
            }
         }
      });
   }

   public static void importImage(ModState var0) {
      importTo(var0, "sprites", new String[]{"*.png", "*.jpg", "*.jpeg"}, "选择贴图图片(png/jpg)");
   }

   public static void importAudio(ModState var0) {
      importTo(var0, "sounds", new String[]{"*.ogg", "*.mp3"}, "选择音频(ogg/mp3)");
   }

   public static void importMusic(ModState var0) {
      importTo(var0, "music", new String[]{"*.ogg", "*.mp3"}, "选择背景音乐(ogg/mp3)");
   }

   public static void importFor(ModFolder var0, ModState var1) {
      String var2 = var0.subDir();
      switch (var2) {
         case "sprites":
            importImage(var1);
            break;
         case "sounds":
            importAudio(var1);
            break;
         case "music":
            importMusic(var1);
            break;
         case "maps":
            importFromGame(var1, "maps", Vars.customMapDirectory, "msav", "从游戏存储导入地图");
            break;
         case "schematics":
            importFromGame(var1, "schematics", Vars.schematicDirectory, "msch", "从游戏存储导入蓝图");
      }
   }

   private static void importFromGame(ModState var0, String var1, Fi var2, String var3, String var4) {
      BaseDialog var5 = new BaseDialog(var4);
      Table var6 = var5.cont;
      var6.defaults().pad(3.0F);
      boolean var7 = false;
      Fi[] var8 = var2.list();

      for (Fi var12 : var8) {
         if (!var12.isDirectory() && var12.extEquals(var3)) {
            var7 = true;
            Table var13 = var6.table().get();
            var13.add(var12.name()).left().width(260.0F).padRight(10.0F);
            B.button(var13, "导入", "Import", () -> {
               try {
                  Path var3x = ModManager.projectRoot(var0).resolve(var1);
                  Files.createDirectories(var3x);
                  var12.copyTo(new Fi(var3x.resolve(var12.name()).toFile()));
                  Vars.ui.showInfoToast("已导入 " + var12.name(), 2.0F);
               } catch (Exception var4x) {
                  Vars.ui.showInfoToast("导入失败: " + var4x, 3.0F);
               }
            }, 90.0F, 44.0F);
            var6.row();
         }
      }

      if (!var7) {
         var6.add("该游戏存储目录暂无 ." + var3 + " 文件").pad(8.0F);
         var6.row();
         var6.add("存储位置: " + var2.file().getAbsolutePath()).wrap().width(440.0F).pad(6.0F);
         var6.row();
      }

      var5.addCloseButton();
      var5.show();
   }
}
