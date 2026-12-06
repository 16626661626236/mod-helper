package newtest;

/**
 * 天气模板 · 悬浮微粒（几乎不动的小颗粒 + 风向，数值取自原版 Weathers.suspendParticles）。
 */
public class SuspendWeatherTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "悬浮微粒 ParticleWeather";
   }

   @Override
   public String fileName() {
      return "suspend-particles.json";
   }

   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.ModWeather\",\n"
         + "  \"name\": \"悬浮微粒\",\n"
         + "  \"duration\": 36000,\n"
         + "  \"opacityMultiplier\": 1,\n"
         + "  \"brightness\": 1,\n"
         + "  \"sound\": \"wind\",\n"
         + "  \"soundVol\": 0,\n"
         + "  \"particleRegion\": \"particle\",\n"
         + "  \"color\": \"a7c1fa\",\n"
         + "  \"noiseColor\": \"a7c1fa\",\n"
         + "  \"useWindVector\": true,\n"
         + "  \"sizeMin\": 1.4,\n"
         + "  \"sizeMax\": 4,\n"
         + "  \"minAlpha\": 0.5,\n"
         + "  \"maxAlpha\": 1,\n"
         + "  \"density\": 10000,\n"
         + "  \"baseSpeed\": 0.03,\n"
         + "  \"drawParticles\": true\n"
         + "}\n";
   }
}
