package newtest;

/**
 * 天气模板 · 孢子雪（用户要的组合天气：雪粒子下落 + 孢子色 + 孢子环境属性 + 孢子减速）。
 * 原版没有这个天气，由「雪（Weathers.snowing）」与「孢子暴（Weathers.sporestorm）」的参数组合而成，
 * 所有字段都是引擎真实字段（ParticleWeather + Weather）。
 */
public class SporeSnowWeatherTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "孢子雪 ParticleWeather";
   }

   @Override
   public String fileName() {
      return "spore-snow.json";
   }

   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.ModWeather\",\n"
         + "  \"name\": \"孢子雪\",\n"
         + "  \"duration\": 28800,\n"
         + "  \"opacityMultiplier\": 0.9,\n"
         + "  \"brightness\": 0.85,\n"
         + "  \"attrs\": { \"light\": -0.2, \"spores\": 0.3 },\n"
         + "  \"sound\": \"windHowl\",\n"
         + "  \"soundVol\": 0.1,\n"
         + "  \"soundVolMin\": 0.02,\n"
         + "  \"particleRegion\": \"particle\",\n"
         + "  \"color\": \"b98cff\",\n"
         + "  \"noiseColor\": \"a57ae8\",\n"
         + "  \"drawNoise\": true,\n"
         + "  \"noisePath\": \"noiseAlpha\",\n"
         + "  \"noiseScale\": 900,\n"
         + "  \"xspeed\": 0.25,\n"
         + "  \"yspeed\": -2,\n"
         + "  \"sizeMin\": 2.6,\n"
         + "  \"sizeMax\": 13,\n"
         + "  \"density\": 1200,\n"
         + "  \"minAlpha\": 0.5,\n"
         + "  \"maxAlpha\": 1,\n"
         + "  \"drawParticles\": true,\n"
         + "  \"status\": \"spore-slowed\",\n"
         + "  \"statusAir\": true,\n"
         + "  \"statusGround\": false,\n"
         + "  \"statusDuration\": 90\n"
         + "}\n";
   }
}
