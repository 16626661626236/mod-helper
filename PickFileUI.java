package newtest;

import arc.scene.ui.Dialog;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;
import mindustry.Vars;

public class PickFileUI {
   private static String dir = System.getProperty("user.home");
   private static Table list;

   public static void show(ModState var0, String var1, String[] var2, String var3) {
      Dialog var4 = new Dialog(var3);
      var4.setFillParent(false);
      Table var5 = var4.cont;
      var5.defaults().pad(3.0F);
      TextField var6 = new TextField(dir);
      var5.add(var6).width(400.0F).padRight(8.0F);
      B.button(var5, "前往", "Go", () -> {
         String var4x = var6.getText().trim();
         if (Files.isDirectory(Paths.get(var4x))) {
            dir = var4x;
            rebuild(var0, var1, var2, var6);
         } else {
            Vars.ui.showInfo("不是有效目录");
         }
      }, 80.0F, 48.0F);
      var5.row();
      B.button(var5, "上一级", "Up", () -> {
         Path var4x = Paths.get(dir).getParent();
         if (var4x != null) {
            dir = var4x.toString();
            rebuild(var0, var1, var2, var6);
         }
      }, 80.0F, 44.0F).padRight(10.0F);
      var5.add("目录: " + dir).left().pad(4.0F);
      var5.row();
      list = new Table();
      ScrollPane var7 = new ScrollPane(list);
      var7.setScrollingDisabled(false, false);
      var5.add(var7).width(UIUtil.fitW(560.0F)).height(UIUtil.fitH(320.0F));
      var5.row();
      var4.addCloseButton();
      var4.show();
      rebuild(var0, var1, var2, var6);
   }

   private static void rebuild(ModState var0, String var1, String[] var2, TextField var3) {
      var3.setText(dir);
      list.clear();

      try (Stream<Path> var4 = Files.list(Paths.get(dir))) {
         var4.sorted().forEach(var4x -> {
            if (Files.isDirectory(var4x)) {
               Table var5 = list.table().get();
               var5.add("[目录] " + var4x.getFileName()).left().width(360.0F).padRight(10.0F);
               B.button(var5, "打开", "Open", () -> {
                  dir = var4x.toString();
                  rebuild(var0, var1, var2, var3);
               }, 80.0F, 44.0F);
               list.row();
            } else {
               String var8 = var4x.getFileName().toString();
               String var6 = var8.contains(".") ? var8.substring(var8.lastIndexOf(46) + 1).toLowerCase() : "";
               if (!matches(var6, var2)) {
                  return;
               }

               Table var7 = list.table().get();
               var7.add(var8).left().width(360.0F).padRight(10.0F);
               B.button(var7, "导入", "Import", () -> {
                  try {
                     Path var4xx = ModManager.projectRoot(var0).resolve(var1);
                     Files.createDirectories(var4xx);
                     Path var5x = var4xx.resolve(var8);
                     if (Files.exists(var5x)) {
                        Vars.ui.showInfo("已存在 " + var8 + "，请重命名源文件后重试");
                        return;
                     }

                     Files.copy(var4x, var5x);
                     Vars.ui.showInfo("已导入 " + var8 + " → " + var1);
                  } catch (Exception var6x) {
                     Vars.ui.showInfo("导入失败: " + var6x);
                  }
               }, 80.0F, 44.0F);
               list.row();
            }
         });
      } catch (Exception var9) {
         Vars.ui.showInfo("无法读取该目录");
      }
   }

   private static boolean matches(String var0, String[] var1) {
      for (String var5 : var1) {
         if (var5.equalsIgnoreCase(var0)) {
            return true;
         }
      }

      return false;
   }
}
