package newtest;

import arc.Core;
import arc.files.Fi;
import arc.func.Cons;
import arc.func.Floatc;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.Texture.TextureFilter;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.scene.style.BaseDrawable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.Image;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Scaling;
import arc.util.serialization.JsonWriter.OutputType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class CustomEffectUI {
   private static EffectModel.Effect fx = EffectModel.template();
   private static int sel = 0;
   private static int shapeIdx = -1;
   private static Pixmap pm;
   private static final Texture[] tex = new Texture[2];
   private static int texSlot = 0;
   private static Image previewImage;
   private static boolean playing = true;
   private static int frameIndex = 0;
   private static BaseDialog dialog;
   private static Table shapeList;
   private static Table propHost;
   private static ModState currentMod;
   private static long lastTick = 0L;

   public static void show(ModState var0) {
      if (var0 == null) {
         Vars.ui.showInfo("请先选择一个 Mod 工程");
      } else {
         currentMod = var0;
         dialog = new BaseDialog("自制特效（逐帧 + 形状工具）");
         Table var1 = dialog.cont;
         var1.defaults().pad(3.0F);
         var1.add("用形状工具拼出特效，并设置它随时间的**放缩 / 透明 / 移动 / 旋转**与**缓动(加速度)**。\n左边选形状 → 下面改参数 → 右边看逐帧预览 → 导出帧图或 JS 代码。")
            .left()
            .width(UIUtil.fitW(780.0F))
            .wrap()
            .color(Color.lightGray)
            .row();
         Table var2 = var1.table().get();
         var2.add("帧数").left().padRight(3.0F);
         TextField var3 = new TextField(String.valueOf(fx.frames));
         var3.changed(() -> {
            try {
               fx.frames = Math.max(2, Math.min(64, Integer.parseInt(var3.getText().trim())));
               preview();
            } catch (Exception var2x) {
            }
         });
         var2.add(var3).width(56.0F).padRight(10.0F);
         var2.add("画布").left().padRight(3.0F);
         TextField var4 = new TextField(String.valueOf(fx.size));
         var4.changed(() -> {
            try {
               fx.size = Math.max(16, Math.min(512, Integer.parseInt(var4.getText().trim())));
               resizePixmap();
               preview();
            } catch (Exception var2x) {
            }
         });
         var2.add(var4).width(56.0F).padRight(10.0F);
         B.button(var2, "暂停/播放", "Play/Pause", () -> playing = !playing, 120.0F, 42.0F).padRight(6.0F);
         B.button(var2, "打开已有", "Open", () -> openExisting(), 120.0F, 42.0F).padRight(6.0F);
         B.button(var2, "重置为模板", "Template", () -> {
            fx = EffectModel.template();
            sel = 0;
            shapeIdx = -1;
            dialog.hide();
            show(currentMod);
         }, 130.0F, 42.0F);
         var1.row();
         Table var5 = var1.table().get();
         Table var6 = var5.table().width(330.0F).top().get();
         var6.add("形状列表（点选后改参数）:").left().padBottom(2.0F).row();
         shapeList = new Table();
         ScrollPane var7 = new ScrollPane(shapeList);
         var7.setScrollingDisabled(false, false);
         var6.add(var7).width(320.0F).height(UIUtil.fitH(300.0F)).row();
         Table var8 = var6.table().get();
         B.button(var8, "+ 圆形", "Circle", () -> addShape("circle"), 92.0F, 40.0F).padRight(4.0F);
         B.button(var8, "+ 圆环", "Ring", () -> addShape("ring"), 92.0F, 40.0F).padRight(4.0F);
         B.button(var8, "+ 矩形", "Rect", () -> addShape("rect"), 92.0F, 40.0F).row();
         B.button(var8, "+ 三角", "Tri", () -> addShape("triangle"), 92.0F, 40.0F).padRight(4.0F);
         B.button(var8, "+ 线段", "Line", () -> addShape("line"), 92.0F, 40.0F).padRight(4.0F);
         B.button(var8, "+ 火花", "Spark", () -> addShape("spark"), 92.0F, 40.0F);
         Table var9 = var5.table().top().get();
         previewImage = new Image();
         previewImage.setScaling(Scaling.fit);
         var9.add(previewImage).size(256.0F, 256.0F).pad(4.0F).row();
         Table var10 = var9.table().get();
         B.button(var10, "导出帧图到 sprites/", "Export Frames", () -> exportFrames(), 200.0F, 44.0F).padRight(6.0F);
         B.button(var10, "导出JS", "Export JS", () -> exportJs(), 110.0F, 44.0F).row();
         var1.row();
         propHost = var1.table().get();
         var1.add(propHost).growX();
         dialog.addCloseButton();
         dialog.hidden(CustomEffectUI::dispose);
         dialog.show();
         rebuildShapeList();
         rebuildProps();
         preview();
      }
   }

   private static void dispose() {
      try {
         if (pm != null) {
            pm.dispose();
            pm = null;
         }
      } catch (Throwable var3) {
      }

      for (int var0 = 0; var0 < tex.length; var0++) {
         try {
            if (tex[var0] != null) {
               tex[var0].dispose();
               tex[var0] = null;
            }
         } catch (Throwable var2) {
         }
      }

      previewImage = null;
   }

   private static void addShape(String var0) {
      EffectModel.Shape var1 = new EffectModel.Shape();
      var1.type = var0;
      var1.size = 14.0F;
      var1.sizeTo = 34.0F;
      var1.alpha = 1.0F;
      var1.alphaTo = 0.0F;
      fx.shapes.add(var1);
      shapeIdx = fx.shapes.size() - 1;
      rebuildShapeList();
      rebuildProps();
      preview();
   }

   private static void rebuildShapeList() {
      if (shapeList != null) {
         shapeList.clear();

         for (int var0 = 0; var0 < fx.shapes.size(); var0++) {
            int var1 = var0;
            EffectModel.Shape var2 = fx.shapes.get(var0);
            Table var3 = shapeList.table().get();
            String var4 = shapeCn(var2.type);
            boolean var5 = var1 == shapeIdx;
            TextButton var6 = var3.button((var5 ? "▶ " : "") + (var0 + 1) + ". " + var4 + (var2.count > 1 ? " ×" + var2.count : ""), () -> {
               shapeIdx = var1;
               rebuildShapeList();
               rebuildProps();
            }).size(230.0F, 38.0F).padRight(4.0F).get();
            var6.setChecked(var5);
            B.button(var3, "复制", "Copy", () -> {
               fx.shapes.add(var1 + 1, var2.copy());
               shapeIdx = var1 + 1;
               rebuildShapeList();
               rebuildProps();
               preview();
            }, 60.0F, 38.0F).padRight(3.0F);
            B.button(var3, "删", "Del", () -> {
               fx.shapes.remove(var1);
               shapeIdx = Math.max(-1, Math.min(shapeIdx, fx.shapes.size() - 1));
               rebuildShapeList();
               rebuildProps();
               preview();
            }, 46.0F, 38.0F);
            shapeList.row();
         }

         if (fx.shapes.isEmpty()) {
            shapeList.add("（还没有形状，点下面的 +圆形/+火花 添加）").left().color(Color.lightGray);
         }
      }
   }

   private static String shapeCn(String var0) {
      for (int var1 = 0; var1 < EffectModel.SHAPES.length; var1++) {
         if (EffectModel.SHAPES[var1].equals(var0)) {
            return EffectModel.SHAPE_CN[var1];
         }
      }

      return var0;
   }

   private static void rebuildProps() {
      if (propHost != null) {
         propHost.clear();
         if (shapeIdx >= 0 && shapeIdx < fx.shapes.size()) {
            EffectModel.Shape var0 = fx.shapes.get(shapeIdx);
            propHost.add("形状参数 —— " + shapeCn(var0.type) + "  （改完立即在预览里生效）").left().padTop(4.0F).row();
            Table var1 = propHost.table().get();
            var1.add("图形").left().padRight(4.0F);
            TextButton var2 = var1.button(shapeCn(var0.type), () -> {
               int var1x = 0;

               for (int var2x = 0; var2x < EffectModel.SHAPES.length; var2x++) {
                  if (EffectModel.SHAPES[var2x].equals(var0.type)) {
                     var1x = var2x;
                  }
               }

               var0.type = EffectModel.SHAPES[(var1x + 1) % EffectModel.SHAPES.length];
               rebuildShapeList();
               rebuildProps();
               preview();
            }).size(120.0F, 38.0F).padRight(10.0F).get();
            var2.setChecked(false);
            var1.add("缓动(加速度)").left().padRight(4.0F);
            TextButton var3 = var1.button(easeCn(var0.ease), () -> {
               int var1x = 0;

               for (int var2x = 0; var2x < EffectModel.EASES.length; var2x++) {
                  if (EffectModel.EASES[var2x].equals(var0.ease)) {
                     var1x = var2x;
                  }
               }

               var0.ease = EffectModel.EASES[(var1x + 1) % EffectModel.EASES.length];
               rebuildProps();
               preview();
            }).size(120.0F, 38.0F).padRight(10.0F).get();
            var3.setChecked(false);
            numField(var1, "份数", String.valueOf(var0.count), var1x -> {
               var0.count = Math.max(1, (int)var1x);
               rebuildShapeList();
            });
            numField(var1, "环绕跨度°", String.valueOf(var0.spread), var1x -> var0.spread = var1x);
            numField(var1, "起始角°", String.valueOf(var0.startAngle), var1x -> var0.startAngle = var1x);
            var1.row();
            numField(var1, "起点X", String.valueOf(var0.x), var1x -> var0.x = var1x);
            numField(var1, "起点Y", String.valueOf(var0.y), var1x -> var0.y = var1x);
            numField(var1, "终点X", String.valueOf(var0.xTo), var1x -> var0.xTo = var1x);
            numField(var1, "终点Y", String.valueOf(var0.yTo), var1x -> var0.yTo = var1x);
            var1.row();
            numField(var1, "起始大小", String.valueOf(var0.size), var1x -> var0.size = var1x);
            numField(var1, "结束大小", String.valueOf(var0.sizeTo), var1x -> var0.sizeTo = var1x);
            numField(var1, "透明度", String.valueOf(var0.alpha), var1x -> var0.alpha = Math.max(0.0F, Math.min(1.0F, var1x)));
            numField(var1, "结束透明", String.valueOf(var0.alphaTo), var1x -> var0.alphaTo = Math.max(0.0F, Math.min(1.0F, var1x)));
            var1.row();
            numField(var1, "自身角度", String.valueOf(var0.rotStart), var1x -> var0.rotStart = var1x);
            numField(var1, "结束角度", String.valueOf(var0.rotTo), var1x -> var0.rotTo = var1x);
            numField(var1, "随机旋转°", String.valueOf(var0.randomRotation), var1x -> var0.randomRotation = var1x);
            numField(var1, "随机种子", String.valueOf(var0.seed), var1x -> var0.seed = (int)var1x);
            var1.row();
            numField(var1, "延迟(0~1)", String.valueOf(var0.delay), var1x -> var0.delay = Math.max(0.0F, Math.min(1.0F, var1x)));
            numField(var1, "持续(0~1)", String.valueOf(var0.duration), var1x -> var0.duration = Math.max(0.01F, Math.min(1.0F, var1x)));
            colorField(var1, "起始颜色", var0.color, var1x -> var0.color = var1x);
            colorField(var1, "结束颜色", var0.colorTo, var1x -> var0.colorTo = var1x);
            var1.row();
         } else {
            propHost.add("（先在上面选一个形状，或添加一个）").left().color(Color.lightGray);
         }
      }
   }

   private static String easeCn(String var0) {
      for (int var1 = 0; var1 < EffectModel.EASES.length; var1++) {
         if (EffectModel.EASES[var1].equals(var0)) {
            return EffectModel.EASE_CN[var1];
         }
      }

      return var0;
   }

   private static void numField(Table var0, String var1, String var2, Floatc var3) {
      var0.add(var1).left().padRight(3.0F);
      TextField var4 = new TextField(var2);
      var4.changed(() -> {
         try {
            float var2x = Float.parseFloat(var4.getText().trim());
            var3.get(var2x);
            preview();
         } catch (Exception var3x) {
         }
      });
      var0.add(var4).width(76.0F).padRight(10.0F);
   }

   private static void colorField(Table var0, String var1, String var2, Cons<String> var3) {
      var0.add(var1).left().padRight(3.0F);
      TextField var4 = new TextField(var2);
      var4.changed(() -> {
         String var2x = var4.getText().trim();
         if (var2x.matches("[0-9a-fA-F]{6,8}")) {
            var3.get(var2x);
            preview();
         }
      });
      var0.add(var4).width(76.0F).padRight(4.0F);
      Table var5 = var0.table().size(26.0F, 26.0F).padRight(10.0F).get();

      try {
         final Color var6 = Color.valueOf(var2);
         var5.setBackground(new BaseDrawable() {
            @Override
            public void draw(float var1, float var2, float var3, float var4) {
               Draw.color(var6);
               Draw.rect(Core.atlas.white(), var1, var2, var3, var4);
               Draw.reset();
            }
         });
      } catch (Throwable var7) {
      }
   }

   private static void resizePixmap() {
      try {
         if (pm != null) {
            pm.dispose();
            pm = null;
         }
      } catch (Throwable var1) {
      }
   }

   public static void preview() {
      if (dialog != null && previewImage != null && dialog.isShown()) {
         try {
            short var0 = 256;
            if (pm == null || pm.getWidth() != var0) {
               if (pm != null) {
                  pm.dispose();
               }

               pm = new Pixmap(var0, var0);
            }

            EffectModel.drawFrame(pm, fx, frameIndex % Math.max(1, fx.frames), true, null);
            texSlot = 1 - texSlot;
            if (tex[texSlot] == null) {
               tex[texSlot] = new Texture(var0, var0);
               tex[texSlot].setFilter(TextureFilter.linear, TextureFilter.linear);
            }

            tex[texSlot].draw(pm);
            previewImage.setDrawable(new TextureRegionDrawable(new TextureRegion(tex[texSlot])));
         } catch (Throwable var1) {
         }
      }
   }

   public static void tick() {
      if (dialog != null && dialog.isShown() && playing) {
         long var0 = System.currentTimeMillis();
         if (var0 - lastTick >= 90L) {
            lastTick = var0;
            frameIndex = (frameIndex + 1) % Math.max(1, fx.frames);
            preview();
         }
      }
   }

   public static boolean active() {
      return dialog != null && dialog.isShown();
   }

   private static void exportFrames() {
      promptName(var0 -> {
         try {
            Path var1 = ModManager.projectRoot(currentMod).resolve("sprites");
            Files.createDirectories(var1);
            int var2 = Math.max(16, Math.min(256, fx.size));
            Pixmap var3 = new Pixmap(var2, var2);

            for (int var4 = 0; var4 < fx.frames; var4++) {
               EffectModel.drawFrame(var3, fx, var4, false, null);
               PixmapIO.writePng(new Fi(var1.resolve(var0 + "-" + var4 + ".png").toFile()), var3);
            }

            var3.dispose();
            Path var6 = ModManager.projectRoot(currentMod).resolve("moddata").resolve("fx");
            Files.createDirectories(var6);
            IOUtil.writeUtf8(var6.resolve(var0 + ".fx.json"), EffectModel.toJson(fx).toJson(OutputType.json));
            Vars.ui.showInfo("已导出 " + fx.frames + " 帧到 sprites/" + var0 + "-0.." + (fx.frames - 1) + ".png\n效果定义已存到 moddata/fx/" + var0 + ".fx.json（下次可继续编辑）");
         } catch (Throwable var5) {
            Vars.ui.showInfo("导出失败: " + var5);
         }
      });
   }

   private static void openExisting() {
      try {
         Path var0 = ModManager.projectRoot(currentMod).resolve("moddata").resolve("fx");
         if (!Files.isDirectory(var0)) {
            Vars.ui.showInfo("还没有导出的特效（先导出一次帧图）");
            return;
         }

         ArrayList<String> var1 = new ArrayList<>();

         try (Stream<Path> var2 = Files.list(var0)) {
            var2.filter(var0x -> var0x.getFileName().toString().endsWith(".fx.json"))
               .sorted((var0x, var1x) -> var0x.getFileName().toString().compareTo(var1x.getFileName().toString()))
               .forEach(var1x -> var1.add(var1x.getFileName().toString().substring(0, var1x.getFileName().toString().length() - ".fx.json".length())));
         }

         if (var1.isEmpty()) {
            Vars.ui.showInfo("还没有导出的特效（先导出一次帧图）");
            return;
         }

         BaseDialog var9 = new BaseDialog("打开已有特效");
         Table var3 = var9.cont;
         var3.add("moddata/fx/ 下已导出的特效（点选加载）:").left().padBottom(6.0F).row();

         for (String var5 : var1) {
            B.button(var3, var5, "Open", () -> {
               try {
                  EffectModel.Effect var3x = EffectModel.parse(IOUtil.readUtf8(var0.resolve(var5 + ".fx.json")));
                  if (var3x.shapes.isEmpty()) {
                     Vars.ui.showInfo("文件内容为空: " + var5);
                     return;
                  }

                  fx = var3x;
                  sel = 0;
                  shapeIdx = -1;
                  var9.hide();
                  dialog.hide();
                  show(currentMod);
               } catch (Throwable var4) {
                  Vars.ui.showInfo("打开失败: " + var4);
               }
            }, 240.0F, 40.0F).row();
         }

         var9.addCloseButton();
         var9.show();
      } catch (Throwable var8) {
         Vars.ui.showInfo("打开失败: " + var8);
      }
   }

   private static void exportJs() {
      promptName(var0 -> {
         try {
            Path var1 = ModManager.projectRoot(currentMod).resolve("scripts");
            Files.createDirectories(var1);
            Path var2 = var1.resolve(var0 + ".js");
            EffectModel.Effect var3 = fx.copy();
            var3.name = var0;
            IOUtil.writeUtf8(var2, EffectModel.effectToJs(var3));
            ScriptFolder.afterScriptSaved(var2);
            Vars.ui.showInfo("已导出脚本 scripts/" + var0 + ".js\n（多脚本时游戏只执行 main.js，工具已自动维护入口）");
         } catch (Throwable var4) {
            Vars.ui.showInfo("导出失败: " + var4);
         }
      });
   }

   private static void promptName(Cons<String> var0) {
      BaseDialog var1 = new BaseDialog("命名");
      TextField var2 = new TextField(fx.name != null && !fx.name.isEmpty() ? fx.name : "myfx");
      var1.cont.add("文件名（不含扩展名）:").left().padRight(8.0F);
      var1.cont.add(var2).width(220.0F).row();
      B.button(var1.cont, "确定", "OK", () -> {
         String var3 = IOUtil.safeContentName(var2.getText().trim());
         var1.hide();
         if (!var3.isEmpty()) {
            fx.name = var3;
            var0.get(var3);
         }
      }, 100.0F, 44.0F).pad(8.0F);
      B.button(var1.cont, "取消", "Cancel", var1::hide, 100.0F, 44.0F).pad(8.0F);
      var1.show();
   }

   public static byte[] testRender(int var0, int var1) {
      Pixmap var2 = new Pixmap(var1, var1);

      Object var4;
      try {
         EffectModel.drawFrame(var2, EffectModel.template(), var0, false, null);
         return PixmapIO.writePngBytes(var2);
      } catch (Throwable var8) {
         var4 = null;
      } finally {
         var2.dispose();
      }

      return (byte[])var4;
   }

   public static int testOpaqueCount(int var0, int var1) {
      Pixmap var2 = new Pixmap(var1, var1);

      byte var4;
      try {
         effectForTest().frames = 12;
         EffectModel.drawFrame(var2, effectForTest(), var0, false, null);
         int var3 = 0;

         for (int var11 = 0; var11 < var1; var11++) {
            for (int var5 = 0; var5 < var1; var5++) {
               if ((var2.get(var5, var11) >>> 24 & 0xFF) > 16) {
                  var3++;
               }
            }
         }

         return var3;
      } catch (Throwable var9) {
         var4 = -1;
      } finally {
         var2.dispose();
      }

      return var4;
   }

   private static EffectModel.Effect effectForTest() {
      return EffectModel.template();
   }
}
