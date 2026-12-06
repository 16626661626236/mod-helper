package newtest;

/**
 * 11/18 用户要求：水泵（Pump）内容模板。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5 mindustry/world/blocks/production/Pump.java + Blocks.java）：
 *  - Pump 构造器：group=BlockGroup.liquids、floating=true、envEnabled=1；drawer = DrawMulti(DrawDefault, DrawPumpLiquid)；
 *  - 泵哪条液体【不是 json 字段】：PumpBuild.onProximityUpdate 把脚下地板的 floor().liquidDrop 当产出
 *    （canPump = tile.floor().liquidDrop != null），所以水泵必须放在水上/含液地面上才工作；
 *  - 产量公式：updateTile 每次加入 amount * pumpAmount * edelta()，amount = 覆盖格子的 floor.liquidMultiplier 之和；
 *    面板上的「泵送速度」= 60 * pumpAmount * size * size /秒（setStats）；
 *  - consumeTime / warmupSpeed 只在 consumes（电力）存在时才有意义（consTimer 满 consumeTime 才 consume() 一次）；
 *  - DrawPumpLiquid.load() = Core.atlas.find(name + "-liquid")，draw() 不判 found() ⇒
 *    缺 <name>-liquid.png 时会直接画 atlas 的 error 贴图（红白块），故水泵必须带液体填充层贴图。
 *    （该槽位已登记在 BlockSpriteGroups：新建/打开内容时按原版 mechanical-pump-liquid 自动补齐。）
 *  - 原版 mechanical-pump（Blocks.java 实测）：size=1（默认）、pumpAmount=0.11666667、liquidCapacity=20、
 *    health 未覆写 ⇒ 40×(1×1)=40；requirements = copper×15 + metaglass×10、category=liquid。
 *
 * 本模板取原版【机械泵 mechanical-pump】参数（1×1、不耗电）；需要耗电的回转泵/脉冲泵，
 * 在「消耗」区加 power 后把 pumpAmount / liquidCapacity 调大即可（同一引擎类）。
 */
public class PumpTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "水泵 Pump";
   }

   @Override
   public String fileName() {
      return "pump.json";
   }

   @Override
   public String vanillaRegion() {
      return "mechanical-pump";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  // 水泵 = 把脚下地板里的液体泵出来（产出液体不是 json 字段，由地形 floor.liquidDrop 决定）：\n"
         + "  //   · 只能建在含液地面（水/石油/熔渣…）上，否则 canPump=false、液体层不亮、不产出；\n"
         + "  //   · 面板「泵送速度」= 60 × pumpAmount × 占地格数（原版机械泵 1×1、0.11666667 ⇒ 7 液体/秒）；\n"
         + "  //   · 补上 consumes.power 就是电力泵（回转泵/脉冲泵同理，只改数值）。\n"
         + "  \"type\": \"Pump\",\n"
         + "  \"name\": \"水泵\",\n"
         + "  \"size\": 1,\n"
         + "  \"health\": 40,\n"
         + "  \"pumpAmount\": 0.11666667,\n"
         + "  \"consumeTime\": 300,\n"
         + "  \"liquidCapacity\": 20,\n"
         + "  \"warmupSpeed\": 0.019,\n"
         + "  \"floating\": true,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"copper\", \"amount\": 15 },\n"
         + "    { \"item\": \"metaglass\", \"amount\": 10 }\n"
         + "  ],\n"
         + "  \"category\": \"liquid\",\n"
         + "  \"research\": \"mechanical-pump\"\n"
         + "}\n";
   }
}
