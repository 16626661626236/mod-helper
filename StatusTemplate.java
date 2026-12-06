package newtest;

public class StatusTemplate extends ContentTemplate {
   @Override
   public String name() {
      return "状态效果 Status";
   }

   @Override
   public String fileName() {
      return "status.json";
   }

   @Override
   public String sampleJson() {
      return "{\n  \"type\": \"status\",\n  \"name\": \"状态效果\",\n  \"color\": \"ffd400\",\n  \"applyColor\": \"ffd400\",\n  \"speedMultiplier\": 1.0,\n  \"reloadMultiplier\": 1.0,\n  \"damageMultiplier\": 1.0,\n  \"healthMultiplier\": 1.0,\n  \"buildSpeedMultiplier\": 1.0,\n  \"dragMultiplier\": 1.0,\n  \"disarm\": false,\n  \"permanent\": false,\n  \"reactive\": false,\n  \"damage\": 0.0,\n  \"effectChance\": 0.0,\n  \"transitionDamage\": 0.0,\n  \"intervalDamageTime\": 0.0,\n  \"intervalDamage\": 0.0,\n  \"intervalDamagePierce\": false,\n  \"opposites\": []\n}\n";
   }
}
