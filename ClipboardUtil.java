package newtest;

import arc.Core;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import mindustry.Vars;

public class ClipboardUtil {
   public static void copy(String var0) {
      new Thread(() -> {
         boolean var1 = doCopy(var0);
         Core.app.post(() -> {
            if (var1) {
               Vars.ui.showInfoToast("已复制到剪贴板", 2.5F);
            } else {
               Vars.ui.showInfoToast("复制失败，请手动记录", 3.0F);
            }
         });
      }, "clipboard-copy").start();
   }

   private static boolean doCopy(String var0) {
      return run("cmd.exe", new String[]{"/c", "clip"}, var0, "GBK")
         ? true
         : run("powershell.exe", new String[]{"-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", "$input | Set-Clipboard"}, var0, "UTF-8");
   }

   private static boolean run(String var0, String[] var1, String var2, String var3) {
      Process var4 = null;

      boolean var6;
      try {
         var4 = new ProcessBuilder(prepend(var0, var1)).redirectErrorStream(true).start();

         try (OutputStreamWriter var5 = new OutputStreamWriter(var4.getOutputStream(), StandardCharsets.UTF_8)) {
            var5.write(var2);
         }

         try (InputStream var21 = var4.getInputStream()) {
            byte[] var23 = new byte[512];

            while (var21.read(var23) > 0) {
            }
         }

         return var4.waitFor(5L, TimeUnit.SECONDS) && var4.exitValue() == 0;
      } catch (Throwable var19) {
         var6 = false;
      } finally {
         if (var4 != null && var4.isAlive()) {
            var4.destroyForcibly();
         }
      }

      return var6;
   }

   private static String[] prepend(String var0, String[] var1) {
      String[] var2 = new String[var1.length + 1];
      var2[0] = var0;
      System.arraycopy(var1, 0, var2, 1, var1.length);
      return var2;
   }
}
