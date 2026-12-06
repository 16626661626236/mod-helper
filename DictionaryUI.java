package newtest;

import arc.audio.Sound;
import arc.func.Cons;
import arc.graphics.Color;
import arc.graphics.g2d.TextureRegion;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import mindustry.Vars;
import mindustry.content.Bullets;
import mindustry.content.Fx;
import mindustry.entities.Effect;
import mindustry.entities.bullet.BulletType;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.type.Weather;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.world.Block;

public class DictionaryUI {
   private static final String[][] CATS = new String[][]{
      {"方块", "blocks"},
      {"单位", "units"},
      {"物品", "items"},
      {"液体", "liquids"},
      {"天气", "weathers"},
      {"状态", "status"},
      {"效果", "effects"},
      {"子弹", "bullets"},
      {"音效", "sounds"}
   };
   private static final String[] SOUND_NAMES = new String[]{
      "laser",
      "shoot",
      "explosion",
      "break",
      "place",
      "beam",
      "boom",
      "pew",
      "spark",
      "artillery",
      "bolt",
      "cannon",
      "drill",
      "impact",
      "railgun",
      "spray",
      "tractorbeam"
   };
   private static String current = "blocks";
   private static String query = "";
   private static Table list;
   private static Cons<String> picker;
   private static Label status;

   public static void show(Cons<String> var0) {
      picker = var0;
      BaseDialog var1 = new BaseDialog("名称词典（点\"选择\"→复制英文名到剪贴板）");
      Table var2 = var1.cont;
      var2.defaults().pad(2.0F);
      TextField var3 = new TextField("");
      var3.setMessageText("搜索(如 flare / copper / burning)...");
      var2.add(var3).width(520.0F).padBottom(2.0F);
      var2.row();
      Table var4 = var2.table().get();

      for (String[] var8 : CATS) {
         var4.button(var8[0], () -> {
            current = var8[1];
            fill();
         }).size(86.0F, 40.0F).padRight(4.0F);
      }

      var2.row();
      list = new Table();
      ScrollPane var9 = new ScrollPane(list);
      var9.setScrollingDisabled(false, false);
      var2.add(var9).width(UIUtil.fitW(580.0F)).height(UIUtil.fitH(360.0F));
      var2.row();
      status = new Label("");
      status.setColor(Color.green);
      var2.add(status).left().padTop(4.0F);
      var2.row();
      var1.addCloseButton();
      var1.show();
      var3.changed(() -> {
         query = var3.getText();
         fill();
      });
      fill();
   }

   public static void show(Cons<String> var0, String var1) {
      current = var1;
      show(var0);
   }

   private static void fill() {
      list.clear();
      ArrayList<DictionaryUI.Row> var0 = new ArrayList<>();
      String var1 = current;
      switch (var1) {
         case "blocks":
            for (Block var26 : Vars.content.blocks()) {
               var0.add(new DictionaryUI.Row(var26.name, var26.localizedName, var26.uiIcon));
            }
            break;
         case "units":
            for (UnitType var25 : Vars.content.units()) {
               var0.add(new DictionaryUI.Row(var25.name, var25.localizedName, var25.uiIcon));
            }
            break;
         case "items":
            for (Item var24 : Vars.content.items()) {
               var0.add(new DictionaryUI.Row(var24.name, var24.localizedName, var24.uiIcon));
            }
            break;
         case "liquids":
            for (Liquid var23 : Vars.content.liquids()) {
               var0.add(new DictionaryUI.Row(var23.name, var23.localizedName, var23.uiIcon));
            }
            break;
         case "weathers":
            for (Weather var22 : Vars.content.weathers()) {
               var0.add(new DictionaryUI.Row(var22.name, var22.localizedName, var22.uiIcon));
            }
            break;
         case "status":
            for (StatusEffect var21 : Vars.content.statusEffects()) {
               var0.add(new DictionaryUI.Row(var21.name, var21.localizedName, var21.uiIcon));
            }
            break;
         case "effects":
            for (String var32 : effectNames()) {
               var0.add(new DictionaryUI.Row(var32, null, null));
            }
            break;
         case "bullets":
            for (String var31 : bulletNames()) {
               var0.add(new DictionaryUI.Row(var31, null, null));
            }
            break;
         case "sounds":
            for (String var6 : soundNames()) {
               var0.add(new DictionaryUI.Row(var6, null, null));
            }
      }

      var1 = query.trim().toLowerCase();
      final String var33 = var1;
      ArrayList<DictionaryUI.Row> var8 = new ArrayList<>();

      for (DictionaryUI.Row var27 : var0) {
         if (var1.isEmpty() || var27.name.toLowerCase().contains(var1)) {
            var8.add(var27);
         }
      }

      Collections.sort(var8, (var1x, var2) -> {
         int var3 = score(var1x.name, var33);
         int var4 = score(var2.name, var33);
         return var3 != var4 ? Integer.compare(var3, var4) : var1x.name.compareTo(var2.name);
      });
      if (var8.isEmpty()) {
         list.add("（无匹配）").left().pad(6.0F);
      } else {
         for (DictionaryUI.Row var28 : var8) {
            addRow(var28.name, var28.localized, var28.icon);
         }
      }
   }

   private static int score(String var0, String var1) {
      if (var1.isEmpty()) {
         return 0;
      } else if (var0.startsWith(var1)) {
         return 0;
      } else {
         return var0.contains(var1) ? 1 : 2;
      }
   }

   private static void addRow(String var0, String var1, TextureRegion var2) {
      Table var3 = list.table().get();
      if (var2 != null) {
         var3.add(new Image(var2)).size(40.0F, 40.0F).padRight(8.0F);
      } else {
         var3.add("").width(48.0F);
      }

      B.scrollText(var3, var0, 210.0F, 40.0F).padRight(8.0F);
      if (var1 != null && !var1.isEmpty() && !var1.equals(var0)) {
         B.scrollText(var3, "(" + var1 + ")", 180.0F, 40.0F);
      }

      B.button(var3, "选择", "Select", () -> pick(var0), 90.0F, 44.0F).padRight(6.0F);
      // 11/18：只有「效果 / 音效」这两类需要听/看，右侧补「预览」；其它分类行保持原样不动。
      if ("effects".equals(current) || "sounds".equals(current)) {
         B.button(var3, "预览", "Preview", () -> previewRow(current, var0), 80.0F, 44.0F).padRight(6.0F);
      }
      list.row();
   }

   /** 「效果 / 音效」行的预览：特效开小窗实时播放，音效直接试听。 */
   private static void previewRow(String cat, String name) {
      if ("effects".equals(cat)) {
         FxLibUI.previewByName(name);
      } else if ("sounds".equals(cat)) {
         SoundLibUI.previewByName(null, name);
      }
   }

   private static String[] soundNames() {
      ArrayList<String> var0 = new ArrayList<>();

      try {
         Class var1 = Class.forName("mindustry.gen.Sounds");

         for (Field var5 : var1.getFields()) {
            if (Modifier.isStatic(var5.getModifiers()) && Sound.class.isAssignableFrom(var5.getType())) {
               var0.add(var5.getName());
            }
         }
      } catch (Throwable var6) {
      }

      if (var0.isEmpty()) {
         for (String var10 : new String[]{"shoot", "explosion", "blockBreak1", "blockPlace1", "beamPlasma", "beamHeal", "shootLaser", "shootArtillery"}) {
            var0.add(var10);
         }
      }

      Collections.sort(var0);
      return var0.toArray(new String[0]);
   }

   private static String[] bulletNames() {
      ArrayList<String> var0 = new ArrayList<>();

      try {
         Field[] var1 = Bullets.class.getFields();

         for (Field var5 : var1) {
            if (Modifier.isStatic(var5.getModifiers()) && BulletType.class.isAssignableFrom(var5.getType())) {
               var0.add(var5.getName());
            }
         }
      } catch (Throwable var6) {
      }

      return var0.toArray(new String[0]);
   }

   private static String[] effectNames() {
      ArrayList<String> var0 = new ArrayList<>();

      try {
         Field[] var1 = Fx.class.getFields();

         for (Field var5 : var1) {
            if (Modifier.isStatic(var5.getModifiers()) && Effect.class.isAssignableFrom(var5.getType())) {
               var0.add(var5.getName());
            }
         }
      } catch (Throwable var6) {
      }

      return var0.toArray(new String[0]);
   }

   private static void pick(String var0) {
      if (picker != null) {
         picker.get(var0);
      }

      if (status != null) {
         status.setText("已复制 【" + var0 + "】到剪贴板，可粘贴到任意输入框");
      }

      ClipboardUtil.copy(var0);
   }

   private static final class Row {
      String name;
      String localized;
      TextureRegion icon;

      Row(String var1, String var2, TextureRegion var3) {
         this.name = var1;
         this.localized = var2;
         this.icon = var3;
      }
   }
}
