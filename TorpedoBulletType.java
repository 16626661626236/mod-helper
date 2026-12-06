package newtest;

import mindustry.entities.bullet.MissileBulletType;
import mindustry.gen.Bullet;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.Floor;

/**
 * 鱼雷（追踪 / 水下 · 潜螺）：MissileBulletType 的特化子类，实现原本未实现的行为——
 * 「只能在液体中存在」且「碰到陆地类方块会碰撞销毁」：
 *   - underwater=true      → 水下渲染（引擎仅用此标记做水下绘制，不限制活动范围，故需本类补逻辑）
 *   - collideTerrain=true  → 实体陆地方块由引擎 collideTerrain 负责碰撞销毁（带伤害）
 *   - update() 中：所在 tile 为液体则正常更新；为实体陆地则交给 collideTerrain 碰撞；
 *     其余（空气中 / 非液体非实体）立即销毁，即"只能在液体中存在"。
 * 伤害 / 速度 / 追踪 / 溅射等数值由 JSON 预设注入，构造仅设行为开关，避免与编辑器预设冲突。
 */
public class TorpedoBulletType extends MissileBulletType {
   public TorpedoBulletType() {
      super(1.0F, 1.0F, "missile");
      this.underwater = true;       // 水下渲染
      this.collideTerrain = true;   // 碰到陆地类方块会碰撞销毁
   }

   @Override
   public void update(Bullet b) {
      Tile tile = b.tileOn();
      Floor floor = tile == null ? null : tile.floor();
      if (floor != null && floor.isLiquid) {
         super.update(b);            // 液体中：正常更新（追踪 / 移动 / 尾迹 / 碰撞）
      } else if (tile != null && tile.solid()) {
         super.update(b);            // 实体陆地：交给 collideTerrain 碰撞销毁（带伤害）
      } else {
         b.remove();                 // 离开液体且非实体（空气中）：仅液体中存在 → 消亡
      }
   }
}
