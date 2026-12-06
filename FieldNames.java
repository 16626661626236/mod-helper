package newtest;

import java.util.HashMap;
import java.util.Map;

public class FieldNames {
   private static final Map<String, String> CN = new HashMap<>();

   public static String cn(String var0) {
      String var1 = CN.get(var0);
      return var1 == null ? var0 : var1;
   }

   /**
    * 11/12：同一字段名在不同内容类型里语义不同时，按 type 给更准确的中文名。
    * 目前只有 Router.speed —— 引擎里它是「物品在路由器内停留多少帧后转发」＝运输速度
    * （RouterBuild.updateTile: time += 1/speed*delta, time>=1 才转发），不是移动/动画速度。
    * 其它类型的 speed 仍显示「速度」，避免全局改名把炮塔/单位/子弹的标签一起改错。
    */
   public static String cn(String field, String type) {
      if ("speed".equals(field) && isTransportSpeedType(type)) return "运输速度";
      if ("itemCapacity".equals(field) && isMassDriverType(type)) return "总容量";
      // 11/25 接收台（LandingPad）：cooldownTime 是「落地后冷却多久才能再落」的帧数，
      // 不是炮塔的「射击后冷却」；同名字段在两张参数页上语义不同，按 type 分开显示。
      if ("cooldownTime".equals(field) && isLandingPadType(type)) return "着陆冷却(帧)";
      // 11/25 接收台：同一个 transferSpeed 在质量驱动器上叫「接收传输速度」，
      // 在接收台上是落地后往相邻方块送出的速率，用户口径叫「物品传出效率」。
      if ("transferSpeed".equals(field) && isLandingPadType(type)) return "物品传出效率(物品/秒)";
      return cn(field);
   }

   /** 接收台一族（原版 LandingPad 与运行时 TransferLandingPad）：这些字段在它语境里语义与炮塔/质量驱动器不同。 */
   private static boolean isLandingPadType(String type) {
      if (type == null) return false;
      String t = type.trim();
      int dot = t.lastIndexOf('.');
      if (dot >= 0) t = t.substring(dot + 1);
      return t.equals("LandingPad") || t.equals("TransferLandingPad");
   }

   private static boolean isTransportSpeedType(String type) {
      if (type == null) return false;
      String t = type.trim();
      int dot = t.lastIndexOf('.');
      if (dot >= 0) t = t.substring(dot + 1);
      return t.equals("Router") || t.equals("Unloader");
   }

   /** 质量驱动器 MassDriver：itemCapacity 在它语境里是「总容量」，区别于普通方块的「物品容量」。
    *  11/24：动画版 newtest.AnimMassDriver 是同一个方块（运行时多贴图类），必须一起认。 */
   private static boolean isMassDriverType(String type) {
      if (type == null) return false;
      String t = type.trim();
      int dot = t.lastIndexOf('.');
      if (dot >= 0) t = t.substring(dot + 1);
      return t.equals("MassDriver") || t.equals("AnimMassDriver");
   }

   static {
      CN.put("type", "类型");
      CN.put("name", "名称");
      CN.put("size", "占地大小");
      CN.put("health", "生命值");
      CN.put("armor", "护甲");
      CN.put("healthMultiplier", "生命倍率");
      CN.put("buildCostMultiplier", "建造耗时倍率");
      CN.put("conductive", "导电(可通电)");
      CN.put("bulletproof", "防弹(免疫子弹)");
      CN.put("laserBastable", "可被激光摧毁");
      CN.put("absorbLasers", "吸收激光(免疫激光)");
      CN.put("insulated", "绝缘(不导电)");
      CN.put("canOverdrive", "可被加速");
      CN.put("destructible", "可被摧毁");
      CN.put("breakable", "可拆除");
      CN.put("rebuildable", "可重建");
      CN.put("solid", "实心(阻挡)");
      CN.put("update", "持续更新逻辑");
      CN.put("targetable", "可被瞄准");
      CN.put("hasShadow", "有阴影");
      CN.put("fillsTile", "填满格位");
      CN.put("placeableLiquid", "可放液体上");
      CN.put("destroyEffect", "摧毁特效");
      CN.put("variants", "贴图变体数");
      CN.put("frames", "帧动画帧数");
      CN.put("requirements", "建造需求");
      CN.put("category", "建造分类");
      CN.put("research", "科技前置");
      CN.put("hasItems", "可存物品");
      CN.put("rotate", "旋转动画");
      CN.put("junction", "可十字连接");
      CN.put("speed", "速度");
      CN.put("displaySpeed", "显示速度");
      CN.put("displayedSpeed", "显示速度");
      // 11/12 经济系列新增字段中文名（按引擎字段直译，纯显示层）
      CN.put("loadEffect", "装载特效");
      CN.put("unloadEffect", "卸载特效");
      CN.put("linkSameType", "仅连接同类型");
      CN.put("crushFragile", "压碎脆弱方块");
      CN.put("pushUnits", "推动单位");
      CN.put("junctionReplacement", "交叉替换方块");
      CN.put("bridgeReplacement", "桥替换方块");
      CN.put("range", "射程");
      // 12/4 炮塔探测范围（本 Mod 炮塔运行时类字段，不是引擎字段）：探测半径 / 是否跟随弹药最大射程
      CN.put("detectRange", "探测范围");
      CN.put("detectRangeByAmmo", "探测范围跟随弹药射程");
      // 12/4(2) 炮塔固定射程：固定值 / 是否固定所有弹药射程
      CN.put("fixAmmoRange", "固定射程");
      CN.put("fixAmmoRangeEnabled", "固定所有弹药射程");
      // 11/13 液体系列（水导管/储液器/导管交叉器）用到的字段中文名（纯显示层，按引擎字段直译）
      CN.put("liquidPressure", "液体压力");
      CN.put("flammabilityScale", "可燃性系数");
      CN.put("explosivenessScale", "爆炸性系数");
      CN.put("underBullets", "子弹可越过");
      CN.put("conveyorPlacement", "可拖线建造");
      CN.put("noUpdateDisabled", "被禁用仍刷新");
      CN.put("drawDynamic", "动态绘制");
      CN.put("floating", "悬浮(可放液体上)");
      CN.put("leaks", "破碎漏液");
      CN.put("reload", "装填时间(帧)");
      CN.put("shots", "每轮子弹数");
      CN.put("burstSpacing", "连发间隔");
      CN.put("inaccuracy", "散布");
      CN.put("recoil", "后座");
      CN.put("shake", "画面震动");
      CN.put("shootCone", "射击锥角");
      CN.put("shootSound", "射击音效");
      CN.put("targetAir", "可对空");
      CN.put("targetGround", "可对地");
      CN.put("rotateSpeed", "转向速度");
      CN.put("rotateDelay", "转向延迟");
      CN.put("powerUse", "耗电");
      CN.put("coolantMultiplier", "冷却倍率");
      CN.put("heatColor", "发热颜色");
      CN.put("ammo", "弹药配置");
      CN.put("drillTime", "钻矿时间");
      CN.put("tier", "采矿等级");
      CN.put("hasPower", "需要电力");
      CN.put("powerConsumes", "耗电量");
      CN.put("liquidCapacity", "液体容量");
      CN.put("warmupSpeed", "预热速度");
      CN.put("drillEffect", "钻矿特效");
      CN.put("drawMineItem", "显示采出物");
      CN.put("powerProduction", "发电功率");
      CN.put("basePowerGeneration", "基础发电量");
      CN.put("itemDuration", "单燃料时长");
      CN.put("generationType", "发电类型");
      CN.put("consumes", "消耗配置");
      CN.put("powerBuffered", "储电容量");
      CN.put("craftTime", "制作时长");
      CN.put("craftEffect", "制作特效");
      CN.put("updateEffect", "运行特效");
      CN.put("drawGlow", "发光渲染");
      CN.put("outputItems", "输出物品");
      CN.put("outputLiquids", "输出液体");
      CN.put("itemCapacity", "物品容量");
      CN.put("drag", "阻力");
      CN.put("accel", "加速度");
      CN.put("hitsize", "碰撞体积");
      CN.put("mineSpeed", "采矿速度");
      CN.put("mineTier", "采矿等级");
      CN.put("buildSpeed", "建造速度");
      CN.put("flying", "飞行单位");
      CN.put("legCount", "腿数量");
      // 11/23 腿长字段：引擎靠 legLength 决定腿长（默认值 / 下限 / 上限按比例 clamp），之前参数页只显示英文名
      CN.put("legLength", "腿长");
      CN.put("legMinLength", "腿长下限(比例)");
      CN.put("legMaxLength", "腿长上限(比例)");
      CN.put("engineColor", "引擎颜色");
      CN.put("engineOffset", "引擎偏移");
      CN.put("engineSize", "引擎大小");
      CN.put("weapons", "武器配置");
      CN.put("hardness", "硬度");
      CN.put("cost", "合成成本");
      CN.put("explosiveness", "爆炸性");
      CN.put("flammability", "可燃性");
      CN.put("radioactivity", "放射性");
      CN.put("charge", "电荷");
      CN.put("color", "颜色");
      CN.put("buildable", "可建造");
      CN.put("hidden", "隐藏");
      CN.put("alwaysUnlocked", "始终解锁");
      CN.put("temperature", "温度");
      CN.put("heatCapacity", "比热容");
      CN.put("viscosity", "粘度");
      CN.put("gas", "气体");
      CN.put("coolant", "冷却剂");
      CN.put("effect", "接触效果");
      CN.put("lightColor", "发光颜色");
      CN.put("duration", "持续时间");
      CN.put("density", "密度");
      CN.put("weatherState", "天气类型");
      CN.put("drawParticles", "绘制粒子");
      CN.put("particleSize", "粒子大小");
      CN.put("particleSpacing", "粒子间距");
      CN.put("particleColor", "粒子颜色");
      CN.put("sound", "音效");
      CN.put("status", "施加状态");
      CN.put("statusDuration", "状态时长");
      CN.put("sizeMax", "最大尺寸");
      CN.put("sizeMin", "最小尺寸");
      CN.put("xWave", "横向波动");
      CN.put("yWave", "纵向波动");
      CN.put("speedMultiplier", "速度倍率");
      CN.put("reloadMultiplier", "装填倍率");
      CN.put("damageMultiplier", "伤害倍率");
      CN.put("armorMultiplier", "护甲倍率");
      CN.put("buildSpeedMultiplier", "建造速度倍率");
      CN.put("dragMultiplier", "阻力倍率");
      CN.put("effectChance", "生效概率");
      CN.put("affects", "影响对象");
      CN.put("permanent", "永久生效");
      CN.put("transitionDamage", "切换伤害");
      CN.put("radius", "护盾半径/作用半径");
      CN.put("sides", "护盾边数(形状,如6=六边形)");
      CN.put("shieldHealth", "护盾生命值");
      CN.put("shieldRotation", "护盾旋转角(度, 0=原版朝向/不倾斜)");
      CN.put("cooldownNormal", "正常冷却");
      CN.put("cooldownLiquid", "液体冷却倍率");
      CN.put("cooldownBrokenBase", "破碎后基础冷却");
      CN.put("coolantConsumption", "冷却液消耗量");
      CN.put("consumeCoolant", "消耗冷却液");
      CN.put("phaseUseTime", "相位激活时长(帧)");
      CN.put("phaseRadiusBoost", "相位半径提升");
      CN.put("phaseShieldBoost", "相位护盾提升");
      CN.put("crashDamageMultiplier", "撞击伤害倍率");
      CN.put("healPercent", "治愈百分比(%)");
      CN.put("pierce", "穿透(true=穿过目标)");
      CN.put("pierceCap", "穿透上限(最多穿过几个)");
      CN.put("splashDamage", "溅射伤害");
      CN.put("knockback", "击退力度");
      CN.put("status", "状态效果(如blasted)");
      CN.put("statusDuration", "状态持续时间(帧)");
      CN.put("lifesteal", "吸血比例(如0.5=吸50%)");
      CN.put("healAmount", "治愈量");
      CN.put("maxRange", "最大射程");
      CN.put("backSprite", "背面贴图");
      CN.put("shrinkX", "横向收缩");
      CN.put("shrinkY", "纵向收缩");
      CN.put("spin", "旋转速度");
      CN.put("rotationOffset", "旋转偏移");
      CN.put("lengthFalloff", "长度衰减");
      CN.put("sideLength", "侧翼长度");
      CN.put("sideWidth", "侧翼宽度");
      CN.put("sideAngle", "侧翼角度");
      CN.put("lightningSpacing", "电弧间距");
      CN.put("lightningDelay", "电弧延迟");
      CN.put("lightningAngleRand", "电弧随机角");
      CN.put("largeHit", "大型命中(true=更大判定)");
      CN.put("phaseBoost", "相位强化提升");
      CN.put("phaseRangeBoost", "相位范围提升");
      CN.put("useTime", "运行周期时长(帧)");
      CN.put("speedBoost", "加速倍率(如0.2=20%)");
      CN.put("speedBoostPhase", "相位加速倍率");
      CN.put("hasBoost", "有强化(相位)模式");
      CN.put("unitType", "核心单位类型");
      CN.put("isFirstTier", "一阶核心(出生点)");
      CN.put("allowSpawn", "允许在此出生");
      CN.put("thrusterLength", "推进器长度");
      CN.put("requiresCoreZone", "需要核心区");
      CN.put("incinerateNonBuildable", "焚烧无法放置物");
      CN.put("drownTime", "溺水时间(帧)");
      CN.put("liquidDrop", "关联液体(图标/产出)");
      CN.put("liquidMultiplier", "液体倍率");
      CN.put("isLiquid", "是液体(可游泳)");
      CN.put("shallow", "浅水");
      CN.put("blendGroup", "混合组(与哪种地面融合)");
      CN.put("oreDefault", "默认矿物生成");
      CN.put("oreScale", "矿物生成规模");
      CN.put("oreThreshold", "矿物生成阈值");
      CN.put("oreBlend", "矿物混合");
      CN.put("useColor", "使用颜色");
      CN.put("supportsOverlay", "可覆盖覆盖层");
      CN.put("wallOre", "墙壁状矿物");
      CN.put("tilingVariants", "平铺变体数");
      CN.put("autotile", "自动平铺");
      CN.put("canShadow", "可有阴影");
      CN.put("layer", "渲染层级");
      CN.put("itemDrop", "掉落物品");
      CN.put("ammo", "弹药配置");
      CN.put("weapons", "武器配置");
      CN.put("bullet", "弹药(子弹)配置");
      CN.put("damage", "伤害");
      CN.put("lifetime", "寿命(射程时长)");
      CN.put("width", "弹药宽(形状)");
      CN.put("height", "弹药高(形状)");
      CN.put("sprite", "弹药贴图");
      CN.put("hitEffect", "击中效果");
      CN.put("shootEffect", "开火效果");
      CN.put("smokeEffect", "烟雾效果");
      CN.put("length", "射线长度");
      CN.put("lightning", "电弧数量");
      CN.put("lightningLength", "电弧长度");
      CN.put("lightningLengthRand", "电弧长度随机");
      CN.put("lightningCone", "电弧扩散角");
      CN.put("lengthRand", "长度随机");
      CN.put("weaveScale", "波浪周期");
      CN.put("weaveMag", "波浪幅度");
      CN.put("weaveRandom", "波浪随机");
      CN.put("orbSize", "光球大小");
      CN.put("puddleSize", "水坑大小");
      CN.put("timeDuration", "持续时长");
      CN.put("recoilTime", "后座恢复时间");
      // 11/7 说明：shootX/shootY 仍未在【参数编辑器】里列出（炮口位置由炮塔分贴图系统管理），
      // 但 11/7 新增的「分贴图·武器」展开区会显示这两个引擎字段，故恢复中文名（纯显示层，不改任何字段列表）。
      CN.put("shootX", "炮口X偏移");
      CN.put("shootY", "炮口Y偏移");
      CN.put("xRand", "炮口散布偏移");
      CN.put("minRange", "最小射程");
      CN.put("velocityRnd", "速度随机偏差");
      CN.put("extraVelocity", "附加速度");
      CN.put("lifeRnd", "寿命随机偏差");
      CN.put("extraLife", "附加寿命");
      CN.put("predictTarget", "预判移动目标");
      CN.put("maxAmmo", "弹药上限");
      CN.put("ammoPerShot", "每次消耗弹药");
      CN.put("consumeAmmoOnce", "只耗一种弹药");
      CN.put("targetBlocks", "可瞄准方块");
      CN.put("targetHealing", "可瞄准治疗");
      CN.put("playerControllable", "玩家可操控");
      CN.put("minWarmup", "最低预热");
      CN.put("warmupMaintainTime", "预热维持时间");
      // 11/7：分贴图「武器」展开区新增键（javap 实证存在于 Turret 类链 / ShootPattern；
      // 其中带 * 的也是 mindustry.type.Weapon 与炮塔的共有字段）。显示层，不改任何数据。
      CN.put("recoils", "后座段数");                 // *
      CN.put("recoilPow", "后座衰减指数");           // *
      CN.put("cooldownTime", "射击后冷却");          // *
      CN.put("shootWarmupSpeed", "射击预热速度");    // *
      CN.put("linearWarmup", "线性预热");            // *
      CN.put("soundPitchMin", "音高下限");           // *
      CN.put("soundPitchMax", "音高上限");           // *
      CN.put("shootSoundVolume", "射击音量");        // *
      CN.put("alwaysShooting", "持续开火");          // *
      CN.put("targetInterval", "目标搜索间隔");      // *
      CN.put("firstShotDelay", "首发延迟");          // ShootPattern
      CN.put("shotDelay", "每发间隔");               // ShootPattern

      // ===== 方块 / 炮塔类参数补齐（按字段名直译，编辑器显示层；依据：各 Template.sampleJson 实际使用的键）=====
      // --- 炮塔 TurretTemplate ---
      CN.put("shootDuration", "持续射击时长(ms)");
      CN.put("shoot", "射击模式(ShootPattern)");
      CN.put("ammoTypes", "弹药配置(物品→弹药)");
      // --- 墙 WallTemplate ---
      CN.put("conductivePower", "导电功率");
      CN.put("lightningChance", "闪电触发概率");
      CN.put("lightningDamage", "闪电伤害");
      CN.put("chanceDeflect", "弹反概率");
      CN.put("flashHit", "受击闪白");
      // --- 传送带桥 ItemBridge / BufferedItemBridge ---
      CN.put("arrowOffset", "箭头偏移");
      CN.put("arrowPeriod", "箭头周期");
      CN.put("arrowSpacing", "箭头间距");
      CN.put("arrowTimeScl", "箭头时间缩放");
      CN.put("bridgeWidth", "桥宽度");
      CN.put("bufferCapacity", "缓冲容量");
      CN.put("fadeIn", "淡入");
      CN.put("moveArrows", "移动箭头");
      CN.put("noAcceptDisabled", "禁用时不接收");
      CN.put("pulse", "脉冲");
      CN.put("liquidPadding", "液体填充边距");
      CN.put("transportTime", "运输时间");
      // --- 质量驱动器 MassDriver ---
      CN.put("bulletLifetime", "子弹寿命");
      CN.put("bulletSpeed", "子弹速度");
      CN.put("minDistribute", "最小分配量");
      CN.put("translation", "平移");
      // 11/24 接收后向外传输的速度（物品/秒，10 ≈ 原版钛传送带）；0 = 不自动外倒
      CN.put("transferSpeed", "接收传输速度(物品/秒)");
      // --- 自然地面 / 蒸汽口 / 矿物 ---
      CN.put("allowCorePlacement", "允许核心区放置");
      CN.put("attributes", "地面属性");
      CN.put("cacheLayer", "波浪形态(缓存层)");
      CN.put("damageTaken", "承受伤害");
      CN.put("effectColor", "特效颜色");
      CN.put("effectSpacing", "特效间距");
      CN.put("heat", "热量");
      CN.put("parent", "父级方块");
      CN.put("placeableOn", "可放置于");
      CN.put("playerUnmineable", "玩家不可开采");
      CN.put("breakEffect", "破坏特效");
      CN.put("autotileMidVariants", "自动平铺中间变体数");
      // --- 叠加传送带 / 接头 / 工厂 / 仓库 / 钻机 / 发电机 / 单位工厂 ---
      CN.put("baseEfficiency", "基础效率");
      CN.put("glowAlpha", "辉光透明度");
      CN.put("glowColor", "辉光颜色");
      CN.put("outputRouter", "输出路由器");
      CN.put("recharge", "充能");
      CN.put("capacity", "容量");
      CN.put("displayFlow", "显示流向");
      CN.put("drawRim", "绘制边框");
      CN.put("drawSpinSprite", "绘制旋转贴图");
      CN.put("drawer", "渲染器");
      CN.put("drawers", "渲染器列表");
      CN.put("items", "物品消耗");
      CN.put("power", "耗电/发电");
      CN.put("updateEffectChance", "更新特效概率");
      CN.put("coreMerge", "核心合并");
      CN.put("time", "时长");
      CN.put("unit", "单位");
      // 11/18 水泵（Pump）字段（按引擎字段直译，纯显示层）
      CN.put("pumpAmount", "泵送量(每秒/格)");
      CN.put("consumeTime", "消耗周期(帧)");
      // 11/25 发射台（LaunchPad）/ 接收台（LandingPad）字段（按引擎字段直译，纯显示层）
      CN.put("launchTime", "发射周期(帧)");
      CN.put("launchSound", "发射音效");
      CN.put("launchSoundPitchRand", "发射音高随机");
      CN.put("acceptMultipleItems", "可接收多种物品");
      // 11/25 动画三项（原版写死、改由 AscentPayload / TransferLandingPad 自绘）
      // 用户口径：发射台这一处承包升空 + 降落，所以标签写明两半都用它
      CN.put("flameColor", "火焰颜色(升空/降落)");
      CN.put("smokeColor", "烟效颜色(升空/降落)");
      CN.put("lightStep", "进度灯间距");
      CN.put("lightSteps", "进度灯格数");
      CN.put("liquidPad", "液体填充边距");
      CN.put("drawLiquid", "显示的液体");
      CN.put("bottomColor", "底座颜色");
      CN.put("arrivalDuration", "降落时长(帧)");
      CN.put("consumeLiquidAmount", "每次降落耗液量");
      CN.put("consumeLiquid", "消耗液体");
      CN.put("landEffect", "落地特效");
      CN.put("landSound", "落地音效");
      CN.put("landSoundVolume", "落地音量");
      CN.put("coolingEffect", "冷却特效");
      CN.put("coolingEffectChance", "冷却特效概率");
      CN.put("emitLight", "自身发光");
      CN.put("lightRadius", "发光半径");
   }
}
