package newtest;

import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.Jval;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.Jval.Jformat;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class EffectModel {
   public static final String[] SHAPES = new String[]{"circle", "ring", "rect", "triangle", "line", "spark"};
   public static final String[] SHAPE_CN = new String[]{"实心圆", "圆环", "矩形", "三角形", "线段", "火花(带拖尾点)"};
   public static final String[] EASES = new String[]{"linear", "in", "out", "inout"};
   public static final String[] EASE_CN = new String[]{"匀速", "加速(慢起)", "减速(慢停)", "两头慢"};

   static String shapeCn(String var0) {
      for (int var1 = 0; var1 < SHAPES.length; var1++) {
         if (SHAPES[var1].equals(var0)) {
            return SHAPE_CN[var1];
         }
      }

      return var0;
   }

   public static float localProgress(EffectModel.Shape var0, float var1) {
      float var2 = var0.delay;
      float var3 = Math.max(1.0E-4F, var0.duration);
      float var4 = (var1 - var2) / var3;
      return var4 < 0.0F ? 0.0F : (var4 > 1.0F ? 1.0F : var4);
   }

   public static float ease(String var0, float var1) {
      if (var1 < 0.0F) {
         var1 = 0.0F;
      } else if (var1 > 1.0F) {
         var1 = 1.0F;
      }

      if (var0 == null) {
         return var1;
      } else {
         switch (var0) {
            case "in":
               return var1 * var1;
            case "out":
               return 1.0F - (1.0F - var1) * (1.0F - var1);
            case "inout":
               return var1 < 0.5F ? 2.0F * var1 * var1 : 1.0F - 2.0F * (1.0F - var1) * (1.0F - var1);
            default:
               return var1;
         }
      }
   }

   public static EffectModel.Drawn evaluate(EffectModel.Shape var0, float var1, int var2, int var3) {
      float var4 = ease(var0.ease, localProgress(var0, var1));
      EffectModel.Drawn var5 = new EffectModel.Drawn();
      float var6 = var0.x + (var0.xTo - var0.x) * var4;
      float var7 = var0.y + (var0.yTo - var0.y) * var4;
      float var8 = var0.startAngle;
      if (var3 > 1) {
         float var9 = var0.spread == 0.0F ? 0.0F : var0.spread;
         var8 = var0.startAngle + ((float)var2 - (float)(var3 - 1) / 2.0F) * (var9 / (float)Math.max(1, var3 - 1));
      }

      float var12 = var8 * (float) (Math.PI / 180.0);
      float var10 = (float)Math.sqrt((double)(var6 * var6 + var7 * var7));
      if (var3 > 1 && var10 <= 1.0E-4F) {
         var10 = 0.0F;
      }

      var5.x = var6 + (float)Math.cos((double)var12) * (var3 > 1 ? var10 : 0.0F);
      var5.y = var7 + (float)Math.sin((double)var12) * (var3 > 1 ? var10 : 0.0F);
      if (var3 > 1) {
         var5.x = (float)Math.cos((double)var12) * var10;
         var5.y = (float)Math.sin((double)var12) * var10;
      }

      var5.size = Math.max(0.0F, var0.size + (var0.sizeTo - var0.size) * var4);
      var5.alpha = Math.max(0.0F, Math.min(1.0F, var0.alpha + (var0.alphaTo - var0.alpha) * var4));
      var5.rotation = var0.rotStart + (var0.rotTo - var0.rotStart) * var4;
      if (var0.randomRotation != 0.0F) {
         Random var11 = new Random((long)var0.seed * 7919L + (long)var2 * 104729L);
         var5.rotation = var5.rotation + (var11.nextFloat() - 0.5F) * 2.0F * var0.randomRotation;
      }

      var5.color = safeColor(var0.color);
      var5.colorTo = safeColor(var0.colorTo);
      return var5;
   }

   static Color safeColor(String var0) {
      try {
         return Color.valueOf(var0);
      } catch (Throwable var2) {
         return Color.white;
      }
   }

   public static void drawFrame(Pixmap var0, EffectModel.Effect var1, int var2, boolean var3, Color var4) {
      if (var3) {
         checkerboard(var0);
      } else if (var4 != null) {
         var0.fill(var4);
      } else {
         var0.fill(new Color(0.0F, 0.0F, 0.0F, 0.0F));
      }

      int var5 = Math.max(1, var1.frames);
      float var6 = var5 <= 1 ? 1.0F : (float)var2 / (float)var5;
      float var7 = (float)var0.getWidth() / 2.0F;
      float var8 = (float)var0.getHeight() / 2.0F;

      for (EffectModel.Shape var10 : var1.shapes) {
         int var11 = Math.max(1, var10.count);

         for (int var12 = 0; var12 < var11; var12++) {
            EffectModel.Drawn var13 = evaluate(var10, var6, var12, var11);
            if (!(var13.size <= 0.01F) && !(var13.alpha <= 0.004F)) {
               drawShape(var0, var10.type, var7 + var13.x, var8 + var13.y, var13.size, var13.rotation, var13.color, var13.alpha);
            }
         }
      }
   }

   public static void drawShape(Pixmap var0, String var1, float var2, float var3, float var4, float var5, Color var6, float var7) {
      String var8 = var1 == null ? "circle" : var1;
      switch (var8) {
         case "ring":
            ring(var0, var2, var3, var4, Math.max(1.0F, var4 * 0.18F), var6, var7);
            break;
         case "rect":
            float var18 = var4;
            float[][] var21 = new float[4][2];

            for (int var24 = 0; var24 < 4; var24++) {
               float var25 = var24 != 0 && var24 != 3 ? var18 : -var18;
               float var14 = var24 < 2 ? -var18 : var18;
               float var15 = var5 * (float) (Math.PI / 180.0);
               var21[var24][0] = var2 + var25 * (float)Math.cos((double)var15) - var14 * (float)Math.sin((double)var15);
               var21[var24][1] = var3 + var25 * (float)Math.sin((double)var15) + var14 * (float)Math.cos((double)var15);
            }

            fillPoly(var0, var21, var6, var7);
            break;
         case "triangle":
            float var17 = var4;
            float[][] var20 = new float[3][2];

            for (int var23 = 0; var23 < 3; var23++) {
               float var13 = (var5 + 90.0F + (float)var23 * 120.0F) * (float) (Math.PI / 180.0);
               var20[var23][0] = var2 + (float)Math.cos((double)var13) * var17;
               var20[var23][1] = var3 + (float)Math.sin((double)var13) * var17;
            }

            fillPoly(var0, var20, var6, var7);
            break;
         case "line":
            float var16 = var5 * (float) (Math.PI / 180.0);
            float var19 = (float)Math.cos((double)var16) * var4;
            float var22 = (float)Math.sin((double)var16) * var4;
            line(var0, var2 - var19, var3 - var22, var2 + var19, var3 + var22, Math.max(1.0F, var4 * 0.22F), var6, var7);
            break;
         case "spark":
            float var10 = var5 * (float) (Math.PI / 180.0);
            float var11 = (float)Math.cos((double)var10) * var4;
            float var12 = (float)Math.sin((double)var10) * var4;
            line(var0, var2 - var11 * 0.35F, var3 - var12 * 0.35F, var2 + var11, var3 + var12, Math.max(1.0F, var4 * 0.18F), var6, var7);
            fillCircle(var0, var2 + var11, var3 + var12, Math.max(1.0F, var4 * 0.14F), var6, var7);
            break;
         case "circle":
         default:
            if (var6 != null) {
               fillCircle(var0, var2, var3, var4, var6, var7);
               fillCircle(var0, var2, var3, var4 * 0.55F, var6.cpy().lerp(Color.white, 0.35F), var7 * 0.75F);
            }
      }
   }

   public static int blend(int var0, float var1, float var2, float var3, float var4) {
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
         int var9 = cl255(var1 * 255.0F);
         int var10 = cl255(var2 * 255.0F);
         int var11 = cl255(var3 * 255.0F);
         float var12 = var4 + (float)var8 / 255.0F * (1.0F - var4);
         if (var12 <= 1.0E-4F) {
            return 0;
         } else {
            float var13 = ((float)var9 * var4 + (float)var5 * ((float)var8 / 255.0F) * (1.0F - var4)) / var12;
            float var14 = ((float)var10 * var4 + (float)var6 * ((float)var8 / 255.0F) * (1.0F - var4)) / var12;
            float var15 = ((float)var11 * var4 + (float)var7 * ((float)var8 / 255.0F) * (1.0F - var4)) / var12;
            return cl255(var13) | cl255(var14) << 8 | cl255(var15) << 16 | cl255(var12 * 255.0F) << 24;
         }
      }
   }

   static int cl255(float var0) {
      int var1 = Math.round(var0);
      return var1 < 0 ? 0 : (var1 > 255 ? 255 : var1);
   }

   public static void px(Pixmap var0, float var1, float var2, Color var3, float var4) {
      if (var3 != null) {
         int var5 = Math.round(var1);
         int var6 = var0.getHeight() - 1 - Math.round(var2);
         if (var5 >= 0 && var6 >= 0 && var5 < var0.getWidth() && var6 < var0.getHeight()) {
            var0.set(var5, var6, blend(var0.get(var5, var6), var3.r, var3.g, var3.b, var4));
         }
      }
   }

   public static void fillCircle(Pixmap var0, float var1, float var2, float var3, Color var4, float var5) {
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

   public static void ring(Pixmap var0, float var1, float var2, float var3, float var4, Color var5, float var6) {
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

   public static void line(Pixmap var0, float var1, float var2, float var3, float var4, float var5, Color var6, float var7) {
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

   public static void fillPoly(Pixmap var0, float[][] var1, Color var2, float var3) {
      if (var1 != null && var1.length >= 3) {
         float var4 = var1[0][0];
         float var5 = var1[0][0];
         float var6 = var1[0][1];
         float var7 = var1[0][1];

         for (float[] var11 : var1) {
            if (var11[0] < var4) {
               var4 = var11[0];
            }

            if (var11[0] > var5) {
               var5 = var11[0];
            }

            if (var11[1] < var6) {
               var6 = var11[1];
            }

            if (var11[1] > var7) {
               var7 = var11[1];
            }
         }

         for (int var12 = (int)Math.floor((double)var4); var12 <= (int)Math.ceil((double)var5); var12++) {
            for (int var13 = (int)Math.floor((double)var6); var13 <= (int)Math.ceil((double)var7); var13++) {
               if (pointInPoly(var1, (float)var12 + 0.5F, (float)var13 + 0.5F)) {
                  px(var0, (float)var12, (float)var13, var2, var3);
               }
            }
         }
      }
   }

   static boolean pointInPoly(float[][] var0, float var1, float var2) {
      boolean var3 = false;
      int var4 = 0;

      for (int var5 = var0.length - 1; var4 < var0.length; var5 = var4++) {
         float var6 = var0[var4][0];
         float var7 = var0[var4][1];
         float var8 = var0[var5][0];
         float var9 = var0[var5][1];
         if (var7 > var2 != var9 > var2 && var1 < (var8 - var6) * (var2 - var7) / (var9 - var7) + var6) {
            var3 = !var3;
         }
      }

      return var3;
   }

   public static void checkerboard(Pixmap var0) {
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

   public static JsonValue toJson(EffectModel.Effect var0) {
      JsonValue var1 = new JsonValue(ValueType.object);
      var1.addChild("name", new JsonValue(var0.name));
      var1.addChild("frames", new JsonValue((double)var0.frames));
      var1.addChild("size", new JsonValue((double)var0.size));
      JsonValue var2 = new JsonValue(ValueType.array);

      for (EffectModel.Shape var4 : var0.shapes) {
         JsonValue var5 = new JsonValue(ValueType.object);
         var5.addChild("type", new JsonValue(var4.type));
         var5.addChild("count", new JsonValue((double)var4.count));
         var5.addChild("spread", new JsonValue((double)var4.spread));
         var5.addChild("startAngle", new JsonValue((double)var4.startAngle));
         var5.addChild("x", new JsonValue((double)var4.x));
         var5.addChild("y", new JsonValue((double)var4.y));
         var5.addChild("xTo", new JsonValue((double)var4.xTo));
         var5.addChild("yTo", new JsonValue((double)var4.yTo));
         var5.addChild("size", new JsonValue((double)var4.size));
         var5.addChild("sizeTo", new JsonValue((double)var4.sizeTo));
         var5.addChild("color", new JsonValue(var4.color));
         var5.addChild("colorTo", new JsonValue(var4.colorTo));
         var5.addChild("alpha", new JsonValue((double)var4.alpha));
         var5.addChild("alphaTo", new JsonValue((double)var4.alphaTo));
         var5.addChild("rotStart", new JsonValue((double)var4.rotStart));
         var5.addChild("rotTo", new JsonValue((double)var4.rotTo));
         var5.addChild("randomRotation", new JsonValue((double)var4.randomRotation));
         var5.addChild("ease", new JsonValue(var4.ease));
         var5.addChild("delay", new JsonValue((double)var4.delay));
         var5.addChild("duration", new JsonValue((double)var4.duration));
         var5.addChild("seed", new JsonValue((double)var4.seed));
         var2.addChild(var5);
      }

      var1.addChild("shapes", var2);
      return var1;
   }

   public static EffectModel.Effect fromJson(JsonValue var0) {
      EffectModel.Effect var1 = new EffectModel.Effect();
      if (var0 != null && var0.isObject()) {
         var1.name = var0.getString("name", "myfx");
         var1.frames = Math.max(1, var0.getInt("frames", 12));
         var1.size = Math.max(8, var0.getInt("size", 128));
         JsonValue var2 = var0.get("shapes");
         if (var2 != null && var2.isArray()) {
            for (JsonValue var3 = var2.child; var3 != null; var3 = var3.next) {
               EffectModel.Shape var4 = new EffectModel.Shape();
               var4.type = var3.getString("type", "circle");
               var4.count = Math.max(1, var3.getInt("count", 1));
               var4.spread = var3.getFloat("spread", 0.0F);
               var4.startAngle = var3.getFloat("startAngle", 90.0F);
               var4.x = var3.getFloat("x", 0.0F);
               var4.y = var3.getFloat("y", 0.0F);
               var4.xTo = var3.getFloat("xTo", 0.0F);
               var4.yTo = var3.getFloat("yTo", 0.0F);
               var4.size = var3.getFloat("size", 12.0F);
               var4.sizeTo = var3.getFloat("sizeTo", 0.0F);
               var4.color = var3.getString("color", "ffaa33");
               var4.colorTo = var3.getString("colorTo", "ffaa33");
               var4.alpha = var3.getFloat("alpha", 1.0F);
               var4.alphaTo = var3.getFloat("alphaTo", 0.0F);
               var4.rotStart = var3.getFloat("rotStart", 0.0F);
               var4.rotTo = var3.getFloat("rotTo", 0.0F);
               var4.randomRotation = var3.getFloat("randomRotation", 0.0F);
               var4.ease = var3.getString("ease", "linear");
               var4.delay = var3.getFloat("delay", 0.0F);
               var4.duration = var3.getFloat("duration", 1.0F);
               var4.seed = var3.getInt("seed", 1);
               var1.shapes.add(var4);
            }
         }

         return var1;
      } else {
         return var1;
      }
   }

   public static EffectModel.Effect parse(String var0) {
      try {
         JsonValue var1 = new JsonReader().parse(Jval.read(IOUtil.stripBom(var0)).toString(Jformat.plain));
         return fromJson(var1);
      } catch (Throwable var2) {
         return new EffectModel.Effect();
      }
   }

   public static EffectModel.Effect template() {
      EffectModel.Effect var0 = new EffectModel.Effect();
      var0.name = "myfx";
      var0.frames = 12;
      var0.size = 128;
      EffectModel.Shape var1 = new EffectModel.Shape();
      var1.type = "ring";
      var1.size = 8.0F;
      var1.sizeTo = 54.0F;
      var1.alpha = 0.9F;
      var1.alphaTo = 0.0F;
      var1.color = "ffd070";
      var1.colorTo = "ff8833";
      var0.shapes.add(var1);
      EffectModel.Shape var2 = new EffectModel.Shape();
      var2.type = "circle";
      var2.size = 26.0F;
      var2.sizeTo = 0.0F;
      var2.alpha = 1.0F;
      var2.alphaTo = 0.0F;
      var2.color = "ffffff";
      var2.colorTo = "ffdd88";
      var2.duration = 0.45F;
      var0.shapes.add(var2);
      EffectModel.Shape var3 = new EffectModel.Shape();
      var3.type = "spark";
      var3.count = 8;
      var3.spread = 360.0F;
      var3.startAngle = 0.0F;
      var3.size = 6.0F;
      var3.sizeTo = 34.0F;
      var3.alpha = 1.0F;
      var3.alphaTo = 0.0F;
      var3.color = "ffdd66";
      var3.colorTo = "ff7733";
      var3.randomRotation = 25.0F;
      var3.ease = "out";
      var0.shapes.add(var3);
      return var0;
   }

   public static String effectToJs(EffectModel.Effect var0) {
      if (var0 == null) {
         return "";
      } else {
         StringBuilder var1 = new StringBuilder();
         String var2 = jsSafeName(var0.name != null && !var0.name.isEmpty() ? var0.name : "myfx");
         var1.append("// 由「自制特效」导出：" + var2 + " · " + Math.max(1, var0.frames) + " 帧\n");
         var1.append("// 触发示例：\n");
         var1.append("//   " + var2 + ".at(x, y, rotation);        // 在世界坐标触发\n");
         var1.append("//   " + var2 + ".at(e.x, e.y);               // 在其它效果/单位处触发\n");
         var1.append("Effect " + var2 + " = new Effect(" + Math.max(1, var0.frames) + "f, e -> {\n");
         var1.append("  float fin = Mathf.clamp(e.fin(), 0f, 1f);\n");
         int var3 = 0;

         for (EffectModel.Shape var5 : var0.shapes) {
            var3++;
            int var6 = Math.max(1, var5.count);
            String var7 = progressJs(var5, "fin");
            String var8 = "(" + var5.x + "f + (" + var5.xTo + "f - " + var5.x + "f) * t)";
            String var9 = "(" + var5.y + "f + (" + var5.yTo + "f - " + var5.y + "f) * t)";
            String var10 = "(" + var5.size + "f + (" + var5.sizeTo + "f - " + var5.size + "f) * t)";
            String var11 = "("
               + var5.rotStart
               + "f + ("
               + var5.rotTo
               + "f - "
               + var5.rotStart
               + "f) * t"
               + (var5.randomRotation != 0.0F ? " + Mathf.range(" + var5.randomRotation + "f)" : "")
               + ")";
            if (var6 > 1) {
               float var12 = var5.spread;
               float var13 = (float)(var6 - 1) / 2.0F;
               var1.append("  // 形状" + var3 + "：" + shapeCn(var5.type) + " ×" + var6 + "\n");
               var1.append("  for(int i = 0; i < " + var6 + "; i++){\n");
               var1.append("    float t = " + var7 + ";\n");
               var1.append(
                  "    float ang = (" + var5.startAngle + "f + (i - " + var13 + "f) * (" + var12 + "f / " + Math.max(1, var6 - 1) + "f)) * Mathf.degRad;\n"
               );
               var1.append("    float dist = (float)Math.sqrt(" + var8 + " * " + var8 + " + " + var9 + " * " + var9 + ");\n");
               var1.append("    float ox = Mathf.cos(ang) * dist, oy = Mathf.sin(ang) * dist;\n");
               var1.append(
                  "    drawFx(e, "
                     + jsTypeIndex(var5.type)
                     + ", e.x + ox, e.y + oy, "
                     + var10
                     + ", "
                     + var11
                     + ", \""
                     + var5.color
                     + "\", \""
                     + var5.colorTo
                     + "\", "
                     + alphaJs(var5)
                     + ");\n"
               );
               var1.append("  }\n");
            } else {
               var1.append("  // 形状" + var3 + "：" + shapeCn(var5.type) + "\n");
               var1.append("  { float t = " + var7 + ";\n");
               var1.append(
                  "    drawFx(e, "
                     + jsTypeIndex(var5.type)
                     + ", e.x + "
                     + var8
                     + ", e.y + "
                     + var9
                     + ", "
                     + var10
                     + ", "
                     + var11
                     + ", \""
                     + var5.color
                     + "\", \""
                     + var5.colorTo
                     + "\", "
                     + alphaJs(var5)
                     + ");\n"
               );
               var1.append("  }\n");
            }
         }

         var1.append("});\n\n");
         var1.append("// 辅助绘制函数（每个导出脚本自带，可直接调用 drawFx）\n");
         var1.append(jsHelper());
         return var1.toString();
      }
   }

   static String progressJs(EffectModel.Shape var0, String var1) {
      float var2 = var0.delay;
      float var3 = Math.max(1.0E-4F, var0.duration);
      String var4 = "Mathf.clamp((" + var1 + " - " + var2 + "f) / " + var3 + "f, 0f, 1f)";
      if (var0.ease == null) {
         return var4;
      } else {
         String var5 = var0.ease;
         switch (var5) {
            case "in":
               return "(" + var4 + " * " + var4 + ")";
            case "out":
               return "(1f - (1f - " + var4 + ") * (1f - " + var4 + "))";
            case "inout":
               return "(" + var4 + " < 0.5f ? 2f * " + var4 + " * " + var4 + " : 1f - 2f * (1f - " + var4 + ") * (1f - " + var4 + "))";
            default:
               return var4;
         }
      }
   }

   static String alphaJs(EffectModel.Shape var0) {
      String var1 = "t";
      return "Mathf.clamp((" + var0.alpha + "f + (" + var0.alphaTo + "f - " + var0.alpha + "f) * " + var1 + "), 0f, 1f)";
   }

   static int jsTypeIndex(String var0) {
      for (int var1 = 0; var1 < SHAPES.length; var1++) {
         if (SHAPES[var1].equals(var0)) {
            return var1;
         }
      }

      return 0;
   }

   static String jsSafeName(String var0) {
      StringBuilder var1 = new StringBuilder();

      for (char var5 : var0.toCharArray()) {
         var1.append(!Character.isLetterOrDigit(var5) && var5 != '_' ? '_' : var5);
      }

      String var6 = var1.toString();
      if (var6.isEmpty() || !Character.isLetter(var6.charAt(0))) {
         var6 = "fx" + var6;
      }

      return var6;
   }

   static String jsHelper() {
      return "void drawFx(Effect e, int type, float x, float y, float size, float rot, String c0, String c1, float alpha){\n  Draw.color(Color.valueOf(c0).lerp(Color.valueOf(c1), Mathf.clamp(e.fin(), 0f, 1f)), alpha);\n  if(size <= 0.01f || alpha <= 0.004f) { Draw.reset(); return; }\n  switch(type){\n    case 0: Fill.circle(x, y, size); break;\n    case 1: Lines.stroke(Math.max(1f, size * 0.18f)); Lines.circle(x, y, size); break;\n    case 2: Fill.rect(x, y, size * 2f, size * 2f, rot); break;\n    case 3: Fill.poly(x, y, 3, size, rot); break;\n    case 4: Lines.lineAngle(x, y, rot, size); break;\n    case 5: Lines.lineAngle(x, y, rot, size); Fill.circle(x + Angles.trnsx(rot, size), y + Angles.trnsy(rot, size), Math.max(1f, size * 0.14f)); break;\n  }\n  Draw.reset();\n}\n";
   }

   public static final class Drawn {
      public float x;
      public float y;
      public float size;
      public float rotation;
      public float alpha;
      public Color color = new Color();
      public Color colorTo = new Color();
   }

   public static class Effect {
      public String name = "myfx";
      public int frames = 12;
      public int size = 128;
      public final List<EffectModel.Shape> shapes = new ArrayList<>();

      public EffectModel.Effect copy() {
         EffectModel.Effect var1 = new EffectModel.Effect();
         var1.name = this.name;
         var1.frames = this.frames;
         var1.size = this.size;

         for (EffectModel.Shape var3 : this.shapes) {
            var1.shapes.add(var3.copy());
         }

         return var1;
      }
   }

   public static class Shape {
      public String type = "circle";
      public int count = 1;
      public float spread = 0.0F;
      public float startAngle = 90.0F;
      public float x = 0.0F;
      public float y = 0.0F;
      public float xTo = 0.0F;
      public float yTo = 0.0F;
      public float size = 12.0F;
      public float sizeTo = 0.0F;
      public String color = "ffaa33";
      public String colorTo = "ffaa33";
      public float alpha = 1.0F;
      public float alphaTo = 0.0F;
      public float rotStart = 0.0F;
      public float rotTo = 0.0F;
      public float randomRotation = 0.0F;
      public String ease = "linear";
      public float delay = 0.0F;
      public float duration = 1.0F;
      public int seed = 1;

      public EffectModel.Shape copy() {
         EffectModel.Shape var1 = new EffectModel.Shape();
         var1.type = this.type;
         var1.count = this.count;
         var1.spread = this.spread;
         var1.startAngle = this.startAngle;
         var1.x = this.x;
         var1.y = this.y;
         var1.xTo = this.xTo;
         var1.yTo = this.yTo;
         var1.size = this.size;
         var1.sizeTo = this.sizeTo;
         var1.color = this.color;
         var1.colorTo = this.colorTo;
         var1.alpha = this.alpha;
         var1.alphaTo = this.alphaTo;
         var1.rotStart = this.rotStart;
         var1.rotTo = this.rotTo;
         var1.randomRotation = this.randomRotation;
         var1.ease = this.ease;
         var1.delay = this.delay;
         var1.duration = this.duration;
         var1.seed = this.seed;
         return var1;
      }
   }
}
