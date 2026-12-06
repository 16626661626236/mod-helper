package newtest;

import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.math.geom.Vec2;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.style.Drawable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.TextField;
import arc.scene.ui.Label.LabelStyle;
import arc.scene.ui.layout.Table;
import arc.scene.ui.layout.WidgetGroup;
import arc.util.serialization.JsonValue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import mindustry.Vars;
import mindustry.ui.Fonts;
import mindustry.ui.dialogs.BaseDialog;

public class SpriteTransformUI {
   static final float CW = 460.0F;
   static final float CH = 320.0F;
   static final float MIN_S = 0.25F;
   static final float MAX_S = 8.0F;
   static final float MAX_OFF = 200.0F;

   public static void show(ModState var0, Path var1, JsonValue var2, String var3, Runnable var4) {
      try {
         Path var5 = ModManager.projectRoot(var0);
         if (var5 == null) {
            var5 = var1.getParent().getParent().getParent();
         }

         Path var6 = var5.resolve("sprites").resolve(var3 + ".png");
         Path var7 = var6.resolveSibling(var6.getFileName() + ".orig");
         if (!Files.exists(var6)) {
            Pixmap var8 = null;

            try {
               var8 = PaintUI.vanillaPixmap(var3);
            } catch (Throwable var31) {
            }

            if (var8 == null) {
               Vars.ui.showInfoToast("该贴图未导入工程（sprites/" + var3 + ".png），请先点\"导入\"", 2.5F);
               return;
            }

            Files.createDirectories(var6.getParent());
            PixmapIO.writePng(new Fi(var6.toFile()), var8);
            var8.dispose();
         }

         final SpriteTransformUI.St var33 = new SpriteTransformUI.St();
         var33.root = var2;
         var33.tex = var3;
         var33.sp = var6;
         var33.orig = var7;
         var33.onSaveAll = var4;
         syncOrigWithPng(var6, var7);
         var33.sx = clampNum(var2.getFloat("spriteScaleX", 1.0F), 0.25F, 8.0F);
         var33.sy = clampNum(var2.getFloat("spriteScaleY", 1.0F), 0.25F, 8.0F);
         var33.rot = clampRot(var2.getFloat("spriteRotation", 0.0F));
         var33.ox = clampNum(var2.getFloat("spriteOffsetX", 0.0F), -200.0F, 200.0F);
         var33.oy = clampNum(var2.getFloat("spriteOffsetY", 0.0F), -200.0F, 200.0F);
         var33.src = new Pixmap((Files.exists(var7) ? var7 : var6).toString());
         var33.sw = var33.src.getWidth();
         var33.sh = var33.src.getHeight();
         if (var33.sw <= 0 || var33.sh <= 0) {
            Vars.ui.showInfoToast("贴图读取失败: " + var6, 2.5F);
            return;
         }

         BaseDialog var9 = new BaseDialog("主体贴图变换 - " + var3);
         var9.setFillParent(true);
         Table var10 = new Table();
         var9.cont.add(var10).grow();
         var10.add("主体贴图变换 Body Transform  (" + var3 + ".png)").center().padTop(8.0F);
         var10.row();
         var33.status = new Label("", new LabelStyle(Fonts.def, Color.yellow));
         var10.add(var33.status).left().padTop(6.0F).padLeft(12.0F).padBottom(2.0F);
         var10.row();
         final WidgetGroup var11 = new WidgetGroup();
         var11.setSize(460.0F, 320.0F);
         Pixmap var12 = new Pixmap(8, 8);

         for (int var13 = 0; var13 < 8; var13++) {
            for (int var14 = 0; var14 < 8; var14++) {
               boolean var15 = (var14 + var13 & 1) == 0;
               var12.setRaw(var14, var13, var15 ? Color.rgba8888(0.16F, 0.16F, 0.18F, 1.0F) : Color.rgba8888(0.22F, 0.22F, 0.24F, 1.0F));
            }
         }

         Image var34 = new Image(new TextureRegionDrawable(new TextureRegion(new Texture(var12))));
         var34.setSize(460.0F, 320.0F);
         var11.addChild(var34);
         TextureRegion var35 = new TextureRegion(new Texture(var33.src));
         Image var36 = new Image(var35);
         var11.addChild(var36);
         Image var16 = new Image(rectDrawable());
         Image var17 = new Image(rectDrawable());
         Image var18 = new Image(ringDrawable());
         var11.addChild(var16);
         var11.addChild(var17);
         var11.addChild(var18);
         final Runnable[] var19 = new Runnable[1];
         Runnable var20 = () -> {
            float var5x = Math.min(210.0F / (float)var33.sw, 200.0F / (float)var33.sh) * 0.9F;
            if (var5x < 0.1F) {
               var5x = 0.1F;
            }

            var33.disp = var5x;
            float var6x = (float)var33.sw * var5x;
            float var7x = (float)var33.sh * var5x;
            var33.cx0 = 230.0F + var33.ox * var5x;
            var33.cy0 = 160.0F + var33.oy * var5x;
            var36.setSize(var6x, var7x);
            var36.setOrigin(var6x / 2.0F, var7x / 2.0F);
            var36.setScale(var33.sx, var33.sy);
            var36.setRotation(-var33.rot);
            var36.setPosition(var33.cx0 - var6x / 2.0F, var33.cy0 - var7x / 2.0F);
            float var8x = var6x * var33.sx;
            float var9x = var7x * var33.sy;
            var16.setSize(24.0F, 24.0F);
            var16.setPosition(var33.cx0 + var8x / 2.0F - 12.0F, var33.cy0 - 12.0F);
            var17.setSize(24.0F, 24.0F);
            var17.setPosition(var33.cx0 - 12.0F, var33.cy0 - var9x / 2.0F - 12.0F);
            var18.setSize(40.0F, 40.0F);
            var18.setPosition(var33.cx0 + var8x / 2.0F - 20.0F, var33.cy0 - var9x / 2.0F - 40.0F);
            var33.status
               .setText("X偏移:" + fmt1(var33.ox) + "  Y偏移:" + fmt1(var33.oy) + "  缩放:" + fmt1(var33.sx) + "x" + fmt1(var33.sy) + "  旋转:" + fmt1(var33.rot) + "°");
            if (var33.fX != null) {
               var33.fX.setText(fmt1(var33.ox));
               var33.fY.setText(fmt1(var33.oy));
            }

            if (var33.fSX != null) {
               var33.fSX.setText(fmt1(var33.sx));
               var33.fSY.setText(fmt1(var33.sy));
            }

            if (var33.fRot != null) {
               var33.fRot.setText(fmt1(var33.rot));
            }
         };
         var19[0] = var20;
         var36.addListener(new InputListener() {
            boolean drag = false;
            float lastX = 0.0F;
            float lastY = 0.0F;

            @Override
            public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               if (var5 != KeyCode.mouseLeft) {
                  return false;
               } else {
                  this.drag = true;
                  this.lastX = var1.stageX;
                  this.lastY = var1.stageY;
                  return true;
               }
            }

            @Override
            public void touchDragged(InputEvent var1, float var2, float var3, int var4) {
               if (this.drag) {
                  float var5 = 1.0F / Math.max(0.1F, var33.disp);
                  var33.ox = SpriteTransformUI.clampNum(var33.ox + (var1.stageX - this.lastX) * var5, -200.0F, 200.0F);
                  var33.oy = SpriteTransformUI.clampNum(var33.oy + (var1.stageY - this.lastY) * var5, -200.0F, 200.0F);
                  this.lastX = var1.stageX;
                  this.lastY = var1.stageY;
                  var19[0].run();
               }
            }

            @Override
            public void touchUp(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               this.drag = false;
            }
         });
         var16.addListener(new InputListener() {
            boolean drag = false;
            float lastX = 0.0F;

            @Override
            public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               if (var5 != KeyCode.mouseLeft) {
                  return false;
               } else {
                  this.drag = true;
                  this.lastX = var1.stageX;
                  return true;
               }
            }

            @Override
            public void touchDragged(InputEvent var1, float var2, float var3, int var4) {
               if (this.drag) {
                  var33.sx = SpriteTransformUI.clampNum(var33.sx + (var1.stageX - this.lastX) * 0.02F, 0.25F, 8.0F);
                  this.lastX = var1.stageX;
                  var19[0].run();
               }
            }

            @Override
            public void touchUp(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               this.drag = false;
            }
         });
         var17.addListener(new InputListener() {
            boolean drag = false;
            float lastY = 0.0F;

            @Override
            public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               if (var5 != KeyCode.mouseLeft) {
                  return false;
               } else {
                  this.drag = true;
                  this.lastY = var1.stageY;
                  return true;
               }
            }

            @Override
            public void touchDragged(InputEvent var1, float var2, float var3, int var4) {
               if (this.drag) {
                  var33.sy = SpriteTransformUI.clampNum(var33.sy - (var1.stageY - this.lastY) * 0.02F, 0.25F, 8.0F);
                  this.lastY = var1.stageY;
                  var19[0].run();
               }
            }

            @Override
            public void touchUp(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               this.drag = false;
            }
         });
         var18.addListener(new InputListener() {
            boolean drag = false;

            @Override
            public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               if (var5 != KeyCode.mouseLeft) {
                  return false;
               } else {
                  this.drag = true;
                  return true;
               }
            }

            @Override
            public void touchDragged(InputEvent var1, float var2, float var3, int var4) {
               if (this.drag) {
                  Vec2 var5 = var11.stageToLocalCoordinates(new Vec2(var1.stageX, var1.stageY));
                  float var6 = var5.x - var33.cx0;
                  float var7 = var5.y - var33.cy0;
                  var33.rot = SpriteTransformUI.clampRot((float)Math.toDegrees(Math.atan2((double)(-var7), (double)var6)));
                  var19[0].run();
               }
            }

            @Override
            public void touchUp(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               this.drag = false;
            }
         });
         var10.add(var11).center().padTop(4.0F);
         var10.row();
         var33.fX = field();
         var33.fY = field();
         var33.fSX = field();
         var33.fSY = field();
         var33.fRot = field();
         var33.fX.changed(() -> {
            var33.ox = clampNum(parseF(var33.fX.getText(), var33.ox), -200.0F, 200.0F);
            var19[0].run();
         });
         var33.fY.changed(() -> {
            var33.oy = clampNum(parseF(var33.fY.getText(), var33.oy), -200.0F, 200.0F);
            var19[0].run();
         });
         var33.fSX.changed(() -> {
            var33.sx = clampNum(parseF(var33.fSX.getText(), var33.sx), 0.25F, 8.0F);
            var19[0].run();
         });
         var33.fSY.changed(() -> {
            var33.sy = clampNum(parseF(var33.fSY.getText(), var33.sy), 0.25F, 8.0F);
            var19[0].run();
         });
         var33.fRot.changed(() -> {
            var33.rot = clampRot(parseF(var33.fRot.getText(), var33.rot));
            var19[0].run();
         });
         Table var21 = new Table();
         var21.add("位置X").left().padRight(14.0F);
         var21.add("位置Y").left().padRight(14.0F);
         var21.add("缩放X").left().padRight(14.0F);
         var21.add("缩放Y").left().padRight(14.0F);
         var21.add("旋转°").left();
         var21.row();
         var21.add(var33.fX).width(70.0F).height(34.0F).padRight(8.0F);
         var21.add(var33.fY).width(70.0F).height(34.0F).padRight(8.0F);
         var21.add(var33.fSX).width(70.0F).height(34.0F).padRight(8.0F);
         var21.add(var33.fSY).width(70.0F).height(34.0F).padRight(8.0F);
         var21.add(var33.fRot).width(70.0F).height(34.0F);
         var10.add(var21).center().padTop(6.0F);
         var10.row();
         var10.add("提示: 拖动贴图=移动; 右侧/上方方框=缩放; 右上角圆环=旋转; 位置X/Y 单位px (范围±200)").center().color(Color.lightGray).wrap().padTop(4.0F);
         var10.row();
         Runnable[] var22 = new Runnable[1];
         Runnable var23 = () -> {
            try {
               if (!Files.exists(var33.orig)) {
                  Files.copy(var33.sp, var33.orig, StandardCopyOption.REPLACE_EXISTING);
               }

               Pixmap var1x = new Pixmap(var33.orig.toString());
               Pixmap var2x = transformPixmapOffset(var1x, var33.sx, var33.sy, var33.rot, Math.round(var33.ox), Math.round(var33.oy));
               PixmapIO.writePng(new Fi(var33.sp.toFile()), var2x);
               var1x.dispose();
               var2x.dispose();
            } catch (Throwable var3x) {
               Vars.ui.showInfoToast("烘焙失败: " + var3x, 2.5F);
            }
         };
         var22[0] = var23;
         Runnable var24 = () -> {
            if (var33.fSX != null) {
               var33.sx = clampNum(parseF(var33.fSX.getText(), var33.sx), 0.25F, 8.0F);
            }

            if (var33.fSY != null) {
               var33.sy = clampNum(parseF(var33.fSY.getText(), var33.sy), 0.25F, 8.0F);
            }

            if (var33.fRot != null) {
               var33.rot = clampRot(parseF(var33.fRot.getText(), var33.rot));
            }

            if (var33.fX != null) {
               var33.ox = clampNum(parseF(var33.fX.getText(), var33.ox), -200.0F, 200.0F);
            }

            if (var33.fY != null) {
               var33.oy = clampNum(parseF(var33.fY.getText(), var33.oy), -200.0F, 200.0F);
            }
         };
         Runnable var25 = () -> {
            putOrRemove(var33.root, "spriteOffsetX", var33.ox, 0.0F);
            putOrRemove(var33.root, "spriteOffsetY", var33.oy, 0.0F);
            putOrRemove(var33.root, "spriteScaleX", var33.sx, 1.0F);
            putOrRemove(var33.root, "spriteScaleY", var33.sy, 1.0F);
            putOrRemove(var33.root, "spriteRotation", var33.rot, 0.0F);
         };
         boolean[] var26 = new boolean[]{var33.sx != 1.0F || var33.sy != 1.0F || var33.rot != 0.0F || var33.ox != 0.0F || var33.oy != 0.0F};
         Runnable[] var27 = new Runnable[1];
         Runnable var28 = () -> {
            var24.run();
            if (var33.sx == 1.0F && var33.sy == 1.0F && var33.rot == 0.0F && var33.ox == 0.0F && var33.oy == 0.0F) {
               Vars.ui.showInfoToast("当前无变换，无需应用", 1.5F);
            } else {
               var22[0].run();
               var25.run();
               Vars.ui.showInfoToast("已应用变换并写回贴图（点\"保存并返回\"持久化参数）", 2.0F);
            }
         };
         var27[0] = var28;
         Runnable var29 = () -> {
            var24.run();
            if (var33.sx != 1.0F || var33.sy != 1.0F || var33.rot != 0.0F || var33.ox != 0.0F || var33.oy != 0.0F) {
               var22[0].run();
            }

            var25.run();
            if (var33.onSaveAll != null) {
               var33.onSaveAll.run();
            }

            var9.hide();
         };
         Table var30 = new Table();
         B.button(var30, "应用变换", "Apply", () -> var27[0].run(), 120.0F, 46.0F).padRight(10.0F);
         B.button(var30, "保存并返回", "Save & Back", var29, 140.0F, 46.0F).padRight(10.0F);
         B.button(var30, "← 返回", "Back", () -> {
            BaseDialog var2x = new BaseDialog("未保存的修改");
            var2x.cont.add("保存并返回吗？（写入变换参数到 json）").padBottom(12.0F);
            var2x.cont.row();
            B.button(var2x.cont, "保存并返回", "Save & Back", () -> {
               var29.run();
               var2x.hide();
            }, 140.0F, 50.0F).padRight(10.0F);
            B.button(var2x.cont, "不保存返回", "Discard", () -> {
               var2x.hide();
               var9.hide();
            }, 130.0F, 50.0F).padRight(10.0F);
            B.button(var2x.cont, "取消", "Cancel", () -> var2x.hide(), 100.0F, 50.0F);
            var2x.show();
         }, 95.0F, 46.0F);
         var10.add(var30).center().padTop(10.0F);
         var9.addCloseButton();
         var19[0].run();
         var9.show();
      } catch (Throwable var32) {
         Vars.ui.showInfoToast("变换编辑器无法打开: " + var32, 3.0F);
      }
   }

   public static void syncOrigWithPng(Path var0, Path var1) {
      if (Files.exists(var1)) {
         try {
            Pixmap var2 = new Pixmap(var0.toString());
            Pixmap var3 = new Pixmap(var1.toString());
            boolean var4 = var2.getWidth() == var3.getWidth() && var2.getHeight() == var3.getHeight();
            if (var4) {
               label41:
               for (int var5 = 0; var5 < var2.getHeight(); var5++) {
                  for (int var6 = 0; var6 < var2.getWidth(); var6++) {
                     if (var2.getRaw(var6, var5) != var3.getRaw(var6, var5)) {
                        var4 = false;
                        break label41;
                     }
                  }
               }
            }

            var2.dispose();
            var3.dispose();
            if (!var4) {
               Files.deleteIfExists(var1);
            }
         } catch (Throwable var7) {
         }
      }
   }

   public static void clearTransformOnImport(JsonValue var0, Path var1) {
      try {
         if (var0 != null) {
            var0.remove("spriteOffsetX");
            var0.remove("spriteOffsetY");
            var0.remove("spriteScaleX");
            var0.remove("spriteScaleY");
            var0.remove("spriteRotation");
         }
      } catch (Throwable var4) {
      }

      if (var1 != null) {
         try {
            Files.deleteIfExists(var1);
         } catch (Throwable var3) {
         }
      }
   }

   public static Pixmap transformPixmapOffset(Pixmap var0, float var1, float var2, float var3, int var4, int var5) {
      int var6 = var0.getWidth();
      int var7 = var0.getHeight();
      int var8 = Math.max(1, Math.round((float)var6 * var1) + 2 * Math.abs(var4));
      int var9 = Math.max(1, Math.round((float)var7 * var2) + 2 * Math.abs(var5));
      Pixmap var10 = new Pixmap(var8, var9);
      float var11 = (float)var8 / 2.0F + (float)var4;
      float var12 = (float)var9 / 2.0F + (float)var5;
      float var13 = (float)var6 / 2.0F;
      float var14 = (float)var7 / 2.0F;

      for (int var15 = 0; var15 < var9; var15++) {
         for (int var16 = 0; var16 < var8; var16++) {
            int[] var17 = AmmoEditorUI.transformSrc((float)var16, (float)var15, var11, var12, var13, var14, var1, var2, var3);
            int var18 = 0;
            if (var17[0] >= 0 && var17[0] < var6 && var17[1] >= 0 && var17[1] < var7) {
               var18 = var0.getRaw(var17[0], var17[1]);
            }

            var10.setRaw(var16, var15, var18);
         }
      }

      return var10;
   }

   static String fmt1(float var0) {
      float var1 = (float)Math.round(var0 * 10.0F) / 10.0F;
      return var1 == (float)((int)var1) ? String.valueOf((int)var1) : String.valueOf(var1);
   }

   static float clampRot(float var0) {
      return Math.max(-360.0F, Math.min(360.0F, var0));
   }

   static float clampNum(float var0, float var1, float var2) {
      return Math.max(var1, Math.min(var2, var0));
   }

   static float parseF(String var0, float var1) {
      try {
         return Float.parseFloat(var0.trim());
      } catch (Throwable var3) {
         return var1;
      }
   }

   static void putOrRemove(JsonValue var0, String var1, float var2, float var3) {
      try {
         if (var2 != var3) {
            JsonValue var4 = var0.get(var1);
            if (var4 != null) {
               var4.set((double)var2, null);
            } else {
               var0.addChild(var1, new JsonValue((double)var2));
            }
         } else {
            var0.remove(var1);
         }
      } catch (Throwable var5) {
      }
   }

   static TextField field() {
      TextField var0 = new TextField("0");
      var0.setFilter((var0x, var1) -> Character.isDigit(var1) || var1 == '-' || var1 == '.');
      return var0;
   }

   static Drawable rectDrawable() {
      Pixmap var0 = new Pixmap(24, 24);

      for (int var1 = 0; var1 < 24; var1++) {
         for (int var2 = 0; var2 < 24; var2++) {
            boolean var3 = var2 <= 1 || var2 >= 22 || var1 <= 1 || var1 >= 22;
            var0.setRaw(var2, var1, var3 ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
         }
      }

      return new TextureRegionDrawable(new TextureRegion(new Texture(var0)));
   }

   static Drawable ringDrawable() {
      Pixmap var0 = new Pixmap(40, 40);

      for (int var1 = 0; var1 < 40; var1++) {
         for (int var2 = 0; var2 < 40; var2++) {
            float var3 = (float)Math.sqrt((double)(((float)var2 - 19.5F) * ((float)var2 - 19.5F) + ((float)var1 - 19.5F) * ((float)var1 - 19.5F)));
            var0.setRaw(var2, var1, var3 >= 14.0F && var3 <= 19.0F ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
         }
      }

      return new TextureRegionDrawable(new TextureRegion(new Texture(var0)));
   }

   static final class St {
      float sx = 1.0F;
      float sy = 1.0F;
      float rot = 0.0F;
      float ox = 0.0F;
      float oy = 0.0F;
      JsonValue root;
      String tex;
      Path sp;
      Path orig;
      Runnable onSaveAll;
      TextField fX;
      TextField fY;
      TextField fSX;
      TextField fSY;
      TextField fRot;
      Label status;
      Pixmap src;
      int sw;
      int sh;
      float disp;
      float cx0;
      float cy0;
   }
}
