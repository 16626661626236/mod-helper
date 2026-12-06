package newtest;

import arc.Core;
import arc.files.Fi;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.graphics.g2d.TextureAtlas.AtlasRegion;
import arc.scene.ui.Image;
import arc.scene.ui.layout.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.world.Block;

public final class TexPreview {
   private TexPreview() {
   }

   public static boolean isTextureField(String var0) {
      if (var0 == null) {
         return false;
      } else {
         switch (var0) {
            case "region":
            case "fullIcon":
            case "icon":
            case "uiIcon":
            case "customShadowRegion":
            case "teamRegion":
            case "teamRegions":
            case "variantRegions":
            case "variantShadowRegions":
            case "sprite":
            case "backSprite":
            case "cellRegion":
            case "legRegion":
            case "baseJointRegion":
            case "jointRegion":
            case "footRegion":
            case "treadRegion":
            case "heatRegion":
            case "itemRegion":
            case "particleRegion":
            case "liquidBase":
            case "floorBase":
            case "edge":
            case "noisePath":
               return true;
            default:
               return false;
         }
      }
   }

   public static boolean isItemField(String var0) {
      // 11/8：itemDrop（矿物/地面掉落物）也是物品字段——不列进来，矿物参数里「开采后得到什么」
      // 就只剩一串英文，用户看不出是不是有效物品（=「矿物开采后物品未知」）。
      return "item".equals(var0) || "fuelItem".equals(var0) || "output".equals(var0) || "itemDrop".equals(var0);
   }

   public static boolean isLiquidField(String var0) {
      return "liquid".equals(var0) || "coolant".equals(var0) || "liquidDrop".equals(var0);
   }

   public static boolean add(Table var0, String var1, String var2, Path var3, float var4) {
      if (var2 != null && !var2.isEmpty()) {
         TextureRegion var5 = region(var1, var2, var3);
         if (var5 != null && var5.found()) {
            var0.add(new Image(var5)).size(var4, var4).padRight(6.0F);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static TextureRegion region(String var0, String var1, Path var2) {
      if (var1 != null && !var1.isEmpty()) {
         String var3 = IOUtil.stripBom(var1).trim();
         if (var3.isEmpty()) {
            return null;
         } else {
            try {
               TextureRegion var4 = contentIcon(var0, var3);
               if (var4 != null && var4.found()) {
                  return var4;
               }
            } catch (Throwable var9) {
            }

            try {
               AtlasRegion var10 = Core.atlas.find(var3);
               if (var10 != null && var10.found()) {
                  return var10;
               }
            } catch (Throwable var8) {
            }

            try {
               Path var11 = findSprite(var2, var3);
               if (var11 != null) {
                  Pixmap var5 = new Pixmap(new Fi(var11.toFile()));
                  Texture var6 = new Texture(var5);
                  var5.dispose();
                  return new TextureRegion(var6);
               }
            } catch (Throwable var7) {
            }

            return null;
         }
      } else {
         return null;
      }
   }

   private static TextureRegion contentIcon(String var0, String var1) {
      if (var0 == null) {
         return null;
      } else {
         switch (var0) {
            case "item":
               Item var8 = Vars.content.item(var1);
               return var8 == null ? null : var8.fullIcon;
            case "liquid":
               Liquid var7 = Vars.content.liquid(var1);
               return var7 == null ? null : var7.fullIcon;
            case "status":
               StatusEffect var6 = Vars.content.statusEffect(var1);
               return var6 == null ? null : var6.fullIcon;
            case "block":
               Block var5 = Vars.content.block(var1);
               return var5 == null ? null : var5.fullIcon;
            case "unit":
               UnitType var4 = Vars.content.unit(var1);
               return var4 == null ? null : var4.fullIcon;
            default:
               return null;
         }
      }
   }

   public static Path findSprite(Path var0, String var1) {
      if (var0 == null) {
         return null;
      } else {
         Path var2;
         try {
            var2 = var0.resolve("sprites");
         } catch (Throwable var8) {
            return null;
         }

         if (!Files.isDirectory(var2)) {
            return null;
         } else {
            try {
               Path var3 = var2.resolve(var1 + ".png");
               if (Files.isRegularFile(var3)) {
                  return var3;
               } else {
                  try (Stream<Path> var4 = Files.walk(var2)) {
                     Path var5 = var4.filter(var0x -> Files.isRegularFile(var0x))
                        .filter(var1x -> var1x.getFileName().toString().equalsIgnoreCase(var1 + ".png"))
                        .findFirst()
                        .orElse(null);
                     return var5 != null ? var5 : null;
                  }
               }
            } catch (Throwable var10) {
               return null;
            }
         }
      }
   }
}
