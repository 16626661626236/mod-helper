package newtest;

import arc.func.Cons;
import arc.graphics.Color;
import arc.scene.ui.CheckBox;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextArea;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class BlockEditorUI {
   private static ModState mod;
   private static Path jsFile;
   private static String scriptName;
   private static BlockEditorUI.Entry eventEntry;
   private static final List<BlockEditorUI.Entry> conds = new ArrayList<>();
   private static final List<BlockEditorUI.Entry> acts = new ArrayList<>();
   private static Table eventRow;
   private static Table condTable;
   private static Table actTable;
   private static TextArea preview;
   private static boolean previewShown = false;
   private static BaseDialog dialog;
   private static boolean exemptEnabled = false;

   public static void show(Path var0, ModState var1) {
      mod = var1;
      jsFile = var0;
      scriptName = var0.getFileName().toString().replaceFirst("\\.[^.]+$", "");
      eventEntry = null;
      conds.clear();
      acts.clear();
      exemptEnabled = false;
      load();
      dialog = new BaseDialog("简易编辑 - " + scriptName);
      Table var2 = dialog.cont;
      var2.defaults().pad(3.0F);
      var2.add("事件 Event:").left().width(100.0F);
      eventRow = var2.table().get();
      B.button(var2, "添加/更换事件", "Set Event", () -> pickBlock(BlockLibrary.events(), var0x -> {
            eventEntry = var0x;
            rebuild();
         }, -1), 150.0F, 48.0F).padRight(10.0F);
      B.button(var2, "移除", "Remove", () -> {
         eventEntry = null;
         rebuild();
      }, 90.0F, 48.0F);
      var2.row();
      Table var3 = var2.table().get();
      CheckBox var4 = new CheckBox("豁免无意义检查(照常生成) Exempt check");
      var4.setChecked(exemptEnabled);
      var4.changed(() -> exemptEnabled = var4.isChecked());
      var3.add(var4).left();
      var3.add("（关：无意义的条件/动作/监听对象自动忽略并提示；开：全部照常生成）").left().color(Color.lightGray).padLeft(8.0F);
      var2.row();
      var2.add("条件 Conditions:").left();
      B.button(var2, "添加条件", "Add Cond.", () -> pickBlock(BlockLibrary.conditions(), var0x -> {
            conds.add(var0x);
            rebuild();
         }, eventEntry == null ? -1 : BlockLibrary.ctxOfEvent(eventEntry.block.id)), 120.0F, 48.0F);
      var2.row();
      condTable = new Table();
      ScrollPane var5 = new ScrollPane(condTable);
      var5.setScrollingDisabled(false, false);
      var2.add(var5).width(UIUtil.fitW(680.0F)).height(UIUtil.fitH(150.0F)).padBottom(4.0F);
      var2.row();
      var2.add("动作 Actions:").left();
      B.button(var2, "添加动作", "Add Action", () -> pickBlock(BlockLibrary.actions(), var0x -> {
            acts.add(var0x);
            rebuild();
         }, eventEntry == null ? -1 : BlockLibrary.ctxOfEvent(eventEntry.block.id)), 120.0F, 48.0F);
      var2.row();
      actTable = new Table();
      ScrollPane var6 = new ScrollPane(actTable);
      var6.setScrollingDisabled(false, false);
      var2.add(var6).width(UIUtil.fitW(680.0F)).height(UIUtil.fitH(200.0F)).padBottom(4.0F);
      var2.row();
      Table var7 = var2.table().get();
      B.button(var7, "保存并生成代码", "Save & Gen", () -> save(), 180.0F, 48.0F).padRight(10.0F);
      B.button(var7, "代码预览", "Preview", () -> togglePreview(), 105.0F, 48.0F).padRight(10.0F);
      B.button(var7, "← 返回", "Back", () -> confirmExit(), 95.0F, 48.0F);
      var2.row();
      preview = new TextArea("");
      preview.setDisabled(true);
      dialog.show();
      rebuild();
   }

   private static void togglePreview() {
      if (previewShown) {
         preview.remove();
         previewShown = false;
      } else {
         dialog.cont.row();
         dialog.cont.add(preview).width(UIUtil.fitW(680.0F)).height(UIUtil.fitH(220.0F)).padBottom(4.0F);
         dialog.cont.row();
         previewShown = true;
      }

      dialog.pack();
      updatePreview();
   }

   private static void rebuild() {
      eventRow.clear();
      if (eventEntry != null) {
         eventRow.add("[" + eventEntry.block.name + "]").left().padRight(10.0F);
         addParams(eventRow, eventEntry);
      } else {
         eventRow.add("（未设置）").left().padRight(10.0F);
      }

      fillEntries(condTable, conds);
      fillEntries(actTable, acts);
      updatePreview();
      dialog.pack();
   }

   private static void addParams(Table var0, BlockEditorUI.Entry var1) {
      var1.tfs = new TextField[var1.block.paramCount()];

      for (int var2 = 0; var2 < var1.block.paramCount(); var2++) {
         String var4 = var2 < var1.params.length ? var1.params[var2] : "";
         TextField var5 = new TextField(var4);
         var5.setMessageText(var1.block.paramNames[var2]);
         var1.tfs[var2] = var5;
         var0.add(var5).width(var1.block.isNumeric(var2) ? 80.0F : (float)(var1.block.isName(var2) ? 170 : 220)).padRight(6.0F);
         if (var1.block.isName(var2)) {
            int var6 = var2;
            B.button(var0, "词典", "Dict", () -> DictionaryUI.show(var2x -> {
                  if (var1.tfs != null && var1.tfs[var6] != null) {
                     var1.tfs[var6].setText(var2x);
                  }
               }), 80.0F, 44.0F).padRight(8.0F);
         }
      }
   }

   private static void syncAll() {
      if (eventEntry != null) {
         syncParams(eventEntry);
      }

      for (BlockEditorUI.Entry var1 : conds) {
         syncParams(var1);
      }

      for (BlockEditorUI.Entry var3 : acts) {
         syncParams(var3);
      }
   }

   private static void syncParams(BlockEditorUI.Entry var0) {
      if (var0.tfs != null) {
         for (int var1 = 0; var1 < var0.tfs.length && var1 < var0.params.length; var1++) {
            var0.params[var1] = var0.tfs[var1].getText();
         }
      }
   }

   private static void fillEntries(Table var0, List<BlockEditorUI.Entry> var1) {
      var0.clear();

      for (int var2 = 0; var2 < var1.size(); var2++) {
         BlockEditorUI.Entry var3 = (BlockEditorUI.Entry)var1.get(var2);
         int var4 = var2;
         Table var5 = var0.table().get();
         var5.add(var3.block.name).left().width(130.0F).padRight(8.0F);
         addParams(var5, var3);
         B.button(var5, "上移", "Up", () -> {
            if (var4 > 0) {
               BlockEditorUI.Entry var2x = (BlockEditorUI.Entry)var1.get(var4);
               var1.set(var4, (BlockEditorUI.Entry)var1.get(var4 - 1));
               var1.set(var4 - 1, var2x);
               rebuild();
            }
         }, 70.0F, 44.0F).padRight(8.0F);
         B.button(var5, "下移", "Down", () -> {
            if (var4 < var1.size() - 1) {
               BlockEditorUI.Entry var2x = (BlockEditorUI.Entry)var1.get(var4);
               var1.set(var4, (BlockEditorUI.Entry)var1.get(var4 + 1));
               var1.set(var4 + 1, var2x);
               rebuild();
            }
         }, 70.0F, 44.0F).padRight(8.0F);
         B.button(var5, "删除", "Delete", () -> {
            var1.remove(var4);
            rebuild();
         }, 70.0F, 44.0F);
         var0.row();
      }

      if (var1.isEmpty()) {
         var0.add("（空，点击上方按钮添加）").left().pad(4.0F);
      }
   }

   private static void pickBlock(List<BlockLibrary.Block> var0, Cons<BlockEditorUI.Entry> var1, int var2) {
      BaseDialog var3 = new BaseDialog("选择简易指令");
      TextField var4 = new TextField("");
      var4.setMessageText("搜索指令...");
      var3.cont.add(var4).width(300.0F).pad(4.0F);
      var3.cont.row();
      Table var5 = new Table();
      ScrollPane var6 = new ScrollPane(var5);
      var5.defaults().pad(3.0F);
      var3.cont.add(var6).width(UIUtil.fitW(340.0F)).height(UIUtil.fitH(360.0F));
      var3.addCloseButton();
      var3.show();
      Runnable var7 = () -> {
         var5.clear();
         String var6x = var4.getText().trim().toLowerCase();

         for (BlockLibrary.Block var8 : var0) {
            if ((var2 < 0 || BlockLibrary.ctxCompatible(var8.ctx, var2))
               && (var6x.isEmpty() || var8.name.toLowerCase().contains(var6x) || var8.id.toLowerCase().contains(var6x))) {
               var5.button(var8.name, () -> {
                  var1.get(new BlockEditorUI.Entry(var8));
                  var3.hide();
               }).size(300.0F, 42.0F).padBottom(2.0F);
               var5.row();
            }
         }

         if (var5.getChildren().size == 0) {
            var5.add("（无匹配指令）").left().pad(4.0F);
         }
      };
      var4.changed(() -> var7.run());
      var7.run();
   }

   private static void updatePreview() {
      if (preview != null && previewShown) {
         preview.setText(generateCurrent());
      }
   }

   private static String generateCurrent() {
      syncAll();
      if (eventEntry == null) {
         return "（未设置事件）";
      } else {
         ArrayList<String> var0 = new ArrayList<>();
         ArrayList<String> var1 = new ArrayList<>();
         ArrayList<String[]> var2 = new ArrayList<>();
         ArrayList<String[]> var3 = new ArrayList<>();

         for (BlockEditorUI.Entry var5 : conds) {
            var0.add(var5.block.id);
            var2.add(var5.params);
         }

         for (BlockEditorUI.Entry var7 : acts) {
            var1.add(var7.block.id);
            var3.add(var7.params);
         }

         return generate(
            scriptName,
            eventEntry.block.id,
            eventEntry.params,
            var0.toArray(new String[0]),
            var2.toArray(new String[0][]),
            var1.toArray(new String[0]),
            var3.toArray(new String[0][])
         );
      }
   }

   public static String generate(String var0, String var1, String[] var2, String[] var3, String[][] var4, String[] var5, String[][] var6) {
      StringBuilder var7 = new StringBuilder();
      var7.append("// 由积木编辑器生成（事件/条件/动作）\n");
      String var8 = var0.replaceAll("[^A-Za-z0-9]", "");
      int var9 = 1;
      var7.append("// ======== 监听事件 ========\n");
      switch (var1) {
         case "unit-create":
            var7.append("Events.on(UnitCreateEvent, e => {\n");
            break;
         case "unit-destroy":
            var7.append("Events.on(UnitDestroyEvent, e => {\n");
            break;
         case "unit-damage":
            var7.append("Events.on(UnitDamageEvent, e => {\n");
            break;
         case "unit-mine":
            var7.append("Events.on(UnitMineEvent, e => {\n");
            break;
         case "block-build-end":
            var7.append("Events.on(BlockBuildEndEvent, e => {\n");
            break;
         case "block-build-begin":
            var7.append("Events.on(BlockBuildBeginEvent, e => {\n");
            break;
         case "block-destroy":
            var7.append("Events.on(BlockDestroyEvent, e => {\n");
            break;
         case "client-load":
            var7.append("Events.on(ClientLoadEvent, () => {\n");
            break;
         case "timer":
            String var12 = "__c" + var8;
            String var13 = var2[0] != null && !var2[0].isEmpty() ? var2[0] : "60";
            var7.append("let ").append(var12).append(" = 0;\n");
            var7.append("Events.run(Trigger.update, () => {\n");
            indent(var7, 1).append(var12).append("++;\n");
            indent(var7, 1).append("if (").append(var12).append(" < ").append(var13).append(") return;\n");
            indent(var7, 1).append(var12).append(" = 0;\n");
            break;
         default:
            if (var1.equals("raw")) {
               var7.append(var2[0] == null ? "" : var2[0]).append("\n");
            } else {
               var7.append("Events.on(UnitCreateEvent, e => {\n");
            }
      }

      if (!var1.equals("raw")) {
         appendTargetFilter(var7, var2, BlockLibrary.ctxOfEvent(var1));
      }

      int var10 = BlockLibrary.ctxOfEvent(var1);
      int var15 = 0;
      var7.append("// ======== 条件 ========\n");

      for (int var16 = 0; var16 < var3.length; var16++) {
         BlockLibrary.Block var19 = BlockLibrary.find(BlockLibrary.conditions(), var3[var16]);
         if (var19 != null && (exemptEnabled || paramsSane(var19, var4[var16], var10))) {
            if (var19.id.equals("raw")) {
               indent(var7, var9).append(var4[var16] != null && var4[var16].length > 0 && var4[var16][0] != null ? var4[var16][0] : "").append("\n");
            } else {
               indent(var7, var9).append(BlockLibrary.fill(var19, var4[var16])).append("\n");
               var9++;
               var15++;
            }
         }
      }

      var7.append("// ======== 动作 ========\n");

      for (int var17 = 0; var17 < var5.length; var17++) {
         BlockLibrary.Block var20 = BlockLibrary.find(BlockLibrary.actions(), var5[var17]);
         if (var20 != null && (exemptEnabled || paramsSane(var20, var6[var17], var10))) {
            if (var20.id.equals("raw")) {
               indent(var7, var9).append(var6[var17] != null && var6[var17].length > 0 && var6[var17][0] != null ? var6[var17][0] : "").append("\n");
            } else {
               indent(var7, var9).append(BlockLibrary.fill(var20, var6[var17])).append("\n");
            }
         }
      }

      for (int var18 = 0; var18 < var15; var18++) {
         indent(var7, --var9).append("}\n");
      }

      indent(var7, --var9).append("});\n");
      return var7.toString();
   }

   private static StringBuilder indent(StringBuilder var0, int var1) {
      for (int var2 = 0; var2 < var1 * 4; var2++) {
         var0.append(' ');
      }

      return var0;
   }

   private static void appendTargetFilter(StringBuilder var0, String[] var1, int var2) {
      String var3 = var1 != null && var1.length > 0 ? var1[0] : "";
      if (var3 != null && !var3.trim().isEmpty()) {
         String var4 = var2 == 1 ? "e.unit.type.name" : (var2 == 2 ? "e.build.block.name" : null);
         if (var4 != null) {
            StringBuilder var5 = new StringBuilder();

            for (String var9 : var3.split(",")) {
               String var10 = var9.trim();
               if (!var10.isEmpty()) {
                  if (var5.length() > 0) {
                     var5.append(" || ");
                  }

                  var5.append(var4).append(" == \"").append(var10.replace("\"", "\\\"")).append("\"");
               }
            }

            if (var5.length() != 0) {
               indent(var0, 1).append("if (!(").append((CharSequence)var5).append(")) return;\n");
            }
         }
      }
   }

   public static List<String> checkMeaningless(String var0, String[] var1, String[] var2, String[][] var3, String[] var4, String[][] var5) {
      ArrayList var6 = new ArrayList();
      int var7 = BlockLibrary.ctxOfEvent(var0);
      if (var1 != null && var1.length > 0 && var1[0] != null) {
         for (String var11 : var1[0].split(",")) {
            String var12 = var11.trim();
            if (!var12.isEmpty()) {
               boolean var13 = var7 == 1 ? contentHas("unit", var12) : (var7 == 2 ? contentHas("block", var12) : true);
               if (!var13) {
                  var6.add("监听对象 \"" + var12 + "\" 不存在（将忽略该对象）");
               }
            }
         }
      }

      checkBlocks(var6, "条件", BlockLibrary.conditions(), var7, var2, var3);
      checkBlocks(var6, "动作", BlockLibrary.actions(), var7, var4, var5);
      return var6;
   }

   private static void checkBlocks(List<String> var0, String var1, List<BlockLibrary.Block> var2, int var3, String[] var4, String[][] var5) {
      for (int var6 = 0; var6 < var4.length; var6++) {
         BlockLibrary.Block var7 = BlockLibrary.find(var2, var4[var6]);
         if (var7 == null) {
            var0.add(var1 + " " + var4[var6] + " 不存在");
         } else {
            if (!BlockLibrary.ctxCompatible(var7.ctx, var3)) {
               var0.add(var1 + "[" + var7.name + "] 与当前事件不兼容（将忽略）");
            }

            if (var5 != null && var5.length > var6) {
               String[] var8 = var5[var6];

               for (int var9 = 0; var9 < var7.paramCount(); var9++) {
                  String var10 = BlockLibrary.nameKind(var7, var9);
                  if (var10 != null) {
                     String var11 = var8 != null && var9 < var8.length && var8[var9] != null ? var8[var9].trim() : var7.paramDefaults[var9].trim();
                     if (!var11.isEmpty() && !nameExists(var10, var11)) {
                        var0.add(var1 + "[" + var7.name + "] 参数 \"" + var11 + "\" 不存在（将忽略该" + var1 + "）");
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean paramsSane(BlockLibrary.Block var0, String[] var1, int var2) {
      if (exemptEnabled) {
         return true;
      } else if (!BlockLibrary.ctxCompatible(var0.ctx, var2)) {
         return false;
      } else {
         for (int var3 = 0; var3 < var0.paramCount(); var3++) {
            String var4 = BlockLibrary.nameKind(var0, var3);
            if (var4 != null) {
               String var5 = var1 != null && var3 < var1.length && var1[var3] != null
                  ? var1[var3].trim()
                  : (var3 < var0.paramDefaults.length ? var0.paramDefaults[var3].trim() : "");
               if (!var5.isEmpty() && !nameExists(var4, var5)) {
                  return false;
               }
            }
         }

         return true;
      }
   }

   private static boolean nameExists(String var0, String var1) {
      try {
         switch (var0) {
            case "unit":
               return Vars.content.units().contains(var1x -> var1x.name.equals(var1));
            case "block":
               return Vars.content.blocks().contains(var1x -> var1x.name.equals(var1));
            case "item":
               return Vars.content.items().contains(var1x -> var1x.name.equals(var1));
            case "liquid":
               return Vars.content.liquids().contains(var1x -> var1x.name.equals(var1));
            case "weather":
               return Vars.content.weathers().contains(var1x -> var1x.name.equals(var1));
            case "status":
               return staticFieldExists("StatusEffects", var1);
            case "bullet":
               return staticFieldExists("Bullets", var1);
            case "sound":
               return staticFieldExists("Sounds", var1);
            case "unittype":
               return staticFieldExists("UnitTypes", var1);
            default:
               return true;
         }
      } catch (Throwable var4) {
         return true;
      }
   }

   private static boolean staticFieldExists(String var0, String var1) {
      String[] var2 = new String[]{"mindustry.gen.", "mindustry.type.", "mindustry.entities.bullet.", "mindustry.entities.effect."};

      for (String var6 : var2) {
         try {
            Class.forName(var6 + var0).getField(var1);
            return true;
         } catch (Throwable var8) {
         }
      }

      return false;
   }

   private static boolean contentHas(String var0, String var1) {
      return nameExists(var0, var1);
   }

   public static String generateWithBlocks(String var0, String var1, String[] var2, String[] var3, String[][] var4, String[] var5, String[][] var6) {
      String var7 = generate(var0, var1, var2, var3, var4, var5, var6);
      return "//==积木==" + blocksJson(var1, var2, var3, var4, var5, var6) + "\n" + var7;
   }

   private static void confirmExit() {
      BaseDialog var0 = new BaseDialog("是否保存修改？");
      var0.cont.add("返回前是否保存本次修改？").pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "保存并返回", "Save & Back", () -> {
         save();
         var0.hide();
         dialog.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      B.button(var0.cont, "不保存返回", "Discard", () -> {
         var0.hide();
         dialog.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      var0.cont.row();
      B.button(var0.cont, "取消", "Cancel", () -> var0.hide(), 100.0F, 48.0F).pad(8.0F);
      var0.show();
   }

   private static void save() {
      if (eventEntry == null) {
         Vars.ui.showInfo("请先添加事件");
      } else {
         syncAll();
         if (validNumbers(eventEntry) && validList(conds) && validList(acts)) {
            if (!exemptEnabled) {
               List<String> var0 = generateMeaningless();
               if (!var0.isEmpty()) {
                  StringBuilder var1 = new StringBuilder("以下内容无意义，已自动忽略（可勾选\"豁免无意义检查\"照常生成）：\n");

                  for (String var3 : var0) {
                     var1.append("· ").append(var3).append("\n");
                  }

                  Vars.ui.showInfo(var1.toString());
               }
            }

            try {
               String var6 = generateCurrent();
               var6 = "//==积木==" + buildBlocksJson() + "\n" + var6;
               Files.write(jsFile, var6.getBytes(StandardCharsets.UTF_8));

               try {
                  Files.deleteIfExists(blocksPath());
               } catch (Exception var4) {
               }

               ScriptFolder.afterScriptSaved(jsFile);
               Vars.ui.showInfo("已生成 " + jsFile.getFileName());
            } catch (Exception var5) {
               Vars.ui.showInfo("失败: " + var5);
            }
         } else {
            Vars.ui.showInfo("存在非数字的参数（数字参数必须填数字）");
         }
      }
   }

   private static boolean validNumbers(BlockEditorUI.Entry var0) {
      for (int var1 = 0; var1 < var0.block.paramCount(); var1++) {
         if (var0.block.isNumeric(var1)) {
            String var2 = var0.params[var1] == null ? "" : var0.params[var1].trim();
            if (var2.isEmpty()) {
               var2 = var0.block.paramDefaults[var1];
            }

            try {
               Double.parseDouble(var2);
            } catch (Exception var4) {
               return false;
            }
         }
      }

      return true;
   }

   private static boolean validList(List<BlockEditorUI.Entry> var0) {
      for (BlockEditorUI.Entry var2 : var0) {
         if (!validNumbers(var2)) {
            return false;
         }
      }

      return true;
   }

   private static Path blocksPath() {
      return jsFile.getParent().resolve(scriptName + ".blocks.json");
   }

   private static String buildBlocksJson() {
      ArrayList<String> var0 = new ArrayList<>();
      ArrayList<String> var1 = new ArrayList<>();
      ArrayList<String[]> var2 = new ArrayList<>();
      ArrayList<String[]> var3 = new ArrayList<>();

      for (BlockEditorUI.Entry var5 : conds) {
         var0.add(var5.block.id);
         var2.add(var5.params);
      }

      for (BlockEditorUI.Entry var7 : acts) {
         var1.add(var7.block.id);
         var3.add(var7.params);
      }

      return blocksJson(
         eventEntry.block.id,
         eventEntry.params,
         var0.toArray(new String[0]),
         var2.toArray(new String[0][]),
         var1.toArray(new String[0]),
         var3.toArray(new String[0][])
      );
   }

   private static List<String> generateMeaningless() {
      ArrayList<String> var0 = new ArrayList<>();
      ArrayList<String> var1 = new ArrayList<>();
      ArrayList<String[]> var2 = new ArrayList<>();
      ArrayList<String[]> var3 = new ArrayList<>();

      for (BlockEditorUI.Entry var5 : conds) {
         var0.add(var5.block.id);
         var2.add(var5.params);
      }

      for (BlockEditorUI.Entry var7 : acts) {
         var1.add(var7.block.id);
         var3.add(var7.params);
      }

      return checkMeaningless(
         eventEntry.block.id,
         eventEntry.params,
         var0.toArray(new String[0]),
         var2.toArray(new String[0][]),
         var1.toArray(new String[0]),
         var3.toArray(new String[0][])
      );
   }

   public static String blocksJson(String var0, String[] var1, String[] var2, String[][] var3, String[] var4, String[][] var5) {
      StringBuilder var6 = new StringBuilder("{\"exempt\":").append(exemptEnabled).append(",\"event\":{\"id\":\"").append(esc(var0)).append("\",\"params\":[");
      joinParams(var6, var1);
      var6.append("]},\"conditions\":[");

      for (int var7 = 0; var7 < var2.length; var7++) {
         if (var7 > 0) {
            var6.append(",");
         }

         var6.append("{\"id\":\"").append(esc(var2[var7])).append("\",\"params\":[");
         joinParams(var6, var3[var7]);
         var6.append("]}");
      }

      var6.append("],\"actions\":[");

      for (int var8 = 0; var8 < var4.length; var8++) {
         if (var8 > 0) {
            var6.append(",");
         }

         var6.append("{\"id\":\"").append(esc(var4[var8])).append("\",\"params\":[");
         joinParams(var6, var5[var8]);
         var6.append("]}");
      }

      var6.append("]}");
      return var6.toString();
   }

   private static void joinParams(StringBuilder var0, String[] var1) {
      for (int var2 = 0; var2 < var1.length; var2++) {
         if (var2 > 0) {
            var0.append(",");
         }

         String var3 = var1[var2] != null && !var1[var2].isEmpty() ? var1[var2] : "";
         var0.append("\"").append(esc(var3)).append("\"");
      }
   }

   private static String esc(String var0) {
      return var0.replace("\\", "\\\\").replace("\"", "\\\"");
   }

   private static void load() {
      try {
         String var0 = Files.readString(jsFile, StandardCharsets.UTF_8);
         int var1 = var0.indexOf("//==积木==");
         if (var1 >= 0) {
            int var2 = var0.indexOf(10, var1);
            String var3 = var0.substring(var1 + 8, var2 < 0 ? var0.length() : var2).trim();
            if (parseRoot(new JsonReader().parse(var3))) {
               return;
            }
         }
      } catch (Exception var5) {
      }

      Path var6 = blocksPath();
      if (Files.isRegularFile(var6)) {
         try {
            if (parseRoot(new JsonReader().parse(Files.readString(var6, StandardCharsets.UTF_8)))) {
               return;
            }
         } catch (Exception var4) {
         }
      }

      reverseLoad();
   }

   private static void reverseLoad() {
      try {
         String var0 = Files.readString(jsFile, StandardCharsets.UTF_8);
         if (var0.trim().isEmpty()) {
            return;
         }

         for (String var4 : var0.split("\n", -1)) {
            String var5 = var4.trim();
            if (!var5.isEmpty() && !var5.startsWith("// ====")) {
               if (var5.contains("Events.on(")) {
                  BlockLibrary.Block var6 = BlockLibrary.find(BlockLibrary.events(), "raw");
                  if (var6 != null) {
                     BlockEditorUI.Entry var7 = new BlockEditorUI.Entry(var6);
                     var7.params[0] = var4;
                     if (eventEntry == null) {
                        eventEntry = var7;
                     }
                  }
               } else if (!var5.startsWith("if (") && !var5.startsWith("else")) {
                  BlockLibrary.Block var10 = BlockLibrary.find(BlockLibrary.actions(), "raw");
                  if (var10 != null) {
                     BlockEditorUI.Entry var12 = new BlockEditorUI.Entry(var10);
                     var12.params[0] = var4;
                     acts.add(var12);
                  }
               } else {
                  BlockLibrary.Block var9 = BlockLibrary.find(BlockLibrary.conditions(), "raw");
                  if (var9 != null) {
                     BlockEditorUI.Entry var11 = new BlockEditorUI.Entry(var9);
                     var11.params[0] = var4;
                     conds.add(var11);
                  }
               }
            }
         }
      } catch (Exception var8) {
      }
   }

   private static boolean parseRoot(JsonValue var0) {
      try {
         boolean var1 = false;
         exemptEnabled = var0.getBoolean("exempt", false);
         JsonValue var2 = var0.get("event");
         if (var2 != null) {
            BlockLibrary.Block var3 = BlockLibrary.find(BlockLibrary.events(), var2.getString("id", "unit-create"));
            if (var3 != null) {
               eventEntry = new BlockEditorUI.Entry(var3);
               readParams(eventEntry, var2.get("params"));
               var1 = true;
            }
         }

         readList(var0.get("conditions"), BlockLibrary.conditions(), conds);
         readList(var0.get("actions"), BlockLibrary.actions(), acts);
         return var1 || !conds.isEmpty() || !acts.isEmpty();
      } catch (Exception var4) {
         return false;
      }
   }

   private static void readList(JsonValue var0, List<BlockLibrary.Block> var1, List<BlockEditorUI.Entry> var2) {
      if (var0 != null) {
         for (JsonValue var3 = var0.child; var3 != null; var3 = var3.next) {
            BlockLibrary.Block var4 = BlockLibrary.find(var1, var3.getString("id", ""));
            if (var4 != null) {
               BlockEditorUI.Entry var5 = new BlockEditorUI.Entry(var4);
               readParams(var5, var3.get("params"));
               var2.add(var5);
            }
         }
      }
   }

   private static void readParams(BlockEditorUI.Entry var0, JsonValue var1) {
      if (var1 != null) {
         int var2 = 0;

         for (JsonValue var3 = var1.child; var3 != null && var2 < var0.params.length; var2++) {
            var0.params[var2] = var3.asString();
            var3 = var3.next;
         }
      }
   }

   static class Entry {
      BlockLibrary.Block block;
      String[] params;
      TextField[] tfs;

      Entry(BlockLibrary.Block var1) {
         this.block = var1;
         this.params = (String[])var1.paramDefaults.clone();
      }
   }
}
