package newtest;

/**
 * 天气模板 · 雨（引擎 RainWeather 的斜线雨 + 世界亮度）。
 * 数值取自原版 Weathers.rain / RainWeather 的字段默认值（反编译核对），
 * 只多一个 brightness（原版没有该字段；实现走引擎自身的 rules.lighting + ambientLight，和战役昼夜同一段）。
 */
public class WeatherTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "雨 RainWeather";
   }

   @Override
   public String fileName() {
      return "weather.json";
   }

   @Override
   public boolean needsTexture() {
      return false;
   }

   @Override
   public String sampleJson() {
      return "{\n"
         + "  \"type\": \"newtest.ModRainWeather\",\n"
         + "  \"name\": \"天气\",\n"
         + "  \"duration\": 36000,\n"
         + "  \"opacityMultiplier\": 1,\n"
         + "  \"brightness\": 0.8,\n"
         + "  \"attrs\": { \"light\": -0.2, \"water\": 0.2 },\n"
         + "  \"sound\": \"rain\",\n"
         + "  \"soundVol\": 0.25,\n"
         + "  \"soundVolMin\": 0,\n"
         + "  \"xspeed\": 1.5,\n"
         + "  \"yspeed\": 5,\n"
         + "  \"padding\": 16,\n"
         + "  \"density\": 1200,\n"
         + "  \"stroke\": 0.75,\n"
         + "  \"sizeMin\": 8,\n"
         + "  \"sizeMax\": 40,\n"
         + "  \"splashTimeScale\": 22,\n"
         + "  \"liquid\": \"water\",\n"
         + "  \"color\": \"7a95ea\",\n"
         + "  \"status\": \"wet\",\n"
         + "  \"statusAir\": true,\n"
         + "  \"statusGround\": true,\n"
         + "  \"statusDuration\": 120\n"
         + "}\n";
   }
}
