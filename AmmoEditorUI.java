package newtest;

import arc.Core;
import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.TextureData;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.input.KeyCode;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.event.ClickListener;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.Button;
import arc.scene.ui.CheckBox;
import arc.scene.ui.Dialog;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.Slider;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.ScrollPane.ScrollPaneStyle;
import arc.scene.ui.TextButton.TextButtonStyle;
import arc.scene.ui.layout.Cell;
import arc.scene.ui.layout.Collapser;
import arc.scene.ui.layout.Table;
import arc.scene.ui.layout.WidgetGroup;
import arc.struct.Seq;
import arc.util.Scaling;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import mindustry.Vars;
import mindustry.mod.ClassMap;
import mindustry.mod.Mods.LoadedMod;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;

public class AmmoEditorUI {
   /** 引擎硬换算：1 tile = 8px。预览偏移、拖拽/箭头/开火点换算统一 ×8（TILE_PX=8），
    *  否则"预览贴近主体、游玩飞出很远"（10/26 修正，run10 状态）。 */
   public static final float TILE_PX = 8.0F;
   static ModState modRef;
   /** 11/15：当前正在编辑的弹药 json —— 用它推出 content/units 目录，给「选单位」清单用。edit() 里赋值。 */
   static Path curAmmoFile;
   /** 12/04（用户要求）：点「保存并返回」后回头刷新上一级页面（弹药列表），让新显名立刻可见；null = 不刷新。 */
   private static Runnable onSavedBack;
   /** 单位清单缓存（按目录）：名字 → 来源标签（本工程 / 原版 / 其它Mod）。 */
   static final Map<String, LinkedHashMap<String, String>> unitCache = new HashMap<>();
   static final String[][] BULLET_TYPES = new String[][]{
      {"BasicBulletType", "普通弹丸（最常用，直飞）", "", "ball"},
      {"LaserBoltBulletType", "光束线段（飞行光束弹丸，weave=飞行轨迹）", "", "lbolt"},
      {"ArtilleryBulletType", "炮弹（抛物线，命中范围伤害）", "splashDamage=30;splashDamageRadius=24", "artillery"},
      {"FlakBulletType", "防空弹（命中后小范围爆炸）", "explodeRange=30;explodeDelay=10", "flak"},
      {"MissileBulletType", "导弹 / 鱼雷（追踪弹体）", "homingPower=0.08;homingRange=180", "missile"},
      // 11/14 兵工厂（原名"产兵弹"，用户二次定性：它不算弹药，是"没有贴图的单位制造厂"）：
      //   参数只要两个 —— 「制造单位」= spawnUnit；「制造速率」= 武器行的 装填(帧)（reload 每满一次放一个单位）。
      //   没有贴图：该类型只放行 spawnUnit 一行参数（见 visibleForType 白名单），不进 ContentPreviewUI 的
      //   弹丸贴图白名单；因为引擎 BulletType.create() L839-847 在 spawnUnit != null 时**根本不生成子弹**，
      //   也就没有任何弹体贴图可画 —— 这是引擎行为，不是省事。引擎实证见 SpawnUnitBulletType.java 头部注释。
      {"newtest.SpawnUnitBulletType", "兵弹（只产兵·无贴图；速率=武器行装填帧数）", "", "missile"},
      {"newtest.TorpedoBulletType", "鱼雷（追踪/水下·仅液体存在·撞陆地销毁）", "homingPower=0.08;homingRange=120;underwater=true;collideTerrain=true", "missile"},
      {"PointBulletType", "点弹（瞬时命中，无飞行过程）", "", "point2"},
      {"LiquidBulletType", "液体弹（水/岩浆，可灭火铺液）", "liquid=water;orbSize=6;puddleSize=4", "liquid"},
      {"SpaceLiquidBulletType", "太空液体弹（失重液体球）", "", "sliquid"},
      {"FireBulletType", "火焰弹药（点燃 / 喷焰）", "radius=8", "fire"},
      {"newtest.FlameRayBulletType", "火焰射线（射线类·空子弹，可调粒子密度/颜色）", "length=60;flameParticles=12;flameColorFrom=ffdd55;flameColorMid=db401c;flameColorTo=b4b4b4;status=burning;pierce=true;hittable=false", "continuous"},
      {"newtest.CoreLaserShotBulletType", "射线（瞬时光束，开火点→目标，一次命中）", "length=140", "laser"},
      {"newtest.LaserHitBoxBulletType", "激光(自定义碰撞)（瞬时光束+可编辑碰撞箱X/Y；治疗射线：治疗%填数值+勾选命中友军collidesTeam）", "length=140;hitBoxX=0;hitBoxY=0", "laser"},
      {"newtest.HealLaserBulletType", "治疗射线（治疗友军单位/建筑+伤害敌军，自定义碰撞箱；治疗%在治疗组填）", "length=140;healPercent=8;hitBoxX=0;hitBoxY=0", "laser"},
      {"newtest.WidthLaserBulletType", "持续射线（开火点→目标，持续伤害）", "length=140;lifetime=120", "continuousLaser"},
      // 12/2：宽度判伤版持续射线。引擎 Damage.collideLine 的 expand 写死 3（总宽 6），宽度只影响绘制；
      //   本类照 LaserHitBoxBulletType 重写 collideLine，把半宽换成 width/2 ⇒ 面板「弹宽(形状)」直接决定判伤宽度。
      {"newtest.WidthLaserBulletType", "持续射线(宽度判伤)（碰撞宽 = 弹宽width，随面板变化）", "length=140;lifetime=120;width=15", "continuousLaser"},
      {"newtest.CoreFlameBulletType", "持续火焰（火焰喷射器）", "length=120;lifetime=120", "continuousFlame"},
      {"ContinuousBulletType", "持续光束（通用持续伤害）", "length=120;damageInterval=5;lifetime=120", "continuous"},
      {"newtest.CorePointLaserBulletType", "点激光（定点持续照射）", "damageInterval=5;lifetime=120", "point"},
      {"newtest.CoreShrapnelBulletType", "破片射线（锯齿菱形折线）", "length=120;width=10;serrations=8", "shrapnel"},
      {"newtest.CoreSapBulletType", "吸取射线（吸取敌人生命）", "length=110;sapStrength=0.7", "sap"},
      {"newtest.ColoredRailBulletType", "波浪折线 / 轨道炮（穿透直线，周期菱形光迹）", "length=200", "rail"},
      {"newtest.ColoredRailBulletType", "波浪折线（菱形可换色·不重叠·推荐）", "length=200;pointEffectSpace=20;trailColor=e58956", "rail"},
      {"LightningBulletType", "闪电（瞬间电弧，无弹体）", "lightningColor=\"ffffff\";lightningLength=8", "lightning"},
      {"EmpBulletType", "电磁脉冲（弹丸+命中范围瘫痪）", "radius=60;timeDuration=180", "emp"},
      {"MultiBulletType", "多发弹（一次射出多个子弹）", "repeat=1;bullets=[]", "multi"},
      {"InterceptorBulletType", "拦截弹（拦截敌方子弹）", "", "empty"},
      {"ExplosionBulletType", "爆炸（纯爆炸效果）", "splashDamage=50;splashDamageRadius=35", "empty"},
      {"EmptyBulletType", "空弹（无弹体，仅特效占位）", "", "empty"},
      {"MassDriverBolt", "质量驱动器弹药（跨图运输）", "", "driver"}
   };
   static final String[][] PARAM_SPEC = new String[][]{
      {"damage", "伤害", "f", "基础数值", "70", "", ""},
      {"speed", "速度", "f", "基础数值", "70", "", "ball;lbolt;artillery;flak;missile;point2;multi;liquid;sliquid;fire;empty;driver;emp"},
      {
            "lifetime",
            "存在时间(帧)",
            "f",
            "基础数值",
            "70",
            "弹丸=飞行时长(决定射程);持续射线(本工具分贴图炮塔 ItemTurret/PowerTurret/LaserTurret 三系运行时类)=单发存在时长，Bullet.time 达到 lifetime 即 remove()，填多少就活多少帧，12/3 起不再被 length/目标距离缩放 ⇒ 建议≥本门装填时间，否则停火间隙光柱会断；同一炮口只保留最新一根，不会叠加变亮或翻倍判伤;持续射线(原生 LaserTurret 且填了 shootDuration)=时长由 shootDuration 倒计时决定，lifetime 只被每帧钉成 lifetime*optimalLifeFract(默认0)，改它不改时长;持续射线(单位武器)=单发持续伤害时长",
            ""
      },
      {"hitSize", "命中半径", "f", "基础数值", "70", "", ""},
      {"drawSize", "绘制大小", "f", "基础数值", "70", "", ""},
      {"inaccuracy", "散布角度", "f", "基础数值", "70", "", ""},
      {"angleOffset", "出射角偏移", "f", "基础数值", "70", "", ""},
      {"randomAngleOffset", "随机角偏移", "f", "基础数值", "70", "", ""},
      {"drag", "空气阻力", "f", "基础数值", "70", "", "ball;lbolt;artillery;flak;missile;point2;multi;liquid;sliquid;fire;empty;driver;emp"},
      {"accel", "加速度", "f", "基础数值", "70", "", "ball;lbolt;artillery;flak;missile;point2;multi;liquid;sliquid;fire;empty;driver;emp"},
      {"keepVelocity", "继承速度", "b", "基础数值", "0", "", "ball;lbolt;artillery;flak;missile;point2;multi;liquid;sliquid;fire;empty;driver;emp"},
      {"scaleKeepVelocity", "继承速度缩放", "b", "基础数值", "0", "", "ball;lbolt;artillery;flak;missile;point2;multi;liquid;sliquid;fire;empty;driver;emp"},
      {"knockback", "击退", "f", "基础数值", "60", "", ""},
      {"hitShake", "命中震屏", "f", "基础数值", "70", "", ""},
      {"despawnShake", "消散震屏", "f", "基础数值", "70", "", ""},
      {"hitColor", "命中颜色", "s", "命中与音效", "100", "", ""},
      {"hitEffect", "命中特效", "s", "命中与音效", "130", "内容名;持续射线建议用 hitLaser/无(淡特效)——hitMeltdown 等剧烈爆炸每帧触发会呈现'炮弹落地'观感", ""},
      {"despawnEffect", "消散特效", "s", "命中与音效", "130", "内容名", ""},
      {"shootEffect", "出射特效", "s", "命中与音效", "130", "内容名", ""},
      {"smokeEffect", "烟雾特效", "s", "命中与音效", "130", "内容名", ""},
      {"chargeEffect", "蓄力特效", "s", "命中与音效", "130", "内容名", ""},
      {"hitSound", "命中音效", "s", "命中与音效", "130", "已移至贴图音效界面", "none"},
      {"hitSoundVolume", "命中音量", "f", "命中与音效", "70", "已移至贴图音效界面", "none"},
      {"hitSoundPitch", "命中音调", "f", "命中与音效", "70", "已移至贴图音效界面", "none"},
      {"hitSoundPitchRange", "命中音调范围", "f", "命中与音效", "70", "已移至贴图音效界面", "none"},
      {"shootSound", "出射音效", "s", "命中与音效", "130", "已移至贴图音效界面", "none"},
      {"despawnSound", "消散音效", "s", "命中与音效", "130", "已移至贴图音效界面", "none"},
      {"status", "状态效果", "s", "状态与倍率", "110", "内容名", ""},
      {"statusDuration", "状态时长", "f", "状态与倍率", "70", "", ""},
      {"statusChance", "状态概率", "f", "状态与倍率", "70", "", ""},
      {"reloadMultiplier", "装填倍率", "f", "状态与倍率", "70", "", ""},
      {"ammoMultiplier", "弹药倍率", "f", "状态与倍率", "70", "", ""},
      {"buildingDamageMultiplier", "建筑伤害倍率", "f", "状态与倍率", "80", "", ""},
      {"shieldDamageMultiplier", "护盾伤害倍率", "f", "状态与倍率", "80", "", ""},
      {"maxDamageFraction", "单次伤害上限", "f", "显示与特性", "80", "", ""},
      {"optimalLifeFract", "最佳命中时点", "f", "显示与特性", "80", "", ""},
      {"layer", "绘制层级", "f", "显示与特性", "70", "", ""},
      {"showStats", "显示数值", "b", "显示与特性", "0", "", ""},
      {"displayAmmoMultiplier", "显示弹药倍率", "b", "状态与倍率", "0", "", ""},
      {"setDefaults", "套用默认值", "b", "显示与特性", "0", "", ""},
      {"underwater", "不被水拦截", "b", "显示与特性", "0", "", ""},
      {"hittable", "可被拦截", "b", "显示与特性", "0", "", ""},
      {"reflectable", "可被反弹", "b", "显示与特性", "0", "", ""},
      {"absorbable", "可被吸收", "b", "显示与特性", "0", "", ""},
      {"laserAbsorb", "被激光吸收", "b", "显示与特性", "0", "", ""},
      {
            "laserBullet",
            "按激光规则处理",
            "b",
            "射线",
            "0",
            "标记该子弹走激光碰撞/吸收规则（游戏 Bullet 类读取）；普通弹丸不需要",
            "laser;continuousLaser;continuousFlame;continuous;point;rail;sap;shrapnel"
      },
      {"instantDisappear", "立即消失", "b", "显示与特性", "0", "", ""},
      {"createChance", "生成概率", "f", "基础数值", "70", "", ""},
      {"minRangeChange", "最小射程变化", "f", "范围与瞄准", "80", "", ""},
      {"rangeChange", "射程变化", "f", "范围与瞄准", "70", "", ""},
      {"rangeOverride", "射程覆盖", "f", "范围与瞄准", "70", "", ""},
      {"extraRangeMargin", "射程余量", "f", "范围与瞄准", "70", "", ""},
      {"followAimSpeed", "跟随瞄准速度", "f", "范围与瞄准", "80", "", ""},
      {"ignoreSpawnAngle", "忽略出射角", "b", "范围与瞄准", "0", "", ""},
      {"faceOutwards", "朝外", "b", "范围与瞄准", "0", "", ""},
      {"hitUnder", "可打地下", "b", "范围与瞄准", "0", "", ""},
      {"targetBlocks", "可打建筑", "b", "范围与瞄准", "0", "", ""},
      {"targetMissiles", "可打导弹", "b", "范围与瞄准", "0", "", ""},
      {"killShooter", "自杀攻击", "b", "范围与瞄准", "0", "", ""},
      {"impact", "命中即爆", "b", "范围与瞄准", "0", "", ""},
      {"rotateSpeed", "自转速度", "f", "通用", "70", "弹体旋转速度", ""},
      {"lifeScaleRandMin", "寿命随机下限", "f", "通用", "70", "0~1，与上限配合", ""},
      {"lifeScaleRandMax", "寿命随机上限", "f", "通用", "70", "0~1", ""},
      {"velocityScaleRandMin", "速度随机下限", "f", "通用", "70", "0~1，与上限配合", ""},
      {"velocityScaleRandMax", "速度随机上限", "f", "通用", "70", "0~1", ""},
      {"pierce", "穿透", "b", "穿透", "0", "弹丸逐次命中穿透（激光类无效）", "ball;artillery;flak;empty;missile;point;rail;shrapnel;sap;multi;emp"},
      {"pierceCap", "穿透上限", "i", "穿透", "70", "激光=可贯穿单位数上限", ""},
      {"pierceBuilding", "穿透建筑", "b", "穿透", "0", "", "rail"},
      {"pierceArmor", "无视护甲", "b", "穿透", "0", "伤害无视目标护甲", ""},
      {"removeAfterPierce", "穿透后消失", "b", "穿透", "0", "弹丸类：穿透后立即消失（激光类无效）", "ball;artillery;flak;empty;missile;point;rail;shrapnel;sap;multi;emp"},
      {"pierceDamageFactor", "穿透伤害衰减", "f", "穿透", "70", "弹丸类：每穿透一个目标伤害倍率（激光类无效）", "ball;artillery;flak;empty;missile;point;rail;shrapnel;sap;multi;emp"},
      {"pierceFragCap", "穿透分裂上限", "i", "穿透", "70", "弹丸类：穿透时分裂上限（激光类无效）", "ball;artillery;flak;empty;missile;point;rail;shrapnel;sap;multi;emp"},
      {"armorMultiplier", "护甲倍率", "f", "穿透", "70", "伤害×护甲权重（通用）", ""},
      {"blockArmorMultiplier", "建筑护甲倍率", "f", "穿透", "80", "对建筑伤害×护甲权重（通用）", ""},
      {
            "fragBullets",
            "分裂数量",
            "i",
            "命中分裂",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragBullet",
            "分裂子弹本体",
            "o",
            "命中分裂",
            "0",
            "点[编辑]配置那颗子弹",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragSpread",
            "分裂散布",
            "f",
            "命中分裂",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragRandomSpread",
            "分裂随机散布",
            "f",
            "命中分裂",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragAngle",
            "分裂角度",
            "f",
            "命中分裂",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragVelocityMin",
            "分裂速度下限",
            "f",
            "命中分裂",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragVelocityMax",
            "分裂速度上限",
            "f",
            "命中分裂",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragLifeMin",
            "分裂寿命下限",
            "f",
            "命中分裂",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragLifeMax",
            "分裂寿命上限",
            "f",
            "命中分裂",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragOffsetMin",
            "分裂偏移下限",
            "f",
            "命中分裂",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragOffsetMax",
            "分裂偏移上限",
            "f",
            "命中分裂",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragOnHit",
            "命中时分裂",
            "b",
            "命中分裂",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragOnDespawn",
            "消散时分裂",
            "b",
            "命中分裂",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "fragOnAbsorb",
            "被吸收时分裂",
            "b",
            "命中分裂",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {
            "delayFrags",
            "延迟分裂",
            "b",
            "命中分裂",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap;liquid;fire;emp;multi;lightning;point2"
      },
      {"bulletInterval", "间隔秒数", "f", "间隔弹", "70", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {"intervalBullets", "间隔弹数量", "i", "间隔弹", "70", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {"intervalBullet", "间隔弹本体", "o", "间隔弹", "0", "点[编辑]配置那颗子弹", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {"intervalSpread", "间隔弹散布", "f", "间隔弹", "70", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {"intervalRandomSpread", "间隔弹随机散布", "f", "间隔弹", "80", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {"intervalAngle", "间隔弹角度", "f", "间隔弹", "70", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {"intervalDelay", "间隔弹延迟", "f", "间隔弹", "70", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {"spawnBulletRandomSpread", "子弹出随机散布", "f", "间隔弹", "90", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;sap;emp;multi;lightning"},
      {
            "trailColor",
            "尾迹颜色",
            "s",
            "尾迹",
            "100",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailWidth",
            "尾迹宽度",
            "f",
            "尾迹",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailLength",
            "尾迹长度",
            "i",
            "尾迹",
            "60",
            ">0 才画尾迹",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailChance",
            "尾迹概率",
            "f",
            "尾迹",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailInterval",
            "尾迹间隔",
            "f",
            "尾迹",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailMinVelocity",
            "尾迹最低速度",
            "f",
            "尾迹",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailSpread",
            "尾迹散布",
            "f",
            "尾迹",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailParam",
            "尾迹参数",
            "f",
            "尾迹",
            "60",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailRotation",
            "尾迹随朝向",
            "b",
            "尾迹",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailEffect",
            "尾迹特效",
            "s",
            "尾迹",
            "120",
            "内容名",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailSinMag",
            "尾迹波动幅度",
            "f",
            "尾迹",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailSinScl",
            "尾迹波动频率",
            "f",
            "尾迹",
            "70",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "trailInterp",
            "尾迹插值曲线",
            "s",
            "尾迹",
            "100",
            "linear/in/out/…",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {"incendAmount", "点燃量", "i", "燃烧", "60", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;fire;emp;liquid"},
      {"incendSpread", "点燃扩散", "f", "燃烧", "60", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;fire;emp;liquid"},
      {"incendChance", "点燃概率", "f", "燃烧", "60", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;fire;emp;liquid"},
      {"makeFire", "留下火焰", "b", "燃烧", "0", "", "ball;artillery;flak;empty;missile;laser;point;rail;shrapnel;fire;emp;liquid"},
      {"splashDamage", "溅射伤害", "f", "溅射", "70", "", "artillery;flak;empty;emp;ball;lbolt;point2;driver"},
      {"splashDamageRadius", "溅射半径", "f", "溅射", "70", "", "artillery;flak;empty;emp;ball;lbolt;point2;driver"},
      {"splashDamagePierce", "溅射穿甲", "b", "溅射", "0", "", "artillery;flak;empty;ball"},
      {"scaledSplashDamage", "溅射随距离衰减", "b", "溅射", "0", "", "artillery;flak;empty;ball"},
      {"maxRange", "最大射程", "f", "溅射", "70", "", ""},
      {"range", "射程（只读参考）", "f", "溅射", "80", "由速度/寿命推算", ""},
      {"homingPower", "追踪力度", "f", "追踪", "70", "", "missile;ball;point2"},
      {"homingRange", "追踪范围", "f", "追踪", "70", "", "missile;ball;point2"},
      {"homingDelay", "追踪延迟", "f", "追踪", "70", "", "missile;ball;point2"},
      {"unitSort", "目标排序方式", "s", "追踪", "110", "如 closest", "missile;ball;point2"},
      {"healPercent", "治疗%", "f", "治疗", "60", "", "ball;artillery;emp;point;continuous;continuousLaser;laser;lbolt"},
      {"healAmount", "治疗量", "f", "治疗", "60", "", "ball;artillery;emp;point;continuous;continuousLaser;laser;lbolt"},
      {"lifesteal", "吸血", "f", "治疗", "60", "", "ball;artillery;emp;point;continuous;continuousLaser;laser;lbolt"},
      {"healColor", "治疗颜色", "s", "治疗", "100", "", "ball;artillery;emp;point;continuous;continuousLaser;laser;lbolt"},
      {"healEffect", "治疗特效", "s", "治疗", "130", "内容名", "ball;artillery;emp;point;continuous;continuousLaser;laser;lbolt"},
      {"healSound", "治疗音效", "s", "治疗", "130", "内容名", "ball;artillery;emp;point;continuous;continuousLaser;laser;lbolt"},
      {"healSoundVolume", "治疗音量", "f", "治疗", "70", "", "ball;artillery;emp;point;continuous;continuousLaser;laser;lbolt"},
      {"lightning", "命中放电数量", "i", "闪电", "60", "弹丸命中时放电道数（闪电类无效）", "ball;artillery;missile;emp"},
      {"lightningLength", "闪电长度", "i", "闪电", "60", "", "lightning;ball;artillery;missile;emp"},
      {"lightningLengthRand", "闪电长度随机", "i", "闪电", "70", "", "lightning;ball;artillery;missile;emp"},
      {"lightningDamage", "命中放电伤害", "f", "闪电", "70", "弹丸命中放电伤害（闪电类无效）", "ball;artillery;missile;emp"},
      {"lightningColor", "闪电颜色", "s", "闪电", "100", "", "lightning;ball;artillery;missile;emp"},
      {"lightningCone", "放电锥角", "f", "闪电", "70", "弹丸命中放电锥角（闪电类无效）", "ball;artillery;missile;emp"},
      {"lightningAngle", "放电角度", "f", "闪电", "70", "弹丸命中放电角度（闪电类无效）", "ball;artillery;missile;emp"},
      {"lightningType", "电弧子弹类型", "s", "闪电", "130", "电弧实际子弹（决定伤害/特效，留空=默认电弧）", "lightning;ball;artillery;missile;emp"},
      {
            "lightRadius",
            "光照半径",
            "f",
            "光照",
            "70",
            "",
            "ball;artillery;missile;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;lightning;emp;fire;liquid;multi;empty;flak"
      },
      {
            "lightOpacity",
            "光照不透明度",
            "f",
            "光照",
            "70",
            "",
            "ball;artillery;missile;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;lightning;emp;fire;liquid;multi;empty;flak"
      },
      {
            "lightColor",
            "光照颜色",
            "s",
            "光照",
            "100",
            "",
            "ball;artillery;missile;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;lightning;emp;fire;liquid;multi;empty;flak"
      },
      {"suppressionRange", "压制范围", "f", "压制", "70", "", "emp;lightning;continuous"},
      {"suppressionDuration", "压制时长", "f", "压制", "70", "", "emp;lightning;continuous"},
      {"suppressionEffectChance", "压制触发概率", "f", "压制", "80", "", "emp;lightning;continuous"},
      {"suppressColor", "压制颜色", "s", "压制", "100", "", "emp;lightning;continuous"},
      {"puddles", "液滩数量", "i", "液滩", "60", "", "liquid;fire;ball;artillery"},
      {"puddleRange", "液滩范围", "f", "液滩", "70", "", "liquid;fire;ball;artillery"},
      {"puddleAmount", "液滩液量", "f", "液滩", "70", "", "liquid;fire;ball;artillery"},
      {"puddleLiquid", "液滩液体", "s", "液滩", "110", "内容名", "liquid;fire;ball;artillery"},
      {"statLiquidConsumed", "消耗液体量", "f", "液滩", "80", "", "liquid"},
      {"sticky", "粘附目标", "b", "粘附", "0", "", "ball;artillery;missile;flak"},
      {"stickyExtraLifetime", "粘附延长寿命", "f", "粘附", "80", "", "ball;artillery;missile;flak"},
      {"circleShooter", "环形发射", "b", "环形发射", "0", "", "ball;artillery;missile;laser;point;emp;flak;multi;empty"},
      {"circleShooterRadius", "环半径", "f", "环形发射", "70", "", "ball;artillery;missile;laser;point;emp;flak;multi;empty"},
      {"circleShooterRadiusSmooth", "环半径平滑", "f", "环形发射", "80", "", "ball;artillery;missile;laser;point;emp;flak;multi;empty"},
      {"circleShooterRotateSpeed", "环旋转速度", "f", "环形发射", "80", "", "ball;artillery;missile;laser;point;emp;flak;multi;empty"},
      {"spawnUnit", "生成单位", "s", "生成单位", "120", "内容名", "ball;artillery;missile;empty;flak;emp;multi;point2"},
      {"despawnUnit", "消散生成单位", "s", "生成单位", "120", "内容名", "ball;artillery;missile;empty;flak;emp;multi;point2"},
      {"despawnUnitCount", "生成数量", "i", "生成单位", "70", "", "ball;artillery;missile;empty;flak;emp;multi;point2"},
      {"despawnUnitChance", "生成概率", "f", "生成单位", "70", "", "ball;artillery;missile;empty;flak;emp;multi;point2"},
      {"despawnUnitRadius", "生成半径", "f", "生成单位", "70", "", "ball;artillery;missile;empty;flak;emp;multi;point2"},
      {
            "collides",
            "可命中任何目标",
            "b",
            "可命中",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "collidesTiles",
            "命中方块",
            "b",
            "可命中",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "collidesAir",
            "命中空中单位",
            "b",
            "可命中",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "collidesGround",
            "命中地面单位",
            "b",
            "可命中",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "collidesTeam",
            "命中友军",
            "b",
            "可命中",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "collideFloor",
            "命中地面层",
            "b",
            "可命中",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {
            "collideTerrain",
            "命中地形墙",
            "b",
            "可命中",
            "0",
            "",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      },
      {"width", "弹宽", "f", "弹丸外形", "60", "", "ball;artillery;flak;missile;lbolt"},
      {"height", "弹高", "f", "弹丸外形", "60", "", "ball;artillery;flak;missile;lbolt"},
      {"sprite", "贴图", "s", "弹丸外形", "120", "不给则用初始弹药贴图（同名 png / 原版 bullet）", "ball;artillery;flak;missile;point;sap;driver"},
      {"backSprite", "背面贴图", "s", "弹丸外形", "120", "", "ball;artillery;missile"},
      {"shrinkX", "横向收缩", "f", "弹丸外形", "60", "", "ball;artillery"},
      {"shrinkY", "纵向收缩", "f", "弹丸外形", "60", "", "ball;artillery;missile"},
      {"shrinkInterp", "收缩曲线", "s", "弹丸外形", "100", "linear/in/out…", "ball;artillery"},
      {"spin", "自旋速度", "f", "弹丸外形", "60", "", "ball"},
      {"rotationOffset", "自旋偏移", "f", "弹丸外形", "60", "", "ball"},
      {"frontColor", "前色", "s", "弹丸外形", "100", "如 ffaa00", "ball;artillery;missile"},
      {"backColor", "后色", "s", "弹丸外形", "100", "", "ball;artillery;missile"},
      {"mixColorFrom", "混色起点", "s", "弹丸外形", "100", "", "ball"},
      {"mixColorTo", "混色终点", "s", "弹丸外形", "100", "", "ball"},
      {"length", "光柱长度", "f", "射线", "70", "已移至贴图音效界面·视觉尺寸", "none"},
      {"width", "光柱宽度", "f", "射线", "70", "已移至贴图音效界面·视觉尺寸", "none"},
      // 11/5：火焰射线(newtest.FlameRayBulletType) 的粒子群参数。原版 Fx.shootSmallFlame 密度/颜色/
      //       扩散距离写死，自定义类把这几项做成字段，编辑后立即改变游玩时喷出的特效；
      //       length 同时是空子弹判伤距离与粒子群铺开长度（见 FlameRayBulletType.flameSpreadLength）。
      {"flameParticles", "火焰粒子密度", "i", "射线", "60", "沿整条 length 射线铺开的小圆粒子总数（原版固定 12；射程变长时建议同步加大）", "continuous"},
      {"flameColorFrom", "火焰粒子起始色", "s", "射线", "100", "十六进制，如 ffdd55", "continuous"},
      {"flameColorMid", "火焰粒子中间色", "s", "射线", "100", "十六进制，如 db401c", "continuous"},
      {"flameColorTo", "火焰粒子末端色", "s", "射线", "100", "十六进制，如 b4b4b4", "continuous"},
      {"lengthFalloff", "长度衰减", "f", "射线", "70", "", "laser"},
      {"sideLength", "侧翼长度", "f", "射线", "70", "", "laser"},
      {"sideWidth", "侧翼宽度", "f", "射线", "70", "", "laser"},
      {"sideAngle", "侧翼角度", "f", "射线", "70", "", "laser"},
      {"laserEffect", "激光特效", "s", "射线", "130", "内容名", "laser"},
      {"largeHit", "大型命中", "b", "射线", "0", "", "laser;continuous;continuousLaser"},
      {"colors", "颜色序列", "c", "射线", "130", "如 ffffff,ff0000", "laser;continuousLaser;continuousFlame"},
      {"serrations", "锯齿数", "i", "射线", "60", "", "shrapnel"},
      {"serrationWidth", "锯齿宽度", "f", "射线", "70", "", "shrapnel"},
      {"serrationSpacing", "锯齿间距", "f", "射线", "70", "", "shrapnel"},
      {"serrationLenScl", "锯齿长度缩放", "f", "射线", "80", "", "shrapnel"},
      {"serrationSpaceOffset", "锯齿间距偏移", "f", "射线", "80", "", "shrapnel"},
      {"serrationFadeOffset", "锯齿淡出偏移", "f", "射线", "80", "", "shrapnel"},
      {"hitLarge", "大型命中（破片）", "b", "射线", "0", "", "shrapnel"},
      {"fromColor", "起始颜色", "s", "射线", "100", "", "shrapnel"},
      {"toColor", "末端颜色", "s", "射线", "100", "", "shrapnel"},
      {"sapStrength", "吸取强度", "f", "射线", "70", "", "sap"},
      {"lengthRand", "长度随机", "f", "射线", "70", "", "sap"},
      {"laserRegion", "激光贴图", "s", "射线", "110", "", "sap"},
      {"laserEndRegion", "激光末端贴图", "s", "射线", "120", "", "sap"},
      {"color", "颜色", "s", "射线", "100", "", "point;sap"},
      {"laser", "激光贴图", "s", "射线", "110", "", "point"},
      {"laserEnd", "激光末端贴图", "s", "射线", "120", "", "point"},
      {"beamEffect", "光束特效", "s", "射线", "130", "内容名", "point"},
      {"beamEffectInterval", "光束特效间隔", "f", "射线", "80", "", "point"},
      {"beamEffectSize", "光束特效大小", "f", "射线", "80", "", "point"},
      {"damageInterval", "伤害间隔", "f", "射线", "70", "越小伤害越密", "continuous;continuousLaser;point"},
      {"continuous", "持续伤害模式", "b", "射线", "0", "勾选=存在期间持续伤害;不勾=射出瞬间只造成一次伤害", "continuous;continuousLaser;continuousFlame"},
      {"timescaleDamage", "随帧率缩放", "b", "射线", "0", "", "continuous"},
      {"shake", "屏幕震动", "f", "射线", "70", "", "continuous;continuousLaser;point"},
      {"divisions", "分段数", "i", "射线", "60", "", "continuousLaser;continuousFlame"},
      {"oscMag", "抖动幅度", "f", "射线", "70", "", "continuousLaser;continuousFlame;point"},
      {"oscScl", "抖动频率", "f", "射线", "70", "", "continuousLaser;continuousFlame;point"},
      {"lightStroke", "光晕宽度", "f", "射线", "70", "", "continuousLaser;continuousFlame"},
      {"backLength", "后端长度", "f", "射线", "70", "", "continuousLaser"},
      {"frontLength", "前端长度", "f", "射线", "70", "", "continuousLaser"},
      {"fadeTime", "淡出时间", "f", "射线", "70", "", "continuousLaser"},
      {"strokeFrom", "起始线宽", "f", "射线", "70", "", "continuousLaser"},
      {"strokeTo", "末端线宽", "f", "射线", "70", "", "continuousLaser"},
      {"pointyScaling", "尖端缩放", "f", "射线", "70", "", "continuousLaser"},
      {"drawFlare", "绘制焰口", "b", "射线", "0", "", "continuousFlame"},
      {"flareColor", "焰口颜色", "s", "射线", "100", "", "continuousFlame"},
      {"flareLength", "焰口长度", "f", "射线", "70", "", "continuousFlame"},
      {"flareWidth", "焰口宽度", "f", "射线", "70", "", "continuousFlame"},
      {"flareRotSpeed", "焰口转速", "f", "射线", "70", "", "continuousFlame"},
      {"rotateFlare", "焰口随转", "b", "射线", "0", "", "continuousFlame"},
      {"flareInnerScl", "焰口内缩放", "f", "射线", "70", "", "continuousFlame"},
      {"flareInnerLenScl", "焰口内长缩放", "f", "射线", "80", "", "continuousFlame"},
      {"flareLayer", "焰口图层", "f", "射线", "70", "", "continuousFlame"},
      {"lengthInterp", "长度插值", "s", "射线", "100", "", "continuousFlame"},
      {"lengthWidthPans", "长度宽度曲线", "s", "射线", "120", "", "continuousFlame"},
      {"lineEffect", "线条特效", "s", "射线", "130", "内容名", "rail"},
      {"pointEffect", "点特效", "s", "射线", "130", "内容名", "rail"},
      {"endEffect", "末端特效", "s", "射线", "130", "内容名", "rail"},
      {"pierceEffect", "穿透特效", "s", "射线", "130", "内容名", "rail"},
      {"pointEffectSpace", "菱形间距", "f", "射线", "70", "菱形光迹的世界单位间距，同时决定菱形大小（0.84×间距）", "rail"},
      {"trailSpacing", "尾迹间距", "f", "射线", "70", "", "point2"},
      {"explodeRange", "爆炸半径", "f", "防空弹", "70", "", "flak"},
      {"explodeDelay", "爆炸延迟", "f", "防空弹", "70", "", "flak"},
      {"flakDelay", "高射延迟", "f", "防空弹", "70", "", "flak"},
      {"flakInterval", "高射间隔", "f", "防空弹", "70", "", "flak"},
      {"trailMult", "尾迹倍率", "f", "炮弹", "70", "", "artillery"},
      {"trailSize", "尾迹尺寸", "f", "炮弹", "70", "", "artillery"},
      {"liquid", "液体内容名", "s", "液体火焰", "110", "如 water/slag，必填", "liquid"},
      {"puddleSize", "液滩大小", "f", "液体火焰", "70", "", "liquid"},
      {"orbSize", "液球大小", "f", "液体火焰", "70", "", "liquid;sliquid"},
      {"boilTime", "蒸发时间", "f", "液体火焰", "70", "", "liquid"},
      {"radius", "范围半径", "f", "液体火焰", "70", "", "fire;emp"},
      {"colorFrom", "火焰起始色", "s", "液体火焰", "100", "", "fire"},
      {"colorMid", "火焰中间色", "s", "液体火焰", "100", "", "fire"},
      {"colorTo", "火焰末端色", "s", "液体火焰", "100", "", "fire"},
      {"velMin", "最慢速度", "f", "液体火焰", "70", "", "fire"},
      {"velMax", "最快速度", "f", "液体火焰", "70", "", "fire"},
      {"fireEffectChance", "火焰特效概率", "f", "液体火焰", "80", "", "fire"},
      {"fireEffectChance2", "火焰特效概率2", "f", "液体火焰", "80", "", "fire"},
      {"fireTrailChance", "火焰尾迹概率", "f", "液体火焰", "80", "", "fire"},
      {"trailEffect2", "第二尾迹特效", "s", "液体火焰", "130", "内容名", "fire"},
      {"applyEffect", "命中特效", "s", "电磁", "130", "内容名", "emp"},
      {"chainEffect", "连锁特效", "s", "电磁", "130", "内容名", "emp"},
      {"hitPowerEffect", "电力命中特效", "s", "电磁", "130", "内容名", "emp"},
      {"hitUnits", "影响单位", "b", "电磁", "0", "", "emp"},
      {"powerDamageScl", "电力伤害系数", "f", "电磁", "80", "", "emp"},
      {"unitDamageScl", "单位伤害系数", "f", "电磁", "80", "", "emp"},
      {"powerSclDecrease", "系数递减", "f", "电磁", "70", "", "emp"},
      {"timeDuration", "瘫痪时长", "f", "电磁", "70", "", "emp"},
      {"timeIncrease", "时长增量", "f", "电磁", "70", "", "emp"},
      {"repeat", "重复次数", "i", "多发弹", "60", "", "multi"},
      {"bullets", "多发子弹列表", "o", "子弹库", "0", "点[编辑]配置子弹（只编辑第 1 个，多元素请直接改 json）", "multi"},
      {
            "spawnBullets",
            "死亡生成子弹",
            "o",
            "子弹库",
            "0",
            "点[编辑]配置子弹（只编辑第 1 个）",
            "ball;artillery;flak;empty;missile;laser;continuous;continuousLaser;continuousFlame;point;point2;rail;shrapnel;sap;liquid;fire;emp;multi;lightning"
      }
   };
   private static final Map<String, Set<String>> FIELD_CACHE = new ConcurrentHashMap<>();
   static final String[][] MAJOR_GROUPS = new String[][]{
      {"kinetic", "通用;基础数值;命中与音效;状态与倍率;范围与瞄准;显示与特性;弹丸外形;可命中;穿透;溅射;命中分裂;间隔弹;追踪;尾迹;电磁;子弹库"},
      {"ray", "通用;基础数值;命中与音效;状态与倍率;范围与瞄准;显示与特性;射线;可命中;穿透;溅射;压制;光照"},
      {"fluid", "通用;基础数值;命中与音效;状态与倍率;范围与瞄准;显示与特性;液体火焰;液滩;可命中;溅射;燃烧;光照"},
      {"bolt", "通用;基础数值;命中与音效;状态与倍率;范围与瞄准;显示与特性;闪电;可命中;溅射;压制;光照"}
   };
   static final Map<String, Set<String>> DENY_GROUPS;
   static final String[][] MAJOR_CLASSES = new String[][]{
      {
            "kinetic",
            "弹丸类",
            "ball;lbolt;artillery;flak;missile;point2;multi;empty;driver;emp",
            "普通弹丸/炮弹/防空弹/导弹/点弹/多发弹/纯爆炸/占位/电磁脉冲 —— 爆炸=「溅射」组参数；电磁瘫痪=选电磁脉冲类型；对空对地由「碰撞」组决定"
      },
      {"ray", "射线类", "laser;continuous;continuousLaser;continuousFlame;point;rail;shrapnel;sap", "线段/射线/光束/轨道炮/破片/吸取——线段=延长弹丸一次性命中；射线=从开火点持续照射"},
      {"fluid", "液体弹药", "liquid;sliquid;fire", "液体弹（水/岩浆）与火焰弹"},
      {"bolt", "闪电类", "lightning", "瞬间电弧（无弹体）"}
   };
   static final String[][] MAJOR_REP = new String[][]{
      {"kinetic", "BasicBulletType"}, {"ray", "ContinuousLaserBulletType"}, {"fluid", "LiquidBulletType"}, {"bolt", "LightningBulletType"}
   };
   static final TextField[] previewRotFld = new TextField[]{null};

   static void rebuildParams(AmmoEditorUI.Row var0) {
      if (var0 != null && var0.paramHost != null) {
         try {
            var0.paramHost.clearChildren();
            var0.params.clear();
            var0.paramsBool.clear();
            var0.paramGroups.clear();
            if (var0.typeLabel != null && var0.type != null) {
               var0.typeLabel.setText("[white]" + var0.type.getText().trim() + "[]");
            }
            // 11/15 兵工厂：类型切换后同步 reload 标题（装填(帧) ↔ 制造速率(帧)）
            if (var0.reloadLabel != null) {
               var0.reloadLabel.setText(reloadLabelText(var0));
            }

            buildParamGroups(var0, var0.paramHost, var0.isWeapons);
         } catch (Throwable var2) {
         }
      }
   }

   static TextField paramField(AmmoEditorUI.Row var0, String var1) {
      if (var0 != null && var1 != null) {
         TextField var2 = var0.params.get(var1);
         if (var2 == null) {
            var2 = new TextField("");
            var0.params.put(var1, var2);
         }

         return var2;
      } else {
         return null;
      }
   }

   static CheckBox paramBool(AmmoEditorUI.Row var0, String var1, String var2) {
      if (var0 != null && var1 != null) {
         CheckBox var3 = var0.paramsBool.get(var1);
         if (var3 == null) {
            var3 = new CheckBox(var2);
            var0.paramsBool.put(var1, var3);
         }

         return var3;
      } else {
         return null;
      }
   }

   /**
    * 11/25 持续射线「寿命」保存修复（只改弹药面板的数据通路，不动布局）：
    *   顶部的 伤害/速度/寿命/弹宽/弹高/光柱长/击中效果/贴图 与参数组里的同名字段是**两个不同的输入框**，
    *   却写同一个 json 键。保存时 overlayBulletValues 先写顶部行的值、后写 params 里的值，
    *   参数组里那个没被用户碰过的旧文本会把刚输入的值顶掉 —— 现象就是「寿命改成多少，存完还是 120」。
    *   这里让两处双向镜像：改任一处另一处立刻同步，保存时两处文本一致，谁先写谁后写都不影响结果。
    */
   static TextField topField(AmmoEditorUI.Row var0, String var1) {
      if (var0 == null || var1 == null) {
         return null;
      }

      switch (var1) {
         case "damage":
            return var0.damage;
         case "speed":
            return var0.speed;
         case "lifetime":
            return var0.lifetime;
         case "width":
            return var0.bw;
         case "height":
            return var0.bh;
         case "length":
            return var0.length;
         case "sprite":
            return var0.sprite;
         case "hitEffect":
            return var0.hitEffect;
         default:
            return null;
      }
   }

   /**
    * 镜像用纯函数（无控件依赖，SimPlayTest 可直接断言）：对方文本与自己的不同才需要写，
    * 相同就返回 null —— 这条「相同不写」是 setText 会触发 changed 时不死循环的唯一保证。
    */
   public static String mirrorTextOf(String var0, String var1) {
      if (var0 == null) {
         var0 = "";
      }

      return var0.equals(var1 == null ? "" : var1) ? null : var0;
   }

   /**
    * 装顶部行 ↔ 参数组同名框的镜像监听。
    * var3=true 表示 var2 是参数组里的框：参数值（json 回填 / 类型预设）权威，先把顶部框对齐；
    * 顶部框那一侧只装监听、不回灌，免得把参数组刚填的预设值冲掉。
    * 顶部行没有这个键（比如武器行的 reload）时直接不装，避免挂一堆空监听。
    */
   static void linkTopParam(AmmoEditorUI.Row var0, String var1, TextField var2, boolean var3) {
      if (var0 == null || var1 == null || var2 == null) {
         return;
      }

      TextField var4 = topField(var0, var1);
      if (var4 == null) {
         return;
      }

      if (var3) {
         String var5 = var2.getText();
         if (var5 != null && !var5.isEmpty() && !var5.equals(var4.getText())) {
            var4.setText(var5);
         }
      }

      var2.changed(() -> {
         TextField var5 = var0.params.get(var1);
         TextField var6 = var4 == var2 ? var5 : var4;
         if (var6 != null && var6 != var2) {
            String var7 = mirrorTextOf(var2.getText(), var6.getText());
            if (var7 != null) {
               var6.setText(var7);
            }
         }
      });
   }

   static String fieldOwner(String var0) {
      switch (var0) {
         case "width":
         case "height":
         case "sprite":
         case "backSprite":
         case "frontColor":
         case "backColor":
         case "mixColorFrom":
         case "mixColorTo":
         case "shrinkX":
         case "shrinkY":
         case "spin":
         case "rotationOffset":
            return "弹丸外形(BasicBulletType)";
         case "trailMult":
         case "trailSize":
            return "炮弹";
         case "explodeDelay":
         case "explodeRange":
         case "flakDelay":
         case "flakInterval":
            return "防空弹";
         case "liquid":
         case "puddleSize":
         case "orbSize":
         case "boilTime":
            return "液体弹药";
         case "colorFrom":
         case "colorMid":
         case "colorTo":
         case "radius":
         case "fireEffectChance":
         case "fireEffectChance2":
         case "fireTrailChance":
         case "trailEffect2":
         case "velMin":
         case "velMax":
            return "火焰弹药";
         case "length":
         case "lengthFalloff":
         case "sideLength":
         case "sideWidth":
         case "sideAngle":
         case "lightningSpacing":
         case "lightningDelay":
         case "lightningAngleRand":
         case "largeHit":
         case "laserEffect":
         case "colors":
            return "射线光束";
         case "backLength":
         case "frontLength":
         case "fadeTime":
         case "strokeFrom":
         case "strokeTo":
         case "pointyScaling":
         case "divisions":
         case "oscMag":
         case "oscScl":
         case "lightStroke":
         case "drawFlare":
         case "flareColor":
         case "flareLength":
         case "flareWidth":
         case "flareRotSpeed":
         case "flareInnerScl":
         case "flareInnerLenScl":
         case "flareLayer":
         case "rotateFlare":
         case "lengthInterp":
         case "lengthWidthPans":
         case "continuous":
         case "damageInterval":
         case "timescaleDamage":
         case "shake":
            return "持续光束";
         case "beamEffect":
         case "beamEffectInterval":
         case "beamEffectSize":
         case "laser":
         case "laserEnd":
         case "color":
            return "点激光";
         case "endEffect":
         case "lineEffect":
         case "pierceEffect":
         case "pointEffect":
         case "pointEffectSpace":
            return "轨道炮";
         case "laserRegion":
         case "laserEndRegion":
         case "lengthRand":
         case "sapStrength":
            return "吸取射线";
         case "serrations":
         case "serrationWidth":
         case "serrationSpacing":
         case "serrationLenScl":
         case "serrationSpaceOffset":
         case "serrationFadeOffset":
         case "hitLarge":
         case "fromColor":
         case "toColor":
            return "破片射线";
         case "applyEffect":
         case "chainEffect":
         case "hitPowerEffect":
         case "hitUnits":
         case "powerDamageScl":
         case "powerSclDecrease":
         case "timeDuration":
         case "timeIncrease":
         case "unitDamageScl":
            return "电磁脉冲";
         case "bullets":
         case "repeat":
            return "多发弹";
         case "trailSpacing":
            return "点弹(PointBulletType)";
         default:
            return "通用(BulletType)";
      }
   }

   /**
    * 11/14 兵工厂类型判定。类名保留 newtest.SpawnUnitBulletType —— 用户工程里已经建出的
    * 111111111-bullet_Spawn*.json 的 type 就写着它，改类名会让那些文件加载时报类找不到；
    * "兵工厂"只是显示名（BULLET_TYPES 说明 / bulletTypeMeaning / 新建模板标题）。
    */
   static boolean isArmoryType(String type) {
      return type != null && type.equals("newtest.SpawnUnitBulletType");
   }

   /**
    * 11/15 兵工厂定型（第五次，也是最终形态）：兵工厂是**武器的一种**，不是弹药。
    * 原版把"不开火的武器"做成一类独立 Weapon 子类 —— mindustry/type/weapons/BuildWeapon(建造)、
    * MineWeapon(挖矿)、RepairBeamWeapon(维修光束)，它们都没有"弹药"。本工程照这个来：
    *   weapons[] 里写 { "type": "newtest.ArmoryWeapon", "reload": 40, "spawnUnit": "xxx" }
    * 没有 bullet、没有弹药文件、没有伤害/寿命/击中效果/贴图。制造速率(reload) = 造一件要多少帧。
    */
   static boolean isArmoryWeaponType(String type) {
      return type != null && type.equals("newtest.ArmoryWeapon");
   }

   /** 武器节点本身是不是兵工厂（看 weapons[] 里的 type）。 */
   static boolean weaponIsArmory(JsonValue weapon) {
      return weapon != null && weapon.isObject() && isArmoryWeaponType(weapon.getString("type", ""));
   }

   /**
    * 11/25「持续时间只受单位开火控制」的武器类型：newtest.HoldBeamWeapon。
    * 该类 alwaysContinuous=true，并在 update 里于「本帧没有开火命令」时立刻收掉存活光束，
    * 因此光束时长完全等于开火命令持续时间，与弹药 lifetime / optimalLifeFract / fadeTime 无关
    * （只靠引擎的 alwaysContinuous 做不到这一点：停火后 gen/Bullet.update 还会把 time 加到 lifetime 才删）。
    */
   static boolean isHoldBeamWeaponType(String type) {
      return type != null && type.equals("newtest.HoldBeamWeapon");
   }

   static boolean isHoldBeamWeaponNode(JsonValue weapon) {
      return weapon != null && weapon.isObject() && isHoldBeamWeaponType(weapon.getString("type", ""));
   }

   /** 勾上开关：只在「本来没有 type」或「已经是本类」时写 type，场域/兵工厂等其它写法原样不动。 */
   static boolean applyHoldBeamType(JsonValue weapon) {
      if (weapon == null || !weapon.isObject()) return false;
      String type = weapon.getString("type", "");
      if (type.isEmpty() || isHoldBeamWeaponType(type)) {
         setStr(weapon, "type", "newtest.HoldBeamWeapon");
         return true;
      }
      return false;
   }

   /** 取消勾选：只撤本类写的 type，其它武器 type 一字不动。 */
   static boolean removeHoldBeamType(JsonValue weapon) {
      if (isHoldBeamWeaponNode(weapon)) {
         weapon.remove("type");
         return true;
      }
      return false;
   }

   /**
    * 把武器节点改成/改回兵工厂写法。纯函数，打包兜底与单测共用。
    * @return 是否改动过
    */
   static boolean applyArmoryWeaponShape(JsonValue weapon, boolean armory, String spawnUnit) {
      if (weapon == null || !weapon.isObject()) return false;
      boolean changed = false;
      String unit = spawnUnit == null ? "" : spawnUnit.trim();
      if (armory) {
         if (!isArmoryWeaponType(weapon.getString("type", ""))) {
            weapon.remove("type");
            weapon.addChild("type", new JsonValue("newtest.ArmoryWeapon"));
            changed = true;
         }
         if (!unit.isEmpty() && !unit.equals(weapon.getString("spawnUnit", ""))) {
            weapon.remove("spawnUnit");
            weapon.addChild("spawnUnit", new JsonValue(unit));
            changed = true;
         }
         // 兵工厂没有子弹、也不转、不接受指令、不是持续光束
         for (String dead : new String[]{"bullet", "shootType", "_shootTypeFile", "rotate", "continuous", "controllable", "alwaysShooting"}) {
            if (weapon.get(dead) != null) {
               weapon.remove(dead);
               changed = true;
            }
         }
      } else {
         if (isArmoryWeaponType(weapon.getString("type", ""))) {
            weapon.remove("type");
            changed = true;
         }
         if (weapon.get("spawnUnit") != null) {
            weapon.remove("spawnUnit");
            changed = true;
         }
         // 11/15 新增：取消兵工厂勾选时，把快捷键字段一并撤掉（不给普通武器留无用字段）
         if (weapon.get("hotkey") != null) {
            weapon.remove("hotkey");
            changed = true;
         }
      }
      return changed;
   }

   /**
    * 11/15 兵工厂=工厂武器（用户指令：不是射击武器，是从单位生成起就一直产出单位的工厂）。
    * 引擎侧依据（反编译 mindustry.type.Weapon.java 实证）：
    *   L70  `public boolean alwaysShooting = false;`   —— 武器字段，可写进 weapons[] 节点；
    *   L309 `if (this.alwaysShooting) { mount.shoot = true; }` —— 每帧强制"要开火"，压掉目标判定结果；
    *   L355 开火总条件里 `(this.alwaysShooting || Angles.within(..., shootCone))` —— alwaysShooting 时
    *        完全绕过"目标必须在射界/朝向内"这条，也就是没有敌人、没有目标也照样每 reload 帧触发一次。
    * 因此兵工厂武器节点要写：alwaysShooting=true、controllable=false（不接受玩家/控制器指令）、
    * 删 rotate（没有目标可转）；**并删 continuous** —— 用户的崩溃日志就是它：
    *   NullPointer: Cannot assign field "aimX" because "bullet" is null
    *   Weapon.handleBullet:546 ← Weapon.bullet:512 ← Weapon.lambda$shoot$3:488
    *   handleBullet 只在 continuous=true 时写 mount.bullet.aimX，而兵工厂的子弹一旦是 null 就崩；
    *   兵工厂不是持续光束，continuous 这个字段对它没有任何意义，必须清掉（SpawnUnitBulletType 里
    *   另外做了"一定返回非 null 载体子弹"的兜底，两边都防）。
    * 反过来，弹药类型改回普通弹丸时把这些专属字段撤掉，避免残留成"永久自动开火/不受指令"。
    * @return 是否改动过（打包兜底据此决定要不要回写 json）
    */
   static boolean applyArmoryWeaponFlags(JsonValue var0, String var1) {
      if (var0 == null) return false;
      if (isArmoryType(var1)) {
         boolean var2 = false;
         if (!var0.getBoolean("alwaysShooting", false)) {
            var0.remove("alwaysShooting");
            var0.addChild("alwaysShooting", new JsonValue(true));
            var2 = true;
         }
         if (var0.get("rotate") != null) {
            var0.remove("rotate");
            var2 = true;
         }
         if (var0.get("continuous") != null) {
            var0.remove("continuous");
            var2 = true;
         }
         if (var0.getBoolean("controllable", true)) {
            var0.remove("controllable");
            var0.addChild("controllable", new JsonValue(false));
            var2 = true;
         }
         return var2;
      }
      boolean var3 = false;
      if (var0.get("alwaysShooting") != null) {
         var0.remove("alwaysShooting");
         var3 = true;
      }
      if (!var0.getBoolean("controllable", true)) {
         var0.remove("controllable");
         var3 = true;
      }
      return var3;
   }

   /**
    * 11/15：reload 字段的标题。普通弹丸仍是「装填(帧)」；兵工厂按用户定义显示「制造速率(帧)」
    * （同一个 weapon.reload 字段，60 帧 = 每秒 1 个单位，不改 json 语义、不做单位换算）。
    */
   static String reloadLabelText(AmmoEditorUI.Row var0) {
      // 11/15 兵工厂：同一个 weapon.reload 字段，勾了兵工厂就按用户定义显示「制造速率(帧)」。
      if (isArmoryRow(var0)) {
         return "制造速率(帧)";
      }
      String var1 = var0 != null && var0.type != null ? var0.type.getText().trim() : "";
      return reloadLabelForType(var1);
   }

   /** 这一行武器是不是勾成了兵工厂。 */
   static boolean isArmoryRow(AmmoEditorUI.Row var0) {
      return var0 != null && var0.isWeapons && var0.armoryChk != null && var0.armoryChk.isChecked();
   }

   /** json 里的武器节点本身是不是 ArmoryWeapon（type 字段判定，不碰 bullet）。 */
   static boolean isArmoryWeaponNode(JsonValue var0) {
      return var0 != null && var0.isObject() && isArmoryWeaponType(var0.getString("type", ""));
   }

   /** 同上，只按类型名判断（给 devtools 测试用，避免为了测一行文案去造 TextField）。 */
   static String reloadLabelForType(String var0) {
      return isArmoryType(var0) ? "制造速率(帧)" : "装填(帧)";
   }

   /**
    * 11/15 补：兵工厂的「生成间隔(秒)」→ 引擎武器 reload 帧。
    * 引擎 60 帧 = 1 秒（Mindustry 固定 60fps 逻辑帧），秒数直接乘 60 并取整。
    * 0 / 负数 / 非法输入一律按 1 秒（60 帧）处理 —— 绝不允许落到 Weapon 基类默认的 reload=1（每帧一台）。
    */
   static float armoryReloadFromSeconds(float var0) {
      if (var0 <= 0.0F) {
         return 60.0F;
      }
      return Math.max(1.0F, Math.round(var0 * 60.0F));
   }

   /** 反方向：reload 帧 → 秒（打开编辑器时回填「生成间隔(秒)」）。 */
   static float armorySecondsFromReload(float var0) {
      if (var0 <= 0.0F) {
         return 1.0F;
      }
      return var0 / 60.0F;
   }

   /** 11/15：找到某个 json 所属工程的 content/units 目录（向上找 mod.hjson，最多 6 层）。 */
   static Path unitsDirFor(Path var0) {
      try {
         Path var1 = var0 == null ? null : var0.getParent();
         for (int var2 = 0; var1 != null && var2 < 6; var2++) {
            if (Files.exists(var1.resolve("mod.hjson"))) {
               Path var3 = var1.resolve("content").resolve("units");
               return Files.isDirectory(var3) ? var3 : var1.resolve("content");
            }
            var1 = var1.getParent();
         }
      } catch (Throwable ignored) { }
      try {
         return var0 == null ? null : var0.getParent();
      } catch (Throwable ignored) { }
      return null;
   }

   /** 11/15：当前打开的 json 对应的 units 目录。 */
   static Path unitDir() {
      return unitsDirFor(curAmmoFile);
   }

   /** 读一个单位 json 的 name 字段（读不到就退回文件名去后缀）。 */
   static String unitNameOf(Path var0) {
      try {
         JsonValue var1 = new JsonReader().parse(Files.readString(var0, StandardCharsets.UTF_8));
         String var2 = var1 == null ? "" : var1.getString("name", "");
         if (var2 != null && !var2.isEmpty()) return var2;
      } catch (Throwable ignored) { }
      String var3 = var0.getFileName().toString();
      int var4 = var3.lastIndexOf('.');
      return var4 > 0 ? var3.substring(0, var4) : var3;
   }

   /**
    * 11/15：单位来源标签（纯函数，供测试断言）——
    *  ① 本工程 units 目录里的 json（即使还没被游戏加载也能选，正是这次踩坑的场景）；
    *  ② 其它来源：引擎已注册的全部单位。名字带 '-' 前缀的是某个 mod 的内容，否则是原版。
    */
   static String unitSourceOf(String var0, java.util.Collection<String> var1) {
      if (var0 == null) return "";
      if (var1 != null && var1.contains(var0)) return "本工程";
      return var0.indexOf('-') >= 0 ? "其它Mod" : "原版";
   }

   /**
    * 11/15：全部可选单位（名字 → 来源）。范围就是「引擎当前能解析到的所有单位」：
    * 原版全部 + 所有已加载 mod 的单位 + 本工程 units 目录里尚未加载的 json。
    * 结果按目录缓存，避免每敲一个字都扫盘。
    */
   static LinkedHashMap<String, String> unitCatalog(Path var0) {
      String var1 = var0 == null ? "" : var0.toString();
      LinkedHashMap<String, String> var8 = unitCache.get(var1);
      if (var8 != null) return var8;
      final LinkedHashSet<String> var9 = new LinkedHashSet<>();
      if (var0 != null) {
         try (Stream<Path> var3 = Files.list(var0)) {
            var3.filter(var4 -> var4.getFileName().toString().toLowerCase().endsWith(".json")).sorted().forEach(var4 -> {
               String var5 = unitNameOf(var4);
               if (var5 != null && !var5.isEmpty()) var9.add(var5);
            });
         } catch (Throwable ignored) { }
      }
      final LinkedHashMap<String, String> var2 = new LinkedHashMap<>();
      for (String var10 : var9) var2.put(var10, unitSourceOf(var10, var9));
      try {
         for (mindustry.type.UnitType var7 : mindustry.Vars.content.units()) {
            if (var7 == null || var7.name == null || var7.name.isEmpty() || var2.containsKey(var7.name)) continue;
            var2.put(var7.name, unitSourceOf(var7.name, var9));
         }
      } catch (Throwable ignored) { }
      unitCache.put(var1, var2);
      return var2;
   }

   /**
    * 11/15：原版单位中文名表 —— 直接取自游戏 jar 的 bundles/bundle_zh_CN.properties（键 unit.<name>.name，共 60 条）。
    * 之所以内置而不用语言包 API：本工程编译/运行用的 Mindustry.jar 里根本没有 mindustry.core.Core 这个类
    * （jar 内 mindustry/core/ 下只有 ContentLoader/UI/Renderer…），Core.bundle 直接不可用。
    */
   static final String[][] VANILLA_UNIT_CN = {
      {"dagger", "尖刀"},
      {"mace", "战锤"},
      {"fortress", "堡垒"},
      {"nova", "新星"},
      {"pulsar", "恒星"},
      {"quasar", "耀星"},
      {"crawler", "爬虫"},
      {"atrax", "毒蛛"},
      {"spiroct", "血蛭"},
      {"arkyid", "毒蛊"},
      {"toxopid", "天蝎"},
      {"flare", "星辉"},
      {"horizon", "天垠"},
      {"zenith", "苍穹"},
      {"antumbra", "月影"},
      {"eclipse", "日蚀"},
      {"mono", "独影"},
      {"poly", "幻型"},
      {"mega", "巨像"},
      {"quad", "雷霆"},
      {"oct", "要塞"},
      {"risso", "梭鱼"},
      {"minke", "飞鲨"},
      {"bryde", "戟鲸"},
      {"sei", "蛟龙"},
      {"omura", "海神"},
      {"retusa", "潜螺"},
      {"oxynoe", "电鳗"},
      {"cyerce", "江豚"},
      {"aegires", "玄武"},
      {"navanax", "龙王"},
      {"alpha", "阿尔法"},
      {"beta", "贝塔"},
      {"gamma", "伽马"},
      {"scepter", "权杖"},
      {"reign", "王座"},
      {"vela", "灾星"},
      {"corvus", "死星"},
      {"stell", "围护"},
      {"locus", "循迹"},
      {"precept", "准绳"},
      {"vanquish", "征服"},
      {"conquer", "领主"},
      {"merui", "天守"},
      {"cleroi", "天赐"},
      {"anthicus", "天灾"},
      {"tecta", "天理"},
      {"collaris", "天帝"},
      {"elude", "挣脱"},
      {"avert", "遮蔽"},
      {"obviate", "消散"},
      {"quell", "遏止"},
      {"disrupt", "悲怆"},
      {"evoke", "苏醒"},
      {"incite", "策动"},
      {"emanate", "发散"},
      {"manifold", "货运无人机"},
      {"assembly-drone", "装配无人机"},
      {"latum", "Latum"},
      {"renale", "Renale"}
   };

   /**
    * 11/15：单位的中文释义。
    * ① 原版：查内置表；② 其它（mod 单位）：反射调 Core.bundle.getOrNull("unit.<name>.name")，
    *    Core 类存在时才有值，取不到就返回空串（条目只显示英文名）。
    */
   static String unitCnName(String var0) {
      if (var0 == null || var0.isEmpty()) return "";
      for (String[] var4 : VANILLA_UNIT_CN) {
         if (var4[0].equals(var0)) {
            return var4[1].equalsIgnoreCase(var0) ? "" : var4[1];
         }
      }
      try {
         Object var6 = Class.forName("mindustry.core.Core").getField("bundle").get(null);
         if (var6 == null) return "";
         java.lang.reflect.Method var7 = var6.getClass().getMethod("getOrNull", String.class);
         Object var9 = var7.invoke(var6, "unit." + var0 + ".name");
         if (var9 == null) {
            int var10 = var0.indexOf('-');
            if (var10 > 0) var9 = var7.invoke(var6, "unit." + var0.substring(var10 + 1) + ".name");
         }
         if (var9 == null) return "";
         String var11 = var9.toString().trim();
         return var11.equalsIgnoreCase(var0) ? "" : var11;
      } catch (Throwable ignored) {
         return "";
      }
   }

   /** 11/15：清单条目文本 = 名字（中文释义）·来源；纯函数，供测试断言。 */
   static String unitEntryText(String var0, String var1, String var2) {
      StringBuilder var3 = new StringBuilder(var0 == null ? "" : var0);
      if (var1 != null && !var1.isEmpty()) var3.append("（").append(var1).append("）");
      if (var2 != null && !var2.isEmpty()) var3.append("  [lightgray]·").append(var2);
      return var3.toString();
   }

   static LinkedHashSet<String> unitNameSet() {
      return unitNameSet(unitDir());
   }

   static LinkedHashSet<String> unitNameSet(Path var0) {
      return new LinkedHashSet<>(unitCatalog(var0).keySet());
   }

   /** 刷新单位清单缓存（新建单位后调用，保证按钮里立刻能看到新单位）。 */
   static void invalidateUnits() {
      unitCache.clear();
   }

   /**
    * 11/15 名字是否可解析。引擎解析顺序（ContentParser$2.internalRead L131-143）：
    * 先试「当前 mod 名 + '-' + 值」，再试原值 —— 两层都试，正因为写短名与写全名都成立。
    */
   static boolean unitNameIn(String var0, java.util.Collection<String> var1, String var2) {
      if (var0 == null) return true;
      String var3 = var0.trim();
      if (var3.isEmpty()) return true;
      if (var1 == null) return true;
      if (var1.contains(var3)) return true;
      return var2 != null && !var2.isEmpty() && var1.contains(var2 + "-" + var3);
   }

   static boolean unitNameOk(String var0) {
      return unitNameOk(var0, unitDir());
   }

   static boolean unitNameOk(String var0, Path var1) {
      return unitNameIn(var0, unitNameSet(var1), modRef == null ? "" : modRef.name);
   }

   /**
    * 11/15 用户要求：单位填空旁给出「选单位」按钮 —— 列表点一下直接填，不再靠手打。
    * 清单覆盖全部单位（原版 + 所有已加载 mod + 本工程未加载的 json），按来源分组并标注数量。
    */
   static void showUnitPicker(TextField var0) {
      LinkedHashMap<String, String> var6 = unitCatalog(unitDir());
      int var7 = 0;
      int var8 = 0;
      int var9 = 0;
      for (String var10 : var6.values()) {
         if ("本工程".equals(var10)) var7++;
         else if ("原版".equals(var10)) var8++;
         else var9++;
      }
      BaseDialog var1 = new BaseDialog("选择单位（共 " + var6.size() + " 个：本工程 " + var7 + " / 原版 " + var8 + " / 其它Mod " + var9 + "）");
      var1.setBackground(mindustry.ui.Styles.black);
      final LinkedHashMap<String, String> var16 = unitCatalog(unitDir());
      TextField var2 = new TextField("");
      var2.setMessageText("搜索单位名（短名/全名都行）...");
      Table var3 = new Table();
      ScrollPane var4 = new ScrollPane(var3);
      var4.setScrollingDisabled(true, false);
      Runnable var5 = () -> {
         var3.clear();
         String var11 = var2.getText().trim().toLowerCase();
         for (String var12 : new String[]{"本工程", "原版", "其它Mod"}) {
            ArrayList<String> var17 = new ArrayList<>();
            for (String var14 : var16.keySet()) {
               if (!var12.equals(var16.get(var14))) continue;
               if (!var11.isEmpty()) {
                  String var18 = unitCnName(var14);
                  String varDisp = "本工程".equals(var12) ? ContentNames.displayByEngineName(modRef, "content/units", var14) : null;
                  if (!var14.toLowerCase().contains(var11)
                     && !(var18 != null && var18.toLowerCase().contains(var11))
                     && !(varDisp != null && varDisp.toLowerCase().contains(var11))) continue;
               }
               var17.add(var14);
            }
            if (var17.isEmpty()) continue;
            var3.add("[orange]" + var12 + "（" + var17.size() + "）[]").left().padTop(4.0F);
            var3.row();
            for (String var14 : var17) {
               // 11/29 显名：本工程单位显示显名（原版/其它 Mod 仍是「名字（中文）· 来源」）
               String varDisp = "本工程".equals(var12) ? ContentNames.displayByEngineName(modRef, "content/units", var14) : null;
               String varText = varDisp != null ? varDisp + "  [lightgray]·" + var12 : unitEntryText(var14, unitCnName(var14), var12);
               var3.button(varText, () -> {
                  var0.setText(var14);
                  var1.hide();
               }).size(430.0F, 40.0F).padBottom(2.0F);
               var3.row();
            }
         }
         if (var3.getChildren().size == 0) {
            var3.add("（没有匹配的单位）").left().pad(4.0F);
         }
      };
      var2.changed(var5);
      var5.run();
      var1.cont.add(var2).width(UIUtil.fitW(400.0F)).pad(6.0F);
      var1.cont.row();
      var1.cont.add(var4).width(UIUtil.fitW(470.0F)).height(UIUtil.fitH(430.0F)).pad(6.0F);
      var1.cont.row();
      B.button(var1.cont, "关闭", "Close", var1::hide, 110.0F, 40.0F).pad(6.0F);
      var1.show();
   }

   /**
    * 11/15：造兵类字段（spawnUnit / despawnUnit）专用的行 —— 与 addField 同尺寸，但右侧多一个
    * 「选单位」按钮，下面多一行实时校验（名字不存在时红字提示，因为这种拼错会让整个 mod 加载失败）。
    */
   private static void addUnitField(Table var0, AmmoEditorUI.Row var1, TextField var2, String var3, String var4, int var5) {
      Table var6 = var0.table().padRight(4.0F).get();
      var6.add(var3).left().padBottom(2.0F).row();
      Table var7 = var6.table().get();
      var7.add(var2).width((float)var5).height(34.0F);
      B.button(var7, "选单位", "Pick", () -> showUnitPicker(var2), 66.0F, 34.0F).padLeft(4.0F);
      var6.row();
      Label var8 = new Label("", Styles.defaultLabel);
      Runnable var9 = () -> {
         String var10 = var2.getText().trim();
         if (var10.isEmpty()) {
            var8.setText("[gray]留空 = 不产兵[]");
         } else if (unitNameOk(var10)) {
            String var11 = unitCnName(var10);
            var8.setText(var11.isEmpty() ? "[green]✓ 单位存在[]" : "[green]✓ 单位存在（" + var11 + "）[]");
         } else {
            var8.setText("[red]✗ 找不到该单位（点「选单位」从全部单位里挑），mod 会加载失败[]");
         }
      };
      var9.run();
      var2.changed(var9);
      var6.add(var8).left();
   }

   static String catOf(String var0) {
      if (var0 == null) {
         return "ball";
      } else {
         for (String[] var4 : MAJOR_CLASSES) {
            if (var4[0].equals(var0)) {
               return var0;
            }
         }

         for (String[] var8 : BULLET_TYPES) {
            if (var8[0].equals(var0)) {
               return var8[3];
            }
         }

         if (var0.equals("ContinuousLaserBulletType") || var0.equals("ContinuousLaser") || var0.equals("ContinuousLaserBullet")) {
            return "continuousLaser";
         } else if (var0.equals("ContinuousFlameBulletType") || var0.equals("ContinuousFlame")) {
            return "continuousFlame";
         } else if (var0.equals("ContinuousBulletType") || var0.equals("Continuous")) {
            return "continuous";
         } else if (var0.equals("PointBulletType")) {
            return "point2";
         } else if (var0.equals("FlakBulletType")) {
            return "flak";
         } else if (var0.equals("PointLaserBulletType") || var0.equals("PointLaser")) {
            return "point";
         } else if (var0.equals("LaserBulletType") || var0.equals("LaserBullet") || var0.equals("Laser")) {
            return "laser";
         } else if (var0.contains("Laser")) {
            return "laser";
         } else if (var0.contains("Liquid")) {
            return "liquid";
         } else if (var0.contains("Fire")) {
            return "fire";
         } else if (var0.contains("Rail")) {
            return "rail";
         } else {
            return var0.contains("Emp") ? "emp" : "ball";
         }
      }
   }

   /** 11/4 持续光束修复 —— 引擎实证（反编译 mindustry/type/Weapon.update，v160.5）：
    *  Weapon.continuous=true 时，只要 mount.bullet 仍存活，每帧都会
    *    mount.reload = reload;                 → 装填永不归零，光束存在期间不会二次开火
    *    mount.bullet.set(bulletX, bulletY);   → 子弹每帧绑定回开火点（含武器 x/y 与 shootX/shootY）
    *    rotation / aimX / aimY                → 光束朝向与末端跟随单位与炮管
    *  未开启时这几类子弹 speed=0、创建后停在原地，单位移动/转向光束不跟随；装填照常递减 → 连发叠加。
    *  原版 vela 等单位的 ContinuousLaserBulletType 武器定义里同样显式写了 continuous = true。
    *  仅适用于"停在开火点、靠 aimX/aimY 画线"的持续光束类；弹丸/瞬时射线不可套用。 */
   public static boolean isContinuousBeamBullet(String var0) {
      if (var0 == null) {
         return false;
      } else {
         String var1 = var0.trim();
         int var2 = var1.lastIndexOf(46);
         if (var2 >= 0) {
            var1 = var1.substring(var2 + 1);
         }
         return var1.equals("ContinuousLaserBulletType")
            || var1.equals("GradientLaserBulletType")
            || var1.equals("WidthLaserBulletType")
            || var1.equals("CoreLaserBulletType")
            || var1.equals("CoreFlameBulletType")
            || var1.equals("ContinuousFlameBulletType")
            || var1.equals("ContinuousBulletType")
            || var1.startsWith("Continuous");
      }
   }

   /** 12/3 射线类（速度恒 0、不做 despawnHit 处理）：原版类名与自绘子类名统一判定，避免新类漏判。 */
   public static boolean isBeamZeroSpeedType(String t) {
      if (t == null) return false;
      String s = t.trim();
      int i = s.lastIndexOf(46);
      if (i >= 0) s = s.substring(i + 1);
      switch (s) {
         case "LaserBulletType":
         case "LaserHitBoxBulletType":
         case "HealLaserBulletType":
         case "GradientLaserBulletType":
         case "WidthLaserBulletType":
         case "CoreLaserBulletType":
         case "CoreLaserShotBulletType":
         case "ContinuousFlameBulletType":
         case "CoreFlameBulletType":
         case "PointLaserBulletType":
         case "CorePointLaserBulletType":
         case "ShrapnelBulletType":
         case "CoreShrapnelBulletType":
         case "SapBulletType":
         case "CoreSapBulletType":
         case "LightningBulletType":
            return true;
         default:
            return s.startsWith("Continuous") || s.startsWith("Point");
      }
   }

   /** 取 weapon 节点实际使用的弹药 type：支持 bullet/shootType 内联对象（type 或 name 引用）与纯字符串引用。 */
   public static String weaponBulletType(JsonValue var0, Path var1) {
      if (var0 == null) {
         return "";
      } else {
         JsonValue var2 = var0.get("bullet");
         if (var2 == null) {
            var2 = var0.get("shootType");
         }
         if (var2 == null) {
            return "";
         } else if (var2.isObject()) {
            String var3 = var2.getString("type", "");
            return !var3.isEmpty() ? var3 : bulletTypeByName(var1, var2.getString("name", ""));
         } else {
            return var2.isString() ? bulletTypeByName(var1, var2.asString()) : "";
         }
      }
   }

   /** 弹药按名字被武器引用时（bullet: {"name": "xxx"}），从 moddata/bullets/xxx.json 读 type。 */
   public static String bulletTypeByName(Path var0, String var1) {
      if (var0 == null || var1 == null || var1.trim().isEmpty()) {
         return "";
      } else {
         try {
            Path var2 = var0.resolve("moddata/bullets").resolve(var1.trim() + ".json");
            if (!Files.isRegularFile(var2)) {
               return "";
            } else {
               JsonValue var3 = new JsonReader().parse(new String(Files.readAllBytes(var2), StandardCharsets.UTF_8));
               return var3 == null ? "" : var3.getString("type", "");
            }
         } catch (Throwable var4) {
            return "";
         }
      }
   }

   static boolean isMajorKey(String var0) {
      if (var0 == null) {
         return false;
      } else {
         for (String[] var4 : MAJOR_CLASSES) {
            if (var4[0].equals(var0)) {
               return true;
            }
         }

         return false;
      }
   }

   static List<String[]> specInGroup(String var0) {
      ArrayList var1 = new ArrayList();

      for (String[] var5 : PARAM_SPEC) {
         if (var5[3].equals(var0)) {
            var1.add(var5);
         }
      }

      return var1;
   }

   static String[] catsFor(String[] var0) {
      if (var0.length < 7) {
         return new String[0];
      } else {
         String var1 = var0[6] == null ? "" : var0[6].trim();
         if (var1.isEmpty()) {
            return new String[0];
         } else {
            String[] var2 = var1.split(";");
            ArrayList<String> var3 = new ArrayList<>();

            for (String var7 : var2) {
               String var8 = var7.trim();
               if (!var8.isEmpty()) {
                  var3.add(var8);
               }
            }

            return var3.toArray(new String[0]);
         }
      }
   }

   static boolean typeHasField(String var0, String var1) {
      if (var0 != null && var1 != null && !var0.isEmpty()) {
         Set<String> var2 = FIELD_CACHE.get(var0);
         if (var2 == null) {
            var2 = new LinkedHashSet<>();

            try {
               Class var3 = ClassMap.classes.get(var0);
               // 11/5：带包名的自定义弹药类不在引擎 ClassMap 里，补 Class.forName 兜底，
               //       否则新类专属字段（如 flameParticles）的参数行会被 visibleForType 全部隐藏。
               if (var3 == null) {
                  try {
                     var3 = Class.forName(var0);
                  } catch (Throwable ignored) {
                  }
               }
               if (var3 != null) {
                  for (Class var4 = var3; var4 != null && var4 != Object.class; var4 = var4.getSuperclass()) {
                     for (Field var8 : var4.getDeclaredFields()) {
                        if (!Modifier.isStatic(var8.getModifiers())) {
                           var2.add(var8.getName());
                        }
                     }
                  }
               }
            } catch (Throwable var9) {
            }

            FIELD_CACHE.put(var0, (Set<String>)var2);
         }

         return var2.contains(var1);
      } else {
         return false;
      }
   }

   static boolean visibleForType(String[] var0, String var1, String var2) {
      // 11/5：火焰射线的出射特效由自定义类构造里提供（密度/三色可调）。若在这里填了 shootEffect，
      //       引擎反序列化会把它覆盖回原版 Fx.shootSmallFlame（密度写死 12、颜色写死），
      //       密度/颜色参数就全部失效 —— 因此该类型不暴露这一行。
      if (var1 != null && var1.equals("newtest.FlameRayBulletType") && "shootEffect".equals(var0[0])) {
         return false;
      }
      // 11/14 兵工厂：参数只要两个 —— 「制造单位」= spawnUnit、「制造速率」= 武器行的 装填(帧)（reload）。
      //   速度/寿命/伤害/贴图/前后色对它是无意义的（引擎在 spawnUnit != null 时直接生成单位、不生成子弹，
      //   BulletType.create() L839-847），所以这一行之外全部不显示，界面上就只有"制造单位"一个输入框。
      if (isArmoryType(var1) && !"spawnUnit".equals(var0[0])) {
         return false;
      }
      if (!visibleIn(var0, var2)) {
         return false;
      } else {
         return var1 != null && !var1.isEmpty() && !isMajorKey(var1) ? typeHasField(var1, var0[0]) : true;
      }
   }

   static boolean visibleIn(String[] var0, String var1) {
      String[] var2 = catsFor(var0);
      if (var2.length == 0) {
         return true;
      } else {
         for (String var6 : var2) {
            if (var6.equals(var1)) {
               return true;
            }
         }

         if (isMajorKey(var1)) {
            String[] var12 = majorCats(var1);

            for (String var7 : var2) {
               for (String var11 : var12) {
                  if (var11.equals(var7)) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   static Set<String> allowedGroupsFor(String var0) {
      for (String[] var4 : MAJOR_GROUPS) {
         if (var4[0].equals(var0)) {
            LinkedHashSet var5 = new LinkedHashSet();

            for (String var9 : var4[1].split(";")) {
               if (!var9.trim().isEmpty()) {
                  var5.add(var9.trim());
               }
            }

            return var5;
         }
      }

      return null;
   }

   static Set<String> allowedGroupsForType(String var0) {
      if (var0 != null && !var0.isEmpty() && !isMajorKey(var0)) {
         String var1 = majorKeyOfType(var0);
         return var1 != null && !var1.isEmpty() ? allowedGroupsFor(var1) : null;
      } else {
         return null;
      }
   }

   static List<String> allCategoryKeys() {
      LinkedHashSet var0 = new LinkedHashSet();

      for (String[] var4 : BULLET_TYPES) {
         var0.add(var4[3]);
      }

      return new ArrayList<>(var0);
   }

   static boolean isExclusiveField(String[] var0, String var1) {
      if (var0 != null && var1 != null) {
         if (catsFor(var0).length == 0) {
            return false;
         } else if (!visibleIn(var0, var1)) {
            return false;
         } else {
            for (String var3 : allCategoryKeys()) {
               if (!var3.equals(var1) && visibleIn(var0, var3)) {
                  return false;
               }
            }

            return true;
         }
      } else {
         return false;
      }
   }

   static String baseName(String var0) {
      if (var0 == null) {
         return "";
      } else {
         int var1 = var0.indexOf(35);
         return var1 < 0 ? var0 : var0.substring(0, var1);
      }
   }

   static String[] extrasFor(String var0) {
      if (var0 == null) {
         return new String[0];
      } else {
         LinkedHashSet<String> var1 = new LinkedHashSet<>();

         for (String[] var5 : PARAM_SPEC) {
            if (!"通用".equals(var5[3]) && catsFor(var5).length != 0 && visibleIn(var5, var0)) {
               var1.add(var5[3]);
            }
         }

         return var1.toArray(new String[0]);
      }
   }

   static String groupLabel(String var0) {
      return var0;
   }

   static String typeInfoText(AmmoEditorUI.Row var0) {
      if (var0 == null) {
         return "";
      } else {
         String var1 = var0.type == null ? "" : var0.type.getText().trim();
         if (var1.isEmpty()) {
            return "[lightgray]未设置弹药类型[]";
         } else {
            String var2 = catOf(var1);
            int var3 = 0;
            LinkedHashSet var4 = new LinkedHashSet();

            for (String[] var8 : PARAM_SPEC) {
               if (visibleForType(var8, var1, var2)) {
                  var3++;
                  var4.add(var8[3]);
               }
            }

            boolean var10 = false;

            for (String[] var9 : BULLET_TYPES) {
               if (var9[0].equals(var1)) {
                  var10 = true;
               }
            }

            return "[accent]"
               + var1
               + "[]  [lightgray]类别: "
               + catLabel(var2)
               + " · 参数 "
               + var3
               + " 个 · 分组 "
               + var4.size()
               + " 个"
               + (var10 ? "" : "（不在内置表里，按弹丸处理）")
               + "[]";
         }
      }
   }

   static String cycleType(String var0, int var1) {
      int var2 = BULLET_TYPES.length;
      if (var2 == 0) {
         return var0;
      } else {
         int var3 = -1;

         for (int var4 = 0; var4 < var2; var4++) {
            if (BULLET_TYPES[var4][0].equals(var0)) {
               var3 = var4;
               break;
            }
         }

         if (var3 < 0) {
            var3 = 0;
         }

         int var5 = ((var3 + var1) % var2 + var2) % var2;
         return BULLET_TYPES[var5][0];
      }
   }

   static void buildParamGroups(AmmoEditorUI.Row var0, Table var1, boolean var2) {
      if (var0 != null && var1 != null) {
         if (var0.paramGroups != null) {
            var0.paramGroups.clear();
         }

         String var3 = catOf(var0.type == null ? "" : var0.type.getText().trim());
         String var4 = var0.type == null ? "" : var0.type.getText().trim();

         try {
            Table var5 = new Table();
            var5.left();
            Label var6 = new Label(typeInfoText(var0), Styles.defaultLabel);
            var6.setWrap(true);
            var5.add(var6).left().width(UIUtil.fitW(600.0F)).row();
            // 11/14 兵工厂：全面板只留「制造单位」一个输入框，所以把"速率填哪儿"直接写在顶部说明里，
            //   否则用户会以为缺参数（速率 = 武器行的 装填(帧)：每满这么多帧放出一个制造单位）。
            if (isArmoryType(var4)) {
               Label var6c = new Label("[yellow]兵弹不是兵工厂，是特殊的子弹，命中后就生成单位[]", Styles.defaultLabel);
               var6c.setWrap(true);
               var5.add(var6c).left().width(UIUtil.fitW(600.0F)).row();
               Label var6b = new Label("兵弹：下方只填「制造单位」（短名即可，如 flying-copy）。"
                  + "制造速率 = 本武器行的「装填(帧)」：填 60 就是每秒 1 个单位、120 每 2 秒 1 个。无贴图。", Styles.defaultLabel);
               var6b.setWrap(true);
               var5.add(var6b).left().width(UIUtil.fitW(600.0F)).row();
            }
            Table var7 = new Table();
            var7.left();
            var0.paramNavBar = var7;
            if (!var0.isSingle) {
               B.button(var7, "◀ 上一个类型", "Prev", () -> {
                  if (var0.type != null) {
                     var0.type.setText(cycleType(var0.type.getText().trim(), -1));
                     rebuildParams(var0);
                  }
               }, 150.0F, 36.0F).padRight(6.0F);
               B.button(var7, "下一个类型 ▶", "Next", () -> {
                  if (var0.type != null) {
                     var0.type.setText(cycleType(var0.type.getText().trim(), 1));
                     rebuildParams(var0);
                  }
               }, 150.0F, 36.0F).padRight(6.0F);
               B.button(var7, "选类型…", "Pick", () -> pickBulletType(var0), 110.0F, 36.0F);
            }

            var5.add(var7).left().row();
            var1.add(var5).growX().left().padBottom(2.0F);
            var1.row();
         } catch (Throwable var28) {
         }

         ArrayList<String> var29 = new ArrayList<>();
         Collections.addAll(var29, extrasFor(var3));

         for (String[] var9 : PARAM_SPEC) {
            if (!var29.contains(var9[3])) {
               var29.add(var9[3]);
            }
         }

         Set<String> var31 = DENY_GROUPS.getOrDefault(var3, Collections.emptySet());
         LinkedHashSet<String> var33 = new LinkedHashSet<>();

         for (String var35 : var29) {
            if (!var31.contains(var35)) {
               ArrayList<String[]> var10 = new ArrayList<>();

               for (String[] var12 : specInGroup(var35)) {
                  if (visibleForType(var12, var4, var3) && var33.add(var12[0])) {
                     var10.add(var12);
                  }
               }

               if (!var10.isEmpty()) {
                  Table var36 = new Table();
                  var36.left();
                  boolean var13 = true;

                  for (String[] var15 : var10) {
                     if (catsFor(var15).length == 0) {
                        var13 = false;
                        break;
                     }

                     boolean var16 = true;

                     for (String var18 : allCategoryKeys()) {
                        if (!var18.equals(var3) && visibleIn(var15, var18)) {
                           var16 = false;
                           break;
                        }
                     }

                     if (!var16) {
                        var13 = false;
                        break;
                     }
                  }

                  String var37 = groupLabel(var35) + (var13 ? "　★本类专属" : "");
                  // 11/26 用户要求：每类参数都能「收敛」，且默认收敛。
                  //   标题是正常尺寸的边框按钮（宽度=文字宽度+内边距，不再铺满整行把边框拉成一条长线）；
                  //   它单独占一行，所以不会被下面宽本体的列宽挤窄、文字也不会竖排换行。
                  //   折叠用 arc 自带 Collapser：收起时 prefHeight=0，真正不占高度（不是 visible=false 留一片空白）。
                  //   展开态记在 row.openGroups：切弹种 rebuildParams 重建整片参数后，用户点开的那几组仍保持展开。
                  final int var37c = var10.size();
                  final boolean var37o = var0.openGroups.contains(var35);
                  // 11/26 反馈：悬停的「亮度」要保留，但「鼠标按下时按钮被压缩」这个废物效果彻底去掉。
                  //   压缩根因：arc 的 Table 内边距默认取自背景图 insets，按下时背景被 Button.draw 换成 down
                  //   （flatBordert.down = flatOver，insets 为 0），上下边距从边框切片高度掉到 0 ⇒ 内容区被压扁、尺寸跳动。
                  //   处置：down 直接指向同一张 up（同一个 Drawable 引用，setBackground 早退，不触发任何重算），按下与松开完全一致；
                  //   悬停仍用 flatBordert.over 保留亮度；内边距自己钉死，不随任何背景图切换而变。
                  Button.ButtonStyle var38s = new Button.ButtonStyle();
                  var38s.up = Styles.flatBordert.up;
                  var38s.over = Styles.flatBordert.over;
                  var38s.down = var38s.up;
                  Table var38h = new Button(var38s);
                  var38h.left();
                  var38h.margin(2.0F);
                  var38h.touchable = Touchable.enabled;
                  // 标题文字自己不收事件（touchable=disabled），整条都由 var38h 命中 —— 点文字/点空白是同一件事
                  var38h.add("[lightgray]" + var37 + "[]  [gray](" + var37c + ")[]").left().padLeft(8.0F).padRight(8.0F).get().touchable = Touchable.disabled;
                  Table var38 = new Table();
                  var38.left();
                  final Collapser var38f = new Collapser(var38, !var37o);
                  var38h.addListener(new ClickListener() {
                     @Override
                     public boolean touchDown(InputEvent var1x, float var2x, float var3x, int var4x, KeyCode var5x) {
                        // 左键/触摸按下就收敛，不等抬起、不看拖动 —— 点一次一定生效
                        if (var5x != KeyCode.mouseLeft && var5x != KeyCode.unknown) {
                           return false;
                        }
                        boolean var6x = !var0.openGroups.contains(var35);
                        if (var6x) {
                           var0.openGroups.add(var35);
                        } else {
                           var0.openGroups.remove(var35);
                        }
                        var38f.setCollapsed(!var6x, false);
                        return true;
                     }
                  });
                  // 不 growX：按钮宽度=自身内容宽，边框只包住文字，正常按钮大小
                  var1.add(var38h).left().padTop(6.0F).padBottom(2.0F);
                  var1.row();
                  var36.add(var38f).growX().left().row();
                  var1.add(var36).growX().left();
                  var1.row();
                  boolean var39 = false;
                  int var40 = 0;

                  for (String[] var19 : var10) {
                     String var20 = var19[0];
                     String var21 = var19[1];
                     String var22 = var19[2];
                     int var23 = 70;

                     try {
                        var23 = Integer.parseInt(var19[4]);
                     } catch (Exception var27) {
                     }

                     if ("b".equals(var22)) {
                        CheckBox var24 = paramBool(var0, var20, var21);
                        Boolean var25 = var0.boolInit.get(var20);
                        if (var25 != null) {
                           var24.setChecked(var25);
                        }

                        var24.changed(() -> {
                           if (var0.boolTouched == null) {
                              var0.boolTouched = new LinkedHashSet<>();
                           }

                           var0.boolTouched.add(var20);
                        });
                        var38.add(var24).left().padRight(10.0F).padBottom(2.0F);
                     } else if ("o".equals(var22)) {
                        Label var44 = new Label("", Styles.defaultLabel);
                        Runnable var26 = () -> {
                           try {
                              JsonValue var3x = var0.jsonRoot == null ? null : var0.jsonRoot.get(var20);
                              String var4x;
                              if (var3x == null) {
                                 var4x = "[gray]未设置[]";
                              } else if (var3x.isArray()) {
                                 var4x = "[green]已设置 " + var3x.size + " 项[]";
                              } else if (var3x.isObject()) {
                                 var4x = "[green]" + var3x.getString("type", "对象") + "[]";
                              } else {
                                 var4x = "[gray]（值不是对象）[]";
                              }

                              var44.setText(var4x);
                           } catch (Throwable var5x) {
                              var44.setText("");
                           }
                        };
                        var26.run();
                        var38.add(var21).left().padRight(4.0F);
                        var38.add(var44).left().padRight(4.0F);
                        B.button(var38, "编辑", "Edit", () -> {
                           if (var0.jsonRoot != null) {
                              editNestedBullet(var0.jsonRoot, var20, var26);
                           }
                        }, 70.0F, 34.0F).padRight(10.0F).padBottom(2.0F);
                     } else {
                        TextField var42 = paramField(var0, var20);
                        // 11/25：与顶部行同名框双向镜像（参数值先对齐顶部，之后改哪边同步哪边）
                        linkTopParam(var0, var20, var42, true);
                        String var45 = var0.textInit.get(var20);
                        if (var45 != null && !var45.isEmpty() && var42.getText().isEmpty()) {
                           var42.setText(var45);
                        }

                        // 11/4：模板 json 不写 sprite，参数栏会显示成"空"。这里用占位文字标出实际生效的
                        // 初始弹药贴图（与 ContentPreviewUI.bulletDefaultSprite 同义），只显示、不写入 json。
                        if ("sprite".equals(var20) && var42.getText().isEmpty()) {
                           String defName = var0.jsonRoot == null ? "" : var0.jsonRoot.getString("name", "");
                           if (defName.isEmpty() && var0.name != null) {
                              defName = var0.name.getText().trim();
                           }
                           var42.setMessageText(defName.isEmpty() ? "初始弹药贴图: bullet" : "初始弹药贴图: " + defName);
                        }

                        if ("spawnUnit".equals(var20) || "despawnUnit".equals(var20)) {
                           addUnitField(var38, var0, var42, var21, var20, var23);
                        } else {
                           addField(var38, var0, var42, var21, var20, var23);
                        }
                     }

                     var39 = true;
                     var40++;
                     int var43 = "b".equals(var22) ? 8 : 5;
                     if (var40 % var43 == 0) {
                        var38.row();
                     }
                  }

                  if (!var39) {
                     var36.remove();
                  }

                  if (var40 > 0 && var40 % 5 != 0) {
                     var38.row();
                  }

                  var0.paramGroups.put(var35, var38);
               }
            }
         }
      }
   }

   static void pickCustomBullet(ModState mod, AmmoEditorUI.Row var0) {
      BaseDialog var1 = new BaseDialog("选择自定义弹药");
      var1.addCloseButton();
      Table var2 = var1.cont;
      var2.defaults().pad(4.0F);

      try {
         if (mod == null) {
            var1.cont.add("[red]未确定当前模组（mod 为空），无法定位 moddata/bullets[]");
            var1.show();
            return;
         }
         Path var3 = ModManager.projectRoot(mod).resolve("moddata/bullets");
         if (!Files.isDirectory(var3)) {
            var1.cont.add("moddata/bullets/ 目录不存在");
            var1.show();
            return;
         }

         ArrayList<Path> var4 = new ArrayList<>();

         try (Stream<Path> var5 = Files.list(var3)) {
            var5.filter(var0x -> var0x.toString().endsWith(".json")).forEach(var4::add);
         }

         if (var4.isEmpty()) {
            var1.cont.add("还没有自定义弹药文件");
            var1.show();
            return;
         }

         Table list = new Table();
         list.defaults().pad(2.0F);
         for (Path var6 : var4) {
            String var7 = var6.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            String var8 = var0.bulletName != null ? var0.bulletName.getText().trim() : "";
            Table var9 = new Table();
            B.button(var9, (var8.equals(var7) ? "[green]✔ " : "") + ContentNames.display(mod, var6), "Use", () -> {
               if (var0.bulletName != null) {
                  var0.bulletName.setText(var7);
               }

               var1.hide();
            }, 220.0F, 38.0F).left();
            B.button(var9, "\ud83d\uddd1 删除", "Del", () -> deleteBulletLinked(mod, var7), 90.0F, 38.0F).padLeft(6.0F);
            list.add(var9).left();
            list.row();
         }
         ScrollPane sp = new ScrollPane(list);
         sp.setStyle(new ScrollPaneStyle());
         sp.setFlickScroll(true);
         var2.add(sp).width(340.0F).height(420.0F).pad(4.0F);
         var2.row();
         B.button(var2, "关闭 Close", "back", () -> var1.hide(), 120.0F, 32.0F);
      } catch (Exception var12) {
         var1.cont.add("错误: " + var12);
      }

      var1.show();
   }

   /**
    * 11/7 武器界面改造：列出 moddata/bullets/ 下已编辑的子弹文件，选一个后把它的 JSON 整体复制进
    * target 的 bullet 节点（成为本门内联独立子弹），随后回调 after（保存 + 刷新面板）。
    * 用于武器「射出（弹药）」里「选择已编辑子弹」，替代原先只能手打弹种名。
    */
   /**
    * 11/7 武器界面改造：列出 moddata/bullets/ 下已编辑的子弹文件，选一个后把它的 JSON 整体复制进
    * target 的 bullet 节点（成为本门内联独立子弹），随后回调 after（保存 + 刷新面板）。
    * 用于武器「射出（弹药）」里「选择已编辑子弹」，替代原先只能手打弹种名。
    * 11/8 修正：必须由调用方传入当前模组 mod（不再依赖静态 modRef）——从分贴图武器界面进来时
    * modRef 为 null/错，会解析到 Documents/ModMaker/mods/myMod 而找不到 moddata/bullets。
    */
   /** 11/8：子弹类型中文释义（供「选择已编辑子弹」列表与导入后的状态行显示「名称及其意义」）。
    *  释义取子弹 json 的 type 字段；自定义类（如 newtest.FlameRayBulletType）取末段类名匹配。 */
   public static String bulletTypeMeaning(JsonValue bullet) {
      String type = bullet != null ? bullet.getString("type", "") : "";
      if (type.isEmpty()) return "";
      String simple = type.contains(".") ? type.substring(type.lastIndexOf('.') + 1) : type;
      switch (simple) {
         case "BasicBulletType": return "基础弹（直线飞行·命中伤害）";
         case "LaserBulletType": return "激光（瞬间直线命中）";
         case "LaserHitBoxBulletType": return "激光（自定义碰撞箱）";
         case "LaserBoltBulletType": return "激光矢（发光弹丸）";
         case "ContinuousLaserBulletType": return "持续激光（光束连住目标）";
         case "GradientLaserBulletType": return "持续激光（光柱内渐变）";
         case "WidthLaserBulletType": return "持续激光（碰撞宽=弹宽）";
         case "LightningBulletType": return "闪电（链式电弧）";
         case "FlameBulletType":
         case "FlameRayBulletType": return "火焰射线（穿透·点火）";
         case "ArtilleryBulletType": return "榴弹（抛物线·范围溅射）";
         case "MissileBulletType": return "导弹（追踪目标）";
         case "SpawnUnitBulletType": return "兵弹（按武器行装填帧数产兵·无贴图）";
         case "LiquidBulletType": return "液体弹（泼洒液体效果）";
         case "TorpedoBulletType": return "鱼雷（水下穿行）";
         case "RailBulletType":
         case "ColoredRailBulletType": return "轨道弹（瞬时穿透射线）";
         case "SapBulletType": return "吸取弹（持续伤害）";
         case "FlakBulletType": return "防空弹（空爆碎片）";
         case "HealBulletType": return "治疗弹（修复己方建筑）";
         case "EmpBulletType": return "电磁弹（麻痹目标）";
         // 12/3 自绘射线类（颜色/光晕全字段可控）
         case "CoreLaserShotBulletType": return "瞬时光束（自绘·颜色可控）";
         case "CoreLaserBulletType": return "持续激光（自绘·颜色可控）";
         case "CoreFlameBulletType": return "持续火焰（自绘·颜色可控）";
         case "CorePointLaserBulletType": return "点激光（自绘·颜色可控）";
         case "CoreShrapnelBulletType": return "破片射线（自绘·颜色可控）";
         case "CoreSapBulletType": return "吸取射线（自绘·颜色可控）";
         default: return simple;   // 未收录的类型原样显示类名，不猜
      }
   }

   static void pickBulletInto(ModState mod, JsonValue target, Runnable after) {
      if (target == null) return;
      BaseDialog var1 = new BaseDialog("选择已编辑子弹");
      var1.addCloseButton();
      Table var2 = var1.cont;
      var2.defaults().pad(4.0F);
      try {
         if (mod == null) {
            var1.cont.add("[red]未确定当前模组（mod 为空），无法定位 moddata/bullets[]");
            var1.show();
            return;
         }
         Path var3 = ModManager.projectRoot(mod).resolve("moddata/bullets");
         if (!Files.isDirectory(var3)) {
            var1.cont.add("moddata/bullets/ 目录不存在（先去「编辑弹药配置」里保存一颗子弹）");
            var1.show();
            return;
         }
         ArrayList<Path> var4 = new ArrayList<>();
         try (Stream<Path> var5 = Files.list(var3)) {
            var5.filter(var0x -> var0x.toString().endsWith(".json")).forEach(var4::add);
         }
         if (var4.isEmpty()) {
            var1.cont.add("还没有已编辑的子弹文件");
            var1.show();
            return;
         }
         JsonValue cur = target.get("bullet");
         String curName = cur != null && cur.isObject() ? cur.getString("name", "") : "";
         Table list = new Table();
         list.defaults().pad(2.0F);
         for (Path var6 : var4) {
            String var7 = var6.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            // 11/8：每行显示「名称及其意义」——读子弹 json 的 type 给出中文释义
            String rowMeaning = "";
            try {
               JsonValue rowBullet = new JsonReader().parse(new String(Files.readAllBytes(var6), StandardCharsets.UTF_8));
               rowMeaning = bulletTypeMeaning(rowBullet);
            } catch (Throwable ignored) {
            }
            Table var9 = new Table();
            var9.left();
            B.button(var9, (curName.equals(var7) ? "[green]✔ " : "") + ContentNames.display(mod, var6), "Use", () -> {
               try {
                  JsonValue var10 = new JsonReader().parse(new String(Files.readAllBytes(var6), StandardCharsets.UTF_8));
                  while (target.get("bullet") != null) target.remove("bullet");
                  target.addChild("bullet", new JsonReader().parse(var10.toJson(OutputType.json)));
               } catch (Throwable var11x) {
                  arc.util.Log.err("[pickBulletInto] 读取子弹失败: " + var11x);
               }
               if (after != null) after.run();
               var1.hide();
            }, 240.0F, 38.0F).left();
            if (!rowMeaning.isEmpty()) {
               var9.add("[gray]" + rowMeaning + "[]").left().padLeft(6.0F);
            }
            B.button(var9, "\ud83d\uddd1 删除", "Del", () -> {
               deleteBulletLinked(mod, var7);
               var1.hide();
            }, 90.0F, 38.0F).padLeft(6.0F);
            list.add(var9).left();
            list.row();
         }
         ScrollPane sp = new ScrollPane(list);
         sp.setStyle(new ScrollPaneStyle());
         sp.setFlickScroll(true);
         var2.add(sp).width(360.0F).height(420.0F).pad(4.0F);
         var2.row();
         B.button(var2, "关闭 Close", "back", () -> var1.hide(), 120.0F, 32.0F);
      } catch (Exception var12) {
         var1.cont.add("错误: " + var12);
      }
      var1.show();
   }

   /** 11/8：资源中文名（释义）。优先内置中文表，其次引擎 localizedName，最后回退英文名。 */
   private static final java.util.Map<String,String> RESOURCE_ZH = new java.util.HashMap<String,String>();
   static {
      RESOURCE_ZH.put("item:scrap", "废料");
      RESOURCE_ZH.put("item:copper", "铜");
      RESOURCE_ZH.put("item:lead", "铅");
      RESOURCE_ZH.put("item:graphite", "石墨");
      RESOURCE_ZH.put("item:coal", "煤");
      RESOURCE_ZH.put("item:titanium", "钛");
      RESOURCE_ZH.put("item:thorium", "钍");
      RESOURCE_ZH.put("item:silicon", "硅");
      RESOURCE_ZH.put("item:plastanium", "塑钢");
      RESOURCE_ZH.put("item:phase-fabric", "相变材料");
      RESOURCE_ZH.put("item:surge-alloy", "涌动合金");
      RESOURCE_ZH.put("item:spore-pod", "孢子荚");
      RESOURCE_ZH.put("item:blast-compound", "爆破化合物");
      RESOURCE_ZH.put("item:pyratite", "燃素");
      RESOURCE_ZH.put("item:beryllium", "铍");
      RESOURCE_ZH.put("item:tungsten", "钨");
      RESOURCE_ZH.put("item:oxide", "氧化钛");
      RESOURCE_ZH.put("item:carbide", "碳化物");
      RESOURCE_ZH.put("item:fissile-matter", "裂变物质");
      RESOURCE_ZH.put("item:dormant-cyst", "休眠胞囊");
      RESOURCE_ZH.put("liquid:water", "水");
      RESOURCE_ZH.put("liquid:slag", "熔渣");
      RESOURCE_ZH.put("liquid:oil", "原油");
      RESOURCE_ZH.put("liquid:cryofluid", "冷凝液");
      RESOURCE_ZH.put("liquid:arkycite", "阿兹基特");
      RESOURCE_ZH.put("liquid:gallium", "镓");
      RESOURCE_ZH.put("liquid:neoplasm", "新生物质");
   }

   private static String zhResourceName(String type, String name) {
      String key = type + ":" + name;
      if (RESOURCE_ZH.containsKey(key)) return RESOURCE_ZH.get(key);
      try {
         if (type.equals("item")) {
            mindustry.type.Item it = Vars.content.item(name);
            if (it != null && it.localizedName != null && !it.localizedName.isEmpty()) return it.localizedName;
         } else if (type.equals("liquid")) {
            mindustry.type.Liquid li = Vars.content.liquid(name);
            if (li != null && li.localizedName != null && !li.localizedName.isEmpty()) return li.localizedName;
         }
      } catch (Throwable ignored) {}
      return name;
   }

   /** 11/7：消耗资源选择器——列出当前内容里的物品/液体（带中文释义），选中即写入 weapon.resource 与 resourceType。
    *  11/8：列表包 ScrollPane（固定高→出滚动条）+ 标题关闭按钮 + 底部「关闭」按钮。与「消耗资源」输入框并存。
    *  11/30：按 固体 / 液体 / 气体 分类排列（电力/热量已独立成武器块里的附加消耗行，不在此列）。 */
   static void pickResourceInto(JsonValue target, Runnable after) {
      if (target == null) return;
      BaseDialog d = new BaseDialog("选择消耗资源");
      d.addCloseButton();
      Table c = d.cont;
      c.defaults().pad(4.0F);
      try {
         String curType = target.getString("resourceType", "item");
         if (curType == null || curType.isEmpty()) curType = "item";
         String curName = target.getString("resource", "");
         Table list = new Table();
         list.defaults().pad(2.0F);

         // 固体 = 物品（Item）
         list.add("[gold]固体 Solid[]").left().padTop(3.0F);
         list.row();
         for (mindustry.type.Item it : Vars.content.items()) {
            if (it == null || it.name == null || it.name.isEmpty()) continue;
            String disp = ContentNames.displayByEngineName(modRef, "content/items", it.name);
            String label = disp != null ? disp : zhResourceName("item", it.name);
            addResourceEntry(list, d, target, after, "item", it.name, label, curType, curName);
         }

         // 液体 = 非气体 Liquid
         list.add("[gold]液体 Liquid[]").left().padTop(3.0F);
         list.row();
         for (mindustry.type.Liquid li : Vars.content.liquids()) {
            if (li == null || li.name == null || li.name.isEmpty() || li.gas) continue;
            String disp = ContentNames.displayByEngineName(modRef, "content/liquids", li.name);
            String label = disp != null ? disp : zhResourceName("liquid", li.name);
            addResourceEntry(list, d, target, after, "liquid", li.name, label, curType, curName);
         }

         // 气体 = gas=true 的 Liquid（氢/臭氧/氮等）
         list.add("[gold]气体 Gas[]").left().padTop(3.0F);
         list.row();
         for (mindustry.type.Liquid li : Vars.content.liquids()) {
            if (li == null || li.name == null || li.name.isEmpty() || !li.gas) continue;
            String disp = ContentNames.displayByEngineName(modRef, "content/liquids", li.name);
            String label = disp != null ? disp : zhResourceName("liquid", li.name);
            addResourceEntry(list, d, target, after, "liquid", li.name, label, curType, curName);
         }

         // 附:电力 / 热量不再进本选择器 —— 武器块里已各自独立成行（自带开关 + 每发数值 + 固定单位），
         // 从资源槽再选一次会产生两条互相打架的消耗路径。

         ScrollPane sp = new ScrollPane(list);
         sp.setStyle(new ScrollPaneStyle());
         sp.setFlickScroll(true);
         c.add(sp).width(384.0F).height(420.0F).pad(4.0F);
         c.row();
         B.button(c, "关闭 Close", "back", () -> d.hide(), 120.0F, 32.0F);
      } catch (Exception ex) {
         c.add("错误: " + ex);
      }
      d.show();
   }

   /** 往资源选择器追加一行；type=power/heat 时 name 为空，只写资源类型。 */
   private static void addResourceEntry(Table list, BaseDialog d, JsonValue target, Runnable after,
                                        String type, String name, String label,
                                        String curType, String curName) {
      boolean selected = type.equals(curType) && (name.isEmpty() || name.equals(curName));
      String suffix = name.isEmpty() ? "" : "[gray] (" + name + ")[]";
      Table row = new Table();
      row.left();
      B.button(row, (selected ? "[green]✔ " : "") + label + suffix, "Use", () -> {
         try {
            while (target.get("resourceType") != null) target.remove("resourceType");
            target.addChild("resourceType", new JsonValue(type));
            while (target.get("resource") != null) target.remove("resource");
            if (!name.isEmpty()) target.addChild("resource", new JsonValue(name));
            // 对齐「每种物品资源 → 对应弹药」：本门还没有内联子弹、也还没填弹种时，
            // 选中物品/液体资源就把弹种键设成同一个名字，运行时 resolveBullet 会去 ammoTypes 找它。
            // 已有内联 bullet 或已显式填过 ammo 的武器不覆盖，保留原来的自由搭配。
            if ((type.equals("item") || type.equals("liquid")) && !name.isEmpty()) {
               JsonValue bullet = target.get("bullet");
               if (bullet == null || !bullet.isObject()) {
                  JsonValue ammo = target.get("ammo");
                  if (ammo == null || !ammo.isString() || ammo.asString() == null || ammo.asString().isEmpty()) {
                     while (target.get("ammo") != null) target.remove("ammo");
                     target.addChild("ammo", new JsonValue(name));
                  }
               }
            }
         } catch (Throwable ignored) {}
         if (after != null) after.run();
         d.hide();
      }, 360.0F, 38.0F).left();
      list.add(row).left();
      list.row();
   }

   static void deleteBulletLinked(ModState mod, String var0) {
      try {
         if (mod == null) return;
         Path var1 = ModManager.projectRoot(mod);
         ArrayList<Path> var2 = new ArrayList<>();
         StringBuilder var3 = new StringBuilder();
         int[] var4 = new int[3];
         Path var5 = var1.resolve("content");
         if (Files.isDirectory(var5)) {
            try (Stream var6 = Files.walk(var5)) {
               Iterator var7 = var6.iterator();

               while (var7.hasNext()) {
                  Path var8 = (Path)var7.next();
                  if (Files.isRegularFile(var8) && var8.toString().endsWith(".json")) {
                     JsonValue var9 = new JsonReader().parse(new String(Files.readAllBytes(var8), StandardCharsets.UTF_8));
                     if (var9 != null) {
                        int[] var10 = new int[3];
                        cleanBulletRefs(var9, null, var0, var10);
                        if (var10[0] + var10[1] + var10[2] > 0) {
                           var2.add(var8);
                           var4[0] += var10[0];
                           var4[1] += var10[1];
                           var4[2] += var10[2];
                           var3.append("  ")
                              .append(var1.relativize(var8).toString().replace('\\', '/'))
                              .append(": 删弹药条目×")
                              .append(var10[0])
                              .append(" 断开关联×")
                              .append(var10[1])
                              .append(" 删_shootTypeFile×")
                              .append(var10[2])
                              .append("\n");
                        }
                     }
                  }
               }
            }
         }

         StringBuilder var21 = new StringBuilder();
         Path var22 = var1.resolve("scripts");
         if (Files.isDirectory(var22)) {
            try (Stream var23 = Files.list(var22)) {
               Iterator var25 = var23.iterator();

               while (var25.hasNext()) {
                  Path var27 = (Path)var25.next();
                  if (Files.isRegularFile(var27)) {
                     String var11 = var27.getFileName().toString();
                     if (var11.endsWith(".js") || var11.endsWith(".json")) {
                        String var12 = new String(Files.readAllBytes(var27), StandardCharsets.UTF_8);
                        if (var12.contains(var0)) {
                           var21.append("  scripts/").append(var11).append(" 含引用\n");
                        }
                     }
                  }
               }
            }
         }

         Path var24 = var1.resolve("sprites");
         ArrayList<String> var26 = new ArrayList<>();
         if (Files.isDirectory(var24)) {
            try (Stream var28 = Files.list(var24)) {
               Iterator var30 = var28.iterator();

               while (var30.hasNext()) {
                  Path var32 = (Path)var30.next();
                  String var13 = var32.getFileName().toString();
                  if (var13.toLowerCase().startsWith("bullet_" + var0.toLowerCase()) && var13.endsWith(".png")) {
                     var26.add(var13);
                  }
               }
            }
         }

         BaseDialog var29 = new BaseDialog("删除弹药: " + var0);
         Table var31 = var29.cont;
         var31.defaults().pad(3.0F).left();
         var31.add("[lightgray]将删除独立弹药并清理引用，主体（炮塔/单位）保留：[]").left().wrap().width(520.0F).padBottom(4.0F).row();
         var31.add("[yellow]内容引用（自动清理）：[]").left().row();
         var31.add(var3.length() == 0 ? "  （无内容引用）\n" : var3.toString()).left().wrap().width(520.0F).row();
         var31.add("[yellow]脚本引用（不自动删，请手动检查）：[]").left().row();
         var31.add(var21.length() == 0 ? "  （无脚本引用）\n" : var21.toString()).left().wrap().width(520.0F).row();
         var31.add("[yellow]将删除文件：[]").left().row();
         var31.add("  moddata/bullets/" + var0 + ".json" + (var26.isEmpty() ? "" : "\n  " + String.join("\n  ", var26))).left().wrap().width(520.0F).row();
         var31.row();
         B.button(var31, "确认删除", "Del", () -> {
            try {
               for (Path var8x : var2) {
                  JsonValue var9x = new JsonReader().parse(new String(Files.readAllBytes(var8x), StandardCharsets.UTF_8));
                  if (var9x != null) {
                     cleanBulletRefs(var9x, null, var0, new int[3]);
                     Files.write(var8x, var9x.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
                  }
               }

               Files.deleteIfExists(var1.resolve("moddata/bullets").resolve(var0 + ".json"));
               if (Files.isDirectory(var24)) {
                  for (String var12x : var26) {
                     Files.deleteIfExists(var24.resolve(var12x));
                  }
               }

               var29.hide();
               Vars.ui.showInfo("已删除弹药 " + var0 + "\n内容引用已清理 " + (var4[0] + var4[1] + var4[2]) + " 处\n脚本引用请手动处理");
            } catch (Exception var10x) {
               Vars.ui.showInfo("删除失败: " + var10x);
            }
         }, 150.0F, 48.0F).padRight(8.0F);
         B.button(var31, "取消", "Cancel", () -> var29.hide(), 90.0F, 48.0F);
         var29.show();
      } catch (Exception var20) {
         Vars.ui.showInfo("删除失败: " + var20);
      }
   }

   private static void cleanBulletRefs(JsonValue var0, String var1, String var2, int[] var3) {
      for (JsonValue var4 = var0.child; var4 != null; var4 = var4.next) {
         String var5 = var4.name();
         if ("_shootTypeFile".equals(var5) && var4.isString() && var2.equals(var4.asString())) {
            var0.remove("_shootTypeFile");
            var3[2]++;
         } else if (var4.isObject() || var4.isArray()) {
            boolean var6 = var5 != null && (var5.equals("shootType") || var5.equals("bullet") || var5.equals("fragBullet") || var5.equals("intervalBullet"));
            // 12/3(18)：炮塔真正在游玩里用的弹药是顶层 weaponBullets[]（TurretBarrel.weaponBullets），
            //   同资源多弹药的 ammoAltBullets[] 同为弹药数组 —— 与 bullets/spawnBullets 同一类处理。
            boolean var7 = var5 != null && (var5.equals("bullets") || var5.equals("spawnBullets")
               || var5.equals("weaponBullets") || var5.equals("ammoAltBullets"));
            boolean var8 = "ammoTypes".equals(var5);
            if (var6 && var4.isObject() && bulletRefHit(var4.getString("name", ""), var2)) {
               var4.remove("name");
               var3[1]++;
            } else if (var7) {
               for (JsonValue var9 = var4.child; var9 != null; var9 = var9.next) {
                  if (var9.isObject() && bulletRefHit(var9.getString("name", ""), var2)) {
                     var9.remove("name");
                     var3[1]++;
                  }
               }
            } else if (var8) {
               for (JsonValue var10 = var4.child; var10 != null; var10 = var10.next) {
                  if (var10.isObject() && bulletRefHit(var10.getString("name", ""), var2)) {
                     var4.remove(var10.name());
                     var3[0]++;
                  }
               }
            }

            cleanBulletRefs(var4, var5, var2, var3);
         }
      }
   }

   /**
    * 12/3(18) 弹药节点是否指向这颗弹药文件。节点里的 name 一般是裸文件名（= 弹药文件名去掉 .json），
    * 但单位武器历史上出现过被加过 mod 前缀的写法（"111111111-111111111-bullet_xxx"）；
    * 引擎自己的解析也会补 "<mod>-" 前缀。所以「裸名相等」或「以 -<文件名> 结尾」都算命中，
    * 否则同一颗弹药换个写法就同步不到，表现为改完弹药单位/炮塔还是旧的。
    */
   static boolean bulletRefHit(String var0, String var1) {
      if (var0 == null || var1 == null) return false;
      String var2 = var0.trim();
      String var3 = var1.trim();
      if (var2.isEmpty() || var3.isEmpty()) return false;
      return var2.equals(var3) || var2.endsWith("-" + var3);
   }

   /**
    * 12/3(19) 用户要求：保存弹药后主动把新数据覆盖进已经引用它的炮塔/单位，
    * 并返回「&lt;炮塔/单位显名&gt; 的 &lt;武器名&gt;」清单，交给调用方弹窗。
    * <p>
    * 覆盖范围（都是游玩时真正会被读到的键）：炮塔 ammoTableBullets[]（TurretBarrel 运行时
    * 按这张表取弹，旧实现漏了它 —— 表现为改完弹药炮塔照打旧弹）、ammoRows[].bullet、
    * weaponBullets[] / ammoAltBullets[] / bullets[] / spawnBullets[]、
    * texLayers[].weapon.bullet、单位 weapons[].bullet、_shootTypeFile 对应的 shootType。
    */
   static ArrayList<String> syncBulletData(Path var0, String var1, JsonValue var2, ModState var25) {
      ArrayList<String> updated = new ArrayList<>();
      ArrayList<Path> var3 = new ArrayList<>();
      Path var4 = var0.resolve("content");
      if (Files.isDirectory(var4)) {
         Path var5 = var4.resolve("blocks");
         Path var6 = var4.resolve("units");
         if (Files.isDirectory(var5)) {
            try (Stream<Path> var7 = Files.list(var5)) {
               var7.filter(var0x -> var0x.toString().endsWith(".json")).forEach(var3::add);
            } catch (Exception var16) {
            }
         }

         if (Files.isDirectory(var6)) {
            try (Stream<Path> var19 = Files.list(var6)) {
               var19.filter(var0x -> var0x.toString().endsWith(".json")).forEach(var3::add);
            } catch (Exception var14) {
            }
         }
      }

      for (Path var18 : var3) {
         try {
            String var20 = new String(Files.readAllBytes(var18), StandardCharsets.UTF_8);
            JsonValue var8 = new JsonReader().parse(var20);
            ArrayList<String> hits = new ArrayList<>();
            syncBulletNode(var8, var1, var2, hits, "");
            if (!hits.isEmpty()) {
               Files.write(var18, var8.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
               String owner = ContentNames.display(var25, var18);
               if (owner == null || owner.trim().isEmpty()) {
                  owner = ContentNames.stemOf(var18);
               }
               for (String weapon : hits) {
                  String line = owner + " 的 " + (weapon == null || weapon.trim().isEmpty() ? "武器" : weapon.trim());
                  if (!updated.contains(line)) {
                     updated.add(line);
                  }
               }
            }
         } catch (Exception var10) {
         }
      }
      return updated;
   }

   /**
    * 递归覆盖弹药节点。weapon 是当前所在的武器名（炮塔 = 贴图层名 / ammoRows 的 owner，
    * 单位 = weapons[].name），命中时原样带回，用于「更新至 X 的 Y」清单。
    */
   private static void syncBulletNode(JsonValue var0, String var1, JsonValue var2, ArrayList<String> var3, String var4) {
      for (JsonValue var5 = var0.child; var5 != null; var5 = var5.next) {
         String var6 = var5.name();
         if ("_shootTypeFile".equals(var6) && var5.isString() && var1.equals(var5.asString())) {
            JsonValue var10 = var0.get("shootType");
            if (var10 != null && var10.isObject()) {
               replaceBulletNode(var10, var2);
               var3.add(var4);
            }
         } else if (var5.isObject() || var5.isArray()) {
            boolean var7 = var6 != null && (var6.equals("shootType") || var6.equals("bullet") || var6.equals("fragBullet") || var6.equals("intervalBullet"));
            // 12/3(18/19)：炮塔游玩时真正取弹的是 ammoTableBullets[]（TurretBarrel.ammoTableBullets），
            //   weaponBullets[]/ammoAltBullets[] 是每门武器的内联弹 —— 都在这里按原位替换，不动下标/归属。
            boolean var8 = var6 != null && (var6.equals("bullets") || var6.equals("spawnBullets")
               || var6.equals("weaponBullets") || var6.equals("ammoAltBullets")
               || var6.equals("ammoTableBullets"));
            boolean var9 = "ammoTypes".equals(var6);
            if (var7 && var5.isObject() && bulletRefHit(var5.getString("name", ""), var1)) {
               replaceBulletNode(var5, var2);
               var3.add(var4);
            } else if (var8) {
               int var11 = 0;
               for (JsonValue var12 = var5.child; var12 != null; var12 = var12.next, var11++) {
                  if (var12.isObject() && bulletRefHit(var12.getString("name", ""), var1)) {
                     replaceBulletNode(var12, var2);
                     // ammoTableBullets 与 ammoTableOwner 同序：按行取归属武器，弹窗里才写得出炮塔的哪门炮
                     var3.add("ammoTableBullets".equals(var6) ? ammoOwnerAt(var0, var11) : var4);
                  }
               }
            } else if (var9) {
               for (JsonValue var13 = var5.child; var13 != null; var13 = var13.next) {
                  if (var13.isObject() && bulletRefHit(var13.getString("name", ""), var1)) {
                     replaceBulletNode(var13, var2);
                     var3.add(var4);
                  }
               }
            } else if ("weapons".equals(var6) && var5.isArray()) {
               // 单位武器：每门武器的 name 就是弹窗里的武器名
               int var14 = 0;
               for (JsonValue var15 = var5.child; var15 != null; var15 = var15.next, var14++) {
                  String var16 = var15.isObject() ? var15.getString("name", "") : "";
                  if (var16 == null || var16.trim().isEmpty()) {
                     var16 = "武器" + (var14 + 1);
                  }
                  syncBulletNode(var15, var1, var2, var3, var16);
               }
            } else if ("texLayers".equals(var6) && var5.isArray()) {
               // 炮塔每个贴图层的 weapon 节点：层名（= 武器参数页标题）就是武器名
               for (JsonValue var17 = var5.child; var17 != null; var17 = var17.next) {
                  String var18 = var17.isObject() ? var17.getString("name", "") : "";
                  syncBulletNode(var17, var1, var2, var3, var18);
               }
            } else if ("ammoRows".equals(var6) && var5.isArray()) {
               // 弹药行自带 owner（"<层名>#barrel"），比层名更准
               for (JsonValue var19 = var5.child; var19 != null; var19 = var19.next) {
                  String var20 = var19.isObject() ? ammoShortOwner(var19.getString("owner", "")) : "";
                  syncBulletNode(var19, var1, var2, var3, var20);
               }
            } else {
               syncBulletNode(var5, var1, var2, var3, var4);
            }
         }
      }
   }

   /** 弹药表第 index 行归属的武器（ammoTableOwner 同序）；没有就返回空串。 */
   private static String ammoOwnerAt(JsonValue var0, int var1) {
      try {
         JsonValue var2 = var0.get("ammoTableOwner");
         if (var2 == null || !var2.isArray()) return "";
         JsonValue var3 = var2.child;
         for (int var4 = 0; var4 < var1 && var3 != null; var4++) {
            var3 = var3.next;
         }
         return var3 == null ? "" : ammoShortOwner(var3.asString());
      } catch (Throwable var5) {
         return "";
      }
   }

   /** owner 形如 "111111111-turret-2-top#barrel"，取 # 前的层名。 */
   private static String ammoShortOwner(String var0) {
      if (var0 == null) return "";
      int var1 = var0.indexOf('#');
      return (var1 > 0 ? var0.substring(0, var1) : var0).trim();
   }

   private static void replaceBulletNode(JsonValue var0, JsonValue var1) {
      try {
         JsonValue var2 = new JsonReader().parse(var1.toJson(OutputType.json));
         var0.child = var2.child;
         // 11/25 过滤：弹药文件里的 alwaysContinuous 只是本工具的中转标记（Weapon 的字段，BulletType 没有），
         //   同步进 content 的弹药节点会变成非法字段 —— 这里一律摘掉。
         var0.remove("alwaysContinuous");
      } catch (Exception var3) {
      }
   }

   static void pickBulletType(AmmoEditorUI.Row var0) {
      BaseDialog var1 = new BaseDialog("选择弹药类型");
      var1.setFillParent(true);
      Table var2 = var1.cont;
      var2.defaults().pad(3.0F);
      Table var3 = new Table();
      var3.top().left();
      ScrollPane var4 = new ScrollPane(var3);
      var4.setScrollingDisabled(true, false);
      var4.setStyle(new ScrollPaneStyle());
      var4.setOverscroll(false, false);
      String var5 = var0.type == null ? "" : var0.type.getText().trim();
      Runnable[] var6 = new Runnable[1];
      Consumer<String> var7 = var5x -> {
         var3.clearChildren();
         var3.add("[accent]" + majorLabel(var5x) + "[]  [lightgray]" + majorDesc(var5x) + "[]")
            .left()
            .wrap()
            .width(UIUtil.fitW(860.0F))
            .padBottom(6.0F)
            .colspan(3)
            .row();
         B.button(var3, "◀ 返回大类", "Back", () -> var6[0].run(), 130.0F, 40.0F).left().padBottom(4.0F).colspan(3).row();
         String[] var6x = majorCats(var5x);

         for (String[] var10 : BULLET_TYPES) {
            boolean var11 = false;

            for (String var15 : var6x) {
               if (var15.equals(var10[3])) {
                  var11 = true;
                  break;
               }
            }

            if (var11) {
               Table var16 = var3.table().get();
               boolean var17 = var10[0].equals(var5);
               var16.add((var17 ? "[green]✔ " : "") + var10[0]).left().width(250.0F).padRight(8.0F).color(var17 ? Color.green : Color.white);
               var16.add(var10[1]).left().color(Color.lightGray).width(300.0F).padRight(8.0F);
               var16.add(var10[2].isEmpty() ? "-" : var10[2]).left().color(Color.gray).width(220.0F).padRight(8.0F);
               B.button(var16, "选择", "Select", () -> {
                  var0.type.setText(var10[0]);
                  applyPreset(var0, var10[2]);
                  var0.type.setCursorPosition(0);
                  rebuildParams(var0);
                  var1.hide();
               }, 80.0F, 42.0F);
               var3.row();
            }
         }
      };
      var6[0] = () -> {
         var3.clearChildren();
         var3.add("[lightgray]先选**大类**，再选具体类型。原来 19 个细分类别已归并为 6 个大类；\n防空/炮弹之间的差别（如对空对地、爆炸半径）都在参数区里配，不再当成不同类别。[]")
            .left()
            .wrap()
            .width(UIUtil.fitW(860.0F))
            .padBottom(6.0F)
            .colspan(3)
            .row();

         for (String[] var7x : MAJOR_CLASSES) {
            Table var8 = var3.table().get();
            var8.add("[accent]" + var7x[1] + "[]").left().width(110.0F).padRight(8.0F);
            var8.add(var7x[3]).left().color(Color.lightGray).width(430.0F).padRight(8.0F).wrap();
            var8.add("[gray]" + majorTypeCount(var7x[0]) + " 种类型 / " + majorParamCount(var7x[0]) + " 个参数[]").left().width(180.0F).padRight(8.0F);
            String var9 = "";

            for (String[] var13 : BULLET_TYPES) {
               for (String var17 : majorCats(var7x[0])) {
                  if (var17.equals(var13[3])) {
                     var9 = var13[0];
                     break;
                  }
               }

               if (!var9.isEmpty()) {
                  break;
               }
            }

            String var18 = var9;
            B.button(var8, "选这一类", "Pick", () -> var7.accept(var7x[0]), 100.0F, 40.0F).padRight(6.0F);
            if (!var18.isEmpty()) {
               B.button(var8, "直接用 " + var18, "Use", () -> {
                  var0.type.setText(var18);

                  for (String[] var6x : BULLET_TYPES) {
                     if (var6x[0].equals(var18)) {
                        applyPreset(var0, var6x[2]);
                     }
                  }

                  var0.type.setCursorPosition(0);
                  rebuildParams(var0);
                  var1.hide();
               }, 190.0F, 40.0F);
            }

            var3.row();
         }
      };
      var6[0].run();
      var2.add(var4).grow().row();
      B.button(var1.cont, "关闭", "Close", var1::hide, 100.0F, 44.0F).padTop(6.0F);
      var1.show();
   }

   static void editNestedBullet(JsonValue var0, String var1, Runnable var2) {
      if (var0 != null && var1 != null) {
         boolean var3 = var1.equals("bullets") || var1.equals("spawnBullets");
         JsonValue var4 = var0.get(var1);
         JsonValue var5 = null;
         if (var4 != null) {
            if (var3) {
               var5 = var4.isArray() && var4.size > 0 ? var4.child : null;
            } else if (var4.isObject()) {
               var5 = var4;
            }
         }

         BaseDialog var7 = new BaseDialog("编辑嵌套子弹（" + var1 + "）");
         var7.setFillParent(true);
         Table var8 = new Table();
         var8.defaults().pad(3.0F);
         ScrollPane var9 = new ScrollPane(var8);
         var9.setScrollingDisabled(true, false);
         var9.setStyle(new ScrollPaneStyle());
         var9.setOverscroll(false, false);
         var7.cont.add(var9).grow();
         var7.cont.row();
         AmmoEditorUI.Row var10 = new AmmoEditorUI.Row();
         Table var11 = new Table();
         var11.left();
         var8.add("[lightgray]这一项是**嵌套弹药对象**：填数量（fragBullets/intervalBullets）只决定\"几发\"，这里决定\"那几发长什么样\"。[]").left().wrap().width(UIUtil.fitW(700.0F)).row();
         Table var12 = new Table();
         var12.left();
         var12.add("子弹类型").left().padRight(6.0F);
         var10.type = new TextField(var5 != null ? var5.getString("type", "BasicBulletType") : "BasicBulletType");
         var10.type.setMessageText("BasicBulletType / FlakBulletType …");
         var12.add(var10.type).width(230.0F).height(34.0F);
         B.button(var12, "选类型", "Pick", () -> pickBulletType(var10), 80.0F, 34.0F).padLeft(4.0F);
         B.button(var12, "清空此项", "Clear", () -> {
            var0.remove(var1);
            if (var2 != null) {
               var2.run();
            }

            var7.hide();
         }, 100.0F, 34.0F).padLeft(8.0F);
         var8.add(var12).left().row();
         var8.add(var11).growX().left().row();
         var10.jsonRoot = var5;
         if (var5 != null) {
            fillBullet(var10, var5);
         }

         var10.paramHost = var11;
         rebuildParams(var10);
         B.button(var7.cont, "保存并关闭", "Save", () -> {
            try {
               AmmoEditorUI.BulletValues var6 = values(var10);
               String var7x = var10.type == null ? "" : var10.type.getText().trim();
               if (var7x.isEmpty()) {
                  var7x = "BasicBulletType";
               }

               var6.type = var7x;
               if (var3) {
                  JsonValue var8x = var0.get(var1);
                  if (var8x == null || !var8x.isArray()) {
                     var8x = new JsonValue(ValueType.array);
                     var0.addChild(var1, var8x);
                  }

                  JsonValue var9x = var8x.child;
                  if (var9x == null || !var9x.isObject()) {
                     var9x = new JsonValue(ValueType.object);
                     if (var8x.child == null) {
                        var8x.addChild(var9x);
                     } else {
                        var8x.child.addChild(var9x);
                     }
                  }

                  overlayBulletValues(var9x, var6);
               } else {
                  JsonValue var11x = var0.get(var1);
                  if (var11x == null || !var11x.isObject()) {
                     var11x = new JsonValue(ValueType.object);
                     var0.addChild(var1, var11x);
                  }

                  overlayBulletValues(var11x, var6);
               }
            } catch (Throwable var10x) {
            }

            if (var2 != null) {
               var2.run();
            }

            var7.hide();
         }, 130.0F, 44.0F).padTop(6.0F).padRight(6.0F);
         B.button(var7.cont, "取消", "Cancel", var7::hide, 100.0F, 44.0F).padTop(6.0F);
         var7.show();
      }
   }

   static String[] majorCats(String var0) {
      for (String[] var4 : MAJOR_CLASSES) {
         if (var4[0].equals(var0)) {
            return var4[2].split(";");
         }
      }

      return new String[0];
   }

   static String majorRepType(String var0) {
      for (String[] var4 : MAJOR_REP) {
         if (var4[0].equals(var0)) {
            return var4[1];
         }
      }

      return "BasicBulletType";
   }

   static String majorKeyOfType(String var0) {
      return majorOf(catOf(var0));
   }

   static String majorLabel(String var0) {
      for (String[] var4 : MAJOR_CLASSES) {
         if (var4[0].equals(var0)) {
            return var4[1];
         }
      }

      return var0;
   }

   static String majorDesc(String var0) {
      for (String[] var4 : MAJOR_CLASSES) {
         if (var4[0].equals(var0)) {
            return var4[3];
         }
      }

      return "";
   }

   static String majorOf(String var0) {
      if (var0 == null) {
         return "kinetic";
      } else {
         for (String[] var4 : MAJOR_CLASSES) {
            for (String var8 : var4[2].split(";")) {
               if (var8.equals(var0)) {
                  return var4[0];
               }
            }
         }

         return "kinetic";
      }
   }

   static int majorTypeCount(String var0) {
      String[] var1 = majorCats(var0);
      int var2 = 0;

      for (String[] var6 : BULLET_TYPES) {
         for (String var10 : var1) {
            if (var10.equals(var6[3])) {
               var2++;
               break;
            }
         }
      }

      return var2;
   }

   static int majorParamCount(String var0) {
      String[] var1 = majorCats(var0);
      LinkedHashSet var2 = new LinkedHashSet();

      for (String[] var6 : PARAM_SPEC) {
         for (String var10 : var1) {
            if (visibleIn(var6, var10)) {
               var2.add(var6[0]);
               break;
            }
         }
      }

      return var2.size();
   }

   static String catLabel(String var0) {
      if (var0 == null) {
         return "其它";
      } else {
         switch (var0) {
            case "ball":
               return "弹丸类";
            case "lbolt":
               return "激光弹丸";
            case "driver":
               return "质量驱动器";
            case "artillery":
               return "炮弹";
            case "flak":
               return "防空弹";
            case "missile":
               return "导弹";
            case "liquid":
               return "液体类";
            case "sliquid":
               return "太空液体";
            case "fire":
               return "火焰类";
            case "laser":
               return "线段(延长弹丸)";
            case "continuous":
               return "持续光束";
            case "continuousLaser":
               return "射线(开火点→目标)";
            case "continuousFlame":
               return "持续火焰";
            case "point":
               return "点激光";
            case "point2":
               return "点弹（瞬时命中）";
            case "rail":
               return "轨道炮";
            case "shrapnel":
               return "破片射线";
            case "sap":
               return "吸取射线";
            case "lightning":
               return "闪电";
            case "emp":
               return "电磁脉冲";
            case "multi":
               return "多发弹";
            case "empty":
               return "无弹体（纯爆炸 / 占位）";
            default:
               return "其它";
         }
      }
   }

   static void applyPreset(AmmoEditorUI.Row var0, String var1) {
      if (var1 != null && !var1.trim().isEmpty()) {
         String var2 = var1.trim();
         if (var2.startsWith("set:")) {
            var2 = var2.substring(4);
         }

         for (String var6 : var2.split(";")) {
            int var7 = var6.indexOf(61);
            if (var7 > 0) {
               String var8 = var6.substring(0, var7).trim();
               String var9 = var6.substring(var7 + 1).trim();
               if (!var8.isEmpty()) {
                  setParam(var0, var8, var9);
               }
            }
         }
      }
   }

   static void setParam(AmmoEditorUI.Row var0, String var1, String var2) {
      TextField var3 = paramField(var0, var1);
      if (var3 != null) {
         var3.setText(var2);
      }
   }

   /** 11/18「不射击」开关：工程私有备份目录（moddata/noweapons，不参与 content 解析）。 */
   private static Path noFireBackupPath(Path jsonFile, ModState mod) {
      Path root = mod != null ? ModManager.projectRoot(mod) : null;
      if (root == null) {
         root = jsonFile.getParent().getParent().getParent();
      }
      String name = jsonFile.getFileName().toString();
      if (name.toLowerCase().endsWith(".json")) {
         name = name.substring(0, name.length() - 5);
      }
      return root.resolve("moddata").resolve("noweapons").resolve(name + ".json");
   }

   private static boolean weaponsIsEmpty(JsonValue root) {
      JsonValue w = root == null ? null : root.get("weapons");
      return w == null || !w.isArray() || w.child == null;
   }

   /** 是否处于「不射击」：weapons 为空且存在备份（两者同时成立才算，避免误判本来就没有武器的单位）。 */
   private static boolean isNoFire(Path jsonFile, JsonValue root, ModState mod) {
      try {
         return weaponsIsEmpty(root) && Files.isRegularFile(noFireBackupPath(jsonFile, mod));
      } catch (Throwable t) {
         return false;
      }
   }

   /**
    * 切换「不射击」：打开＝把 weapons[] 原样搬到 moddata/noweapons/&lt;名&gt;.json 并把 json 的 weapons 清空；
    * 关闭＝把备份搬回 weapons[] 并删备份。只改工程副本（mod），不触碰原版 jar / atlas。
    * @return 1 已写盘；0 无需改动；-1 失败
    */
   static int setNoFire(Path jsonFile, JsonValue root, ModState mod, boolean off) {
      try {
         Path backup = noFireBackupPath(jsonFile, mod);
         if (off) {
            JsonValue weapons = root.get("weapons");
            boolean hasWeapons = weapons != null && weapons.isArray() && weapons.child != null;
            if (hasWeapons) {
               Files.createDirectories(backup.getParent());
               JsonValue wrap = new JsonValue(ValueType.object);
               wrap.addChild("weapons", new JsonReader().parse(weapons.toJson(OutputType.json)));
               Files.write(backup, wrap.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
            } else if (!Files.isRegularFile(backup)) {
               // 本来就没有武器：只留一个空标记让勾选状态能保持；已有备份绝不覆盖（重复勾选幂等）
               Files.createDirectories(backup.getParent());
               JsonValue wrap = new JsonValue(ValueType.object);
               wrap.addChild("weapons", new JsonValue(ValueType.array));
               Files.write(backup, wrap.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
            }
            if (weaponsIsEmpty(root)) {
               return 0;
            }
            root.remove("weapons");
            root.addChild("weapons", new JsonValue(ValueType.array));
            Files.write(jsonFile, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
            return 1;
         }
         if (!Files.isRegularFile(backup)) {
            return 0;
         }
         JsonValue saved = new JsonReader().parse(new String(Files.readAllBytes(backup), StandardCharsets.UTF_8));
         JsonValue restored = saved == null ? null : saved.get("weapons");
         root.remove("weapons");
         root.addChild("weapons", restored != null
            ? new JsonReader().parse(restored.toJson(OutputType.json))
            : new JsonValue(ValueType.array));
         Files.write(jsonFile, root.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         Files.deleteIfExists(backup);
         return 1;
      } catch (Throwable t) {
         Vars.ui.showInfoToast("不射击开关失败: " + t, 3.0F);
         return -1;
      }
   }

   public static void edit(Path var0, JsonValue var1, String var2, ModState var3) {
      edit(var0, var1, var2, var3, null);
   }

   /** 12/04：带「保存并返回后刷新」回调的重载；varOnBack = 上一级列表页的刷新方法（可为 null）。 */
   public static void edit(Path var0, JsonValue var1, String var2, ModState var3, Runnable varOnBack) {
      onSavedBack = varOnBack;
      modRef = var3;
      curAmmoFile = var0;
      // 每次打开弹药/武器面板清一次单位清单缓存：刚新建的单位立刻能在「选单位」里出现
      invalidateUnits();
      boolean var4 = "weapons".equals(var2);
      boolean var5 = "shootType".equals(var2);
      BaseDialog var6 = new BaseDialog(var4 ? "武器配置(单位炮管)" : (var5 ? "单发弹药配置(能量/激光炮塔的 shootType)" : "弹药配置(炮塔弹药)"));
      var6.setFillParent(true);
      Table var7 = new Table();
      var7.defaults().pad(3.0F);
      var7.top();
      ScrollPane var8 = new ScrollPane(var7);
      var8.setScrollingDisabled(true, false);
      var8.setStyle(new ScrollPaneStyle());
      var8.setOverscroll(false, false);
      JsonValue var9 = var1;
      if (var1 == null) {
         try {
            String var10 = new String(Files.readAllBytes(var0), StandardCharsets.UTF_8);
            var9 = new JsonReader().parse(var10);
         } catch (Exception var43) {
            return;
         }
      }

      // 11/18 新增「不射击」总开关（只在单位「武器」面板出现）：
      //   勾上＝把 weapons[] 暂存到 moddata/noweapons/&lt;单位名&gt;.json 并清空 json，单位不再开火；
      //   取消＝把暂存的 weapons[] 原样搬回。只改工程副本，不碰原版 jar / atlas。
      if (var4) {
         final JsonValue noFireRoot = var9;
         final CheckBox noFireChk = new CheckBox("不射击（清空 weapons，可恢复）");
         noFireChk.setChecked(isNoFire(var0, noFireRoot, var3));
         final boolean[] noFireBusy = new boolean[]{false};
         noFireChk.changed(() -> {
            if (noFireBusy[0]) {
               return;
            }
            noFireBusy[0] = true;
            try {
               int varR = setNoFire(var0, noFireRoot, var3, noFireChk.isChecked());
               if (varR >= 0) {
                  Vars.ui.showInfoToast(noFireChk.isChecked()
                     ? "已关闭该单位射击（原武器配置已暂存，取消勾选可恢复）"
                     : "已恢复该单位的武器配置", 2.0F);
                  var6.hide();
                  Core.app.post(() -> AmmoEditorUI.edit(var0, null, "weapons", var3));
               }
            } finally {
               noFireBusy[0] = false;
            }
         });
         var6.cont.add(noFireChk).left().padLeft(8.0F).padTop(6.0F).padBottom(2.0F);
         var6.cont.row();
      }
      // 11/29（用户指令）：主体贴图 / 预览画布 / 目标工具栏 改为「固定头部」，滚轮只滚下方武器列表。
      //   原实现把它们放在整页滚动内容里：下滚时预览被视口一条条裁掉（收敛），回滚又整块冒出来（释放），
      //   且相对背景主界面位移 → 丢失／别扭。固定头部后预览不再参与任何滚动位移。
      Table pvHeader = new Table();
      pvHeader.center();
      var6.cont.add(pvHeader).growX();
      var6.cont.row();
      // 12/02（用户要求）：弹药参数界面加「内名 / 显名」两个输入框，编辑方式与方块参数页一致 ——
      //   内名 = json 的 name 字段（保存时写回，不动文件名）；
      //   显名 = bundles/bundle.properties 的 <类型>.<内容id>.name（ContentNames 列表优先显示它）。
      //   只在「弹药配置 / 单发弹药配置」出现：单位「武器配置」改的是单位 json，不该在这里改名字。
      final TextField internalFld = new TextField(!var4 && var9.isObject() ? var9.getString("name", "") : "");
      final String nameCtype = var4 ? null : ammoContentType(var0);
      final TextField[] dispFld = new TextField[]{null};
      if (!var4) {
         Table nameBar = new Table();
         nameBar.left();
         internalFld.setMessageText("内名 name");
         if (nameCtype != null) {
            try {
               Path projRoot0 = ModManager.projectRoot(var3);
               String dispKey = nameCtype + "." + ParamEditorUI.engineContentId(var3, var0) + ".name";
               TextField df = new TextField("");
               String curDisp = ParamEditorUI.readBundleValue(ParamEditorUI.bundleFileOf(projRoot0), dispKey);
               if (curDisp != null) {
                  df.setText(curDisp);
               }
               df.setMessageText("空 = 沿用默认显名");
               dispFld[0] = df;
            } catch (Throwable ignored) {
            }
         }
         nameBar.add("内名 name:").left().padRight(4.0F);
         nameBar.add(internalFld).width(250.0F).height(32.0F).padRight(12.0F);
         if (dispFld[0] != null) {
            nameBar.add("显名 displayName:").left().padRight(4.0F);
            nameBar.add(dispFld[0]).width(210.0F).height(32.0F);
         }
         var6.cont.add(nameBar).growX().padLeft(8.0F).padBottom(2.0F);
         var6.cont.row();
      }
      var6.cont.add(var8).grow();
      var6.cont.row();

      JsonValue var44 = var9;
      ArrayList var11 = new ArrayList();
      ArrayList var12 = new ArrayList();
      int[] var13 = new int[]{-1};
      Texture[] var14 = new Texture[]{null};
      Table var15 = new Table();
      boolean[] var16 = new boolean[]{true};
      CheckBox[] var17 = new CheckBox[1];
      final int[] var18 = new int[]{0};
      boolean[] var19 = new boolean[]{false};
      final AmmoEditorUI.PvState[] var20 = new AmmoEditorUI.PvState[]{null};
      CheckBox[] var21 = new CheckBox[]{null};
      final boolean[] var22 = new boolean[]{true};
      Table var23 = new Table();
      var23.add("目标:").left().padRight(4.0F);
      TextButton[] var24 = new TextButton[3];
      String[] var25 = new String[]{"武器位置", "开火点", "引擎"};
      final Runnable var26 = () -> {
         for (int var4x = 0; var4x < var24.length; var4x++) {
            var24[var4x].setChecked(var18[0] == var4x);
         }

         var19[0] = var18[0] == 2;
         AmmoEditorUI.PvState var5x = var20[0];
         if (var5x != null) {
            var5x.target = var18[0];
         }
      };
      Label[] var10000 = new Label[]{null};
      final Runnable var28 = () -> refreshPreview(var11, var13, var12, var14, var15, var21, var17, var16, var19, var18, var23, var20, var3, var0, var22);

      for (int var29 = 0; var29 < var25.length; var29++) {
         final int var30 = var29;
         TextButton var31 = new TextButton(var25[var29], Styles.flatt);
         var31.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent var1, float var2, float var3) {
               var18[0] = var30;
               var26.run();
               var28.run();
            }
         });
         var31.setChecked(var29 == 0);
         var24[var29] = var31;
         var23.add(var31).width(62.0F).height(30.0F).padRight(2.0F);
      }

      var23.row();
      final TextButton var45 = new TextButton("旋转 Rotate", Styles.flatt);
      var45.addListener(new ClickListener() {
         @Override
         public void clicked(InputEvent var1, float var2, float var3) {
            var22[0] = var45.isChecked();
            AmmoEditorUI.PvState var4 = var20[0];
            if (var4 != null) {
               var4.rotateMode = var22[0];
            }

            var28.run();
         }
      });
      var23.add(var45).width(112.0F).height(30.0F).padRight(6.0F);
      var45.setChecked(var22[0]);
      TextField[] var30 = new TextField[]{new TextField("0")};
      var30[0].setFilter((var0x, var1x) -> Character.isDigit(var1x) || var1x == '-' || var1x == '.');
      previewRotFld[0] = var30[0];
      var30[0].changed(() -> {
         AmmoEditorUI.PvState var2x = var20[0];
         if (var2x != null) {
            try {
               float var3x = Float.parseFloat(var30[0].getText().trim());
               var2x.rotation = clampRot(var3x);
               syncPreview(var2x);
            } catch (Exception var4x) {
            }
         }
      });
      var23.add("角°:").left().padRight(4.0F);
      var23.add(var30[0]).width(48.0F).height(30.0F).padRight(8.0F);
      final TextField viewFld = new TextField("100");
      viewFld.setFilter((var0x, var1x) -> Character.isDigit(var1x) || var1x == '.');
      viewFld.changed(() -> {
         AmmoEditorUI.PvState var2x = var20[0];
         if (var2x != null && var2x.canvas != null) {
            try {
               float pct = Float.parseFloat(viewFld.getText().trim());
               pct = Math.max(20.0F, Math.min(400.0F, pct));
               var2x.viewPct = pct;
               var2x.canvas.setScale(pct / 100.0F * var2x.areaPct / 100.0F);
            } catch (Exception ignored) {
            }
         }
      });
      var23.add("视图%:").left().padRight(4.0F);
      var23.add(viewFld).width(56.0F).height(30.0F).padRight(6.0F);
      // 11/29（用户指令）：给「武器贴图编辑部分」这块界面本身加一条 收敛/释放 滑条。
      //   收敛（左）= 预览区（画布 + 箭头 + 开火点 + 描边）连同占位一起收缩，把高度让给下面的武器列表；
      //   释放（右）= 恢复整块原始大小。只改界面占位与画布整组缩放，不写 json、不改贴图、不改任何武器参数。
      //   30%~100%，默认 100%；左边「视图%」仍是原来的贴图缩放，两者叠加互不覆盖。
      var23.add("界面收敛/释放:").left().padRight(4.0F);
      Slider areaSl = new Slider(30.0F, 100.0F, 1.0F, false);
      Label areaPctLab = new Label("100%");
      areaPctLab.setColor(Color.lightGray);
      areaSl.setValue(100.0F);
      areaSl.changed(() -> {
         float pct = (float)Math.round(areaSl.getValue());
         areaPctLab.setText((int)pct + "%");
         AmmoEditorUI.PvState var2x = var20[0];
         if (var2x != null) {
            var2x.areaPct = pct;
            applyPreviewArea(pvHeader, var15, var2x);
         }
      });
      var23.add(areaSl).width(150.0F).height(24.0F).padRight(4.0F);
      var23.add(areaPctLab).width(44.0F).left();
      var23.row();
      B.button(var23, "应用变换", "Apply", () -> {
         AmmoEditorUI.PvState var4x = var20[0];
         if (var4x != null && var4x.row != null) {
            if (var4x.row.sxField != null) {
               var4x.scaleX = parseF(var4x.row.sxField.getText(), var4x.scaleX);
            }

            if (var4x.row.syField != null) {
               var4x.scaleY = parseF(var4x.row.syField.getText(), var4x.scaleY);
            }

            if (var4x.row.rotField != null) {
               var4x.rotation = clampRot(parseF(var4x.row.rotField.getText(), var4x.rotation));
            }

            var4x.row.spriteSX = var4x.scaleX;
            var4x.row.spriteSY = var4x.scaleY;
            var4x.row.spriteRot = var4x.rotation;
            Path var5x = var3 != null ? ModManager.projectRoot(var3) : var0.getParent().getParent().getParent();
            Path var6x = ensureWeaponSprite(var4x.row, var5x);
            if (var6x == null) {
               Vars.ui.showInfoToast("该贴图无来源（非原版/图集/工程），无法写回", 2.5F);
            } else {
               if (applyTransformToSprite(var4x, var6x)) {
                  Vars.ui.showInfoToast("已应用变换并写回贴图（重新打包后游戏内生效）", 2.0F);
                  var28.run();
               } else {
                  Vars.ui.showInfoToast("应用失败：无法读写贴图文件", 2.0F);
               }
            }
         } else {
            Vars.ui.showInfoToast("请先选中一个武器", 1.5F);
         }
      }, 96.0F, 30.0F);
      CheckBox var46 = new CheckBox("隐藏箭头");
      var46.changed(() -> {
         AmmoEditorUI.PvState var2x = var20[0];
         if (var2x != null && var2x.arrowBtns != null) {
            boolean var3x = !var46.isChecked();

            for (TextButton var7x : var2x.arrowBtns) {
               var7x.visible = var3x;
            }
         }
      });
      var23.add(var46).padLeft(8.0F);
      CheckBox outlineBox = new CheckBox("显示描边 Outline");
      outlineBox.setChecked(showOutline);
      outlineBox.changed(() -> {
         showOutline = outlineBox.isChecked();
         var28.run();
      });
      var23.add(outlineBox).padLeft(8.0F);
      var17[0] = new CheckBox("显示开火点 Fire Point");
      var17[0].setChecked(true);
      var17[0].changed(() -> {
         var16[0] = var17[0].isChecked();
         var28.run();
      });
      if (var4) {
         String var32 = var0.getFileName().toString().replace(".json", "");

         try {
            Path var33 = var0.getParent().getParent().getParent();
            var14[0] = loadBodyTexture(var32, var33);
         } catch (Exception var42) {
         }

         Path var48 = var3 != null ? ModManager.projectRoot(var3) : var0.getParent().getParent().getParent();
         Table var34 = new Table();
         var34.left();
         var34.add("主体贴图 Body Tex").left().padRight(8.0F);
         B.button(var34, "编辑", "Edit", () -> PaintUI.editSprite(var32, "units", var3, () -> {
               var14[0] = loadBodyTexture(var32, var48);
               var28.run();
            }), 60.0F, 34.0F);
         B.button(var34, "选贴图", "Pick Tex", () -> TextureDictUI.show(null, "", var4x -> {
               if (writeBodySpriteFrom(var32, var4x, var48)) {
                  Vars.ui.showInfoToast(var4x == null || var4x.isEmpty() ? "已设为空贴图：主体贴图已清空（不显示）" : "主体贴图已插入（sprites/" + var32 + ".png）", 2.0F);
                  var14[0] = loadBodyTexture(var32, var48);
                  var28.run();
               } else {
                  Vars.ui.showInfoToast("该贴图无像素来源，无法插入主体贴图", 2.5F);
               }
            }), 90.0F, 34.0F);
         B.button(var34, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(var3, "", var5x -> {
               if (PaintUI.importVanillaToProject(var5x, var3, -1, -1, null, var32)) {
                  clearBodyTransform(var48, var32);
                  Vars.ui.showInfoToast(var5x == null || var5x.isEmpty() ? "已设为空贴图：主体贴图已清空（不显示）" : "已导入原版贴图 " + var5x + " → 主体贴图", 2.0F);
                  var14[0] = loadBodyTexture(var32, var48);
                  var28.run();
               } else {
                  Vars.ui.showInfoToast("导入原版贴图失败：" + var5x + "（该贴图不存在或尺寸过大）", 2.0F);
               }
            }), 100.0F, 34.0F);
         B.button(var34, "导入", "Import", () -> importLocalBodyTex(var32, var48, () -> {
               var14[0] = loadBodyTexture(var32, var48);
               var28.run();
            }), 60.0F, 34.0F);
         pvHeader.add(var34).width(UIUtil.fitW(470.0F)).padBottom(2.0F).padTop(4.0F).center();
         pvHeader.row();
         pvHeader.add(var15).width(UIUtil.fitW(660.0F)).height(UIUtil.fitH(515.0F)).padBottom(6.0F).padTop(4.0F).center();
         pvHeader.row();
         var23.touchable = Touchable.enabled;   // 面板自身消费点击，避免穿透到下层
         pvHeader.add(var23).left().width(UIUtil.fitW(600.0F)).padBottom(6.0F);
         pvHeader.row();
         var28.run();
      }

      Table var47 = new Table();
      var47.top();
      ScrollPane var49 = new ScrollPane(var47);
      var49.setScrollingDisabled(false, false);
      var49.setFadeScrollBars(false);
      var49.setOverscroll(false, false);
      var7.add(var49).width(UIUtil.fitW(700.0F)).growY();
      var7.row();
      JsonValue var50 = var44.get(var2);
      if (var50 == null && var5) {
         var50 = var44;
      }

      Path var35 = var3 != null ? ModManager.projectRoot(var3) : var0.getParent().getParent().getParent();
      if (var50 != null && var4) {
         for (JsonValue var52 = var50.child; var52 != null; var52 = var52.next) {
            AmmoEditorUI.Row var54 = newRow(var47, var11, var4, var13, var12, var28, var3, var0, false, var20);
            var54.name.setText(var52.getString("name", ""));
            setIf(var54.reload, var52.getFloat("reload", 0.0F));
            setIf(var54.rotateSpeed, var52.getFloat("rotateSpeed", 0.0F));
            // 10/26 用户指令（run10）：位置 X/Y 直读直写 json 原始值（不再交换/取反）。
            // 游玩武器偏移=单位本地坐标 trns(unitRot-90, x, y)，随单位朝向旋转（引擎物理，T23 实证）。
            // 10/27 F1（EngineProbe 实测）：json 缺 x/y 时引擎回落类缺省 x=5,y=0（Weapon.java 实证），预览必须按引擎预填；
            // 0 值也显示（不留空）——否则用户误删字段 → 保存 remove → 引擎回落 (5,0) → 预览≠游玩。
            setIfKeep(var54.wx, var52.getFloat("x", 5.0F));
            setIfKeep(var54.wy, var52.getFloat("y", 0.0F));
            setIf(var54.shootCone, var52.getFloat("shootCone", 0.0F));
            setIf(var54.recoil, var52.getFloat("recoil", 0.0F));
            setIf(var54.inaccuracy, var52.getFloat("inaccuracy", 0.0F));
            if (var52.get("shootX") != null) {
               // 10/26 run10：开火点 X/Y 直读直写 json 原始值（与武器位置同语义，见 T23）
               var54.shootX = String.valueOf(var52.getFloat("shootX", 0.0F));
            }

            if (var52.get("shootY") != null) {
               var54.shootY = String.valueOf(var52.getFloat("shootY", 0.0F));
            }

            String var38 = var52.getString("top", "");
            if (!var38.isEmpty() && var54.name.getText().trim().isEmpty()) {
               var54.name.setText(var38);
            }

            if (var54.mirror != null) {
               var54.mirror.setChecked(var52.getBoolean("mirror", false));
            }

            // 11/14 自转向：读 json 的 rotate（缺省=false，与引擎 Weapon.rotate 默认一致）
            if (var54.rotateChk != null) {
               var54.rotateChk.setChecked(var52.getBoolean("rotate", false));
            }

            // 11/25 只受开火控制：武器节点写的是 type=newtest.HoldBeamWeapon → 勾上；
            //   兼容上一版留下的 alwaysContinuous 键（旧存档读出来也当勾选）。
            if (var54.alwaysContChk != null) {
               var54.alwaysContChk.setChecked(isHoldBeamWeaponNode(var52) || var52.getBoolean("alwaysContinuous", false));
            }

            // 11/18 场域：读武器节点上的场参数（type=newtest.FieldWeapon 或存在 fieldRadius 视为开启）
            fillFieldValues(var54, var52);

            var54.spriteSX = var52.getFloat("spriteScaleX", 1.0F);
            var54.spriteSY = var52.getFloat("spriteScaleY", 1.0F);
            var54.spriteRot = var52.getFloat("spriteRotation", 0.0F);
            var54.spriteRotMigrated = var52.getBoolean("spriteRotMigrated", false);
            JsonValue var39 = var52.get("bullet");
            var54.jsonRoot = var39;
            // 11/15 兵工厂（纯加法）：武器节点自己就是 ArmoryWeapon 时，勾上开关并回填制造单位；
            // 它本来就没有 bullet，所以这一支不读 bullet。
            if (isArmoryWeaponNode(var52)) {
               if (var54.armoryChk != null) {
                  var54.armoryChk.setChecked(true);
               }
               if (var54.armoryUnit != null) {
                  var54.armoryUnit.setText(var52.getString("spawnUnit", ""));
               }
               // 11/15 补：制造速率按「秒」回填（引擎 reload 是帧，60 帧 = 1 秒）
               if (var54.armorySec != null) {
                  setIf(var54.armorySec, armorySecondsFromReload(var52.getFloat("reload", 60.0F)));
               }
               // 11/15 新增：快捷键字符回填（hotkey 为空就是没设）
               if (var54.armoryKey != null) {
                  var54.armoryKey.setText(var52.getString("hotkey", ""));
               }
               if (var54.reloadLabel != null) {
                  var54.reloadLabel.setText(reloadLabelText(var54));
               }
            } else if (var39 != null) {
               fillBullet(var54, var39);
               if (var54.bulletName != null && var39.isObject()) {
                  String var40 = var39.getString("name", "");
                  if (!var40.isEmpty()) {
                     Path var41 = ModManager.projectRoot(var3).resolve("moddata/bullets").resolve(var40 + ".json");
                     if (Files.isRegularFile(var41)) {
                        var54.bulletName.setText(var40);
                     }
                  }
               }
               // 11/25 开关回填（文件侧）：单发弹药文件里勾过就带过来，保存时随文件搬进武器节点
               if (var54.alwaysContChk != null && var54.bulletName != null) {
                  String varFile = var54.bulletName.getText().trim();
                  if (!varFile.isEmpty()) {
                     Path varFileP = ModManager.projectRoot(var3).resolve("moddata/bullets").resolve(varFile + ".json");
                     if (Files.isRegularFile(varFileP)) {
                        try {
                           if (new JsonReader().parse(new String(Files.readAllBytes(varFileP), StandardCharsets.UTF_8))
                              .getBoolean("alwaysContinuous", false)) {
                              var54.alwaysContChk.setChecked(true);
                           }
                        } catch (Throwable ignored) {
                        }
                     }
                  }
               }
            }

            rebuildParams(var54);
            refreshTopPrev(var54.topPrev, var54.name.getText().trim(), var35);
            if (var54.sprite != null) {
               refreshPrev(var54.spPrev, var54.sprite.getText().trim(), var35);
            }

            if (var54.hitEffect != null) {
               refreshEffect(var54.hePrev, var54.hitEffect.getText().trim());
            }
         }
      } else if (var5) {
         if (var50 != null && var50.isObject()) {
            AmmoEditorUI.Row var36 = newRow(var47, var11, false, var13, var12, var28, var3, var0, true, var20);
            var36.name.setText("shootType");
            var36.jsonRoot = var50;
            fillBullet(var36, var50);
            rebuildParams(var36);
            if (var36.sprite != null) {
               refreshPrev(var36.spPrev, var36.sprite.getText().trim(), var35);
            }

            if (var36.hitEffect != null) {
               refreshEffect(var36.hePrev, var36.hitEffect.getText().trim());
            }
         }
      } else if (var50 != null) {
         for (JsonValue var51 = var50.child; var51 != null; var51 = var51.next) {
            AmmoEditorUI.Row var37 = newRow(var47, var11, var4, var13, var12, var28, var3, var0, false, var20);
            var37.name.setText(var51.name == null ? "" : var51.name);
            var37.jsonRoot = var51;
            fillBullet(var37, var51);
            rebuildParams(var37);
            if (var37.sprite != null) {
               refreshPrev(var37.spPrev, var37.sprite.getText().trim(), var35);
            }

            if (var37.hitEffect != null) {
               refreshEffect(var37.hePrev, var37.hitEffect.getText().trim());
            }
         }
      }

      if (var4 && var11.size() > 0 && var13[0] < 0) {
         var13[0] = 0;
         var28.run();
      }

      if (!var5) {
         B.button(
               var7,
               "+ 添加" + (var4 ? "武器" : "弹药"),
               var4 ? "Add Weapon" : "Add Ammo",
               () -> {
                  // 11/29（用户：多武器要实时）——新加的一门立刻进画布（原来要再点一次「选中」才重建）
                  newRow(var47, var11, var4, var13, var12, var28, var3, var0, false, var20);
                  var28.run();
               },
               165.0F,
               48.0F
            )
            .padTop(6.0F);
         var7.row();
      }

      Table var53 = new Table();
      var6.cont.add(var53).right().padBottom(4.0F);
      var6.cont.row();
      Runnable var55 = () -> {
         AmmoEditorUI.PvState var7x = var20[0];
         if (var7x != null && var7x.row != null) {
            AmmoEditorUI.Row var8x = var7x.row;
            // 10/26 缩放/旋转输入框保存时纳入（原仅"应用变换"时读取；直接保存会写旧值导致重进重置）
            if (var8x.sxField != null) {
               var7x.scaleX = parseF(var8x.sxField.getText(), var7x.scaleX);
            }

            if (var8x.syField != null) {
               var7x.scaleY = parseF(var8x.syField.getText(), var7x.scaleY);
            }

            if (var8x.rotField != null) {
               var7x.rotation = clampRot(parseF(var8x.rotField.getText(), var7x.rotation));
            }

            var8x.spriteSX = var7x.scaleX;
            var8x.spriteSY = var7x.scaleY;
            var8x.spriteRot = var7x.rotation;
            if (var8x.spriteSX != 1.0F || var8x.spriteSY != 1.0F || var8x.spriteRot != 0.0F) {
               Path var9x = var3 != null ? ModManager.projectRoot(var3) : var0.getParent().getParent().getParent();
               Path var10x = ensureWeaponSprite(var8x, var9x);
               if (var10x == null) {
                  Vars.ui.showInfoToast("注意：变换未写回——贴图无来源（非原版/图集/工程），请先导入贴图后再应用", 3.0F);
               } else if (applyTransformToSprite(var7x, var10x)) {
                  Vars.ui.showInfoToast("已应用变换并写回贴图（重新打包后游戏内生效）", 2.0F);
               } else {
                  Vars.ui.showInfoToast("注意：变换写回失败，贴图保持原样", 3.0F);
               }
            }
         }

         // 12/02 内名/显名写回（与方块参数页一致：内名进 json 的 name，显名进 bundle）
         if (!var4) {
            try {
               String nm = internalFld.getText() == null ? "" : internalFld.getText().trim();
               if (!nm.isEmpty() && var44 != null && var44.isObject()) {
                  setStr(var44, "name", nm);
               }
            } catch (Throwable ignored) {
            }
            try {
               if (dispFld[0] != null && nameCtype != null) {
                  Path projRoot1 = ModManager.projectRoot(var3);
                  String dispKey1 = nameCtype + "." + ParamEditorUI.engineContentId(var3, var0) + ".name";
                  String dv = dispFld[0].getText() == null ? "" : dispFld[0].getText().trim();
                  ParamEditorUI.writeBundleValue(ParamEditorUI.bundleFileOf(projRoot1), dispKey1, dv);
               }
            } catch (Throwable ignored) {
            }
         }
         save(var0, var44, var2, var11, var4);
      };
      // 11/29（用户指令）：把「保存并返回」挪到底部正中那个大按钮的位置（原 210×64 的「← 返回」），
      //   底部的「← 返回」改由右下角那个小「← 返回」承担 —— 两者互换位置；「返回」的确认弹窗逻辑不变。
      B.button(var53, "← 返回", "Back", () -> {
         BaseDialog var2x = new BaseDialog("未保存的修改");
         var2x.cont.add("保存并返回吗？").padBottom(12.0F);
         var2x.cont.row();
         var2x.cont.button("保存并返回", () -> {
            var55.run();
            var2x.hide();
            var6.hide();
            Vars.ui.showInfoToast("已保存", 2.0F);
            runSavedBack();
         }).size(140.0F, 50.0F).padRight(10.0F);
         var2x.cont.button("不保存返回", () -> {
            var2x.hide();
            var6.hide();
         }).size(140.0F, 50.0F).padRight(10.0F);
         var2x.cont.button("取消", () -> var2x.hide()).size(100.0F, 50.0F);
         var2x.show();
      }, 95.0F, 48.0F);
      B.button(var6.buttons, "保存并返回", "Save & Back", () -> {
         var55.run();
         var6.hide();
         Vars.ui.showInfoToast("已保存", 2.0F);
         runSavedBack();
      }, 210.0F, 64.0F);
      var6.closeOnBack();
      var6.show();
   }

   /**
    * 12/04（用户要求）：保存并返回后自动刷新上一级页面 —— 显名/内名改完立刻按新值重建列表，
    * 屏幕上不会留着旧名字那一行。刷新放到下一帧（post），避免在对话框 hide() 的同帧里重排父表。
    */
   private static void runSavedBack() {
      Runnable var0 = onSavedBack;
      onSavedBack = null;
      if (var0 == null) return;
      try {
         Core.app.post(var0);
      } catch (Throwable ignored) {
      }
   }

   static void refreshPreview(
      List<AmmoEditorUI.Row> var0,
      int[] var1,
      List<TextButton> var2,
      Texture[] var3,
      Table var4,
      CheckBox[] var5,
      CheckBox[] var6,
      boolean[] var7,
      boolean[] var8,
      int[] var9,
      Table var10,
      AmmoEditorUI.PvState[] var11,
      ModState var12,
      Path var13,
      boolean[] var14
   ) {
      Label[] var15 = new Label[]{null};

      for (int var16 = 0; var16 < var2.size(); var16++) {
         ((TextButton)var2.get(var16)).setChecked(var1[0] == var16);
      }

      if (var1[0] >= 0 && var1[0] < var0.size() && ((AmmoEditorUI.Row)var0.get(var1[0])).mirror != null) {
         CheckBox var50 = ((AmmoEditorUI.Row)var0.get(var1[0])).mirror;
         if (var50 != var5[0]) {
            var5[0] = var50;
            var50.changed(() -> {
               if (var11[0] != null) {
                  rebuildMirror(var11[0], var4);
               }
            });
         }
      } else {
         var5[0] = null;
      }

      var4.clearChildren();
      var4.top();
      String var51 = var1[0] >= 0 && var1[0] < var0.size() ? ((AmmoEditorUI.Row)var0.get(var1[0])).name.getText().trim() : "-";
      var15[0] = new Label("选中:" + var51, Styles.defaultLabel);
      var15[0].setColor(Color.yellow);
      var15[0].setWrap(false);
      Table var17 = new Table();
      var17.top().left();
      var17.add(var15[0]).left().padRight(16.0F);
      if (var6[0] != null) {
         var17.add(var6[0]).left().padRight(16.0F);
      }

      if (var5[0] != null) {
         var17.add(var5[0]).left();
      }

      boolean var18 = var1[0] >= 0 && var1[0] < var0.size();
      if (!var18) {
         var4.add(var17).left().padBottom(4.0F);
         var4.row();
         if (var3[0] != null) {
            var4.add(new Image(var3[0])).size(120.0F).center();
         } else {
            var4.add("无主体贴图\n(预览)").color(Color.gray).center();
         }
      } else {
         final AmmoEditorUI.Row var19 = (AmmoEditorUI.Row)var0.get(var1[0]);
         Path var20 = var12 != null ? ModManager.projectRoot(var12) : var13.getParent().getParent().getParent();
         // 10/27 方案A：预览画布主体/武器按贴图原尺寸显示（L=1 只是显示缩放，非偏移系数）；
         // 10/26 修正：位置偏移必须另 ×TILE_PX=8（引擎 1tile=8px，Weapon.draw 实证），拖拽/箭头/开火点换算同步 ÷8——
         // 否则"预览贴近主体、游玩飞出很远"且拖拽过于灵敏（10/27 曾把偏移系数误设为 1，差 8 倍）
         // 画布 640x500 容纳 176x235 主体+旋转武器+四周按钮（原 440x340 会遮按钮）
         float var21 = 640.0F;
         float var22 = 500.0F;
         final float var23 = 1.0F;
         final float var24 = var21 / 2.0F;
         final float var25 = var22 / 2.0F;
         final WidgetGroup var26 = new WidgetGroup();
         var26.setSize(var21, var22);
         var26.setTransform(true);              // 视图缩放用：整组一起缩放，不影响数据
         var26.setOrigin(var21 / 2.0F, var22 / 2.0F);
         var26.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
               var1.stop();
               return true;
            }
         });
         final AmmoEditorUI.PvState var27 = new AmmoEditorUI.PvState();
         // 11/29：沿用上一份预览状态的「收敛/释放」缩放值（重建时先取旧值再覆盖 holder）
         var27.viewPct = var11[0] != null ? var11[0].viewPct : 100.0F;
         var27.areaPct = var11[0] != null ? var11[0].areaPct : 100.0F;
         var11[0] = var27;
         var27.row = var19;
         var27.scale = var23;
         var27.canvas = var26;
         // 11/29：重建画布时沿用「界面收敛/释放」滑条（=视图% × 界面比例）当前的缩放值，
         //   否则每次刷新（切选中/勾描边/加武器）都会把预览弹回 100%，滑条显示与实际不一致。
         var26.setScale(var27.viewPct / 100.0F * var27.areaPct / 100.0F);
         var27.cw = var21;
         var27.ch = var22;
         var27.cx = var24;
         var27.cy = var25;
         var27.status = var15[0];
         var27.showFire = var7[0];
         var27.showEngine = var8[0];
         var27.target = var9[0];
         var27.rotateMode = var14[0];
         var27.rotFld = previewRotFld[0];
         var27.texPath = weaponSpriteFile(var19, var20);
         // 10/26 旋转语义自动迁移：旧语义（rotation=内容角，游玩视觉 r-90）→ 新语义（rotation=视觉角，游玩视觉 r）。
         // 打开编辑器即重烘焙（.orig→内容 r+90），配合引擎渲染角 -90 → 游玩视觉=r=预览；幂等（json 标记防重复）
         migrateSpriteRotation(var19, var20);
         var27.scaleX = var19.spriteSX;
         var27.scaleY = var19.spriteSY;
         var27.rotation = var19.spriteRot;
         Image var28 = new Image(var3[0] != null ? var3[0] : placeholderTex());
         // 10/27 预览=游玩：主体按贴图原始尺寸×L（不再固定 120 正方形，消除武器/主体比例失真）
         float var29 = 120.0F;
         if (var3[0] != null && var3[0].width > 0 && var3[0].height > 0) {
            var29 = (float)var3[0].width * var23;
         }
         var28.setSize(var29, var3[0] != null && var3[0].height > 0 ? (float)var3[0].height * var23 : var29);
         var28.setPosition(var24 - var28.getWidth() / 2.0F, var25 - var28.getHeight() / 2.0F);

         // 机身描边：与武器描边同法——取"机身 png 路径"生成边缘纹理，画在机身下层
         if (showOutline) {
            try {
               String unitName = var13.getFileName().toString().replace(".json", "");
               Path bp1 = var20.resolve("sprites").resolve("units").resolve(unitName + ".png");
               Path bp2 = var20.resolve("sprites").resolve(unitName + ".png");
               Path bpng = Files.exists(bp1) ? bp1 : (Files.exists(bp2) ? bp2 : null);
               if (bpng != null) {
                  Pixmap bp = new Pixmap(bpng.toString());
                  Pixmap bo = makeOutlinePixmap(bp, 3);
                  bp.dispose();
                  Texture bt = new Texture(bo);
                  bo.dispose();
                  Image bImg = new Image(new TextureRegionDrawable(new TextureRegion(bt)));
                  bImg.setSize(var28.getWidth(), var28.getHeight());
                  bImg.setOrigin(var28.getWidth() / 2.0F, var28.getHeight() / 2.0F);
                  bImg.setPosition(var28.x, var28.y);
                  bImg.touchable = Touchable.disabled;
                  var26.addChild(bImg);
                  var27.bOutline = bImg;
               }
            } catch (Throwable t) {
            }
         }
         var26.addChild(var28);
         // 11/29（用户指令）：多武器一同显示 —— 选中一门之外，其余武器的贴图也画在同一画布上（各自 X/Y、缩放、旋转、
         //   镜像副本），先画在机身之上、选中贴图之下；选中那门仍带箭头/开火点/描边，行为和保存逻辑不变。
         //   原有实现只画 var19（选中行）一门，回看整把枪的构成时其它炮管整段缺失。
         var27.otherImgs = new ArrayList<>();
         var27.otherRows = new ArrayList<>();
         var27.otherMirrors = new ArrayList<>();
         for (AmmoEditorUI.Row varOther : var0) {
            if (varOther == null || varOther == var19 || varOther.name == null) {
               continue;
            }
            String varOtherName = varOther.name.getText().trim();
            // 名字为空也给占位块（有名字才算一门"可见武器"，但空名行不该整条消失——不然又变成"只能看到几门"）
            TextureRegion varOtherReg = varOtherName.isEmpty() ? null : weaponTexRegion(varOther, var20);
            // 11/29（用户：多武器只能显示两个）——原来没贴图的武器直接 continue，画布上就只剩「机身 + 选中那门」。
            //   改为与选中门同法：无贴图 → 24×24 橙色占位块，照样按该行的 X/Y、缩放、旋转、镜像摆放，
            //   先看清"共有几门、各在哪"，导入贴图后自动变真图（有贴图的分支与原来完全一致）。
            Image varOtherImg;
            if (varOtherReg != null) {
               varOtherImg = new Image(varOtherReg);
               varOtherImg.setSize((float)varOtherReg.width, (float)varOtherReg.height);
            } else {
               varOtherImg = new Image(placeholderTex());
               varOtherImg.setSize(48.0F, 48.0F);
            }
            varOtherImg.touchable = Touchable.disabled;
            var26.addChild(varOtherImg);
            var27.otherImgs.add(varOtherImg);
            var27.otherRows.add(varOther);
            if (varOther.mirror != null && varOther.mirror.isChecked()) {
               Image varOtherMir;
               if (varOtherReg != null) {
                  varOtherMir = makeMirrorImage(varOtherReg);
               } else {
                  varOtherMir = new Image(placeholderTex());
                  varOtherMir.setSize(48.0F, 48.0F);
               }
               varOtherMir.touchable = Touchable.disabled;
               var26.addChild(varOtherMir);
               var27.otherMirrors.add(varOtherMir);
            } else {
               var27.otherMirrors.add(null);
            }
         }
         TextButtonStyle var30 = new TextButtonStyle(Styles.flatt);
         Pixmap var31 = new Pixmap(16, 16);
         var31.fill(Color.rgba8888(0.0F, 0.0F, 0.0F, 0.45F));
         TextureRegionDrawable var32 = new TextureRegionDrawable(new TextureRegion(new Texture(var31)));
         var30.up = var32;
         var30.down = var32;
         var30.checked = null;
         var30.over = var32;
         var30.fontColor = Color.yellow;
         var30.downFontColor = Color.white;
         float var33 = 64.0F;
         TextButton var34 = new TextButton("▲", var30);
         var34.getLabel().setFontScale(1.5F);
         var34.setSize(var33, var33);
         var34.setPosition(var24 - var33 / 2.0F, 2.0F);
         var26.addChild(var34);
         TextButton var35 = new TextButton("▼", var30);
         var35.getLabel().setFontScale(1.5F);
         var35.setSize(var33, var33);
         var35.setPosition(var24 - var33 / 2.0F, var22 - var33 - 2.0F);
         var26.addChild(var35);
         TextButton var36 = new TextButton("◀", var30);
         var36.getLabel().setFontScale(1.5F);
         var36.setSize(var33, var33);
         var36.setPosition(2.0F, var25 - var33 / 2.0F);
         var26.addChild(var36);
         TextButton var37 = new TextButton("▶", var30);
         var37.getLabel().setFontScale(1.5F);
         var37.setSize(var33, var33);
         var37.setPosition(var21 - var33 - 2.0F, var25 - var33 / 2.0F);
         var26.addChild(var37);
         var27.arrowBtns = new TextButton[]{var34, var35, var36, var37};

         for (TextButton var41 : var27.arrowBtns) {
            var41.visible = true;
         }

         var27.rotBtns = new Element[1];
         AmmoEditorUI.ArcActor var52 = new AmmoEditorUI.ArcActor(var27);
         var52.addListener(ringDrag(var27, 0));
         var27.rotBtns[0] = var52;
         var52.visible = var27.rotateMode;
         var26.addChild(var52);
         var27.scaleBtns = new TextButton[2];

         for (int var53 = 0; var53 < 2; var53++) {
            TextButton var55 = new TextButton("", rectStyle());
            var55.setSize(30.0F, 30.0F);
            var55.addListener(scaleDrag(var27, var53));
            var27.scaleBtns[var53] = var55;
            var26.addChild(var55);
         }

         TextureRegion var54 = weaponTexRegion(var19, var20);
         final Image var56;
         if (var54 != null) {
            var56 = new Image(var54);
            // 10/27 预览=游玩：武器贴图初始尺寸=贴图原始尺寸（去掉 48 截断——>48px 原版大贴图预览比游玩小）
            var56.setSize((float)var54.width, (float)var54.height);
         } else {
            var56 = new Image(placeholderTex());
            var56.setSize(48.0F, 48.0F);
         }

         var27.wImg = var56;
         // 描边层：与引擎 Weapon.drawOutline 一致——单独一张"边缘纹理"，与武器同尺寸同角度，画在下层
         if (showOutline && var54 != null && var27.texPath != null && Files.exists(var27.texPath)) {
            try {
               Pixmap sp = new Pixmap(var27.texPath.toString());
               Pixmap op = makeOutlinePixmap(sp, 3);
               sp.dispose();
               Texture ot = new Texture(op);
               op.dispose();
               Image oImg = new Image(new TextureRegionDrawable(new TextureRegion(ot)));
               oImg.setSize(var56.getWidth(), var56.getHeight());
               oImg.touchable = Touchable.disabled;
               var26.addChild(oImg);
               var27.wOutline = oImg;
            } catch (Throwable t) {
            }
         }
         // 用户要求：武器贴图不参与命中（否则会挡住下面的箭头/圆环/缩放把手）
         var56.touchable = Touchable.disabled;
         var27.wt = var54;
         // 用户要求：武器贴图不再接受按住拖动——位置只能通过四向箭头移动（避免误触）。
         // 贴图仍保留为纯显示元素；命中/遮挡另见 Calc 的 B1 项。
         var26.addChild(var56);
         // 用户要求：删除 4 向朝向选择器（预览固定按“面右”= 进图默认 rotation=0 渲染）。
         boolean var46 = var19.mirror != null && var19.mirror.isChecked();
         if (var46) {
            var27.mImg = makeMirrorImage(var54);
            var27.mImg.touchable = Touchable.disabled;
            var26.addChild(var27.mImg);
         }

         if (var7[0]) {
            var27.fireCross = addFireCross(var26, 0.0F, 0.0F);
            var27.fireCross.addListener(fireCrossDrag(var27, false));
            if (var46) {
               var27.fireCrossM = addFireCross(var26, 0.0F, 0.0F);
               var27.fireCrossM.addListener(fireCrossDrag(var27, true));
            }
         }

         if (var8[0]) {
            var27.engineCross = addMarker(var26, Color.cyan, "E");
            AtlasRegion var47 = null;

            try {
               var47 = Core.atlas.white();
            } catch (Throwable var49) {
            }

            var27.engineImg = var47 != null ? new Image(var47) : new Image(dotTex(Color.cyan, 16));
            var27.engineImg.setSize(28.0F, 12.0F);
            var27.engineImg.setColor(0.35F, 0.85F, 1.0F, 0.75F);
            var26.addChild(var27.engineImg);
         }

         var34.addListener(arrowDrag("up", var27));
         var35.addListener(arrowDrag("down", var27));
         var36.addListener(arrowDrag("left", var27));
         var37.addListener(arrowDrag("right", var27));
         var4.add(var17).left().padBottom(4.0F);
         var4.row();
         // 11/29（用户指令）：画布先套一个「收缩框」——框的宽高跟随「界面收敛/释放」比例，
         //   画布本体仍是 640x500 的内部坐标系（武器/箭头/开火点坐标一律不重算），只在框内居中按比例缩放；
         //   这样收敛时整块预览是真的收掉占位（把高度让给下面的武器列表），而不是溢出后被裁成一条。
         float varArea = var27.areaPct / 100.0F;
         WidgetGroup pvFrame = new WidgetGroup();
         pvFrame.setSize(var21, var22 * varArea);
         var26.setPosition(0.0F, (var22 * varArea - var22) / 2.0F);
         pvFrame.addChild(var26);
         var27.frame = pvFrame;
         var4.add(pvFrame).size(var21, var22 * varArea).center();
         syncPreview(var27);
      }
   }

   static float g2sx(float var0, float var1, float var2) {
      return var1 + var0 * var2;
   }

   static float g2sy(float var0, float var1, float var2) {
      return var1 - var0 * var2;
   }

   static float s2gx(float var0, float var1, float var2) {
      return (var0 - var1) / var2;
   }

   static float s2gy(float var0, float var1, float var2) {
      return (var1 - var0) / var2;
   }

   static float[] fireCrossScreen(float var0, float var1, float var2, float var3, float var4, float var5, float var6, boolean var7) {
      float var8 = var7 ? -(var0 + var2) : var0 + var2;
      float var9 = var1 + var3;
      return new float[]{g2sx(var8, var4, var6), g2sy(var9, var5, var6)};
   }

   static float[] fireCrossDragToGame(float var0, float var1, float var2, float var3, float var4, float var5, float var6, boolean var7) {
      float var8 = s2gx(var0, var4, var6) - var2;
      float var9 = s2gy(var1, var5, var6) - var3;
      if (var7) {
         var8 = -var8;
      }

      return new float[]{var8, var9};
   }

   private static Texture dotTex(Color var0, int var1) {
      Pixmap var2 = new Pixmap(var1, var1);
      var2.fill(0);
      int var3 = var1 / 2;

      for (int var4 = 0; var4 < var1; var4++) {
         for (int var5 = 0; var5 < var1; var5++) {
            int var6 = var5 - var3;
            int var7 = var4 - var3;
            if (var6 * var6 + var7 * var7 <= var3 * var3) {
               var2.set(var5, var4, Color.rgba8888(var0.r, var0.g, var0.b, var0.a));
            }
         }
      }

      return new Texture(var2);
   }

   static Image makeMirrorImage(TextureRegion var0) {
      Image var1;
      if (var0 != null) {
         var1 = new Image(var0);
         // 10/27 预览=游玩：镜像武器贴图初始尺寸=贴图原始尺寸（同 wImg，去掉 48 截断）
         var1.setSize((float)var0.width, (float)var0.height);
      } else {
         var1 = new Image(placeholderTex());
         var1.setSize(48.0F, 48.0F);
      }

      return var1;
   }

   static void rebuildMirror(AmmoEditorUI.PvState var0, Table var1) {
      if (var0 != null) {
         try {
            boolean var2 = var0.row != null && var0.row.mirror != null && var0.row.mirror.isChecked();
            WidgetGroup var3 = findPreviewGroup(var1);
            if (var2 && var0.mImg == null && var3 != null) {
               var0.mImg = makeMirrorImage(var0.wt);
               var3.addChild(var0.mImg);
               syncPreview(var0);
            } else if (!var2 && var0.mImg != null) {
               var0.mImg.remove();
               var0.mImg = null;
               if (var0.fireCrossM != null) {
                  var0.fireCrossM.remove();
                  var0.fireCrossM = null;
               }

               syncPreview(var0);
            }
         } catch (Throwable var4) {
         }
      }
   }

   static WidgetGroup findPreviewGroup(Table var0) {
      try {
         for (Element var2 : var0.getChildren()) {
            if (var2 instanceof WidgetGroup) {
               return (WidgetGroup)var2;
            }
         }
      } catch (Throwable var3) {
      }

      return null;
   }

   private static void setIf(TextField var0, float var1) {
      if (var0 != null) {
         var0.setText(var1 == 0.0F ? "" : String.valueOf(var1));
      }
   }

   /** 10/27 F1：与 setIf 不同，0 值也显示（x/y 必须始终可见，防止被误当空字段删除）。 */
   private static void setIfKeep(TextField var0, float var1) {
      if (var0 != null) {
         var0.setText(String.valueOf(var1));
      }
   }

   private static void addField(Table var0, AmmoEditorUI.Row var1, TextField var2, String var3, String var4, int var5) {
      Table var6 = var0.table().padRight(4.0F).get();
      var6.add(var3).left().padBottom(2.0F).row();
      var6.add(var2).width((float)var5).height(34.0F);
   }

   private static float parseF(TextField var0) {
      try {
         String var1 = var0.getText().trim();
         return var1.isEmpty() ? 0.0F : Float.parseFloat(var1);
      } catch (Exception var2) {
         return 0.0F;
      }
   }

   private static float parseF(String var0) {
      try {
         if (var0 == null) {
            return 0.0F;
         } else {
            String var1 = var0.trim();
            return var1.isEmpty() ? 0.0F : Float.parseFloat(var1);
         }
      } catch (Exception var2) {
         return 0.0F;
      }
   }

   private static TextureRegion weaponTexRegion(AmmoEditorUI.Row var0, Path var1) {
      String var2 = var0.name == null ? "" : var0.name.getText().trim();
      if (var2.isEmpty()) {
         return null;
      } else {
         Path var3 = var1.resolve("sprites").resolve(var2 + ".png");
         Path var4 = var1.resolve("sprites").resolve("units").resolve(var2 + ".png");
         Path var5 = Files.exists(var3) ? var3 : (Files.exists(var4) ? var4 : null);
         if (var5 != null) {
            try {
               // 10/26 统一预览与游玩：预览贴图源优先 .orig 原图（避免叠加旧烘焙，与游玩同源 orig）
               Path var5o = Files.exists(Paths.get(var5.toString() + ".orig"))
                  ? Paths.get(var5.toString() + ".orig") : var5;
               return new TextureRegion(new Texture(new Pixmap(var5o.toString())));
            } catch (Exception var8) {
            }
         }

         try {
            AtlasRegion var6 = Core.atlas.find(var2);
            if (var6 != null && var6.found()) {
               return var6;
            }
         } catch (Exception var7) {
         }

         Pixmap var9 = PaintUI.vanillaPixmap(var2);
         return var9 != null ? new TextureRegion(new Texture(var9)) : null;
      }
   }

   private static Label addFireCross(WidgetGroup var0, float var1, float var2) {
      Label var3 = new Label("×", Styles.defaultLabel);
      var3.setColor(Color.yellow);
      var3.setFontScale(1.6F);
      var3.setPosition(var1 - 10.0F, var2 - 14.0F);
      var0.addChild(var3);
      return var3;
   }

   private static Label addMarker(WidgetGroup var0, Color var1, String var2) {
      Label var3 = new Label(var2, Styles.defaultLabel);
      var3.setColor(var1);
      var3.setFontScale(1.6F);
      var3.setPosition(0.0F, 0.0F);
      var0.addChild(var3);
      return var3;
   }

   private static Texture placeholderTex() {
      Pixmap var0 = new Pixmap(24, 24);
      var0.fill(Color.orange);
      return new Texture(var0);
   }

   private static Texture emptyTex() {
      Pixmap var0 = new Pixmap(24, 24);
      var0.fill(Color.valueOf("404040"));
      return new Texture(var0);
   }

   private static Texture loadPrevTex(Path var0, String var1) {
      if (var1 != null && !var1.isEmpty()) {
         Path var2 = var0.resolve("sprites").resolve(var1 + ".png");
         Path var3 = var0.resolve("sprites").resolve("units").resolve(var1 + ".png");
         Path var4 = Files.exists(var2) ? var2 : (Files.exists(var3) ? var3 : null);
         if (var4 != null) {
            try {
               return new Texture(new Pixmap(var4.toString()));
            } catch (Exception var6) {
            }
         }

         Pixmap var5 = PaintUI.vanillaPixmap(var1);
         return var5 != null ? new Texture(var5) : null;
      } else {
         return null;
      }
   }

   private static void refreshPrev(Image var0, String var1, Path var2) {
      Texture var3 = loadPrevTex(var2, var1);
      if (var3 != null) {
         var0.setDrawable(new TextureRegion(var3));
      } else {
         var0.setDrawable(new TextureRegion(emptyTex()));
      }
   }

   private static void refreshTopPrev(Image var0, String var1, Path var2) {
      Texture var3 = loadPrevTex(var2, var1);
      if (var3 != null) {
         var0.setDrawable(new TextureRegion(var3));
      } else {
         var0.setDrawable(new TextureRegion(emptyTex()));
      }
   }

   private static void refreshEffect(Image var0, String var1) {
      if (var1 != null && !var1.isEmpty()) {
         Pixmap var2 = PaintUI.vanillaPixmap(var1);
         if (var2 != null) {
            var0.setDrawable(new TextureRegion(new Texture(var2)));
         } else {
            var0.setDrawable(new TextureRegion(emptyTex()));
         }
      } else {
         var0.setDrawable(new TextureRegion(emptyTex()));
      }
   }

   /** 生成"描边纹理"：把源图向外扩 r 像素，只保留新增的那一圈（与引擎 outlineRegion 同思路）。 */
   static Pixmap makeOutlinePixmap(Pixmap src, int r) {
      int w = src.getWidth(), h = src.getHeight();
      Pixmap out = new Pixmap(w, h);
      int gray = Color.rgba8888(0.5F, 0.5F, 0.5F, 1.0F);   // 描边：灰色（原黑色偏脏）
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int a = src.getRaw(x, y) & 0xff;
            if (a > 8) continue;                     // 原图不透明处留给原图
            boolean near = false;
            for (int dy = -r; dy <= r && !near; dy++) {
               for (int dx = -r; dx <= r; dx++) {
                  int nx = x + dx, ny = y + dy;
                  if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                  if ((src.getRaw(nx, ny) & 0xff) > 8) { near = true; break; }
               }
            }
            if (near) out.setRaw(x, y, gray);
         }
      }
      return out;
   }

   /** 预览是否绘制描边（与引擎 drawWeaponOutlines 对应）。 */
   static boolean showOutline = true;

   // ==================== 预览倍率：唯一入口（只在这里改） ====================
   // 打开编辑器时算一次并缓存；camerascale 变化时才重算（正常编辑期间不会变，游戏是暂停的）。
   private static float pvCacheZoom = -1.0F;
   private static float pvCachePos = 4.0F;
   private static float pvCacheTex = 1.0F;
   private static float pvCacheGain = 0.25F;

   /** 重算三个倍率（只在 gizmo 打开/镜头缩放变化时执行）。 */
   static void pvRefresh() {
      float z, k;
      try {
         z = mindustry.Vars.renderer.camerascale;
      } catch (Throwable t) {
         z = 4.0F;
      }
      if (z <= 0.01F) z = 4.0F;
      if (Math.abs(z - pvCacheZoom) < 0.0005F) return;   // 未变化 -> 直接复用
      try {
         k = arc.graphics.g2d.Draw.scl * arc.graphics.g2d.Draw.xscl;
      } catch (Throwable t) {
         k = 0.25F;
      }
      if (k <= 0.0001F) k = 0.25F;
      pvCacheZoom = z;
      pvCachePos = z;          // 世界单位 -> 画布像素（位置）
      pvCacheTex = z * k;      // png texel -> 画布像素（贴图）
      pvCacheGain = 1.0F / z;  // 画布像素 -> 世界单位（拖动增益）
   }

   /** 游戏当前镜头缩放（缓存值）。 */
   static float pvZoom() { pvRefresh(); return pvCacheZoom; }
   /** 世界单位 -> 画布像素（位置偏移）。 */
   static float pvPos() { pvRefresh(); return pvCachePos; }
   /** png 像素 -> 画布像素（贴图尺寸）。 */
   static float pvTex() { pvRefresh(); return pvCacheTex; }
   /** 画布像素 -> 世界单位（拖动/箭头增益）。 */
   static float pvGain() { pvRefresh(); return pvCacheGain; }

   private static FieldSpec selectedField(AmmoEditorUI.PvState p) {
      if (p == null || p.row == null || p.row.fieldEditor == null || p.row.fieldEditor.table.getScene() == null) return null;
      int i = p.row.fieldEditor.selectedIndex;
      if (i < 0 || p.row.fieldSpecs == null || i >= p.row.fieldSpecs.size) return null;
      return p.row.fieldSpecs.get(i);
   }

   /** 武器贴图/开火点被选中时，清掉所有场选中，保证只有一套选中状态。 */
   private static void clearFieldSelections(List<AmmoEditorUI.Row> rows) {
      if (rows == null) return;
      for (AmmoEditorUI.Row row : rows) {
         if (row != null && row.fieldEditor != null && row.fieldEditor.selectedIndex >= 0) {
            row.fieldEditor.selectedIndex = -1;
            row.fieldEditor.reload();
         }
      }
   }

   private static ClickListener arrowDrag(final String var0, final AmmoEditorUI.PvState var1) {
      return new ClickListener() {
         float lx = 0.0F;
         float ly = 0.0F;
         float accX = 0.0F;
         float accY = 0.0F;

         @Override
         public boolean touchDown(InputEvent var1x, float var2, float var3, int var4, KeyCode var5) {
            if (var5 != KeyCode.mouseLeft) {
               return false;
            } else {
               this.lx = var1x.stageX;
               this.ly = var1x.stageY;
               this.accX = 0.0F;
               this.accY = 0.0F;
               return true;
            }
         }

         @Override
         public void touchDragged(InputEvent var1x, float var2, float var3, int var4) {
            float var5 = var1x.stageX - this.lx;
            float var6 = var1x.stageY - this.ly;
            // 每帧更新 lx/ly → 只累加"帧间增量"（原总位移每帧重复累加会翻倍）
            this.lx = var1x.stageX;
            this.ly = var1x.stageY;
            // run10 直读：◀▶ 水平拖→X(wx)、▲▼ 垂直拖→Y(wy)（stageY 向下为正取负=上移）
            // 屏幕位移(dx, dy 向下) -> 世界位移(dx, -dy) -> 引擎本地增量 = 逆 trns(A)
            FieldSpec sf = selectedField(var1);
            if (sf != null) {
               float k = 1f / Math.max(0.001F, var1.scale);
               sf.offsetX += var5 * k;
               sf.offsetY -= var6 * k;
               var1.row.fieldEditor.changed();
               AmmoEditorUI.syncPreview(var1);
               return;
            }
            boolean var9 = "up".equals(var0) || "down".equals(var0);
            float[] var30 = AmmoEditorUI.screenToLocal(var1.facing, var9 ? 0.0F : var5, var9 ? var6 : 0.0F);
            // 降速：乘增益后先累计，够 1 个单位才下发改动（否则每帧的小位移会被 moveTarget 的取整吃掉）
            this.accX = this.accX + var30[0] * pvGain() / Math.max(0.001F, var1.scale);
            this.accY = this.accY + var30[1] * pvGain() / Math.max(0.001F, var1.scale);
            int var40 = (int)this.accX;
            int var41 = (int)this.accY;
            this.accX = this.accX - (float)var40;
            this.accY = this.accY - (float)var41;
            if (var40 != 0 || var41 != 0) {
               AmmoEditorUI.moveTarget(var1, (float)var40, (float)var41);
            }
         }

         @Override
         public void clicked(InputEvent var1x, float var2, float var3) {
            float var6x = 0.0F;
            float var7x = 0.0F;
            if ("up".equals(var0)) var7x = 1.0F;
            else if ("down".equals(var0)) var7x = -1.0F;
            else if ("left".equals(var0)) var6x = -1.0F;
            else if ("right".equals(var0)) var6x = 1.0F;
            FieldSpec sf = selectedField(var1);
            if (sf != null) {
               sf.offsetX += var6x * 4f;
               sf.offsetY += var7x * 4f;
               var1.row.fieldEditor.changed();
               AmmoEditorUI.syncPreview(var1);
               return;
            }
            float[] var8x = AmmoEditorUI.screenToLocal(var1.facing, var6x, var7x);
            AmmoEditorUI.moveTarget(var1, var8x[0], var8x[1]);
         }
      };
   }

   static void moveTarget(AmmoEditorUI.PvState var0, float var1, float var2) {
      if (var0 != null && var0.row != null) {
         AmmoEditorUI.Row var3 = var0.row;
         switch (var0.target) {
            case 1:
               float var7 = parseF(var3.shootX) + var1;
               float var9 = parseF(var3.shootY) + var2;
               var3.shootX = String.valueOf(Math.round(var7));
               var3.shootY = String.valueOf(Math.round(var9));
               break;
            case 2:
               float var6 = parseF(var3.wx) + var1;
               float var8 = parseF(var3.wy) + var2;
               var3.wx.setText(String.valueOf(Math.round(var6)));
               var3.wy.setText(String.valueOf(Math.round(var8)));
               break;
            default:
               float var4 = parseF(var3.wx) + var1;
               float var5 = parseF(var3.wy) + var2;
               var3.wx.setText(String.valueOf(Math.round(var4)));
               var3.wy.setText(String.valueOf(Math.round(var5)));
         }

         syncPreview(var0);
      }
   }

   static String targetName(int var0) {
      switch (var0) {
         case 1:
            return "开火点";
         case 2:
            return "引擎";
         default:
            return "武器位置";
      }
   }

   /** 10/27 完全一致：缓存 .orig 与 png（烘焙图）尺寸（打开编辑器/首次 syncPreview 时读一次，之后纯数学判断）。 */
   public static void ensureTexDims(AmmoEditorUI.PvState var0) {
      if (var0.texPath == null || var0.origW > 0) return;
      try {
         Path png = var0.texPath;
         Path orig = Paths.get(png.toString() + ".orig");
         if (Files.exists(orig)) {
            Pixmap po = new Pixmap(orig.toString());
            var0.origW = po.getWidth(); var0.origH = po.getHeight(); po.dispose();
         }
         if (Files.exists(png)) {
            Pixmap pp = new Pixmap(png.toString());
            var0.bakedW = pp.getWidth(); var0.bakedH = pp.getHeight(); pp.dispose();
         }
      } catch (Throwable t) { }
   }

   /** 10/27 已烘焙判定：png（烘焙图）尺寸 == .orig × 当前参数(scaleX/Y, rotation+90) 的旋转包围盒预期 →
    *  参数匹配=已烘焙，预览显示烘焙图=游玩同图（像素级一致）；不匹配=未烘焙（参数刚改，预览走 .orig 实时模拟）。 */
   public static boolean isBaked(AmmoEditorUI.PvState var0) {
      if (var0.origW <= 0 || var0.bakedW <= 0) return false;
      double c = Math.toRadians(var0.rotation);
      int expW = Math.max(1, Math.round((float)(var0.origW * var0.scaleX * Math.abs(Math.cos(c))
         + var0.origH * var0.scaleY * Math.abs(Math.sin(c)))));
      int expH = Math.max(1, Math.round((float)(var0.origW * var0.scaleX * Math.abs(Math.sin(c))
         + var0.origH * var0.scaleY * Math.abs(Math.cos(c)))));
      return var0.bakedW == expW && var0.bakedH == expH;
   }

   /** 10/27 烘焙图 region（png，=游玩 Draw.rect 使用的同一张图）；懒加载缓存。 */
   public static TextureRegion bakedRegion(AmmoEditorUI.PvState var0) {
      if (var0.bakedReg != null) return var0.bakedReg;
      try {
         if (var0.texPath != null && Files.exists(var0.texPath)) {
            var0.bakedReg = new TextureRegion(new Texture(new Pixmap(var0.texPath.toString())));
            return var0.bakedReg;
         }
      } catch (Throwable t) { }
      return null;
   }

   /** 把屏幕位移投影到"贴图自身的 XY 轴"上（stage 坐标 y 向上、theta 为 arc 正角=逆时针）。返回 {dLocalX, dLocalY}。 */
   static float[] scaleProject(float var0, float var1, float var2) {
      double var3 = Math.toRadians(var0);
      float var4 = (float)Math.cos(var3);
      float var5 = (float)Math.sin(var3);
      return new float[]{var1 * var4 + var2 * var5, -var1 * var5 + var2 * var4};
   }

   /** 引擎本地坐标 -> 画布坐标（画布 y 向下）。与 Mindustry Weapon.draw 同一公式。 */
   static float[] previewCenter(float var0, float var1, float var2, float var3, float var4) {
      // 朝上视角（美术坐标）：x 向右、y 向上
      return new float[]{var3 + var1 * pvPos(), var4 + var2 * pvPos()};
   }

   /** 屏幕位移（dx 右+、dy 下+） -> 引擎本地增量（逆 trns）。 */
   static float[] screenToLocal(float var0, float var1, float var2) {
      return new float[]{var1, var2};
   }

   /** 贴图在画布上的旋转角（画面顺时针为正）。syncPreview 与缩放投影共用，避免两处漂移。 */
   static float spriteAngle(AmmoEditorUI.PvState var0) {
      ensureTexDims(var0);
      // 游戏渲染角：A = rotation-90（世界逆时针）-> 画布顺时针 = 90-rotation；已烘焙 png 已含 spriteRotation
      return isBaked(var0) ? 0.0F : var0.rotation;
   }

   /**
    * 11/29（用户指令）：武器贴图编辑这块界面的「收敛/释放」。
    * 收敛 = 预览画布所在单元格的宽高一起按比例收掉（把纵向空间让给下方武器列表），
    *   画布整组（机身/多武器贴图/箭头/开火点/描边）同时按「视图% × 收敛比例」等比缩放，内容不被裁切；
    * 释放 = 还原到原始占位。只动界面占位与绘制缩放，不写 json、不改贴图与任何武器参数。
    */
   static void applyPreviewArea(Table var0, Table var1, AmmoEditorUI.PvState var2) {
      float var3 = var2.areaPct / 100.0F;
      if (var2.canvas != null) {
         var2.canvas.setScale(var2.viewPct / 100.0F * var3);
      }

      // 收缩框：宽高按比例收放，画布在框内重新居中（画布内部坐标不变，只是整组缩放）
      if (var2.frame != null) {
         var2.frame.setSize(var2.cw, var2.ch * var3);
         if (var2.canvas != null) {
            var2.canvas.setPosition(0.0F, (var2.ch * var3 - var2.ch) / 2.0F);
         }

         if (var1 != null) {
            Cell var5 = var1.getCell(var2.frame);
            if (var5 != null) {
               var5.width(var2.cw);
               var5.height(var2.ch * var3);
            }

            var1.invalidateHierarchy();
         }
      }

      if (var0 != null && var1 != null) {
         Cell var4 = var0.getCell(var1);
         if (var4 != null) {
            var4.width(UIUtil.fitW(660.0F) * var3);
            var4.height(UIUtil.fitH(515.0F) * var3);
         }

         var0.invalidateHierarchy();
      }
   }

   static void syncPreview(AmmoEditorUI.PvState var0) {
      if (var0 != null && var0.row != null) {
         AmmoEditorUI.Row var1 = var0.row;
         float var2 = var0.scale;
         float var3 = var0.cx;
         float var4 = var0.cy;
         float var5 = parseF(var1.wx);
         float var6 = parseF(var1.wy);
         boolean var7 = var0.texPath != null && Files.exists(Paths.get(var0.texPath.toString() + ".orig"));
         // 10/26 修复：预览始终显示当前缩放参数（原：已烘焙(.orig)时强制1，导致"放缩不实时/看似重置"）
         float var8 = var0.scaleX;
         float var9 = var0.scaleY;
         // 游戏视角（与 Mindustry Weapon.draw 同参）：A = facing-90；世界偏移 = trns(A, x, y)（世界 y 向上）
         // 画布 y 向下 -> 屏幕位置 = (cx + dx, cy - dy)。镜像侧由引擎生成配对武器：x' = -x。
         float var31 = var5 * pvPos();
         float var32 = var6 * pvPos();
         float var33 = -var5 * pvPos();
         float var34 = var6 * pvPos();
         // 10/27 完全一致：已烘焙（png 尺寸==.orig×当前参数预期）→ 预览直接显示游玩同一张烘焙图（scale=1、
         // 渲染角=facing-90，与引擎 Draw.rect 完全同参）→ 像素级 0 差异；未烘焙（参数已改）→ .orig 实时模拟（近似）。
         ensureTexDims(var0);
         boolean varBaked = isBaked(var0);
         TextureRegion varWReg = varBaked ? bakedRegion(var0) : var0.wt;
         if (var0.wImg != null) {
            if (varWReg != null) {
               var0.wImg.setSize((float)varWReg.width, (float)varWReg.height);
               var0.wImg.setDrawable(new TextureRegionDrawable(varWReg));
            }
            var0.wImg.setPosition(var3 + var31 * var2 - var0.wImg.getWidth() / 2.0F, var4 + var32 * var2 - var0.wImg.getHeight() / 2.0F);
            // 10/26 run10 修复：setOrigin(1)=top=绕顶边旋转/缩放 → 武器预览"自动平移+旋转错位"；
            // 改绕贴图中心（与游玩 Draw.rect 绕中心一致）；旋转后仍以中心为基准定位
            var0.wImg.setOrigin(var0.wImg.getWidth() / 2.0F, var0.wImg.getHeight() / 2.0F);
            if (var0.wOutline != null) {
               var0.wOutline.setSize(var0.wImg.getWidth(), var0.wImg.getHeight());
               var0.wOutline.setOrigin(var0.wImg.getWidth() / 2.0F, var0.wImg.getHeight() / 2.0F);
               var0.wOutline.setPosition(var0.wImg.x, var0.wImg.y);
               var0.wOutline.scaleX = var0.wImg.scaleX;
               var0.wOutline.scaleY = var0.wImg.scaleY;
               var0.wOutline.setRotation(var0.wImg.getRotation());
            }
            if (varBaked && varWReg != null) {
               var0.wImg.scaleX = pvTex() * var2;
               var0.wImg.scaleY = pvTex() * var2;
               var0.wImg.setRotation(spriteAngle(var0));
            } else {
               var0.wImg.scaleX = var8 * var2;
               var0.wImg.scaleY = var9 * var2;
               // 未烘焙：当前参数实时模拟；与烘焙(顺时针 r)+引擎转 A 同式 -> 画布角 = r + 90 - facing
               var0.wImg.setRotation(spriteAngle(var0));
            }
         }

         // 11/29：多武器同显 —— 其它武器贴图按各自行的 X/Y、缩放、旋转、镜像摆位（与选中门同一套坐标公式，
         //   保证"同一把单位的多门武器"彼此对齐；不是各自算出不同基准）。
         if (var0.otherImgs != null) {
            for (int varOi = 0; varOi < var0.otherImgs.size(); varOi++) {
               AmmoEditorUI.Row varOr = var0.otherRows.get(varOi);
               Image varOImg = var0.otherImgs.get(varOi);
               if (varOr == null || varOImg == null) {
                  continue;
               }
               float varOwx = parseF(varOr.wx) * pvPos();
               float varOwy = parseF(varOr.wy) * pvPos();
               // 11/29（用户：多武器要实时）——其余门的缩放/旋转直接读各自输入框当前文本，
               //   否则改别的门的「缩放X/Y、旋转°」不会动（原来只在"应用变换/保存"时才把值写进 spriteSX/SY/rot）。
               float varOsx = varOr.sxField != null ? parseF(varOr.sxField.getText(), varOr.spriteSX) : varOr.spriteSX;
               float varOsy = varOr.syField != null ? parseF(varOr.syField.getText(), varOr.spriteSY) : varOr.spriteSY;
               float varOrot = varOr.rotField != null ? clampRot(parseF(varOr.rotField.getText(), varOr.spriteRot)) : varOr.spriteRot;
               varOImg.setPosition(var3 + varOwx * var2 - varOImg.getWidth() / 2.0F, var4 + varOwy * var2 - varOImg.getHeight() / 2.0F);
               varOImg.setOrigin(varOImg.getWidth() / 2.0F, varOImg.getHeight() / 2.0F);
               varOImg.scaleX = varOsx * var2;
               varOImg.scaleY = varOsy * var2;
               varOImg.setRotation(varOrot);
               Image varOMir = var0.otherMirrors != null ? var0.otherMirrors.get(varOi) : null;
               if (varOMir != null) {
                  varOMir.setSize(varOImg.getWidth(), varOImg.getHeight());
                  varOMir.setPosition(var3 - varOwx * var2 - varOMir.getWidth() / 2.0F, var4 + varOwy * var2 - varOMir.getHeight() / 2.0F);
                  varOMir.setOrigin(varOMir.getWidth() / 2.0F, varOMir.getHeight() / 2.0F);
                  varOMir.scaleX = -varOsx * var2;
                  varOMir.scaleY = varOsy * var2;
                  varOMir.setRotation(varOrot);
               }
            }
         }

         if (var0.mImg != null) {
            if (varWReg != null) {
               var0.mImg.setSize((float)varWReg.width, (float)varWReg.height);
               var0.mImg.setDrawable(new TextureRegionDrawable(varWReg));
            }
            var0.mImg.setPosition(var3 + var33 * var2 - var0.mImg.getWidth() / 2.0F, var4 + var34 * var2 - var0.mImg.getHeight() / 2.0F);
            // 10/26 run10 修复：镜像武器同样绕贴图中心旋转/缩放（原 setOrigin(1)=top 导致镜像侧平移+旋转错位）
            var0.mImg.setOrigin(var0.mImg.getWidth() / 2.0F, var0.mImg.getHeight() / 2.0F);
            if (varBaked && varWReg != null) {
               var0.mImg.scaleX = -1.0F * var2;
               var0.mImg.scaleY = 1.0F * var2;
               var0.mImg.setRotation(spriteAngle(var0));
            } else {
               var0.mImg.scaleX = -var8 * var2;
               var0.mImg.scaleY = var9 * var2;
               var0.mImg.setRotation(spriteAngle(var0));
            }
         }

         if (var0.wImg != null) {
            float var10 = var0.cx * 2.0F;
            float var11 = var0.cy * 2.0F;
            float var12 = ringHandlePos(var0.cx, var10, 32.0F);
            float var13 = ringHandlePos(var0.cy, var11, 32.0F);
            float var14 = 78.0F;
            float[][] var15 = new float[][]{{var12, var13 + var14}, {var12, var13 - var14}, {var12 - var14, var13}, {var12 + var14, var13}};

            for (int var16 = 0; var16 < 4 && var0.arrowBtns != null; var16++) {
               var0.arrowBtns[var16].setPosition(var15[var16][0] - 32.0F, var15[var16][1] - 32.0F);
            }

            if (var0.rotBtns != null && var0.rotBtns[0] != null) {
               float var26 = ringHandlePos(var12 - 80.0F, var10, 80.0F);
               float var17 = ringHandlePos(var13 - 80.0F, var11, 80.0F);
               var0.rotBtns[0].setPosition(var26, var17);
               var0.rotBtns[0].visible = var0.rotateMode;
            }

            if (var0.scaleBtns != null) {
               float var27 = var14 + 72.0F;
               float[][] var28 = new float[][]{{var12, var13 + var27}, {var12 + var27, var13}};

               for (int var18 = 0; var18 < 2; var18++) {
                  float var19 = ringHandlePos(var28[var18][0], var10, 12.0F);
                  float var20 = ringHandlePos(var28[var18][1], var11, 12.0F);
                  var0.scaleBtns[var18].setPosition(var19 - 12.0F, var20 - 12.0F);
               }
            }
         }

         float var21 = parseF(var1.shootX);
         float var22 = parseF(var1.shootY);
         // run10 直读：开火点 = 挂点(wx,wy) + (shootX,shootY)（预览画布右+、上+）
         float var35 = var31 + var21 * pvPos();
         float var36 = var32 + var22 * pvPos();
         if (var0.fireCross != null) {
            var0.fireCross.setPosition(var3 + var35 * var2 - 10.0F, var4 + var36 * var2 - 14.0F);
         }

         if (var0.fireCrossM != null) {
            // 镜像侧：x'=-x、shootX'=-shootX（引擎配对武器）
            float var37 = var33 - var21 * pvPos();
            float var38 = var34 + var22 * pvPos();
            var0.fireCrossM.setPosition(var3 + var37 * var2 - 10.0F, var4 + var38 * var2 - 14.0F);
         }

         if (var0.engineCross != null) {
            var0.engineCross.setPosition(var3 + var31 * var2 - 10.0F, var4 + var32 * var2 - 14.0F);
         }

         if (var0.status != null) {
            String var23 = targetName(var0.target);
            String var24 = var1.name == null ? "" : var1.name.getText().trim();
            String var25 = "";
            if (var0.row != null && (var0.row.spriteSX != 1.0F || var0.row.spriteSY != 1.0F || var0.row.spriteRot != 0.0F)) {
               var25 = "  缩放:" + fmt1(var0.row.spriteSX) + "x" + fmt1(var0.row.spriteSY) + " 旋转:" + Math.round(var0.row.spriteRot) + "°";
            }

            var0.status
               .setText(
                  "选中:"
                     + var24
                     + "  目标:"
                     + var23
                     + "  朝向:面右"
                     + "\n  X:"
                     + Math.round(var5)
                     + " Y:"
                     + Math.round(var6)
                     + "（引擎本地坐标px=1世界像素；预览按朝向渲染=游玩；面右=进图默认：面右时 X→下、Y→右）"
                     + (var0.target == 1 ? "  开火点:" + Math.round(var21) + "," + Math.round(var22) : "")
                     + var25
               );
         }

         if (var0.row != null) {
            if (var0.scaleX != 1.0F || var0.scaleY != 1.0F || var0.rotation != 0.0F) {
               var0.row.spriteSX = var0.scaleX;
               var0.row.spriteSY = var0.scaleY;
               var0.row.spriteRot = var0.rotation;
            }

            if (var0.row.sxField != null) {
               var0.row.sxField.setText(fmt1(var0.row.spriteSX));
            }

            if (var0.row.syField != null) {
               var0.row.syField.setText(fmt1(var0.row.spriteSY));
            }

            if (var0.row.rotField != null) {
               var0.row.rotField.setText(fmt1(var0.row.spriteRot));
            }
         }
      }
   }

   public static float mirrorRotation(float var0) {
      return -var0;
   }

   /** 10/27 F3：朝向显示名（0=面右=进图默认，90=朝上，180=朝左，270=朝下）。 */
   public static String facingName(float var0) {
      if (var0 == 90.0F) {
         return "朝上";
      } else if (var0 == 180.0F) {
         return "朝左";
      } else if (var0 == 270.0F) {
         return "朝下";
      } else {
         return "面右";
      }
   }

   static float parseF(String var0, float var1) {
      if (var0 == null) {
         return var1;
      } else {
         try {
            return Float.parseFloat(var0.trim());
         } catch (Exception var3) {
            return var1;
         }
      }
   }

   static String fmt1(float var0) {
      float var1 = (float)Math.round(var0 * 10.0F) / 10.0F;
      return var1 == (float)((int)var1) ? String.valueOf((int)var1) : String.valueOf(var1);
   }

   static float clampRot(float var0) {
      return Math.max(-360.0F, Math.min(360.0F, var0));
   }

   public static float ringHandlePos(float var0, float var1, float var2) {
      return Math.max(var2, Math.min(var1 - var2, var0));
   }

   private static TextButtonStyle ringStyle() {
      Pixmap var0 = new Pixmap(32, 32);

      for (int var1 = 0; var1 < 32; var1++) {
         for (int var2 = 0; var2 < 32; var2++) {
            float var3 = (float)Math.sqrt((double)(((float)var2 - 15.5F) * ((float)var2 - 15.5F) + ((float)var1 - 15.5F) * ((float)var1 - 15.5F)));
            if (var3 >= 10.0F && var3 <= 14.0F) {
               var0.setRaw(var2, var1, Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F));
            } else {
               var0.setRaw(var2, var1, 0);
            }
         }
      }

      TextureRegionDrawable var4 = new TextureRegionDrawable(new TextureRegion(new Texture(var0)));
      TextButtonStyle var5 = new TextButtonStyle(Styles.flatt);
      var5.up = var4;
      var5.down = var4;
      var5.over = var4;
      var5.checked = null;
      var5.fontColor = Color.yellow;
      return var5;
   }

   private static TextButtonStyle rectStyle() {
      Pixmap var0 = new Pixmap(24, 24);

      for (int var1 = 0; var1 < 24; var1++) {
         for (int var2 = 0; var2 < 24; var2++) {
            boolean var3 = var2 <= 1 || var2 >= 22 || var1 <= 1 || var1 >= 22;
            var0.setRaw(var2, var1, var3 ? Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F) : 0);
         }
      }

      TextureRegionDrawable var4 = new TextureRegionDrawable(new TextureRegion(new Texture(var0)));
      TextButtonStyle var5 = new TextButtonStyle(Styles.flatt);
      var5.up = var4;
      var5.down = var4;
      var5.over = var4;
      var5.checked = null;
      var5.fontColor = Color.yellow;
      return var5;
   }

   static InputListener scaleDrag(final AmmoEditorUI.PvState var0, final int var1) {
      return new InputListener() {
         float lx = 0.0F;
         float ly = 0.0F;
         boolean drag = false;

         @Override
         public boolean touchDown(InputEvent var1x, float var2, float var3, int var4, KeyCode var5) {
            if (var5 != KeyCode.mouseLeft) {
               return false;
            } else {
               this.drag = true;
               this.lx = var1x.stageX;
               this.ly = var1x.stageY;
               return true;
            }
         }

         @Override
         public void touchDragged(InputEvent var1x, float var2, float var3, int var4) {
            if (this.drag && var0.wImg != null) {
               float var5 = (var1x.stageX - this.lx) * 0.02F;
               float var6 = (var1x.stageY - this.ly) * 0.02F;
               this.lx = var1x.stageX;
               this.ly = var1x.stageY;
               // 用户要求：缩放沿"贴图自己的 XY 轴"，与旋转无关（轴跟着贴图转）。
               // 屏幕位移先投影到贴图局部轴：arc Scene.screenToStageCoordinates 只做 viewport.unproject，
               // 故 stageY 向上为正（y-up，与 ContentPreviewUI 图层手柄同口径）→ 向上拖 = 局部 +Y = 放大。
               float[] var20 = AmmoEditorUI.scaleProject(AmmoEditorUI.spriteAngle(var0), var5, var6);
               if (var1 == 0) {
                  var0.scaleY = Math.max(0.25F, Math.min(8.0F, var0.scaleY + var20[1]));
               } else {
                  var0.scaleX = Math.max(0.25F, Math.min(8.0F, var0.scaleX + var20[0]));
               }

               AmmoEditorUI.syncPreview(var0);
            }
         }

         @Override
         public void touchUp(InputEvent var1x, float var2, float var3, int var4, KeyCode var5) {
            this.drag = false;
         }
      };
   }

   static InputListener ringDrag(final AmmoEditorUI.PvState var0, int var1) {
      return new InputListener() {
         float baseRot = 0.0F;
         float baseAng = 0.0F;
         boolean drag = false;

         @Override
         public boolean touchDown(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
            if (var5 != KeyCode.mouseLeft) {
               return false;
            } else {
               FieldSpec sf = selectedField(var0);
               if (sf != null) {
                  this.drag = true;
                  this.baseRot = sf.rotation;
                  Vec2 var6 = var1.listenerActor.parent.stageToLocalCoordinates(new Vec2(var1.stageX, var1.stageY));
                  this.baseAng = AmmoEditorUI.angleDeg(var6.x, var6.y, var0.cx + sf.offsetX, var0.cy + sf.offsetY);
                  return true;
               }
               this.drag = true;
               this.baseRot = var0.rotation;
               Vec2 var6 = var1.listenerActor.parent.stageToLocalCoordinates(new Vec2(var1.stageX, var1.stageY));
               this.baseAng = AmmoEditorUI.angleDeg(var6.x, var6.y, var0);
               return true;
            }
         }

         @Override
         public void touchDragged(InputEvent var1, float var2, float var3, int var4) {
            FieldSpec sf = selectedField(var0);
            if (this.drag && sf != null) {
               Vec2 var5 = var1.listenerActor.parent.stageToLocalCoordinates(new Vec2(var1.stageX, var1.stageY));
               float var6 = AmmoEditorUI.angleDeg(var5.x, var5.y, var0.cx + sf.offsetX, var0.cy + sf.offsetY);
               sf.rotation = AmmoEditorUI.clampRot(this.baseRot - (var6 - this.baseAng));
               var0.row.fieldEditor.changed();
               AmmoEditorUI.syncPreview(var0);
               return;
            }
            if (this.drag && var0.wImg != null) {
               Vec2 var5 = var1.listenerActor.parent.stageToLocalCoordinates(new Vec2(var1.stageX, var1.stageY));
               float var6 = AmmoEditorUI.angleDeg(var5.x, var5.y, var0);
               // 10/26 拖环正向：增量取反——angleDeg 带负号（y-down 顺时针角减），
               // 拖环顺时针→rotation 增→贴图顺时针（原：拖环顺时针=贴图逆时针=反）
               var0.rotation = AmmoEditorUI.clampRot(this.baseRot - (var6 - this.baseAng));
               AmmoEditorUI.syncPreview(var0);
            }
         }

         @Override
         public void touchUp(InputEvent var1, float var2, float var3, int var4, KeyCode var5) {
            this.drag = false;
            if (selectedField(var0) != null) {
               AmmoEditorUI.syncPreview(var0);
               return;
            }
            if (var0.rotFld != null) {
               // 10/27 一致性：旋转显示/保存保留 1 位小数（fmt1），不再 round 整数——游玩 float 角度同样亚度精确
               var0.rotFld.setText(fmt1(var0.rotation));
            }
         }
      };
   }

   private static float angleDeg(float var0, float var1, AmmoEditorUI.PvState var2) {
      return angleDeg(var0, var1, var2.cx, var2.cy);
   }

   private static float angleDeg(float var0, float var1, float cx, float cy) {
      return -(float)Math.toDegrees(Math.atan2((double)(var1 - cy), (double)(var0 - cx)));
   }

   public static int[] transformSrc(float var0, float var1, float var2, float var3, float var4, float var5, float var6, float var7, float var8) {
      float var9 = var0 - var2;
      float var10 = var1 - var3;
      double var13 = Math.toRadians((double)(-var8));
      float var15 = (float)Math.cos(var13);
      float var16 = (float)Math.sin(var13);
      // 10/26 顺序修复：先反旋转、再反缩放——输出=scale(rotate(src))，旋转独立于缩放（不再受非等比缩放拉伸）
      float var17 = var9 * var15 - var10 * var16;
      float var18 = var9 * var16 + var10 * var15;
      float var19 = var17 / var6;
      float var20 = var18 / var7;
      return new int[]{Math.round(var19 + var4), Math.round(var20 + var5)};
   }

   public static String[] weaponSpriteCandidates(String var0) {
      if (var0 == null) {
         return new String[0];
      } else {
         String var1 = var0.trim();
         if (var1.isEmpty()) {
            return new String[0];
         } else if (var1.endsWith("-outline")) {
            String var2 = var1.substring(0, var1.length() - "-outline".length());
            return new String[]{var1 + ".png", "units/" + var1 + ".png", var2 + ".png", "units/" + var2 + ".png"};
         } else {
            return new String[]{var1 + ".png", "units/" + var1 + ".png"};
         }
      }
   }

   static Path weaponSpriteFile(AmmoEditorUI.Row var0, Path var1) {
      String var2 = var0 != null && var0.name != null ? var0.name.getText().trim() : "";
      return weaponSpriteFileFor(var2, var1);
   }

   public static Path weaponSpriteFileFor(String var0, Path var1) {
      if (var0 != null && !var0.isEmpty()) {
         for (String var5 : weaponSpriteCandidates(var0)) {
            Path var6 = var1.resolve("sprites").resolve(var5);
            if (Files.exists(var6)) {
               return var6;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public static Pixmap modJarPixmap(String var0) {
      try {
         for (LoadedMod var2 : Vars.mods.list()) {
            try {
               if (var2 != null && var0 != null) {
                  Fi var3 = var2.file;
                  if (var3 != null && var3.exists() && var3.toString().endsWith(".jar")) {
                     Pixmap var8;
                     try (ZipFile var25 = new ZipFile(var3.file())) {
                        ZipEntry var5 = var25.getEntry("sprites/" + var0 + ".png");
                        if (var5 == null || var5.getSize() <= 0L) {
                           continue;
                        }

                        byte[] var6;
                        try (InputStream var7 = var25.getInputStream(var5)) {
                           var6 = var7.readAllBytes();
                        }

                        File var26 = File.createTempFile("spt_wtex", ".png");

                        try {
                           Files.write(var26.toPath(), var6);
                           var8 = new Pixmap(var26.getAbsolutePath());
                        } finally {
                           var26.delete();
                        }
                     }

                     return var8;
                  } else if (var2.root != null) {
                     Fi var4 = var2.root.child("sprites/" + var0 + ".png");
                     if (var4.exists() && var4.length() > 0L) {
                        return new Pixmap(var4);
                     }
                  }
               }
            } catch (Throwable var23) {
            }
         }
      } catch (Throwable var24) {
      }

      return null;
   }

   public static Pixmap atlasRegionPixmap(String var0) {
      try {
         AtlasRegion var1 = Core.atlas.find(var0);
         if (var1 != null && var1.found()) {
            TextureData var2 = var1.texture.getTextureData();
            if (!var2.isPrepared()) {
               var2.prepare();
            }

            Pixmap var3 = var2.consumePixmap();
            int var4 = var3.getWidth();
            int var5 = var3.getHeight();
            int var6 = (int)(var1.u * (float)var4);
            int var7 = (int)(var1.v * (float)var5);
            int var8 = (int)(var1.u2 * (float)var4);
            int var9 = (int)(var1.v2 * (float)var5);
            int var10 = var8 - var6;
            int var11 = var9 - var7;
            if (var10 > 0 && var11 > 0 && var10 <= 512 && var11 <= 512) {
               Pixmap var12 = new Pixmap(var10, var11);

               for (int var13 = 0; var13 < var11; var13++) {
                  int var14 = var7 + (var11 - 1 - var13);

                  for (int var15 = 0; var15 < var10; var15++) {
                     var12.setRaw(var15, var13, var3.getRaw(var6 + var15, var14));
                  }
               }

               return var12;
            } else {
               return null;
            }
         } else {
            return null;
         }
      } catch (Throwable var16) {
         return null;
      }
   }

   public static Path ensureWeaponSprite(AmmoEditorUI.Row var0, Path var1) {
      String var2 = var0 != null && var0.name != null ? var0.name.getText().trim() : "";
      return ensureWeaponSpriteFor(var2, var1);
   }

   public static Path ensureWeaponSpriteFor(String var0, Path var1) {
      if (var0 != null && !var0.isEmpty()) {
         Path var2 = weaponSpriteFileFor(var0, var1);
         if (var2 != null) {
            return var2;
         } else {
            Pixmap var3 = null;

            try {
               var3 = modJarPixmap(var0);
            } catch (Throwable var7) {
            }

            if (var3 == null) {
               try {
                  var3 = PaintUI.vanillaPixmap(var0);
               } catch (Throwable var6) {
               }
            }

            if (var3 == null) {
               return null;
            } else {
               try {
                  Path var4 = var1.resolve("sprites").resolve(var0 + ".png");
                  Files.createDirectories(var4.getParent());
                  PixmapIO.writePng(new Fi(var4.toFile()), var3);
                  var3.dispose();
                  return var4;
               } catch (Throwable var5) {
                  return null;
               }
            }
         }
      } else {
         return null;
      }
   }

   public static Texture loadBodyTexture(String var0, Path var1) {
      try {
         Path var2 = var1.resolve("sprites").resolve("units").resolve(var0 + ".png");
         Path var3 = var1.resolve("sprites").resolve(var0 + ".png");
         Path var4 = Files.exists(var2) ? var2 : (Files.exists(var3) ? var3 : null);
         if (var4 != null) {
            Pixmap var5 = new Pixmap(var4.toString());
            return new Texture(var5);
         }
      } catch (Exception var6) {
      }

      return null;
   }

   public static boolean writeBodySpriteFrom(String var0, String var1, Path var2) {
      // 空贴图：来源名为空 → 把主体贴图写成全透明 png（什么都看不见）
      if (var0 != null && !var0.isEmpty() && (var1 == null || var1.trim().isEmpty())) {
         return PaintUI.writeEmptySprite(var2, null, var0);
      }
      if (var0 != null && !var0.isEmpty() && var1 != null && !var1.isEmpty()) {
         Pixmap var3 = null;

         try {
            for (String var7 : weaponSpriteCandidates(var1)) {
               Path var8 = var2.resolve("sprites").resolve(var7);
               if (Files.exists(var8)) {
                  var3 = new Pixmap(var8.toString());
                  break;
               }
            }
         } catch (Throwable var24) {
         }

         if (var3 == null) {
            try {
               var3 = modJarPixmap(var1);
            } catch (Throwable var21) {
            }
         }

         if (var3 == null) {
            try {
               var3 = PaintUI.vanillaPixmap(var1);
            } catch (Throwable var20) {
            }
         }

         if (var3 == null) {
            return false;
         } else {
            boolean var26;
            try {
               Path var25 = var2.resolve("sprites").resolve(var0 + ".png");
               Files.createDirectories(var25.getParent());
               PixmapIO.writePng(new Fi(var25.toFile()), var3);
               return true;
            } catch (Throwable var22) {
               var26 = false;
            } finally {
               try {
                  var3.dispose();
               } catch (Throwable var19) {
               }
            }

            return var26;
         }
      } else {
         return false;
      }
   }

   static void clearBodyTransform(Path var0, String var1) {
      try {
         Files.deleteIfExists(var0.resolve("sprites").resolve(var1 + ".png.orig"));
      } catch (Throwable var3) {
      }
   }

   static void importLocalBodyTex(String var0, Path var1, Runnable var2) {
      FilePick.pickFile("导入主体贴图到 " + var0, new String[]{"*.png", "*.jpg", "*.jpeg"}, "图片 (png/jpg)", var3 -> {
         if (var3 != null && !var3.trim().isEmpty()) {
            try {
               File var4 = new File(var3);
               if (!var4.isFile()) {
                  Vars.ui.showInfoToast("未选择文件", 2.0F);
                  return;
               }

               Path var5 = var1.resolve("sprites").resolve(var0 + ".png");
               Files.createDirectories(var5.getParent());
               Files.copy(var4.toPath(), var5, StandardCopyOption.REPLACE_EXISTING);
               clearBodyTransform(var1, var0);
               Vars.ui.showInfoToast("已导入 " + var4.getName() + " → 主体贴图", 2.0F);
               if (var2 != null) {
                  var2.run();
               }
            } catch (Throwable var6) {
               Vars.ui.showInfoToast("导入失败: " + var6, 2.0F);
            }
         } else {
            Vars.ui.showInfoToast("未选择文件", 2.0F);
         }
      });
   }

   static void importLocalWeaponTex(AmmoEditorUI.Row var0, Path var1, Runnable var2) {
      String var3 = var0 != null && var0.name != null ? var0.name.getText().trim() : "";
      if (var3.isEmpty()) {
         Vars.ui.showInfoToast("请先填写武器名（=贴图键名）", 2.0F);
      } else {
         FilePick.pickFile("导入武器贴图到 " + var3, new String[]{"*.png", "*.jpg", "*.jpeg"}, "图片 (png/jpg)", var3x -> {
            if (var3x != null && !var3x.trim().isEmpty()) {
               try {
                  File var4 = new File(var3x);
                  if (!var4.isFile()) {
                     Vars.ui.showInfoToast("未选择文件", 2.0F);
                     return;
                  }

                  Path var5 = var1.resolve("sprites").resolve(var3 + ".png");
                  Files.createDirectories(var5.getParent());
                  Files.copy(var4.toPath(), var5, StandardCopyOption.REPLACE_EXISTING);

                  try {
                     Files.deleteIfExists(var1.resolve("sprites").resolve(var3 + ".png.orig"));
                  } catch (Throwable var7) {
                  }

                  Vars.ui.showInfoToast("已导入 " + var4.getName() + " → 武器贴图", 2.0F);
                  if (var2 != null) {
                     var2.run();
                  }
               } catch (Throwable var8) {
                  Vars.ui.showInfoToast("导入失败: " + var8, 2.0F);
               }
            } else {
               Vars.ui.showInfoToast("未选择文件", 2.0F);
            }
         });
      }
   }

   /** 10/26 X/Y=屏幕语义：▲▼ 改 Y(纵向)、◀▶ 改 X(横向)。返回 {X增量, Y增量}。 */
   public static float[] arrowDeltaUnit(String var0) {
      float var1 = 0.0F;
      float var2 = 0.0F;
      if ("up".equals(var0)) {
         var2 = -1.0F;   // 画布 y 向下：上移 = y 减小
      } else if ("down".equals(var0)) {
         var2 = 1.0F;
      } else if ("left".equals(var0)) {
         var1 = -1.0F;
      } else if ("right".equals(var0)) {
         var1 = 1.0F;
      }

      return new float[]{var1, var2};
   }

   /** 10/26 run10：X/Y=直读直写 json 原始值——第一参数 wx=横向（屏幕右+）、第二参数 wy=纵向（屏幕上+）。 */
   public static float[] previewScreenPos(float var0, float var1, float var2, float var3, float var4) {
      return new float[]{var3 + var0 * var2, var4 + var1 * var2};
   }

   public static float[] previewScreenPosMirror(float var0, float var1, float var2, float var3, float var4) {
      return new float[]{var3 - var0 * var2, var4 + var1 * var2};
   }

   public static Pixmap transformPixmap(Pixmap var0, float var1, float var2, float var3) {
      int var4 = var0.getWidth();
      int var5 = var0.getHeight();
      // 10/27 画布扩展：与 transformSrc 逆映射一致的正变换=先缩放后旋转（=预览表现）——
      // 画布=缩放后尺寸的旋转包围盒，旋转内容完整显示（原：画布只随缩放，旋转超出即裁剪）
      double var18 = Math.toRadians((double)var3);
      float var19 = Math.abs((float)Math.cos(var18));
      float var20 = Math.abs((float)Math.sin(var18));
      float var21 = (float)var4 * var1;   // 缩放后宽 sw
      float var22 = (float)var5 * var2;   // 缩放后高 sh
      int var6 = Math.max(1, Math.round(var21 * var19 + var22 * var20));
      int var7 = Math.max(1, Math.round(var21 * var20 + var22 * var19));
      Pixmap var8 = new Pixmap(var6, var7);
      float var9 = (float)var6 / 2.0F;
      float var10 = (float)var7 / 2.0F;
      float var11 = (float)var4 / 2.0F;
      float var12 = (float)var5 / 2.0F;

      for (int var13 = 0; var13 < var7; var13++) {
         for (int var14 = 0; var14 < var6; var14++) {
            int[] var15 = transformSrc((float)var14, (float)var13, var9, var10, var11, var12, var1, var2, var3);
            int var16 = 0;
            if (var15[0] >= 0 && var15[0] < var4 && var15[1] >= 0 && var15[1] < var5) {
               var16 = var0.getRaw(var15[0], var15[1]);
            }

            var8.setRaw(var14, var13, var16);
         }
      }

      return var8;
   }

   public static boolean applyTransformToSprite(AmmoEditorUI.PvState var0, Path var1) {
      if (var0 != null && var1 != null && Files.exists(var1)) {
         float var2 = var0.scaleX;
         float var3 = var0.scaleY;
         float var4 = var0.rotation;
         if (var2 == 1.0F && var3 == 1.0F && var4 == 0.0F) {
            return true;
         } else {
            try {
               Path var5 = var1.resolveSibling(var1.getFileName() + ".orig");
               Pixmap var6;
               if (Files.exists(var5)) {
                  var6 = new Pixmap(var5.toString());
               } else {
                  var6 = new Pixmap(var1.toString());
                  Files.copy(var1, var5, StandardCopyOption.REPLACE_EXISTING);
               }

               // 10/26 旋转语义变更（用户确认）：烘焙内容角=rotation+90（顺时针）——
               // Weapon.draw 实证：游玩渲染角=unitRot-90+baseRotation（baseRotation 默认0且 json 被移除）
               // → 单位朝右时渲染角=-90，游玩视觉=(r+90)+(-90)=r=rotation（所见即所得，不再自动多转90°）
               // 预览 setRotation(r) 与游玩完全一致；旧贴图由 migrateSpriteRotation 自动重烘焙迁移
               Pixmap var7 = transformPixmap(var6, var2, var3, var4);
               PixmapIO.writePng(new Fi(var1.toFile()), var7);
               var6.dispose();
               var7.dispose();
               // 10/26 修复：不再归零 scaleX/scaleY/rotation——参数保留（保存/重进不丢）；
               // 重复应用恒以 .orig 原图重算（幂等不叠加），参数与贴图同步
               return true;
            } catch (Throwable var8) {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   /**
    * 旧烘焙图迁移：旧约定烘焙角是 rotation+90（多转 90°）。只有在"能确定这张 png 就是旧约定烘出来的"
    * 才用 .orig 按新约定（rotation）重烘一次；尺寸对不上说明换过图，什么都不做，
    * 绝不拿当前 png 去覆盖 .orig（那会把原图毁掉并二次旋转）。
    */
   public static boolean migrateSpriteRotation(AmmoEditorUI.Row var0, Path var1) {
      if (var0 == null) {
         return false;
      }
      Path var2 = weaponSpriteFile(var0, var1);
      if (var2 == null || !Files.exists(var2)) {
         return false;
      }
      Path var3 = var2.resolveSibling(var2.getFileName() + ".orig");
      if (!Files.exists(var3)) {
         return false;
      }
      try {
         Pixmap var4 = new Pixmap(var3.toString());
         Pixmap var5 = new Pixmap(var2.toString());
         int[] var6 = expectedBakedSize(var4, var0.spriteSX, var0.spriteSY, var0.spriteRot);
         int[] var7 = expectedBakedSize(var4, var0.spriteSX, var0.spriteSY, var0.spriteRot + 90.0F);
         boolean var8 = var5.getWidth() == var6[0] && var5.getHeight() == var6[1];
         boolean var9 = var5.getWidth() == var7[0] && var5.getHeight() == var7[1];
         var5.dispose();
         if (var8) {
            var4.dispose();
            return false;
         }
         if (!var9) {
            var4.dispose();
            return false;
         }
         Pixmap var10 = transformPixmap(var4, var0.spriteSX, var0.spriteSY, var0.spriteRot);
         PixmapIO.writePng(new Fi(var2.toFile()), var10);
         var4.dispose();
         var10.dispose();
         var0.spriteRotMigrated = true;
         return true;
      } catch (Throwable var11) {
         return false;
      }
   }

   /** 烘焙后 png 的期望尺寸（与 transformPixmap 的画布公式一致）。 */
   public static int[] expectedBakedSize(Pixmap var0, float var1, float var2, float var3) {
      double var4 = Math.toRadians(var3);
      float var5 = Math.abs((float)Math.cos(var4));
      float var6 = Math.abs((float)Math.sin(var4));
      float var7 = var0.getWidth() * var1;
      float var8 = var0.getHeight() * var2;
      return new int[]{
         Math.max(1, Math.round(var7 * var5 + var8 * var6)),
         Math.max(1, Math.round(var7 * var6 + var8 * var5))
      };
   }

   static InputListener fireCrossDrag(final AmmoEditorUI.PvState var0, final boolean var1) {
      return new InputListener() {
         float ox = 0.0F;
         float oy = 0.0F;
         boolean drag = false;

         @Override
         public boolean touchDown(InputEvent var1x, float var2, float var3, int var4, KeyCode var5) {
            if (var5 != KeyCode.mouseLeft) {
               return false;
            } else {
               this.drag = true;
               var0.target = 1;
               Vec2 var6 = var1x.listenerActor.parent.stageToLocalCoordinates(new Vec2(var1x.stageX, var1x.stageY));
               this.ox = var6.x - var1x.listenerActor.x;
               this.oy = var6.y - var1x.listenerActor.y;
               return true;
            }
         }

         @Override
         public void touchDragged(InputEvent var1x, float var2, float var3, int var4) {
            if (this.drag && var0.row != null) {
               Vec2 var5 = var1x.listenerActor.parent.stageToLocalCoordinates(new Vec2(var1x.stageX, var1x.stageY));
               float var6 = var5.x - this.ox;
               float var7 = var5.y - this.oy;
               float var8 = var6 + 10.0F;
               float var9 = var7 + 14.0F;
               float var10 = AmmoEditorUI.parseF(var0.row.wx);
               float var11 = AmmoEditorUI.parseF(var0.row.wy);
               // run10 直读：shoot = (鼠标画布位置 - 挂点(wx,wy)·scale) / scale
               float var33 = (var8 - var0.cx - var10 * var0.scale) / var0.scale;
               float var34 = (var9 - var0.cy - var11 * var0.scale) / var0.scale;
               float var35 = var33;
               float var36 = var34;
               if (var1) {
                  var35 = -var35;
               }

               var0.row.shootX = String.valueOf(Math.round(var35));
               var0.row.shootY = String.valueOf(Math.round(var36));
               AmmoEditorUI.syncPreview(var0);
            }
         }

         @Override
         public void touchUp(InputEvent var1x, float var2, float var3, int var4, KeyCode var5) {
            this.drag = false;
         }
      };
   }
   /** 从武器节点读场列表：有 fieldSpecs 数组以它为准（空数组=零场），否则兼容老单场字段。 */
   static Seq<FieldSpec> loadWeaponFieldSpecs(JsonValue w, boolean fieldType) {
      Seq<FieldSpec> out = new Seq<>();
      if (w == null) return out;
      JsonValue arr = w.get("fieldSpecs");
      if (arr != null && arr.isArray()) {
         for (JsonValue v = arr.child; v != null; v = v.next) {
            FieldSpec f = FieldSpec.parse(v.asString());
            if (f != null) out.add(f);
         }
         return out;
      }
      FieldSpec legacy = FieldSpec.fromWeaponJson(w);
      if (legacy.anyEffect() || fieldType) out.add(legacy);
      return out;
   }

   /** 场域：武器节点上的场参数回填到这一行（type=FieldWeapon 或存在 fieldSpecs 视为开启）。 */
   static void fillFieldValues(AmmoEditorUI.Row r, JsonValue w) {
      if (r == null || w == null) return;
      boolean fieldType = w.getString("type", "").startsWith("newtest.FieldWeapon");
      r.fieldOn = fieldType || w.has("fieldSpecs");
      r.fieldSpecs = loadWeaponFieldSpecs(w, fieldType);
      if (r.fieldEditor != null) r.fieldEditor.reload();
   }
   private static void fillBullet(AmmoEditorUI.Row var0, JsonValue var1) {
      if (var0.type != null) {
         var0.type.setText(var1.getString("type", ""));
      }

      // 11/25 开关回填：弹药对象里带 alwaysContinuous（单发弹药文件的中转标记）就勾上；
      // 武器行是先读武器节点、再走到这里，所以这里只做「或」——不覆盖武器节点已经读到的 true。
      if (var0.alwaysContChk != null) {
         var0.alwaysContChk.setChecked(var0.alwaysContChk.isChecked() || var1.getBoolean("alwaysContinuous", false));
      }

      setIf(var0.damage, var1.getFloat("damage", 0.0F));
      setIf(var0.speed, var1.getFloat("speed", 0.0F));
      setIf(var0.lifetime, var1.getFloat("lifetime", 0.0F));
      setIf(var0.bw, var1.getFloat("width", 0.0F));
      setIf(var0.bh, var1.getFloat("height", 0.0F));
      if (var0.sprite != null) {
         var0.sprite.setText(var1.getString("sprite", ""));
      }

      if (var0.hitEffect != null) {
         var0.hitEffect.setText(var1.getString("hitEffect", ""));
      }

      if (var0.length != null) {
         setIf(var0.length, var1.getFloat("length", 0.0F));
      }

      if (var0.pierce != null) {
         var0.pierce.setChecked(var1.getBoolean("pierce", false));
      }

      if (var0.pierceCap != null) {
         setIf(var0.pierceCap, var1.getFloat("pierceCap", 0.0F));
      }

      if (var0.splashDamage != null) {
         setIf(var0.splashDamage, var1.getFloat("splashDamage", 0.0F));
      }

      if (var0.knockback != null) {
         setIf(var0.knockback, var1.getFloat("knockback", 0.0F));
      }

      if (var0.status != null) {
         var0.status.setText(var1.getString("status", ""));
      }

      if (var0.statusDuration != null) {
         setIf(var0.statusDuration, var1.getFloat("statusDuration", 0.0F));
      }

      if (var0.healPercent != null) {
         setIf(var0.healPercent, var1.getFloat("healPercent", 0.0F));
      }

      if (var0.lifesteal != null) {
         setIf(var0.lifesteal, var1.getFloat("lifesteal", 0.0F));
      }

      if (var0.healAmount != null) {
         setIf(var0.healAmount, var1.getFloat("healAmount", 0.0F));
      }

      if (var0.maxRange != null) {
         setIf(var0.maxRange, var1.getFloat("maxRange", 0.0F));
      }

      if (var0.backSprite != null) {
         var0.backSprite.setText(var1.getString("backSprite", ""));
      }

      if (var0.shrinkX != null) {
         setIf(var0.shrinkX, var1.getFloat("shrinkX", 0.0F));
      }

      if (var0.shrinkY != null) {
         setIf(var0.shrinkY, var1.getFloat("shrinkY", 0.0F));
      }

      if (var0.spin != null) {
         setIf(var0.spin, var1.getFloat("spin", 0.0F));
      }

      if (var0.rotationOffset != null) {
         setIf(var0.rotationOffset, var1.getFloat("rotationOffset", 0.0F));
      }

      if (var0.lengthFalloff != null) {
         setIf(var0.lengthFalloff, var1.getFloat("lengthFalloff", 0.0F));
      }

      if (var0.sideLength != null) {
         setIf(var0.sideLength, var1.getFloat("sideLength", 0.0F));
      }

      if (var0.sideWidth != null) {
         setIf(var0.sideWidth, var1.getFloat("sideWidth", 0.0F));
      }

      if (var0.sideAngle != null) {
         setIf(var0.sideAngle, var1.getFloat("sideAngle", 0.0F));
      }

      if (var0.lightningSpacing != null) {
         setIf(var0.lightningSpacing, var1.getFloat("lightningSpacing", 0.0F));
      }

      if (var0.lightningDelay != null) {
         setIf(var0.lightningDelay, var1.getFloat("lightningDelay", 0.0F));
      }

      if (var0.lightningAngleRand != null) {
         setIf(var0.lightningAngleRand, var1.getFloat("lightningAngleRand", 0.0F));
      }

      if (var0.largeHit != null) {
         var0.largeHit.setChecked(var1.getBoolean("largeHit", false));
      }

      var0.textInit.clear();
      var0.boolInit.clear();

      for (String[] var5 : PARAM_SPEC) {
         String var6 = var5[0];
         String var7 = var5[2];
         JsonValue var8 = var1.get(var6);
         if (var8 != null) {
            if ("b".equals(var7)) {
               var0.boolInit.put(var6, var8.asBoolean());
            } else if (!"s".equals(var7) && !"c".equals(var7)) {
               var0.textInit.put(var6, fmtNum(var8.asDouble()));
            } else {
               String var9;
               if ("c".equals(var7)) {
                  StringBuilder var10 = new StringBuilder();
                  if (var8.isArray()) {
                     for (JsonValue var12 : var8) {
                        if (var10.length() > 0) {
                           var10.append(',');
                        }

                        var10.append(var12.asString());
                     }
                  } else {
                     var10.append(var8.isString() ? var8.asString() : "");
                  }

                  var9 = var10.toString();
               } else {
                  var9 = var8.isString() ? var8.asString() : var8.toString();
               }

               if (var9 != null && !var9.isEmpty()) {
                  var0.textInit.put(var6, var9);
               }
            }
         }
      }
   }

   static String fmtNum(double var0) {
      return var0 == Math.rint(var0) && !Double.isInfinite(var0) ? String.valueOf((long)var0) : String.valueOf(var0);
   }

   private static AmmoEditorUI.Row newRow(
      Table var0,
      List<AmmoEditorUI.Row> var1,
      boolean var2,
      int[] var3,
      List<TextButton> var4,
      Runnable var5,
      ModState var6,
      Path var7,
      boolean var8,
      AmmoEditorUI.PvState[] var9
   ) {
      AmmoEditorUI.Row var10 = new AmmoEditorUI.Row();
      var10.isSingle = var8;
      if (var2) {
         int var11 = 1;
         HashSet var12 = new HashSet();

         for (AmmoEditorUI.Row var14 : var1) {
            if (var14 != null && var14.name != null) {
               var12.add(var14.name.getText().trim());
            }
         }

         while (var12.contains("weapon" + var11)) {
            var11++;
         }

         var10.autoName = "weapon" + var11;
      }

      Table var37 = var0.table().padRight(4.0F).left().get();
      var37.left();
      if (var2) {
         // 11/29（用户指令）：每门武器之间加一条分割线（---------------- 样式的细横线），便于看出一门到哪里结束；
         //   第一门前不加。用 1 像素贴图 + growX 拉伸，不靠字宽撑布局（避免把列表撑出横向滚动）。
         if (var1.size() > 0) {
            Pixmap varSepPx = new Pixmap(2, 2);
            varSepPx.fill(Color.rgba8888(0.62F, 0.62F, 0.62F, 1.0F));
            Image varSep = new Image(new TextureRegionDrawable(new TextureRegion(new Texture(varSepPx))));
            varSep.setScaling(Scaling.stretch);
            varSepPx.dispose();
            var37.add(varSep).growX().height(2.0F).padTop(7.0F).padBottom(7.0F).row();
         }

         Path var38 = var7.getParent().getParent().getParent();
         Table var40 = new Table();
         var40.left();
         var37.add(var40).growX().padBottom(2.0F);
         Table var42 = var40.table().padRight(4.0F).get();
         var42.add("武器名(=贴图键名)").left().padBottom(2.0F).row();
         var10.name = new TextField(var10.autoName != null ? var10.autoName : "");
         var10.name.setMessageText("如afflict");
         var42.add(var10.name).width(110.0F).height(34.0F);
         // 11/20（用户指令）：这把武器的「选中」按钮挪到武器名旁边，点它=选中这门的贴图/开火点（原在行尾）。
         TextButton varNameSel = new TextButton("选中 Select", Styles.defaultt);
         varNameSel.changed(() -> {
            clearFieldSelections(var1);
            var3[0] = var1.indexOf(var10);
            var5.run();
         });
         var4.add(varNameSel);
         var42.add(varNameSel).width(110.0F).height(34.0F).padLeft(6.0F);
         Table var15 = var40.table().padRight(4.0F).get();
         // 11/15 兵工厂：同一字段（weapon.reload）在兵工厂类型下标题显示「制造速率(帧)」，
         //   类型切换时由 rebuildParams → reloadLabelText 改字，不重建整行。
         var10.reloadLabel = new Label(reloadLabelText(var10));
         var15.add(var10.reloadLabel).left().padBottom(2.0F).row();
         var10.reload = new TextField("");
         var10.reload.setMessageText("如8");
         var15.add(var10.reload).width(85.0F).height(34.0F);
         Table var16 = var40.table().padRight(4.0F).get();
         var16.add("炮管转速").left().padBottom(2.0F).row();
         var10.rotateSpeed = new TextField("");
         var10.rotateSpeed.setMessageText("如5");
         var16.add(var10.rotateSpeed).width(85.0F).height(34.0F);
         var37.row();
         Table var17 = new Table();
         var17.left();
         var37.add(var17).growX().padBottom(2.0F);
         Table var18 = var17.table().padRight(4.0F).get();
         // 10/26 run10（用户指令）：X/Y 两框位置对调——Y(纵向)框在左、X(横向)框在右；显示值直读直写 json 原始值
         var18.add("位置X/Y").left().padBottom(2.0F).row();
         var10.wx = new TextField("");
         var10.wx.setMessageText("X如4");
         var18.add(var10.wx).width(70.0F).height(34.0F);
         var10.wy = new TextField("");
         var10.wy.setMessageText("Y如0");
         var18.add(var10.wy).width(70.0F).height(34.0F);
         // 11/29（用户：多武器要实时）——任意一门改 X/Y 都立刻重排画布上的全部武器；
         //   原来这两个框没有任何监听，改别的门的 X/Y 预览完全不动。
         var10.wx.changed(() -> {
            AmmoEditorUI.PvState var9x = var9[0];
            if (var9x != null) {
               syncPreview(var9x);
            }
         });
         var10.wy.changed(() -> {
            AmmoEditorUI.PvState var9x = var9[0];
            if (var9x != null) {
               syncPreview(var9x);
            }
         });
         Table var19 = var17.table().padRight(4.0F).get();
         var19.add("缩放X").left().padBottom(2.0F).row();
         var10.sxField = new TextField(fmt1(var10.spriteSX));
         var10.sxField.setMessageText("如1.5");
         var10.sxField.changed(() -> {
            // 10/26 实时预览：输入缩放X 即时更新预览（与应用变换同解析；原需点"应用变换"才生效）
            // 11/29：不只选中门——改别的门的缩放也立刻重排全部武器（syncPreview 对"其它门"直读输入框文本）
            AmmoEditorUI.PvState var9x = var9[0];
            if (var9x != null) {
               if (var9x.row == var10) {
                  var9x.scaleX = parseF(var10.sxField.getText(), var9x.scaleX);
               }
               syncPreview(var9x);
            }
         });
         var19.add(var10.sxField).width(70.0F).height(34.0F);
         Table var20 = var17.table().padRight(4.0F).get();
         var20.add("缩放Y").left().padBottom(2.0F).row();
         var10.syField = new TextField(fmt1(var10.spriteSY));
         var10.syField.setMessageText("如1.5");
         var10.syField.changed(() -> {
            AmmoEditorUI.PvState var9x = var9[0];
            if (var9x != null) {
               if (var9x.row == var10) {
                  var9x.scaleY = parseF(var10.syField.getText(), var9x.scaleY);
               }
               syncPreview(var9x);
            }
         });
         var20.add(var10.syField).width(70.0F).height(34.0F);
         Table var21 = var17.table().padRight(4.0F).get();
         var21.add("旋转°").left().padBottom(2.0F).row();
         var10.rotField = new TextField(fmt1(var10.spriteRot));
         var10.rotField.setMessageText("如90或-90");
         var10.rotField.changed(() -> {
            AmmoEditorUI.PvState var9x = var9[0];
            if (var9x != null) {
               if (var9x.row == var10) {
                  var9x.rotation = clampRot(parseF(var10.rotField.getText(), var9x.rotation));
               }
               syncPreview(var9x);
            }
         });
         var21.add(var10.rotField).width(70.0F).height(34.0F);
         Table var22 = var17.table().expandX().left().get();
         B.scrollText(
            var22,
            "提示:X/Y 过小武器会藏在主体内不可见,建议 |X|≥16 或 |Y|≥16 让武器露出主体  |  Hint: small X/Y hides weapon inside body; use |X| or |Y| >= 16 to show it",
            360.0F,
            22.0F
         );
         var17.row();
         Table var23 = var17.table().padRight(4.0F).get();
         Table texTbl = new Table();
         texTbl.left();
         texTbl.add("武器贴图").left().padRight(6.0F);
         Image var24 = new Image(emptyTex());
         var24.setScaling(Scaling.fit);
         var10.topPrev = var24;
         texTbl.add(var24).size(40.0F, 40.0F).padRight(6.0F);
         var10.name.changed(() -> {
            String var6x = var10.name.getText().trim();
            refreshTopPrev(var24, var6x, var38);
            // 11/29（用户：多武器要实时）——改名=换贴图键名，不管当前选中的是哪门都重建画布，
            //   否则改"其它门"的名字后它的贴图不会跟着变（原来只在选中那门时才刷新）。
            //   var9[0] 为空 = 画布还没建过（首次装载时 setText 也会触发本监听），此时不刷，交给装载末尾那次统一刷新。
            if (var9[0] != null) {
               var5.run();
            }
         });
         B.button(texTbl, "编辑", "Edit", () -> {
            String var4x = var10.name.getText().trim();
            if (!var4x.isEmpty()) {
               try {
                  PaintUI.editSprite(var4x, "", var6, () -> {
                     refreshTopPrev(var24, var10.name.getText().trim(), var38);
                     var5.run();
                  });
               } catch (Throwable varEx) {
                  Vars.ui.showInfoToast("打开编辑器失败: " + varEx, 3.0F);
               }
            }
         }, 56.0F, 40.0F);
         B.button(texTbl, "选贴图", "Pick Tex", () -> TextureDictUI.show(null, "", var6x -> {
               var10.name.setText(var6x);
               refreshTopPrev(var24, var6x, var38);
               var5.run();
            }), 80.0F, 40.0F);
         B.button(texTbl, "导入原版贴图", "Vanilla Tex", () -> TextureDictUI.show(var6, "", var7x -> {
               String var8x = var10.name.getText().trim();
               if (var8x.isEmpty()) {
                  Vars.ui.showInfoToast("请先填写武器名（=贴图键名）", 2.0F);
               } else {
                  if (PaintUI.importVanillaToProject(var7x, var6, -1, -1, null, var8x)) {
                     try {
                        Files.deleteIfExists(var38.resolve("sprites").resolve(var8x + ".png.orig"));
                     } catch (Throwable var10x) {
                     }

                     Vars.ui.showInfoToast(var7x == null || var7x.isEmpty() ? "已设为空贴图：武器贴图已清空（不显示）" : "已导入原版贴图 " + var7x + " → 武器贴图", 2.0F);
                     refreshTopPrev(var24, var8x, var38);
                     var5.run();
                  } else {
                     Vars.ui.showInfoToast("导入原版贴图失败：" + var7x + "（该贴图不存在或尺寸过大）", 2.0F);
                  }
               }
            }), 100.0F, 40.0F);
         B.button(texTbl, "导入", "Import", () -> importLocalWeaponTex(var10, var38, () -> {
               refreshTopPrev(var24, var10.name.getText().trim(), var38);
               var5.run();
            }), 56.0F, 40.0F);
         CheckBox var25 = new CheckBox("镜像 Mirror");
         var25.setChecked(false);
         var10.mirror = var25;
         texTbl.add(var25).padLeft(8.0F);
         // 11/14 自转向：写 Weapon.rotate。引擎事实（Weapon.java 实证）：
         //   rotate=true  → 每帧 mount.rotation = moveToward(mount.rotation, 指向目标的角度, rotateSpeed)，炮管自己转着打；
         //   rotate=false → mount.rotation 恒 = baseRotation，炮管只随单位朝向（默认行为）。
         // 参考单位：核心单位 贝塔（beta，二级）的 small-mount-weapon 就是会自转向的小炮座。
         CheckBox rotChk = new CheckBox("自转向 Rotate");
         rotChk.setChecked(false);
         var10.rotateChk = rotChk;
         texTbl.add(rotChk).padLeft(8.0F);
         var23.add(texTbl).left().padBottom(6.0F).row();
         var37.row();
         Table var26 = new Table();
         var26.left();
         var37.add(var26).growX().padBottom(2.0F);
         Table var27 = var26.table().padRight(4.0F).get();
         var27.add("锥角").left().padBottom(2.0F).row();
         var10.shootCone = new TextField("");
         var10.shootCone.setMessageText("如20");
         var27.add(var10.shootCone).width(110.0F).height(34.0F);
         Table var28 = var26.table().padRight(4.0F).get();
         var28.add("后坐").left().padBottom(2.0F).row();
         var10.recoil = new TextField("");
         var10.recoil.setMessageText("如1");
         var28.add(var10.recoil).width(110.0F).height(34.0F);
         Table var29 = var26.table().padRight(4.0F).get();
         var29.add("偏移").left().padBottom(2.0F).row();
         var10.inaccuracy = new TextField("");
         var10.inaccuracy.setMessageText("如0");
         var29.add(var10.inaccuracy).width(110.0F).height(34.0F);
         var37.row();
         Table var30 = new Table();
         var30.left();
         var37.add(var30).growX().padBottom(2.0F);
         var30.table().size(70.0F, 40.0F).padRight(6.0F);
         Table var31 = var30.table().padRight(4.0F).get();
         var31.add("弹药名称").left().padBottom(2.0F).row();
         var10.bulletName = new TextField("");
         var10.bulletName.setMessageText("输入独立弹药文件的名称");
         var31.add(var10.bulletName).width(200.0F).height(34.0F);
         B.button(var31, "原版弹药", "Vanilla", () -> DictionaryUI.show(var1x -> var10.bulletName.setText(var1x), "bullets"), 90.0F, 34.0F);
         B.button(var31, "自定义弹药", "Custom", () -> pickCustomBullet(modRef, var10), 90.0F, 34.0F);
         var37.row();
         // 11/15 兵工厂（新增·纯加法）：武器行多一个勾选 —— 勾上就把这件武器写成
         //   { "type": "newtest.ArmoryWeapon", "spawnUnit": "xxx", "reload": 制造速率 }
         // 原版把"不开火的武器"做成 Weapon 子类（BuildWeapon / MineWeapon / RepairBeamWeapon），
         // 本工程照这个做：没有子弹、没有贴图、不消耗资源，单位一出生就按 reload 帧连续造兵。
         // 不勾选时，下面所有原有输入框与保存写法保持原样（只加不减）。
         Table var30b = new Table();
         var30b.left();
         var37.add(var30b).growX().padBottom(2.0F);
         var10.armoryGroup = var30b;
         CheckBox var30c = new CheckBox("兵工厂 Armory");
         var10.armoryChk = var30c;
         var30b.add(var30c).left().padRight(8.0F);
         var10.armoryUnit = new TextField("");
         var10.armoryUnit.setMessageText("如flare / flying-copy");
         addUnitField(var30b, var10, var10.armoryUnit, "制造单位（勾选兵工厂后生效）", "", 150);
         // 11/15 补（用户：兵工厂要有建造速率——X 秒生成一个单位）：
         //   单独一个「生成间隔(秒)」输入框，写盘时换算成引擎的武器 reload 帧（60 帧 = 1 秒）；
         //   没填就走下面原有的「制造速率(帧)」框，两个都空则引擎侧默认 60 帧（1 秒 1 台）。
         var30b.add("生成间隔(秒)").left().padLeft(8.0F).padRight(2.0F);
         var10.armorySec = new TextField("");
         var10.armorySec.setMessageText("秒/件，如1");
         var30b.add(var10.armorySec).width(70.0F).height(34.0F);
         // 11/15 新增（纯加法）：行尾「快捷键」空位 —— 填一个键/一串字符（如 q、stop）。
         //   桌面：游戏里按下这个键（单个键名，如 q）；手机版：在聊天里发一条「内容完全等于这串字符」的消息；
         //   两者都是开关：触发一次暂停本队兵工厂「最后出货」这一步，再触发一次恢复（制造过程照常走完）。
         var30b.add("快捷键").left().padLeft(8.0F).padRight(2.0F);
         var10.armoryKey = new TextField("");
         var10.armoryKey.setMessageText("如q或stop，聊天整条只有这串且区分大小写");
         var30b.add(var10.armoryKey).width(150.0F).height(34.0F);
         var30c.changed(() -> {
            if (var10.reloadLabel != null) {
               var10.reloadLabel.setText(reloadLabelText(var10));
            }
            rebuildParams(var10);
         });
         var37.row();
         // 11/20（用户指令）：场域系列编辑已整体搬到「引擎/尾焰」页（ContentPreviewUI 单位页，逐门武器一份），
         //   本页不再放场域编辑器；武器节点上的 fieldSpecs 仍由 fillFieldValues/saveWeapon 原样读写，不丢数据。
         Table var32 = new Table();
         var32.left();
         var37.add(var32).growX();
         B.button(var32, "− 删除", "Del", () -> {
            var1.remove(var10);
            var37.remove();
            // 11/29（用户：多武器要实时）——删掉的这一门立刻从画布消失；选中项被越界时退到最后一门，
            //   否则画布会因"选中行不存在"整块变空。
            if (var3[0] >= var1.size()) {
               var3[0] = var1.size() - 1;
            }
            if (var3[0] < 0 && var1.size() > 0) {
               var3[0] = 0;
            }
            var5.run();
         }, 150.0F, 44.0F).left();
         B.button(var32, "开火点(箭头移)", "Shoot Pt", () -> {
            clearFieldSelections(var1);
            var3[0] = var1.indexOf(var10);
            var5.run();
            if (var9[0] != null) {
               var9[0].target = 1;
               syncPreview(var9[0]);
            }
         }, 170.0F, 44.0F).padLeft(10.0F);
         var32.table().expandX();
         Table var34 = new Table();
         var34.left();
         var37.add(var34).growX().left();
         var10.isWeapons = true;
      } else {
         Path var39 = var7.getParent().getParent().getParent();
         Table var41 = new Table();
         var41.left();
         if (!var10.isSingle) {
            var37.add(var41).growX().padBottom(2.0F);
         }

         Table var43 = var41.table().padRight(4.0F).get();
         if (!var10.isSingle) {
            var43.add("弹药物品").left().padBottom(2.0F).row();
         }

         var10.name = new TextField("");
         var10.name.setMessageText("如copper");
         if (!var10.isSingle) {
            var43.add(var10.name).width(140.0F).height(34.0F);
         }

         if (!var10.isSingle) {
            B.button(var41, "−", "-", () -> {
               var1.remove(var10);
               var37.remove();
            }, 50.0F, 40.0F);
         }

         if (!var10.isSingle) {
            var37.row();
         }

         Table var44 = new Table();
         var44.left();
         var37.add(var44).growX().padBottom(2.0F);
         Table var45 = var44.table().padRight(4.0F).get();
         if (var10.isSingle) {
            var45.add("弹药类型（在模板区选定）").left().padBottom(2.0F).row();
            var10.type = new TextField("");
            var10.type.setDisabled(true);
            Label var46 = new Label("", Styles.defaultLabel);
            var10.typeLabel = var46;
            var45.add(var46).left().height(34.0F);
         } else {
            var45.add("弹药类型").left().padBottom(2.0F).row();
            var10.type = new TextField("BasicBulletType");
            var10.type.setMessageText("Basic / Laser / Liquid / ContinuousLaser …");
            var45.add(var10.type).width(190.0F).height(34.0F);
            var10.type.changed(() -> rebuildParams(var10));
            B.button(var45, "选类型", "Pick", () -> pickBulletType(var10), 80.0F, 34.0F).padLeft(4.0F);
         }

         var37.row();
         String var47 = "BasicBulletType";

         try {
            var47 = new JsonReader().parse(Files.readString(var7, StandardCharsets.UTF_8)).getString("type", "BasicBulletType");
         } catch (Exception var36) {
         }

         String var48 = var47;
         String var49 = catOf(var47);
         boolean var50 = true;
         boolean var51 = true;
         boolean var52 = true;
         boolean var53 = true;
         boolean var54 = false;
         boolean var55 = false;
         boolean var56 = false;
         boolean var57 = false;

         for (String[] var66 : PARAM_SPEC) {
            if (!var54 && "length".equals(var66[0])) {
               var50 = visibleForType(var66, var48, var49);
               var54 = true;
            } else if (!var55 && "speed".equals(var66[0])) {
               var51 = visibleForType(var66, var48, var49);
               var55 = true;
            } else if (!var56 && "width".equals(var66[0])) {
               var52 = visibleForType(var66, var48, var49);
               var56 = true;
            } else if (!var57 && "height".equals(var66[0])) {
               var53 = visibleForType(var66, var48, var49);
               var57 = true;
            }
         }

         Table var59 = new Table();
         var59.left();
         var37.add(var59).growX().padBottom(2.0F);
         if (var50) {
            Table var61 = var59.table().padRight(4.0F).get();
            var61.add("光柱长").left().padBottom(2.0F).row();
            var10.length = new TextField("");
            var10.length.setMessageText("射线弹用,120");
            var61.add(var10.length).width(90.0F).height(34.0F);
         }

         Table var62 = var59.table().padRight(4.0F).get();
         var62.add("伤害").left().padBottom(2.0F).row();
         var10.damage = new TextField("");
         var10.damage.setMessageText("如9");
         var62.add(var10.damage).width(80.0F).height(34.0F);
         if (var51) {
            Table var64 = var59.table().padRight(4.0F).get();
            var64.add("速度").left().padBottom(2.0F).row();
            var10.speed = new TextField("");
            var10.speed.setMessageText("如3");
            var64.add(var10.speed).width(80.0F).height(34.0F);
         }

         Table var65 = var59.table().padRight(4.0F).get();
         var65.add("寿命").left().padBottom(2.0F).row();
         var10.lifetime = new TextField("");
         var10.lifetime.setMessageText("如60");
         var65.add(var10.lifetime).width(80.0F).height(34.0F);
         if (var52) {
            Table var67 = var59.table().padRight(4.0F).get();
            var67.add("弹宽").left().padBottom(2.0F).row();
            var10.bw = new TextField("");
            var10.bw.setMessageText("如7");
            var67.add(var10.bw).width(80.0F).height(34.0F);
         }

         if (var53) {
            Table var68 = var59.table().padRight(4.0F).get();
            var68.add("弹高").left().padBottom(2.0F).row();
            var10.bh = new TextField("");
            var10.bh.setMessageText("如9");
            var68.add(var10.bh).width(80.0F).height(34.0F);
         }

         var37.row();
         // 11/25 开关（用户：放「寿命」附近）：「持续时间是否只受控于单位开火命令」。
         //   勾选后单位一直按住开火就一直放出同一道射线，停火后按 lifetime 自然结束。
         //   引擎实证（非注释）：Weapon.update 334-338 —— alwaysContinuous && mount.shoot 时每帧把存活光束
         //   time = lifetime*optimalLifeFract(默认0)*warmup 并 keepAlive=true；Bullet.update 1118-1125 ——
         //   keepAlive 只抵消一帧 delta 并立刻清零，time 一旦到 lifetime 就 remove()。
         //   落点：单位武器节点的 Weapon.alwaysContinuous；BulletType 上没有这个字段，弹药节点里只作为
         //   「单发弹药文件」的中转标记，保存时会被摘掉（content 里不留）并搬进武器节点。
         Table var59b = new Table();
         var59b.left();
         var37.add(var59b).growX().padBottom(2.0F);
         CheckBox var59c = new CheckBox("持续时间只受单位开火控制");
         var10.alwaysContChk = var59c;
         var59b.add(var59c).left().padRight(8.0F);
         var59b.add("[lightgray]勾选=一直开火就一直放出同一道射线、停火立即收；武器类型换成 newtest.HoldBeamWeapon，射线时长与弹药寿命无关（单位武器生效）[]").left().wrap();
         var37.row();
         boolean var69 = var48.equals("BasicBulletType")
            || var48.equals("LaserBoltBulletType")
            || var48.equals("ArtilleryBulletType")
            || var48.equals("FlakBulletType")
            || var48.equals("BombBulletType")
            || var48.equals("MissileBulletType")
            || var48.equals("newtest.TorpedoBulletType")
            || var48.equals("InterceptorBulletType")
            || var48.equals("MassDriverBolt")
            || var48.equals("SapBulletType")
            || var48.equals("newtest.CoreSapBulletType");
         Table var70 = new Table();
         var70.left();
         var37.add(var70).growX();
         if (var69) {
            // 11/4：贴图导入不再放在参数界面——弹丸贴图/多贴图统一在「贴图音效动画」里编辑
            //（那里有主体贴图 + 合成层 + 碰撞箱画布）。其它类弹药由程序绘制，本来就不该有导入入口。
            // 保留不带入界面的字段承载 json 的 sprite 值：fillRow 会回填、values() 会写回，
            // 避免保存时把已有的弹丸贴图名丢掉；spPrev 仍需非 null 供 edit() 里的 refreshPrev 调用。
            var10.sprite = new TextField("");
            Image var73 = new Image(emptyTex());
            var73.setScaling(Scaling.fit);
            var10.spPrev = var73;
            var37.row();
            var37.add("[lightgray]弹丸贴图 / 多贴图：请在「贴图音效动画」中编辑[]").left().wrap().growX().padBottom(2.0F);
         }

         Table var72 = var70.table().padRight(4.0F).get();
         var72.add("击中效果").left().padBottom(2.0F).row();
         var10.hitEffect = new TextField("");
         var10.hitEffect.setMessageText("如hitBulletBig");
         var72.add(var10.hitEffect).width(140.0F).height(34.0F);
         Image var74 = new Image(emptyTex());
         var74.setScaling(Scaling.fit);
         var10.hePrev = var74;
         var72.add(var74).size(40.0F, 40.0F);
         var10.hitEffect.changed(() -> refreshEffect(var74, var10.hitEffect.getText().trim()));
         B.button(var72, "效果", "Effect", () -> DictionaryUI.show(var2x -> {
               var10.hitEffect.setText(var2x);
               refreshEffect(var74, var2x);
            }), 90.0F, 40.0F).padRight(4.0F);
         // 11/18：右侧补「预览」——按输入框当前文本实时播放该特效
         B.button(var72, "预览", "PrevFx", () -> FxLibUI.previewByName(var10.hitEffect.getText()), 66.0F, 40.0F);
         var37.row();
         // 11/25：顶部行这 8 个框与参数组里同名字段共用同一个 json 键 —— 装上镜像，改哪边都存得住
         // （用户报的「寿命无法保存」就在这里：只有顶部框动了，参数组的旧值在保存时把它顶掉）。
         linkTopParam(var10, "damage", var10.damage, false);
         linkTopParam(var10, "speed", var10.speed, false);
         linkTopParam(var10, "lifetime", var10.lifetime, false);
         linkTopParam(var10, "width", var10.bw, false);
         linkTopParam(var10, "height", var10.bh, false);
         linkTopParam(var10, "length", var10.length, false);
         linkTopParam(var10, "sprite", var10.sprite, false);
         linkTopParam(var10, "hitEffect", var10.hitEffect, false);
         Table var35 = new Table();
         var35.left();
         var37.add(var35).growX().left();
         if (var8) {
            var10.paramHost = var35;
         }

         var10.isWeapons = var2;
         if (var8) {
            buildParamGroups(var10, var35, false);
         }
      }

      var0.row();
      var1.add(var10);
      return var10;
   }

   private static void save(Path var0, JsonValue var1, String var2, List<AmmoEditorUI.Row> var3, boolean var4) {
      try {
         JsonValue var5 = var1.get(var2);
         if ("shootType".equals(var2)) {
            AmmoEditorUI.Row var14 = null;

            for (AmmoEditorUI.Row var19 : var3) {
               if (var19 != null) {
                  var14 = var19;
                  break;
               }
            }

            JsonValue var17 = var1.get(var2);
            boolean var20 = var17 == null && var1.isObject() && var1.get("type") != null;
            JsonValue var21 = var17 != null && var17.isObject() ? var17 : (var20 ? var1 : new JsonValue(ValueType.object));
            if (var14 != null) {
               overlayBullet(var21, var14);
               // 11/25 开关：单发弹药文件（var20=文件本身就是弹药对象）把开关存进文件本体的 alwaysContinuous；
               //   这个键只在工具内部流转 —— 落进武器节点时由 overlayWeapon 搬到武器上，写进炮塔/弹药表时被摘掉。
               if (var20 && var14.alwaysContChk != null) {
                  if (var14.alwaysContChk.isChecked()) {
                     setBool(var21, "alwaysContinuous", true);
                  } else {
                     var21.remove("alwaysContinuous");
                  }
               }
            }

            if (!var20) {
               if (var17 != null) {
                  var1.remove(var2);
               }

               var1.addChild(var2, var21);
            }

            writeJson(var0, var1, var2);
            if (var20) {
               try {
                  String var22 = var0.getFileName().toString();
                  if (var22.endsWith(".json")) {
                     var22 = var22.substring(0, var22.length() - 5);
                  }

                  Path var23 = ModManager.projectRoot(modRef);
                  if (var23 != null) {
                     ArrayList<String> updated = syncBulletData(var23, var22, var1, modRef);
                     // 12/3(18b)：同步只改工程里的 content json，游戏读的是 mods 里那份 jar；
                     //   不重打包的话，重启后炮塔照样打旧弹药（看起来就像"改了没生效"）。
                     //   syncToMods = 不生成备份的轻量重打包，失败静默，与改物品/液体颜色同一处理。
                     ModMaker.syncToMods(modRef);
                     // 12/3(19/20)：覆盖了哪些炮塔/单位的哪门武器，记进「消息测试」（临时显示）
                     pushBulletSyncReport(updated);
                  }
               } catch (Exception var12) {
               }
            }

            return;
         }

         JsonValue var6 = var4 ? new JsonValue(ValueType.array) : new JsonValue(ValueType.object);

         for (AmmoEditorUI.Row var8 : var3) {
            if (var8 != null && var8.name != null) {
               String var9 = var8.name.getText().trim();
               if (!var9.isEmpty()) {
                  JsonValue var10 = findEntry(var5, var9, var4);
                  JsonValue var11 = var10 != null && var10.isObject() ? var10 : new JsonValue(ValueType.object);
                  var11.next = null;
                  if (var4) {
                     overlayWeapon(var11, var8);
                     var6.addChild(var11);
                  } else {
                     overlayBullet(var11, var8);
                     var6.addChild(var9, var11);
                  }
               }
            }
         }

         if (var5 != null) {
            var1.remove(var2);
         }

         var1.addChild(var2, var6);
         writeJson(var0, var1, var2);
         int var15 = 0;

         for (JsonValue var18 = var6.child; var18 != null; var18 = var18.next) {
            var15++;
         }

         Vars.ui.showInfoToast("保存了 " + var15 + " 个" + (var4 ? "武器" : "弹药"), 2.0F);
      } catch (Exception var13) {
         Vars.ui.showInfoToast("保存异常: " + var13, 5.0F);
      }
   }

   /**
    * 12/3(20) 用户要求：这类弹窗不再直接弹，改为记进「消息测试」（MakerUI 新增按钮），
    * 临时显示、退出重进就消失。
    */
   static void pushBulletSyncReport(ArrayList<String> var0) {
      if (var0 == null || var0.isEmpty()) return;
      for (String var1 : var0) {
         MsgLog.add("更新至 " + var1);
      }
   }

   private static void writeJson(Path var0, JsonValue var1, String var2) {
      try {
         String var3 = var1.toJson(OutputType.json);
         Files.write(var0, var3.getBytes(StandardCharsets.UTF_8));
         int var4 = 0;
         JsonValue var5 = var1.get(var2);
         if (var5 != null) {
            for (JsonValue var6 = var5.child; var6 != null; var6 = var6.next) {
               var4++;
            }
         }

         Vars.ui.showInfoToast("已保存到 " + var0.getFileName() + " (" + var4 + "个)", 3.0F);
         // 11/15：写盘立刻查一次 spawnUnit/despawnUnit，拼错在这里就吼，别等游戏加载整包失败
         warnBadUnitRefs(var1, var0);
      } catch (Exception var7) {
         Vars.ui.showInfo("失败: " + var7);
      }
   }

   /**
    * 11/15：spawnUnit / despawnUnit 里写了不存在的单位名时，游戏加载整个 mod 会抛
    * IllegalArgument "No unit found with name 'xxx'"，弹窗只显示这一条，看不出是哪行 ——
    * 所以在保存时就扫一遍并提示（只提示、不拦保存）。
    */
   private static void warnBadUnitRefs(JsonValue var0, Path var1) {
      try {
         List<String> var2 = new ArrayList<>();
         collectBadUnitRefs(var0, var2, unitsDirFor(var1));
         if (!var2.isEmpty()) {
            Vars.ui.showInfoToast("[red]这些单位名找不到: " + String.join("、", var2)
               + "（游戏加载本 mod 会直接报 No unit found）", 6.0F);
         }
      } catch (Throwable ignored) { }
   }

   private static void collectBadUnitRefs(JsonValue var0, List<String> var1, Path var2) {
      if (var0 == null) return;
      try {
         if (var0.isObject()) {
            for (String var3 : new String[]{"spawnUnit", "despawnUnit"}) {
               JsonValue var4 = var0.get(var3);
               if (var4 != null && var4.isString()) {
                  String var5 = var4.asString();
                  if (var5 != null && !var5.trim().isEmpty() && !unitNameOk(var5, var2)) {
                     var1.add(var5);
                  }
               }
            }
         }
         for (JsonValue var6 = var0.child; var6 != null; var6 = var6.next) {
            collectBadUnitRefs(var6, var1, var2);
         }
      } catch (Throwable ignored) { }
   }

   private static JsonValue findEntry(JsonValue var0, String var1, boolean var2) {
      if (var0 == null) {
         return null;
      } else if (var2) {
         if (!var0.isArray()) {
            return null;
         } else {
            for (JsonValue var3 = var0.child; var3 != null; var3 = var3.next) {
               if (var3.isObject() && var1.equals(var3.getString("name", null))) {
                  return var3;
               }
            }

            return null;
         }
      } else {
         return var0.isObject() ? var0.get(var1) : null;
      }
   }

   private static void overlayWeapon(JsonValue var0, AmmoEditorUI.Row var1) {
      if (var1.name != null && !var1.name.getText().trim().isEmpty()) {
         var0.remove("name");
         var0.addChild("name", new JsonValue(var1.name.getText().trim()));
      }

      setFloat(var0, "reload", var1.reload);
      setFloat(var0, "rotateSpeed", var1.rotateSpeed);
      // 10/26 run10（用户指令）：位置 X/Y 直读直写 json 原始值；游玩本地轴语义见 SimPlayTest T23
      // 10/27 F2：x/y 始终写值（空=0），绝不删除——删字段会被引擎回落缺省 (5,0)（EngineProbe 实测）→ 预览≠游玩
      setNum(var0, "x", (double)parseF(var1.wx.getText()));
      setNum(var0, "y", (double)parseF(var1.wy.getText()));
      setFloat(var0, "shootCone", var1.shootCone);
      setFloat(var0, "recoil", var1.recoil);
      setFloat(var0, "inaccuracy", var1.inaccuracy);
      // 10/26 run10：开火点 X/Y 直读直写 json 原始值
      putFloatOrRemove(var0, "shootX", (var1.shootX == null || var1.shootX.trim().isEmpty()) ? "" : String.valueOf(parseF(var1.shootX)));
      putFloatOrRemove(var0, "shootY", (var1.shootY == null || var1.shootY.trim().isEmpty()) ? "" : String.valueOf(parseF(var1.shootY)));
      if (var1.mirror != null) {
         setBool(var0, "mirror", var1.mirror.isChecked());
      }

      // 11/14 自转向：只有勾选才写 "rotate": true，取消勾选就删字段（引擎默认 false），
      // 避免给每个武器都塞一个无意义的 false。
      if (var1.rotateChk != null) {
         if (var1.rotateChk.isChecked()) {
            setBool(var0, "rotate", true);
         } else {
            var0.remove("rotate");
         }
      }

      if (var1.spriteSX != 1.0F) {
         setNum(var0, "spriteScaleX", (double)var1.spriteSX);
      } else {
         var0.remove("spriteScaleX");
      }

      if (var1.spriteSY != 1.0F) {
         setNum(var0, "spriteScaleY", (double)var1.spriteSY);
      } else {
         var0.remove("spriteScaleY");
      }

      if (var1.spriteRot != 0.0F) {
         setNum(var0, "spriteRotation", (double)var1.spriteRot);
         if (var1.spriteRotMigrated) {
            setBool(var0, "spriteRotMigrated", true);
         }
      } else {
         var0.remove("spriteRotation");
         var0.remove("spriteRotMigrated");
      }

      var0.remove("baseRotation");
      // 11/15 兵工厂（纯加法）：勾了这把武器的「兵工厂」开关 → 武器节点写成 ArmoryWeapon
      //   （type + spawnUnit，无 bullet / 无贴图 / 不耗资源，单位一出生就按 reload 帧连续造兵）；
      //   取消勾选则把 type/spawnUnit 撤掉，其余原有 bullet 写法照旧往下执行，一行不少。
      boolean varArmory = isArmoryRow(var1);
      applyArmoryWeaponShape(var0, varArmory, var1.armoryUnit == null ? "" : var1.armoryUnit.getText().trim());
      if (varArmory) {
         // 11/15 补（用户：X 秒生成一个单位）：「生成间隔(秒)」填了就按秒换算成 reload 帧并覆盖；
         //   没填则沿用上面的「制造速率(帧)」框；两个都空就补 60 帧（1 秒 1 台），
         //   绝不让引擎落到 Weapon 默认的 reload=1（那会每帧造一台，看起来「没有建造速率」）。
         if (var1.armorySec != null && !var1.armorySec.getText().trim().isEmpty()) {
            setNum(var0, "reload", (double)armoryReloadFromSeconds(parseF(var1.armorySec.getText())));
         } else if (var0.get("reload") == null) {
            setNum(var0, "reload", (double)armoryReloadFromSeconds(0.0F));
         }
         // 11/15 新增（纯加法）：快捷键字符写进 hotkey 字段（留空就删掉，不塞无意义空串）。
         String varHot = var1.armoryKey == null ? "" : var1.armoryKey.getText().trim();
         if (varHot.isEmpty()) {
            var0.remove("hotkey");
         } else {
            setStr(var0, "hotkey", varHot);
         }
         // 兵工厂优先：若这件武器之前是 FieldWeapon，勾兵工厂后把场参数一并撤掉，避免两个 type 语义打架
         for (String varFk : new String[]{"fieldShape", "fieldSides", "fieldRadius", "fieldRotation",
            "enableShield", "enableHeal", "healPercent", "enableSpeed", "speedBoost",
            "enableStatus", "fieldStatus", "fieldStatusDuration", "fieldStatusTarget", "shieldHealth", "fieldSpecs", "fieldSpecsSet"}) {
            var0.remove(varFk);
         }
         return;
      }

      // 场域（多场）：勾选且至少有一个场 → 武器节点写成 newtest.FieldWeapon 并写 fieldSpecs 数组；
      // 不勾选或场为空 → 只撤掉 type=FieldWeapon / fieldSpecs / 老单场键，原有 bullet 一字不动。
      JsonValue fieldArr = new JsonValue(ValueType.array);
      if (var1.fieldSpecs != null) {
         for (FieldSpec f : var1.fieldSpecs) {
            if (f != null) fieldArr.addChild(new JsonValue(f.encode()));
         }
      }
      boolean varFieldOn = var1.fieldOn && fieldArr.size > 0;
      var0.remove("fieldSpecs");
      if (varFieldOn) {
         setStr(var0, "type", "newtest.FieldWeapon");
         var0.addChild("fieldSpecs", fieldArr);
         setBool(var0, "fieldSpecsSet", true);
      } else {
         var0.remove("fieldSpecsSet");
         if ("newtest.FieldWeapon".equals(var0.getString("type", ""))) {
            var0.remove("type");
         }
      }
      for (String varFk : new String[]{"fieldShape", "fieldSides", "fieldRadius", "fieldRotation",
         "enableShield", "enableHeal", "healPercent", "enableSpeed", "speedBoost",
         "enableStatus", "fieldStatus", "fieldStatusDuration", "fieldStatusTarget", "shieldHealth", "fieldSpecsSet"}) {
         var0.remove(varFk);
      }

      JsonValue var2 = var0.get("bullet");
      if (var2 == null || !var2.isObject()) {
         var2 = new JsonValue(ValueType.object);
         var0.addChild("bullet", var2);
      }
      String var3 = var1.bulletName != null && !var1.bulletName.getText().trim().isEmpty()
         ? var1.bulletName.getText().trim()
         : (var2 != null ? var2.getString("name", "") : "");
      if (!var3.isEmpty()) {
         try {
            Path var4 = ModManager.projectRoot(modRef).resolve("moddata/bullets").resolve(var3 + ".json");
            if (Files.isRegularFile(var4)) {
               String var5 = new String(Files.readAllBytes(var4), StandardCharsets.UTF_8);
               JsonValue var6 = new JsonReader().parse(var5);
               var0.remove("bullet");
               var0.addChild("bullet", var6);
               // 11/25 开关随弹药文件搬进武器节点：弹药文件里的 alwaysContinuous 只是本工具的中转标记
               //   （Weapon 的字段，BulletType 没有）——落进武器节点时改写成 newtest.HoldBeamWeapon，弹药节点不带走。
               if (var6.get("alwaysContinuous") != null) {
                  boolean varFlagOn = var6.getBoolean("alwaysContinuous", false);
                  var6.remove("alwaysContinuous");
                  if (varFlagOn) {
                     applyHoldBeamType(var0);
                  }
               }
            } else if (var1.bulletName != null && !var1.bulletName.getText().trim().isEmpty()) {
               setStr(var2, "name", var3);
            }
         } catch (Exception var7) {
            setStr(var2, "name", var3);
         }
      }

      // 11/4 持续光束修复：continuous 是 Weapon 的字段（写在武器节点，不是弹药节点）。
      // 引擎靠它把存活光束每帧锁回开火点、并压住装填；缺字段就会出现
      // 「光束还在、武器又射一发」与「光束位置不跟开火点」。
      // 字段缺失时按最终弹药类型自动补 true；用户显式写过则原样尊重（打包兜底同规则）。
      if (var0.get("continuous") == null) {
         try {
            Path var8 = modRef == null ? null : ModManager.projectRoot(modRef);
            if (isContinuousBeamBullet(weaponBulletType(var0, var8))) {
               setBool(var0, "continuous", true);
            }
         } catch (Throwable var9) {
         }
      }

      // 11/25 新开关（用户：「持续时间只受单位开火控制」，要求勾上后与弹药寿命没有任何关系）。
      //   落点是武器节点的 type = newtest.HoldBeamWeapon：该类 alwaysContinuous=true（开火期间光束不灭），
      //   并在覆写的 update 里「本帧没有开火命令」时立刻把存活光束收掉，所以时长完全等于开火命令的持续时间，
      //   与弹药 lifetime / optimalLifeFract / fadeTime 全部解耦。
      //   为什么不用引擎的 alwaysContinuous 单开关：Weapon.update 334-338 只在 mount.shoot 时钉时间，
      //   停火后 gen/Bullet.update 1118-1125 会继续把 time 加到 lifetime 才 remove() —— 停火后仍要按寿命淡出。
      //   场域武器（FieldWeapon）无弹体、兵工厂武器（ArmoryWeapon）已提前 return，都不抢这个 type。
      if (var1.alwaysContChk != null) {
         if (var1.alwaysContChk.isChecked()) {
            applyHoldBeamType(var0);
         } else {
            removeHoldBeamType(var0);
         }
         var0.remove("alwaysContinuous");
      }

      // 11/15 兵工厂：工厂武器——从单位生成起持续产兵，不等目标、不需要开火。
      // 靠武器节点 alwaysShooting:true（Weapon.java L70/L309/L355），每 reload 帧造一台单位。
      try {
         Path var10 = modRef == null ? null : ModManager.projectRoot(modRef);
         applyArmoryWeaponFlags(var0, weaponBulletType(var0, var10));
      } catch (Throwable var11) {
      }
   }

   static AmmoEditorUI.BulletValues values(AmmoEditorUI.Row var0) {
      AmmoEditorUI.BulletValues var1 = new AmmoEditorUI.BulletValues();
      var1.type = var0.type == null ? "" : var0.type.getText().trim();
      var1.damage = var0.damage == null ? "" : var0.damage.getText().trim();
      var1.speed = var0.speed == null ? "" : var0.speed.getText().trim();
      var1.lifetime = var0.lifetime == null ? "" : var0.lifetime.getText().trim();
      var1.width = var0.bw == null ? "" : var0.bw.getText().trim();
      var1.height = var0.bh == null ? "" : var0.bh.getText().trim();
      var1.sprite = var0.sprite == null ? "" : var0.sprite.getText().trim();
      var1.hitEffect = var0.hitEffect == null ? "" : var0.hitEffect.getText().trim();
      var1.length = var0.length == null ? "" : var0.length.getText().trim();
      var1.pierce = var0.pierce != null && var0.pierce.isChecked();
      var1.pierceCap = var0.pierceCap == null ? "" : var0.pierceCap.getText().trim();
      var1.splashDamage = var0.splashDamage == null ? "" : var0.splashDamage.getText().trim();
      var1.knockback = var0.knockback == null ? "" : var0.knockback.getText().trim();
      var1.status = var0.status == null ? "" : var0.status.getText().trim();
      var1.statusDuration = var0.statusDuration == null ? "" : var0.statusDuration.getText().trim();
      var1.healPercent = var0.healPercent == null ? "" : var0.healPercent.getText().trim();
      var1.lifesteal = var0.lifesteal == null ? "" : var0.lifesteal.getText().trim();
      var1.healAmount = var0.healAmount == null ? "" : var0.healAmount.getText().trim();
      var1.maxRange = var0.maxRange == null ? "" : var0.maxRange.getText().trim();
      var1.backSprite = var0.backSprite == null ? "" : var0.backSprite.getText().trim();
      var1.shrinkX = var0.shrinkX == null ? "" : var0.shrinkX.getText().trim();
      var1.shrinkY = var0.shrinkY == null ? "" : var0.shrinkY.getText().trim();
      var1.spin = var0.spin == null ? "" : var0.spin.getText().trim();
      var1.rotationOffset = var0.rotationOffset == null ? "" : var0.rotationOffset.getText().trim();
      var1.lengthFalloff = var0.lengthFalloff == null ? "" : var0.lengthFalloff.getText().trim();
      var1.sideLength = var0.sideLength == null ? "" : var0.sideLength.getText().trim();
      var1.sideWidth = var0.sideWidth == null ? "" : var0.sideWidth.getText().trim();
      var1.sideAngle = var0.sideAngle == null ? "" : var0.sideAngle.getText().trim();
      var1.lightningSpacing = var0.lightningSpacing == null ? "" : var0.lightningSpacing.getText().trim();
      var1.lightningDelay = var0.lightningDelay == null ? "" : var0.lightningDelay.getText().trim();
      var1.lightningAngleRand = var0.lightningAngleRand == null ? "" : var0.lightningAngleRand.getText().trim();
      var1.largeHit = var0.largeHit != null && var0.largeHit.isChecked();
      if (var1.params == null) {
         var1.params = new LinkedHashMap<>();
      }

      var1.params.clear();

      for (Entry var3 : var0.params.entrySet()) {
         TextField var4 = (TextField)var3.getValue();
         var1.params.put((String)var3.getKey(), var4 == null ? "" : var4.getText().trim());
      }

      if (var1.paramsBool == null) {
         var1.paramsBool = new LinkedHashMap<>();
      }

      var1.paramsBool.clear();
      var1.boolTouched = new LinkedHashSet<>(var0.boolTouched);

      for (Entry var6 : var0.paramsBool.entrySet()) {
         CheckBox var7 = (CheckBox)var6.getValue();
         var1.paramsBool.put((String)var6.getKey(), var7 != null && var7.isChecked());
      }

      return var1;
   }

   static void overlayBulletValues(JsonValue var0, AmmoEditorUI.BulletValues var1) {
      try {
         // 11/25 alwaysContinuous 是 Weapon 的字段（BulletType 上没有）：任何写进弹药节点的路径都先摘掉这个键，
         //   合法落点只有两处 —— 单位武器节点（overlayWeapon）、单发弹药文件（save 的 shootType 单文件分支，写完再补回）。
         var0.remove("alwaysContinuous");
         if (var0.get("scaleLife") == null) {
            setBool(var0, "scaleLife", true);
         }

         if (var1.type != null && isBeamZeroSpeedType(var1.type)) {
            if (var0.get("despawnHit") == null || var0.get("despawnHit").asBoolean()) {
               setBool(var0, "despawnHit", false);
            }
         } else if (var0.get("despawnHit") == null) {
            setBool(var0, "despawnHit", true);
         }
      } catch (Throwable var7) {
      }

      if (var0 != null && var1 != null) {
         if (var1.type != null && !var1.type.isEmpty()) {
            setStr(var0, "type", var1.type);
         }

         setFloatStr(var0, "damage", var1.damage);
         setFloatStr(var0, "speed", var1.speed);
         if (var1.type != null && isBeamZeroSpeedType(var1.type)) {
            setFloatStr(var0, "speed", "0");
         }

         setFloatStr(var0, "lifetime", var1.lifetime);
         setFloatStr(var0, "width", var1.width);
         setFloatStr(var0, "height", var1.height);
         if (var1.sprite != null && !var1.sprite.isEmpty()) {
            setStr(var0, "sprite", var1.sprite);
         }

         if (var1.hitEffect != null && !var1.hitEffect.isEmpty()) {
            setStr(var0, "hitEffect", var1.hitEffect);
         }

         setFloatStr(var0, "length", var1.length);
         if (touched(var1, "pierce")) {
            setBool(var0, "pierce", var1.pierce);
         }

         setFloatStr(var0, "pierceCap", var1.pierceCap);
         setFloatStr(var0, "splashDamage", var1.splashDamage);
         setFloatStr(var0, "knockback", var1.knockback);
         if (var1.status != null && !var1.status.isEmpty()) {
            setStr(var0, "status", var1.status);
         }

         setFloatStr(var0, "statusDuration", var1.statusDuration);
         setFloatStr(var0, "healPercent", var1.healPercent);
         setFloatStr(var0, "lifesteal", var1.lifesteal);
         setFloatStr(var0, "healAmount", var1.healAmount);
         setFloatStr(var0, "maxRange", var1.maxRange);
         if (var1.backSprite != null && !var1.backSprite.isEmpty()) {
            setStr(var0, "backSprite", var1.backSprite);
         }

         setFloatStr(var0, "shrinkX", var1.shrinkX);
         setFloatStr(var0, "shrinkY", var1.shrinkY);
         setFloatStr(var0, "spin", var1.spin);
         setFloatStr(var0, "rotationOffset", var1.rotationOffset);
         setFloatStr(var0, "lengthFalloff", var1.lengthFalloff);
         setFloatStr(var0, "sideLength", var1.sideLength);
         setFloatStr(var0, "sideWidth", var1.sideWidth);
         setFloatStr(var0, "sideAngle", var1.sideAngle);
         setFloatStr(var0, "lightningSpacing", var1.lightningSpacing);
         setFloatStr(var0, "lightningDelay", var1.lightningDelay);
         setFloatStr(var0, "lightningAngleRand", var1.lightningAngleRand);
         if (touched(var1, "largeHit")) {
            setBool(var0, "largeHit", var1.largeHit);
         }

         try {
            if (var0 != null && var0.isObject()) {
               var0.remove("engineOffset");
            }
         } catch (Throwable var6) {
         }

         if (var1.params != null) {
            for (Entry var3 : var1.params.entrySet()) {
               String var4 = (String)var3.getKey();
               if (var4 != null && !var4.isEmpty()) {
                  String var5 = (String)var3.getValue();
                  if (isBoolKey(var4)) {
                     if (touched(var1, var4)) {
                        setBool(var0, var4, "true".equalsIgnoreCase(var5) || "1".equals(var5));
                     }
                  } else if (isColorsKey(var4)) {
                     if (var5 != null && !var5.trim().isEmpty()) {
                        setColorArray(var0, var4, var5);
                     }
                  } else if (isStrKey(var4)) {
                     if (var5 != null && !var5.trim().isEmpty()) {
                        setStr(var0, var4, var5.trim());
                     }
                  } else {
                     setFloatStr(var0, var4, var5);
                  }
               }
            }
         }

         if (var1.paramsBool != null) {
            for (Entry var9 : var1.paramsBool.entrySet()) {
               if (touched(var1, (String)var9.getKey())) {
                  setBool(var0, (String)var9.getKey(), var9.getValue() != null && (Boolean)var9.getValue());
               }
            }
         }
      }
   }

   static boolean touched(AmmoEditorUI.BulletValues var0, String var1) {
      return var0 != null && var0.boolTouched != null && var0.boolTouched.contains(var1);
   }

   static boolean isBoolKey(String var0) {
      for (String[] var4 : PARAM_SPEC) {
         if (var4[0].equals(var0)) {
            return "b".equals(var4[2]);
         }
      }

      return false;
   }

   static boolean isCompoundKey(String var0) {
      if (var0 == null) {
         return false;
      } else {
         for (String[] var4 : PARAM_SPEC) {
            if (var4[0].equals(var0)) {
               return "o".equals(var4[2]);
            }
         }

         return false;
      }
   }

   static boolean isStrKey(String var0) {
      for (String[] var4 : PARAM_SPEC) {
         if (var4[0].equals(var0)) {
            return "s".equals(var4[2]);
         }
      }

      return false;
   }

   static boolean isColorsKey(String var0) {
      if (var0 == null) {
         return false;
      } else {
         for (String[] var4 : PARAM_SPEC) {
            if (var4[0].equals(var0)) {
               return "c".equals(var4[2]);
            }
         }

         return false;
      }
   }

   static void setColorArray(JsonValue var0, String var1, String var2) {
      if (var0 != null && var1 != null && var2 != null) {
         try {
            JsonValue var3 = var0.get(var1);
            if (var3 != null) {
               var0.remove(var1);
            }

            JsonValue var4 = new JsonValue(ValueType.array);
            String[] var5 = var2.split("[,\\s，]+");

            for (String var9 : var5) {
               String var10 = var9.trim();
               if (!var10.isEmpty()) {
                  var4.addChild(new JsonValue(var10));
               }
            }

            var0.addChild(var1, var4);
         } catch (Throwable var11) {
         }
      }
   }

   private static void setFloatStr(JsonValue var0, String var1, String var2) {
      if (var2 != null && !var2.trim().isEmpty()) {
         try {
            setNum(var0, var1, Double.parseDouble(var2.trim()));
         } catch (Exception var4) {
         }
      }
   }

   private static void overlayBullet(JsonValue var0, AmmoEditorUI.Row var1) {
      overlayBulletValues(var0, values(var1));
   }

   private static JsonValue bulletValue(AmmoEditorUI.Row var0) {
      JsonValue var1 = new JsonValue(ValueType.object);
      overlayBullet(var1, var0);
      return var1;
   }

   private static void setStr(JsonValue var0, String var1, String var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 != null) {
         var3.set(var2);
      } else {
         var0.addChild(var1, new JsonValue(var2));
      }
   }

   /** 12/02 显名用的内容类型：弹药目录 → bullet；其它走 ParamEditorUI 的 content/* 映射。 */
   private static String ammoContentType(Path var0) {
      try {
         String var1 = var0.toString().replace('\\', '/');
         if (var1.contains("/moddata/bullets/")) {
            return "bullet";
         }
         return ParamEditorUI.contentTypeOf(var0);
      } catch (Throwable var2) {
         return null;
      }
   }

   private static void setBool(JsonValue var0, String var1, boolean var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 != null) {
         var3.set(var2);
      } else {
         var0.addChild(var1, new JsonValue(var2));
      }
   }

   private static void addFloat(JsonValue var0, String var1, TextField var2) {
      String var3 = var2.getText().trim();
      if (!var3.isEmpty()) {
         try {
            var0.addChild(var1, new JsonValue(Double.parseDouble(var3)));
         } catch (Exception var5) {
         }
      }
   }

   private static void setFloat(JsonValue var0, String var1, TextField var2) {
      if (var2 != null) {
         String var3 = var2.getText().trim();
         if (!var3.isEmpty()) {
            try {
               setNum(var0, var1, Double.parseDouble(var3));
            } catch (Exception var5) {
            }
         }
      }
   }

   private static void putFloatOrRemove(JsonValue var0, String var1, TextField var2) {
      if (var2 != null) {
         String var3 = var2.getText().trim();
         if (var3.isEmpty()) {
            var0.remove(var1);
         } else {
            try {
               setNum(var0, var1, Double.parseDouble(var3));
            } catch (Exception var5) {
            }
         }
      }
   }

   private static void putFloatOrRemove(JsonValue var0, String var1, String var2) {
      if (var2 != null) {
         String var3 = var2.trim();
         if (var3.isEmpty()) {
            var0.remove(var1);
         } else {
            try {
               setNum(var0, var1, Double.parseDouble(var3));
            } catch (Exception var5) {
            }
         }
      }
   }

   private static void setFloat(JsonValue var0, String var1, String var2) {
      if (var2 != null && !var2.trim().isEmpty()) {
         try {
            setNum(var0, var1, Double.parseDouble(var2.trim()));
         } catch (Exception var4) {
         }
      }
   }

   private static void setNum(JsonValue var0, String var1, double var2) {
      JsonValue var4 = var0.get(var1);
      if (var4 != null) {
         var4.set(var2, null);
      } else {
         var0.addChild(var1, new JsonValue(var2));
      }
   }

   static {
      HashMap var0 = new HashMap();
      var0.put("bomb", new LinkedHashSet<>(Arrays.asList("追踪", "治疗", "粘附", "环形发射", "生成单位", "液滩", "燃烧", "压制")));
      var0.put("empty", new LinkedHashSet<>(Arrays.asList("弹丸外形", "追踪", "治疗", "粘附", "环形发射", "生成单位", "液滩", "燃烧")));
      var0.put("lbolt", new LinkedHashSet<>(Arrays.asList("溅射", "命中分裂", "间隔弹", "液滩", "粘附", "环形发射", "生成单位", "追踪", "治疗")));
      var0.put("artillery", new LinkedHashSet<>(Arrays.asList("追踪", "粘附")));
      var0.put("flak", new LinkedHashSet<>(Arrays.asList("追踪", "粘附", "生成单位")));
      var0.put("missile", new LinkedHashSet<>(Arrays.asList("溅射", "液滩", "粘附", "环形发射")));
      var0.put("point2", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "液滩")));
      var0.put("liquid", new LinkedHashSet<>(Arrays.asList("治疗", "闪电", "粘附", "环形发射", "生成单位", "压制", "穿透")));
      var0.put("sliquid", new LinkedHashSet<>(Arrays.asList("治疗", "闪电", "粘附", "环形发射", "生成单位", "压制", "穿透", "命中分裂", "间隔弹", "尾迹")));
      var0.put("fire", new LinkedHashSet<>(Arrays.asList("治疗", "粘附", "环形发射", "生成单位", "压制", "闪电", "追踪")));
      var0.put("laser", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "命中分裂", "间隔弹", "燃烧")));
      var0.put("continuousLaser", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "命中分裂", "间隔弹", "燃烧")));
      var0.put("continuousFlame", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "命中分裂", "间隔弹", "治疗", "闪电")));
      var0.put("continuous", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "命中分裂", "间隔弹", "燃烧")));
      var0.put("point", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "液滩", "命中分裂", "燃烧", "闪电")));
      var0.put("shrapnel", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "治疗", "闪电", "压制")));
      var0.put("sap", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "闪电", "压制", "燃烧")));
      var0.put("rail", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "治疗", "闪电", "压制")));
      var0.put("lightning", new LinkedHashSet<>(Arrays.asList("尾迹", "追踪", "粘附", "环形发射", "生成单位", "液滩", "治疗", "命中分裂", "间隔弹", "燃烧", "弹丸外形")));
      var0.put("emp", new LinkedHashSet<>(Arrays.asList("追踪", "粘附", "弹丸外形", "尾迹", "液滩")));
      var0.put("multi", new LinkedHashSet<>(Arrays.asList("粘附", "液滩", "治疗")));
      DENY_GROUPS = Collections.unmodifiableMap(var0);
   }

   static class ArcActor extends Image {
      final AmmoEditorUI.PvState st;
      static final float R = 80.0F;
      static TextureRegion arcTex;

      static TextureRegion tex() {
         if (arcTex != null) {
            return arcTex;
         } else {
            Pixmap var0 = new Pixmap(160, 160);

            for (int var1 = 0; var1 < 160; var1++) {
               for (int var2 = 0; var2 < 160; var2++) {
                  float var3 = (float)var2 - 80.0F;
                  float var4 = 79.0F - (float)var1;
                  float var5 = (float)Math.sqrt((double)(var3 * var3 + var4 * var4));
                  float var6 = (float)Math.toDegrees(Math.atan2((double)var4, (double)var3));
                  if (var5 >= 78.0F && var5 <= 82.0F && var6 >= 18.0F && var6 <= 72.0F) {
                     var0.setRaw(var2, var1, Color.rgba8888(0.95F, 0.85F, 0.3F, 0.9F));
                  } else {
                     var0.setRaw(var2, var1, 0);
                  }
               }
            }

            arcTex = new TextureRegion(new Texture(var0));
            return arcTex;
         }
      }

      ArcActor(AmmoEditorUI.PvState var1) {
         super(tex());
         this.st = var1;
         this.setSize(160.0F, 160.0F);
      }

      @Override
      public Element hit(float var1, float var2, boolean var3) {
         if (!var3) {
            return null;
         } else {
            float var4 = var1 - 80.0F;
            float var5 = var2 - 80.0F;
            float var6 = (float)Math.sqrt((double)(var4 * var4 + var5 * var5));
            float var7 = (float)Math.toDegrees(Math.atan2((double)var5, (double)var4));
            return var6 >= 74.0F && var6 <= 86.0F && var7 >= 15.0F && var7 <= 75.0F ? this : null;
         }
      }
   }

   static final class BulletValues {
      String type = "";
      String damage = "";
      String speed = "";
      String lifetime = "";
      String width = "";
      String height = "";
      String sprite = "";
      String hitEffect = "";
      String length = "";
      boolean pierce = false;
      String pierceCap = "";
      String splashDamage = "";
      String knockback = "";
      String status = "";
      String statusDuration = "";
      String healPercent = "";
      String lifesteal = "";
      String healAmount = "";
      String maxRange = "";
      String backSprite = "";
      String shrinkX = "";
      String shrinkY = "";
      String spin = "";
      String rotationOffset = "";
      String lengthFalloff = "";
      String sideLength = "";
      String sideWidth = "";
      String sideAngle = "";
      String lightningSpacing = "";
      String lightningDelay = "";
      String lightningAngleRand = "";
      boolean largeHit = false;
      Map<String, String> params;
      Map<String, Boolean> paramsBool;
      Set<String> boolTouched;
   }

   public static final class PvState {
      AmmoEditorUI.Row row;
      int target = 0;
      float scale = 1.0F;
      // 11/29：武器贴图预览的「收敛/释放」缩放百分比（滑条/视图%共用一个值，重建画布时沿用）
      float viewPct = 100.0F;
      // 11/29：武器贴图编辑这块界面自身的「界面收敛/释放」百分比（30~100，100=原始大小；重建时沿用）
      float areaPct = 100.0F;
      float cw = 640.0F;
      float ch = 500.0F;
      WidgetGroup canvas;
      // 11/29：「界面收敛/释放」用的收缩框（画布放在框内按比例缩放，框尺寸决定整块预览占位）
      WidgetGroup frame;
      Label coordLab;
      float cx = 150.0F;
      float cy = 100.0F;
      Image wImg;
      Image wOutline;
      Image bOutline;
      Image mImg;
      Label fireCross;
      Label fireCrossM;
      Label status;
      Label engineCross;
      Image engineImg;
      TextureRegion wt;
      boolean showFire = true;
      boolean showEngine = false;
      TextButton[] arrowBtns;
      public float scaleX = 1.0F;
      public float scaleY = 1.0F;
      public float rotation = 0.0F;
      public Path texPath;
      boolean rotateMode = false;
      Element[] rotBtns;
      TextButton[] scaleBtns;
      TextField rotFld;
      float facing = 0.0F; // 10/27 F3：预览朝向（0=面右=进图默认 spawn rotation=0，90=朝上，180=朝左，270=朝下）；仅影响预览渲染，不改 json
      TextButton[] facingBtns;
      public int origW = 0, origH = 0;   // 10/27 .orig 贴图尺寸（缓存，烘焙匹配判断用）
      public int bakedW = 0, bakedH = 0; // 10/27 当前 png 烘焙图尺寸（已烘焙=游玩贴图）
      public TextureRegion bakedReg;      // 10/27 烘焙图 region 缓存（已烘焙预览=游玩同图，像素级一致）
      // 11/29：多武器同显 —— 预览画布上「其它武器」的贴图/镜像贴图与各自行参数（选中一门之外全都画出来）
      List<Image> otherImgs;
      List<AmmoEditorUI.Row> otherRows;
      List<Image> otherMirrors;
   }

   private static final class Row {
      TextField name;
      TextField type;
      TextField damage;
      TextField speed;
      TextField lifetime;
      TextField bw;
      TextField bh;
      TextField sprite;
      TextField hitEffect;
      TextField reload;
      // 11/15 兵工厂：这一行的 reload 标题（普通弹丸叫「装填(帧)」，兵工厂叫「制造速率(帧)」）。
      // 存成 Label 引用是为了类型切换后由 rebuildParams 立刻改字，不用重建整行。
      Label reloadLabel;
      TextField rotateSpeed;
      TextField wx;
      TextField wy;
      TextField shootCone;
      TextField recoil;
      TextField inaccuracy;
      TextField top;
      TextField length;
      CheckBox pierce;
      TextField pierceCap;
      TextField splashDamage;
      TextField knockback;
      TextField status;
      TextField statusDuration;
      TextField healPercent;
      TextField lifesteal;
      TextField healAmount;
      TextField maxRange;
      TextField backSprite;
      TextField shrinkX;
      TextField shrinkY;
      TextField spin;
      TextField rotationOffset;
      TextField lengthFalloff;
      TextField sideLength;
      TextField sideWidth;
      TextField sideAngle;
      TextField lightningSpacing;
      TextField lightningDelay;
      TextField lightningAngleRand;
      CheckBox largeHit;
      TextField bulletName;
      boolean isSingle = false;
      String autoName = "";
      Label typeLabel;
      Image topPrev;
      Image spPrev;
      Image hePrev;
      CheckBox mirror;
      // 11/14 自转向（Weapon.rotate）：勾选后炮管独立转向目标（参考核心单位 贝塔 的 small-mount-weapon）
      CheckBox rotateChk;
      /**
       * 11/25 新增开关：持续时间只受控于单位开火命令（引擎字段 mindustry.type.Weapon.alwaysContinuous，
       * 属于**武器节点**，BulletType 上没有这个键）。勾选=开火期间射线常驻，停火才散。
       */
      CheckBox alwaysContChk;
      // 11/15 兵工厂（纯加法）：武器行新增的开关 —— 勾上则这件武器写成 newtest.ArmoryWeapon
      // （无子弹/无贴图/不耗资源，单位一出生就按 reload 帧连续造兵）；不勾则原有武器写法一字不改。
      CheckBox armoryChk;
      /** 兵工厂要制造的单位的短名（= ArmoryWeapon.spawnUnit）。 */
      TextField armoryUnit;
      /** 11/15 补：兵工厂的生成间隔，以「秒」为单位填写（1 秒 = 60 帧）；写盘时换算成武器 reload 帧。 */
      TextField armorySec;
      /**
       * 11/15 新增（纯加法）：兵工厂行右侧的「快捷键」空位，填一个键/一串字符（如 q、stop、!!）。
       * 写进武器 json 的 hotkey 字段：游戏里按下它（桌面，需是单个按键名）或在聊天里发一条
       * **内容完全等于这串字符**的消息（手机版/任意端）→ 暂停本队所有兵工厂的最后出货，再触发一次恢复。
       */
      TextField armoryKey;
      /** 「兵工厂」这一行本身（勾选后仍保留其它原有输入框，不做删减）。 */
      Table armoryGroup;
      // ---- 场域（随身场）：多场 + 每场独立参数；预览统一画在单位主预览上 ----
      boolean fieldOn = false;
      Seq<FieldSpec> fieldSpecs = new Seq<>();
      FieldEditorUI fieldEditor;
      String shootX = "";
      String shootY = "";
      public float spriteSX = 1.0F;
      public float spriteSY = 1.0F;
      public float spriteRot = 0.0F;
      public boolean spriteRotMigrated;
      public TextField sxField;
      public TextField syField;
      public TextField rotField;
      final Map<String, TextField> params = new LinkedHashMap<>();
      final Map<String, CheckBox> paramsBool = new LinkedHashMap<>();
      final Map<String, Table> paramGroups = new LinkedHashMap<>();
      /** 11/26：本行已「展开」的参数分组名（默认空 = 全部收敛，只显示每组标题）。 */
      final Set<String> openGroups = new LinkedHashSet<>();
      final Map<String, String> textInit = new LinkedHashMap<>();
      final Map<String, Boolean> boolInit = new LinkedHashMap<>();
      Set<String> boolTouched = new LinkedHashSet<>();
      Table paramHost;
      Table paramNavBar;
      boolean isWeapons;
      JsonValue jsonRoot;
   }
}

