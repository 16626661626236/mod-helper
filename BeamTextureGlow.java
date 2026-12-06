package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureAtlas;
import arc.math.Mathf;

/**
 * 12/5(15) 持续光束的「一条带」绘制（修 12/5(10) 版两端的接缝线）。
 *
 * 【旧版为什么两端各有一道线】
 * 一条带是三块四边形拼的：起点圆头（circle-end）、柱体（circle-mid）、末端尖三角（circle-end）。
 * 三块在接缝那一列坐下来有两处对不上：
 *   ① u/v 取的是各自贴图区域的**边界**（arc 里 u/v = 区域边界 ÷ 图集尺寸），双线性采样正好落在
 *      两个纹素中间，会混进图集里**相邻贴图**的像素，三块混的邻居还不是同一个；
 *   ② 圆头/三角块的 v 方向与柱体**互为镜像**（+法线侧一个取 v2、一个取 v），剖面又是上下对称的，
 *      单看没差别，但叠上 ① 的半纹素错位后，接缝两侧的剖面就错开了 —— 而且上下半区错的方向相反。
 * 结果就是横贯光束的一道竖线，越靠上/下沿（剖面斜率越陡处）越明显，两端各一条。
 * 实测（同一门弹药、同一张图集）：柱体剖面 vs 端帽根部剖面 最大差 5.2%；按下面改完是 0.0%。
 * 另外圆头的轴向长度以前写死 = halfWidth，端帽形状与面板预览不是同一套数。
 *
 * 【现在怎么画】
 * 三块几何不变（圆头 / 柱体 / 尖三角都是平滑形状，没有多边形折线），改三点：
 *   ① 三块**只用一个贴图区域** circle-end：它的平边那一列就是整条光束的横截面剖面（与
 *      circle-mid 的剖面逐个纹素相同），柱体直接拿这一列去铺 ⇒ 三块在接缝处采到的是同一张图、
 *      同一个 u、**同一段 v（同一个方向）**，像素值必然连续，接缝线从根上没了。
 *   ② 所有 u/v 从区域边界往内缩半个纹素，采样落在纹素中心，不再混到相邻贴图。
 *   ③ 圆头长度、尖三角长度由调用方给（面板的 backLength / frontLength 口径），不再跟 halfWidth 走。
 *
 * 12/5(16) 尖三角的两条斜边也要像柱体、圆头那样有柔光过渡：以前「底边两角 + 顶点收成一点、顶点取 (uRim, vMid)」，
 * 斜边上 u 从平边一路走到圆周、alpha 始终偏高，两侧看着就是硬边 + 中间一块实心三角；顶点两点重合还会让
 * 两块三角形重叠、白白多画一遍。现在拆成两个半三角，各自把斜边那条边钉在 vA/vB（贴图 alpha 0）、
 * 中轴钉在 vMid，顶点取同一侧边值 ⇒ 两条斜边从边缘平滑升到中轴，尖端收到 0；四顶点用「第 1、2 位重复顶点」
 * 排出，第一块三角形零面积、只有第二块出像素。
 *
 * 一条光束只画**一条**带（不另叠本体/亮芯），整条带**只有一个颜色**（colors[0]）⇒ 顶点里没有任何渐变，
 * 叠加多少遍也不会出现「加法叠白 / RGB 累积」那种偏色，纯色光束就是纯色。参数由调用方给
 * （见 GradientLaserBulletType.drawTargetBand），取的是面板预览最外沿那圈渗光的口径
 * （半宽 = 本体 + 渗距、端帽 = backLength + 渗距、尖端 = frontLength + 渗距），
 * 这样柱体、端帽、尖端三段的长度比与预览一致，顶角不会被压扁。
 *
 * 12/5(20) 带渐变时走 {@link #drawRamp}：还是这**一条带**、这三块几何，只把顶点色按横截面分片换掉。
 */
public final class BeamTextureGlow {

   /** drawRamp 的采样步长：每个采样点 6 个 float（r,g,b,相对 alpha,尖端渐变占比,圆头渐变占比）。 */
   public static final int RAMP_STRIDE = 6;

   /** 一块四边形（4 顶点 × 6 float）的暂存：Draw.vert 会立刻拷进批次，画完即可复用。 */
   private static final float[] vbuf = new float[24];

   private BeamTextureGlow() {
   }

   /**
    * 画一条光束带：从 (x, y) 到 (x2, y2) 是柱体，起点再往后 backLen 是圆头，末端再往前 tipLen 是尖三角。
    *
    * @param x,y       柱体起点（光束原点，弹丸位置）
    * @param x2,y2     柱体末端（= 原点 + 朝向 × 直段长度，不含尖端）
    * @param backLen   起点圆头沿轴向的长度（世界单位；≤0 则平头）
    * @param tipLen    末端尖三角沿轴向的长度（世界单位；≤0 则平头）
    * @param halfWidth 带的最大半宽（世界单位）= 柱体半径
    * @param tint      颜色（整条带唯一的一个颜色）
    * @param alpha     浓度（贴图 alpha 会再乘一次）
    */
   public static void draw(float x, float y, float x2, float y2, float backLen, float tipLen, float halfWidth,
      Color tint, float alpha) {
      if (halfWidth <= 0.001F || alpha <= 0.001F) {
         return;
      }
      TextureAtlas.AtlasRegion end = Core.atlas.find("circle-end");
      if (end == null || end.texture == null) {
         return;
      }

      Draw.color(tint, alpha);
      float color = Draw.getColorPacked();
      float rot = Mathf.angleExact(x2 - x, y2 - y);
      float ax = Mathf.cosDeg(rot);
      float ay = Mathf.sinDeg(rot);
      float nx = -ay;
      float ny = ax;

      // 半纹素内缩：采样落在纹素中心，不混图集邻图（接缝那道线的根因）。
      float uFlat = Math.min(end.u, end.u2) + 0.5F / Math.max(1, end.texture.width);   // 平边 = 剖面列
      float uRim = Math.max(end.u, end.u2) - 0.5F / Math.max(1, end.texture.width);    // 圆边 = alpha 收 0
      float vA = Math.min(end.v, end.v2) + 0.5F / Math.max(1, end.texture.height);
      float vB = Math.max(end.v, end.v2) - 0.5F / Math.max(1, end.texture.height);
      float vMid = (vA + vB) * 0.5F;

      float lx1 = x - nx * halfWidth;                              // 柱体起点两个角
      float ly1 = y - ny * halfWidth;
      float lx2 = x + nx * halfWidth;
      float ly2 = y + ny * halfWidth;
      float lx3 = x2 - nx * halfWidth;                             // 柱体末端两个角
      float ly3 = y2 - ny * halfWidth;
      float lx4 = x2 + nx * halfWidth;
      float ly4 = y2 + ny * halfWidth;

      // ① 起点圆头：根部（接柱体那一列）走平边 u、剖面与柱体同一段 v；矩形补片 + 半圆贴图 ⇒ 圆头，
      //    远端那一列落在贴图圆周上（alpha 收到 0），与引擎 LightRenderer 的端帽画法一致。
      if (backLen > 0.01F) {
         float ox = ax * backLen;
         float oy = ay * backLen;
         set(0, lx2, ly2, color, uFlat, vB);
         set(1, lx1, ly1, color, uFlat, vA);
         set(2, lx1 - ox, ly1 - oy, color, uRim, vA);
         set(3, lx2 - ox, ly2 - oy, color, uRim, vB);
         Draw.vert(end.texture, vbuf, 0, 24);
      }

      // ② 柱体：铺平边这一列剖面，沿轴向 u 不变 ⇒ 整段深浅完全一致
      set(0, lx1, ly1, color, uFlat, vA);
      set(1, lx2, ly2, color, uFlat, vB);
      set(2, lx4, ly4, color, uFlat, vB);
      set(3, lx3, ly3, color, uFlat, vA);
      Draw.vert(end.texture, vbuf, 0, 24);

      // ③ 末端尖三角：拆成**两个半三角**（各有自己的顶点 v），让两条斜边各自收到 alpha 0 ——
      //    与柱体、圆头一样是柔光过渡，而不是中间亮、边上突然断的一根硬线。
      //    单块四边形做不到：一块四边形上 u/v 是仿射的，仿射场只能让**一条**直线边上取定值；
      //    以前顶点取 (uRim, vMid)，斜边上 u 从平边走到圆周、alpha 一直偏高，所以成了一道硬边。
      //    这里：斜边那条边 v 恒定 = vA/vB（贴图 alpha 0），中轴 v = vMid（最亮），顶点也取该边 v ⇒ 尖端收到 0。
      //    每半块用「顶点重复写在第 1、2 位」的四顶点排出：第 1 个三角形退化成零面积（不掉像素），
      //    第 2 个三角形正好铺满这半块 ⇒ 不会像四点重合那样把同一块画两遍（那会让尖端翻倍发白）。
      if (tipLen > 0.01F) {
         float tx = x2 + ax * tipLen;
         float ty = y2 + ay * tipLen;
         set(0, lx3, ly3, color, uFlat, vA);
         set(1, tx, ty, color, uFlat, vA);
         set(2, tx, ty, color, uFlat, vA);
         set(3, x2, y2, color, uFlat, vMid);
         Draw.vert(end.texture, vbuf, 0, 24);
         set(0, x2, y2, color, uFlat, vMid);
         set(1, tx, ty, color, uFlat, vB);
         set(2, tx, ty, color, uFlat, vB);
         set(3, lx4, ly4, color, uFlat, vB);
         Draw.vert(end.texture, vbuf, 0, 24);
      }
   }

   /**
    * 12/5(20) 渐变版：**还是同一条带**、还是这三块几何，只把顶点色按横截面分片换掉。
    *
    * 【为什么切分片，而不是把一条色带叠在带上】
    * 层内是 alpha 混合：同一个像素被两块几何各画一次就要累加两次浓度，
    * 渐变区因此比周围更实、范围边界还多一道台阶（那就是「叠色块」那条路的老问题）。
    * 分片是划分而不是叠加：每个像素只落在一片里、只画一次 ⇒
    *   · 颜色精确等于该高度处的色标混合色（不会像叠色块那样被底色冲淡）；
    *   · 浓度剖面与单色带逐像素相同（外侧柔光、贴边浓度全都不变）；
    *   · 一个混合状态都不碰：一条带仍然只投一次、每像素只收敛一次，纯色带照样是纯色。
    *
    * 【端帽 / 尖端为什么还要「分区」】
    * 面板预览里渐变是「主体轮廓按变色半径缩小一圈」的缩小版：端帽的渐变三角/渐变弧都比主体小一圈，
    * 二者之间恒定留着 (1 − 变色半径) 的间距（见 ContentPreviewUI.drawGradCapBand）。
    * 所以这里每一片都按采样点给的两个占比切开：
    *   · 尖端：渐变段 [0, tipLen×占比]，剩下到尖端轮廓为止是底色（且 alpha 沿轴向线性收到 0，
    *     保持单色带「尖端收到 0」的收口，不会在针尖上留一个亮点）；
    *   · 圆头：渐变段沿 u 只铺到 uFlat + (uRim−uFlat)×占比，剩下到圆周是底色。
    * 两段互不重叠、拼起来正好是原来那块轮廓 ⇒ 仍然一条带、一层、每像素一次。
    *
    * @param ramp   n 个采样点，每点 {@link #RAMP_STRIDE} 个 float：
    *               r,g,b,相对 alpha,尖端渐变占比(0~1，相对 tipLen),圆头渐变占比(0~1，相对 backLen)
    * @param n      采样点数（≥3；奇数时中轴正好落在某个采样点上）
    * @param base   带底色（占比以外的区域用它画）
    * @param alpha  总浓度（再乘每个采样点自己的相对 alpha）
    */
   public static void drawRamp(float x, float y, float x2, float y2, float backLen, float tipLen, float halfWidth,
      float[] ramp, int n, Color base, float alpha) {
      if (halfWidth <= 0.001F || alpha <= 0.001F || ramp == null || n < 3 || ramp.length < n * RAMP_STRIDE) {
         return;
      }
      TextureAtlas.AtlasRegion end = Core.atlas.find("circle-end");
      if (end == null || end.texture == null) {
         return;
      }

      float rot = Mathf.angleExact(x2 - x, y2 - y);
      float ax = Mathf.cosDeg(rot);
      float ay = Mathf.sinDeg(rot);
      float nx = -ay;
      float ny = ax;

      // u/v 与单色版同一套口径（半纹素内缩，采样落在纹素中心，不混图集邻图）
      float uFlat = Math.min(end.u, end.u2) + 0.5F / Math.max(1, end.texture.width);
      float uRim = Math.max(end.u, end.u2) - 0.5F / Math.max(1, end.texture.width);
      float vA = Math.min(end.v, end.v2) + 0.5F / Math.max(1, end.texture.height);
      float vB = Math.max(end.v, end.v2) - 0.5F / Math.max(1, end.texture.height);

      int slices = n - 1;
      float dv = (vB - vA) / (float)slices;
      float dw = halfWidth * 2.0F / (float)slices;
      float basePacked = Color.toFloatBits(base.r, base.g, base.b, Mathf.clamp(alpha, 0.0F, 1.0F));

      // ① 柱体：逐片（每片是一个整长度的四边形，沿法线只占自己那一段）
      for (int i = 0; i < slices; i++) {
         float o0 = -halfWidth + dw * (float)i;
         float o1 = o0 + dw;
         float va = vA + dv * (float)i;
         float vb = va + dv;
         float c0 = colorAt(ramp, i, alpha);
         float c1 = colorAt(ramp, i + 1, alpha);
         set(0, x + nx * o0, y + ny * o0, c0, uFlat, va);
         set(1, x + nx * o1, y + ny * o1, c1, uFlat, vb);
         set(2, x2 + nx * o1, y2 + ny * o1, c1, uFlat, vb);
         set(3, x2 + nx * o0, y2 + ny * o0, c0, uFlat, va);
         Draw.vert(end.texture, vbuf, 0, 24);
      }

      // ② 起点圆头：渐变只铺到「按变色半径缩小的弧」那一段 u，剩下到圆周用底色
      if (backLen > 0.01F) {
         float ox = ax * backLen;
         float oy = ay * backLen;
         for (int i = 0; i < slices; i++) {
            float o0 = -halfWidth + dw * (float)i;
            float o1 = o0 + dw;
            float va = vA + dv * (float)i;
            float vb = va + dv;
            float f0 = Mathf.clamp(ramp[i * RAMP_STRIDE + 5], 0.0F, 1.0F);
            float f1 = Mathf.clamp(ramp[(i + 1) * RAMP_STRIDE + 5], 0.0F, 1.0F);
            float g0 = uFlat + (uRim - uFlat) * f0;
            float g1 = uFlat + (uRim - uFlat) * f1;

            if (f0 > 0.002F || f1 > 0.002F) {
               // 渐变段：根部在同一列（u 随轴向线性推进，比例与整段一致，不拉伸贴图）
               set(0, x + nx * o0, y + ny * o0, colorAt(ramp, i, alpha), uFlat, va);
               set(1, x + nx * o1, y + ny * o1, colorAt(ramp, i + 1, alpha), uFlat, vb);
               set(2, x + nx * o1 - ox * f1, y + ny * o1 - oy * f1, colorAt(ramp, i + 1, alpha), g1, vb);
               set(3, x + nx * o0 - ox * f0, y + ny * o0 - oy * f0, colorAt(ramp, i, alpha), g0, va);
               Draw.vert(end.texture, vbuf, 0, 24);
            }
            // 底色段：渐变段以外那一截圆周（贴图 alpha 在这里收到 0，圆头照旧）
            set(0, x + nx * o0 - ox * f0, y + ny * o0 - oy * f0, basePacked, g0, va);
            set(1, x + nx * o1 - ox * f1, y + ny * o1 - oy * f1, basePacked, g1, vb);
            set(2, x + nx * o1 - ox, y + ny * o1 - oy, basePacked, uRim, vb);
            set(3, x + nx * o0 - ox, y + ny * o0 - oy, basePacked, uRim, va);
            Draw.vert(end.texture, vbuf, 0, 24);
         }
      }

      // ③ 末端尖三角：逐片；每片再按「渐变三角 / 底色」两段切开，alpha 沿轴向线性收到 0
      if (tipLen > 0.01F) {
         for (int i = 0; i < slices; i++) {
            float o0 = -halfWidth + dw * (float)i;
            float o1 = o0 + dw;
            float e0 = tipLen * (1.0F - Math.abs(o0) / halfWidth);      // 主体三角在该高度的轴向伸出
            float e1 = tipLen * (1.0F - Math.abs(o1) / halfWidth);
            if (e0 <= 0.01F && e1 <= 0.01F) {
               continue;
            }
            float va = vA + dv * (float)i;
            float vb = va + dv;
            float g0 = Math.min(e0, tipLen * Mathf.clamp(ramp[i * RAMP_STRIDE + 4], 0.0F, 1.0F));
            float g1 = Math.min(e1, tipLen * Mathf.clamp(ramp[(i + 1) * RAMP_STRIDE + 4], 0.0F, 1.0F));

            if (g0 > 0.01F || g1 > 0.01F) {
               // 渐变段：根部在 x2、外端在缩小轮廓上；外端 alpha 按 (1 − g/e) 收，接上底色段不跳
               set(0, x2 + nx * o0, y2 + ny * o0, colorAt(ramp, i, alpha), uFlat, va);
               set(1, x2 + nx * o1, y2 + ny * o1, colorAt(ramp, i + 1, alpha), uFlat, vb);
               set(2, x2 + ax * g1 + nx * o1, y2 + ay * g1 + ny * o1,
                  colorAt(ramp, i + 1, alpha * (1.0F - (e1 <= 0.001F ? 1.0F : g1 / e1))), uFlat, vb);
               set(3, x2 + ax * g0 + nx * o0, y2 + ay * g0 + ny * o0,
                  colorAt(ramp, i, alpha * (1.0F - (e0 <= 0.001F ? 1.0F : g0 / e0))), uFlat, va);
               Draw.vert(end.texture, vbuf, 0, 24);
            }
            if (e0 - g0 > 0.01F || e1 - g1 > 0.01F) {
               // 底色段：从缩小轮廓到尖端轮廓，收口仍是 0（单色带原来那个「尖端收到 0」）
               set(0, x2 + ax * g0 + nx * o0, y2 + ay * g0 + ny * o0,
                  Color.toFloatBits(base.r, base.g, base.b, Mathf.clamp(alpha * (1.0F - (e0 <= 0.001F ? 1.0F : g0 / e0)), 0.0F, 1.0F)),
                  uFlat, va);
               set(1, x2 + ax * g1 + nx * o1, y2 + ay * g1 + ny * o1,
                  Color.toFloatBits(base.r, base.g, base.b, Mathf.clamp(alpha * (1.0F - (e1 <= 0.001F ? 1.0F : g1 / e1)), 0.0F, 1.0F)),
                  uFlat, vb);
               set(2, x2 + ax * e1 + nx * o1, y2 + ay * e1 + ny * o1,
                  Color.toFloatBits(base.r, base.g, base.b, 0.0F), uFlat, vb);
               set(3, x2 + ax * e0 + nx * o0, y2 + ay * e0 + ny * o0,
                  Color.toFloatBits(base.r, base.g, base.b, 0.0F), uFlat, va);
               Draw.vert(end.texture, vbuf, 0, 24);
            }
         }
      }
   }

   /** 第 i 个采样点打包成引擎顶点色（与 Draw.getColorPacked 同一编码：Color.toFloatBits）。 */
   private static float colorAt(float[] ramp, int i, float alphaMul) {
      int k = i * RAMP_STRIDE;
      return Color.toFloatBits(ramp[k], ramp[k + 1], ramp[k + 2],
         Mathf.clamp(ramp[k + 3] * alphaMul, 0.0F, 1.0F));
   }

   /** 24 个 float = 4 顶点 × (x, y, color, u, v, 0)，与引擎 SpriteBatch 的顶点布局同源。 */
   private static void set(int index, float x, float y, float color, float u, float v) {
      int i = index * 6;
      vbuf[i] = x;
      vbuf[i + 1] = y;
      vbuf[i + 2] = color;
      vbuf[i + 3] = u;
      vbuf[i + 4] = v;
      vbuf[i + 5] = 0.0F;
   }
}
