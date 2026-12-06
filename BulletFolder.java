package newtest;

import java.util.ArrayList;

public class BulletFolder extends ModFolder {
   @Override
   public String name() {
      return "弹药";
   }

   @Override
   public String subDir() {
      return "moddata/bullets";
   }

   @Override
   public ContentTemplate[] templates() {
      ArrayList<ContentTemplate> var1 = new ArrayList<>();

      for (String[] var5 : AmmoEditorUI.MAJOR_CLASSES) {
         String var6 = var5[0];
         String var7 = var5[1];
         if (var6.equals("ray")) {
            var1.add(new BulletTypeTemplate("newtest.WidthLaserBulletType", "持续射线(开火点→目标，持续伤害)", presetOf("newtest.WidthLaserBulletType"), var7));
            var1.add(new BulletTypeTemplate("newtest.CoreLaserShotBulletType", "射线(瞬时光束，开火点→目标，一次命中)", presetOf("newtest.CoreLaserShotBulletType"), var7));
         } else {
            String var8 = AmmoEditorUI.majorRepType(var6);
            var1.add(new BulletTypeTemplate(var8, "", presetOf(var8), var7));
         }
      }

      // 11/4 用户点名的三种「原版有、新建弹药界面却没有」的弹药。引擎类本身早已收录在
      // AmmoEditorUI.BULLET_TYPES（参数界面可选），缺的是新建入口 —— 以前只能先建别的类型再改 type。
      // 实证：反编译 Mindustry.jar 的 UnitTypes / Blocks / Fx / RailBulletType。
      // ① 瞬时光束(周期菱形光迹)：改用 newtest.ColoredRailBulletType。
      //    原版 Fx.instTrail 把颜色硬编码为 Pal.bulletYellow（不读 e.color），trailColor 改了没用；
      //    且三角长 30~45 > pointEffectSpace 20，相邻菱形必然重叠。自定义类自带读 e.color 的菱形 Effect，
      //    尺寸随 pointEffectSpace 自适应 → 可换色且不重叠。切勿再写 pointEffect="instTrail"，
      //    否则反序列化会把构造设好的 Effect 覆盖回原版硬编码黄色版本。
      var1.add(new BulletTypeTemplate("newtest.ColoredRailBulletType",
         "波浪折线(周期菱形光迹·厄兆)",
         "damage=60;speed=0;lifetime=10;length=200;pointEffectSpace=20;pierceCap=10;trailColor=e58956",
         "射线类", "InstBeam"));
      // ② 火焰射线：newtest.FlameRayBulletType（射线类，不是弹丸）。
      //    引擎实证：ContinuousBulletType 是「空子弹」——speed=0 / collides=false / hittable=false /
      //    本体不绘制，applyDamage() 用 Damage.collideLine(..., length, ...) 判伤，length 即射出长度；
      //    同原版 ContinuousFlameBulletType.draw() 一样，length 也决定可见火焰的喷射长度
      //    （shootEffect 用 flameSpreadLength(length, e.finpow()) 铺开粒子群）。
      //    原版 Fx.shootSmallFlame 密度写死 12、颜色写死 Pal.lightFlame/darkFlame/gray，
      //    自定义类把密度与三色做成字段，编辑后游玩特效立即跟着变。
      //    切勿在模板里写 shootEffect：反序列化会覆盖掉自定义类构造里设好的可调 Effect。
      var1.add(new BulletTypeTemplate("newtest.FlameRayBulletType",
         "火焰射线(空子弹·可调粒子密度/颜色)",
         "damage=12;length=60;lifetime=25;flameParticles=12;flameColorFrom=ffdd55;flameColorMid=db401c;flameColorTo=b4b4b4;incendAmount=2;incendChance=1;incendSpread=5;makeFire=true;status=burning;pierce=true;collidesAir=false;hittable=false;hitEffect=\"hitFlamePlasma\"",
         "射线类", "Flame"));
      // ③ 鱼雷弹药：追踪 + 水下 + 溅射弹体。对应单位潜螺(retusa) 的追踪鱼雷 / 蛟龙(sei) 的追踪导弹。
      //    类型改为 newtest.TorpedoBulletType —— 在 MissileBulletType 基础上实现「只能在液体中存在 + 撞陆地销毁」(见 TorpedoBulletType.java)。
      //    构造已设 underwater=true / collideTerrain=true，模板再显式写 collideTerrain=true 让其落地到 JSON，便于编辑器/校验识别。
      var1.add(new BulletTypeTemplate("newtest.TorpedoBulletType",
         "鱼雷弹药(追踪/水下·潜螺)",
         "damage=25;speed=2;lifetime=90;homingPower=0.08;homingRange=120;underwater=true;collideTerrain=true;splashDamage=30;splashDamageRadius=24;drag=-0.01;trailLength=8;weaveMag=2;weaveScale=4",
         "弹丸类", "Torpedo"));
      // ④ 兵工厂（原名"产兵弹"；11/14 用户二次定性：它不算弹药，是"没有贴图的单位制造厂"）。
      //    参数只要两个：制造单位 = spawnUnit；制造速率 = 武器行的 装填(帧)（reload 每满一次放一个单位）。
      //    没有贴图：该类不进 ContentPreviewUI 的弹丸贴图白名单，参数界面也只放行 spawnUnit 一行（visibleForType）。
      //    引擎依据：BulletType.create() L839-847 —— spawnUnit != null 时**根本不生成子弹**，直接 spawnUnit.create(team)，
      //    所以"没有弹体贴图"是引擎行为；原版范例 UnitTypes.java anthicus L3647 / quell L4317 / disrupt L4445。
      //    模板不写字面 spawnUnit（写假单位名会让 mod 加载时报 "No unit found"），建好后到「生成单位」组里选单位即可。
      var1.add(new BulletTypeTemplate("newtest.SpawnUnitBulletType",
         "兵弹(只产兵·无贴图；速率=武器行装填帧数)",
         "",
         "弹药类", "Armory"));

      return var1.toArray(new ContentTemplate[0]);
   }

   private static String presetOf(String var0) {
      for (String[] var4 : AmmoEditorUI.BULLET_TYPES) {
         if (var4[0].equals(var0)) {
            return var4[2];
         }
      }

      return "";
   }
}
