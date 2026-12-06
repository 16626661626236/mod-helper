package newtest;

import arc.files.Fi;
import arc.func.Cons;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.Texture.TextureFilter;
import arc.graphics.g2d.TextureRegion;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.Image;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Scaling;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class AnimEffectUI {
   static final AnimEffectUI.Preset[] PRESETS = new AnimEffectUI.Preset[]{
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "爆炸扩散 Explosion";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=ffaa33", "rings=2", "radius=1.0"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "ffaa33");
            int var8 = Math.max(1, (int)AnimEffectUI.num(var6, "rings", 2.0F));
            float var9 = var5 * 1.9F * AnimEffectUI.num(var6, "radius", 1.0F);

            for (int var10 = 0; var10 < var8; var10++) {
               float var11 = Math.min(1.0F, var4 + (float)var10 * 0.18F);
               float var12 = var9 * 0.5F * var11;
               float var13 = 1.0F - var11;
               AnimEffectUI.ring(var1, var2, var3, var12, Math.max(1.0F, var5 * 0.06F * (1.0F - var11)), var7, var13 * 0.75F);
               if (var10 == 0) {
                  AnimEffectUI.fillCircle(var1, var2, var3, var12 * 0.42F, Color.white, var13 * var13 * 0.85F);
               }
            }
         }

         @Override
         public String jsCode() {
            return "// 爆炸扩散\nEffect explode = new Effect(30f, 200f, e -> {\n  Draw.color(Color.valueOf(\"ffaa33\"), (1f - e.fin()) * 0.75f);\n  Lines.stroke(4f * (1f - e.fin()) + 1f);\n  Lines.circle(e.x, e.y, 100f * e.fin());\n  Fill.circle(e.x, e.y, 40f * e.fin() * 0.8f);\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "冲击环 Shockwave";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=ffffff", "thickness=3"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "ffffff");
            float var8 = AnimEffectUI.num(var6, "thickness", 3.0F);
            float var9 = 1.0F - var4;
            AnimEffectUI.ring(var1, var2, var3, var5 * var4, var8 * (0.3F + var9), var7, var9);
            AnimEffectUI.ring(var1, var2, var3, var5 * var4 * 0.86F, 1.0F, var7, var9 * 0.35F);
         }

         @Override
         public String jsCode() {
            return "// 冲击环\nEffect shock = new Effect(25f, 120f, e -> {\n  Draw.color(Color.white, 1f - e.fin());\n  Lines.stroke(3f * (1f - e.fin()) + 1f);\n  Lines.circle(e.x, e.y, 60f * e.fin());\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "火花四溅 Sparks";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=ffdd55", "count=12", "speed=1"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "ffdd55");
            int var8 = Math.max(1, (int)AnimEffectUI.num(var6, "count", 12.0F));
            float var9 = AnimEffectUI.num(var6, "speed", 1.0F);
            float var10 = 1.0F - var4;

            for (int var11 = 0; var11 < var8; var11++) {
               double var12 = (double)var11 * ((Math.PI * 2) / (double)var8) + (double)(var11 % 3) * 0.3;
               float var14 = var5 * var4 * var9 * (1.6F + (float)(var11 % 5) * 0.25F);
               float var15 = var14 * 0.68F;
               float var16 = var2 + (float)Math.cos(var12) * var15;
               float var17 = var3 + (float)Math.sin(var12) * var15;
               float var18 = var2 + (float)Math.cos(var12) * var14;
               float var19 = var3 + (float)Math.sin(var12) * var14;
               AnimEffectUI.line(var1, var16, var17, var18, var19, Math.max(1.0F, var5 * 0.05F), var7, var10);
               AnimEffectUI.fillCircle(var1, var18, var19, Math.max(1.0F, var5 * 0.035F * var10), var7, var10);
            }
         }

         @Override
         public String jsCode() {
            return "// 火花四溅\nEffect sparks = new Effect(20f, e -> {\n  Draw.color(Color.valueOf(\"ffdd55\"), 1f - e.fin());\n  for(int i = 0; i < 12; i++){\n    Lines.lineAngle(e.x, e.y, i * 360f/12f, 40f * e.fin());\n  }\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "激光脉冲 Laser Pulse";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=ff5555", "width=6"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "ff5555");
            float var8 = AnimEffectUI.num(var6, "width", 6.0F);
            float var9 = (float)Math.sin(Math.PI * (double)Math.min(1.0F, var4 * 1.6F));
            float var10 = var3 - var5 * 0.5F;
            float var11 = var3 + var5 * 0.5F;
            float var12 = 1.0F - var4 * 0.8F;
            AnimEffectUI.line(var1, var2, var10, var2, var11, var8 * var9, var7, var12 * 0.5F);
            AnimEffectUI.line(var1, var2, var10, var2, var11, var8 * 0.6F * var9, var7, var12 * 0.8F);
            AnimEffectUI.line(var1, var2, var10, var2, var11, Math.max(1.0F, var8 * 0.28F * var9), Color.white, var12);
         }

         @Override
         public String jsCode() {
            return "// 激光脉冲\nEffect pulse = new Effect(18f, e -> {\n  Draw.color(Color.valueOf(\"ff5555\"));\n  Fill.rect(e.x, e.y, 6f, 90f * Mathf.sin(Mathf.PI * e.fin()));\n  Draw.color(Color.white);\n  Fill.rect(e.x, e.y, 2f, 90f * Mathf.sin(Mathf.PI * e.fin()));\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "治疗波 Heal Wave";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=98ffa9", "rings=3"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "98ffa9");
            int var8 = Math.max(1, (int)AnimEffectUI.num(var6, "rings", 3.0F));

            for (int var9 = 0; var9 < var8; var9++) {
               float var10 = var4 - (float)var9 * 0.22F;
               if (!(var10 <= 0.0F)) {
                  AnimEffectUI.ring(var1, var2, var3, var5 * var10, Math.max(1.0F, var5 * 0.05F), var7, (1.0F - var10) * (1.0F - (float)var9 * 0.2F) * 0.9F);
               }
            }

            float var11 = 1.0F - var4;
            AnimEffectUI.line(var1, var2 - var5 * 0.16F, var3, var2 + var5 * 0.16F, var3, Math.max(1.0F, var5 * 0.05F), var7, var11);
            AnimEffectUI.line(var1, var2, var3 - var5 * 0.16F, var2, var3 + var5 * 0.16F, Math.max(1.0F, var5 * 0.05F), var7, var11);
         }

         @Override
         public String jsCode() {
            return "// 治疗波\nEffect heal = new Effect(30f, 100f, e -> {\n  Draw.color(Color.valueOf(\"98ffa9\"), 1f - e.fin());\n  Lines.stroke(3f);\n  Lines.circle(e.x, e.y, 50f * e.fin());\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "闪电 Lightning";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=99ddff", "segments=6"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "99ddff");
            int var8 = Math.max(2, (int)AnimEffectUI.num(var6, "segments", 6.0F));
            float var9 = 1.0F - var4 * 0.6F;
            float var10 = var3 - var5 * 0.45F;
            float var11 = var3 + var5 * 0.45F;
            float var12 = var2;
            float var13 = var10;

            for (int var14 = 1; var14 <= var8; var14++) {
               float var15 = (float)var14 / (float)var8;
               float var16 = var2 + (float)Math.sin((double)((float)var14 * 2.7F + var4 * 6.0F)) * var5 * 0.14F * (1.0F - Math.abs(var15 - 0.5F) * 1.2F);
               float var17 = var10 + (var11 - var10) * var15;
               AnimEffectUI.line(var1, var12, var13, var16, var17, var5 * 0.09F, var7, var9 * 0.5F);
               AnimEffectUI.line(var1, var12, var13, var16, var17, Math.max(1.0F, var5 * 0.035F), Color.white, var9);
               var12 = var16;
               var13 = var17;
            }
         }

         @Override
         public String jsCode() {
            return "// 闪电\nEffect bolt = new Effect(12f, e -> {\n  Draw.color(Color.valueOf(\"99ddff\"));\n  for(int i = 0; i < 6; i++){\n    Lines.lineAngle(e.x, e.y, 90f + Mathf.range(20f), 40f);\n  }\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "烟雾 Smoke";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=888888", "count=5"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "888888");
            int var8 = Math.max(1, (int)AnimEffectUI.num(var6, "count", 5.0F));
            float var9 = (1.0F - var4) * 0.7F;

            for (int var10 = 0; var10 < var8; var10++) {
               float var11 = ((float)var10 - (float)(var8 - 1) / 2.0F) * var5 * 0.18F;
               float var12 = var5 * 0.5F * var4 * (0.7F + (float)(var10 % 3) * 0.15F);
               float var13 = var5 * (0.12F + var4 * 0.22F) * (0.8F + (float)(var10 % 3) * 0.12F);
               AnimEffectUI.fillCircle(var1, var2 + var11, var3 + var12, var13, var7, var9 * (1.0F - (float)var10 * 0.08F));
            }
         }

         @Override
         public String jsCode() {
            return "// 烟雾\nEffect smoke = new Effect(40f, e -> {\n  Draw.color(Color.gray, (1f - e.fin()) * 0.7f);\n  Fill.circle(e.x, e.y + 20f * e.fin(), 8f + 12f * e.fin());\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "持续光晕 Glow Aura";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=66ccff", "pulse=1"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "66ccff");
            float var8 = AnimEffectUI.num(var6, "pulse", 1.0F);
            float var9 = (float)Math.sin((double)var4 * Math.PI * 2.0) * 0.5F + 0.5F;
            float var10 = var5 * (0.3F + 0.14F * var9 * var8);

            for (int var11 = 5; var11 >= 1; var11--) {
               AnimEffectUI.fillCircle(var1, var2, var3, var10 * ((float)var11 / 5.0F), var7, 0.13F * (float)(6 - var11));
            }

            AnimEffectUI.fillCircle(var1, var2, var3, var10 * 0.18F, Color.white, 0.85F);
         }

         @Override
         public String jsCode() {
            return "// 持续光晕\nEffect aura = new Effect(60f, e -> {\n  Draw.color(Color.valueOf(\"66ccff\"), (1f - e.fin()) * 0.5f);\n  Fill.circle(e.x, e.y, 20f + 10f * Mathf.sin(e.fin() * Mathf.PI * 2f));\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "碎片飞散 Shrapnel";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=cccccc", "count=8", "len=1.0"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "cccccc");
            int var8 = Math.max(1, (int)AnimEffectUI.num(var6, "count", 8.0F));
            float var9 = AnimEffectUI.num(var6, "len", 1.0F);
            float var10 = 1.0F - var4;

            for (int var11 = 0; var11 < var8; var11++) {
               double var12 = (double)var11 * ((Math.PI * 2) / (double)var8) + 0.4;
               float var14 = var5 * 0.7F * var4 * var9;
               float var15 = var2 + (float)Math.cos(var12) * var14;
               float var16 = var3 + (float)Math.sin(var12) * var14;
               float var17 = Math.max(2.0F, var5 * 0.06F * var10);
               AnimEffectUI.line(var1, var15 - var17 * 0.5F, var16, var15 + var17 * 0.5F, var16, var17, var7, var10);
            }
         }

         @Override
         public String jsCode() {
            return "// 碎片飞散\nEffect shrapnel = new Effect(25f, e -> {\n  Draw.color(Color.lightGray, 1f - e.fin());\n  for(int i = 0; i < 8; i++){\n    float a = i * 360f/8f;\n    Fill.rect(e.x + Angles.trnsx(a, 40f*e.fin()), e.y + Angles.trnsy(a, 40f*e.fin()), 4f, 4f, a);\n  }\n});\n";
         }
      },
      new AnimEffectUI.Preset() {
         @Override
         public String name() {
            return "上升火苗 Flame";
         }

         @Override
         public String[] paramSpec() {
            return new String[]{"color=ff8833", "count=6", "rise=1.0"};
         }

         @Override
         public void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6) {
            Color var7 = AnimEffectUI.col(var6, "color", "ff8833");
            int var8 = Math.max(1, (int)AnimEffectUI.num(var6, "count", 6.0F));
            float var9 = AnimEffectUI.num(var6, "rise", 1.0F);
            float var10 = 1.0F - var4;

            for (int var11 = 0; var11 < var8; var11++) {
               float var12 = (var4 + (float)var11 * 0.14F) % 1.0F;
               float var13 = ((float)var11 - (float)(var8 - 1) / 2.0F) * var5 * 0.13F;
               float var14 = var3 - var5 * 0.35F + var5 * var12 * var9;
               float var15 = var5 * 0.16F * (1.0F - var12 * 0.7F);
               AnimEffectUI.fillCircle(var1, var2 + var13, var14, var15, var7, var10 * 0.7F);
               AnimEffectUI.fillCircle(var1, var2 + var13, var14, var15 * 0.6F, Color.valueOf("ffdd66"), var10 * 0.8F);
               AnimEffectUI.fillCircle(var1, var2 + var13, var14 - var15 * 0.15F, var15 * 0.28F, Color.white, var10 * 0.85F);
            }
         }

         @Override
         public String jsCode() {
            return "// 上升火苗\nEffect flame = new Effect(30f, e -> {\n  Draw.color(Color.valueOf(\"ff8833\"), 1f - e.fin());\n  Fill.circle(e.x, e.y + 30f * e.fin(), 8f * (1f - e.fin() * 0.7f));\n  Draw.color(Color.valueOf(\"ffdd66\"), 1f - e.fin());\n  Fill.circle(e.x, e.y + 30f * e.fin(), 4f * (1f - e.fin() * 0.7f));\n});\n";
         }
      }
   };
   private static int presetIndex = 0;
   private static final LinkedHashMap<String, String> params = new LinkedHashMap<>();
   private static Pixmap framePm;
   private static final Texture[] tex = new Texture[2];
   private static int texSlot = 0;
   private static Image previewImage;
   private static boolean playing = true;
   private static float frameIndex = 0.0F;
   private static int frameCount = 12;
   private static final int previewSize = 256;
   private static BaseDialog dialog;
   private static ModState currentMod;
   private static long lastTick = 0L;

   static int blend(int var0, float var1, float var2, float var3, float var4) {
      if (var4 <= 0.0F) {
         return var0;
      } else {
         if (var4 > 1.0F) {
            var4 = 1.0F;
         }

         int var5 = var0 & 0xFF;
         int var6 = var0 >>> 8 & 0xFF;
         int var7 = var0 >>> 16 & 0xFF;
         int var8 = var0 >>> 24 & 0xFF;
         int var9 = clamp255(var1 * 255.0F);
         int var10 = clamp255(var2 * 255.0F);
         int var11 = clamp255(var3 * 255.0F);
         float var12 = var4 + (float)var8 / 255.0F * (1.0F - var4);
         if (var12 <= 1.0E-4F) {
            return 0;
         } else {
            float var13 = ((float)var9 * var4 + (float)var5 * ((float)var8 / 255.0F) * (1.0F - var4)) / var12;
            float var14 = ((float)var10 * var4 + (float)var6 * ((float)var8 / 255.0F) * (1.0F - var4)) / var12;
            float var15 = ((float)var11 * var4 + (float)var7 * ((float)var8 / 255.0F) * (1.0F - var4)) / var12;
            return clamp255(var13) | clamp255(var14) << 8 | clamp255(var15) << 16 | clamp255(var12 * 255.0F) << 24;
         }
      }
   }

   static int clamp255(float var0) {
      int var1 = Math.round(var0);
      return var1 < 0 ? 0 : (var1 > 255 ? 255 : var1);
   }

   static void px(Pixmap var0, float var1, float var2, Color var3, float var4) {
      int var5 = Math.round(var1);
      int var6 = var0.getHeight() - 1 - Math.round(var2);
      if (var5 >= 0 && var6 >= 0 && var5 < var0.getWidth() && var6 < var0.getHeight()) {
         var0.set(var5, var6, blend(var0.get(var5, var6), var3.r, var3.g, var3.b, var4));
      }
   }

   static void fillCircle(Pixmap var0, float var1, float var2, float var3, Color var4, float var5) {
      if (!(var3 <= 0.0F)) {
         int var6 = (int)Math.floor((double)(var1 - var3));
         int var7 = (int)Math.ceil((double)(var1 + var3));
         int var8 = (int)Math.floor((double)(var2 - var3));
         int var9 = (int)Math.ceil((double)(var2 + var3));
         float var10 = var3 * var3;

         for (int var11 = var6; var11 <= var7; var11++) {
            for (int var12 = var8; var12 <= var9; var12++) {
               float var13 = (float)var11 + 0.5F - var1;
               float var14 = (float)var12 + 0.5F - var2;
               if (var13 * var13 + var14 * var14 <= var10) {
                  px(var0, (float)var11, (float)var12, var4, var5);
               }
            }
         }
      }
   }

   static void ring(Pixmap var0, float var1, float var2, float var3, float var4, Color var5, float var6) {
      if (!(var3 <= 0.0F)) {
         float var7 = Math.max(0.5F, var4 * 0.5F);
         float var8 = Math.max(0.0F, var3 - var7);
         float var9 = var3 + var7;
         int var10 = (int)Math.floor((double)(var1 - var9));
         int var11 = (int)Math.ceil((double)(var1 + var9));
         int var12 = (int)Math.floor((double)(var2 - var9));
         int var13 = (int)Math.ceil((double)(var2 + var9));
         float var14 = var8 * var8;
         float var15 = var9 * var9;

         for (int var16 = var10; var16 <= var11; var16++) {
            for (int var17 = var12; var17 <= var13; var17++) {
               float var18 = (float)var16 + 0.5F - var1;
               float var19 = (float)var17 + 0.5F - var2;
               float var20 = var18 * var18 + var19 * var19;
               if (var20 <= var15 && var20 >= var14) {
                  float var21 = (float)Math.sqrt((double)var20);
                  float var22 = Math.min(1.0F, Math.min(var9 - var21, var21 - var8) + 0.5F);
                  px(var0, (float)var16, (float)var17, var5, var6 * Math.max(0.0F, var22));
               }
            }
         }
      }
   }

   static void line(Pixmap var0, float var1, float var2, float var3, float var4, float var5, Color var6, float var7) {
      float var8 = Math.max(0.5F, var5 * 0.5F);
      float var9 = var3 - var1;
      float var10 = var4 - var2;
      float var11 = (float)Math.sqrt((double)(var9 * var9 + var10 * var10));
      if (var11 < 1.0E-4F) {
         fillCircle(var0, var1, var2, var8, var6, var7);
      } else {
         int var12 = (int)Math.floor((double)(Math.min(var1, var3) - var8));
         int var13 = (int)Math.ceil((double)(Math.max(var1, var3) + var8));
         int var14 = (int)Math.floor((double)(Math.min(var2, var4) - var8));
         int var15 = (int)Math.ceil((double)(Math.max(var2, var4) + var8));

         for (int var16 = var12; var16 <= var13; var16++) {
            for (int var17 = var14; var17 <= var15; var17++) {
               float var18 = (float)var16 + 0.5F - var1;
               float var19 = (float)var17 + 0.5F - var2;
               float var20 = (var18 * var9 + var19 * var10) / (var11 * var11);
               if (var20 < 0.0F) {
                  var20 = 0.0F;
               } else if (var20 > 1.0F) {
                  var20 = 1.0F;
               }

               float var21 = var18 - var9 * var20;
               float var22 = var19 - var10 * var20;
               float var23 = var21 * var21 + var22 * var22;
               if (var23 <= var8 * var8) {
                  float var24 = (float)Math.sqrt((double)var23);
                  float var25 = Math.min(1.0F, var8 - var24 + 0.5F);
                  px(var0, (float)var16, (float)var17, var6, var7 * Math.max(0.0F, var25));
               }
            }
         }
      }
   }

   static void checkerboard(Pixmap var0) {
      var0.fill(new Color(0.16F, 0.16F, 0.18F, 1.0F));
      int var1 = new Color(0.22F, 0.22F, 0.25F, 1.0F).rgba8888();
      int var2 = Math.max(8, var0.getWidth() / 8);

      for (int var3 = 0; var3 < var0.getHeight(); var3 += var2) {
         for (int var4 = 0; var4 < var0.getWidth(); var4 += var2) {
            if ((var4 / var2 + var3 / var2) % 2 == 0) {
               var0.fillRect(var4, var3, var2, var2, var1);
            }
         }
      }
   }

   static float num(Map<String, String> var0, String var1, float var2) {
      try {
         String var3 = (String)var0.get(var1);
         return var3 != null && !var3.trim().isEmpty() ? Float.parseFloat(var3.trim()) : var2;
      } catch (Exception var4) {
         return var2;
      }
   }

   static Color col(Map<String, String> var0, String var1, String var2) {
      try {
         String var3 = (String)var0.get(var1);
         if (var3 == null || var3.trim().isEmpty()) {
            var3 = var2;
         }

         return Color.valueOf(var3.trim());
      } catch (Exception var4) {
         return Color.valueOf(var2);
      }
   }

   public static void drawFrame(Pixmap var0, int var1, float var2, Map<String, String> var3, boolean var4) {
      if (var4) {
         checkerboard(var0);
      } else {
         var0.fill(new Color(0.0F, 0.0F, 0.0F, 0.0F));
      }

      int var5 = Math.max(0, Math.min(var1, PRESETS.length - 1));

      try {
         PRESETS[var5].draw(var0, (float)var0.getWidth() / 2.0F, (float)var0.getHeight() / 2.0F, var2, (float)var0.getWidth() * 0.34F, var3);
      } catch (Throwable var7) {
      }
   }

   public static byte[] renderPng(int var0, float var1, int var2) {
      Pixmap var3 = new Pixmap(var2, var2);

      Object var5;
      try {
         drawFrame(var3, var0, var1, defaultParams(var0), false);
         return PixmapIO.writePngBytes(var3);
      } catch (Throwable var9) {
         var5 = null;
      } finally {
         var3.dispose();
      }

      return (byte[])var5;
   }

   public static Map<String, String> defaultParams(int var0) {
      LinkedHashMap var1 = new LinkedHashMap();

      for (String var5 : PRESETS[Math.max(0, Math.min(var0, PRESETS.length - 1))].paramSpec()) {
         int var6 = var5.indexOf(61);
         if (var6 > 0) {
            var1.put(var5.substring(0, var6), var5.substring(var6 + 1));
         }
      }

      return var1;
   }

   public static void show(ModState var0) {
      if (var0 == null) {
         Vars.ui.showInfo("请先选择一个 Mod 工程");
      } else {
         currentMod = var0;
         presetIndex = Math.max(0, Math.min(presetIndex, PRESETS.length - 1));
         if (params.isEmpty()) {
            loadParamsForCurrent();
         }

         dialog = new BaseDialog("特效");
         Table var1 = dialog.cont;
         var1.defaults().pad(4.0F);
         var1.add("选预设 → 调参数 → 看逐帧预览 → 导出帧图或 JS 代码。\n说明：Mindustry 的特效是代码而不是数据（不能写成 content json），所以同时给出可用 JS 片段。")
            .width(UIUtil.fitW(660.0F))
            .wrap()
            .left()
            .padBottom(6.0F)
            .row();
         Table var2 = var1.table().get();

         for (int var3 = 0; var3 < PRESETS.length; var3++) {
            final int var3x = var3;
            TextButton var5 = var2.button(PRESETS[var3].name(), () -> {
               presetIndex = var3x;
               loadParamsForCurrent();
               if (dialog != null) {
                  dialog.hide();
               }

               show(currentMod);
            }).size(200.0F, 42.0F).padRight(6.0F).padBottom(6.0F).get();
            var5.setChecked(var3 == presetIndex);
            if ((var3 + 1) % 3 == 0) {
               var2.row();
            }
         }

         var1.row();
         Table var7 = var1.table().get();

         for (AnimEffectUI.Param var9 : currentParams()) {
            var7.add(var9.label).left().width(140.0F).padRight(6.0F);
            TextField var6 = new TextField(var9.value);
            var6.changed(() -> {
               params.put(var9.key, var6.getText().trim());
               renderFrame();
            });
            var7.add(var6).width(140.0F).padRight(14.0F);
         }

         var1.row();
         previewImage = new Image();
         previewImage.setScaling(Scaling.fit);
         var1.add(previewImage).size(256.0F, 256.0F).pad(6.0F).row();
         Table var8 = var1.table().get();
         var8.add("帧数").left().padRight(4.0F);
         TextField var10 = new TextField(String.valueOf(frameCount));
         var10.changed(() -> {
            try {
               frameCount = Math.max(2, Math.min(64, Integer.parseInt(var10.getText().trim())));
            } catch (Exception var2x) {
            }
         });
         var8.add(var10).width(60.0F).padRight(12.0F);
         B.button(var8, "暂停/播放", "Play/Pause", () -> playing = !playing, 120.0F, 44.0F).padRight(6.0F);
         B.button(var8, "导出帧图", "Export Frames", () -> exportFrames(currentMod), 140.0F, 44.0F).padRight(6.0F);
         B.button(var8, "导出JS", "Export JS", () -> exportJs(currentMod), 110.0F, 44.0F);
         var1.row();
         // 11/18 用户要求：本页（原「动画/特效制作」，现叫「特效」）新增「查看原版特效」——
         //   原版特效是代码（Fx.*），不能当 json 引用，这里单独开一个按用途归类 + 逐个播放预览的窗口。
         Table var8f = var1.table().get();
         B.button(var8f, "查看原版特效", "Vanilla Fx", () -> FxLibUI.show(), 190.0F, 44.0F);
         var8f.add("原版特效按用途归类，点「预览」逐帧播放（渲染的就是游戏里那个 Effect 本身）。")
            .left()
            .wrap()
            .width(UIUtil.fitW(430.0F))
            .color(Color.lightGray);
         var1.row();
         var1.add("帧图导出为 sprites/<名字>-0.png、-1.png …，可直接当逐帧动画贴图；JS 导出到 scripts/。")
            .width(UIUtil.fitW(660.0F))
            .wrap()
            .left()
            .padTop(4.0F)
            .color(Color.lightGray)
            .row();
         dialog.addCloseButton();
         dialog.hidden(AnimEffectUI::disposeResources);
         dialog.show();
         renderFrame();
      }
   }

   private static void disposeResources() {
      try {
         if (framePm != null) {
            framePm.dispose();
            framePm = null;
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

   private static void loadParamsForCurrent() {
      params.clear();
      params.putAll(defaultParams(presetIndex));
   }

   private static List<AnimEffectUI.Param> currentParams() {
      ArrayList var0 = new ArrayList();

      for (Entry var2 : params.entrySet()) {
         var0.add(new AnimEffectUI.Param((String)var2.getKey(), (String)var2.getKey(), (String)var2.getValue()));
      }

      return var0;
   }

   public static void renderFrame() {
      applyFrame(frameIndex);
   }

   private static void applyFrame(float var0) {
      if (dialog != null && previewImage != null && dialog.isShown()) {
         try {
            if (framePm == null || framePm.getWidth() != 256) {
               if (framePm != null) {
                  framePm.dispose();
               }

               framePm = new Pixmap(256, 256);
            }

            float var1 = frameCount <= 1 ? 0.0F : var0 % (float)frameCount / (float)frameCount;
            drawFrame(framePm, presetIndex, var1, params, true);
            texSlot = 1 - texSlot;
            if (tex[texSlot] == null) {
               tex[texSlot] = new Texture(256, 256);
               tex[texSlot].setFilter(TextureFilter.linear, TextureFilter.linear);
            }

            tex[texSlot].draw(framePm);
            previewImage.setDrawable(new TextureRegionDrawable(new TextureRegion(tex[texSlot])));
         } catch (Throwable var2) {
         }
      }
   }

   private static void exportFrames(ModState var0) {
      promptName(var1 -> {
         try {
            Path var2 = ModManager.projectRoot(var0).resolve("sprites");
            Files.createDirectories(var2);
            short var3 = 128;
            Pixmap var4 = new Pixmap(var3, var3);

            for (int var5 = 0; var5 < frameCount; var5++) {
               drawFrame(var4, presetIndex, (float)var5 / (float)frameCount, params, false);
               PixmapIO.writePng(new Fi(var2.resolve(var1 + "-" + var5 + ".png").toFile()), var4);
            }

            var4.dispose();
            Vars.ui.showInfo("已导出 " + frameCount + " 帧到 sprites/" + var1 + "-0.." + (frameCount - 1) + ".png");
         } catch (Throwable var6) {
            Vars.ui.showInfo("导出失败: " + var6);
         }
      });
   }

   private static void exportJs(ModState var0) {
      promptName(var1 -> {
         try {
            Path var2 = ModManager.projectRoot(var0).resolve("scripts");
            Files.createDirectories(var2);
            Path var3 = var2.resolve(var1 + ".js");
            StringBuilder var4 = new StringBuilder();
            var4.append("// 由「Mod 制作助手 · 动画/特效制作」导出\n");
            var4.append("// 预设: ").append(PRESETS[presetIndex].name()).append('\n');

            for (Entry var6 : params.entrySet()) {
               var4.append("//   ").append((String)var6.getKey()).append(" = ").append((String)var6.getValue()).append('\n');
            }

            var4.append('\n');
            var4.append(PRESETS[presetIndex].jsCode());
            IOUtil.writeUtf8(var3, var4.toString());
            ScriptFolder.afterScriptSaved(var3);
            Vars.ui.showInfo("已导出脚本 scripts/" + var1 + ".js\n（多脚本时游戏只执行 main.js，工具已自动维护入口）");
         } catch (Throwable var7) {
            Vars.ui.showInfo("导出失败: " + var7);
         }
      });
   }

   private static void promptName(Cons<String> var0) {
      BaseDialog var1 = new BaseDialog("命名");
      TextField var2 = new TextField("effect");
      var1.cont.add("文件名（不含扩展名）:").left().padRight(8.0F);
      var1.cont.add(var2).width(220.0F).row();
      B.button(var1.cont, "确定", "OK", () -> {
         String var3 = IOUtil.safeContentName(var2.getText().trim());
         var1.hide();
         if (!var3.isEmpty()) {
            var0.get(var3);
         }
      }, 100.0F, 44.0F).pad(8.0F);
      B.button(var1.cont, "取消", "Cancel", var1::hide, 100.0F, 44.0F).pad(8.0F);
      var1.show();
   }

   public static void tick() {
      if (dialog != null && dialog.isShown() && playing) {
         long var0 = System.currentTimeMillis();
         if (var0 - lastTick >= 80L) {
            lastTick = var0;
            frameIndex = (frameIndex + 1.0F) % (float)Math.max(1, frameCount);
            applyFrame(frameIndex);
         }
      }
   }

   public static boolean active() {
      return dialog != null && dialog.isShown();
   }

   public static class Param {
      final String key;
      final String label;
      final String value;

      Param(String var1, String var2, String var3) {
         this.key = var1;
         this.label = var2;
         this.value = var3;
      }
   }

   public interface Preset {
      String name();

      void draw(Pixmap var1, float var2, float var3, float var4, float var5, Map<String, String> var6);

      default String[] paramSpec() {
         return new String[0];
      }

      default String jsCode() {
         return "";
      }
   }
}
