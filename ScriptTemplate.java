package newtest;

public class ScriptTemplate extends ContentTemplate {
   private final String name;
   private final String fileName;
   private final String eventId;
   private final String[] eventParams;
   private final String[] condIds;
   private final String[][] condParams;
   private final String[] actIds;
   private final String[][] actParams;

   public ScriptTemplate(String var1, String var2, String var3, String[] var4, String[] var5, String[][] var6, String[] var7, String[][] var8) {
      this.name = var1;
      this.fileName = var2;
      this.eventId = var3;
      this.eventParams = var4;
      this.condIds = var5;
      this.condParams = var6;
      this.actIds = var7;
      this.actParams = var8;
   }

   public String eventId() {
      return this.eventId;
   }

   public String[] eventParams() {
      return this.eventParams;
   }

   public String[] conditionsIds() {
      return this.condIds;
   }

   public String[][] conditionsParams() {
      return this.condParams;
   }

   public String[] actionsIds() {
      return this.actIds;
   }

   public String[][] actionsParams() {
      return this.actParams;
   }

   @Override
   public String name() {
      return this.name;
   }

   @Override
   public String fileName() {
      return this.fileName;
   }

   @Override
   public String sampleJson() {
      return "";
   }
}
