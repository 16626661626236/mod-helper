package newtest;

import arc.audio.Sound;
import arc.func.Cons;
import arc.graphics.Color;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.Jval;
import arc.util.serialization.JsonWriter.OutputType;
import arc.util.serialization.Jval.Jformat;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class SoundBindUI {
   private static String[] fieldsFor(String var0) {
      if (var0 == null) {
         var0 = "";
      }

      String var1 = var0.toLowerCase();
      if (var1.contains("turret")) {
         return new String[]{"shootSound", "chargeSound", "activeSound", "hitSound", "despawnSound", "ambientSound", "placeSound", "breakSound"};
      } else if (var1.equals("flying")
         || var1.equals("Flying")
         || var1.equals("mech")
         || var1.equals("legs")
         || var1.equals("naval")
         || var1.equals("tank")
         || var1.equals("crawl")
         || var1.equals("payload")
         || var1.equals("missile")
         || var1.equals("tether")
         || var1.equals("hover")) {
         return new String[]{
            "shootSound", "chargeSound", "activeSound", "deathSound", "wreckSound", "loopSound", "stepSound", "mineSound", "moveSound", "tankMoveSound"
         };
      } else {
         return var1.contains("bullet")
            ? new String[]{"shootSound", "hitSound", "despawnSound", "healSound"}
            : new String[]{"placeSound", "breakSound", "destroySound", "ambientSound", "configureSound", "shootSound", "hitSound", "despawnSound"};
      }
   }

   public static void show(ModState var0) {
      BaseDialog var1 = new BaseDialog("音效绑定（炮塔/单位攻击音效等）");
      Table var2 = var1.cont;
      var2.defaults().pad(3.0F);
      var2.add("用法：左边填音频名，右边选/填目标内容与字段 → 保存。\n音频名可以是：①工程 sounds/ 里的文件名（不含扩展名）；②游戏内置音效名（点\"内置音效\"查看）。\n目标内容填内容名（如 myturret），或填 全部 表示给所有同类内容都填上这个字段。")
         .left()
         .wrap()
         .width(UIUtil.fitW(780.0F))
         .color(Color.lightGray);
      var2.row();
      ArrayList var3 = new ArrayList();
      var3.add(new SoundBindUI.Row());
      Table var4 = new Table();
      ScrollPane var5 = new ScrollPane(var4);
      var5.setScrollingDisabled(false, false);
      var2.add(var5).width(UIUtil.fitW(780.0F)).height(UIUtil.fitH(300.0F));
      var2.row();
      Table var6 = var2.table().get();
      B.button(var6, "+ 添加一行", "Add Row", () -> {
         var3.add(new SoundBindUI.Row());
         rebuild(var4, var3, var0);
      }, 140.0F, 46.0F).padRight(8.0F);
      B.button(var6, "- 删除末行", "Remove Row", () -> {
         if (var3.size() > 1) {
            var3.remove(var3.size() - 1);
         }

         rebuild(var4, var3, var0);
      }, 140.0F, 46.0F).padRight(8.0F);
      B.button(var6, "查看 sounds/", "List Audio", () -> listSounds(var0), 140.0F, 46.0F).padRight(8.0F);
      B.button(var6, "内置音效", "Built-in", () -> listBuiltin(), 120.0F, 46.0F).padRight(8.0F);
      B.button(var6, "保存", "Save", () -> save(var3, var0), 100.0F, 46.0F);
      var2.row();
      Table var7 = var2.table().get();
      B.button(var7, "导入音频到 sounds/", "Import Audio", () -> ImportUI.importAudio(var0), 200.0F, 46.0F).padRight(8.0F);
      B.button(var7, "批量填入(同类内容全部)", "Fill All", () -> fillAllDialog(var0), 240.0F, 46.0F);
      var2.row();
      rebuild(var4, var3, var0);
      B.button(var2, "关闭", "Close", () -> var1.hide(), 100.0F, 44.0F).padTop(8.0F);
      var1.show();
   }

   private static void rebuild(Table var0, List<SoundBindUI.Row> var1, ModState var2) {
      var0.clear();
      List<SoundBindUI.Target> var3 = scanTargets(var2);

      for (int var4 = 0; var4 < var1.size(); var4++) {
         int var5 = var4;
         SoundBindUI.Row var6 = (SoundBindUI.Row)var1.get(var4);
         Table var7 = var0.table().get();
         var7.add("音频名:").left().padRight(4.0F);
         TextField var8 = new TextField(var6.sound);
         var8.setMessageText("sounds/ 文件名 或 内置音效名");
         var8.changed(() -> var6.sound = var8.getText().trim());
         var7.add(var8).width(180.0F).padRight(4.0F);
         B.button(var7, "音频", "Snd", () -> pickSound(var2, var2xx -> {
               var6.sound = var2xx;
               var8.setText(var2xx);
            }), 80.0F, 42.0F).padRight(4.0F);
         // 11/18：右侧补「预览」——按音频名输入框当前文本直接试听（内置名优先，其次工程 sounds/）
         B.button(var7, "预览", "Play", () -> SoundLibUI.previewByName(var2, var8.getText()), 66.0F, 42.0F).padRight(10.0F);
         var7.add("目标:").left().padRight(4.0F);
         TextField var9 = new TextField(var6.target);
         var9.setMessageText("内容名 或 全部");
         var9.changed(() -> var6.target = var9.getText().trim());
         var7.add(var9).width(150.0F).padRight(4.0F);
         B.button(var7, "内容", "Pick", () -> pickTarget(var3, var2xx -> {
               var6.target = var2xx;
               var9.setText(var2xx);
            }), 80.0F, 42.0F).padRight(10.0F);
         var7.add("字段:").left().padRight(4.0F);
         TextField var10 = new TextField(var6.field);
         var10.setMessageText("如 shootSound");
         var10.changed(() -> var6.field = var10.getText().trim());
         var7.add(var10).width(150.0F).padRight(4.0F);
         B.button(var7, "字段", "Field", () -> pickField(var6.target, var3, var2xx -> {
               var6.field = var2xx;
               var10.setText(var2xx);
            }), 80.0F, 42.0F).padRight(6.0F);
         B.button(var7, "删除", "Del", () -> {
            var1.remove(var5);
            rebuild(var0, var1, var2);
         }, 80.0F, 42.0F);
         var0.row();
      }

      if (var1.isEmpty()) {
         var0.add("（无绑定行）").left().color(Color.lightGray);
      }
   }

   static List<SoundBindUI.Target> scanTargets(ModState var0) {
      ArrayList<SoundBindUI.Target> var1 = new ArrayList<>();
      Path var2 = ModManager.projectRoot(var0).resolve("content");
      if (!Files.isDirectory(var2)) {
         return var1;
      } else {
         try (Stream<Path> var3 = Files.walk(var2)) {
            Iterator<Path> var3i = var3.filter(var0x -> Files.isRegularFile(var0x)).iterator();
            while (var3i.hasNext()) {
               Path var5 = var3i.next();
               String var6 = var5.getFileName().toString().toLowerCase();
               if (var6.endsWith(".json") || var6.endsWith(".hjson")) {
                  String var7 = var5.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                  String var8 = IOUtil.readUtf8(var5);
                  String var9 = "";

                  try {
                     if (var8 != null) {
                        JsonValue var10 = new JsonReader().parse(Jval.read(var8).toString(Jformat.plain));
                        if (var10 != null && var10.isObject()) {
                           var9 = var10.getString("type", "");
                        }
                     }
                  } catch (Throwable var12) {
                  }

                  // 11/29 显名：目标列表用显名（内名 var7 仍是写进音效绑定的目标值）
                  var1.add(new SoundBindUI.Target(var5, var7, var9, ContentNames.display(var0, var5) + "  (" + var9 + ")"));
               }
            }
         } catch (Exception var14) {
         }

         return var1;
      }
   }

   private static void pickSound(ModState var0, Cons<String> var1) {
      ArrayList<String> var2 = new ArrayList<>();
      Path var3 = ModManager.projectRoot(var0).resolve("sounds");
      if (Files.isDirectory(var3)) {
         try (Stream<Path> var4 = Files.list(var3)) {
            var4.filter(var0x -> Files.isRegularFile(var0x)).map(var0x -> var0x.getFileName().toString()).filter(var0x -> {
               String var1x = var0x.toLowerCase();
               return var1x.endsWith(".ogg") || var1x.endsWith(".mp3");
            }).sorted().forEach(var1x -> var2.add(var1x.replaceFirst("\\.[^.]+$", "")));
         } catch (Exception var9) {
         }
      }

      if (var2.isEmpty()) {
         Vars.ui.showInfo("工程 sounds/ 里还没有音频。\n请先点「导入音频到 sounds/」导入 .ogg 或 .mp3（游戏不加载 wav）。");
      } else {
         showPick("选择音频（工程 sounds/）", var2, var1);
      }
   }

   private static void listBuiltin() {
      ArrayList var0 = new ArrayList();

      try {
         for (Field var4 : Class.forName("mindustry.gen.Sounds").getFields()) {
            if (Modifier.isStatic(var4.getModifiers()) && Sound.class.isAssignableFrom(var4.getType())) {
               var0.add(var4.getName());
            }
         }
      } catch (Throwable var5) {
      }

      Collections.sort(var0);
      if (var0.isEmpty()) {
         Vars.ui.showInfo("无法读取内置音效列表。");
      } else {
         showPick("内置音效（点选后填到音频名）", var0, var0x -> Vars.ui.showInfo("已选择内置音效: " + var0x + "\n（内置音效不需要工程里有文件，直接填名字即可）"));
      }
   }

   private static void pickTarget(List<SoundBindUI.Target> var0, Cons<String> var1) {
      if (var0.isEmpty()) {
         Vars.ui.showInfo("工程 content/ 下还没有内容文件。");
      } else {
         BaseDialog var2 = new BaseDialog("选择目标内容");
         Table var3 = var2.cont;
         var3.defaults().pad(3.0F);
         TextField var4 = new TextField("");
         var4.setMessageText("搜索...");
         var3.add(var4).width(400.0F).padBottom(4.0F).row();
         Table var5 = new Table();
         ScrollPane var6 = new ScrollPane(var5);
         var6.setScrollingDisabled(false, false);
         var3.add(var6).width(UIUtil.fitW(600.0F)).height(UIUtil.fitH(340.0F)).row();
         Runnable var7 = () -> {
            var5.clear();
            String var5x = var4.getText().trim().toLowerCase();

            for (SoundBindUI.Target var7x : var0) {
               if (var5x.isEmpty() || var7x.label.toLowerCase().contains(var5x)) {
                  Table var8 = var5.table().get();
                  var8.add(var7x.label).left().width(380.0F).padRight(8.0F);
                  B.button(var8, "选择", "Select", () -> {
                     var1.get(var7x.name);
                     var2.hide();
                  }, 90.0F, 42.0F);
                  var5.row();
               }
            }
         };
         var4.changed(var7);
         var7.run();
         B.button(var2.cont, "关闭", "Close", var2::hide, 100.0F, 44.0F).padTop(6.0F);
         var2.show();
      }
   }

   private static void pickField(String var0, List<SoundBindUI.Target> var1, Cons<String> var2) {
      String var3 = null;

      for (SoundBindUI.Target var5 : var1) {
         if (var5.name.equals(var0)) {
            var3 = var5.type;
            break;
         }
      }

      if (var3 == null) {
         var3 = "Wall";
      }

      String[] var13 = fieldsFor(var3);
      BaseDialog var14 = new BaseDialog("选择音效字段（" + var3 + "）");
      Table var6 = var14.cont;
      var6.defaults().pad(3.0F);
      var6.add("这些字段都经过对照游戏类字段表核对，填了就会生效。").left().color(Color.lightGray).row();
      Table var7 = new Table();

      for (String var11 : var13) {
         Table var12 = var7.table().get();
         var12.add(var11).left().width(200.0F).padRight(8.0F);
         var12.add(fieldHint(var11)).left().width(280.0F).color(Color.lightGray).padRight(8.0F);
         B.button(var12, "选择", "Select", () -> {
            var2.get(var11);
            var14.hide();
         }, 90.0F, 42.0F);
         var7.row();
      }

      ScrollPane var15 = new ScrollPane(var7);
      var15.setScrollingDisabled(false, false);
      var6.add(var15).width(UIUtil.fitW(620.0F)).height(UIUtil.fitH(300.0F)).row();
      B.button(var14.cont, "关闭", "Close", var14::hide, 100.0F, 44.0F).padTop(6.0F);
      var14.show();
   }

   private static String fieldHint(String var0) {
      switch (var0) {
         case "shootSound":
            return "开火音（炮塔/武器）";
         case "chargeSound":
            return "蓄力音（激光类）";
         case "activeSound":
            return "持续音（持续光束）";
         case "hitSound":
            return "命中音（弹药）";
         case "despawnSound":
            return "消失音（弹药）";
         case "healSound":
            return "治疗音（治疗弹）";
         case "deathSound":
            return "死亡音（单位）";
         case "wreckSound":
            return "残骸被摧毁音（单位）";
         case "loopSound":
            return "循环环境音（单位）";
         case "stepSound":
            return "脚步音（单位）";
         case "mineSound":
            return "采矿音（单位）";
         case "moveSound":
            return "移动音（单位）";
         case "tankMoveSound":
            return "履带移动音（坦克）";
         case "placeSound":
            return "放置音（方块）";
         case "breakSound":
            return "拆除音（方块）";
         case "destroySound":
            return "摧毁音（方块）";
         case "ambientSound":
            return "环境音（方块）";
         case "configureSound":
            return "配置音（方块）";
         default:
            return "";
      }
   }

   static void showPick(String var0, List<String> var1, Cons<String> var2) {
      BaseDialog var3 = new BaseDialog(var0);
      Table var4 = var3.cont;
      var4.defaults().pad(3.0F);
      TextField var5 = new TextField("");
      var5.setMessageText("搜索...");
      var4.add(var5).width(400.0F).padBottom(4.0F).row();
      Table var6 = new Table();
      ScrollPane var7 = new ScrollPane(var6);
      var7.setScrollingDisabled(false, false);
      var4.add(var7).width(UIUtil.fitW(560.0F)).height(UIUtil.fitH(340.0F)).row();
      Runnable var8 = () -> {
         var6.clear();
         String var5x = var5.getText().trim().toLowerCase();
         int var6x = 0;

         for (String var8x : var1) {
            if (var5x.isEmpty() || var8x.toLowerCase().contains(var5x)) {
               if (var6x++ > 500) {
                  break;
               }

               Table var9 = var6.table().get();
               var9.add(var8x).left().width(330.0F).padRight(8.0F);
               B.button(var9, "选择", "Select", () -> {
                  var2.get(var8x);
                  var3.hide();
               }, 90.0F, 42.0F);
               var6.row();
            }
         }

         if (var6x == 0) {
            var6.add("（无匹配）").left().color(Color.lightGray);
         }
      };
      var5.changed(var8);
      var8.run();
      B.button(var3.cont, "关闭", "Close", var3::hide, 100.0F, 44.0F).padTop(6.0F);
      var3.show();
   }

   private static void listSounds(ModState var0) {
      StringBuilder var1 = new StringBuilder();
      Path var2 = ModManager.projectRoot(var0).resolve("sounds");
      if (Files.isDirectory(var2)) {
         try (Stream<Path> var3 = Files.list(var2)) {
            var3.filter(var0x -> Files.isRegularFile(var0x)).sorted().forEach(var1x -> var1.append(var1x.getFileName()).append("\n"));
         } catch (Exception var8) {
         }
      }

      if (var1.length() == 0) {
         var1.append("（sounds/ 暂无音频）\n\n请点「导入音频到 sounds/」导入。\n注意：游戏只加载 .ogg / .mp3，wav 不会被识别。");
      }

      BaseDialog var9 = new BaseDialog("sounds/ 现有音频（音频名 = 文件名去掉扩展名）");
      Table var4 = new Table();
      ScrollPane var5 = new ScrollPane(var4);
      var5.setScrollingDisabled(false, false);
      var9.cont.add(var5).width(UIUtil.fitW(440.0F)).height(UIUtil.fitH(320.0F));
      var4.add(var1.toString()).left().wrap().width(400.0F);
      var9.cont.row();
      B.button(var9.cont, "关闭", "Close", () -> var9.hide(), 100.0F, 44.0F).padTop(8.0F);
      var9.show();
   }

   private static void fillAllDialog(ModState var0) {
      List<SoundBindUI.Target> var1 = scanTargets(var0);
      if (var1.isEmpty()) {
         Vars.ui.showInfo("工程 content/ 下还没有内容文件。");
      } else {
         String[] var2 = new String[]{""};
         String[] var3 = new String[]{""};
         String[] var4 = new String[]{"shootSound"};
         BaseDialog var5 = new BaseDialog("批量填音效");
         Table var6 = var5.cont;
         var6.defaults().pad(4.0F);
         var6.add("把这个音效填进「指定类型」所有内容的该字段（已有值的不覆盖）。").left().color(Color.lightGray).row();
         var6.add("音效:").left().padRight(6.0F);
         TextField var7 = new TextField("");
         var7.setMessageText("sounds/ 文件名 或 内置音效名");
         var7.changed(() -> var2[0] = var7.getText().trim());
         var6.add(var7).width(200.0F).padRight(6.0F);
         B.button(var6, "音频", "Snd", () -> pickSound(var0, var2xx -> {
               var2[0] = var2xx;
               var7.setText(var2xx);
            }), 80.0F, 42.0F).padRight(6.0F);
         // 11/18：右侧补「预览」——按上方音效输入框当前文本直接试听
         B.button(var6, "预览", "Play", () -> SoundLibUI.previewByName(var0, var7.getText()), 66.0F, 42.0F).row();
         var6.add("类型:").left().padRight(6.0F);
         TextField var8 = new TextField("");
         var8.setMessageText("如 ItemTurret / flying / Wall");
         var8.changed(() -> var3[0] = var8.getText().trim());
         var6.add(var8).width(200.0F).padRight(6.0F);
         B.button(var6, "选类型", "Pick", () -> {
            ArrayList<String> var3x = new ArrayList<>();

            for (SoundBindUI.Target var5x : var1) {
               if (var5x.type != null && !var5x.type.isEmpty() && !var3x.contains(var5x.type)) {
                  var3x.add(var5x.type);
               }
            }

            Collections.sort(var3x);
            if (var3x.isEmpty()) {
               Vars.ui.showInfo("还没解析到任何 type。");
            } else {
               showPick("选择内容类型", var3x, var2xx -> {
                  var3[0] = var2xx;
                  var8.setText(var2xx);
               });
            }
         }, 90.0F, 42.0F).row();
         var6.add("字段:").left().padRight(6.0F);
         TextField var9 = new TextField("shootSound");
         var9.changed(() -> var4[0] = var9.getText().trim());
         var6.add(var9).width(200.0F).padRight(6.0F);
         B.button(var6, "选字段", "Field", () -> pickField("", var1, var2xx -> {
               var4[0] = var2xx;
               var9.setText(var2xx);
            }), 90.0F, 42.0F).row();
         B.button(var6, "执行", "Apply", () -> {
            int var6x = applyToAll(var0, var1, var2[0], var3[0], var4[0]);
            var5.hide();
            Vars.ui.showInfo(var6x > 0 ? "已给 " + var6x + " 个内容填上 " + var4[0] + " = " + var2[0] : "没有匹配的内容（检查类型名/音效名）");
         }, 120.0F, 46.0F).padTop(8.0F);
         var5.addCloseButton();
         var5.show();
      }
   }

   static int applyToAll(ModState var0, List<SoundBindUI.Target> var1, String var2, String var3, String var4) {
      if (var2 != null && !var2.isEmpty() && var3 != null && !var3.isEmpty() && var4 != null && !var4.isEmpty()) {
         int var5 = 0;

         for (SoundBindUI.Target var7 : var1) {
            if (var3.equals(var7.type)) {
               try {
                  String var8 = IOUtil.readUtf8(var7.file);
                  if (var8 != null) {
                     JsonValue var9 = new JsonReader().parse(Jval.read(var8).toString(Jformat.plain));
                     if (var9 != null && var9.isObject() && (!var9.has(var4) || var9.getString(var4, "").length() <= 0)) {
                        var9.remove(var4);
                        var9.addChild(var4, new JsonValue(var2));
                        IOUtil.writeUtf8(var7.file, var9.toJson(OutputType.json));
                        var5++;
                     }
                  }
               } catch (Exception var10) {
               }
            }
         }

         return var5;
      } else {
         return 0;
      }
   }

   private static void save(List<SoundBindUI.Row> var0, ModState var1) {
      try {
         List<SoundBindUI.Target> var2 = scanTargets(var1);
         LinkedHashMap var3 = new LinkedHashMap();

         for (SoundBindUI.Target var5 : var2) {
            var3.put(var5.name, var5);
         }

         int var19 = 0;
         int var20 = 0;
         StringBuilder var6 = new StringBuilder();

         for (SoundBindUI.Row var8 : var0) {
            if (!var8.sound.isEmpty() && !var8.field.isEmpty()) {
               ArrayList<SoundBindUI.Target> var9 = new ArrayList<>();
               if (!var8.target.isEmpty() && !var8.target.equals("全部") && !var8.target.equals("*")) {
                  SoundBindUI.Target var10 = (SoundBindUI.Target)var3.get(var8.target);
                  if (var10 != null) {
                     var9.add(var10);
                  }
               } else {
                  var9.addAll(var2);
               }

               if (var9.isEmpty()) {
                  var20++;
                  if (var6.length() < 120) {
                     var6.append(var8.target.isEmpty() ? "(空)" : var8.target).append(" ");
                  }
               } else {
                  for (SoundBindUI.Target var11 : var9) {
                     try {
                        String var12 = IOUtil.readUtf8(var11.file);
                        if (var12 != null) {
                           JsonValue var13 = new JsonReader().parse(Jval.read(var12).toString(Jformat.plain));
                           if (var13 != null && var13.isObject()) {
                              boolean var14 = var11.type != null
                                 && (
                                    var11.type.toLowerCase().contains("turret")
                                       || var11.type.equalsIgnoreCase("flying")
                                       || var11.type.equalsIgnoreCase("mech")
                                       || var11.type.equalsIgnoreCase("legs")
                                       || var11.type.equalsIgnoreCase("naval")
                                       || var11.type.equalsIgnoreCase("tank")
                                       || var11.type.equalsIgnoreCase("crawl")
                                 );
                              JsonValue var15 = var13.get("weapons");
                              if (var14 && var15 != null && var15.isArray()) {
                                 for (JsonValue var16 = var15.child; var16 != null; var16 = var16.next) {
                                    var16.remove(var8.field);
                                    var16.addChild(var8.field, new JsonValue(var8.sound));
                                 }
                              }

                              var13.remove(var8.field);
                              var13.addChild(var8.field, new JsonValue(var8.sound));
                              IOUtil.writeUtf8(var11.file, var13.toJson(OutputType.json));
                              var19++;
                           }
                        }
                     } catch (Exception var17) {
                     }
                  }
               }
            }
         }

         String var21 = "已写入 " + var19 + " 个文件";
         if (var20 > 0) {
            var21 = var21 + "；跳过（未找到目标内容）" + var20 + " 个：" + var6;
         }

         if (var19 == 0 && var20 == 0) {
            var21 = "没有填写任何有效的行（音频名 / 字段至少要填）";
         }

         var21 = var21 + "\n\n提示：单位/炮塔的射击音效已自动写进每个 weapons 条目里；保存后可用「工程自检」确认音效名有效。";
         Vars.ui.showInfo(var21);
      } catch (Exception var18) {
         Vars.ui.showInfo("保存失败: " + var18);
      }
   }

   static class Row {
      String sound = "";
      String target = "";
      String field = "";
   }

   static class Target {
      final Path file;
      final String name;
      final String type;
      final String label;

      Target(Path var1, String var2, String var3, String var4) {
         this.file = var1;
         this.name = var2;
         this.type = var3;
         this.label = var4;
      }
   }
}
