package newtest;

import arc.math.Mathf;
import mindustry.Vars;
import mindustry.gen.WeatherState;
import mindustry.type.Sector;
import mindustry.type.weather.ParticleWeather;

/**
 * 粒子/噪声类天气 + 世界亮度。
 *
 * 引擎事实（反编译 mindustry.type.Weather / type.weather.ParticleWeather 核对）：
 *  · 原版 Weather 只有 attrs（环境光属性，Attribute.light 只影响太阳能等生产，不改变画面亮度）；
 *    没有任何「画面明暗」字段。
 *  · ParticleWeather = 粒子贴图（particleRegion，按 xspeed/yspeed + 风向 + 正弦摆动运动）
 *                       + 噪声层（drawNoise/noisePath/noiseLayers，雾就是这一套）。
 *    两者都是真实存在的两套绘制，粒子不是「噪声生成的」。
 *
 * 世界亮度：直接复用引擎自己的世界光照，也就是战役昼夜用的那一小段（Universe.update 里）：
 *    rules.lighting = 亮度 != 1;
 *    rules.ambientLight.a = 1 - 亮度;          // 亮度 1 = 白天、0.2~1 来自星球光映射
 * 之后 LightRenderer 用 Shaders.light 的 ambient 把没被照亮的区域压暗，
 * 方块灯 / 火焰 / 光晕照常发光 —— 这就是战役夜晚的样子。
 *
 * 本类只加一个字段：
 *  · brightness = 世界亮度（1 = 原样，0 = 最暗）；折算成 dark = 1-brightness 写进 ambientLight.a。
 *    战役 sector 里 Universe 每帧已写好当天的昼夜亮度，这里只取「更暗的一方」（不会把夜里提亮）。
 */
public class ModWeather extends ParticleWeather {
   /** 世界亮度：1 = 原样，0 = 最暗（引擎环境光只能压暗，没有提亮）。 */
   public float brightness = 1f;

   public ModWeather(String name) {
      super(name);
   }

   @Override
   public void update(WeatherState state) {
      super.update(state);
      applyBrightness(state, brightness);
   }

   /** 已经施加过光照的天气状态（按对象身份记录，实体 equals 可能按 id 比较，故用 IdentityHashMap 包装）。 */
   private static final java.util.Set<WeatherState> applied =
      java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<WeatherState, Boolean>());
   /** 首次施加前保存的引擎原值，天气全部结束后还原。 */
   private static boolean saved, savedLighting;
   private static float savedAlpha;

   /**
    * 用引擎的世界光照压暗画面（战役昼夜同一段逻辑），只取更暗的一方：
    *  · 战役 sector：Universe 本帧已写 ambientLight.a = 1 - 当天亮度，这里取 max(它, 1-brightness)；
    *  · 其它地图：地图自带光照就按原值当底，否则从 0 起（不会用 ambientLight 默认 a=0.99 那种占位值）。
    * 亮度 = 1（dark <= 0.002）或本帧就要移除（life < 0）时归还控制权。
    */
   public static void applyBrightness(WeatherState state, float brightness) {
      if (state == null || Vars.state == null || Vars.state.rules == null) return;
      float dark = Mathf.clamp(1f - brightness, 0f, 1f);
      if (state.life < 0f || dark <= 0.002f) {
         releaseBrightness(state);
         return;
      }
      if (!applied.contains(state)) {
         if (applied.isEmpty()) {
            savedLighting = Vars.state.rules.lighting;
            savedAlpha = Vars.state.rules.ambientLight.a;
            saved = true;
         }
         applied.add(state);
      }
      float base = campaignLighting() ? Vars.state.rules.ambientLight.a : (savedLighting ? savedAlpha : 0f);
      Vars.state.rules.lighting = true;
      Vars.state.rules.ambientLight.a = Math.max(base, dark);
   }

   /** 天气结束（或亮度回到 1）时把这一个状态从施加列表里摘掉。 */
   public static void releaseBrightness(WeatherState state) {
      if (state == null) return;
      if (applied.remove(state)) restoreIfEmpty();
   }

   /**
    * 每帧兜底：天气被外部直接清掉（脚本积木「清除当前天气」用的是 Groups.weather.clear()，
    * 不会走 update 里的 life < 0 收尾分支）时，把 rules.lighting / ambientLight.a 还原。
    */
   public static void tickLighting() {
      if (applied.isEmpty()) {
         restoreIfEmpty();
         return;
      }
      applied.removeIf(s -> s == null || !s.isAdded());
      restoreIfEmpty();
   }

   private static void restoreIfEmpty() {
      if (!applied.isEmpty() || !saved) return;
      if (campaignLighting()) {
         // 战役 sector：Universe 每帧自己写 rules.lighting / ambientLight.a，还原反而会在夜里闪一帧，直接交给它。
         saved = false;
         return;
      }
      if (Vars.state != null && Vars.state.rules != null) {
         Vars.state.rules.lighting = savedLighting;
         Vars.state.rules.ambientLight.a = savedAlpha;
      }
      saved = false;
   }

   /** 当前是否处在「战役 sector 并且该星球参与昼夜光照」的状态（与 Universe.update 的判定一致）。 */
   private static boolean campaignLighting() {
      try {
         if (!Vars.state.isCampaign() || !Vars.state.hasSector()) return false;
         Sector sector = Vars.state.getSector();
         if (sector == null || sector.planet == null || !sector.planet.updateLighting) return false;
         return sector.preset == null || !sector.preset.noLighting;
      } catch (Throwable ignored) {
         return false;
      }
   }
}
