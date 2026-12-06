package newtest;

import arc.audio.Sound;
import arc.scene.ui.Dialog;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.layout.Table;
import arc.struct.OrderedMap;
import arc.util.serialization.Json;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.Jval;
import arc.util.serialization.Jval.Jformat;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Map.Entry;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.entities.bullet.LaserBulletType;
import mindustry.entities.bullet.LightningBulletType;
import mindustry.entities.bullet.LiquidBulletType;
import mindustry.mod.ClassMap;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.type.weather.ParticleWeather;

public class ProjectCheckUI {
   private static final Json json = new Json();
   private static Set<String> soundNameCache;
   private static Path checkedRoot;

   public static void show(ModState var0) {
      BaseInfoDialog(analyze(var0), var0.name);
   }

   public static void packWithCheck(ModState var0) {
      List<ProjectCheckUI.Issue> var1 = analyze(var0);
      int var2 = 0;
      int var3 = 0;

      for (ProjectCheckUI.Issue var5 : var1) {
         if (var5.level.equals("错误")) {
            var2++;
         } else {
            var3++;
         }
      }

      if (var2 > 0) {
         int var11 = var3;
         Dialog var6 = new Dialog("");
         var6.setFillParent(false);
         Table var7 = var6.cont;
         var7.defaults().pad(4.0F);
         var7.add("[scarlet]自检发现 " + var2 + " 个错误[]，打包后游戏很可能无法加载这个 mod。").left().row();
         Table var8 = new Table();

         for (ProjectCheckUI.Issue var10 : var1) {
            if (var10.level.equals("错误")) {
               var8.add("[scarlet]错误[] " + var10.file).left().padTop(4.0F).row();
               var8.add("[lightgray]" + var10.text + "[]").width(600.0F).wrap().left().padLeft(12.0F).padBottom(4.0F).row();
            }
         }

         ScrollPane var12 = new ScrollPane(var8);
         var12.setScrollingDisabled(false, false);
         var7.add(var12).width(UIUtil.fitW(640.0F)).height(UIUtil.fitH(300.0F)).row();
         B.button(var6.buttons, "仍然打包", "Pack Anyway", () -> {
            var6.hide();
            doPack(var0, var11);
         }, 150.0F, 46.0F).pad(6.0F);
         B.button(var6.buttons, "返回修改", "Cancel", var6::hide, 130.0F, 46.0F).pad(6.0F);
         var6.show();
      } else {
         doPack(var0, var3);
      }
   }

   private static void doPack(ModState var0, int var1) {
      try {
         Path var2 = ModMaker.packToMods(var0);
         Vars.ui
            .showInfo(
               "已打包: "
                  + var0.name
                  + ".jar\n位置: "
                  + Vars.modDirectory.file().getAbsolutePath()
                  + "\n已备份: "
                  + var2
                  + "\n\n重启游戏后生效（本局游戏仍加载旧 jar，需要退出重进）"
            );
      } catch (Exception var5) {
         Vars.ui.showInfo("打包失败: " + var5);
      }
   }

   public static List<ProjectCheckUI.Issue> analyze(ModState var0) {
      return analyzeDir(ModManager.projectRoot(var0), var0 == null ? "" : var0.name);
   }

   public static List<ProjectCheckUI.Issue> analyzeDir(Path var0, String var1) {
      ArrayList var2 = new ArrayList();
      if (var0 == null) {
         return var2;
      } else {
         checkedRoot = var0;
         checkScripts(var0, var2);
         checkContentDir(var0, var2);
         checkSprites(var0, var2);
         checkDuplicateNames(var0, var2);
         checkModHjson(var0, var2);
         checkSounds(var0, var2);
         return var2;
      }
   }

   private static void checkSounds(Path var0, List<ProjectCheckUI.Issue> var1) {
      Path var2 = var0.resolve("sounds");
      Path var3 = var0.resolve("music");
      checkAudioDir(var2, "sounds", var1);
      checkAudioDir(var3, "music", var1);
   }

   private static void checkAudioDir(Path var0, String var1, List<ProjectCheckUI.Issue> var2) {
      if (Files.isDirectory(var0)) {
         try (Stream<Path> var3 = Files.list(var0)) {
            Iterator<Path> var3i = var3.filter(var0x -> Files.isRegularFile(var0x)).iterator();
            while (var3i.hasNext()) {
               Path var5 = var3i.next();
               String var6 = var5.getFileName().toString().toLowerCase();
               if (!var6.endsWith(".ogg")
                  && !var6.endsWith(".mp3")
                  && (var6.endsWith(".wav") || var6.endsWith(".flac") || var6.endsWith(".m4a") || var6.endsWith(".aac"))) {
                  var2.add(
                     new ProjectCheckUI.Issue(
                        "错误", var1 + "/" + var5.getFileName(), "游戏音频加载器只支持 .ogg / .mp3，这个格式不会被加载（表现为「设了音效但没声音」）。请转成 .ogg 或 .mp3 后再放进 " + var1 + "/。"
                     )
                  );
               }
            }
         } catch (Exception var9) {
         }
      }
   }

   private static void checkScripts(Path var0, List<ProjectCheckUI.Issue> var1) {
      Path var2 = var0.resolve("scripts");
      if (Files.isDirectory(var2)) {
         ArrayList<String> var3 = new ArrayList<>();

         try (Stream<Path> var4 = Files.list(var2)) {
            var4.filter(var0x -> Files.isRegularFile(var0x))
               .map(var0x -> var0x.getFileName().toString())
               .filter(var0x -> var0x.toLowerCase().endsWith(".js"))
               .sorted()
               .forEach(var3::add);
         } catch (Exception var9) {
         }

         if (var3.size() > 1 && !var3.contains("main.js")) {
            var1.add(
               new ProjectCheckUI.Issue(
                  "错误",
                  "scripts/",
                  "有 "
                     + var3.size()
                     + " 个 .js 但没有 main.js。游戏只会在存在多个脚本时加载 scripts/main.js，其余脚本全部不会执行。请把要执行的脚本改名为 main.js，或在 main.js 里用 require(\"xxx\") 引入它们。当前文件: "
                     + String.join(", ", var3)
               )
            );
         }
      }
   }

   private static void checkContentDir(Path var0, List<ProjectCheckUI.Issue> var1) {
      Path var2 = var0.resolve("content");
      if (Files.isDirectory(var2)) {
         Path var3 = var2.resolve("bullets");
         if (Files.isDirectory(var3)) {
            ArrayList<String> var4 = new ArrayList<>();

            try (Stream<Path> var5 = Files.list(var3)) {
               var5.filter(var0x -> Files.isRegularFile(var0x)).forEach(var1x -> var4.add(var1x.getFileName().toString()));
            } catch (Exception var18) {
            }

            if (!var4.isEmpty()) {
               var1.add(
                  new ProjectCheckUI.Issue(
                     "错误",
                     "content/bullets/",
                     "弹药不支持独立内容文件。游戏没有为弹药类型注册解析器，这里的文件会让**整个 mod 加载失败**。弹药必须内联写在炮塔的 ammoTypes 或单位武器的 bullet 里。请删除该目录下的文件: " + String.join(", ", var4)
                  )
               );
            }
         }

         Path var19 = var2.resolve("blocks");
         if (Files.isDirectory(var19)) {
            try (Stream<Path> var20 = Files.list(var19)) {
               Iterator<Path> var20i = var20.iterator();
               while (var20i.hasNext()) {
                  Path var7 = var20i.next();
                  String var8 = IOUtil.readUtf8(var7);
                  if (var8 != null) {
                     String var9 = rootType(var8);
                     if ("liquid".equalsIgnoreCase(var9)) {
                        var1.add(
                           new ProjectCheckUI.Issue(
                              "错误", "content/blocks/" + var7.getFileName(), "这是液体（type: liquid）却放在 content/blocks 下，游戏会按方块解析并报错。应放到 content/liquids/。"
                           )
                        );
                     }
                  }
               }
            } catch (Exception var16) {
            }
         }

         try (Stream<Path> var21 = Files.walk(var2)) {
            Iterator<Path> var21i = var21.filter(var0x -> Files.isRegularFile(var0x)).iterator();
            while (var21i.hasNext()) {
               Path var23 = var21i.next();
               String var24 = var23.getFileName().toString().toLowerCase();
               if (var24.endsWith(".json") || var24.endsWith(".hjson")) {
                  checkOneContent(var0, var23, var1);
               }
            }
         } catch (Exception var14) {
         }
      }
   }

   private static void checkOneContent(Path var0, Path var1, List<ProjectCheckUI.Issue> var2) {
      String var3 = var0.relativize(var1).toString().replace('\\', '/');
      String var4 = IOUtil.readUtf8(var1);
      if (var4 == null || var4.trim().isEmpty()) {
         var2.add(new ProjectCheckUI.Issue("错误", var3, "文件为空或无法读取。"));
      } else if (!ContentJson.isValidObject(var4)) {
         var2.add(new ProjectCheckUI.Issue("错误", var3, "不是合法的 json/hjson 对象（语法错误），游戏会加载失败。"));
      } else {
         String var5 = var1.getFileName().toString().replaceFirst("\\.[^.]+$", "");
         if (!var5.matches("[A-Za-z0-9_-]+")) {
            var2.add(new ProjectCheckUI.Issue("错误", var3, "文件名含非法字符（内容名只能用字母/数字/下划线/横线）。打包时会自动改名。"));
         }

         if (var5.contains(".")) {
            var2.add(new ProjectCheckUI.Issue("警告", var3, "文件名含 '.'；游戏取贴图名时会截断到第一个 '.' 之前，可能导致贴图对不上。"));
         }

         JsonValue var6;
         try {
            var6 = new JsonReader().parse(Jval.read(var4).toString(Jformat.plain));
         } catch (Throwable var9) {
            var2.add(new ProjectCheckUI.Issue("错误", var3, "解析失败: " + var9.getMessage()));
            return;
         }

         if (var6 != null && var6.isObject()) {
            String var7 = var6.getString("type", null);
            if (var7 != null && !var7.isEmpty()) {
               Class var8 = resolveType(var7);
               if (var8 == null) {
                  var2.add(
                     new ProjectCheckUI.Issue(
                        "错误",
                        var3,
                        "type=\"" + var7 + "\" 不是游戏认识的类型名，该内容无法加载。（可用类型见 classmap：如 Wall/ItemTurret/Conveyor/Drill/GenericCrafter/Flying/mech/legs/naval…）"
                     )
                  );
               } else {
                  checkFields(var6, var8, var3, "", var2);
               }
            } else if (!isVanillaItemPatch(var5, var3)) {
               var2.add(new ProjectCheckUI.Issue("警告", var3, "没有 type 字段。方块默认按 Block 解析（不会做任何事），其他类型会失败。"));
            }
         } else {
            var2.add(new ProjectCheckUI.Issue("错误", var3, "根节点必须是对象。"));
         }
      }
   }

   /**
    * content/items/&lt;名&gt;.json 不带 type 且该名字能命中原版物品 ⇒ 这是「原版物品 patch」（改色时自动生成），
    * 引擎按补丁处理、不新建内容，不该报「没有 type 字段」的警告。
    */
   private static boolean isVanillaItemPatch(String var0, String var1) {
      if (!var1.startsWith("content/items/")) {
         return false;
      }
      try {
         mindustry.type.Item var2 = Vars.content.item(var0);
         return var2 != null;
      } catch (Throwable var3) {
         return false;
      }
   }

   private static void checkFields(JsonValue var0, Class<?> var1, String var2, String var3, List<ProjectCheckUI.Issue> var4) {      OrderedMap var5;
      try {
         var5 = json.getFields(var1);
      } catch (Throwable var8) {
         return;
      }

      for (JsonValue var6 = var0.child; var6 != null; var6 = var6.next) {
         String var7 = var6.name;
         if (var7 != null
            && !var7.equals("name")
            && !var7.equals("description")
            && !var7.equals("type")
            && !var7.equals("research")
            && !var7.equals("add")
            && !var7.equals("consumes")
            && !var7.equals("spriteScaleX")
            && !var7.equals("spriteScaleY")
            && !var7.equals("spriteRotation")
            // 11/7：编辑器私有字段（引擎顶层类没有，但由 writeAnimSpec / 贴图系统消费），
            // 不属于「静默失效」的无效字段，避免项目自检对项目文件刷无意义警告。
            && !var7.equals("texLayers")
            && !var7.equals("texAnim")
            && !var7.equals("texWeapons")
            && !var7.equals("weaponBullets")
            && !var7.equals("animBaseType")
            // 12/1：单张弹药表（编辑器私有；写盘时只留派生出的 ammoTypes/liquidAmmoTypes/freeAmmoTypes）
            && !var7.equals("ammoRows")
            && !var7.equals("ammoShots")
            && !var7.equals("liquidAmmoAmounts")
            && !var7.equals("freeAmmoModes")
            && !var7.equals("freeAmmoPower")
            && !var7.equals("freeAmmoHeat")
            // 12/1(9)：整张弹药表逐行下发（运行时 TurretBarrel 读取）
            && !var7.equals("ammoTableRes")
            && !var7.equals("ammoTableBullets")
            && !var7.equals("ammoTableModes")
            && !var7.equals("ammoTablePower")
            && !var7.equals("ammoTableHeat")
            // 12/2：每门武器各自一张独立弹药表 —— 行归属（武器 key）与行自身数量
            && !var7.equals("ammoTableOwner")
            && !var7.equals("ammoTableCount")
            // 11/7 晚：内建分贴图被用户「删除」后的持久化标记（编辑器私有，引擎忽略）
            && !var7.equals("removedBuiltins")) {
            if (!var5.containsKey(var7)) {
               var4.add(
                  new ProjectCheckUI.Issue(
                     "警告", var2, "字段 \"" + (var3.isEmpty() ? var7 : var3 + "." + var7) + "\" 在 " + var1.getSimpleName() + " 上不存在，游戏会**静默忽略**它（你设的值不会生效）。"
                  )
               );
            } else {
               checkSoundValue(var6, var7, var2, var3, var4);
               recurse(var6, var1, var7, var2, var3.isEmpty() ? var7 : var3 + "." + var7, var4);
            }
         }
      }
   }

   private static void checkSoundValue(JsonValue var0, String var1, String var2, String var3, List<ProjectCheckUI.Issue> var4) {
      if (var1.endsWith("Sound") || var1.equals("sound")) {
         if (var0.isString()) {
            String var5 = var0.asString();
            if (var5 != null && !var5.trim().isEmpty()) {
               var5 = var5.trim();
               boolean var6 = soundNames().contains(var5);
               boolean var7 = projectHasSound(var5);
               if (!var6 && !var7) {
                  var4.add(
                     new ProjectCheckUI.Issue(
                        "警告",
                        var2,
                        "音效字段 \""
                           + (var3.isEmpty() ? var1 : var3 + "." + var1)
                           + "\" 的值 \""
                           + var5
                           + "\" 既不是内置音效名，工程 sounds/ 里也没有 "
                           + var5
                           + ".ogg/.mp3/.wav —— 游戏会静默忽略，表现为「设了音效但没声音」。请用「音效」按钮从词典挑一个内置名，或先导入同名音频。"
                     )
                  );
               } else if (var7 && !var6) {
                  var4.add(new ProjectCheckUI.Issue("警告", var2, "音效 \"" + var5 + "\" 是自定义音频。请确认它被打包了：文件需放在 sounds/ 下，且文件名（不含扩展名）与字段值一致。"));
               }
            }
         }
      }
   }

   private static Set<String> soundNames() {
      if (soundNameCache != null) {
         return soundNameCache;
      } else {
         HashSet var0 = new HashSet();

         try {
            for (Field var4 : Class.forName("mindustry.gen.Sounds").getFields()) {
               if (Modifier.isStatic(var4.getModifiers()) && Sound.class.isAssignableFrom(var4.getType())) {
                  var0.add(var4.getName());
               }
            }
         } catch (Throwable var5) {
         }

         soundNameCache = var0;
         return var0;
      }
   }

   private static boolean projectHasSound(String var0) {
      try {
         if (checkedRoot == null) {
            return false;
         }

         Path var1 = checkedRoot.resolve("sounds");
         if (!Files.isDirectory(var1)) {
            return false;
         }

         for (String var5 : new String[]{".ogg", ".mp3", ".wav"}) {
            if (Files.isRegularFile(var1.resolve(var0 + var5))) {
               return true;
            }
         }
      } catch (Throwable var6) {
      }

      return false;
   }

   private static void recurse(JsonValue var0, Class<?> var1, String var2, String var3, String var4, List<ProjectCheckUI.Issue> var5) {
      String var6 = null;
      boolean var7 = false;
      boolean var8 = false;
      switch (var2) {
         case "ammo":
         case "ammoTypes":
            var6 = "BulletType";
            var7 = true;
            break;
         case "bullet":
            var6 = "BulletType";
            break;
         case "weapons":
            var6 = "Weapon";
            var8 = true;
            break;
         case "requirements":
         case "researchRequirements":
            var6 = "ItemStack";
            var8 = true;
            break;
         case "abilities":
            var6 = "Ability";
            var8 = true;
            break;
         case "parts":
            var6 = "DrawPart";
            var8 = true;
            break;
         case "drawer":
            var6 = "DrawBlock";
            break;
         case "shoot":
            var6 = "ShootPattern";
            break;
         case "engines":
            var6 = "UnitEngine";
            var8 = true;
      }

      if (var6 != null) {
         Class var9 = ClassMap.classes.get(var6);
         if (var9 == null) {
            try {
               var9 = Class.forName("mindustry.type.UnitType$UnitEngine");
            } catch (Throwable var11) {
            }
         }

         if (var9 != null) {
            if (var7 && var0.isObject()) {
               for (JsonValue var13 = var0.child; var13 != null; var13 = var13.next) {
                  if (var13.isObject()) {
                     checkFields(var13, resolvePolymorphic(var13, var9), var3, var4 + "." + var13.name, var5);
                  }
               }
            } else if (var8 && var0.isArray()) {
               for (JsonValue var12 = var0.child; var12 != null; var12 = var12.next) {
                  if (var12.isObject()) {
                     checkFields(var12, resolvePolymorphic(var12, var9), var3, var4, var5);
                  }
               }
            } else if (var0.isObject()) {
               checkFields(var0, resolvePolymorphic(var0, var9), var3, var4, var5);
            }
         }
      }
   }

   private static Class<?> resolvePolymorphic(JsonValue var0, Class<?> var1) {
      if (var0 != null && var0.isObject()) {
         String var2 = var0.getString("type", null);
         if (var2 != null && !var2.isEmpty()) {
            Class var3 = resolveType(var2);
            if (var3 != null) {
               return var3;
            }
         }
      }

      return var1;
   }

   static Class<?> resolveType(String var0) {
      String var1 = var0.isEmpty() ? var0 : (Character.isLowerCase(var0.charAt(0)) ? Character.toUpperCase(var0.charAt(0)) + var0.substring(1) : var0);
      Class var2 = ClassMap.classes.get(var1);
      if (var2 == null) {
         var2 = ClassMap.classes.get(var0);
      }

      if (var2 != null) {
         return var2;
      } else if (var0.startsWith("newtest.")) {
         try {
            return Class.forName(var0);
         } catch (Throwable var5) {
            if (var0.contains("Laser")) {
               return LaserBulletType.class;
            } else if (var0.contains("Lightning")) {
               return LightningBulletType.class;
            } else {
               return var0.contains("Liquid") ? LiquidBulletType.class : null;
            }
         }
      } else {
         switch (var0) {
            case "flying":
            case "Flying":
            case "mech":
            case "legs":
            case "naval":
            case "tank":
            case "crawl":
            case "missile":
            case "payload":
            case "tether":
            case "hover":
               return UnitType.class;
            case "material":
            case "item":
               return Item.class;
            case "status":
               return StatusEffect.class;
            case "weather":
               return ParticleWeather.class;
            case "liquid":
               return Liquid.class;
            default:
               return null;
         }
      }
   }

   private static String rootType(String var0) {
      try {
         JsonValue var1 = new JsonReader().parse(Jval.read(var0).toString(Jformat.plain));
         return var1 == null ? null : var1.getString("type", null);
      } catch (Throwable var2) {
         return null;
      }
   }

   private static void checkSprites(Path var0, List<ProjectCheckUI.Issue> var1) {
      Path var2 = var0.resolve("sprites");
      if (Files.isDirectory(var2)) {
         LinkedHashSet<String> var3 = new LinkedHashSet<>();

         try (Stream<Path> var4 = Files.walk(var2)) {
            Iterator<Path> var4i = var4.filter(var0x -> Files.isRegularFile(var0x)).iterator();
            while (var4i.hasNext()) {
               Path var6 = var4i.next();
               String var7 = var6.getFileName().toString();
               if (var7.toLowerCase().endsWith(".png")) {
                  String var8 = var7.substring(0, var7.length() - 4);
                  int var9 = var8.indexOf(46);
                  String var10 = var9 >= 0 ? var8.substring(0, var9) : var8;
                  if (var8.contains(".")) {
                     var1.add(new ProjectCheckUI.Issue("警告", "sprites/" + var7, "文件名含 '.'；游戏把贴图键名截断到第一个 '.' 之前，会变成 \"" + var10 + "\"，与其它同名贴图冲突。"));
                  }

                  if (!var10.matches("[A-Za-z0-9_-]+")) {
                     var1.add(new ProjectCheckUI.Issue("错误", "sprites/" + var7, "贴图名含非法字符（只能用字母/数字/下划线/横线）。"));
                  }

                  var3.add(var10.toLowerCase());
               }
            }
         } catch (Exception var13) {
         }
      }
   }

   private static void checkDuplicateNames(Path var0, List<ProjectCheckUI.Issue> var1) {
      Path var2 = var0.resolve("content");
      if (Files.isDirectory(var2)) {
         HashMap<String, List<String>> var3 = new HashMap<>();

         try (Stream<Path> var4 = Files.walk(var2)) {
            Iterator<Path> var4i = var4.filter(var0x -> Files.isRegularFile(var0x)).iterator();
            while (var4i.hasNext()) {
               Path var6 = var4i.next();
               String var7 = var6.getFileName().toString().toLowerCase();
               if (var7.endsWith(".json") || var7.endsWith(".hjson")) {
                  String var8 = var6.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                  var3.computeIfAbsent(var8, var0x -> new ArrayList<>()).add(var0.relativize(var6).toString().replace('\\', '/'));
               }
            }
         } catch (Exception var11) {
         }

         for (Entry<String, List<String>> var13 : var3.entrySet()) {
            if (((List)var13.getValue()).size() > 1) {
               var1.add(
                  new ProjectCheckUI.Issue(
                     "错误",
                     String.join(" , ", (Iterable<? extends CharSequence>)var13.getValue()),
                     "内容名 \"" + (String)var13.getKey() + "\" 重复（内容名 = 文件名，不含扩展名）。同名内容会互相覆盖，请改名。"
                  )
               );
            }
         }
      }
   }

   private static void checkModHjson(Path var0, List<ProjectCheckUI.Issue> var1) {
      Path var2 = var0.resolve("mod.hjson");
      if (!Files.isRegularFile(var2)) {
         var1.add(new ProjectCheckUI.Issue("错误", "mod.hjson", "缺少 mod.hjson，游戏不会识别这个 mod。"));
      } else {
         String var3 = IOUtil.readUtf8(var2);
         if (var3 != null && !var3.trim().isEmpty()) {
            if (var3.charAt(0) == '\ufeff') {
               var1.add(new ProjectCheckUI.Issue("错误", "mod.hjson", "文件带 UTF-8 BOM，游戏会解析失败。请另存为不带 BOM 的 UTF-8。"));
            }

            try {
               Jval var4 = Jval.read(var3);
               if (var4 == null || !var4.isObject()) {
                  var1.add(new ProjectCheckUI.Issue("错误", "mod.hjson", "不是合法对象。"));
               } else if (!var4.has("name")) {
                  var1.add(new ProjectCheckUI.Issue("警告", "mod.hjson", "缺少 name 字段。"));
               }
            } catch (Throwable var5) {
               var1.add(new ProjectCheckUI.Issue("错误", "mod.hjson", "解析失败: " + var5.getMessage()));
            }

            if (!Files.isRegularFile(var0.resolve("preview.png")) && !Files.isRegularFile(var0.resolve("icon.png"))) {
               var1.add(new ProjectCheckUI.Issue("警告", "preview.png", "缺少预览图，mod 列表里不会显示图标。"));
            }
         } else {
            var1.add(new ProjectCheckUI.Issue("错误", "mod.hjson", "文件为空。"));
         }
      }
   }

   private static void BaseInfoDialog(List<ProjectCheckUI.Issue> var0, String var1) {
      int var2 = 0;
      int var3 = 0;

      for (ProjectCheckUI.Issue var5 : var0) {
         if (var5.level.equals("错误")) {
            var2++;
         } else {
            var3++;
         }
      }

      Dialog var11 = new Dialog("");
      var11.setFillParent(false);
      Table var12 = var11.cont;
      var12.defaults().pad(4.0F);
      var12.add("工程自检 - " + var1).left().padBottom(6.0F).row();
      String var6 = var2 == 0 && var3 == 0 ? "[green]未发现问题[]，可以直接打包。" : "[accent]错误 " + var2 + " 条[]  [lightgray]警告 " + var3 + " 条[]";
      var12.add(var6).left().padBottom(6.0F).row();
      if (var0.isEmpty()) {
         var12.add("[lightgray]已检查：脚本目录、内容类型与字段名、贴图键名、内容重名、mod.hjson。[]").width(620.0F).wrap().left();
      } else {
         Table var7 = new Table();

         for (ProjectCheckUI.Issue var9 : var0) {
            String var10 = var9.level.equals("错误") ? "[scarlet]" : "[orange]";
            var7.add(var10 + var9.level + "[] " + var9.file).left().padTop(4.0F).row();
            var7.add("[lightgray]" + var9.text + "[]").width(620.0F).wrap().left().padLeft(12.0F).padBottom(4.0F).row();
         }

         ScrollPane var13 = new ScrollPane(var7);
         var13.setScrollingDisabled(false, false);
         var12.add(var13).width(UIUtil.fitW(660.0F)).height(UIUtil.fitH(380.0F)).row();
         var12.add("[lightgray]提示：Mindustry 会静默忽略不认识的字段，所以「警告」类问题在游戏里表现为“我设了没效果”。[]").width(660.0F).wrap().left().padTop(4.0F).row();
      }

      B.button(var11.buttons, "关闭", "Close", var11::hide, 110.0F, 46.0F).pad(6.0F);
      var11.show();
   }

   static class Issue {
      final String level;
      final String file;
      final String text;

      Issue(String var1, String var2, String var3) {
         this.level = var1;
         this.file = var2;
         this.text = var3;
      }
   }
}
