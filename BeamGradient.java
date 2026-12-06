package newtest;

import arc.graphics.Color;

/**
 * 12/3 光柱内渐变（innerGradient）数据单元：解析字符串 + 采样每个色标的参数。
 *
 * 字段格式（编辑器唯一写入方）：「变色半径, 比例相对位置, 终点色, 加速度」，多个色标用 ; 分隔。
 * 例：100,50,ffffff,1.5;60,30,ff8800,2
 *   变色半径     从渐变线往外多远的范围内变回原层色，按「渐变线到较远那一侧光束边缘的距离」算：
 *              100 = 铺满整条横截面（渐变线偏到 0/15 时也照样铺满），50 = 只铺到一半，0 = 不变色。
 *              光带永远只画在光束轮廓以内，超出的部分没有像素可画。
 *              两端端帽（起始端弧、末端尖三角）上的色带也按这个比例收缩：形状与主体端帽完全一致、
 *              只是整体小一圈，于是渐变色与主体轮廓之间的间距恒为 (1 − 变色半径)，
 *              即「渐变色 = 主体光束的缩小版」，不是贴着轮廓的一条平切色带。
 *   比例相对位置 渐变线在光柱横截面上的高度，按「光束直径」从上往下算：0 = 上边缘、50 = 中轴线、
 *              100 = 下边缘。线上取终点色，向上下两侧同速（离线的距离 ÷ 变色半径）变回原层色。
 *   终点色      渐变线处的颜色（渐变的最深处；6/8 位十六进制，可带 alpha）
 *   加速度      在变色半径内的变化快慢：>1 时贴近渐变线就变完，1 = 线性，越小越靠范围边缘才变完
 *
 * 注意：这是「单个横截面内、以线为中心上下对称的线性渐变」，不是绕中轴的同心渐变——
 * 0 与 100 分别是上边缘与下边缘，二者不等价（线在 50% 时上下两侧完全镜像）。
 * 多个色标 = 多个互不覆盖的变色光带（各自只画自己变色半径内的部分）。
 *
 * 只做纯数据计算，不碰 Draw；游戏内与面板预览共用同一套参数，避免两处算法不一致。
 */
public final class BeamGradient {
   public static final int MAX_STOPS = 24;

   public static class Stop {
      /** 变色半径：离渐变线多远变回原层色，占「到较远那一侧边缘距离」的比例（0 = 不变色、1 = 铺满整条横截面）。 */
      public float range = 1.0F;
      /** 比例相对位置：渐变线在横截面上的高度占直径的比例，0 = 上边缘、0.5 = 中轴、1 = 下边缘。 */
      public float band = 0.5F;
      public float accel = 1.0F;
      public final Color color = new Color(Color.white);

      public Stop copyTo(Stop out) {
         out.range = this.range;
         out.band = this.band;
         out.accel = this.accel;
         out.color.set(this.color);
         return out;
      }
   }

   private BeamGradient() {
   }

   /** 解析整串，按写入顺序（= 界面顺序）写进 out（复用对象，不分配）；返回有效色标数。 */
   public static int parse(String spec, Stop[] out) {
      if (spec == null || out == null || out.length == 0) {
         return 0;
      }
      int count = 0;
      int start = 0;
      int len = spec.length();

      while (start < len && count < out.length) {
         int end = spec.indexOf(';', start);
         if (end < 0) {
            end = len;
         }
         String part = spec.substring(start, end).trim();
         start = end + 1;
         if (part.isEmpty()) {
            continue;
         }
         String[] f = part.split(",");
         if (f.length < 4) {
            continue;
         }
         Stop s = out[count];
         // f[0] = 变色半径（占光束半径的百分比），f[1] = 比例相对位置（占直径的百分比）；
         // 两者都原样归一化，不做半径换算、也不覆盖成默认值；只有字段缺失/非法时才回退默认。
         s.range = clamp(num(f[0], 100.0F) / 100.0F, 0.0F, 1.0F);
         s.band = clamp(num(f[1], 50.0F) / 100.0F, 0.0F, 1.0F);
         s.accel = clamp(num(f[3], 1.0F), 0.05F, 20.0F);
         color(f[2], s.color);
         count++;
      }
      return count;
   }

   /** 加速度曲线：u=0 在渐变线上（终点色），u=1 在变色半径边缘（原层色）；加速度越大越靠线就变完。 */
   public static float curve(float u, float accel) {
      float a = clamp(accel, 0.05F, 20.0F);
      if (u <= 0.0F) {
         return 0.0F;
      }
      if (u >= 1.0F) {
         return 1.0F;
      }
      return 1.0F - (float)Math.pow(1.0F - u, a);
   }

   /** 解析颜色；非法 hex 回退白色（arc 的 Color.valueOf 对非法串不抛异常，必须先校验）。 */
   public static Color color(String hex, Color out) {
      String h = hex == null ? "" : hex.trim();
      if (h.startsWith("#")) {
         h = h.substring(1);
      }
      boolean ok = h.length() == 6 || h.length() == 8;
      if (ok) {
         for (int i = 0; i < h.length(); i++) {
            if (Character.digit(h.charAt(i), 16) < 0) {
               ok = false;
               break;
            }
         }
      }
      if (!ok) {
         out.set(Color.white);
         return out;
      }
      out.set(Color.valueOf(h));
      return out;
   }

   private static float num(String s, float def) {
      try {
         return Float.parseFloat(s.trim());
      } catch (Throwable ignored) {
         return def;
      }
   }

   private static float clamp(float v, float lo, float hi) {
      return v < lo ? lo : (v > hi ? hi : v);
   }
}
