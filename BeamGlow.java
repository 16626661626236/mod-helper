package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;

/**
 * 12/2(9) 自绘渐变光晕。
 *
 * 引擎那条 `Drawf.light(线)` 是「一个颜色 + 一个宽度」的线光源，塞进独立光照缓冲再整体混合：
 *   · 没有「从内芯向外渐变」的概念 ⇒ 看上去就是一圈固定宽度的实心亮带（用户说的「光晕跑到近芯」）；
 *   · 多条光束叠加时在缓冲里越叠越亮，最后饱和成白，跟 colors 怎么改都无关。
 *
 * 这里改成逐层描边：从光束最外缘开始，一层比一层宽、一层比一层淡，
 * 直接以普通混合画在光束底下 —— 位置、宽度、层数、透明度、颜色全部可控，且不会叠加饱和。
 */
public final class BeamGlow {
   private BeamGlow() {
   }

   /**
    * @param x/y     起点
    * @param rot     方向
    * @param len     长度
    * @param outerW  光束最外层宽度（光晕从这条边开始向外扩）
    * @param layers  层数（越多越平滑）
    * @param extraW  向外扩的总宽度（单边，世界单位）
    * @param opacity 最内一层（贴着光束）的不透明度
    * @param color   光晕色（一般给内芯色）
    */
   public static void draw(float x, float y, float rot, float len, float outerW, int layers, float extraW, float opacity, Color color) {
      draw(x, y, rot, len, outerW, layers, extraW, opacity, color, 0.0F);
   }

   /**
    * 12/4 带「尖端外延三角」的重载。
    *
    * 只画方头描边（lineAngle cap=false）时，光晕到光束末端就切一刀，尖端只剩本体那几层窄三角
    * —— 用户反馈「真正游玩时尖端没有外延三角形光」。这里在末端再补一个三角：
    * 底 = 本层光晕宽度、顶点在 len + tipLen（各层汇到同一点），
    * 所以光晕顺着尖端收成三角并向外伸出 tipLen，与预览 drawLaserShotPreview 同一口径。
    *
    * @param tipLen 尖端三角沿光束方向伸出的长度（世界单位）；<= 0 时与老行为完全一致（方头）
    */
   public static void draw(float x, float y, float rot, float len, float outerW, int layers, float extraW, float opacity, Color color, float tipLen) {
      if (layers <= 0 || extraW <= 0.0F || opacity <= 0.0F || color == null || len <= 0.0F) {
         return;
      }

      float var9 = color.a;
      for (int var10 = layers - 1; var10 >= 0; var10--) {
         float var11 = (float)(var10 + 1) / (float)layers;      // 0→1：越靠外越大越淡
         float var12 = outerW + extraW * 2.0F * var11;
         float var13 = opacity * var9 * (1.0F - var11) * (1.0F - var11);
         if (var13 <= 0.002F) {
            continue;
         }
         Draw.color(color.r, color.g, color.b, var13);
         Lines.stroke(var12);
         Lines.lineAngle(x, y, rot, len, false);
         if (tipLen > 0.0F) {
            float var14 = x + Angles.trnsx(rot, len);
            float var15 = y + Angles.trnsy(rot, len);
            float var16 = x + Angles.trnsx(rot, len + tipLen);
            float var17 = y + Angles.trnsy(rot, len + tipLen);
            float var18 = Angles.trnsx(rot + 90.0F, var12 * 0.5F);
            float var19 = Angles.trnsy(rot + 90.0F, var12 * 0.5F);
            Fill.tri(var14 + var18, var15 + var19, var14 - var18, var15 - var19, var16, var17);
         }
      }

      Draw.reset();
   }
}
