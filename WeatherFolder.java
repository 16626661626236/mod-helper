package newtest;

/**
 * 天气文件夹（content/weather）。
 * 引擎事实：Weather 是 ContentType.weather 的内容，JSON 默认类型 ParticleWeather，
 * 可显式写 type 选子类（本工具用 newtest.ModWeather / newtest.ModRainWeather，二者只多一个世界亮度字段）。
 * 一个天气由三部分组成：滤镜（雾层 = drawNoise/noisePath/noiseLayers + 世界亮度）、
 * 粒子（particleRegion 贴图 + xspeed/yspeed/风向/正弦摆动）、状态（status/statusAir/statusGround）。
 */
public class WeatherFolder extends ModFolder {
   @Override
   public String name() {
      return "天气 content/weather";
   }

   @Override
   public String subDir() {
      return "content/weather";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return new WeatherTemplate().sampleJson();
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{
         new WeatherTemplate(),          // 雨（RainWeather 斜线雨）
         new SnowWeatherTemplate(),      // 雪
         new SporeSnowWeatherTemplate(), // 孢子雪（雪 + 孢子）
         new SandstormWeatherTemplate(), // 沙暴
         new SporestormWeatherTemplate(),// 孢子暴
         new FogWeatherTemplate(),       // 雾（纯噪声滤镜）
         new SuspendWeatherTemplate()    // 悬浮微粒
      };
   }
}
