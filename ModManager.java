package newtest;

import arc.util.serialization.Json;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

public class ModManager {
   private static final Json json = new Json();
   private static final List<ModState> mods = new ArrayList<>();

   public static Path baseDir() {
      return ModMaker.baseDir();
   }

   public static Path modsDir() {
      return baseDir().resolve("mods");
   }

   public static Path stateFile() {
      return baseDir().resolve("mods.json");
   }

   public static List<ModState> list() {
      return new ArrayList<>(mods);
   }

   public static void load() {
      mods.clear();
      String var0 = IOUtil.readUtf8(stateFile());
      if (var0 != null) {
         try {
            ModState[] var1 = json.fromJson(ModState[].class, var0);
            if (var1 != null) {
               for (ModState var5 : var1) {
                  if (var5 != null) {
                     if (var5.name != null && !var5.name.isEmpty()) {
                        if (Files.isDirectory(projectRoot(var5))) {
                           mods.add(var5);
                        }
                     } else {
                        mods.add(var5);
                     }
                  }
               }
            }
         } catch (Exception var10) {
         }
      }

      try {
         if (Files.isDirectory(modsDir())) {
            try (Stream<Path> var11 = Files.list(modsDir())) {
               Iterator<Path> var11i = var11.iterator();
               while (var11i.hasNext()) {
                  Path var13 = var11i.next();
                  if (Files.isDirectory(var13)) {
                     String var14 = var13.getFileName().toString();
                     boolean var15 = mods.stream().anyMatch(var1x -> var14.equals(var1x.name));
                     if (!var15) {
                        ModState var6 = new ModState();
                        var6.name = var14;
                        var6.displayName = var14;
                        mods.add(var6);
                     }
                  }
               }
            }
         }
      } catch (Exception var9) {
      }

      if (mods.isEmpty()) {
         mods.add(new ModState());
      }
   }

   public static void save() {
      try {
         Files.createDirectories(baseDir());
         IOUtil.writeUtf8(stateFile(), json.toJson(mods.toArray(new ModState[0])));
      } catch (Exception var1) {
      }
   }

   public static ModState add(String var0) {
      ModState var1 = new ModState();
      var1.name = uniqueName(IOUtil.safeName(var0));
      var1.displayName = var0 != null && !var0.trim().isEmpty() ? var0.trim() : var1.name;
      var1.description = "由「Mod 制作助手」生成的模组";
      mods.add(var1);
      save();
      return var1;
   }

   private static String uniqueName(String var0) {
      String var1 = var0;
      int var2 = 2;

      while (Files.exists(modsDir().resolve(var1)) || hasName(var1)) {
         var1 = var0 + "-" + var2++;
      }

      return var1;
   }

   private static boolean hasName(String var0) {
      for (ModState var2 : mods) {
         if (var0.equals(var2.name)) {
            return true;
         }
      }

      return false;
   }

   public static void remove(ModState var0) {
      if (var0 != null) {
         Path var1 = modsDir().toAbsolutePath().normalize();
         Path var2 = projectRoot(var0).toAbsolutePath().normalize();
         if (var2.startsWith(var1) && !var2.equals(var1)) {
            try {
               if (Files.isDirectory(var2)) {
                  deleteRecursive(var2);
               }
            } catch (Exception var6) {
            }

            try {
               Path var3 = IOUtil.modsDirectory();
               if (var3 != null) {
                  Path var4 = IOUtil.resolveUnder(var3, var0.name + ".jar");
                  if (var4 != null) {
                     Files.deleteIfExists(var4);
                  }
               }
            } catch (Exception var5) {
            }

            mods.remove(var0);
            save();
         } else {
            mods.remove(var0);
            save();
         }
      }
   }

   private static void deleteRecursive(Path var0) throws Exception {
      if (Files.exists(var0)) {
         try (Stream<Path> var1 = Files.walk(var0)) {
            ArrayList<Path> var2 = new ArrayList<>();
            Iterator var3 = var1.iterator();

            while (var3.hasNext()) {
               var2.add((Path)var3.next());
            }

            Collections.reverse(var2);

            for (Path var4 : var2) {
               Files.deleteIfExists(var4);
            }
         }
      }
   }

   public static Path projectRoot(ModState var0) {
      String var1 = var0 != null && var0.name != null && !var0.name.isEmpty() ? var0.name : "myMod";
      Path var2 = IOUtil.resolveUnder(modsDir(), IOUtil.safeName(var1));
      if (var2 == null) {
         var2 = modsDir().resolve("myMod");
      }

      return var2;
   }
}
