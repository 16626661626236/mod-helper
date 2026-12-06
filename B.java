package newtest;

import arc.graphics.Color;
import arc.scene.ui.Button;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.ScrollPane.ScrollPaneStyle;
import arc.scene.ui.layout.Cell;
import arc.scene.ui.layout.Table;

public class B {
   public static Cell<Button> button(Table var0, String var1, String var2, Runnable var3) {
      return button(var0, var1, var2, var3, 130.0F, 46.0F);
   }

   /**
    * 11/15 单行按钮：只画一行中文标题，没有第二行小字副标题。
    * 用途：弹药页（用户反馈"按钮上的补充阐述用处低、占空间"）。说明统一收进「帮助」对话框。
    * 尺寸按传入的 h 原样使用（不像 button() 那样 +12 给副标题留高）。
    */
   public static Cell<Button> compactButton(Table var0, String var1, Runnable var2, float var3, float var4) {
      return var0.button(var5 -> {
         Label var6 = var5.add(var1).center().get();
         var6.setFontScale(0.95F);
      }, () -> var2.run()).size(var3, var4);
   }

   public static Cell<Button> button(Table var0, String var1, String var2, Runnable var3, float var4, float var5) {
      return var0.button(var2x -> {
         Label var3x = var2x.add(var1).center().get();
         var3x.setFontScale(0.95F);
         var2x.row();
         Label var4x = var2x.add(var2).center().get();
         var4x.setFontScale(0.7F);
         var4x.setColor(Color.lightGray);
      }, () -> var3.run()).size(var4, var5 + 12.0F);
   }

   public static Cell<?> scrollText(Table var0, String var1, float var2, float var3) {
      Label var4 = new Label(var1);
      var4.setEllipsis(false);
      var4.setWrap(false);
      ScrollPane var5 = new ScrollPane(var4);
      var5.setScrollingDisabled(false, true);
      var5.setStyle(new ScrollPaneStyle());
      return var0.add(var5).width(var2).height(var3).left();
   }
}
