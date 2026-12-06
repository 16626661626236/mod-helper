package newtest;

import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.scene.event.ClickListener;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextButton.TextButtonStyle;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.scene.ui.layout.WidgetGroup;
import arc.util.Scaling;
import mindustry.Vars;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

/**
 * 图标框选编辑器：「贴图音频动画」界面左上角的入口，所有类别共用。
 *
 * 11/10 「图标与预览不一致」修复（用户反馈）：
 *  · 旧版两条管线：预览 = previewPixmap(src, 中心, W, H) 从源图重新降采样，再被 Image 默认 stretch
 *    拉成 64×64；保存 = crop() + normalizeIcon()（裁透明边 + 补正方形）⇒ 形状与内容都对不上。
 *  · 现统一为【框选即所得】：保存 = crop()；预览 = 同一张 crop() 的等比缩小（棋盘=透明）+ Scaling.fit。
 *  · 把 normalizeIcon 的「裁空白 + 补正方形」前移成打开时的显式框参数 contentFrame()：
 *    默认黄框自动贴合中心主体（正方形、中心 = 中心窗口内可见内容包围盒），另加「贴合主体」按钮一键复位。
 *    这样主体仍占满图标，但框选范围、预览、保存文件三者完全一致。normalizeIcon 只留给离线工具。
 *
 * 11/10 图标显示修复（用户反馈「生成的图标不能显示」）：
 *  · 当时曾在保存时加 normalizeIcon() 裁透明边补正方形，解决「默认框=整张总预览、图标几乎全透明」；
 *    但该做法在下一轮被用户指出「图标与预览不一致」，现已被 contentFrame() 取代（见本文件最上方）。
 *    全透明框拒绝保存的检查保留。
 *  · ContentUI.rowIcon() 让文件列表优先读取 sprites/&lt;名字&gt;-full.png，并兼容
 *    sprites/&lt;子目录&gt;/ 与 sprites/ 根目录两种主体贴图位置（单位/物品此前一直查错目录）。
 *  · 引擎侧已核对：Mods.packSprites() 给 mod 贴图加 mod.name 前缀，ContentParser 用
 *    mod.name + "-" + 文件名 当内容名，UnlockableContent.loadIcon() 第二顺位就是
 *    name + "-full"，故该命名能被游戏识别；前提是必须重新「打包到 mods」把 png 放进 jar。
 *
 * 11/10 第六轮（用户要求）：两个黄矩形移到【对应箭头的外侧】—— H 在 ▲ 上方外侧、W 在 ▶ 右方外侧；
 * 4 个箭头相对中心方块【严格中心对称】。改用 WidgetGroup + controlCenters() 的精确中心点定位
 * （正方形格子 CELL=52，上下左右各 1 格），不再依赖 Table 列宽/对齐；离线测试直接断言对称与外侧关系。
 * 上一版把 H 插在 ▲ 与中心之间，导致 ▲ 距中心 2 格、▼ 只有 1 格，上下不对称，已修正。
 * 11/10 第五轮（用户要求，以多贴图编辑源码为准）：
 *  · 两个黄矩形按钮挪到【箭头组的上、右两侧】——照 ContentPreviewUI.refreshLyrHandles()：
 *    上中 = sy 手柄（H，只测 Y 向量）、右中 = sx 手柄（W，只测 X 向量）。
 *  · 箭头拖动照抄 ContentPreviewUI.lyrArrowDrag()：▲▼ 功能一致、只监测鼠标 Y 向量（+= dy，
 *    带符号、不取绝对值）；◀▶ 功能一致、只监测 X 向量（+= dx）。纯单击才按各自方向 1px 单步。
 *    之前一轮凭直觉做的「按箭头方向取绝对值、反方向严格相反」是错的，已废止。
 * 11/10 第四轮（用户要求）：总框选预览【不接受界面拖动】（画布 touchable=disabled）；
 * 控件改到弹窗【右侧】空白区，4 个白色三角箭头十字围绕中心方块 + 2 个黄色空心矩形按钮 W / H；
 * 旧的下方九宫格箭头 + 三个矩形按钮（含等比）全部删除。
 *
 * 11/10 第三轮重构（用户澄清的层级关系）：
 *  · 底层「总预览贴图」= ContentPreviewUI.compositePixmap()（主体 + 全部合成层/内建层/镜像）。
 *    层的 x/y 可以摆到任意位置，所以这张图对框选而言是【无界】的：(X,Y) 可以走到任意远，
 *    窗口外一律按透明处理，不再靠"加一圈留白"假装无界。
 *  · 中层「总框选预览」= 左侧那块【有界】的取景窗口（固定 DISP×DISP 显示像素，
 *    对应 zoom 缩放后的 vw×vh 源图像素）。用户说的 (X,Y) 就是【移动这个有界窗口】的坐标：
 *    右侧四箭头 / 预览 X/Y 输入框，都是让窗口在无界总预览贴图上平移。
 *  · 上层「图标框选」= 黄色方框，只能【在这个有界窗口之内】进行：
 *    框内 X/Y 微调它在窗口里的位置，W/H 决定大小，clamp() 保证方框永远不越出窗口边界。
 *    输出 = 从总预览贴图上裁出「窗口中心 (X,Y) + 框内偏移」处的 W×H 像素。
 *  · 精确调节：黄矩形按钮改 W/H（多贴图编辑的 sx/sy 缩放手柄），四箭头改 (X,Y)；
 *    拖动行为以第五轮为准（见上），与 lyrArrowDrag 完全一致。
 *  · 断触修复：所有拖动监听 touchDown 返回 true 让 Scene 注册 touchFocus，坐标一律用
 *    e.stageX/stageY 全局量；拖动期间只重画图与标签，绝不 removeChild / 重建任何 actor。
 *
 * 框选结果保存为 sprites/&lt;内容名&gt;-full.png：引擎 UnlockableContent.loadIcon() 的查找链中
 * "&lt;name&gt;-full" 优先于 "&lt;name&gt;"，只覆盖游戏内图标，不动主体贴图。
 */
public class IconCropUI {
   private IconCropUI() {
   }

   /** 工具条缩略图纹理：重开界面前释放上一份，避免反复刷新累积 GL 资源。 */
   private static Texture entryTex;
   /** 黄矩形手柄样式（缓存，全局一份，不随弹窗销毁）。 */
   private static TextButtonStyle rectStyle;

   /** 有界的「总框选预览」窗口：显示像素边长（正方形）。 */
   static final int DISP = 380;
   /** (X,Y) 允许走到的范围（源图像素）—— 远超窗口，等价于无界。 */
   static final int MAX_VIEW = 4096;

   /** 右侧控件组：4×4 正方形网格，中心方块在 (1.5, 1.5) 格；格子正方形 ⇒ 四箭头严格中心对称。 */
   static final float CELL = 52.0F;
   static final float CONTROL_W = CELL * 4.0F, CONTROL_H = CELL * 4.0F;

   /**
    * 7 个控件的中心坐标（控件组局部坐标，y 向上）。UI 布局与离线测试共用同一份数据，
    * 避免 Table 列宽/行高/对齐差异破坏对称性：
    * 0 中心方块 / 1 ▲ / 2 ▼ / 3 ◀ / 4 ▶ / 5 H(▲ 外侧上方) / 6 W(▶ 外侧右方)。
    */
   static float[][] controlCenters() {
      float cx = CELL * 1.5F, cy = CELL * 1.5F;
      return new float[][]{
         {cx, cy},
         {cx, cy + CELL}, {cx, cy - CELL},
         {cx - CELL, cy}, {cx + CELL, cy},
         {cx, cy + 2.0F * CELL}, {cx + 2.0F * CELL, cy}
      };
   }

   /** 以中心点把控件摆进 WidgetGroup，尺寸与位置完全由 controlCenters() 决定。 */
   private static void addCentered(WidgetGroup g, arc.scene.Element e, float w, float h, float[] ctr) {
      e.setSize(w, h);
      e.setPosition(ctr[0] - w / 2.0F, ctr[1] - h / 2.0F);
      g.addChild(e);
   }

   static final int BG = Color.rgba8888(0.10F, 0.11F, 0.13F, 1.0F);
   static final int BG_ALT = Color.rgba8888(0.14F, 0.15F, 0.18F, 1.0F);
   private static final int VIEW_FRAME = Color.rgba8888(0.35F, 0.75F, 1.00F, 1.0F);
   private static final int BOUNDS = Color.rgba8888(0.25F, 0.85F, 0.65F, 1.0F);
   private static final int FRAME = Color.rgba8888(1.0F, 0.85F, 0.20F, 1.0F);
   private static final int FRAME_DARK = Color.rgba8888(0.0F, 0.0F, 0.0F, 0.85F);

   // 控件种类：0-3 箭头（移动有界窗口），4-5 黄矩形（改框大小）；6 为保留的等比步进，UI 不再暴露
   private static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3;
   private static final int SIZE_W = 4, SIZE_H = 5, SIZE_BOTH = 6;

   // 状态数组 b 的下标，同时是 6 个数字输入框的顺序
   private static final int P_VX = 0, P_VY = 1, P_BX = 2, P_BY = 3, P_W = 4, P_H = 5;

   /** 图标输出文件（固定在工程 sprites 根目录；游戏按名字找贴图，与子目录无关）。 */
   public static Path iconFile(Path projectRoot, String contentName) {
      return projectRoot.resolve("sprites").resolve(contentName + "-full.png");
   }

   /** 左上角工具条：当前图标缩略图 + 框选编辑 + 清除。所有内容类别都会渲染这一行。 */
   public static void buildEntry(Table bar, Path projectRoot, String contentName, Path mainTex, Runnable onSaved) {
      buildEntry(bar, projectRoot, contentName, mainTex, onSaved, null);
   }

   /**
    * @param defaultIconRegion 该内容「默认图标」的原版 region（炮塔 = block-duo-full）；
    *                          null = 默认跟随主体贴图（旧行为）
    */
   public static void buildEntry(Table bar, Path projectRoot, String contentName, Path mainTex, Runnable onSaved,
                                 String defaultIconRegion) {
      buildEntry(bar, projectRoot, contentName, mainTex, onSaved, defaultIconRegion, null);
   }

   /**
    * @param ammoKindType 程序绘制类弹药的 json type（射线/液体/火焰/闪电/产兵…）：
    *                     这类弹药没有贴图，缩略图与框选源图按弹药种类默认生成（AmmoKindIcon）；
    *                     null = 沿用旧行为（跟随主体贴图 / 工程图标）。
    */
   public static void buildEntry(Table bar, Path projectRoot, String contentName, Path mainTex, Runnable onSaved,
                                 String defaultIconRegion, String ammoKindType) {
      bar.left();
      bar.add("[accent]图标[]").padRight(4.0F);

      Path icon = iconFile(projectRoot, contentName);
      Image swatch = new Image();
      try {
         // 按种类生成的图标只用于「本来没有贴图」的弹药：有自定义图标/主体贴图时仍走旧查找链
         Path p = Files.isRegularFile(icon) ? icon
            : (ammoKindType == null ? resolveSource(projectRoot, contentName, mainTex) : null);
         if (p != null && Files.isRegularFile(p)) {
            if (entryTex != null) {
               entryTex.dispose();
               entryTex = null;
            }
            entryTex = new Texture(new Fi(p.toFile()));
            swatch.setDrawable(new TextureRegion(entryTex));
         } else if (ammoKindType != null) {
            TextureRegion kindRegion = AmmoKindIcon.region(ammoKindType);
            if (kindRegion != null) {
               swatch.setDrawable(kindRegion);
            }
         }
      } catch (Throwable ignored) {
      }
      bar.add(swatch).size(34.0F, 34.0F).padRight(6.0F);
      // 11/10：图标缩略图现在可直接点击进入「框选编辑」（与右侧「框选编辑」按钮同入口），无需先找按钮
      swatch.touchable = Touchable.enabled;
      swatch.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            show(projectRoot, contentName, mainTex, onSaved, ammoKindType);
         }
      });

      B.button(bar, "框选编辑", "Icon Crop", () -> show(projectRoot, contentName, mainTex, onSaved, ammoKindType), 108.0F, 38.0F).padRight(4.0F);
      B.button(bar, "清除图标", "Reset Icon", () -> resetIcon(projectRoot, contentName, defaultIconRegion, onSaved), 100.0F, 38.0F).padRight(8.0F);
      String state;
      if (defaultIconRegion != null && isDefaultIcon(icon, defaultIconRegion)) {
         state = "默认（原版双管图标）";
      } else if (Files.isRegularFile(icon)) {
         state = "已自定义（<名字>-full.png）";
      } else if (ammoKindType != null && AmmoKindIcon.region(ammoKindType) != null) {
         // 11/30：射线/液体/火焰等没有贴图的弹药，图标按弹药种类全程由工具生成
         state = "默认（按弹药种类生成）";
      } else {
         state = "默认（跟随主体贴图）";
      }
      // 11/30 用户要求：状态词之后那段说明性文字（以总预览贴图为源 / 框选内容即最终图标 / 重新打包后生效）
      // 一律并入页面顶部「帮助」弹窗，这一行只留当前状态。
      bar.add("[lightgray]" + state + "[]").left();
   }

   /** 图标文件是否就是该内容的原版默认图标（炮塔：block-duo-full 的像素）。 */
   static boolean isDefaultIcon(Path icon, String defaultIconRegion) {
      if (defaultIconRegion == null || defaultIconRegion.isEmpty() || !Files.isRegularFile(icon)) {
         return false;
      }
      Pixmap van = PaintUI.vanillaPixmap(defaultIconRegion);
      if (van == null) {
         return false;
      }
      Pixmap cur = null;
      try {
         cur = new Pixmap(new Fi(icon.toFile()));
         if (cur.getWidth() != van.getWidth() || cur.getHeight() != van.getHeight()) {
            return false;
         }
         for (int y = 0; y < van.getHeight(); y++) {
            for (int x = 0; x < van.getWidth(); x++) {
               if (cur.get(x, y) != van.get(x, y)) {
                  return false;
               }
            }
         }
         return true;
      } catch (Throwable t) {
         return false;
      } finally {
         if (cur != null) {
            cur.dispose();
         }
         van.dispose();
      }
   }

   /** 兜底源图：主体贴图优先，其次已有图标 / 同名贴图 / 工程图标，保证所有类别都能打开框选。 */
   private static Path resolveSource(Path projectRoot, String cn, Path mainTex) {
      if (mainTex != null && Files.isRegularFile(mainTex)) {
         return mainTex;
      }
      Path sprites = projectRoot.resolve("sprites");
      Path[] fixed = {
         sprites.resolve(cn + "-full.png"),
         sprites.resolve(cn + ".png"),
         projectRoot.resolve("icon.png"),
         projectRoot.resolve("preview.png")
      };
      for (Path p : fixed) {
         if (Files.isRegularFile(p)) {
            return p;
         }
      }
      if (Files.isDirectory(sprites)) {
         try (Stream<Path> st = Files.walk(sprites)) {
            return st.filter(Files::isRegularFile)
               .filter(p -> p.getFileName().toString().equalsIgnoreCase(cn + ".png"))
               .findFirst().orElse(null);
         } catch (Exception ignored) {
         }
      }
      return null;
   }

   /** 清除自定义图标（先备份），回到该内容的默认图标（炮塔 = 原版双管整图；其余 = 主体贴图即图标）。 */
   private static void resetIcon(Path projectRoot, String cn, String defaultIconRegion, Runnable onSaved) {
      Path icon = iconFile(projectRoot, cn);
      try {
         if (!Files.isRegularFile(icon)) {
            Vars.ui.showInfoToast("当前没有自定义图标", 2.0F);
            return;
         }
         Files.copy(icon, icon.resolveSibling(icon.getFileName() + ".bak-" + System.currentTimeMillis()),
            StandardCopyOption.REPLACE_EXISTING);
         Files.delete(icon);
         // 11/29 炮塔：默认图标不是「主体贴图」，而是原版 duo 整块图标（游戏内 fullOverride 指这张图）。
         // 只删不补的话游戏内会退回引擎合成的「大底座+小炮身」，图标反而更反常，所以立刻补回默认图。
         if (defaultIconRegion != null && !defaultIconRegion.isEmpty()) {
            Pixmap pm = PaintUI.vanillaPixmap(defaultIconRegion);
            if (pm != null) {
               try {
                  Files.createDirectories(icon.getParent());
                  PixmapIO.writePng(new Fi(icon.toFile()), pm);
               } finally {
                  pm.dispose();
               }
            }
         }
         Vars.ui.showInfoToast("已清除自定义图标，恢复默认图标（重新打包后生效）", 3.0F);
         if (onSaved != null) {
            onSaved.run();
         }
      } catch (Exception e) {
         Vars.ui.showInfo("清除图标失败: " + e);
      }
   }

   /**
    * 一次框选弹窗的全部状态。三层关系：
    *   src = 无界总预览贴图；disp = 有界总框选预览窗口的显示画布；黄框 = 窗口内的框选。
    * 所有拖动监听只改数值 + 重画，不重建任何 actor。
    */
   static final class CropState {
      Pixmap src;      // 无界总预览贴图（世界）
      Pixmap disp;     // 有界窗口的显示画布（DISP×DISP，y 向下）
      int sw, sh;      // 总预览贴图像素尺寸
      float zoom;      // 显示像素 / 源图像素
      int vw, vh;      // 有界窗口覆盖的源图像素尺寸
      final float[] b = new float[6];  // 预览X, 预览Y, 框内X, 框内Y, 宽W, 高H（均为源图像素，Y 向上为正）
      Texture canvasTex, previewTex;
      Image canvas, preview;
      Label info;
      TextField[] fields;
      boolean suppress;    // 程序回写输入框时禁止 changed 回调递归
      Runnable repaint;
   }

   /** 钳制：W/H 不超过有界窗口；框内偏移保证黄框完全落在窗口之内；(X,Y) 可走到 ±MAX_VIEW。 */
   static void clamp(CropState st) {
      st.b[P_W] = Math.max(1.0F, Math.min(st.vw, st.b[P_W]));
      st.b[P_H] = Math.max(1.0F, Math.min(st.vh, st.b[P_H]));
      st.b[P_VX] = Math.max(-MAX_VIEW, Math.min(MAX_VIEW, st.b[P_VX]));
      st.b[P_VY] = Math.max(-MAX_VIEW, Math.min(MAX_VIEW, st.b[P_VY]));
      float lx = Math.max(0.0F, (st.vw - st.b[P_W]) / 2.0F);
      float ly = Math.max(0.0F, (st.vh - st.b[P_H]) / 2.0F);
      st.b[P_BX] = Math.max(-lx, Math.min(lx, st.b[P_BX]));
      st.b[P_BY] = Math.max(-ly, Math.min(ly, st.b[P_BY]));
   }

   /** 世界坐标（相对总预览贴图中心，Y 向上）→ 总预览贴图像素坐标（y 向下）。 */
   static int[] worldToSrc(CropState st, float wx, float wy) {
      return new int[]{Math.round(st.sw / 2.0F + wx), Math.round(st.sh / 2.0F - wy)};
   }

   /** 黄框中心的世界坐标 = 有界窗口中心 (X,Y) + 框在窗口内的偏移。 */
   static float[] frameCenterWorld(CropState st) {
      return new float[]{st.b[P_VX] + st.b[P_BX], st.b[P_VY] + st.b[P_BY]};
   }

   /** 黄框中心换算成总预览贴图像素坐标，裁切与预览都用它。 */
   static int[] frameCenterSrc(CropState st) {
      float[] c = frameCenterWorld(st);
      return worldToSrc(st, c[0], c[1]);
   }

   /** 黄框在有界窗口显示画布上的矩形 {x0, y0, x1, y1}（y 向下）；clamp 后必然落在 [0,DISP] 内。 */
   static int[] frameRectDisp(CropState st) {
      float cx = DISP / 2.0F + st.b[P_BX] * st.zoom;
      float cy = DISP / 2.0F - st.b[P_BY] * st.zoom;
      float w = st.b[P_W] * st.zoom, h = st.b[P_H] * st.zoom;
      return new int[]{
         Math.round(cx - w / 2.0F), Math.round(cy - h / 2.0F),
         Math.round(cx + w / 2.0F), Math.round(cy + h / 2.0F)};
   }

   /** 窗口局部坐标（x 向右、y 向上）→ 世界坐标。 */
   static float[] dispToWorld(CropState st, float x, float y) {
      return new float[]{
         st.b[P_VX] + (x - DISP / 2.0F) / st.zoom,
         st.b[P_VY] + (y - DISP / 2.0F) / st.zoom};
   }

   /** 世界坐标 → 窗口显示画布坐标（y 向下）。 */
   static int[] worldToDisp(CropState st, float wx, float wy) {
      return new int[]{
         Math.round(DISP / 2.0F + (wx - st.b[P_VX]) * st.zoom),
         Math.round(DISP / 2.0F - (wy - st.b[P_VY]) * st.zoom)};
   }

   public static void show(Path projectRoot, String contentName, Path mainTex, Runnable onSaved) {
      show(projectRoot, contentName, mainTex, onSaved, null);
   }

   /**
    * @param ammoKindType 程序绘制类弹药的 json type：总预览合成不出贴图时，用它按弹药种类
    *                     生成的默认图标当框选源图（否则会退到工程 preview.png，框选出来的不是图标）
    */
   public static void show(Path projectRoot, String contentName, Path mainTex, Runnable onSaved, String ammoKindType) {
      // 源图：优先「总预览」合成贴图（含所有层，无界）；再按种类生成的默认图标；最后退回单张贴图
      Pixmap src = null;
      try {
         src = ContentPreviewUI.compositePixmap();
      } catch (Throwable ignored) {
      }
      if (src == null && ammoKindType != null) {
         try {
            src = AmmoKindIcon.pixmap(ammoKindType);
         } catch (Throwable ignored) {
         }
      }
      if (src == null) {
         Path p = resolveSource(projectRoot, contentName, mainTex);
         if (p == null) {
            Vars.ui.showInfo("此内容没有可框选的贴图。\n请先导入主体贴图，或用颜色编辑生成图标后再试。");
            return;
         }
         try {
            src = new Pixmap(new Fi(p.toFile()));
         } catch (Exception e) {
            Vars.ui.showInfo("无法读取贴图: " + e);
            return;
         }
      }

      final CropState st = new CropState();
      st.src = src;
      st.sw = Math.max(1, src.getWidth());
      st.sh = Math.max(1, src.getHeight());
      // 选一个让总预览贴图占有界窗口约 60~80% 的整数倍率
      float target = DISP * 0.62F / Math.max(st.sw, st.sh);
      float[] choices = {0.5F, 1.0F, 2.0F, 3.0F, 4.0F, 6.0F, 8.0F};
      st.zoom = 8.0F;
      for (float c : choices) {
         if (c >= target) { st.zoom = c; break; }
      }
      st.vw = Math.max(1, (int)Math.ceil(DISP / st.zoom));
      st.vh = st.vw;
      st.disp = new Pixmap(DISP, DISP);
      // 默认：黄框自动贴合中心窗口里的主体内容（正方形），窗口中心移到该内容中心。
      // 以前默认 = 整张总预览，图标几乎全透明；且保存时又偷偷裁空白，导致预览与图标不一致。
      float[] fit = contentFrame(src, st.vw);
      if (fit != null) {
         st.b[P_VX] = fit[0];
         st.b[P_VY] = fit[1];
         st.b[P_W] = fit[2];
         st.b[P_H] = fit[3];
      } else {
         st.b[P_W] = Math.min(st.sw, st.vw);
         st.b[P_H] = Math.min(st.sh, st.vh);
      }

      final boolean[] closed = {false};
      final Runnable disposeAll = () -> {
         if (closed[0]) return;
         closed[0] = true;
         if (st.canvasTex != null) { st.canvasTex.dispose(); st.canvasTex = null; }
         if (st.previewTex != null) { st.previewTex.dispose(); st.previewTex = null; }
         st.disp.dispose();
         st.src.dispose();
      };

      final BaseDialog d = new BaseDialog("图标框选 - " + contentName);
      Table c = d.cont;
      c.defaults().pad(4.0F);
      c.add("[lightgray]"
         + "[accent]总预览贴图[]（主体+全部合成层）是无界的；[accent]总框选预览[] 是[accent]有界窗口[]"
         + "（蓝框=窗口边界，青框=总预览贴图范围，棋盘=贴图之外）。\n"
         + "用 [accent]预览 X/Y[] 或右侧箭头移动这个有界窗口；"
         + "[accent]黄色方框只能在这个窗口内框选[]，用框内 X/Y 微调位置、上方 H / 右侧 W 黄矩形调框大小。\n"
         + "[accent]框选内容就是最终图标[]：右侧图标预览 = 保存结果（棋盘 = 透明，等比不拉伸）。\n"
         + "打开时黄框自动贴合中心主体，可用「贴合主体」一键复位；保存为 sprites/<名字>-full.png，重新打包并重启游戏后生效。[]")
         .left().width(700.0F).wrap().padBottom(6.0F);
      c.row();

      // 主体两栏：左 = 有界总框选预览 + 数值；右 = 按「多贴图编辑」排布的 4 箭头 + 2 黄矩形
      Table body = new Table();
      Table leftCol = new Table();

      st.canvas = new Image();
      st.canvas.touchable = Touchable.disabled;   // 用户要求：总框选预览不接受界面拖动
      leftCol.add(st.canvas).size(DISP, DISP).padBottom(6.0F);
      leftCol.row();

      Table infoRow = new Table();
      st.info = new Label("");
      infoRow.add(st.info).left().width(420.0F);
      infoRow.add("[lightgray]图标预览[]").padRight(4.0F);
      st.preview = new Image();
      st.preview.setScaling(Scaling.fit);   // 等比显示，绝不把宽扁的框选拉伸成正方形
      infoRow.add(st.preview).size(64.0F, 64.0F);
      leftCol.add(infoRow).left().padBottom(4.0F);
      leftCol.row();

      // 6 个数值输入：前两个移动有界窗口，中两个移动窗口内的方框，后两个是方框尺寸
      String[] labels = {"预览 X", "预览 Y", "框内 X", "框内 Y", "宽 W", "高 H"};
      st.fields = new TextField[6];
      Table num = new Table();
      for (int i = 0; i < 6; i++) {
         if (i == 3) num.row();
         final int idx = i;
         num.add(labels[i] + " ").right();
         TextField tf = new TextField("0");
         tf.setMaxLength(8);
         tf.setFilter((f, ch) -> Character.isDigit(ch) || ch == '-');
         tf.changed(() -> {
            if (st.suppress || st.repaint == null) return;
            try {
               st.b[idx] = Float.parseFloat(tf.getText().trim());
               clamp(st);
               st.suppress = true;      // 打字期间不回写输入框，避免光标跳动
               st.repaint.run();
               st.suppress = false;
            } catch (Exception ignored) {
            }
         });
         st.fields[i] = tf;
         num.add(tf).width(70.0F).padRight(10.0F);
      }
      leftCol.add(num).left().padBottom(4.0F);

      // 右栏控件组：用 WidgetGroup 按 controlCenters() 的中心点精确摆放，
      // 4 个箭头相对中心方块严格中心对称；H 在 ▲ 外侧上方、W 在 ▶ 外侧右方。
      Table rightCol = new Table();
      rightCol.add("[accent]箭头 / 黄矩形：移动总框选预览、调框大小[]").left().padBottom(4.0F);
      rightCol.row();
      WidgetGroup cross = new WidgetGroup();
      float[][] cc = controlCenters();
      addCentered(cross, new Image(rectStyle().up), 30.0F, 30.0F, cc[0]);   // 中心黄色空心小方块
      addCentered(cross, arrow("▲", UP, st), 52.0F, 34.0F, cc[1]);
      addCentered(cross, arrow("▼", DOWN, st), 52.0F, 34.0F, cc[2]);
      addCentered(cross, arrow("◀", LEFT, st), 52.0F, 34.0F, cc[3]);
      addCentered(cross, arrow("▶", RIGHT, st), 52.0F, 34.0F, cc[4]);
      addCentered(cross, rectButton("H", SIZE_H, st), 44.0F, 36.0F, cc[5]);  // ▲ 外侧上方，只测 Y 向量
      addCentered(cross, rectButton("W", SIZE_W, st), 44.0F, 36.0F, cc[6]);  // ▶ 外侧右方，只测 X 向量
      rightCol.add(cross).size(CONTROL_W, CONTROL_H).left().padBottom(10.0F);
      rightCol.row();
      rightCol.add("[lightgray]单击 = 1px 微调；按住拖动 = 连续调节。\n"
         + "▲▼ 拖动只看鼠标 Y 位移、◀▶ 只看 X 位移（与多贴图编辑一致）。\n"
         + "▲ 外侧 H 改框高，▶ 外侧 W 改框宽；四个箭头移动有界窗口。[]")
         .left().wrap().width(260.0F);

      body.add(leftCol).top().padRight(24.0F);
      body.add(rightCol).top().width(270.0F);
      c.add(body).left().padBottom(4.0F);
      c.row();

      st.repaint = () -> {
         try {
            render(st);
            syncFieldsExt(st);
         } catch (Throwable ignored) {
         }
      };

      // 用户要求：总框选预览不提供界面拖动（画布 touchable=disabled，不挂任何输入监听）；
      // 移动窗口只用右侧四箭头 / 预览 X/Y，调方框只用两个黄矩形 / 框内 X/Y / W/H。

      B.button(c, "全图", "Select All", () -> {
         st.b[P_VX] = 0.0F; st.b[P_VY] = 0.0F; st.b[P_BX] = 0.0F; st.b[P_BY] = 0.0F;
         st.b[P_W] = Math.min(st.sw, st.vw); st.b[P_H] = Math.min(st.sh, st.vh);
         clamp(st);
         st.repaint.run();
      }, 90.0F, 42.0F);
      B.button(c, "贴合主体", "Fit Subject", () -> {
         float[] f = contentFrame(st.src, st.vw);
         if (f == null) {
            Vars.ui.showInfo("总预览贴图里没有可见像素");
            return;
         }
         st.b[P_VX] = f[0]; st.b[P_VY] = f[1];
         st.b[P_BX] = 0.0F; st.b[P_BY] = 0.0F;
         st.b[P_W] = f[2]; st.b[P_H] = f[3];
         clamp(st);
         st.repaint.run();
      }, 100.0F, 42.0F);
      B.button(c, "框居中", "Center Frame", () -> {
         st.b[P_BX] = 0.0F; st.b[P_BY] = 0.0F;
         clamp(st);
         st.repaint.run();
      }, 90.0F, 42.0F);
      B.button(c, "保存为图标", "Save Icon", () -> {
         try {
            int[] ctr = frameCenterSrc(st);
            // 框选即所得：保存的就是右侧预览同源的那张 crop()，不做任何后处理。
            Pixmap out = crop(st.src, ctr[0], ctr[1],
               Math.max(1, Math.round(st.b[P_W])), Math.max(1, Math.round(st.b[P_H])));
            if (visibleBounds(out) == null) {
               out.dispose();
               Vars.ui.showInfo("框选区域里没有可见像素，图标未保存。\n"
                  + "请点「贴合主体」，或用 [accent]预览 X/Y[] / 箭头把有界窗口移到总预览贴图上。");
               return;
            }
            Path sprites = projectRoot.resolve("sprites");
            Files.createDirectories(sprites);
            Path dest = iconFile(projectRoot, contentName);
            if (Files.isRegularFile(dest)) {
               Files.copy(dest, dest.resolveSibling(dest.getFileName() + ".bak-" + System.currentTimeMillis()),
                  StandardCopyOption.REPLACE_EXISTING);
            }
            PixmapIO.writePng(new Fi(dest.toFile()), out);
            int ow = out.getWidth(), oh = out.getHeight();
            out.dispose();
            d.hide();
            disposeAll.run();
            Vars.ui.showInfoToast("图标已保存为 sprites/" + dest.getFileName()
               + "（" + ow + "×" + oh + "，与右侧预览一致；重新打包后游戏内生效）", 4.0F);
            if (onSaved != null) onSaved.run();
         } catch (Exception ex) {
            Vars.ui.showInfo("保存图标失败: " + ex);
         }
      }, 150.0F, 42.0F);
      B.button(c, "返回", "Back", () -> {
         d.hide();
         disposeAll.run();
      }, 90.0F, 42.0F);

      st.repaint.run();
      d.show();
   }

   /** 重画有界窗口：棋盘背景 / 总预览贴图范围 / 窗口边界 / 黄色方框 / 图标预览。 */
   static void render(CropState st) {
      int[] r = frameRectDisp(st);
      int bx0 = r[0], by0 = r[1], bx1 = r[2], by1 = r[3];
      for (int dy = 0; dy < DISP; dy++) {
         // 显示行 dy -> 世界 y（Y 向上）
         float wy = st.b[P_VY] + (DISP / 2.0F - dy) / st.zoom;
         int sy = Math.round(st.sh / 2.0F - wy);
         boolean rowOut = dy < by0 || dy >= by1;
         for (int dx = 0; dx < DISP; dx++) {
            float wx = st.b[P_VX] + (dx - DISP / 2.0F) / st.zoom;
            int sx = Math.round(st.sw / 2.0F + wx);
            int px = (sx >= 0 && sy >= 0 && sx < st.sw && sy < st.sh) ? st.src.get(sx, sy) : 0;
            if ((px & 0xFF) <= 8) {
               px = ((dx / 16 + dy / 16) & 1) == 0 ? BG : BG_ALT;   // 贴图之外 / 透明 -> 棋盘
            }
            if (rowOut || dx < bx0 || dx >= bx1) {
               int rr = (int)(((px >>> 24) & 255) * 0.55F);
               int gg = (int)(((px >>> 16) & 255) * 0.55F);
               int bb = (int)(((px >>> 8) & 255) * 0.55F);
               px = (rr << 24) | (gg << 16) | (bb << 8) | (px & 0xFF);
            }
            st.disp.set(dx, dy, px);
         }
      }
      // 青框：总预览贴图在有界窗口里的范围（无界世界的可视部分边界）
      int[] tl = worldToDisp(st, -st.sw / 2.0F, st.sh / 2.0F);
      int[] br = worldToDisp(st, st.sw / 2.0F, -st.sh / 2.0F);
      pxRect(st.disp, tl[0], tl[1], br[0], br[1], BOUNDS);
      // 蓝框：有界窗口自身的边界
      pxRect(st.disp, 0, 0, DISP - 1, DISP - 1, VIEW_FRAME);
      pxRect(st.disp, 1, 1, DISP - 2, DISP - 2, VIEW_FRAME);
      // 黄框：图标框选范围（只在窗口内）
      pxRect(st.disp, bx0, by0, bx1, by1, FRAME_DARK);
      pxRect(st.disp, bx0 + 1, by0 + 1, bx1 - 1, by1 - 1, FRAME);
      int cx = (bx0 + bx1) / 2, cy = (by0 + by1) / 2;
      pxLine(st.disp, cx - 4, cy, cx + 4, cy, FRAME);
      pxLine(st.disp, cx, cy - 4, cx, cy + 4, FRAME);

      if (st.canvasTex != null) st.canvasTex.dispose();
      st.canvasTex = new Texture(st.disp);
      st.canvas.setDrawable(new TextureRegion(st.canvasTex));

      // 预览与保存共用同一张 crop()：先裁出最终图标，再等比降采样显示，绝不重新从源图取样/拉伸。
      int[] ctr = frameCenterSrc(st);
      int cw = Math.max(1, Math.round(st.b[P_W])), ch = Math.max(1, Math.round(st.b[P_H]));
      Pixmap raw = crop(st.src, ctr[0], ctr[1], cw, ch);
      Pixmap cp = previewPixmap(raw);
      raw.dispose();
      if (st.previewTex != null) st.previewTex.dispose();
      st.previewTex = new Texture(cp);
      st.preview.setDrawable(new TextureRegion(st.previewTex));
      cp.dispose();

      st.info.setText("[accent]总框选预览 (X=" + Math.round(st.b[P_VX]) + ", Y=" + Math.round(st.b[P_VY]) + ")[]"
         + "  有界窗口 " + st.vw + "×" + st.vh + " px\n"
         + "框选 中心=(" + Math.round(st.b[P_VX] + st.b[P_BX]) + "," + Math.round(st.b[P_VY] + st.b[P_BY]) + ")"
         + "  尺寸 " + cw + "×" + ch + " px\n"
         + "[accent]输出图标 " + cw + "×" + ch + " px（= 框选内容，与预览一致）[]");
   }

   /** 供 repaint 调用：程序回写 6 个输入框（打字期间跳过以免光标跳动）。 */
   private static void syncFieldsExt(CropState st) {
      if (st.suppress || st.fields == null) return;
      st.suppress = true;
      for (int i = 0; i < 6; i++) {
         st.fields[i].setText(String.valueOf(Math.round(st.b[i])));
      }
      st.suppress = false;
   }

   /** 局部坐标（x 右、y 上）是否落在黄框内。 */
   static boolean hitFrame(CropState st, float x, float y) {
      int[] r = frameRectDisp(st);
      float dy = DISP - y;   // 局部 y 向上 -> 显示画布 y 向下
      return x >= r[0] && x < r[2] && dy >= r[1] && dy < r[3];
   }

   /** 带边界检查的单点绘制，避免 Pixmap.drawRect/drawLine 在越界时抛异常。 */
   private static void px(Pixmap pm, int x, int y, int color) {
      if (x >= 0 && y >= 0 && x < pm.getWidth() && y < pm.getHeight()) pm.set(x, y, color);
   }

   private static void pxLine(Pixmap pm, int x0, int y0, int x1, int y1, int color) {
      int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0);
      int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
      int err = dx - dy;
      while (true) {
         px(pm, x0, y0, color);
         if (x0 == x1 && y0 == y1) break;
         int e2 = 2 * err;
         if (e2 > -dy) { err -= dy; x0 += sx; }
         if (e2 < dx) { err += dx; y0 += sy; }
      }
   }

   private static void pxRect(Pixmap pm, int x0, int y0, int x1, int y1, int color) {
      if (x1 < x0 || y1 < y0) return;
      pxLine(pm, x0, y0, x1, y0, color);
      pxLine(pm, x0, y1, x1, y1, color);
      pxLine(pm, x0, y0, x0, y1, color);
      pxLine(pm, x1, y0, x1, y1, color);
   }

   /** 箭头按钮：单击 = 沿自身方向 1px；拖动 = ▲▼ 只测 Y 向量、◀▶ 只测 X 向量（照抄 lyrArrowDrag）。 */
   private static TextButton arrow(String text, int kind, CropState st) {
      TextButton b = new TextButton(text, Styles.flatt);
      b.getLabel().setColor(Color.white);   // 与多贴图编辑界面里的白色三角箭头一致
      b.addListener(controlDrag(kind, st));
      return b;
   }

   /** 黄矩形按钮（多贴图编辑同款黄色空心框）：拖动改 W / H；界面上只有两个按钮。 */
   private static TextButton rectButton(String text, int kind, CropState st) {
      TextButton b = new TextButton(text, rectStyle());
      b.addListener(controlDrag(kind, st));
      return b;
   }

   private static TextButtonStyle rectStyle() {
      if (rectStyle == null) {
         Pixmap pm = new Pixmap(36, 28);
         for (int y = 0; y < 28; y++) {
            for (int x = 0; x < 36; x++) {
               boolean edge = x <= 2 || x >= 33 || y <= 2 || y >= 25;
               pm.set(x, y, edge ? Color.rgba8888(0.95F, 0.85F, 0.30F, 0.90F) : 0);
            }
         }
         TextureRegionDrawable drawable = new TextureRegionDrawable(new TextureRegion(new Texture(pm)));
         pm.dispose();
         rectStyle = new TextButtonStyle(Styles.flatt);
         rectStyle.up = drawable;
         rectStyle.down = drawable;
         rectStyle.over = drawable;
         rectStyle.checked = null;
         rectStyle.fontColor = Color.yellow;
      }
      return rectStyle;
   }

   /**
    * 统一的拖动监听（箭头 + 黄矩形共用）。
    * 断触修复：touchDown 返回 true → Scene 注册 touchFocus；用 e.stageX/stageY 全局坐标算增量；
    * 拖动过程中只改 st.b 并重画，绝不移除/重建按钮 actor。
    */
   private static InputListener controlDrag(int kind, CropState st) {
      return new InputListener() {
         private float lx, ly, travelled;
         private boolean drag;

         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (btn != KeyCode.mouseLeft) return false;
            lx = e.stageX; ly = e.stageY;
            travelled = 0.0F;
            drag = true;
            return true;
         }

         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            if (!drag) return;
            float dsx = e.stageX - lx, dsy = e.stageY - ly;
            travelled += Math.abs(dsx) + Math.abs(dsy);
            lx = e.stageX; ly = e.stageY;
            applyStep(st, kind, dsx / st.zoom, dsy / st.zoom, false);
            clamp(st);
            st.repaint.run();
         }

         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (drag && travelled < 3.0F) {
               applyStep(st, kind, 0.0F, 0.0F, true);   // 纯点击 = 1px 单步
               clamp(st);
               st.repaint.run();
            }
            drag = false;
         }
      };
   }

   /**
    * 控件数值变更（静态可单测）。箭头【严格照抄 ContentPreviewUI.lyrArrowDrag()】，不按贴图方向臆断：
    *  · ▲ 与 ▼ 拖动功能完全一致：只监测鼠标 Y 向量，直接 += my（带符号，不取绝对值）；
    *  · ◀ 与 ▶ 拖动功能完全一致：只监测鼠标 X 向量，直接 += mx；
    *  · 只有纯单击（clicked）才按各自方向做 1px 单步，与 lyrArrowDrag.clicked 一致。
    * 黄矩形：右侧 W 只取 X 向量、上方 H 只取 Y 向量（与 makeScaleHandle 的 sx/sy 同款轴向）。
    */
   static void applyStep(CropState st, int k, float mx, float my, boolean click) {
      float step = 1.0F;
      switch (k) {
         case UP, DOWN -> st.b[P_VY] += click ? (k == UP ? step : -step) : my;
         case LEFT, RIGHT -> st.b[P_VX] += click ? (k == RIGHT ? step : -step) : mx;
         case SIZE_W -> st.b[P_W] += click ? step : 2.0F * mx;
         case SIZE_H -> st.b[P_H] += click ? step : 2.0F * my;
         case SIZE_BOTH -> {
            float dd = click ? 0.5F : (mx + my);
            st.b[P_W] += 2.0F * dd;
            st.b[P_H] += 2.0F * dd;
         }
         default -> { }
      }
   }

   /**
    * 把 crop() 的最终结果等比降采样到最长边 ≤128，透明处铺棋盘底。
    * 与旧版区别：不再从源图按框参数重新取样（会和 crop 的越界处理产生偏差），
    * 也不允许 UI 把它拉伸变形 —— 预览就是最终图标的等比缩小版。
    */
   static Pixmap previewPixmap(Pixmap raw) {
      int w = raw.getWidth(), h = raw.getHeight();
      float s = Math.min(1.0F, 128.0F / Math.max(w, h));
      int pw = Math.max(1, Math.round(w * s));
      int ph = Math.max(1, Math.round(h * s));
      Pixmap out = new Pixmap(pw, ph);
      for (int y = 0; y < ph; y++) {
         int sy = y * h / ph;
         for (int x = 0; x < pw; x++) {
            int sx = x * w / pw;
            int px = raw.get(sx, sy);
            if ((px & 0xFF) <= 8) {
               px = ((x / 8 + y / 8) & 1) == 0 ? BG : BG_ALT;
            }
            out.set(x, y, px);
         }
      }
      return out;
   }

   /** 可见像素（alpha &gt; 8）的包围盒 {x0,y0,x1,y1}；全透明返回 null。 */
   static int[] visibleBounds(Pixmap src) {
      int w = src.getWidth(), h = src.getHeight();
      int x0 = w, y0 = h, x1 = -1, y1 = -1;
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            if ((src.get(x, y) & 0xFF) > 8) {
               if (x < x0) x0 = x;
               if (x > x1) x1 = x;
               if (y < y0) y0 = y;
               if (y > y1) y1 = y;
            }
         }
      }
      return x1 < x0 ? null : new int[]{x0, y0, x1, y1};
   }

   /**
    * 「贴合主体」的框参数：{VX, VY, W, H}，框内偏移为 0。
    * 只在【中心 maxSide×maxSide 源图区域】（也就是默认有界窗口看得见的范围）里找可见包围盒：
    * 单位武器层常被摆到几百像素外，若按整张无界合成图求包围盒，中心会落在两团内容之间的空白处。
    * 以该包围盒中心作为窗口中心，边长取 max(宽,高)+4 补成正方形，
    * 于是打开框选时黄框就框住主体，且【框选内容 == 预览 == 保存的图标】，无需任何保存后处理。
    * 中心区域全透明返回 null，调用方退回「整张总预览」。
    */
   static float[] contentFrame(Pixmap src, float maxSide) {
      int sw = src.getWidth(), sh = src.getHeight();
      int half = Math.max(1, (int)Math.ceil(maxSide / 2.0F));
      int x0 = Math.max(0, sw / 2 - half), x1 = Math.min(sw, sw / 2 + half);
      int y0 = Math.max(0, sh / 2 - half), y1 = Math.min(sh, sh / 2 + half);
      int bx0 = x1, by0 = y1, bx1 = -1, by1 = -1;
      for (int y = y0; y < y1; y++) {
         for (int x = x0; x < x1; x++) {
            if ((src.get(x, y) & 0xFF) > 8) {
               if (x < bx0) bx0 = x;
               if (x > bx1) bx1 = x;
               if (y < by0) by0 = y;
               if (y > by1) by1 = y;
            }
         }
      }
      if (bx1 < bx0) {
         return null;
      }
      float bcx = (bx0 + bx1) / 2.0F, bcy = (by0 + by1) / 2.0F;
      float wx = bcx - sw / 2.0F, wy = sh / 2.0F - bcy;
      float side = Math.min(maxSide, Math.max(bx1 - bx0 + 1, by1 - by0 + 1) + 4.0F);
      return new float[]{wx, wy, Math.max(1.0F, side), Math.max(1.0F, side)};
   }

   /**
    * 图标归一化：裁掉全透明边，再居中补成正方形。
    * 【运行时已不再调用】——上一轮它只在保存时偷偷改图，导致「图标与预览不一致」。
    * 现改为 contentFrame() 在打开时就把框设成同样结果，做到所见即所得。
    * 保留本方法仅供离线工具 RegenIcons 修复历史图标，以及测试断言两者等价。
    */
   static Pixmap normalizeIcon(Pixmap src) {
      int[] b = visibleBounds(src);
      if (b == null) {
         return src;
      }
      int bw = b[2] - b[0] + 1, bh = b[3] - b[1] + 1;
      int side = Math.max(bw, bh) + 4;
      Pixmap out = new Pixmap(side, side);
      out.draw(src, (side - bw) / 2, (side - bh) / 2, b[0], b[1], bw, bh);
      src.dispose();
      return out;
   }

   /** 以 (cx,cy) 为中心裁 w×h；越界部分保持透明，因此 (X,Y) 可以移到总预览贴图之外（无界）。 */
   static Pixmap crop(Pixmap src, int cx, int cy, int w, int h) {
      Pixmap out = new Pixmap(w, h);
      int x0 = cx - w / 2, y0 = cy - h / 2;
      int sx0 = Math.max(0, x0), sy0 = Math.max(0, y0);
      int sx1 = Math.min(src.getWidth(), x0 + w);
      int sy1 = Math.min(src.getHeight(), y0 + h);
      if (sx1 > sx0 && sy1 > sy0) {
         out.draw(src, sx0 - x0, sy0 - y0, sx0, sy0, sx1 - sx0, sy1 - sy0);
      }
      return out;
   }
}
