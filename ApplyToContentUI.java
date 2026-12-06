package newtest;

import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class ApplyToContentUI {
   private static final String[][] TYPES = new String[][]{
      {"方块", "blocks", "blocks"},
      {"单位", "units", "units"},
      {"物品", "items", "items"},
      {"液体", "liquids", "liquids"},
      {"天气", "weather", "environment"},
      {"状态", "status", "effects"}
   };
   private static Path file;
   private static ModFolder folder;
   private static ModState mod;
   private static Runnable onDone;
   private static String chosenContentSub;
   private static String chosenSpriteSub;

   public static void apply(Path var0, ModFolder var1, ModState var2, Runnable var3) {
      file = var0;
      folder = var1;
      mod = var2;
      onDone = var3;
      BaseDialog var4 = new BaseDialog("应用到哪种内容？");
      var4.cont.add("选择要把 " + var0.getFileName() + " 应用到的内容类型：").left().padBottom(8.0F);
      var4.cont.row();

      for (String[] var8 : TYPES) {
         var4.cont.button(var8[0], () -> {
            chosenContentSub = var8[1];
            chosenSpriteSub = var8[2];
            var4.hide();
            pickName();
         }).size(150.0F, 44.0F).pad(4.0F);
         var4.cont.row();
      }

      var4.addCloseButton();
      var4.show();
   }

   private static void pickName() {
      BaseDialog var0 = new BaseDialog("输入内容名字");
      var0.cont.add("内容名（content/" + chosenContentSub + " 里已有的可点选）：").left().padBottom(6.0F);
      var0.cont.row();
      TextField var1 = new TextField("");
      var0.cont.add(var1).width(240.0F);
      var0.cont.row();
      Path var2 = ModManager.projectRoot(mod).resolve("content").resolve(chosenContentSub);
      // 11/29 显名：按钮上显示显名，点一下仍回填内名（name）
      ArrayList<String[]> var3 = new ArrayList<>();
      if (Files.isDirectory(var2)) {
         try (Stream<Path> var4 = Files.list(var2)) {
            var4.filter(var0x -> var0x.getFileName().toString().endsWith(".json")).forEach(var1x -> {
               try {
                  JsonValue var2x = new JsonReader().parse(Files.readString(var1x, StandardCharsets.UTF_8));
                  JsonValue var3x = var2x.get("name");
                  if (var3x != null && var3x.isString()) {
                     var3.add(new String[]{var3x.asString(), ContentNames.display(mod, var1x)});
                  }
               } catch (Exception var4x) {
               }
            });
         } catch (IOException var9) {
         }
      }

      if (!var3.isEmpty()) {
         var0.cont.add("已有内容:").left().padTop(4.0F);
         var0.cont.row();
         Table var10 = var0.cont.table().get();

         for (String[] var6 : var3) {
            var10.button(var6[1], () -> var1.setText(var6[0])).size(160.0F, 36.0F).pad(3.0F);
         }
      }

      var0.cont.row();
      B.button(var0.cont, "确定", "OK", () -> {
         String var2x = var1.getText().trim();
         var0.hide();
         if (var2x.isEmpty()) {
            Vars.ui.showInfo("名字不能为空");
         } else {
            doApply(var2x);
         }
      }, 95.0F, 48.0F).pad(8.0F);
      B.button(var0.cont, "取消", "Cancel", () -> var0.hide(), 95.0F, 48.0F).pad(8.0F);
      var0.show();
   }

   private static void doApply(String var0) {
      try {
         String var1 = file.getFileName().toString();
         String var2 = var1.substring(var1.lastIndexOf(46));
         Path var3 = ModManager.projectRoot(mod);
         if (folder instanceof SpriteFolder) {
            Path var4 = var3.resolve("sprites").resolve(chosenSpriteSub);
            Files.createDirectories(var4);
            Path var5 = var4.resolve(var0 + ".png");
            if (Files.exists(var5)) {
               Vars.ui.showInfo("已存在 " + var5.getFileName() + "，请换名");
               return;
            }

            Files.copy(file, var5);
            Vars.ui.showInfo("已绑定：贴图 → sprites/" + chosenSpriteSub + "/" + var0 + ".png");
         } else {
            String var9 = var1.replaceFirst("\\.[^.]+$", "");
            Path var10 = var3.resolve("sounds");
            Files.createDirectories(var10);
            Path var6 = var10.resolve(var1);
            if (!var6.equals(file)) {
               if (Files.exists(var6)) {
                  Vars.ui.showInfo("已存在 " + var1);
                  return;
               }

               Files.copy(file, var6);
            }

            Path var7 = var3.resolve("content").resolve(chosenContentSub).resolve(var0 + ".json");
            if (!Files.exists(var7)) {
               Vars.ui.showInfo("未找到 " + var0 + ".json，请先在对应管理内容里生成");
               return;
            }

            setShootSound(var7, var9);
            Vars.ui.showInfo("已绑定：音频 " + var9 + " → " + var0 + ".json 的 shootSound");
         }

         if (onDone != null) {
            onDone.run();
         }
      } catch (Exception var8) {
         Vars.ui.showInfo("失败: " + var8);
      }
   }

   private static void setShootSound(Path var0, String var1) throws IOException {
      String var2 = Files.readString(var0, StandardCharsets.UTF_8);
      String var3 = "\"shootSound\"\\s*:\\s*\"[^\"]*\"";
      Matcher var4 = Pattern.compile(var3).matcher(var2);
      String var5 = var4.find() ? var4.replaceFirst("\"shootSound\": \"" + var1 + "\"") : var2.replaceFirst("\\{", "{\"shootSound\": \"" + var1 + "\",");
      Files.write(var0, var5.getBytes(StandardCharsets.UTF_8));
   }
}
