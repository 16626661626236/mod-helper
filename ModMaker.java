/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  arc.files.Fi
 *  arc.graphics.Pixmap
 *  arc.graphics.PixmapIO
 *  arc.util.Log
 *  mindustry.core.Version
 */
package newtest;

import arc.files.Fi;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.util.Log;
import arc.util.serialization.Json;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonWriter.OutputType;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import mindustry.core.Version;
import newtest.BlockFolder;
import newtest.BulletFolder;
import newtest.BundleFolder;
import newtest.ContentJson;
import newtest.IOUtil;
import newtest.ItemFolder;
import newtest.LiquidFolder;
import newtest.MapFolder;
import newtest.ModFolder;
import newtest.ModManager;
import newtest.ModState;
import newtest.PaintUI;
import newtest.SchematicFolder;
import newtest.ScriptFolder;
import newtest.SoundEffectsFolder;
import newtest.SoundFolder;
import newtest.StatusFolder;
import newtest.UnitFolder;
import newtest.WeatherFolder;

public class ModMaker {
    private static final ModFolder[] FOLDERS = new ModFolder[]{new BlockFolder(), new TurretFolder(), new UnitFolder(), new BulletFolder(), new ItemFolder(), new LiquidFolder(), new StatusFolder(), new WeatherFolder(), new ScriptFolder(), new BundleFolder(), new MapFolder(), new SoundFolder(), new SoundEffectsFolder(), new SchematicFolder()};
    public static final List<String> skippedSprites = new ArrayList<String>();

    public static ModFolder[] folders() {
        return FOLDERS;
    }

    public static Path documentsPath() {
        return IOUtil.documentsPath();
    }

    public static Path baseDir() {
        return ModMaker.documentsPath().resolve("ModMaker");
    }

    public static void generateSkeleton(ModState modState) throws IOException {
        Path path = ModManager.projectRoot(modState);
        Files.createDirectories(path, new FileAttribute[0]);
        IOUtil.writeUtf8(path.resolve("mod.hjson"), ModMaker.buildHjson(modState));
        for (ModFolder modFolder : FOLDERS) {
            modFolder.ensure(path);
        }
    }

    public static String buildHjson(ModState modState) {
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append("displayName: \"").append(ModMaker.esc(modState.displayName != null && !modState.displayName.isEmpty() ? modState.displayName : modState.name)).append("\"\n");
        stringBuilder.append("author: \"").append(ModMaker.esc(modState.author == null ? "" : modState.author)).append("\"\n");
        stringBuilder.append("name: \"").append(ModMaker.esc(modState.name)).append("\"\n");
        // main 字段优先级：用户手填 > 含科技树时注入 ModTechTree（同时兼容简介）> showIntro=true 注入 ModIntroMain > 纯内容 mod 不写 main
        String effectiveMain = modState.main;
        if (effectiveMain == null || effectiveMain.isEmpty()) {
            if (ModMaker.hasTechTrees(modState)) {
                effectiveMain = "newtest.ModTechTree";
            } else if (modState.showIntro) {
                effectiveMain = "newtest.ModIntroMain";
            } else if (ModMaker.hasCustomBlockClass(modState)) {
                // 三效合一加成方块是自定义 Java 类：引擎只在 mod 有 main 时才 loadJar 把
                // jar 加进 mods.mainLoader()，ContentParser 才能 Class.forName 到这个类。
                // 没有 main 的纯内容 mod 必须兜底注入一个 main，否则方块会退化成普通 Block。
                // ModTechTree 构造只注册事件、无科技树时直接跳过，作为空 main 是安全的。
                effectiveMain = "newtest.ModTechTree";
            }
        }
        if (effectiveMain != null && !effectiveMain.isEmpty()) {
            stringBuilder.append("main: \"").append(ModMaker.esc(effectiveMain)).append("\"\n");
        }
        stringBuilder.append("description: \"").append(ModMaker.esc(modState.description == null ? "" : modState.description)).append("\"\n");
        stringBuilder.append("version: \"").append(ModMaker.esc(modState.version != null && !modState.version.isEmpty() ? modState.version : "1.0")).append("\"\n");
        stringBuilder.append("minGameVersion: ").append(ModMaker.esc((String)(modState.minGameVersion != null && !modState.minGameVersion.isEmpty() ? modState.minGameVersion : Version.build + "." + Version.revision))).append("\n");
        return stringBuilder.toString();
    }

    /**
     * 判断目标 mod 工程是否有「自定义 Java 方块类」内容（三效合一加成方块）。
     * 这类 content 必须让生成模组带 main 才能被引擎的 mods.mainLoader() 加载。
     */
   static boolean hasCustomBlockClass(ModState modState) {
      return modRootHasBuffBlocks(ModManager.projectRoot(modState));
   }

   /** 工程里是否存在加成方块（三合一或旧的单效果，后者打包时会自动迁移成三合一）。 */
   static boolean modRootHasBuffBlocks(Path root) {
      Path blocks = root.resolve("content").resolve("blocks");
      if (!Files.isDirectory(blocks)) return false;
      try (Stream<Path> s = Files.list(blocks)) {
         return s.filter(p -> p.toString().endsWith(".json")).anyMatch(p -> {
            try {
               String t = Files.readString(p, StandardCharsets.UTF_8);
               return t.contains("TripleBuffProjector") || t.contains("\"ForceProjector\"")
                  || t.contains("\"MendProjector\"") || t.contains("\"OverdriveProjector\"");
            } catch (Exception e) {
               return false;
            }
         });
      } catch (Exception e) {
         return false;
      }
   }

   /** 判断目标 mod 工程是否包含科技树数据（moddata/techtrees/*.json）。 */
   static boolean hasTechTrees(ModState modState) {
        Path d = ModManager.projectRoot(modState).resolve("moddata").resolve("techtrees");
        if (!Files.isDirectory(d)) return false;
        try (Stream<Path> s = Files.list(d)) {
            return s.anyMatch(p -> p.toString().endsWith(".json"));
        } catch (Exception e) {
            return false;
        }
    }

    /** 把科技树 JSON 烘焙进目标 mod jar：techtrees/<id>.json + techtrees/_index.txt（供 ModTechTree 运行时读取）。 */
    static void bakeTechTrees(Path projectRoot, ZipOutputStream zipOut) {
        Path ttDir = projectRoot.resolve("moddata").resolve("techtrees");
        if (!Files.isDirectory(ttDir)) return;
        try (Stream<Path> ws = Files.list(ttDir)) {
            List<String> ids = new ArrayList<>();
            // 11/8 修复：多个科技树文件算出同一个 id（例如都叫 myMod）时，putNextEntry 会抛
            // "duplicate entry: techtrees/xxx.json"。这个异常发生在 ZipOutputStream 内部状态已经推进之后，
            // 会导致后续 closeEntry/写入全部错位、整个 jar 结构损坏 —— 用户看到的就是「编辑器点了打包，
            // 进游戏却还是旧内容」。这里做唯一化，绝不让重复条目进入 zip。
            java.util.Set<String> used = new java.util.HashSet<>();
            for (Path jf : ws.filter(p -> p.toString().endsWith(".json")).toList()) {
                try {
                    String text = IOUtil.readUtf8(jf);
                    if (text == null) continue;
                    TechTreeUI.TechTreeModel m = new Json().fromJson(TechTreeUI.TechTreeModel.class, text);
                    if (m == null || m.vanilla) continue;
                    String base = (m.id == null || m.id.isEmpty()) ? IOUtil.safeName(m.displayName) : m.id;
                    if (base == null || base.isEmpty()) base = "tree";
                    String id = base;
                    for (int n = 2; used.contains(id); n++) {
                        id = base + "-" + n;
                        if (n > 9999) break;
                    }
                    used.add(id);
                    zipOut.putNextEntry(new ZipEntry("techtrees/" + id + ".json"));
                    zipOut.write(text.getBytes(StandardCharsets.UTF_8));
                    zipOut.closeEntry();
                    ids.add(id);
                } catch (Throwable t) {
                    Log.err("科技树资源打包失败: " + jf, t);
                }
            }
            if (!ids.isEmpty()) {
                zipOut.putNextEntry(new ZipEntry("techtrees/_index.txt"));
                zipOut.write(String.join("\n", ids).getBytes(StandardCharsets.UTF_8));
                zipOut.closeEntry();
                Log.info("已将 " + ids.size() + " 棵科技树烘焙进 mod jar（运行时由 newtest.ModTechTree 加载）");
            }
        } catch (Throwable t) {
            Log.err("科技树资源烘焙失败", t);
        }
    }

    static String esc(String string) {
        if (string == null) {
            return "";
        }
        StringBuilder stringBuilder = new StringBuilder(string.length() + 8);
        block7: for (int i = 0; i < string.length(); ++i) {
            char c = string.charAt(i);
            switch (c) {
                case '\t': {
                    stringBuilder.append("\\t");
                    continue block7;
                }
                case '\n': {
                    stringBuilder.append("\\n");
                    continue block7;
                }
                case '\r': {
                    stringBuilder.append("\\r");
                    continue block7;
                }
                case '\"': {
                    stringBuilder.append("\\\"");
                    continue block7;
                }
                case '\\': {
                    stringBuilder.append("\\\\");
                    continue block7;
                }
                default: {
                    stringBuilder.append(c);
                }
            }
        }
        return stringBuilder.toString();
    }

    public static Path packToMods(ModState modState) throws IOException {
        skippedSprites.clear();
        Path path = ModManager.projectRoot(modState);
        ScriptFolder.ensureEntry(path.resolve("scripts"));
        Path path2 = ModMaker.backupProject(path);
        ModMaker.fixNameConsistency(path);
        ModMaker.sanitizeContentNames(path);
        ModMaker.ensureWeaponSprites(path);
        // 11/16 武器贴图烘焙已并入 packDir（在 dedupeWeaponSpriteNames 之后执行）：
        // 打包与「同步到 mods」两条路径共用同一套，避免同步路径只拆名不烘焙（唯一名武器留在未旋转状态）。
        // 液体/气体：打包前按最新 color 生成/重绘图标，确保打进 jar 后游戏内不是 ohno
        ContentUI.ensureFluidIcons(path);
        ModMaker.ensurePreview(path, modState);
        IOUtil.writeUtf8(path.resolve("mod.hjson"), ModMaker.buildHjson(modState));
        ModMaker.packDir(path, modState, true);
        return path2;
    }

    /**
     * 把武器贴图 png 与 json 参数对齐（打包前调用，幂等）：
     *   参数非默认 -> png = transformPixmap(.orig, spriteScaleX, spriteScaleY, spriteRotation)
     *   参数默认(1,1,0) 且有 .orig -> png 还原成 .orig
     *   没有 .orig -> 先把当前 png 备份成 .orig 再烘
     * 只处理 content 目录下 json 里 weapons[] 有 name 的条目，找不到 png 就跳过。
     */
    static void reconcileWeaponSprites(Path root) {
        Path content = root.resolve("content");
        if (!Files.isDirectory(content)) {
            return;
        }
        int done = 0;
        try (Stream<Path> walk = Files.walk(content)) {
            for (Path json : walk.filter(f -> Files.isRegularFile(f) && f.toString().endsWith(".json")).toList()) {
                try {
                    String text = IOUtil.readUtf8(json);
                    if (text == null) {
                        continue;
                    }
                    JsonValue rootJson = new JsonReader().parse(text);
                    JsonValue weapons = rootJson == null ? null : rootJson.get("weapons");
                    if (weapons == null || !weapons.isArray()) {
                        continue;
                    }
                    for (JsonValue w = weapons.child; w != null; w = w.next) {
                        String name = w.getString("name", "");
                        if (name.isEmpty()) {
                            continue;
                        }
                        float sx = w.getFloat("spriteScaleX", 1f);
                        float sy = w.getFloat("spriteScaleY", 1f);
                        float rot = w.getFloat("spriteRotation", 0f);
                        Path png = root.resolve("sprites").resolve(name + ".png");
                        if (!Files.exists(png)) {
                            png = root.resolve("sprites").resolve("units").resolve(name + ".png");
                        }
                        if (!Files.exists(png)) {
                            continue;
                        }
                        Path orig = png.resolveSibling(png.getFileName() + ".orig");
                        boolean identity = sx == 1f && sy == 1f && rot == 0f;
                        if (identity) {
                            if (Files.exists(orig)) {
                                Files.copy(orig, png, StandardCopyOption.REPLACE_EXISTING);
                                done++;
                            }
                            continue;
                        }
                        if (!Files.exists(orig)) {
                            Files.copy(png, orig, StandardCopyOption.REPLACE_EXISTING);
                        }
                        Pixmap src = new Pixmap(orig.toString());
                        Pixmap out = AmmoEditorUI.transformPixmap(src, sx, sy, rot);
                        PixmapIO.writePng(new Fi(png.toFile()), out);
                        src.dispose();
                        out.dispose();
                        done++;
                    }
                } catch (Throwable t) {
                    Log.err("武器贴图对齐失败: " + json, t);
                }
            }
        } catch (Throwable t) {
            Log.err("武器贴图对齐扫描失败", t);
        }
        if (done > 0) {
            Log.info("打包前已按 json 参数对齐 " + done + " 个武器贴图");
        }
    }

    /**
     * 11/16 武器贴图同名冲突修复（打包 / 同步兜底，幂等）：
     * 原版 mindustry.type.Weapon 没有 spriteRotation 字段，武器的视觉旋转只能靠打包前把它物理烘焙进
     * 与武器同名的 png（Weapon.load 用 Core.atlas.find(name) 取 region）。当多个单位的武器同名（模板默认
     * 都叫 "gun"）时，它们写同一个 png，reconcileWeaponSprites 里最后一个 identity（rot=0）写入会把
     * 其它单位烘焙好的旋转覆盖回未旋转——表现为「编辑器里旋转了，真正游玩时武器没转」。
     *
     * 本方法把发生同名冲突的武器各自改成「单位名-旧武器名」的唯一贴图名，并以旧贴图的 .orig 为源
     * 按本武器自己的 spriteScaleX/Y、spriteRotation 烘焙出独立 png，使每个单位的武器变换互不覆盖。
     * 仅当某贴图名被 &gt;1 个武器引用时才动作；唯一名（如 precept-weapon）与重跑均无改动。
     */
    static void dedupeWeaponSpriteNames(Path root) {
        Path content = root.resolve("content");
        if (!Files.isDirectory(content)) {
            return;
        }
        Path sprites = root.resolve("sprites");
        List<Path> jsons;
        try (Stream<Path> walk = Files.walk(content)) {
            jsons = walk.filter(f -> Files.isRegularFile(f) && f.toString().endsWith(".json")).toList();
        } catch (Throwable t) {
            Log.err("武器同名修复扫描失败", t);
            return;
        }
        // Pass 1：收集所有武器引用，并统计每个贴图名被引用次数
        List<Path> order = new ArrayList<>();
        Map<Path, JsonValue> roots = new HashMap<>();
        Map<String, Integer> refCount = new HashMap<>();
        for (Path json : jsons) {
            try {
                String text = IOUtil.readUtf8(json);
                if (text == null) continue;
                JsonValue rootJson = new JsonReader().parse(text);
                JsonValue weapons = rootJson == null ? null : rootJson.get("weapons");
                if (weapons == null || !weapons.isArray()) continue;
                boolean has = false;
                for (JsonValue w = weapons.child; w != null; w = w.next) {
                    String nm = w.getString("name", "");
                    if (nm.isEmpty()) continue;
                    refCount.merge(nm, 1, Integer::sum);
                    has = true;
                }
                if (has) { order.add(json); roots.put(json, rootJson); }
            } catch (Throwable t) {
                Log.err("武器同名修复读取失败: " + json, t);
            }
        }
        // Pass 2：仅对被多个武器引用的同名项做唯一化，并烘焙独立贴图
        Set<Path> dirty = new HashSet<>();
        int done = 0;
        for (Path json : order) {
            JsonValue rootJson = roots.get(json);
            JsonValue weapons = rootJson.get("weapons");
            for (JsonValue w = weapons.child; w != null; w = w.next) {
                String oldName = w.getString("name", "");
                if (oldName.isEmpty() || refCount.get(oldName) == null || refCount.get(oldName) <= 1) {
                    continue;
                }
                String unitName = rootJson.getString("name", "");
                if (unitName.isEmpty()) {
                    unitName = json.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                }
                String base = unitName + "-" + oldName;
                String newName = base;
                int suffix = 2;
                while (locateWeaponSprite(sprites, newName) != null && !newName.equals(oldName)) {
                    newName = base + "-" + suffix++;
                }
                Path oldOrig = locateWeaponOrig(sprites, oldName);
                Path oldPng = locateWeaponSprite(sprites, oldName);
                Path source = oldOrig != null ? oldOrig : oldPng;
                if (source == null) {
                    continue;
                }
                try {
                    Path newPngPath = sprites.resolve(newName + ".png");
                    Path newOrigPath = sprites.resolve(newName + ".png.orig");
                    Files.createDirectories(newPngPath.getParent());
                    if (!Files.exists(newOrigPath)) {
                        Files.copy(source, newOrigPath, StandardCopyOption.REPLACE_EXISTING);
                    }
                    float sx = w.getFloat("spriteScaleX", 1f);
                    float sy = w.getFloat("spriteScaleY", 1f);
                    float rot = w.getFloat("spriteRotation", 0f);
                    Pixmap srcPm = new Pixmap(newOrigPath.toString());
                    Pixmap outPm = AmmoEditorUI.transformPixmap(srcPm, sx, sy, rot);
                    PixmapIO.writePng(new Fi(newPngPath.toFile()), outPm);
                    srcPm.dispose();
                    outPm.dispose();
                    JsonValue nameField = w.get("name");
                    if (nameField != null) {
                        nameField.set(newName);
                    } else {
                        w.addChild("name", new JsonValue(newName));
                    }
                    dirty.add(json);
                    done++;
                } catch (Throwable t) {
                    Log.err("武器同名修复烘焙失败: " + json, t);
                }
            }
        }
        for (Path json : dirty) {
            try {
                IOUtil.writeUtf8(json, roots.get(json).toJson(OutputType.json));
            } catch (Throwable t) {
                Log.err("武器同名修复写回失败: " + json, t);
            }
        }
        if (done > 0) {
            Log.info("打包前已为 " + done + " 个同名武器拆分唯一贴图");
        }
    }

    // 与 reconcileWeaponSprites 的贴图定位同源：先 sprites/ 根，再 sprites/units/
    private static Path locateWeaponSprite(Path sprites, String name) {
        if (sprites == null || name == null || name.isEmpty()) return null;
        Path direct = sprites.resolve(name + ".png");
        if (Files.isRegularFile(direct)) return direct;
        Path underUnits = sprites.resolve("units").resolve(name + ".png");
        if (Files.isRegularFile(underUnits)) return underUnits;
        return null;
    }

    private static Path locateWeaponOrig(Path sprites, String name) {
        if (sprites == null || name == null || name.isEmpty()) return null;
        Path direct = sprites.resolve(name + ".png.orig");
        if (Files.isRegularFile(direct)) return direct;
        Path underUnits = sprites.resolve("units").resolve(name + ".png.orig");
        if (Files.isRegularFile(underUnits)) return underUnits;
        return null;
    }

    /**
     * 11/4 持续光束修复（打包 / 同步兜底，幂等）：
     * 遍历 content 下所有 json 的 weapons[]，若该武器引用的弹药是持续光束类
     * （ContinuousLaserBulletType / ContinuousFlameBulletType / ContinuousBulletType），
     * 且 weapon 节点没有显式 continuous 字段，则补 "continuous": true。
     *
     * 引擎实证：mindustry.type.Weapon.update 在 continuous=true 时，光束存活帧内
     * 每帧 mount.reload = reload（不会二次开火）并 mount.bullet.set(bulletX, bulletY)
     * （光束绑定开火点、跟随单位与炮管）。原版 vela 等持续光束武器同样显式设了 continuous。
     *
     * 之所以要打包兜底：用户可能只改了弹药 json、或手写 unit json，从未打开武器编辑器，
     * 此时 AmmoEditorUI.overlayWeapon 不会执行，问题依旧。packToMods / syncToMods 都经过 packDir。
     * 显式写过的 continuous（含 false）一律尊重，不覆盖用户选择。
     */
    static void ensureContinuousWeapons(Path root) {
        Path content = root.resolve("content");
        if (!Files.isDirectory(content)) {
            return;
        }
        int done = 0;
        try (Stream<Path> walk = Files.walk(content)) {
            for (Path json : walk.filter(f -> Files.isRegularFile(f) && f.toString().endsWith(".json")).toList()) {
                try {
                    String text = IOUtil.readUtf8(json);
                    if (text == null) {
                        continue;
                    }
                    JsonValue rootJson = new JsonReader().parse(text);
                    JsonValue weapons = rootJson == null ? null : rootJson.get("weapons");
                    if (weapons == null || !weapons.isArray()) {
                        continue;
                    }
                    boolean changed = false;
                    for (JsonValue w = weapons.child; w != null; w = w.next) {
                        if (w.get("continuous") != null) {
                            continue;
                        }
                        String type = AmmoEditorUI.weaponBulletType(w, root);
                        if (!AmmoEditorUI.isContinuousBeamBullet(type)) {
                            continue;
                        }
                        w.addChild("continuous", new JsonValue(true));
                        changed = true;
                        done++;
                    }
                    if (changed) {
                        IOUtil.writeUtf8(json, rootJson.toJson(OutputType.json));
                    }
                } catch (Throwable t) {
                    Log.err("持续光束武器兜底失败: " + json, t);
                }
            }
        } catch (Throwable t) {
            Log.err("持续光束武器扫描失败", t);
        }
        if (done > 0) {
            Log.info("打包前已为 " + done + " 个持续光束武器写入 continuous=true");
        }
    }

    /**
     * 11/15 兵工厂=工厂武器（打包 / 同步兜底，幂等）：
     * 遍历 content 下所有 json 的 weapons[]，若该武器引用的弹药是兵工厂（newtest.SpawnUnitBulletType），
     * 就补 "alwaysShooting": true 并删掉 "rotate"。
     *
     * 引擎实证（mindustry.type.Weapon.java）：L70 alwaysShooting 字段；L309 每帧强制 mount.shoot=true；
     * L355 开火条件里用 (alwaysShooting || 在射界内) 绕过射界/朝向判定 → 没有目标也按 reload 帧持续触发，
     * 弹药侧 spawnUnit 在 BulletType.create() 里直接造单位并 return null（不产生子弹）。
     * 没有这个字段，兵工厂就退化成"必须瞄到敌人才产兵"的普通射击武器——正是用户否掉的行为。
     * 之所以要打包兜底：用户可能只改了弹药 json、或手写 unit json，没打开武器编辑器，
     * 此时 AmmoEditorUI.overlayWeapon 不会执行。
     */
    static void ensureArmoryWeapons(Path root) {
        Path content = root.resolve("content");
        if (!Files.isDirectory(content)) {
            return;
        }
        int done = 0;
        try (Stream<Path> walk = Files.walk(content)) {
            for (Path json : walk.filter(f -> Files.isRegularFile(f) && f.toString().endsWith(".json")).toList()) {
                try {
                    String text = IOUtil.readUtf8(json);
                    if (text == null) {
                        continue;
                    }
                    JsonValue rootJson = new JsonReader().parse(text);
                    JsonValue weapons = rootJson == null ? null : rootJson.get("weapons");
                    if (weapons == null || !weapons.isArray()) {
                        continue;
                    }
                    boolean changed = false;
                    for (JsonValue w = weapons.child; w != null; w = w.next) {
                        if (AmmoEditorUI.applyArmoryWeaponFlags(w, AmmoEditorUI.weaponBulletType(w, root))) {
                            changed = true;
                            done++;
                        }
                    }
                    if (changed) {
                        IOUtil.writeUtf8(json, rootJson.toJson(OutputType.json));
                    }
                } catch (Throwable t) {
                    Log.err("兵工厂武器兜底失败: " + json, t);
                }
            }
        } catch (Throwable t) {
            Log.err("兵工厂武器扫描失败", t);
        }
        if (done > 0) {
            Log.info("打包前已为 " + done + " 个兵工厂武器写入 alwaysShooting=true");
        }
    }

    /**
     * 11/25「持续时间只受单位开火控制」（打包 / 同步兜底，幂等）：
     * 弹药文件 moddata/bullets/<name>.json 里勾了这个开关（本工具的中转标记 alwaysContinuous=true），
     * 用它做武器弹药的 weapons[] 节点就写成 { "type": "newtest.HoldBeamWeapon" }；
     * 已有其它 type（FieldWeapon / ArmoryWeapon …）的武器一律不动，避免语义打架。
     *
     * 为什么必须写成武器类型：引擎的 alwaysContinuous 只在开火时钉时间（Weapon.update 334-338），
     * 停火后 gen/Bullet.update 1118-1125 仍会把 time 加到 lifetime 才 remove() —— 时长还挂在弹药寿命上。
     * newtest.HoldBeamWeapon 覆写 update，没开火命令就立刻收束，时长只等于开火命令的持续时间。
     */
    static void ensureHoldBeamWeapons(Path root) {
        Path content = root.resolve("content");
        Path bullets = root.resolve("moddata/bullets");
        if (!Files.isDirectory(content) || !Files.isDirectory(bullets)) {
            return;
        }
        java.util.Set<String> flagged = new java.util.HashSet<>();
        try (Stream<Path> list = Files.list(bullets)) {
            for (Path bf : list.filter(f -> Files.isRegularFile(f) && f.toString().endsWith(".json")).toList()) {
                try {
                    String text = IOUtil.readUtf8(bf);
                    if (text == null) {
                        continue;
                    }
                    JsonValue bj = new JsonReader().parse(text);
                    if (bj != null && bj.getBoolean("alwaysContinuous", false)) {
                        String fn = bf.getFileName().toString();
                        flagged.add(fn.substring(0, fn.length() - 5));
                    }
                } catch (Throwable t) {
                    Log.err("常驻光束弹药文件读取失败: " + bf, t);
                }
            }
        } catch (Throwable t) {
            Log.err("常驻光束弹药目录扫描失败", t);
        }
        if (flagged.isEmpty()) {
            return;
        }
        int done = 0;
        try (Stream<Path> walk = Files.walk(content)) {
            for (Path json : walk.filter(f -> Files.isRegularFile(f) && f.toString().endsWith(".json")).toList()) {
                try {
                    String text = IOUtil.readUtf8(json);
                    if (text == null) {
                        continue;
                    }
                    JsonValue rootJson = new JsonReader().parse(text);
                    JsonValue weapons = rootJson == null ? null : rootJson.get("weapons");
                    if (weapons == null || !weapons.isArray()) {
                        continue;
                    }
                    boolean changed = false;
                    for (JsonValue w = weapons.child; w != null; w = w.next) {
                        if (w.get("type") != null) {
                            continue;
                        }
                        JsonValue b = w.get("bullet");
                        if (b == null || !b.isObject()) {
                            continue;
                        }
                        String bn = b.getString("name", "");
                        if (bn.isEmpty() || !flagged.contains(bn)) {
                            continue;
                        }
                        w.addChild("type", new JsonValue("newtest.HoldBeamWeapon"));
                        changed = true;
                        done++;
                    }
                    if (changed) {
                        IOUtil.writeUtf8(json, rootJson.toJson(OutputType.json));
                    }
                } catch (Throwable t) {
                    Log.err("常驻光束武器兜底失败: " + json, t);
                }
            }
        } catch (Throwable t) {
            Log.err("常驻光束武器扫描失败", t);
        }
        if (done > 0) {
            Log.info("打包前已把 " + done + " 个武器写成 newtest.HoldBeamWeapon（时长只跟开火命令）");
        }
    }

    static void ensurePreview(Path path2, ModState modState) {
        try {
            Path path3 = path2.resolve("icon.png");
            Path path4 = path2.resolve("preview.png");
            if (Files.isRegularFile(path3, new LinkOption[0]) || Files.isRegularFile(path4, new LinkOption[0])) {
                return;
            }
            Path path5 = path2.resolve("sprites");
            if (!Files.isDirectory(path5, new LinkOption[0])) {
                return;
            }
            Path path6 = null;
            try (Stream<Path> stream = Files.list(path5);){
                path6 = stream.filter(path -> path.getFileName().toString().toLowerCase().endsWith(".png")).sorted().findFirst().orElse(null);
            }
            catch (Exception exception) {
                // empty catch block
            }
            if (path6 == null) {
                return;
            }
            Files.copy(path6, path4, new CopyOption[0]);
            Log.info((Object)"\u5df2\u7528\u7b2c\u4e00\u5f20\u8d34\u56fe\u751f\u6210\u9884\u89c8\u56fe preview.png");
        }
        catch (Exception exception) {
            Log.err((String)"\u751f\u6210\u9884\u89c8\u56fe\u5931\u8d25", (Throwable)exception);
        }
    }

    /**
    * 打包前分类纠正：原版 3 个核心和 3 个投影器都是 requirements(Category.effect, ...)，
    * 所以工具生成的「核心」「加成方块」也必须落在 effect。旧工程里这两个文件写的是
    * distribution，模板改了但已存在的文件不会自动更新，这里在打包前按 type 纠正。
    * 11/12 追加：LiquidBridge 两族（桥 conduit：bridge-conduit / phase-conduit）在原版都属
    * 「液体/水管」页（category=liquid），旧模板写成 distribution 会让桥出现在「传送带」页签里
    * （用户实测反馈），同样按 type 纠正到 liquid。
    * 只在仍然是 distribution 时改，不覆盖用户后来主动选的其它分类；幂等。
    */
   private static void normalizeGeneratedCategories(Path projectRoot) {
      Path blocks = projectRoot.resolve("content").resolve("blocks");
      if (!Files.isDirectory(blocks)) return;
      try (Stream<Path> s = Files.list(blocks)) {
         for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".json"))::iterator) {
            try {
               String text = Files.readString(p, StandardCharsets.UTF_8);
               JsonValue root = new JsonReader().parse(text);
               String type = root.getString("type", "");
               boolean core = type.contains("CoreBlock");
               boolean buff = type.contains("TripleBuffProjector") || type.equals("ForceProjector")
                  || type.equals("MendProjector") || type.equals("OverdriveProjector");
               // contains 而不是 equals：动画编辑后 type 会变成 newtest.AnimLiquidBridge，同样要纠正
               boolean liquidBridge = type.contains("LiquidBridge");
               if (!core && !buff && !liquidBridge) continue;
               JsonValue cat = root.get("category");
               if (cat == null || !"distribution".equals(cat.asString())) continue;
               root.remove("category");
               root.addChild("category", new JsonValue(liquidBridge ? "liquid" : "effect"));
               IOUtil.writeUtf8(p, root.toJson(OutputType.json));
            } catch (Exception ignored) {
            }
         }
      } catch (Exception ignored) {
      }
   }

   /**
    * 11/19 核心标签：本工具制造的核心统一标记成 newtest.ModCoreBlock。
    * 该类重写三处：canPlaceOn 不再要求「目标是核心」也不比较边长（核心区地面按 requiresCoreZone 开关），
    * canReplace 除地图特权方块 / 地形外一律可替换，bounds 返回「自身真实占地 ∪ 覆盖格内所有建筑」的并集，
    * 于是同尺寸 / 升级 / 降级 / 任意错位 / 盖任意建筑都能放下（原版只能升级、不能降级）。
    * 动画核心本来就是 newtest.AnimCoreBlock（继承 ModCoreBlock），保持原样。
    * 幂等：只改 type 为 CoreBlock（含带包名写法）的文件。
    */
   static int normalizeModCoreType(Path projectRoot) {
      Path blocks = projectRoot.resolve("content").resolve("blocks");
      if (!Files.isDirectory(blocks)) return 0;
      int changed = 0;
      try (Stream<Path> s = Files.list(blocks)) {
         for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".json"))::iterator) {
            try {
               String text = Files.readString(p, StandardCharsets.UTF_8);
               JsonValue root = new JsonReader().parse(text);
               if (root == null) continue;
               String type = root.getString("type", "");
               if (!BlockSpriteGroups.isCoreType(type)) continue;
               String simple = BlockSpriteGroups.simpleType(type);
               if (simple.equals("ModCoreBlock") || simple.equals("AnimCoreBlock")) continue;
               root.remove("type");
               root.addChild("type", new JsonValue("newtest.ModCoreBlock"));
               IOUtil.writeUtf8(p, root.toJson(OutputType.json));
               changed++;
            } catch (Exception ignored) {
            }
         }
      } catch (Exception ignored) {
      }
      if (changed > 0) Log.info("打包前已把 " + changed + " 个核心标记为本 Mod 核心（newtest.ModCoreBlock）");
      return changed;
   }

   /**
    * 11/26 打包/同步到 mods 前自愈「核心分贴图」（幂等：只补缺，用户画过的一律不覆盖）。
    *
    * 引擎链（CFR 实证）：
    *  · ContentRegions.loadRegions：thruster1 = find(name+-thruster1, "clear-effect")，thruster2 同理
    *    ⇒ 缺图 = 1×1 全透明，升空/降落动画里四向火焰整段看不见（用户说的「贴图不全」）。
    *  · Block.load：teamRegion = find(name+-team) 且【没有 fallback】⇒ 缺图 = atlas 的 48×48 "error"
    *    （红字 oh no）。平时被 Building.drawTeamTop() 的 teamRegion.found() 挡住看不见，
    *    但 CoreBlock.CoreBuild.drawLanding() 没有这个守卫（直接 Drawf.spinSprite(teamRegions[team.id])），
    *    所以在战役里发射核心到下一区块 / 降落到新区块时，红字 oh no 会旋转着盖在核心上。
    * 与编辑器「打开旧内容即自愈」走同一个 ContentPreviewUI.ensureSpriteGroup（同尺寸同来源）。
    */
   static int ensureCoreParts(ModState mod, Path projectRoot) {
      Path blocks = projectRoot.resolve("content").resolve("blocks");
      if (mod == null || !Files.isDirectory(blocks)) return 0;
      int made = 0;
      try (Stream<Path> s = Files.list(blocks)) {
         for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".json"))::iterator) {
            try {
               JsonValue root = new JsonReader().parse(Files.readString(p, StandardCharsets.UTF_8));
               if (root == null) continue;
               String type = root.getString("type", "");
               if (!BlockSpriteGroups.isCoreType(type)) continue;
               String cn = root.getString("name", "");
               if (cn == null || cn.isEmpty()) cn = p.getFileName().toString().replaceAll("\\.[^.]+$", "");
               made += ContentPreviewUI.ensureSpriteGroup(mod, "blocks", cn, type, root);
            } catch (Exception ignored) {
            }
         }
      } catch (Exception ignored) {
      }
      if (made > 0) Log.info("打包前已补出 " + made + " 张核心分贴图（-team / -thruster1 / -thruster2）");
      return made;
   }

   /**
    * 护盾倾斜纠正：原版 force-projector 不写 shieldRotation，用构造器默认值 0.0f（不倾斜）。
    * 工具旧模板误写成 6.0，六边形护盾会歪 6 度（Lines.poly / Fill.poly / Intersector 都按「度」用这个值）。
    * 只把恰好等于历史错误默认值 6.0 的改成 0.0，不动用户后来主动设置的角度；幂等。
    */
   private static void normalizeShieldRotation(Path projectRoot) {
      Path blocks = projectRoot.resolve("content").resolve("blocks");
      if (!Files.isDirectory(blocks)) return;
      try (Stream<Path> s = Files.list(blocks)) {
         for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".json"))::iterator) {
            try {
               String text = Files.readString(p, StandardCharsets.UTF_8);
               JsonValue root = new JsonReader().parse(text);
               JsonValue sr = root.get("shieldRotation");
               if (sr == null || !sr.isNumber()) continue;
               if (Math.abs(sr.asFloat() - 6.0f) > 0.0001f) continue;
               sr.set(0.0, null);
               IOUtil.writeUtf8(p, root.toJson(OutputType.json));
            } catch (Exception ignored) {
            }
         }
      } catch (Exception ignored) {
      }
   }

   /**
    * 打包前自动迁移：把历史上单效果的加成方块（ForceProjector / MendProjector / OverdriveProjector）
    * 改成三效合一类，并补齐另外两段缺失的参数（用原版量级）。
    * 这样用户不用删掉重建，只要重新导出，老方块就同时拥有护盾+治愈+加速。
    * 幂等：已经是三合一的文件只补缺字段，不会重复写 type。
    */
   private static void migrateBuffBlocks(Path projectRoot) {
      Path blocks = projectRoot.resolve("content").resolve("blocks");
      if (!Files.isDirectory(blocks)) return;
      try (Stream<Path> s = Files.list(blocks)) {
         for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".json"))::iterator) {
            try {
               String text = Files.readString(p, StandardCharsets.UTF_8);
               String type = new JsonReader().parse(text).getString("type", "");
               boolean old = type.equals("ForceProjector") || type.equals("MendProjector") || type.equals("OverdriveProjector");
               boolean triple = type.contains("TripleBuffProjector");
               if (!old && !triple) continue;

               JsonValue root = new JsonReader().parse(text);
               if (old) {
                  root.remove("type");
                  root.addChild("type", new JsonValue("newtest.TripleBuffProjector"));
               }
               // 三段参数缺哪个补哪个（值取原版量级，保证切换后立刻能用）
               String[][] defaults = {
                  {"radius", "110.0"}, {"sides", "6"}, {"shieldHealth", "1000.0"},
                  {"shieldRotation", "0.0"}, {"cooldownNormal", "0.1"}, {"cooldownLiquid", "1.5"},
                  {"cooldownBrokenBase", "0.05"}, {"coolantConsumption", "0.5"},
                  {"phaseUseTime", "420.0"}, {"phaseRadiusBoost", "60.0"},
                  {"phaseShieldBoost", "120.0"}, {"crashDamageMultiplier", "1.5"},
                  {"reload", "60.0"}, {"range", "80.0"}, {"healPercent", "12.0"},
                  {"phaseBoost", "12.0"}, {"phaseRangeBoost", "40.0"}, {"useTime", "420.0"},
                  {"speedBoost", "1.5"}, {"speedBoostPhase", "2.0"}
               };
               for (String[] d : defaults) {
                  if (root.has(d[0])) continue;
                  if (d[0].equals("sides")) {
                     root.addChild(d[0], new JsonValue((long)Double.parseDouble(d[1])));
                  } else {
                     root.addChild(d[0], new JsonValue(Double.parseDouble(d[1])));
                  }
               }
               if (!root.has("hasBoost")) root.addChild("hasBoost", new JsonValue(true));
               if (!root.has("enableShield")) root.addChild("enableShield", new JsonValue(true));
               if (!root.has("enableMend")) root.addChild("enableMend", new JsonValue(true));
               if (!root.has("enableOverdrive")) root.addChild("enableOverdrive", new JsonValue(true));
               IOUtil.writeUtf8(p, root.toJson(OutputType.json));
            } catch (Exception ignored) {
            }
         }
      } catch (Exception ignored) {
      }
   }

   /** 打包期临时上下文：本轮 mod 名（environment 页镜像条目判定用）。 */
   private static String packModName = "";
   /** 打包期临时上下文：地板族内容的基础名（已去掉 "<mod>-" 前缀）。 */
   private static Set<String> packFloorBases = new HashSet<String>();
   /** 打包期临时上下文：矿物（OreBlock/OverlayFloor）内容的基础名（已去掉 "<mod>-" 前缀）。 */
   private static Set<String> packOreBases = new HashSet<String>();
   /** 打包期临时上下文：已写入 jar 的条目名，避免产生重复条目。 */
   private static Set<String> packSpriteEntries = new HashSet<String>();
   /** 打包期临时上下文：本轮工程根目录（同名贴图去重时查正确页副本用）。 */
   private static Path packRoot = null;
   /** 打包期临时上下文：腿贴图文件名 → {legLength, legExtension}；只有「不按贴图缩放」时才填。 */
   private static Map<String, float[]> packLegBakes = new HashMap<String, float[]>();
   /** 腿类单位判定（content/units/*.json 里的 type 字段）。 */
   private static final java.util.regex.Pattern LEG_UNIT_TYPE = java.util.regex.Pattern.compile("\"type\"\\s*:\\s*\"legs\"");

   /** 「不按贴图缩放」时收集本工程所有腿单位的段长：打包时按它烘 png。
    *  勾上则整张清空 = 原字节进 jar（引擎 Lines.line 自己铺满整段）。 */
   static void collectLegBakes(Path path, ModState modState) {
      packLegBakes.clear();
      if (modState == null || modState.legTexScale) {
         return;
      }
      Path dir = path.resolve("content").resolve("units");
      if (!Files.isDirectory(dir)) {
         return;
      }
      try (Stream<Path> files = Files.list(dir)) {
         for (Path jf : files.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
            try {
               String text = IOUtil.readUtf8(jf);
               if (text == null || !LEG_UNIT_TYPE.matcher(text).find()) continue;
               String nm = jf.getFileName().toString();
               nm = nm.substring(0, nm.length() - 5);
               packLegBakes.put(nm, new float[]{ModMaker.legNum(text, "legLength", 10.0f), ModMaker.legNum(text, "legExtension", 0.0f)});
            } catch (Throwable ignored) {
            }
         }
      } catch (Throwable ignored) {
      }
   }

   /** json 里取数值字段（缺省/写坏给 def，不抛）。 */
   private static float legNum(String text, String key, float def) {
      try {
         java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*([-+0-9.eE]+)").matcher(text);
         if (m.find()) return Float.parseFloat(m.group(1));
      } catch (Throwable ignored) {
      }
      return def;
   }

   /** 写贴图前拦一道：腿主段 / 细腿段在「不按贴图缩放」时换成按段长烘好的 png（工程里的原图一个字不动）。 */
   static boolean putLegBaked(ZipOutputStream zos, String entry, Path file) {
      if (packLegBakes.isEmpty() || file == null) return false;
      String fn = file.getFileName().toString();
      for (Map.Entry<String, float[]> e : packLegBakes.entrySet()) {
         String nm = e.getKey();
         boolean base = fn.equals(nm + "-leg-base.png");
         if (!base && !fn.equals(nm + "-leg.png")) continue;
         try {
            byte[] bytes = ContentPreviewUI.legBakedPngBytes(file, e.getValue()[0], e.getValue()[1], base);
            if (bytes == null) return false;
            zos.putNextEntry(new ZipEntry(entry));
            zos.write(bytes);
            zos.closeEntry();
            return true;
         } catch (Throwable t) {
            try {
               zos.closeEntry();
            } catch (Throwable ignored) {
            }
            return false;
         }
      }
      return false;
   }

   private static boolean packDir(Path path, ModState modState, boolean bl) throws IOException {
        // 11/9 打包前自动纠正：核心/加成方块归 effect；旧单效果加成方块迁移成三效合一类
        ModMaker.normalizeGeneratedCategories(path);
        // 11/19 核心标签：本 Mod 核心改成 newtest.ModCoreBlock（canPlaceOn/canReplace/bounds 三处重写实现无限制替换，不伪改 size）
        ModMaker.normalizeModCoreType(path);
        // 11/26 核心分贴图：补 -team / -thruster1 / -thruster2（缺 -team 会让战役发射/降落动画旋转画出 error 贴图）
        ModMaker.ensureCoreParts(modState, path);
        // 11/10 护盾朝向：把工具旧模板写死的 6.0 度纠正回原版 0 度（护盾不再倾斜）
        ModMaker.normalizeShieldRotation(path);
        ModMaker.migrateBuffBlocks(path);
        // 11/25 经济系列：打包/同步到 mods 前，把「工厂类方块」的液态显示层按配方补齐（幂等）。
        // 用户不必为每个工厂手动开一次编辑器再保存；只动 crafter 系（GenericCrafter/CraftGenerator/AttributeCrafter），
        // 导管、储液器等自带液体绘制的方块一律不碰。
        LiquidDisplayFix.migrateProject(path);
        // 12/3 射线颜色可控：把原版 LaserBulletType/ContinuousLaserBulletType 统一迁到自绘类。
        //   原版 draw 里有一笔不设颜色/线宽的残留线（L107）和写死乘亮（L70）+ 加法光照叠加，
        //   会在游玩里画出任何 json 字段都改不掉的白光束。自绘类把这三处全部改为数据驱动。
        BeamTypeFix.migrateProject(path);
        // 11/14 图集页纠正：地板族（Floor/OreBlock/ShallowLiquid/SteamVent…）贴图必须落在
        // sprites/blocks/environment/ 才会被 Mods.getPage() 判到 environment 页
        // （FloorRenderBatch 对非本页 region 一律改画 env-error 白块）；此处只在打包输出补镜像条目。
        packModName = modState.name;
        packFloorBases = ModMaker.collectFloorBases(path, packModName);
        packOreBases = ModMaker.collectOreBases(path, packModName);
        packSpriteEntries.clear();
        packRoot = path;
        // 11/24 腿贴图：不按贴图缩放时，打包按段长烘腿 png（游玩侧与预览同口径）；勾上则原字节
        ModMaker.collectLegBakes(path, modState);
        Path path2 = IOUtil.modsDirectory();
        if (path2 == null) {
            throw new IOException("\u65e0\u6cd5\u5b9a\u4f4d Mindustry \u7684 mods \u76ee\u5f55");
        }
        Path path3 = IOUtil.resolveUnder(path2, modState.name + ".jar");
        if (path3 == null) {
            throw new IOException("\u975e\u6cd5\u7684 mod \u540d: " + modState.name);
        }
        Files.createDirectories(path3.getParent(), new FileAttribute[0]);
        // 打包兜底：AnimWall 的 animSpec 按最新 texLayers+texAnim 重写，并清掉旧方案烘焙帧图/JS
        // （避免"改了动画忘记点保存 → json 与运行时脱节"，也避免帧图继续撑大 atlas）
        try {
            // 11/16 先拆分同名武器贴图（编辑器旋转才能各自到达游玩端），再做后续烘焙与字段兜底
            ModMaker.dedupeWeaponSpriteNames(path);
            // 11/16 拆名之后统一按 json 参数烘焙：拆出的新名与原本就唯一的名字都在这里对齐成
            // 「编辑器里看到的旋转 = 游玩端实际加载的 png」。打包 / 同步两条路都经过 packDir。
            ModMaker.reconcileWeaponSprites(path);
            AnimEditUI.refreshAllAnimSpecs(modState, path);
            AnimEditUI.cleanAllAnimFrames(path);
            AnimEditUI.cleanAllAnimScripts(path);
            // 11/16 夜（用户定性：图标=主体 png，保存/打包后不该被自动生成）：删除打包兜底的自动烘焙调用。
            // 旧行为：打包/同步到 mods 时 refreshAllTexBakes 把 texLayers 自动合成回主体 png，主体 png 尺寸/像素
            // 会被改写（powernode 32x32 → 134x376、wall 被刷成纯色、unitfactory/item 被覆盖）= 图标自动生成、不受控制。
            // 现：主体 png 只由用户手动保存画布/导入贴图决定；函数本体保留（SPT 单测直调，不再从打包路径触发）。
            // ContentPreviewUI.refreshAllTexBakes(modState, path);
            // 11/4 持续光束：打包/同步时统一给引用持续光束弹药的 weapons[] 补 continuous=true
            ModMaker.ensureContinuousWeapons(path);
            // 11/15 兵工厂：引用兵工厂弹药的 weapons[] 补 alwaysShooting=true（工厂武器，不等目标持续产兵）
            ModMaker.ensureArmoryWeapons(path);
            // 11/25 常驻光束：弹药文件勾了「持续时间只受单位开火控制」→ 对应 weapons[] 写成 newtest.HoldBeamWeapon
            ModMaker.ensureHoldBeamWeapons(path);
        }
        catch (Exception exception) {
            // empty catch block
        }
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream(0x100000);
        try (ZipOutputStream zipOut = new ZipOutputStream((OutputStream)byteArrayOutputStream, StandardCharsets.UTF_8); java.util.stream.Stream<java.nio.file.Path> walk = Files.walk(path, new FileVisitOption[0]);) {
            walk.forEach(arg_0 -> ModMaker.lambdaPackDir1(path, zipOut, arg_0));
            ModMaker.addCustomBulletClass(zipOut);
            ModMaker.bakeTechTrees(path, zipOut);
        }
        // 11/29 修复（二改）：旧实现把新包写成 mods/<name>_new.jar，再起 cmd 等 2 秒 copy 覆盖，
        // 游戏开着时 jar 被占用 → copy 静默失败，而 _new.jar 留在 mods 里会被当成第二个 mod；
        // 结果就是液体光照的六个参数（尤其衰减三项）永远进不到游戏。
        // 现在：新包写在系统临时目录（mods 之外，绝对不会被当 mod 加载），落位交给一个脱离游戏的
        // cmd 守护进程反复重试（游戏退出后进程还在，立刻就能覆盖），失败会回报日志。
        ModMaker.applyPackedJar(byteArrayOutputStream, path3, modState.name);
        return true;
    }

    /** 新包落位到 mods：先直接试一次，占用就交给独立 cmd 进程重试（最多 8 分钟，每 2 秒一次）。 */
    private static void applyPackedJar(ByteArrayOutputStream data, Path target, String name) {
        try {
            Path pending = java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), "modmaker-pending");
            Files.createDirectories(pending, new FileAttribute[0]);
            Path src = pending.resolve(name + ".jar");
            Files.write(src, data.toByteArray(), new OpenOption[0]);
            try {
                Files.copy(src, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Files.deleteIfExists(src);
                Log.info("[pack] @ 已写入 mods（退出重开游戏生效）", target.getFileName().toString());
                return;
            }
            catch (Throwable busy) {
                // 游戏正开着，mods 里的 jar 被占用：交给脱离游戏进程的 cmd 反复重试
            }
            Path script = pending.resolve(name + ".cmd");
            String body = "@echo off\r\n"
               + "set /a i=0\r\n"
               + ":loop\r\n"
               + "copy /y \"" + src + "\" \"" + target + "\" >nul 2>&1\r\n"
               + "if not errorlevel 1 goto done\r\n"
               + "set /a i+=1\r\n"
               + "if %i% GEQ 240 goto fail\r\n"
               + "ping -n 3 127.0.0.1 >nul\r\n"
               + "goto loop\r\n"
               + ":done\r\n"
               + "del \"" + src + "\" >nul 2>&1\r\n"
               + "del \"%~f0\" >nul 2>&1\r\n"
               + "exit /b 0\r\n"
               + ":fail\r\n"
               + "exit /b 1\r\n";
            Files.write(script, body.getBytes(StandardCharsets.UTF_8), new OpenOption[0]);
            new ProcessBuilder("cmd", "/c", script.toString()).start();
            Log.info("[pack] @ 正被游戏占用，已排队：退出游戏后自动写入", target.getFileName().toString());
        }
        catch (Throwable t) {
            Log.warn("[pack] 写 mods 失败: @", String.valueOf(t));
        }
    }

    /** 当前运行形态的 class 根：目录 mod 时是 mods/166test（含 newtest/），jar 加载时是 166test.jar。 */
    private static Path customClassSource() {
        try {
            java.net.URL url = ModMaker.class.getProtectionDomain().getCodeSource().getLocation();
            Path p = java.nio.file.Paths.get(url.toURI());
            if (Files.isDirectory(p)) {
                if (Files.exists(p.resolve("newtest/TripleBuffProjector.class"))) return p;
                if (Files.exists(p.resolve("TripleBuffProjector.class"))) return p.getParent();
            } else if (Files.isRegularFile(p)) {
                return p;
            }
        } catch (Exception ignored) {
        }
        Path mods = IOUtil.modsDirectory();
        if (mods == null) return null;
        Path dir = mods.resolve("166test");
        if (Files.isDirectory(dir, new LinkOption[0])) return dir;
        Path jar = mods.resolve("166test.jar");
        if (Files.isRegularFile(jar, new LinkOption[0])) return jar;
        return null;
    }

    private static void addCustomBulletClass(ZipOutputStream zipOutputStream) {
        try {
            Path src = customClassSource();
            if (src == null) return;

            String[] stringArray = new String[]{"newtest/SpawnUnitBulletType", "newtest/FlameRayBulletType", "newtest/TorpedoBulletType", "newtest/ColoredRailBulletType", "newtest/LaserHitBoxBulletType", "newtest/HealLaserBulletType", "newtest/GradientLaserBulletType", "newtest/WidthLaserBulletType", "newtest/CoreLaserBulletType", "newtest/CoreLaserShotBulletType", "newtest/BeamGradient", "newtest/BeamGlow", "newtest/CoreFlameBulletType", "newtest/CorePointLaserBulletType", "newtest/CoreShrapnelBulletType", "newtest/CoreSapBulletType", "newtest/TurretBarrel", "newtest/DrawTurretBarrel", "newtest/AnimWall", "newtest/AnimWaterFloor", "newtest/WaveLayers", "newtest/ModCoreBlock", "newtest/AnimCoreBlock", "newtest/AnimPowerGenerator", "newtest/AnimPowerNode", "newtest/AnimStorageBlock", "newtest/AnimDrill", "newtest/ColorOreBlock", "newtest/AnimConveyor", "newtest/AnimArmoredConveyor", "newtest/AnimStackConveyor", "newtest/AnimItemBridge", "newtest/AnimBufferedItemBridge", "newtest/AnimJunction", "newtest/AnimRouter", "newtest/AnimMassDriver", "newtest/AscentLaunchPad", "newtest/AscentPayload", "newtest/TransferLandingPad", "newtest/AnimUnloader", "newtest/AnimUnitFactory", "newtest/ModIntroMain", "newtest/ModTechTree", "newtest/TripleBuffProjector", "newtest/FieldWeapon", "newtest/FieldAbility", "newtest/FieldSpec", "newtest/BridgeGeometry", "newtest/FixedBufferedBridge", "newtest/FixedItemBridge", "newtest/CraftGenerator", "newtest/ArmoryWeapon", "newtest/ArmoryHotkey", "newtest/HoldBeamWeapon", "newtest/LampPart", "newtest/LumLiquid", "newtest/LumLight", "newtest/LumConduit", "newtest/LumTank", "newtest/ModWeather", "newtest/ModRainWeather"};
            TreeSet<String> written = new TreeSet<String>();

            if (Files.isDirectory(src, new LinkOption[0])) {
                Path base = Files.exists(src.resolve("newtest/TripleBuffProjector.class")) ? src : src.getParent();
                Path classDir = base.resolve("newtest");
                if (!Files.isDirectory(classDir, new LinkOption[0])) return;
                try (java.util.stream.Stream<Path> walk = Files.walk(classDir, new FileVisitOption[0])) {
                    java.util.Iterator<Path> it = walk.iterator();
                    while (it.hasNext()) {
                        Path p = it.next();
                        if (!Files.isRegularFile(p, new LinkOption[0])) continue;
                        String rel = base.relativize(p).toString().replace('\\', '/');
                        if (!rel.endsWith(".class")) continue;
                        boolean wanted = false;
                        for (String string2 : stringArray) {
                            if (rel.equals(string2 + ".class") || (rel.startsWith(string2 + "$") && rel.endsWith(".class"))) {
                                wanted = true;
                                break;
                            }
                        }
                        if (!wanted || written.contains(rel)) continue;
                        zipOutputStream.putNextEntry(new ZipEntry(rel));
                        try (InputStream inputStream = Files.newInputStream(p)) {
                            inputStream.transferTo(zipOutputStream);
                        }
                        zipOutputStream.closeEntry();
                        written.add(rel);
                    }
                }
                return;
            }

            if (!Files.isRegularFile(src, new LinkOption[0])) return;
            try (ZipFile zipFile = new ZipFile(src.toFile())) {
                Enumeration<? extends ZipEntry> enumeration = zipFile.entries();
                while (enumeration.hasMoreElements()) {
                    String string = enumeration.nextElement().getName();
                    if (!string.endsWith(".class") || written.contains(string)) continue;
                    boolean wanted = false;
                    for (String string2 : stringArray) {
                        if (string.equals(string2 + ".class") || (string.startsWith(string2 + "$") && string.endsWith(".class"))) {
                            wanted = true;
                            break;
                        }
                    }
                    if (!wanted) continue;
                    ZipEntry zipEntry = zipFile.getEntry(string);
                    if (zipEntry == null) continue;
                    zipOutputStream.putNextEntry(new ZipEntry(string));
                    try (InputStream inputStream = zipFile.getInputStream(zipEntry)) {
                        inputStream.transferTo(zipOutputStream);
                    }
                    zipOutputStream.closeEntry();
                    written.add(string);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean isPackableFile(Path path) {
        String string = path.getFileName().toString();
        String string2 = string.toLowerCase();
        if (string.endsWith(".parts.json") || string.endsWith(".tmp")) {
            return false;
        }
        return string.endsWith(".orig") || string2.contains(".bak-") ? false : !string2.equals("logs.txt") && !string2.startsWith("__") && !string.startsWith("\u5c4f\u5e55\u622a\u56fe") && !string2.startsWith("screenshot");
    }

    private static boolean dirHasPackable(Path path2) {
        try {
            boolean bl;
            try (Stream<Path> stream = Files.walk(path2, new FileVisitOption[0]);){
                bl = stream.anyMatch(path -> Files.isRegularFile(path, new LinkOption[0]) && ModMaker.isPackableFile(path));
            }
            return bl;
        }
        catch (Exception exception) {
            return false;
        }
    }

    static void sanitizeContentNames(Path path2) {
        Path path3 = path2.resolve("content");
        if (Files.isDirectory(path3, new LinkOption[0])) {
            try (Stream<Path> stream = Files.walk(path3, new FileVisitOption[0]);){
                stream.filter(path -> Files.isRegularFile(path, new LinkOption[0]) && path.toString().endsWith(".json")).forEach(path -> {
                    String string = path.getFileName().toString();
                    String string2 = string.replaceFirst("\\.[^.]+$", "");
                    Object object = string2.replaceAll("[^A-Za-z0-9_-]+", "-").replaceAll("-+", "-").replaceAll("^-|-$", "");
                    if (((String)object).isEmpty()) {
                        object = "content" + Math.abs(string.hashCode()) % 1000;
                    }
                    if (!((String)object).equals(string2)) {
                        try {
                            Path newPath = path.resolveSibling((String)object + ".json");
                            int n = 1;
                            while (Files.exists(newPath, new LinkOption[0])) {
                                newPath = path.resolveSibling((String)object + "-" + n++ + ".json");
                            }
                            String string3 = IOUtil.readUtf8(path);
                            if (string3 == null) {
                                return;
                            }
                            String string4 = newPath.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                            string3 = ContentJson.setRootName(string3, string4);
                            IOUtil.writeUtf8(newPath, string3);
                            Files.delete(path);
                            Log.info((String)"\u5185\u5bb9\u6587\u4ef6 @ \u6539\u540d\u4e3a\u5408\u6cd5\u540d @\uff08Mindustry \u4e0d\u5141\u8bb8\u62ec\u53f7/\u4e2d\u6587\u540d\uff09", (Object[])new Object[]{string, newPath.getFileName()});
                        }
                        catch (Exception exception) {
                            Log.err((String)"\u5185\u5bb9\u6539\u540d\u5931\u8d25 @", (Throwable)exception);
                        }
                    }
                });
            }
            catch (IOException iOException) {
                Log.err((String)"\u5185\u5bb9\u540d\u68c0\u67e5\u5931\u8d25", (Throwable)iOException);
            }
        }
    }

    static void ensureWeaponSprites(Path path3) {
        Path path4 = path3.resolve("content");
        if (Files.isDirectory(path4, new LinkOption[0])) {
            Path path5 = path3.resolve("sprites");
            try {
                Files.createDirectories(path5, new FileAttribute[0]);
                HashSet hashSet = new HashSet();
                try (Stream<Path> stream = Files.walk(path4, new FileVisitOption[0]);){
                    stream.filter(path -> Files.isRegularFile(path, new LinkOption[0]) && path.toString().endsWith(".json")).forEach(path2 -> {
                        try {
                            int n;
                            int n2;
                            String string = new String(Files.readAllBytes(path2), StandardCharsets.UTF_8);
                            int n3 = 0;
                            block2: while ((n2 = string.indexOf("\"weapons\"", n3)) >= 0 && (n = string.indexOf(91, n2)) >= 0) {
                                int n4 = 0;
                                while (n < string.length()) {
                                    char c = string.charAt(n);
                                    if (c == '[') {
                                        ++n4;
                                    } else if (c == ']' && --n4 == 0) {
                                        String string2 = string.substring(n, n + 1);
                                        int n5 = string2.indexOf("\"name\"");
                                        while (n5 >= 0) {
                                            int n6 = string2.indexOf(58, n5);
                                            int n7 = string2.indexOf(34, n6);
                                            int n8 = string2.indexOf(34, n7 + 1);
                                            if (n7 < 0 || n8 <= n7) break;
                                            String string3 = string2.substring(n7 + 1, n8);
                                            if (!string3.isEmpty() && hashSet.add(string3)) {
                                                ModMaker.ensureOneWeaponSprite(path5, string3);
                                            }
                                            n5 = string2.indexOf("\"name\"", n8);
                                        }
                                        n3 = n + 1;
                                        continue block2;
                                    }
                                    ++n;
                                }
                                return;
                            }
                        }
                        catch (Exception exception) {
                            Log.err((String)"\u6b66\u5668\u8d34\u56fe\u68c0\u67e5\u5931\u8d25 @", (Throwable)exception);
                        }
                    });
                }
            }
            catch (IOException iOException) {
                Log.err((String)"\u6b66\u5668\u8d34\u56fe\u76ee\u5f55\u5931\u8d25", (Throwable)iOException);
            }
        }
    }

    private static void ensureOneWeaponSprite(Path path, String string) {
        try {
            Path path2 = path.resolve(string + ".png");
            if (Files.exists(path2, new LinkOption[0])) {
                return;
            }
            Pixmap pixmap = PaintUI.vanillaPixmap(string);
            if (pixmap == null) {
                pixmap = new Pixmap(48, 48);
                for (int i = 0; i < 48; ++i) {
                    for (int j = 0; j < 48; ++j) {
                        pixmap.set(j, i, 0x22666666);
                    }
                }
            }
            PixmapIO.writePng((Fi)new Fi(path2.toString()), (Pixmap)pixmap);
            pixmap.dispose();
            Log.info((String)"\u6b66\u5668\u8d34\u56fe\u81ea\u52a8\u751f\u6210: sprites/@.png", (Object[])new Object[]{string});
        }
        catch (Exception exception) {
            Log.err((String)"\u6b66\u5668\u8d34\u56fe\u751f\u6210\u5931\u8d25 @", (Throwable)exception);
        }
    }

    private static Path backupProject(Path path) throws IOException {
        String string = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path path2 = ModMaker.baseDir().resolve("backup").resolve(path.getFileName() + "-" + string);
        try (Stream<Path> stream = Files.walk(path, new FileVisitOption[0]);){
            stream.forEach(path3 -> {
                try {
                    Path path4;
                    Path path5 = path.relativize((Path)path3);
                    Path path6 = path4 = path5.toString().isEmpty() ? path2 : path2.resolve(path5.toString());
                    if (Files.isDirectory(path3, new LinkOption[0])) {
                        Files.createDirectories(path4, new FileAttribute[0]);
                    } else {
                        Files.createDirectories(path4.getParent(), new FileAttribute[0]);
                        Files.copy(path3, path4, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                catch (IOException iOException) {
                    throw new UncheckedIOException(iOException);
                }
            });
        }
        return path2;
    }

    public static void syncToMods(ModState modState) {
        try {
            Path path = ModManager.projectRoot(modState);
            ModMaker.fixNameConsistency(path);
            IOUtil.writeUtf8(path.resolve("mod.hjson"), ModMaker.buildHjson(modState));
            ModMaker.packDir(path, modState, false);
        }
        catch (Exception exception) {
            // empty catch block
        }
    }

    static void fixNameConsistency(Path path2) {
        try (Stream<Path> stream = Files.walk(path2, new FileVisitOption[0]);){
            stream.filter(path -> Files.isRegularFile(path, new LinkOption[0]) && path.getFileName().toString().toLowerCase().endsWith(".json")).forEach(path -> {
                try {
                    String string = path.getFileName().toString();
                    if (string.endsWith(".parts.json") || string.endsWith(".paint.json") || string.endsWith(".blocks.json")) {
                        return;
                    }
                    String string2 = string.replaceFirst("\\.[^.]+$", "");
                    String string3 = IOUtil.readUtf8(path);
                    if (string3 == null) {
                        return;
                    }
                    String string4 = ContentJson.getRootName(string3);
                    if (string4 != null && string4.equals(string2)) {
                        return;
                    }
                    String string5 = ContentJson.setRootName(string3, string2);
                    if (string5 != null && !string5.equals(string3)) {
                        IOUtil.writeUtf8(path, string5);
                    }
                }
                catch (Exception exception) {
                    // empty catch block
                }
            });
        }
        catch (Exception exception) {
            // empty catch block
        }
    }

    /**
    * 纯函数：贴图基名是否属于地板族（Floor/OreBlock/ShallowLiquid/SteamVent/OverlayFloor…）。
    * <p>variants 走 {@code <name>1..N}，自动瓦片走 {@code <name>-edge} / {@code <name>-tileN} /
    * {@code <name>-wXY}，这些都必须与 {@code <name>} 同落 environment 页；
    * {@code -full}/{@code -ui}/图标类仍属 main 页，不参与迁移。
    */
   public static boolean isFloorSpriteBase(String base, Set<String> floorBases) {
      if (base == null || base.isEmpty() || floorBases == null || floorBases.isEmpty()) return false;
      for (String f : floorBases) {
         if (f == null || f.isEmpty() || !base.startsWith(f)) continue;
         String rest = base.substring(f.length());
         if (rest.isEmpty()) return true;
         if (rest.matches("\\d+")) return true;
         if (!rest.startsWith("-")) continue;
         String tail = rest.substring(1).toLowerCase();
         if (tail.startsWith("full") || tail.startsWith("ui") || tail.startsWith("icon")
            || tail.startsWith("preview") || tail.startsWith("shadow")) continue;
         return true;
      }
      return false;
   }

   /**
    * 纯函数：贴图基名是否属于矿物（OreBlock/OverlayFloor）：variants 走 {@code <name>1..N}。
    * 与 {@link #isFloorSpriteBase} 分开，是因为矿物多一层「引擎二次烘影子」处理（见 {@link #stripBakedShadow}）。
    */
   public static boolean isOreSpriteBase(String base, Set<String> oreBases) {
      if (base == null || base.isEmpty() || oreBases == null || oreBases.isEmpty()) return false;
      for (String f : oreBases) {
         if (f == null || f.isEmpty() || !base.startsWith(f)) continue;
         String rest = base.substring(f.length());
         if (rest.isEmpty()) return true;
         if (rest.matches("\\d+")) return true;
      }
      return false;
   }

   /** 扫 content/**.json，收集矿物（OreBlock / OverlayFloor）内容的贴图基础名（去掉 "<mod>-" 前缀）。 */
   public static Set<String> collectOreBases(Path root, String modName) {
      Set<String> out = new HashSet<String>();
      if (root == null || modName == null || modName.isEmpty()) return out;
      Path content = root.resolve("content");
      if (!Files.exists(content, new LinkOption[0])) return out;
      try (Stream<Path> walk = Files.walk(content, new FileVisitOption[0])) {
         walk.filter(p -> Files.isRegularFile(p, new LinkOption[0])
               && p.getFileName().toString().toLowerCase().endsWith(".json")
               && !p.getFileName().toString().endsWith(".parts.json")
               && !p.getFileName().toString().endsWith(".paint.json")
               && !p.getFileName().toString().endsWith(".blocks.json"))
            .forEach(p -> {
               try {
                  String text = IOUtil.readUtf8(p);
                  if (text == null) return;
                  JsonValue v = new JsonReader().parse(text);
                  if (v == null) return;
                  String t = v.getString("type", "").toLowerCase();
                  // 11/19 修：contains("oreblock") 会把 CoreBlock 也算成矿物（coreblock 含该子串），
                  // 打包时错误地给核心贴图抠影子；这里改成按类名精确判定。
                  if (!(BlockSpriteGroups.isOreType(t) || t.contains("overlayfloor"))) return;
                  String name = v.getString("name", "");
                  if (name.isEmpty()) name = p.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                  if (name.startsWith(modName + "-")) name = name.substring(modName.length() + 1);
                  if (!name.isEmpty()) out.add(name);
               } catch (Exception ignored) {
               }
            });
      } catch (Exception ignored) {
      }
      return out;
   }

   /**
    * 抠掉「原版 environment 页里已经烘好的矿物影子」，只留矿石本体像素；返回是否真的改动了像素。
    *
    * 为什么要做：引擎对 mod 内容会**再烘一次**影子 —— {@code mindustry.core.Mods} 打包图集时
    * {@code if (u.generateIcons && !mod.meta.pregenerated) u.createIcons(packer)}（generateIcons 默认 true、
    * pregenerated 默认 false），{@code OreBlock.createIcons} 又按 {@code offset = w/8 - 1}（32px → 3px）
    * 给整张图再烘一层 {@code rgba(0,0,0,0.3)}，判据是「源图 alpha」，所以源图自带的影子会被当成"图案"
    * 再投影一层 → 两层影子错开 3px、中间留一条 1px 亮缝（就是「与原版相比影子不对」）。
    * 而工具取原版矿脉是从打包后的 environment 页裁剪，那一页上原版**早已烘过一次**。
    *
    * 所以只在**写进 jar 的那一刻**抠掉旧影子：工程里/工具预览里看到的图（含影子，与图片集页一致）
    * 与游玩里看到的图（引擎烘一层）保持同一外观；用户贴图文件一个字节都不改动。
    *
    * 判定：上层 24 位全 0（纯黑，与通道顺序无关）且 alpha ≤ 76（= 0.3×255 的烘焙影子及其抗锯齿边）。
    * 原版矿石本体是铜色系、不含纯黑，所以不会误伤。
    */
   public static boolean stripBakedShadow(Pixmap pm) {
      if (pm == null) return false;
      boolean changed = false;
      int w = pm.getWidth(), h = pm.getHeight();
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int c = pm.get(x, y);
            int a = c & 0xff;
            if (a != 0 && a <= 76 && (c >>> 8) == 0) {
               pm.set(x, y, 0);
               changed = true;
            }
         }
      }
      return changed;
   }

   /** 当前打包条目是不是「矿物贴图」（sprites/**&#47;&lt;mod&gt;-&lt;矿物基名&gt;[数字].png）。 */
   private static boolean isOreSpriteEntry(String entryPath) {
      if (entryPath == null || packModName == null || packModName.isEmpty()) return false;
      String path = entryPath.replace('\\', '/');
      if (!path.startsWith("sprites/") || !path.toLowerCase().endsWith(".png")) return false;
      String file = path.substring(path.lastIndexOf('/') + 1);
      String base = file.substring(0, file.length() - 4);
      if (base.indexOf('.') >= 0) base = base.substring(0, base.indexOf('.'));
      if (!base.startsWith(packModName + "-")) return false;
      return ModMaker.isOreSpriteBase(base.substring(packModName.length() + 1), packOreBases);
   }

   /**
    * 把矿物贴图抠影子后写进 jar；返回 true = 已写入（调用方不要再按原字节写一遍）。
    * 读图/抠影子/落临时文件这些「可能失败」的动作全部在开 zip entry 之前完成，
    * 失败就返回 false 让调用方走原样复制，避免"开了 entry 又失败"造成重复条目。
    */
   private static boolean putOreSpriteStripped(ZipOutputStream zos, String entry, Path file) {
      Pixmap pm = null;
      Path tmp = null;
      try {
         pm = PixmapIO.readPNG(new Fi(file.toFile()));
         if (pm == null) return false;
         if (!ModMaker.stripBakedShadow(pm)) return false;   // 本来就没有烘焙影子 → 原样复制即可
         tmp = Files.createTempFile("ore-shadow", ".png");
         PixmapIO.writePng(new Fi(tmp.toFile()), pm);
      } catch (Throwable t) {
         if (pm != null) pm.dispose();
         if (tmp != null) {
            try { Files.deleteIfExists(tmp); } catch (Throwable ignored) {
            }
         }
         return false;
      }
      try {
         zos.putNextEntry(new ZipEntry(entry));
         packSpriteEntries.add(entry);
         Files.copy(tmp, zos);
         zos.closeEntry();
         return true;
      } catch (Throwable t) {
         try { zos.closeEntry(); } catch (Throwable ignored) {
         }
         return false;
      } finally {
         pm.dispose();
         try { Files.deleteIfExists(tmp); } catch (Throwable ignored) {
         }
      }
   }

   /**
    * 纯函数：算出该 sprites 下 png 需要的 environment 页镜像条目名；不需要时返回 null。
    * 只处理 {@code sprites/<子目录>/<mod>-<基名>.png}，{@code sprites-override/} 与非 png 一律不动。
    */
   public static String engineFloorEnvEntry(String modName, String entryPath, Set<String> floorBases) {
      if (modName == null || modName.isEmpty() || entryPath == null) return null;
      String path = entryPath.replace('\\', '/');
      if (!path.startsWith("sprites/") || !path.toLowerCase().endsWith(".png")) return null;
      if (path.startsWith("sprites/blocks/environment/")) return null;
      String file = path.substring(path.lastIndexOf('/') + 1);
      String base = file.substring(0, file.length() - 4);
      if (base.indexOf('.') >= 0) base = base.substring(0, base.indexOf('.'));
      if (!base.startsWith(modName + "-")) return null;
      if (!ModMaker.isFloorSpriteBase(base.substring(modName.length() + 1), floorBases)) return null;
      return "sprites/blocks/environment/" + file;
   }

   /** 扫 content/**&#47;*.json，收集地板族内容的基础名（去掉 {@code "<mod>-"} 前缀）。 */
   static Set<String> collectFloorBases(Path root, String modName) {
      Set<String> out = new HashSet<String>();
      if (root == null || modName == null || modName.isEmpty()) return out;
      Path content = root.resolve("content");
      if (!Files.exists(content, new LinkOption[0])) return out;
      try (Stream<Path> walk = Files.walk(content, new FileVisitOption[0])) {
         walk.filter(p -> Files.isRegularFile(p, new LinkOption[0])
               && p.getFileName().toString().toLowerCase().endsWith(".json")
               && !p.getFileName().toString().endsWith(".parts.json")
               && !p.getFileName().toString().endsWith(".paint.json")
               && !p.getFileName().toString().endsWith(".blocks.json"))
            .forEach(p -> {
               try {
                  String text = IOUtil.readUtf8(p);
                  if (text == null) return;
                  JsonValue v = new JsonReader().parse(text);
                  if (v == null || !BlockSpriteGroups.isFloorishEnvType(v.getString("type", ""))) return;
                  String name = v.getString("name", "");
                  if (name.isEmpty()) name = p.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                  if (name.startsWith(modName + "-")) name = name.substring(modName.length() + 1);
                  if (!name.isEmpty()) out.add(name);
               } catch (Exception ignored) {
               }
            });
      } catch (Exception ignored) {
      }
      return out;
   }

   /**
    * 纯函数：地板族贴图同名多份时只留一份，返回 true = 本条目不进 jar。
    * <p>优先级：{@code sprites/blocks/environment/}（正确图集页）> {@code sprites/blocks/} > 其它目录。
    * 同名 region 被两份文件各打包一次时，图集里谁最后写入谁生效（Files.walk 顺序不保证），
    * 这正是「在工具里编辑了贴图、游戏里不生效/还是旧图」的机制；这里让打包结果确定化。
    */
   public static boolean packSkipDuplicate(Path root, String entryPath) {
      if (root == null || entryPath == null || packModName == null || packModName.isEmpty()) return false;
      String path = entryPath.replace('\\', '/');
      if (!path.startsWith("sprites/") || !path.toLowerCase().endsWith(".png")) return false;
      String file = path.substring(path.lastIndexOf('/') + 1);
      String base = file.substring(0, file.length() - 4);
      if (base.indexOf('.') >= 0) base = base.substring(0, base.indexOf('.'));
      if (!base.startsWith(packModName + "-")) return false;
      if (!ModMaker.isFloorSpriteBase(base.substring(packModName.length() + 1), packFloorBases)) return false;
      if (path.equals("sprites/blocks/environment/" + file)) return false;
      Path canonical = root.resolve("sprites").resolve("blocks").resolve("environment").resolve(file);
      if (Files.isRegularFile(canonical, new LinkOption[0])) return true;
      if (path.equals("sprites/blocks/" + file)) return false;
      return Files.isRegularFile(root.resolve("sprites").resolve("blocks").resolve(file), new LinkOption[0]);
   }

   /** 写 environment 页镜像条目：内容与字节不变，只补一条正确路径的条目（原条目保留）。 */
   private static void putFloorEnvEntry(ZipOutputStream zipOutputStream, String entryPath, Path file) {
      try {
         String target = ModMaker.engineFloorEnvEntry(packModName, entryPath, packFloorBases);
         if (target == null || packSpriteEntries.contains(target)) return;
         packSpriteEntries.add(target);
         zipOutputStream.putNextEntry(new ZipEntry(target));
         Files.copy(file, zipOutputStream);
         zipOutputStream.closeEntry();
      } catch (Exception exception) {
         try {
            zipOutputStream.closeEntry();
         } catch (Exception ignored) {
         }
      }
   }

   private static void lambdaPackDir1(Path path, ZipOutputStream zipOutputStream, Path path2) {
        try {
            String string = path.relativize(path2).toString().replace('\\', '/');
            String string2 = string.toLowerCase();
            if (!(string2.contains("/moddata/") || string2.startsWith("moddata/") || string2.equals("moddata"))) {
                if (Files.isDirectory(path2, new LinkOption[0])) {
                    if (!string.isEmpty() && ModMaker.dirHasPackable(path2)) {
                        zipOutputStream.putNextEntry(new ZipEntry(string + "/"));
                    }
                } else {
                    if (!ModMaker.isPackableFile(path2)) {
                        return;
                    }
                    // 贴图尺寸不再做任何拦截：打包一律按原字节写进 jar（尺寸是否放得下由引擎图集自行决定）
                    // 11/14 同名地板族贴图只留一份（正确页优先），避免同一 region 两份互相覆盖
                    if (ModMaker.packSkipDuplicate(path, string)) {
                        skippedSprites.add(string);
                        return;
                    }
                    // 11/14 矿物：引擎加载 mod 时会对 OreBlock 再烘一次影子，进 jar 前先把原版页面自带的那层抠掉，
                    // 否则游玩里是「双影 + 中间 1px 缝」（工程里的用户贴图不动，只在 jar 里改）
                    if (ModMaker.isOreSpriteEntry(string) && ModMaker.putOreSpriteStripped(zipOutputStream, string, path2)) {
                        return;
                    }
                    // 11/24 腿贴图：不按贴图缩放 ⇒ 按段长烘 png（内容原像素、段尾透明），游玩里不再被引擎拉满
                    if (ModMaker.putLegBaked(zipOutputStream, string, path2)) {
                        packSpriteEntries.add(string);
                        return;
                    }
                    zipOutputStream.putNextEntry(new ZipEntry(string));
                    packSpriteEntries.add(string);
                    Files.copy(path2, zipOutputStream);
                    zipOutputStream.closeEntry();
                    ModMaker.putFloorEnvEntry(zipOutputStream, string, path2);
                    return;
                }
                zipOutputStream.closeEntry();
            }
        }
        catch (IOException iOException) {
            throw new UncheckedIOException(iOException);
        }
    }
}
