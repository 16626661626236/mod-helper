package newtest;

import arc.Core;
import arc.files.Fi;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.math.Interp;
import arc.util.Tmp;
import arc.math.geom.Vec2;
import arc.util.Timer;
import mindustry.type.Item;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;
import arc.scene.actions.Actions;
import arc.scene.event.ClickListener;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.style.BaseDrawable;
import arc.scene.style.Drawable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.CheckBox;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.Slider;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.ScrollPane.ScrollPaneStyle;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.TextButton.TextButtonStyle;
import arc.scene.ui.layout.Cell;
import arc.scene.ui.layout.Table;
import arc.scene.ui.layout.WidgetGroup;
import arc.util.Scaling;
import arc.struct.Seq;
import arc.util.Align;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;

public class ContentPreviewUI {
   private static Path file;
   private static ModState mod;
   private static String folderName;
   private static JsonValue root;
   private static String baselineJson = "";
   private static BaseDialog dialog;
   private static Runnable onSaved;
   private static ScrollPane scroller;
   private static float[] ed;
   private static JsonValue e0;
   private static boolean hasFlying;
   // 11/6 复检：11/2 删除「炮塔四部件画布 / 选中部件状态」后遗留的一组孤立静态字段、
   // 高亮辅助方法与底座行「选中」按钮已清除。那组状态没有任何读者：画布现在只注册主体贴图
   // 一个部件键，按钮却按底座键去查高亮目标，永远取不到；状态标签从未被赋值，恒为 null。
   // 注意：炮管镜像属于 TurretBarrel / DrawTurretBarrel 运行时链，是完整在用功能，本次未动。
   static List<TextField[]> turretConsRows = new ArrayList<>();
   static List<TextField[]> turretLiqRows = new ArrayList<>();
   static List<TextField[]> turretBoostRows = new ArrayList<>();
   static TextField turretPowerTf;
   /** 基本消耗(items/power/liquids)编辑器是否在本界面显示；隐藏时 boost 同步不碰这三项，保留已有数据 */
   static boolean turretConsBasicEditable = false;
   // === 顶层交互画布（仿单位武器编辑器：箭头=移动 x/y、黄矩形=缩放 sx/sy、1/4 圆弧=旋转 rot）===
   // 选中层用 JsonValue 引用而非下标：lyrData 只装"找到贴图文件"的层，缺文件层被跳过，下标会错位。
   static JsonValue selLyr = null;              // 当前选中合成层（null=未选中）；点"选中"toggle，再点取消
   /** 当前展开「武器参数」的分贴图层名（空=全部收起）。按【名字】而非 JsonValue 引用保存：
    *  refreshAndReopen 会重解析 root，引用会失效；层名在保存/重读后稳定。11/7 新增。 */
   static String weaponOpenLayer = "";
   /** 互斥态：当前【没有任何开火点被选中】（区别于 "" 的「未指定 → 回落第一门」）。
    *  选中合成层时置此值，保证任意时刻「层选中」与「开火点选中」最多只有一个。 */
   static final String FIRE_NONE = "\u0000__fire_none__";
   /** 11/7 全参数独立：每门武器除「消耗/射出/射击模式」外的高级参数默认收起，按层名记录展开态。 */
   static java.util.Set<String> weaponMoreOpen = new java.util.HashSet<>();
   static Table prevBox;                        // 顶部合成预览容器（原地刷新，不重建 dialog）
   /** 11/8：单位制造厂/重构机的「单位移出方向」箭头是否画在总预览上（用户要求有隐藏按钮）。 */
   static boolean factoryArrowVisible = true;
   static Table lyrBox;                         // 多贴图参数区容器（原地刷新，保留滚动位置）
   static Table baseRowBox;                     // 炮塔底座行容器（原地刷新，避免整页 reopen 导致位置重置）
   /** 最近一次 renderTexLayers 真正画出的层行数；用于「+」后自检重建是否生效，避免点击事件里 clear 中断导致静默不刷新 */
   static int lyrRenderedRows = 0;
   static List<Image> lyrImgs = new ArrayList<>();  // 层图引用，拖动后实时重定位
   static List<JsonValue> lyrData = new ArrayList<>();  // 层 JsonValue，与 lyrImgs 一一对应
   static List<float[]> lyrBaseSize = new ArrayList<>();  // 每层 png 原始像素尺寸 [pngW,pngH]，实时缩放用
   /** 11/8：每层对应的 Y 轴镜像副本 Image（勾选「镜像 Mirror」才有）。
    *  用 JsonValue 引用做键而非下标：drawTexLayerGroup 按 band 分多次调用，镜像副本的 mirrorLayer
    *  可能落在与源层不同的 band，用平行列表会错位；键引用天然对齐 selLyr。
    *  拖拽 / 输入框 / 缩放 / 旋转改源层参数时由 syncLayerMirror 实时重定位 ⇒ x 反向移动。 */
   static java.util.Map<JsonValue, Image> lyrMirrorImgs = new java.util.IdentityHashMap<>();
   public static float lyrDisp = 1.0F;                // 层预览缩放系数（px / 世界单位）
   /** 引擎画布的视口等比缩放：内容（含半径圆、灯贴图、手柄）超出 320×320 时才 <1，
    *  只影响预览观感与"屏幕像素→世界单位"的换算，不改任何数值、也不拦拖动。 */
   static float engFit = 1.0F;
   static arc.scene.ui.layout.WidgetGroup lyrGrp;
   static Table prevPvBox;                      // 主预览画布所在表格：单位页的碰撞/引擎控件直接接在它下面
   static float[] engEditTrail = new float[]{10.0F};   // 尾焰长度 trailLength 的编辑值
   static Label lyrSelLbl;
   /** 11/8 开火点：与单位武器 AmmoEditorUI 的 fireCross / fireCrossM 同款——黄色「×」十字，
    *  源侧一个、勾选层镜像时镜像侧一个（X 取反）。画布每次重建重新 addChild，拖拽/输入框/箭头
    *  改 fireX/fireY 后由 syncFirePoints 原地重定位，不重建画布。 */
   static Label fireCrossSrc, fireCrossMir;
   /** 11/8（用户「开火点只能显示第一个武器」）：其它已启用武器的开火点，画布上以灰色「×」同时显示，
    *  点/拖任一个即把它切成当前武器（变回黄色）。列表与 canvas 同生命周期，每次重建清空重填。 */
   static final java.util.List<Label> fireCrossOthers = new java.util.ArrayList<>();
   static final java.util.List<String> fireCrossOtherKeys = new java.util.ArrayList<>();
   /** 「显示开火点 Fire Point」开关状态（跨 refreshLayers 保留）。 */
   static boolean showFirePoint = true;
   /** 画布四箭头当前操作目标：0=移动选中层（原行为），1=移动开火点（单位武器 PvState.target 同款）。 */
   /** 箭头当前移动目标：0=选中层，1=开火点，-1=空闲（11/8：两个目标按钮都可取消选中）。
    *  全局唯一 ⇒ 任一块里选中一个目标，其它块的同名按钮自动取消（跨分贴图互斥）。 */
   static int lyrMoveTarget = 0;
   // 选中层在 lyrData 中的当前下标（引用查找，缺文件/已删除层返回 -1=未选中）
   static int selIdx() { return selLyr == null ? -1 : lyrData.indexOf(selLyr); }
   static arc.scene.Element hScaleX, hScaleY, hRot;        // 三个手柄（黄矩形×2、圆弧×1）
   static TextButton[] lyrArrowBtns;                      // 周围四个箭头按钮（显隐开关用）
   static boolean handlesVisible = true;                  // 箭头+手柄是否显示（toggle 切换）
   // 11/4：手柄是否跟随选中层（默认 false=固定在画布，不随层的 x/y/sx/sy/rot 漂移）
   static boolean handleFollow = false;
   static float hRotCx, hRotCy;             // 旋转手柄中心（层中心），拖弧时算角度用
   static TextureRegion lyrArcTex;             // 1/4 圆弧线贴图（程序化生成一次）

   // === 11/4 弹丸类弹药：多贴图编辑 + 可缩放碰撞箱 ===
   /** 有真实 sprite 贴图的弹丸类弹药白名单，与 renderBulletVisual 的贴图行判定(var6)完全一致。
    *  其余弹药（激光/持续射线/液体/闪电/火焰…）由游戏程序绘制，导入贴图无意义，不提供多贴图。 */
   private static final String[] BALL_BULLET_TYPES = {
      "BasicBulletType", "LaserBoltBulletType", "ArtilleryBulletType", "FlakBulletType",
      "BombBulletType", "MissileBulletType", "newtest.TorpedoBulletType", "InterceptorBulletType", "MassDriverBolt", "SapBulletType"
   };
   static boolean isBallBulletType(String t) {
      if (t == null || t.isEmpty()) t = "BasicBulletType";
      for (String s : BALL_BULLET_TYPES) { if (s.equals(t)) return true; }
      return false;
   }
   /** 自定义弹药类型别名：与原版类型共用同一套编辑器参数行与预览绘制逻辑。
    *  ColoredRailBulletType = 菱形可换色且不重叠的瞬时光束。 */
   static boolean isRailType(String t) {
      return t != null && (t.equals("RailBulletType") || t.equals("newtest.ColoredRailBulletType"));
   }
   /** 原版 FireBulletType（环境火球类）：draw() 就是一个 Fill.circle 三色渐变圆。 */
   static boolean isFlameType(String t) {
      return t != null && t.equals("FireBulletType");
   }
   /** 火焰射线（射线类，不是弹丸）：newtest.FlameRayBulletType = ContinuousBulletType「空子弹」
    *  + 密度/三色可调的小圆粒子群特效。length 既是空子弹判伤距离，也是粒子群喷射长度。 */
   static boolean isFlameRayType(String t) {
      return t != null && t.equals("newtest.FlameRayBulletType");
   }
   /** 菱形光束「预览动效」开关：默认关，关闭时静态绘制真正游玩时的画面。
    *  Core.settings 做持久化；另留内存标志，headless / settings 未初始化时也能正常开关。 */
   static boolean railPreviewAnimFlag = false;
   static boolean railPreviewAnimLoaded = false;
   static boolean railPreviewAnim() {
      if (!railPreviewAnimLoaded) {
         railPreviewAnimLoaded = true;
         try {
            if (Core.settings != null) railPreviewAnimFlag = Core.settings.getBool("166test.railPreviewAnim", false);
         } catch (Throwable ignored) {
         }
      }
      return railPreviewAnimFlag;
   }
   static void setRailPreviewAnim(boolean on) {
      railPreviewAnimFlag = on;
      railPreviewAnimLoaded = true;
      try {
         if (Core.settings != null) Core.settings.put("166test.railPreviewAnim", on);
      } catch (Throwable ignored) {
      }
   }
   /** 当前打开的 json 是否为「可导入贴图」的弹丸类弹药 */
   static boolean isBallBullet() {
      return folderName != null && folderName.contains("弹药")
         && isBallBulletType(root == null ? "" : root.getString("type", "BasicBulletType"));
   }

   /** 当前是否为「半径=hitSize」的碰撞箱类：弹丸与单位（方块用 size×8 边长，所以必须分开）。 */
   static boolean isRadiusColl() {
      return isBallBullet() || isUnitContent();
   }
   /** 颜色解析：空串/非法值回退默认色（原版 engineColor/trailColor 为 null 时用队伍色）。 */
   static Color colorOr(String var0, Color var1) {
      if (var0 == null || var0.trim().isEmpty()) return var1;
      try {
         return Color.valueOf(var0.trim());
      } catch (Throwable var2) {
         return var1;
      }
   }
   /** 单位内容页（folderName 含 unit） */
   static boolean isUnitContent() {
      return folderName != null && folderName.contains("unit");
   }

   /** 游戏原版初始弹药贴图名。javap 实证：BasicBulletType(float,float) 调用三参构造并传入 "bullet"，
    *  load() 用 Core.atlas.find("bullet") 取前景、"bullet-back" 取后景。 */
   private static final String DEFAULT_BULLET_SPRITE = "bullet";
   /** draw() 实证的着色：Pal.bulletYellowBack=f9c27a 画后景，Pal.bulletYellow=fff8e8 画前景。
    *  atlas 里两张都是白色菱形遮罩，颜色由 draw 决定，所以这里按同一顺序染色合成，
    *  得到「最初陆地单位尖刀(Dagger)射出的那颗子弹」的真实外观。 */
   private static final int INITIAL_BULLET_BACK = 0xf9c27aff;
   private static final int INITIAL_BULLET_FRONT = 0xfff8e8ff;

   /** 合成「初始弹药贴图」：后景(bullet-back 遮罩)染色为 back，前景(bullet 遮罩)染色为 front。
    *  atlas 里两张都是白色菱形遮罩，颜色由 draw() 决定，故按此顺序染色合成。 */
   private static Pixmap synthBullet(int back, int front) {
      Pixmap backM = null, frontM = null;
      try { backM = PaintUI.vanillaPixmap("bullet-back"); } catch (Throwable ignored) {}
      try { frontM = PaintUI.vanillaPixmap("bullet"); } catch (Throwable ignored) {}
      int W = frontM != null ? frontM.getWidth() : (backM != null ? backM.getWidth() : 52);
      int H = frontM != null ? frontM.getHeight() : (backM != null ? backM.getHeight() : 52);
      if (W <= 0 || H <= 0) { W = 52; H = 52; }
      Pixmap out = new Pixmap(W, H);
      out.fill(0);   // new Pixmap 内存未清零，必须先填透明，否则透明区出现随机杂色
      boolean drew = false;
      if (backM != null) {
         int bw = backM.getWidth(), bh = backM.getHeight();
         int ox = (W - bw) / 2, oy = (H - bh) / 2;
         for (int y = 0; y < bh; y++) for (int x = 0; x < bw; x++) {
            int a = backM.getRaw(x, y) & 0xff;
            int tx = ox + x, ty = oy + y;
            if (a != 0 && tx >= 0 && ty >= 0 && tx < W && ty < H) {
               out.setRaw(tx, ty, (back & 0xffffff00) | a);
               drew = true;
            }
         }
         backM.dispose();
      }
      if (frontM != null) {
         int fw = frontM.getWidth(), fh = frontM.getHeight();
         int ox = (W - fw) / 2, oy = (H - fh) / 2;
         for (int y = 0; y < fh; y++) for (int x = 0; x < fw; x++) {
            int a = frontM.getRaw(x, y) & 0xff;
            int tx = ox + x, ty = oy + y;
            if (a != 0 && tx >= 0 && ty >= 0 && tx < W && ty < H) {
               out.setRaw(tx, ty, (front & 0xffffff00) | a);
               drew = true;
            }
         }
         frontM.dispose();
      }
      if (!drew) {
         // 兜底：程序化菱形（与原版 bullet 遮罩同形：上下尖、左右窄）
         float cx = (W - 1) / 2.0F, cy = (H - 1) / 2.0F;
         float rx = W * 0.34F, ry = H * 0.46F;
         for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            float d = Math.abs((x - cx) / rx) + Math.abs((y - cy) / ry);
            if (d <= 1.0F) {
               out.setRaw(x, y, d <= 0.78F ? front : back);
            }
         }
      }
      return out;
   }

   /** 默认初始弹药贴图（尖刀子弹原色 f9c27a / fff8e8）；用于新建/迁移时落地到磁盘。 */
   public static Pixmap initialBulletPixmap() {
      return synthBullet(INITIAL_BULLET_BACK, INITIAL_BULLET_FRONT);
   }

   /** 解析颜色字符串为 RGBA 整数；空或非法（非十六进制）时回退 def。 */
   private static int parseBulletCol(String s, int def) {
      if (s == null) return def;
      s = s.trim();
      if (s.isEmpty()) return def;
      if (s.startsWith("#")) s = s.substring(1);
      if (!s.matches("[0-9a-fA-F]{1,8}")) return def;   // 非法十六进制 → 回退默认着色
      try {
         Color c = Color.valueOf(s);
         return Color.rgba8888(c.r, c.g, c.b, c.a);
      } catch (Throwable ignored) {
         return def;
      }
   }

   /** 弹丸类主预览贴图：按当前 root 的 frontColor/backColor 着色（缺省回退尖刀原色）。
    *  每次颜色改动后调用 refreshBulletColorPreview() 重绘主预览。 */
   public static Pixmap bulletColorPreviewPixmap() {
      return synthBullet(
         parseBulletCol(root == null ? "" : root.getString("backColor", ""), INITIAL_BULLET_BACK),
         parseBulletCol(root == null ? "" : root.getString("frontColor", ""), INITIAL_BULLET_FRONT));
   }

   /** 判断 png 是否是 ContentUI.genPlaceholderTex 生成的 32×32 白框空占位图。
    *  用户导入/绘制过的真实贴图不会被误判：占位图只有一圈边框、中心大面积全透明。 */
   private static boolean isBlankPlaceholder(Path p) {
      try {
         if (p == null || !Files.isRegularFile(p)) return false;
         Pixmap pm = new Pixmap(new Fi(p.toFile()));
         boolean blank = pm.getWidth() == 32 && pm.getHeight() == 32;
         if (blank) {
            int opaque = 0;
            for (int y = 0; y < 32 && blank; y++) for (int x = 0; x < 32; x++) {
               if ((pm.getRaw(x, y) & 0xff) != 0) {
                  opaque++;
                  if (x >= 4 && x < 28 && y >= 4 && y < 28) { blank = false; break; }
               }
            }
            if (opaque == 0) blank = false;   // 全透明不是占位图，别动用户资产
         }
         pm.dispose();
         return blank;
      } catch (Throwable ignored) { return false; }
   }

   /** 新建弹丸类弹药时生成主体贴图：写真正的初始弹药贴图，而不是 32×32 白框空图。
    *  已存在的真实贴图一律不覆盖。返回是否写入成功。 */
   public static boolean writeInitialBulletSprite(ModState mod, String name) {
      if (name == null || name.isEmpty()) return false;
      try {
         Path dir = ModManager.projectRoot(mod).resolve("sprites");
         Files.createDirectories(dir);
         Path target = dir.resolve(name + ".png");
         if (Files.isRegularFile(target) && !isBlankPlaceholder(target)) return true;  // 用户资产，保持不动
         Pixmap pm = initialBulletPixmap();
         try { PixmapIO.writePng(new Fi(target.toFile()), pm); } finally { pm.dispose(); }
         return true;
      } catch (Throwable ignored) { return false; }
   }

   /** 历史遗留：以前新建弹丸弹药会生成 32×32 白框空图当主体贴图。
    *  打开界面时只把这种「确认为工具自造的白框」替换成初始弹药贴图（先备份 .blankbak），
    *  用户导入或绘制过的真实贴图一律不动。 */
   /** 历史遗留：以前新建弹丸弹药会生成 32×32 白框空图当主体贴图。
    *  打开界面时只把这种「确认为工具自造的白框」替换成初始弹药贴图（先备份 .blankbak），
    *  用户导入或绘制过的真实贴图一律不动。
    *
    *  11/5 加固（修复 11/4 用户 BasicBulletType 丢图）：
    *  ① 文件缺失（只剩 .blankbak，写目标失败所致）时，手动拼出 sprites/<name>.png 路径重建，
    *     否则 findSpriteFile 返回 null、原实现直接 return、永远无法恢复；
    *  ② 先写临时文件 (.newtmp) 成功后再原子 move 到目标，写失败则删临时、原图/备份不受影响，
    *     杜绝"先备份再直接写目标、写失败只剩 .blankbak"的丢图路径。 */
   private static void migrateBlankBulletSprite() {
      try {
         if (!isBallBullet()) return;
         if (!root.getString("sprite", "").isEmpty()) return;   // 已显式指定贴图，不碰
         Path p = findSpriteFile(contentName());
         boolean isBlank = isBlankPlaceholder(p);
         boolean missing = (p == null || !Files.isRegularFile(p));
         if (!isBlank && !missing) return;   // 真实用户资产（非空白占位且存在），保持不动
         if (p == null) {
            // 文件缺失：补回初始弹药贴图。约定路径 = 项目 sprites/<内容名>.png（与 findSpriteIn 的 p2 候选一致）
            p = ModManager.projectRoot(mod).resolve("sprites").resolve(contentName() + ".png");
         }
         // 仅当旧图确实是空白占位且尚未备份时才备份
         if (isBlank) {
            Path bak = p.resolveSibling(p.getFileName() + ".blankbak");
            if (!Files.exists(bak)) {
               try { Files.copy(p, bak, StandardCopyOption.REPLACE_EXISTING); } catch (Throwable ignored) {}
            }
         }
         // 先写临时文件，成功后再原子替换目标；写失败则只丢临时文件，绝不伤原图/备份
         Pixmap pm = initialBulletPixmap();
         Path tmp = p.resolveSibling(p.getFileName() + ".newtmp");
         try {
            Files.createDirectories(p.getParent());
            PixmapIO.writePng(new Fi(tmp.toFile()), pm);
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);   // 原子替换
         } catch (Throwable t) {
            try { Files.deleteIfExists(tmp); } catch (Throwable ignored) {}
         } finally {
            pm.dispose();
         }
      } catch (Throwable ignored) {}
   }

   /** 弹丸类弹药当前真正生效的贴图（=「初始弹药贴图」，未导入自定义贴图时的默认图）。
    *  模板 json 不生成 sprite 字段，所以编辑器必须自己解析，否则主体贴图显示为空。优先级：
    *  ① json 显式填了 sprite → 用户自定义贴图；
    *  ② 项目 sprites 里存在与弹药同名的 png（新建时已落地为初始弹药贴图）→ 用它；
    *  ③ 都没有 → 回退游戏原版初始弹药贴图 "bullet"（Core.atlas.find 可直接显示）。
    *  仅用于显示/预览，不写回 json，避免把默认值塞进用户数据。 */
   private static String bulletDefaultSprite() {
      String sp = root == null ? "" : root.getString("sprite", "");
      if (!sp.isEmpty()) return sp;
      String cn = contentName();
      try {
         if (findSpriteFile(cn) != null) return cn;
      } catch (Throwable ignored) {}
      try {
         AtlasRegion ar = Core.atlas.find(DEFAULT_BULLET_SPRITE);
         if (ar != null && ar.found()) return DEFAULT_BULLET_SPRITE;
      } catch (Throwable ignored) {}
      return cn;
   }

   // 碰撞箱画布叠加层：方框 = 2×hitSize×预览系数；右下角黄框 = 拖动缩放手柄
   static Table collBoxActor;
   static arc.scene.Element collScaleHandle;
   static Label collLbl;
   static TextField collHitSizeFld;
   /** 碰撞框手柄拖动中：此时任何 refresh 都不许移动手柄，否则 touchFocus 丢失＝拖动中断（防断触） */
   static boolean collDragGuard;
   /** 方块/炮塔画布下方"格数"输入框（1-1000 整数），与拖拽双向同步。 */
   static TextField collBlockKField;
   static float collDisp = 1.0F;
   /** 方块拖动吸附步长（hitSize 单位=世界单位边长；8=整格）；弹丸为 0 不吸附。 */
   static float collSnap = 0.0F;
   /** 碰撞箱缩放矩形（黄框）独立显隐开关：true=显示（默认不隐藏）。
    *  与 handlesVisible（合成层箭头/手柄总开关）解耦，互不影响。 */
   static boolean collHandleVisible = true;

   // 11/5：弹丸类主预览着色：以 frontColor/backColor 合成实时预览贴图，颜色改动时刷新
   static Image bulletPreviewImg = null;
   static Texture bulletPreviewTex = null;
   /** 弹丸类弹药「贴图缩小处理」开关：导入贴图时是否缩放到子弹原生尺寸（默认 52px 长边）。
    *  true=缩放（默认保持原状：导入即缩到子弹大小）；false=保留原始像素尺寸。每次打开界面重置为 true。 */
   static boolean bulletShrinkOnImport = true;

   private static float[] engOffFld = new float[1];
   private static float[] edFld = new float[3];
   private static JsonValue enginesFld;
   private static float[] bodyOffFld;
   // 11/15：引擎/尾焰编辑的当前值（renderUnitCanvas 写入，保存时统一落盘 + 烘焙）
   private static final float[] engEditSize = new float[]{2.5F};
   // 不透明背景：弹窗全屏但默认半透明背景会让 ContentUI 背景文字透出重叠，改纯黑不透明
   private static arc.scene.style.Drawable opaqueBg;
   private static void ensureOpaqueBg() {
      if (opaqueBg == null) {
         // 11/14 修正：不再自建 Pixmap/Texture（自建纹理一旦失败 opaqueBg 就是 null，弹窗退回半透明底色，
         // 背后页面文字全部透上来 = 用户报的「文字重合」）。直接用引擎自带的纯黑 Drawable，无纹理创建、无失败分支。
         try {
            opaqueBg = mindustry.ui.Styles.black;
         } catch (Throwable e) {
         }
      }
   }

   public static void show(Path var0, ModState var1, String var2, Runnable var3) {
      try {
         file = var0;
         mod = var1;
         folderName = var2;
         onSaved = var3;
         engEditTrail[0] = 10.0F;
         engTrailColorHex = "";
         bodyOffFld = null;
         engOffFld[0] = 0.0F;
         resetDrillMiningState();   // 11/8：打开/切换内容时清零「播放挖掘动画」状态，避免定时器残留引用旧 actor
         boolean varKeep = reopenKeepRoot;
         reopenKeepRoot = false;
         if (!varKeep) {
            String var4 = Files.readString(file, StandardCharsets.UTF_8);
            root = new JsonReader().parse(var4);
            ContentJson.cleanNumTree(root);
         }
         // 11/7：旧炮塔打开时幂等补登记内建分贴图，老内容也能一眼看到
         // 底座 / 炮管 两条的层级，不必先新建一次炮塔。
         //  · 底座只在 -base.png 真实存在时登记：缺文件时引擎会回退 block-<size> 画底座，
         //    若凭空建一条找不到的 base 层并屏蔽引擎 base，底座就会消失 ⇒ 必须按文件判断。
         //  · 炮管一律登记以保证列表完整；缺 -top.png 时 writeAnimSpec 编出的层在
         //    AnimWall.parseSpec 里 findRegion 返回 null 会被跳过，不画空气 ⇒ 零回归。
         //  · 镜像已是炮管行上的开关，不再是独立一条行（11/7 深夜用户要求）。
         try {
            if (isTurretContent()) {
               String cn0 = contentName();
               Path sd0 = spriteOutDir();
               // 11/7 晚：把上一版工具生成的「暗铜单根左炮管」迁移成原版亮铜右炮管
               // （只精确命中工具默认图的像素签名才动，且先备份；用户画过的一律不碰）。
               migrateLegacyBarrelTex(ModManager.projectRoot(mod), folderName, cn0);
               // 11/7 深夜：把老内容里独立的「炮管·镜像」行合并进炮管行的 mirror 开关。
               migrateBuiltinMirrorLayer(root);
               ensureBuiltinTurretLayers(root, cn0,
                  Files.isRegularFile(sd0.resolve(cn0 + "-base.png")), true);
               // 11/29 炮塔图标统一：默认图标 = 原版 duo 整块图标（缺则补、旧自动合成图备份后替换），
               // 再把 json 的 fullOverride 指到这张图 —— 否则游戏内图标永远取 Mods 合成的
               // 「block-<size> 大底座 + 小炮身」，与编辑器里的 <name>-full.png 对不上。
               ensureTurretIcon(mod, cn0);
               if (ensureTurretIconOverride(root, mod.name, cn0)) {
                  // baselineJson 在下面才赋值，这里不立刻落盘的话改动不会被判定成「脏」→ 永不保存
                  Files.write(file, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
               }
            }
            // 11/8：钻头 4 部件并入「多贴图（合成层）」——先自愈补图，再幂等登记内建层
            // （rotator/top/rim/item），用户可像炮管一样自由编辑位置/缩放/旋转/层级/动画。
            if (isDrillContent()) {
               String cn1 = contentName();
               ensureDrillSprites();
               ensureBuiltinDrillLayers(root, cn1);
            }
            // 11/8：矿物打开即自愈——按 variants 补 <name>1/2/3（原版 ore-copper 透明矿脉图），
            // 旧模板用 copper-wall 生成的「整块墙图」图标也顺手换成变体 1（只动不透明那种）。
            if (isOreContent()) {
               int vv = Math.max(1, root.getInt("variants", 3));
               generateOreParts(ModManager.projectRoot(mod), spriteSubDir(), contentName(), "ore-copper1", vv);
            }
            // 11/12 经济系列：打开旧内容即自愈「引擎固定贴图槽位」（塑钢传送带 5 状态图 / 传送带桥 3 部件图）。
            // 只补缺、不覆盖用户画过的贴图；与 ContentUI.doGenerate 的新建路径共用同一个函数。
            try {
               String gtp = root.getString("type", "");
               String gsub = spriteSubDir();
               String gcn = contentName();
               ensureSpriteGroup(mod, gsub, gcn, gtp, root);
               // 11/12：默认贴图被纯白占位覆盖（边框丢失）时，按原版精确还原边框像素。
               repairVanillaWhiteOverlay(mod, gsub, gcn, gtp, root);
            } catch (Throwable ignored) {
            }
            // 11/13 环境类（自然地面 Floor / 自然地板 Prop / 自然石墙 StaticWall / 装饰巨石 StaticProp / 蒸汽口 SteamVent）：
            // 打开即自愈 <名字>1..N 变体 + <名字> 图标。引擎 Block.load 在 variants>0 时只认 <名字>1..N
            // （此时单张 <名字>.png 不参与绘制），而 <名字>.png 又承担 loadIcon→uiIcon，缺了会被
            // MapEditorDialog 的 isFound(uiIcon) 过滤，方块在地图编辑器列表里整块消失。
            // 矿物有专门的三变体生成、水面按颜色生成，均已在各自分支处理，这里不重复。
            try {
               String etp = root.getString("type", "");
               // 水面 json 的 type 也是 "floor"，必须先用 isWaterFloorContent() 排掉，否则会被当成普通地面，
               // 用原版石地贴图覆盖掉按颜色生成的水面瓦片。
               if (!isWaterFloorContent() && !isOreContent() && BlockSpriteGroups.isEnvVariantType(etp)) {
                  ensureEnvVariantTex(ModManager.projectRoot(mod), spriteSubDir(), contentName(), root);
               }
            } catch (Throwable ignored) {
            }
            // 11/12：质量驱动器 -base 并入「多贴图（合成层）」——ensureSpriteGroup 已自愈补出 -base.png，
            // 这里幂等登记内建底座层（用户在合成层列表里即可编辑它，参考炮塔底座）。
            if (isMassDriverContent()) {
               String cnM = contentName();
               Path sdM = spriteOutDir();
               ensureBuiltinMassDriverLayers(root, cnM, Files.isRegularFile(sdM.resolve(cnM + "-base.png")));
            }
            // 11/13 水导管：打开旧内容即①幂等补登记 10 条瓦片内建层（进「多贴图（合成层）」列表）、
            // ②把「还是旧平底默认图」的主体贴图自愈成合成图（原版普通运输导管外观，用户画过的不动）。
            if (isConduitContent()) {
               String cnC = contentName();
               ensureBuiltinConduitLayers(root, cnC);
               repairConduitMainTex(mod, spriteSubDir(), cnC);
            }
         } catch (Throwable ignored) {
         }
         // 11/25 经济系列（用户要求「照原版冷却液工厂」）：工厂类方块补「液态显示」。
         // 原版 cryofluid-mixer 的液体不在方块里画，而靠 drawer 里的 DrawLiquidTile 层：
         // 浓度 = 罐内存量 / liquidCapacity，空罐不画、越满越浓，水/冷却液各一层（水在下、冷却液在上，本体最后压边）。
         // 这里按 json 里的液体配方（consumes.liquids + outputLiquid(s)）重建这套层，打开旧内容即自愈；
         // 只写派生字段，不动配方数值，不碰非 crafter 系方块（导管/储液器自带液体绘制，叠加会画重）。
         // 11/26 用户要求「设定开关：是否显示液体」：开关状态存 moddata/display/<内容名>.json，关闭时把液体层摘掉。
         try {
            LiquidDisplayFix.ensure(root, LiquidDisplayFix.isEnabled(ModManager.projectRoot(mod), contentName()));
         } catch (Throwable ignored) {
         }
         baselineJson = root.toJson(OutputType.json);
         migrateBlankBulletSprite();   // 11/4：历史白框占位图 → 真正的初始弹药贴图（尖刀子弹）
         dialog = new BaseDialog("贴图音频动画 - " + file.getFileName());
         dialog.setFillParent(true);
         // 每次全新打开 dialog：重置容器与选中态（原地刷新 refreshLayers 不会走到这里）
         prevBox = null;
         lyrBox = null;
         selLyr = null;
         weaponOpenLayer = "";   // 11/7：每次全新打开界面，武器参数展开态回到"全部收起"
         weaponMoreOpen.clear();  // 11/7 全参数独立：每门武器高级参数同样回到收起
         topParamsOpen = false;  // 11/7：顶层共用参数默认折叠，避免页面超出屏幕
         // 11/4：碰撞箱叠加层每次开界面重建，先清旧引用避免指向已销毁画布
         collBoxActor = null;
         collScaleHandle = null;
         collLbl = null;
         collHitSizeFld = null;
         collBlockKField = null;
         // 场域画布叠加层（缩放手柄）同样每次打开界面重建
         fieldScaleHandle = null;
         fieldDragGuard = false;
         canvasFieldOverlay = null;
         unitFieldEditor = null;
         unitFieldSpecs = new Seq<>();
        // 11/4：缩放矩形按钮每次打开界面都回到"默认不隐藏"，不受上次会话残留状态影响
        collHandleVisible = true;
        // 11/5：弹丸主预览着色引用 + 贴图缩小开关，每次打开界面重置（缩小默认开=保持原状）
        bulletPreviewImg = null;
        bulletPreviewTex = null;
        bulletShrinkOnImport = true;
        factoryArrowVisible = true;   // 11/8：每次打开界面，移出方向箭头默认显示
        ensureOpaqueBg();
         if (opaqueBg != null) {
            dialog.setBackground(opaqueBg);
         }
         Table var5 = new Table();
         var5.defaults().pad(4.0F);
         ScrollPane var6 = new ScrollPane(var5);
         var6.setScrollingDisabled(false, false);
         var6.setFadeScrollBars(false);
         // 关边缘橡皮筋回弹（overscroll）；保留各 pad=之前回弹带出的空余区域不动
         var6.setOverscroll(false, false);
         scroller = var6;
         // 左上角：图标框选编辑（所有类别共用）。在预览图上拖一块矩形，
         // 框选像素保存为 sprites/<名字>-full.png —— 炮塔游戏内图标由 json 的 fullOverride 指到它。
         Table iconBar = new Table();
         try {
            IconCropUI.buildEntry(iconBar, ModManager.projectRoot(mod), contentName(),
               findSpriteFile(mainTexName()), ContentPreviewUI::refreshAndReopen,
               isTurretContent() ? TURRET_DEFAULT_ICON : null, ammoKindIconType());
         } catch (Throwable ignored) {
         }
         dialog.cont.add(iconBar).growX().left().pad(6.0F);
         dialog.cont.row();
         dialog.cont.add(var6).grow();
         dialog.cont.row();
         Table var7 = var5;
         // 11/10：传送带内容在下方动画编辑器里自带「帮助」，这里不再叠加通用帮助按钮，避免两个「帮助」重叠
         boolean varConv = false;
         try {
            varConv = AnimEditUI.canShow(file) && !AnimEditUI.isDrill(file);
         } catch (Throwable var1x) {
         }
         if (!varConv) {
            // 帮助按钮：界面各处长说明已收拢到一个弹窗，界面本体只留短分组标题
            B.button(var5, "帮助", "Help", ContentPreviewUI::showHelp, 90.0F, 34.0F);
            var5.row();
         }
         boolean var8 = folderName != null && folderName.contains("弹药");
         String var9 = root.getString("type", "");
         boolean var10 = var8
            && (
               isLaserColorsType(var9)
                  // 12/3 用户定性：瞬时光束（射线/Rail 家族，含波浪折线自绘）整根光束由程序按
                  // pointEffect 沿射线绘制，引擎根本不读任何主体贴图 ⇒ 空画布 + 「编辑主体贴图」
                  // + 「主体贴图（该文件应用的贴图…）」这一段全都无意义，按程序绘制类整段隐藏。
                  || isRailType(var9)
                  || var9.equals("LightningBulletType")
                  || var9.equals("LiquidBulletType")
                  || var9.equals("SpaceLiquidBulletType")
                  || isFlameType(var9)
                  || isFlameRayType(var9)
                  || var9.equals("PointLaserBulletType")
                  || var9.equals("newtest.CorePointLaserBulletType")
                  || var9.equals("ShrapnelBulletType")
                  || var9.equals("newtest.CoreShrapnelBulletType")
                  || var9.equals("SapBulletType")
                  || var9.equals("newtest.CoreSapBulletType")
            );
         // 液体/气体（type=liquid，气体 gas=true）：没有贴图，编辑界面只展示颜色、不渲染贴图/多贴图
         // 11/28 光照系列：液体换成 newtest.LumLiquid（多了 lightMul/lightChroma/lightStart/lightSpeed/lightAccel）后仍是"无贴图液体"，
         // 这里必须两种写法都认，否则光照版液体会掉进贴图预览分支（到处找 -full 贴图）。
         String varLiquidType = root.getString("type", "");
         boolean varLiquid = "liquid".equals(varLiquidType) || "newtest.LumLiquid".equals(varLiquidType);
         // 水面类方块（ShallowLiquid）：不需要贴图，只编辑颜色与波浪形态（cacheLayer）
         boolean varWaterFloor = isWaterFloorContent();
         int var11 = 1;
         if (!varConv) {
            if (varLiquid) {
               // 液体/气体：没有贴图，只展示与编辑颜色（color / lightColor），不渲染主体贴图与多贴图合成层
               renderLiquidColorSection(var5);
            } else if (varWaterFloor) {
               // 水面：没有贴图，只展示与编辑颜色与波浪形态（cacheLayer），不渲染主体贴图与多贴图合成层
               // 11/14：水面区单独装进 waveBox —— 选中形态后只重建这一块，颜色行数与默认色当场刷新（不用关面板重开）。
               Table waveBox = new Table();
               // 11/14：原来是 top().left() —— 整块贴着左边缘（而「帮助」「保存」都在中间），看着偏左。
               // 改成 top()（纵向靠上、横向居中）：arc Table 的 align 不含 left/right 位时按 (宽-内容宽)/2 居中
               // （Table.layout() 里 `else if((align & 8) == 0) x += (layoutWidth - tableWidth) / 2`）。
               waveBox.top();
               var5.add(waveBox).growX();
               var5.row();
               renderWaterFloorSection(waveBox);
            } else if (var10) {
               var5.add("此类弹药无贴图（画面由游戏程序绘制）:").center().expandX().padTop(4.0F).color(Color.lightGray);
            } else {
               // 总预览画布：位于中上方（主体贴图行之上），主体+各层合成（预览=游玩）
               prevBox = new Table();
               var5.add(prevBox).expandX();
               var5.row();
               renderTexLayerPreview(prevBox);
               // 矿物没有单张主体贴图（贴图池在下方「矿物变体」区）：连标题也不铺，页面只留控件，说明全在「帮助」
               if (!isOreContent()) {
                  var5.add("主体贴图（该文件应用的贴图，可更换/导入）:").center().expandX().padTop(4.0F);
               }
            }

            var5.row();
            if (varLiquid || varWaterFloor) {
               // 液体/气体、水面类无主体贴图，跳过主体贴图渲染
            } else if (var8) {
               var11 = renderBulletVisual(var5);
            } else {
               var11 = renderMainTex(var5);
            }

            if (!varLiquid && !varWaterFloor && var11 == 0) {
               var5.add("（无主体贴图字段）").center().expandX();
            }

            var5.row();
            // 11/12 经济系列：把引擎按文件名加载的固定贴图槽位单独列成可编辑行
            // （与 texLayers 合成层无关：这些是引擎原生部件，不参与烘焙/叠画）。
            try {
               if (!varLiquid && !varWaterFloor && !var8 && folderName != null && folderName.contains("block")) {
                  renderBlockSpriteGroup(var5, root.getString("type", ""), root);
               }
            } catch (Throwable ignored) {
            }
         }
         // 11/8：钻头「播放挖掘动画」按钮（仅钻头）——放在「主体贴图」与「多贴图（合成层）」总编辑之间，
         // 白边便于识别；点击=开始挖掘预览、再点=停止（toggle，与「选中」按钮同款手感）；开始/停止与真正游玩开采一致。
         if (isDrillContent()) {
            insertDrillPlayButton(var5);
         }
         // 炮塔：11/7 用户要求「底座贴图并入新建的分贴图」——已登记内建底座分贴图时，
         // 底座行由下方「多贴图（合成层）」列表统一渲染（与炮管/镜像/用户层按层级排序混排），
         // 这里不再重复画一条独立的「底座（固定）」行。
         // 仅当该炮塔还没有内建底座记录（例如老内容磁盘上没有 -base.png）时保留独立行，
         // 让用户还能用「示例·按占地 / 空白」生成底座贴图；生成后下次打开即自动并入列表。
         if (!varConv && folderName != null && folderName.contains("block")
            && root.getString("type", "").toLowerCase().contains("turret")
            && !hasBuiltin(root.get("texLayers"), AnimWall.BUILTIN_BASE)) {
            baseRowBox = new Table();
            var5.add(baseRowBox).expandX();
            var5.row();
            renderBaseRow(baseRowBox);
         }
         try {
            // 传送带动画编辑：内嵌于"贴图音频动画"界面（与图画编辑同级），非独立下级界面
            if (varConv) {
               // 单列竖排：内容从顶部开始排布，充分利用整屏竖直空间（不再垂直居中留大片空白）
               var5.top();
               AnimEditUI.renderConveyorBlock(mod, file, var5, dialog);
               // ③ 多贴图(合成层)+总预览+占地(size/碰撞箱)：合并为单列第 3 部分（与 ①动画编辑 ②条纹序列 同列居中）
               Table part3 = new Table();
               part3.defaults().pad(4.0F);
               prevBox = new Table();
               part3.add(prevBox).expandX();
               part3.row();
               renderTexLayerPreview(prevBox);
               part3.row();
               lyrBox = new Table();
               part3.add(lyrBox).expandX();
               part3.row();
               renderTexLayers(lyrBox);
               // ③ 独占一行（renderConveyorBlock 末尾已 parent.row()），撑开竖直空间并居中
               var5.add(part3).center().minHeight(300.0F).growX().padTop(16.0F).padBottom(20.0F);
               var5.row();
            }
         } catch (Throwable var1x2) {
         }
         try {
            // 多贴图（合成层）：方块/物品/弹丸类弹药可编辑多层贴图；天气/单位/程序绘制类弹药不提供
            // 11/4：弹丸类弹药有真实 sprite，多贴图有意义；其它类弹药由程序绘制，导入贴图无意义故仍排除
            // 液体/气体无贴图，多贴图编辑无意义，排除；传送带已在上方 part3 统一处理，这里跳过避免重复
            if (!varConv && !var10 && !varLiquid && !varWaterFloor && folderName != null && !folderName.contains("weather")
               && (!folderName.contains("弹药") || isBallBullet())
               && !folderName.contains("unit")) {
               lyrBox = new Table();
               var5.add(lyrBox).expandX();
               var5.row();
               renderTexLayers(lyrBox);
            }
            // 场域：加成方块（TripleBuffProjector）的「场」形状/半径/效果，放在本贴图音频编辑界面内
            try {
               if (!varConv && !var10 && !varLiquid && !varWaterFloor && folderName != null
                  && folderName.contains("block")
                  && root.getString("type", "").contains("TripleBuffProjector")) {
                  Table fieldBox = new Table();
                  fieldBox.left();
                  var5.add(fieldBox).growX();
                  var5.row();
                  renderFieldSection(fieldBox);
                  // 场域「消耗资源」区（固体/液体/气体/电力，用户 11/20 二改：取代原冷却/相位数值区）
                  renderFieldConsumeSection(fieldBox);
               }
            } catch (Throwable ignored) {
            }
         } catch (Throwable var1x3) {
         }
         boolean var12 = false;
         int var13 = 0;
         if (folderName != null && folderName.contains("block")) {
            try {
               String var14 = root.getString("type", "");
               if (var14.toLowerCase().contains("turret")) {
                  var13 = renderParts(var7);
               }
            } catch (Throwable var17) {
               var7.add("[red]炮塔部件渲染错误: " + var17 + "[]").left().color(Color.scarlet).padTop(4.0F);
               var7.row();
            }
         }

         int var19 = 0;
         if (folderName != null && folderName.contains("block")) {
            try {
               String var15 = root.getString("type", "").toLowerCase();
               if (var15.contains("drill")) {
                  var19 = renderDrillTex(var7);
               } else if (var15.contains("factory") || var15.contains("reconstructor")) {
                  // 单位工厂/重构机：贴图界面增加「新单位生成位置」指向，避免用户不知单位从哪出来
                  renderUnitFactorySpawnHint(var7);
               }
            } catch (Throwable var16) {
            }
         }

         int var21 = 0;
         if (folderName != null && folderName.contains("unit")) {
            var21 += renderLegs(var5);
            // 11/15 单位页统一 320 画布：主体贴图 + 碰撞箱拖框（方块技术）+ 飞行/陆空引擎尾焰
            var21 += renderUnitCanvas(var5);
            renderSounds(var5, new String[]{"deathSound", "wreckSound", "loopSound", "stepSound", "mineSound", "moveSound"});
         } else if (folderName != null && folderName.contains("block")) {
            // 碰撞箱输入框在画布下方（addCollisionBox），此处无需再调 renderCollision
            // 弹药贴图/击中效果/波浪编辑已移至参数页，此处不再展示（炮塔弹药按分贴图独立）
            renderSounds(var5, new String[]{"placeSound", "breakSound", "destroySound", "ambientSound", "configureSound"});
         } else if (folderName != null && folderName.contains("item")) {
            renderSounds(var5, new String[0]);
         } else if (folderName == null || !folderName.contains("status")) {
            if (folderName != null && folderName.contains("weather")) {
               // 11/27 引擎字段核对：Weather 的音效字段名是 sound（不是 ambientSound），
               // 音量是 soundVol/soundVolMin/soundVolOscMag/soundVolOscScl（参数页里编辑）。
               renderSounds(var5, new String[]{"sound"});
            } else if (folderName != null && folderName.contains("弹药")) {
               renderSoundsForce(var5, new String[]{"shootSound", "hitSound", "despawnSound"});
               renderSoundNums(var5);
            } else {
               var21 += renderAmmo(var5);
               renderSounds(var5, new String[]{"shootSound", "hitSound", "despawnSound", "healSound", "ambientSound"});
            }
         }

         if (var11 == 0 && var21 == 0 && !var12 && var13 == 0 && !hasAnySound()) {
            var5.add("（该内容无贴图/局部素材字段）").left().padTop(6.0F);
            var5.row();
         }

         B.button(dialog.cont, "保存", "Save", () -> save(), 100.0F, 48.0F).padTop(10.0F);
         // 传送带为竖排单列，底部按钮合并为一行，省下一行竖直空间给内容
         if (!varConv) {
            dialog.cont.row();
         }
         B.button(dialog.cont, "保存并返回", "Save & Back", () -> {
            save();
            dialog.hide();
            ContentUI.showDialog();   // 返回时重新显示被隐藏的内容库浏览器
         }, 155.0F, 48.0F).padTop(8.0F);
         B.button(dialog.cont, "← 返回", "Back", () -> confirmExit(), 95.0F, 48.0F).padTop(8.0F);
         // 11/10：打开本编辑器前先隐藏背后的内容库浏览器，消除两层对话框叠加
         ContentUI.hideDialog();
         dialog.show();
      } catch (Exception var18) {
         Vars.ui.showInfoToast("无法读取: " + var18, 2.0F);
      }
   }

   private static String mainTexBase() {
      if (folderName != null && folderName.contains("item")) {
         return root.getString("itemRegion", "");
      } else {
         return folderName != null && folderName.contains("status") ? root.getString("icon", "") : root.getString("region", "");
      }
   }

   private static int renderAnim(Table var0, String var1) {
      if (var1 != null && !var1.isEmpty()) {
         ArrayList<String> var2 = new ArrayList<>();

         try {
            Seq<AtlasRegion> var3 = Core.atlas.getRegions();
            if (var3 != null) {
               for (AtlasRegion var5 : var3) {
                  try {
                     if (var5.name != null && var5.name.startsWith(var1) && !var2.contains(var5.name)) {
                        var2.add(var5.name);
                     }
                  } catch (Exception var10) {
                  }
               }
            }
         } catch (Exception var13) {
         }

         try {
            Path var14 = ModManager.projectRoot(mod).resolve("sprites");
            if (Files.isDirectory(var14)) {
               try (Stream<Path> var16 = Files.walk(var14)) {
                  Iterator var18 = var16.iterator();

                  while (var18.hasNext()) {
                     Path var6 = (Path)var18.next();
                     String var7 = var6.getFileName().toString().toLowerCase();
                     if (var7.endsWith(".png") || var7.endsWith(".jpg") || var7.endsWith(".jpeg")) {
                        String var8 = var6.getFileName().toString().replaceFirst("(?i)\\.[^.]+$", "");
                        if (var8.startsWith(var1) && !var8.equals(var1) && !var2.contains(var8)) {
                           var2.add(var8);
                        }
                     }
                  }
               }
            }
         } catch (Exception var12) {
         }

         if (var2.size() <= 1) {
            return 0;
         } else {
            var0.add("动画帧预览（" + var1 + " 共 " + var2.size() + " 帧）:").left().padTop(8.0F);
            var0.row();
            Table var15 = var0.table().get();

            for (String var19 : var2) {
               addTex(var15, var19, 40.0F);
            }

            var0.row();
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static int renderMainTex(Table var0) {
      String[] var1;
      if (folderName != null && folderName.contains("item")) {
         var1 = new String[]{"itemRegion", "fullIcon", "icon"};
      } else if (folderName != null && folderName.contains("status")) {
         var1 = new String[]{"icon", "fullIcon"};
      } else {
         var1 = new String[]{"region", "fullIcon", "icon"};
      }

      // 11/8 用户：「铜矿贴图及变体，并入分贴图中，自然生成矿物时会随机挑选分贴图的其中一个生成矿物贴图。」
      // ⇒ 三张变体是矿物的【分贴图池】，行必须画在「多贴图（合成层）」那个位置（renderTexLayers 的矿物分支），
      //   主体贴图这一栏只留一句指引，不再重复铺三行（否则同一个东西在两处出现，用户会更迷惑）。
      if (isOreContent()) {
         // 11/18 用户要求：矿物页不铺任何说明（「说明」按钮已并入页面顶部「帮助」），主体贴图这一栏不再出现
         return 1;
      }

      int var2 = 0;

      for (String var6 : var1) {
         String var7 = root.getString(var6, "");
         if (!var7.isEmpty()) {
            Table var8 = new Table();
            addTexFresh(var8, var7, 64.0F);
            if (!var6.equals("region")) {
               var8.add(var6).left().width(110.0F).padRight(6.0F);
            }

            var8.add(var7).left().width(150.0F).padRight(6.0F);
            B.button(var8, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(mod, "", var1x -> importVanillaTex(root, var6, var1x)), 110.0F, 40.0F)
               .padRight(4.0F);
            B.button(var8, "导入", "Import", () -> importTexToField(root, var6), 80.0F, 40.0F).padRight(4.0F);
            // 11/6 修正：主体贴图行不再放「生成炮管」。主体 <name>.png 是用户资产，旧按钮把 duo
            // 直接写进这里会覆盖它（用户反馈「生成炮管存在错误」）。引擎的专用炮管层是 <name>-top.png：
            // javap 实证 DrawTurret.load() 按 -top 后缀找 top，DrawTurret.drawTurret() 先画 block.region
            // 再画 this.top（两者都随 drawrot 旋转）。生成入口已并入「多贴图（合成层）」行按钮组末尾、且仅炮塔显示。
            B.button(var8, "编辑", "Edit", () -> PaintUI.editSprite(var7, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 40.0F).padRight(4.0F);
            B.button(var8, "动画", "Anim", () -> AnimEditUI.showTexAnim(mod, file, var7, root, () -> {
                  save();
                  refreshAndReopen();
               }), 66.0F, 40.0F).padRight(4.0F);
            B.button(var8, "变换", "Transform", () -> SpriteTransformUI.show(mod, file, root, var7, () -> {
                  save();
                  refreshAndReopen();
               }), 80.0F, 40.0F);
            // 11/24 屏幕震荡开关：只挂第一行主体贴图，避免 region/fullIcon 多行重复生成同一个开关
            if (var2 == 0) {
               addShakeToggle(var8);
            }
            var0.add(var8).expandX().center();
            var0.row();
            var2++;
         }
      }

      if (var2 == 0) {
         String var9 = file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
         Table var10 = new Table();
         int var11 = addTexFresh(var10, var9, 64.0F);
         var10.add(var9).left().width(150.0F).padRight(6.0F);
         B.button(var10, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(mod, "", var0x -> importVanillaTex(root, "region", var0x)), 110.0F, 40.0F)
            .padRight(4.0F);
         B.button(var10, "导入", "Import", () -> importTexToField(root, "region"), 80.0F, 40.0F).padRight(4.0F);
         B.button(var10, "编辑", "Edit", () -> PaintUI.editSprite(var9, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 40.0F).padRight(4.0F);
         B.button(var10, "动画", "Anim", () -> AnimEditUI.showTexAnim(mod, file, var9, root, () -> {
               save();
               refreshAndReopen();
            }), 66.0F, 40.0F).padRight(4.0F);
         B.button(var10, "变换", "Transform", () -> SpriteTransformUI.show(mod, file, root, var9, () -> {
               save();
               refreshAndReopen();
            }), 80.0F, 40.0F);
         addShakeToggle(var10);
         var0.add(var10).expandX().center();
         var0.row();
         if (var11 == 0) {
            // 11/8 矿物：真正的贴图是 <name>1/2/3 三张变体，<name>.png 只是图标兜底 ——
            // 再说「默认主体贴图没导入」会把人带偏，这里直接说清楚变体规则。
            if (isOreContent()) {
               var0.add("矿物贴图按 [yellow]<名字>1 / <名字>2 / <名字>3[] 三张透明矿脉变体渲染（引擎随机取一张），"
                  + "图标用 <名字>.png；打开本页时已自动从原版 ore-copper 补齐缺的那几张。")
                  .center().expandX().width(600.0F).wrap().color(Color.lightGray).padTop(2.0F);
            } else {
               var0.add("（默认主体贴图 \"" + var9 + "\" 尚未导入，点\"导入\"选择图片）").center().expandX().width(560.0F).wrap().color(Color.lightGray).padTop(2.0F);
            }
         }

         var0.row();
         return 1;
      } else {
         return var2;
      }
   }

   /**
    * 11/24 用户要求：屏幕震荡效果要能直接开关。
    * 现状核查（javap 实证）：
    *  · Turret.shake —— 构造默认 0，模板 turret.json 写 1；读取点 Turret$TurretBuild → Effect.shake(...)；
    *    ParamEditorUI 对炮塔整组跳过 TURRET_WEAPON_KEYS，参数页没有 shake 行，只能「完整编辑」 ⇒ 不可控。
    *  · MassDriver.shake —— 构造默认 3.0（newtest.AnimMassDriver 继承它），读取点 MassDriver$MassDriverBuild → Effect.shake(...)；
    *    模板/复刻出的 mass-driver.json 从不写 shake，参数页只渲染 json 里已存在的键 ⇒ 界面上同样看不到、关不掉。
    *  · BurstDrill / ShockwaveTower 的 shake 同族（默认 2，Build 里真实读），复刻原版时同理。
    * 因此按用户指定位置，把开关放在主体贴图行「变换」正右侧：
    *   勾选 = 应用：json 有原值就回填原值；没有原值且该类引擎默认为 0 时写 1；否则不写键（保持引擎默认）。
    *   取消 = 不应用：顶层写 shake 0。
    * 勾选状态按「json 有键看键值，没键看同族原版实例的默认值」显示，所以 mass-driver 打开时就是勾选态。
    * 只对真的有 shake 字段的类型生成；单位 stepShake、子弹 shake/hitShake/despawnShake 在参数页/弹药面板
    * 本来就有输入行，这里不重复出现（也不去覆盖调好的小数强度）。
    */
   private static void addShakeToggle(Table row) {
      try {
         // 只挂方块目录：shake 是方块字段（Turret/MassDriver/BurstDrill/ShockwaveTower）；
         // 子弹的 shake（连续射线）/hitShake/despawnShake 在弹药参数面板本来就有输入行。
         if (!isBlockContent()) {
            return;
         }

         String t = root.getString("type", "");
         if (t.isEmpty() || !AmmoEditorUI.typeHasField(t, "shake")) {
            return;
         }

         float def = shakeDefault(t);   // 引擎默认（不写键时生效的值）
         boolean hadKey = root.get("shake") != null;
         float cur = root.getFloat("shake", 0.0F);
         CheckBox cb = new CheckBox("是否应用屏幕震荡效果");
         cb.setChecked(hadKey ? cur > 0.0F : def > 0.0F);
         final boolean[] ready = {false};
         cb.changed(() -> {
            if (!ready[0]) {
               return;   // setChecked 初始化不应触发保存
            }
            boolean on = cb.isChecked();
            boolean had = root.get("shake") != null;
            float keep = root.getFloat("shake", 0.0F);
            if (root.get("shake") != null) {
               root.remove("shake");
            }
            if (on) {
               if (had && keep > 0.0F) {
                  root.addChild("shake", new JsonValue(keep));          // 回填原值（如炮塔的 1、改过的 2）
               } else if (def <= 0.0F) {
                  root.addChild("shake", new JsonValue(1.0F));          // 该类默认 0 ⇒ 必须写值才有震屏
               }
               // def > 0 且没有原值 ⇒ 留空键，回到引擎默认（mass-driver 的 3.0）
            } else {
               root.addChild("shake", new JsonValue(0.0F));
            }
            save();
         });
         ready[0] = true;
         row.add(cb).padLeft(8.0F);
      } catch (Throwable ignored) {
      }
   }

   /**
    * 12/3 用户要求：光束「不可控屏幕震荡」要给个开关，位置放在弹药页右侧。
    * 根因（反编译实证）：ContinuousBulletType.update() 每帧都调 Effect.shake(this.shake, ...)，
    *   原版 ContinuousLaserBulletType 构造把 shake 写 1，而模板/复刻出的 json 从不写这个键 ⇒
    *   弹药参数面板里「屏幕震动」是空行、页面上也没有开关，玩家进图就整局持续抖屏、关不掉。
    * 与 11/24 方块开关同一口径：
    *   勾选 = 应用：json 有原值就回填原值；没有原值且该类引擎默认为 0 时写 1；否则不写键（保持引擎默认）。
    *   取消 = 不应用：顶层写 shake 0（update() 里只有 shake>0 才震，写 0 即彻底不抖）。
    * 只对真的有 shake 字段的弹药类型生成（瞬时光束/弹丸没有这个字段，不出现）。
    */
   private static void addBeamShakeToggle(Table row) {
      try {
         String t = root.getString("type", "");
         if (t.isEmpty() || !AmmoEditorUI.typeHasField(t, "shake")) {
            return;
         }

         float def = shakeDefault(t);   // 引擎默认（不写键时生效的值）：持续激光 1、通用持续光束 0
         boolean hadKey = root.get("shake") != null;
         float cur = root.getFloat("shake", 0.0F);
         CheckBox cb = new CheckBox("是否应用屏幕震荡效果");
         cb.setChecked(hadKey ? cur > 0.0F : def > 0.0F);
         final boolean[] ready = {false};
         cb.changed(() -> {
            if (!ready[0]) {
               return;   // setChecked 初始化不应触发保存
            }
            boolean on = cb.isChecked();
            boolean had = root.get("shake") != null;
            float keep = root.getFloat("shake", 0.0F);
            if (root.get("shake") != null) {
               root.remove("shake");
            }
            if (on) {
               if (had && keep > 0.0F) {
                  root.addChild("shake", new JsonValue(keep));
               } else if (def <= 0.0F) {
                  root.addChild("shake", new JsonValue(1.0F));
               }
               // def > 0 且没有原值 ⇒ 留空键，回到引擎默认（持续激光的 1）
            } else {
               root.addChild("shake", new JsonValue(0.0F));
            }
            // 12/3 用户反馈「点开关有明显延迟」：这里不再自动存盘。
            //   save() 会编译弹药表/animSpec、读液态显示配置、写盘，最后还调 onSaved（ContentUI.refresh 重建整页列表），
            //   点一下复选框要等一整套保存流水线；本页其余控件（尺寸滑块/颜色/渐变）也都只改 root、不落盘。
            //   取值照旧写进 root：点底部「保存 / 保存并返回」即落盘，直接点返回时 confirmExit 也会按 dirty 提示保存。
         });
         ready[0] = true;
         row.add(cb).top().left().padLeft(24.0F);
      } catch (Throwable ignored) {
      }
   }

   /**
    * 12/4 用户要求：持续光束开火时要有「动态」—— 给「渲染强度」加一个开关，默认打开。
    *
    * 口径（与 GradientLaserBulletType 的 dynFactor / dynScale 一一对应）：
    *   · 只调制逐层渗光的「横向渗距」，均值恒为 1（面板「渲染强度」仍是平均观感）；
    *     本体宽度、层色、渐变、端帽长度都不动，光柱不会跟着抖长抖短。
    *   · 关 = 顶层写 shootDynIntensity false（每帧严格等于面板值）；
    *     开 = 删键（类默认 true）⇒ 老内容不写这个键也是开，画面平均不变、只多一圈细颤。
    *   · 与「渲染强度」滑块同一个位置（视觉尺寸 / 渐变色 / 屏幕震荡开关之后），不改变页面结构，
    *     所以点它不重建页面，只改 root，随底部「保存」落盘（与震屏开关同一套写法）。
    *   · 只对持续光束类出现（与原版「渲染强度」滑块同一条件：原版 ContinuousLaserBulletType
    *     与本 Mod 三个自绘持续类）。原版类没有这个字段，引擎对未知键只告警+忽略；
    *     保存/打包时持续光束会自动切到 newtest.GradientLaserBulletType（BeamTypeFix），切完即生效。
    */
   private static void addBeamDynToggle(Table row) {
      try {
         String t = root.getString("type", "");
         if (t.isEmpty() || !isBeamGradientType(t)) {
            return;
         }

         boolean on = root.get("shootDynIntensity") == null || root.getBoolean("shootDynIntensity", true);
         CheckBox cb = new CheckBox("射击时动态渲染强度");
         cb.setChecked(on);
         final boolean[] ready = {false};
         cb.changed(() -> {
            if (!ready[0]) {
               return;   // setChecked 初始化不应触发写键
            }
            if (root.get("shootDynIntensity") != null) {
               root.remove("shootDynIntensity");
            }
            if (!cb.isChecked()) {
               root.addChild("shootDynIntensity", new JsonValue(false));
            }
            // 与震屏开关同口径：只改 root、不落盘，底部「保存 / 保存并返回」时一起写进 json。
         });
         ready[0] = true;
         row.add(cb).top().left().padLeft(8.0F);
      } catch (Throwable ignored) {
      }
   }

   /**
    * 12/4 支持「是否应用柔光」的瞬时光束类：只有本 Mod 这三个（CoreLaserShot 及其两个子类）。
    * 原版 LaserBulletType 与其它类型没有 softGlow 字段，写了会变成「未知字段」让游戏里内容加载失败，
    * 所以那些类型不铺这个开关。
    */
   private static boolean isSoftGlowType(String var0) {
      return "newtest.CoreLaserShotBulletType".equals(var0)
         || "newtest.LaserHitBoxBulletType".equals(var0)
         || "newtest.HealLaserBulletType".equals(var0);
   }

   /** 当前编辑对象是否勾了「是否应用柔光」（只对上面那三个类有意义；其它类型恒 false）。 */
   private static boolean softGlowOn() {
      try {
         return root != null && isSoftGlowType(root.getString("type", "")) && root.getBoolean("softGlow", false);
      } catch (Throwable var0) {
         return false;
      }
   }

   /**
    * 12/4 射线弹药右侧的「是否应用柔光」开关（沿用持续光束震屏开关的位置：视觉尺寸 / 渐变色 之后）。
    * 勾选 = 写 softGlow true，进图由持续射线那套渲染器整段绘制（以持续光束形式）；
    * 取消 = 直接删键，回到原来的像素画风（硬边分层 + 叉刺 + 枪口圆），老内容不写这个键即像素画风。
    * 这个开关会改变页面结构（柔光才有的渐变色块、逐层 [光]/[渐] 开关），所以点一下重建页面；
    * 重建走 reopenKeepEdits()：保留内存里还没保存的其它改动，不重读磁盘、也不跑存盘流水线。
    */
   private static void addSoftGlowToggle(Table row) {
      try {
         String t = root.getString("type", "");
         if (t.isEmpty() || !isSoftGlowType(t)) {
            return;
         }

         CheckBox cb = new CheckBox("是否应用柔光");
         cb.setChecked(root.getBoolean("softGlow", false));
         final boolean[] ready = {false};
         cb.changed(() -> {
            if (!ready[0]) {
               return;   // setChecked 初始化不应触发重建
            }
            root.remove("softGlow");
            if (cb.isChecked()) {
               root.addChild("softGlow", new JsonValue(true));
            }
            reopenKeepEdits();
         });
         ready[0] = true;
         row.add(cb).top().left().padLeft(24.0F);
      } catch (Throwable ignored) {
      }
   }

   /**
    * 引擎里该类 shake 的默认值（不写键时生效的值），只读不造对象：
    * 取同族原版内容实例的 shake —— Turret 系 0、MassDriver 3.0、BurstDrill/ShockwaveTower 2.0
    * （javap 实测：Turret 构造 fconst_0、MassDriver ldc 3.0、BurstDrill/ShockwaveTower fconst_2）。
    * 用实例而不是实例化新对象，是因为 Block 构造要碰引擎全局，headless 直接抛异常（已实测）。
    */
   private static final java.util.HashMap<String, Float> shakeDefaultCache = new java.util.HashMap<>();

   private static float shakeDefault(String type) {
      Float hit = shakeDefaultCache.get(type);
      if (hit != null) {
         return hit;
      }
      float v = 0.0F;
      boolean found = false;
      try {
         Class<?> cls = mindustry.mod.ClassMap.classes.get(type);
         if (cls == null) {
            cls = Class.forName(type);
         }
         for (mindustry.world.Block b : Vars.content.blocks()) {
            Class<?> bc = b.getClass();
            // 同类，或 bc 是 cls 的父类（newtest.AnimMassDriver → 原版 MassDriver）
            if (bc != cls && !bc.isAssignableFrom(cls)) {
               continue;
            }
            try {
               v = bc.getField("shake").getFloat(b);
               found = true;
               break;
            } catch (Throwable ignored) {
               // 这个父类链上没有 shake，换下一个候选
            }
         }
         // 12/3 持续光束：shake 是【弹药】字段（ContinuousBulletType），默认值由构造写定 ——
         //   反编译实证：整个 mindustry.entities.bullet 包里只有 ContinuousLaserBulletType 构造写 shake=1，
         //   其余 ContinuousBulletType 族仍是字段默认 0。读取点 ContinuousBulletType.update() → 每帧 Effect.shake。
         //   原版这几种弹都是炮塔里内联 new 出来的匿名子类，内容表里没有实例可借，所以直接按类族取默认值
         //   （不实例化：BulletType 是 Content，构造会碰 Vars.content 这个引擎全局）。
         if (!found && mindustry.entities.bullet.ContinuousBulletType.class.isAssignableFrom(cls)) {
            v = mindustry.entities.bullet.ContinuousLaserBulletType.class.isAssignableFrom(cls) ? 1.0F : 0.0F;
         }
      } catch (Throwable ignored) {
      }
      shakeDefaultCache.put(type, v);
      return v;
   }

   // ------------------------------------------------------------------
   // 多贴图（合成层）：所有可导入贴图的内容均可编辑多层贴图（位置/缩放/旋转）
   // 数据：json "texLayers": [{name,x,y,sx,sy,rot,alpha}]；层贴图 sprites/<sub>/<name>-layer<N>.png
   // 预览=游玩：层按参数叠加在主体上；烘焙合成写回主体贴图（游戏加载主体贴图=合成结果）
   // ------------------------------------------------------------------
   // 主体贴图实际文件（与 renderMainTex 同一字段解析：region/fullIcon/icon/itemRegion 首个非空，否则默认名）
   private static String mainTexName() {
      // 11/4：弹丸类弹药主体贴图 = 初始弹药贴图（见 bulletDefaultSprite）；未导入自定义图时不再显示为空
      if (isBallBullet()) {
         return bulletDefaultSprite();
      }
      String[] flds;
      if (folderName != null && folderName.contains("item")) {
         flds = new String[]{"itemRegion", "fullIcon", "icon"};
      } else if (folderName != null && folderName.contains("status")) {
         flds = new String[]{"icon", "fullIcon"};
      } else {
         flds = new String[]{"region", "fullIcon", "icon"};
      }
      for (String f : flds) {
         String v = root.getString(f, "");
         if (!v.isEmpty()) {
            return v;
         }
      }
      // 11/8 矿物：引擎按 variants 取 <name>1/2/3，主预览必须画 <name>1，
      // 否则画布找不到 <name>.png（它只是图标兜底）⇒ 看到的是空画布。
      if (isOreContent()) {
         String n1 = contentName() + "1";
         if (findSpriteFile(n1) != null) {
            return n1;
         }
      }
      return contentName();
   }
   /**
    * 11/26 用户要求「按钮仅选中存在边框，难以辨别，加边框」：这几颗开关用的 Styles.flatTogglet
    * 只有一条细下划线，开/关几乎分不出来。统一在按钮四周描一圈框：
    *   开 = 亮黄 Pal.accent 2.5px，关 = 浅灰 Pal.lightishGray 1.5px。
    * 只画框，不改按钮样式与尺寸（调用处的 size()/setText() 照旧生效）。
    */
   private static TextButton toggletBtn(String text, boolean checked) {
      TextButton b = new TextButton(text, Styles.flatTogglet) {
         @Override
         public void draw() {
            super.draw();
            boolean on = isChecked();
            Lines.stroke(on ? 2.5F : 1.5F);
            Draw.color(on ? Pal.accent : Pal.lightishGray);
            Lines.rect(x, y, width, height);
            Draw.reset();
         }
      };
      b.setChecked(checked);
      return b;
   }
   // 总预览画布：主体 + 各层按参数叠加（等比显示，比例=游玩）；位于中上方（主体贴图行之上）
   // 传送带主体贴图=20 格帧贴图（游戏实际加载帧），预览主体用帧 0；其它用 region/fullIcon/icon 同链
   private static void renderTexLayerPreview(Table var0) {
      try {
         // 画布里的腿图层在建行时就要用「贴图按段长缩放」这个口径：进页面先按存档恢复，
         // 否则本页第一次画出来的腿永远是默认 true（开关看着像没接到主预览）。
         legTexScale = mod == null || mod.legTexScale;
         prevPvBox = null;
         canvasLegsImg = null;   // 画布重建：旧的腿图层随 grp 一起销毁，引用必须先清空
         canvasLegsOffX = 0.0F;  // 拖动位移也跟着重建归零
         canvasLegsOffY = 0.0F;
         bulletPreviewImg = null;
         bulletPreviewTex = null;
         JsonValue layers = root.get("texLayers");
         String cn = contentName();
         String btype = root.getString("type", "");
         boolean isStack = BlockSpriteGroups.simpleType(btype).equals("StackConveyor");
         boolean isMass = BlockSpriteGroups.simpleType(btype).equals("MassDriver");
         boolean isConv = false;
         try {
            isConv = AnimEditUI.canShow(file) && !AnimEditUI.isDrill(file);
         } catch (Throwable e) {
         }
         final String mainName = isConv ? (cn + "-0-0") : mainTexName();
         // 顶层画布：主体贴图 + 合成层叠加；周围箭头=移动选中层 x/y，画布上两黄矩形=缩放 sx/sy，1/4 圆弧=旋转 rot
         boolean turret = !isConv
            && folderName != null && folderName.contains("block")
            && root.getString("type", "").toLowerCase().contains("turret");
         Table pvBox = new Table();
         arc.scene.ui.layout.WidgetGroup grp = new arc.scene.ui.layout.WidgetGroup();
         grp.setTransform(true);
         grp.setSize(CANVAS_W, CANVAS_H);
         // 对照武器编辑器画布(2548)：画布上按下即 stop，不让事件冒泡给外层 ScrollPane，
         // 否则拖手柄时滚动条会抢手势把画布滚走。
         grp.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode button) {
               e.stop();
               return true;
            }
         });
         lyrGrp = grp;
         lyrImgs = new ArrayList<>();
         lyrData = new ArrayList<>();
         lyrBaseSize = new ArrayList<>();
         lyrMirrorImgs.clear();   // 画布重建：旧的镜像副本 Image 已随 grp.clear() 销毁，不能再被联动
         fireCrossSrc = null; fireCrossMir = null;   // 11/8：开火点十字同理，下面重新 addChild
         String[] partNames = isStack ? new String[]{cn + "-0", cn + "-edge"} : new String[]{mainName};
         float maxSide = 96.0F;
         int[] dimW = new int[partNames.length];
         int[] dimH = new int[partNames.length];
         // 11/7：炮塔底座（-base）是【固定底层】，总预览必须画出来；缺了它预览=游玩就少一层，
         // 即用户反馈的「没有底座预览显示，显示不完全」。底座不进 lyrImgs/lyrData，
         // 因为它是固定层，不能被箭头/缩放/旋转手柄操作（只有主体+合成层可以）。
         final String baseName = turret ? cn + "-base" : null;
         final Path basePath = baseName == null ? null : findSpriteFile(baseName);
         int baseW = 0, baseH = 0;
         if (basePath != null) {
            try {
               Pixmap bp = new Pixmap(new Fi(basePath.toFile()));
               baseW = bp.getWidth();
               baseH = bp.getHeight();
               maxSide = Math.max(maxSide, Math.max(baseW, baseH));
               bp.dispose();
            } catch (Exception ignored) {
            }
         }
         for (int i = 0; i < partNames.length; i++) {
            Path pp = findSpriteFile(partNames[i]);
            if (pp == null) {
               // 11/4：弹丸类未导入自定义贴图时，主体是原版初始弹药贴图（atlas region，不在项目 sprites 里）。
               // 补上尺寸后下面 addTexImage 才会走 Core.atlas.find 分支把初始弹药贴图画出来，而不是留空画布。
               if (isBallBullet() && i == 0) {
                  try {
                     AtlasRegion ar = Core.atlas.find(partNames[i]);
                     if (ar != null && ar.found() && ar.width > 0 && ar.height > 0) {
                        dimW[i] = ar.width;
                        dimH[i] = ar.height;
                        maxSide = Math.max(maxSide, Math.max(dimW[i], dimH[i]));
                     }
                  } catch (Throwable ignored) {}
               }
               continue;
            }
            // 烘焙后主体 png 被扩展画布撑大（代偿性延申），但预览底层真正画的是 .orig 原图。
            // 尺寸必须从 .orig 读，否则 Image 框按扩展后大画布撑开、原图被拉伸变形。
            Path orig = pp.resolveSibling(pp.getFileName() + ".orig");
            Path dimSrc = Files.isRegularFile(orig) ? orig : pp;
            try {
               Pixmap pm = new Pixmap(new Fi(dimSrc.toFile()));
               dimW[i] = pm.getWidth();
               dimH[i] = pm.getHeight();
               pm.dispose();
               maxSide = Math.max(maxSide, Math.max(dimW[i], dimH[i]));
            } catch (Exception e) {
            }
         }
         // 标尺也计入合成层尺寸（武器编辑器会框住完整变换贴图）：否则大层被缩太小或溢出画布，预览看不到完整分贴图
         // 11/16 用户定性：预览缩放必须是固定口径（再次进入不能变小），位置不参与缩放计算。
         if (layers != null) {
            for (JsonValue lv : sortedLayers(layers)) {
               String nm = lv.getString("name", "");
               if (nm.isEmpty()) continue;
               Path lp = findSpriteFile(nm);
               if (lp == null) continue;
               try {
                  Pixmap lpix = new Pixmap(new Fi(lp.toFile()));
                  float ls = Math.max(lpix.getWidth() * Math.abs(lv.getFloat("sx", 1.0F)),
                        lpix.getHeight() * Math.abs(lv.getFloat("sy", 1.0F)));
                  maxSide = Math.max(maxSide, ls);
                  lpix.dispose();
               } catch (Exception ignored) {
               }
            }
         }
         float disp = 280.0F / maxSide;
         lyrDisp = disp;
         // 11/23 主预览含腿：蜘蛛单位在主体贴图之外，再按引擎口径画出完整的腿（腿在身体之下）
         addLegsToCanvas(grp, disp);
         // 统一层级轴（浮点，数值越大越靠上/后绘制）。
         // 11/7：内建分贴图（底座/炮管/镜像）已并入 texLayers —— 此时它们和普通层一起按
         // layer 数值混排绘制，不再有「固定位置的底座/炮管」，用户改层级后预览立刻跟着变。
         // 没有内建层的老内容完全保留原版四段顺序（底座 → <0 → 主体 → 0~1 → 炮管 → >=1），零回归。
         boolean anyBuiltin = hasBuiltinLayers(root);
         boolean builtinBase = hasBuiltin(layers, AnimWall.BUILTIN_BASE);
         if ((!anyBuiltin || !builtinBase) && basePath != null && baseW > 0 && baseH > 0) {
            addTexImage(grp, baseName, (int) (baseW * disp), (int) (baseH * disp), 160.0F, 160.0F, basePath);
         }
         // 11/12：质量驱动器（-base）也是固定底层，总预览需画出（不改动 MZ1 锁定的 baseName 字面量）。
         // 若该 -base 已登记为内建合成层（builtinBase=true），则交给统一的 drawTexLayerGroup 画，
         // 这里不再单独画一条，避免与合成层底座双层叠加（预览=游玩同源）。
         if (isMass && !builtinBase) {
            final String massBaseName = cn + "-base";
            final Path massBasePath = findSpriteFile(massBaseName);
            int massBW = 0, massBH = 0;
            if (massBasePath != null) {
               try {
                  Pixmap mbp = new Pixmap(new Fi(massBasePath.toFile()));
                  massBW = mbp.getWidth();
                  massBH = mbp.getHeight();
                  mbp.dispose();
               } catch (Exception ignored) {}
            }
            if (massBasePath != null && massBW > 0 && massBH > 0) {
               addTexImage(grp, massBaseName, (int) (massBW * disp), (int) (massBH * disp), 160.0F, 160.0F, massBasePath);
            }
         }
         // 主体之下（层级<0）的层：先画（内建底座默认 -1 就落在这里）
         drawTexLayerGroup(grp, layers, disp, 0);
      for (int i = 0; i < partNames.length; i++) {
         if (dimW[i] <= 0) {
            continue;
         }
         if (isBallBullet() && i == 0) {
            // 11/5：弹丸主预览改用 frontColor/backColor 着色合成图，实时反映「前色渲染/后色渲染」
            addBulletColorPreview(grp, (int) (dimW[i] * disp), (int) (dimH[i] * disp), 160.0F, 160.0F);
         } else {
            // 主体贴图若已烘焙（存在 .orig），预览底图用原图；层仍在上面实时叠加 = 与游玩合成同源、不双份
            Path pp = findSpriteFile(partNames[i]);
            Path orig = pp == null ? null : pp.resolveSibling(pp.getFileName() + ".orig");
            if (orig != null && !Files.isRegularFile(orig)) orig = null;
            addTexImage(grp, partNames[i], (int) (dimW[i] * disp), (int) (dimH[i] * disp), 160.0F, 160.0F, orig);
         }
      }
         // 11/8 钻头：rim / rotator / top / item 已并入 texLayers 内建层，统一由下方 drawTexLayerGroup 绘制
         // （尊重用户在「多贴图（合成层）」里改的位置/缩放/旋转/层级）。编辑器预览默认静态（均固定）；
         // 「播放挖掘动画」按钮会驱动这些内建层像真正游玩一样旋转/发热/出矿（见 collectDrillPreviewActors / tickDrillMining）。
         if (anyBuiltin) {
            // 内建炮管/镜像与用户层一视同仁：全部按层级数值升序画在主体之上
            drawTexLayerGroup(grp, layers, disp, 1);
         } else {
            // 旧路径：主体之上、炮管之下（0<=层级<1）的层
            drawTexLayerGroup(grp, layers, disp, 2);
            // 炮管（引擎 -top 槽位，层级 +1）：主体之上、更高层之下
            // 原版 DrawTurret.drawTurret() 在 region(主体) 之后画 top ⇒ 炮管在主体之上。
            if (turret) {
               Path topPath = findSpriteFile(cn + "-top");
               if (topPath != null) {
                  try {
                     Pixmap tp = new Pixmap(new Fi(topPath.toFile()));
                     int tw = tp.getWidth(), th = tp.getHeight();
                     tp.dispose();
                     addTexImage(grp, cn + "-top", (int) (tw * disp), (int) (th * disp), 160.0F, 160.0F, topPath);
                  } catch (Exception ignored) {
                  }
               }
            }
            // 炮管之上（层级>=1）的层：最后画
            drawTexLayerGroup(grp, layers, disp, 3);
         }
         // 11/8：钻头内建层（rotator/top/rim/item）已随上面的 drawTexLayerGroup 画进画布，抓成可动 actor，
         // 供「播放挖掘动画」驱动（非钻头内容这里全为 null，零影响）。
         collectDrillPreviewActors();
         // 场域预览：直接叠在主体贴图上（旧的独立场域预览框已删除）。
         // 单位页读本体场（abilities[]），其它页读方块场的场；选中后画布上另出右下角缩放手柄。
         FieldOverlay fieldOverlay = new FieldOverlay(ContentPreviewUI::canvasFieldSpecs,
            () -> {
               FieldEditorUI ed = canvasFieldEditor();
               return ed == null ? -1 : ed.selectedIndex;
            },
            disp, 160.0F, 160.0F);
         fieldOverlay.setOnSelect(index -> {
            FieldEditorUI ed = canvasFieldEditor();
            if (ed == null) return;
            ed.select(ed.selectedIndex == index ? -1 : index);
            onFieldSelectionChanged();
            refreshFieldBox();
         });
         grp.addChild(fieldOverlay);
         canvasFieldOverlay = fieldOverlay;
         addFieldCanvasHandle(grp);
         // 11/8：单位工厂/重构机 —— 单位移出方向直接画在总预览上（沿建造朝向；rotation 0 = 向上）。
         // 引擎依据：PayloadBlock.moveOutPayload() 用 trns(rotdeg(), size*8/2) 把单位往正面推出去，
         // 所以「箭头方向 = 方块朝向」是运行时真相，不是贴图决定的。
         if (isUnitFactoryContent() && factoryArrowVisible) {
            addFactoryExitArrow(grp, dimH.length > 0 ? dimH[0] : 96, disp);
         }
         // 选中层以 selLyr 引用为准（selIdx() 实时查 lyrData），不在此处钳制下标
         if (lyrSelLbl == null) {
            lyrSelLbl = new Label("", Styles.defaultLabel);
            lyrSelLbl.setColor(Color.yellow);
         }
         // 箭头按钮布局：▲ 顶中 / ◀ 左中 [grp] ▶ 右中 / ▼ 底中
         TextButton bUp = new TextButton("▲", Styles.flatt);
         TextButton bDown = new TextButton("▼", Styles.flatt);
         TextButton bLeft = new TextButton("◀", Styles.flatt);
         TextButton bRight = new TextButton("▶", Styles.flatt);
         bUp.addListener(lyrArrowDrag("up"));
         bDown.addListener(lyrArrowDrag("down"));
         bLeft.addListener(lyrArrowDrag("left"));
         bRight.addListener(lyrArrowDrag("right"));
         lyrArrowBtns = new TextButton[]{bUp, bDown, bLeft, bRight};
         for (TextButton ab : lyrArrowBtns) ab.visible = false;   // 初始未选中先隐藏，refreshLyrHandles 按选中状态打回
         // 11/4：箭头挪进画布内四边（原在画布外表格，离贴图太远且整块太高把下方挤出屏幕）；固定坐标，不跟随贴图
         bUp.setSize(64.0F, 30.0F);      bUp.setPosition(160.0F - 32.0F, CANVAS_H - 34.0F);
         bDown.setSize(64.0F, 30.0F);    bDown.setPosition(160.0F - 32.0F, 4.0F);
         bLeft.setSize(48.0F, 30.0F);    bLeft.setPosition(4.0F, 160.0F - 15.0F);
         bRight.setSize(48.0F, 30.0F);   bRight.setPosition(CANVAS_W - 52.0F, 160.0F - 15.0F);
         grp.addChild(bUp);
         grp.addChild(bDown);
         grp.addChild(bLeft);
         grp.addChild(bRight);
         // 11/8 开火点十字：与单位武器 addFireCross 同款（黄色「×」Label，20×28 → -10/-14 居中）。
         // 放在箭头之后 addChild ⇒ 画在最上层；镜像侧用橙色区分，勾选层 mirror 时才显示。
         // 11/8（用户「只能显示第一个武器的开火点」）：先给【其它已启用武器】各放一个灰色小「×」——
         // 多门武器时每门的开火点都可见；点/拖灰色十字即把它切成当前武器（下次重建变黄）。
         fireCrossOthers.clear();
         fireCrossOtherKeys.clear();
         {
            JsonValue prim = weaponFireLayer();
            String pk = weaponLayerKey(prim);
            for (String k : enabledWeaponLayerKeys()) {
               if (k.equals(pk)) continue;
               Label oc = new Label("×", Styles.defaultLabel);
               oc.setColor(0.72F, 0.72F, 0.72F, 0.85F);
               oc.setFontScale(1.25F);
               oc.addListener(firePointDrag(false, k));
               grp.addChild(oc);
               fireCrossOthers.add(oc);
               fireCrossOtherKeys.add(k);
            }
         }
         fireCrossSrc = new Label("×", Styles.defaultLabel);
         fireCrossSrc.setColor(Color.yellow);
         fireCrossSrc.setFontScale(1.6F);
         fireCrossSrc.addListener(firePointDrag(false));
         grp.addChild(fireCrossSrc);
         fireCrossMir = new Label("×", Styles.defaultLabel);
         fireCrossMir.setColor(Color.orange);
         fireCrossMir.setFontScale(1.6F);
         fireCrossMir.addListener(firePointDrag(true));
         grp.addChild(fireCrossMir);
         syncFirePoints();   // 按当前展开的武器层定位 / 显隐
         // 画布"无界"+向下扩：grp 仍是 320×320（中心 160,160 与所有手柄/层坐标保持原口径），
         // 外层给它多留一条 CANVAS_PAD_BOTTOM 的空白带 ⇒ 腿向下越界时还落在画布带里，不直接压到下一行控件。
         Table pvCanvasBox = new Table();
         pvCanvasBox.top();   // 表格内容靠上 ⇒ 多出来的 CANVAS_PAD_BOTTOM 全部留在画布【下方】
         pvCanvasBox.add(grp).size(CANVAS_W, CANVAS_H).top();
         pvBox.add(pvCanvasBox).size(CANVAS_W, CANVAS_H + CANVAS_PAD_BOTTOM);
         prevPvBox = pvBox;
         pvBox.row();
         // 11/4：固定单元格尺寸——否则拖动时 setText 文字长度变化会让表格重排、画布跟着抖
         pvBox.add(lyrSelLbl).center().colspan(3).width(480.0F).height(22.0F);
         pvBox.row();
         // 显隐开关（参照 AmmoEditorUI 2126 "旋转 Rotate" toggle）：同时控制四箭头与三个手柄
         TextButton hvBtn = toggletBtn("显示手柄 Handles", handlesVisible);
         hvBtn.setChecked(handlesVisible);
         hvBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
               handlesVisible = hvBtn.isChecked();
               refreshLyrHandles();   // 统一按 handlesVisible + 选中状态重算箭头/手柄 visible，逻辑只此一处
               // 11/4：碰撞箱缩放矩形有独立开关，不再跟随合成层手柄总开关
            }
         });
         // 11/4：两个开关合并一行，节省界面高度
         Table hvRow = new Table();
         hvRow.add(hvBtn).size(150.0F, 30.0F).padRight(8.0F);
         final TextButton hfBtn = toggletBtn(handleFollow ? "手柄跟随贴图:开" : "手柄跟随贴图:关", handleFollow);
         hfBtn.setChecked(handleFollow);
         hfBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
               handleFollow = hfBtn.isChecked();
               hfBtn.setText(handleFollow ? "手柄跟随贴图:开" : "手柄跟随贴图:关");
               refreshLyrHandles();
            }
         });
         hvRow.add(hfBtn).size(150.0F, 30.0F);
         // 11/7：碰撞箱可拖动框从「仅弹丸」扩到方块/炮塔（用户要单位那样的 hitSize 框）。
         // 方块/炮塔没有 hitSize 概念（Block 类无此字段，游戏静默忽略）；其碰撞框改绑真实占地 root.size（格数），
         // 框 = size×size 格，与游玩里方块实际占据的格子一致（如厄兆/熔毁 4×4、双管/电弧 1×1）。弹丸仍用 hitSize。
         // 11/15：碰撞框从「弹丸/方块」扩到单位——单位页与主体贴图共用同一张主预览画布
         final boolean showCollBox = isRadiusColl() || (folderName != null && folderName.contains("block"));
         // 11/4：碰撞箱缩放矩形（黄框）独立隐藏开关；默认 collHandleVisible=true，即"默认不隐藏"
         if (showCollBox) {
            final TextButton chBtn = toggletBtn(collHandleVisible ? "碰撞箱手柄:显示" : "碰撞箱手柄:隐藏", collHandleVisible);
            chBtn.setChecked(collHandleVisible);
            chBtn.addListener(new ClickListener() {
               @Override
               public void clicked(InputEvent e, float x, float y) {
                  collHandleVisible = chBtn.isChecked();
                  chBtn.setText(collHandleVisible ? "碰撞箱手柄:显示" : "碰撞箱手柄:隐藏");
                  refreshCollBox();
               }
            });
            hvRow.add(chBtn).size(160.0F, 30.0F).padLeft(8.0F);
         }
         // 11/26 用户要求「在此处设定开关：是否显示液体」——紧贴在「显示手柄」那一行的下一行。
         // 只给工厂类方块（GenericCrafter/CraftGenerator/AttributeCrafter）显示：液体层来自液体配方，
         // 关 = drawer 里摘掉全部 DrawLiquidTile（本体照常画），开 = 按当前配方重建（水在下、产出在上、本体压边）。
         // 状态存 moddata/display/<内容名>.json：编辑器私有目录，不参与打包、引擎读不到 ⇒ 不会刷 Unknown field。
         // 单独占一行：那一行三个开关已占 476px（与 lyrSelLbl 的 480px 列宽基本顶满），
         // 再往同一行塞 160px 会被外层 ScrollPane 右边界裁掉、看不全，所以另起一行居中放。
         Table dlRow = null;
         if (folderName != null && folderName.contains("block") && LiquidDisplayFix.isFactoryType(root.getString("type", ""))) {
            final String dispName = contentName();
            final Path dispRoot = ModManager.projectRoot(mod);
            final boolean dispOn = LiquidDisplayFix.isEnabled(dispRoot, dispName);
            // 11/26 边框统一走 toggletBtn（与上方三颗开关同一套：开=亮黄 2.5px、关=浅灰 1.5px）
            final TextButton dlBtn = toggletBtn(dispOn ? "显示液体:开" : "显示液体:关", dispOn);
            dlBtn.setChecked(dispOn);
            dlBtn.addListener(new ClickListener() {
               @Override
               public void clicked(InputEvent e, float x, float y) {
                  boolean on = dlBtn.isChecked();
                  dlBtn.setText(on ? "显示液体:开" : "显示液体:关");
                  LiquidDisplayFix.setEnabled(dispRoot, dispName, on);   // 开关本身立刻落盘（旁路文件，不进 content json）
                  LiquidDisplayFix.ensure(root, on);                     // 页面上这份 json 同步摘掉/重建（点「保存」写入方块 json）
                  if (on && !LiquidDisplayFix.hasLiquidRecipes(root)) {
                     Vars.ui.showInfoToast("该方块还没有液体配方：参数页加『消耗液体』或『产出液体』后才会画出液体", 3.0F);
                  }
               }
            });
            dlRow = new Table();
            dlRow.add(dlBtn).size(160.0F, 30.0F);
         }
         pvBox.add(hvRow).colspan(3).center();
         pvBox.row();
         if (dlRow != null) {
            pvBox.add(dlRow).colspan(3).center();
            pvBox.row();
         }
         updateLyrSelLbl();
         refreshLyrHandles();
         // 11/4：弹丸类弹药在合成画布上叠加可缩放碰撞箱（弹丸写 hitSize、方块/炮塔写 size，均为真实生效字段）；11/7 扩到方块/炮塔
         if (showCollBox) addCollisionBox(grp, pvBox);
         // 11/10：合成层总预览下方加「编辑主体贴图」按钮，直接进画图编辑主层（之前预览只读，用户反馈"合成层无法编辑"）
         if (!isStack) B.button(pvBox, "编辑主体贴图", "Edit Main", () -> PaintUI.editSprite(mainName, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 170.0F, 34.0F).padTop(4.0F);
         pvBox.row();
         var0.add(pvBox).padTop(4.0F);
         var0.row();
      } catch (Throwable e) {
      }
   }

   // 11/8：钻头 rim/rotator/top/item 现在由通用 drawTexLayerGroup（texLayers 内建层）统一绘制，
   // 不再需要本处的专用合成方法；旋转/发热/出矿的「播放挖掘动画」预览见 collectDrillPreviewActors / tickDrillMining。

   /**
    * 纯函数：方向开关写进 json 的 rotateSpeed。
    * 引擎画的是 {@code Draw.rect(rotator, x, y, timeDrilled * rotateSpeed)}，正角=逆时针
    * ⇒ 顺时针 = 负 rotateSpeed，纯数据即可，不需要改运行时。
    */
   public static float drillRotateSpeed(boolean clockwise, float magnitude) {
      float mag = Math.abs(magnitude);
      if (mag == 0.0F) mag = 2.0F;
      return clockwise ? -mag : mag;
   }

   /** 纯函数：rotateSpeed(度/帧；正=世界逆时针) → 预览 Image 每秒旋转角度（scene2d 正角=屏幕顺时针，故取负）。 */
   public static float drillPreviewDegPerSecond(float rotateSpeed) {
      float rs = rotateSpeed == 0.0F ? 2.0F : rotateSpeed;   // 引擎默认 rotateSpeed = 2
      return -60.0F * rs;
   }

   // === 11/4 弹丸类弹药：可缩放碰撞箱（参照多贴图合成层手柄设计）===
   /** 在合成画布叠加碰撞箱方框 + 右下角缩放手柄；hitSize × collDisp = 画布像素半径 */
   private static void addCollisionBox(arc.scene.ui.layout.WidgetGroup grp, Table pvBox) {
      try {
         // 弹丸：hitSize=半径，框半边 = hitSize × disp（原约定不动）。
         // 方块：hitSize=世界单位"边长"（参照单位碰撞箱，边长=直径），1世界单位=4贴图像素，
         //   框半边(画布)= (hitSize/2)*4*disp = hitSize*2*disp → collDisp=disp*2。
         //   这样框初始正好盖住 size×size 占地，编辑器与游玩占地一致。
         collDisp = isRadiusColl() ? lyrDisp : lyrDisp * 2.0F;
         collSnap = isRadiusColl() ? 0.0F : 8.0F;   // 方块按整格吸附（1格=8世界单位边长）
         collBoxActor = new Table();
         collBoxActor.touchable = Touchable.disabled;   // 不抢箭头/层的点击
         collBoxActor.setBackground(new BaseDrawable() {
            @Override
            public void draw(float x, float y, float w, float h) {
               // 青色空心方框 = 碰撞判定范围（边长 2×hitSize），细线不遮挡贴图
               Draw.color(0.25F, 0.9F, 1.0F, 0.9F);
               Draw.rect(Core.atlas.white(), x + w / 2.0F, y, w, 1.6F);
               Draw.rect(Core.atlas.white(), x + w / 2.0F, y + h, w, 1.6F);
               Draw.rect(Core.atlas.white(), x, y + h / 2.0F, 1.6F, h);
               Draw.rect(Core.atlas.white(), x + w, y + h / 2.0F, 1.6F, h);
               Draw.reset();
            }
         });
         grp.addChild(collBoxActor);
         collScaleHandle = makeCollScaleHandle();
         grp.addChild(collScaleHandle);
         collLbl = new Label("", Styles.defaultLabel);
         collLbl.setColor(Color.cyan);
         pvBox.add(collLbl).center().colspan(3).width(480.0F).height(22.0F);
         pvBox.row();
         // 方块/炮塔：格数输入框直接放画布下方（1-1000 整数），不用滚到参数区；与拖拽双向同步
         if (!isRadiusColl()) {
            Table cbt = new Table();
            int curK = blockSize();
            if (curK < 1) curK = 1;
            final TextField ctf = new TextField(String.valueOf(curK));
            ctf.setMessageText("如2");
            collBlockKField = ctf;
            // 解析格数：小数取整、钳 [1, COLL_MAX_SIZE=64]（=方块真实占地 size）；无法解析返回 -1
            final java.util.function.Function<String, Integer> kOf = s -> {
               try {
                  int k = (int)Math.round(Double.parseDouble(s.trim()));
                  if (k < 1) k = 1; else if (k > COLL_MAX_SIZE) k = COLL_MAX_SIZE;
                  return k;
               } catch (Exception ex) { return -1; }
            };
            // changed 在内部 changeText 期间触发，此处只写数据（setText 会被 changeText 还原，故不在此回显）
            ctf.changed(() -> {
               String s = ctf.getText().trim();
               if (s.isEmpty() || s.endsWith(".")) return;   // 小数中间态 "2." 等数据已正确，跳过
               int k = kOf.apply(s);
               if (k < 1) return;
               setFieldInt(root, "size", k);
               refreshCollBox();
            });
            // 内部字符处理结束后才回调，这里 setText 回显才不会被还原；点结尾保留中间态，否则归一化
            ctf.setTextFieldListener((field, ch) -> {
               String s = field.getText().trim();
               if (s.isEmpty() || s.endsWith(".")) return;
               int k = kOf.apply(s);
               if (k < 1) return;
               String norm = String.valueOf(k);
               if (!norm.equals(field.getText())) {
                  field.setText(norm);
                  field.setCursorPosition(norm.length());   // setText 会把光标置0，移到末尾保证后续字符正确追加
               }
            });
            cbt.add("占地格数(size):").left().padRight(6.0F);
            cbt.add(ctf).width(80.0F).height(30.0F).padRight(6.0F);
            cbt.add("[lightgray]1-" + COLL_MAX_SIZE + " 整数 = 方块真实占地格数 size（1格=8世界单位，游玩真正生效）[]").left();
            pvBox.add(cbt).center().colspan(3);
            pvBox.row();
         }
         refreshCollBox();
      } catch (Throwable ignored) {
      }
   }

   /** 碰撞箱世界单位"边长"（1 格 = 8 世界单位）：弹丸=hitSize；方块/炮塔=root.size×8（真实占地）。 */
   static final int COLL_MAX_SIZE = 64;   // 方块占地上限保护（格）
   static float getCollWorldSide() {
      if (isRadiusColl()) return getFloatSafe(root, "hitSize", 4.0F);
      return blockSize() * 8.0F;
   }
   /** 把（拖拽得到的）世界单位边长写回对应字段：弹丸→hitSize（可无限大）；方块→size（整数格，有上限保护）。 */
   static void setCollWorldSide(float wside) {
      if (isRadiusColl()) {
         setFieldNum(root, "hitSize", Float.toString(Math.max(0.5F, wside)));
         return;
      }
      int size = Math.round(wside / 8.0F);
      if (size < 1) size = 1; else if (size > COLL_MAX_SIZE) size = COLL_MAX_SIZE;
      setFieldInt(root, "size", size);
   }

   /** 按当前碰撞尺寸重定位碰撞箱与手柄；输入框改动 / touchUp 归位 / 开关切换都调用 */
   static void refreshCollBox() {
      if (collBoxActor == null || collScaleHandle == null) return;
      // 碰撞箱世界单位边长：弹丸=hitSize（默认4半径）；方块/炮塔=真实占地 root.size×8（默认1×1=8）。getCollWorldSide() 已含默认与下限。
      float hs = getCollWorldSide();
      if (isRadiusColl() && hs < 0.5F) hs = 0.5F;
      // 碰撞箱按真实尺寸显示：不作画布限制，尺寸多大框就多大（弹丸 hitSize 可无限增长；方块=size×8，size 有上限）。
      // 框比 320 画布大时四条边跑到画布外 → 显示不全，再大就显示不到（与分贴图移到很远外的表现一致）；真实值仍原样写回 json(root.size / root.hitSize)。
      float r = Math.max(hs * collDisp, 6.0F);
      float rvis = r;
      float size = rvis * 2.0F;
      collBoxActor.setSize(size, size);
      collBoxActor.setPosition(160.0F - rvis, 160.0F - rvis);
      // 缩放手柄固定在碰撞框右下角（arc 坐标为 y-up，故 y 越小越靠下）；画布 320、手柄 44，钳到 [0, 320-44] 保证始终可点。
      float hx = Math.min(Math.max(160.0F + rvis - 22.0F, 0.0F), 320.0F - 44.0F);
      float hy = Math.min(Math.max(160.0F - rvis - 22.0F, 0.0F), 320.0F - 44.0F);
      if (!collDragGuard) {
         collScaleHandle.setPosition(hx, hy);
      }
      // 11/20 逻辑分工：选中场时矩形按钮只负责场的缩放，占地手柄让位；未选中场才按开关显示占地手柄
      collScaleHandle.visible = collHandleVisible && selectedCanvasField() == null;
      setCollLabel(hs);
   }

   /**
    * 拖动中只重定位碰撞框本体（setSize/setPosition），【不移动手柄】——保住手柄的 touchFocus。
    * 若在这里移动手柄（旧 refreshCollBox 路径），与已验证的图层手柄不同，会出现拖动中断。
    * 手柄最终归位由 touchUp 的 refreshCollBox 完成。
    */
   static void repositionCollBoxOnly() {
      if (collBoxActor == null) return;
      float hs = getCollWorldSide();
      if (isRadiusColl() && hs < 0.5F) hs = 0.5F;
      float r = Math.max(hs * collDisp, 6.0F);
      float rvis = r;
      float size = rvis * 2.0F;
      collBoxActor.setSize(size, size);
      collBoxActor.setPosition(160.0F - rvis, 160.0F - rvis);
      setCollLabel(hs);
   }

   /** 碰撞箱标签：弹丸显示半径 hitSize；方块显示 size×size 格（真实占地）。 */
   static void setCollLabel(float hs) {
      if (collLbl == null) return;
      if (isRadiusColl()) {
         collLbl.setText("碰撞箱 hitSize = " + (Math.round(hs * 100.0F) / 100.0F)
            + (collHandleVisible
               ? "（拖右下角黄框缩放，或在下方输入框改数值）"
               : "（缩放手柄已隐藏，可在下方输入框改数值）"));
      } else {
         int k = blockSize();   // 真实占地格数 = root.size（hs=size×8 → hs/8 即 size）
         collLbl.setText("碰撞箱占地 " + k + "×" + k + " 格（size=" + k + "，游玩真实占地）"
            + (collHandleVisible ? "；拖右下角黄框按整格缩放）" : "；手柄已隐藏）"));
      }
   }

   private static TextButtonStyle collHandleStyle;
   /** 碰撞箱专用缩放手柄：黄框 44×44，按住拖动改 hitSize，抬手保存（与 makeScaleHandle 同款） */
   private static TextButton makeCollScaleHandle() {
      if (collHandleStyle == null) {
         Pixmap pm = new Pixmap(36, 36);
         for (int yy = 0; yy < 36; yy++) {
            for (int xx = 0; xx < 36; xx++) {
               boolean edge = xx <= 2 || xx >= 33 || yy <= 2 || yy >= 33;
               pm.setRaw(xx, yy, edge ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
            }
         }
         TextureRegionDrawable d = new TextureRegionDrawable(new TextureRegion(new Texture(pm)));
         collHandleStyle = new TextButtonStyle(Styles.flatt);
         collHandleStyle.up = d; collHandleStyle.down = d; collHandleStyle.over = d;
         collHandleStyle.checked = null;
         collHandleStyle.fontColor = Color.yellow;
      }
      TextButton tb = new TextButton("", collHandleStyle);
      tb.setSize(44.0F, 44.0F);
      tb.addListener(new InputListener() {
         float lx = 0.0F, ly = 0.0F, contR = 0.0F;
         boolean drag = false;
         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode button) {
            if (button != KeyCode.mouseLeft) return false;
            drag = true;
            collDragGuard = true;
            lx = e.stageX; ly = e.stageY;
            // 连续（未吸附）半径基准：小位移在此累加，吸附只作用于写值，避免每帧吸附把拖动吞掉
            contR = getCollWorldSide() * collDisp;
            return true;
         }
         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            if (!drag || collDisp <= 0.0F) return;
            // 每帧增量（与 makeScaleHandle 同款）：只累加帧间位移，鼠标停住不重复加
            float dx = e.stageX - lx, dy = e.stageY - ly;
            lx = e.stageX; ly = e.stageY;
            // 上限：弹丸 hitSize 无上限（用户要求可无限大），仅留极大安全上限防浮点/整型溢出；
            // 方块/炮塔 size 以格为单位、有上限 COLL_MAX_SIZE → 半径上限 = 格数×8 世界单位×collDisp。
            float upperR = isRadiusColl() ? 1.0E9F * collDisp : (float)COLL_MAX_SIZE * 8.0F * collDisp;
            // 手柄在右下角（arc 坐标为 y-up）：向右(dx>0)与向下(dy<0)都=远离中心=扩大碰撞箱，故用 (dx - dy)；
            // 向左/向上则缩小。满足"向右向下扩大、反之缩小"。
            // 0.5 系数让方块"拖过一格宽 ≈ 加一格"，与画布上格子实际大小一致。
            contR = Math.min(Math.max(contR + (dx - dy) * 0.5F, 6.0F), upperR);
            float hs = Math.round(contR / collDisp * 100.0F) / 100.0F;
            if (collSnap > 0.0F) {
               hs = Math.round(hs / collSnap) * collSnap;   // 方块：按整格吸附
               if (hs < 8.0F) hs = 8.0F;                    // 最小 1 格，不允许 0×0
            }
            if (hs < 0.5F) hs = 0.5F;
            // 数据：弹丸→hitSize（可无限大）；方块/炮塔→size（真实占地格数，有上限）
            setCollWorldSide(hs);
            if (!isRadiusColl()) {
               int sz = blockSize();
               if (collBlockKField != null) collBlockKField.setText(String.valueOf(sz));
            } else {
               if (collHitSizeFld != null) collHitSizeFld.setText(Float.toString(hs));
               if (collBlockKField != null) collBlockKField.setText(String.valueOf(Math.round(hs / 8.0F)));
            }
            repositionCollBoxOnly();   // 只移动碰撞框、不移动手柄，保住 touchFocus（手柄归位在 touchUp）
         }
         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode button) {
            super.touchUp(e, x, y, ptr, button);
            if (drag) {
               drag = false;
               collDragGuard = false;   // 先解锁再归位，手柄才不会卡在拖动中的位置
               refreshCollBox();   // 松手后手柄归位到最终框角
               save();
            }
         }
      });
      return tb;
   }

   // ======================= 内建分贴图（底座 / 炮管）=======================
   // 11/7 用户要求：「让底座贴图并入新建的分贴图。包括炮管及镜像，也是分贴图的一个，更直观」。
   // 原来底座是独立的「底座（固定）」行、炮管靠统领行「生成炮管」按钮单独出文件、镜像只是运行时
   // barrelMirror 参数 —— 三个部件散在三处，看不见它们的层级关系。
   // 11/7 深夜再修正：「分贴图应该自带镜像功能，和单位武器贴图一致」⇒ 底座/炮管两条登记为
   // texLayers 的普通记录（带 builtin 标记），镜像不再是第三条记录，而是每条层上的 mirror 开关：
   //   · 默认层级 = 原版锚点（底座 -1 / 炮管 +1），输入框【可以再改】；
   //   · 勾选镜像后复用同一张贴图自动派生 Y 轴翻转副本（x/rot 取反），不另存文件、不新增行；
   //   · 11/8：副本 X 随源层参数实时反向联动（syncLayerMirror 按 -x 重定位，与单位武器镜像同式），
   //     且为控制复杂度不引入任何阴影调整（阴影仍走原版 super.draw() 路径）；
   //   · 运行时/预览都按同一个 layer 数值排序，副本由 writeAnimSpec 展开成第二条 spec 层；
   //   · 老内容里独立的 builtin=mirror 行由 migrateBuiltinMirrorLayer 合并进炮管行。

   /** 内建底座 / 炮管所用的贴图名（就是引擎 DrawTurret.load() 认的原生槽位文件）。 */
   public static String builtinBaseName(String cn) { return cn + "-base"; }
   public static String builtinBarrelName(String cn) { return cn + "-top"; }

   /** 该层记录是否为指定内建类型。 */
   public static boolean isBuiltin(JsonValue lv, String kind) {
      return lv != null && lv.isObject() && kind.equals(lv.getString("builtin", ""));
   }

   /** 层数组里是否已有某种内建层（幂等登记用；按 child 链遍历，不依赖 size）。 */
   private static boolean hasBuiltin(JsonValue live, String kind) {
      if (live == null) return false;
      for (JsonValue e = live.child; e != null; e = e.next) {
         if (isBuiltin(e, kind)) return true;
      }
      return false;
   }

   /** 按 builtin 类型取回记录（幂等登记 / 补默认着色用；找不到返回 null）。 */
   private static JsonValue builtinRecord(JsonValue live, String kind) {
      if (live == null) return null;
      for (JsonValue e = live.child; e != null; e = e.next) {
         if (isBuiltin(e, kind)) return e;
      }
      return null;
   }

   // ===== 内建层「删除」持久化（11/7 晚）=====
   // 用户要求默认生成的分贴图与手动添加的有同样的按钮与功能，其中「删除」必须真的删掉：
   // 但 show() 每次打开都会幂等补登记内建层，若不记住删除意图，重开页面又会长回来。
   // removedBuiltins 是编辑器自己的字段（引擎忽略），只记被删掉的 builtin 类型名。
   public static boolean isBuiltinRemoved(JsonValue root, String kind) {
      JsonValue rm = root == null ? null : root.get("removedBuiltins");
      if (rm == null || kind == null || kind.isEmpty()) return false;
      for (JsonValue e = rm.child; e != null; e = e.next) {
         if (e != null && kind.equals(e.asString())) return true;
      }
      return false;
   }

   public static void markBuiltinRemoved(JsonValue root, String kind) {
      if (root == null || kind == null || kind.isEmpty() || isBuiltinRemoved(root, kind)) return;
      JsonValue rm = root.get("removedBuiltins");
      if (rm == null) {
         rm = new JsonValue(JsonValue.ValueType.array);
         root.addChild("removedBuiltins", rm);
      }
      rm.addChild(new JsonValue(kind));
      rm.size++;   // addChild 不维护 size（javap 实证）
   }

   /** 是否属于「内建层管理过」的内容：含被删光内建层的旧炮塔，仍要编译 animSpec、跳过静态烘焙。 */
   public static boolean hasManagedBuiltin(JsonValue root) {
      if (hasBuiltinLayers(root)) return true;
      JsonValue rm = root == null ? null : root.get("removedBuiltins");
      if (rm == null) return false;
      for (JsonValue e = rm.child; e != null; e = e.next) {
         if (e != null && e.asString() != null && !e.asString().isEmpty()) return true;
      }
      return false;
   }

   /** 纯数据：往层数组追加一条内建分贴图记录。 */
   private static JsonValue addBuiltinLayer(JsonValue live, String name, String builtin,
                                            float layer, boolean mirror, boolean fixed) {
      JsonValue lv = new JsonValue(JsonValue.ValueType.object);
      lv.addChild("name", new JsonValue(name));
      lv.addChild("builtin", new JsonValue(builtin));
      lv.addChild("x", new JsonValue(0.0));
      lv.addChild("y", new JsonValue(0.0));
      lv.addChild("sx", new JsonValue(1.0));
      lv.addChild("sy", new JsonValue(1.0));
      lv.addChild("rot", new JsonValue(0.0));
      lv.addChild("alpha", new JsonValue(1.0));
      // 浮点层级；缺省值就是原版锚点，用户可在输入框再改。
      lv.addChild("layer", new JsonValue((double) layer));
      if (mirror) lv.addChild("mirror", new JsonValue(true));
      if (fixed) lv.addChild("fixed", new JsonValue(true));
      live.addChild(lv);
      live.size++;   // arc JsonValue.addChild 不维护 size（javap 实证），与 addTexLayerRecord 同坑
      return lv;
   }

   /**
    * 幂等登记【两条】内建分贴图：底座 / 炮管。纯函数，可直接单测。
    * 11/7 深夜用户要求「分贴图应该自带镜像功能，和单位武器贴图一致」⇒ 镜像不再是
    * 独立的一条 builtin=mirror 记录，而是炮管行上的一个 mirror 开关（见 renderLayerRow）。
    * 勾选后由 AnimEditUI.writeAnimSpec 展开成第二条 spec 层：运行时 AnimWall.parseSpec
    * 自动把它 Y 轴翻转，WeaponRuntime 也自动多出一门独立武器 ⇒ 不新增任何 UI 行数。
    * @param baseExists -base.png 是否存在；@param topExists -top.png 是否存在
    *   · 新建炮塔：两者都传 true（文件马上由 generateTurretParts 生成）；
    *   · 打开旧炮塔：只登记实际存在的贴图。没贴图的槽位继续交给引擎原版槽位/回退
    *     （DrawTurret.load 会回退 block-<size>），不会因为凭空多一条空层而让底座消失 ⇒ 零回归。
    * 返回新增条数；已存在同类型记录时不重复添加，也不会在每次 refreshLayers 时叠加。
    * 用户点「删除」后 kind 会记进 root.removedBuiltins ⇒ 下次打开不会又把删掉的层补回来。
    * 炮管缺省开镜像 + mirrorTint（原版 duo 明暗双色）；已有值（含用户关掉的 false）一律不覆盖。
    */
   public static int ensureBuiltinTurretLayers(JsonValue root, String cn, boolean baseExists, boolean topExists) {
      if (root == null || cn == null || cn.isEmpty()) return 0;
      JsonValue live = root.get("texLayers");
      if (live == null) {
         live = new JsonValue(JsonValue.ValueType.array);
         root.addChild("texLayers", live);
      }
      int added = 0;
      if (baseExists && !isBuiltinRemoved(root, AnimWall.BUILTIN_BASE)
         && !hasBuiltin(live, AnimWall.BUILTIN_BASE)) {
         addBuiltinLayer(live, builtinBaseName(cn), AnimWall.BUILTIN_BASE,
            AnimWall.LVL_BASE, false, true);
         added++;
      }
      if (topExists) {
         JsonValue barrel = builtinRecord(live, AnimWall.BUILTIN_BARREL);
         if (!isBuiltinRemoved(root, AnimWall.BUILTIN_BARREL) && barrel == null) {
            barrel = addBuiltinLayer(live, builtinBarrelName(cn), AnimWall.BUILTIN_BARREL,
               AnimWall.LVL_BARREL, false, false);
            added++;
         }
         if (barrel != null) {
            // 缺省开启镜像；曾手动删过旧「炮管·镜像」行的内容保留「不镜像」的意图。
            if (barrel.get("mirror") == null && !isBuiltinRemoved(root, AnimWall.BUILTIN_MIRROR)) {
               barrel.addChild("mirror", new JsonValue(true));
            }
            if (barrel.get("mirrorTint") == null) {
               barrel.addChild("mirrorTint", new JsonValue(AnimWall.DEFAULT_MIRROR_TINT));
            }
         }
      }
      return added;
   }

   // ======================= 钻头内建分贴图（11/8：旋转钻头/顶部覆盖/外延发热/矿物图标 并入分贴图）=======================
   /**
    * 幂等登记【四条】钻头内建分贴图：rotator / top / rim / item。
    * 与炮塔底座/炮管同路：登记成 texLayers 的普通记录（带 builtin 标记），统一进「多贴图（合成层）」列表，
    * 用户可像炮管一样自由改 x/y/sx/sy/rot/层级/动画。
    * 零回归：只有当对应贴图文件确实存在时才登记，缺文件时引擎会回退（ContentRegions.loadRegions 找不到
    * 就画 error 贴图）；若凭空建一条空层，反而让该部件显示残缺。贴图由 ensureDrillSprites 打开时按原版补齐。
    * 用户点「删除」后 kind 记进 root.removedBuiltins ⇒ 下次打开不再补回。
    */
   public static int ensureBuiltinDrillLayers(JsonValue root, String cn) {
      if (root == null || cn == null || cn.isEmpty()) return 0;
      JsonValue live = root.get("texLayers");
      if (live == null) {
         live = new JsonValue(JsonValue.ValueType.array);
         root.addChild("texLayers", live);
      }
      int added = 0;
      try {
         Path sd = spriteOutDir();
         added += registerDrillPart(live, root, sd, cn, "-rotator", AnimWall.BUILTIN_ROTATOR, AnimWall.LVL_DRILL_ROTATOR);
         added += registerDrillPart(live, root, sd, cn, "-top", AnimWall.BUILTIN_TOP, AnimWall.LVL_DRILL_TOP);
         added += registerDrillPart(live, root, sd, cn, "-rim", AnimWall.BUILTIN_RIM, AnimWall.LVL_DRILL_RIM);
         added += registerDrillPart(live, root, sd, cn, "-item", AnimWall.BUILTIN_ITEM, AnimWall.LVL_DRILL_ITEM);
      } catch (Throwable ignored) {
      }
      return added;
   }

   private static int registerDrillPart(JsonValue live, JsonValue root, Path sd, String cn, String suffix, String kind, float layer) {
      if (isBuiltinRemoved(root, kind) || hasBuiltin(live, kind)) return 0;
      if (!Files.isRegularFile(sd.resolve(cn + suffix + ".png"))) return 0;
      addBuiltinLayer(live, cn + suffix, kind, layer, false, false);
      return 1;
   }

   /**
    * 11/12：质量驱动器 -base 并入「多贴图（合成层）」——幂等登记内建底座分贴图
    * （BUILTIN_BASE, LVL_BASE, fixed），用户可像炮塔底座一样自由编辑位置/缩放/旋转/层级/动画。
    * 与炮塔底座同路：只在 -base.png 真实存在时登记（缺文件时引擎会回退 block-&lt;size&gt; 画底座，
    * 若凭空建一条找不到的 base 层并屏蔽引擎 base，底座就会消失 ⇒ 必须按文件判断）。
    * 用户点「删除」后 kind 记进 root.removedBuiltins ⇒ 下次打开不会又把删掉的层补回来。
    * 返回新增条数；已存在同类型记录时不重复添加。
    */
   public static int ensureBuiltinMassDriverLayers(JsonValue root, String cn, boolean baseExists) {
      if (root == null || cn == null || cn.isEmpty()) return 0;
      JsonValue live = root.get("texLayers");
      if (live == null) {
         live = new JsonValue(JsonValue.ValueType.array);
         root.addChild("texLayers", live);
      }
      int added = 0;
      if (baseExists && !isBuiltinRemoved(root, AnimWall.BUILTIN_BASE)
         && !hasBuiltin(live, AnimWall.BUILTIN_BASE)) {
         addBuiltinLayer(live, builtinBaseName(cn), AnimWall.BUILTIN_BASE,
            AnimWall.LVL_BASE, false, true);
         added++;
      }
      return added;
   }

   // ==================== 11/13 水导管：10 张引擎瓦片并入合成层 + 主体图合成 ====================
   /*
    * 引擎事实（CFR 反编译 Conduit.java / ContentRegions.java 实证，非推测）：
    *  - Conduit 的 10 张瓦片是 <name>-bottom-0..4（botRegions，缺图回退 conduit-bottom-N）与
    *    <name>-top-0..4（topRegions，无回退）。它们由 Autotiler 按四周连通形状【择一张】画，
    *    不是叠加层 —— 所以合成层列表里这 10 条只作「编辑 / 导入原版 / 动画 / 删除」的可编辑记录，
    *    画布不叠画（见 drawTexLayerGroup 的 isConduitTileKind 跳过），主体图另行合成。
    *  - 原版图标 = conduit-bottom 上叠 topRegions[0]（Conduit.icons()），故主体图按此合成。
    */

   /** 瓦片层 kind 前缀（kind = 前缀 + 形态序号 0..4，如 conduit-top-3）。 */
   public static final String KIND_CONDUIT_TOP = "conduit-top-";
   public static final String KIND_CONDUIT_BOTTOM = "conduit-bottom-";

   /** 是否为水导管的「引擎瓦片」内建层（互斥候选，画布不叠加、层级只决定列表顺序）。 */
   public static boolean isConduitTileKind(String kind) {
      return kind != null && (kind.startsWith(KIND_CONDUIT_TOP) || kind.startsWith(KIND_CONDUIT_BOTTOM));
   }

   /** 瓦片类型的中文名（列表里显示）。 */
   private static String conduitTileLabel(String kind) {
      if (kind == null || kind.isEmpty()) return "分贴图";
      if (kind.startsWith(KIND_CONDUIT_TOP)) {
         return "管顶 形态" + kind.substring(KIND_CONDUIT_TOP.length());
      }
      if (kind.startsWith(KIND_CONDUIT_BOTTOM)) {
         return "管底 形态" + kind.substring(KIND_CONDUIT_BOTTOM.length());
      }
      return "分贴图";
   }

   /** 该内容是否是水导管（Conduit 一族）。 */
   private static boolean isConduitContent() {
      return "Conduit".equals(BlockSpriteGroups.simpleType(root.getString("type", "")));
   }

   /**
    * 幂等登记水导管的 10 条内建分贴图（-bottom-0..4 → 层级 -1 / -top-0..4 → 层级 +1）。
    * 纯数据、可直接单测：不检查文件是否存在（贴图由 ensureSpriteGroup 在同一流程里成套生成，
    * 缺图时该行缩略图为空、画布不叠画 ⇒ 零崩溃）。用户点「删除」后 kind 进 removedBuiltins，不再补回。
    * 返回新增条数。
    */
   public static int ensureBuiltinConduitLayers(JsonValue root, String cn) {
      if (root == null || cn == null || cn.isEmpty()) return 0;
      JsonValue live = root.get("texLayers");
      if (live == null) {
         live = new JsonValue(JsonValue.ValueType.array);
         root.addChild("texLayers", live);
      }
      int added = 0;
      // 管底先登记（层级 -1，引擎先画 bottom 再画 top；列表按层级升序 ⇒ 管底在上、管顶在下，与绘制顺序一致）
      for (int i = 0; i < 5; i++) {
         String kindB = KIND_CONDUIT_BOTTOM + i;
         if (!isBuiltinRemoved(root, kindB) && !hasBuiltin(live, kindB)) {
            addBuiltinLayer(live, cn + "-bottom-" + i, kindB, AnimWall.LVL_BASE, false, true);
            added++;
         }
      }
      for (int i = 0; i < 5; i++) {
         String kindT = KIND_CONDUIT_TOP + i;
         if (!isBuiltinRemoved(root, kindT) && !hasBuiltin(live, kindT)) {
            addBuiltinLayer(live, cn + "-top-" + i, kindT, AnimWall.LVL_BARREL, false, true);
            added++;
         }
      }
      return added;
   }

   /**
    * 把多张原版 region 按「自底向顶」alpha 混合成一张主体贴图 <name>.png（水导管用）。
    * 与 GenSampleTex 的 single-import 路径互斥：这是新的落图路径，不经过 PaintUI 的 vanilla 导入。
    * @param parts 原版 region 名，parts[0] 是底层，其后逐层叠加
    */
   public static boolean writeCompositeMainTex(ModState var0, String sub, String cn, String[] parts) {
      if (parts == null || parts.length == 0 || cn == null || cn.isEmpty()) return false;
      Path dir;
      try {
         dir = ModManager.projectRoot(var0).resolve("sprites");
         if (sub != null && !sub.isEmpty()) dir = dir.resolve(sub);
         Files.createDirectories(dir);
      } catch (Throwable t) {
         return false;
      }
      return writeCompositeTo(dir.resolve(cn + ".png"), parts);
   }

   /** 合成并写到指定 png 路径（新建内容与老内容自愈共用同一条落图逻辑）。 */
   public static boolean writeCompositeTo(Path target, String[] parts) {
      if (target == null || parts == null || parts.length == 0) return false;
      Pixmap out = null;
      try {
         Pixmap base = PaintUI.vanillaPixmap(parts[0]);
         if (base == null) return false;
         int w = base.getWidth(), h = base.getHeight();
         out = new Pixmap(w, h);
         // 底层直接整块拷贝（不用 drawPixmap：逐字节最可控，避免混合语义差异）
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               out.setRaw(x, y, base.getRaw(x, y));
            }
         }
         base.dispose();
         for (int i = 1; i < parts.length; i++) {
            Pixmap top = PaintUI.vanillaPixmap(parts[i]);
            if (top == null) continue;
            // 已现成的 alpha 混合叠图（烘焙同源）：dx/dy=0、不缩放不旋转、alpha=1
            layerOver(out, top, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 1.0F);
            top.dispose();
         }
         PixmapIO.writePng(new Fi(target.toFile()), out);
         return true;
      } catch (Throwable t) {
         arc.util.Log.err("[writeCompositeTo] " + t);
         return false;
      } finally {
         if (out != null) out.dispose();
      }
   }

   /**
    * 老内容自愈：把「还是旧平底默认图」的主体贴图换成合成图（原版普通运输导管外观）。
    * 只在该 png 与 conduit-bottom 逐像素完全一致（＝用户没画过）时才替换；用户改过的一律不碰。
    * 幂等：替换后不再是 conduit-bottom，重复调用直接返回 false。返回是否替换。
    */
   public static boolean repairConduitMainTex(ModState var0, String sub, String cn) {
      if (cn == null || cn.isEmpty()) return false;
      try {
         // 用与预览/编辑同一套查找规则（子目录 → sprites 根 → 带 mod 前缀）：不猜路径，
         // 避免把合成图写到另一份同名文件上（那样面板里看到的还是旧平底图）。
         Path main = findSpriteIn(ModManager.projectRoot(var0).resolve("sprites"), cn, sub,
            var0 == null ? "" : var0.name);
         if (main == null || !Files.isRegularFile(main)) return false;
         Pixmap cur = new Pixmap(new Fi(main.toFile()));
         Pixmap flat = PaintUI.vanillaPixmap("conduit-bottom");
         boolean same = flat != null
            && cur.getWidth() == flat.getWidth() && cur.getHeight() == flat.getHeight();
         if (same) {
            int w = cur.getWidth(), h = cur.getHeight();
            for (int y = 0; y < h && same; y++) {
               for (int x = 0; x < w; x++) {
                  if (cur.getRaw(x, y) != flat.getRaw(x, y)) { same = false; break; }
               }
            }
         }
         cur.dispose();
         if (flat != null) flat.dispose();
         // 就地写回同一路径（与总体预览/编辑器读取的是同一份文件）
         return same && writeCompositeTo(main, new String[]{"conduit-bottom", "conduit-top-0"});
      } catch (Throwable t) {
         return false;
      }
   }

   /** 钻头贴图自愈：老内容/上一版工具只生成了主体，缺 -rotator/-top/-rim/-item ⇒ 按原版补齐（用户已画的图不覆盖）。 */
   private static void ensureDrillSprites() {
      String cn = contentName();
      boolean wantRim = root.getBoolean("drawRim", false);
      try {
         Path sdir = spriteOutDir();
         boolean groupMissing = !Files.isRegularFile(sdir.resolve(cn + "-rotator.png"))
            && !Files.isRegularFile(sdir.resolve(cn + "-top.png"));
         if (groupMissing) {
            String vanilla = drillVanillaForSize(Math.max(1, root.getInt("size", 2)));
            int healed = generateDrillParts(ModManager.projectRoot(mod), spriteSubDir(), cn, vanilla, wantRim);
            if (healed > 0) arc.util.Log.info("[Drill] 已按原版 " + vanilla + " 补齐 " + healed + " 张贴图: " + cn);
         } else if (wantRim) {
            ensureDrillRim(ModManager.projectRoot(mod), spriteSubDir(), cn);
         }
      } catch (Throwable ignored) {
      }
   }

   /**
    * 老内容迁移：把上一版独立的一条 builtin=mirror 记录合并进炮管行的 mirror 开关。
    * 用户选择「移除独立镜像行，改用炮管行开关」，但不能丢掉老项目里已调好的
    * tint / 层级 / 武器设置 ⇒ 分别转存成炮管行的 mirrorTint / mirrorLayer / mirrorWeapon，
    * 由 writeAnimSpec 展开镜像副本时使用。纯函数、幂等、可直接单测。
    * 边界：炮管行被删过时，直接把这条镜像记录改造成炮管行（仍只有一条炮管记录）。
    */
   public static int migrateBuiltinMirrorLayer(JsonValue root) {
      if (root == null) return 0;
      JsonValue live = root.get("texLayers");
      if (live == null) return 0;
      int idx = -1, i = 0;
      JsonValue mirror = null;
      for (JsonValue e = live.child; e != null; e = e.next, i++) {
         if (e != null && isBuiltin(e, AnimWall.BUILTIN_MIRROR)) {
            mirror = e;
            idx = i;
            break;
         }
      }
      if (mirror == null) return 0;
      JsonValue barrel = builtinRecord(live, AnimWall.BUILTIN_BARREL);
      boolean removed = isBuiltinRemoved(root, AnimWall.BUILTIN_MIRROR);
      boolean converted = barrel == null;
      if (converted) {
         mirror.remove("builtin");
         mirror.addChild("builtin", new JsonValue(AnimWall.BUILTIN_BARREL));
         barrel = mirror;
      }
      // mirror 字段在新语义下 = 「本层自动画一份 Y 轴镜像副本」；老记录里的同名 true 恰好同义，
      // 但用户曾删过镜像层时必须显式关掉。
      if (barrel.get("mirror") == null || (converted && removed)) {
         if (barrel.get("mirror") != null) barrel.remove("mirror");
         barrel.addChild("mirror", new JsonValue(!removed));
      }
      if (barrel.get("mirrorTint") == null) {
         String t = mirror.getString("tint", "");
         barrel.addChild("mirrorTint",
            new JsonValue(t.isEmpty() ? AnimWall.DEFAULT_MIRROR_TINT : t));
      }
      if (barrel.get("mirrorLayer") == null && mirror.get("layer") != null) {
         barrel.addChild("mirrorLayer", new JsonValue(mirror.getFloat("layer")));
      }
      JsonValue mw = mirror.get("weapon");
      if (mw != null && barrel.get("mirrorWeapon") == null) {
         barrel.addChild("mirrorWeapon", new JsonReader().parse(mw.toJson(OutputType.json)));
      }
      if (!converted) {
         live.remove(idx);   // 删除独立的镜像行，列表只剩 底座 / 炮管
      } else {
         // 改造路径：清掉属于「镜像侧」的老字段，别让它们变成源层的设置
         barrel.remove("tint");
         barrel.remove("weapon");
      }
      return 1;
   }

   /** root 里是否有内建分贴图（决定运行时是否切到统一层级绘制路径 / 是否编译 animSpec）。 */
   public static boolean hasBuiltinLayers(JsonValue root) {
      JsonValue live = root == null ? null : root.get("texLayers");
      if (live == null) return false;
      for (JsonValue e = live.child; e != null; e = e.next) {
         if (e != null && e.isObject() && !e.getString("builtin", "").isEmpty()) return true;
      }
      return false;
   }

   /** 内建层的可读名字（列表里显示，代替冗长的文件名）。 */
   private static String builtinLabel(JsonValue lv) {
      String k = lv.getString("builtin", "");
      // 11/13 水导管：10 张引擎瓦片各自一条，标签带形态序号（管顶 形态0..4 / 管底 形态0..4）
      if (isConduitTileKind(k)) return conduitTileLabel(k);
      return switch (k) {
         case "base" -> "底座";
         case "barrel" -> "炮管";
         case "mirror" -> "炮管·镜像";
         case "rotator" -> "旋转钻头";
         case "top" -> "顶部覆盖";
         case "rim" -> "外延发热";
         case "item" -> "矿物图标";
         default -> "分贴图";
      };
   }

   /**
    * 纯数据：从零（root 上根本没有 texLayers）或已有层数组追加一个新层，返回新层对象。
    * 不触碰任何 UI，可在 SimPlayTest 里直接断言「新建炮塔点 + 后数据确实多了一层」。
    * 每次都从 root 重新取数组：删空后 save() 若使旧数组游离，捕获的引用会把新层写进无效对象。
    * 层号取现有最大值 +1：删除中间层后直接用 size+1 会与残留层重名。
    */
   public static JsonValue addTexLayerRecord(JsonValue root, String contentName) {
      JsonValue live = root.get("texLayers");
      if (live == null) {
         live = new JsonValue(JsonValue.ValueType.array);
         root.addChild("texLayers", live);
      }
      String prefix = contentName + "-layer";
      int maxIdx = 0;
      for (JsonValue ex : live) {
         if (ex == null) continue;
         String en = ex.getString("name", "");
         if (en.startsWith(prefix)) {
            try {
               int v = Integer.parseInt(en.substring(prefix.length()).trim());
               if (v > maxIdx) maxIdx = v;
            } catch (Exception ignored) {}
         }
      }
      int newIdx = maxIdx + 1;
      JsonValue lv = new JsonValue(JsonValue.ValueType.object);
      lv.addChild("name", new JsonValue(prefix + newIdx));
      lv.addChild("x", new JsonValue(0.0));
      lv.addChild("y", new JsonValue(0.0));
      lv.addChild("sx", new JsonValue(1.0));
      lv.addChild("sy", new JsonValue(1.0));
      lv.addChild("rot", new JsonValue(0.0));
      lv.addChild("alpha", new JsonValue(1.0));
      // 层级用浮点（统一层级轴）：默认取"现有最大层级 +1" ⇒ 落在主体(0)之上。
      // 用户可改成任意小数/负数（如 -0.5 = 介于底座(-1)与主体(0)之间）。
      lv.addChild("layer", new JsonValue((double)newIdx));
      live.addChild(lv);
      // javap 实证：arc JsonValue.addChild(JsonValue) 只挂 child/next 链，字节码里【没有】putfield size；
      // 而 remove(int) 末尾会 size--；JsonIterator 按 child 链遍历。因此新建空数组加层后 size 仍是 0，
      // renderTexLayers 的「layers.size == 0」会误判成无合成层并提前 return —— 这正是
      // 「炮塔从零开始增加分贴图不能实时刷新」的根因（保存后重开由 JsonReader 重建 size 才显示）。
      // 这里手动 ++ 与 remove(int) 的 -- 配对，保证内存态 size 与链表一致。
      live.size++;
      return lv;
   }

   /** 层级数值 → 文本：整数显示 "2"，小数显示 "-0.5"（去掉多余的 .0）。 */
   static String layerNumText(float v) {
      if (v == (long)v && !Float.isInfinite(v)) {
         return Long.toString((long)v);
      }
      return Float.toString(v);
   }

   /**
    * 新建"炮管"分贴图层（层级 = LVL_BARREL = +1）。
    *
    * 引擎事实（javap -p + Mindustry.jar 源码双重实证）：
    *  - DrawTurret.load() 依次找 <name>-base → <name>-top 两个独立 region；
    *    原版炮塔没有 -base（回退 block-<size>），也没有 -top（top 只在部分方块上存在）。
    *  - DrawTurret.draw() 先画 base（固定不旋转），再 drawTurret()。
    *  - DrawTurret.drawTurret() 内部依次 region(主体) → liquid → top(炮管)，
    *    mod 的 DrawTurretBarrel.drawTurret() 沿用同一顺序 ⇒ 【炮管在主体之上】。
    *    用户最终确认"用原版的顺序"，故 LVL_BARREL = +1（不是负数）。
    *  - 原版 duo（双管炮塔）另用 RegionPart("-barrel-l"/"-barrel-r") 且 under=true 画炮管，
    *    那是原版自己的特殊画法，不改变 -top 槽位在主体之上的通用层序。
    *
    * 因此这里创建的是【合成层】(texLayers) 条目，层级默认 LVL_BARREL(=+1，主体之上)，
    * 用户可在层级框里改成任意小数（例如 -0.5 = 底座与主体之间），实现"炮管从炮身后面伸出"。
    * 贴图文件写 <name>-layerN.png（与 addTexLayerRecord 的命名一致，落在 sprites/<sub>/）。
    */
   public static JsonValue addBarrelLayerRecord(JsonValue root, String contentName) {
      JsonValue live = root.get("texLayers");
      if (live == null) {
         live = new JsonValue(JsonValue.ValueType.array);
         root.addChild("texLayers", live);
      }
      // 层名沿用 -layerN 约定，N 取现有最大值 +1（删除中间层后不重名）
      String prefix = contentName + "-layer";
      int maxIdx = 0;
      for (JsonValue ex : live) {
         if (ex == null) continue;
         String en = ex.getString("name", "");
         if (en.startsWith(prefix)) {
            try {
               int v = Integer.parseInt(en.substring(prefix.length()).trim());
               if (v > maxIdx) maxIdx = v;
            } catch (Exception ignored) {}
         }
      }
      int newIdx = maxIdx + 1;
      JsonValue lv = new JsonValue(JsonValue.ValueType.object);
      lv.addChild("name", new JsonValue(prefix + newIdx));
      lv.addChild("x", new JsonValue(0.0));
      lv.addChild("y", new JsonValue(0.0));
      lv.addChild("sx", new JsonValue(1.0));
      lv.addChild("sy", new JsonValue(1.0));
      lv.addChild("rot", new JsonValue(0.0));
      lv.addChild("alpha", new JsonValue(1.0));
      lv.addChild("layer", new JsonValue((double)LVL_BARREL));
      live.addChild(lv);
      live.size++;   // 与 addTexLayerRecord 同：addChild 不维护 size（javap 实证）
      return lv;
   }

   /**
    * 画布上绘制一组合成层（按统一层级轴分段，与运行时 DrawTurretBarrel/AnimWall 完全同序）。
    * @param band 0=主体之下（层级&lt;0） 1=主体之上（层级&gt;=0，旧两段用法保留）
    *             2=主体之上·炮管之下（0&lt;=层级&lt;1） 3=炮管之上（层级&gt;=1）
    *
    * 统一层级轴（浮点，数值越大越靠上/后绘制），锚点取原版 DrawTurret 实测位置：
    *   底座(-1) → 主体(0) → 炮管(+1)；用户可在两级之间填任意小数插入。
    * 同层级按数组下标稳定排序（sortedLayers 用稳定排序），保证先后确定。
    */
   private static void drawTexLayerGroup(arc.scene.ui.layout.WidgetGroup grp, JsonValue layers, float disp, int band) {
      if (layers == null) return;
      for (JsonValue lv : sortedLayers(layers)) {
         String nm = lv.getString("name", "");
         if (nm.isEmpty()) {
            continue;
         }
         // 11/13 水导管瓦片：这 10 张瓦片是 Autotiler 按四周连通形状【择一张】画的互斥候选
         //（引擎按文件名加载 <name>-bottom-N / <name>-top-N），当叠加层画出来就是 10 张管件糊在一起。
         // 画布只画「主体合成图（= 原版普通运输的导管外观）+ 用户自建层」，瓦片行仅作可编辑记录。
         if (isConduitTileKind(lv.getString("builtin", ""))) continue;
         // 分段判定：0 → 层级<0；1 → 层级>=0；2 → 0<=层级<1；3 → 层级>=1
         // 缺省必须与 AnimWall.parseSpec / AnimEditUI.writeAnimSpec 一致（LVL_DEFAULT=炮管之上）。
         // 早期 spec 没有 layer 字段时运行时是"所有层最后画"，若这里用 0.0 会把旧内容
         // 画成"主体之上·炮管之下" ⇒ 预览与游玩不同源。
         float lvl = lv.getFloat("layer", AnimWall.LVL_DEFAULT);
         boolean want;
         switch (band) {
            case 0: want = lvl < 0.0F; break;
            case 2: want = lvl >= 0.0F && lvl < 1.0F; break;
            case 3: want = lvl >= 1.0F; break;
            default: want = lvl >= 0.0F; break;
         }
         if (!want) {
            continue;
         }
         Path lp = findSpriteFile(nm);
         if (lp == null) {
            continue;
         }
         try {
            Pixmap lpix = new Pixmap(new Fi(lp.toFile()));
            float lw = lpix.getWidth() * lv.getFloat("sx", 1.0F) * disp;
            float lh = lpix.getHeight() * lv.getFloat("sy", 1.0F) * disp;
            final float pw = lpix.getWidth(), ph = lpix.getHeight();
            lpix.dispose();
            // 传磁盘路径作为 override：addTexImage 默认先查 Core.atlas，atlas 里若残留上次打包的
            // 同名旧 region 会遮蔽刚写盘的层贴图（旧注释「不依赖 atlas」与代码不符），必须强制磁盘优先。
            float cx = 160.0F + lv.getFloat("x", 0.0F) * disp;
            float cy = 160.0F + lv.getFloat("y", 0.0F) * disp;
            boolean legacyMirrorRow = AnimWall.BUILTIN_MIRROR.equals(lv.getString("builtin", ""));
            float rot = lv.getFloat("rot", 0.0F);
            float[] tint = AnimWall.parseTint(lv.getString("tint", ""));
            // 老 builtin=mirror 记录（还没迁移时）：本层自身就是翻转图，保持旧行为零回归。
            Image li = legacyMirrorRow
               ? addTexImageMirrored(grp, lp, (int) lw, (int) lh, cx, cy)
               : addTexImage(grp, nm, (int) lw, (int) lh, cx, cy, lp);
            // 11/8 钻头外延发热：预览里要用加法混合才像热辉光
            //（普通混合 = 一圈不透明橙黄贴纸，用户反馈「热辉光不正确」）。
            // 把 rim 层的 Image 换成 GlowImage：编辑态与播放态都走 additive，
            // 与运行时 AnimWall.drawDrillLayer 的 rim 分支（Blending.additive）同源。
            if (li != null && AnimWall.BUILTIN_RIM.equals(lv.getString("builtin", ""))) {
               li = toGlowImage(grp, li);
            }
            if (li != null) {
               // 乘法着色：与 AnimWall.parseSpec / DrawTurretBarrel.drawBand / 行缩略图同源。
               li.setColor(tint[0], tint[1], tint[2], 1.0F);
               // rim 是「发光层」：静态编辑时也按加法混合 + 冷机底光显示（与进图完全一致），
               // 否则编辑器里会是一圈不透明橙黄贴纸、进图又变成发光，两处不同源。
               if (li instanceof GlowImage) {
                  ((GlowImage) li).glow = true;
                  float la = lv.getFloat("alpha", 1.0F);
                  li.setColor(tint[0] * AnimWall.rimHeatMix(DRILL_HEAT_R), tint[1] * AnimWall.rimHeatMix(DRILL_HEAT_G),
                     tint[2] * AnimWall.rimHeatMix(DRILL_HEAT_B), AnimWall.RIM_IDLE_ALPHA * la);
               }
               li.setOrigin(li.getWidth() / 2.0F, li.getHeight() / 2.0F); // 中心锚定（原 setOrigin(8)=左边中点，rot≠0 会甩）
               li.setRotation(rot);
               lyrImgs.add(li);
               lyrData.add(lv);
               lyrBaseSize.add(new float[]{pw, ph});
            }
            // 11/7 深夜：mirror 开关 ⇒ 同一张贴图的 Y 轴镜像副本（不新增 UI 行）。
            // 与 writeAnimSpec 展开的第二条 spec 层完全同源：x 取反、rot 取反、mirrorTint 着色。
            // 11/8：副本登记进 lyrMirrorImgs（按 JsonValue 引用），之后源层改 x/y/sx/sy/rot 时
            // 由 syncLayerMirror 实时按 -x 重定位 ⇒ 与单位武器 previewScreenPosMirror 一样反向移动。
            // 副本不进 lyrImgs/lyrData（不可选中、不可单独拖），也不做任何阴影调整：阴影仍由
            // 原版 super.draw() 路径统一绘制，镜像只负责贴图翻转与坐标镜像。
            if (!legacyMirrorRow && lv.getBoolean("mirror", false)) {
               float mlv = lv.getFloat("mirrorLayer", lvl);
               boolean mwant = switch (band) {
                  case 0 -> mlv < 0.0F;
                  case 2 -> mlv >= 0.0F && mlv < 1.0F;
                  case 3 -> mlv >= 1.0F;
                  default -> mlv >= 0.0F;
               };
               if (mwant) {
                  float mcx = mirrorX(lv.getFloat("x", 0.0F), disp);
                  Image mi = addTexImageMirrored(grp, lp, (int) lw, (int) lh, mcx, cy);
                  if (mi != null) {
                     // 镜像炮管靠 mirrorTint 从亮铜压成原版暗铜 ⇒ 预览里一暗一亮两根。
                     float[] mt = AnimWall.parseTint(lv.getString("mirrorTint", ""));
                     mi.setColor(mt[0], mt[1], mt[2], 1.0F);
                     mi.setOrigin(mi.getWidth() / 2.0F, mi.getHeight() / 2.0F);
                     mi.setRotation(-rot);
                     lyrMirrorImgs.put(lv, mi);
                  }
               }
            }
         } catch (Exception e) {
         }
      }
   }

   // ==================== 11/7：分贴图「武器」参数（每个生成的层各一个按钮，点击另起数行展开） ====================
   /*
    * 引擎事实（javap -p 实证，非推测）：
    *  - 炮塔类链 BaseTurret / ReloadTurret / Turret 提供 range/reload/rotateSpeed/inaccuracy/recoil/
    *    recoilTime/shake/shootCone/shootX/shootY/xRand/minRange/velocityRnd/predictTarget/maxAmmo/
    *    ammoPerShot/targetAir/targetGround…（content json 顶层键）。
    *  - 单位武器 mindustry.type.Weapon 与上述炮塔类链的【交集】= 单位武器参数里炮塔同样支持的字段：
    *    recoils/recoilPow/cooldownTime/extraVelocity/extraLife/lifeRnd/minWarmup/shootWarmupSpeed/
    *    linearWarmup/soundPitchMin/soundPitchMax/shootSoundVolume/alwaysShooting/targetInterval/shoot…
    *  - 单位武器【独有】字段 mirror / x / y / bullet / continuous / rotate / top / autoTarget / flipSprite …
    *    在 Turret 类上不存在，写进炮塔 json 会被游戏静默忽略（TemplateCheck 也会报"字段不存在"），
    *    因此刻意不列入。标准炮塔没有 weapons 字段，故这些参数写入 content json 顶层，各层按钮展开同一份。
    *  - shoot 是 ShootPattern 对象（Turret 与 Weapon 都有），基础字段 shots/firstShotDelay/shotDelay；
    *    子类字段（如 ShootAlternate.spread）不通用，不在此暴露，避免写出与 json 中 type 不匹配的键。
    */
   /** 炮塔开火参数：写 content json 顶层，全部存在于 Turret 类链。 */
   public static final String[] WEAPON_TURRET_KEYS = {
      "range", "reload", "inaccuracy", "recoil", "recoilTime", "shake", "shootCone",
      "rotateSpeed", "shootX", "shootY", "xRand", "minRange", "velocityRnd",
      "predictTarget", "maxAmmo", "ammoPerShot", "targetAir", "targetGround"
   };
   /** 单位武器 Weapon 与炮塔 Turret 的共有字段（javap 交集），即「单位武器参数里炮塔也能用」的部分。 */
   public static final String[] WEAPON_UNIT_SHARED_KEYS = {
      "recoils", "recoilPow", "cooldownTime", "extraVelocity", "extraLife", "lifeRnd",
      "minWarmup", "shootWarmupSpeed", "linearWarmup", "soundPitchMin", "soundPitchMax",
      "shootSoundVolume", "alwaysShooting", "targetInterval"
   };
   /** 射击模式 shoot 的 ShootPattern 基础字段（嵌套键，写法 "shoot.<子键>"）。 */
   public static final String[] WEAPON_SHOOT_KEYS = {
      "shoot.shots", "shoot.firstShotDelay", "shoot.shotDelay"
   };
   // === 11/7 多武器：每个分贴图层可各自声明一门独立武器（texLayers[i].weapon）===
   /** 独立武器的可编辑字段；与 AnimEditUI.buildLayerWeaponSpec / TurretBarrel.WeaponDef 一一对应。 */
   public static final String[] LAYER_WEAPON_KEYS = {
      "ammo", "reload", "shots", "fireX", "fireY", "mirror", "ammoPerShot", "resource"
   };
   /**
    * 11/7 全参数独立：每门武器（层武器 / 独立列表武器）携带完整武器参数集，对齐单位 Weapon。
    * 之前「全炮塔共用」的 35 个炮塔开火/单位武器参数，现在全部下放到每个武器节点，按门独立。
    * 分组仅用于 UI 排版，键集合互不重叠、并集即 WEAPON_FULL_KEYS。
    */
   public static final String[] WEAPON_FULL_CONSUME = { "resource", "ammoPerShot" };
   public static final String[] WEAPON_FULL_FIRE    = { "ammo", "reload", "shots", "fireX", "fireY", "mirror" };
   public static final String[] WEAPON_FULL_SHOOT   = { "firstShotDelay", "shotDelay" };
   public static final String[] WEAPON_FULL_ACCURACY= { "inaccuracy","recoil","recoils","recoilTime","recoilPow","shake","shootCone","shootX","shootY","xRand","velocityRnd","predictTarget" };
   public static final String[] WEAPON_FULL_SPIN    = { "rotateSpeed","minWarmup","shootWarmupSpeed","linearWarmup","cooldownTime","aimChangeSpeed","rotationLimit","baseRotation","alternate","ignoreRotation" };
   public static final String[] WEAPON_FULL_TARGET  = { "range","minRange","maxAmmo","targetAir","targetGround","targetInterval","alwaysShooting","noAttack" };
   public static final String[] WEAPON_FULL_TRAJ    = { "extraVelocity","extraLife","lifeRnd","minShootVelocity","maxShootVelocity" };
   public static final String[] WEAPON_FULL_SOUND   = { "soundPitchMin","soundPitchMax","shootSoundVolume" };
   public static final String[] WEAPON_FULL_CONT    = { "continuous","alwaysContinuous","top" };
   public static final String[] WEAPON_FULL_KEYS = {
      "resource","ammoPerShot",
      "ammo","reload","shots","fireX","fireY","mirror","firstShotDelay","shotDelay",
      "inaccuracy","recoil","recoils","recoilTime","recoilPow","shake","shootCone","shootX","shootY","xRand","velocityRnd","predictTarget",
      "rotateSpeed","minWarmup","shootWarmupSpeed","linearWarmup","cooldownTime","aimChangeSpeed","rotationLimit","baseRotation","alternate","ignoreRotation",
      "range","minRange","maxAmmo","targetAir","targetGround","targetInterval","alwaysShooting","noAttack",
      "extraVelocity","extraLife","lifeRnd","minShootVelocity","maxShootVelocity",
      "soundPitchMin","soundPitchMax","shootSoundVolume",
      "continuous","alwaysContinuous","top"
   };
   /** 11/7 扩：不绑定分贴图的独立武器列表（texWeapons[]），字段与层武器完全一致（全参数集）。 */
   public static final String[] WEAPON_LIST_KEYS = WEAPON_FULL_KEYS;
   /**
    * 11/7 UI 合并：每个分贴图下的「射击系列」合并为两块 + 射击模式已有的三个字段。
    * 纯常量、可单测；字段仍来自 LAYER_WEAPON_KEYS，不新增 json 键、不改写入链。
    */
   public static final String[] WEAPON_CONSUME_KEYS = { "resource", "ammoPerShot" };
   /**
    * 11/8：射出（弹药）块只保留 弹种/装填/每次发数。
    *  · fireX/fireY 移到独立的「开火点 Fire Point」块（WEAPON_FIREPOINT_KEYS）；
    *  · 「左右镜像」复选框从层武器 UI 移除：分贴图行已有「镜像 Mirror」开关（派生翻转副本 + 一门
    *    独立武器），武器内的 weapon.mirror 只是同一门武器在 -x 再发一组弹，叠用会双份开火 ⇒ 重复。
    *    数据层 API / LAYER_WEAPON_BOOL_KEYS / buildOneWeaponSpec / 运行时 weaponFire 仍保留 mirror
    *    读写 ⇒ 老内容里已勾选的 mirror 继续生效，零回归；独立武器列表（无层镜像开关）也仍可编辑它。
    */
   public static final String[] WEAPON_FIRE_KEYS = { "ammo", "reload", "shots" };
   /** 11/8 新增：开火点 X/Y（沿用运行时 fireX/fireY，不新增 json 键）。
    *  与单位武器 AmmoEditorUI 的 shootX/shootY 同语义——子弹从这里射出；镜像侧自动把 X 取反。 */
   public static final String[] WEAPON_FIREPOINT_KEYS = { "fireX", "fireY" };
   /** 顶层 35 个共用参数收进默认折叠区（不删功能，页面不再超屏）。 */
   static boolean topParamsOpen = false;
   // 11/7 全参数独立：每门武器携带完整武器参数集（对齐单位 Weapon），这些键按武器节点读写（不再全炮塔共用）。
   private static final String[] LAYER_WEAPON_BOOL_KEYS = {
      "mirror", "mirrorAlternate", "targetAir", "targetGround", "alternate", "top", "continuous",
      "alwaysContinuous", "linearWarmup", "ignoreRotation", "noAttack", "alwaysShooting", "predictTarget"
   };
   /** 字符串型字段（其余按数值处理）。ammo=弹种名（字符串引用），不在此列嵌套 bullet 对象——子弹编辑在专门的弹药编辑里完成。 */
   private static final String[] LAYER_WEAPON_STRING_KEYS = { "ammo", "resource", "resourceType" };

   public static boolean isLayerWeaponBool(String key) {
      for (String k : LAYER_WEAPON_BOOL_KEYS) {
         if (k.equals(key)) return true;
      }
      return false;
   }

   public static boolean isLayerWeaponString(String key) {
      for (String k : LAYER_WEAPON_STRING_KEYS) {
         if (k.equals(key)) return true;
      }
      return false;
   }

   /** 按中文/ASCII 估算标签像素宽，避免「每射出1发弹药消耗资源」这类长标签被 84px 裁切。 */
   private static float layerWeaponLabelWidth(String label) {
      int w = 0;
      for (int i = 0; i < label.length(); i++) {
         w += label.charAt(i) > 0x2000 ? 14 : 8;   // CJK 全角≈14px，ASCII≈8px
      }
      return Math.max(84.0F, w + 6.0F);
   }

   /** 这几个是编辑器私有字段（不进引擎顶层 json），中文标签在此集中维护。 */
   public static String layerWeaponLabel(String key) {
      switch (key) {
         case "ammo": return "弹种(物品名)";
         case "reload": return "装填时间（帧）";   // 单位=帧（ticks），60 帧 = 1 秒；即原版 Weapon.reload，非弹夹容量
         case "shots": return "每次发数";
         case "fireX": return "开火点X";
         case "fireY": return "开火点Y";
         case "mirror": return "左右镜像";   // 层武器 UI 与已删除的独立列表均不再单列「左右镜像」复选框；mirror 仅在层武器布尔参数里作为普通布尔项出现
         case "ammoPerShot": return "每射出1发弹药消耗资源";
         case "resource": return "资源名称";
         case "resourceType": return "资源类型";
         case "firstShotDelay": return "首射延迟";
         case "shotDelay": return "连射延迟";
         case "inaccuracy": return "精度(偏差)";
         case "recoil": return "后坐";
         case "recoils": return "后坐段数";
         case "recoilTime": return "后坐时长";
         case "recoilPow": return "后坐幂";
         case "shake": return "抖动";
         case "shootCone": return "扩散角";
         case "shootX": return "射击X偏移";
         case "shootY": return "射击Y偏移";
         case "xRand": return "X随机";
         case "velocityRnd": return "弹速随机";
         case "predictTarget": return "预判目标";
         case "rotateSpeed": return "转速";
         case "minWarmup": return "最小预热";
         case "shootWarmupSpeed": return "预热速度";
         case "linearWarmup": return "线性预热";
         case "cooldownTime": return "冷却时长";
         case "aimChangeSpeed": return "瞄准变速";
         case "rotationLimit": return "转角限制";
         case "baseRotation": return "基础角度";
         case "alternate": return "交替射击";
         case "ignoreRotation": return "忽略旋转";
         case "range": return "射程(覆盖)";
         case "minRange": return "最小射程";
         case "maxAmmo": return "最大弹药";
         case "targetAir": return "打空中";
         case "targetGround": return "打地面";
         case "targetInterval": return "索敌间隔";
         case "alwaysShooting": return "常射";
         case "noAttack": return "不攻击";
         case "extraVelocity": return "附加弹速";
         case "extraLife": return "附加存活";
         case "lifeRnd": return "存活随机";
         case "minShootVelocity": return "最小弹速";
         case "maxShootVelocity": return "最大弹速";
         case "soundPitchMin": return "音高下限";
         case "soundPitchMax": return "音高上限";
         case "shootSoundVolume": return "射击音量";
         case "continuous": return "持续武器";
         case "alwaysContinuous": return "常驻持续";
         case "top": return "置顶绘制";
         default: return key;
      }
   }

   /**
    * 按层名找 texLayers 里的层节点（纯函数，可单测）。
    * 11/7 晚：内建层的 UI 键形如 &lt;贴图名&gt;#&lt;base|barrel|mirror&gt; —— 炮管与镜像共用
    * 同一张 -top.png，必须靠 #kind 才能把各自的「武器」参数写进正确的层节点。
    */
   public static JsonValue layerNode(JsonValue root, String layerName) {
      if (root == null || layerName == null) return null;
      String base = layerName, kind = null;
      int h = layerName.lastIndexOf('#');
      if (h > 0 && h < layerName.length() - 1) {
         base = layerName.substring(0, h);
         kind = layerName.substring(h + 1);
      }
      JsonValue layers = root.get("texLayers");
      if (layers == null) return null;
      for (JsonValue lv : layers) {
         if (lv == null || !base.equals(lv.getString("name", ""))) continue;
         if (kind == null || kind.equals(lv.getString("builtin", ""))) return lv;
      }
      return null;
   }

   private static JsonValue layerWeaponNode(JsonValue root, String layerName) {
      JsonValue lv = layerNode(root, layerName);
      return lv == null ? null : lv.get("weapon");
   }

   public static boolean layerWeaponEnabled(JsonValue root, String layerName) {
      JsonValue w = layerWeaponNode(root, layerName);
      return w != null && w.getBoolean("enabled", false);
   }

   /** 11/8 休眠语义：weapon 节点存在、enabled=false 且存有除 enabled 外的已填字段 ⇒ 界面灰色标注「休眠中」。 */
   public static boolean layerWeaponHibernated(JsonValue root, String layerName) {
      JsonValue w = layerWeaponNode(root, layerName);
      if (w == null || !w.isObject() || w.getBoolean("enabled", false)) return false;
      for (JsonValue c = w.child; c != null; c = c.next) {
         if (c.name != null && !c.name.equals("enabled")) return true;
      }
      return false;
   }

   /** 是否存在任一启用的层武器（决定 save 是否要编译 animSpec）。 */
   public static boolean hasEnabledLayerWeapon(JsonValue root) {
      if (root == null) return false;
      JsonValue layers = root.get("texLayers");
      if (layers == null) return false;
      for (JsonValue lv : layers) {
         JsonValue w = lv == null ? null : lv.get("weapon");
         if (w != null && w.getBoolean("enabled", false)) return true;
      }
      return false;
   }

   /**
    * 开关（11/8 改为「休眠」语义，用户反馈："取消后，保存并'休眠'此数据"）：
    * 勾选=置 enabled=true（已填字段全部保留）；取消勾选=仅置 enabled=false，武器字段原样保留——
    * 编译端 AnimEditUI 只编译 enabled:true 的层武器（weaponSpec 若 enabled=false 返回 null），
    * 休眠层既不进 animSpec 也不影响游玩；重新勾选立即恢复全部参数。
    * 兼容旧语义：历史上取消勾选会整段删除 weapon 节点，老存档里不存在节点就没有可休眠数据，行为一致。
    */
   public static void setLayerWeaponEnabled(JsonValue root, String layerName, boolean on) {
      JsonValue lv = layerNode(root, layerName);
      if (lv == null) return;
      JsonValue w = lv.get("weapon");
      if (w == null || !w.isObject()) {
         if (!on) return;   // 没有武器数据，无需休眠
         while (lv.get("weapon") != null) lv.remove("weapon");
         w = new JsonValue(ValueType.object);
         w.addChild("enabled", new JsonValue(true));
         lv.addChild("weapon", w);
         return;
      }
      while (w.get("enabled") != null) w.remove("enabled");
      w.addChild("enabled", new JsonValue(on));
   }

   public static String layerWeaponText(JsonValue root, String layerName, String key) {
      JsonValue w = layerWeaponNode(root, layerName);
      if (w == null) return "";
      JsonValue v = w.get(key);
      if (v == null) return "";
      if (isLayerWeaponString(key)) return v.asString() == null ? "" : v.asString();
      if (!v.isNumber()) return "";
      double d = v.asDouble();
      if (!Double.isInfinite(d) && !Double.isNaN(d) && d == Math.rint(d)) return Long.toString((long) d);
      return Double.toString(d);
   }

   public static boolean layerWeaponBool(JsonValue root, String layerName, String key) {
      JsonValue w = layerWeaponNode(root, layerName);
      return w != null && w.getBoolean(key, false);
   }

   /** 纯数据写入：字符串(ammo)/数值/布尔/清空；用户开始填字段即视为启用该层武器。 */
   public static void setLayerWeaponField(JsonValue root, String layerName, String key, String text, boolean boolVal) {
      JsonValue lv = layerNode(root, layerName);
      if (lv == null) return;
      boolean bool = isLayerWeaponBool(key);
      boolean str = isLayerWeaponString(key);
      String t = text == null ? "" : text.trim();
      Double num = null;
      if (!bool && !str && !t.isEmpty()) {
         try {
            num = Double.valueOf(Double.parseDouble(t));
         } catch (NumberFormatException ignored) {
            return; // 输入中间态（"-"、"1."）不写盘
         }
      }
      JsonValue w = lv.get("weapon");
      if (w == null || !w.isObject()) {
         setLayerWeaponEnabled(root, layerName, true);
         w = lv.get("weapon");
      }
      if (w == null) return;
      while (w.get(key) != null) w.remove(key);
      if (bool) {
         w.addChild(key, new JsonValue(boolVal));
      } else if (str) {
         if (!t.isEmpty()) w.addChild(key, new JsonValue(t));
      } else if (num != null) {
         w.addChild(key, new JsonValue(num.doubleValue()));
      }
      // num==null / 空字符串时已删键，恢复运行时默认
      // 11/8：开火点坐标变化后原地重定位画布十字（输入框逐字符、十字拖动、箭头单步都走这里）。
      // 单测直接调本函数时十字尚未创建，syncFirePoints 会自行判空返回 ⇒ 纯数据行为不变。
      if (key.equals("fireX") || key.equals("fireY") || key.equals("shootX") || key.equals("shootY")) {
         try { syncFirePoints(); } catch (Throwable ignored) {}
         // 12/2：开火点四键顺手就地打进 animSpec 的对应武器节点 —— 改完立刻与运行时同源，
         // 不再只等「保存」那一步的整段重编译（那一步一旦抛异常会被上层静默吞掉，游玩就停在旧开火点）。
         try { syncFirePointsToSpec(root); } catch (Throwable ignored) {}
      }
   }

   /**
    * 12/2：把 texLayers 里的开火点四键（fireX/fireY/shootX/shootY）定点回填进 animSpec 的对应武器节点。
    * 运行时只读 animSpec，而保存链里的整段重编译（AnimEditUI.writeAnimSpec）抛异常时会被上层吞掉，
    * 表现正是「编辑器里开火点改了、预览十字也动了，进游玩还是从旧位置出弹」。这里按 spec.layers 的
    * 生成顺序（texLayers 顺序 + 镜像层展开，与 writeAnimSpec 逐条对应）只做数值回填，不新建/不删除节点：
    * 有该键就改值、没该键按 texLayers 补上、texLayers 里删了键就一并删掉（回缺省 0）。
    * 镜像层的 fireX/shootX 取反，与 mirroredWeaponSpec 同一条规则。
    */
   public static void syncFirePointsToSpec(JsonValue root) {
      if (root == null) return;
      JsonValue specNode = root.get("animSpec");
      String specText = specNode != null && specNode.isString() ? specNode.asString() : "";
      if (specText == null || specText.trim().isEmpty()) return;
      JsonValue layers = root.get("texLayers");
      if (layers == null || !layers.isArray()) return;
      try {
         JsonValue spec = new JsonReader().parse(specText);
         JsonValue arr = spec.get("layers");
         if (arr == null) return;
         int si = 0;
         boolean changed = false;
         for (JsonValue lv : layers) {
            if (lv == null || !lv.isObject()) continue;
            if (lv.getString("name", "").isEmpty()) continue;
            String bi = lv.getString("builtin", "");
            boolean legacyMirrorRow = AnimWall.BUILTIN_MIRROR.equals(bi);
            boolean mirrorLayer = !legacyMirrorRow && lv.getBoolean("mirror", false);
            JsonValue n1 = specLayerAt(arr, si++);
            // 结构自证：spec 这一条的 builtin/mirror 必须与本层对得上（手写/旧版 spec 顺序可能不同），
            // 对不上就整段放弃，宁可不回填也不把数值写进别人的武器节点。
            if (n1 == null || !bi.equals(n1.getString("builtin", "")) || n1.getBoolean("mirror", false) != legacyMirrorRow) return;
            changed |= writeFireKeys(n1, lv.get("weapon"), false);
            if (mirrorLayer) {
               JsonValue n2 = specLayerAt(arr, si++);
               if (n2 == null || !n2.getBoolean("mirror", false)) return;
               JsonValue mw = lv.get("mirrorWeapon");
               JsonValue src = mw != null && mw.getBoolean("enabled", true) ? mw : lv.get("weapon");
               changed |= writeFireKeys(n2, src, true);
            }
         }
         if (!changed) return;
         while (root.get("animSpec") != null) root.remove("animSpec");
         root.addChild("animSpec", new JsonValue(spec.toJson(OutputType.json)));
      } catch (Throwable t) {
         arc.util.Log.warn("[syncFirePointsToSpec] 跳过（开火点未写回 spec）：" + t);
      }
   }

   /** spec.layers 的第 index 条（JsonValue 没有按序取值的公共方法，遍历 child 链）。 */
   private static JsonValue specLayerAt(JsonValue arr, int index) {
      JsonValue c = arr.child;
      for (int i = 0; c != null; c = c.next, i++) {
         if (i == index) return c;
      }
      return null;
   }

   private static boolean writeFireKeys(JsonValue specLayer, JsonValue weaponCfg, boolean negateX) {
      if (specLayer == null || weaponCfg == null || !weaponCfg.isObject()) return false;
      JsonValue w = specLayer.get("weapon");
      if (w == null || !w.isObject()) return false;   // 该层没有运行时武器节点：不凭空创建
      boolean changed = false;
      changed |= putSpecNum(w, "fireX", weaponCfg.get("fireX"), negateX);
      changed |= putSpecNum(w, "fireY", weaponCfg.get("fireY"), false);
      changed |= putSpecNum(w, "shootX", weaponCfg.get("shootX"), negateX);
      changed |= putSpecNum(w, "shootY", weaponCfg.get("shootY"), false);
      return changed;
   }

   /** 与 writeAnimSpec 的键规则一口径：编辑器里有数值就写数值，没有就删键（运行时回缺省 0）。 */
   private static boolean putSpecNum(JsonValue w, String key, JsonValue src, boolean negate) {
      boolean has = src != null && src.isNumber();
      boolean existed = w.get(key) != null;
      if (!has) {
         if (!existed) return false;
         while (w.get(key) != null) w.remove(key);
         return true;
      }
      float v = src.asFloat();
      if (negate) v = -v;
      if (existed && Math.abs(w.getFloat(key, 0.0F) - v) < 1.0E-6F) return false;
      while (w.get(key) != null) w.remove(key);
      w.addChild(key, new JsonValue(v));
      w.size++;
      return true;
   }

   // ============ 11/7 扩：不绑定分贴图的独立武器列表 texWeapons[] ============
   // 纯数据 API（全部可单测）。与 texLayers[i].weapon 用同一套 7 个字段，
   // AnimEditUI.buildWeaponListSpec 把它编译成 animSpec.weapons[]，运行时与层武器合并。

   /** 取（必要时新建）顶层 texWeapons 数组。JsonValue.addChild 不维护 size，判空一律走 child 链。 */
   public static JsonValue weaponListNode(JsonValue root) {
      if (root == null) return null;
      JsonValue list = root.get("texWeapons");
      if (list != null && list.isArray()) return list;
      while (root.get("texWeapons") != null) root.remove("texWeapons");
      list = new JsonValue(ValueType.array);
      root.addChild("texWeapons", list);
      return list;
   }

   public static int weaponListCount(JsonValue root) {
      JsonValue list = root == null ? null : root.get("texWeapons");
      if (list == null) return 0;
      int n = 0;
      for (JsonValue e : list) n++;
      return n;
   }

   /** 追加一门独立武器。addChild 不维护 size，必须手动 ++（与 addTexLayerRecord 同一坑）。 */
   public static JsonValue addWeaponRecord(JsonValue root) {
      JsonValue list = weaponListNode(root);
      if (list == null) return null;
      JsonValue rec = new JsonValue(ValueType.object);
      list.addChild(rec);
      list.size++;
      return rec;
   }

   /** 按引用精确删除（remove(int) 会自己 size--，不要手动改）。 */
   public static void removeWeaponRecord(JsonValue root, JsonValue rec) {
      JsonValue list = root == null ? null : root.get("texWeapons");
      if (list == null || rec == null) return;
      int i = 0;
      for (JsonValue e : list) {
         if (e == rec) { list.remove(i); return; }
         i++;
      }
   }

   public static String weaponListText(JsonValue rec, String key) {
      if (rec == null) return "";
      JsonValue v = rec.get(key);
      if (v == null) return "";
      if (isLayerWeaponString(key)) return v.asString() == null ? "" : v.asString();
      if (!v.isNumber()) return "";
      double d = v.asDouble();
      if (!Double.isInfinite(d) && !Double.isNaN(d) && d == Math.rint(d)) return Long.toString((long) d);
      return Double.toString(d);
   }

   public static boolean weaponListBool(JsonValue rec, String key) {
      return rec != null && rec.getBoolean(key, false);
   }

   public static void setWeaponListField(JsonValue rec, String key, String text, boolean boolVal) {
      if (rec == null) return;
      boolean bool = isLayerWeaponBool(key);
      boolean str = isLayerWeaponString(key);
      String t = text == null ? "" : text.trim();
      Double num = null;
      if (!bool && !str && !t.isEmpty()) {
         try { num = Double.valueOf(Double.parseDouble(t)); }
         catch (NumberFormatException ignored) { return; }
      }
      while (rec.get(key) != null) rec.remove(key);
      if (bool) rec.addChild(key, new JsonValue(boolVal));
      else if (str) { if (!t.isEmpty()) rec.addChild(key, new JsonValue(t)); }
      else if (num != null) rec.addChild(key, new JsonValue(num.doubleValue()));
   }

   public static boolean hasWeaponList(JsonValue root) {
      return weaponListCount(root) > 0;
   }

   /** save() 是否要编译 animSpec：层武器或独立列表任一存在。 */
   public static boolean hasIndependentWeapons(JsonValue root) {
      return hasEnabledLayerWeapon(root) || hasWeaponList(root);
   }

   /** 布尔型键（其余按数值处理）。 */
   public static final String[] WEAPON_BOOL_KEYS = {
      "predictTarget", "targetAir", "targetGround", "linearWarmup", "alwaysShooting"
   };

   public static boolean isWeaponBoolKey(String key) {
      for (String k : WEAPON_BOOL_KEYS) {
         if (k.equals(key)) return true;
      }
      return false;
   }

   /** 显示标签：嵌套键取子键，统一走 FieldNames 中文名。 */
   public static String weaponParamLabel(String key) {
      String k = key;
      int dot = key.indexOf('.');
      if (dot > 0) k = key.substring(dot + 1);
      return FieldNames.cn(k);
   }

   /** 拆出该键所在的 owner 与子键；create=true 时若嵌套父对象缺失/非对象则新建（不覆盖已有 type 等其它键）。 */
   private static JsonValue weaponParamOwner(JsonValue root, String key, boolean create) {
      JsonValue owner = root;
      int dot = key.indexOf('.');
      if (dot <= 0) return owner;
      String parent = key.substring(0, dot);
      owner = root.get(parent);
      if (create && (owner == null || !owner.isObject())) {
         while (root.get(parent) != null) root.remove(parent);
         owner = new JsonValue(ValueType.object);
         root.addChild(parent, owner);
      }
      return owner;
   }

   private static String weaponParamSubKey(String key) {
      int dot = key.indexOf('.');
      return dot > 0 ? key.substring(dot + 1) : key;
   }

   /** json 里是否已显式写入该键（用于开关类显示，未写入不擅自补默认值）。 */
   public static boolean weaponParamPresent(JsonValue root, String key) {
      JsonValue owner = weaponParamOwner(root, key, false);
      return owner != null && owner.has(weaponParamSubKey(key));
   }

   public static boolean weaponParamBool(JsonValue root, String key) {
      JsonValue owner = weaponParamOwner(root, key, false);
      return owner != null && owner.getBoolean(weaponParamSubKey(key), false);
   }

   /** 读取当前值用于回填输入框；未写入返回空串（显示占位提示"默认"）。 */
   public static String weaponParamText(JsonValue root, String key) {
      JsonValue owner = weaponParamOwner(root, key, false);
      if (owner == null) return "";
      String k = weaponParamSubKey(key);
      JsonValue v = owner.get(k);
      if (v == null) return "";
      if (isWeaponBoolKey(key)) return String.valueOf(owner.getBoolean(k, false));
      if (!v.isNumber()) return "";
      double d = v.asDouble();
      if (!Double.isInfinite(d) && !Double.isNaN(d) && d == Math.rint(d)) return Long.toString((long)d);
      return Double.toString(d);
   }

   /** 纯数据写入：数值/布尔/清空，支持 "shoot.shots" 嵌套键。清空=删除该键，恢复引擎默认。
    *  输入中间态（"-"、"1."）不写盘也不创建空 shoot 对象，等用户输完再落值。 */
   public static void setWeaponParam(JsonValue root, String key, String text, boolean boolVal) {
      String k = weaponParamSubKey(key);
      String t = text == null ? "" : text.trim();
      boolean bool = isWeaponBoolKey(key);
      Double num = null;
      if (!bool && !t.isEmpty()) {
         try {
            num = Double.valueOf(Double.parseDouble(t));
         } catch (NumberFormatException ignored) {
            return;
         }
      }
      JsonValue owner = weaponParamOwner(root, key, bool || num != null);
      if (owner == null) return;
      JsonValue cur = owner.get(k);
      if (bool) {
         if (cur != null) cur.set(boolVal);
         else owner.addChild(k, new JsonValue(boolVal));
      } else if (num == null) {
         while (owner.get(k) != null) owner.remove(k);
      } else {
         double d = num;
         if (cur != null) cur.set(d, null);
         else owner.addChild(k, new JsonValue(d));
      }
   }

   /**
    * 11/7 用户要求：武器界面里的「射击系列」合并为「消耗（资源）」「射出（弹药）」两块 +
    * 射击模式下已存在的三个字段，并【提前到每个武器分贴图行正下方】；每层武器由行内「是否成为武器」勾选开启（默认不勾）；
    * 每个分贴图下的长文字帮助全部收进标题条那个统一的「帮助」按钮里。
    * 顶层 35 个共用参数改默认折叠，避免把页面撑到超出屏幕（用户反馈「显示不完全」）。
    */
   private static void renderWeaponParamRows(Table var0, String layerName) {
      Table bar = new Table();
      // UI 键可能带 #kind（内建层），标题只显示贴图名，避免把内部后缀暴露给用户
      String shown = layerName.replaceFirst("#.*$", "");
      bar.add("[#ffd580]武器参数[]  " + shown).left().padRight(8.0F);
      bar.add("[green]已成为武器[]").left().padRight(8.0F).color(Color.green);
      B.button(bar, "帮助", "Help", ContentPreviewUI::showHelp, 70.0F, 30.0F).padRight(4.0F);
      var0.add(bar).left().padTop(2.0F);
      var0.row();

      // 11/7 全参数独立：每个分贴图下的武器展开区，所有参数按本门武器节点读写，不再「全炮塔共用」。
      // 消耗（资源）/射出（弹药）在 renderLayerWeaponRows 内；此处补射击模式 + 可折叠的高级参数。
      renderLayerWeaponRows(var0, layerName);
      // 11/8：开火点 Fire Point 块（对齐单位武器：X/Y + 显示开关 + 箭头目标切换 + 画布十字）。
      renderFirePointBlock(var0, layerName);
      // 11/8：本层开了「镜像 Mirror」才有第二门配对武器 —— 提供「同时射击 / 交替射击」两种模式。
      renderMirrorFireBlock(var0, layerName);
      addLayerWeaponParamGroup(var0, "[gold]射击模式 shoot[]", WEAPON_FULL_SHOOT, layerName);

      // 高级参数（开火精度/转速预热/索敌范围/弹道修正/音效/连续武器）默认收起，避免单门武器区过高。
      boolean more = weaponMoreOpen.contains(layerName);
      TextButton moreBtn = new TextButton(
         more ? "▾ 更多武器参数" : "▸ 更多武器参数", Styles.flatTogglet);
      moreBtn.setChecked(more);
      moreBtn.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            if (weaponMoreOpen.contains(layerName)) weaponMoreOpen.remove(layerName);
            else weaponMoreOpen.add(layerName);
            refreshLayers();
         }
      });
      var0.add(moreBtn).left().padTop(6.0F);
      var0.row();
      if (more) {
         addLayerWeaponParamGroup(var0, "[gold]开火与精度[]", WEAPON_FULL_ACCURACY, layerName);
         addLayerWeaponParamGroup(var0, "[gold]转速与预热[]", WEAPON_FULL_SPIN, layerName);
         addLayerWeaponParamGroup(var0, "[gold]索敌范围（每门独立）[]", WEAPON_FULL_TARGET, layerName);
         addLayerWeaponParamGroup(var0, "[gold]弹道修正[]", WEAPON_FULL_TRAJ, layerName);
         addLayerWeaponParamGroup(var0, "[gold]音效[]", WEAPON_FULL_SOUND, layerName);
         addLayerWeaponParamGroup(var0, "[gold]连续武器[]", WEAPON_FULL_CONT, layerName);
      }
   }

   // ==================== 11/8：开火点 Fire Point（对齐单位武器贴图 AmmoEditorUI） ====================
   /*
    * 单位武器那边（javap/源码实证，非推测）：
    *   · 数据 = weapon.shootX / shootY，开火点 = 挂点(wx,wy) + (shootX,shootY)；
    *   · 画布 = addFireCross 的黄色「×」Label（源 + 镜像侧 fireCrossM，镜像侧 x'=-x、shootX'=-shootX）；
    *   · 交互 = 「显示开火点 Fire Point」CheckBox + 「开火点(箭头移)」按钮切 PvState.target=1，
    *     箭头/拖动十字直接改 shootX/shootY，状态栏回显坐标。
    * 分贴图武器这边沿用运行时既有的 fireX/fireY（贴图像素坐标，weaponFire 里 (fireX+shootX)*0.25
    * 决定子弹出生点），不新增 json 键：把「炮口X/Y」改名「开火点X/Y」并独立成块，补上十字/开关/
    * 拖动/箭头目标切换。运行时 TurretBarrel 与 WeaponRuntime 一行不改，老 mod 零回归。
    * 镜像侧十字按 160 - fx*lyrDisp 定位，与 mirroredWeaponSpec 把 fireX/shootX 取反完全同源。
    */

   /** 当前展开「武器参数」的层节点（开火点十字/拖动/箭头都作用于它）。不要求 weapon.enabled：
    *  刚展开还没填字段时也显示中心十字，第一次拖动会自动建立 weapon 节点。 */
   static JsonValue weaponFireLayer() {
      if (FIRE_NONE.equals(weaponOpenLayer)) return null;
      if (weaponOpenLayer != null && !weaponOpenLayer.isEmpty()) {
         JsonValue lv = layerNode(root, weaponOpenLayer);
         if (lv != null) return lv;
      }
      // 11/8 修复（用户：「开火点无法显示」）：上一轮把「武器」按钮改成「是否成为武器」勾选后，
      // 再没有任何地方给 weaponOpenLayer 赋值 ⇒ 十字永远 weaponFireLayer()==null 而隐藏。
      // 这里兜底：没有显式选中时，自动落到第一个已启用武器的层（并记住它的 UI key，箭头才改得动）。
      JsonValue layers = root.get("texLayers");
      if (layers != null) {
         for (JsonValue lv : layers) {
            JsonValue w = lv.get("weapon");
            if (w == null || !w.isObject() || !w.getBoolean("enabled", false)) continue;
            String base = lv.getString("name", "");
            String bi = lv.getString("builtin", "");
            weaponOpenLayer = bi.isEmpty() ? base : base + "#" + bi;
            return lv;
         }
      }
      return null;
   }

   /** 层的 UI 键（内建层带 #kind）——与 renderLayerRow / weaponFireLayer 兜底用的键完全同构。 */
   static String weaponLayerKey(JsonValue lv) {
      if (lv == null) return "";
      String base = lv.getString("name", "");
      String bi = lv.getString("builtin", "");
      if (base.isEmpty()) return "";
      return bi.isEmpty() ? base : base + "#" + bi;
   }

   /** 11/8：当前开火点所在层的 UI 键——按钮选中态的统一判定基准。
    *  规则与 weaponFireLayer() 完全一致：显式 weaponOpenLayer 优先，空/失效则回落第一门已启用武器。
    *  这样「已选中」永远恰好标在一门武器上（不再出现十字画在兜底层、却没有任何块显示已选中），
    *  且 A 块选中后 B 块同名按钮自动取消——跨分贴图互斥由「全局唯一当前开火点」天然保证。
    *  带参数版本为纯函数（不改 weaponOpenLayer），BuiltinLayersTest 可直接单测。 */
   static String effectiveFireLayerKey(JsonValue rt) {
      if (FIRE_NONE.equals(weaponOpenLayer)) return "";
      if (weaponOpenLayer != null && !weaponOpenLayer.isEmpty()) {
         JsonValue lv = layerNode(rt, weaponOpenLayer);
         if (lv != null) return weaponLayerKey(lv);
      }
      JsonValue layers = rt == null ? null : rt.get("texLayers");
      if (layers != null) {
         for (JsonValue lv : layers) {
            JsonValue w = lv.get("weapon");
            if (w == null || !w.isObject() || !w.getBoolean("enabled", false)) continue;
            return weaponLayerKey(lv);
         }
      }
      return "";
   }

   static String effectiveFireLayerKey() {
      return effectiveFireLayerKey(root);
   }

   /** 互斥①：选中某个合成层。任意时刻只能选一个对象——选中层即清掉开火点选中（FIRE_NONE），
    *  箭头目标同步到「移动层」。顺带清掉场编辑器的选中（场/层共用一套选中）。 */
   static void selectLayerExclusive(JsonValue lv) {
      FieldEditorUI fe = canvasFieldEditor();
      if (fe != null && fe.selectedIndex >= 0) {
         fe.selectedIndex = -1;
         fe.reload();
      }
      selLyr = lv;
      weaponOpenLayer = FIRE_NONE;
      lyrMoveTarget = 0;
   }

   /** 互斥②：选中某门武器的开火点。任意时刻只能选一个对象——选中开火点即清掉层选中，
    *  箭头目标同步切到「开火点」，选中之后箭头立刻能移动它。 */
   static void selectFirePointExclusive(String layerName) {
      weaponOpenLayer = layerName;
      selLyr = null;
      lyrMoveTarget = 1;
   }

   /** 所有【已启用武器】的层 UI 键（按 texLayers 顺序）——画布灰十字用。 */
   static java.util.List<String> enabledWeaponLayerKeys() {
      return enabledWeaponLayerKeys(root);
   }

   /** 纯函数重载（可单测）：不读静态 root。 */
   public static java.util.List<String> enabledWeaponLayerKeys(JsonValue root) {
      java.util.List<String> out = new java.util.ArrayList<>();
      JsonValue layers = root == null ? null : root.get("texLayers");
      if (layers == null) return out;
      for (JsonValue lv : layers) {
         JsonValue w = lv == null ? null : lv.get("weapon");
         if (w == null || !w.isObject() || !w.getBoolean("enabled", false)) continue;
         String k = weaponLayerKey(lv);
         if (!k.isEmpty()) out.add(k);
      }
      return out;
   }

   /** 合成开火点坐标 = fireX + shootX / fireY + shootY（与 weaponFire 的 wx/wy 同口径）。 */
   static float[] firePointCoords(JsonValue lv) {
      JsonValue w = lv == null ? null : lv.get("weapon");
      if (w == null) return new float[]{0.0F, 0.0F};
      return new float[]{w.getFloat("fireX", 0.0F) + w.getFloat("shootX", 0.0F),
                         w.getFloat("fireY", 0.0F) + w.getFloat("shootY", 0.0F)};
   }

   /** 开火点十字【中心】的画布坐标（纯函数，可单测）。镜像侧 X 取反、Y 不变，
    *  与单位武器 fireCrossScreen(mirrored=true) 的 -(wx+shootX) 同式。 */
   public static float[] firePointScreen(float fx, float fy, float disp, boolean mirrored) {
      return new float[]{160.0F + (mirrored ? -fx : fx) * disp, 160.0F + fy * disp};
   }

   /** 原地重定位/显隐两个十字，不重建画布。输入框、十字拖动、箭头、层镜像开关都调它。 */
   static void syncFirePoints() {
      if (fireCrossSrc == null || lyrGrp == null) return;
      JsonValue lv = weaponFireLayer();
      boolean vis = showFirePoint && lv != null;
      fireCrossSrc.visible = vis;
      if (fireCrossMir != null) {
         fireCrossMir.visible = vis && lv != null && lv.getBoolean("mirror", false);
      }
      // 其它已启用武器的灰色十字：同样受「显示开火点」总开关控制，位置按各自 fireX/fireY。
      for (int i = 0; i < fireCrossOthers.size(); i++) {
         Label oc = fireCrossOthers.get(i);
         JsonValue olv = layerNode(root, fireCrossOtherKeys.get(i));
         if (olv == null) { oc.visible = false; continue; }
         float[] o = firePointCoords(olv);
         float[] os = firePointScreen(o[0], o[1], lyrDisp, false);
         oc.setPosition(os[0] - 8.0F, os[1] - 12.0F);   // Label 16×24 → 中心对齐
         oc.visible = showFirePoint && lv != null;      // 无开火点被选中（FIRE_NONE）时一起隐藏，避免只亮灰十字
      }
      if (!vis) return;
      float[] c = firePointCoords(lv);
      float[] s = firePointScreen(c[0], c[1], lyrDisp, false);
      fireCrossSrc.setPosition(s[0] - 10.0F, s[1] - 14.0F);   // Label 20×28 → 中心对齐
      if (fireCrossMir != null) {
         float[] m = firePointScreen(c[0], c[1], lyrDisp, true);
         fireCrossMir.setPosition(m[0] - 10.0F, m[1] - 14.0F);
      }
   }

   /** 拖动十字直接改本门 fireX/fireY；镜像侧把 X 取反写回源字段（单位武器 fireCrossDrag 同款）。 */
   static InputListener firePointDrag(final boolean mirrored) {
      return firePointDrag(mirrored, null);
   }

   /** layerKey != null ⇒ 这是「其它武器」的灰色十字：按下即把它切成当前武器，拖动写的也是它。 */
   static InputListener firePointDrag(final boolean mirrored, final String layerKey) {
      return new InputListener() {
         float ox, oy;
         @Override public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (btn != KeyCode.mouseLeft) return false;
            if (layerKey != null && !layerKey.isEmpty()) {
               // 互斥：点其它武器的灰十字 = 选中该门开火点，清掉层选中
               selectFirePointExclusive(layerKey);
            }
            if (weaponFireLayer() == null) return false;
            lyrMoveTarget = 1;
            Vec2 v = e.listenerActor.parent.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
            ox = v.x - e.listenerActor.x;
            oy = v.y - e.listenerActor.y;
            return true;
         }
         @Override public void touchDragged(InputEvent e, float x, float y, int ptr) {
            JsonValue lv = weaponFireLayer();
            if (lv == null) return;
            Vec2 v = e.listenerActor.parent.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
            float cx = v.x - ox + 10.0F, cy = v.y - oy + 14.0F;
            JsonValue w = lv.get("weapon");
            float sx = w == null ? 0.0F : w.getFloat("shootX", 0.0F);
            float sy = w == null ? 0.0F : w.getFloat("shootY", 0.0F);
            float sign = mirrored ? -1.0F : 1.0F;
            float fx = sign * (cx - 160.0F) / lyrDisp - sx;
            float fy = (cy - 160.0F) / lyrDisp - sy;
            setLayerWeaponField(root, weaponOpenLayer, "fireX", String.valueOf(Math.round(fx)), false);
            setLayerWeaponField(root, weaponOpenLayer, "fireY", String.valueOf(Math.round(fy)), false);
            updateLyrSelLbl();
         }
         @Override public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            super.touchUp(e, x, y, ptr, btn);
            save();
            // 灰色十字被拖动后已切成当前武器：重建一次把颜色/参数区选中态同步过来
            if (layerKey != null && !layerKey.isEmpty()) refreshLayers();
         }
      };
   }

   /** 箭头目标切换（0=移动选中层，1=移动开火点，-1=空闲不移动——11/8 两个目标按钮均可取消选中）。
    *  重建参数区以同步各按钮 checked 态与画布。 */
   static void setLyrMoveTarget(int t) {
      lyrMoveTarget = t;
      refreshLayers();
   }

   /** 箭头单步点击时移动开火点（与 nudgeSelLyr 同口径：dx/dy 直接是画布像素）。 */
   static void nudgeFirePoint(float dx, float dy) {
      JsonValue lv = weaponFireLayer();
      if (lv == null) return;
      JsonValue w = lv.get("weapon");
      float fx = (w == null ? 0.0F : w.getFloat("fireX", 0.0F)) + dx;
      float fy = (w == null ? 0.0F : w.getFloat("fireY", 0.0F)) + dy;
      setLayerWeaponField(root, weaponOpenLayer, "fireX", String.valueOf(Math.round(fx)), false);
      setLayerWeaponField(root, weaponOpenLayer, "fireY", String.valueOf(Math.round(fy)), false);
      updateLyrSelLbl();
      save();
   }

   /** 状态栏回显开火点坐标（单位武器 status 的「开火点:X,Y」同款）。 */
   static String firePointStatusText() {
      JsonValue lv = weaponFireLayer();
      if (lv == null) return "";
      float[] c = firePointCoords(lv);
      return "  开火点:" + Math.round(c[0]) + "," + Math.round(c[1])
         + (lyrMoveTarget == 1 ? " [箭头=开火点]" : "");
   }

   /** 11/8：切换按钮的样式随选中态走。
    *  未选中用原版 Styles.flatBordert（up = Tex.pane，带白色边框）——flatTogglet 未选中时没有边框，
    *  在一排按钮里几乎看不出哪儿是按钮（用户反馈）；选中仍用 flatTogglet（有高亮底）。 */
   static TextButtonStyle toggletStyle(boolean checked) {
      return checked ? Styles.flatTogglet : Styles.flatBordert;
   }

   /** 开火点块：X/Y 输入框 + 选中 + 显示开关 + 箭头目标切换。字段沿用 fireX/fireY，不新增 json 键。 */
   private static void renderFirePointBlock(Table var0, String layerName) {
      var0.add("[gold]开火点 Fire Point[]").left().padTop(4.0F);
      var0.row();
      Table r = new Table();
      for (String key : WEAPON_FIREPOINT_KEYS) {
         String lbl = layerWeaponLabel(key);
         r.add(lbl).left().width(layerWeaponLabelWidth(lbl)).padRight(2.0F).color(Color.lightGray);
         TextField tf = new TextField(layerWeaponText(root, layerName, key));
         tf.setMaxLength(10);
         tf.setMessageText("0");
         tf.changed(() -> {
            // 互斥：手改本层 X/Y = 选中本层开火点，同时清掉层选中
            selectFirePointExclusive(layerName);
            setLayerWeaponField(root, layerName, key, tf.getText(), false);
         });
         r.add(tf).width(64.0F).height(30.0F).padRight(10.0F);
      }
      // 11/8 二改（用户：「不同武器分贴图间会干扰」）：选中态按「有效当前开火点」判定（effectiveFireLayerKey）。
      // 11/29（用户）：所有选中按钮互斥——选中开火点立即清掉层选中；再点一次「已选中」进入 FIRE_NONE
      // （没有任何开火点被选中，不回落第一门，十字隐藏、「已选中」全部熄灭）。
      boolean isCur = layerName.equals(effectiveFireLayerKey());
      TextButton selBtn = new TextButton(isCur ? "已选中" : "选中 Select", toggletStyle(isCur));
      selBtn.setChecked(isCur);
      selBtn.addListener(new ClickListener() {
         @Override public void clicked(InputEvent e, float x, float y) {
            // 互斥：选中开火点会清掉层选中，并把箭头目标切到开火点（箭头立刻可动它）；
            // 再点一次进 FIRE_NONE（没有任何开火点被选中，不回落第一门），箭头回到空闲。
            if (isCur) { weaponOpenLayer = FIRE_NONE; lyrMoveTarget = -1; }
            else { selectFirePointExclusive(layerName); }
            refreshLayers();               // 重建以同步所有块的选中态 + 十字
         }
      });
      r.add(selBtn).size(110.0F, 30.0F).padRight(8.0F);
      CheckBox show = new CheckBox("显示开火点 Fire Point");
      show.setChecked(showFirePoint);
      show.changed(() -> { showFirePoint = show.isChecked(); syncFirePoints(); });
      r.add(show).left().padRight(8.0F);
      var0.add(r).left().padTop(2.0F);
      var0.row();
      // 11/8 二改（用户：「两个按钮均可选中/取消选中，选中时取消其它分贴图的同名选中」）：
      // · 选中态带层归属判定——「移动层」要求画布选中层正是本块层，「开火点」要求当前开火点正是本块武器；
      //   A 块选中后 B 块同名按钮自动取消（全局唯一 selLyr / 当前开火点 ⇒ 跨块互斥天然成立）。
      // · 11/29（用户）：层选中与开火点选中互斥——点「移动层」会清掉开火点选中，点「开火点(箭头移)」会清掉层选中。
      // · 再点已选中的那个 = 取消：箭头进入空闲态 lyrMoveTarget=-1，不移动任何东西；
      //   「移动层」取消后画布选中层保留（缩放/旋转手柄仍在），「开火点」取消后十字留在本层不消失。
      boolean mvActive = lyrMoveTarget == 0 && selLyr == layerNode(root, layerName);
      boolean fpActive = lyrMoveTarget == 1 && layerName.equals(effectiveFireLayerKey());
      Table t2 = new Table();
      TextButton layerBtn = new TextButton("移动层", toggletStyle(mvActive));
      layerBtn.setChecked(mvActive);
      layerBtn.addListener(new ClickListener() {
         @Override public void clicked(InputEvent e, float x, float y) {
            if (mvActive) { lyrMoveTarget = -1; }
            else { selectLayerExclusive(layerNode(root, layerName)); }
            refreshLayers();
         }
      });
      t2.add(layerBtn).size(110.0F, 30.0F).padRight(6.0F);
      TextButton fpBtn = new TextButton("开火点(箭头移)", toggletStyle(fpActive));
      fpBtn.setChecked(fpActive);
      fpBtn.addListener(new ClickListener() {
         @Override public void clicked(InputEvent e, float x, float y) {
            if (fpActive) { lyrMoveTarget = -1; }
            else { selectFirePointExclusive(layerName); lyrMoveTarget = 1; }
            refreshLayers();
         }
      });
      t2.add(fpBtn).size(150.0F, 30.0F).padRight(8.0F);
      // 11/30 用户要求：这行灰色说明（也可拖动黄色 ×；镜像侧橙色 × 自动 X 取反）并入「帮助」。
      var0.add(t2).left().padTop(2.0F);
      var0.row();
   }

   /** 11/8：镜像射击模式块 —— 仅当本层勾了「镜像 Mirror」（spec 里会派生第二门配对武器）时出现。
    *  weapon.mirrorAlternate：true=交替射击（原版 duo 双管就是这样），false=左右同帧齐射。
    *  两个按钮互斥，沿用「未选中带白色边框」的 toggletStyle。 */
   private static void renderMirrorFireBlock(Table var0, String layerName) {
      JsonValue lv = layerNode(root, layerName);
      if (lv == null || !lv.getBoolean("mirror", false)) return;
      JsonValue w = lv.get("weapon");
      boolean alt = w == null || w.getBoolean("mirrorAlternate", true);   // 缺省=交替（与原版双管一致）
      var0.add("[gold]镜像射击 Mirror Fire[]").left().padTop(4.0F);
      var0.row();
      Table r = new Table();
      TextButton together = new TextButton("同时射击", toggletStyle(!alt));
      together.setChecked(!alt);
      together.addListener(new ClickListener() {
         @Override public void clicked(InputEvent e, float x, float y) {
            if (!alt) return;                       // 已经是同时射击
            setLayerWeaponField(root, layerName, "mirrorAlternate", null, false);
            save();
            refreshLayers();
         }
      });
      r.add(together).size(110.0F, 30.0F).padRight(6.0F);
      TextButton alternate = new TextButton("交替射击", toggletStyle(alt));
      alternate.setChecked(alt);
      alternate.addListener(new ClickListener() {
         @Override public void clicked(InputEvent e, float x, float y) {
            if (alt) return;
            setLayerWeaponField(root, layerName, "mirrorAlternate", null, true);
            save();
            refreshLayers();
         }
      });
      r.add(alternate).size(110.0F, 30.0F).padRight(8.0F);
      // 11/30 用户要求：这行灰色说明（同时=同帧齐射；交替=左右轮换）并入「帮助」。
      var0.add(r).left().padTop(2.0F);
      var0.row();
   }

   /** 11/7 初版门控（保留供回归判据锁定历史边界）：仅 ItemTurret 系。 */
   private static boolean isItemTurretBase() {
      String t = root.getString("animBaseType", "");
      if (t.isEmpty()) t = root.getString("type", "");
      String l = t.toLowerCase();
      return l.equals("itemturret") || l.equals("newtest.turretbarrel") || l.contains("itemturret");
   }

   /** 11/7 扩：ItemTurret / PowerTurret / LaserTurret 三系都有对应运行时类，均可挂独立武器。 */
   private static boolean supportsIndependentWeapons() {
      String t = root.getString("animBaseType", "");
      if (t.isEmpty()) t = root.getString("type", "");
      String l = t.toLowerCase();
      return l.contains("itemturret") || l.contains("turretbarrel")
         || l.contains("powerturret") || l.contains("turretpowerbarrel")
         || l.contains("laserturret") || l.contains("turretlaserbarrel");
   }

   /** 能量炮塔系：主弹种是 shootType，额外武器若要不同弹种需另配 ammoTypes。 */
   private static boolean isEnergyTurretBase() {
      String t = root.getString("animBaseType", "");
      if (t.isEmpty()) t = root.getString("type", "");
      String l = t.toLowerCase();
      return l.contains("power") || l.contains("laser");
   }

   /**
    * 射击系列：弹药（全在本门弹药表里）→ 射击频率 → 开火点 → 镜像射击。
    * 12/2：原「不消耗资源射出的弹药」一栏（弹种名 / 选择已编辑子弹 / 资源消耗总开关）整段删除，
    * 弹药与资源统一由下方弹药表表达（资源=空 即不消耗），不再另开入口。
    * 12/1(7)：附加消耗（电力/热量）在每条弹药行各填各的（见 renderAmmoRow）。
    * 每层武器由行内「是否成为武器」勾选开关显式启用（默认不勾=非武器）；勾选后填任意字段即写入本门 weapon 节点。
    */
   private static void renderLayerWeaponRows(Table var0, String layerName) {
      if (!supportsIndependentWeapons()) {
         return;   // 标题条已给「类型不支持（见帮助）」短标记，不再铺长文字
      }

      // 12/2 用户要求：删除「不消耗资源射出的弹药」整段（弹种名 / 选择已编辑子弹 / 资源消耗总开关）——
      // 下方弹药表每行自带「弹药 + 资源」，资源留空即不消耗，功能已被完全覆盖，此处再开一个入口属于重复。
      // 12/1(7)：附加消耗（电力/热量）仍在每条弹药行里各填各的。
      //
      // 12/2：每门武器各一张独立弹药表 —— 这里只渲染归属本门（owner=layerName）的行，
      // 新建行也打上本门 owner；改一门不会动其它门的表（数据按行归属，运行/编译同样按归属分派）。
      renderTurretAmmoTypes(var0, layerName);

      // 射击频率放在「资源→弹药」之后：先看清吃什么、打什么，再看节奏。
      var0.add("[gold]射击频率[]").left().padTop(4.0F);
      var0.row();
      List<String> fireKeys = new ArrayList<>();
      for (String key : WEAPON_FIRE_KEYS) if (!key.equals("ammo")) fireKeys.add(key);
      List<String> rowKeys = new ArrayList<>();
      for (String key : fireKeys) {
         rowKeys.add(key);
         if (rowKeys.size() == 3) {
            addLayerWeaponRow(var0, layerName, rowKeys);
            rowKeys = new ArrayList<>();
         }
      }
      if (!rowKeys.isEmpty()) addLayerWeaponRow(var0, layerName, rowKeys);
   }

   /** 附加消耗开关的读写：直接落在本门 weapon 节点（电力/热量已下放到弹药行）。 */
   private static String layerWeaponExtraText(String layerName, String key) {
      JsonValue w = layerWeaponNode(root, layerName);
      JsonValue v = w == null ? null : w.get(key);
      if (v == null || !v.isNumber()) return "";
      double d = v.asDouble();
      if (!Double.isInfinite(d) && !Double.isNaN(d) && d == Math.rint(d)) return Long.toString((long) d);
      return Double.toString(d);
   }

   private static void setLayerWeaponExtraNum(String layerName, String key, String text) {
      setLayerWeaponEnabled(root, layerName, true);
      JsonValue lv = layerNode(root, layerName);
      JsonValue w = lv == null ? null : lv.get("weapon");
      if (w == null) return;
      String t = text == null ? "" : text.trim();
      Double num = null;
      if (!t.isEmpty()) {
         try {
            num = Double.valueOf(Double.parseDouble(t));
         } catch (NumberFormatException ignored) {
            return;   // 输入中间态（"-"、"1."）不写盘
         }
      }
      while (w.get(key) != null) w.remove(key);
      if (num != null) w.addChild(key, new JsonValue(num.doubleValue()));
   }

   /** 弹药显名：工程 moddata/bullets 里的显示名 → 类型中文释义。不铺内名给用户看。 */
   private static String bulletDisplayName(JsonValue bullet) {
      if (bullet == null || !bullet.isObject()) return "";
      String nm = bullet.getString("name", "");
      if (!nm.isEmpty()) {
         try {
            if (mod != null) {
               Path p = ModManager.projectRoot(mod).resolve("moddata/bullets").resolve(nm + ".json");
               if (Files.isRegularFile(p)) {
                  String t = ContentNames.display(mod, p);
                  if (t != null && !t.isEmpty()) return t;
               }
            }
         } catch (Throwable ignored) {}
      }
      String meaning = AmmoEditorUI.bulletTypeMeaning(bullet);
      if (meaning != null && !meaning.isEmpty()) return meaning;
      return nm;
   }


   /** 当前武器的资源类型：缺省按物品（item）处理。 */
   private static String layerResourceType(String layerName) {
      String t = layerWeaponText(root, layerName, "resourceType");
      return t == null || t.trim().isEmpty() ? "item" : t.trim().toLowerCase();
   }

   /** 资源数值单位随类型变化：物品=个/发，液体/气体=单位/发，电力=电力/发，热量=热量/发。 */
   private static String resourceUnit(String type, String name) {
      if (type.equals("power")) return "电力/发";
      if (type.equals("heat")) return "热量/发";
      if (type.equals("liquid")) {
         try {
            mindustry.type.Liquid li = Vars.content.liquid(name);
            if (li != null && li.gas) return "单位/发（气体）";
         } catch (Throwable ignored) {}
         return "单位/发";
      }
      return "个/发";
   }

   /** 资源显示名：电力/热量不用名字；物品/液体/气体带分类标签。 */
   private static String resourceDisplay(String type, String name) {
      if (type.equals("power")) return "电力";
      if (type.equals("heat")) return "热量";
      if (name == null || name.trim().isEmpty()) return "未选";
      String disp = name;
      String kind = "物品";
      try {
         if (type.equals("liquid")) {
            mindustry.type.Liquid li = Vars.content.liquid(name);
            if (li != null) {
               kind = li.gas ? "气体" : "液体";
               if (li.localizedName != null && !li.localizedName.isEmpty()) disp = li.localizedName + " (" + name + ")";
            }
         } else {
            mindustry.type.Item it = Vars.content.item(name);
            if (it != null) {
               kind = "固体";
               if (it.localizedName != null && !it.localizedName.isEmpty()) disp = it.localizedName + " (" + name + ")";
            }
         }
      } catch (Throwable ignored) {}
      return disp + "（" + kind + "）";
   }

   /** 写入武器节点的资源类型/名称（字符串字段，空值即删键）。 */
   private static void setLayerWeaponResource(String layerName, String type, String name) {
      setLayerWeaponEnabled(root, layerName, true);
      setLayerWeaponField(root, layerName, "resourceType", type == null ? "" : type, false);
      setLayerWeaponField(root, layerName, "resource", name == null ? "" : name, false);
   }

   /** 按页面排序，判断该层是否第一门启用的武器（炮塔级 ammoTypes 表只渲染一次）。 */
   private static boolean isFirstEnabledWeaponLayer(String layerName) {
      JsonValue layers = root.get("texLayers");
      if (layers == null) return false;
      for (JsonValue lv : sortedLayers(layers)) {
         JsonValue w = lv.get("weapon");
         if (w != null && w.isObject() && w.getBoolean("enabled", false)) {
            return weaponLayerKey(lv).equals(layerName);
         }
      }
      return false;
   }

   /**
    * 炮塔级弹药表（12/1(3) 重构）：不再按资源种类分块 —— 一行一颗弹药，资源行内自选，
    * 可以是物品 / 液体 / 气体，也可以留「空」（= 不消耗资源）；换资源就是就地跨类互换。
    * 引擎侧仍是 ammoTypes / liquidAmmoTypes / freeAmmoTypes 三张键表，写盘前由 compileAmmoRows() 派生。
    */
   private static void renderTurretAmmoTypes(Table var0, String ownerKey) {
      if (!"ammoTypes".equals(ammoField())) return;   // 能量/激光炮塔是单发 shootType，不铺这张表
      ensureAmmoRows();
      // 12/2：每门武器各自一张独立弹药表 —— 老行（没有 owner 键）归第一门渲染到的武器，之后各管各的。
      adoptAmmoRows(ownerKey);
      seedRowCostsFromWeapons();

      var0.add("[gold]弹药（弹药 → 资源：固体/液体/气体都能选，留空=不消耗。只属于本门武器，各门互不影响）[]")
         .left().padTop(6.0F);
      var0.row();
      JsonValue rows = ammoRowList(false);
      JsonValue first = null;
      if (rows != null) {
         for (JsonValue r = rows.child; r != null; r = r.next) {
            String o = (r.getString("owner", "") + "").trim();
            if (o.isEmpty() || o.equals(ownerKey)) { first = r; break; }
         }
      }
      if (first == null) {
         var0.add("[gray]（本门还没有弹药；点「+ 添加弹药」新建，资源选「空」就是不消耗资源）[]").left();
         var0.row();
      } else {
         // 休眠判定：同一资源只认第一条（引擎的键表一个资源只能存一颗弹药），资源=空的免费弹药同样只认第一条。
         // 12/2：只在「本门武器的行」里判重，别的武器的同资源行不算。
         java.util.HashSet<String> used = new java.util.HashSet<>();
         int freeSeen = 0, idx = 0;
         for (JsonValue r = rows.child; r != null; r = r.next, idx++) {
            String o = (r.getString("owner", "") + "").trim();
            if (!o.isEmpty() && !o.equals(ownerKey)) continue;
            String res = r.getString("res", "");
            if (res == null) res = "";
            res = res.trim();
            boolean dormant, dupHint = false;
            if (res.isEmpty()) {
               // 空资源行：同资源口径一样 —— 第一条生效，后面的行由行内「使用方式」决定怎么打。
               dormant = freeSeen > 0;
               if (rowBullet(r) != null) freeSeen++;
               dupHint = dormant && rowBullet(r) != null;
            } else {
               dormant = !used.add(res);
               dupHint = dormant && rowBullet(r) != null;
            }
            renderAmmoRow(var0, r, idx, dormant, dupHint, ownerKey);
         }
      }

      B.button(var0, "+ 添加弹药", "Add Ammo", () -> pickAmmoTypeItem(null, ownerKey), 150.0F, 30.0F).left().padTop(4.0F);
      var0.row();
   }

   /** 12/2：老工程迁移 —— 没有 owner 的弹药行按「每门武器各复制一份」摊到所有已启用武器上。
    *  这样老内容开门后每门武器都保留原来的表（行为不变），之后各改各的、互不影响。 */
   private static void adoptAmmoRows(String ownerKey) {
      JsonValue rows = ammoRowList(false);
      if (rows == null) return;
      java.util.List<String> keys = new java.util.ArrayList<>();
      JsonValue layers = root.get("texLayers");
      if (layers != null && layers.isArray()) {
         for (JsonValue lv : sortedLayers(layers)) {
            String nm = lv.getString("name", "");
            if (nm.isEmpty()) continue;
            String bi = lv.getString("builtin", "");
            String k = nm + (bi.isEmpty() ? "" : "#" + bi);
            if (layerWeaponEnabled(root, k)) keys.add(k);
         }
      }
      if (keys.isEmpty()) return;
      java.util.List<JsonValue> legacy = new java.util.ArrayList<>();
      for (JsonValue r = rows.child; r != null; r = r.next) {
         String o = (r.getString("owner", "") + "").trim();
         if (o.isEmpty()) legacy.add(r);
      }
      if (legacy.isEmpty()) return;
      String firstKey = keys.get(0);
      for (JsonValue r : legacy) {
         String json = r.toJson(OutputType.json);
         while (r.get("owner") != null) r.remove("owner");
         r.addChild("owner", new JsonValue(firstKey));
         r.size++;
         for (int i = 1; i < keys.size(); i++) {
            JsonValue copy = new JsonReader().parse(json);
            while (copy.get("owner") != null) copy.remove("owner");
            copy.addChild("owner", new JsonValue(keys.get(i)));
            copy.size++;
            rows.addChild("0", copy);
            rows.size++;
         }
      }
   }

   /**
    * 12/1(7)：附加消耗从「武器级」搬到「弹药行」。老工程只在 weapon 节点里有 powerPerShot/heatPerShot，
    * 这里补一次：按武器 ammo 找到它命中的第一条行（ammo 为空 ⇒ 第一条空资源行），只在该行还没有
    * power/heat 键时拷过去；用户清空过的行会写死 0，不会被反复回填。
    */
   private static void seedRowCostsFromWeapons() {
      JsonValue rows = ammoRowList(false);
      if (rows == null || rows.child == null) return;
      JsonValue layers = root.get("texLayers");
      if (layers != null && layers.isArray()) {
         for (JsonValue lv : layers) {
            if (lv == null || !lv.isObject()) continue;
            JsonValue w = lv.get("weapon");
            if (w == null || !w.isObject() || !w.getBoolean("enabled", false)) continue;
            String nm = lv.getString("name", "");
            if (nm.isEmpty()) continue;
            String bi = lv.getString("builtin", "");
            seedWeaponRowCosts(w, nm + (bi.isEmpty() ? "" : "#" + bi), rows);
         }
      }
      JsonValue list = root.get("texWeapons");
      if (list != null && list.isArray()) {
         for (JsonValue w : list) if (w != null && w.isObject()) seedWeaponRowCosts(w, "", rows);
      }
   }

   /** 12/2：把某门武器的 powerPerShot/heatPerShot 补到「属于本门」的第一条对应资源行（只补没有的键）。 */
   private static void seedWeaponRowCosts(JsonValue w, String ownerKey, JsonValue rows) {
      float pps = Math.max(0f, w.getFloat("powerPerShot", 0f));
      float hps = Math.max(0f, w.getFloat("heatPerShot", 0f));
      if (pps <= 0f && hps <= 0f) return;
      String am = (w.getString("ammo", "") + "").trim();
      for (JsonValue r = rows.child; r != null; r = r.next) {
         if (rowBullet(r) == null) continue;
         if (!ownerKey.isEmpty()) {
            String ro = (r.getString("owner", "") + "").trim();
            if (!ro.isEmpty() && !ro.equals(ownerKey)) continue;
         }
         String res = (r.getString("res", "") + "").trim();
         if (am.isEmpty() ? !res.isEmpty() : !am.equals(res)) continue;
         if (r.get("power") == null && pps > 0f) {
            r.addChild("power", new JsonValue(pps));
            r.size++;
         }
         if (r.get("heat") == null && hps > 0f) {
            r.addChild("heat", new JsonValue(hps));
            r.size++;
         }
         break;
      }
   }

   /**
    * 弹药行的唯一列表：root.ammoRows[{bullet,res,count}]；create=true 时缺则建空数组。
    */   private static JsonValue ammoRowList(boolean create) {
      JsonValue a = root == null ? null : root.get("ammoRows");
      if ((a == null || !a.isArray()) && create && root != null) {
         while (root.get("ammoRows") != null) root.remove("ammoRows");
         a = new JsonValue(ValueType.array);
         root.addChild("ammoRows", a);
         root.size++;
      }
      return a == null || !a.isArray() ? null : a;
   }

   /** 老工程迁移：ammoTypes / liquidAmmoTypes / freeAmmoTypes → ammoRows（只做一次，不改引擎键）。 */
   private static void ensureAmmoRows() {
      if (root == null) return;
      JsonValue a = root.get("ammoRows");
      if (a != null && a.isArray()) return;
      JsonValue arr = new JsonValue(ValueType.array);
      JsonValue items = root.get("ammoTypes");
      if (items != null && items.isObject()) {
         for (JsonValue e = items.child; e != null; e = e.next) {
            if (e.name == null || e.name.isEmpty()) continue;
            arr.addChild("0", newAmmoRow(e, e.name, ammoShotsGet(e.name)));
            arr.size++;
         }
      }
      JsonValue liq = root.get("liquidAmmoTypes");
      if (liq != null && liq.isObject()) {
         for (JsonValue e = liq.child; e != null; e = e.next) {
            if (e.name == null || e.name.isEmpty()) continue;
            arr.addChild("0", newAmmoRow(e, e.name, liquidAmountGet(e.name)));
            arr.size++;
         }
      }
      JsonValue free = root.get("freeAmmoTypes");
      if (free != null && free.isArray()) {
         for (JsonValue e = free.child; e != null; e = e.next) {
            if (e.child == null) continue;
            arr.addChild("0", newAmmoRow(e, "", 0));
            arr.size++;
         }
      }
      while (root.get("ammoRows") != null) root.remove("ammoRows");
      root.addChild("ammoRows", arr);
      root.size++;
   }

   /** 新弹药行：{bullet, res, count}。 */
   private static JsonValue newAmmoRow(JsonValue bullet, String res, int count) {
      JsonValue r = new JsonValue(ValueType.object);
      if (bullet != null && bullet.child != null) {
         r.addChild("bullet", copyJson(bullet));
         r.size++;
      }
      r.addChild("res", new JsonValue(res == null ? "" : res.trim()));
      r.size++;
      r.addChild("count", new JsonValue(Math.max(0, count)));
      r.size++;
      return r;
   }

   private static JsonValue copyJson(JsonValue v) {
      return new JsonReader().parse(v.toJson(OutputType.json));
   }

   /** 行里的子弹（没有就 null）。 */
   private static JsonValue rowBullet(JsonValue row) {
      if (row == null) return null;
      JsonValue b = row.get("bullet");
      return b == null || !b.isObject() || b.child == null ? null : b;
   }

   /**
    * ammoRows → 引擎键表：同一资源只有第一条进表（其余同资源行自动休眠，不写键）；
    * 资源=空的行按顺序进 freeAmmoTypes（运行时只认 [0]）。数量写回 ammoShots / liquidAmmoAmounts。
    */
   private static void compileAmmoRows() {
      JsonValue rows = ammoRowList(false);
      if (rows == null) return;
      while (root.get("ammoTypes") != null) root.remove("ammoTypes");
      while (root.get("liquidAmmoTypes") != null) root.remove("liquidAmmoTypes");
      while (root.get("freeAmmoTypes") != null) root.remove("freeAmmoTypes");
      while (root.get("freeAmmoModes") != null) root.remove("freeAmmoModes");
      while (root.get("freeAmmoPower") != null) root.remove("freeAmmoPower");
      while (root.get("freeAmmoHeat") != null) root.remove("freeAmmoHeat");
      while (root.get("ammoShots") != null) root.remove("ammoShots");
      while (root.get("liquidAmmoAmounts") != null) root.remove("liquidAmmoAmounts");
      while (root.get("ammoTableRes") != null) root.remove("ammoTableRes");
      while (root.get("ammoTableBullets") != null) root.remove("ammoTableBullets");
      while (root.get("ammoTableModes") != null) root.remove("ammoTableModes");
      while (root.get("ammoTablePower") != null) root.remove("ammoTablePower");
      while (root.get("ammoTableHeat") != null) root.remove("ammoTableHeat");
      while (root.get("ammoTableOwner") != null) root.remove("ammoTableOwner");
      while (root.get("ammoTableCount") != null) root.remove("ammoTableCount");

      JsonValue items = null, liqs = null, free = null, shots = null, amounts = null;
      java.util.List<String> freeModes = null;
      java.util.List<Float> freePw = null, freeHt = null;
      // 12/1(9)：整张表逐行下发（含同资源的第 2 条起）—— 运行时不必依赖武器节点 ammo 就能拿到全部行。
      // 12/2：再加两列 —— owner（每行归属哪门武器，""=炮塔级共用）与 count（每行自己的数量）。
      JsonValue tRes = null, tBul = null, tMode = null, tPw = null, tHt = null, tOwn = null, tCnt = null;
      for (JsonValue r = rows.child; r != null; r = r.next) {
         JsonValue bullet = rowBullet(r);
         if (bullet == null) continue;                       // 弹药没填：整行不参与编译
         String res = r.getString("res", "");
         if (res == null) res = "";
         res = res.trim();
         // 资源名在本次加载的内容表里不存在（旧工程改名/手填错名）：整行不参与编译，
         // 否则逐行数组会把它当「空资源」在游玩里空放。
         if (!res.isEmpty() && Vars.content.item(res) == null && Vars.content.liquid(res) == null) continue;
         String rowMode = (r.getString("mode", "") + "").trim();
         String rowOwner = (r.getString("owner", "") + "").trim();
         int count = Math.max(0, r.getInt("count", 1));
         float rowPw = Math.max(0f, r.getFloat("power", 0f));
         float rowHt = Math.max(0f, r.getFloat("heat", 0f));
         if (tRes == null) {
            tRes = new JsonValue(ValueType.array);
            tBul = new JsonValue(ValueType.array);
            tMode = new JsonValue(ValueType.array);
            tPw = new JsonValue(ValueType.array);
            tHt = new JsonValue(ValueType.array);
            tOwn = new JsonValue(ValueType.array);
            tCnt = new JsonValue(ValueType.array);
         }
         tRes.addChild("0", new JsonValue(res)); tRes.size++;
         tBul.addChild("0", copyJson(bullet)); tBul.size++;
         tMode.addChild("0", new JsonValue(rowMode)); tMode.size++;
         tPw.addChild("0", new JsonValue(rowPw)); tPw.size++;
         tHt.addChild("0", new JsonValue(rowHt)); tHt.size++;
         tOwn.addChild("0", new JsonValue(rowOwner)); tOwn.size++;
         tCnt.addChild("0", new JsonValue(count)); tCnt.size++;
         if (res.isEmpty()) {
            // 12/2：只有炮塔级共用行（owner 空）才镜像进块级免费表；某门武器自己的空资源行只走逐行数组，
            // 否则会被其它武器看见（正是「各门互相串台」的根源）。
            if (!rowOwner.isEmpty()) continue;
            if (free == null) free = new JsonValue(ValueType.array);
            free.addChild("0", copyJson(bullet));
            free.size++;
            // 12/1(6)：空资源同样支持四档使用方式 —— 与 freeAmmoTypes 平行的模式数组（下标对齐）。
            String fm = (r.getString("mode", "") + "").trim();
            if (freeModes == null) freeModes = new java.util.ArrayList<>();
            freeModes.add(fm);
            // 12/1(7)：附加消耗与 freeAmmoTypes 同序（缺省 0）。
            if (freePw == null) { freePw = new java.util.ArrayList<>(); freeHt = new java.util.ArrayList<>(); }
            freePw.add(Math.max(0f, r.getFloat("power", 0f)));
            freeHt.add(Math.max(0f, r.getFloat("heat", 0f)));
            continue;
         }
         if (Vars.content.item(res) != null) {
            if (items == null) items = new JsonValue(ValueType.object);
            if (items.get(res) != null) continue;   // 同资源第二条起：休眠，弹种与数量都不写
            items.addChild(res, copyJson(bullet));
            items.size++;
            if (count != 1) {
               if (shots == null) shots = new JsonValue(ValueType.object);
               shots.addChild(res, new JsonValue(count));
               shots.size++;
            }
         } else if (Vars.content.liquid(res) != null) {
            if (liqs == null) liqs = new JsonValue(ValueType.object);
            if (liqs.get(res) != null) continue;    // 同资源第二条起：休眠
            liqs.addChild(res, copyJson(bullet));
            liqs.size++;
            if (count != 1) {
               if (amounts == null) amounts = new JsonValue(ValueType.object);
               amounts.addChild(res, new JsonValue(count));
               amounts.size++;
            }
         }
      }
      if (items != null) { root.addChild("ammoTypes", items); root.size++; }
      if (liqs != null) { root.addChild("liquidAmmoTypes", liqs); root.size++; }
      if (free != null) { root.addChild("freeAmmoTypes", free); root.size++; }
      if (free != null && freeModes != null) {
         boolean any = false;
         for (String m : freeModes) if (m != null && !m.isEmpty()) { any = true; break; }
         if (any) {   // 全空 = 老行为（只打第一条），不写这个键，旧内容零变化
            JsonValue fm = new JsonValue(ValueType.array);
            for (String m : freeModes) {
               fm.addChild("0", new JsonValue(m == null ? "" : m));
               fm.size++;
            }
            root.addChild("freeAmmoModes", fm);
            root.size++;
         }
      }
      if (free != null && freePw != null) {
         // 12/1(7)：全 0 不写键（旧内容零变化）；任一 >0 才写与 freeAmmoTypes 同序的数组。
         boolean any = false;
         for (float f : freePw) if (f > 0f) { any = true; break; }
         for (float f : freeHt) if (f > 0f) { any = true; break; }
         if (any) {
            JsonValue pp = new JsonValue(ValueType.array), hh = new JsonValue(ValueType.array);
            for (int i = 0; i < freePw.size(); i++) {
               pp.addChild("0", new JsonValue(freePw.get(i)));
               pp.size++;
               hh.addChild("0", new JsonValue(freeHt.get(i)));
               hh.size++;
            }
            root.addChild("freeAmmoPower", pp);
            root.size++;
            root.addChild("freeAmmoHeat", hh);
            root.size++;
         }
      }
      if (shots != null) { root.addChild("ammoShots", shots); root.size++; }
      if (amounts != null) { root.addChild("liquidAmmoAmounts", amounts); root.size++; }
      if (tRes != null) {
         root.addChild("ammoTableRes", tRes); root.size++;
         root.addChild("ammoTableBullets", tBul); root.size++;
         root.addChild("ammoTableModes", tMode); root.size++;
         root.addChild("ammoTablePower", tPw); root.size++;
         root.addChild("ammoTableHeat", tHt); root.size++;
         root.addChild("ammoTableOwner", tOwn); root.size++;
         root.addChild("ammoTableCount", tCnt); root.size++;
      }
   }

   /**
    * 一行弹药：弹药 / 资源 / 数量 / 电力 / 热量 / 删除（同类重复行不再标「不休眠/不使用」，只看下方 4 个开关）。
    * 数量口径不变：固体 = 1 个资源给 N 发（发/个），液体/气体 = 每发 N 单位（单位/发），0 = 不消耗。
    */
   private static void renderAmmoRow(Table var0, JsonValue row, int idx, boolean dormant, boolean dupHint,
                                     String ownerKey) {
      String res = row.getString("res", "");
      if (res == null) res = "";
      res = res.trim();
      boolean empty = res.isEmpty();
      boolean liquid = !empty && !isItemAmmo(res);
      Table r = new Table();
      r.left();
      JsonValue bullet = rowBullet(row);
      String bulletName = bullet == null ? "" : bulletDisplayName(bullet);
      r.add("弹药").left().width(40.0F).padRight(2.0F).color(Color.lightGray);
      TextField bulletTf = new TextField(bulletName);
      bulletTf.setDisabled(true);
      if (bulletName.isEmpty()) bulletTf.setMessageText("未选子弹");
      r.add(bulletTf).width(200.0F).height(30.0F).padRight(4.0F);
      B.button(r, "选择子弹", "Pick", () -> pickAmmoRowBullet(row), 88.0F, 30.0F).padRight(12.0F);

      r.add("资源").left().width(40.0F).padRight(2.0F).color(Color.lightGray);
      String resName = empty ? "空（不消耗）" : (liquid ? liquidDisplayName(res) : itemDisplayName(res));
      TextField resTf = new TextField(resName);
      resTf.setDisabled(true);
      r.add(resTf).width(120.0F).height(30.0F).padRight(4.0F);
      B.button(r, "选择资源", "Pick", () -> pickAmmoTypeItem(row, ownerKey), 88.0F, 30.0F).padRight(12.0F);

      r.add("数量").left().width(40.0F).padRight(2.0F).color(Color.lightGray);
      // 数量是「资源」的属性而不是「弹药」的：引擎一个资源只存一条弹药，同资源只有第一条的数量写进
      // ammoShots / liquidAmmoAmounts，所以后面同资源的行共用它 —— 这里显示共用值并锁住输入框，
      // 避免「界面能填、引擎不认」（12/1(5)：射哪颗弹就扣该资源的那一份，份量只有一份口径）。
      // 12/2：每行数量各算各的（运行时按行 ammoTableCount 扣），不再跨行/跨武器共用同一份。
      boolean follow = false;
      int cnt = Math.max(0, row.getInt("count", 1));
      TextField cntTf = new TextField(empty ? "" : (cnt == 1 ? "" : Integer.toString(cnt)));
      cntTf.setMaxLength(4);
      cntTf.setMessageText(empty ? "—" : "1");
      if (empty) {
         cntTf.setDisabled(true);
      } else {
         cntTf.changed(() -> setAmmoRowCount(row, cntTf.getText()));
      }
      r.add(cntTf).width(56.0F).height(30.0F).padRight(2.0F);
      r.add(empty || !liquid ? "[gray]发/个[]" : "[gray]单位/发[]").padRight(follow ? 4.0F : 8.0F);
      if (follow) r.add("[gray]共用[]").padRight(6.0F);
      String mode = row.getString("mode", "");
      if (mode == null) mode = "";
      mode = mode.trim();
      // 12/1(8)：行尾不再标注「不使用 / 休眠」这类做法文字 —— 重名行下方本来就有 4 个使用方式开关，
      // 开关状态就是当前做法，再写一遍属于重复信息（用户要求删除）。
      // 12/1(7)：附加消耗并在同一行（12/1(8) 用户要求：不再单开第二排，只留「__ 电力/发；__ 热量/发」）。
      // 空/0 = 不消耗；主弹药行写本门 powerPerShot/heatPerShot，同资源第 2 条起写 ammoAltPower/ammoAltHeat，
      // 空资源行写块级 freeAmmoPower/freeAmmoHeat。
      TextField pwTf = new TextField(rowNumText(row.get("power")));
      pwTf.setMaxLength(10);
      pwTf.setMessageText("0");
      if (bullet == null) {
         pwTf.setDisabled(true);   // 弹药没填：整行不参与编译，这里也不收输入
      } else {
         pwTf.changed(() -> setAmmoRowCost(row, "power", pwTf.getText()));
      }
      r.add(pwTf).width(48.0F).height(30.0F).padRight(2.0F);
      r.add("[gray]电力/发[]").padRight(8.0F);
      TextField htTf = new TextField(rowNumText(row.get("heat")));
      htTf.setMaxLength(10);
      htTf.setMessageText("0");
      if (bullet == null) {
         htTf.setDisabled(true);
      } else {
         htTf.changed(() -> setAmmoRowCost(row, "heat", htTf.getText()));
      }
      r.add(htTf).width(48.0F).height(30.0F).padRight(2.0F);
      r.add("[gray]热量/发[]").padRight(8.0F);
      B.button(r, "删除", "Del", () -> {
         JsonValue list = ammoRowList(false);
         if (list != null && idx < list.size) list.remove(idx);
         compileAmmoRows();
         syncAmmoShotsToWeapons();
         save();
         refreshLayers();
      }, 66.0F, 30.0F);
      var0.add(r).left().padTop(2.0F);
      var0.row();
      if (dupHint) {
         // 12/1(4)：同一资源的多条弹药各选一种使用方式，开关立即生效。
         // 12/1(8)：只删行尾「不使用 / 休眠」这类做法文字（下方 4 个开关已表达做法）；
         // 这句提示保留（用户明确：只删「不使用」那一处，其余不动）。
         var0.add(empty
            ? "[lightgray]因不消耗资源与同武器的其它弹药相同，请选择使用方式：[]"
            : "[lightgray]因消耗资源与同武器的其它弹药相同，请选择使用方式：[]")
            .left().padLeft(42.0F);
         var0.row();
         var0.add(ammoModeSwitches(row, mode)).left().padLeft(42.0F).padTop(1.0F);
         var0.row();
      }
   }

   /** 四个使用方式开关（互斥，点中即生效；再点一下回到「不使用」）。 */
   private static Table ammoModeSwitches(JsonValue row, String cur) {
      Table t = new Table();
      t.left();
      String[] vals = {"", "seq", "sim", "rand"};
      String[] names = {"不使用", "依次射击", "同时射击", "随机射击"};
      for (int i = 0; i < vals.length; i++) {
         final String v = vals[i];
         CheckBox cb = new CheckBox("");
         cb.setChecked(cur.equals(v));
         cb.changed(() -> {
            setAmmoRowMode(row, cb.isChecked() ? v : "");
            save();
            refreshLayers();
         });
         t.add(names[i]).padRight(2.0F);
         t.add(cb).padRight(10.0F);
      }
      return t;
   }

   /** 写回一行的使用方式：""=不使用 / seq=依次 / sim=同时 / rand=随机；随即重编译到武器节点。 */
   private static void setAmmoRowMode(JsonValue row, String mode) {
      if (row == null) return;
      String m = mode == null ? "" : mode.trim();
      while (row.get("mode") != null) row.remove("mode");
      row.addChild("mode", new JsonValue(m));
      row.size++;
      syncAmmoVariantBullets();
   }

   /**
    * 同资源多弹药（12/1(4)）：把每个资源第 2 条起的弹药行（模式非「不使用」）编译到
    * 引用该资源的武器节点 —— ammoAltBullets[]（子弹）+ ammoAltModes[]（模式，一一对应）。
    * 运行时按顶层 weaponBullets[] 取弹：依次/随机换主弹位，同时射击跟发。
    */
   private static void syncAmmoVariantBullets() {
      if (root == null) return;
      JsonValue layers = root.get("texLayers");
      if (layers != null && layers.isArray()) {
         for (JsonValue lv : layers) {
            if (lv == null || !lv.isObject()) continue;
            String nm = lv.getString("name", "");
            String bi = lv.getString("builtin", "");
            applyAmmoVariants(lv.get("weapon"), nm.isEmpty() ? "" : nm + (bi.isEmpty() ? "" : "#" + bi));
         }
      }
      JsonValue list = root.get("texWeapons");
      if (list != null && list.isArray()) {
         for (JsonValue w : list) applyAmmoVariants(w, "");
      }
   }

   private static void applyAmmoVariants(JsonValue w, String ownerKey) {
      if (w == null || !w.isObject()) return;
      while (w.get("ammoAltBullets") != null) w.remove("ammoAltBullets");
      while (w.get("ammoAltModes") != null) w.remove("ammoAltModes");
      while (w.get("ammoAltPower") != null) w.remove("ammoAltPower");
      while (w.get("ammoAltHeat") != null) w.remove("ammoAltHeat");
      String am = w.getString("ammo", "");
      if (am == null) am = "";
      am = am.trim();
      if (am.isEmpty()) return;
      JsonValue rows = ammoRowList(false);
      if (rows == null) return;
      JsonValue bullets = null, modes = null, powers = null, heats = null;
      JsonValue primary = null;
      boolean primarySeen = false;
      for (JsonValue r = rows.child; r != null; r = r.next) {
         if (!am.equals((r.getString("res", "") + "").trim())) continue;
         // 12/2：只看本门武器的行（每门一张独立表），别的武器同资源行不参与本门的额外弹编译。
         if (!ownerKey.isEmpty()) {
            String ro = (r.getString("owner", "") + "").trim();
            if (!ro.isEmpty() && !ro.equals(ownerKey)) continue;
         }
         JsonValue bullet = rowBullet(r);
         if (bullet == null) continue;             // 弹药未填：不参与编译
         if (!primarySeen) {                       // 第一条是该资源的主弹药（已在 ammoTypes/liquidAmmoTypes）
            primarySeen = true;
            primary = r;
            continue;
         }
         String md = r.getString("mode", "");
         if (md == null) md = "";
         md = md.trim();
         if (md.isEmpty() || "off".equals(md)) continue;   // 不使用：不编译，等于休眠
         if (bullets == null) {
            bullets = new JsonValue(ValueType.array);
            modes = new JsonValue(ValueType.array);
            powers = new JsonValue(ValueType.array);
            heats = new JsonValue(ValueType.array);
         }
         bullets.addChild("0", copyJson(bullet));
         bullets.size++;
         modes.addChild("0", new JsonValue(md));
         modes.size++;
         powers.addChild("0", new JsonValue(Math.max(0f, r.getFloat("power", 0f))));
         powers.size++;
         heats.addChild("0", new JsonValue(Math.max(0f, r.getFloat("heat", 0f))));
         heats.size++;
      }
      // 12/1(7)：附加消耗随弹药行走 —— 主弹药行 = 本门 powerPerShot/heatPerShot，额外弹药 = ammoAltPower/Heat。
      setWeaponCostNum(w, "powerPerShot", "usePower", primary == null ? 0f : primary.getFloat("power", 0f));
      setWeaponCostNum(w, "heatPerShot", "useHeat", primary == null ? 0f : primary.getFloat("heat", 0f));
      if (bullets != null && bullets.size > 0) {
         w.addChild("ammoAltBullets", bullets);
         w.size++;
         w.addChild("ammoAltModes", modes);
         w.size++;
         w.addChild("ammoAltPower", powers);
         w.size++;
         w.addChild("ammoAltHeat", heats);
         w.size++;
      }
   }

   /** 写本门每发电力/热量：>0 才写键并打开对应开关；0 = 删键（回到不消耗）。 */
   private static void setWeaponCostNum(JsonValue w, String numKey, String boolKey, float v) {
      while (w.get(numKey) != null) w.remove(numKey);
      if (v > 0f) {
         w.addChild(numKey, new JsonValue(v));
         w.size++;
         while (w.get(boolKey) != null) w.remove(boolKey);
         w.addChild(boolKey, new JsonValue(true));   // 老内容里可能存着 false，行内填了值就让开关跟着开
         w.size++;
      }
   }

   /** 该资源名是不是物品（不是就按液体/气体处理）。 */
   private static boolean isItemAmmo(String name) {
      if (name == null || name.isEmpty()) return false;
      try {
         return Vars.content.item(name) != null;
      } catch (Throwable ignored) {
         return false;
      }
   }

   /** 行内改数量：写回 ammoRows[].count，再派生键表（0 = 不消耗）。 */
   private static void setAmmoRowCount(JsonValue row, String text) {
      if (row == null) return;
      int n = 1;
      if (text != null) {
         String t = text.trim();
         if (!t.isEmpty()) {
            try {
               n = Math.max(0, Integer.parseInt(t));
            } catch (NumberFormatException ignored) {
               return;   // 输入中间态不写盘
            }
         }
      }
      while (row.get("count") != null) row.remove("count");
      row.addChild("count", new JsonValue(n));
      row.size++;
      syncAmmoRowCounts(row);
      compileAmmoRows();
      syncAmmoShotsToWeapons();
      save();
   }

   /** 行内数值显示：整数不带小数点，其余原样。 */
   private static String rowNumText(JsonValue v) {
      if (v == null || !v.isNumber()) return "";
      double d = v.asDouble();
      if (Double.isInfinite(d) || Double.isNaN(d)) return "";
      if (d == 0.0) return "";
      if (d == Math.rint(d)) return Long.toString((long) d);
      return Double.toString(d);
   }

   /** 行内「附加消耗」：写回 ammoRows[].power / .heat（每发数值，0 = 不消耗），再派生键表。 */
   private static void setAmmoRowCost(JsonValue row, String key, String text) {
      if (row == null) return;
      float v = 0f;
      if (text != null) {
         String t = text.trim();
         if (!t.isEmpty()) {
            try {
               v = Math.max(0f, Float.parseFloat(t));
            } catch (NumberFormatException ignored) {
               return;   // 输入中间态（"-"、"1."）不写盘
            }
         }
      }
      while (row.get(key) != null) row.remove(key);
      row.addChild(key, new JsonValue(v));   // 清空也写 0：与「从未设置」区分开，老值不再回填
      row.size++;
      compileAmmoRows();
      syncAmmoVariantBullets();
      save();
   }

   /** 同一资源真正落进引擎键表的那一行（数组里第一条：资源相同且弹药非空）。 */   private static JsonValue ammoResOwnerRow(String res) {
      JsonValue rows = ammoRowList(false);
      if (rows == null || res == null || res.isEmpty()) return null;
      for (JsonValue r = rows.child; r != null; r = r.next) {
         if (!res.equals((r.getString("res", "") + "").trim())) continue;
         if (rowBullet(r) == null) continue;
         return r;
      }
      return null;
   }

   /**
    * 同资源共用一个数量：一个资源在引擎里只有一条弹药（ammoTypes / liquidAmmoTypes 单键），
    * 份量也只能有一份口径 —— 改到哪一行都以「第一条」的值为准，其余同资源行跟着写同一个数。
    */
   private static void syncAmmoRowCounts(JsonValue row) {
      if (row == null) return;
      String res = (row.getString("res", "") + "").trim();
      if (res.isEmpty()) return;
      JsonValue owner = ammoResOwnerRow(res);
      if (owner == null) return;
      int cnt = Math.max(0, owner.getInt("count", 1));
      JsonValue rows = ammoRowList(false);
      if (rows == null) return;
      for (JsonValue r = rows.child; r != null; r = r.next) {
         if (!res.equals((r.getString("res", "") + "").trim())) continue;
         if (Math.max(0, r.getInt("count", 1)) == cnt) continue;
         while (r.get("count") != null) r.remove("count");
         r.addChild("count", new JsonValue(cnt));
         r.size++;
      }
   }

   /** 给某一行选子弹：数组元素没有稳定键名，按对象身份整段覆盖 bullet 字段。 */
   private static void pickAmmoRowBullet(JsonValue row) {
      if (row == null || mod == null) return;
      final JsonValue wrap = new JsonValue(ValueType.object);
      JsonValue b = rowBullet(row);
      JsonValue copy;
      if (b == null) {
         copy = new JsonValue(ValueType.object);
         copy.addChild("type", new JsonValue("BasicBulletType"));
         copy.size++;
      } else {
         copy = copyJson(b);
      }
      wrap.addChild("bullet", copy);
      wrap.size++;
      AmmoEditorUI.pickBulletInto(mod, wrap, () -> {
         JsonValue picked = wrap.get("bullet");
         if (picked != null && picked.child != null) {
            while (row.get("bullet") != null) row.remove("bullet");
            row.addChild("bullet", copyJson(picked));
            row.size++;
         }
         compileAmmoRows();
         syncAmmoShotsToWeapons();
         save();
         refreshLayers();
      });
   }

   /** 该液体名是不是气体（引擎里气体就是 gas=true 的 Liquid）。 */
   private static boolean isGasAmmo(String name) {
      if (name == null || name.isEmpty()) return false;
      try {
         mindustry.type.Liquid li = Vars.content.liquid(name);
         return li != null && li.gas;
      } catch (Throwable ignored) {
         return false;
      }
   }

   /** 资源显名：工程 content/items 里编辑过的显示名 → 引擎本地名 → 内名兜底。 */
   private static String itemDisplayName(String internal) {
      if (internal == null || internal.trim().isEmpty()) return "";
      String nm = internal.trim();
      try {
         if (mod != null) {
            String t = ContentNames.displayByEngineName(mod, "content/items", nm);
            if (t != null && !t.isEmpty()) return t;
         }
      } catch (Throwable ignored) {}
      try {
         mindustry.type.Item it = Vars.content.item(nm);
         if (it != null && it.localizedName != null && !it.localizedName.isEmpty()) return it.localizedName;
      } catch (Throwable ignored) {}
      return nm;
   }

   /** 液体/气体显名：同物品一套取法，只是换成 content/liquids 与 Liquid 表。 */
   private static String liquidDisplayName(String internal) {
      if (internal == null || internal.trim().isEmpty()) return "";
      String nm = internal.trim();
      try {
         if (mod != null) {
            String t = ContentNames.displayByEngineName(mod, "content/liquids", nm);
            if (t != null && !t.isEmpty()) return t;
         }
      } catch (Throwable ignored) {}
      try {
         mindustry.type.Liquid li = Vars.content.liquid(nm);
         if (li != null && li.localizedName != null && !li.localizedName.isEmpty()) return li.localizedName;
      } catch (Throwable ignored) {}
      return nm;
   }

   /**
    * 液体「数量」= 每发消耗多少单位（液体/气体与物品方向相反，用户指定更换数值意义）。
    * 11/30(2)：允许 0 —— 「0」= 不消耗资源（与物品数量 0 同一条免费规则）。
    */
   private static int liquidAmountGet(String name) {
      if (root == null || name == null || name.isEmpty()) return 1;
      JsonValue m = root.get("liquidAmmoAmounts");
      return m == null || !m.isObject() ? 1 : Math.max(0, m.getInt(name, 1));
   }

   private static String liquidAmountText(String name) {
      int n = liquidAmountGet(name);
      return n == 1 ? "" : Integer.toString(n);
   }

   /**
    * 「装填 1 个资源能给多少发」：炮塔顶层 ammoShots[物品名]，缺省 1。
    * 11/30(2)：允许 0 —— 「0」= 该物品不消耗（免费弹药），与「资源=空」同义。
    */
   private static int ammoShotsGet(String item) {
      if (root == null || item == null || item.isEmpty()) return 1;
      JsonValue m = root.get("ammoShots");
      return m == null || !m.isObject() ? 1 : Math.max(0, m.getInt(item, 1));
   }

   private static String ammoShotsText(String item) {
      int n = ammoShotsGet(item);
      return n == 1 ? "" : Integer.toString(n);
   }

   /**
    * 把 ammoShots[物品] 落到「借用弹药表」的武器节点（weapon.shotsPerItem），编译进 animSpec 后运行时按它
    * 每 N 发扣 1 个资源。内联子弹的武器不吃资源，不受影响。
    */
   private static void syncAmmoShotsToWeapons() {
      if (root == null) return;
      // 12/1 修：这里必须是工程根的 texLayers（"layers" 是编译后 animSpec 的键）——
      // 旧代码读错键 ⇒ 表里的「数量」从来没落到层武器节点上，物品永远不扣、液体永远不扣。
      JsonValue layers = root.get("texLayers");
      if (layers != null && layers.isArray()) {
         for (JsonValue lv : layers) {
            JsonValue w = lv == null ? null : lv.get("weapon");
            if (w != null && w.isObject()) syncOneWeaponShots(w);
         }
      }
      JsonValue list = root.get("texWeapons");
      if (list != null && list.isArray()) {
         for (JsonValue w : list) {
            if (w != null && w.isObject()) syncOneWeaponShots(w);
         }
      }
   }

   private static void syncOneWeaponShots(JsonValue w) {
      String am = w.getString("ammo", "");
      if (am == null) am = "";
      am = am.trim();
      JsonValue liq = root == null ? null : root.get("liquidAmmoTypes");
      JsonValue items = root == null ? null : root.get("ammoTypes");
      boolean isLiquid = !am.isEmpty() && liq != null && liq.isObject() && liq.get(am) != null;
      boolean isItem = !am.isEmpty() && items != null && items.isObject() && items.get(am) != null;
      while (w.get("shotsPerItem") != null) w.remove("shotsPerItem");
      if (isLiquid) {
         // 液体/气体：走运行时已有的 liquid 消耗链（resourceType/resource/ammoPerShot），每发扣 N 单位。
         while (w.get("resourceType") != null) w.remove("resourceType");
         w.addChild("resourceType", new JsonValue("liquid"));
         w.size++;
         while (w.get("resource") != null) w.remove("resource");
         w.addChild("resource", new JsonValue(am));
         w.size++;
         while (w.get("ammoPerShot") != null) w.remove("ammoPerShot");
         int need = liquidAmountGet(am);
         if (need > 0) {
            w.addChild("ammoPerShot", new JsonValue(need));
            w.size++;
         }
         return;
      }
      if (isItem) {
         // 11/30 断联系：物品弹药只按 shotsPerItem 扣，清掉以前液体弹药留下的 liquid 资源字段，
         // 否则同一门武器会同时挂两条消耗路径（第一格选物品、第三格还在扣液体）。
         while (w.get("resourceType") != null) w.remove("resourceType");
         while (w.get("resource") != null) w.remove("resource");
         while (w.get("ammoPerShot") != null) w.remove("ammoPerShot");
         int n = am.isEmpty() ? 1 : ammoShotsGet(am);
         // 0 = 不消耗（免费）；1 = 每个 1 发（运行时缺省值，不写键）；>1 = 每 N 发扣 1 个。
         if (n != 1) {
            w.addChild("shotsPerItem", new JsonValue(n));
            w.size++;
         }
         return;
      }
      // 弹种名既不在固体表也不在液体表：只可能是内联子弹/手填名 ——
      // 若还挂着「液体表」写进来的 resource/resourceType/ammoPerShot，就是过期绑定
      // （会「射 A 的弹、每发扣 B 液体」），一并清掉。
      // 只清 resourceType=liquid 这一种：旧的 item/power/heat 写法不是表写入的，保持原样。
      if (!am.isEmpty() && "liquid".equals(w.getString("resourceType", ""))) {
         while (w.get("resourceType") != null) w.remove("resourceType");
         while (w.get("resource") != null) w.remove("resource");
         while (w.get("ammoPerShot") != null) w.remove("ammoPerShot");
      }
      int n = am.isEmpty() ? 1 : ammoShotsGet(am);
      if (n != 1) {
         w.addChild("shotsPerItem", new JsonValue(n));
         w.size++;
      }
   }

   /**
    * 资源选择：固定三列（固体 | 液体 | 气体）+ 一个「空（不消耗资源）」，新建与改行同一个弹窗。
    * row=null ⇒ 新建一行；否则就地改这一行的资源 —— 固体/液体/气体可随意互换，子弹与数量跟着这一行走。
    */
   private static void pickAmmoTypeItem(JsonValue row, String ownerKey) {
      BaseDialog d = new BaseDialog("选择资源");
      d.addCloseButton();
      Table c = d.cont;
      c.defaults().pad(4.0F);
      try {
         Table cols = new Table();
         cols.defaults().pad(2.0F).top();
         cols.add(ammoPickColumn(d, row, 0, ownerKey)).top();
         cols.add(ammoPickColumn(d, row, 1, ownerKey)).top();
         cols.add(ammoPickColumn(d, row, 2, ownerKey)).top();
         c.add(cols).pad(4.0F);
         c.row();
         B.button(c, "空（不消耗资源）", "Empty", () -> {
            applyAmmoRowResource(row, "", ownerKey);
            d.hide();
         }, 220.0F, 32.0F);
         c.row();
         B.button(c, "关闭 Close", "back", () -> d.hide(), 120.0F, 32.0F);
      } catch (Exception ex) {
         c.add("错误: " + ex);
      }
      d.show();
   }

   /** 资源选择弹窗里的一列：标题 + 本类资源按钮 + 自己的滚动条（三列并排时各滚各的）。 */
   private static Table ammoPickColumn(BaseDialog d, JsonValue row, int kind, String ownerKey) {
      Table col = new Table();
      col.top();
      String title = kind == 0 ? "[gold]固体 Solid[]" : kind == 1 ? "[gold]液体 Liquid[]" : "[gold]气体 Gas[]";
      col.add(title).left().padTop(3.0F);
      col.row();
      Table list = new Table();
      list.top();
      list.defaults().pad(2.0F);
      if (kind == 0) {
         for (mindustry.type.Item it : Vars.content.items()) {
            if (it == null || it.name == null || it.name.isEmpty()) continue;
            addAmmoResourceButton(list, d, row, it.name, itemDisplayName(it.name), kind, ownerKey);
         }
      } else {
         for (mindustry.type.Liquid li : Vars.content.liquids()) {
            if (li == null || li.name == null || li.name.isEmpty()) continue;
            if (li.gas != (kind == 2)) continue;
            addAmmoResourceButton(list, d, row, li.name, liquidDisplayName(li.name), kind, ownerKey);
         }
      }
      ScrollPane sp = new ScrollPane(list);
      sp.setStyle(new ScrollPaneStyle());
      sp.setFlickScroll(true);
      col.add(sp).width(314.0F).height(400.0F).pad(4.0F);
      return col;
   }

   private static void addAmmoResourceButton(Table list, BaseDialog d, JsonValue row,
                                             String nm, String disp, int kind, String ownerKey) {
      String cur = row == null ? "" : row.getString("res", "");
      boolean selected = cur != null && nm.equals(cur.trim());
      Table one = new Table();
      one.left();
      B.button(one, (selected ? "[green]✔ " : "") + disp + (disp.equals(nm) ? "" : "[gray] (" + nm + ")[]"),
            "Use", () -> {
               applyAmmoRowResource(row, nm, ownerKey);
               d.hide();
            }, 300.0F, 36.0F).left();
      list.add(one).left();
      list.row();
   }

   /** 选中资源：row=null 新建一行；否则改这一行的资源（跨类互换），并把引用旧资源名的武器弹种名一起改过去。 */
   private static void applyAmmoRowResource(JsonValue row, String nm, String ownerKey) {
      String res = nm == null ? "" : nm.trim();
      if (row == null) {
         JsonValue arr = ammoRowList(true);
         if (arr == null) return;
         JsonValue b = new JsonValue(ValueType.object);
         b.addChild("type", new JsonValue("BasicBulletType"));
         b.size++;
         JsonValue created = newAmmoRow(b, res, res.isEmpty() ? 0 : 1);
         // 12/2：新行归当前这门武器（各门独立弹药表）；owner 空 = 老口径的炮塔级共用行。
         if (ownerKey != null && !ownerKey.trim().isEmpty()) {
            created.addChild("owner", new JsonValue(ownerKey.trim()));
            created.size++;
         }
         arr.addChild("0", created);
         arr.size++;
         syncAmmoRowCounts(created);
      } else {
         String old = row.getString("res", "");
         if (old == null) old = "";
         old = old.trim();
         if (old.equals(res)) return;
         while (row.get("res") != null) row.remove("res");
         row.addChild("res", new JsonValue(res));
         row.size++;
         // 资源被换掉：原来引用旧资源名的武器弹种名要跟着走（没有别的行还在用旧资源时）。
         if (!old.isEmpty() && !ammoResourceUsed(old)) retargetWeaponAmmo(old, res);
         if (res.isEmpty()) {
            while (row.get("count") != null) row.remove("count");
            row.addChild("count", new JsonValue(0));
            row.size++;
         } else if (Math.max(0, row.getInt("count", 1)) == 0) {
            while (row.get("count") != null) row.remove("count");
            row.addChild("count", new JsonValue(1));
            row.size++;
         }
         syncAmmoRowCounts(row);
      }
      compileAmmoRows();
      syncAmmoShotsToWeapons();
      save();
      refreshLayers();
   }

   /** 该资源名是否还被其它弹药行用着（决定能不能安全地把武器弹种名改到新资源）。 */
   private static boolean ammoResourceUsed(String res) {
      JsonValue rows = ammoRowList(false);
      if (rows == null || res == null || res.isEmpty()) return false;
      for (JsonValue r = rows.child; r != null; r = r.next) {
         if (res.equals((r.getString("res", "") + "").trim())) return true;
      }
      return false;
   }

   /** 把武器节点里引用旧资源名的弹种名改到新资源名（只改完全相等的；内联子弹名不动）。 */
   private static void retargetWeaponAmmo(String oldName, String newName) {
      if (root == null || oldName == null || oldName.isEmpty()) return;
      JsonValue layers = root.get("texLayers");
      if (layers != null && layers.isArray()) {
         for (JsonValue lv : layers) {
            if (lv != null && lv.isObject()) setWeaponAmmoIfEquals(lv.get("weapon"), oldName, newName);
         }
      }
      JsonValue list = root.get("texWeapons");
      if (list != null && list.isArray()) {
         for (JsonValue w : list) setWeaponAmmoIfEquals(w, oldName, newName);
      }
   }

   private static void setWeaponAmmoIfEquals(JsonValue w, String oldName, String newName) {
      if (w == null || !w.isObject()) return;
      String am = w.getString("ammo", "");
      if (am == null || !oldName.equals(am.trim())) return;
      while (w.get("ammo") != null) w.remove("ammo");
      w.addChild("ammo", new JsonValue(newName == null ? "" : newName));
      w.size++;
   }

   /** 写盘用 json：名字还空着的弹药行（历史数据里可能残留）不写进文件，避免留下非法物品键。 */
   private static String jsonForWrite() {
      String s = root.toJson(OutputType.json);
      JsonValue am = root.get("ammoTypes");
      JsonValue free = root.get("freeAmmoTypes");
      JsonValue rows = root.get("ammoRows");
      boolean trimAmmo = am != null && am.isObject() && am.get("") != null;
      boolean trimFree = free != null && free.isArray() && free.size == 0;
      boolean trimRows = rows != null && rows.isArray() && rows.child == null;
      if (!trimAmmo && !trimFree && !trimRows) return s;
      JsonValue copy = new JsonReader().parse(s);
      if (trimAmmo) {
         JsonValue ca = copy.get("ammoTypes");
         if (ca != null && ca.isObject()) {
            while (ca.get("") != null) ca.remove("");
         }
      }
      if (trimFree) {
         while (copy.get("freeAmmoTypes") != null) copy.remove("freeAmmoTypes");
         while (copy.get("freeAmmoModes") != null) copy.remove("freeAmmoModes");
         while (copy.get("freeAmmoPower") != null) copy.remove("freeAmmoPower");
         while (copy.get("freeAmmoHeat") != null) copy.remove("freeAmmoHeat");
      }
      if (trimRows) {
         while (copy.get("ammoRows") != null) copy.remove("ammoRows");
      }
      return copy.toJson(OutputType.json);
   }

   private static void addLayerWeaponRow(Table var0, String layerName, List<String> keys) {
      Table r = new Table();
      for (String key : keys) {
         String lbl = layerWeaponLabel(key);
         r.add(lbl).left().width(layerWeaponLabelWidth(lbl)).padRight(2.0F).color(Color.lightGray);
         if (isLayerWeaponBool(key)) {
            CheckBox cb = new CheckBox("");
            cb.setChecked(layerWeaponBool(root, layerName, key));
            cb.changed(() -> setLayerWeaponField(root, layerName, key, "", cb.isChecked()));
            r.add(cb).left().width(34.0F).padRight(10.0F);
         } else {
            TextField tf = new TextField(layerWeaponText(root, layerName, key));
            boolean isStr = isLayerWeaponString(key);
            tf.setMaxLength(isStr ? 24 : 10);
            tf.setMessageText(key.equals("resourceType") ? "item/liquid/power" : (isStr ? "名称" : "默认"));
            tf.changed(() -> setLayerWeaponField(root, layerName, key, tf.getText(), false));
            r.add(tf).width(isStr ? 100.0F : 64.0F).height(30.0F).padRight(10.0F);
         }
      }
      var0.add(r).left().padTop(2.0F);
      var0.row();
   }

   /** 11/7 全参数独立：把一组武器参数（按武器节点读写）渲染成一个带标题的分组。复用 addLayerWeaponRow。 */
   private static void addLayerWeaponParamGroup(Table var0, String title, String[] keys, String layerName) {
      var0.add(title).left().padTop(4.0F);
      var0.row();
      List<String> rowKeys = new ArrayList<>();
      for (String key : keys) {
         rowKeys.add(key);
         if (rowKeys.size() == 3) {
            addLayerWeaponRow(var0, layerName, rowKeys);
            rowKeys = new ArrayList<>();
         }
      }
      if (!rowKeys.isEmpty()) addLayerWeaponRow(var0, layerName, rowKeys);
   }

   private static void addWeaponParamGroup(Table var0, String title, String[] keys) {
      var0.add(title).left().padTop(4.0F);
      var0.row();
      List<String> rowKeys = new ArrayList<>();
      for (String key : keys) {
         rowKeys.add(key);
         if (rowKeys.size() == 4) {
            addWeaponParamRow(var0, rowKeys);
            rowKeys = new ArrayList<>();
         }
      }
      if (!rowKeys.isEmpty()) addWeaponParamRow(var0, rowKeys);
   }

   private static void addWeaponParamRow(Table var0, List<String> keys) {
      Table r = new Table();
      for (String key : keys) {
         r.add(weaponParamLabel(key)).left().width(96.0F).padRight(2.0F).color(Color.lightGray);
         if (isWeaponBoolKey(key)) {
            CheckBox cb = new CheckBox("");
            cb.setChecked(weaponParamPresent(root, key) && weaponParamBool(root, key));
            cb.changed(() -> setWeaponParam(root, key, "", cb.isChecked()));
            r.add(cb).left().width(34.0F).padRight(10.0F);
         } else {
            TextField tf = new TextField(weaponParamText(root, key));
            tf.setMaxLength(12);
            tf.setMessageText("默认");
            tf.changed(() -> setWeaponParam(root, key, tf.getText(), false));
            r.add(tf).width(64.0F).height(30.0F).padRight(10.0F);
         }
      }
      var0.add(r).left().padTop(2.0F);
      var0.row();
   }

   private static void renderTexLayers(Table var0) {
      lyrRenderedRows = 0;
      // 11/8 矿物：变体就是矿物的「分贴图」——世界生成时每格随机挑一张，是互斥候选而不是叠加层，
      // 所以整套变体归到本区（与其它内容的分贴图同一个位置），texLayers 叠加层对 Floor 无意义，矿物不提供。
      if (isOreContent()) {
         renderOreVariantSection(var0);
         return;
      }
      JsonValue layers = root.get("texLayers");
      if (layers == null) {
         layers = new JsonValue(JsonValue.ValueType.array);
         root.addChild("texLayers", layers);
      }
      final JsonValue fLayers = layers;
      String cn = contentName();
      final String sub = spriteSubDir();
      // 是否炮塔（每个层行显示「是否成为武器」勾选；统一到 isTurretContent，避免判定漂移）
      boolean isTurret = isTurretContent();

      // 多贴图参数区标题（+/−/烘焙）＝下方贴图参数的顶层
      Table head = new Table();
      head.add("[#ffd580]多贴图（合成层）[]").left().expandX();
      B.button(head, "+", "Add", () -> {
         // 数据操作抽成 addTexLayerRecord（纯函数，可单测）：从零没有 texLayers 时新建数组并挂回 root，
         // 删空后也每次重取 root 上的最新数组，避免把新层加进游离对象。
         JsonValue nv = addTexLayerRecord(root, cn);
         // 必须立即生成占位贴图：否则 renderTexLayerPreview 里 findSpriteFile 找不到文件 → 该层被跳过、
         // 不进 lyrData → 用户点"选中"后 selIdx()=-1 → 箭头静默 return、缩放/圆弧手柄不创建。
         genBlankLayerSprite(nv.getString("name"));
         save();
         refreshLayers();
         // 自检兜底（用户 11/6 反馈「炮塔从零开始加分贴图不实时刷新」）：
         // refreshLayers 在按钮 clicked 回调里就地 clear 整个容器，若该 arc 版本在事件分发中清空/重建被打断，
         // 数据已写入但界面仍是旧内容且无任何报错。此处比对「数据层数」与「本次真正画出的行数」，
         // 不一致就整页重开（refreshAndReopen 是本项目其它按钮已验证可用的刷新路径），保证一定刷新。
         JsonValue live = root.get("texLayers");
         int want = 0;
         if (live != null) {
            for (JsonValue e : live) {
               // 内建层（底座/炮管/镜像）由 renderBuiltinLayerRow 画、不计入 lyrRenderedRows，
               // 这里也必须排除，否则「+」自检恒不相等 ⇒ 每次加层都整页重开。
               if (e != null && !e.getString("name", "").isEmpty()
                  && e.getString("builtin", "").isEmpty()) want++;
            }
         }
         if (lyrBox == null || lyrRenderedRows != want) refreshAndReopen();
      }, 44.0F, 36.0F).padRight(4.0F);
      // 11/6：移除冗余的"−"删除按钮——每行已有独立"删除"按钮（按引用精确删除），
      // 头部 − 只会删最后一个、且删除中间层后易重号，用户反馈"多余/名称重合"，故删除。
      // 11/8：移除「烘焙合成」与「生成炮管」两个按钮（用户反馈"可能没有必要存在"）：
      //   烘焙=原为打包/同步到 mods 时自动幂等重算（refreshAllTexBakes → bakeLayersToSprite），
      //        11/16 夜该自动烘焙已删除（图标=主体 png 不该被自动生成），现无任何自动入口；
      //   炮管贴图=新建炮塔时已自动生成 <name>-top.png（writeBarrelTex），老内容走炮管行的
      //   编辑/选贴图/导入原版 即可补齐，统领行按钮无增量价值。数据核心全部保留，仅删入口。
      var0.add(head).expandX().center().padTop(6.0F);
      var0.row();
      // 11/13 水导管：说明这 10 张瓦片的性质，避免用户困惑「为什么改了位置画布没动」
      if (isConduitContent()) {
         var0.add("水导管的 10 张瓦片（管底 0~4 / 管顶 0~4）是引擎按四周连通形状【择一张】画的互斥候选，"
            + "不是叠加层：所以它们排在列表里只作编辑 / 导入原版 / 删除 的入口，不参与画布叠加；"
            + "画布中央显示的是主体合成图（= 原版普通运输导管外观：管底上叠管顶 0）。")
            .left().wrap().width(UIUtil.fitW(640.0F)).color(Color.lightGray).padTop(2.0F);
         var0.row();
      }

      // 按 child 链判空而非 size：JsonValue.addChild 不维护 size（javap 实证），历史 json 或本次
      // 新建数组都可能出现「链表有层、size 仍为 0」，用 size 会把刚加的层误判成无合成层。
      if (layers.child == null) {
         var0.add("（无合成层，点 + 添加）").center().expandX().width(640.0F).color(Color.lightGray).padTop(2.0F);
         var0.row();
         // 11/7 扩：不再 return —— 没有合成层时仍要能添加「不绑定分贴图」的独立武器列表。
         // 下面 for 在空数组上是空循环，无副作用。
      }

      // 每层参数行：11/7 起【全部按统一层级轴升序混排】——内建层（底座/炮管/镜像）与
      // 用户自建层共用同一个列表、同一把数值尺子，谁上谁下一眼可见；同层级保持数组原序。
      // 11/7 晚：用户要求「默认生成的分贴图和手动生成的有同样多的按钮、功能」⇒ 两类行统一走
      // renderLayerRow（同一套 x/y/sx/sy/rot/层级 输入框 + 编辑/动画/选贴图/导入原版/删除/选中/武器
      // 七个按钮）。内建行只是多一个中文类型标签、镜像缩略图与 #kind 后缀的 UI 键。
      for (JsonValue lv : sortedLayers(layers)) {
         final JsonValue fv = lv;
         String nm = lv.getString("name", "");
         if (nm.isEmpty()) {
            continue;
         }
         boolean builtinRow = !lv.getString("builtin", "").isEmpty();
         if (builtinRow) {
            // 内建行：层级同样可改；不计入 lyrRenderedRows。
            renderBuiltinLayerRow(var0, fv, nm, sub, cn);
         } else {
            renderLayerRow(var0, fv, nm, nm, sub, cn, isTurret);
         }
      }
      // 11/8 收敛：武器不再有「独立武器列表 / + 添加武器」入口——每层武器统一用行内「是否成为武器」勾选开关，
      // 勾选即在该层下方展开武器参数；取消勾选改为「休眠」（enabled=false，数据保留，重勾即恢复）。
   }

   /**
    * 内建分贴图行（底座 / 炮管 / 镜像）：直接走与普通层【完全相同】的 renderLayerRow。
    * 唯一差别是 UI 键加 #kind 后缀 —— 炮管与镜像共用同一张 <name>-top.png，
    * 不加后缀两行的「武器」展开区会写到同一个层节点上。
    */
   private static void renderBuiltinLayerRow(Table var0, JsonValue lv, String nm, String sub, String cn) {
      String kind = lv.getString("builtin", "");
      renderLayerRow(var0, lv, nm, nm + "#" + kind, sub, cn, isTurretContent());
   }

   /**
    * 统一分贴图行（11/7 晚）：默认生成的三条内建分贴图 与 手动「+」添加的分贴图
    * 共用同一个渲染函数 ⇒ 按钮数量、按钮功能、参数输入框完全一致：
    *   缩略图 · 名称 · x/y/sx/sy/rot/层级 六个输入框 ·
    *   编辑 / 动画 / 选贴图 / 导入原版 / 删除 / 选中（共 6 个按钮）+ 武器行内「是否成为武器」勾选框（仅炮塔，默认不勾）
    * 内建行额外：名称前带中文类型标签、镜像缩略图按 Y 轴翻转并乘 tint 着色、
    * 「删除」只删记录并把类型记进 removedBuiltins（贴图文件是引擎原生槽位，不删）。
    */
   private static void renderLayerRow(Table var0, JsonValue lv, String texName, String nm,
                                     String sub, String cn, boolean isTurret) {
      boolean builtinRow = !lv.getString("builtin", "").isEmpty();
      Table row = new Table();
      addLayerThumb(row, lv, texName, 40.0F);
      // 名称超长截断显示（完整名仍存于 json；避免文字溢出遮挡右侧参数框）
      String nmDisp = texName.length() > 17 ? texName.substring(0, 16) + "…" : texName;
      row.add(builtinRow ? "[#ffd580]" + builtinLabel(lv) + "[] " + nmDisp : nmDisp)
         .left().width(150.0F).padRight(6.0F);
      TextField xf = new TextField(Float.toString(lv.getFloat("x", 0.0F)));
      xf.setMaxLength(8);
      xf.changed(() -> {
         try { setLyrNum(lv, "x", Float.parseFloat(xf.getText())); } catch (Exception ignored) {}
      });
      row.add(xf).width(56.0F).height(32.0F).padRight(4.0F);
      TextField yf = new TextField(Float.toString(lv.getFloat("y", 0.0F)));
      yf.setMaxLength(8);
      yf.changed(() -> {
         try { setLyrNum(lv, "y", Float.parseFloat(yf.getText())); } catch (Exception ignored) {}
      });
      row.add(yf).width(56.0F).height(32.0F).padRight(4.0F);
      TextField sx = new TextField(Float.toString(lv.getFloat("sx", 1.0F)));
      sx.setMaxLength(6);
      sx.changed(() -> {
         try { setLyrNum(lv, "sx", Float.parseFloat(sx.getText())); } catch (Exception ignored) {}
      });
      row.add(sx).width(50.0F).height(32.0F).padRight(4.0F);
      TextField sy = new TextField(Float.toString(lv.getFloat("sy", 1.0F)));
      sy.setMaxLength(6);
      sy.changed(() -> {
         try { setLyrNum(lv, "sy", Float.parseFloat(sy.getText())); } catch (Exception ignored) {}
      });
      row.add(sy).width(50.0F).height(32.0F).padRight(4.0F);
      TextField rt = new TextField(Float.toString(lv.getFloat("rot", 0.0F)));
      rt.setMaxLength(8);
      rt.changed(() -> {
         try { setLyrNum(lv, "rot", Float.parseFloat(rt.getText())); } catch (Exception ignored) {}
      });
      row.add(rt).width(56.0F).height(32.0F).padRight(4.0F);
      // 层级（z 序）：浮点数值大小直接比较，数值越大越靠上（后绘制）。
      // 允许负数（画在主体之下）与小数（介于两级之间），如 -0.5 = 介于底座(-1)与主体(0)之间。
      TextField ly = new TextField(layerNumText(lv.getFloat("layer", AnimWall.LVL_DEFAULT)));
      ly.setMaxLength(8);
      ly.changed(() -> {
         try {
            setLyrNum(lv, "layer", Float.parseFloat(ly.getText().trim()));
            // 层级影响预览叠放顺序，立即原地刷新预览（不改变画布/层位置）
            refreshLayers();
         } catch (Exception ignored) {}
      });
      row.add(ly).width(52.0F).height(32.0F).padRight(2.0F);
      row.add("层级").left().width(36.0F).padRight(4.0F).color(Color.lightGray);
      // ⑧ 镜像 Mirror：与单位武器贴图完全一致——每条分贴图自带，勾选后本层自动多画一份
      //    Y 轴镜像副本。不新增任何 UI 行数：AnimEditUI.writeAnimSpec 会把它展开成第二条
      //    spec 层，运行时 AnimWall 自动翻转、WeaponRuntime 自动派生一门独立武器。
      CheckBox mir = new CheckBox("镜像 Mirror");
      mir.setChecked(lv.getBoolean("mirror", false));
      final boolean[] mirReady = {false};
      mir.changed(() -> {
         if (!mirReady[0]) return;   // setChecked 初始化不应触发整页重建
         if (lv.get("mirror") != null) lv.remove("mirror");
         lv.addChild("mirror", new JsonValue(mir.isChecked()));
         save();
         refreshLayers();
      });
      mirReady[0] = true;
      row.add(mir).padRight(4.0F);
      // ① 编辑：内建层与普通层一样进画图编辑器（炮管行编辑的是 <name>-top.png 源贴图）
      B.button(row, "编辑", "Edit",
         () -> PaintUI.editSprite(texName, sub, mod, ContentPreviewUI::refreshLayers), 56.0F, 32.0F).padRight(4.0F);
      // ② 动画：按贴图名存，镜像与炮管共用同一张源贴图 ⇒ 动画也自然共用
      B.button(row, "动画", "Anim", () -> AnimEditUI.showTexAnim(mod, file, texName, root, () -> {
            save();
            refreshLayers();
         }), 56.0F, 32.0F).padRight(4.0F);
      // ③ 选贴图 / ④ 导入原版：与普通层共用同一套落盘路径
      // 11/29（用户）：选贴图完成后，若本层已是武器，则强制把开火点选中切到本层（只切归属，不动箭头目标）。
      B.button(row, "选贴图", "Pick", () -> TextureDictUI.show(mod, "", v -> {
         if (v != null) {
            if (PaintUI.importVanillaToProject(v, mod, -1, -1, sub, texName)) {
               boolean isWeapon = layerWeaponEnabled(root, nm);
               if (isWeapon) selectFirePointExclusive(nm);
               save();
               refreshLayers();
            } else {
               Vars.ui.showInfoToast("该贴图无像素来源", 2.0F);
            }
         }
      }), 66.0F, 32.0F).padRight(4.0F);
      B.button(row, "导入原版", "Vanilla", () -> TextureDictUI.show(mod, "", v -> {
         if (v != null) {
            if (PaintUI.importVanillaToProject(v, mod, -1, -1, sub, texName)) {
               save();
               refreshLayers();
            } else {
               Vars.ui.showInfoToast("导入原版贴图失败：" + v, 2.0F);
            }
         }
      }), 80.0F, 32.0F).padRight(4.0F);
      // ⑤ 删除：普通层连同占位贴图一起删；内建层只删记录并记住删除意图（重开不再补回来）
      B.button(row, "删除", "Del", () -> {
         JsonValue live = root.get("texLayers");
         int idx = -1;
         if (live != null) {
            for (int i = 0; i < live.size; i++) {
               if (live.get(i) == lv) { idx = i; break; }
            }
         }
         if (idx >= 0) {
            if (selLyr == lv) selLyr = null;
            if (nm.equals(weaponOpenLayer)) { weaponOpenLayer = FIRE_NONE; lyrMoveTarget = -1; }   // 删的是当前开火点层 → 进入无选中态
            if (builtinRow) {
               markBuiltinRemoved(root, lv.getString("builtin", ""));
            } else {
               try { PaintUI.deleteSpriteDir(mod, spriteSubDir(), texName); } catch (Throwable ignored) {}
            }
            live.remove(idx);
         }
         save();
         refreshLayers();
      }, 56.0F, 32.0F).padRight(4.0F);
      // ⑥ 选中 toggle：点选此层；再点已选中的同一层 → 取消选中（null）。画布箭头/缩放/圆弧手柄随之作用于该层。
      // 11/29（用户）：选中按钮之间不联动——「选中」只负责选层，不再把当前开火点切到本层
      // （原 11/8 那条“选中即切当前开火点”的赋值语句已删除；
      //  开火点归属只由「开火点 选中 Select」、选贴图（本层为武器）、勾「是否成为武器」决定）。
      boolean isSel = (selLyr == lv);
      B.button(row, isSel ? "取消选中" : "选中", "Select", () -> {
         if (selLyr == lv) { selLyr = null; lyrMoveTarget = -1; }
         else { selectLayerExclusive(lv); }   // 互斥：选中层即清掉开火点选中
         refreshLayers();
      }, 70.0F, 32.0F);
      // ⑦ 武器（仅炮塔，且类型支持独立武器）：以「是否成为武器」勾选开关取代旧的展开/收起按钮。
      //    默认不勾（该层不是武器）；勾选后该层成为一门独立武器，下方展开武器参数；
      //    11/8 语义（用户反馈）：取消勾选=「休眠」——只置 enabled=false，已填武器数据全部保留
      //    （编译端跳过 enabled:false，不进 animSpec 不影响游玩），重新勾选立即恢复；不再整段删除。
      if (isTurret && supportsIndependentWeapons()) {
         CheckBox wcb = new CheckBox("是否成为武器");
         wcb.setChecked(layerWeaponEnabled(root, nm));
         wcb.changed(() -> {
            setLayerWeaponEnabled(root, nm, wcb.isChecked());
            // 互斥：勾选成为武器 = 选中本层开火点（同时清掉层选中）；取消勾选若正好是本层则进入无开火点态。
            if (wcb.isChecked()) {
               selectFirePointExclusive(nm);
            } else if (nm.equals(weaponOpenLayer)) {
               weaponOpenLayer = FIRE_NONE;
               lyrMoveTarget = -1;
            }
            save();
            refreshLayers();
         });
         row.add(wcb).padRight(2.0F);
         // 休眠提示：该层存有已填武器数据但未启用时，在勾选框旁灰色标注，避免用户以为数据已丢。
         if (layerWeaponHibernated(root, nm)) {
            row.add("[lightgray]休眠中[]").left().padRight(4.0F);
         }
      }
      var0.add(row).expandX().center().padTop(4.0F);
      var0.row();
      if (!builtinRow) lyrRenderedRows++;
      // 展开区不属于「层行数」，不能计入 lyrRenderedRows（否则「+」后的自检会误判并整页 reopen）。
      // 仅当该层被「是否成为武器」勾选（layerWeaponEnabled）时才展开武器参数。
      if (isTurret && layerWeaponEnabled(root, nm)) renderWeaponParamRows(var0, nm);
   }

   /**
    * 分贴图行缩略图：磁盘优先；有 tint 的层按乘法着色显示。
    * 11/7 深夜：mirror 已是「本层自带镜像副本」开关，缩略图仍显示源贴图（和单位武器
    * 贴图的镜像 CheckBox 一致——镜像份出现在预览画布里，不替换行缩略图）；
    * 只有尚未迁移的老 builtin=mirror 记录本身是翻转图，才翻转显示以保零回归。
    */
   private static void addLayerThumb(Table row, JsonValue lv, String nm, float size) {
      boolean legacyMirrorRow = AnimWall.BUILTIN_MIRROR.equals(lv.getString("builtin", ""));
      float[] tint = AnimWall.parseTint(lv.getString("tint", ""));
      Image im = null;
      try {
         Path p = findSpriteFile(nm);
         if (p != null) {
            Pixmap pm = new Pixmap(new Fi(p.toFile()));
            Pixmap use = pm;
            if (legacyMirrorRow) {
               Pixmap flipped = new Pixmap(pm.getWidth(), pm.getHeight());
               for (int y = 0; y < pm.getHeight(); y++) {
                  for (int x = 0; x < pm.getWidth(); x++) {
                     flipped.set(pm.getWidth() - 1 - x, y, pm.get(x, y));
                  }
               }
               pm.dispose();
               use = flipped;
            }
            Texture t = new Texture(use);
            use.dispose();
            im = new Image(new TextureRegion(t));
         }
      } catch (Throwable ignored) {
      }
      if (im == null) {
         try {
            AtlasRegion ar = Core.atlas.find(nm);
            if (ar != null && ar.found()) im = new Image(ar);
         } catch (Throwable ignored) {
         }
      }
      if (im == null) {
         row.add(nm).left().width(90.0F).padRight(8.0F);
         return;
      }
      im.setColor(tint[0], tint[1], tint[2], 1.0F);
      row.add(im).size(size, size).padRight(8.0F);
   }

   // 11/8：原「独立武器列表 / + 添加武器」UI 已移除——武器只走每层行内的「是否成为武器」勾选开关
   // （默认不勾=非武器；勾选=该层成为一门独立武器并在其下方展开武器参数；取消勾选=休眠保留数据）。
   // 这样与每层武器同源、不再有重复的“不绑定分贴图”列表入口。texWeapons 数据模型与 AnimEditUI
   // 编译路径仍保留（旧存档向后兼容），只是不再有 UI 入口去新增/编辑它。

   // === 顶层交互画布：箭头/矩形/圆弧 编辑选中合成层 ===
   // 【陷阱】arc JsonValue.set(double,String) 的真实语义=把【本节点自身】改造成 double 节点（String 仅存 stringValue 字段），
   // 根本不是"设置名为 key 的子键"。直接调它会把整个层 object 退化成裸 double（name/y/sx/sy/rot 全丢，wall.json 变 texLayers:[0.0]）。
   // 正确姿势：remove 旧子键 → addChild 新 double 节点。
   static void setLyrNum(JsonValue obj, String key, double v) {
      obj.remove(key);
      obj.addChild(key, new JsonValue(v));
      // 11/8：镜像副本实时联动。所有改层参数的入口（输入框 / 箭头拖拽 / 缩放旋转手柄）
      // 都经过这里，统一按 -x 重定位镜像份，不必逐个回调补代码。
      // layer 改变走 refreshLayers 整页重建（叠放顺序要重排），不在这里处理。
      if (obj != null && (key.equals("x") || key.equals("y") || key.equals("sx")
         || key.equals("sy") || key.equals("rot"))) {
         syncLayerMirror(obj);
      }
   }

   /**
    * 镜像副本的画布中心 X（与单位武器 AmmoEditorUI.previewScreenPosMirror 的 cx - x*scale 同式）。
    * 抽成纯函数让「反向移动」可被单测直接验证；预览初次绘制、实时联动、烘焙、spec 展开四处共用同一符号约定。
    */
   public static float mirrorX(float x, float disp) {
      return 160.0F - x * disp;
   }

   /**
    * 11/8 用户要求：「镜像X坐标应该与真的分贴图反向移动，与单位武器贴图类似」。
    * 单位武器预览用 previewScreenPosMirror = (cx - x*scale, cy + y*scale)，每次参数变化都重算；
    * 分贴图这边画布不重建，所以直接原地重定位已登记的镜像副本 Image，公式与初次绘制、
    * 与 AnimEditUI.writeAnimSpec 展开的第二条 spec 层完全同源：
    *   x' = -x，y' = y，rot' = -rot，尺寸按 sx/sy × lyrDisp。
    * 不重建画布、不写盘、不选中副本、不动阴影（阴影仍走原版 super.draw() 路径）。
    */
   static void syncLayerMirror(JsonValue obj) {
      if (obj == null || lyrMirrorImgs.isEmpty()) return;
      Image mi = lyrMirrorImgs.get(obj);
      if (mi == null) return;
      int i = lyrData.indexOf(obj);
      float w = mi.getWidth(), h = mi.getHeight();
      if (i >= 0 && i < lyrBaseSize.size()) {
         float[] bs = lyrBaseSize.get(i);
         w = bs[0] * obj.getFloat("sx", 1.0F) * lyrDisp;
         h = bs[1] * obj.getFloat("sy", 1.0F) * lyrDisp;
      }
      mi.setSize(w, h);
      mi.setOrigin(w / 2.0F, h / 2.0F);
      mi.setPosition(mirrorX(obj.getFloat("x", 0.0F), lyrDisp) - w / 2.0F,
                     160.0F + obj.getFloat("y", 0.0F) * lyrDisp - h / 2.0F);
      mi.setRotation(-obj.getFloat("rot", 0.0F));
   }

   // ==== 统一层级轴（浮点，数值越大越靠上/越晚绘制）====
   // 用户要求：层级分级直接看作"数值大小比较"，不再限于正整数——于是可以自由地在两级之间插入
   // （如 0.5），也能用负数表示"在主体之下"。全炮塔的部件共用这一把尺子。
   // 三个锚点取【原版 DrawTurret 的实测位置】（javap + Mindustry.jar 源码双重核实，不是推测）：
   //   底座 base   = LVL_BASE   (-1.0)  引擎 DrawTurret.draw() 最先画 this.base（<name>-base，
   //                        找不到回退 block-<size>），固定不随炮塔旋转 ⇒ 永远在最底。
   //   主体 body   = LVL_BODY   ( 0.0)  主体贴图（<name>.png / block.region），随炮塔旋转。
   //   炮管 barrel = LVL_BARREL (+1.0)  引擎 DrawTurret.drawTurret() 在 region(主体) 之后画 top
   //                        （<name>-top）⇒ 原版顺序就是 底座 → 主体 → 炮管（炮管在主体之上）。
   // 合成层 texLayers[i].layer = 用户自填浮点，按同一数值排序绘制：
   //   <0 → 主体之下（底座与主体之间）；0<=v<1 → 主体之上、炮管之下；>=1 → 炮管之上。
   // 预览画布 / 烘焙合成 / 运行时 animSpec 三处都按同一数值顺序绘制 ⇒ 预览=游玩同源。
   public static final float LVL_BASE = AnimWall.LVL_BASE;
   public static final float LVL_BODY = AnimWall.LVL_BODY;
   public static final float LVL_BARREL = AnimWall.LVL_BARREL;

   /** 按层级(layer)升序返回层列表（浮点数值大小直接比较，允许负数/小数；同值按数组下标稳定）。
    *  返回的仍是原 JsonValue 对象（仅排序不复制），选中层 selLyr 按引用比对依然有效。 */
   static List<JsonValue> sortedLayers(JsonValue layers) {
      List<JsonValue> list = new ArrayList<>();
      if (layers == null) return list;
      int idx = 0;
      for (JsonValue lv : layers) {
         if (lv != null && lv.isObject()) {
            list.add(lv);
         }
         idx++;
      }
      // Float.compare：浮点数值大小直接比较（负数=主体之下，小数=介于两级之间）。
      // List.sort 是稳定排序 → 同层级保持数组原序，绘制先后确定。
      list.sort((a, b) -> Float.compare(a.getFloat("layer", AnimWall.LVL_DEFAULT), b.getFloat("layer", AnimWall.LVL_DEFAULT)));
      return list;
   }

   // 箭头按钮按住拖动（参照 AmmoEditorUI.arrowDrag 3058 与本文件炮塔部件箭头 2876）：
   // touchDown 返回 true → Scene 注册 touchFocus，之后鼠标即使移出按钮范围，touchDragged 仍连续派发。
   // up/down 只响应垂直轴、left/right 只响应水平轴；拖动方向由实际位移决定，故左右两个按钮、上下两个按钮的拖动行为完全相同。
   // 纯点击（clicked）保留各自单步方向。拖动期间只重定位不写盘，touchUp 统一 save。
   /** 画布上当前选中的场（方块页与单位页共用同一套既有控件：四向箭头移动、圆弧手柄旋转）。未选中返回 null，箭头仍按原逻辑移动贴图层。 */
   static FieldSpec selectedFieldSpec() {
      return selectedCanvasField();
   }

   /** 场选中变化时刷新画布箭头/旋转手柄的显隐，不重建贴图。 */
   static void onFieldSelectionChanged() {
      refreshLyrHandles();
      updateLyrSelLbl();
   }

   static ClickListener lyrArrowDrag(final String dir) {
      return new ClickListener() {
         float lx, ly;
         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (btn != KeyCode.mouseLeft) return false;
            lx = e.stageX;
            ly = e.stageY;
            return true;
         }
         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            // 11/16：stage 增量是屏幕像素，层 x/y 与开火点 fireX/fireY 是贴图坐标（渲染=160+值*lyrDisp），
            // 必须除以画布系数 lyrDisp，否则箭头拖动会过度移动 lyrDisp 倍（与 engArrowDrag/firePointDrag 对齐）。
            float dx = (e.stageX - lx) / Math.max(0.01f, lyrDisp);
            float dy = (e.stageY - ly) / Math.max(0.01f, lyrDisp);
            lx = e.stageX;
            ly = e.stageY;
            // 场域选中时，复用这组箭头直接移动场的 X/Y 偏移；取消选中后恢复移动贴图层。
            FieldSpec sf = selectedFieldSpec();
            if (sf != null) {
               if ("up".equals(dir) || "down".equals(dir)) sf.offsetY += dy;
               else sf.offsetX += dx;
               // 兼容：单位页没有方块场的 fieldEditor（场在 unitFieldEditor 里），必须按页面取编辑器
               FieldEditorUI fe = canvasFieldEditor();
               if (fe != null) fe.changed();
               updateLyrSelLbl();
               return;
            }
            // 11/8：箭头目标=开火点时改本门 fireX/fireY（单位武器 moveTarget(target=1) 同款），
            // 与层拖拽共用同一组箭头按钮，只靠 lyrMoveTarget 分派。
            if (lyrMoveTarget == 1 && weaponFireLayer() != null) {
               JsonValue fw = weaponFireLayer().get("weapon");
               float fbx = fw == null ? 0.0F : fw.getFloat("fireX", 0.0F);
               float fby = fw == null ? 0.0F : fw.getFloat("fireY", 0.0F);
               if ("up".equals(dir) || "down".equals(dir)) {
                  setLayerWeaponField(root, weaponOpenLayer, "fireY", String.valueOf(Math.round(fby + dy)), false);
               } else {
                  setLayerWeaponField(root, weaponOpenLayer, "fireX", String.valueOf(Math.round(fbx + dx)), false);
               }
               updateLyrSelLbl();
               return;
            }
            // 11/8：-1 = 箭头空闲（「移动层」「开火点」都被取消选中）——不移动任何东西
            if (lyrMoveTarget != 0) return;
            int si = selIdx();
            if (si < 0 || si >= lyrData.size()) return;
            JsonValue lv = lyrData.get(si);
            if ("up".equals(dir) || "down".equals(dir)) {
               // 11/4：stageY 向上为正（scene2d 舞台坐标），▲▼ 功能一致=鼠标往哪拖贴图往哪走，直接 +dy（与武器编辑器 arrowDrag 同款，勿取负）
               setLyrNum(lv, "y", lv.getFloat("y", 0.0F) + dy);
            } else {
               setLyrNum(lv, "x", lv.getFloat("x", 0.0F) + dx);
            }
            applySelLayer();
         }
         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            super.touchUp(e, x, y, ptr, btn);
            save();
         }
         @Override
         public void clicked(InputEvent e, float x, float y) {
            float dx = 0.0F, dy = 0.0F;
            if ("up".equals(dir)) dy = 1.0F;
            else if ("down".equals(dir)) dy = -1.0F;
            else if ("left".equals(dir)) dx = -1.0F;
            else dx = 1.0F;
            FieldSpec sf = selectedFieldSpec();
            if (sf != null) {
               sf.offsetX += dx * 4f;
               sf.offsetY += dy * 4f;
               FieldEditorUI fe = canvasFieldEditor();
               if (fe != null) fe.changed();
               updateLyrSelLbl();
               save();
               return;
            }
            if (lyrMoveTarget == 1 && weaponFireLayer() != null) nudgeFirePoint(dx, dy);
            else if (lyrMoveTarget == 0) nudgeSelLyr(dx, dy);   // -1 = 箭头空闲，不动
         }
      };
   }

   static void nudgeSelLyr(float dx, float dy) {
      if (lyrMoveTarget == 1 && weaponFireLayer() != null) { nudgeFirePoint(dx, dy); return; }
      if (lyrMoveTarget != 0) return;   // 11/8：-1 = 箭头空闲
      int si = selIdx();
      if (si < 0 || si >= lyrData.size()) return;
      JsonValue lv = lyrData.get(si);
      setLyrNum(lv, "x", lv.getFloat("x", 0.0F) + dx);
      setLyrNum(lv, "y", lv.getFloat("y", 0.0F) + dy);
      applySelLayer();
      save();
   }

   static void applySelLayer() {
      int si = selIdx();
      if (si < 0 || si >= lyrData.size()) return;
      JsonValue lv = lyrData.get(si);
      Image li = lyrImgs.get(si);
      li.setPosition(160.0F + lv.getFloat("x", 0.0F) * lyrDisp - li.getWidth() / 2.0F,
                     160.0F + lv.getFloat("y", 0.0F) * lyrDisp - li.getHeight() / 2.0F);
      li.setOrigin(li.getWidth() / 2.0F, li.getHeight() / 2.0F); // 中心锚定（原 setOrigin(8)=左边中点）
      li.setRotation(lv.getFloat("rot", 0.0F));
      syncLayerMirror(lv);   // 镜像副本按 -x 同步反向移动（单位武器镜像同款）
      refreshLyrHandles();
      updateLyrSelLbl();
   }

   // 拖动矩形/圆弧手柄期间专用：只重定位层图，不重建手柄。
   // 否则 refreshLyrHandles 里手柄 removeChild → actor.remove 连带 Scene.removeTouchFocus → 拖到一半断触。
   static void repositionLayerOnly() {
      int si = selIdx();
      if (si < 0 || si >= lyrData.size()) return;
      JsonValue lv = lyrData.get(si);
      Image li = lyrImgs.get(si);
      // 实时缩放：按 png 原始尺寸 × sx/sy × 预览系数重算（与 renderTexLayerPreview 同口径）
      float[] bs = lyrBaseSize.get(si);
      float nw = bs[0] * lv.getFloat("sx", 1.0F) * lyrDisp;
      float nh = bs[1] * lv.getFloat("sy", 1.0F) * lyrDisp;
      li.setSize(nw, nh);
      li.setOrigin(nw / 2.0F, nh / 2.0F);
      li.setPosition(160.0F + lv.getFloat("x", 0.0F) * lyrDisp - nw / 2.0F,
                     160.0F + lv.getFloat("y", 0.0F) * lyrDisp - nh / 2.0F);
      li.setRotation(lv.getFloat("rot", 0.0F));
      syncLayerMirror(lv);   // 缩放/旋转手柄拖动期间也保持镜像副本反向联动
      updateLyrSelLbl();
   }

   static void updateLyrSelLbl() {
      if (lyrSelLbl == null) return;
      int si = selIdx();
      if (si < 0) {
         lyrSelLbl.setText((lyrData.isEmpty() ? "选中层: 无（先在下方添加合成层）" : "选中层: 无（点层行\"选中\"）")
            + firePointStatusText());
      } else {
         JsonValue lv = lyrData.get(si);
         lyrSelLbl.setText("选中层: " + lv.getString("name", "")
            + "  x=" + (int)lv.getFloat("x", 0.0F) + " y=" + (int)lv.getFloat("y", 0.0F)
            + " 缩放=" + lv.getFloat("sx", 1.0F) + "x" + lv.getFloat("sy", 1.0F)
            + " 旋转=" + (int)lv.getFloat("rot", 0.0F) + "°" + firePointStatusText());
      }
   }

   static void refreshLyrHandles() {
      if (lyrGrp == null) return;
      if (hScaleX != null) { lyrGrp.removeChild(hScaleX); hScaleX = null; }
      if (hScaleY != null) { lyrGrp.removeChild(hScaleY); hScaleY = null; }
      if (hRot != null) { lyrGrp.removeChild(hRot); hRot = null; }
      int si = selIdx();
      boolean hasSel = si >= 0 && si < lyrData.size();
      FieldSpec fieldSel = selectedFieldSpec();
      boolean fieldMode = fieldSel != null;
      // 11/8：开火点模式下即使没选中层也要显示箭头（箭头改的是 fireX/fireY，不是层 x/y）。
      boolean fpMode = lyrMoveTarget == 1 && weaponFireLayer() != null;
      // 箭头：选中层或开火点模式 + 开关打开才显示（未选中时与手柄一起隐藏，避免误导）
      if (lyrArrowBtns != null) for (TextButton ab : lyrArrowBtns) ab.visible = handlesVisible && (hasSel || fpMode || fieldMode);
      if (fieldMode) {
         if (!handlesVisible || fieldSel.shape == 0) return;
         hRot = makeRotHandle();
         float fcx = 160.0F + fieldSel.offsetX * lyrDisp;
         float fcy = 160.0F + fieldSel.offsetY * lyrDisp;
         hRot.setPosition(fcx - 56.0F, fcy - 56.0F);
         hRotCx = fcx;
         hRotCy = fcy;
         lyrGrp.addChild(hRot);
         return;
      }
      if (!hasSel || fpMode) return;   // 开火点模式不创建缩放/旋转手柄，避免误以为在改层
      Image li = lyrImgs.get(si);
      JsonValue lv = lyrData.get(si);
      // 11/4：handleFollow=关（默认）→ 手柄钉在画布中心、用层原始尺寸基准、不随旋转；
      //       开 → 手柄贴住选中层（按 x/y 偏移、sx/sy 尺寸、rot 旋转）
      float cx, cy, w, h;
      double r;
      if (handleFollow) {
         cx = 160.0F + lv.getFloat("x", 0.0F) * lyrDisp;
         cy = 160.0F + lv.getFloat("y", 0.0F) * lyrDisp;
         w = li.getWidth();
         h = li.getHeight();
         r = Math.toRadians(lv.getFloat("rot", 0.0F));
      } else {
         cx = 160.0F;
         cy = 160.0F;
         // 11/4：固定 120px 紧凑基准——原用"原始尺寸×预览系数"（96px 贴图≈280px）会把手柄推到画布边缘外被裁一半；
         // 改为钉在画布中心 ±60px，矩形/圆弧全部落在 320 画布内
         w = 120.0F;
         h = 120.0F;
         r = 0.0;
      }
      // 按 arc localToParentCoordinates 推导旋转基向量：局部X→(c,s)，局部Y→(-s,c)
      float c = (float)Math.cos(r), s = (float)Math.sin(r);
      // 缩放矩形×2：右中=sx(局部偏移w/2,0)、上中=sy(局部偏移0,h/2)，随层旋转
      hScaleX = makeScaleHandle(true);
      hScaleX.setPosition(cx + (w / 2.0F) * c - 22.0F, cy + (w / 2.0F) * s - 22.0F);
      lyrGrp.addChild(hScaleX);
      hScaleY = makeScaleHandle(false);
      hScaleY.setPosition(cx - (h / 2.0F) * s - 22.0F, cy + (h / 2.0F) * c - 22.0F);
      lyrGrp.addChild(hScaleY);
      // 1/4 圆弧线：局部右上偏移(w/2,h/2)，随层旋转
      hRot = makeRotHandle();
      hRot.setPosition(cx + (w / 2.0F) * c - (h / 2.0F) * s - 56.0F,
                       cy + (w / 2.0F) * s + (h / 2.0F) * c - 56.0F);
      hRotCx = cx;
      hRotCy = cy;
      lyrGrp.addChild(hRot);
      // 显隐开关：手柄每次重建后默认 visible=true，这里按开关统一打回
      hScaleX.visible = handlesVisible;
      hScaleY.visible = handlesVisible;
      hRot.visible = handlesVisible;
   }

   // 黄色空心小方块（缩放手柄），拖水平→sx、拖垂直→sy（沿屏幕轴，与武器编辑器一致）
   // 用 TextButton(rectStyle) 而非裸 Table：按钮 up/down/over 状态自带实心命中区，点哪都响应
   private static TextButtonStyle scaleRectStyle;
   static void ensureScaleRectStyle() {
      if (scaleRectStyle == null) {
         // 36×36 黄色边框（11/3 扩大：原 24，命中区更大不易点空）
         Pixmap pm = new Pixmap(36, 36);
         for (int yy = 0; yy < 36; yy++) {
            for (int xx = 0; xx < 36; xx++) {
               boolean edge = xx <= 2 || xx >= 33 || yy <= 2 || yy >= 33;
               pm.setRaw(xx, yy, edge ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
            }
         }
         TextureRegionDrawable d = new TextureRegionDrawable(new TextureRegion(new Texture(pm)));
         scaleRectStyle = new TextButtonStyle(Styles.flatt);
         scaleRectStyle.up = d; scaleRectStyle.down = d; scaleRectStyle.over = d;
         scaleRectStyle.checked = null;
         scaleRectStyle.fontColor = Color.yellow;
      }
   }

   static arc.scene.Element makeScaleHandle(final boolean isX) {
      ensureScaleRectStyle();
      TextButton tb = new TextButton("", scaleRectStyle);
      tb.setSize(44.0F, 44.0F);
      tb.addListener(new InputListener() {
         float lx = 0.0F, ly = 0.0F;
         boolean drag = false;
         @Override
         public boolean touchDown(InputEvent e, float sx, float sy, int ptr, KeyCode button) {
            if (button != KeyCode.mouseLeft) return false;
            drag = true; lx = e.stageX; ly = e.stageY; return true;
         }
         @Override
         public void touchDragged(InputEvent e, float sx, float sy, int ptr) {
            int si = selIdx();
            if (!drag || si < 0 || si >= lyrData.size()) return;
            float dx = (e.stageX - lx) * 0.02F;
            float dy = (e.stageY - ly) * 0.02F;
            lx = e.stageX; ly = e.stageY;
            JsonValue lv = lyrData.get(si);
            // 投影到层自身轴（按 arc localToParentCoordinates 推导：rot=0 时 projX=dx, projY=dy，y-up 无需负号）
            // 11/4：手柄不跟随时基准轴也不旋转（r=0），与固定的矩形朝向一致
            double r = Math.toRadians(handleFollow ? lv.getFloat("rot", 0.0F) : 0.0F);
            float c = (float)Math.cos(r), s = (float)Math.sin(r);
            float projX = dx * c + dy * s;
            float projY = -dx * s + dy * c;
            if (isX) {
               float v = Math.max(0.25F, Math.min(8.0F, lv.getFloat("sx", 1.0F) + projX));
               setLyrNum(lv, "sx", v);
            } else {
               float v = Math.max(0.25F, Math.min(8.0F, lv.getFloat("sy", 1.0F) + projY));
               setLyrNum(lv, "sy", v);
            }
            repositionLayerOnly();   // 不重建手柄，保住 touchFocus
         }
         @Override
         public void touchUp(InputEvent e, float sx, float sy, int ptr, KeyCode button) {
            drag = false;
            applySelLayer();         // 松手后重建手柄到最终位置
            save();
         }
      });
      return tb;
   }

   // 1/4 圆弧线（旋转手柄）：程序化生成 80×80 黄弧贴图，拖弧→rot。
   // 命中必须只认环带（半径/角度），不能整块 80×80 透明区都能拖——对照 AmmoEditorUI.ArcActor.hit()
   static arc.scene.Element makeRotHandle() {
      if (lyrArcTex == null) {
         // 112×112 黄弧（11/3 扩大：原 80；中心 56，环带半径按 1.4 倍 37-41→52-57）
         Pixmap pm = new Pixmap(112, 112);
         for (int yy = 0; yy < 112; yy++) {
            for (int xx = 0; xx < 112; xx++) {
               float dx = xx - 56.0F;
               float dy = 55.0F - yy;
               float r = (float)Math.sqrt(dx * dx + dy * dy);
               float a = (float)Math.toDegrees(Math.atan2(dy, dx));
               if (r >= 52.0F && r <= 57.0F && a >= 20.0F && a <= 70.0F) {
                  pm.setRaw(xx, yy, Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F));
               } else {
                  pm.setRaw(xx, yy, 0);
               }
            }
         }
         lyrArcTex = new TextureRegion(new Texture(pm));
      }
      Image im = new Image(lyrArcTex) {
         // 环带命中：只在圆弧本体内接收拖拽，透明区域穿透（范围随扩大同步：r 46-64）
         @Override
         public Element hit(float px, float py, boolean visible) {
            if (!visible) return null;
            float dx = px - 56.0F;
            float dy = py - 56.0F;
            float r = (float)Math.sqrt(dx * dx + dy * dy);
            float ang = (float)Math.toDegrees(Math.atan2(dy, dx));
            return (r >= 46.0F && r <= 64.0F && ang >= 12.0F && ang <= 78.0F) ? this : null;
         }
      };
      im.setSize(112.0F, 112.0F);
      im.addListener(new InputListener() {
         float baseRot = 0.0F, baseAng = 0.0F;
         boolean drag = false;
         float centerX() {
            FieldSpec sf = selectedFieldSpec();
            return sf == null ? hRotCx : 160.0F + sf.offsetX * lyrDisp;
         }
         float centerY() {
            FieldSpec sf = selectedFieldSpec();
            return sf == null ? hRotCy : 160.0F + sf.offsetY * lyrDisp;
         }
         @Override
         public boolean touchDown(InputEvent e, float sx, float sy, int ptr, KeyCode button) {
            if (button != KeyCode.mouseLeft) return false;
            FieldSpec sf = selectedFieldSpec();
            if (sf != null) {
               drag = true;
               baseRot = sf.rotation;
               Vec2 v = lyrGrp.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
               baseAng = -(float)Math.toDegrees(Math.atan2(v.y - centerY(), v.x - centerX()));
               return true;
            }
            int si = selIdx();
            if (si < 0 || si >= lyrData.size()) return false;
            drag = true;
            baseRot = lyrData.get(si).getFloat("rot", 0.0F);
            Vec2 v = lyrGrp.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
            baseAng = -(float)Math.toDegrees(Math.atan2(v.y - centerY(), v.x - centerX()));
            return true;
         }
         @Override
         public void touchDragged(InputEvent e, float sx, float sy, int ptr) {
            FieldSpec sf = selectedFieldSpec();
            if (drag && sf != null) {
               Vec2 v = lyrGrp.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
               float a = -(float)Math.toDegrees(Math.atan2(v.y - centerY(), v.x - centerX()));
               float nr = baseRot - (a - baseAng);
               sf.rotation = ((nr % 360.0F) + 360.0F) % 360.0F;
               FieldEditorUI fe = canvasFieldEditor();
               if (fe != null) fe.changed();
               return;
            }
            int si = selIdx();
            if (!drag || si < 0 || si >= lyrData.size()) return;
            Vec2 v = lyrGrp.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
            float a = -(float)Math.toDegrees(Math.atan2(v.y - centerY(), v.x - centerX()));
            float nr = baseRot - (a - baseAng);
            nr = ((nr % 360.0F) + 360.0F) % 360.0F; // clampRot：wrap 到 0-360
            setLyrNum(lyrData.get(si), "rot", nr);
            repositionLayerOnly();   // 不重建手柄，保住 touchFocus
         }
         @Override
         public void touchUp(InputEvent e, float sx, float sy, int ptr, KeyCode button) {
            drag = false;
            if (selectedFieldSpec() != null) {
               save();
               return;
            }
            applySelLayer();         // 松手后重建手柄到最终位置
            save();
         }
      });
      return im;
   }

   // 预览合成辅助：按名称找贴图，放到 WidgetGroup 指定中心
   private static Image addTexImage(arc.scene.ui.layout.WidgetGroup g, String name, int w, int h, float cx, float cy) {
      return addTexImage(g, name, w, h, cx, cy, null);
   }

   /**
    * 11/8 钻头外延发热：把已建好的 Image 换成「可按加法混合绘制」的 GlowImage，
    * 尺寸/位置/原点/旋转/层级完全照搬（随后 drawTexLayerGroup 会继续设 color / rot）。
    * 只用于 builtin=rim 的层，其它层零影响。
    */
   private static Image toGlowImage(arc.scene.ui.layout.WidgetGroup grp, Image old) {
      try {
         GlowImage gi = new GlowImage(old.getDrawable());
         gi.setSize(old.getWidth(), old.getHeight());
         gi.setPosition(old.x, old.y);
         gi.setOrigin(old.originX, old.originY);
         gi.setRotation(old.getRotation());
         gi.setColor(old.color);
         gi.touchable = Touchable.disabled;
         int idx = old.getZIndex();
         old.remove();
         grp.addChildAt(Math.max(0, idx), gi);
         return gi;
      } catch (Throwable t) {
         return old;   // 极端情况退化为普通 Image（至少能看见），不影响其它层
      }
   }

   /**
    * 预览专用图层：glow=true 时整张图按「加法混合」画。
    * 编辑器预览是 scene2d，Image 默认普通混合；外延发热（rim）只有加法混合才像发光
    * （普通混合 = 一圈不透明橙黄贴纸，就是用户反馈的「热辉光不正确」）。
    * 与引擎 Drill.draw() 里 Draw.blend(Blending.additive) 的写法同源。
    */
   static class GlowImage extends Image {
      boolean glow = false;

      GlowImage(Drawable d) {
         super(d);
      }

      @Override
      public void draw() {
         if (!glow) {
            super.draw();
            return;
         }
         Draw.blend(Blending.additive);
         super.draw();
         Draw.blend();
         Draw.color();
      }
   }

   // 主体传 .orig 原图：烘焙后主体 png 已含层，预览仍以原图为底实时叠层 → 不会双份，且与游玩合成同源
   private static Image addTexImage(arc.scene.ui.layout.WidgetGroup g, String name, int w, int h, float cx, float cy, Path override) {
      if (override != null && Files.isRegularFile(override)) {
         try {
            Pixmap px = new Pixmap(new Fi(override.toFile()));
            Texture t = new Texture(px);
            px.dispose();
            Image im = new Image(new TextureRegion(t));
            im.setSize(w, h);
            im.setPosition(cx - w / 2.0F, cy - h / 2.0F);
            im.touchable = Touchable.disabled;
            g.addChild(im);
            return im;
         } catch (Exception ignored) {
         }
      }
      try {
         AtlasRegion ar = Core.atlas.find(name);
         if (ar != null && ar.found()) {
            Image im = new Image(ar);
            im.setSize(w, h);
            im.setPosition(cx - w / 2.0F, cy - h / 2.0F);
            // 与武器编辑器一致：预览贴图不参与命中，否则会盖住箭头/缩放/圆弧手柄
            im.touchable = Touchable.disabled;
            g.addChild(im);
            return im;
         }
      } catch (Exception e) {
      }
      try {
         Path p = findSpriteFile(name);
         if (p != null) {
            Pixmap px = new Pixmap(new Fi(p.toFile()));
            Texture t = new Texture(px);
            px.dispose();
            Image im = new Image(new TextureRegion(t));
            im.setSize(w, h);
            im.setPosition(cx - w / 2.0F, cy - h / 2.0F);
            im.touchable = Touchable.disabled;
            g.addChild(im);
            return im;
         }
      } catch (Exception e) {
      }
      return null;
   }

   /**
    * 镜像分贴图预览：读同一张 PNG，按 Y 轴（垂直中轴）左右翻转后再贴到画布。
    * 与 AnimWall.parseSpec 里 TextureRegion.flip(true,false) 的运行时行为同源，
    * 保证列表缩略图 / 总预览 / 进图三处看到的镜像完全一致。
    */
   private static Image addTexImageMirrored(arc.scene.ui.layout.WidgetGroup g, Path path,
                                            int w, int h, float cx, float cy) {
      if (path == null || !Files.isRegularFile(path)) return null;
      try {
         Pixmap px = new Pixmap(new Fi(path.toFile()));
         Pixmap flipped = new Pixmap(px.getWidth(), px.getHeight());
         for (int y = 0; y < px.getHeight(); y++) {
            for (int x = 0; x < px.getWidth(); x++) {
               flipped.set(px.getWidth() - 1 - x, y, px.get(x, y));
            }
         }
         px.dispose();
         Texture t = new Texture(flipped);
         flipped.dispose();
         Image im = new Image(new TextureRegion(t));
         im.setSize(w, h);
         im.setPosition(cx - w / 2.0F, cy - h / 2.0F);
         im.touchable = Touchable.disabled;
         g.addChild(im);
         return im;
      } catch (Exception ignored) {
         return null;
      }
   }

   /** 弹丸类主预览：以 frontColor/backColor 合成着色贴图，作为画布主体（替代原 png，实时反映着色）。 */
   private static Image addBulletColorPreview(arc.scene.ui.layout.WidgetGroup g, int w, int h, float cx, float cy) {
      try {
         Pixmap pm = bulletColorPreviewPixmap();
         Texture t = new Texture(pm);
         pm.dispose();
         bulletPreviewTex = t;
         Image im = new Image(new TextureRegion(t));
         im.setSize(w, h);
         im.setPosition(cx - w / 2.0F, cy - h / 2.0F);
         im.touchable = Touchable.disabled;
         g.addChild(im);
         bulletPreviewImg = im;
         return im;
      } catch (Throwable ignored) {
         return null;
      }
   }

   /** 颜色改动后刷新弹丸主预览（重绘 frontColor/backColor 着色，不重建整块画布）。 */
   static void refreshBulletColorPreview() {
      if (bulletPreviewImg == null) return;
      try {
         Pixmap pm = bulletColorPreviewPixmap();
         Texture nt = new Texture(pm);
         pm.dispose();
         bulletPreviewImg.setDrawable(new TextureRegion(nt));
         if (bulletPreviewTex != null) bulletPreviewTex.dispose();
         bulletPreviewTex = nt;
      } catch (Throwable ignored) {
      }
   }

   // ============ 14:44 参考单位武器多贴图编辑（AmmoEditorUI.applyTransformToSprite）============
   // 武器那边"真正游玩能显示"的做法：保存时把多贴图变换【写回游戏实际加载的 sprite png】，
   // 并用 <file>.orig 原图备份保证幂等（每次从原图重算，重复保存不叠加），重新打包后引擎原生绘制即可。
   // 方块固定贴图（静态层）走同一条路：texLayers 合成结果写回主体贴图，不需要任何运行时类 / animSpec。
   // 有 texAnim 的动画方块例外：它每帧要变，仍走 AnimEditUI 的 animSpec 运行时绘制，不参与烘焙（否则双份）。

   /**
    * 「总预览」贴图的内存合成（只读，绝不写盘）：主体原图 + 全部 texLayers（内建 base/barrel、
    * 用户层、mirror 镜像副本）按 x/y/sx/sy/rot/alpha/layer 叠加到一张以主体中心为锚、
    * 向四周对称扩展的画布上 —— 画布不被主体边界限制（"无界"），供图标框选以 (X,Y) 为中心任意放框。
    *
    * 与 bakeLayersToSprite 同口径（sortedLayers + layerOver），两处关键差别：
    *  ① 包含内建层（炮塔用 animSpec 运行时绘制的那几层），否则预览里有、框选源图里没有；
    *  ② 只返回 Pixmap，不改写游戏加载的主体 png —— 炮塔若把内建层烘焙进主体会双份。
    * 调用方负责 dispose 返回的 Pixmap。
    */
   public static Pixmap compositePixmap() {
      try {
         String cn = contentName();
         boolean isConv = false;
         try {
            isConv = AnimEditUI.canShow(file) && !AnimEditUI.isDrill(file);
         } catch (Throwable ignored) {
         }
         String mainName = isConv ? (cn + "-0-0") : mainTexName();
         Path main = findSpriteFile(mainName);
         if (main == null) {
            return null;
         }
         Path orig = main.resolveSibling(main.getFileName() + ".orig");
         Path baseSrc = Files.isRegularFile(orig) ? orig : main;
         Pixmap base = new Pixmap(new Fi(baseSrc.toFile()));
         int W = base.getWidth(), H = base.getHeight();
         List<Pixmap> srcs = new ArrayList<>();
         List<float[]> pars = new ArrayList<>();
         List<Float> lvls = new ArrayList<>();
         double[] bb = {0.0, W, 0.0, H};   // minX, maxX, minY, maxY（以主体左上角为原点，y 向下）
         boolean turret = folderName != null && folderName.contains("block")
            && root.getString("type", "").toLowerCase().contains("turret");
         boolean anyBuiltin = hasBuiltinLayers(root);
         JsonValue layers = root.get("texLayers");

         // 旧式炮塔（没有内建层记录）：底座 -base 画在主体之下、炮管 -top 画在主体之上，与总预览一致
         if (turret && !anyBuiltin) {
            addCompositePart(srcs, pars, lvls, bb, findSpriteFile(cn + "-base"), -1.0F, W, H);
            addCompositePart(srcs, pars, lvls, bb, findSpriteFile(cn + "-top"), 1.0F, W, H);
         } else if (turret && !hasBuiltin(layers, AnimWall.BUILTIN_BASE)) {
            addCompositePart(srcs, pars, lvls, bb, findSpriteFile(cn + "-base"), -1.0F, W, H);
         }

         if (layers != null) {
            for (JsonValue lv : sortedLayers(layers)) {
               if (lv == null || !lv.isObject()) continue;
               String nm = lv.getString("name", "");
               if (nm.isEmpty()) continue;
               Path sp = findSpriteFile(nm);
               if (sp == null) continue;   // 与预览一致：找不到贴图的层不画
               Pixmap src = null;
               try {
                  src = new Pixmap(new Fi(sp.toFile()));
                  float sx = lv.getFloat("sx", 1.0F), sy = lv.getFloat("sy", 1.0F);
                  float rot = lv.getFloat("rot", 0.0F);
                  float dx = lv.getFloat("x", 0.0F), dy = lv.getFloat("y", 0.0F);
                  float alpha = lv.getFloat("alpha", 1.0F);
                  float lvln = lv.getFloat("layer", AnimWall.LVL_DEFAULT);
                  addCompositeLayer(srcs, pars, lvls, bb, src,
                     new float[]{dx, -dy, sx, sy, rot, alpha}, lvln, W, H);
                  if (lv.getBoolean("mirror", false)) {
                     Pixmap flipped = new Pixmap(src.getWidth(), src.getHeight());
                     for (int yy = 0; yy < src.getHeight(); yy++) {
                        for (int xx = 0; xx < src.getWidth(); xx++) {
                           flipped.set(src.getWidth() - 1 - xx, yy, src.get(xx, yy));
                        }
                     }
                     addCompositeLayer(srcs, pars, lvls, bb, flipped,
                        new float[]{-dx, -dy, sx, sy, -rot, alpha},
                        lv.getFloat("mirrorLayer", lvln), W, H);
                  }
               } catch (Throwable ignored) {
                  // 单层读失败不影响其它层
               }
            }
         }

         // 11/10：单位 weapons[] 里每门武器的贴图（name → sprites/<name>.png）不属于 texLayers，
         // 总预览画布也不画它们，导致图标框选的源图只有单位主体、武器贴图「无法被识别」。
         // 这里按引擎口径把它们作为最上层叠进合成图：weapon.x/y 是世界单位（1 世界单位 = 4 贴图像素，
         // Mindustry Draw.scl = 1/4），世界 y 向上 → layerOver 的 dy 向下取负；
         // spriteScaleX/Y、spriteRotation、mirror 与 json 同名；贴图优先 .orig 未烘焙原图。
         JsonValue weapons = root.get("weapons");
         if (weapons != null && weapons.isArray()) {
            for (JsonValue wp : weapons) {
               if (wp == null || !wp.isObject()) continue;
               Pixmap wpm = weaponPixmap(wp);
               if (wpm == null) continue;
               addCompositeLayer(srcs, pars, lvls, bb, wpm,
                  weaponLayerParams(wp), AnimWall.LVL_DEFAULT + 1.0F, W, H);
               if (wp.getBoolean("mirror", false)) {
                  // 引擎 Weapon.mirror 生成配对武器：x' = -x，贴图本身不翻转（flipSprite 才翻转）
                  Pixmap wpm2 = weaponPixmap(wp);
                  if (wpm2 == null) continue;
                  float[] mir = weaponLayerParams(wp);
                  mir[0] = -mir[0];
                  addCompositeLayer(srcs, pars, lvls, bb, wpm2, mir, AnimWall.LVL_DEFAULT + 1.0F, W, H);
               }
            }
         }

         double halfX = Math.max(W / 2.0 - bb[0], bb[1] - W / 2.0);
         double halfY = Math.max(H / 2.0 - bb[2], bb[3] - H / 2.0);
         int NW = Math.max(1, (int)Math.ceil(2.0 * halfX));
         int NH = Math.max(1, (int)Math.ceil(2.0 * halfY));
         Pixmap out = new Pixmap(NW, NH);
         // 层级升序：负数层（主体之下）→ 主体 → 非负数层（主体之上）
         for (int i = 0; i < srcs.size(); i++) {
            if (lvls.get(i) >= 0.0F) continue;
            float[] p = pars.get(i);
            layerOver(out, srcs.get(i), p[0], p[1], p[2], p[3], p[4], p[5]);
         }
         layerOver(out, base, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 1.0F);
         for (int i = 0; i < srcs.size(); i++) {
            if (lvls.get(i) < 0.0F) continue;
            float[] p = pars.get(i);
            layerOver(out, srcs.get(i), p[0], p[1], p[2], p[3], p[4], p[5]);
         }
         base.dispose();
         for (Pixmap p : srcs) p.dispose();
         return out;
      } catch (Throwable t) {
         return null;
      }
   }

   /** 旧式炮塔分贴图（无参数，居中）。 */
   private static void addCompositePart(List<Pixmap> srcs, List<float[]> pars, List<Float> lvls,
                                        double[] bb, Path p, float lvl, int W, int H) {
      if (p == null || !Files.isRegularFile(p)) return;
      try {
         Pixmap src = new Pixmap(new Fi(p.toFile()));
         addCompositeLayer(srcs, pars, lvls, bb, src,
            new float[]{0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 1.0F}, lvl, W, H);
      } catch (Throwable ignored) {
      }
   }

   /** 记录一层并把它变换后的包围盒并入画布边界（与 bakeLayersToSprite 同一套算法）。 */
   private static void addCompositeLayer(List<Pixmap> srcs, List<float[]> pars, List<Float> lvls,
                                         double[] bb, Pixmap src, float[] p, float lvl, int W, int H) {
      double rad = Math.toRadians(p[4]);
      double cs = Math.abs(Math.cos(rad)), sn = Math.abs(Math.sin(rad));
      double a = src.getWidth() * Math.abs(p[2]) / 2.0;
      double b = src.getHeight() * Math.abs(p[3]) / 2.0;
      double ex = a * cs + b * sn, ey = a * sn + b * cs;
      double cx = W / 2.0 + p[0], cy = H / 2.0 + p[1];
      bb[0] = Math.min(bb[0], cx - ex);
      bb[1] = Math.max(bb[1], cx + ex);
      bb[2] = Math.min(bb[2], cy - ey);
      bb[3] = Math.max(bb[3], cy + ey);
      srcs.add(src);
      pars.add(p);
      lvls.add(lvl);
   }

   /** 单位武器贴图名：name 优先，为空时退回 top（与 AmmoEditorUI 载入 Row.name 同口径）。 */
   static String weaponTexName(JsonValue wp) {
      String n = wp == null ? "" : wp.getString("name", "");
      if (n.isEmpty()) n = wp == null ? "" : wp.getString("top", "");
      return n;
   }

   /**
    * 单位 weapons[] 一层转成合成层参数（纯函数，可单测）：{dx, dy, sx, sy, rot, alpha}。
    * 1 世界单位 = 4 贴图像素（Draw.scl = 1/4）；世界 y 向上 → layerOver 的 dy 向下取负。
    * sx/sy 为 0 会让 layerOver 除零，统一兜成 1。
    */
   static float[] weaponLayerParams(JsonValue wp) {
      float wx = wp == null ? 0.0F : wp.getFloat("x", 0.0F);
      float wy = wp == null ? 0.0F : wp.getFloat("y", 0.0F);
      float sx = wp == null ? 1.0F : wp.getFloat("spriteScaleX", 1.0F);
      float sy = wp == null ? 1.0F : wp.getFloat("spriteScaleY", 1.0F);
      float rot = wp == null ? 0.0F : wp.getFloat("spriteRotation", 0.0F);
      if (sx == 0.0F) sx = 1.0F;
      if (sy == 0.0F) sy = 1.0F;
      return new float[]{wx * 4.0F, -wy * 4.0F, sx, sy, rot, 1.0F};
   }

   /** 找单位武器贴图：项目 sprites（优先 .orig 未烘焙原图）→ 原版/内置贴图兜底；找不到返回 null。 */
   private static Pixmap weaponPixmap(JsonValue wp) {
      String nm = weaponTexName(wp);
      if (nm.isEmpty()) return null;
      try {
         Path p = findSpriteFile(nm);
         if (p != null && Files.isRegularFile(p)) {
            Path orig = p.resolveSibling(p.getFileName() + ".orig");
            Path src = Files.isRegularFile(orig) ? orig : p;
            return new Pixmap(new Fi(src.toFile()));
         }
      } catch (Throwable ignored) {
      }
      try {
         return PaintUI.vanillaPixmap(nm);
      } catch (Throwable ignored) {
         return null;
      }
   }

   /** 该 json 是否应走静态烘焙：有具名层 且 没有实际动画数据 */
   public static boolean needsTexBake(JsonValue root) {
      try {
         if (root == null) return false;
         // 11/7：有内建分贴图（底座/炮管/镜像）的炮塔一律走 animSpec 运行时分层绘制，
         // 保存时若再把这些层烘焙进主体 PNG ⇒ 引擎又画一遍 = 双份。整块跳过烘焙。
         // 用户自建层同样由 animSpec 画，也不烘焙，与「有 texAnim 的动画方块跳过」同理。
         // 11/13 例外：水导管的 10 张瓦片是引擎原生槽位（不走 animSpec），不能因为它们存在就屏蔽烘焙，
         // 否则用户在这类内容上自建的层「既不烘焙、也不由 spec 画」⇒ 游戏里彻底不显示。
         if (hasManagedBuiltin(root) && !isConduitOnlyBuiltin(root)) return false;
         JsonValue ls = root.get("texLayers");
         if (ls == null || ls.child == null) return false;
         boolean has = false;
         for (JsonValue lv : ls) {
            if (lv == null || !lv.isObject() || lv.getString("name", "").isEmpty()) continue;
            // 瓦片本身永不烘焙（引擎按文件名原生加载，叠进主体图会变成双份）
            if (isConduitTileKind(lv.getString("builtin", ""))) continue;
            has = true;
            break;
         }
         if (!has) return false;
         JsonValue ta = root.get("texAnim");
         return !(ta != null && ta.child != null);
      } catch (Throwable t) {
         return false;
      }
   }

   /**
    * 11/13 水导管：该内容的「内建层」是否只有引擎瓦片（没有底座/炮管/钻头部件这类真正走 animSpec 的层）。
    * 全为瓦片时 needsTexBake 不因 hasManagedBuiltin 短路，仍按「有没有自建层」判断是否烘焙。
    */
   public static boolean isConduitOnlyBuiltin(JsonValue root) {
      if (root == null) return false;
      boolean seen = false;
      JsonValue ls = root.get("texLayers");
      if (ls != null) {
         for (JsonValue e = ls.child; e != null; e = e.next) {
            if (e == null || !e.isObject()) continue;
            String bk = e.getString("builtin", "");
            if (bk.isEmpty()) continue;
            if (!isConduitTileKind(bk)) return false;
            seen = true;
         }
      }
      JsonValue rm = root.get("removedBuiltins");
      if (rm != null) {
         for (JsonValue e = rm.child; e != null; e = e.next) {
            if (e == null) continue;
            String k = e.asString();
            if (k == null || k.isEmpty()) continue;
            if (!isConduitTileKind(k)) return false;
            seen = true;
         }
      }
      return seen;
   }

   /** 主体贴图原图备份：第一次调用时把当前 png 复制成 <name>.png.orig，之后恒返回它 */
   public static Path texOrigOf(Path sprite) {
      Path orig = sprite.resolveSibling(sprite.getFileName() + ".orig");
      try {
         if (!Files.exists(orig)) {
            Files.copy(sprite, orig, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (Exception ignored) {
      }
      return orig;
   }

   /** 在指定项目 sprites 下找贴图（与 findSpriteFile 同规则 + mod 前缀兜底），不依赖编辑器静态状态 */
   public static Path findSpriteIn(Path sprites, String name, String sub, String modName) {
      if (sprites == null || name == null || name.isEmpty() || !Files.isDirectory(sprites)) return null;
      try {
         if (sub != null && !sub.isEmpty()) {
            Path p = sprites.resolve(sub).resolve(name + ".png");
            if (Files.isRegularFile(p)) return p;
         }
         Path p2 = sprites.resolve(name + ".png");
         if (Files.isRegularFile(p2)) return p2;
         // 文件常比 json 里的名字多带一层 mod 前缀（导入/改名历史）：无条件试一次加前缀
         // 例：层名 111111111-wall-1-side1 → 文件 111111111-111111111-wall-1-side1.png
         if (modName != null && !modName.isEmpty()) {
            String withPrefix = modName + "-" + name;
            Path p3 = sub != null && !sub.isEmpty()
               ? sprites.resolve(sub).resolve(withPrefix + ".png") : null;
            if (p3 != null && Files.isRegularFile(p3)) return p3;
            Path p4 = sprites.resolve(withPrefix + ".png");
            if (Files.isRegularFile(p4)) return p4;
         }
         try (Stream<Path> st = Files.walk(sprites)) {
            final String base = name;
            return st.filter(Files::isRegularFile)
               .filter(q -> q.getFileName().toString().replaceFirst("(?i)\\.[^.]+$", "").equals(base))
               .findFirst().orElse(null);
         }
      } catch (Exception e) {
         return null;
      }
   }

   /**
    * 静态核心（可单测）：从 .orig 原图重算所有 texLayers 合成，写回游戏加载的主体 sprite。
    * 返回 1=已烘焙 0=跳过（无静态层/动画方块） -1=找不到主体贴图 -2=异常。
    */
   public static int bakeLayersToSprite(ModState mod, Path projectRoot, Path jsonFile, JsonValue root) {
      if (!needsTexBake(root)) return 0;
      try {
         String cn = root.getString("name", "");
         if (cn.isEmpty() && jsonFile != null) {
            cn = jsonFile.getFileName().toString().replaceFirst("\\.[^.]+$", "");
         }
         String mainName = cn;
         // 11/4：弹丸类弹药游戏实际加载的是 sprite 字段指向的 png；未填时按 json 文件名找默认弹丸图。
         // 方块/物品仍走 region/fullIcon/icon/itemRegion 链，互不干扰。
         boolean bulletBake = isBallBulletType(root.getString("type", ""));
         if (bulletBake) {
            String sp = root.getString("sprite", "");
            mainName = sp.isEmpty()
               ? (jsonFile == null ? cn : jsonFile.getFileName().toString().replaceFirst("\\.[^.]+$", ""))
               : sp;
         } else {
            for (String f : new String[]{"region", "fullIcon", "icon", "itemRegion"}) {
               String v = root.getString(f, "");
               if (!v.isEmpty()) { mainName = v; break; }
            }
         }
         String sub = "blocks";
         if (jsonFile != null && jsonFile.getParent() != null) {
            sub = jsonFile.getParent().getFileName().toString();
         }
         // 弹丸类弹药 json 在 moddata/bullets，但贴图按 ContentUI 约定放在 sprites/弹药/；
         // 用 BulletFolder.name() 取约定名，保证预览(findSpriteFile/spriteSubDir)与烘焙查同一目录。
         if (bulletBake) sub = new BulletFolder().name();
         Path sprites = projectRoot.resolve("sprites");
         Path main = findSpriteIn(sprites, mainName, sub, mod == null ? "" : mod.name);
         if (main == null) return -1;
         // 传送带例外：主体是 20 格帧图，交给 AnimEditUI.bakeConveyorLayers（内部已含层合成）
         boolean isConv = false;
         try { isConv = AnimEditUI.canShow(jsonFile) && !AnimEditUI.isDrill(jsonFile); } catch (Throwable ignored) {}
         if (isConv) {
            AnimEditUI.bakeConveyorLayers(mod, jsonFile);
            return 1;
         }
         Path orig = texOrigOf(main);
         Pixmap base = new Pixmap(new Fi(orig.toFile()));
         int W = base.getWidth(), H = base.getHeight();

         // 关键：画布以"主体中心"为锚，向四周扩展以容纳所有变换后层，绝不按碰撞箱/主体尺寸裁剪
         // —— 与单位武器多贴图编辑器 transformPixmap/expectedBakedSize 同思路（画布取变换后层包围盒并集），
         // 且相对主体中心对称扩展，保证主体中心仍落在画布中心（方块按贴图中心对齐地块，扩展后不偏移）。
         // 这样分贴图（层）能完整显示，而不是被主体边界切掉。
         double minX = 0, maxX = W, minY = 0, maxY = H;
         List<Pixmap> srcList = new ArrayList<>();
         List<float[]> parList = new ArrayList<>();
         List<Float> lvlList = new ArrayList<>();
         JsonValue layers = root.get("texLayers");
         if (layers != null) {
            for (JsonValue lv : sortedLayers(layers)) {
               if (lv == null || !lv.isObject()) continue;   // 历史数据里混有裸 double，跳过，不整批失败
               // 内建层（底座/炮管/镜像）由运行时 animSpec 分层绘制，绝不烘焙进主体贴图（会双份）。
               if (!lv.getString("builtin", "").isEmpty()) continue;
               String nm = lv.getString("name", "");
               if (nm.isEmpty()) continue;
               Path sp = findSpriteIn(sprites, nm, sub, mod == null ? "" : mod.name);
               if (sp == null) continue;                     // 层贴图缺失：与预览一致（预览里该层也不显示）
               try {
                  Pixmap src = new Pixmap(new Fi(sp.toFile()));
                  float sx = lv.getFloat("sx", 1.0F), sy = lv.getFloat("sy", 1.0F);
                  float rot = lv.getFloat("rot", 0.0F);
                  float dx = lv.getFloat("x", 0.0F), dy = lv.getFloat("y", 0.0F);
                  float alpha = lv.getFloat("alpha", 1.0F);
                  float lvlv = lv.getFloat("layer", AnimWall.LVL_DEFAULT);
                  srcList.add(src);
                  // 11/16 删除 Y 取反：Pixmap 行号向下为正，层坐标 y 向上为正 ⇒ 写入取 −dy。
                  parList.add(new float[]{dx, -dy, sx, sy, rot, alpha});
                  lvlList.add(lvlv);
                  // 11/8：mirror 现在是「本层自带镜像副本」开关（与预览画布 / animSpec 同义），
                  // 不再是「把本层翻过来」。源图保持原样，另追加一份 Y 轴翻转图，x/rot 取反
                  // ⇒ 静态烘焙方块也能得到一正一镜两份，且源层 X 变化时镜像份反向移动。
                  // 内建层（底座/炮管）在上面已 continue，老 builtin=mirror 记录也进不来 ⇒ 零回归。
                  // 不做任何阴影调整：烘焙只合成贴图，阴影由引擎原版路径统一绘制。
                  boolean wantMirror = lv.getBoolean("mirror", false);
                  if (wantMirror) {
                     Pixmap flipped = new Pixmap(src.getWidth(), src.getHeight());
                     for (int yy = 0; yy < src.getHeight(); yy++) {
                        for (int xx = 0; xx < src.getWidth(); xx++) {
                           flipped.set(src.getWidth() - 1 - xx, yy, src.get(xx, yy));
                        }
                     }
                     srcList.add(flipped);
                     parList.add(new float[]{-dx, -dy, sx, sy, -rot, alpha});
                     lvlList.add(lv.getFloat("mirrorLayer", lvlv));
                  }
                  // 该层在画布坐标下的中心与半包围盒（含缩放/旋转）。y 不变、|cos|/|sin| 相同
                  // ⇒ 镜像副本只需把 x 方向的边界按 W/2 - dx 再扩一次。
                  // 11/16 删除 Y 取反：层坐标 y 向上为正（预览 160+y*disp、运行时 Draw.rect(b.y+l.y) 同向），
                  // 而 Pixmap 行号向下为正，烘焙写入必须取 −dy，否则烘焙出来的分贴图在 Y 上与编辑器/游玩相反。
                  double cy = H / 2.0 - dy;
                  double rad = Math.toRadians(rot);
                  double cs = Math.abs(Math.cos(rad)), sn = Math.abs(Math.sin(rad));
                  double a = src.getWidth() * Math.abs(sx) / 2.0;
                  double b = src.getHeight() * Math.abs(sy) / 2.0;
                  double ex = a * cs + b * sn, ey = a * sn + b * cs;
                  double cx = W / 2.0 + dx;
                  minX = Math.min(minX, cx - ex); maxX = Math.max(maxX, cx + ex);
                  minY = Math.min(minY, cy - ey); maxY = Math.max(maxY, cy + ey);
                  if (wantMirror) {
                     double mcx = W / 2.0 - dx;
                     minX = Math.min(minX, mcx - ex); maxX = Math.max(maxX, mcx + ex);
                  }
               } catch (Exception ignored) {
               }
            }
         }
         // 相对主体中心对称扩展：halfX/halfY 取"主体中心到并集边界"的最大距离
         double halfX = Math.max(W / 2.0 - minX, maxX - W / 2.0);
         double halfY = Math.max(H / 2.0 - minY, maxY - H / 2.0);
         int NW = (int) Math.ceil(2.0 * halfX);
         int NH = (int) Math.ceil(2.0 * halfY);
         Pixmap out = new Pixmap(NW, NH);
         // 统一层级轴：从底到顶按数值升序绘制，与预览画布 / 运行时 animSpec 完全同序。
         //   ① 层级 < 0 的层（主体之下）→ ② 主体 base → ③ 层级 >= 0 的层（主体之上）
         // 主体改用 layerOver 叠在透明底上（而不是旧的 setRaw 直接铺满）：主体 PNG 的透明处
         // 会自然露出 ① 的层 = 真正的「主体之下」。旧的「先铺主体再把所有层叠上去」会把
         // 负层级层错误地画到主体之上，导致烘焙产物与预览/游玩不一致。
         for (int i = 0; i < srcList.size(); i++) {
            if (lvlList.get(i) >= 0.0F) continue;
            float[] p = parList.get(i);
            layerOver(out, srcList.get(i), p[0], p[1], p[2], p[3], p[4], p[5]);
         }
         // ② 主体：dx=dy=0、sx=sy=1 → layerOver 把它放在画布中心（与旧 offX/offY 一致）
         layerOver(out, base, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 1.0F);
         base.dispose();
         // ③ 主体之上的层
         for (int i = 0; i < srcList.size(); i++) {
            if (lvlList.get(i) < 0.0F) continue;
            float[] p = parList.get(i);
            layerOver(out, srcList.get(i), p[0], p[1], p[2], p[3], p[4], p[5]);
         }
         for (Pixmap src : srcList) src.dispose();
         PixmapIO.writePng(new Fi(main.toFile()), out);
         out.dispose();
         return 1;
      } catch (Throwable e) {
         arc.util.Log.err("[bakeLayersToSprite] " + e);
         return -2;
      }
   }

   // 11/16 删除「保存时自动烘焙」：保存不再写主体 png（图标=主体 png，每次保存都会变）。
   // 11/16 夜：打包/同步兜底调用 refreshAllTexBakes 也已删除 —— 主体 png（图标）只由用户
   // 手动保存画布 / 导入贴图决定，任何自动流程都不再改写它。

   /**
    * 打包兜底（参考武器"打开编辑器即重烘焙"）：遍历 content 目录下所有 .json，
    * 静态层方块重烘焙 + 清掉上一版误加的 animSpec/type 路由，保证重新打包后进地图就能显示。
    */
   public static int refreshAllTexBakes(ModState mod, Path projectRoot) {
      int n = 0;
      try {
         Path content = projectRoot.resolve("content");
         List<Path> jsons = new ArrayList<>();
         if (Files.isDirectory(content)) {
            try (Stream<Path> st = Files.walk(content)) {
               st.filter(Files::isRegularFile)
                 .filter(p -> p.getFileName().toString().endsWith(".json"))
                 .forEach(jsons::add);
            }
         }
         // 11/4：弹丸类弹药的 json 放在 moddata/bullets（不在 content 下），打包时也要重烘焙合成层，
         // 否则「改了层参数没点保存」时游戏里仍是旧图。
         Path bulletsDir = projectRoot.resolve("moddata").resolve("bullets");
         if (Files.isDirectory(bulletsDir)) {
            try (Stream<Path> st = Files.walk(bulletsDir)) {
               st.filter(Files::isRegularFile)
                 .filter(p -> p.getFileName().toString().endsWith(".json"))
                 .forEach(jsons::add);
            }
         }
         if (jsons.isEmpty()) return 0;
         for (Path p : jsons) {
            try {
               JsonValue r = new JsonReader().parse(new String(Files.readAllBytes(p), StandardCharsets.UTF_8));
               if (r == null || r.get("texLayers") == null) continue;
               boolean staticBake = needsTexBake(r);
               boolean dirty = false;
               // 静态层方块不该有运行时 spec（上一版打包兜底误加过）：恢复原生 type，避免烘焙+运行时双份
               if (staticBake && r.get("animSpec") != null) {
                  String base = r.getString("animBaseType", "");
                  r.remove("animSpec");
                  r.remove("animBaseType");
                  if (!base.isEmpty()) {
                     r.remove("type");
                     r.addChild("type", new JsonValue(base));
                  }
                  dirty = true;
               }
               if (staticBake) {
                  bakeLayersToSprite(mod, projectRoot, p, r);
                  dirty = true;
               }
               if (dirty) {
                  Files.write(p, r.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
                  n++;
               }
            } catch (Exception ignored) {
            }
         }
      } catch (Exception e) {
         arc.util.Log.err("[refreshAllTexBakes] " + e);
      }
      return n;
   }

   // 11/8：手动「烘焙合成」按钮已移除（当时由打包/同步的 bakeLayersToSprite 幂等自动烘焙，手动入口重复）。
   // 11/16 夜：保存不再烘焙（保存会改图标），打包/同步也不再调用 —— bakeLayersToSprite 现仅供
   // SimPlayTest / TurretPartsTest 等单测直调，没有任何产品代码路径会自动烘焙主体贴图。

   // 烘焙核心（静态可测）：将 src 按参数叠加到 out（逆变换采样，绕层中心缩放/旋转，alpha 混合）
   // arc Pixmap rgba8888 raw int = R<<24|G<<16|B<<8|A（alpha 低位 & 0xff，与 makeOutlinePixmap 一致）
   public static void layerOver(Pixmap out, Pixmap src, float dx, float dy, float sx, float sy, float rot, float alpha) {
      int W = out.getWidth(), H = out.getHeight();
      double rad = Math.toRadians(rot);
      float cs = (float) Math.cos(rad);
      float sn = (float) Math.sin(rad);
      int sw = src.getWidth(), sh = src.getHeight();
      for (int py = 0; py < H; py++) {
         for (int px = 0; px < W; px++) {
            float ox = px - W / 2.0F - dx;
            float oy = py - H / 2.0F - dy;
            float rx = (ox * cs + oy * sn) / sx;
            float ry = (-ox * sn + oy * cs) / sy;
            int u = (int) Math.floor(rx + sw / 2.0F);
            int v = (int) Math.floor(ry + sh / 2.0F);
            if (u < 0 || u >= sw || v < 0 || v >= sh) {
               continue;
            }
            int sc = src.getRaw(u, v);
            int sa = sc & 0xff;
            if (sa == 0) {
               continue;
            }
            float as = (sa / 255.0F) * alpha;
            int dc = out.getRaw(px, py);
            float ad = (dc & 0xff) / 255.0F;
            float oa = as + ad * (1.0F - as);
            if (oa <= 0.0F) {
               out.setRaw(px, py, 0);
               continue;
            }
            int r = (int) ((((sc >>> 24) & 0xff) * as + ((dc >>> 24) & 0xff) * ad * (1.0F - as)) / oa);
            int g = (int) ((((sc >>> 16) & 0xff) * as + ((dc >>> 16) & 0xff) * ad * (1.0F - as)) / oa);
            int b = (int) ((((sc >>> 8) & 0xff) * as + ((dc >>> 8) & 0xff) * ad * (1.0F - as)) / oa);
            int al = (int) (oa * 255.0F);
            out.setRaw(px, py, (r << 24) | (g << 16) | (b << 8) | al);
         }
      }
   }

   // $VF: One or more variable merging failures!
   // $VF: Could not properly define all variable types!
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static int renderBulletVisual(Table var0) {
      String var1 = root.getString("type", "BasicBulletType");
      int var2 = 0;
      // 11/14 兵工厂（用户定性：不算弹药，是没有贴图的单位制造厂）：引擎在 spawnUnit != null 时
      //   根本不生成子弹（BulletType.create() L839-847），这里若再画"实时预览"的抽象弹丸块，
      //   会让人以为它有贴图。所以只留一句说明，不画预览、也不给贴图行。
      if (var1.equals("newtest.SpawnUnitBulletType")) {
         var0.add("[lightgray]兵弹不画子弹：引擎直接生成单位（spawnUnit），所以没有贴图。"
            + "制造速率 = 武器行的「装填(帧)」，制造单位在下方参数里填。[]")
            .left().wrap().width(UIUtil.fitW(560.0F)).padTop(4.0F);
         var0.row();
         return 0;
      }
      // 11/4：弹丸类弹药有真实 sprite，程序绘制的抽象红色弹丸块（用户反馈的"红色光点"）不再显示；
      //       预览统一交给上方总画布（主体贴图 + 合成层 + 可缩放碰撞箱），避免"抽象色块 ≠ 实际弹药"。
      //       程序绘制类弹药（激光/液体/闪电…）仍保留原来的形状预览，那里是唯一的可视化。
      final boolean ballBullet = isBallBullet();
      // 12/3 画布用覆写 pref 尺寸的 Table：空 Table 的 pref 由子节点算出，实测会被测成 0 高，
      //   于是光柱只露出一条几像素的蓝线；把 pref 固定成目标尺寸后高度不可能再塌。
      // 12/3(25) 射线族同样按「进图真实大小」预览（默认缩放 4px/世界单位）：
      //   一条 20 格长的射线 ≈ 560px 长、光晕 ≈ 270px 宽，120 高的小画布连光晕都装不下 ⇒ 与持续光束同尺寸 860×300。
      //   仍可能超出画布/屏幕，用户 12/3 明确接受，不做裁剪。
      final boolean bigPv = isBeamGradientType(var1) || isShotLaserType(var1);
      final float pvW = bigPv ? 860.0F : 350.0F;
      final float pvH = bigPv ? 300.0F : 120.0F;
      Table var3 = new Table() {
         @Override
         public float getPrefWidth() {
            return pvW;
         }

         @Override
         public float getPrefHeight() {
            return pvH;
         }
      };
      if (!ballBullet) {
         var0.add("实时预览:").left().padTop(4.0F);
         var0.row();
         applyPreviewBg(var3, var1);
         // 12/3 持续光束按「游戏真实大小」预览（4px/世界单位），画布 860×300；光柱会超出画布/屏幕，用户明确接受。
         var0.add(var3).size(UIUtil.fitW(pvW), UIUtil.fitH(pvH)).padBottom(6.0F);
         var0.row();
      } else {
         var0.add("[lightgray]预览见上方画布（弹丸贴图 / 多贴图 / 碰撞箱）[]").left().wrap().width(UIUtil.fitW(470.0F)).padTop(4.0F);
         var0.row();
      }
      Runnable var5 = () -> {
         if (!ballBullet) applyPreviewBg(var3, var1);
         refreshCollBox();
         var3.invalidateHierarchy();
      };
      if (isRailType(var1) && !ballBullet) {
         // 瞬时光束：动效保留但默认关，关闭时静态显示真正游玩时的菱形画面
         CheckBox varAnimCb = new CheckBox(" 预览动效（默认关）");
         varAnimCb.setChecked(railPreviewAnim());
         varAnimCb.changed(() -> {
            setRailPreviewAnim(varAnimCb.isChecked());
            var5.run();
         });
         var0.add(varAnimCb).left().padBottom(4.0F);
         var0.row();
      }
      boolean var6 = var1.equals("BasicBulletType")
         || var1.equals("LaserBoltBulletType")
         || var1.equals("ArtilleryBulletType")
         || var1.equals("FlakBulletType")
         || var1.equals("BombBulletType")
         || var1.equals("MissileBulletType")
         || var1.equals("newtest.TorpedoBulletType")
         || var1.equals("InterceptorBulletType")
         || var1.equals("MassDriverBolt")
         || var1.equals("SapBulletType");
      if (var6) {
         for (String var10 : new String[]{"sprite", "backSprite"}) {
            String var11 = root.getString(var10, "");
            if (!var11.isEmpty()) {
               Table var12 = new Table();
               addTex(var12, var11, 48.0F);
               var12.add(var10).left().width(80.0F).padRight(6.0F);
               var12.add(var11).left().width(130.0F).padRight(6.0F);
               B.button(var12, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(mod, "", var1x -> importVanillaTex(root, var10, var1x)), 110.0F, 36.0F)
                  .padRight(4.0F);
               B.button(var12, "导入", "Import", () -> importTexToField(root, var10), 80.0F, 36.0F).padRight(4.0F);
               B.button(var12, "编辑", "Edit", () -> PaintUI.editSprite(var11, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 36.0F);
               var0.add(var12).expandX().center();
               var0.row();
               var2++;
            }
         }

         if (var2 == 0) {
            // 11/4：模板 json 不写 sprite，但游戏/项目里有初始弹药贴图；这里显示它，而不是留一个空贴图名。
            String var23 = bulletDefaultSprite();
            Table var25 = new Table();
            int var30 = addTex(var25, var23, 48.0F);
            var25.add("sprite").left().width(80.0F).padRight(6.0F);
            var25.add(var23).left().width(130.0F).padRight(6.0F);
            B.button(var25, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(mod, "", var0x -> importVanillaTex(root, "sprite", var0x)), 110.0F, 36.0F)
               .padRight(4.0F);
            B.button(var25, "导入", "Import", () -> importTexToField(root, "sprite"), 80.0F, 36.0F).padRight(4.0F);
            B.button(var25, "编辑", "Edit", () -> PaintUI.editSprite(var23, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 36.0F);
            var0.add(var25).expandX().center();
            var0.row();
            if (var30 == 0) {
               var0.add("（未找到初始弹药贴图 \"" + var23 + "\"，点\"导入\"选择图片）").center().expandX().width(560.0F).wrap().color(Color.lightGray).padTop(2.0F);
            } else {
               var0.add("当前使用初始弹药贴图 \"" + var23 + "\"；导入自定义贴图后会自动替换").center().expandX().width(560.0F).wrap().color(Color.lightGray).padTop(2.0F);
            }

            var0.row();
            var2 = 1;
         }
         // 11/5：弹丸类「贴图缩小处理」开关：导入贴图时缩放到子弹原生尺寸（默认开=保持原状）
         Table var97 = new Table();
         final TextButton shrinkBtn = new TextButton(bulletShrinkOnImport ? "贴图缩小处理:开" : "贴图缩小处理:关", Styles.flatTogglet);
         shrinkBtn.setChecked(bulletShrinkOnImport);
         shrinkBtn.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
               bulletShrinkOnImport = shrinkBtn.isChecked();
               shrinkBtn.setText(bulletShrinkOnImport ? "贴图缩小处理:开" : "贴图缩小处理:关");
            }
         });
         var97.add(shrinkBtn).size(180.0F, 30.0F);
         var97.add("[gray]导入的贴图自动缩到子弹原生尺寸(默认52px长边)[]").left().padLeft(8.0F).expandX();
         var0.add(var97).left().padTop(6.0F);
         var0.row();
      }
      // 11/5：前色渲染/后色渲染 —— 弹丸主体着色两大主色，置于主预览下方，实时反映到主预览
      boolean fbColors = var1.equals("BasicBulletType") || var1.equals("LaserBoltBulletType")
         || var1.equals("MissileBulletType") || var1.equals("newtest.TorpedoBulletType") || var1.equals("BombBulletType");
      if (fbColors) {
         var0.add("着色（弹丸主体颜色）:").left().padTop(8.0F);
         var0.row();
         renderColorRow(var0, "backColor", "后色渲染", ContentPreviewUI::refreshBulletColorPreview, "f9c27a");
         renderColorRow(var0, "frontColor", "前色渲染", ContentPreviewUI::refreshBulletColorPreview, "fff8e8");
      }
      // 11/5：火焰弹药的"颜色序列" = colorFrom→colorMid→colorTo 三段渐变（非前/后色），实时反映到主预览(圆形火苗)
      if (isFlameType(var1)) {
         var0.add("火焰着色（颜色序列）:").left().padTop(8.0F);
         var0.row();
         renderColorRow(var0, "colorFrom", "起始色(黄)", var5, "ffdd55");
         renderColorRow(var0, "colorMid", "中间色(橙)", var5, "db401c");
         renderColorRow(var0, "colorTo", "末端色(白)", var5, "b4b4b4");
      }
      // 11/5：光束类颜色序列编辑；轨道炮=trailColor（默认黄）
      if (isRailType(var1)) {
         var0.add("光束颜色（trailColor）:").left().padTop(8.0F);
         var0.row();
         renderColorRow(var0, "trailColor", "尾迹色", var5, "e58956");
      }
      // 11/30 用户要求：射线类的「光束颜色序列(colors，逗号分隔)」输入行隐藏 ——
      // 与下方「颜色序列 (colors)」色板编辑的是同一个字段，裸十六进制串意义不大，色板仍是唯一入口。
      if (isFlameRayType(var1)) {
         // 粒子群三色写入自定义类字段；shootEffect 每次渲染都读字段当前值 → 编辑即改游玩特效
         var0.add("火焰粒子颜色（由近到远 / 由生到灭）:").left().padTop(8.0F);
         var0.row();
         renderColorRow(var0, "flameColorFrom", "粒子起始色", var5, "ffdd55");
         renderColorRow(var0, "flameColorMid", "粒子中间色", var5, "db401c");
         renderColorRow(var0, "flameColorTo", "粒子末端色", var5, "b4b4b4");
      }
      if (isFlameRayType(var1)) {
         // 火焰射线是射线类「空子弹」：ContinuousBulletType.applyDamage() 用
         // Damage.collideLine(..., length, ...) 判伤；同时 FlameRayBulletType 的 shootEffect
         // 用 flameSpreadLength(length, e.finpow()) 决定粒子群铺开距离 —— 与原版
         // ContinuousFlameBulletType.draw() 一样，length 同时管判伤和可见火焰长度。
         // 直接写引擎原生 length，不再派生 speed×lifetime。
         float rayLen = getFloatSafe(root, "length", 60.0F);
         if (rayLen <= 0.0F) rayLen = 60.0F;
         var0.add("射出长度（射线判伤距离 + 可见火焰喷射长度 / length）:").left().padTop(6.0F);
         var0.row();
         Table varFl = new Table();
         TextField varFlTf = new TextField(String.valueOf(Math.round(rayLen)));
         varFlTf.setMessageText("60");
         varFlTf.changed(() -> {
            String varFlS = varFlTf.getText().trim();
            if (!varFlS.isEmpty() && varFlS.matches("-?[0-9]*\\.?[0-9]*")) {
               try {
                  float varFlV = Float.parseFloat(varFlS);
                  if (varFlV > 0.0F) {
                     setFieldNum(root, "length", String.valueOf(varFlV));
                     var5.run();
                  }
               } catch (Throwable ignored) {
               }
            }
         });
         varFl.add(varFlTf).width(80.0F).padRight(8.0F);
         varFl.add("[lightgray]世界单位（8 = 1 格）。同时决定射线判伤距离与可见火焰的喷射长度；射程变长时建议同步加大下方粒子密度[]").left().wrap().width(UIUtil.fitW(430.0F));
         var0.add(varFl).left();
         var0.row();
         var2++;
      }
      String[] var24 = switch (var1) {
         case "LaserBulletType", "newtest.LaserHitBoxBulletType", "newtest.HealLaserBulletType", "newtest.CoreLaserShotBulletType" -> new String[]{"length", "width"};
         case "ContinuousLaserBulletType", "ContinuousFlameBulletType", "newtest.GradientLaserBulletType", "newtest.WidthLaserBulletType", "newtest.CoreLaserBulletType", "newtest.CoreFlameBulletType" -> new String[]{"length", "width"};
         case "ContinuousBulletType", "RailBulletType" -> new String[]{"length"};
         // 火焰射线：射出长度走上面的专用输入（length，同时影响判伤与显示），这里只放可编辑的粒子密度
         case "newtest.FlameRayBulletType" -> new String[]{"flameParticles"};
         // 自定义瞬时光束：射出长度 + 菱形间距（间距决定菱形大小，避免重叠）
         case "newtest.ColoredRailBulletType" -> new String[]{"length", "pointEffectSpace"};
         case "ShrapnelBulletType", "newtest.CoreShrapnelBulletType" -> new String[]{"length", "width"};
         case "SapBulletType", "newtest.CoreSapBulletType" -> new String[]{"length", "lengthRand", "width"};
         case "PointLaserBulletType", "newtest.CorePointLaserBulletType" -> new String[0];
         case "FireBulletType" -> new String[]{"radius"};
         // 通用弹丸基类：没有 width/height/length 这类绘制字段
         case "BulletType" -> new String[0];
         case "EmpBulletType" -> new String[]{"radius", "timeDuration"};
         case "LiquidBulletType" -> new String[]{"orbSize", "puddleSize"};
         case "LightningBulletType" -> new String[]{"lightningLength", "lightningLengthRand"};
         default -> new String[]{"width", "height"};
      };
      if (var24.length > 0) {
         Table var26 = new Table();
         int var32 = 0;

         for (String var13 : var24) {
            // 11/30 用户要求：射线长度 / 弹药宽(形状) 后面挂滑块（拖动即写 json，预览与读数实时跟着走）；
            // 其余尺寸字段保持原来的数值框（4 个一行）。
            // 12/3 用户要求可调「每个菱形之间的间距」：pointEffectSpace 也挂滑块（范围 4~80，4=引擎下限）
            if (var13.equals("length") || var13.equals("width") || var13.equals("pointEffectSpace")) {
               var26.add(cnFieldName(var13)).left().padRight(4.0F);
               TextField varLwTf = new TextField(root.getString(var13, ""));
               varLwTf.setMessageText("0");
               var26.add(varLwTf).width(70.0F).padRight(6.0F);
               attachDimSlider(
                  var26,
                  var13,
                  varLwTf,
                  var5,
                  var13.equals("length") ? 140.0F : var13.equals("pointEffectSpace") ? 20.0F : 20.0F
               );
               var26.row();
               var32 = 0;
               continue;
            }
            var26.add(cnFieldName(var13)).left().padRight(4.0F);
            TextField var14 = new TextField(root.getString(var13, ""));
            var14.setMessageText("0");
            var14.changed(() -> {
               String var3x = var14.getText().trim();
               if (!var3x.isEmpty()) {
                  if (var3x.matches("-?[0-9]*\\.?[0-9]*")) {
                     setField(root, var13, var3x);
                     var5.run();
                  }
               }
            });
            var26.add(var14).width(70.0F).padRight(10.0F);
            if (++var32 % 4 == 0) {
               var26.row();
            }
         }

         // 12/4 用户要求：光束要有「渲染强度」的空位 + 滑块 —— 它控制的是外侧散光（光晕）的淡化速度
         //   （越小渗得越近、淡得越快；0 = 外侧不散光、1 = 原样、2 = 更远）。键名 renderIntensity，预览与进图读同一个值。
         //   只对走持续光束渲染器的类型出现（原版持续激光 / 本 Mod 三个持续类 / 勾了柔光的射线）。
         if (isBeamGradientType(var1) || (isSoftGlowType(var1) && softGlowOn())) {
            String varRiInit = root.getString("renderIntensity", "");
            var26.add("渲染强度:").left().padRight(4.0F);
            TextField varRiTf = new TextField(varRiInit);
            varRiTf.setMessageText("1=原样");
            var26.add(varRiTf).width(70.0F).padRight(6.0F);
            attachFloatSlider(var26, "renderIntensity", varRiTf, var5, 1.0F, 0.0F, 2.0F, 0.05F);
            var26.row();
         }

         // 12/4(5) 用户要求：起始端两侧叉刺要有编辑空位 —— 长度 sideLength / 宽度 sideWidth，各挂一条滑块。
         //   两个都是引擎 LaserBulletType 的原生字段（像素画风向里直接吃这两个值；柔光模式按同样的比例画端帽），
         //   预览与进图读的是同一个键，拖动即写 json、预览立刻跟着变。
         //   角度 sideAngle 固定 90°（正上下），面板不铺。
         if (isShotLaserType(var1)) {
            var26.add("叉刺长度:").left().padRight(4.0F);
            TextField varSlenTf = new TextField(root.getString("sideLength", ""));
            varSlenTf.setMessageText("29");
            var26.add(varSlenTf).width(70.0F).padRight(6.0F);
            attachFloatSlider(var26, "sideLength", varSlenTf, var5, 29.0F, 0.0F, 200.0F, 1.0F);
            var26.row();

            var26.add("叉刺宽度:").left().padRight(4.0F);
            TextField varSwidTf = new TextField(root.getString("sideWidth", ""));
            varSwidTf.setMessageText("0.7");
            var26.add(varSwidTf).width(70.0F).padRight(6.0F);
            attachFloatSlider(var26, "sideWidth", varSwidTf, var5, 0.7F, 0.0F, 3.0F, 0.05F);
            var26.row();
         }

         // 12/4 用户要求：持续射线的顶端三角调不了顶角（= 想让它更高更尖），在视觉尺寸里补一行「顶端张角(°)」：
         //   数值框 + 滑块，拖动即写真实字段 frontLength（预览与游戏内同一条绘制路径，不是只在本面板生效）。
         if (isBeamGradientType(var1)) {
            var26.add("顶端张角(°)").left().padRight(4.0F);
            TextField varTipTf = new TextField("");
            varTipTf.setMessageText("如 60");
            var26.add(varTipTf).width(70.0F).padRight(6.0F);
            attachTipAngleSlider(var26, varTipTf, var5);
            var26.row();
         }

         // 12/3 用户要求：「渐变色」控制块搬到「视觉尺寸」右侧的空位（左边尺寸、右边渐变）。
         //   12/3b 用户反馈这里不该出现「不知名的空白占位」——原先塞在本列的预览画布已撤掉，
         //   预览回到上方总画布（860×300），本列只放渐变滑块，右栏高度跟左栏一致，不留空块。
         Table varDimCol = new Table();
         varDimCol.add("视觉尺寸:").left();
         varDimCol.row();
         varDimCol.add(var26).left();
         Table varTopRow = new Table();
         varTopRow.add(varDimCol).top().left();
         if (isBeamGradientType(var1) || (isSoftGlowType(var1) && softGlowOn())) {
            Table varGradCol = new Table();
            buildBeamGradientBlock(varGradCol, var1, root, var5);
            varTopRow.add(varGradCol).top().left().padLeft(24.0F);
         }
         // 12/3 用户要求：光束屏幕震荡开关放在这一行的右侧（视觉尺寸 / 渐变色 之后）
         addBeamShakeToggle(varTopRow);
         // 12/4 持续光束「射击时动态渲染强度」开关（默认开），紧挨震屏开关排列
         addBeamDynToggle(varTopRow);
         // 12/4 射线：同一位置给「是否应用柔光」（勾上 = 以持续光束形式渲染，取消 = 像素画风）
         addSoftGlowToggle(varTopRow);
         var0.add(varTopRow).left().padTop(6.0F);
         var0.row();
         var2++;
      }

      boolean var27 = var1 != null
         && (
            isLaserColorsType(var1)
               || var1.equals("ContinuousBulletType")
               || isRailType(var1)
               || var1.equals("PointLaserBulletType")
               || var1.equals("newtest.CorePointLaserBulletType")
               || var1.equals("ShrapnelBulletType")
               || var1.equals("newtest.CoreShrapnelBulletType")
               || var1.equals("SapBulletType")
               || var1.equals("newtest.CoreSapBulletType")
         );
      // 12/2 宽度碰撞类型：碰撞宽直接取「弹宽(形状)」width（不是引擎写死的 6 格），
      // 没有需要额外填的碰撞参数，也不再显示"固定 6 格宽"那句提示 —— 整块不出现。
      if (!"newtest.WidthLaserBulletType".equals(var1) && !"newtest.CoreLaserBulletType".equals(var1)) {
      var0.add("碰撞箱:").left().padTop(6.0F);
      var0.row();
      if (var27) {
         if (!var1.equals("LaserBulletType") && !var1.equals("newtest.LaserHitBoxBulletType")) {
            Table var34 = var0.table().get();
            var34.add("[orange]光束碰撞箱 = 光束全长 × 固定 6 格宽（引擎写死，不可调；宽度与视觉宽度无关）[]").left().wrap().width(470.0F);
            var0.row();
         } else {
            Table var33 = new Table();
            var33.add("碰撞箱:").left().padRight(10.0F);
            var33.add("碰撞长X(格)").left().padRight(6.0F);
            TextField var39 = new TextField(root.getString("hitBoxX", ""));
            var39.setMessageText("0=按光束全长");
            var39.changed(() -> {
               String var2x = var39.getText().trim();
               if (var2x.isEmpty()) {
                  root.remove("hitBoxX");
               } else {
                  if (!var2x.matches("-?[0-9]*\\.?[0-9]*")) {
                     return;
                  }

                  setFieldNum(root, "hitBoxX", var2x);
               }

               autoLaserType();
               var5.run();
            });
            var33.add(var39).width(90.0F).padRight(12.0F);
            var33.add("碰撞宽Y(格)").left().padRight(6.0F);
            TextField var46 = new TextField(root.getString("hitBoxY", ""));
            var46.setMessageText("0=默认6格");
            var46.changed(() -> {
               String var2x = var46.getText().trim();
               if (var2x.isEmpty()) {
                  root.remove("hitBoxY");
               } else {
                  if (!var2x.matches("-?[0-9]*\\.?[0-9]*")) {
                     return;
                  }

                  setFieldNum(root, "hitBoxY", var2x);
               }

               autoLaserType();
               var5.run();
            });
            var33.add(var46).width(90.0F).padRight(10.0F);
            var0.add(var33).left();
            var0.row();
            var0.add("[lightgray]X=沿光束方向判定长度（格，留空或0=光束全长）、Y=判定宽度（格，留空或0=引擎默认6格）；填写任意一项即自动启用自定义碰撞（保存为自定义类型），两项都留空即引擎默认；保存后点'打包到 mods'生效[]")
               .left()
               .wrap()
               .width(470.0F)
               .padTop(2.0F);
            var0.row();
         }
      } else {
         Table var35 = var0.table().get();
         var35.add("碰撞半径 (hitSize)").left().padRight(6.0F);
         TextField var40 = new TextField(root.getString("hitSize", ""));
         collHitSizeFld = var40;   // 11/4：与画布可缩放碰撞箱双向联动
         var40.setMessageText("如4");
         var40.changed(() -> {
            String var2x = var40.getText().trim();
            if (!var2x.isEmpty()) {
               if (var2x.matches("-?[0-9]*\\.?[0-9]*")) {
                  setField(root, "hitSize", var2x);
                  var5.run();
               }
            }
         });
         var35.add(var40).width(80.0F).padRight(10.0F);
         B.button(var35, "重置默认", "Reset", () -> {
            root.remove("hitSize");
            var40.setText("");
            var5.run();
         }, 90.0F, 36.0F);
         var0.add(var35).left();
         var0.row();
         var0.add("[lightgray]碰撞半径 = 伤害判定范围（命中特效触发半径），不影响贴图显示[]").left().wrap().width(470.0F).padTop(2.0F);
         var0.row();
      }
      }

      var2++;
      if (var1.equals("LightningBulletType")) {
         var0.add("闪电专属:").left().padTop(6.0F);
         var0.row();
         Table var28 = new Table();
         String var36 = root.getString("lightningColor", "");
         String var41 = var36.isEmpty() ? "cceeff" : var36;
         Table var47 = new Table();
         setColorBg(var47, var41);
         var28.add(var47).size(36.0F).padRight(6.0F);
         var28.add("闪电颜色 (lightningColor):").left().padRight(6.0F);
         TextField var53 = new TextField(var36);
         var53.setMessageText("如 cceeff");
         var53.changed(() -> setField(root, "lightningColor", var53.getText()));
         var28.add(var53).width(100.0F).padRight(10.0F);
         B.button(var28, "选色", "Pick", () -> pickColor(var3x -> {
               setField(root, "lightningColor", var3x);
               var53.setText(var3x);
               Table var4 = new Table();
               setColorBg(var4, var3x);
               var47.setBackground(null);
               var47.add(var4).size(36.0F);
               var47.invalidateHierarchy();
               var5.run();
            }), 70.0F, 36.0F);
         var28.add("电弧子弹 (lightningType):").left().padRight(6.0F);
         TextField var60 = new TextField(root.getString("lightningType", ""));
         var60.setMessageText("留空=默认电弧");
         var60.changed(() -> setField(root, "lightningType", var60.getText()));
         var28.add(var60).width(130.0F);
         var0.add(var28).left().padTop(2.0F);
         var0.row();
         var2++;
      }

      var27 = var1 != null && var1.equals("LaserBoltBulletType");
      boolean var37 = var27
         || var1.equals("BasicBulletType")
         || var1.equals("ArtilleryBulletType")
         || var1.equals("FlakBulletType")
         || var1.equals("BombBulletType")
         || var1.equals("MissileBulletType")
         || var1.equals("newtest.TorpedoBulletType")
         || var1.equals("InterceptorBulletType")
         // 瞬时光束不显示 weave：RailBulletType.init() 一次性用 Damage.collideLine 生成射线，
         // updateWeaving 在之后的 BulletType.update() 里才旋转 vel，且 lifetime=1，对射线路径毫无影响。
         || var1.equals("ShrapnelBulletType")
         || var1.equals("SapBulletType")
         || var1.equals("EmpBulletType")
         || var1.equals("MultiBulletType")
         || var1.equals("PointBulletType");
      if (var37) {
         var0.add("波浪/轨迹 (weave):").left().padTop(6.0F);
         var0.row();
         Table var42 = new Table();
         var42.add(var27 ? "轨迹摆动周期 (weaveScale):" : "波浪周期 (weaveScale):").left().padRight(4.0F);
         TextField var48 = new TextField(root.getString("weaveScale", ""));
         var48.setMessageText("0");
         var48.changed(() -> {
            String var2x = var48.getText().trim();
            if (!var2x.isEmpty()) {
               if (var2x.matches("-?[0-9]*\\.?[0-9]*")) {
                  setFieldNum(root, "weaveScale", var2x);
                  var5.run();
               }
            }
         });
         var42.add(var48).width(70.0F).padRight(10.0F);
         var42.add(var27 ? "轨迹摆动幅度 (weaveMag):" : "波浪幅度 (weaveMag):").left().padRight(4.0F);
         TextField var54 = new TextField(root.getString("weaveMag", ""));
         var54.setMessageText("0");
         var54.changed(() -> {
            String var2x = var54.getText().trim();
            if (!var2x.isEmpty()) {
               if (var2x.matches("-?[0-9]*\\.?[0-9]*")) {
                  setFieldNum(root, "weaveMag", var2x);
                  var5.run();
               }
            }
         });
         var42.add(var54).width(70.0F).padRight(10.0F);
         var42.add("波浪随机 (weaveRandom):").left().padRight(4.0F);
         CheckBox var61 = new CheckBox("");
         var61.setChecked(root.getBoolean("weaveRandom", false));
         var61.changed(() -> {
            setField(root, "weaveRandom", var61.isChecked());
            var5.run();
         });
         var42.add(var61).left();
         var0.add(var42).left();
         var0.row();
         var2++;
      }

      if (isLaserColorsType(var1)) {
         // 12/2(4) 根本原因（引擎实证 ContinuousLaserBulletType.draw L69-79）：
         //   引擎没有「固定层数」——就是 for(i < colors.length)；每层 stroke = strokeFrom(2.0) → strokeTo(0.5)
         //   按 i/(len-1) 线性收细，所以 colors[0] 最粗（外层光晕）、colors[last] 最细（内芯）。
         //   ⇒ 白色只要落在 colors[0]（或中间层），就会被画成最粗的那一大片白 —— 看起来像「内芯白光」，
         //     实际它在最外层；真正的内芯是最后一段细线。
         //   旧 UI 用「类型默认层数」补位，凭空造出数据里没有的默认白层，还把「内芯颜色」标在那格白上，
         //   于是改内芯永远改不到那片白；点补位格又把默认白写进数据 ⇒ 白芯删了还长回来。
         //   现在层数只认数据，内芯＝真实最后一层。
         final String[] varDef = defaultBeamColors(var1);
         final int varFixed = varDef.length;
         // 12/3 用户要求：块上的说明文字收进「帮助」，标题旁给一个 ? 直接打开帮助弹窗
         Table varColorTitle = new Table();
         varColorTitle.add("颜色序列 (colors):").left();
         B.compactButton(varColorTitle, "?", () -> showHelp(), 26.0F, 26.0F);
         var0.add(varColorTitle).left().padTop(6.0F);
         var0.row();
         Table var43 = new Table();
         Runnable[] var55 = new Runnable[1];
         var55[0] = () -> {
            var43.clearChildren();
            ArrayList<String> var3x = beamColors();
            // 12/2(4)：层数只认数据本身。引擎没有任何「固定层数」：draw() 就是 for(i < colors.length)。
            //   旧版用 max(已存层数, 类型默认层数) 虚拟补位，会凭空造出数据里不存在的默认层（末位白）当「内芯」，
            //   误导判断「白芯在哪一层」；点击补位格又会把默认白真正写进 JSON ⇒ 白芯删了还会长回来。
            //   现在：有 colors → 只铺真实层；没有 colors → 铺引擎默认整串（并标为未设置，点一下才写盘）。
            boolean varEmpty = var3x.isEmpty();
            int varSlots = varEmpty ? varFixed : var3x.size();
            for (int var4 = 0; var4 < varSlots; var4++) {
               final int var6x = var4;
               String var7 = varEmpty ? varDef[var4] : var3x.get(var6x);
               final String var7f = var7;
               Table var9 = new Table();
               Table var8 = colorSwatch(var7, () -> pickColor(var3xx -> {
                     writeBeamColor(varDef, var6x, var3xx);
                     var55[0].run();
                     var5.run();
                  }, var7f));
               var9.add(var8).size(36.0F).row();
               // 12/2：每格下面配删除键（删掉该层、后面的层前移）；未设置时的默认展示格不属于已存数据，不给删除键。
               // 12/2(4)：只留 1 层时也不给删除键 —— 删空会删掉 colors 字段、回落到引擎默认（末位白），白芯就复活了。
               if (!varEmpty && var3x.size() > 1) {
                  B.compactButton(var9, "×", () -> {
                     removeBeamColor(var6x);
                     var55[0].run();
                     var5.run();
                  }, 36.0F, 20.0F);
               } else {
                  var9.add().size(36.0F, 20.0F);
               }
               var9.row();

               // 12/3：内芯色不再单独占一行，统一并进颜色序列本行；
               //   光柱内的上下渐变用下面的「渐变色」块（比例相对位置 + 终点色）。
               // 12/3 用户要求「每种颜色各自一个光芒散布开关」「这一色块是否受渐变色控制」：
               //   每层格子下加一排两个小开关（光 = 光芒散布，渐 = 受渐变色控制），
               //   与色块上下对齐；含义写在「帮助」里，界面只留两个单字开关。
               // 只有 GradientLaserBulletType 这一族（含 Width/CoreLaser、以及会被自动换类的
               //   ContinuousLaserBulletType）才认这两个字段 —— 别的射线类型写了会变成「未知字段」导致
               //   游戏里内容加载失败，所以那些类型不铺这两个开关。
               // 12/4 射线勾了「是否应用柔光」后同样认这两个字段（进图由持续射线那套渲染器绘制）
               if (isBeamGradientType(var1) || (isSoftGlowType(var1) && softGlowOn())) {
                  Table varTog = new Table();
                  CheckBox varCbGlow = new CheckBox("光");
                  varCbGlow.setChecked(beamFlag("colorGlow", var6x));
                  varCbGlow.changed(() -> {
                     setBeamFlag("colorGlow", var6x, varCbGlow.isChecked());
                     var5.run();
                  });
                  CheckBox varCbGrad = new CheckBox("渐");
                  varCbGrad.setChecked(beamFlag("colorGrad", var6x));
                  varCbGrad.changed(() -> {
                     setBeamFlag("colorGrad", var6x, varCbGrad.isChecked());
                     var5.run();
                  });
                  varTog.add(varCbGlow).padRight(2.0F);
                  varTog.add(varCbGrad);
                  var9.add(varTog).row();
               }

               var43.add(var9).padRight(4.0F);
            }

            B.button(var43, "+", "Add", () -> {
               ArrayList<String> var2xx = beamColors();
               // 12/2(4)：未设置时先铺出引擎默认整串（等价于引擎当前表现），再追加
               if (var2xx.isEmpty()) {
                  for (String varD : varDef) var2xx.add(varD);
               }
               int varCur = var2xx.size();
               // 火焰射线按 lengthWidthPans[i*3..] 取尺寸，超过原版 5 层会数组越界，必须卡住
               if ((var1.equals("ContinuousFlameBulletType") || var1.equals("newtest.CoreFlameBulletType")) && varCur >= varFixed) {
                  Vars.ui.showInfoToast("[orange]火焰射线最多 " + varFixed + " 层[]（lengthWidthPans 只到第 " + varFixed + " 层），已到上限", 2.0F);
               } else {
                  // 12/2(4)：追加层默认复制当前内芯色 —— 旧版硬写 ffffff，等于每点一次 + 就多造一层白芯
                  var2xx.add(var2xx.get(var2xx.size() - 1));
                  writeBeamColors(var2xx);
                  // 12/4：新加这一层 [光][渐] 默认都开（该位上可能残留上一轮删层留下的 0）
                  forceBeamFlagOn(var2xx.size() - 1);
                  var55[0].run();
                  var5.run();
               }
            }, 36.0F, 56.0F);
            var43.invalidateHierarchy();
         };
         var55[0].run();
         var0.add(var43).left();
         var0.row();
         // 12/3 「渐变色」块已移到「视觉尺寸」右侧（见上方 isBeamGradientType 分支），这里不再重复铺一份。
         // 12/2(6) 用户要求「让光晕参数可调整」：把控制光晕的三个字段做成常显行（留空 = 引擎默认）
         var2++;
      }
      // 12/3：光晕块对所有射线类统一给（colors 族 + 点激光/破片/吸取），
      //   否则后三类的 lightStroke/lightOpacity/lightColor 在弹药页根本无处可改（只能在参数页碰运气）。
      // 12/4：瞬时光束（射线）也要这一块 —— 柔光模式的光晕宽度/浓度、像素画风的光晕色都靠它。
      if (isBeamGlowType(var1) && (!isLaserColorsType(var1) || isSoftGlowType(var1))) {
         buildBeamGlowBlock(var0, var1, root, var5);
         var2++;
      }
      String[] var44_1;
      if (var1.equals("PointLaserBulletType") || var1.equals("newtest.CorePointLaserBulletType")) {
         var44_1 = new String[]{"color"};
      } else if (var1.equals("ShrapnelBulletType") || var1.equals("newtest.CoreShrapnelBulletType")) {
         var44_1 = new String[]{"fromColor", "toColor"};
      } else if (var1.equals("SapBulletType") || var1.equals("newtest.CoreSapBulletType")) {
         var44_1 = new String[]{"color"};
      } else if (var1.equals("ArtilleryBulletType")) {
         var44_1 = new String[]{"colorFrom", "colorMid", "colorTo"};
      } else if (var1.equals("BasicBulletType") || var1.equals("LaserBoltBulletType") || isFlameType(var1) || var1.equals("MissileBulletType") || var1.equals("newtest.TorpedoBulletType") || var1.equals("BombBulletType")) {
         var44_1 = new String[]{"mixColorFrom", "mixColorTo", "hitColor", "trailColor", "lightColor", "healColor", "suppressColor", "lightningColor"};
      } else if (var1.equals("EmpBulletType")) {
         var44_1 = new String[]{"trailColor", "lightColor", "healColor", "lightningColor"};
      } else if (var1.equals("LightningBulletType")) {
         var44_1 = new String[]{"hitColor", "trailColor", "lightColor"};
      } else {
         var44_1 = new String[]{"hitColor", "trailColor", "lightColor", "lightningColor"};
      }

      for (String var64 : var44_1) {
         // 12/2(6)：射线的 lightColor / hitColor 已在上面的「光晕」块里给了可清空的行，这里跳过避免同一字段出现两处
         if (isBeamGlowType(var1) && (var64.equals("lightColor") || var64.equals("hitColor"))) {
            continue;
         }
         String var15 = root.getString(var64, "");
         boolean var16 = var64.equals("color")
            || var64.equals("fromColor")
            || var64.equals("toColor")
            || var64.equals("colorFrom")
            || var64.equals("colorMid")
            || var64.equals("colorTo")
            || var64.equals("backColor")
            || var64.equals("frontColor")
            || var64.equals("flareColor");
         if (!var15.isEmpty() || var16) {
            Table var17 = new Table();
            String var18 = var15.isEmpty() ? "ffffff" : var15;
            Table var19 = new Table();
            setColorBg(var19, var18);
            var17.add(var19).size(36.0F).padRight(6.0F);
            var17.add(cnFieldName(var64)).left().width(100.0F).padRight(6.0F);
            TextField var20 = new TextField(var15);
            var20.setMessageText("如 ffaa00");
            var20.changed(() -> setField(root, var64, var20.getText()));
            var17.add(var20).width(110.0F).padRight(6.0F);
            String var21 = var64;
            B.button(var17, "选色", "Pick", () -> pickColor(var3x -> {
                  setField(root, var21, var3x);
                  var20.setText(var3x);
                  var17.clearChildren();
                  Table var4 = new Table();
                  setColorBg(var4, var3x);
                  var17.add(var4).size(36.0F).padRight(6.0F);
                  var17.add(cnFieldName(var21)).left().width(100.0F).padRight(6.0F);
                  var17.add(var20).width(110.0F).padRight(6.0F);
                  B.button(var17, "选色", "Pick", () -> pickColor(var2xxx -> {
                        setField(root, var21, var2xxx);
                        var20.setText(var2xxx);
                     }), 70.0F, 36.0F);
                  var17.invalidateHierarchy();
               }), 70.0F, 36.0F);
            var0.add(var17).left().padTop(2.0F);
            var0.row();
            var2++;
         }
      }

      if (var1.equals("LiquidBulletType") || var1.equals("SpaceLiquidBulletType")) {
         String var50 = root.getString("liquid", "");
         var0.add("液体类型 (liquid):").left().padTop(6.0F);
         var0.row();
         Table var58 = new Table();
         var58.add(var50.isEmpty() ? "[gray]未设置[]" : var50).left().width(120.0F).padRight(6.0F);
         B.button(var58, "选液体", "Pick", () -> DictionaryUI.show(var1x -> {
               setField(root, "liquid", var1x);
               var58.clearChildren();
               var58.add(var1x).left().width(120.0F).padRight(6.0F);
               B.button(var58, "选液体", "Pick", () -> {
               }, 80.0F, 36.0F).padRight(4.0F);
               var58.invalidateHierarchy();
            }, "liquids"), 80.0F, 36.0F);
         var0.add(var58).left();
         var0.row();
         var2++;
      }

      String[] var51;
      if (var1.equals("PointLaserBulletType")) {
         var51 = new String[]{"laser", "laserEnd"};
      } else if (var1.equals("SapBulletType")) {
         var51 = new String[]{"laserRegion", "laserEndRegion"};
      } else {
         var51 = new String[0];
      }

      for (String var66 : var51) {
         String var67 = root.getString(var66, "");
         Table var68 = new Table();
         addTex(var68, var67, 48.0F);
         var68.add(cnFieldName(var66)).left().width(100.0F).padRight(6.0F);
         var68.add(var67.isEmpty() ? "[gray]未设置[]" : var67).left().width(140.0F).padRight(6.0F);
         B.button(var68, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(mod, "", var1x -> importVanillaTex(root, var66, var1x)), 110.0F, 36.0F)
            .padRight(4.0F);
         B.button(var68, "导入", "Import", () -> importTexToField(root, var66), 80.0F, 36.0F);
         var0.add(var68).left().padTop(2.0F);
         var0.row();
         var2++;
      }

      return var2;
   }

   /** 弹丸着色行：色块 + 标签 + 十六进制输入 + 选色；改动即时写入 root 并刷新主预览着色 */
   private static void renderBulletColorRow(Table var0, String var1, String var2) {
      String var3 = root.getString(var1, "");
      Table var4 = new Table();
      Table var5 = new Table();
      setColorBg(var5, var3.isEmpty() ? "ffffff" : var3);
      var4.add(var5).size(36.0F).padRight(6.0F);
      var4.add(var2).left().width(110.0F).padRight(6.0F);
      TextField var6 = new TextField(var3);
      var6.setMessageText("如 ffaa00");
      var6.changed(() -> {
         setField(root, var1, var6.getText().trim());
         refreshBulletColorPreview();
      });
      var4.add(var6).width(110.0F).padRight(6.0F);
      B.button(var4, "选色", "Pick", () -> pickColor(var7 -> {
            setField(root, var1, var7);
            var6.setText(var7);
            Table var8 = new Table();
            setColorBg(var8, var7);
            var4.clearChildren();
            var4.add(var8).size(36.0F).padRight(6.0F);
            var4.add(var2).left().width(110.0F).padRight(6.0F);
            var4.add(var6).width(110.0F).padRight(6.0F);
            B.button(var4, "选色", "Pick", () -> pickColor(var9 -> {
                  setField(root, var1, var9);
                  var6.setText(var9);
                  refreshBulletColorPreview();
               }), 70.0F, 36.0F);
            var4.invalidateHierarchy();
            refreshBulletColorPreview();
         }), 70.0F, 36.0F);
      var0.add(var4).left().padTop(2.0F);
      var0.row();
   }

   // 11/5：通用颜色行（可指定刷新回调）。弹丸类主预览由 bulletColorPreviewPixmap 合成（传 refreshBulletColorPreview），
   //       火焰/光束等非弹丸类预览由 applyPreviewBg 绘制（传 var5 重画），故需一个可注入刷新逻辑的版本。
   private static void renderColorRow(Table var0, String var1, String var2, Runnable varOnChanged) {
      renderColorRow(var0, var1, var2, varOnChanged, null);
   }

   // 11/5 修正：当字段在 JSON 中为空（没写入初始色）时，色块改显示 defColor（与 applyPreviewBg / safeCol 预览回退同套默认色），
   //       而不是恒为白色，消除"纯颜色预览显示白色"的问题。defColor 为 null 时维持原白底行为（兼容前/后色等）。
   private static void renderColorRow(Table var0, String var1, String var2, Runnable varOnChanged, String defColor) {
      renderColorRow(var0, var1, var2, varOnChanged, defColor, null);
   }

   /**
    * @param sink 非 null 时把本行的输入框登记进去（「恢复原版颜色」要就地刷新各档色值，不能靠重开面板）。
    */
   private static void renderColorRow(Table var0, String var1, String var2, Runnable varOnChanged, String defColor,
      java.util.List<TextField> sink) {
      String var3 = root.getString(var1, "");
      String varStart = var3.isEmpty() ? (defColor == null ? "ffffff" : defColor) : var3;
      Table var4 = new Table();
      var4.left();
      // 11/28 色块按「天气参数编辑」那一套接法（一个实心方块、cell 自带尺寸，靠 Table 居中），
      // 不再用上一版那种 0 宽 + padLeft 让位的写法：
      //  ① 色块是 28×28 的正常 cell（.size(SIDE) + padRight(GAP)），文字紧跟其后，行内所有 cell 统一居中
      //     ⇒ 方块中心自然落在文字中线正左侧、右侧留 6px 缝；
      //  ② 画法只画「一个」实心方块（+1.5px 细边框防暗色看不见），不再有四条描边的坐标换算。
      final Label nameLbl = new Label(var2, Styles.defaultLabel);
      final SwatchElement varSwatch = new SwatchElement(nameLbl);
      varSwatch.set(varStart);
      var4.add(varSwatch).size(SwatchElement.SIDE).padRight(SwatchElement.GAP);
      var4.add(nameLbl).left().padRight(8.0F);
      TextField var6 = new TextField(var3);
      var6.setMessageText("如 ffaa00");
      var6.changed(() -> {
         String var7 = var6.getText().trim();
         setField(root, var1, var7);
         varSwatch.set(var7.isEmpty() ? (defColor == null ? "ffffff" : defColor) : var7); // 打字即时重绘色块
         var4.invalidateHierarchy();
         if (varOnChanged != null) varOnChanged.run();
      });
      var4.add(var6).width(110.0F).padRight(6.0F);
      // 色块点击与「选色」按钮共用同一段落盘逻辑，避免两套写法走偏
      java.util.function.Consumer<String> applyPick = var7 -> {
         setField(root, var1, var7);
         var6.setText(var7);
         varSwatch.set(var7);
         var4.invalidateHierarchy();
         if (varOnChanged != null) varOnChanged.run();
      };
      varSwatch.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent ev, float x, float y) {
            pickColor(applyPick, varStart);
         }
      });
      B.button(var4, "选色", "Pick", () -> pickColor(applyPick, varStart), 70.0F, 36.0F);
      if (sink != null) {
         sink.add(var6);
      }
      var0.add(var4).left().padTop(2.0F);
      var0.row();
   }

   /**
    * 色块单元（11/28 三改，对齐「天气参数编辑」的样子）：一个 28×28 的实心方块，占正常 cell，
    * 由 Table 居中 ⇒ 方块中心 = 所在行的文字中线，方块右缘与文字之间留 GAP。
    *  - 上一版的两个坑都出在坐标语义上：
    *    ① 0 宽 cell + padLeft 让位，靠 this.y 取行中线，脆弱；
    *    ② arc 的 Draw.rect(region, x, y, w, h) 里 (x,y) 是【中心】不是左下角 —— 上一版把中心当角点传，
    *       填充被整体抬了半格，四条描边正好落到方块正中间 ⇒ 看起来是 2×2 四个小色块（用户报的「不是4个」）。
    * 现在：cell 给尺寸（SIDE×SIDE），draw 里一律用「自己的盒子中心」，只画一个实心方块 + 1.5px 细边框。
    */
   static class SwatchElement extends Element {
      static final float SIDE = 28f, GAP = 6f, BORDER = 1.5f;
      final Label anchor;
      final Color tint = new Color(Color.white);

      SwatchElement(Label anchor) {
         this.anchor = anchor;
         this.touchable = Touchable.enabled;
      }

      void set(String hex) {
         try {
            tint.set(Color.valueOf(hex));
         } catch (Throwable ignored) {
            tint.set(Color.white);
         }
      }

      @Override
      public Element hit(float hx, float hy, boolean touchable) {
         if (touchable && this.touchable != Touchable.enabled) return null;
         // 命中区 = 整个 28×28 盒子（场景坐标原点在盒子左下角）
         return hx >= 0f && hx < SIDE && hy >= 0f && hy < SIDE ? this : null;
      }

      @Override
      public void draw() {
         // (x,y) 取盒子中心；Draw.rect 的 (x,y) 也是中心 —— 两处同一套语义，不再有半格偏移
         float cx = this.x + this.getWidth() / 2f, cy = this.y + this.getHeight() / 2f;
         float half = SIDE / 2f;
         Draw.color(tint);
         Draw.rect(Core.atlas.white(), cx, cy, SIDE, SIDE);                                  // 唯一的那一个色块
         Draw.color(0f, 0f, 0f, 0.65f);
         Draw.rect(Core.atlas.white(), cx, cy - half + BORDER / 2f, SIDE, BORDER);           // 下边
         Draw.rect(Core.atlas.white(), cx, cy + half - BORDER / 2f, SIDE, BORDER);           // 上边
         Draw.rect(Core.atlas.white(), cx - half + BORDER / 2f, cy, BORDER, SIDE);           // 左边
         Draw.rect(Core.atlas.white(), cx + half - BORDER / 2f, cy, BORDER, SIDE);           // 右边
         Draw.color();
      }
   }

   /**
    * 11/18 用户要求：矿物「挖掘色 / 小地图色块」也用「水方块」那套成熟颜色控件（真色块方块 + 选色里的 RGB 滑块）。
    * 颜色值不在本内容 json 里，而在掉落物品 content/items/&lt;itemDrop&gt;.json 的 color：
    * 读走 ParamEditorUI.currentItemColor、写走 ParamEditorUI.writeItemColor（原版物品走 patch）。
    * 行内十六进制输入框也删掉（「选色」弹窗里本来就有预设板 + RGB 滑块 + 自定义十六进制），
    * 点一下色块即开「选色」，点「确定」立刻落盘。
    * @param itemDrop 掉落物品名提供者（参数页里那个输入框会变，所以按需实时取，不捕获快照）
    * @return 刷新回调（itemDrop 改动时调用即可让色块跟着换物品）
    */
   static Runnable renderItemColorRow(Table t, ModState m, java.util.function.Supplier<String> itemDrop, String label) {
      Table row = new Table();
      row.left();
      final Table swatch = new Table();
      setColorBg(swatch, "ffffff");
      swatch.touchable = Touchable.enabled;
      row.add(swatch).size(36.0F).padRight(6.0F);
      if (label != null && !label.isEmpty()) {
         row.add(label).left().width(150.0F).padRight(6.0F);
      }
      final Runnable[] refresh = new Runnable[1];
      // 色块 = 唯一入口：点一下开「选色」，确定即写入（原「选色 / 应用颜色」两个按钮已删）
      // 11/18 四改：矿物页写的是【本矿自己的 oreColor】，不再是掉落物品的颜色（否则同掉一种物品的矿会一起变色）
      swatch.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent ev, float x, float y) {
            String cur = isOreContent() ? ParamEditorUI.currentOreColor(root, m, itemDrop.get())
               : ParamEditorUI.currentItemColor(m, itemDrop.get());
            pickColor(hex -> applyItemColor(m, itemDrop.get(), hex, refresh[0]), cur == null ? "ffffff" : cur);
         }
      });
      refresh[0] = () -> {
         String hex = isOreContent() ? ParamEditorUI.currentOreColor(root, m, itemDrop.get())
            : ParamEditorUI.currentItemColor(m, itemDrop.get());
         setColorBg(swatch, hex == null ? "ffffff" : hex);
         swatch.invalidateHierarchy();
      };
      t.add(row).left().padTop(2.0F);
      t.row();
      refresh[0].run();
      return refresh[0];
   }

   /** 把 json 的字符串键写成新值（arc 这版 JsonValue 没有 put(String,String)，只能 get().set() / addChild）。 */
   private static void setJsonString(JsonValue v, String key, String val) {
      if (v == null) return;
      JsonValue c = v.get(key);
      if (c != null) {
         c.set(val);
      } else {
         v.addChild(key, new JsonValue(val));
      }
   }

   /** 写入物品颜色 + 统一提示（贴图页 / 参数页两处入口共用同一条文案与同一次落盘）。 */
   private static void applyItemColor(ModState m, String itemDrop, String rawHex, Runnable refresh) {
      String item = itemDrop == null ? "" : itemDrop.trim();
      String hex = ParamEditorUI.normalizeItemColor(rawHex);
      if (item.isEmpty()) {
         Vars.ui.showInfoToast("先填掉落物品 itemDrop", 2.0F);
         return;
      }
      if (hex == null) {
         Vars.ui.showInfoToast("颜色要填 6 位十六进制，如 b3671f", 3.0F);
         return;
      }
      // 矿物：颜色属于【这个矿自己】（写 oreColor + 换 newtest.ColorOreBlock），不再走物品色，
      // 避免「两个矿都掉 copper ⇒ 改一个两个一起变」。
      if (isOreContent()) {
         if (file == null) {
            Vars.ui.showInfoToast("找不到这个矿的 json 文件，无法写入颜色", 3.0F);
            return;
         }
         if (ParamEditorUI.writeOreColor(m, file, hex)) {
            // 内存里的 root 同步成刚落盘的值，供色块回显与后续保存沿用
            setJsonString(root, "type", "newtest.ColorOreBlock");
            setJsonString(root, "oreColor", hex);
            if (refresh != null) refresh.run();
            ModMaker.syncToMods(m);
            Vars.ui.showInfoToast("已写入本矿 oreColor = " + hex + "（只改这一个矿的小地图矿格色，其它矿不受影响），并已重打 mods 里的包；"
               + "完全退出重开游戏才生效。钻机矿斑/粒子仍用掉落物色（itemDrop 的颜色）", 5.0F);
         } else {
            Vars.ui.showInfoToast("写不进这个矿的颜色：确认 json 可读且颜色是 6 位十六进制", 3.0F);
         }
         return;
      }
      if (ParamEditorUI.writeItemColor(m, item, hex)) {
         if (refresh != null) refresh.run();
         // 11/18 用户要求：写盘后顺带把 mods 里那份【已经打包过的旧包】同步成最新，
         // 免得改完只在工程里、游戏里那份 jar 还是旧的。（syncToMods = 不备份的轻量重打包，失败静默）
         ModMaker.syncToMods(m);
         // 11/18：说的不是「打包就好」，而是这一局引擎里到底是不是这个色 —— 内容只在启动时解析一次，
         // 所以写盘后必须完全退出重开游戏；本局里读到的 loaded 仍旧是旧值就是铁证。
         String loaded = ParamEditorUI.loadedItemColor(item);
         if (loaded == null) {
            Vars.ui.showInfoToast("已写入 " + item + " = " + hex + "，并已重打 mods 里的包；完全退出重开游戏才生效（本局还没有这个物品）", 4.0F);
         } else if (!loaded.equals(hex)) {
            Vars.ui.showInfoToast("已写入 " + item + " = " + hex + "，并已重打 mods 里的包；但这一局引擎里仍是 " + loaded
               + "：内容只在启动时解析一次 ⇒ 完全退出重开游戏才生效（生效后小地图矿格色 / 钻机矿斑与粒子跟着变）", 5.0F);
         } else {
            Vars.ui.showInfoToast("已写入 " + item + " = " + hex + "，并已重打 mods 里的包，本局引擎里已是该色（小地图矿格色 / 钻机矿斑与粒子同源；矿脉贴图本身不染色）", 4.0F);
         }
      } else {
         Vars.ui.showInfoToast("写不进 " + item + " 的颜色：颜色只写工程物品；原版物品不再改写（矿物的颜色请点本页色块写进本矿 oreColor）", 3.0F);
      }
   }

   // 液体/气体：无贴图，只展示与编辑 color（液体主色）与光（颜色/亮度/衰减），不提供贴图/多贴图编辑
   private static void renderLiquidColorSection(Table var0) {
      var0.add("[#9ad8ff]液体/气体（无贴图，仅颜色）[]").left().padTop(6.0F).padBottom(4.0F);
      var0.row();
      // 11/28 用户要求：说明性文字不再铺在本体上，统一收进顶部「帮助」弹窗（见 liquidHelpLines）
      renderColorRow(var0, "color", "主色 color", null, "ffffff");
      renderLiquidLightSection(var0);
   }

   // 11/29 光（四改定稿：发光 = 对光源周围整体调色；亮度 = 灯的功率）——
   // 装了该液体的所有方块（管道 / 桥 / 泵 / 储液器 / 工厂 / 发射台 …）发出的光。
   // 引擎原版这条链写死：Drawf.light(方块中心, 方块尺寸×30, lightColor, lightColor.a)，半径/强度/曲线全不可编辑；
   // 且光照缓冲里光色最多只占 a²(1-a)≈0.148，密集管道还会叠白。
   // 六项写进液体 json，由 LumLiquid 承载、LumLight 统一绘制纯色层（见 LumLight）：
   //   lightMul    亮度（存盘仍是「1.0 = 16 格」刻度，可大于 1）：控制照亮半径 = lightMul × 16 格（不封顶），照亮强度 = min(lightMul,1)
   //   lightAlpha  颜色透明度 0..1（UI 0~100%，默认 50%）：越大越没颜色；只控制"额外颜色"那层的量（k = 1 − 它），与照亮无关
   //   lightChroma 颜色浓度 0..1（固定 1 = 纯颜色，UI 隐藏，只留给旧 json 兼容）
   //   lightStart / lightSpeed / lightAccel 衰减三项：已并入亮度，字段仍写盘（旧 json 不报错），但不参与绘制
   private static final String LIQ_LIGHT_MUL = "lightMul", LIQ_LIGHT_CHROMA = "lightChroma", LIQ_LIGHT_ALPHA = "lightAlpha",
      LIQ_LIGHT_START = "lightStart", LIQ_LIGHT_SPEED = "lightSpeed", LIQ_LIGHT_ACCEL = "lightAccel";

   private static void renderLiquidLightSection(Table var0) {
      var0.add("[#9ad8ff]光（装了该液体的所有方块）[]").left().padTop(8.0F).padBottom(4.0F);
      var0.row();
      // 11/28 用户要求：这段长说明从本体剪切进「帮助」（liquidHelpLines），界面只留短标题 + 控件

      renderColorRow(var0, "lightColor", "颜色（光的主体颜色）", null, "ffffff");

      // 11/29 五改：亮度单位改为「格」——16 就是照亮 16 格，0 = 不发光；六改：不再封顶（40 就是 40 格）。
      // 颜色浓度固定 100%（纯颜色）已在界面隐藏，只留亮度（格）+ 颜色透明度（%）。
      renderLightTilesRow(var0, LIQ_LIGHT_MUL, "亮度 lightMul（格）", "照亮多少格（不封顶），0 = 不发光；默认 8", "8");
      renderLightPctRow(var0, LIQ_LIGHT_ALPHA, "颜色透明度 lightAlpha", "0~100，越大越没颜色；只控制额外加的那点色光，照亮范围与照亮强度不变（100 = 一点颜色都不加）", "50");
   }

   /**
    * 数值框的显示文本：只认数字。json 里若是历史垃圾串（例如被 old cleanNumTree 写成字段名 lightMul），
    * 退回该字段的数值默认值并就地修正内存 root —— 输入框里绝不出现"字段名/空串"这类毫无意义的字符。
    */
   private static String numText(String key, String def) {
      String v = root == null ? "" : root.getString(key, def);
      if (v != null) {
         try {
            Double.parseDouble(v.trim());
            return v.trim();
         } catch (Exception ignored) {
         }
      }
      setFieldNum(root, key, def);
      return def;
   }

   private static void renderLightNumRow(Table var0, String key, String label, String hint, String def) {
      Table row = new Table();
      row.left();
      final TextField tf = new TextField(numText(key, def));
      tf.setMessageText(hint);
      row.add().size(36.0F).padRight(8.0F); // 与颜色行的色块同宽，保持标签列对齐
      row.add(label).left().width(230.0F).padRight(8.0F);
      tf.changed(() -> {
         setFieldNum(root, key, tf.getText());
         persistLiquidLight();
      });
      row.add(tf).width(110.0F);
      var0.add(row).left().padTop(2.0F);
      var0.row();
   }

   /**
    * 百分比数值框（11/29）：磁盘里存 0..1，界面显示 0~100（四舍五入取整）。
    * 输入框只认数字，历史垃圾串或空串退回该字段的百分比默认值。
    */
   private static String pctText(String key, String defPct) {
      String raw = root == null ? null : root.getString(key, null);
      if (raw != null) {
         try {
            return String.valueOf(Math.round(Double.parseDouble(raw.trim()) * 100.0));
         } catch (Exception ignored) {
         }
      }
      try {
         setFieldNum(root, key, String.valueOf(Double.parseDouble(defPct) / 100.0));
      } catch (Exception ignored) {
      }
      return defPct;
   }

   /** 把百分比文本写回 0..1 的字段（越界不拦，运行侧按 0..1 截断）。 */
   private static void setPct(JsonValue v, String key, String text) {
      try {
         setFieldNum(v, key, String.valueOf(Double.parseDouble(text.trim()) / 100.0));
      } catch (Exception ignored) {
      }
   }

   /** 亮度「格」显示文本：磁盘仍是「1.0 = 16 格」刻度，界面按格显示（整数不带小数点，小数保留 1 位；不封顶）。 */
   private static String tilesText(String key, String defTiles) {
      String raw = root == null ? null : root.getString(key, null);
      if (raw != null) {
         try {
            return fmtTiles(Double.parseDouble(raw.trim()) * LumLight.MAX_TILES);
         } catch (Exception ignored) {
         }
      }
      try {
         setFieldNum(root, key, String.valueOf(Double.parseDouble(defTiles) / LumLight.MAX_TILES));
      } catch (Exception ignored) {
      }
      return defTiles;
   }

   private static String fmtTiles(double tiles) {
      double v = Math.max(0.0, Math.min((double)LumLight.HARD_MAX_TILES, tiles));
      return v == Math.rint(v) ? String.valueOf((long)Math.rint(v)) : String.format(java.util.Locale.US, "%.1f", v);
   }

   /** 把「格」文本写回 0..1 的字段：不再封顶在 16 格，只截掉负数与手滑的天文数字（上行 1000 格）。 */
   private static void setTiles(JsonValue v, String key, String text) {
      try {
         double t = Math.max(0.0, Math.min((double)LumLight.HARD_MAX_TILES, Double.parseDouble(text.trim())));
         setFieldNum(v, key, String.valueOf(t / (double)LumLight.MAX_TILES));
      } catch (Exception ignored) {
      }
   }

   private static void renderLightTilesRow(Table var0, String key, String label, String hint, String defTiles) {
      Table row = new Table();
      row.left();
      final TextField tf = new TextField(tilesText(key, defTiles));
      tf.setMessageText(hint);
      row.add().size(36.0F).padRight(8.0F); // 与颜色行的色块同宽，保持标签列对齐
      row.add(label).left().width(230.0F).padRight(8.0F);
      tf.changed(() -> {
         setTiles(root, key, tf.getText());
         persistLiquidLight();
      });
      row.add(tf).width(110.0F);
      var0.add(row).left().padTop(2.0F);
      var0.row();
   }

   private static void renderLightPctRow(Table var0, String key, String label, String hint, String defPct) {
      Table row = new Table();
      row.left();
      final TextField tf = new TextField(pctText(key, defPct));
      tf.setMessageText(hint);
      row.add().size(36.0F).padRight(8.0F); // 与颜色行的色块同宽，保持标签列对齐
      row.add(label).left().width(230.0F).padRight(8.0F);
      tf.changed(() -> {
         setPct(root, key, tf.getText());
         persistLiquidLight();
      });
      row.add(tf).width(110.0F);
      var0.add(row).left().padTop(2.0F);
      var0.row();
   }

   /**
    * 光照四项落盘（复用「输入即落盘」口径）：写进液体 json 的同时把 type 切到 newtest.LumLiquid，
    * 否则运行时还是原版 Liquid 类，读不到这四个字段（内容只在启动时解析一次，退出重开游戏后生效）。
    */
   private static void persistLiquidLight() {
      try {
         if (file == null || root == null) return;
         JsonValue disk = new JsonReader().parse(Files.readString(file, StandardCharsets.UTF_8));
         if (disk == null) return;
         setJsonString(disk, "type", "newtest.LumLiquid");
         copyNum(disk, LIQ_LIGHT_MUL, "0.5");
         copyNum(disk, LIQ_LIGHT_CHROMA, "1");
         copyNum(disk, LIQ_LIGHT_ALPHA, "0.5");
         copyNum(disk, LIQ_LIGHT_START, "0");
         copyNum(disk, LIQ_LIGHT_SPEED, "0");
         copyNum(disk, LIQ_LIGHT_ACCEL, "0");
         Files.write(file, disk.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         setJsonString(root, "type", "newtest.LumLiquid");
         migrateLumBlocks();
         // 11/29：以前这里只写工程 json，不进 mods 里的包 —— 参数改了游戏里还是旧的（衰减"怎么设都不动"）。
         // 现在和物品/矿物颜色同口径：写盘后防抖重打一次包，保证 jar 里的 json 就是刚填的值。
         scheduleLiquidSync();
      } catch (Throwable ignored) {
      }
   }

   /** 光照参数落盘后延迟重打 mods 包（输入框逐字触发，防抖 1.2 秒合并成一次）。 */
   private static Timer.Task liquidSyncTask;

   private static void scheduleLiquidSync() {
      final ModState m = mod;
      if (m == null) return;
      if (liquidSyncTask != null) {
         liquidSyncTask.cancel();
         liquidSyncTask = null;
      }
      liquidSyncTask = Timer.schedule(new Timer.Task() {
         @Override
         public void run() {
            liquidSyncTask = null;
            ModMaker.syncToMods(m);
         }
      }, 1.2F);
   }

   /** 把内存 root 里的数值字段抄进磁盘 json（root 没有就按默认值补齐）。 */
   private static void copyNum(JsonValue disk, String key, String def) {
      setFieldNum(disk, key, root.getString(key, def));
   }

   /**
    * 历史做法（11/28）：把本项目里仍是原版类的管道/储液器换成光照版（Conduit→newtest.LumConduit、
    * LiquidRouter→newtest.LumTank）。
    *
    * 11/29 起液体光改由 LumLight 按液体统一发（每帧扫所有装着该 LumLiquid 的方块），
    * 不再依赖"方块类有没有重写 drawLiquidLight"，所以这一步已经不是生效的必要条件；
    * 保留它只是为了兼容老工程与贴图族标记（两个子类现在只是薄子类，几何/运输/贴图全继承原版）。
    * 幂等：已经是 newtest.Lum* 的文件不再改动；只处理 content/blocks 下 type 正好是原版类名的文件。
    */
   private static void migrateLumBlocks() {
      try {
         if (file == null) return;
         Path project = file.getParent().getParent().getParent();
         if (project == null) return;
         Path blocks = project.resolve("content").resolve("blocks");
         if (!Files.isDirectory(blocks)) return;
         try (java.util.stream.Stream<Path> st = Files.list(blocks)) {
            st.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
               try {
                  JsonValue v = new JsonReader().parse(Files.readString(p, StandardCharsets.UTF_8));
                  if (v == null || !v.isObject()) return;
                  String t = v.getString("type", "");
                  String nt = "Conduit".equals(t) ? "newtest.LumConduit"
                     : ("LiquidRouter".equals(t) ? "newtest.LumTank" : null);
                  if (nt == null) return;
                  setJsonString(v, "type", nt);
                  Files.write(p, v.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
               } catch (Throwable ignored) {
               }
            });
         }
      } catch (Throwable ignored) {
      }
   }

   // 波浪配色三档（②暗波纹 ③亮波纹 ④高光）：独立于主色，写进 json 供贴图重算用。
   // 引擎 Floor 没有这些字段 → ContentParser.ignoreUnknownFields=true，静默忽略，不进游戏逻辑。
   private static final String WAVE_DARK = "waveDark", WAVE_BRIGHT = "waveBright", WAVE_HI = "waveHi";
   /** 第三档色常量（只有 arkycite 的 frag 里有 S3）。 */
   private static final String WAVE_S3 = "waveS3";

   // 缓存层（cacheLayer）可选值：字段名 = 引擎 CacheLayer 静态字段名；第二项是中文名。
   // 11/14：这是原有功能（波浪形态选择器），保留不动。
   private static final String[][] CACHE_LAYERS = {
      {"water", "水"}, {"cryofluid", "冷却液"}, {"slag", "熔渣"}, {"tar", "焦油"},
      {"mud", "泥沼"}, {"arkycite", "矿渣"}, {"space", "太空"}, {"normal", "普通"}, {"walls", "墙壁"}
   };

   // 各形态的「原版配色」。① 底色=该形态地面贴图的实测主色（从 Mindustry.jar 里 sprites.aatls+sprites4.png
   // 用引擎自己的 TextureAtlasData 解出来的真像素，不是猜的）；③④=该形态 frag 里写死的波带常量。
   //   water.frag      : 采样 *0.9（蓝通道不压）再 *1.2      → 不覆盖配色，本工具默认用它
   //   cryofluid.frag  : S1=(53,83,93)/100=#87d4ed、S2=(68,90,97)/100=#ade5f7  ← 就是那对「顽固浅蓝/更近蓝」
   //   slag.frag       : S1=(100,60,25)/100=#ff993f、S2=(100,93,49)/100=#ffed7d
   //   arkycite.frag   : S1=#608342、S2=#84a94f、S3=#d2dd76
   // 11/14 重做（用户：每种液体方块的颜色数量与默认色都不同 ⇒ 选项区必须按形态独立）：
   // 每个形态真正的「原版可调颜色」= ① 贴图底色（引擎图集实测）+ frag 里每一个色常量（S1/S2/S3）。
   // 列 = {cacheLayer, ① 底色, S1, S2, S3}；空串 = 该形态原版里**没有**这一档 ⇒ 面板不显示这一行。
   //   底色实测来源（Mindustry.jar 的 sprites.aatls + sprites*.png，用引擎自己的 TextureAtlasData 解出）：
   //     pooled-cryofluid 32×32 整张只有 #6ecdec；molten-slag 32×32 只有 #ff8042；
   //     arkycite-floor 主色 #608342(55%) / 次色 #84a94f(37%)；shallow-water 主色 #586ab8(68%) / 次色 #6476c0(25%)。
   //   色常量实测来源（jar 内 shaders/*.frag 原文）：
   //     cryofluid.frag S1=(53,83,93)/100=#87d4ed  S2=(68,90,97)/100=#ade5f7          → 共 3 色
   //     slag.frag      S1=(100,60,25)/100=#ff993f S2=(100,93,49)/100=#ffed7d         → 共 3 色
   //     arkycite.frag  S1=(96,131,66)/255=#608342 S2=#84a94f S3=#d2dd76             → 共 4 色
   //     water/mud/tar/space：硬算「贴图×系数」，没有任何色常量 ⇒ 原版只有底色可调 → 1 色
   //   （tar/mud/space 的底色尚无图集实测值，暂用工具原默认，不冒充「原版」；用到再补测。）
   private static final String[][] WAVE_FORM_PALETTE = {
      {"water", "586ab8", "", "", ""},
      {"cryofluid", "6ecdec", "87d4ed", "ade5f7", ""},
      {"slag", "ff8042", "ff993f", "ffed7d", ""},
      {"arkycite", "608342", "608342", "84a94f", "d2dd76"},
      {"tar", "a8d9ff", "", "", ""},
      {"mud", "a8d9ff", "", "", ""},
      {"normal", "a8d9ff", "", "", ""},
      {"space", "a8d9ff", "", "", ""}
   };

   /** 每形态的行标题，与 WAVE_FORM_PALETTE 的列一一对应；行数由该形态实际有几档颜色决定。 */
   private static final String[] WAVE_LABELS_SINGLE = {"① 底色"};
   private static final String[] WAVE_LABELS_CRYO =
      {"① 底色", "② 亮波（宽波带 0.49~0.62）", "③ 高光（细带 0.54~0.57）"};
   private static final String[] WAVE_LABELS_SLAG =
      {"① 底色", "② 亮带（noise>0.54）", "③ 亮带核心（noise>0.6）"};
   private static final String[] WAVE_LABELS_ARKY =
      {"① 底色", "② 最暗下限色（max 混合）", "③ 中带（noise>0.5）", "④ 高光（noise>0.85）"};

   /** 每个色档的 json 字段名，与 WAVE_FORM_PALETTE 的列序一致（第 1 列是底色 color，第 2..4 列是 S1..S3）。 */
   private static final String[] WAVE_ROW_FIELDS = {"color", WAVE_BRIGHT, WAVE_HI, WAVE_S3};

   /** 该形态的配色表行（找不到就退回单色形态的 a8d9ff）。 */
   private static String[] wavePalette(String form) {
      for (String[] p : WAVE_FORM_PALETTE) {
         if (p[0].equals(form)) {
            return p;
         }
      }
      return new String[]{"", "a8d9ff", "", "", ""};   // 未知形态：只有底色
   }

   /** 该形态的行标题（行数 = 实际有几个非空档位）。 */
   private static String[] waveRowLabels(String form) {
      if ("cryofluid".equals(form)) {
         return WAVE_LABELS_CRYO;
      }
      if ("slag".equals(form)) {
         return WAVE_LABELS_SLAG;
      }
      if ("arkycite".equals(form)) {
         return WAVE_LABELS_ARKY;
      }
      return WAVE_LABELS_SINGLE;
   }

   /** 该形态实际有几档颜色（含底色）。 */
   public static int waveRowCount(String form) {
      String[] p = wavePalette(form);
      int n = 1;   // 底色永远有
      for (int i = 2; i < 5; i++) {   // 列 2..4 = S1/S2/S3
         if (p[i] != null && !p[i].isEmpty()) {
            n++;
         }
      }
      return n;
   }

   /**
    * 引擎会「整片改写 rgb」的缓存层（CFR 反编译 Mindustry.jar + 直接读 jar 内 shaders/*.frag 实证，非推测）：
    * <pre>
    *   cryofluid.frag : 波带里 color.rgb = S2(#ade5f7) / S1(#87d4ed)   ← 「改不动的浅蓝 + 近白」唯一来源
    *   slag.frag      : color.rgb = S2(#ffed7d) / S1(#ff993f)
    *   arkycite.frag  : gl_FragColor = max(#608342, color) 再叠 #84a94f / #d2dd76
    *   space.frag     : color.rgb = 星空图（整片替换）
    * </pre>
    * 这几层的颜色来自着色器常量，与贴图/配色完全无关 ⇒ 用引擎层时波带色必被覆盖。
    * 所以选到这几层会自动开「自造波浪」（换成本内容自己的同轮廓层，三行全生效）。
    * 反过来 water.frag 只做 vec3(0.9,0.9,1)*、tar.frag *0.6/0.7、mud.frag *1.2/1.4（都是乘法，保色相），
    * normal / walls 没有着色器（CacheLayer.init 里就是裸 new CacheLayer()）—— 这些层三行原样生效。
    */
   private static final String[] RGB_ASSIGN_LAYERS = {"cryofluid", "slag", "arkycite", "space"};

   static boolean isRgbAssignLayer(String layer) {
      if (layer == null) {
         return false;
      }
      for (String s : RGB_ASSIGN_LAYERS) {
         if (s.equals(layer)) {
            return true;
         }
      }
      return false;
   }

   // 水面类方块：配色（color + 三档波浪色）会落成真实贴图，波浪形态（cacheLayer）决定水面动效。
   // 11/13 修正：旧文案「不需要贴图文件」是错的——引擎 Floor 只画 atlas region、不认 json 的 color，
   // 没贴图就是 error 花板 + 地图编辑器里整块消失。
   // 11/14 二次修正（本轮）：波浪是「每帧对整层做后处理的片元着色器」，不是贴图动画。
   //   cryofluid/slag/arkycite/space 的 frag 在波带里直接赋值 color.rgb = 常量 ⇒ 贴图配色必被覆盖，
   //   这才是「冷却液永远是浅蓝+近白、波带色改不动」的唯一原因（详见 RGB_ASSIGN_LAYERS）。
   //   所以这几层不再可选，旧内容里的这类值会迁回 water（只改这一种值）。
   private static void renderWaterFloorSection(Table var0) {
      // 实时刷新：选中形态后清空本区块并原地重建，颜色行数/行标题/默认色立刻按新形态显示。
      // 同步执行（11/6 的教训：Core.app.post 在个别场景不触发，表现为「点了毫无反应」）；
      // 重建异常直接弹 toast，不静默吞掉。
      Runnable selfRebuild = () -> {
         try {
            var0.clear();
            renderWaterFloorSection(var0);
            var0.invalidateHierarchy();
            if (var0.parent != null) {
               var0.parent.invalidateHierarchy();
            }
         } catch (Throwable e) {
            Vars.ui.showInfoToast("水面区重建异常: " + e, 3.0F);
         }
      };
      var0.add("[#9ad8ff]水（颜色生成水面贴图 + 波浪形态 + 波浪配色）[]").left().padTop(6.0F).padBottom(4.0F);
      var0.row();
      // 11/14 用户要求：这些长说明不再铺在界面上（界面被文字占满、整体偏左），统一收进顶部「帮助」弹窗
      // —— 见 waterHelpLines()（showHelp 在本内容为水面方块时会把它排在最前面）。
      // 缺省补 water（旧内容一并自愈）；用户选的形态一律尊重，不再强行改回 water。
      boolean varOld = false;
      if (!root.has("cacheLayer")) {
         setField(root, "cacheLayer", "water");
         varOld = true;
      }
      if (root.has("waveColors")) {
         removeField(root, "waveColors");
         varOld = true;
      }
      // 旧内容自愈判据：该形态应有的色档不齐（或底色缺失）⇒ 还是旧瓦片/旧派生色，要按新配色重画一次。
      String waveForm0 = root.getString("cacheLayer", "water");
      if (!root.has("color") || root.getString("color", "").isEmpty()) {
         varOld = true;
      }
      int rows0 = waveRowCount(waveForm0);
      for (int i = 1; i < rows0; i++) {
         if (!root.has(WAVE_ROW_FIELDS[i]) || root.getString(WAVE_ROW_FIELDS[i], "").isEmpty()) {
            varOld = true;
         }
      }
      // 11/14 自愈：形态选了「整片改写 rgb」的液体层（冷却液/熔渣/矿渣）却还停在引擎层时，引擎会把两条波带的
      // 颜色刷成它自己的常量 ⇒ 面板上 ②③ 两行怎么改都没用（截图里「自造波浪 关 + 冷却液」正是这个状态）。
      // 这类内容一打开面板就切到自造层，保证几行真的都算数（space 是星空层、不是液体，保持不动）。
      // 11/14 起「自造波浪」不再做成面板开关（用户要求隐藏）：默认就是开（改色立刻生效），
      // 开/关完全由本段按形态自动决定 —— 需要自造的形态自动开，选回不需要自造的形态自动收回 floor。
      String waveLayer0 = root.getString("cacheLayer", "water");
      boolean selfStyle0 = "cryofluid".equals(waveLayer0) || "slag".equals(waveLayer0) || "arkycite".equals(waveLayer0);
      if (selfStyle0 && !isAnimWaterFloor(root)) {
         enableSelfWave();
         varOld = true;
         Vars.ui.showInfoToast("该形态的引擎着色器会把波带色写成常量，已自动切到自造波浪层（"
            + waveRowCount(waveLayer0) + " 种颜色全部可改）", 2.5F);
      } else if (!selfStyle0 && isAnimWaterFloor(root)) {
         // 水/泥/焦油/normal/space 的原版层就是原版外观（没有色常量要接管），留着自造层只会多烘焙帧图。
         setField(root, "type", "floor");
         varOld = true;
      }
      // 11/14：选项区按**形态独立**——每个液体方块原版有几档颜色就显示几行（见 WAVE_FORM_PALETTE）。
      // 缺哪个字段就按该形态的原版值补上，用户改过的不动；该形态没有的档位直接从 json 里清掉。
      String waveForm = root.getString("cacheLayer", "water");
      fillWavePalette(root);   // 缺的色档按该形态的原版值补齐（不再按主色乱派生）
      // 自愈：缺贴图的补一份；旧内容第一次打开就按新配色重算，否则进图仍是旧的派生色。
      int made = ensureWaterFloorTex(ModManager.projectRoot(mod), spriteSubDir(), contentName(), root, varOld);
      Runnable varRegen = () -> {
         // 任一配色改动后重算贴图（只覆盖本方法生成的纯色瓦片；用户自己画/导入的多色贴图保持原样）。
         try {
            ensureWaterFloorTex(ModManager.projectRoot(mod), spriteSubDir(), contentName(), root, true);
         } catch (Throwable ignored) {
         }
      };
      String[] wavePal = wavePalette(waveForm);
      int waveRows = waveRowCount(waveForm);
      java.util.List<TextField> varFields = new java.util.ArrayList<>();
      java.util.List<String> varKeys = new java.util.ArrayList<>();
      // 行标题保持短（arc 的 Label 不裁剪：150px 里塞 "#6ecdec" 这类长串会压到右边的输入框上）；
      // 「本形态原版共几档、各档是什么色」的说明见「帮助」弹窗（waterHelpLines）。
      String[] waveLabels = waveRowLabels(waveForm);
      for (int wi = 0; wi < waveRows; wi++) {
         String fieldName = WAVE_ROW_FIELDS[wi];
         String label = waveLabels.length > wi ? waveLabels[wi] : ("第 " + (wi + 1) + " 档");
         renderColorRow(var0, fieldName, label, varRegen, wavePal[wi + 1], varFields);
         varKeys.add(fieldName);
      }
      renderCacheLayerRow(var0, varRegen, selfRebuild);
      // 11/14 用户要求隐藏：「自造波浪」不再做成面板开关，由上面那段按形态自动常开（默认可改色），
      // 所以这里不再渲染开关行。
      renderWaveFramesRow(var0, varRegen);
      renderWaveResetRow(var0, varRegen, varFields, varKeys);
      if (made > 0) {
         var0.add("[lightgray]已生成水面贴图 " + made + " 张（打包进 jar 后进图生效）[]").left().padTop(2.0F);
         var0.row();
      }
   }

   /** 波浪形态（cacheLayer）选择器：原有功能，保留。默认 water，其它层也能选，只是效果受引擎 shader 限制。 */
   private static void renderCacheLayerRow(Table var0, Runnable onChanged, Runnable rebuild) {
      String current = root.getString("cacheLayer", "water");
      Table row = new Table();
      row.left();
      row.add("波浪形态").left().width(150.0F).padRight(6.0F);
      Label value = new Label(cacheLayerLabel(current));
      // 限定宽度：arc 的 Label 不裁剪也不省略，名字一长（如「冷却液 (cryofluid)」）就会把
      // 后面的按钮挤出表宽、压到别的行文字上（「文字重合」的成因之一）。
      value.setEllipsis(true);
      row.add(value).width(180.0F).padRight(6.0F);
      B.button(row, "选择", "Pick", () -> pickCacheLayer(layer -> {
         setField(root, "cacheLayer", layer);
         // 每种形态的原版色档各不相同（数量 + 默认色）：切形态就把该形态的原版色写上，
         // 否则会出现「选了冷却液，三行却还是熔渣的橙色」这种明显不对的默认。
         seedWavePalette(root, layer);
         value.setText(cacheLayerLabel(layer));
         // 这几层的引擎着色器把波带色写成常量 ⇒ 必须走自造波浪层，三行配色才生效。
         // （不是把这些层去掉，而是让它们也能改色。）
         if (isRgbAssignLayer(layer)) {
            enableSelfWave();
         }
         row.invalidateHierarchy();
         if (onChanged != null) {
            onChanged.run();
         }
         if (isRgbAssignLayer(layer)) {
            Vars.ui.showInfoToast("已切到「" + cacheLayerLabel(layer) + "」形态：走自造波浪层，"
               + waveRowCount(layer) + " 种颜色全部可改（颜色行已即时刷新）", 2.5F);
         } else {
            Vars.ui.showInfoToast("已切到「" + cacheLayerLabel(layer) + "」形态：该形态原版只有 "
               + waveRowCount(layer) + " 种可调颜色（颜色行已即时刷新）", 2.5F);
         }
         // 最后再重建本区块：颜色行数/默认色当场变，不必关面板重开。
         if (rebuild != null) {
            rebuild.run();
         }
      }), 96.0F, 34.0F);
      var0.add(row).left().padTop(2.0F);
      var0.row();
      // 11/14：本行过去会在下面补一段「当前走哪种层 / 会被覆盖 / 只做乘法」的说明，现已全部收进
      // 「帮助」弹窗（waterHelpLines），界面上只留这一行「标签 + 当前值 + 选择」。
   }

   /**
    * 开启自造波浪层（type=AnimWaterFloor ⇒ 游戏内会绑到本内容自己的自造层）。
    *
    * <p>11/14 起不在面板上暴露成开关（用户要求隐藏），由 {@code renderWaterFloorSection} 按形态自动开关：
    * 需要改色的形态（冷却液/熔渣/矿渣）自动开，选回水/泥/焦油等自动收回 floor。
    *
    * <p>为什么必须有这条路线：引擎层的 frag 把波带色写成常量，不接管就永远改不动那几档色。
    * 做法是 frag 原文直接读该形态自己的 {@code shaders/<形态>.frag}（噪声轮廓、阈值、UV 位移一个字符不改），
    * 只把写死的色常量（S1/S2/S3）换成 uniform 每帧上传 ⇒ {@code Draw.blit} 每帧都会调 {@code apply()}，
    * 改色即时生效、真逐帧动画，和贴图无关。
    */
   static void enableSelfWave() {
      setField(root, "type", ANIM_FLOOR_TYPE);
      if (!root.has("waveFrames")) {
         setField(root, "waveFrames", "8");
      }
      if (!root.has("waveFrameTime")) {
         setField(root, "waveFrameTime", "0.16");
      }
   }

   /** 帧数 / 每帧秒数（开启动态波浪后才出现）：注意帧图不会逐帧播放，这两个值只影响烘焙出的相位数量。 */
   private static void renderWaveFramesRow(Table var0, Runnable onChanged) {
      if (!isAnimWaterFloor(root)) {
         return;
      }
      Table row = new Table();
      row.left();
      row.add("动画帧数").left().width(150.0F).padRight(6.0F);
      TextField frames = new TextField(String.valueOf(Mathf.clamp(root.getInt("waveFrames", 8), 2, 32)));
      frames.setMessageText("2-32");
      frames.changed(() -> {
         int v;
         try {
            v = Mathf.clamp(Integer.parseInt(frames.getText().trim()), 2, 32);
         } catch (Exception e) {
            return;
         }
         setField(root, "waveFrames", String.valueOf(v));
         if (onChanged != null) {
            onChanged.run();
         }
      });
      row.add(frames).width(80.0F).padRight(6.0F);
      row.add("每帧秒").padLeft(4.0F).padRight(6.0F);
      TextField time = new TextField(String.valueOf(root.getFloat("waveFrameTime", 0.16F)));
      time.setMessageText("如 0.16");
      time.changed(() -> {
         float v;
         try {
            v = Float.parseFloat(time.getText().trim());
         } catch (Exception e) {
            return;
         }
         if (v <= 0.016F) {
            return;
         }
         setField(root, "waveFrameTime", String.valueOf(Mathf.clamp(v, 0.02F, 2.0F)));
         if (onChanged != null) {
            onChanged.run();
         }
      });
      row.add(time).width(80.0F);
      var0.add(row).left().padTop(2.0F);
      var0.row();
   }

   /** 恢复该形态原版颜色：把面板上实际存在的各档写回该形态的原版配色（不按主色派生），并重算贴图。原有功能，保留。 */
   /** 恢复该形态原版颜色：把面板上「实际存在的那几行」就地写回该形态的原版配色（不按主色派生），并重算贴图。原有功能，保留。 */
   private static void renderWaveResetRow(Table var0, Runnable onChanged, java.util.List<TextField> flds,
      java.util.List<String> keys) {
      Table row = new Table();
      row.left();
      B.button(row, "恢复该形态原版颜色", "Reset WaveColors", () -> {
         resetWavePalette(root);
         // 就地刷新输入框：字段名与登记顺序由调用方给出（现在是 color / waveBright / waveHi 三行，
         // 原来硬编码四行（含 waveDark）时，那一行已撤掉，这里改成按 keys 数量走，行数变化不再失配）；
         // setText 会触发 changed → 自动重算贴图，所以不必重开面板。
         if (flds != null && keys != null && flds.size() == keys.size()) {
            for (int i = 0; i < keys.size(); i++) {
               flds.get(i).setText(root.getString(keys.get(i), ""));
            }
         } else if (onChanged != null) {
            onChanged.run();
         }
         Vars.ui.showInfoToast("已恢复 " + cacheLayerLabel(root.getString("cacheLayer", "water")) + " 的原版配色", 2.0F);
      }, 190.0F, 34.0F);
      var0.add(row).left().padTop(2.0F);
      var0.row();
   }

   /** 按该形态的原版配色表补齐缺的色档（用户已填的不动）；该形态没有的档位从 json 里清掉。 */
   /** 把该形态的原版色档整套写进 json（切形态用：数量与默认色都以该形态原版为准）。 */
   private static void seedWavePalette(JsonValue r, String form) {
      if (r == null) {
         return;
      }
      String[] pal = wavePalette(form);
      setField(r, "color", pal[1]);
      for (int i = 1; i < 4; i++) {
         String f = WAVE_ROW_FIELDS[i];
         if (pal[i + 1] == null || pal[i + 1].isEmpty()) {
            removeField(r, f);
         } else {
            setField(r, f, pal[i + 1]);
         }
      }
   }

   private static void fillWavePalette(JsonValue r) {
      if (r == null) {
         return;
      }
      String form = r.getString("cacheLayer", "water");
      String[] pal = wavePalette(form);
      if (!r.has("color") || r.getString("color", "").isEmpty()) {
         setField(r, "color", pal[1]);
      }
      for (int i = 1; i < 4; i++) {
         String f = WAVE_ROW_FIELDS[i];
         if (pal[i + 1] == null || pal[i + 1].isEmpty()) {
            removeField(r, f);
            continue;
         }
         if (!r.has(f) || r.getString(f, "").isEmpty()) {
            setField(r, f, pal[i + 1]);
         }
      }
      removeField(r, WAVE_DARK);   // 旧字段已无渲染作用
   }

   /** 把配色恢复成该形态的原版：①=贴图实测主色，②③④=frag 写死的 S1/S2/S3（没有的档位不写）。 */
   private static void resetWavePalette(JsonValue r) {
      if (r == null) {
         return;
      }
      String form = r.getString("cacheLayer", "water");
      String[] pal = wavePalette(form);
      setField(r, "color", pal[1]);
      for (int i = 1; i < 4; i++) {
         String f = WAVE_ROW_FIELDS[i];
         if (pal[i + 1] == null || pal[i + 1].isEmpty()) {
            removeField(r, f);
         } else {
            setField(r, f, pal[i + 1]);
         }
      }
      removeField(r, WAVE_DARK);
   }

   private static String cacheLayerLabel(String name) {
      for (String[] opt : CACHE_LAYERS) {
         if (opt[0].equals(name)) {
            return opt[1] + " (" + opt[0] + ")";
         }
      }
      return name == null || name.isEmpty() ? "水 (water)" : name;
   }

   private static void pickCacheLayer(java.util.function.Consumer<String> accepted) {
      BaseDialog dialog = new BaseDialog("选择波浪形态");
      Table t = dialog.cont;
      t.defaults().pad(3.0F);
      int col = 0;
      for (String[] opt : CACHE_LAYERS) {
         Table cell = new Table();
         B.button(cell, opt[1], opt[0], () -> {
            accepted.accept(opt[0]);
            dialog.hide();
         }, 110.0F, 44.0F);
         t.add(cell).pad(3.0F);
         if (++col % 3 == 0) {
            t.row();
         }
      }
      t.row();
      t.add("[lightgray]九个形态都在。冷却液·熔渣·矿渣这几层原本的波浪色是引擎着色器里的常量（"
            + "cryofluid.frag 的 #87d4ed/#ade5f7 就是那对改不动的浅蓝与近白），选它们会自动换成同轮廓的可改色层，"
            + "几档颜色就全部由你决定。[]")
         .left().padTop(8.0F).wrap().width(UIUtil.fitW(380.0F));
      dialog.buttons.button("返回", () -> dialog.hide());
      dialog.show();
   }

   /**
    * 12/3 射线族统一判定：凡是「有 colors[] 层色板 + 光晕」的激光/光束/火焰射线。
    * 同时收旧原版类名（已存在内容、迁移前的 json）与新自绘类名，
    * 避免出现「新建的是自绘类，面板却按未知类型渲染 ⇒ 看不到颜色行」这种半修。
    */
   private static boolean isLaserColorsType(String var0) {
      if (var0 == null) return false;
      switch (var0) {
         case "LaserBulletType":
         case "ContinuousLaserBulletType":
         case "ContinuousFlameBulletType":
         case "newtest.LaserHitBoxBulletType":
         case "newtest.HealLaserBulletType":
         case "newtest.GradientLaserBulletType":
         case "newtest.WidthLaserBulletType":
         case "newtest.CoreLaserBulletType":
         case "newtest.CoreLaserShotBulletType":
         case "newtest.CoreFlameBulletType":
            return true;
         default:
            return false;
      }
   }

   /** 走「光晕」块（而不是通用颜色行）的射线类型：与上面的 colors 色板同一组。 */
   private static boolean isBeamGlowType(String var0) {
      return isLaserColorsType(var0)
         || "PointLaserBulletType".equals(var0)
         || "newtest.CorePointLaserBulletType".equals(var0)
         || "ShrapnelBulletType".equals(var0)
         || "newtest.CoreShrapnelBulletType".equals(var0)
         || "SapBulletType".equals(var0)
         || "newtest.CoreSapBulletType".equals(var0);
   }

   /**
    * 12/2(6) 弹药页「光晕」块 —— 用户要求「让光晕参数可调整」。
    *
    * 字段口径（12/3 起）：
    *   · 持续激光这一族（Gradient/Width/CoreLaser）已改成逐层自绘平滑渗光：光色永远取各层自己的颜色，
    *     lightStroke = 光晕半宽（最外层渗距 = max(宽度 − 最外层半径, 宽度/2)，内层按半径比等比），
    *     lightOpacity = 贴边浓度（向外 (1−t)^1.7 连续衰减），glowLayers = 平滑步数（默认 96），
    *     不再读 lightColor（所以本族不给光晕颜色输入行）。
    *   · 其它射线类型（原版激光/点光/破片/吸取）仍只有 lightStroke / lightOpacity / lightColor 三个字段。
    * 以前这三个字段只在「参数」页按 continuousLaser 分类露出，弹药页看不到；数据为空时整行还会被隐藏。
    * 这里固定给行，留空 = 不写 JSON = 用默认（40 / 0.7 / 跟随内芯色）。
    *
    * 另外 hitColor 是唯一「跟 colors 不联动」的着色字段（引擎构造函数里 hitColor = colors[2] 的类默认值，
    * JSON 改了 colors 也不跟着变），命中瞬间会用它闪一下，所以也在这里给一个可清空的行。
    */
   private static void buildBeamGlowBlock(Table var0, String var1, JsonValue var2, Runnable var3) {
      // 12/4 瞬时光束（射线）也要光晕宽度这一行：像素画风里它是「向外扩的宽度」，
      //   勾了柔光之后它就是持续射线口径的「光晕半宽」，同一个字段两种含义都写进帮助。
      final boolean varShotGlow = isSoftGlowType(var1);
      boolean varHasStroke = var1.equals("ContinuousLaserBulletType")
         || var1.equals("newtest.GradientLaserBulletType")
         || var1.equals("newtest.WidthLaserBulletType")
         || var1.equals("newtest.CoreLaserBulletType")
         || var1.equals("ContinuousFlameBulletType")
         || var1.equals("newtest.CoreFlameBulletType")
         || var1.equals("PointLaserBulletType")
         || var1.equals("newtest.CorePointLaserBulletType")
         || var1.equals("ShrapnelBulletType")
         || var1.equals("newtest.CoreShrapnelBulletType")
         || var1.equals("SapBulletType")
         || var1.equals("newtest.CoreSapBulletType")
         || varShotGlow;
      // 12/3(17) 持续激光这一族（Gradient/Width/CoreLaser）的光晕已改为「每层用本层颜色自绘」，
      //   完全不读 lightColor，所以这里不再给光晕颜色输入行（写了也不生效，等于误导）。
      // 12/4 瞬时光束勾了柔光也一样走逐层自绘，取消柔光（像素画风）时才重新读 lightColor。
      final boolean varLayerGlow = var1.equals("newtest.GradientLaserBulletType")
         || var1.equals("newtest.WidthLaserBulletType")
         || var1.equals("newtest.CoreLaserBulletType")
         || (varShotGlow && softGlowOn());
      final boolean varHasGlowColor = varHasStroke && !varLayerGlow;

      var0.add("光晕 (light):").left().padTop(6.0F);
      var0.row();

      Table var4 = new Table();
      if (varHasStroke) {
         var4.add("光晕宽度:").left().padRight(4.0F);
         final TextField var5 = new TextField(var2.getString("lightStroke", ""));
         var5.setMessageText(varShotGlow ? "30" : "40");
         var5.changed(() -> {
            String var6 = var5.getText().trim();
            if (var6.isEmpty()) {
               removeField(var2, "lightStroke");
               var3.run();
            } else if (var6.matches("-?[0-9]*\\.?[0-9]*")) {
               setFieldNum(var2, "lightStroke", var6);
               var3.run();
            }
         });
         var4.add(var5).width(70.0F).padRight(14.0F);
      }

      var4.add("光晕不透明度:").left().padRight(4.0F);
      final TextField var7 = new TextField(var2.getString("lightOpacity", ""));
      var7.setMessageText(varShotGlow ? "0.3" : "0.7");
      var7.changed(() -> {
         String var6 = var7.getText().trim();
         if (var6.isEmpty()) {
            removeField(var2, "lightOpacity");
            var3.run();
         } else if (var6.matches("-?[0-9]*\\.?[0-9]*")) {
            setFieldNum(var2, "lightOpacity", var6);
            var3.run();
         }
      });
      var4.add(var7).width(70.0F);
      var0.add(var4).left();
      var0.row();
      if (varShotGlow && !varLayerGlow) {
         // 像素画风：BeamGlow 直接把 lightStroke 当「向外扩的宽度」，浓度 = lightOpacity
         var0.add("[lightgray]宽度=光晕向外扩的宽度（默认 30，世界单位），浓度=贴边浓度（默认 0.3），填 0 可关掉光晕；勾上「是否应用柔光」后这两项改成持续射线口径（光晕半宽 / 渗光浓度）[]")
            .left().wrap().width(UIUtil.fitW(520.0F));
      } else {
         var0.add("[lightgray]宽度=光晕半宽（默认 40）：最外层渗距 = max(宽度 − 最外层半径, 宽度的一半)，内层按半径比等比，半径越大渗得越远；不透明度=贴边浓度，填 0 可关掉光晕；留空=默认值[]")
            .left().wrap().width(UIUtil.fitW(520.0F));
      }
      var0.row();

      if (varLayerGlow) {
         var0.add("[gray]光晕色 = 每层自己的颜色（逐层自绘，不读 lightColor）：[光] 勾上的层就发这层色的光，不会被叠成白[]")
            .left().wrap().width(UIUtil.fitW(520.0F));
         var0.row();
      } else if (!varHasGlowColor) {
         var0.add("[gray]此类型光晕色固定取 colors 第 1 层（引擎写死），改第 1 层即改光晕色[]")
            .left().wrap().width(UIUtil.fitW(520.0F));
         var0.row();
      }

      Table var8 = new Table();
      final Runnable[] var9 = new Runnable[1];
      var9[0] = () -> {
         var8.clearChildren();
         if (varHasGlowColor) {
            beamColorFieldRow(var8, var2, "lightColor", "光晕颜色", "跟随内芯色", var3, var9);
            var8.row();
         }
         beamColorFieldRow(var8, var2, "hitColor", "命中闪光", "引擎默认", var3, var9);
      };
      var9[0].run();
      var0.add(var8).left();
      var0.row();
   }

   /** 12/3 预览里的渐变位置黄线是否显示（面板开关，不写进数据）。 */
   private static boolean beamGradientLines = true;

   /** 12/3 支持「渐变色（光柱内渐变）」的持续光束类（原版持续激光 + 本 Mod 三个持续类）。 */
   private static boolean isBeamGradientType(String var0) {
      return "ContinuousLaserBulletType".equals(var0)
         || "newtest.GradientLaserBulletType".equals(var0)
         || "newtest.WidthLaserBulletType".equals(var0)
         || "newtest.CoreLaserBulletType".equals(var0);
   }

   /** 读 root.innerGradient 为 [[变色半径, 比例相对位置, 终点色, 加速度], ...]（保持写入顺序，坏项跳过）。 */
   private static List<String[]> beamGradient() {
      ArrayList<String[]> var0 = new ArrayList<>();
      String var1;
      try {
         var1 = root.getString("innerGradient", "");
      } catch (Throwable var2) {
         var1 = "";
      }
      if (var1 == null || var1.trim().isEmpty()) {
         return var0;
      }
      for (String var5 : var1.split(";")) {
         String var6 = var5.trim();
         if (var6.isEmpty()) {
            continue;
         }
         String[] var7 = var6.split(",");
         if (var7.length >= 4) {
            var0.add(new String[]{var7[0].trim(), var7[1].trim(), var7[2].trim(), var7[3].trim()});
         }
      }
      return var0;
   }

   /** 写回 root.innerGradient；空列表 = 删除字段（纯原版光束）。 */
   private static void writeBeamGradient(List<String[]> var0) {
      StringBuilder var1 = new StringBuilder();
      for (String[] var5 : var0) {
         if (var5 == null || var5.length < 4) {
            continue;
         }
         if (var1.length() > 0) {
            var1.append(';');
         }
         var1.append(var5[0]).append(',').append(var5[1]).append(',').append(var5[2]).append(',').append(var5[3]);
      }
      root.remove("innerGradient");
      if (var1.length() > 0) {
         root.addChild("innerGradient", new JsonValue(var1.toString()));
      }
   }

   /** 原版持续激光加了渐变 / 逐层开关就自动换成带这套渲染的类（判伤语义不变，仍走原版持续伤害）。 */
   private static void autoGradientType() {
      try {
         if (!"ContinuousLaserBulletType".equals(root.getString("type", ""))) {
            return;
         }
         // 12/3：逐层光芒/受控开关和 innerGradient 一样只在本类渲染里存在；
         //   数据写了字段却没换类 = 开关在游戏里完全不生效，所以两者都触发换类。
         boolean hasGrad = !root.getString("innerGradient", "").trim().isEmpty();
         boolean hasGlow = !root.getString("colorGlow", "").trim().isEmpty();
         boolean hasCtl = !root.getString("colorGrad", "").trim().isEmpty();
         if (!hasGrad && !hasGlow && !hasCtl) {
            return;
         }
         root.remove("type");
         root.addChild("type", new JsonValue("newtest.GradientLaserBulletType"));
      } catch (Throwable var0) {
      }
   }

   /** 弹药页「渐变色（光柱内渐变）」块：每段一套「比例相对位置 / 变色半径 / 终点色 / 加速度」滑块 + 渐变线显隐 + 增删。 */
   private static void buildBeamGradientBlock(Table var0, String var1, JsonValue var2, Runnable var3) {
      // 12/3 用户要求：块上的长说明全部收进「帮助」（点标题旁 ? 直接打开本页帮助弹窗），
      //   界面只留短标题 + 控件，给下面的「颜色序列」腾出上方空间。
      Table varTitle = new Table();
      varTitle.add("渐变色 (innerGradient):").left();
      B.compactButton(varTitle, "?", () -> showHelp(), 26.0F, 26.0F);
      var0.add(varTitle).left().padTop(6.0F);
      var0.row();

      Table var30 = new Table();
      CheckBox var31 = new CheckBox(" 显示渐变线");
      var31.setChecked(beamGradientLines);
      var31.changed(() -> {
         beamGradientLines = var31.isChecked();
         var3.run();
      });
      var30.add(var31).left();
      var0.add(var30).left();
      var0.row();

      Table var4 = new Table();
      Runnable[] var5 = new Runnable[1];
      var5[0] = () -> {
         var4.clearChildren();
         List<String[]> var6 = beamGradient();

         for (int var7 = 0; var7 < var6.size(); var7++) {
            final int var8 = var7;
            String[] var9 = var6.get(var7);
            Table var10 = new Table();
            var10.add("[lightgray]第 " + (var7 + 1) + " 段[]").left().padRight(6.0F);
            var10.add(colorSwatch(var9[2], () -> pickColor(var15 -> {
               List<String[]> var16 = beamGradient();
               if (var8 < var16.size()) {
                  var16.get(var8)[2] = var15;
                  writeBeamGradient(var16);
                  autoGradientType();
                  var5[0].run();
                  var3.run();
               }
            }, var9[2]))).size(30.0F).padRight(6.0F);
            B.compactButton(var10, "×", () -> {
               List<String[]> var15 = beamGradient();
               if (var8 < var15.size()) {
                  var15.remove(var8);
                  writeBeamGradient(var15);
                  var5[0].run();
                  var3.run();
               }
            }, 34.0F, 24.0F);
            var4.add(var10).left();
            var4.row();

            // 比例相对位置：横截面上从上往下占光束直径的百分比（0=上边缘、50=中轴线、100=下边缘），黄线画在这个高度
            var4.add(gradSliderRow("比例相对位置", var8, 1, 0.0F, 100.0F, 1.0F, var9[1], 50.0F, var3, true)).left();
            var4.row();
            // 变色半径：从渐变线往外多远的范围内变回原层色；占「渐变线到较远那一侧边缘」的百分比
            //   （100 = 铺满整条横截面、0 = 不变色；光带永远只在光束轮廓以内）
            var4.add(gradSliderRow("变色半径", var8, 0, 0.0F, 100.0F, 1.0F, var9[0], 100.0F, var3, true)).left();
            var4.row();
            // 加速度
            var4.add(gradSliderRow("加速度", var8, 3, 0.1F, 5.0F, 0.1F, var9[3], 1.0F, var3, false)).left();
            var4.row();
         }

         B.button(var4, "+ 添加渐变", "Add", () -> {
            List<String[]> var6x = beamGradient();
            if (var6x.size() >= BeamGradient.MAX_STOPS) {
               Vars.ui.showInfoToast("最多 " + BeamGradient.MAX_STOPS + " 段渐变", 2.0F);
               return;
            }
            // 首段与后续段都用默认值：变色半径 100（铺满整条横截面）、比例相对位置 50（中轴）
            var6x.add(new String[]{"100", "50", "ffffff", "1"});
            writeBeamGradient(var6x);
            autoGradientType();
            var5[0].run();
            var3.run();
         }, 130.0F, 30.0F);
         var4.invalidateHierarchy();
      };
      var5[0].run();
      var0.add(var4).left();
      var0.row();
   }

   /** 渐变段的一行滑块：标签 + 滑块 + 当前值；拖动即写回 innerGradient 并刷新预览。 */
   private static Table gradSliderRow(String var0, int var1, int var2, float var3, float var4, float var5,
                                      String var6, float var7, Runnable var8, boolean var9) {
      Table var10 = new Table();
      var10.add(var0).width(100.0F).left();
      Slider var11 = new Slider(var3, var4, var5, false);
      float var12 = Mathf.clamp(gradParse(var6, var7), var3, var4);
      var11.setValue(var12);
      Label var13 = new Label(gradFormat(var12, var9));
      var13.setAlignment(Align.left);
      var11.changed(() -> {
         String var14 = gradFormat(var11.getValue(), var9);
         var13.setText(var14);
         gradSetNumber(var1, var2, var14, var8);
      });
      var10.add(var11).width(260.0F).padRight(6.0F);
      var10.add(var13).width(54.0F).left();
      return var10;
   }

   /** 滑块取值显示：整数项不带小数点，加速度保留 1 位。 */
   private static String gradFormat(float var0, boolean var1) {
      return var1 ? String.valueOf(Math.round(var0)) : String.format(java.util.Locale.ROOT, "%.1f", var0);
   }

   private static float gradParse(String var0, float var1) {
      try {
         return Float.parseFloat(var0 == null ? "" : var0.trim());
      } catch (Throwable var3) {
         return var1;
      }
   }

   /** 渐变段的数字写回：只写数据、不重建行（滑块自身已显示当前值）。 */
   private static void gradSetNumber(int var0, int var1, String var2, Runnable var3) {
      List<String[]> var4 = beamGradient();
      if (var0 >= var4.size()) {
         return;
      }
      var4.get(var0)[var1] = var2;
      writeBeamGradient(var4);
      autoGradientType();
      var3.run();
   }

   /** 弹药页的一行可选颜色字段：有值 → 色块+「选色」+「清空」；无值 → 灰色提示 + 「选色」。 */
   private static void beamColorFieldRow(Table var0, JsonValue var1, String var2, String var3, String var4, Runnable var5, Runnable[] var6) {
      String var7;
      try {
         var7 = var1.getString(var2, "");
      } catch (Throwable var20) {
         var7 = "";
      }

      var0.add(var3 + ":").left().width(90.0F).padRight(6.0F);
      if (var7 == null || var7.isEmpty()) {
         var0.add("[gray]" + var4 + "[]").left().width(90.0F).padRight(6.0F);
      } else {
         Table var8 = new Table();
         setColorBg(var8, var7);
         var0.add(var8).size(28.0F).padRight(6.0F);
         var0.add("[lightgray]" + var7 + "[]").left().width(70.0F).padRight(6.0F);
      }

      B.button(var0, "选色", "Pick", () -> pickColor(var8 -> {
         setField(var1, var2, var8);
         var6[0].run();
         var5.run();
      }), 74.0F, 34.0F);

      if (var7 != null && !var7.isEmpty()) {
         B.button(var0, "清空", "Reset", () -> {
            removeField(var1, var2);
            var6[0].run();
            var5.run();
         }, 74.0F, 34.0F);
      }
   }

   // 12/2：射线类 colors[] 的原版固定层数＝默认数组长度（引擎 draw() 按 colors.length 逐层画），
   // 顺序是「外层光晕 → … → 内芯」，最内层默认 Color.white（白芯），与引擎默认值逐项一致。
   private static String[] defaultBeamColors(String var0) {
      if (var0.equals("ContinuousLaserBulletType") || var0.equals("newtest.GradientLaserBulletType")
         || var0.equals("newtest.WidthLaserBulletType") || var0.equals("newtest.CoreLaserBulletType")) {
         // ContinuousLaserBulletType.java:23 默认 4 层
         return new String[]{"ec745855", "ec7458aa", "ff9c5a", "ffffff"};
      }
      if (var0.equals("ContinuousFlameBulletType") || var0.equals("newtest.CoreFlameBulletType")) {
         // ContinuousFlameBulletType.java:36 默认 5 层（lengthWidthPans 也只有 5 组）
         return new String[]{"eb7abe8c", "e189f5b3", "907ef7cc", "91a4ff", "ffffff"};
      }
      // LaserBulletType.java:25 默认 3 层：lancerLaser(a9d8ff) 透明外层 → lancerLaser → 白芯
      // newtest.LaserHitBoxBulletType / newtest.HealLaserBulletType 都继承 LaserBulletType
      return new String[]{"a9d8ff66", "a9d8ff", "ffffff"};
   }

   /** 当前 colors[] 的已存值；没有该字段或不是数组时返回空表。 */
   private static ArrayList<String> beamColors() {
      ArrayList<String> var0 = new ArrayList<>();
      JsonValue var1 = root.get("colors");
      if (var1 != null && var1.isArray()) {
         for (JsonValue var2 = var1.child; var2 != null; var2 = var2.next) {
            var0.add(var2.asString());
         }
      }

      return var0;
   }

   /** 按原版固定层数补齐 colors[]（缺层用原版默认色），再把第 idx 层写成 hex。 */
   private static void writeBeamColor(String[] var0, int var1, String var2) {
      ArrayList<String> var3 = beamColors();
      // 12/2(4)：只有「本来就没有 colors」时才铺整串引擎默认（否则单独写 1 层会把层次全丢）；
      //   已有 colors 时只补到被点的那一格为止，绝不按默认层数补位 —— 补位就会把默认白芯写进数据。
      int var4 = var3.isEmpty() ? var0.length : Math.max(var3.size(), var1 + 1);

      while (var3.size() < var4) {
         var3.add(var0[Math.min(var3.size(), var0.length - 1)]);
      }

      if (var1 >= 0 && var1 < var3.size()) {
         var3.set(var1, var2);
      }

      writeBeamColors(var3);
   }

   /** 原样写入整串 colors[]（不补层、不删层）；空表则删字段，回落到引擎默认 colors。 */
   private static void writeBeamColors(ArrayList<String> var0) {
      // addChild 只追加不替换同名子节点，先删旧值避免重复字段
      root.remove("colors");

      if (var0.isEmpty()) {
         return;
      }

      JsonValue var1 = new JsonValue(ValueType.array);

      for (String var2 : var0) {
         var1.addChild(new JsonValue(var2));
      }

      root.addChild("colors", var1);
      // 12/4：层数变了就把逐层开关整串对齐（新位补 1 = 默认开），免得残留的 0 顶到新层上
      syncBeamFlags(var0.size());
   }

   /** 12/2：删掉第 idx 层，后面的层前移；12/2(4) 至少保留 1 层（删空会删字段、回落引擎默认含白芯）。 */
   private static void removeBeamColor(int var0) {
      ArrayList<String> var1 = beamColors();

      if (var0 >= 0 && var0 < var1.size() && var1.size() > 1) {
         // 12/4：逐层开关跟着一起删这一位，后面的位前移（否则删层的开关会留在原地串位）
         dropBeamFlagAt(var0);
         var1.remove(var0);
         writeBeamColors(var1);
      }
   }

   /**
    * 12/4 逐层开关（colorGlow/colorGrad）随 colors 层数重写整串：已有位保原值，新位补 1（= 默认开）。
    * 起因：删层时开关串没跟着缩短，残留的 0 会被「+ 加层」顶到新层上，
    *   表现成「新建一层，[光][渐] 两个开关都是关的」。字段本来没写（= 默认全开）时不写盘，保持旧内容干净。
    */
   private static void syncBeamFlags(int var0) {
      syncBeamFlag("colorGlow", var0, -1);
      syncBeamFlag("colorGrad", var0, -1);
   }

   /** 12/4 加层：把新加的第 idx 位强制成 1（该位上可能有上一轮删层残留的 0）。 */
   private static void forceBeamFlagOn(int var0) {
      int var1 = beamColors().size();
      syncBeamFlag("colorGlow", var1, var0);
      syncBeamFlag("colorGrad", var1, var0);
   }

   /** 12/4 删层：按位删掉第 idx 个开关，后面的前移。 */
   private static void dropBeamFlagAt(int var0) {
      for (String var1 : new String[]{"colorGlow", "colorGrad"}) {
         String var2;
         try {
            var2 = root.getString(var1, "");
         } catch (Throwable var3) {
            var2 = "";
         }
         if (var2 == null || var2.trim().isEmpty()) {
            continue;
         }
         String[] var4 = var2.trim().split("[,;\\s]+");
         if (var0 < 0 || var0 >= var4.length) {
            continue;
         }
         StringBuilder var5 = new StringBuilder();
         for (int var6 = 0; var6 < var4.length; var6++) {
            if (var6 == var0) {
               continue;
            }
            if (var5.length() > 0) {
               var5.append(',');
            }
            var5.append(beamFlagToken(var4[var6]) ? '1' : '0');
         }
         root.remove(var1);
         if (var5.length() > 0) {
            root.addChild(var1, new JsonValue(var5.toString()));
         }
      }
   }

   /** 12/4 开关串的一位 → 布尔（空位/缺位 = 开）。 */
   private static boolean beamFlagToken(String var0) {
      String var1 = var0 == null ? "" : var0.trim();
      return var1.isEmpty() || !(var1.equals("0") || var1.equalsIgnoreCase("false"));
   }

   /** 12/4 按目标层数整串重写；var2 >= 0 时把该位强制成开。 */
   private static void syncBeamFlag(String var0, int var1, int var2) {
      String var3;
      try {
         var3 = root.getString(var0, "");
      } catch (Throwable var4) {
         var3 = "";
      }
      if (var3 == null || var3.trim().isEmpty()) {
         return;
      }
      if (var1 <= 0) {
         root.remove(var0);
         return;
      }
      String[] var5 = var3.trim().split("[,;\\s]+");
      StringBuilder var6 = new StringBuilder();
      for (int var7 = 0; var7 < var1; var7++) {
         if (var7 > 0) {
            var6.append(',');
         }
         boolean var8 = var7 == var2 || (var7 >= var5.length ? true : beamFlagToken(var5[var7]));
         var6.append(var8 ? '1' : '0');
      }
      root.remove(var0);
      root.addChild(var0, new JsonValue(var6.toString()));
   }

   /**
    * 12/3 逐层开关（colorGlow = 光芒散布、colorGrad = 受渐变色控制）：读第 idx 位。
    * 字段不存在 / 没写到的位 = 开（与旧内容「原版一条光、全部受控」对齐）。
    */
   private static boolean beamFlag(String var0, int var1) {
      String var2;
      try {
         var2 = root.getString(var0, "");
      } catch (Throwable var3) {
         var2 = "";
      }
      if (var2 == null || var2.trim().isEmpty()) {
         return true;
      }
      String[] var4 = var2.trim().split("[,;\\s]+");
      if (var1 < 0 || var1 >= var4.length) {
         return true;
      }
      String var5 = var4[var1].trim();
      return var5.isEmpty() || !(var5.equals("0") || var5.equalsIgnoreCase("false"));
   }

   /** 逐层开关整串解析成布尔表（缺字段/缺位 = 开）；预览与 UI 共用。 */
   private static boolean[] beamFlagList(String var0, int var1) {
      boolean[] var2 = new boolean[Math.max(1, var1)];
      for (int var3 = 0; var3 < var2.length; var3++) {
         var2[var3] = true;
      }
      String var4;
      try {
         var4 = root.getString(var0, "");
      } catch (Throwable var5) {
         var4 = "";
      }
      if (var4 == null || var4.trim().isEmpty()) {
         return var2;
      }
      String[] var6 = var4.trim().split("[,;\\s]+");
      for (int var7 = 0; var7 < var2.length && var7 < var6.length; var7++) {
         String var8 = var6[var7].trim();
         if (!var8.isEmpty()) {
            var2[var7] = !(var8.equals("0") || var8.equalsIgnoreCase("false"));
         }
      }
      return var2;
   }

   /** 写第 idx 位：按当前层数整串重写（缺省位保持原值），并确保弹药类切到带这套渲染的类。 */
   private static void setBeamFlag(String var0, int var1, boolean var2) {
      ArrayList<String> var3 = beamColors();
      if (var3.isEmpty()) {
         String var4 = "";
         try {
            var4 = root.getString("type", "");
         } catch (Throwable var5) {
         }
         for (String var6 : defaultBeamColors(var4)) {
            var3.add(var6);
         }
         writeBeamColors(var3);
      }
      int var10 = var3.size();
      StringBuilder var11 = new StringBuilder();
      for (int var7 = 0; var7 < var10; var7++) {
         if (var7 > 0) {
            var11.append(',');
         }
         boolean var8 = var7 == var1 ? var2 : beamFlag(var0, var7);
         var11.append(var8 ? '1' : '0');
      }
      root.remove(var0);
      root.addChild(var0, new JsonValue(var11.toString()));
      autoGradientType();
   }

   // 11/5：光束颜色序列(colors[]) 编辑器：逗号分隔的十六进制色（如 ec7458aa,ff9c5a,ffffff），写入 JSON 数组，实时刷新预览。
   private static void renderBeamColorsRow(Table var0, Runnable varRefresh) {
      JsonValue cs = root.get("colors");
      StringBuilder sb = new StringBuilder();
      if (cs != null && cs.isArray()) {
         for (JsonValue c = cs.child; c != null; c = c.next) {
            if (sb.length() > 0) sb.append(",");
            sb.append(c.asString());
         }
      }
      TextField var6 = new TextField(sb.toString());
      var6.setMessageText("如 ec7458aa,ff9c5a,ffffff");
      var6.changed(() -> {
         String txt = var6.getText().trim();
         if (txt.isEmpty()) {
            root.remove("colors");
         } else {
            JsonValue arr = new JsonValue(JsonValue.ValueType.array);
            for (String p : txt.split(",")) {
               String pc = p.trim();
               if (!pc.isEmpty()) arr.addChild(new JsonValue(pc));
            }
            root.remove("colors");   // addChild 只追加不替换同名子节点，先删旧值避免重复字段
            root.addChild("colors", arr);
         }
         if (varRefresh != null) varRefresh.run();
      });
      var0.add(var6).width(360.0F).left().padTop(2.0F);
      var0.row();
   }

   private static void setColorBg(Table var0, String var1) {
      try {
         final Color var2 = Color.valueOf(var1);
         var0.setBackground(new BaseDrawable() {
            @Override
            public void draw(float var1, float var2x, float var3f, float var4f) {
               Draw.color(var2);
               Draw.rect(Core.atlas.white(), var1, var2x, var3f, var4f);
               Draw.reset();
            }
         });
      } catch (Throwable var3f) {
         var0.setBackground(new BaseDrawable() {
            @Override
            public void draw(float var1, float var2f, float var3f, float var4f) {
               Draw.color(Color.gray);
               Draw.rect(Core.atlas.white(), var1, var2f, var3f, var4f);
               Draw.reset();
            }
         });
      }
   }

   private static float getFloatSafe(JsonValue var0, String var1, float var2f) {
      try {
         JsonValue var3f = var0.get(var1);
         if (var3f == null) {
            return var2f;
         } else if (var3f.isNumber()) {
            return var3f.asFloat();
         } else {
            String var4f = var3f.asString();
            return var4f != null && !var4f.trim().isEmpty() ? Float.parseFloat(var4f.trim()) : var2f;
         }
      } catch (Throwable var5) {
         return var2f;
      }
   }

   /**
    * 11/30 用户要求：射线长度 / 弹药宽(形状) 的数值框后面挂一条滑块。
    *   滑块拖动 → 立刻写入 json（与原数值框同一条 setField 路径）+ 刷新预览 + 刷新读数；
    *   数值框改动 → 回写滑块位置（setValue(...,false) 不触发回调，避免来回递归）。
    * 范围：射线长度 8~600（8=1 格），弹药宽 1~80；当前值超出范围时把上限抬到当前值，不吞掉已有数值。
    */
   private static void attachDimSlider(Table row, String field, TextField tf, Runnable refresh, float def) {
      boolean isLen = field.equals("length");
      boolean isSpace = field.equals("pointEffectSpace");
      float cur = getFloatSafe(root, field, def);
      if (!(cur > 0.0F)) cur = def;
      // 菱形间距 4 是 ColoredRailBulletType.pointEffect 的引擎下限（Math.max(4, spacing)）
      float min = isLen ? 8.0F : isSpace ? 4.0F : 1.0F;
      float max = isLen ? Math.max(600.0F, cur) : isSpace ? Math.max(80.0F, cur) : Math.max(80.0F, cur);

      Label read = new Label(String.valueOf(Math.round(cur)));
      read.setColor(Color.lightGray);
      Slider sl = new Slider(min, max, 1.0F, false);
      sl.setValue(cur);

      final boolean[] sync = {false};
      sl.changed(() -> {
         if (sync[0]) return;
         int v = (int)Math.round(sl.getValue());
         read.setText(String.valueOf(v));
         sync[0] = true;
         tf.setText(String.valueOf(v));
         sync[0] = false;
         setField(root, field, String.valueOf(v));
         refresh.run();
      });
      tf.changed(() -> {
         if (sync[0]) return;
         String s = tf.getText().trim();
         if (s.isEmpty() || !s.matches("-?[0-9]*\\.?[0-9]*")) return;
         setField(root, field, s);
         try {
            float v = Float.parseFloat(s);
            read.setText(String.valueOf(Math.round(v)));
            sync[0] = true;
            sl.setValue(v, false);
            sync[0] = false;
         } catch (Throwable ignored) {
         }
         refresh.run();
      });
      row.add(sl).width(210.0F).height(24.0F).padRight(6.0F);
      row.add(read).width(44.0F).left();
   }

   /**
    * 12/4 「渲染强度」的数值框 + 浮点滑块（与 {@link #attachDimSlider} 同一套写法，区别只是保留两位小数）：
    *   拖动 → 立刻写 json + 刷新预览 + 刷新读数；数值框改动 → 回写滑块位置（setValue(...,false) 不触发回调）。
    * 范围 0 ~ 2、步长 0.05：0 = 整根看不见、1 = 原样、2 = 最浓。
    */
   private static void attachFloatSlider(Table row, String field, TextField tf, Runnable refresh, float def,
                                         float min, float max, float step) {
      float cur = getFloatSafe(root, field, def);
      if (cur < min) cur = min;
      if (cur > max) cur = max;
      Label read = new Label(String.format(java.util.Locale.ROOT, "%.2f", cur));
      read.setColor(Color.lightGray);
      Slider sl = new Slider(min, max, step, false);
      sl.setValue(cur);

      final boolean[] sync = {false};
      sl.changed(() -> {
         if (sync[0]) return;
         float v = Mathf.clamp(Math.round(sl.getValue() / step) * step, min, max);
         String txt = String.format(java.util.Locale.ROOT, "%.2f", v);
         read.setText(txt);
         sync[0] = true;
         tf.setText(txt);
         sync[0] = false;
         setFieldNum(root, field, txt);
         refresh.run();
      });
      tf.changed(() -> {
         if (sync[0]) return;
         String s = tf.getText().trim();
         if (s.isEmpty() || !s.matches("-?[0-9]*\\.?[0-9]*")) return;
         setFieldNum(root, field, s);
         try {
            float v = Float.parseFloat(s);
            read.setText(String.format(java.util.Locale.ROOT, "%.2f", v));
            sync[0] = true;
            sl.setValue(Mathf.clamp(v, min, max), false);
            sync[0] = false;
         } catch (Throwable ignored) {
         }
         refresh.run();
      });
      row.add(sl).width(210.0F).height(24.0F).padRight(6.0F);
      row.add(read).width(50.0F).left();
   }

   /**
    * 12/4 用户要求：持续射线末端的尖三角只能看默认比例、调不了顶角（想让它更高更尖）。
    *   这里按「顶角角度」补一条滑块 + 数值框，角度换算后写回真实字段 frontLength。
    *
    * 几何（引擎 ContinuousLaserBulletType 与本品 GradientLaserBulletType 同一套）：
    *   直段 = length − frontLength，末端尖三角：底边 = 本层宽度、尖长 = frontLength × 尖端缩放系数；
    *   最外层（i=0）宽度 = width × strokeFrom、尖长 = frontLength
    *   ⇒ 顶角 = 2·atan((width × strokeFrom ÷ 2) ÷ frontLength)。
    * 所以角度不是新造的字段：滑块换算后写 frontLength（游戏内 draw 直接读它），
    *   面板预览读的也是同一个值 ⇒ 面板调成什么样、进图就是什么样，不会只在本面板生效。
    * 角度越小 ⇒ frontLength 越大 ⇒ 三角越高越尖；角度越大 ⇒ 越扁。
    * 只改形状不改判伤：判伤长度仍按 length 算，尖三角占的正是 length 的最后一段。
    */
   private static void attachTipAngleSlider(Table row, TextField tf, Runnable refresh) {
      float front = getFloatSafe(root, "frontLength", 35.0F);
      if (!(front > 0.01F)) front = 35.0F;

      float cur = tipAngle(front);
      cur = Mathf.clamp(cur, 5.0F, 170.0F);

      Label read = new Label(Math.round(cur) + "°");
      read.setColor(Color.lightGray);
      Slider sl = new Slider(5.0F, 170.0F, 1.0F, false);
      sl.setValue(cur);
      tf.setText(String.valueOf(Math.round(cur)));

      final boolean[] sync = {false};
      sl.changed(() -> {
         if (sync[0]) return;
         int deg = Math.round(Mathf.clamp(sl.getValue(), 5.0F, 170.0F));
         read.setText(deg + "°");
         sync[0] = true;
         tf.setText(String.valueOf(deg));
         sync[0] = false;
         writeTipAngle(deg, tipHalfBase());
         refresh.run();
      });
      tf.changed(() -> {
         if (sync[0]) return;
         String s = tf.getText().trim();
         if (s.isEmpty() || !s.matches("-?[0-9]*\\.?[0-9]*")) return;
         int deg;
         try {
            deg = Math.round(Float.parseFloat(s));
         } catch (Throwable ignored) {
            return;
         }
         deg = Math.round(Mathf.clamp((float)deg, 5.0F, 170.0F));
         read.setText(deg + "°");
         sync[0] = true;
         sl.setValue(deg, false);
         sync[0] = false;
         writeTipAngle(deg, tipHalfBase());
         refresh.run();
      });
      row.add(sl).width(210.0F).height(24.0F).padRight(6.0F);
      row.add(read).width(44.0F).left();
   }

   /** 尖三角底边半宽（世界单位，与引擎同一口径）：最外层宽度 = 弹药宽 × 起始线宽，取一半。 */
   private static float tipHalfBase() {
      float wid = getFloatSafe(root, "width", 9.0F);
      if (!(wid > 0.0F)) wid = 9.0F;
      float strokeFrom = getFloatSafe(root, "strokeFrom", 2.0F);
      if (!(strokeFrom > 0.0F)) strokeFrom = 2.0F;
      return wid * strokeFrom * 0.5F;
   }

   /** 当前字段下的顶角（度）= 2·atan(底边半宽 ÷ frontLength)，与预览/游戏内那张尖三角同一几何。 */
   private static float tipAngle(float front) {
      if (!(front > 0.01F)) front = 35.0F;
      return (float)Math.toDegrees(2.0 * Math.atan(tipHalfBase() / front));
   }

   /** 顶角角度 → 引擎字段 frontLength 写进 json（公式见 attachTipAngleSlider；保留 1 位小数，极小角度不会除出 0）。 */
   private static void writeTipAngle(int deg, float halfBase) {
      double halfRad = Math.toRadians((double)deg) * 0.5;
      double len = (double)halfBase / Math.tan(halfRad);
      if (!(len > 0.1)) len = 0.1;
      if (len > 4000.0) len = 4000.0;
      setFieldNum(root, "frontLength", String.valueOf(Math.round(len * 10.0) / 10.0));
   }


   /**
    * 程序绘制类弹药（射线/液体/火焰/闪电/产兵…）没有贴图：图标按弹药种类默认生成。
    * 返回 json 的 type；不是弹药 / 是有真实贴图的弹丸类 / 读不到 type 时返回 null（沿用旧图标逻辑）。
    */
   private static String ammoKindIconType() {
      if (folderName == null || !folderName.contains("弹药") || root == null) {
         return null;
      }
      String var0 = root.getString("type", "");
      if (var0.isEmpty() || isBallBulletType(var0)) {
         return null;
      }
      return var0;
   }

   /** 解析颜色字符串为 arc Color；空或非法时回退到 rgba8888 默认（def 为 AARRGGBB 顺序的整数）。 */   private static Color safeCol(String s, int def) {
      if (s != null && !s.trim().isEmpty()) {
         try {
            return Color.valueOf(s.trim());
         } catch (Throwable ignored) {
         }
      }
      return new Color((((def >>> 24) & 0xff) / 255.0F), (((def >>> 16) & 0xff) / 255.0F),
         (((def >>> 8) & 0xff) / 255.0F), ((def & 0xff) / 255.0F));
   }

   /** 波浪折线（射线类 / Rail 家族）预览：只画进图真正看得见的东西 —— 沿射线周期排布的「双层菱形光迹」。
    *
    *  引擎实证：
    *   · RailBulletType.init()（RailBulletType.java:58-78）本体**不画任何线**，只在
    *     b.x + nor*i（i = 0, pointEffectSpace, 2*pointEffectSpace … ≤ length）处 pointEffect.at(...)；
    *   · BulletType.draw() 只画 trail / parts，本类 trailLength=0、无 parts；drawLight 也被
    *     newtest.ColoredRailBulletType 覆写成空 ⇒ 游玩画面 = 一串菱形，没有光柱、没有白芯。
    *   · 菱形几何 = ColoredRailBulletType 的 Effect(30f, 200f)：尺寸与透明度都乘 fout()，
    *     外层 len=0.42*spacing / w=0.34*spacing（alpha 0.45*f），内层 0.24 / 0.16（alpha f）。
    *
    *  比例照游玩：1 世界单位 = 4px（1 格 = 8 单位 ≈ 32px），不把 length 压进画布；
    *  射线超出画布/屏幕属预期，用户明确接受，不做裁剪。动效关 = fout=1 的静止帧（进图瞬间的样子），
    *  开 = 照 Effect 的 30 帧（约 500ms）由 1 缩到 0。
    */
   private static void drawRailPreview(float var1x, float var2x, float var3x, float var4x, float var6x, float var7, Color var5x) {
      try {
         float lengthW = getFloatSafe(root, "length", 200.0F);
         if (lengthW <= 0.0F) lengthW = 200.0F;
         float spacingW = getFloatSafe(root, "pointEffectSpace", 20.0F);
         if (spacingW <= 0.0F) spacingW = 20.0F;
         // 位置间距用原值（RailBulletType.init 的循环不夹），菱形大小用 Effect 里夹过的 max(4,spacing)
         float sizeW = Math.max(4.0F, spacingW);
         float scale = 4.0F;
         float x0 = var1x + var3x * 0.10F;                // 枪口 = 画布左起 10%
         float phase = railPreviewAnim() ? (System.currentTimeMillis() % 500L) / 500.0F : 0.0F;
         float f = 1.0F - phase;
         float gap = spacingW * scale;
         float len = sizeW * 0.42F * f * scale;
         float wd = sizeW * 0.34F * f * scale;
         float len2 = sizeW * 0.24F * f * scale;
         float wd2 = sizeW * 0.16F * f * scale;
         int count = (int) (lengthW / spacingW) + 1;       // 与引擎循环 i <= length 同口径（含枪口那一点）
         if (count > 512) count = 512;
         for (int i = 0; i < count; i++) {
            float px = x0 + gap * i;
            // 外层大菱形（半透明底）
            Draw.color(var5x, 0.45F * f);
            Fill.tri(px, var7 - wd / 2.0F, px + len, var7, px, var7 + wd / 2.0F);
            Fill.tri(px, var7 + wd / 2.0F, px - len, var7, px, var7 - wd / 2.0F);
            // 内层亮色小菱形
            Draw.color(var5x, f);
            Fill.tri(px, var7 - wd2 / 2.0F, px + len2, var7, px, var7 + wd2 / 2.0F);
            Fill.tri(px, var7 + wd2 / 2.0F, px - len2, var7, px, var7 - wd2 / 2.0F);
         }
         Draw.reset();
      } catch (Throwable ignored) {
      }
   }

   private static void applyPreviewBg(Table var0, final String var1) {
      float var2 = getFloatSafe(root, "width", 0.0F);
      float var3 = getFloatSafe(root, "height", 0.0F);
      float var4 = getFloatSafe(root, "length", 0.0F);
      final float var5 = getFloatSafe(root, "radius", 0.0F);
      final float var6 = getFloatSafe(root, "orbSize", 0.0F);
      String var7 = root.getString("frontColor", "");
      String var8 = root.getString("color", "");
      String var9 = root.getString("fromColor", "");
      String var10 = root.getString("colorFrom", "");
      final JsonValue var11 = root.get("colors");
      if (var2 <= 0.0F) {
         var2 = 28.0F;
      }

      if (var3 <= 0.0F) {
         var3 = 28.0F;
      }

      if (var4 <= 0.0F) {
         var4 = 60.0F;
      }

      final float var2f = var2;
      final float var3f = var3;
      final float var4f = var4;

      final String var12;
      if (var11 != null && var11.isArray() && var11.child != null) {
         var12 = var11.child.asString();
      } else if (!var7.isEmpty()) {
         var12 = var7;
      } else if (!var8.isEmpty()) {
         var12 = var8;
      } else if (!var9.isEmpty()) {
         var12 = var9;
      } else if (!var10.isEmpty()) {
         var12 = var10;
      } else if (var1.equals("LightningBulletType")) {
         var12 = "cceeff";
      } else if (isFlameType(var1) || isFlameRayType(var1) || var1.contains("Flame")) {
         // 火焰射线：预览底色跟随用户设的粒子起始色；未设置时回退原版 lightFlame 黄
         String flameC = root.getString("flameColorFrom", "");
         var12 = flameC.isEmpty() ? "ffdd55" : flameC;
      } else if (isRailType(var1)) {
         // 瞬时光束：菱形光迹由 pointEffect 按 trailColor 上色，优先用用户设的值（默认 e58956 橙）
         String varTrail = root.getString("trailColor", "");
         var12 = varTrail.isEmpty() ? "e58956" : varTrail;
      } else if (var1.contains("Laser")) {
         // 激光/持续激光：colors[] 首色（默认 lancerLaser=a9d8ff 青 / 持续激光 ff9c5a 橙）
         var12 = (var1.equals("ContinuousLaserBulletType") || var1.equals("newtest.GradientLaserBulletType")
            || var1.equals("newtest.WidthLaserBulletType") || var1.equals("newtest.CoreLaserBulletType")) ? "ff9c5a" : "a9d8ff";
      } else if (!var1.equals("LiquidBulletType") && !var1.equals("SpaceLiquidBulletType")) {
         var12 = "ff4444";
      } else {
         var12 = "3da6ff";
      }

      final String var18 = root.getString("toColor", "");
      var0.setBackground(
         new BaseDrawable() {
            @Override
            public void draw(float var1x, float var2x, float var3x, float var4x) {
               Draw.color(0.0F, 0.0F, 0.0F, 0.3F);
               Draw.rect(Core.atlas.white(), var1x + var3x / 2.0F, var2x + var4x / 2.0F, var3x, var4x);

               Color var5x;
               try {
                  var5x = Color.valueOf(var12);
               } catch (Throwable var38) {
                  var5x = Color.white;
               }

               float var6x = var1x + var3x / 2.0F;
               float var7 = var2x + var4x / 2.0F;
               if (isRailType(var1)) {
                  // 波浪折线（厄兆）：静态预览=游玩那一帧（只有双层菱形串，本体不画线）；动效由上方开关控制，默认关
                  drawRailPreview(var1x, var2x, var3x, var4x, var6x, var7, var5x);
                  Draw.reset();
                  return;
               }
               if (var1.equals("LaserBoltBulletType")) {
                  float var8 = Math.min(Math.max(var4f > 0.0F ? var4f * 0.12F : var3x * 0.3F, 10.0F), var3x * 0.5F);
                  float var9 = Math.min(Math.max(Math.max(var2f, 2.0F), 4.0F), var4x * 0.12F);
                  float var10 = var1x + var3x * 0.4F;
                  float var11x = var2x + var4x / 2.0F;
                  Draw.color(var5x, 0.4F);
                  Draw.rect(Core.atlas.white(), var10, var11x, var8, var9 * 1.5F);
                  Draw.color(var5x);
                  Draw.rect(Core.atlas.white(), var10, var11x, var8, var9 * 0.85F);
                  Draw.color(1.0F, 1.0F, 1.0F, 0.9F);
                  Draw.rect(Core.atlas.white(), var10, var11x, var8, var9 * 0.3F);
                  float var12x = Math.min(Math.abs(ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "weaveMag", 0.0F)) * 6.0F, var4x * 0.35F);
                  if (var12x > 0.5F) {
                     Draw.color(1.0F, 1.0F, 1.0F, 0.35F);
                     byte var13 = 9;

                     for (int var14 = 0; var14 <= var13; var14++) {
                        float var15 = var10 - var8 * 0.5F + var8 * (float)var14 / (float)var13;
                        float var16 = (float)var14 / (float)var13;
                        float var17 = var11x + (float)Math.sin((double)var16 * Math.PI * 2.0) * var12x;
                        Draw.rect(Core.atlas.white(), var15, var17, 2.5F, 2.5F);
                     }
                  }

                  float var56 = Math.max(var9 * 1.8F, 3.0F);
                  Draw.color(1.0F, 1.0F, 1.0F, 0.5F);
                  Draw.rect(Core.atlas.white(), var10, var11x - var56 / 2.0F, var8, 1.1F);
                  Draw.rect(Core.atlas.white(), var10, var11x + var56 / 2.0F, var8, 1.1F);
                  Draw.rect(Core.atlas.white(), var10 - var8 / 2.0F, var11x, 1.1F, var56);
                  Draw.rect(Core.atlas.white(), var10 + var8 / 2.0F, var11x, 1.1F, var56);
                  float var60 = Math.min(Math.max(ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "hitSize", 4.0F), 2.0F), var4x * 0.18F);
                  Draw.color(1.0F, 1.0F, 1.0F, 0.9F);
                  Fill.circle(var10, var11x, var60);
                  Draw.color(0.0F, 0.0F, 0.0F, 0.55F);
                  Draw.rect(Core.atlas.white(), var10, var11x, var60 * 0.45F, var60 * 0.45F);
               } else if (!var1.contains("Laser")
                  // 只排除「持续火焰」；原版 FireBulletType 与火焰射线 FlameRayBulletType 都走下面的火焰绘制
                  && !var1.equals("ContinuousFlameBulletType")
                  && !var1.equals("newtest.CoreFlameBulletType")
                  && !var1.equals("ShrapnelBulletType")
                  && !var1.equals("newtest.CoreShrapnelBulletType")
                  && !var1.equals("SapBulletType")
                  && !var1.equals("newtest.CoreSapBulletType")
                  && !isRailType(var1)
                  && !var1.equals("ContinuousBulletType")) {
                  if (isFlameRayType(var1)) {
                     // 火焰射线 = 「空」子弹射线（本体不绘制）+ 沿射线铺开的一簇小圆粒子。
                     // 与 newtest.FlameRayBulletType.shootEffect 同源（Fx.shootSmallFlame 结构）：
                     //   Angles.randLenVectors(e.id, flameParticles, spread, rotation, 10°, ...)
                     //   spread = FlameRayBulletType.flameSpreadLength(length, e.finpow())
                     // 所以 length 既决定判伤距离，也决定可见火焰长度；这里按固定「相机视野」
                     // (VIEW_WORLD 世界单位) 等比绘制，超出视野的粒子裁掉并在右边缘画箭头。
                     Color cFrom = safeCol(root.getString("flameColorFrom", ""), 0xffdd55ff);
                     Color cMid = safeCol(root.getString("flameColorMid", ""), 0xdb401cff);
                     Color cTo = safeCol(root.getString("flameColorTo", ""), 0xb4b4b4ff);
                     float lengthW = getFloatSafe(root, "length", 60.0F);
                     if (lengthW <= 0.0F) lengthW = 60.0F;
                     // 预览显示火焰完全展开的一帧（finpow=1）→ 铺开距离就是 length
                     float reachW = FlameRayBulletType.flameSpreadLength(lengthW, 1.0F);
                     float muzzleX = var1x + var3x * 0.10F;
                     float xMax = var1x + var3x * 0.90F;
                     float viewWorld = 240.0F;
                     float pxPerWorld = (xMax - muzzleX) / viewWorld;
                     int n = Math.max(1, Math.min(256, (int) getFloatSafe(root, "flameParticles", 12.0F)));
                     for (int i = 0; i < n; i++) {
                        // 确定性伪随机，复刻 randLenVectors：距离 0..reachW、角度 ±10°
                        float rd = ((i * 73 + 19) % 101) / 100.0F;
                        float ra = ((i * 29 + 7) % 41) / 41.0F - 0.5F;
                        float world = rd * reachW;
                        float px = muzzleX + world * pxPerWorld;
                        if (px > xMax) continue; // 超出预览视野，游玩中仍会显示
                        // tan(10°)=0.17633；按画布高度夹取，避免宽扁预览时粒子画出边界
                        float offY = ra * 2.0F * world * 0.17633F * pxPerWorld;
                        float py = var7 + Math.max(-var4x * 0.42F, Math.min(var4x * 0.42F, offY));
                        float pr = Math.max(1.3F, (0.65F + 1.5F * (1.0F - rd)) * pxPerWorld);
                        Color c = rd < 0.45F ? cFrom : (rd < 0.8F ? cMid : cTo);
                        Draw.color(c, 0.95F - 0.5F * rd);
                        Fill.circle(px, py, pr);
                     }
                     Draw.color(cFrom, 0.95F);
                     Fill.circle(muzzleX, var7, Math.max(2.2F, 2.15F * pxPerWorld));
                     if (reachW > viewWorld) {
                        // 射程比预览视野更长：箭头表示火焰继续向右延伸，避免看起来仍是固定长度
                        Draw.color(cTo, 0.85F);
                        Fill.tri(xMax - 14.0F, var7 + 9.0F, xMax, var7, xMax - 14.0F, var7 - 9.0F);
                     }
                  } else if (isFlameType(var1)) {
                     // 原版 FireBulletType.draw(): Draw.color(colorFrom, colorMid, colorTo, b.fin());
                     // Fill.circle(b.x, b.y, radius * b.fout()) —— 就是一个三色渐变的实心圆。
                     Color cFrom = safeCol(root.getString("colorFrom", ""), 0xffdd55ff);
                     Color cMid = safeCol(root.getString("colorMid", ""), 0xdb401cff);
                     Color cTo = safeCol(root.getString("colorTo", ""), 0xb4b4b4ff);
                     float rc = Math.min(var4x * 0.34F, 50.0F);
                     Draw.color(cFrom); Fill.circle(var6x, var7, rc);
                     Draw.color(cMid, 0.85F); Fill.circle(var6x, var7, rc * 0.66F);
                     Draw.color(cTo, 0.6F); Fill.circle(var6x, var7, rc * 0.33F);
                  } else if (var1.equals("EmpBulletType")) {
                     float var41 = Math.min(var5 > 0.0F ? var5 : 30.0F, var4x * 0.45F);
                     Draw.color(var5x, 0.15F);
                     Draw.rect(Core.atlas.white(), var6x - var41, var7 - var41, var41 * 2.0F, var41 * 2.0F);
                     Draw.color(var5x, 0.35F);
                     Draw.rect(Core.atlas.white(), var6x - var41 * 0.6F, var7 - var41 * 0.6F, var41 * 1.2F, var41 * 1.2F);
                     Draw.color(var5x, 0.6F);
                     Draw.rect(Core.atlas.white(), var6x - var41 * 0.3F, var7 - var41 * 0.3F, var41 * 0.6F, var41 * 0.6F);
                  } else if (!var1.equals("LiquidBulletType") && !var1.equals("SpaceLiquidBulletType")) {
                     if (var1.equals("LightningBulletType")) {
                        float var43 = var1x + var3x * 0.12F;
                        float var46 = var3x * 0.76F / 28.0F;
                        float var49 = var4x * 0.17F;

                        for (int var51 = 0; var51 < 2; var51++) {
                           Lines.stroke(var51 == 0 ? 3.2F : 1.6F);
                           Draw.color(var51 == 0 ? var5x : Color.white, var51 == 0 ? 0.45F : 0.95F);
                           float var54 = var43;
                           float var58 = var7;
                           float var62 = var43;
                           float var65 = var7;
                           boolean var68 = true;

                           for (int var70 = 0; var70 < 28; var70++) {
                              var62 += var46;
                              var65 += var68 ? -var49 : var49;
                              Lines.line(var54, var58, var62, var65);
                              var54 = var62;
                              var58 = var65;
                              var68 = !var68;
                           }
                        }

                        float var52 = var43 + var46 * 9.0F;
                        float var55 = var7 - var49 * 0.5F;
                        Lines.stroke(2.0F);
                        Draw.color(var5x, 0.6F);
                        Lines.line(var52, var55, var52 + var46 * 3.0F, var55 - var49 * 1.2F);
                        Lines.line(var52 + var46 * 3.0F, var55 - var49 * 1.2F, var52 + var46 * 5.0F, var55 - var49 * 0.6F);
                        float var59 = var43 + var46 * 20.0F;
                        float var63 = var7 + var49 * 0.5F;
                        Lines.stroke(2.0F);
                        Draw.color(var5x, 0.6F);
                        Lines.line(var59, var63, var59 + var46 * 3.0F, var63 + var49 * 1.2F);
                        Lines.line(var59 + var46 * 3.0F, var63 + var49 * 1.2F, var59 + var46 * 5.0F, var63 + var49 * 0.6F);
                     } else {
                        float var44 = Math.min(var2f, var3x * 0.3F);
                        float var47 = Math.min(var3f, var4x * 0.6F);
                        Draw.color(var5x, 0.3F);
                        Draw.rect(Core.atlas.white(), var6x - var44 * 0.7F, var7 - var47 * 0.7F, var44 * 1.4F, var47 * 1.4F);
                        Draw.color(var5x);
                        Draw.rect(Core.atlas.white(), var6x - var44 / 2.0F, var7 - var47 / 2.0F, var44, var47);
                        Draw.color(1.0F, 1.0F, 1.0F, 0.6F);
                        Draw.rect(Core.atlas.white(), var6x - var44 * 0.3F, var7 - var47 * 0.3F, var44 * 0.6F, var47 * 0.6F);
                     }
                  } else {
                     float var42 = Math.min(var6 > 0.0F ? var6 : 15.0F, var4x * 0.3F);
                     Draw.color(var5x, 0.5F);
                     Fill.circle(var6x, var7, var42 * 1.3F);
                     Draw.color(var5x);
                     Fill.circle(var6x, var7, var42);
                     Draw.color(1.0F, 1.0F, 1.0F, 0.5F);
                     Fill.circle(var6x, var7, var42 * 0.45F);
                  }
               } else if (isBeamGradientType(var1)) {
                  // 12/3 持续光束：复刻原版 ContinuousLaserBulletType.draw 的分层宽度（strokeFrom→strokeTo），
                  // 不再是旧预览那套 lengthFalloff 几何；叠光柱内渐变 + 每个色标的黄色位置竖线。
                  drawContinuousBeamPreview(var1x, var2x, var3x, var4x, var6x, var7, var5x);
               } else if (isShotLaserType(var1)) {
                  // 12/3(25) 用户指出：射线预览此前只改了大小，形态仍与进图完全不符。射线族整段走独立复刻。
                  // 12/4 勾了「是否应用柔光」= 进图交给持续射线那套渲染器，预览必须同一套几何，
                  //   所以这里直接走持续光束预览（两者读同一批字段，见 CoreLaserShotBulletType.drawSoftGlow）。
                  if (isSoftGlowType(var1) && softGlowOn()) {
                     drawContinuousBeamPreview(var1x, var2x, var3x, var4x, var6x, var7, var5x);
                     // 12/4(3) 柔光渲染器不画射线的「枪口圆 + 上下叉刺」，预览要补上（游玩侧同款见 drawMuzzleCap）
                     drawShotMuzzleCap(var1x, var2x, var3x, var4x, var1);
                  } else {
                     drawLaserShotPreview(var1x, var2x, var3x, var4x, var1);
                  }
               } else {
                  // 12/3(24) 其余按种类绘制的弹药（破片/吸取等）仍按同一把尺（4px/世界单位）换算，不压进画布。
                  float var39 = var4f * 4.0F;
                  float var45 = var2f * 4.0F;
                  float var48 = var1x + var3x * 0.15F;
                  float var50 = var48 + var39 / 2.0F;
                  float var53 = var2x + var4x / 2.0F;
                  float var57 = var48 + var39;
                  float var61 = ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "lengthFalloff", 0.0F);
                  if (var61 <= 0.0F || var61 > 1.0F) {
                     var61 = 0.5F;
                  }

                  ArrayList var64 = new ArrayList();
                  if (var11 != null && var11.isArray()) {
                     for (JsonValue var66 = var11.child; var66 != null; var66 = var66.next) {
                        var64.add(var66.asString());
                     }
                  }

                  int var67 = Math.max(var64.size(), 1);
                  float var69 = ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "sideLength", 29.0F);
                  float var18x = ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "sideWidth", 0.7F);
                  float var19 = ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "sideAngle", 90.0F);
                  // 引擎 Drawf.tri 的叉刺：长度 = sideLength × compound（世界单位→px），根部宽 = sideWidth × 本层线宽
                  float var20 = var69 > 0.0F ? var69 * 4.0F : 0.0F;
                  float var22 = (var19 > 0.0F ? var19 : 90.0F) * (float) (Math.PI / 180.0);
                  float var23 = (float)Math.cos((double)var22);
                  float var24 = (float)Math.sin((double)var22);

                  for (int var25 = 0; var25 < var67; var25++) {
                     // 引擎 draw 是「先 cwidth *= lengthFalloff 再 Lines.stroke」⇒ 第 i 层线宽 = width × falloff^(i+1)
                     float var26 = var45 * (float)Math.pow((double)var61, (double)var25 + 1.0);
                     if (var26 < 0.6F) {
                        break;
                     }

                     float var27 = var25 == 0 ? 0.4F : (var25 == var67 - 1 ? 1.0F : 0.85F);
                     Color var28 = var5x;
                     if (var25 < var64.size()) {
                        try {
                           var28 = Color.valueOf((String)var64.get(var25));
                        } catch (Throwable var37) {
                        }
                     }

                     Draw.color(var28, var27);
                     Draw.rect(Core.atlas.white(), var50, var53, var39, var26);
                     float var29 = var26 * 2.0F + var45 / 2.0F;   // 引擎尖端长度：cwidth×2 + width/2
                     Fill.tri(var57, var53 - var26 / 2.0F, var57, var53 + var26 / 2.0F, var57 + var29, var53);
                     Fill.circle(var48, var53, var26);            // 引擎枪口圆半径 = 本层线宽
                     if (var20 > 0.0F && var18x > 0.0F) {
                        float var30 = var20 * (float)Math.pow((double)var61, (double)var25);   // sideLength × compound
                        float var31 = var18x * var26;                                          // sideWidth × 本层线宽
                        float var32 = var48 + var23 * var30;
                        float var33 = var53 - var24 * var30;
                        float var34 = var48 + var23 * var30;
                        float var35 = var53 + var24 * var30;
                        Fill.tri(
                           var48 - var24 * var31 / 2.0F, var53 - var23 * var31 / 2.0F, var48 + var24 * var31 / 2.0F, var53 + var23 * var31 / 2.0F, var32, var33
                        );
                        Fill.tri(
                           var48 - var24 * var31 / 2.0F, var53 - var23 * var31 / 2.0F, var48 + var24 * var31 / 2.0F, var53 + var23 * var31 / 2.0F, var34, var35
                        );
                     }
                  }

                  if (!var18.isEmpty()) {
                     try {
                        Color var71 = Color.valueOf(var18);
                        Draw.color(var71, 0.85F);
                        Draw.rect(Core.atlas.white(), var48 + var39 - var45 * 0.35F, var53, var45 * 0.7F, var45 * 0.7F);
                     } catch (Throwable var36) {
                     }
                  }

                  float var72 = ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "hitBoxX", 0.0F);
                  float var73 = ContentPreviewUI.getFloatSafe(ContentPreviewUI.root, "hitBoxY", 0.0F);
                  float var74 = var4f > 0.0F ? var39 / var4f : 1.0F;
                  float var75 = var45 / 6.0F;
                  float var76 = var72 > 0.0F ? Math.min(var72 * var74, var3x * 0.95F) : var39;
                  float var77 = var73 > 0.0F ? Math.min(var73 * var75, var4x * 0.3F) : var45;
                  if (!(var72 > 0.0F) && !(var73 > 0.0F)) {
                     Draw.color(1.0F, 1.0F, 1.0F, 0.55F);
                     Draw.rect(Core.atlas.white(), var50, var53 - var45 / 2.0F, var39, 1.1F);
                     Draw.rect(Core.atlas.white(), var50, var53 + var45 / 2.0F, var39, 1.1F);
                     Draw.rect(Core.atlas.white(), var48, var53, 1.1F, var45);
                     Draw.rect(Core.atlas.white(), var48 + var39, var53, 1.1F, var45);
                  } else {
                     Draw.color(1.0F, 1.0F, 1.0F, 0.3F);
                     float var78 = 8.0F;

                     for (int var79 = 0; (float)var79 < var78; var79++) {
                        float var80 = var48 + var39 * (float)var79 / var78;
                        float var81 = var48 + var39 * ((float)var79 + 0.6F) / var78;
                        Draw.rect(Core.atlas.white(), (var80 + var81) / 2.0F, var53 - var45 / 2.0F, var81 - var80, 1.0F);
                        Draw.rect(Core.atlas.white(), (var80 + var81) / 2.0F, var53 + var45 / 2.0F, var81 - var80, 1.0F);
                     }

                     Draw.rect(Core.atlas.white(), var48, var53, 1.0F, var45);
                     Draw.rect(Core.atlas.white(), var48 + var39, var53, 1.0F, var45);
                     Draw.color(1.0F, 1.0F, 0.5F, 1.0F);
                     Draw.rect(Core.atlas.white(), var48 + var76 / 2.0F, var53 - var77 / 2.0F, var76, 1.3F);
                     Draw.rect(Core.atlas.white(), var48 + var76 / 2.0F, var53 + var77 / 2.0F, var76, 1.3F);
                     Draw.rect(Core.atlas.white(), var48, var53, 1.3F, var77);
                     Draw.rect(Core.atlas.white(), var48 + var76, var53, 1.3F, var77);
                  }
               }

               Draw.reset();
            }
         }
      );
   }

   /** 进图执行 newtest.CoreLaserShotBulletType.draw 的射线族（原版 LaserBulletType 打包时会被 BeamTypeFix 迁到它）。 */
   private static boolean isShotLaserType(String var0) {
      return "LaserBulletType".equals(var0) || "newtest.CoreLaserShotBulletType".equals(var0)
         || "newtest.LaserHitBoxBulletType".equals(var0) || "newtest.HealLaserBulletType".equals(var0);
   }

   /**
    * 12/3(25) 用户指出「射线预览只改了大小，形态与进图完全不符」。本方法整段复刻进图真正执行的
    * newtest.CoreLaserShotBulletType.draw()，世界单位→px 固定 4（1 格 = 8 单位 ≈ 32px，默认缩放）：
    *   ① BeamGlow 光晕：层数 glowLayers，外沿 = width×lengthFalloff + lightStroke×2×(i+1)/glowLayers，
    *      alpha = lightOpacity × 光晕色.a × (1−v)²，越外越淡；光晕色缺省取 colors[] 最后一层（同 CoreLaserShot）；
    *   ② 逐层光束：线宽 = width×lengthFalloff^(i+1)（引擎是 cwidth 先乘 falloff 再 stroke），
    *      颜色直接用本层自己的 alpha（原版首层 a9d8ff66 本身就是 0.4；旧预览另乘 0.4/0.85/1 是错的）；
    *   ③ 每层补：末端尖三角（高 cwidth×2 + width/2、宽 cwidth）、枪口圆（半径 cwidth）、
    *      两侧叉刺（宽 sideWidth×cwidth、长 sideLength×lengthFalloff^i）；
    *   ④ 碰撞箱：引擎 expand=3 ⇒ 高 12 世界单位（LaserHitBox 的 hitBoxY 是半高 ⇒ 高 = hitBoxY×2）。
    * 字段缺省全按引擎默认：length 160 / width 15 / lengthFalloff 0.5 / sideLength 29 / sideWidth 0.7 /
    *   sideAngle 90 / glow true / glowLayers 8 / lightStroke 30 / lightOpacity 0.3。
    * 超出画布/屏幕属预期，不裁剪。
    */
   private static void drawLaserShotPreview(float px, float py, float pw, float ph, String type) {
      final float S = 4.0F;
      float lenW = getFloatSafe(root, "length", 0.0F);
      if (!(lenW > 0.0F)) lenW = 160.0F;
      float widW = getFloatSafe(root, "width", 0.0F);
      if (!(widW > 0.0F)) widW = 15.0F;
      float falloff = getFloatSafe(root, "lengthFalloff", 0.0F);
      if (!(falloff > 0.0F) || falloff > 1.0F) falloff = 0.5F;
      float sideLenW = getFloatSafe(root, "sideLength", 29.0F);
      float sideWidW = getFloatSafe(root, "sideWidth", 0.7F);
      float sideAngW = getFloatSafe(root, "sideAngle", 90.0F);
      if (!(sideAngW > 0.0F)) sideAngW = 90.0F;

      float hitX = getFloatSafe(root, "hitBoxX", 0.0F);
      float hitY = getFloatSafe(root, "hitBoxY", 0.0F);
      if ("newtest.LaserHitBoxBulletType".equals(type) && hitX > 0.0F && hitX < lenW) lenW = hitX;

      ArrayList<String> cols = beamColors();
      if (cols.isEmpty()) {
         for (String c : defaultBeamColors(type)) cols.add(c);
      }
      int layers = cols.size();

      float x0 = px + pw * 0.15F;
      float cy = py + ph / 2.0F;
      float lenPx = lenW * S;
      float widPx = widW * S;

      Color glowCol = null;
      String lc = root.getString("lightColor", "");
      if (lc != null && !lc.trim().isEmpty()) {
         try {
            glowCol = Color.valueOf(lc.trim());
         } catch (Throwable ignored) {
         }
      }
      if (glowCol == null && layers > 0) glowCol = safeCol(cols.get(layers - 1), 0xffffffff);
      if (glowCol == null) glowCol = Color.white;

      // ① 光晕（与 BeamGlow.draw 同式：从最外一圈往里画，越靠外越宽越淡）
      if (root.getBoolean("glow", true) && layers > 0) {
         int gLayers = Math.round(getFloatSafe(root, "glowLayers", 8.0F));
         if (gLayers < 1) gLayers = 1;
         if (gLayers > 64) gLayers = 64;
         float gExtra = getFloatSafe(root, "lightStroke", 30.0F) * S;
         float gOpacity = getFloatSafe(root, "lightOpacity", 0.3F);
         float gOuter = widPx * falloff;
         float gTip = gOuter * 2.0F + widPx / 2.0F;   // 与最外层尖端同长（cwidth×2 + width/2）
         for (int i = gLayers - 1; i >= 0; i--) {
            float v = (float)(i + 1) / (float)gLayers;
            float a = gOpacity * glowCol.a * (1.0F - v) * (1.0F - v);
            if (a <= 0.002F) continue;
            float hw = (gOuter + gExtra * 2.0F * v) * 0.5F;
            Draw.color(glowCol.r, glowCol.g, glowCol.b, a);
            Draw.rect(Core.atlas.white(), x0 + lenPx / 2.0F, cy, lenPx, hw * 2.0F);
            // 12/3(26) 用户指出「尖端没有外延三角形光」：光晕不能在本体末端切一刀方边，
            //   要顺着尖端收成三角（同持续光束那条规则），各层光晕汇到本体尖端同一点 ⇒ 尖端外延出三角形光。
            Fill.tri(x0 + lenPx, cy - hw, x0 + lenPx, cy + hw, x0 + lenPx + gTip, cy);
         }
      }

      // ② 逐层本体 + ③ 尖端/枪口圆/叉刺
      float angRad = sideAngW * (float)(Math.PI / 180.0);
      float ca = (float)Math.cos((double)angRad);
      float sa = (float)Math.sin((double)angRad);
      for (int i = 0; i < layers; i++) {
         float cw = widPx * (float)Math.pow((double)falloff, (double)i + 1.0);
         if (cw < 0.25F) break;
         Draw.color(safeCol(cols.get(i), 0xffffffff));

         Draw.rect(Core.atlas.white(), x0 + lenPx / 2.0F, cy, lenPx, cw);

         float tip = cw * 2.0F + widPx / 2.0F;
         Fill.tri(x0 + lenPx, cy - cw / 2.0F, x0 + lenPx, cy + cw / 2.0F, x0 + lenPx + tip, cy);

         Fill.circle(x0, cy, cw);

         if (sideLenW > 0.0F && sideWidW > 0.0F) {
            float spikeLen = sideLenW * (float)Math.pow((double)falloff, (double)i) * S;
            float spikeWid = sideWidW * cw;
            for (int s = -1; s <= 1; s += 2) {
               float dx = ca * (float)s;
               float dy = sa * (float)s;
               Fill.tri(
                  x0 - dy * spikeWid / 2.0F, cy + dx * spikeWid / 2.0F,
                  x0 + dy * spikeWid / 2.0F, cy - dx * spikeWid / 2.0F,
                  x0 + dx * spikeLen, cy + dy * spikeLen);
            }
         }
      }

      // ④ 碰撞箱
      float boxH = (hitY > 0.0F ? hitY * 2.0F : 12.0F) * S;
      Draw.color(1.0F, 1.0F, 1.0F, 0.55F);
      Draw.rect(Core.atlas.white(), x0 + lenPx / 2.0F, cy - boxH / 2.0F, lenPx, 1.1F);
      Draw.rect(Core.atlas.white(), x0 + lenPx / 2.0F, cy + boxH / 2.0F, lenPx, 1.1F);
      Draw.rect(Core.atlas.white(), x0, cy, 1.1F, boxH);
      Draw.rect(Core.atlas.white(), x0 + lenPx, cy, 1.1F, boxH);
   }

   /**
    * 12/4(3) 勾了柔光时的起始端端帽：枪口圆 + 上下叉刺。
    *
    * 柔光路径（预览与游玩都）把光束本体交给持续射线渲染器，它只画光柱本体与两端端帽，
    * 射线自己的这两个记号没有 → 勾柔光后起始端就只剩一个圆弧，圆和叉刺都不见了。
    * 这里按柔光本体的层宽补回来，口径与 CoreLaserShotBulletType.drawMuzzleCap 逐项一致：
    *   圆半径 = 本层线宽的一半（层宽 = width×lerp(strokeFrom, strokeTo, i/(n−1))），
    *   叉刺根部宽 = sideWidth × 本层线宽、长度 = sideLength × 2 × lengthFalloff^i（上下三角比原来高一倍），
    *   起点与本体同源（画布左 + 15% 内缩，见 drawContinuousBeamPreview 里 varSoftShot 那条起点）。
    */
   private static void drawShotMuzzleCap(float px, float py, float pw, float ph, String type) {
      final float S = 4.0F;
      float widW = getFloatSafe(root, "width", 0.0F);
      if (!(widW > 0.0F)) widW = 15.0F;
      float sf = getFloatSafe(root, "strokeFrom", 2.0F);
      float st = getFloatSafe(root, "strokeTo", 0.5F);
      float falloff = getFloatSafe(root, "lengthFalloff", 0.0F);
      if (!(falloff > 0.0F) || falloff > 1.0F) falloff = 0.5F;
      float sideLenW = getFloatSafe(root, "sideLength", 29.0F);
      float sideWidW = getFloatSafe(root, "sideWidth", 0.7F);
      float sideAngW = getFloatSafe(root, "sideAngle", 90.0F);
      if (!(sideAngW > 0.0F)) sideAngW = 90.0F;

      ArrayList<String> cols = beamColors();
      if (cols.isEmpty()) {
         for (String c : defaultBeamColors(type)) cols.add(c);
      }
      int n = cols.size();
      if (n <= 0) return;

      float x0 = px + pw * 0.15F;   // 与 drawContinuousBeamPreview 里瞬时光束的起点一致
      float cy = py + ph / 2.0F;
      float angRad = sideAngW * (float)(Math.PI / 180.0);
      float ca = (float)Math.cos((double)angRad);
      float sa = (float)Math.sin((double)angRad);

      for (int i = 0; i < n; i++) {
         float t = n <= 1 ? 0.0F : (float)i / (float)(n - 1);
         float cw = widW * Mathf.lerp(sf, st, t) * S;
         if (cw < 0.25F) break;
         Draw.color(safeCol(cols.get(i), 0xffffffff));
         Fill.circle(x0, cy, cw * 0.5F);
         if (sideLenW > 0.0F && sideWidW > 0.0F) {
            // 12/4(4) 叉刺长度 ×2（与 CoreLaserShotBulletType.drawMuzzleCap 同口径：上下三角再高一倍）
            float spikeLen = sideLenW * 2.0F * (float)Math.pow((double)falloff, (double)i) * S;
            float spikeWid = sideWidW * cw;
            for (int s = -1; s <= 1; s += 2) {
               float dx = ca * (float)s;
               float dy = sa * (float)s;
               Fill.tri(
                  x0 - dy * spikeWid / 2.0F, cy + dx * spikeWid / 2.0F,
                  x0 + dy * spikeWid / 2.0F, cy - dx * spikeWid / 2.0F,
                  x0 + dx * spikeLen, cy + dy * spikeLen);
            }
         }
      }
   }

   // ---- 12/3 持续光束预览（复刻原版 ContinuousLaserBulletType.draw 的几何 + 光柱内渐变）----
   private static BeamGradient.Stop[] gradPreviewStops;
   private static final Color gradPreviewBase = new Color();
   private static final Color gradPreviewMix = new Color();
   /** 渐变带画成四边形时的顶点缓存（x,y 交替，8 个 float）。 */
   private static final float[] gradQuad = new float[8];


   /**
    * 单条持续光束的静态预览：整条可见长度 = length，直段 = length - frontLength，
    * 每层高度 = width * lerp(strokeFrom, strokeTo, i/(n-1))（与原版 Lines.stroke 同值），
    * 自外向内叠层，末端补尖三角、起始端补半椭圆弧（游戏内 draw 同一套形状）；再叠 innerGradient 的横截面上下渐变与渐变线黄线。
    *
    * @param var0 画布左 ; var1 画布上 ; var2 画布宽 ; var3 画布高
    * @param var4 中心 x ; var5 中心 y ; var6 colors[0]（兜底色，当前实现未用到）
    */
   private static void drawContinuousBeamPreview(float var0, float var1, float var2, float var3, float var4, float var5, Color var6) {
      // 12/4 同一个方法也服务「勾了柔光的瞬时光束」：留空时的默认值按它自己的字段默认来
      //   （length 160 / width 15，见 LaserBulletType），否则没写这两个键的老内容预览会小一圈。
      boolean varSoftShot = isSoftGlowType(root.getString("type", "")) && softGlowOn();
      float var7 = getFloatSafe(root, "length", varSoftShot ? 160.0F : 140.0F);
      if (var7 <= 0.0F) {
         var7 = varSoftShot ? 160.0F : 140.0F;
      }
      float var8 = getFloatSafe(root, "width", varSoftShot ? 15.0F : 9.0F);
      if (var8 <= 0.0F) {
         var8 = varSoftShot ? 15.0F : 9.0F;
      }
      float var9 = getFloatSafe(root, "strokeFrom", 2.0F);
      float var10 = getFloatSafe(root, "strokeTo", 0.5F);
      float var11 = getFloatSafe(root, "frontLength", 35.0F);
      float var12 = getFloatSafe(root, "backLength", 7.0F);
      float var13 = getFloatSafe(root, "pointyScaling", 0.75F);

      ArrayList<String> var14 = beamColors();
      if (var14.isEmpty()) {
         for (String var15 : defaultBeamColors(root.getString("type", ""))) {
            var14.add(var15);
         }
      }
      int var16 = var14.size();
      if (var16 == 0) {
         return;
      }

      // 12/4 渲染强度 = 淡化速度：只乘在「逐层渗光」的扩散距离上，贴边浓度不动
      //   （强度越小渗得越近、淡得越快；0 = 外侧不散光、1 = 原样、2 = 更远），本体与渐变不动
      float varRi = Mathf.clamp(getFloatSafe(root, "renderIntensity", 1.0F), 0.0F, 2.0F);
      boolean[] varGlowOn = beamFlagList("colorGlow", var16);
      // 12/4 瞬时光束勾了柔光时，空值默认按它自己的字段默认来（光晕宽度 30 / 浓度 0.3），
      //   渗光步数固定 96 —— 与 CoreLaserShotBulletType.drawSoftGlow 里灌进去的值逐项一致，预览=游玩。
      float varLightStroke = getFloatSafe(root, "lightStroke", varSoftShot ? 30.0F : 40.0F);
      float varLightOpacity = getFloatSafe(root, "lightOpacity", varSoftShot ? 0.3F : 0.7F);

      // 预览严格按 4px/世界单位画（= 游玩真实大小）：装不下就照样画出去、由画布裁掉，
      //   绝不为了「装进画布」缩小 —— 尺寸读数与画面大小永远一一对应。
      float scale = 4.0F;
      float var17 = var7 * scale;
      // 12/4(3) 瞬时光束勾柔光时，起点从 2% 挪到 15%（与它自己像素画风那条预览同一个起点）：
      //   起点贴着画布左边的话，起始端枪口圆一大半会被画布左边缘裁掉，看上去还是「没有圆」。
      float var19 = var0 + var2 * (varSoftShot ? 0.15F : 0.02F);
      float var20 = Math.max(2.0F, (var7 - var11) * scale);

      float[] radii = new float[var16];
      for (int i = 0; i < var16; i++) {
         float fin = var16 <= 1 ? 0.0F : (float)i / (float)(var16 - 1);
         radii[i] = var8 * Mathf.lerp(var9, var10, fin) * scale * 0.5F;
      }
      int varGlowLayers = varSoftShot
         ? 96
         : Math.max(16, Math.min(192, Math.round(getFloatSafe(root, "glowLayers", 96.0F))));
      int varGlowCount = 0;
      for (int varG = 0; varG < var16; varG++) {
         if (varGlowOn[varG]) {
            varGlowCount++;
         }
      }
      if (varGlowCount > 0 && varLightStroke > 0.0F && varLightOpacity > 0.0F) {
         float varOuterR = Math.max(0.01F, radii[0]);
         for (int varG = 0; varG < var16; varG++) {
            if (!varGlowOn[varG]) {
               continue;                              // 这层关了 [光] → 预览里也不撒这层光
            }
            Color varGc = safeCol(var14.get(varG), 0xffffffff);
            float varGr = radii[varG];
            // 半径/光晕宽度在游戏里是世界单位，预览里是像素（× scale）
            float varGouterSpill = Math.max(varLightStroke - varOuterR / scale, varLightStroke * 0.5F) * scale;
            // 12/4 渲染强度 = 淡化速度：扩散距离 ∝ varRi（贴边浓度不变），淡化速度 ∝ 1/varRi
            float varGextra = varGouterSpill * Mathf.clamp(varGr / varOuterR, 0.05F, 1.0F) * varRi;
            if (varGextra <= 0.05F) {
               continue;
            }
            // 12/5(4) 台阶密度（= 渲染速率）与游玩同口径：按 glowLayers 定步数（默认 96）。
            //   原来是每 0.125 世界单位一条（× 8/scale），渗光宽时圈数上百、每圈 alpha 不足 1/255，
            //   8bit 合成会把 R/G 增量吃掉，外段由本色滑色 —— 预览与游玩同步改慢到 0.4/scale。
            int varGlowSteps = Math.max(varGlowLayers, (int)Math.ceil(varGextra * (0.4F / scale)));
            varGlowSteps = Math.max(64, Math.min(512, varGlowSteps));
            float varGp = Math.min(1.0F, varLightOpacity * varGc.a);
            for (int varK = varGlowSteps - 1; varK >= 1; varK--) {
               float varKv = (float)varK / (float)varGlowSteps;
               float varKvn = (float)(varK + 1) / (float)varGlowSteps;
               float varTk = varGp * (float)Math.pow(1.0F - (float)Math.pow(varKv, 1.25F), 1.7F);
               float varTn = varGp * (float)Math.pow(1.0F - (float)Math.pow(Math.min(1.0F, varKvn), 1.25F), 1.7F);
               float varKa = 1.0F - (1.0F - varTk) / (1.0F - varTn);     // 反解本条的不透明度
               if (varKa <= 0.0012F) {
                  continue;
               }
               // 12/3(20) 渗光要包住「尖端」和「起始端」：不止中间那段矩形，
               //   前端 tip 三角、后端 back 三角也一起渗，所以两头不再是方肩。
               // 12/4 修渲染公式（与 GradientLaserBulletType.softGlow 同一口径）：
               //   伸长量 = 本步渗光多出来的距离 varKspill，不再用「本步半宽 ÷ 本层半径」的放大比 ——
               //   细光束时半径趋 0，那个比会 1/半径 发散（width 1、光晕 40 ⇒ 比值 40，尖端拉长 40 倍），
               //   预览里就是一条横穿画布、看不到头的线。
               float varKw = varGr * 2.0F + varGextra * 2.0F * varKv;
               float varKhw = varKw * 0.5F;                                   // 本步半宽
               float varKspill = varGextra * varKv;                            // 本步沿轴向外多的距离
               float varKtip = var11 * Mathf.lerp(1.0F - (float)varG / (float)var16, 1.0F, var13) * scale + varKspill;
               float varKback = var12 * scale + varKspill;
               Draw.color(varGc.r, varGc.g, varGc.b, Math.min(1.0F, varKa));
               Draw.rect(Core.atlas.white(), var19 + var20 * 0.5F, var5, var20, varKw);
               // 尖端仍是尖三角（保持原形状），只有起始端是弧 —— 光晕跟着各自的形状走
               Fill.tri(var19 + var20, var5 - varKhw, var19 + var20, var5 + varKhw, var19 + var20 + varKtip, var5);
               fillCap(var19, var5, varKback, varKhw, -1.0F, 12);
            }
            // 12/5(5) 收口（与 GradientLaserBulletType.softGlow 同一口径）：反解只覆盖 v ∈ [1/n, 1]，
            //   最内侧 1/n 圈没画 ⇒ 贴边浓度停在 T(1/n)=0.994·p，与本体 alpha=1 之间是一道 0.6% 的直边
            //   （8bit 下 253 vs 255）。补最后一圈，解 alpha 使累积正好到 p。
            float varT1 = varGp * (float)Math.pow(1.0F - (float)Math.pow(1.0F / varGlowSteps, 1.25F), 1.7F);
            if (varGp > varT1) {
               float varACore = (varGp - varT1) / Math.max(1.0F - varT1, 1.0E-4F);
               float varCoreW = (varGr + varGextra / varGlowSteps) * 2.0F;
               Draw.color(varGc.r, varGc.g, varGc.b, Math.min(1.0F, varACore));
               Draw.rect(Core.atlas.white(), var19 + var20 * 0.5F, var5, var20, varCoreW);
            }
         }
      }

      for (int i = 0; i < var16; i++) {
         Color var25 = safeCol(var14.get(i), 0xffffffff);
         float h = radii[i] * 2.0F;
         Draw.color(var25);
         Draw.rect(Core.atlas.white(), var19 + var20 / 2.0F, var5, var20, h);

         float var28 = Mathf.lerp(1.0F - (float)i / (float)var16, 1.0F, var13);
         float tipLen = var11 * var28 * scale;
         Fill.tri(var19 + var20, var5 - h / 2.0F, var19 + var20, var5 + h / 2.0F, var19 + var20 + tipLen, var5);
         float backLen = var12 * scale;
         fillCap(var19, var5, backLen, h / 2.0F, -1.0F, 16);
      }

      drawBeamGradientPreview(var19, var5, var20, radii, var14, var16);

      // 12/3c 渐变线是「横向」的：高度 = 比例相对位置 × 光束直径（0=上边缘、50=中轴、100=下边缘）；
      //   由 drawBeamGradientPreview 画，随光柱粗细按直径等比移动。

      // 碰撞箱外框（与原预览一致：白框=默认，黄框=自定义 hitBoxX/Y；不因重做光束而丢这条可视化）
      boolean widthType = "newtest.WidthLaserBulletType".equals(root.getString("type", ""))
         || "newtest.CoreLaserBulletType".equals(root.getString("type", ""));
      drawBeamHitboxPreview(var19, var5, var17, scale, var2, var3, var8, widthType);
      Draw.reset();
   }

   /**
    * 12/3(21) 端帽 = 半椭圆（与引擎 Drawf.flameFront 同几何）。
    *
    * 引擎画端帽时：i = 0..divisions，rot 从 −90° 走到 +90°，点 = (cos(rot) × length, sin(rot) × width)，
    * 也就是「沿光束方向伸出 length、横向半宽 width」的半椭圆 —— 两端都是弧，不是尖三角。
    * 这里按同一式子铺成多边形（seg 段足够就与引擎视觉一致）。
    *
    * @param x   端帽根部中点的 x（光柱那一条边的端点）
    * @param y   端帽根部中点的 y
    * @param len 沿光束方向伸出的长度（起始端 = backLength，尖端 = frontLength × 层系数）
    * @param hw  横向半宽（= 该处光柱半径）
    * @param dir +1 = 向光束前方（尖端）、−1 = 向光束后方（起始端）
    * @param seg 弧度分段数
    */
   private static void fillCap(float x, float y, float len, float hw, float dir, int seg) {
      if (hw <= 0.05F || len <= 0.05F) {
         return;
      }
      int n = (seg + 2) * 2;
      float[] v = new float[n];
      int p = 0;
      v[p++] = x;
      v[p++] = y - hw;
      for (int k = 0; k <= seg; k++) {
         double a = Math.toRadians(-90.0 + 180.0 * (double)k / (double)seg);
         v[p++] = x + (float)Math.cos(a) * len * dir;
         v[p++] = y + (float)Math.sin(a) * hw;
      }
      Fill.poly(v, p);
   }

   /** 持续光束的碰撞箱外框：默认 = 全长 × （宽度判伤类取 width，否则原版固定 6）× 世界→px。 */
   private static void drawBeamHitboxPreview(float var0, float var1, float var2, float var3, float var4, float var5, float var6, boolean var7) {
      float var8 = getFloatSafe(root, "hitBoxX", 0.0F);
      float var9 = getFloatSafe(root, "hitBoxY", 0.0F);
      float var10 = var8 > 0.0F ? Math.min(var8 * var3, var4 * 0.95F) : var2;
      float var11 = var9 > 0.0F ? Math.min(var9 * var3, var5 * 0.3F) : (var7 ? var6 * var3 : 6.0F * var3);
      if (var8 <= 0.0F && var9 <= 0.0F) {
         Draw.color(1.0F, 1.0F, 1.0F, 0.55F);
         Draw.rect(Core.atlas.white(), var0 + var10 / 2.0F, var1 - var11 / 2.0F, var10, 1.1F);
         Draw.rect(Core.atlas.white(), var0 + var10 / 2.0F, var1 + var11 / 2.0F, var10, 1.1F);
         Draw.rect(Core.atlas.white(), var0, var1, 1.1F, var11);
         Draw.rect(Core.atlas.white(), var0 + var10, var1, 1.1F, var11);
      } else {
         Draw.color(1.0F, 1.0F, 1.0F, 0.3F);
         for (int var12 = 0; var12 < 8; var12++) {
            float var13 = var0 + var10 * (float)var12 / 8.0F;
            float var14 = var0 + var10 * ((float)var12 + 0.6F) / 8.0F;
            Draw.rect(Core.atlas.white(), (var13 + var14) / 2.0F, var1 - var11 / 2.0F, var14 - var13, 1.0F);
            Draw.rect(Core.atlas.white(), (var13 + var14) / 2.0F, var1 + var11 / 2.0F, var14 - var13, 1.0F);
         }
         Draw.rect(Core.atlas.white(), var0, var1, 1.0F, var11);
         Draw.rect(Core.atlas.white(), var0 + var10, var1, 1.0F, var11);
         Draw.color(1.0F, 1.0F, 0.5F, 1.0F);
         Draw.rect(Core.atlas.white(), var0 + var10 / 2.0F, var1 - var11 / 2.0F, var10, 1.3F);
         Draw.rect(Core.atlas.white(), var0 + var10 / 2.0F, var1 + var11 / 2.0F, var10, 1.3F);
         Draw.rect(Core.atlas.white(), var0, var1, 1.3F, var11);
         Draw.rect(Core.atlas.white(), var0 + var10, var1, 1.3F, var11);
      }
   }

   /** 预览里画一条渐变带：xa..xb 为相对光束左端的横坐标偏移，offT/offB 为上下边界。 */
   private static void drawGradBand(float var0, float var1, float xa, float xb, float offT, float offB) {
      gradQuad[0] = var0 + xa;
      gradQuad[1] = var1 + offT;
      gradQuad[2] = var0 + xb;
      gradQuad[3] = var1 + offT;
      gradQuad[4] = var0 + xb;
      gradQuad[5] = var1 + offB;
      gradQuad[6] = var0 + xa;
      gradQuad[7] = var1 + offB;
      Fill.poly(gradQuad, 8);
   }

   /**
    * 12/3(30) 预览里的端帽渐变：把主体端帽轮廓按「变色半径」等比缩小，色带只画在缩小后的轮廓以内。
    * 起始端仍是弧（√(1−t²)）、末端仍是尖三角（1−t），只是小一圈 ⇒ 渐变轮廓与主体轮廓完全一致、
    * 与主体边界之间恒定留着 (1 − 变色半径) 的间距（与游戏内 GradientLaserBulletType.drawCapBand 同一套）。
    * 一条带在端帽里就是一个四边形：根部边界沿用直段那条带，外侧两个顶点落在缩小轮廓上，交界处严丝合缝。
    *
    * @param var0    画布左 ; var1 光柱中心 y
    * @param baseX   端帽根部相对画布左的横坐标（末端 = 直段宽，起始端 = 0）
    * @param dir     +1 = 向 +x 伸出（末端尖三角）、−1 = 向 −x 伸出（起始端弧）
    * @param capLen  主体端帽长度（正数，像素）
    * @param arc     true = 半椭圆（起始端）、false = 尖三角（末端）
    * @param varK    缩小比例 = 变色半径（0 = 不画、1 = 与主体轮廓同大）
    * @param varRMax 主体光束外缘半径（像素）
    */
   private static void drawGradCapBand(float var0, float var1, float baseX, float dir, float capLen,
                                       boolean arc, float varK, float varRMax, float offT, float offB) {
      float varOutLen = capLen * varK;
      float varVExt = varRMax * varK;
      if (varOutLen <= 0.05F || varVExt <= 0.05F) {
         return;
      }
      float varA = Math.max(offT, -varVExt);
      float varB = Math.min(offB, varVExt);
      if (varB - varA <= 0.002F) {
         return;                                       // 这条带整个落在缩小轮廓以外 → 端帽上不画
      }
      float varUA = varOutLen * gradCapShape(arc, varA / varVExt);
      float varUB = varOutLen * gradCapShape(arc, varB / varVExt);
      gradQuad[0] = var0 + baseX + dir * varUA;
      gradQuad[1] = var1 + varA;
      gradQuad[2] = var0 + baseX;
      gradQuad[3] = var1 + varA;
      gradQuad[4] = var0 + baseX;
      gradQuad[5] = var1 + varB;
      gradQuad[6] = var0 + baseX + dir * varUB;
      gradQuad[7] = var1 + varB;
      Fill.poly(gradQuad, 8);
   }

   /**
    * 12/3(32) 预览起始端弧也用「主体端帽那条折线」等比缩小，而不是理想椭圆。
    * 主体弧是 fillCap(..., seg = 16) 画的折线内接多边形（顶点 (cosθ·len, sinθ·hw)），
    * 扁弧两头会「削角」；渐变若用连续椭圆就会比主体更圆、更弯。这里按同一组顶点线性插值，
    * 渐变的弧 = 主体弧 × k，圆心角与折线段一一对应（与游戏内 capArcFrac 同一套）。
    */
   private static final float[] GRAD_CAP_KV = new float[12];
   private static final float[] GRAD_CAP_KU = new float[12];
   private static final int GRAD_CAP_KN;

   static {
      int seg = 16;                                       // 与主体起始端 fillCap(..., 16) 一致
      for (int i = 0; i <= seg / 2; i++) {
         double rad = Math.toRadians(180.0 * (double)i / (double)seg);
         GRAD_CAP_KV[i] = (float)Math.sin(rad);
         GRAD_CAP_KU[i] = (float)Math.cos(rad);
      }
      GRAD_CAP_KN = seg / 2 + 1;
   }

   /** 起始端弧在 |v|/vExt = r 处的轴向伸出比例：沿主体折线线性插值（0…1）。 */
   private static float gradCapArcFrac(float var0) {
      float var1 = Mathf.clamp(Math.abs(var0), 0.0F, 1.0F);
      if (var1 <= GRAD_CAP_KV[0]) {
         return GRAD_CAP_KU[0];
      }
      for (int i = 1; i < GRAD_CAP_KN; i++) {
         if (var1 <= GRAD_CAP_KV[i]) {
            float var2 = GRAD_CAP_KV[i] - GRAD_CAP_KV[i - 1];
            float var3 = var2 <= 1.0E-6F ? 1.0F : (var1 - GRAD_CAP_KV[i - 1]) / var2;
            return GRAD_CAP_KU[i - 1] + (GRAD_CAP_KU[i] - GRAD_CAP_KU[i - 1]) * Mathf.clamp(var3, 0.0F, 1.0F);
         }
      }
      return 0.0F;
   }

   /** 缩小后的端帽轮廓在 |v| / vExt 处的轴向伸出比例：弧 = 主体折线插值、尖三角 = 1−r（与游戏内同一套）。 */
   private static float gradCapShape(boolean arc, float var0) {
      return arc ? gradCapArcFrac(var0) : 1.0F - Mathf.clamp(Math.abs(var0), 0.0F, 1.0F);
   }

   /** 预览里的光柱内渐变：与 GradientLaserBulletType.drawInnerGradient 同一套采样/曲线，只换成屏幕坐标。 */
   private static void drawBeamGradientPreview(float var0, float var1, float var2, float[] var3, ArrayList<String> var4, int var5) {
      if (var2 <= 2.0F || var5 <= 0 || var3.length == 0 || var3[0] <= 1.0F) {
         return;
      }
      String var6;
      try {
         var6 = root.getString("innerGradient", "");
      } catch (Throwable var7) {
         var6 = "";
      }
      if (var6 == null || var6.trim().isEmpty()) {
         return;
      }
      if (gradPreviewStops == null) {
         gradPreviewStops = new BeamGradient.Stop[BeamGradient.MAX_STOPS];
         for (int var8 = 0; var8 < gradPreviewStops.length; var8++) {
            gradPreviewStops[var8] = new BeamGradient.Stop();
         }
      }
      int var9 = BeamGradient.parse(var6, gradPreviewStops);
      if (var9 <= 0) {
         return;
      }

      float var10 = var3[0];
      // 12/3(23) 端帽伸出量要按预览的「世界单位 → 像素」换算（4px/单位）；
      //   从 radii[0] = width × strokeFrom × scale × 0.5 反解，避免这里再硬写一个 4.0F。
      float varWid = getFloatSafe(root, "width", 9.0F);
      float varSF = getFloatSafe(root, "strokeFrom", 2.0F);
      float varScale = varWid > 0.01F && varSF > 0.01F ? 2.0F * var10 / (varWid * varSF) : 4.0F;
      float varFront = getFloatSafe(root, "frontLength", 35.0F);
      float varBack = getFloatSafe(root, "backLength", 7.0F);
      float varPointy = getFloatSafe(root, "pointyScaling", 0.75F);
      // 12/3(22) 与游戏内同一口径：按光柱高度加密（这里 var10 是像素），约每 1px 一条、最少 96 最多 512，
      //   不再用固定 18 条 —— 18 条时一条就是好几像素，边界那道硬边就是它造成的。
      int var12 = Mathf.clamp(Math.round(var10 * 2.0F), 96, 512);
      float varBandH = var10 * 2.0F / var12;
      float varBandOverlap = varBandH * 1.08F + 0.05F;
      // 「受渐变色控制」逐层开关：整幅预览只解析一次，别在每个带里反复拆字符串
      boolean[] varGradOn = beamFlagList("colorGrad", var4.size());

      // 12/3e 与 GradientLaserBulletType.drawInnerGradient 同一套：每个色标在自己的「变色半径」内、
      //   以「比例相对位置」那条线为中心做对称渐变；范围以外不画，露出原版光束。
      for (int var14 = 0; var14 < var9; var14++) {
         BeamGradient.Stop varStop = gradPreviewStops[var14];
         float var15 = Mathf.clamp(varStop.band, 0.0F, 1.0F) * 2.0F * var10;
         // 12/3f 变色半径 100% = 铺到「离渐变线较远的那一侧边缘」，整条横截面都变色，且天然不超出光束
         float varRangeMax = Math.max(var15, 2.0F * var10 - var15);
         float varRange = Mathf.clamp(varStop.range, 0.0F, 1.0F) * varRangeMax;
         if (varRange < 0.5F) {
            continue;
         }

         for (int var19 = 0; var19 < var12; var19++) {
            // varQ = 该带中心离上边缘的距离；预览 y 向下，所以上边缘在 var1 - var10
            float varQ = (var19 + 0.5F) * varBandH;
            float varD = Math.abs(varQ - var15);
            if (varD >= varRange) {
               continue;
            }
            // 12/3f「受渐变色控制」关掉的层：渐变跳过，保留该层原色（与游戏内一致）
            int varLayer = gradLayerIndex(var3, var4.size(), Math.abs(var10 - varQ));
            if (varLayer < 0 || varLayer >= varGradOn.length || !varGradOn[varLayer]) {
               continue;
            }
            float var23 = BeamGradient.curve(varD / varRange, varStop.accel);
            gradPreviewBase.set(gradLayerColor(var3, var4, Math.abs(var10 - varQ)));
            gradPreviewMix.set(varStop.color).lerp(gradPreviewBase, var23);
            Draw.color(gradPreviewMix);
            // 12/3(30) 端帽的渐变由 drawGradCapBand 按「缩小到变色半径」的端帽轮廓画：
            //   起始端是弧、末端是尖三角，与主体轮廓同形、小一圈，二者之间恒留 (1 − 变色半径) 的间距。
            float varOffT = varQ - varBandOverlap * 0.5F - var10;
            float varOffB = varQ + varBandOverlap * 0.5F - var10;
            // 12/3(30) 渐变 = 主体光束的缩小版：端帽轮廓按「变色半径」等比缩小，
            //   起始端仍是弧、末端仍是尖三角，变的只是大小 ⇒ 渐变轮廓与主体轮廓完全一致，
            //   与主体边界之间恒留 (1 − 变色半径) 的间距（74% ⇒ 贴边留 26%），不再是贴着轮廓的硬边。
            //   轮廓一律取「最外层」那条（var10 / frontLength / backLength），各带只换颜色不换轮廓。
            float varK = Mathf.clamp(varStop.range, 0.0F, 1.0F);
            float varFrontPx = varFront * varScale;
            float varBackPx = varBack * varScale;
            // 直段：整条带保持本带颜色
            drawGradBand(var0, var1, 0.0F, var2, varOffT, varOffB);
            drawGradCapBand(var0, var1, var2, 1.0F, varFrontPx, false, varK, var10, varOffT, varOffB);
            drawGradCapBand(var0, var1, 0.0F, -1.0F, varBackPx, true, varK, var10, varOffT, varOffB);
         }
      }

      // 渐变线：横向（沿光束横截面）、贯穿整个面板的一条细黄线，高度 = 比例相对位置 × 光束直径，
      //   0% 贴光束上边缘、50% 在中轴、100% 贴下边缘；只画在面板预览里，游戏内不显示。
      if (beamGradientLines) {
         Draw.color(Color.yellow, 0.9F);
         for (int var25 = 0; var25 < var9; var25++) {
            float var26 = Mathf.clamp(gradPreviewStops[var25].band, 0.0F, 1.0F) * 2.0F * var10;
            Draw.rect(Core.atlas.white(), var0 + var2 * 0.5F, var1 + var26 - var10, 8000.0F, 1.6F);
         }
      }
   }

   /** 预览里距中轴 r 处的原版层色（覆盖该半径的最内一层，与游戏 baseColorAt 同一口径）。 */
   private static Color gradLayerColor(float[] var0, ArrayList<String> var1, float var2) {
      return safeCol(var1.get(gradLayerIndex(var0, var1.size(), var2)), 0xffffffff);
   }

   /** 覆盖该半径的最内一层下标（与游戏 layerAt 同一口径）。 */
   private static int gradLayerIndex(float[] var0, int var1, float var2) {
      int var3 = 0;
      for (int var4 = 0; var4 < var0.length && var4 < var1; var4++) {
         if (var0[var4] >= var2) {
            var3 = var4;
         } else {
            break;
         }
      }
      return Math.min(var3, Math.max(0, var1 - 1));
   }

   private static float parsePreviewFloat(String var0, float var1) {
      try {
         return Float.parseFloat(var0.trim());
      } catch (Throwable var3) {
         return var1;
      }
   }

   private static Table colorSwatch(String var0, final Runnable var1) {
      Color var2;
      try {
         var2 = Color.valueOf(var0);
      } catch (Throwable var5) {
         var2 = Color.gray;
      }

      final Color var3x = var2;
      Table var4 = new Table();
      var4.setBackground(new BaseDrawable() {
         @Override
         public void draw(float var1, float var2x, float var3, float var4) {
            Draw.color(var3x);
            Draw.rect(Core.atlas.white(), var1 + var3 / 2.0F, var2x + var4 / 2.0F, var3, var4);
            Draw.reset();
         }
      });
      var4.touchable = Touchable.enabled;
      var4.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent var1x, float var2, float var3) {
            var1.run();
         }
      });
      return var4;
   }

   // 选色对话框（向后兼容：默认白色）
   static void pickColor(Consumer<String> var0) {
      pickColor(var0, "ffffff");
   }

   // 选色对话框：预设色板 + 自定义十六进制 + R/G/B 滑块（精调）+ 大预览（实时），
   // 含"确定"（应用当前色）与"返回"（不应用退出）。复用 AnimEditUI 的 RGBA 滑块思路。
   static void pickColor(Consumer<String> var0, String startHex) {
      BaseDialog var1 = new BaseDialog("选色");
      Table var2 = var1.cont;
      var2.defaults().pad(4.0F);

      Color varStart = Color.white;
      try { varStart = Color.valueOf(startHex); } catch (Throwable ignored) {}
      final float[] cur = { varStart.r, varStart.g, varStart.b };

      // 大实时预览
      Image varPrev = new Image(Core.atlas.white());
      varPrev.setScaling(Scaling.stretch);
      varPrev.setColor(cur[0], cur[1], cur[2], 1.0F);
      var2.add(varPrev).size(88.0F, 88.0F).padBottom(6.0F).row();

      // 当前十六进制
      final Label varHex = new Label(hex6(cur[0], cur[1], cur[2]));
      varHex.setFontScale(0.9F);
      var2.add(varHex).padBottom(4.0F).row();

      // R/G/B 滑块（精调，实时预览）
      var2.add("R").left();
      Slider rs = new Slider(0.0F, 1.0F, 0.01F, false); rs.setValue(cur[0]);
      var2.add(rs).width(220.0F).row();
      var2.add("G").left();
      Slider gs = new Slider(0.0F, 1.0F, 0.01F, false); gs.setValue(cur[1]);
      var2.add(gs).width(220.0F).row();
      var2.add("B").left();
      Slider bs = new Slider(0.0F, 1.0F, 0.01F, false); bs.setValue(cur[2]);
      var2.add(bs).width(220.0F).row();
      Runnable varUpd = () -> {
         cur[0] = rs.getValue(); cur[1] = gs.getValue(); cur[2] = bs.getValue();
         varPrev.setColor(cur[0], cur[1], cur[2], 1.0F);
         varHex.setText(hex6(cur[0], cur[1], cur[2]));
      };
      rs.changed(varUpd); gs.changed(varUpd); bs.changed(varUpd);

      // 预设色板（点击=把该色载入滑块，不直接关闭）
      var2.row();
      var2.add("[lightgray]预设:").left().padTop(4.0F).row();
      String[][] var3 = new String[][]{
         {"铜弹", "eac1a8"}, {"石墨弹", "dae1ee"}, {"硅弹", "999ba0"}, {"废料弹", "f5e0cc"},
         {"电涌弹", "d8887e"}, {"爆破弹", "eeab89"}, {"钍弹", "f595be"}, {"兰瑟激光", "a9d8ff"},
         {"熔毁命中", "ffb98b"}, {"黄弹", "fff8e8"}, {"黄弹背", "f9c27a"}, {"导弹黄", "ffd2ae"},
         {"亮火焰", "ffdd55"}, {"暗火焰", "db401c"}, {"高亮焰", "ffb855"}, {"暗高焰", "db661c"},
         {"炮塔热", "ab3400"}, {"弹药橙", "ff8947"}, {"引擎", "ffbb64"}, {"治疗", "98ffa9"},
         {"紫弹", "bf92f9"}, {"紫弹背", "6d56bf"}, {"钍粉", "f9a3c7"}, {"电涌", "f3e979"},
         {"塑料", "a1b46e"}, {"科技蓝", "8ca9e8"}, {"熔渣橙", "ffa166"}, {"光尾迹", "ffe2a9"},
         {"白色", "ffffff"}, {"黑色", "000000"}, {"灰色", "888888"}
      };
      int var4 = 0;
      for (String[] var8 : var3) {
         try {
            String var9 = var8[1];
            Table var11 = colorSwatch(var9, () -> {
               Color cc = Color.valueOf(var9);
               rs.setValue(cc.r); gs.setValue(cc.g); bs.setValue(cc.b);
               varUpd.run();
            });
            Table var10w = new Table();
            var10w.add(var11).size(34.0F).pad(2.0F).row();
            Label var12 = new Label(var8[0]);
            var12.setFontScale(0.45F);
            var12.setColor(Color.lightGray);
            var10w.add(var12).padTop(1.0F);
            var2.add(var10w).pad(2.0F);
         } catch (Throwable ignored) {
         }

         if (++var4 % 6 == 0) {
            var2.row();
         }
      }

      // 自定义十六进制
      var2.row();
      var2.add("自定义:").right().padRight(4.0F);
      TextField var14 = new TextField("");
      var14.setMessageText("如 ff8800");
      var2.add(var14).width(120.0F).padRight(6.0F);
      B.button(var2, "应用", "Apply", () -> {
         String var3x = var14.getText().trim();
         if (var3x.matches("[0-9a-fA-F]{6}")) {
            Color cc = Color.valueOf(var3x);
            rs.setValue(cc.r); gs.setValue(cc.g); bs.setValue(cc.b);
            varUpd.run();
         } else {
            Vars.ui.showInfoToast("颜色需6位十六进制", 2.0F);
         }
      }, 70.0F, 36.0F);
      var2.row();

      // 确定（应用当前色） / 返回（不应用退出）
      var1.buttons.button("确定", () -> {
         var0.accept(hex6(cur[0], cur[1], cur[2]));
         var1.hide();
      });
      var1.buttons.button("返回", () -> var1.hide());
      var1.show();
   }

   // 由 0..1 的 R/G/B 生成 6 位十六进制色串（如 ffffff）
   private static String hex6(float r, float g, float b) {
      int ri = Math.max(0, Math.min(255, Math.round(r * 255.0F)));
      int gi = Math.max(0, Math.min(255, Math.round(g * 255.0F)));
      int bi = Math.max(0, Math.min(255, Math.round(b * 255.0F)));
      return String.format("%02x%02x%02x", ri, gi, bi);
   }

   private static String cnFieldName(String var0) {
      switch (var0) {
         case "pointEffectSpace":
            return "菱形间距";
         case "colors":
            return "颜色序列";
         case "color":
            return "颜色";
         case "fromColor":
            return "起始色";
         case "toColor":
            return "末端色";
         case "colorFrom":
            return "火焰起始色";
         case "colorMid":
            return "火焰中间色";
         case "colorTo":
            return "火焰末端色";
         case "backColor":
            return "后色渲染";
         case "frontColor":
            return "前色渲染";
         case "mixColorFrom":
            return "混色起点";
         case "mixColorTo":
            return "混色终点";
         case "hitColor":
            return "命中颜色";
         case "trailColor":
            return "尾迹颜色";
         case "lightColor":
            return "光照颜色";
         case "healColor":
            return "治疗颜色";
         case "suppressColor":
            return "压制颜色";
         case "lightningColor":
            return "闪电颜色";
         case "flareColor":
            return "耀斑颜色";
         case "flameParticles":
            return "火焰粒子密度";
         case "flameColorFrom":
            return "火焰粒子起始色";
         case "flameColorMid":
            return "火焰粒子中间色";
         case "flameColorTo":
            return "火焰粒子末端色";
         case "laser":
            return "激光贴图";
         case "laserEnd":
            return "激光末端贴图";
         case "laserRegion":
            return "激光贴图";
         case "laserEndRegion":
            return "激光末端贴图";
         default:
            return FieldNames.cn(var0);
      }
   }

   private static int renderParts(Table var0) {
      String[] var1 = new String[]{"region", "uiIcon", "customShadowRegion", "teamRegion"};
      String var2 = contentName();
      String[][] var3 = new String[][]{
         {var2 + ".png", "主体（旋转层）", "region"},
         {var2 + "-base.png", "底座（固定）", "base"}
      };
      int var4 = 0;
      // 11/6：原「快捷原版」整行已拆分——4 个示例底座按钮移到底座缩略图右侧（renderBaseRow），
      // 「主体=双管」改为「生成炮管」并入多贴图行按钮组末尾（renderTexLayers，仅炮塔），生成独立 -top 炮管层。
      // 此处不再重复占位、也更紧凑。

      // 加成消耗（额外消耗提升性能；基本消耗 items/power/liquids 不在此编辑，原样保留）
      var0.add("[gold]加成消耗[]:").left().padTop(8.0F);
      var0.row();
      Table boostBox = var0.table().get();
      var0.row();
      turretBoostRows.clear();
      JsonValue cBoost = root.get("consume");
      if (cBoost != null && cBoost.has("itemsBoost")) {
         for (JsonValue e = cBoost.get("itemsBoost").child; e != null; e = e.next) {
            addTurretEditRow(boostBox, turretBoostRows, "资源名如phase-fabric", "数量如2", "个", () -> syncTurretConsRoot(), e.getString("item", ""), String.valueOf(e.getLong("amount", 1L)));
         }
      }
      if (cBoost != null && cBoost.has("liquidsBoost")) {
         for (JsonValue e = cBoost.get("liquidsBoost").child; e != null; e = e.next) {
            addTurretEditRow(boostBox, turretBoostRows, "资源名如water", "数量如2", "千单位", () -> syncTurretConsRoot(), e.getString("liquid", ""), String.valueOf(e.getLong("amount", 1L)));
         }
      }
      B.button(var0, "+ 添加加成消耗", "Add Boost", () -> addTurretEditRow(boostBox, turretBoostRows, "资源名如phase-fabric/water", "数量如2", "个或千单位", () -> syncTurretConsRoot(), "", ""), 170.0F, 36.0F);
      var0.row();

      // 11/7：整块「武器（射出弹药 / 消耗资源）」已按用户要求删除。
      // 原因：每门独立武器现在自带「消耗（资源）」与「射出（弹药）」配置（见每个分贴图行的「武器」展开区），
      // 这个全局区块既重复又会把页面撑到超出屏幕。加成消耗保留；已有 consume 数据由
      // syncTurretConsRoot() 的 else 分支原样读出再写回，删 UI 不会丢数据。
      for (String var26 : var1) {
         String var27 = root.getString(var26, "");
         if (!var27.isEmpty()) {
            Table var28 = var0.table().get();
            addTex(var28, var27, 40.0F);
            var28.add(var26).left().width(190.0F).padRight(6.0F);
            var28.add(var27).left().width(150.0F).padRight(6.0F);
            B.button(var28, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(mod, "", var1x -> importVanillaTex(root, var26, var1x)), 110.0F, 40.0F)
               .padRight(4.0F);
            B.button(var28, "导入", "Import", () -> importTexToField(root, var26), 80.0F, 40.0F);
            var0.row();
            var4++;
         }
      }

      return var4;
   }

   /** 炮塔按类型决定弹药字段名：能量/激光炮塔用 shootType（单发弹药），其余（物品/液体炮塔）用 ammoTypes（物品→弹药映射） */
   private static String ammoField() {
      String t = root.getString("type", "").toLowerCase();
      if (t.contains("power") || t.contains("laser")) return "shootType";
      return "ammoTypes";
   }

   static void addTurretEditRow(Table var0, List<TextField[]> var1, String var2, String var3, String var4, Runnable var5, String var6, String var7) {
      Table var8 = var0.table().get();
      TextField var9 = new TextField(var6);
      var9.setMessageText(var2);
      var8.add(var9).width(160.0F).height(32.0F).padRight(6.0F);
      TextField var10 = new TextField(var7);
      var10.setMessageText(var3);
      var8.add(var10).width(130.0F).height(32.0F).padRight(6.0F);
      var8.add(var4).width(70.0F).padRight(6.0F);
      TextField[] var11 = new TextField[]{var9, var10};
      var1.add(var11);
      B.button(var8, "−", "Remove", () -> {
         var1.remove(var11);
         var8.remove();
         var5.run();
      }, 36.0F, 32.0F);
      var9.setProgrammaticChangeEvents(true);
      var9.changed(() -> var5.run());
      var10.setProgrammaticChangeEvents(true);
      var10.changed(() -> var5.run());
      var0.row();
   }

   public static void syncTurretConsData(JsonValue var0, List<String[]> var1, List<String[]> var2, List<String[]> var3, String var4) {
      JsonValue var5 = var0.get("consume");
      if (var5 == null) {
         var5 = new JsonValue(ValueType.object);
         var0.addChild("consume", var5);
      }

      if (true) {
         var5.remove("items");
         JsonValue var6 = new JsonValue(ValueType.array);

         for (String[] var8 : var1) {
            if (!var8[0].isEmpty()) {
               long var9 = 1L;

               try {
                  var9 = Long.parseLong(var8[1]);
               } catch (Exception var24) {
               }

               JsonValue var11 = new JsonValue(ValueType.object);
               var11.addChild("item", new JsonValue(var8[0]));
               var11.addChild("amount", new JsonValue(var9));
               var6.addChild(var11);
            }
         }

         if (var6.child != null) {
            var5.addChild("items", var6);
         }

         var5.remove("power");
         if (var4 != null && !var4.isEmpty()) {
            try {
               var5.addChild("power", new JsonValue((double)Float.parseFloat(var4)));
            } catch (Exception var23) {
            }
         }

         var5.remove("liquids");
         JsonValue var25 = new JsonValue(ValueType.array);

         for (String[] var28 : var2) {
            if (!var28[0].isEmpty()) {
               long var10 = 1L;

               try {
                  var10 = Long.parseLong(var28[1]);
               } catch (Exception var22) {
               }

               JsonValue var12 = new JsonValue(ValueType.object);
               var12.addChild("liquid", new JsonValue(var28[0]));
               var12.addChild("amount", new JsonValue(var10));
               var25.addChild(var12);
            }
         }

         if (var25.child != null) {
            var5.addChild("liquids", var25);
         }
      }

      var5.remove("itemsBoost");
      var5.remove("liquidsBoost");
      JsonValue var27 = new JsonValue(ValueType.array);
      JsonValue var29 = new JsonValue(ValueType.array);
      String[] var30 = new String[]{"water", "slag", "oil", "cryofluid", "neoplasm", "arkycite", "ozone", "hydrogen", "nitrogen", "cyanogen"};

      for (String[] var33 : var3) {
         if (!var33[0].isEmpty()) {
            long var13 = 1L;

            try {
               var13 = Long.parseLong(var33[1]);
            } catch (Exception var21) {
            }

            JsonValue var15 = new JsonValue(ValueType.object);
            boolean var16 = false;

            for (String var20 : var30) {
               if (var20.equals(var33[0])) {
                  var16 = true;
                  break;
               }
            }

            if (var16) {
               var15.addChild("liquid", new JsonValue(var33[0]));
               var15.addChild("amount", new JsonValue(var13));
               var29.addChild(var15);
            } else {
               var15.addChild("item", new JsonValue(var33[0]));
               var15.addChild("amount", new JsonValue(var13));
               var27.addChild(var15);
            }
         }
      }

      if (var27.child != null) {
         var5.addChild("itemsBoost", var27);
      }

      if (var29.child != null) {
         var5.addChild("liquidsBoost", var29);
      }

      boolean var32 = var5.has("items") || var5.has("power") || var5.has("liquids") || var5.has("itemsBoost") || var5.has("liquidsBoost");
      if (!var32) {
         var0.remove("consume");
      }
   }

   static void syncTurretConsRoot() {
      ArrayList var0 = new ArrayList();
      ArrayList var5 = new ArrayList();
      String powerTxt = "";

      if (turretConsBasicEditable) {
         for (TextField[] var2 : turretConsRows) {
            var0.add(new String[]{var2[0].getText().trim(), var2[1].getText().trim()});
         }
         for (TextField[] var3 : turretLiqRows) {
            var5.add(new String[]{var3[0].getText().trim(), var3[1].getText().trim()});
         }
         powerTxt = turretPowerTf != null ? turretPowerTf.getText().trim() : "";
      } else {
         // 基本消耗编辑器不在本界面：原样读出已有 consume，boost 同步时保留不丢
         JsonValue c = root.get("consume");
         if (c != null) {
            JsonValue items = c.get("items");
            if (items != null) for (JsonValue e = items.child; e != null; e = e.next) {
               var0.add(new String[]{e.getString("item", ""), String.valueOf(e.getLong("amount", 1L))});
            }
            JsonValue liqs = c.get("liquids");
            if (liqs != null) for (JsonValue e = liqs.child; e != null; e = e.next) {
               var5.add(new String[]{e.getString("liquid", ""), String.valueOf(e.getLong("amount", 1L))});
            }
            if (c.has("power")) powerTxt = String.valueOf(c.getFloat("power", 0f));
         }
      }

      ArrayList var7 = new ArrayList();
      for (TextField[] var4 : turretBoostRows) {
         var7.add(new String[]{var4[0].getText().trim(), var4[1].getText().trim()});
      }

      syncTurretConsData(root, var0, var5, var7, powerTxt);
   }


   private static Texture loadPartTex(String var0) {
      try {
         Path var1 = findSpriteFile(var0);
         if (var1 != null) {
            return new Texture(new Pixmap(var1.toString()));
         }
      } catch (Throwable var3) {
      }

      try {
         Pixmap var4 = PaintUI.vanillaPixmap(var0);
         if (var4 != null) {
            return new Texture(var4);
         }
      } catch (Throwable var2) {
      }

      return null;
   }

   /** 炮塔判定：与 show / renderParts / renderTexLayers 的判定式一致，集中一处避免漂移 */
   private static boolean isTurretContent() {
      return folderName != null && folderName.contains("block")
         && root.getString("type", "").toLowerCase().contains("turret");
   }

   /** 钻头判定：文件夹在 blocks 且 type 含 "drill"（与 show / renderDrillTex / AnimEditUI.isDrill 一致）。 */
   private static boolean isDrillContent() {
      return folderName != null && folderName.contains("block")
         && root.getString("type", "").toLowerCase().contains("drill");
   }

   /** 当前文件是不是矿物（OreBlock）：贴图走 &lt;name&gt;1/2/3 三变体，且画法=覆盖地面、被建筑覆盖。 */
   static boolean isOreContent() {
      // 11/19 修：原来的 contains("oreblock") 会把 CoreBlock 也判成矿物
      // （"coreblock".contains("oreblock") 为真），核心预览因此走矿物三变体/覆盖地面流程。
      return folderName != null && folderName.contains("block")
         && BlockSpriteGroups.isOreType(root.getString("type", ""));
   }

   /** 液体/气体判定（与页面里 varLiquid 同一口径：type 为 liquid 或光照版 newtest.LumLiquid）。 */
   static boolean isLiquidContent() {
      String t = root == null ? "" : root.getString("type", "");
      return "liquid".equals(t) || "newtest.LumLiquid".equals(t);
   }

   /** 水面类方块判定：blocks 目录，且 isWaterFloor（type 为 floor/旧 shallowliquid，标记 shallow 或 isLiquid）。 */
   static boolean isWaterFloorContent() {
      if (folderName == null || !folderName.contains("block")) return false;
      return isWaterFloor(root);
   }

   /** 质量驱动器判定（blocks 目录，type 含 massdriver）。 */
   private static boolean isMassDriverContent() {
      return folderName != null && folderName.contains("block")
         && root.getString("type", "").toLowerCase().contains("massdriver");
   }

   /**
    * 方块/炮塔判定（blocks 目录）。
    * 与「单位(units)」区分开：单位有引擎真实的 hitSize 碰撞体字段，方块没有（方块真实占地是 size），
    * 所以「清理遗留 hitSize」这类操作必须用本判定，不能用 !isBallBullet()（那会把单位的 hitSize 也删掉）。
    */
   private static boolean isBlockContent() {
      return folderName != null && folderName.contains("block");
   }

   /**
    * 项目贴图统一落盘目录：sprites/&lt;folderName 末段&gt;/，即 findSpriteFile/findSpriteIn 的第一查找位。
    * 旧代码 quickVanillaPart / importPartFile 写 sprites/ 根目录，genBlankBase 写子目录；
    * 子目录一旦已有旧灰块，findSpriteIn 永远先命中它，示例贴图写进根目录也看不见（"底座没按示例生成"根因）。
    */
   public static Path spriteOutDir() {
      return spriteDirBySub(ModManager.projectRoot(mod), spriteSubDir());
   }

   /** 纯函数版（可单测）：项目根 + folderName/folder 路径 → 贴图目录，不依赖编辑器静态状态 */
   public static Path spriteOutDir(Path projectRoot, String folder) {
      Path dir = projectRoot.resolve("sprites");
      String sub = spriteSubDirOf(folder);
      return sub == null || sub.isEmpty() ? dir : dir.resolve(sub);
   }

   /**
    * 地板族专用落盘目录（11/14）：spriteOutDir 会把 "blocks/environment" 按末段压平成
    * "environment"（那是普通子目录的既定约定，Q2/Q3/Q4 单测在守它），但地板族的
    * "blocks/environment" 是【明确子路径】—— 压平后贴图会落到 main 图集页（FloorRenderer
    * 改画 env-error），还会和 sprites/blocks/ 里的编辑稿变成同名 region 的两份文件
    * （打包顺序决定谁生效），用户看到的就是「矿物编辑了贴图却不生效」。
    * 这里只在子路径确实带 '/' 时按完整路径落盘，普通子目录行为不变。
    */
   public static Path spriteOutDirBySub(Path projectRoot, String folder) {
      String f = folder == null ? "" : folder.replace('\\', '/').trim();
      return f.contains("/") ? spriteDirBySub(projectRoot, f) : spriteOutDir(projectRoot, f);
   }

   /** 纯函数（可单测）：项目根 + 明确子路径（可含 '/'，如 blocks/environment）→ 贴图目录。
    *  只给「已经拿到子路径」的调用用（如 ensureEnvVariantTex / ensureWaterFloorTex），
    *  与 spriteOutDir(projectRoot, folder) 的区别：那条会把 folder 路径按「取末段」压平，
    *  会把 blocks/environment 压成 environment。 */
   public static Path spriteDirBySub(Path projectRoot, String sub) {
      Path dir = projectRoot.resolve("sprites");
      if (sub == null || sub.isEmpty()) {
         return dir;
      }
      return dir.resolve(sub.replace('\\', '/'));
   }

   /** 把原版 region 复制成项目贴图（suffix=""→主体/炮管，"-base"→底座）。 */
   // 底座（固定）行：紧跟主体贴图行（用户 11/6 要求）。
   // 11/7 修「没有底座预览显示，显示不完全」：
   //  - 无 -base 文件时不再只画一个「—」，而是画一张可见的占位预览（灰底 + 明确状态），
   //    与主体贴图行一样始终有一块缩略图；
   //  - 原来是「缩略图 + 4 示例 + 文件名 + 状态 + 3 按钮」全挤一行，长文件名把按钮压到重叠，
   //    现拆成两行：第一行=预览+名称+状态，第二行=示例按钮组+空白/导入/编辑。
   private static void renderBaseRow(Table var0) {
      String cn = contentName();
      String fn = cn + "-base";
      Path p = findSpriteFile(fn);
      boolean exists = p != null;
      Table row = var0.table().get();
      if (exists) {
         addTexFresh(row, fn, 56.0F);
      } else {
         addBasePlaceholder(row, 56.0F);
      }
      row.add("[gold]底座（固定）[]").left().width(96.0F).padRight(8.0F);
      row.add(fn + ".png").left().width(190.0F).padRight(8.0F);
      // 底座尺寸必须与占地一致：原版 block-<n> = n×32 px，引擎按原始像素绘制不缩放。
      // 这里直接读实际贴图像素尺寸与需求值（size×32）比对，不一致就红色标出，避免底座只盖住部分占地。
      int need = Math.max(1, blockSize()) * 32;
      int[] actual = basePixSize(p);
      String sizeTxt;
      if (!exists) {
         sizeTxt = "[gray]未导入（下方点「示例」生成）[]";
      } else if (actual == null) {
         sizeTxt = "[green]已有[]";
      } else if (actual[0] == need && actual[1] == need) {
         sizeTxt = "[green]已有 " + actual[0] + "×" + actual[1] + "（与占地一致）[]";
      } else {
         sizeTxt = "[red]已有 " + actual[0] + "×" + actual[1] + "，应为 " + need + "×" + need
            + "（占地 " + blockSize() + "×" + blockSize() + "）[]";
      }
      row.add(sizeTxt).left().width(300.0F);
      var0.row();
      // 示例底座：复制原版 block-<n> 贴图（与游玩一致）。
      // 【11/7 修复】按钮不再给 1~4 固定档位——底座必须等于当前方块占地的 n×32 px，
      // 引擎 Draw.rect(base,x,y) 按原始像素画、不缩放，给小了会只盖住部分格子。
      Table btns = var0.table().get();
      int cur = Math.max(1, blockSize());
      B.button(btns, "示例·按占地 " + cur + "x" + cur, "Sample " + cur + "x" + cur,
         () -> genSampleBase(fn, cur), 118.0F, 32.0F).padRight(4.0F);
      B.button(btns, "空白", "Blank", () -> genBlankBase(fn), 62.0F, 32.0F).padRight(4.0F);
      B.button(btns, "导入", "Import", () -> importPartFile(fn), 70.0F, 32.0F).padRight(4.0F);
      B.button(btns, "编辑", "Edit", () -> PaintUI.showGeneric(mod, fn, ContentPreviewUI::refreshAndReopen), 66.0F, 32.0F);
      var0.row();
   }

   /** 读取底座贴图的实际像素尺寸；文件不存在或读不出返回 null。 */
   private static int[] basePixSize(Path p) {
      if (p == null) return null;
      try {
         Pixmap pm = new Pixmap(new Fi(p.toFile()));
         int[] r = new int[]{pm.getWidth(), pm.getHeight()};
         pm.dispose();
         return r;
      } catch (Throwable t) {
         return null;
      }
   }

   /** 无 -base 贴图时的可见占位预览：深灰底 + 浅灰边框，明确表示「尚未导入」，不再是一个空「—」。 */
   private static void addBasePlaceholder(Table var0, float size) {
      try {
         int s = (int) size;
         Pixmap pm = new Pixmap(s, s);
         pm.fill(Color.rgba8888(0.18F, 0.18F, 0.18F, 1.0F));
         int border = Color.rgba8888(0.45F, 0.45F, 0.45F, 1.0F);
         for (int i = 0; i < s; i++) {
            pm.set(i, 0, border); pm.set(i, s - 1, border);
            pm.set(0, i, border); pm.set(s - 1, i, border);
         }
         var0.add(new Image(new TextureRegion(new Texture(pm)))).size(size, size).padRight(8.0F);
         pm.dispose();
      } catch (Throwable ignored) {
         var0.add("[lightgray]未导入[]").size(size, size).padRight(8.0F);
      }
   }

   // 生成炮塔底座空白贴图：边长 = block size × 32（size:2 → 64×64），不再写死 32×32（那是 1×1）。
   // 浅灰底，可直接在画图里改；"空白"按钮专用，示例贴图请用上方 4 个示例按钮。
   private static void genBlankBase(String name) {
      try {
         Path dir = spriteOutDir();
         Files.createDirectories(dir);
         Path out = dir.resolve(name + ".png");
         int s = Math.max(1, blockSize()) * 32;
         Pixmap pm = new Pixmap(s, s);
         pm.fill(Color.rgba8888(0.45F, 0.45F, 0.45F, 1.0F));
         PixmapIO.writePng(new Fi(out.toFile()), pm);
         pm.dispose();
         save();
         Vars.ui.showInfoToast("已生成空白底座 " + name + ".png（" + s + "×" + s + "，按方块 size=" + blockSize() + "）", 2.0F);
         refreshAndReopen();   // 重建主预览，让底座立刻画在主体下方（不只刷新底座行缩略图）
      } catch (Exception e) {
         Vars.ui.showInfoToast("生成失败: " + e, 3.0F);
      }
   }

   /** 当前方块占地格数 size（json "size"，默认1）。炮塔/方块贴图边长 = size×32。 */
   static int blockSize() {
      try { return Math.max(1, root.getInt("size", 1)); } catch (Throwable t) { return 1; }
   }

   // 生成示例底座：复制原版 block-<n> 贴图（与游玩一致）。
   // 依据 DrawTurret.load（javap 实证）：原版炮塔无 -base 时回退使用 basePrefix+"block-"+size（即 block-<n>），
   // 故复制 block-<n> 即为"符合原版底座贴图"。
   // 【11/7 修复】底座必须与方块真实占地一致：
   //  ① 原版 block-<n> 尺寸 = n×32 px（atlas 实证：block-1=32²、block-2=64²、block-3=96²、block-4=128²），
   //     引擎用 Draw.rect(base,x,y) 按原始像素绘制、1世界单位=4贴图像素(1格=32px)，故 n×32 px 正好铺满 n×n 占地；
   //  ② 原版 atlas 无 block-5 及以上（size=5 的原版方块各有自己的 -base 贴图，如 large-payload-mass-driver-base 160²），
   //     故 n≥5 时用原版 block-1 放大到 n×32 px —— 仍是原版像素与风格，且尺寸正好匹配占地。
   private static void genSampleBase(String name, int n) {
      try {
         int sz = Math.max(1, n);
         int side = sz * 32;
         boolean ok;
         String src;
         if (sz <= 4) {
            src = "block-" + sz;
            ok = PaintUI.importVanillaToProject(src, mod, -1, -1, spriteSubDir(), name);   // 原样复制，不缩放
         } else {
            src = "block-1 放大";
            ok = PaintUI.importVanillaToProject("block-1", mod, side, side, spriteSubDir(), name);
         }
         if (ok) {
            save();
            Vars.ui.showInfoToast("已按原版底座生成 " + name + ".png（" + src + "，" + side + "×" + side
               + "，与占地 " + sz + "×" + sz + " 一致）", 2.0F);
            refreshAndReopen();
            return;
         }
         genSampleBaseFallback(name, sz);   // 兜底：原版贴图读取失败时程序画一个原版风格底座
      } catch (Exception e) {
         try { genSampleBaseFallback(name, Math.max(1, n)); } catch (Exception ignored) {}
         Vars.ui.showInfoToast("生成失败: " + e, 3.0F);
      }
   }

   // 兜底：原版 atlas 找不到 block-<n> 时，程序绘制一个原版风格的扁平平台（中灰台面+略深外圈+中心转轴）。
   private static void genSampleBaseFallback(String name, int n) {
      try {
         Path dir = spriteOutDir();
         Files.createDirectories(dir);
         Path out = dir.resolve(name + ".png");
         int s = Math.max(1, n) * 32;
         Pixmap pm = new Pixmap(s, s);
         int ground = Color.rgba8888(0.36F, 0.37F, 0.40F, 1.0F);   // 台面底色（原版 block-<n> 风格）
         int rim = Color.rgba8888(0.22F, 0.23F, 0.26F, 1.0F);      // 外圈暗边
         int pivot = Color.rgba8888(0.55F, 0.56F, 0.59F, 1.0F);    // 中心转轴
         pm.fill(ground);
         int b = Math.max(2, s / 16);                              // 边宽
         pm.drawRect(0, 0, s, s, rim);
         int pr = Math.max(2, s / 10);                              // 转轴半径
         pm.fillCircle(s / 2, s / 2, pr, pivot);
         PixmapIO.writePng(new Fi(out.toFile()), pm);
         pm.dispose();
         save();
         Vars.ui.showInfoToast("已生成示例底座(兜底) " + name + ".png（" + n + "x" + n + "，" + s + "x" + s + "）", 2.0F);
         refreshAndReopen();
      } catch (Exception e) {
         Vars.ui.showInfoToast("生成失败: " + e, 3.0F);
      }
   }


   // +层后立即生成 32×32 占位贴图到 sprites/<子目录>/<nm>.png；已存在则不覆盖（用户资产）。
   // 注意：addTex / addTexImage 都会先查 Core.atlas —— 旧注释「不依赖 atlas」与代码不符；
   // 因此层行/部件行缩略图一律走 addTexFresh（磁盘优先），否则上一次打包留下的旧 region 会遮蔽新图。
   static void genBlankLayerSprite(String nm) {
      try {
         Path dir = spriteOutDir();
         Files.createDirectories(dir);
         Path out = dir.resolve(nm + ".png");
         if (Files.exists(out)) return;
         Pixmap pm = new Pixmap(32, 32);
         pm.fill(Color.rgba8888(0.45F, 0.45F, 0.45F, 1.0F));
         PixmapIO.writePng(new Fi(out.toFile()), pm);
         pm.dispose();
      } catch (Exception e) {
         Vars.ui.showInfoToast("生成层占位图失败: " + e, 3.0F);
      }
   }

   /**
    * 炮管贴图的独立文件名。引擎事实（javap）：DrawTurret.load() 用 &lt;name&gt;-top 找 top；
    * DrawTurret.drawTurret() 先画 block.region，再画 this.top，两者都随 drawrot 旋转。
    * 原版 atlas 里确实存在炮塔专用 -top（如 wave-top 36x18 / sublimate-top 12x36），
    * 因此「专用武器贴图」= &lt;内容名&gt;-top.png，与主体 &lt;内容名&gt;.png 分开，互不覆盖。
    */
   public static String barrelTexName(String contentName) {
      return contentName + "-top";
   }

   /**
    * 可注入落盘（可单测）：把原版炮管示例写成 &lt;内容名&gt;-top.png。
    * 只写炮管层、绝不碰主体 &lt;内容名&gt;.png；目录复用 spriteOutDir，保证 findSpriteIn 立刻能找到。
    */
   /**
    * 生成「炮管分贴图」<name>-top.png —— 只放【一根】炮管（原版 duo-barrel-r，亮铜右炮管）。
    *
    * 11/7 用户要求：「炮管及镜像，也是分贴图的一个」「只需要默认生成一个武器分贴图即可，
    * 另一个应该关于 Y 轴对称」⇒ 和单位武器镜像同一套：只生成一张源贴图，镜像份由分贴图
    * 列表里的 BUILTIN_MIRROR 记录（mirror=true）在绘制时关于 Y 轴翻转得到，不另生成文件。
    *
    * 11/7 晚修正「炮管武器颜色不正确，不是原版双管的武器」（官方 spriting 文档 + atlas 像素实证）：
    *  - 原版 turret shading 光源在右：左炮管暗铜 #8F665B、右炮管亮铜 #C9A58F（atlas 实测 #C8A58F）；
    *  - 旧实现复制暗铜左炮管再翻转 ⇒ 右炮管也成了暗铜，与原版 duo 不一致；
    *  - 现改为复制【亮铜右炮管】作源图，镜像层翻转成左炮管后再乘 tint=b69ea2
    *    （暗/亮的比例 ≈ 143/200, 102/165, 91/143）⇒ 一暗一亮，与原版完全一致，仍只存一张源贴图。
    *
    * 原版实证（javap + atlas 导出 + 像素 bbox）：
    *  - duo 主体 26x28 【不含炮管】（不透明像素 bbox y=7..27，上半部是空的）；
    *  - 两根炮管是 atlas 里的 duo-barrel-l / duo-barrel-r（各 26x26 整画布对齐的透明层，
    *    bbox 分别 x=0..11 / x=16..24、y=0..17），由 RegionPart(under=true) 绘制；
    *  - 更早这里直接把完整 duo 塔身写成 -top ⇒ 引擎会在主体之上再叠一个塔身（明显错误）。
    * 旧内容磁盘上已存在的「l+r 合成双管」-top.png 不会被覆盖（用户资产），
    * 那种情况下 barrel 与 mirror 两条记录画出来仍是同一张左右对称图，视觉与原版一致。
    */
   public static boolean writeBarrelTex(Path projectRoot, String folder, String vanilla, String contentName) {
      try {
         Path dir = spriteOutDir(projectRoot, folder);
         Path out = dir.resolve(barrelTexName(contentName) + ".png");
         // 与 genBlankLayerSprite 同约定：已存在则不覆盖，避免用户再次点击毁掉自己画好的炮管贴图。
         // 唯一例外：上一版本工具自己生成的「单根暗铜左炮管」默认图（用户反馈颜色不对）——
         // 像素签名精确命中才备份后重写，任何用户画过/导入过的图一律不动。
         if (Files.isRegularFile(out)) {
            if (!isLegacyBarrelTex(out)) return true;
            try {
               Files.copy(out, out.resolveSibling(out.getFileName() + ".bak-legacybarrel"),
                  StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception ignored) {
            }
         }

         Pixmap body = PaintUI.vanillaPixmap(vanilla);
         Pixmap r = PaintUI.vanillaPixmap(vanilla + "-barrel-r");
         Pixmap l = PaintUI.vanillaPixmap(vanilla + "-barrel-l");

         // 画布尺寸跟随主体贴图：引擎 Draw.rect(top, ...) 按 region 原始像素画、不缩放，尺寸必须一致。
         int w = body == null ? 26 : body.getWidth();
         int h = body == null ? 28 : body.getHeight();
         Path main = dir.resolve(contentName + ".png");
         if (Files.isRegularFile(main)) {
            try {
               Pixmap mp = new Pixmap(new Fi(main.toFile()));
               if (mp.getWidth() > 0 && mp.getHeight() > 0) {
                  w = mp.getWidth();
                  h = mp.getHeight();
               }
               mp.dispose();
            } catch (Exception ignored) {
               // 主体贴图损坏或只是占位文件时，回退到原版主体尺寸，不让炮管生成整体失败。
            }
         }
         if (w <= 0 || h <= 0) { w = 26; h = 28; }

         Pixmap src;
         if (r != null) {
            // 只写【亮铜右炮管】；左炮管 = 镜像记录 Y 轴翻转 + tint 压暗，不另存文件。
            src = r;
            r = null;
         } else if (l != null) {
            src = l;   // 极老版本 atlas 没有 -barrel-r 时退回 -barrel-l（形状仍对，颜色由 tint 兜底）
            l = null;
         } else {
            src = body;   // 回退：原版方块没有独立炮管 region 时保持旧行为
            body = null;
         }
         if (l != null) l.dispose();
         if (src == null) return false;

         Pixmap result = (src.getWidth() == w && src.getHeight() == h) ? src : nearestScale(src, w, h);
         Files.createDirectories(dir);
         PixmapIO.writePng(new Fi(out.toFile()), result);
         result.dispose();
         if (result != src) src.dispose();
         if (body != null) body.dispose();
         return Files.isRegularFile(out);
      } catch (Exception e) {
         arc.util.Log.err("[writeBarrelTex] 生成双管炮管贴图失败: " + e);
         return false;
      }
   }

   /**
    * 是否为上一版工具自动生成的「单根暗铜左炮管」-top.png（需要迁移成亮铜右炮管）。
    * 判据用像素签名精确限定，避免误伤用户资产：
    *   · 有 >=30 个不透明像素；
    *   · 不透明像素几乎全是原版暗铜 #8f665b（±8）；
    *   · 全部落在左半边（旧图 bbox x=1..9 / 26 宽），右半边一个不透明像素都没有。
    * Pixmap.get() 的 int 是 RGBA 直读（0xRRGGBBAA）：R 在高 8 位、A 在低 8 位。
    */
   public static boolean isLegacyBarrelTex(Path p) {
      if (p == null || !Files.isRegularFile(p)) return false;
      try {
         Pixmap pm = new Pixmap(new Fi(p.toFile()));
         int w = pm.getWidth(), h = pm.getHeight();
         int opaque = 0, dark = 0, right = 0;
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               int c = pm.get(x, y);
               if ((c & 0xff) < 200) continue;   // alpha
               opaque++;
               int r = (c >>> 24) & 0xff, g = (c >>> 16) & 0xff, b = (c >>> 8) & 0xff;
               if (Math.abs(r - 0x8f) <= 8 && Math.abs(g - 0x66) <= 8 && Math.abs(b - 0x5b) <= 8) dark++;
               if (x >= w / 2) right++;
            }
         }
         pm.dispose();
         return opaque >= 30 && dark >= opaque * 0.7 && right == 0;
      } catch (Throwable t) {
         return false;   // 假 PNG / 损坏文件一律当作用户资产，不覆盖
      }
   }

   /** 打开旧炮塔时调用的迁移：只有命中旧默认图签名才重写，其它情况零改动。 */
   public static boolean migrateLegacyBarrelTex(Path projectRoot, String folder, String contentName) {
      Path top = spriteOutDir(projectRoot, folder).resolve(barrelTexName(contentName) + ".png");
      return isLegacyBarrelTex(top) && writeBarrelTex(projectRoot, folder, "duo", contentName);
   }

   /** 最近邻缩放（保持像素风）：让 -top 与主体同尺寸，避免引擎按原始像素画时错位。 */
   private static Pixmap nearestScale(Pixmap src, int w, int h) {
      Pixmap out = new Pixmap(w, h);
      for (int y = 0; y < h; y++) {
         int sy = Math.min(src.getHeight() - 1, y * src.getHeight() / h);
         for (int x = 0; x < w; x++) {
            int sx = Math.min(src.getWidth() - 1, x * src.getWidth() / w);
            out.set(x, y, src.get(sx, sy));
         }
      }
      return out;
   }

   /**
    * 新建炮塔时连带生成"底座 + 炮管"两个分贴图（纯函数，可单测）。
    *
    * 引擎事实（javap -p + Mindustry.jar 源码双重核实）：
    *  - DrawTurret.load(): base = &lt;name&gt;-base（找不到回退 block-&lt;size&gt;）、top = &lt;name&gt;-top。
    *    两者都是引擎原生的独立 region ⇒ 只要文件命名对，引擎自动认，无需任何 json 字段。
    *  - 原版顺序：base(不旋转，最底) → region(主体) → liquid → top(炮管，主体之上)。
    *    故底座取原版 block-&lt;size&gt;（n×32 px，正好铺满 n×n 占地），炮管取原版 duo 的双管示例。
    *
    * 尺寸规则：底座必须 = 方块占地的 n×32 px（引擎按原始像素绘制、1px=0.25 世界单位）。
    *  - n<=4：原版 atlas 有 block-n（32/64/96/128 px），直接原样复制。
    *  - n>=5：原版无 block-5 及以上，用 block-1 放大到 n×32 px（仍是原版像素与风格，且正好匹配占地）。
    *
    * 另外连带写默认图标 &lt;name&gt;-full.png（= 原版 duo 整块图标，见 TURRET_DEFAULT_ICON）。
    *
    * @return 实际写出的文件数（0=都已存在或失败）
    */
   public static int generateTurretParts(Path projectRoot, String folder, String contentName, int size) {
      int wrote = 0;
      int n = Math.max(1, size);
      int side = n * 32;
      Path dir = spriteOutDir(projectRoot, folder);
      // 底座：<name>-base.png
      Path base = dir.resolve(contentName + "-base.png");
      if (!Files.isRegularFile(base)) {
         // 原版 atlas 有 block-1..block-4（32/64/96/128 px，正好 n×32）；
         // n>=5 原版没有 block-5 及以上 ⇒ 用 block-1 放大到 n×32（仍是原版像素与风格，且正好匹配占地）。
         String src = n <= 4 ? "block-" + n : "block-1";
         if (writeVanillaScaled(projectRoot, folder, src, contentName + "-base", n <= 4 ? -1 : side)) {
            wrote++;
         }
      }
      // 炮管：<name>-top.png（原版 duo 亮铜右炮管，左炮管由镜像分贴图翻转+着色得到）
      // 命中上一版工具自动生成的暗铜左炮管时顺手迁移（写 BarrelTex 会先备份），用户资产不动。
      Path top = dir.resolve(contentName + "-top.png");
      if (!Files.isRegularFile(top) || isLegacyBarrelTex(top)) {
         if (writeBarrelTex(projectRoot, folder, "duo", contentName)) {
            wrote++;
         }
      }
      // 11/29 图标：<name>-full.png = 原版 duo 的整块图标（32×32，block-duo-full）。
      // 炮塔的「默认图标」就是它：编辑器列表 / 图标栏读这张 png，游戏内由 json 的 fullOverride
      // 指到同一张 region（见 ensureTurretIconOverride），三处显示同一张「原版双管」。
      // 只补缺失：用户自己画/框选过的图标不覆盖。
      if (!Files.isRegularFile(IconCropUI.iconFile(projectRoot, contentName))
            && writeTurretDefaultIcon(projectRoot, contentName)) {
         wrote++;
      }
      return wrote;
   }

   /** 炮塔默认图标的原版 region：原版 duo（双管炮）的整块图标。 */
   public static final String TURRET_DEFAULT_ICON = "block-duo-full";

   /**
    * 11/29 写炮塔默认图标（纯函数，可单测）：sprites/&lt;name&gt;-full.png = 原版 block-duo-full 原样复制。
    * 已存在则跳过（不覆盖用户资产）。
    */
   static boolean writeTurretDefaultIcon(Path projectRoot, String contentName) {
      if (projectRoot == null || contentName == null || contentName.isEmpty()) {
         return false;
      }
      try {
         Path icon = IconCropUI.iconFile(projectRoot, contentName);
         if (Files.isRegularFile(icon)) {
            return false;
         }
         Pixmap pm = PaintUI.vanillaPixmap(TURRET_DEFAULT_ICON);
         if (pm == null) {
            return false;
         }
         try {
            Files.createDirectories(icon.getParent());
            PixmapIO.writePng(new Fi(icon.toFile()), pm);
         } finally {
            pm.dispose();
         }
         return true;
      } catch (Exception e) {
         arc.util.Log.err("[writeTurretDefaultIcon] " + contentName + ": " + e);
         return false;
      }
   }

   /**
    * 11/29 炮塔图标自愈（打开旧内容 / 新建内容共用）：
    *  · 缺 &lt;name&gt;-full.png → 补一张原版 duo 整块图标（= 默认图标）；
    *  · 有、且和原版图标不同、且尺寸大于 32×32 → 判定为工具早前「自动合成」出来的旧图标
    *    （112×112 那类总预览截图，含淡色大底座/显影层灰块），先 .bak-icon-&lt;时间戳&gt; 备份再换成原版图标；
    *  · 32×32 的图（用户自己画 / 导入的原版图标）一律不动。
    *
    * @return 是否写了图标文件
    */
   public static boolean ensureTurretIcon(ModState m, String contentName) {
      if (m == null) {
         return false;
      }
      return ensureTurretIconAt(ModManager.projectRoot(m), contentName);
   }

   /** ensureTurretIcon 的纯路径版（可单测，不依赖 ModManager 的全局工程目录）。 */
   public static boolean ensureTurretIconAt(Path rootDir, String contentName) {
      if (rootDir == null || contentName == null || contentName.isEmpty()) {
         return false;
      }
      try {
         Path icon = IconCropUI.iconFile(rootDir, contentName);
         if (!Files.isRegularFile(icon)) {
            return writeTurretDefaultIcon(rootDir, contentName);
         }
         Pixmap van = PaintUI.vanillaPixmap(TURRET_DEFAULT_ICON);
         if (van == null) {
            return false;
         }
         try {
            Pixmap cur = null;
            try {
               cur = new Pixmap(new Fi(icon.toFile()));
               boolean same = cur.getWidth() == van.getWidth() && cur.getHeight() == van.getHeight()
                     && samePixels(cur, van);
               // 原版图标 或 用户自己画的 32×32 小图 → 不碰
               if (same || (cur.getWidth() <= 32 && cur.getHeight() <= 32)) {
                  return false;
               }
            } finally {
               if (cur != null) {
                  cur.dispose();
               }
            }
            // 旧自动合成图标：先备份再换成原版双管图标
            Files.copy(icon, icon.resolveSibling(icon.getFileName() + ".bak-icon-" + System.currentTimeMillis()),
                  StandardCopyOption.REPLACE_EXISTING);
            PixmapIO.writePng(new Fi(icon.toFile()), van);
            return true;
         } finally {
            van.dispose();
         }
      } catch (Throwable t) {
         arc.util.Log.err("[ensureTurretIcon] " + contentName + ": " + t);
         return false;
      }
   }

   /** 两个 Pixmap 尺寸相同前提下逐像素比较（RGBA8888）。 */
   static boolean samePixels(Pixmap a, Pixmap b) {
      if (a == null || b == null || a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
         return false;
      }
      for (int y = 0; y < a.getHeight(); y++) {
         for (int x = 0; x < a.getWidth(); x++) {
            if (a.get(x, y) != b.get(x, y)) {
               return false;
            }
         }
      }
      return true;
   }

   /**
    * 11/29 炮塔的 json 必须写 fullOverride，值 = &lt;name&gt;-full.png 的运行时 region 名。
    *
    * 引擎 UnlockableContent.loadIcon() 的查找链（反编译实证）：
    *   fullOverride → block-&lt;name&gt;-full → &lt;name&gt;-full → &lt;name&gt; → block-&lt;name&gt; → &lt;name&gt;1
    * Mods 会给每个 mod 方块跑 Block.createIcons()，把 drawer 的 icons()（底座 block-&lt;size&gt; +
    * 主体 + 炮管）合成一张 block-&lt;name&gt;-full ⇒ 优先级比 &lt;name&gt;-full 高，
    * 于是编辑器里框选的/默认的 &lt;name&gt;-full.png 在游戏内【永远不生效】，
    * 游戏内图标永远是那张「淡色大底座 + 小炮身」的合成图 —— 这就是「游玩时与预览的图标不一致」。
    * 写上 fullOverride 后，游戏内直接取我们这张 &lt;name&gt;-full.png，两处一致。
    * region 名规则与 AnimWall.atlasNameFor 同一份（modName + "-" + 文件名，文件名已带前缀时不叠加）。
    *
    * @return 是否改动
    */
   public static boolean ensureTurretIconOverride(JsonValue root, String modName, String contentName) {
      if (root == null || contentName == null || contentName.isEmpty()) {
         return false;
      }
      String want = AnimWall.atlasNameFor(modName, contentName + "-full");
      if (want == null || want.isEmpty() || want.equals(root.getString("fullOverride", ""))) {
         return false;
      }
      // arc JsonValue 没有 put(String,String)：沿用 ContentJson.setRootField 的写法
      if (root.has("fullOverride")) {
         root.get("fullOverride").set(want);
      } else {
         root.addChild("fullOverride", new JsonValue(want));
      }
      return true;
   }

   /**
    * 11/8 钻头贴图组（新建钻头 / 老内容补全共用，纯函数，不依赖编辑器静态状态）。
    *
    * 引擎链（已反编译实证）：Block.load() → ContentRegions.loadRegions() 对 Drill 按【文件名】加载 5 个槽位：
    *   &lt;name&gt;          主体（Block.region）
    *   &lt;name&gt;-rotator   旋转钻头（DrillBuild.draw：drawSpinSprite 走 Drawf.spinSprite，否则普通旋转）
    *   &lt;name&gt;-top       顶部覆盖（旋转件之上）
    *   &lt;name&gt;-rim       外延发热（drawRim=true 时 additive 绘制）
    *   &lt;name&gt;-item      中心矿物图标（缺失时回退 drill-item-&lt;size&gt;，原版只有 2/3/4）
    * 缺任何一个 ⇒ Core.atlas.find 返回 atlas 的 48×48 "error" 贴图 —— 进图就是用户说的「贴图显示不完整」。
    *
    * 原版实测尺寸（sprites.aatls）：pneumatic-drill 主体 64×64 / -rotator 58×58 / -top 34×34，无 -rim、无 -item。
    * 所以 -rim 只能自己给：drawRim 打开而原版没有对应 region 时，用【主体贴图派生】一张（alpha×0.55）当发光层，
    * 既保证不出现 error 贴图，也符合「整块发热」的观感；想只要外圈光晕就在 -rim 行导入自己画的贴图。
    *
    * 规则：只补缺失的文件，已存在的（用户画过的）一律不覆盖。
    *
    * @param vanilla 原版钻头 region 前缀（钻头模板 = pneumatic-drill）
    * @param withRim 是否要 -rim（= json 的 drawRim）
    * @return 实际写入的文件数
    */
   public static int generateDrillParts(Path projectRoot, String folder, String contentName, String vanilla, boolean withRim) {
      if (projectRoot == null || contentName == null || contentName.isEmpty()) {
         return 0;
      }
      int wrote = 0;
      String base = (vanilla == null || vanilla.isEmpty()) ? "pneumatic-drill" : vanilla;
      Path dir = spriteOutDir(projectRoot, folder);
      try {
         Files.createDirectories(dir);
      } catch (Exception e) {
         return 0;
      }
      // 主体：<name>.png
      if (!Files.isRegularFile(dir.resolve(contentName + ".png"))
            && writeVanillaScaled(projectRoot, folder, base, contentName, -1)) {
         wrote++;
      }
      // 旋转件 / 顶部：原版钻头模板一定带这两张
      for (String suf : new String[]{"-rotator", "-top"}) {
         if (!Files.isRegularFile(dir.resolve(contentName + suf + ".png"))
               && writeVanillaScaled(projectRoot, folder, base + suf, contentName + suf, -1)) {
            wrote++;
         }
      }
      // 中心矿物图标：原版同名 -item 优先，其次按占地的通用 drill-item-<size>（尺寸差异无所谓，引擎按原像素画）。
      // 只在主体贴图存在时才补：主体都没生成（原版 region 名写错）就没必要留一张孤立的图标贴图。
      if (Files.isRegularFile(dir.resolve(contentName + ".png")) && !Files.isRegularFile(dir.resolve(contentName + "-item.png"))) {
         String src = base + "-item";
         if (PaintUI.vanillaPixmap(src) == null) {
            int size = 2;
            Path bp = dir.resolve(contentName + ".png");
            if (Files.isRegularFile(bp)) {
               try {
                  Pixmap pm = new Pixmap(new Fi(bp.toFile()));
                  size = Math.max(1, Math.min(4, Math.round(pm.getWidth() / 32.0F)));
                  pm.dispose();
               } catch (Exception ignored) {
               }
            }
            src = "drill-item-" + size;
         }
         if (writeVanillaScaled(projectRoot, folder, src, contentName + "-item", -1)) {
            wrote++;
         }
      }
      // 外延发热层：drawRim=true 但没有 -rim 时用主体贴图派生一份（原版只有 blast-drill 自带 -rim）。
      // 不直接复制：把 alpha 压到 ~55%，引擎 additive 叠加时是「整块发热光」而不是整块过曝。
      if (withRim && ensureDrillRim(projectRoot, folder, contentName)) {
         wrote++;
      }
      return wrote;
   }

   /**
    * 11/13 水面方块「颜色 → 贴图」生成（新建 / 打开编辑器自愈 / 改颜色重算 共用，纯函数）。
    *
    * 引擎事实（CFR 反编译 jre\desktop.jar 实证，非猜测）：
    *   · Block.load()：region = Core.atlas.find(name)。
    *   · Floor.load()：variants>0 时 variantRegions[i] = Core.atlas.find(name + (i+1))；variants=0 时 find(name)。
    *     缺 region ⇒ 画 atlas 的 48×48 "error" 图 —— 这就是「水面没有图像，只有花板」。
    *   · Floor 类【没有】color / lightColor 字段：json 里的 color 被引擎当未知字段丢弃
    *     （游戏日志实证 Unknown field 'color' for class 'Floor'），颜色不会自己变成图像。
    *   · MapEditorDialog.rebuildBlockSelection 先用 Core.atlas.isFound(block.uiIcon) 过滤；
    *     uiIcon 来自 UnlockableContent.loadIcon()：block-<name>-ui → <name>-full → <name> → … 全都没有 ⇒ error ⇒
    *     方块【整个不出现在地图编辑器的方块列表里】（这就是第二个症状）。
    *   · 内容 id 与贴图 region 都带 mod 前缀（ContentLoader.transformName = mod.name + "-" + name；
    *     Mods.packSprites 同规则），所以落盘名要用 json 里的 name（如 111111111-shallowliquid），
    *     进图后会被引擎各自补一次前缀，正好对齐。
    *
    * 因此「颜色」必须落成真实 png：<name>1..N（变体瓦片）+ <name>（图标兜底，Floor.icons() 优先用它）。
    *
    * @param force true = 颜色改动后重算。只覆盖「纯色瓦片」（像素颜色种类 ≤ 8，即本方法生成的），
    *              用户自己画/导入的多色贴图不会被覆盖（原图先备份成 .bak-color）。
    * @return 实际写入的文件数
    */
   public static int ensureWaterFloorTex(Path projectRoot, String folder, String contentName, JsonValue r) {
      return ensureWaterFloorTex(projectRoot, folder, contentName, r, false);
   }

   public static int ensureWaterFloorTex(Path projectRoot, String folder, String contentName, JsonValue r, boolean force) {
      if (projectRoot == null || contentName == null || contentName.isEmpty()) {
         return 0;
      }
      Path dir = spriteDirBySub(projectRoot, folder);
      migrateLegacyEnvSprites(projectRoot, contentName, dir);
      try {
         Files.createDirectories(dir);
      } catch (Exception e) {
         return 0;
      }
      int variants = r == null ? 2 : Math.max(0, Math.min(4, r.getInt("variants", 2)));
      // 颜色生成的水面默认挂 water 层（water.frag 只做 0.9 明暗 + 波带 1.2，不覆盖贴图 rgb），
      // 但【只在缺省时补】——用户已经选过别的形态（冷却液/熔渣/矿渣…）就保持原样，不再强制改回 water。
      // 那些层的着色器会把波浪整片刷成引擎常量色（cryofluid.frag: #87d4ed / #ade5f7），这是改不动的顽固色的成因，
      // 面板上已经给了提示；这里强改用户数据才是错的。
      if (r != null && !r.has("cacheLayer")) {
         setField(r, "cacheLayer", "water");
      }
      // 会整片改写 rgb 的层（cryofluid/slag/arkycite/space）不再迁走：那些层现在由「自造波浪」接管
      // （type=AnimWaterFloor 时游戏内会绑到本内容自己的自造层），用户选的形态必须原样保留。
      // 旧 .frag 全局变色方案留下的数据一律删除（它只是给那个自造 shader 读的，留着会误导）。
      if (r != null && r.has("waveColors")) {
         removeField(r, "waveColors");
      }
      // 11/14 水陆「相容性」自愈：液体方块必须自成 blendGroup（原版 pooled-cryofluid / shallow-water 都是）。
      // 否则引擎 Floor.createIcons 第一行 `if (blendGroup != this) return;` 直接放弃生成岸线，
      // 而且 Floor.edges() 会借 blendGroup 那一块的 -edge（以前写 "sand-floor" ⇒ 水陆交界画的是沙子的边）。
      if (r != null && r.has("blendGroup")) {
         removeField(r, "blendGroup");
      }
      Color base = waterColorOf(r);
      Color[] wc = fixWavePalette(r);   // ②暗波纹 ③亮波纹 ④高光：缺就按主色补默认值并写回 json
      // 形态决定遮罩来源 ⇒ 浪线轮廓=该形态原版轮廓（选了冷却液就用 cryofluid 的起伏）。
      String form = r == null ? "water" : r.getString("cacheLayer", "water");
      int wrote = 0;
      int vars = Math.max(1, variants == 0 ? 1 : variants);
      // 静态变体 <name>1..N：即使走动态波浪也照样生成 —— 帧图万一缺失，AnimWaterFloor 会退回
      // Floor 原生静态变体（见 AnimWaterFloor.load），这里保证兜底永远存在，不会画 48×48 error 花板。
      if (variants == 0) {
         wrote += writeWaterTile(dir, contentName, base, wc, 1, force, form);
      } else {
         for (int i = 1; i <= variants; i++) {
            wrote += writeWaterTile(dir, contentName + i, base, wc, i, force, form);
         }
      }
      // 多色水面帧图：把配色烘成 N 帧瓦片 <name>-w{帧}{变体}.png，每一帧把波形整体平移一格。
      // 注意（11/14 核实）：地面网格是烘焙出来的静态网格（FloorRenderer.cacheChunkLayer 只调一次
      // drawBase），所以这些帧并不会逐帧播放 —— 它们只给不同格子/不同变体提供错开的静态相位。
      if (isAnimWaterFloor(r)) {
         int frames = Mathf.clamp(r.getInt("waveFrames", 8), 2, 32);
         for (int f = 1; f <= frames; f++) {
            for (int v = 1; v <= vars; v++) {
               wrote += writeWaterTile(dir, contentName + "-w" + f + v, base, wc, v, force, f - 1, frames, form);
            }
         }
      } else {
         // 关掉动画时把遗留的帧图删掉（只删本方法生成过的纯色帧图，用户自画的不碰）
         deleteAnimFrameTiles(dir, contentName, force);
      }
      // 11/14 岸线柔边 <name>-edge.png：原版液体与陆地交接的柔和过渡全靠它（算法与引擎 Floor.createIcons 一致）。
      wrote += writeWaterEdge(dir, contentName, base, force);
      // 图标兜底 <name>.png：Floor.icons() 用 Core.atlas.find(has(name) ? name : name+"1")，
      // 地图编辑器读 uiIcon/fullIcon，这条链最终都会落到 <name>。
      wrote += writeWaterTile(dir, contentName, base, wc, 1, force, form);
      return wrote;
   }

   /**
    * 生成 {@code <name>-edge.png}：水陆交界处的「岸线柔边」。{@code Floor.drawEdges / drawNonLayer}
    * 只认这一张图（3×3 个 tile，按 tsize 切分），没有它就只能是硬切的方块边。
    *
    * <p>算法与引擎 {@code Floor.createIcons} 完全一致（CFR 反编译实证）：
    * <pre>
    *   if (this.blendGroup != this) return;                 // 不是自成一组 ⇒ 引擎不生成
    *   if (Core.atlas.has(name + "-edge")) return;
    *   PixmapRegion image = packer.get(this.icons()[0]);     // 自己的瓦片
    *   PixmapRegion edge  = packer.get(atlas.find(name + "-edge-stencil", "edge-stencil"));
    *   result.set(x, y, Color.muli(edge.get(x, y), image.get(x % w, y % h)));   // 柔边模板 × 自己的水色
    *   packer.add(environment, name + "-edge", result);
    * </pre>
    * 那条 createIcons 只在**原版内容打包**时跑，mod 内容不走它 ⇒ mod 必须自带这张图。
    * 我们的瓦片是纯底色，所以 {@code image} 就是 {@code base}，逐像素乘一次即可（等价于引擎结果）。
    */
   private static int writeWaterEdge(Path dir, String contentName, Color base, boolean force) {
      if (dir == null || contentName == null || contentName.isEmpty()) {
         return 0;
      }
      Path out = dir.resolve(contentName + "-edge.png");
      boolean exists = Files.isRegularFile(out);
      if (exists && !force) {
         return 0;   // 已经有边图（可能是用户自己画/导入的）就不动；只有配色重烘（force）才覆盖
      }
      Pixmap ste = null;
      Pixmap res = null;
      try {
         ste = PaintUI.vanillaPixmap("edge-stencil");
         if (ste == null) {
            return 0;   // 取不到引擎模板（如 atlas 未就绪）⇒ 不做假图，宁可先没有边
         }
         int w = ste.getWidth();
         int h = ste.getHeight();
         int tile = Color.rgba8888(base.r, base.g, base.b, 1.0f);
         res = new Pixmap(w, h);
         for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
               res.set(x, y, Color.muli(ste.get(x, y), tile));
            }
         }
         if (exists) {
            try {
               Files.copy(out, out.resolveSibling(contentName + "-edge.png.bak-color"),
                  StandardCopyOption.REPLACE_EXISTING);
            } catch (Throwable ignored) {
            }
         }
         PixmapIO.writePng(new Fi(out.toFile()), res);
         return 1;
      } catch (Throwable t) {
         return 0;
      } finally {
         if (ste != null) {
            ste.dispose();
         }
         if (res != null) {
            res.dispose();
         }
      }
   }

   /** 删除 <name>-w{数字}{数字}.png 这类动画帧图（只删「纯色瓦片」，用户自绘的多色图保留）。 */
   private static void deleteAnimFrameTiles(Path dir, String contentName, boolean force) {
      if (dir == null || contentName == null || !Files.isDirectory(dir)) {
         return;
      }
      java.util.regex.Pattern pat = java.util.regex.Pattern.compile(
         java.util.regex.Pattern.quote(contentName) + "-w\\d+\\d+\\.png");
      try (java.util.stream.Stream<Path> st = Files.list(dir)) {
         java.util.List<Path> list = st.filter(Files::isRegularFile).collect(java.util.stream.Collectors.toList());
         for (Path p : list) {
            if (!pat.matcher(p.getFileName().toString()).matches()) {
               continue;
            }
            if (!force && !isPlainColorTile(p)) {
               continue;
            }
            try {
               Files.deleteIfExists(p);
            } catch (Throwable ignored) {
            }
         }
      } catch (Throwable ignored) {
      }
   }

   /**
    * 11/13 环境类（自然地面 Floor / 自然地板 Prop / 自然石墙 StaticWall / 装饰巨石 StaticProp / 蒸汽口 SteamVent）
    * 的「变体贴图」生成 / 自愈：写 &lt;name&gt;1..N（N=json 的 variants）+ &lt;name&gt;（图标兜底）。
    *
    * 引擎事实（CFR 反编译 jre\desktop.jar 实证）：
    *  · Block.load()：variants!=0 → variantRegions[i] = find(name+(i+1))，且 region = variantRegions[0]
    *    ⇒ variants>0 时单独一张 &lt;name&gt;.png 【完全不参与绘制】，缺 &lt;name&gt;1..N 就是 error 花格。
    *    variants==0 → find(name)，一张 &lt;name&gt;.png 就够。
    *  · 只有 variants 这条路是「一张能顶」的；autotile 是 TileBitmask.load(name) 的 47 张（&lt;name&gt;-0..-46），
    *    tilingVariants 是 &lt;name&gt;-tile1..N，StaticWall 另外要 &lt;name&gt;-large —— 那几条路无法用单图糊过去，
    *    所以模板里已把 autotile / tilingVariants 关掉（见 FloorTemplate / StaticWallTemplate 注释）。
    *  · MapEditorDialog.rebuildBlockSelection 用 Core.atlas.isFound(uiIcon) 过滤，
    *    uiIcon 走 loadIcon：block-&lt;name&gt;-ui → &lt;name&gt;-full → &lt;name&gt; → … ⇒ &lt;name&gt;.png 必须存在，
    *    否则这个方块在地图编辑器的方块列表里【整块消失】。
    *
    * 只补缺、不覆盖：已存在的文件（用户画过的）一律跳过。
    * @return 实际写入的文件数
    */
   public static int ensureEnvVariantTex(Path projectRoot, String folder, String contentName, JsonValue r) {
      if (projectRoot == null || contentName == null || contentName.isEmpty() || r == null) {
         return 0;
      }
      String type = r.getString("type", "");
      String base = BlockSpriteGroups.envVanillaBase(type);
      if (base == null) {
         return 0;
      }
      Path dir = spriteDirBySub(projectRoot, folder);
      try {
         Files.createDirectories(dir);
      } catch (Exception e) {
         return 0;
      }
      boolean floorish = BlockSpriteGroups.isFloorishEnvType(type);
      if (floorish) {
         migrateLegacyEnvSprites(projectRoot, contentName, dir);
      }
      int variants = Math.max(0, Math.min(8, r.getInt("variants", 0)));
      int wrote = 0;
      if (variants <= 0) {
         // 单图型（如蒸汽口 variants=0）：引擎只认 <name>
         wrote += writeEnvTile(dir, contentName, base, 0, floorish);
      } else {
         for (int i = 1; i <= variants; i++) {
            wrote += writeEnvTile(dir, contentName + i, base, i, floorish);
         }
         // 图标兜底：Floor.icons()/loadIcon 最终落到 <name>
         wrote += writeEnvTile(dir, contentName, base, 1, floorish);
      }
      return wrote;
   }

   /**
    * 旧工程迁移（11/13）：地板族内容的历史贴图若还躺在 sprites/blocks/（旧路径），
    * 移动到 sprites/blocks/environment/ —— 只有这个路径才被 Mods.getPage() 判为 environment 页，
    * 否则 FloorRenderer 会把它替换成 env-error（"Wrong texture folder"）。
    * <p>只搬「本内容自己的文件」（<name>.png / <name>数字.png）；目标已有同名文件时，
    * 旧文件改名为 .legacy-dup（移出 png 命名空间，避免同一个 region 被两张页各打包一次）。
    * @return 搬动或改名处理的文件数
    */
   public static int migrateLegacyEnvSprites(Path projectRoot, String contentName) {
      if (projectRoot == null) {
         return 0;
      }
      return migrateLegacyEnvSprites(projectRoot, contentName,
         projectRoot.resolve("sprites").resolve("blocks").resolve("environment"));
   }

   /**
    * 同上，显式指定目标目录。目标就是旧目录（sprites/blocks）时直接返回 0 ——
    * 说明调用方本就按旧路径写（如炮塔/钻孔等非地板族，或单测直接传 "blocks"），不能边搬边写。
    */
   public static int migrateLegacyEnvSprites(Path projectRoot, String contentName, Path targetDir) {
      if (projectRoot == null || contentName == null || contentName.isEmpty() || targetDir == null) {
         return 0;
      }
      Path oldDir = projectRoot.resolve("sprites").resolve("blocks");
      Path newDir = targetDir;
      if (newDir.equals(oldDir) || !Files.isDirectory(oldDir)) {
         return 0;
      }
      if (!newDir.getFileName().toString().equals("environment")) {
         return 0;
      }
      int moved = 0;
      try (java.util.stream.Stream<Path> st = Files.list(oldDir)) {
         java.util.List<Path> list = st.filter(Files::isRegularFile).collect(java.util.stream.Collectors.toList());
         for (Path p : list) {
            String fn = p.getFileName().toString();
            if (!fn.toLowerCase().endsWith(".png")) {
               continue;
            }
            String base = fn.substring(0, fn.length() - 4);
            if (!base.equals(contentName) && !base.matches(java.util.regex.Pattern.quote(contentName) + "\\d+")) {
               continue;
            }
            Files.createDirectories(newDir);
            Path target = newDir.resolve(fn);
            try {
               if (!Files.exists(target)) {
                  Files.move(p, target);
                  moved++;
               } else {
                  Path dup = newDir.getParent().resolve(fn + ".legacy-dup");
                  Files.move(p, dup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                  moved++;
               }
            } catch (Exception ignored) {
            }
         }
      } catch (Exception ignored) {
      }
      return moved;
   }

   /** 写一张环境瓦片：源取原版族内编号图（base+idx），没有编号图就退回 base；地面类统一缩到 32×32。 */
   private static int writeEnvTile(Path dir, String fileName, String base, int idx, boolean floorish) {
      Path out = dir.resolve(fileName + ".png");
      if (Files.isRegularFile(out)) {
         return 0;   // 只补缺，绝不覆盖用户贴图
      }
      Pixmap pm = null;
      Pixmap scaled = null;
      try {
         if (idx >= 1) {
            pm = PaintUI.vanillaPixmap(base + idx);
         } else {
            // variants=0（单图型，如蒸汽口）：族名本身在图集里不存在（basalt-vent 只有 basalt-vent1/2），
            // 必须取「族内第一张」，否则取不到图直接返回 0 → 方块没有图标也不会被绘制。
            pm = PaintUI.vanillaPixmap(base + "1");
         }
         if (pm == null) {
            pm = PaintUI.vanillaPixmap(base);
         }
         if (pm == null) {
            return 0;
         }
         if (floorish && (pm.getWidth() != 32 || pm.getHeight() != 32)) {
            scaled = scalePixmapTo(pm, 32, 32);
            pm.dispose();
            pm = null;
            PixmapIO.writePng(new Fi(out.toFile()), scaled);
            return 1;
         }
         PixmapIO.writePng(new Fi(out.toFile()), pm);
         return 1;
      } catch (Throwable t) {
         return 0;
      } finally {
         if (pm != null) pm.dispose();
         if (scaled != null) scaled.dispose();
      }
   }

   /** 最近邻缩放（地面类原版图不是 1 格时压到 32×32，保证一格一图不越界）。 */
   static Pixmap scalePixmapTo(Pixmap src, int w, int h) {
      Pixmap out = new Pixmap(w, h);
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int sx = (int) ((long) x * src.getWidth() / w);
            int sy = (int) ((long) y * src.getHeight() / h);
            out.set(x, y, src.get(sx, sy));
         }
      }
      return out;
   }

   /** 水面颜色：json 的 color → 取不到就用原版水液体的颜色 → 再兜底一个默认蓝。 */
   public static Color waterColorOf(JsonValue r) {
      String s = r == null ? null : r.getString("color", "");
      if (s != null && !s.trim().isEmpty()) {
         try {
            return Color.valueOf(s.trim());
         } catch (Throwable ignored) {
         }
      }
      try {
         return mindustry.content.Liquids.water.color.cpy();
      } catch (Throwable ignored) {
      }
      return new Color(0.35F, 0.42F, 0.72F, 1.0F);
   }

   /**
    * 波浪三档配色：json 里有就用 json 的（=用户独立调过的），没有就按主色给一个能明显区分档次的默认值并写回 json。
    * 写回之后这三档就与主色脱钩 —— 改主色不会再把它们带跑（这正是旧方案「随主体颜色变」的要害）。
    * @param mul 相对主色的默认倍率：浪谷 0.62（压暗）、浪线 1.18（提亮）、浪尖 1.55（接近泡沫白）
    */
   public static Color waveColorOf(JsonValue r, String field, Color base, float mul) {
      String s = r == null ? "" : r.getString(field, "");
      if (s != null && s.trim().length() >= 6) {
         try {
            return Color.valueOf(s.trim());
         } catch (Throwable ignored) {
         }
      }
      Color c = new Color(Mathf.clamp(base.r * mul), Mathf.clamp(base.g * mul), Mathf.clamp(base.b * mul), 1.0F);
      if (r != null) {
         setField(r, field, hexOf(c));
      }
      return c;
   }

   /** 主色 + 三档波浪色，缺的补齐（一次性把默认值固化进 json）。 */
   private static Color[] fixWavePalette(JsonValue r) {
      Color base = waterColorOf(r);
      return new Color[]{waveColorOf(r, WAVE_DARK, base, 0.62F),
         waveColorOf(r, WAVE_BRIGHT, base, 1.18F),
         waveColorOf(r, WAVE_HI, base, 1.55F)};
   }

   /** 颜色 → "rrggbb"：截断取整，和 Pixmap/Color.rgba8888 的取整方式一致，
    *  保证「UI 里填的色值 == 贴图里写进去的色值」（回读重算也不会漂 1） 。 */
   private static String hexOf(Color c) {
      return String.format("%02x%02x%02x", (int)(Mathf.clamp(c.r) * 255.0F),
         (int)(Mathf.clamp(c.g) * 255.0F), (int)(Mathf.clamp(c.b) * 255.0F));
   }

   /** 水面方块判定（纯函数版，供新建流程用；编辑器的 isWaterFloorContent 复用同一规则）。 */
   public static boolean isWaterFloor(JsonValue r) {
      if (r == null) return false;
      String t = r.getString("type", "");
      if (!t.equalsIgnoreCase("floor") && !t.equalsIgnoreCase("shallowliquid")
         && !t.equalsIgnoreCase(ANIM_FLOOR_TYPE)) return false;
      return r.getBoolean("shallow", false) || r.getBoolean("isLiquid", false);
   }

   /** 多色动态波浪用的自绘地面类（编译进本工具 jar，打包时注入用户 mod jar）。 */
   public static final String ANIM_FLOOR_TYPE = "newtest.AnimWaterFloor";

   /** 是否启用了「多色动态波浪」（方块自绘逐帧换图，不依赖任何 shader）。 */
   public static boolean isAnimWaterFloor(JsonValue r) {
      return r != null && r.getString("type", "").equalsIgnoreCase(ANIM_FLOOR_TYPE);
   }

   /** 写一张水面瓦片；已存在且不是「纯色瓦片」（用户自绘）时不覆盖。 */
   private static int writeWaterTile(Path dir, String name, Color base, Color[] wc, int variant, boolean force,
      String form) {
      return writeWaterTile(dir, name, base, wc, variant, force, 0, 1, form);
   }

   /** 同上，带动画帧参数：frame = 0..frames-1（帧内把波形整体平移，连续播就是流动的波浪）。 */
   private static int writeWaterTile(Path dir, String name, Color base, Color[] wc, int variant, boolean force,
      int frame, int frames, String form) {
      Path out = dir.resolve(name + ".png");
      boolean exists = Files.isRegularFile(out);
      // 11/14 陈旧派生件自愈（噪声轮廓修复的另一半）：
      // 瓦片现在只该是「① 底色一片」，但上一轮实验烘进去的是「旧浪形 + 旧配色」
      // （实测现网帧图还是 waveBright 铺底 + waveHi 打点的紫底），它们既是纯色瓦片（≤8 色）又跟当前底色不符，
      // 就会被「已存在且没改色 ⇒ 跳过」这条规则永久留在 jar 里 —— 于是新 shader 的噪声轮廓叠在紫底上，看着就是「噪声混乱」。
      // 判据：纯色瓦片 且 不等于当前底色 ⇒ 陈旧派生件，必须按当前配色重烘（.bak-color 备份照旧）。
      // 用户自绘/导入的多色贴图（>8 色）仍然一律不动。
      boolean plain = exists && isPlainColorTile(out);
      boolean stale = plain && !isFlatColorTile(out, base);
      if (exists && !force && !stale) {
         return 0;
      }
      if (exists && !plain) {
         return 0;
      }
      Pixmap pm = null;
      try {
         pm = waterTilePixmap(base, wc, variant, frame, frames, form);
         if (exists) {
            try {
               Files.copy(out, out.resolveSibling(name + ".png.bak-color"), StandardCopyOption.REPLACE_EXISTING);
            } catch (Throwable ignored) {
            }
         }
         PixmapIO.writePng(new Fi(out.toFile()), pm);
         return 1;
      } catch (Throwable t) {
         return 0;
      } finally {
         if (pm != null) {
            pm.dispose();
         }
      }
   }

   /**
    * 生成 32×32 水面瓦片：原版 shallow-water 只当「波形遮罩」用（取它的明暗起伏 = 浪形），
    * 四种颜色全部来自配色，不再由主色连续明暗派生：
    *   底色 base / 浪谷 dark / 浪线 bright / 浪尖高光 hi。
    * 这样每一档颜色都能在 UI 里单改，进图看到的颜色就是这里写进去的颜色（cacheLayer 不能选「整片改写 rgb」
    * 的层：cryofluid/slag/arkycite/space 的 frag 会把波浪刷成引擎常量色；water/tar/mud 只做乘法，normal 无 shader）。
    * <p>遮罩判定：以瓦片最频繁的亮度为主色基准，明显更亮的像素 = 浪线；浪线外侧一圈 = 浪谷（阴影）；
    * 浪线上稀疏的点 = 浪尖高光。取不到原版图时退回正弦分带。
    */
   private static Pixmap waterTilePixmap(Color base, Color[] wc, int variant) {
      return waterTilePixmap(base, wc, variant, 0, 1, "water");
   }

   /**
    * 形态 → 原版贴图 region 名。烘焙时拿它的明暗起伏当波形遮罩 ⇒ 生成的浪线与原版**同一轮廓**。
    *
    * <p>名字是从运行期 atlas 里 dump 出来的真名（不是猜的，devtools/MaskProbe 实测）：
    * 冷却液地面 = {@code pooled-cryofluid}、熔渣 = {@code molten-slag}、矿渣 = {@code arkycite-floor}。
    * 之前写死 {@code shallow-water}（而且用 {@code cryofluid} 这个不存在的名字）—— 所以选了「冷却液」
    * 也还是浅水的正弦条带形状，这就是「没沿用原浅蓝/更浅蓝形态」的原因。
    */
   public static String waveMaskRegion(String form) {
      if (form == null || form.isEmpty()) {
         return "shallow-water";
      }
      if ("cryofluid".equals(form)) {
         return "pooled-cryofluid";
      }
      if ("slag".equals(form)) {
         return "molten-slag";
      }
      if ("arkycite".equals(form)) {
         return "arkycite-floor";
      }
      if ("tar".equals(form)) {
         return "tar";
      }
      if ("mud".equals(form)) {
         return "mud1";
      }
      return "shallow-water";
   }

   /**
    * 烘焙一张 32×32 水面瓦片：**只填 ① 底色**。
    *
    * <p>为什么瓦片不再烘焙波形：原版冷却液地面贴图本身的明暗极扁平（实测 1024 像素只有一两级差），
    * 浪形完全来自 {@code shaders/cryofluid.frag} 的噪声公式。既然自造波浪层已经把那条公式原样搬过来、
    * 只把两条带的颜色换成了 ③④，瓦片就只负责底色，不必也不该再画一遍形 —— 否则两套形叠在一起会脏。
    * 关掉游戏「动态水面」时看不到浪，这与原版一致（原版关闭后同样只剩底色）。
    */
   private static Pixmap waterTilePixmap(Color base, Color[] wc, int variant, int frame, int frames, String form) {
      int s = 32;
      Pixmap pm = new Pixmap(s, s);
      for (int y = 0; y < s; y++) {
         for (int x = 0; x < s; x++) {
            pm.set(x, y, Color.rgba8888(base.r, base.g, base.b, 1.0F));
         }
      }
      return pm;
   }

   /** 贴图是不是「纯色瓦片」（颜色种类 ≤ 8）：本方法生成的瓦片只有几档明暗，
    *  用户手绘/导入的水面贴图颜色远多于 8 种，因此不会被颜色重算覆盖。读不出按 false（=不动）。 */
   public static boolean isPlainColorTile(Path png) {
      Pixmap pm = null;
      try {
         pm = new Pixmap(new Fi(png.toFile()));
         java.util.HashSet<Integer> seen = new java.util.HashSet<>();
         for (int y = 0; y < pm.getHeight(); y++) {
            for (int x = 0; x < pm.getWidth(); x++) {
               seen.add(pm.get(x, y));
               if (seen.size() > 8) {
                  return false;
               }
            }
         }
         return true;
      } catch (Throwable t) {
         return false;
      } finally {
         if (pm != null) {
            pm.dispose();
         }
      }
   }

   /** 瓦片是不是「正好一整片 base 色」（alpha 也须不透明，和水面瓦片写入时一致）。
    *  用来判别陈旧派生件：上一轮实验留下的旧浪形/旧配色一定不等于当前底色。读不出按 false（=当作陈旧，允许重烘）。 */
   public static boolean isFlatColorTile(Path png, Color base) {
      Pixmap pm = null;
      try {
         pm = new Pixmap(new Fi(png.toFile()));
         int want = Color.rgba8888(base.r, base.g, base.b, 1.0F);
         for (int y = 0; y < pm.getHeight(); y++) {
            for (int x = 0; x < pm.getWidth(); x++) {
               if (pm.get(x, y) != want) {
                  return false;
               }
            }
         }
         return true;
      } catch (Throwable t) {
         return false;
      } finally {
         if (pm != null) {
            pm.dispose();
         }
      }
   }

   /**
    * 11/8 矿物贴图组（新建矿物 / 老内容补全共用，纯函数）。
    *
    * 引擎事实（反编译实证）：
    *   · OreBlock 继承 OverlayFloor ⇒ 画在【地面之上、建筑之下】，建筑会盖住矿物 —— 这就是「覆盖地面」。
    *   · Floor.load() 在 variants&gt;0 时按 &lt;name&gt;1 / &lt;name&gt;2 / &lt;name&gt;3 加载变体（不带横杠！），
    *     variantRegions[i] = Core.atlas.find(name + (i+1))；缺图 = 48×48 "error" 贴图。
    *   · Block.icons() 里的 Floor.icons() 用 Core.atlas.find(has(name) ? name : name+"1")，
    *     所以再补一张 &lt;name&gt;.png 当图标（= 变体 1）最稳。
    *   · 原版矿脉图：ore-copper1 / ore-copper2 / ore-copper3（32×32，透明底，只有几颗矿粒）。
    *
    * 规则：只补缺失文件，用户画过的一律不覆盖。
    *
    * @param vanillaBase 原版矿脉 region 前缀（矿物模板 = ore-copper1，末尾数字会被去掉）
    * @param variants    需要几张变体（json 的 variants，矿物默认 3）
    * @return 实际写入的文件数
    */
   public static int generateOreParts(Path projectRoot, String folder, String contentName, String vanillaBase, int variants) {
      if (projectRoot == null || contentName == null || contentName.isEmpty()) {
         return 0;
      }
      int n = Math.max(1, Math.min(3, variants));
      String base = oreVanillaBase(vanillaBase);
      Path dir = spriteOutDirBySub(projectRoot, folder);
      try {
         Files.createDirectories(dir);
      } catch (Exception e) {
         return 0;
      }
      int wrote = 0;
      for (int i = 1; i <= n; i++) {
         String dst = contentName + i;
         if (Files.isRegularFile(dir.resolve(dst + ".png"))) {
            continue;
         }
         // 优先 <前缀>i（ore-copper1..3），其次退回任意 i 号原版矿脉
         boolean ok = writeVanillaScaled(projectRoot, folder, base + i, dst, -1);
         if (!ok) {
            ok = writeVanillaScaled(projectRoot, folder, "ore-copper" + i, dst, -1);
         }
         if (ok) {
            wrote++;
         }
      }
      // 图标/兜底图 <name>.png：
      //   ① 不存在 → 从变体 1 复制一份（Floor.icons() 优先用 name，没有才用 name1）；
      //   ② 存在但【完全不透明】→ 说明是旧模板拿 copper-wall 墙贴图生成的「实体方块图」，
      //      矿物必须透明底才叫「覆盖地面」，这里直接换成变体 1（只动明显不透明这一种，用户画的透明图不碰）。
      Path icon = dir.resolve(contentName + ".png");
      Path v1 = dir.resolve(contentName + "1.png");
      if (Files.isRegularFile(v1)) {
         boolean replace = !Files.isRegularFile(icon);
         if (!replace) {
            // 矿物贴图必须是透明底，不透明的整块图进图就是「盖住地面的灰方块」。
            // 两种判定：① 像素与原版 copper-wall 完全一致（旧模板原封不动复制来的）；
            //          ② 完全不透明（不管有没有 .orig）—— 替换前先把原图备份成 <name>.png.bak-opaque。
            boolean untouchedWall = matchesVanilla(icon, "copper-wall");
            boolean opaque = isOpaquePng(icon);
            if (untouchedWall || opaque) {
               try {
                  Files.copy(icon, icon.resolveSibling(icon.getFileName() + ".bak-opaque"),
                     java.nio.file.StandardCopyOption.REPLACE_EXISTING);
               } catch (Throwable ignored) {
               }
               replace = true;
            }
         }
         if (replace) {
            try {
               Pixmap pm = new Pixmap(new Fi(v1.toFile()));
               PixmapIO.writePng(new Fi(icon.toFile()), pm);
               pm.dispose();
               wrote++;
            } catch (Exception ignored) {
            }
         }
         // 若有被烘焙过的 .orig（编辑器预览的底图只认 .orig），也要一起换成透明矿脉图，
         // 否则「图标已换、预览还是那张灰图」。旧 .orig 先备份。这条独立于 replace：
         // 上一轮可能只换了 .png、.orig 还是旧的（本方法必须能自愈这种情况）。
         Path origIcon = icon.resolveSibling(icon.getFileName() + ".orig");
         if (Files.isRegularFile(origIcon) && isOpaquePng(origIcon) && !isOpaquePng(icon)) {
            try {
               Files.copy(origIcon, origIcon.resolveSibling(origIcon.getFileName() + ".bak-opaque"),
                  java.nio.file.StandardCopyOption.REPLACE_EXISTING);
               Files.copy(icon, origIcon, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
               wrote++;
            } catch (Throwable ignored) {
            }
         }
      }
      return wrote;
   }

   /** 贴图像素是否与原版某个 region 完全一致（用于识别「模板原封不动复制来的灰墙图」）。 */
   public static boolean matchesVanilla(Path png, String region) {
      Pixmap var2 = null;
      try {
         Pixmap var1 = new Pixmap(new Fi(png.toFile()));
         var2 = PaintUI.vanillaPixmap(region);
         if (var2 == null || var1.getWidth() != var2.getWidth() || var1.getHeight() != var2.getHeight()) {
            var1.dispose();
            return false;
         }
         boolean var3 = true;
         outer:
         for (int var4 = 0; var4 < var1.getHeight(); var4++) {
            for (int var5 = 0; var5 < var1.getWidth(); var5++) {
               if (var1.get(var4, var5) != var2.get(var4, var5)) {
                  var3 = false;
                  break outer;
               }
            }
         }
         var1.dispose();
         var2.dispose();
         return var3;
      } catch (Throwable var6) {
         return false;
      }
   }

   /** 贴图是否完全不透明（旧矿物模板 = copper-wall 整块墙图，alpha 全 255）；读不出按 false。 */
   public static boolean isOpaquePng(Path png) {
      try {
         Pixmap pm = new Pixmap(new Fi(png.toFile()));
         boolean opaque = true;
         outer:
         for (int y = 0; y < pm.getHeight(); y++) {
            for (int x = 0; x < pm.getWidth(); x++) {
               if ((pm.get(x, y) & 0xff) < 255) {
                  opaque = false;
                  break outer;
               }
            }
         }
         pm.dispose();
         return opaque;
      } catch (Throwable t) {
         return false;
      }
   }

   /** 原版矿脉 region 前缀：去掉末尾数字（ore-copper1 → ore-copper）；空值回退 ore-copper。 */
   public static String oreVanillaBase(String vanillaBase) {
      String s = (vanillaBase == null || vanillaBase.isEmpty()) ? "ore-copper" : vanillaBase.trim();
      int end = s.length();
      while (end > 0 && Character.isDigit(s.charAt(end - 1))) {
         end--;
      }
      s = s.substring(0, end);
      if (s.endsWith("-")) {
         s = s.substring(0, s.length() - 1);
      }
      return s.isEmpty() ? "ore-copper" : s;
   }

   /** 矿物变体张数上限：原版只有 ore-copper1/2/3 三张可抄，写更多就是缺图（进图 error 方块）。 */
   public static int clampOreVariants(int variants) {
      return Math.max(1, Math.min(3, variants));
   }

   /**
    * 矿物变体文件名（纯函数，供 UI 与单测共用）：名字 + 1/2/3，不带横杠 —— 与 Floor.load() 完全一致。
    */
   public static String[] oreVariantNames(String contentName, int variants) {
      if (contentName == null || contentName.isEmpty()) {
         return new String[0];
      }
      int n = clampOreVariants(variants);
      String[] out = new String[n];
      for (int i = 0; i < n; i++) {
         out[i] = contentName + (i + 1);
      }
      return out;
   }

   /** 当前 json 的 variants（夹在 1..3，缺省 3）。 */
   static int oreVariantCount() {
      int n = 3;
      try {
         n = root.getInt("variants", 3);
      } catch (Throwable ignored) {
      }
      return clampOreVariants(n);
   }

   /**
    * 11/8 矿物「分贴图」区（用户：「铜矿贴图及变体，并入分贴图中，自然生成矿物时会随机挑选分贴图的其中一个」）。
    *
    * 矿物没有「主体贴图 + 叠加层」的结构：Floor.load() 读 &lt;名字&gt;1/2/3 三张互斥变体，
    * 世界生成时每格按坐标随机挑一张 —— 这三张就是矿物的分贴图池，所以行画在这里（与其它内容的分贴图同一位置），
    * 而 texLayers 叠加层对 Floor 没有意义，矿物不提供。
    *
    * 每行：缩略图 + 变体名 + 编辑 / 导入 / 换原版铜矿；另有图标行、整套恢复默认、加/减张数。
    *
    * @return 渲染的行数
    */
   private static int renderOreVariantSection(Table var0) {
      String cn = contentName();
      int n = oreVariantCount();

      Table head = new Table();
      head.add("[#ffd580]矿物变体（分贴图）[]").left().expandX();
      head.add("[lightgray]随机池 " + n + " / 3 张[]").padRight(8.0F);
      var0.add(head).expandX().center().padTop(6.0F);
      var0.row();

      // 11/18 用户要求：在本贴图编辑界面也放「挖掘色块」编辑（= 小地图色块，同一份数据）。
      // 引擎事实（CFR 反编译实证）：
      //   · OreBlock.init() → setup(itemDrop) 执行 mapColor.set(ore.color) ⇒ 矿物的小地图底色就是掉落物品色；
      //     OreBlock 覆写了 createIcons 且不调 super ⇒ Block.createIcons 里「取图标中心像素当 mapColor」那段不会跑；
      //   · 小地图 MinimapRenderer → MapIO.colorFor：不是实体方块、overlay 是 OverlayFloor 且 useColor ⇒ 直接取 overlay.mapColor；
      //   · 钻头 Drill.java:373 画采出物图标 / :324 钻矿粒子都用 dominantItem.color。
      //   ⇒ 「挖掘色」与「小地图色块」是同一份颜色，改掉落物品的 color，两处一起变；json 写 mapColor 无效（init 会被覆盖）。
      // 11/18 用户要求：矿物页不铺说明文字，全部收进页面顶部「帮助」
      // 11/18 四次：色块与「挖掘/小地图色块」同一行，色块在文字正左侧（不再另起一行孤零零居中）
      // 11/18 五改：历史遗留（裸 OreBlock + 该 itemDrop 还留着原版 patch）自动迁移 ——
      // 颜色搬到本矿 oreColor、type 换 newtest.ColorOreBlock、删掉那份 patch，断开与原版物品的全局联系。
      String migrated = ParamEditorUI.migrateOreOwnColor(mod, file);
      if (migrated != null) {
         setJsonString(root, "type", "newtest.ColorOreBlock");
         setJsonString(root, "oreColor", migrated);
         ModMaker.syncToMods(mod);
         Vars.ui.showInfoToast("这个矿原先借用了原版物品的颜色（全局染色），已改成【本矿自有色】" + migrated
            + " 并删掉那份物品补丁：原版铜矿恢复默认色、其它矿不受影响；已重打 mods 里的包，完全退出重开游戏后生效", 5.0F);
      }
      // 11/18 修复：工程里其它残留的「原版物品补丁」（content/items/<名>.json 无 type）一并清掉。
      // 这些补丁会被引擎 patch 到原版 Item 本体上；先按引用关系把颜色搬进各矿的 oreColor，再删文件。
      int cleanedPatches = ParamEditorUI.cleanupAllVanillaItemPatches(mod);
      if (cleanedPatches > 0) {
         try {
            root = new JsonReader().parse(Files.readString(file, StandardCharsets.UTF_8));
         } catch (Throwable ignored) {
         }
         ModMaker.syncToMods(mod);
         Vars.ui.showInfoToast("已清理 " + cleanedPatches + " 份原版物品补丁（补丁色已搬进引用该物品的矿 oreColor，"
            + "原版物品恢复默认色）；已重打 mods 里的包，完全退出重开游戏后生效", 5.0F);
      }
      Table colorBox = new Table();
      renderItemColorRow(colorBox, mod, () -> root == null ? "" : root.getString("itemDrop", ""), "[#ffd580]挖掘/小地图色块[]");
      var0.add(colorBox).expandX().center().padTop(2.0F);
      var0.row();

      String[] names = oreVariantNames(cn, n);
      for (int i = 0; i < names.length; i++) {
         String nm = names[i];
         final int idx = i + 1;
         Table row = new Table();
         addTexFresh(row, nm, 56.0F);
         row.add("[yellow]变体 " + idx + "[]  " + nm + ".png").left().width(215.0F).padRight(6.0F);
         B.button(row, "编辑", "Edit", () -> PaintUI.editSprite(nm, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 40.0F)
            .padRight(4.0F);
         B.button(row, "导入", "Import", () -> importOreVariant(nm), 80.0F, 40.0F).padRight(4.0F);
         B.button(row, "换原版铜矿", "Vanilla", () -> resetOreVariant(nm, idx), 120.0F, 40.0F);
         var0.add(row).expandX().center();
         var0.row();
      }
      // 图标行：Floor.icons() 优先取 <名字>，没有才退 <名字>1；内容一般就是变体 1 的副本。
      Table iconRow = new Table();
      addTexFresh(iconRow, cn, 40.0F);
      iconRow.add("[lightgray]图标[]  " + cn + ".png").left().width(215.0F).padRight(6.0F);
      B.button(iconRow, "编辑", "Edit", () -> PaintUI.editSprite(cn, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 40.0F)
         .padRight(4.0F);
      B.button(iconRow, "= 变体1", "= V1", ContentPreviewUI::copyOreVariantToIcon, 80.0F, 40.0F);
      var0.add(iconRow).expandX().center();
      var0.row();

      Table allRow = new Table();
      B.button(allRow, "整套恢复默认（铜矿三变体）", "Reset All", ContentPreviewUI::resetAllOreVariants, 300.0F, 40.0F);
      var0.add(allRow).expandX().center().padTop(2.0F);
      var0.row();

      // 11/18 用户要求：长说明移入「帮助」，这里不再铺任何提示行
      return names.length + 1;
   }

   /** 变体/图标被覆盖前先留一份，符合「改前备份」纪律。 */
   private static void backupOreSprite(Path png) {
      try {
         if (Files.isRegularFile(png)) {
            Files.copy(png, png.resolveSibling(png.getFileName() + ".bak-variant"), StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (Throwable ignored) {
      }
   }

   /** 导入本地图片替换某张矿物变体（写进 sprites/&lt;子目录&gt;/&lt;变体名&gt;.png，旧图备份）。 */
   private static void importOreVariant(String variantName) {
      try {
         FilePick.pickFile("导入矿物变体贴图 " + variantName + ".png", new String[]{"*.png"}, "图片 (png)", path -> {
            try {
               if (path == null || path.trim().isEmpty()) {
                  return;
               }
               File f = new File(path);
               if (!f.isFile()) {
                  Vars.ui.showInfoToast("未选择文件", 2.0F);
                  return;
               }
               Path dir = spriteOutDir();
               Files.createDirectories(dir);
               Path dst = dir.resolve(variantName + ".png");
               backupOreSprite(dst);
               Files.copy(f.toPath(), dst, StandardCopyOption.REPLACE_EXISTING);
               // 预览/画笔认 .orig（变换底图），一起换掉，否则「换了图界面还是旧的」。
               Path orig = dir.resolve(variantName + ".png.orig");
               if (Files.isRegularFile(orig)) {
                  Files.copy(dst, orig, StandardCopyOption.REPLACE_EXISTING);
               }
               Vars.ui.showInfoToast("已导入 " + f.getName() + " → " + variantName + ".png", 2.5F);
               refreshAndReopen();
            } catch (Throwable t) {
               Vars.ui.showInfoToast("导入失败: " + t, 2.5F);
            }
         });
      } catch (Throwable t) {
         Vars.ui.showInfoToast("导入失败: " + t, 2.5F);
      }
   }

   /** 用原版铜矿的第 idx 张矿脉图覆盖该变体（缺图时也用它补）。 */
   private static void resetOreVariant(String variantName, int idx) {
      try {
         Path dir = spriteOutDir();
         Files.createDirectories(dir);
         Path dst = dir.resolve(variantName + ".png");
         backupOreSprite(dst);
         boolean ok = writeVanillaScaled(ModManager.projectRoot(mod), spriteSubDir(), "ore-copper" + idx, variantName, -1);
         if (!ok) {
            Vars.ui.showInfoToast("取不到原版 ore-copper" + idx + "（矿脉贴图需在游戏内运行）", 2.5F);
            return;
         }
         Path orig = dir.resolve(variantName + ".png.orig");
         if (Files.isRegularFile(orig)) {
            Files.copy(dst, orig, StandardCopyOption.REPLACE_EXISTING);
         }
         Vars.ui.showInfoToast("已用原版 ore-copper" + idx + " 覆盖 " + variantName + ".png", 2.5F);
         refreshAndReopen();
      } catch (Throwable t) {
         Vars.ui.showInfoToast("换原版失败: " + t, 2.5F);
      }
   }

   /** 图标 &lt;名字&gt;.png 直接取变体 1 的像素（引擎 icons() 优先用名字，两者一致最省事）。 */
   private static void copyOreVariantToIcon() {
      try {
         String cn = contentName();
         Path dir = spriteOutDir();
         Path v1 = dir.resolve(cn + "1.png");
         if (!Files.isRegularFile(v1)) {
            Vars.ui.showInfoToast("缺 " + cn + "1.png，先点那一行的「换原版铜矿」", 2.5F);
            return;
         }
         Path icon = dir.resolve(cn + ".png");
         backupOreSprite(icon);
         Files.copy(v1, icon, StandardCopyOption.REPLACE_EXISTING);
         Path orig = dir.resolve(cn + ".png.orig");
         if (Files.isRegularFile(orig)) {
            Files.copy(icon, orig, StandardCopyOption.REPLACE_EXISTING);
         }
         Vars.ui.showInfoToast("图标已同步为变体 1", 2.0F);
         refreshAndReopen();
      } catch (Throwable t) {
         Vars.ui.showInfoToast("同步失败: " + t, 2.5F);
      }
   }

   /** 一键把三张变体 + 图标全部还原成原版铜矿（各自先备份）。 */
   private static void resetAllOreVariants() {
      try {
         String cn = contentName();
         int n = 3;
         try {
            n = Math.max(1, Math.min(3, root.getInt("variants", 3)));
         } catch (Throwable ignored) {
         }
         Path dir = spriteOutDir();
         Files.createDirectories(dir);
         int done = 0;
         for (int i = 1; i <= n; i++) {
            Path dst = dir.resolve(cn + i + ".png");
            backupOreSprite(dst);
            if (writeVanillaScaled(ModManager.projectRoot(mod), spriteSubDir(), "ore-copper" + i, cn + i, -1)) {
               done++;
            }
         }
         Path v1 = dir.resolve(cn + "1.png");
         if (Files.isRegularFile(v1)) {
            Path icon = dir.resolve(cn + ".png");
            backupOreSprite(icon);
            Files.copy(v1, icon, StandardCopyOption.REPLACE_EXISTING);
            done++;
         }
         Vars.ui.showInfoToast(done > 0 ? "已恢复默认铜矿贴图 " + done + " 张（旧图备份为 .bak-variant）" : "恢复失败：取不到原版矿脉贴图",
            done > 0 ? 2.5F : 3.0F);
         refreshAndReopen();
      } catch (Throwable t) {
         Vars.ui.showInfoToast("恢复失败: " + t, 2.5F);
      }
   }

   /**
    * 只补 -rim（外延发热）：由主体贴图派生（保留 RGB、alpha×0.55）。
    * 独立成方法是为了「用户只删了 -rim」时能单独补回，而不连带把 -rotator/-top/-item 一起重建。
    *
    * @return true = 本次真的写了一张
    */
   public static boolean ensureDrillRim(Path projectRoot, String folder, String contentName) {
      if (projectRoot == null || contentName == null || contentName.isEmpty()) {
         return false;
      }
      Path dir = spriteOutDir(projectRoot, folder);
      Path rim = dir.resolve(contentName + "-rim.png");
      Path body = dir.resolve(contentName + ".png");
      if (Files.isRegularFile(rim) || !Files.isRegularFile(body)) {
         return false;
      }
      return writeRimFromBody(body, rim);
   }

   /**
    * 按占地挑一个「尺寸对得上」的原版钻头当贴图来源。
    * 原版 atlas 实测：2 格 pneumatic/mechanical（64/58/34），3 格 laser-drill（96/74/50），4 格 blast/impact（128/90/50）。
    * 尺寸对不上时引擎按原像素绘制、不缩放 ⇒ 旋转件会明显偏小，所以这里按 size 换源而不是硬缩。
    */
   public static String drillVanillaForSize(int size) {
      if (size <= 2) return "pneumatic-drill";
      if (size == 3) return "laser-drill";
      return "blast-drill";
   }

   /** 由主体贴图派生 -rim（外延发热）：保留 RGB，alpha 压到 55%，供引擎 additive 叠加。 */
   private static boolean writeRimFromBody(Path body, Path rim) {
      try {
         Pixmap src = new Pixmap(new Fi(body.toFile()));
         int w = src.getWidth(), h = src.getHeight();
         Pixmap out = new Pixmap(w, h);
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               int c = src.get(x, y);
               int a = c & 0xff;
               out.setRaw(x, y, a == 0 ? 0 : ((c & 0xffffff00) | Math.min(255, Math.round(a * 0.55F))));
            }
         }
         src.dispose();
         Files.createDirectories(rim.getParent());
         PixmapIO.writePng(new Fi(rim.toFile()), out);
         out.dispose();
         return true;
      } catch (Exception e) {
         return false;
      }
   }

   /**
    * 把原版 region 写成项目贴图（可选缩放到 side×side；side<=0 表示原样复制）。
    * 不依赖编辑器静态状态（无 ModState），便于新建流程与单测直接调用。
    */
   private static boolean writeVanillaScaled(Path projectRoot, String folder, String vanilla, String target, int side) {
      try {
         Pixmap pm = PaintUI.vanillaPixmap(vanilla);
         if (pm == null) return false;
         Pixmap out = pm;
         if (side > 0 && (pm.getWidth() != side || pm.getHeight() != side)) {
            out = new Pixmap(side, side);
            for (int y = 0; y < side; y++) {
               int sy = Math.min(pm.getHeight() - 1, y * pm.getHeight() / side);
               for (int x = 0; x < side; x++) {
                  int sx = Math.min(pm.getWidth() - 1, x * pm.getWidth() / side);
                  out.set(x, y, pm.get(sx, sy));
               }
            }
            pm.dispose();
         }
         Path dir = spriteOutDirBySub(projectRoot, folder);
         Files.createDirectories(dir);
         PixmapIO.writePng(new Fi(dir.resolve(target + ".png").toFile()), out);
         out.dispose();
         return true;
      } catch (Exception e) {
         arc.util.Log.err("[generateTurretParts] " + vanilla + " -> " + target + " 失败: " + e);
         return false;
      }
   }

   // 11/8：统领行「生成炮管」按钮已移除——新建炮塔时 writeBarrelTex 已自动生成 <name>-top.png，
   // 老内容在「炮管」行用 编辑/选贴图/导入原版 即可补齐该贴图，按钮无增量价值。

   /** 按原版示例贴图生成底座部件（suffix="-base"）。写入统一子目录，整页刷新让底座缩略图同步更新。 */
   private static void quickVanillaPart(String vanilla, String suffix) {
      try {
         String target = contentName() + suffix;
         // 11/26 核心：-team / -thruster1·2 按 size 出图（与 ensureSpriteGroup 同一套尺寸规则），
         // 否则「导入原版」会在非 3×3 的核心上补回一张小一圈（或大一圈）的图。
         int w = -1, h = -1;
         if (root != null && BlockSpriteGroups.isCoreType(root.getString("type", ""))) {
            int[] wh = BlockSpriteGroups.coreSpriteSize(suffix, root.getInt("size", 3));
            w = wh[0];
            h = wh[1];
         }
         boolean ok = PaintUI.importVanillaToProject(vanilla, mod, w, h, spriteSubDir(), target);
         if (!ok) { Vars.ui.showInfoToast("原版贴图不存在: " + vanilla, 2.0F); return; }
         save();
         Vars.ui.showInfoToast("已按示例生成 " + vanilla + " → " + target + ".png", 2.0F);
         refreshAndReopen();
      } catch (Exception e) { Vars.ui.showInfoToast("失败: " + e, 3.0F); }
   }

   // ======================= 11/12 经济系列：引擎固定贴图槽位 =======================
   /**
    * 按 type 整套补齐引擎按文件名加载的贴图（只补缺、不覆盖用户已画的图）。
    * 新建内容由 ContentUI.doGenerate 调用；打开旧内容由 show() 自愈调用。
    * 返回实际补出的张数。纯文件操作，无 UI 状态依赖。
    */
   public static int ensureSpriteGroup(ModState mod, String sub, String cn, String type) {
      return ensureSpriteGroup(mod, sub, cn, type, null);
   }

   /**
    * 同上，但按内容 json 解析贴图来源（LiquidBridge 需区分 bridge-conduit / phase-conduit 两族）。
    * root 为 null 时退回按 type 判断，行为与旧调用完全一致。
    */
   public static int ensureSpriteGroup(ModState mod, String sub, String cn, String type, JsonValue root) {
      String[] sfx = BlockSpriteGroups.forType(type);
      String vanilla = BlockSpriteGroups.vanillaBaseFor(type, root);
      if (sfx == null || vanilla == null || mod == null || cn == null || cn.isEmpty()) return 0;
      // 11/26 核心：-team 必须与主体同尺寸（n×32），-thruster1/2 按原版 core-shard 比例（n×42 / n×20）。
      // 尺寸取自内容 json 的 size（缺省 3 = 工具核心模板的默认占地）；
      // importVanillaToProject 的 (w,h) > 0 才会缩放，尺寸正好等于原版时是逐像素原样复制。
      boolean core = BlockSpriteGroups.isCoreType(type);
      int coreSize = 3;
      if (core && root != null) {
         try {
            coreSize = Math.max(1, root.getInt("size", 3));
         } catch (Throwable ignored) {
            coreSize = 3;
         }
      }
      Path sd = ModManager.projectRoot(mod).resolve("sprites");
      if (sub != null && !sub.isEmpty()) sd = sd.resolve(sub);
      int n = 0;
      for (String s : sfx) {
         try {
            if (Files.isRegularFile(sd.resolve(cn + s + ".png"))) continue;
            int w = 0, h = 0;
            if (core) {
               int[] wh = BlockSpriteGroups.coreSpriteSize(s, coreSize);
               w = wh[0];
               h = wh[1];
            }
            if (PaintUI.importVanillaToProject(vanilla + BlockSpriteGroups.vanillaSuffix(type, s), mod, w, h, sub, cn + s)) n++;
         } catch (Throwable ignored) {
         }
      }
      return n;
   }

   /**
    * 11/12：修复「默认贴图被纯白占位覆盖 → 缺少边框」。
    *
    * 实证（CFR / atlas 逐像素比对）：StackConveyor 主体图与 -0 状态图顶部原本是
    * 黄绿色边框 (156,182,100)/(206,215,138)，被整块写成纯白 0xFFFFFFFF，
    * 其余像素与原版逐像素一致 ⇒ 游戏里传送带缺上边框。
    *
    * 只把「当前纯白 & 原版非纯白」的像素还原成原版色，其它像素一概不碰；
    * BlockSpriteGroups.isVanillaWhiteOverlay 会在出现任何非白改动（用户创作）时拒绝。
    * 新建与打开旧内容都调用，幂等；返回实际修复的张数。
    */
   public static int repairVanillaWhiteOverlay(ModState mod, String sub, String cn, String type) {
      return repairVanillaWhiteOverlay(mod, sub, cn, type, null);
   }

   /** 同上，按内容 json 解析贴图来源（LiquidBridge 区分 bridge-conduit / phase-conduit）。 */
   public static int repairVanillaWhiteOverlay(ModState mod, String sub, String cn, String type, JsonValue root) {
      String[] sfx = BlockSpriteGroups.forTypeWithMain(type);
      String vanilla = BlockSpriteGroups.vanillaBaseFor(type, root);
      if (sfx == null || vanilla == null || mod == null || cn == null || cn.isEmpty()) return 0;
      Path sd = ModManager.projectRoot(mod).resolve("sprites");
      if (sub != null && !sub.isEmpty()) sd = sd.resolve(sub);
      int repaired = 0;
      for (String s : sfx) {
         Path f = sd.resolve(cn + s + ".png");
         if (!Files.isRegularFile(f)) continue;
         Pixmap cur = null, van = null;
         try {
            cur = new Pixmap(new Fi(f.toFile()));
            van = PaintUI.vanillaPixmap(vanilla + BlockSpriteGroups.vanillaSuffix(type, s));
            if (van == null || van.getWidth() != cur.getWidth() || van.getHeight() != cur.getHeight()) continue;
            int w = cur.getWidth(), h = cur.getHeight();
            int[] a = new int[w * h], b = new int[w * h];
            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  int i = y * w + x;
                  a[i] = cur.get(x, y);
                  b[i] = van.get(x, y);
               }
            }
            if (!BlockSpriteGroups.isVanillaWhiteOverlay(a, b, w, h)) continue;
            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  int i = y * w + x;
                  if (a[i] != b[i]) cur.set(x, y, b[i]);
               }
            }
            PixmapIO.writePng(new Fi(f.toFile()), cur);
            repaired++;
         } catch (Throwable ignored) {
         } finally {
            if (cur != null) { try { cur.dispose(); } catch (Throwable ignored) {} }
            if (van != null) { try { van.dispose(); } catch (Throwable ignored) {} }
         }
      }
      return repaired;
   }

   /**
    * 把这些固定槽位列成可编辑行：缩略图 + 中文用途 + 文件名 + 编辑 / 导入原版。
    * 它们是引擎原生 region（ContentRegions.loadRegions 按名加载），不是 texLayers 合成层，
    * 因此不参与烘焙、也不写进 animSpec —— 只提供「看得到 / 改得了 / 能还原原版」。
    */
   private static int renderBlockSpriteGroup(Table t, String type, JsonValue root) {
      // 11/13 环境类（地面/地板/石墙/装饰/蒸汽口）：槽位不是固定后缀，而是按 variants 走 <名字>1..N，
      // 所以单独一组行（矿物已有「矿物变体（分贴图）」区、水面有颜色区，都不在这里重复）。
      if (!isOreContent() && BlockSpriteGroups.isEnvVariantType(type)) {
         return renderEnvVariantGroup(t, type, root);
      }
      // 11/13 水导管：10 张引擎瓦片已并入「多贴图（合成层）」列表（ensureBuiltinConduitLayers），
      // 那一套行同样带 编辑/导入原版/动画/删除 ⇒ 这里不再重复列一遍同一批贴图。
      // 贴图的生成与自愈不受影响：仍由 ensureSpriteGroup / repairVanillaWhiteOverlay 走同一套槽位表。
      if ("Conduit".equals(BlockSpriteGroups.simpleType(type))) return 0;
      String[] sfx = BlockSpriteGroups.forType(type);
      String vanilla = BlockSpriteGroups.vanillaBaseFor(type, root);
      if (sfx == null || vanilla == null) return 0;
      String cn = contentName();
      t.add("[#ffd580]" + BlockSpriteGroups.title(type) + "[]").center().expandX().padTop(10.0F);
      t.row();
      t.add("引擎按文件名自动加载这些贴图，无需写进 json；缺任意一张进图会显示 error 方块。"
         + "新建时已按原版整套生成，打开本页也会自动补齐缺的、并修复被纯白覆盖丢失的边框（不会覆盖你画过的）。"
         + "「边框 -edge」原版只有一条边，引擎按四个方向旋转叠加成完整框，单张缩略图只显示一条属正常。")
         .center().expandX().wrap().width(720.0F).color(Color.lightGray).padTop(2.0F);
      t.row();
      for (String s : sfx) {
         final String nm = cn + s;
         final String van = vanilla + BlockSpriteGroups.vanillaSuffix(type, s);
         final String sfxFinal = s;
         Table row = new Table();
         addTexFresh(row, nm, 48.0F);
         row.add(BlockSpriteGroups.label(type, s)).left().width(170.0F).padRight(6.0F);
         row.add(nm + ".png").left().width(210.0F).padRight(6.0F);
         B.button(row, "编辑", "Edit", () -> PaintUI.editSprite(nm, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 36.0F).padRight(4.0F);
         B.button(row, "导入原版", "Vanilla", () -> quickVanillaPart(van, sfxFinal), 100.0F, 36.0F).padRight(4.0F);
         t.add(row).expandX().center();
         t.row();
      }
      // 11/25 用户要求「把所有与此动画有关的编辑放到贴图音频界面，更易预览」：
      // 升空 / 降落两套动画的编辑（颜色 + 吊舱就是上面那行 -pod）各放各自的页，右侧配循环播放的小画布。
      // 11/25 用户口径「哪个发射接收哪个」：两页各管自己那一套参数，互不影响。
      if (BlockSpriteGroups.isLaunchPadFamily(type) || BlockSpriteGroups.isLandingPadFamily(type)) {
         renderPadAnimSection(t, type, root);
      }
      return 1;
   }

   /**
    * 11/25 用户反馈「编辑发射物贴图后颜色被还原」的根因：这 5 项只写进了内存 root，而画布的「编辑」→ 返回会走
    * refreshAndReopen() → show() 按磁盘 json 重建页面，没落盘的值就丢（临时储存保不住）。
    * 这里只把这 5 项同步进磁盘 json：不落其他未保存字段（与「保存」按钮的语义互不干扰），也不跑 animSpec 编译。
    */
   private static void persistPadAnimFields() {
      try {
         if (file == null || root == null) return;
         JsonValue disk = new JsonReader().parse(Files.readString(file, StandardCharsets.UTF_8));
         if (disk == null) return;
         for (String k : new String[]{"flameColor", "smokeColor", "lightColor"}) {
            if (root.get(k) != null) setField(disk, k, root.getString(k, ""));
         }
         for (String k : new String[]{"lightStep", "lightSteps"}) {
            if (root.get(k) != null) setFieldInt(disk, k, root.getInt(k, 1));
         }
         Files.write(file, disk.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
      } catch (Throwable ignored) {
      }
   }

   /** 数字行（与参数页同款手感：输入即写 json 数值，非法输入忽略、不动已有值）。 */
   private static void renderNumRow(Table t, String field, String label, String def) {
      String cur = root.getString(field, def);
      TextField tf = new TextField(cur == null || cur.isEmpty() ? def : cur);
      tf.setMessageText(def);
      Table row = new Table();
      row.left();
      row.add(label).left().width(150.0F).padRight(6.0F);
      tf.changed(() -> {
         setFieldNum(root, field, tf.getText());
         persistPadAnimFields();   // 输入即落盘，进画布/切页回来不回退
      });
      row.add(tf).width(110.0F);
      t.add(row).left().padTop(2.0F);
      t.row();
   }

   /** 动画预览用的吊舱贴图：项目里的 &lt;名字&gt;-pod → 该方块的原版 -pod → 原版 launchpod。 */
   private static TextureRegion padPodRegion(String type, JsonValue r) {
      String cn = contentName();
      Pixmap pm = null;
      try {
         Path p = findSpriteFile(cn + "-pod");
         if (p != null) pm = new Pixmap(new Fi(p.toFile()));
      } catch (Throwable ignored) {
      }
      if (pm == null) {
         try {
            String van = BlockSpriteGroups.vanillaBaseFor(type, r);
            if (van != null) pm = PaintUI.vanillaPixmap(van + "-pod");
         } catch (Throwable ignored) {
         }
      }
      if (pm == null) {
         try {
            pm = PaintUI.vanillaPixmap("launchpod");
         } catch (Throwable ignored) {
         }
      }
      if (pm == null) return null;
      try {
         return new TextureRegion(new Texture(pm));
      } catch (Throwable ignored) {
         return null;
      }
   }

   /**
    * 11/25 动画编辑区（发射台页 / 接收台页各出各的，用户口径「哪个发射接收哪个」）：
    * 发射台页 = 火焰色 + 烟效色 + 进度灯 + 升空预览；接收台页 = 火焰色 + 蒸汽色 + 降落预览。
    * 两页各写自己 json 的键，互不同步。
    */
   private static void renderPadAnimSection(Table t, String type, JsonValue r) {
      boolean launch = BlockSpriteGroups.isLaunchPadFamily(type);
      t.add("[#ffd580]" + (launch
            ? "升空动画（发射台自己的：火焰色 + 烟效色 + 进度灯）"
            : "降落动画（接收台自己的：火焰色 + 蒸汽色）") + "[]")
         .center().expandX().padTop(10.0F);
      t.row();
      t.add("[lightgray]" + (launch
            ? "只改本方块：飞行体=上面那行的吊舱 -pod；改完点底部「保存」写进 json。[]"
            : "只改本方块：从高空竖直砸下、边落边放大转 1.5 圈、下喷三道尾焰、落地炸一圈冲击光"
              + "（算式在 TransferLandingPad 的静态方法里）；飞行体=上面那行的吊舱 -pod。[]"))
         .center().wrap().width(720.0F).color(Color.lightGray).padTop(2.0F);
      t.row();

      Table cols = new Table();
      Table rows = new Table();
      rows.left();
      renderColorRow(rows, "flameColor", "火焰色 flameColor", ContentPreviewUI::persistPadAnimFields, "ffbb64");
      renderColorRow(rows, "smokeColor", launch ? "烟效色 smokeColor" : "蒸汽色 smokeColor",
         ContentPreviewUI::persistPadAnimFields, launch ? "7f7f7f" : "bfbfbf");
      if (launch) {
         renderColorRow(rows, "lightColor", "进度灯色 lightColor", ContentPreviewUI::persistPadAnimFields, "eab678");
         renderNumRow(rows, "lightStep", "灯间距 lightStep", "1");
         renderNumRow(rows, "lightSteps", "灯格数 lightSteps", "3");
      }
      cols.add(rows).left().top().padRight(14.0F);
      Table pv = new Table();
      pv.add(new PadAnimPreview(padPodRegion(type, r), !launch)).size(300.0F, 330.0F);
      cols.add(pv).top();
      t.add(cols).center();
      t.row();
      t.add("[lightgray]预览与游戏内是同一份代码（" + (launch
            ? "AscentPayload.drawAscent + AscentLaunchPad.drawSmokePuff"
            : "TransferLandingPad.drawDescent") + "）；时间轴 120 帧一段 + 间隔 24 帧，"
            + "画面按画布缩放，时间不缩。[]")
         .center().wrap().width(720.0F).padTop(4.0F);
      t.row();
   }

   /**
   /**
    * 升空动画预览画布（11/25）：<b>不另抄算式</b> —— 位移、alpha、scale、rad、旋转、光晕半径、火舌长度、影子距离
    * 全部调 {@link AscentPayload} 的静态算式（运行时 draw 用的就是这些），烟团调
    * {@link AscentLaunchPad#drawSmokePuff}；预览只额外做两件事：把世界像素乘一个画布缩放 s、把坐标搬进画布。
    * <p>
    * 时间轴：原版 payload 寿命 120 帧，fin = time/lifetime；这里 phase 以帧计，一段 120 帧 + 间隔 24 帧循环。
    * 烟：原版 update 是 {@code in.get(4 - fin*2)}（秒），第一次 update 就冒一团、之后要等 4s 以上，
    * 而寿命只有 2s ⇒ 一次升空基本只有一团，预览同规则重放（单团）。
    */
   static class PadAnimPreview extends arc.scene.Element {
      static final int LIFE = 120, GAP = 24;
      /** 预览固定取一个样例 payload id（原版每个 payload 的 id 不同，位移/旋转的随机量由它决定）。 */
      static final int SAMPLE_ID = 11;
      TextureRegion pod;
      final boolean descent;
      float phase;          // 0..LIFE(+GAP)，单位帧
      boolean smokeDone;
      float smokeT0;        // 这团烟放出的帧
      float smokeProg;      // 放出那一刻的升空进度（原版 Effect 的 rotation 参数）

      PadAnimPreview(TextureRegion pod, boolean descent) {
         this.pod = pod;
         this.descent = descent;
         this.touchable = Touchable.disabled;
      }

      @Override
      public void act(float delta) {
         super.act(delta);
         this.phase += delta * 60.0F;
         if (this.phase >= LIFE + GAP) {
            this.phase -= LIFE + GAP;
            this.smokeDone = false;
            this.smokeT0 = 0.0F;
            this.smokeProg = 0.0F;
         }
         if (this.descent) return;   // 降落没有升空那团烟，只有冷却蒸汽（特效，不在这里画）
         // 原版 Interval 在 Time.time 已远超间隔时立刻返回 true ⇒ 每次升空第一帧就冒一团
         if (!this.smokeDone && this.phase < LIFE) {
            this.smokeDone = true;
            this.smokeT0 = this.phase;
            this.smokeProg = Mathf.clamp(this.phase / LIFE);
         }
      }

      @Override
      public void draw() {
         float w = this.getWidth(), h = this.getHeight();
         if (w <= 0.0F || h <= 0.0F || root == null) return;
         Color flame = safeCol(root.getString("flameColor", ""), 0xffffbb64);
         float fin = Mathf.clamp(this.phase / LIFE);
         TextureRegion region = this.pod != null ? this.pod : Core.atlas.find("launchpod");

         if (this.descent) {
            // 降落：落点在画面下方 88% 处，缩放按「240px 下落 + 吊舱」算
            float s = Math.min(w / 300.0F, h / 340.0F);
            float gx = this.x + w * 0.5F, gy = this.y + h * 0.88F;
            TransferLandingPad.drawDescent(gx, gy, fin, s, false, true, region, flame);
            Draw.reset();
            return;
         }

         Color smoke = safeCol(root.getString("smokeColor", ""), 0xff7f7f7f);
         // 画布缩放：原版升空要占到 130px 上、影子再往左下最多 177px，整段约 310px 高，按画布自适应缩小（时间不缩）
         float s = Math.min(w / 380.0F, h / 400.0F);
         float ox = this.x + w * 0.66F, oy = this.y + h * 0.45F;

         if (this.smokeDone) {
            float sf = Mathf.clamp((this.phase - this.smokeT0) / 120.0F);
            if (sf < 1.0F) {
               AscentLaunchPad.drawSmokePuff(smoke,
                  ox + AscentPayload.offsetX(this.smokeProg, SAMPLE_ID) * s,
                  oy - AscentPayload.offsetY(this.smokeProg, SAMPLE_ID) * s,
                  this.smokeProg, sf, s);
            }
         }
         if (region != null) {
            AscentPayload.drawAscent(
               ox + AscentPayload.offsetX(fin, SAMPLE_ID) * s,
               oy - AscentPayload.offsetY(fin, SAMPLE_ID) * s,
               fin, AscentPayload.rotationSeed(SAMPLE_ID), s, false, true, region, flame);
         }
         Draw.reset();
      }
   }





   /**
    * 11/13 环境类变体贴图行（地面 Floor / 地板 Prop / 石墙 StaticWall / 装饰 StaticProp / 蒸汽口 SteamVent）：
    * 槽位不是固定后缀，而是按 json 的 variants 走 &lt;名字&gt;1..N（Block.load 实证，variants=0 时只认 &lt;名字&gt;）。
    * 本组逐个列出「引擎实际会加载的文件名」，可单独编辑 / 导入原版。
    */
   private static int renderEnvVariantGroup(Table t, String type, JsonValue root) {
      String cn = contentName();
      String base = BlockSpriteGroups.envVanillaBase(type);
      boolean floorish = BlockSpriteGroups.isFloorishEnvType(type);
      int variants = Math.max(0, Math.min(8, root.getInt("variants", 0)));
      t.add("[#ffd580]" + BlockSpriteGroups.envTitle(type) + "[]").center().expandX().padTop(10.0F);
      t.row();
      t.add("引擎 Block.load() 按 variants 找贴图："
            + (variants <= 0
               ? "variants=0 ⇒ 只认「" + cn + ".png」一张。"
               : "variants=" + variants + " ⇒ 读「" + cn + "1.." + variants + ".png」，此时单独的「" + cn + ".png」不参与绘制（只当图标）。")
            + "缺哪张，那一格在游玩时就是 atlas 的 error 花图；图标缺失还会让方块在地图编辑器的方块列表里整块消失。"
            + "打开本页会自动补齐缺的（已存在的图不覆盖）。")
         .center().expandX().wrap().width(720.0F).color(Color.lightGray).padTop(2.0F);
      t.row();
      if (variants <= 0) {
         addEnvRow(t, cn, "", base, 0, floorish, "唯一贴图（variants=0）");
      } else {
         for (int i = 1; i <= variants; i++) {
            addEnvRow(t, cn, String.valueOf(i), base, i, floorish, "变体 " + i + "（世界生成时随机取一张）");
         }
         addEnvRow(t, cn, "", base, 1, floorish, "图标兜底（loadIcon → 地图编辑器 uiIcon 用它）");
      }
      return 1;
   }

   private static void addEnvRow(Table t, String cn, String suffix, String base, int idx, boolean floorish, String label) {
      final String nm = cn + suffix;
      final String van = idx >= 1 ? base + idx : base;
      Table row = new Table();
      addTexFresh(row, nm, 48.0F);
      row.add(label).left().width(210.0F).padRight(6.0F);
      row.add(nm + ".png").left().width(210.0F).padRight(6.0F);
      B.button(row, "编辑", "Edit", () -> PaintUI.editSprite(nm, spriteSubDir(), mod, ContentPreviewUI::refreshAndReopen), 66.0F, 36.0F).padRight(4.0F);
      B.button(row, "导入原版", "Vanilla", () -> importEnvVariant(nm, van, floorish), 100.0F, 36.0F).padRight(4.0F);
      t.add(row).expandX().center();
      t.row();
   }

   /** 把原版族内图导入为指定环境槽位文件（地面类统一缩到 32×32，保证一格一图不越界）。 */
   private static void importEnvVariant(String target, String vanilla, boolean floorish) {
      try {
         int w = floorish ? 32 : -1;
         boolean ok = PaintUI.importVanillaToProject(vanilla, mod, w, w, spriteSubDir(), target);
         if (!ok) {
            Vars.ui.showInfoToast("原版贴图不存在: " + vanilla, 2.0F);
            return;
         }
         save();
         Vars.ui.showInfoToast("已按示例生成 " + vanilla + " → " + target + ".png", 2.0F);
         refreshAndReopen();
      } catch (Exception e) {
         Vars.ui.showInfoToast("失败: " + e, 3.0F);
      }
   }

   /**
    * 水面区块（水 / 冷却液 / 熔渣 / 矿渣…）的长说明。
    * 11/14 用户要求：这些文字不再一条条铺在「水」区块里（界面被文字占满、整体偏左），
    * 统一收进顶部「帮助」弹窗；界面本体只留短分组标题 + 可操作控件。
    */
   static String[] waterHelpLines() {
      return new String[]{
         "[gold]水面（浅液面方块：水 / 冷却液 / 熔渣 / 矿渣 …）[]",
         "① 底色 color：整片水面的瓦片底色。按它生成 <名字>1/2 水面瓦片与 <名字> 图标，改色会重算这两张图。",
         "②③④（waveBright / waveHi / waveS3）：原版 shaders/<形态>.frag 里写死的波带色，只有改这里才改得动；该形态原版没有的档位不会出现在面板上，"
            + "所以「水」只有底色 1 行、「冷却液 / 熔渣」3 行、「矿渣」4 行 —— 面板有几行，就是原版有几档可调。",
         "顽固色从哪来（反编译 + 直接读 jar 内 shaders/*.frag 实证，不是猜）：地面贴图只是静态底图，动态波浪是 cacheLayer 的片元着色器每帧对整层做后处理 —— "
            + "cryofluid.frag 在波带里直接写 color.rgb = 常量（#87d4ed / #ade5f7），所以那层永远浅蓝+近白，与贴图、与配色都无关。",
         "[#7ed957]改色为什么能生效（后台机制，界面上不再有这个开关）[]：冷却液/熔渣/矿渣的原版 frag 会把波带色写成常量，"
            + "所以这类形态会自动把 type 切到 newtest.AnimWaterFloor，进图时给这个内容建一支自己的 CacheLayer + shader —— "
            + "轮廓直接读该形态自己的 shaders/<形态>.frag 原文（噪声、阈值、UV 位移一个字符不改），只把写死的色常量换成 uniform 每帧上传 ⇒ "
            + "面板上那几行颜色就是最终像素色，改色即时生效、不用重烘贴图。默认就是开的，不需要你手动打开。",
         "水 / 泥 / 焦油 / normal 这类形态（原版 frag 只有「×系数」的乘法、没有色常量）自动退回普通 floor：走 json 里 cacheLayer 的引擎层，"
            + "它本身就是原版外观，所以只给底色一行、改色照常生效。",
         "波浪形态（cacheLayer）：决定用哪种波浪轮廓。选冷却液/熔渣/矿渣会自动开启自造波浪（否则颜色行不生效）；选水/泥/焦油走引擎层，已经是原版外观。",
         "动画帧数 / 每帧秒：只影响 animateWater 关闭时的静态兜底帧图，不影响自造层的真逐帧动画。",
         "「恢复该形态原版颜色」：把面板上实际存在的那几行就地写回该形态的原版配色（底色＝贴图实测主色，②③④＝frag 里的色常量），并重算贴图。"
      };
   }

   /** 矿物：挖掘色 / 小地图色块 的长说明（从本体收进「帮助」，与水面 waterHelpLines 同一种做法）。 */
   static String[] oreHelpLines() {
      return new String[]{
         "[gold]挖掘 / 小地图色块（矿物）[]",
         "[green]每个矿自己拥有颜色（11/18 四改）[]：原版 OreBlock.init() → setup(itemDrop) 会把 mapColor 设成【掉落物品】的颜色，"
            + "两个矿都掉 copper 就必然同色。本页色块不再改物品色，而是把颜色写进【这个矿自己的】json：oreColor = rrggbb，"
            + "并把 type 换成工具自带的 newtest.ColorOreBlock（它的 init() 在父类之后用 oreColor 覆盖 mapColor）⇒ 一矿一色，别的矿不受影响。"
            + "历史内容（早前按物品色保存过的矿：json 还是裸 OreBlock 且工程里留着该物品的原版 patch）打开本页会自动迁移："
            + "把 patch 里的颜色搬进 oreColor、删掉那份 patch（原版物品恢复默认色）并自动重打包 —— 打开矿物页即完成。",
         "小地图为什么是这个色：MinimapRenderer 画格子走 MapIO.colorFor(...)，当该格不是实体墙、overlay 是本矿物且 useColor ⇒ 直接取 overlay.mapColor "
            + "（= 本矿的 oreColor；没设过色就回落掉落物品色，与原版一致）。",
         "挖掘时为什么仍可能不同色：Drill 压在矿格上的矿斑与钻矿粒子用的是 returnItem.color（掉落物品色，Drill.java:113/:158/:324），"
            + "而那个色属于物品、不属矿物 ⇒ 想让钻机也变色，去【物品页】改该物品的颜色（代价是全局：所有掉这个物品的矿的钻机表现一起变）。",
         "[green]原版物品也能改色（物品页，11/18 打破限制）[]：copper / lead 这类原版物品的颜色在引擎里是常量，但 ContentParser 支持 patch —— "
            + "工程里 content/items/&lt;物品&gt;.json 不带 type 时，解析器先 locate 到原版 Item，再把文件里写了的字段补到这个实例上"
            + "（ContentParser.java:1026）。在物品页改色时：有工程物品就改它自己的 json，原版物品就自动生成一份只含 color 的 patch json。"
            + "代价是「全局」：这一局里所有用到该物品色的地方一起变（物品图标、所有掉它的矿的小地图底块、钻机矿斑/粒子）。",
         "[orange]生效前提：写盘 ≠ 进游戏[]：工具只写工程里的 json（原版物品写的是 patch）。游戏里的物品色与矿物 mapColor 都在【加载内容】那一刻算好，"
            + "所以两步都得做：① 工程里的 json 打进 mod jar —— 改色时工具已顺带重打一次（ModMaker.syncToMods，不生成备份），"
            + "想要完整流程（含备份 / 液体图标重绘 / 预览图）再点工程详情页的「打包」；"
            + "② 完全退出并重开游戏 —— Mindustry 只在启动时解析一次内容，回主菜单、重进地图、换存档都不会重新解析。缺任一步，进地图都看不到任何变化。",
         "[orange]颜色在游玩里到底改变什么[]：只有三处 —— ① 小地图上该矿格的底色（MinimapRenderer.colorFor → MapIO.colorFor 取 overlay.mapColor）；"
            + "② 钻机挖矿时压在矿格上的那层矿斑（Drill.java:113/:158 Draw.tint(returnItem.color)）与钻矿粒子（:324 用 dominantItem.color）；"
            + "③ 依赖该物品色的液体/粒子。"
            + "两个地方【不会】变：钻机吐出的物品小图标是贴图本身（:156 Draw.rect(returnItem.fullIcon) 不染色），"
            + "地图里矿脉本体的贴图也不按颜色渲染（OreBlock.createIcons 只给变体图叠 0.3 黑阴影，OverlayFloor.drawBase 是 Draw.rect(variantRegions[...], ...) 不带 tint）。"
            + "所以「矿脉本体看起来变色」不是写盘能解决的，是引擎不提供这条路径。",
         "改色入口就是色块本身：点一下弹「选色」（预设色板 + R/G/B 滑块 + 自定义十六进制 + 实时预览），点「确定」立刻写入；"
            + "页面上不再有「选色 / 应用颜色」按钮，也没有行内十六进制输入框 —— 那些都在弹窗里。",
         "",
         "[gold]矿物变体（贴图池）[]",
         "矿物没有单张「主体贴图」：这一页主体贴图那栏是空的，贴图池就是本区的 &lt;名字&gt;1 / 2 / 3；"
            + "右上「随机池 n / 3 张」的 n 恒等于变体数（自动与分贴图一致，不用手改）。",
         "矿物没有「主体贴图 + 叠加层」结构：Floor.load() 按 variants 读 &lt;名字&gt;1 / 2 / 3 三张【透明底】矿脉图，"
            + "世界生成时每格按坐标随机取其中一张（三张互斥，不是叠加）；<名字>.png 只做建造菜单图标（Floor.icons() 优先 <名字>，没有才退 <名字>1）。",
         "矿物是 OverlayFloor：画在地面之上、建筑之下（建筑会盖住矿），size 必须是 1×1；拿整块墙图当矿物，进图就是一块盖住地面的灰方块。",
         "缺图或想改样子：点变体行的「编辑 / 导入 / 换原版铜矿」，旧图自动备份成 .png.bak-variant；"
            + "「= 变体1」把图标换成变体1的副本；「整套恢复默认」按原版铜矿三变体重做。缺任意一张，游玩时该格就是 atlas 的 error 花图。"
      };
   }

   /**
    * 液体/气体（主色 + 光）的长说明。
    * 11/28 用户要求：这些文字不再铺在液体区块里（界面被文字占满、整体偏左），
    * 直接剪切进顶部「帮助」弹窗；界面本体只留短分组标题 + 可操作控件。
    */
   static String[] liquidHelpLines() {
      return new String[]{
         "[gold]液体 / 气体（无贴图，仅颜色）[]",
         "游戏里液体/气体靠颜色渲染，没有贴图文件，所以这里只编辑颜色（主色 color = 液体本体的颜色，管道、储液器里流动的那层就用它）。",
         "",
         "[gold]光（装了该液体的所有方块）[]",
         "颜色 = 光的主体颜色（按“纯颜色”口径使用：色相不变、饱和度到顶，浓度固定 100%，界面不再单独给）。",
         "[green]亮度（格）[] 0 起、不封顶（默认 8 格）：就是“这盏灯照亮多远、照亮多强”。1 格 = 地图上 1 格（8 世界单位），16 = 照亮 16 格，填 40 就是 40 格。"
            + "照亮 = 把压暗的那层幕布在灯周围扎个洞，让[地里原本的颜色]重新显出来（不是把地皮涂成液体色）；"
            + "强度取 min(亮度,1)：8 格时只亮一半，16 格及以上就是满亮（再往上只加范围，不再更亮）。"
            + "曲线用原版灯那一族的衰减，越靠外越淡；同一处叠多少块都不会更亮（引擎光照缓冲的 alpha 取最大值，不累加）。",
         "[green]颜色透明度[] 0~100%（默认 50%，越大越没颜色）：[只]控制这束光[额外加]的那点颜色，与照亮强度、亮度、照亮范围完全无关。"
            + "0% = 颜色加满；100% = 一点颜色都不加，只剩纯照亮（地里原本的颜色，一点都不染）。"
            + "内部算法：颜色量 k = 1 − 颜色透明度，颜色单独画一层，按 k × 衰减 加法贴到画面上 —— 加法就是打光，"
            + "底下的地形/方块自己的颜色仍然在，只是被这层色光提亮；这层也是一 px 只取最亮的那一盏，叠多少块都不会更浓。",
         "[gold]衰减三项已并入亮度[]：起点 / 速度 / 加速度不再单独出现——光照多远由亮度（格）决定，淡化形状固定沿用原版灯曲线。",
         "旧 json 里的 lightStart / lightSpeed / lightAccel 仍被读取（不会报错），但不再参与绘制；重新保存一次就会被写成 0。",
         "[#9ad8ff]照亮和颜色为什么分两层[]：引擎光照缓冲的 shader 是 out.rgb = mix(环境色, 灯色, a)、out.a = 环境色alpha − a，"
            + "最后按 out.a 盖在画面上 —— 没光的地方被一层近不透明的暗色盖住，灯心 a→1 时 out.a→0，[世界原本的颜色]完整露出来。"
            + "这才是“照亮”，所以照亮这一半直接喂进引擎光照缓冲（preDraw 每帧按亮度 add 一圈，半径 8 世界单位/格，颜色传环境色 = 不加色相）。"
            + "但引擎缓冲的 RGB 是相加的：密集管道会把 RGB 一路加到 1（叠白），光色进缓冲时又被乘一次 alpha（最多只剩 ~15%），所以“额外颜色”单独画一层："
            + "所有灯画进一张离屏缓冲、有序方程 GL_MAX（每 px 只取最亮那一盏，不做加法），再整层加法贴到画面最上层。"
            + "方块本体（边长 size 格）范围内那层颜色不画，从方块半宽起 0.125 格渐入，避免色光把管道糊掉。",
         "[#9ad8ff]原版光晕已关闭[]：引擎 Building.drawLiquidLight 写死半径 = 方块尺寸×30 世界单位（1×1 = 3.75 格）、曲线固定 circle-shadow，只有 alpha 可调，"
            + "它亮着的时候 3.75 格内永远有一圈固定形状的淡光，参数改什么都看不出来。所以本液体把 lightColor.a 置 0 让那条写死的灯闭嘴，"
            + "照亮改由上面按亮度自己喂进同一个光照缓冲（同一条合成公式，只是半径是我们算的）。",
         "[#9ad8ff]亮度没有引擎上限[]：引擎光照的半径是世界单位、无上限（1 格 = 8 单位），16 只是“亮度 1.0”的存盘刻度（1.0 ⇒ 16 格），"
            + "填 40 就是 40 格、lightMul 存 2.5。引擎改不动的只有：光照缓冲固定按屏幕 1/4 分辨率画、合成公式是 mix(环境色, 灯色, a) 且 RGB 相加（叠灯会叠白）——"
            + "所以色相那层我们自绘在最上层，照亮那层仍然走引擎。",
         "光只在不发光的地图（开启光照 rules.lighting）里可见。",
         "旧版“颜色浓度”滑块已隐藏：固定 100% = 纯颜色；不想要这束光额外的颜色，把颜色透明度调大（拉满 = 一点颜色都不加，只剩纯照亮）。"
      };
   }

   /**
    * 12/3 持续激光 / 射线弹药的说明（光芒散布、逐层开关、渐变色、颜色序列）。
    * 用户要求「说明性文字全部并入帮助按钮」：这些文字从弹药页本体剪切到这里，
    * 本体只留短标题 + 控件 + 标题旁的「?」。
    */
   static String[] beamHelpLines() {
      return new String[]{
         "[gold]颜色序列（colors）[]",
         "第 1 层 = 最外层（最粗），最后一层 = 内芯（最细）；引擎按 colors.length 逐层画，层宽从 strokeFrom 线性收到 strokeTo。"
            + "顺序写反，白色就会铺满整条光束。引擎没有固定层数，这里层数只认数据本身；没有 colors 时显示的是引擎默认整串（点一下才写进 json）。",
         "[green]每层色块下面的两个小开关[]：[光] = 这一层的「光芒散布」；[渐] = 这一层「是否受渐变色控制」。两者都按层独立，默认全开。",
         "「光芒散布」在预览里就能看到：勾上的层会从本层外沿向外连续渗出这层颜色的柔光（贴边最浓、向外平滑变淡、末端归零，步数取 glowLayers，默认 96），"
            + "渗距按「最外层渗距 × 本层半径 ÷ 最外层半径」，贴边浓度就是「光晕浓度」；"
            + "预览和游戏内是同一套几何、同一个剖面公式（反解 alpha 的同心线，普通混合自绘），所以预览看到什么，游玩时就是什么。"
            + "关掉某层，预览和游戏里那层光一起消失。",
         "",
         "[gold]光芒散布（是什么）[]",
         "指光束在自己外沿向外发的一圈柔光，颜色 = 这一层自己的颜色（不是白光，也不会和其它层叠成白）。"
            + "它直接以普通混合画在光束底下：勾了 [光] 的每一层，各用本层颜色从本层外沿向外渗出，"
            + "向外渗出距离 = 最外层渗距 ×（本层半径 ÷ 最外层半径）（半径越大渗得越远），"
            + "浓度剖面 = 贴边「光晕浓度」→ 向外 (1−t)^1.7 连续衰减到 0，所以看不到台阶。",
         "12/3 已彻底删掉原来那条引擎线光源（Drawf.light → LightRenderer.line）：光照缓冲的 RGB 是加法累加，"
            + "几条不同颜色的线光叠在一起必然饱和成白，改 colors 也压不住 —— 这就是之前「每种颜色都渲染成白光」的根因。"
            + "现在没有任何一层光进光照缓冲，颜色不会再被洗掉；引擎给子弹画的圆光（BulletType.drawLight）也在本族里关掉了。",
         "光晕宽度 lightStroke = 光晕半宽（默认 40）：最外层渗距 = max(光晕宽度 − 最外层半径, 光晕宽度的一半)，"
            + "内层按「本层半径 ÷ 最外层半径」等比变短 ⇒ 半径越大渗得越远，光束再粗也不会一点光都没有；"
            + "光晕浓度 lightOpacity 默认 0.7 = 贴边浓度，向外 (1−t)^1.7 平滑衰减，填 0 = 整根不发光；"
            + "本族不再读 lightColor（光色永远取各层自己的颜色）。",
         "注意：本族的「光照半径 lightRadius / 光照颜色 lightColor」现在是空字段——引擎给子弹画的那圈圆光已被关掉，"
            + "想调光只用 光晕宽度 / 光晕浓度 这两项；点激光、破片、吸取、火焰射线、瞬时轨道光束同样已关掉引擎圆光。",
         "",
         "[gold]渲染强度（renderIntensity，「视觉尺寸」列最后一行）[]",
         "范围 0~2、步长 0.05：它控制的是外侧柔光的「淡化速度」，不是亮度 —— 0 = 外侧完全不散光（本体照旧可见），1 = 原样，2 = 淡得更慢、渗得更远。",
         "机制：扩散距离 = 光晕宽度 lightStroke × 本值，淡化速度 = 1.7 ÷ 该距离，所以本值越小淡得越快、光晕越短；"
            + "贴边浓度恒为 lightOpacity，不随它变，也不会把光束外圈糊成色块。",
         "各层本体颜色、光柱内渐变、层宽、光晕宽度 lightStroke、两端形状全都不受影响；"
            + "端帽的轴向伸长量等于当步的渗出距离，所以调它只改光晕长度，绝不会把光柱本身拉长。",
         "预览与进图读的是同一个键：面板里拖滑块预览立刻变，保存后进图就是同一条曲线；"
            + "不写这个键 = 1（老内容画面完全不变）。",
         "",
         "[gold]射击时动态渲染强度（本页右侧复选框，默认开）[]",
         "开 = 开火期间让上面「渲染强度」在面板值上下小幅波动：5 Hz ±6%（高频细颤，与原生持续光束的抖动量级一致）"
            + " + 1.6 Hz ±9%（肉眼能看清的呼吸）+ 0.7 Hz ±5%（慢漂移，避免节奏机械），合计钳在 ±22%；"
            + "均值恒为 1，所以面板填的仍是「平均观感」，不会因为开关默认打开就整体变亮或变短。"
            + "起射 6 帧内从 0.85 升到 1（能量建立）。",
         "只动逐层渗光的「横向渗距」：本体宽度、层色、光柱内渐变、两端端帽长度都不动 ⇒ 光柱不会跟着抖长抖短、"
            + "箭头也不会伸缩；每发子弹按自身 id 错开相位，同屏多根光束不会整屏同步闪（那种看起来像掉帧）。",
         "关 = 顶层写 shootDynIntensity false，进图每帧严格等于面板值（完全静止）。"
            + "不写这个键 = 开（默认）：老内容保存后也会带这点动态，想彻底静止就取消勾选后保存。",
         "面板预览是单帧静态图（方便调参对照），动态只在进图开火时可见；预览与游戏读的是同一个「渲染强度」，平均值完全一致。",
         "",
         "[gold]渐变色（innerGradient）[]",
         "每个色标一套「比例相对位置 / 变色半径 / 终点色 / 加速度」，以渐变线为对称中心向上下两侧同速渐变（同距离处颜色相同）。",
         "比例相对位置 = 渐变线在光柱横截面上的高度，按光束直径从上往下算：0 = 上边缘、50 = 中轴、100 = 下边缘；线上就是终点色。",
         "变色半径 = 变色范围有多大：100 = 一直铺到「离渐变线较远的那一侧光束边缘」，整条横截面都变色；"
            + "50 = 只铺到一半；0 = 不变色。范围越大铺得越满，但光带永远画在光束轮廓以内，绝不会超出光束。"
            + "它同时也是「缩小版」的大小：两端端帽的渐变轮廓就是按这个比例缩出来的。",
         "加速度 = 这个范围里变化的快慢：1 = 线性；>1 贴着渐变线就变完、范围边缘几乎是原层色；<1 更靠边缘才变完。",
         "从渐变线往外，颜色按曲线回到「该高度处原本那一层的颜色」⇒ 范围边缘与原版光束无缝衔接，不会出现硬边。"
            + "多个色标各画各的光带，互不覆盖；没有色标 = 纯原版光束。",
         "两端端帽上的渐变 = 主体光束的缩小版：起始端的弧、末端的尖三角都按「变色半径」等比缩小，"
            + "外形与主体完全一致、只是小一圈，所以渐变色和主体轮廓边界之间始终留着一段间距（74% ⇒ 贴边留 26%），"
            + "不会贴着轮廓生硬地套一圈，也不会把箭尖整块染浅；两端端头跟着缩小的轮廓收成弧/尖，不再是竖直平切的一道硬边。",
         "[green]「受渐变色控制」关掉的层[]：渐变直接跳过这一层，这一层始终保持自己的颜色。"
            + "典型用法：把内芯那一层关掉，白色内芯就不会被渐变染淡；开着则内芯也会按渐变线染色"
            + "（注意内芯离渐变线越远，按曲线越接近它本来的颜色，这正是「渐变回原层色」的结果，不是没生效）。",
         "「显示渐变线」只在面板预览里画那条黄线，游戏内不显示。",
         "改了渐变/开关后点「保存」，会自动把弹药类切到 newtest.GradientLaserBulletType（判伤语义不变，只换绘制）；"
            + "不换类的话这些字段在游戏里完全不生效，所以是自动的。",
         "",
         "[gold]顶端张角（视觉尺寸最下一行）[]",
         "持续射线末端的尖三角形状只由引擎字段 frontLength 决定：直段 = 长度 − frontLength，尖三角底边 = 弹药宽 × 起始线宽、尖长 = frontLength × 尖端缩放系数"
            + " ⇒ 顶角 = 2·atan(（弹药宽 × 起始线宽 ÷ 2）÷ frontLength)。滑块按这个角度调：角度越小三角越高越尖，越大越扁；数值框可直接填 5°~170°。",
         "它写回的是真实字段 frontLength（弹药参数页里叫「前端长度」），预览用的也是同一个值、游戏内 draw 也直接读它 ⇒ 面板上看到什么，进图就是什么。"
            + "只改形状不改判伤：射线判伤长度仍按 length 算，尖三角占的正是 length 的最后一段，不会把光柱拉长"
            + "（若把角度调到尖长超过 length，尖端会伸出判伤范围之外 —— 那是画面变长，命中距离仍不变）。"
            + "注意：顶角是按「弹药宽 × 起始线宽」与 frontLength 的比值算出来的，写进 json 的是 frontLength —— 之后再改弹药宽，尖长不变、实际顶角会跟着变成另一个值（重开本页读数按新宽度重算）。",
         "",
         "[gold]屏幕震荡开关（本页右侧）[]",
         "持续光束每帧都在调引擎的 Effect.shake —— 这是 ContinuousBulletType.update() 里写死的：只要 shake > 0 就一直抖。"
            + "原版持续激光在构造里把它设成 1，而 json 里不写这个键时它照样生效，所以之前弹药面板看着是空行、实际进图整局都在抖。",
         "勾选 = 应用：json 里有原值就沿用原值（比如之前调过 2），没有原值且该类引擎默认为 0 才补写 1；"
            + "取消 = 直接写 shake 0，进图这颗弹药完全不抖。开关点一下即时写盘，和手动在弹药面板里填同一个键。",
         "它只管「持续震屏」这一个字段；命中震屏 hitShake / 消散震屏 despawnShake 是另外两个键，不受本开关影响。"
      };
   }

   /**
    * 12/4 应用柔光的说明（帮助按钮内）。用户要求「说明性文字全部并入帮助按钮」，
    * 弹药页本体只留一个「是否应用柔光」复选框 + 短标题。
    */
   static String[] softGlowHelpLines() {
      return new String[]{
         "[gold]是否应用柔光（本页右侧开关）[]",
         "关（默认，老内容不写这个键就是关）= 现在的像素画风：硬边分层光束 + 两侧叉刺 + 枪口圆 + 向外扩的一圈光晕；"
            + "上面「光晕」块那两项就是它用的：光晕宽度 = 向外扩的宽度（默认 30）、光晕不透明度 = 贴边浓度（默认 0.3）。",
         "开 = 这条射线进图后整段交给持续射线那套渲染器（newtest.GradientLaserBulletType 的 draw）来画："
            + "分层柔和、逐层渗光、光柱内渐变色、两端端帽，也就是「以持续光束形式渲染」。"
            + "判伤 / 碰撞 / 命中完全不变（还是本类：碰撞仍是光束全长 × 固定 6 格宽），只是换了绘制。",
         "开关点一下即时重建本页（只改内存、不落盘；点底部「保存」才写进 json，键名 softGlow）。"
            + "重建会把柔光才有的控件铺出来 / 收回去，之前没保存的其它改动不会丢。",
         "[green]柔光模式读这些字段[]（与持续射线同一口径，预览和进图读的是同一批键）：",
         "· 颜色序列 colors：第 1 层最外层、最后一层内芯；层宽按 width × lerp(起始线宽比, 末端线宽比, i/(n-1))。",
         "· 弹宽(形状) width：柔光下是持续射线口径 —— 最外层 = width × 2.0、最内层 = width × 0.5，"
            + "所以同样填 20，柔光模式看着比像素画风粗；觉得太粗就把弹宽调小（这条弹宽只管视觉，碰撞宽度写死 6 格）。",
         "· 射线长度 length：整条光束含末端尖三角的总长（就是光束全长，与判伤距离一致）。",
         "· 渐变色 innerGradient：勾上柔光后才出现这一块，规则与持续射线完全一样（比例相对位置 / 变色半径 / 终点色 / 加速度）。",
         "· 逐层 [光] / [渐]：colorGlow（这一层是否向外散布本层色的柔光）、colorGrad（这一层是否受渐变色控制）。",
         "· 光晕宽度 lightStroke：柔光下是「光晕半宽」（默认 30），最外层渗距 = max(宽度 − 最外层半径, 宽度的一半)；"
            + "光晕不透明度 lightOpacity：贴边浓度（默认 0.3，填 0 = 不发光）。柔光下这两个值都不再走引擎光照缓冲。",
         "· 光晕色：柔光模式永远取各层自己的颜色（逐层自绘，不读 lightColor）；取消柔光回到像素画风后才会重新读上面的「光晕颜色」。",
         "· 渲染强度 renderIntensity（0~2，1 = 原样）：控制光束外侧散光（逐层渗出的光晕）的淡化速度 —— 扩散距离 = 光晕宽度 × 本值，越小淡得越快、光晕越短；柔光模式下同样转发给持续射线渲染器；本体颜色、渐变、尺寸都不动。",
         "· 另有 5 个几何键面板不铺、要调直接写在 json 里：strokeFrom（起始线宽比，默认 2.0）、strokeTo（末端线宽比，默认 0.5）、"
            + "frontLength（末端尖三角长度，世界单位，默认 35）、backLength（起始端半椭圆长度，默认 7）、pointyScaling（尖端逐层缩放，默认 0.75）。",
         "[green]两侧叉刺（起始端上下三角）[]：视觉尺寸里有「叉刺长度 sideLength」「叉刺宽度 sideWidth」两条滑块，拖动即写 json、预览跟着变 —— "
            + "像素画风：长 = sideLength × lengthFalloff^i、根部宽 = sideWidth × 本层线宽；"
            + "柔光模式：长 = sideLength × 2 × lengthFalloff^i、根部宽 = sideWidth × 本层线宽（柔光光柱更粗，叉刺按比例放高一倍）。"
            + "角度固定 90°（正上下），要改角度直接写 json 键 sideAngle。",
         "[green]只对像素画风有效的字段[]：长度衰减 lengthFalloff、光晕层数 glowLayers —— "
            + "勾了柔光后这些都不参与绘制（层宽改由 width × 起始/末端线宽比 决定），取消柔光即恢复原样。"
      };
   }

   // 帮助：界面各处的长说明收拢到此弹窗，本体只保留短分组标题
   private static void showHelp() {
      BaseDialog d = new BaseDialog("帮助");
      Table inner = new Table();
      inner.defaults().pad(3.0F).left();
      String[] lines = new String[]{
         "[gold]贴图系列（主体 / 底座 / 独立炮管）[]",
         "按文件名自动识别，无需写 json：内容名.png=主体(旋转层)，-base=底座(固定)，-top=独立炮管层(随炮塔旋转、叠加在主体上)，-heat=开火热辉光。",
         "[green]底座 / 炮管已并入分贴图列表[]：两条与普通合成层排在同一列表里、按「层级」数值升序显示，谁上谁下一眼可见。默认层级是原版实测锚点 底座 -1 / 炮管 +1，但【可以再改】（负数、小数都行）；改完保存即编译 animSpec，预览与进图都按新数值绘制，不再是写死的槽位。",
         "[green]每条分贴图自带「镜像 Mirror」开关[]（和单位武器贴图完全一致）：勾选后该层自动多画一份关于 Y 轴（垂直中轴）翻转的副本，位置 x 取反、旋转取反，不另存贴图文件、也不新增任何列表行。运行时由 animSpec 自动展开成第二条层；若该层启用了「武器」，镜像侧会自动派生一门【独立武器】（独立冷却、独立消耗资源、独立射出弹药），参数继承本层、开火点 X 取反。新建炮塔只登记 底座 / 炮管 两条，炮管默认勾选镜像；老炮塔里独立的「炮管·镜像」行会在打开本页时自动合并进炮管行（原 tint / 层级 / 武器设置转存为 mirrorTint / mirrorLayer / mirrorWeapon，不丢失）。",
         "[green]镜像 X 实时反向联动[]：与单位武器贴图的 previewScreenPosMirror 同式，源层 x 改变（画布拖拽、方向箭头、x 输入框、缩放/旋转手柄）时，镜像副本立即按 -x 反向移动；y 保持不变、旋转取反。为控制复杂度，镜像【不引入阴影调整】：不翻转阴影、不额外绘制阴影贴图，阴影仍由原版 super.draw() 路径统一绘制。",
         "[green]默认生成与手动添加的分贴图按钮完全一致[]：x/y/sx/sy/rot/层级 六个输入框 + 「镜像 Mirror」开关 + 编辑/动画/选贴图/导入原版/删除/选中/武器 七个按钮。内建层删掉后会把类型记进 removedBuiltins，重开页面不会再自动补回来（贴图文件保留，不删）；镜像副本与源层共用同一张贴图，所以「编辑」与「动画」同时作用于两份。",
         "[green]炮管配色按原版 duo 明暗双色[]：官方 spriting 规则「光源在右、阴影在左」，左炮管暗铜 #8F665B、右炮管亮铜 #C9A58F。源贴图取原版亮铜右炮管，镜像副本翻转成左炮管后乘 mirrorTint=b69ea2 压成暗铜 ⇒ 一暗一亮与原版一致，仍只存一张贴图。上一版工具生成的暗铜单根图会在打开本页时按像素签名精确识别、先备份再迁移；自己画过的图一律不覆盖。",
         "底座行始终有一块缩略图：未导入时是占位框；点「示例·按占地 NxN」按原版 block-<n> 生成 -base 贴图（原版 block-<n> 即 n×32 px，正好铺满 n×n 占地，与游玩一致；原版没有 block-5 及以上，就用原版 block-1 放大到对应尺寸），「空白」按方块 size 生成纯灰底图（可直接在画图里改）。底座尺寸若与占地不符会红色标出——底座小于占地就只盖住部分格子。总预览画布会把 -base 作为固定底层画在主体下方（与游玩一致）。",
         "炮管贴图无需按钮：新建炮塔时已自动按原版 duo 的亮铜右炮管生成 内容名-top.png（左炮管由该行的「镜像 Mirror」开关自动翻转+着色得出），不会覆盖主体贴图；老内容缺炮管贴图时，在「炮管」行用「编辑 / 选贴图 / 导入原版」补齐即可。",
         "",
         "[gold]统一层级轴（浮点数值比较）[]",
         "每个合成层的「层级」就是一个浮点数字，直接比大小、不限于正整数：数值越大越靠上（越晚绘制）。原版实测锚点：底座 -1（固定不旋转）→ 主体 0 → 引擎 -top 炮管 +1。填 -0.5 就把层插到「底座与主体之间」；填 0.5 插到「主体与炮管之间」；填 >=1 盖在炮管之上；旧内容没填层级时按 2 处理，保持旧行为。",
         "预览画布 / 烘焙合成 / 游玩时 animSpec 三处共用同一把尺子，同层级保持数组原序 ⇒ 预览=游玩同源。想让炮管从炮身后面伸出，直接把「炮管」行的层级改成 -0.5 即可（镜像副本默认与源层同层级，也可用 mirrorLayer 单独设；这正是原版 duo 用 RegionPart(under=true) 的效果）；底座行改成正数则会画到主体之上。",
         "每次新建炮塔会连带生成 内容名-base.png（按占地 n×32 取原版 block-<n>）与 内容名-top.png（原版 duo 亮铜单根炮管，左炮管由镜像开关派生），两者都是引擎 DrawTurret.load() 认的原生 region 名，无需写 json；已存在则不覆盖。",
         "",
         "[gold]每个分贴图下的「武器」展开区（11/7 合并后）[]",
         "紧跟分贴图行的顺序：① 弹药表（本门独立，一行 = 弹药 + 它消耗的资源）② 射击频率（装填时间 / 每次发数）③ 开火点 Fire Point ④ 镜像射击 Mirror Fire（仅勾了「镜像 Mirror」时出现）⑤ 射击模式 shoot；再往下是默认收起的「更多武器参数」。电力/热量那两行已从武器区移除，改到下方每一条弹药行里各填各的（见「附加消耗」说明）。武器参数里的「左右镜像」复选框已移除（与分贴图行的「镜像 Mirror」重复，详见下方开火点说明）。",
         "[green]开火点 Fire Point（对齐单位武器贴图）[]：展开某层的「武器」参数后，预览画布出现黄色「×」十字，就是这门武器的子弹出生位置；勾了该层「镜像 Mirror」还会在 X 反向处出现橙色「×」。X/Y 输入框直接改坐标（沿用运行时 fireX/fireY，贴图像素坐标，不新增 json 键）；勾选「显示开火点」控制十字显隐；点「开火点(箭头移)」把画布四箭头切成移动开火点（再点「移动层」切回），也可直接按住十字拖动（黄色 × = 源门，橙色 × = 镜像侧；镜像侧拖动自动把 X 取反）。镜像侧拖动会把 X 取反写回本门，与单位武器 fireCrossM 同款；状态栏实时回显「开火点:X,Y」。运行时 weaponFire 用 (fireX+shootX, fireY+shootY)×0.25 定位子弹，镜像侧由 mirroredWeaponSpec 把 fireX/shootX 取反 ⇒ 预览=游玩同源。「更多武器参数 → 开火与精度」里的「射击X/Y偏移」(shootX/shootY) 是叠加在开火点上的微调，仍可单独填。",
         "[green]是否成为武器[]：每层行内新增「是否成为武器」勾选框，默认不勾（该层不是武器、不展开武器数据）；勾选后该层成为一门独立武器并在其下方展开武器参数，每个参数仍可单独改。注意：这里「按分贴图独立创建」指整门武器按分贴图独立创建（不再全炮塔共用），并不等于「参数被锁死」——每个参数仍可单独改。勾选该层「镜像 Mirror」后会自动再派生一门镜像武器（开火点 X 取反）：它是独立实例，各自独立装填计时、独立扣除资源、独立射出弹药，不共用本门的消耗与冷却；和单位 Weapon.mirror 生成配对武器的逻辑一致，界面上不新增行数。",
         "「不消耗资源射出的弹药」入口已删除：原来那一栏（手填弹种名 / 选择已编辑子弹 / 左侧资源消耗总开关）与下方弹药表功能重复，现在同样的效果直接在弹药表里做 —— 行内「选择子弹」定打什么弹，「选择资源」选固体/液体/气体，资源选「空」= 不消耗资源、照常开火。老内容里已经写在 weapon 上的 bullet / ammo 仍会照旧编译与运行，不会失效。",
         "[green]「射击频率」金色标题[]：下面一行是【装填时间】与【每次发数】，两项都按本门武器独立；留空即跟随炮塔 reload / 引擎默认。",
         "「装填时间」（本门装填耗时，帧；即原版 Weapon.reload）：60 帧 = 1 秒（1 帧 = 1/60 秒，引擎按 tick 计，不是「发/秒」也不是倒数）；填 60 = 每秒一发、填 30 = 每秒两发、填 120 = 每两秒一发。留空=跟随炮塔 reload；填上=本门用自己这个值。它可改是因为「本门独立」允许覆盖炮塔默认，空与不空是两种明确意图，并非表述歧义。注意：这里不是「弹夹容量」（Mindustry 武器没有弹夹容量字段），就是两次开火之间的装填时间。",
         "武器块里的「消耗资源」整列已删除：资源与弹药的对应关系统一由下方「弹药表（ammoTypes）」定义（一行 = 一种资源 → 它射出的弹药），在武器块里再选一次资源属于同义重复。弹药入口只保留这张表：某行资源选「空」即不消耗资源（不校验、不扣减、不卡发射）。",
         "[green]附加消耗（电力/热量）[]：已下放到【每一条弹药行】，并在同一行尾（不再单开第二排）：`数量 发/个  [__] 电力/发  [__] 热量/发  删除`，0/空 = 不消耗。电力从电网电池扣（每发扣除，不足则本门停火）；热量按本帧热源供给（heatReq）判定、不扣库存。规则是「打哪颗弹扣哪颗的电力/热量」：依次/随机射击每发只扣选中那颗的；同时射击按实际打出去的每颗逐颗累加。主弹药行的值写进本门 powerPerShot/heatPerShot，同资源第 2 条起写进 ammoAltPower/ammoAltHeat，空资源行写进块级 freeAmmoPower/freeAmmoHeat。三条消耗先全部校验、通过后才一起扣，不会出现「扣了铜却因电力不足白丢」。",
         "[orange]重要[]：这一版武器区不再有内联子弹入口，弹药一律走弹药表 —— 打什么弹就在那行「选择子弹」，不想消耗资源就把该行资源选「空」。老内容里已在 weapon 上导入过内联子弹的，运行时仍按【自带弹药】处理（不吃资源，也不会出现「配了子弹却一枪不放」），同样可以再改到弹药表。",
         "弹药表里的「数量」= 装填 1 个该资源能给多少发（发/个）：留空 = 1 个资源打 1 发，填 3 = 每 3 发只扣 1 个。只对消耗该资源的行生效；资源选「空」的行没有任何资源，照常开火。",
         "弹药表是一张表：一行 = 一颗弹药 + 它的资源消耗，资源可以是固体/液体/气体，也可以选「空（不消耗资源）」；想把某行换到另一类资源，直接点该行「选择资源」就地互换（弹窗恒为 固体 | 液体 | 气体 三列），子弹和数量都留在这行。",
         "数量口径：固体 = 装填 1 个资源给多少发（发/个），液体/气体 = 每发消耗多少单位（单位/发），0 或不填 = 不消耗、照常开火。资源=空的行没有任何资源，数量不可填。",
         "同一资源的弹药可以有多行，第 2 条起由行内「使用方式」的四个开关决定怎么打：不使用（默认，等于休眠）、依次射击（与主弹轮流）、同时射击（每发跟主弹一起打出去）、随机射击（与主弹等概率随机）。开关点一下立即生效。同时射击打几颗就按几倍扣「资源」（「每 N 发扣 1 个」的记法也按子弹数对齐，不会白嫖）；电力/热量按每颗自己的每发值逐颗累加（不是乘弹数）。资源选「空」的多条也走同一套开关（不消耗资源，怎么打都不扣资源）；只有弹药还没填的行不给这组开关。",
         "写盘时这张表会被拆成引擎三张键表：固体 → ammoTypes（引擎只认物品），液体/气体 → liquidAmmoTypes，资源=空 → freeAmmoTypes。这张表是炮塔级的，本炮塔所有武器共用。",
         "「每次发数」= 一次开火（一次触发）射出的子弹数量；开火点 X/Y 决定子弹从贴图的哪个像素位置射出（可在画布上拖动十字、用箭头移动，或点开火点右侧的「选中 Select」把本层定为当前开火点后再用箭头微调）。多门武器时画布会同时显示每个已启用武器的开火点：当前武器=黄色大十字，其余=灰色小十字；点/拖任一灰十字即把它切换为当前武器；选中开火点后箭头目标会切到该开火点，可直接用箭头微调。选中按钮之间互斥，同一时刻只选中一个对象：选中层行会取消开火点选中（十字随之隐藏），选中任意开火点会取消层选中；「选贴图」完成后若本层是武器，也会把开火点选中切到该层。",
         "[green]「镜像射击 Mirror Fire」[]：只在本层勾了「镜像 Mirror」时出现。同时射击=左右两根同帧齐射；交替射击=每次只开一侧、左右轮换（原版双管就是这样）。",
         "[green]「左右镜像」已从本展开区移除[]：旧的 weapon.mirror 只让同一门武器在 -x 额外再发一组弹，共用一次资源扣除、一次冷却、同一弹种；而分贴图行的「镜像 Mirror」开关会派生翻转副本 + 一门【独立武器】（独立冷却/扣资源/射弹），两者叠用反而双份开火 ⇒ 重复且更弱。老内容里已勾选的 mirror 仍会被编译进 animSpec 并由运行时读取，不会失效；层武器与镜像副本各自独立。",
         "留空的参数一律沿用引擎默认；改动后点底部「保存」写盘并自动编译 animSpec、切到对应运行时类（无需先打包）。",
         "[green]图标[]：点「框选编辑」以总预览贴图为源，(X,Y) 移动有界总框选预览；框选内容即最终图标（预览=保存），重新打包后生效。点「清除图标」恢复默认图标。图标行只显示当前状态（默认 / 已自定义）。",
         "",
         "[gold]每门武器（全参数独立，对齐单位 Weapon）[]",
         "每个分贴图勾选「是否成为武器」后展开的「武器」区就是一门完整武器：射程/索敌/后坐/精度/转速/预热/弹道/音效/连续武器等全部按门独立，不再有全炮塔共用的顶层武器参数；字段与单位 mindustry.type.Weapon 一一对应。勾选该层「镜像 Mirror」会再派生一门镜像独立武器。",
         "（原「独立武器列表 / + 添加武器」入口已移除，武器只走每层的「是否成为武器」勾选，避免重复入口；旧存档含 texWeapons 仍会被编译加载，零回归。）",
         "三系可用：ItemTurret→newtest.TurretBarrel，PowerTurret→newtest.TurretPowerBarrel，LaserTurret→newtest.TurretLaserBarrel；无独立武器时旧行为完全不变。",
         "开火权：只要有启用的层武器，炮塔基础弹药就不再自动射击（否则会「设了子弹却还是吐默认铜弹」）——开火完全由每门层武器按自己的装填时间/子弹/资源决定。没有层武器时旧行为完全不变。额外武器由每 tick 的 update() 驱动，主弹药耗尽也不会拖停它们（层武器发射不查主弹药）；主弹药为空时炮塔仍会自己索敌并转向。能量炮塔主弹种是 shootType，独立子弹优先于弹药表；不支持 animSpec 分贴图动画渲染（DrawTurretBarrel 会强转 TurretBarrel）。",
         "",
         "[gold]加成消耗[]",
         "额外消耗提升性能；不填=无加成。计量单位：物品=个，液体=千单位。",
         "[red]注意：电力没有原版加成字段[]，填 power 作加成会被静默忽略。",
         "旧的全局「武器（射出弹药 / 消耗资源）」区块已删除：资源与弹药现在都按每门独立武器配置；已有 consume 数据仍原样保留写回。",
         "",
         "[gold]波浪参数（持续激光）[]",
         "持续激光由程序绘制：分段=光束等分份数（越大波形越平滑）；幅度=波形横向摆动幅度(像素，越大蛇形越明显)；频率=波形振荡密度（越大波浪越密）。"
      };
      // 11/14：水面内容的长说明以前直接铺在「水」区块里（界面被文字占满且整体偏左），现在收进本弹窗并排在最前，
      // 打开水面内容的「帮助」第一眼看到的就是它；其它类别仍按原顺序。
      java.util.List<String> allLines = new java.util.ArrayList<>();
      if (isOreContent()) {
         for (String s : oreHelpLines()) {
            allLines.add(s);
         }
         allLines.add("");
      }
      if (isWaterFloorContent()) {
         for (String s : waterHelpLines()) {
            allLines.add(s);
         }
         allLines.add("");
      }
      // 11/28：液体/气体的「主色 + 光」说明以前铺在本体上，现在剪切进本弹窗并排在最前
      if (isLiquidContent()) {
         for (String s : liquidHelpLines()) {
            allLines.add(s);
         }
         allLines.add("");
      }
      // 11/23：腿长 / 单条腿预览 / 两个「工」/ 主预览含腿 的说明统一收进「帮助」，页面只留控件
      if (isLegsUnitContent()) {
         for (String s : legsHelpLines()) {
            allLines.add(s);
         }
         allLines.add("");
      }
      // 12/3：射线弹药的「光芒散布 / 逐层开关 / 渐变色 / 颜色序列」说明从本体剪切到这里
      try {
         String beamType = root == null ? "" : root.getString("type", "");
         // 12/3：屏幕震荡开关在「有 shake 字段的弹药」上都会出现（含通用持续光束），说明同样要能打开
         if (isBeamGradientType(beamType) || isLaserColorsType(beamType) || AmmoEditorUI.typeHasField(beamType, "shake")) {
            for (String s : beamHelpLines()) {
               allLines.add(s);
            }
            allLines.add("");
         }
         // 12/4 射线「是否应用柔光」的说明（只有本 Mod 那三个瞬时光束类有这个开关）
         if (isSoftGlowType(beamType)) {
            for (String s : softGlowHelpLines()) {
               allLines.add(s);
            }
            allLines.add("");
         }
      } catch (Throwable ignored) {
      }
      for (String s : lines) {
         allLines.add(s);
      }
      for (String s : allLines) {
         inner.add(s).left().wrap().width(UIUtil.fitW(620.0F));
         inner.row();
      }
      ScrollPane sp = new ScrollPane(inner);
      d.cont.add(sp).grow();
      d.addCloseButton();
      d.show();
   }

   private static void importPartFile(String var0) {
      FilePick.pickFile("导入部件贴图 " + var0, new String[]{"*.png"}, "PNG 图片", var1 -> {
         try {
            if (var1 == null || var1.trim().isEmpty()) {
               return;
            }

            File var2 = new File(var1);
            if (!var2.isFile()) {
               Vars.ui.showInfoToast("未选择文件", 2.0F);
               return;
            }

            Path var3 = spriteOutDir();
            Files.createDirectories(var3);
            Files.copy(var2.toPath(), var3.resolve(var0 + ".png"), StandardCopyOption.REPLACE_EXISTING);
            Vars.ui.showInfoToast("已导入 → sprites/" + spriteSubDir() + "/" + var0 + ".png", 2.5F);
            refreshBaseRow();
         } catch (Throwable var4) {
            Vars.ui.showInfoToast("导入失败: " + var4, 3.0F);
         }
      });
   }

   private static String contentName() {
      try {
         String var0 = root.getString("name", "");
         if (var0 != null && !var0.isEmpty()) {
            return var0;
         }
      } catch (Exception var1) {
      }

      return file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
   }

   /** 纯函数：folderName → 贴图子目录名（取路径最后一段，缺省 blocks） */
   public static String spriteSubDirOf(String folder) {
      String v = folder == null ? "blocks" : folder.replace('\\', '/');
      int i = v.lastIndexOf('/');
      return (i >= 0 ? v.substring(i + 1) : v).trim();
   }

   /**
    * 纯函数（可单测）：内容类型 + 文件夹默认子目录 → 实际贴图子目录。
    * <p>地板族（Floor/SteamVent/ShallowLiquid/OreBlock）必须落在 sprites/blocks/environment/：
    * 引擎 mindustry/mod/Mods.getPage() 只看路径是否含 "sprites/blocks/environment"，
    * 含则 PageType.environment（与 grass1 同一图集页 sprites4.png），否则 PageType.main；
    * 而 FloorRenderer$FloorRenderBatch.draw() 对来自别的页的 region 一律改画 env-error
    * （32×32 白底「Wrong texture folder」）—— 这就是 Mod 水面在游玩/编辑器里显示成空白的原因。
    */
   public static String spriteSubDirFor(String type, String folderSub) {
      try {
         if (type != null && !type.isEmpty() && BlockSpriteGroups.isFloorishEnvType(type)) {
            return "blocks/environment";
         }
      } catch (Throwable ignored) {
      }
      return folderSub;
   }

   private static String spriteSubDir() {
      String base = spriteSubDirOf(folderName);
      String type = null;
      try {
         type = root == null ? null : root.getString("type", "");
      } catch (Exception ignored) {
      }
      return spriteSubDirFor(type, base);
   }

   private static void importVanillaTex(JsonValue var0, String var1, String var2) {
      // 空贴图（名称留空）：region 写一张全透明主体贴图并删掉 region 字段；其它字段把名称清空 —— 都等于不显示
      if (var2 == null || var2.trim().isEmpty()) {
         if (var1.equals("region")) {
            if (!PaintUI.writeEmptySprite(mod, null, contentName())) {
               Vars.ui.showInfoToast("空贴图写入失败", 2.5F);
               return;
            }
            removeField(var0, "region");
         } else {
            setField(var0, var1, "");
         }
         save();
         Vars.ui.showInfoToast("已设为空贴图：" + (var1.equals("region") ? "主体贴图" : fieldCn(var1)) + " 已清空（不显示）", 2.5F);
         refreshAndReopen();
         return;
      }
      int var3 = -1;
      int var4 = -1;

      try {
         String var5 = root.getString("type", "");
         if (var5.endsWith("Wall") || var5.equals("Build") || var5.equals("Block")) {
            int var6 = Math.max(1, root.getInt("size", 1));
            var3 = var4 = var6 * 32;
         } else if (var5.equals("Item") || var5.equals("Status") || var5.equals("Weather") || var5.equals("Liquid")) {
            var4 = 32;
            var3 = 32;
         }
      } catch (Exception var7) {
      }

      boolean var8 = var1.equals("region");
      boolean var9 = PaintUI.importVanillaToProject(var2, mod, var3, var4, null, var8 ? contentName() : var2);
      if (!var9) {
         Vars.ui.showInfoToast("导入原版贴图失败：" + var2 + "（该贴图不存在或尺寸过大）", 2.0F);
      } else {
         maybeShrinkBulletSprite(var1, var8 ? contentName() : var2);
         if (var8) {
            PaintUI.deleteSpriteDir(mod, spriteSubDir(), contentName());
         }

         if (var8) {
            SpriteTransformUI.clearTransformOnImport(root, ModManager.projectRoot(mod).resolve("sprites").resolve(contentName() + ".png.orig"));
         }

         if (var8) {
            removeField(var0, "region");
         } else {
            setField(var0, var1, var2);
         }

         save();
         Vars.ui.showInfoToast("已导入原版贴图 " + var2 + " → " + (var1.equals("region") ? "主体贴图" : fieldCn(var1)), 2.0F);
         refreshAndReopen();
      }
   }

   private static void importTexToField(JsonValue var0, String var1) {
      FilePick.pickFile("导入贴图到 " + var1, new String[]{"*.png", "*.jpg", "*.jpeg"}, "图片 (png/jpg)", var2 -> importTexPath(var0, var1, var2));
   }

   private static void importTexPath(JsonValue var0, String var1, String var2) {
      try {
         if (var2 == null || var2.trim().isEmpty()) {
            return;
         }

         File var3 = new File(var2);
         if (!var3.isFile()) {
            Vars.ui.showInfoToast("未选择文件", 2.0F);
            return;
         }

         boolean var4 = var1.equals("region");
         String var5 = var4 ? contentName() : var3.getName().replaceFirst("\\.[^.]+$", "");
         Path var6 = ModManager.projectRoot(mod).resolve("sprites");
         Files.createDirectories(var6);
         Path var7 = var6.resolve(var5 + ".png");
         if (!var4 && Files.exists(var7)) {
            Vars.ui.showInfoToast("已存在 " + var7.getFileName() + "，请重命名源文件", 2.5F);
            return;
         }

         Files.copy(var3.toPath(), var7, StandardCopyOption.REPLACE_EXISTING);
         maybeShrinkBulletSprite(var1, var5);
         if (var4) {
            PaintUI.deleteSpriteDir(mod, spriteSubDir(), contentName());
         }

         if (var4) {
            SpriteTransformUI.clearTransformOnImport(root, ModManager.projectRoot(mod).resolve("sprites").resolve(contentName() + ".png.orig"));
         }

         if (var4) {
            removeField(var0, "region");
         } else {
            setField(var0, var1, var5);
         }

         save();
         Vars.ui.showInfoToast("已导入 " + var3.getName() + " → " + (var4 ? "主体贴图" : fieldCn(var1)), 2.0F);
         refreshAndReopen();
      } catch (Throwable var8) {
         Vars.ui.showInfoToast("导入失败: " + var8, 2.0F);
      }
   }

   /** 弹丸类导入贴图后，按「贴图缩小处理」开关把文件缩放到子弹原生尺寸（52px 长边），保留宽高比 */
   private static void maybeShrinkBulletSprite(String var1, String var2) {
      if (!bulletShrinkOnImport) return;
      if (!isBallBullet()) return;
      if (!var1.equals("sprite") && !var1.equals("backSprite")) return;
      Path p = ModManager.projectRoot(mod).resolve("sprites").resolve(var2 + ".png");
      if (Files.isRegularFile(p)) shrinkPngToBullet(p);
   }

   /** 把 png 等比缩放，使长边不超过 52px（子弹原生贴图尺寸）；纯净像素重采样，不依赖 GL。 */
   private static void shrinkPngToBullet(Path var0) {
      try {
         Pixmap src = new Pixmap(new Fi(var0.toFile()));
         int sw = src.getWidth(), sh = src.getHeight();
         if (sw <= 0 || sh <= 0) { src.dispose(); return; }
         int target = 52;
         float scale = Math.min(1.0F, (float) target / Math.max(sw, sh));
         if (scale >= 0.999F) { src.dispose(); return; }   // 已不大于目标，无需缩小
         int tw = Math.max(1, Math.round(sw * scale));
         int th = Math.max(1, Math.round(sh * scale));
         Pixmap out = new Pixmap(tw, th);
         out.fill(0);
         for (int y = 0; y < th; y++) for (int x = 0; x < tw; x++) {
            int sx = (int) (x / (float) tw * sw);
            int sy = (int) (y / (float) th * sh);
            if (sx >= sw) sx = sw - 1;
            if (sy >= sh) sy = sh - 1;
            out.setRaw(x, y, src.getRaw(sx, sy));
         }
         src.dispose();
         PixmapIO.writePng(new Fi(var0.toFile()), out);
         out.dispose();
      } catch (Throwable ignored) {
      }
   }

   private static void importSndToField(JsonValue var0, String var1) {
      FilePick.pickFile("导入音频到 " + var1, new String[]{"*.ogg", "*.mp3"}, "音频 (ogg/mp3)", var2 -> importSndPath(var0, var1, var2));
   }

   // ===== 11/8 钻头预览「播放挖掘动画」：在编辑器预览里模拟真实挖矿（与真正游玩一致）=====
   /** 按钮态：true = 正在挖（warmup 目标 1）。停挖时先渐降 warmup 再收尾，所以它不等于「定时器在跑」。 */
   static boolean drillPlayMining = false;
   /** 定时器是否在跑：挖掘中或「停止后 warmup 还在衰减」都为 true。 */
   static boolean drillPreviewActive = false;
   static float drillWarmup = 0f;          // 0..1，仿 Drill.warmup（用 approachDelta 同款步长渐变）
   static float drillTimeDrilled = 0f;     // 累计挖掘「帧」（原版 +warmup*delta ⇒ 每秒 +60warmup），驱动转角
   static float drillAnimTime = 0f;        // 累计动画时间（秒），驱动 rim 脉动
   static Item drillMineItem = null;      // 当前主导矿物（仿 Drill.dominantItem）
   static Image drillRotActor, drillRimActor, drillItemActor, drillTopActor, drillRotMirrorActor;
   static TextButton drillPlayBtn = null;
   static Timer.Task drillMiningTask = null;
   // 播放前的基准状态（停止时还原，避免把用户为这些层设置的设计角度 / 着色覆盖掉）：
   //  · 旋转件基准角 = 层的设计 rot（drawTexLayer 初始 setRotation(rot)）；
   //  · 镜像副本基准 = -rot；
   //  · rim / item 基准色 = 层 tint（默认白）。
   static float drillRotBase = 0f, drillRotMirBase = 0f;
   static final float[] drillRimBaseCol = {1f, 1f, 1f, 1f};
   static final float[] drillItemBaseCol = {1f, 1f, 1f, 1f};
   // 原版外延发热默认暖色（Drill 默认 heatColor = (1, 0.33, 0.07)）。
   static final float DRILL_HEAT_R = 1f, DRILL_HEAT_G = 0.33f, DRILL_HEAT_B = 0.07f;

   /** 复位挖掘动画状态（打开/重开/退出界面时调用，避免定时器残留引用已销毁的 actor）。 */
   private static void resetDrillMiningState() {
      drillPlayMining = false;
      drillPreviewActive = false;
      cancelDrillMiningTask();
      drillWarmup = 0f; drillTimeDrilled = 0f; drillAnimTime = 0f; drillMineItem = null;
      drillRotActor = drillRimActor = drillItemActor = drillTopActor = drillRotMirrorActor = null;
      if (drillPlayBtn != null) drillPlayBtn.setText("播放挖掘动画");
   }

   private static void cancelDrillMiningTask() {
      if (drillMiningTask != null) {
         try { drillMiningTask.cancel(); } catch (Throwable ignored) {}
         drillMiningTask = null;
      }
   }

   /** 钻头内建层（rotator/top/rim/item）在画布里由 drawTexLayerGroup 统一画出，这里把它们抓成可动 actor。 */
   private static void collectDrillPreviewActors() {
      drillRotActor = drillRimActor = drillItemActor = drillTopActor = drillRotMirrorActor = null;
      if (lyrData == null || lyrImgs == null) return;
      int n = Math.min(lyrData.size(), lyrImgs.size());
      for (int i = 0; i < n; i++) {
         JsonValue lv = lyrData.get(i);
         if (lv == null || !lv.isObject()) continue;
         String b = lv.getString("builtin", "");
         Image img = lyrImgs.get(i);
         if (AnimWall.BUILTIN_ROTATOR.equals(b)) {
            drillRotActor = img;
            drillRotMirrorActor = lyrMirrorImgs.get(lv);   // 镜像副本一并抓取（旋转取反）
            // 基准角取「层设计 rot」而非 img 当前角：collect 也可能在播放中被再次调用，读层数据恒为设计值
            drillRotBase = lv.getFloat("rot", 0f);
            drillRotMirBase = -drillRotBase;
         } else if (AnimWall.BUILTIN_RIM.equals(b)) {
            drillRimActor = img;
            // 基准色取「层的 tint」而不是 actor 当前色：播放中再次 collect 时 actor 已着发热色，
            // 用它当基准会把暖色记成设计色，停机后就再也回不到原样。
            capTint(drillRimBaseCol, lv);
         } else if (AnimWall.BUILTIN_ITEM.equals(b)) {
            drillItemActor = img;
            capTint(drillItemBaseCol, lv);
         } else if (AnimWall.BUILTIN_TOP.equals(b)) {
            drillTopActor = img;
         }
      }
   }

   /** 把层的 tint（乘法着色，默认白）与该层 alpha 存进 float[4]，作为该层「编辑态」外观。 */
   private static void capTint(float[] dst, JsonValue lv) {
      float[] t = AnimWall.parseTint(lv == null ? "" : lv.getString("tint", ""));
      dst[0] = t[0]; dst[1] = t[1]; dst[2] = t[2];
      dst[3] = lv == null ? 1f : Mathf.clamp(lv.getFloat("alpha", 1f), 0f, 1f);
   }

   /** 选一个代表矿物：优先 root.itemDrop，否则取内容列表里第一个有效物品（仅用于预览着色）。 */
   private static Item pickMineItem() {
      try {
         String drop = root.getString("itemDrop", "");
         if (!drop.isEmpty()) {
            for (Item it : Vars.content.items()) if (it != null && drop.equals(it.name)) return it;
         }
         for (Item it : Vars.content.items()) if (it != null) return it;
      } catch (Throwable ignored) {}
      return null;
   }

   private static void toggleDrillMining() {
      if (drillPlayMining) stopDrillMining(); else startDrillMining();
   }

   private static void startDrillMining() {
      if (!isDrillContent()) return;
      collectDrillPreviewActors();
      drillPlayMining = true;
      drillPreviewActive = true;
      if (drillMineItem == null) drillMineItem = pickMineItem();
      // 不重置 warmup / timeDrilled：连续「停→开」时接着原状态继续升温/转，与真正游玩一致。
      if (drillMiningTask == null) {
         drillMiningTask = Timer.schedule(new Timer.Task() {
            @Override public void run() { tickDrillMining(); }
         }, 0f, 1f / 60f);
      }
      updateDrillPlayBtn();
   }

   /**
    * 停止挖掘。**不瞬间归零**：只把 warmup 目标改成 0，由定时器按原版 warmupSpeed 逐帧衰减
    * （≈1/warmupSpeed 帧，默认 0.015 ⇒ 约 1.1 秒），期间旋转件继续按冻结角停住、
    * 外延发热慢慢暗下去、矿物图标淡回本色，最后才收尾回编辑态 —— 与真正游玩「停止挖掘」一致。
    */
   private static void stopDrillMining() {
      drillPlayMining = false;
      updateDrillPlayBtn();
      if (!drillPreviewActive) {
         applyDrillIdle();   // 定时器没在跑（例如刚打开界面）⇒ 直接回编辑态
      }
   }

   /** 收尾：warmup 已降到 ≈0，停掉定时器并把 4 层恢复成「编辑态」外观（角度保持停住的位置）。 */
   private static void finishDrillPreview() {
      drillPreviewActive = false;
      cancelDrillMiningTask();
      applyDrillIdle();
      updateDrillPlayBtn();
   }

   /** 回到编辑态外观：rim 回到冷机底光（仍加法混合）、item 恢复层本色；旋转件保持当前（冻结）角度。 */
   private static void applyDrillIdle() {
      drillWarmup = 0f;
      drillAnimTime = 0f;
      setRimGlow(true);
      if (drillRimActor != null) {
         drillRimActor.visible = true;
         drillRimActor.setColor(drillRimBaseCol[0] * AnimWall.rimHeatMix(DRILL_HEAT_R),
            drillRimBaseCol[1] * AnimWall.rimHeatMix(DRILL_HEAT_G),
            drillRimBaseCol[2] * AnimWall.rimHeatMix(DRILL_HEAT_B), AnimWall.RIM_IDLE_ALPHA * drillRimBaseCol[3]);
      }
      if (drillItemActor != null) {
         drillItemActor.visible = true;
         drillItemActor.setColor(drillItemBaseCol[0], drillItemBaseCol[1], drillItemBaseCol[2], drillItemBaseCol[3]);
      }
   }

   private static void updateDrillPlayBtn() {
      if (drillPlayBtn != null) drillPlayBtn.setText(drillPlayMining ? "停止挖掘" : "播放挖掘动画");
   }

   /** rim 层是 GlowImage 时切换加法混合；不是（退化 / 没有 rim 层）时安全跳过。 */
   private static void setRimGlow(boolean glow) {
      if (drillRimActor instanceof GlowImage) {
         ((GlowImage) drillRimActor).glow = glow;
      }
   }

   /**
    * 定时器每帧推进，逐项对齐原版 Drill.DrillBuild：
    *  · updateTile：{@code warmup = Mathf.approachDelta(warmup, 挖/不挖 ? 1/0, warmupSpeed)}；
    *                {@code timeDrilled += warmup * delta()}（每帧，delta≈1 ⇒ 每秒 +60·warmup）；
    *  · draw：rotator 转角 = timeDrilled * rotateSpeed；rim alpha = warmup * 0.6 * (0.7 + |sin|) 加法混合；
    *          item 在 dominantItem 存在时着矿物色。
    * 因此「暖机」和「停机」都是渐变的，不会一按就跳/一放就静止。
    */
   private static void tickDrillMining() {
      if (!drillPreviewActive) { cancelDrillMiningTask(); return; }
      // 三个可动 actor 全不存在（该钻头没有对应内建层）⇒ 无可播放，直接收尾
      if (drillRotActor == null && drillRimActor == null && drillItemActor == null) { finishDrillPreview(); return; }

      float ws = root.getFloat("warmupSpeed", 0.015f);
      if (ws <= 0f || ws > 0.5f) ws = 0.015f;          // 原版默认 0.015；异常值兜底
      drillWarmup = Mathf.approach(drillWarmup, drillPlayMining ? 1f : 0f, ws);
      drillAnimTime += 1f;                              // 与运行时 Time.time 同为「帧」，脉动速度才一致
      drillTimeDrilled += drillWarmup;                  // 原版 timeDrilled += warmup * delta()（delta≈1 帧）

      float rs = root.getFloat("rotateSpeed", 0f);
      if (rs == 0f) rs = 2f;                            // 与原版 Drill 默认 rotateSpeed 一致
      // scene2d 正角=屏幕顺时针，世界正角=逆时针 ⇒ 取负，画面上与游玩同向。timeDrilled 停了角就冻结。
      float spin = -drillTimeDrilled * rs;
      if (drillRotActor != null) { drillRotActor.setRotation(drillRotBase + spin); }
      if (drillRotMirrorActor != null) { drillRotMirrorActor.setRotation(drillRotMirBase - spin); }

      // 外延发热：始终加法混合（冷机 = 底光 RIM_IDLE_ALPHA，开采中按 warmup 脉动增强到 1）。
      // 公式与 AnimWall.drawDrillLayer 的 rim 分支逐字一致 ⇒ 预览=游玩同源；
      // 用加法混合才不会把 rim 画成「一圈不透明橙黄贴纸」（用户反馈「热辉光不正确」）。
      if (drillRimActor != null) {
         drillRimActor.visible = true;
         setRimGlow(true);
         float sA = 0.3f;
         float pulse = 1f - sA + Mathf.absin(drillAnimTime, 3f, sA);     // 0.7 .. 1.3
         float a = Mathf.clamp(AnimWall.RIM_IDLE_ALPHA + (1f - AnimWall.RIM_IDLE_ALPHA) * drillWarmup * pulse, 0f, 1f);
         // heatColor × 层 tint（heatColor 只混 50%，保留贴图自带的黄橙）：与 AnimWall.drawDrillLayer 同一乘法。
         drillRimActor.setColor(drillRimBaseCol[0] * AnimWall.rimHeatMix(DRILL_HEAT_R),
            drillRimBaseCol[1] * AnimWall.rimHeatMix(DRILL_HEAT_G),
            drillRimBaseCol[2] * AnimWall.rimHeatMix(DRILL_HEAT_B), a * drillRimBaseCol[3]);
      }

      // 矿物图标：原版是「脚底下有矿（dominantItem != null）就一直显示并着矿物色」，
      // 与是否正在挖无关 ⇒ 这里同样只在有代表矿物时着色显示，停挖后保持（淡回本色由收尾负责）。
      if (drillItemActor != null) {
         if (drillMineItem != null) {
            drillItemActor.visible = true;
            float t = Mathf.clamp(drillWarmup / 0.3f, 0f, 1f);
            drillItemActor.setColor(
               drillItemBaseCol[0] + (drillMineItem.color.r - drillItemBaseCol[0]) * t,
               drillItemBaseCol[1] + (drillMineItem.color.g - drillItemBaseCol[1]) * t,
               drillItemBaseCol[2] + (drillMineItem.color.b - drillItemBaseCol[2]) * t,
               1f);
         } else {
            drillItemActor.visible = false;
         }
      }

      // 已停机且冷透 ⇒ 收尾（此时一切早已回到静态外观，收尾只是停定时器）
      if (!drillPlayMining && drillWarmup <= 0.001f) {
         finishDrillPreview();
      }
   }

   /**
    * 在「主体贴图」与「多贴图（合成层）」总编辑之间插入「播放挖掘动画」按钮（仅钻头）。
    * 白边便于识别；点击=开始挖掘预览、再点=停止（toggle，与「选中」按钮同款手感）；开始/停止与真正游玩开采一致。
    * 用 wrap 容器承载白边：Table 背景先画、按钮后画，故 border 用 pad 留出可见边距。
    */
   private static void insertDrillPlayButton(Table var0) {
      Table wrap = new Table();
      wrap.setBackground(drillPlayBorder());   // 白边（播放中变亮绿）
      wrap.margin(3.0F, 3.0F, 3.0F, 3.0F);   // 留出边框可见的边距（否则按钮底色会盖住边线）
      drillPlayBtn = new TextButton(drillPlayMining ? "停止挖掘" : "播放挖掘动画", Styles.flatt);
      drillPlayBtn.clicked(() -> toggleDrillMining());   // clicked 每次点击必触发，比 changed 可靠
      wrap.add(drillPlayBtn).size(220.0F, 40.0F);
      var0.add(wrap).padTop(6.0F).padBottom(2.0F);
      var0.row();
   }

   /** 播放按钮白边 drawable：默认白边便于识别，播放中变亮绿边 —— 用 4 条 1px 白线沿容器外延描边。 */
   private static BaseDrawable drillPlayBorder() {
      return new BaseDrawable() {
         @Override
         public void draw(float x, float y, float w, float h) {
            float t = 2.6F;
            // 挖掘中=亮绿；已停止但还在降温=淡黄（提示「正在渐停」）；静止=白。
            if (drillPlayMining) {
               Draw.color(0.40F, 1.0F, 0.55F, 1.0F);
            } else if (drillPreviewActive) {
               Draw.color(1.0F, 0.88F, 0.45F, 1.0F);
            } else {
               Draw.color(1.0F, 1.0F, 1.0F, 1.0F);
            }
            Draw.rect(Core.atlas.white(), x + w / 2.0F, y + t / 2.0F, w, t);
            Draw.rect(Core.atlas.white(), x + w / 2.0F, y + h - t / 2.0F, w, t);
            Draw.rect(Core.atlas.white(), x + t / 2.0F, y + h / 2.0F, t, h);
            Draw.rect(Core.atlas.white(), x + w - t / 2.0F, y + h / 2.0F, t, h);
            Draw.reset();
         }
      };
   }

   private static int renderDrillTex(Table var0) {
      // 11/8：钻头 4 个部件（rotator/top/rim/item）已并入下方「多贴图（合成层）」，
      // 成为带 builtin 标记的内建分贴图层，与炮管一样可自由编辑 位置/缩放/旋转/层级/动画。
      // 先自愈补图（保证对应 .png 存在，登记内建层时才不会落空）。
      ensureDrillSprites();
      var0.add("[#ffd580]钻头贴图组 Drill textures[]").center().expandX().padTop(6.0F);
      var0.row();
      var0.add("4 个部件（[yellow]旋转钻头 / 顶部覆盖 / 外延发热 / 矿物图标[]）已并入下方「[yellow]多贴图（合成层）[]」，" +
         "与炮管一样可自由编辑 位置/缩放/旋转/层级，并各自添加动画。")
         .center().expandX().wrap().width(720.0F).color(Color.lightGray).padTop(2.0F);
      var0.row();
      // 11/8：原来的 drawSpinSprite / drawRim / drawMineItem 三个「绘制开关」已删除。
      // 它们原本是引擎 Drill 的字段，新生成钻头默认全 false ⇒ 进图只剩底板+顶盖（用户反馈「不显示钻贴图」）。
      // 4 部件现由分贴图接管，进图一律按原版规则绘制（开采时旋转/发热/显示矿物），不再需要这三个开关。
      var0.add("进图后部件行为与原版钻头一致：[yellow]开采时[] 旋转钻头按 rotateSpeed 转动、外延发热发光、矿物图标着矿物色；" +
         "[yellow]停挖后[] 转角冻结、辉光亮暗渐变回落。")
         .center().expandX().wrap().width(720.0F).color(Color.lightGray).padTop(2.0F);
      var0.row();
      Table varSp = var0.table().get();
      varSp.add("旋转速度 rotateSpeed(度/帧)").left().padRight(6.0F);
      TextField varRt = new TextField(root.has("rotateSpeed") ? String.valueOf(Math.abs(root.getFloat("rotateSpeed", 0.0F))) : "");
      varRt.setMessageText("如 2.0");
      varRt.setMaxLength(8);
      varRt.changed(() -> {
         try {
            float mag = Math.abs(Float.parseFloat(varRt.getText().trim()));
            // 速度只填大小，方向由下面的「方向」开关决定（= rotateSpeed 的正负号）
            boolean cw = root.getFloat("rotateSpeed", 0.0F) < 0.0F;
            setFieldNum(root, "rotateSpeed", String.valueOf(drillRotateSpeed(cw, mag)));
            save();
            refreshAndReopen();
         } catch (Exception varEx) {
         }
      });
      varSp.add(varRt).width(120.0F).height(34.0F).padRight(10.0F);
      // 11/8 旋转方向：引擎画的是 timeDrilled * rotateSpeed（Draw.rect 正角=逆时针），
      // 所以「顺时针」= 负 rotateSpeed，纯数据即可，不改运行时。
      boolean cwNow = root.getFloat("rotateSpeed", 0.0F) < 0.0F;
      B.button(varSp, cwNow ? "方向：顺时针 ↻" : "方向：逆时针 ↺", "Direction", () -> {
         float mag = Math.abs(root.getFloat("rotateSpeed", 0.0F));
         boolean cw = root.getFloat("rotateSpeed", 0.0F) < 0.0F;
         setFieldNum(root, "rotateSpeed", String.valueOf(drillRotateSpeed(!cw, mag)));
         save();
         Vars.ui.showInfoToast(cw ? "已改为逆时针（rotateSpeed 取正）" : "已改为顺时针（rotateSpeed 取负）", 2.5F);
         refreshAndReopen();
      }, 190.0F, 34.0F);
      var0.add(varSp).left().padTop(4.0F);
      var0.row();
      return 1;
   }

   /** 钻头整套补全：按原版钻头 region 前缀补齐缺失的贴图（只补缺，不覆盖用户已画的图）。 */
   private static void fillDrillParts(String vanilla) {
      try {
         int n = generateDrillParts(ModManager.projectRoot(mod), spriteSubDir(), contentName(), vanilla, root.getBoolean("drawRim", false));
         if (n > 0) {
            Vars.ui.showInfoToast("已按原版 " + vanilla + " 补齐 " + n + " 张贴图", 3.0F);
            refreshAndReopen();
         } else {
            Vars.ui.showInfoToast("贴图已齐，无需补全（不覆盖已有文件）", 3.0F);
         }
      } catch (Throwable t) {
         Vars.ui.showInfoToast("补全失败: " + t, 3.0F);
      }
   }

   /** 钻头贴图导入：选区 png 写入 sprites/<内容名><后缀>.png（与 quarterToRotator 同位置，引擎按文件名自动加载） */
   private static void importDrillTex(String var0) {
      FilePick.pickFile("导入钻头贴图 " + var0, new String[]{"*.png", "*.jpg", "*.jpeg"}, "图片 (png/jpg)", var2 -> {
         try {
            if (var2 == null || var2.trim().isEmpty()) {
               return;
            }

            File var3 = new File(var2);
            if (!var3.isFile()) {
               Vars.ui.showInfoToast("未选择文件", 2.0F);
               return;
            }

            // 11/8：写入统一贴图子目录（方块 = sprites/blocks），与 PaintUI/SpriteTransformUI/生成器一致。
            // 以前写 sprites 根目录，同一张图可能在根目录和子目录各存一份 ⇒ mod 打包出重名 region。
            Path var6 = spriteOutDir();
            Files.createDirectories(var6);
            Path var7 = var6.resolve(var0 + ".png");
            Files.copy(var3.toPath(), var7, StandardCopyOption.REPLACE_EXISTING);
            Vars.ui.showInfoToast("已导入 " + var3.getName() + " → " + var0, 2.0F);
            refreshAndReopen();
         } catch (Throwable var8) {
            Vars.ui.showInfoToast("导入失败: " + var8, 2.0F);
         }
      });
   }

   /** 钻头绘制开关：直接写 root 的布尔字段，保存后重开刷新 */
   private static void addDrillToggle(Table var0, String var1, String var2) {
      boolean var3 = root.getBoolean(var1, false);
      TextButton var4 = new TextButton(var3 ? "✔ " + var2 : "✘ " + var2, Styles.flatt);
      var4.changed(() -> {
         boolean var5 = !root.getBoolean(var1, false);
         setField(root, var1, var5);
         save();
         // 11/8：打开 drawRim 但工程里没有 <名>-rim.png 时，引擎会画 48×48 的 error 贴图（= 贴图显示不完整）。
         // 这里按「主体贴图复制一份当发光层」补齐；想只要外圈光晕，就在 -rim 行导入自己画的贴图。
         if ("drawRim".equals(var1) && var5) {
            try {
               ensureDrillRim(ModManager.projectRoot(mod), spriteSubDir(), contentName());
            } catch (Throwable ignored) {
            }
         }
         refreshAndReopen();
      });
      var0.add(var4).padRight(8.0F).size(150.0F, 38.0F);
   }

   /** 单位工厂/重构机：贴图界面增加「新单位生成位置」指向示意图（方块 + 向外箭头），告诉用户单位从哪出来 */
   private static int renderUnitFactorySpawnHint(Table var0) {
      var0.add("[accent]单位移出方向（已画在上方总预览里）:[]").left().padTop(6.0F);
      var0.row();
      var0.add("新造的单位从方块中心生成，再沿【建造朝向】推出去（0°=向上，90°=向右）。"
            + "引擎依据：PayloadBlock.moveOutPayload() 用 trns(rotdeg(), size*8/2) 推载荷，"
            + "所以方向由建造时选的朝向决定，贴图本身不决定生成点。")
         .left().wrap().width(UIUtil.fitW(720.0F)).color(Color.lightGray).padTop(2.0F);
      var0.row();
      Table var1 = new Table();
      var1.left();
      TextButton var2 = new TextButton(factoryArrowVisible ? "隐藏箭头" : "显示箭头", Styles.flatt);
      var2.changed(() -> {
         factoryArrowVisible = !factoryArrowVisible;
         var2.setText(factoryArrowVisible ? "隐藏箭头" : "显示箭头");
         refreshLayers();   // 只重建总预览，不动层位置
      });
      var1.add(var2).size(130.0F, 40.0F).padRight(8.0F);
      var1.add("[lightgray]箭头只出现在「贴图音效」总预览里，不进游戏、不影响打包。[]").left().wrap().width(UIUtil.fitW(520.0F));
      var0.add(var1).left().padTop(4.0F);
      var0.row();
      return 1;
   }

   /** 当前内容是不是单位制造厂/重构机（贴图页要画移出方向箭头） */
   static boolean isUnitFactoryContent() {
      if (folderName == null || !folderName.contains("block")) {
         return false;
      }
      String t = root.getString("type", "").toLowerCase();
      return t.contains("factory") || t.contains("reconstructor");
   }

   /**
    * 在总预览上画「单位移出方向」箭头：底部中点钉在方块中心，朝上（= rotation 0）。
    * 纯 Pixmap，不依赖任何样式；画在主体贴图之上、手柄之下。
    */
   private static void addFactoryExitArrow(arc.scene.ui.layout.WidgetGroup var0, int var1, float var2) {
      try {
         int var3 = Math.max(24, (int)(var1 * var2 / 2.0F));   // 贴图半高（缩放后）
         int var4 = Math.max(46, Math.min(130, var3 + 52));    // 箭头长度
         int var5 = 18;                                        // 箭头宽度
         int var6 = Math.min(20, var4 / 3);                    // 箭头尖高
         Pixmap var7 = new Pixmap(var5, var4);
         int var8 = Color.rgba8888(1.0F, 0.62F, 0.1F, 0.9F);
         int var9 = Math.max(4, var5 / 3);
         // Pixmap 的 y 从顶部往下；箭头尖放 y=0（显示时就在最上面）
         var7.fillRect((var5 - var9) / 2, var6, var9, var4 - var6, var8);
         fillTri(var7, 0, var6, var5 - 1, var6, (var5 - 1) / 2, 0, var8);
         Image var10 = new Image(new Texture(var7));
         var7.dispose();
         var10.setSize(var5, var4);
         var10.setOrigin(var5 / 2.0F, 0.0F);
         var10.setPosition(160.0F - var5 / 2.0F, 160.0F);
         var0.addChild(var10);
         Label var11 = new Label("新单位", Styles.defaultLabel);
         var11.setColor(1.0F, 0.72F, 0.2F, 0.95F);
         var11.setFontScale(0.85F);
         var11.setPosition(160.0F + 10.0F, 160.0F + var4 - 26.0F);
         var0.addChild(var11);
      } catch (Throwable ignored) {
      }
   }

   /** 画「方块 + 向上箭头」示意图，纯 Pixmap，不依赖任何 UI 样式 */
   private static Image makeFactorySpawnDiagram() {
      int S = 120;
      Pixmap p = new Pixmap(S, S);
      int gray = Color.rgba8888(0.53F, 0.53F, 0.53F, 1.0F);
      int light = Color.rgba8888(0.80F, 0.80F, 0.80F, 1.0F);
      int orange = Color.rgba8888(1.0F, 0.69F, 0.0F, 1.0F);
      // 工厂方块（底部居中）
      p.fillRect(S / 2 - 32, S - 52, 64, 44, gray);
      p.fillRect(S / 2 - 26, S - 46, 52, 32, light);
      // 向外（向上）箭头
      int var4 = S / 2;
      p.fillRect(var4 - 3, 22, 6, S - 74, orange);
      fillTri(p, var4 - 13, 38, var4 + 13, 38, var4, 8, orange);
      Image var5 = new Image(new Texture(p));
      p.dispose();
      return var5;
   }

   /** 用逐像素方式填充三角形（arc 的 Pixmap 无 fillTriangle），颜色用 int rgba */
   private static void fillTri(Pixmap var0, int var1, int var2, int var3, int var4, int var5, int var6, int var7) {
      int var8 = var0.getWidth();
      int var9 = var0.getHeight();
      for (int var10 = 0; var10 < var8; var10++) {
         for (int var11 = 0; var11 < var9; var11++) {
            int var12 = (var3 - var1) * (var11 - var2) - (var4 - var2) * (var10 - var1);
            int var13 = (var5 - var3) * (var11 - var4) - (var6 - var4) * (var10 - var3);
            int var14 = (var1 - var5) * (var11 - var6) - (var2 - var6) * (var10 - var5);
            if ((var12 >= 0 && var13 >= 0 && var14 >= 0) || (var12 <= 0 && var13 <= 0 && var14 <= 0)) {
               var0.setRaw(var10, var11, var7);
            }
         }
      }
   }

   private static void quarterToRotator(String var0, String var1) {
      try {
         if (var1 == null || var1.trim().isEmpty()) {
            return;
         }

         File var2 = new File(var1);
         if (!var2.isFile()) {
            Vars.ui.showInfoToast("未选择文件", 2.0F);
            return;
         }

         Pixmap var3 = new Pixmap(new Fi(var2));
         int var4 = var3.getWidth();
         int var5 = var3.getHeight();
         if (var4 != var5) {
            var3.dispose();
            Vars.ui.showInfoToast("拼全钻头要求正方形图片，当前 " + var4 + "x" + var5, 3.0F);
            return;
         }

         Pixmap var6 = new Pixmap(var4, var5);

         for (int var7 = 0; var7 < var5; var7++) {
            for (int var8 = 0; var8 < var4; var8++) {
               int var9 = var3.getRaw(var8, var7);
               if ((var9 >>> 24 & 0xFF) != 0) {
                  mergeQuarterPixel(var6, var9, var8, var7, var4);
               }
            }
         }

         var3.dispose();
         // 11/8：与其它贴图写入同一子目录（方块 = sprites/blocks），避免根目录 + 子目录重名 region
         Path var11 = spriteOutDir();
         Files.createDirectories(var11);
         Path var12 = var11.resolve(var0 + "-rotator.png");
         PixmapIO.writePng(new Fi(var12.toFile()), var6);
         var6.dispose();
         Vars.ui.showInfoToast("已生成钻头贴图 " + var12.getFileName() + "（4 份旋转拼全）", 3.0F);
         refreshAndReopen();
      } catch (Throwable var10) {
         Vars.ui.showInfoToast("拼全失败: " + var10, 3.0F);
      }
   }

   public static void mergeQuarterPixel(Pixmap var0, int var1, int var2, int var3, int var4) {
      var0.setRaw(var2, var3, var1);
      var0.setRaw(var4 - 1 - var3, var2, var1);
      var0.setRaw(var4 - 1 - var2, var4 - 1 - var3, var1);
      var0.setRaw(var3, var4 - 1 - var2, var1);
   }

   private static void importSndPath(JsonValue var0, String var1, String var2) {
      try {
         if (var2 == null || var2.trim().isEmpty()) {
            return;
         }

         File var3 = new File(var2);
         if (!var3.isFile()) {
            Vars.ui.showInfoToast("未选择文件", 2.0F);
            return;
         }

         String var4 = var3.getName().toLowerCase();
         if (!var4.endsWith(".ogg") && !var4.endsWith(".mp3")) {
            Vars.ui.showInfoToast("游戏只加载 .ogg / .mp3 音频，wav 不会被识别", 3.5F);
            return;
         }

         String var5 = var3.getName().replaceFirst("\\.[^.]+$", "");
         Path var6 = ModManager.projectRoot(mod).resolve("sounds");
         Files.createDirectories(var6);
         Path var7 = var6.resolve(var3.getName());
         if (Files.exists(var7)) {
            Vars.ui.showInfoToast("已存在 " + var7.getFileName() + "，请重命名源文件", 2.5F);
            return;
         }

         Files.copy(var3.toPath(), var7);
         setField(var0, var1, var5);
         save();
         Vars.ui.showInfoToast("已导入 " + var5 + " → " + (var1.equals("region") ? "主体贴图" : fieldCn(var1)), 2.0F);
         refreshAndReopen();
      } catch (Throwable var8) {
         Vars.ui.showInfoToast("导入失败: " + var8, 2.0F);
      }
   }

   private static int renderLegs(Table var0) {
      String var1 = contentName();
      if (var1.isEmpty()) {
         return 0;
      } else {
         String var2 = root.getString("type", "");
         if (var2.toLowerCase().contains("flying") || var2.toLowerCase().contains("naval")) {
            return 0;
         } else if (root.getBoolean("flying", false) && !isLandOrAirUnit()) {
            // 11/16 陆空单位（Amphibious：mech + flying + lowAltitude）是会走路的低空单位，腿贴图必须保留；
            // 只有纯飞行单位才没有腿。（旧逻辑按 flying:true 一律 return 0 ⇒ 陆空单位的腿贴图整段消失）
            return 0;
         } else if (var2.toLowerCase().contains("legs")) {
            // 11/14 蜘蛛单位：腿是【分贴图】，一个贴图空位不够（见 renderLegsParts 的引擎依据）
            return renderLegsParts(var0, var1);
         } else {
            String var3 = var1 + "-leg";
            var0.add("腿贴图（" + var3 + ".png，可更换/导入/编辑）:").left().padTop(8.0F);
            var0.row();
            Table var4 = var0.table().get();
            int var5 = addTex(var4, var3, 48.0F);
            var4.add(var3).left().width(150.0F).padRight(6.0F);
            B.button(var4, "导入原版贴图", "Vanilla Tex", () -> importLegVanilla(var3), 110.0F, 40.0F).padRight(4.0F);
            B.button(var4, "导入", "Import", () -> importLegFile(var3), 80.0F, 40.0F).padRight(4.0F);
            B.button(var4, "编辑", "Edit", () -> PaintUI.editSprite(var3, null, mod, ContentPreviewUI::refreshAndReopen), 66.0F, 40.0F);
            var0.row();
            if (var5 == 0) {
               var0.add("（腿贴图 \"" + var3 + "\" 尚未导入，点\"导入\"选择图片，或\"导入原版贴图\"从原版引用）").center().expandX().width(600.0F).wrap().color(Color.lightGray).padTop(2.0F);
            }

            var0.row();
            return 1;
         }
      }
   }

   /**
    * 11/14 蜘蛛单位（type=legs）的腿贴图槽位。
    * 引擎事实（UnitType.load 实证）：腿不是一张图，而是 5 个独立原生 region ——
    * &lt;name&gt;-leg（腿主段，Lines.line 拉伸画）/ &lt;name&gt;-leg-base（细腿段，缺图回退 -leg）/
    * &lt;name&gt;-foot（脚，缺图脚不画）/ &lt;name&gt;-joint（膝关节，缺图关节不画）/
    * &lt;name&gt;-joint-base（关节底座，缺图整层底座不画）。
    * 所以这里一个槽位一行，五张各自可导入/编辑，不再只留一个"腿贴图"空位。
    */
   private static int renderLegsParts(Table var0, String var1) {
      String[][] var2 = new String[][]{
         {"-leg", "腿主段 Leg"},
         {"-leg-base", "细腿段 Leg Base"},
         {"-foot", "脚 Foot"},
         {"-joint", "膝关节 Joint"},
         {"-joint-base", "关节底座 Joint Base"}
      };
      var0.add("腿贴图（分贴图）:").left().padTop(8.0F);   // 细则并入「帮助」（腿贴图分贴图说明 / 缺图不画）
      var0.row();
      // 11/23 腿长：腿贴图本身没有"长度"参数（引擎按 legLength 平铺腿图），把 legLength 做成可编辑 + 换算参考
      legPrevOffY = legViewYSaved();   // 先恢复「腿图 Y」，再建这一行（输入框显示的就是恢复后的值）
      legTexScale = mod == null || mod.legTexScale;   // 「贴图按段长缩放」记住上次的选择（工具态存 mods.json，重进不再重置）
      renderLegLengthRow(var0);
      // 11/26 腿是否伸缩：引擎画腿是两段线，脚一旦超出腿长第二段就被拉长（模板 legMaxLength 3.0 太松）；这里给一档开关
      renderLegStretchRow(var0);
      // 11/23 单条腿预览放在五行腿贴图的【正左侧】，五行整体右移腾出这一列（用户：防止显示别扭）
      Table varBody = new Table();
      Table varLeftCol = new Table();
      renderLegPreview(varLeftCol);
      varBody.add(varLeftCol).top().padRight(12.0F);
      Table varRightCol = new Table();
      // 单腿预览里腿贴图怎么铺：玩家可选（默认勾上）—— 勾上=贴图按参数段长缩放，正好铺满该段；不勾=贴图原像素画，腿长增减只作用在「空间」上
      // 放在右侧：腿图会画到预览框外（无界），压在左侧的按钮上会抢点击，所以选项不放腿的正上方
      Table varOpt = new Table();
      CheckBox varCb = new CheckBox("贴图按段长缩放（正好铺满）");
      varCb.setChecked(legTexScale);   // 建行时预览图层还没建，这一步触发的 refreshLegPreview 会自己早退，无副作用
      varCb.changed(() -> {
         legTexScale = varCb.isChecked();
         if (mod != null) {                      // 只改工具态（mods.json），不写单位 json、不改 png
            mod.legTexScale = legTexScale;
            ModManager.save();
         }
         refreshLegPreview();      // 左侧单腿预览
         refreshCanvasLegs();      // 主体画布里的腿（口径同一个开关）
      });
      varOpt.add(varCb).left().padRight(12.0F);
      varOpt.add("不勾：贴图按原像素画，腿变长多出的部分是「空」（腿变短则画到段尾为止）")
         .left().color(Color.lightGray);
      varRightCol.add(varOpt).left();
      varRightCol.row();
      int var3 = 0;
      for (String[] var4 : var2) {
         var3 += legTexRow(varRightCol, var1 + var4[0], var4[1]);
      }
      varBody.add(varRightCol).top();
      var0.add(varBody).left();
      var0.row();

      if (var3 == 0) {
         var0.add("五张腿贴图都还没有：点每行「导入原版贴图」或「导入」补齐")
            .center().expandX().width(600.0F).wrap().color(Color.lightGray).padTop(2.0F);
         var0.row();
      }
      // 11/23 两个"工"＝两段腿的真实长度：预览里画出标尺，这里用滑条 + 输入框显示/修改长度
      renderLegSegRows(var0);
      refreshLegPreview();
      return 1;
   }

   // 单个腿部件贴图行：预览 + 文件名 + 导入原版/导入/编辑（与主体贴图行同款按钮）
   private static int legTexRow(Table var0, String var1, String var2) {
      Table var3 = var0.table().get();
      int var4 = addTex(var3, var1, 48.0F);
      var3.add(var2 + "  " + var1 + ".png").left().wrap().width(230.0F).padRight(6.0F);
      B.button(var3, "导入原版贴图", "Vanilla Tex", () -> importLegVanilla(var1), 110.0F, 40.0F).padRight(4.0F);
      B.button(var3, "导入", "Import", () -> importLegFile(var1), 80.0F, 40.0F).padRight(4.0F);
      B.button(var3, "编辑", "Edit", () -> PaintUI.editSprite(var1, null, mod, ContentPreviewUI::refreshAndReopen), 66.0F, 40.0F);
      var0.row();
      return var4;
   }

   // ===== 11/23 腿长 + 单条腿预览（引擎口径：legLength 定长；两段恒 1:1，不是"参数没写全"） =====
   //   UnitType.drawLegs 实证：腿主段/细腿段 = Lines.line 沿【几何腿长】平铺贴图，贴图只决定粗细(=region 高度×scl)与花纹；
   //   脚 / 膝关节 / 关节底座 = Draw.rect 原像素 1:1，不随长度拉伸。
   //   LegsUnit.resetLegs / update 实证：关节固定在 legLength/2、脚在 legLength，IK 用 (legLength/2, legLength/2)
   //   两段等长处求解 ⇒ 两段永远等长；legMinLength / legMaxLength 只是伸展比例上下限，不改变两段比例。
   /** 单条腿预览画布（逻辑 px）：与右侧五行腿贴图同高；宽留给两个"工"标尺。 */
   static final float LEG_PREV_W = 168.0F;
   static final float LEG_PREV_H = 232.0F;
   /** 画布"无界"：腿脚以下再留这么多像素（够放下脚贴图），画布高度按 legLength 增长。 */
   static final int LEG_PREV_BOTTOM = 40;
   /** 单段腿长范围（世界单位）：滑条 = 0 ~ legSegMax（右端默认 30，可在范围框右侧直接改大，实际无上限；
    *  LEG_SEG_CAP 只是防呆上限，引擎 legLength 本身没有上限）。 */
   static final float LEG_SEG_MIN = 0.0F;
   static final float LEG_SEG_MAX_DEFAULT = 30.0F;
   static final float LEG_SEG_CAP = 500.0F;
   /** 当前滑条右端（"0 ~ N"里的 N）：默认 30，用户改大后本页内保持，段长超出时自动抬到段长。 */
   static float legSegMax = LEG_SEG_MAX_DEFAULT;
   /** 主预览画布尺寸：画布"无界"（WidgetGroup 不裁剪子元素），画布带高 = 画布 + 底部空白带，
    *  腿向下越界时仍落在画布带里，不会直接糊到下一行控件上。 */
   static final float CANVAS_W = 320.0F;
   static final float CANVAS_H = 320.0F;
   static final float CANVAS_PAD_BOTTOM = 80.0F;
   /** 主预览腿图最大边长（像素）：腿图按真实像素比铺满整条腿，超长时再大就吃纹理/内存，故设上限。 */
   static final int CANVAS_LEGS_MAX = 2048;
   static final int LEG_CX = 100;        // 腿中心 x
   static final int LEG_TOP_Y = 22;      // 机体挂点 y
   static final int LEG_BAR1_X = 26;     // 工Ⅰ（腿主段）竖线 x
   static final int LEG_BAR2_X = 50;     // 工Ⅱ（细腿段）竖线 x
   static final int LEG_RGB1 = 0xf2db26; // 工Ⅰ 黄
   static final int LEG_RGB2 = 0x4fd9f2; // 工Ⅱ 青
   /** 画布内容按 LEG_TILE_H 高度切块：单张 GL 纹理有 16384 上限，整条腿一张图超限就上不了屏（预览"消失"）；
    *  切块后块数随内容高度增长 ⇒ 画布没有固定范围，腿再长也不会消失。 */
   static final int LEG_TILE_H = 2048;
   static final ArrayList<Image> legPrevTiles = new ArrayList<>();
   static final ArrayList<Texture> legPrevTextures = new ArrayList<>();
   static Label legSelLbl;          // 「选中 / 取消选中」按钮上的字（点画布选中时也要跟着变）
   static WidgetGroup legPrevBox;   // 预览框（固定视口尺寸，箭头挂在这里、不跟画布滚）
   static ScrollPane legPrevScroll; // 腿图画布（「无界」照武器/贴图编辑器：整张腿图放 ScrollPane 里滚着看）
   static Table legPrevInner;       // 画布内容表（cell 尺寸 = 腿图尺寸，ScrollPane 靠它量内容高）
   static float legPrevViewH = LEG_PREV_H;   // 画框（视口）当前高度：默认 LEG_PREV_H，排版后向下扩到页面底部
   static TextField legLenFld;
   static Image canvasLegsImg;   // 主体画布里的「完整腿」图层（腿长改动时原地重画）
   static Slider legSegS1;
   static Slider legSegS2;
   static TextField legSegF1;
   static TextField legSegF2;
   static Label legSegPx1;
   static Label legSegPx2;
   static TextField legSegMaxF1;   // 「0 ~ N」右端：范围上限，可改大（左端 0 固定不可编辑）
   static TextField legSegMaxF2;
   static boolean legLenGuard;
   /** 主预览腿图层的拖动位移（纯预览位移，不写 json）：腿比画布长时把越界部分拖进可见范围。 */
   static float canvasLegsOffX;
   static float canvasLegsOffY;
   /** 单条腿预览的上下位置（px，正 = 上移），就是腿上那行「腿图 Y: [] px」显示的值。 */
   static float legPrevOffY;
   /** 选中「整条腿贴图」（不是分贴图）：选中后左侧单条腿预览右缘才出 ▲▼，
    *  箭头挪的就是「腿图 Y」这一个值（与鼠标拖腿图、Y 输入框同一个），不写 json、不改 png。 */
   static boolean legTexSel;
   static TextButton legArrowUpBtn;
   static TextButton legArrowDownBtn;
   static TextField legYFld;
   static boolean legYGuard;
   /** 单腿预览里腿贴图怎么铺（玩家可选项，默认勾上）：
    *  true = 贴图按「参数段长」缩放 —— 绘图长度（内容包围盒）比段长长则缩短、短则延长，正好铺满该段；
    *  false = 不缩放，贴图按原像素画（起点锚在该段起点），腿长增减只作用在「空间」上：变长多出的部分为空、变短画到段尾为止。 */
   static boolean legTexScale = true;
   /** 腿数量 legCount 的可编辑范围：与主预览 buildCanvasLegsPixmap 的 clamp 同口径（1~64）。
    *  引擎本身没有上限（UnitType.legCount 默认 4，LegsUnit.resetLegs 按 type.legCount 建腿），
    *  这里只是防呆：0 条腿不画腿、过大吃 CPU / 纹理。 */
   static final int LEG_COUNT_MIN = 1;
   static final int LEG_COUNT_MAX = 64;
   static TextField legCountFld;    // 「腿数量 legCount」输入框（改完原地重画主预览腿层）
   static boolean legCountGuard;    // 回填输入框时压住 changed，避免自己触发自己

   private static float legTotalLength() {
      return Math.max(0.1F, Math.min(LEG_SEG_CAP * 2.0F, getFloatSafe(root, "legLength", 3.0F)));
   }

   /** 腿长参考文字（纯函数，便于测试断言）：直接回答"两段是否成比例"——引擎 IK 固定 1:1。 */
   public static String legLengthRefText(float var0) {
      float var1 = Math.max(0.0F, var0) * 4.0F;
      StringBuilder var2 = new StringBuilder();
      var2.append("总长 ").append(numText(var1)).append(" px（1 = 4 px）；两段【恒等长】各 ")
         .append(numText(var1 / 2.0F)).append(" px（引擎 InverseKinematics 固定 1:1，legMinLength/legMaxLength 只是伸展比例上下限，不改两段比例）。");
      try {
         mindustry.type.UnitType var3 = mindustry.content.UnitTypes.spiroct;
         if (var3 != null) {
            var2.append(" 原版 spiroct ").append(numText(var3.legLength)).append("（").append(numText(var3.legLength * 4.0F)).append(" px）。");
         }
      } catch (Throwable var4) {
      }
      return var2.toString();
   }

   /** 单段腿长 → px 文字（1 世界单位 = 4 px）。 */
   public static String legSegPxText(float var0) {
      return "≈ " + numText(Math.max(0.0F, var0) * 4.0F) + " px";
   }

   /** 腿长 legLength 一行：可改数值框 + 加减 + 参考文字（腿贴图本身没有长度参数）。 */
   private static void renderLegLengthRow(Table var0) {
      Table var1 = new Table();
      var1.add("腿长 legLength:").left().padRight(6.0F);
      final TextField var2 = new TextField(numText(legTotalLength()));
      var2.setMessageText("如13");
      var2.changed(() -> {
         if (legLenGuard) return;
         String var3 = var2.getText().trim();
         if (var3.isEmpty() || var3.endsWith(".") || var3.equals("-")) return;
         try {
            float var4 = Float.parseFloat(var3);
            if (var4 <= 0.0F) return;
            applyLegLength(var4, "total");
         } catch (Exception var5) {
         }
      });
      var1.add(var2).width(70.0F).height(30.0F).padRight(8.0F);
      TextButton var6 = new TextButton("-", Styles.flatt);
      var6.clicked(() -> applyLegLength(legTotalLength() - 0.5F, ""));
      var1.add(var6).size(36.0F, 30.0F).padRight(2.0F);
      TextButton var7 = new TextButton("+", Styles.flatt);
      var7.clicked(() -> applyLegLength(legTotalLength() + 0.5F, ""));
      var1.add(var7).size(36.0F, 30.0F).padRight(10.0F);
      var1.add("（1 = 4 px）").left().color(Color.lightGray).padRight(12.0F);
      // 腿图 Y：整条腿预览的上下位置（px），可直接输入；▲▼、鼠标拖动、这里三处同一个值
      var1.add("腿图 Y:").left().padRight(4.0F);
      final TextField var8 = new TextField(numText(legPrevOffY));
      var8.setMessageText("px");
      var8.changed(() -> {
         if (legYGuard) return;
         String var9 = var8.getText().trim();
         if (var9.isEmpty() || var9.endsWith(".") || var9.equals("-")) return;
         try {
            setLegPreviewY(Float.parseFloat(var9), "fld");
         } catch (Exception var10) {
         }
      });
      var1.add(var8).width(76.0F).height(30.0F).padRight(4.0F);
      var1.add("px").left().color(Color.lightGray).padRight(14.0F);
      // 选中「整条腿贴图」（不是分贴图）：只为引出左侧预览里的 ▲▼；不重建页面 ⇒ 位置不被打回。
      // 用带边框的默认 Button（与「帮助 / 保存」同一套外观），不再是无框 flat，便于辨认。
      final arc.scene.ui.Button var11 = new arc.scene.ui.Button();
      var11.clearChildren();
      final Label var11Lbl = var11.add(legTexSel ? "取消选中" : "选中").center().get();
      var11Lbl.setFontScale(0.95F);
      legSelLbl = var11Lbl;
      var11.clicked(() -> setLegTexSelected(!legTexSel));   // 只切可见性/文字，不重建页面 ⇒ 位置不被打回
      var1.add(var11).size(100.0F, 32.0F);
      // 11/26 用户要求：腿数量的编辑空位就放在这一行（腿贴图页），接在「选中」右侧的空位上
      addLegCountSlot(var1);
      var0.add(var1).left();
      var0.row();
      legLenFld = var2;
      legYFld = var8;
   }

   /**
    * 当前腿数量（引擎字段 legCount，整数）：读 root 的 json，夹到 1~64（与主预览同口径）。
    * 读不到（root 还没绑定 / 字段没写）就按引擎默认 4，绝不抛异常打断整页渲染。
    */
   static int legCountValue() {
      int var0 = 4;
      try {
         var0 = root.getInt("legCount", 4);
      } catch (Throwable var1) {
      }
      return Math.max(LEG_COUNT_MIN, Math.min(LEG_COUNT_MAX, var0));
   }

   /**
    * 腿数量 legCount 的编辑控件（接在「腿长 legLength」那一行的「选中」右侧，用掉右边的空位）。
    * 之前腿数量只有模板样例里写死的 6（LegsTemplate）、腿贴图页没有入口，蜘蛛单位看着就是「固定 6 条」；
    * 引擎侧本来可变（LegsUnit.resetLegs 按 type.legCount 建腿、drawLegs 按 360/legCount 均分角度）。
    * 数值框 + 加减三处入口写同一个 root.legCount，改完只重画主预览，不重建页面（手柄/选中不被打回）。
    */
   private static void addLegCountSlot(Table var0) {
      var0.add("腿数量 legCount:").left().padLeft(14.0F).padRight(4.0F);
      final TextField var1 = new TextField(String.valueOf(legCountValue()));
      var1.setMessageText("如6");
      var1.changed(() -> {
         if (legCountGuard) return;
         String var2 = var1.getText().trim();
         if (var2.isEmpty()) return;
         int var3;
         try {
            var3 = Integer.parseInt(var2);
         } catch (Exception var4) {
            return;   // 还没输完 / 不是数字：先不动 json，等下一次 changed
         }
         applyLegCount(var3, "fld");
      });
      var0.add(var1).width(56.0F).height(30.0F).padRight(4.0F);
      TextButton var5 = new TextButton("-", Styles.flatt);
      var5.clicked(() -> applyLegCount(legCountValue() - 1, ""));
      var0.add(var5).size(30.0F, 30.0F).padRight(2.0F);
      TextButton var6 = new TextButton("+", Styles.flatt);
      var6.clicked(() -> applyLegCount(legCountValue() + 1, ""));
      var0.add(var6).size(30.0F, 30.0F);
      legCountFld = var1;
   }

   /**
    * 改腿数量（唯一写入口）：写 root.legCount（整数，不是 6.0），夹到 1~64，回填输入框，
    * 再原地重画主预览里的「整条腿」图层（refreshCanvasLegs，不重建页面 ⇒ 手柄/选中状态不被打回）。
    * src = "fld" 表示用户正在这个输入框里打字，该框不回写（否则正在输入的数字会被自己改写）。
    * 单腿预览与两个「工」标尺只跟 legLength / 贴图有关，不受腿数量影响，这里不动它们。
    */
   private static void applyLegCount(int var0, String var1) {
      int var2 = Math.max(LEG_COUNT_MIN, Math.min(LEG_COUNT_MAX, var0));
      setFieldInt(root, "legCount", var2);
      boolean var3 = legCountGuard;
      legCountGuard = true;
      try {
         // 只在「框里显示的数 ≠ 夹取后的数」时才回写：正常打字不打断，输入 0 / 99 会被纠正成 1 / 64
         if (legCountFld != null && (!"fld".equals(var1) || !String.valueOf(var2).equals(legCountFld.getText().trim()))) {
            legCountFld.setText(String.valueOf(var2));
         }
      } finally {
         legCountGuard = var3;
      }
      refreshCanvasLegs();
   }

   /**
    * 腿是否伸缩（读 json 反推档位）：开 = 脚最多伸到 legMaxLength×腿长（>1 就会把第二段拉长）；
    * 关 = 脚不许超出腿长（legMaxLength=1.0）+ 落脚半径收到 legLengthScl（0.8）留出迈步余量。
    * 判据只用真实字段，不另存开关状态：legMaxLength ≤ 1.05 且 legLengthScl < 0.95 才算「关」。
    */
   static boolean legStretchOn() {
      float var0 = getFloatSafe(root, "legMaxLength", 1.75F);
      float var1 = getFloatSafe(root, "legLengthScl", 1.0F);
      return var0 > 1.05F || var1 > 0.95F;
   }

   /**
    * 腿是否伸缩 一行（紧贴「腿长 / 腿数量」下面）：开关 + 口径说明。
    * 引擎依据（UnitType.drawLegs 1513-1568 / LegsUnit.update 2592-2656）：
    *   腿画成「挂点→膝关节」「膝关节→脚」两段 Lines.line；膝关节由 InverseKinematics.solve(legLength/2, legLength/2) 给出，
    *   脚的位置（leg.base）除了 IK 之外只被 legMinLength / legMaxLength 夹一次 —— 脚一旦比 legLength 更远，
    *   膝关节只能停在 legLength/2，第二段就被画长（贴图被拉伸）；legMaxLength=3.0 时最长可拉到 2.5×腿长。
    */
   private static void renderLegStretchRow(Table var0) {
      Table var1 = new Table();
      var1.add("腿是否伸缩 Stretch:").left().padRight(6.0F);
      final boolean var2 = legStretchOn();
      final TextButton var3 = toggletBtn(var2 ? "开（可伸缩·原版1.75）" : "关（腿长恒定不拉伸）", var2);
      var3.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent var4, float var5, float var6) {
            boolean var7 = var3.isChecked();
            var3.setText(var7 ? "开（可伸缩·原版1.75）" : "关（腿长恒定不拉伸）");
            applyLegStretch(var7);
         }
      });
      var1.add(var3).size(190.0F, 30.0F).padRight(10.0F);
      var1.add("开＝legMaxLength 1.75 / legLengthScl 1.0（原版 spiroct·toxopid 口径，移动时脚会被拉长）；关＝legMaxLength 1.0 / legLengthScl 0.8（脚不超出腿长，两段恒为半长、贴图不拉伸）")
         .left().color(Color.lightGray);
      var0.add(var1).left();
      var0.row();
   }

   /**
    * 写「腿是否伸缩」档位（唯一写入口）：开 / 关 各写一档固定值到单位 json，并重画主预览腿层。
    *  开：legMinLength 0.0 / legMaxLength 1.75 / legLengthScl 1.0 —— 引擎原版默认，脚可以抻到 1.75×腿长。
    *  关：legMinLength 0.0 / legMaxLength 1.0 / legLengthScl 0.8 —— 脚最远只到「腿长」⇒ 膝关节到脚恒为 legLength/2，
    *      贴图永远不会被拉长；legLengthScl 0.8 让落脚点停在 0.8×腿长，留出前后迈步的余量（不设 1.0 会把脚钉死在腿上、步态变成滑行）。
    * 只动这三个真实字段（打包即生效），不改贴图、不改 legLength。
    */
   private static void applyLegStretch(boolean var0) {
      if (var0) {
         setFieldNum(root, "legMinLength", "0.0");
         setFieldNum(root, "legMaxLength", "1.75");
         setFieldNum(root, "legLengthScl", "1.0");
      } else {
         setFieldNum(root, "legMinLength", "0.0");
         setFieldNum(root, "legMaxLength", "1.0");
         setFieldNum(root, "legLengthScl", "0.8");
      }
      refreshCanvasLegs();
   }

   /**
    * 改腿长（唯一写入口）：写 root.legLength，并同步总长框 / 两段滑条 / 两段输入框 / 两段 px / 预览。
    * skip = 本次操作来源控件（"total"/"s1"/"f1"/"s2"/"f2"），该控件不回写，否则用户正在输入的数字会被自己改写；
    * 按钮等其它来源传 ""。legLenGuard 防止 setText/setValue 触发 changed 反复回灌。
    */
   private static void applyLegLength(float var0, String var1) {
      float var2 = Math.max(0.1F, Math.min(LEG_SEG_CAP * 2.0F, var0));
      float var3 = var2 / 2.0F;
      setFieldNum(root, "legLength", numText(var2));
      // 段长超出当前"0~N"范围 ⇒ 把范围右端自动抬到该值（左端 0 是定点，不动）
      if (var3 > legSegMax) applyLegSegMax(var3, "");
      boolean var4 = legLenGuard;
      legLenGuard = true;
      try {
         if (!"total".equals(var1) && legLenFld != null) legLenFld.setText(numText(var2));
         if (!"s1".equals(var1) && legSegS1 != null) legSegS1.setValue(var3);
         if (!"s2".equals(var1) && legSegS2 != null) legSegS2.setValue(var3);
         if (!"f1".equals(var1) && legSegF1 != null) legSegF1.setText(numText(var3));
         if (!"f2".equals(var1) && legSegF2 != null) legSegF2.setText(numText(var3));
         if (legSegPx1 != null) legSegPx1.setText(legSegPxText(var3));
         if (legSegPx2 != null) legSegPx2.setText(legSegPxText(var3));
      } finally {
         legLenGuard = var4;
      }
      refreshLegPreview();
      refreshCanvasLegs();   // 主体画布里的「完整腿」同步变长/变短
   }

   /**
    * 改「0 ~ N」里的 N（范围上限）：N ≥ 30、≤ LEG_SEG_CAP，两条滑条同步 setRange。
    * src = "m1"/"m2" 表示用户在改那一行的范围框，该框自己不要回写（否则正在输入的字符被打回）。
    */
   private static void applyLegSegMax(float var0, String var1) {
      float var2 = Math.max(LEG_SEG_MAX_DEFAULT, Math.min(LEG_SEG_CAP, var0));
      legSegMax = var2;
      boolean var3 = legLenGuard;
      legLenGuard = true;
      try {
         if (legSegS1 != null) legSegS1.setRange(LEG_SEG_MIN, var2);
         if (legSegS2 != null) legSegS2.setRange(LEG_SEG_MIN, var2);
         if (legSegMaxF1 != null && !"m1".equals(var1)) legSegMaxF1.setText(numText(var2));
         if (legSegMaxF2 != null && !"m2".equals(var1)) legSegMaxF2.setText(numText(var2));
      } finally {
         legLenGuard = var3;
      }
   }

   /** 两个"工"的长度行（腿贴图编辑列正下方、与其左对齐）：0 ~ N（N 可改）+ 滑条 + 段长输入框；
    *  两段恒 1:1 ⇒ 改任一段 = legLength 同步为 2×该值。 */
   private static void renderLegSegRows(Table var0) {
      float var1 = legTotalLength() / 2.0F;
      legSegMax = Math.max(LEG_SEG_MAX_DEFAULT, Math.min(LEG_SEG_CAP, var1));   // 重开页面时范围必须容得下当前段长
      // 右移：与右侧腿贴图五行编辑列左边缘对齐（左侧宽度 = 预览列宽 + 列间距）
      Table varSub = new Table();
      var0.add(varSub).left().padLeft(LEG_PREV_W + 12.0F).padTop(6.0F);
      var0.row();
      // 工1 腿主段（黄）在上、工2 细腿段（青）在下，与左侧预览里的两条标尺一一对应
      legSegRow(varSub, "[yellow]工1 腿主段[]", "s1", "f1", "m1");
      legSegRow(varSub, "[cyan]工2 细腿段[]", "s2", "f2", "m2");
   }

   /**
    * 一行「工N」：标签 | 0（定点，不可编辑）| 滑条 0~legSegMax | 范围右端 N（可改大）| 段长输入框 | ≈px。
    * 整行右端与右侧腿贴图编辑列的右缘对齐（留一点空），不再只到一小截。
    */
   private static void legSegRow(Table varSub, String var0, final String var1, final String var2, final String var3) {
      float var4 = legTotalLength() / 2.0F;
      Table var5 = new Table();
      var5.add(var0).left().width(96.0F).padRight(6.0F);
      var5.add("0").left().color(Color.lightGray).width(14.0F).padRight(4.0F);
      final Slider var6 = new Slider(LEG_SEG_MIN, legSegMax, 0.05F, false);
      final TextField var7 = new TextField(numText(legSegMax));
      final TextField var8 = new TextField(numText(var4));
      Label var9 = new Label(legSegPxText(var4));
      legLenGuard = true;
      var6.setValue(Math.max(LEG_SEG_MIN, Math.min(legSegMax, var4)));
      legLenGuard = false;
      var6.changed(() -> {
         if (legLenGuard) return;
         applyLegLength(var6.getValue() * 2.0F, var1);
      });
      var8.changed(() -> {
         if (legLenGuard) return;
         String var10 = var8.getText().trim();
         if (var10.isEmpty() || var10.endsWith(".") || var10.equals("-")) return;
         try {
            float var11 = Float.parseFloat(var10);
            if (var11 <= 0.0F) return;
            applyLegLength(var11 * 2.0F, var2);
         } catch (Exception var12) {
         }
      });
      var7.setMessageText("范围≥30");
      var7.changed(() -> {
         if (legLenGuard) return;
         String var10 = var7.getText().trim();
         if (var10.isEmpty() || var10.endsWith(".") || var10.equals("-")) return;
         try {
            float var11 = Float.parseFloat(var10);
            if (var11 <= 0.0F) return;
            applyLegSegMax(var11, var3);
         } catch (Exception var12) {
         }
      });
      var5.add(var6).width(220.0F).height(30.0F).padRight(6.0F);
      var5.add(var7).width(52.0F).height(30.0F).padRight(6.0F);
      var5.add(var8).width(62.0F).height(30.0F).padRight(6.0F);
      var5.add(var9).left().color(Color.lightGray);
      varSub.add(var5).left();
      varSub.row();
      if ("s1".equals(var1)) {
         legSegS1 = var6;
         legSegF1 = var8;
         legSegPx1 = var9;
         legSegMaxF1 = var7;
      } else {
         legSegS2 = var6;
         legSegF2 = var8;
         legSegPx2 = var9;
         legSegMaxF2 = var7;
      }
   }

   /**
    * 单条腿预览（竖直）：挂点 → 腿主段 → 膝关节 → 细腿段 → 脚，比例 = 主预览（屏幕 px / 游戏像素 同口径）。
    * 「无界」照武器 / 单位贴图编辑器（PaintUI）那套：画布整张腿图塞进一个 ScrollPane 视口里，
    * 视口宽度固定 LEG_PREV_W、高度在排版后按「框顶到页面可视区底部」实测距离向下扩到界面底部（下限 LEG_PREV_H），
    * 超出的部分靠滚动看（滚动 = 「腿图 Y」），所以腿再长、Y 挪得再远都不会被页面视口裁掉，也不会压到别的控件。
    */
   private static void renderLegPreview(Table var0) {
      disposeLegPrevTextures();
      legPrevTiles.clear();
      legPrevBox = null;
      legPrevScroll = null;
      legPrevInner = null;
      legPrevViewH = LEG_PREV_H;   // 画框 = 窗口（固定视口）；画布内容自身无界，靠滚动看，不靠"把范围撑大"
      legPrevOffY = legViewYSaved();   // 恢复上次的「腿图 Y」（存在 mods.json 的工具状态里）
      // 画布内容表：一遍一行一块（见 rebuildLegPreviewTiles），ScrollPane 靠它量内容高
      Table var5 = new Table();
      ScrollPane var6 = new ScrollPane(var5);
      var6.setSize(LEG_PREV_W, legPrevViewH);
      var6.setScrollingDisabled(true, false);   // 只竖直滚
      var6.setFadeScrollBars(false);
      var6.setOverscroll(false, false);
      var6.setClip(true);                       // 视口裁切：内容只在框内可见，框外的部分照旧存在
      var6.cullable = false;
      legPrevInner = var5;
      legPrevScroll = var6;
      // 拖动 = 滚动画布（改「腿图 Y」）；按下即「选中」（选中逻辑同引擎灯画布：点贴图 = 选中，选中才出 ▲▼）
      var6.addListener(new InputListener() {
         @Override public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (btn == KeyCode.mouseLeft) setLegTexSelected(true);
            return false;
         }
         @Override public void touchDragged(InputEvent e, float x, float y, int ptr) {
            syncLegPreviewYFromScroll("drag");
         }
         @Override public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            syncLegPreviewYFromScroll("up");
         }
      });
      WidgetGroup var7 = new WidgetGroup();
      var7.setSize(LEG_PREV_W, legPrevViewH);
      var7.cullable = false;
      var7.addListener(legPrevStopBubble());   // 按下即 stop：不让 touchDown 冒泡给外层 ScrollPane（防拖箭头时被滚轮手势抢焦点）
      var7.addChild(var6);
      // ▲▼ = 引擎灯上下箭头的复制件：先「选中」后才出现。位置固定（不跟画布滚）
      // 方向语义与引擎灯箭头一致（单击/拖动都是鼠标往哪走、贴图往哪走，不取负）。
      legArrowUpBtn = legArrowBtn("▲", LEG_PREV_W - 22.0F, legPrevViewH - 76.0F, "up");
      legArrowDownBtn = legArrowBtn("▼", LEG_PREV_W - 22.0F, legPrevViewH - 116.0F, "down");
      legArrowUpBtn.visible = legTexSel;
      legArrowDownBtn.visible = legTexSel;
      var7.addChild(legArrowUpBtn);
      var7.addChild(legArrowDownBtn);
      var0.add(var7).size(LEG_PREV_W, legPrevViewH);
      var0.row();
      legPrevBox = var7;
      rebuildLegPreviewTiles();   // 建画布内容（按高度切块 ⇒ 内容高度没有上限）
      // 建行时还没排版、也量不到内容高（此时钳位会把 Y 打成 0）：下一帧量准了再落一次 Y，并在同一帧把画框扩到页面底部
      var7.addAction(Actions.run(() -> {
         fitLegPrevToBottom();
         legPrevOffY = legViewYSaved();
         syncLegPrev();
      }));
   }

   /** 画布内容 = 一整条腿按 LEG_TILE_H 高度切块（长度无上限、单块不超 GL 纹理上限 ⇒ 再长也不会"消失"）。 */
   private static void rebuildLegPreviewTiles() {
      Table var0 = legPrevInner;
      if (var0 == null) {
         return;
      }
      float var1 = legTotalLength();
      int var2 = Math.max((int)LEG_PREV_H, legPreviewHeight(var1));
      var0.clearChildren();
      disposeLegPrevTextures();
      legPrevTiles.clear();
      try {
         for (int var3 = 0; var3 < var2; var3 += LEG_TILE_H) {
            int var4 = Math.min(LEG_TILE_H, var2 - var3);
            Pixmap var5 = buildLegPreviewPixmap(var1, var3, var4);
            Texture var6 = new Texture(var5);
            var5.dispose();
            Image var7 = new Image(new TextureRegion(var6));
            var7.setSize(LEG_PREV_W, (float)var4);
            var7.cullable = false;
            legPrevTiles.add(var7);
            legPrevTextures.add(var6);
            var0.add(var7).size(LEG_PREV_W, (float)var4);
            var0.row();
         }
         var0.invalidateHierarchy();   // 内容高变了：让 ScrollPane 重新量
      } catch (Throwable var8) {
      }
   }

   /** 画布用过的纹理统一回收（切块后有 N 张，重建页面/换腿长时必须用完就删）。 */
   static void disposeLegPrevTextures() {
      for (Texture var1 : legPrevTextures) {
         try {
            var1.dispose();
         } catch (Throwable var2) {
         }
      }
      legPrevTextures.clear();
   }

   /** 选中/取消「整条腿贴图」：只切 ▲▼ 的可见性与按钮文字，不动页面结构 ⇒ 当前界面位置不被打回。 */
   static void setLegTexSelected(boolean var0) {
      legTexSel = var0;
      if (legArrowUpBtn != null) legArrowUpBtn.visible = var0;
      if (legArrowDownBtn != null) legArrowDownBtn.visible = var0;
      if (legSelLbl != null) legSelLbl.setText(var0 ? "取消选中" : "选中");
   }

   /** 画框高度 = 框顶到页面可视区底部的实际距离（量不到就退回屏幕可用高度估算），下限 LEG_PREV_H。 */
   static void fitLegPrevToBottom() {
      WidgetGroup var0 = legPrevBox;
      if (var0 == null || legPrevScroll == null) {
         return;
      }
      float var1 = 0.0F;
      try {
         Vec2 var2 = var0.localToStageCoordinates(new Vec2(0.0F, var0.getHeight()));   // 框顶（舞台坐标，y 向上）
         ScrollPane var3 = scroller;
         float var4 = var3 != null ? var3.localToStageCoordinates(new Vec2(0.0F, 0.0F)).y : 0.0F;
         var1 = var2.y - var4 - 8.0F;   // 留 8 px 余量，别贴到边框
      } catch (Throwable var5) {
         var1 = 0.0F;
      }
      if (var1 <= 0.0F) {
         var1 = UIUtil.availHeight() - 150.0F;   // 兜底：照 PaintUI 的画布视口算法
      }
      applyLegPrevViewH(Math.max(LEG_PREV_H, Math.min(2400.0F, var1)));
   }

   /** 应用画框高度（视口 + 外框 + 所在 cell 一起改，箭头贴着框顶重排）。 */
   static void applyLegPrevViewH(float var0) {
      if (Math.abs(var0 - legPrevViewH) < 0.5F) {
         return;
      }
      legPrevViewH = var0;
      if (legPrevBox != null) {
         legPrevBox.setSize(LEG_PREV_W, var0);
         if (legPrevBox.parent instanceof Table) {
            Cell var1 = ((Table)legPrevBox.parent).getCell(legPrevBox);
            if (var1 != null) {
               var1.size(LEG_PREV_W, var0);
               var1.height(var0);
            }
            ((Table)legPrevBox.parent).invalidate();
         }
      }
      if (legPrevScroll != null) {
         legPrevScroll.setSize(LEG_PREV_W, var0);
         legPrevScroll.invalidate();
      }
      if (legArrowUpBtn != null) legArrowUpBtn.setPosition(LEG_PREV_W - 22.0F, var0 - 76.0F);
      if (legArrowDownBtn != null) legArrowDownBtn.setPosition(LEG_PREV_W - 22.0F, var0 - 116.0F);
      if (legPrevBox != null) legPrevBox.invalidateHierarchy();   // 让外层 ScrollPane 重算内容高度
      syncLegPrev();
   }

   /** 滚动位置 → 「腿图 Y」：拖动时只记值（"drag"），松手（"up"）落盘一次。 */
   static void syncLegPreviewYFromScroll(String var0) {
      ScrollPane var1 = legPrevScroll;
      if (var1 == null) return;
      legPrevOffY = var1.getScrollY();
      boolean var2 = legYGuard;
      legYGuard = true;
      try {
         if (legYFld != null) legYFld.setText(numText(legPrevOffY));
      } finally {
         legYGuard = var2;
      }
      if (!"drag".equals(var0)) legViewYSave(legPrevOffY);
   }

   /** 「腿图 Y」→ 画布滚动位置：视口固定，Y 就是滚到贴图的哪一段（范围 0 ~ 内容高 - 视口高，内容全都能滚到）。 */
   static void syncLegPrev() {
      ScrollPane var1 = legPrevScroll;
      if (var1 == null) return;
      var1.layout();   // 先让 ScrollPane 量出内容尺寸，maxY 才是最新的
      float var4 = Math.max(0.0F, var1.getWidget().getHeight() - legPrevViewH);
      legPrevOffY = Math.max(0.0F, Math.min(var4, legPrevOffY));
      var1.setScrollYForce(legPrevOffY);
      // 「腿图 Y: [] px」跟着变（三处入口：▲▼、拖画布、输入框）
      boolean var2 = legYGuard;
      legYGuard = true;
      try {
         if (legYFld != null) {
            legYFld.setText(numText(legPrevOffY));
         }
      } finally {
         legYGuard = var2;
      }
   }

   /** 整条腿的 ▲▼ 按钮：完全照引擎灯画布箭头那一套 —— TextButton + 自己的 InputListener，
    *  不去动它自带的 listener；防断触靠上一层预览框「按下即 stop」，不让事件冒泡到外层 ScrollPane。 */
   private static TextButton legArrowBtn(String var0, float var1, float var2, String var3) {
      TextButton var4 = new TextButton(var0, engArrowStyle());
      var4.getLabel().setFontScale(1.2F);
      var4.setSize(34.0F, 34.0F);
      var4.setPosition(var1, var2);
      var4.visible = legTexSel;
      var4.addListener(legWholeArrow(var3));
      return var4;
   }

   /** 整条腿上下箭头：照引擎灯 engArrowDrag 的写法 —— 用 InputListener 自己接管
    *  touchDown→touchDragged→touchUp，鼠标移出按钮也不会断触（不依赖 hover/ClickListener）。
    *  单击 = 1 格，按住拖动按屏幕增量 1:1 跟手；改的都是「腿图 Y」这一个值。
    *  方向照引擎灯箭头：鼠标往哪走、图往哪走，不取负。 */
   static InputListener legWholeArrow(final String var0) {
      return new InputListener() {
         float ly;
         float acc;
         boolean moved;

         @Override public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (btn != KeyCode.mouseLeft) return false;
            e.stop();   // 箭头自己接管这次手势：不让外层页面 ScrollPane 抢焦点 ⇒ 鼠标拖出按钮也不断触
            ly = e.stageY;
            acc = 0.0F;
            moved = false;
            return true;
         }

         @Override public void touchDragged(InputEvent e, float x, float y, int ptr) {
            acc += e.stageY - ly;
            ly = e.stageY;
            int var1 = (int)Math.floor((double)acc);
            if (var1 != 0) {
               acc -= (float)var1;
               moved = true;
               nudgeLegPreview((float)var1);
            }
         }

         @Override public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (!moved) {
               nudgeLegPreview(legArrowStepPx("up".equals(var0) ? 1.0F : -1.0F));
            }
            legViewYSave(legPrevOffY);
         }
      };
   }

   /** 预览框的按下拦截：与主画布（第 1041 行注释那一处）同款 —— 按下就 stop，
    *  不让 touchDown 冒泡给外层 ScrollPane；否则拖箭头时滚动条会抢手势、cancelTouchFocus 把拖动断掉。 */
   static InputListener legPrevStopBubble() {
      return new InputListener() {
         @Override public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            e.stop();
            return false;
         }
      };
   }

   /** 单击一格 = 4 像素 × 预览像素比（引擎 1 格 = 4 px，与引擎灯箭头「±1」同口径）。 */
   public static float legArrowStepPx(float var0) {
      return var0 * enginePxPerUnit() * Math.max(0.05F, legPreviewDisp());
   }

   /** 挪整条腿的预览位置（px，正 = 上移）：统一走 setLegPreviewY，与 Y 输入框 / 箭头同一个写入口。
    *  拖动中不落盘（src="drag"），松手时由各拖动 listener 的 touchUp 落一次盘。 */
   static void nudgeLegPreview(float var0) {
      if (var0 == 0.0F) {
         return;
      }
      setLegPreviewY(legPrevOffY + var0, "drag");
   }

   /** 腿图 Y 唯一写入口：改预览位移（px，不钳位 + 同步 Y 输入框），并落盘到 mods.json 的工具状态
    *  （重开页面 / 点保存都不会丢，不用手动保存）。src="drag" 时不落盘，避免拖动中每像素写一次文件。 */
   public static void setLegPreviewY(float var0, String var1) {
      legPrevOffY = var0;
      syncLegPrev();
      if (!"drag".equals(var1)) {
         legViewYSave(legPrevOffY);
      }
   }

   /** 读本单位的腿图 Y（工具状态，存在 mods.json 的 mod 记录里；不进单位 json、不影响进游戏表现）。 */
   public static float legViewYSaved() {
      try {
         if (mod == null || mod.legView == null) {
            return 0.0F;
         }
         String var0 = contentName();
         for (String var1 : mod.legView.split(";")) {
            int var2 = var1.indexOf('=');
            if (var2 > 0 && var0.equals(var1.substring(0, var2))) {
               return Float.parseFloat(var1.substring(var2 + 1));
            }
         }
      } catch (Throwable var3) {
      }
      return 0.0F;
   }

   /** 存本单位的腿图 Y（工具状态）：同一个单位只留一条，写回 mods.json。 */
   public static void legViewYSave(float var0) {
      try {
         if (mod == null) {
            return;
         }
         String var1 = contentName();
         StringBuilder var2 = new StringBuilder();
         if (mod.legView != null) {
            for (String var3 : mod.legView.split(";")) {
               int var4 = var3.indexOf('=');
               if (var4 <= 0 || var1.equals(var3.substring(0, var4))) {
                  continue;
               }
               if (var2.length() > 0) {
                  var2.append(';');
               }
               var2.append(var3);
            }
         }
         if (var2.length() > 0) {
            var2.append(';');
         }
         var2.append(var1).append('=').append(numText(var0));
         mod.legView = var2.toString();
         ModManager.save();
      } catch (Throwable var5) {
      }
   }

   /**
    * 主预览口径的屏幕 px / 游戏像素：与 drawTexLayerGroup 的 disp = 280 / maxSide 完全同式计算 ——
    * maxSide 取「主体贴图（已烘焙按 .orig 原图量）」与「全部 texLayers 分贴图 × sx/sy」的最大边，
    * 所以腿预览和单位主体画布是同一个像素比（用户要求：预览像素比必须与主预览一致）。
    */
   public static float legPreviewDisp() {
      float var0 = 1.0F;
      boolean var1 = false;
      try {
         Path var2 = findSpriteFile(contentName());
         if (var2 != null) {
            Path var3 = var2.resolveSibling(var2.getFileName() + ".orig");
            if (Files.isRegularFile(var3)) {
               var2 = var3;
            }
            Pixmap var4 = new Pixmap(new Fi(var2.toFile()));
            var0 = Math.max(var0, Math.max(var4.getWidth(), var4.getHeight()));
            var4.dispose();
            var1 = true;
         }
      } catch (Throwable var5) {
      }
      // 标尺/合成层同样计入 maxSide（与主预览一致，否则层比主体大时两处比例会不同）
      try {
         JsonValue var6 = root.get("texLayers");
         if (var6 != null) {
            for (JsonValue var7 : sortedLayers(var6)) {
               String var8 = var7.getString("name", "");
               if (var8.isEmpty()) {
                  continue;
               }
               Path var9 = findSpriteFile(var8);
               if (var9 == null) {
                  continue;
               }
               try {
                  Pixmap var10 = new Pixmap(new Fi(var9.toFile()));
                  float var11 = Math.max(var10.getWidth() * Math.abs(var7.getFloat("sx", 1.0F)),
                        var10.getHeight() * Math.abs(var7.getFloat("sy", 1.0F)));
                  var0 = Math.max(var0, var11);
                  var10.dispose();
                  var1 = true;
               } catch (Exception var12) {
               }
            }
         }
      } catch (Throwable var13) {
      }
      return var1 ? 280.0F / var0 : 2.0F;
   }

   /**
    * 预览实际比例 = 主预览口径，恒定不缩放（用户定性：像素比例必须一致；腿长或短一律从腿顶端起点向下延伸/缩短，
    * 超出画布被裁掉没关系，不用为了"显示完整"去改比例）。
    */
   public static float legPreviewFitDisp(float var0) {
      return legPreviewDisp();
   }

   /**
    * 画布里一段腿（任意方向）：反查几何与 pmStripDir 完全同（一个目标像素只写一次、斜向不出格状颗粒），
    * 但沿腿长度 / 粗细都按【内容包围盒】取，口径跟单腿预览那个勾选框一致：
    *   勾上 = 按参数段长缩放：内容正好铺满这一段（长 ⇒ 缩、短 ⇒ 放）；
    *   不勾 = 原像素画：段比贴图长 ⇒ 余下的空间为「空」；段比贴图短 ⇒ 画到段尾为止（截断）。
    */
   static void pmStripLegDir(Pixmap var0, Pixmap var1, float var2, float var3, float var4, float var5, float var6) {
      int[] var36 = pmContentBox(var1);
      if (var36 == null) {
         return;   // 整张全透明
      }
      int var37 = var36[1] - var36[0] + 1;   // 内容长度（沿腿）
      int var38 = var36[3] - var36[2] + 1;   // 内容粗细
      float var39 = Math.max(0.01F, var6);   // 预览像素比（1 个贴图像素 = var6 屏幕 px）
      float var8 = var4 - var2;
      float var9 = var5 - var3;
      float var10 = (float)Math.sqrt((double)(var8 * var8 + var9 * var9));
      if (var10 < 1.0F) {
         return;
      }
      float var11 = var8 / var10;        // 沿腿单位向量
      float var12 = var9 / var10;
      float var13 = -var12;              // 垂直方向（粗细方向）
      float var14 = var11;
      float var17 = Math.max(1.0F, (float)var38 * var39);   // 粗细（屏幕 px）
      float var18 = var17 / 2.0F;
      float var19 = Math.min(var2, var4) - Math.abs(var13) * var18 - 1.0F;
      float var20 = Math.max(var2, var4) + Math.abs(var13) * var18 + 1.0F;
      float var21 = Math.min(var3, var5) - Math.abs(var14) * var18 - 1.0F;
      float var22 = Math.max(var3, var5) + Math.abs(var14) * var18 + 1.0F;
      int var23 = Math.max(0, (int)Math.floor((double)var19));
      int var24 = Math.min(var0.getWidth() - 1, (int)Math.ceil((double)var20));
      int var25 = Math.max(0, (int)Math.floor((double)var21));
      int var26 = Math.min(var0.getHeight() - 1, (int)Math.ceil((double)var22));
      for (int var27 = var25; var27 <= var26; var27++) {
         for (int var28 = var23; var28 <= var24; var28++) {
            float var29 = (float)var28 + 0.5F - var2;
            float var30 = (float)var27 + 0.5F - var3;
            float var31 = var29 * var11 + var30 * var12;     // 沿腿距离
            if (var31 < 0.0F || var31 >= var10) {
               continue;
            }
            float var32 = var29 * var13 + var30 * var14 + var18;   // 0~粗细：垂直偏移
            if (var32 < 0.0F || var32 >= var17) {
               continue;
            }
            int var33;   // 沿腿：取内容里的第几个像素
            if (legTexScale) {
               var33 = (int)Math.floor((double)(var31 / var10 * (float)var37));
            } else {
               var33 = (int)Math.floor((double)(var31 / var39));   // 原像素比
               if (var33 >= var37) {
                  continue;   // 贴图用完：余下的空间为「空」
               }
            }
            if (var33 < 0) var33 = 0;
            else if (var33 >= var37) var33 = var37 - 1;
            int var34;   // 粗细：取内容里的第几个像素
            if (legTexScale) {
               var34 = (int)Math.floor((double)(var32 / var17 * (float)var38));
               if (var34 < 0) var34 = 0;
               else if (var34 >= var38) var34 = var38 - 1;
            } else {
               var34 = (int)Math.floor((double)(var32 / var39));
               if (var34 >= var38) {
                  continue;
               }
            }
            int var35 = var1.getRaw(var36[0] + var33, var36[2] + var34);
            if ((var35 & 0xff) == 0) {
               continue;
            }
            var0.setRaw(var28, var27, var35);
         }
      }
   }

   /**
    * 预览画布高度（"无界"）：按腿的真实像素长度算，腿有多长画布就有多高，不再用固定 232 裁掉。
    * 画布宽度保持 LEG_PREV_W（左给两个「工」、中间给腿），只在竖直方向按需增长。
    */
   public static int legPreviewHeight(float var0) {
      float var1 = Math.max(0.05F, var0 / 2.0F) * 4.0F * legPreviewFitDisp(var0);
      return LEG_TOP_Y + Math.max(1, (int)Math.round((double)var1)) * 2 + LEG_PREV_BOTTOM;
   }

   /** 画一条完整腿（竖直）：两个"工"竖标尺夹在腿左侧，跨度就是该段真实长度。 */
   public static Pixmap buildLegPreviewPixmap(float var0) {
      return buildLegPreviewPixmap(var0, 0, Math.max((int)LEG_PREV_H, legPreviewHeight(var0)));
   }

   /** 只画整条腿的 [var1, var1+var2) 这一段（画布切块用）：几何坐标照旧，只是整块下移 var1 后裁进这一块。
    *  所有 pm* 写入都自带边界判定，越界像素直接跳过 ⇒ 分块拼起来与整张图逐像素一致。 */
   public static Pixmap buildLegPreviewPixmap(float var0, int var1, int var2) {
      Pixmap var3 = new Pixmap((int)LEG_PREV_W, Math.max(1, var2));
      var3.fill(0);   // 全透明底（arc Pixmap.fill(int) 直接写原始像素，不混合）
      float var4 = legPreviewFitDisp(var0);
      float var5 = Math.max(0.05F, var0 / 2.0F) * 4.0F * var4;
      int var6 = LEG_TOP_Y - var1;                                  // 机体挂点 y（本块坐标）
      int var7 = var6 + Math.max(1, (int)Math.round(var5));          // 膝关节 y
      int var8 = var7 + Math.max(1, (int)Math.round(var5));          // 脚 y
      String var9;
      try {
         var9 = contentName();
      } catch (Throwable var10) {
         var9 = "";   // 页面上下文缺失（无 file 时）不该让预览崩；腿图找不到就走灰条占位
      }
      // 机体挂点
      pmFillRect(var3, LEG_CX - 4, var6 - 4, LEG_CX + 4, var6 + 4, 0x8a8a8aff);   // arc Pixmap 原始像素 = 0xRRGGBBAA（alpha 在最低字节）
      // 腿主段（<name>-leg）/ 细腿段（<name>-leg-base，缺图回退 -leg，与 Core.atlas.find 同）
      pmLegStripNamed(var3, var9 + "-leg", null, LEG_CX, var6, var7, var4);
      pmLegStripNamed(var3, var9 + "-leg-base", var9 + "-leg", LEG_CX, var7, var8, var4);
      // 膝关节（原像素居中）/ 脚（原像素、按腿方向转 90°）
      pmBlitCentered(var3, var9 + "-joint", LEG_CX, var7, var4);
      pmBlitRot90(var3, var9 + "-foot", LEG_CX, var8, var4);
      // 两个竖直的"工"：上横 + 竖线 + 下横，跨度 = 该段真实长度
      pmDimBar(var3, LEG_BAR1_X, var6, var7, LEG_RGB1);
      pmDimBar(var3, LEG_BAR2_X, var7, var8, LEG_RGB2);
      return var3;
   }

   /** 重新生成预览内容（改数值/改滑条后原地换图，不重开页面）；内容高度随腿长重算，视口内滚动查看。 */
   private static void refreshLegPreview() {
      if (legPrevInner == null) {
         return;
      }
      try {
         rebuildLegPreviewTiles();
         syncLegPrev();
      } catch (Throwable var3) {
      }
   }

   private static Pixmap loadLegSprite(String var0) {
      try {
         Path var1 = findSpriteFile(var0);
         if (var1 == null || !Files.isRegularFile(var1)) {
            return null;
         }
         return new Pixmap(new Fi(var1.toFile()));
      } catch (Throwable var2) {
         return null;
      }
   }

   private static void pmFillRect(Pixmap var0, int var1, int var2, int var3, int var4, int var5) {
      int var6 = Math.max(0, var1);
      int var7 = Math.max(0, var2);
      int var8 = Math.min(var0.getWidth() - 1, var3);
      int var9 = Math.min(var0.getHeight() - 1, var4);
      if (var8 < var6 || var9 < var7) {
         return;
      }
      var0.fillRect(var6, var7, var8 - var6 + 1, var9 - var7 + 1, var5);
   }

   /** 一张贴图「实际画了多长」：扫非全透明像素的包围盒 → {minX, maxX, minY, maxY}；整张全透明返回 null。
    *  贴图宽轴 = 沿腿长、高轴 = 粗细（与 pmLegStrip 同）⇒ 绘图长度 = maxX-minX+1、绘图粗细 = maxY-minY+1。 */
   private static int[] pmContentBox(Pixmap var0) {
      int var1 = var0.getWidth();
      int var2 = var0.getHeight();
      int var3 = var1;
      int var4 = -1;
      int var5 = var2;
      int var6 = -1;
      for (int var7 = 0; var7 < var2; var7++) {
         for (int var8 = 0; var8 < var1; var8++) {
            if ((var0.getRaw(var8, var7) & 0xff) == 0) {
               continue;
            }
            if (var8 < var3) var3 = var8;
            if (var8 > var4) var4 = var8;
            if (var7 < var5) var5 = var7;
            if (var7 > var6) var6 = var7;
         }
      }
      return var4 < 0 ? null : new int[]{var3, var4, var5, var6};
   }

   /** 打包用（游玩侧）：把一段腿贴图烘成「进游戏就定型」的 png 字节。
    *  引擎 drawLegs 是 Lines.line(region, 段起, 段止)，把整张 region 沿该段 1:1 拉满，所以：
    *   · 勾上「按贴图缩放」= 原图原字节进 jar（引擎那次拉伸本身就是「铺满整段」），不走本方法；
    *   · 不勾 = 这里把内容按原像素 1:1 贴在段起点、段长多出的部分补成透明 —— 进游戏看到的
    *     「原像素 + 空」与单腿预览/主体画布的不勾口径逐像素一致（预览 disp=1 时就是这张图）。
    *  段长口径与预览相同：世界单位 ×4 = 游戏像素；细腿段 = (legLength/2 - legExtension) ×4。
    *  长度上限 2048（图集页边）：多出的尾巴本来是透明的，截掉不损失画面。 */
   public static byte[] legBakedPngBytes(Path var0, float var1, float var2, boolean var3) {
      Pixmap var4 = null;
      try {
         if (var0 == null || !Files.isRegularFile(var0)) {
            return null;
         }
         var4 = new Pixmap(new Fi(var0.toFile()));
         int[] var5 = pmContentBox(var4);
         if (var5 == null) {
            return null;   // 整张全透明：没内容可铺，交给引擎原样
         }
         int var6 = var5[1] - var5[0] + 1;                              // 绘图长度（原像素）
         float var7 = var3 ? (var1 / 2.0F - var2) * 4.0F : var1 * 2.0F; // 该段在游玩里的像素长度
         int var8 = (int)Math.round((double)var7);
         if (var8 < 1) var8 = 1;
         if (var8 > 2048) var8 = 2048;
         int var9 = var8 < var6 ? var8 : var6;                          // 原像素不缩放：段比贴图短就截断
         Pixmap var10 = new Pixmap(var8, var4.getHeight());
         var10.fill(0);   // 段长多出的部分 = 透明（不勾的「空」）
         for (int var11 = 0; var11 < var4.getHeight(); var11++) {
            for (int var12 = 0; var12 < var9; var12++) {
               var10.setRaw(var12, var11, var4.getRaw(var5[0] + var12, var11));
            }
         }
         byte[] var13 = PixmapIO.writePngBytes(var10);
         var10.dispose();
         return var13;
      } catch (Throwable var14) {
         return null;
      } finally {
         if (var4 != null) var4.dispose();
      }
   }

   /** 一段腿的贴图怎么铺（单腿预览用）：玩家可选项 legTexScale。
    *  勾上 = 按【参数段长】var3~var4 缩放：绘图长度（内容包围盒长度）> 段长 ⇒ 缩短、< 段长 ⇒ 延长，比例 = 段长 / 绘图长度，
    *         两段各自正好铺满自己的段，不会一段按 4/5、一段按 4/3 而错位；透明留边不参与判定、不占长度。
    *         例：内容只在沿腿方向第 1、第 10 两处有像素 ⇒ 绘图长度 = 10；段长定 8 ⇒ 比例 4/5（缩短）。
    *  不勾 = 不缩放，贴图按原像素（× var5 预览像素比）从该段起点画，腿长的增减只作用在「空间」上：
    *         段比贴图长 ⇒ 多出的部分是空；段比贴图短 ⇒ 画到段尾为止（截断）。
    *  粗细两种口径相同：内容高度 × var5，居中在 var2。 */
   private static void pmLegStrip(Pixmap var0, Pixmap var1, int var2, int var3, int var4, float var5) {
      int[] var6 = pmContentBox(var1);
      if (var6 == null) {
         return;   // 整张全透明：这段什么都不画
      }
      int var7 = var6[1] - var6[0] + 1;   // 绘图长度（沿腿）
      int var8 = var6[3] - var6[2] + 1;   // 绘图粗细
      int var9 = var4 - var3;             // 参数段长（屏幕 px）
      if (var9 <= 0) {
         return;
      }
      float var19 = Math.max(0.01F, var5);   // 预览像素比（1 个贴图像素 = var5 个屏幕 px）
      int var10 = Math.max(1, (int)Math.round((double)((float)var8 * var19)));
      int var11 = var10 / 2;
      for (int var12 = 0; var12 < var9; var12++) {
         int var13 = var3 + var12;
         if (var13 < 0 || var13 >= var0.getHeight()) {
            continue;
         }
         int var14;
         if (legTexScale) {
            // 勾上：把内容区间 [var6[0], var6[1]] 铺满这一整段（长 ⇒ 缩、短 ⇒ 放；按像素中心取样，与引擎 Fill.quad 同口径）
            var14 = var6[0] + (int)Math.floor((double)((float)var12 + 0.5F) * (double)var7 / (double)var9);
         } else {
            // 不勾：原像素比走，起点锚在该段起点；贴图用完 ⇒ 这段余下的空间保持「空」
            var14 = var6[0] + (int)Math.floor((double)var12 / (double)var19);
            if (var14 > var6[1]) {
               break;
            }
         }
         if (var14 > var6[1]) var14 = var6[1];
         for (int var15 = 0; var15 < var10; var15++) {
            int var16;
            if (legTexScale) {
               var16 = var6[2] + (int)Math.floor((double)((float)var15 + 0.5F) * (double)var8 / (double)var10);
            } else {
               var16 = var6[2] + (int)Math.floor((double)var15 / (double)var19);   // 原像素比
               if (var16 > var6[3]) {
                  break;
               }
            }
            if (var16 > var6[3]) var16 = var6[3];
            int var17 = var2 - var11 + var15;
            if (var17 < 0 || var17 >= var0.getWidth()) {
               continue;
            }
            int var18 = var1.getRaw(var14, var16);
            if ((var18 & 0xff) == 0) {
               continue;
            }
            var0.setRaw(var17, var13, var18);
         }
      }
   }

   /** 缺图时画一条灰条占位（长度照样按 legLength，长度参考不受影响）。 */
   private static void pmLegStripNamed(Pixmap var0, String var1, String var2, int var3, int var4, int var5, float var6) {
      Pixmap var7 = loadLegSprite(var1);
      if (var7 == null && var2 != null) {
         var7 = loadLegSprite(var2);
      }
      if (var7 == null) {
         pmFillRect(var0, var3 - 6, var4, var3 + 6, var5, 0x80808099);
         return;
      }
      try {
         pmLegStrip(var0, var7, var3, var4, var5, var6);
      } finally {
         var7.dispose();
      }
   }

   /** 原像素居中贴一张小贴图（膝关节 / 关节底座这种不拉伸的部件）。 */
   private static void pmBlitCentered(Pixmap var0, String var1, int var2, int var3, float var4) {
      Pixmap var5 = loadLegSprite(var1);
      if (var5 == null) {
         return;
      }
      try {
         pmBlit(var0, var5, var2, var3, var4, false);
      } finally {
         var5.dispose();
      }
   }

   /** 原像素、逆时针转 90°（脚）：腿是竖着的，脚图在 atlas 里是沿 +x 的，转一下才朝下。 */
   private static void pmBlitRot90(Pixmap var0, String var1, int var2, int var3, float var4) {
      Pixmap var5 = loadLegSprite(var1);
      if (var5 == null) {
         return;
      }
      try {
         pmBlit(var0, var5, var2, var3, var4, true);
      } finally {
         var5.dispose();
      }
   }

   private static void pmBlit(Pixmap var0, Pixmap var1, int var2, int var3, float var4, boolean var5) {
      int var6 = var1.getWidth();
      int var7 = var1.getHeight();
      int var8 = var5 ? var7 : var6;   // 转 90° 后宽高互换
      int var9 = var5 ? var6 : var7;
      int var10 = Math.max(1, (int)Math.round(var8 * var4));
      int var11 = Math.max(1, (int)Math.round(var9 * var4));
      int var12 = var2 - var10 / 2;
      int var13 = var3 - var11 / 2;
      for (int var14 = 0; var14 < var11; var14++) {
         for (int var15 = 0; var15 < var10; var15++) {
            int var16;
            int var17;
            if (var5) {
               var16 = Math.min(var6 - 1, (int)Math.floor((float)var14 / var4));
               var17 = Math.min(var7 - 1, (int)Math.floor((float)(var10 - 1 - var15) / var4));
            } else {
               var16 = Math.min(var6 - 1, (int)Math.floor((float)var15 / var4));
               var17 = Math.min(var7 - 1, (int)Math.floor((float)var14 / var4));
            }
            int var18 = var1.getRaw(var16, var17);
            if ((var18 & 0xff) == 0) {
               continue;
            }
            int var19 = var12 + var15;
            int var20 = var13 + var14;
            if (var19 < 0 || var20 < 0 || var19 >= var0.getWidth() || var20 >= var0.getHeight()) {
               continue;
            }
            var0.setRaw(var19, var20, var18);
         }
      }
   }

   /** 竖直的"工"：上横 + 竖线 + 下横（跨度 = 该段真实长度；竖直腿配竖直工，方向不打架）。 */
   private static void pmDimBar(Pixmap var0, int var1, int var2, int var3, int var4) {
      int var5 = ((var4 & 0xffffff) << 8) | 0xff;   // 0xRRGGBBAA：alpha 在最低字节
      pmFillRect(var0, var1 - 7, var2, var1 + 7, var2 + 1, var5);   // 上横
      pmFillRect(var0, var1 - 7, var3 - 1, var1 + 7, var3, var5);   // 下横
      pmFillRect(var0, var1 - 1, var2, var1 + 1, var3, var5);       // 竖线
   }

   /** 本内容是不是「蜘蛛单位」（与 renderLegs 的判定同一套：纯飞行/海军没有腿，陆空 Amphibious 有腿）。 */
   public static boolean isLegsUnitContent() {
      try {
         if (contentName().isEmpty()) {
            return false;
         }
         if (folderName == null || !folderName.contains("unit")) {
            return false;
         }
         String var0 = root.getString("type", "").toLowerCase();
         if (var0.contains("flying") || var0.contains("naval")) {
            return false;
         }
         if (root.getBoolean("flying", false) && !isLandOrAirUnit()) {
            return false;
         }
         return var0.contains("legs");
      } catch (Throwable var1) {
         return false;
      }
   }

   /** 腿长 / 单条腿预览 / 主预览含腿 的说明（页面只留控件，说明文字并入「帮助」）。 */
   public static String[] legsHelpLines() {
      return new String[]{
         "[gold]腿贴图（分贴图）[]",
         "蜘蛛单位在引擎里是【分贴图】：腿主段 <名>-leg、细腿段 <名>-leg-base、脚 <名>-foot、膝关节 <名>-joint、关节底座 <名>-joint-base。缺哪张哪个部件就不画；-leg-base 缺图时引擎回退用 -leg。关节底座画在机体侧的挂点上（它不算腿的一部分），所以总在身体附近。",
         "[gold]腿长 legLength（腿贴图本身没有长度参数）[]",
         "长度只由单位字段 legLength 决定（引擎字段值，1 = 4 像素）。引擎 UnitType.drawLegs 用 Lines.line 把腿主段 / 细腿段的整张贴图【一次拉伸】铺满该段（Lines.line 内部是 Fill.quad，不是平铺）：贴图只决定粗细（= 贴图高度）与花纹，不决定长度；脚 / 膝关节 / 关节底座按原像素 1:1 画，不随长度拉伸。",
         "[gold]腿数量 legCount（本页可直接改，范围 1 ~ 64）[]",
         "腿有几条由单位字段 legCount 决定：LegsUnit.resetLegs 按 type.legCount 建腿，drawLegs 按 360/legCount 均分角度逐条画（关节底座也逐条画一次），引擎没有任何「只能 6 条」的限制；模板默认 6 是照原版血蛭 spiroct 抄的样例值。五张腿贴图是【一套图按数量复用】，不用按腿数加图。偶数左右对称，奇数也合法但两侧不严格对称；改完主预览立即重画，保存后要重新打包才会进游戏。",
         "[gold]腿是否伸缩 Stretch（开关，写在单位 json 里，打包后进游戏生效）[]",
         "引擎画腿是两段线：UnitType.drawLegs 把「挂点→膝关节」用 -leg 画、把「膝关节→脚」用 -leg-base 画（都是 Lines.line，长度＝两点距离，贴图沿距离拉伸）。膝关节由 LegsUnit.update 的 InverseKinematics.solve(legLength/2, legLength/2, …) 给出 —— 两段本来就各半截；脚（leg.base）除了 IK 之外只被 legMinLength / legMaxLength 夹一次（clampLength）。所以只要脚离挂点超过 legLength，膝关节最多只能待在半截的位置，第二段就被拉长：这就是「移动时腿伸缩」的来源，是引擎自带的结构，不是贴图或速度问题。伸缩幅度由三个字段决定：legMaxLength（脚最远伸到几倍腿长，超过 1 就开始拉长）、legMinLength（脚最近收到几倍腿长，模板 0.5 会把脚往外顶、膝盖折不回去）、legLengthScl（静止落脚半径 = 几倍腿长）。模板默认 legMaxLength 3.0 ⇒ 第二段最远可拉到 2.5×腿长，所以特别夸张；原版 spiroct / toxopid 不写这两个字段，用的是引擎默认 0.0 / 1.75，只有轻微拉伸。",
         "速度只是放大器：moveOffset ＝ moveSpace×0.85×legForwardScl，moveSpace 又随 legMoveSpace、legGroupSize 变（模板 legGroupSize=1 时 div=6，原版 spiroct 是 2 ⇒ div=3），走得越快目标点越远、脚越容易超限；legSpeed=1.0（原版 0.1）让膝关节每帧更快追上目标，伸缩会「弹」得更明显。所以不是速度「导致」伸缩，是速度把引擎本来就有的伸缩放大。",
         "开关两档写的都是真实 json 字段（引擎读得到，不会刷 Unknown field）：开＝legMinLength 0.0 / legMaxLength 1.75 / legLengthScl 1.0（原版口径，可伸缩）；关＝legMinLength 0.0 / legMaxLength 1.0 / legLengthScl 0.8（脚最远只到腿长 ⇒ 膝关节到脚恒为半截、贴图永远不被拉长；落脚半径 0.8 留出前后迈步的余量，设成 1.0 会把脚钉死在腿上、步态变成滑行）。档位由 json 现值反推（legMaxLength>1.05 或 legLengthScl>0.95 即为「开」），重开页面/点保存都保持。",
         "[gold]「贴图按段长缩放」勾选框（玩家选项，默认勾上）[]",
         "勾上：单腿预览里贴图按参数段长缩放 —— 先扫出贴图实际画到的范围（非全透明像素的包围盒），它沿腿方向的长度就是「绘图长度」；绘图长度比段长【长 ⇒ 缩短】、【短 ⇒ 延长】，比例 = 段长 / 绘图长度，最后一行正好取到内容末行，每段都正好铺满（不再重复叠加、也不留空）。例：内容只在沿腿方向第 1、第 10 两处有像素 ⇒ 绘图长度 = 10，段长定 8 就按 4/5 缩短。透明留边不参与判定、也不占长度。",
         "不勾：贴图不缩放，按原像素比（× 预览像素比）从该段起点画 —— 腿长增减作用在「空间」上：段比贴图长，多出来的那截是「空」；段比贴图短，画到段尾为止（截断）。这时两段看的是贴图本来的长度，不是缩放后的样子。",
         "两段腿【恒等长 1:1】：LegsUnit.resetLegs 把膝关节放在 legLength/2、脚放在 legLength，再按 InverseKinematics.solve(legLength/2, legLength/2, …) 求解 —— 这是引擎写死的等比，不是参数没写全。legMinLength / legMaxLength 只是「脚能伸多远 / 缩多近」的比例上下限（clamp），不改变两段之间的比例。原版 spiroct 腿长 13（约 52 px），本模板贴图就是从它导入的。当前：",
         legLengthRefText(legTotalLength()),
         "[gold]「腿图 Y」＋「选中」整条腿 + 左侧 ▲▼[]",
         "legLength 后面那个「腿图 Y: [] px」就是左侧腿图画布滚到贴图的哪一段（0 = 贴图顶端，越大越往下看），可直接输入数字，三处入口（输入框 / 鼠标上下拖画布 / ▲▼ 箭头）改的都是这一个值。范围 0 ～ 内容高 − 画框高：画框是固定视口（照武器 / 贴图编辑器的做法），高度在排版后按「框顶到页面可视区底部」的实测距离向下扩到界面底部（量不到时退回屏幕可用高度估算，下限 232），超出的内容滚着看，所以腿再长也不会被页面裁掉、不会消失。",
         "点同一行末尾的「选中」（再点一次＝取消）：选中的是【整条腿贴图】，不分部件；选中后左侧单条腿预览右缘才出现一对 ▲▼（和引擎灯的上下箭头同款，方向照引擎灯：鼠标往哪走、腿图往哪走，不取负）。▲▼ 单击一格 = 4 px × 预览像素比，按住拖动 = 一直跟手（拖出按钮、拖出预览框都不断触）。",
         "「腿图 Y」只影响本工具里的预览，不写进单位 json、也不改任何贴图，所以进游戏的表现不变；值存在工具自己的状态里（跟着这个 mod 保存），重开页面、点保存都保持，不会被打回顶端。",
         "[gold]左侧「单条腿」竖直预览[]",
         "按引擎真实结构画：挂点 → 腿主段 → 膝关节 → 细腿段 → 脚；缺图时画灰条占位，长度照样按 legLength。像素比例与上方主体画布完全同口径（disp = 280 / 主体最长边，主体已烘焙按 .orig 原图量，合成层缩放也计入），两边可以直接对着比大小。",
         "腿变长 / 变短一律从腿顶端起点（挂点）向下延伸 / 缩短。腿图画布放在一个固定视口里（照武器 / 贴图编辑器的无界做法：整张腿图塞进 ScrollPane 视口，内容多长就滚多少），腿再长也不会被裁、不会被页面视口切掉、也不会压到别的控件；**画布可以直接用鼠标上下拖**（拖的就是滚动 = 「腿图 Y」，不动 legLength），拖到的位置会记下来。",
         "[gold]两个竖直的「工」＝两段腿的真实长度[]",
         "工1（黄）横跨腿主段、工2（青）横跨细腿段：每条工的上横 / 竖线 / 下横之间的跨度就是该段的真实长度（按上面的像素比例换算）。两段恒 1:1，所以表里改任一段，另一段立刻同步、legLength 跟着变成 2×段长。每行是「0 ～ N」：左边 0 是定点（不可改），右边 N 是滑条范围右端，默认 30、可直接改大（≥30）；段长超过 N 时 N 自动抬到该值，所以长度没有 30 的天花板（引擎 legLength 本身也无上限，只有防呆上限 500）。滑条和数值框都行，改完预览立即重画，不用重开页面。",
         "[gold]主预览（主体画布）里也画出完整的腿[]",
         "除主体贴图外，按 legCount 把整条腿（腿主段 + 细腿段 + 膝关节 + 脚 + 关节底座）全部画在身体之下（引擎就是先画腿再画身体）：角度按 360/legCount 均分、挂点距中心 legBaseOffset、长度取当前 legLength，改腿长 / 换腿贴图能直接在主体画布上看整体效果。这里的腿主段 / 细腿段跟左侧单腿预览用【同一个勾选框】：勾上 = 按参数段长缩放（正好铺满该段），不勾 = 原像素画（段比贴图长就留空、短就截断）。这块画布也是【无界】的：腿图按真实像素比按需生成（不足 320 用 320，腿长就跟着变大），画布下方另留一条空白带，腿向下越界时仍落在画布带里；腿图还能按住直接拖动（只改显示位置，不写 json），把越界的那截拖进视野看。"
      };
   }

   /**
    * 主预览画布（320×320，中心 160,160）里画出 legCount 条完整的腿。与引擎同口径：
    *   角度 = baseRotation + 360/legCount × (i + 0.5)（LegsUnit.defaultLegAngle，静止姿态）
    *   挂点 = 单位中心 + dir(角) × legBaseOffset；膝关节在 legLength/2、脚在 legLength（resetLegs）
    *   腿主段 / 细腿段 = 沿几何长度平铺贴图（粗细 = 贴图高度 × disp）；脚 / 膝关节 / 关节底座 = 原像素
    * 没有腿主段贴图时返回 null（不画腿，避免灰块糊在身体上）。
    */
   public static Pixmap buildCanvasLegsPixmap(float var0) {
      String var1;
      try {
         var1 = contentName();
      } catch (Throwable var2) {
         return null;
      }
      Pixmap var3 = loadLegSprite(var1 + "-leg");
      if (var3 == null) {
         return null;
      }
      Pixmap var4 = null;
      boolean var5 = false;
      try {
         int var6 = legCountValue();   // 11/26 与「腿数量 legCount」控件同一个取数口径（1~64）
         float var8 = 3.0F;
         try {
            var8 = Math.max(0.0F, root.getFloat("legLength", 3.0F));
         } catch (Throwable var9) {
         }
         // 11/26 腿是否伸缩的「关」档把落脚半径收到 legLengthScl×腿长（脚最远只到腿长），
         // 主预览按引擎静止姿态同一口径画；默认 1.0 时不改变任何现有表现。
         try {
            var8 *= Math.max(0.1F, Math.min(1.0F, root.getFloat("legLengthScl", 1.0F)));
         } catch (Throwable var9b) {
         }
         float var10 = 0.0F;
         try {
            var10 = root.getFloat("legBaseOffset", 0.0F);
         } catch (Throwable var11) {
         }
         float var12 = 0.0F;
         try {
            var12 = root.getFloat("legExtension", 0.0F);
         } catch (Throwable var13) {
         }
         var4 = loadLegSprite(var1 + "-leg-base");
         if (var4 == null) {
            var4 = var3;
            var5 = true;   // 回退共用 -leg，dispose 时只释放一次
         }
         float var14 = 4.0F * var0;   // 屏幕 px / 世界单位（1 世界单位 = 4 游戏像素）
         // 画布"无界"：不再固定 320×320 把长腿切掉 —— 边长按【最远的脚 + 腿粗细 + 余量】实算，
         // 腿多长图就多大（上限 CANVAS_LEGS_MAX 只为纹理/内存兜底），中心仍对齐单位中心。
         int var29 = canvasLegsSidePx(var0, var8, var10, var12, var3.getHeight(), var4.getHeight());
         float var30 = (float)var29 / 2.0F;   // 单位中心（画布中心）
         Pixmap var15 = new Pixmap(var29, var29);
         var15.fill(0);
         for (int var16 = 0; var16 < var6; var16++) {
            float var17 = 360.0F / (float)var6 * ((float)var16 + 0.5F);   // 静止姿态角度（度，屏幕坐标：0=右、90=下）
            float var18 = Mathf.cosDeg(var17);
            float var19 = Mathf.sinDeg(var17);
            float var20 = var30 + var18 * var10 * var14;   // 挂点（与单位中心重合时就是画布中心）
            float var21 = var30 + var19 * var10 * var14;
            float var22 = var20 + var18 * (var8 / 2.0F) * var14;   // 膝关节
            float var23 = var21 + var19 * (var8 / 2.0F) * var14;
            float var24 = var20 + var18 * var8 * var14;   // 脚
            float var25 = var21 + var19 * var8 * var14;
            // 脚（原像素、朝腿方向；引擎把脚画在腿线之下）
            pmBlitRotNamed(var15, var1 + "-foot", var24, var25, var0, var17);
            // 腿主段 / 细腿段（贴图宽轴沿腿长铺，贴图只决定粗细与花纹；口径跟单腿预览的勾选框一致）
            pmStripLegDir(var15, var3, var20, var21, var22, var23, var0);
            float var26 = var22 + var18 * var12 * var14;
            float var27 = var23 + var19 * var12 * var14;
            pmStripLegDir(var15, var4, var26, var27, var24, var25, var0);
            // 膝关节（原像素、不旋转）
            pmBlitRotNamed(var15, var1 + "-joint", var22, var23, var0, 0.0F);
         }
         // 关节底座：挂在每条腿的挂点上（legBaseOffset=0 时都在中心，画一次就够），旋转 = baseRotation - 90
         pmBlitRotNamed(var15, var1 + "-joint-base", var30, var30, var0, -90.0F);
         return var15;
      } catch (Throwable var29) {
         return null;
      } finally {
         var3.dispose();
         if (!var5 && var4 != null) {
            var4.dispose();
         }
      }
   }

   /**
    * 主预览腿图边长（纯函数，可单测）：单位中心到最远脚的距离 ×2（画布中心对称），
    * 不小于画布宽、不超过上限。
    * disp = 屏幕 px / 游戏像素；legLength/legBaseOffset/legExtension 是世界单位（×4 得游戏像素）。
    */
   public static int canvasLegsSidePx(float var0, float var1, float var2, float var3, int var4, int var5) {
      float var6 = 4.0F * var0;
      float var7 = (Math.abs(var2) + Math.max(0.0F, var1) + Math.abs(var3)) * var6
            + (float)Math.max(var4, var5) * var0 * 0.5F + 10.0F;
      int var8 = (int)Math.ceil((double)(var7 * 2.0F));   // 中心对称：单位中心到最远脚的距离 ×2 就是边长
      return Math.min(CANVAS_LEGS_MAX, Math.max((int)CANVAS_W, var8));
   }

   /** 把「完整腿」图层加到主体画布最底层（引擎先画腿再画身体 ⇒ 腿在身体之下）。
    *  图比画布大时按画布中心对齐贴上（Group 不裁剪 ⇒ 超出部分照画），并且可拖动查看越界的那截。 */
   private static void addLegsToCanvas(arc.scene.ui.layout.WidgetGroup var0, float var1) {
      if (!isLegsUnitContent()) {
         return;
      }
      try {
         Pixmap var2 = buildCanvasLegsPixmap(var1);
         if (var2 == null) {
            return;
         }
         int var6 = var2.getWidth();
         Texture var3 = new Texture(var2);
         var2.dispose();
         Image var4 = new Image(new TextureRegion(var3));
         var4.setSize((float)var6, (float)var6);
         var4.touchable = Touchable.enabled;   // 可拖动：把越界的腿拖进可见范围（纯预览位移，不写 json）
         var4.addListener(canvasLegsDrag());
         var0.addChild(var4);
         placeCanvasLegs(var4);
         canvasLegsImg = var4;
      } catch (Throwable var5) {
      }
   }

   /** 腿图层落点：画布中心(160,160) 对准单位中心，再叠加拖动位移。 */
   static void placeCanvasLegs(Image var0) {
      float var1 = var0.getWidth();
      var0.setPosition(CANVAS_W / 2.0F - var1 / 2.0F + canvasLegsOffX, CANVAS_H / 2.0F - var1 / 2.0F + canvasLegsOffY);
   }

   /** 画布腿图层拖动手势：任意方向平移腿图（只改显示位置，不动 legLength / 贴图）。 */
   static InputListener canvasLegsDrag() {
      return new InputListener() {
         float lx, ly;
         @Override public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode btn) {
            if (btn != KeyCode.mouseLeft) return false;
            lx = e.stageX;
            ly = e.stageY;
            return true;
         }
         @Override public void touchDragged(InputEvent e, float x, float y, int ptr) {
            canvasLegsOffX += e.stageX - lx;
            canvasLegsOffY += e.stageY - ly;
            lx = e.stageX;
            ly = e.stageY;
            Image var0 = canvasLegsImg;
            if (var0 != null) placeCanvasLegs(var0);
         }
      };
   }

   /** 腿长改动后原地重画主体画布里的腿（不重建画布 ⇒ 不会把用户拖到一半的手柄/选中层清掉）。 */
   private static void refreshCanvasLegs() {
      Image var0 = canvasLegsImg;
      if (var0 == null) {
         return;
      }
      try {
         Pixmap var1 = buildCanvasLegsPixmap(Math.max(0.05F, lyrDisp));
         if (var1 == null) {
            return;
         }
         int var5 = var1.getWidth();
         Texture var2 = new Texture(var1);
         var1.dispose();
         TextureRegion var3 = var0.getRegion();
         var0.setDrawable(new TextureRegion(var2));
         var0.setSize((float)var5, (float)var5);
         placeCanvasLegs(var0);   // 换图后尺寸可能变了，重新按中心+拖动位移落点
         if (var3 != null && var3.texture != null && var3.texture != var2) {
            var3.texture.dispose();
         }
      } catch (Throwable var4) {
      }
   }

   /**
    * 任意方向的腿段（画布用）：语义与引擎 UnitType.drawLegs 完全一致 —— 引擎是
    * Lines.stroke(region.height * scl) + Lines.line(region, x1,y1,x2,y2, false)，而 Lines.line 内部是
    * Fill.quad，把**整张 region 一次拉伸**映射到这段线上（不是平铺）。
    * 所以这里按目标像素反查 (沿腿距离, 垂直偏移) 再取贴图 texel：一个像素只写一次，
    * 斜向腿不会出现"相邻竖带走同一列、行号却各跳一格"的格状颗粒（旧版平铺版就是这个噪点来源）。
    */
   static void pmStripDir(Pixmap var0, Pixmap var1, float var2, float var3, float var4, float var5, float var6, float var7) {
      float var8 = var4 - var2;
      float var9 = var5 - var3;
      float var10 = (float)Math.sqrt((double)(var8 * var8 + var9 * var9));
      if (var10 < 1.0F) {
         return;
      }
      float var11 = var8 / var10;        // 沿腿单位向量
      float var12 = var9 / var10;
      float var13 = -var12;              // 垂直方向（粗细方向）
      float var14 = var11;
      int var15 = var1.getWidth();       // 贴图宽轴 = 沿腿长（整张拉伸铺满这一段）
      int var16 = var1.getHeight();      // 贴图高轴 = 腿的粗细
      float var17 = Math.max(1.0F, var7);     // 粗细（屏幕 px）= 引擎 stroke
      float var18 = var17 / 2.0F;
      float var19 = Math.min(var2, var4) - Math.abs(var13) * var18 - 1.0F;
      float var20 = Math.max(var2, var4) + Math.abs(var13) * var18 + 1.0F;
      float var21 = Math.min(var3, var5) - Math.abs(var14) * var18 - 1.0F;
      float var22 = Math.max(var3, var5) + Math.abs(var14) * var18 + 1.0F;
      int var23 = Math.max(0, (int)Math.floor((double)var19));
      int var24 = Math.min(var0.getWidth() - 1, (int)Math.ceil((double)var20));
      int var25 = Math.max(0, (int)Math.floor((double)var21));
      int var26 = Math.min(var0.getHeight() - 1, (int)Math.ceil((double)var22));
      for (int var27 = var25; var27 <= var26; var27++) {
         for (int var28 = var23; var28 <= var24; var28++) {
            float var29 = (float)var28 + 0.5F - var2;
            float var30 = (float)var27 + 0.5F - var3;
            float var31 = var29 * var11 + var30 * var12;     // 沿腿距离
            if (var31 < 0.0F || var31 >= var10) {
               continue;
            }
            float var32 = var29 * var13 + var30 * var14 + var18;   // 0~粗细：垂直偏移
            if (var32 < 0.0F || var32 >= var17) {
               continue;
            }
            int var33 = (int)Math.floor((double)(var31 / var10 * (float)var15));
            if (var33 < 0) var33 = 0;
            else if (var33 >= var15) var33 = var15 - 1;
            int var34 = (int)Math.floor((double)(var32 / var17 * (float)var16));
            if (var34 < 0) var34 = 0;
            else if (var34 >= var16) var34 = var16 - 1;
            int var35 = var1.getRaw(var33, var34);
            if ((var35 & 0xff) == 0) {
               continue;
            }
            var0.setRaw(var28, var27, var35);
         }
      }
   }

   /** 读一张腿部件贴图并「按角度旋转」贴到画布（原像素 × disp），用完即释放。 */
   private static void pmBlitRotNamed(Pixmap var0, String var1, float var2, float var3, float var4, float var5) {
      Pixmap var6 = loadLegSprite(var1);
      if (var6 == null) {
         return;
      }
      try {
         pmBlitRot(var0, var6, var2, var3, var4, var5);
      } finally {
         var6.dispose();
      }
   }

   /** 原像素缩放 × disp、绕中心旋转 angleDeg（屏幕坐标，y 向下）；最近邻采样。 */
   static void pmBlitRot(Pixmap var0, Pixmap var1, float var2, float var3, float var4, float var5) {
      int var6 = var1.getWidth();
      int var7 = var1.getHeight();
      float var8 = Mathf.cosDeg(var5);
      float var9 = Mathf.sinDeg(var5);
      // 目标盒取贴图对角线（任意角度都装得下），否则 90° 会把长边裁掉
      int var10 = Math.max(3, (int)Math.round(Math.sqrt((double)((float)(var6 * var6 + var7 * var7))) * (double)var4) + 1);
      int var11 = var10;
      float var12 = (float)var10 / 2.0F;
      float var13 = (float)var11 / 2.0F;
      for (int var14 = 0; var14 < var11; var14++) {
         for (int var15 = 0; var15 < var10; var15++) {
            float var16 = (float)var15 + 0.5F - var12;
            float var17 = (float)var14 + 0.5F - var13;
            // 反旋转回源坐标：u' = u·cos + v·sin；v' = -u·sin + v·cos
            float var18 = var16 * var8 + var17 * var9;
            float var19 = -var16 * var9 + var17 * var8;
            int var20 = (int)Math.floor((double)(var18 / var4 + (float)var6 / 2.0F));
            int var21 = (int)Math.floor((double)(var19 / var4 + (float)var7 / 2.0F));
            if (var20 < 0 || var21 < 0 || var20 >= var6 || var21 >= var7) {
               continue;
            }
            int var22 = var1.getRaw(var20, var21);
            if ((var22 & 0xff) == 0) {
               continue;
            }
            int var23 = (int)Math.round((double)var2) - var10 / 2 + var15;
            int var24 = (int)Math.round((double)var3) - var11 / 2 + var14;
            if (var23 < 0 || var24 < 0 || var23 >= var0.getWidth() || var24 >= var0.getHeight()) {
               continue;
            }
            var0.setRaw(var23, var24, var22);
         }
      }
   }

   // 11/15 引擎/尾焰重做（参照单位武器贴图 AmmoEditorUI 的行模型，11/15 夜第二次修正）：
   //   引擎 = engines[] 逐条，每行「缩略图 + x/y/半径/旋转 + 导入原版贴图/导入/编辑/选中/删除」；
   //   贴图约定 sprites/<子目录>/<单位名>-engine.png、-engine2.png ……（缺省自动生成六边形灯贴图），
   //   保存时烘焙进单位主体 png（游戏加载主体贴图＝合成结果）；
   //   原版引擎火焰＝UnitEngine.draw() 的两个脉冲圆：外圈半径 (radius + absin(2, radius/4)) * elevation、
   //   内芯半径 rad/2 且沿 rotation 偏移 rad/4 —— 它是运行时特效，不是贴图，画布按原版实时画这层圆
   //   （EngFlameLayer），不用全透明 engineColor 藏；半径=真实放缩，rotation=亮芯偏移方向；
   //   尾焰＝尾端那颗圆形火焰，在原版里就是 engines[] 的一条圆点（没有独立的"尾焰对象"、也没有三角尾焰），
   //   所以尾焰行直接编辑 engines[] 的最后一条，位置同样靠画布上的四向箭头按钮调。
   //   交互：画布上不提供"点住贴图拖动"，位置/半径/旋转一律走按钮 + 手柄；手柄按 engines[] 的数据算位置，
   //   因此对象一动按钮就跟着动。
   static final ArrayList<Image> engImgs = new ArrayList<>();
   static final ArrayList<int[]> engTexSize = new ArrayList<>();
   static WidgetGroup engGrp;
   static int engSel = -1;   // 画布上选中的喷口序号（engines[] 下标）；-1 = 未选中；-2 = 选中尾焰（= 最后一条）
   static float[] engEditOffset = new float[]{5.0F};   // 引擎字段 engineOffset（旧内容迁移/兜底用）
   // 引擎行/尾焰行共用的列网格（固定宽度 ⇒ 行行严格对齐）
   // 11/16 夜：按钮整体加大（高 32→44、宽 56/40→74/54、重叠 16→22），同样宽度下按钮更满、行更紧凑。
   static final float ENG_ICON_W = 42.0F;
   static final float ENG_NAME_W = 56.0F;
   static final float ENG_NUM_W = 66.0F;
   /** 引擎灯"透明"滑条那一列的宽度（滑条 + 数值）。 */
   static final float ENG_ALPHA_W = 128.0F;
   static final float ENG_BTN_H = 44.0F;
   // 相邻操作按钮的负 padRight（逻辑单位）：八边形按钮的透明角会在相邻处拼出菱形空隙，
   // 重叠 22 可完全闭合、呈连续分段条（像素级渲染验证）。
   static final float ENG_BTN_OVERLAP = 22.0F;
   static final ArrayList<EngNumF[]> engRowNums = new ArrayList<>();   // 每行 x/y/radius/rotation 输入框（按钮改完原地回写）
   static TextButton[] engArrowBtns;   // 选中喷口的四向箭头（照武器编辑器的画布按钮）
   static arc.scene.Element[] engScaleBtns;   // 选中喷口的放缩手柄：右上=矩形(半径)，右下=1/4圆弧线(旋转)
   static TextureRegion engArcTex;
   static String engTrailColorHex = "";
   static boolean reopenKeepRoot = false;   // true = 下次 refreshAndReopen 保留内存里的 root（不重读磁盘）

   /** 一行里的一个数值框 + 它自己的“程序回写”防回调标记。 */
   static class EngNumF {
      TextField f;
      boolean[] g;
   }

   /** 陆空单位判定（只用于"腿贴图"是否保留）：Amphibious 模板（type=mech + flying + lowAltitude）。
    *  注意：尾焰的显示归属不走这里，见 showsTailFlame（飞行单位也有尾焰）。 */
   static boolean isLandOrAirUnit() {
      if (root == null) {
         return false;
      }
      return root.getBoolean("lowAltitude", false) && root.getBoolean("flying", false);
   }

   /** 尾焰归属（纯函数，便于断言）：飞行单位（type=flying 或 flying:true，含陆空 Amphibious）显示尾焰；
    *  地面/爬行/蜘蛛/坦克/海军一律不显示。原来只认陆空单位 ⇒ 纯飞行单位（如 Flying-1）虽然 json 里
    *  早已有 engines[] 末条尾焰，编辑行与画布圆点却都不生成，看起来就是"尾焰不显示"。 */
   public static boolean showsTailFlame(JsonValue var0) {
      if (var0 == null) {
         return false;
      }
      String var1 = var0.getString("type", "");
      return var0.getBoolean("flying", false) || var1.toLowerCase().contains("flying");
   }

   /** 单位页统一画布（与方块页 drawTexLayerGroup 同款 320×320、中心 (160,160)）：
    *  主体贴图 + 碰撞箱直接拖框 + 引擎贴图（engines[] 逐条）+ 尾焰数值预览（仅陆空单位）。 */
   private static int renderUnitCanvas(Table var0) {
      String var1 = contentName();
      if (var1.isEmpty()) {
         return 0;
      }
      String var2 = root.getString("type", "");
      hasFlying = var2.toLowerCase().contains("flying") || root.getBoolean("flying", false);
      WidgetGroup var5 = lyrGrp;
      Table varPv = prevPvBox;
      if (var5 == null || varPv == null) {
         return 0;
      }

      // 老内容迁移（纯函数，见 migrateLegacyEngines）：
      //   缺 engines[] ⇒ 按 engineOffset/engineSize 造一条；旧的 trailSprite ⇒ engines[] 末尾补一颗尾焰圆点。
      migrateLegacyEngines(root);
      // 把灯的放缩从已保存的 parts[0].xScl 同步回 engines[0].scale（编辑模型以 engines 为准）。
      seedLampScaleFromParts(root);
      JsonValue varEng = root.get("engines");

      // 11/15 夜·第二轮（用户：引擎和尾焰各自独立）：移动/放缩/旋转已做进每一行自己的紧凑按钮里，
      // 行与行之间不再共享"选中"状态 ⇒ 这里仍从"未选中"起步（画布上只有贴图本身，不默认缩画布），
      // 想用画布上的大箭头/半径矩形/旋转弧线时点该行的「选中」即可。
      engSel = -1;

      engEditTrail[0] = root.getFloat("trailLength", hasFlying ? 10.0F : 0.0F);
      engEditSize[0] = Math.max(0.1F, root.getFloat("engineSize", 2.5F));
      engEditOffset[0] = Math.max(0.1F, root.getFloat("engineOffset", 5.0F));
      engTrailColorHex = root.getString("trailColor", "");
      engRowNums.clear();

      // 画布：引擎脉冲圆画在主体之下（原版 draw() 里 drawTrail/drawEngines 都在 drawBody 之前，
      // 圆点在游戏里是"从机体边缘透出来"的，预览必须同序，否则预览好看、进图全被机体盖住）
      engGrp = var5;
      engImgs.clear();
      engTexSize.clear();
      var5.addChildAt(0, new EngFlameLayer());

      int varIdx = 0;

      for (JsonValue varE = varEng.child; varE != null; varE = varE.next, varIdx++) {
         if (varIdx != 0) {
            // 尾焰（末条）只是圆形动态光特效，没有静态灯图：画布上不挂 Image（圆点由 EngFlameLayer 画）。
            engImgs.add(null);
            engTexSize.add(new int[]{1, 1});
            continue;
         }
         Path varSp = ensureEngineSprite(varIdx);
         if (varSp == null) {
            engImgs.add(null);
            engTexSize.add(new int[]{1, 1});
            continue;
         }

         try {
            Pixmap varPm = new Pixmap(new Fi(varSp.toFile()));
            Texture varTex = new Texture(varPm);
            // 灯贴图是 LAMP_SS 倍超采样生成的：用线性过滤缩小显示，放大时不出现硬像素块
            varTex.setFilter(Texture.TextureFilter.linear);
            Image varIm = new Image(new TextureRegion(varTex));
            final int varIdxF = varIdx;
            // 画布上不支持"点住贴图拖动"，只保留单击选中；位置一律由四向箭头按钮 / 数值框改，避免拖动轨迹与引擎圈脱节。
            varIm.touchable = Touchable.enabled;
            varIm.addListener(new InputListener() {
               @Override
               public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode button) {
                  engSel = varIdxF;
                  refreshEnginePreview();
                  return true;
               }
            });

            if (collBoxActor != null && collBoxActor.parent == var5) {
               var5.addChildBefore(collBoxActor, varIm);
            } else {
               var5.addChild(varIm);
            }

            engImgs.add(varIm);
            // 尺寸按"逻辑尺寸"记（12×30），贴图本身是超采样高分辨率 ⇒ 同放缩值下画布大小不变、边缘更平滑
            engTexSize.add(new int[]{LAMP_W, LAMP_H});
         } catch (Throwable varT) {
            engImgs.add(null);
            engTexSize.add(new int[]{1, 1});
         }
      }

      // 选中喷口的四向箭头 + 两个放缩矩形（照武器编辑器的画布控件）；
      // 用 InputListener 自己接管 touchDown→touchDragged，鼠标移出按钮也不会断触（不依赖 hover/ClickListener）。
      engArrowBtns = new TextButton[4];
      String[] varDirs = new String[]{"up", "down", "left", "right"};
      String[] varSyms = new String[]{"▲", "▼", "◀", "▶"};
      for (int varAi = 0; varAi < 4; varAi++) {
         TextButton varAb = new TextButton(varSyms[varAi], engArrowStyle());
         varAb.getLabel().setFontScale(1.2F);
         varAb.setSize(46.0F, 46.0F);
         varAb.visible = false;
         varAb.addListener(engArrowDrag(varDirs[varAi]));
         var5.addChild(varAb);
         engArrowBtns[varAi] = varAb;
      }
      engScaleBtns = new arc.scene.Element[2];
      engScaleBtns[0] = new TextButton("", engRectStyle());
      engScaleBtns[0].setSize(26.0F, 26.0F);
      engScaleBtns[0].visible = false;
      engScaleBtns[0].addListener(engScaleDrag(0));
      var5.addChild(engScaleBtns[0]);
      engScaleBtns[1] = makeEngineArcHandle();
      engScaleBtns[1].visible = false;
      var5.addChild(engScaleBtns[1]);

      // 主体场域叠加层 + 缩放手柄：本页引擎贴图与箭头是后加的，这里把它们提回最上层，
      // 否则场域圆环会被引擎灯贴图盖住、中心点也点不到（单位页的场挂 UnitType.abilities[]）。
      if (canvasFieldOverlay != null) var5.addChild(canvasFieldOverlay);
      if (fieldScaleHandle != null) var5.addChild(fieldScaleHandle);
      refreshFieldBox();

      refreshEnginePreview();
      // 引擎行与尾焰行共用同一列网格：图标 | 名称 | ①②③④ 四个数值 | 5 个操作按钮。
      // 列宽/行高/按钮尺寸全部固定，行与行严格对齐（不再各用一张 Table 各排各的 ⇒ 不再参差）。
      Table varEngBox = new Table();
      varPv.add(varEngBox).center().colspan(3).padTop(4.0F);
      varPv.row();
      boolean varLandAir = showsTailFlame(root);
      varEngBox.add("[lightgray]每行「▲▼◀▶ / - / + / ↺ ↻」= 该行自己的移动(±1)、放缩(±0.5)、旋转(±15°)"
         + (varLandAir ? "，引擎与尾焰互不影响；" : "；")
         + "点「选中」后画布上另出大箭头/半径矩形/旋转弧线[]")
         .left().colspan(13).padBottom(2.0F);
      varEngBox.row();
      varEngBox.add().width(ENG_ICON_W);
      varEngBox.add("[lightgray]名称[]").width(ENG_NAME_W).left();
      varEngBox.add("[lightgray]x[]").width(ENG_NUM_W);
      varEngBox.add("[lightgray]y[]").width(ENG_NUM_W);
      varEngBox.add("[lightgray]放缩[]").width(ENG_NUM_W);
      varEngBox.add("[lightgray]旋转[]").width(ENG_NUM_W);
      varEngBox.add("[lightgray]透明[]").width(ENG_ALPHA_W);
      varEngBox.add("[lightgray]操作[]").left().colspan(5).padLeft(3.0F);
      varEngBox.row();
      // 11/16 尾焰与引擎彻底独立：migrateLegacyEngines 已保证 engines[] 恰好两条，
      // 首条=引擎(index 0)、末条=尾焰(index 1)，各自独立 x/y/半径/旋转/贴图，互不影响；没有"添加引擎"按钮。
      engineRow(varEngBox, varEng.child, 0, "引擎", true);
      // 飞行单位与陆空单位（Amphibious）都保留尾焰；地面/爬行/蜘蛛/坦克/海军的尾焰整行与画布预览不生成。
      if (varLandAir) {
         varEngBox.add().colspan(13).height(6.0F);
         varEngBox.row();
         engineRow(varEngBox, varEng.child.next, 1, "尾焰", false);
      }
      // 11/15 夜·第二轮（用户「拖尾删除」）：原版 Trail 拖尾（trailLength/trailColor）整行已删，
      // 页面不再提供该项编辑；json 里的既有值原样保留、保存时照旧回写（不清除用户已有数据）。

      // 场域（多场）：单位本体一份（abilities[] 的 FieldAbility），紧跟引擎/尾焰行之后（不占武器槽）。
      try {
         Table varWf = new Table();
         varWf.left();
         varPv.add(varWf).center().colspan(3).padTop(6.0F);
         varPv.row();
         renderUnitBodyField(varWf);
      } catch (Throwable ignored) {
      }

      // 碰撞箱 hitSize：直接编辑主预览画布上的框，与框拖拽双向联动
      Table varHs = new Table();
      varHs.add("碰撞箱 hitSize:").left().padRight(6.0F);
      final boolean[] varGuardHs = new boolean[]{false};
      final TextField varHf = new TextField(String.valueOf(getFloatSafe(root, "hitSize", 8.0F)));
      varHf.setMessageText("如8");
      collHitSizeFld = varHf;
      varHf.changed(() -> {
         if (varGuardHs[0]) return;
         String varS = varHf.getText().trim();
         if (varS.isEmpty() || varS.endsWith(".")) return;
         try {
            float varV = Math.max(0.5F, Float.parseFloat(varS));
            setFieldNum(root, "hitSize", Float.toString(varV));
            refreshCollBox();
         } catch (Exception varE6) {
         }
      });
      varHs.add(varHf).width(70.0F).height(30.0F).padRight(8.0F);
      TextButton varHMinus = new TextButton("-", Styles.flatt);
      varHMinus.clicked(() -> {
         float varV = Math.max(0.5F, getFloatSafe(root, "hitSize", 8.0F) - 0.5F);
         varGuardHs[0] = true;
         varHf.setText(Float.toString(varV));
         varGuardHs[0] = false;
         setFieldNum(root, "hitSize", Float.toString(varV));
         refreshCollBox();
      });
      varHs.add(varHMinus).size(36.0F, 30.0F).padRight(2.0F);
      TextButton varHPlus = new TextButton("+", Styles.flatt);
      varHPlus.clicked(() -> {
         float varV = Math.min(200.0F, getFloatSafe(root, "hitSize", 8.0F) + 0.5F);
         varGuardHs[0] = true;
         varHf.setText(Float.toString(varV));
         varGuardHs[0] = false;
         setFieldNum(root, "hitSize", Float.toString(varV));
         refreshCollBox();
      });
      varHs.add(varHPlus).size(36.0F, 30.0F).padRight(12.0F);
      varPv.add(varHs).center().colspan(3).padTop(4.0F);
      varPv.row();

      // 11/16 夜：单位灯光。原版 UnitType.drawLight 按 lightRadius / lightColor / lightOpacity 给单位挂一个光源
      // （Drawf.light → LightRenderer 加法进光照缓冲），黑夜的 darkness 调色压不暗光源覆盖的地方；
      // 引擎灯（静态贴图）和尾焰（动态圆）都画在这个单位身上，所以给单位声明光源就等于"灯在黑夜发光"。
      // 三个框留空就删掉字段（保持原版默认无光），没设置过的单位不受影响。
      Table varLt = new Table();
      varLt.add("灯光半径 lightRadius:").left().padRight(6.0F);
      final TextField varLrf = new TextField(root.getString("lightRadius", ""));
      varLrf.setMessageText("0=不发光，如36");
      varLrf.changed(() -> {
         String varS = varLrf.getText().trim();
         if (varS.isEmpty() || varS.endsWith(".")) return;
         try {
            float varV = Float.parseFloat(varS);
            if (varV <= 0.0F) {
               root.remove("lightRadius");
            } else {
               setFieldNum(root, "lightRadius", Float.toString(varV));
            }
         } catch (Exception varE8) {
         }
      });
      varLt.add(varLrf).width(96.0F).height(30.0F).padRight(10.0F);
      varLt.add("光强 lightOpacity:").left().padRight(6.0F);
      final TextField varLof = new TextField(root.getString("lightOpacity", ""));
      varLof.setMessageText("0~1，如0.6");
      varLof.changed(() -> {
         String varS = varLof.getText().trim();
         if (varS.isEmpty() || varS.endsWith(".")) return;
         try {
            float varV = Math.max(0.0F, Math.min(1.0F, Float.parseFloat(varS)));
            setFieldNum(root, "lightOpacity", Float.toString(varV));
         } catch (Exception varE9) {
         }
      });
      varLt.add(varLof).width(84.0F).height(30.0F).padRight(10.0F);
      String varLcTxt = root.getString("lightColor", "");
      varLt.add("灯光颜色 lightColor:").left().padRight(6.0F);
      final Table varLsw = new Table();
      setColorBg(varLsw, varLcTxt.isEmpty() ? "ffa665" : varLcTxt);
      varLt.add(varLsw).size(30.0F).padRight(6.0F);
      final TextField varLcf = new TextField(varLcTxt);
      varLcf.setMessageText("如 ffa665");
      varLcf.changed(() -> {
         String varS = varLcf.getText().trim();
         if (varS.isEmpty()) {
            root.remove("lightColor");
         } else if (varS.matches("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) {
            setField(root, "lightColor", varS);
         }
         setColorBg(varLsw, varS.isEmpty() ? "ffa665" : varS);
         varLt.invalidateHierarchy();
      });
      varLt.add(varLcf).width(100.0F).height(30.0F).padRight(6.0F);
      B.button(varLt, "选色", "Pick", () -> pickColor(varH -> {
         setField(root, "lightColor", varH);
         varLcf.setText(varH);
         setColorBg(varLsw, varH);
         varLt.invalidateHierarchy();
      }, varLcTxt.isEmpty() ? "ffa665" : varLcTxt), 62.0F, 30.0F);
      varPv.add(varLt).center().colspan(3).padTop(4.0F);
      varPv.row();

      var0.row();

      return 1;
   }

   /** 引擎贴图文件名：第 1 个 <名>-engine.png，之后 <名>-engine2.png、-engine3.png …… */
   private static String engineTexName(String var0, int var1) {
      return var1 == 0 ? var0 + "-engine" : var0 + "-engine" + (var1 + 1);
   }

   // 11/16 引擎灯分贴图：引擎＝静态灯（engineSpritePath/ensureEngineSprite/hexEnginePixmap/inHexLamp 生成/定位灯贴图），
   // 尾焰＝动态 UnitEngine 圆。引擎灯由 RegionPart 独立绘制，不烘焙进主体。

   /** 重建页面但保留内存 root：加/删/换引擎贴图不重读磁盘，之前拖好还没保存的坐标不会丢。 */
   private static void reopenKeepEdits() {
      reopenKeepRoot = true;
      refreshAndReopen();
   }

   private static TextButtonStyle engArrowStyle() {
      Pixmap var0 = new Pixmap(16, 16);
      var0.fill(Color.rgba8888(0.0F, 0.0F, 0.0F, 0.45F));
      TextureRegionDrawable var1 = new TextureRegionDrawable(new TextureRegion(new Texture(var0)));
      TextButtonStyle var2 = new TextButtonStyle(Styles.flatt);
      var2.up = var1;
      var2.down = var1;
      var2.over = var1;
      var2.checked = null;
      var2.fontColor = Color.yellow;
      var2.downFontColor = Color.white;
      return var2;
   }

   private static TextButtonStyle engRectStyle() {
      Pixmap var0 = new Pixmap(24, 24);
      for (int var1 = 0; var1 < 24; var1++) {
         for (int var2 = 0; var2 < 24; var2++) {
            boolean var3 = var2 <= 1 || var2 >= 22 || var1 <= 1 || var1 >= 22;
            var0.setRaw(var2, var1, var3 ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
         }
      }
      TextureRegionDrawable var4 = new TextureRegionDrawable(new TextureRegion(new Texture(var0)));
      TextButtonStyle var5 = new TextButtonStyle(Styles.flatt);
      var5.up = var4;
      var5.down = var4;
      var5.over = var4;
      var5.checked = null;
      var5.fontColor = Color.yellow;
      return var5;
   }

   /** 尾焰＝engines[REC_OUTER]（外圈那条）；REC_INNER 是由它派生的内芯，不是独立可编辑对象。
    *  只有引擎灯一条（count<=1）时返回 -1。 */
   public static int tailEngineIndex(int count) {
      return count <= 1 ? -1 : REC_OUTER;
   }

   /** 当前画布选中对象：engines[] 中的那条圆点记录（尾焰 = 最后一条）。 */
   static JsonValue selRec() {
      if (engSel == -2) {
         int var0 = tailEngineIndex(engineCount());
         return var0 < 0 ? null : engineAt(var0);
      }
      return engineAt(engSel);
   }

   /** 选中对象对应的灯贴图（只用于高亮判断，手柄位置一律按数据算）。 */
   static Image selImg() {
      if (engSel == -2) {
         int var0 = tailEngineIndex(engineCount());
         return var0 >= 0 && var0 < engImgs.size() ? engImgs.get(var0) : null;
      }
      return engSel >= 0 && engSel < engImgs.size() ? engImgs.get(engSel) : null;
   }

   /** 控件改完状态后，把选中那条（尾焰＝最后一条）的四个数值原地写回同一行的输入框。 */
   private static void syncSelFields() {
      int var0 = engSel == -2 ? tailEngineIndex(engineCount()) : engSel;
      syncEngineFields(var0, var0 < 0 ? null : engineAt(var0));
   }

   /** 引擎灯的放缩（纯函数，便于断言）：存放在引擎灯记录的工具字段 "scale"，默认 1。
    *  它只控制灯（RegionPart.xScl/yScl），与 UnitEngine.radius（恒 0，不产生动态焰）完全分离。 */
   public static float lampScale(JsonValue varLamp) {
      return varLamp == null ? 1.0F : varLamp.getFloat("scale", 1.0F);
   }

   /** 打开单位页时把灯的放缩从 parts[0].xScl 同步回 engines[0].scale（编辑器以 engines 为编辑模型）。
    *  已有 scale 则不覆盖；没有 parts 时默认 1。 */
   private static void seedLampScaleFromParts(JsonValue varRoot) {
      JsonValue varEng = varRoot.get("engines");
      JsonValue varLamp = varEng == null ? null : varEng.child;
      if (varLamp == null || varLamp.get("scale") != null) {
         return;
      }
      float varS = 1.0F;
      JsonValue varParts = varRoot.get("parts");
      if (varParts != null && varParts.isArray() && varParts.child != null) {
         varS = varParts.child.getFloat("xScl", 1.0F);
      }
      varLamp.addChild("scale", new JsonValue((double)varS));
   }

   /** 落盘前把工具内部字段 scale 从 engines[0] 移除（放缩已写进 RegionPart.xScl/yScl，
    *  避免 UnitEngine 对象出现未知字段告警）。 */
   private static void stripLampScaleField(JsonValue varRoot) {
      JsonValue varEng = varRoot.get("engines");
      JsonValue varLamp = varEng == null ? null : varEng.child;
      if (varLamp != null) {
         varLamp.remove("scale");
         // "透明"也已经烘进灯贴图（alpha），同理移除，避免 UnitEngine 未知字段告警
         varLamp.remove("alpha");
      }
   }

   /** 保存 engines[] 时该写的 engineSize（纯函数，便于纯代码断言）：
    *  原版 UnitType.init（第 788–790 行）只要 engineSize>0 就会再补一条隐式引擎
    *  new UnitEngine(0, -engineOffset, engineSize, -90)，它**不出现在编辑器里、也改不动** ——
    *  编辑器里移动/缩放/旋转"尾焰"时游戏里那团火留在原地不动，就是「尾焰和引擎分不开」的根因。
    *  所以有 engines[] 时必须写 0 把它关掉；没有 engines[] 时才保留原值（那条隐式引擎就是尾焰本身）。 */
   public static float engSavedEngineSize(int var0, float var1) {
      return var0 > 0 ? 0.0F : var1;
   }

   /** 新引擎的默认半径：engineSize 被置 0（隐式引擎已关）后回到原版默认 2.5，不再退化成 0.5。 */
   private static float engDefaultRadius(JsonValue var0) {
      float var1 = var0.getFloat("engineSize", 2.5F);
      return var1 > 0.5F ? var1 : 2.5F;
   }

   /** 旧内容迁移（纯函数，便于纯代码断言）：
    *  11/20 规则——尾焰只属于飞行/陆空单位：这两类＝【外圈 + 内芯】两条同心实心圆记录（原版亮芯固定
    *  沿轴向偏移 外圈/4，必须拆两条才同心）；其余单位（地面/爬行/蜘蛛/坦克/海军）只留引擎灯，尾焰整删。
    *   ① 缺 engines[] ⇒ 造「引擎灯」（飞行/陆空再加一条外圈），内芯由外圈派生；
    *   ② 旧 trailSprite（"尾焰=带贴图对象"，原版不认）⇒ 覆盖到外圈记录（非飞行单位直接丢弃）；
    *   ③ normalizeEngineAndTrail 负责规整条数与派生。 */
   public static void migrateLegacyEngines(JsonValue var0) {
      JsonValue var1 = var0.get("engines");
      if (var1 == null || !var1.isArray() || var1.child == null) {
         var1 = new JsonValue(ValueType.array);
         var1.addChild(defaultEngineRec(var0));   // 引擎灯
         if (showsTailFlame(var0)) {
            var1.addChild(defaultEngineRec(var0));   // 尾焰外圈（只给飞行/陆空单位）
         }
         var0.remove("engines");
         var0.addChild("engines", var1);
      }
      // 先规整（飞行/陆空＝三条，其余＝一条灯），旧 trailSprite 才有地方落。
      normalizeEngineAndTrail(var1, var0);
      JsonValue var3 = var0.get("trailSprite");
      if (var3 != null && var3.isObject()) {
         JsonValue var4 = var1.get(REC_OUTER);
         if (var4 != null && showsTailFlame(var0)) {
            setEngineNum(var4, "x", var3.getFloat("x", 0.0F));
            setEngineNum(var4, "y", var3.getFloat("y", 0.0F));
            setEngineNum(var4, "radius", Math.max(0.5F, var3.getFloat("radius", 2.5F)));
            setEngineNum(var4, "rotation", var3.getFloat("rotation", 0.0F));
            normalizeEngineAndTrail(var1, var0);   // 内芯按新的外圈重新派生
         }
         var0.remove("trailSprite");
      }
      // 引擎灯只是静态灯（不画动态火焰），把首条 radius 归零；外圈/内芯保留 radius 画圆。
      zeroLampFlame(var0);
      // engines[] 已完整接管引擎数据，立刻关闭原版"隐式引擎"，
      // 不再留到保存时才置 0（旧逻辑在"已迁移未保存"窗口里 engineSize>0，init 会追加隐式引擎）。
      takeOverEngineSize(var0);
   }

   /** engines[] 记录下标：0=引擎灯（radius 恒 0，静态贴图）、1=尾焰外圈、2=尾焰内芯（由外圈派生）。 */
   public static final int REC_LAMP = 0, REC_OUTER = 1, REC_INNER = 2;

   /** 落盘时 type 级 engineColorInner 必须写全透明：原版 UnitEngine.draw 的亮芯永远沿轴向偏移 外圈/4
    *  （javap 核实：Angles.trnsx/trnsy(rot, outer/4) 后相减），不透明就会在同心圆旁边多出一颗偏心亮芯 = 破圆。
    *  内芯颜色改由 engines[2].color 承载，画成与外圈同心的第二颗实心圆。 */
   public static final String HIDDEN_INNER_CORE = "00000000";

   /** 内芯颜色（纯函数）：取根上 engineColorInner，空/全透明/非法一律回退白色（原版默认）。 */
   public static String innerFlameColorHex(JsonValue varRoot) {
      String var0 = varRoot == null ? "" : varRoot.getString("engineColorInner", "").trim();
      if (var0.startsWith("#")) {
         var0 = var0.substring(1);
      }
      if (var0.length() != 6 && var0.length() != 8) {
         return "ffffff";
      }
      try {
         if (var0.length() == 8) {
            if (Integer.parseInt(var0.substring(6, 8), 16) == 0) {
               return "ffffff";
            }
            var0 = var0.substring(0, 6);
         }
         Integer.parseInt(var0, 16);
      } catch (Throwable var1) {
         return "ffffff";
      }
      return var0;
   }

   /** 内芯记录（派生，纯函数）：圆心/旋转镜像外圈，半径＝外圈/2（原版亮芯本来就是外圈一半）。 */
   public static JsonValue innerRecOf(JsonValue var0, String var1) {
      JsonValue var2 = new JsonValue(ValueType.object);
      var2.addChild("x", new JsonValue((double)var0.getFloat("x", 0.0F)));
      var2.addChild("y", new JsonValue((double)var0.getFloat("y", 0.0F)));
      var2.addChild("radius", new JsonValue((double)Math.max(0.1F, var0.getFloat("radius", 2.5F) / 2.0F)));
      var2.addChild("rotation", new JsonValue((double)var0.getFloat("rotation", 0.0F)));
      var2.addChild("color", new JsonValue(var1 == null || var1.isEmpty() ? "ffffff" : var1));
      return var2;
   }

   /** 把内芯记录（engines[2]）就地同步成外圈的派生值：圆心/旋转镜像、半径=外圈/2；颜色保留。
    *  编辑过程中每帧调用（拖动/数值框改完都会刷画布），保证画面与保存后一致。 */
   static void syncInnerFromOuter(JsonValue varRoot) {
      JsonValue var0 = varRoot == null ? null : varRoot.get("engines");
      if (var0 == null || !var0.isArray()) {
         return;
      }
      JsonValue var1 = var0.get(REC_OUTER);
      JsonValue var2 = var0.get(REC_INNER);
      if (var1 == null || var2 == null) {
         return;
      }
      setEngineNum(var2, "x", var1.getFloat("x", 0.0F));
      setEngineNum(var2, "y", var1.getFloat("y", 0.0F));
      setEngineNum(var2, "rotation", var1.getFloat("rotation", 0.0F));
      setEngineNum(var2, "radius", Math.max(0.1F, var1.getFloat("radius", 2.5F) / 2.0F));
   }

   /** 一条默认引擎/尾焰记录：落在机尾后方（y=-engineOffset），半径取 engineSize（>0.5 否则回退 2.5）。 */
   private static JsonValue defaultEngineRec(JsonValue var0) {
      JsonValue varR = new JsonValue(ValueType.object);
      varR.addChild("x", new JsonValue(0.0));
      varR.addChild("y", new JsonValue((double)(-Math.max(2.5F, var0.getFloat("engineOffset", 5.0F)))));
      varR.addChild("radius", new JsonValue((double)engDefaultRadius(var0)));
      varR.addChild("rotation", new JsonValue(0.0));
      return varR;
   }

   /** 把 engines[] 规整为【引擎灯(+尾焰外圈+尾焰内芯)】（纯函数，便于断言）：
    *  - 飞行/陆空单位：三条＝灯 / 外圈 / 内芯（4 条及以上反复删下标 1，保留首条与末两条，内芯按外圈重派生）；
    *  - 其它单位：只留首条引擎灯，尾焰记录整删（该单位本来就不该有尾焰）；
    *  - 2 条：首条=灯、末条=外圈，补一条派生内芯；1 条：补默认外圈再补内芯。
    *  内芯与外圈同心、半径恒为外圈一半 —— 原版亮芯本来就是外圈/2，只是被沿轴向偏移了 外圈/4。
    *  arc JsonValue.remove(int) 维护 child 链表与 size，故首/末条引用始终稳定。 */
   public static void normalizeEngineAndTrail(JsonValue var0, JsonValue varRoot) {
      if (var0 == null || !var0.isArray()) {
         return;
      }
      boolean var6 = showsTailFlame(varRoot);
      while (var0.get(var6 ? 3 : 1) != null) {
         var0.remove(1);
      }
      if (var0.get(1) == null) {
         if (!var6) {
            return;   // 非飞行/陆空单位：没有尾焰，只有那条引擎灯
         }
         var0.addChild(defaultEngineRec(varRoot));
      }
      JsonValue var2 = var0.get(1);
      String var3 = innerFlameColorHex(varRoot);
      JsonValue var4 = var0.get(2);
      if (var4 != null) {
         String var5 = var4.getString("color", "");
         if (var5 != null && !var5.isEmpty()) {
            var3 = var5;
         }
         var0.remove(2);
      }
      var0.addChild(innerRecOf(var2, var3));
   }

   /** 引擎灯只是一个静态灯（不画动态火焰），尾焰才是圆形动态光特效：把首条引擎的 radius 归零（纯函数）。
    *  UnitEngine.draw 在 radius=0 时 rad=0、不画任何圆；灯由 RegionPart 静态绘制。末条尾焰不受影响。 */
   public static void zeroLampFlame(JsonValue varRoot) {
      JsonValue varArr = varRoot == null ? null : varRoot.get("engines");
      JsonValue varLamp = varArr == null ? null : varArr.child;
      if (varLamp != null) {
         varLamp.remove("radius");
         varLamp.addChild("radius", new JsonValue(0.0));
      }
   }

   /** engines[] 已接管全部引擎数据时强制关闭原版"隐式引擎"（纯函数，便于断言）：
    *  原版 UnitType.init（788–790）只要 engineSize>0 就追加一条改不动的 (0,-engineOffset,engineSize,-90)，
    *  故 engines[] 非空时 engineSize 必须恒为 0。不能删字段：删除后默认值 2.5 仍会触发追加。
    *  保存链 applyEngineEdit 复用同一规则，保证迁移/渲染/落盘三处一致、幂等。 */
   public static void takeOverEngineSize(JsonValue var0) {
      JsonValue varArr = var0.get("engines");
      int varN = 0;
      if (varArr != null && varArr.isArray()) {
         for (JsonValue varE = varArr.child; varE != null; varE = varE.next) {
            varN++;
         }
      }
      if (varN > 0) {
         float varOld = var0.getFloat("engineSize", 2.5F);
         var0.remove("engineSize");
         var0.addChild("engineSize", new JsonValue((double)engSavedEngineSize(varN, varOld)));
      }
   }

   /** engines[] 的条目数（无 engines 时为 0）。 */
   static int engineCount() {
      JsonValue var0 = root.get("engines");
      if (var0 == null || !var0.isArray()) {
         return 0;
      }
      int var1 = 0;
      for (JsonValue var2 = var0.child; var2 != null; var2 = var2.next) {
         var1++;
      }
      return var1;
   }

   private static JsonValue engineAt(int var0) {      JsonValue var1 = root.get("engines");
      if (var1 == null || !var1.isArray() || var0 < 0) {
         return null;
      }
      int var2 = 0;
      for (JsonValue var3 = var1.child; var3 != null; var3 = var3.next, var2++) {
         if (var2 == var0) {
            return var3;
         }
      }
      return null;
   }

   private static float round2(float var0) {
      return Math.round(var0 * 100.0F) / 100.0F;
   }

   /** 单击箭头走 1 单位：▲ y+1、▼ y-1、◀ x-1、▶ x+1（纯函数，便于断言“不反向”）。 */
   public static float[] engArrowStep(String var0, float var1, float var2) {
      if ("up".equals(var0)) return new float[]{var1, var2 + 1.0F};
      if ("down".equals(var0)) return new float[]{var1, var2 - 1.0F};
      if ("left".equals(var0)) return new float[]{var1 - 1.0F, var2};
      return new float[]{var1 + 1.0F, var2};
   }

   /** 箭头拖动增量：喷口跟手（屏幕 +y 向下 ⇒ 引擎本地 y 取负），不做朝向换算，因此不会出现方向相反。 */
   public static float[] engArrowDragDelta(String var0, float var1, float var2, float var3) {
      float var4 = enginePxPerUnit() * Math.max(0.01F, var3);
      // 画布 y 向上：往上拖（屏幕 y 增大）= 本地 +y（机体前方），所以这里是 + 号
      if ("up".equals(var0) || "down".equals(var0)) return new float[]{0.0F, var2 / var4};
      return new float[]{var1 / var4, 0.0F};
   }

   /** 行内微调按钮：直接改【本行自己的】engines[] 记录（不经 engSel）⇒ 引擎与尾焰各自独立，互不影响；
    *  改完刷新画布 + 回写本行的四个数值框（与画布手柄三处永远一致）。 */
   /** 箭头：拖动时喷口跟手（▲▼ 改 y、◀▶ 改 x），单击按箭头方向走 1 单位；不经过任何朝向换算 ⇒ 不会出现“相反”。 */
   private static InputListener engArrowDrag(final String var0) {
      return new InputListener() {
         float lx;
         float ly;
         boolean moved;

         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode button) {
            if (button != KeyCode.mouseLeft) {
               return false;
            }
            lx = e.stageX;
            ly = e.stageY;
            moved = false;
            return true;
         }

         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            JsonValue var1 = selRec();
            if (var1 == null) {
               return;
            }
            float sdx = e.stageX - lx;
            float sdy = e.stageY - ly;
            lx = e.stageX;
            ly = e.stageY;
            float[] varD = engArrowDragDelta(var0, sdx, sdy, lyrDisp * engFit);
            if ("up".equals(var0) || "down".equals(var0)) {
               setEngineNum(var1, "y", round2(var1.getFloat("y", 0.0F) + varD[1]));
            } else {
               setEngineNum(var1, "x", round2(var1.getFloat("x", 0.0F) + varD[0]));
            }
            moved = true;
            refreshEnginePreview();
            syncSelFields();
         }

         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode button) {
            JsonValue var1 = selRec();
            if (var1 == null) {
               return;
            }
            if (!moved) {
               if ("up".equals(var0)) {
                  setEngineNum(var1, "y", round2(var1.getFloat("y", 0.0F) + 1.0F));
               } else if ("down".equals(var0)) {
                  setEngineNum(var1, "y", round2(var1.getFloat("y", 0.0F) - 1.0F));
               } else if ("left".equals(var0)) {
                  setEngineNum(var1, "x", round2(var1.getFloat("x", 0.0F) - 1.0F));
               } else {
                  setEngineNum(var1, "x", round2(var1.getFloat("x", 0.0F) + 1.0F));
               }
               refreshEnginePreview();
            }
            syncSelFields();
         }
      };
   }

   /** 选中记录的④字段名：首条引擎灯＝scale（放缩，写 RegionPart.xScl/yScl）；尾焰（外圈/内芯）＝radius。
    *  11/16：灯只是灯贴图，④手柄若仍写 radius 就会把"真正引擎"的火焰圆拖到灯上。
    *  11/20 修正：原来按"next==null 即末条"判，三条记录后尾焰外圈后面还有内芯，
    *  被误判成灯 ⇒ ④手柄一直往尾焰记录写 scale、radius 不动 = 「尾焰无法被放缩响应」。改成按首条引用判。 */
   private static String fourthField(JsonValue varRec) {
      JsonValue varLamp = root == null ? null : root.get("engines");
      varLamp = varLamp == null || !varLamp.isArray() ? null : varLamp.child;
      return varRec != null && varRec != varLamp ? "radius" : "scale";
   }

   /** 矩形手柄：0=右上手柄改④（灯＝放缩 / 尾焰＝半径），1=右下手柄改旋转；同样跟手、移出按钮不断触。
    *  黄色矩形手柄只监测鼠标 Y 向量，且正向：向上拖(dy>0)=数值变大、向下拖=变小，X 向量完全不参与。 */
   private static InputListener engScaleDrag(final int var0) {
      return new InputListener() {
         float ly;
         float base;
         boolean moved;

         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode button) {
            if (button != KeyCode.mouseLeft) {
               return false;
            }
            JsonValue var1 = selRec();
            if (var1 == null) {
               return false;
            }
            ly = e.stageY;
            base = var0 == 0 ? ("scale".equals(fourthField(var1)) ? lampScale(var1) : var1.getFloat("radius", 2.5F)) : var1.getFloat("rotation", 0.0F);
            moved = false;
            return true;
         }

         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            JsonValue var1 = selRec();
            if (var1 == null) {
               return;
            }
            float var2 = enginePxPerUnit() * Math.max(0.01F, lyrDisp * engFit);
            if (var0 == 0) {
               // 画布无限：④手柄不再有 40 上限，只留 >0 技术下限；灯写放缩、尾焰写半径（灯 radius 恒 0，不画真正的引擎圆）
               // 原来的 base + (e.stageX - lx) / var2 只监测鼠标 X 向量（左右拖动才变值），此处整段删除，
               // 改为只监测 Y 向量、正向累加（stageY 向上为正，dy>0 = 变大）。
               setEngineNum(var1, fourthField(var1), round2(Math.max(0.1F, base + (e.stageY - ly) / var2)));
            } else {
               setEngineNum(var1, "rotation", round2(base - (e.stageY - ly) / var2));
            }
            moved = true;
            refreshEnginePreview();
            syncSelFields();
         }

         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode button) {
            JsonValue var1 = selRec();
            if (var1 != null) {
               syncSelFields();
            }
         }
      };
   }

   /** 右下角 1/4 圆弧线手柄（照多贴图编辑的 makeRotHandle，弧带移到喷口右下角，形状≈y=x² 的下半段）：
    *  只在弧带本体接收拖拽，透明区穿透；拖动按绕喷口中心的角度差改 rotation。 */
   private static arc.scene.Element makeEngineArcHandle() {
      if (engArcTex == null) {
         Pixmap var0 = new Pixmap(180, 180);
         for (int var1 = 0; var1 < 180; var1++) {
            for (int var2 = 0; var2 < 180; var2++) {
               float var3 = var2 - 90.0F;
               float var4 = 89.0F - var1;
               float var5 = (float)Math.sqrt(var3 * var3 + var4 * var4);
               float var6 = (float)Math.toDegrees(Math.atan2(var4, var3));
               boolean var7 = var5 >= 74.0F && var5 <= 77.0F && var6 >= 12.0F && var6 <= 78.0F;
               var0.setRaw(var2, var1, var7 ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
            }
         }
         engArcTex = new TextureRegion(new Texture(var0));
      }
      final Image var8 = new Image(engArcTex) {
         @Override
         public arc.scene.Element hit(float px, float py, boolean visible) {
            if (!visible) return null;
            float dx = px - 90.0F;
            float dy = py - 90.0F;
            float r = (float)Math.sqrt(dx * dx + dy * dy);
            float ang = (float)Math.toDegrees(Math.atan2(dy, dx));
            return (r >= 68.0F && r <= 84.0F && ang >= 12.0F && ang <= 78.0F) ? this : null;
         }
      };
      var8.setSize(180.0F, 180.0F);
      var8.addListener(new InputListener() {
         float baseRot;
         float baseAng;
         boolean drag;

         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode button) {
            JsonValue var1 = selRec();
            if (button != KeyCode.mouseLeft || var1 == null) {
               return false;
            }
            drag = true;
            baseRot = var1.getFloat("rotation", 0.0F);
            Vec2 var2 = engGrp.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
            baseAng = -(float)Math.toDegrees(Math.atan2(var2.y - (var8.y + 90.0F), var2.x - (var8.x + 90.0F)));
            return true;
         }

         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            JsonValue var1 = selRec();
            if (!drag || var1 == null) {
               return;
            }
            Vec2 var2 = engGrp.stageToLocalCoordinates(new Vec2(e.stageX, e.stageY));
            float var3 = -(float)Math.toDegrees(Math.atan2(var2.y - (var8.y + 90.0F), var2.x - (var8.x + 90.0F)));
            float var4 = baseRot - (var3 - baseAng);
            var4 = ((var4 % 360.0F) + 360.0F) % 360.0F;
            setEngineNum(var1, "rotation", round2(var4));
            refreshEnginePreview();
            syncSelFields();
         }

         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode button) {
            drag = false;
            JsonValue var1 = selRec();
            if (var1 != null) {
               syncSelFields();
            }
         }
      });
      return var8;
   }

   /** 一行引擎/尾焰：缩略图 + x/y/放缩/旋转 + 原版贴图/导入/编辑/选中/删除。
    *  isLamp=true（引擎）：ensureEngineSprite 后挂灯缩略图；isLamp=false（尾焰）：无静态图，留空保持列对齐。
    *  列宽固定：ENG_ICON_W / ENG_NAME_W / ENG_NUM_W×4 / 5 个按钮。 */
   private static void engineRow(Table var0, JsonValue var1, int var2, String varLabel, boolean isLamp) {
      String var4 = engineTexName(contentName(), var2);
      if (isLamp) {
         ensureEngineSprite(var2, lampAlpha(var1));
         addTexFreshSmooth(var0, var4, ENG_ICON_W);
      } else {
         var0.add().width(ENG_ICON_W).padRight(8.0F);   // 尾焰无静态图，空缩略图位
      }
      var0.add(varLabel).left().width(ENG_NAME_W);
      EngNumF varX = addEngineNum(var0, var1, "x");
      EngNumF varY = addEngineNum(var0, var1, "y");
      // 引擎灯第④框＝放缩（写工具字段 scale，控制灯）；尾焰第④框仍是 radius（动态圆半径）。
      EngNumF varR = addEngineNum(var0, var1, isLamp ? "scale" : "radius");
      EngNumF varRot = addEngineNum(var0, var1, "rotation");
      // 第⑤列"透明"只属于引擎灯（外圈不透明度滑条）；尾焰行补同宽空格保持"操作"列对齐。
      if (isLamp) {
         addLampAlphaSlider(var0, var1);
      } else {
         var0.add().width(ENG_ALPHA_W).height(ENG_BTN_H).padRight(3.0F);
      }
      while (engRowNums.size() <= var2) {
         engRowNums.add(null);
      }
      engRowNums.set(var2, new EngNumF[]{varX, varY, varR, varRot});
      B.compactButton(var0, "原版贴图", () -> importEngineVanilla(var2), 74.0F, ENG_BTN_H).padRight(-ENG_BTN_OVERLAP);
      B.compactButton(var0, "导入", () -> importEngineFile(var2), 54.0F, ENG_BTN_H).padRight(-ENG_BTN_OVERLAP);
      B.compactButton(var0, "编辑", () -> PaintUI.editSprite(var4, null, mod, ContentPreviewUI::reopenKeepEdits), 54.0F, ENG_BTN_H).padRight(-ENG_BTN_OVERLAP);
      B.compactButton(var0, "选中", () -> {
         engSel = var2;
         refreshEnginePreview();
      }, 54.0F, ENG_BTN_H).padRight(-ENG_BTN_OVERLAP);
      B.compactButton(var0, "删除", () -> deleteEngine(var2), 54.0F, ENG_BTN_H);
      var0.row();
   }

   /** 删除一条引擎：数组去掉该项，并把后面的贴图整体前移，保证剩余喷口贴图不串位。 */
   private static void deleteEngine(int var0) {
      try {
         JsonValue var1 = root.get("engines");
         if (var1 == null || !var1.isArray()) {
            return;
         }
         JsonValue var2 = new JsonValue(ValueType.array);
         int var3 = 0, var4 = 0;
         for (JsonValue var5 = var1.child; var5 != null; var5 = var5.next, var3++) {
            if (var3 == var0) {
               var4++;
               continue;
            }
            if (var0 == REC_OUTER && var3 == REC_INNER) {
               var4++;   // 删尾焰＝外圈+内芯一起删（内芯是外圈的派生记录，不能留孤儿）
               continue;
            }
            JsonValue var6 = new JsonValue(ValueType.object);
            var6.addChild("x", new JsonValue((double)var5.getFloat("x", 0.0F)));
            var6.addChild("y", new JsonValue((double)var5.getFloat("y", 0.0F)));
            var6.addChild("radius", new JsonValue((double)var5.getFloat("radius", 2.5F)));
            var6.addChild("rotation", new JsonValue((double)var5.getFloat("rotation", 0.0F)));
            // 颜色（内芯色）与灯放缩是工具字段，重建记录时必须原样带走，否则删一条引擎就把它们清零
            if (var5.get("color") != null) {
               var6.addChild("color", new JsonValue(var5.getString("color", "")));
            }
            if (var5.get("scale") != null) {
               var6.addChild("scale", new JsonValue((double)var5.getFloat("scale", 1.0F)));
            }
            if (var5.get("alpha") != null) {
               var6.addChild("alpha", new JsonValue((double)var5.getFloat("alpha", LAMP_OUTER_ALPHA)));
            }
            var2.addChild(var6);
         }
         root.remove("engines");
         root.addChild("engines", var2);
         Path var7 = ModManager.projectRoot(mod).resolve("sprites").resolve(spriteSubDir());
         Files.createDirectories(var7);
         int var8 = var3 - var4 - 1;
         for (int var9 = var0; var9 < var8; var9++) {
            Path var10 = var7.resolve(engineTexName(contentName(), var9 + 1) + ".png");
            if (Files.isRegularFile(var10)) {
               Files.move(var10, var7.resolve(engineTexName(contentName(), var9) + ".png"), StandardCopyOption.REPLACE_EXISTING);
            } else {
               Files.deleteIfExists(var7.resolve(engineTexName(contentName(), var9) + ".png"));
            }
         }
         Files.deleteIfExists(var7.resolve(engineTexName(contentName(), Math.max(0, var8)) + ".png"));
         reopenKeepEdits();
      } catch (Throwable var11) {
         Vars.ui.showInfoToast("删除失败: " + var11, 3.0F);
      }
   }


   // 11/15 夜·第二轮（用户「拖尾删除」）：原版 Trail 拖尾（trailLength / trailColor）的整行 UI 已删除，
   // 连带的 trailLengthRow / trailColorChip / trailColor 三个私有函数一并移除；
   // json 里既有的 trailLength / trailColor 仍由 applyEngineEdit 原样回写，不清用户已有数据。

   private static EngNumF addEngineNum(Table var0, JsonValue var1, String var2) {
      final boolean[] var3 = new boolean[]{false};
      float var4 = var1.getFloat(var2, 0.0F);
      String var5 = numText(var4);
      TextField var6 = new TextField(var5);
      var6.changed(() -> {
         if (var3[0]) return;
         String var7 = var6.getText().trim();
         if (var7.isEmpty() || var7.endsWith(".") || var7.equals("-")) return;
         try {
            setEngineNum(var1, var2, Float.parseFloat(var7));
            refreshEnginePreview();
         } catch (Exception var8) {
         }
      });
      var0.add(var6).width(ENG_NUM_W).height(ENG_BTN_H).padRight(3.0F);
      EngNumF var9 = new EngNumF();
      var9.f = var6;
      var9.g = var3;
      return var9;
   }

   /** 引擎灯行的"透明"（第⑤列）：外圈不透明度 0~1，用画图那边同款的 arc Slider 拖动调节（照 PaintUI
    *  调色滑条：Slider(0,255,1,false) + changed 回调）。拖动时数值原地显示，并即时重画灯贴图 + 换画布纹理。 */
   private static void addLampAlphaSlider(Table var0, JsonValue varLamp) {
      Table varBox = new Table();
      float varInit = lampAlpha(varLamp);
      final Slider varS = new Slider(0.0F, 1.0F, 0.01F, false);
      varS.setValue(varInit);
      final Label varL = new Label(String.format("%.2f", varInit));
      final float[] varLast = new float[]{varInit};
      varS.changed(() -> {
         float varV = Math.round(varS.getValue() * 100.0F) / 100.0F;
         varL.setText(String.format("%.2f", varV));
         if (Math.abs(varV - varLast[0]) < 0.005F) {
            return;   // 拖动跨过同一步长不重复写盘
         }
         varLast[0] = varV;
         setEngineNum(varLamp, "alpha", varV);
         refreshLampTexture(varV);
      });
      varBox.add(varS).width(84.0F).height(ENG_BTN_H).padRight(6.0F);
      varBox.add(varL).width(30.0F).left();
      var0.add(varBox).width(ENG_ALPHA_W).height(ENG_BTN_H).padRight(3.0F);
   }

   /** 按给定外圈 alpha 重画灯贴图，并把画布上那张 Image 的纹理就地换成新图（旧纹理释放）。 */
   private static void refreshLampTexture(float varAlpha) {
      try {
         Path varP = ensureEngineSprite(0, varAlpha);
         if (varP == null || engImgs.isEmpty() || engImgs.get(0) == null) {
            return;
         }
         Image varIm = engImgs.get(0);
         Pixmap varPm = new Pixmap(new Fi(varP.toFile()));
         Texture varT = new Texture(varPm);
         varT.setFilter(Texture.TextureFilter.linear);
         TextureRegion varOld = varIm.getRegion();
         varIm.setDrawable(new TextureRegion(varT));
         if (varOld != null && varOld.texture != null && varOld.texture != varT) {
            varOld.texture.dispose();
         }
      } catch (Throwable varE) {
      }
   }

   private static String numText(float var0) {
      return Math.abs(var0 - Math.round(var0)) < 0.001F ? String.valueOf((int)Math.round(var0)) : String.format("%.2f", var0);
   }

   /** 把一条 engines[] 记录写回给定的一组输入框（引擎行 / 尾焰行共用）。 */
   private static void syncEngineNums(EngNumF[] var0, JsonValue var1) {
      if (var0 == null || var1 == null) {
         return;
      }
      String[] var2 = new String[]{"x", "y", fourthField(var1), "rotation"};   // ④＝灯 scale / 尾焰 radius
      for (int var3 = 0; var3 < var2.length && var3 < var0.length; var3++) {
         if (var0[var3] == null) {
            continue;
         }
         var0[var3].g[0] = true;
         var0[var3].f.setText(numText(var1.getFloat(var2[var3], 0.0F)));
         var0[var3].g[0] = false;
      }
   }

   /** 拖动后把新坐标写回同一行的输入框（原地回写，不重开页面 ⇒ 不会从磁盘重读把改动冲掉）。 */
   private static void syncEngineFields(int var0, JsonValue var1) {      if (var0 < 0 || var0 >= engRowNums.size() || engRowNums.get(var0) == null) {
         return;
      }
      syncEngineNums(engRowNums.get(var0), var1);
   }

   private static void setEngineNum(JsonValue var0, String var1, float var2) {
      var0.remove(var1);
      var0.addChild(var1, new JsonValue((double)var2));
   }

   /** 引擎本地坐标 → 画布点（世界单位→贴图像素 = 4，贴图像素→画布 = lyrDisp）。
    *  画布与武器画布同口径：arc 的 y 轴向上，所以本地 +y（机体前方）映射到画布 +y（屏幕上方）。
    *  —— 旧实现写成 160 - y*4 是把原版方向上下镜像了，"旋转/放缩看不出效果"的观感一半来自这里。 */
   public static float[] engineCanvasPoint(float var0, float var1, float var2) {
      return new float[]{160.0F + var0 * enginePxPerUnit() * var2, 160.0F + var1 * enginePxPerUnit() * var2};
   }

   /** 原版贴图 1 世界单位 = 4 像素（region.scale = 0.25，AmmoEditorUI 的 pvTex/pvPos 实证）。 */
   public static float enginePxPerUnit() {
      return 4.0F;
   }

   /** 引擎火焰/尾焰圆点的画布半径（像素）：真 radius × 4px/单位 × 画布系数（= 原版放缩）。 */
   public static float engineFlamePxRadius(float var0, float var1) {
      return Math.max(0.1F, var0) * enginePxPerUnit() * Math.max(0.1F, var1);
   }

   /** 引擎火焰外圈颜色：工程里的 engineColor（留空/全透明 = 原版队伍色，预览按队伍色 Pal.accent 占位）。 */
   static Color engineFlameColor() {
      String var0 = root == null ? "" : root.getString("engineColor", "").trim();
      if (var0.length() >= 6) {
         try {
            return Color.valueOf(var0.substring(0, 6));
         } catch (Throwable var1) {
         }
      }
      return Color.valueOf("ffd37f");   // 队伍默认色（Pal.accent），不是橙
   }

   /** 引擎亮芯颜色：engineColorInner（原版默认白）。 */
   static Color engineFlameInnerColor() {
      String var0 = root == null ? "" : root.getString("engineColorInner", "").trim();
      if (var0.length() >= 6) {
         try {
            return Color.valueOf(var0.substring(0, 6));
         } catch (Throwable var1) {
         }
      }
      return Color.white;
   }

   /** 画布图层：复刻原版引擎火焰的实心圆（UnitEngine.draw）。
    *  外圈半径 = (radius + absin(time,2,radius/4)) × 画布系数（= 真实放缩）。
    *  11/20 同心：原版把亮芯沿轴向偏移 外圈/4，故尾焰拆成两条记录（外圈 + 内芯＝外圈/2 且圆心相同），
    *  每条记录只画一颗实心圆、颜色取记录自己的 color ⇒ 画布与游戏里都是同心双色圆。 */
   static class EngFlameLayer extends arc.scene.Element {
      float phase;

      EngFlameLayer() {
         this.touchable = Touchable.disabled;
      }

      @Override
      public void act(float var0) {
         super.act(var0);
         this.phase += 1.0F;   // 一帧 +1，与运行时 Time.time（按帧计时）同节奏
      }

      @Override
      public void draw() {
         JsonValue var0 = root == null ? null : root.get("engines");
         if (var0 == null || !var0.isArray()) {
            return;
         }
         float var1 = Math.max(0.1F, lyrDisp) * enginePxPerUnit();
         boolean varLandAir = showsTailFlame(root);
         int varIdx = 0;
         for (JsonValue var4 = var0.child; var4 != null; var4 = var4.next, varIdx++) {
            if (!varLandAir && varIdx > 0) {
               break;   // 非飞行/陆空单位（地面/海军）：尾焰不做画布预览
            }
            float var5 = var4.getFloat("radius", 2.5F);
            if (var5 <= 0.0F) {
               continue;   // radius=0 时无可见圆（同 UnitEngine.draw）；引擎灯就是这条
            }
            float var6 = (var5 + Mathf.absin(this.phase, 2.0F, var5 / 4.0F)) * var1;
            float var7 = 160.0F + var4.getFloat("x", 0.0F) * var1;
            float var8 = 160.0F + var4.getFloat("y", 0.0F) * var1;
            Draw.color(recFlameColor(var4, varIdx));
            Fill.circle(var7, var8, var6);   // 一条记录＝一颗实心圆，与原版 UnitEngine 画的完全一致
         }
         Draw.reset();
      }
   }

   /** 记录自身的火焰色：优先记录里的 color（内芯色就存在这条记录上）；没有则外圈用 engineColor/队伍占位、内芯白。 */
   static Color recFlameColor(JsonValue var0, int var1) {
      String var2 = var0 == null ? "" : var0.getString("color", "").trim();
      if (var2.length() >= 6) {
         try {
            return Color.valueOf(var2.substring(0, 6));
         } catch (Throwable var3) {
         }
      }
      return var1 == REC_INNER ? Color.white : engineFlameColor();
   }

   /** 画布刷新：每个喷口圆点按 x/y 摆放（尾焰就是其中最后一条），半径按真实 radius 缩放。 */
   static void refreshEnginePreview() {
      if (engGrp == null) {
         return;
      }
      // 内芯是外圈的派生记录：编辑过程中（还没点保存）也让它跟着外圈走，
      // 画布看到的两色圆比例才与保存后、游戏里一致。
      syncInnerFromOuter(root);
      float var0 = Math.max(0.01F, lyrDisp);
      JsonValue var1 = root.get("engines");
      int var2 = 0;
      if (var1 != null && var1.isArray()) {
         for (JsonValue var3 = var1.child; var3 != null && var2 < engImgs.size(); var3 = var3.next, var2++) {
            Image var4 = engImgs.get(var2);
            int[] var5 = engTexSize.get(var2);
            if (var4 == null) {
               continue;
            }
            float var6 = lampScale(var3);   // 灯按放缩值缩放；尾焰无 Image（continue）
            float var7 = var5[0] * var0 * var6;
            float var8 = var5[1] * var0 * var6;
            float[] var9 = engineCanvasPoint(var3.getFloat("x", 0.0F), var3.getFloat("y", 0.0F), var0);
            float var10 = var9[1];
            var4.setSize(var7, var8);
            var4.setOrigin(var7 / 2.0F, var8 / 2.0F);
            var4.setRotation(var3.getFloat("rotation", 0.0F));
            var4.setPosition(var9[0] - var7 / 2.0F, var10 - var8 / 2.0F);
            var4.setColor(engSel == var2 ? Color.valueOf("ffd37f") : Color.white);
         }
      }
      // 控件（四向箭头 / 矩形=半径 / 1/4 圆弧=旋转）一律按 engines[] 的 x/y/radius 摆位，
      // 固定按钮组锚定画布中心 —— 这样按钮位置稳定、不随动效移动。
      JsonValue varSelRec = selRec();
      boolean varShow = varSelRec != null;
      if (engArrowBtns != null) {
         for (TextButton varB : engArrowBtns) {
            if (varB != null) varB.visible = varShow;
         }
      }
      if (engScaleBtns != null) {
         for (arc.scene.Element varB : engScaleBtns) {
            if (varB != null) varB.visible = varShow;
         }
      }
      // 固定按钮组（照武器编辑器：手柄锚定画布中心 (160,160)，不随选中喷口的贴图/动效移动）。
      // 画布无界、不做任何自动缩放（用户明确：越界"看不见"的风险不需要处理）。
      if (varShow) {
         if (engArrowBtns != null) {
            // 四向箭头 46×46：固定环半径 48（上/下/左/右，相对中心 160）
            engArrowBtns[0].setPosition(137.0F, 185.0F);   // 上
            engArrowBtns[1].setPosition(137.0F, 89.0F);    // 下
            engArrowBtns[2].setPosition(89.0F, 137.0F);    // 左
            engArrowBtns[3].setPosition(185.0F, 137.0F);   // 右
         }
         if (engScaleBtns != null) {
            // 半径矩形 26×26 固定在中心下方；180×180 旋转弧圆心固定 (160,160)
            engScaleBtns[0].setPosition(147.0F, 242.0F);
            engScaleBtns[1].setPosition(70.0F, 70.0F);
         }
      }
      // 无界：engFit 恒 1，删除视口自动缩放（拖动/数值均无上下限，越界不处理）。
      engFit = 1.0F;
      engGrp.setOrigin(160.0F, 160.0F);
      engGrp.setScale(1.0F);
   }

   private static void importEngineVanilla(int var0) {
      TextureDictUI.show(mod, "", var1 -> {
         if (var1 == null || var1.trim().isEmpty()) {
            // 空贴图：引擎贴图写成全透明，什么都不显示
            if (PaintUI.writeEmptySprite(mod, spriteSubDir(), engineTexName(contentName(), var0))) {
               Vars.ui.showInfoToast("已设为空贴图：引擎贴图已清空（不显示）", 2.0F);
               reopenKeepEdits();
            } else {
               Vars.ui.showInfoToast("空贴图写入失败", 2.5F);
            }
            return;
         }
         try {
            Pixmap var2 = PaintUI.vanillaPixmap(var1);
            if (var2 == null) {
               Vars.ui.showInfoToast("原版无此贴图: " + var1, 2.5F);
               return;
            }
            Path var3 = ModManager.projectRoot(mod).resolve("sprites").resolve(spriteSubDir());
            Files.createDirectories(var3);
            PixmapIO.writePng(new Fi(var3.resolve(engineTexName(contentName(), var0) + ".png").toString()), var2);
            Vars.ui.showInfoToast("已导入原版贴图 " + var1, 2.0F);
            reopenKeepEdits();
         } catch (Throwable var4) {
            Vars.ui.showInfoToast("导入失败: " + var4, 3.0F);
         }
      });
   }

   private static void importEngineFile(int var0) {
      FilePick.pickFile("导入引擎贴图", new String[]{"*.png", "*.jpg", "*.jpeg"}, "图片 (png/jpg)", var1 -> importEnginePath(var0, var1));
   }

   private static void importEnginePath(int var0, String var1) {
      try {
         if (var1 == null || var1.trim().isEmpty()) {
            return;
         }
         File var2 = new File(var1);
         if (!var2.isFile()) {
            Vars.ui.showInfoToast("未选择文件", 2.0F);
            return;
         }
         Path var3 = ModManager.projectRoot(mod).resolve("sprites").resolve(spriteSubDir());
         Files.createDirectories(var3);
         Files.copy(var2.toPath(), var3.resolve(engineTexName(contentName(), var0) + ".png"), StandardCopyOption.REPLACE_EXISTING);
         Vars.ui.showInfoToast("已导入 " + var2.getName(), 2.0F);
         reopenKeepEdits();
      } catch (Throwable var4) {
         Vars.ui.showInfoToast("导入失败: " + var4, 3.0F);
      }
   }


   // 11/16：旧的 engineBakeLayout（烘焙画布对称扩展）随烘焙功能一起删除，分贴图不再需要扩展主体画布。

   /**
    * 引擎/尾焰的【分贴图】命名工具（复刻 Mods.packSprites 的 mod 名前缀规则）：给定基础 region 名，返回真实打包 region 名。
    * 引擎灯 RegionPart 引用的灯 region 经此得到双前缀名；纯代码测试也反射校验命名规则。
    */
   private static String packedSpriteRegion(String baseName) {
      if (mod == null || mod.name == null || mod.name.isEmpty()) return baseName;
      String modName = mod.name;
      int hyphen = baseName.indexOf('-');
      boolean addPrefix = (hyphen == -1 || !baseName.substring(hyphen + 1).startsWith(modName + "-"));
      return (addPrefix ? modName + "-" : "") + baseName;
   }

   public static JsonValue buildEngineParts(JsonValue varRoot, String varCn) {
      JsonValue varParts = new JsonValue(ValueType.array);
      JsonValue varEng = varRoot.get("engines");
      JsonValue varLamp = varEng == null ? null : varEng.child;   // 首条=引擎灯
      if (varLamp != null) {
         JsonValue varP = new JsonValue(ValueType.object);
         // 自造灯类：随队伍色 + 低血闪烁 + 位置自由（原版 parts 只能白乘算，cell 只能画在单位中心）。
         // type 必须带包名，ContentParser.resolve 只对带点号的类型名走 Class.forName。
         varP.addChild("type", new JsonValue("newtest.LampPart"));
         varP.addChild("name", new JsonValue(packedSpriteRegion(engineTexName(varCn, 0))));
         varP.addChild("x", new JsonValue((double)varLamp.getFloat("x", 0.0F)));
         varP.addChild("y", new JsonValue((double)varLamp.getFloat("y", 0.0F)));
         varP.addChild("rotation", new JsonValue((double)varLamp.getFloat("rotation", 0.0F)));
         // 灯的放缩写入 xScl/yScl（运行时按此缩放静态灯）；UnitEngine.radius 恒 0。
         // 11/20 修复：保存链末尾 stripLampScaleField 会删掉 engines[0].scale，于是「第二次保存」
         // 取不到 scale 就回落 1.0、把用户设的放缩冲成 1（表现为放缩保存不住 / 灯变小）。
         // 这里在 scale 缺失时改用上一版 parts[0].xScl（既有落盘值）兜底。
         float varScl = varLamp.get("scale") != null ? varLamp.getFloat("scale", 1.0F) : existingLampScale(varRoot);
         varP.addChild("xScl", new JsonValue((double)varScl));
         varP.addChild("yScl", new JsonValue((double)varScl));
         // 纹路层：同目录存在 <名>-engine-pattern.png 时自动分层（纹路白色绘制，不吃队伍色）。
         Path varPat = findSpriteFile(engineTexName(varCn, 0) + "-pattern");
         if (varPat != null && Files.isRegularFile(varPat)) {
            varP.addChild("pattern", new JsonValue(packedSpriteRegion(engineTexName(varCn, 0) + "-pattern")));
         }
         varParts.addChild(varP);
      }
      return varParts;
   }

   /** 上一版落盘的灯放缩（parts[0].xScl）；没有灯 part 时 1.0。 */
   private static float existingLampScale(JsonValue varRoot) {
      JsonValue varParts = varRoot.get("parts");
      if (varParts != null && varParts.isArray() && varParts.child != null
            && varParts.child.getString("type", "").contains("LampPart")) {
         float varS = varParts.child.getFloat("xScl", 1.0F);
         if (varS > 0.001F) {
            return varS;
         }
      }
      return 1.0F;
   }

   /** 把引擎灯分贴图写进 root.parts（运行时由 newtest.LampPart 独立绘制，不烘焙）。 */
   private static void writeEngineParts() {
      // 11/20：先按【旧 parts 还在】的状态算好新 parts，再删旧写新。
      // 否则 remove 之后 buildEngineParts 里 existingLampScale 读不到上一版 xScl，放缩又回落 1.0。
      JsonValue varBuilt = buildEngineParts(root, contentName());
      root.remove("parts");
      root.addChild("parts", varBuilt);
   }

   private static Path engineSpritePath(int var0) {
      Path var1 = findSpriteFile(engineTexName(contentName(), var0));
      return var1 != null && Files.isRegularFile(var1) ? var1 : null;
   }

   /** 缺省/占位（≤200B）时自动生成六边形灯贴图，返回最终路径。
    *  11/20：如果现有灯贴图逐像素等于旧版默认图（亮芯偏心的三档灰），原地重画成"同心双色"；
    *  用户自己导入/画过的灯不动。 */
   private static Path ensureEngineSprite(int var0) {
      return ensureEngineSprite(var0, lampAlpha(root.get("engines") == null ? null : root.get("engines").child));
   }

   /** 同上，外圈不透明度由调用方给定：贴图 alpha 与给定量不一致就原地重画（改"透明"框即时生效）。 */
   private static Path ensureEngineSprite(int var0, float varAlpha) {
      try {
         String var1 = engineTexName(contentName(), var0);
         Path var2 = engineSpritePath(var0);
         boolean varHas = var2 != null && Files.isRegularFile(var2) && Files.size(var2) > 200;
         boolean varMine = varHas && (isLegacyHexLamp(var2) || isStaleLampAlpha(var2, varAlpha));
         if (varHas && !varMine) {
            return var2;   // 用户自定义的灯：原样保留
         }
         Path var4;
         if (varHas) {
            var4 = var2;   // 工具生成过的灯（旧图样 / 旧 alpha）：原地重画成当前同心双色版
         } else {
            Path var3 = ModManager.projectRoot(mod).resolve("sprites").resolve(spriteSubDir());
            Files.createDirectories(var3);
            var4 = var3.resolve(var1 + ".png");
         }
         Pixmap var5 = hexEnginePixmap(varAlpha);
         PixmapIO.writePng(new Fi(var4.toString()), var5);
         var5.dispose();
         return var4;
      } catch (Throwable var6) {
         return null;
      }
   }

   /** 外圈灰阶：乘队伍色后＝"深一度的队伍色"（固定比例，不必每个队伍配表）。 */
   public static final float LAMP_OUTER_GRAY = 0.451F;
   /** 外圈不透明度（0~1）：写进贴图 alpha，运行时贴图 alpha × 队伍色 alpha ⇒ 外圈半透，透出底色。 */
   public static final float LAMP_OUTER_ALPHA = 0.85F;
   /** 内芯占外形的比例：0.45 时外圈环够厚，游戏里看得出"外深内亮"两色。 */
   public static final float LAMP_INNER_SCALE = 0.45F;
   /** 灯的逻辑尺寸（编辑器/世界里的基准，等于旧版 12×30 的观感尺寸）。 */
   public static final int LAMP_W = 12, LAMP_H = 30;
   /** 超采样倍率：贴图实际按 LAMP_W*SS × LAMP_H*SS 用形状函数逐像素求覆盖率生成，
    *  放大时不再是一格一格的"像素颗粒"；运行时 LampPart 按同倍数归一，世界尺寸不变。 */
   public static final int LAMP_SS = 6;

   /** 六边形引擎灯（逻辑 12×30，长轴朝前，两个区域**同一个中心**）：
    *  - 外圈＝灰阶 LAMP_OUTER_GRAY（乘队伍色 ⇒ 深一度的队伍色），alpha=LAMP_OUTER_ALPHA
    *  - 内芯＝纯白（乘队伍色 ⇒ 队伍色本身），alpha=255
    *  运行时 newtest.LampPart 用 Draw.color 乘队伍色（乘算只减不加），所以底色必须是灰阶：
    *  白＝满队伍色、0.45 灰＝压暗档，画出来就是"外侧深且半透、内侧亮"的两色灯。
    *  11/20：分辨率改为 LAMP_SS 倍，每个像素在 LAMP_SS×LAMP_SS 子样本上调用 inHexLamp 求覆盖率，
    *  边缘按覆盖率给 alpha、按内芯占比混灰 ⇒ 放缩后是平滑边而不是硬像素块。 */
   public static Pixmap hexEnginePixmap() {
      return hexEnginePixmap(LAMP_OUTER_ALPHA);
   }

   /** 同 hexEnginePixmap()，外圈不透明度由调用方给定（每单位可在引擎灯行里拖滑条调 0~1）。 */
   public static Pixmap hexEnginePixmap(float varOuterAlpha) {
      int varW = LAMP_W * LAMP_SS, varH = LAMP_H * LAMP_SS;
      Pixmap var2 = new Pixmap(varW, varH);
      int varOuter = Math.round(LAMP_OUTER_GRAY * 255.0F);
      int varOuterA = Math.round(Math.max(0.0F, Math.min(1.0F, varOuterAlpha)) * 255.0F);
      int varN = LAMP_SS * LAMP_SS;
      for (int var3 = 0; var3 < varH; var3++) {
         for (int var4 = 0; var4 < varW; var4++) {
            int varCovOut = 0, varCovIn = 0;
            for (int varSy = 0; varSy < LAMP_SS; varSy++) {
               for (int varSx = 0; varSx < LAMP_SS; varSx++) {
                  float varX = var4 + (varSx + 0.5F) / (float)LAMP_SS;
                  float varY = var3 + (varSy + 0.5F) / (float)LAMP_SS;
                  if (inHexLamp(varX, varY, varW, varH, 1.0F, 0.0F, 0.62F)) {
                     varCovOut++;
                     if (inHexLamp(varX, varY, varW, varH, LAMP_INNER_SCALE, 0.0F, 0.62F)) {
                        varCovIn++;
                     }
                  }
               }
            }
            if (varCovOut == 0) {
               continue;
            }
            float varInRatio = (float)varCovIn / (float)varCovOut;              // 该像素里内芯占比
            int var8 = Math.round(255.0F * varInRatio + varOuter * (1.0F - varInRatio));
            float varCover = (float)varCovOut / (float)varN;                    // 该像素被形状覆盖的比例
            int varA = Math.round(255.0F * varCover
               * (varInRatio + (1.0F - varInRatio) * (float)varOuterA / 255.0F));
            varA = Math.max(0, Math.min(255, varA));
            var2.set(var4, var3, (var8 << 24) | (var8 << 16) | (var8 << 8) | varA);
         }
      }
      return var2;
   }

   /** 11/20 之前的默认灯（亮芯上移 2.4px、三档灰）。只用来识别"工具生成的旧贴图"：
    *  命中就按新画法重画；用户自己导入/画过的灯逐像素不同，会被原样保留。 */
   public static Pixmap legacyHexEnginePixmap() {
      int var0 = 12, var1 = 30;
      Pixmap var2 = new Pixmap(var0, var1);
      for (int var3 = 0; var3 < var1; var3++) {
         for (int var4 = 0; var4 < var0; var4++) {
            float var5 = var4 + 0.5F, var6 = var3 + 0.5F;
            if (!inHexLamp(var5, var6, var0, var1, 1.0F, 0.0F, 0.62F)) {
               continue;
            }
            float var7 = (float)var3 / (float)(var1 - 1);
            int varR, varG, varB, varA;
            if (inHexLamp(var5, var6, var0, var1, 0.52F, -2.4F, 0.62F)) {
               varR = varG = varB = (int)(250 + 5 * var7);
               varA = 240;
            } else if (!inHexLamp(var5, var6, var0, var1, 0.82F, 0.0F, 0.62F)) {
               varR = varG = varB = (int)(104 + 12 * var7);
               varA = 228;
            } else {
               varR = varG = varB = (int)(188 + 18 * var7);
               varA = 234;
            }
            var2.set(var4, var3, (varR << 24) | (varG << 16) | (varB << 8) | varA);
         }
      }
      return var2;
   }

   /** 现有灯贴图是否就是 11/20 之前的默认图（12×30、逐像素等于 legacyHexEnginePixmap）。 */
   static boolean isLegacyHexLamp(Path var0) {
      try {
         Pixmap var1 = new Pixmap(new Fi(var0.toFile()));
         if (var1.getWidth() != 12 || var1.getHeight() != 30) {
            var1.dispose();
            return false;
         }
         Pixmap var2 = legacyHexEnginePixmap();
         boolean var3 = true;
         for (int var4 = 0; var4 < 30 && var3; var4++) {
            for (int var5 = 0; var5 < 12 && var3; var5++) {
               if (var1.get(var5, var4) != var2.get(var5, var4)) {
                  var3 = false;
               }
            }
         }
         var2.dispose();
         var1.dispose();
         return var3;
      } catch (Throwable var6) {
         return false;
      }
   }

   /** 现有灯贴图是不是"我画的形状和颜色、但和当前版本不一致"（旧分辨率 12×30、或 alpha 与当前设置不一致）。
    *  命中就原地重画；用户自画的灯颜色对不上 ⇒ false 不动。 */
   static boolean isStaleLampAlpha(Path var0, float varAlpha) {
      try {
         Pixmap var1 = new Pixmap(new Fi(var0.toFile()));
         int varW = LAMP_W * LAMP_SS, varH = LAMP_H * LAMP_SS;
         if (var1.getWidth() != varW || var1.getHeight() != varH) {
            var1.dispose();
            return isOldResLamp(var0);   // 旧分辨率（12×30 两档灰＝我上一版画的）才重画，其它尺寸当用户图
         }
         Pixmap var2 = hexEnginePixmap(varAlpha);
         boolean varRgbSame = true, varAlphaSame = true;
         for (int var4 = 0; var4 < varH && varRgbSame; var4++) {
            for (int var5 = 0; var5 < varW && varRgbSame; var5++) {
               int varA = var1.get(var5, var4), varB = var2.get(var5, var4);
               if ((varA & 0xFFFFFF00) != (varB & 0xFFFFFF00)) {
                  varRgbSame = false;
               } else if (varA != varB) {
                  varAlphaSame = false;
               }
            }
         }
         var2.dispose();
         var1.dispose();
         return varRgbSame && !varAlphaSame;
      } catch (Throwable var6) {
         return false;
      }
   }

   /** 6× 超采样之前那一版（12×30 硬边、两档灰 115/255）。只用来识别老工程里的旧灯图：
    *  命中就按新分辨率重画，用户自画的灯颜色对不上 ⇒ 不命中。 */
   public static Pixmap oldResHexEnginePixmap(float varOuterAlpha) {
      int var0 = LAMP_W, var1 = LAMP_H;
      Pixmap var2 = new Pixmap(var0, var1);
      int varOuter = Math.round(LAMP_OUTER_GRAY * 255.0F);
      int varOuterA = Math.round(Math.max(0.0F, Math.min(1.0F, varOuterAlpha)) * 255.0F);
      for (int var3 = 0; var3 < var1; var3++) {
         for (int var4 = 0; var4 < var0; var4++) {
            float var5 = var4 + 0.5F, var6 = var3 + 0.5F;
            if (!inHexLamp(var5, var6, var0, var1, 1.0F, 0.0F, 0.62F)) {
               continue;
            }
            boolean varIn = inHexLamp(var5, var6, var0, var1, LAMP_INNER_SCALE, 0.0F, 0.62F);
            int var8 = varIn ? 255 : varOuter;
            int varA = varIn ? 255 : varOuterA;
            var2.set(var4, var3, (var8 << 24) | (var8 << 16) | (var8 << 8) | varA);
         }
      }
      return var2;
   }

   /** 12×30 的旧版同心双色灯（RGB 与 oldResHexEnginePixmap 全等、alpha 任意）＝我上一版生成的，需重画。 */
   static boolean isOldResLamp(Path var0) {
      try {
         Pixmap var1 = new Pixmap(new Fi(var0.toFile()));
         if (var1.getWidth() != LAMP_W || var1.getHeight() != LAMP_H) {
            var1.dispose();
            return false;
         }
         Pixmap var2 = oldResHexEnginePixmap(1.0F);
         boolean varOk = true;
         for (int var4 = 0; var4 < LAMP_H && varOk; var4++) {
            for (int var5 = 0; var5 < LAMP_W && varOk; var5++) {
               if ((var1.get(var5, var4) & 0xFFFFFF00) != (var2.get(var5, var4) & 0xFFFFFF00)) {
                  varOk = false;
               }
            }
         }
         var2.dispose();
         var1.dispose();
         return varOk;
      } catch (Throwable var7) {
         return false;
      }
   }

   /** 该单位灯的"外圈不透明度"取值来源（纯函数，便于断言）：
    *  记录里有工具字段 alpha → 用它；没有 → 从现有灯贴图外圈像素的 alpha 反推（保存会把 alpha 剥掉，
    *  所以重开工程时靠贴图自己记住）；贴图不存在 → 全局默认 LAMP_OUTER_ALPHA。 */
   public static float lampAlpha(JsonValue varLamp) {
      if (varLamp != null && varLamp.get("alpha") != null) {
         return Math.max(0.0F, Math.min(1.0F, varLamp.getFloat("alpha", LAMP_OUTER_ALPHA)));
      }
      try {
         Path varP = engineSpritePath(0);
         if (varP != null && Files.isRegularFile(varP)) {
            Pixmap var1 = new Pixmap(new Fi(varP.toFile()));
            if (var1.getWidth() == LAMP_W * LAMP_SS && var1.getHeight() == LAMP_H * LAMP_SS) {
               // 取外圈内部的一颗像素（x=1 个逻辑像素处，既不在内芯也不在抗锯齿边上）＝外圈 alpha
               int varA = var1.get(LAMP_SS, LAMP_H * LAMP_SS / 2) & 0xFF;
               var1.dispose();
               if (varA > 0) {
                  return varA / 255.0F;
               }
            } else {
               var1.dispose();
            }
         }
      } catch (Throwable varE) {
      }
      return LAMP_OUTER_ALPHA;
   }

   /** 点是否落在六边形灯内：直边区（半高 shoulderRatio）＋上下三角尖，长轴竖直。 */
   private static boolean inHexLamp(float var0, float var1, int var2, int var3, float var4, float var5, float var6) {
      float var7 = var2 / 2.0F, var8 = var3 / 2.0F + var5;
      float var9 = var2 / 2.0F * var4, var10 = var3 / 2.0F * var4;
      float var11 = var1 - var8;
      if (Math.abs(var11) > var10) {
         return false;
      }
      float var12 = var10 * var6;
      float var13 = Math.abs(var11) <= var12
         ? var9
         : var9 * (var10 - Math.abs(var11)) / Math.max(0.001F, var10 - var12);
      return Math.abs(var0 - var7) <= var13;
   }

   /**
    * 主体不再烘焙引擎焰：用 .orig 干净底恢复主体 png（幂等），
    * 去掉此前烘焙进主体的小焰，保证引擎/尾焰只由动态 UnitEngine 绘制、不与主体双份。
    */
   private static int restoreUnitBodyFromOrig() {
      try {
         String varCn = contentName();
         if (varCn.isEmpty()) {
            return 0;
         }
         Path varBody = findSpriteFile(varCn);
         if (varBody == null) {
            return -1;
         }
         Path varOrig = varBody.resolveSibling(varBody.getFileName() + ".orig");
         if (Files.isRegularFile(varOrig)) {
            Files.copy(varOrig, varBody, StandardCopyOption.REPLACE_EXISTING);
            return 1;
         }
         return 0;
      } catch (Throwable varT) {
         arc.util.Log.err("[restoreUnitBodyFromOrig] " + varT);
         return -2;
      }
   }

   /**
    * 11/18 单位模板：给 weapons[] 里每门武器补一张【全透明画布】png（只补缺、不覆盖）。
    * 作用：武器因此在工程里有了 region —— 游戏内不再画 atlas error 白框，武器面板「武器贴图」有文件可预览、
    * 可应用变换/写回，用户可在这张空画布上自己画或导入贴图。
    * 主体图上原版画的那把枪一个字都不动（不擦除、不裁切、不覆盖已有图）。
    * @param spriteSub 主体所在子目录（与 genSampleTex 同源：null/空 = sprites/ 根）
    * @param bodyName 主体内容名，用来取画布尺寸（读不到按 32×32）
    * @return 新生成的张数
    */
   public static int ensureWeaponPlaceholderSprites(Path root, String spriteSub, String bodyName, JsonValue unitRoot) {
      if (root == null || unitRoot == null) {
         return 0;
      }
      JsonValue weapons = unitRoot.get("weapons");
      if (weapons == null || !weapons.isArray() || weapons.child == null) {
         return 0;
      }
      String sub = spriteSub == null ? "" : spriteSub;
      Path sprites = root.resolve("sprites");
      // 主体可能在 sprites/<sub>/、sprites/units/ 或 sprites/ 根（与 genSampleTex 的落盘位置保持一致）
      int[] bodyDim = readPngSize(sub.isEmpty() ? sprites.resolve(bodyName + ".png") : sprites.resolve(sub).resolve(bodyName + ".png"));
      if (bodyDim == null) {
         bodyDim = readPngSize(sprites.resolve("units").resolve(bodyName + ".png"));
      }
      if (bodyDim == null) {
         bodyDim = readPngSize(sprites.resolve(bodyName + ".png"));
      }
      if (bodyDim == null) {
         bodyDim = new int[]{32, 32};
      }
      int made = 0;
      for (JsonValue w = weapons.child; w != null; w = w.next) {
         String name = w.getString("name", "");
         if (name.isEmpty()) {
            continue;
         }
         Path dst = sub.isEmpty() ? sprites.resolve(name + ".png") : sprites.resolve(sub).resolve(name + ".png");
         if (Files.exists(dst)) {
            // 已存在就不动：用户画过的、或另一单位同名共用的，都保持原样
            continue;
         }
         Pixmap pm = null;
         try {
            Files.createDirectories(dst.getParent());
            pm = new Pixmap(bodyDim[0], bodyDim[1]);
            pm.fill(0);
            PixmapIO.writePng(new Fi(dst.toFile()), pm);
            made++;
         } catch (Throwable t) {
            arc.util.Log.err("[ensureWeaponPlaceholderSprites] " + dst, t);
         } finally {
            if (pm != null) {
               pm.dispose();
            }
         }
      }
      return made;
   }

   /** 读 png 宽高，失败返回 null（不改动文件）。 */
   private static int[] readPngSize(Path p) {
      if (p == null || !Files.isRegularFile(p)) {
         return null;
      }
      Pixmap pm = null;
      try {
         pm = new Pixmap(new Fi(p.toFile()));
         return new int[]{pm.getWidth(), pm.getHeight()};
      } catch (Throwable t) {
         return null;
      } finally {
         if (pm != null) {
            pm.dispose();
         }
      }
   }

   /**
    * 无 .orig 干净底时，程序化清除主体里烘焙的"极小尾焰"（原版星辉主体自带的那枚橙焰）。
    * 判据与像素分析一致：r 同时比 g、b 大 30 以上＝橙/红焰；逐行取焰外左侧相邻像素的机身底色
    * 覆盖该行焰像素（左右对称，左右相邻色相同），保留机身明暗。幂等：无焰像素时不改动。
    */
   private static int stripBakedEngineFlame() {
      Pixmap varPm = null;
      try {
         String varCn = contentName();
         if (varCn.isEmpty()) {
            return 0;
         }
         Path varBody = findSpriteFile(varCn);
         if (varBody == null) {
            return -1;
         }
         varPm = new Pixmap(new Fi(varBody.toFile()));
         int varW = varPm.getWidth(), varH = varPm.getHeight(), varChanged = 0;
         for (int varY = 0; varY < varH; varY++) {
            int varL = -1, varR = -1;
            for (int varX = 0; varX < varW; varX++) {
               int varRaw = varPm.getRaw(varX, varY);
               // Pixmap 为 RGBA8888：R bits24-31、G bits16-23、B bits8-15、A bits0-7（Pixmap 源码 r<<24|g<<16|b<<8|a）。
               int varRr = (varRaw >>> 24) & 0xFF, varGg = (varRaw >>> 16) & 0xFF;
               int varBb = (varRaw >>> 8) & 0xFF, varA = varRaw & 0xFF;
               if (varA > 0 && varRr > varGg + 30 && varRr > varBb + 30) {
                  if (varL < 0) {
                     varL = varX;
                  }
                  varR = varX;
               }
            }
            if (varL > 0) {
               int varNeighbor = varPm.getRaw(varL - 1, varY);
               for (int varX = varL; varX <= varR; varX++) {
                  varPm.setRaw(varX, varY, varNeighbor);
                  varChanged++;
               }
            }
         }
         if (varChanged > 0) {
            PixmapIO.writePng(new Fi(varBody.toFile()), varPm);
         }
         return varChanged;
      } catch (Throwable varT) {
         arc.util.Log.err("[stripBakedEngineFlame] " + varT);
         return -2;
      } finally {
         if (varPm != null) {
            varPm.dispose();
         }
      }
   }

   // 11/16：旧的 bakeEnginesToSprite（把引擎灯烘焙进主体）已整体删除——架构回退后引擎/尾焰均为
   // 正常动态 UnitEngine（运行时画脉冲圆），不写 parts/RegionPart，主体保持干净，不再烘焙。

   // 11/15 夜：旧版「尾焰贴图预览 FlamePaint」以及"尾焰画三角带"的 EngTrailLayer 都已删除
   //              （尾焰＝engines[] 最后一条圆形火焰，由 EngFlameLayer 按原版公式绘制）。




   // 11/15：单位页碰撞箱已改为画布内直接拖框（方块页 addCollisionBox 同款），
   // “可视化编辑碰撞箱 / CollisionBoxUI”入口删除，此方法不再使用。

   private static void importLegVanilla(String var0) {
      TextureDictUI.show(mod, "", var1 -> {
         if (var1 == null || var1.trim().isEmpty()) {
            // 空贴图：腿贴图写成全透明，什么都不显示
            if (PaintUI.writeEmptySprite(mod, null, var0)) {
               Vars.ui.showInfoToast("已设为空贴图：" + var0 + ".png 已清空（不显示）", 2.0F);
               refreshAndReopen();
            } else {
               Vars.ui.showInfoToast("空贴图写入失败", 2.5F);
            }
            return;
         }
         try {
            Pixmap var2 = PaintUI.vanillaPixmap(var1);
            if (var2 == null) {
               Vars.ui.showInfoToast("原版无此贴图: " + var1, 2.5F);
               return;
            }

            Path var3 = ModManager.projectRoot(mod).resolve("sprites");
            Files.createDirectories(var3);
            PixmapIO.writePng(new Fi(var3.resolve(var0 + ".png").toString()), var2);
            Vars.ui.showInfoToast("已导入原版贴图 " + var1 + " → " + var0 + ".png", 2.0F);
            refreshAndReopen();
         } catch (Throwable var4) {
            Vars.ui.showInfoToast("导入失败: " + var4, 3.0F);
         }
      });
   }

   private static void importLegFile(String var0) {
      FilePick.pickFile("导入腿贴图", new String[]{"*.png", "*.jpg", "*.jpeg"}, "图片 (png/jpg)", var1 -> importLegPath(var0, var1));
   }

   private static void importLegPath(String var0, String var1) {
      try {
         if (var1 == null || var1.trim().isEmpty()) {
            return;
         }

         File var2 = new File(var1);
         if (!var2.isFile()) {
            Vars.ui.showInfoToast("未选择文件", 2.0F);
            return;
         }

         Path var3 = ModManager.projectRoot(mod).resolve("sprites");
         Files.createDirectories(var3);
         Path var4 = var3.resolve(var0 + ".png");
         Files.copy(var2.toPath(), var4, StandardCopyOption.REPLACE_EXISTING);
         Vars.ui.showInfoToast("已导入 " + var2.getName() + " → " + var0 + ".png", 2.0F);
         refreshAndReopen();
      } catch (Throwable var5) {
         Vars.ui.showInfoToast("导入失败: " + var5, 3.0F);
      }
   }

   private static JsonValue ammoTable() {
      JsonValue var0 = root.get("ammoTypes");
      if (var0 != null && var0.isObject()) {
         return var0;
      } else {
         var0 = root.get("ammo");
         return var0 != null && var0.isObject() ? var0 : null;
      }
   }

   private static int renderAmmo(Table var0) {
      JsonValue var1 = ammoTable();
      if (var1 == null) {
         return 0;
      } else {
         var0.add("弹药（弹药贴图/击中效果）:").left().padTop(8.0F);
         var0.row();
         int var2 = 0;

         for (JsonValue var3 = var1.child; var3 != null; var3 = var3.next) {
            JsonValue var4 = var3;
            String var5 = var4.getString("type", "");
            boolean var6 = var5.toLowerCase().contains("laser") || var5.toLowerCase().contains("continuous");
            boolean var7 = var5.toLowerCase().contains("liquid");
            boolean var8 = var5.toLowerCase().contains("lightning");
            boolean var9 = !var6 && !var7 && !var8;
            Table var10 = var0.table().get();
            var10.add(var4.name).left().width(110.0F).padRight(6.0F);
            if (var9) {
               addTex(var10, bulletTex(var4), 36.0F);
            }

            var10.add("击中:" + var4.getString("hitEffect", "")).left().width(140.0F).padRight(6.0F);
            if (var9) {
               B.button(var10, "贴图", "Tex", () -> pickTex(var4, "sprite"), 70.0F, 40.0F).padRight(4.0F);
               B.button(var10, "导入", "Import", () -> importTexToField(var4, "sprite"), 70.0F, 40.0F).padRight(4.0F);
            }

            B.button(var10, "效果", "Fx", () -> DictionaryUI.show(var1x -> setField(var4, "hitEffect", var1x), "effects"), 70.0F, 40.0F).padRight(4.0F);
            // 11/18：右侧补「预览」——按当前填的特效名实时播放（原版 Fx 名字，找不到只提示）
            B.button(var10, "预览", "PrevFx", () -> FxLibUI.previewByName(var4.getString("hitEffect", "")), 66.0F, 40.0F).padRight(4.0F);
            var10.add("命中音:" + var4.getString("hitSound", "")).left().width(120.0F).padRight(6.0F);
            B.button(var10, "命中音", "HitSnd", () -> DictionaryUI.show(var1x -> setField(var4, "hitSound", var1x), "sounds"), 80.0F, 40.0F).padRight(4.0F);
            // 11/18：右侧补「预览」——按当前填的音效名直接试听（内置音效名优先，其次工程 sounds/）
            B.button(var10, "预览", "PrevSnd", () -> SoundLibUI.previewByName(mod, var4.getString("hitSound", "")), 66.0F, 40.0F);
            var0.row();
            if (var7) {
               Table var11 = var0.table().get();
               var11.add("液体:").left().padRight(4.0F);
               var11.add(var4.getString("liquid", "")).left().width(100.0F).padRight(8.0F);
               B.button(var11, "选液体", "PickLiquid", () -> DictionaryUI.show(var1x -> setField(var4, "liquid", var1x), "liquids"), 90.0F, 36.0F);
               var0.row();
            }

            if (var6 && var5.toLowerCase().contains("flame")) {
               Table var15 = var0.table().get();
               var15.add("焰口颜色:").left().padRight(4.0F);
               var15.add(var4.getString("flareColor", "")).left().width(100.0F).padRight(8.0F);
               B.button(var15, "选颜色", "PickColor", () -> DictionaryUI.show(var1x -> setField(var4, "flareColor", var1x), "colors"), 90.0F, 36.0F);
               var0.row();
            }

            if (var6) {
               var0.add("[lightgray]波浪参数（持续激光由程序绘制）：详见顶部「帮助」[]").left().color(Color.lightGray).wrap().width(UIUtil.fitW(700.0F)).padTop(4.0F);
               var0.row();
               Table var16 = var0.table().get();
               var16.add("  波浪: 分段").left().padRight(4.0F);
               TextField var12 = new TextField(String.valueOf(var4.getInt("divisions", 60)));
               var12.setMessageText("60");
               var16.add(var12).width(50.0F).height(28.0F).padRight(8.0F);
               var16.add("幅度").left().padRight(4.0F);
               TextField var13 = new TextField(String.valueOf(var4.getFloat("oscMag", 70.0F)));
               var13.setMessageText("70");
               var16.add(var13).width(50.0F).height(28.0F).padRight(8.0F);
               var16.add("频率").left().padRight(4.0F);
               TextField var14 = new TextField(String.valueOf(var4.getFloat("oscScl", 70.0F)));
               var14.setMessageText("70");
               var16.add(var14).width(50.0F).height(28.0F);
               B.button(var16, "应用波浪", "ApplyWave", () -> {
                  try {
                     var4.remove("divisions");
                     var4.addChild("divisions", new JsonValue((long)Integer.parseInt(var12.getText().trim())));
                     var4.remove("oscMag");
                     var4.addChild("oscMag", new JsonValue(Double.parseDouble(var13.getText().trim())));
                     var4.remove("oscScl");
                     var4.addChild("oscScl", new JsonValue(Double.parseDouble(var14.getText().trim())));
                     ContentJson.cleanNumTree(root); Files.write(file, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
                     Vars.ui.showInfoToast("波浪参数已保存", 2.0F);
                  } catch (Exception var5x) {
                     Vars.ui.showInfoToast("保存失败: " + var5x, 3.0F);
                  }
               }, 90.0F, 36.0F).padLeft(8.0F);
               var0.row();
            }

            var2++;
         }

         return var2;
      }
   }

   private static void renderAssets(Table var0) {
      Table var1 = var0.table().get();
      var1.add("工程贴图资源（名称 / 用于 / 应用）:").left();
      B.button(var1, "刷新", "Refresh", () -> refreshAndReopen(), 90.0F, 40.0F).padLeft(12.0F);
      var0.row();
      int var2 = 0;

      try {
         Path var3 = ModManager.projectRoot(mod).resolve("sprites");
         if (Files.isDirectory(var3)) {
            try (Stream var4 = Files.walk(var3)) {
               Iterator var5 = var4.iterator();

               while (var5.hasNext()) {
                  Path var6 = (Path)var5.next();
                  String var7 = var6.getFileName().toString().toLowerCase();
                  if (var7.endsWith(".png") || var7.endsWith(".jpg") || var7.endsWith(".jpeg")) {
                     String var8 = var6.getFileName().toString().replaceFirst("(?i)\\.[^.]+$", "");
                     String var9 = usedBy(var8);
                     Table var10 = var0.table().get();
                     addTex(var10, var8, 34.0F);
                     var10.add(var8).left().width(150.0F).padRight(6.0F);
                     var10.add(var9.equals("未使用") ? "未使用" : "用于: " + var9).left().width(150.0F);
                     B.button(var10, "应用", "Apply", () -> applyAsset(var8), 66.0F, 40.0F).padRight(4.0F);
                     B.button(var10, "删除", "Delete", () -> deleteAsset(var8), 70.0F, 40.0F);
                     var0.row();
                     var2++;
                  }
               }
            }
         }
      } catch (Exception var13) {
      }

      if (var2 == 0) {
         var0.add("（sprites 暂无图片，可用上方\"导入贴图\"或部件行\"导入\"添加）").left().width(560.0F).wrap();
      }

      var0.row();
   }

   private static void applyAsset(String var0) {
      boolean var1 = folderName != null && folderName.replace('\\', '/').contains("units");
      if (!var1) {
         setField(root, "region", var0);
      }

      save();
      Vars.ui.showInfoToast("已应用贴图 " + var0 + " 为主体贴图", 2.0F);
      refreshAndReopen();
   }

   private static void deleteAsset(String var0) {
      BaseDialog var1 = new BaseDialog("确认删除素材");
      var1.cont.add("删除 " + var0 + "（含其动画与所有引用它的字段）？").pad(8.0F);
      var1.cont.row();
      B.button(var1.cont, "确认删除", "Delete", () -> {
         try {
            Path var2 = ModManager.projectRoot(mod).resolve("sprites");
            if (Files.isDirectory(var2)) {
               try (Stream<Path> var3 = Files.walk(var2)) {
                  for (Path var7 : var3.toArray(Path[]::new)) {
                     String var8 = var7.getFileName().toString().replaceFirst("(?i)\\.[^.]+$", "");
                     if (var8.equals(var0) || var8.startsWith(var0 + "-")) {
                        Files.deleteIfExists(var7);
                     }
                  }
               }
            }

            Path var15 = ModManager.projectRoot(mod).resolve("sounds");
            if (Files.isDirectory(var15)) {
               try (Stream<Path> var16 = Files.list(var15)) {
                  for (Path var21 : var16.toArray(Path[]::new)) {
                     String var9 = var21.getFileName().toString().replaceFirst("(?i)\\.[^.]+$", "");
                     if (var9.equals(var0)) {
                        Files.deleteIfExists(var21);
                     }
                  }
               }
            }

            clearRefs(var0);
            save();
            Runnable var17 = onSaved;
            dialog.hide();
            show(file, mod, folderName, var17);
            var1.hide();
         } catch (Exception var14) {
            Vars.ui.showInfoToast("删除失败: " + var14, 2.0F);
         }
      }, 130.0F, 44.0F).pad(8.0F);
      var1.cont.row();
      B.button(var1.cont, "取消", "Cancel", () -> var1.hide(), 90.0F, 44.0F).pad(8.0F);
      var1.show();
   }

   private static String bulletTex(JsonValue var0) {
      String var1 = var0.getString("sprite", "");
      return !var1.isEmpty() ? var1 : var0.getString("bulletSprite", "");
   }

   private static void clearRefs(String var0) {
      String[] var1 = new String[]{"region", "fullIcon", "icon", "uiIcon", "customShadowRegion", "teamRegion", "itemRegion"};

      for (String var5 : var1) {
         if (var0.equals(root.getString(var5, ""))) {
            setField(root, var5, "");
         }
      }

      String[] var7 = new String[]{
         "placeSound",
         "breakSound",
         "destroySound",
         "ambientSound",
         "configureSound",
         "deathSound",
         "wreckSound",
         "loopSound",
         "stepSound",
         "mineSound",
         "moveSound",
         "tankMoveSound",
         "shootSound",
         "hitSound",
         "despawnSound",
         "healSound",
         "activeSound",
         "chargeSound"
      };

      for (String var6 : var7) {
         if (var0.equals(root.getString(var6, ""))) {
            setField(root, var6, "");
         }
      }

      JsonValue var9 = root.get("weapons");
      if (var9 != null && var9.isArray()) {
         for (JsonValue var11 = var9.child; var11 != null; var11 = var11.next) {
            JsonValue var14 = var11.get("bullet");
            if (var14 != null && var0.equals(bulletTex(var14))) {
               setField(var14, "sprite", "");
            }

            if (var0.equals(var11.getString("shootSound", ""))) {
               setField(var11, "shootSound", "");
            }
         }
      }

      JsonValue var12 = ammoTable();
      if (var12 != null) {
         for (JsonValue var15 = var12.child; var15 != null; var15 = var15.next) {
            if (var0.equals(bulletTex(var15))) {
               setField(var15, "sprite", "");
            }
         }
      }
   }

   private static String usedBy(String var0) {
      StringBuilder var1 = new StringBuilder();
      String[] var2 = new String[]{"region", "fullIcon", "icon", "uiIcon", "customShadowRegion", "teamRegion", "itemRegion"};

      for (String var6 : var2) {
         if (var0.equals(root.getString(var6, ""))) {
            var1.append(fieldCn(var6)).append(" ");
         }
      }

      String[] var8 = new String[]{
         "placeSound",
         "breakSound",
         "destroySound",
         "ambientSound",
         "configureSound",
         "deathSound",
         "wreckSound",
         "loopSound",
         "stepSound",
         "mineSound",
         "moveSound",
         "tankMoveSound",
         "shootSound",
         "hitSound",
         "despawnSound",
         "healSound",
         "activeSound",
         "chargeSound"
      };

      for (String var7 : var8) {
         if (var0.equals(root.getString(var7, ""))) {
            var1.append(fieldCn(var7)).append(" ");
         }
      }

      JsonValue var10 = root.get("weapons");
      if (var10 != null && var10.isArray()) {
         for (JsonValue var12 = var10.child; var12 != null; var12 = var12.next) {
            JsonValue var15 = var12.get("bullet");
            if (var15 != null && var0.equals(bulletTex(var15))) {
               var1.append("武器弹药贴图 ");
            }

            if (var0.equals(var12.getString("shootSound", ""))) {
               var1.append("武器射击音 ");
            }
         }
      }

      JsonValue var13 = ammoTable();
      if (var13 != null) {
         for (JsonValue var16 = var13.child; var16 != null; var16 = var16.next) {
            if (var0.equals(bulletTex(var16))) {
               var1.append("弹药贴图 ");
            }
         }
      }

      return var1.length() == 0 ? "未使用" : var1.toString().trim();
   }

   private static String fieldCn(String var0) {
      switch (var0) {
         case "region":
            return "主体贴图";
         case "fullIcon":
            return "大图标";
         case "icon":
            return "图标";
         case "uiIcon":
            return "界面图标";
         case "itemRegion":
            return "物品贴图";
         case "placeSound":
            return "放置音";
         case "breakSound":
            return "破坏音";
         case "ambientSound":
            return "环境音";
         case "loopSound":
            return "循环音";
         case "destroySound":
            return "摧毁音";
         case "configureSound":
            return "配置音";
         case "shootSound":
            return "射击音";
         default:
            return var0;
      }
   }

   private static void renderSoundsForce(Table var0, String[] var1) {
      boolean var2 = false;

      for (String var6 : var1) {
         String var7 = root.getString(var6, "");
         if (!var2) {
            var0.add("音效:").left().padTop(8.0F);
            var0.row();
            var2 = true;
         }

         Table var8 = var0.table().get();
         var8.add(var6).left().width(140.0F).padRight(6.0F);
         var8.add(var7).left().width(150.0F).padRight(6.0F);
         B.button(var8, "音效", "Snd", () -> DictionaryUI.show(var1x -> setField(root, var6, var1x), "sounds"), 70.0F, 40.0F).padRight(4.0F);
         B.button(var8, "导入", "Import", () -> importSndToField(root, var6), 70.0F, 40.0F).padRight(4.0F);
         // 11/18：右侧补「预览」——按该字段当前值直接试听
         B.button(var8, "预览", "PrevSnd", () -> SoundLibUI.previewByName(mod, root.getString(var6, "")), 66.0F, 40.0F);
         var0.row();
      }
   }

   private static void renderSoundNums(Table var0) {
      String[] var1 = new String[]{"hitSoundVolume", "hitSoundPitch", "hitSoundPitchRange"};
      String[] var2 = new String[]{"命中音量", "命中音调", "命中音调范围"};
      var0.add("音效数值:").left().padTop(8.0F);
      var0.row();
      Table var3 = new Table();

      for (int var4 = 0; var4 < var1.length; var4++) {
         String var5 = var1[var4];
         var3.add(var2[var4]).left().padRight(4.0F);
         TextField var6 = new TextField(root.getString(var5, ""));
         var6.setMessageText("0");
         var6.changed(() -> {
            String var2x = var6.getText().trim();
            if (!var2x.isEmpty()) {
               if (var2x.matches("-?[0-9]*\\.?[0-9]*")) {
                  setField(root, var5, var2x);
               }
            }
         });
         var3.add(var6).width(80.0F).padRight(10.0F);
      }

      var0.add(var3).left();
      var0.row();
   }

   private static void renderSounds(Table var0, String[] var1) {
      boolean var2 = false;

      for (String var6 : var1) {
         String var7 = root.getString(var6, "");
         if (!var7.isEmpty()) {
            if (!var2) {
               var0.add("音效:").left().padTop(8.0F);
               var0.row();
               var2 = true;
            }

            Table var8 = var0.table().get();
            var8.add(var6).left().width(140.0F).padRight(6.0F);
            var8.add(var7).left().width(150.0F).padRight(6.0F);
            B.button(var8, "音效", "Snd", () -> DictionaryUI.show(var1x -> setField(root, var6, var1x), "sounds"), 70.0F, 40.0F).padRight(4.0F);
            B.button(var8, "导入", "Import", () -> importSndToField(root, var6), 70.0F, 40.0F).padRight(4.0F);
            // 11/18：右侧补「预览」——按该字段当前值直接试听
            B.button(var8, "预览", "PrevSnd", () -> SoundLibUI.previewByName(mod, root.getString(var6, "")), 66.0F, 40.0F);
            var0.row();
         }
      }
   }

   private static boolean hasAnySound() {
      String[] var0 = new String[]{
         "placeSound",
         "breakSound",
         "destroySound",
         "ambientSound",
         "sound",
         "configureSound",
         "deathSound",
         "wreckSound",
         "loopSound",
         "stepSound",
         "mineSound",
         "moveSound",
         "tankMoveSound",
         "shootSound",
         "hitSound",
         "despawnSound",
         "healSound",
         "activeSound",
         "chargeSound"
      };

      for (String var4 : var0) {
         if (!root.getString(var4, "").isEmpty()) {
            return true;
         }
      }

      return false;
   }

   /**
    * 磁盘优先读项目贴图：刚生成/刚覆盖的 png 必须当场可见。
    * addTex 会先查 Core.atlas.find —— 若 atlas 里还留着上次打包的旧 region，新图会被旧图遮蔽；
    * 旧注释「画布预览不依赖 atlas」与代码不符。磁盘没有时才回退 addTex，以兼容指向原版贴图名的字段。
    */
   private static int addTexFresh(Table var0, String var1, float var2) {
      if (var1 == null || var1.isEmpty()) return 0;
      try {
         Path p = findSpriteFile(var1);
         if (p != null) {
            Pixmap pm = new Pixmap(new Fi(p.toFile()));
            Texture t = new Texture(pm);
            var0.add(new Image(new TextureRegion(t))).size(var2, var2).padRight(8.0F);
            return 1;
         }
      } catch (Exception ignored) {}
      return addTex(var0, var1, var2);
   }

   /** 同 addTexFresh，但纹理用线性过滤：给 LAMP_SS 倍超采样灯图缩略显示用
    *  （72×180 缩进 56px 的格子里，最近邻会掉像素出现锯齿，线性过滤才干净）。 */
   private static int addTexFreshSmooth(Table var0, String var1, float var2) {
      if (var1 == null || var1.isEmpty()) return 0;
      try {
         Path p = findSpriteFile(var1);
         if (p != null) {
            Pixmap pm = new Pixmap(new Fi(p.toFile()));
            Texture t = new Texture(pm);
            t.setFilter(Texture.TextureFilter.linear);
            var0.add(new Image(new TextureRegion(t))).size(var2, var2).padRight(8.0F);
            return 1;
         }
      } catch (Exception ignored) {}
      return addTex(var0, var1, var2);
   }

   private static int addTex(Table var0, String var1, float var2) {
      if (var1 != null && !var1.isEmpty()) {
         try {
            AtlasRegion var3 = Core.atlas.find(var1);
            if (var3 != null && var3.found()) {
               var0.add(new Image(var3)).size(var2, var2).padRight(8.0F);
               return 1;
            }
         } catch (Exception var7) {
         }

         try {
            Path var8 = findSpriteFile(var1);
            if (var8 != null) {
               Pixmap var4 = new Pixmap(new Fi(var8.toFile()));
               Texture var5 = new Texture(var4);
               var0.add(new Image(new TextureRegion(var5))).size(var2, var2).padRight(8.0F);
               return 1;
            }
         } catch (Exception var6) {
         }

         var0.add(var1).left().width(90.0F).padRight(8.0F);
         return 0;
      } else {
         return 0;
      }
   }

   private static Path findSpriteFile(String var0) {
      // 与 bakeLayersToSprite 的 findSpriteIn 同源：预览能看到的层，烘焙时也一定能合成进主体贴图
      return findSpriteIn(ModManager.projectRoot(mod).resolve("sprites"), var0, spriteSubDir(), mod == null ? "" : mod.name);
   }

   private static void pickTex(JsonValue var0, String var1) {
      TextureDictUI.show(mod, "", var2 -> setField(var0, var1, var2));
   }

   public static String laserWaveExplainText() {
      return "[lightgray]波浪参数（持续激光由程序绘制）：分段=光束等分份数（越大波形越平滑）；幅度=波形横向摆动幅度(像素，越大蛇形越明显)；频率=波形振荡密度（越大波浪越密）。[]";
   }

   private static void setField(JsonValue var0, String var1, String var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 != null) {
         var3.set(var2);
      } else {
         var0.addChild(var1, new JsonValue(var2));
      }
   }

   private static void setField(JsonValue var0, String var1, boolean var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 != null) {
         var3.set(var2);
      } else {
         var0.addChild(var1, new JsonValue(var2));
      }
   }

   private static void setFieldNum(JsonValue var0, String var1, String var2) {
      try {
         double var3 = Double.parseDouble(var2.trim());
         JsonValue var5 = var0.get(var1);
         if (var5 != null) {
            var5.set(var3, null);
         } else {
            var0.addChild(var1, new JsonValue(var3));
         }
      } catch (Exception var6) {
      }
   }

   /** 写整数字段（保持 json 里是整数，如 "size": 4 而不是 4.0；与内容模板的写法一致）。 */
   private static void setFieldInt(JsonValue var0, String var1, int var2) {
      try {
         JsonValue var3 = var0.get(var1);
         if (var3 != null) {
            var3.set((long)var2, null);
         } else {
            var0.addChild(var1, new JsonValue((long)var2));
         }
      } catch (Exception var4) {
      }
   }

   private static void removeField(JsonValue var0, String var1) {
      var0.remove(var1);
   }

   /** 一位小数（场域半径/面积显示用；不做本地化）。 */
   static String fmt1(float v) {
      return String.valueOf(Math.round(v * 10f) / 10f);
   }

   static final Color PV_GOLD = Color.valueOf("ffd37f");
   static final Color PV_GRAY = Color.valueOf("b8c2cc");

   /** 方块页当前的场列表（编辑器改它，写回 root.fieldSpecs）。 */
   static Seq<FieldSpec> editFieldSpecs = new Seq<>();
   static FieldEditorUI fieldEditor;

   /** 单位页的场列表与编辑器（场挂单位本体 abilities[]，写回 FieldAbility）。 */
   static Seq<FieldSpec> unitFieldSpecs = new Seq<>();
   static FieldEditorUI unitFieldEditor;

   // 场域选中后只在画布上加一个右下角缩放手柄（拖角改半径，与碰撞箱黄框同款手感；辅助方框已删）。
   // 方块页与单位页共用这两个引用，每次打开界面重建（见 show() 的重置段）。
   static TextButton fieldScaleHandle;
   static boolean fieldDragGuard;
   static FieldOverlay canvasFieldOverlay;   // 画布叠加层引用：单位页要把引擎贴图/箭头加在它之后，需再提回最上层

   /** 从 root 读场列表：有 fieldSpecs 数组就以它为准（空数组 = 零场），否则兼容老单场字段。 */
   static Seq<FieldSpec> loadFieldSpecs() {
      Seq<FieldSpec> out = new Seq<>();
      if (root == null) return out;
      JsonValue arr = root.get("fieldSpecs");
      if (arr != null && arr.isArray()) {
         for (JsonValue v = arr.child; v != null; v = v.next) {
            FieldSpec f = FieldSpec.parse(v.asString());
            if (f != null) out.add(f);
         }
         return out;
      }
      FieldSpec legacy = FieldSpec.fromBlockJson(root);
      if (root.getString("type", "").contains("TripleBuffProjector") && legacy.anyEffect()) out.add(legacy);
      return out;
   }

   /** 主预览叠加层用：每帧读实时数据，编辑器改动下一帧生效。 */
   static Seq<FieldSpec> fieldSpecsFromRoot() {
      return loadFieldSpecs();
   }

   /** 画布叠加层用的场列表：单位页 = 本体场（abilities[]），其它页 = 方块场（编辑器里的那份）。 */
   static Seq<FieldSpec> canvasFieldSpecs() {
      if (folderName != null && folderName.contains("unit")) {
         return unitFieldEditor == null ? new Seq<>() : unitFieldSpecs;
      }
      return fieldEditor == null ? new Seq<>() : editFieldSpecs;
   }

   /** 画布叠加层用的场编辑器：单位页是主体那份，其它页是方块那份。 */
   static FieldEditorUI canvasFieldEditor() {
      return folderName != null && folderName.contains("unit") ? unitFieldEditor : fieldEditor;
   }

   /** 画布上当前选中的场（按页面取对应列表）；未选中返回 null。 */
   static FieldSpec selectedCanvasField() {
      FieldEditorUI ed = canvasFieldEditor();
      Seq<FieldSpec> list = canvasFieldSpecs();
      if (ed == null || list == null || ed.table.getScene() == null) return null;
      int i = ed.selectedIndex;
      if (i < 0 || i >= list.size) return null;
      return list.get(i);
   }
   /** 选中场后在画布上加一个固定的缩放手柄（不随场移动；辅助正方形框已删）。 */
   static void addFieldCanvasHandle(WidgetGroup grp) {
      if (grp == null) return;
      try {
         fieldScaleHandle = makeFieldScaleHandle();
         // 固定落点（画布右下角内侧），不跟场的偏移/半径走——由用户 11/20 要求
         fieldScaleHandle.setPosition(FIELD_HANDLE_X, FIELD_HANDLE_Y);
         grp.addChild(fieldScaleHandle);
         refreshFieldBox();
      } catch (Throwable ignored) {
      }
   }

   /** 缩放手柄的固定落点（画布坐标，320 画布）：右下角内侧。 */
   public static final float FIELD_HANDLE_X = 276.0F;
   public static final float FIELD_HANDLE_Y = 7.0F;

   /** 场半径换算到画布像素：场半径是世界像素，×lyrDisp；最小 4（0.5 格），只用于拖拽基准。 */
   public static float fieldBoxR(FieldSpec f) {
      return Math.max(f.radius * lyrDisp, 4.0F);
   }

   /** 选中场时只显示这一个矩形按钮（固定位置）并接管缩放；同时让占地（碰撞箱）黄框手柄让位，
    *  取消选中后恢复它按「碰撞箱手柄」开关的显隐——避免同一屏两个矩形按钮混淆。 */
   public static void refreshFieldBox() {
      if (fieldScaleHandle == null) return;
      FieldSpec f = selectedCanvasField();
      boolean hasField = f != null && f.radius > 0.5F;
      fieldScaleHandle.visible = hasField;
      if (collScaleHandle != null) {
         collScaleHandle.visible = hasField ? false : collHandleVisible;
      }
   }

   private static TextButtonStyle fieldHandleStyle;
   /** 场域缩放手柄：黄框 44×44，拖右下角改该场的半径（0.5 格吸附），抬手保存并回显数值。 */
   private static TextButton makeFieldScaleHandle() {
      if (fieldHandleStyle == null) {
         Pixmap pm = new Pixmap(36, 36);
         for (int yy = 0; yy < 36; yy++) {
            for (int xx = 0; xx < 36; xx++) {
               boolean edge = xx <= 2 || xx >= 33 || yy <= 2 || yy >= 33;
               pm.setRaw(xx, yy, edge ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
            }
         }
         TextureRegionDrawable d = new TextureRegionDrawable(new TextureRegion(new Texture(pm)));
         fieldHandleStyle = new TextButtonStyle(Styles.flatt);
         fieldHandleStyle.up = d; fieldHandleStyle.down = d; fieldHandleStyle.over = d;
         fieldHandleStyle.checked = null;
         fieldHandleStyle.fontColor = Color.yellow;
      }
      TextButton tb = new TextButton("", fieldHandleStyle);
      tb.setSize(44.0F, 44.0F);
      tb.visible = false;
      tb.addListener(new InputListener() {
         float lx = 0.0F, ly = 0.0F, contR = 0.0F;
         boolean drag = false;
         @Override
         public boolean touchDown(InputEvent e, float x, float y, int ptr, KeyCode button) {
            if (button != KeyCode.mouseLeft) return false;
            FieldSpec f = selectedCanvasField();
            if (f == null) return false;
            drag = true;
            fieldDragGuard = true;
            lx = e.stageX;
            ly = e.stageY;
            contR = fieldBoxR(f);
            return true;
         }
         @Override
         public void touchDragged(InputEvent e, float x, float y, int ptr) {
            if (!drag || lyrDisp <= 0.0F) return;
            FieldSpec f = selectedCanvasField();
            if (f == null) return;
            float dx = e.stageX - lx, dy = e.stageY - ly;
            lx = e.stageX;
            ly = e.stageY;
            // 手柄在右下角：向右扩大、向下扩大（arc y-up 故用 dx - dy），与碰撞箱手柄同款系数
            contR = Math.min(Math.max(contR + (dx - dy) * 0.5F, 4.0F), 640.0F * lyrDisp);
            // 半径按 0.5 格（4 世界像素）吸附，和卡片「半径(格)」的步长一致
            float snapped = Math.max(4.0F, Math.round(contR / lyrDisp / 4.0F) * 4.0F);
            f.radius = snapped;
            FieldEditorUI ed = canvasFieldEditor();
            if (ed != null) ed.changed();
         }
         @Override
         public void touchUp(InputEvent e, float x, float y, int ptr, KeyCode button) {
            super.touchUp(e, x, y, ptr, button);
            if (drag) {
               drag = false;
               fieldDragGuard = false;
               refreshFieldBox();
               FieldEditorUI ed = canvasFieldEditor();
               if (ed != null) ed.reload();   // 让卡片里的半径数值与拖拽结果同步
               save();
            }
         }
      });
      return tb;
   }

   /** 把场列表写回 root：fieldSpecs 数组 + radius 同步为最大场半径；旧单场键全部删除。 */
   static void writeFieldSpecs(Seq<FieldSpec> specs) {
      if (root == null) return;
      JsonValue arr = new JsonValue(ValueType.array);
      float maxRadius = 0f;
      if (specs != null) {
         for (FieldSpec f : specs) {
            if (f == null) continue;
            arr.addChild(new JsonValue(f.encode()));
            maxRadius = Math.max(maxRadius, f.radius);
         }
      }
      root.remove("fieldSpecs");
      root.addChild("fieldSpecs", arr);
      setField(root, "fieldSpecsSet", true);
      if (maxRadius > 0f) setFieldNum(root, "radius", String.valueOf(maxRadius));

      String[] legacy = {
         "fieldShape", "fieldSides", "fieldRotation", "enableShield", "enableMend",
         "healPercent", "enableOverdrive", "speedBoost", "enableStatus", "fieldStatus",
         "fieldStatusDuration", "fieldStatusTarget", "shieldHealth"
      };
      for (String k : legacy) root.remove(k);
   }

   /** 场域编辑区：多场、可收起、参数独立；预览统一画在主预览贴图上。 */
   private static void renderFieldSection(Table t) {
      editFieldSpecs = loadFieldSpecs();
      FieldEditorUI editor = new FieldEditorUI(new FieldEditorUI.Model() {
         @Override
         public Seq<FieldSpec> specs() {
            return editFieldSpecs;
         }

         @Override
         public boolean enabled() {
            return root == null || root.getBoolean("enableField", true);
         }

         @Override
         public void enabled(boolean v) {
            if (root != null) setField(root, "enableField", v);
         }

         @Override
         public void changed() {
            writeFieldSpecs(editFieldSpecs);
            refreshFieldBox();
         }

         @Override
         public float defaultRadiusTiles() {
            return root == null ? 13.75f : Math.max(1f, root.getFloat("radius", 110f) / FieldSpec.TILE);
         }

         @Override
         public int defaultTarget() {
            return 0;
         }

         @Override
         public void fieldSelected(int index) {
            // 场与图层共用同一套选中：选场就清掉合成层/开火点选中，避免两套状态同时存在。
            selLyr = null;
            weaponOpenLayer = FIRE_NONE;
            lyrMoveTarget = 0;
            if (lyrBox != null) {
               lyrBox.clear();
               renderTexLayers(lyrBox);
               lyrBox.invalidateHierarchy();
            }
            updateLyrSelLbl();
            refreshLyrHandles();
            refreshFieldBox();
         }
      });
      fieldEditor = editor;
      t.add(editor.table).left().growX();
   }

   /**
    * 【消耗资源】固体 / 液体 / 气体 / 电力（11/20 二改：原来那堆冷却/相位/撞击数值太复杂且意义很少，删掉，只留真正会消耗的资源）。
    * 直接读写 consumes：items[] / liquids[]（液体与气体同属引擎 Liquid，只在界面分组）+ power。
    * 每行 = 名称 + 数量 + 「−」「+」；名称留空=该行不写，点「删」=从 json 移除该项。
    */
   private static void renderFieldConsumeSection(Table t) {
      if (root == null) {
         return;
      }
      JsonValue cons = root.get("consumes");
      if (cons == null || !cons.isObject()) {
         cons = null;
      }

      // 折叠：默认收起，点标题展开（与【场域】区同款收敛方式，不再一直占页面）
      final Table body = new Table();
      body.left();
      body.visible = false;

      final List<ResRow> items = new ArrayList<>();
      final List<ResRow> liqs = new ArrayList<>();
      final List<ResRow> gases = new ArrayList<>();
      final Runnable[] flush = new Runnable[1];

      // 电力 power
      Table pRow = new Table();
      pRow.left();
      pRow.add("电力 power").left().padRight(4.0F).color(Color.lightGray);
      final TextField powerF = new TextField(cons == null || !cons.has("power") ? ""
         : (cons.get("power").isBoolean() ? String.valueOf(cons.getBoolean("power")) : trimNum(cons.getFloat("power", 0.0F))));
      powerF.setMessageText("如6.0 / false");
      pRow.add(powerF).width(110.0F).height(30.0F).padRight(6.0F);
      pRow.add("[lightgray]每秒=数值×60；false=不耗电[]").left();
      body.add(pRow).left().padBottom(2.0F);
      body.row();

      Table itemsBox = new Table();
      itemsBox.left();
      body.add("[lightgray]固体 items（每次消耗个数）[]").left().padTop(4.0F);
      body.row();
      body.add(itemsBox).left();
      body.row();
      if (cons != null && cons.has("items")) {
         for (JsonValue v = cons.get("items").child; v != null; v = v.next) {
            addResRow(itemsBox, items, "item", v.getString("item", ""), trimNum(v.getFloat("amount", 1.0F)), flush);
         }
      }
      body.add(consAddButton("+ 固体", () -> addResRow(itemsBox, items, "item", "", "", flush))).left().padLeft(4.0F).padTop(2.0F);
      body.row();

      Table liqBox = new Table();
      liqBox.left();
      body.add("[lightgray]液体 liquids（每秒×60）[]").left().padTop(4.0F);
      body.row();
      body.add(liqBox).left();
      body.row();
      Table gasBox = new Table();
      gasBox.left();
      if (cons != null && cons.has("liquids")) {
         for (JsonValue v = cons.get("liquids").child; v != null; v = v.next) {
            String n = v.getString("liquid", "");
            if (isGasLiquid(n)) {
               addResRow(gasBox, gases, "gas", n, trimNum(v.getFloat("amount", 0.5F)), flush);
            } else {
               addResRow(liqBox, liqs, "liquid", n, trimNum(v.getFloat("amount", 0.5F)), flush);
            }
         }
      } else if (cons != null && cons.has("liquid") && cons.get("liquid").isObject()) {
         JsonValue v = cons.get("liquid");
         String n = v.getString("liquid", "");
         addResRow(isGasLiquid(n) ? gasBox : liqBox, isGasLiquid(n) ? gases : liqs,
            isGasLiquid(n) ? "gas" : "liquid", n, trimNum(v.getFloat("amount", 0.5F)), flush);
      }
      body.add(consAddButton("+ 液体", () -> addResRow(liqBox, liqs, "liquid", "", "", flush))).left().padLeft(4.0F).padTop(2.0F);
      body.row();
      body.add("[lightgray]气体 gases（同属引擎 Liquid，只在这里分组）[]").left().padTop(4.0F);
      body.row();
      body.add(gasBox).left();
      body.row();
      body.add(consAddButton("+ 气体", () -> addResRow(gasBox, gases, "gas", "", "", flush))).left().padLeft(4.0F).padTop(2.0F);
      body.row();

      flush[0] = () -> flushFieldConsumes(powerF, items, liqs, gases);
      powerF.changed(() -> flush[0].run());

      final TextButton head = new TextButton("【消耗资源】固体 / 液体 / 气体 / 电力（展开）", Styles.flatBordert);
      head.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            body.visible = !body.visible;
            head.setText(body.visible ? "【消耗资源】固体 / 液体 / 气体 / 电力（收起）" : "【消耗资源】固体 / 液体 / 气体 / 电力（展开）");
         }
      });
      t.add(head).left().padTop(6.0F);
      t.row();
      t.add(body).left();
   }

   /** 资源行的「+ 添加」按钮（点击即加一行空名称，填名称后落盘）。 */
   private static TextButton consAddButton(String text, Runnable add) {
      TextButton b = new TextButton(text, Styles.defaultt);
      b.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            add.run();
         }
      });
      return b;
   }

   /** 一条资源行：名称 + 「选」+ 数量 + −/+ + 删；名称留空时该行不写。 */
   private static void addResRow(Table box, List<ResRow> list, String kind, String name, String amt, Runnable[] flush) {
      Table row = new Table();
      row.left();
      final ResRow r = new ResRow();
      r.kind = kind;
      r.name = new TextField(name);
      r.name.setMessageText("item".equals(kind) ? "物品名" : "液体/气体名");
      r.name.changed(() -> flush[0].run());
      r.amount = new TextField(amt);
      r.amount.setMessageText("数量");
      r.amount.changed(() -> flush[0].run());
      row.add(r.name).width(122.0F).height(30.0F).padRight(3.0F);
      // 「选」：复用参数页的内容名字选择器（原版 + 本工程 content 里的内容），只回名字，写进输入框
      TextButton pick = new TextButton("选", Styles.flatBordert);
      pick.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            ParamEditorUI.modStateRef = mod;
            ParamEditorUI.pickContentName("item".equals(kind) ? "items" : (kind.equals("gas") ? "gas" : "liquid"), s -> {
               r.name.setText(s);
               flush[0].run();
            });
         }
      });
      row.add(pick).width(42.0F).height(30.0F).padRight(4.0F);
      row.add(r.amount).width(64.0F).height(30.0F).padRight(4.0F);
      TextButton minus = new TextButton("−", Styles.defaultt);
      minus.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            r.bump(-1);
            flush[0].run();
         }
      });
      row.add(minus).width(34.0F).height(30.0F).padRight(2.0F);
      TextButton plus = new TextButton("+", Styles.defaultt);
      plus.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            r.bump(1);
            flush[0].run();
         }
      });
      row.add(plus).width(34.0F).height(30.0F).padRight(4.0F);
      TextButton del = new TextButton("删", Styles.defaultt);
      del.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent e, float x, float y) {
            list.remove(r);
            row.remove();
            flush[0].run();
         }
      });
      row.add(del).width(48.0F).height(30.0F);
      box.add(row).left().padBottom(2.0F);
      box.row();
      list.add(r);
   }

   /** 资源行状态：kind = item / liquid / gas。 */
   static final class ResRow {
      String kind;
      TextField name;
      TextField amount;

      float step() {
         return "item".equals(kind) ? 1.0F : 0.1F;
      }

      double value() {
         String s = amount.getText().trim();
         if (s.isEmpty()) {
            return "item".equals(kind) ? 1.0 : 0.1;
         }
         try {
            double d = Double.parseDouble(s);
            if (Double.isNaN(d) || Double.isInfinite(d) || d <= 0.0) {
               return "item".equals(kind) ? 1.0 : 0.1;
            }
            return d;
         } catch (Exception ignored) {
            return "item".equals(kind) ? 1.0 : 0.1;
         }
      }

      void bump(int dir) {
         double v = value() + step() * dir;
         v = Math.max(step(), v);
         amount.setText(trimNum((float) v));
      }
   }

   /** 把三组行写回 consumes（items / liquids / power）；没有任何资源时把空的 consumes 删掉。 */
   private static void flushFieldConsumes(TextField powerF, List<ResRow> items, List<ResRow> liqs, List<ResRow> gases) {
      if (root == null) {
         return;
      }
      JsonValue c = root.get("consumes");
      if (c == null || !c.isObject()) {
         c = new JsonValue(ValueType.object);
         root.remove("consumes");
         root.addChild("consumes", c);
      }

      c.remove("items");
      JsonValue itemsArr = new JsonValue(ValueType.array);
      for (ResRow r : items) {
         String n = r.name.getText().trim();
         if (n.isEmpty()) {
            continue;
         }
         JsonValue o = new JsonValue(ValueType.object);
         o.addChild("item", new JsonValue(n));
         o.addChild("amount", new JsonValue(r.value()));
         itemsArr.addChild(o);
      }
      if (itemsArr.child != null) {
         c.addChild("items", itemsArr);
      }

      c.remove("liquids");
      c.remove("liquid");
      JsonValue liqArr = new JsonValue(ValueType.array);
      for (ResRow r : liqs) {
         String n = r.name.getText().trim();
         if (n.isEmpty()) {
            continue;
         }
         JsonValue o = new JsonValue(ValueType.object);
         o.addChild("liquid", new JsonValue(n));
         o.addChild("amount", new JsonValue(r.value()));
         liqArr.addChild(o);
      }
      for (ResRow r : gases) {
         String n = r.name.getText().trim();
         if (n.isEmpty()) {
            continue;
         }
         JsonValue o = new JsonValue(ValueType.object);
         o.addChild("liquid", new JsonValue(n));
         o.addChild("amount", new JsonValue(r.value()));
         liqArr.addChild(o);
      }
      if (liqArr.child != null) {
         c.addChild("liquids", liqArr);
      }

      c.remove("power");
      String ps = powerF.getText().trim();
      if (!ps.isEmpty()) {
         try {
            if (ps.equalsIgnoreCase("false")) {
               c.addChild("power", new JsonValue(false));
            } else {
               double d = Double.parseDouble(ps);
               if (!Double.isNaN(d) && !Double.isInfinite(d) && d > 0.0) {
                  c.addChild("power", new JsonValue(d));
               }
            }
         } catch (Exception ignored) {
         }
      }

      if (c.child == null) {
         root.remove("consumes");
      }
   }

   /** 液体名是否属于「气体」（引擎里气体就是 gas=true 的 Liquid；查不到按液体处理）。 */
   static boolean isGasLiquid(String name) {
      try {
         mindustry.type.Liquid l = Vars.content.liquid(name);
         return l != null && l.gas;
      } catch (Throwable ignored) {
         return false;
      }
   }

   /** 数字转短字符串（2.02f 这种不出现长尾；整数不显示 .0）。 */
   static String trimNum(float v) {
      String s = String.format(java.util.Locale.US, "%.2f", v);
      while (s.contains(".") && s.endsWith("0")) {
         s = s.substring(0, s.length() - 1);
      }
      if (s.endsWith(".")) {
         s = s.substring(0, s.length() - 1);
      }
      return s;
   }


   /** 单位页：读单位本体上的场（abilities[] 里的 newtest.FieldAbility）。
    *  本体还没有能力记录时，退一步读 weapons[] 上遗留的老场（只用于显示/迁移，不再写回武器）。 */
   static Seq<FieldSpec> loadUnitBodyFieldSpecs() {
      Seq<FieldSpec> out = new Seq<>();
      if (root == null) {
         return out;
      }
      JsonValue ab = findUnitFieldAbility();
      if (ab != null) {
         addFieldSpecsFrom(out, ab);
         return out;
      }
      JsonValue weapons = root.get("weapons");
      if (weapons != null && weapons.isArray()) {
         for (JsonValue w = weapons.child; w != null; w = w.next) {
            addFieldSpecsFrom(out, w);
         }
      }
      return out;
   }

   /** fieldSpecs 数组优先；没有数组时按老单场字段回退（与武器页同规则）。 */
   static void addFieldSpecsFrom(Seq<FieldSpec> out, JsonValue node) {
      if (node == null) {
         return;
      }
      JsonValue arr = node.get("fieldSpecs");
      if (arr != null && arr.isArray()) {
         for (JsonValue v = arr.child; v != null; v = v.next) {
            FieldSpec f = FieldSpec.parse(v.asString());
            if (f != null && f.anyVisible()) out.add(f);
         }
         return;
      }
      FieldSpec legacy = FieldSpec.fromWeaponJson(node);
      if (legacy.anyEffect()) {
         out.add(legacy);
      }
   }

   /** 单位本体上的场域能力节点（abilities[] 中 type 含 FieldAbility 的那条）。 */
   static JsonValue findUnitFieldAbility() {
      if (root == null) {
         return null;
      }
      JsonValue arr = root.get("abilities");
      if (arr == null || !arr.isArray()) {
         return null;
      }
      for (JsonValue a = arr.child; a != null; a = a.next) {
         if (a.getString("type", "").contains("FieldAbility")) {
            return a;
         }
      }
      return null;
   }

   /** 把场写回单位本体：abilities[] 里维护一条 newtest.FieldAbility，并清掉武器上遗留的场域键
    *  （否则武器场和主体场会同时生效，护盾/治愈都会翻倍）。 */
   static void writeUnitBodyFields(Seq<FieldSpec> specs, boolean on) {
      if (root == null) {
         return;
      }
      JsonValue arr = root.get("abilities");
      if (arr == null || !arr.isArray()) {
         arr = new JsonValue(ValueType.array);
         root.remove("abilities");
         root.addChild("abilities", arr);
      }
      JsonValue ab = null;
      for (JsonValue a = arr.child; a != null; a = a.next) {
         if (a.getString("type", "").contains("FieldAbility")) {
            ab = a;
            break;
         }
      }
      if (ab == null) {
         ab = new JsonValue(ValueType.object);
         setField(ab, "type", "newtest.FieldAbility");
         arr.addChild(ab);
      }

      JsonValue specsArr = new JsonValue(ValueType.array);
      if (specs != null) {
         for (FieldSpec f : specs) {
            if (f != null) {
               specsArr.addChild(new JsonValue(f.encode()));
            }
         }
      }
      ab.remove("fieldSpecs");
      if (specsArr.child != null) {
         ab.addChild("fieldSpecs", specsArr);
      }
      setField(ab, "fieldSpecsSet", true);
      setField(ab, "enableField", on);

      clearWeaponFieldKeys();
   }

   /** 迁移收尾：武器节点上的场域字段全部移除（bullet / reload / 贴图等其它键一字不动）。 */
   static void clearWeaponFieldKeys() {
      JsonValue weapons = root == null ? null : root.get("weapons");
      if (weapons == null || !weapons.isArray()) {
         return;
      }
      String[] keys = {
         "fieldSpecs", "fieldSpecsSet", "fieldShape", "fieldSides", "fieldRadius", "fieldRotation",
         "enableShield", "enableHeal", "healPercent", "enableSpeed", "speedBoost", "enableStatus",
         "fieldStatus", "fieldStatusDuration", "fieldStatusTarget", "shieldHealth"
      };
      for (JsonValue w = weapons.child; w != null; w = w.next) {
         // 兵工厂武器不是场域载体，原样不动
         if (w.getString("type", "").contains("ArmoryWeapon")) {
            continue;
         }
         for (String k : keys) {
            w.remove(k);
         }
         if (w.getString("type", "").startsWith("newtest.FieldWeapon")) {
            w.remove("type");
         }
      }
   }

   /** 单位页：主体【场域】区（挂 UnitType.abilities，不占武器槽）。 */
   private static void renderUnitBodyField(Table host) {
      if (root == null) {
         return;
      }
      final Seq<FieldSpec> specs = loadUnitBodyFieldSpecs();
      JsonValue ab = findUnitFieldAbility();
      final boolean[] on = {ab != null ? ab.getBoolean("enableField", true) : specs.size > 0};
      Table box = new Table();
      box.left();
      box.add("[gold]主体 · 场域（挂在单位本体，不占武器、不影响射击）[]").left().padBottom(2.0F);
      box.row();

      // 老数据（场在武器节点上）：读进来了，但只有点「迁到主体」才真正改写 json
      if (ab == null && specs.size > 0) {
         box.add("[lightgray]这些场原来是挂在武器上的：点下面按钮迁到主体，保存后只保留主体这一份[]").left().padBottom(2.0F);
         box.row();
         TextButton migrate = new TextButton("迁到主体", Styles.flatBordert);
         migrate.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
               writeUnitBodyFields(specs, true);
               reopenKeepRoot = true;
               refreshAndReopen();
               Vars.ui.showInfoToast("场域已迁到主体（武器上不再生效），记得保存", 3.0F);
            }
         });
         box.add(migrate).left().width(120.0F).height(30.0F).padBottom(3.0F);
         box.row();
      }

      FieldEditorUI ed = new FieldEditorUI(new FieldEditorUI.Model() {
         @Override
         public Seq<FieldSpec> specs() {
            return specs;
         }

         @Override
         public boolean enabled() {
            return on[0];
         }

         @Override
         public void enabled(boolean v) {
            on[0] = v;
            writeUnitBodyFields(specs, on[0]);
            refreshFieldBox();
         }

         @Override
         public void changed() {
            if (specs.size > 0) on[0] = true;
            writeUnitBodyFields(specs, on[0]);
            refreshFieldBox();
         }

         @Override
         public float defaultRadiusTiles() {
            return 7.5F;   // 60px，与武器页场域一致
         }

         @Override
         public int defaultTarget() {
            return 1;      // 单位场默认作用单位
         }

         @Override
         public boolean previewsOnCanvas() {
            return false;
         }

         @Override
         public void fieldSelected(int index) {
            // 与引擎/尾焰按钮兼容：选场只清喷口选中状态（不动任何按钮代码与语义）。
            engSel = -1;
            refreshEnginePreview();
            // 单位场同样复用画布既有的四向箭头（移动偏移）和圆弧手柄（旋转多边形），不新建第二套按钮
            onFieldSelectionChanged();
            refreshFieldBox();
         }
      });
      unitFieldEditor = ed;
      unitFieldSpecs = specs;
      box.add(ed.table).left();
      host.add(box).left().padTop(6.0F);
      host.row();
   }
   private static void flushEnginePositions() {
      try {
         // 单位页：引擎/尾焰编辑结果在这里统一落盘（engines[] + engineSize/trailLength + 烘焙）
         if (folderName != null && folderName.contains("unit")) {
            applyEngineEdit();
         }
         if (bodyOffFld != null && Math.abs(bodyOffFld[0]) > 0.01F) {
            JsonValue var0 = root.get("weapons");
            if (var0 != null) {
               for (JsonValue var1 = var0.child; var1 != null; var1 = var1.next) {
                  var1.remove("y");
                  var1.addChild("y", new JsonValue((double)(var1.getFloat("y", 0.0F) + bodyOffFld[0])));
               }
            }

            bodyOffFld[0] = 0.0F;
         }
      } catch (Exception var2) {
      }
   }

   /** 把引擎/尾焰编辑结果写回 json：
    *  engines[] 逐条（原版真实读取的坐标/半径/旋转；尾焰＝其中最后一条圆点）+ trailLength / trailColor（原版 Trail 拖尾）；
    *  trailSprite（旧版把尾焰当贴图存的对象）在这里删除——原版不认这个字段；
    *  engineColor / engineColorInner 若曾被写成全透明（"00000000"），删掉回到原版默认（队伍色 / 白），
    *  否则 UnitEngine.draw 的两个脉冲圆在游戏里是隐形的——「半径/旋转怎么调都看不出」的根因之一；
    *  11/16 分贴图：引擎灯是静态灯（首条 radius 归零、写 RegionPart 引用独立灯贴图），尾焰是 UnitEngine 动态圆（保留 radius）；
    *  放缩经 RegionPart.xScl/yScl 落盘，工具字段 scale 移除，并用 .orig 恢复干净主体（无 .orig 则程序化去烘焙焰）。 */
   private static void applyEngineEdit() {
      try {
         JsonValue varArr = root.get("engines");
         if (varArr != null && varArr.isArray()) {
            normalizeEngineAndTrail(varArr, root);   // 落盘前先把【灯 / 外圈 / 内芯】三条规整到位
         }
         int varCount = 0;
         if (varArr != null && varArr.isArray()) {
            for (JsonValue varE = varArr.child; varE != null; varE = varE.next) {
               varCount++;
            }
         }
         if (root.getBoolean("lowAltitude", false) && root.getBoolean("flying", false)) {
            // 11/16 陆空单位不要拖尾特效：trailLength / trailColor / trailScl 三个字段整删除。
            // 原版 UnitType.init 只在 trailLength>0 时才建 Trail，删掉即无带状拖尾；留着 10 会一直画。
            root.remove("trailLength");
            root.remove("trailColor");
            root.remove("trailScl");
         } else {
            int varTl = (int)Math.round(engEditTrail[0]);
            root.remove("trailLength");
            if (varTl > 0) {
               root.addChild("trailLength", new JsonValue((long)varTl));
            }
            if (engTrailColorHex.isEmpty()) {
               root.remove("trailColor");
            } else {
               setField(root, "trailColor", engTrailColorHex);
            }
         }
         // 旧版「尾焰=贴图对象」留下的 trailSprite 必须清掉（原版不认，且会把编辑器内容带歪）
         root.remove("trailSprite");
         clearTransparentEngineColor("engineColor");
         // 11/20 同心：内芯改由 engines[2] 独立记录画。type 级亮芯必须全透明——
         // 原版那圈亮芯永远偏移 外圈/4，留着就会与同心内芯叠成"破圆"（编辑器同心、游戏里偏心就是它）。
         if (varCount >= 3) {
            setField(root, "engineColorInner", HIDDEN_INNER_CORE);
         } else {
            clearTransparentEngineColor("engineColorInner");
         }
         if (varCount > 0) {
            // 11/15 夜·第四轮：engines[] 已由编辑器完整接管 ⇒ 必须把原版的"隐式引擎"关掉。
            // 原版 UnitType.init（第 788–790 行）只要 engineSize>0 就额外补一条 (0, -engineOffset, engineSize, -90)，
            // 这条引擎不在编辑器里出现、也改不动 —— 编辑器里把尾焰挪走，游戏里那团火仍留在机尾原位，
            // 就是「尾焰和引擎分不开」的根因。这里写 0（不能删字段：删掉后默认值还是 2.5，照样会补）。
            float varSizeOld = root.getFloat("engineSize", 2.5F);
            root.remove("engineSize");
            root.addChild("engineSize", new JsonValue((double)engSavedEngineSize(varCount, varSizeOld)));
         }
         if (varCount > 0) {
            // 引擎灯是静态灯（首条 radius 归零、不画动态火焰），尾焰是 UnitEngine 动态圆（保留 radius）。
            zeroLampFlame(root);
            // 引擎灯作为主体的独立 newtest.LampPart 写进 parts（含 xScl/yScl＝灯放缩），运行时由灯层独立绘制。
            writeEngineParts();
            // 放缩已进入 LampPart，移除引擎记录里的工具字段 scale，避免 UnitEngine 未知字段告警。
            stripLampScaleField(root);
            // 主体去烘焙：有 .orig 用 .orig 恢复；没有 .orig 则程序化清除主体里烘焙的极小橙焰。
            int varRestored = restoreUnitBodyFromOrig();
            if (varRestored == 0) {
               stripBakedEngineFlame();
            }
         }
      } catch (Throwable var0) {
         arc.util.Log.err("[applyEngineEdit] " + var0);
      }
   }

   /** 全透明的引擎火焰色 = 旧版用来"隐藏原版圆点"的补丁值；删掉它才回到原版默认（队伍色 / 白）。 */
   private static void clearTransparentEngineColor(String var0) {
      String var1 = root.getString(var0, "").trim();
      if (var1.isEmpty() || var1.equalsIgnoreCase("00000000") || var1.equalsIgnoreCase("0")) {
         root.remove(var0);
      }
   }

   private static void autoLaserType() {
      boolean var0 = root.get("hitBoxX") != null || root.get("hitBoxY") != null;
      String var1 = root.getString("type", "");
      if (!var1.equals("newtest.HealLaserBulletType")) {
         // 12/3：无碰撞箱时切到自绘瞬时光束类（原版 LaserBulletType.draw L107 有一笔
         //   不设颜色/线宽的残留线，白色且粗细不可控，是「莫名其妙一条白杠」的根因）。
         String var2 = var0 ? "newtest.LaserHitBoxBulletType" : "newtest.CoreLaserShotBulletType";
         if (!var2.equals(var1)) {
            root.remove("type");
            root.addChild("type", new JsonValue(var2));
         }
      }
   }

   private static void save() {
      try {
         // 12/3：原版持续激光只要写了内渐变色标，保存时就换成带渐变渲染的类（判伤语义不变）
         autoGradientType();
         String var0 = root.getString("type", "");
         if (var0.equals("LaserBulletType") || var0.equals("newtest.LaserHitBoxBulletType")
            || var0.equals("newtest.CoreLaserShotBulletType")) {
            autoLaserType();
         }

         if (var0.contains("BulletType")) {
            try {
               root.remove("engineOffset");
            } catch (Throwable var2) {
            }
         }

         flushEnginePositions();
         // 12/1(3)：先由单张弹药表 ammoRows 派生引擎三张键表，再落「数量」到武器节点。
         compileAmmoRows();
         // 11/30：弹药表的「数量」（1 个资源给多少发）在写盘前落到借用该弹药的武器节点，编译进 animSpec。
         syncAmmoShotsToWeapons();
         // 12/1(4)：同资源多弹药的使用方式（依次/同时/随机）一并编译进武器节点。
         syncAmmoVariantBullets();
         // 11/16 用户定性：保存不再改写主体贴图 = 保存不再动「图标」（方块的图标就是它的主体 png，
         // 每次保存重写会让图标每次都变）。11/16 夜连打包/同步的兜底自动烘焙也删除（refreshAllTexBakes
         // 不再从 ModMaker.packDir 调用），主体 png 只由用户在画布里保存/导入时决定。
         // 11/7 多武器：texLayers / texWeapons 都是编辑器字段，引擎会忽略；真正被运行时读取的是 animSpec。
         // 有启用的层武器或不绑定分贴图的独立武器列表时，保存即编译 animSpec 并切到对应运行时类
         // （ItemTurret→TurretBarrel / PowerTurret→TurretPowerBarrel / LaserTurret→TurretLaserBarrel），
         // 不必等打包兜底；两者都没有时完全不碰写入链，旧内容保持原样。
         // 11/7：内建分贴图（底座/炮管/镜像）也必须编译 animSpec —— 它们的层级可被用户改，
         // 运行时只有读 spec 才知道该按哪个数值绘制；否则「层级框能改但进图没反应」。
         // 11/13 例外：水导管的 10 张瓦片是引擎原生槽位（Conduit 按文件名自动加载，不读 spec），
         // 只为它们编译 spec 会把 animSpec/animBaseType 塞进一个「引擎不认识的 Conduit 类」⇒ 脏字段，
         // 因此这类内容在下面跳过 writeAnimSpec（判定见 isConduitOnlyBuiltin）。
         // 12/1(9)：只配了弹药表、没有任何分贴图/层武器的炮塔也必须切到运行时类 ——
         // 否则 json 的 type 仍是原版 ItemTurret，表字段被当未知键跳过，整张表在游玩里完全不生效。
         JsonValue tableBullets = root.get("ammoTableBullets");
         boolean hasAmmoTable = tableBullets != null && tableBullets.child != null;
         if (hasEnabledLayerWeapon(root) || hasWeaponList(root) || hasManagedBuiltin(root) || hasAmmoTable) {
            try {
               if (!isConduitOnlyBuiltin(root)) {
                  AnimEditUI.writeAnimSpec(mod, file, root);
               }
            } catch (Throwable e) {
               // 12/2：以前这里是 catch (Throwable ignored) —— 一旦编译抛异常，animSpec 保持旧值且毫无提示，
               // 表现就是「武器/开火点参数保存了但游玩里没生效」。现在留日志 + 提示，便于当场定位。
               arc.util.Log.err("[save] animSpec 编译失败，本次武器/开火点参数可能未写入：" + e);
               Vars.ui.showInfoToast("animSpec 编译失败（武器/开火点可能未生效）: " + e, 3.0F);
            }
            // 12/2 兜底：编译失败或被跳过时，开火点四键仍按 texLayers 定点写回 spec，保证游玩与编辑器同源。
            try { syncFirePointsToSpec(root); } catch (Throwable ignored) {}
         } else {
            // 11/7 再扩：删光所有武器后不留无主的子弹对象；animSpec 属于多贴图动画链，此处不动。
            while (root.get("weaponBullets") != null) root.remove("weaponBullets");
         }
         // 11/7 旧版方块碰撞箱写的是 root.hitSize —— Block 类根本没有这个字段（方块真实占地是 size），
         // 游戏会静默忽略它，项目自检也会报"该字段在 Block 上不存在"。碰撞箱已改绑 size，这里顺手清掉遗留值。
         // 只限方块/炮塔（blocks 目录）：units 的 hitSize 是引擎真实字段（单位碰撞体），绝不能删。
         if (isBlockContent() && root.get("hitSize") != null) {
            root.remove("hitSize");
         }
         // 11/25 经济系列：保存时按最新配方重建工厂的「液态显示」层
         // （参数页改了消耗/产出液体后，保存这一下就把 DrawLiquidTile 层对齐，不必再开一次内容）。
         // 11/26 按「显示液体」开关处理：关 = 摘掉液体层，开 = 按最新配方重建。
         try {
            LiquidDisplayFix.ensure(root, LiquidDisplayFix.isEnabled(ModManager.projectRoot(mod), contentName()));
         } catch (Throwable ignored) {
         }
         Files.write(file, jsonForWrite().getBytes(StandardCharsets.UTF_8));
         ContentJson.cleanNumTree(root); baselineJson = root.toJson(OutputType.json);
         syncStandaloneBullet();
         if (onSaved != null) {
            onSaved.run();
         }
      } catch (Exception var3) {
         Vars.ui.showInfoToast("失败: " + var3, 2.0F);
      }
   }

   private static void syncStandaloneBullet() {
      try {
         Path var0 = file.toAbsolutePath().normalize();
         Path var1 = ModManager.projectRoot(mod);
         if (var1 == null) {
            return;
         }

         Path var2 = var1.resolve("moddata").resolve("bullets").toAbsolutePath().normalize();
         if (!var0.startsWith(var2)) {
            return;
         }

         String var3 = file.getFileName().toString();
         if (var3.endsWith(".json")) {
            var3 = var3.substring(0, var3.length() - 5);
         }

         if (var3.isEmpty()) {
            return;
         }

         ArrayList<String> updated = AmmoEditorUI.syncBulletData(var1, var3, root, mod);
         // 12/3(20)：覆盖清单记进「消息测试」（MakerUI 新增按钮），不再直接弹窗；退出重进就消失
         AmmoEditorUI.pushBulletSyncReport(updated);
         // 12/3(18b)：工程 json 同步完还要把 mods 里那份 jar 重打一遍（否则重启游戏后
         //   引用这颗弹药的单位/炮塔仍是旧参数，表现就是「保存了没生效」）。
         //   syncToMods = 不生成备份的轻量重打包，失败静默，与改物品/液体颜色的处理一致。
         try {
            ModMaker.syncToMods(mod);
         } catch (Throwable ignoredRepack) {
         }
      } catch (Exception var4) {
      }
   }

   private static void refreshAndReopen() {
      Runnable var0 = onSaved;
      resetDrillMiningState();   // 11/8：先停挖掘动画定时器，dialog.hide() 会销毁画布 actor
      dialog.hide();
      show(file, mod, folderName, var0);
   }

   // 原地刷新多贴图区：只重建顶部合成预览 prevBox 与参数区 lyrBox，不 hide/reopen dialog。
   // 11/6 重写（针对"删除干净后点 + 仍不刷新"）：
   // ① 改为【同步】重建——不再依赖 Core.app.post（个别 arc 版本/场景下 post 不触发会导致整段不执行，
   //    表现为"点了+毫无反应、也无报错"）；同步 clear+重加 + invalidateHierarchy 是 scene2d 标准写法，
   //    重排发生在本帧 act 阶段，安全。
   // ② 画布/参数区各自独立 try；异常会弹 toast（不再静默吞掉），便于定位真正报错点。
   // ③ 重建后从 lyrBox/prevBox 一路 invalidateHierarchy 到 stage 根，强制 ScrollPane 重测内容高度。
   private static void refreshLayers() {
      // 画布与参数区各自独立 try：任一处异常只影响那一处，并弹 toast 暴露真正报错点（不再静默）。
      if (lyrBox != null) {
         try {
            lyrBox.clear();
            renderTexLayers(lyrBox);
         } catch (Throwable e) {
            Vars.ui.showInfoToast("参数区重建异常: " + e, 3.0F);
         }
      }
      if (prevBox != null) {
         try {
            prevBox.clear();
            renderTexLayerPreview(prevBox);
         } catch (Throwable e) {
            Vars.ui.showInfoToast("画布重建异常: " + e, 3.0F);
         }
      }
      // 本帧先把整条布局链标脏（含依赖的父表 var5 / ScrollPane / 对话框），确保下一帧重排能拿到最新内容高度。
      try {
         if (lyrBox != null) lyrBox.invalidateHierarchy();
         if (prevBox != null) prevBox.invalidateHierarchy();
         if (scroller != null) scroller.invalidate();
      } catch (Throwable ignored) {}
      // 下一帧强制 ScrollPane 立即重算内容尺寸并重绘：兜底个别 arc 版本"clear+rebuild 后 ScrollPane 首帧不重排 /
      // 新增行被压在旧尺寸外不显示"。同时把整棵 scene 根一并失效，确保任何依赖该内容的部件都重排。
      try {
         Core.app.post(() -> {
            try {
               if (lyrBox != null) lyrBox.invalidateHierarchy();
               if (prevBox != null) prevBox.invalidateHierarchy();
               if (scroller != null) {
                  scroller.invalidate();
                  scroller.validate(); // 立即按最新内容尺寸重排（含重新测量滚动范围），新增行必定进入可见区
               }
               if (Core.scene != null && Core.scene.root != null) {
                  Core.scene.root.invalidateHierarchy();
               }
            } catch (Throwable ignored) {}
         });
      } catch (Throwable ignored) {}
   }

   // 原地刷新炮塔底座行（导入/生成底座后只在底座容器内重建，不重开整页 → 画布/层位置不重置）
   private static void refreshBaseRow() {
      try {
         if (baseRowBox != null) { baseRowBox.clear(); renderBaseRow(baseRowBox); baseRowBox.invalidateHierarchy(); }
         refreshLayers();
      } catch (Throwable e) {
      }
   }

   private static void confirmExit() {
      resetDrillMiningState();   // 11/8：退出前停挖掘动画定时器，避免引用已销毁的画布 actor
      try {
         ContentJson.cleanNumTree(root); if (root.toJson(OutputType.json).equals(baselineJson)) {
            dialog.hide();
            ContentUI.showDialog();   // 返回时重新显示被隐藏的内容库浏览器
            return;
         }
      } catch (Throwable var1) {
      }

      BaseDialog var0 = new BaseDialog("是否保存修改？");
      var0.cont.add("返回前是否保存本次修改？").pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "保存并返回", "Save & Back", () -> {
         save();
         var0.hide();
         dialog.hide();
         ContentUI.showDialog();   // 返回时重新显示被隐藏的内容库浏览器
      }, 145.0F, 48.0F).pad(8.0F);
      B.button(var0.cont, "不保存返回", "Discard", () -> {
         var0.hide();
         dialog.hide();
         ContentUI.showDialog();   // 返回时重新显示被隐藏的内容库浏览器
      }, 145.0F, 48.0F).pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "取消", "Cancel", () -> var0.hide(), 100.0F, 48.0F).pad(8.0F);
      var0.show();
   }
}






