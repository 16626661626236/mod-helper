package newtest;

import arc.Core;
import arc.func.Cons;
import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.graphics.g2d.TextureRegion;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Scaling;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

/**
 * 贴图词典（选贴图）：
 *  1. 工程贴图 = <工程>/sprites 下的图片，按第一层子目录归类（blocks / units / items / environment / 根目录 …），
 *     与 SpriteLibUI 的归类规则同源（SpriteLibUI.spriteCategory）；回填的是该图在 mod 里的贴图名（文件名去扩展名）。
 *  2. 原版贴图 = Core.atlas 里的 region（排除本 mod 自己的前缀），按归属内容归类（方块/单位/物品/液体/其它），
 *     与 SpriteLibUI 的归属判定同源（SpriteLibUI.regionCategory）。
 *  3. 每个模式列表最上面固定一条「空贴图」：选中即回填空字符串（名称留空 = 什么贴图也不显示）。
 *  4. 只做「列出 / 归类 / 点选」，不改任何贴图文件。
 */
public class TextureDictUI {
   private static final String ALL = "全部";
   private static final String[] VANILLA_CATS = {ALL, "方块", "单位", "物品", "液体", "其它"};

   public static void show(ModState mod, String field, Cons<String> cons) {
      new Picker(mod, cons).open();
   }

   private static final class Picker {
      final ModState mod;
      final boolean select;
      final Cons<String> cons;
      final BaseDialog dialog;
      final Table root;
      final Label modeHint = new Label("");
      final Table modeRow = new Table();
      final Table catRow = new Table();
      final Table listTable = new Table();
      final TextField search = new TextField("");
      final Map<Path, Texture> texCache = new LinkedHashMap<>();
      final String[] mode;
      final String[] cat = {ALL};
      final String[] query = {""};
      List<Path> fileList;
      List<AtlasRegion> regionList;

      Picker(ModState mod, Cons<String> cons) {
         this.mod = mod;
         this.cons = cons;
         this.select = cons != null;
         this.mode = new String[]{"vanilla"};
         this.dialog = new BaseDialog(select ? "贴图词典 - 点选填入名称" : "贴图词典 - 引用原版贴图");
         this.root = dialog.cont;
      }

      void open() {
         root.defaults().pad(3.0F);
         if (select) {
            final TextButton[] modeBtns = new TextButton[2];
            modeBtns[0] = modeRow.button("工程贴图/Project", () -> switchMode("project", modeBtns)).size(168.0F, 42.0F).padRight(6.0F).get();
            modeBtns[1] = modeRow.button("原版贴图/Vanilla", () -> switchMode("vanilla", modeBtns)).size(168.0F, 42.0F).get();
            modeBtns[0].getLabel().setFontScale(0.8F);
            modeBtns[1].getLabel().setFontScale(0.8F);
            modeBtns[0].setChecked(mode[0].equals("project"));
            modeBtns[1].setChecked(mode[0].equals("vanilla"));
            // 来源提示：直接压在这两个按钮正上方，切换时实时变字
            modeHint.setColor(Color.yellow);
            modeHint.setText(hintText());
            root.add(modeHint).left().padBottom(0.0F).row();
            root.add(modeRow).left().row();
         }

         root.add(catRow).left().padTop(2.0F).row();

         search.setMessageText("搜索贴图(如 copper-wall / flare / copper)...");
         search.changed(() -> {
            query[0] = search.getText() == null ? "" : search.getText().trim().toLowerCase();
            renderList();
         });
         root.add(search).width(UIUtil.fitW(560.0F)).padBottom(2.0F).row();

         ScrollPane pane = new ScrollPane(listTable);
         pane.setScrollingDisabled(false, false);
         root.add(pane).width(UIUtil.fitW(620.0F)).height(UIUtil.fitH(350.0F)).row();

         root.add(
               select
                  ? "点击“选择”：立即应用所选贴图名（导入原版贴图 / 填入字段）。「空贴图」= 名称留空，什么也不显示。「工程贴图」只回填名称，要导入像素请切到「原版贴图」。"
                  : "点击“引用”：复制原版贴图名到剪贴板。原版贴图无需复制文件，游戏会自动使用原版同名贴图（region 字段填该名字即可）；若希望 mod 自带，请手动把对应 png 放入 sprites/blocks/（引用官方贴图请遵守官方使用声明）"
            )
            .left()
            .wrap()
            .width(UIUtil.fitW(600.0F))
            .padTop(4.0F);

         dialog.addCloseButton();
         dialog.hidden(this::dispose);
         dialog.show();
         buildCatRow();
         renderList();
      }

      /** 来源提示文案：工程贴图 = Mod 自己的 sprites，原版贴图 = 游戏图集 region。 */
      String hintText() {
         return mode[0].equals("project") ? "当前显示为Mod贴图" : "当前显示为原版贴图";
      }

      void switchMode(String m, TextButton[] modeBtns) {
         if (mode[0].equals(m)) {
            return;
         }
         mode[0] = m;
         cat[0] = ALL;
         modeBtns[0].setChecked(m.equals("project"));
         modeBtns[1].setChecked(m.equals("vanilla"));
         modeHint.setText(hintText());
         buildCatRow();
         renderList();
      }

      void buildCatRow() {
         catRow.clear();
         List<String> cats = new ArrayList<>();
         cats.add(ALL);
         if (mode[0].equals("project")) {
            Set<String> dirs = new LinkedHashSet<>();
            for (Path p : files()) {
               String c = SpriteLibUI.spriteCategory(relOf(p));
               if (!c.equals("根目录")) {
                  dirs.add(c);
               }
            }
            cats.addAll(dirs);
            if (anyRootFile()) {
               cats.add("根目录");
            }
         } else {
            for (String s : VANILLA_CATS) {
               if (!s.equals(ALL)) {
                  cats.add(s);
               }
            }
         }

         final TextButton[] btns = new TextButton[cats.size()];
         for (int i = 0; i < cats.size(); i++) {
            final String key = cats.get(i);
            btns[i] = catRow.button(SpriteLibUI.catLabel(key), () -> {
               cat[0] = key;
               for (int k = 0; k < btns.length; k++) {
                  btns[k].setChecked(cats.get(k).equals(key));
               }
               renderList();
            }).size(118.0F, 42.0F).padRight(4.0F).get();
            btns[i].getLabel().setFontScale(0.8F);
            btns[i].setChecked(key.equals(cat[0]));
            if ((i + 1) % 5 == 0) {
               catRow.row();
            }
         }

         if (!cats.contains(cat[0])) {
            cat[0] = ALL;
            btns[0].setChecked(true);
         }
      }

      void renderList() {
         listTable.clear();
         if (select) {
            noneRow();
         }
         if (mode[0].equals("project")) {
            renderProject();
         } else {
            renderVanilla();
         }
      }

      void renderProject() {
         if (mod == null) {
            listTable.add("（未绑定工程：工程贴图需要在工程内打开编辑器才能列出；这里只能选原版贴图）")
               .left()
               .wrap()
               .width(UIUtil.fitW(560.0F))
               .pad(6.0F);
            return;
         }
         int shown = 0;
         for (Path p : files()) {
            String rel = relOf(p);
            if (!cat[0].equals(ALL) && !SpriteLibUI.spriteCategory(rel).equals(cat[0])) {
               continue;
            }
            if (!query[0].isEmpty() && !rel.toLowerCase().contains(query[0])) {
               continue;
            }
            Table row = listTable.table().get();
            TextureRegion tr = texOf(p);
            if (tr != null) {
               Image im = new Image(tr);
               im.setScaling(Scaling.fit);
               row.add(im).size(40.0F, 40.0F).padRight(8.0F);
            } else {
               row.add("×").size(40.0F, 40.0F).color(Color.scarlet).padRight(8.0F);
            }
            B.scrollText(row, rel, 300.0F, 40.0F).padRight(8.0F);
            pickButton(row, baseName(p));
            listTable.row();
            shown++;
         }
         if (shown == 0) {
            listTable.add(files().isEmpty() ? "（sprites/ 为空：先在内容库「贴图 sprites」页导入图片，或用内容模板生成）" : "（无匹配贴图）")
               .left()
               .wrap()
               .width(UIUtil.fitW(560.0F))
               .pad(6.0F);
         }
      }

      void renderVanilla() {
         final String q = query[0];
         List<AtlasRegion> list = new ArrayList<>(regions());
         Collections.sort(list, (a, b) -> {
            int sa = score(a.name, q);
            int sb = score(b.name, q);
            return sa != sb ? Integer.compare(sa, sb) : a.name.compareTo(b.name);
         });

         int shown = 0;
         for (AtlasRegion r : list) {
            if (!cat[0].equals(ALL) && !SpriteLibUI.regionCategory(r).equals(cat[0])) {
               continue;
            }
            if (!q.isEmpty() && !r.name.toLowerCase().contains(q)) {
               continue;
            }
            Table row = listTable.table().get();
            Image im = new Image(r);
            im.setScaling(Scaling.fit);
            row.add(im).size(40.0F, 40.0F).padRight(8.0F);
            B.scrollText(row, r.name, 300.0F, 40.0F).padRight(8.0F);
            pickButton(row, r.name);
            listTable.row();
            shown++;
         }
         if (shown == 0) {
            listTable.add("（无匹配贴图）").left().pad(6.0F);
         }
      }

      /** 固定第一条：空贴图（什么也不显示）。 */
      void noneRow() {
         Table row = listTable.table().get();
         row.add("空").size(40.0F, 40.0F).color(Color.lightGray).padRight(8.0F);
         B.scrollText(row, "空贴图（不显示 / None）", 300.0F, 40.0F).padRight(8.0F);
         B.button(row, "选择", "Select", () -> {
            if (cons != null) {
               cons.get("");
            }
            dialog.hide();
            Vars.ui.showInfoToast("已选择「空贴图」：该槽位贴图会被清成透明（不显示任何像素）", 3.0F);
         }, 90.0F, 44.0F).padRight(6.0F);
         listTable.row();
      }

      void pickButton(Table row, String name) {
         if (select) {
            B.button(row, "选择", "Select", () -> {
               if (cons != null) {
                  cons.get(name);
               }
               dialog.hide();
            }, 90.0F, 44.0F).padRight(6.0F);
         } else {
            B.button(row, "引用", "Use", () -> reference(name), 90.0F, 44.0F).padRight(6.0F);
         }
      }

      Path spritesDir() {
         if (mod == null) {
            return null;
         }
         try {
            return ModManager.projectRoot(mod).resolve("sprites");
         } catch (Throwable e) {
            return null;
         }
      }

      List<Path> files() {
         if (fileList != null) {
            return fileList;
         }
         fileList = new ArrayList<>();
         Path dir = spritesDir();
         if (dir != null && Files.isDirectory(dir)) {
            try (Stream<Path> s = Files.walk(dir)) {
               s.filter(p -> Files.isRegularFile(p)).filter(p -> isImage(p.getFileName().toString())).forEach(fileList::add);
            } catch (Throwable ignored) {
            }
         }
         Collections.sort(fileList, (a, b) -> relOf(a).compareToIgnoreCase(relOf(b)));
         return fileList;
      }

      String relOf(Path p) {
         try {
            return spritesDir().relativize(p).toString().replace('\\', '/');
         } catch (Throwable e) {
            return p.getFileName().toString();
         }
      }

      String baseName(Path p) {
         String n = p.getFileName().toString();
         int dot = n.lastIndexOf('.');
         return dot > 0 ? n.substring(0, dot) : n;
      }

      boolean anyRootFile() {
         for (Path p : files()) {
            if (SpriteLibUI.spriteCategory(relOf(p)).equals("根目录")) {
               return true;
            }
         }
         return false;
      }

      List<AtlasRegion> regions() {
         if (regionList != null) {
            return regionList;
         }
         regionList = new ArrayList<>();
         String prefix = mod != null && mod.name != null && !mod.name.isEmpty() ? mod.name + "-" : null;
         try {
            for (AtlasRegion r : Core.atlas.getRegions()) {
               if (r == null || r.name == null) {
                  continue;
               }
               if (prefix != null && r.name.startsWith(prefix)) {
                  continue;
               }
               regionList.add(r);
            }
         } catch (Throwable ignored) {
         }
         return regionList;
      }

      TextureRegion texOf(Path p) {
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

      void dispose() {
         for (Texture t : new ArrayList<>(texCache.values())) {
            try {
               t.dispose();
            } catch (Throwable ignored) {
            }
         }
         texCache.clear();
      }
   }

   private static boolean isImage(String fileName) {
      String n = fileName.toLowerCase();
      return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg");
   }

   private static int score(String name, String q) {
      if (q.isEmpty()) {
         return 0;
      } else if (name.startsWith(q)) {
         return 0;
      } else {
         return name.contains(q) ? 1 : 2;
      }
   }

   private static void reference(String name) {
      try {
         ClipboardUtil.copy(name);
         Vars.ui.showInfoToast("已复制贴图名 " + name + "：原版贴图无需复制文件，把该名字填入内容的 region 字段即可自动使用原版贴图", 4.0F);
      } catch (Exception e) {
         Vars.ui.showInfo("引用失败: " + e);
      }
   }
}
