package newtest;

import mindustry.world.blocks.liquid.LiquidRouter;

/**
 * 光照参数版储液器（11/28，11/29 改为薄子类）。
 *
 * 与引擎 LiquidRouter（储液器 / 储液罐 / 液体路由器同为一个引擎类）功能完全一致：
 * 运输/接受逻辑、liquidPadding、图标槽位全部继承。液体光由 LumLiquid 承载、
 * LumLight 统一按"所有装着该液体的方块"发这一束纯色光，本类不再重写 drawLiquidLight。
 */
public class LumTank extends LiquidRouter {
   public LumTank(String name) {
      super(name);
   }
}
