package newtest;

/**
 * 11/13 经济系列（用户要求）：导管交叉器 = 原版 liquid-junction（引擎类 LiquidJunction，extends LiquidBlock）。
 *
 * 与物品侧「交叉器」(JunctionTemplate → junction) 一一平行：1×1、让两条垂直的导管互不干扰地穿过。
 *
 * 引擎事实（CFR 反编译 Mindustry.jar v160.5）：
 *  - LiquidJunction 构造器默认：floating=true、destructible=true、update=false、drawCached=true、
 *    drawDynamic=false；LiquidBlock 构造器给的 solid=true 被原版覆写为 false（Blocks.liquidJunction）。
 *  - LiquidJunctionBuild.draw 只画 region（单张主体图，没有 -bottom/-top 槽位参与绘制）；
 *    getLiquidDestination 把液体沿「来源→自己→对面」方向接力传下去，本体不存液
 *    （setStats/setBars 主动移除了 liquidCapacity 相关条目，故模板不写 liquidCapacity）。
 *  - 原版 liquid-junction 实测（Blocks.java）：requirements graphite×4 + metaglass×8、solid=false；
 *    health 未覆写 ⇒ 40（1×1）。liquidCapacity 未设（-1）。
 *  - category 必须是 liquid（写成 distribution 会跑到「传送带」页签）。
 */
public class LiquidJunctionTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "导管交叉器 Liquid Junction";
   }

   @Override
   public String fileName() {
      return "liquid-junction.json";
   }

   @Override
   public String vanillaRegion() {
      return "liquid-junction";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"LiquidJunction\",\n  \"name\": \"导管交叉器\",\n  \"size\": 1,\n"
         + "  \"solid\": false,\n  \"floating\": true,\n  \"destructible\": true,\n"
         + "  \"update\": false,\n  \"drawCached\": true,\n  \"drawDynamic\": false,\n"
         + "  \"rotate\": false,\n"
         + "  \"health\": 40,\n  \"armor\": 0,\n  \"buildCostMultiplier\": 1.0,\n"
         + "  \"requirements\": [\n"
         + "    { \"item\": \"graphite\", \"amount\": 4 },\n"
         + "    { \"item\": \"metaglass\", \"amount\": 8 }\n"
         + "  ],\n  \"category\": \"liquid\",\n  \"research\": \"liquid-junction\"\n}\n";
   }
}
