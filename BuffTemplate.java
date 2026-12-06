package newtest;

public class BuffTemplate extends ContentTemplate {
   @Override
   public String name() {
      // 11/29 显名：这个模板原来只有中文，显名要中英都有，补上英文 Buff Field
      return "场域方块 Buff Field(护盾+治愈+加速+状态)";
   }

   @Override
   public String fileName() {
      return "buff.json";
   }


   @Override
   public String vanillaRegion() {
      return "force-projector";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   /**
    * 三效合一类继承 ForceProjector，ContentRegions 会用 instanceof ForceProjector 给
    * 它加载 <name>-top.png（护盾受击闪光用），所以顶图照旧生成。
    */
   @Override
   public boolean autoGenerateBuffTop() {
      return true;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  // 场域方块：一个方块生成一个「场」，场内同时提供 护盾(挡伤害) + 治愈(修方块) + 加速(提生产) + 状态(给单位)。\n"
         + "  // 引擎里这些效果来自互不相干的类，一个 type 只能实例化一个，所以工具自带\n"
         + "  // newtest.TripleBuffProjector 类把逻辑合并进同一个建筑；打包时会打进生成模组。\n"
         + "  // —— 所有效果共用同一个场：fieldShape(0圆/1正多边形/2方形) + radius(半径,1格=8)。\n"
         + "  // 护盾：radius/sides(多边形边数)/shieldHealth(护盾生命)；命中判定与绘制都按 fieldShape。\n"
         + "  // shieldRotation = 原版护盾多边形起始角(度)，fieldRotation 非 0 时以 fieldRotation 为准。\n"
         + "  // 治愈：reload(间隔,帧)/healPercent(每次回复%)/phaseBoost\n"
         + "  // 加速：speedBoost(加速倍率,1.5=+50%)/speedBoostPhase/hasBoost\n"
         + "  // 状态：fieldStatus(状态名)/fieldStatusDuration(帧)/fieldStatusTarget(0敌1友2全部)\n"
         + "  // 相位强化：消耗相织布可同时扩大场半径、提高护盾/治愈/加速强度（phase* 字段）。\n"
         + "  \"type\": \"newtest.TripleBuffProjector\",\n"
         + "  \"name\": \"加成方块\",\n"
         + "  \"size\": 3,\n"
         + "  \"health\": 600,\n"
         + "  \"consumes\": {\n"
         + "    \"power\": 6.0\n"
         + "  },\n"
         + "  \"enableShield\": true,\n"
         + "  \"enableMend\": true,\n"
         + "  \"enableOverdrive\": true,\n"
         + "  \"enableField\": true,\n"
         + "  \"enableStatus\": false,\n"
         + "  // 场域（四种效果共用的形状与半径）\n"
         + "  \"fieldShape\": 1,\n"
         + "  \"fieldSides\": 6,\n"
         + "  \"fieldRotation\": 0.0,\n"
         + "  \"fieldStatus\": \"\",\n"
         + "  \"fieldStatusDuration\": 300.0,\n"
         + "  \"fieldStatusTarget\": 0,\n"
         + "  // 护盾 ForceProjector\n"
         + "  \"radius\": 110.0,\n"
         + "  \"sides\": 6,\n"
         + "  \"shieldHealth\": 1000.0,\n"
         + "  \"shieldRotation\": 0.0,\n"
         + "  \"cooldownNormal\": 0.1,\n"
         + "  \"cooldownLiquid\": 1.5,\n"
         + "  \"cooldownBrokenBase\": 0.05,\n"
         + "  \"coolantConsumption\": 0.5,\n"
         + "  \"consumeCoolant\": true,\n"
         + "  \"phaseUseTime\": 420.0,\n"
         + "  \"phaseRadiusBoost\": 60.0,\n"
         + "  \"phaseShieldBoost\": 120.0,\n"
         + "  \"crashDamageMultiplier\": 1.5,\n"
         + "  // 治愈 MendProjector\n"
         + "  \"reload\": 60.0,\n"
         + "  \"healPercent\": 12.0,\n"
         + "  \"phaseBoost\": 12.0,\n"
         + "  \"phaseRangeBoost\": 40.0,\n"
         + "  \"useTime\": 420.0,\n"
         + "  // 加速 OverdriveProjector\n"
         + "  \"speedBoost\": 1.5,\n"
         + "  \"speedBoostPhase\": 2.0,\n"
         + "  \"hasBoost\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"copper\", \"amount\": 100 }\n"
         + "  ],\n"
         + "  \"category\": \"effect\",\n"
         + "  \"research\": \"force-projector\"\n"
         + "}\n";
   }
}
