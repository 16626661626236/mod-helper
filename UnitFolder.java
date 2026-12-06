package newtest;

public class UnitFolder extends ModFolder {
   @Override
   public String name() {
      return "单位 content/units";
   }

   @Override
   public String subDir() {
      return "content/units";
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return "{\n  \"type\": \"mech\",\n  \"name\": \"示例单位\",\n  \"speed\": 1.5,\n  \"health\": 100,\n  \"mineSpeed\": 1,\n  \"mineTier\": 1\n}\n";
   }

   @Override
   public ContentTemplate[] templates() {
      return new ContentTemplate[]{
         new MechTemplate(), new CrawlerTemplate(), new LegsTemplate(), new TankTemplate(), new AmphibiousTemplate(), new NavalTemplate(), new FlyingTemplate()
      };
   }
}
