package newtest;

public class ItemFolder extends ModFolder {
   @Override
   public String name() {
      return "物品 content/items";
   }

   @Override
   public String subDir() {
      return "content/items";
   }

   @Override
   public String[] extraSubDirs() {
      // 物品分固体/液体/气体三类；液体/气体物理上必须落在 content/liquids 才能被游戏加载，
      // 但用户在「物品」界面生成后理应在同一列表看到，故把 content/liquids 纳入展示。
      return new String[]{"content/liquids"};
   }

   @Override
   public String sampleName() {
      return null;
   }

   @Override
   public String sampleContent() {
      return "{\n  \"type\": \"material\",\n  \"name\": \"示例物品\",\n  \"hardness\": 1,\n  \"cost\": 1\n}\n";
   }

   @Override
   public ContentTemplate[] templates() {
      // 物品分三类：固体（铜）、液体（水）、气体（氢气）
      return new ContentTemplate[]{new ItemTemplate(), new LiquidTemplate(), new GasTemplate()};
   }
}
