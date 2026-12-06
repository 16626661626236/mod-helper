package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.math.Rand;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Align;
import arc.util.Time;
import arc.util.serialization.JsonValue;
import mindustry.ui.Fonts;

/**
 * 天气参数页的实时预览（只用于编辑器界面，不参与游戏逻辑）。
 *
 * 两条预览都尽量照引擎自己的公式画，而不是画个示意图：
 *  · 粒子/雨线：Weather.drawParticles / Weather.drawRain（种子、wrap、正弦摆动、尺寸/透明度随机全照抄），
 *    只是把「相机范围」换成预览框范围，所以密度/尺寸/速度/摆动改一下立刻能看出差别。
 *  · 噪声层：NoiseEffect.drawNoise 的 uv 公式（uv = 坐标 × 1/noiseScale、随时间按 baseSpeed 滚动），
 *    再按 noiseLayers 叠层并乘 noiseColor —— 画出来就是游戏里雾/沙尘那样的着色效果，不是原始黑白噪声。
 */
public class WeatherPreview {
   private static final Rand rnd = new Rand();

   static float num(TextField tf, float def) {
      if (tf == null) return def;
      String s = tf.getText();
      if (s == null) return def;
      s = s.trim();
      if (s.isEmpty()) return def;
      try {
         return Float.parseFloat(s);
      } catch (Throwable ignored) {
         return def;
      }
   }

   static boolean bool(TextField tf, boolean def) {
      if (tf == null) return def;
      String s = tf.getText();
      if (s == null) return def;
      s = s.trim();
      if (s.isEmpty()) return def;
      return "true".equalsIgnoreCase(s);
   }

   static Color hex(JsonValue json, String key, Color def) {
      try {
         String s = json == null ? "" : json.getString(key, "");
         if (s == null || s.trim().isEmpty()) return def;
         return Color.valueOf(s.trim().replace("#", ""));
      } catch (Throwable ignored) {
         return def;
      }
   }

   static void frame(float x, float y, float w, float h) {
      Draw.color(0.06f, 0.07f, 0.09f, 0.9f);
      Draw.rect(Core.atlas.white(), x + w * 0.5f, y + h * 0.5f, w, h);
   }

   static void border(float x, float y, float w, float h) {
      Lines.stroke(1.0f);
      Draw.color(Color.darkGray);
      Lines.rect(x, y, w, h);
   }

   /**
    * 框里居中两行说明：用来分辨「开关关着、本来就不画雾」和「噪声贴图找不到」两种情况，
    * 免得预览看上去只是「一块没内容的空框」（引擎的 Font 直接画，不进 Label 省掉布局开销）。
    */
   static void hint(float x, float y, float w, float h, String line1, String line2) {
      Fonts.def.setColor(Color.lightGray);
      float lh = Fonts.def.getLineHeight();
      Fonts.def.draw(line1, x, y + h * 0.5f + lh * 0.30f, w, Align.center, false);
      Fonts.def.draw(line2, x, y + h * 0.5f - lh * 0.85f, w, Align.center, false);
      Fonts.def.setColor(Color.white);
   }

   /**
    * 噪声贴图（sprites/<名字>.png 是 png 资产，不是图集区域）。
    * 引擎只在 ParticleWeather.load() 且 drawNoise=true 时才把这张 png 注册进全局资产，原版也只有 noiseAlpha / fog
    * 被原版天气（沙暴 / 雾）加载过，noise 从来没有 —— 所以先查全局资产，查不到就自己按路径建一张并缓存，
    * 否则选中 noise 或编辑器刚打开时预览必然一片空白（这就是「噪声图显示不出来」的直接原因）。
    */
   private static final java.util.HashMap<String, Texture> noiseTextures = new java.util.HashMap<>();

   static Texture noiseTex(String assetName) {
      Texture tex = null;
      try {
         tex = Core.assets.getOrNull(assetName, Texture.class);
      } catch (Throwable ignored) {
      }
      if (tex != null) return tex;
      if (noiseTextures.containsKey(assetName)) return noiseTextures.get(assetName);
      try {
         Draw.flush();
         tex = new Texture(Core.files.internal(assetName));
         tex.setFilter(Texture.TextureFilter.linear);
      } catch (Throwable ignored) {
         tex = null;
      }
      noiseTextures.put(assetName, tex);
      return tex;
   }

   /**
    * 粒子（ParticleWeather）与雨线（RainWeather）预览。
    * rain = true 时画斜线雨；否则画粒子贴图 + 速度 + 正弦摆动。
    */
   public static class ParticleView extends Table {
      public boolean rain;
      public JsonValue json;
      public TextField regionTf, xsTf, ysTf, sizeMinTf, sizeMaxTf, densityTf, minATf, maxATf,
                       sclMinTf, sclMaxTf, magMinTf, magMaxTf, drawParticlesTf, useWindTf, randomRotTf;

      @Override
      public void draw() {
         super.draw();
         if (!visible) return;
         // Table 有 transform 时 Draw 已被平移到本控件原点（用 0,0 局部坐标）；否则用元素自身 x,y
         boolean tr = isTransform();
         float x = tr ? 0.0f : this.x, y = tr ? 0.0f : this.y;
         float w = this.width, h = this.height;
         if (w < 8.0f || h < 8.0f) return;
         try {
            frame(x, y, w, h);
            Color c = hex(json, "color", rain ? Color.valueOf("7a95ea") : Color.white);
            float xs = num(xsTf, rain ? 1.5f : 0.25f);
            float ys = num(ysTf, rain ? 5.0f : -2.0f);
            float sizeMin = num(sizeMinTf, rain ? 8.0f : 2.4f);
            float sizeMax = num(sizeMaxTf, rain ? 40.0f : 12.0f);
            float density = Math.max(num(densityTf, 1200.0f), 30.0f);
            // 引擎：total = 面积 / density * intensity（编辑器按 intensity=1）
            int total = (int) (w * h / density);
            if (total > 2500) total = 2500;
            rnd.setSeed(0L);
            if (rain) {
               float stroke = Mathf.clamp(json == null ? 0.75f : json.getFloat("stroke", 0.75f), 0.2f, 4.0f);
               Lines.stroke(stroke);
               Draw.color(c);
               for (int i = 0; i < total; i++) {
                  float scl = rnd.random(0.5f, 1.0f);
                  float scl2 = rnd.random(0.5f, 1.0f);
                  float size = rnd.random(sizeMin, sizeMax);
                  float px = rnd.random(0.0f, 80000.0f) + Time.time * xs * scl2;
                  float py = rnd.random(0.0f, 80000.0f) - Time.time * ys * scl;
                  float tint = rnd.random(1.0f);
                  px = Mathf.mod(px, w);
                  py = Mathf.mod(py, h);
                  Draw.alpha(tint);
                  Lines.lineAngle(x + px, y + py, arc.math.Angles.angle(xs * scl2, -ys * scl), size * 0.5f);
               }
            } else if (bool(drawParticlesTf, true)) {
               String name = regionTf == null ? "" : regionTf.getText().trim();
               if (name.isEmpty()) name = "particle";
               // 和引擎完全同一个查法：ParticleWeather.load() 就是 Core.atlas.find(particleRegion)。
               // 查不到时引擎会抛 "The region does not exist"（会在游戏里直接报错），这里不吞掉，改成显式提示。
               TextureRegion reg = null;
               try {
                  reg = Core.atlas.find(name);
               } catch (Throwable ignored) {
                  reg = null;
               }
               boolean missing = reg == null || reg.width <= 0.5f || reg.height <= 0.5f;
               if (missing) reg = Core.atlas.white(); // 先用白方块画出运动/尺寸/密度，免得只是空框看不出数值有没有生效
               float minA = num(minATf, 1.0f);
               float maxA = num(maxATf, 1.0f);
               float sclMin = num(sclMinTf, 30.0f), sclMax = num(sclMaxTf, 80.0f);
               float magMin = num(magMinTf, 1.0f), magMax = num(magMaxTf, 7.0f);
               boolean rot = bool(randomRotTf, false);
               Draw.color(missing ? Color.white : c);
               for (int i = 0; i < total; i++) {
                  float scl = rnd.random(0.5f, 1.0f);
                  float scl2 = rnd.random(0.5f, 1.0f);
                  float size = Math.min(rnd.random(sizeMin, sizeMax), Math.min(w, h) * 0.5f);
                  float px = rnd.random(0.0f, 80000.0f) + Time.time * xs * scl2;
                  float py = rnd.random(0.0f, 80000.0f) + Time.time * ys * scl;
                  float alpha = rnd.random(minA, maxA);
                  float rotation = rot ? rnd.random(0.0f, 360.0f) : 0.0f;
                  px += Mathf.sin(py, rnd.random(sclMin, sclMax), rnd.random(magMin, magMax));
                  px = Mathf.mod(px, w);
                  py = Mathf.mod(py, h);
                  Draw.alpha(missing ? Math.min(alpha, 0.35f) : alpha);
                  Draw.rect(reg, x + px, y + py, size, size, rotation);
               }
               if (missing) {
                  // 红叉 + 红边：名字不在图集里（游戏里同样找不到，会报 region 不存在）
                  Lines.stroke(2.0f);
                  Draw.color(Color.scarlet);
                  Lines.line(x + 6.0f, y + 6.0f, x + w - 6.0f, y + h - 6.0f);
                  Lines.line(x + 6.0f, y + h - 6.0f, x + w - 6.0f, y + 6.0f);
                  Lines.stroke(1.5f);
                  Lines.rect(x, y, w, h);
                  Draw.reset();
               }
            }
            border(x, y, w, h);
         } catch (Throwable ignored) {
         } finally {
            Draw.reset();
         }
      }
   }

   /** 噪声层（雾/沙尘屏幕层）预览：uv/滚动照 NoiseEffect.drawNoise，再按 noiseLayers 叠层。 */
   public static class NoiseView extends Table {
      public JsonValue json;
      public TextField pathTf, scaleTf, layersTf, speedMTf, alphaMTf, sclMTf, baseTf, opacityTf, drawNoiseTf;

      private final TextureRegion reg = new TextureRegion();

      @Override
      public void draw() {
         super.draw();
         if (!visible) return;
         boolean tr = isTransform();
         float x = tr ? 0.0f : this.x, y = tr ? 0.0f : this.y;
         float w = this.width, h = this.height;
         if (w < 8.0f || h < 8.0f) return;
         try {
            frame(x, y, w, h);
            // 预览跟着 drawNoise 开关走：雪/雨/悬浮微粒这类天气本来就不画噪声层，关着时不该画出雾
            boolean on = bool(drawNoiseTf, json != null && json.getBoolean("drawNoise", false));
            if (!on) {
               hint(x, y, w, h, "雾效 drawNoise 已关闭", "此天气不绘制噪声层（打开开关才画雾）");
               border(x, y, w, h);
               return;
            }
            String path = pathTf == null ? "" : pathTf.getText().trim();
            if (path.isEmpty()) path = json == null ? "noiseAlpha" : json.getString("noisePath", "noiseAlpha");
            String assetName = "sprites/" + path + ".png";
            Texture tex = noiseTex(assetName);
            if (tex == null) {
               hint(x, y, w, h, "噪声贴图找不到：" + assetName, "sprites/ 下没有这个 png（换一个名字或导入贴图）");
               border(x, y, w, h);
               return;
            }
            tex.setWrap(Texture.TextureWrap.repeat);
            float noiseScale = Math.max(num(scaleTf, json == null ? 2000.0f : json.getFloat("noiseScale", 2000.0f)), 1.0f);
            int layers = Mathf.clamp((int) num(layersTf, json == null ? 1 : json.getInt("noiseLayers", 1)), 1, 8);
            float speedM = num(speedMTf, 1.1f), alphaM = num(alphaMTf, 0.8f), sclM = num(sclMTf, 0.99f);
            float base = num(baseTf, 6.1f);
            float opacity = num(opacityTf, 1.0f);
            // 引擎的 ParticleWeather.noiseColor 默认就是 color（白），编辑器色块缺省也按 ffffff 显示，这里必须同源
            Color col = hex(json, "noiseColor", Color.white);
            // 游戏里噪声是按屏幕世界范围取 uv：这里用「预览框放大到屏幕宽」的系数，保证看到的雾团尺度和游戏里一致
            float k = (float) Math.max(Core.graphics.getWidth(), 320) / Math.max(w, 1.0f) / noiseScale;
            float sscl = 1.0f, salpha = 1.0f, offset = 0.0f;
            Color tmp = new Color();
            // 滚动量照引擎：uv 位移 = 时间 × (1/noiseScale)，再乘 baseSpeed（原版雾 0.05 很慢、沙暴 5.4 快）
            float drift = Time.time * (1.0f / noiseScale) * Math.max(base, 0.01f) * 0.5f;
            for (int i = 0; i < layers; i++) {
               float sc = k * sscl;
               reg.texture = tex;
               reg.set(0f, 0f, w * sc, h * sc);
               reg.scroll(-(drift + offset), -(drift + offset) * 0.35f);
               tmp.set(col);
               float a = Mathf.clamp(opacity * salpha, 0.0f, 1.0f);
               Draw.color(tmp, a);
               Draw.rect(reg, x + w * 0.5f, y + h * 0.5f, w, h);
               salpha *= alphaM;
               sscl *= sclM;
               offset += 0.29f;
            }
            border(x, y, w, h);
         } catch (Throwable ignored) {
         } finally {
            Draw.reset();
         }
      }
   }
}
