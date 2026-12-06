package newtest;

import arc.Core;
import arc.filedialogs.FileDialogs;
import arc.func.Cons;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import mindustry.Vars;

public final class FilePick {
   private static int nativeState = 0;
   private static int psState = 0;

   private FilePick() {
   }

   public static void pickFile(String var0, String[] var1, String var2, Cons<String> var3) {
      new Thread(() -> {
         String var4 = pickBlocking(var0, var1, var2);
         Core.app.post(() -> var3.get(var4));
      }, "file-pick").start();
   }

   public static String pickBlocking(String var0, String[] var1, String var2) {
      if (nativeState >= 0) {
         try {
            FileDialogs.loadNatives();
            nativeState = 1;
            String var5 = FileDialogs.openFileDialog(var0, "读取", var1, var2, false);
            return var5 != null && !var5.trim().isEmpty() ? var5 : null;
         } catch (Throwable var4) {
            nativeState = -1;
         }
      }

      if (psState >= 0) {
         String var3 = powershellPick(var0, var1);
         if (var3 != null) {
            return var3;
         }
      }

      return null;
   }

   private static String powershellPick(String var0, String[] var1) {
      Path var2 = null;

      Object var31;
      try {
         var2 = Files.createTempFile("166test-pick", ".txt");
         String var3 = buildFilter(var1);
         String var27 = escapePs(var2.toAbsolutePath().toString());
         String var5 = "Add-Type -AssemblyName System.Windows.Forms | Out-Null;$d = New-Object System.Windows.Forms.OpenFileDialog;$d.Title = '"
            + escapePs(var0)
            + "';$d.Filter = '"
            + escapePs(var3)
            + "';$d.CheckFileExists = $true;$d.Multiselect = $false;$r = $d.ShowDialog();if($r -eq [System.Windows.Forms.DialogResult]::OK){  [System.IO.File]::WriteAllText('"
            + var27
            + "', $d.FileName, [System.Text.Encoding]::UTF8)}";
         ProcessBuilder var6 = new ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-WindowStyle", "Hidden", "-Command", var5);
         var6.redirectErrorStream(true);
         Process var7 = var6.start();

         try (InputStream var8 = var7.getInputStream()) {
            byte[] var9 = new byte[1024];

            while (var8.read(var9) > 0) {
            }
         }

         if (!var7.waitFor(300L, TimeUnit.SECONDS)) {
            var7.destroyForcibly();
            psState = -1;
            return null;
         }

         psState = 1;
         String var28 = IOUtil.readUtf8(var2);
         if (var28 != null) {
            var28 = var28.trim();
            return var28.isEmpty() ? null : var28;
         }

         var31 = null;
      } catch (Throwable var25) {
         psState = -1;
         return null;
      } finally {
         if (var2 != null) {
            try {
               Files.deleteIfExists(var2);
            } catch (Exception var22) {
            }
         }
      }

      return (String)var31;
   }

   private static String buildFilter(String[] var0) {
      StringBuilder var1 = new StringBuilder();
      if (var0 != null) {
         for (String var5 : var0) {
            if (var5 != null && !var5.trim().isEmpty()) {
               String var6 = var5.trim();
               if (!var6.startsWith("*")) {
                  var6 = "*" + (var6.startsWith(".") ? var6 : "." + var6);
               }

               if (var1.length() > 0) {
                  var1.append(';');
               }

               var1.append(var6);
            }
         }
      }

      if (var1.length() == 0) {
         var1.append("*.*");
      }

      return "支持的文件 (" + var1 + ")|" + var1 + "|所有文件 (*.*)|*.*";
   }

   private static String escapePs(String var0) {
      return var0 == null ? "" : var0.replace("'", "''");
   }

   public static void showUnavailable() {
      Vars.ui.showInfo("无法打开系统文件对话框。\n\n替代办法（都可正常使用）：\n· 把图片/音频文件直接放进工程的 sprites\\ 或 sounds\\ 目录，再点「刷新」；\n· 打包后的 jar 同样能被游戏识别这些文件。");
   }

   public static boolean nativeAvailable() {
      if (nativeState == 0) {
         try {
            FileDialogs.loadNatives();
            nativeState = 1;
         } catch (Throwable var1) {
            nativeState = -1;
         }
      }

      return nativeState == 1;
   }

   public static boolean anyAvailable() {
      return nativeAvailable() || psState >= 0;
   }

   public static boolean isFile(String var0) {
      try {
         return var0 != null && !var0.trim().isEmpty() && new File(var0.trim()).isFile();
      } catch (Throwable var2) {
         return false;
      }
   }
}
