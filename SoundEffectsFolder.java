package newtest;

public class SoundEffectsFolder extends ModFolder {
   @Override
   public String name() {
      return "音效 sounds";
   }

   @Override
   public String subDir() {
      return "sounds";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String importLabel() {
      return "导入音效(ogg/mp3)";
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[0];
   }
}
