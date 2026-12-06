package newtest;

import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;

import java.util.HashMap;
import java.util.Map;

/**
 * 弹药的「按种类默认图标」（11/30 用户要求）。
 *
 * 射线/液体/火焰/闪电等由 BulletType.draw() 现画的弹药没有贴图文件（工程里那几个
 * sprites/&lt;名&gt;.png 是 1px 空图），列表与图标条上一直是空白。这里按 json 的 type 归成
 * 7 个种类，各画一枚 32×32 像素图标：射线=光柱 / 弹丸=圆弹 / 液体=水滴 / 火焰=火苗 /
 * 闪电=折线电弧 / 产兵=星辉(flare) 单位 + 制造舱 / 空弹=空环。
 *
 * 只供工具界面显示（弹药列表行 + 贴图音频动画页的图标条 + 图标框选的兜底源图），
 * 不写盘、不改工程文件：引擎里这些弹药本来就没有贴图。
 */
public class AmmoKindIcon {
   public static final int SIZE = 32;

   /** 种类 → 纹理（每种类只有一份，界面反复刷新不再建 GL 资源）。 */
   private static final Map<String, Texture> CACHE = new HashMap<>();

   private AmmoKindIcon() {
   }

   /** json 的 type → 种类键：beam/ball/liquid/flame/lightning/unit/empty。 */
   public static String kindOf(String type) {
      String t = type == null ? "" : type.trim();
      if (t.isEmpty()) return "ball";
      if (t.contains("LaserBolt")) return "ball";   // 有真实贴图的弹丸类
      if (t.contains("Liquid")) return "liquid";
      if (t.contains("Lightning")) return "lightning";
      if (t.contains("SpawnUnit")) return "unit";
      if (t.contains("Flame") || t.contains("Fire")) return "flame";
      if (t.contains("Rail") || t.contains("Laser") || t.contains("Shrapnel") || t.contains("Sap")) return "beam";
      if (t.contains("Empty") || t.contains("Explosion")) return "empty";
      return "ball";
   }

   /** 缓存的图标 region；headless/无 GL 时返回 null，调用方回退到原空白占位。 */
   public static TextureRegion region(String type) {
      String kind = kindOf(type);
      Texture tex = CACHE.get(kind);
      if (tex == null) {
         try {
            Pixmap pm = draw(kind);
            tex = new Texture(pm);
            pm.dispose();
            CACHE.put(kind, tex);
         } catch (Throwable ignored) {
            return null;
         }
      }
      return new TextureRegion(tex);
   }

   /** 每次返回一张新的 32×32 像素图（图标框选弹窗的兜底源图，由弹窗自己 dispose）。 */
   public static Pixmap pixmap(String type) {
      return draw(kindOf(type));
   }

   /** 贴图文件里是否有可见像素：工程里那些 1px 全透明占位 png 视为「没有图标」。 */
   public static boolean hasVisiblePixels(java.nio.file.Path file) {
      if (file == null) return false;
      Pixmap pm = null;
      try {
         pm = new Pixmap(new arc.files.Fi(file.toFile()));
         for (int y = 0; y < pm.getHeight(); y++) {
            for (int x = 0; x < pm.getWidth(); x++) {
               if (pm.getA(x, y) != 0) return true;
            }
         }
         return false;
      } catch (Throwable ignored) {
         return false;
      } finally {
         if (pm != null) pm.dispose();
      }
   }

   // ---------------- 绘制 ----------------

   private static final int BEAM_OUT = 0x0d2b38ff, BEAM_BODY = 0x63d8ffff, BEAM_CORE = 0xf2ffffff;
   private static final int BALL_OUT = 0x4a2a0aff, BALL_BODY = 0xf9c27aff, BALL_CORE = 0xfff8e8ff;
   private static final int LIQ_OUT = 0x0b2740ff, LIQ_BODY = 0x4f9cf0ff, LIQ_CORE = 0xcfe7ffff;
   private static final int FIRE_OUT = 0x54190aff, FIRE_BODY = 0xff8a3dff, FIRE_CORE = 0xffdd55ff;
   private static final int THUNDER_OUT = 0x123343ff, THUNDER_BODY = 0xa9e9ffff, THUNDER_CORE = 0xffffffff;
   private static final int EMPTY_OUT = 0x2b2f36ff, EMPTY_BODY = 0x9aa0a6ff, EMPTY_CORE = 0xd8dde5ff;

   // 兵工厂（产兵类弹药）默认图标 = 原版单位「星辉」(flare) 的贴图，缩到 26px 后放中间，不加底座/机器（用户明确不要）。
   // 11/30 定稿：x=16 一列是竖直的黄分割线（色号 8 = 0xffd98f，亮黄，压在 0xffa664 上才看得见）；
   // 线的左侧（x<16）整块纯黄（色号 6 = 0xffa664，与制造特效同色），右侧保留原版灰阶细节。
   // 32×32 像素表：'.' = 透明，1..8 = ARMORY_PAL 下标；想微调直接改下面的字符画。
   private static final int[] ARMORY_PAL = {
      0x00000000, 0x2f333fff, 0x565666ff, 0x6e7080ff, 0x989aa4ff, 0xb0b9c0ff, 0xffa664ff, 0xd06b53ff,
      0xffd98fff,
   };
   private static final String[] ARMORY_ART = {
      "................8...............",
      "................8...............",
      "................8...............",
      "................8...............",
      "................8...............",
      "..........666...8...222.........",
      ".........66666..8..22422........",
      "........666666..8..225522.......",
      ".......6666666.682.2255522......",
      "......666666666682222555522.....",
      ".....66666666666842225555522....",
      ".....66666666666855245555542....",
      ".....66666666666855544555552....",
      ".....66666666666875554455542....",
      ".....66666666666877554444442....",
      ".....66666666666867534444442....",
      ".....66666666666866333444422....",
      ".....66666666666866333344322....",
      ".....66666666666866333444222....",
      "....6666666666668655344333322...",
      "....6666666666668555543333322...",
      "....6666666666668455533333322...",
      "....6666666666668445533344322...",
      "....6666666666668445533344422...",
      "....6666666666668455533344422...",
      ".....66666666666855533333422....",
      "......666666666685522233322.....",
      "................8...............",
      "................8...............",
      "................8...............",
      "................8...............",
      "................8...............",
   };

   private static Pixmap art(String[] rows, int[] pal) {
      Pixmap pm = new Pixmap(SIZE, SIZE);
      pm.fill(0);
      for (int y = 0; y < rows.length && y < SIZE; y++) {
         String row = rows[y];
         for (int x = 0; x < row.length() && x < SIZE; x++) {
            char ch = row.charAt(x);
            if (ch == '.' || ch == ' ') continue;
            int idx = ch - '0';
            if (idx > 0 && idx < pal.length) pm.set(x, y, pal[idx]);
         }
      }
      return pm;
   }

   private static Pixmap draw(String kind) {
      if (kind.equals("unit")) return art(ARMORY_ART, ARMORY_PAL);
      Pixmap pm = new Pixmap(SIZE, SIZE);
      pm.fill(0);   // new Pixmap 内存未清零，必须先填透明
      if (kind.equals("beam")) {
         // 光柱：外淡光 → 本体 → 亮芯 → 末端聚光点
         pm.fillRect(2, 8, 28, 16, 0x63d8ff2e);
         pm.fillRect(2, 11, 28, 10, 0x63d8ff66);
         pm.fillRect(3, 12, 26, 8, BEAM_BODY);
         pm.fillRect(4, 15, 24, 2, BEAM_CORE);
         pm.fillCircle(27, 16, 5, BEAM_BODY);
         pm.fillCircle(27, 16, 2, BEAM_CORE);
      } else if (kind.equals("liquid")) {
         // 水滴：上尖下圆的锥体 + 液球
         cone(pm, 16, 3, 20, 15, LIQ_OUT);
         pm.fillCircle(16, 21, 9, LIQ_OUT);
         cone(pm, 16, 5, 20, 11, LIQ_BODY);
         pm.fillCircle(16, 21, 7, LIQ_BODY);
         pm.fillCircle(13, 19, 2, LIQ_CORE);
      } else if (kind.equals("flame")) {
         // 火苗：底部火团 + 上方火舌
         pm.fillCircle(16, 21, 10, FIRE_OUT);
         cone(pm, 16, 2, 19, 9, FIRE_OUT);
         pm.fillCircle(16, 21, 7, FIRE_BODY);
         cone(pm, 16, 5, 18, 5, FIRE_BODY);
         pm.fillCircle(16, 23, 4, FIRE_CORE);
      } else if (kind.equals("lightning")) {
         int[][] pts = {{21, 2}, {11, 14}, {19, 15}, {10, 30}};
         poly(pm, pts, 6, THUNDER_OUT);
         poly(pm, pts, 4, THUNDER_BODY);
         poly(pm, pts, 2, THUNDER_CORE);
      } else if (kind.equals("empty")) {
         pm.drawCircle(16, 16, 11, EMPTY_OUT);
         pm.drawCircle(16, 16, 10, EMPTY_OUT);
         pm.drawCircle(16, 16, 9, EMPTY_BODY);
         pm.fillCircle(16, 16, 2, EMPTY_CORE);
      } else {
         // 弹丸：圆弹 + 左上高光
         pm.fillCircle(16, 16, 11, BALL_OUT);
         pm.fillCircle(16, 16, 9, BALL_BODY);
         pm.fillCircle(13, 13, 3, BALL_CORE);
      }
      return pm;
   }

   /** 上尖下宽的锥形（火焰/水滴的尖），y 向下，width 逐行插值。 */
   private static void cone(Pixmap pm, int cx, int y0, int y1, int wEnd, int col) {
      int n = Math.max(1, y1 - y0);
      for (int i = 0; i <= n; i++) {
         int w = Math.max(1, (int)Math.round(wEnd * (i / (float)n)));
         pm.fillRect(cx - w / 2, y0 + i, w, 1, col);
      }
   }

   /** 按折线撒圆点画粗线（Pixmap 没有三角形，闪电用这个）。 */
   private static void poly(Pixmap pm, int[][] pts, int r, int col) {
      for (int i = 0; i + 1 < pts.length; i++) {
         int x1 = pts[i][0], y1 = pts[i][1], x2 = pts[i + 1][0], y2 = pts[i + 1][1];
         int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
         for (int s = 0; s <= steps; s++) {
            float f = steps == 0 ? 0.0F : s / (float)steps;
            int x = Math.round(x1 + (x2 - x1) * f);
            int y = Math.round(y1 + (y2 - y1) * f);
            pm.fillCircle(x, y, r, col);
         }
      }
   }
}
