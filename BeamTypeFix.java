package newtest;

import arc.files.Fi;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonWriter.OutputType;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * 12/3：打包/同步到 mods 前，把「原版射线类型」迁移到本 Mod 的对应类型。
 *
 * 12/3 重做后：
 *   · 持续光束（ContinuousLaserBulletType）→ newtest.GradientLaserBulletType：
 *     该类的 draw 逐行复刻原版 ContinuousLaserBulletType.draw（层色/层宽/两端火焰尖/末尾线光源全部保留），
 *     只额外支持 innerGradient 光柱内渐变；判伤仍走原版 ContinuousBulletType（不改宽度）。
 *     不再映射到 WidthLaserBulletType —— 那个类是「碰撞宽 = width」的另一种判伤语义，
 *     静默替换会改变已有内容的命中范围。
 *   · 其余射线仍映射到各自的可控版本（瞬时光束等），字段完全继承兼容。
 *
 * 迁移是幂等且字段安全的：只改 type 字符串，其余字段全部继承兼容，不丢参数。
 * 处理范围：整个工程 content/ 下的 json（递归所有层级对象，含弹药表、texLayers[].weapon.bullet 等嵌套）。
 */
public final class BeamTypeFix {
   private BeamTypeFix() {
   }

   /** 原版类型 → 自绘类型。只映射已经有自绘实现、且字段完全兼容的类。 */
   public static String map(String type) {      if (type == null) return null;
      switch (type) {
         case "LaserBulletType":
            return "newtest.CoreLaserShotBulletType";
         case "ContinuousLaserBulletType":
            return "newtest.GradientLaserBulletType";
         case "ContinuousFlameBulletType":
            return "newtest.CoreFlameBulletType";
         case "PointLaserBulletType":
            return "newtest.CorePointLaserBulletType";
         case "ShrapnelBulletType":
            return "newtest.CoreShrapnelBulletType";
         case "SapBulletType":
            return "newtest.CoreSapBulletType";
         case "RailBulletType":
            return "newtest.ColoredRailBulletType";
         default:
            return null;
      }
   }

   /** 递归改写一个根 json 里的所有 type；返回改了几个（用于日志/幂等判断）。 */
   public static int rewrite(JsonValue root) {
      if (root == null) return 0;
      int n = 0;
      if (root.isObject()) {
         JsonValue t = root.get("type");
         if (t != null && t.isString()) {
            String nt = map(t.asString());
            if (nt != null) {
               t.set(nt);
               n++;
            }
         }
      }
      for (JsonValue c = root.child; c != null; c = c.next) {
         n += rewrite(c);
      }
      return n;
   }

   /** 工程级迁移：扫 content/ 下所有 json。幂等，已经是 newtest.* 的文件不会被再次改动。 */
   public static int migrateProject(Path projectRoot) {
      if (projectRoot == null) return 0;
      Path content = projectRoot.resolve("content");
      if (!Files.isDirectory(content)) return 0;
      int changed = 0;
      try (Stream<Path> st = Files.walk(content)) {
         for (Path p : (Iterable<Path>) st.filter(x -> x.getFileName().toString().endsWith(".json"))::iterator) {
            try {
               JsonValue v = new JsonReader().parse(new Fi(p.toFile()));
               if (v == null || !v.isObject()) continue;
               int n = rewrite(v);
               if (n > 0) {
                  Files.write(p, v.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
                  changed++;
               }
            } catch (Throwable ignored) {
            }
         }
      } catch (Throwable ignored) {
      }
      return changed;
   }

   /**
    * 12/3：模板文件名兼容 —— 把文件名里「新自绘类名」还原成「原版类名」。
    *
    * 模板的落盘文件名 = "bullet_" + type + ".json"（见 BulletTypeTemplate.fileName）。
    * 类型从 LaserBulletType 换成 newtest.CoreLaserShotBulletType 之后，新建文件叫
    * bullet_newtest.CoreLaserShotBulletType.json，而工程里已存在的
    * bullet_LaserBulletType.json / bullet_ContinuousLaserBulletType-1-copy.json 仍是旧名。
    * 显名表按文件名主干查模板（ContentNames.derived），旧主干查不到 ⇒ 列表回落到内名。
    * 这里给出等价的旧主干，供显名表登记别名，复制/粘贴出来的旧文件也能显示模板显名。
    *
    * @param lowerStem 文件名主干（已小写，可含 mod 前缀）
    * @return 旧主干；没有可替换的类名时返回 null
    */
   public static String toLegacyStem(String lowerStem) {
      if (lowerStem == null || lowerStem.isEmpty()) return null;
      String out = lowerStem;
      String[][] aliases = {
         {"newtest.corelasershotbullettype", "laserbullettype"},
         {"newtest.gradientlaserbullettype", "continuouslaserbullettype"},
         {"newtest.widthlaserbullettype", "continuouslaserbullettype"},
         {"newtest.corelaserbullettype", "continuouslaserbullettype"},
         {"newtest.coreflamebullettype", "continuousflamebullettype"},
         {"newtest.corepointlaserbullettype", "pointlaserbullettype"},
         {"newtest.coreshrapnelbullettype", "shrapnelbullettype"},
         {"newtest.coresapbullettype", "sapbullettype"},
         {"newtest.coloredrailbullettype", "railbullettype"}
      };
      for (String[] pair : aliases) {
         if (out.contains(pair[0])) {
            out = out.replace(pair[0], pair[1]);
         }
      }
      return out.equals(lowerStem) ? null : out;
   }
}
