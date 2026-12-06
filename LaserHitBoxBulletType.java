package newtest;

import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Intersector;
import arc.math.geom.Point2;
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.struct.IntSet;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.pooling.Pool;
import mindustry.Vars;
import mindustry.core.World;
import mindustry.entities.Damage;
import mindustry.entities.Lightning;
import mindustry.entities.Units;
import mindustry.entities.Damage.Collided;
import mindustry.entities.bullet.LaserBulletType;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Unit;
import mindustry.world.Tile;

/**
 * 瞬时激光 + 可编辑碰撞箱。
 *
 * 12/3：父类从原版 LaserBulletType 改为 newtest.CoreLaserShotBulletType。
 * 原来的继承链（HealLaserBulletType → LaserHitBoxBulletType → LaserBulletType）绕过了自绘类，
 * 仍然执行原版 LaserBulletType.draw() L107 的 `Lines.lineAngle(b.x, b.y, b.rotation(), baseLen)`：
 * 这一笔既不设颜色也不设线宽，用的是上一笔 Draw 残留状态 ⇒ 一条颜色/粗细都不可编辑的光束，
 * 通常就是白色（Draw 默认色）而且可能极粗（残留 stroke）。这是「治疗射线/自定义碰撞激光出现白杠」的根因。
 * 现在绘制走 CoreLaserShotBulletType 的整段自绘，碰撞逻辑仍用本类的 collideLine（hitBoxX / hitBoxY）。
 */
public class LaserHitBoxBulletType extends CoreLaserShotBulletType {
   public float hitBoxX;
   public float hitBoxY;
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
   public void init(Bullet var1) {
      float var2 = this.collideLaser(var1, this.length, this.largeHit, this.laserAbsorb, this.pierceCap);
      float var3 = var1.rotation();
      if (this.laserEffect != null) {
         this.laserEffect.at(var1.x, var1.y, var3, var2 * 0.75F);
      }

      if (this.lightningSpacing > 0.0F) {
         int var4 = 0;

         for (float var5 = 0.0F; var5 <= var2; var5 += this.lightningSpacing) {
            float var6 = var1.x + Angles.trnsx(var3, var5);
            float var7 = var1.y + Angles.trnsy(var3, var5);
            int var8 = var4++;

            for (int var12 : Mathf.signs) {
               Time.run(this.lightningDelay * (float)var8, () -> this.lightning(var1, var6, var7, var3, var12));
            }
         }
      }
   }

   private void lightning(Bullet var1, float var2, float var3, float var4, int var5) {
      if (var1.isAdded() && var1.type == this) {
         Lightning.create(
            var1,
            this.lightningColor,
            this.lightningDamage < 0.0F ? this.damage : this.lightningDamage,
            var2,
            var3,
            var4 + (float)(90 * var5) + Mathf.range(this.lightningAngleRand),
            this.lightningLength
         );
      }
   }

   private float collideLaser(Bullet var1, float var2, boolean var3, boolean var4, int var5) {
      float var6 = this.hitBoxX > 0.0F ? this.hitBoxX : var2;
      float var7 = Damage.findPierceLength(var1, var5, var4, var6);
      this.collideLine(var1, var1.team, var1.x, var1.y, var1.rotation(), var7, var3, var4, var5);
      var1.fdata = var2;
      return var7;
   }

   private void collideLine(Bullet var1, Team var2, float var3, float var4, float var5, float var6, boolean var7, boolean var8, int var9) {
      var6 = Damage.findLength(var1, var6, var8, var9);
      collidedBlocks.clear();
      vec.trnsExact(var5, var6);
      if (var1.type.collidesGround && var1.type.collidesTiles) {
         seg1.set(var3, var4);
         seg2.set(seg1).add(vec);
         World.raycastEachNoDiagonalWorld(seg1.x, seg1.y, seg2.x, seg2.y, (var3x, var4x) -> raycaster(var1, var2, var8, var3x, var4x));
      }

      float var10 = this.hitBoxY > 0.0F ? this.hitBoxY / 2.0F : 3.0F;
      rect.setPosition(var3, var4).setSize(vec.x, vec.y).normalize().grow(var10 * 2.0F);
      float var11 = var3 + vec.x;
      float var12 = var4 + vec.y;
      Units.nearbyEnemies(var2, rect, var6x -> unitHits(var1, var3, var4, var11, var12, var10, var6x));
      collided.sort(var1x -> var1.dst2(var1x.x, var1x.y));
      collided.each(var3x -> applyCollided(var1, var9, new int[]{0}, var2, var3x));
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
         if (var4.target instanceof Unit var5) {
            var5.collision(var0, var4.x, var4.y);
            var0.collision(var5, var4.x, var4.y);
            var2[0]++;
         } else if (var4.target instanceof Building var7) {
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
