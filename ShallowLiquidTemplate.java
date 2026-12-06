package newtest;

public class ShallowLiquidTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "水 Water";
   }

   @Override
   public String fileName() {
      return "shallowliquid.json";
   }


   /** 图集里没有名为 water 的图（实测水面只有 shallow-water，32×32）；这个名字只作「导入原版」类操作的参照。 */
   @Override
   public String vanillaRegion() {
      return "shallow-water";
   }

   // 水面同样走地板缓存绘制（cacheLayer=water 也由 FloorRenderer 烘焙），贴图必须在 environment 页：
   // Mods.getPage() 只有路径含 "sprites/blocks/environment" 才给 PageType.environment，
   // 放 sprites/blocks/ 会落到 main 页，FloorRenderBatch 判 texture 不同 → 画成 env-error（Wrong texture folder）。
   @Override
   public String spriteSubDir() {
      return "blocks/environment";
   }

   // 水面类方块的外观由「颜色生成的贴图」表现（引擎只画贴图、不认 json 的 color），
   // 所以这里不复制原版贴图（needsTexture=false = 不走 genSampleTex），改走颜色生成 <name>1..N 瓦片。
   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public boolean autoGenerateWaterTex() {
      return true;
   }

   // 注意：json 里【不写】color —— Floor 类没有 color 字段（TemplateCheck 会报 [X]，游戏也会静默忽略）。
   // 主色是「工具侧元数据」：用户在主色行选了颜色才写进 json，随后按它生成 <name>1..N 水面贴图
   // （见 autoGenerateWaterTex）；没写时按原版水色（Liquids.water）生成。
   //
   // 11/14 水陆「相容性」根因：**不能写 blendGroup**（以前写的是 "sand-floor"）。
   // 引擎 Floor.createIcons（CFR 反编译实证）：
   //     if (this.blendGroup != this) return;              ← 不是自成一组就直接放弃生成岸线
   //     if (Core.atlas.has(name + "-edge")) return;
   //     result = Color.muli(edge-stencil, 自己的瓦片)     ← 岸线柔边 = 通用模板 × 自己的水色
   // 同时 Floor.edges() 返回的是 blendGroup.asFloor().edges —— 指到 sand-floor 就等于「用沙子的岸线」。
   // 结果：水面没有自己的柔边、水陆交界是硬切/借来的脏边。原版液体（pooled-cryofluid / shallow-water）都是自成一组。
   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"floor\",\n  \"name\": \"水\",\n  \"isLiquid\": true,\n  \"shallow\": true,\n  \"liquidDrop\": \"water\",\n  \"speedMultiplier\": 0.9,\n  \"dragMultiplier\": 1.0,\n  \"drownTime\": 60.0,\n  \"statusDuration\": 60.0,\n  \"liquidMultiplier\": 1.0,\n  \"variants\": 2,\n  \"cacheLayer\": \"water\",\n  \"supportsOverlay\": true,\n  \"allowCorePlacement\": false\n}\n";
   }
}
