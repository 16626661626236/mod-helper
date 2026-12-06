package newtest;

import arc.graphics.Color;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class MusicBindUI {
   public static void show(ModState var0, boolean var1) {
      String var2 = var1 ? "planets" : "maps";
      BaseDialog var3 = new BaseDialog(var1 ? "指定行星播放背景音乐（写 planets/<行星名>.json 的 music 列表）" : "指定地图播放背景音乐（仅支持 json 格式地图 maps/<地图名>.json 的 music 列表）");
      Table var4 = var3.cont;
      var4.defaults().pad(3.0F);
      ArrayList var5 = new ArrayList();
      var5.add(new MusicBindUI.Row());
      var4.add(
            "音乐名 = music/ 目录文件名（不含扩展名），先点\"查看 music/\"确认。同一区域可写多个新音乐（每行一个）：写入 music 列表后，该区域将按原版背景音乐逻辑播放列表中的新音乐（播放完切换，随机/循环），原版音乐不再播放。目标名 = 地图/行星【文件名】（不含扩展名）；也可填 json 地图的【显示名称】，保存时自动匹配文件名。先点\"查看地图文件\"确认可用名称。"
         )
         .left()
         .wrap()
         .width(780.0F)
         .color(Color.lightGray);
      var4.row();
      Table var6 = new Table();
      ScrollPane var7 = new ScrollPane(var6);
      var7.setScrollingDisabled(false, false);
      var4.add(var7).width(UIUtil.fitW(760.0F)).height(UIUtil.fitH(300.0F));
      var4.row();
      Table var8 = var4.table().get();
      B.button(var8, "+ 添加一行", "Add Row", () -> {
         var5.add(new MusicBindUI.Row());
         rebuild(var6, var5);
      }, 150.0F, 46.0F).padRight(10.0F);
      B.button(var8, "- 删除末行", "Remove Row", () -> {
         if (var5.size() > 1) {
            var5.remove(var5.size() - 1);
         }

         rebuild(var6, var5);
      }, 150.0F, 46.0F).padRight(10.0F);
      B.button(var8, "查看 music/", "List Music", () -> listMusic(var0), 160.0F, 46.0F).padRight(10.0F);
      B.button(var8, "查看地图文件", "List Maps", () -> listMaps(var0), 170.0F, 46.0F).padRight(10.0F);
      B.button(var8, "保存", "Save", () -> save(var5, var1, var0), 120.0F, 46.0F);
      var4.row();
      rebuild(var6, var5);
      B.button(var4, "关闭", "Close", () -> var3.hide(), 100.0F, 44.0F).padTop(8.0F);
      var3.show();
   }

   private static void rebuild(Table var0, List<MusicBindUI.Row> var1) {
      var0.clear();

      for (int var2 = 0; var2 < var1.size(); var2++) {
         int var3 = var2;
         MusicBindUI.Row var4 = (MusicBindUI.Row)var1.get(var3);
         Table var5 = var0.table().get();
         var5.add("音乐名:").left().padRight(4.0F);
         TextField var6 = new TextField(var4.music);
         var6.setMessageText("music/ 文件名(无扩展名)");
         var6.changed(() -> var4.music = var6.getText().trim());
         var5.add(var6).width(170.0F).padRight(10.0F);
         var5.add("目标名(文件名):").left().padRight(4.0F);
         TextField var7 = new TextField(var4.target);
         var7.setMessageText("文件名(不含扩展名)");
         var7.changed(() -> var4.target = var7.getText().trim());
         var5.add(var7).width(160.0F).padRight(10.0F);
         B.button(var5, "删除此行", "Del", () -> {
            var1.remove(var3);
            rebuild(var0, var1);
         }, 100.0F, 44.0F);
         var0.row();
      }

      if (var1.isEmpty()) {
         var0.add("（无绑定行）").left().color(Color.lightGray);
      }
   }

   private static void listMusic(ModState var0) {
      try {
         Path var1 = ModManager.projectRoot(var0).resolve("music");
         StringBuilder var2 = new StringBuilder();
         if (Files.isDirectory(var1)) {
            try (Stream<Path> var3 = Files.list(var1)) {
               var3.sorted().forEach(var1x -> var2.append(var1x.getFileName()).append("\n"));
            }
         }

         if (var2.length() == 0) {
            var2.append("（music/ 暂无音乐，先点\"导入背景音乐\"导入 .ogg）");
         }

         BaseDialog var9 = new BaseDialog("music/ 现有音乐（音乐名=文件名去掉扩展名）");
         Table var4 = new Table();
         ScrollPane var5 = new ScrollPane(var4);
         var5.setScrollingDisabled(false, false);
         var9.cont.add(var5).width(UIUtil.fitW(400.0F)).height(UIUtil.fitH(300.0F));
         var4.add(var2.toString()).left().wrap().width(360.0F);
         var9.cont.row();
         B.button(var9.cont, "关闭", "Close", () -> var9.hide(), 100.0F, 44.0F).padTop(8.0F);
         var9.show();
      } catch (Exception var8) {
         Vars.ui.showInfo("读取失败: " + var8);
      }
   }

   private static void listMaps(ModState var0) {
      try {
         Path var1 = ModManager.projectRoot(var0).resolve("maps");
         StringBuilder var2 = new StringBuilder();
         if (Files.isDirectory(var1)) {
            try (Stream<Path> var3 = Files.list(var1)) {
               for (Path var6 : var3.sorted().collect(Collectors.toList())) {
                  String var7 = var6.getFileName().toString();
                  if (var7.endsWith(".json")) {
                     try {
                        JsonValue var8 = new JsonReader().parse(Files.readString(var6, StandardCharsets.UTF_8));
                        String var9 = var8.isObject() ? var8.getString("name", "") : "";
                        var2.append(var7).append(var9.isEmpty() ? "" : "  （显示名: " + var9 + "）").append("\n");
                     } catch (Exception var11) {
                        var2.append(var7).append("  （json 读取失败）\n");
                     }
                  } else {
                     var2.append(var7).append("\n");
                  }
               }
            }
         }

         if (var2.length() == 0) {
            var2.append("（工程 maps/ 暂无文件）\n");
         }

         var2.append("\n提示：json 地图可填文件名或显示名（自动匹配）；.msav 二进制地图只能用文件名，且本工具无法写入其音乐。\n").append("游戏存储的地图在系统文档目录 Mindustry/maps/，可先复制到工程 maps/ 再绑定。");
         BaseDialog var14 = new BaseDialog("工程 maps/ 地图文件（目标名参考）");
         Table var15 = new Table();
         ScrollPane var16 = new ScrollPane(var15);
         var16.setScrollingDisabled(false, false);
         var14.cont.add(var16).width(UIUtil.fitW(460.0F)).height(UIUtil.fitH(360.0F));
         var15.add(var2.toString()).left().wrap().width(430.0F);
         var14.cont.row();
         B.button(var14.cont, "关闭", "Close", () -> var14.hide(), 100.0F, 44.0F).padTop(8.0F);
         var14.show();
      } catch (Exception var13) {
         Vars.ui.showInfo("读取失败: " + var13);
      }
   }

   private static List<Path> resolveTargets(Path var0, String var1) {
      ArrayList<Path> var2 = new ArrayList<>();
      Path var3 = var0.resolve(var1 + ".json");
      if (var3.toFile().isFile()) {
         var2.add(var3);
         return var2;
      } else {
         try (Stream<Path> var4 = Files.list(var0)) {
            Iterator var5 = var4.iterator();

            while (var5.hasNext()) {
               Path var6 = (Path)var5.next();
               if (var6.getFileName().toString().endsWith(".json")) {
                  try {
                     JsonValue var7 = new JsonReader().parse(Files.readString(var6, StandardCharsets.UTF_8));
                     if (var7.isObject() && var1.equals(var7.getString("name", ""))) {
                        var2.add(var6);
                     }
                  } catch (Exception var9) {
                  }
               }
            }
         } catch (Exception var11) {
         }

         return var2;
      }
   }

   private static void save(List<MusicBindUI.Row> var0, boolean var1, ModState var2) {
      try {
         String var3 = var1 ? "planets" : "maps";
         Path var4 = ModManager.projectRoot(var2).resolve(var3);
         LinkedHashMap<String, List<String>> var5 = new LinkedHashMap<>();

         for (MusicBindUI.Row var7 : var0) {
            if (!var7.music.isEmpty() && !var7.target.isEmpty()) {
               var5.computeIfAbsent(var7.target, var0x -> new ArrayList<>()).add(var7.music);
            }
         }

         int var21 = 0;
         int var22 = 0;
         int var8 = 0;
         StringBuilder var9 = new StringBuilder();

         for (Entry<String, List<String>> var11 : var5.entrySet()) {
            List<Path> var12 = resolveTargets(var4, (String)var11.getKey());
            if (var12.isEmpty()) {
               var22++;
               if (var9.length() < 120) {
                  var9.append((String)var11.getKey()).append(" ");
               }
            } else {
               if (var12.size() > 1) {
                  var8 += var12.size() - 1;
               }

               for (Path var14 : var12) {
                  String var15 = Files.readString(var14, StandardCharsets.UTF_8);
                  JsonValue var16 = new JsonReader().parse(var15);
                  if (var16.isObject()) {
                     JsonValue var17 = new JsonValue(ValueType.array);

                     for (String var19 : var11.getValue()) {
                        var17.addChild(new JsonValue(var19));
                     }

                     var16.remove("music");
                     var16.addChild("music", var17);
                  }

                  String var24 = var16.toJson(OutputType.json);
                  Files.write(var14, var24.getBytes(StandardCharsets.UTF_8));
                  var21++;
               }
            }
         }

         String var23 = "已绑定 " + var21 + " 处（music 列表，原版音乐不再播放）";
         if (var8 > 0) {
            var23 = var23 + "；其中同名目标 " + var8 + " 个地图已同时应用同一音乐列表";
         }

         if (var22 > 0) {
            var23 = var23 + "；跳过（未找到对应 json 地图/行星）" + var22 + " 个：" + var9;
         }

         if (var21 == 0 && var22 == 0) {
            var23 = "没有填写任何行（音乐名/目标名）";
         }

         Vars.ui.showInfo(var23);
      } catch (Exception var20) {
         Vars.ui.showInfo("保存失败: " + var20);
      }
   }

   static class Row {
      String music = "";
      String target = "";
   }
}
