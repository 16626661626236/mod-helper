package newtest;

/**
 * 11/25 用户要求：发射台 = 游戏里真实存在的 <b>Launch Pad</b>（引擎类 mindustry.world.blocks.campaign.LaunchPad，
 * ClassMap.java:513 实证已注册）。type 现写作 "newtest.AscentLaunchPad"（见下「升空动画」一段），
 * 与本工具的运行时类同名解析；与「接收台 LandingPad」是两个独立内容（不同引擎类、不同贴图族、不同参数）。
 *
 * 数值口径：原版 Blocks.java:7486 的 advanced-launch-pad（即当前战役里建造菜单显示的那座 4×4 发射台）：
 *   requirements copper350 / silicon250 / lead300 / titanium200、size 4、itemCapacity 100、
 *   launchTime 1800、hasPower + consumePower(8)、liquidCapacity 40 + consumeLiquid(oil, 0.15)、
 *   drawLiquid=oil。health 未覆写 ⇒ Block.init 的 size²×40 = 640。
 * <p>
 * 11/25 追加「发射物升空动画」三项可编辑，并且 <b>这三项同时承包降落动画</b>
 * （用户口径：「发射台的此动画编辑，承包升空和降落动画」，升空 / 降落本就是同一套东西的两半）：
 *  1) 发射物贴图 = 贴图页里的 &lt;name&gt;-pod（BlockSpriteGroups.LAUNCH_PAD 第一条），改它即改飞行体；
 *     降落时接收台也从这里取吊舱贴图（TransferLandingPad.descentPod()），两边同一个吊舱；
 *  2) 火焰颜色 = json flameColor（默认 ffbb64，替代原版写死的 Pal.engine）——升空尾焰与降落推进光共用；
 *  3) 烟效颜色 = json smokeColor（默认 7f7f7f，替代原版 Fx.rocketSmoke 里的 Color.gray）——升空烟与
 *     降落冷却蒸汽共用（降落侧的蒸汽按这个颜色重新上色，见 TransferLandingPad 的 descentSteam）。
 * 因此接收台参数页不再有动画颜色项：改发射台一次，升空 + 降落同时变。
 * 实现方式：升空由 AscentLaunchPad / AscentPayload 逐行照抄原版后换色；降落由 TransferLandingPad 在
 * init() 里把这三项从发射台抄过去后自绘。其余字段与原版 advanced-launch-pad 一致（详见各类注释）。
 *
 * 引擎事实（CFR 反编译 _game_src/mindustry/world/blocks/campaign/LaunchPad.java）：
 *  · 构造器 hasItems / solid / update / configurable = true，flags = [launchPad]，acceptMultipleItems 默认 false；
 *  · 装满才算发射：updateTile 里 items.total() >= itemCapacity 且 launchCounter >= launchTime 才 consume + 发射；
 *  · 贴图槽位全部由 ContentRegions.loadRegions 按【文件名】加载，不写进 json：
 *      &lt;name&gt;（主体） / &lt;name&gt;-pod（吊舱，缺失回退 launchpod） / &lt;name&gt;-light（进度灯，缺失不画）
 *      / &lt;name&gt;-preview（图标，缺失回退 &lt;name&gt;）——见 BlockSpriteGroups.LAUNCH_PAD；
 *  · 物品真正「打到目标区块」只在战役（Vars.state.isCampaign() && 同队 && 有 destination）成立，
 *    自定义/沙盒里照旧发射、物品不进账（LaunchPayload.remove 的战役闸，原版行为，本工具不改引擎语义）。
 */
public class LaunchPadTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "发射台 Launch Pad";
   }

   @Override
   public String fileName() {
      return "launch-pad.json";
   }

   @Override
   public String vanillaRegion() {
      return "advanced-launch-pad";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.AscentLaunchPad\",\n"
         + "  \"name\": \"发射台\",\n"
         + "  \"size\": 4,\n"
         + "  \"health\": 640,\n"
         + "  \"itemCapacity\": 100,\n"
         + "  \"launchTime\": 1800,\n"
         + "  \"acceptMultipleItems\": false,\n"
         + "  \"lightColor\": \"eab678\",\n"
         + "  \"lightStep\": 1,\n"
         + "  \"lightSteps\": 3,\n"
         + "  \"flameColor\": \"ffbb64\",\n"
         + "  \"smokeColor\": \"7f7f7f\",\n"
         + "  \"liquidPad\": 2,\n"
         + "  \"drawLiquid\": \"oil\",\n"
         + "  \"liquidCapacity\": 40,\n"
         + "  \"launchSound\": \"padLaunch\",\n"
         + "  \"launchSoundPitchRand\": 0.1,\n"
         + "  \"hasItems\": true,\n"
         + "  \"hasPower\": true,\n"
         + "  \"update\": true,\n"
         + "  \"solid\": true,\n"
         + "  \"consumes\": {\n"
         + "    \"power\": 8,\n"
         + "    \"liquids\": [\n"
         + "      { \"liquid\": \"oil\", \"amount\": 0.15 }\n"
         + "    ]\n"
         + "  },\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"copper\", \"amount\": 350 },\n"
         + "    { \"item\": \"silicon\", \"amount\": 250 },\n"
         + "    { \"item\": \"lead\", \"amount\": 300 },\n"
         + "    { \"item\": \"titanium\", \"amount\": 200 }\n"
         + "  ],\n"
         + "  \"category\": \"effect\",\n"
         + "  \"research\": \"advanced-launch-pad\"\n"
         + "}\n";
   }
}
