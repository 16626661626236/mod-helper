package newtest;

import arc.util.Log;
import mindustry.type.Liquid;

/**
 * 带光照参数的液体（11/29 四改定稿：亮度 = 灯的功率，浓度隐藏，颜色透明度 50%）。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar 实证）：
 *  - 液体在管道/储液器里的可见颜色只由 color 决定（流体帧贴图纯白），这部分不做任何加工；
 *  - 液体的"光"是另一套：Block.drawLiquidLight 默认 true ⇒ Building.drawLight() 每帧调
 *    drawLiquidLight(liq, visualLiquid)，原版实现是
 *    Drawf.light(x, y, block.size * 30, liquid.lightColor, lightColor.a * amount)
 *    ⇒ 半径写死成"方块尺寸×30 世界单位"（1 格 = 8 单位，即 1×1 方块 ≈ 3.75 格半径），
 *    强度 = lightColor.a，形状永远取自图集里固定的 circle-shadow 贴图，衰减曲线没有任何参数。
 *
 * 字段由引擎按反射从 json 写入（ContentParser readFields）：
 *  - lightMul    亮度（存盘口径 1.0 = 16 格，可大于 1，不封顶）：既是照亮半径，也是颜色从“无光的黑”到“满色”的程度
 *  - lightAlpha  颜色透明度（0..1，UI 0..100%，默认 0.5）：数值越大越透明 —— 只去掉光色里的"颜色"成分，
 *                与光照强度 / 亮度 / 照亮范围无关（颜色量 = 1 − 它，alpha 不受它影响）
 *  - lightChroma 颜色浓度（0..1，默认 1 = 纯颜色）：UI 已隐藏，仅保留旧 json 兼容
 *  - lightStart / lightSpeed / lightAccel 衰减三项：已并入亮度，字段仍被解析（旧 json 不报错）但不再参与绘制
 * 调色顺序：先把主体色按浓度推到"纯颜色"，再按亮度整体乘暗（黑 → 满色，不加白）——
 * 亮度同时决定照亮半径（R = 亮度 × 16 格），与原版灯的观感一致。
 *
 * lightColor.a 固定 0：关掉原版那层固定 3.75 格、固定曲线的光晕（见 init），
 * 整层发光只由 LumLight 在光照合成之后画的那张纯色贴图决定，所以参数改了什么就真的看到什么。
 */
public class LumLiquid extends Liquid {
   /** 亮度：UI 显示为「格」（1.0 = 16 格）。0 = 纯黑不发光；1 = 该纯颜色满色 + 照亮 16 格；大于 1 只加半径、颜色不再变亮。 */
   public float lightMul = 0.5f;
   /** 颜色浓度（0..1）：默认 1 = 纯颜色（UI 隐藏，保留旧 json 兼容）。 */
   public float lightChroma = 1f;
   /** 颜色透明度（0..1）：越大越透明（0 = 满色，1 = 颜色成分归零、只剩同亮度中性光）；颜色量 = 1 − 它，
 *  只决定颜色这一成分，不影响 alpha / 亮度 / 半径；默认 0.5。 */
   public float lightAlpha = 0.5f;
   /** 旧口径残留：衰减起点（格），已并入亮度，不再参与绘制。 */
   public float lightStart = 0f;
   /** 旧口径残留：衰减速度，已并入亮度，不再参与绘制。 */
   public float lightSpeed = 0f;
   /** 旧口径残留：衰减加速度，已并入亮度，不再参与绘制。 */
   public float lightAccel = 0f;

   /** 用户填的主体色（未经浓度/亮度处理），重复 init 时从这里重算，不会越调越偏。 */
   private float baseR, baseG, baseB;
   private boolean baseDone = false;

   public LumLiquid(String name) {
      super(name);
   }

   /**
    * 调色归一到统一口径：浓度 → 纯颜色，亮度 → 在纯颜色上往白推，结果写回 lightColor；
    * alpha 固定 0（关掉原版固定半径/固定曲线的光晕，否则参数怎么设都会被那圈光盖住）。
    * 纯黑（没有设过光色）保持不发光。原色先存一份，重复 init 不会叠加。
    * 启动时打一行日志：运行时真正读到的参数 + 半径，用来核对"改了值有没有进游戏"。
    */
   @Override
   public void init() {
      super.init();
      if (!baseDone) {
         baseR = lightColor.r;
         baseG = lightColor.g;
         baseB = lightColor.b;
         baseDone = true;
      }
      // 原版光晕必须关掉：Building.drawLiquidLight 写死 radius = size*30、贴图固定，只有 alpha 可调。
      // 只要它还亮着，无论参数怎么设，3.75 格内都有一圈固定形状的淡光，看起来就是"没生效"。
      lightColor.a = 0f;
      if (baseR + baseG + baseB < 0.004f) {
         return;
      }
      LumLight.grade(lightColor, baseR, baseG, baseB, lightMul, lightChroma);
      float R = LumLight.tiles(this);
      Log.info("[LumLight] liquid=@  mul=@ (@格) chroma=@ alpha=@  (衰减三项已并入亮度: @/@/@)  =>  color=@  R=@ 格 (1x1)",
         name, lightMul, R, lightChroma, lightAlpha, lightStart, lightSpeed, lightAccel,
         lightColor.toString(), R);
   }
}
