package newtest;

import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.struct.ObjectMap.Entry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.ctype.MappableContent;
import mindustry.ctype.UnlockableContent;
import mindustry.mod.ClassMap;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.type.Weather;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.world.Block;

public class VanillaCopyUI {
   static final VanillaCopyUI.Cat[] CATS = new VanillaCopyUI.Cat[]{
      new VanillaCopyUI.Cat("方块 content/blocks", "content/blocks", "Wall", ".json"),
      new VanillaCopyUI.Cat("单位 content/units", "content/units", "flying", ".json"),
      new VanillaCopyUI.Cat("物品 content/items", "content/items", "material", ".json"),
      new VanillaCopyUI.Cat("液体 content/liquids", "content/liquids", "liquid", ".json"),
      new VanillaCopyUI.Cat("状态 content/statuses", "content/status", "status", ".json"),
      new VanillaCopyUI.Cat("天气 content/weather", "content/weather", "ParticleWeather", ".json")
   };

   public static void show(ModState var0) {
      BaseDialog var1 = new BaseDialog("从原版内容复刻");
      Table var2 = var1.cont;
      var2.defaults().pad(4.0F);
      var2.add("选择要复刻的原版内容类别，然后从列表里挑一个原版内容：\n工具会读它的类型与关键数值，生成一份可编辑的模板放到你的工程里。").width(620.0F).wrap().left().padBottom(8.0F).row();

      for (VanillaCopyUI.Cat var6 : CATS) {
         B.button(var2, var6.label, "Open", () -> {
            var1.hide();
            pickList(var0, var6);
         }, 260.0F, 50.0F).padBottom(4.0F).row();
      }

      var1.addCloseButton();
      var1.show();
   }

   static void pickList(ModState var0, VanillaCopyUI.Cat var1) {
      List<Content> var2 = collect(var1);
      if (var2.isEmpty()) {
         Vars.ui.showInfo("这一类在原版里没有可用内容。");
      } else {
         BaseDialog var3 = new BaseDialog("原版" + var1.label);
         Table var4 = var3.cont;
         var4.defaults().pad(3.0F);
         TextField var5 = new TextField("");
         var5.setMessageText("搜索（支持中文名/英文名）...");
         var4.add(var5).width(560.0F).padBottom(4.0F).row();
         Table var6 = new Table();
         ScrollPane var7 = new ScrollPane(var6);
         var7.setScrollingDisabled(false, false);
         var4.add(var7).width(UIUtil.fitW(660.0F)).height(UIUtil.fitH(380.0F)).row();
         Runnable var8 = () -> {
            var6.clear();
            String var6x = var5.getText().trim().toLowerCase();
            int var7x = 0;

            for (Content var9 : var2) {
               String var10;
               String var10000;
               label38: {
                  var10 = nameOf(var9);
                  if (var9 instanceof UnlockableContent var12 && var12.localizedName != null) {
                     var10000 = var12.localizedName;
                     break label38;
                  }

                  var10000 = "";
               }

               String var11 = var10000;
               if (var6x.isEmpty() || var10.toLowerCase().contains(var6x) || var11.toLowerCase().contains(var6x)) {
                  if (var7x++ > 400) {
                     break;
                  }

                  Table var13 = var6.table().get();
                  var13.add(var10 + (var11.isEmpty() ? "" : "  (" + var11 + ")")).left().width(330.0F).padRight(8.0F);
                  var13.add("[lightgray]" + var9.getClass().getSimpleName() + "[]").left().width(180.0F).padRight(8.0F);
                  B.button(var13, "复刻", "Copy", () -> {
                     var3.hide();
                     copyContent(var0, var1, var9);
                  }, 90.0F, 42.0F);
                  var6.row();
               }
            }

            if (var7x == 0) {
               var6.add("（无匹配）").left().pad(6.0F);
            }
         };
         var5.changed(var8);
         var8.run();
         var3.addCloseButton();
         var3.show();
      }
   }

   static List<Content> collect(VanillaCopyUI.Cat var0) {
      ArrayList var1 = new ArrayList();

      try {
         if (var0.folder.contains("blocks")) {
            for (Block var3 : Vars.content.blocks()) {
               var1.add(var3);
            }
         } else if (var0.folder.contains("units")) {
            for (UnitType var10 : Vars.content.units()) {
               var1.add(var10);
            }
         } else if (var0.folder.contains("items")) {
            for (Item var11 : Vars.content.items()) {
               var1.add(var11);
            }
         } else if (var0.folder.contains("liquids")) {
            for (Liquid var12 : Vars.content.liquids()) {
               var1.add(var12);
            }
         } else if (var0.folder.contains("status")) {
            for (StatusEffect var13 : Vars.content.statusEffects()) {
               var1.add(var13);
            }
         } else if (var0.folder.contains("weather")) {
            for (Weather var14 : Vars.content.weathers()) {
               var1.add(var14);
            }
         }
      } catch (Throwable var4) {
      }

      return var1;
   }

   static void copyContent(ModState var0, VanillaCopyUI.Cat var1, Content var2) {
      try {
         Path var3 = ModManager.projectRoot(var0).resolve(var1.folder);
         Files.createDirectories(var3);
         String var4 = IOUtil.safeContentName(nameOf(var2).isEmpty() ? "copy" : nameOf(var2));
         Path var5 = var3.resolve(var4 + var1.ext);
         int var6 = 1;

         while (Files.exists(var5)) {
            var5 = var3.resolve(var4 + "-" + var6++ + var1.ext);
         }

         String var7 = var5.getFileName().toString().replaceFirst("\\.[^.]+$", "");
         String var8 = buildJson(var1, var2, var7);
         IOUtil.writeUtf8(var5, var8);
         Vars.ui.showInfo("已复刻: " + var5.getFileName() + "\n类型: " + typeOf(var2) + "\n\n你可以直接用「编辑参数」改数值，或「贴图音效」给它配图。");
      } catch (Exception var9) {
         Vars.ui.showInfo("复刻失败: " + var9);
      }
   }

   static String typeOf(Content var0) {
      Class var1 = var0.getClass();

      for (Entry var3 : ClassMap.classes) {
         if (var3.value == var1) {
            return (String)var3.key;
         }
      }

      if (var0 instanceof UnitType) {
         return "flying";
      } else if (var0 instanceof Item) {
         return "material";
      } else if (var0 instanceof Liquid) {
         return "liquid";
      } else if (var0 instanceof StatusEffect) {
         return "status";
      } else {
         return var0 instanceof Weather ? "ParticleWeather" : var1.getSimpleName();
      }
   }

   static String buildJson(VanillaCopyUI.Cat var0, Content var1, String var2) {
      StringBuilder var3 = new StringBuilder();
      var3.append("{\n");
      var3.append("  \"type\": \"").append(typeOf(var1)).append("\",\n");
      var3.append("  \"name\": \"").append(var2).append("\"");
      if (var1 instanceof Block var4) {
         var3.append(",\n  \"size\": ").append(var4.size);
         var3.append(",\n  \"health\": ").append(var4.health);
         var3.append(",\n  \"armor\": ").append(fmt(var4.armor));
         if (var4.itemCapacity > 0) {
            var3.append(",\n  \"itemCapacity\": ").append(var4.itemCapacity);
         }

         if (var4.liquidCapacity > 0.0F) {
            var3.append(",\n  \"liquidCapacity\": ").append(fmt(var4.liquidCapacity));
         }

         var3.append(",\n  \"solid\": ").append(var4.solid);
         var3.append(",\n  \"update\": ").append(var4.update);
         var3.append(",\n  \"destructible\": ").append(var4.destructible);
         var3.append(",\n  \"breakable\": ").append(var4.breakable);
         var3.append(",\n  \"rebuildable\": ").append(var4.rebuildable);
         var3.append(",\n  \"targetable\": ").append(var4.targetable);
         var3.append(",\n  \"hasShadow\": ").append(var4.hasShadow);
         var3.append(",\n  \"canOverdrive\": ").append(var4.canOverdrive);
         var3.append(",\n  \"category\": \"").append(var4.category == null ? "defense" : var4.category.name()).append("\"");
         appendRequirements(var3, var4.requirements);
      } else if (var1 instanceof UnitType var5) {
         var3.append(",\n  \"speed\": ").append(fmt(var5.speed));
         var3.append(",\n  \"drag\": ").append(fmt(var5.drag));
         var3.append(",\n  \"accel\": ").append(fmt(var5.accel));
         var3.append(",\n  \"rotateSpeed\": ").append(fmt(var5.rotateSpeed));
         var3.append(",\n  \"health\": ").append(fmt(var5.health));
         var3.append(",\n  \"armor\": ").append(fmt(var5.armor));
         var3.append(",\n  \"hitSize\": ").append(fmt(var5.hitSize));
         var3.append(",\n  \"flying\": ").append(var5.flying);
         var3.append(",\n  \"targetAir\": ").append(var5.targetAir);
         var3.append(",\n  \"targetGround\": ").append(var5.targetGround);
         var3.append(",\n  \"itemCapacity\": ").append(var5.itemCapacity);
         var3.append(",\n  \"mineSpeed\": ").append(fmt(var5.mineSpeed));
         var3.append(",\n  \"mineTier\": ").append(var5.mineTier);
         var3.append(",\n  \"buildSpeed\": ").append(fmt(var5.buildSpeed));
         if (var5.engineOffset > 0.0F) {
            var3.append(",\n  \"engineOffset\": ").append(fmt(var5.engineOffset));
         }

         if (var5.engineSize > 0.0F) {
            var3.append(",\n  \"engineSize\": ").append(fmt(var5.engineSize));
         }
      } else if (var1 instanceof Item var6) {
         var3.append(",\n  \"hardness\": ").append(var6.hardness);
         var3.append(",\n  \"cost\": ").append(fmt(var6.cost));
         var3.append(",\n  \"explosiveness\": ").append(fmt(var6.explosiveness));
         var3.append(",\n  \"flammability\": ").append(fmt(var6.flammability));
         var3.append(",\n  \"radioactivity\": ").append(fmt(var6.radioactivity));
         var3.append(",\n  \"charge\": ").append(fmt(var6.charge));
         var3.append(",\n  \"color\": \"").append(var6.color.toString()).append("\"");
         var3.append(",\n  \"buildable\": ").append(var6.buildable);
      } else if (var1 instanceof Liquid var7) {
         var3.append(",\n  \"color\": \"").append(var7.color.toString()).append("\"");
         var3.append(",\n  \"temperature\": ").append(fmt(var7.temperature));
         var3.append(",\n  \"heatCapacity\": ").append(fmt(var7.heatCapacity));
         var3.append(",\n  \"viscosity\": ").append(fmt(var7.viscosity));
         var3.append(",\n  \"flammability\": ").append(fmt(var7.flammability));
         var3.append(",\n  \"explosiveness\": ").append(fmt(var7.explosiveness));
         var3.append(",\n  \"gas\": ").append(var7.gas);
         var3.append(",\n  \"coolant\": ").append(var7.coolant);
      } else if (var1 instanceof StatusEffect var8) {
         var3.append(",\n  \"color\": \"").append(var8.color.toString()).append("\"");
         var3.append(",\n  \"speedMultiplier\": ").append(fmt(var8.speedMultiplier));
         var3.append(",\n  \"reloadMultiplier\": ").append(fmt(var8.reloadMultiplier));
         var3.append(",\n  \"damageMultiplier\": ").append(fmt(var8.damageMultiplier));
         var3.append(",\n  \"healthMultiplier\": ").append(fmt(var8.healthMultiplier));
         var3.append(",\n  \"buildSpeedMultiplier\": ").append(fmt(var8.buildSpeedMultiplier));
         var3.append(",\n  \"dragMultiplier\": ").append(fmt(var8.dragMultiplier));
         var3.append(",\n  \"damage\": ").append(fmt(var8.damage));
         var3.append(",\n  \"permanent\": ").append(var8.permanent);
         var3.append(",\n  \"reactive\": ").append(var8.reactive);
         var3.append(",\n  \"disarm\": ").append(var8.disarm);
      } else if (var1 instanceof Weather var9) {
         var3.append(",\n  \"duration\": ").append(fmt(var9.duration));
         var3.append(",\n  \"opacityMultiplier\": ").append(fmt(var9.opacityMultiplier));
         var3.append(",\n  \"statusDuration\": ").append(fmt(var9.statusDuration));
         if (var9.status != null) {
            var3.append(",\n  \"status\": \"").append(var9.status.name).append("\"");
         }
      }

      var3.append("\n}\n");
      return var3.toString();
   }

   private static void appendRequirements(StringBuilder var0, ItemStack[] var1) {
      if (var1 != null && var1.length != 0) {
         var0.append(",\n  \"requirements\": [\n");

         for (int var2 = 0; var2 < var1.length; var2++) {
            ItemStack var3 = var1[var2];
            var0.append("    { \"item\": \"").append(var3.item.name).append("\", \"amount\": ").append(var3.amount).append(" }");
            if (var2 < var1.length - 1) {
               var0.append(",");
            }

            var0.append("\n");
         }

         var0.append("  ]");
      }
   }

   static String nameOf(Content var0) {
      if (var0 == null) {
         return "";
      } else {
         if (var0 instanceof MappableContent var1 && var1.name != null) {
            return var1.name;
         }

         return "";
      }
   }

   static String fmt(float var0) {
      return var0 == (float)Math.round(var0) && Math.abs(var0) < 1.0E7F
         ? String.valueOf((long)var0)
         : String.valueOf((float)Math.round(var0 * 1000.0F) / 1000.0F);
   }

   static class Cat {
      final String label;
      final String folder;
      final String defaultType;
      final String ext;

      Cat(String var1, String var2, String var3, String var4) {
         this.label = var1;
         this.folder = var2;
         this.defaultType = var3;
         this.ext = var4;
      }
   }
}
