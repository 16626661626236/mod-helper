package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.scene.ui.Image;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class CollisionBoxUI {
   private static final float SCALE = 6.0F;

   static float[] hitBoxSize(float var0, float var1) {
      float var2 = Math.max(1.0F, var0) * var1;
      return new float[]{var2, var2};
   }

   static List<float[]> expandTreads(List<float[]> var0) {
      ArrayList var1 = new ArrayList();
      if (var0 == null) {
         return var1;
      } else {
         for (float[] var3 : var0) {
            if (var3 != null && var3.length >= 4) {
               var1.add(new float[]{var3[0], var3[1], var3[2], var3[3], 1.0F});
               if (var3[1] < 0.0F) {
                  var1.add(new float[]{var3[0], -var3[1], var3[2], var3[3], 0.0F});
               }
            }
         }

         return var1;
      }
   }

   static float[] rectToScreen(float var0, float var1, float var2, float var3, float var4, float var5, float var6) {
      float var7 = var4 + var0 * var6;
      float var8 = var5 - (var1 + var3) * var6;
      return new float[]{var7, var8, var2 * var6, var3 * var6};
   }

   static float[] hitBoxScreen(float var0, float var1, float var2, float var3) {
      float[] var4 = hitBoxSize(var0, var3);
      return new float[]{var1 - var4[0] / 2.0F, var2 - var4[1] / 2.0F, var4[0], var4[1]};
   }

   static float num(JsonValue var0, String var1, float var2) {
      try {
         JsonValue var3 = var0.get(var1);
         return var3 == null ? var2 : var3.asFloat();
      } catch (Throwable var4) {
         return var2;
      }
   }

   static List<float[]> readTreads(JsonValue var0) {
      ArrayList var1 = new ArrayList();
      if (var0 == null) {
         return var1;
      } else {
         JsonValue var2 = var0.get("treadRects");
         if (var2 == null) {
            return var1;
         } else {
            for (JsonValue var3 = var2.child; var3 != null; var3 = var3.next) {
               if (var3.isObject()) {
                  var1.add(new float[]{num(var3, "x", 0.0F), num(var3, "y", 0.0F), num(var3, "width", 0.0F), num(var3, "height", 0.0F)});
               }
            }

            return var1;
         }
      }
   }

   public static void show(Path var0, ModState var1) {
      Object var2 = null;

      try {
         String var3 = IOUtil.readUtf8(var0);
         var2 = new JsonReader().parse(var3);
      } catch (Throwable var4) {
         Vars.ui.showInfo("读取失败: " + var4);
         return;
      }

      show(var0, (JsonValue)var2, var1);
   }

   public static void show(Path var0, JsonValue var1, ModState var2) {
      if (var1 != null) {
         BaseDialog var3 = new BaseDialog("碰撞箱编辑 Collision Box");
         var3.setFillParent(true);
         Table var4 = var3.cont;
         var4.defaults().pad(3.0F);
         var4.add("[accent]单位的碰撞体是 hitSize —— 一个正方形边长[]\n[lightgray]它同时决定碰撞、受击判定与选中框。游戏不支持圆形/多边形碰撞体，所以这里只有「正方形 + 履带矩形」两种可编辑形状。[]")
            .left()
            .wrap()
            .width(UIUtil.fitW(680.0F))
            .padBottom(6.0F)
            .row();
         Path var5 = var2 != null ? ModManager.projectRoot(var2) : var0.getParent().getParent().getParent();
         String var6 = var0.getFileName().toString().replace(".json", "");
         CollisionBoxUI.SpriteRef var7 = loadSprite(var5, var6);
         float[] var8 = new float[]{num(var1, "hitSize", 8.0F)};
         float var9 = num(var1, "drawSize", 0.0F);
         final float varEngSize = num(var1, "engineSize", 1.0F);
         final float varEngOff = num(var1, "engineOffset", 0.0F);
         List<float[]> var10 = readTreads(var1);
         ArrayList var11 = new ArrayList();
         Table var12 = var4.table().get();
         var12.add("碰撞箱 hitSize").left().padRight(6.0F);
         TextField var13 = new TextField(fmt(var8[0]));
         var12.add(var13).width(90.0F).height(34.0F).padRight(14.0F);
         var12.add("绘制大小 drawSize（只读，不影响碰撞）").left().padRight(6.0F).color(Color.lightGray);
         var12.add(var9 <= 0.0F ? "自动" : fmt(var9)).left().color(Color.gray);
         var4.row();
         Image var14 = new Image();
         var14.setSize(340.0F, 240.0F);
         Table var15 = var4.table().get();
         var15.add(var14).size(340.0F, 240.0F).padTop(4.0F).padBottom(4.0F);
         var4.row();
         var4.add("[accent]履带盒 treadRects[]（x/y = 相对中心，width/height = 尺寸；y 为负会自动镜像一份）").left().padTop(6.0F).row();
         Table var16 = new Table();
         ScrollPane var17 = new ScrollPane(var16);
         var17.setScrollingDisabled(true, false);
         var4.add(var17).grow().padTop(2.0F).row();
         Runnable[] var18 = new Runnable[1];
         Pixmap var19 = new Pixmap(340, 240);
         Texture var20 = new Texture(340, 240);
         var14.setDrawable(new TextureRegion(var20));
         Runnable[] var21 = new Runnable[]{
            () -> {
               try {
                  float var6x = parseF(var13.getText(), 8.0F);
                  var8[0] = var6x;
                  ArrayList var7x = new ArrayList();

                  for (byte var8x = 0; var8x + 3 < var11.size(); var8x += 4) {
                     var7x.add(
                        new float[]{
                           parseF(((TextField)var11.get(var8x)).getText(), 0.0F),
                           parseF(((TextField)var11.get(var8x + 1)).getText(), 0.0F),
                           parseF(((TextField)var11.get(var8x + 2)).getText(), 0.0F),
                           parseF(((TextField)var11.get(var8x + 3)).getText(), 0.0F)
                        }
                     );
                  }

                  Pixmap var10x = renderPreview(var7, var6x, var7x, 340, 240, 6.0F, varEngSize, varEngOff, var1.has("engines"));
                  var19.draw(var10x);
                  var20.draw(var19);
                  var10x.dispose();
               } catch (Throwable var9x) {
               }
            }
         };
         BiConsumer<Table, float[]> var22 = (var2x, var3x) -> {
            Table var4x = var2x.table().get();
            TextField var5x = new TextField(fmt(var3x[0]));
            TextField var6x = new TextField(fmt(var3x[1]));
            TextField var7x = new TextField(fmt(var3x[2]));
            TextField var8x = new TextField(fmt(var3x[3]));
            var5x.setMessageText("x");
            var6x.setMessageText("y");
            var7x.setMessageText("宽");
            var8x.setMessageText("高");
            var4x.add(var5x).width(80.0F).height(32.0F).padRight(4.0F);
            var4x.add(var6x).width(80.0F).height(32.0F).padRight(4.0F);
            var4x.add(var7x).width(80.0F).height(32.0F).padRight(4.0F);
            var4x.add(var8x).width(80.0F).height(32.0F).padRight(8.0F);
            B.button(var4x, "删除", "Del", () -> {
               var11.remove(var5x);
               var11.remove(var6x);
               var11.remove(var7x);
               var11.remove(var8x);
               var4x.remove();
               var21[0].run();
            }, 70.0F, 40.0F);
            var2x.row();
            var11.add(var5x);
            var11.add(var6x);
            var11.add(var7x);
            var11.add(var8x);

            for (TextField var12x : new TextField[]{var5x, var6x, var7x, var8x}) {
               var12x.changed(() -> var21[0].run());
            }
         };
         var18[0] = () -> {
            for (float[] var4x : var10) {
               var22.accept(var16, var4x);
            }
         };
         var16.clearChildren();
         var18[0].run();
         if (var10.isEmpty()) {
            var16.add("[lightgray]（还没有履带盒；轮式/悬浮单位不需要，坦克/履带单位才要）[]").left().pad(6.0F).row();
         }

         Table var23 = var4.table().get();
         B.button(var23, "+ 添加履带盒", "Add Tread", () -> {
            var16.clearChildren();
            float[] var4x = new float[]{-18.0F, -8.0F, 34.0F, 8.0F};
            var10.add(var4x);
            var18[0].run();
            var21[0].run();
         }, 150.0F, 44.0F).padRight(8.0F);
         B.button(var23, "重绘预览", "Redraw", () -> var21[0].run(), 120.0F, 44.0F);
         var4.row();
         var13.changed(() -> var21[0].run());
         Table var24 = var4.table().padTop(8.0F).get();
         B.button(var24, "保存", "Save", () -> {
            try {
               float var5x = parseF(var13.getText(), 8.0F);
               var1.remove("hitSize");
               var1.addChild("hitSize", new JsonValue((double)var5x));
            } catch (Throwable var13x) {
            }

            try {
               JsonValue var15x = new JsonValue(ValueType.array);

               for (byte var6x = 0; var6x + 3 < var11.size(); var6x += 4) {
                  float var7x = parseF(((TextField)var11.get(var6x)).getText(), 0.0F);
                  float var8x = parseF(((TextField)var11.get(var6x + 1)).getText(), 0.0F);
                  float var9x = parseF(((TextField)var11.get(var6x + 2)).getText(), 0.0F);
                  float var10x = parseF(((TextField)var11.get(var6x + 3)).getText(), 0.0F);
                  JsonValue var11x = new JsonValue(ValueType.object);
                  var11x.addChild("x", new JsonValue((double)var7x));
                  var11x.addChild("y", new JsonValue((double)var8x));
                  var11x.addChild("width", new JsonValue((double)var9x));
                  var11x.addChild("height", new JsonValue((double)var10x));
                  var15x.addChild(var11x);
               }

               var1.remove("treadRects");
               var1.addChild("treadRects", var15x);
            } catch (Throwable var14x) {
            }

            try {
               Files.write(var0, var1.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
               Vars.ui.showInfoToast("已保存碰撞箱", 2.0F);
               var3.hide();
            } catch (Exception var12x) {
               Vars.ui.showInfo("保存失败: " + var12x);
            }
         }, 120.0F, 46.0F).padRight(8.0F);
         B.button(var24, "取消", "Cancel", var3::hide, 110.0F, 46.0F);
         var3.addCloseButton();
         var3.show();
         var21[0].run();
      }
   }

   static Pixmap renderPreview(CollisionBoxUI.SpriteRef var0, float var1, List<float[]> var2, int var3, int var4, float var5, float engineSize, float engineOffset, boolean hasEngines) {
      Pixmap var6 = new Pixmap(var3, var4);
      var6.fill(Color.rgba8888(0.08F, 0.08F, 0.1F, 1.0F));
      float var7 = (float)var3 / 2.0F;
      float var8 = (float)var4 / 2.0F;
      int var9 = Color.rgba8888(0.16F, 0.16F, 0.18F, 1.0F);
      float var10 = 0.0F;

      while (var10 <= (float)var3) {
         line(var6, var10, 0.0F, var10, (float)var4, var9);
         var10 += 4.0F * var5;
      }

      for (float var21 = 0.0F; var21 <= (float)var4; var21 += 4.0F * var5) {
         line(var6, 0.0F, var21, (float)var3, var21, var9);
      }

      // 贴图按原尺寸 1:1 显示（维持原视觉）；框/光点/履带比例 s = 6 × 贴图尺寸/192（与贴图大小成正比，192px 基准时保持原 6px/单位 的直观大小）
      float s = var5;
      if (var0 != null && var0.pixmap != null && !var0.pixmap.isDisposed()) {
         try {
            Pixmap var22 = var0.pixmap;
            int var11 = var22.getWidth();
            int var12 = var22.getHeight();
            s = var5 * (float)Math.max(var11, var12) / 192.0F;
            s = Math.max(3.0F, Math.min(10.0F, s));
            float var13 = var7 - (float)var11 / 2.0F;
            float var14 = var8 - (float)var12 / 2.0F;

            for (int var15 = 0; var15 < var12; var15++) {
               for (int var16 = 0; var16 < var11; var16++) {
                  int var17 = var22.get(var16, var15);
                  if ((var17 & 0xFF) >= 12) {
                     int var18 = (int)(var13 + (float)var16);
                     int var19 = (int)(var14 + (float)var15);
                     if (var18 >= 0 && var18 < var3 && var19 >= 0 && var19 < var4) {
                        px4(var6, var18, var19, var17);
                     }
                  }
               }
            }
         } catch (Throwable var20) {
         }
      }

      float[] var23 = hitBoxScreen(var1, var7, var8, s);
      int var24 = Color.rgba8888(0.3F, 0.95F, 0.35F, 1.0F);
      line(var6, var23[0], var23[1], var23[0] + var23[2], var23[1], var24);
      line(var6, var23[0], var23[1] + var23[3], var23[0] + var23[2], var23[1] + var23[3], var24);
      line(var6, var23[0], var23[1], var23[0], var23[1] + var23[3], var24);
      line(var6, var23[0] + var23[2], var23[1], var23[0] + var23[2], var23[1] + var23[3], var24);
      int var25 = Color.rgba8888(0.25F, 0.85F, 0.95F, 1.0F);
      int var26 = Color.rgba8888(0.16F, 0.5F, 0.6F, 1.0F);

      for (float[] var29 : expandTreads(var2)) {
         float[] var30 = rectToScreen(var29[0], var29[1], var29[2], var29[3], var7, var8, s);
         int var31 = var29[4] > 0.5F ? var25 : var26;
         line(var6, var30[0], var30[1], var30[0] + var30[2], var30[1], var31);
         line(var6, var30[0], var30[1] + var30[3], var30[0] + var30[2], var30[1] + var30[3], var31);
         line(var6, var30[0], var30[1], var30[0], var30[1] + var30[3], var31);
         line(var6, var30[0] + var30[2], var30[1], var30[0] + var30[2], var30[1] + var30[3], var31);
      }

      // 引擎光点：仅老内容（只有 engineOffset/engineSize、无 engines[]）才画。
      // 11/15 夜修正：引擎火焰是原版运行时脉冲圆（UnitEngine.draw），不再用透明色隐藏，engineSize 仍只表示尾焰宽度。
      if (engineSize > 0.0F && !hasEngines) {
         int var27 = Color.rgba8888(0.9F, 0.55F, 0.15F, 1.0F);
         int var28 = (int)(var7 - engineOffset * s);
         int var29 = Math.max(2, Math.round(engineSize * s));
         if (var28 < 0) {
            var28 = 0;
         } else if (var28 >= var3) {
            var28 = var3 - 1;
         }

         var6.fillCircle(var28, (int)var8, var29, var27);
      }

      int var33 = Color.rgba8888(0.9F, 0.9F, 0.9F, 1.0F);
      line(var6, var7 - 6.0F, var8, var7 + 6.0F, var8, var33);
      line(var6, var7, var8 - 6.0F, var7, var8 + 6.0F, var33);
      return var6;
   }

   static void line(Pixmap var0, float var1, float var2, float var3, float var4, int var5) {
      int var6 = Math.round(var1);
      int var7 = Math.round(var2);
      int var8 = Math.round(var3);
      int var9 = Math.round(var4);
      int var10 = Math.abs(var8 - var6);
      int var11 = Math.abs(var9 - var7);
      int var12 = var6 < var8 ? 1 : -1;
      int var13 = var7 < var9 ? 1 : -1;
      int var14 = var10 - var11;
      int var15 = 0;

      while (var15++ < 20000) {
         if (var6 >= 0 && var6 < var0.getWidth() && var7 >= 0 && var7 < var0.getHeight()) {
            px4(var0, var6, var7, var5);
         }

         if (var6 == var8 && var7 == var9) {
            break;
         }

         int var16 = 2 * var14;
         if (var16 > -var11) {
            var14 -= var11;
            var6 += var12;
         }

         if (var16 < var10) {
            var14 += var10;
            var7 += var13;
         }
      }
   }

   static void px4(Pixmap var0, int var1, int var2, int var3) {
      int var4 = var3 & 0xFF;
      if (var4 != 0) {
         if (var4 == 255) {
            var0.set(var1, var2, var3);
         } else {
            int var5 = var0.get(var1, var2);
            int var6 = var5 & 0xFF;
            float var7 = (float)var4 / 255.0F;
            float var8 = (float)var6 / 255.0F;
            float var9 = var7 + var8 * (1.0F - var7);
            if (!(var9 <= 0.0F)) {
               int var10 = var3 >>> 24 & 0xFF;
               int var11 = var3 >>> 16 & 0xFF;
               int var12 = var3 >>> 8 & 0xFF;
               int var13 = var5 >>> 24 & 0xFF;
               int var14 = var5 >>> 16 & 0xFF;
               int var15 = var5 >>> 8 & 0xFF;
               int var16 = Math.round(((float)var10 * var7 + (float)var13 * var8 * (1.0F - var7)) / var9);
               int var17 = Math.round(((float)var11 * var7 + (float)var14 * var8 * (1.0F - var7)) / var9);
               int var18 = Math.round(((float)var12 * var7 + (float)var15 * var8 * (1.0F - var7)) / var9);
               int var19 = Math.round(var9 * 255.0F);
               var0.set(var1, var2, clamp(var16) << 24 | clamp(var17) << 16 | clamp(var18) << 8 | clamp(var19));
            }
         }
      }
   }

   static int clamp(int var0) {
      return var0 < 0 ? 0 : (var0 > 255 ? 255 : var0);
   }

   static CollisionBoxUI.SpriteRef loadSprite(Path var0, String var1) {
      CollisionBoxUI.SpriteRef var2 = new CollisionBoxUI.SpriteRef();

      try {
         AtlasRegion var3 = Core.atlas.find(var1);
         if (var3 != null && var3.found()) {
            var2.region = var3;
            return var2;
         }
      } catch (Throwable var11) {
      }

      for (String var6 : new String[]{"sprites/units/", "sprites/"}) {
         Path var7 = var0.resolve(var6 + var1 + ".png");
         if (Files.exists(var7)) {
            try {
               Pixmap var8 = new Pixmap(var7.toString());
               Texture var9 = new Texture(var8);
               var2.region = new TextureRegion(var9);
               var2.pixmap = var8;
               return var2;
            } catch (Throwable var12) {
            }
         }
      }

      try {
         Pixmap var14 = PaintUI.vanillaPixmap(var1);
         if (var14 != null) {
            var2.region = new TextureRegion(new Texture(var14));
            var2.pixmap = var14;
            return var2;
         }
      } catch (Throwable var10) {
      }

      return null;
   }

   static float parseF(String var0, float var1) {
      try {
         if (var0 == null) {
            return var1;
         } else {
            String var2 = var0.trim();
            return var2.isEmpty() ? var1 : Float.parseFloat(var2);
         }
      } catch (Throwable var3) {
         return var1;
      }
   }

   static String fmt(float var0) {
      return (double)var0 == Math.rint((double)var0) ? String.valueOf((long)var0) : String.valueOf(var0);
   }

   static final class SpriteRef {
      TextureRegion region;
      Pixmap pixmap;
   }
}
