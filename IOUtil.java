package newtest;

import arc.files.Fi;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mindustry.Vars;

public final class IOUtil {
   private IOUtil() {
   }

   public static String readUtf8(Path var0) {
      try {
         return !Files.isRegularFile(var0) ? null : stripBom(new String(Files.readAllBytes(var0), StandardCharsets.UTF_8));
      } catch (Exception var2) {
         return null;
      }
   }

   public static String readUtf8(Fi var0) {
      try {
         return stripBom(new String(var0.readBytes(), StandardCharsets.UTF_8));
      } catch (Throwable var2) {
         return null;
      }
   }

   public static void writeUtf8(Path var0, String var1) throws IOException {
      Files.createDirectories(var0.getParent());
      Files.write(var0, var1.getBytes(StandardCharsets.UTF_8));
   }

   public static String stripBom(String var0) {
      if (var0 == null) {
         return null;
      } else {
         return !var0.isEmpty() && var0.charAt(0) == '\ufeff' ? var0.substring(1) : var0;
      }
   }

   public static String safeName(String var0) {
      if (var0 == null) {
         return "myMod";
      } else {
         String var1 = var0.trim();
         var1 = var1.replace('\\', '/');
         int var2 = var1.lastIndexOf(47);
         if (var2 >= 0) {
            var1 = var1.substring(var2 + 1);
         }

         var1 = var1.replaceAll("[<>:\"|?*\\x00-\\x1f]", "-");
         var1 = var1.replaceAll("^[.\\s]+", "").replaceAll("[.\\s]+$", "");
         if (var1.isEmpty()) {
            var1 = "myMod";
         }

         if (var1.length() > 80) {
            var1 = var1.substring(0, 80);
         }

         return var1;
      }
   }

   public static String safeContentName(String var0) {
      if (var0 == null) {
         return "content";
      } else {
         String var1 = var0.trim();
         var1 = var1.replaceAll("[^A-Za-z0-9_-]+", "-").replaceAll("-+", "-").replaceAll("^-|-$", "");
         if (var1.isEmpty()) {
            var1 = "content";
         }

         return var1;
      }
   }

   public static Path resolveUnder(Path var0, String var1) {
      if (var0 != null && var1 != null) {
         Path var2 = var0.toAbsolutePath().normalize();
         Path var3 = var2.resolve(var1).normalize();
         return var3.startsWith(var2) ? var3 : null;
      } else {
         return null;
      }
   }

   public static boolean isUnder(Path var0, Path var1) {
      if (var0 != null && var1 != null) {
         Path var2 = var0.toAbsolutePath().normalize();
         Path var3 = var1.toAbsolutePath().normalize();
         return var3.startsWith(var2);
      } else {
         return false;
      }
   }

   public static void writeAtomic(Path var0, byte[] var1) throws IOException {
      Files.createDirectories(var0.getParent());
      Path var2 = var0.resolveSibling(var0.getFileName() + ".tmp");
      Files.write(var2, var1);

      try {
         Files.move(var2, var0, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (Exception var6) {
         try {
            Files.move(var2, var0, StandardCopyOption.REPLACE_EXISTING);
         } catch (Exception var5) {
            Files.deleteIfExists(var2);
            throw new IOException("无法写入 " + var0 + ": " + var5, var5);
         }
      }
   }

   public static Path modsDirectory() {
      try {
         Fi var0 = Vars.modDirectory;
         if (var0 != null) {
            return var0.file().toPath();
         }
      } catch (Throwable var1) {
      }

      return null;
   }

   public static Path documentsPath() {
      String var0 = System.getProperty("user.home");
      Path var1 = var0 == null ? null : Paths.get(var0, "Documents");
      if (var1 != null && Files.isDirectory(var1)) {
         return var1;
      } else {
         try {
            Process var2 = new ProcessBuilder(
                  "reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\User Shell Folders", "/v", "Personal"
               )
               .redirectErrorStream(true)
               .start();
            byte[] var3 = var2.getInputStream().readAllBytes();
            var2.waitFor();

            for (String var7 : new String[]{"GBK", "UTF-8", System.getProperty("sun.jnu.encoding", "UTF-8")}) {
               try {
                  String var8 = new String(var3, Charset.forName(var7));
                  String var9 = parsePersonal(var8);
                  if (var9 != null) {
                     return Paths.get(var9);
                  }
               } catch (Exception var10) {
               }
            }
         } catch (Exception var11) {
         }

         return var0 == null ? Paths.get(".") : Paths.get(var0, "Documents");
      }
   }

   private static String parsePersonal(String var0) {
      for (String var4 : var0.split("\r?\n")) {
         int var5 = var4.indexOf("REG_EXPAND_SZ");
         if (var5 < 0) {
            var5 = var4.indexOf("REG_SZ");
         }

         if (var5 >= 0) {
            String var6 = var4.substring(var5).trim();
            int var7 = var6.indexOf(32);
            if (var7 >= 0) {
               var6 = var6.substring(var7).trim();
            }

            if (!var6.isEmpty()) {
               String var8 = System.getProperty("user.home", "");
               String var9 = System.getProperty("user.name", "");
               var6 = var6.replace("%USERPROFILE%", var8).replace("%userprofile%", var8).replace("%USERNAME%", var9);
               Matcher var10 = Pattern.compile("%([^%]+)%").matcher(var6);
               StringBuffer var11 = new StringBuffer();

               while (var10.find()) {
                  String var12 = System.getenv(var10.group(1));
                  var10.appendReplacement(var11, Matcher.quoteReplacement(var12 == null ? var10.group(0) : var12));
               }

               var10.appendTail(var11);
               String var14 = var11.toString();
               if (!var14.contains("%")) {
                  return var14;
               }
            }
         }
      }

      return null;
   }

   public static byte[] readAllBytes(Path var0) {
      try {
         return Files.readAllBytes(var0);
      } catch (Exception var2) {
         return null;
      }
   }

   public static void copy(InputStream var0, OutputStream var1) throws IOException {
      byte[] var2 = new byte[16384];

      int var3;
      while ((var3 = var0.read(var2)) > 0) {
         var1.write(var2, 0, var3);
      }
   }
}
