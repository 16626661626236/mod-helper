package newtest;

import arc.files.Fi;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.ui.Image;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class ComposeUI {
   private static final String[] TEX_FIELDS = new String[]{"region", "fullIcon", "icon", "uiIcon", "customShadowRegion", "teamRegion", "itemRegion"};
   private static Path jsonFile;
   private static Path layoutFile;
   private static String folderName;
   private static ModState mod;
   private static JsonValue root;
   private static BaseDialog dialog;
   private static Runnable onSaved;
   private static final Map<String, ComposeUI.Part> parts = new LinkedHashMap<>();
   private static int canvasSize = 256;
   private static Table canvas;

   public static void show(Path var0, String var1, ModState var2, Runnable var3) {
      try {
         jsonFile = var0;
         folderName = var1;
         mod = var2;
         onSaved = var3;
         root = new JsonReader().parse(Files.readString(var0, StandardCharsets.UTF_8));
         layoutFile = ModManager.projectRoot(mod).resolve(var0.getFileName().toString().replaceFirst("\\.[^.]+$", "") + ".parts.json");
         parts.clear();
         loadLayout();
         dialog = new BaseDialog("总预览合成 - " + var0.getFileName());
         Table var4 = dialog.cont;
         var4.defaults().pad(4.0F);
         var4.add("画布（拖动部件摆放位置，上移/下移调整层级）:").left().padTop(4.0F);
         var4.row();
         canvas = new Table();
         canvas.setSize((float)canvasSize, (float)canvasSize);
         var4.add(canvas).size((float)canvasSize, (float)canvasSize);
         var4.row();
         rebuildCanvas();
         var4.add("部件列表:").left().padTop(8.0F);
         var4.row();
         Table var5 = var4.table().get();

         for (ComposeUI.Part var7 : parts.values()) {
            Table var8 = var5.table().get();
            addTexMini(var8, var7);
            var8.add(var7.field).left().width(120.0F).padRight(6.0F);
            var8.add("(" + var7.tex + ")").left().width(120.0F).padRight(6.0F);
            B.button(var8, "上移", "Up", () -> moveLayer(var7.field, 1), 64.0F, 40.0F).padRight(4.0F);
            B.button(var8, "下移", "Down", () -> moveLayer(var7.field, -1), 64.0F, 40.0F).padRight(4.0F);
            B.button(var8, "移除", "Remove", () -> {
               parts.remove(var7.field);
               rebuildCanvas();
               rebuildParts();
            }, 64.0F, 40.0F);
            var5.row();
         }

         if (parts.isEmpty()) {
            var5.add("（无贴图部件，请在 json 中填写贴图字段）").left();
         }

         var4.row();
         Table var10 = var4.table().get();
         B.button(var10, "保存布局", "Save Layout", () -> saveLayout(), 130.0F, 48.0F).padRight(8.0F);
         B.button(var10, "生成合成贴图(总预览)", "Compose & Save", () -> composeAndSave(), 210.0F, 48.0F).padRight(8.0F);
         B.button(var10, "保存并返回", "Save & Back", () -> {
            saveLayout();
            dialog.hide();
         }, 150.0F, 48.0F);
         var4.row();
         B.button(var4, "← 返回", "Back", () -> confirmExit(), 95.0F, 48.0F).padTop(6.0F);
         dialog.show();
      } catch (Exception var9) {
         Vars.ui.showInfo("无法打开: " + var9);
      }
   }

   private static void loadLayout() {
      for (String var3 : TEX_FIELDS) {
         String var4 = root.getString(var3, "");
         if (!var4.isEmpty()) {
            ComposeUI.Part var5 = new ComposeUI.Part(var3, var4);
            parts.put(var3, var5);
         }
      }

      try {
         if (Files.isRegularFile(layoutFile)) {
            JsonValue var7 = new JsonReader().parse(Files.readString(layoutFile, StandardCharsets.UTF_8));
            canvasSize = var7.getInt("canvasSize", 256);
            JsonValue var8 = var7.get("parts");
            if (var8 != null && var8.isObject()) {
               for (JsonValue var9 = var8.child; var9 != null; var9 = var9.next) {
                  ComposeUI.Part var10 = parts.get(var9.name);
                  if (var10 != null) {
                     var10.x = var9.getFloat("x", 0.0F);
                     var10.y = var9.getFloat("y", 0.0F);
                     var10.z = var9.getInt("z", 0);
                  }
               }
            }
         }
      } catch (Exception var6) {
      }
   }

   private static void saveLayout() {
      try {
         JsonValue var0 = new JsonValue(ValueType.object);
         var0.addChild("canvasSize", new JsonValue((long)canvasSize));
         JsonValue var1 = new JsonValue(ValueType.object);

         for (ComposeUI.Part var3 : parts.values()) {
            JsonValue var4 = new JsonValue(ValueType.object);
            var4.addChild("x", new JsonValue((double)var3.x));
            var4.addChild("y", new JsonValue((double)var3.y));
            var4.addChild("z", new JsonValue((long)var3.z));
            var4.addChild("tex", new JsonValue(var3.tex));
            var1.addChild(var3.field, var4);
         }

         var0.addChild("parts", var1);
         Files.write(layoutFile, var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         Vars.ui.showInfo("布局已保存");
      } catch (Exception var5) {
         Vars.ui.showInfo("保存失败: " + var5);
      }
   }

   private static void rebuildCanvas() {
      canvas.clearChildren();
      Image var0 = new Image();
      var0.setSize((float)canvasSize, (float)canvasSize);
      var0.setColor(0.15F, 0.15F, 0.17F, 1.0F);
      canvas.addChild(var0);
      ArrayList<ComposeUI.Part> var1 = new ArrayList<>(parts.values());
      var1.sort((var0x, var1x) -> Integer.compare(var0x.z, var1x.z));

      for (final ComposeUI.Part var3 : var1) {
         Texture var4 = loadTex(var3.tex);
         if (var4 != null) {
            final Image var5 = new Image(new TextureRegion(var4));
            var5.setPosition(var3.x, var3.y);
            var5.addListener(new InputListener() {
               private float offX;
               private float offY;

               @Override
               public boolean touchDown(InputEvent var1, float var2, float var3x, int var4, KeyCode var5x) {
                  this.offX = var2;
                  this.offY = var3x;
                  return true;
               }

               @Override
               public void touchDragged(InputEvent var1, float var2, float var3x, int var4) {
                  var3.x = Math.max(0.0F, Math.min((float)ComposeUI.canvasSize - var5.getWidth(), var3.x + var2 - this.offX));
                  var3.y = Math.max(0.0F, Math.min((float)ComposeUI.canvasSize - var5.getHeight(), var3.y + var3x - this.offY));
                  var5.setPosition(var3.x, var3.y);
               }
            });
            canvas.addChild(var5);
         }
      }
   }

   private static void rebuildParts() {
      Runnable var0 = onSaved;
      dialog.hide();
      show(jsonFile, folderName, mod, var0);
   }

   private static void moveLayer(String var0, int var1) {
      ComposeUI.Part var2 = parts.get(var0);
      if (var2 != null) {
         var2.z += var1;
         rebuildCanvas();
      }
   }

   private static void composeAndSave() {
      try {
         Path var0 = ModManager.projectRoot(mod).resolve("sprites");
         Files.createDirectories(var0);
         Pixmap var1 = new Pixmap(canvasSize, canvasSize);
         ArrayList<ComposeUI.Part> var2 = new ArrayList<>(parts.values());
         var2.sort((var0x, var1x) -> Integer.compare(var0x.z, var1x.z));

         for (ComposeUI.Part var4 : var2) {
            Pixmap var5 = loadPix(var4.tex);
            if (var5 != null) {
               mergeLayer(var1, var5, (int)var4.x, (int)var4.y);
               var5.dispose();
            }
         }

         String var7 = root.getString("region", "");
         if (var7.isEmpty()) {
            var7 = jsonFile.getFileName().toString().replaceFirst("\\.[^.]+$", "");
         }

         Path var8 = var0.resolve(var7 + ".png");
         PixmapIO.writePng(new Fi(var8.toFile()), var1);
         var1.dispose();
         Vars.ui.showInfo("已生成合成贴图 → sprites/" + var7 + ".png（总预览=最终模样）");
         if (onSaved != null) {
            onSaved.run();
         }
      } catch (Exception var6) {
         Vars.ui.showInfo("合成失败: " + var6);
      }
   }

   private static Texture loadTex(String var0) {
      try {
         Path var1 = findSpriteFile(var0);
         return var1 == null ? null : new Texture(new Pixmap(new Fi(var1.toFile())));
      } catch (Exception var2) {
         return null;
      }
   }

   private static Pixmap loadPix(String var0) {
      try {
         Path var1 = findSpriteFile(var0);
         return var1 == null ? null : new Pixmap(new Fi(var1.toFile()));
      } catch (Exception var2) {
         return null;
      }
   }

   private static void mergeLayer(Pixmap var0, Pixmap var1, int var2, int var3) {
      for (int var4 = 0; var4 < var1.getHeight(); var4++) {
         int var5 = var3 + var4;
         if (var5 >= 0 && var5 < var0.getHeight()) {
            for (int var6 = 0; var6 < var1.getWidth(); var6++) {
               int var7 = var2 + var6;
               if (var7 >= 0 && var7 < var0.getWidth()) {
                  int var8 = var1.getPixels().getInt((var4 * var1.getWidth() + var6) * 4);
                  if ((var8 & 0xFF) != 0) {
                     var0.getPixels().putInt((var5 * var0.getWidth() + var7) * 4, var8);
                  }
               }
            }
         }
      }
   }

   private static Path findSpriteFile(String var0) {
      try {
         Path var1 = ModManager.projectRoot(mod).resolve("sprites");
         if (!Files.isDirectory(var1)) {
            return null;
         }

         try (Stream var2 = Files.walk(var1)) {
            Iterator var3 = var2.iterator();

            while (var3.hasNext()) {
               Path var4 = (Path)var3.next();
               String var5 = var4.getFileName().toString().replaceFirst("(?i)\\.[^.]+$", "");
               if (var5.equals(var0)) {
                  return var4;
               }
            }
         }
      } catch (Exception var9) {
      }

      return null;
   }

   private static void addTexMini(Table var0, ComposeUI.Part var1) {
      try {
         Texture var2 = loadTex(var1.tex);
         if (var2 != null) {
            var0.add(new Image(new TextureRegion(var2))).size(34.0F, 34.0F).padRight(6.0F);
         } else {
            var0.add("(无)").size(34.0F, 34.0F).padRight(6.0F);
         }
      } catch (Exception var3) {
         var0.add("(无)").size(34.0F, 34.0F).padRight(6.0F);
      }
   }

   private static void confirmExit() {
      BaseDialog var0 = new BaseDialog("是否保存布局？");
      var0.cont.add("返回前是否保存本次摆放布局？").pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "保存布局并返回", "Save & Back", () -> {
         saveLayout();
         var0.hide();
         dialog.hide();
      }, 165.0F, 48.0F).pad(8.0F);
      B.button(var0.cont, "不保存返回", "Discard", () -> {
         var0.hide();
         dialog.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "取消", "Cancel", () -> var0.hide(), 90.0F, 48.0F).pad(8.0F);
      var0.show();
   }

   static class Part {
      String field;
      String tex;
      float x;
      float y;
      int z;

      Part(String var1, String var2) {
         this.field = var1;
         this.tex = var2;
         this.x = 0.0F;
         this.y = 0.0F;
         this.z = 0;
      }
   }
}
