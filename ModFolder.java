package newtest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Iterator;
import java.util.stream.Stream;

public abstract class ModFolder {
   public abstract String name();

   public abstract String subDir();

   public String sampleName() {
      return null;
   }

   public String sampleContent() {
      return "";
   }

   public Path dir(Path var1) {
      return var1.resolve(this.subDir());
   }

   /**
    * 额外需要在此文件夹列表中展示的子目录（相对工程根）。
    * 默认空。例如「物品」界面要把固体(content/items)与液体/气体(content/liquids)
    * 一起展示，而液体/气体物理上必须落在 content/liquids 才能被游戏当液体加载，
    * 因此由 ItemFolder 重写本方法把 content/liquids 纳入列表（不改变实际存储路径）。
    */
   public String[] extraSubDirs() {
      return new String[0];
   }

   public boolean exists(Path var1) {
      return Files.isDirectory(this.dir(var1));
   }

   public void ensure(Path var1) throws IOException {
      Files.createDirectories(this.dir(var1));
   }

   public ContentTemplate[] templates() {
      return new ContentTemplate[0];
   }

   public String importLabel() {
      return null;
   }

   /**
    * 11/30：本页是否列出这个文件。默认全列。
    * 供「炮塔」这类与其它页共用同一物理目录、但只展示某一类内容的分类使用
    * （炮塔页仍落 content/blocks，只列 type 带 Turret 的 json，见 TurretFolder）。
    */
   public boolean accept(Path file) {
      return true;
   }

   /** 列表为空时显示的提示（默认「空文件夹」）。 */
   public String emptyLabel() {
      return "（空文件夹）";
   }

   public void createSample(Path var1) throws IOException {
      if (this.sampleName() != null) {
         this.ensure(var1);
         Path var2 = this.dir(var1).resolve(this.sampleName());
         if (!Files.exists(var2)) {
            Files.write(var2, this.sampleContent().getBytes(StandardCharsets.UTF_8));
         }
      }
   }

   public void clear(Path var1) throws IOException {
      Path var2 = this.dir(var1);
      if (Files.isDirectory(var2)) {
         try (Stream<Path> var3 = Files.walk(var2)) {
            Iterator<Path> var4 = var3.sorted(Comparator.reverseOrder()).iterator();
            while (var4.hasNext()) {
               Path var5 = var4.next();
               Files.deleteIfExists(var5);
            }
         }
      }
   }
}
