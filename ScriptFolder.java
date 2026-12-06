package newtest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.stream.Stream;
import mindustry.Vars;

public class ScriptFolder extends ModFolder {
   static final String AUTOGEN_MARK = "//=== 166test 自动生成的入口文件 ===";

   @Override
   public String name() {
      return "脚本 scripts";
   }

   @Override
   public String subDir() {
      return "scripts";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{
         new ScriptTemplate("空脚本框架（点\"简易编辑\"搭建功能）", "script.js", "unit-create", new String[0], new String[0], new String[0][], new String[0], new String[0][])
      };
   }

   public static boolean ensureEntry(Path var0) {
      if (var0 != null && Files.isDirectory(var0)) {
         ArrayList<String> var1 = new ArrayList<>();

         try (Stream<Path> var2 = Files.list(var0)) {
            var2.filter(var0x -> Files.isRegularFile(var0x))
               .map(var0x -> var0x.getFileName().toString())
               .filter(var0x -> var0x.toLowerCase().endsWith(".js"))
               .filter(var0x -> !var0x.equalsIgnoreCase("main.js"))
               .sorted()
               .forEach(var1::add);
         } catch (Exception var11) {
            return false;
         }

         Path var12 = var0.resolve("main.js");
         if (var1.isEmpty()) {
            try {
               if (Files.isRegularFile(var12)) {
                  String var14 = IOUtil.readUtf8(var12);
                  if (var14 != null && var14.contains("//=== 166test 自动生成的入口文件 ===")) {
                     Files.deleteIfExists(var12);
                  }
               }
            } catch (Exception var8) {
            }

            return false;
         } else {
            if (Files.isRegularFile(var12)) {
               String var3 = IOUtil.readUtf8(var12);
               if (var3 != null && !var3.contains("//=== 166test 自动生成的入口文件 ===")) {
                  return false;
               }
            }

            StringBuilder var13 = new StringBuilder();
            var13.append("//=== 166test 自动生成的入口文件 ===").append('\n');
            var13.append("// 这个文件由「Mod 制作助手」自动维护：游戏在存在多个脚本时只会执行 main.js，\n");
            var13.append("// 因此这里把所有其它脚本都引入，保证它们都会运行。\n");
            var13.append("// 如果你自己需要完全控制入口，可以删掉本行标记后自行修改本文件（工具将不再覆盖它）。\n");

            for (String var5 : var1) {
               String var6 = var5.substring(0, var5.length() - 3);
               var13.append("require(\"").append(var6).append("\");\n");
            }

            try {
               IOUtil.writeUtf8(var12, var13.toString());
               return true;
            } catch (Exception var9) {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static void afterScriptSaved(Path var0) {
      Path var1 = var0 == null ? null : var0.getParent();
      boolean var2 = ensureEntry(var1);
      if (var2) {
         Vars.ui.showInfoToast("已自动生成 scripts/main.js 入口（多脚本时必须由它统一引入）", 3.0F);
      }
   }
}
