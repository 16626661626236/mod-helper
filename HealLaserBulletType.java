package newtest;

import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.struct.IntSet;
import arc.util.Time;
import mindustry.Vars;
import mindustry.core.World;
import mindustry.entities.Lightning;
import mindustry.game.Teams.TeamData;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Unit;
import mindustry.world.blocks.ConstructBlock;

public class HealLaserBulletType extends LaserHitBoxBulletType {
   private static final Rect rect = new Rect();
   private static final Rect hitrect = new Rect();
   private static final Vec2 vec = new Vec2();
   private static final Vec2 seg1 = new Vec2();
   private static final Vec2 seg2 = new Vec2();
   private static final IntSet collidedBlocks = new IntSet();

   @Override
   public void init(Bullet var1) {
      float var2 = this.hitBoxX > 0.0F ? this.hitBoxX : this.length;
      float var3 = var2;
      var1.fdata = this.length;
      collidedBlocks.clear();
      vec.trnsExact(var1.rotation(), var2);
      seg1.set(var1.x, var1.y);
      seg2.set(seg1).add(vec);
      if (this.collidesGround && this.collidesTiles) {
         World.raycastEachNoDiagonalWorld(seg1.x, seg1.y, seg2.x, seg2.y, (var2x, var3x) -> {
            Building var4x = Vars.world.build(var2x, var3x);
            if (var4x != null && var4x.collide(var1) && collidedBlocks.add(var4x.pos())) {
               if (var4x.team == var1.team) {
                  if (!(var4x.block instanceof ConstructBlock) && var4x.healthf() < 1.0F) {
                     this.healBuilding(var1, var4x);
                  }
               } else if (var1.damage > 0.0F) {
                  var4x.collision(var1);
                  this.hit(var1, (float)var2x * 8.0F, (float)var3x * 8.0F);
               }
            }

            return false;
         });
      }

      float var4 = this.hitBoxY > 0.0F ? this.hitBoxY / 2.0F : 3.0F;
      rect.setPosition(var1.x, var1.y).setSize(vec.x, vec.y).normalize().grow(var4 * 2.0F);
      float var5 = var1.x + vec.x;
      float var6 = var1.y + vec.y;

      for (TeamData var8 : Vars.state.teams.present) {
         float var9 = rect.x;
         float var10 = rect.y;
         float var11 = rect.width;
         float var12 = rect.height;
         var8.tree().intersect(var9, var10, var11, var12, var5x -> {
            if (var5x.team == var1.team) {
               if (var5x.healthf() < 1.0F && var5x.hittable()) {
                  var5x.hitbox(hitrect);
                  if (Geometry.raycastRect(var1.x, var1.y, var5, var6, hitrect.grow(var4 * 2.0F)) != null) {
                     this.healUnit(var1, var5x);
                  }
               }
            } else if (var1.damage > 0.0F && var5x.checkTarget(this.collidesAir, this.collidesGround) && var5x.hittable()) {
               var5x.hitbox(hitrect);
               Vec2 var6x = Geometry.raycastRect(var1.x, var1.y, var5, var6, hitrect.grow(var4 * 2.0F));
               if (var6x != null) {
                  var5x.collision(var1, var6x.x, var6x.y);
                  var1.collision(var5x, var6x.x, var6x.y);
               }
            }
         });
      }

      float var17 = var1.rotation();
      if (this.laserEffect != null) {
         this.laserEffect.at(var1.x, var1.y, var17, var2 * 0.75F);
      }

      if (this.lightningSpacing > 0.0F) {
         int var18 = 0;

         for (float var19 = 0.0F; var19 <= var3; var19 += this.lightningSpacing) {
            float var20 = var1.x + Angles.trnsx(var17, var19);
            float var21 = var1.y + Angles.trnsy(var17, var19);
            int var22 = var18++;

            for (int var16 : Mathf.signs) {
               Time.run(
                  this.lightningDelay * (float)var22,
                  () -> {
                     if (var1.isAdded() && var1.type == this) {
                        Lightning.create(
                           var1,
                           this.lightningColor,
                           this.lightningDamage < 0.0F ? this.damage : this.lightningDamage,
                           var20,
                           var21,
                           var17 + (float)(90 * var16) + Mathf.range(this.lightningAngleRand),
                           this.lightningLength
                        );
                     }
                  }
               );
            }
         }
      }
   }

   private void healUnit(Bullet var1, Unit var2) {
      float var3 = (this.healPercent > 0.0F ? this.healPercent / 100.0F * var2.maxHealth() : 0.0F) + this.healAmount;
      var2.heal(var3);
      if (this.healEffect != null) {
         this.healEffect.at(var2.x, var2.y, var2.hitSize() / 2.0F, this.healColor);
      }

      if (this.healSound != null) {
         this.healSound.at(var2, 1.0F + Mathf.range(0.1F), this.healSoundVolume);
      }
   }

   private void healBuilding(Bullet var1, Building var2) {
      float var3 = (this.healPercent > 0.0F ? this.healPercent / 100.0F * var2.maxHealth : 0.0F) + this.healAmount;
      var2.heal(var3);
      if (this.healEffect != null) {
         this.healEffect.at(var2.x, var2.y, 0.0F, this.healColor);
      }

      if (this.healSound != null) {
         this.healSound.at(var2, 1.0F + Mathf.range(0.1F), this.healSoundVolume);
      }
   }
}
