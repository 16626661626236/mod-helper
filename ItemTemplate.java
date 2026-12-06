package newtest;

import mindustry.content.Items;
import mindustry.type.Item;

public class ItemTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "固体 Solid";
   }

   @Override
   public String fileName() {
      return "item.json";
   }

   // 固体物品写到 content/items（与所在文件夹一致）
   @Override
   public String outSubDir() {
      return "content/items";
   }

   // 固体物品需要贴图
   @Override
   public boolean needsTexture() {
      return true;
   }

   // 默认贴图直接借用原版铜的图标（genSampleTex 会把它导进工程当起始贴图）
   @Override
   public String vanillaRegion() {
      return "copper";
   }

   // 以原版"铜"为模板默认生成（颜色/硬度/成本等直接取自 Items.copper）
   @Override
   public String sampleJson() {
      try {
         Item src = Items.copper;
         return "{\n"
            + "  \"type\": \"material\",\n"
            + "  \"name\": \"固体\",\n"
            + "  \"color\": \"" + hex(src.color) + "\",\n"
            + "  \"hardness\": " + src.hardness + ",\n"
            + "  \"cost\": " + fmt(src.cost) + ",\n"
            + "  \"explosiveness\": " + fmt(src.explosiveness) + ",\n"
            + "  \"flammability\": " + fmt(src.flammability) + ",\n"
            + "  \"radioactivity\": " + fmt(src.radioactivity) + ",\n"
            + "  \"charge\": " + fmt(src.charge) + ",\n"
            + "  \"buildable\": " + src.buildable + ",\n"
            + "  \"hidden\": false,\n"
            + "  \"alwaysUnlocked\": false\n"
            + "}\n";
      } catch (Throwable t) {
         return "{\n  \"type\": \"material\",\n  \"name\": \"固体\",\n  \"color\": \"b3671f\",\n  \"hardness\": 1,\n  \"cost\": 1,\n  \"explosiveness\": 0.0,\n  \"flammability\": 0.0,\n  \"radioactivity\": 0.0,\n  \"charge\": 0.0,\n  \"buildable\": true,\n  \"hidden\": false,\n  \"alwaysUnlocked\": false\n}\n";
      }
   }
}
