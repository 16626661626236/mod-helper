package newtest;

import mindustry.core.Renderer;
import mindustry.world.blocks.distribution.ItemBridge;
import mindustry.world.blocks.distribution.ItemBridge.ItemBridgeBuild;

/**
 * 几何修正版 ItemBridge（相织布桥底座）。
 * 与 FixedBufferedBridge 同机制，只是保留原生 ItemBridge 而非带缓冲区的子类。
 */
public class FixedItemBridge extends ItemBridge {

   public FixedItemBridge(String name) {
      super(name);
      this.buildType = () -> new FixedBuild();
   }

   @Override
   public void init() {
      super.init();
      this.buildType = () -> new FixedBuild();
   }

   /** 放置预览同样要以碰撞箱中心为锚点（引擎 ItemBridge.drawPlace 漏加 offset）。 */
   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      BridgeGeometry.drawPlaceFixed(this, x, y, rotation);
   }

   public class FixedBuild extends ItemBridgeBuild {
      @Override
      public void draw() {
         float opacity = Renderer.bridgeOpacity;
         Renderer.bridgeOpacity = 0f;
         try {
            super.draw();
         } finally {
            Renderer.bridgeOpacity = opacity;
         }
         BridgeGeometry.drawFixed(FixedItemBridge.this, this, opacity);
      }
   }
}
