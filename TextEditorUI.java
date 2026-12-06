package newtest;

import arc.scene.ui.TextArea;
import arc.scene.ui.layout.Table;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import mindustry.Vars;
import mindustry.ui.dialogs.BaseDialog;

public class TextEditorUI {
   public static void show(Path var0) {
      try {
         String var1 = Files.readString(var0, StandardCharsets.UTF_8);
         BaseDialog var2 = new BaseDialog("编辑 - " + var0.getFileName());
         Table var3 = var2.cont;
         TextArea var4 = new TextArea(var1);
         var3.add(var4).width(UIUtil.fitW(560.0F)).height(UIUtil.fitH(440.0F));
         var3.row();
         B.button(var3, "保存", "Save", () -> saveFile(var2, var4, var0), 100.0F, 48.0F).padTop(10.0F);
         var3.row();
         B.button(var3, "保存并返回", "Save & Back", () -> {
            saveFile(var2, var4, var0);
            var2.hide();
         }, 155.0F, 48.0F).padTop(8.0F);
         B.button(var3, "← 返回", "Back", () -> confirmExit(var2, var4, var0), 95.0F, 48.0F).padTop(8.0F);
         var2.show();
      } catch (Exception var5) {
         Vars.ui.showInfo("无法读取: " + var5);
      }
   }

   private static void saveFile(BaseDialog var0, TextArea var1, Path var2) {
      try {
         Files.write(var2, var1.getText().getBytes(StandardCharsets.UTF_8));
         if (var2.getFileName().toString().toLowerCase().endsWith(".js")) {
            ScriptFolder.afterScriptSaved(var2);
         }

         Vars.ui.showInfo("已保存");
      } catch (Exception var4) {
         Vars.ui.showInfo("失败: " + var4);
      }
   }

   private static void confirmExit(BaseDialog var0, TextArea var1, Path var2) {
      BaseDialog var3 = new BaseDialog("是否保存修改？");
      var3.cont.add("返回前是否保存本次修改？").pad(8.0F);
      var3.cont.row();
      B.button(var3.cont, "保存并返回", "Save & Back", () -> {
         saveFile(var3, var1, var2);
         var3.hide();
         var0.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      B.button(var3.cont, "不保存返回", "Discard", () -> {
         var3.hide();
         var0.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      var3.cont.row();
      B.button(var3.cont, "取消", "Cancel", () -> var3.hide(), 100.0F, 48.0F).pad(8.0F);
      var3.show();
   }
}
