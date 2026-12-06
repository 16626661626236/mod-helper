package newtest;

import mindustry.entities.units.WeaponMount;
import mindustry.gen.Unit;
import mindustry.type.Weapon;

/**
 * 11/25「持续时间只受单位开火控制」的运行时实现（用户要求：勾上后与弹药寿命没有任何关系）。
 *
 * 为什么引擎自带开关不够（源码实证，不是注释）：
 *   mindustry.type.Weapon.update 334-338 只有 {@code alwaysContinuous && mount.shoot} 时才
 *   {@code mount.bullet.time = lifetime*optimalLifeFract*warmup} 并 {@code keepAlive = true}；
 *   停火后不再钉时间，gen/Bullet.update 1118-1125 继续 {@code time += delta}，到 lifetime 才 remove()。
 *   结果：开火期间光束不灭，但停火后还要按弹药 lifetime 淡出一段 —— 时长依旧挂在弹药寿命上。
 *
 * 这套做法（与弹药 lifetime / optimalLifeFract / fadeTime 全部解耦）：
 *   · alwaysContinuous = true：开火期间光束每帧被钉在 time≈0 并 keepAlive，存在多久由开火命令决定；
 *   · 本帧没有开火命令（mount.shoot == false）时，直接把存活光束 time 置到 lifetime 并清 keepAlive，
 *     Bullet.update 当帧走到 {@code time >= lifetime} 立即 remove() —— 停火即收，不看弹药寿命；
 *   · 弹药 lifetime <= 0 时引擎每帧都会判「time>=lifetime」收掉光束（钉在 0 也等于到寿），
 *     这里把该光束实例的 lifetime 抬到 1 帧，保证「一直开火一直有射线」。
 *
 * 只在武器节点写 {@code "type": "newtest.HoldBeamWeapon"}（见 AmmoEditorUI.overlayWeapon /
 * ModMaker.ensureHoldBeamWeapons）；弹药节点不动一个字段。
 */
public class HoldBeamWeapon extends Weapon {
   public HoldBeamWeapon() {
      super();
      setup();
   }

   public HoldBeamWeapon(String name) {
      super(name);
      setup();
   }

   private void setup() {
      this.alwaysContinuous = true;
   }

   @Override
   public void update(Unit unit, WeaponMount mount) {
      super.update(unit, mount);
      if (mount.bullet == null) {
         return;
      }

      if (mount.shoot) {
         // 开火中：寿命 <=0 的弹药会被引擎「time >= lifetime」每帧判死，抬到 1 帧保住整条射线
         if (mount.bullet.lifetime <= 0.0F) {
            mount.bullet.lifetime = 1.0F;
         }
      } else {
         // 停火：立刻收束（不等弹药寿命），下一帧 Weapon.update 会把已经移除的光束置空
         mount.bullet.time = mount.bullet.lifetime;
         mount.bullet.keepAlive = false;
      }
   }
}
