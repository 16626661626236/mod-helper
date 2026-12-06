package newtest;

/**
 * 天气模板 · 沙暴（粒子 + 噪声 + 风向，数值取自原版 Weathers.sandstorm）。
 */
public class SandstormWeatherTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "沙暴 ParticleWeather";
   }

   @Override
   public String fileName() {
      return "sandstorm.json";
   }

   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.ModWeather\",\n"
         + "  \"name\": \"沙暴\",\n"
         + "  \"duration\": 25200,\n"
         + "  \"opacityMultiplier\": 0.35,\n"
         + "  \"brightness\": 0.9,\n"
         + "  \"attrs\": { \"light\": -0.1, \"water\": -0.1 },\n"
         + "  \"sound\": \"wind\",\n"
         + "  \"soundVol\": 0.8,\n"
         + "  \"particleRegion\": \"particle\",\n"
         + "  \"color\": \"f7cba4\",\n"
         + "  \"noiseColor\": \"f7cba4\",\n"
         + "  \"drawNoise\": true,\n"
         + "  \"noisePath\": \"noiseAlpha\",\n"
         + "  \"noiseScale\": 2000,\n"
         + "  \"useWindVector\": true,\n"
         + "  \"sizeMin\": 70,\n"
         + "  \"sizeMax\": 140,\n"
         + "  \"minAlpha\": 0,\n"
         + "  \"maxAlpha\": 0.2,\n"
         + "  \"density\": 1500,\n"
         + "  \"baseSpeed\": 5.4,\n"
         + "  \"force\": 0.1,\n"
         + "  \"drawParticles\": true\n"
         + "}\n";
   }
}
