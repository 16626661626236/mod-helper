package newtest;

public class FloorTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "自然地面 Floor";
   }

   @Override
   public String fileName() {
      return "floor.json";
   }


   /**
    * 原版区域名取「族内第一张」stone1：图集里【没有】名为 stone 的图（实测只有 stone1/2/3，均 32×32），
    * 写 "stone" 会取不到图 → 退回 32×32 白框（这是旧模板「地面无图」的根因之一）。
    */
   @Override
   public String vanillaRegion() {
      return "stone1";
   }

   /**
    * 贴图必须落在 sprites/blocks/environment/：引擎 mindustry/mod/Mods.getPage() 按路径判定图集页
    * （path 含 "sprites/blocks/environment" → PageType.environment，否则 PageType.main），
    * 而 mindustry/graphics/FloorRenderer$FloorRenderBatch.draw() 有一条硬规则：
    * 地板缓存只接受与 grass1 同页的 region，否则整块替换成 env-error（32×32 白底「Wrong texture folder」）。
    * 原版地板 stone1/grass1/shallow-water 都在 environment 页（sprites4.png），此处必须对齐。
    */
   @Override
   public String spriteSubDir() {
      return "blocks/environment";
   }

   /** 新建即生成三张变体瓦片 &lt;名字&gt;1..3 + 图标（原版 stone1..3 正好三张）。 */
   @Override
   public boolean autoGenerateVariantTex() {
      return true;
   }

   /**
    * 与旧模板的两处差别都由引擎事实逼出来，不是偏好：
    *  · autotile=true 时 Floor.load() 走 TileBitmask.load(name)，要 &lt;name&gt;-0..-46 共 47 张，还会强制 variants=0
    *    ——单张图糊不过去，故关掉（autotile=false）；
    *  · tilingVariants&gt;0 时走 &lt;name&gt;-tile1..N 并切成 8px 图块，同样成套贴图，故关掉（=0）；
    *  只留 variants=3 这条「&lt;名字&gt;1..3」路径，工具按原版石地三张自动生成，进图与地图编辑器都有图。
    */
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"floor\",\n  \"name\": \"示例地面\",\n  \"variants\": 3,\n  \"speedMultiplier\": 1.0,\n  \"dragMultiplier\": 1.0,\n  \"damageTaken\": 0.0,\n  \"drownTime\": 25.0,\n  \"status\": \"none\",\n  \"statusDuration\": 60.0,\n  \"liquidDrop\": \"water\",\n  \"liquidMultiplier\": 1.0,\n  \"isLiquid\": false,\n  \"shallow\": false,\n  \"blendGroup\": \"stone\",\n  \"oreDefault\": false,\n  \"oreScale\": 6.0,\n  \"oreThreshold\": 0.75,\n  \"supportsOverlay\": true,\n  \"wallOre\": false,\n  \"tilingVariants\": 0,\n  \"autotile\": false,\n  \"canShadow\": true\n}\n";
   }
}
