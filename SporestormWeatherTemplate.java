package newtest;

/**
 * 天气模板 · 孢子暴（紫色粒子 + 噪声 + 孢子环境属性 + 孢子减速状态，数值取自原版 Weathers.sporestorm）。
 */
public class SporestormWeatherTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "孢子暴 ParticleWeather";
   }

   @Override
   public String fileName() {
      return "sporestorm.json";
   }

   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.ModWeather\",\n"
         + "  \"name\": \"孢子暴\",\n"
         + "  \"duration\": 25200,\n"
         + "  \"opacityMultiplier\": 0.5,\n"
         + "  \"brightness\": 0.85,\n"
         + "  \"attrs\": { \"light\": -0.15, \"spores\": 1 },\n"
         + "  \"sound\": \"wind\",\n"
         + "  \"soundVol\": 0.7,\n"
         + "  \"particleRegion\": \"circle-small\",\n"
         + "  \"color\": \"7457ce\",\n"
         + "  \"noiseColor\": \"7457ce\",\n"
         + "  \"drawNoise\": true,\n"
         + "  \"noisePath\": \"noiseAlpha\",\n"
         + "  \"useWindVector\": true,\n"
         + "  \"sizeMin\": 2.5,\n"
         + "  \"sizeMax\": 5,\n"
         + "  \"minAlpha\": 0.1,\n"
         + "  \"maxAlpha\": 0.8,\n"
         + "  \"density\": 2000,\n"
         + "  \"baseSpeed\": 4.3,\n"
         + "  \"force\": 0.1,\n"
         + "  \"drawParticles\": true,\n"
         + "  \"status\": \"spore-slowed\",\n"
         + "  \"statusAir\": true,\n"
         + "  \"statusGround\": false,\n"
         + "  \"statusDuration\": 120\n"
         + "}\n";
   }
}
