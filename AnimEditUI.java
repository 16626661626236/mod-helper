package newtest;

import arc.Core;
import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.scene.event.ClickListener;
import arc.scene.event.InputEvent;
import arc.scene.event.Touchable;
import arc.scene.ui.Button;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.Slider;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Stack;
import arc.scene.ui.layout.Table;
import arc.util.Align;
import arc.util.Scaling;
import arc.util.Timer;
import arc.util.Timer.Task;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonWriter;
import arc.util.serialization.JsonWriter.OutputType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

/**
 * 贴图音频动画（AnimEditUI）。
 *
 * 动画 = 贴图（多图层）的移动/缩放/旋转 + 时间变化（匀速 = 速度参数；变速 = 加速度参数），
 * 帧为时间采样点（帧数编辑常驻于播放控制列，2~120）。
 *
 * 传送带模式（当前实现）：
 *   - 初始贴图不是整格，而是 4 条条纹单元（32x8，<名>-stripe0~3.png）上下拼接成 32x32；
 *   - 动画 = 条纹整体平移：位移 = 速度vx x 帧 + 1/2 x 加速度ax x 帧^2（ax=0 即匀速）；
 *   - 游戏内传送带固定 4 相位帧，保存时自动生成 20 格（5 种连接形态 x 4 帧），
 *     5 种形态几何从原版保留，条纹内容由单元拼接 + 平移算出；
 *   - 帧设置默认隐藏，可打开查看/修改采样帧数（游戏固定 4，帧数影响采样密度说明文案）。
 * 钻头模式：3 部件（基座/旋转件/顶部）列表编辑 + 旋转预览（旋转件绕中心旋转）。
 *
 * 输出落地：帧贴图序列（本轮）→ sprites/blocks/；游戏脚本输出后续补。
 */
public class AnimEditUI {
   /**
    * 11/12 经济系列：只有「帧图型传送带」(Conveyor / ArmoredConveyor，regions[5][4] 由
    * ContentRegions 按 &lt;name&gt;-r-c 加载) 才走 20 格帧动画；StackConveyor 是
    * 状态贴图型（-0/-1/-2/-edge/-stack），不能生成帧图，否则白做 20 张且界面错位。
    */
   public static boolean isFrameConveyor(String type) {
      if (type == null) return false;
      String t = type.trim();
      int dot = t.lastIndexOf('.');
      if (dot >= 0) t = t.substring(dot + 1);
      return t.equals("Conveyor") || t.equals("ArmoredConveyor");
   }

   public static boolean canShow(Path jsonFile) {
      String t = readType(jsonFile);
      return t != null && (isFrameConveyor(t) || t.equals("Drill"));
   }

   public static void show(ModState mod, Path jsonFile) {
      String type = readType(jsonFile);
      if (type == null) {
         Vars.ui.showInfoToast("无法识别方块类型（json 无 type 字段）", 2.0F);
         return;
      }
      ensureVanillaSprites(mod, jsonFile);
      if (type.equals("Drill")) {
         showDrill(mod, jsonFile);
      } else if (isFrameConveyor(type)) {
         Vars.ui.showInfoToast("传送带动画已内嵌在“贴图音频动画”界面（与图画编辑同级）", 2.0F);
      } else {
         Vars.ui.showInfoToast("该类型暂无动画编辑支持（传送带/钻头可用）", 2.0F);
      }
   }

   public static boolean isDrill(Path jsonFile) {
      return "Drill".equals(readType(jsonFile));
   }

   // ------------------------------------------------------------------
   // 原版贴图自动补全：模板本来就存在，无需手动导入
   // 传送带 = 4 条条纹单元（8x32 竖条，从原版钛传送带"直线形态帧0"沿 X 方向裁剪）+ 20 格帧贴图
   // ------------------------------------------------------------------
   public static void ensureVanillaSprites(ModState mod, Path jsonFile) {
      String type = readType(jsonFile);
      if (type == null) {
         return;
      }
      String name = baseName(jsonFile);
      Path dir = blockSprites(mod);
      try {
         Files.createDirectories(dir);
      } catch (Exception e) {
         return;
      }
      if (isFrameConveyor(type)) {
         boolean stripesChanged = false;
         Pixmap vanilla = PaintUI.vanillaPixmap("titanium-conveyor-0-0");
         if (vanilla != null && vanilla.getWidth() == 32 && vanilla.getHeight() == 32) {
            for (int s = 0; s < 4; s++) {
               Path sp = dir.resolve(name + "-stripe" + s + ".png");
               // 竖条单元 8x32（沿 X 方向切，保留完整竖纹）。
               // 11/11：只在缺失时生成，不再因尺寸不符而覆盖 —— 旧逻辑会把用户画好的
               // 条纹（保存时可能被旧画布导出成 96x96）直接抹回原版图，表现为「条纹编辑后没有用」；
               // 尺寸不符的既有条纹由 generateConveyorFrames 内的等比重采样兜底。
               boolean need = !Files.isRegularFile(sp);
               if (!need) {
                  // 已存在但尺寸不是 8x32（旧画布 bug 导出成 96x96 等）：原地重采样归一化，
                  // 保留用户画的内容，同时触发下方帧重算
                  try {
                     Pixmap oldU = PixmapIO.readPNG(new Fi(sp.toFile()));
                     if (oldU.getWidth() != 8 || oldU.getHeight() != 32) {
                        Pixmap unit = new Pixmap(8, 32);
                        for (int y = 0; y < 32; y++) {
                           for (int x = 0; x < 8; x++) {
                              unit.set(x, y, oldU.get(x * oldU.getWidth() / 8, y * oldU.getHeight() / 32));
                           }
                        }
                        PixmapIO.writePng(new Fi(sp.toFile()), unit);
                        unit.dispose();
                        stripesChanged = true;
                     }
                     oldU.dispose();
                  } catch (Exception e) {
                  }
               }
               if (need) {
                  Pixmap unit = new Pixmap(8, 32);
                  for (int y = 0; y < 32; y++) {
                     for (int x = 0; x < 8; x++) {
                        unit.set(x, y, vanilla.get(s * 8 + x, y));
                     }
                  }
                  try {
                     PixmapIO.writePng(new Fi(sp.toFile()), unit);
                  } catch (Exception e) {
                  }
                  unit.dispose();
                  stripesChanged = true;
               }
            }
            vanilla.dispose();
         }
         // 20 格帧贴图：缺失，或尺寸与当前占地不符时生成（占地变大后旧的小图必须重算，否则游戏内显示旧内容）
         int N = currentSize(jsonFile);
         int dim = N * 32;
         boolean anyMissing = false;
         for (int r = 0; r < 5; r++) {
            for (int c = 0; c < 4; c++) {
               Path fp = dir.resolve(name + "-" + r + "-" + c + ".png");
               if (!Files.isRegularFile(fp)) {
                  anyMissing = true;
               } else {
                  try {
                     Pixmap p = PixmapIO.readPNG(new Fi(fp.toFile()));
                     if (p.getWidth() != dim || p.getHeight() != dim) anyMissing = true;
                     p.dispose();
                  } catch (Exception e) {
                     anyMissing = true;
                  }
               }
            }
         }
         if (anyMissing || stripesChanged) {
            JsonValue ap = readAnimParams(mod, jsonFile);
            float ev = ap != null ? ap.getFloat("vx", 4.0F) : 4.0F;
            float ea = ap != null ? ap.getFloat("ax", 0.0F) : 0.0F;
            generateConveyorFrames(mod, jsonFile, ev, ea);
         }
      } else if (type.equals("Drill")) {
         if (!Files.isRegularFile(dir.resolve(name + ".png"))) {
            PaintUI.importVanillaToProject("mechanical-drill", mod, -1, -1, "blocks", name);
         }
         if (!Files.isRegularFile(dir.resolve(name + "-rotator.png"))) {
            PaintUI.importVanillaToProject("mechanical-drill-rotator", mod, -1, -1, "blocks", name + "-rotator");
         }
         if (!Files.isRegularFile(dir.resolve(name + "-top.png"))) {
            PaintUI.importVanillaToProject("mechanical-drill-top", mod, -1, -1, "blocks", name + "-top");
         }
      }
   }

   // ------------------------------------------------------------------
   // 传送带帧贴图生成：4 条条纹单元拼接 → 按时间参数平移 → 与 5 种形态形状合成 → 写 20 格
   // vx = 位移速度 px/帧；ax = 加速度 px/帧²（帧 f 位移 = vx*f + 0.5*ax*f*f）
   // 返回生成格数；0 = 条纹单元缺失或尺寸不对
   // ------------------------------------------------------------------
   public static int generateConveyorFrames(ModState mod, Path jsonFile, float vx, float ax) {
      String name = baseName(jsonFile);
      Path dir = blockSprites(mod);
      Pixmap base = new Pixmap(32, 32);
      for (int s = 0; s < 4; s++) {
         Path sp = dir.resolve(name + "-stripe" + s + ".png");
         if (!Files.isRegularFile(sp)) {
            base.dispose();
            return 0;
         }
         Pixmap unit = PixmapIO.readPNG(new Fi(sp.toFile()));
         if (unit.getWidth() != 8 || unit.getHeight() != 32) {
            // 11/11：尺寸不符不再整体失败（旧逻辑直接 return 0，帧贴图永不更新），
            // 而是最近邻重采样到 8x32 后继续（内容保留，条纹编辑因此总是生效）
            Pixmap scaled = new Pixmap(8, 32);
            for (int y = 0; y < 32; y++) {
               for (int x = 0; x < 8; x++) {
                  scaled.set(x, y, unit.get(x * unit.getWidth() / 8, y * unit.getHeight() / 32));
               }
            }
            unit.dispose();
            unit = scaled;
         }
         for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 8; x++) {
               base.set(s * 8 + x, y, unit.get(x, y));
            }
         }
         unit.dispose();
      }
      // 4 相位位移量（条纹沿路径移动 shift px；直带上 = 右移 mod 32，周期 32px）
      float[] shifts = new float[4];
      for (int f = 0; f < 4; f++) {
         shifts[f] = vx * f + 0.5F * ax * f * f;
      }
      int done = 0;
      int N = currentSize(jsonFile);            // 占地格数（1×1 / 2×2 / 3×3 / ...），默认 1
      int cell = 32;
      int dim = N * cell;
      JsonValue layers = readContentTexLayers(jsonFile);
      for (int r = 0; r < 5; r++) {
         // 11/11 修复转弯：原版传送带精灵是整块不透明底板（底板+轨道+弯道几何），
         // 旧逻辑用 alpha 做遮罩等于没有遮罩 → 5 种形状全部被铺成直条纹，拐角/道岔不弯。
         // 改用「帧间差分」：取该形状的 4 相位原版帧，只有动带（条纹带）经过的像素在帧间
         // 有色差 → 以此定位带面：带面像素用用户条纹帧，底板/轨道像素保留原版帧 0
         // （弯道、轨道、阴影几何完整保留，条纹只出现在带面上）。
         Pixmap[] vs = new Pixmap[4];
         for (int k = 0; k < 4; k++) {
            vs[k] = PaintUI.vanillaPixmap("titanium-conveyor-" + r + "-" + k);
         }
         for (int c = 0; c < 4; c++) {
            Pixmap tile = new Pixmap(cell, cell);   // 单格（1×1 传送带）帧：条纹 + 动带遮罩 + 合成层
            compositeBand(tile, base, shifts[c], vs, cell, r);
            // 多贴图（合成层）：把 texLayers 各层按参数叠加到每帧（层相对帧中心静态，不随条纹平移）
            if (layers != null && layers.size > 0) {
               for (JsonValue lv : layers) {
                  String nm = lv.getString("name", "");
                  if (nm.isEmpty()) {
                     continue;
                  }
                  Path lp = dir.resolve(nm + ".png");
                  if (!Files.isRegularFile(lp)) {
                     continue;
                  }
                  try {
                     Pixmap lpix = PixmapIO.readPNG(new Fi(lp.toFile()));
                     ContentPreviewUI.layerOver(tile, lpix, lv.getFloat("x", 0.0F), lv.getFloat("y", 0.0F), lv.getFloat("sx", 1.0F), lv.getFloat("sy", 1.0F), lv.getFloat("rot", 0.0F), lv.getFloat("alpha", 1.0F));
                     lpix.dispose();
                  } catch (Throwable e) {
                  }
               }
            }
            // 按占地 N×N 平铺成整块贴图：= N² 个 1×1 传送带拼成一块，仅贴图放大、功能一致
            Pixmap out = new Pixmap(dim, dim);
            for (int ty = 0; ty < N; ty++) {
               for (int tx = 0; tx < N; tx++) {
                  for (int y = 0; y < cell; y++) {
                     for (int x = 0; x < cell; x++) {
                        out.set(tx * cell + x, ty * cell + y, tile.get(x, y));
                     }
                  }
               }
            }
            PixmapIO.writePng(new Fi(dir.resolve(name + "-" + r + "-" + c + ".png").toFile()), out);
            out.dispose();
            tile.dispose();
            done++;
         }
         for (int k = 0; k < 4; k++) {
            if (vs[k] != null) vs[k].dispose();
         }
      }
      // 主贴图 name.png（N×N 平铺）：保证不同占地下区块主 region 尺寸正确，且「编辑主体贴图」有目标
      Pixmap mainOut = new Pixmap(dim, dim);
      for (int ty = 0; ty < N; ty++) {
         for (int tx = 0; tx < N; tx++) {
            for (int y = 0; y < cell; y++) {
               for (int x = 0; x < cell; x++) {
                  mainOut.set(tx * cell + x, ty * cell + y, base.get(x, y));
               }
            }
         }
      }
      PixmapIO.writePng(new Fi(dir.resolve(name + ".png").toFile()), mainOut);
      mainOut.dispose();
      base.dispose();
      return done;
   }

   // 动带合成 v12（编辑器预览与 20 格帧生成共用）：
   // 1) band 掩码：用该形状原版 4 相位帧的「帧间差分」定位真正运动的像素 ——
   //    静态的路径阴影/底板/轨道不入掩码，完整保留；
   // 2) band 像素 = 用户条纹沿路径采样，且采样行钳制在条纹带面行（原版直带布局 4..27 行），
   //    非 band 像素 = 原版帧 0（几何静止，与原版行为一致）；
   // 3) 拐角形状（shape==1，原版入口=上边、出口=右边）：按「匀速物理弧长 (u,w) 映射」把条纹
   //    弯到路径上 —— 竖臂/弧段/横臂统一按 u = cell·s/Lphys 采样（s=沿路径物理弧长，
   //    Lphys = 2·(hc-R) + πR/2），带面纹理速度沿路径处处一致，无弧段局部加速/密度跳变；
   //    整格仅均匀拉伸 cell/Lphys≈1.057 倍；出口 s=Lphys → u=cell，与相邻直带相位无缝衔接；
   //    w=横向偏移（右为正），stripe 列 = u-shift、行 = w+16 钳制带面行。
   //    接缝验证（离线三格场景）：上邻朝下直带 ↔ 拐角竖臂、拐角横臂 ↔ 右邻朝右直带均连续。
   //    （v3 的 50% 混合有静态残影；v5 流向场噪声漩涡；v9/v12 对形状 0/2/3/4 均为水平平移，
   //     与原版逐块逆向结果一致：原版形状 0-3 带面均为纯水平平移，形状 4 混合变形近似水平。）
   // vs 为原版 4 帧数组；任一帧缺失或尺寸不符时退化为整格铺条纹（旧行为）。
   private static void compositeBand(Pixmap tile, Pixmap stripeBase, float shift, Pixmap[] vs, int cell, int shape) {
      boolean van = true;
      for (int k = 0; k < 4; k++) {
         if (vs[k] == null || vs[k].getWidth() != cell || vs[k].getHeight() != cell) van = false;
      }
      if (!van) {
         int sh = Math.floorMod(Math.round(shift), cell);
         for (int y = 0; y < cell; y++) {
            for (int x = 0; x < cell; x++) {
               tile.set(x, y, stripeBase.get(Math.floorMod(x - sh, cell), y));
            }
         }
         return;
      }
      // 1) band 掩码（帧间差分）
      boolean[][] band = new boolean[cell][cell];
      for (int y = 0; y < cell; y++) {
         for (int x = 0; x < cell; x++) {
            int bc = vs[0].get(x, y);
            if ((bc & 0xff) == 0) continue;
            boolean b = false;
            for (int k = 1; k < 4; k++) {
               int kc = vs[k].get(x, y);
               if ((kc & 0xff) != (bc & 0xff)) {
                  b = true;
                  break;
               }
               int d = Math.abs((kc >>> 24 & 0xff) - (bc >>> 24 & 0xff))
                     + Math.abs((kc >>> 16 & 0xff) - (bc >>> 16 & 0xff))
                     + Math.abs((kc >>> 8 & 0xff) - (bc >>> 8 & 0xff));
               if (d > 60) {
                  b = true;
                  break;
               }
            }
            band[y][x] = b;
         }
      }
      // 2) 合成：band = 条纹沿路径采样（拐角走 (u,w) 弯曲映射，其余水平平移）；非 band = 原版帧 0
      int sh = Math.floorMod(Math.round(shift), cell);
      int by0 = 4, nb = cell - 8;   // 原版直带布局：0-3 / 28-31 为轨道行，带面行 4..27
      if (nb <= 0) {
         by0 = 0;
         nb = cell;
      }
      // 拐角路径参数（原版形状 1：入口=上边中心向下，出口=右边中心向右）
      // 弯道半径 = 带面半宽 nb/2（32px 时 = 12）——几何上唯一自洽的圆弯：
      // 圆心 (caX,caY) = (27.5,3.5) 恰好落在「内折角」——带面内侧两边 x=27.5 与 y=3.5
      // （像素边界）的交点，条纹在弧区变成绕内折角的同心弧（用户 11/11 要求）。
      // v18 关键修正（11/11 深夜）：带面中心必须用 fc = hc-0.5 = 15.5（直带带面行 4..27
      // 的几何中心在两像素之间），圆心/半径/横向偏移全部以像素边界坐标定义 ——
      // 旧代码用 w = 16-x、圆心 (28,4)，整个拐角带面比直带偏移半像素且窄 1 列，
      // 接缝处条纹采样错 1 行 → 波峰全线错位、波纹碎裂（= 用户反复看到的"隔阂"）。
      // 修正后离线验证：入口/出口接缝波峰位置与直带逐像素连续（相位步进 +1，与
      // 直带内部相邻像素一致），弧区切线方向与两臂一致。
      int hc = cell / 2;
      int rr = nb / 2;                                        // 弯道半径 = 带面半宽
      boolean corner = shape == 1 && rr > 0 && hc - rr >= 0;
      double fc = hc - 0.5;                                   // 带面中心（像素边界坐标）
      double larm = fc - rr;                                  // 直臂物理长度（入口边→弧起点）
      double lphys = 2.0 * larm + Math.PI * rr / 2.0;         // 路径总物理弧长
      double caX = fc + rr, caY = fc - rr;                    // 圆心（内折角）
      // 1.5) 掩码补缺：帧差掩码会漏掉原版烘焙在带面内部的静态裂纹/折痕装饰 ——
      //      游戏里表现为拐角处出现"缺口：条纹被遮盖、只剩底板色"。用几何带面补齐：
      //      拐角按路径横向偏移 w∈[-半宽,半宽)（与直带带面行 4..27 同构）；
      //      其余形状按水平带面行 by0..by0+nb-1。蓝色轨道像素一律跳过（保护轨道，
      //      离线实测：拐角补 94px/仅 2 蓝边缘像素，十字的 96 个内部轨道像素全被保护）。
      double hw = nb / 2.0;
      for (int y = 0; y < cell; y++) {
         for (int x = 0; x < cell; x++) {
            if (band[y][x]) continue;
            int pc = vs[0].get(x, y);
            if ((pc & 0xff) == 0) continue;
            // 注意：Arc Pixmap.get 的打包顺序是 (R<<24)|(G<<16)|(B<<8)|A —— alpha 在最低字节。
            // （v14 曾按 (A<<24|R<<16|G<<8|B) 误解，导致"蓝轨保护"实际比较 alpha/green/blue，
            //  几乎所有不透明像素都被跳过 → 拐角补缺加了 0 px，缺口未消除；十字形状还反向
            //  把 64 个浅蓝轨道像素填了条纹。2026-11-11 经 1:1 逐像素复刻定位并修正。）
            int pr = pc >>> 24 & 0xff, pg = pc >>> 16 & 0xff, pb = pc >>> 8 & 0xff;
            if (pb > 140 && pb > pr + 30 && pb > pg + 20) continue;   // 蓝色轨道，保持静止
            boolean inband;
            if (corner) {
               double dV = (y <= fc - rr) ? Math.abs(x - fc) : Math.hypot(x - fc, y - (fc - rr));
               double dH = (x >= fc + rr) ? Math.abs(y - fc) : Math.hypot(x - (fc + rr), y - fc);
               double ddx = x - caX, ddy = y - caY;
               double dist = Math.hypot(ddx, ddy);
               double ang = Math.toDegrees(Math.atan2(ddy, ddx));
               boolean inarc = ang >= 89.99 && ang <= 180.01;
               double dA = inarc ? Math.abs(dist - rr) : 1e9;
               double w;
               if (inarc && dA <= dV && dA <= dH) {
                  w = dist - rr;
               } else if (dV <= dH) {
                  w = fc - x;
               } else {
                  w = y - fc;
               }
               inband = w >= -hw && w < hw;
               // 注意：不再做"内折角尖端保留原版帧0"的排除——v17/v18 的 dist<3.5 排除会在
               // 拐角内侧留下一个 4 相位都不动的固定斑块（=用户反复看到的"内折角缺口/斑块"）。
               // 该区改用采样端的重采样抗锯齿（见下）平滑处理，不再保留任何静止原版像素。
            } else {
               inband = y >= by0 && y < by0 + nb;
            }
            if (inband) band[y][x] = true;
         }
      }
      for (int y = 0; y < cell; y++) {
         for (int x = 0; x < cell; x++) {
            int bc = vs[0].get(x, y);
            if ((bc & 0xff) == 0) {
               tile.set(x, y, 0);
               continue;
            }
            if (!band[y][x]) {
               tile.set(x, y, bc);
               continue;
            }
            int sx, sy;
            if (corner) {
               // (u,w) 弧长推进映射：u=沿路径距离（相位推进方向），w=横向偏移（右为正）
               double dV = 1e9, dH = 1e9, dA = 1e9, uu = 0, ww = 0;
               if (y <= fc - rr) {
                  dV = Math.abs(x - fc);
               } else {
                  dV = Math.hypot(x - fc, y - (fc - rr));
               }
               if (x >= fc + rr) {
                  dH = Math.abs(y - fc);
               } else {
                  dH = Math.hypot(x - (fc + rr), y - fc);
               }
               double ddx = x - caX, ddy = y - caY;
               double dist = Math.hypot(ddx, ddy);
               double ang = Math.toDegrees(Math.atan2(ddy, ddx));
               boolean inarc = ang >= 89.99 && ang <= 180.01;
               if (inarc) {
                  double t = (180.0 - ang) / 90.0;      // 0=入口点 1=出口点
                  uu = cell * (larm + Math.PI * rr / 2.0 * t) / lphys;   // 匀速物理弧长
                  ww = dist - rr;                        // 外侧（右侧）为正
                  dA = Math.abs(dist - rr);
               }
               if (inarc && dA <= dV && dA <= dH) {
                  // 用弧段投影
               } else if (dV <= dH) {
                  uu = cell * y / lphys;
                  ww = fc - x;
               } else {
                  uu = cell * (lphys - (cell - x)) / lphys;
                  ww = y - fc;
               }
               sy = (int)Math.round(ww + fc);
               if (sy < by0) sy = by0; else if (sy > by0 + nb - 1) sy = by0 + nb - 1;
               // 弧区切向抗锯齿（v19）：半径 dist 处每个输出像素沿 u 覆盖 comp 个条纹列
               // （comp = cell·rr/(lphys·dist)，圆心处 →∞）。旧的"内折角保留原版帧0"会在拐角
               // 内侧留下 4 相位都不动的固定斑块，故改为：按 footprint 重采样，K=min(24,round(comp))
               // 个点在 u 方向均匀平均。压缩区波纹平滑淡出为与原版一致的折痕阴影，不再有静止方块，
               // 且彻底消除 v16/v17 内折角附近的彩色碎片噪点。
               double sxp = uu - shift;
               double comp = (cell * (double)rr / lphys) / Math.max(dist, 1.0);
               if (inarc && comp > 1.0) {
                  int K = Math.min(24, Math.max(2, (int)Math.round(comp)));
                  double step = comp / K;
                  long ar = 0, ag = 0, ab = 0;
                  for (int i = 0; i < K; i++) {
                     double fr = -0.5 * comp + (i + 0.5) * step;
                     int sxi = Math.floorMod((int)Math.round(sxp + fr), cell);
                     int c2 = stripeBase.get(sxi, sy);
                     ar += (c2 >>> 24 & 0xff); ag += (c2 >>> 16 & 0xff); ab += (c2 >>> 8 & 0xff);
                  }
                  tile.set(x, y, ((int)(ar / K) << 24) | ((int)(ag / K) << 16) | ((int)(ab / K) << 8) | 0xff);
                  continue;
               }
               sx = Math.floorMod((int)Math.round(sxp), cell);
            } else {
               sx = Math.floorMod(x - sh, cell);
               sy = by0 + Math.floorMod(y - by0, nb);
            }
            tile.set(x, y, stripeBase.get(sx, sy));
         }
      }
   }

   // 当前占地格数（读内容 json 的 "size"；默认 1，上限 8）。与 ContentPreviewUI.blockSize() 同源。
   private static int currentSize(Path jsonFile) {
      try {
         JsonValue root = new JsonReader().parse(Files.readString(jsonFile, StandardCharsets.UTF_8));
         int s = root.getInt("size", 1);
         if (s < 1) s = 1; else if (s > 8) s = 8;
         return s;
      } catch (Exception e) {
         return 1;
      }
   }

   // 把占地格数写回内容 json 的 "size"（整数，与 ContentPreviewUI.setFieldInt 同源写法）
   private static void setContentSize(Path jsonFile, int n) {
      try {
         JsonValue root = new JsonReader().parse(Files.readString(jsonFile, StandardCharsets.UTF_8));
         if (root.get("size") != null) root.remove("size");
         root.addChild("size", new JsonValue((long) n));
         ContentJson.cleanNumTree(root);
         Files.write(jsonFile, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
      } catch (Exception e) {
      }
   }

   // 占地大小 -/+：重算帧贴图 + 刷新预览 + 写回方块 size
   private static void changeSize(ModState mod, Path jsonFile, int[] sizeN, Label szVal, Label midTitle, Runnable refreshPreview, int delta) {
      int n = sizeN[0] + delta;
      if (n < 1) n = 1; else if (n > 8) n = 8;
      if (n == sizeN[0]) return;
      sizeN[0] = n;
      setContentSize(jsonFile, n);
      szVal.setText(n + "×" + n);
      if (midTitle != null) midTitle.setText("[#ffd580]拼接预览（" + n + "×" + n + " 格 → " + (n * 32) + "×" + (n * 32) + "，条纹平移动画）[]");
      JsonValue p = readAnimParams(mod, jsonFile);
      float vx = 4.0F, ax = 0.0F;
      if (p != null) { vx = p.getFloat("vx", 4.0F); ax = p.getFloat("ax", 0.0F); }
      generateConveyorFrames(mod, jsonFile, vx, ax);
      if (refreshPreview != null) refreshPreview.run();
      Vars.ui.showInfoToast("占地已设为 " + n + "×" + n + "（等效 " + (n * n) + " 个 1×1 传送带）", 2.5F);
   }

   // 传送带多贴图烘焙：读内容 json 的 texLayers 并重新生成 20 格帧贴图（generateConveyorFrames 内置层合成）
   public static void bakeConveyorLayers(ModState mod, Path jsonFile) {
      JsonValue p = readAnimParams(mod, jsonFile);
      float vx = 4.0F, ax = 0.0F;
      if (p != null) {
         vx = p.getFloat("vx", 4.0F);
         ax = p.getFloat("ax", 0.0F);
      }
      generateConveyorFrames(mod, jsonFile, vx, ax);
   }

   // 读内容 json 的 texLayers（多贴图合成层）数组
   private static JsonValue readContentTexLayers(Path jsonFile) {
      try {
         JsonValue root = new JsonReader().parse(Files.readString(jsonFile, StandardCharsets.UTF_8));
         return root.get("texLayers");
      } catch (Exception e) {
         return null;
      }
   }

   // ------------------------------------------------------------------
   // 动画参数存取（sprites/blocks/<名>-anim.json）：{ vx, ax, frameCount }
   // ------------------------------------------------------------------
   private static JsonValue readAnimParams(ModState mod, Path jsonFile) {
      Path p = blockSprites(mod).resolve(baseName(jsonFile) + "-anim.json");
      if (Files.isRegularFile(p)) {
         try {
            return new JsonReader().parse(Files.readString(p, StandardCharsets.UTF_8));
         } catch (Exception e) {
            return null;
         }
      }
      return null;
   }

   private static void writeAnimParams(ModState mod, Path jsonFile, float vx, float ax, int frameCount) {
      try {
         Path p = blockSprites(mod).resolve(baseName(jsonFile) + "-anim.json");
         JsonValue root = new JsonValue(JsonValue.ValueType.object);
         root.addChild("vx", new JsonValue(vx));
         root.addChild("ax", new JsonValue(ax));
         root.addChild("frameCount", new JsonValue(frameCount));
         ContentJson.cleanNumTree(root); String json = root.toJson(OutputType.json);
         Files.write(p, json.getBytes(StandardCharsets.UTF_8));
      } catch (Exception e) {
      }
   }

   // ------------------------------------------------------------------
   // 传送带模式：贴图音频动画（条纹单元图层 + 时间动画 + 帧设置）
   // ------------------------------------------------------------------
   public static void renderConveyorBlock(ModState mod, Path jsonFile, Table parent, arc.scene.ui.Dialog owner) {
      // 必须先补全原版贴图（4 条竖条单元 + 20 格帧贴图）；旧版误生成的 32x8 横条在此被覆盖
      ensureVanillaSprites(mod, jsonFile);
      String name = baseName(jsonFile);
      JsonValue params = readAnimParams(mod, jsonFile);
      final float[] vx = {4.0F};
      final float[] ax = {0.0F};
      final int[] frameCount = {4};
      if (params != null) {
         vx[0] = params.getFloat("vx", 4.0F);
         ax[0] = params.getFloat("ax", 0.0F);
         frameCount[0] = params.getInt("frameCount", 4);
      }

      Table block = new Table();
      block.defaults().pad(4.0F);
      // ① 动画编辑容器：标题 + 拼接预览/播放 + 时间参数（作为单列第 1 部分）
      Table body = new Table();
      // 标题行（文字简介折叠为"帮助"，点击弹出）
      Table head = new Table();
      Label htitle = new Label("[#ffd580]── 动画编辑（传送带条纹，与上图图画编辑同级）──[]");
      head.add(htitle).left().padRight(16.0F);
      body.add(head).width(780.0F).center().padBottom(4.0F);
      body.row();

      // 当前占地大小（读内容 json 的 "size"；默认 1，即 1×1；上限保护 8）
      final int[] sizeN = {currentSize(jsonFile)};
      // 条纹系列（正下方完整显示）：缩略图 + 各条纹画图按钮，下面统一放到 block 的第二行
      Table left = new Table();
      left.top();
      left.add("[#ffd580]── 条纹系列（4 条竖条单元 8×32，左右拼接成 32×32；点击缩略图/按钮可画图）──[]").width(760.0F).left().padBottom(4.0F);
      left.row();
      final boolean[] showFrames = {false};
      final TextField[] vxFld = {null};
      final TextField[] axFld = {null};
      final TextField[] fcFld = {null};
      final Runnable[] refreshPreview = new Runnable[1];
      Table frameRow = new Table();
      frameRow.add("帧数（通用动画采样用；传送带游戏固定 4 相位）:").left().padRight(4.0F);
      fcFld[0] = new TextField("" + frameCount[0]);
      fcFld[0].setMaxLength(3);
      frameRow.add(fcFld[0]).width(70.0F).height(34.0F);
      frameRow.visible = false;
      Button frameToggle = new Button();
      Table ft = new Table();
      ft.add("帧设置（默认隐藏）").fontScale(0.85F);
      frameToggle.add(ft);
      frameToggle.clicked(() -> {
         showFrames[0] = !showFrames[0];
         frameRow.visible = showFrames[0];
         refreshPreview[0].run();
      });
      left.add(frameToggle).left().padBottom(2.0F);
      left.row();
      left.add(frameRow).left().padBottom(4.0F);
      left.row();
      // 缩略图在 refreshPreview 中重建（编辑条纹后立即显示新样子）
      final List<Texture> thumbTextures = new ArrayList<>();
      Table thRow = new Table();
      left.add(thRow).left().padBottom(4.0F);
      left.row();
      Table btRow = new Table();
      for (int s = 0; s < 4; s++) {
         final int fs = s;
         // 画图：低一级编辑界面，用 editSprite（按贴图名+子目录直接编辑 png；show 只接收 json 路径）
         // 保存回调：自动重算 20 格（编辑条纹 → 游戏显示的联系，无需手动点生成）+ 刷新预览
         // 显示编号 1-4（内部文件仍为 stripe0-3）
         B.button(btRow, "条纹" + (fs + 1) + "画图", "Paint", () -> PaintUI.editSprite(name + "-stripe" + fs, "blocks", mod, () -> {
            generateConveyorFrames(mod, jsonFile, vx[0], ax[0]);
            refreshPreview[0].run();
         }), 92.0F, 40.0F).padRight(4.0F);
      }
      left.add(btRow).left().padBottom(4.0F);
      left.row();

      // 中：拼接预览 + 播放（owner 关闭后自动停）
      Table mid = new Table();
      mid.top();
      final Label midTitle = new Label("[#ffd580]拼接预览（" + sizeN[0] + "×" + sizeN[0] + " 格 → " + (sizeN[0] * 32) + "×" + (sizeN[0] * 32) + "，条纹平移动画）[]");
      midTitle.setWrap(true);
      mid.add(midTitle).width(260.0F).left().padBottom(6.0F);
      mid.row();
      final List<Texture> previewTextures = new ArrayList<>();
         final Image bigPreview = new Image();
         bigPreview.setScaling(Scaling.fit);
         bigPreview.setSize(160.0F, 160.0F);
         // 11/10：拼接预览现在可直接点击进入画图编辑主体贴图（与下方「生成 20 格」共享同一份条纹数据）
         bigPreview.touchable = Touchable.enabled;
         bigPreview.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
               PaintUI.editSprite(name, "blocks", mod, () -> {
                  generateConveyorFrames(mod, jsonFile, vx[0], ax[0]);
                  refreshPreview[0].run();
               });
            }
         });
         mid.add(bigPreview).size(160.0F, 160.0F).padBottom(8.0F);
      mid.row();
      final int[] curPreviewFrame = {0};
      final Task[] playTask = {null};
      Button playBtn = new Button();
      Table pb = new Table();
      pb.add("播放").fontScale(0.9F);
      playBtn.add(pb);
      playBtn.clicked(() -> {
         if (playTask[0] == null) {
            playTask[0] = Timer.schedule(() -> {
               if (owner == null || !owner.isShown()) {
                  playTask[0].cancel();
                  playTask[0] = null;
                  return;
               }
               final int f = (curPreviewFrame[0] + 1) % 4;
               // 注意：编辑贴图后 refreshPreview 会 dispose 旧帧图并重建 previewTextures，
               // 尺寸检查必须放到真正执行的那一帧（post 内），否则"检查时还有、执行时已清空"
               // 会 IndexOutOfBounds，表现为播放动画卡死/失效。这里再做 null + 异常兜底。
               Core.app.post(() -> {
                  try {
                     if (previewTextures.size() > f && previewTextures.get(f) != null) {
                        curPreviewFrame[0] = f;
                        bigPreview.setDrawable(new TextureRegion(previewTextures.get(f)));
                     }
                  } catch (Throwable ignored) {
                  }
               });
            }, 0.2F, 0.2F);
            pb.clearChildren();
            pb.add("停止").fontScale(0.9F);
         } else {
            playTask[0].cancel();
            playTask[0] = null;
            pb.clearChildren();
            pb.add("播放").fontScale(0.9F);
         }
      });
      mid.add(playBtn).size(160.0F, 40.0F).padBottom(4.0F);
      refreshPreview[0] = () -> {
         // 1) 重建条纹缩略图（编辑后立即显示新样子）
         for (Texture t : thumbTextures) {
            t.dispose();
         }
         thumbTextures.clear();
         thRow.clearChildren();
         for (int s = 0; s < 4; s++) {
            Path sp = blockSprites(mod).resolve(name + "-stripe" + s + ".png");
            if (Files.isRegularFile(sp)) {
               try {
                  Texture t = new Texture(new Fi(sp.toFile()));
                  thumbTextures.add(t);
                  Image im = new Image(new TextureRegion(t));
                  im.setScaling(Scaling.fit);
                  im.setSize(45.0F, 180.0F);
                  // 11/10：条纹缩略图现在可直接点击进入画图编辑（与下方「条纹N画图」按钮同入口）
                  final int clickS = s;
                  im.touchable = Touchable.enabled;
                  im.addListener(new ClickListener() {
                     @Override
                     public void clicked(InputEvent e, float x, float y) {
                        PaintUI.editSprite(name + "-stripe" + clickS, "blocks", mod, () -> {
                           generateConveyorFrames(mod, jsonFile, vx[0], ax[0]);
                           refreshPreview[0].run();
                        });
                     }
                  });
                  // 列宽 92+4 与下方「条纹N画图」按钮列完全一致 → 缩略图依次对齐各自按钮（图内居中）
                  thRow.add(im).width(92.0F).height(180.0F).padRight(4.0F);
               } catch (Exception e) {
                  thRow.add("缺").fontScale(0.8F).width(92.0F).height(180.0F).padRight(4.0F);
               }
            } else {
               thRow.add("缺").fontScale(0.8F).width(92.0F).height(180.0F).padRight(4.0F);
            }
         }
         // 2) 重建拼接预览（4 帧）
         //    先建到临时表，成功后再整体替换；构建失败（例如条纹尺寸异常）时保留上一份，
         //    避免"编辑贴图后预览被清空 / 播放卡在已释放贴图上"（即播放动画失效）。
         java.util.List<Texture> newPrev = new ArrayList<>();
         try {
            float v = vx[0];
            float a = ax[0];
            int N = sizeN[0];
            int cell = 32;
            int dim = N * cell;
            Pixmap base = new Pixmap(cell, cell);
            boolean ok = true;
            for (int s = 0; s < 4; s++) {
               Path sp = blockSprites(mod).resolve(name + "-stripe" + s + ".png");
               if (!Files.isRegularFile(sp)) {
                  ok = false;
                  break;
               }
               Pixmap unit = PixmapIO.readPNG(new Fi(sp.toFile()));
               if (unit.getWidth() != 8 || unit.getHeight() != cell) {
                  // 与 generateConveyorFrames 同步：尺寸不符重采样到 8x32（不再让预览失败）
                  Pixmap scaled = new Pixmap(8, cell);
                  for (int y = 0; y < cell; y++) {
                     for (int x = 0; x < 8; x++) {
                        scaled.set(x, y, unit.get(x * unit.getWidth() / 8, y * unit.getHeight() / cell));
                     }
                  }
                  unit.dispose();
                  unit = scaled;
               }
               for (int y = 0; y < cell; y++) {
                  for (int x = 0; x < 8; x++) {
                     base.set(s * 8 + x, y, unit.get(x, y));
                  }
               }
               unit.dispose();
            }
            if (ok) {
               // 与游戏内 20 格帧同源合成：直线形状（r=0）的动带遮罩，
               // 预览所见 = 游戏所玩（带面条纹 + 原版底板/轨道）
               Pixmap[] van0 = new Pixmap[4];
               for (int k = 0; k < 4; k++) {
                  van0[k] = PaintUI.vanillaPixmap("titanium-conveyor-0-" + k);
               }
               for (int f = 0; f < 4; f++) {
                  float d = v * f + 0.5F * a * f * f;
                  // 动带合成（带面条纹沿路径流动 + 原版底板/轨道），与游戏内 20 格帧同源
                  Pixmap tile = new Pixmap(cell, cell);
                  compositeBand(tile, base, d, van0, cell, 0);
                  // 按占地 N×N 平铺成整块预览（与游戏内一致）
                  Pixmap frBig = new Pixmap(dim, dim);
                  for (int ty = 0; ty < N; ty++) {
                     for (int tx = 0; tx < N; tx++) {
                        for (int y = 0; y < cell; y++) {
                           for (int x = 0; x < cell; x++) {
                              frBig.set(tx * cell + x, ty * cell + y, tile.get(x, y));
                           }
                        }
                     }
                  }
                  Texture t = new Texture(frBig);
                  frBig.dispose();
                  tile.dispose();
                  newPrev.add(t);
               }
               for (int k = 0; k < 4; k++) {
                  if (van0[k] != null) van0[k].dispose();
               }
            }
            if (midTitle != null) {
               midTitle.setText("[#ffd580]拼接预览（" + N + "×" + N + " 格 → " + dim + "×" + dim + "，条纹平移动画）[]");
            }
            base.dispose();
         } catch (Exception e) {
         }
         if (!newPrev.isEmpty()) {
            for (Texture t : previewTextures) {
               t.dispose();
            }
            previewTextures.clear();
            previewTextures.addAll(newPrev);
            curPreviewFrame[0] = 0;
            bigPreview.setDrawable(new TextureRegion(previewTextures.get(0)));
         } else {
            for (Texture t : newPrev) {
               t.dispose();
            }
            // 构建失败：保留旧 previewTextures 与原画面，不清空、不 dispose（播放不受影响）
         }
      };
      body.add(mid).center().padBottom(8.0F);

      // 右：时间参数 + 输出
      Table right = new Table();
      right.top();
      right.add("时间参数（条纹整体平移）:").left().padBottom(2.0F);
      right.row();
      Table tp = new Table();
      tp.add("位移速度 vx (px/帧)").left().padRight(4.0F);
      vxFld[0] = new TextField(fmtNum(vx[0]));
      vxFld[0].setMaxLength(8);
      tp.add(vxFld[0]).width(70.0F).height(34.0F).padRight(8.0F);
      tp.row();
      tp.add("加速度 ax (px/帧²)").left().padRight(4.0F);
      axFld[0] = new TextField(fmtNum(ax[0]));
      axFld[0].setMaxLength(8);
      tp.add(axFld[0]).width(70.0F).height(34.0F);
      right.add(tp).left();
      right.row();
      B.button(right, "应用时间参数", "Apply", () -> {
         try {
            vx[0] = Float.parseFloat(vxFld[0].getText());
         } catch (Exception e) {
         }
         try {
            ax[0] = Float.parseFloat(axFld[0].getText());
         } catch (Exception e) {
         }
         try {
            if (fcFld[0] != null && fcFld[0].getText() != null && !fcFld[0].getText().trim().isEmpty()) {
               frameCount[0] = Integer.parseInt(fcFld[0].getText().trim());
            }
         } catch (Exception e) {
         }
         writeAnimParams(mod, jsonFile, vx[0], ax[0], frameCount[0]);
         int n = generateConveyorFrames(mod, jsonFile, vx[0], ax[0]);
         refreshPreview[0].run();
         Vars.ui.showInfoToast("时间参数已应用并生成 " + n + " 格（条纹动画已烘焙）", 2.0F);
      }, 140.0F, 34.0F).left().padTop(2.0F);
      body.add(right).center().padTop(6.0F);

      // ① 动画编辑（body：标题+拼接预览+播放+时间参数）已封装；② 条纹序列 单独成块置于单列第 2 位
      // 竖排单列：三部分各占一行并给足竖直空间（minHeight 撑开、行间留白）
      block.add(body).center().minHeight(240.0F).padBottom(12.0F);
      block.row();
      block.add(left).center().minHeight(270.0F).pad(10.0F);
      parent.add(block).center().padBottom(16.0F);
      // 关键：必须换行，否则调用方追加的 ③（总预览+多贴图+占地）会落到同一行右侧，变成横排
      parent.row();
      refreshPreview[0].run();
   }

   // 传送带动画简介（"帮助"按钮弹出）
   private static void showConveyorHelp() {
      BaseDialog d = new BaseDialog("传送带动画帮助");
      d.setFillParent(false);
      Label h = new Label("[#ffd580]传送带动画 = 条纹平移（贴图音频动画）[]\n\n" +
         "初始贴图 = 4 条条纹单元（[#c8c8c8]8x32 竖条[/]，<名>-stripe0~3.png）左右拼接成 32x32；" +
         "缩略图即条纹实际样子（竖纹，X 方向 16px 周期），点击“画图”进入低一级画图编辑（画笔/拖动/整体调色/缩放）。\n\n" +
         "[#c8c8c8]时间动画[/]：位移速度 vx（px/帧）+ 加速度 ax（px/帧²），帧位移 = vx×帧 + ½×ax×帧²（ax=0 即匀速）。\n\n" +
         "[#c8c8c8]帧[/]：游戏固定 4 相位帧，保存自动生成 20 格（5 种连接形态 × 4 帧，形态几何自动保留）。\n\n" +
         "[lightgray]操作：调速度/加速度 → 点“应用时间参数”刷新预览 → 点“播放”看条纹平移 → “生成 20 格帧贴图”落地。[/]");
      h.setWrap(true);
      d.cont.add(h).width(600.0F).left();
      d.cont.row();
      B.button(d.cont, "知道了", "OK", () -> d.hide(), 100.0F, 40.0F).padTop(8.0F);
      d.show();
   }

   // ------------------------------------------------------------------
   // 钻头模式：3 部件列表编辑 + 旋转预览
   // ------------------------------------------------------------------
   private static void showDrill(ModState mod, Path jsonFile) {
      String name = baseName(jsonFile);
      BaseDialog dialog = new BaseDialog("贴图音频动画 · 钻头 " + name);
      dialog.setFillParent(false);
      Table main = dialog.cont;
      main.defaults().pad(4.0F);

      Label help = new Label("[#ffd580]钻头动画 = 旋转件持续旋转[]\n" +
         "钻头贴图分 3 个部件：基座（<名>.png）+ 旋转件（<名>-rotator.png）+ 顶部（<名>-top.png）。\n" +
         "游戏内[#c8c8c8]旋转件绕中心持续旋转[/]，转速 = rotateSpeed x 工作效率（参数里已配 rotateSpeed、drawSpinSprite）。\n" +
         "编辑任意部件即保存到对应文件；点预览的播放可查看旋转效果。\n" +
         "[lightgray]原版机械钻头 3 部件已自动就位（模板本来就存在），直接编辑即可。[/]");
      help.setWrap(true);
      main.add(help).width(640.0F).left().padBottom(6.0F);
      main.row();

      Table body = new Table();
      final Path baseP = blockSprites(mod).resolve(name + ".png");
      final Path rotP = blockSprites(mod).resolve(name + "-rotator.png");
      final Path topP = blockSprites(mod).resolve(name + "-top.png");
      Table parts = new Table();
      final Runnable[] refreshParts = new Runnable[1];
      refreshParts[0] = () -> {
         parts.clearChildren();
         addPartRow(parts, "基座", baseP, name, mod, () -> refreshParts[0].run());
         parts.row();
         addPartRow(parts, "旋转件", rotP, name, mod, () -> refreshParts[0].run());
         parts.row();
         addPartRow(parts, "顶部", topP, name, mod, () -> refreshParts[0].run());
      };
      refreshParts[0].run();
      body.add(parts).size(260.0F, 200.0F).padRight(10.0F);

      Table right = new Table();
      right.top();
      right.add("实时预览（旋转件旋转）").left().padBottom(4.0F);
      right.row();
      final Stack stack = new Stack();
      final Image baseImg = new Image();
      final Image rotImg = new Image();
      final Image topImg = new Image();
      baseImg.setScaling(Scaling.fit);
      rotImg.setScaling(Scaling.fit);
      topImg.setScaling(Scaling.fit);
      baseImg.setSize(96.0F, 96.0F);
      rotImg.setSize(96.0F, 96.0F);
      topImg.setSize(96.0F, 96.0F);
      // 注意：先 setSize 再 setOrigin(center)，否则原点按 0 尺寸算成左上角，旋转会偏心
      rotImg.setOrigin(Align.center);
      stack.add(baseImg);
      stack.add(rotImg);
      stack.add(topImg);
      Runnable refreshPreview = () -> {
         if (Files.isRegularFile(baseP)) {
            baseImg.setDrawable(new TextureRegion(new Texture(new Fi(baseP.toFile()))));
         }
         if (Files.isRegularFile(rotP)) {
            rotImg.setDrawable(new TextureRegion(new Texture(new Fi(rotP.toFile()))));
         }
         if (Files.isRegularFile(topP)) {
            topImg.setDrawable(new TextureRegion(new Texture(new Fi(topP.toFile()))));
         }
      };
      right.add(stack).size(96.0F, 96.0F).padBottom(6.0F);
      right.row();
      final Task[] rotTask = {null};
      Button playBtn = new Button();
      Table pb = new Table();
      pb.add("播放旋转").fontScale(0.9F);
      playBtn.add(pb);
      playBtn.clicked(() -> {
         if (rotTask[0] == null) {
            rotTask[0] = Timer.schedule(() -> {
               final float a = (rotImg.getRotation() + 30.0F) % 360.0F;
               Core.app.post(() -> rotImg.setRotation(a));
            }, 0.1F, 0.1F);
            pb.clearChildren();
            pb.add("停止").fontScale(0.9F);
         } else {
            rotTask[0].cancel();
            rotTask[0] = null;
            pb.clearChildren();
            pb.add("播放旋转").fontScale(0.9F);
         }
      });
      right.add(playBtn).size(120.0F, 34.0F).padBottom(6.0F);
      right.row();
      Label tip = new Label("[lightgray]提示：旋转件建议画中心对称图形，绕中心旋转效果才均匀；" +
         "基座/顶部固定不转。[/]");
      tip.setWrap(true);
      right.add(tip).width(250.0F).left();
      body.add(right).padLeft(6.0F);
      main.add(body);
      main.row();
      B.button(main, "保存并返回", "Save & Back", () -> {
         if (rotTask[0] != null) {
            rotTask[0].cancel();
            rotTask[0] = null;
         }
         Vars.ui.showInfoToast("已保存（贴图已直接写入 sprites/blocks/）", 2.0F);
         dialog.hide();
      }, 160.0F, 46.0F).padTop(8.0F);
      refreshPreview.run();
      dialog.show();
   }

   private static void addPartRow(Table parts, String label, Path p, String name, ModState mod, Runnable refresh) {
      parts.button(tb -> {
         Image im = loadImage(p, 40.0F);
         if (im != null) {
            tb.add(im).size(40.0F, 40.0F).padRight(6.0F);
         } else {
            tb.add("缺").fontScale(0.8F).padRight(6.0F);
         }
         tb.add(label).fontScale(0.9F);
      }, () -> PaintUI.editSprite(baseName(p), "blocks", mod, refresh)).size(220.0F, 48.0F).padBottom(3.0F);
   }

   // ------------------------------------------------------------------
   private static String readType(Path json) {
      try {
         String text = new String(Files.readAllBytes(json), StandardCharsets.UTF_8);
         Matcher m = Pattern.compile("\"type\"\\s*:\\s*\"([^\"]+)\"").matcher(text);
         return m.find() ? m.group(1) : null;
      } catch (Exception e) {
         return null;
      }
   }

   private static Path blockSprites(ModState mod) {
      return ModManager.projectRoot(mod).resolve("sprites").resolve("blocks");
   }

   private static String baseName(Path jsonFile) {
      return jsonFile.getFileName().toString().replaceFirst("\\.(json|hjson)$", "");
   }

   private static Image loadImage(Path p, float size) {
      if (p == null || !Files.isRegularFile(p)) {
         return null;
      }
      try {
         Texture t = new Texture(new Fi(p.toFile()));
         Image im = new Image(new TextureRegion(t));
         im.setScaling(Scaling.fit);
         im.setSize(size, size);
         return im;
      } catch (Exception e) {
         return null;
      }
   }

   // ------------------------------------------------------------------
   // 单贴图动画编辑（下级 UI）：帧设置 / 循环（正反/重置）/ 播放条件 / 便捷关键帧（移动/缩放/旋转/变色）
   // 数据：内容 json "texAnim": { frameCount, loop, condition, tracks:[{type,enabled,speed,目的(targetFrame/endX…)…,loop}] }
   // 入口：ContentPreviewUI 每个贴图行（主体/无主体分支/每层）的"动画"按钮；root 为调用方当前内存 json
   // ------------------------------------------------------------------
   public static void showTexAnim(ModState mod, Path jsonFile, String texName, JsonValue root, Runnable onSaved) {
      try {
         // 钻头专属动画条件（开始挖掘/挖掘的条件）只在钻头内容下出现；其余内容类型沿用原条件列表
         curTrackIsDrill = isDrill(jsonFile);
         // 每个贴图（部件）独立动画数据：root.texAnim.<贴图名>（旧单层格式自动迁移）
         JsonValue anim = getTexAnim(root, texName);
         final JsonValue[] fAnim = {anim};
         JsonValue tracks = anim.get("tracks");
         if (tracks == null) {
            tracks = new JsonValue(JsonValue.ValueType.array);
            anim.addChild("tracks", tracks);
            // 初始只有"移动"1 个动作；缩放/旋转/变色由 "+动作" 添加，"−" 删除
            JsonValue tr = new JsonValue(JsonValue.ValueType.object);
            tr.addChild("type", new JsonValue("move"));
            tr.addChild("enabled", new JsonValue(true));
            tr.addChild("loop", new JsonValue("pingpong"));
            tr.addChild("condition", new JsonValue(""));
            tracks.addChild(tr);
         }
         final JsonValue[] fTracks = {tracks};
         final int[] fc = {anim.getInt("frameCount", 4)};

         BaseDialog dlg = new BaseDialog("单贴图动画 - " + texName);
         dlg.setFillParent(true);
         Table t = new Table();
         t.defaults().pad(4.0F);
         ScrollPane sp = new ScrollPane(t);
         sp.setFadeScrollBars(false);
         // 11/1 v6：只关边缘回弹（overscroll），保留惯性滑动（flickScroll=拖动滚动）
         sp.setOverscroll(false, false);
         // 固定区（不随滚动）：标题 + 合成画布 —— 画布必须脱离 ScrollPane，否则拖动部件会被滚动吞掉
         Table topBox = new Table();
         topBox.defaults().pad(4.0F);
         dlg.cont.add(topBox).center();
         dlg.cont.row();
         dlg.cont.add(sp).grow();
         dlg.cont.row();

         // 标题 + 帮助（操作说明收进"帮助"按钮，界面简洁）
         Table head = new Table();
         Label htitle = new Label("[#ffd580]单贴图动画编辑[/]（操作说明见 帮助）");
         head.add(htitle).left().expandX();
         B.button(head, "帮助", "Help", () -> showTexAnimHelp(), 80.0F, 34.0F);
         topBox.add(head).width(820.0F).center().padBottom(4.0F);
         topBox.row();

         // ★ 部件（贴图）合成画布：主体（当前编辑贴图）+ 其子部件（texAnim.<贴图名>.parts）按参数叠加；
         //   子部件可 选中/拖动/滚轮缩放/旋转按钮；播放时把当前部件动画帧叠加到画布（预览=游玩=烘焙一致）
         final Path texP = findTexPng(mod, texName);
         final int[] texW = {32}, texH = {32};
         if (texP != null) {
            try {
               Pixmap tp = new Pixmap(new Fi(texP.toFile()));
               texW[0] = tp.getWidth();
               texH[0] = tp.getHeight();
               tp.dispose();
            } catch (Exception e) {
            }
         }
         // 全貌显示：贴图最大占画布 45%（180px），留出移动空间 → 播放时能看完整动画画面（10/31 用户反馈"无法跳出预览框"修复）
         final float[] disp = {Math.min(180.0F / Math.max(texW[0], 1.0F), 180.0F / Math.max(texH[0], 1.0F))};
         // 主体=当前编辑贴图；子部件=texAnim.<贴图名>.parts（+ 新建贴图于原点，原理与主界面多贴图一致；
         // 主界面 texLayers 是"上级"（wall）的合成层，与本界面的下级部件是不同集合）
         final String[] selTex = {texName};
         final arc.scene.ui.layout.WidgetGroup pvGrp = new arc.scene.ui.layout.WidgetGroup();
         pvGrp.setSize(400.0F, 400.0F);
         final Image[] selImg = {null};
         // 便捷按钮（11/1）：选中相应动作后默认显示，可取消显示（定义在 refreshParts 前，供 lambda 捕获）
         final JsonValue[] selTrack = {null};
         final boolean[] showQuick = {true};
         final Table[] partRows = {new Table()};
         final Runnable[] drawFrame = {null}; // 11/1 v6：提前声明，refreshParts lambda 里回调
         final Runnable[] refreshParts = {null};
         final Runnable[] onSelectTex = {null};
         final Runnable[] refreshTracks = {null}; // 11/1：画布预设按钮写完后重建动作行（trackBox 创建后赋值）
         final Image[] stainImg = {null}; // 11/1 点染叠加层（只在选中贴图开了点染时存在）
         final Image[] stainMaskImg = {null}; // 11/1 点染起点色蒙版层（配了起点色才存在）
         final Runnable[] stainLive = {null}; // 11/1 点染圆心拖动/输入 -> 只换叠加层纹理，不重建画布（保住输入焦点）
         final Runnable[] previewColor = {null}; // 11/1：变色滑块/预设后直接刷目标色到贴图（绕过帧插值）
         final boolean[] playing = {false};
         refreshParts[0] = () -> {
            buildPartsCanvas(pvGrp, mod, texName, fAnim[0], disp, selTex, selImg, refreshParts[0], refreshTracks[0], previewColor[0], selTrack, showQuick, stainImg, stainLive, stainMaskImg);
            rebuildPartRows(partRows[0], mod, texName, fAnim[0], selTex, playing, refreshParts[0], onSelectTex[0]);
            // 11/1 v6：重建画布后把当前帧动画状态应用到新选中的部件（否则停在基础位置=用户说的"贴图还原"）
            if (drawFrame[0] != null) {
               drawFrame[0].run();
            }
         };
         buildPartsCanvas(pvGrp, mod, texName, fAnim[0], disp, selTex, selImg, refreshParts[0], refreshTracks[0], previewColor[0], selTrack, showQuick, stainImg, stainLive, stainMaskImg);
         rebuildPartRows(partRows[0], mod, texName, fAnim[0], selTex, playing, refreshParts[0], onSelectTex[0]);

         final int[] frame = {0};
         // 11/1 v6：帧号可编辑——"帧 [输入框]/总数"，默认跟随播放，手动输入跳帧
         final TextField[] frNumFld = {new TextField("0")};
         frNumFld[0].setMaxLength(4);
         final Label[] frTotalLb = {new Label("/" + (fc[0] - 1))};
         final Slider[] frameSl = {new Slider(0.0F, Math.max(1.0F, fc[0] - 1.0F), 1.0F, false)};
         frameSl[0].setValue(0.0F);
         drawFrame[0] = () -> {
            if (!frNumFld[0].hasKeyboard()) {
               frNumFld[0].setText("" + frame[0]);
            }
            renderAnimFrameOnCanvas(fAnim[0], frame[0], selImg[0], selTex[0], disp, stainImg[0], stainMaskImg[0]);
         };
         // 11/1：变色实时预览——拖滑块/点预设后直接把目标色刷到贴图上（绕过当前帧插值），
         // 否则停在帧0时插值=0% 永远白色，要播放才看到颜色变化（用户反馈）
         previewColor[0] = () -> {
            if (selImg[0] != null && selTrack[0] != null && "color".equals(selTrack[0].getString("type", ""))) {
               JsonValue tr = selTrack[0];
               float cr0 = tr.getFloat("endR", 1.0F), cg0 = tr.getFloat("endG", 1.0F);
               float cb0 = tr.getFloat("endB", 1.0F), ca0 = tr.getFloat("endA", 1.0F);
               if (stainImg[0] != null) {
                  selImg[0].setColor(1.0F, 1.0F, 1.0F, ca0);   // 主体本色
                  stainImg[0].setColor(cr0, cg0, cb0, ca0);     // 目标色只上在点染层
                  if (stainMaskImg[0] != null) stainMaskImg[0].setColor(1.0F, 1.0F, 1.0F, ca0); // 蒙版已烤起点色，只跟透明度
               } else {
                  selImg[0].setColor(cr0, cg0, cb0, ca0);
               }
            }
         };
         frameSl[0].changed(() -> {
            frame[0] = (int) frameSl[0].getValue();
            drawFrame[0].run();
         });
         // 手动输入帧号：非法字符自动恢复当前帧号，越界 clamp
         frNumFld[0].changed(() -> {
            try {
               int v = Integer.parseInt(frNumFld[0].getText().trim());
               v = Math.max(0, Math.min(v, fc[0] - 1));
               frame[0] = v;
               frameSl[0].setValue(v); // 触发 slider changed → drawFrame，不重复调
            } catch (Exception e) {
               frNumFld[0].setText("" + frame[0]);
            }
         });
         final Button[] playBtn = {new Button()};
         Table pbt = new Table();
         pbt.add("▶ 播放/暂停").fontScale(0.8F);
         playBtn[0].add(pbt);
         // 播放上限=总帧末（播完整个动画，不提前停）；折返问题由 easePos 段内只去不回解决
         final java.util.function.Supplier<Integer> maxTfS = () -> fc[0] - 1;
         playBtn[0].clicked(() -> {
            playing[0] = !playing[0];
            if (playing[0] && frame[0] >= maxTfS.get()) {
               frame[0] = 0; // 播完后再播=从 0 重播
               frameSl[0].setValue(0.0F);
            }
            if (!playing[0]) {
               // 11/1 v6：暂停时停在当前帧画面，不再 resetPartVisual 还原贴图位置
               drawFrame[0].run();
            }
         });
         final Task[] playTask = {null};
         // 播放速度：每帧间隔 = frameStep 个逻辑 tick（Mindustry 逻辑 60 tick/秒），默认 6 ≈ 原版动画节奏（10帧/秒）；
         // 1 = 60fps 最快。预览定时器与游戏内运行时 JS 同一公式（frameStep/60 秒/帧），预览=游玩一致
         final java.util.function.Supplier<Float> stepSec = () -> Math.max(0.016F, fAnim[0].getInt("frameStep", 6) / 60.0F);
         final java.util.function.Supplier<Task> playTaskF = () -> new Task() {
            @Override
            public void run() {
               if (playing[0] && dlg.isShown()) {
                  frame[0]++;
                  if (frame[0] > maxTfS.get()) {
                     playing[0] = false; // 动作播完自动停止，停在末帧画面
                     frame[0] = maxTfS.get();
                  }
                  frameSl[0].setValue(frame[0]);
               }
            }
         };
         playTask[0] = Timer.schedule(playTaskF.get(), stepSec.get(), stepSec.get());
         // 帧数编辑（常驻，位于播放暂停下方"0/3"处，不再隐藏）
         final TextField[] fcFld = {new TextField("" + fc[0])};
         fcFld[0].setMaxLength(4);
         fcFld[0].changed(() -> {
            try {
               int v = Integer.parseInt(fcFld[0].getText());
               if (v >= 2 && v <= 1000) {
                  fc[0] = v;
                  setChild(fAnim[0], "frameCount", new JsonValue(v));
                  frameSl[0].setRange(0.0F, v - 1.0F);
                  frTotalLb[0].setText("/" + (v - 1));
                  if (frame[0] > v - 1) {
                     frame[0] = v - 1;
                     frameSl[0].setValue(frame[0]);
                  }
                  drawFrame[0].run();
               }
            } catch (Exception e) {
            }
         });
         // 帧间隔编辑（常驻，位于帧数下方）：帧间隔=每帧持续的 逻辑tick 数（1/60秒），默认 6；1=60fps 最快
         final TextField[] stFld = {new TextField("" + fAnim[0].getInt("frameStep", 6))};
         stFld[0].setMaxLength(3);
         stFld[0].changed(() -> {
            try {
               int v = Integer.parseInt(stFld[0].getText());
               if (v >= 1 && v <= 60) {
                  setChild(fAnim[0], "frameStep", new JsonValue(v));
                  if (playTask[0] != null) { // 播放中调整即时生效：按新帧间隔重建定时器
                     playTask[0].cancel();
                     playTask[0] = Timer.schedule(playTaskF.get(), stepSec.get(), stepSec.get());
                  }
               }
            } catch (Exception e) {
            }
         });
         Table pvBox = new Table();
         pvBox.add(pvGrp).size(400.0F, 400.0F).padRight(10.0F);
         Table pvCtrl = new Table();
         pvCtrl.defaults().pad(3.0F);
         pvCtrl.add(playBtn[0]).width(120.0F).height(38.0F);
         pvCtrl.row();
         pvCtrl.add(frameSl[0]).width(190.0F);
         pvCtrl.row();
         Table frLbRow = new Table();
         frLbRow.add("帧 ").left().color(Color.lightGray);
         frLbRow.add(frNumFld[0]).width(120.0F).height(28.0F).padRight(2.0F);
         frLbRow.add(frTotalLb[0]).left().color(Color.lightGray);
         pvCtrl.add(frLbRow).left();
         pvCtrl.row();
         Table frRow = new Table();
         frRow.add("帧数:").left().padRight(4.0F);
         frRow.add(fcFld[0]).width(120.0F).height(32.0F);
         frRow.add("[lightgray]2~1000，越大越流畅[]").left().padLeft(4.0F).color(Color.lightGray);
         pvCtrl.add(frRow).left();
         pvCtrl.row();
         Table stRow = new Table();
         stRow.add("帧间隔:").left().padRight(4.0F);
         stRow.add(stFld[0]).width(70.0F).height(32.0F);
         stRow.add("[lightgray]逻辑帧(1/60秒)/帧，越大越慢；默认6[]").left().padLeft(4.0F).color(Color.lightGray);
         pvCtrl.add(stRow).left();
         pvCtrl.row();
         pvCtrl.add("[lightgray]播放时当前部件动画叠加到画布[]").left().wrap().width(200.0F);
         pvBox.add(pvCtrl).left();
         topBox.add(pvBox).center().padBottom(6.0F);
         topBox.row();

         // ★ 部件区：旋转 +15° / − 部件 / + 部件（主体固定，层可增删）；点击画布或行选中
         Table partHead = new Table();
         B.button(partHead, "旋转 +15°", "Rot +15", () -> {
            JsonValue lv = findPart(fAnim[0], selTex[0]);
            if (lv != null) {
               float nv = lv.getFloat("rot", 0.0F) + 15.0F;
               setChild(lv, "rot", new JsonValue(nv));
               if (selImg[0] != null) {
                  selImg[0].setRotation(nv);
               }
            } else {
               // 主体：旋转主体基础参数 texAnim.<贴图>.main.rot（主体/子部件均可编辑）
               JsonValue m = getMain(fAnim[0]);
               float nv = m.getFloat("rot", 0.0F) + 15.0F;
               setChild(m, "rot", new JsonValue(nv));
               if (selImg[0] != null) {
                  selImg[0].setRotation(nv);
               }
            }
         }, 96.0F, 34.0F).padRight(4.0F);
         B.button(partHead, "− 部件", "Del Part", () -> removePart(mod, fAnim[0], selTex[0], texName, refreshParts[0]), 84.0F, 34.0F).padRight(4.0F);
         B.button(partHead, "+ 部件", "Add Part", () -> addPart(mod, fAnim[0], texName, selTex, refreshParts[0]), 84.0F, 34.0F).padRight(4.0F);
         partHead.add("[lightgray]点击画布/部件行选中部件；拖动=移动；滚轮=缩放；旋转 +15°=旋转[]").color(Color.lightGray);
         t.add(partHead).left().padBottom(2.0F);
         t.row();
         t.add(partRows[0]).left().padBottom(4.0F);
         t.row();

         // 动作（便捷关键帧）动态列表：初始只有"移动"；"+动作"添加 缩放/旋转/变色，"−"删除
         // 循环方式与播放条件属于每个动作分支（不做全局统筹）；操作说明收进"帮助"按钮
         // 便捷按钮（11/1）：选中相应动作后默认显示，可取消显示（selTrack/showQuick 已定义于画布段）
         t.row();
         final Table trackBox = new Table();
         B.button(t, "+ 动作", "Add Action", () -> addTrackDialog(fTracks[0], trackBox, fAnim[0], fc, selTrack, showQuick, refreshParts[0]), 110.0F, 38.0F).padBottom(4.0F);
         final arc.scene.ui.CheckBox quickCb = new arc.scene.ui.CheckBox("便捷按钮");
         quickCb.setChecked(true);
         quickCb.changed(() -> {
            showQuick[0] = quickCb.isChecked();
            refreshParts[0].run();
         });
         t.add(quickCb).left().padLeft(8.0F);
         t.row();
         t.add(trackBox).left().padBottom(4.0F);
         t.row();
         rebuildTrackBox(trackBox, fTracks[0], fAnim[0], fc, selTrack, showQuick, refreshParts[0]);
         // 11/1：画布预设按钮（变色/缩放）写完后重建动作行，让行内输入框同步显示新值
         refreshTracks[0] = () -> rebuildTrackBox(trackBox, fTracks[0], fAnim[0], fc, selTrack, showQuick, refreshParts[0]);
         // 选中贴图时切换到该贴图的独立动画数据
         onSelectTex[0] = () -> {
            String sn = selTex[0];
            fAnim[0] = getTexAnim(root, sn);
            JsonValue tr = fAnim[0].get("tracks");
            if (tr == null) {
               tr = new JsonValue(JsonValue.ValueType.array);
               fAnim[0].addChild("tracks", tr);
               JsonValue d = new JsonValue(JsonValue.ValueType.object);
               d.addChild("type", new JsonValue("move"));
               d.addChild("enabled", new JsonValue(true));
               d.addChild("loop", new JsonValue("pingpong"));
               d.addChild("condition", new JsonValue(""));
               tr.addChild(d);
            }
            fTracks[0] = tr;
            fc[0] = fAnim[0].getInt("frameCount", 4);
            selTrack[0] = null;
            frame[0] = 0;
            frameSl[0].setRange(0.0F, Math.max(1.0F, fc[0] - 1.0F));
            frTotalLb[0].setText("/" + (fc[0] - 1));
            rebuildTrackBox(trackBox, fTracks[0], fAnim[0], fc, selTrack, showQuick, refreshParts[0]);
         };

         // ★ 关键帧精确编辑（折叠）：每帧一行 {f,mx,my,sx,sy,rot,r,g,b,a}
         final boolean[] showKf = {false};
         Button kfToggle = new Button();
         Table kft = new Table();
         kft.add("关键帧（精确编辑，默认隐藏）").fontScale(0.85F);
         kfToggle.add(kft);
         final Table[] kfTable = {new Table()};
         kfTable[0].visible = false;
         kfToggle.clicked(() -> {
            showKf[0] = !showKf[0];
            kfTable[0].visible = showKf[0];
            if (showKf[0]) {
               buildKfTable(kfTable[0], fAnim[0], fc[0]);
            }
         });
         t.add(kfToggle).left().padBottom(2.0F);
         t.row();
         t.add(kfTable[0]).left().padBottom(4.0F);
         t.row();

         Table bt = new Table();
         B.button(bt, "保存", "Save", () -> {
            playTask[0].cancel();
            try {
               // 11/1 v2：不再烘焙帧图 —— 把 texLayers + texAnim 编译成 animSpec 写进 block json，
               // 运行时 AnimWall 用同一套公式实时求值（纯函数带动贴图，帧图不存在）
               writeAnimSpec(mod, jsonFile, root);
               Path pr = ModManager.projectRoot(mod);
               cleanAllAnimFrames(pr);
               cleanAllAnimScripts(pr);
            } catch (Exception e) {
               Vars.ui.showInfoToast("保存失败: " + e, 2.5F);
            }
            if (onSaved != null) {
               onSaved.run();
            }
            dlg.hide();
         }, 120.0F, 48.0F).padRight(8.0F);
         B.button(bt, "返回", "Back", () -> {
            playTask[0].cancel();
            dlg.hide();
         }, 90.0F, 48.0F);
         t.add(bt).center().padTop(10.0F);
         dlg.show();
      } catch (Throwable t) {
         // 11/1 取证：Error 类异常（如 StackOverflowError）原会被 arc 静默吞掉 → 落盘拿栈定位
         try {
            java.io.PrintWriter pw = new java.io.PrintWriter(new java.io.FileWriter("C:\\Users\\mengboyu\\Desktop\\框架\\anim_err.log", true));
            pw.println("=== " + new java.util.Date() + " ===");
            t.printStackTrace(pw);
            pw.close();
         } catch (Exception ignored) {
         }
         Vars.ui.showInfoToast("动画编辑打开失败: " + t, 2.5F);
      }
   }

   // arc JsonValue.addChild 对同名键是追加而非覆盖（get 取第一个=旧值）；hasChild 恒 false 不可用
   // → 按索引遍历 remove(int) 循环删净同名键再追加（覆盖式写入）
   private static void setChild(JsonValue obj, String key, JsonValue val) {
      while (true) {
         int idx = -1;
         JsonValue c = obj.child;
         int i = 0;
         while (c != null) {
            if (key.equals(c.name)) {
               idx = i;
               break;
            }
            c = c.next;
            i++;
         }
         if (idx < 0) {
            break;
         }
         obj.remove(idx);
      }
      obj.addChild(key, val);
   }

   // ============ 部件（贴图）合成画布 / 部件行 / 每贴图独立动画数据 ============
   // 每个贴图（主体或层）都是一个部件：动画数据 root.texAnim.<贴图名>；旧单层格式自动迁移
   private static JsonValue getTexAnim(JsonValue root, String texName) {
      JsonValue ta = root.get("texAnim");
      if (ta == null) {
         ta = new JsonValue(JsonValue.ValueType.object);
         root.addChild("texAnim", ta);
      }
      // 旧单层格式（texAnim 顶层直接含 frameCount/tracks/kf）→ 迁移为 texAnim.<贴图名>
      if (ta.get("frameCount") != null || ta.get("tracks") != null || ta.get("kf") != null) {
         String oldJson = ta.toJson(JsonWriter.OutputType.json);
         root.remove("texAnim");
         JsonValue nta = new JsonValue(JsonValue.ValueType.object);
         nta.addChild(texName, new JsonReader().parse(oldJson));
         root.addChild("texAnim", nta);
         ta = nta;
      }
      JsonValue sub = ta.get(texName);
      if (sub == null) {
         sub = new JsonValue(JsonValue.ValueType.object);
         ta.addChild(texName, sub);
      }
      return sub;
   }

   // 子部件查找（texAnim.<贴图名>.parts 数组；name=贴图名）
   private static JsonValue findPart(JsonValue anim, String name) {
      JsonValue parts = anim.get("parts");
      if (parts != null) {
         for (JsonValue c : parts) {
            if (name.equals(c.getString("name", ""))) {
               return c;
            }
         }
      }
      return null;
   }

   // 主体基础参数（texAnim.<贴图名>.main）：画布上主体的 位置/缩放/旋转 直接编辑（无则建默认）
   private static JsonValue getMain(JsonValue anim) {
      JsonValue m = anim.get("main");
      if (m == null) {
         m = new JsonValue(JsonValue.ValueType.object);
         m.addChild("x", new JsonValue(0.0));
         m.addChild("y", new JsonValue(0.0));
         m.addChild("sx", new JsonValue(1.0));
         m.addChild("sy", new JsonValue(1.0));
         m.addChild("rot", new JsonValue(0.0));
         anim.addChild("main", m);
      }
      return m;
   }

   // 画布加图（本地工程贴图；位置 cx,cy 为中心）
   private static Image addTexImageA(arc.scene.ui.layout.WidgetGroup g, Path p, int w, int h, float cx, float cy) {
      try {
         if (p == null) {
            return null;
         }
         Pixmap px = new Pixmap(new Fi(p.toFile()));
         Texture t = new Texture(px);
         px.dispose();
         Image im = new Image(new TextureRegion(t));
         im.setSize(w, h);
         im.setPosition(cx - w / 2.0F, cy - h / 2.0F);
         g.addChild(im);
         return im;
      } catch (Exception e) {
         return null;
      }
   }

   // 合成画布：主体（当前编辑贴图）+ 子部件（parts）；子部件可 选中（点击）/拖动（改 x/y）/滚轮（改 sx/sy）
   // 便捷角度环（11/1 用户：方向范围太小 → 借用武器贴图圆弧线按钮；160×160 圆环，拖拽环上一点设角度）
   /** 贴图像素 -> 画布本地坐标（绕贴图 Image 中心、逆时针 rot 度；y 轴朝上，贴图 y 朝下） */
   public static float[] texToCanvas(float px, float py, float texW, float texH, float cx, float cy, float w, float h, float rot) {
      float dx = (px / (texW <= 0.0F ? 1.0F : texW) - 0.5F) * w;
      float dy = (0.5F - py / (texH <= 0.0F ? 1.0F : texH)) * h;
      float c = arc.math.Mathf.cosDeg(rot), s = arc.math.Mathf.sinDeg(rot);
      return new float[]{cx + dx * c - dy * s, cy + dx * s + dy * c};
   }

   /** 画布本地坐标 -> 贴图像素（texToCanvas 的反变换），结果夹在贴图范围内 */
   public static float[] canvasToTex(float lx, float ly, float texW, float texH, float cx, float cy, float w, float h, float rot) {
      if (w <= 0.0F || h <= 0.0F || texW <= 0.0F || texH <= 0.0F) {
         return new float[]{0.0F, 0.0F};
      }
      float ddx = lx - cx, ddy = ly - cy;
      float c = arc.math.Mathf.cosDeg(rot), s = arc.math.Mathf.sinDeg(rot);
      float ux = ddx * c + ddy * s, uy = -ddx * s + ddy * c;
      float tx = Math.max(0.0F, Math.min(texW, (ux / w + 0.5F) * texW));
      float ty = Math.max(0.0F, Math.min(texH, (0.5F - uy / h) * texH));
      return new float[]{tx, ty};
   }

   // 点染圆心标记：画布上的准星，可拖动 = 写 stainX/stainY（贴图坐标），松手重建画布同步数值框
   private static class StainDot extends Image {
      static TextureRegion dotTex;
      final JsonValue anim;
      final Image[] selImg;
      final float[] texWh;
      final Runnable live;
      final Runnable onRelease;
      static final int SZ = 26;

      static TextureRegion tex() {
         if (dotTex != null) {
            return dotTex;
         }
         int n = SZ;
         Pixmap p = new Pixmap(n, n);
         float c0 = n / 2.0F;
         for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
               float dx = x - c0 + 0.5F, dy = c0 - 0.5F - y;
               float r = (float) Math.sqrt(dx * dx + dy * dy);
               boolean ring = r >= 8.0F && r <= 9.6F;
               boolean cross = ((Math.abs(dx) <= 0.8F || Math.abs(dy) <= 0.8F) && r <= 11.0F);
               boolean core = r <= 1.6F;
               if (ring || core) {
                  p.setRaw(x, y, Color.rgba8888(1.0F, 0.86F, 0.15F, 0.95F));
               } else if (cross) {
                  p.setRaw(x, y, Color.rgba8888(1.0F, 0.86F, 0.15F, 0.55F));
               } else {
                  p.setRaw(x, y, 0);
               }
            }
         }
         dotTex = new TextureRegion(new Texture(p));
         p.dispose();
         return dotTex;
      }

      StainDot(JsonValue a, Image[] sel, float[] tw, Runnable lv, Runnable rel) {
         super(tex());
         anim = a;
         selImg = sel;
         texWh = tw;
         live = lv;
         onRelease = rel;
         setSize(SZ, SZ);
         setOrigin(Align.center);
         touchable = arc.scene.event.Touchable.enabled;
         addListener(new ClickListener() {
            @Override
            public boolean touchDown(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
               applyStage(e.stageX, e.stageY);
               return true;
            }

            @Override
            public void touchDragged(InputEvent e, float x, float y, int pointer) {
               applyStage(e.stageX, e.stageY);
            }

            @Override
            public void touchUp(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
               if (onRelease != null) {
                  onRelease.run();
               }
            }
         });
         setPosition(200.0F - SZ / 2.0F, 200.0F - SZ / 2.0F);
      }

      @Override
      public void act(float delta) {
         super.act(delta);
         syncPos();
      }

      // 圆心在画布的本地坐标：贴图像素 -> 贴图 Image 的当前 位置/缩放/旋转
      void syncPos() {
         Image im = selImg[0];
         JsonValue tr = stainTrack(anim);
         if (im == null || tr == null || texWh[0] <= 0.0F || texWh[1] <= 0.0F) {
            visible = false;
            return;
         }
         visible = true;
         float[] p = texToCanvas(tr.getFloat("stainX", texWh[0] / 2.0F), tr.getFloat("stainY", texWh[1] / 2.0F),
            texWh[0], texWh[1], im.x + im.getWidth() / 2.0F, im.y + im.getHeight() / 2.0F,
            im.getWidth() * im.scaleX, im.getHeight() * im.scaleY, im.rotation);
         setPosition(p[0] - SZ / 2.0F, p[1] - SZ / 2.0F);
      }

      // 屏幕坐标 -> 贴图坐标（逆变换：减去中心、反向旋转、除以显示尺寸）
      void applyStage(float sx, float sy) {
         Image im = selImg[0];
         JsonValue tr = stainTrack(anim);
         arc.scene.Element par = parent;
         if (im == null || tr == null || par == null) {
            return;
         }
         arc.math.geom.Vec2 v2 = new arc.math.geom.Vec2(sx, sy);
         par.stageToLocalCoordinates(v2);
         float[] tp = canvasToTex(v2.x, v2.y, texWh[0], texWh[1],
            im.x + im.getWidth() / 2.0F, im.y + im.getHeight() / 2.0F,
            im.getWidth() * im.scaleX, im.getHeight() * im.scaleY, im.rotation);
         setChild(tr, "stainX", new JsonValue(tp[0]));
         setChild(tr, "stainY", new JsonValue(tp[1]));
         if (live != null) {
            live.run();
         }
         syncPos();
      }
   }

   // 点染半径手柄：圆心处一圈黄环（半径=当前渐变长度），抓住环拖动直接改 stainLen（贴图像素）；
   // 未设长度时显示"自动包满贴图"近似圆，抓住即转手动长度。只有抓在环上才接管事件，内部放行不挡贴图拖动。
   private static class StainRing extends Image {
      static TextureRegion ringTex;
      final JsonValue anim;
      final Image[] selImg;
      final float[] texWh;
      final Runnable live;
      final Runnable onRelease;

      static TextureRegion tex() {
         if (ringTex != null) {
            return ringTex;
         }
         int n = 128;
         Pixmap p = new Pixmap(n, n);
         float c0 = n / 2.0F;
         for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
               float dx = x - c0 + 0.5F, dy = c0 - 0.5F - y;
               float r = (float) Math.sqrt(dx * dx + dy * dy);
               if (r >= 58.0F && r <= 61.0F) {
                  p.setRaw(x, y, Color.rgba8888(1.0F, 0.86F, 0.15F, 0.8F));
               } else {
                  p.setRaw(x, y, 0);
               }
            }
         }
         ringTex = new TextureRegion(new Texture(p));
         p.dispose();
         return ringTex;
      }

      StainRing(JsonValue a, Image[] sel, float[] tw, Runnable lv, Runnable rel) {
         super(tex());
         anim = a;
         selImg = sel;
         texWh = tw;
         live = lv;
         onRelease = rel;
         setOrigin(Align.center);
         touchable = arc.scene.event.Touchable.enabled;
         addListener(new ClickListener() {
            @Override
            public boolean touchDown(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
               float cx = getWidth() / 2.0F, cy = getHeight() / 2.0F;
               float d = (float) Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy));
               if (Math.abs(d - cx) > 26.0F) {
                  return false; // 只有抓在环上才接管，内部放行
               }
               applyStage(e.stageX, e.stageY);
               return true;
            }

            @Override
            public void touchDragged(InputEvent e, float x, float y, int pointer) {
               applyStage(e.stageX, e.stageY);
            }

            @Override
            public void touchUp(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
               if (onRelease != null) {
                  onRelease.run();
               }
            }
         });
      }

      @Override
      public void act(float delta) {
         super.act(delta);
         syncPos();
      }

      void syncPos() {
         Image im = selImg[0];
         JsonValue tr = stainTrack(anim);
         if (im == null || tr == null || texWh[0] <= 0.0F || texWh[1] <= 0.0F) {
            visible = false;
            return;
         }
         visible = true;
         float len = tr.getFloat("stainLen", -1.0F);
         float r = len > 0.0F ? len : (float) Math.sqrt((texWh[0] / 2.0F) * (texWh[0] / 2.0F) + (texWh[1] / 2.0F) * (texWh[1] / 2.0F));
         float s = (im.getWidth() * im.scaleX) / texWh[0];
         float dispR = Math.max(6.0F, r * s);
         float[] ctr = texToCanvas(tr.getFloat("stainX", texWh[0] / 2.0F), tr.getFloat("stainY", texWh[1] / 2.0F),
            texWh[0], texWh[1], im.x + im.getWidth() / 2.0F, im.y + im.getHeight() / 2.0F,
            im.getWidth() * im.scaleX, im.getHeight() * im.scaleY, im.rotation);
         setSize(dispR * 2.0F, dispR * 2.0F);
         setPosition(ctr[0] - dispR, ctr[1] - dispR);
      }

      void applyStage(float sx, float sy) {
         Image im = selImg[0];
         JsonValue tr = stainTrack(anim);
         arc.scene.Element par = parent;
         if (im == null || tr == null || par == null) {
            return;
         }
         arc.math.geom.Vec2 v2 = new arc.math.geom.Vec2(sx, sy);
         par.stageToLocalCoordinates(v2);
         float[] ctr = texToCanvas(tr.getFloat("stainX", texWh[0] / 2.0F), tr.getFloat("stainY", texWh[1] / 2.0F),
            texWh[0], texWh[1], im.x + im.getWidth() / 2.0F, im.y + im.getHeight() / 2.0F,
            im.getWidth() * im.scaleX, im.getHeight() * im.scaleY, im.rotation);
         float dpx = (float) Math.sqrt((v2.x - ctr[0]) * (v2.x - ctr[0]) + (v2.y - ctr[1]) * (v2.y - ctr[1]));
         float s = (im.getWidth() * im.scaleX) / texWh[0];
         float r = Math.max(2.0F, dpx / Math.max(s, 0.001F));
         setChild(tr, "stainLen", new JsonValue(r));
         if (live != null) {
            live.run();
         }
         syncPos();
      }
   }

   private static class AngRingActor extends Image {
      static TextureRegion ringTex;
      final String tp; // move / rotate
      final JsonValue tr;
      final Runnable done; // touchUp 后刷新（重建画布同步显示）

      static TextureRegion tex() {
         if (ringTex != null) {
            return ringTex;
         }
         Pixmap p = new Pixmap(220, 220);
         for (int y = 0; y < 220; y++) {
            for (int x = 0; x < 220; x++) {
               float dx = x - 110.0F, dy = 109.0F - y;
               float r = (float) Math.sqrt(dx * dx + dy * dy);
               // 更宽更亮的弧带：沿圆弧延伸（用户：圆弧线太小 → 放大并沿圆弧延长）
               if (r >= 100.0F && r <= 114.0F) {
                  p.setRaw(x, y, Color.rgba8888(0.95F, 0.85F, 0.3F, 0.95F));
               } else {
                  p.setRaw(x, y, 0);
               }
            }
         }
         ringTex = new TextureRegion(new Texture(p));
         return ringTex;
      }

      AngRingActor(String t, JsonValue tr2, Runnable d) {
         super(tex());
         tp = t;
         tr = tr2;
         done = d;
         setSize(220.0F, 220.0F);
         addListener(new ClickListener() {
            @Override
            public boolean touchDown(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
               apply(x, y);
               return true;
            }

            @Override
            public void touchDragged(InputEvent e, float x, float y, int pointer) {
               apply(x, y);
            }

            @Override
            public void touchUp(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
               if (done != null) {
                  done.run();
               }
            }
         });
      }

      void apply(float x, float y) {
         float deg = -(float) Math.toDegrees(Math.atan2(y - 110.0F, x - 110.0F)); // 视觉顺时针角：0=右、90=下
         if (deg < 0.0F) {
            deg += 360.0F;
         }
         if (tp.equals("move")) {
            setChild(tr, "dirAng", new JsonValue(deg));
            applySpeedToEnd(tr); // 11/1：方向变 → 目的值（endX/endY）同步落盘
         } else if (tp.equals("rotate")) {
            // 上弧 0..180 = 顺时针量、下弧 180..360 = 逆时针量
            if (deg <= 180.0F) {
               setChild(tr, "dir", new JsonValue("cw"));
               setChild(tr, "amount", new JsonValue(Math.max(deg, 1.0F)));
            } else {
               setChild(tr, "dir", new JsonValue("ccw"));
               setChild(tr, "amount", new JsonValue(Math.max(360.0F - deg, 1.0F)));
            }
            setEndFromAmount(tr); // 11/1：方向+角度 → 目的角（endRot）同步落盘
         }
      }
   }

   // 便捷按钮叠加（11/1 用户：箭头/矩形/1/4圆弧线/变色，选中相应动作后默认显示、可取消显示）
   private static void addQuickControls(arc.scene.ui.layout.WidgetGroup grp, JsonValue anim, String mainName, String[] selTex, float[] disp, JsonValue[] selTrack, boolean[] showQuick, Runnable refresh, Runnable refreshTracks, Runnable previewColor, float[] texWh, Runnable stainLive, Image[] selImg) {
      if (selTrack == null || selTrack[0] == null) {
         return;
      }
      if (showQuick == null || !showQuick[0]) {
         return;
      }
      JsonValue tr = selTrack[0];
      String tp = tr.getString("type", "move");
      boolean speedMode = "speed".equals(tr.getString("editMode", "end")); // 11/1：速度模式→目的值由速度算出且锁定，便捷控件（目的值辅助）隐藏防绕过
      if (tp.equals("move")) {
         // 11/1 v2：角度环+指向箭头 = 速度模式专属（角度快捷编辑）；目标值模式隐藏环/箭头
         // 调整位置快捷箭头 ▲▼◀▶ 两模式都显示（目标值模式=快捷编辑目标位置；速度模式=快捷设角度 0/90/180/270）
         Label angLb = new Label(dirAngText(tr));
         angLb.setColor(Color.orange);
         angLb.setPosition(200.0F - 60.0F, 368.0F);
         grp.addChild(angLb);
         // ▲ 在画布顶部（arc y-up）、▼ 在底部（10/31 曾因 y 坐标与符号颠倒造成"方向错了"视觉，已修正）
         addQuickArrow(grp, anim, mainName, selTex, selImg, disp, "▲", 200.0F - 32.0F, 400.0F - 70.0F, "y", refresh);
         addQuickArrow(grp, anim, mainName, selTex, selImg, disp, "▼", 200.0F - 32.0F, 6.0F, "y", refresh);
         addQuickArrow(grp, anim, mainName, selTex, selImg, disp, "◀", 6.0F, 200.0F - 32.0F, "x", refresh);
         addQuickArrow(grp, anim, mainName, selTex, selImg, disp, "▶", 400.0F - 70.0F, 200.0F - 32.0F, "x", refresh);
         if (speedMode) {
            // 速度模式：角度环 + 指向箭头（方向=角度编辑，拖动环设任意角 → 目标位置随角度重算）
            AngRingActor ring = new AngRingActor("move", tr, refresh);
            ring.setPosition(200.0F - 110.0F, 200.0F - 110.0F);
            grp.addChild(ring);
            Image arw = new Image(dirArrowTex());
            arw.setPosition(200.0F - 24.0F, 200.0F - 24.0F);
            arw.setOrigin(24.0F, 24.0F);
            arw.setRotation(360.0F - trackAngle(tr));
            grp.addChild(arw);
         }
      } else if (tp.equals("rotate")) {
         if (speedMode) {
            return;
         }
         AngRingActor ring = new AngRingActor("rotate", tr, refresh);
         ring.setPosition(200.0F - 80.0F, 200.0F - 80.0F);
         grp.addChild(ring);
         Label rotLb = new Label(rotAmtText(tr));
         rotLb.setColor(Color.orange);
         rotLb.setPosition(200.0F - 60.0F, 368.0F);
         grp.addChild(rotLb);
      } else if (tp.equals("scale")) {
         if (speedMode) {
            return;
         }
         Button b1 = new Button();
         Table t1 = new Table();
         t1.add("放大+").fontScale(0.8F);
         b1.add(t1);
         b1.setSize(74.0F, 40.0F);
         b1.setPosition(270.0F, 290.0F);
         b1.clicked(() -> {
            setChild(tr, "dir", new JsonValue("in"));
            setChild(tr, "amount", new JsonValue(Math.max(tr.getFloat("amount", 2.0F) * 1.5F, 1.0F)));
            applyAmountToEnd(tr); // 11/1：倍率变 → 目的缩放+速度 同步落盘
            if (refresh != null) {
               refresh.run();
            }
            if (refreshTracks != null) {
               refreshTracks.run(); // 行内倍率框同步刷新
            }
         });
         grp.addChild(b1);
         Button b2 = new Button();
         Table t2 = new Table();
         t2.add("缩小−").fontScale(0.8F);
         b2.add(t2);
         b2.setSize(74.0F, 40.0F);
         b2.setPosition(270.0F, 250.0F);
         b2.clicked(() -> {
            setChild(tr, "dir", new JsonValue("out"));
            setChild(tr, "amount", new JsonValue(Math.max(tr.getFloat("amount", 2.0F) / 1.5F, 1.0F)));
            applyAmountToEnd(tr); // 11/1：倍率变 → 目的缩放+速度 同步落盘
            if (refresh != null) {
               refresh.run();
            }
            if (refreshTracks != null) {
               refreshTracks.run();
            }
         });
         grp.addChild(b2);
      } else if (tp.equals("color")) {
         // 11/1：变色简易编辑 = 起点/终点色块（点击弹 RGBA 选色器）+ R/G/B/A 长条滑块（精调，实时预览）
         // 11/1 用户：删去右侧竖排"原色/红/绿/蓝/透明"5 个预设（压预览右缘），改由色块+滑块控制
         // R/G/B/A 长条滑块——间距拉大到 36px，宽 160px 左移避开中间向下箭头；拖动即写 end* 并实时刷色
         addColorSlider(grp, tr, "R", "endR", 8.0F, 80.0F, refreshTracks, previewColor);
         addColorSlider(grp, tr, "G", "endG", 8.0F, 44.0F, refreshTracks, previewColor);
         addColorSlider(grp, tr, "B", "endB", 8.0F, 8.0F, refreshTracks, previewColor);
         addColorSlider(grp, tr, "A", "endA", 8.0F, -28.0F, refreshTracks, previewColor);
         // 变色速率曲线（与帧率无关）：线性 / y=x² 加速 / y=√x 减速；stainRate=渐变陡缓倍率（匀速/变速都生效）
         easeBtn(grp, tr, "速率:线性", "linear", 30.0F, 286.0F, refreshTracks, stainLive);
         easeBtn(grp, tr, "加速", "quad", 112.0F, 286.0F, refreshTracks, stainLive);
         easeBtn(grp, tr, "减速", "sqrt", 156.0F, 286.0F, refreshTracks, stainLive);
         // 速率大小：stainRate 0.1~3.0（1=默认；>1 颜色变化平缓；<1 颜色变化急），实时刷点染叠加层
         addStainRateField(grp, tr, 206.0F, 286.0F, refreshTracks, stainLive);
         // 点染模式：显示 X/Y 坐标 + 4方向箭头微调（点染=只改以该点为中心的圆形区域颜色）
         if (tr.getBoolean("stain", false)) {
            addStainControls(grp, tr, refreshTracks, previewColor, refresh, texWh, stainLive, selImg);
         }
      }
   }

   // 点染坐标控件：X/Y 数值框 + 上下左右箭头（可拖动连续改坐标，也可点一下 ±1）
   private static void addStainControls(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, Runnable refreshTracks, Runnable previewColor, Runnable refresh, float[] texWh, Runnable stainLive, Image[] selImg) {
      Table wrap = new Table();
      wrap.add("点染X").fontScale(0.75F).padRight(3.0F);
      final TextField[] xf = {new TextField(fmtNum(tr.getFloat("stainX", texWh[0] / 2.0F)))};
      xf[0].setMaxLength(7);
      xf[0].changed(() -> {
         try { setChild(tr, "stainX", new JsonValue(Float.parseFloat(xf[0].getText()))); } catch (Exception e) {}
         if (stainLive != null) { stainLive.run(); }
      });
      wrap.add(xf[0]).width(56.0F).height(22.0F).padRight(6.0F);
      wrap.add("Y").fontScale(0.75F).padRight(3.0F);
      final TextField[] yf = {new TextField(fmtNum(tr.getFloat("stainY", texWh[1] / 2.0F)))};
      yf[0].setMaxLength(7);
      yf[0].changed(() -> {
         try { setChild(tr, "stainY", new JsonValue(Float.parseFloat(yf[0].getText()))); } catch (Exception e) {}
         if (stainLive != null) { stainLive.run(); }
      });
      wrap.add(yf[0]).width(56.0F).height(22.0F).padRight(6.0F);
      // 渐变长度（贴图像素）：空=自动包满贴图；填 5=5px 内突变；越大渐变越长
      wrap.add("长度").fontScale(0.75F).padRight(3.0F);
      final TextField[] lf = {new TextField(tr.getFloat("stainLen", -1.0F) > 0.0F ? fmtNum(tr.getFloat("stainLen", -1.0F)) : "")};
      lf[0].setMaxLength(5);
      lf[0].setMessageText("自动");
      lf[0].changed(() -> {
         String t = lf[0].getText().trim();
         if (t.isEmpty()) { removeKey(tr, "stainLen"); }
         else { try { setChild(tr, "stainLen", new JsonValue(Math.max(0.0F, Float.parseFloat(t)))); } catch (Exception e) {} }
         if (stainLive != null) { stainLive.run(); }
      });
      wrap.add(lf[0]).width(44.0F).height(22.0F).padRight(6.0F);
      // 4方向箭头：摆在预览图上下左右（可拖动连续改坐标，点一下 ±1；画布 400x400、中心 200,200）
      Runnable nudge = () -> {
         xf[0].setText(fmtNum(tr.getFloat("stainX", texWh[0] / 2.0F)));
         yf[0].setText(fmtNum(tr.getFloat("stainY", texWh[1] / 2.0F)));
         if (refreshTracks != null) refreshTracks.run();
         // 11/1 断触根因：原调 refresh.run() 重建整个画布 -> 箭头按钮被销毁重建 -> pointer capture 丢失 -> 一拖出按钮就断。
         // 改为 stainLive.run()：只刷新点染叠加层纹理，不重建画布，箭头按钮对象存活，capture 持续（同武器箭头 moveTarget 不重建 UI）。
         if (stainLive != null) stainLive.run();
      };
      stainArrow(grp, tr, "▲", "y", -1.0F, 200.0F - 24.0F, 400.0F - 56.0F, selImg, texWh, nudge);
      stainArrow(grp, tr, "▼", "y", 1.0F, 200.0F - 24.0F, 8.0F, selImg, texWh, nudge);
      stainArrow(grp, tr, "◀", "x", -1.0F, 8.0F, 200.0F - 24.0F, selImg, texWh, nudge);
      stainArrow(grp, tr, "▶", "x", 1.0F, 400.0F - 56.0F, 200.0F - 24.0F, selImg, texWh, nudge);
      // 起点色/终点色：方形色块（点击弹 RGBA 选色器）；起点本色=无 stainFrom*（圆外原色、圆内渐到目标色）
      // 11/1 用户：删去"白/红/绿/蓝"4 个起点预设；"起点:本色"改为色块；新增"终点"色块（=endR/G/B/A）
      addColorSwatch(grp, tr, true, 8.0F, 318.0F, stainLive, previewColor, refreshTracks);
      addColorSwatch(grp, tr, false, 78.0F, 318.0F, stainLive, previewColor, refreshTracks);
      wrap.setPosition(8.0F, 370.0F);
      grp.addChild(wrap);
   }

   // 点染微调箭头：48px 方钮摆在预览图四周；可拖动连续改坐标（武器贴图箭头拖拽逻辑），点一下 ±1
   private static void stainArrow(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, String ch, String axis, float dir, float x, float y, Image[] selImg, float[] texWh, Runnable nudge) {
      Button b = new Button();
      Table t = new Table();
      t.add(ch).fontScale(1.4F);
      b.add(t);
      b.setSize(48.0F, 48.0F);
      b.setPosition(x, y);
      final boolean[] dragged = {false};
      final float[] startVal = {0.0F};
      final float[] lastStage = {0.0F, 0.0F};
      b.addListener(new ClickListener() {
         @Override
         public boolean touchDown(InputEvent e, float ex, float ey, int pointer, arc.input.KeyCode code) {
            startVal[0] = tr.getFloat(axis.equals("x") ? "stainX" : "stainY", axis.equals("x") ? texWh[0] / 2.0F : texWh[1] / 2.0F);
            lastStage[0] = e.stageX;
            lastStage[1] = e.stageY;
            dragged[0] = false;
            return super.touchDown(e, ex, ey, pointer, code);
         }

         @Override
         public void touchDragged(InputEvent e, float ex, float ey, int pointer) {
            Image im = selImg[0];
            if (im == null) {
               return;
            }
            float s = (im.getWidth() * im.scaleX) / Math.max(texWh[0], 1.0F);
            // 舞台坐标直接映射贴图像素：x=dxStage（向右为正），y=dyStage（向下为正，与 Pixmap y 同向）
            // 不乘 dir——拖拽方向=鼠标方向；dir 仅用于点击 ±1（▲向上=stainY-1，▼向下=stainY+1）
            float dxStage = e.stageX - lastStage[0];
            float dyStage = e.stageY - lastStage[1];
            lastStage[0] = e.stageX;
            lastStage[1] = e.stageY;
            float screenDelta = axis.equals("x") ? dxStage : dyStage;
            startVal[0] += screenDelta / Math.max(s, 0.001F);
            setChild(tr, axis.equals("x") ? "stainX" : "stainY", new JsonValue(startVal[0]));
            dragged[0] = true;
            if (nudge != null) {
               nudge.run();
            }
         }

         @Override
         public void clicked(InputEvent e, float x, float y) {
            if (dragged[0]) {
               return;
            }
            String key = axis.equals("x") ? "stainX" : "stainY";
            setChild(tr, key, new JsonValue(tr.getFloat(key, axis.equals("x") ? texWh[0] / 2.0F : texWh[1] / 2.0F) + dir));
            if (nudge != null) {
               nudge.run();
            }
         }
      });
      grp.addChild(b);
   }

   // 点染起点色按钮：本色=删 stainFrom*（回退"圆外原色→目标色"）；选色=写 stainFromR/G/B（圆内先刷起点色）
   private static void stainFromBtn(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, String label, float r, float g, float b, float x, float y, Runnable live) {
      Button btn = new Button();
      Table t = new Table();
      t.add(label).fontScale(0.75F);
      btn.add(t);
      btn.setSize(label.length() > 2 ? 64.0F : 40.0F, 22.0F);
      btn.setPosition(x, y);
      btn.clicked(() -> {
         if (r < 0.0F) {
            removeKey(tr, "stainFromR");
            removeKey(tr, "stainFromG");
            removeKey(tr, "stainFromB");
         } else {
            setChild(tr, "stainFromR", new JsonValue(r));
            setChild(tr, "stainFromG", new JsonValue(g));
            setChild(tr, "stainFromB", new JsonValue(b));
         }
         if (live != null) { live.run(); }
      });
      grp.addChild(btn);
   }

   // 1x1 白色纹理（缓存）：配合 Image.setColor(r,g,b,a) 画任意纯色块
   private static TextureRegion whiteTex;
   private static TextureRegion whiteTex() {
      if (whiteTex != null) return whiteTex;
      Pixmap p = new Pixmap(1, 1);
      p.setRaw(0, 0, Color.rgba8888(1.0F, 1.0F, 1.0F, 1.0F));
      whiteTex = new TextureRegion(new Texture(p));
      p.dispose();
      return whiteTex;
   }

   // 方形色块按钮（起点/终点色）：28x28 色块 + 小标签；点击弹 RGBA 选色器
   // isStart=true -> 读/写 stainFromR/G/B（本色=无字段=白）；false -> 读/写 endR/G/B/A（终点色=当前滑块值）
   private static void addColorSwatch(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, boolean isStart, float x, float y, Runnable stainLive, Runnable previewColor, Runnable refreshTracks) {
      float r, g, b, a;
      if (isStart) {
         r = tr.getFloat("stainFromR", 1.0F);
         g = tr.getFloat("stainFromG", 1.0F);
         b = tr.getFloat("stainFromB", 1.0F);
         a = 1.0F;
      } else {
         r = tr.getFloat("endR", 1.0F);
         g = tr.getFloat("endG", 1.0F);
         b = tr.getFloat("endB", 1.0F);
         a = tr.getFloat("endA", 1.0F);
      }
      Button btn = new Button();
      Table t = new Table();
      Image sw = new Image(whiteTex());
      sw.setColor(r, g, b, a);
      sw.setScaling(Scaling.stretch);
      t.add(sw).size(28.0F).padRight(3.0F);
      t.add(isStart ? "起点" : "终点").fontScale(0.7F).color(Color.lightGray);
      btn.add(t).left();
      btn.setSize(60.0F, 28.0F);
      btn.setPosition(x, y);
      btn.clicked(() -> openRgbaPicker(isStart ? "起点颜色" : "终点颜色", r, g, b, a, isStart, (nr, ng, nb, na) -> {
         if (isStart) {
            setChild(tr, "stainFromR", new JsonValue(nr));
            setChild(tr, "stainFromG", new JsonValue(ng));
            setChild(tr, "stainFromB", new JsonValue(nb));
            if (stainLive != null) stainLive.run();
         } else {
            setChild(tr, "endR", new JsonValue(nr));
            setChild(tr, "endG", new JsonValue(ng));
            setChild(tr, "endB", new JsonValue(nb));
            setChild(tr, "endA", new JsonValue(na));
            if (previewColor != null) previewColor.run();
            if (refreshTracks != null) refreshTracks.run();
         }
      }));
      grp.addChild(btn);
   }

   // RGBA 选色对话框：预览色块 + R/G/B/A 滑块（0..1），确定回调；起点色不调 alpha
   private static void openRgbaPicker(String title, float r0, float g0, float b0, float a0, boolean hideAlpha, Float4Consumer cb) {
      BaseDialog d = new BaseDialog(title);
      Table c = d.cont;
      c.defaults().pad(4.0F);
      final float[] cur = {r0, g0, b0, a0};
      Image prev = new Image(whiteTex());
      prev.setColor(cur[0], cur[1], cur[2], hideAlpha ? 1.0F : cur[3]);
      prev.setScaling(Scaling.stretch);
      c.add(prev).size(64.0F, 64.0F).padBottom(6.0F).row();
      c.add("R").left();
      Slider rs = new Slider(0.0F, 1.0F, 0.01F, false);
      rs.setValue(cur[0]);
      c.add(rs).width(220.0F).row();
      c.add("G").left();
      Slider gs = new Slider(0.0F, 1.0F, 0.01F, false);
      gs.setValue(cur[1]);
      c.add(gs).width(220.0F).row();
      c.add("B").left();
      Slider bs = new Slider(0.0F, 1.0F, 0.01F, false);
      bs.setValue(cur[2]);
      c.add(bs).width(220.0F).row();
      Slider as = null;
      final Slider[] asWrap = {null};
      if (!hideAlpha) {
         c.add("A").left();
         as = new Slider(0.0F, 1.0F, 0.01F, false);
         as.setValue(cur[3]);
         c.add(as).width(220.0F).row();
         asWrap[0] = as;
      }
      Runnable upd = () -> {
         cur[0] = rs.getValue(); cur[1] = gs.getValue(); cur[2] = bs.getValue();
         cur[3] = asWrap[0] == null ? 1.0F : asWrap[0].getValue();
         prev.setColor(cur[0], cur[1], cur[2], hideAlpha ? 1.0F : cur[3]);
      };
      rs.changed(upd); gs.changed(upd); bs.changed(upd);
      if (as != null) as.changed(upd);
      d.addCloseButton();
      d.buttons.button("确定", () -> { cb.accept(cur[0], cur[1], cur[2], cur[3]); d.hide(); });
      d.show();
   }

   // RGBA 四参回调（lambda 用）
   private interface Float4Consumer { void accept(float r, float g, float b, float a); }

   // 变色速率曲线按钮：写 track 的 ease 字段（linear/quad/sqrt），两端预览同步；stainLive=实时刷新点染径向渐变
   private static void easeBtn(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, String label, String mode, float x, float y, Runnable refreshTracks, Runnable stainLive) {
      Button btn = new Button();
      Table t = new Table();
      t.add(label).fontScale(0.75F);
      btn.add(t);
      btn.setSize(label.length() > 3 ? 72.0F : 44.0F, 22.0F);
      btn.setPosition(x, y);
      btn.clicked(() -> {
         setChild(tr, "ease", new JsonValue(mode));
         if (stainLive != null) stainLive.run(); // 实时刷点染径向渐变
         if (refreshTracks != null) {
            refreshTracks.run();
         }
      });
      grp.addChild(btn);
   }

   // 点染速率大小输入框：stainRate 0.1~3.0，实时写盘+刷点染叠加层
   private static void addStainRateField(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, float x, float y, Runnable refreshTracks, Runnable stainLive) {
      Table w = new Table();
      w.add("速率").fontScale(0.7F).padRight(3.0F);
      final TextField f = new TextField(fmtNum(tr.getFloat("stainRate", 1.0F)));
      f.setWidth(40.0F);
      f.changed(() -> {
         try {
            float v = Float.parseFloat(f.getText().trim());
            v = Math.max(0.1F, Math.min(3.0F, v));
            setChild(tr, "stainRate", new JsonValue(v));
            if (stainLive != null) stainLive.run();
            if (refreshTracks != null) refreshTracks.run();
         } catch (Exception ignored) {
         }
      });
      w.add(f).width(40.0F);
      w.setPosition(x, y);
      grp.addChild(w);
   }

   // 变色滑块：长条（宽 280）+ 数值标签；拖动写 end* → previewColor 实时刷贴图色 → refreshTracks 同步行内输入框
   private static void addColorSlider(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, String label, String key, float x, float y, Runnable refreshTracks, Runnable previewColor) {
      Table wrap = new Table();
      wrap.add(label).fontScale(0.8F).padRight(4.0F);
      final Slider sl = new Slider(0.0F, 1.0F, 0.01F, false);
      sl.setValue(tr.getFloat(key, 1.0F));
      wrap.add(sl).width(160.0F).height(20.0F).padRight(4.0F);
      final Label valLb = new Label(fmtNum(tr.getFloat(key, 1.0F)));
      valLb.setFontScale(0.75F);
      wrap.add(valLb).width(36.0F);
      sl.changed(() -> {
         float v = sl.getValue();
         setChild(tr, key, new JsonValue(v));
         valLb.setText(fmtNum(v));
         if (previewColor != null) {
            previewColor.run(); // 实时把目标色刷到贴图
         }
         if (refreshTracks != null) {
            refreshTracks.run(); // 行内输入框同步
         }
      });
      wrap.setPosition(x, y);
      grp.addChild(wrap);
   }

   // 变色一键预设（简易编辑）：直接写目标色 endR/G/B/A；缺帧段的旧轨道顺手补 startFrame，
   // 否则 evalDim 的 trackAffectsDim 会把整轨当成"本维度无目的值"跳过（画布/游戏都无反应）。
   // refreshTracks = 重建动作行让行内输入框同步；previewColor = 直接把目标色刷到贴图（实时预览）。
   private static void addColorPreset(arc.scene.ui.layout.WidgetGroup grp, JsonValue tr, String label, float r, float g, float b, float a, float x, float y, Runnable refresh, Runnable refreshTracks, Runnable previewColor) {
      Button btn = new Button();
      Table t = new Table();
      t.add(label).fontScale(0.8F);
      btn.add(t);
      btn.setSize(74.0F, 40.0F);
      btn.setPosition(x, y);
      btn.clicked(() -> {
         setChild(tr, "endR", new JsonValue(r));
         setChild(tr, "endG", new JsonValue(g));
         setChild(tr, "endB", new JsonValue(b));
         setChild(tr, "endA", new JsonValue(a));
         if (tr.get("startFrame") == null) {
            setChild(tr, "startFrame", new JsonValue(0)); // 有帧段即走串联分支（末帧默认 fc-1），渐变才有终点
         }
         if (refresh != null) {
            refresh.run();
         }
         if (refreshTracks != null) {
            refreshTracks.run(); // 重建动作行，行内 R/G/B/A 输入框同步显示新值
         }
         if (previewColor != null) {
            previewColor.run(); // 直接刷目标色到贴图（绕过当前帧插值，实时可见）
         }
      });
      grp.addChild(btn);
   }

   // 位置箭头：墙体式"移动选中贴图基础位置"（非炮塔式方向设定）。拖动=按鼠标方向移动、实时跟手；
   // 只取本箭头轴向位移（垂直方向忽略→不会断触、不串扰）；拖动期间不重建画布（无断触），松手再同步其余 UI。
   private static void addQuickArrow(arc.scene.ui.layout.WidgetGroup grp, JsonValue anim, String mainName, String[] selTex, Image[] selImg, float[] disp, String ch, float x, float y, String axis, Runnable refresh) {
      Button b = new Button();
      Table t = new Table();
      t.add(ch).fontScale(1.3F);
      b.add(t);
      b.setSize(64.0F, 64.0F);
      b.setPosition(x, y);
      final boolean[] dragged = {false};
      final float[] last = {0.0F, 0.0F};
      b.addListener(new ClickListener() {
         @Override
         public boolean touchDown(InputEvent e, float ex, float ey, int pointer, arc.input.KeyCode code) {
            last[0] = e.stageX;
            last[1] = e.stageY;
            dragged[0] = false;
            return true;
         }

         @Override
         public void touchDragged(InputEvent e, float ex, float ey, int pointer) {
            Image im = selImg[0];
            if (im == null) {
               return;
            }
            float dx = e.stageX - last[0];
            float dy = e.stageY - last[1];
            last[0] = e.stageX;
            last[1] = e.stageY;
            // 只取本箭头轴向的位移（垂直分量直接忽略，因此存在垂直鼠标移动也不会断触）
            JsonValue node = selTex[0].equals(mainName) ? getMain(anim) : findPart(anim, selTex[0]);
            if (node == null) {
               node = getMain(anim);
            }
            if (node == null) {
               return;
            }
            float s = disp[0];
            if (axis.equals("y")) {
               float ny = node.getFloat("y", 0.0F) + dy / s;
               setChild(node, "y", new JsonValue(ny));
               im.setPosition(200.0F + node.getFloat("x", 0.0F) * s, 200.0F + ny * s, Align.center);
            } else {
               float nx = node.getFloat("x", 0.0F) + dx / s;
               setChild(node, "x", new JsonValue(nx));
               im.setPosition(200.0F + nx * s, 200.0F + node.getFloat("y", 0.0F) * s, Align.center);
            }
            dragged[0] = true;
            // 关键：拖动期间不调 refresh.run()（不重建画布）→ 箭头按钮存活、capture 持续、无断触
         }

         @Override
         public void clicked(InputEvent e, float x2, float y2) {
            if (dragged[0]) {
               return;
            }
            JsonValue node = selTex[0].equals(mainName) ? getMain(anim) : findPart(anim, selTex[0]);
            if (node == null) {
               node = getMain(anim);
            }
            if (node == null) {
               return;
            }
            // 点一下 ±1 游戏像素（▲=上=Y减；▼=下=Y加；◀=左=X减；▶=右=X加）—— 上下不再相同且反向
            if (axis.equals("y")) {
               setChild(node, "y", new JsonValue(node.getFloat("y", 0.0F) + (ch.equals("▲") ? -1.0F : 1.0F)));
            } else {
               setChild(node, "x", new JsonValue(node.getFloat("x", 0.0F) + (ch.equals("◀") ? -1.0F : 1.0F)));
            }
            if (refresh != null) {
               refresh.run();
            }
         }

         @Override
         public void touchUp(InputEvent e, float x2, float y2, int pointer, arc.input.KeyCode code) {
            // 松手再同步行/帧等其余 UI（拖动中已经实时跟手，无需重建画布）
            if (refresh != null) {
               refresh.run();
            }
         }
      });
      grp.addChild(b);
   }

   // 当前方向角度（0=右、90=下、180=左、270=上，屏幕 y-down）：dirAng 优先，否则 dir 映射
   private static float trackAngle(JsonValue tr) {
      if (tr.get("dirAng") != null) {
         return tr.getFloat("dirAng", 0.0F);
      }
      String d = tr.getString("dir", "right");
      return d.equals("right") ? 0.0F : (d.equals("left") ? 180.0F : (d.equals("up") ? 270.0F : 90.0F));
   }

   private static String dirCn(String d) {
      return d.equals("right") ? "右" : (d.equals("left") ? "左" : (d.equals("up") ? "上" : "下"));
   }

   // 便捷方向指示箭头贴图（48×48 三角朝右，配合 setRotation 指向当前角度）
   static TextureRegion dirArrowTex;
   static TextureRegion dirArrowTex() {
      if (dirArrowTex != null) {
         return dirArrowTex;
      }
      Pixmap p = new Pixmap(48, 48);
      for (int y = 0; y < 48; y++) {
         for (int x = 0; x < 48; x++) {
            float half = (x - 6.0F) * 16.0F / 38.0F;
            if (x >= 6 && Math.abs(y - 24.0F) <= half) {
               p.setRaw(x, y, Color.rgba8888(0.95F, 0.45F, 0.3F, 0.95F));
            } else {
               p.setRaw(x, y, 0);
            }
         }
      }
      dirArrowTex = new TextureRegion(new Texture(p));
      return dirArrowTex;
   }

   private static String dirAngText(JsonValue tr) {
      float ex = trackEndVal(tr, "endX", 0.0F), ey = trackEndVal(tr, "endY", 0.0F); // 11/1 v2：显示目标坐标（便捷编辑目标位置；精度收敛到2位小数，避免 float 长尾）
      String ang;
      if (tr.get("dirAng") != null) {
         ang = "角度 " + Math.round(tr.getFloat("dirAng", 0.0F)) + "°";
      } else {
         ang = "方向 " + dirCn(tr.getString("dir", "right"));
      }
      return ang + " 目标(" + fmt2(ex) + "," + fmt2(ey) + ")";
   }

   // 11/1 v2：2位小数收敛显示（坐标类，避免 1.8000001 这类 float 长尾）
   private static String fmt2(float v) {
      return fmtNum(Math.round(v * 100.0F) / 100.0F);
   }

   private static String rotAmtText(JsonValue tr) {
      boolean ccw = "ccw".equals(tr.getString("dir", "cw"));
      return "旋转 " + (ccw ? "-" : "+") + Math.round(tr.getFloat("amount", 45.0F)) + "°";
   }

   private static void buildPartsCanvas(arc.scene.ui.layout.WidgetGroup grp, ModState mod, String mainName, JsonValue anim, float[] disp, String[] selTex, Image[] selImg, Runnable refresh, Runnable refreshTracks, Runnable previewColor, JsonValue[] selTrack, boolean[] showQuick, Image[] stain, Runnable[] stainLive, Image[] stainMask) {
      grp.clearChildren();
      selImg[0] = null;
      Path mainP = findTexPng(mod, mainName);
      float mw = 96.0F, mh = 96.0F;   // 与主界面 renderTexLayerPreview 同回退值（主体缺失时 disp 一致）
      if (mainP != null) {
         try {
            Pixmap mp = new Pixmap(new Fi(mainP.toFile()));
            mw = mp.getWidth();
            mh = mp.getHeight();
            mp.dispose();
         } catch (Exception e) {
         }
      }
      disp[0] = Math.min(180.0F / Math.max(mw, 1.0F), 180.0F / Math.max(mh, 1.0F));
      Image main = addTexImageA(grp, mainP, (int) (mw * disp[0]), (int) (mh * disp[0]), 200.0F, 200.0F);
      if (main != null) {
         main.setOrigin(Align.center);
         final JsonValue fMain = getMain(anim);
         final float[] mBasePx = {mw, mh};
         main.setRotation(fMain.getFloat("rot", 0.0F));
         boolean msel = mainName.equals(selTex[0]);
         main.setColor(1, 1, 1, msel ? 1.0F : 0.9F);
         if (msel) {
            main.setScale(1.05F);
            selImg[0] = main;
         }
         main.setPosition(200.0F + fMain.getFloat("x", 0.0F) * disp[0], 200.0F + fMain.getFloat("y", 0.0F) * disp[0], Align.center);
         main.setSize((int) (mw * fMain.getFloat("sx", 1.0F) * disp[0]), (int) (mh * fMain.getFloat("sy", 1.0F) * disp[0]));
         main.touchable = arc.scene.event.Touchable.enabled;
         final Image fM = main;
         main.addListener(new ClickListener() {
            final float[] drag = {0, 0, 0, 0};
            boolean moved = false;

            @Override
            public boolean touchDown(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
               drag[0] = e.stageX;
               drag[1] = e.stageY;
               drag[2] = fMain.getFloat("x", 0.0F);
               drag[3] = fMain.getFloat("y", 0.0F);
               moved = false;
               return true;
            }

            @Override
            public void touchDragged(InputEvent e, float x, float y, int pointer) {
               moved = true;
               float nx = drag[2] + (e.stageX - drag[0]) / disp[0];
               float ny = drag[3] + (e.stageY - drag[1]) / disp[0];
               setChild(fMain, "x", new JsonValue(nx));
               setChild(fMain, "y", new JsonValue(ny));
               fM.setPosition(200.0F + nx * disp[0], 200.0F + ny * disp[0], Align.center);
            }

            @Override
            public void clicked(InputEvent e, float x, float y) {
               if (moved) {
                  return;
               }
               selTex[0] = mainName;
               refresh.run();
            }

            @Override
            public boolean scrolled(InputEvent e, float x, float y, float amtX, float amtY) {
               float k = amtY > 0 ? 1.1F : 0.9F;
               // 缩放下限=1 游戏像素点（sx=1/贴图宽；10/31 用户要求可缩至单像素）
               float nsx = Math.max(1.0F / Math.max(mBasePx[0], 1.0F), fMain.getFloat("sx", 1.0F) * k);
               float nsy = Math.max(1.0F / Math.max(mBasePx[1], 1.0F), fMain.getFloat("sy", 1.0F) * k);
               setChild(fMain, "sx", new JsonValue(nsx));
               setChild(fMain, "sy", new JsonValue(nsy));
               fM.setSize((int) (mBasePx[0] * nsx * disp[0]), (int) (mBasePx[1] * nsy * disp[0]));
               fM.setPosition(200.0F + fMain.getFloat("x", 0.0F) * disp[0], 200.0F + fMain.getFloat("y", 0.0F) * disp[0], Align.center);
               return true;
            }
         });
      }
      JsonValue parts = anim.get("parts");
      if (parts != null) {
         for (JsonValue pv : parts) {
            String nm = pv.getString("name", "");
            if (nm.isEmpty()) {
               continue;
            }
            Path lp = findTexPng(mod, nm);
            if (lp == null) {
               continue;
            }
            try {
               Pixmap lpix = new Pixmap(new Fi(lp.toFile()));
               float lw0 = lpix.getWidth() * pv.getFloat("sx", 1.0F) * disp[0];
               float lh0 = lpix.getHeight() * pv.getFloat("sy", 1.0F) * disp[0];
               lpix.dispose();
               final JsonValue fPv = pv;
               final float[] basePx = {lw0 / Math.max(pv.getFloat("sx", 1.0F), 0.001F), lh0 / Math.max(pv.getFloat("sy", 1.0F), 0.001F)};
               Image li = addTexImageA(grp, lp, (int) lw0, (int) lh0, 200.0F + pv.getFloat("x", 0.0F) * disp[0], 200.0F + pv.getFloat("y", 0.0F) * disp[0]);
               if (li == null) {
                  continue;
               }
               li.setOrigin(Align.center);
               li.setRotation(pv.getFloat("rot", 0.0F));
               boolean sel = nm.equals(selTex[0]);
               li.setColor(1, 1, 1, sel ? 1.0F : 0.9F);
               if (sel) {
                  li.setScale(1.05F);
                  selImg[0] = li;
               }
               li.touchable = arc.scene.event.Touchable.enabled;
               final Image fIm = li;
               li.addListener(new ClickListener() {
                  final float[] drag = {0, 0, 0, 0};
                  boolean moved = false;

                  @Override
                  public boolean touchDown(InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
                     drag[0] = e.stageX;
                     drag[1] = e.stageY;
                     drag[2] = fPv.getFloat("x", 0.0F);
                     drag[3] = fPv.getFloat("y", 0.0F);
                     moved = false;
                     return true;
                  }

                  @Override
                  public void touchDragged(InputEvent e, float x, float y, int pointer) {
                     moved = true;
                     float nx = drag[2] + (e.stageX - drag[0]) / disp[0];
                     float ny = drag[3] + (e.stageY - drag[1]) / disp[0];
                     setChild(fPv, "x", new JsonValue(nx));
                     setChild(fPv, "y", new JsonValue(ny));
                     fIm.setPosition(200.0F + nx * disp[0], 200.0F + ny * disp[0], Align.center);
                  }

                  @Override
                  public void clicked(InputEvent e, float x, float y) {
                     if (moved) {
                        return;
                     }
                     selTex[0] = nm;
                     refresh.run();
                  }

                  @Override
                  public boolean scrolled(InputEvent e, float x, float y, float amtX, float amtY) {
                     float k = amtY > 0 ? 1.1F : 0.9F;
                     // 缩放下限=1 游戏像素点（sx=1/贴图宽；basePx 含 ×disp，除以 disp 还原原始像素宽）
                     float lw = Math.max(basePx[0] / disp[0], 1.0F), lh = Math.max(basePx[1] / disp[0], 1.0F);
                     float nsx = Math.max(1.0F / lw, fPv.getFloat("sx", 1.0F) * k);
                     float nsy = Math.max(1.0F / lh, fPv.getFloat("sy", 1.0F) * k);
                     setChild(fPv, "sx", new JsonValue(nsx));
                     setChild(fPv, "sy", new JsonValue(nsy));
                     fIm.setSize((int) (basePx[0] * nsx * disp[0]), (int) (basePx[1] * nsy * disp[0]));
                     fIm.setPosition(200.0F + fPv.getFloat("x", 0.0F) * disp[0], 200.0F + fPv.getFloat("y", 0.0F) * disp[0], Align.center);
                     return true;
                  }
               });
            } catch (Exception e) {
            }
         }
      }
      // 便捷按钮（11/1：选中相应动作后默认显示、可取消显示）——按 selTrack 类型叠加 角度环/箭头/缩放/变色
      // 11/1 点染：选中贴图开了点染 -> 叠一层同尺寸"圆内点染层"（RGB=贴图、A=距离权重），随帧同变换单独染色
      stain[0] = null;
      // 点染坐标默认圆心=当前选中贴图的中心（子部件尺寸与主体不同时不能用主体尺寸）
      float[] texWh = {mw, mh};
      Path selP = mainName.equals(selTex[0]) ? null : findTexPng(mod, selTex[0]);
      if (selP != null) {
         try {
            Pixmap spx = new Pixmap(new Fi(selP.toFile()));
            texWh[0] = spx.getWidth();
            texWh[1] = spx.getHeight();
            spx.dispose();
         } catch (Exception e) {
         }
      }
      // 点染叠加层 = 原地换纹理：圆心拖动/改数值实时跟手，不重建画布
      final Runnable rebuildStain = () -> {
         if (selImg[0] == null) {
            return;
         }
         float[] spt = stainPoint(anim, -1.0F, -1.0F);
         Path stp = spt == null ? null : findTexPng(mod, selTex[0]);
         if (stp == null) {
            return;
         }
         try {
            JsonValue tr = stainTrack(anim);
            float len = tr == null ? -1.0F : tr.getFloat("stainLen", -1.0F);
            boolean hasFrom = tr != null && tr.get("stainFromR") != null;
            float fr = tr == null ? 1.0F : tr.getFloat("stainFromR", 1.0F);
            float fg = tr == null ? 1.0F : tr.getFloat("stainFromG", 1.0F);
            float fb = tr == null ? 1.0F : tr.getFloat("stainFromB", 1.0F);
            String ease = tr == null ? "linear" : tr.getString("ease", "linear");
            float rate = tr == null ? 1.0F : tr.getFloat("stainRate", 1.0F);
            Image ov = stain[0];
            if (ov == null) {
               ov = new Image();
               ov.setOrigin(Align.center);
               ov.touchable = arc.scene.event.Touchable.disabled;
               grp.addChild(ov);
               stain[0] = ov;
            }
            Pixmap raw = new Pixmap(new Fi(stp.toFile()));
            float stx = spt[0] < 0.0F ? texWh[0] / 2.0F : spt[0];
            float sty = spt[1] < 0.0F ? texWh[1] / 2.0F : spt[1];
            Pixmap msk = makeStainPixmap(raw, stx, sty, len, ease, rate);
            Texture tex = new Texture(msk);
            msk.dispose();
            ov.setDrawable(new TextureRegion(tex));
            // 画布重建会丢弃旧叠加层 Image：旧纹理不同则释放（否则每点一次箭头泄漏一张纹理）
            if (stainTexLive != null && stainTexLive != tex) {
               stainTexLive.dispose();
            }
            stainTexLive = tex;
            // 起点色蒙版层（可选）：圆内整块刷起点色
            Image mv = stainMask[0];
            if (hasFrom) {
               if (mv == null) {
                  mv = new Image();
                  mv.setOrigin(Align.center);
                  mv.touchable = arc.scene.event.Touchable.disabled;
                  grp.addChild(mv);
                  stainMask[0] = mv;
               }
               Pixmap mfm = makeStainMaskPixmap(raw, stx, sty, len, fr, fg, fb, ease, rate);
               Texture mft = new Texture(mfm);
               mfm.dispose();
               mv.setDrawable(new TextureRegion(mft));
               if (stainMaskTexLive != null && stainMaskTexLive != mft) {
                  stainMaskTexLive.dispose();
               }
               stainMaskTexLive = mft;
            } else if (mv != null) {
               grp.removeChild(mv);
               stainMask[0] = null;
            }
            raw.dispose();
            ov.setSize(selImg[0].getWidth(), selImg[0].getHeight());
            ov.setPosition(selImg[0].x, selImg[0].y, Align.bottomLeft);
            ov.setScale(selImg[0].scaleX, selImg[0].scaleY);
            ov.setRotation(selImg[0].rotation);
            if (stainMask[0] != null) {
               stainMask[0].setSize(selImg[0].getWidth(), selImg[0].getHeight());
               stainMask[0].setPosition(selImg[0].x, selImg[0].y, Align.bottomLeft);
               stainMask[0].setScale(selImg[0].scaleX, selImg[0].scaleY);
               stainMask[0].setRotation(selImg[0].rotation);
            }
         } catch (Exception e) {
         }
      };
      if (stainLive != null) {
         stainLive[0] = rebuildStain;
      }
      rebuildStain.run();
      // 点染圆心标记（画布上可拖动定位）：开了点染才出现
      if (selImg[0] != null && stainPoint(anim, -1.0F, -1.0F) != null) {
         grp.addChild(new StainRing(anim, selImg, texWh, rebuildStain, refresh));
         grp.addChild(new StainDot(anim, selImg, texWh, rebuildStain, refresh));
      }
      addQuickControls(grp, anim, mainName, selTex, disp, selTrack, showQuick, refresh, refreshTracks, previewColor, texWh, rebuildStain, selImg);
   }

   // 部件行：主体固定 + 每个子部件一行（选中/删除）
   private static void rebuildPartRows(Table rows, ModState mod, String mainName, JsonValue anim, String[] selTex, boolean[] playing, Runnable refresh, Runnable onSelectTex) {
      rows.clearChildren();
      rows.defaults().pad(2.0F);
      Table mainRow = new Table();
      boolean msel = mainName.equals(selTex[0]);
      mainRow.add("主体 " + mainName).color(msel ? Color.orange : Color.lightGray).padRight(6.0F);
      B.button(mainRow, "选中", "Sel", () -> {
         selTex[0] = mainName;
         if (onSelectTex != null) onSelectTex.run();
         refresh.run();
      }, 50.0F, 28.0F);
      B.button(mainRow, "编辑", "Edit", () -> PaintUI.editSprite(mainName, "blocks", mod, refresh), 50.0F, 28.0F);
      B.button(mainRow, "播放", "Play", () -> {
         selTex[0] = mainName;
         playing[0] = true;
         refresh.run();
      }, 50.0F, 28.0F);
      rows.add(mainRow).left();
      rows.row();
      JsonValue parts = anim.get("parts");
      if (parts != null) {
         for (JsonValue pv : parts) {
            String nm = pv.getString("name", "");
            if (nm.isEmpty()) {
               continue;
            }
            Table r = new Table();
            boolean sel = nm.equals(selTex[0]);
            r.add(nm).color(sel ? Color.orange : Color.lightGray).padRight(6.0F);
            B.button(r, "选中", "Sel", () -> {
               selTex[0] = nm;
               if (onSelectTex != null) onSelectTex.run();
               refresh.run();
            }, 50.0F, 28.0F);
            B.button(r, "编辑", "Edit", () -> PaintUI.editSprite(nm, "blocks", mod, refresh), 50.0F, 28.0F);
            B.button(r, "播放", "Play", () -> {
               selTex[0] = nm;
               playing[0] = true;
               refresh.run();
            }, 50.0F, 28.0F);
            B.button(r, "删除", "Del", () -> removePart(mod, anim, nm, mainName, refresh), 50.0F, 28.0F);
            rows.add(r).left();
            rows.row();
         }
      }
   }

   // + 部件：新建子部件贴图于原点（复制主体贴图文件为 <主体名>-part<N>.png；条目写入 texAnim.<贴图名>.parts）
   private static void addPart(ModState mod, JsonValue anim, String texName, String[] selTex, Runnable refresh) {
      JsonValue parts = anim.get("parts");
      if (parts == null) {
         parts = new JsonValue(JsonValue.ValueType.array);
         anim.addChild("parts", parts);
      }
      int n = 1;
      String nm = texName + "-part" + n;
      while (findPart(anim, nm) != null) {
         n++;
         nm = texName + "-part" + n;
      }
      // 新贴图于原点：复制主体贴图文件（若主体贴图存在）
      Path src = findTexPng(mod, texName);
      if (src != null) {
         try {
            Files.copy(src, src.getParent().resolve(nm + ".png"));
         } catch (Exception e) {
         }
      }
      JsonValue pv = new JsonValue(JsonValue.ValueType.object);
      pv.addChild("name", new JsonValue(nm));
      pv.addChild("x", new JsonValue(0.0));
      pv.addChild("y", new JsonValue(0.0));
      pv.addChild("sx", new JsonValue(1.0));
      pv.addChild("sy", new JsonValue(1.0));
      pv.addChild("rot", new JsonValue(0.0));
      pv.addChild("alpha", new JsonValue(1.0));
      parts.addChild(pv);
      if (selTex != null) {
         selTex[0] = nm; // 新贴图立即选中 → 画布实时显示（用户：点击生成新贴图应实时反应，不需手动刷新）
      }
      refresh.run(); // 重建画布+部件行，新贴图立即可见
   }

   // − 部件：删除选中子部件（主体不可删）；同步删除其贴图文件（11/1：不再只删表面条目）
   private static void removePart(ModState mod, JsonValue anim, String sel, String mainName, Runnable refresh) {
      if (sel == null || sel.equals(mainName)) {
         Vars.ui.showInfoToast("主体贴图不可删除", 2.0F);
         return;
      }
      JsonValue parts = anim.get("parts");
      if (parts == null) {
         return;
      }
      int idx = 0;
      boolean found = false;
      for (JsonValue c = parts.child; c != null; c = c.next, idx++) {
         if (sel.equals(c.getString("name", ""))) {
            found = true;
            break;
         }
      }
      if (found) {
         parts.remove(idx);
         try {
            Path fp = findTexPng(mod, sel); // 与 +部件 复制的文件同路径
            if (fp != null) {
               Files.deleteIfExists(fp);
            }
         } catch (Exception e) {
         }
         refresh.run();
      }
   }

   // 播放帧叠加到画布当前部件（子部件=基础参数+动画变换；主体=仅动画变换）
   private static void renderAnimFrameOnCanvas(JsonValue anim, int f, Image im, String selName, float[] disp, Image stain, Image stainMask) {
      if (im == null) {
         return;
      }
      float[] st = texAnimState(anim, f);
      JsonValue pv = findPart(anim, selName);
      if (pv != null) {
         im.setPosition(200.0F + (pv.getFloat("x", 0.0F) + st[0]) * disp[0], 200.0F + (pv.getFloat("y", 0.0F) + st[1]) * disp[0], Align.center);
         // ×1.05=选中高亮（buildPartsCanvas 选中 setScale(1.05)），播放/复位不得覆盖，否则播放瞬间尺寸跳变（10/31 修复）
         im.setScale(st[2] * 1.05F, st[3] * 1.05F);
         im.setRotation(pv.getFloat("rot", 0.0F) + st[4]);
         im.setColor(Math.max(0.0F, st[5]), Math.max(0.0F, st[6]), Math.max(0.0F, st[7]), Math.max(0.0F, st[8]));
      } else {
         // 主体：main 基础参数 + 动画变换（主体=texAnim.<贴图名>.main）
         JsonValue m = anim.get("main");
         float bx = 0.0F, by = 0.0F, bsx = 1.0F, bsy = 1.0F, brot = 0.0F;
         if (m != null) {
            bx = m.getFloat("x", 0.0F);
            by = m.getFloat("y", 0.0F);
            bsx = m.getFloat("sx", 1.0F);
            bsy = m.getFloat("sy", 1.0F);
            brot = m.getFloat("rot", 0.0F);
         }
         im.setPosition(200.0F + (bx + st[0]) * disp[0], 200.0F + (by + st[1]) * disp[0], Align.center);
         // 主体基础缩放已体现在 setSize（buildPartsCanvas）；×1.05=选中高亮（10/31 修复：覆盖高亮致播放瞬间尺寸跳变）
         im.setScale(st[2] * 1.05F, st[3] * 1.05F);
         im.setRotation(brot + st[4]);
         im.setColor(st[5], st[6], st[7], st[8]);
      }
      applyStainOverlay(im, stain, stainMask, st);
   }

   // 点染叠加层跟随主体：同尺寸/同位置/同缩放旋转；主体保持本色，目标色只乘在叠加层（圆内）
   private static void applyStainOverlay(Image im, Image ov, Image msk, float[] st) {
      if (ov == null) {
         return;
      }
      float a = Math.max(0.0F, st[8]);
      im.setColor(1.0F, 1.0F, 1.0F, a);
      ov.setSize(im.getWidth(), im.getHeight());
      ov.setPosition(im.x, im.y, Align.bottomLeft);
      ov.setScale(im.scaleX, im.scaleY);
      ov.setRotation(im.rotation);
      ov.setColor(Math.max(0.0F, st[5]), Math.max(0.0F, st[6]), Math.max(0.0F, st[7]), a);
      if (msk != null) {
         msk.setSize(im.getWidth(), im.getHeight());
         msk.setPosition(im.x, im.y, Align.bottomLeft);
         msk.setScale(im.scaleX, im.scaleY);
         msk.setRotation(im.rotation);
         msk.setColor(1.0F, 1.0F, 1.0F, a); // 蒙版已烤起点色，只跟透明度
      }
   }

   // 播放停止/切换后复位画布部件为基础参数
   private static void resetPartVisual(Image im, String selName, JsonValue anim, float[] disp) {
      if (im == null) {
         return;
      }
      JsonValue pv = findPart(anim, selName);
      if (pv != null) {
         im.setPosition(200.0F + pv.getFloat("x", 0.0F) * disp[0], 200.0F + pv.getFloat("y", 0.0F) * disp[0], Align.center);
         im.setScale(1.05F, 1.05F); // 复位=选中高亮（10/31：与 buildPartsCanvas 选中状态一致，不跳变）
         im.setRotation(pv.getFloat("rot", 0.0F));
      } else {
         // 主体复位到 main 基础参数
         JsonValue m = anim.get("main");
         float bx = 0.0F, by = 0.0F, bsx = 1.0F, bsy = 1.0F, brot = 0.0F;
         if (m != null) {
            bx = m.getFloat("x", 0.0F);
            by = m.getFloat("y", 0.0F);
            bsx = m.getFloat("sx", 1.0F);
            bsy = m.getFloat("sy", 1.0F);
            brot = m.getFloat("rot", 0.0F);
         }
         im.setPosition(200.0F + bx * disp[0], 200.0F + by * disp[0], Align.center);
         // 主体基础缩放已体现在 setSize（buildPartsCanvas）；复位=选中高亮 1.05（10/31：原 setScale(1) 与选中态跳变）
         im.setScale(1.05F, 1.05F);
         im.setRotation(brot);
      }
      im.setColor(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private static void updateCondBtn(Button b, String v) {      b.clearChildren();
      Table tt = new Table();
      tt.add(v.isEmpty() ? "无条件" : v).fontScale(0.8F);
      b.add(tt);
   }

   // ---- 动作（轨道）动态列表：+ 添加 / − 删除；循环三态（正反/重置/末帧保持）；条件轮换（含事件触发） ----
   private static final String[] TRACK_CONDS = {"无条件", "防御墙", "工厂", "储物箱", "单位", "炮塔", "准备开火", "开火", "按键", "点击", "速度超阈值"};

   // 钻头专属动画条件：只在「钻头」内容下出现。这两条是钻头独有，其余内容类型不应触发
   // （原版气动钻头已存在相应动画，可借其特性）。hasDrill 条件需确在开采某矿物才会满足。
   private static final String[] DRILL_TRACK_CONDS = {"无条件", "开始挖掘", "挖掘的条件"};

   /** 当前单贴图动画对话框是否为钻头内容（由 showTexAnim 在进入时置位）。 */
   private static boolean curTrackIsDrill = false;

   /** 按当前内容类型返回条件下拉项：钻头额外含「开始挖掘」「挖掘的条件」，其余内容与旧版一致。 */
   private static String[] condList() {
      return curTrackIsDrill ? DRILL_TRACK_CONDS : TRACK_CONDS;
   }

   private static void addTrackDialog(JsonValue tracks, Table box, JsonValue anim, int[] fc, JsonValue[] selTrack, boolean[] showQuick, Runnable refreshCanvas) {
      BaseDialog d = new BaseDialog("添加动作");
      Table tb = new Table();
      d.cont.add(tb).grow();
      for (String tp : new String[]{"move", "scale", "rotate", "color"}) {
         final String ftp = tp;
         B.button(tb, trackName(tp), "", () -> {
            JsonValue tr = new JsonValue(JsonValue.ValueType.object);
            tr.addChild("type", new JsonValue(ftp));
            tr.addChild("enabled", new JsonValue(true));
            tr.addChild("loop", new JsonValue("pingpong"));
            tr.addChild("condition", new JsonValue(""));
            if (ftp.equals("color")) {
               // 11/1：变色轨道没有 endR/G/B/A 时，evalDim 里 trackAffectsDim 判为"本维度无目的值"→ 整轨跳过，
               // 新建"变色"动作后画布与游戏都没有任何反应（用户反馈"变色无意义"）。默认给可见红调 + 帧段，可一键改回原色。
               tr.addChild("startFrame", new JsonValue(0));
               tr.addChild("targetFrame", new JsonValue(Math.max(0, fc[0] - 1)));
               tr.addChild("speed", new JsonValue(0.0F));
               tr.addChild("accel", new JsonValue(0.0F));
               tr.addChild("endR", new JsonValue(1.0F));
               tr.addChild("endG", new JsonValue(0.4F));
               tr.addChild("endB", new JsonValue(0.4F));
               tr.addChild("endA", new JsonValue(1.0F));
            }
            tracks.addChild(tr);
            rebuildTrackBox(box, tracks, anim, fc, selTrack, showQuick, refreshCanvas);
            d.hide();
         }, 130.0F, 42.0F).pad(4.0F);
         tb.row();
      }
      B.button(tb, "取消", "Cancel", () -> d.hide(), 130.0F, 40.0F).pad(6.0F);
      d.show();
   }

   private static void rebuildTrackBox(Table box, JsonValue tracks, JsonValue anim, int[] fc, JsonValue[] selTrack, boolean[] showQuick, Runnable refreshCanvas) {
      box.clearChildren();
      box.defaults().pad(3.0F);
      for (JsonValue tr : tracks) {
         addTrackRow(box, tr, tracks, anim, fc, selTrack, showQuick, refreshCanvas);
         box.row();
      }
      if (tracks.child == null) {
         box.add("[lightgray]（无动作；点 +动作 添加）[]").left().color(Color.lightGray);
      }
   }

   private static void addTrackRow(Table box, JsonValue tr, JsonValue tracks, JsonValue anim, int[] fc, JsonValue[] selTrack, boolean[] showQuick, Runnable refreshCanvas) {
      migrateTrackV4(tr); // 10/31：旧 endX/endY/endSx/endSy/endRot → dir+amount（行创建时一次性迁移）
      final JsonValue fTr = tr;
      final JsonValue fTracks = tracks;
      final int[] fFc = fc;
      Table row = new Table();
      String tp = tr.getString("type", "move");
      final Label[] typeLb = {new Label(trackName(tp))};
      final boolean[] sel = {selTrack != null && selTrack[0] == tr};
      typeLb[0].setColor(sel[0] ? Color.orange : Color.lightGray);
      row.add(typeLb[0]).left().width(56.0F).padRight(4.0F);
      // 编辑模式：目的值（默认，主方式，编辑方向/变化量/目的值→反算速度）↔ 速度（编辑速度/加速度→经段长算出目的值，目的值不可改）
      final String[] mode = {tr.getString("editMode", "end")};
      final Button[] modeBtn = {new Button()};
      updateModeBtn(modeBtn[0], mode[0]);
      modeBtn[0].clicked(() -> {
         mode[0] = mode[0].equals("end") ? "speed" : "end";
         setChild(fTr, "editMode", new JsonValue(mode[0]));
         rebuildTrackBox(box, fTracks, anim, fc, selTrack, showQuick, refreshCanvas); // 重建行：速度模式禁用 方向/变化量/目的值 输入
      });
      row.add(modeBtn[0]).left().padRight(4.0F);
      final Button[] enBtn = {new Button()};
      updateEnBtn(enBtn[0], tr.getBoolean("enabled", false));
      enBtn[0].clicked(() -> {
         boolean v = !tr.getBoolean("enabled", false);
         setChild(fTr, "enabled", new JsonValue(v));
         updateEnBtn(enBtn[0], v);
      });
      row.add(enBtn[0]).left().padRight(4.0F);
      // 选中 toggle：未选中 ↔ 已选中（选中行高亮 + 画布便捷按钮；状态仅 UI 内存，不持久化）
      final Button[] selBtn = {new Button()};
      updateSelBtn(selBtn[0], sel[0]);
      selBtn[0].clicked(() -> {
         sel[0] = !sel[0];
         updateSelBtn(selBtn[0], sel[0]);
         typeLb[0].setColor(sel[0] ? Color.orange : Color.lightGray);
         if (selTrack != null) {
            selTrack[0] = sel[0] ? fTr : null; // 11/1：选中动作 → 画布显示便捷按钮（角度环/箭头/缩放/变色）
         }
         if (refreshCanvas != null) {
            refreshCanvas.run();
         }
      });
      row.add(selBtn[0]).left().padRight(4.0F);
      // 11/1：编辑本动作任一数值 → 自动选中本动作（取消其它选中，画布便捷控件切换），防止混淆
      final Runnable autoSel = () -> autoSelect(selTrack, fTr, sel, selBtn[0], typeLb[0], refreshCanvas);
      final TextField[][] amtFld = {null}; // 11/1：变化量框引用（速度/加速度/帧段编辑后同步显示重算的距离/倍率/角度）
      // 11/1 v2：联动显示刷新（move=目标X/目标Y/角度 三框、scale/rotate=变化量框）—— 编辑速度/加速度/帧段/目标值后同步
      final Runnable syncAmt = () -> {
         if (amtFld[0] != null) {
            if (amtFld[0].length >= 3) { // move：目标X/目标Y/朝向角度
               amtFld[0][0].setText(fmtNum(tr.getFloat("endX", 0.0F)));
               amtFld[0][1].setText(fmtNum(tr.getFloat("endY", 0.0F)));
               amtFld[0][2].setText(fmtNum(trackAngle(tr)));
            } else {
               amtFld[0][0].setText(fmtNum(tr.getFloat("amount", 1.0F)));
            }
         }
      };
      row.add("速度").left().padRight(3.0F);
      final TextField[] spFld = {new TextField(fmtNum(tr.getFloat("speed", defaultSpeed(tp))))};
      spFld[0].setMaxLength(8);
      spFld[0].changed(() -> {
         try {
            autoSel.run();
            setChild(fTr, "speed", new JsonValue(Float.parseFloat(spFld[0].getText())));
            applySpeedToEnd(fTr); // 11/1：速度 → 重算目的值（加速度保持、方向保持）
            syncAmt.run();
         } catch (Exception e) {
         }
      });
      row.add(spFld[0]).width(60.0F).height(30.0F).padRight(3.0F);
      numOverflow(spFld[0], 60.0F);
      row.add("加速度").left().padRight(3.0F);
      final TextField[] acFld = {new TextField(fmtNum(tr.getFloat("accel", 0.0F)))};
      acFld[0].setMaxLength(8);
      acFld[0].changed(() -> {
         try {
            autoSel.run();
            setChild(fTr, "accel", new JsonValue(Float.parseFloat(acFld[0].getText())));
            applySpeedToEnd(fTr); // 11/1：加速度 → 重算目的值（速度保持、方向保持）
            syncAmt.run();
         } catch (Exception e) {
         }
      });
      row.add(acFld[0]).width(60.0F).height(30.0F).padRight(3.0F);
      numOverflow(acFld[0], 60.0F);
      // 起始帧 + 目标帧：动作从 startFrame 帧开始、到 targetFrame 到达目标值（同维度按起始帧串联；留空=旧行为整段）
      // 11/1 v2：编辑帧段 → 保持目标位置/目标值，优先反算速度（用户：修改目标帧数未改速度 → 优先修改速度）
      row.add("起始帧").left().padRight(3.0F);
      final TextField[] sfFld = {new TextField("" + (tr.get("startFrame") != null ? tr.getInt("startFrame", 0) : 0))};
      sfFld[0].setMaxLength(4);
      sfFld[0].changed(() -> {
         try {
            autoSel.run();
            int v = Integer.parseInt(sfFld[0].getText());
            if (v >= 0 && v <= fc[0]) {
               v = Math.min(v, fc[0] - 1);
               setChild(fTr, "startFrame", new JsonValue(v));
               boolean spdMode = "speed".equals(tr.getString("editMode", "end"));
               if (spdMode) {
                  applySpeedToEnd(fTr); // 速度模式：段长变 → 保持速度/加速度，重算目标XY
               } else {
                  applyEndToSpeed(fTr); // 目标模式：保持目标值，反算速度
                  spFld[0].setText(fmtNum(tr.getFloat("speed", defaultSpeed(tp))));
               }
               syncAmt.run();
            }
         } catch (Exception e) {
         }
      });
      row.add(sfFld[0]).width(52.0F).height(30.0F).padRight(4.0F);
      numOverflow(sfFld[0], 52.0F);
      row.add("目标帧").left().padRight(3.0F);
      final TextField[] tfFld = {new TextField("" + (tr.get("targetFrame") != null ? tr.getInt("targetFrame", fc[0] - 1) : fc[0] - 1))};
      tfFld[0].setMaxLength(4);
      tfFld[0].changed(() -> {
         try {
            autoSel.run();
            int v = Integer.parseInt(tfFld[0].getText());
            if (v >= 0 && v <= fc[0]) {
               v = Math.min(v, fc[0] - 1); // 允许输入1000，内部clamp到末帧999
               setChild(fTr, "targetFrame", new JsonValue(v));
               boolean spdMode = "speed".equals(tr.getString("editMode", "end"));
               if (spdMode) {
                  applySpeedToEnd(fTr); // 速度模式：段长变 → 保持速度/加速度，重算目标XY
               } else {
                  applyEndToSpeed(fTr); // 目标模式：保持目标值，反算速度
                  spFld[0].setText(fmtNum(tr.getFloat("speed", defaultSpeed(tp))));
               }
               syncAmt.run();
            }
         } catch (Exception e) {
         }
      });
      row.add(tfFld[0]).width(52.0F).height(30.0F).padRight(4.0F);
      numOverflow(tfFld[0], 52.0F);
      amtFld[0] = addTrackEndFields(row, fTr, tp, spFld, refreshCanvas);
      if (amtFld[0] != null) {
         for (TextField f1 : amtFld[0]) {
            f1.changed(() -> autoSel.run()); // 11/1 v2：目标X/Y/角度/倍率/旋转量 编辑 → 自动选中本动作
         }
      }
      final Button[] trLoop = {new Button()};
      updateLoop3Btn(trLoop[0], tr.getString("loop", "pingpong"));
      trLoop[0].clicked(() -> {
         String v = tr.getString("loop", "pingpong");
         v = v.equals("pingpong") ? "reset" : (v.equals("reset") ? "hold" : (v.equals("hold") ? "hold-reverse" : "pingpong"));
         setChild(fTr, "loop", new JsonValue(v));
         updateLoop3Btn(trLoop[0], v);
      });
      row.add(trLoop[0]).left().padRight(4.0F);
      final Button[] condBtn = {new Button()};
      updateCond2Btn(condBtn[0], tr.getString("condition", ""));
      condBtn[0].clicked(() -> {
         String cur = tr.getString("condition", "");
         String[] conds = condList();
         int idx = 0;
         for (int i = 0; i < conds.length; i++) {
            if (conds[i].equals(cur.isEmpty() ? "无条件" : cur)) {
               idx = i;
               break;
            }
         }
         idx = (idx + 1) % conds.length;
         String v = conds[idx];
         setChild(fTr, "condition", new JsonValue(v.equals("无条件") ? "" : v));
         updateCond2Btn(condBtn[0], v);
      });
      row.add(condBtn[0]).left().padRight(4.0F);
      // 11/1：行尾四个"移动/缩放/旋转/变色"快捷弹窗按钮已删——行内已直接显示 目标X/Y/缩放/角/R/G/B/A 字段，弹窗重复
      B.button(row, "−", "Del", () -> removeTrack(fTracks, fTr, box, anim, fFc, selTrack, refreshCanvas), 34.0F, 30.0F);
      box.add(row).left();
   }

   // 快捷编辑弹窗：按类型编辑该动作的 目的参数/目的帧/速度/加速度（变色含"透明"选项）；doneRefresh=关闭后刷新行内/画布显示
   private static void addTrackEditDialog(JsonValue tr, String tp, int fc, Runnable doneRefresh) {
      final JsonValue fTr = tr;
      BaseDialog d = new BaseDialog("快捷编辑 - " + trackName(tp));
      Table tb = new Table();
      tb.defaults().pad(4.0F);
      d.cont.add(tb).grow();
      final Table[] f2h = {null};
      Table f1 = new Table();
      final TextField[] ac = {new TextField(fmtNum(tr.getFloat("accel", 0.0F)))};
      ac[0].setMaxLength(8);
      // 编辑模式提示：目标值（主方式，可改目标值/目标位置）↔ 速度（目标值由速度/加速度经段长算出，锁定不可改）
      f1.add("[#ffd580]模式:" + ("speed".equals(tr.getString("editMode", "end")) ? "速度[/]" : "目标值[/]") + "[/]").left().padRight(6.0F);
      f1.add("速度").left().padRight(3.0F);
      final TextField[] sp = {new TextField(fmtNum(tr.getFloat("speed", defaultSpeed(tp))))};
      sp[0].setMaxLength(8);
      sp[0].changed(() -> {
         try {
            setChild(fTr, "speed", new JsonValue(Float.parseFloat(sp[0].getText())));
            applySpeedToEnd(fTr); // 11/1：速度 → 重算目的值（f2 同步显示；加速度/方向保持）
            if (f2h[0] != null) {
               rebuildEditF2(f2h[0], fTr, tp, sp, ac);
            }
         } catch (Exception e) {
         }
      });
      f1.add(sp[0]).width(70.0F).height(32.0F).padRight(8.0F);
      numOverflow(sp[0], 70.0F);
      f1.add("加速度").left().padRight(3.0F);
      ac[0].changed(() -> {
         try {
            setChild(fTr, "accel", new JsonValue(Float.parseFloat(ac[0].getText())));
            applySpeedToEnd(fTr); // 11/1：加速度 → 重算目的值（速度保持）
            if (f2h[0] != null) {
               rebuildEditF2(f2h[0], fTr, tp, sp, ac);
            }
         } catch (Exception e) {
         }
      });
      f1.add(ac[0]).width(70.0F).height(32.0F).padRight(8.0F);
      numOverflow(ac[0], 70.0F);
      f1.add("起始帧").left().padRight(3.0F);
      final TextField[] sf = {new TextField("" + (tr.get("startFrame") != null ? tr.getInt("startFrame", 0) : 0))};
      sf[0].setMaxLength(4);
      sf[0].changed(() -> {
         try {
            int v = Integer.parseInt(sf[0].getText());
            if (v >= 0 && v <= fc) {
               v = Math.min(v, fc - 1);
               setChild(fTr, "startFrame", new JsonValue(v));
               boolean spdMode = "speed".equals(tr.getString("editMode", "end"));
               if (spdMode) {
                  applySpeedToEnd(fTr); // 速度模式：段长变 → 保持速度/加速度，重算目标XY
               } else {
                  applyEndToSpeed(fTr); // 目标模式：保持目标值，反算速度
                  sp[0].setText(fmtNum(tr.getFloat("speed", defaultSpeed(tp))));
               }
               if (f2h[0] != null) {
                  rebuildEditF2(f2h[0], fTr, tp, sp, ac);
               }
            }
         } catch (Exception e) {
         }
      });
      f1.add(sf[0]).width(60.0F).height(32.0F).padRight(8.0F);
      numOverflow(sf[0], 60.0F);
      f1.add("目标帧").left().padRight(3.0F);
      final TextField[] tf = {new TextField("" + (tr.get("targetFrame") != null ? tr.getInt("targetFrame", fc - 1) : fc - 1))};
      tf[0].setMaxLength(4);
      tf[0].changed(() -> {
         try {
            int v = Integer.parseInt(tf[0].getText());
            if (v >= 0 && v <= fc) {
               v = Math.min(v, fc - 1);
               setChild(fTr, "targetFrame", new JsonValue(v));
               boolean spdMode = "speed".equals(tr.getString("editMode", "end"));
               if (spdMode) {
                  applySpeedToEnd(fTr); // 速度模式：段长变 → 保持速度/加速度，重算目标XY
               } else {
                  applyEndToSpeed(fTr); // 目标模式：保持目标值，反算速度
                  sp[0].setText(fmtNum(tr.getFloat("speed", defaultSpeed(tp))));
               }
               if (f2h[0] != null) {
                  rebuildEditF2(f2h[0], fTr, tp, sp, ac);
               }
            }
         } catch (Exception e) {
         }
      });
      f1.add(tf[0]).width(60.0F).height(32.0F);
      numOverflow(tf[0], 60.0F);
      tb.add(f1).left();
      tb.row();
      Table f2 = new Table();
      f2h[0] = f2;
      rebuildEditF2(f2, fTr, tp, sp, ac);
      tb.add(f2).left();
      tb.row();
      B.button(tb, "完成", "Done", () -> {
         d.hide();
         if (doneRefresh != null) {
            doneRefresh.run(); // 11/1：关闭后刷新 行内/画布 显示（目的值/变化量/速度 联动后的最新值）
         }
      }, 120.0F, 40.0F).pad(6.0F);
      d.show();
   }

   // 快捷编辑弹窗 f2 行重建：目标值输入（11/1 v2 两种编辑方式联动：编辑任一 → 其它自动重算显示）
   // move=目标X/目标Y+朝向角度；scale=放大/缩小+倍率+目标缩放；rotate=角度+顺/逆+目标角；color=目标色+透明+点染
   private static void rebuildEditF2(Table f2, JsonValue tr, String tp, TextField[] sp, TextField[] ac) {
      f2.clearChildren();
      boolean speedMode = "speed".equals(tr.getString("editMode", "end")); // 11/1 v2：速度模式→目标X/Y 锁定（由角度+速度算出）；目标值模式→角度锁定（由目标位置算出）
      if (tp.equals("move")) {
         // 11/1 v2：删 方向按钮/距离框 → 目标X/目标Y + 朝向角度（角度=速度模式专属编辑；目标值模式锁定）
         TextField[] ex = addEndField(f2, tr, "目标X", "endX", 0.0F, sp, () -> rebuildEditF2(f2, tr, tp, sp, ac));
         TextField[] ey = addEndField(f2, tr, "目标Y", "endY", 0.0F, sp, () -> rebuildEditF2(f2, tr, tp, sp, ac));
         f2.add("角度").left().padRight(4.0F);
         final TextField[] angF = {new TextField(fmtNum(trackAngle(tr)))};
         angF[0].setMaxLength(8);
         angF[0].changed(() -> {
            try {
               setChild(tr, "dirAng", new JsonValue(Float.parseFloat(angF[0].getText())));
               applySpeedToEnd(tr); // 角度变 → 目标位置重算（速度保持）
               rebuildEditF2(f2, tr, tp, sp, ac);
            } catch (Exception e) {
            }
         });
         if (speedMode) {
            ex[0].setDisabled(true); // 速度模式：目标X/Y 锁定
            ey[0].setDisabled(true);
         } else {
            angF[0].setDisabled(true); // 目标值模式：朝向角度锁定（由目标位置算出）
         }
         f2.add(angF[0]).width(64.0F).height(32.0F).padRight(8.0F);
         numOverflow(angF[0], 64.0F);
      } else if (tp.equals("scale")) {
         // 方向按钮（放大/缩小 轮换）+ 倍率变化量 + 目的缩放
         final String[] dir = {tr.getString("dir", "in")};
         final Button[] dirBtn = {new Button()};
         updateScaleDirBtn(dirBtn[0], dir[0]);
         dirBtn[0].clicked(() -> {
            dir[0] = dir[0].equals("in") ? "out" : "in";
            setChild(tr, "dir", new JsonValue(dir[0]));
            updateScaleDirBtn(dirBtn[0], dir[0]);
            setEndFromAmount(tr); // 方向变 → 目的缩放重算
            rebuildEditF2(f2, tr, tp, sp, ac);
         });
         if (speedMode) {
            dirBtn[0].setDisabled(true);
         }
         f2.add(dirBtn[0]).left().padRight(8.0F);
         TextField[] amt = addFloatFieldR(f2, tr, "倍率", "amount", 2.0F, () -> {
            applyAmountToEnd(tr); // 倍率 → 目的缩放落盘 + 反算速度
            sp[0].setText(fmtNum(tr.getFloat("speed", 0.0F)));
            rebuildEditF2(f2, tr, tp, sp, ac);
         });
         if (speedMode) {
            amt[0].setDisabled(true);
         }
         TextField[] es = addEndField(f2, tr, "目标缩放", "endSx", 1.0F, sp, () -> rebuildEditF2(f2, tr, tp, sp, ac));
         if (speedMode) {
            es[0].setDisabled(true);
         }
      } else if (tp.equals("rotate")) {
         // 角度变化量 + 顺/逆 + 目的角
         TextField[] amt = addFloatFieldR(f2, tr, "角度", "amount", 90.0F, () -> {
            applyAmountToEnd(tr); // 角度 → 目的角落盘 + 反算速度
            sp[0].setText(fmtNum(tr.getFloat("speed", 0.0F)));
            rebuildEditF2(f2, tr, tp, sp, ac);
         });
         if (speedMode) {
            amt[0].setDisabled(true);
         }
         final String[] dir = {tr.getString("dir", "cw")};
         final Button[] dirBtn = {new Button()};
         updateDirBtn(dirBtn[0], dir[0]);
         dirBtn[0].clicked(() -> {
            dir[0] = dir[0].equals("cw") ? "ccw" : "cw";
            setChild(tr, "dir", new JsonValue(dir[0]));
            updateDirBtn(dirBtn[0], dir[0]);
            setEndFromAmount(tr); // 方向变 → 目的角重算
            rebuildEditF2(f2, tr, tp, sp, ac);
         });
         if (speedMode) {
            dirBtn[0].setDisabled(true);
         }
         f2.add(dirBtn[0]).left().padRight(8.0F);
         TextField[] er = addEndField(f2, tr, "目标角", "endRot", 0.0F, sp, () -> rebuildEditF2(f2, tr, tp, sp, ac));
         if (speedMode) {
            er[0].setDisabled(true);
         }
      } else if (tp.equals("color")) {
         addFloatField(f2, tr, "目标R", "endR", 1.0F);
         addFloatField(f2, tr, "目标G", "endG", 1.0F);
         addFloatField(f2, tr, "目标B", "endB", 1.0F);
         addFloatField(f2, tr, "目标A", "endA", 1.0F);
         // 透明选项：勾选 → 目标 A=0（变透明）；取消 → 恢复 1
         final boolean[] tran = {tr.getFloat("endA", 1.0F) <= 0.0F};
         final Button[] tranBtn = {new Button()};
         updateTranBtn(tranBtn[0], tran[0]);
         tranBtn[0].clicked(() -> {
            tran[0] = !tran[0];
            setChild(tr, "endA", new JsonValue(tran[0] ? 0.0F : 1.0F));
            updateTranBtn(tranBtn[0], tran[0]);
         });
         f2.add(tranBtn[0]).left().padRight(8.0F);
         final boolean[] stain = {tr.getBoolean("stain", false)};
         final Button[] stainBtn = {new Button()};
         updateStainBtn(stainBtn[0], stain[0]);
         stainBtn[0].clicked(() -> {
            stain[0] = !stain[0];
            setChild(tr, "stain", new JsonValue(stain[0]));
            updateStainBtn(stainBtn[0], stain[0]);
         });
         f2.add(stainBtn[0]).left();
      }
   }

   // 目标值输入框：编辑 → 反推方向+变化量 + 反算速度（主方式=目标值，速度跟随；联动重建）
   private static TextField[] addEndField(Table row, JsonValue tr, String label, String key, float def, TextField[] sp, Runnable rebuild) {
      row.add(label).left().padRight(4.0F);
      final TextField[] f = {new TextField(fmtNum(tr.getFloat(key, def)))};
      f[0].setMaxLength(8);
      f[0].changed(() -> {
         try {
            setChild(tr, key, new JsonValue(Float.parseFloat(f[0].getText())));
            applyEndToSpeed(tr); // 目标值 → 反算 方向+变化量+速度
            sp[0].setText(fmtNum(tr.getFloat("speed", 0.0F)));
            if (rebuild != null) {
               rebuild.run();
            }
         } catch (Exception e) {
         }
      });
      row.add(f[0]).width(72.0F).height(32.0F).padRight(8.0F);
      numOverflow(f[0], 72.0F); // 11/1 v2：溢出黄提示+聚焦全显
      return f;
   }

   private static void updateSelBtn(Button b, boolean v) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(v ? "已选中" : "未选中").fontScale(0.72F);
      b.add(tt);
   }

   // 11/1：编辑行内数值 → 自动选中该动作（若已选其它动作则取消其选中，画布便捷控件随之切换，防止混淆）
   private static void autoSelect(JsonValue[] selTrack, JsonValue tr, boolean[] sel, Button selBtn, Label typeLb, Runnable refreshCanvas) {
      if (selTrack == null || selTrack[0] == tr) {
         return;
      }
      selTrack[0] = tr;
      sel[0] = true;
      updateSelBtn(selBtn, true);
      typeLb.setColor(Color.orange);
      if (refreshCanvas != null) {
         refreshCanvas.run();
      }
   }

   // 编辑模式按钮：目标值（主方式）↔ 速度（目标值锁定，由速度/加速度经段长算出）
   private static void updateModeBtn(Button b, String mode) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(mode.equals("end") ? "模式:目标值 Target" : "模式:速度 Speed").fontScale(0.8F).color(mode.equals("end") ? Color.orange : Color.sky);
      b.add(tt);
   }

   private static void updateTranBtn(Button b, boolean v) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(v ? "透明:开" : "透明:关").fontScale(0.72F);
      b.add(tt);
   }

   private static void removeTrack(JsonValue tracks, JsonValue tr, Table box, JsonValue anim, int[] fc, JsonValue[] selTrack, Runnable refreshCanvas) {
      if (selTrack != null && selTrack[0] == tr) {
         selTrack[0] = null;
      }
      int n = 0;
      for (JsonValue c = tracks.child; c != null; c = c.next) {
         if (c == tr) {
            tracks.remove(n);
            break;
         }
         n++;
      }
      rebuildTrackBox(box, tracks, anim, fc, selTrack, null, refreshCanvas);
      if (refreshCanvas != null) {
         refreshCanvas.run(); // 删除后刷新画布：便捷控件随 selTrack 清空消失
      }
   }

   private static void updateLoop3Btn(Button b, String v) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(v.equals("pingpong") ? "正反循环" : (v.equals("hold") ? "末帧保持" : (v.equals("hold-reverse") ? "末帧复原" : "重置循环"))).fontScale(0.72F);
      b.add(tt);
   }

   private static void updateCond2Btn(Button b, String v) {
      b.clearChildren();
      Table tt = new Table();
      String s = v.isEmpty() ? "无条件" : v;
      if (s.length() > 5) {
         s = s.substring(0, 5);
      }
      tt.add(s).fontScale(0.72F);
      b.add(tt);
   }

   private static Path findTexPng(ModState mod, String name) {
      Path spr = ModManager.projectRoot(mod).resolve("sprites");
      if (!Files.isDirectory(spr)) {
         return null;
      }
      try (Stream<Path> s = Files.walk(spr)) {
         return s.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().equalsIgnoreCase(name + ".png")).findFirst().orElse(null);
      } catch (Exception e) {
         return null;
      }
   }

   // 关键帧表：每帧一行（写 texAnim.kf）
   private static void buildKfTable(Table tbl, JsonValue anim, int fc) {
      tbl.clearChildren();
      tbl.defaults().pad(2.0F);
      tbl.add("[lightgray]帧/移动X/移动Y/缩放X/缩放Y/旋转°/颜色R/G/B/A[]").colspan(11).left().padBottom(2.0F);
      tbl.row();
      JsonValue kfs = anim.get("kf");
      if (kfs == null) {
         kfs = new JsonValue(JsonValue.ValueType.array);
         anim.addChild("kf", kfs);
      }
      final JsonValue fKfs = kfs;
      for (int i = 0; i < fc; i++) {
         final JsonValue kfv = getKf(fKfs, i);
         tbl.add("帧" + i).left().padRight(2.0F);
         addKfField(tbl, kfv, "mx", 0.0F);
         addKfField(tbl, kfv, "my", 0.0F);
         addKfField(tbl, kfv, "sx", 1.0F);
         addKfField(tbl, kfv, "sy", 1.0F);
         addKfField(tbl, kfv, "rot", 0.0F);
         addKfField(tbl, kfv, "r", 1.0F);
         addKfField(tbl, kfv, "g", 1.0F);
         addKfField(tbl, kfv, "b", 1.0F);
         addKfField(tbl, kfv, "a", 1.0F);
         tbl.row();
      }
   }

   private static JsonValue getKf(JsonValue kfs, int f) {
      for (JsonValue k : kfs) {
         if (k.getInt("f", -1) == f) {
            return k;
         }
      }
      JsonValue k = new JsonValue(JsonValue.ValueType.object);
      k.addChild("f", new JsonValue(f));
      kfs.addChild(k);
      return k;
   }

   private static void addKfField(Table row, JsonValue kfv, String key, float def) {
      final TextField[] f = {new TextField(fmtNum(kfv.getFloat(key, def)))};
      f[0].setMaxLength(8);
      f[0].changed(() -> {
         try {
            setChild(kfv, key, new JsonValue(Float.parseFloat(f[0].getText())));
         } catch (Exception e) {
         }
      });
      row.add(f[0]).width(56.0F).height(28.0F).padRight(2.0F);
   }

   // 逐帧动画状态（public static 可测）：{mx,my,sx,sy,rot,r,g,b,a}
   // 关键帧优先（线性插值）；无关键帧时用动作轨道：
   //  - 轨道无"目的帧"(targetFrame)：旧行为（每轨独立 speed*f+0.5*accel*f²→目的值→循环）
   //  - 轨道含"目的帧"：同维度轨道按目的帧排序串联，起点=上一轨目的值，段内到达本轨目的值（目的帧=到达目的值的帧）
   public static float[] texAnimState(JsonValue anim, int f) {
      float[] st = {0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F};
      JsonValue kfs = anim.get("kf");
      // arc JsonValue.size 不随 addChild 更新（链表维护），用 child 判断非空
      boolean hasKf = kfs != null && kfs.child != null;
      if (hasKf) {
         st[0] = kfVal(kfs, f, "mx", 0.0F);
         st[1] = kfVal(kfs, f, "my", 0.0F);
         st[2] = kfVal(kfs, f, "sx", 1.0F);
         st[3] = kfVal(kfs, f, "sy", 1.0F);
         st[4] = kfVal(kfs, f, "rot", 0.0F);
         st[5] = kfVal(kfs, f, "r", 1.0F);
         st[6] = kfVal(kfs, f, "g", 1.0F);
         st[7] = kfVal(kfs, f, "b", 1.0F);
         st[8] = kfVal(kfs, f, "a", 1.0F);
      }
      // 精确关键帧优先；无关键帧时才用便捷轨道
      if (!hasKf) {
         JsonValue tracks = anim.get("tracks");
         if (tracks != null) {
            int fc = Math.max(anim.getInt("frameCount", 4), 2);
            evalDim(tracks, fc, f, "x", "endX", 0.0F, 0, st);
            evalDim(tracks, fc, f, "y", "endY", 0.0F, 1, st);
            evalDim(tracks, fc, f, "sx", "endSx", 1.0F, 2, st);
            evalDim(tracks, fc, f, "sy", "endSy", 1.0F, 3, st);
            evalDim(tracks, fc, f, "rot", "endRot", 0.0F, 4, st);
            evalDim(tracks, fc, f, "r", "endR", 1.0F, 5, st);
            evalDim(tracks, fc, f, "g", "endG", 1.0F, 6, st);
            evalDim(tracks, fc, f, "b", "endB", 1.0F, 7, st);
            evalDim(tracks, fc, f, "a", "endA", 1.0F, 8, st);
         }
      }
      return st;
   }

   // 单一维度求值：收集影响该维的 enabled 轨道；含目的帧 → 串联；否则 → 旧独立行为

   // 轨道是否影响该维度（10/31 方向+变化量模型）：endKey 存在 → 是；否则 amount+dir 按类型/维度判断
   private static boolean trackAffectsDim(JsonValue tr, String dim, String endKey) {
      if (tr.get(endKey) != null) {
         return true;
      }
      if (tr.get("amount") == null) {
         return false;
      }
      String tp = tr.getString("type", "move");
      if (tp.equals("move")) {
         if (tr.get("dirAng") != null) {
            return dim.equals("x") || dim.equals("y"); // 任意角度方向对两维都有潜在分量
         }
         String d = tr.getString("dir", "right");
         if (dim.equals("x")) {
            return d.equals("right") || d.equals("left");
         }
         if (dim.equals("y")) {
            return d.equals("up") || d.equals("down");
         }
         return false;
      }
      if (tp.equals("scale")) {
         return dim.equals("sx") || dim.equals("sy");
      }
      if (tp.equals("rotate")) {
         return dim.equals("rot");
      }
      return false;
   }

   // 轨道目的值解析：旧 endKey 优先；否则 dir+amount（移动=方向距离、缩放=放大×/缩小÷、旋转=顺+/逆−；上=画布上方 Y 减小）
   private static float trackEndVal(JsonValue tr, String endKey, float def) {
      if (tr.get(endKey) != null) {
         return tr.getFloat(endKey, def);
      }
      if (tr.get("amount") == null) {
         return def;
      }
      float amt = Math.max(Math.abs(tr.getFloat("amount", 1.0F)), 0.001F);
      String tp = tr.getString("type", "move");
      if (tp.equals("move")) {
         if (tr.get("dirAng") != null) {
            // 任意角度方向（11/1 便捷圆弧环）：0=右、90=下、180=左、270=上（屏幕 y-down）；位移=(cos,sin)×距离
            float rad = (float) Math.toRadians(tr.getFloat("dirAng", 0.0F));
            if (endKey.equals("endX")) {
               return amt * (float) Math.cos(rad);
            }
            if (endKey.equals("endY")) {
               return amt * (float) Math.sin(rad);
            }
            return def;
         }
         String d = tr.getString("dir", "right");
         if (endKey.equals("endX")) {
            return d.equals("right") ? amt : (d.equals("left") ? -amt : def);
         }
         if (endKey.equals("endY")) {
            return d.equals("down") ? amt : (d.equals("up") ? -amt : def);
         }
         return def;
      }
      if (tp.equals("scale")) {
         String d = tr.getString("dir", "in");
         return def * (d.equals("in") ? amt : 1.0F / amt);
      }
      if (tp.equals("rotate")) {
         return tr.getString("dir", "cw").equals("cw") ? amt : -amt;
      }
      return def;
   }

   // 10/31 方向+变化量模型：旧 endX/endY/endSx/endSy/endRot 数据迁移为 dir+amount（行创建/弹窗打开前调用）
   // 11/1 防误删：仅"纯旧数据"（有 endKey 且无 dir/amount/dirAng）才迁移；新 UI 会同时维护 方向+变化量+目的值
   private static void migrateTrackV4(JsonValue tr) {
      String tp = tr.getString("type", "move");
      if (tp.equals("move")) {
         Float ex = tr.get("endX") != null ? tr.getFloat("endX", 0.0F) : null;
         Float ey = tr.get("endY") != null ? tr.getFloat("endY", 0.0F) : null;
         if (((ex != null && ex != 0.0F) || (ey != null && ey != 0.0F)) && tr.get("dir") == null && tr.get("amount") == null && tr.get("dirAng") == null) {
            float a = (ex != null && ex != 0.0F) ? Math.abs(ex) : Math.abs(ey);
            String nd = (ex != null && ex != 0.0F) ? (ex > 0 ? "right" : "left") : (ey > 0 ? "down" : "up");
            setChild(tr, "dir", new JsonValue(nd));
            setChild(tr, "amount", new JsonValue(a));
            removeKey(tr, "endX");
            removeKey(tr, "endY");
         }
      } else if (tp.equals("scale")) {
         Float sx = tr.get("endSx") != null ? tr.getFloat("endSx", 1.0F) : null;
         Float sy = tr.get("endSy") != null ? tr.getFloat("endSy", 1.0F) : null;
         float v = (sx != null && sx != 1.0F) ? sx : ((sy != null && sy != 1.0F) ? sy : 1.0F);
         if (v != 1.0F && tr.get("dir") == null && tr.get("amount") == null) {
            setChild(tr, "dir", new JsonValue(v > 1 ? "in" : "out"));
            setChild(tr, "amount", new JsonValue(v > 1 ? v : 1.0F / v));
            removeKey(tr, "endSx");
            removeKey(tr, "endSy");
         }
      } else if (tp.equals("rotate")) {
         Float r = tr.get("endRot") != null ? tr.getFloat("endRot", 0.0F) : null;
         if (r != null && r != 0.0F && tr.get("dir") == null && tr.get("amount") == null) {
            setChild(tr, "dir", new JsonValue(r > 0 ? "cw" : "ccw"));
            setChild(tr, "amount", new JsonValue(Math.abs(r)));
            removeKey(tr, "endRot");
         }
      }
   }

   // ===== 11/1 目标值↔速度/加速度 联动换算（两种编辑方式：目标值+按钮辅助 为主；速度/加速度为辅，互相反算）=====
   // 段长 N = 目标帧 − 起始帧（推进步数；保护 ≥1）—— 换算受所在这段帧长度影响
   public static int segLen(JsonValue tr) {
      int n = tr.getInt("targetFrame", -1) - tr.getInt("startFrame", 0);
      return n > 0 ? n : 1;
   }

   // 速度+加速度+段长 → 段内总变化量 Δ = s·N + 0.5·a·N²
   public static float deltaFromSpeed(float s, float a, int N) {
      return s * N + 0.5F * a * N * N;
   }

   // 变化量+加速度+段长 → 速度
   public static float speedFromDelta(float d, float a, int N) {
      return (d - 0.5F * a * N * N) / N;
   }

   // 变化量+速度+段长 → 加速度
   public static float accelFromDelta(float d, float s, int N) {
      return 2.0F * (d - s * N) / (N * N);
   }

   // move 方向角：dirAng（任意角度，0=右、90=下）优先；否则 4 向映射
   public static float moveAng(JsonValue tr) {
      if (tr.get("dirAng") != null) {
         return tr.getFloat("dirAng", 0.0F);
      }
      String d = tr.getString("dir", "right");
      if (d.equals("left")) {
         return 180.0F;
      }
      if (d.equals("up")) {
         return 270.0F;
      }
      if (d.equals("down")) {
         return 90.0F;
      }
      return 0.0F;
   }

   // 变化量 amount + 方向 → 目的值 endKey 落盘（move 向量、scale 起点1 倍率、rotate 符号）
   public static void setEndFromAmount(JsonValue tr) {
      String tp = tr.getString("type", "move");
      float amt = Math.max(Math.abs(tr.getFloat("amount", 1.0F)), 0.001F);
      if (tp.equals("move")) {
         float rad = (float) Math.toRadians(moveAng(tr));
         setChild(tr, "endX", new JsonValue(amt * (float) Math.cos(rad)));
         setChild(tr, "endY", new JsonValue(amt * (float) Math.sin(rad)));
      } else if (tp.equals("scale")) {
         String dir = tr.getString("dir", "in");
         float e = dir.equals("in") ? amt : 1.0F / amt;
         setChild(tr, "endSx", new JsonValue(e));
         setChild(tr, "endSy", new JsonValue(e));
      } else if (tp.equals("rotate")) {
         boolean ccw = "ccw".equals(tr.getString("dir", "cw"));
         setChild(tr, "endRot", new JsonValue(ccw ? -amt : amt));
      }
   }

   // 速度系权威：由 speed/accel/段长 → amount + endKey（方向/倍率方向不变；速度取速率，负号被吸收为方向无关）
   public static void applySpeedToEnd(JsonValue tr) {
      String tp = tr.getString("type", "move");
      int N = segLen(tr);
      float d = deltaFromSpeed(tr.getFloat("speed", defaultSpeed(tp)), tr.getFloat("accel", 0.0F), N);
      if (tp.equals("move") || tp.equals("rotate")) {
         setChild(tr, "amount", new JsonValue(Math.max(Math.abs(d), 0.001F)));
      } else if (tp.equals("scale")) {
         // 线性 sx 增量（起点1 近似）：endSx=1+d；符号定方向（d<0 → 缩小）
         float e = 1.0F + d;
         if (e <= 0.001F) {
            e = 0.001F;
         }
         setChild(tr, "endSx", new JsonValue(e));
         setChild(tr, "endSy", new JsonValue(e));
         setChild(tr, "dir", new JsonValue(e >= 1.0F ? "in" : "out"));
         setChild(tr, "amount", new JsonValue(e >= 1.0F ? e : 1.0F / e));
         return;
      }
      setEndFromAmount(tr);
   }

   // amount 系：编辑 距离/倍率/角度 → endKey 落盘 + 反算 speed（accel 保持）
   public static void applyAmountToEnd(JsonValue tr) {
      String tp = tr.getString("type", "move");
      int N = segLen(tr);
      setEndFromAmount(tr);
      float a = tr.getFloat("accel", 0.0F);
      float amt = Math.max(Math.abs(tr.getFloat("amount", 1.0F)), 0.001F);
      if (tp.equals("move") || tp.equals("rotate")) {
         setChild(tr, "speed", new JsonValue(speedFromDelta(amt, a, N)));
      } else if (tp.equals("scale")) {
         float e = tr.getFloat("endSx", 1.0F);
         setChild(tr, "speed", new JsonValue(speedFromDelta(e - 1.0F, a, N)));
      }
   }

   // 目标值系：编辑 endKey → 反推 方向+amount + 反算 speed（accel 保持）—— 目标值方向为权威，速度跟随（用户：改目标帧/目标位置未改速度 → 优先反算速度）
   public static void applyEndToSpeed(JsonValue tr) {
      String tp = tr.getString("type", "move");
      int N = segLen(tr);
      float a = tr.getFloat("accel", 0.0F);
      if (tp.equals("move")) {
         float ex = tr.getFloat("endX", 0.0F), ey = tr.getFloat("endY", 0.0F);
         float amt = (float) Math.sqrt(ex * ex + ey * ey);
         if (amt < 0.001F) {
            setChild(tr, "amount", new JsonValue(0.001F));
            setChild(tr, "speed", new JsonValue(0.0F));
            return;
         }
         float deg = (float) Math.toDegrees(Math.atan2(ey, ex));
         if (deg < 0.0F) {
            deg += 360.0F;
         }
         setChild(tr, "amount", new JsonValue(amt));
         setChild(tr, "dirAng", new JsonValue(deg)); // 任意角度方向（0=右、90=下）
         setChild(tr, "speed", new JsonValue(speedFromDelta(amt, a, N)));
      } else if (tp.equals("scale")) {
         float es = tr.getFloat("endSx", 1.0F);
         if (es <= 0.001F) {
            return;
         }
         setChild(tr, "endSy", new JsonValue(es)); // 等比同步
         setChild(tr, "dir", new JsonValue(es >= 1.0F ? "in" : "out"));
         setChild(tr, "amount", new JsonValue(es >= 1.0F ? es : 1.0F / es));
         setChild(tr, "speed", new JsonValue(speedFromDelta(es - 1.0F, a, N)));
      } else if (tp.equals("rotate")) {
         float er = tr.getFloat("endRot", 0.0F);
         float amt = Math.abs(er);
         if (amt < 0.001F) {
            return;
         }
         setChild(tr, "amount", new JsonValue(amt));
         setChild(tr, "dir", new JsonValue(er >= 0 ? "cw" : "ccw"));
         setChild(tr, "speed", new JsonValue(speedFromDelta(er, a, N)));
      }
   }

   // 删除 JsonValue 下指定键（arc remove(int) 按索引，循环删同名）
   private static void removeKey(JsonValue v, String name) {
      while (true) {
         int idx = -1, i = 0;
         for (JsonValue c = v.child; c != null; c = c.next, i++) {
            if (name.equals(c.name)) {
               idx = i;
               break;
            }
         }
         if (idx < 0) {
            break;
         }
         v.remove(idx);
      }
   }

   private static void updateDir4Btn(Button b, String d) {
      b.clearChildren();
      Table tt = new Table();
      tt.add("方向:" + dirCn(d)).fontScale(0.72F); // 11/1：粗略方向 上/下 已删，仅右/左轮换（旧数据上/下仅显示兼容）
      b.add(tt);
   }

   private static void updateScaleDirBtn(Button b, String d) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(d.equals("in") ? "放大" : "缩小").fontScale(0.72F);
      b.add(tt);
   }

   private static void evalDim(JsonValue tracks, int fc, int f, String dim, String endKey, float def, int idx, float[] st) {
      java.util.ArrayList<JsonValue> segs = new java.util.ArrayList<>();
      for (JsonValue tr : tracks) {
         if (!tr.getBoolean("enabled", false)) {
            continue;
         }
         String tp = tr.getString("type", "move");
         if (dimBelongs(tp, dim)) {
            segs.add(tr);
         }
      }
      if (segs.isEmpty()) {
         return;
      }
      boolean hasTarget = false;
      for (JsonValue s : segs) {
         if (s.get("targetFrame") != null || s.get("startFrame") != null) {
            hasTarget = true;
            break;
         }
      }
      if (!hasTarget) {
         // 旧行为：每轨独立（速度*f + 0.5*加速度*f² → 目的值 → 循环；旋转顺/逆由 dir 定符号）
         for (JsonValue tr : segs) {
            if (!trackAffectsDim(tr, dim, endKey)) {
               continue; // 10/31：无本维度目的值/变化量的轨道不参与（move 只设 endX 时对 y 维无贡献）
            }
            String loop = tr.getString("loop", "pingpong");
            float speed = tr.getFloat("speed", 1.0F), accel = tr.getFloat("accel", 0.0F);
            float endVal = trackEndVal(tr, endKey, def);
            float raw = easeVal(def, Math.abs(endVal), speed, accel, f, loop);
            st[idx] = (dim.equals("rot") && tr.getString("dir", "cw").equals("ccw")) ? -raw : raw;
         }
         return;
      }
      // 串联：按 (起始帧, 目的帧) 排序；每轨区间 [startFrame, targetFrame]（默认起始帧=0），起点值=前驱目的值
      for (int i = 1; i < segs.size(); i++) {
         JsonValue a = segs.get(i - 1), b = segs.get(i);
         int sa = a.getInt("startFrame", 0), sb = b.getInt("startFrame", 0);
         int ta = a.getInt("targetFrame", fc - 1), tb = b.getInt("targetFrame", fc - 1);
         if (sb < sa || (sb == sa && tb < ta)) {
            segs.set(i - 1, b);
            segs.set(i, a);
            i = 1;
         }
      }
      float startVal = def;
      for (JsonValue tr : segs) {
         if (!trackAffectsDim(tr, dim, endKey)) {
            continue; // 10/31：无本维度目的值/变化量的轨道不参与串联（否则以默认值当目的值遮蔽有值轨）
         }
         int startF = tr.getInt("startFrame", 0);
         int endF = tr.getInt("targetFrame", fc - 1);
         if (endF < startF) {
            endF = startF;
         }
         if (endF > fc - 1) {
            endF = fc - 1;
         }
         float endVal = trackEndVal(tr, endKey, def);
         if (dim.equals("rot")) {
            endVal = tr.getString("dir", "cw").equals("ccw") ? -Math.abs(endVal) : Math.abs(endVal);
         }
         if (f < startF) {
            // 本轨及后续轨均未开始：当前保持前驱目的值（或默认值）
            st[idx] = startVal;
            return;
         }
         if (f <= endF) {
            int len = endF - startF;
            float t = len <= 0 ? 1.0F : (float) (f - startF) / (float) len;
            float speed = tr.getFloat("speed", 1.0F), accel = tr.getFloat("accel", 0.0F);
            float pos = easePos(t, len, speed, accel, tr.getString("loop", "pingpong"));
            pos = easeCurve(pos, tr.getString("ease", "linear")); // 11/1：变色速率曲线（与帧率无关）
            st[idx] = startVal + (endVal - startVal) * pos;
            return;
         }
         startVal = endVal;
      }
      st[idx] = startVal;
   }

   // 11/1：插值速率曲线（0..1 -> 0..1，两端必达）：linear=线性；quad=y=x²（先慢后快）；sqrt=y=√x（先快后慢）
   public static float easeCurve(float pos, String mode) {
      if (pos <= 0.0F) {
         return 0.0F;
      }
      if (pos >= 1.0F) {
         return 1.0F;
      }
      if ("quad".equals(mode)) {
         return pos * pos;
      }
      if ("sqrt".equals(mode)) {
         return (float) Math.sqrt(pos);
      }
      return pos;
   }

   // 段内归一化 0..1：位移=speed*(t*len)+0.5*accel*(t*len)²，按段末位移归一（段末必达目的值）
   private static float easePos(float t, int len, float speed, float accel, String loop) {
      float L = len;
      float maxRaw = speed * L + 0.5F * accel * L * L;
      float raw = speed * t * L + 0.5F * accel * t * L * t * L;
      float pos = maxRaw == 0.0F ? t : raw / maxRaw;
      if (pos < 0.0F) {
         pos = 0.0F;
      }
      if (pos > 1.0F) {
         pos = 1.0F;
      }
      if (loop.equals("pingpong")) {
         // 11/1 v6：段内只去不回（pos 0→1），走到 targetFrame 到达目标值；
         // 之前公式 1-|2t-1| 把往返压缩在段长内，走到一半就返回（用户：应走到1000帧后才开始返回）
         // 回程由用户建第二段动作（startF=targetFrame, endVal=起点值）实现
      }
      // reset/hold：段内 0→1 正常推进；段末=1 即目的值（f 超出段时由调用方保持末值）
      return pos;
   }

   // 轨道类型是否影响该维度
   private static boolean dimBelongs(String tp, String dim) {
      if (tp.equals("move")) {
         return dim.equals("x") || dim.equals("y");
      } else if (tp.equals("scale")) {
         return dim.equals("sx") || dim.equals("sy");
      } else if (tp.equals("rotate")) {
         return dim.equals("rot");
      } else if (tp.equals("color")) {
         return dim.equals("r") || dim.equals("g") || dim.equals("b") || dim.equals("a");
      }
      return false;
   }

   // 帧序列烘焙：逐帧把 移动/缩放/旋转/变色 渲染到帧贴图 <texName>-anim-<f>.png（预览=烘焙=游玩一致）
   public static void bakeTexAnimFrames(ModState mod, Path jsonFile, String texName, JsonValue anim) {
      Path src = findTexPng(mod, texName);
      if (src == null) {
         return;
      }
      int fc = anim.getInt("frameCount", 4);
      Pixmap sp;
      try {
         sp = new Pixmap(new Fi(src.toFile()));
      } catch (Exception e) {
         return;
      }
      // 预加载所有部件贴图（烘焙时叠加到每帧输出）
      java.util.List<Pixmap> partPms = new java.util.ArrayList<>();
      JsonValue parts = anim.get("parts");
      if (parts != null) {
         for (JsonValue pv : parts) {
            String nm = pv.getString("name", "");
            if (nm.isEmpty()) continue;
            Path lp = findTexPng(mod, nm);
            if (lp == null) continue;
            try {
               Pixmap pp = new Pixmap(new Fi(lp.toFile()));
               partPms.add(pp);
            } catch (Exception e) {
            }
         }
      }
      // 11/1 新增：读方块 json 的 texLayers + 主体贴图，把动画帧合成到主体上（游戏画主体=合成结果）
      JsonValue root = null;
      String contentName = null;
      Pixmap basePix = null;
      float[] layerPos = null; // 当前贴图在 texLayers 里的位置参数
      java.util.List<JsonValue> otherLayers = new java.util.ArrayList<>();
      java.util.List<Pixmap> otherLayerPms = new java.util.ArrayList<>();
      boolean composeOnMain = false;
      try {
         root = new JsonReader().parse(Files.readString(jsonFile, StandardCharsets.UTF_8));
         contentName = root.getString("name", baseName(jsonFile));
         JsonValue layers = root.get("texLayers");
         if (layers != null && layers.size > 0) {
            Path basePath = findTexPng(mod, contentName);
            if (basePath != null && Files.isRegularFile(basePath)) {
               basePix = new Pixmap(new Fi(basePath.toFile()));
               for (JsonValue lv : layers) {
                  String nm = lv.getString("name", "");
                  if (nm.isEmpty()) continue;
                  if (nm.equals(texName)) {
                     layerPos = new float[]{lv.getFloat("x", 0.0F), lv.getFloat("y", 0.0F),
                        lv.getFloat("sx", 1.0F), lv.getFloat("sy", 1.0F), lv.getFloat("rot", 0.0F), lv.getFloat("alpha", 1.0F)};
                  } else {
                     Path lp = findTexPng(mod, nm);
                     if (lp != null && Files.isRegularFile(lp)) {
                        try {
                           otherLayerPms.add(new Pixmap(new Fi(lp.toFile())));
                           otherLayers.add(lv);
                        } catch (Exception e) {
                        }
                     }
                  }
               }
               composeOnMain = true;
            }
         }
      } catch (Exception e) {
      }
      try {
         for (int f = 0; f < fc; f++) {
            float[] st = texAnimState(anim, f);
            Pixmap fr = bakeFramePixmap(sp, st);
            // 叠加部件（按基础参数 x/y/sx/sy/rot，部件无独立动画）
            if (parts != null) {
               int idx = 0;
               for (JsonValue pv : parts) {
                  if (idx >= partPms.size()) break;
                  blitPartOnto(fr, partPms.get(idx), pv.getFloat("x", 0.0F), pv.getFloat("y", 0.0F),
                     pv.getFloat("sx", 1.0F), pv.getFloat("sy", 1.0F), pv.getFloat("rot", 0.0F));
                  idx++;
               }
            }
            Pixmap out;
            String outName;
            if (composeOnMain && basePix != null) {
               // 画布尺寸=所有贴图最大尺寸（不是主体尺寸！否则大图被裁剪）
               int cw = basePix.getWidth(), ch = basePix.getHeight();
               cw = Math.max(cw, sp.getWidth());
               ch = Math.max(ch, sp.getHeight());
               for (Pixmap pp : partPms) { cw = Math.max(cw, pp.getWidth()); ch = Math.max(ch, pp.getHeight()); }
               for (Pixmap pp : otherLayerPms) { cw = Math.max(cw, pp.getWidth()); ch = Math.max(ch, pp.getHeight()); }
               out = new Pixmap(cw, ch);
               // 主体画在画布中心
               ContentPreviewUI.layerOver(out, basePix, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 1.0F);
               if (layerPos != null) {
                  ContentPreviewUI.layerOver(out, fr, layerPos[0], layerPos[1], layerPos[2], layerPos[3], layerPos[4], layerPos[5]);
               } else {
                  ContentPreviewUI.layerOver(out, fr, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 1.0F);
               }
               fr.dispose();
               for (int i = 0; i < otherLayers.size(); i++) {
                  JsonValue lv = otherLayers.get(i);
                  ContentPreviewUI.layerOver(out, otherLayerPms.get(i), lv.getFloat("x", 0.0F), lv.getFloat("y", 0.0F),
                     lv.getFloat("sx", 1.0F), lv.getFloat("sy", 1.0F), lv.getFloat("rot", 0.0F), lv.getFloat("alpha", 1.0F));
               }
               outName = contentName;
            } else {
               out = fr;
               outName = texName;
            }
            PixmapIO.writePng(new Fi(src.getParent().resolve(outName + "-anim-" + f + ".png").toFile()), out);
            out.dispose();
         }
      } finally {
         sp.dispose();
         for (Pixmap pp : partPms) pp.dispose();
         if (basePix != null) basePix.dispose();
         for (Pixmap pp : otherLayerPms) pp.dispose();
      }
   }

   // 把部件 Pixmap 按 (dx,dy,sx,sy,rot) 变换叠加到输出 Pixmap（alpha 混合）
   private static void blitPartOnto(Pixmap dst, Pixmap part, float dx, float dy, float sx, float sy, float rot) {
      int dw = dst.getWidth(), dh = dst.getHeight();
      int pw = part.getWidth(), ph = part.getHeight();
      float dcx = dw / 2.0F, dcy = dh / 2.0F;   // 输出中心
      float pcx = pw / 2.0F, pcy = ph / 2.0F;   // 部件中心
      double rad = Math.toRadians(rot);
      float cos = (float)Math.cos(rad), sin = (float)Math.sin(rad);
      for (int y = 0; y < dh; y++) {
         for (int x = 0; x < dw; x++) {
            // 逆变换：输出像素 → 部件像素
            float lx = (x - dcx - dx) / Math.max(sx, 0.01F);
            float ly = (y - dcy - dy) / Math.max(sy, 0.01F);
            float ox = lx, oy = ly;
            float sx2 = ox * cos - oy * sin + pcx;
            float sy2 = ox * sin + oy * cos + pcy;
            int si = (int)Math.floor(sx2);
            int sj = (int)Math.floor(sy2);
            if (si < 0 || sj < 0 || si >= pw || sj >= ph) continue;
            int raw = part.getRaw(si, sj);
            int pa = (raw >>> 24) & 0xff;
            if (pa == 0) continue;
            int dr = (dst.getRaw(x, y) >>> 16) & 0xff;
            int dg = (dst.getRaw(x, y) >>> 8) & 0xff;
            int db = dst.getRaw(x, y) & 0xff;
            int pr = (raw >>> 16) & 0xff;
            int pg = (raw >>> 8) & 0xff;
            int pb = raw & 0xff;
            float a = pa / 255.0F;
            int nr = (int)(pr * a + dr * (1 - a));
            int ng = (int)(pg * a + dg * (1 - a));
            int nb = (int)(pb * a + db * (1 - a));
            dst.setRaw(x, y, (pa << 24) | (nr << 16) | (ng << 8) | nb);
         }
      }
   }

   // 逐像素：输出像素经 平移→缩放→绕中心旋转 的逆变换取源像素，再乘颜色
   private static Pixmap bakeFramePixmap(Pixmap src, float[] st) {
      int w = src.getWidth(), h = src.getHeight();
      Pixmap out = new Pixmap(w, h);
      float mx = st[0], my = st[1], sx = st[2], sy = st[3], rot = st[4];
      float r = st[5], g = st[6], b = st[7], a = st[8];
      float cx = w / 2.0F, cy = h / 2.0F;
      double rad = Math.toRadians(rot);
      float cos = (float)Math.cos(rad), sin = (float)Math.sin(rad);
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            float dx = (x - mx) / Math.max(sx, 0.01F);
            float dy = (y - my) / Math.max(sy, 0.01F);
            float ox = dx - cx, oy = dy - cy;
            float sxp = ox * cos + oy * sin + cx;
            float syp = -ox * sin + oy * cos + cy;
            int si = (int)Math.floor(sxp);
            int sj = (int)Math.floor(syp);
            if (si < 0 || sj < 0 || si >= w || sj >= h) {
               continue;
            }
            int raw = src.getRaw(si, sj);
            int nr = Math.min(255, (int)(((raw >>> 24) & 0xff) * r));
            int ng = Math.min(255, (int)(((raw >>> 16) & 0xff) * g));
            int nb = Math.min(255, (int)(((raw >>> 8) & 0xff) * b));
            int na = Math.min(255, (int)((raw & 0xff) * a));
            out.setRaw(x, y, (nr << 24) | (ng << 16) | (nb << 8) | na);
         }
      }
      return out;
   }

   // 事件触发运行时载体：写 <texName>-anim.json（帧序列+事件配置）+ scripts/texanim_<content>.js 模板
   // 事件=condition 含 按键/点击/速度超阈值；hold（末帧保持）在循环字段 loop=hold
   // ===== 11/1 点染（spot tint）：只染"以点染位置为圆心的圆"与贴图的交集 =====
   // 用户口径（11/1）：半径不需要参数 —— 看的是点染位置到需染色像素的距离，即"圆形与贴图的交集"，
   // 只需把颜色点染到贴图上即可。因此：
   //   半径 = 圆心到贴图最远不透明像素的距离（恰好包住整张贴图，无需用户输入）；
   //   圆内按距离线性衰减（圆心最强=1 -> 圆沿=0），圆外不染（与"整体变色"明确区分）。
   // 叠加层做法：RGB=源贴图 RGB（保留明暗），A=源A×权重；绘制时乘目标色 C
   //   -> 结果 = 源×(1-w+w·C)：圆内乘目标色、圆外原色，且天然裁剪在贴图轮廓内。

   /** 点染权重 0..1：d>=radius -> 0；圆心 -> 1；中间线性衰减 */
   public static float stainWeight(float px, float py, float cx, float cy, float radius) {
      return stainWeight(px, py, cx, cy, radius, "linear", 1.0F);
   }

   /** 11/1 点染径向权重：wgt=1-d/r（线性衰减），再按 ease 曲线（linear/quad/sqrt）塑形，
       rate=渐变陡缓倍率（1=默认；>1 衰减慢=颜色变化平缓；<1 衰减快=颜色变化急）。两端必达。 */
   public static float stainWeight(float px, float py, float cx, float cy, float radius, String easeMode, float rate) {
      float r = radius <= 0.001F ? 1.0F : radius;
      float dx = px - cx, dy = py - cy;
      float d = (float) Math.sqrt(dx * dx + dy * dy);
      if (d >= r) {
         return 0.0F;
      }
      float w = 1.0F - d / r;
      w = easeCurve(w, easeMode);
      float k = Math.max(rate, 0.1F);
      if (Math.abs(k - 1.0F) > 0.01F) {
         w = (float) Math.pow(w, 1.0F / k);
      }
      return w;
   }

   /** 点染半径：圆心(cx,cy) 到贴图最远不透明像素的距离（无半径参数时自动取，保证圆包住整张贴图） */
   public static float stainRadius(Pixmap src, float cx, float cy) {
      int w = src.getWidth(), h = src.getHeight();
      float best = 0.0F;
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int raw = src.getRaw(x, y);
            int a = raw & 0xff; // arc rgba8888 raw = R<<24|G<<16|B<<8|A（alpha 在低位）
            if (a == 0) {
               continue;
            }
            float dx = x + 0.5F - cx, dy = y + 0.5F - cy;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > best) {
               best = d;
            }
         }
      }
      return best;
   }

   /** 点染叠加图：RGB=源 RGB（保留明暗），A=源A×权重（只留圆内、按距离衰减）；radiusOverride>0 用用户长度，否则自动包住贴图 */
   public static Pixmap makeStainPixmap(Pixmap src, float cx, float cy) {
      return makeStainPixmap(src, cx, cy, -1.0F);
   }

   public static Pixmap makeStainPixmap(Pixmap src, float cx, float cy, float radiusOverride) {
      return makeStainPixmap(src, cx, cy, radiusOverride, "linear", 1.0F);
   }

   public static Pixmap makeStainPixmap(Pixmap src, float cx, float cy, float radiusOverride, String easeMode, float rate) {
      int w = src.getWidth(), h = src.getHeight();
      float radius = radiusOverride > 0.0F ? radiusOverride : stainRadius(src, cx, cy);
      Pixmap out = new Pixmap(w, h);
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int raw = src.getRaw(x, y);
            int a = raw & 0xff;
            if (a == 0) {
               continue;
            }
            float wgt = stainWeight(x + 0.5F, y + 0.5F, cx, cy, radius, easeMode, rate);
            int na = Math.min(255, (int) (a * wgt));
            if (na == 0) {
               continue;
            }
            out.setRaw(x, y, (raw & 0xFFFFFF00) | na);
         }
      }
      return out;
   }

   /** 起点色蒙版（可选）：RGB=起点色 fr/fg/fb（0..1），A=源A（圆内整块、圆外=0）；
       叠在主体上把"圆内"先刷成起点色，再叠目标色衰减层 -> 圆内=起点色→终点色按距离过渡，圆外=原图原色 */
   public static Pixmap makeStainMaskPixmap(Pixmap src, float cx, float cy, float radiusOverride, float fr, float fg, float fb) {
      return makeStainMaskPixmap(src, cx, cy, radiusOverride, fr, fg, fb, "linear", 1.0F);
   }

   public static Pixmap makeStainMaskPixmap(Pixmap src, float cx, float cy, float radiusOverride, float fr, float fg, float fb, String easeMode, float rate) {
      int w = src.getWidth(), h = src.getHeight();
      float radius = radiusOverride > 0.0F ? radiusOverride : stainRadius(src, cx, cy);
      int r8 = Math.min(255, Math.max(0, (int) (fr * 255.0F)));
      int g8 = Math.min(255, Math.max(0, (int) (fg * 255.0F)));
      int b8 = Math.min(255, Math.max(0, (int) (fb * 255.0F)));
      Pixmap out = new Pixmap(w, h);
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int raw = src.getRaw(x, y);
            int a = raw & 0xff;
            if (a == 0) {
               continue;
            }
            float wgt = stainWeight(x + 0.5F, y + 0.5F, cx, cy, radius, easeMode, rate);
            if (wgt <= 0.001F) {
               continue;
            }
            out.setRaw(x, y, (r8 << 24) | (g8 << 16) | (b8 << 8) | a);
         }
      }
      return out;
   }

   private static Texture stainTexLive; // 当前画布点染叠加层的纹理（换图/重建时释放上一张）
   private static Texture stainMaskTexLive; // 当前画布点染起点色蒙版层的纹理

   /** 取"启用且开了点染"的那条变色轨道（与 stainPoint 同源判定），供画布圆心标记写回坐标；无则 null */
   private static JsonValue stainTrack(JsonValue anim) {
      JsonValue tracks = anim == null ? null : anim.get("tracks");
      if (tracks == null) {
         return null;
      }
      for (JsonValue tr : tracks) {
         if (!tr.getBoolean("enabled", false)) {
            continue;
         }
         if (!"color".equals(tr.getString("type", "move"))) {
            continue;
         }
         if (!tr.getBoolean("stain", false)) {
            continue;
         }
         return tr;
      }
      return null;
   }

   /** 动画里是否开了点染、圆心在哪：任一启用变色轨道 stain=true -> {stainX,stainY}（缺省 -1=贴图中心）；无则 null */
   private static float[] stainPoint(JsonValue anim, float defX, float defY) {
      JsonValue tracks = anim == null ? null : anim.get("tracks");
      if (tracks == null) {
         return null;
      }
      for (JsonValue tr : tracks) {
         if (!tr.getBoolean("enabled", false)) {
            continue;
         }
         if (!"color".equals(tr.getString("type", "move"))) {
            continue;
         }
         if (!tr.getBoolean("stain", false)) {
            continue;
         }
         return new float[]{tr.getFloat("stainX", defX), tr.getFloat("stainY", defY)};
      }
      return null;
   }

   // 点染叠加贴图落盘：<贴图名>-stain.png（目标色衰减层）；配了起点色再写 <贴图名>-stainmask.png（圆内整块刷起点色）；
   // 返回 {stainAtlas, maskAtlas}，缺失=空串
   private static String[] bakeStainSprite(ModState mod, String texName, float cx, float cy, float lenPx, boolean hasFrom, float fr, float fg, float fb, String easeMode, float rate) {
      Path src = findTexPng(mod, texName);
      if (src == null) {
         return new String[]{"", ""};
      }
      try {
         Pixmap sp = new Pixmap(new Fi(src.toFile()));
         if (cx < 0.0F) {
            cx = sp.getWidth() / 2.0F;
         }
         if (cy < 0.0F) {
            cy = sp.getHeight() / 2.0F;
         }
         Pixmap stain = makeStainPixmap(sp, cx, cy, lenPx, easeMode, rate);
         PixmapIO.writePng(new Fi(src.getParent().resolve(texName + "-stain.png").toFile()), stain);
         stain.dispose();
         String maskName = "";
         if (hasFrom) {
            Pixmap mk = makeStainMaskPixmap(sp, cx, cy, lenPx, fr, fg, fb, easeMode, rate);
            PixmapIO.writePng(new Fi(src.getParent().resolve(texName + "-stainmask.png").toFile()), mk);
            mk.dispose();
            maskName = atlasName(mod, texName + "-stainmask");
         }
         sp.dispose();
         return new String[]{atlasName(mod, texName + "-stain"), maskName};
      } catch (Exception e) {
         return new String[]{"", ""};
      }
   }

   // 关掉点染后清掉旧叠加贴图，避免 atlas 里留垃圾
   private static void dropStainSprite(ModState mod, String texName) {
      Path src = findTexPng(mod, texName);
      if (src == null) {
         return;
      }
      try {
         Files.deleteIfExists(src.getParent().resolve(texName + "-stain.png"));
         Files.deleteIfExists(src.getParent().resolve(texName + "-stainmask.png"));
      } catch (Exception ignored) {
      }
   }

   // 写 spec 用：开了点染 -> 烘焙叠加贴图并返回 {stainAtlas, maskAtlas}；没开 -> 删旧图返回空
   private static String[] bakeStainFor(ModState mod, String texName, JsonValue anim) {
      JsonValue tr = stainTrack(anim);
      if (tr == null) {
         dropStainSprite(mod, texName);
         return new String[]{"", ""};
      }
      float[] pt = stainPoint(anim, -1.0F, -1.0F);
      float len = tr.getFloat("stainLen", -1.0F);
      boolean hasFrom = tr.get("stainFromR") != null;
      float fr = tr.getFloat("stainFromR", 1.0F);
      float fg = tr.getFloat("stainFromG", 1.0F);
      float fb = tr.getFloat("stainFromB", 1.0F);
      String ease = tr.getString("ease", "linear");
      float rate = tr.getFloat("stainRate", 1.0F);
      return bakeStainSprite(mod, texName, pt == null ? -1.0F : pt[0], pt == null ? -1.0F : pt[1], len, hasFrom, fr, fg, fb, ease, rate);
   }

   public static void genTexAnimRuntime(ModState mod, Path jsonFile, JsonValue root, String texName) {
      try {
         JsonValue anim = getTexAnim(root, texName);
         if (anim.child == null && anim.get("frameCount") == null && anim.get("tracks") == null && anim.get("kf") == null) {
            return;
         }
         Path src = findTexPng(mod, texName);
         if (src == null) {
            return;
         }
         String contentName = root.getString("name", baseName(jsonFile));
         JsonValue cfg = new JsonValue(JsonValue.ValueType.object);
         cfg.addChild("content", new JsonValue(contentName));
         cfg.addChild("tex", new JsonValue(texName));
         cfg.addChild("frames", new JsonValue(anim.getInt("frameCount", 4)));
         cfg.addChild("frameStep", new JsonValue(anim.getInt("frameStep", 6))); // 11/1：帧间隔（逻辑tick/帧，1/60秒），预览=游玩同源
         cfg.addChild("events", new JsonValue(JsonValue.ValueType.array));
         JsonValue tracks = anim.get("tracks");
         if (tracks != null) {
            for (JsonValue tr : tracks) {
               String c = tr.getString("condition", "");
               if (c.isEmpty()) {
                  continue;
               }
               JsonValue ev = new JsonValue(JsonValue.ValueType.object);
               ev.addChild("trigger", new JsonValue(c));
               ev.addChild("type", new JsonValue(tr.getString("type", "move")));
               ev.addChild("loop", new JsonValue(tr.getString("loop", "pingpong")));
               ev.addChild("speed", new JsonValue(tr.getFloat("speed", 1.0F)));
               ev.addChild("accel", new JsonValue(tr.getFloat("accel", 0.0F)));
               cfg.get("events").addChild(ev);
            }
         }
         ContentJson.cleanNumTree(cfg); Files.write(src.getParent().resolve(texName + "-anim.json"), cfg.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         // 改 JSON：type → newtest.AnimWall，加动画字段（每方块独立播放）
         try {
            JsonValue t = root.get("type");
            if (t != null) t.set("newtest.AnimWall"); else root.addChild("type", new JsonValue("newtest.AnimWall"));
            JsonValue ap = root.get("animPrefix");
            if (ap != null) ap.set(contentName); else root.addChild("animPrefix", new JsonValue(contentName));
            JsonValue af = root.get("animFrames");
            if (af != null) af.set(anim.getInt("frameCount", 4), String.valueOf(anim.getInt("frameCount", 4))); else root.addChild("animFrames", new JsonValue(anim.getInt("frameCount", 4)));
            JsonValue as = root.get("animFrameStep");
            if (as != null) as.set(anim.getInt("frameStep", 6), String.valueOf(anim.getInt("frameStep", 6))); else root.addChild("animFrameStep", new JsonValue(anim.getInt("frameStep", 6)));
            // 运行时动态画层：扁平字段，draw() 直接读
            JsonValue tr0 = (tracks != null && tracks.size > 0) ? tracks.get(0) : null;
            float ex = tr0 != null ? tr0.getFloat("endX", 0f) : 0f;
            float ey = tr0 != null ? tr0.getFloat("endY", 0f) : 0f;
            int segFrames = tr0 != null ? tr0.getInt("targetFrame", 100) : 100;
            // atlas region 名 = mod.name + "-" + sprites下文件名（Mods.java:383 自动加前缀）
            String layerRegion = mod.name + "-" + texName;
            float lsp = tr0 != null ? tr0.getFloat("speed", 0f) : 0f;
            float lac = tr0 != null ? tr0.getFloat("accel", 0f) : 0f;
            String lloop = tr0 != null ? tr0.getString("loop", "pingpong") : "pingpong";
            JsonValue lr = root.get("layerRegionName");
            if (lr != null) lr.set(layerRegion); else root.addChild("layerRegionName", new JsonValue(layerRegion));
            JsonValue lex = root.get("layerEndX");
            if (lex != null) lex.set(ex, String.valueOf(ex)); else root.addChild("layerEndX", new JsonValue(ex));
            JsonValue ley = root.get("layerEndY");
            if (ley != null) ley.set(ey, String.valueOf(ey)); else root.addChild("layerEndY", new JsonValue(ey));
            JsonValue lspv = root.get("layerSpeed");
            if (lspv != null) lspv.set(lsp, String.valueOf(lsp)); else root.addChild("layerSpeed", new JsonValue(lsp));
            JsonValue lacv = root.get("layerAccel");
            if (lacv != null) lacv.set(lac, String.valueOf(lac)); else root.addChild("layerAccel", new JsonValue(lac));
            JsonValue llo = root.get("layerLoop");
            if (llo != null) llo.set(lloop); else root.addChild("layerLoop", new JsonValue(lloop));
            JsonValue lf = root.get("layerFrames");
            if (lf != null) lf.set(segFrames, String.valueOf(segFrames)); else root.addChild("layerFrames", new JsonValue(segFrames));
            JsonValue lfs = root.get("layerFrameStep");
            if (lfs != null) lfs.set(anim.getInt("frameStep", 6), String.valueOf(anim.getInt("frameStep", 6))); else root.addChild("layerFrameStep", new JsonValue(anim.getInt("frameStep", 6)));
            // update=false 的墙，Building 不会被加入更新列表（Tile.init: shouldAdd=block.update），
            // AnimWallBuild.update() 永不 tick，帧冻结在第 0 帧 → 动画墙必须强制 update=true
            JsonValue up = root.get("update");
            if (up != null) up.set(true); else root.addChild("update", new JsonValue(true));
            Files.write(jsonFile, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         } catch (Exception e2) {}
         // 不再生成 JS（AnimWall 是 Java 类，自己处理动画）
         Path scripts = ModManager.projectRoot(mod).resolve("scripts");
         Files.createDirectories(scripts);
         // 不再生成 JS（AnimWall 是 Java 类，自己处理动画）
      } catch (Exception e) {
      }
   }

   // ============ 11/1 v2：运行时数据 animSpec（纯函数驱动，不烘焙帧图） ============
   // 旧方案（bakeTexAnimFrames + genTexAnimRuntime + JS 模板）已废弃：帧图是"拍摄"，会被画布裁剪、撑大 atlas，
   // 且 JS 模板在 Rhino 下语法错误导致整条 require 链崩。现在只把 texLayers + texAnim 编译成 animSpec 字符串，
   // AnimWall 在 draw() 里用与预览完全相同的公式实时求值并逐层绘制。

   // atlas region 名规则（_re_tf Mods.java:382）：文件名已以 "<modname>-" 开头则不再叠前缀
   public static String atlasName(ModState mod, String texName) {
      return AnimWall.atlasNameFor(mod == null ? "" : mod.name, texName);
   }

   // 深拷贝一份动画数据，并把 loop / cond 提到动画节点上（运行时按它决定循环方式与是否自动播放）
   private static JsonValue normAnim(JsonValue anim) {
      JsonValue na = new JsonReader().parse(anim.toJson(OutputType.json));
      String loop = "reset";
      String cond = "";
      JsonValue tracks = na.get("tracks");
      if (tracks != null) {
         for (JsonValue tr : tracks) {
            if (!tr.getBoolean("enabled", false)) {
               continue;
            }
            loop = tr.getString("loop", "reset");
            cond = tr.getString("condition", "");
            break;
         }
      }
      setChild(na, "loop", new JsonValue(loop));
      setChild(na, "cond", new JsonValue(cond));
      return na;
   }

   // 多贴图动画类路由：原方块类型(简单名) → newtest 动画类。
   // 必须 extends 各自原生底座，否则 type 被替换成 AnimWall 会剥离方块功能（发电/钻探/运输…）。
   private static final java.util.Map<String,String> ANIM_CLASS_FOR_BASE = new java.util.HashMap<>();
   static {
      ANIM_CLASS_FOR_BASE.put("Wall", "newtest.AnimWall");
      ANIM_CLASS_FOR_BASE.put("CoreBlock", "newtest.AnimCoreBlock");
      ANIM_CLASS_FOR_BASE.put("PowerGenerator", "newtest.AnimPowerGenerator");
      ANIM_CLASS_FOR_BASE.put("PowerNode", "newtest.AnimPowerNode");
      ANIM_CLASS_FOR_BASE.put("StorageBlock", "newtest.AnimStorageBlock");
      ANIM_CLASS_FOR_BASE.put("Drill", "newtest.AnimDrill");
      ANIM_CLASS_FOR_BASE.put("Conveyor", "newtest.AnimConveyor");
      ANIM_CLASS_FOR_BASE.put("ArmoredConveyor", "newtest.AnimArmoredConveyor");
      ANIM_CLASS_FOR_BASE.put("StackConveyor", "newtest.AnimStackConveyor");
      ANIM_CLASS_FOR_BASE.put("ItemBridge", "newtest.AnimItemBridge");
      ANIM_CLASS_FOR_BASE.put("BufferedItemBridge", "newtest.AnimBufferedItemBridge");
      // 11/12：相织布水导管桥（LiquidBridge，继承 ItemBridge）并入「多贴图（合成层）编辑器」——
      // 复用 AnimItemBridge 的思路，但新建 AnimLiquidBridge（extends LiquidBridge，build 用
      // LiquidBridgeBuild）以保留运液逻辑，避免直接复用 AnimItemBridge 把液体桥退化成物品桥。
      // 贴图前缀由 BlockSpriteGroups.vanillaBaseFor 按内容 json 解析：普通导管桥模板取 bridge-conduit、
      // 相织布水导管桥模板取 phase-conduit（两者引擎类同为 LiquidBridge，不能只按 type 判），
      // 故相织布桥(ItemBridge)→AnimItemBridge 的并入方式原样照抄，仅类型键换 LiquidBridge、类换 AnimLiquidBridge。
      ANIM_CLASS_FOR_BASE.put("LiquidBridge", "newtest.AnimLiquidBridge");
      ANIM_CLASS_FOR_BASE.put("Junction", "newtest.AnimJunction");
      ANIM_CLASS_FOR_BASE.put("Router", "newtest.AnimRouter");
      ANIM_CLASS_FOR_BASE.put("MassDriver", "newtest.AnimMassDriver");
      ANIM_CLASS_FOR_BASE.put("Unloader", "newtest.AnimUnloader");
      ANIM_CLASS_FOR_BASE.put("UnitFactory", "newtest.AnimUnitFactory");
      ANIM_CLASS_FOR_BASE.put("ItemTurret", "newtest.TurretBarrel");
      // 11/7 扩：能量炮塔系也提供多武器运行时类（各自 extends 原生类，保留耗电/激光行为）
      ANIM_CLASS_FOR_BASE.put("PowerTurret", "newtest.TurretPowerBarrel");
      ANIM_CLASS_FOR_BASE.put("LaserTurret", "newtest.TurretLaserBarrel");
   }

   /** 原方块类型(简单名) → 动画类 FQN；未覆盖返回 null（保持原生，不破坏功能） */
   private static String animClassFor(String baseType) {
      if (baseType == null) return null;
      String simple = BlockSpriteGroups.simpleType(baseType);
      // 11/19 本 Mod 核心标签 → 动画核心（AnimCoreBlock 继承 ModCoreBlock，标签与放行逻辑不丢）
      if ("ModCoreBlock".equals(simple)) return "newtest.AnimCoreBlock";
      return ANIM_CLASS_FOR_BASE.get(simple);
   }

   /** 从遗留的 newtest.Anim* 类名反推原方块类型（旧版写死了 AnimWall 时恢复用） */
   private static String baseTypeFromAnimClass(String animClass) {
      if (animClass == null) return null;
      if ("newtest.TurretBarrel".equals(animClass)) return "ItemTurret";
      if ("newtest.TurretPowerBarrel".equals(animClass)) return "PowerTurret";
      if ("newtest.TurretLaserBarrel".equals(animClass)) return "LaserTurret";
      // 11/19 本 Mod 核心标签类：动画编辑按原生 CoreBlock 处理（AnimCoreBlock 继承自它）
      if ("newtest.ModCoreBlock".equals(animClass)) return "CoreBlock";
      if (animClass.startsWith("newtest.Anim")) return animClass.substring("newtest.Anim".length());
      return null;
   }

   /**
    * 11/7 再扩：把 spec 里各 weapon 节点的 bulletDef 收集成顶层 weaponBullets[]，
    * 并把它替换成 bulletIndex（int）。遍历顺序必须与 TurretBarrel.WeaponRuntime.parse
    * 的合并顺序一致：先 layers[i].weapon，再 weapons[]，否则子弹会串门。
    * 纯函数，不依赖 ModState / 磁盘，可直接单测。
    */
   public static JsonValue collectWeaponBullets(JsonValue spec) {
      JsonValue out = new JsonValue(JsonValue.ValueType.array);
      if (spec == null) return out;
      JsonValue layers = spec.get("layers");
      if (layers != null) {
         for (JsonValue layer : layers) {
            assignBulletIndex(layer == null ? null : layer.get("weapon"), out);
         }
      }
      JsonValue list = spec.get("weapons");
      if (list != null) {
         for (JsonValue w : list) assignBulletIndex(w, out);
      }
      return out;
   }

   private static void assignBulletIndex(JsonValue w, JsonValue out) {
      if (w == null) return;
      // 老链路优先：先给内联子弹 bulletDef 编号，老内容的 bulletIndex 因此完全不变。
      JsonValue def = w.get("bulletDef");
      boolean hasDef = false;
      if (def != null) {
         while (w.get("bulletDef") != null) w.remove("bulletDef");
         if (def.isObject() && def.child != null) {
            int idx = 0;
            for (JsonValue ignored : out) idx++;
            out.addChild(new JsonReader().parse(def.toJson(OutputType.json)));
            out.size++;
            while (w.get("bulletIndex") != null) w.remove("bulletIndex");
            w.addChild("bulletIndex", new JsonValue(idx));
            hasDef = true;
         }
      }
      // 12/1(4)：同资源多弹药的额外子弹同样收进顶层 weaponBullets[]（走同一条 ContentParser/init 路径），
      // 武器节点只留 ammoAltIndices[]（int 数组），运行时按它与 ammoAltModes[] 一一对应取弹。
      JsonValue alts = w.get("ammoAltBullets");
      if (alts != null && alts.isArray()) {
         while (w.get("ammoAltBullets") != null) w.remove("ammoAltBullets");
         JsonValue idxArr = new JsonValue(JsonValue.ValueType.array);
         for (JsonValue a : alts) {
            if (a == null || !a.isObject() || a.child == null) continue;
            int idx = 0;
            for (JsonValue ignored : out) idx++;
            out.addChild(new JsonReader().parse(a.toJson(OutputType.json)));
            out.size++;
            idxArr.addChild("0", new JsonValue(idx));
            idxArr.size++;
         }
         while (w.get("ammoAltIndices") != null) w.remove("ammoAltIndices");
         if (idxArr.size > 0) w.addChild("ammoAltIndices", idxArr);
      }
      if (!hasDef) return;
   }

   /**
    * 11/7 多武器：把 texLayers[i].weapon（编辑器可读配置）编译成运行时 spec 的层 weapon 节点。
    * 引擎忽略 texLayers 这类编辑器字段，真正被 newtest.TurretBarrel 读取的是 animSpec 字符串，
    * 所以必须在这里编译；未启用（无 enabled:true）返回 null，旧内容完全不受影响。
    * 纯函数，不依赖 ModState / 磁盘，可直接单测。
    */
   /**
    * 11/7 全参数独立：把单个武器节点（编辑器可读配置）编译成运行时 spec 的武器对象。
    * 复制武器节点下【所有】扁平键（数值/布尔/字符串），跳过 enabled / bullet（bullet 走 bulletDef），
    * 因此 UI 新增的任何每门武器参数都会自动编译进 animSpec，无需在此逐键罗列。
    * 纯函数，不依赖 ModState / 磁盘，可直接单测。
    */
   private static JsonValue buildOneWeaponSpec(JsonValue w) {
      JsonValue o = new JsonValue(JsonValue.ValueType.object);
      for (JsonValue c : w) {
         if (c == null) continue;
         String k = c.name;
         if (k == null || k.equals("enabled") || k.equals("bullet")) continue;
         if (c.isNumber()) o.addChild(k, new JsonValue(c.asFloat()));
         else if (c.isBoolean()) o.addChild(k, new JsonValue(c.asBoolean()));
         else if (c.isString()) o.addChild(k, new JsonValue(c.asString()));
         // 12/1(4)：同资源多弹药把「额外子弹」数组挂在武器节点上（ammoAltBullets / ammoAltModes），
         // 这里整段带进 spec，随后由 collectWeaponBullets 收进顶层 weaponBullets[]。
         else if (c.isArray() || c.isObject()) o.addChild(k, new JsonReader().parse(c.toJson(OutputType.json)));
      }
      JsonValue bullet = w.get("bullet");
      if (bullet != null && bullet.isObject() && bullet.child != null) {
         o.addChild("bulletDef", new JsonReader().parse(bullet.toJson(OutputType.json)));
      }
      return o;
   }

   public static JsonValue buildLayerWeaponSpec(JsonValue lv) {
      if (lv == null) return null;
      JsonValue w = lv.get("weapon");
      if (w == null || !w.getBoolean("enabled", false)) return null;
      return buildOneWeaponSpec(w);
   }

   /**
    * 11/7 深夜「分贴图自带镜像」：镜像副本的独立武器参数。
    * 复制本门武器全部字段，只把炮口 X 取反（等价于单位 Weapon.mirror 的 x'=-x），
    * 其余参数原样继承。写进 spec 的第二条层后，WeaponRuntime.parse 会把它解析成
    * 一门真正独立的 WeaponDef：独立冷却、独立扣资源、独立射弹，且 UI 不新增行数。
    */
   public static JsonValue mirroredWeaponSpec(JsonValue weaponNode) {
      if (weaponNode == null) return null;
      JsonValue src = buildOneWeaponSpec(weaponNode);
      JsonValue out = new JsonValue(JsonValue.ValueType.object);
      for (JsonValue c : src) {
         if (c == null || c.name == null) continue;
         String k = c.name;
         if ((k.equals("fireX") || k.equals("shootX")) && c.isNumber()) {
            out.addChild(k, new JsonValue(-c.asFloat()));
         } else if (c.isNumber()) {
            out.addChild(k, new JsonValue(c.asFloat()));
         } else if (c.isBoolean()) {
            out.addChild(k, new JsonValue(c.asBoolean()));
         } else if (c.isString()) {
            out.addChild(k, new JsonValue(c.asString()));
         } else if (c.isObject() || c.isArray()) {
            out.addChild(k, new JsonReader().parse(c.toJson(OutputType.json)));
         }
      }
      return out;
   }

   /**
    * 11/7 扩：把顶层编辑器字段 texWeapons（不绑定分贴图的独立武器列表）编译成 animSpec.weapons[]。
    * 字段与层武器完全一致（少一个 enabled：列表里存在即启用），运行时 TurretBarrel.WeaponRuntime.parse
    * 会把 layers[i].weapon 与 weapons[] 合并成同一份列表。空列表返回空数组，调用方不写节点 → 旧 animSpec 不变。
    * 纯函数，不依赖 ModState / 磁盘，可直接单测。
    */
   public static JsonValue buildWeaponListSpec(JsonValue root) {
      JsonValue arr = new JsonValue(JsonValue.ValueType.array);
      if (root == null) return arr;
      JsonValue list = root.get("texWeapons");
      if (list == null) return arr;
      for (JsonValue w : list) {
         if (w == null) continue;
         arr.addChild(buildOneWeaponSpec(w));
      }
      return arr;
   }

   // 把 block json 编译成运行时 spec 并写盘（保存 / 打包兜底 共用）
   public static void writeAnimSpec(ModState mod, Path jsonFile, JsonValue root) {
      try {
         String contentName = root.getString("name", baseName(jsonFile));
         JsonValue texAnim = root.get("texAnim");
         JsonValue spec = new JsonValue(JsonValue.ValueType.object);
         spec.addChild("v", new JsonValue(1));
         if (texAnim != null) {
            JsonValue ba = texAnim.get(contentName);
            if (ba != null && ba.child != null) {
               spec.addChild("baseAnim", normAnim(ba));
               String[] bStain = bakeStainFor(mod, contentName, ba);
               if (!bStain[0].isEmpty()) {
                  spec.addChild("baseStain", new JsonValue(bStain[0]));
               }
               if (!bStain[1].isEmpty()) {
                  spec.addChild("baseStainFrom", new JsonValue(bStain[1]));
               }
            }
         }
         JsonValue arr = new JsonValue(JsonValue.ValueType.array);
         JsonValue layers = root.get("texLayers");
         if (layers != null) {
            for (JsonValue lv : layers) {
               String nm = lv.getString("name", "");
               if (nm.isEmpty()) {
                  continue;
               }
               JsonValue o = new JsonValue(JsonValue.ValueType.object);
               o.addChild("tex", new JsonValue(atlasName(mod, nm)));
               o.addChild("x", new JsonValue(lv.getFloat("x", 0.0F)));
               o.addChild("y", new JsonValue(lv.getFloat("y", 0.0F)));
               o.addChild("sx", new JsonValue(lv.getFloat("sx", 1.0F)));
               o.addChild("sy", new JsonValue(lv.getFloat("sy", 1.0F)));
               o.addChild("rot", new JsonValue(lv.getFloat("rot", 0.0F)));
               o.addChild("alpha", new JsonValue(lv.getFloat("alpha", 1.0F)));
               // 层级：统一层级轴的数值（底座 -1 / 主体 0 / 引擎 -top 炮管 +1；用户可填任意小数）。
               // 以前 layer 只存在于编辑器预览，运行时完全不读 ⇒ 层级在游玩中无效。
               // 现在编译进 spec，运行时按同一数值排序绘制 ⇒ 预览=游玩同源。
               // 缺省必须与 AnimWall.parseSpec / ContentPreviewUI 一致（LVL_DEFAULT=炮管之上），
               // 否则旧内容（json 里没有 layer 字段）预览与游玩会落到不同层段。
               o.addChild("layer", new JsonValue(lv.getFloat("layer", AnimWall.LVL_DEFAULT)));
               // 11/7 内建分贴图（底座/炮管/镜像）：标记、固定不旋转一并编进 spec，
               // DrawTurretBarrel 据此接管引擎原生槽位并按 layer 数值统一绘制。
               // 不写这些字段时旧内容 spec 字节完全不变。
               // 11/8 修正：mirror 的新语义是「本层自带镜像副本」开关，源层本身【不能】被翻转。
               // 以前这里无条件给源层写 mirror=true，AnimWall.parseSpec 会把亮铜右炮管也翻到左边，
               // 导致进图与预览不同源（预览源层不翻转）。只有尚未迁移的老 builtin=mirror 记录
               // （它本身就是翻转图）才保留旧语义；普通层的镜像份由下方展开的第二条 spec 层承载。
               String bi = lv.getString("builtin", "");
               boolean legacyMirrorRow = AnimWall.BUILTIN_MIRROR.equals(bi);
               // 12/2：每门武器各自一张弹药表 —— 本层武器的归属 key（与编辑器弹药行 owner 同一口径：
               // 图层名，内建层为 "名#内建"），编译进 spec 的 weapon 节点，运行时按它筛行。
               String wkey = nm + (bi.isEmpty() ? "" : "#" + bi);
               if (!bi.isEmpty()) o.addChild("builtin", new JsonValue(bi));
               if (legacyMirrorRow && lv.getBoolean("mirror", false)) o.addChild("mirror", new JsonValue(true));
               if (lv.getBoolean("fixed", false)) o.addChild("fixed", new JsonValue(true));
               // 11/8 分贴图加法混合（"add"）：发光/热浪等叠加效果。AnimWall.parseSpec 已读该键，
               // 这里编进 spec ⇒ 游玩与预览同源；空串=普通混合，不写这个键 ⇒ 旧内容 spec 字节完全不变。
               String blend = lv.getString("blend", "");
               if (!blend.isEmpty()) o.addChild("blend", new JsonValue(blend));
               // 11/7 晚：分贴图乘法着色。原版 duo 两根炮管是一暗一亮两色，镜像层靠它
               // 把「翻转后的亮铜炮管」压成原版暗铜（见 AnimWall.DEFAULT_MIRROR_TINT）。
               // 空串/白色=不着色，不写这个键 ⇒ 旧内容 spec 字节完全不变。
               String tint = lv.getString("tint", "");
               if (!tint.isEmpty()) o.addChild("tint", new JsonValue(tint));
               JsonValue an = texAnim == null ? null : texAnim.get(nm);
               if (an != null && an.child != null) {
                  o.addChild("anim", normAnim(an));
                  String[] lStain = bakeStainFor(mod, nm, an);
                  if (!lStain[0].isEmpty()) {
                     o.addChild("stain", new JsonValue(lStain[0]));
                  }
                  if (!lStain[1].isEmpty()) {
                     o.addChild("stainFrom", new JsonValue(lStain[1]));
                  }
               }
               // 11/7 多武器：该层启用了独立武器 → 编进 animSpec，运行时 TurretBarrel 会按层建武器。
               JsonValue wpn = buildLayerWeaponSpec(lv);
               if (wpn != null) {
                  if (wpn.get("ammoOwner") != null) wpn.remove("ammoOwner");
                  wpn.addChild("ammoOwner", new JsonValue(wkey));
                  o.addChild("weapon", wpn);
               }
               arr.addChild(o);
               // 11/7 深夜「分贴图应该自带镜像功能，和单位武器贴图一致」：
               // mirror=true 的层在 spec 里展开成第二条层，不新增任何编辑器 UI 行数。
               //  · mirror=true ⇒ AnimWall.parseSpec 用 region 副本做 Y 轴翻转（不污染 atlas 共享 region）；
               //  · 不写 builtin ⇒ DrawTurretBarrel / AnimWall.drawAll 按 layer 当普通层画；
               //  · 带 weapon ⇒ WeaponRuntime.parse 自动多一门独立武器（独立冷却/扣资源/射弹）。
               // 老 builtin=mirror 记录仍是「本层自己翻转」的旧语义，不展开 ⇒ 老 mod 零回归。
               if (!legacyMirrorRow && lv.getBoolean("mirror", false)) {
                  JsonValue o2 = new JsonValue(JsonValue.ValueType.object);
                  o2.addChild("tex", new JsonValue(atlasName(mod, nm)));
                  o2.addChild("x", new JsonValue(-lv.getFloat("x", 0.0F)));
                  o2.addChild("y", new JsonValue(lv.getFloat("y", 0.0F)));
                  o2.addChild("sx", new JsonValue(lv.getFloat("sx", 1.0F)));
                  o2.addChild("sy", new JsonValue(lv.getFloat("sy", 1.0F)));
                  o2.addChild("rot", new JsonValue(-lv.getFloat("rot", 0.0F)));
                  o2.addChild("alpha", new JsonValue(lv.getFloat("alpha", 1.0F)));
                  o2.addChild("layer", new JsonValue(lv.getFloat("mirrorLayer",
                     lv.getFloat("layer", AnimWall.LVL_DEFAULT))));
                  o2.addChild("mirror", new JsonValue(true));
                  if (lv.getBoolean("fixed", false)) o2.addChild("fixed", new JsonValue(true));
                  if (!blend.isEmpty()) o2.addChild("blend", new JsonValue(blend));
                  String mt = lv.getString("mirrorTint", "");
                  if (!mt.isEmpty()) o2.addChild("tint", new JsonValue(mt));
                  if (an != null && an.child != null) {
                     o2.addChild("anim", normAnim(an));
                     if (o.get("stain") != null) {
                        o2.addChild("stain", new JsonValue(o.getString("stain", "")));
                     }
                     if (o.get("stainFrom") != null) {
                        o2.addChild("stainFrom", new JsonValue(o.getString("stainFrom", "")));
                     }
                  }
                  // 镜像侧武器：优先用迁移来的 mirrorWeapon（老镜像行自己的独立设置，原值保留），
                  // 否则复制本层武器并把炮口 X 取反 ⇒ 和单位 Weapon.mirror 的配对武器同一套逻辑。
                  JsonValue mw = lv.get("mirrorWeapon");
                  JsonValue wp2 = null;
                  if (mw != null && mw.getBoolean("enabled", true)) {
                     wp2 = buildOneWeaponSpec(mw);
                  } else {
                     JsonValue own = lv.get("weapon");
                     if (own != null && own.getBoolean("enabled", false)) wp2 = mirroredWeaponSpec(own);
                  }
                  if (wp2 != null) {
                     if (wp2.get("ammoOwner") != null) wp2.remove("ammoOwner");
                     wp2.addChild("ammoOwner", new JsonValue(wkey));
                     o2.addChild("weapon", wp2);
                  }
                  arr.addChild(o2);
               }
            }
         }
         spec.addChild("layers", arr);
         // 11/7 扩：不绑定分贴图的独立武器列表 → animSpec.weapons[]（空列表不写节点，保持旧 spec 字节不变）
         JsonValue weaponList = buildWeaponListSpec(root);
         if (weaponList.child != null) spec.addChild("weapons", weaponList);
         // 11/7 再扩：每门独立子弹 → 顶层 weaponBullets[]（ContentParser 解析成真实 BulletType），
         // animSpec 的 weapon 节点只留 bulletIndex。必须在 spec.toJson() 之前收集。
         // 无独立子弹时不写该顶层键，旧内容字节完全不变。
         JsonValue bullets = collectWeaponBullets(spec);
         if (bullets.child != null) {
            setChild(root, "weaponBullets", bullets);
         } else {
            while (root.get("weaponBullets") != null) root.remove("weaponBullets");
         }
        setChild(root, "animSpec", new JsonValue(spec.toJson(OutputType.json)));

        // 路由：按原方块类型选对应动画类（保留原生功能），并保存原类型以便重复保存/打包兜底
        String origType = root.getString("animBaseType", null);
        if (origType == null || origType.isEmpty()) {
            String cur = root.getString("type", "");
            if (cur != null && cur.startsWith("newtest.Anim")) {
                origType = baseTypeFromAnimClass(cur);   // 旧版遗留：从 Anim 类名反推
            } else {
                origType = cur;
            }
            setChild(root, "animBaseType", new JsonValue(origType == null ? "" : origType));
        }
        String animClass = animClassFor(origType);
        if (animClass != null) {
            setChild(root, "type", new JsonValue(animClass));
        } else if (origType != null && !origType.isEmpty()) {
            // 该方块类型暂无对应动画类：保持原生 type（功能完整），仅提示
            arc.util.Log.warn("[writeAnimSpec] 方块类型 " + origType + " 暂不支持多贴图动画，保持原生（不渲染分层动画）");
        }

        // 旧版扁平字段（单轨/单层）已无消费者，删掉避免再被误读成"运行时接上了"
        for (String k : new String[]{"animPrefix", "animFrames", "animFrameStep", "layerRegionName", "layerEndX", "layerEndY", "layerSpeed", "layerAccel", "layerLoop", "layerFrames", "layerFrameStep", "engineOffset"}) {
            removeKey(root, k);
        }
        // 注意：不要强制 update=false —— 发电/钻探/运输/卸载等方块靠 update() 运作；
        // 动画是 draw() 驱动（Time.time），update 保持各方块原生值即可。
        Files.write(jsonFile, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
      } catch (Exception e) {
         arc.util.Log.err("[writeAnimSpec] 写入失败 " + jsonFile + " : " + e);
      }
   }

   // 删掉旧方案留下的烘焙帧图（sprites/**/*-anim-<数字>.png 与 *-anim.json），现在不参与渲染
   public static int cleanAllAnimFrames(Path projectRoot) {
      int n = 0;
      try {
         Path sprites = projectRoot.resolve("sprites");
         if (!Files.isDirectory(sprites)) {
            return 0;
         }
         final java.util.concurrent.atomic.AtomicInteger cnt = new java.util.concurrent.atomic.AtomicInteger();
         java.util.List<Path> hit = new ArrayList<>();
         try (java.util.stream.Stream<Path> st = Files.walk(sprites)) {
            st.filter(Files::isRegularFile).filter(p -> {
               String f = p.getFileName().toString();
               return f.matches(".*-anim-\\d+\\.png") || f.matches(".*-anim\\.json");
            }).forEach(hit::add);
         }
         for (Path p : hit) {
            try {
               Files.deleteIfExists(p);
               cnt.incrementAndGet();
            } catch (Exception ignored) {
               // 占用中跳过
            }
         }
         n = cnt.get();
      } catch (Exception e) {
         arc.util.Log.err("[cleanAllAnimFrames] " + e);
      }
      return n;
   }

   // 删掉旧方案的 JS 运行时（模板在 Rhino 下语法错误，会把 main.js 的 require 链整条打断）
   public static int cleanAllAnimScripts(Path projectRoot) {
      int n = 0;
      try {
         Path scripts = projectRoot.resolve("scripts");
         if (!Files.isDirectory(scripts)) {
            return 0;
         }
         java.util.List<Path> hit = new ArrayList<>();
         try (java.util.stream.Stream<Path> st = Files.list(scripts)) {
            st.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().matches("texanim_.*\\.js")).forEach(hit::add);
         }
         for (Path p : hit) {
            try {
               if (Files.deleteIfExists(p)) {
                  n++;
               }
            } catch (Exception ignored) {
               // 占用中跳过
            }
         }
         Path main = scripts.resolve("main.js");
         if (Files.isRegularFile(main)) {
            String txt = new String(Files.readAllBytes(main), StandardCharsets.UTF_8);
            String nl = txt.contains("\r\n") ? "\r\n" : "\n";
            StringBuilder sb = new StringBuilder();
            boolean changed = false;
            for (String line : txt.split("\n")) {
               String s = line.replace("\r", "").trim();
               if (s.startsWith("require(") && s.contains("texanim_") && (s.endsWith(");") || s.endsWith(")"))) {
                  changed = true;
                  continue;
               }
               sb.append(line.replace("\r", "")).append(nl);
            }
            if (changed) {
               Files.write(main, sb.toString().getBytes(StandardCharsets.UTF_8));
            }
         }
      } catch (Exception e) {
         arc.util.Log.err("[cleanAllAnimScripts] " + e);
      }
      return n;
   }

   // 打包兜底：遍历 content/**/*.json，把 AnimWall 的 animSpec 按最新 texLayers+texAnim 重写，
   // 避免"改了动画忘记点保存 → json 与运行时脱节"复发
   public static int refreshAllAnimSpecs(ModState mod, Path projectRoot) {
      int n = 0;
      try {
         Path content = projectRoot.resolve("content");
         if (!Files.isDirectory(content)) {
            return 0;
         }
         java.util.List<Path> jsons = new ArrayList<>();
         try (java.util.stream.Stream<Path> st = Files.walk(content)) {
            st.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(".json")).forEach(jsons::add);
         }
         for (Path p : jsons) {
            try {
               JsonValue root = new JsonReader().parse(new String(Files.readAllBytes(p), StandardCharsets.UTF_8));
               if (root == null) {
                  continue;
               }
               // 已转为动画类的（type 以 newtest.Anim 开头）或记录过原类型的，重新编译 spec 兜底
               // 固定贴图（无 texAnim）不走这里：改由 ContentPreviewUI 在保存/打包时把层烘焙进主体贴图（参考武器编辑器）
               JsonValue ab = root.get("animBaseType");
               String ty = root.getString("type", "");
               if (ab == null && !ty.startsWith("newtest.Anim")) {
                  continue;
               }
               writeAnimSpec(mod, p, root);
               n++;
            } catch (Exception ignored) {
               // 单个文件失败不影响打包
            }
         }
      } catch (Exception e) {
         arc.util.Log.err("[refreshAllAnimSpecs] " + e);
      }
      return n;
   }

   private static String buildTexAnimJs(String contentName, String texName, int fc, JsonValue cfg) {
      StringBuilder sb = new StringBuilder();
      sb.append("// 贴图动画运行时（Mod 制作助手生成，可编辑）\n");
      sb.append("// 内容: ").append(contentName).append("  主体贴图: ").append(contentName).append("  帧数: ").append(fc).append("\n");
      sb.append("// 帧序列: sprites/").append(contentName).append("-anim-<0..").append(fc - 1).append(">.png（烘焙产物=主体+所有层合成）\n");
      sb.append("const blockName = \"").append(contentName).append("\";\n");
      sb.append("const frames = ").append(fc).append(";\n");
      sb.append("const frameStep = ").append(cfg.getInt("frameStep", 6)).append("; // 帧间隔（逻辑tick/帧，1/60秒）\n");
      sb.append("let block = null, origRegion = null, cur = 0, acc = 0, started = false;\n");
      // 主菜单：保存原始 region
      sb.append("Events.run(ClientLoadEvent, () -> {\n");
      sb.append("  block = Vars.content.block(blockName);\n");
      sb.append("  if (!block) return;\n");
      sb.append("  origRegion = block.region;\n");
      sb.append("});\n");
      // 改 region 后刷新缓存（Wall 是 drawCached=true，不 recache 不更新）
      sb.append("function refreshRegion() {\n");
      sb.append("  Vars.world.build().each(b => { if (b.block == block) b.recache(); });\n");
      sb.append("}\n");
      // 进地图：重置帧并开始播放
      sb.append("Events.run(WorldLoadEvent, () -> {\n");
      sb.append("  if (!block) return;\n");
      sb.append("  cur = 0; acc = 0; started = true;\n");
      sb.append("  const r = Core.atlas.find(blockName + \"-anim-0\");\n");
      sb.append("  if (r.found()) block.region = r;\n");
      sb.append("  refreshRegion();\n");
      sb.append("});\n");
      // 退出地图：恢复原始 region
      sb.append("Events.run(GameOverEvent, () -> {\n");
      sb.append("  if (block && origRegion) { block.region = origRegion; refreshRegion(); }\n");
      sb.append("  started = false;\n");
      sb.append("});\n");
      // 每帧切图：只在地图里（state.isPlaying）才推进
      sb.append("Events.run(Trigger.update, () -> {\n");
      sb.append("  if (!block || !started || !Vars.state.isPlaying()) return;\n");
      sb.append("  if (++acc < frameStep) return;\n");
      sb.append("  acc = 0;\n");
      sb.append("  cur = (cur + 1) % frames;\n");
      sb.append("  const r = Core.atlas.find(blockName + \"-anim-\" + cur);\n");
      sb.append("  if (r.found()) { block.region = r; refreshRegion(); }\n");
      sb.append("});\n");
      return sb.toString();
   }

   private static float kfVal(JsonValue kfs, int f, String key, float def) {
      JsonValue before = null, after = null;
      for (JsonValue k : kfs) {
         int kf = k.getInt("f", -1);
         if (kf < 0) {
            continue;
         }
         if (kf <= f && (before == null || kf > before.getInt("f", -1))) {
            before = k;
         }
         if (kf >= f && (after == null || kf < after.getInt("f", -1))) {
            after = k;
         }
      }
      if (before == null && after == null) {
         return def;
      }
      if (before == null) {
         return after.getFloat(key, def);
      }
      if (after == null) {
         return before.getFloat(key, def);
      }
      if (before == after) {
         return before.getFloat(key, def);
      }
      int f0 = before.getInt("f", 0), f1 = after.getInt("f", 0);
      float v0 = before.getFloat(key, def), v1 = after.getFloat(key, def);
      if (f1 == f0) {
         return v1;
      }
      return v0 + (v1 - v0) * (f - f0) / (f1 - f0);
   }

   // 便捷关键帧求值：速度逐帧线性 + 加速度（0.5*a*f²），到终点后按循环（正反=往复，重置=瞬移）
   private static float easeVal(float start, float end, float speed, float accel, int f, String loop) {
      float total = end - start;
      if (total == 0.0F) {
         return start;
      }
      float t = speed * f + 0.5F * accel * f * f;
      float p = t / total;
      if (loop.equals("pingpong")) {
         p = 1.0F - Math.abs((p % 2.0F) - 1.0F);
      } else if (loop.equals("hold")) {
         // 末帧保持：到终点后 clamp 在末帧，不重置、不反向
         if (p > 1.0F) {
            p = 1.0F;
         } else if (p < 0.0F) {
            p = 0.0F;
         }
      } else {
         p = p % 1.0F;
         if (p < 0.0F) {
            p += 1.0F;
         }
      }
      return start + total * p;
   }

   private static String trackName(String tp) {
      if (tp.equals("move")) {
         return "移动";
      } else if (tp.equals("scale")) {
         return "缩放";
      } else if (tp.equals("rotate")) {
         return "旋转";
      } else if (tp.equals("color")) {
         return "变色";
      }
      return tp;
   }

   private static float defaultSpeed(String tp) {
      if (tp.equals("move")) {
         return 2.0F;
      } else if (tp.equals("rotate")) {
         return 45.0F;
      }
      return 1.0F;
   }

   private static void updateLoopBtn(Button b, String v) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(v.equals("pingpong") ? "正反循环" : "重置循环").fontScale(0.8F);
      b.add(tt);
   }

   private static void updateEnBtn(Button b, boolean v) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(v ? "启用" : "停用").fontScale(0.8F);
      b.add(tt);
   }

   // 便捷关键帧目的字段（按类型：移动=方向+距离；缩放=方向(放大/缩小)+倍率；旋转=方向(顺/逆)+角度；变色=目的R/G/B/A+点染）
   // 11/1：编辑 方向/变化量 → 同步落盘 目的值（endX/endY/endSx/endSy/endRot）并反算速度 —— 两种编辑方式联动
   // 返回 变化量输入框 引用（move=距离、scale=倍率、rotate=角度；color=null），供 速度/加速度/帧段 编辑后同步显示
   private static TextField[] addTrackEndFields(Table row, JsonValue tr, String tp, TextField[] spFld, Runnable refreshCanvas) {
      boolean speedMode = "speed".equals(tr.getString("editMode", "end")); // 11/1 v2：速度模式→目标X/Y 由角度+速度算出锁定；目标值模式→角度由目标位置算出锁定
      if (tp.equals("move")) {
         // 11/1 v2：删 方向按钮/距离框 → 目标X/目标Y 行内直编 + 朝向角度（速度模式专属编辑；目标值模式锁定，由目标位置算出）
         final TextField[][] all = {null};
         TextField[] ex = addFloatFieldR(row, tr, "目标X", "endX", 0.0F, () -> {
            applyEndToSpeed(tr); // 编辑目标位置 → 反算 方向角度+变化量+速度（用户：改目标位置未改速度 → 优先改速度）
            if (spFld != null) {
               spFld[0].setText(fmtNum(tr.getFloat("speed", defaultSpeed(tp))));
            }
            if (all[0] != null) {
               all[0][2].setText(fmtNum(trackAngle(tr)));
            }
         });
         TextField[] ey = addFloatFieldR(row, tr, "目标Y", "endY", 0.0F, () -> {
            applyEndToSpeed(tr);
            if (spFld != null) {
               spFld[0].setText(fmtNum(tr.getFloat("speed", defaultSpeed(tp))));
            }
            if (all[0] != null) {
               all[0][2].setText(fmtNum(trackAngle(tr)));
            }
         });
         row.add("角度").left().padRight(4.0F);
         final TextField[] angFld = {new TextField(fmtNum(trackAngle(tr)))};
         angFld[0].setMaxLength(8);
         angFld[0].changed(() -> {
            try {
               setChild(tr, "dirAng", new JsonValue(Float.parseFloat(angFld[0].getText())));
               applySpeedToEnd(tr); // 角度变 → 目标位置重算（速度保持）
               if (all[0] != null) {
                  all[0][0].setText(fmtNum(tr.getFloat("endX", 0.0F)));
                  all[0][1].setText(fmtNum(tr.getFloat("endY", 0.0F)));
               }
            } catch (Exception e) {
            }
         });
         if (speedMode) {
            ex[0].setDisabled(true); // 速度模式：目标X/Y 锁定（由角度+速度算出）
            ey[0].setDisabled(true);
         } else {
            angFld[0].setDisabled(true); // 目标值模式：朝向角度锁定（由目标位置算出）
         }
         row.add(angFld[0]).width(64.0F).height(30.0F).padRight(4.0F);
         numOverflow(angFld[0], 64.0F);
         all[0] = new TextField[]{ex[0], ey[0], angFld[0]};
         return all[0];
      } else if (tp.equals("scale")) {
         // 方向按钮（放大/缩小 轮换）+ 倍率变化量
         final String[] dir = {tr.getString("dir", "in")};
         final Button[] dirBtn = {new Button()};
         updateScaleDirBtn(dirBtn[0], dir[0]);
         dirBtn[0].clicked(() -> {
            dir[0] = dir[0].equals("in") ? "out" : "in";
            setChild(tr, "dir", new JsonValue(dir[0]));
            updateScaleDirBtn(dirBtn[0], dir[0]);
            setEndFromAmount(tr); // 方向变 → 目的缩放重算
         });
         if (speedMode) {
            dirBtn[0].setDisabled(true);
         }
         row.add(dirBtn[0]).left().padRight(4.0F);
         TextField[] f = addFloatFieldR(row, tr, "倍率", "amount", 2.0F, () -> applyAmountToEnd(tr));
         if (speedMode) {
            f[0].setDisabled(true);
         }
         return f;
      } else if (tp.equals("rotate")) {
         TextField[] r = addFloatFieldR(row, tr, "角度", "amount", 90.0F, () -> applyAmountToEnd(tr));
         if (speedMode) {
            r[0].setDisabled(true);
         }
         final String[] dir = {tr.getString("dir", "cw")};
         final Button[] dirBtn = {new Button()};
         updateDirBtn(dirBtn[0], dir[0]);
         dirBtn[0].clicked(() -> {
            dir[0] = dir[0].equals("cw") ? "ccw" : "cw";
            setChild(tr, "dir", new JsonValue(dir[0]));
            updateDirBtn(dirBtn[0], dir[0]);
            setEndFromAmount(tr); // 方向变 → 目的角重算
         });
         if (speedMode) {
            dirBtn[0].setDisabled(true);
         }
         row.add(dirBtn[0]).left().padRight(8.0F);
         return r;
      } else if (tp.equals("color")) {
         addFloatField(row, tr, "目标R", "endR", 1.0F);
         addFloatField(row, tr, "目标G", "endG", 1.0F);
         addFloatField(row, tr, "目标B", "endB", 1.0F);
         addFloatField(row, tr, "目标A", "endA", 1.0F);
         final boolean[] stain = {tr.getBoolean("stain", false)};
         final Button[] stainBtn = {new Button()};
         updateStainBtn(stainBtn[0], stain[0]);
         stainBtn[0].clicked(() -> {
            stain[0] = !stain[0];
            setChild(tr, "stain", new JsonValue(stain[0]));
            updateStainBtn(stainBtn[0], stain[0]);
            if (refreshCanvas != null) refreshCanvas.run();
         });
         row.add(stainBtn[0]).left().padRight(8.0F);
      }
      return null; // color 无变化量框
   }

   // 变化量输入框版（返回 TextField 引用，供联动同步显示）
   private static TextField[] addFloatFieldR(Table row, JsonValue tr, String label, String key, float def, Runnable onSet) {
      row.add(label).left().padRight(4.0F);
      final TextField[] f = {new TextField(fmtNum(tr.getFloat(key, def)))};
      f[0].setMaxLength(8);
      f[0].changed(() -> {
         try {
            setChild(tr, key, new JsonValue(Float.parseFloat(f[0].getText())));
            if (onSet != null) {
               onSet.run();
            }
         } catch (Exception e) {
         }
      });
      row.add(f[0]).width(64.0F).height(32.0F).padRight(8.0F);
      numOverflow(f[0], 64.0F); // 11/1 v2：溢出黄提示+聚焦全显
      return f;
   }

   // 11/1 显示修复：浮点去尾零显示（2.0→2、1.50→1.5），数值框显示不全根治之一
   // 11/1 v4：round 到 3 位小数——applyEndToSpeed 等 float 运算会产生 64.80006 这种长尾，用户没输入过这种数，显示必须截断
   private static String fmtNum(float v) {
      if (Float.isNaN(v) || Float.isInfinite(v)) {
         return String.valueOf(v);
      }
      if (v == 0.0F) {
         return "0";
      }
      String s = String.format(java.util.Locale.US, "%.3f", v);
      while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) {
         s = s.substring(0, s.length() - 1);
      }
      return s;
   }

   // 11/1 v2 显示修复：数值框溢出管理——文本像素宽超过框宽 → 未聚焦时文本变黄（提示还有更多数字被截断）；
   // 点击聚焦 → 光标到末尾 + toFront 置顶（文本完整绘制、可覆盖其它文字=显示全部）；
   // 聚焦展开时若左右相邻也是"黄色截断"框 → 文本变绿（区分重叠）；失焦/移出恢复原状
   private static void numOverflow(TextField f, float boxW) {
      final TextField.TextFieldStyle base = f.getStyle();
      final TextField.TextFieldStyle ys = new TextField.TextFieldStyle(base);
      final TextField.TextFieldStyle gs = new TextField.TextFieldStyle(base);
      final arc.graphics.Color origFocus = base.focusedFontColor != null ? new arc.graphics.Color(base.focusedFontColor) : null; // 11/1 修复：默认皮肤 focusedFontColor 可能为 null，new Color(null) 会 NPE（点「动画」无反应的根因）
      ys.fontColor = new arc.graphics.Color(0.95F, 0.82F, 0.2F, 1.0F); // 黄：截断提示
      ys.focusedFontColor = ys.fontColor; // 11/1 v3：聚焦时也画黄色（用户：选中后保持黄色并完整显示）；arc TextField 聚焦文本色用 focusedFontColor，默认皮肤值是白色，不改则选中后变黄失败
      gs.focusedFontColor = new arc.graphics.Color(0.35F, 0.9F, 0.45F, 1.0F); // 绿：聚焦展开与相邻截断框重叠
      final boolean[] focused = {false};
      // 11/1 v5：改 cell.width() 而不是 f.setWidth()——setWidth 会触发 sizeChanged→invalidate→Table.layout()
      // 按 cell 固定宽打回，造成 64↔137 每帧抖动；cell.width() 改布局参数，layout 自动尊重，不打回
      final arc.scene.ui.layout.Cell<TextField> cell = (f.parent instanceof arc.scene.ui.layout.Table)
         ? ((arc.scene.ui.layout.Table) f.parent).getCell(f) : null;
      Runnable apply = () -> {
         // arc Font 无 getWidth：用 GlyphLayout 实测文本像素宽（arc API 已 javap 证实）
         // 11/1 v4：阈值从 boxW-8 收紧到 boxW-18——实际文本可见宽 = boxW - background左右padding（各约9px），
         // boxW-8 太松导致文本刚好挤掉小数点时不变黄（颜色失效）
         float w = new arc.graphics.g2d.GlyphLayout(base.font, f.getText()).width;
         boolean overf = w > boxW - 18.0F;
         if (!overf) {
            f.setStyle(base);
         } else if (!focused[0]) {
            f.setStyle(ys);
         } else {
            f.setStyle(nearYellowOverflow(f, ys) ? gs : ys); // 11/1 v3：聚焦=黄；与相邻黄色截断框遮挡重合=绿
         }
      };
      f.addListener(new arc.scene.event.InputListener() {
         public boolean touchDown(arc.scene.event.InputEvent e, float x, float y, int pointer, arc.input.KeyCode b) {
            // 11/1 v4：不在 touchDown 里改尺寸/兄弟顺序——事件分发中改会和 TextField 自身光标/焦点逻辑打架
            return false; // 不吞事件：TextField 内部光标/聚焦逻辑照常
         }
      });
      // 11/1 修复：hover exit 不可靠（点其它框/空白失焦时不触发 → 黄色只持续一次）→ 每帧用 hasKeyboard 同步聚焦状态，失焦即恢复黄/绿并归位
      f.update(() -> {
         boolean foc = f.hasKeyboard();
         if (foc != focused[0]) {
            focused[0] = foc;
            if (foc) {
               f.toFront();
               if (cell != null) {
                  float tw = new arc.graphics.g2d.GlyphLayout(base.font, f.getText()).width;
                  float need = tw + 30.0F;
                  if (need > boxW) {
                     cell.width(need);
                  }
               }
            } else {
               f.toBack();
               if (cell != null) {
                  cell.width(boxW); // 失焦恢复原框宽（黄色截断态）
               }
            }
            apply.run();
         }
      });
      // 输入时文本变化：聚焦中则把 cell 宽度更新到新文本宽（cell.width 触发 invalidate→layout，稳定不抖）
      f.changed(() -> {
         if (f.hasKeyboard() && cell != null) {
            float tw = new arc.graphics.g2d.GlyphLayout(base.font, f.getText()).width;
            float need = tw + 30.0F;
            if (need > boxW) {
               cell.width(need);
            }
         }
         apply.run();
      });
      apply.run();
   }

   // 11/1 v2：聚焦展开时检测左右相邻的"黄色截断"数值框（同父容器、水平相邻、同为截断态）
   private static boolean nearYellowOverflow(TextField f, TextField.TextFieldStyle ys) {
      if (!(f.parent instanceof arc.scene.ui.layout.WidgetGroup)) {
         return false;
      }
      for (arc.scene.Element c : f.parent.getChildren()) {
         if (c == f || !(c instanceof TextField)) {
            continue;
         }
         TextField o = (TextField) c;
         if (!o.getStyle().fontColor.equals(ys.fontColor)) {
            continue; // 相邻框未处于黄色截断态
         }
         float gap = Math.abs((f.x + f.getWidth()) - c.x);
         float gap2 = Math.abs((c.x + c.getWidth()) - f.x);
         if (gap < 10.0F || gap2 < 10.0F) {
            return true;
         }
      }
      return false;
   }

   private static void addFloatField(Table row, JsonValue tr, String label, String key, float def) {
      addFloatField(row, tr, label, key, def, null);
   }

   private static void addFloatField(Table row, JsonValue tr, String label, String key, float def, Runnable onSet) {
      row.add(label).left().padRight(4.0F);
      final TextField[] f = {new TextField(fmtNum(tr.getFloat(key, def)))};
      f[0].setMaxLength(8);
      f[0].changed(() -> {
         try {
            setChild(tr, key, new JsonValue(Float.parseFloat(f[0].getText())));
            if (onSet != null) {
               onSet.run();
            }
         } catch (Exception e) {
         }
      });
      row.add(f[0]).width(64.0F).height(32.0F).padRight(8.0F);
      numOverflow(f[0], 64.0F); // 11/1 v2：溢出黄提示+聚焦全显
   }

   private static void updateDirBtn(Button b, String dir) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(dir.equals("cw") ? "顺时针" : "逆时针").fontScale(0.8F);
      b.add(tt);
   }

   private static void updateStainBtn(Button b, boolean v) {
      b.clearChildren();
      Table tt = new Table();
      tt.add(v ? "点染变色" : "整体变色").fontScale(0.8F);
      b.add(tt);
   }

   private static void showTexAnimHelp() {
      BaseDialog d = new BaseDialog("单贴图动画 帮助");
      d.setFillParent(true);
      Table t = new Table();
      t.defaults().pad(6.0F);
      t.top().left();
      // 11/1 修复：说明文字长于一屏时，放在 cont 里的"知道了"按钮会被挤到屏幕外 → 看起来"没有退出键"。
      // 改为：文字进滚动区（定高），关闭按钮固定在底部，无论内容多长都可见。
      ScrollPane sp = new ScrollPane(t);
      sp.setScrollingDisabled(true, false);
      sp.setStyle(new ScrollPane.ScrollPaneStyle());
      sp.setOverscroll(false, false);
      float sh = Math.max(240.0F, Core.graphics.getHeight() * 0.70F);
      d.cont.add(sp).width(820.0F).height(sh).pad(6.0F);
      d.cont.row();
      B.button(d.cont, "关闭", "Close", () -> d.hide(), 120.0F, 40.0F).pad(8.0F);
      t.add("[#ffd580]单贴图动画：[/]编辑对象=当前贴图（主体）与其子部件（部件=贴图，各自独立设置随时间变化，动画单级不再嵌套）；[#ffd580]+ 部件[/] 新建贴图于原点（复制主体贴图为 <贴图>-partN.png，画布/行中可选中、拖动改位置、滚轮缩放、旋转 +15°；主界面合成层是上级内容级图层，与本界面子部件是不同集合）。").left().wrap().width(760.0F);
      t.row();
      t.add("• 动作（便捷关键帧）动态列表：初始只有\"移动\"；\"+动作\"添加 缩放/旋转/变色，\"−\"删除。每分支：启用/选中（未选中↔已选中）/速度/加速度/起始帧/目标帧/方向+变化量/目标值，段内从当前值渐变到目标值后按循环方式播放；[#ffd580]两种编辑模式[/]（动作行首\"模式:目标值/模式:速度\"按钮可切换，默认\"目标值+按钮辅助\"为主方式）：①目标值模式 → 直接编辑 方向/变化量/目标值（目标X/目标Y），输入时即自动反算 速度或加速度（速度=变化量÷段长−0.5×加速度×段长，编辑一方另一跟随，无需等待/刷新；若改了目标帧/目标位置而未改速度 → 优先反算速度）；②速度模式 → 编辑 速度或加速度 后按 变化量=速度×段长+0.5×加速度×段长² 自动算出目标值（段长=目标帧−起始帧），目标X/目标Y 不可手改（锁定置灰），方向=角度编辑（0-360°：行内\"角度\"输入框或便捷角度环/指向箭头）；[#ffd580]注意[/]：反算基于帧段与速度/加速度的浮点换算，极端帧段下目标值/速度可能微小不精确，属估算；[#ffd580]起始帧[/] 该动作真正开始播放的帧（默认 0）；[#ffd580]目标帧[/] 到达目标值的帧——同维度动作按 (起始帧, 目标帧) 首尾串联（前动作目标值=后动作起点，如 移动①0→5@[0..2]，移动②5→-3@[3..5]）；[#ffd580]方向+变化量[/] 移动=目标X/目标Y（任意角用角度框）、缩放=放大/缩小+倍率、旋转=顺/逆+角度、变色=目标颜色/透明。").left().wrap().width(760.0F);
      t.row();
      t.add("• 快捷编辑（武器贴图式）：每动作行有 移动/缩放/旋转/变色 按钮，打开目标参数弹窗；变色含 [透明] 选项（勾选=目标 A=0，变透明）。").left().wrap().width(760.0F);
      t.row();
      t.add("• 便捷按钮（选中动作后默认显示，可取消勾选 \"便捷按钮\" 隐藏；编辑动作任一数值会自动选中该动作，防止混淆）：[#ffd580]角度环+指向箭头=速度模式专属[/]（目标值模式隐藏），移动=圆环拖拽设任意角度（0°=右、90°=下、180°=左、270°=上）+指向箭头显示方向+角度/目标坐标标签；四向快捷箭头 ▲▼◀▶ 两模式都显示（目标值模式=快捷编辑目标位置，速度模式=快捷设角度 0/90/180/270）；旋转=圆环拖拽（上弧=顺时针量、下弧=逆时针量）；缩放=放大+/缩小− 按钮；变色=[#ffd580]原色/红/绿/蓝/透明 一键预设[/]（另可开\"变色\"弹窗精调 目标R/G/B/A）。").left().wrap().width(760.0F);
      t.row();
      t.add("• 数值框溢出着色：空位显示不下时（超长小数/多位数字），多余部分被截断且该数字变[#ffd580]黄色[/]提示（如 1.234567 只显示前几位+黄）；点击选中该框 → 立即显示全部数字（可覆盖其它文字），若旁边也有黄色截断框则变[#ffd580]绿色[/]区分；取消选中/移出 → 恢复原样。").left().wrap().width(760.0F);
      t.row();
      t.add("• 画布编辑：主体与子部件都可 点击选中（橙色高亮）/拖动改位置/滚轮缩放/旋转 +15°；主体位置缩放旋转存 <贴图>.main，子部件存 parts。").left().wrap().width(760.0F);
      t.row();
      t.add("• 循环（每个动作分支自带，非统筹）：正反循环（正向播完再反向播）；重置循环（播完瞬移回起点）；末帧保持（hold，播到末帧保持）；末帧复原（hold-reverse，正向到末帧保持，停火时从当前帧反向播回帧0，炮塔/武器后坐类）。").left().wrap().width(760.0F);
      t.row();
      t.add("• 播放条件（每个动作分支自带，非统筹）：默认无条件；防御墙/工厂/储物箱/单位/炮塔 或 事件触发（按键/点击/速度超阈值）。").left().wrap().width(760.0F);
      t.row();
      t.add("• 关键帧（精确编辑）：帧表里直接填每帧的 移动/缩放/旋转/颜色，关键帧之间线性插值；精确关键帧优先于便捷参数。").left().wrap().width(760.0F);
      t.row();
      t.add("• 几何绘制：贴图行「编辑」进入画图界面，新增 圆形/矩形/三角形 工具（拖拽画框生成，颜色=画笔颜色），「透明颜色」可擦出形状区域。").left().wrap().width(760.0F);
      t.row();
      t.add("• 保存 = 写运行时 spec：把 移动/缩放/旋转/变色 编译进方块 json 的 animSpec，游戏内由对应 newtest.AnimX（按方块原类型路由，如发电机→AnimPowerGenerator、墙→AnimWall）每帧用同一套公式实时绘制（不再烘焙帧序列；层飞出画布也不会被裁剪）。").left().wrap().width(760.0F);
      t.row();
      t.add("• 变色：目标 R/G/B/A（A<1 即透明，A=0 完全透明；0~1 区间，1=原色）；画布与游戏同源：未开点染=整张乘目标色；点染=只染「以点染圆心为心、到最远像素为半径的圆」与贴图的交集（圆心最强、向外渐隐，圆外不变色），圆心缺省=贴图中心。").left().wrap().width(760.0F);
      t.row();
      t.add("• 帧：时间采样点，帧数编辑常驻在播放控制列（2~120），帧数越多动画越流畅，同时文件越大。[#ffd580]帧间隔[/]：每帧持续的 逻辑tick 数（Mindustry 逻辑更新 60 tick/秒），默认 6 ≈ 原版动画节奏（约10帧/秒）；调为 1 = 每秒60帧（最快），调大则变慢——预览与游戏内运行时同源（帧间隔/60 秒/帧），改后播放即生效。").left().wrap().width(760.0F);
      t.row();
      d.show();
   }
}
