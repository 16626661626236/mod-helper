package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Point2;
import arc.util.Time;
import mindustry.Vars;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;
import mindustry.core.Renderer;
import mindustry.graphics.Lod;
import mindustry.mod.ClassMap;
import mindustry.world.Tile;
import mindustry.world.blocks.distribution.ItemBridge;
import mindustry.world.blocks.distribution.ItemBridge.ItemBridgeBuild;

/**
 * 11/12 传送带桥几何修正（游玩时真实渲染生效，不是编辑器预览补丁）。
 *
 * 引擎实证（CFR 反编译 Mindustry.jar v160.5）：
 *  - Tile.worldx() = x * 8，不含 Block.offset；Tile.drawx() = block().offset + worldx()。
 *  - Block.offset = ((size + 1) % 2 * 8) / 2：奇数 size 为 0，偶数 size 为 4。
 *  - Building.x/y = tile.drawx()/drawy()，即「碰撞箱中心」。
 *  - ItemBridgeBuild.draw() 画桥身时起点用 this.x/this.y（含 offset），
 *    终点却用 other.worldx()/other.worldy()（不含 offset）：
 *      Tmp.v1.set(this.x, this.y).sub(other.worldx(), other.worldy())...
 *      Lines.line(bridgeRegion, this.x + v1.x, this.y + v1.y,
 *                 other.worldx() - v1.x, other.worldy() - v1.y, false);
 *    原版桥都是 1x1（offset=0）所以看不出来；一旦把 size 改成偶数（2x2），
 *    终点比真实中心少 4px，桥身就会「反常地朝一侧倾斜」。
 *
 * 修复：以 other.drawx()/drawy() 作为终点，两端都锚定在方块碰撞箱中心。
 * 同时替换 ClassMap 里的 ItemBridge / BufferedItemBridge，让所有 mod 内容
 * （含已有旧内容，type 不用改）自动走修正版方块类。
 */
public final class BridgeGeometry {

   private BridgeGeometry() {}

   /**
    * 由 mod 主类在 loadContent() 阶段反射/直接调用。
    * Mods.loadContent() 先跑完所有 mod.main.loadContent()，之后才 ContentParser.parse()，
    * 所以这里替换 ClassMap 一定赶得上内容解析。put 幂等，多 main 同时注册无副作用。
    */
   public static void install() {
      ClassMap.classes.put("BufferedItemBridge", FixedBufferedBridge.class);
      ClassMap.classes.put("ItemBridge", FixedItemBridge.class);
      // 11/12：相织布水导管桥（LiquidBridge，继承 ItemBridge）并入「多贴图（合成层）编辑器」——
      // 与相织布桥(ItemBridge)→FixedItemBridge 同路：把方块类型简单名映射到 newtest 的动画类，
      // 使 mod 内容（liquid-bridge.json，type=LiquidBridge）在游玩加载时即走 AnimLiquidBridge，
      // 拥有多贴图分层动画（与编辑器预览同源）。AnimLiquidBridge 用 String name 构造器，
      // 引擎 ContentParser 经该构造器实例化（同 FixedItemBridge 已验证）。
      ClassMap.classes.put("LiquidBridge", AnimLiquidBridge.class);
   }

   /**
    * 纯函数：按引擎原逻辑把桥身两端各内缩 4px，避免盖住端头贴图。
    * 返回 [x1, y1, x2, y2]。抽成纯函数便于离线探针验证几何，不依赖渲染环境。
    */
   public static float[] lineEndpoints(float sx, float sy, float ex, float ey) {
      float dx = sx - ex;
      float dy = sy - ey;
      float len = (float)Math.sqrt(dx * dx + dy * dy);
      if (len < 0.0001f) return new float[]{sx, sy, ex, ey};
      // 等价于 Tmp.v1.set(sx,sy).sub(ex,ey).setLength(4).scl(-1)
      float ox = -dx / len * 4f;
      float oy = -dy / len * 4f;
      return new float[]{sx + ox, sy + oy, ex - ox, ey - oy};
   }

   /**
    * 以碰撞箱中心为两端锚点重画桥的装饰层（端头 + 桥身 + 箭头）。
    * 调用前请把 Renderer.bridgeOpacity 临时置 0 再 super.draw()，
    * 这样原生 draw() 只画方块主体、跳过那条用 worldx() 的歪斜桥身。
    *
    * @param block   当前桥方块（FixedItemBridge / FixedBufferedBridge 实例）
    * @param build   当前建筑的 ItemBridgeBuild 子类实例
    * @param opacity 调用前保存的原始 Renderer.bridgeOpacity
    */
   public static void drawFixed(ItemBridge block, ItemBridgeBuild build, float opacity) {
      if (Mathf.zero(opacity)) return;
      Tile other = Vars.world.tile(build.link);
      if (other == null || !block.linkValid(build.tile, other)) return;

      // 关键修正：终点用 drawx/drawy（含 Block.offset = 碰撞箱中心），不再是 worldx/worldy。
      float ex = other.drawx();
      float ey = other.drawy();
      byte i = build.relativeTo(other.x, other.y);

      if (block.pulse) {
         Draw.color(Color.white, Color.black, Mathf.absin(Time.time, 6f, 0.07f));
      }
      float warmup = block.hasPower ? build.warmup : 1f;
      Draw.z(70f);
      Draw.alpha((block.fadeIn ? Math.max(warmup, 0.25f) : 1f) * opacity);

      Draw.rect(block.endRegion, build.x, build.y, i * 90 + 90);
      Draw.rect(block.endRegion, ex, ey, i * 90 + 270);

      Lines.stroke(block.bridgeWidth);
      float[] ends = lineEndpoints(build.x, build.y, ex, ey);
      Lines.line(block.bridgeRegion, ends[0], ends[1], ends[2], ends[3], false);

      Draw.color();
      if (Lod.l1) {
         // 两端同类型同 size 时 offset 相消，中心距 = tile 差 * 8，与原版 dist 公式一致。
         int dist = Math.max(Math.abs(other.x - build.tile.x), Math.abs(other.y - build.tile.y)) - 1;
         int arrows = (int)(dist * 8f / block.arrowSpacing);
         int dx = Geometry.d4x(i);
         int dy = Geometry.d4y(i);
         for (int a = 0; a < arrows; a++) {
            Draw.alpha(Mathf.absin((float)a - build.time / block.arrowTimeScl,
               block.arrowPeriod, 1f) * warmup * opacity * Lod.alpha1);
            Draw.rect(block.arrowRegion,
               build.x + dx * (4f + a * block.arrowSpacing + block.arrowOffset),
               build.y + dy * (4f + a * block.arrowSpacing + block.arrowOffset),
               i * 90f);
         }
      }
      Draw.reset();
   }

   /**
    * 放置预览几何（纯函数，可离线验证，不依赖 GL / Vars）。
    *
    * 引擎实证：ItemBridge.drawPlace() 是覆写方法，祖父类 Block.drawPlace() 用的是
    *   drawOverlay(x*8 + offset, y*8 + offset)，BuildPlan.drawx() 也含 offset，
    * 但 ItemBridge 自己那一段全写成 x*8 / link.x*8，完全没加 offset：
    *   4 条 Drawf.dashLine(x*8 + d4*6, ..., x*8 + d4*range*8)
    *   Lines.rect((x+link.x)/2*8 - w/2, ..., w, h)   ← 黄色框中心缺 offset
    *   Draw.rect("bridge-arrow", link.x*8 + d4(rot).x*8, ...) ← 箭头画在起点外侧一格
    * size=2 时 offset=4（半格），所以黄色框整体偏向起点，箭头也挤在起点一侧。
    *
    * 修正：起点 / 终点都取各自碰撞箱中心；框与箭头严格置于两端中点，
    * 使预览两侧对等。size=1 时 offset=0，本函数与原版逐值相同，不产生回归。
    *
    * @return [cx, cy, ox, oy, mx, my, rx, ry, rw, rh, ax, ay]
    *         (起点中心 / 终点中心 / 两端中点 / 黄框 x,y,w,h / 箭头位置)
    */
   public static float[] previewGeometry(int x, int y, int linkX, int linkY,
                                        float offset, float linkOffset, int size) {
      float cx = x * 8f + offset;
      float cy = y * 8f + offset;
      float ox = linkX * 8f + linkOffset;
      float oy = linkY * 8f + linkOffset;
      float mx = (cx + ox) / 2f;
      float my = (cy + oy) / 2f;
      // 框宽沿用原版「两端间距内缩一格」的相对关系，但改用真实中心距，
      // 这样即使两端 size 不同也能保持两侧对等。
      float rw = linkX == x ? 8f : Math.max(8f, Math.abs(ox - cx) - 8f);
      float rh = linkY == y ? 8f : Math.max(8f, Math.abs(oy - cy) - 8f);
      return new float[]{
         cx, cy, ox, oy, mx, my,
         mx - rw / 2f, my - rh / 2f, rw, rh,
         mx, my
      };
   }

   /**
    * 以碰撞箱中心重画搭桥放置预览。
    *
    * 刻意不调用 super.drawPlace()：父类会用错误的 x*8 坐标把虚线 / 黄框 / 箭头
    * 再画一遍，造成重影。这里直接复刻祖父类 Block.drawPlace() 的两行
    * （drawPotentialLinks + 带 offset 的 drawOverlay），再画修正版装饰。
    */
   public static void drawPlaceFixed(ItemBridge block, int x, int y, int rotation) {
      // 等价 Block.drawPlace()：祖父类本来就带 offset，保持原样。
      block.drawPotentialLinks(x, y);
      block.drawOverlay(x * 8f + block.offset, y * 8f + block.offset, rotation);

      Tile link = block.findLink(x, y);
      float cx = x * 8f + block.offset;
      float cy = y * 8f + block.offset;
      // 探测虚线：从方块边缘出发，全部以中心为锚点（size=1 时 edge=6，与原版一致）。
      float edge = block.size * 8f / 2f + 2f;
      for (int i = 0; i < 4; i++) {
         Point2 d = Geometry.d4[i];
         Drawf.dashLine(Pal.placing,
            cx + d.x * edge, cy + d.y * edge,
            cx + d.x * block.range * 8f, cy + d.y * block.range * 8f);
      }
      Draw.reset();
      Draw.color(Pal.placing);
      Lines.stroke(1f);

      if (link != null && Math.abs(link.x - x) + Math.abs(link.y - y) > 1) {
         float linkOffset = link.block() == null ? block.offset : link.block().offset;
         float[] g = previewGeometry(x, y, link.x, link.y, block.offset, linkOffset, block.size);
         Lines.rect(g[6], g[7], g[8], g[9]);
         // 引擎原版把箭头画在 link 外侧一格（偏向起点），这里放到起点与终点的正中间。
         Draw.rect((String)"bridge-arrow", g[10], g[11], link.absoluteRelativeTo(x, y) * 90f);
      }
      Draw.reset();
   }
}
