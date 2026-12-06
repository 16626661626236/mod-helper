package newtest;

import arc.Core;
import arc.audio.Sound;
import arc.files.Fi;
import arc.graphics.Color;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.gen.Sounds;
import mindustry.ui.dialogs.BaseDialog;

/**
 * 音效浏览/试听（顶部「音效」按钮）。
 *
 * 说明：
 *  1. 原版音效 = mindustry.gen.Sounds 的静态 Sound 字段（反射列出），按名字归类；
 *     试听用 Core.audio.play(...) 直接放同一个 Sound 对象（= 游戏里听到的就是它本身）。
 *  2. 工程音效 = <工程>/sounds/ 下的 ogg/mp3/wav/flac，用 Core.audio.newSound(Fi) 现场加载后试听。
 *  3. 只做「列出 / 归类 / 试听 / 停止」，不改任何内容文件、不改音效绑定。
 */
public final class SoundLibUI {
   public static final String[] CATS = {"全部", "工程音效", "开火", "爆炸", "命中护盾", "光束充能", "方块建造", "单位移动", "界面", "循环环境", "其它"};

   private static BaseDialog dialog;
   private static Table listTable;
   private static Label statusLabel;
   private static ModState currentMod;
   private static String cat = "全部";
   private static String query = "";
   private static Sound playing;
   private static String playingName;

   /** 工程音效：文件路径 → 已加载的 Sound（关闭界面时 dispose）。 */
   private static final Map<String, Sound> projectSounds = new LinkedHashMap<>();
   private static List<Field> cachedFields;

   private SoundLibUI() {
   }

   public static void show(ModState mod) {
      currentMod = mod;
      cat = projectFiles().isEmpty() ? "全部" : "工程音效";
      query = "";
      dialog = new BaseDialog("音效");
      Table root = dialog.cont;
      root.defaults().pad(3.0F);
      root.add("原版音效按用途归类；工程音效读 <工程>/sounds/。点「试听」直接播放对应音效。")
         .width(UIUtil.fitW(700.0F))
         .wrap()
         .left()
         .color(Color.lightGray)
         .row();

      Table bar = new Table();
      bar.defaults().pad(2.0F);
      statusLabel = bar.add("（未试听）").left().width(UIUtil.fitW(430.0F)).get();
      statusLabel.setColor(Color.yellow);
      B.button(bar, "停止", "Stop", SoundLibUI::stopPlaying, 96.0F, 40.0F).padRight(6.0F);
      B.button(bar, "刷新列表", "Refresh", () -> {
         projectSounds.clear();
         renderList();
      }, 130.0F, 40.0F);
      root.add(bar).left().row();

      Table catRow = new Table();
      final TextButton[] catBtns = new TextButton[CATS.length];
      for (int i = 0; i < CATS.length; i++) {
         final String c = CATS[i];
         TextButton b = catRow.button(c, () -> {
            cat = c;
            for (int k = 0; k < catBtns.length; k++) {
               catBtns[k].setChecked(CATS[k].equals(cat));
            }
            renderList();
         }).size(104.0F, 40.0F).padRight(4.0F).get();
         catBtns[i] = b;
         b.setChecked(CATS[i].equals(cat));
         if ((i + 1) % 5 == 0) {
            catRow.row();
         }
      }
      root.add(catRow).left().row();

      TextField search = new TextField("");
      search.setMessageText("搜索音效名（如 shoot / explosion / loop / ui ...）");
      search.changed(() -> {
         query = search.getText() == null ? "" : search.getText().trim().toLowerCase();
         renderList();
      });
      root.add(search).width(UIUtil.fitW(420.0F)).padTop(4.0F).left().row();

      listTable = new Table();
      ScrollPane pane = new ScrollPane(listTable);
      pane.setScrollingDisabled(false, false);
      root.add(pane).width(UIUtil.fitW(720.0F)).height(UIUtil.fitH(320.0F)).padTop(4.0F).row();

      dialog.addCloseButton();
      dialog.hidden(SoundLibUI::disposeSounds);
      dialog.show();
      renderList();
   }

   /** 纯函数：音效名 → 归类标签。仅用于浏览筛选。 */
   public static String category(String name) {
      if (name == null) {
         return "其它";
      }
      String n = name.toLowerCase();
      // 1. 循环/环境最优先（loopDrill 之类既是 loop 又是机器，归到循环）
      if (n.startsWith("loop") || n.contains("ambient") || n.equals("rain")) {
         return "循环环境";
      }
      // 2. 开火：shoot*
      if (n.startsWith("shoot")) {
         return "开火";
      }
      // 3. 爆炸：explosion*、blockExplode*
      if (n.contains("explosion") || n.contains("explode")) {
         return "爆炸";
      }
      // 4. 方块/建造：block*、door、rock*、plant*、pad*、payload*、core*、wave*、build*
      if (n.contains("block") || n.contains("door") || n.contains("rock") || n.contains("plant")
         || n.contains("pad") || n.contains("payload") || n.contains("core") || n.contains("wave") || n.contains("build")) {
         return "方块建造";
      }
      // 5. 命中/护盾：shield*、shock*、hit*、break*
      if (n.contains("shield") || n.contains("shock") || n.startsWith("hit") || n.contains("break")) {
         return "命中护盾";
      }
      // 6. 光束/充能：beam*、charge*、drill*、massdriver*
      if (n.contains("beam") || n.contains("charge") || n.contains("drill") || n.contains("massdriver")) {
         return "光束充能";
      }
      // 7. 界面：ui*、click
      if (n.startsWith("ui") || n.equals("click")) {
         return "界面";
      }
      // 8. 单位/移动：unit*、mech*、walker*、tank*、ship*、step*
      if (n.contains("unit") || n.contains("mech") || n.contains("walker") || n.contains("tank")
         || n.contains("ship") || n.contains("step")) {
         return "单位移动";
      }
      return "其它";
   }

   static synchronized List<Field> fields() {
      if (cachedFields == null) {
         List<Field> out = new ArrayList<>();
         try {
            for (Field f : Sounds.class.getFields()) {
               if (Modifier.isStatic(f.getModifiers()) && f.getType() == Sound.class) {
                  out.add(f);
               }
            }
         } catch (Throwable ignored) {
         }
         Collections.sort(out, (a, b) -> a.getName().compareTo(b.getName()));
         cachedFields = out;
      }
      return cachedFields;
   }

   static Sound builtin(Field f) {
      try {
         Object o = f.get(null);
         return o instanceof Sound ? (Sound)o : null;
      } catch (Throwable e) {
         return null;
      }
   }

   static Path soundsDir() {
      return soundsDirOf(currentMod);
   }

   /** 指定工程的 sounds/ 目录（不存在返回 null）。编辑页「预览」不依赖本界面的 currentMod。 */
   static Path soundsDirOf(ModState mod) {
      try {
         if (mod == null) {
            return null;
         }
         Path dir = ModManager.projectRoot(mod).resolve("sounds");
         return Files.isDirectory(dir) ? dir : null;
      } catch (Throwable e) {
         return null;
      }
   }

   /** 按名字取内置音效（Sounds 的静态 Sound 字段）：先精确、再忽略大小写。 */
   public static Sound builtinByName(String name) {
      if (name == null || name.isEmpty()) {
         return null;
      }
      for (Field f : fields()) {
         if (f.getName().equals(name)) {
            return builtin(f);
         }
      }
      for (Field f : fields()) {
         if (f.getName().equalsIgnoreCase(name)) {
            return builtin(f);
         }
      }
      return null;
   }

   /** 在工程 sounds/ 里找同名文件（允许 name 带扩展名；不带扩展名时按 ogg/mp3/wav/flac 顺序找）。 */
   static Path resolveProjectSound(Path dir, String name, String base) {
      if (dir == null) {
         return null;
      }
      try {
         if (name != null && !name.isEmpty() && isAudio(name)) {
            Path p = dir.resolve(name);
            if (Files.isRegularFile(p)) {
               return p;
            }
         }
         for (String ext : new String[]{".ogg", ".mp3", ".wav", ".flac"}) {
            Path p = dir.resolve(base + ext);
            if (Files.isRegularFile(p)) {
               return p;
            }
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /**
    * 编辑页「预览」按钮的统一入口：按填在字段里的音效名直接试听。
    * 解析顺序 = ①内置 Sounds 字段（引擎就是这么认的）②工程 sounds/ 里的同名文件（可带 sounds/ 前缀或扩展名）。
    * 兼容点：空值 / 找不到都只弹提示、不改内容；页面没打开时 statusLabel 为 null 已判空，不会 NPE。
    */
   public static boolean previewByName(ModState mod, String name) {
      if (Vars.ui == null) {
         return false;
      }
      String raw = name == null ? "" : name.trim();
      if (raw.isEmpty()) {
         Vars.ui.showInfoToast("这里还没填音效名", 2.5F);
         return false;
      }
      String n = raw;
      int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
      if (slash >= 0) {
         n = n.substring(slash + 1);
      }
      String base = n.replaceFirst("\\.[A-Za-z0-9]+$", "");
      try {
         Sound s = builtinByName(n);
         if (s == null) {
            s = builtinByName(base);
         }
         if (s != null) {
            startPlay(s, raw);
            Vars.ui.showInfoToast("正在试听内置音效: " + raw, 2.0F);
            return true;
         }
         Path p = resolveProjectSound(soundsDirOf(mod), n, base);
         if (p != null) {
            playProject(p, p.getFileName().toString());
            Vars.ui.showInfoToast("正在试听工程音效: " + p.getFileName(), 2.0F);
            return true;
         }
      } catch (Throwable e) {
         Vars.ui.showInfo("试听失败: " + e);
         return false;
      }
      Vars.ui.showInfoToast("未找到音效: " + raw + "（不是内置音效名，工程 sounds/ 里也没有同名文件）", 3.0F);
      return false;
   }

   /** 工程 sounds/ 下的音频文件（按名字排序）。 */
   static List<Path> projectFiles() {
      List<Path> out = new ArrayList<>();
      Path dir = soundsDir();
      if (dir == null) {
         return out;
      }
      try (Stream<Path> s = Files.list(dir)) {
         s.filter(p -> Files.isRegularFile(p)).filter(p -> isAudio(p.getFileName().toString())).forEach(out::add);
      } catch (Throwable ignored) {
      }
      Collections.sort(out, (a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()));
      return out;
   }

   static boolean isAudio(String fileName) {
      String n = fileName.toLowerCase();
      return n.endsWith(".ogg") || n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".flac");
   }

   static void renderList() {
      if (listTable == null) {
         return;
      }
      listTable.clear();
      int shown = 0;

      if (cat.equals("全部") || cat.equals("工程音效")) {
         for (Path p : projectFiles()) {
            String fileName = p.getFileName().toString();
            if (!query.isEmpty() && !fileName.toLowerCase().contains(query)) {
               continue;
            }
            Table row = listTable.table().get();
            row.add(fileName).left().width(280.0F).padRight(10.0F);
            row.add("工程").left().width(88.0F).padRight(10.0F).color(Color.cyan);
            B.button(row, "试听", "Play", () -> playProject(p, fileName), 90.0F, 38.0F);
            listTable.row();
            shown++;
         }
         if (cat.equals("工程音效")) {
            if (projectFiles().isEmpty()) {
               listTable.add("（sounds/ 里还没有音频文件。用内容库「音效 sounds」页的「导入音效」添加 ogg/mp3）")
                  .left()
                  .wrap()
                  .width(UIUtil.fitW(650.0F))
                  .pad(6.0F);
            }
            return;
         }
      }

      for (Field f : fields()) {
         String name = f.getName();
         if (!cat.equals("全部") && !category(name).equals(cat)) {
            continue;
         }
         if (!query.isEmpty() && !name.toLowerCase().contains(query)) {
            continue;
         }
         Sound snd = builtin(f);
         if (snd == null) {
            continue;
         }
         Table row = listTable.table().get();
         row.add(name).left().width(240.0F).padRight(10.0F);
         row.add(category(name)).left().width(88.0F).padRight(10.0F).color(Color.lightGray);
         B.button(row, "试听", "Play", () -> playBuiltin(snd, name), 90.0F, 38.0F);
         listTable.row();
         shown++;
      }
      if (shown == 0) {
         listTable.add("（无匹配音效）").left().pad(6.0F);
      }
   }

   static Sound projectSound(Path p) {
      String key = p.toString();
      Sound s = projectSounds.get(key);
      if (s != null) {
         return s;
      }
      try {
         s = Core.audio.newSound(new Fi(p.toFile()));
         if (s != null) {
            projectSounds.put(key, s);
         }
      } catch (Throwable e) {
         Vars.ui.showInfo("加载音效失败: " + p.getFileName() + " — " + e);
         s = null;
      }
      return s;
   }

   static void playProject(Path p, String displayName) {
      Sound s = projectSound(p);
      if (s != null) {
         startPlay(s, displayName);
      }
   }

   static void playBuiltin(Sound s, String displayName) {
      startPlay(s, displayName);
   }

   static void startPlay(Sound s, String displayName) {
      try {
         if (Core.audio == null || !Core.audio.initialized()) {
            Vars.ui.showInfo("音频系统未就绪，无法试听");
            return;
         }
         stopPlaying();
         // 先走 Sound.play()（带 AudioBus，遵守音量/并发/最短间隔设置）；
         // 返回 -1（被节流、懒加载未就绪、或工程音效 bus 为空）时退化为直接播一份，
         // 保证「连点就能听到」，同时不丢原有的音量/总线语义。
         int id = -1;
         try {
            id = s.play();
         } catch (Throwable ignored) {
         }
         if (id == -1) {
            Core.audio.play(s, 1.0F, 1.0F, 0.0F, false);
         }
         playing = s;
         playingName = displayName;
         if (statusLabel != null) {
            statusLabel.setText("正在试听: " + displayName);
         }
      } catch (Throwable e) {
         Vars.ui.showInfo("试听失败: " + e);
      }
   }

   static void stopPlaying() {
      try {
         if (playing != null && Core.audio != null) {
            Core.audio.stop(playing);
         }
      } catch (Throwable ignored) {
      }
      playing = null;
      playingName = null;
      if (statusLabel != null) {
         statusLabel.setText("（已停止）");
      }
   }

   static void disposeSounds() {
      stopPlaying();
      for (Sound s : new ArrayList<>(projectSounds.values())) {
         try {
            s.dispose();
         } catch (Throwable ignored) {
         }
      }
      projectSounds.clear();
   }
}
