package newtest;

/**
 * 天气模板 · 雾（纯噪声滤镜：不画粒子，只铺 fog 噪声层；数值取自原版 Weathers.fog）。
 * noisePath = "fog" 是原版雾用的噪声贴图（引擎从 sprites/fog.png 取图），
 * noiseLayers 多层叠加才有「雾团滚动」的层次。
 */
public class FogWeatherTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "雾 ParticleWeather";
   }

   @Override
   public String fileName() {
      return "fog.json";
   }

   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.ModWeather\",\n"
         + "  \"name\": \"雾\",\n"
         + "  \"duration\": 54000,\n"
         + "  \"opacityMultiplier\": 0.47,\n"
         + "  \"brightness\": 0.7,\n"
         + "  \"attrs\": { \"light\": -0.3, \"water\": 0.05 },\n"
         + "  \"particleRegion\": \"particle\",\n"
         + "  \"color\": \"666666\",\n"
         + "  \"noiseColor\": \"666666\",\n"
         + "  \"noisePath\": \"fog\",\n"
         + "  \"noiseScale\": 1100,\n"
         + "  \"noiseLayers\": 3,\n"
         + "  \"noiseLayerSpeedM\": 2,\n"
         + "  \"noiseLayerAlphaM\": 0.7,\n"
         + "  \"noiseLayerSclM\": 0.6,\n"
         + "  \"noiseLayerColorM\": 1,\n"
         + "  \"drawNoise\": true,\n"
         + "  \"drawParticles\": false,\n"
         + "  \"useWindVector\": false,\n"
         + "  \"xspeed\": 1,\n"
         + "  \"yspeed\": 0.01,\n"
         + "  \"baseSpeed\": 0.05\n"
         + "}\n";
   }
}
