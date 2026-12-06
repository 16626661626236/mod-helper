package newtest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 11/29 内容库「显名」（用户要求：列表只显示内名不美观，改为显示显名）。
 * <p>
 * 显名取值顺序（只读，不写盘：不动 json、不动 bundle、不改内名）：
 * <ol>
 *   <li>已设置的显示名称：编辑参数页「显示名称 displayName」写进
 *       bundles/bundle.properties 的 {@code <ctype>.<内容id>.name}（引擎 ContentParser.readBundle /
 *       UnlockableContent.load 认的就是这个键），有就用它；</li>
 *   <li>没设置时用「默认显名」= 这个文件当初由哪个模板生成，即上方生成按钮上的那串正常名称
 *       （中英双语，去掉括号里的补充说明，与 ContentUI 按钮显示同一串字）；</li>
 *   <li>都对不上（例如手工丢进来的 json）时回退内名（文件名去扩展名）。</li>
 * </ol>
 * 重名处理与内名一致：内名撞名时文件是 {@code <名>-1 / <名>-2}（ContentUI.uniqueFile），
 * 这里把同一个后缀原样接到显名后面，所以「名字相同的新内容」显名也是 {@code ...-1 / ...-2}。
 * <p>
 * 只在本工具界面用；bundle 里没有这个键的内容，游戏内名字仍按内名（json name）显示。
 */
public class ContentNames {
   /** 内容文件所在目录（相对工程根，'/' 分隔）→ bundle 键前缀。前缀与引擎 ContentType 名一致。 */
   private static final Map<String, String> DIR_TYPES = new LinkedHashMap<>();

   static {
      DIR_TYPES.put("content/blocks", "block");
      DIR_TYPES.put("content/units", "unit");
      DIR_TYPES.put("content/items", "item");
      DIR_TYPES.put("content/liquids", "liquid");
      DIR_TYPES.put("content/status", "status");
      DIR_TYPES.put("content/weather", "weather");
      // 弹药落在 moddata/bullets，引擎不认它的 bundle 键（BulletType 不是 UnlockableContent），
      // 这里只为了给列表取显名；scripts/bundles 同理。
      DIR_TYPES.put("moddata/bullets", "bullet");
      DIR_TYPES.put("scripts", "script");
   }

   /** 每个内容目录的「模板文件名主干 → 模板显示名」表，refresh 时清空重建。 */
   private static final Map<String, Map<String, String>> STEM_LABELS = new HashMap<>();
   private static boolean tableReady = false;

   /** 每次刷新列表前清缓存（模板可能随工程变化，例如脚本模板）。 */
   static void clearCache() {
      STEM_LABELS.clear();
      FILE_LABELS.clear();
      tableReady = false;
   }

   /** 文件所在目录的工程内短键（如 "content/blocks"）；不在已知内容目录时返回 null。 */
   static String dirKeyOf(Path json) {
      if (json == null || json.getParent() == null) return null;
      Path parent = json.getParent();
      Path grand = parent.getParent();
      String key = (grand == null ? "" : grand.getFileName().toString()) + "/" + parent.getFileName().toString();
      return DIR_TYPES.containsKey(key) ? key : null;
   }

   /** bundle 键前缀（block / unit / ...）；非内容目录返回 null。 */
   static String ctypeOf(Path json) {
      String dir = dirKeyOf(json);
      return dir == null ? null : DIR_TYPES.get(dir);
   }

   /** 内名：文件名去扩展名（= 引擎内容 id 去掉 mod 前缀后的那部分）。 */
   static String stemOf(Path json) {
      String name = json.getFileName().toString();
      int dot = name.lastIndexOf('.');
      return dot > 0 ? name.substring(0, dot) : name;
   }

   /** 已设置的显示名称（bundle.properties）；没有返回 null。 */
   static String stored(ModState mod, Path json) {
      try {
         String ctype = ctypeOf(json);
         if (ctype == null || mod == null) return null;
         Path root = ModManager.projectRoot(mod);
         String key = ctype + "." + ParamEditorUI.engineContentId(mod, json) + ".name";
         String value = ParamEditorUI.readBundleValue(ParamEditorUI.bundleFileOf(root), key);
         if (value == null) return null;
         value = value.trim();
         return value.isEmpty() ? null : value;
      } catch (Throwable ignored) {
         return null;
      }
   }

   /**
    * 列表里显示的字：内容 json 显示显名（没有显名时显示默认显名，再没有显示内名）；
    * 非内容文件（png / js / properties …）原样显示文件名，行为和以前一致。
    */
   static String labelFor(ModState mod, Path json) {
      if (json == null) return "";
      String name = json.getFileName().toString();
      String lower = name.toLowerCase(Locale.ROOT);
      if (dirKeyOf(json) == null) return name;
      if (!lower.endsWith(".json") && !lower.endsWith(".hjson")) return name;
      String display = display(mod, json);
      return display == null || display.isEmpty() ? stemOf(json) : display;
   }

   /** 显名：已设置 > 默认显名（模板按钮名）> 内名。 */
   static String display(ModState mod, Path json) {
      String stored = stored(mod, json);
      if (stored != null) return stored;
      String derived = derived(mod, json);
      if (derived != null) return derived;
      return stemOf(json);
   }

   /**
    * 默认显名：把内名还原成「哪个模板 + 第几个」再取模板按钮名。
    * 例：{@code 111111111-turret-1} → 炮塔 Turret-1（mod 前缀先剥掉，末尾 -N 当重名后缀）。
    */
   static String derived(ModState mod, Path json) {
      String dir = dirKeyOf(json);
      if (dir == null) return null;
      try {
         String core = stripModPrefix(stemOf(json), mod);
         String suffix = "";
         String label = labelsOf(dir).get(core.toLowerCase(Locale.ROOT));
         // 12/02 逐级剥后缀：先按整名精确找模板，找不到就把末尾「-xxx」一段段剥下来重试
         // （复制出来的 xxx-1-copy / xxx-copy-1 / xxx-1-copy-copy 都能落回源模板的显名）
         while (label == null) {
            int dash = core.lastIndexOf('-');
            if (dash <= 0) return null;
            suffix = core.substring(dash) + suffix;
            core = core.substring(0, dash);
            label = labelsOf(dir).get(core.toLowerCase(Locale.ROOT));
         }
         // 11/30 弹药显名：末尾那串引擎类名（newtest.TorpedoBulletType / LiquidBulletType…）去掉
         if ("moddata/bullets".equals(dir)) label = shortenBulletLabel(label);
         return suffix.isEmpty() ? label : label + suffix;
      } catch (Throwable ignored) {
         return null;
      }
   }

   /**
    * 11/30 用户要求：弹药显名里那串「BulletType」类名意义不大，去掉。
    * 例：{@code 射线类 持续射线 ContinuousLaserBulletType} → {@code 射线类 持续射线}；
    *     {@code 弹药类 兵工厂 newtest.SpawnUnitBulletType} → {@code 弹药类 兵工厂}。
    * 去完只剩大类名（≤3 个汉字，如「炮弹类」）时保留原样 —— 否则一堆弹药全叫「炮弹类」，
    * 反而没法区分。
    */
   static String shortenBulletLabel(String label) {
      if (label == null || label.isEmpty()) return label;
      String stripped = label.replaceFirst("\\s+[A-Za-z0-9_.]*BulletType\\s*$", "").trim();
      if (stripped.isEmpty() || stripped.equals(label)) return label;
      int han = 0;
      for (int i = 0; i < stripped.length(); i++) {
         if (Character.UnicodeScript.of(stripped.charAt(i)) == Character.UnicodeScript.HAN) han++;
      }
      return han >= 4 ? stripped : label;
   }

   /** 反复剥 mod 前缀（复制出来的 "111111111-111111111-xxx" 也能还原）。 */
   private static String stripModPrefix(String stem, ModState mod) {
      if (mod == null || mod.name == null || mod.name.isEmpty()) return stem;
      String prefix = mod.name + "-";
      String out = stem;
      while (out.startsWith(prefix) && out.length() > prefix.length()) {
         out = out.substring(prefix.length());
      }
      return out;
   }

   private static boolean isDigits(String text) {
      if (text.isEmpty()) return false;
      for (int i = 0; i < text.length(); i++) {
         if (!Character.isDigit(text.charAt(i))) return false;
      }
      return true;
   }

   /** 某个内容目录的「模板文件名主干 → 模板显示名」；首次调用时把所有模板登记一遍。 */
   private static Map<String, String> labelsOf(String dir) {
      ensureTable();
      Map<String, String> map = STEM_LABELS.get(dir);
      return map == null ? new HashMap<String, String>() : map;
   }

   /** 建表：每个模板按「它真正落盘的目录」登记（液体/气体模板挂在物品页但落到 content/liquids）。 */
   private static void ensureTable() {
      if (tableReady) return;
      tableReady = true;
      try {
         for (ModFolder folder : ModMaker.folders()) {
            if (folder == null) continue;
            addTemplates(folder, folder.templates());
            // 方块页的模板分四组展示（战斗 / 经济1 / 经济2 / 环境），templates() 里不是全量，
            // 例如能量节点、质量驱动器只出现在经济组里，必须一并登记。
            if (folder instanceof BlockFolder) {
               BlockFolder blocks = (BlockFolder)folder;
               addTemplates(folder, blocks.combatTemplates());
               addTemplates(folder, blocks.economyTemplates1());
               addTemplates(folder, blocks.economyTemplates2());
               addTemplates(folder, blocks.environmentTemplates());
            }
         }
      } catch (Throwable ignored) {
      }
   }

   private static void addTemplates(ModFolder folder, ContentTemplate[] templates) {
      if (templates == null) return;
      for (ContentTemplate template : templates) {
         if (template == null) continue;
         String fileName = template.fileName();
         if (fileName == null) continue;
         int dot = fileName.lastIndexOf('.');
         String base = dot > 0 ? fileName.substring(0, dot) : fileName;
         if (base.isEmpty()) continue;
         String label = ContentUI.stripParen(template.name());
         if (label == null || label.isEmpty()) continue;
         String dir = template.outSubDir() != null ? template.outSubDir() : folder.subDir();
         if (dir == null) continue;
         Map<String, String> map = STEM_LABELS.get(dir);
         if (map == null) {
            map = new HashMap<>();
            STEM_LABELS.put(dir, map);
         }
         // 同一主干有多套模板时保留最先登记的（正常不会出现）
         String key = base.toLowerCase(Locale.ROOT);
         map.putIfAbsent(key, label);
         // 12/3：射线模板的 type 换成了自绘类，文件名主干随之变成 bullet_newtest.*；
         //   工程里已存在/复制出来的 bullet_LaserBulletType.json、bullet_ContinuousLaserBulletType-1-copy.json
         //   仍用旧主干，这里补登记旧主干别名，否则这些文件查不到模板显名、列表只剩内名。
         String legacyKey = BeamTypeFix.toLegacyStem(key);
         if (legacyKey != null) {
            map.putIfAbsent(legacyKey, label);
         }
      }
   }

   // ------------------------ 11/29 选项类（各种「选择…」弹窗） ------------------------

   /** 工程内容文件表：目录|mod|前缀开关 →（文件名主干小写 → 显名），随 refresh 一起清。 */
   private static final Map<String, Map<String, String>> FILE_LABELS = new HashMap<>();

   /**
    * 选项类用：按「引擎内容名 / 文件名主干」在某个内容目录里找工程文件，返回显名；
    * 目录里没有这个文件时返回 null（调用方回退游戏里的 localizedName / 中文释义）。
    * 例：单位 {@code 111111111-tank} → 坦克单位 Tank；原版 {@code dagger} → null。
    */
   static String displayByEngineName(ModState mod, String dirKey, String engineName) {
      if (mod == null || dirKey == null || engineName == null) return null;
      String key = engineName.trim();
      if (key.isEmpty()) return null;
      Map<String, String> map = fileLabels(mod, dirKey);
      if (map == null || map.isEmpty()) return null;
      String hit = map.get(key.toLowerCase(Locale.ROOT));
      if (hit != null) return hit;
      // 引擎 id 可能带 mod 前缀（mod名-文件名），两种写法都试一次
      String prefix = mod.name == null || mod.name.isEmpty() ? "" : mod.name + "-";
      if (prefix.isEmpty()) return null;
      String alt = key.startsWith(prefix) ? key.substring(prefix.length()) : prefix + key;
      return map.get(alt.toLowerCase(Locale.ROOT));
   }

   private static Map<String, String> fileLabels(ModState mod, String dirKey) {
      String cacheKey = dirKey + "|" + (mod.name == null ? "" : mod.name) + "|" + mod.prefixName;
      Map<String, String> cached = FILE_LABELS.get(cacheKey);
      if (cached != null) return cached;
      Map<String, String> map = new HashMap<>();
      try {
         Path dir = ModManager.projectRoot(mod).resolve(dirKey);
         if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
               for (Path file : (Iterable<Path>)files::iterator) {
                  String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                  if (!name.endsWith(".json") && !name.endsWith(".hjson")) continue;
                  if (ParamEditorUI.isVanillaPatch(file)) continue;
                  String stem = stemOf(file);
                  if (stem.isEmpty()) continue;
                  map.put(stem.toLowerCase(Locale.ROOT), display(mod, file));
               }
            }
         }
      } catch (Throwable ignored) {
      }
      FILE_LABELS.put(cacheKey, map);
      return map;
   }
}
