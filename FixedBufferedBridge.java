package newtest;

import mindustry.core.Renderer;
import mindustry.world.blocks.distribution.BufferedItemBridge;
import mindustry.world.blocks.distribution.BufferedItemBridge.BufferedItemBridgeBuild;

/**
 * 几何修正版 BufferedItemBridge（普通传送带桥 / 编辑器「传送带桥」按钮所用类型）。
 *
 * 只替换建筑 draw()，其余运输 / 缓冲 / 配置 / 连线逻辑全部继承原生实现。
 * 由 BridgeGeometry.install() 注册进 ClassMap，内容 JSON 的 type 不需要改。
 */
public class FixedBufferedBridge extends BufferedItemBridge {

   public FixedBufferedBridge(String name) {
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

   public class FixedBuild extends BufferedItemBridgeBuild {
      @Override
      public void draw() {
         float opacity = Renderer.bridgeOpacity;
         // ItemBridgeBuild.draw() 在 bridgeOpacity==0 时画完方块主体就 return，
         // 正好跳过那条用 other.worldx() 画出来的歪斜桥身。
         Renderer.bridgeOpacity = 0f;
         try {
            super.draw();
         } finally {
            Renderer.bridgeOpacity = opacity;
         }
         BridgeGeometry.drawFixed(FixedBufferedBridge.this, this, opacity);
      }
   }
}
