package newtest;

import java.util.ArrayList;
import java.util.List;

public class BlockLibrary {
   public static int ctxOfEvent(String var0) {
      switch (var0) {
         case "unit-create":
         case "unit-destroy":
         case "unit-damage":
         case "unit-mine":
            return 1;
         case "block-build-end":
         case "block-build-begin":
         case "block-destroy":
            return 2;
         default:
            return 0;
      }
   }

   public static List<BlockLibrary.Block> events() {
      ArrayList var0 = new ArrayList();
      String[] var1 = new String[]{"监听对象(单位类型,逗号分隔,空=全部)"};
      String[] var2 = new String[]{"监听对象(方块类型,逗号分隔,空=全部)"};
      var0.add(new BlockLibrary.Block("unit-create", "单位创建", "", var1, new String[]{""}, new int[]{2}, 1));
      var0.add(new BlockLibrary.Block("unit-destroy", "单位销毁", "", var1, new String[]{""}, new int[]{2}, 1));
      var0.add(new BlockLibrary.Block("unit-damage", "单位受伤", "", var1, new String[]{""}, new int[]{2}, 1));
      var0.add(new BlockLibrary.Block("unit-mine", "单位采矿", "", var1, new String[]{""}, new int[]{2}, 1));
      var0.add(new BlockLibrary.Block("block-build-end", "建筑完成", "", var2, new String[]{""}, new int[]{2}, 2));
      var0.add(new BlockLibrary.Block("block-build-begin", "方块建造开始", "", var2, new String[]{""}, new int[]{2}, 2));
      var0.add(new BlockLibrary.Block("block-destroy", "方块被摧毁", "", var2, new String[]{""}, new int[]{2}, 2));
      var0.add(new BlockLibrary.Block("client-load", "进入游戏", "", new String[0], new String[0], new int[0], 0));
      var0.add(new BlockLibrary.Block("timer", "定时循环", "", new String[]{"间隔帧数(60≈1秒)"}, new String[]{"60"}, new int[]{0}, 0));
      var0.add(new BlockLibrary.Block("raw", "原始代码(事件)", "", new String[]{"代码行(原样输出)"}, new String[]{"// 输入任意代码"}, new int[]{2}, 0));
      return var0;
   }

   public static List<BlockLibrary.Block> conditions() {
      ArrayList var0 = new ArrayList();
      var0.add(new BlockLibrary.Block("team-player", "队伍是己方", "if (e.unit.team == Vars.player.team()) {", new String[0], new String[0], new int[0], 1));
      var0.add(new BlockLibrary.Block("team-enemy", "队伍是敌方", "if (e.unit.team != Vars.player.team()) {", new String[0], new String[0], new int[0], 1));
      var0.add(new BlockLibrary.Block("hp-below", "生命值低于", "if (e.unit.health < {0}) {", new String[]{"低于多少(如50)"}, new String[]{"50"}, new int[]{0}, 1));
      var0.add(new BlockLibrary.Block("hp-above", "生命值高于", "if (e.unit.health > {0}) {", new String[]{"高于多少(如500)"}, new String[]{"500"}, new int[]{0}, 1));
      var0.add(
         new BlockLibrary.Block(
            "unit-type-is", "单位类型是", "if (e.unit.type.name == \"{0}\") {", new String[]{"单位类型(词典选)"}, new String[]{"flare"}, new int[]{1}, 1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "status-on", "处于某状态", "if (e.unit.hasEffect(StatusEffects.{0})) {", new String[]{"状态名(词典选)"}, new String[]{"burning"}, new int[]{1}, 1
         )
      );
      var0.add(new BlockLibrary.Block("burning", "正在燃烧", "if (e.unit.hasEffect(StatusEffects.burning)) {", new String[0], new String[0], new int[0], 1));
      var0.add(new BlockLibrary.Block("flying", "是空中单位", "if (e.unit.type.flying) {", new String[0], new String[0], new int[0], 1));
      var0.add(new BlockLibrary.Block("ammo-low", "弹药低于", "if (e.unit.ammo < {0}) {", new String[]{"低于多少(如5)"}, new String[]{"5"}, new int[]{0}, 1));
      var0.add(
         new BlockLibrary.Block(
            "speed-high", "移动速度大于", "if (Mathf.len(e.unit.velX, e.unit.velY) > {0}) {", new String[]{"速度阈值(格/秒)"}, new String[]{"5"}, new int[]{0}, 1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "far-from-spawn",
            "距出生点超过",
            "if (Mathf.dst(e.unit.x, e.unit.y, e.unit.spawnX, e.unit.spawnY) > {0} * Vars.tilesize) {",
            new String[]{"超过几格(如10)"},
            new String[]{"10"},
            new int[]{0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "hp-percent-below",
            "生命百分比低于",
            "if (e.unit.health / Math.max(1, e.unit.maxHealth) < {0} / 100f) {",
            new String[]{"低于百分之几(如30)"},
            new String[]{"30"},
            new int[]{0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "unit-has-item",
            "单位有物品",
            "if (e.unit.items != null && e.unit.items.has(Vars.content.item(\"{0}\"), {1})) {",
            new String[]{"物品(词典选)", "数量(如5)"},
            new String[]{"copper", "5"},
            new int[]{1, 0},
            1
         )
      );
      var0.add(new BlockLibrary.Block("unit-moving", "单位正在移动", "if (Mathf.len(e.unit.velX, e.unit.velY) > 0.1) {", new String[0], new String[0], new int[0], 1));
      var0.add(new BlockLibrary.Block("unit-is-player", "单位被玩家操控", "if (e.unit.isPlayer()) {", new String[0], new String[0], new int[0], 1));
      var0.add(
         new BlockLibrary.Block("build-hp-below", "方块生命低于", "if (e.build.health < {0}) {", new String[]{"低于多少(如50)"}, new String[]{"50"}, new int[]{0}, 2)
      );
      var0.add(
         new BlockLibrary.Block("build-hp-above", "方块生命高于", "if (e.build.health > {0}) {", new String[]{"高于多少(如500)"}, new String[]{"500"}, new int[]{0}, 2)
      );
      var0.add(new BlockLibrary.Block("build-team-player", "方块是己方", "if (e.build.team == Vars.player.team()) {", new String[0], new String[0], new int[0], 2));
      var0.add(
         new BlockLibrary.Block(
            "build-type-is", "方块类型是", "if (e.build.block.name == \"{0}\") {", new String[]{"方块类型(词典选)"}, new String[]{"wall1"}, new int[]{1}, 2
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "build-status-on", "方块处于某状态", "if (e.build.hasEffect(StatusEffects.{0})) {", new String[]{"状态名(词典选)"}, new String[]{"burning"}, new int[]{1}, 2
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "build-power-low",
            "方块电力不足",
            "if (e.build.power != null && e.build.power.graph.getPowerBalance() < 0) {",
            new String[0],
            new String[0],
            new int[0],
            2
         )
      );
      var0.add(new BlockLibrary.Block("build-working", "方块正在工作", "if (e.build.warmup > 0.5) {", new String[0], new String[0], new int[0], 2));
      var0.add(
         new BlockLibrary.Block(
            "build-has-item",
            "方块库存有物品",
            "if (e.build.items != null && e.build.items.has(Vars.content.item(\"{0}\"), {1})) {",
            new String[]{"物品(词典选)", "数量(如10)"},
            new String[]{"copper", "10"},
            new int[]{1, 0},
            2
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "build-has-liquid",
            "方块液体充足",
            "if (e.build.liquids != null && e.build.liquids.get(Vars.content.liquid(\"{0}\")) > {1}) {",
            new String[]{"液体(词典选)", "数量(如50)"},
            new String[]{"water", "50"},
            new int[]{1, 0},
            2
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "build-powered", "方块已通电", "if (e.build.power != null && e.build.power.status > 0.5) {", new String[0], new String[0], new int[0], 2
         )
      );
      var0.add(new BlockLibrary.Block("build-enabled", "方块启用中", "if (e.build.enabled) {", new String[0], new String[0], new int[0], 2));
      var0.add(new BlockLibrary.Block("always", "无条件(总是执行)", "if (true) {", new String[0], new String[0], new int[0], 0));
      var0.add(
         new BlockLibrary.Block("player-alive", "玩家在线", "if (Vars.player != null && Vars.player.unit() != null) {", new String[0], new String[0], new int[0], 0)
      );
      var0.add(
         new BlockLibrary.Block(
            "weather-is",
            "当前天气是",
            "if (Vars.content.weather(\"{0}\") != null && Vars.content.weather(\"{0}\").isActive()) {",
            new String[]{"天气(词典选)"},
            new String[]{"rain"},
            new int[]{1},
            0
         )
      );
      var0.add(
         new BlockLibrary.Block("world-time", "游戏时刻大于", "if (Vars.state.tick > {0}) {", new String[]{"时刻(帧,60≈1秒)"}, new String[]{"3600"}, new int[]{0}, 0)
      );
      var0.add(new BlockLibrary.Block("raw", "原始代码(条件)", "", new String[]{"代码行(原样输出)"}, new String[]{"// 输入任意代码"}, new int[]{2}, 0));
      return var0;
   }

   public static List<BlockLibrary.Block> actions() {
      ArrayList var0 = new ArrayList();
      var0.add(
         new BlockLibrary.Block(
            "spawn-unit", "在旁边生成单位", "Units.spawn(UnitTypes.{0}, e.unit.x, e.unit.y);", new String[]{"单位类型(词典选)"}, new String[]{"flare"}, new int[]{1}, 1
         )
      );
      var0.add(new BlockLibrary.Block("heal", "单位回血", "e.unit.health += {0};", new String[]{"回血数值(如50)"}, new String[]{"50"}, new int[]{0}, 1));
      var0.add(
         new BlockLibrary.Block(
            "apply-status",
            "给单位加状态",
            "e.unit.apply(StatusEffects.{0}, {1} * 60);",
            new String[]{"状态名(词典选)", "持续秒数(如5)"},
            new String[]{"burning", "5"},
            new int[]{1, 0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "shoot",
            "发射子弹(朝单位朝向)",
            "Call.createBullet(Bullets.{0}, e.unit.team, e.unit.x, e.unit.y, e.unit.rotation, 1f, 1f);",
            new String[]{"子弹类型(词典选)"},
            new String[]{"blasterLaser"},
            new int[]{1},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "shoot-angle",
            "发射子弹(指定角度)",
            "Call.createBullet(Bullets.{0}, e.unit.team, e.unit.x, e.unit.y, {1}, 1f, 1f);",
            new String[]{"子弹类型(词典选)", "角度(0=右,90=上)"},
            new String[]{"blasterLaser", "0"},
            new int[]{1, 0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "shoot-target",
            "向最近敌人射击",
            "let _t = Units.closestEnemy(e.unit.team, e.unit.x, e.unit.y, {1}, u => true); if (_t != null) Call.createBullet(Bullets.{0}, e.unit.team, e.unit.x, e.unit.y, e.unit.angleTo(_t), 1f, 1f);",
            new String[]{"子弹类型(词典选)", "搜索半径(像素,如200)"},
            new String[]{"blasterLaser", "200"},
            new int[]{1, 0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "teleport",
            "传送到坐标",
            "e.unit.setX({0} * Vars.tilesize); e.unit.setY({1} * Vars.tilesize);",
            new String[]{"X格", "Y格"},
            new String[]{"0", "0"},
            new int[]{0, 0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "move-to",
            "移动到坐标",
            "e.unit.moveTo({0} * Vars.tilesize, {1} * Vars.tilesize, 60);",
            new String[]{"目标X格", "目标Y格"},
            new String[]{"10", "10"},
            new int[]{0, 0},
            1
         )
      );
      var0.add(new BlockLibrary.Block("add-ammo", "补充弹药", "e.unit.ammo += {0};", new String[]{"补充量(如20)"}, new String[]{"20"}, new int[]{0}, 1));
      var0.add(
         new BlockLibrary.Block(
            "set-velocity",
            "设置移动速度",
            "e.unit.vel().set({0} * Vars.tilesize, {1} * Vars.tilesize);",
            new String[]{"X方向(正右/负左)", "Y方向(正上/负下)"},
            new String[]{"1", "0"},
            new int[]{0, 0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "freeze", "定身单位", "e.unit.apply(StatusEffects.unmoving, {0} * 60);", new String[]{"定身秒数(如3)"}, new String[]{"3"}, new int[]{0}, 1
         )
      );
      var0.add(
         new BlockLibrary.Block("play-sound", "播放音效", "e.unit.playSound(Sounds.{0});", new String[]{"音效名(词典选)"}, new String[]{"shootLaser"}, new int[]{1}, 1)
      );
      var0.add(new BlockLibrary.Block("kill", "杀死单位", "e.unit.kill();", new String[0], new String[0], new int[0], 1));
      var0.add(new BlockLibrary.Block("speed", "设置速度倍率", "e.unit.speedMultiplier = {0};", new String[]{"倍率(1=正常,2=两倍)"}, new String[]{"2"}, new int[]{0}, 1));
      var0.add(new BlockLibrary.Block("clone", "在旁边复制单位", "Units.spawn(e.unit.type, e.unit.x + 8, e.unit.y);", new String[0], new String[0], new int[0], 1));
      var0.add(
         new BlockLibrary.Block(
            "unit-add-item",
            "给单位加物品",
            "if (e.unit.items != null) e.unit.items.add(Vars.content.item(\"{0}\"), {1});",
            new String[]{"物品(词典选)", "数量(如10)"},
            new String[]{"copper", "10"},
            new int[]{1, 0},
            1
         )
      );
      var0.add(
         new BlockLibrary.Block("unit-clear-items", "清空单位库存", "if (e.unit.items != null) e.unit.items.clear();", new String[0], new String[0], new int[0], 1)
      );
      var0.add(new BlockLibrary.Block("unit-unapply", "清除单位所有状态", "e.unit.unapplyAll();", new String[0], new String[0], new int[0], 1));
      var0.add(
         new BlockLibrary.Block(
            "unit-heal-percent", "回复百分比生命", "e.unit.heal({0} / 100f * e.unit.maxHealth);", new String[]{"回复百分之几(如50)"}, new String[]{"50"}, new int[]{0}, 1
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "unit-move-player", "单位移动到玩家", "e.unit.moveTo(Vars.player.x(), Vars.player.y(), 60);", new String[0], new String[0], new int[0], 1
         )
      );
      var0.add(new BlockLibrary.Block("build-heal", "方块回血", "e.build.health += {0};", new String[]{"回血数值(如100)"}, new String[]{"100"}, new int[]{0}, 2));
      var0.add(
         new BlockLibrary.Block(
            "build-apply-status",
            "给方块加状态",
            "e.build.apply(StatusEffects.{0}, {1} * 60);",
            new String[]{"状态名(词典选)", "持续秒数(如5)"},
            new String[]{"burning", "5"},
            new int[]{1, 0},
            2
         )
      );
      var0.add(new BlockLibrary.Block("build-destroy", "摧毁方块", "e.build.kill();", new String[0], new String[0], new int[0], 2));
      var0.add(
         new BlockLibrary.Block(
            "build-change", "换成另一种方块", "e.build.tile.setBlock(Vars.content.block(\"{0}\"));", new String[]{"方块类型(词典选)"}, new String[]{"wall1"}, new int[]{1}, 2
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "build-add-item",
            "给方块库存加物品",
            "if (e.build.items != null) e.build.items.add(Vars.content.item(\"{0}\"), {1});",
            new String[]{"物品名(词典选)", "数量(如10)"},
            new String[]{"copper", "10"},
            new int[]{1, 0},
            2
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "build-add-liquid",
            "给方块加液体",
            "if (e.build.liquids != null) e.build.liquids.add(Vars.content.liquid(\"{0}\"), {1});",
            new String[]{"液体(词典选)", "数量(如50)"},
            new String[]{"water", "50"},
            new int[]{1, 0},
            2
         )
      );
      var0.add(new BlockLibrary.Block("build-toggle", "切换方块启用/停止", "e.build.enabled = !e.build.enabled;", new String[0], new String[0], new int[0], 2));
      var0.add(
         new BlockLibrary.Block("build-clear-items", "清空方块库存", "if (e.build.items != null) e.build.items.clear();", new String[0], new String[0], new int[0], 2)
      );
      var0.add(new BlockLibrary.Block("build-set-team", "方块改为己方", "e.build.team = Vars.player.team();", new String[0], new String[0], new int[0], 2));
      var0.add(new BlockLibrary.Block("show-info", "显示消息", "Vars.ui.showInfo(\"{0}\");", new String[]{"消息文本"}, new String[]{"你好！"}, new int[]{2}, 0));
      var0.add(
         new BlockLibrary.Block(
            "spawn-at",
            "在坐标生成单位",
            "Units.spawn(UnitTypes.{0}, {1} * Vars.tilesize, {2} * Vars.tilesize);",
            new String[]{"单位类型(词典选)", "X格", "Y格"},
            new String[]{"flare", "10", "10"},
            new int[]{1, 0, 0},
            0
         )
      );
      var0.add(new BlockLibrary.Block("print-log", "调试输出", "print(\"{0}\");", new String[]{"输出文本"}, new String[]{"触发！"}, new int[]{2}, 0));
      var0.add(
         new BlockLibrary.Block(
            "weather-change",
            "设置当前天气",
            "if (Vars.content.weather(\"{0}\") != null && !Vars.content.weather(\"{0}\").isActive()) Vars.content.weather(\"{0}\").create();",
            new String[]{"天气(词典选)"},
            new String[]{"rain"},
            new int[]{1},
            0
         )
      );
      var0.add(new BlockLibrary.Block("weather-clear", "清除当前天气", "Groups.weather.clear();", new String[0], new String[0], new int[0], 0));
      var0.add(
         new BlockLibrary.Block(
            "player-apply-status",
            "给玩家加状态",
            "if (Vars.player != null && Vars.player.unit() != null) Vars.player.unit().apply(StatusEffects.{0}, {1} * 60);",
            new String[]{"状态名(词典选)", "持续秒数(如5)"},
            new String[]{"burning", "5"},
            new int[]{1, 0},
            0
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "player-heal",
            "玩家回血",
            "if (Vars.player != null && Vars.player.unit() != null) Vars.player.unit().heal({0});",
            new String[]{"回血数值(如50)"},
            new String[]{"50"},
            new int[]{0},
            0
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "player-add-item",
            "给玩家加物品",
            "if (Vars.player != null && Vars.player.unit() != null && Vars.player.unit().items != null) Vars.player.unit().items.add(Vars.content.item(\"{0}\"), {1});",
            new String[]{"物品(词典选)", "数量(如10)"},
            new String[]{"copper", "10"},
            new int[]{1, 0},
            0
         )
      );
      var0.add(
         new BlockLibrary.Block(
            "give-core-item",
            "给核心(基地)加物品",
            "if (Vars.player != null && Vars.player.team() != null) Vars.player.team().core().items.add(Vars.content.item(\"{0}\"), {1});",
            new String[]{"物品(词典选)", "数量(如100)"},
            new String[]{"copper", "100"},
            new int[]{1, 0},
            0
         )
      );
      var0.add(new BlockLibrary.Block("raw", "原始代码(动作)", "", new String[]{"代码行(原样输出)"}, new String[]{"// 输入任意代码"}, new int[]{2}, 0));
      return var0;
   }

   public static BlockLibrary.Block find(List<BlockLibrary.Block> var0, String var1) {
      for (BlockLibrary.Block var3 : var0) {
         if (var3.id.equals(var1)) {
            return var3;
         }
      }

      return null;
   }

   public static boolean ctxCompatible(int var0, int var1) {
      return var0 == 0 || var0 == var1;
   }

   public static String fill(BlockLibrary.Block var0, String[] var1) {
      String var2 = var0.code;

      for (int var3 = 0; var3 < var1.length; var3++) {
         String var4 = var1[var3] != null && !var1[var3].isEmpty() ? var1[var3] : var0.paramDefaults[var3];
         var2 = var2.replace("{" + var3 + "}", var4);
      }

      return var2;
   }

   public static String nameKind(BlockLibrary.Block var0, int var1) {
      if (var0 != null && var1 < var0.paramCount() && var0.isName(var1)) {
         String var2 = var0.id;
         switch (var2) {
            case "unit-type-is":
               return "unit";
            case "build-type-is":
            case "build-change":
               return "block";
            case "unit-has-item":
            case "build-has-item":
            case "unit-add-item":
            case "build-add-item":
            case "player-add-item":
            case "give-core-item":
               return "item";
            case "build-has-liquid":
            case "build-add-liquid":
               return "liquid";
            case "weather-is":
            case "weather-change":
               return "weather";
            case "status-on":
            case "build-status-on":
            case "apply-status":
            case "build-apply-status":
            case "player-apply-status":
               return "status";
            case "shoot":
            case "shoot-angle":
            case "shoot-target":
               return "bullet";
            case "play-sound":
               return "sound";
            case "spawn-unit":
            case "spawn-at":
               return "unittype";
            default:
               return null;
         }
      } else {
         return null;
      }
   }

   public static class Block {
      public final String id;
      public final String name;
      public final String code;
      public final String[] paramNames;
      public final String[] paramDefaults;
      public final int[] paramKinds;
      public final int ctx;

      Block(String var1, String var2, String var3, String[] var4, String[] var5, int[] var6, int var7) {
         this.id = var1;
         this.name = var2;
         this.code = var3;
         this.paramNames = var4;
         this.paramDefaults = var5;
         this.paramKinds = var6;
         this.ctx = var7;
      }

      public int paramCount() {
         return this.paramNames.length;
      }

      public boolean isNumeric(int var1) {
         return this.paramKinds[var1] == 0;
      }

      public boolean isName(int var1) {
         return this.paramKinds[var1] == 1;
      }
   }
}
