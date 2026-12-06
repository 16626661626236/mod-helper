package newtest;

import arc.Core;
import arc.Files.FileType;
import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.graphics.g2d.TextureAtlas.TextureAtlasData;
import arc.input.KeyCode;
import arc.math.geom.Vec2;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.style.BaseDrawable;
import arc.scene.style.Drawable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.Button;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.Slider;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextButton.TextButtonStyle;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Cell;
import arc.scene.ui.layout.Table;
import arc.struct.Seq;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;

public class PaintUI {
   private static final int TRANSPARENT = 0;
   // 工具模式：0=无（默认，画布不响应绘制/拖动） / 1=画笔 / 2=橡皮 / 3=拖动 / 4=取色笔。
   // 四个模式按钮是互斥的「持续生效」开关：点一次选中（黄框），再点一次回到「无」。
   private static final int TOOL_NONE = 0;
   private static final int TOOL_BRUSH = 1;
   private static final int TOOL_ERASER = 2;
   private static final int TOOL_DRAG = 3;
   private static final int TOOL_PICK = 4;
   private static int tool = TOOL_NONE;
   private static Path jsonFile;
   private static String genericName = "newart";
   private static JsonValue memoryRoot;
   private static boolean spriteEditMode;
   private static String folderName;
   private static String editSubDir;
   // 11/14：本会话保存贴图用的子目录（可含 '/'，如 blocks/environment）。
   // editSprite 在 show() 之后（对话框异步存活期间）就把 editSubDir 清空了，
   // 保存时 findSpriteFile 拿不到子目录 → 退化成 Files.walk，命中 sprites/blocks/ 的旧副本，
   // 而打包时 ModMaker.packSkipDuplicate 只保留 sprites/blocks/environment/ 那份，
   // 于是用户看到「保存提示成功，但图没变」。这里在 show() 里同步刻一份，活到画布关闭。
   private static String saveSubDir;
   private static ModState mod;
   private static JsonValue root;
   private static Runnable onSaved;
   private static final List<PaintUI.Layer> layers = new ArrayList<>();
   private static int canvasW = 96;
   private static int canvasH = 96;
   private static final int DISPLAY = 384;
   private static int zoomX = 1;
   private static int zoomY = 1;
   private static boolean zoomOpen = false;
   private static Slider zoomSlider;
   private static Label zoomLabel;
   private static boolean brushMode = false;
   private static boolean eraserMode = false;
   private static int brushColor = Color.white.rgba8888();
   private static int brushSize = 2;
   // 几何形状工具：shapeMode 0=关 / 1=圆形 / 2=矩形 / 3=三角形；shapeTransparent=用透明色画（擦出形状区域）
   private static int shapeMode = 0;
   private static boolean shapeTransparent = false;
   // 形状实时预览：拖拽中(shapeDrawing)与松开后待放置(shapePlaced)都不写 brushLayer/compPixmap，
   // 只在显示缓冲上叠加；点「应用形状」才固化。定下后可用右侧四箭头移动。
   private static boolean shapeDrawing = false;
   private static boolean shapePlaced = false;
   private static float shapeX1 = 0.0F;
   private static float shapeY1 = 0.0F;
   private static float shapeX2 = 0.0F;
   private static float shapeY2 = 0.0F;
   private static int shapeKind = 0;
   private static int shapeColor = 0;
   private static boolean shapeErase = false;
   private static Pixmap shapeDisplay;
   private static Label shapeInfoLb;
   // 定下形状时生成一次像素掩码：之后「移动」= 只把掩码整体搬到新位置，绝不重新栅格化、不改变形状。
   private static Pixmap shapeMask;
   private static float shapeAnchorX = 0.0F, shapeAnchorY = 0.0F;      // 拖拽定义形状时的起点
   private static float shapeMoveRemX = 0.0F, shapeMoveRemY = 0.0F;    // 亚像素位移余量（放大后跟手）
   private static boolean shapeCanvasMoving = false;                    // 画布内按住已放置形状整体拖动
   private static float shapeCanvasLastX = 0.0F, shapeCanvasLastY = 0.0F;
   // 右侧两个参数空位：显示并可直接编辑形状宽/高
   private static TextField shapeWField;
   private static TextField shapeHField;
   private static Label shapeWLabel;
   private static Label shapeHLabel;
   private static boolean shapeParamUpdating = false;
   // 四个箭头的种类：上下同功能（只测鼠标 Y 向量），左右同功能（只测 X 向量）。
   private static final int ARROW_UP = 0;
   private static final int ARROW_DOWN = 1;
   private static final int ARROW_LEFT = 2;
   private static final int ARROW_RIGHT = 3;
   private static int canvasBg = 0;
   private static Pixmap brushLayer;
   private static Pixmap compPixmap;
   private static BaseDialog dialog;
   private static Image canvasImg;
   private static Texture canvasTex;
   // 画笔/橡皮光标预览：每帧用真实鼠标位置换算到画布局部坐标（不依赖 enter/exit 事件），
   // 这样滚动、缩放、模态对话框挡住的场景都不会画出"残留光标"。
   private static final Vec2 cursorTmp = new Vec2();
   private static final Color cursorSavedColor = new Color();
   private static ScrollPane canvasScroll;
   // 11/26：「界面拖动/缩放」的平移量（显示像素，正=右/上）。走 Element.translation：只改绘制与命中坐标，
   // 不参与 Table 布局（Cell 尺寸/位置不会被 layout 打回）。不做范围夹取：拖多少移多少。
   // 整块画布的坐标换算（画笔/光标/形状）会跟着 translation 一起走，不会错位。
   private static float panX;
   private static float panY;
   // 按下那一刻的 stage 坐标 + 那一刻的平移量：拖动时按「按下点 → 当前点」的绝对位移算 panX/panY，
   // 这样每次拖动都从当帧真实位置起步，不依赖上一帧增量（丢一帧事件也不会累计错位）。
   private static float panLastStageX;
   private static float panLastStageY;
   private static float panStartX;
   private static float panStartY;
   private static float lastX = -1.0F;
   private static float lastY = -1.0F;
   private static final List<int[]> eraseRects = new ArrayList<>();
   private static Button brushBtn;
   private static Button panBtn;
   private static Button eraserBtn;
   private static Button pickBtn;
   private static Label modeLb;
   private static Image brushPreviewImg;
   private static Label brushPreviewLb;
   private static Cell<Image> brushPreviewCell;
   private static Cell<Image> canvasImgCell;
   private static final ArrayDeque<Pixmap> undoStack = new ArrayDeque<>();
   private static final ArrayDeque<Pixmap> redoStack = new ArrayDeque<>();
   private static int undoMax = 10;
   private static Texture prevOldTex = null;
   private static final Map<String, Pixmap> vanillaSrc = new HashMap<>();
   private static final Map<String, Pixmap> vanillaPages = new HashMap<>();
   private static Map<String, Object[]> vanillaRegs;
   private static Table recolorPanel;
   private static Pixmap recolorSrc;
   private static Pixmap recolorOverlay;
   private static boolean recolorOpen = false;
   public static boolean recolorAutoOpen = false;
   private static final int RECOLOR_MAX = 12;
   private static final int[] recolorOld = new int[RECOLOR_MAX];
   private static final int[] recolorNew = new int[RECOLOR_MAX];
   private static int recolorCount = 0;

   public static void showGeneric(ModState var0, String var1, Runnable var2) {
      genericName = var1;
      show(null, "sprites", var0, var2);
   }

   public static void editSprite(String var0, String var1, ModState var2, Runnable var3) {
      try {
         editSubDir = var1;
         JsonValue var4 = new JsonValue(ValueType.object);
         var4.addChild("region", new JsonValue(var0));
         memoryRoot = var4;
         genericName = var0;
         spriteEditMode = true;
         show(null, "sprites", var2, var3);
      } finally {
         memoryRoot = null;
         spriteEditMode = false;
         editSubDir = null;
      }
   }

   public static boolean importVanillaToProject(String var0, ModState var1, int var2, int var3, String var4, String var5) {
      try {
         // 空贴图：没有像素来源，直接把目标槽位写成全透明 png（等于什么都不显示）
         if (var0 == null || var0.trim().isEmpty()) {
            return writeEmptySprite(var1, var4, var5);
         }
         Pixmap var6 = vanillaPixmap(var0);
         if (var6 == null) {
            return false;
         } else {
            if (var2 > 0 && var3 > 0 && (var6.getWidth() != var2 || var6.getHeight() != var3)) {
               Pixmap var7 = scalePixmap(var6, var2, var3);
               var6.dispose();
               var6 = var7;
            }

            Path var10 = ModManager.projectRoot(var1).resolve("sprites");
            if (var4 != null && var4.length() > 0) {
               var10 = var10.resolve(var4);
            }

            Files.createDirectories(var10);
            Path var8 = var10.resolve(var5 + ".png");
            PixmapIO.writePng(new Fi(var8.toFile()), var6);
            var6.dispose();
            return true;
         }
      } catch (Exception var9) {
         appendPaintLog("importVanillaToProject 异常 vanilla=" + var0 + " :: " + var9);
         return false;
      }
   }

   /** 空贴图：把目标槽位写成全透明 png（尺寸沿用原文件，没有就 32×32），等于什么都不显示。 */
   public static boolean writeEmptySprite(ModState var0, String var1, String var2) {
      // 没有工程就不写盘：projectRoot(null) 会回退到 mods/myMod，等于凭空造出一个模组
      if (var0 == null) {
         return false;
      }
      try {
         return writeEmptySprite(ModManager.projectRoot(var0), var1, var2);
      } catch (Throwable var3) {
         return false;
      }
   }

   public static boolean writeEmptySprite(Path var0, String var1, String var2) {
      if (var0 == null || var2 == null || var2.trim().isEmpty()) {
         return false;
      }
      try {
         Path var3 = var0.resolve("sprites");
         if (var1 != null && var1.length() > 0) {
            var3 = var3.resolve(var1);
         }
         Files.createDirectories(var3);
         Path var4 = var3.resolve(var2 + ".png");
         int var5 = 32;
         int var6 = 32;
         if (Files.exists(var4)) {
            Pixmap var7 = null;
            try {
               var7 = new Pixmap(new Fi(var4.toFile()));
               var5 = Math.max(1, var7.getWidth());
               var6 = Math.max(1, var7.getHeight());
            } catch (Throwable var8) {
            } finally {
               if (var7 != null) {
                  var7.dispose();
               }
            }
         }
         Pixmap var9 = new Pixmap(var5, var6);
         PixmapIO.writePng(new Fi(var4.toFile()), var9);
         var9.dispose();
         return true;
      } catch (Throwable var10) {
         appendPaintLog("writeEmptySprite 异常 name=" + var2 + " :: " + var10);
         return false;
      }
   }

   public static void deleteSpriteDir(ModState var0, String var1, String var2) {
      try {
         if (var1 == null || var1.isEmpty()) {
            return;
         }

         Path var3 = ModManager.projectRoot(var0).resolve("sprites").resolve(var1).resolve(var2 + ".png");
         Files.deleteIfExists(var3);
      } catch (Exception var4) {
      }
   }

   /**
    * 加成方块顶图自愈：按「当前 type」把对应原版顶图（force/mend/overdrive-projector-top）写成 <name>-top.png。
    * 引擎事实：ForceProjector / MendProjector / OverdriveProjector 的 topRegion 由 @Load("@-top") 决定（= <name>-top），
    * 缺图时加速方块无旋转特效（特效为空）、护盾方块受击无闪光，且可能回退 error 贴图。
    * 直接从工程根目录写文件（不依赖 ModState），调用方传 projectRoot / sprites 子目录 / 内容名 / 当前 type。
    */
   public static void ensureBuffTop(Path projectRoot, String subDir, String name, String type) {
      try {
         String vanillaTop;
         if ("OverdriveProjector".equals(type)) {
            vanillaTop = "overdrive-projector-top";
         } else if ("MendProjector".equals(type)) {
            vanillaTop = "mend-projector-top";
         } else {
            vanillaTop = "force-projector-top";
         }

         Pixmap var1 = vanillaPixmap(vanillaTop);
         if (var1 == null) {
            appendPaintLog("ensureBuffTop 跳过：原版顶图缺失 " + vanillaTop);
            return;
         }

         Path var2 = projectRoot.resolve("sprites");
         if (subDir != null && !subDir.isEmpty()) {
            var2 = var2.resolve(subDir);
         }

         Files.createDirectories(var2);
         PixmapIO.writePng(new Fi(var2.resolve(name + "-top.png").toFile()), var1);
         var1.dispose();
      } catch (Throwable var3) {
         appendPaintLog("ensureBuffTop 异常 type=" + type + " :: " + var3);
      }
   }

   /**
    * 11/13 电池顶图：把原版 battery-top 写成 &lt;name&gt;-top.png。
    * 引擎事实：Battery.checkDrawDefault() 的 drawer 末位是 DrawRegion("-top")，
    * DrawRegion.load() = Core.atlas.find(&lt;name&gt;-top)，draw() 不判 found() ⇒ 缺图会画 error 贴图。
    * 与 ensureBuffTop 同一条落图路径（直接从工程根写文件，不依赖 ModState）。
    */
   public static void ensureBatteryTop(Path projectRoot, String subDir, String name) {
      try {
         Pixmap top = vanillaPixmap("battery-top");
         if (top == null) {
            appendPaintLog("ensureBatteryTop 跳过：原版顶图 battery-top 缺失");
            return;
         }
         Path dir = projectRoot.resolve("sprites");
         if (subDir != null && !subDir.isEmpty()) {
            dir = dir.resolve(subDir);
         }
         Files.createDirectories(dir);
         PixmapIO.writePng(new Fi(dir.resolve(name + "-top.png").toFile()), top);
         top.dispose();
      } catch (Throwable var4) {
         appendPaintLog("ensureBatteryTop 异常 :: " + var4);
      }
   }

   public static void show(Path var0, String var1, ModState var2, Runnable var3) {
      try {
         jsonFile = var0;
         folderName = var1;
         mod = var2;
         onSaved = var3;
         // 镜头缩放默认关闭（1x，面板收起）：原默认 4x 且滑条常驻底部，实际很少用
         zoomX = 1;
         zoomY = 1;
         zoomOpen = false;
         // 与 root/memoryRoot 同一个时机同步取值：editSprite 传进来的子目录必须在 show() 里
         // 立刻落成 saveSubDir，否则 editSprite 的 finally 一清空就再也找不回来。
         saveSubDir = editSubDir;
         root = memoryRoot != null ? memoryRoot : (var0 != null ? new JsonReader().parse(Files.readString(var0, StandardCharsets.UTF_8)) : null);
         layers.clear();
         if (root != null) {
            String[] var4 = mainTexFields();

            for (String var8 : var4) {
               String var9 = root.getString(var8, "");
               if (!var9.isEmpty()) {
                  layers.add(new PaintUI.Layer(var9));
               }
            }
         }

         brushLayer = new Pixmap(canvasW, canvasH);
         if (recolorSrc != null) {
            recolorSrc.dispose();
            recolorSrc = null;
         }

         if (recolorOverlay != null) {
            recolorOverlay.dispose();
            recolorOverlay = null;
         }

         recolorOpen = false;
         // 刚进入画图界面：不选中任何工具（「无」），画布不响应绘制/拖动。
         tool = TOOL_NONE;
         brushMode = false;
         eraserMode = false;
         shapeMode = 0;
         clearPendingShapeState();
         brushBtn = null;
         eraserBtn = null;
         panBtn = null;
         // 新一次打开编辑器从零位开始（画布还没布局，translation 会在首次拖动/缩放时重新夹取）
         panX = 0.0F;
         panY = 0.0F;
         canvasImgCell = null;
         shapeInfoLb = null;
         shapeWField = null;
         shapeHField = null;
         shapeWLabel = null;
         shapeHLabel = null;
         dialog = new BaseDialog("图片预览与编辑 - " + (var0 != null ? var0.getFileName() : genericName)) {
            {
               this.fillParent = true;
            }
         };
         dialog.setFillParent(true);
         // 顶行贴住标题下边界，返回按钮放到 Dialog 底部 buttons 行贴住下边界；
         // 中间省出的全部高度交给画布行（growY）。
         dialog.cont.top();
         dialog.cont.defaults().pad(2.0F);
         Table var26 = new Table();
         var26.center();
         final Table[] varZoomRow = new Table[1];
         // 11/24：原「镜头缩放」「拖动」两个按钮合并成一个「界面拖动/缩放」：
         // 点一下 = 展开倍率面板 + 进入界面拖动模式（按在画布上拖 = 平移视野，滚轮/滑条 = 缩放）；
         // 再点一次 = 收起面板并回到「无」。按钮的选中态以工具为准（不是以面板展开为准），
         // 这样先切到画笔再点它时不会出现「面板已展开 → 第二次点击变成无」的错位。
         panBtn = B.button(var26, "界面拖动/缩放", "Drag / Zoom", () -> {
            boolean on = tool != TOOL_DRAG;
            zoomOpen = on;
            if (varZoomRow[0] != null) {
               varZoomRow[0].visible = on;
            }
            setTool(on ? TOOL_DRAG : TOOL_NONE);
         }, 150.0F, 46.0F).padRight(6.0F).get();
         styleModeButton(panBtn);
         B.button(var26, "导入图片", "Import Image", () -> importImage(), 125.0F, 46.0F).padRight(6.0F);
         B.button(var26, "导入原版贴图", "Vanilla Tex", () -> vanillaImportDialog(), 125.0F, 46.0F).padRight(6.0F);
         B.button(var26, "画布大小", "Canvas Size", () -> canvasDialog(), 125.0F, 46.0F).padRight(6.0F);
         eraserBtn = B.button(var26, "橡皮", "Eraser", () -> toggleTool(TOOL_ERASER), 110.0F, 46.0F).padRight(6.0F).get();
         brushBtn = B.button(var26, "画笔", "Brush", () -> toggleTool(TOOL_BRUSH), 110.0F, 46.0F).padRight(6.0F).get();
         // 取色笔：点画布像素即把该颜色取成画笔色（按钮与画笔/橡皮同属「持续生效」互斥工具）
         pickBtn = B.button(var26, "取色笔", "Picker", () -> toggleTool(TOOL_PICK), 110.0F, 46.0F).padRight(6.0F).get();
         styleModeButton(eraserBtn);
         styleModeButton(brushBtn);
         styleModeButton(pickBtn);
         B.button(var26, "整体调色", "Recolor", () -> toggleRecolorPanel(), 125.0F, 46.0F).padRight(6.0F);
         B.button(var26, "帮助", "Help", () -> helpDialog(), 100.0F, 46.0F);
         dialog.cont.add(var26).growX().padTop(0.0F);
         dialog.cont.row();
         // 镜头缩放：左上角折叠面板（默认收起，按钮在顶行最左）
         Table varZr = new Table();
         varZr.left();
         varZr.add("放大(倍):").left().padRight(6.0F);
         Slider varZs = new Slider(1.0F, 16.0F, 1.0F, false);
         varZs.setValue((float)zoomX);
         zoomSlider = varZs;
         zoomLabel = new Label(zoomX + "x");
         varZs.changed(() -> {
            zoomX = (int)varZs.getValue();
            zoomY = zoomX;
            zoomLabel.setText(zoomX + "x");
            applyZoom();
         });
         varZr.add(varZs).width(130.0F).padRight(4.0F);
         varZr.add(zoomLabel).left();
         // 11/26：面板只在选中「界面拖动/缩放」后出现，所以「复位」也只在选中它时可点：
         // 一键把平移和倍率还原回初始（1x + 画布归位），当前工具选择不变，方便继续拖/缩放。
         B.compactButton(varZr, "复位", () -> resetView(), 70.0F, 30.0F).padLeft(10.0F);
         varZr.visible = false;
         varZoomRow[0] = varZr;
         dialog.cont.add(varZr).left().padTop(0.0F);
         dialog.cont.row();
         Table var27 = new Table();
         var27.center();
         modeLb = new Label("当前:无");
         modeLb.setColor(Color.lightGray);
         var27.add(modeLb).left().padRight(16.0F);
         B.button(var27, "上一步", "Undo", () -> undoStep(), 100.0F, 46.0F).padRight(6.0F);
         B.button(var27, "下一步", "Redo", () -> redoStep(), 100.0F, 46.0F).padRight(6.0F);
         B.button(var27, "保存合成", "Compose", () -> composeAndSave(), 120.0F, 46.0F).padRight(6.0F);
         dialog.cont.add(var27).growX().padTop(2.0F);
         dialog.cont.row();
         Table var28 = new Table();
         var28.center();
         var28.add("[lightgray]几何形状（拖拽实时预览，松开后用右侧箭头调位置）:[/]").left().padRight(8.0F);
         B.button(var28, "圆形", "Circle", () -> setShape(1), 90.0F, 40.0F).padRight(6.0F);
         B.button(var28, "矩形", "Rect", () -> setShape(2), 90.0F, 40.0F).padRight(6.0F);
         B.button(var28, "三角形", "Triangle", () -> setShape(3), 110.0F, 40.0F).padRight(6.0F);
         B.button(var28, "关形状", "Shape Off", () -> setShape(0), 100.0F, 40.0F).padRight(6.0F);
         B.button(var28, "透明颜色", "Transparent", () -> {
            shapeTransparent = !shapeTransparent;
         }, 110.0F, 40.0F);
         dialog.cont.add(var28).growX().padTop(2.0F);
         dialog.cont.row();
         Table var29 = new Table();
         var29.center();
         B.button(var29, "画布颜色", "Canvas Color", () -> canvasColorDialog(), 130.0F, 44.0F).padRight(12.0F);
         B.button(var29, "画笔设置", "Brush Setup", () -> brushDialog(), 130.0F, 44.0F).padRight(8.0F);
         // 画笔状态（颜色 + 像素粒大小）放在「画笔设置」右侧，避免与顶行工具栏混淆；
         // 色块显示尺寸随画笔粗细等比变化，精确 px 由右侧文本给出。
         Table var29pv = new Table();
         var29pv.add("画笔").left().color(Color.lightGray).padRight(4.0F);
         brushPreviewImg = new Image();
         brushPreviewImg.setColor(new Color(brushColor));
         brushPreviewCell = var29pv.add(brushPreviewImg).size(brushPreviewSize(brushSize), brushPreviewSize(brushSize)).padRight(4.0F);
         brushPreviewLb = new Label(brushSize + "px");
         var29pv.add(brushPreviewLb).left();
         var29.add(var29pv).padRight(12.0F);
         var29.add("撤回步数:").left().padRight(4.0F);
         TextField var12 = new TextField(String.valueOf(undoMax));
         var12.setFilter((var0x, var1x) -> Character.isDigit(var1x));
         var12.changed(() -> {
            try {
               int var1x = Integer.parseInt(var12.getText().trim());
               if (var1x >= 1 && var1x <= 100) {
                  undoMax = var1x;
                  trimUndo();
               }
            } catch (Exception var2x) {
            }
         });
         // 宽度 50 时两位数字（默认 10）会被裁成一位，加宽到 70 保证完整可见。
         var29.add(var12).width(70.0F).padRight(4.0F);
         var29.add("(1~100)").left().color(Color.lightGray);
         dialog.cont.add(var29).growX().padTop(2.0F);
         dialog.cont.row();
         // 画布视口按屏幕可用高度放大（原固定 424），上限 700、下限 360，小屏自动回退。
         float canvasView = Math.max(360.0F, Math.min(700.0F, UIUtil.availHeight() - 150.0F));
         Table var13 = new Table();
         var13.center();
         Table var14 = new Table();
         Pixmap var15 = new Pixmap(4, 4);
         // 纯色画布底色：原来 drawRect 只描 4x4 边框，拉伸后中间露出对话框底色，形成深浅两块「颜色区分」。
         var15.fill(new Color(0.14F, 0.14F, 0.17F, 1.0F).rgba8888());
         Texture var16 = new Texture(var15);
         var15.dispose();
         var14.setBackground(new TextureRegionDrawable(new TextureRegion(var16)));
         canvasImg = new CanvasImage();
         canvasImgCell = var14.add(canvasImg).size((float)(canvasW * zoomX), (float)(canvasH * zoomY)).pad(2.0F);
         var14.addListener(new InputListener() {
            public boolean scrolled(InputEvent var0, float var1, float var2, float var3, float var4) {
               // 只做缩放（滚轮不改滚动位置）
               var0.stop();
               int var5 = var4 > 0.0F ? 1 : -1;
               int var6 = Math.max(1, Math.min(16, zoomX + var5));
               zoomX = var6;
               zoomY = var6;
               if (zoomSlider != null) zoomSlider.setValue((float)var6);
               if (zoomLabel != null) zoomLabel.setText(var6 + "x");
               applyZoom();
               return true;
            }
         });
         canvasScroll = new ScrollPane(var14);
         canvasScroll.setFadeScrollBars(false);
         var13.add(canvasScroll).width(canvasView).minHeight(canvasView).growY().padRight(24.0F);
         // 右侧列：形状四向箭头（常显）+ 整体调色面板（折叠时不占高度），利用画布右侧大片空白。
         Table rightCol = new Table();
         rightCol.top();
         rightCol.add(buildShapePanel()).width(320.0F).top().padBottom(8.0F);
         rightCol.row();
         recolorPanel = new Table();
         recolorPanel.top().left();
         rightCol.collapser(recolorPanel, true, () -> recolorOpen).width(340.0F).padLeft(0.0F);
         var13.add(rightCol).width(340.0F).top().growY().padLeft(6.0F);
         // 画布行吃掉顶部按钮行与底部返回行之间的全部剩余高度。
         dialog.cont.add(var13).growX().growY().padTop(2.0F);
         // 返回放到 BaseDialog 自带的底部 buttons 行（贴住下边界），不再占内容区一行。
         B.button(dialog.buttons, "← 返回", "Back", () -> confirmExit(), 150.0F, 48.0F).padTop(2.0F).padBottom(2.0F);

         try {
            Pixmap var19 = new Pixmap(2, 2);
            int var20 = new Color(0.1F, 0.1F, 0.12F, 1.0F).rgba8888();
            var19.drawRect(0, 0, 2, 2, var20);
            Texture var21 = new Texture(var19);
            dialog.setBackground(new TextureRegionDrawable(new TextureRegion(var21)));
            var19.dispose();
         } catch (Exception var24) {
         }

         canvasBg = 0;
         if (!spriteEditMode) {
            loadLayers();
         } else {
            try {
               if (!layers.isEmpty()) {
                  Path var32 = findSpriteFile(layers.get(0).tex);
                  if (var32 != null) {
                  Pixmap var33 = new Pixmap(new Fi(var32.toFile()));
                  int var34 = var33.getWidth();
                  int var22 = var33.getHeight();
                  // 11/11：采用贴图真实尺寸做画布（不再要求 >=16）。
                  // 条纹单元是 8x32，宽度 8 被 >=16 拒绝后画布退到默认 96x96，
                  // 保存时按画布导出 → 条纹变 96x96 → generateConveyorFrames 尺寸校验失败 →
                  // 帧贴图永不更新，表现为「条纹编辑后没有用」。
                  if (var34 > 0 && var22 > 0 && var34 <= 512 && var22 <= 512) {
                     canvasW = var34;
                     canvasH = var22;
                  }

                     var33.dispose();
                  }
               }
            } catch (Exception var23) {
            }
         }

         // 画布尺寸已最终确定（loadLayers / 实际贴图尺寸），按放大后的视口自适应初始倍率，
         // 让画布图像尽量填满新增的显示面积（滑块/滚轮仍可随时手调 1~16x）。
         // 镜头缩放默认关闭：关闭时固定 1x、不自适应放大；打开面板后才自适应初始倍率。
         zoomX = zoomY = zoomOpen
            ? Math.max(1, Math.min(16, (int)((canvasView - 16.0F) / (float)Math.max(canvasW, canvasH))))
            : 1;
         if (zoomSlider != null) zoomSlider.setValue((float)zoomX);
         if (zoomLabel != null) zoomLabel.setText(zoomX + "x");
         applyZoom();
         setupCanvasInput();
         rebuild();
         updateModeButtons();
         updateBrushPreview();
         updateShapeInfo();
         updateScrollLock();
         if (layers.isEmpty()) {
            Vars.ui.showInfoToast("画布为空：可直接用画笔绘制，或点「导入图片」「导入原版贴图」添加内容", 2.0F);
         }

         if (recolorAutoOpen) {
            recolorAutoOpen = false;
            openRecolorPanel();
         }

         dialog.show();
      } catch (Exception var25) {
         Vars.ui.showInfo("无法打开: " + var25);
      }
   }

   private static void applyZoom() {
      try {
         float var0 = 0.5F;
         float var1 = 0.5F;
         if (canvasScroll != null) {
            var0 = canvasScroll.getScrollPercentX();
            var1 = canvasScroll.getScrollPercentY();
         }

         if (canvasImg != null) {
            canvasImg.setSize((float)(canvasW * zoomX), (float)(canvasH * zoomY));
         }

         // Table 的 Cell.size 是固定 min=max，只改 Image.setSize 会被下一次 layout 覆盖，
         // 必须同步更新 Cell 才能让缩放滑块/滚轮真正生效。
         if (canvasImgCell != null) {
            canvasImgCell.size((float)(canvasW * zoomX), (float)(canvasH * zoomY));
         }

         if (canvasScroll != null) {
            canvasScroll.invalidateHierarchy();
            canvasScroll.setScrollPercentX(var0);
            canvasScroll.setScrollPercentY(var1);
         }

         // 缩放/改画布尺寸只是换显示倍率，平移量原样保留（不夹取），用户挪到的位置不会被缩放抢走。
         applyCanvasPan();
      } catch (Exception var2) {
      }
   }

   /** 纯函数（无 UI 依赖，便于 headless 回归）：同一工具再点一次回到「无」，否则切到所点工具。 */
   public static int nextTool(int current, int clicked) {
      return current == clicked ? TOOL_NONE : clicked;
   }

   /** 三个模式按钮互斥且持续生效：点同一按钮第二次=取消选中，回到「无」。 */
   private static void toggleTool(int var0) {
      setTool(nextTool(tool, var0));
   }

   private static void setTool(int var0) {
      // 切换工具前把待放置形状固化，避免用户调完位置后忘了点「应用形状」而丢失。
      applyPendingShape();
      tool = var0;
      brushMode = var0 == TOOL_BRUSH || var0 == TOOL_ERASER;
      eraserMode = var0 == TOOL_ERASER;
      shapeMode = 0;
      updateModeButtons();
      updateScrollLock();
      String var1 = var0 == TOOL_NONE ? "无（未选工具，画布不响应绘制/拖动）"
         : (var0 == TOOL_BRUSH ? "画笔模式（可绘制）"
         : (var0 == TOOL_ERASER ? "橡皮模式（擦回透明）"
         : (var0 == TOOL_PICK ? "取色笔模式（点画布像素取其颜色为画笔色）" : "界面拖动/缩放模式（按住画布拖动平移视野，滚轮/滑条缩放）")));
      Vars.ui.showInfoToast("已切换：" + var1, 1.2F);
   }

   // 几何形状工具：选择形状即进入画笔（形状模式），拖拽画框实时预览，松开后待放置
   private static void setShape(int m) {
      applyPendingShape();   // 换形状/关形状前先固化当前待放置形状，避免丢失
      shapeMode = m;
      if (m > 0) {
         tool = TOOL_BRUSH;
         brushMode = true;
         eraserMode = false;
         updateModeButtons();
         updateScrollLock();
      }
      updateShapeInfo();
   }

   /** 复制按钮默认样式，仅替换 checked 底图：保留原按钮外观，再叠一圈黄色边框。 */
   private static void styleModeButton(Button var0) {
      if (var0 == null) {
         return;
      }

      Button.ButtonStyle var1 = new Button.ButtonStyle(var0.getStyle());
      var1.checked = new SelectionDrawable(var1.up, Color.yellow);
      var1.checkedOver = var1.checked;
      var0.setStyle(var1);
   }

   private static void updateModeButtons() {
      if (brushBtn != null) {
         brushBtn.setChecked(tool == TOOL_BRUSH);
      }

      if (panBtn != null) {
         panBtn.setChecked(tool == TOOL_DRAG);
      }

      if (eraserBtn != null) {
         eraserBtn.setChecked(tool == TOOL_ERASER);
      }

      if (pickBtn != null) {
         pickBtn.setChecked(tool == TOOL_PICK);
      }

      if (modeLb != null) {
         String s;
         if (shapeMode > 0) {
            s = "当前:形状(" + (shapeMode == 1 ? "圆形" : (shapeMode == 2 ? "矩形" : "三角形")) + (shapeTransparent ? ",透明" : "") + ")";
         } else if (tool == TOOL_NONE) {
            s = "当前:无";
         } else if (tool == TOOL_DRAG) {
            s = "当前:拖动/缩放";
         } else if (tool == TOOL_ERASER) {
            s = "当前:橡皮";
         } else if (tool == TOOL_PICK) {
            s = "当前:取色笔";
         } else {
            s = "当前:画笔";
         }
         modeLb.setText(s);
      }
   }

   private static void helpDialog() {
      BaseDialog var0 = new BaseDialog("画图帮助");
      Label var1 = new Label(
         "工具（画笔/橡皮/取色笔/界面拖动缩放）：点击选中后持续生效，按钮边框变黄；再次点击同一按钮=取消选中，此时为「无」。\n"
         + "刚进入画图界面默认是「无」（画布不响应绘制/拖动），先选一个工具再操作。\n"
         + "画笔：点画布直接画，粗细=直径（1~50 数字，1=1px、2=2px），落笔是整块实心（不是空心框），划线连续无孔洞。\n"
         + "橡皮：擦回透明（同样是整块擦除）。\n"
         + "取色笔：点画布上的像素即把该颜色取成画笔色，「画笔设置」右侧色块随之变色，并提示 #RRGGBB 与 R/G/B；透明像素不取。\n"
         + "界面拖动/缩放：点一下同时展开倍率面板并进入拖动模式——按住画布拖动=平移视野（放大后可看局部），松手即停；\n"
         + "  缩放用面板滑条或在画布上滚轮（1~16x，等比例），拖动与缩放同一模式下完成。\n"
         + "导入图片：大于画布自动弹出裁剪（粗/细滚动条或直接拖动预览图），确定后截取画布内像素。\n"
         + "导入原版贴图：从游戏内置图集选择贴图导入。\n"
         + "整体调色：识别画布已存在的颜色，点选后用 R/G/B 滑块实时改色，画布即时预览。\n"
         + "几何形状：选圆形/矩形/三角形后在画布上拖拽 = 实时预览；松开后形状进入「待放置」，\n"
         + "  用右侧四个箭头（或在画布上按住形状内部拖动）只移动整体，形状本身不再改变；点「应用形状」才写入画布\n"
         + "  （「取消形状」丢弃）；换形状/切工具/改画布大小/保存合成会自动应用。\n"
         + "圆形/椭圆：拖框即可（拖正方形为标准圆，拖长方形为椭圆），宽高两个参数空位可独立输入数字精确编辑。\n"
         + "四箭头与多贴图编辑一致：▲▼ 都只监测鼠标 Y 位移、◀▶ 都只监测 X 位移，正向跟手；\n"
         + "  按住左键拖动，鼠标离开按钮仍可继续控制移动（不断触）；纯单击 = 1px 微调。\n"
         + "画布颜色/画笔设置/撤回步数：见缩放行（撤回步数默认 10，可改 1~100）；「画笔设置」右侧实时显示画笔颜色与粗细（方块大小随粗细变化，数字为精确 px）。\n"
         + "保存合成：把画布写回贴图文件（游戏内生效：回 Mod 编辑页点「打包到 mods」，重启游戏加载）。"
      );
      var1.setWrap(true);
      var0.cont.add(var1).width(UIUtil.fitW(640.0F)).pad(10.0F);
      var0.buttons.button("关闭", var0::hide).size(120.0F, 44.0F);
      var0.show();
   }

   private static void updateBrushPreview() {
      if (brushPreviewImg != null) {
         brushPreviewImg.setColor(new Color(brushColor));
      }

      if (brushPreviewCell != null) {
         float var0 = brushPreviewSize(brushSize);
         brushPreviewCell.size(var0, var0);
         // Cell.size 只改 min/max 不触发失效，显式失效后下一帧按新尺寸重排（同 applyZoom 的处理）。
         brushPreviewImg.invalidateHierarchy();
      }

      if (brushPreviewLb != null) {
         brushPreviewLb.setText(brushSize + "px");
      }
   }

   /** 画笔状态色块的显示尺寸（屏幕像素）：随画笔粗细（直径 px）等比变化，
    *  1px 画笔显示 6px 方块，每粗 1px 加 6px，封顶 26px；精确粗细仍由 Npx 文本给出。 */
   private static float brushPreviewSize(int var0) {
      return Math.min(26.0F, (float)Math.max(1, var0) * 6.0F);
   }

   /**
    * 取色笔（11/29）：把画布上该像素的颜色取成画笔色，并立即显示出来——
    * 颜色本身显示在「画笔设置」右侧的画笔色块（updateBrushPreview），同时提示 #RRGGBB 与 R/G/B 数值。
    * 坐标口径与落笔完全一致（显示坐标 → 画布坐标、y 轴翻转），像素坐标夹在画布内，不会越界。
    * 透明像素不取色：0 alpha 的画笔色写上去等于没画（mergeLayer 会跳过 alpha=0）。
    */
   private static void pickColorAt(float var0, float var1) {
      if (compPixmap == null) {
         return;
      }

      int var2 = Math.max(0, Math.min(canvasW - 1, (int)var0));
      int var3 = Math.max(0, Math.min(canvasH - 1, (int)var1));
      int var4 = compPixmap.get(var2, var3);
      int var5 = var4 & 0xFF;
      if (var5 == 0) {
         Vars.ui.showInfoToast("该像素是透明的，未取色", 1.2F);
         return;
      }

      brushColor = var4;
      updateBrushPreview();
      int var6 = var4 >>> 8;
      String var7 = Integer.toHexString(var6).toUpperCase();

      while (var7.length() < 6) {
         var7 = "0" + var7;
      }

      String var8 = "已取色 #" + var7 + "（R" + (var6 >> 16 & 0xFF) + " G" + (var6 >> 8 & 0xFF) + " B" + (var6 & 0xFF) + "）";
      if (var5 != 255) {
         var8 = var8 + " 半透明 A" + var5;
      }

      Vars.ui.showInfoToast(var8 + "，已设为画笔色", 2.0F);
   }

   /**
    * 画布滚动开关：保持原口径（只有「无」/画笔时锁死），不因为拖动去改滚动。
    * 平移已改走 canvasImg.translation（见 applyCanvasPan），且拖动那一下在 touchDown 里 stop 掉了，
    * 滚动从来不会真的发生，所以这里不需要（也不应该）为了拖动去放开/收紧滚动。
    */
   private static void updateScrollLock() {
      if (canvasScroll != null) {
         boolean var0 = brushMode || tool == TOOL_NONE;
         // 取色笔同样锁滚动：点/拖画布只取色，画面不能被 ScrollPane 拖着走（上面画笔/橡皮/none 的既有口径原样不动）。
         if (tool == TOOL_PICK) {
            var0 = true;
         }
         canvasScroll.setScrollingDisabled(var0, var0);
      }
   }

   /** 画布图像：在自身纹理之上叠画「画笔/橡皮颗粒预览」。
    *  不做成另加一层 Element 的原因：Table 里再插覆盖层要同步 Cell/命中/裁剪，
    *  而 Image 自己的 draw 里后画矩形用的就是画布局部坐标，与落笔换算同一坐标系，不影响布局与输入。 */
   private static class CanvasImage extends Image {
      @Override
      public void draw() {
         super.draw();
         PaintUI.drawBrushCursor();
      }

      /**
       * 命中修正（11/26 拖动「一次性」的根因）：
       * arc 的 Element.hit() 里写的是 x >= translation.x && x < width + translation.x，
       * 而父层 Group.hit 传进来的 x 已经由 parentToLocalCoordinates 扣过一次 (x + translation)，
       * 于是 translation 被算了两次：平移多少，命中区就朝同一方向再漂多少。
       * 结果就是拖一下之后，画布看着在移动、但能按到的判定框已经飞走了，再也按不中 ⇒ 必须重进才恢复。
       * 画布的本地坐标就是 0..宽高（translation 已在父层扣除），这里按这个口径判，命中区永远跟着画面走。
       */
      @Override
      public arc.scene.Element hit(float var1, float var2, boolean var3) {
         if (var3 && this.touchable != Touchable.enabled) {
            return null;
         }
         return var1 >= 0.0F && var1 < getWidth() && var2 >= 0.0F && var2 < getHeight() ? this : null;
      }
   }

   /** 选中态底图：先画原按钮底图（保持形状/填充），再叠一圈黄框。
    *  注意 Arc 的 Drawable 接口是 draw(float x,float y,float w,float h)，
    *  不是老版本带 Batch 的签名；写错签名会导致边框完全不显示。 */
   private static class SelectionDrawable extends BaseDrawable {
      private final Drawable base;
      private final Color border;

      SelectionDrawable(Drawable var1, Color var2) {
         super(var1 == null ? new BaseDrawable() : var1);
         this.base = var1;
         this.border = var2;
      }

      @Override
      public void draw(float x, float y, float w, float h) {
         if (this.base != null) {
            this.base.draw(x, y, w, h);
         }
         this.drawBorder(x, y, w, h);
      }

      @Override
      public void draw(float x, float y, float originX, float originY, float w, float h, float scaleX, float scaleY, float rotation) {
         if (this.base != null) {
            this.base.draw(x, y, originX, originY, w, h, scaleX, scaleY, rotation);
         }
         this.drawBorder(x, y, w, h);
      }

      private void drawBorder(float x, float y, float w, float h) {
         try {
            Color var1 = Draw.getColor().cpy();
            TextureRegion var2 = Core.atlas.find("white");
            float var3 = 2.0F;
            Draw.color(this.border);
            Draw.rect(var2, x + w * 0.5F, y + h - var3 * 0.5F, w, var3);
            Draw.rect(var2, x + w * 0.5F, y + var3 * 0.5F, w, var3);
            Draw.rect(var2, x + var3 * 0.5F, y + h * 0.5F, var3, h);
            Draw.rect(var2, x + w - var3 * 0.5F, y + h * 0.5F, var3, h);
            Draw.color(var1);
         } catch (Throwable var4) {
         }
      }
   }

   /** 整体调色：识别画布（图层合成、不含网格线）中已存在的颜色，滑块实时改色，面板并排在画布右侧。 */
   private static void toggleRecolorPanel() {
      if (recolorOpen) {
         closeRecolorPanel();
      } else {
         openRecolorPanel();
      }
   }

   private static void openRecolorPanel() {
      try {
         buildRecolorSource();
         countRecolorColors();
         if (recolorCount == 0) {
            if (recolorSrc != null) {
               recolorSrc.dispose();
               recolorSrc = null;
            }

            if (recolorOverlay != null) {
               recolorOverlay.dispose();
               recolorOverlay = null;
            }

            Vars.ui.showInfoToast("画布中未识别到颜色（请先导入贴图）", 2.0F);
            return;
         }

         recolorPanel.clearChildren();
         recolorPanel.top().left();
         Table varHead = new Table();
         varHead.top().left();
         varHead.add("[orange]整体调色[/]（滑块实时改色，画布即时预览）").left().colspan(7).padBottom(4.0F);
         varHead.row();
         varHead.add("[lightgray]识别到 " + recolorCount + " 种颜色（拖动滑块即预览）[/]").left().colspan(7).padBottom(4.0F);
         varHead.row();
         varHead.add("色块  原色Hex   R  G  B").left().color(Color.lightGray).colspan(7);
         recolorPanel.add(varHead).width(340.0F).left();
         recolorPanel.row();
         Table varBody = new Table();
         varBody.top().left();
         varBody.defaults().pad(1.0F);

         for (int i = 0; i < recolorCount; i++) {
            final int idx = i;
            final int c = recolorOld[i];
            int r = (c >>> 24) & 0xff;
            int g = (c >>> 16) & 0xff;
            int b = (c >>> 8) & 0xff;
            Pixmap sp = new Pixmap(16, 16);
            sp.fill(Color.rgba8888(r / 255.0F, g / 255.0F, b / 255.0F, 1.0F));
            Texture st = new Texture(sp);
            sp.dispose();
            varBody.add(new Image(new TextureRegionDrawable(new TextureRegion(st)))).size(20.0F).padRight(4.0F);
            Label hex = new Label(String.format("#%02X%02X%02X", r, g, b));
            varBody.add(hex).width(58.0F).left();
            Slider sr = new Slider(0.0F, 255.0F, 1.0F, false);
            Slider sg = new Slider(0.0F, 255.0F, 1.0F, false);
            Slider sb = new Slider(0.0F, 255.0F, 1.0F, false);
            sr.setValue((float)r);
            sg.setValue((float)g);
            sb.setValue((float)b);
            varBody.add("R").color(Color.red).padRight(2.0F);
            varBody.add(sr).width(70.0F).padRight(4.0F);
            varBody.add("G").color(Color.green).padRight(2.0F);
            varBody.add(sg).width(70.0F).padRight(4.0F);
            varBody.add("B").color(Color.blue).padRight(2.0F);
            varBody.add(sb).width(70.0F);
            varBody.row();
            Runnable upd = () -> {
               recolorNew[idx] = ((int)sr.getValue() << 24) | ((int)sg.getValue() << 16) | ((int)sb.getValue() << 8) | (c & 0xff);
               applyRecolor();
               hex.setText(String.format("#%02X%02X%02X", (int)sr.getValue(), (int)sg.getValue(), (int)sb.getValue()));
            };
            sr.changed(upd);
            sg.changed(upd);
            sb.changed(upd);
         }

         ScrollPane varSp = new ScrollPane(varBody);
         varSp.setFadeScrollBars(false);
         recolorPanel.add(varSp).width(340.0F).height(330.0F).left();
         recolorPanel.row();
         Table varBtns = new Table();
         B.button(varBtns, "还原", "Reset", () -> resetRecolor(), 100.0F, 40.0F).padRight(8.0F);
         B.button(varBtns, "关闭", "Close", () -> closeRecolorPanel(), 100.0F, 40.0F);
         recolorPanel.add(varBtns).colspan(1).padTop(4.0F);
         recolorOpen = true;
         rebuild();
         Vars.ui.showInfoToast("整体调色：拖动 R/G/B 滑块实时改色（画布即时预览）", 2.0F);
      } catch (Throwable var6) {
         Vars.ui.showInfoToast("整体调色面板打开失败: " + var6, 3.0F);
      }
   }

   private static void closeRecolorPanel() {
      recolorOpen = false;
   }

   private static void resetRecolor() {
      if (recolorOverlay != null) {
         recolorOverlay.dispose();
         recolorOverlay = new Pixmap(canvasW, canvasH);
      }

      rebuild();
      if (recolorOpen) {
         openRecolorPanel();
      }
   }

   private static void buildRecolorSource() {
      if (recolorSrc != null) {
         recolorSrc.dispose();
         recolorSrc = null;
      }

      if (recolorOverlay != null) {
         recolorOverlay.dispose();
         recolorOverlay = null;
      }

      recolorSrc = new Pixmap(canvasW, canvasH);
      ArrayList<PaintUI.Layer> var0 = new ArrayList<>(layers);
      var0.sort((var0x, var1x) -> Integer.compare(var0x.level, var1x.level));

      for (PaintUI.Layer var3 : var0) {
         Pixmap var4 = loadPix(var3.tex);
         if (var4 != null) {
            var4 = layerTransform(var3, var4);
            int var5 = Math.max(0, Math.min(canvasW - var4.getWidth(), (int)var3.x));
            int var6 = Math.max(0, Math.min(canvasH - var4.getHeight(), (int)var3.y));
            mergeLayer(recolorSrc, var4, var5, var6);
            var4.dispose();
         }
      }

      recolorOverlay = new Pixmap(canvasW, canvasH);
   }

   private static void countRecolorColors() {
      HashMap<Integer, Integer> var0 = new HashMap<>();

      for (int var4 = 0; var4 < canvasH; var4++) {
         for (int var5 = 0; var5 < canvasW; var5++) {
            int var6 = recolorSrc.getRaw(var5, var4);
            if ((var6 & 0xff) > 8) {
               var0.merge(var6, 1, Integer::sum);
            }
         }
      }

      List<Map.Entry<Integer, Integer>> var1 = new ArrayList<>(var0.entrySet());
      var1.sort((var0x, var1x) -> var1x.getValue() - var0x.getValue());
      recolorCount = Math.min(RECOLOR_MAX, var1.size());

      for (int var7 = 0; var7 < recolorCount; var7++) {
         recolorOld[var7] = var1.get(var7).getKey();
         recolorNew[var7] = recolorOld[var7];
      }
   }

   private static void applyRecolor() {
      if (recolorSrc == null || recolorOverlay == null) {
         return;
      }

      try {
         recolorOverlay.fill(0);

         for (int var0 = 0; var0 < recolorCount; var0++) {
            if (recolorNew[var0] != recolorOld[var0]) {
               for (int var4 = 0; var4 < canvasH; var4++) {
                  for (int var5 = 0; var5 < canvasW; var5++) {
                     if (recolorSrc.getRaw(var5, var4) == recolorOld[var0]) {
                        recolorOverlay.setRaw(var5, var4, recolorNew[var0]);
                     }
                  }
               }
            }
         }

         rebuild();
      } catch (Throwable var6) {
         appendPaintLog("applyRecolor 异常 :: " + var6);
      }
   }

   private static Pixmap copyPixmap(Pixmap var0) {
      Pixmap var1 = new Pixmap(var0.getWidth(), var0.getHeight());
      ByteBuffer var2 = var0.getPixels().duplicate();
      ByteBuffer var3 = var1.getPixels().duplicate();
      var2.rewind();
      var3.rewind();
      var3.put(var2);
      return var1;
   }

   private static int pxAt(Pixmap var0, int var1, int var2) {
      return var0.getPixels().getInt((var2 * var0.getWidth() + var1) * 4);
   }

   private static void pxSet(Pixmap var0, int var1, int var2, int var3) {
      var0.getPixels().putInt((var2 * var0.getWidth() + var1) * 4, var3);
   }

   private static void mergeLayer(Pixmap var0, Pixmap var1, int var2, int var3) {
      for (int var4 = 0; var4 < var1.getHeight(); var4++) {
         int var5 = var3 + var4;
         if (var5 >= 0 && var5 < var0.getHeight()) {
            for (int var6 = 0; var6 < var1.getWidth(); var6++) {
               int var7 = var2 + var6;
               if (var7 >= 0 && var7 < var0.getWidth()) {
                  int var8 = pxAt(var1, var6, var4);
                  if ((var8 & 0xFF) != 0) {
                     pxSet(var0, var7, var5, var8);
                  }
               }
            }
         }
      }
   }

   private static void pushUndo() {
      if (compPixmap != null) {
         undoStack.addFirst(copyPixmap(compPixmap));
         trimUndo();
         redoStack.clear();
      }
   }

   private static void trimUndo() {
      while (undoStack.size() > undoMax) {
         undoStack.removeLast();
      }
   }

   private static void undoStep() {
      // 浮动形状还没进撤回栈：先取消它，避免撤销后预览叠在旧画面上。
      cancelPendingShape();
      if (undoStack.isEmpty()) {
         Vars.ui.showInfoToast("没有可撤回的步骤", 1.2F);
      } else {
         redoStack.addFirst(copyPixmap(compPixmap));
         Pixmap var0 = undoStack.removeFirst();
         restoreFromSnapshot(var0);
      }
   }

   private static void redoStep() {
      cancelPendingShape();
      if (redoStack.isEmpty()) {
         Vars.ui.showInfoToast("没有可重做的步骤", 1.2F);
      } else {
         undoStack.addFirst(copyPixmap(compPixmap));
         Pixmap var0 = redoStack.removeFirst();
         restoreFromSnapshot(var0);
      }
   }

   private static void restoreFromSnapshot(Pixmap var0) {
      clearPendingShapeState();
      brushLayer.dispose();
      brushLayer = new Pixmap(canvasW, canvasH);
      int var1 = Math.min(var0.getWidth(), canvasW);
      int var2 = Math.min(var0.getHeight(), canvasH);
      brushLayer.draw(var0, 0, 0, 0, 0, var1, var2);
      layers.clear();
      rebuild();
   }

   private static String[] mainTexFields() {
      if (folderName != null && folderName.contains("item")) {
         return new String[]{"itemRegion", "fullIcon", "icon"};
      } else {
         return folderName != null && folderName.contains("status") ? new String[]{"icon", "fullIcon"} : new String[]{"region", "fullIcon", "icon"};
      }
   }

   private static Pixmap layerTransform(PaintUI.Layer var0, Pixmap var1) {
      if (var0.sx == 1.0F && var0.sy == 1.0F && var0.rot == 0.0F) {
         return var1;
      } else {
         Pixmap var2 = AmmoEditorUI.transformPixmap(var1, var0.sx, var0.sy, var0.rot);
         var1.dispose();
         return var2;
      }
   }

   public static int[] keepCenterX(int var0, int var1, int var2, int var3, int var4, int var5) {
      return new int[]{Math.round((float)var0 + (float)var2 / 2.0F - (float)var4 / 2.0F), Math.round((float)var1 + (float)var3 / 2.0F - (float)var5 / 2.0F)};
   }

   private static void rebuild() {
      try {
         if (compPixmap != null) {
            compPixmap.dispose();
         }

         compPixmap = new Pixmap(canvasW, canvasH);
         if (canvasBg != 0 && canvasBg != -1) {
            // 画布底色是「整块底色」，同样不能用描边版 drawRect（否则只多一圈边框）
            compPixmap.fillRect(0, 0, canvasW, canvasH, canvasBg);
         }

         // 已删除画布背景的 32px 参考线（网格）：它们原本被画进 compPixmap，
         // 会随「画布大小」变更被复制进 brushLayer，甚至污染最终合成 PNG。
         ArrayList<PaintUI.Layer> var9 = new ArrayList<>(layers);
         var9.sort((var0x, var1x) -> Integer.compare(var0x.level, var1x.level));

         for (PaintUI.Layer var3 : var9) {
            Pixmap var4 = loadPix(var3.tex);
            if (var4 != null) {
               var4 = layerTransform(var3, var4);
               int var5 = Math.max(0, Math.min(canvasW - var4.getWidth(), (int)var3.x));
               int var6 = Math.max(0, Math.min(canvasH - var4.getHeight(), (int)var3.y));
               mergeLayer(compPixmap, var4, var5, var6);
               var4.dispose();
            }
         }

         if (recolorOverlay != null) {
            mergeLayer(compPixmap, recolorOverlay, 0, 0);
         }

         mergeLayer(compPixmap, brushLayer, 0, 0);
         updateCanvasTex();
      } catch (Exception var7) {
         appendPaintLog("rebuild 异常 :: " + var7);
      }
   }

   private static void updateCanvasTex() {
      try {
         if (compPixmap == null) {
            return;
         }

         // 浮动形状只在「显示缓冲」上叠加，绝不污染 compPixmap / brushLayer：
         // 拖拽实时预览、箭头移动、取消形状都只改这一层，点「应用形状」才真正写入。
         Pixmap src = compPixmap;
         if (shapeDrawing || shapePlaced) {
            if (shapeDisplay == null || shapeDisplay.getWidth() != canvasW || shapeDisplay.getHeight() != canvasH) {
               if (shapeDisplay != null) {
                  shapeDisplay.dispose();
               }

               shapeDisplay = new Pixmap(canvasW, canvasH);
            }

            ByteBuffer from = compPixmap.getPixels().duplicate();
            ByteBuffer to = shapeDisplay.getPixels().duplicate();
            from.rewind();
            to.rewind();
            to.put(from);
            if (shapeDrawing) {
               rebuildShapeMask();   // 定义阶段：随拖拽实时改变形状（此时允许重建）
            } else {
               ensureShapeMask();    // 已定下：沿用同一张掩码，移动只换位置
            }

            blitShapeMask(shapeDisplay, shapeErase ? 0 : shapeColor);
            src = shapeDisplay;
         }

         if (canvasTex != null) {
            canvasTex.dispose();
         }

         canvasTex = new Texture(src);
         canvasImg.setDrawable(new TextureRegion(canvasTex));
      } catch (Exception var1) {
      }
   }

   private static void mergeBrushToCanvas() {
      if (compPixmap != null) {
         mergeLayer(compPixmap, brushLayer, 0, 0);
         updateCanvasTex();
      }
   }

   private static void setupCanvasInput() {
      canvasImg.addListener(new InputListener() {
         @Override
         public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
            // 「无」：任何工具都没选中，画布不响应绘制/拖动。
            if (PaintUI.tool == PaintUI.TOOL_NONE) {
               return false;
            }

            float var6 = PaintUI.canvasImg.getWidth();
            float var7 = PaintUI.canvasImg.getHeight();
            float var8 = var2 / var6 * (float)PaintUI.canvasW;
            float var9 = (var7 - var3) / var7 * (float)PaintUI.canvasH;
            PaintUI.lastX = var8;
            PaintUI.lastY = var9;
            // 取色笔：按下这一下就取该像素的颜色（不落笔、不拖动）；取完仍是取色笔，可连续点多个像素。
            if (PaintUI.tool == PaintUI.TOOL_PICK) {
               PaintUI.pickColorAt(var8, var9);
               return true;
            }

            if (PaintUI.brushMode) {
               if (PaintUI.shapeMode > 0) {
                  if (PaintUI.shapePlaced && PaintUI.shapeBoxContains(var8, var9)) {
                     // 已定下的形状：在形状内部按下 = 整体平移，不重新画框、不改变形状。
                     PaintUI.shapeCanvasMoving = true;
                     PaintUI.shapeCanvasLastX = var8;
                     PaintUI.shapeCanvasLastY = var9;
                  } else {
                     // 在形状外按下才画新形状；重画前自动应用上一个待放置形状，保证不丢失。
                     PaintUI.applyPendingShape();
                     PaintUI.beginShapeDrag(var8, var9);
                  }
               } else if (PaintUI.eraserMode) {
                  PaintUI.eraseDot(var8, var9);
               } else {
                  PaintUI.paintDot(var8, var9);
                  PaintUI.mergeBrushToCanvas();
               }

               return true;
            } else {
               // 「界面拖动/缩放」：只有按在画布上才拖，而且这一下由画布自己接管并 e.stop()——
               // 照本工程既有的拖动写法（ContentPreviewUI 10859「自己接管这次手势，不让外层页面 ScrollPane 抢焦点」、
               // 1188「按下即 stop，不让事件冒泡给外层 ScrollPane；否则滚动条会抢手势、cancelTouchFocus 把拖动断掉」）。
               // 不 stop 的话 canvasScroll 的 flickScrollListener 也会拿到 touchDown 并注册自己的 touchFocus，
               // 它一 pan 就 cancelTouchFocus()，把这里的拖动焦点掐掉 ⇒ 拖动只剩第一下。
               // 按在画布外（视口空白处）时事件照常冒泡给 ScrollPane，不参与拖动。
               var1.stop();
               PaintUI.panLastStageX = var1.stageX;
               PaintUI.panLastStageY = var1.stageY;
               PaintUI.panStartX = PaintUI.panX;
               PaintUI.panStartY = PaintUI.panY;
               return true;
            }
         }

         @Override
         public void touchDragged(InputEvent var1, float var2, float var3, int var4) {
            if (PaintUI.tool == PaintUI.TOOL_NONE) {
               return;
            }

            if (PaintUI.tool == PaintUI.TOOL_DRAG) {
               // 平移 = 按下时的平移量 + 「按下点 → 当前点」的 stage 位移（正=右/上，与 stage 同向，画布跟手）。
               // 绝对式算法：不累加上一帧增量、也不做范围夹取，所以每一下拖动都从真实位置起步，拖多少移多少。
               // 落点是 canvasImg.translation（只参与绘制与命中，不参与 Table 布局）。
               PaintUI.panX = PaintUI.panStartX + (var1.stageX - PaintUI.panLastStageX);
               PaintUI.panY = PaintUI.panStartY + (var1.stageY - PaintUI.panLastStageY);
               PaintUI.applyCanvasPan();
               return;
            }

            float var5 = PaintUI.canvasImg.getWidth();
            float var6 = PaintUI.canvasImg.getHeight();
            float var7 = var2 / var5 * (float)PaintUI.canvasW;
            float var8 = (var6 - var3) / var6 * (float)PaintUI.canvasH;
            if (PaintUI.shapeCanvasMoving) {
               // 整体平移：掩码原样搬运，只有位置变化，形状本身一像素都不重算。
               PaintUI.translatePendingShape(var7 - PaintUI.shapeCanvasLastX, var8 - PaintUI.shapeCanvasLastY);
               PaintUI.shapeCanvasLastX = var7;
               PaintUI.shapeCanvasLastY = var8;
            } else if (PaintUI.shapeDrawing) {
               // 实时预览：定义阶段按拖拽起终点生成整数框，绝不写入 brushLayer / compPixmap。
               PaintUI.setShapeBoxFromDrag(var7, var8);
               PaintUI.refreshShapePreview();
            } else if (PaintUI.brushMode) {
               if (PaintUI.shapeMode <= 0) {
                  if (PaintUI.eraserMode) {
                     PaintUI.eraseLine(PaintUI.lastX, PaintUI.lastY, var7, var8);
                  } else {
                     PaintUI.paintLine(PaintUI.lastX, PaintUI.lastY, var7, var8);
                     PaintUI.mergeBrushToCanvas();
                  }
               }
            }

            PaintUI.lastX = var7;
            PaintUI.lastY = var8;
         }

         @Override
         public void touchUp(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
            if (PaintUI.tool == PaintUI.TOOL_NONE) {
               return;
            }

            if (PaintUI.shapeDrawing) {
               // 形状「定下」但仍是浮动的：这一刻生成一次掩码，之后箭头/画布拖动只整体搬位置。
               PaintUI.setShapeBoxFromDrag(PaintUI.lastX, PaintUI.lastY);
               PaintUI.shapeDrawing = false;
               PaintUI.shapePlaced = true;
               PaintUI.rebuildShapeMask();
               PaintUI.refreshShapePreview();
               Vars.ui.showInfoToast("形状已定下：箭头/画布内拖动只移动整体，右侧宽高可直接编辑", 2.0F);
            } else if (PaintUI.brushMode && PaintUI.shapeMode <= 0) {
               PaintUI.pushUndo();
            }

            PaintUI.shapeCanvasMoving = false;
            if (PaintUI.eraserMode) {
               PaintUI.pushUndo();
               PaintUI.persistErase();
            }
         }
      });
   }

   /**
    * 把平移量写进画布 Element 的 translation（只影响绘制/命中，不参与 Table 布局）。
    * 不做任何范围夹取：拖动多少就移多少，放大后要能自由找到任意细节。
    * （曾经按「画布/视口尺寸」夹取，结果拖到图画边缘就再也动不了，成了假拖动。）
    */
   private static void applyCanvasPan() {
      if (canvasImg == null) {
         return;
      }
      canvasImg.setTranslation(panX, panY);
   }

   /**
    * 「复位」：把界面拖动/缩放造成的位移和倍率还原到初始状态（平移归零、倍率回 1x），
    * 工具仍是「拖动/缩放」，复位后可以立刻接着拖。不动画布内容，也不动其它工具。
    */
   private static void resetView() {
      zoomX = 1;
      zoomY = 1;
      panX = 0.0F;
      panY = 0.0F;
      if (zoomSlider != null) {
         zoomSlider.setValue(1.0F);   // 值真的变了才会触发 changed → applyZoom
      }
      if (zoomLabel != null) {
         zoomLabel.setText("1x");
      }
      applyZoom();   // 值本来就是 1x 时上面不触发回调，这里兜一次（末尾 applyCanvasPan 把平移归位）
   }

   /**
    * 纯函数（无 UI 依赖，便于 headless 回归）：画笔/橡皮的「落笔整数框」，返回 {x0,y0,x1,y1}（画布坐标，y 向下）。
    * 画笔沿用 paintDot 的规则（边长 size、以鼠标所在像素为中心），橡皮沿用 eraseDot 的规则（半径 size、最小 2px）。
    * 光标预览与实际落笔共用这一处，保证「预览框 == 真正落笔的区域」，不会出现细微处画偏一像素。
    */
   public static int[] strokeRect(boolean eraser, int size, float px, float py, int cw, int ch) {
      int ix = (int)px;
      int iy = (int)py;
      if (eraser) {
         int r = Math.max(size, 2);
         return new int[]{Math.max(0, ix - r), Math.max(0, iy - r), Math.min(cw, ix + r + 1), Math.min(ch, iy + r + 1)};
      } else {
         int s = Math.max(1, size);
         return new int[]{Math.max(0, ix - s / 2), Math.max(0, iy - s / 2), Math.min(cw, ix - s / 2 + s), Math.min(ch, iy - s / 2 + s)};
      }
   }

   /** 纯函数：画布整数框 → 画布图像局部显示坐标 {x,y,w,h}（y 轴翻转，x/y 为该框左下角）。 */
   public static float[] rectToDisplay(int[] r, int cw, int ch, float w, float h) {
      float kx = w / (float)Math.max(1, cw);
      float ky = h / (float)Math.max(1, ch);
      return new float[]{r[0] * kx, h - r[3] * ky, (r[2] - r[0]) * kx, (r[3] - r[1]) * ky};
   }

   private static void paintDot(float var0, float var1) {
      int[] var2 = strokeRect(false, brushSize, var0, var1, canvasW, canvasH);
      // 11/24 修「大直径只画方框」：Pixmap.drawRect 是【描边】（hline×2 + vline×2），
      // 画 N×N 只留一圈 1px 边框、中间全是原像素。画笔/橡皮落笔必须用 fillRect 实心填满。
      brushLayer.fillRect(var2[0], var2[1], Math.max(1, var2[2] - var2[0]), Math.max(1, var2[3] - var2[1]), brushColor);
   }

   private static void paintLine(float var0, float var1, float var2, float var3) {
      float var4 = (float)Math.hypot((double)(var2 - var0), (double)(var3 - var1));
      int var5 = Math.max(1, brushSize / 2);
      int var6 = Math.max(1, (int)(var4 / (float)var5) + 1);

      for (int var7 = 0; var7 <= var6; var7++) {
         paintDot(var0 + (var2 - var0) * (float)var7 / (float)var6, var1 + (var3 - var1) * (float)var7 / (float)var6);
      }
   }

   /**
    * 画笔/橡皮光标预览（11/24）：鼠标在画布内且当前是画笔/橡皮（非几何形状模式）时，
    * 按 strokeRect 的同一套整数框画出「真正会落笔的像素区域」——画笔用画笔色半透明填充，
    * 橡皮用白框空心（表示擦回透明），粒子够大时再描一圈对比色边框，避免细微处看不清落点。
    */
   private static void drawBrushCursor() {
      try {
         if (canvasImg == null || !brushMode || shapeMode > 0) {
            return;
         }

         float w = canvasImg.getWidth();
         float h = canvasImg.getHeight();
         if (w <= 0.0F || h <= 0.0F || canvasW <= 0 || canvasH <= 0) {
            return;
         }

         // 每帧取真实鼠标位置换算到画布局部坐标（不是 enter/exit 缓存），滚动/缩放/被对话框盖住都不会留残影
         Vec2 m = canvasImg.screenToLocalCoordinates(cursorTmp.set(Core.input.mouseX(), Core.input.mouseY()));
         // 11/29 修「拖动/缩放后画笔光标偏出鼠标」：本函数在 CanvasImage.draw() 内部执行，
         // 此刻 arc 的 Group.drawChildren 已把 translation 叠进 child.x（绘制原点 = this.x，纹理就画在这），
         // 而 parentToLocalCoordinates 又按 (x + translation) 扣了一次 → translation 被扣两次，
         // 换算结果比真实局部坐标少一个平移量：画布被拖多远，光标就同向偏多远。
         // 这里把多扣的那一次 translation 加回来，口径与 touchDown 的事件局部坐标完全一致（预览 == 落笔）。
         m.x += canvasImg.translation.x;
         m.y += canvasImg.translation.y;
         if (m.x < 0.0F || m.y < 0.0F || m.x > w || m.y > h) {
            return;
         }

         // 与 touchDown 完全同一换算：显示坐标 → 画布坐标（y 轴翻转）
         float cx = m.x / w * (float)canvasW;
         float cy = (h - m.y) / h * (float)canvasH;
         int[] r = strokeRect(eraserMode, brushSize, cx, cy, canvasW, canvasH);
         if (r[2] <= r[0] || r[3] <= r[1]) {
            return;
         }

         float[] d = rectToDisplay(r, canvasW, canvasH, w, h);
         // 必须先叠画布图像自身的原点再画：Image.draw 画纹理用的就是 this.x/this.y，
         // 光标若按局部坐标直接画会整块偏到画布左上（原版 CanvasEditDialog 的画布光标同样是 sx + this.x）。
         float ox = canvasImg.x;
         float oy = canvasImg.y;
         TextureRegion white = Core.atlas.find("white");
         Color fill = eraserMode ? Color.white : new Color(brushColor);
         cursorSavedColor.set(Draw.getColor());
         Draw.color(fill, eraserMode ? 0.22F : 0.72F);
         Draw.rect(white, ox + d[0] + d[2] * 0.5F, oy + d[1] + d[3] * 0.5F, d[2], d[3]);
         // 颗粒太小的时候描边会把填充盖掉，反而看不出颜色，所以只在边长 >= 3px 时描边
         if (d[2] >= 3.0F && d[3] >= 3.0F) {
            float lum = fill.r * 0.3F + fill.g * 0.6F + fill.b * 0.1F;
            Draw.color(lum > 0.55F ? Color.black : Color.white, 0.95F);
            Draw.rect(white, ox + d[0] + d[2] * 0.5F, oy + d[1] + 0.5F, d[2], 1.0F);
            Draw.rect(white, ox + d[0] + d[2] * 0.5F, oy + d[1] + d[3] - 0.5F, d[2], 1.0F);
            Draw.rect(white, ox + d[0] + 0.5F, oy + d[1] + d[3] * 0.5F, 1.0F, d[3]);
            Draw.rect(white, ox + d[0] + d[2] - 0.5F, oy + d[1] + d[3] * 0.5F, 1.0F, d[3]);
         }

         Draw.color(cursorSavedColor);
      } catch (Throwable var1) {
      }
   }

   /** 纯函数：像素中心是否落在形状内（画布 Pixmap 坐标，y 向下）。1=椭圆 2=矩形 3=直角三角形。 */
   public static boolean shapeInside(int kind, float px, float py, float x1, float y1, float x2, float y2) {
      if (kind == 1) {
         // 圆/椭圆：宽高各自一套半径，允许宽高不同（即椭圆）；拖正方形即为标准圆。
         float cx = (x1 + x2) / 2.0F;
         float cy = (y1 + y2) / 2.0F;
         float rx = Math.max(0.5F, Math.abs(x2 - x1) / 2.0F);
         float ry = Math.max(0.5F, Math.abs(y2 - y1) / 2.0F);
         float nx = (px - cx) / rx;
         float ny = (py - cy) / ry;
         return nx * nx + ny * ny <= 1.0F;
      } else if (kind == 3) {
         // 三角形顶点：拖拽框左下、右上、右下（直角三角）
         float ax = Math.min(x1, x2), bx = Math.max(x1, x2);
         float cy1 = Math.min(y1, y2), dy = Math.max(y1, y2);
         return inTri(px, py, ax, dy, bx, cy1, bx, dy);
      } else {
         return true;
      }
   }

   /** 把形状像素直接写进目标 Pixmap；color=0 时是「透明擦除」（预览与应用共用同一判定）。 */
   private static void stampShape(Pixmap target, float x1, float y1, float x2, float y2, int kind, int color) {
      int minX = Math.max(0, (int)Math.floor(Math.min(x1, x2)));
      int maxX = Math.min(target.getWidth() - 1, (int)Math.ceil(Math.max(x1, x2)));
      int minY = Math.max(0, (int)Math.floor(Math.min(y1, y2)));
      int maxY = Math.min(target.getHeight() - 1, (int)Math.ceil(Math.max(y1, y2)));
      if (maxX < minX || maxY < minY) {
         return;
      }

      for (int y = minY; y <= maxY; y++) {
         for (int x = minX; x <= maxX; x++) {
            if (shapeInside(kind, x + 0.5F, y + 0.5F, x1, y1, x2, y2)) {
               target.setRaw(x, y, color);
            }
         }
      }
   }

   // ==================== 形状浮动预览 / 右侧四箭头 ====================

   /** 右侧控件：照「贴图音频 → 多贴图编辑」选中层后的四个白色三角箭头，按十字排布。 */
   private static Table buildShapePanel() {
      Table p = new Table();
      p.top().left();
      Label head = new Label("形状位置 · 四向箭头 · 参数");
      head.setColor(Pal.accent);
      head.setFontScale(1.05F);
      p.add(head).left().padBottom(4.0F);
      p.row();

      Table cross = new Table();
      float bw = 62.0F, bh = 38.0F;
      cross.add().size(bw, bh);
      cross.add(shapeArrowButton("▲", ARROW_UP)).size(bw, bh);
      cross.add().size(bw, bh);
      cross.row();
      cross.add(shapeArrowButton("◀", ARROW_LEFT)).size(bw, bh);
      Label center = new Label("◆");
      center.setColor(Color.lightGray);
      cross.add(center).size(bw, bh).center();
      cross.add(shapeArrowButton("▶", ARROW_RIGHT)).size(bw, bh);
      cross.row();
      cross.add().size(bw, bh);
      cross.add(shapeArrowButton("▼", ARROW_DOWN)).size(bw, bh);
      cross.add().size(bw, bh);
      p.add(cross).left().padBottom(6.0F);
      p.row();

      shapeInfoLb = new Label("");
      shapeInfoLb.setWrap(true);
      shapeInfoLb.setColor(Color.lightGray);
      p.add(shapeInfoLb).left().width(300.0F).padBottom(6.0F);
      p.row();

      // 两个参数空位：直接显示宽/高，也可输入数字精确编辑形状尺寸（位置仍由箭头/画布拖动控制）。
      Label paramHead = new Label("形状参数（可直接编辑）");
      paramHead.setColor(Color.lightGray);
      paramHead.setFontScale(0.9F);
      p.add(paramHead).left().padBottom(2.0F);
      p.row();
      Table params = new Table();
      shapeWLabel = new Label("宽 W");
      params.add(shapeWLabel).left().padRight(4.0F);
      shapeWField = new TextField("");
      shapeWField.setFilter((f, c) -> Character.isDigit(c));
      shapeWField.setMaxLength(4);
      shapeWField.changed(() -> applyShapeParams(true));
      params.add(shapeWField).width(80.0F).padRight(10.0F);
      shapeHLabel = new Label("高 H");
      params.add(shapeHLabel).left().padRight(4.0F);
      shapeHField = new TextField("");
      shapeHField.setFilter((f, c) -> Character.isDigit(c));
      shapeHField.setMaxLength(4);
      shapeHField.changed(() -> applyShapeParams(false));
      params.add(shapeHField).width(80.0F);
      p.add(params).left().padBottom(4.0F);
      p.row();
      Label paramTip = new Label("圆/椭圆：宽高各自独立，拖正方形=标准圆、拖长方形=椭圆；改参数只重建形状，移动只改位置。");
      paramTip.setColor(Color.lightGray);
      paramTip.setFontScale(0.82F);
      paramTip.setWrap(true);
      p.add(paramTip).left().width(300.0F).padBottom(6.0F);
      p.row();

      Table acts = new Table();
      B.button(acts, "应用形状", "Apply", () -> applyPendingShape(), 140.0F, 40.0F).padRight(6.0F);
      B.button(acts, "取消形状", "Cancel", () -> cancelPendingShape(), 140.0F, 40.0F);
      p.add(acts).left().padBottom(6.0F);
      p.row();

      Label tip = new Label("▲▼ 都只看鼠标 Y 位移、◀▶ 都只看 X 位移（正向跟手）；按住左键拖动，鼠标离开按钮仍可继续移动；单击 = 1px 微调。\n"
         + "移动只搬整个形状（宽高/轮廓不变）；画布上按住形状内部也能整体拖动，形状外按下 = 重新画框。");
      tip.setColor(Color.lightGray);
      tip.setFontScale(0.85F);
      tip.setWrap(true);
      p.add(tip).left().width(300.0F);
      updateShapeInfo();
      return p;
   }

   private static TextButton shapeArrowButton(String text, int kind) {
      // 复制样式并去掉 checked 底图：箭头是「按住拖动」控件，不该留下被选中的高亮外观。
      TextButtonStyle st = new TextButtonStyle(Styles.flatt);
      st.checked = null;
      st.checkedOver = null;
      TextButton b = new TextButton(text, st);
      b.getLabel().setFontScale(2.0F);
      b.getLabel().setColor(Color.white);   // 与多贴图编辑里的白色三角箭头一致
      b.addListener(shapeArrowDrag(kind));
      return b;
   }

   /**
    * 箭头拖动监听，严格照抄 IconCropUI.controlDrag / ContentPreviewUI.lyrArrowDrag：
    * touchDown 返回 true 让 Scene 注册 touchFocus（鼠标移出按钮仍持续收 touchDragged/touchUp，不断触），
    * 坐标一律用 e.stageX/stageY 全局帧间增量，拖动过程中只改形状坐标、绝不重建按钮 actor。
    */
   private static InputListener shapeArrowDrag(int kind) {
      return new InputListener() {
         private float lx, ly, travelled;
         private boolean drag;

         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (btn != KeyCode.mouseLeft) {
               return false;
            }

            lx = e.stageX;
            ly = e.stageY;
            travelled = 0.0F;
            drag = true;
            return true;
         }

         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            if (!drag) {
               return;
            }

            float dx = e.stageX - lx;
            float dy = e.stageY - ly;
            travelled += Math.abs(dx) + Math.abs(dy);
            lx = e.stageX;
            ly = e.stageY;
            movePendingShape(kind, dx, dy, false);
         }

         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (drag && travelled < 3.0F) {
               movePendingShape(kind, 0.0F, 0.0F, true);   // 纯单击 = 1px 单步
            }

            drag = false;
         }
      };
   }

   /**
    * 纯函数（headless 可测）：返回【视觉坐标】增量 {dx, dy}，stageY 向上为正。
    * 反直觉但按用户要求：▲ 与 ▼ 拖动功能完全相同（只测 Y 向量、直接正向叠加、不取绝对值），
    * ◀ 与 ▶ 完全相同（只测 X 向量）；只有纯单击才按各自方向做 1px 单步（与 lyrArrowDrag.clicked 一致）。
    * zoom：鼠标屏幕像素 → 画布像素的换算，保证放大后拖动仍然跟手。
    */
   public static float[] shapeArrowDelta(int kind, float mx, float my, boolean click, float zoom) {
      float gain = 1.0F / Math.max(1.0F, zoom);
      switch (kind) {
         case ARROW_UP:
         case ARROW_DOWN:
            return new float[]{0.0F, click ? (kind == ARROW_UP ? 1.0F : -1.0F) : my * gain};
         case ARROW_LEFT:
         case ARROW_RIGHT:
            return new float[]{click ? (kind == ARROW_RIGHT ? 1.0F : -1.0F) : mx * gain, 0.0F};
         default:
            return new float[]{0.0F, 0.0F};
      }
   }

   private static void movePendingShape(int kind, float mx, float my, boolean click) {
      if (!shapePlaced) {
         return;   // 还没有定下的形状：状态标签已提示，不刷 toast
      }

      float[] d = shapeArrowDelta(kind, mx, my, click, (float)Math.max(1, zoomX));
      // stageY 向上为正、画布 Pixmap 的 y 向下为正，故这里做一次坐标系翻转（不是按箭头方向取反）。
      translatePendingShape(d[0], -d[1]);
   }

   /**
    * 纯函数（headless 可测）：带亚像素余量地把位移量化成整数像素步。
    * 返回 {stepX, stepY, 新余量X, 新余量Y}；截断取整对正负方向对称，放大后连续小位移也会累积成整像素移动。
    */
   public static float[] shapeMoveStep(float dx, float dy, float remX, float remY) {
      float tx = remX + dx, ty = remY + dy;
      int sx = (int)tx, sy = (int)ty;
      return new float[]{(float)sx, (float)sy, tx - sx, ty - sy};
   }

   /** 只改位置：两角同步加整数步长；形状宽高、种类、颜色和掩码全部保持不变。 */
   private static void translatePendingShape(float dx, float dy) {
      float[] st = shapeMoveStep(dx, dy, shapeMoveRemX, shapeMoveRemY);
      int sx = (int)st[0], sy = (int)st[1];
      shapeMoveRemX = st[2];
      shapeMoveRemY = st[3];
      shapeX1 += sx;
      shapeX2 += sx;
      shapeY1 += sy;
      shapeY2 += sy;
      clampShapeBox();
      refreshShapePreview();
   }

   private static int shapeBoxLeft() {
      return Math.round(Math.min(shapeX1, shapeX2));
   }

   private static int shapeBoxTop() {
      return Math.round(Math.min(shapeY1, shapeY2));
   }

   private static int shapeBoxW() {
      return Math.max(1, Math.round(Math.abs(shapeX2 - shapeX1)));
   }

   private static int shapeBoxH() {
      return Math.max(1, Math.round(Math.abs(shapeY2 - shapeY1)));
   }

   private static boolean shapeBoxContains(float x, float y) {
      return x >= (float)shapeBoxLeft() && x <= (float)(shapeBoxLeft() + shapeBoxW())
         && y >= (float)shapeBoxTop() && y <= (float)(shapeBoxTop() + shapeBoxH());
   }

   /** 按拖拽起终点生成整数框；圆/椭圆直接用拖框宽高（不强制正方形）。仅「定义形状」阶段调用。 */
   private static void setShapeBoxFromDrag(float bx, float by) {
      int ax = Math.round(shapeAnchorX), ay = Math.round(shapeAnchorY);
      int px = Math.round(bx), py = Math.round(by);
      int left, top, w, h;
      if (shapeKind == 1) {
         // 圆/椭圆：直接用拖拽框的宽高，不做强制正方形处理。
         left = Math.min(ax, px);
         top = Math.min(ay, py);
         w = Math.max(1, Math.abs(px - ax));
         h = Math.max(1, Math.abs(py - ay));
      } else {
         left = Math.min(ax, px);
         top = Math.min(ay, py);
         w = Math.max(1, Math.abs(px - ax));
         h = Math.max(1, Math.abs(py - ay));
      }

      left = Math.max(0, Math.min(canvasW - 1, left));
      top = Math.max(0, Math.min(canvasH - 1, top));
      w = Math.max(1, Math.min(canvasW - left, w));
      h = Math.max(1, Math.min(canvasH - top, h));

      shapeX1 = (float)left;
      shapeY1 = (float)top;
      shapeX2 = (float)(left + w);
      shapeY2 = (float)(top + h);
   }

   private static void beginShapeDrag(float x, float y) {
      shapeDrawing = true;
      shapePlaced = false;
      shapeKind = shapeMode;
      shapeColor = brushColor;
      shapeErase = shapeTransparent;
      shapeAnchorX = x;
      shapeAnchorY = y;
      shapeMoveRemX = shapeMoveRemY = 0.0F;
      setShapeBoxFromDrag(x, y);
      refreshShapePreview();
   }

   /** 形状定下的那一刻生成一次像素掩码；此后预览、应用、擦除都只读它，移动绝不重建。 */
   private static void rebuildShapeMask() {
      if (shapeMask != null) {
         shapeMask.dispose();
         shapeMask = null;
      }

      int w = shapeBoxW(), h = shapeBoxH();
      try {
         shapeMask = new Pixmap(w, h);
         shapeMask.fill(0);
         stampShape(shapeMask, 0.0F, 0.0F, (float)w, (float)h, shapeKind, -1);
      } catch (Exception e) {
         shapeMask = null;   // headless 无 GL 时的降级：blit 会回退到按框重画
      }
   }

   private static void ensureShapeMask() {
      if (shapeMask == null || shapeMask.getWidth() != shapeBoxW() || shapeMask.getHeight() != shapeBoxH()) {
         rebuildShapeMask();
      }
   }

   private static boolean shapeMaskCovers(int x, int y) {
      if (shapeMask == null) {
         return false;
      }

      int lx = x - shapeBoxLeft(), ly = y - shapeBoxTop();
      return lx >= 0 && ly >= 0 && lx < shapeMask.getWidth() && ly < shapeMask.getHeight()
         && shapeMask.getRaw(lx, ly) != 0;
   }

   /** 把缓存掩码整体搬到当前框位置：这就是「只移动整体、不改变形状」的实现核心。 */
   private static void blitShapeMask(Pixmap target, int color) {
      if (shapeMask == null) {
         stampShape(target, shapeX1, shapeY1, shapeX2, shapeY2, shapeKind, color);
         return;
      }

      int left = shapeBoxLeft(), top = shapeBoxTop();
      for (int y = 0; y < shapeMask.getHeight(); y++) {
         for (int x = 0; x < shapeMask.getWidth(); x++) {
            if (shapeMask.getRaw(x, y) == 0) {
               continue;
            }

            int tx = left + x, ty = top + y;
            if (tx >= 0 && ty >= 0 && tx < target.getWidth() && ty < target.getHeight()) {
               target.setRaw(tx, ty, color);
            }
         }
      }
   }

   /** 形状整体保持在画布内（保持尺寸，不做拉伸）。 */
   private static void clampShapeBox() {
      float minX = Math.min(shapeX1, shapeX2), maxX = Math.max(shapeX1, shapeX2);
      float minY = Math.min(shapeY1, shapeY2), maxY = Math.max(shapeY1, shapeY2);
      float dx = 0.0F, dy = 0.0F;
      if (maxX - minX < (float)(canvasW - 1)) {
         if (minX < 0.0F) {
            dx = -minX;
         } else if (maxX > (float)(canvasW - 1)) {
            dx = (float)(canvasW - 1) - maxX;
         }
      }

      if (maxY - minY < (float)(canvasH - 1)) {
         if (minY < 0.0F) {
            dy = -minY;
         } else if (maxY > (float)(canvasH - 1)) {
            dy = (float)(canvasH - 1) - maxY;
         }
      }

      shapeX1 += dx;
      shapeX2 += dx;
      shapeY1 += dy;
      shapeY2 += dy;
   }

   private static void refreshShapePreview() {
      updateCanvasTex();
      updateShapeInfo();
   }

   private static void updateShapeInfo() {
      if (shapeInfoLb == null) {
         return;
      }

      if (!shapeDrawing && !shapePlaced) {
         shapeInfoLb.setText("未放置形状：选圆形/矩形/三角形后在画布上拖拽");
         setShapeParamLabels(false);
         setShapeParamFields("", "");
         return;
      }

      setShapeParamLabels(shapeKind == 1);
      String name = shapeKind == 1 ? "圆形/椭圆" : (shapeKind == 2 ? "矩形" : "三角形");
      int x = shapeBoxLeft(), y = shapeBoxTop(), w = shapeBoxW(), h = shapeBoxH();
      shapeInfoLb.setText((shapeDrawing ? "拖拽中：" : "待放置（只移动整体）：") + name
         + (shapeErase ? "(透明擦除)" : "") + "  x=" + x + " y=" + y + "  " + w + "×" + h);
      setShapeParamFields(String.valueOf(w), String.valueOf(h));
   }

   private static void setShapeParamLabels(boolean circle) {
      // 圆/椭圆均用「宽 W / 高 H」两个独立参数位（不再强制宽高一致）。
      if (shapeWLabel != null) {
         shapeWLabel.setText("宽 W");
      }

      if (shapeHLabel != null) {
         shapeHLabel.setText("高 H");
      }
   }

   /** 参数空位只在状态变化时回写；正在输入（shapeParamUpdating）时不碰 TextField，避免打断打字。 */
   private static void setShapeParamFields(String w, String h) {
      if (shapeParamUpdating || shapeWField == null || shapeHField == null) {
         return;
      }

      // setText 默认会派发 changed 事件，这里加守卫防止「回写 → 触发编辑 → 再回写」的递归。
      shapeParamUpdating = true;
      if (!w.equals(shapeWField.getText())) {
         shapeWField.setText(w);
      }

      if (!h.equals(shapeHField.getText())) {
         shapeHField.setText(h);
      }

      shapeParamUpdating = false;
   }

   /** 纯函数（headless 可测）：参数位输入的宽高归一化（仅做边界钳制；圆/椭圆不再强制两值一致）。 */
   public static int[] shapeParamDims(int w, int h, int kind, boolean fromW, int maxW, int maxH) {
      w = Math.max(1, Math.min(maxW, w));
      h = Math.max(1, Math.min(maxH, h));
      return new int[]{w, h};
   }

   /** 两个参数空位可直接输入数字：改宽/高会重建形状（圆/椭圆可独立编辑，不影响位置）。 */
   private static void applyShapeParams(boolean fromW) {
      if (shapeParamUpdating || (!shapePlaced && !shapeDrawing)) {
         return;
      }

      int w = shapeBoxW(), h = shapeBoxH();
      try {
         String sw = shapeWField == null ? "" : shapeWField.getText().trim();
         String sh = shapeHField == null ? "" : shapeHField.getText().trim();
         if (!sw.isEmpty()) {
            w = Integer.parseInt(sw);
         }

         if (!sh.isEmpty()) {
            h = Integer.parseInt(sh);
         }
      } catch (Exception e) {
         return;
      }

      int[] dims = shapeParamDims(w, h, shapeKind, fromW, canvasW, canvasH);
      w = dims[0];
      h = dims[1];
      int left = shapeBoxLeft(), top = shapeBoxTop();
      shapeX1 = (float)left;
      shapeY1 = (float)top;
      shapeX2 = (float)(left + w);
      shapeY2 = (float)(top + h);
      clampShapeBox();
      shapeParamUpdating = true;
      rebuildShapeMask();
      refreshShapePreview();
      shapeParamUpdating = false;
   }

   private static void clearPendingShapeState() {
      shapeDrawing = false;
      shapePlaced = false;
      shapeCanvasMoving = false;
      shapeKind = 0;
      shapeX1 = shapeY1 = shapeX2 = shapeY2 = 0.0F;
      shapeAnchorX = shapeAnchorY = 0.0F;
      shapeMoveRemX = shapeMoveRemY = 0.0F;
      shapeErase = false;
      if (shapeMask != null) {
         shapeMask.dispose();
         shapeMask = null;
      }
   }

   /** 固化浮动形状：先存快照（此时 compPixmap 不含形状）→ 写入 brushLayer → rebuild。 */
   private static void applyPendingShape() {
      if (shapeDrawing) {
         // 拖拽没结束就别固化半截形状（例如异常路径），直接丢弃。
         cancelPendingShape();
         return;
      }

      if (!shapePlaced) {
         return;
      }

      if (brushLayer == null || compPixmap == null) {
         clearPendingShapeState();
         return;
      }

      pushUndo();
      ensureShapeMask();
      if (shapeErase) {
         eraseShapePixels();
      } else {
         blitShapeMask(brushLayer, shapeColor);
      }

      clearPendingShapeState();
      rebuild();
      updateShapeInfo();
   }

   private static void cancelPendingShape() {
      if (!shapeDrawing && !shapePlaced) {
         return;
      }

      clearPendingShapeState();
      updateCanvasTex();
      updateShapeInfo();
   }

   /**
    * 透明形状 = 擦除。brushLayer 本身全透明，写 0 不会生效，且 mergeLayer 会跳过 alpha=0，
    * 所以这里照 persistErase() 的思路，按形状精确擦除各图层原 PNG（并擦掉 brushLayer 上已画内容），
    * 再由 rebuild() 重新合成 —— 保证预览、画布显示与「保存合成」三者一致。
    */
   private static void eraseShapePixels() {
      int minX = Math.max(0, shapeBoxLeft());
      int maxX = Math.min(canvasW - 1, shapeBoxLeft() + shapeBoxW());
      int minY = Math.max(0, shapeBoxTop());
      int maxY = Math.min(canvasH - 1, shapeBoxTop() + shapeBoxH());
      if (maxX < minX || maxY < minY) {
         return;
      }

      for (int y = minY; y <= maxY; y++) {
         for (int x = minX; x <= maxX; x++) {
            if (shapeMaskCovers(x, y)) {
               brushLayer.setRaw(x, y, 0);
            }
         }
      }

      for (PaintUI.Layer var3 : layers) {
         Pixmap var4 = loadPix(var3.tex);
         if (var4 == null) {
            continue;
         }

         boolean changed = false;
         int ox = (int)var3.x, oy = (int)var3.y;
         for (int y = minY; y <= maxY; y++) {
            int ly = y - oy;
            if (ly < 0 || ly >= var4.getHeight()) {
               continue;
            }

            for (int x = minX; x <= maxX; x++) {
               int lx = x - ox;
               if (lx < 0 || lx >= var4.getWidth() || !shapeMaskCovers(x, y)) {
                  continue;
               }

               if (var4.getRaw(lx, ly) != 0) {
                  var4.setRaw(lx, ly, 0);
                  changed = true;
               }
            }
         }

         if (changed) {
            Path var5 = findSpriteFile(var3.tex);
            if (var5 != null) {
               PixmapIO.writePng(new Fi(var5.toFile()), var4);
            }
         }

         var4.dispose();
      }
   }

   private static boolean inTri(float px, float py, float ax, float ay, float bx, float by, float cx, float cy) {
      float d1 = sign(px, py, ax, ay, bx, by);
      float d2 = sign(px, py, bx, by, cx, cy);
      float d3 = sign(px, py, cx, cy, ax, ay);
      boolean neg = (d1 < 0.0F) || (d2 < 0.0F) || (d3 < 0.0F);
      boolean pos = (d1 > 0.0F) || (d2 > 0.0F) || (d3 > 0.0F);
      return !(neg && pos);
   }

   private static float sign(float px, float py, float ax, float ay, float bx, float by) {
      return (px - bx) * (ay - by) - (ax - bx) * (py - by);
   }

   private static void eraseDot(float var0, float var1) {
      int[] var2 = strokeRect(true, brushSize, var0, var1, canvasW, canvasH);
      int var5 = var2[0];
      int var6 = var2[1];
      int var9 = Math.max(1, var2[2] - var2[0]);
      int var10 = Math.max(1, var2[3] - var2[1]);
      // 橡皮同样是「整块擦回透明」，也要 fillRect（drawRect 只会擦掉一圈边框）
      brushLayer.fillRect(var5, var6, var9, var10, 0);
      if (compPixmap != null) {
         compPixmap.fillRect(var5, var6, var9, var10, 0);
      }

      updateCanvasTex();
      eraseRects.add(new int[]{var5, var6, var9, var10});
   }

   private static void eraseLine(float var0, float var1, float var2, float var3) {
      float var4 = (float)Math.hypot((double)(var2 - var0), (double)(var3 - var1));
      int var5 = Math.max(1, Math.max(brushSize, 2));
      int var6 = Math.max(1, (int)(var4 / (float)var5) + 1);

      for (int var7 = 0; var7 <= var6; var7++) {
         eraseDot(var0 + (var2 - var0) * (float)var7 / (float)var6, var1 + (var3 - var1) * (float)var7 / (float)var6);
      }
   }

   private static void persistErase() {
      try {
         for (int[] var1 : eraseRects) {
            for (PaintUI.Layer var3 : layers) {
               Pixmap var4 = loadPix(var3.tex);
               if (var4 != null) {
                  int var5 = (int)((float)var1[0] - var3.x);
                  int var6 = (int)((float)var1[1] - var3.y);
                  int var7 = var1[2];
                  int var8 = var1[3];
                  int var9 = Math.max(0, var5);
                  int var10 = Math.max(0, var6);
                  int var11 = Math.min(var4.getWidth(), var5 + var7);
                  int var12 = Math.min(var4.getHeight(), var6 + var8);
                  if (var11 > var9 && var12 > var10) {
                     // 擦除落盘也必须是整块：描边只会把一个空心框写回 PNG
                     var4.fillRect(var9, var10, var11 - var9, var12 - var10, 0);
                     Path var13 = findSpriteFile(var3.tex);
                     if (var13 != null) {
                        PixmapIO.writePng(new Fi(var13.toFile()), var4);
                     }
                  }

                  var4.dispose();
               }
            }
         }

         eraseRects.clear();
         rebuild();
      } catch (Exception var14) {
      }
   }

   private static void importImage() {
      FilePick.pickFile("导入图片到画布", new String[]{"*.png", "*.jpg", "*.jpeg"}, "图片 (*.png;*.jpg;*.jpeg)", PaintUI::importImagePath);
   }

   private static void importImagePath(String var0) {
      try {
         if (var0 == null || var0.trim().isEmpty()) {
            return;
         }

         File var1 = new File(var0);
         if (!var1.isFile()) {
            Vars.ui.showInfo("未选择文件");
            return;
         }

         String var2 = var1.getName().replaceFirst("(?i)\\.[^.]+$", "");
         String var3 = var1.getName().contains(".") ? var1.getName().substring(var1.getName().lastIndexOf(46) + 1).toLowerCase() : "";
         if (!var3.equals("png") && !var3.equals("jpg") && !var3.equals("jpeg")) {
            Vars.ui.showInfo("仅支持 png/jpg 图片");
            return;
         }

         importPixToCanvas(new Pixmap(new Fi(var1)), var2);
      } catch (Throwable var4) {
         Vars.ui.showInfo("导入失败: " + var4);
      }
   }

   private static void importPixToCanvas(Pixmap var0, String var1) {
      try {
         if (var0.getWidth() <= canvasW && var0.getHeight() <= canvasH) {
            Path var2 = ModManager.projectRoot(mod).resolve("sprites");
            Files.createDirectories(var2);
            Path var3 = var2.resolve(var1 + ".png");
            int var4 = 1;

            while (Files.exists(var3)) {
               var3 = var2.resolve(var1 + "-" + var4++ + ".png");
            }

            PixmapIO.writePng(new Fi(var3.toFile()), var0);
            String var5 = var3.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            replaceWithLayer(var5);
            var0.dispose();
         } else {
            cropImportDialog(var0, var1);
         }
      } catch (Exception var6) {
         Vars.ui.showInfo("导入失败: " + var6);
      }
   }

   private static void replaceWithLayer(String var0) {
      pushUndo();
      layers.clear();
      brushLayer.dispose();
      brushLayer = new Pixmap(canvasW, canvasH);
      PaintUI.Layer var1 = new PaintUI.Layer(var0);
      var1.level = 1;
      layers.add(var1);
      saveLayers();
      rebuild();
   }

   private static void addLayer(String var0) {
      int var1 = 0;

      for (PaintUI.Layer var3 : layers) {
         var1 = Math.max(var1, var3.level);
      }

      PaintUI.Layer var4 = new PaintUI.Layer(var0);
      var4.level = var1 + 1;
      layers.add(var4);
      saveLayers();
      rebuild();
   }

   private static void cropImportDialog(Pixmap var0, String var1) {
      cropImportDialog(var0, var1, false);
   }

   private static void cropImportDialog(final Pixmap var0, String var1, boolean var2) {
      BaseDialog var3 = new BaseDialog(
         "裁剪导入 - " + var1 + "（图片 " + var0.getWidth() + "x" + var0.getHeight() + " 大于画布 " + canvasW + "x" + canvasH + "，拖动预览图或滚动条对准后点\"确定\"自动截取画布内像素）"
      );
      Table var4 = var3.cont;
      var4.defaults().pad(3.0F);
      final int var5 = var0.getWidth() - canvasW;
      final int var6 = var0.getHeight() - canvasH;
      final float[] var7 = new float[]{0.0F};
      final float[] var8 = new float[]{0.0F};
      Image var9 = new Image();
      var4.add("X:").left();
      Slider var10 = new Slider(0.0F, (float)Math.max(1, var5), 1.0F, false);
      Slider var11 = new Slider(0.0F, Math.max(0.1F, (float)var5 / 10.0F), 0.01F, false);
      var10.setValue(0.0F);
      var11.setValue(0.0F);
      var4.add(var10).width(300.0F).padRight(10.0F);
      var4.add("细").left().padRight(4.0F);
      var4.add(var11).width(300.0F);
      var4.row();
      var4.add("Y:").left();
      Slider var12 = new Slider(0.0F, (float)Math.max(1, var6), 1.0F, false);
      Slider var13 = new Slider(0.0F, Math.max(0.1F, (float)var6 / 10.0F), 0.01F, false);
      var12.setValue(0.0F);
      var13.setValue(0.0F);
      var4.add(var12).width(300.0F).padRight(10.0F);
      var4.add("细").left().padRight(4.0F);
      var4.add(var13).width(300.0F);
      var4.row();
      var4.add(var9).size(320.0F, 320.0F).colspan(2);
      var4.row();
      final Consumer<Float> var14 = var4x -> renderCropPreview(var9, var0, var7, var8);
      var9.touchable = Touchable.enabled;
      var9.addListener(new InputListener() {
         private float lastPx = -1.0F;
         private float lastPy = -1.0F;

         @Override
         public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5x) {
            this.lastPx = var2;
            this.lastPy = var3;
            return true;
         }

         @Override
         public void touchDragged(InputEvent var1, float var2, float var3, int var4) {
            float var5x = (var2 - this.lastPx) / 320.0F * (float)var0.getWidth();
            float var6x = (var3 - this.lastPy) / 320.0F * (float)var0.getHeight();
            var7[0] = Math.max(0.0F, Math.min((float)var5, var7[0] + var5x));
            var8[0] = Math.max(0.0F, Math.min((float)var6, var8[0] + var6x));
            var14.accept(var7[0]);
            this.lastPx = var2;
            this.lastPy = var3;
         }
      });
      var10.changed(() -> {
         var7[0] = var10.getValue() + var11.getValue() * 10.0F;
         var14.accept(var7[0]);
      });
      var11.changed(() -> {
         var7[0] = var10.getValue() + var11.getValue() * 10.0F;
         var14.accept(var7[0]);
      });
      var12.changed(() -> {
         var8[0] = var12.getValue() + var13.getValue() * 10.0F;
         var14.accept(var8[0]);
      });
      var13.changed(() -> {
         var8[0] = var12.getValue() + var13.getValue() * 10.0F;
         var14.accept(var8[0]);
      });
      renderCropPreview(var9, var0, var7, var8);
      var4.row();
      B.button(var4, "确定（截取画布内内容）", "Confirm Crop", () -> {
         try {
            int var8x = Math.max(0, Math.min(var5, (int)var7[0]));
            int var9x = Math.max(0, Math.min(var6, (int)var8[0]));
            Pixmap var10x = new Pixmap(canvasW, canvasH);
            var10x.draw(var0, 0, 0, var8x, var9x, canvasW, canvasH);
            Path var11x = ModManager.projectRoot(mod).resolve("sprites");
            Files.createDirectories(var11x);
            Path var12x = var11x.resolve(var1 + ".png");
            int var13x = 1;

            while (Files.exists(var12x)) {
               var12x = var11x.resolve(var1 + "-" + var13x++ + ".png");
            }

            PixmapIO.writePng(new Fi(var12x.toFile()), var10x);
            var10x.dispose();
            String var14x = var12x.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            if (var2) {
               addLayer(var14x);
            } else {
               replaceWithLayer(var14x);
            }

            var3.hide();
         } catch (Exception var15) {
            Vars.ui.showInfo("截取失败: " + var15);
         }
      }, 260.0F, 48.0F).padTop(8.0F);
      B.button(var4, "取消", "Cancel", () -> var3.hide(), 100.0F, 48.0F).padTop(8.0F).padLeft(6.0F);
      var3.show();
   }

   private static void renderCropPreview(Image var0, Pixmap var1, float[] var2, float[] var3) {
      try {
         if (prevOldTex != null) {
            prevOldTex.dispose();
            prevOldTex = null;
         }

         int var4 = Math.max(0, Math.min(var1.getWidth() - canvasW, (int)var2[0]));
         int var5 = Math.max(0, Math.min(var1.getHeight() - canvasH, (int)var3[0]));
         float var6 = Math.min(320.0F / (float)var1.getWidth(), 320.0F / (float)var1.getHeight());
         int var7 = Math.max(1, (int)((float)var1.getWidth() * var6));
         int var8 = Math.max(1, (int)((float)var1.getHeight() * var6));
         Pixmap var9 = scalePixmap(var1, var7, var8);
         int var10 = var4 * var7 / var1.getWidth();
         int var11 = var5 * var8 / var1.getHeight();
         int var12 = Math.max(1, canvasW * var7 / var1.getWidth());
         int var13 = Math.max(1, canvasH * var8 / var1.getHeight());
         int var14 = new Color(0.0F, 0.0F, 0.0F, 0.5F).rgba8888();
         int var15 = Color.white.rgba8888();
         var9.drawRect(0, 0, var7, var11, var14);
         var9.drawRect(0, var11 + var13, var7, Math.max(1, var8 - var11 - var13), var14);
         var9.drawRect(0, var11, var10, var13, var14);
         var9.drawRect(var10 + var12, var11, Math.max(1, var7 - var10 - var12), var13, var14);
         var9.drawRect(var10, var11, var12, 1, var15);
         var9.drawRect(var10, var11 + var13 - 1, var12, 1, var15);
         var9.drawRect(var10, var11, 1, var13, var15);
         var9.drawRect(var10 + var12 - 1, var11, 1, var13, var15);
         Texture var16 = new Texture(var9);
         prevOldTex = var16;
         var0.setDrawable(new TextureRegion(var16));
         var9.dispose();
      } catch (Exception var17) {
      }
   }

   private static Pixmap scalePixmap(Pixmap var0, int var1, int var2) {
      Pixmap var3 = new Pixmap(var1, var2);

      for (int var4 = 0; var4 < var2; var4++) {
         int var5 = Math.min(var0.getHeight() - 1, var4 * var0.getHeight() / var2);

         for (int var6 = 0; var6 < var1; var6++) {
            int var7 = Math.min(var0.getWidth() - 1, var6 * var0.getWidth() / var1);
            pxSet(var3, var6, var4, pxAt(var0, var7, var5));
         }
      }

      return var3;
   }

   private static void vanillaImportDialog() {
      try {
         ArrayList<AtlasRegion> var0 = new ArrayList<>();
         Seq<AtlasRegion> var1 = Core.atlas.getRegions();
         if (var1 != null) {
            for (AtlasRegion var3 : var1) {
               try {
                  if (var3 != null && var3.name != null && !var3.name.isEmpty()) {
                     var0.add(var3);
                  }
               } catch (Exception var8) {
               }
            }
         }

         if (var0.isEmpty()) {
            Vars.ui.showInfo("无法读取原版图集（Core.atlas 为空）");
            return;
         }

         var0.sort((var0x, var1x) -> var0x.name.compareTo(var1x.name));
         BaseDialog var10 = new BaseDialog("导入原版贴图（共 " + var0.size() + " 个，与词典同源，点\"引用\"绑定到本内容主体贴图）");
         Table var11 = var10.cont;
         TextField var4 = new TextField("");
         var11.add("搜索:").left().padRight(6.0F);
         var11.add(var4).width(420.0F);
         var11.row();
         Table var5 = new Table();
         ScrollPane var6 = new ScrollPane(var5);
         var6.setScrollingDisabled(false, false);
         var11.add(var6).width(UIUtil.fitW(640.0F)).height(UIUtil.fitH(420.0F));
         var11.row();
         Consumer<String> var7 = var3x -> {
            var5.clear();
            int var4x = 0;
            String var5x = var3x == null ? "" : var3x.trim().toLowerCase();
            ArrayList<AtlasRegion> var6x = new ArrayList<>();

            for (AtlasRegion var8x : var0) {
               String var9x = var8x.name.toLowerCase();
               if (var5x.isEmpty() || var9x.startsWith(var5x) || var9x.contains(var5x)) {
                  var6x.add(var8x);
               }
            }

            if (!var5x.isEmpty()) {
               var6x.sort((var1xx, var2x) -> {
                  boolean var3xx = var1xx.name.toLowerCase().startsWith(var5x);
                  boolean var4xx = var2x.name.toLowerCase().startsWith(var5x);
                  if (var3xx != var4xx) {
                     return var3xx ? -1 : 1;
                  } else {
                     return Integer.compare(var1xx.name.length(), var2x.name.length());
                  }
               });
            }

            for (AtlasRegion var14 : var6x) {
               String var15 = var14.name;
               Table var10x = var5.table().get();

               try {
                  var10x.add(new Image(var14)).size(48.0F, 48.0F).padRight(6.0F);
               } catch (Exception var12) {
                  var10x.add("(无)").size(48.0F, 48.0F).padRight(6.0F);
               }

               var10x.add(var15).left().width(320.0F).padRight(10.0F);
               B.button(var10x, "引用", "Apply", () -> {
                  applyVanillaRef(var15);
                  var10.hide();
               }, 90.0F, 44.0F);
               var5.row();
               if (++var4x >= 400) {
                  var5.row();
                  var5.add("（已显示前 400 个，用搜索缩小范围）").left().color(Color.lightGray);
                  break;
               }
            }

            if (var4x == 0) {
               var5.add("（无匹配）").left().color(Color.lightGray);
            }
         };
         var4.changed(() -> var7.accept(var4.getText()));
         var7.accept("");
         B.button(var11, "关闭", "Close", () -> var10.hide(), 100.0F, 44.0F).padTop(8.0F);
         var10.show();
      } catch (Exception var9) {
         Vars.ui.showInfo("原版贴图导入失败: " + var9);
      }
   }

   private static void applyVanillaRef(String var0) {
      try {
         if (root != null && jsonFile != null) {
            String[] var1 = mainTexFields();
            String var2 = root.getString(var1[0], "");
            if (var2.isEmpty()) {
               JsonValue var3 = root.get(var1[0]);
               if (var3 != null) {
                  var3.set(var0);
               } else {
                  root.addChild(var1[0], new JsonValue(var0));
               }

               Files.write(jsonFile, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
            }
         }

         pushUndo();
         layers.clear();
         brushLayer.dispose();
         brushLayer = new Pixmap(canvasW, canvasH);
         PaintUI.Layer var5 = new PaintUI.Layer(var0);
         var5.level = 1;
         layers.add(var5);
         saveLayers();
         rebuild();
      } catch (Exception var4) {
         Vars.ui.showInfo("引用失败: " + var4);
      }
   }

   private static void canvasColorDialog() {
      BaseDialog var0 = new BaseDialog("画布颜色（仅显示用，保存合成仍为透明背景）");
      Table var1 = var0.cont;
      var1.add("选择画布底色（默认透明，背景为纯色、无参考线）：").left().padBottom(6.0F);
      var1.row();
      Table var2 = var1.table().get();
      Consumer<String> var3 = var1x -> {
         switch (var1x) {
            case "transparent":
               canvasBg = 0;
               break;
            case "white":
               canvasBg = Color.white.rgba8888();
               break;
            case "black":
               canvasBg = Color.black.rgba8888();
               break;
            case "gray":
               canvasBg = new Color(0.3F, 0.3F, 0.35F, 1.0F).rgba8888();
         }

         rebuild();
         var0.hide();
         Vars.ui.showInfoToast("画布颜色已改为 " + var1x, 1.2F);
      };
      B.button(var2, "透明", "Transparent", () -> var3.accept("transparent"), 110.0F, 44.0F).padRight(6.0F);
      B.button(var2, "白色", "White", () -> var3.accept("white"), 100.0F, 44.0F).padRight(6.0F);
      B.button(var2, "黑色", "Black", () -> var3.accept("black"), 100.0F, 44.0F).padRight(6.0F);
      B.button(var2, "深灰", "Gray", () -> var3.accept("gray"), 100.0F, 44.0F);
      var1.row();
      var1.add("提示：画布底色只辅助显示（防止贴图与背景同色看不清），保存的合成 PNG 仍为透明背景。").left().wrap().width(560.0F).color(Color.lightGray).padTop(6.0F);
      var1.row();
      B.button(var1, "关闭", "Close", () -> var0.hide(), 100.0F, 44.0F).padTop(8.0F);
      var0.show();
   }

   private static String paintBase() {
      if (jsonFile != null) {
         return jsonFile.getFileName().toString().replaceFirst("\\.[^.]+$", "");
      } else {
         if (root != null) {
            String var0 = root.getString("region", "");
            if (!var0.isEmpty()) {
               return var0;
            }
         }

         return genericName != null && !genericName.isEmpty() ? genericName : "newart";
      }
   }

   private static Path paintFile() {
      Path var0 = ModManager.projectRoot(mod).resolve("moddata").resolve("paint");
      return var0.resolve(paintBase() + ".paint.json");
   }

   private static void saveLayers() {
      try {
         Path var0 = paintFile();
         Files.createDirectories(var0.getParent());
         StringBuilder var1 = new StringBuilder();
         var1.append("{\"canvasW\":").append(canvasW).append(",\"canvasH\":").append(canvasH).append(",\"canvasBg\":").append(canvasBg).append(",\"layers\":[");

         for (int var2 = 0; var2 < layers.size(); var2++) {
            PaintUI.Layer var3 = layers.get(var2);
            var1.append("{\"tex\":\"")
               .append(jsonEsc(var3.tex))
               .append("\",\"x\":")
               .append(var3.x)
               .append(",\"y\":")
               .append(var3.y)
               .append(",\"level\":")
               .append(var3.level)
               .append(",\"sx\":")
               .append(var3.sx)
               .append(",\"sy\":")
               .append(var3.sy)
               .append(",\"rot\":")
               .append(var3.rot)
               .append("}");
            if (var2 < layers.size() - 1) {
               var1.append(",");
            }
         }

         var1.append("]}");
         Files.write(var0, var1.toString().getBytes(StandardCharsets.UTF_8));
      } catch (Exception var4) {
      }
   }

   private static void loadLayers() {
      try {
         Path var0 = paintFile();
         appendPaintLog("loadLayers: paintFile=" + var0 + " exists=" + Files.exists(var0) + " mod=" + mod + " base=" + paintBase());
         if (!Files.exists(var0)) {
            return;
         }

         JsonValue var1 = new JsonReader().parse(Files.readString(var0, StandardCharsets.UTF_8));
         int var2 = var1.getInt("canvasW", canvasW);
         int var3 = var1.getInt("canvasH", canvasH);
         if (var2 >= 16 && var3 >= 16 && var2 <= 512 && var3 <= 512) {
            canvasW = var2;
            canvasH = var3;
         }

         canvasBg = var1.getInt("canvasBg", canvasBg);
         JsonValue var4 = var1.get("layers");
         if (var4 != null) {
            layers.clear();

            for (JsonValue var6 : var4) {
               PaintUI.Layer var7 = new PaintUI.Layer(var6.getString("tex", ""));
               var7.x = var6.getFloat("x", 0.0F);
               var7.y = var6.getFloat("y", 0.0F);
               var7.level = var6.getInt("level", 1);
               var7.sx = var6.getFloat("sx", 1.0F);
               var7.sy = var6.getFloat("sy", 1.0F);
               var7.rot = var6.getFloat("rot", 0.0F);
               layers.add(var7);
            }
         }

         appendPaintLog("loadLayers: 恢复 layers=" + layers.size());
      } catch (Exception var8) {
         appendPaintLog("loadLayers 异常 :: " + var8);
      }
   }

   private static String jsonEsc(String var0) {
      return var0.replace("\\", "\\\\").replace("\"", "\\\"");
   }

   private static void canvasDialog() {
      BaseDialog var0 = new BaseDialog("画布大小");
      Table var1 = var0.cont;
      var1.add("宽度(px):").left().padRight(6.0F);
      TextField var2 = new TextField(String.valueOf(canvasW));
      var2.setFilter((var0x, var1x) -> Character.isDigit(var1x));
      var1.add(var2).width(90.0F);
      var1.row();
      var1.add("高度(px):").left().padRight(6.0F).padTop(6.0F);
      TextField var3 = new TextField(String.valueOf(canvasH));
      var3.setFilter((var0x, var1x) -> Character.isDigit(var1x));
      var1.add(var3).width(90.0F).padTop(6.0F);
      var1.row();
      var1.add("提示：游戏 1 格=32px，3x3 建筑=96x96，2x2=64x64，1x1=32x32").left().color(Color.lightGray).padTop(6.0F).width(420.0F).wrap();
      var1.row();
      B.button(var1, "应用", "Apply", () -> {
         try {
            int var3x = Integer.parseInt(var2.getText().trim());
            int var4 = Integer.parseInt(var3.getText().trim());
            if (var3x < 16 || var4 < 16 || var3x > 512 || var4 > 512) {
               Vars.ui.showInfo("范围 16~512");
               return;
            }

            if (var3x == canvasW && var4 == canvasH) {
               var0.hide();
               return;
            }

            applyPendingShape();
            pushUndo();
            Pixmap var5 = copyPixmap(compPixmap);
            canvasW = var3x;
            canvasH = var4;
            brushLayer.dispose();
            brushLayer = new Pixmap(canvasW, canvasH);
            int var6 = Math.min(var5.getWidth(), canvasW);
            int var7 = Math.min(var5.getHeight(), canvasH);
            brushLayer.draw(var5, 0, 0, 0, 0, var6, var7);
            var5.dispose();
            saveLayers();
            rebuild();
            var0.hide();
         } catch (Exception var8) {
            Vars.ui.showInfo("请输入整数");
         }
      }, 120.0F, 44.0F).padTop(8.0F);
      B.button(var1, "取消", "Cancel", () -> var0.hide(), 100.0F, 44.0F).padTop(8.0F).padLeft(6.0F);
      var0.show();
   }

   private static void brushDialog() {
      BaseDialog var0 = new BaseDialog("画笔 - 粗细（直径像素，正整数 1~50，1=1px、2=2px）与颜色");
      Table var1 = var0.cont;
      var1.defaults().pad(3.0F);
      var1.add("粗细(直径,px):").left();
      TextField var2 = new TextField(String.valueOf(brushSize));
      var2.setFilter((var0x, var1x) -> Character.isDigit(var1x));
      var1.add(var2).width(80.0F);
      B.button(var1, "应用粗细", "Apply Size", () -> {
         try {
            int var1x = Integer.parseInt(var2.getText().trim());
            if (var1x <= 0) {
               Vars.ui.showInfo("必须为正整数");
               return;
            }

            brushSize = Math.min(var1x, 50);
            if (var1x > 50) {
               var2.setText("50");
               Vars.ui.showInfo("超过 50，已按 50 计算");
            }

            updateBrushPreview();
         } catch (Exception var2x) {
            Vars.ui.showInfo("必须为正整数");
         }
      }, 110.0F, 44.0F).padLeft(8.0F);
      var1.row();
      var1.add("官方推荐颜色（游戏 Pal 色板，点击即选）:").left().padTop(6.0F).padBottom(4.0F);
      var1.row();
      Table var3 = var1.table().get();
      int var4 = 0;

      try {
         Field[] var5 = Pal.class.getFields();

         for (Field var9 : var5) {
            if (Modifier.isStatic(var9.getModifiers()) && Color.class.isAssignableFrom(var9.getType())) {
               try {
                  Color var10 = (Color)var9.get(null);
                  var3.button(var1x -> {
                     Image var2x = new Image();
                     var2x.setColor(var10);
                     var1x.add(var2x).size(26.0F, 26.0F);
                  }, () -> {
                     brushColor = var10.rgba8888();
                     setTool(TOOL_BRUSH);
                     var0.hide();
                     updateBrushPreview();
                     Vars.ui.showInfoToast("已选画笔颜色（切换到画笔模式绘制）", 1.5F);
                  }).size(30.0F, 30.0F).padRight(3.0F);
                  if (++var4 % 14 == 0) {
                     var3.row();
                  }
               } catch (Exception var11) {
               }
            }
         }
      } catch (Throwable var12) {
      }

      if (var4 == 0) {
         var1.add("（无法读取 Pal 色板）").left();
      }

      var1.row();
      var1.add("所有颜色（RGB 调色）:").left().padTop(10.0F);
      var1.row();
      Color var13 = new Color(1.0F, 1.0F, 1.0F, 1.0F);
      Image var14 = new Image();
      var14.setColor(var13);
      var1.add(var14).size(44.0F, 44.0F).padRight(10.0F);
      Table var15 = var1.table().get();
      Slider var16 = new Slider(0.0F, 255.0F, 1.0F, false);
      Slider var17 = new Slider(0.0F, 255.0F, 1.0F, false);
      Slider var18 = new Slider(0.0F, 255.0F, 1.0F, false);
      var16.setValue(255.0F);
      var17.setValue(255.0F);
      var18.setValue(255.0F);
      var16.changed(() -> {
         var13.r = var16.getValue() / 255.0F;
         var14.setColor(var13);
      });
      var17.changed(() -> {
         var13.g = var17.getValue() / 255.0F;
         var14.setColor(var13);
      });
      var18.changed(() -> {
         var13.b = var18.getValue() / 255.0F;
         var14.setColor(var13);
      });
      var15.add("R").padRight(4.0F);
      var15.add(var16).width(180.0F).padRight(10.0F);
      var15.row();
      var15.add("G").padRight(4.0F);
      var15.add(var17).width(180.0F).padRight(10.0F);
      var15.row();
      var15.add("B").padRight(4.0F);
      var15.add(var18).width(180.0F).padRight(10.0F);
      B.button(var15, "应用此颜色", "Apply", () -> {
         brushColor = var13.rgba8888();
         setTool(TOOL_BRUSH);
         var0.hide();
         updateBrushPreview();
         Vars.ui.showInfoToast("已选自定义颜色（切换到画笔模式绘制）", 1.5F);
      }, 130.0F, 44.0F).colspan(2).padTop(6.0F);
      var1.row();
      B.button(var1, "关闭", "Close", () -> var0.hide(), 100.0F, 44.0F).padTop(8.0F);
      var0.show();
   }

   private static void composeAndSave() {
      try {
         // 保存前自动应用待放置形状，保证「看到的预览」与写回的 PNG 一致。
         applyPendingShape();
         Path var0 = ModManager.projectRoot(mod).resolve("sprites");
         Files.createDirectories(var0);
         Pixmap var1 = new Pixmap(canvasW, canvasH);
         ArrayList<PaintUI.Layer> var2 = new ArrayList<>(layers);
         var2.sort((var0x, var1x) -> Integer.compare(var0x.level, var1x.level));

         for (PaintUI.Layer var4 : var2) {
            Pixmap var5 = loadPix(var4.tex);
            if (var5 != null) {
               var5 = layerTransform(var4, var5);
               int var6 = Math.max(0, Math.min(canvasW - var5.getWidth(), (int)var4.x));
               int var7 = Math.max(0, Math.min(canvasH - var5.getHeight(), (int)var4.y));
               mergeLayer(var1, var5, var6, var7);
               var5.dispose();
            }
         }

         if (recolorOverlay != null) {
            mergeLayer(var1, recolorOverlay, 0, 0);
         }

         mergeLayer(var1, brushLayer, 0, 0);
         String var9 = paintBase();
         Path var10 = findSpriteFile(var9);
         String var12;
         if (var10 != null) {
            var12 = "sprites/" + var0.relativize(var10).toString().replace('\\', '/');
         } else {
            // 11/14：新建贴图必须落在本会话的子目录里（地板族 = blocks/environment）。
            // 原来直接写 sprites/<名字>.png，那是 main 图集页：FloorRenderer 会改画 env-error，
            // 打包也不会当成 environment 页副本，等于「保存到看不见的地方」。
            Path var25 = var0;
            if (saveSubDir != null && !saveSubDir.isEmpty()) {
               var25 = var0.resolve(saveSubDir);
               Files.createDirectories(var25);
            }
            var10 = var25.resolve(var9 + ".png");
            var12 = "sprites/" + var0.relativize(var10).toString().replace('\\', '/');
         }

         PixmapIO.writePng(new Fi(var10.toFile()), var1);
         var1.dispose();
         // 11/29：删除「已保存贴图 → ...」弹窗提示（该提示不在保存当刻出现，会在离开编辑页后成批弹出，太别扭）。
         // png 已写盘成功，这里只做收尾：刷新下游界面并关闭画布。
         Runnable var19 = onSaved;
         String var20 = null;
         try {
            applyRecolorToOrig(var10);
         } catch (Throwable var21) {
            var20 = "调色同步失败: " + var21;
         }
         try {
            layers.clear();
            layers.add(new PaintUI.Layer(var9));
            saveLayers();
         } catch (Throwable var22) {
            var20 = "图层状态保存失败: " + var22;
         }
         try {
            if (var19 != null) {
               var19.run();
            }
            dialog.hide();
         } catch (Throwable var23) {
            try {
               dialog.hide();
            } catch (Throwable var24) {
            }
         }
      } catch (Exception var8) {
         Vars.ui.showInfo("合成失败: " + var8);
      }
   }

   /** 整体调色同步 .orig：武器贴图等"png+orig 双文件"体系以 .orig 为内容源
    *  （中央预览优先 .orig、Apply/重烘焙基于 .orig），调色必须同时写入 .orig 才有持久意义。 */
   private static void applyRecolorToOrig(Path var0) {
      try {
         if (recolorCount <= 0) {
            return;
         }
         Path var1 = Paths.get(var0.toString() + ".orig");
         if (!Files.exists(var1)) {
            return;
         }
         boolean var2 = false;
         for (int var3 = 0; var3 < recolorCount; var3++) {
            if (recolorNew[var3] != recolorOld[var3]) {
               var2 = true;
               break;
            }
         }
         if (!var2) {
            return;
         }
         Pixmap var4 = new Pixmap(var1.toString());
         boolean var5 = false;
         for (int var6 = 0; var6 < var4.getHeight(); var6++) {
            for (int var7 = 0; var7 < var4.getWidth(); var7++) {
               int var8 = var4.getRaw(var7, var6);
               int var9 = var8;
               for (int var10 = 0; var10 < recolorCount; var10++) {
                  if (recolorNew[var10] != recolorOld[var10] && var8 == recolorOld[var10]) {
                     var9 = recolorNew[var10];
                     break;
                  }
               }
               if (var9 != var8) {
                  var4.setRaw(var7, var6, var9);
                  var5 = true;
               }
            }
         }
         if (var5) {
            PixmapIO.writePng(new Fi(var1.toFile()), var4);
         }
         var4.dispose();
      } catch (Throwable var11) {
         appendPaintLog("applyRecolorToOrig 异常 " + var0 + " :: " + var11);
      }
   }

   private static Pixmap loadPix(String var0) {
      try {
         Path var1 = findSpriteFile(var0);
         if (var1 != null) {
            Pixmap var2 = new Pixmap(new Fi(var1.toFile()));
            if (var2.getWidth() > 0 && var2.getHeight() > 0) {
               return var2;
            } else {
               var2.dispose();
               return null;
            }
         } else {
            return vanillaPixmap(var0);
         }
      } catch (Exception var3) {
         appendPaintLog("loadPix 异常 name=" + var0 + " :: " + var3);
         return null;
      }
   }

   private static Map<String, Object[]> vanillaRegs() {
      try {
         if (vanillaRegs == null) {
            Fi var0 = new Fi("sprites/sprites.aatls", FileType.internal);
            if (!var0.exists()) {
               return null;
            }

            TextureAtlasData var1 = new TextureAtlasData(var0, var0.parent(), false);
            HashMap<String, Object[]> var2 = new HashMap<>();
            Field var3 = TextureAtlasData.class.getDeclaredField("regions");
            var3.setAccessible(true);
            Object var4 = var3.get(var1);
            Field var5 = var4.getClass().getField("size");
            Method var6 = var4.getClass().getMethod("get", int.class);
            int var7 = var5.getInt(var4);

            for (int var8 = 0; var8 < var7; var8++) {
               Object var9 = var6.invoke(var4, var8);
               String var10 = (String)var9.getClass().getField("name").get(var9);
               Object var11 = var9.getClass().getField("page").get(var9);
               if (var11 != null) {
                  Fi var12 = (Fi)var11.getClass().getField("textureFile").get(var11);
                  if (var12 != null && !var2.containsKey(var10)) {
                     var2.put(
                        var10,
                        new Object[]{
                           var12,
                           var9.getClass().getField("left").getInt(var9),
                           var9.getClass().getField("top").getInt(var9),
                           var9.getClass().getField("width").getInt(var9),
                           var9.getClass().getField("height").getInt(var9)
                        }
                     );
                  }
               }
            }

            for (String var16 : new ArrayList<String>(var2.keySet())) {
               if (var16.endsWith("0") && !var2.containsKey(var16.substring(0, var16.length() - 1))) {
                  var2.put(var16.substring(0, var16.length() - 1), (Object[])var2.get(var16));
               }
            }

            vanillaRegs = var2;
         }

         return vanillaRegs;
      } catch (Exception var13) {
         return null;
      }
   }

   static Pixmap vanillaPixmap(String var0) {
      try {
         Pixmap var1 = vanillaSrc.get(var0);
         if (var1 == null) {
            if (vanillaSrc.containsKey(var0)) {
               return null;
            }

            if (vanillaSrc.size() > 128) {
               vanillaSrc.clear();
            }

            var1 = extractVanilla(var0);
            vanillaSrc.put(var0, var1);
            if (var1 == null) {
               return null;
            }
         }

         Pixmap var2 = new Pixmap(var1.getWidth(), var1.getHeight());

         for (int var3 = 0; var3 < var1.getHeight(); var3++) {
            for (int var4 = 0; var4 < var1.getWidth(); var4++) {
               var2.set(var4, var3, var1.get(var4, var3));
            }
         }

         return var2;
      } catch (Exception var5) {
         return null;
      }
   }

   private static Pixmap extractVanilla(String var0) {
      try {
         Map var1 = vanillaRegs();
         if (var1 == null) {
            appendPaintLog("[ex] " + var0 + " -> regs==null");
            return null;
         } else {
            Object[] var2 = (Object[])var1.get(var0);
            appendPaintLog("[ex] " + var0 + " regs.size=" + var1.size() + " found=" + (var2 != null) + " hasDuo=" + var1.containsKey("duo"));
            if (var2 == null) {
               return null;
            } else {
               Fi var3 = (Fi)var2[0];
               int var4 = (Integer)var2[1];
               int var5 = (Integer)var2[2];
               int var6 = (Integer)var2[3];
               int var7 = (Integer)var2[4];
               String var8 = var3.path();
               Pixmap var9 = vanillaPages.get(var8);
               if (var9 == null) {
                  var9 = new Pixmap(var3);
                  if (var9.getWidth() <= 0 || var9.getHeight() <= 0) {
                     return null;
                  }

                  vanillaPages.put(var8, var9);
                  if (vanillaPages.size() > 16) {
                     vanillaPages.clear();
                  }
               }

               if (var6 > 0 && var7 > 0 && var6 <= 512 && var7 <= 512) {
                  int var10 = var9.getHeight();
                  Pixmap var11 = new Pixmap(var6, var7);

                  for (int var12 = 0; var12 < var7; var12++) {
                     int var13 = var5 + var12;
                     if (var13 >= 0 && var13 < var10) {
                        for (int var14 = 0; var14 < var6; var14++) {
                           var11.set(var14, var12, var9.get(var4 + var14, var13));
                        }
                     }
                  }

                  return var11;
               } else {
                  return null;
               }
            }
         }
      } catch (Exception var15) {
         return null;
      }
   }

   private static void appendPaintLog(String var0) {
   }

   private static Path findSpriteFile(String var0) {
      try {
         Path var1 = ModManager.projectRoot(mod).resolve("sprites");
         if (!Files.isDirectory(var1)) {
            appendPaintLog("findSpriteFile: sprites 不是目录 " + var1);
            return null;
         } else {
            try {
               String var2 = null;
               if (jsonFile != null && jsonFile.getParent() != null) {
                  var2 = jsonFile.getParent().getFileName().toString();
               } else if (saveSubDir != null && !saveSubDir.isEmpty()) {
                  var2 = saveSubDir;
               }

               boolean envPage = var2 != null && var2.replace('\\', '/').contains("environment");
               if (var2 != null && !var2.isEmpty()) {
                  Path var3 = var1.resolve(var2).resolve(var0 + ".png");
                  if (Files.isRegularFile(var3)) {
                     return var3;
                  }
               }

               // 11/14：地板族（子目录带 environment）的目标只认 environment 图集页。
               // 打包时只有这一页的副本会被保留（ModMaker.packSkipDuplicate 丢弃别处同名文件），
               // 所以这里找不到就直接返回 null，交给 composeAndSave 在 saveSubDir 里新建；
               // 绝不能继续走根目录 / Files.walk —— 那会命中 sprites/blocks/<名字>.png 的旧稿，
               // 写进去的编辑既不会显示（预览读 environment 页）也不会进 jar（打包去重丢弃）。
               if (envPage) {
                  return null;
               }
            } catch (Exception var9) {
            }

            Path var12 = var1.resolve(var0 + ".png");
            if (Files.isRegularFile(var12)) {
               return var12;
            } else {
               try (Stream var13 = Files.walk(var1)) {
                  Iterator var4 = var13.iterator();

                  while (var4.hasNext()) {
                     Path var5 = (Path)var4.next();
                     String var6 = var5.getFileName().toString().replaceFirst("(?i)\\.[^.]+$", "");
                     if (var6.equals(var0)) {
                        return var5;
                     }
                  }

                  appendPaintLog("findSpriteFile: 未匹配 name=" + var0 + " 遍历目录=" + var1);
                  return null;
               }
            }
         }
      } catch (Exception var11) {
         appendPaintLog("findSpriteFile 异常 name=" + var0 + " :: " + var11);
         return null;
      }
   }

   private static void confirmExit() {
      BaseDialog var0 = new BaseDialog("是否保存？");
      var0.cont.add("返回前是否生成合成贴图并保存？").pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "保存合成并返回", "Compose & Back", () -> {
         var0.hide();
         composeAndSave();
      }, 180.0F, 48.0F).pad(8.0F);
      B.button(var0.cont, "不保存返回", "Discard", () -> {
         var0.hide();
         dialog.hide();
      }, 150.0F, 48.0F).pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "取消", "Cancel", () -> var0.hide(), 100.0F, 48.0F).pad(8.0F);
      var0.show();
   }

   static class Layer {
      String tex;
      float x;
      float y;
      int level;
      float sx = 1.0F;
      float sy = 1.0F;
      float rot = 0.0F;

      Layer(String var1) {
         this.tex = var1;
         this.x = 0.0F;
         this.y = 0.0F;
         this.level = 1;
      }
   }
}
