package newtest;

import arc.Core;
import arc.scene.Element;
import arc.scene.Group;
import arc.scene.Scene;
import arc.scene.ui.Dialog;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public final class UIUtil {
   private static final float MIN_DELTA = 12.0F;
   private static final Set<Dialog> handled = Collections.newSetFromMap(new WeakHashMap<>());
   private static final Set<Dialog> warned = Collections.newSetFromMap(new WeakHashMap<>());
   private static final Set<Dialog> measured = Collections.newSetFromMap(new WeakHashMap<>());
   private static int lastViewW = -1;
   private static int lastViewH = -1;

   private UIUtil() {
   }

   public static float availWidth() {
      try {
         float var0 = (float)Core.graphics.getWidth() / Scl.scl(1.0F);
         if (var0 <= 0.0F) {
            var0 = 1280.0F;
         }

         return Math.max(320.0F, var0 - 80.0F);
      } catch (Throwable var1) {
         return 1200.0F;
      }
   }

   public static float availHeight() {
      try {
         float var0 = (float)Core.graphics.getHeight() / Scl.scl(1.0F);
         if (var0 <= 0.0F) {
            var0 = 720.0F;
         }

         return Math.max(240.0F, var0 - 220.0F);
      } catch (Throwable var1) {
         return 520.0F;
      }
   }

   public static float fitW(float var0) {
      return Math.min(var0, availWidth());
   }

   public static float fitH(float var0) {
      return Math.min(var0, availHeight());
   }

   public static boolean fitToScreen(Dialog var0) {
      if (var0 == null) {
         return false;
      } else {
         try {
            var0.validate();
            float var1 = availWidth();
            float var2 = availHeight();
            float var3 = var0.getWidth() > 0.0F ? var0.getWidth() : var0.getPrefWidth();
            float var4 = var0.getHeight() > 0.0F ? var0.getHeight() : var0.getPrefHeight();
            if (!(var3 <= 0.0F) && !(var4 <= 0.0F)) {
               float var5 = var3;
               float var6 = var4;
               if (var3 + 12.0F < var1) {
                  var5 = var1;
               }

               if (var4 > var2 + 12.0F) {
                  var6 = var2;
               }

               boolean var7 = Math.abs(var5 - var3) > 12.0F || Math.abs(var6 - var4) > 12.0F;
               if (var7) {
                  var0.setSize(var5, var6);
                  var0.invalidate();
               }

               try {
                  float var8 = (float)Core.graphics.getWidth() / 2.0F;
                  float var9 = (float)Core.graphics.getHeight() / 2.0F;
                  if (Math.abs(var0.x - var8) > 1.0F || Math.abs(var0.y - var9) > 1.0F) {
                     var0.setPosition(var8, var9);
                  }
               } catch (Throwable var10) {
               }

               return var7;
            } else {
               return false;
            }
         } catch (Throwable var11) {
            return false;
         }
      }
   }

   public static void checkClipped() {
      try {
         Scene var0 = Core.scene;
         if (var0 == null || var0.root == null) {
            return;
         }

         float var1 = availHeight();

         for (Element var3 : var0.root.getChildren()) {
            if (var3 instanceof Dialog) {
               Dialog var4 = (Dialog)var3;
               if (var4.isShown() && !warned.contains(var4)) {
                  Table var5 = var4.cont;
                  if (var5 != null) {
                     if (!measured.contains(var4)) {
                        var5.validate();
                        measured.add(var4);
                     }

                     float var6 = var5.getPrefHeight();
                     if (var6 <= var4.getHeight() + 8.0F) {
                        measured.add(var4);
                     } else {
                        warned.add(var4);
                        Core.app.post(() -> insertWarning(var4, var6, var1));
                     }
                  }
               }
            }
         }
      } catch (Throwable var10) {
      }
   }

   public static void fitVisibleDialogs() {
      try {
         Scene var0 = Core.scene;
         if (var0 == null) {
            return;
         }

         Group var1 = var0.root;
         if (var1 == null) {
            return;
         }

         int var2 = Core.graphics.getWidth();
         int var3 = Core.graphics.getHeight();
         if (var2 != lastViewW || var3 != lastViewH) {
            lastViewW = var2;
            lastViewH = var3;
            handled.clear();
         }

         for (Element var5 : var1.getChildren()) {
            if (var5 instanceof Dialog) {
               Dialog var6 = (Dialog)var5;
               if (var6.isShown() && !handled.contains(var6) && !fitToScreen(var6)) {
                  handled.add(var6);
               }
            }
         }
      } catch (Throwable var7) {
      }

      reportClipped();
   }

   private static void reportClipped() {
      try {
         Scene var0 = Core.scene;
         if (var0 == null || var0.root == null) {
            return;
         }

         float var1 = availHeight();

         for (Element var3 : var0.root.getChildren()) {
            if (var3 instanceof Dialog) {
               Dialog var4 = (Dialog)var3;
               if (var4.isShown() && !warned.contains(var4)) {
                  Table var5 = var4.cont;
                  if (var5 != null) {
                     var5.validate();
                     float var6 = var5.getPrefHeight();
                     if (!(var6 <= var4.getHeight() + 8.0F)) {
                        warned.add(var4);
                        Core.app.post(() -> insertWarning(var4, var6, var1));
                     }
                  }
               }
            }
         }
      } catch (Throwable var10) {
      }
   }

   private static void insertWarning(Dialog var0, float var1, float var2) {
      try {
         if (!var0.isShown()) {
            return;
         }

         Table var3 = var0.cont;
         Table var4 = new Table();
         var4.add("[orange]内容比屏幕高（" + Math.round(var1) + " > " + Math.round(var2) + "），底部可能看不全。请在游戏「设置 → 界面缩放」调小，或把窗口/分辨率调大。[]")
            .left()
            .wrap()
            .width(Math.max(200.0F, var0.getWidth() - 40.0F));
         var3.addChildAt(0, var4);
      } catch (Throwable var5) {
      }
   }

   public static boolean widenToScreen(Dialog var0) {
      return fitToScreen(var0);
   }

   public static void widenVisibleDialogs() {
      fitVisibleDialogs();
   }

   public static UIUtil.Btn btn(String var0, float var1, float var2, Runnable var3) {
      return new UIUtil.Btn(var0, var1, var2, var3);
   }

   /**
    * 12/3 用户要求：主界面按钮第二行小字必须是英文（不能把中文标签重复一遍当副标题）。
    */
   public static UIUtil.Btn btn(String var0, String var1, float var2, float var3, Runnable var4) {
      return new UIUtil.Btn(var0, var1, var2, var3, var4);
   }

   public static int buttonRowCount(float[] var0, float var1, float var2) {
      if (var0 != null && var0.length != 0) {
         int var3 = 1;
         float var4 = 0.0F;

         for (float var8 : var0) {
            if (var4 > 0.0F && var4 + var1 + var8 > var2) {
               var3++;
               var4 = 0.0F;
            }

            var4 += var8 + var1;
         }

         return var3;
      } else {
         return 0;
      }
   }

   public static int buttonRows(Table var0, float var1, UIUtil.Btn... var2) {
      return buttonRows(var0, var1, false, var2);
   }

   /**
    * 11/15 紧凑版：compact=true 时按钮只画一行中文（不再把标签重复一遍当副标题）。
    * 弹药页用它 —— 副标题是纯重复文案，平白多占 12px 行高。
    */
   public static int buttonRows(Table var0, float var1, boolean compact, UIUtil.Btn... var2) {
      if (var0 != null && var2 != null && var2.length != 0) {
         float var3 = availWidth();
         int var4 = 1;
         float var5 = 0.0F;
         Table var6 = var0.table().get();

         for (UIUtil.Btn var10 : var2) {
            if (var10 != null) {
               if (var5 > 0.0F && var5 + var1 + var10.w > var3) {
                  var0.row();
                  var4++;
                  var5 = 0.0F;
                  var6 = var0.table().get();
               }

               if (compact) {
                  B.compactButton(var6, var10.label, var10.action, var10.w, var10.h).padRight(var1);
               } else {
                  B.button(var6, var10.label, var10.sub, var10.action, var10.w, var10.h).padRight(var1);
               }
               var5 += var10.w + var1;
            }
         }

         return var4;
      } else {
         return 0;
      }
   }

   public static final class Btn {
      final String label;
      final String sub;
      final Runnable action;
      final float w;
      final float h;

      public Btn(String var1, float var2, float var3, Runnable var4) {
         this(var1, var1, var2, var3, var4);
      }

      public Btn(String var1, String var2, float var3, float var4, Runnable var5) {
         this.label = var1;
         this.sub = var2;
         this.w = var3;
         this.h = var4;
         this.action = var5;
      }
   }
}
