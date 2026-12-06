package newtest;

/**
 * 持续激光的类型别名 + 旧 json 兼容壳。
 *
 * 12/3 重做：自造渲染（BeamGlow 光晕 / pulseAmount / 关闭引擎光照）已彻底删除，
 * 渲染统一走父类 {@link GradientLaserBulletType}（逐行复刻原版 ContinuousLaserBulletType.draw），
 * 因此本类不再有任何额外字段与绘制差异：
 *   colors[]        层数与层色（第 1 层最粗=外壳，最后一层最细=内芯），原版行为
 *   strokeFrom/To   层宽从最外到最内的收细比例（原版 2.0 → 0.5）
 *   innerGradient   光柱内渐变（新增；格式见 BeamGradient，空 = 纯原版光束）
 *   length / width / frontLength / backLength / divisions / pointyScaling / oscScl / oscMag / fadeTime
 *   lightStroke / lightOpacity —— 光晕宽度/浓度；光色永远取各层自己的颜色（不再有 lightColor，
 *                                              12/3(17) 已彻底删除引擎 Drawf.light 线光源与白色光色）
 * 判伤沿用 WidthLaserBulletType.applyDamage（碰撞总宽 = width）。
 */
public class CoreLaserBulletType extends WidthLaserBulletType {
   public CoreLaserBulletType() {
   }

   /** 12/5(12) 瞬时激光不靶子化：它一闪即散，没有"持续光柱"可交，保持原绘制路径。 */
   @Override
   protected boolean textureBandMode() {
      return false;
   }
}
