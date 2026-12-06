package newtest;

import mindustry.world.blocks.liquid.Conduit;

/**
 * 光照参数版水导管（11/28，11/29 改为薄子类）。
 *
 * 与引擎 Conduit 功能完全一致（自动拼接、交叉换 junction、跨格换 bridge、漏液 leaks、
 * 管内平滑 smoothLiquid 全部继承）。液体光的参数（亮度 / 浓度 / 衰减三项）由 LumLiquid 承载，
 * 由 LumLight 统一在 Trigger.postDraw 里按"所有装着该液体的方块"发这一束纯色光 ——
 * 不再依赖某个方块类重写 drawLiquidLight，所以本类不需要再写 Build 内部类。
 */
public class LumConduit extends Conduit {
   public LumConduit(String name) {
      super(name);
   }
}
