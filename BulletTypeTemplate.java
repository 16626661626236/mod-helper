package newtest;

import java.util.ArrayList;

public class BulletTypeTemplate extends ContentTemplate {
   private final String type;
   private final String label;
   private final String preset;
   private final String major;
   /** 11/4 同一个引擎类可以有多个预设（如普通导弹 / 鱼雷），用不同默认文件名区分，避免新建时撞名。 */
   private final String fileTag;

   public BulletTypeTemplate(String var1, String var2, String var3, String var4) {
      this(var1, var2, var3, var4, "");
   }

   public BulletTypeTemplate(String var1, String var2, String var3, String var4, String var5) {
      this.type = var1;
      this.label = var2 == null ? "" : var2;
      this.preset = var3 == null ? "" : var3;
      this.major = var4 == null ? "" : var4;
      this.fileTag = var5 == null ? "" : var5;
   }

   @Override
   public String name() {
      return this.label != null && !this.label.trim().isEmpty() ? this.major + " " + this.label + " " + this.type : this.major + " " + this.type;
   }

   @Override
   public String fileName() {
      return "bullet_" + (this.fileTag.isEmpty() ? this.type : this.fileTag) + ".json";
   }

   @Override
   public String sampleJson() {
      StringBuilder var1 = new StringBuilder();
      var1.append("{\n");
      var1.append("  \"type\": \"").append(this.type).append("\",\n");
      ArrayList var2 = new ArrayList();

      for (String var6 : this.preset.split(";")) {
         String var7 = var6.trim();
         if (!var7.isEmpty()) {
            int var8 = var7.indexOf(61);
            if (var8 > 0) {
               String var9 = var7.substring(0, var8).trim();
               String var10 = var7.substring(var8 + 1).trim();
               if (!var9.isEmpty()) {
                  boolean var11;
                  try {
                     Double.parseDouble(var10);
                     var11 = true;
                  } catch (Exception var13) {
                     var11 = false;
                  }

                  if (var10.equalsIgnoreCase("true") || var10.equalsIgnoreCase("false")) {
                     // 11/4 预设里的布尔字段必须写成 JSON boolean，否则被引擎当字符串解析失败
                     var2.add("  \"" + var9 + "\": " + var10.toLowerCase());
                  } else if (var10.startsWith("\"") || var10.startsWith("[")) {
                     var2.add("  \"" + var9 + "\": " + var10);
                  } else if (var11) {
                     var2.add("  \"" + var9 + "\": " + var10);
                  } else {
                     var2.add("  \"" + var9 + "\": \"" + var10 + "\"");
                  }
               }
            }
         }
      }

      boolean var14 = this.preset.contains("damage=");
      boolean var15 = this.preset.contains("speed=");
      boolean var16 = this.preset.contains("lifetime=");
      if (!this.type.startsWith("Continuous") && !this.type.startsWith("Point")) {
         boolean var18 = false;
      } else {
         boolean var10000 = true;
      }

      if (!var14) {
         var2.add("  \"damage\": 10");
      }

      boolean var17 = this.type.equals("LaserBulletType")
         || this.type.equals("newtest.CoreLaserShotBulletType")
         || this.type.equals("newtest.GradientLaserBulletType")
         || this.type.equals("newtest.WidthLaserBulletType")
         || this.type.equals("newtest.CoreLaserBulletType")
         || this.type.equals("newtest.LaserHitBoxBulletType")
         || this.type.equals("newtest.HealLaserBulletType")
         || this.type.startsWith("Continuous")
         || this.type.startsWith("Point");
      if (!var15 && !var17) {
         var2.add("  \"speed\": 4");
      }

      if (!var16) {
         var2.add("  \"lifetime\": 50");
      }

      var1.append(String.join(",\n", var2)).append('\n');
      var1.append("}\n");
      return var1.toString();
   }

   public String type() {
      return this.type;
   }
}
