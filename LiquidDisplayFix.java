package newtest;

import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 11/25 经济系列「液态显示」：照原版冷却液工厂（cryofluid-mixer）的做法，给工厂类方块补液体层。
 * 11/26 加「显示液体」开关：开关状态存 moddata/display/&lt;内容名&gt;.json（编辑器私有，不进 content json）。
 *
 * 引擎实证（CFR 反编译 Mindustry.jar v160.5，均为读源码得到的结论，非推测）：
 *  - 原版冷却液工厂（Blocks.java:1733 cryofluidMixer）的「液态显示」不在 GenericCrafter 里，而在 drawer：
 *      drawer = DrawMulti( DrawRegion("-bottom"),
 *                          DrawLiquidTile(Liquids.water),
 *                          DrawLiquidTile(Liquids.cryofluid),
 *                          DrawDefault() )
 *    → 两条 DrawLiquidTile 各画一种液体：水先画（在下），冷却液后画（盖上去）；本体贴图最后画、把边缘压住，
 *      只有本体贴图的【透明窗口】能露出液体。再配 liquidCapacity=36、hasLiquids=true、lightLiquid=cryofluid。
 *  - DrawLiquidTile.draw（mindustry.world.draw.DrawLiquidTile）：
 *      Liquid drawn = drawLiquid != null ? drawLiquid : build.liquids.current();
 *      LiquidBlock.drawTiledFrames(size, x, y, padLeft, padRight, padTop, padBottom, drawn,
 *                                  build.liquids.get(drawn) / block.liquidCapacity * alpha);
 *    → 浓度 = 罐里该液体的存量 / 方块液体容量，用引擎自带液体帧（Vars.renderer.fluidFrames[liquid.gas?1:0]
 *      [liquid.getAnimationFrame()]）按 size 逐格铺满，并按 padding 向内缩边；颜色 = liquid.color。
 *    → 空罐 = 0、不画；越满越浓；罐里换液体就换颜色，不需要任何贴图。
 *  - 浓度最终走 Drawf.liquid：alpha < 1/255 直接 return（所以空罐一定不画，满罐才是饱和色）。
 *  - 前置条件：DrawLiquidTile.draw 直接读 build.liquids，hasLiquids 为 false 时该字段是 null（会空指针）。
 *    引擎里 ConsumeLiquidBase.apply / ConsumeLiquids.apply / GenericCrafter.init 本来就会把 hasLiquids 置 true，
 *    本补丁仍显式补 hasLiquids:true 作兜底（原本已是 true 时不改值、不改行为）。
 *  - mod 的 json 可以直接写这种渲染器：ContentParser 的 DrawBlock 分支用 ClassMap 解析 type
 *    （ClassMap.java:842 有 "DrawLiquidTile"），drawLiquid 是 Content 字段，字符串交给 Vars.content.getByName
 *    （先试「当前 mod 名-液体名」，再试原名）⇒ 原版液体和自建液体都写得进。
 *
 * 本补丁只补「派生字段」：
 *   1) 液体层：按 json 里的液体配方重建 DrawLiquidTile 层——消耗的液体在前（下层）、产出的液体在后（上层），
 *      与原版「水在下、冷却液在上」的叠放顺序一致；液体层固定插在第一条 DrawDefault（本体）之前。
 *   2) hasLiquids：有液体配方时保证为 true（防空指针）。
 * 不动配方数值、不动贴图、不动非 crafter 系方块（LiquidRouter/Conduit 等自带液体绘制，再叠加会画重一层）。
 * 幂等：每次重建前先清掉已有的 DrawLiquidTile 层，所以重复调用、改了配方再调用，结果都收敛到同一套层。
 *
 * 开关（11/26 用户要求「在此处设定开关：是否显示液体」）：
 *   · 关 = 把该方块 drawer 里所有 DrawLiquidTile 层全部摘掉（本体照常画，不会丢贴图）；
 *   · 开 = 按当前配方重建那套层；
 *   · 状态落在 moddata/display/&lt;内容名&gt;.json（{"liquidDisplay":false}），没有这个文件 = 默认开。
 *     不放 content json：ContentParser 对未知字段会 warn（"Unknown field ..."），
 *     且 ProjectCheckUI 也会报「字段不存在」，所以按工程既有做法（moddata/paramcache、moddata/typebak）存旁路。
 */
public final class LiquidDisplayFix {
   /** 单块最多画几层液体：再多就糊成一片，按配方顺序只取前几个。 */
   private static final int MAX_LAYERS = 4;

   /** 旁路开关文件里的键（编辑器私有，引擎永远看不到）。 */
   public static final String KEY_LIQUID_DISPLAY = "liquidDisplay";

   private LiquidDisplayFix() {
   }

   /** 只有这三类才是「工厂」（drawer 链 + 液体池），本补丁只碰它们。 */
   static boolean isFactoryType(String type) {
      return type != null
         && (type.equals("newtest.CraftGenerator") || type.equals("GenericCrafter") || type.equals("AttributeCrafter"));
   }

   /** 该方块 json 里有没有液体配方（没有就没有东西可显示）。 */
   public static boolean hasLiquidRecipes(JsonValue root) {
      return root != null && !recipeLiquids(root).isEmpty();
   }

   /** 给一个方块 json 根补液体层（默认开）；返回是否改动过。内部全吞异常，绝不影响保存/打包主流程。 */
   public static boolean ensure(JsonValue root) {
      return ensure(root, true);
   }

   /**
    * 按开关状态处理液体层。
    * enabled=false → 摘掉全部 DrawLiquidTile 层（本体保留）；enabled=true → 按配方重建并保证 hasLiquids。
    */
   public static boolean ensure(JsonValue root, boolean enabled) {
      try {
         if (root == null || !root.isObject()) {
            return false;
         }
         if (!isFactoryType(root.getString("type", ""))) {
            return false;
         }
         if (!enabled) {
            return stripLayers(root);
         }
         List<String> liquids = recipeLiquids(root);
         if (liquids.isEmpty()) {
            // 没有液体配方 = 没有东西可显示，一律不写（不给纯物品工厂塞空液体池和多余的液体条）
            return false;
         }
         boolean changed = ensureDrawer(root, liquids);
         JsonValue has = root.get("hasLiquids");
         if (has == null || !has.isBoolean() || !has.asBoolean()) {
            if (has != null) {
               has.set(true);
            } else {
               root.addChild("hasLiquids", new JsonValue(true));
            }
            changed = true;
         }
         return changed;
      } catch (Throwable ignored) {
         return false;
      }
   }

   /** 文本版（新建内容时用）：没改动就原样返回，连注释和键顺序都不动。 */
   public static String ensureJson(String json) {
      try {
         if (json == null) {
            return json;
         }
         JsonValue root = new JsonReader().parse(json);
         if (root == null || !ensure(root)) {
            return json;
         }
         return root.toJson(OutputType.json);
      } catch (Throwable ignored) {
         return json;
      }
   }

   /**
    * 工程级迁移（打包/同步到 mods 前调用）：只扫 content/blocks 下的 json。
    * 让用户不必为每个工厂手动打开编辑器再保存一次；幂等，没改动的文件不写盘。
    * 每个文件按它自己的「显示液体」开关处理（关掉的不会被重新塞回去）。
    */
   public static void migrateProject(Path projectRoot) {
      try {
         if (projectRoot == null) {
            return;
         }
         Path blocks = projectRoot.resolve("content").resolve("blocks");
         if (!Files.isDirectory(blocks)) {
            return;
         }
         try (Stream<Path> s = Files.list(blocks)) {
            for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".json"))::iterator) {
               try {
                  String text = Files.readString(p, StandardCharsets.UTF_8);
                  JsonValue root = new JsonReader().parse(text);
                  boolean enabled = isEnabled(projectRoot, baseName(p));
                  if (root == null || !ensure(root, enabled)) {
                     continue;
                  }
                  IOUtil.writeUtf8(p, root.toJson(OutputType.json));
               } catch (Exception ignored) {
               }
            }
         }
      } catch (Throwable ignored) {
      }
   }

   // ======================= 显示液体开关（旁路存储） =======================

   /** 旁路开关文件：moddata/display/&lt;内容名&gt;.json。 */
   public static Path displayFile(Path projectRoot, String contentName) {
      return projectRoot.resolve("moddata").resolve("display").resolve(contentName + ".json");
   }

   /** 读开关；没有文件/读不出来一律当「开」（保持旧工程行为不变）。 */
   public static boolean isEnabled(Path projectRoot, String contentName) {
      try {
         if (projectRoot == null || contentName == null || contentName.isEmpty()) {
            return true;
         }
         Path f = displayFile(projectRoot, contentName);
         if (!Files.isRegularFile(f)) {
            return true;
         }
         JsonValue v = new JsonReader().parse(Files.readString(f, StandardCharsets.UTF_8));
         return v == null || !v.has(KEY_LIQUID_DISPLAY) || v.getBoolean(KEY_LIQUID_DISPLAY, true);
      } catch (Throwable ignored) {
         return true;
      }
   }

   /** 写开关（立刻落旁路文件，不进 content json）。 */
   public static void setEnabled(Path projectRoot, String contentName, boolean on) {
      try {
         if (projectRoot == null || contentName == null || contentName.isEmpty()) {
            return;
         }
         Path f = displayFile(projectRoot, contentName);
         if (f.getParent() != null) {
            Files.createDirectories(f.getParent());
         }
         JsonValue v = new JsonValue(ValueType.object);
         v.addChild(KEY_LIQUID_DISPLAY, new JsonValue(on));
         IOUtil.writeUtf8(f, v.toJson(OutputType.json));
      } catch (Throwable ignored) {
      }
   }

   /** 由方块 json 路径反查开关（参数页保存拿不到 mod 对象时用）：向上找到「content + mod.hjson」的工程根。 */
   public static boolean isEnabledForJson(Path jsonPath) {
      try {
         if (jsonPath == null) {
            return true;
         }
         String name = baseName(jsonPath);
         Path p = jsonPath.getParent();
         while (p != null) {
            if (Files.isDirectory(p.resolve("content")) && Files.isRegularFile(p.resolve("mod.hjson"))) {
               return isEnabled(p, name);
            }
            p = p.getParent();
         }
      } catch (Throwable ignored) {
      }
      return true;
   }

   private static String baseName(Path p) {
      String n = p.getFileName().toString();
      int dot = n.lastIndexOf('.');
      return dot > 0 ? n.substring(0, dot) : n;
   }

   // ======================= 配方 → 液体名单 =======================

   /**
    * 按「消耗在前、产出在后」的叠放顺序收集液体名（去重，最多 MAX_LAYERS 个）。
    * 与 ParamEditorUI 写回的键完全对齐：consumes.liquid（旧单数）/ consumes.liquids（多行）/
    * consumes.liquidsBoost（加成液体），产出 outputLiquid（旧单数）/ outputLiquids（多行）。
    * 说明：consumes.coolant 只写 amount/optional/booster、没有液体名（引擎按"任意冷却液"过滤），
    * 无法对应到具体液体，故不参与。
    */
   private static List<String> recipeLiquids(JsonValue root) {
      List<String> out = new ArrayList<>();
      JsonValue consumes = root.get("consumes");
      if (consumes != null && consumes.isObject()) {
         addStack(out, consumes.get("liquid"));
         addStack(out, consumes.get("liquids"));
         addStack(out, consumes.get("liquidsBoost"));
      }
      addStack(out, root.get("outputLiquid"));
      addStack(out, root.get("outputLiquids"));
      return out;
   }

   private static void addStack(List<String> out, JsonValue v) {
      if (v == null) {
         return;
      }
      if (v.isArray()) {
         for (JsonValue c = v.child; c != null; c = c.next) {
            addOne(out, c);
         }
      } else {
         addOne(out, v);
      }
   }

   private static void addOne(List<String> out, JsonValue v) {
      if (v == null) {
         return;
      }
      String name = null;
      if (v.isObject()) {
         name = v.getString("liquid", null);
      } else if (v.isString()) {
         name = v.asString();
      }
      if (name == null) {
         return;
      }
      // 引擎另一种写法是 "water/0.2"（液体名/每秒量），这里只取名字
      int slash = name.indexOf('/');
      if (slash >= 0) {
         name = name.substring(0, slash);
      }
      name = name.trim();
      if (name.isEmpty()) {
         return;
      }
      for (String s : out) {
         if (s.equals(name)) {
            return;
         }
      }
      if (out.size() < MAX_LAYERS) {
         out.add(name);
      }
   }

   // ======================= drawer 处理 =======================

   /**
    * 把液体层放进 drawer：
    *   · 已经是 DrawMulti → 就地重建它的 drawers 数组（液体层插在本体 DrawDefault 之前）；
    *   · 是单条渲染器（对象 / 字符串）→ 包一层 DrawMulti，液体层排在本体之前；
    *   · 没有 drawer → 新建 DrawMulti[液体层…, DrawDefault]（GenericCrafter 默认就是 DrawDefault，等价）。
    */
   private static boolean ensureDrawer(JsonValue root, List<String> liquids) {
      JsonValue drawer = root.get("drawer");
      if (drawer != null && drawer.isObject() && "DrawMulti".equals(drawer.getString("type", ""))) {
         JsonValue arr = drawer.get("drawers");
         if (arr == null || !arr.isArray()) {
            if (arr != null) {
               drawer.remove("drawers");
            }
            arr = new JsonValue(ValueType.array);
            drawer.addChild("drawers", arr);
         }
         return rebuildLayers(arr, liquids);
      }

      // 单条 drawer 本身就是液体层（工厂上基本不会出现，但要处理对，别画重一层）：
      // 它没有本体，直接换成「液体层多层」，关掉时再由 stripLayers 补回 DrawDefault。
      if (isType(drawer, "DrawLiquidTile")) {
         JsonValue multi = new JsonValue(ValueType.object);
         multi.addChild("type", new JsonValue("DrawMulti"));
         JsonValue arr0 = new JsonValue(ValueType.array);
         multi.addChild("drawers", arr0);
         for (String liq : liquids) {
            arr0.addChild(tile(liq));
            arr0.size++;
         }
         root.remove("drawer");
         root.addChild("drawer", multi);
         return true;
      }

      JsonValue body = null;
      if (drawer != null) {
         if (drawer.isString()) {
            body = new JsonValue(drawer.asString());
         } else if (drawer.isObject()) {
            // 重新解析一份干净副本：原节点还挂在上面的链表上，直接搬会带上旧 next/prev
            body = new JsonReader().parse(drawer.toJson(OutputType.json));
         } else {
            return false;
         }
      }

      JsonValue multi = new JsonValue(ValueType.object);
      multi.addChild("type", new JsonValue("DrawMulti"));
      JsonValue arr = new JsonValue(ValueType.array);
      multi.addChild("drawers", arr);
      for (String liq : liquids) {
         arr.addChild(tile(liq));
         arr.size++;
      }
      if (body != null) {
         body.name = null;
         arr.addChild(body);
         arr.size++;
      } else {
         JsonValue def = new JsonValue(ValueType.object);
         def.addChild("type", new JsonValue("DrawDefault"));
         arr.addChild(def);
         arr.size++;
      }
      root.remove("drawer");
      root.addChild("drawer", multi);
      return true;
   }

   /** 重建液体层：清掉旧 DrawLiquidTile → 插在本体 DrawDefault 之前（没有本体就插到最前）。 */
   private static boolean rebuildLayers(JsonValue arr, List<String> liquids) {
      boolean changed = false;
      for (int i = arr.size - 1; i >= 0; i--) {
         JsonValue e = arr.get(i);
         if (isType(e, "DrawLiquidTile")) {
            arr.remove(i);
            changed = true;
         }
      }
      int at = indexOfType(arr, "DrawDefault");
      if (at < 0) {
         at = 0;
      }
      for (String liq : liquids) {
         insert(arr, at, tile(liq));
         at++;
         changed = true;
      }
      return changed;
   }

   /** 关掉显示：摘掉全部液体层；单条 drawer 本身就是液体层时换成 DrawDefault（别把本体画丢了）。 */
   private static boolean stripLayers(JsonValue root) {
      JsonValue drawer = root.get("drawer");
      if (drawer == null) {
         return false;
      }
      if (drawer.isObject() && "DrawMulti".equals(drawer.getString("type", ""))) {
         JsonValue arr = drawer.get("drawers");
         if (arr == null || !arr.isArray()) {
            return false;
         }
         boolean changed = false;
         for (int i = arr.size - 1; i >= 0; i--) {
            if (isType(arr.get(i), "DrawLiquidTile")) {
               arr.remove(i);
               changed = true;
            }
         }
         if (changed && arr.size == 0) {
            // 层全被摘光了（原本只有液体层，没有本体）：补回 DrawDefault，别让方块变成隐形
            root.remove("drawer");
            JsonValue def = new JsonValue(ValueType.object);
            def.addChild("type", new JsonValue("DrawDefault"));
            root.addChild("drawer", def);
         }
         return changed;
      }
      if (isType(drawer, "DrawLiquidTile")) {
         root.remove("drawer");
         JsonValue def = new JsonValue(ValueType.object);
         def.addChild("type", new JsonValue("DrawDefault"));
         root.addChild("drawer", def);
         return true;
      }
      return false;
   }

   private static JsonValue tile(String liquid) {
      JsonValue v = new JsonValue(ValueType.object);
      v.addChild("type", new JsonValue("DrawLiquidTile"));
      v.addChild("drawLiquid", new JsonValue(liquid));
      return v;
   }

   /** 渲染器条目可能是对象（{"type":"DrawDefault"}）也可能是字符串（"DrawDefault"），两种都认。 */
   private static boolean isType(JsonValue e, String type) {
      if (e == null) {
         return false;
      }
      if (e.isObject()) {
         return type.equals(e.getString("type", ""));
      }
      return e.isString() && type.equals(e.asString());
   }

   private static int indexOfType(JsonValue arr, String type) {
      if (arr == null) {
         return -1;
      }
      for (int i = 0; i < arr.size; i++) {
         if (isType(arr.get(i), type)) {
            return i;
         }
      }
      return -1;
   }

   /** 在指定下标前插入节点（arc 的 addChild 只能追加，且不维护 size ⇒ 这里手工接链并补 size）。 */
   private static void insert(JsonValue arr, int index, JsonValue value) {
      value.name = null;
      value.parent = arr;
      value.prev = null;
      value.next = null;
      if (arr.child == null || index >= arr.size) {
         arr.addChild(value);
         arr.size++;
         return;
      }
      JsonValue at = arr.get(index);
      value.next = at;
      value.prev = at.prev;
      if (at.prev != null) {
         at.prev.next = value;
      } else {
         arr.child = value;
      }
      at.prev = value;
      arr.size++;
   }
}
