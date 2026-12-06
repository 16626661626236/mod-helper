package newtest;

public class StaticWallTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "自然石墙 StaticWall";
   }

   @Override
   public String fileName() {
      return "staticwall.json";
   }


   /** 原版石墙第一张 stone-wall1（图集里没有无编号的 stone-wall；实测 stone-wall1/2 32×32，-large 64×64）。 */
   @Override
   public String vanillaRegion() {
      return "stone-wall1";
   }

   @Override
   public String spriteSubDir() {
      return "blocks";
   }

   /** 新建即生成两张变体瓦片 &lt;名字&gt;1..2 + 图标（原版 stone-wall1/2 正好两张）。 */
   @Override
   public boolean autoGenerateVariantTex() {
      return true;
   }

   /**
    * autotile 关掉的引擎理由（StaticWall loadRegions 实证）：autotile=true 会走 TileBitmask.load(name)
    * 要 &lt;name&gt;-0..-46 共 47 帧，另外 ContentRegions 还会找 &lt;name&gt;-large（64×64 大图），
    * 三条路径都要成套贴图，单靠变体图补不出来。故改成 variants=2 的「&lt;名字&gt;1..2」平铺路径。
    */
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"StaticWall\",\n  \"name\": \"自然石墙\",\n  \"variants\": 2,\n  \"size\": 1,\n  \"autotile\": false,\n  \"autotileMidVariants\": 1,\n  \"solid\": true,\n  \"breakable\": true,\n  \"destructible\": true,\n  \"hasShadow\": false,\n  \"update\": false,\n  \"targetable\": false,\n  \"playerUnmineable\": false,\n  \"breakEffect\": \"breakProp\",\n  \"placeableOn\": true,\n  \"placeableLiquid\": true,\n  \"useColor\": false\n}\n";
   }
}
