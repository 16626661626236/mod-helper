package newtest;

import arc.math.geom.Geometry;
import arc.math.geom.Intersector;
import arc.math.geom.Point2;
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.struct.IntSet;
import arc.struct.Seq;
import arc.util.Tmp;
import arc.util.pooling.Pool;
import mindustry.Vars;
import mindustry.core.World;
import mindustry.entities.Damage;
import mindustry.entities.Damage.Collided;
import mindustry.entities.Units;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Unit;
import mindustry.world.Tile;

/**
 * 12/2 用户要求「让宽度碰撞箱有意义」——只有判伤这一件事，渲染已全部交还父类。
 *
 * 12/3 重做：之前那套自造光束渲染（自绘光晕 BeamGlow / pulseAmount 乘亮 / 关闭引擎光照）
 * 已从本类彻底删除，改由父类 {@link GradientLaserBulletType} 逐行复刻原版
 * ContinuousLaserBulletType.draw 的几何，只额外支持 innerGradient 光柱内渐变
 * 与逐层自绘光芒（colorGlow / lightStroke / lightOpacity，光色取各层自己的颜色，不走引擎光照缓冲）。
 *
 * 判伤部分保持不变：
 * 引擎 ContinuousBulletType.applyDamage() 调 Damage.collideLine()，
 * 而 Damage.collideLine() 里 `float expand = 3.0f;` 是写死的常量 ⇒ 判伤总宽恒为 6 世界单位，
 * 面板的 width 只参与绘制，完全不影响命中。
 *
 * 做法照工程里已有的 LaserHitBoxBulletType：把整段 collideLine 抄一份，唯一改动是
 * expand = width / 2（碰撞总宽 = 面板「弹宽(形状)」的 width）。其余逐行与引擎一致：
 *   · findLength（laserAbsorb 时按吸收墙截断）、pierceCap、largeHit
 *   · 方块：World.raycastEachNoDiagonalWorld + 非 large 时的四邻域绕射、collidedBlocks 去重
 *   · 单位：Units.nearbyEnemies + Geometry.raycastRect，按距离排序后逐个结算
 * 伤害节奏不变：仍由 ContinuousBulletType.update() 每 damageInterval 帧调一次 applyDamage()。
 */
public class WidthLaserBulletType extends GradientLaserBulletType {

   /**
    * 12/5(12) 持续光束 = 靶子 + 贴图光效。靶子只负责让弹药正常用（判伤、射程、生命周期），
    * 不出任何色片；外观交给 {@link BeamTextureGlow} 的贴图带。类型级决定，弹药 json 不用加任何键。
    */
   @Override
   protected boolean textureBandMode() {
      return true;
   }

   private static final Rect rect = new Rect();
   private static final Rect hitrect = new Rect();
   private static final Vec2 vec = new Vec2();
   private static final Vec2 seg1 = new Vec2();
   private static final Vec2 seg2 = new Vec2();
   private static final IntSet collidedBlocks = new IntSet();
   private static final Seq<Collided> collided = new Seq<>();
   private static final Pool<Collided> collidePool = new Pool<Collided>() {
      protected Collided newObject() {
         return new Collided();
      }
   };

   @Override
   public void applyDamage(Bullet var1) {
      float var2 = var1.damage;
      if (this.timescaleDamage && var1.owner instanceof Building) {
         var1.damage *= ((Building)var1.owner).timeScale();
      }

      // 与原版唯一区别：判伤半宽取 width/2（下限 0.5，避免把 width 填 0 后彻底打不中）
      this.collideLine(var1, var1.team, var1.x, var1.y, var1.rotation(), this.currentLength(var1), Math.max(this.width * 0.5F, 0.5F));
      var1.damage = var2;
   }

   private void collideLine(Bullet var1, Team var2, float var3, float var4, float var5, float var6, float var7) {
      var6 = Damage.findLength(var1, var6, this.laserAbsorb, this.pierceCap);
      var1.fdata = var6;
      collidedBlocks.clear();
      vec.trnsExact(var5, var6);
      if (var1.type.collidesGround && var1.type.collidesTiles) {
         seg1.set(var3, var4);
         seg2.set(seg1).add(vec);
         World.raycastEachNoDiagonalWorld(seg1.x, seg1.y, seg2.x, seg2.y, (var8, var9) -> raycaster(var1, var2, this.largeHit, var8, var9));
      }

      rect.setPosition(var3, var4).setSize(vec.x, vec.y).normalize().grow(var7 * 2.0F);
      float var10 = var3 + vec.x;
      float var11 = var4 + vec.y;
      Units.nearbyEnemies(var2, rect, var12 -> unitHits(var1, var3, var4, var10, var11, var7, var12));
      int[] var13 = new int[]{0};
      collided.sort(var14 -> var1.dst2(var14.x, var14.y));
      collided.each(var15 -> applyCollided(var1, this.pierceCap, var13, var2, var15));
      collidePool.freeAll(collided);
      collided.clear();
   }

   private static boolean raycaster(Bullet var0, Team var1, boolean var2, int var3, int var4) {
      Building var5 = Vars.world.build(var3, var4);
      if (var5 != null && var5.collide(var0) && var0.checkUnderBuild(var5, (float)var3 * 8.0F, (float)var4 * 8.0F)) {
         boolean var6 = var5.team != var1 ? var5.collide(var0) : var0.type.testCollision(var0, var5);
         if (var6 && collidedBlocks.add(var5.pos())) {
            collided.add(collidePool.obtain().set((float)var3 * 8.0F, (float)var4 * 8.0F, var5));

            for (Point2 var10 : Geometry.d4) {
               Tile var11 = Vars.world.tile(var10.x + var3, var10.y + var4);
               if (var11 != null && (var2 || Intersector.intersectSegmentRectangle(seg1, seg2, var11.getBounds(Tmp.r1)))) {
                  Building var12 = var11.build;
                  if (var12 != null && var0.checkUnderBuild(var12, (float)var3 * 8.0F, (float)var4 * 8.0F) && collidedBlocks.add(var12.pos())) {
                     collided.add(collidePool.obtain().set((float)(var10.x + var3) * 8.0F, (float)(var10.y + var4) * 8.0F, var12));
                  }
               }
            }
         }
      }

      return false;
   }

   private static void unitHits(Bullet var0, float var1, float var2, float var3, float var4, float var5, Unit var6) {
      if (var6.checkTarget(var0.type.collidesAir, var0.type.collidesGround) && var6.hittable()) {
         var6.hitbox(hitrect);
         Vec2 var7 = Geometry.raycastRect(var1, var2, var3, var4, hitrect.grow(var5 * 2.0F));
         if (var7 != null) {
            collided.add(collidePool.obtain().set(var7.x, var7.y, var6));
         }
      }
   }

   private static void applyCollided(Bullet var0, int var1, int[] var2, Team var3, Collided var4) {
      if (var0.damage > 0.0F && (var1 <= 0 || var2[0] < var1)) {
         if (var4.target instanceof Unit) {
            Unit var5 = (Unit)var4.target;
            var5.collision(var0, var4.x, var4.y);
            var0.collision(var5, var4.x, var4.y);
            var2[0]++;
         } else if (var4.target instanceof Building) {
            Building var7 = (Building)var4.target;
            float var6 = var7.health;
            if (var7.team != var3 && var7.collide(var0)) {
               var7.collision(var0);
               var0.type.hit(var0, var4.x, var4.y);
               var2[0]++;
            }

            if (var0.type.testCollision(var0, var7)) {
               var0.type.hitTile(var0, var7, var4.x, var4.y, var6, false);
            }
         }
      }
   }
}
