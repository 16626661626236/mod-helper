package newtest;

import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 11/30 用户要求：炮塔单独成一类，排在「方块」正下方，专用于炮塔。
 *
 * 物理路径仍是 content/blocks（引擎只认这个目录，炮塔就是 Block 的一个子类），
 * 这里不新建目录、不复制文件、不改 json：
 * <ul>
 *   <li>{@link #accept(Path)} 只让 type 带 Turret 的 json 出现在本页列表；</li>
 *   <li>{@link #templates()} 只给「炮塔 Turret」一个新建模板；</li>
 *   <li>{@link #clear(Path)} 置空 —— 与方块共用目录，绝不能整目录清空。</li>
 * </ul>
 * 列表行的按钮（编辑参数 / 武器贴图音频 / 复制 / 重命名 / 删除）与方块页完全同一套代码，
 * 打开后标题仍是「… content/blocks」，所以参数页、贴图音频动画页走的还是方块的既有分支。
 */
public class TurretFolder extends ModFolder {
   @Override
   public String name() {
      return "炮塔 content/blocks";
   }

   @Override
   public String subDir() {
      return "content/blocks";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return "";
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{new TurretTemplate()};
   }

   /** 只列炮塔：json/hjson 且 type 里带 turret（ItemTurret / PowerTurret / LaserTurret / LiquidTurret / 自定义 TurretBarrel 等）。 */
   @Override
   public boolean accept(Path file) {
      if (file == null) {
         return false;
      }
      String name = file.getFileName().toString().toLowerCase();
      if (!name.endsWith(".json") && !name.endsWith(".hjson")) {
         return false;
      }
      try {
         JsonValue j = new JsonReader().parse(Files.readString(file, StandardCharsets.UTF_8));
         String type = j.getString("type", "");
         return type != null && type.toLowerCase().contains("turret");
      } catch (Throwable ignored) {
         return false;
      }
   }

   @Override
   public String emptyLabel() {
      return "（本类暂无炮塔：点上方「炮塔 Turret」新建；已有方块的 type 改成 xxxTurret 后也会出现在这里）";
   }

   /** 与方块共用 content/blocks：不做任何删除（其它页的方块还在这里）。 */
   @Override
   public void clear(Path var1) throws IOException {
   }
}
