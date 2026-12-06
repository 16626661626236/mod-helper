package newtest;

/**
 * 11/25 用户要求：接收台 = 游戏里真实存在的 <b>Landing Pad</b>（引擎类 mindustry.world.blocks.campaign.LandingPad，
 * json type "LandingPad"，ClassMap.java:511 实证已注册）。
 * 与「发射台 LaunchPad」是两个独立内容：不同引擎类、不同贴图族、不同参数，玩法上互不链接；
 * 唯一牵连是 11/25 判定「动画一套两用」：降落动画的三项视觉参数取自发射台（见下方 11/25 追加）。
 *
 * 数值口径：原版 Blocks.java:7499 的 landing-pad：
 *   size 4、itemCapacity 100、liquidCapacity 3000、consumeLiquidAmount 1500（每次降落耗水 1500）、
 *   coolingEffect = RadialEffect(Fx.steamCoolSmoke, 4, 90, 9.5, 180)、requirements copper200 / graphite100 / titanium100；
 *   health 未覆写 ⇒ size²×40 = 640。arrivalDuration / cooldownTime 原版未覆写 ⇒ 字段默认 150 / 150。
 * <p>
 * 11/25 追加「物品传出效率」：原版接收台落地后靠 Building.dumpAccumulate 外送，一帧 1 件 ≈ 60 物品/秒，
 * 且没有任何可调字段（所以原版没有这项参数）。这里改走工具运行时类 newtest.TransferLandingPad
 * （按 transferSpeed 限速），type 因此写成 "newtest.TransferLandingPad"；
 * 默认 transferSpeed = 10 物品/秒 = 原版钛传送带，其余字段与原版 landing-pad 完全一致。
 * <p>
 * 11/25 追加「降落动画」：这是 mod 自己的一套动作（原版没有），参数也归接收台自己
 * （用户口径「哪个发射接收哪个」）：flameColor / smokeColor / 本体 -pod 各写各的，<b>不再</b>从发射台同步。
 * 引擎事实（LandingPadBuild.draw，_game_src/.../campaign/LandingPad.java:213~255）只用来确认原本什么都没得调：
 *   · 贴图 podRegion、火焰 Draw.color(Pal.engine) + Fill.light + 4 片 Drawf.tri、
 *     烟效 coolingEffect（原版为 RadialEffect(steamCoolSmoke,…)，内部 Draw.color(Pal.water, Color.lightGray, fin)）。
 * 落货 / 扣液 / produced / handleItemImport / landEffect / landSound 全部沿用原版，动画改动不碰玩法。
 * <p>
 * 引擎事实（CFR 反编译 _game_src/mindustry/world/blocks/campaign/LandingPad.java）：
 *  · 构造器 hasItems / hasLiquids / solid / update / configurable = true、acceptsItems=false、canOverdrive=false、
 *    emitLight=true、lightRadius=90、consumes 由 init() 按 consumeLiquid + consumeLiquidAmount 现场创建
 *    ⇒ json 只给这两个字段，不写 consumes（写成 ConsumeLiquids 会与 init 的那条重复扣液）；
 *  · 配置项是【物品】：config(item) 后按 arrivalDuration 播降落动画（同时按 consumeLiquidAmount 扣液），
 *    落地把 itemCapacity 件该物品塞进方块，然后按上面的传出效率外送给相邻方块/传送带；
 *  · 贴图槽位：&lt;name&gt;（主体） + &lt;name&gt;-pod（吊舱，缺失回退 advanced-launch-pad-pod），
 *    见 BlockSpriteGroups.LANDING_PAD；
 *  · 战役里靠 rules.sector.info.importCooldownTimers 决定何时落货；isFake()（非战役/非默认队）时自行落地，
 *    即自定义游戏里配了物品就会周期性落货——原版行为，本工具不做改动。
 *
 * coolingEffect 用原版同名 Fx（引擎 Effect 字段接受字符串 = Fx 静态字段名）；
 * 原版是让人看不出是「放射状喷 4 股」的 RadialEffect 包装，这里按单股同名特效给出可编辑的简单写法。
 */
public class LandingPadTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "接收台 Landing Pad";
   }

   @Override
   public String fileName() {
      return "landing-pad.json";
   }

   @Override
   public String vanillaRegion() {
      return "landing-pad";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.TransferLandingPad\",\n"
         + "  \"name\": \"接收台\",\n"
         + "  \"size\": 4,\n"
         + "  \"health\": 640,\n"
         + "  \"itemCapacity\": 100,\n"
         + "  \"transferSpeed\": 10,\n"
         + "  \"flameColor\": \"ffbb64\",\n"
         + "  \"smokeColor\": \"bfbfbf\",\n"
         + "  \"arrivalDuration\": 150,\n"
         + "  \"cooldownTime\": 150,\n"
         + "  \"consumeLiquidAmount\": 1500,\n"
         + "  \"consumeLiquid\": \"water\",\n"
         + "  \"liquidCapacity\": 3000,\n"
         + "  \"liquidPad\": 2,\n"
         + "  \"coolingEffect\": \"steamCoolSmoke\",\n"
         + "  \"coolingEffectChance\": 0.2,\n"
         + "  \"landEffect\": \"podLandShockwave\",\n"
         + "  \"landSound\": \"padLand\",\n"
         + "  \"landSoundVolume\": 0.75,\n"
         + "  \"emitLight\": true,\n"
         + "  \"lightRadius\": 90,\n"
         + "  \"hasItems\": true,\n"
         + "  \"update\": true,\n"
         + "  \"solid\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"copper\", \"amount\": 200 },\n"
         + "    { \"item\": \"graphite\", \"amount\": 100 },\n"
         + "    { \"item\": \"titanium\", \"amount\": 100 }\n"
         + "  ],\n"
         + "  \"category\": \"effect\",\n"
         + "  \"research\": \"landing-pad\"\n"
         + "}\n";
   }
}
