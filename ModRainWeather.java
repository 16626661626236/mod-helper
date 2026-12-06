package newtest;

import arc.util.Nullable;
import mindustry.gen.WeatherState;
import mindustry.type.weather.RainWeather;

/**
 * 雨线类天气（RainWeather = 引擎按 xspeed/yspeed 画的斜线雨，不是粒子贴图）+ 世界亮度。
 * 世界亮度的实现全部复用 {@link ModWeather}：就是战役昼夜那段 rules.lighting + ambientLight.a。
 */
public class ModRainWeather extends RainWeather {
   /** 世界亮度：1 = 原样，0 = 最暗（引擎环境光只能压暗，没有提亮）。 */
   public float brightness = 1f;

   public ModRainWeather(String name) {
      super(name);
   }

   @Override
   public void update(@Nullable WeatherState state) {
      super.update(state);
      ModWeather.applyBrightness(state, brightness);
   }
}
