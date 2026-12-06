package newtest;

import arc.Core;
import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.graphics.g2d.TextureRegion;
import arc.scene.ui.Image;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Scaling;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.UnitType;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.world.Block;

/**
 * 贴图浏览（顶部「贴图」按钮）。
 *
 * 说明：
 *  1. 工程贴图 = <工程>/sprites/ 下的 png/jpg，按所在子目录归类（blocks / units / items / environment / 根目录 …）。
 *  2. 原版贴图 = 游戏图集（Core.atlas）里所有 region，按「归属内容」归类：
 *     名字正好是某个方块/单位/物品/液体的名字（或其 -xxx 分部件、数字变体）→ 归到那一类，否则「其它」。
 *  3. 只做「列出 / 归类 / 看图」，不改任何贴图文件。
 */
public final class SpriteLibUI {
   public static final String VANILLA_CATS = "全部;方块;单位;物品;液体;其它";

   private static BaseDialog dialog;
   private static Table listTable;
   private static Table catRow;
   private static ModState currentMod;
   private static String mode = "project";
   private static String projectCat = "全部";
   private static String vanillaCat = "全部";
   private static String query = "";

   private static final Map<Path, Texture> texCache = new LinkedHashMap<>();
   private static List<Path> projectFiles;
   private static List<AtlasRegion> vanillaRegions;
   private static final Map<String, String> regionCatCache = new LinkedHashMap<>();
   private static List<String> blockNames;
   private static List<String> unitNames;
   private static List<String> itemNames;
   private static List<String> liquidNames;

   private SpriteLibUI() {
   }

   public static void show(ModState mod) {
      currentMod = mod;
      mode = "project";
      projectCat = "全部";
      vanillaCat = "全部";
      query = "";
      projectFiles = null;
      vanillaRegions = null;
      regionCatCache.clear();

      dialog = new BaseDialog("贴图");
      Table root = dialog.cont;
      root.defaults().pad(3.0F);
      root.add("工程贴图按 sprites/ 下的子目录归类；原版贴图按归属内容（方块/单位/物品/液体）归类。")
         .width(UIUtil.fitW(700.0F))
         .wrap()
         .left()
         .color(Color.lightGray)
         .row();

      Table modeRow = new Table();
      final TextButton[] modeBtns = new TextButton[2];
      modeBtns[0] = modeRow.button("工程贴图/Project", () -> {
         mode = "project";
         modeBtns[0].setChecked(true);
         modeBtns[1].setChecked(false);
         buildCatRow();
         renderList();
      }).size(150.0F, 42.0F).padRight(6.0F).get();
      modeBtns[1] = modeRow.button("原版贴图/Vanilla", () -> {
         mode = "vanilla";
         modeBtns[1].setChecked(true);
         modeBtns[0].setChecked(false);
         buildCatRow();
         renderList();
      }).size(150.0F, 42.0F).get();
      modeBtns[0].getLabel().setFontScale(0.85F);
      modeBtns[1].getLabel().setFontScale(0.85F);
      modeBtns[0].setChecked(true);
      root.add(modeRow).left().row();

      catRow = new Table();
      root.add(catRow).left().padTop(2.0F).row();

      TextField search = new TextField("");
      search.setMessageText("搜索贴图名（如 copper / wall / flare ...）");
      search.changed(() -> {
         query = search.getText() == null ? "" : search.getText().trim().toLowerCase();
         renderList();
      });
      root.add(search).width(UIUtil.fitW(420.0F)).padTop(4.0F).left().row();

      listTable = new Table();
      ScrollPane pane = new ScrollPane(listTable);
      pane.setScrollingDisabled(false, false);
      root.add(pane).width(UIUtil.fitW(740.0F)).height(UIUtil.fitH(320.0F)).padTop(4.0F).row();

      dialog.addCloseButton();
      dialog.hidden(SpriteLibUI::disposeTex);
      dialog.show();
      buildCatRow();
      renderList();
   }

   /** 纯函数：工程贴图相对路径（相对 sprites/）→ 归类 = 第一层子目录；根目录下的图归「根目录」。 */
   public static String spriteCategory(String relPath) {
      if (relPath == null || relPath.isEmpty()) {
         return "根目录";
      }
      String p = relPath.replace('\\', '/');
      int slash = p.indexOf('/');
      if (slash <= 0) {
         return "根目录";
      }
      return p.substring(0, slash);
   }

   /** 纯函数：分类键 → 按钮文案（中英双语；分类键本身不变，只有显示变了）。 */
   public static String catLabel(String key) {
      if (key == null) {
         return "";
      }
      if (key.equals("全部")) {
         return "全部/All";
      }
      if (key.equals("根目录")) {
         return "根目录/Root";
      }
      if (key.equals("blocks")) {
         return "blocks/方块";
      }
      if (key.equals("content")) {
         return "content/内容";
      }
      if (key.equals("environment")) {
         return "environment/环境";
      }
      if (key.equals("items")) {
         return "items/物品";
      }
      if (key.equals("units")) {
         return "units/单位";
      }
      if (key.equals("方块")) {
         return "方块/Block";
      }
      if (key.equals("单位")) {
         return "单位/Unit";
      }
      if (key.equals("物品")) {
         return "物品/Item";
      }
      if (key.equals("液体")) {
         return "液体/Liquid";
      }
      if (key.equals("其它")) {
         return "其它/Other";
      }
      return key;
   }

   /**
    * 纯函数：原版 region 名 → 归属归类。
    * 判定顺序：名字完全等于某内容名 → 去掉结尾数字后再比对 → 按 '-' 逐段截断比对。
    */
   public static String contentCategory(String regionName, Collection<String> blocks, Collection<String> units, Collection<String> items, Collection<String> liquids) {
      if (regionName == null) {
         return "其它";
      }
      List<String> cands = new ArrayList<>();
      cands.add(regionName);
      String noDigits = stripTrailingDigits(regionName);
      if (!noDigits.equals(regionName)) {
         cands.add(noDigits);
      }
      for (String cand : cands) {
         String hit = lookup(cand, blocks, units, items, liquids);
         if (hit != null) {
            return hit;
         }
         String s = cand;
         while (true) {
            int dash = s.lastIndexOf('-');
            if (dash <= 0) {
               break;
            }
            s = s.substring(0, dash);
            hit = lookup(s, blocks, units, items, liquids);
            if (hit != null) {
               return hit;
            }
         }
      }
      // 原版矿石：ore-xxx 贴图属于方块（矿物方块）
      if (regionName.startsWith("ore-")) {
         return "方块";
      }
      return "其它";
   }

   static String lookup(String name, Collection<String> blocks, Collection<String> units, Collection<String> items, Collection<String> liquids) {
      if (name == null || name.isEmpty()) {
         return null;
      }
      if (blocks.contains(name)) {
         return "方块";
      }
      if (units.contains(name)) {
         return "单位";
      }
      if (items.contains(name)) {
         return "物品";
      }
      if (liquids.contains(name)) {
         return "液体";
      }
      return null;
   }

   static String stripTrailingDigits(String s) {
      int end = s.length();
      while (end > 0 && Character.isDigit(s.charAt(end - 1))) {
         end--;
      }
      return end == 0 ? s : s.substring(0, end);
   }

   static List<Path> files() {
      if (projectFiles != null) {
         return projectFiles;
      }
      List<Path> out = new ArrayList<>();
      Path dir;
      try {
         dir = ModManager.projectRoot(currentMod).resolve("sprites");
      } catch (Throwable e) {
         projectFiles = out;
         return out;
      }
      if (Files.isDirectory(dir)) {
         try (Stream<Path> s = Files.walk(dir)) {
            s.filter(p -> Files.isRegularFile(p)).filter(p -> isImage(p.getFileName().toString())).forEach(out::add);
         } catch (Throwable ignored) {
         }
      }
      Collections.sort(out, (a, b) -> relOf(a).compareToIgnoreCase(relOf(b)));
      projectFiles = out;
      return out;
   }

   static String relOf(Path p) {
      try {
         Path base = ModManager.projectRoot(currentMod).resolve("sprites");
         return base.relativize(p).toString().replace('\\', '/');
      } catch (Throwable e) {
         return p.getFileName().toString();
      }
   }

   static boolean isImage(String fileName) {
      String n = fileName.toLowerCase();
      return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg");
   }

   static List<AtlasRegion> regions() {
      if (vanillaRegions != null) {
         return vanillaRegions;
      }
      List<AtlasRegion> out = new ArrayList<>();
      try {
         for (AtlasRegion r : Core.atlas.getRegions()) {
            if (r != null && r.name != null && r.found()) {
               out.add(r);
            }
         }
      } catch (Throwable ignored) {
      }
      Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
      vanillaRegions = out;
      return out;
   }

   static void ensureContentNames() {
      if (blockNames != null) {
         return;
      }
      blockNames = new ArrayList<>();
      unitNames = new ArrayList<>();
      itemNames = new ArrayList<>();
      liquidNames = new ArrayList<>();
      try {
         for (Block b : Vars.content.blocks()) {
            blockNames.add(b.name);
         }
      } catch (Throwable ignored) {
      }
      try {
         for (UnitType u : Vars.content.units()) {
            unitNames.add(u.name);
         }
      } catch (Throwable ignored) {
      }
      try {
         for (Item i : Vars.content.items()) {
            itemNames.add(i.name);
         }
      } catch (Throwable ignored) {
      }
      try {
         for (Liquid l : Vars.content.liquids()) {
            liquidNames.add(l.name);
         }
      } catch (Throwable ignored) {
      }
   }

   static String regionCategory(AtlasRegion r) {
      String c = regionCatCache.get(r.name);
      if (c != null) {
         return c;
      }
      ensureContentNames();
      c = contentCategory(r.name, blockNames, unitNames, itemNames, liquidNames);
      regionCatCache.put(r.name, c);
      return c;
   }

   static void buildCatRow() {
      if (catRow == null) {
         return;
      }
      catRow.clear();
      List<String> cats = new ArrayList<>();
      cats.add("全部");
      if (mode.equals("project")) {
         Set<String> dirs = new LinkedHashSet<>();
         for (Path p : files()) {
            String c = spriteCategory(relOf(p));
            if (!c.equals("根目录")) {
               dirs.add(c);
            }
         }
         cats.addAll(dirs);
         if (anyRootFile()) {
            cats.add("根目录");
         }
      } else {
         for (String s : VANILLA_CATS.split(";")) {
            if (!s.equals("全部")) {
               cats.add(s);
            }
         }
      }

      final TextButton[] btns = new TextButton[cats.size()];
      for (int i = 0; i < cats.size(); i++) {
         final String c = cats.get(i);
         btns[i] = catRow.button(catLabel(c), () -> {
            if (mode.equals("project")) {
               projectCat = c;
            } else {
               vanillaCat = c;
            }
            for (int k = 0; k < btns.length; k++) {
               btns[k].setChecked(cats.get(k).equals(c));
            }
            renderList();
         }).size(118.0F, 42.0F).padRight(4.0F).get();
         btns[i].getLabel().setFontScale(0.8F);
         if (mode.equals("project")) {
            btns[i].setChecked(c.equals(projectCat));
         } else {
            btns[i].setChecked(c.equals(vanillaCat));
         }
         if ((i + 1) % 6 == 0) {
            catRow.row();
         }
      }
      if (!cats.contains(mode.equals("project") ? projectCat : vanillaCat)) {
         if (mode.equals("project")) {
            projectCat = "全部";
         } else {
            vanillaCat = "全部";
         }
         btns[0].setChecked(true);
      }
   }

   static boolean anyRootFile() {
      for (Path p : files()) {
         if (spriteCategory(relOf(p)).equals("根目录")) {
            return true;
         }
      }
      return false;
   }

   static void renderList() {
      if (listTable == null) {
         return;
      }
      listTable.clear();
      int shown = 0;
      if (mode.equals("project")) {
         for (Path p : files()) {
            String rel = relOf(p);
            String c = spriteCategory(rel);
            if (!projectCat.equals("全部") && !c.equals(projectCat)) {
               continue;
            }
            if (!query.isEmpty() && !rel.toLowerCase().contains(query)) {
               continue;
            }
            Table row = listTable.table().get();
            TextureRegion tr = projectTex(p);
            if (tr != null) {
               Image im = new Image(tr);
               im.setScaling(Scaling.fit);
               row.add(im).size(44.0F, 44.0F).padRight(8.0F);
            } else {
               row.add("×").size(44.0F, 44.0F).color(Color.scarlet).padRight(8.0F);
            }
            row.add(rel).left().width(360.0F).ellipsis(true).padRight(10.0F);
            row.add(c).left().width(110.0F).color(Color.lightGray);
            listTable.row();
            shown++;
         }
         if (shown == 0) {
            listTable.add(files().isEmpty() ? "（sprites/ 为空：先在内容库「贴图 sprites」页导入图片，或用内容模板生成）" : "（无匹配贴图）")
               .left()
               .wrap()
               .width(UIUtil.fitW(650.0F))
               .pad(6.0F);
         }
         return;
      }

      for (AtlasRegion r : regions()) {
         String name = r.name;
         String c = regionCategory(r);
         if (!vanillaCat.equals("全部") && !c.equals(vanillaCat)) {
            continue;
         }
         if (!query.isEmpty() && !name.toLowerCase().contains(query)) {
            continue;
         }
         Table row = listTable.table().get();
         Image im = new Image(r);
         im.setScaling(Scaling.fit);
         row.add(im).size(44.0F, 44.0F).padRight(8.0F);
         row.add(name).left().width(360.0F).ellipsis(true).padRight(10.0F);
         row.add(c).left().width(110.0F).color(Color.lightGray);
         listTable.row();
         shown++;
      }
      if (shown == 0) {
         listTable.add("（无匹配贴图）").left().pad(6.0F);
      }
   }

   static TextureRegion projectTex(Path p) {
      Texture t = texCache.get(p);
      if (t != null) {
         return new TextureRegion(t);
      }
      try {
         Pixmap pm = new Pixmap(new Fi(p.toFile()));
         t = new Texture(pm);
         pm.dispose();
         texCache.put(p, t);
         return new TextureRegion(t);
      } catch (Throwable e) {
         return null;
      }
   }

   static void disposeTex() {
      for (Texture t : new ArrayList<>(texCache.values())) {
         try {
            t.dispose();
         } catch (Throwable ignored) {
         }
      }
      texCache.clear();
   }
}
