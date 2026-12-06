package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.entities.Damage;
import mindustry.entities.bullet.ContinuousLaserBulletType;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;

/**
 * 12/3 持续光束重做：彻底丢掉之前那套自造渲染，逐行复刻原版
 * ContinuousLaserBulletType.draw（_re_tf/.../ContinuousLaserBulletType.java L64-84），
 * 只额外加一层「光柱内渐变」。
 *
 * 原版行为原样保留（不再自造/改写）：
 *   · 层色只认 colors[]；原版那层 1 + absin(Time.time,1,0.1) 的亮度脉动 12/3 按用户要求去掉
 *     （游玩时整根光柱忽明忽暗正是它，10% 亮度以约 4.7Hz 反复）
 *   · 层宽 (width + oscMag 抖动) * fout * lerp(strokeFrom, strokeTo, i/(n-1))；
 *     oscMag 默认 0（见构造器），光柱不再以约 6Hz 反复变粗变细；面板「抖动幅度」填非 0 仍会照常抖动
 *   · 两端端帽：起始端 = 半椭圆弧（与原版 backLength 火焰同几何），末端 = 尖三角
 *     （原版这里是 Drawf.flameFront 半椭圆，游戏里是圆头，与面板预览的尖三角对不上 ⇒ 12/3(31) 改三角）
 *   · 光晕（渗光）的端帽按「平移量」外扩：每步渗光沿轴向多伸出 = 本步多出来的渗距，
 *     绝不按「半宽 ÷ 半径」的放大比（那个比在细光束时按 1/半径 发散，会让光束越长越离谱）
 *   · 末尾的 Drawf.light 线光源已彻底删除（引擎光照缓冲的 RGB 是加法累加，多条不同颜色的线光
 *     叠在一起必然饱和成白，改 colors 也压不住，这就是「每种颜色都渲染成白光」的根因）。
 *     现在「光芒散布」改成逐层自绘：勾了 [光] 的每一层，都用【这一层自己的颜色】
 *     从本层外沿向外连续渗出柔光，普通混合、不进光照缓冲 ⇒ 颜色不会被叠加洗白。
 *     每层从本层外沿向外渗光，渗距 = 最外层渗距 × (本层半径 ÷ 最外层半径)，
 *     最外层渗距 = max(lightStroke − 最外层半径, lightStroke × 0.5)：光晕比光束宽时等于原「线光半宽」口径，
 *     光晕比光束还窄时不归零（否则宽光束边缘一点光都没有），按光晕宽度的一半渗出；
 *     所以半径越大渗得越远，任意光晕宽度下每层都一定有光。
 *     浓度剖面：贴边 = lightOpacity，向外按 (1−t)^1.7 连续衰减到 0（t = 归一化渗出距离），
 *     用 glowLayers 条反解 alpha 的同心线逼近 ⇒ 视觉上就是一张干净的渐变，没有台阶。
 * 判伤完全沿用父类 ContinuousBulletType（宽度判伤只在子类 WidthLaserBulletType 里另行覆盖）。
 *
 * 新增字段 innerGradient（格式见 BeamGradient）：
 *   每个色标带「变色半径 → 比例相对位置 → 终点色 → 加速度」；
 *   以「比例相对位置」那条线为中心，在「变色半径」范围内向上下两侧做同速渐变：线上是该色标的
 *   终点色，往外按曲线回到该高度处原层色；变色半径 100% = 一直铺到较远那侧光束边缘（整条横截面变色），
 *   光带只在光束轮廓以内，绝不超出光束。多个色标各画各的变色光带，互不覆盖。
 *   加速度控制这个范围内靠线还是靠边缘变完；没有色标时只画原版光束，不产生任何额外绘制。
 *   两端端帽（12/3(30)）：端帽轮廓同样按「变色半径」等比缩小 —— 起始端仍是弧、末端仍是尖三角，
 *   只是小一圈，所以渐变的轮廓与主体轮廓完全一致、与主体边界之间恒定留着 (1 − 变色半径) 的间距；
 *   缩小轮廓的末端再平滑退回本层原色 ⇒ 两端和周边渗光一样是发散的，没有一条像素渐变硬边。
 * 新增字段 colorGlow / colorGrad（逐层开关，格式 "1,1,0,1"）：
 *   colorGlow = 每层是否向环境散布光芒；colorGrad = 每层是否受渐变色控制（关 = 该层保持原色、渐变跳过它）。
 */
public class GradientLaserBulletType extends ContinuousLaserBulletType {
   /** 光柱内渐变色标串（UI 写入；空 = 不加渐变）。 */
   public String innerGradient = "";
   /**
    * 每层「光芒散布」开关，逗号分隔的 0/1，第 i 个对应 colors[i]（空 = 每层都开）。
    * 开 = 这一层用【本层颜色】在光束外沿叠一层柔光（BeamGlow，普通混合）；关 = 这一层不发这层光。
    */
   public String colorGlow = "";
   /** 渗光平滑步数（越多越细腻、越看不出台阶）；每层各自叠 glowLayers 条，颜色 = 该层颜色。 */
   public int glowLayers = 96;
   /**
    * 每层「是否受渐变色控制」开关，逗号分隔的 0/1，第 i 个对应 colors[i]（空 = 每层都受控）。
    * 受控 = 这一层的半径范围内允许渐变覆盖（渐变线处是终点色、往外渐变回本层色）；
    * 不受控 = 渐变跳过这一层，这一层始终保持自己的颜色（例如让内芯保持纯色不被染色）。
    */
   public String colorGrad = "";
   /**
    * 12/4 渲染强度 = <b>淡化速度</b>（不是亮度）：只控制逐层渗光「能渗多远」，
    *   贴边浓度恒为 lightOpacity，不随它变；扩散距离 = lightStroke × 本值，
    *   于是淡化速度 = GLOW_GAMMA ÷ 距离 ∝ 1/本值：
    *   1 = 原样；&lt; 1 = 淡得更快、光晕更短（0 = 完全不散光，本体照旧）；&gt; 1 = 淡得更慢、光晕更长。
    *   本体各层颜色、光柱内渐变、层宽、光晕宽度（lightStroke）、两端形状都不受它影响，
    *   端帽的轴向伸长量仍然严格等于当步的渗出距离，所以光柱长度不会随宽度或强度发散。
    *   面板「视觉尺寸」列有数值框 + 滑块（0~2，步长 0.05），预览与游玩读的是同一个键。
    */
   public float renderIntensity = 1.0F;
   /**
    * 12/5(13) 光渲染自己的宽度（与碰撞箱的 width 分开）：光带以它为基准算半径，≤0 时沿用 width。
    *   改它只动光，不动判伤；改 width 只动判伤宽度基准，不动渲染参数本身。
    */
   public float glowWidth = -1.0F;
   /**
    * 12/4 射击时动态渲染强度（面板右侧复选框，默认开）：开火期间让「渲染强度」在面板值上下小幅波动，
    *   视觉上是渗光边缘/光晕浓度的高频细颤 + 一圈中频呼吸，像光束在持续输出能量。
    *   · 只作用于逐层渗光的<b>横向渗距</b>（renderIntensity 本来就只管这个）；
    *     端帽的轴向伸长仍按静态渗距算 ⇒ 光柱长度、尖端、本体宽度都不抖。
    *   · 波形 = 5 Hz（±6%，原生同款能量嗡鸣）+ 1.6 Hz（±9%，肉眼可辨的呼吸）+ 0.7 Hz（±5%，防机械重复），
    *     三者叠加后钳在 1±0.22；每发子弹按自身 id 取相位（0~15 × 7.4 帧），同屏多根光束不同步。
    *     起射 6 帧内从 0.85 升到 1（能量建立），之后均值严格 = 1 ⇒ 面板值仍代表平均观感。
    *   · 关掉 = 每帧严格等于面板值（老内容不写这个键 = 开，但键值写 false 即彻底静止）。
    */
   public boolean shootDynIntensity = true;
   /**
    * 12/5 主体外沿「透明化」—— 自动、跟随外延柔光，面板上没有可调数值：
    *   最外层本体的透明度不是固定值，而是按「外延柔光自己的强度曲线」逐圈算出来的：
    *   设 u = 距外沿的距离 ÷ 羽化宽度，柔光强度 G(u) = (1 − u^1.25)^1.7（与渗光同一条剖面），
    *   本体在这一圈的 alpha = 1 − G(u) —— 外沿 G=1 ⇒ alpha=0（只剩柔光），向内侧 alpha 平滑升到 1。
    *   ⇒ 边界两侧的浓度、斜率自动对齐；光晕浓度 / 渲染强度 / 射击抖动怎么改，本体边缘跟着一起变，
    *     不需要（也没有）固定阈值。
    *   · 羽化宽度 = 该层柔光的渗出距离（光晕宽度 × 渲染强度 × 射击动态），再按「不能越过次外层半径」收窄
    *     （越过就会盖到下一层的硬边上，把那一层露成新台阶），单层光束最多 0.9 倍半径。
    *   · 柔光不可用（该层 [光] 关 / 光晕浓度 0 / 光晕宽度 0 / 光束太短）时没有可顺延的东西 ⇒ 保持原来的实边。
    *   · 只改最外层：内层宽度、颜色、渐变、光晕、端帽长度全都不动；端帽按同一条剖面一起羽化，尖点长度不变；
    *     渐变带与渐变端帽乘同一条 alpha 剖面 ⇒ 开了渐变也不会在边缘重新出现硬边。
    *   · 面板预览 drawContinuousBeamPreview 用同一套公式（像素 / 世界单位等比），预览 = 游玩。
    *   · 瞬时射线借这套渲染器绘制时置 false（见 CoreLaserShotBulletType.drawSoftGlow），外观不变。
    */
   boolean fadeWithGlow = true;

   /**
    * 12/5(12) 靶子 → 贴图光效的唯一判据（类型级，不挂任何弹药字段，弹药 json 不需要任何新键）。
    * 基类返回 false（照旧）；{@link WidthLaserBulletType} 覆盖为 true（持续光束全走靶子 + 贴图带）；
    * {@link CoreLaserBulletType} 覆盖回 false（瞬时激光不动）。
    */
   protected boolean textureBandMode() {
      return false;
   }

   /** 12/5(13) 光渲染改由 BeamGlowLayer 在世界画完之后整层合成，本类不再自己挑 z 槽。 */

   private static final int MAX_LAYERS = 64;
   private final BeamGradient.Stop[] stops = new BeamGradient.Stop[BeamGradient.MAX_STOPS];
   private final Color baseColor = new Color();
   private final Color mixColor = new Color();
   /** 每条渐变带画成四边形时的顶点缓存（x,y 交替，8 个 float），避免每帧分配。 */
   private final float[] capQuad = new float[8];
   private final boolean[] glowOn = new boolean[MAX_LAYERS];
   private final boolean[] gradOn = new boolean[MAX_LAYERS];
   /** 12/5(20) 靶子带的横截面采样上限（= circle-end 的贴图高度），一条带最多切这么多片。 */
   private static final int RAMP_CAP = 199;
   /**
    * 12/5(20) 靶子带的横截面采样色，交给 BeamTextureGlow.drawRamp。
    * 每点 {@link BeamTextureGlow#RAMP_STRIDE} 个 float：r,g,b,相对 alpha,尖端渐变占比,圆头渐变占比。
    * 一个 BulletType 只有这一份数组；提交时 BeamGlowLayer.addRamp 会各自拷一份，同屏多发不会互相覆盖。
    */
   private final float[] bandRamp = new float[RAMP_CAP * BeamTextureGlow.RAMP_STRIDE];
   private int bandRampN;
   private int stopCount;
   /** 注意：ContentParser 的 checkNullFields 会连私有字段一起查，null 会被判成「内容加载失败」，必须初始化。 */
   private String cachedSpec = "";
   private String cachedGlow = "";
   private String cachedGrad = "";
   private int cachedGlowN = -1;
   private int cachedGradN = -1;

   public GradientLaserBulletType() {
      for (int i = 0; i < this.stops.length; i++) {
         this.stops[i] = new BeamGradient.Stop();
      }
      // 12/3 修复「射击持续射线会跳动」：父类 oscMag 默认 1.5，会让光柱按 (width + absin) 以约 6Hz
      //   反复变粗变细；这里把默认抖动幅度置 0（JSON 里写了 oscMag 时仍以 JSON 为准，面板照样可调）。
      this.oscMag = 0.0F;
      // 12/3 光晕重做：不再给引擎光照缓冲喂任何光源（lightColor 在本类渲染里已完全不读），
      //   所以原版 / 上一版那层「默认冷白 Pal.powerLight」的写死光色一并删除。
   }

   private void ensureStops() {
      String spec = this.innerGradient == null ? "" : this.innerGradient;
      if (this.cachedSpec != null && this.cachedSpec.equals(spec)) {
         return;
      }
      this.cachedSpec = spec;
      this.stopCount = BeamGradient.parse(spec, this.stops);
   }

   /** 逐层开关缓存：字段或层数变了才重新解析，绘制时零分配。 */
   private void ensureFlags() {
      int n = this.colors == null ? 0 : this.colors.length;
      String glow = this.colorGlow == null ? "" : this.colorGlow;
      if (this.cachedGlowN != n || !this.cachedGlow.equals(glow)) {
         this.cachedGlow = glow;
         this.cachedGlowN = n;
         parseFlags(glow, this.glowOn);
      }
      String grad = this.colorGrad == null ? "" : this.colorGrad;
      if (this.cachedGradN != n || !this.cachedGrad.equals(grad)) {
         this.cachedGrad = grad;
         this.cachedGradN = n;
         parseFlags(grad, this.gradOn);
      }
   }

   /** 解析 "1,0,1"：空串或没写到的层一律按「开」；0 / false / 空位 = 关。 */
   private static void parseFlags(String spec, boolean[] out) {
      for (int i = 0; i < out.length; i++) {
         out[i] = true;
      }
      if (spec == null || spec.trim().isEmpty()) {
         return;
      }
      String[] parts = spec.trim().split("[,;\\s]+");
      for (int i = 0; i < out.length && i < parts.length; i++) {
         String p = parts[i].trim();
         if (p.isEmpty()) {
            continue;
         }
         out[i] = !(p.equals("0") || p.equalsIgnoreCase("false"));
      }
   }

   /**
    * 淡出系数：原 draw 里那句按 b.time / lifetime / fadeTime 的换算，原样搬到这里，持续光束行为不变。
    *
    * 12/4 瞬时光束（CoreLaserShotBulletType）勾了「是否应用柔光」时借这套渲染，
    *   那边没有「持续光柱」的 lifetime/fadeTime 语义（fadeTime=16 而子弹只活十几帧），
    *   直接把 fadeTime 代进来会除出 0/0 或负数 ⇒ 整条光柱消失，所以那边覆写成 b.fout()。
    */
   protected float fadeOut(Bullet b) {
      return Mathf.clamp(
         b.time > b.lifetime - this.fadeTime ? 1.0F - (b.time - (this.lifetime - this.fadeTime)) / this.fadeTime : 1.0F);
   }

   @Override
   public void draw(Bullet b) {
      float fout = this.fadeOut(b);
      float realLength = Damage.findLength(b, this.length * fout, this.laserAbsorb, this.pierceCap);
      float rot = b.rotation();
      int n = this.colors == null ? 0 : this.colors.length;
      if (n == 0) {
         Draw.reset();
         return;
      }
      // 逐层开关必须在两种绘制（渐变 / 光芒）之前解析好：
      //   boolean 数组默认 false，若只在 drawColorGlow 里解析，光照关掉时渐变就会被全部跳过。
      this.ensureFlags();

      float osc = Mathf.absin(Time.time, this.oscScl, this.oscMag);
      // 12/3 修复「跳动」：原版写死的 1 + absin(Time.time, 1, 0.1) 亮度脉动（约 4.7Hz、±10%）
      //   在游玩里就是整根光柱忽明忽暗，这里取常量。
      float pulse = 1.0F;
      // 12/4 渲染强度（面板「渲染强度」滑块写的就是这个键）：只乘在逐层渗光的峰值上，本体与渐变不动
      float ri = Mathf.clamp(this.renderIntensity, 0.0F, 2.0F);
      // 12/4 射击时动态渲染强度（默认开）：给渗距叠一圈小幅波动，均值恒为 1（面板值 = 平均观感）；
      //   端帽轴向伸长仍用静态渗距 ⇒ 光柱长度不跟着抖。关掉时严格等于面板值。
      float dyn = this.shootDynIntensity ? this.dynScale(b) : 1.0F;
      float bodyLen = Math.max(0.0F, realLength - this.frontLength);

      // 12/5(4) 叠0 通道已彻底废除（从设计上就是死路：dst = 源色，alpha 不参与任何混合，
      //   渗光/羽化/渐变那套「反解 α 逐圈累积」全部失效 ⇒ 一片实心 + 一刀切硬边）。
      //   现在只有一条渲染路径：共享批次、各层 alpha 生效（与面板预览同一口径）。
      // 12/5(7) 混合状态隔离（只在「这一束光」的作用域内接管，不染指任何别人的设置）：
      //   arc 里 Draw.blend() → Core.batch.setBlending()；SpriteBatch 覆写了它 —— 排序开时只记字段
      //   （每条 draw request 自带它的 blending），排序关时整块 flush 共用最后一次设的值。
      //   两种语义下「谁先 flush」决定顶点归谁，所以接管前后各卡一次 flush：
      //   进入前把别人的顶点按他们自己的值提交掉，画完把自己的提交掉、再把调用方的值原样还回并 apply。
      //   常态（本来就是 normal）不 flush、不切换、不 apply。
      arc.graphics.Blending prevBlend = Draw.getBlend();
      boolean lockBlend = prevBlend != arc.graphics.Blending.normal;
      if (lockBlend) {
         Draw.flush();
         Draw.blend(arc.graphics.Blending.normal);
      }
      this.drawBeam(b, rot, bodyLen, osc, fout, n, ri, dyn, pulse);
      if (lockBlend) {
         Draw.flush();
         Draw.blend(prevBlend);
         prevBlend.apply();
      }

      Draw.reset();
   }

   /**
    * 12/5(13) 靶子 → 光渲染（交给 BeamGlowLayer 的独立层，见该类注释）。
    *
    * 靶子只提供位点：起止点 (b.x,b.y)→(ex,ey)、朝向、长度、淡出 fout。它不出像素、不占可编辑项。
    * 光渲染自己可编辑，全部是渲染侧字段，与碰撞箱（width / pierceCap / laserAbsorb）互不影响：
    *   glowWidth   光带宽度（≤0 时沿用 width，只是为了不让人重填一遍）
    *   lightStroke 光晕外扩宽度、renderIntensity 渲染强度、lightOpacity 浓度、colors[0] 颜色
    * 本方法一个像素都不画：只把参数塞进层，像素在世界画完之后由那层在私有缓冲里出，
    * 所以它既不吃主帧当下的混合状态，也不进 bloom 的捕获窗口。
    *
    * 12/5(15) 一条光束仍然只画一条带（不另加本体/亮芯），几何与面板预览的**最外沿那圈渗光**同口径：
    *   预览 = 柱体(半宽 = 弹宽×起始线宽÷2) + 按渗距往外叠一圈，外沿那条的半宽 = 本体 +渗距、
    *   端帽 = backLength +渗距、尖端 = frontLength +渗距。游玩这边就按外沿那条给参数，
    *   所以「同一条带」在两边的半宽、端帽长、尖长是同一组数，顶角也就一致了。
    */
   private void drawTargetBand(Bullet b, float rot, float bodyLen, float osc, float fout, float ri, float dyn,
      float pulse) {
      if (this.colors == null || this.colors.length == 0) {
         return;
      }
      float rr = this.glowWidth > 0.0F ? this.glowWidth : this.width;
      float r = (rr + osc) * fout * this.strokeFrom * 0.5F;
      float spill = Math.max(this.lightStroke - r, this.lightStroke * 0.5F) * ri * dyn;
      float opacity = Mathf.clamp(this.lightOpacity, 0.0F, 1.0F);
      Color c = Tmp.c1.set(this.colors[0]).mul(pulse);
      // 直段到 bodyLen 为止，尖端另给 frontLength（面板「顶端张角」写的就是它）。
      float ex = b.x + Mathf.cosDeg(rot) * bodyLen;
      float ey = b.y + Mathf.sinDeg(rot) * bodyLen;
      float tipLen = Math.max(0.0F, this.frontLength);
      float backLen = Math.max(0.0F, this.backLength);
      // 12/5(15) 只画一条带，参数取面板预览**最外沿那圈渗光**的几何：
      //   半宽 = 本体半径 + 渗距、端帽 = backLength + 渗距、尖端 = frontLength + 渗距
      //   （对应预览的 varGextra / varKback / varKtip）。尖端以前只给 frontLength、底边却是
      //   本体+渗距的 2 倍，顶角就被压扁了；按渗距一起加长后，前后端的比例与预览一致。
      //   带本身只用 circle-end 平边那一列剖面（见 BeamTextureGlow），是一条软边带，
      //   不另加任何「本体 / 亮芯」层。
      //
      // 12/5(17) 整条带只用一个颜色 colors[0]：顶点色全条一致 ⇒ 层内每像素只收敛一次、不做 rgb 累加，
      //   纯色光束进图仍旧是同一个纯色（「原版强制叠加 RGB」的影响在这里被彻底抹掉）。
      //   渐变色不做成第二条带叠在上面（那会多一层渲染），直接做进这条带自己的顶点色。
      float hw = r + spill;
      // 12/5(20) 渐变色接回靶子带：靶子带是这条光束唯一出像素的东西，没有第二条光带可叠，
      //   所以渐变做进**这条带自己的顶点色**（横截面分片，见 BeamTextureGlow.drawRamp）：
      //   每个像素只落在一片里、只画一次 ⇒ 颜色精确、浓度剖面不变、一个混合状态都不碰，
      //   纯色带（没写 innerGradient / 变色半径 0 / 最外层关了受控）照旧走单色提交。
      // 12/5(21) 渐变的横截面口径取**本体半径 r**（不含渗距）：面板预览画渐变时用的就是
      //   radii[0] = 本体半径（见 ContentPreviewUI.drawBeamGradientPreview 的 var10），
      //   而这条带的可视半宽是 r + 渗距 ⇒ 若拿 hw 当范围，渐变会被渗距撑大、还会跟着
      //   渲染强度/射击抖动一起变宽（游玩比预览「更重」的根因）。现在渗距那圈一律保持底色。
      this.buildBandRamp(r, hw, c);
      if (this.bandRampN >= 3) {
         BeamGlowLayer.addRamp(b.x, b.y, ex, ey, backLen + spill, tipLen + spill, hw, this.bandRamp, this.bandRampN,
            c, opacity * c.a);
      } else {
         BeamGlowLayer.add(b.x, b.y, ex, ey, backLen + spill, tipLen + spill, hw, c, opacity * c.a);
      }
   }

   /**
    * 12/5(20) 算靶子带的横截面采样色（渐变直接做在带的顶点色上）。
    *
    * 口径与面板预览 {@code drawBeamGradientPreview} 完全同一套：
    *   · 渐变覆盖的横截面 = **本体直径**（2×bodyR）；带外侧那圈渗光不参与渐变，保持底色，
    *     所以渐变范围与渲染强度 / 射击抖动 / 渗距全都无关（游玩 = 预览）。
    *   · 比例相对位置 0 = 上边缘、100 = 下边缘；线上取终点色，往外按「离线的距离 ÷ 变色半径」
    *     与加速度曲线回到带底色；变色半径 100 = 铺满本体整条横截面，0 = 不变色。
    *   · 端帽：预览里渐变的端帽是**主体端帽按变色半径缩小一圈**，所以每点再存两个占比
    *     （尖端 / 圆头）交给 drawRamp 分区：渐变段 + 底色段拼起来正好是原来那块轮廓。
    * 靶子带只有一条（没有逐层可言），所以「受渐变色控制」看最外层 gradOn[0]。
    *
    * 采样点数按带半宽自适应（每片约 1/8 世界单位，钳在 33~RAMP_CAP），并强制取奇数：
    * 奇数时中轴正好落在某个采样点上（尖端两段的接缝正对齐中轴）。
    * 没写 innerGradient / 一档都没落进范围时 bandRampN = 0 ⇒ 照旧走单色提交，外观与原来逐像素相同。
    *
    * @param bodyR 本体半径（= 预览那条半径，不含渗距）
    * @param hw    带的半宽（= 本体半径 + 渗距，即这条带真正的可视边缘）
    * @param base  带底色（colors[0] × pulse）
    */
   private void buildBandRamp(float bodyR, float hw, Color base) {
      this.bandRampN = 0;
      this.ensureStops();
      this.ensureFlags();
      if (this.stopCount <= 0 || bodyR < 0.5F || hw < bodyR || this.colors == null || this.colors.length == 0) {
         return;
      }
      if (!this.gradOn[0]) {
         return;                                       // 最外层不受渐变控制 ⇒ 整条带保持纯色
      }
      int n = Mathf.clamp((int)(hw * 8.0F) | 1, 33, RAMP_CAP);
      float diam = bodyR * 2.0F;
      boolean changed = false;

      for (int i = 0; i < n; i++) {
         int k = i * BeamTextureGlow.RAMP_STRIDE;
         this.bandRamp[k] = base.r;
         this.bandRamp[k + 1] = base.g;
         this.bandRamp[k + 2] = base.b;
         this.bandRamp[k + 3] = 1.0F;                  // 相对 alpha = 1（= 单色带那个浓度口径）
         this.bandRamp[k + 4] = 0.0F;                  // 尖端渐变占比
         this.bandRamp[k + 5] = 0.0F;                  // 圆头渐变占比

         // 采样点 i 的横截面位置（法线方向，0 = 中轴、+ 侧 = 上）
         float off = -hw + hw * 2.0F * (float)i / (float)(n - 1);
         if (Math.abs(off) > bodyR) {
            continue;                                  // 带外侧那圈渗光：不参与渐变
         }
         float q = bodyR - off;                        // 距上边缘（0 = 上边缘、2·bodyR = 下边缘）
         float bestU = Float.MAX_VALUE;
         int best = -1;
         float bestF = 0.0F;

         for (int s = 0; s < this.stopCount; s++) {
            BeamGradient.Stop st = this.stops[s];
            float stopQ = Mathf.clamp(st.band, 0.0F, 1.0F) * diam;
            float rangeMax = Math.max(stopQ, diam - stopQ);
            float range = Mathf.clamp(st.range, 0.0F, 1.0F) * rangeMax;
            if (range < 0.05F) {
               continue;                               // 变色半径 0 = 不变色
            }
            float d = Math.abs(q - stopQ);
            if (d >= range) {
               continue;                               // 范围以外保持底色
            }
            float u = d / range;
            if (u < bestU) {                           // 多处重叠时取「离自己那条线最近」的色标，各画各的、不叠加
               bestU = u;
               best = s;
               bestF = BeamGradient.curve(u, st.accel);
            }
         }

         if (best < 0) {
            continue;
         }
         BeamGradient.Stop st = this.stops[best];
         this.bandRamp[k] = Mathf.lerp(st.color.r, base.r, bestF);
         this.bandRamp[k + 1] = Mathf.lerp(st.color.g, base.g, bestF);
         this.bandRamp[k + 2] = Mathf.lerp(st.color.b, base.b, bestF);
         this.bandRamp[k + 3] = Mathf.lerp(st.color.a, 1.0F, bestF);

         // 端帽渐变 = 主体端帽按变色半径缩小一圈（与预览 drawGradCapBand 同一套）：
         //   rr = 该点离中轴的归一化高度；尖端缩小后的伸出 = tipLen × (K − rr)，
         //   圆头缩小后的伸出 = backLen × K × arcFrac(rr / K)。
         float kk = Mathf.clamp(st.range, 0.0F, 1.0F);
         float rr = Math.abs(off) / bodyR;
         this.bandRamp[k + 4] = Mathf.clamp(kk - rr, 0.0F, 1.0F);
         this.bandRamp[k + 5] = rr <= kk ? kk * this.capArcFrac(rr / kk) : 0.0F;
         changed = true;
      }

      if (!changed) {
         return;                                       // 一档都没落进范围 ⇒ 退回单色，白铺一遍没必要
      }
      this.bandRampN = n;
   }

   /** 光束的全部绘制（逐层光晕 + 本体 + 内部渐变）。走共享批次普通混合，本方法不碰任何混合状态。 */
   private void drawBeam(Bullet b, float rot, float bodyLen, float osc, float fout, int n, float ri, float dyn,
      float pulse) {
      // 12/5(12) 靶子模式：本体一行色片都不出。靶子只提供「弹药能正常用」的位点
      //   （位置 / 朝向 / 长度 / 判伤半宽 / 淡出），外观参数一律由贴图光效程序自己决定，
      //   弹药 json 不参与、也不需要写任何新键。
      if (this.textureBandMode()) {
         this.drawTargetBand(b, rot, bodyLen, osc, fout, ri, dyn, pulse);
         return;
      }

      // 12/3 光晕必须先画：现在是自绘柔边（普通混合），画在光束底下才不会被光束本体盖住，
      //   也不会反过来糊在光束上。勾了 [光] 的每一层都用本层颜色各叠一层；长度取直段（与预览同一口径）。
      drawColorGlow(b, rot, bodyLen, osc, fout, n, ri, dyn);

      float cos = Mathf.cosDeg(rot);
      float sin = Mathf.sinDeg(rot);
      // 12/5 透明化：最外层外沿向内按「柔光强度曲线」羽化（宽度跟着渲染强度 / 射击动态走，非固定值）
      float r0 = (this.width + osc) * fout * this.strokeFrom * 0.5F;
      float fadeW = this.bodyFadeWidth(n, osc, fout, r0, ri, dyn);
      if (fadeW > 0.05F) {
         // 12/5 羽化带淡出的目标色必须是「外沿柔光」的颜色：柔光在最外层半径以内是各层叠加
         //   （最内层那圈颜色占多数，常见就是白芯色），直接淡出会露出一圈偏白的边。
         //   这里先在本体半径内垫一层「最外层颜色 × 光晕浓度」——羽化带淡到底时落到的颜色
         //   就与外侧光晕同色，只剩浓度差（本值越大越淡）。内层本体随后照旧盖在上面。
         Color c0 = Tmp.c1.set(this.colors[0]).mul(pulse);
         Draw.color(c0.r, c0.g, c0.b, (this.glowOn[0] ? Mathf.clamp(this.lightOpacity, 0.0F, 1.0F) : 0.0F) * c0.a);
         Lines.stroke(r0 * 2.0F);
         Lines.lineAngle(b.x, b.y, rot, bodyLen, false);
         // 最外层用「反解 alpha 的同心线 + 逐级缩小的端帽」自绘：普通混合，压在柔光的贴边浓度上，
         //   所以边界处的本体 alpha 正好接到柔光，不会有 1 → 光晕浓度 那一步。
         this.drawSoftOuterLayer(b, rot, bodyLen, pulse, fadeW, r0, cos, sin);
      }
      for (int i = fadeW > 0.05F ? 1 : 0; i < n; i++) {
         Draw.color(Tmp.c1.set(this.colors[i]).mul(pulse));
         float colorFin = n <= 1 ? 0.0F : (float)i / (float)(n - 1);
         float baseStroke = Mathf.lerp(this.strokeFrom, this.strokeTo, colorFin);
         float stroke = (this.width + osc) * fout * baseStroke;
         float ellipseLenScl = Mathf.lerp(1.0F - (float)i / (float)n, 1.0F, this.pointyScaling);
         Lines.stroke(stroke);
         Lines.lineAngle(b.x, b.y, rot, bodyLen, false);
         // 起始端：半椭圆弧（与面板预览 fillCap 同几何，也和原版 backLength 火焰同一形状）
         Drawf.flameFront(b.x, b.y, this.divisions, rot + 180.0F, this.backLength, stroke / 2.0F);
         // 12/3(31) 末端改成与面板预览完全一致的「尖三角」：底边 = 本层宽度、长 = frontLength × 本层系数。
         //   原版两端都用 Drawf.flameFront（半椭圆），游戏里末端是圆头，和预览画的尖三角对不上；
         //   起始端本身也是半椭圆，所以只改末端这一处，形状口径与预览一致。
         float tipLen = this.frontLength * ellipseLenScl;
         float hw = stroke * 0.5F;
         float ex = b.x + cos * bodyLen;
         float ey = b.y + sin * bodyLen;
         Fill.tri(ex - sin * hw, ey + cos * hw, ex + sin * hw, ey - cos * hw,
            ex + cos * tipLen, ey + sin * tipLen);
      }

      drawInnerGradient(b, rot, bodyLen, (this.width + osc) * fout, fout, n, osc, pulse, fadeW, r0);
   }

   /** 透明化剖面：本体 alpha = 1 − G(u)，G(u) = (1 − u^1.25)^1.7 就是渗光那条强度曲线（u = 距外沿的距离比）。 */
   private static final float FADE_ACCEL = 1.25F;
   private static final float FADE_GAMMA = 1.7F;

   /** 距外沿 t（0 = 最外沿、1 = 羽化带内沿）处的本体 alpha：外沿 0、向内平滑升到 1。 */
   private static float fadeAlphaRatio(float t) {
      float u = Mathf.clamp(1.0F - t, 0.0F, 1.0F);
      return 1.0F - (float)Math.pow(1.0F - (float)Math.pow(u, FADE_ACCEL), FADE_GAMMA);
   }

   /**
    * 12/5 透明化的羽化宽度（世界单位）= 该层柔光的渗出距离，跟着光晕强度实时变：
    *   outerSpill × 渲染强度 × 射击动态 —— 与 drawColorGlow 里算 extra 的公式同一份，不另立口径。
    * 再按「不能越过次外层半径」收窄（越过就会盖到下一层的硬边上，那一层的边反成新台阶）；
    * 单层光束最多 0.9 倍半径。柔光关掉 / 浓度为 0 / 宽度为 0 时返回 0 ⇒ 保持原实边。
    */
   private float bodyFadeWidth(int n, float osc, float fout, float r0, float ri, float dyn) {
      if (!this.fadeWithGlow || !this.glowOn[0] || this.lightStroke <= 0.0F || this.lightOpacity <= 0.0F || r0 <= 0.5F) {
         return 0.0F;
      }
      // 与 drawColorGlow 同一份口径：最外层（r = outerR）的 extra = max(光晕宽度 − 半径, 光晕宽度/2) × 渲染强度 × 动态
      float outerSpill = Math.max(this.lightStroke - r0, this.lightStroke * 0.5F);
      float fade = outerSpill * ri * dyn;
      if (n >= 2) {
         float fin = 1.0F / (float)(n - 1);
         float r1 = (this.width + osc) * fout * Mathf.lerp(this.strokeFrom, this.strokeTo, fin) * 0.5F;
         fade = Math.min(fade, Math.max(0.0F, (r0 - r1) * 0.98F));
      }
      return Math.min(fade, r0 * 0.9F);
   }

   /** 半径 r 处的羽化 alpha：与 drawSoftOuterLayer 逐点同口径（渐变带用它，避免边缘重新出现硬边）。 */
   private static float fadeAlpha(float r, float r0, float fadeW) {
      if (fadeW <= 0.0F) {
         return 1.0F;
      }
      return fadeAlphaRatio(Mathf.clamp((r - Math.max(0.0F, r0 - fadeW)) / fadeW, 0.0F, 1.0F));
   }

   /**
    * 12/5 最外层本体的羽化绘制（普通混合，画在逐层渗光之上、其余层之下）。
    *
    * 画法与 softGlow 互为镜像：都是一圈圈反解 alpha 的同心线，这里由外向内叠，使累积不透明度
    * 恰好等于 1 − G(t)（G 就是柔光的强度曲线）—— 最外沿 t=1 处为 0（只剩柔光），内沿 t=0 处为 1（实心本体），
    * 中间每 1/8 世界单位一条（24…256 条），相邻亮度差 < 1/255，肉眼看不出台阶。
    * 端帽跟着同一条剖面走：起始端弧的半径与长度同比缩、末端尖三角只缩底边（尖点仍在原长度），
    * 所以两头也是「融进柔光」，不会留下一圈实边。
    */
   private void drawSoftOuterLayer(Bullet b, float rot, float bodyLen, float pulse, float fadeW, float r0,
                                   float cos, float sin) {
      Color c = Tmp.c1.set(this.colors[0]).mul(pulse);
      float rStart = Math.max(0.0F, r0 - fadeW);
      int bands = Mathf.clamp((int)(fadeW * 8.0F), 24, 256);
      float ex = b.x + cos * bodyLen;
      float ey = b.y + sin * bodyLen;
      // 实心芯：羽化带以内先铺满（否则只靠同心线叠出来的内芯会差最后 1/bands 那一档的不透明度）
      if (rStart > 0.05F) {
         Draw.color(c.r, c.g, c.b, c.a);
         Lines.stroke(rStart * 2.0F);
         Lines.lineAngle(b.x, b.y, rot, bodyLen, false);
      }
      for (int k = bands; k >= 1; k--) {
         float t = (float)k / (float)bands;                   // 本条外沿的位置：1 = 最外沿、0 = 内沿
         float tn = (float)(k + 1) / (float)bands;            // 已画好的、更宽那一条
         float ak = fadeAlphaRatio(t);
         float an = k + 1 > bands ? 0.0F : fadeAlphaRatio(tn);
         // 反解本条的不透明度：画完本条后，本条以内（含已画的更宽各条）累积正好 = 该半径处的本体 alpha
         float a = 1.0F - (1.0F - ak) / (1.0F - an);
         if (a <= 0.0012F) {
            continue;
         }
         float hw = rStart + fadeW * t;                       // 本条半宽（= 本条外沿半径）
         Draw.color(c.r, c.g, c.b, Math.min(1.0F, a) * c.a);
         Lines.stroke(hw * 2.0F);
         Lines.lineAngle(b.x, b.y, rot, bodyLen, false);
         float capScl = Mathf.clamp(hw / r0, 0.0F, 1.0F);
         if (this.backLength > 0.01F) {
            Drawf.flameFront(b.x, b.y, this.divisions, rot + 180.0F, this.backLength * capScl, hw);
         }
         if (this.frontLength > 0.01F) {
            // 尖三角：底边跟着本条半宽缩，尖点仍落在 frontLength 的原位置（箭头不会被羽化截短）
            Fill.tri(ex - sin * hw, ey + cos * hw, ex + sin * hw, ey - cos * hw,
               ex + cos * this.frontLength, ey + sin * this.frontLength);
         }
      }
      Draw.reset();
   }

   /**
    * 12/4 射击动态渲染强度的波形（纯函数：同一 timeUnits / seed 必然得到同一系数，便于离线校验）。
    *
    * 为什么是这三个频率：
    *   · 5 Hz、±6%：Mindustry 原生 ContinuousLaserBulletType 的亮度/宽度抖动就是 absin(≈4.8~6 Hz、±10%)，
    *     这一档负责「能量嗡鸣」，是玩家认知里光束该有的高频细颤；
    *   · 1.6 Hz、±9%：渗距是空间量，单靠 5 Hz 在边缘几乎看不出来，这一档才是肉眼能看清的呼吸；
    *   · 0.7 Hz、±5%：慢漂移，避免三档固定比例叠出一条机械重复的波形。
    * 三者叠加后钳在 1±0.22，均值仍为 1 ⇒ 面板「渲染强度」依旧是平均观感。
    * 相位按 (seed & 15) × 7.4 帧取 16 档（5 Hz 一周期约 12.6 帧，相邻 id 差 0.59 个周期），
    * 同屏多根光束不再共用 Time.time 的同一相位（原生那种「整屏一起闪」看起来像掉帧）。
    *
    * @param timeUnits 子弹已存活帧数（b.time；引擎 Time.delta 已按 60fps 归一化）
    * @param seed      子弹 id（每发独立相位）
    */
   public static float dynFactor(float timeUnits, int seed) {
      float x = timeUnits + (float)(seed & 15) * 7.4F;
      float n = 0.06F * Mathf.sin(x, 1.91F, 1.0F)
              + 0.09F * Mathf.sin(x, 5.97F, 1.0F)
              + 0.05F * Mathf.sin(x, 13.64F, 1.0F);
      return Mathf.clamp(1.0F + n, 0.78F, 1.22F);
   }

   /** 带起射包络的动态系数：前 6 帧从 0.85 升到 1（能量建立），之后交给 {@link #dynFactor}。 */
   private float dynScale(Bullet b) {
      float env = Mathf.lerp(0.85F, 1.0F, Mathf.clamp(b.time / 6.0F, 0.0F, 1.0F));
      return dynFactor(b.time, b.id()) * env;
   }

   /** 逐颜色层自绘柔光：每层用【本层颜色】从本层外沿向外连续平滑渗出（见 {@link #softGlow}）。 */
   private void drawColorGlow(Bullet b, float rot, float bodyLen, float osc, float fout, int n, float ri, float dyn) {
      ensureFlags();
      // 12/3 用户要求「先看逐层开关」：① 逐层 [光] 开关（全关 = 整根不发光）
      //   ② lightStroke/lightOpacity 只当宽度/浓度用 ③ 光束短到没有可见段时不画。
      //   面板预览读的是同一组开关与同一组字段，两边口径一致。
      int on = 0;
      for (int i = 0; i < n && i < MAX_LAYERS; i++) {
         if (this.glowOn[i]) {
            on++;
         }
      }
      if (on <= 0) {
         return;
      }
      if (this.lightStroke <= 0.0F || this.lightOpacity <= 0.0F || bodyLen <= 4.0F) {
         return;
      }
      float outerR = (this.width + osc) * fout * this.strokeFrom * 0.5F;
      if (outerR <= 0.5F) {
         return;
      }
      // 12/3(19) 渗光不再按开启层数均分浓度：原先 0.7 被摊成 0.175、再被 (1−v)² 二次衰减，
      //   实测贴边累积只有 0.33，光晕几乎看不见。现在每层贴边浓度就是面板值，向外连续衰减。
      float peak = this.lightOpacity;
      for (int i = 0; i < n && i < MAX_LAYERS; i++) {
         if (!this.glowOn[i]) {
            continue;
         }
         Color layer = this.colors[i];
         if (layer == null) {
            continue;
         }
         float colorFin = n <= 1 ? 0.0F : (float)i / (float)(n - 1);
         float r = (this.width + osc) * fout * Mathf.lerp(this.strokeFrom, this.strokeTo, colorFin) * 0.5F;
         // 12/3 修复「光束越粗、边缘反而一点渗光都没有」：
         //   原来把 lightStroke 当「线光半宽」，渗距 = 半宽 − 本层半径。只要 光晕宽度 ≤ 最外层半径
         //   （宽光束很容易满足：width 100 + strokeFrom 2 → 半径 100 > 默认 40），算出来就是 0/负数，
         //   这一整层被 continue 掉，极端时整根光束边缘没有任何光，正好与「每层都从本层边缘向外渗、
         //   半径越大渗得越远」相反。
         //   现在把「最外层渗距」取「光晕宽度 − 最外层半径」与「光晕宽度的一半」中的较大者：
         //     · 光晕宽度 ≥ 2×最外层半径时 = 原口径，画面与以前完全一致（默认 40 / 半径 20 正好相等）；
         //     · 光晕比光束还窄时不再归零，按光晕宽度的一半向外渗；
         //   每层再按「本层半径 ÷ 最外层半径」等比 ⇒ 半径越大渗得越远，任意光晕宽度下每层都有光。
         float outerSpill = Math.max(this.lightStroke - outerR, this.lightStroke * 0.5F);
         // 12/4 渲染强度 = 淡化速度：整段渗距乘 ri ⇒ 扩散距离 ∝ 强度、淡化速度 ∝ 1/强度；
         //   贴边浓度不变，端帽伸长（spill）自动跟着变，宽度/强度都不会把光柱拉长。
         float extraBase = outerSpill * Mathf.clamp(r / outerR, 0.05F, 1.0F) * ri;
         if (extraBase <= 0.05F) {
            continue;                                     // 仅 光晕宽度≈0 或 本层半径≈0 时跳过
         }
         // 12/4 横向渗距乘动态系数（射击时细颤/呼吸）；端帽轴向伸长仍用 extraBase（静态），
         //   否则光晕一呼吸，箭头和尾部端帽就跟着伸缩，看着像射程在变。
         float extra = extraBase * dyn;
         // 颜色 = 本层颜色本身（只用它的 rgb + 自带 alpha），绝不改成白、绝不进光照缓冲。
         float glowScl = Mathf.lerp(1.0F - (float)i / (float)n, 1.0F, this.pointyScaling);
         softGlow(b.x, b.y, rot, bodyLen, r * 2.0F, this.glowLayers, extra, extraBase, peak, layer,
            this.frontLength * glowScl, this.backLength);
      }
   }

   /** 渗光衰减指数：贴边 1 → 外端 0 的曲线，1.7 与「纯蓝光束」参考图一致（头段陡、尾段平缓）。 */
   private static final float GLOW_GAMMA = 1.7F;

   /**
    * 12/4 渗光的「加速度」：剖面写成 alpha(t) = (1 − t^ACCEL)^GAMMA。
    *   ACCEL &gt; 1 是关键：t=0（贴本体那一圈）的斜率 = 0，光晕从本体亮度**平着起步**再加速淡出；
    *   否则 (1−t)^1.7 在贴边就是最大斜率，本体（平面色）与光晕（立刻下坡）之间出现折线，
    *   肉眼会在交界处看到一条「边界」（马赫带）。t=1 一侧因 GAMMA &gt; 1 本来就是零斜率收尾。
    */
   private static final float GLOW_ACCEL = 1.25F;

   /**
    * 12/3(19) 连续平滑渗光（取代原来 BeamGlow 的「8 条整条叠」）。
    *
    * 目标剖面：alpha(t) = peak × (1 − t)^1.7，t = 0 在本层外沿、t = 1 在渗光末端。
    * 画法：由宽到窄画 steps 条同心全宽线（普通混合，颜色恒为该层色），每条的不透明度按下式反解，
    * 使叠完后的累积不透明度**恰好等于**目标剖面：
    *     a_k = 1 − (1 − T_k) / (1 − T_(k+1))，T_k = peak × (1 − k/steps)^1.7
    * 于是：贴边最浓（≈ peak）、向外单调变淡、末端归零，且步数之间的色阶差 < 1/255×2 —— 肉眼看不出台阶。
    * 全程普通混合、同色叠加，只会让蓝色更浓，不会像光照缓冲那样叠成白。
    *
    * @param outerW 光束本体宽度（渗光从这条边向外扩）
    * @param steps  平滑步数（取 glowLayers，越大越细腻；太小会出台阶）
    * @param extraW 横向向外渗出的总距离（单边，含射击动态系数）
    * @param spillW 端帽沿轴向的伸长基准（单边，静态渗距；两值相等时与旧版逐像素一致）
    * @param peak   贴边不透明度
    * @param tipLen 本层末端尖三角的长度（世界单位，= frontLength × 本层系数）
    * @param backLen 本层起始端半椭圆的长度（世界单位，= backLength）
    */
   private static void softGlow(float x, float y, float rot, float len, float outerW, int steps,
                                float extraW, float spillW, float peak, Color color, float tipLen, float backLen) {
      if (color == null || len <= 0.0F || extraW <= 0.0F || peak <= 0.0F || color.a <= 0.0F) {
         return;
      }
      // 12/5(4) 台阶密度 = 渲染速率：一圈硬边线的步距一旦细到「每圈 alpha < 1/255」，8bit 帧缓冲里
      //   增量不足半级的通道会被直接吃掉（先丢 R/G、只剩 B ⇒ 外段由本色滑成另一种颜色，看着就是「颜色剧变」），
      //   强度越大渗距越长、圈数越多、每圈 alpha 越小，偏色越靠内。所以按 glowLayers 定步数（默认 96，
      //   每圈 alpha 提 2.5 倍以上，步距 ≈0.31 世界单位，仍看不出台阶），与面板预览同一常数。
      int n = Mathf.clamp(Math.max(steps, (int)Math.ceil(Math.max(extraW, spillW) * 0.4F)), 64, 512);
      float p = Math.min(1.0F, peak * color.a);
      float cos = Mathf.cosDeg(rot);
      float sin = Mathf.sinDeg(rot);
      float baseR = outerW * 0.5F;
      float rx = x + cos * len;
      float ry = y + sin * len;
      for (int k = n - 1; k >= 1; k--) {
         float v = (float)k / (float)n;
         float vn = (float)(k + 1) / (float)n;
         float tk = p * (float)Math.pow(1.0F - (float)Math.pow(v, GLOW_ACCEL), GLOW_GAMMA);
         float tn = p * (float)Math.pow(1.0F - (float)Math.pow(Math.min(1.0F, vn), GLOW_ACCEL), GLOW_GAMMA);
         float a = 1.0F - (1.0F - tk) / (1.0F - tn);       // 反解本条的不透明度
         if (a <= 0.0012F) {
            continue;
         }
         // 12/3(31) 渗光要包住两端端头（与面板预览同一套）：原先只画直段，光晕在两端突然截断，
         //   端头只剩本体那一圈硬边、看着像「没渲染」。端帽的伸长量见下面，按平移量算。
         float hw = baseR + extraW * v;                    // 本条渗光的半宽
         // 12/4 修渲染公式：端帽沿轴向的伸长量取「本条渗光向外多出来的距离」spill，
         //   不再用 hw / baseR 这个放大比。那个比在细光束时按 1/半径 发散：
         //   width 1 → baseR 1、光晕 40 → 比值 40，尖端 35 × 40 = 1400 世界单位，
         //   于是「宽度越小、光束越长」，看起来就是一条无限长的光。改成平移量后，伸长最多 = 渗距。
         float spill = spillW * v;
         Draw.color(color.r, color.g, color.b, Math.min(1.0F, a));
         Lines.stroke(hw * 2.0F);
         Lines.lineAngle(x, y, rot, len, false);
         if (tipLen > 0.01F) {
            Fill.tri(rx - sin * hw, ry + cos * hw, rx + sin * hw, ry - cos * hw,
               rx + cos * (tipLen + spill), ry + sin * (tipLen + spill));
         }
         if (backLen > 0.01F) {
            Drawf.flameFront(x, y, 10, rot + 180.0F, backLen + spill, hw);
         }
      }
      // 12/5(5) 收口：上面的反解只覆盖 v ∈ [1/n, 1]，最内侧那 1/n 圈（贴本体那一薄条）没人画，
      //   累积不透明度就停在 T(1/n) = 0.994·p，而本体是不透明的 alpha=1 ⇒ 交界处留下约 0.6% 的台阶
      //   （8bit 下 253 vs 255）。它横贯整根光束、笔直，肉眼就看成「一条极淡的青色细线 / 一道界限」。
      //   这里补最后一圈，使贴边累积正好到 p：解 alpha 使 t1 + a(1−t1) = p ⇒ a = (p − t1)/(1 − t1)。
      float t1 = p * (float)Math.pow(1.0F - (float)Math.pow(1.0F / n, GLOW_ACCEL), GLOW_GAMMA);
      if (p > t1) {
         float aCore = (p - t1) / Math.max(1.0F - t1, 1.0E-4F);
         Draw.color(color.r, color.g, color.b, Math.min(1.0F, aCore));
         Lines.stroke((baseR + extraW / n) * 2.0F);
         Lines.lineAngle(x, y, rot, len, false);
      }
      Draw.reset();
   }

   /** 12/3 光晕/光照全部改为自绘，引擎光照缓冲（会叠成白）彻底关掉。 */
   @Override
   public void drawLight(Bullet b) {
   }

   /**
    * 光柱内渐变：每个色标在自己的「变色半径」范围内、以「比例相对位置」那条线为中心做对称渐变。
    * 线上是终点色，离线的距离按变色半径归一（两侧共用同一条曲线，所以上下两侧同距离处颜色相同），
    * 到变色半径边缘变回该高度处的原层色；范围以外不画，原版光束照旧。
    * 比例相对位置 0 = 上边缘、50 = 中轴、100 = 下边缘；
    * 变色半径 100 = 一直铺到「离渐变线较远的那一侧光束边缘」（整条横截面都变色），0 = 不变色；
    * 无论怎么拖，光带都只在光束轮廓以内（超出的部分根本没有像素可画）。
    * 「受渐变色控制」关掉的层，渐变直接跳过，该层保持自己的颜色。
    * 高度与半径都用当前光束实际尺寸换算，所以光柱变粗变细时整条光带等比缩放（比例不变）。
    * 世界坐标 y 向上：离上边缘 q 处的横向偏移 = radiusMax - q（沿法线）。
    */
   private void drawInnerGradient(Bullet b, float rot, float bodyLen, float outerStroke, float fout, int n, float osc, float pulse,
                                  float fadeW, float r0) {
      ensureStops();
      if (this.stopCount <= 0 || bodyLen < 3.0F || outerStroke < 1.0F) {
         return;
      }

      // 外缘半径 = 最外层色带的半径（width*strokeFrom，与预览 radii[0] 同一口径）
      float radiusMax = outerStroke * Mathf.lerp(this.strokeFrom, this.strokeTo, 0.0F) * 0.5F;
      if (radiusMax < 0.8F) {
         return;
      }
      // 12/3(22) 与渗光同一套思路：不再固定 18 条硬带。
      //   18 条时每条约 2 个世界单位（≈8px），加速度 <1 的曲线在靠近范围边缘时才变完，
      //   最后一条离原层色还差一截 ⇒ 光带边界上看得见一道硬边/台阶。
      //   现在按光柱实际高度加密到「每 0.25 个世界单位一条」（最少 96、最多 512）：
      //   相邻两条的色差 < 1/255×2，且最后一条的中心已经贴到 u≈1、f≈1，自然融回本层色、不留硬边。
      int bands = Mathf.clamp((int)(radiusMax * 8.0F), 96, 512);
      float bandH = radiusMax * 2.0F / bands;
      // 带间重叠改按带高比例（8% + 极小绝对值），只用来盖住浮点接缝，不会像固定 +0.3 那样在大密度下糊掉相邻色
      float bandOverlap = bandH * 1.08F + 0.02F;
      float cos = Mathf.cosDeg(rot);
      float sin = Mathf.sinDeg(rot);
      float cx = b.x + cos * bodyLen * 0.5F;
      float cy = b.y + sin * bodyLen * 0.5F;

      for (int i = 0; i < this.stopCount; i++) {
         BeamGradient.Stop st = this.stops[i];
         // 渐变线离上边缘的距离：0 = 上边缘，2*radiusMax = 下边缘
         float stopQ = Mathf.clamp(st.band, 0.0F, 1.0F) * 2.0F * radiusMax;
         // 12/3 用户要求「渐变范围要包括光束全部、但一定不能超过光束」：
         //   变色半径 100% = 一直铺到「离渐变线较远的那一侧边缘」（不是固定半个光束宽），
         //   所以渐变线偏到 0/15 时也能把整条横截面铺满；再往外本就没有像素，天然不会超出光束。
         float rangeMax = Math.max(stopQ, 2.0F * radiusMax - stopQ);
         float range = Mathf.clamp(st.range, 0.0F, 1.0F) * rangeMax;
         if (range < 0.05F) {
            continue;                                     // 变色半径 0 = 不变色
         }

         for (int k = 0; k < bands; k++) {
            // 带中心离上边缘的距离；最上/最下一条靠带间比例重叠压向光束内侧，
            //   整条光带严格不越过光束轮廓（= ±radiusMax、长度 = 直段），不会探到光束外面。
            float q = (k + 0.5F) * bandH;
            float d = Math.abs(q - stopQ);
            if (d >= range) {
               continue;                                  // 范围以外不动，保留原版光束
            }
            float f = BeamGradient.curve(d / range, st.accel);
            float off = radiusMax - q;
            int layer = this.layerAt(Math.abs(off), n, osc, fout);
            if (layer >= 0 && layer < MAX_LAYERS && !this.gradOn[layer]) {
               continue;                                  // 这一层的「受渐变色控制」关了 → 保持本层原色
            }
            this.baseColor.set(this.colors[layer]).mul(pulse);
            this.mixColor.set(st.color).lerp(this.baseColor, f);
            float offT = off - bandOverlap * 0.5F;
            float offB = off + bandOverlap * 0.5F;
            // 12/5 透明化：渐变带也乘同一条羽化剖面，否则开了渐变的层会在最外沿重新出现实边
            float prof = fadeAlpha(Math.max(Math.abs(offT), Math.abs(offB)), r0, fadeW);
            if (prof >= 0.999F) {
               Draw.color(this.mixColor);
            } else {
               Draw.color(this.mixColor.r, this.mixColor.g, this.mixColor.b, this.mixColor.a * prof);
            }
            // 12/3(30) 渐变 = 主体光束的缩小版：端帽轮廓按「变色半径」等比缩小，
            //   起始端仍是半椭圆（弧形）、末端仍是尖三角，变的只是大小 ⇒ 渐变轮廓与主体轮廓完全一致，
            //   与主体之间恒留 (1 − 变色半径) 的间距（74% ⇒ 贴边留 26%），不再贴着轮廓走、也不再填满箭尖。
            float hx = bodyLen * 0.5F;
            float gradK = Mathf.clamp(st.range, 0.0F, 1.0F);     // 变色半径 = 缩小比例
            // 直段：整条带保持本带颜色
            drawBand(cx, cy, cos, sin, -hx, hx, offT, offB);
            // 两端端帽：末端的尖三角（引擎那根火焰尖）+ 起始端的弧（引擎 backLength 的弧），都缩到 k 倍。
            //   轮廓一律用「最外层」那条（radiusMax / frontLength / backLength），各带只换颜色不换轮廓，
            //   否则逐层取各自的端帽会让渐变的描边在层与层的交界处跳一台阶。
            this.drawCapBand(cx, cy, cos, sin, hx, 1.0F, this.frontLength, false, gradK, radiusMax, offT, offB);
            this.drawCapBand(cx, cy, cos, sin, -hx, -1.0F, this.backLength, true, gradK, radiusMax, offT, offB);
         }
      }
   }

   /** 沿光束轴画一条带：xa..xb 是轴向上的世界坐标偏移，offT/offB 是法向上的上下边界。 */
   private void drawBand(float cx, float cy, float cos, float sin, float xa, float xb, float offT, float offB) {
      capQuad[0] = cx + cos * xa - sin * offT;
      capQuad[1] = cy + sin * xa + cos * offT;
      capQuad[2] = cx + cos * xb - sin * offT;
      capQuad[3] = cy + sin * xb + cos * offT;
      capQuad[4] = cx + cos * xb - sin * offB;
      capQuad[5] = cy + sin * xb + cos * offB;
      capQuad[6] = cx + cos * xa - sin * offB;
      capQuad[7] = cy + sin * xa + cos * offB;
      Fill.poly(capQuad, 8);
   }

   /**
    * 12/3(32) 起始端弧：沿「主体端帽那条折线」等比缩小，而不是理想椭圆。
    *
    * 主体端帽是 Drawf.flameFront 用 divisions 段折线画的：顶点 = (cosθ × backLength, sinθ × radius)，
    * θ 从 −90° 到 +90°，是内接多边形 —— 弧越扁（backLength ≪ radius），两头「削角」越明显。
    * 渐变若用连续椭圆（√(1−r²)），在同样的半径上就比这条折线更圆、更鼓，
    * 看起来就是「整体缩小后弧更弯、像变形」。这里直接按同一组顶点做线性插值，
    * 于是渐变的弧 = 主体弧 × k：每个顶点的圆心角相同、折线段一一对应，弯度逐点一致。
    */
   private final float[] capKnotV = new float[80];
   private final float[] capKnotU = new float[80];
   private int capKnotN;
   private int capKnotSeg = -1;

   /** 按当前 divisions 生成上半段（0°…90°）的折线顶点表：v = sinθ（归一化半高）、u = cosθ（归一化伸出）。 */
   private void ensureCapKnots() {
      int seg = Mathf.clamp(this.divisions + 1, 2, 79);     // 与 Drawf.flameFront 的 round(divisions,2)+1 同口径
      if (this.capKnotSeg == seg) {
         return;
      }
      this.capKnotSeg = seg;
      double step = 180.0 / (double)seg;
      int n = 0;
      for (int i = 0; i <= seg && n < this.capKnotV.length; i++) {
         double deg = -90.0 + step * (double)i;
         if (deg < -1.0E-4) {
            continue;                                      // 只留上半（弧上下对称，|v| 一张表就够）
         }
         double rad = Math.toRadians(deg);
         this.capKnotV[n] = (float)Math.sin(rad);
         this.capKnotU[n] = (float)Math.cos(rad);
         n++;
      }
      this.capKnotN = n;
   }

   /** 弧形端帽在 |v|/vExt = r 处的轴向伸出比例（0…1）：沿主体端帽折线线性插值。 */
   private float capArcFrac(float r) {
      ensureCapKnots();
      float vn = Mathf.clamp(Math.abs(r), 0.0F, 1.0F);
      if (this.capKnotN <= 0) {
         return 0.0F;
      }
      if (vn <= this.capKnotV[0]) {
         return this.capKnotU[0];
      }
      for (int i = 1; i < this.capKnotN; i++) {
         float v = this.capKnotV[i];
         if (vn <= v) {
            float dv = v - this.capKnotV[i - 1];
            float t = dv <= 1.0E-6F ? 1.0F : (vn - this.capKnotV[i - 1]) / dv;
            return this.capKnotU[i - 1] + (this.capKnotU[i] - this.capKnotU[i - 1]) * Mathf.clamp(t, 0.0F, 1.0F);
         }
      }
      return 0.0F;
   }

   /**
    * 12/3(30) 端帽里的渐变：把主体端帽轮廓按「变色半径 k」等比缩小，色带只画在缩小后的轮廓以内。
    *   · 外形完全一致、只是小一圈：起始端 = k × backLength 的弧、末端 = k × frontLength 的尖三角，
    *     横向半高也从 radiusMax 收到 k × radiusMax ⇒ 与主体轮廓之间恒留 (1 − k) 的间距，
    *     既不会贴着轮廓走，也不会把箭尖整块填满；
    *   · 一条带在端帽里就是一个四边形：根部边界沿用直段那条带，外侧两个顶点落在缩小轮廓上，
    *     所以直段与端帽在交界处严丝合缝，端头上也不再是「一条竖直平切」的硬边。
    *
    * @param baseU     端帽根部在轴向的坐标（+hx = 末端、−hx = 起始端）
    * @param dir       +1 = 向 +u 伸出（末端尖三角）、−1 = 向 −u 伸出（起始端弧）
    * @param capLen    主体端帽长度（正数，世界单位）
    * @param arc       true = 半椭圆端帽（起始端）、false = 尖三角端帽（末端）
    * @param k         缩小比例 = 变色半径（0 = 不画、1 = 与主体轮廓同大）
    * @param radiusMax 主体光束外缘半径（世界单位）
    */
   private void drawCapBand(float cx, float cy, float cos, float sin, float baseU, float dir, float capLen,
                            boolean arc, float k, float radiusMax, float offT, float offB) {
      float outLen = capLen * k;
      float vExt = radiusMax * k;
      if (outLen <= 0.05F || vExt <= 0.05F) {
         return;
      }
      float a = Math.max(offT, -vExt);
      float b = Math.min(offB, vExt);
      if (b - a <= 0.002F) {
         return;                                          // 这条带整个落在缩小轮廓以外 → 端帽上不画
      }
      float ua = outLen * (arc ? capArcFrac(a / vExt) : capShape(false, a / vExt));
      float ub = outLen * (arc ? capArcFrac(b / vExt) : capShape(false, b / vExt));
      capQuad[0] = cx + cos * (baseU + dir * ua) - sin * a;
      capQuad[1] = cy + sin * (baseU + dir * ua) + cos * a;
      capQuad[2] = cx + cos * baseU - sin * a;
      capQuad[3] = cy + sin * baseU + cos * a;
      capQuad[4] = cx + cos * baseU - sin * b;
      capQuad[5] = cy + sin * baseU + cos * b;
      capQuad[6] = cx + cos * (baseU + dir * ub) - sin * b;
      capQuad[7] = cy + sin * (baseU + dir * ub) + cos * b;
      Fill.poly(capQuad, 8);
   }

   /**
    * 缩小后的端帽轮廓在 |v| / vExt 处的轴向伸出比例。
    * 尖三角 = 1−|r|（主体就是直线边，精确一致）；
    * 弧形的分支保留理想椭圆 √(1−r²) 作参考，实际绘制已改用 {@link #capArcFrac}（跟随主体折线，弯度一致）。
    */
   private static float capShape(boolean arc, float r) {
      float rr = Mathf.clamp(Math.abs(r), 0.0F, 1.0F);
      return arc ? (float)Math.sqrt(1.0F - rr * rr) : 1.0F - rr;
   }

   /** 某层半径（世界单位，与预览 radii[i] 同口径）。 */
   private float layerRadiusOf(int i, int n, float osc, float fout) {
      float colorFin = n <= 1 ? 0.0F : (float)i / (float)(n - 1);
      return (this.width + osc) * fout * Mathf.lerp(this.strokeFrom, this.strokeTo, colorFin) * 0.5F;
   }

   /** 半径 r 处原版层叠后的「最内层」下标（层宽自外向内递减，取覆盖该半径的最内一层）。 */
   private int layerAt(float r, int n, float osc, float fout) {
      int pick = 0;
      for (int i = 0; i < n; i++) {
         float colorFin = n <= 1 ? 0.0F : (float)i / (float)(n - 1);
         float radius = (this.width + osc) * fout * Mathf.lerp(this.strokeFrom, this.strokeTo, colorFin) * 0.5F;
         if (radius >= r) {
            pick = i;
         } else {
            break;
         }
      }
      return Math.min(pick, n - 1);
   }
}





