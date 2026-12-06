package newtest;

public class TurretTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "炮塔 Turret(物品/能量/激光/液体)";
   }

   @Override
   public String fileName() {
      return "turret.json";
   }


   @Override
   public String vanillaRegion() {
      return "duo";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   /**
    * 炮塔新建时连带生成底座（&lt;name&gt;-base）与炮管（&lt;name&gt;-top）两个分贴图。
    * 两者都是引擎 DrawTurret.load() 认的独立 region 名，无需 json 字段。
    */
   @Override
   public boolean autoGenerateTurretParts() {
      return true;
   }

   @Override
   public String sampleJson() {
      return "{\n  // 四类炮塔只有弹药方式不同，由 type 决定：\n  //   \"ItemTurret\"    物品弹药：按物品配 ammoTypes（新建即空表，不再预填示例弹药；用「+ 添加弹药」逐条配）\n  //   \"PowerTurret\"   能量弹药：删掉 ammoTypes，改用 shootType 指定子弹，consumes.power 填耗电\n  //   \"LaserTurret\"   持续射击：shootType 用激光/持续光束（如 LaserBulletType/ContinuousLaserBulletType），\n  //     加 \"shootDuration\": 200 = 持续射击时长(ms)。机制：目标在范围内+供能足够就持续发射，\n  //     停止目标/断电立即断开；持续期间不重复生成光束，光束每帧跟随炮口（不漂移）。\n  //     参数编辑器里在 shootType 区填\"持续射击时长\"即可自动切 LaserTurret（推荐）。\n  //   \"LiquidTurret\"  液体弹药：ammoTypes 用 LiquidBulletType，加 \"liquidCapacity\": 60\n  \"type\": \"ItemTurret\",\n  \"name\": \"炮塔\",\n  \"size\": 2,\n  \"health\": 200,\n  \"armor\": 2,\n  \"range\": 120,\n  \"reload\": 60,\n  \"inaccuracy\": 0,\n  \"recoil\": 2,\n  \"recoilTime\": 10,\n  \"shake\": 1,\n  \"shootCone\": 0.3,\n  \"shootSound\": \"shoot\",\n  \"targetAir\": true,\n  \"targetGround\": true,\n  \"rotateSpeed\": 5,\n  \"shootX\": 0,\n  \"shootY\": 4,\n  \"xRand\": 0,\n  \"minRange\": 0,\n  \"velocityRnd\": 0.1,\n  \"predictTarget\": true,\n  \"heatColor\": \"ff0000\",\n  \"maxAmmo\": 30,\n  \"ammoPerShot\": 1,\n  \"shoot\": {\n    \"type\": \"ShootAlternate\",\n    \"shots\": 1,\n    \"spread\": 0\n  },\n  \"requirements\": [\n    { \"item\": \"copper\", \"amount\": 20 },\n    { \"item\": \"lead\", \"amount\": 15 }\n  ],\n  \"category\": \"turret\",\n  \"research\": \"duo\"\n}\n";
   }
}
