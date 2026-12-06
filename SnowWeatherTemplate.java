package newtest;

/**
 * 天气模板 · 雪（粒子贴图下落 + 环境光压暗），数值取自原版 Weathers.snowing。
 */
public class SnowWeatherTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "雪 ParticleWeather";
   }

   @Override
   public String fileName() {
      return "snow.json";
   }

   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.ModWeather\",\n"
         + "  \"name\": \"雪\",\n"
         + "  \"duration\": 36000,\n"
         + "  \"opacityMultiplier\": 1,\n"
         + "  \"brightness\": 0.85,\n"
         + "  \"attrs\": { \"light\": -0.15 },\n"
         + "  \"sound\": \"windHowl\",\n"
         + "  \"soundVol\": 0,\n"
         + "  \"soundVolMin\": 0.02,\n"
         + "  \"soundVolOscMag\": 1.5,\n"
         + "  \"soundVolOscScl\": 1100,\n"
         + "  \"particleRegion\": \"particle\",\n"
         + "  \"color\": \"ffffff\",\n"
         + "  \"xspeed\": 0.25,\n"
         + "  \"yspeed\": -2,\n"
         + "  \"sizeMin\": 2.6,\n"
         + "  \"sizeMax\": 13,\n"
         + "  \"density\": 1200,\n"
         + "  \"drawParticles\": true,\n"
         + "  \"drawNoise\": false\n"
         + "}\n";
   }
}
