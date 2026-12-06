package newtest;

import arc.Core;
import arc.util.Strings;
import mindustry.graphics.Pal;
import mindustry.ui.Bar;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

/**
 * 11/13 经济系列（用户要求）：工厂 = GenericCrafter（产物品）+ 发电，用来替代被删除的「发电厂」。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar 实证，非推测）：
 *  - 发电量的唯一出口是 Building.getPowerProduction()（Building 默认 return 0），
 *    PowerGraph.reflow 只按 block.outputsPower 把建筑收进 producers（若同时 consumesPower 且非 buffered，
 *    则同时收进 producers + consumers），实际产出 = getPowerProduction() * delta。
 *  - GenericCrafter 没有 powerProduction 字段，而 ContentParser.ignoreUnknownFields=true
 *    ⇒ json 里写 powerProduction 只会告警并【静默无效】。故这里照原版「AttributeCrafter extends GenericCrafter」
 *    的先例开一个继承支：完整保留 GenericCrafter 的 craftTime / outputItems / consumes / 特效行为，
 *    再补 powerProduction 与发电建筑体。
 *  - 产出按自身 efficiency 缩放（enabled ? powerProduction * efficiency : 0）：工厂没原料 / 产物满时
 *    efficiency=0 ⇒ 不发电，等价于「工厂运转时才发电」。方块没有任何 consumes 时，
 *    Building.updateConsumption 直接置 efficiency=1（Block.hasConsumers=false 分支）。
 *  - powerProduction=0（或字段缺失）时，本方块与原版 GenericCrafter 完全等价。
 *
 * 打包注意：ModMaker.packToMods 会把 newtest/CraftGenerator(.class / $内部类) 一起打进生成的模组 jar，
 * 否则生成的模组在游戏里找不到这个 type（与 AnimWall 等同一机制，见 ModMaker.addCustomBulletClass 的类清单）。
 */
public class CraftGenerator extends GenericCrafter {
   /** 发电功率（每游戏秒的电力，与 PowerGenerator.powerProduction 同单位）。0 = 只当工厂不发电。 */
   public float powerProduction = 0f;

   public CraftGenerator(String name) {
      super(name);
      // 与 PowerGenerator / PowerBlock 一致：声明自己会发电、并允许接入电网。
      // （hasPower=true 才会在 Building.init 里建立 power 实体并被 PowerGraph 收进 producers；
      //   工厂模板的 json 也写了 hasPower:true，这里再加一道保证纯发电用法不缺这条。）
      this.outputsPower = true;
      this.hasPower = true;
      this.buildType = () -> new CraftGeneratorBuild();
   }

   /** 参数页显示发电量（原版 PowerGenerator 用 generationType = Stat.basePowerGeneration）。 */
   @Override
   public void setStats() {
      super.setStats();
      if (powerProduction > 0f) {
         stats.add(Stat.basePowerGeneration, powerProduction * 60f, StatUnit.powerSecond);
      }
   }

   /** 与 PowerGenerator.setBars 同一条电力输出条（名字另起，避免与耗电条冲突）。 */
   @Override
   public void setBars() {
      super.setBars();
      if (hasPower && outputsPower && powerProduction > 0f) {
         addBar("powerproduction", entity -> new Bar(
            () -> Core.bundle.format("bar.poweroutput", Strings.fixed(entity.getPowerProduction() * 60f * entity.timeScale(), 1)),
            () -> Pal.powerBar,
            () -> entity.efficiency));
      }
   }

   /** 供内容信息面板读取（PowerGenerator 同名方法）。 */
   public float getDisplayedPowerProduction() {
      return powerProduction;
   }

   public class CraftGeneratorBuild extends GenericCrafterBuild {
      /**
       * 发电量：通用 GenericCrafter 建筑体没有这个覆写（Building 返回 0），这里补上。
       * 用 crafting 的 efficiency 当产出系数 —— 工厂停摆（无原料 / 产物堆满 / 被禁用）时不发电。
       */
      @Override
      public float getPowerProduction() {
         return enabled ? powerProduction * efficiency : 0f;
      }
   }
}
