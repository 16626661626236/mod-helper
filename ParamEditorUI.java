package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Batch;
import arc.graphics.g2d.Draw;
import arc.scene.style.Drawable;
import arc.scene.ui.CheckBox;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextArea;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonValue.ValueType;
import arc.util.serialization.JsonWriter.OutputType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import mindustry.Vars;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;

public class ParamEditorUI {
   /** 11/8：炮塔顶层武器参数（原版 Turret 系字段）——分贴图武器（每层「是否成为武器」）已全权管理，
    *  参数编辑器不再重复显示；数据仍保留在 json 里作「留空=跟随炮塔」的回退默认，需要时可用「完整编辑」改。 */
   static final java.util.Set<String> TURRET_WEAPON_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
      "range", "minRange", "reload", "inaccuracy", "recoil", "recoils", "recoilTime", "recoilPow",
      "shake", "shootCone", "shootSound", "shootSoundVolume", "shootX", "shootY", "xRand",
      "targetAir", "targetGround", "targetFlying", "targetInterval", "rotateSpeed",
      "maxAmmo", "ammoPerShot", "velocityRnd", "predictTarget", "alwaysShooting", "noAttack",
      "shootWarmupSpeed", "minWarmup", "cooldownTime", "aimChangeSpeed", "rotationLimit",
      "baseRotation", "alternate", "shootEffect", "smokeEffect", "hitEffect", "despawnEffect",
      "ejectEffect", "ammoUseEffect", "heatColor"));

   /**
    * 12/4：炮塔「探测范围」+「固定射程」四个字段 —— 由本页【炮塔探测范围】区统一渲染
    * （位置：护甲之后、射击模式之前），通用字段循环里跳过，避免同一字段出现两条。
    */
   static final java.util.Set<String> TURRET_DETECT_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
      "detectRange", "detectRangeByAmmo", "fixAmmoRange", "fixAmmoRangeEnabled"));

   // ==========================================================================================
   // 11/8：矿物 / 加成方块 / 单位制造厂 三段专属参数
   //   这三类方块原来全靠「通用字段循环」渲染：同类字段散落、缺字段的还要靠下方补丁区补，
   //   结果就是用户说的「矿物没有等级 / 加成三段被截断 / 制造厂不能升级」。
   //   现在改成【按类型专门分区】：字段一次列全、顺序固定、全部由同一个「保存」落盘。
   // ==========================================================================================

   /** 矿物（OreBlock）专属字段：由【矿物参数】区统一渲染，通用循环里跳过（避免重复/“复杂值”）。 */
   static final java.util.Set<String> ORE_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
      "itemDrop", "variants", "oreScale", "oreThreshold", "oreDefault", "wallOre", "playerUnmineable"));

   /** 三效合一加成方块的 type：工具自带类，护盾+治愈+加速由同一个建筑同时执行。 */
   static final String TRIPLE_BUFF_TYPE = "newtest.TripleBuffProjector";

   static boolean isTripleBuff(String var0) {
      return var0 != null && var0.contains("TripleBuffProjector");
   }

   /** 三种效果的字段全集：三合一块里三段全部保留、同时生效，一个都不能被清理。 */
   static final java.util.Set<String> BUFF_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
      "radius", "sides", "shieldHealth", "shieldRotation", "cooldownNormal", "cooldownLiquid",
      "cooldownBrokenBase", "coolantConsumption", "consumeCoolant", "phaseUseTime", "phaseRadiusBoost",
      "phaseShieldBoost", "crashDamageMultiplier", "healPercent", "phaseBoost", "phaseRangeBoost",
      "reload", "range",
      "speedBoost", "speedBoostPhase", "useTime", "hasBoost",
      "enableShield", "enableMend", "enableOverdrive",
      // 11/18 场域：形状/旋转/状态这些由「贴图音频编辑」的场域区维护，参数区只显示开关；
      // 归到加成字段全集里，通用字段区不再重复列出，切类型时也不会被当成陌生字段清掉。
      "fieldShape", "fieldSides", "fieldRotation", "useShieldRotation",
      "enableField", "enableStatus", "fieldStatus", "fieldStatusDuration", "fieldStatusTarget"));

   /** 单位制造厂 / 重构机专属字段（plans 已单独跳过）。 */
   static final java.util.Set<String> FACTORY_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
      "upgrades", "constructTime"));

   /** UnitFactory 专属字段 / Reconstructor 专属字段：切类型时按这两个集合搬运（见 syncFactoryKeys）。 */
   static final java.util.Set<String> UNITFACTORY_KEYS = new java.util.HashSet<>(java.util.Arrays.asList("plans"));
   static final java.util.Set<String> RECONSTRUCTOR_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
      "constructTime", "upgrades"));

   /** 提示条：headless 环境（测试/打包机）里 Vars.ui 为 null，不能直接调，否则整段逻辑被 NPE 打断。 */
   static void toast(String var0, float var1) {
      try {
         if (Vars.ui != null) {
            Vars.ui.showInfoToast(var0, var1);
         }
      } catch (Throwable ignored) {
      }
   }

   /** 11/18：本页各区块帮助文案的累计缓冲（每次打开参数页清零，全页只留一个「? 帮助」入口）。 */
   private static StringBuilder helpBuf;

   /** 小标题 */
   private static void sectionHeader(Table var0, String var1) {
      var0.add("[accent]" + var1 + "[/]").left().padTop(10.0F);
      var0.row();
   }

   /** 11/14 用户要求：灰色说明文字不再铺在正文里，统一收进「帮助」按钮（点开才显示，长文可滚动）。 */
   private static void sectionHint(Table var0, String var1) {
      helpButton(var0, var1);
   }

   /**
    * 11/18 用户要求：本页各区块的「? 帮助」合并成一个。
    * 这里不再生成按钮，只把文案按区块顺序累计进 helpBuf（版面照旧换行，布局不变），
    * 页面顶部那一个「? 帮助」点开就是全部说明。
    */
   private static void helpButton(Table var0, String var1) {
      collectHelp(var1);
      var0.row();
   }

   private static void collectHelp(String var0) {
      String var1 = var0 == null ? "" : var0.trim();
      if (var1.isEmpty()) {
         return;
      }
      if (helpBuf == null) {
         helpBuf = new StringBuilder();
      }
      if (helpBuf.length() > 0) {
         helpBuf.append("\n\n");
      }
      helpBuf.append(var1);
   }

   /** 合并后的帮助全文（各区块说明按渲染顺序拼接）。 */
   private static String helpTextAll() {
      if (helpBuf == null || helpBuf.length() == 0) {
         return "本页暂无说明。";
      }
      return "【本页参数说明（按区块顺序）】\n\n" + helpBuf;
   }

   /** 帮助弹窗（标题取文案开头，正文保留颜色标签；maxHeight 内可滚动，超长也不会撑破屏幕）。 */
   static void showHelp(String var0) {
      String var1 = var0 == null ? "" : var0;
      String var2 = var1.replace("[/]", "").replace("[lightgray]", "").replace("[accent]", "").replace("[scarlet]", "");
      if (var2.length() > 24) {
         var2 = var2.substring(0, 24) + "…";
      }
      try {
         BaseDialog var3 = new BaseDialog("帮助 · " + var2);
         var3.setFillParent(false);
         Table var4 = var3.cont;
         var4.defaults().pad(6.0F);
         Label var5 = new Label(var1);
         var5.setWrap(true);
         ScrollPane var6 = new ScrollPane(var5);
         var6.setScrollingDisabled(true, false);
         var4.add(var6).width(UIUtil.fitW(780.0F)).height(UIUtil.fitH(430.0F)).grow();
         var4.row();
         B.button(var4, "关闭", "Close", var3::hide, 140.0F, 44.0F);
         var3.show();
      } catch (Throwable var7) {
         toast(var1, 6.0F);
      }
   }

   /** 数字框右侧的单位标签（浅灰，不占按钮位）。 */
   private static Label unitLabel(String var0) {
      Label var1 = new Label(var0);
      var1.setColor(Color.lightGray);
      return var1;
   }

   /**
    * 把引擎口径实时折算到数字框右侧。
    * 引擎事实（反编译实证）：ConsumeLiquid/ConsumePower 的 amount/usage 以及 PowerGenerator 的 powerProduction
    * 在 stats 里都是「×60 显示成每秒」⇒ json 里填的是「每 tick 量」，每秒 = 值 × 60。
    * factor 传 60 即按此折算；传 0 表示不折算（只显示静态单位）。
    */
   private static void bindRate(TextField var0, Label var1, float var2, String var3) {
      Runnable var4 = () -> {
         String var5 = var0.getText().trim();
         if (var5.isEmpty()) {
            var1.setText("");
            return;
         }
         // power 允许写 false（ConsumePower 布尔写法=不需要电），别把它当数字报错
         if (var5.equalsIgnoreCase("false")) {
            var1.setText("（不耗电）");
            return;
         }
         if (var5.equalsIgnoreCase("true")) {
            var1.setText("（按满功率耗电）");
            return;
         }
         try {
            float var6 = Float.parseFloat(var5);
            var1.setText("= " + fmtNum(var6 * var2) + var3);
         } catch (Exception var7) {
            var1.setText("[scarlet]不是数字[/]");
         }
      };
      var0.changed(var4);
      var4.run();
   }

   private static String fmtNum(float var0) {
      if (Math.abs(var0 - Math.round(var0)) < 0.001F) {
         return String.valueOf((long)Math.round(var0));
      }
      return String.format(java.util.Locale.US, "%.2f", var0);
   }

   /** 写数值字段（小数）：空文本=删掉该键；有键就地改值（保持键顺序，不打乱 json）。 */
   private static void setNodeNumber(JsonValue var0, String var1, String var2) {
      String var3 = var2 == null ? "" : var2.trim();
      JsonValue var4 = var0.get(var1);
      if (var3.isEmpty()) {
         if (var4 != null) {
            var0.remove(var1);
         }
         return;
      }
      try {
         double var5 = (double)Float.parseFloat(var3);
         if (var4 != null) {
            var4.set(var5, var1);
         } else {
            var0.addChild(var1, new JsonValue(var5));
         }
      } catch (Exception ignored) {
      }
   }

   /**
    * 一行「中文名 + 英文字段 + 输入框」，写进 var1（FieldEdit 列表），由「保存」按原类型落盘。
    * 值从 json 现读：没有这个字段就留空（保存时空值=不写该字段）。
    */
   private static TextField fieldRow(Table var0, List<ParamEditorUI.FieldEdit> var1, JsonValue var2, String var3, String var4) {
      ParamEditorUI.FieldEdit var5 = new ParamEditorUI.FieldEdit();
      var5.name = var3;
      JsonValue var6 = var2.get(var3);
      if (var6 != null) {
         var5.isBool = var6.isBoolean();
         var5.isLong = var6.isLong();
         var5.isDouble = var6.isDouble();
      } else {
         var5.isDouble = true;   // 新填的数值默认按小数写
      }
      var5.tf = new TextField(var6 == null ? "" : var6.asString());
      var5.tf.setMaxLength(24);
      Table var7 = new Table();
      var7.left();
      var7.add(var4 + "  " + var3).left().padRight(6.0F);
      var7.add(var5.tf).width(150.0F).height(34.0F);
      var0.add(var7).left().padBottom(2.0F);
      var0.row();
      var1.add(var5);
      return var5.tf;
   }

   /** 一行布尔开关（✔/✘ 按钮，点击即切换；值仍写进 FieldEdit，由「保存」落盘）。 */
   private static void boolRow(Table var0, List<ParamEditorUI.FieldEdit> var1, JsonValue var2, String var3, String var4) {
      ParamEditorUI.FieldEdit var5 = new ParamEditorUI.FieldEdit();
      var5.name = var3;
      var5.isBool = true;
      boolean var6 = var2.getBoolean(var3, false);
      var5.tf = new TextField(String.valueOf(var6));
      boolean[] var7 = new boolean[]{var6};
      TextButton var8 = new TextButton(var6 ? "✔ 开" : "✘ 关", Styles.flatt);
      var8.changed(() -> {
         var7[0] = !var7[0];
         var8.setText(var7[0] ? "✔ 开" : "✘ 关");
         var5.tf.setText(String.valueOf(var7[0]));
      });
      Table var9 = new Table();
      var9.left();
      var9.add(var4 + "  " + var3).left().padRight(6.0F);
      var9.add(var8).size(96.0F, 34.0F);
      var0.add(var9).left().padBottom(2.0F);
      var0.row();
      var1.add(var5);
   }

   /**
    * 12/4：探测范围两行只对「会走本 Mod 炮塔运行时类」的文件显示
    * （TurretBarrel / TurretPowerBarrel / TurretLaserBarrel）。
    * 原生 ItemTurret 等类没有 detectRange/detectRangeByAmmo 字段，显示了也是死字段（引擎静默忽略），
    * 所以按「保存/打包时会不会切成运行时类」判定，与 ContentPreviewUI 的路由条件同口径。
    * 锚点：两行插在文件里最先出现的武器键之前（模板里 range 紧跟 armor ⇒ 视觉上就在护甲之下、射击模式之上）。
    */
   static boolean isTurretDetectAnchor(String var0) {
      return "range".equals(var0) || "shoot".equals(var0)
         || "ammoTypes".equals(var0) || "ammoTableBullets".equals(var0);
   }

   static boolean turretDetectSupported(JsonValue var0) {
      if (var0 == null) return false;
      String var1 = var0.getString("animBaseType", "");
      String var2 = (var1 == null || var1.isEmpty()) ? var0.getString("type", "") : var1;
      if (var2 == null) return false;
      String var3 = var2.toLowerCase();
      if (var3.contains("turretbarrel") || var3.contains("turretpowerbarrel")
         || var3.contains("turretlaserbarrel")) {
         return true;
      }
      if (!(var3.contains("itemturret") || var3.contains("powerturret") || var3.contains("laserturret"))) {
         return false;
      }
      // 有分贴图 / 层武器 / 弹药表（弹药表 = ammoTableBullets）的炮塔保存时会被切成运行时类
      // （见 ContentPreviewUI 保存链），才有这两个字段；只有 ammoTypes 的普通物品弹药炮塔仍是原生 ItemTurret，不显示。
      return var0.has("animSpec") || var0.has("texLayers") || var0.has("ammoTableBullets");
   }

   /**
    * 12/4【炮塔探测范围 + 固定射程】四行：
    *   探测范围 detectRange / 探测范围=当前弹药最大射程 detectRangeByAmmo
    *   固定射程 fixAmmoRange / 是否固定所有弹药射程 fixAmmoRangeEnabled
    * 运行时读取口径三条链一致：TurretBarrel / TurretPowerBarrel / TurretLaserBarrel。
    */
   private static void renderTurretDetectSection(Table var0, JsonValue var1,
                                                 List<ParamEditorUI.FieldEdit> var2, String var3) {
      fieldRow(var0, var2, var1, "detectRange", "探测范围(世界单位，0=关)");
      boolRow(var0, var2, var1, "detectRangeByAmmo", "探测范围=当前弹药最大射程");
      fieldRow(var0, var2, var1, "fixAmmoRange", "固定射程(世界单位，0=关)");
      boolRow(var0, var2, var1, "fixAmmoRangeEnabled", "是否固定所有弹药射程");
      helpButton(var0,
         "【炮塔探测范围】原版「射程」一个字段同时管两件事：找谁打 + 打不打得到。本工具炮塔是多弹药多射程，"
            + "顶层 range 已不在参数页显示，所以把这两件事拆开："
            + "detectRange = 以炮塔为圆心、该值为半径（世界单位，1 格 = 8）的索敌半径 —— 范围内敌方单位/建筑会被识别"
            + "（炮塔会转向、瞄准），范围外看不见；填 0 = 关闭，回到原版「用射程索敌」。"
            + "detectRangeByAmmo 开关（探测范围=当前弹药最大射程）= 忽略 detectRange，探测半径直接跟「此刻真能打出去的弹药」走："
            + "主弹药池里还装着的那几种（打光了就不算）+ 各门武器此刻手里的弹（自带子弹／绑定的物品弹种／绑定的液体弹／"
            + "本门弹药表现在挑中的那一行）+ 不耗资源的免费弹，取其中射程最远的一颗（哪门自己填了射程就按它算）。"
            + "换弹、某种弹药打光、某行资源断了，探测半径当场跟着变——不是「配置里配过的最远那颗」。"
            + "（只按弹药够不够算，不看电/热；那是供能，不是弹药。）"
            + "识别之后的「命中条件」由每门武器自己的弹药射程判：目标在探测范围内但超出这门弹药能飞的距离时，"
            + "炮塔只识别不射击；同一座炮塔多门武器各有各的射程，够得到的门照打、够不到的门不打（也不会白扣资源）。"
            + "【固定射程】fixAmmoRange = 把这座炮塔「所有弹药」的最终射程统一改写成这个值（世界单位，1 格 = 8）；"
            + "fixAmmoRangeEnabled 开关（是否固定所有弹药射程）= 只有在它打开、且固定射程 > 0 时才生效（填 0 视为没填）。"
            + "生效后优先级从高到低：① 炮塔固定射程 → ② 弹药数据在炮塔处的进一步更新（原版 range() = 顶层 range + 当前弹药 rangeChange；"
            + "以及每门武器自己填的射程超控）→ ③ 弹药自身射程。也就是说固定射程压过下面两项，不会再被弹药数据二次改动。"
            + "兼容性（不同弹药的「射程」意义不一样，这里分开处理）："
            + "① 普通飞行弹 = 按 speed×lifetime（含 drag）反算寿命，让弹药真的飞到固定射程——只在这一发创建时临时改、立即还原，"
            + "不改全局共享的弹种对象，别的炮塔/别的弹种不受影响；"
            + "② 召唤/撤回单位弹 = 射程由那个单位自己的寿命×速度决定，炮塔侧只改判定，不硬改单位数据；"
            + "③ 静止光束（speed≈0 的持续光柱）= 显示长度由弹药自身定义，炮塔侧只改「判定能打到多远」，不动光束长度；"
            + "④ 带 rangeOverride 的弹种同样被固定值统一接管。"
            + "与探测范围的关系：固定射程生效时「探测范围=当前弹药最大射程」得到的就是这个固定值；"
            + "若探测范围单独填了更大的值，炮塔会在探测范围内识别，但只在固定射程内开火。两项都关 = 原版行为逐字不变。");
   }

   /** 「名字 + 选择」按钮行的通用外壳：第一个参数是回调（点中后写入 TextField）。 */
   private static void pickButton(Table var0, String var1, String var2, String var3, java.util.function.Consumer<String> var4) {
      B.button(var0, var1, var2, () -> pickContentName(var3, var4), 96.0F, 34.0F).padRight(4.0F);
   }

   /**
    * 内容名字选择器：列出【原版内容】+【本工程 content/&lt;sub&gt;/*.json 的名字】。
    * 只回名字字符串，不动任何字段 —— 由调用方写进输入框。
    */
   static void pickContentName(String var0, java.util.function.Consumer<String> var1) {
      BaseDialog var2 = new BaseDialog("选择 " + var0);
      Table var3 = var2.cont;
      TextField var4 = new TextField("");
      var4.setMessageText("搜索名字（中/英文都可）...");
      var3.add(var4).width(UIUtil.fitW(420.0F)).padBottom(4.0F);
      var3.row();
      Table var5 = new Table();
      ScrollPane var6 = new ScrollPane(var5);
      var6.setScrollingDisabled(false, false);
      var3.add(var6).width(UIUtil.fitW(460.0F)).height(UIUtil.fitH(340.0F));
      var3.row();
      var2.addCloseButton();
      Runnable[] var7 = new Runnable[1];
      var7[0] = () -> {
         var5.clear();
         String var8 = var4.getText().trim().toLowerCase();
         int var9 = 0;

         // 原版内容
         try {
            if ("units".equals(var0)) {
               for (mindustry.type.UnitType var10 : Vars.content.units()) {
                  // 11/29 显名：本工程已加载进 Vars.content 的单位也按显名显示（原版/其它 Mod 仍是 localizedName）
                  String varDisp = ContentNames.displayByEngineName(modStateRef, "content/units", var10.name);
                  if (varDisp == null) varDisp = var10.localizedName;
                  if (var9++ < 2000 && matchName(var8, var10.name, varDisp)) {
                     addPickRow(var5, var10.name, varDisp, var1, var2);
                  }
               }
            } else if ("items".equals(var0)) {
               for (mindustry.type.Item var11 : Vars.content.items()) {
                  String varDisp = ContentNames.displayByEngineName(modStateRef, "content/items", var11.name);
                  if (varDisp == null) varDisp = var11.localizedName;
                  if (var9++ < 2000 && matchName(var8, var11.name, varDisp)) {
                     addPickRow(var5, var11.name, varDisp, var1, var2);
                  }
               }
            } else if (var0.startsWith("liquid") || var0.startsWith("gas")) {
               // 11/14：液体 / 气体都走引擎的 Liquid（Liquid.gas 区分），
               // "liquid"/"gases" 只列非气体，"gas"/"gases" 只列气体，"liquids" 全列。
               boolean varGasOnly = var0.startsWith("gas");
               boolean varLiquidOnly = var0.startsWith("liquid");
               for (mindustry.type.Liquid var11 : Vars.content.liquids()) {
                  boolean varIsGas = var11.gas;
                  if (varGasOnly && !varIsGas) {
                     continue;
                  }
                  if (varLiquidOnly && varIsGas) {
                     continue;
                  }
                  if (var9++ < 2000 && matchName(var8, var11.name, var11.localizedName)) {
                     String varDisp = ContentNames.displayByEngineName(modStateRef, "content/liquids", var11.name);
                     addPickRow(var5, var11.name, (varIsGas ? "[lightgray]（气体）[/] " : "") + (varDisp == null ? var11.localizedName : varDisp), var1, var2);
                  }
               }
            }
         } catch (Throwable ignored) {
         }

         // 本工程内容（还没打包进游戏，所以 Vars.content 里没有，只能读文件）
         try {
            if (modStateRef != null) {
               // 11/14：液体/气体的工程内容都在 content/liquids 下，选择器分类名不是实际目录名。
               String varSub = var0;
               if (var0.startsWith("liquid") || var0.startsWith("gas")) {
                  varSub = "liquids";
               }
               Path var12 = ModManager.projectRoot(modStateRef).resolve("content").resolve(varSub);
               if (Files.isDirectory(var12)) {
                  try (java.util.stream.Stream<Path> var13 = Files.list(var12)) {
                     for (Path var14 : (Iterable<Path>) var13::iterator) {
                        String var15 = var14.getFileName().toString();
                        if (!var15.endsWith(".json")) {
                           continue;
                        }
                        // 11/18：原版物品改色生成的 patch（无 type）不是本工程的新内容，列表里不再重复出现
                        if (isVanillaPatch(var14)) {
                           continue;
                        }
                        String var16 = var15.substring(0, var15.length() - 5);
                        String var17 = "";
                        try {
                           JsonValue var18 = new JsonReader().parse(Files.readString(var14, StandardCharsets.UTF_8));
                           if (var18 != null) {
                              var17 = var18.getString("name", "");
                           }
                        } catch (Throwable ignored) {
                        }
                        if (!var17.isEmpty()) {
                           var16 = var17;
                        }
                        // 11/29 显名：选择行也用显名显示（回填给输入框的仍是内名 var16）
                        String varDisp = ContentNames.display(modStateRef, var14);
                        if (matchName(var8, var16, varDisp)) {
                           addPickRow(var5, var16, "[工程] " + varDisp, var1, var2);
                        }
                     }
                  }
               }
            }
         } catch (Throwable ignored) {
         }

         if (var5.getChildren().isEmpty()) {
            var5.add("[lightgray]（没有匹配项）[/]").left();
         }
      };
      var4.changed(() -> var7[0].run());
      var2.show();
      var7[0].run();
   }

   /** 选择器里的一行：点击=回名字并关窗 */
   private static void addPickRow(Table var0, String var1, String var2, java.util.function.Consumer<String> var3, BaseDialog var4) {
      String var5 = var2 == null || var2.isEmpty() ? var1 : var1 + "   " + var2;
      var0.button(var5, Styles.flatt, () -> {
         var3.accept(var1);
         var4.hide();
      }).growX().height(36.0F).left().padBottom(1.0F);
      var0.row();
   }

   private static boolean matchName(String var0, String var1, String var2) {
      if (var0.isEmpty()) {
         return true;
      }
      return (var1 != null && var1.toLowerCase().contains(var0)) || (var2 != null && var2.toLowerCase().contains(var0));
   }

   /** 选择器需要工程根目录（静态引用，进选择器前赋值）。 */
   static ModState modStateRef;

   // ---------------------------- 显示名称（11/17） ----------------------------
   /*
    * 引擎事实（javap 实证，Mindustry.jar）：
    *   · ContentParser.readBundle(ctype, 文件名, json)：把 json 里的 "name" 当作「显示名兜底」，
    *     写进 bundle 键 <ctype>.<内容id>.name；随后 json.remove("name")，不参与字段解析。
    *   · UnlockableContent.load()：localizedName = Core.bundle.get(<ctype>.<内容id>.name, 内容id)。
    *   · 内容 id = mod名 + "-" + json 文件名（不含扩展名）—— 与 json 里的 name 无关。
    *   · bundle 里已存在该键时，readBundle 不再用 json name 覆盖（Core.bundle.has 判据）。
    *   ⇒ 「显示名称」落 工程 bundles/bundle.properties 的 <ctype>.<id>.name = 显示名，
    *     优先级高于 json name，且内名(id)=文件名 保持不变，改名/换贴图/重打包都不影响。
    *   探针实测（simmods 副本注入 bundle）：block.111111111-111111111-conduit.name=测试管道显示名
    *     → conduit 的 localizedName 由 "111111111-conduit" 变为 "测试管道显示名"；unit 同。
    */
   private static TextField dispNameField;
   private static Path dispNameJson;

   /** content 子目录名 → 引擎 ContentType 名（bundle 键前缀）；不是 content/<子目录>/ 下的内容文件返回 null。 */
   static String contentTypeOf(Path json) {
      try {
         Path proot = projectRootOf(json);
         if (proot == null || json.getParent() == null) return null;
         Path contentDir = proot.resolve("content");
         Path sub = json.getParent();
         if (sub.getParent() == null || !sub.getParent().equals(contentDir)) return null;
         String name = sub.getFileName().toString();
         if ("blocks".equals(name)) return "block";
         if ("units".equals(name)) return "unit";
         if ("items".equals(name)) return "item";
         if ("liquids".equals(name)) return "liquid";
         if ("status".equals(name)) return "status";
         if ("weather".equals(name)) return "weather";
      } catch (Throwable ignored) {
      }
      return null;
   }

   /**
    * 引擎内容 id：mod名 + "-" + 文件名（不含扩展名）。
    * 文件名先按 ModMaker.sanitizeContentNames 的同一套规则清洗（打包时非法字符会被改成 '-'），
    * 保证键与「打包后引擎实际用的 id」一致，而不是与编辑时的临时文件名一致。
    */
   static String engineContentId(ModState st, Path json) {
      String fileName = json.getFileName().toString();
      String stem = fileName.replaceFirst("\\.[^.]+$", "");
      String safe = stem.replaceAll("[^A-Za-z0-9_-]+", "-").replaceAll("-+", "-").replaceAll("^-|-$", "");
      if (safe.isEmpty()) safe = "content" + Math.abs(fileName.hashCode()) % 1000;
      String mod = st == null || st.name == null ? "" : st.name.trim();
      return mod.isEmpty() ? safe : mod + "-" + safe;
   }

   /** 工程的本地化文件：<工程根>/bundles/bundle.properties（打包时整树进 jar，引擎加载的就是它）。 */
   static Path bundleFileOf(Path projectRoot) {
      return projectRoot.resolve("bundles").resolve("bundle.properties");
   }

   /** 读 bundle.properties 里某个键的值；键不存在返回 null。 */
   static String readBundleValue(Path file, String key) {
      try {
         if (!Files.isRegularFile(file)) return null;
         for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#") || t.startsWith("!")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            if (line.substring(0, eq).trim().equals(key)) return line.substring(eq + 1).trim();
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /**
    * 写入/删除 bundle.properties 的一个键。value 为空 = 删除该键（显示名回退到 json name / 内容 id）。
    * 保留文件里其它行、注释与顺序；同名残留键一并删掉（只留一条），避免重复键遮蔽。
    */
   static void writeBundleValue(Path file, String key, String value) {
      try {
         ArrayList<String> src = new ArrayList<>();
         if (Files.isRegularFile(file)) src.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
         ArrayList<String> out = new ArrayList<>();
         boolean wrote = false;
         for (String line : src) {
            String t = line.trim();
            boolean isComment = t.startsWith("#") || t.startsWith("!");
            int eq = line.indexOf('=');
            boolean hit = !isComment && eq > 0 && line.substring(0, eq).trim().equals(key);
            if (!hit) {
               out.add(line);
            } else if (!wrote && value != null && !value.isEmpty()) {
               out.add(key + " = " + value);
               wrote = true;
            }
         }
         if (!wrote && value != null && !value.isEmpty()) out.add(key + " = " + value);
         Files.createDirectories(file.getParent());
         StringBuilder sb = new StringBuilder();
         for (String line : out) sb.append(line).append('\n');
         IOUtil.writeUtf8(file, sb.toString());
      } catch (Throwable ignored) {
      }
   }

   /** 名称行右侧追加「显示名称」输入框（紧挨名称编辑空位）。非内容文件（如弹药 json）不追加。 */
   private static void addDispNameRow(Table row, Path json, ModState st) {
      try {
         String ctype = contentTypeOf(json);
         if (ctype == null) return;
         Path proot = projectRootOf(json);
         if (proot == null) return;
         String key = ctype + "." + engineContentId(st, json) + ".name";
         TextField tf = new TextField("");
         String cur = readBundleValue(bundleFileOf(proot), key);
         if (cur != null) tf.setText(cur);
         tf.setMessageText("空 = 沿用内名");
         row.add("显示名称 displayName").left().padLeft(14.0F).padRight(6.0F);
         row.add(tf).width(UIUtil.fitW(150.0F));
         dispNameField = tf;
         dispNameJson = json;
      } catch (Throwable ignored) {
      }
   }

   /** 保存时落盘显示名称（只写 bundles/bundle.properties，不动 json）。 */
   private static void writeDispName(Path json) {
      try {
         if (dispNameField == null || dispNameJson == null || !dispNameJson.equals(json)) return;
         String ctype = contentTypeOf(json);
         Path proot = projectRootOf(json);
         if (ctype == null || proot == null) return;
         String key = ctype + "." + engineContentId(modStateRef, json) + ".name";
         String val = dispNameField.getText() == null ? "" : dispNameField.getText().trim();
         writeBundleValue(bundleFileOf(proot), key, val);
      } catch (Throwable ignored) {
      }
   }

   // ---------------------------- 天气 ----------------------------

   /**
    * 11/27 天气（content/weather）。引擎事实（反编译 Weather / ParticleWeather / RainWeather 逐字段核对）：
    *  · 滤镜 = 噪声层（drawNoise + noisePath + noiseLayers + noiseColor；原版「雾」就是这一套）
    *          + 画面明暗（本工具 ModWeather/ModRainWeather.brightness —— 原版没有画面亮度字段；
    *            原版只有 attrs.light，那是「环境光属性」，只影响太阳能等生产，不改变画面亮度）。
    *  · 粒子 = 一张贴图 particleRegion，按 xspeed/yspeed（或风向 useWindVector + baseSpeed）下落，
    *          叠加正弦摆动 sinScl/sinMag。粒子与噪声是两套独立绘制，粒子【不是】噪声生成的。
    *  · 状态 = status（单个 StatusEffect）+ statusAir/statusGround 决定作用于空中/地面单位，
    *          statusDuration 单位是帧（60 帧 = 1 秒）。
    * 这一整套键都在本区渲染，通用循环里跳过（否则只会显示成「复杂值，请用完整编辑」）。
    */
   static final java.util.Set<String> WEATHER_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
      "duration", "opacityMultiplier", "brightness", "attrs",
      "sound", "soundVol", "soundVolMin", "soundVolOscMag", "soundVolOscScl",
      "status", "statusDuration", "statusAir", "statusGround",
      "particleRegion", "color", "noiseColor", "drawNoise", "drawParticles",
      "xspeed", "yspeed", "padding", "sizeMin", "sizeMax", "density", "minAlpha", "maxAlpha",
      "force", "noiseScale", "baseSpeed", "sinSclMin", "sinSclMax", "sinMagMin", "sinMagMax",
      "useWindVector", "randomParticleRotation", "noiseLayers",
      "noiseLayerSpeedM", "noiseLayerAlphaM", "noiseLayerSclM", "noiseLayerColorM", "noisePath",
      "stroke", "splashTimeScale", "liquid"));

   /** 天气页正在编辑的 attrs.<属性> 输入框（null / 空 = 当前页不是天气）；保存时统一写回 attrs 对象。 */
   private static List<TextField> weatherAttrTfs;
   private static List<String> weatherAttrKeys;
   /** 当前天气页的 type 是否带世界亮度（newtest.ModWeather / newtest.ModRainWeather）。 */
   private static boolean weatherFilterPage;

   /** 引擎字段初值（ParticleWeather / RainWeather / Weather），json 里没有这个键时当输入框提示，免得一片空白不知道能填什么。 */
   static final java.util.Map<String, String> WEATHER_DEFAULTS = new java.util.HashMap<>();
   static {
      WEATHER_DEFAULTS.put("duration", "36000");
      WEATHER_DEFAULTS.put("opacityMultiplier", "1");
      WEATHER_DEFAULTS.put("brightness", "1");
      WEATHER_DEFAULTS.put("soundVol", "0");
      WEATHER_DEFAULTS.put("soundVolMin", "0");
      WEATHER_DEFAULTS.put("soundVolOscMag", "0");
      WEATHER_DEFAULTS.put("soundVolOscScl", "0");
      WEATHER_DEFAULTS.put("statusDuration", "600");
      WEATHER_DEFAULTS.put("xspeed", "0.25");
      WEATHER_DEFAULTS.put("yspeed", "-2");
      WEATHER_DEFAULTS.put("padding", "16");
      WEATHER_DEFAULTS.put("sizeMin", "2.4");
      WEATHER_DEFAULTS.put("sizeMax", "12");
      WEATHER_DEFAULTS.put("density", "1200");
      WEATHER_DEFAULTS.put("minAlpha", "1");
      WEATHER_DEFAULTS.put("maxAlpha", "1");
      WEATHER_DEFAULTS.put("force", "0");
      WEATHER_DEFAULTS.put("noiseScale", "2000");
      WEATHER_DEFAULTS.put("baseSpeed", "6.1");
      WEATHER_DEFAULTS.put("sinSclMin", "30");
      WEATHER_DEFAULTS.put("sinSclMax", "80");
      WEATHER_DEFAULTS.put("sinMagMin", "1");
      WEATHER_DEFAULTS.put("sinMagMax", "7");
      WEATHER_DEFAULTS.put("noiseLayers", "1");
      WEATHER_DEFAULTS.put("noiseLayerSpeedM", "1.1");
      WEATHER_DEFAULTS.put("noiseLayerAlphaM", "0.8");
      WEATHER_DEFAULTS.put("noiseLayerSclM", "0.99");
      WEATHER_DEFAULTS.put("noiseLayerColorM", "1");
      WEATHER_DEFAULTS.put("stroke", "0.75");
      WEATHER_DEFAULTS.put("splashTimeScale", "22");
      WEATHER_DEFAULTS.put("noisePath", "noiseAlpha");
      WEATHER_DEFAULTS.put("particleRegion", "circle-shadow");
      WEATHER_DEFAULTS.put("liquid", "water");
      WEATHER_DEFAULTS.put("sound", "none");
   }

   /** 是否天气内容：文件夹名带 weather，或路径落在 content/weather 下。 */
   static boolean isWeatherContent(Path var0, String var1) {
      if (var1 != null && var1.contains("weather")) return true;
      return var0 != null && var0.toString().replace('\\', '/').contains("content/weather");
   }

   /** 数字显示：整数不带小数点，否则保留 3 位。 */
   private static String weatherNum(float var0) {
      return var0 == (float)Math.round(var0) && Math.abs(var0) < 1.0E7F
         ? String.valueOf((long)var0)
         : String.valueOf((float)Math.round(var0 * 1000.0F) / 1000.0F);
   }

   /** 颜色串去掉 # 与不透明 alpha（引擎 Color 认 6/8 位，这里统一写 6 位，和原版天气一致）。 */
   private static String weatherHex(String var0) {
      String var1 = var0 == null ? "" : var0.trim().replace("#", "");
      if (var1.length() == 8 && var1.toLowerCase().endsWith("ff")) var1 = var1.substring(0, 6);
      return var1;
   }

   /** 直接写一个字符串键（颜色这类自绘控件不进 FieldEdit，避免保存时被空输入框删掉）。 */
   private static void setWeatherField(JsonValue var0, String var1, String var2) {
      removeAll(var0, var1);
      var0.addChild(var1, new JsonValue(var2));
   }

   /** 色块背景（与贴图页的色块同源实现：Draw.rect 白图 + 当前色）。
    *  arc 的 Draw.rect(region,x,y,w,h) 里 x,y 是【中心点】（Draw.java:367 内部 x-w/2、y-h/2），
    *  而 Drawable.draw 给的 x,y 是元素左下角 —— 必须自己 +w/2、+h/2 才画在元素盒子里。 */
   private static void setWeatherSwatch(Table var0, String var1) {
      try {
         final Color var2 = Color.valueOf(weatherHex(var1));
         var0.setBackground(new arc.scene.style.BaseDrawable() {
            @Override
            public void draw(float var1x, float var2x, float var3, float var4) {
               Draw.color(var2);
               Draw.rect(Core.atlas.white(), var1x + var3 / 2.0F, var2x + var4 / 2.0F, var3, var4);
               Draw.color();
            }
         });
      } catch (Throwable ignored) {
      }
   }

   /** 天气数值输入框（append 到给定行；seconds=true 时输入框按秒显示，保存时 ×60 写帧）。 */
   private static TextField weatherNumField(Table var0, List<ParamEditorUI.FieldEdit> var1, JsonValue var2,
                                            String var3, String var4, boolean var5, float var6) {
      ParamEditorUI.FieldEdit var7 = new ParamEditorUI.FieldEdit();
      var7.name = var3;
      // noiseLayers 在引擎里是 int 字段：按整数写回，避免落盘成 3.0 后类型不符。
      boolean intKey = "noiseLayers".equals(var3);
      var7.isDouble = !intKey;
      var7.isLong = intKey;
      var7.isBool = false;
      var7.seconds = var5;
      JsonValue var8 = var2.get(var3);
      String var9 = "";
      if (var8 != null) {
         if (var5) {
            try {
               var9 = weatherNum(var8.asFloat() / 60.0F);
            } catch (Exception ignored) {
            }
         } else {
            var9 = intKey ? weatherNum(var8.asFloat()) : var8.asString();
         }
      }
      var7.tf = new TextField(var9);
      var7.tf.setMaxLength(24);
      if (var8 == null) {
         String hint = WEATHER_DEFAULTS.get(var3);
         if (hint != null) var7.tf.setMessageText(hint);
      }
      var0.add(var4).left().padRight(3.0F);
      var0.add(var7.tf).width(var6).height(34.0F).padRight(10.0F);
      var1.add(var7);
      return var7.tf;
   }

   /**
    * 天气颜色控件：一行三段「名字」→「色块」→「#hex」。
    * 三段 cell 全部钉死同一高度 30：Table 按 cell 盒子居中，盒子等高时三个中心必然在同一条水平线上，
    * 标签文字在盒内也是垂直居中（Label 默认 labelAlign=0 → y 偏移 (height-capHeight)/2），
    * 所以正方形色块中心 == 文字中心 == 同一条线。点色块或点 #hex 都开同一个取色框。
    */
   private static void weatherColorField(Table var0, JsonValue var1, String var2, String var3) {
      String var4 = weatherHex(var1.getString(var2, ""));
      if (var4.isEmpty()) var4 = "ffffff";
      final String[] var5 = new String[]{var4};
      Table var6 = new Table();
      var6.left();
      var6.add(var3).left().height(30.0F).padRight(4.0F);
      Table var7 = new Table();
      setWeatherSwatch(var7, var4);
      final TextButton var8 = new TextButton("#" + var4, Styles.flatt);
      java.util.function.Consumer<String> varApply = var9 -> {
         String var10 = weatherHex(var9);
         if (var10.isEmpty()) return;
         var5[0] = var10;
         setWeatherField(var1, var2, var10);
         var8.setText("#" + var10);
         setWeatherSwatch(var7, var10);
      };
      var8.clicked(() -> ContentPreviewUI.pickColor(varApply, var5[0]));
      var7.touchable = arc.scene.event.Touchable.enabled;
      var7.addListener(new arc.scene.event.ClickListener() {
         @Override
         public void clicked(arc.scene.event.InputEvent var9x, float var10x, float var11) {
            ContentPreviewUI.pickColor(varApply, var5[0]);
         }
      });
      var6.add(var7).size(28.0F, 28.0F).padRight(4.0F);
      var6.add(var8).height(30.0F).width(92.0F);
      var0.add(var6).left();
   }

   /** 天气 attrs.<属性> 输入框（嵌套对象，FieldEdit 只认根键，所以单独收集、保存时重建 attrs）。 */
   private static TextField weatherAttrField(Table var0, JsonValue var1, String var2, String var3) {
      JsonValue var4 = var1.get("attrs");
      float var5 = var4 == null ? 0.0F : var4.getFloat(var2, 0.0F);
      TextField var6 = new TextField(Math.abs(var5) < 0.0001F ? "" : weatherNum(var5));
      var6.setMaxLength(20);
      var0.add(var3).left().padRight(3.0F);
      var0.add(var6).width(70.0F).height(34.0F).padRight(10.0F);
      if (weatherAttrTfs == null) {
         weatherAttrTfs = new ArrayList<>();
         weatherAttrKeys = new ArrayList<>();
      }
      weatherAttrTfs.add(var6);
      weatherAttrKeys.add(var2);
      return var6;
   }

   /**
    * 天气参数区。type 决定显示哪一套：
    *  · RainWeather（雨线）：yspeed/xspeed/stroke/sizeMin/sizeMax/splashTimeScale/liquid
    *  · ParticleWeather（粒子 + 噪声）：particleRegion/xspeed/yspeed/尺寸/透明度/密度/风向/摆动/噪声层
    */
   private static void renderWeatherSection(Table var0, JsonValue var1, Path var2, ModState var3,
                                            List<ParamEditorUI.FieldEdit> var4) {
      String var5 = var1.getString("type", "ParticleWeather");
      String var6 = var5.toLowerCase();
      boolean var7 = var6.contains("rainweather");
      boolean var8 = var5.startsWith("newtest.Mod");
      weatherFilterPage = var8;

      sectionHeader(var0, "【天气参数】滤镜（雾/世界亮度）＋ 粒子（贴图/轨迹）＋ 状态");
      sectionHint(var0,
         "引擎字段核对（反编译 Weather / ParticleWeather / RainWeather）：\n"
            + "  · 雾效 = 噪声层：drawNoise 开关 + noisePath 噪声贴图（原版雾用 fog，默认 noiseAlpha）"
            + " + noiseScale 雾团大小 + noiseLayers 层数；颜色是 noiseColor（粒子颜色是另一个 color）。\n"
            + "  · 可见度 = opacityMultiplier（整片天气的叠加透明度；0 = 几乎看不见，1 = 最浓）。\n"
            + "  · 世界亮度 = 本工具 ModWeather/ModRainWeather 的 brightness，走的就是战役昼夜那一小段引擎代码："
            + "rules.lighting = true + rules.ambientLight.a = 1 - brightness，由 LightRenderer 的光照着色器把未照亮区域压暗，"
            + "方块灯/火焰仍然亮（1=原样，0=最暗，只能压暗不能提亮）；"
            + "写盘时同步折算成 attrs.light，环境光属性也跟着一致（太阳能等生产会受它影响）。"
            + "原版天气类没有这个字段，只能看到雾层带来的明暗。\n"
            + "  · 粒子 = 一张贴图 particleRegion（原版用 particle / circle-small / circle-shadow），"
            + "轨迹由 xspeed/yspeed 或 useWindVector+baseSpeed 决定，叠正弦摆动 sinScl/sinMag。"
            + "粒子不是噪声生成的 —— 噪声层和粒子是两套独立绘制。\n"
            + "  · 状态 = status 一个状态效果；statusAir/statusGround 决定作用于空中/地面单位；"
            + "statusDuration 单位是帧（60 帧 = 1 秒）。");

      var0.add("[lightgray]当前类型 " + var5 + (var7 ? "（雨线，无粒子贴图）" : "（粒子 + 噪声）")
         + (var8 ? "＋世界亮度（引擎光照）" : "（原版类，无世界亮度）")
         + "；换形态请从文件夹模板新建（雨 / 雪 / 孢子雪 / 沙暴 / 孢子暴 / 雾 / 悬浮微粒）。[/]").left().padBottom(2.0F);
      var0.row();

      // ① 基础：持续时间 / 浓度 / 世界亮度 / 音效
      var0.add("[accent]① 基础：持续时间 / 浓度 / 世界亮度 / 环境音[/]").left().padTop(6.0F);
      var0.row();
      Table var9 = new Table();
      var9.left();
      weatherNumField(var9, var4, var1, "duration", "持续(秒)", true, 80.0F);
      TextField varOpacityTf = weatherNumField(var9, var4, var1, "opacityMultiplier", "浓度/可见度", false, 80.0F);
      var0.add(var9).left().padBottom(2.0F);
      var0.row();
      if (var8) {
         Table var9b = new Table();
         var9b.left();
         weatherNumField(var9b, var4, var1, "brightness", "世界亮度(1=原样/0=最暗)", false, 110.0F);
         var0.add(var9b).left().padBottom(2.0F);
         var0.row();
      }
      if (var8) {
         sectionHint(var0, "世界亮度 brightness 用的是引擎自己的世界光照（战役昼夜同一段代码）：rules.lighting = true、"
            + "rules.ambientLight.a = 1 - brightness，再由 LightRenderer 的光照着色器把没被照亮的地方压暗，方块灯/火焰仍然亮。"
            + "1 = 原样、0.5 = 压暗一半、0 = 最暗；只能压暗，没有提亮。战役 sector 里只取「比当天昼夜更暗」的一方。"
            + "保存时同步写 attrs.light = brightness-1，让环境光属性也一致。");
      } else {
         sectionHint(var0, "原版天气类没有世界亮度字段（只能靠下方 ③ 环境属性的 light 影响生产/环境光）。"
            + "想要可调世界亮度，请从「天气」文件夹用 newtest.Mod* 模板新建。");
      }

      Table var10 = new Table();
      var10.left();
      var10.add("音效 sound").left().padRight(3.0F);
      TextField var11 = new TextField(var1.getString("sound", ""));
      var11.setMessageText("如 rain / wind / windHowl");
      var11.setMaxLength(60);
      var10.add(var11).width(170.0F).height(34.0F).padRight(4.0F);
      B.button(var10, "选音效", "Pick", () -> DictionaryUI.show(picked -> var11.setText(picked), "sounds"), 92.0F, 34.0F).padRight(4.0F);
      B.button(var10, "试听", "Play", () -> SoundLibUI.previewByName(var3, var11.getText().trim()), 76.0F, 34.0F);
      var0.add(var10).left().padBottom(2.0F);
      var0.row();
      // sound 是字符串键，用 FieldEdit 落盘（选/试听只改输入框）
      ParamEditorUI.FieldEdit var12 = new ParamEditorUI.FieldEdit();
      var12.name = "sound";
      var12.tf = var11;
      var12.isBool = false;
      var12.isDouble = false;
      var12.isLong = false;
      var4.add(var12);

      Table var13 = new Table();
      var13.left();
      weatherNumField(var13, var4, var1, "soundVol", "音量 soundVol", false, 76.0F);
      weatherNumField(var13, var4, var1, "soundVolMin", "最小音量", false, 76.0F);
      var0.add(var13).left().padBottom(2.0F);
      var0.row();
      Table var14 = new Table();
      var14.left();
      weatherNumField(var14, var4, var1, "soundVolOscMag", "音量摆幅", false, 76.0F);
      weatherNumField(var14, var4, var1, "soundVolOscScl", "摆速(毫秒)", false, 76.0F);
      var0.add(var14).left().padBottom(2.0F);
      var0.row();

      // ② 滤镜·雾效（噪声层）：颜色 / 雾团尺度 / 层数 / 层倍率 / 噪声贴图 + 预览
      var0.add("[accent]② 滤镜·雾效：噪声层（颜色 / 雾团尺度 / 层数 / 噪声贴图）[/]").left().padTop(8.0F);
      var0.row();
      if (var7) {
         sectionHint(var0, "当前是雨线模板（RainWeather）：引擎的雨没有噪声层，只有雨线（见 ④）。雾效请看雾 / 沙暴 / 孢子暴模板。");
      } else {
         Table var15 = new Table();
         var15.left();
         TextField varDrawNoiseTf = boolToggleBordered(var15, var4, var1, "drawNoise", "雾效 drawNoise");
         var0.add(var15).left().padBottom(2.0F);
         var0.row();
         sectionHint(var0, "雾效不是另外画一层模糊，而是「把一张噪声贴图按 noiseColor 上色后铺满屏幕并缓慢滚动」（引擎 NoiseEffect.drawNoise）。"
            + "drawNoise 开关 = 画不画这层；可见度用 ① 的「浓度/可见度」，这里管雾的形态。");

         Table var16 = new Table();
         var16.left();
         weatherColorField(var16, var1, "noiseColor", "雾色 noiseColor");
         var0.add(var16).left().padBottom(2.0F);
         var0.row();

         Table var17 = new Table();
         var17.left();
         TextField varNoiseScaleTf = weatherNumField(var17, var4, var1, "noiseScale", "雾团尺度", false, 80.0F);
         TextField varNoiseLayersTf = weatherNumField(var17, var4, var1, "noiseLayers", "层数", false, 60.0F);
         var0.add(var17).left().padBottom(2.0F);
         var0.row();

         Table var18 = new Table();
         var18.left();
         TextField varNoiseSpeedMTf = weatherNumField(var18, var4, var1, "noiseLayerSpeedM", "层速度倍率", false, 70.0F);
         TextField varNoiseAlphaMTf = weatherNumField(var18, var4, var1, "noiseLayerAlphaM", "层透明倍率", false, 70.0F);
         var0.add(var18).left().padBottom(2.0F);
         var0.row();
         Table var19 = new Table();
         var19.left();
         TextField varNoiseSclMTf = weatherNumField(var19, var4, var1, "noiseLayerSclM", "层尺度倍率", false, 70.0F);
         weatherNumField(var19, var4, var1, "noiseLayerColorM", "层颜色倍率", false, 70.0F);
         var0.add(var19).left().padBottom(2.0F);
         var0.row();

         Table var20 = new Table();
         var20.left();
         var20.add("噪声贴图 noisePath").left().padRight(3.0F);
         TextField var21 = new TextField(var1.getString("noisePath", "noiseAlpha"));
         var21.setMessageText("noiseAlpha / fog / noise / distortAlpha");
         var21.setMaxLength(60);
         var20.add(var21).width(150.0F).height(34.0F).padRight(4.0F);
         // noisePath 是 sprites/<名字>.png 的**纹理文件**名（不是图集区域名）：引擎用 Core.assets.get("sprites/"+noisePath+".png")
         // 读噪声贴图。候选 = 游戏 jar 里 sprites/ 根目录的全部独立 png（排除图集 sheets 与 UI 资产），
         // 前四个是引擎自己用过的噪声图（noiseAlpha 沙暴 / fog 雾 / noise 水面着色器 / distortAlpha NoiseEffect 默认），
         // 后面几个是同样可平铺重复的独立贴图，漏选会让「雾团形态」少一半可选项。
         B.button(var20, "选噪声图", "Pick", () -> SoundBindUI.showPick(
            "噪声贴图（sprites/<名字>.png，不是图集名字）",
            java.util.Arrays.asList("noiseAlpha", "fog", "noise", "distortAlpha", "caustics", "clouds", "rays", "space"), var21::setText), 92.0F, 34.0F);
         var0.add(var20).left().padBottom(2.0F);
         var0.row();
         ParamEditorUI.FieldEdit var22 = new ParamEditorUI.FieldEdit();
         var22.name = "noisePath";
         var22.tf = var21;
         var22.isBool = false;
         var22.isDouble = false;
         var22.isLong = false;
         var4.add(var22);
         sectionHint(var0, "噪声贴图取 sprites/<名字>.png（引擎用过 noiseAlpha / fog / noise / distortAlpha，另外 caustics / clouds / rays / space 也能当可平铺噪声）；粒子贴图才是图集名（particle / circle-small / circle-shadow）。两者互不相干。");

         // 噪声层预览：照 NoiseEffect.drawNoise 的 uv 公式上色叠层，画的是「游戏里看到的效果」，不是原始黑白噪声
         WeatherPreview.NoiseView varNoiseView = new WeatherPreview.NoiseView();
         varNoiseView.json = var1;
         varNoiseView.pathTf = var21;
         varNoiseView.scaleTf = varNoiseScaleTf;
         varNoiseView.layersTf = varNoiseLayersTf;
         varNoiseView.speedMTf = varNoiseSpeedMTf;
         varNoiseView.alphaMTf = varNoiseAlphaMTf;
         varNoiseView.sclMTf = varNoiseSclMTf;
         varNoiseView.opacityTf = varOpacityTf;
         varNoiseView.drawNoiseTf = varDrawNoiseTf;
         var0.add("[lightgray]噪声层预览（noiseColor 上色 + noiseScale 缩放 + noiseLayers 叠层，随时间缓慢滚动）：[/]").left().padTop(2.0F);
         var0.row();
         var0.add(varNoiseView).size(380.0F, 140.0F).left().padBottom(4.0F);
         var0.row();
         sectionHint(var0, "噪声只作用于这层雾/沙尘屏幕覆盖，对 ④ 的粒子没有任何影响（粒子是另一套 drawParticles 绘制）。");
      }

      // ③ 环境属性：天气期间叠加给全地图的数值（不是画面效果）
      var0.add("[accent]③ 环境属性：天气生效时叠加给全地图的「环境数值」（影响生产，不改画面）[/]").left().padTop(8.0F);
      var0.row();
      sectionHint(var0, "引擎里它叫 attrs：天气生效期间，Logic.update 每帧把每个天气的 attrs 按浓度加进 state.envAttrs。"
         + "所以它不改变画面，只改变下列机器/条件：\n"
         + "  · light 光照 → 太阳能板发电（还会和世界光照叠加结算）\n"
         + "  · water 水分 → 抽水机等用水机器；heat 高温 → 热力发电机；spores 孢子 / oil 石油 / sand 沙 / steam 蒸汽 → 对应生产类\n"
         + "原版参考：雨 water 0.2、light -0.2；雪 light -0.15；沙暴 light -0.1、water -0.1；孢子暴 light -0.15。"
         + "留空或填 0 = 不加这项。想改画面请看 ① 浓度、② 雾效、④ 粒子。");
      Table var23 = new Table();
      var23.left();
      if (!var8) {
         weatherAttrField(var23, var1, "light", "光照 light");
      }
      weatherAttrField(var23, var1, "water", "水分 water");
      weatherAttrField(var23, var1, "spores", "孢子 spores");
      var0.add(var23).left().padBottom(2.0F);
      var0.row();
      Table var24 = new Table();
      var24.left();
      weatherAttrField(var24, var1, "heat", "高温 heat");
      weatherAttrField(var24, var1, "oil", "石油 oil");
      var0.add(var24).left().padBottom(2.0F);
      var0.row();
      Table var25 = new Table();
      var25.left();
      weatherAttrField(var25, var1, "sand", "沙 sand");
      weatherAttrField(var25, var1, "steam", "蒸汽 steam");
      var0.add(var25).left().padBottom(2.0F);
      var0.row();

      // ④ 粒子 / 雨线
      var0.add("[accent]④ " + (var7 ? "雨线：轨迹 / 线宽 / 水花" : "粒子：贴图 / 运动轨迹 / 尺寸密度") + "[/]").left().padTop(8.0F);
      var0.row();

      if (var7) {
         Table var26 = new Table();
         var26.left();
         weatherColorField(var26, var1, "color", "雨线色 color");
         var0.add(var26).left().padBottom(2.0F);
         var0.row();
         Table var27 = new Table();
         var27.left();
         weatherNumField(var27, var4, var1, "xspeed", "水平速度 xspeed", false, 76.0F);
         weatherNumField(var27, var4, var1, "yspeed", "下落速度 yspeed", false, 76.0F);
         var0.add(var27).left().padBottom(2.0F);
         var0.row();
         Table var28 = new Table();
         var28.left();
         weatherNumField(var28, var4, var1, "stroke", "线宽 stroke", false, 70.0F);
         weatherNumField(var28, var4, var1, "density", "密度 density", false, 76.0F);
         var0.add(var28).left().padBottom(2.0F);
         var0.row();
         Table var29 = new Table();
         var29.left();
         weatherNumField(var29, var4, var1, "sizeMin", "最短 sizeMin", false, 70.0F);
         weatherNumField(var29, var4, var1, "sizeMax", "最长 sizeMax", false, 70.0F);
         var0.add(var29).left().padBottom(2.0F);
         var0.row();
         Table var30 = new Table();
         var30.left();
         weatherNumField(var30, var4, var1, "splashTimeScale", "水花衰减", false, 70.0F);
         weatherNumField(var30, var4, var1, "padding", "留白 padding", false, 70.0F);
         var0.add(var30).left().padBottom(2.0F);
         var0.row();
         Table var31 = new Table();
         var31.left();
         var31.add("水花液体 liquid").left().padRight(3.0F);
         TextField var32 = new TextField(var1.getString("liquid", "water"));
         var32.setMessageText("water");
         var32.setMaxLength(60);
         var31.add(var32).width(130.0F).height(34.0F).padRight(4.0F);
         B.button(var31, "选液体", "Pick", () -> pickContentName("liquids", var32::setText), 92.0F, 34.0F);
         var0.add(var31).left().padBottom(2.0F);
         var0.row();
         ParamEditorUI.FieldEdit var33 = new ParamEditorUI.FieldEdit();
         var33.name = "liquid";
         var33.tf = var32;
         var4.add(var33);
      } else {
         Table var34 = new Table();
         var34.left();
         TextField varDrawParticlesTf = boolToggleBordered(var34, var4, var1, "drawParticles", "画粒子");
         TextField varUseWindTf = boolToggleBordered(var34, var4, var1, "useWindVector", "跟随风向");
         TextField varRandomRotTf = boolToggleBordered(var34, var4, var1, "randomParticleRotation", "随机旋转");
         var0.add(var34).left().padBottom(2.0F);
         var0.row();

         Table var35 = new Table();
         var35.left();
         var35.add("粒子贴图 particleRegion").left().padRight(3.0F);
         TextField var36 = new TextField(var1.getString("particleRegion", "particle"));
         var36.setMessageText("particle / circle-small / 自定义贴图名");
         var36.setMaxLength(60);
         var35.add(var36).width(170.0F).height(34.0F).padRight(4.0F);
         B.button(var35, "选贴图", "Pick", () -> TextureDictUI.show(var3, null, var36::setText), 92.0F, 34.0F);
         var0.add(var35).left().padBottom(2.0F);
         var0.row();
         ParamEditorUI.FieldEdit var37 = new ParamEditorUI.FieldEdit();
         var37.name = "particleRegion";
         var37.tf = var36;
         var4.add(var37);
         sectionHint(var0, "粒子贴图 = 一张 TextureRegion，引擎把它重复绘制很多次（ParticleWeather.load()：region = Core.atlas.find(particleRegion)；"
            + "drawOver()：Weather.drawParticles(region, color, sizeMin/sizeMax, density, …)），不是帧动画，也没有「粒子序列」。"
            + "原版三张：particle（原版雪用的就是它，软圆点）／circle-small（孢子暴）／circle-shadow（默认软影）。"
            + "名字必须真实存在于图集：请用「选贴图」挑，别手打；写错的名字会让游戏在载入/绘制时抛 The region \"xxx\" does not exist（直接报错，不是静默不显示）。"
            + "预览框里出现红叉 = 这个名字在 atlas 里找不到。");

         Table var38 = new Table();
         var38.left();
         weatherColorField(var38, var1, "color", "粒子色 color");
         var0.add(var38).left().padBottom(2.0F);
         var0.row();

         Table var39 = new Table();
         var39.left();
         TextField varXsTf = weatherNumField(var39, var4, var1, "xspeed", "水平速度 xspeed", false, 76.0F);
         TextField varYsTf = weatherNumField(var39, var4, var1, "yspeed", "下落速度 yspeed（负=向下）", false, 76.0F);
         var0.add(var39).left().padBottom(2.0F);
         var0.row();
         Table var40 = new Table();
         var40.left();
         weatherNumField(var40, var4, var1, "baseSpeed", "风向速度 baseSpeed", false, 76.0F);
         weatherNumField(var40, var4, var1, "force", "推力 force（吹动单位）", false, 76.0F);
         var0.add(var40).left().padBottom(2.0F);
         var0.row();

         Table var41 = new Table();
         var41.left();
         TextField varSizeMinTf = weatherNumField(var41, var4, var1, "sizeMin", "最小尺寸", false, 70.0F);
         TextField varSizeMaxTf = weatherNumField(var41, var4, var1, "sizeMax", "最大尺寸", false, 70.0F);
         var0.add(var41).left().padBottom(2.0F);
         var0.row();
         Table var42 = new Table();
         var42.left();
         TextField varDensityTf = weatherNumField(var42, var4, var1, "density", "密度 density", false, 76.0F);
         weatherNumField(var42, var4, var1, "padding", "留白 padding", false, 70.0F);
         var0.add(var42).left().padBottom(2.0F);
         var0.row();
         Table var43 = new Table();
         var43.left();
         TextField varMinATf = weatherNumField(var43, var4, var1, "minAlpha", "最暗 minAlpha", false, 70.0F);
         TextField varMaxATf = weatherNumField(var43, var4, var1, "maxAlpha", "最亮 maxAlpha", false, 70.0F);
         var0.add(var43).left().padBottom(2.0F);
         var0.row();

         Table var44 = new Table();
         var44.left();
         TextField varSinSclMinTf = weatherNumField(var44, var4, var1, "sinSclMin", "摆动波长最小", false, 70.0F);
         TextField varSinSclMaxTf = weatherNumField(var44, var4, var1, "sinSclMax", "摆动波长最大", false, 70.0F);
         var0.add(var44).left().padBottom(2.0F);
         var0.row();
         Table var45 = new Table();
         var45.left();
         TextField varSinMagMinTf = weatherNumField(var45, var4, var1, "sinMagMin", "摆动幅度最小", false, 70.0F);
         TextField varSinMagMaxTf = weatherNumField(var45, var4, var1, "sinMagMax", "摆动幅度最大", false, 70.0F);
         var0.add(var45).left().padBottom(2.0F);
         var0.row();

         // ④ 粒子预览：公式照引擎 Weather.drawParticles，把相机范围换成预览框
         WeatherPreview.ParticleView varParticleView = new WeatherPreview.ParticleView();
         varParticleView.json = var1;
         varParticleView.regionTf = var36;
         varParticleView.xsTf = varXsTf;
         varParticleView.ysTf = varYsTf;
         varParticleView.sizeMinTf = varSizeMinTf;
         varParticleView.sizeMaxTf = varSizeMaxTf;
         varParticleView.densityTf = varDensityTf;
         varParticleView.minATf = varMinATf;
         varParticleView.maxATf = varMaxATf;
         varParticleView.sclMinTf = varSinSclMinTf;
         varParticleView.sclMaxTf = varSinSclMaxTf;
         varParticleView.magMinTf = varSinMagMinTf;
         varParticleView.magMaxTf = varSinMagMaxTf;
         varParticleView.drawParticlesTf = varDrawParticlesTf;
         varParticleView.useWindTf = varUseWindTf;
         varParticleView.randomRotTf = varRandomRotTf;
         var0.add("[lightgray]粒子预览（贴图 / 速度 / 尺寸 / 密度 / 摆动，改上面任一项立刻变）：[/]").left().padTop(2.0F);
         var0.row();
         var0.add(varParticleView).size(380.0F, 150.0F).left().padBottom(4.0F);
         var0.row();
         sectionHint(var0, "预览用引擎同一套 drawParticles 公式（按 density 算数量、按 xspeed/yspeed 移动、按 sinScl/sinMag 左右摆），"
            + "只是把「全屏相机范围」换成了预览框，所以数量看起来比游戏里少；进游戏后是按全屏面积铺满的。"
            + "框里画红叉 = 粒子贴图名在 atlas 里找不到（此时用白方块占位，速度/尺寸/密度照样能看到变化）。");
      }

      // ⑤ 状态
      var0.add("[accent]⑤ 天气存在时施加的状态[/]").left().padTop(8.0F);
      var0.row();
      Table var46 = new Table();
      var46.left();
      var46.add("状态 status").left().padRight(3.0F);
      TextField var47 = new TextField(var1.getString("status", ""));
      var47.setMessageText("空 = 不施加（如 wet / spore-slowed）");
      var47.setMaxLength(60);
      var46.add(var47).width(180.0F).height(34.0F).padRight(4.0F);
      B.button(var46, "选状态", "Pick", () -> DictionaryUI.show(var47::setText, "status"), 92.0F, 34.0F).padRight(4.0F);
      B.button(var46, "不施加", "None", () -> var47.setText(""), 92.0F, 34.0F);
      var0.add(var46).left().padBottom(2.0F);
      var0.row();
      ParamEditorUI.FieldEdit var48 = new ParamEditorUI.FieldEdit();
      var48.name = "status";
      var48.tf = var47;
      var48.isBool = false;
      var4.add(var48);

      Table var49 = new Table();
      var49.left();
      weatherNumField(var49, var4, var1, "statusDuration", "持续(秒)", true, 80.0F);
      boolToggleBordered(var49, var4, var1, "statusAir", "作用于空中");
      boolToggleBordered(var49, var4, var1, "statusGround", "作用于地面");
      var0.add(var49).left().padBottom(2.0F);
      var0.row();
      sectionHint(var0, "状态在天气持续期间反复刷新：statusDuration 是每次施加的持续帧数（60 帧 = 1 秒）。"
         + "statusAir/statusGround 是开关：关掉「空中」则飞行单位不吃这个状态（原版孢子暴只作用于空中）。");
   }

   /**
    * 天气 attrs 写回（只在天气页有效）：把 7 个环境属性输入框 + brightness 折算的 light
    * 重建成一个 attrs 对象；全为 0 时删掉 attrs 键。
    */
   private static void applyWeatherExtras(JsonValue var0) {
      if (weatherAttrTfs == null || weatherAttrTfs.isEmpty()) return;
      JsonValue var1 = new JsonValue(ValueType.object);
      boolean var2 = false;
      for (int var3 = 0; var3 < weatherAttrTfs.size(); var3++) {
         String var4 = weatherAttrTfs.get(var3).getText().trim();
         if (var4.isEmpty()) continue;
         try {
            float var5 = Float.parseFloat(var4);
            if (Math.abs(var5) < 0.0001F) continue;
            var1.addChild(weatherAttrKeys.get(var3), new JsonValue((double)var5));
            var2 = true;
         } catch (Exception ignored) {
         }
      }
      if (weatherFilterPage) {
         float var6 = 1.0F;
         JsonValue var7 = var0.get("brightness");
         if (var7 != null) {
            try {
               var6 = var7.asFloat();
            } catch (Exception ignored) {
            }
         }
         float var8 = var6 - 1.0F;
         if (Math.abs(var8) >= 0.0001F) {
            var1.addChild("light", new JsonValue((double)var8));
            var2 = true;
         }
      }
      removeAll(var0, "attrs");
      if (var2) var0.addChild("attrs", var1);
   }

   // ---------------------------- 矿物 ----------------------------

   /** 工程内的物品 json（按文件名或 json 里的 name 命中）；找不到返回 null（= 原版物品）。 */
   static Path projectItemFile(ModState var0, String var1) {
      if (var0 == null || var1 == null || var1.isEmpty()) {
         return null;
      }
      try {
         Path var2 = ModManager.projectRoot(var0).resolve("content").resolve("items");
         if (!Files.isDirectory(var2)) {
            return null;
         }
         try (java.util.stream.Stream<Path> var3 = Files.list(var2)) {
            for (Path var4 : (Iterable<Path>) var3::iterator) {
               String var5 = var4.getFileName().toString();
               if (!var5.endsWith(".json")) {
                  continue;
               }
               if (var5.substring(0, var5.length() - 5).equals(var1)) {
                  return var4;
               }
               try {
                  JsonValue var6 = new JsonReader().parse(Files.readString(var4, StandardCharsets.UTF_8));
                  if (var6 != null && var1.equals(var6.getString("name", ""))) {
                     return var4;
                  }
               } catch (Throwable ignored) {
               }
            }
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** 掉落实物当前硬度：工程物品读 json，原版物品读 Item.hardness；都没有返回 -1。 */
   static float currentHardness(ModState var0, String var1) {
      Path var2 = projectItemFile(var0, var1);
      if (var2 != null && !isVanillaPatch(var2)) {
         try {
            JsonValue var3 = new JsonReader().parse(Files.readString(var2, StandardCharsets.UTF_8));
            return var3 == null ? -1.0F : var3.getFloat("hardness", 0.0F);
         } catch (Throwable ignored) {
         }
      }
      try {
         mindustry.type.Item var4 = Vars.content.item(var1);
         if (var4 != null) {
            return var4.hardness;
         }
      } catch (Throwable ignored) {
      }
      return -1.0F;
   }

   /** 把硬度写进工程物品 json；原版物品（含它的 patch 文件）返回 false（硬度不 patch）。 */
   static boolean writeItemHardness(ModState var0, String var1, float var2) {
      Path var3 = projectItemFile(var0, var1);
      if (var3 == null || isVanillaPatch(var3)) {
         return false;
      }
      try {
         JsonValue var4 = new JsonReader().parse(Files.readString(var3, StandardCharsets.UTF_8));
         JsonValue var5 = var4.get("hardness");
         if (var5 != null) {
            var5.set((double)var2, null);
         } else {
            var4.addChild("hardness", new JsonValue((double)var2));
         }
         Files.write(var3, var4.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         return true;
      } catch (Throwable var6) {
         return false;
      }
   }

   /** 矿物等级提示串（实时跟着 itemDrop 输入框变）。 */
   private static String hardnessHint(ModState var0, String var1) {
      if (var1 == null || var1.isEmpty()) {
         return "[red]未设置 itemDrop → 进图会报 must have an item drop![]";
      }
      Path var2 = projectItemFile(var0, var1);
      if (var2 != null && !isVanillaPatch(var2)) {
         return "[green]工程物品，硬度(等级)=" + currentHardness(var0, var1) + "，可在下面改[]";
      }
      try {
         mindustry.type.Item var3 = Vars.content.item(var1);
         if (var3 != null) {
            return "[lightgray]原版物品 " + var3.localizedName + "，硬度(等级)=" + var3.hardness + "（原版不可改）[]";
         }
      } catch (Throwable ignored) {
      }
      return "[red]找不到物品 '" + var1 + "'（引擎会当成未知物品，开采后什么也不掉）[]";
   }

   // 11/18 矿物「钻机挖掘时颜色」：引擎事实（CFR 反编译 Drill.java:373 / :324）——
   //   钻头画采出物图标时 Draw.color(dominantItem.color)，钻矿粒子 drillEffect.at(x, y, dominantItem.color)，
   //   dominantItem 就是矿物 itemDrop 开采后得到的那个物品 ⇒「挖掘时的颜色」= 掉落物品的颜色。
   //   OreBlock 自身没有任何颜色字段（构造器只把 mapColor = itemDrop.color 用于小地图），
   //   所以这个颜色只能写进 content/items/<物品>.json 的 color；
   //   原版物品（copper 等）走引擎的 patch 机制同样能改（见 writeVanillaItemColorPatch）。

   /** 六位 RGB hex 归一（接受 "#rrggbb"/"rrggbb"/Color.toString 的 rrggbbaa）；非法返回 null。 */
   static String normalizeItemColor(String var0) {
      if (var0 == null) {
         return null;
      }
      String var1 = var0.trim();
      if (var1.startsWith("#")) {
         var1 = var1.substring(1);
      }
      if (var1.length() == 8) {
         var1 = var1.substring(0, 6);   // arc Color.toString() 给的是 rrggbbaa
      }
      if (var1.length() != 6) {
         return null;
      }
      for (int var2 = 0; var2 < 6; var2++) {
         char var3 = var1.charAt(var2);
         boolean var4 = (var3 >= '0' && var3 <= '9') || (var3 >= 'a' && var3 <= 'f') || (var3 >= 'A' && var3 <= 'F');
         if (!var4) {
            return null;
         }
      }
      return var1.toLowerCase();
   }

   /** 掉落物品当前颜色（6 位 hex）：工程物品读 json 的 color，原版物品读 Item.color；找不到返回 null。 */
   static String currentItemColor(ModState var0, String var1) {
      Path var2 = projectItemFile(var0, var1);
      if (var2 != null) {
         try {
            JsonValue var3 = new JsonReader().parse(Files.readString(var2, StandardCharsets.UTF_8));
            String var4 = normalizeItemColor(var3 == null ? null : var3.getString("color", ""));
            if (var4 != null) {
               return var4;
            }
         } catch (Throwable ignored) {
         }
      }
      try {
         mindustry.type.Item var5 = Vars.content.item(var1);
         if (var5 != null && var5.color != null) {
            return normalizeItemColor(var5.color.toString());
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** 引擎里【这一局真正在用】的物品色（6 位 hex）：Vars.content.item(name).color；物品不存在或无色返回 null。 */
   static String loadedItemColor(String var0) {
      try {
         mindustry.type.Item var1 = Vars.content.item(var0);
         if (var1 != null && var1.color != null) {
            return normalizeItemColor(var1.color.toString());
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** 该物品名对应的【工程里】原版 patch 文件（content/items/&lt;名&gt;.json 且不带 type）；没有返回 null。 */
   static Path projectItemPatchFile(ModState var0, String var1) {
      try {
         Path var2 = ModManager.projectRoot(var0).resolve("content").resolve("items").resolve(var1 + ".json");
         if (!Files.isRegularFile(var2)) {
            return null;
         }
         return isVanillaPatch(var2) ? var2 : null;
      } catch (Throwable var3) {
         return null;
      }
   }

   /**
    * 11/18 五改：把「全局物品色」搬回「本矿自有色」，断开矿物与原版物品的联系。
    * 触发条件（只在这种历史遗留里才有）：矿物 json 的 type 还是裸 OreBlock，
    * 且该矿 itemDrop 在工程里存在工具早前生成的原版 patch —— 那份 patch 正是「改一个矿、别的矿和原版矿一起变色」的根源。
    * 动作：oreColor = patch 里的颜色、type = newtest.ColorOreBlock、删除那份 patch（原版物品恢复默认色）。
    * 返回迁移用的颜色；不满足条件返回 null（不写任何文件）。
    */
   static String migrateOreOwnColor(ModState var0, Path var1) {
      if (var0 == null || var1 == null) {
         return null;
      }
      try {
         JsonValue var2 = new JsonReader().parse(Files.readString(var1, StandardCharsets.UTF_8));
         if (var2 == null) {
            return null;
         }
         String var3 = var2.getString("type", "");
         if (!var3.trim().equalsIgnoreCase("OreBlock")) {
            return null;
         }
         String var4 = var2.getString("itemDrop", "").trim();
         if (var4.isEmpty()) {
            return null;
         }
         Path var5 = projectItemPatchFile(var0, var4);
         if (var5 == null) {
            return null;
         }
         String var6 = normalizeItemColor(new JsonReader().parse(Files.readString(var5, StandardCharsets.UTF_8)).getString("color", ""));
         if (var6 == null || !writeOreColor(var0, var1, var6)) {
            return null;
         }
         Files.deleteIfExists(var5);
         return var6;
      } catch (Throwable var7) {
         return null;
      }
   }

   /**
    * 11/18 修复（原版铜矿与编辑矿物混淆）：清掉工程里所有「无 type 的原版物品补丁」。
    * 补丁（content/items/<物品名>.json 且没有 type）会被引擎 patch 到【原版 Item 本体】上
    * （ContentParser.parser() :1023-1036 + locate() :1179-1182 先查原名），
    * 是「改一个矿 → 原版铜矿 / 所有掉该物品的矿一起变色」的根源。
    * 处理：先把补丁里的 color 搬给引用该物品、且还没有自有色的矿（裸 OreBlock → ColorOreBlock + oreColor），
    * 再删除补丁文件 ⇒ 原版物品恢复默认色，各矿保持自己的颜色（已有 oreColor 的矿不覆盖）。
    * @return 删除的补丁数
    */
   static int cleanupAllVanillaItemPatches(ModState var0) {
      int var1 = 0;
      try {
         Path var2 = ModManager.projectRoot(var0);
         Path var3 = var2.resolve("content").resolve("items");
         Path var4 = var2.resolve("content").resolve("blocks");
         if (!Files.isDirectory(var3)) {
            return 0;
         }
         List<Path> var5 = new ArrayList<>();
         try (java.util.stream.Stream<Path> var6 = Files.list(var3)) {
            var6.filter(var7 -> var7.getFileName().toString().toLowerCase().endsWith(".json")).forEach(var5::add);
         }
         for (Path var8 : var5) {
            String var9 = var8.getFileName().toString();
            var9 = var9.substring(0, var9.length() - 5);
            if (!isVanillaPatch(var8)) {
               continue;
            }
            String var10 = null;
            try {
               var10 = normalizeItemColor(new JsonReader().parse(Files.readString(var8, StandardCharsets.UTF_8)).getString("color", ""));
            } catch (Throwable ignored) {
            }
            if (var10 != null && Files.isDirectory(var4)) {
               List<Path> var11 = new ArrayList<>();
               try (java.util.stream.Stream<Path> var12 = Files.walk(var4)) {
                  var12.filter(var13 -> var13.getFileName().toString().toLowerCase().endsWith(".json")).forEach(var11::add);
               }
               for (Path var14 : var11) {
                  try {
                     JsonValue var15 = new JsonReader().parse(Files.readString(var14, StandardCharsets.UTF_8));
                     if (var15 == null) {
                        continue;
                     }
                     String var16 = var15.getString("type", "");
                     // 只给「还没自有色」的矿搬色；已是 ColorOreBlock 的矿保留用户自己选的颜色
                     if (var16 == null || !var16.contains("OreBlock") || var16.contains("ColorOreBlock")) {
                        continue;
                     }
                     if (!var9.equals(var15.getString("itemDrop", "").trim())) {
                        continue;
                     }
                     writeOreColor(var0, var14, var10);
                  } catch (Throwable ignored) {
                  }
               }
            }
            try {
               Files.deleteIfExists(var8);
               var1++;
            } catch (Throwable ignored) {
            }
         }
      } catch (Throwable ignored) {
      }
      return var1;
   }

   /**
    * 矿物【自己】的颜色（11/18 用户要求：每个矿独立拥有颜色）。
    * 写进矿物 json 的 oreColor，并把 type 换成工具自带的 newtest.ColorOreBlock
    * （该类的 init() 在父类把 mapColor 设成掉落物色之后，再用 oreColor 覆盖 ⇒ 一矿一色，互不影响）。
    * 只动这一个 json，不碰任何物品（原版/工程物品色都不变），所以不会牵连别的矿。
    */
   static boolean writeOreColor(ModState var0, Path var1, String var2) {
      String var3 = normalizeItemColor(var2);
      if (var1 == null || var3 == null) {
         return false;
      }
      try {
         JsonValue var4 = new JsonReader().parse(Files.readString(var1, StandardCharsets.UTF_8));
         if (var4 == null) {
            return false;
         }
         // 换成本矿自带颜色的矿石类（与 AnimWall 等同一机制：打包时该类会随 jar 带出）
         JsonValue var5 = var4.get("type");
         if (var5 != null) {
            var5.set("newtest.ColorOreBlock");
         } else {
            var4.addChild("type", new JsonValue("newtest.ColorOreBlock"));
         }
         JsonValue var6 = var4.get("oreColor");
         if (var6 != null) {
            var6.set(var3);
         } else {
            var4.addChild("oreColor", new JsonValue(var3));
         }
         Files.write(var1, var4.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         // 断开与物品的联系：该矿 itemDrop 若还留着工具早前生成的原版 patch（全局染色），一并删掉
         try {
            String var7 = var4.getString("itemDrop", "").trim();
            if (!var7.isEmpty() && var0 != null) {
               Path var8 = projectItemPatchFile(var0, var7);
               if (var8 != null) {
                  Files.deleteIfExists(var8);
               }
            }
         } catch (Throwable ignored) {
         }
         return true;
      } catch (Throwable var9) {
         return false;
      }
   }

   /** 矿物当前的自有颜色：优先 json 的 oreColor，没有则回落掉落物品色（原版行为）。 */
   static String currentOreColor(JsonValue var0, ModState var1, String var2) {
      try {
         String var3 = var0 == null ? null : normalizeItemColor(var0.getString("oreColor", ""));
         if (var3 != null) {
            return var3;
         }
      } catch (Throwable ignored) {
      }
      return currentItemColor(var1, var2);
   }

   /** 把颜色写进物品 color：工程里有该物品 json 就改它；只有原版物品则写一份引擎 patch。 */
   static boolean writeItemColor(ModState var0, String var1, String var2) {
      String var4 = normalizeItemColor(var2);
      String var8 = var1 == null ? "" : var1.trim();
      if (var0 == null || var4 == null || var8.isEmpty()) {
         return false;
      }
      Path var3 = projectItemFile(var0, var8);
      if (var3 == null) {
         return writeVanillaItemColorPatch(var0, var8, var4);
      }
      try {
         JsonValue var5 = new JsonReader().parse(Files.readString(var3, StandardCharsets.UTF_8));
         if (var5 == null) {
            return false;
         }
         JsonValue var6 = var5.get("color");
         if (var6 != null) {
            var6.set(var4);
         } else {
            var5.addChild("color", new JsonValue(var4));
         }
         Files.write(var3, var5.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         return true;
      } catch (Throwable var7) {
         return false;
      }
   }

   /**
    * 原版物品改色（11/18「打破颜色固定」）。
    * 引擎事实（ContentParser.java:1026 / :1023）：mod 里的 content/items/&lt;名&gt;.json 【不带 type】时，
    * 解析器先 locate(ContentType.item, 名) 命中原版 Item，再把文件里写了的字段补到这个实例上（patch）。
    * 所以只写 {"color":"rrggbb"} 就能改原版物品颜色；代价是这局里所有用该物品色的地方一起变
    * （矿石小地图底块、钻机采出图标/粒子、物品图标），这正是「破限」本身。
    * 物品名不存在时返回 false：不能凭空造 json，否则游戏把它当新物品解析并报错。
    */
   static boolean writeVanillaItemColorPatch(ModState var0, String var1, String var2) {
      // 11/18 修复（原版铜矿与编辑矿物混淆）：不再给原版物品写「无 type 补丁」。
      // 引擎事实：ContentParser.parser()（反编译 :1023-1036）在 allowPatching && locate() != null 时
      // 不新建内容，而是直接复用【已存在】的实例（locate 先查原名 ⇒ 命中原版），再 readFields 写字段；
      // 所以 content/items/copper.json 这种 {"color":...}（无 type）改的是原版 Item 本体，
      // 原版铜矿 / 其它掉 copper 的矿 / 钻机矿斑粒子会一起变色。
      // 颜色改由每个矿自己的 oreColor（newtest.ColorOreBlock）承载；原版物品色一律不动。
      return false;
   }

   /** content/items 下的文件是不是「原版 patch」：没有 type 字段（引擎按补丁处理，不新建内容）。 */
   static boolean isVanillaPatch(Path var0) {
      if (var0 == null) {
         return false;
      }
      try {
         JsonValue var1 = new JsonReader().parse(Files.readString(var0, StandardCharsets.UTF_8));
         String var2 = var1 == null ? null : var1.getString("type", null);
         return var2 == null || var2.isEmpty();
      } catch (Throwable var3) {
         return false;
      }
   }

   /**
    * 【矿物参数】区。
    * 引擎事实（OreBlock.java / Drill.java）：
    *   · OreBlock 继承 OverlayFloor → 画在地面之上、建筑之下（建筑盖住矿）⇒ 天生「覆盖地面」；
    *   · Floor.load() 按 variants 找 &lt;name&gt;1/2/3 三张透明矿脉图，缺图 = 48×48 error 贴图；
    *   · 开采产出 = itemDrop；能否被某级钻头挖 = itemDrop.hardness &lt;= Drill.tier（这就是「矿物等级」）。
    */
   private static void renderOreSection(Table var0, JsonValue var1, ModState var2, List<ParamEditorUI.FieldEdit> var3) {
      sectionHeader(var0, "【矿物参数】type=OreBlock（覆盖地面、被建筑盖住）");
      sectionHint(var0,
         "矿物不是实体方块：引擎把 OreBlock 画在地面之上、建筑之下（建筑会盖住矿）。"
         + "贴图必须是【透明底矿脉图】，文件名 <名字>1 / <名字>2 / <名字>3 三张变体（引擎随机取一张）；"
         + "拿一整块墙图当矿物，进图就是一块盖住地面的灰方块。");

      // 11/8：矿物是 floor/overlay，引擎恒按 1 格画；size>1 的多格 floor 会让贴图与占地错乱
      // （用户工程里的 111111111-ore.json 就带着 size:5）。这里直接给一键改回 1×1。
      int varSize = var1.getInt("size", 1);
      if (varSize > 1) {
         Table varSizeRow = new Table();
         varSizeRow.left();
         varSizeRow.add("[red]当前 size=" + varSize + "：矿物是覆盖在地面上的矿脉，必须是 1×1（多格会让贴图和占地错乱）。[]")
            .left().wrap().width(UIUtil.fitW(480.0F)).padRight(6.0F);
         B.button(varSizeRow, "改为 1×1", "Set 1x1", () -> {
            JsonValue varS = var1.get("size");
            if (varS != null) {
               varS.set(1L, null);
            } else {
               var1.addChild("size", new JsonValue(1L));
            }
            toast("已改成 1×1，点保存落盘", 2.0F);
         }, 110.0F, 34.0F);
         var0.add(varSizeRow).left().padBottom(2.0F);
         var0.row();
      }

      Table var4 = new Table();
      var4.left();
      var4.add("掉落物品 itemDrop（开采后得到的物品）").left().padRight(6.0F);
      TextField var5 = new TextField(var1.getString("itemDrop", ""));
      var5.setMessageText("如 copper / 111111111-myitem");
      var5.setMaxLength(64);
      var4.add(var5).width(220.0F).height(34.0F).padRight(4.0F);
      ParamEditorUI.FieldEdit var6 = new ParamEditorUI.FieldEdit();
      var6.name = "itemDrop";
      var6.tf = var5;
      var3.add(var6);
      pickButton(var4, "选物品", "Pick Item", "items", var7 -> var5.setText(var7));
      var0.add(var4).left().padBottom(2.0F);
      var0.row();

      Label var8 = new Label("");
      Runnable var9 = () -> var8.setText(hardnessHint(var2, var5.getText().trim()));
      try {
         var9.run();
      } catch (Throwable ignored) {
      }
      var0.add(var8).left().wrap().width(UIUtil.fitW(660.0F)).padBottom(2.0F);
      var0.row();

      Table var10 = new Table();
      var10.left();
      var10.add("矿物等级 = 掉落物品硬度(0-10，钻头 tier ≥ 它才挖得动)").left().padRight(6.0F);
      TextField var11 = new TextField(String.valueOf(Math.max(0.0F, currentHardness(var2, var1.getString("itemDrop", "")))));
      var11.setMaxLength(6);
      var10.add(var11).width(70.0F).height(34.0F).padRight(4.0F);
      B.button(var10, "写入物品硬度", "Apply Level", () -> {
         String var12 = var5.getText().trim();
         try {
            float var13 = Float.parseFloat(var11.getText().trim());
            if (writeItemHardness(var2, var12, var13)) {
               toast("已把物品 " + var12 + " 的硬度(矿物等级)改为 " + var13, 2.0F);
               var9.run();
            } else {
               toast("只有本工程 content/items 下的物品能改硬度；原版物品(" + var12 + ")硬度固定", 3.0F);
            }
         } catch (Exception var14) {
            toast("硬度要填数字(0-10): " + var14, 3.0F);
         }
      }, 130.0F, 34.0F);
      var0.add(var10).left().padBottom(2.0F);
      var0.row();
      sectionHint(var0, "提示：原版判定写在 Drill.java:185 —— `drop.hardness > tier` 的矿，该钻头永远挖不到。"
         + "所以「矿物等级」= 掉落物品的硬度，不是方块自己的字段。");

      // 11/18 用户要求「矿物编辑：钻机挖掘时颜色」。
      // 这个颜色不是方块的字段：Drill.java:373 画采出物图标用 Draw.color(dominantItem.color)、
      // :324 挖矿粒子也用 dominantItem.color ⇒ 挖掘时看到的颜色 = 掉落物品 itemDrop 的颜色。
      // 所以这里直接读写 content/items/<物品>.json 的 color：工程物品改自己的 json，
      // 原版物品写一份只含 color 的 patch（引擎 ContentParser 会补到原版 Item 上）。
      // 11/18 二次：改用「水方块」那套成熟颜色控件（真色块方块 + 选色里的 RGB 滑块），与贴图页同一条实现。
      Runnable varColorRefresh = ContentPreviewUI.renderItemColorRow(var0, var2, () -> var5.getText().trim(),
         "钻机挖掘颜色(掉落物品色)");
      // itemDrop 改了要同步刷新：等级提示 + 颜色色块（色块跟着新物品走）
      var5.changed(() -> {
         var9.run();
         varColorRefresh.run();
      });
      sectionHint(var0, "挖掘色 = 小地图色块 = 掉落物品(itemDrop)的颜色（同一份数据，改一处两处一起变）；"
         + "写盘后需重新加载模组才在游戏内生效。原版物品（如 copper）改色会生成 content/items/<物品>.json 的 patch，"
         + "加载模组时就地改原版物品色 ⇒ 全游戏里该物品色都跟着变。详见「贴图」页顶部「帮助」的「挖掘 / 小地图色块」一节。");

      Table var15 = new Table();
      var15.left();
      int varVariants = var1.getInt("variants", 3);
      var15.add("[lightgray]变体数 variants = " + varVariants + "（= 分贴图数，自动，无需手改）[/]").left().padRight(8.0F);
      fieldRowInline(var15, var3, var1, "oreScale", "生成规模 oreScale");
      fieldRowInline(var15, var3, var1, "oreThreshold", "生成阈值 oreThreshold");
      var0.add(var15).left().padBottom(2.0F);
      var0.row();

      Table var16 = new Table();
      var16.left();
      boolToggleBordered(var16, var3, var1, "oreDefault", "默认生成");
      boolToggleBordered(var16, var3, var1, "wallOre", "墙壁状矿物");
      boolToggleBordered(var16, var3, var1, "playerUnmineable", "玩家不可开采");
      var0.add(var16).left().padBottom(2.0F);
      var0.row();
   }

   /** 横向排版的数值字段（一行塞多个，省高度） */
   private static void fieldRowInline(Table var0, List<ParamEditorUI.FieldEdit> var1, JsonValue var2, String var3, String var4) {
      ParamEditorUI.FieldEdit var5 = new ParamEditorUI.FieldEdit();
      var5.name = var3;
      JsonValue var6 = var2.get(var3);
      if (var6 != null) {
         var5.isBool = var6.isBoolean();
         var5.isLong = var6.isLong();
         var5.isDouble = var6.isDouble();
      } else {
         var5.isDouble = true;
      }
      var5.tf = new TextField(var6 == null ? "" : var6.asString());
      var5.tf.setMaxLength(20);
      if (var3.equals("variants")) {
         var0.add("变体数 variants").left().padRight(3.0F);
      }
      var0.add(var5.tf).width(66.0F).height(34.0F).padRight(6.0F);
      var1.add(var5);
      if (var4 != null) {
         var0.add(var4).left().padRight(3.0F);
      }
   }

   /** 横向排版的布尔开关 */
   /** 同一套原版圆形勾选按钮的行内版本（场域总开关 / 护盾 / 治愈…：一行摆多个开关）。 */
   private static void boolRowInline(Table var0, List<ParamEditorUI.FieldEdit> var1, JsonValue var2, String var3, String var4) {
      ParamEditorUI.FieldEdit var5 = new ParamEditorUI.FieldEdit();
      var5.name = var3;
      var5.isBool = true;
      boolean var6 = var2.getBoolean(var3, false);
      var5.tf = new TextField(String.valueOf(var6));
      CheckBox var8 = new CheckBox(var4, Styles.defaultCheck);
      var8.setChecked(var6);
      var8.changed(() -> var5.tf.setText(String.valueOf(var8.isChecked())));
      var0.add(var8).height(34.0F).padRight(8.0F).left();
      var1.add(var5);
   }

   /**
    * 横向布尔开关：改用原版设置页那套「圆形勾选按钮」（Styles.defaultCheck）——空心圈=关、实心圈=开，
    * 不再用自绘白边/黄边的 TextButton（那套边框在游戏里几乎看不见，开关开还是关根本没有反馈）。
    * 改动写回 FieldEdit 落盘；返回落盘用的隐藏输入框（预览要实时读开关状态）。
    */
   private static TextField boolToggleBordered(Table var0, List<ParamEditorUI.FieldEdit> var1, JsonValue var2, String var3, String var4) {
      boolean var5 = var2.getBoolean(var3, false);
      ParamEditorUI.FieldEdit var6 = new ParamEditorUI.FieldEdit();
      var6.name = var3;
      var6.isBool = true;
      var6.tf = new TextField(String.valueOf(var5)); // 仅作落盘载体，不挂界面
      CheckBox var7 = new CheckBox(var4, Styles.defaultCheck);
      var7.setChecked(var5);
      var7.changed(() -> var6.tf.setText(String.valueOf(var7.isChecked())));
      // 宽度交给 CheckBox 自己算（圆钮 + 文字），固定 150 会把「雾效 drawNoise」「玩家不可开采」这类长标签裁掉
      var0.add(var7).height(34.0F).padRight(6.0F).left();
      var1.add(var6);
      return var6.tf;
   }

   // ---------------------------- 加成方块 ----------------------------

   /** 一组加成参数：标题 + 若干数值行 [+ 布尔行] */
   private static void buffGroup(Table var0, JsonValue var1, List<ParamEditorUI.FieldEdit> var2,
                                 String var3, String[][] var4, String[][] var5) {
      var0.add("[accent]" + var3 + "[/]").left().padTop(8.0F);
      var0.row();
      Table var6 = new Table();
      var6.left();
      int var12 = 0;
      for (String[] var7 : var4) {
         Table var8 = new Table();
         var8.left();
         var8.add(var7[1] + "  " + var7[0]).left().padRight(6.0F);
         ParamEditorUI.FieldEdit var9 = new ParamEditorUI.FieldEdit();
         var9.name = var7[0];
         JsonValue var10 = var1.get(var7[0]);
         if (var10 != null) {
            var9.isBool = var10.isBoolean();
            var9.isLong = var10.isLong();
            var9.isDouble = var10.isDouble();
         } else {
            var9.isDouble = true;
         }
         var9.tf = new TextField(var10 == null ? "" : var10.asString());
         var9.tf.setMaxLength(20);
         var8.add(var9.tf).width(110.0F).height(34.0F);
         var6.add(var8).left().padRight(10.0F);
         var2.add(var9);
         if (++var12 % 3 == 0) {
            var6.row();
         }
      }
      var6.row();
      if (var5 != null) {
         for (String[] var11 : var5) {
            boolRowInline(var6, var2, var1, var11[0], var11[1]);
         }
      }
      var0.add(var6).left().padBottom(2.0F);
      var0.row();
   }

   /**
    * 【加成方块】区：护盾 → 治愈 → 加速，三段依次排列、各自参数一次列全（不再出现「缺字段才补」和被截断的情况）。
    * 引擎字段已按 ForceProjector / MendProjector / OverdriveProjector 反编译源码逐条核对。
    */
   private static void renderBuffSection(Table var0, JsonValue var1, Path var2,
                                        List<ParamEditorUI.FieldEdit> var3, String var4, Runnable var5) {
      if (isTripleBuff(var4)) {
         // 11/20 场域重构（用户指令）：三效合一块的场域形状/开关/强度，以及消耗系列参数，
         //   全部集中到「贴图音频动画场域」页（【场域】区 + 【消耗资源】区），本页不再重复输入框。
         //   json 里既有值原样保留：这些键不再登记 FieldEdit ⇒ 保存时既不删也不覆盖，只由贴图页写。
         sectionHeader(var0, "【加成方块参数】场域 / 消耗参数已迁移到「贴图音频动画场域」页");
         sectionHint(var0, "该方块的场（形状/边数/半径/旋转/XY 偏移、盾/愈/速/态 及强度）"
            + "与资源消耗（电力 / 固体 / 液体 / 气体）统一在「贴图音频动画场域」页编辑；"
            + "本页不再重复这些输入框，避免两处改动互相覆盖。");
         return;
      }

      sectionHeader(var0, "【加成方块参数】场域 —— 护盾 / 治愈 / 加速 / 状态 由同一个场同时提供");

      // 11/10 护盾朝向：单独一个可编辑输入框，是这个参数唯一的编辑入口。
      // 字段不存在时预填 0；用户清空输入框时按 0 落盘（emptyAs），保证默认永远是 0 度。
      Table rot = new Table();
      rot.left();
      final TextField rotField = shieldRotationRow(rot, var3, var1);
      B.button(rot, "填 0（原版朝向）", "TripleBuff", () -> rotField.setText("0"), 190.0F, 34.0F).padLeft(8.0F);
      var0.add(rot).left().padBottom(2.0F);
      var0.row();
      sectionHint(var0, "可直接编辑，默认 0 度。原版 force-projector 不写 shieldRotation → 用构造器默认值 0 度，六边形护盾不倾斜；"
         + "工具早期模板误写成 6.0，护盾就歪 6 度。单位是「度」：Lines.poly / Fill.poly 用它画形状，"
         + "Intersector.isInRegularPolygon 用它判子弹与爆炸命中，三处共用同一个角度，改它只影响朝向、不影响强度。");

      Table var6 = new Table();
      var6.left();
      if (isTripleBuff(var4)) {
         var6.add("[accent]场域效果开关：").left().padRight(6.0F);
         boolRowInline(var6, var3, var1, "enableField", "场域总开关");
         boolRowInline(var6, var3, var1, "enableShield", "护盾");
         boolRowInline(var6, var3, var1, "enableMend", "治愈");
         boolRowInline(var6, var3, var1, "enableOverdrive", "加速");
         boolRowInline(var6, var3, var1, "enableStatus", "状态");
      } else {
         var6.add("当前是旧的单效果方块 [accent]" + var4 + "[]：").left().padRight(6.0F);
         B.button(var6, "升级为场域方块", "TripleBuff", () -> {
            if (upgradeToTripleBuff(var1, var2, var3)) {
               var5.run();
            }
         }, 190.0F, 40.0F);
      }
      var0.add(var6).left().padBottom(2.0F);
      var0.row();
      sectionHint(var0, "场域方块由工具自带类 newtest.TripleBuffProjector 实现：一个「场」同时提供 护盾(挡伤害)、治愈(修方块)、"
         + "加速(提生产)、状态(给场内单位)，四种效果由同一个方块同一帧一起执行。整个场只有一个形状与一个半径，"
         + "形状/状态在「贴图音频编辑」的【场域】区设置，这里调各效果的强度与开关。"
         + "（打包时该类会自动打进生成模组）");

      buffGroup(var0, var1, var3, "护盾 ForceProjector（场挡伤害）", new String[][]{
         {"radius", "场半径(1格=8)"},
         {"sides", "多边形边数(场形状=正多边形时)"},
         {"shieldHealth", "护盾生命"},
         {"cooldownNormal", "常规冷却倍率"},
         {"cooldownLiquid", "有冷却液冷却"},
         {"cooldownBrokenBase", "破损基础冷却"},
         {"coolantConsumption", "冷却液消耗"},
         {"phaseUseTime", "相位激活时长(帧)"},
         {"phaseRadiusBoost", "相位半径提升"},
         {"phaseShieldBoost", "相位护盾提升"},
         {"crashDamageMultiplier", "撞击伤害倍率"}
      }, new String[][]{{"consumeCoolant", "消耗冷却液"}});

      buffGroup(var0, var1, var3, "治愈 MendProjector（修方块）", new String[][]{
         {"reload", "回复间隔(帧)"},
         {"healPercent", "每次回复百分比"},
         {"phaseBoost", "相位治愈提升"},
         {"phaseRangeBoost", "相位范围提升"},
         {"useTime", "相位激活时长(帧)"}
      }, null);

      buffGroup(var0, var1, var3, "加速 OverdriveProjector（提生产）", new String[][]{
         {"reload", "刷新间隔(帧)"},
         {"speedBoost", "加速倍率(1.5=+50%)"},
         {"speedBoostPhase", "相位加速倍率"},
         {"phaseRangeBoost", "相位范围提升"},
         {"useTime", "相位激活时长(帧)"}
      }, new String[][]{{"hasBoost", "可叠加相位"}});
   }

   /** 某一类加成方块在引擎里真实拥有的字段（ForceProjector / MendProjector / OverdriveProjector 反编译核对） */
   static java.util.Set<String> buffKeysOf(String var0) {
      java.util.Set<String> var1 = new java.util.HashSet<>();
      if (isTripleBuff(var0)) {
         // 三合一类同时拥有三套字段，全部保留
         var1.addAll(BUFF_KEYS);
      } else if ("ForceProjector".equals(var0)) {
         var1.add("radius");
         var1.add("sides");
         var1.add("shieldHealth");
         var1.add("shieldRotation");
         var1.add("cooldownNormal");
         var1.add("cooldownLiquid");
         var1.add("cooldownBrokenBase");
         var1.add("coolantConsumption");
         var1.add("consumeCoolant");
         var1.add("phaseUseTime");
         var1.add("phaseRadiusBoost");
         var1.add("phaseShieldBoost");
         var1.add("crashDamageMultiplier");
      } else if ("MendProjector".equals(var0)) {
         var1.add("reload");
         var1.add("range");
         var1.add("healPercent");
         var1.add("phaseBoost");
         var1.add("phaseRangeBoost");
         var1.add("useTime");
      } else if ("OverdriveProjector".equals(var0)) {
         var1.add("reload");
         var1.add("range");
         var1.add("speedBoost");
         var1.add("speedBoostPhase");
         var1.add("phaseRangeBoost");
         var1.add("useTime");
         var1.add("hasBoost");
      }
      return var1;
   }

   /**
    * 各类型加成方块的缺省参数（取原版同名方块的量级，syncBuffType 里切换类型时字段
    * 「json 没有、缓存也没有」就补这里）。没有缺省值，治愈/加速方块切出来就是
    * 「零参数零效果」——游戏里表现为完全不生效，看起来像被互斥掉了一样。
    */
   static String defaultBuffValue(String var0, String var1) {
      if (isTripleBuff(var0)) {
         // 三合一：三段参数一次补齐（护盾沿用 ForceProjector，治愈/加速取原版量级）
         switch (var1) {
            case "radius": return "110.0";
            case "sides": return "6";
            case "shieldHealth": return "1000.0";
            case "shieldRotation": return "0.0";
            case "cooldownNormal": return "0.1";
            case "cooldownLiquid": return "1.5";
            case "cooldownBrokenBase": return "0.05";
            case "coolantConsumption": return "0.5";
            case "phaseUseTime": return "420.0";
            case "phaseRadiusBoost": return "60.0";
            case "phaseShieldBoost": return "120.0";
            case "crashDamageMultiplier": return "1.5";
            case "reload": return "60.0";
            case "range": return "80.0";
            case "healPercent": return "12.0";
            case "phaseBoost": return "12.0";
            case "phaseRangeBoost": return "40.0";
            case "useTime": return "420.0";
            case "speedBoost": return "1.5";
            case "speedBoostPhase": return "2.0";
            case "enableShield": return "true";
            case "enableMend": return "true";
            case "enableOverdrive": return "true";
            case "hasBoost": return "true";
            default: return null;
         }
      }
      if ("ForceProjector".equals(var0)) {
         switch (var1) {
            case "radius": return "110.0";
            case "sides": return "6";
            case "shieldHealth": return "1000.0";
            case "shieldRotation": return "0.0";
            case "cooldownNormal": return "0.1";
            case "cooldownLiquid": return "1.5";
            case "cooldownBrokenBase": return "0.05";
            case "coolantConsumption": return "0.5";
            case "phaseUseTime": return "420.0";
            case "phaseRadiusBoost": return "60.0";
            case "phaseShieldBoost": return "120.0";
            case "crashDamageMultiplier": return "1.5";
            default: return null;
         }
      } else if ("MendProjector".equals(var0)) {
         switch (var1) {
            case "reload": return "20.0";
            case "range": return "80.0";
            case "healPercent": return "12.0";
            case "phaseBoost": return "2.0";
            case "phaseRangeBoost": return "40.0";
            case "useTime": return "60.0";
            default: return null;
         }
      } else if ("OverdriveProjector".equals(var0)) {
         switch (var1) {
            case "reload": return "30.0";
            case "range": return "80.0";
            case "speedBoost": return "1.5";
            case "speedBoostPhase": return "2.0";
            case "phaseRangeBoost": return "20.0";
            case "useTime": return "60.0";
            default: return null;
         }
      }
      return null;
   }

   /** 从 content/blocks/x.json 反推工程根目录（找到名为 content 的父目录再上跳一层）。 */
   static Path projectRootOf(Path var0) {
      try {
         Path var1 = var0.toAbsolutePath().getParent();
         while (var1 != null) {
            Path var2 = var1.getFileName();
            if (var2 != null && "content".equals(var2.toString())) {
               return var1.getParent();
            }
            var1 = var1.getParent();
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** 加成方块「类型切换时的字段旁路缓存」：不属于当前类型的字段存这里，切回去能还原（不污染 json）。 */
   static Path paramCacheFile(Path var0) {
      Path var1 = projectRootOf(var0);
      if (var1 == null) {
         return null;
      }
      return var1.resolve("moddata").resolve("paramcache").resolve(var0.getFileName().toString());
   }

   /**
    * 把加成方块的 json 字段同步到「当前 type」：
    *   - 不属于当前类型的加成字段挪进旁路缓存（moddata/paramcache）并删除，json 里只剩引擎认识的字段（不刷 Unknown field 警告）；
    *   - 当前类型缺的字段从缓存还原，三段参数的值一个都不丢，切来切去还在。
    * 保存与切换类型都会调它，保证无论怎么改 type，json 都不会再混写护盾/治愈/加速字段。
    */
   static void syncBuffType(JsonValue var0, String var3, Path var1) {
      try {
         java.util.Set<String> var4 = buffKeysOf(var3);
         JsonValue var5 = null;
         Path var6 = paramCacheFile(var1);
         if (var6 != null && Files.isRegularFile(var6)) {
            try {
               var5 = new JsonReader().parse(Files.readString(var6, StandardCharsets.UTF_8));
            } catch (Throwable ignored) {
            }
         }
         if (var5 == null || !var5.isObject()) {
            var5 = new JsonValue(ValueType.object);
         }
         // 目标类型没有的加成字段：搬进缓存
         for (String var7 : BUFF_KEYS) {
            if (var4.contains(var7)) {
               continue;
            }
            JsonValue var8 = var0.get(var7);
            if (var8 != null) {
               var5.remove(var7);
               var5.addChild(var7, new JsonValue(var8.toJson(OutputType.json)));
               var0.remove(var7);
            }
         }
         // 目标类型要的字段：json 里没有就从缓存还原；缓存也没有（比如刚从护盾默认块切过来，
         // 缓存里只存过护盾字段）→ 补一份该类型的缺省参数。
         // 没有这一步，切到治愈/加速的方块会一个功能参数都没有（healPercent/speedBoost 等全缺），
         // 游戏里毫无效果——这正是「只有护盾能用、另外两种不显现」的根因。
         for (String var9 : var4) {
            if (!var0.has(var9) && var5.has(var9)) {
               try {
                  var0.addChild(var9, new JsonReader().parse(var5.getString(var9, "0")));
               } catch (Throwable ignored) {
               }
            } else if (!var0.has(var9)) {
               String var10 = defaultBuffValue(var3, var9);
               if (var10 != null) {
                  var0.addChild(var9, new JsonValue(var10));
               }
            }
         }
         if (var6 != null) {
            try {
               Files.createDirectories(var6.getParent());
               Files.write(var6, var5.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
            } catch (Throwable ignored) {
            }
         }
      } catch (Throwable ignored) {
      }
   }

   /**
    * 切换加成类型：先把界面输入写回 json，再按目标类型清理/还原字段（syncBuffType），并把 -top 顶图换成对应类型。
    * 这样 json 里只剩引擎认识的字段（不再刷 Unknown field 'radius' 这类警告），三段参数的值一个都不丢。
    */
   static boolean switchBuffTypeKeep(JsonValue var0, Path var1, List<ParamEditorUI.FieldEdit> var2, String var3) {
      try {
         applyFieldEdits(var0, var2);
         syncBuffType(var0, var3, var1);
         var0.remove("type");
         var0.addChild("type", new JsonValue(var3));
         // 切换类型后，对应的 -top 顶图也换成该类型的原版顶图（加速特效/护盾闪光依赖它）
         Path proot = projectRootOf(var1);
         if (proot != null) {
            String bname = var1.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            String bsub = var1.getParent() != null ? var1.getParent().getFileName().toString() : "";
            PaintUI.ensureBuffTop(proot, bsub, bname, var3);
         }
         Files.write(var1, var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         toast("已切换为 " + var3 + "（三段参数的值都保留，另一个类型的参数存在 moddata/paramcache 里）", 2.5F);
         return true;
      } catch (Exception var10) {
         toast("切换失败: " + var10, 3.0F);
         return false;
      }
   }

   /**
    * 把历史上的单效果加成方块（ForceProjector / MendProjector / OverdriveProjector）
    * 一键升级成三效合一类：换 type、补齐三段参数、补 -top 顶图后落盘。
    * 这样已经建好的方块不用删掉重建，重新导出就能同时拥有三种效果。
    */
   static boolean upgradeToTripleBuff(JsonValue var0, Path var1, List<ParamEditorUI.FieldEdit> var2) {
      try {
         applyFieldEdits(var0, var2);
         var0.remove("type");
         var0.addChild("type", new JsonValue(TRIPLE_BUFF_TYPE));
         syncBuffType(var0, TRIPLE_BUFF_TYPE, var1);
         Path proot = projectRootOf(var1);
         if (proot != null) {
            String bname = var1.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            String bsub = var1.getParent() != null ? var1.getParent().getFileName().toString() : "";
            PaintUI.ensureBuffTop(proot, bsub, bname, "ForceProjector");
         }
         Files.write(var1, var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         toast("已升级为场域方块：护盾+治愈+加速+状态同场生效（重新导出模组后生效）", 3.0F);
         return true;
      } catch (Exception e) {
         toast("升级失败: " + e, 3.0F);
         return false;
      }
   }

   /**
    * 护盾旋转角的独立可编辑输入框（该参数唯一的编辑入口，护盾分组里不再重复出现）。
    * 原版 ForceProjector 构造器 shieldRotation=0.0f：字段缺失时输入框显示 "0"，
    * 用户清空时也按 0 落盘（FieldEdit.emptyAs），所以「默认 0」在任何情况下都成立。
    */
   private static TextField shieldRotationRow(Table var0, List<ParamEditorUI.FieldEdit> var1, JsonValue var2) {
      ParamEditorUI.FieldEdit e = new ParamEditorUI.FieldEdit();
      e.name = "shieldRotation";
      e.isDouble = true;
      e.isLong = false;
      e.isBool = false;
      e.emptyAs = "0";
      JsonValue v = var2.get("shieldRotation");
      e.tf = new TextField(v == null ? "0" : v.asString());
      e.tf.setMaxLength(24);
      Table row = new Table();
      row.left();
      row.add("[accent]护盾旋转角(度)[]  shieldRotation = ").left().padRight(6.0F);
      row.add(e.tf).width(120.0F).height(34.0F);
      row.add(" 度").left();
      var0.add(row).left();
      var1.add(e);
      return e.tf;
   }

   /** 把 FieldEdit 列表里的值按 json 原类型写回根节点（save() 与切换/升级共用同一套规则）。 */
   static void applyFieldEdits(JsonValue var0, List<ParamEditorUI.FieldEdit> var1) {
      for (ParamEditorUI.FieldEdit e : var1) {
         applyOneEdit(var0, e);
      }
   }

   /**
    * 单个输入框的写回规则，save() 与 applyFieldEdits() 共用，避免两条链路行为不一致。
    * emptyAs 非 null 时：输入框留空不删字段，而是按这个默认值兜底写入（护盾旋转角 = "0"）。
    */
   private static void applyOneEdit(JsonValue root, ParamEditorUI.FieldEdit e) {
      JsonValue cur = root.get(e.name);
      String text = e.tf.getText().trim();
      double scale = e.seconds ? 60.0 : 1.0;
      try {
         if (cur == null) {
            if (!text.isEmpty()) {
               if (e.isBool) {
                  root.addChild(e.name, new JsonValue(Boolean.parseBoolean(text)));
               } else if (e.isLong) {
                  root.addChild(e.name, new JsonValue(Math.round(Long.parseLong(text) * scale)));
               } else if (e.isDouble) {
                  root.addChild(e.name, new JsonValue(Double.parseDouble(text) * scale));
               } else {
                  root.addChild(e.name, new JsonValue(text));
               }
            } else if (e.emptyAs != null) {
               root.addChild(e.name, new JsonValue(Double.parseDouble(e.emptyAs)));
            }
         } else if (text.isEmpty()) {
            if (e.emptyAs != null) {
               cur.set(Double.parseDouble(e.emptyAs), null);
            } else {
               root.remove(e.name);
            }
         } else if (e.isBool) {
            cur.set(Boolean.parseBoolean(text));
         } else if (e.isLong) {
            cur.set(Math.round(Long.parseLong(text) * scale), null);
         } else if (e.isDouble) {
            cur.set(Double.parseDouble(text) * scale, null);
         } else {
            cur.set(text);
         }
      } catch (Exception ignored) {
      }
   }

   // ---------------------------- 单位制造厂 ----------------------------

   /**
    * 【单位制造厂 / 重构机】区。
    * 引擎事实（UnitFactory.java / Reconstructor.java / PayloadBlock.java 逐行核对）：
    *   · UnitFactory: plans(UnitPlan: unit/time/requirements) + capacities；【没有任何尺寸上限字段】。
    *   · 单位从方块中心沿【建造朝向 rotation】移出（PayloadBlock.moveOutPayload: trns(rotdeg(), size*8/2)）。
    *   · 升级（旧单位→新单位）只有 Reconstructor 能做：constructTime + upgrades(Seq&lt;UnitType[]&gt;)。
    *     所以「不能用于升级」不是参数漏了，是方块类型选错了 —— 这里直接给切换入口。
    */
   private static void renderFactorySection(Table var0, JsonValue var1, ModState var2, Path var3,
                                            List<ParamEditorUI.FieldEdit> var4, int var5, Runnable var6x) {
      String varType = var1.getString("type", "");
      boolean var6 = isReconstructorType(varType);
      boolean var6m = isMergedFactoryType(varType);
      sectionHeader(var0, "【单位制造厂参数】type=" + varType);
      sectionHint(var0,
         "原版核对结论：UnitFactory / Reconstructor 都【没有单位尺寸限制字段】——"
         + "UnitFactory 只有 plans(单位/耗时/材料)，Reconstructor 只有 constructTime + upgrades。"
         + "本工具的 newtest.AnimUnitFactory 把两套都收进同一台方块、同一页："
         + "plans 走原版制造流水线；constructTime + upgrades 走「送进旧单位 → 原地出新单位」。"
         + "能不能装下由引擎按网格自然表现（占地与单位尺寸大致成正比：3×3 工厂配 1×1~2×2 单位最稳）。"
         + "单位从方块中心沿【建造朝向】移出，方向在「贴图音效」页的总预览里用箭头标出。");

      Table var7 = new Table();
      var7.left();
      var7.add("用途: ").left().padRight(6.0F);
      B.button(var7, "制造+升级（一体）", "UnitFactory", () -> {
         switchFactoryType(var1, var3, var4, "UnitFactory");
         if (var6x != null) var6x.run();
      }, 175.0F, 40.0F).padRight(4.0F);
      B.button(var7, "只要升级（原版重构机）", "Reconstructor", () -> {
         switchFactoryType(var1, var3, var4, "Reconstructor");
         if (var6x != null) var6x.run();
      }, 190.0F, 40.0F);
      var0.add(var7).left().padBottom(2.0F);
      var0.row();

      if (var6 || var6m) {
         fieldRow(var0, var4, var1, "constructTime", "升级耗时(帧，60帧=1秒)");
      }
      // 配方级液体/气体要存在方块自己的液罐里：容量默认 40（类里给的），这里给个可改的入口
      if (var6m) {
         fieldRow(var0, var4, var1, "liquidCapacity", "液体容量 liquidCapacity（配方级液体/气体要它才存得下）");
      }

      // 尺寸校验（编辑器侧提示，不写任何字段）
      sectionHint(var0, sizeCheckText(var1, var5));

      // 同一页里【制造】和【升级】都在；当前类型吃不下的一套会进缓存，切到一体类型即恢复
      if (var6 && !var6m) {
         sectionHint(var0, "当前类型 Reconstructor 没有 plans 字段：制造方案先存进 moddata/paramcache，"
            + "点上方「制造+升级（一体）」即可恢复并同页编辑。");
      } else {
         renderPlans(var0, var1, var2);
      }
      if (var6m || var6) {
         renderUpgrades(var0, var1, var2);
      } else {
         sectionHint(var0, "当前类型没有 constructTime / upgrades 字段：升级配方先存进 moddata/paramcache，"
            + "点上方「制造+升级（一体）」即可同页编辑（旧单位进厂 → 原地出升级单位）。");
      }
   }

   /** 切换 UnitFactory ↔ Reconstructor：先把当前输入写回，再换 type 并清掉另一种类型的专属键（数据备份到 moddata/typebak）。 */
   static void switchFactoryType(JsonValue var0, Path var1, List<ParamEditorUI.FieldEdit> var2, String var3) {
      try {
         applyFieldEdits(var0, var2);
         // 备份整份 json，切错类型能找回来
         try {
            // 备份放到工程根 moddata/typebak（不能放 content/ 下，那里会被当成内容目录扫描）
            Path var4root = projectRootOf(var1);
            Path var4 = (var4root == null ? var1.getParent() : var4root.resolve("moddata")).resolve("typebak");
            Files.createDirectories(var4);
            Files.write(var4.resolve(var1.getFileName().toString() + "." + System.currentTimeMillis() + ".bak"),
               var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         } catch (Throwable ignored) {
         }
         var0.remove("type");
         // 造新单位一律走动画类 newtest.AnimUnitFactory：它 extends UnitFactory，
         // 但把面板里那排【出厂单位的命令】图标去掉（单位制造厂只有制造功能）。
         // 写裸 "UnitFactory" 会让面板又长出命令图标，所以这里不能写简单名。
         var0.addChild("type", new JsonValue(isReconstructorType(var3) ? var3 : "newtest.AnimUnitFactory"));
         // 专属字段按目标类型搬运/还原（plans ⇄ constructTime + upgrades），不再「切一次就永久丢制造方案」
         syncFactoryKeys(var0, var1, var3);
         Files.write(var1, var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         toast("已切换为 " + var3 + "（原 json 已备份到 moddata/typebak/）", 2.5F);
      } catch (Exception var5) {
         toast("切换失败: " + var5, 3.0F);
      }
   }

   /** 单位制造厂「专属字段旁路缓存」文件：切走时把目标类型不认的字段挪这里，切回来还原（不进 json，不刷 Unknown field）。 */
   static Path factoryCacheFile(Path var0) {
      Path var1 = projectRootOf(var0);
      if (var1 == null) {
         return null;
      }
      return var1.resolve("moddata").resolve("paramcache").resolve(var0.getFileName().toString() + ".factory");
   }

   /** 类型属于哪一族：Reconstructor（升级单位）还是 UnitFactory（造新单位）。 */
   static boolean isReconstructorType(String var0) {
      return var0 != null && var0.toLowerCase().contains("reconstructor");
   }

   /**
    * 制造+升级一体类型（newtest.AnimUnitFactory）：同一台方块同时带 plans 与 constructTime + upgrades，
    * 所以切类型时两套字段都不搬走、都要从缓存补齐（见 syncFactoryKeys）。
    */
   static boolean isMergedFactoryType(String var0) {
      return var0 != null && var0.toLowerCase().contains("animunitfactory");
   }

   /**
    * 单位制造厂两族的专属字段同步（与加成方块的 syncBuffType 同一套思路）：
    *   ① 目标类型不认的专属字段（plans / constructTime+upgrades）先搬进 moddata/paramcache/&lt;文件&gt;.factory，再从 json 删除
    *      —— 引擎事实：Reconstructor 没有 plans、UnitFactory 没有 upgrades/constructTime，留着就是 Unknown field；
    *   ② 目标类型缺的字段从缓存还原；缓存没有（旧工程、本次修复之前已经切丢）就回溯 moddata/typebak 的整份改前备份。
    * 没有这一步，切到 Reconstructor 会永久删掉制造方案，切回来是 plans=[]（工厂建起来但一个单位都不产）。
    */
   static void syncFactoryKeys(JsonValue var0, Path var1, String var2) {
      try {
         boolean var3 = isReconstructorType(var2);
         java.util.Set<String> var4 = var3 ? RECONSTRUCTOR_KEYS : UNITFACTORY_KEYS;
         java.util.Set<String> var5 = var3 ? UNITFACTORY_KEYS : RECONSTRUCTOR_KEYS;
         // 制造+升级一体（newtest.AnimUnitFactory）：plans 与 constructTime + upgrades 两套字段都认，
         // 所以一个都不搬走（var5 清空），两套都从缓存补齐（var4 取并集）。
         if (isMergedFactoryType(var2)) {
            var4 = new java.util.HashSet<>(UNITFACTORY_KEYS);
            var4.addAll(RECONSTRUCTOR_KEYS);
            var5 = new java.util.HashSet<>();
         }
         Path var6 = factoryCacheFile(var1);
         JsonValue var7 = null;
         if (var6 != null && Files.isRegularFile(var6)) {
            try {
               var7 = new JsonReader().parse(Files.readString(var6, StandardCharsets.UTF_8));
            } catch (Throwable ignored) {
            }
         }
         if (var7 == null || !var7.isObject()) {
            var7 = new JsonValue(ValueType.object);
         }
         // ① 目标类型不认的专属字段：有值就进缓存，然后从 json 删掉（空数组不算值）
         for (String var8 : var5) {
            JsonValue var9 = var0.get(var8);
            if (var9 == null) {
               continue;
            }
            if (!(var9.isArray() && var9.size == 0)) {
               var7.remove(var8);
               var7.addChild(var8, new JsonReader().parse(var9.toJson(OutputType.json)));
            }
            var0.remove(var8);
         }
         // ② 目标类型要的专属字段：json 里有值就留着，缺了先查缓存、再回溯 typebak，都没有才补缺省
         for (String var10 : var4) {
            JsonValue var11 = var0.get(var10);
            if (var11 != null && !(var11.isArray() && var11.size == 0)) {
               continue;
            }
            JsonValue var12 = null;
            if (var7.has(var10)) {
               try {
                  var12 = new JsonReader().parse(var7.get(var10).toJson(OutputType.json));
               } catch (Throwable ignored) {
               }
            }
            if (var12 == null) {
               var12 = factoryKeyFromBak(var1, var2, var10);
            }
            if (var12 == null) {
               var12 = "constructTime".equals(var10) ? new JsonValue(120.0D) : new JsonValue(ValueType.array);
            }
            var0.remove(var10);
            var0.addChild(var10, var12);
         }
         if (var6 != null) {
            Files.createDirectories(var6.getParent());
            Files.write(var6, var7.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         }
      } catch (Throwable ignored) {
      }
   }

   /**
    * 从 moddata/typebak 的整份改前备份里回溯某个专属字段（缓存里没有时的兜底，兼容本次修复之前已经切丢方案的旧工程）。
    * 备份文件名 = &lt;文件名&gt;.&lt;毫秒&gt;.bak，按文件名倒序即时间倒序；只认同族类型的备份。
    */
   static JsonValue factoryKeyFromBak(Path var0, String var1, String var2) {
      try {
         Path var3 = projectRootOf(var0);
         if (var3 == null) {
            return null;
         }
         Path var4 = var3.resolve("moddata").resolve("typebak");
         if (!Files.isDirectory(var4)) {
            return null;
         }
         final String var5 = var0.getFileName().toString() + ".";
         java.util.List<Path> var6 = new java.util.ArrayList<>();
         try (java.util.stream.Stream<Path> var7 = Files.list(var4)) {
            var7.filter(var8 -> var8.getFileName().toString().startsWith(var5)).forEach(var6::add);
         }
         var6.sort(java.util.Comparator.comparing((Path var8) -> var8.getFileName().toString()).reversed());
         for (Path var9 : var6) {
            try {
               JsonValue var10 = new JsonReader().parse(Files.readString(var9, StandardCharsets.UTF_8));
               if (var10 == null || isReconstructorType(var10.getString("type", "")) != isReconstructorType(var1)) {
                  continue;
               }
               JsonValue var11 = var10.get(var2);
               if (var11 == null || (var11.isArray() && var11.size == 0)) {
                  continue;
               }
               return new JsonReader().parse(var11.toJson(OutputType.json));
            } catch (Throwable ignored) {
            }
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   /** 单位尺寸校验：读 Vars.content.unit(name).hitSize 与「占地×8」比较，纯提示。 */
   static String sizeCheckText(JsonValue var0, int var1) {
      StringBuilder var2 = new StringBuilder();
      int var3 = Math.max(1, var1) * 8;
      appendUnitSizes(var2, var0.get("plans"), "unit", var3, var1);
      JsonValue var4 = var0.get("upgrades");
      if (var4 != null && var4.isArray()) {
         for (JsonValue var5 = var4.child; var5 != null; var5 = var5.next) {
            if (var5.isArray() && arrSize(var5) >= 2) {
               checkOneUnit(var2, pairStr(var5, 1), var3, var1, "升级后");
            }
         }
      }
      if (var2.length() == 0) {
         return "尺寸校验：还没有生产/升级方案，加一条后这里会逐个单位算 hitSize。";
      }
      return "尺寸校验（占地 " + var1 + "×" + var1 + " = " + var3 + " 世界单位）：\n" + var2;
   }

   private static void appendUnitSizes(StringBuilder var0, JsonValue var1, String var2, int var3, int var4) {
      if (var1 == null || !var1.isArray()) {
         return;
      }
      for (JsonValue var5 = var1.child; var5 != null; var5 = var5.next) {
         if (var5.isObject()) {
            checkOneUnit(var0, var5.getString(var2, ""), var3, var4, "产出");
         }
      }
   }

   private static void checkOneUnit(StringBuilder var0, String var1, int var2, int var3, String var4) {
      if (var1 == null || var1.isEmpty()) {
         return;
      }
      mindustry.type.UnitType var5 = null;
      try {
         var5 = Vars.content.unit(var1);
      } catch (Throwable ignored) {
         // headless/编辑器未加载内容时会抛，一律按「工程单位」处理
      }
      if (var5 == null) {
         var0.append("· ").append(var4).append(" ").append(var1).append("：工程单位（打包进游戏后才算得出尺寸）\n");
         return;
      }
      try {
         float var6 = var5.hitSize;
         String var7 = var6 <= var2 ? "[green]装得下[]" : "[red]比方块还大，容易挤不出去[]";
         var0.append("· ").append(var4).append(" ").append(var1).append("：hitSize=").append((int)var6)
            .append("（约 ").append(Math.max(1, Math.round(var6 / 8.0F))).append("×")
            .append(Math.max(1, Math.round(var6 / 8.0F))).append(" 格）/ 方块 ").append(var3).append("×").append(var3)
            .append(" → ").append(var7).append("\n");
      } catch (Throwable ignored) {
      }
   }

   /** 升级配方 upgrades：[[旧单位, 新单位], ...]（Reconstructor 引擎字段） */
   private static void renderUpgrades(Table var0, JsonValue var1, ModState var2) {
      // 11/18：同 renderPlans —— 升级区自成一个子表，增删配方只重建这一块，不 clear 整页
      Table body = new Table();
      body.left();
      var0.add(body).left().expandX();
      var0.row();
      fillUpgrades(body, var1, var2);
   }

   /** 只画「升级配方」这一块内容（renderUpgrades 负责给它分配子表） */
   private static void fillUpgrades(Table var0, JsonValue var1, ModState var2) {
      var0.add("[accent]升级配方 upgrades（旧单位 → 新单位）:[/]").left().padTop(8.0F);
      var0.row();
      JsonValue var3 = var1.get("upgrades");
      if (var3 == null || !var3.isArray()) {
         var3 = new JsonValue(ValueType.array);
         var1.addChild("upgrades", var3);
      }
      final JsonValue var4 = var3;
      Runnable var5 = () -> {
         var0.clear();
         fillUpgrades(var0, var1, var2);
      };
      int var6 = 0;
      for (JsonValue var7 = var4.child; var7 != null; var7 = var7.next) {
         if (!var7.isArray()) {
            continue;
         }
         var6++;
         final int upIdx = var6 - 1;   // upgradeCosts 里与这条升级配方对应的下标
         final JsonValue var8 = var7;
         Table var9 = new Table();
         var9.left();
         var9.add("[lightgray]配方 #" + var6 + ":[/]").left().padRight(6.0F);
         var9.add("旧单位").left().padRight(4.0F);
         TextField var10 = new TextField(pairStr(var7, 0));
         var10.setMessageText("如 dagger");
         var9.add(var10).width(170.0F).height(34.0F).padRight(4.0F);
         // 同「选」按钮：程序化 setText 不触发 ChangeEvent，这里直接把 [旧,新] 写回 json
         // （此处「新单位」输入框还没建，所以 to 直接读节点里的现值）
         pickButton(var9, "选", "Pick From", "units", v -> {
            var10.setText(v);
            setPair(var8, v, pairStr(var8, 1));
         });
         var9.add("→ 新单位").left().padRight(4.0F);
         TextField var12 = new TextField(pairStr(var7, 1));
         var12.setMessageText("如 mace");
         var9.add(var12).width(170.0F).height(34.0F).padRight(4.0F);
         pickButton(var9, "选", "Pick To", "units", v -> {
            var12.setText(v);
            setPair(var8, var10.getText().trim(), v);
         });
         B.button(var9, "删除", "Del", () -> {
            removeChild(var4, var8);
            removeCostEntry(var1, "upgradeCosts", upIdx);
            var5.run();
         }, 70.0F, 34.0F);
         // 正右后方：这条升级配方自己的消耗集合（固体 + 液体/气体），「▸」展开、「▾」收起
         final String sec = "upg:" + upIdx;
         B.compactButton(var9, sectionOpen(sec) ? "▾ 消耗" : "▸ 消耗",
            () -> toggleSection(sec, var5), 82.0F, 34.0F);
         var10.changed(() -> setPair(var8, var10.getText().trim(), var12.getText().trim()));
         var12.changed(() -> setPair(var8, var10.getText().trim(), var12.getText().trim()));
         var0.add(var9).left().padBottom(3.0F);
         var0.row();
         if (!sectionOpen(sec)) continue;   // 收起时这条配方只占一行
         // 加法：这条升级配方自己的消耗（固体 + 液体/气体）——引擎原版升级配方一个消耗字段都没有
         Table varPanel = new Table();
         varPanel.left();
         var0.add(varPanel).left().expandX();
         var0.row();
         // 这条升级配方自己的耗时：写进 upgradeCosts[i].time（各条独立，互不影响）；留空 = 用全局 constructTime
         JsonValue varEntry = costEntry(var1, "upgradeCosts", upIdx);
         if (varEntry != null) {
            Table varTimeRow = new Table();
            varTimeRow.left();
            varTimeRow.add("[lightgray]  耗时 time[/] [gray](帧,60=1秒；留空=用全局 constructTime):[/]").left().padRight(6.0F);
            TextField varUpTime = new TextField(varEntry.has("time") ? String.valueOf(varEntry.getFloat("time", 0.0F)) : "");
            varUpTime.setMaxLength(8);
            varUpTime.setMessageText("如 120");
            varUpTime.changed(() -> {
               String varTxt = varUpTime.getText().trim();
               if (varTxt.isEmpty()) {
                  varEntry.remove("time");   // 清空 = 回到全局 constructTime
                  return;
               }
               try {
                  double varVal = Double.parseDouble(varTxt);
                  JsonValue varNode = varEntry.get("time");
                  if (varNode != null) {
                     varNode.set(varVal, null);
                  } else {
                     varEntry.addChild("time", new JsonValue(varVal));
                  }
               } catch (Exception varEx) {
               }
            });
            varTimeRow.add(varUpTime).width(90.0F).height(34.0F);
            varPanel.add(varTimeRow).left().padBottom(3.0F);
            varPanel.row();
         }
         renderRecipeCost(varPanel, var1, "upgradeCosts", upIdx, true, var5);
      }
      B.button(var0, "+ 添加升级配方", "Add Upgrade", () -> {
         JsonValue var13 = new JsonValue(ValueType.array);
         var13.addChild(new JsonValue("dagger"));
         var13.addChild(new JsonValue("mace"));
         var4.addChild(var13);
         costEntry(var1, "upgradeCosts", arrSize(var4) - 1);   // 同步补一条空消耗，保持同序
         openSections.add("upg:" + (arrSize(var4) - 1));      // 新加的这条直接展开，省得再点一次
         var5.run();
      }, 160.0F, 44.0F).padTop(4.0F);
      var0.row();
      sectionHint(var0, "写法：upgrades = [[旧单位, 新单位], …]，运行时把旧单位用单位载荷（payload）投进重构机，"
         + "等到 constructTime 结束就变成新单位。旧单位必须是游戏里真实存在、并且允许进 payload 的单位。"
         + "每条配方还能各自配消耗：固体 items / 液体·气体 liquids（写在 upgradeCosts，与 upgrades 同序）；"
         + "升级配方还能各自配耗时（upgradeCosts[i].time，留空用全局 constructTime），各条互不影响；"
         + "制造方案的液体·气体写在 planCosts（与 plans 同序），固体仍用 plans[].requirements。");
   }

   /** 一对升级关系里的字符串项（下标越界 / 非标量一律当空串，避免整页崩） */
   static String pairStr(JsonValue var0, int var1) {
      JsonValue var2 = var0 == null ? null : var0.get(var1);
      if (var2 == null || var2.isObject() || var2.isArray()) return "";
      String var3 = var2.asString();
      return var3 == null ? "" : var3;
   }

   /** 把一对升级关系写进 [旧, 新] 数组（不足两个就补） */
   static void setPair(JsonValue var0, String var1, String var2) {
      while (arrSize(var0) > 2) {
         var0.remove(arrSize(var0) - 1);
      }
      while (arrSize(var0) < 2) {
         var0.addChild(new JsonValue(""));
      }
      JsonValue var3 = var0.get(0);
      JsonValue var4 = var0.get(1);
      if (var3 != null) var3.set(var1);
      if (var4 != null) var4.set(var2);
   }

   public static void show(Path var0, String var1, ModState var2) {
      try {
         String var3 = Files.readString(var0, StandardCharsets.UTF_8);
         JsonValue var4 = new JsonReader().parse(var3);
         // 11/24 质量驱动器「接收传输速度」：参数页只给 json 里已有的键出输入框，
         // 老内容（以及按原版 MassDriver 模板新建的内容）没有 transferSpeed ⇒ 补一个默认 10
         // （= 原版钛传送带 10 物品/秒），用户就能在参数页直接改。只对真正带该字段的类补，
         // 不给原版 MassDriver 写引擎不认识的键（否则游戏日志会刷 Unknown field、设了也不生效）。
         // 11/25 同一机制顺带覆盖接收台（newtest.TransferLandingPad 也带 transferSpeed，
         //       其参数页显示为「物品传出效率」，默认同为 10 = 钛传送带）。
         try {
            String mt = var4.getString("type", "");
            if (AmmoEditorUI.typeHasField(mt, "transferSpeed") && !var4.has("transferSpeed")) {
               var4.addChild("transferSpeed", new JsonValue(10.0D));
            }
         } catch (Throwable ignored) {
         }
         openSections.clear();   // 每次开页都从「全部收起」开始，页面只有一行一条配方
         BaseDialog var5 = new BaseDialog(var1 + " - " + var0.getFileName());
         var5.setFillParent(true);
         Table var6 = var5.cont;
         var6.defaults().pad(3.0F);
         Table var7 = new Table();
         ScrollPane var8 = new ScrollPane(var7);
         var8.setScrollingDisabled(false, false);
         var7.defaults().pad(3.0F);
         // 11/18：全页只留顶部这一个「? 帮助」——各区块的说明文字在下面渲染时累计进 helpBuf
         if (helpBuf == null) {
            helpBuf = new StringBuilder();
         } else {
            helpBuf.setLength(0);
         }
         Table varHelp = new Table();
         varHelp.left();
         B.button(varHelp, "? 帮助（本页全部说明）", "Help", () -> showHelp(helpTextAll()), 240.0F, 40.0F);
         var7.add(varHelp).left().padBottom(2.0F);
         var7.row();
         ArrayList var9 = new ArrayList();
         ArrayList var10 = new ArrayList();
         ArrayList var11 = new ArrayList();
         ArrayList var12 = new ArrayList();
         ArrayList var13 = new ArrayList();
         new ArrayList();
         new Table();
         boolean[] var16 = new boolean[]{false};
         ParamEditorUI.ConsRow var17 = new ParamEditorUI.ConsRow();
         ArrayList var18 = new ArrayList();
         ArrayList var19 = new ArrayList();
         ArrayList var20 = new ArrayList();
         TextField[] var21 = new TextField[1];
         // 11/8：仅炮塔文件隐藏顶层武器参数（分贴图武器已全权管理，见 TURRET_WEAPON_KEYS 注释）
         boolean varTurret = var4 != null && var4.getString("type", "").contains("Turret");
         // 12/4：炮塔「探测范围」两行（见 renderTurretDetectSection）。只有走本 Mod 三种炮塔运行时类的文件才显示，
         // 插入位置锚定文件里第一个武器键 ⇒ 视觉上紧贴「护甲之下、射击模式之上」（用户指定）。
         boolean varDetect = varTurret && turretDetectSupported(var4);
         boolean[] varDetectDone = new boolean[]{false};
         // 11/8：三类方块各自的专属区块（矿物 / 加成方块 / 单位制造厂）——通用循环里跳过它们的字段，
         // 避免同一字段出现两次，也避免数值型字段被当成「复杂值，请用完整编辑」截断。
         String varType = var4.getString("type", "").toLowerCase();
         // 11/12：字段中文名需要按内容类型区分（Router.speed → 运输速度）
         String paramType = var4.getString("type", "");
         // 11/25 用户要求：升空/降落的动画颜色（flameColor / smokeColor）改到「贴图音频动画」页编辑
         // （那边有实时的升空/降落预览），参数页不再重复这两行；其余字段一律不动。
         boolean varPadAnim = BlockSpriteGroups.isPadFamily(paramType);
         // 11/18 四改：矿物改用 newtest.ColorOreBlock（每矿自有颜色）后，类型串不再是裸 "oreblock"，
         // 这里必须认 ColorOreBlock，否则矿物专属参数区整块消失。
         // 11/19 修：不能再用 contains("oreblock") —— "coreblock".contains("oreblock") 为真，
         // 核心会被误判成矿物，界面上凭空出现整块「矿物参数」。改为按类名精确判定。
         boolean varOre = BlockSpriteGroups.isOreType(var4.getString("type", ""));
         // 11/19：核心（CoreBlock / newtest.AnimCoreBlock）—— requirements 是建造/发射核心的材料，
         // 不是「研究消耗」；核心也没有等级字段，层级由 size 决定。
         boolean varCore = BlockSpriteGroups.isCoreType(var4.getString("type", ""));
         boolean varBuff = varType.equals("forceprojector") || varType.equals("mendprojector")
            || varType.equals("overdriveprojector") || isTripleBuff(var4.getString("type", ""));
         boolean varFactory = varType.contains("factory") || varType.contains("reconstructor");
         // 11/13 工厂（GenericCrafter / newtest.CraftGenerator）：产出相关字段（物品/液体/电力）走「消耗区」
         // 紧跟其后的产出区渲染，通用循环里统一跳过（否则只显示「复杂值，请用完整编辑」）。
         boolean varOutput = var4.has("outputItems") || varType.contains("genericcrafter") || varType.contains("craftgenerator");
         // 11/14 产出区（物品/液体气体/电力）是否需要渲染：类型真的有这些字段、或 json 里已经写了，
         // 通用循环才跳过它们；否则跳过会让「本来看得见的字段」消失在界面上。
         String varRawType = var4.getString("type", "");
         boolean varShowProduce = varOutput
            || var4.has("outputLiquids") || var4.has("outputLiquid") || var4.has("powerProduction")
            || AmmoEditorUI.typeHasField(varRawType, "outputItems")
            || AmmoEditorUI.typeHasField(varRawType, "outputLiquids")
            || AmmoEditorUI.typeHasField(varRawType, "powerProduction");
         // 11/14 产出区已被「消耗 → 产出」串联渲染过就不再重复渲染
         boolean[] varProduceDone = new boolean[]{false};
         // 气体界面：gas=true，或文件名带 gas（用户历史文件里有 gas 字段被改成 false 的气体）。
         // 气体与液体共用引擎的 Liquid 类型，但界面不该照搬液体模板那一整套参数。
         boolean varIsGas = false;
         try {
            varIsGas = var4.getBoolean("gas", false)
               || var0.getFileName().toString().toLowerCase().contains("gas");
         } catch (Throwable varGasEx) {
         }
         modStateRef = var2;   // 名字选择器要读工程目录
         // 11/17 显示名称输入框：每次打开参数页重新绑定（避免上一个内容页的输入框串台）
         dispNameField = null;
         dispNameJson = null;
         // 11/27 天气页：每次开页清空上一次收集的 attrs 输入框与滤镜标记（非天气页保存时什么都不写）
         weatherAttrTfs = new ArrayList<>();
         weatherAttrKeys = new ArrayList<>();
         weatherFilterPage = false;
         boolean varWeather = isWeatherContent(var0, var1);

         if (varIsGas) {
            var7.add("[#9ad8ff]气体（无贴图，仅颜色）[/] — 液体模板参数已隐藏，需要时可用下方\"完整编辑\"").left().padBottom(4.0F);
            var7.row();
         }

         for (JsonValue var22 = var4.child; var22 != null; var22 = var22.next) {
            // 12/4：炮塔探测范围两行只在「第一个武器键」处插一次（模板顺序 range 紧跟 armor）。
            if (varDetect && !varDetectDone[0] && isTurretDetectAnchor(var22.name)) {
               renderTurretDetectSection(var7, var4, var9, paramType);
               varDetectDone[0] = true;
            }
            // 气体界面隐藏液体模板带来的参数：粘度/冷却剂（液体专属）、温度/比热容，
            // 以及无贴图内容不该出现的 texLayers / engineOffset。数据仍在文件里，仅界面不显示。
            if (varIsGas && ("viscosity".equals(var22.name) || "coolant".equals(var22.name)
               || "temperature".equals(var22.name) || "heatCapacity".equals(var22.name)
               || "texLayers".equals(var22.name) || "engineOffset".equals(var22.name))) {
               continue;
            }
            // 加成方块等所有含 research 的方块：research 由下方"解锁(前置科技) research"专属区块统一渲染（含增删），
            // 此处跳过，避免与专属区块重复出现两条 research。
            // plans（生产方案）同理，由下方专属区块渲染，避免只显示「复杂值」。
            if ("research".equals(var22.name) || "plans".equals(var22.name)
               || "outputItems".equals(var22.name)) {
               continue;
            }
            // 11/19 核心：isFirstTier 只是原版「首个核心」的内部标记（只影响放置时的提示文本），
            // 不是等级，也不参与放置判定；核心层级由 size 决定。参数页不再显示这一项。
            if (varCore && "isFirstTier".equals(var22.name)) {
               continue;
            }
            // 11/14：产出液体/气体/电力也在产出区统一渲染（单数/复数两种写法都跳，避免同一字段出现两条）
            if (varShowProduce && ("outputLiquids".equals(var22.name) || "outputLiquid".equals(var22.name)
               || "powerProduction".equals(var22.name))) {
               continue;
            }
            if (varTurret && TURRET_WEAPON_KEYS.contains(var22.name)) {
               continue;
            }
            // 12/4：探测范围两行已由上方专属区块渲染，通用循环不再重复出一条（保存后这两个键会追加到 json 末尾）。
            if (varTurret && TURRET_DETECT_KEYS.contains(var22.name)) {
               continue;
            }
            if (varOre && ORE_KEYS.contains(var22.name)) {
               continue;
            }
            if (varBuff && BUFF_KEYS.contains(var22.name)) {
               continue;
            }
            if (varFactory && FACTORY_KEYS.contains(var22.name)) {
               continue;
            }
            // 11/27 天气：滤镜/粒子/状态字段全部由【天气参数】区渲染（通用循环只会显示「复杂值」）
            if (varWeather && WEATHER_KEYS.contains(var22.name)) {
               continue;
            }

            if (!"type".equals(var22.name) && (!"region".equals(var22.name) || !var0.getParent().toString().replace('\\', '/').contains("units"))) {
               if (!var22.isArray()) {
                  if (var22.isObject()) {
                     if ("treadRects".equals(var22.name)) {
                        var7.add("履带盒 treadRects（可在预览里可视化编辑）:").left().padTop(8.0F);
                        B.button(var7, "可视化编辑碰撞箱", "Edit Collision Box", () -> CollisionBoxUI.show(var0, var4, var2), 210.0F, 48.0F).padTop(4.0F);
                        var7.row();
                     } else if ("ammoTypes".equals(var22.name) || "ammo".equals(var22.name)) {
                        String var41 = var22.name;
                        // 12/4 用户要求：只删那行「弹药配置 ammoTypes（炮塔弹药：物品→弹药，含形状贴图/击中效果）」
                        // 说明文字（弹药已由炮塔页弹药表统一管理，这行字已无意义）；「编辑弹药配置」按钮与
                        // ammoTypes 的读写、AmmoEditorUI 功能一律原样保留，不动功能只去文字。
                        B.button(var7, "编辑弹药配置", "Edit Ammo", () -> AmmoEditorUI.edit(var0, var4, var41, var2), 175.0F, 48.0F).padTop(4.0F);
                        var7.row();
                     } else if ("shootType".equals(var22.name)) {
                        var7.add("单发弹药 shootType（填子弹名或从词典选，保存时内联该文件的全部参数）:").left().padTop(8.0F);
                        var7.row();
                        String var40 = "";

                        try {
                           JsonValue var49 = var4.get("shootType");
                           if (var49 != null && var49.isObject()) {
                              var40 = var49.getString("type", "");
                           }
                        } catch (Throwable var33) {
                        }

                        Table var50 = new Table();
                        var50.left();
                        TextField var59 = new TextField("");
                        var59.setMessageText("如 bullet_BasicBulletType");
                        var50.add(var59).width(260.0F).height(34.0F).padRight(6.0F);
                        Runnable[] var67 = new Runnable[]{() -> {
                           try {
                              String var3x = var59.getText().trim();
                              if (var3x.isEmpty()) {
                                 Vars.ui.showInfo("请先填子弹名");
                                 return;
                              }

                              String var4x = var3x.endsWith(".json") ? var3x : var3x + ".json";
                              Path var5x = ModManager.projectRoot(var2).resolve("moddata").resolve("bullets").resolve(var4x);
                              if (!Files.isRegularFile(var5x)) {
                                 Vars.ui.showInfo("找不到子弹文件: moddata/bullets/" + var4x);
                                 return;
                              }

                              JsonValue var6x = new JsonReader().parse(new String(Files.readAllBytes(var5x), StandardCharsets.UTF_8));
                              if (var6x == null || !var6x.isObject()) {
                                 Vars.ui.showInfo("子弹文件内容不是对象");
                                 return;
                              }

                              var4.remove("shootType");
                              var4.addChild("shootType", var6x);
                              var4.remove("shootType");
                              var4.addChild("shootType", var6x);
                              var4.remove("_shootTypeFile");
                              var4.addChild("_shootTypeFile", new JsonValue(var3x.endsWith(".json") ? var3x.substring(0, var3x.length() - 5) : var3x));
                              Vars.ui.showInfo("已应用子弹: " + var3x);
                           } catch (Throwable var7x) {
                              Vars.ui.showInfo("失败: " + var7x);
                           }
                        }};
                        B.button(var50, "应用名称", "Apply", () -> var67[0].run(), 100.0F, 34.0F).padRight(6.0F);
                        B.button(var50, "选子弹", "Pick", () -> DictionaryUI.show(var2x -> {
                              String var3x = var2x.endsWith(".json") ? var2x.substring(0, var2x.length() - 5) : var2x;
                              var59.setText(var3x);
                              var67[0].run();
                           }, "bullets"), 100.0F, 34.0F);
                        var7.add(var50).left().padBottom(2.0F);
                        var7.row();
                        var7.add("[lightgray]当前内联的子弹类型: " + (var40.isEmpty() ? "（未设置）" : var40) + "[]").left().padBottom(2.0F);
                        var7.row();
                        helpButton(var7, "能量炮塔要能开火还需要 consumes 里有 power；激光/持续类子弹记得设 length（光柱长度）。");
                        Table var72 = new Table();
                        var72.left();
                        var72.add("持续射击时长 shootDuration(帧)").left().padRight(6.0F);
                        var21[0] = new TextField(var4.has("shootDuration") ? String.valueOf(var4.getFloat("shootDuration", 0.0F)) : "");
                        var21[0].setMessageText("如 600 帧(=10 秒)；不填=发射一次固定时长");
                        var72.add(var21[0]).width(200.0F).height(34.0F);
                        var7.add(var72).left().padTop(4.0F).padBottom(2.0F);
                        var7.row();
                        helpButton(var7, "填了时长=切换到激光炮塔 LaserTurret 持续射击：目标在范围内+供能足够就持续发射（治疗射线/持续光束推荐），停止目标或断电立即断开；持续期间不会重复生成光束，光束始终绑定炮口。注意：本工具的分贴图炮塔运行时类（TurretBarrel/TurretPowerBarrel/TurretLaserBarrel）没有这套倒计时，持续时长由弹药行的「存在时间 lifetime」决定，shootDuration 仅在原生 LaserTurret 块上生效。");
                     } else if ("consumes".equals(var22.name)) {
                        // 11/14 消耗区（物品→电力→储能→液体/气体）紧跟产出区（物品→液体/气体→电力），最后是加成
                        renderConsumeProduceAll(var7, var4, var17, var18, var19, var20);
                        varProduceDone[0] = true;
                     } else {
                        var7.add(var22.name + " " + FieldNames.cn(var22.name, paramType) + " (复杂值，请用下方\"完整编辑\")").left().padBottom(4.0F);
                        var7.row();
                     }
                  } else if ("createWreck".equals(var22.name) && var22.isBoolean()) {
                     boolean[] var39 = new boolean[]{var22.asBoolean()};
                     ParamEditorUI.FieldEdit[] var48 = new ParamEditorUI.FieldEdit[1];
                     Table var58 = new Table();
                     var58.left();
                     var58.add("死亡残骸 createWreck（勾选=死亡生成黑色残骸）").left().padRight(6.0F);
                     TextButton var66 = new TextButton(var39[0] ? "✔ 生成残骸" : "✘ 不留残骸", Styles.flatt);
                     var58.add(var66).size(130.0F, 38.0F).padRight(8.0F);
                     var66.changed(() -> {
                        var39[0] = !var39[0];
                        var66.setText(var39[0] ? "✔ 生成残骸" : "✘ 不留残骸");
                        if (var48[0] != null) {
                           var48[0].tf.setText(String.valueOf(var39[0]));
                        }
                     });
                     ParamEditorUI.FieldEdit var28 = new ParamEditorUI.FieldEdit();
                     var28.name = var22.name;
                     var28.isBool = true;
                     var28.tf = new TextField(String.valueOf(var39[0]));
                     var48[0] = var28;
                     var9.add(var28);
                     var58.add(
                           "[lightgray]黑色残骸不是特效，是 createWreck 生成的残骸实体；死亡爆炸动画仍是引擎特效。自定义死亡特效：v160 json 写特效名会崩，请在脚本用 Events.on(UnitDestroyEvent, …) 触发自制特效（自制特效→导出JS）。[/]"
                        )
                        .left()
                        .wrap()
                        .width(UIUtil.fitW(420.0F))
                        .padLeft(4.0F);
                     var7.add(var58).left();
                     var7.row();
                  } else if (varPadAnim && ("flameColor".equals(var22.name) || "smokeColor".equals(var22.name))) {
                     // 11/25：动画颜色只在「贴图音频动画」页编辑（那边有实时预览），这里不重复出行。
                  } else {
                     ParamEditorUI.FieldEdit var38 = new ParamEditorUI.FieldEdit();
                     var38.name = var22.name;
                     var38.isBool = var22.isBoolean();
                     var38.isLong = var22.isLong();
                     var38.isDouble = var22.isDouble();
                     String var47 = var22.isBoolean()
                        ? String.valueOf(var22.asBoolean())
                        : (var22.isLong() ? String.valueOf(var22.asLong()) : (var22.isDouble() ? String.valueOf(var22.asDouble()) : var22.asString()));

                     try {
                        String var56 = var22.isString() ? var22.asString() : "";
                        if (TexPreview.isTextureField(var22.name)) {
                           TexPreview.add(var7, null, var56, ModManager.projectRoot(var2), 34.0F);
                        } else if (TexPreview.isItemField(var22.name)) {
                           TexPreview.add(var7, "item", var56, ModManager.projectRoot(var2), 34.0F);
                        } else if (TexPreview.isLiquidField(var22.name)) {
                           TexPreview.add(var7, "liquid", var56, ModManager.projectRoot(var2), 34.0F);
                        }
                     } catch (Throwable var32) {
                     }

                     Table var57 = new Table();
                     var57.left();
                     var57.add(var22.name + "  " + FieldNames.cn(var22.name, paramType)).left().padRight(6.0F);
                     var38.tf = new TextField(var47);
                     var57.add(var38.tf).width(150.0F);
                     // 11/17 用户要求：每个内容都要有显示名称，空位紧挨「名称（内名）」
                     if ("name".equals(var22.name)) {
                        addDispNameRow(var57, var0, var2);
                     }
                     var9.add(var38);
                     if ("hitSize".equals(var22.name)) {
                        B.button(var57, "可视化", "Visual", () -> CollisionBoxUI.show(var0, var4, var2), 70.0F, 34.0F).padLeft(4.0F);
                     }
                     if ("liquidDrop".equals(var22.name)) {
                        pickButton(var57, "选液体", "Liquid", "liquid", picked -> var38.tf.setText(picked));
                     }
                     // 11/20 用户要求：核心单位类型要有便捷选项，不用手打单位内名。
                     // 只回写名字字符串，不动字段结构：列表 = 原版全部单位 + 本工程 content/units/*.json，带搜索框。
                     if ("unitType".equals(var22.name)) {
                        pickButton(var57, "选单位", "Unit", "units", picked -> var38.tf.setText(picked));
                     }
                     // 11/18 用户要求：音效 / 特效字段也要能「选择 + 预览」（其它字段行不动）
                     if (isSoundField(var22.name)) {
                        B.button(var57, "选择", "Dict", () -> DictionaryUI.show(picked -> var38.tf.setText(picked), "sounds"), 96.0F, 34.0F).padLeft(4.0F);
                        B.button(var57, "预览", "Play", () -> SoundLibUI.previewByName(var2, var38.tf.getText()), 66.0F, 34.0F).padLeft(4.0F);
                     } else if (isEffectField(var22.name)) {
                        B.button(var57, "选择", "Dict", () -> DictionaryUI.show(picked -> var38.tf.setText(picked), "effects"), 96.0F, 34.0F).padLeft(4.0F);
                        B.button(var57, "预览", "PrevFx", () -> FxLibUI.previewByName(var38.tf.getText()), 66.0F, 34.0F).padLeft(4.0F);
                     }

                     var7.add(var57).left();
                     var7.row();
                  }
               } else if ("requirements".equals(var22.name)) {
                  // 11/19 核心：requirements 是「建造/发射核心」的材料成本（原版 core-shard 就是 copper×1000 + lead×800），
                  // 不是研究消耗。标签按类型区分，避免核心看起来「没有制造配方」。
                  var7.add(varCore
                     ? "建造配方 requirements（建造/发射核心所需材料，+添加材料/-删除）:"
                     : "研究消耗 requirements（+添加材料/-删除）:").left().padTop(8.0F);
                  var7.row();
                  if (varCore) {
                     helpButton(var7, "核心没有单独的「等级」字段：层级由 size 决定（原版 core-shard 3×3 / core-foundation 4×4 / core-nucleus 5×5），size 同时也是占地。"
                        + "本 Mod 核心（type=newtest.ModCoreBlock）在方块侧重写了三处，不伪改 size："
                        + "canPlaceOn 不再要求目标必须是核心、也不比较两边边长（只保留材料、core==null、requiresCoreZone 开关与无限资源短路）；"
                        + "canReplace 除特权方块与 StaticWall/Cliff 外一律允许，含同型号自盖；"
                        + "bounds 返回「自身占地 ∪ 覆盖格内所有建筑占地」的并集，过掉引擎 Build.validPlace 的几何包含闸，预览框不放大。"
                        + "因此比它大或小的核心都能直接盖上去（可升级、可降级），实际占地、容量、贴图仍是它自己的 size；"
                        + "地面限制由 requiresCoreZone 决定，关掉后普通地面也能放。");
                  }
                  Table var37 = new Table();
                  var7.add(var37).left();
                  var7.row();

                  for (JsonValue var46 = var22.child; var46 != null; var46 = var46.next) {
                     boolean var55 = var46.isObject();
                     if (var46 == var22.child) {
                        var16[0] = var55;
                     }

                     String var26 = var55 ? var46.getString("item", "") : (var46.child != null ? var46.child.asString() : "");
                     long var27 = var55 ? var46.getLong("amount", 1L) : (var46.child != null && var46.child.next != null ? var46.get(1).asLong() : 1L);
                     addReqRow(var37, var10, var26, String.valueOf(var27));
                  }

                  B.button(var7, "+ 添加材料", "Add Item", () -> addReqRow(var37, var10, "", ""), 130.0F, 48.0F).padTop(4.0F);
                  var7.row();
               } else if ("weapons".equals(var22.name)) {
                  var7.add("武器 weapons（见文件行\"武器\"按钮编辑）:").left().padTop(8.0F);
                  var7.row();
               } else if ("engines".equals(var22.name)) {
                  // 11/15：引擎改由贴图页「引擎喷口」逐条编辑（贴图 + x/y/半径/旋转 + 烘焙），
                  // 参数页这份重复的行编辑已删除，避免两处写同一字段。
                  var7.add("引擎 engines（见文件行\"贴图音效\"页的引擎喷口区）:").left().padTop(8.0F);
                  var7.row();
               } else if (varCore && "researchCost".equals(var22.name)) {
                  // 11/20 核心：研究消耗已在专属区块逐条渲染，这里不再出「复杂值」提示
               } else if (!"treadRects".equals(var22.name)) {
                  var7.add(var22.name + " " + FieldNames.cn(var22.name, paramType) + " (复杂值，请用下方\"完整编辑\")").left().padBottom(4.0F);
                  var7.row();
               } else {
                  var7.add("履带盒 treadRects（x/y=左上角相对中心, width/height=尺寸）:").left().padTop(8.0F);
                  var7.row();
                  Table var23 = new Table();
                  var7.add(var23).left();
                  var7.row();
                  ArrayList var24 = new ArrayList();

                  for (JsonValue var25 = var22.child; var25 != null; var25 = var25.next) {
                     addTreadRow(
                        var23,
                        var24,
                        var25.has("x") ? String.valueOf(var25.getFloat("x", 0.0F)) : "",
                        var25.has("y") ? String.valueOf(var25.getFloat("y", 0.0F)) : "",
                        var25.has("width") ? String.valueOf(var25.getFloat("width", 0.0F)) : "",
                        var25.has("height") ? String.valueOf(var25.getFloat("height", 0.0F)) : ""
                     );
                  }

                  B.button(var7, "+ 添加履带盒", "Add Tread", () -> addTreadRow(var23, var24, "-18", "-8", "34", "8"), 150.0F, 48.0F).padTop(4.0F);
                  var7.row();
                  helpButton(var7, "单位真正的碰撞体积是 hitSize（正方形边长）；treadRects 是履带绘制/碾压区域。");
               }
            }
         }

         // 12/4 兜底：文件里一个武器键都没有（极端老内容）时，探测范围两行也要出现，否则设不了。
         if (varDetect && !varDetectDone[0]) {
            renderTurretDetectSection(var7, var4, var9, paramType);
         }

         // 11/8：三类方块专属区块 —— 矿物 / 加成方块 / 单位制造厂
         // 区块内的字段都在通用循环里被跳过，所以这里要「一次列全」，不能只补缺。
         Runnable varReopen = () -> {
            var5.hide();
            show(var0, var1, var2);
         };
         // 11/20 核心：研究消耗 researchCost 是 Block 的 ItemStack[]，json 里通常没有这个键，
         // 只靠通用循环永远看不到（循环只遍历已存在的键），所以这里必须主动渲染一次。
         if (varCore) {
            renderResearchCost(var7, var4);
         }
         if (varOre) {
            renderOreSection(var7, var4, var2, var9);
         }
         if (varBuff) {
            renderBuffSection(var7, var4, var0, var9, var4.getString("type", ""), varReopen);
         }
         if (varFactory) {
            renderFactorySection(var7, var4, var2, var0, var9, Math.max(1, var4.getInt("size", 1)), varReopen);
         }
         // 11/27 天气：滤镜（雾效/世界亮度）+ 粒子（贴图/轨迹）+ 状态（作用于空中/地面）
         if (varWeather) {
            renderWeatherSection(var7, var4, var0, var2, var9);
         }
         // 11/14 没有 consumes 键的方块（纯发电机等）也要有产出区：这里补渲染一次（已渲染过就不重复）
         if (!varProduceDone[0] && varShowProduce) {
            renderProduce(var7, var4);
            varProduceDone[0] = true;
         }

         // 一键填充全是「水/石油/冷却液」等液体外观，气体用不上；气体界面不再显示这一区块。
         if (!varIsGas && var0.toString().replace('\\', '/').contains("content/liquids")) {
            var7.add("[accent]【液体外观形式】参考原版一键填充（颜色/粘度/温度/可燃/冷却/特效）:[/]").left().padTop(10.0F);
            var7.row();
            Table var43 = new Table();
            var43.left();
            String[][] var52 = new String[][]{{"water", "水（浅蓝/冷却）", "Water"}, {"tainted", "真菌水（深绿）", "Tainted"}, {"oil", "石油（黑/可燃）", "Oil"}};

            for (String[] var79 : var52) {
               B.button(var43, var79[1], var79[2], () -> applyLiquidPreset(var4, var9, var0, var79[0]), 155.0F, 44.0F).padRight(6.0F);
            }

            var7.add(var43).left();
            var7.row();
            Table var63 = new Table();
            var63.left();
            String[][] var71 = new String[][]{{"cryofluid", "冷却液（冷蓝/超冷）", "Cryofluid"}, {"slag", "熔渣（红/高温）", "Slag"}};

            for (String[] var82 : var71) {
               B.button(var63, var82[1], var82[2], () -> applyLiquidPreset(var4, var9, var0, var82[0]), 155.0F, 44.0F).padRight(6.0F);
            }

            var7.add(var63).left();
            var7.row();
         }

         JsonValue var44 = var4.get("research");
         if (var44 != null) {
            var7.add("解锁(前置科技) research（+添加科技/-删除）:").left().padTop(8.0F);
            var7.row();
            Table var53 = new Table();
            var7.add(var53).left();
            var7.row();
            if (var44.isArray()) {
               for (JsonValue var64 = var44.child; var64 != null; var64 = var64.next) {
                  addResRow(var53, var11, var64.asString());
               }
            } else {
               addResRow(var53, var11, var44.asString());
            }

            B.button(var7, "+ 添加科技", "Add Research", () -> addResRow(var53, var11, ""), 130.0F, 48.0F).padTop(4.0F);
            var7.row();
         }

         // 单位工厂 / 重构机：生产方案 plans 专属编辑（由…单位制造…单位），避免只显示「复杂值」
         // 11/8：制造厂类型已由上方【单位制造厂参数】区完整接管（含 plans / upgrades / 尺寸校验），
         // 这里只服务「非 factory 类型但带了 plans 的老内容」，否则会出现两份 plans。
         try {
            String varPlanType = var4.getString("type", "").toLowerCase();
            if (!varFactory && var4.has("plans") && !varPlanType.contains("reconstructor")) {
               Table varPlanBox = new Table();
               varPlanBox.left();
               var7.add(varPlanBox).left().expandX();
               var7.row();
               renderPlans(varPlanBox, var4, var2);
            }
         } catch (Throwable varPlanEx) {
         }

         var6.add(var8).grow();
         var6.row();
         Table var54 = var6.table().get();
         B.button(var54, "保存", "Save", () -> save(var4, var9, var10, var11, var13, var0, var16[0], var17, var18, var19, var20, var21[0]), 95.0F, 48.0F)
            .padRight(10.0F);
         B.button(var54, "完整编辑", "Full Edit", () -> {
            var5.hide();
            fullEdit(var0, var3);
         }, 135.0F, 48.0F);
         var6.row();
         Table var65 = var6.table().get();
         B.button(var65, "保存并返回", "Save & Back", () -> {
            save(var4, var9, var10, var11, var13, var0, var16[0], var17, var18, var19, var20, var21[0]);
            var5.hide();
         }, 150.0F, 48.0F).padRight(10.0F);
         B.button(
            var65,
            "← 返回",
            "Back",
            () -> confirmExit(var5, var4, var9, var10, var11, var13, var0, var16[0], var17, var18, var19, var20, var21[0]),
            95.0F,
            48.0F
         );
         var5.show();
      } catch (Exception var34) {
         Vars.ui.showInfo("无法读取: " + var34);
      }
   }

   private static boolean isTextureField(String var0) {
      switch (var0) {
         case "region":
         case "icon":
         case "fullIcon":
         case "uiIcon":
         case "sprite":
         case "backSprite":
         case "itemRegion":
         case "customShadowRegion":
         case "teamRegion":
            return true;
         default:
            return false;
      }
   }

   /** 11/18：特效字段（json 里写原版 Fx 名字）：以 Effect 结尾的键 + 单独的 effect。 */
   private static boolean isEffectField(String var0) {
      if (var0 == null) {
         return false;
      }
      return var0.endsWith("Effect") || "effect".equals(var0);
   }

   private static boolean isSoundField(String var0) {
      if (var0 == null) {
         return false;
      } else {
         switch (var0) {
            case "placeSound":
            case "breakSound":
            case "destroySound":
            case "ambientSound":
            case "configureSound":
            case "deathSound":
            case "wreckSound":
            case "loopSound":
            case "stepSound":
            case "mineSound":
            case "moveSound":
            case "tankMoveSound":
            case "shootSound":
            case "hitSound":
            case "despawnSound":
            case "healSound":
            case "activeSound":
            case "chargeSound":
            case "initialShootSound":
               return true;
            default:
               return var0.endsWith("Sound");
         }
      }
   }

   /** 一行消耗：默认按「物品」渲染（旧调用点保持原样）。 */
   private static void addConsItemRow(Table var0, List<ParamEditorUI.ConsItemRow> var1, String var2, String var3) {
      addConsItemRow(var0, var1, var2, var3, "item", 0.0F);
   }

   /**
    * 一行消耗（物品 / 液体 / 气体）。
    * kind 只影响界面：占位提示、图标类型、「选」按钮列的候选集合、右侧单位标签；
    * 真正写进 json 的键（item 还是 liquid）由所属列表（items / liquidsBoost）固定，不受这里影响。
    * rateFactor=60 时把数字折算成「每秒」（液体引擎口径），0=不折算。
    */
   private static void addConsItemRow(Table var0, List<ParamEditorUI.ConsItemRow> var1, String var2, String var3, String var4, float var5) {
      ParamEditorUI.ConsItemRow var6 = new ParamEditorUI.ConsItemRow();
      var6.kind = var4;
      var6.item = new TextField(var2);
      var6.item.setMessageText("item".equals(var4) ? "材料(如copper)" : ("gas".equals(var4) ? "气体(如hydrogen)" : "液体(如water)"));
      var6.amount = new TextField(var3);
      var6.amount.setMessageText("数量");
      Table var7 = var0.table().get();

      try {
         if (var2 != null && !var2.isEmpty()) {
            TexPreview.add(var7, "item".equals(var4) ? "item" : "liquid", var2, null, 30.0F);
         }
      } catch (Throwable var9) {
      }

      var7.add(var6.item).width(150.0F).padRight(6.0F);
      pickButton(var7, "选", "Pick", "item".equals(var4) ? "items" : ("gas".equals(var4) ? "gas" : "liquid"), var10 -> var6.item.setText(var10));
      var7.add(var6.amount).width(70.0F).padRight(6.0F);

      Label var12 = unitLabel("item".equals(var4) ? "个/次" : "");
      var7.add(var12).width(130.0F).padRight(4.0F);
      if (var5 > 0.0F) {
         bindRate(var6.amount, var12, var5, "/秒");
      }

      B.button(var7, "删除", "Delete", () -> {
         var1.remove(var6);
         var7.remove();
      }, 70.0F, 44.0F);
      var0.row();
      var1.add(var6);
   }

   /**
    * 消耗区。顺序按用户要求：物品 → 电力 → 储能 → 液体/气体（产出区紧跟其后，见 renderProduce）。
    * 引擎口径（反编译实证，非推测）：
    *  - items amount = 每次制作消耗的个数（ConsumeItems.trigger 在 craft 时扣）
    *  - liquid amount = 每 tick 用量，每秒 = amount × 60（ConsumeLiquid.display 用 amount*60 打表）
    *  - power usage   = 每 tick 用电，每秒 = usage × 60（ConsumePower.display）
    *  - powerBuffered = 电量容量（总量，不是速率；PowerGraph 据此把建筑归进 batteries）
    * 气体在引擎里同属 Liquid（Liquid.gas 区分），而消费槽只有一个 consumes.liquid，
    * 所以「液体/气体」共用这一格，两个「选」按钮分别只列液体 / 只列气体。
    */
   private static void renderConsumes(Table var0, JsonValue var1, ParamEditorUI.ConsRow var2, List<ParamEditorUI.ConsItemRow> var3) {
      JsonValue var6 = var1.get("consumes");

      Table varHead = new Table();
      varHead.left();
      varHead.add("[accent]消耗 consumes[/]（不填=不需要消耗）").left().padRight(10.0F);
      helpButton(varHead,
         "消耗 = 供能/原料。与射出的弹药（ammoTypes/shootType）互相独立：不需要消耗指定物品才能射出指定弹药。\n"
            + "单位口径（引擎按「每 tick 值 ×60 显示成每秒」）：\n"
            + "  · 物品 items 的 amount = 每次制作消耗的个数（个/次）\n"
            + "  · 液体/气体 liquids 的 amount = 每秒 ×60（填 0.5 ⇒ 每秒 30）\n"
            + "  · 电力 power 的 usage = 每秒 ×60（填 1 ⇒ 每秒 60 电力；也可填 false = 不耗电）\n"
            + "  · 储电容量 powerBuffered = 电量总量（电池专用，与 power 互斥）\n"
            + "液体与气体同属引擎的 Liquid：填一行=只消耗这一种（引擎 ConsumeLiquid）；填多行=同时消耗全部（引擎 ConsumeLiquids，缺任何一种效率就归零）。\n"
            + "旧文件里的「liquid 单个物体」写法会自动读成一行，保存时统一改写成 liquids 数组。"
      );
      var0.add(varHead).left().padTop(8.0F);
      var0.row();

      // ==== 消耗物品 ====
      var0.add("物品 items（每次制作消耗的原料）").left().padTop(6.0F);
      var0.row();
      Table var8 = new Table();
      var0.add(var8).left();
      var0.row();
      if (var6 != null && var6.has("items")) {
         for (JsonValue var9 = var6.get("items").child; var9 != null; var9 = var9.next) {
            addConsItemRow(var8, var3, var9.getString("item", ""), String.valueOf(var9.getLong("amount", 1L)), "item", 0.0F);
         }
      }

      B.button(var0, "+ 添加物品消耗", "Add Item", () -> addConsItemRow(var8, var3, "", "", "item", 0.0F), 140.0F, 44.0F).padTop(4.0F);
      var0.row();

      // ==== 消耗电力 ====
      Table var7 = new Table();
      var7.left();
      var7.add("电力 power（耗电）").left().width(210.0F).padRight(6.0F);
      var2.power = new TextField(
         var6 != null && var6.has("power")
            ? (var6.get("power").isBoolean() ? String.valueOf(var6.getBoolean("power")) : String.valueOf(var6.getFloat("power", 0.0F)))
            : ""
      );
      var2.power.setMessageText("如 6.0 / false");
      var7.add(var2.power).width(150.0F).height(34.0F).padRight(6.0F);
      Label varPowerRate = unitLabel("");
      var7.add(varPowerRate).width(150.0F).left();
      bindRate(var2.power, varPowerRate, 60.0F, "/秒（电力）");
      var0.add(var7).left().padTop(6.0F).padBottom(2.0F);
      var0.row();

      // ==== 储电容量（电池） ====
      Table varBuffRow = new Table();
      varBuffRow.left();
      varBuffRow.add("储电容量 powerBuffered（电池专用）").left().width(320.0F).padRight(6.0F);
      var2.powerBuffered = new TextField(
         var6 != null && var6.has("powerBuffered") ? String.valueOf(var6.getFloat("powerBuffered", 0.0F)) : ""
      );
      var2.powerBuffered.setMessageText("如 4000");
      varBuffRow.add(var2.powerBuffered).width(150.0F).height(34.0F).padRight(6.0F);
      varBuffRow.add(unitLabel("电力（容量总量，非速率）")).left();
      var0.add(varBuffRow).left().padBottom(2.0F);
      var0.row();

      // ==== 消耗液体 / 气体（11/14 按用户要求：与产出液体同格式，逐行 +添加/-删除） ====
      var0.add("液体/气体 liquids（填多种=同时消耗全部，+添加/-删除）").left().padTop(6.0F);
      var0.row();
      Table var14 = new Table();
      var0.add(var14).left();
      var0.row();
      JsonValue varLiqArr = var6 != null && var6.has("liquids") ? var6.get("liquids") : null;
      if (varLiqArr != null && varLiqArr.isArray()) {
         for (JsonValue var21 = varLiqArr.child; var21 != null; var21 = var21.next) {
            addOutputLiquidRow(var14, var2.liquids, () -> {
            }, var21.getString("liquid", ""), String.valueOf(var21.getFloat("amount", 0.5F)), isGasName(var21.getString("liquid", "")));
         }
      } else if (var6 != null && var6.has("liquid") && var6.get("liquid").isObject()) {
         // 旧写法的单种液体（consumes.liquid）也读出来，保存时统一改成 liquids 数组
         JsonValue var22 = var6.get("liquid");
         addOutputLiquidRow(var14, var2.liquids, () -> {
         }, var22.getString("liquid", ""), String.valueOf(var22.getFloat("amount", 0.5F)), isGasName(var22.getString("liquid", "")));
      }

      B.button(var0, "+ 添加消耗液体/气体", "Add Liquid", () -> addOutputLiquidRow(var14, var2.liquids, () -> {
      }, "", "", false), 165.0F, 44.0F).padTop(4.0F);
      var0.row();
   }

   /**
    * 产出区。顺序按用户要求：物品 → 液体/气体 → 电力（紧跟在消耗区后面）。
    * 引擎口径（反编译实证）：
    *  - outputItems amount = 每次制作产出（craft 时累加取整 offload）
    *  - outputLiquids amount = 每 tick 产量，每秒 = amount × 60（updateTile 里 amount*inc 持续产出；
    *    StatValues.liquids(1.0) 也是 ×60 打表）⇒ 产出液体必须配 liquidCapacity>0，否则装满即卡住
    *  - powerProduction = 每 tick 发电，每秒 = ×60（本工具 newtest.CraftGenerator 用 powerProduction*60 打表）
    * 单/复数两种写法（outputItem/outputItems、outputLiquid/outputLiquids）引擎都认，
    * 这里统一写复数数组，同时清掉旧的单数键，避免两份并存。
    */
   private static void renderProduce(Table var0, JsonValue var1) {
      String varType = var1.getString("type", "");

      Table varHead = new Table();
      varHead.left();
      varHead.add("[accent]产出 produce[/]（每次工作完成/持续产出）").left().padRight(10.0F);
      helpButton(varHead,
         "产出与消耗用同一套单位口径：\n"
            + "  · 物品 amount = 每次制作产出几个（个/次，平均速率 = 数量×每秒制作次数）\n"
            + "  · 液体/气体 amount = 每秒 ×60（填 0.1 ⇒ 每秒 6）\n"
            + "    ⚠ 产出液体的方块必须有 liquidCapacity（>0），否则液体一装满进度就归零\n"
            + "  · 电力 powerProduction = 每秒 ×60（填 1 ⇒ 每秒 60 电力；0 = 只产物品不发电）\n"
            + "液体与气体同属引擎的 Liquid，共用一个 outputLiquids 池，两个「选」按钮分别只列液体/气体。\n"
            + "产物堆满 / 液体满 / 电力无处可送时效率归零，此时物品和电力都停止产出（引擎口径）。"
      );
      var0.add(varHead).left().padTop(10.0F);
      var0.row();

      boolean varOutItems = AmmoEditorUI.typeHasField(varType, "outputItems") || var1.has("outputItems");
      boolean varOutLiquids = AmmoEditorUI.typeHasField(varType, "outputLiquids") || var1.has("outputLiquids") || var1.has("outputLiquid");
      boolean varPowerOut = AmmoEditorUI.typeHasField(varType, "powerProduction") || var1.has("powerProduction");

      if (varOutItems) {
         var0.add("产出物品 outputItems（+添加/-删除）").left().padTop(4.0F);
         var0.row();
         Table varOutRows = new Table();
         var0.add(varOutRows).left();
         var0.row();
         JsonValue arr = var1.get("outputItems");
         if (arr != null && arr.isArray()) {
            for (JsonValue o = arr.child; o != null; o = o.next) {
               addOutputRow(varOutRows, arr, o, o.getString("item", ""), String.valueOf(o.getLong("amount", 1L)));
            }
         }
         B.button(var0, "+ 添加产出物品", "Add Output", () -> {
            JsonValue arr2 = var1.get("outputItems");
            if (arr2 == null || !arr2.isArray()) {
               arr2 = new JsonValue(ValueType.array);
               var1.addChild("outputItems", arr2);
            }
            JsonValue o = new JsonValue(ValueType.object);
            o.addChild("item", new JsonValue("copper"));
            o.addChild("amount", new JsonValue(2.0D));
            arr2.addChild(o);
            arr2.size++;   // arc JsonValue.addChild 不维护 size（与 addTexLayerRecord 同坑）
            addOutputRow(varOutRows, arr2, o, "copper", "2");
         }, 150.0F, 44.0F).padTop(4.0F);
         var0.row();
      }

      if (varOutLiquids) {
         var0.add("产出液体/气体 outputLiquids（+添加/-删除）").left().padTop(8.0F);
         var0.row();
         Table varLiqRows = new Table();
         var0.add(varLiqRows).left();
         var0.row();

         ArrayList<ParamEditorUI.OutLiquidRow> varRows = new ArrayList<>();
         Runnable varSync = () -> syncOutputLiquids(var1, varRows);
         JsonValue varSingle = var1.get("outputLiquid");
         JsonValue varArr = var1.get("outputLiquids");
         if (varArr != null && varArr.isArray()) {
            for (JsonValue varOne = varArr.child; varOne != null; varOne = varOne.next) {
               addOutputLiquidRow(varLiqRows, varRows, varSync, varOne.getString("liquid", ""), String.valueOf(varOne.getFloat("amount", 0.1F)), isGasName(varOne.getString("liquid", "")));
            }
         } else if (varSingle != null && varSingle.isObject()) {
            addOutputLiquidRow(varLiqRows, varRows, varSync, varSingle.getString("liquid", ""), String.valueOf(varSingle.getFloat("amount", 0.1F)), isGasName(varSingle.getString("liquid", "")));
         }

         B.button(var0, "+ 添加产出液体/气体", "Add Liquid", () -> addOutputLiquidRow(varLiqRows, varRows, varSync, "", "", false), 175.0F, 44.0F).padTop(4.0F);
         var0.row();
      }

      if (varPowerOut) {
         Table varPowerRow = new Table();
         varPowerRow.left();
         varPowerRow.add("产出电力 powerProduction").left().width(230.0F).padRight(6.0F);
         TextField varTf = new TextField(var1.has("powerProduction") ? String.valueOf(var1.getFloat("powerProduction", 0.0F)) : "");
         varTf.setMessageText("如 1.0（0 = 只产物品不发电）");
         varPowerRow.add(varTf).width(150.0F).height(34.0F).padRight(6.0F);
         Label varRate = unitLabel("");
         varPowerRow.add(varRate).width(150.0F).left();
         bindRate(varTf, varRate, 60.0F, "/秒（电力）");
         varTf.changed(() -> setNodeNumber(var1, "powerProduction", varTf.getText()));
         var0.add(varPowerRow).left().padTop(8.0F).padBottom(2.0F);
         var0.row();
      }
   }

   /** 按名字查引擎里的 Liquid 是不是气体（选择器/占位文案用；查不到按 false）。 */
   private static boolean isGasName(String var0) {
      try {
         if (var0 == null || var0.isEmpty()) {
            return false;
         }
         for (mindustry.type.Liquid var1 : Vars.content.liquids()) {
            if (var1.name.equals(var0)) {
               return var1.gas;
            }
         }
      } catch (Throwable ignored) {
      }
      return false;
   }

   /** 一行产出液体/气体：名字 + 选液体/选气体 + 数量(=N/秒) + 删除；改动立刻同步回 json。 */
   private static void addOutputLiquidRow(Table var0, List<ParamEditorUI.OutLiquidRow> var1, Runnable var2, String var3, String var4, boolean var5) {
      ParamEditorUI.OutLiquidRow var6 = new ParamEditorUI.OutLiquidRow();
      var6.name = new TextField(var3);
      var6.name.setMessageText("如 water / hydrogen");
      var6.amount = new TextField(var4);
      var6.amount.setMessageText("如 0.1");
      // 11/14：手打名字/数量也必须立刻同步（原来只有「选」按钮和「删除」会触发同步，
      // 手工输入的内容保存时根本进不了 json）。消耗区传进来的是空 Runnable（保存时整表重建），无副作用。
      var6.name.changed(var2);
      var6.amount.changed(var2);
      Table var7 = new Table();
      var7.left();

      try {
         if (var3 != null && !var3.isEmpty()) {
            TexPreview.add(var7, "liquid", var3, null, 30.0F);
         }
      } catch (Throwable var9) {
      }

      var7.add(var6.name).width(150.0F).padRight(6.0F);
      pickButton(var7, "选液体", "Liquid", "liquid", var10 -> {
         var6.name.setText(var10);
         var2.run();
      });
      pickButton(var7, "选气体", "Gas", "gas", var11 -> {
         var6.name.setText(var11);
         var2.run();
      });
      // 11/14 用户反馈：「选气体」右边紧接着数量输入框，容易被误读成「气体」的参数。
      // 这里先加一个「数量」标签、再留出间距，把数量框往右推开，归属一眼可辨。
      var7.add("数量").left().padRight(2.0F);
      var7.add(var6.amount).width(80.0F).padLeft(18.0F).padRight(6.0F);
      Label var12 = unitLabel("");
      var7.add(var12).width(130.0F).padRight(4.0F);
      bindRate(var6.amount, var12, 60.0F, "/秒（液量）");
      B.button(var7, "删除", "Delete", () -> {
         var1.remove(var6);
         var7.remove();
         var2.run();
      }, 70.0F, 44.0F);
      var0.add(var7).left();
      var0.row();
      var1.add(var6);
      var2.run();
   }

   /** 把 outputLiquids 写回根 json：空行跳过；没有有效行就整键删掉（同时清旧的单数键）。 */
   private static void syncOutputLiquids(JsonValue var0, List<ParamEditorUI.OutLiquidRow> var1) {
      JsonValue var2 = new JsonValue(ValueType.array);
      boolean var3 = false;

      for (ParamEditorUI.OutLiquidRow var4 : var1) {
         String var5 = var4.name.getText().trim();
         if (var5.isEmpty()) {
            continue;
         }
         float var6 = 0.1F;

         try {
            var6 = Float.parseFloat(var4.amount.getText().trim());
         } catch (Exception var8) {
         }

         JsonValue var7 = new JsonValue(ValueType.object);
         var7.addChild("liquid", new JsonValue(var5));
         var7.addChild("amount", new JsonValue((double)var6));
         var2.addChild(var7);
         var3 = true;
      }

      removeAll(var0, "outputLiquid");
      if (var3) {
         removeAll(var0, "outputLiquids");
         var0.addChild("outputLiquids", var2);
      } else {
         removeAll(var0, "outputLiquids");
      }
   }

   /** 消耗加成（itemsBoost / liquidsBoost / coolant）：仍在 consumes 里，排在产出区后面单独一块。 */
   private static void renderConsumeBoosts(
      Table var0,
      JsonValue var1,
      ParamEditorUI.ConsRow var2,
      List<ParamEditorUI.ConsItemRow> var4,
      List<ParamEditorUI.ConsItemRow> var5
   ) {
      JsonValue var6 = var1.get("consumes");

      Table varHead = new Table();
      varHead.left();
      varHead.add("[accent]消耗加成 consumes boost[/]（可选）").left().padRight(10.0F);
      helpButton(varHead,
         "加成 = 额外消耗提升性能（任意方块通用）：双管加水=冷却液；相位织物加速/扩容=物品加成填 phase-fabric。\n"
            + "护盾/治愈/加速的相位强化参数在各自字段区（phaseUseTime 等），配合 itemsBoost 的 phase-fabric 使用。\n"
            + "单位口径：itemsBoost 的 amount = 每次制作消耗个数；liquidsBoost 的 amount = 每秒 ×60；coolant 的 amount 同理 ×60，booster = 效率倍率。"
      );
      var0.add(varHead).left().padTop(10.0F);
      var0.row();

      var0.add("物品加成 itemsBoost（消耗物品提升性能，+添加/-删除）:").left().padTop(4.0F);
      var0.row();
      Table var10 = new Table();
      var0.add(var10).left();
      var0.row();
      if (var6 != null && var6.has("itemsBoost")) {
         for (JsonValue var11 = var6.get("itemsBoost").child; var11 != null; var11 = var11.next) {
            addConsItemRow(var10, var4, var11.getString("item", ""), String.valueOf(var11.getLong("amount", 1L)), "item", 0.0F);
         }
      }

      B.button(var0, "+ 添加物品加成", "Add Boost Item", () -> addConsItemRow(var10, var4, "", "", "item", 0.0F), 145.0F, 44.0F).padTop(4.0F);
      var0.row();
      var0.add("液体加成 liquidsBoost（消耗液体提升性能，+添加/-删除）:").left().padTop(4.0F);
      var0.row();
      Table var15 = new Table();
      var0.add(var15).left();
      var0.row();
      if (var6 != null && var6.has("liquidsBoost")) {
         for (JsonValue var12 = var6.get("liquidsBoost").child; var12 != null; var12 = var12.next) {
            addConsItemRow(var15, var5, var12.getString("liquid", ""), String.valueOf(var12.getLong("amount", 1L)), "liquid", 60.0F);
         }
      }

      B.button(var0, "+ 添加液体加成", "Add Boost Liquid", () -> addConsItemRow(var15, var5, "", "", "liquid", 60.0F), 145.0F, 44.0F).padTop(4.0F);
      var0.row();
      Table var16 = new Table();
      var16.left();
      var16.add("冷却液加成 coolant").left().width(150.0F).padRight(6.0F);
      JsonValue var13 = var6 != null && var6.has("coolant") ? var6.get("coolant") : null;
      var2.coolAmt = new TextField(var13 != null ? String.valueOf(var13.getFloat("amount", 0.4F)) : "");
      var2.coolAmt.setMessageText("用量如0.4");
      var16.add(var2.coolAmt).width(80.0F).height(34.0F).padRight(6.0F);
      var2.coolOpt = new TextField(var13 != null ? String.valueOf(var13.getBoolean("optional", false)) : "");
      var2.coolOpt.setMessageText("可选true/false");
      var16.add(var2.coolOpt).width(110.0F).height(34.0F).padRight(6.0F);
      var2.coolBoost = new TextField(var13 != null ? String.valueOf(var13.getFloat("booster", 1.5F)) : "");
      var2.coolBoost.setMessageText("倍率如1.5");
      var16.add(var2.coolBoost).width(90.0F).height(34.0F);
      var0.add(var16).left().padTop(4.0F);
      var0.row();
   }

   /** 消耗区 + 产出区 + 加成区 一次渲染（产出必须紧跟在消耗后面，见用户 11/14 要求）。 */
   private static void renderConsumeProduceAll(
      Table var0,
      JsonValue var1,
      ParamEditorUI.ConsRow var2,
      List<ParamEditorUI.ConsItemRow> var3,
      List<ParamEditorUI.ConsItemRow> var4,
      List<ParamEditorUI.ConsItemRow> var5
   ) {
      renderConsumes(var0, var1, var2, var3);
      renderProduce(var0, var1);
      renderConsumeBoosts(var0, var1, var2, var4, var5);
   }

   private static void updateConsumes(
      JsonValue var0,
      ParamEditorUI.ConsRow var1,
      List<ParamEditorUI.ConsItemRow> var2,
      List<ParamEditorUI.ConsItemRow> var3,
      List<ParamEditorUI.ConsItemRow> var4
   ) {
      if (var1 != null && var1.power != null) {
         JsonValue var5 = new JsonValue(ValueType.object);
         boolean var6 = false;
         // 11/13 电池：consumes.powerBuffered（储电容量）与 power 互斥 —— 引擎按 buffered 建 ConsumePower，
         // 两者同时写会互相覆盖。这里优先 powerBuffered，有值就不写 power。
         float buffered = 0.0F;
         if (var1.powerBuffered != null) {
            String bstr = var1.powerBuffered.getText().trim();
            if (!bstr.isEmpty()) {
               try {
                  buffered = Float.parseFloat(bstr);
               } catch (Exception ignoredBuffered) {
                  buffered = 0.0F;
               }
            }
         }

         if (buffered > 0.0F) {
            var5.addChild("powerBuffered", new JsonValue((double)buffered));
            var6 = true;
         }

         String var7 = var1.power.getText().trim();
         if (buffered <= 0.0F && !var7.isEmpty()) {
            try {
               if (var7.equalsIgnoreCase("false")) {
                  var5.addChild("power", new JsonValue(false));
               } else {
                  var5.addChild("power", new JsonValue((double)Float.parseFloat(var7)));
               }

               var6 = true;
            } catch (Exception var25) {
            }
         }

         JsonValue var8 = new JsonValue(ValueType.array);
         boolean var9 = false;

         for (ParamEditorUI.ConsItemRow var11 : var2) {
            String var12 = var11.item.getText().trim();
            if (!var12.isEmpty()) {
               long var13 = 1L;

               try {
                  var13 = Long.parseLong(var11.amount.getText().trim());
               } catch (Exception var24) {
               }

               JsonValue var15 = new JsonValue(ValueType.object);
               var15.addChild("item", new JsonValue(var12));
               var15.addChild("amount", new JsonValue(var13));
               var8.addChild(var15);
               var9 = true;
            }
         }

         if (var9) {
            var5.addChild("items", var8);
            var6 = true;
         }

         JsonValue var26 = new JsonValue(ValueType.array);
         boolean var27 = false;

         for (ParamEditorUI.ConsItemRow var30 : var3) {
            String var14 = var30.item.getText().trim();
            if (!var14.isEmpty()) {
               long var34 = 1L;

               try {
                  var34 = Long.parseLong(var30.amount.getText().trim());
               } catch (Exception var23) {
               }

               JsonValue var17 = new JsonValue(ValueType.object);
               var17.addChild("item", new JsonValue(var14));
               var17.addChild("amount", new JsonValue(var34));
               var26.addChild(var17);
               var27 = true;
            }
         }

         if (var27) {
            var5.addChild("itemsBoost", var26);
            var6 = true;
         }

         JsonValue var29 = new JsonValue(ValueType.array);
         boolean var31 = false;

         for (ParamEditorUI.ConsItemRow var35 : var4) {
            String var16 = var35.item.getText().trim();
            if (!var16.isEmpty()) {
               // 11/14：液体加成的 amount 是每 tick 浮点用量（ConsumeLiquid.amount 为 float），
               // 原来按 long 解析会把 0.5 判成非法而回落成 1，涨了 120 倍耗液量。
               float var40 = 1.0F;

               try {
                  var40 = Float.parseFloat(var35.amount.getText().trim());
               } catch (Exception var22) {
               }

               JsonValue var19 = new JsonValue(ValueType.object);
               var19.addChild("liquid", new JsonValue(var16));
               var19.addChild("amount", new JsonValue((double)var40));
               var29.addChild(var19);
               var31 = true;
            }
         }

         if (var31) {
            var5.addChild("liquidsBoost", var29);
            var6 = true;
         }

         // 11/14：消耗液体/气体改成多行，写 consumes.liquids（数组，引擎按 ConsumeLiquids 同时扣全部）。
         // 旧的单数 consumes.liquid 不再写（会被 ConsumeLiquid 单条覆盖），统一走 liquids。
         JsonValue varLiqStack = new JsonValue(ValueType.array);
         boolean varAnyLiq = false;

         for (ParamEditorUI.OutLiquidRow varLiqRow : var1.liquids) {
            String varLiqName = varLiqRow.name.getText().trim();
            if (varLiqName.isEmpty()) {
               continue;
            }

            float varLiqAmount = 0.5F;

            try {
               varLiqAmount = Float.parseFloat(varLiqRow.amount.getText().trim());
            } catch (Exception varLiqEx) {
            }

            JsonValue varLiqOne = new JsonValue(ValueType.object);
            varLiqOne.addChild("liquid", new JsonValue(varLiqName));
            varLiqOne.addChild("amount", new JsonValue((double)varLiqAmount));
            varLiqStack.addChild(varLiqOne);
            varAnyLiq = true;
         }

         if (varAnyLiq) {
            var5.addChild("liquids", varLiqStack);
            var6 = true;
         }

         String var37 = var1.coolAmt.getText().trim();
         if (!var37.isEmpty()) {
            // 11/14：输入框现在带「不是数字」提示，非法文本不能一路抛到保存流程里
            float varCool = 0.4F;

            try {
               varCool = Float.parseFloat(var37);
            } catch (Exception varCoolEx) {
            }

            JsonValue var39 = new JsonValue(ValueType.object);
            var39.addChild("amount", new JsonValue((double)varCool));
            var39.addChild("optional", new JsonValue(var1.coolOpt.getText().trim().equalsIgnoreCase("true")));
            float var41 = 1.0F;

            try {
               var41 = Float.parseFloat(var1.coolBoost.getText().trim());
            } catch (Exception var20) {
            }

            var39.addChild("booster", new JsonValue((double)var41));
            var5.addChild("coolant", var39);
            var6 = true;
         }

         var0.remove("consumes");
         if (var6) {
            var0.addChild("consumes", var5);
         }
      }
   }

   /** 写字符串字段：有该字段就就地改值（保持键顺序），没有就追加。 */
   private static void setNodeString(JsonValue var0, String var1, String var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 != null) {
         var3.set(var2);
      } else {
         var0.addChild(var1, new JsonValue(var2));
      }
   }

   /** 写数值字段：解析失败按 1（与 consumes 的 items 兜底一致），就地改值不走「删了再加」（会打乱键顺序）。 */
   private static void setNodeLong(JsonValue var0, String var1, String var2) {
      long var3 = 1L;
      try {
         var3 = Long.parseLong(var2.trim());
      } catch (Exception ignored) {
      }
      JsonValue var4 = var0.get(var1);
      if (var4 != null) {
         var4.set((double)var3, var1);
      } else {
         var0.addChild(var1, new JsonValue(var3));
      }
   }

   /** 一行产出物品：物品名 + 选 + 数量(个/次) + 删除；改动立即写进该条 JsonValue。 */
   private static void addOutputRow(Table var0, JsonValue var1, JsonValue var2, String var3, String var4) {
      Table var5 = new Table();
      var5.left();

      try {
         if (var3 != null && !var3.isEmpty()) {
            TexPreview.add(var5, "item", var3, null, 30.0F);
         }
      } catch (Throwable var6) {
      }

      TextField var7 = new TextField(var3);
      var7.setMessageText("物品(如copper)");
      var7.changed(() -> setNodeString(var2, "item", var7.getText().trim()));
      var5.add(var7).width(150.0F).padRight(6.0F);
      pickButton(var5, "选", "Pick", "items", var8 -> {
         var7.setText(var8);
         setNodeString(var2, "item", var8);
      });
      TextField var9 = new TextField(var4);
      var9.setMessageText("数量");
      var9.changed(() -> setNodeLong(var2, "amount", var9.getText().trim()));
      var5.add(var9).width(80.0F).padRight(6.0F);
      var5.add(unitLabel("个/次制作")).width(120.0F).padRight(4.0F);
      B.button(var5, "删除", "Delete", () -> {
         removeChild(var1, var2);
         var5.remove();
      }, 70.0F, 44.0F);
      var0.add(var5).left();
      var0.row();
   }

   private static void addReqRow(Table var0, List<ParamEditorUI.ReqRow> var1, String var2, String var3) {
      ParamEditorUI.ReqRow var4 = new ParamEditorUI.ReqRow();
      var4.item = new TextField(var2);
      var4.item.setMessageText("材料(如copper)");
      var4.amount = new TextField(var3);
      var4.amount.setMessageText("数量");
      Table var5 = var0.table().get();

      try {
         if (var2 != null && !var2.isEmpty()) {
            TexPreview.add(var5, "item", var2, null, 30.0F);
         }
      } catch (Throwable var7) {
      }

      var5.add(var4.item).width(150.0F).padRight(8.0F);
      var5.add(var4.amount).width(70.0F).padRight(8.0F);
      B.button(var5, "删除", "Delete", () -> {
         var1.remove(var4);
         var5.remove();
      }, 70.0F, 44.0F);
      var0.row();
      var1.add(var4);
   }

   /**
    * 11/20 核心：研究消耗 researchCost（Block 的 ItemStack[]）。
    * 引擎事实（Block.java:1102-1116）：researchRequirements() 在 researchCost != null 时直接返回它，
    * 否则按 requirements × researchCostMultiplier 估算；核心模板没写这个键，所以默认只有估算值。
    * 逐条即时写进根 json（不走 save 的列表参数），由「保存」统一落盘；删空即移除该键、回到自动估算。
    */
   private static void renderResearchCost(Table var0, JsonValue var1) {
      var0.add("研究消耗 researchCost（解锁该核心要付的材料，+添加材料/-删除）:").left().padTop(8.0F);
      var0.row();
      helpButton(var0, "引擎事实：researchCost 是 ItemStack[]，Block.researchRequirements() 优先用它；"
         + "没写该键时按建造配方 requirements 乘研究倍率自动估算（原版 Erekir 方块大量直接写该字段）。"
         + "把它删空就等于回到自动估算。");
      Table var2 = new Table();
      var2.left();
      var0.add(var2).left();
      var0.row();
      JsonValue[] var3 = new JsonValue[]{var1.get("researchCost")};
      if (var3[0] != null && var3[0].isArray()) {
         for (JsonValue var5 = var3[0].child; var5 != null; var5 = var5.next) {
            if (var5.isObject()) {
               addResearchCostRow(var2, var1, var3, var5);
            }
         }
      }

      B.button(var0, "+ 添加研究消耗", "Add Cost", () -> {
         if (var3[0] == null || !var3[0].isArray()) {
            // 历史脏数据里可能已有非数组的同名键，先清干净再建，避免出现两个 researchCost
            removeAll(var1, "researchCost");
            var3[0] = new JsonValue(ValueType.array);
            var1.addChild("researchCost", var3[0]);
         }
         JsonValue var6 = new JsonValue(ValueType.object);
         var6.addChild("item", new JsonValue(""));
         var6.addChild("amount", new JsonValue(100L));
         var3[0].addChild(var6);
         addResearchCostRow(var2, var1, var3, var6);
      }, 180.0F, 44.0F).padTop(4.0F);
      var0.row();
   }

   /** 研究消耗的一行：材料（带「选」按钮）+ 数量 + 删除；改动即时写回 researchCost 里的这一条 */
   private static void addResearchCostRow(Table var0, JsonValue var1, JsonValue[] var2, JsonValue var3) {
      Table var4 = new Table();
      var4.left();
      String var5 = var3.getString("item", "");
      try {
         if (!var5.isEmpty()) {
            TexPreview.add(var4, "item", var5, null, 30.0F);
         }
      } catch (Throwable var6) {
      }
      TextField var7 = new TextField(var5);
      var7.setMessageText("材料(如copper)");
      var7.setMaxLength(30);
      var7.changed(() -> setField(var3, "item", var7.getText().trim()));
      var4.add(var7).width(150.0F).height(34.0F).padRight(6.0F);
      pickButton(var4, "选", "Pick", "items", var8 -> {
         var7.setText(var8);
         setField(var3, "item", var8);
      });
      TextField var9 = new TextField(var3.has("amount") ? String.valueOf(var3.getLong("amount", 1L)) : "");
      var9.setMaxLength(11);
      var9.changed(() -> setAmount(var3, "amount", var9.getText().trim(), true));
      var4.add(var9).width(80.0F).height(34.0F).padRight(6.0F);
      B.button(var4, "删除", "Delete", () -> {
         if (var2[0] == null) {
            var4.remove();
            return;
         }
         removeChild(var2[0], var3);
         if (var2[0].size == 0) {
            removeAll(var1, "researchCost");
            var2[0] = null;
         }
         var4.remove();
      }, 70.0F, 34.0F);
      var0.add(var4).left();
      var0.row();
   }

   private static void addResRow(Table var0, List<TextField> var1, String var2) {
      TextField var3 = new TextField(var2);
      var3.setMessageText("科技名(如copper-wall)");
      Table var4 = var0.table().get();
      var4.add(var3).width(220.0F).padRight(8.0F);
      B.button(var4, "删除", "Delete", () -> {
         var1.remove(var3);
         var4.remove();
      }, 70.0F, 44.0F);
      var0.row();
      var1.add(var3);
   }

   private static void addTreadRow(Table var0, List<TextField> var1, String var2, String var3, String var4, String var5) {
      Table var6 = var0.table().get();
      TextField var7 = new TextField(var2);
      var7.setMessageText("x");
      TextField var8 = new TextField(var3);
      var8.setMessageText("y");
      TextField var9 = new TextField(var4);
      var9.setMessageText("宽");
      TextField var10 = new TextField(var5);
      var10.setMessageText("高");
      var6.add(var7).width(70.0F).padRight(4.0F);
      var6.add(var8).width(70.0F).padRight(4.0F);
      var6.add(var9).width(70.0F).padRight(4.0F);
      var6.add(var10).width(70.0F).padRight(8.0F);
      B.button(var6, "删除", "Delete", () -> {
         var1.remove(var7);
         var1.remove(var8);
         var1.remove(var9);
         var1.remove(var10);
         var6.remove();
      }, 70.0F, 44.0F);
      var0.row();
      var1.add(var7);
      var1.add(var8);
      var1.add(var9);
      var1.add(var10);
   }

   private static void addWeaponRow(Table var0, List<TextField> var1, String var2, Path var3, JsonValue var4, ModState var5) {
      TextField var6 = new TextField(var2);
      var6.setMessageText("武器名(如healGun)");
      Table var7 = var0.table().get();
      var7.add(var6).width(180.0F).padRight(8.0F);
      B.button(var7, "编辑弹药", "Edit Ammo", () -> AmmoEditorUI.edit(var3, var4, "weapons", var5), 110.0F, 40.0F).padRight(4.0F);
      B.button(var7, "删除", "Delete", () -> {
         var1.remove(var6);
         var7.remove();
      }, 70.0F, 40.0F);
      var0.row();
      var1.add(var6);
   }

   static void switchBuffType(JsonValue var0, Path var1, String var2) {
      try {
         var0.remove("type");
         var0.addChild("type", new JsonValue(var2));
         Files.write(var1, var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         Vars.ui.showInfoToast("已切换为 " + var2 + "（下方对应参数填完再保存一次）", 2.0F);
      } catch (Exception var4) {
         Vars.ui.showInfoToast("切换失败: " + var4, 3.0F);
      }
   }

   public static String liquidPresetJson(String var0) {
      switch (var0) {
         case "water":
            return "{\"color\":\"596ab8\",\"lightColor\":\"96b6e8\",\"viscosity\":0.5,\"temperature\":0.5,\"heatCapacity\":0.4,\"flammability\":0.0,\"explosiveness\":0.0,\"gas\":false,\"coolant\":true,\"effect\":\"none\"}";
         case "tainted":
            return "{\"color\":\"0e2432\",\"lightColor\":\"0e2432\",\"viscosity\":0.6,\"temperature\":0.5,\"heatCapacity\":0.4,\"flammability\":0.0,\"explosiveness\":0.0,\"gas\":false,\"coolant\":true,\"effect\":\"none\"}";
         case "oil":
            return "{\"color\":\"0c0c0c\",\"lightColor\":\"0c0c0c\",\"viscosity\":0.8,\"temperature\":0.5,\"heatCapacity\":0.7,\"flammability\":1.2,\"explosiveness\":1.2,\"gas\":false,\"coolant\":false,\"effect\":\"none\"}";
         case "cryofluid":
            return "{\"color\":\"9ab2ff\",\"lightColor\":\"9ab2ff\",\"viscosity\":0.01,\"temperature\":0.0,\"heatCapacity\":0.9,\"flammability\":0.0,\"explosiveness\":0.0,\"gas\":false,\"coolant\":true,\"effect\":\"none\"}";
         case "slag":
            return "{\"color\":\"ff7a5b\",\"lightColor\":\"ff9b63\",\"viscosity\":0.8,\"temperature\":1.0,\"heatCapacity\":0.0,\"flammability\":0.0,\"explosiveness\":0.0,\"gas\":false,\"coolant\":false,\"effect\":\"melting\"}";
         default:
            return null;
      }
   }

   static void applyLiquidPreset(JsonValue var0, List<ParamEditorUI.FieldEdit> var1, Path var2, String var3) {
      String var4 = liquidPresetJson(var3);
      if (var4 != null) {
         try {
            JsonValue var5 = new JsonReader().parse(var4);

            for (JsonValue var6 = var5.child; var6 != null; var6 = var6.next) {
               JsonValue var7 = var0.get(var6.name);
               if (var7 != null) {
                  for (ParamEditorUI.FieldEdit var9 : var1) {
                     if (var9.name.equals(var6.name)) {
                        if (var6.isBoolean()) {
                           var9.tf.setText(String.valueOf(var6.asBoolean()));
                        } else if (var6.isDouble()) {
                           var9.tf.setText(String.valueOf(var6.asDouble()));
                        } else {
                           var9.tf.setText(var6.asString());
                        }
                     }
                  }

                  var0.remove(var6.name);
               }

               JsonValue var11;
               if (var6.isBoolean()) {
                  var11 = new JsonValue(var6.asBoolean());
               } else if (var6.isDouble()) {
                  var11 = new JsonValue(var6.asDouble());
               } else if (var6.isLong()) {
                  var11 = new JsonValue(var6.asLong());
               } else {
                  var11 = new JsonValue(var6.asString());
               }

               var11.name = var6.name;
               var0.addChild(var11);
            }

            Files.write(var2, var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
            Vars.ui.showInfoToast("已套用参考外观（" + var3 + "），改动已写入文件", 2.0F);
         } catch (Exception var10) {
            Vars.ui.showInfoToast("套用失败: " + var10, 3.0F);
         }
      }
   }

   /** 设置/新增字符串字段（不存在则新增），供 plans 编辑复用 */
   private static void setField(JsonValue var0, String var1, String var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 != null) {
         var3.set(var2);
      } else {
         var0.addChild(var1, new JsonValue(var2));
      }
   }

   /** 从数组型 JsonValue 中按引用删除某个子节点（arc 的 remove 只支持 int/String，故按索引定位） */
   private static void removeChild(JsonValue var0, JsonValue var1) {
      int var2 = 0;
      for (JsonValue var3 = var0.child; var3 != null; var3 = var3.next) {
         if (var3 == var1) {
            var0.remove(var2);
            return;
         }
         var2++;
      }
   }

   /** 数字写进 json（整数性统一用 long，液体量用 double） */
   private static void setAmount(JsonValue var0, String var1, String var2, boolean var3) {
      try {
         if (var3) {
            long var4 = Long.parseLong(var2);
            JsonValue var6 = var0.get(var1);
            if (var6 != null) {
               var6.set(var4, null);
            } else {
               var0.addChild(var1, new JsonValue(var4));
            }
         } else {
            double var7 = Double.parseDouble(var2);
            JsonValue var9 = var0.get(var1);
            if (var9 != null) {
               var9.set(var7, null);
            } else {
               var0.addChild(var1, new JsonValue(var7));
            }
         }
      } catch (Exception varEx) {
      }
   }

   /** 每条配方的「参数集合」（消耗资源 + 耗时）折叠状态：键 "plan:&lt;i&gt;" / "upg:&lt;i&gt;"。
    *  打开参数页时清空 = 默认收起：整页每条配方只占一行，点行尾「▸ 参数」才展开这条配方自己的面板。 */
   private static final java.util.Set<String> openSections = new java.util.HashSet<>();

   private static boolean sectionOpen(String var0) {
      return openSections.contains(var0);
   }

   private static void toggleSection(String var0, Runnable var1) {
      if (!openSections.add(var0)) openSections.remove(var0);
      var1.run();
   }

   /** arc 的 JsonValue.addChild 只挂链表、不维护 size（解析器才维护），运行时增删后 size 会失真：
    *  这里按真实子节点数一遍并把 size 校正回去，避免 while(size…) 死循环（曾导致开页 100% CPU 卡死）。 */
   private static int arrSize(JsonValue var0) {
      if (var0 == null) return 0;
      int var1 = 0;
      for (JsonValue var2 = var0.child; var2 != null; var2 = var2.next) var1++;
      var0.size = var1;
      return var1;
   }

   /** 取 root[key][index]（每条配方自己的消耗对象）；数组不够长就补空对象，保证与 plans/upgrades 同序 */
   private static JsonValue costEntry(JsonValue var0, String var1, int var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 == null || !var3.isArray()) {
         var3 = new JsonValue(ValueType.array);
         var0.addChild(var1, var3);
      }

      while (arrSize(var3) <= var2) {
         JsonValue var4 = new JsonValue(ValueType.object);
         var4.addChild("items", new JsonValue(ValueType.array));
         var4.addChild("liquids", new JsonValue(ValueType.array));
         var3.addChild(var4);
      }

      JsonValue var5 = var3.get(var2);
      return var5 != null && var5.isObject() ? var5 : null;
   }

   /** 配方被删掉时同步删它的消耗条目（保持与 plans/upgrades 同序） */
   private static void removeCostEntry(JsonValue var0, String var1, int var2) {
      JsonValue var3 = var0.get(var1);
      if (var3 != null && var3.isArray() && var2 >= 0 && var2 < arrSize(var3)) {
         var3.remove(var2);
      }
   }

   /**
    * 这条配方自己的消耗：withItems 时画「固体」（ItemStack），另有「液体/气体」（LiquidStack，
    * 气体在引擎里就是液体的一种）。数据落点 root[key][index] = { items:[{item,amount}], liquids:[{liquid,amount}] }。
    * 引擎事实：制造方案的固体由原版 plans[].requirements 负责；液体/气体、以及升级配方的任何消耗引擎都没有，
    * 由本方块类自己扣（见 AnimUnitFactory.planCosts / upgradeCosts）。
    */
   private static void renderRecipeCost(Table var0, JsonValue var1, String var2, int var3, boolean withItems, Runnable rerender) {
      JsonValue entry = costEntry(var1, var2, var3);
      if (entry == null) {
         return;
      }

      if (withItems) {
         JsonValue node = entry.get("items");
         if (node == null || !node.isArray()) {
            node = new JsonValue(ValueType.array);
            entry.addChild("items", node);
         }

         final JsonValue itemsNode = node;
         var0.add("[lightgray]  固体 items:[/]").left().padLeft(16.0F);
         var0.row();
         for (JsonValue row = itemsNode.child; row != null; row = row.next) {
            if (!row.isObject()) {
               continue;
            }

            final JsonValue var8 = row;
            Table var9 = new Table();
            var9.left();
            TextField var10 = new TextField(var8.getString("item", ""));
            var10.setMessageText("物品");
            var10.setMaxLength(30);
            var10.changed(() -> setField(var8, "item", var10.getText().trim()));
            var9.add(var10).width(120.0F).height(32.0F).padRight(4.0F);
            pickButton(var9, "选", "Pick", "items", v -> {
               var10.setText(v);
               setField(var8, "item", v);
            });
            TextField var11 = new TextField(var8.has("amount") ? String.valueOf(var8.getLong("amount", 1L)) : "");
            var11.setMaxLength(8);
            var11.changed(() -> setAmount(var8, "amount", var11.getText().trim(), true));
            var9.add(var11).width(80.0F).height(32.0F).padRight(4.0F);
            B.button(var9, "删除", "Del", () -> {
               removeChild(itemsNode, var8);
               rerender.run();
            }, 70.0F, 32.0F);
            var0.add(var9).left().padLeft(24.0F).padBottom(2.0F);
            var0.row();
         }

         B.button(var0, "+ 添加固体", "Add Item", () -> {
            JsonValue var12 = new JsonValue(ValueType.object);
            var12.addChild("item", new JsonValue(""));
            var12.addChild("amount", new JsonValue(1L));
            itemsNode.addChild(var12);
            rerender.run();
         }, 120.0F, 34.0F).padLeft(24.0F);
         var0.row();
      }

      JsonValue node = entry.get("liquids");
      if (node == null || !node.isArray()) {
         node = new JsonValue(ValueType.array);
         entry.addChild("liquids", node);
      }

      final JsonValue liquidsNode = node;
      var0.add("[lightgray]  液体/气体 liquids:[/]").left().padLeft(16.0F);
      var0.row();
      for (JsonValue row = liquidsNode.child; row != null; row = row.next) {
         if (!row.isObject()) {
            continue;
         }

         final JsonValue var13 = row;
         Table var14 = new Table();
         var14.left();
         TextField var15 = new TextField(var13.getString("liquid", ""));
         var15.setMessageText("液体/气体");
         var15.setMaxLength(30);
         var15.changed(() -> setField(var13, "liquid", var15.getText().trim()));
         var14.add(var15).width(120.0F).height(32.0F).padRight(4.0F);
         pickButton(var14, "选", "Pick", "liquids", v -> {
            var15.setText(v);
            setField(var13, "liquid", v);
         });
         TextField var16 = new TextField(var13.has("amount") ? String.valueOf(var13.getFloat("amount", 0.0F)) : "");
         var16.setMaxLength(10);
         var16.changed(() -> setAmount(var13, "amount", var16.getText().trim(), false));
         var14.add(var16).width(80.0F).height(32.0F).padRight(4.0F);
         B.button(var14, "删除", "Del", () -> {
            removeChild(liquidsNode, var13);
            rerender.run();
         }, 70.0F, 32.0F);
         var0.add(var14).left().padLeft(24.0F).padBottom(2.0F);
         var0.row();
      }

      B.button(var0, "+ 添加液体/气体", "Add Liquid", () -> {
         JsonValue var17 = new JsonValue(ValueType.object);
         var17.addChild("liquid", new JsonValue(""));
         var17.addChild("amount", new JsonValue(0.0D));
         liquidsNode.addChild(var17);
         rerender.run();
      }, 160.0F, 34.0F).padLeft(24.0F);
      var0.row();
   }

   /** 生产方案 plans 编辑：列出每个方案的单位 / 耗时 / 材料，可增删方案与材料；直接改 var1(根 JSON)，由「保存」落盘 */
   private static void renderPlans(Table var0, JsonValue var1) {
      renderPlans(var0, var1, null);
   }

   /** 11/8：加工程状态版 —— 单位名支持「选」按钮（原版 + 工程内单位），并顺手提示 hitSize 装不装得下。 */
   private static void renderPlans(Table var0, JsonValue var1, ModState var2) {
      // 11/18：方案区自成一个子表 —— 增删方案/材料后只重建这一块。
      // 原写法是 clear() 整页再只画方案区，等于把「升级配方 / 解锁 / 其它字段」一起清掉，
      // 用户看到的就是「点了就重置、之前填的东西全没了」。
      Table body = new Table();
      body.left();
      var0.add(body).left().expandX();
      var0.row();
      fillPlans(body, var1, var2);
   }

   /** 只画「生产方案」这一块内容（renderPlans 负责给它分配子表） */
   private static void fillPlans(Table var0, JsonValue var1, ModState var2) {
      sectionHeader(var0, "生产方案 plans（由本工厂制造的单位 + 耗时 + 材料）");
      JsonValue var2x = var1.get("plans");
      if (var2x == null || !var2x.isArray()) {
         B.button(var0, "+ 添加生产方案 plans", "Add Plan", () -> {
            JsonValue var3 = new JsonValue(ValueType.array);
            JsonValue var4 = new JsonValue(ValueType.object);
            var4.addChild("unit", new JsonValue("dagger"));
            var4.addChild("time", new JsonValue(400.0D));
            JsonValue var5 = new JsonValue(ValueType.array);
            JsonValue var6 = new JsonValue(ValueType.object);
            var6.addChild("item", new JsonValue("copper"));
            var6.addChild("amount", new JsonValue(1L));
            var5.addChild(var6);
            var4.addChild("requirements", var5);
            var3.addChild(var4);
            var1.addChild("plans", var3);
            var0.clear();
            fillPlans(var0, var1, var2);
         }, 170.0F, 44.0F).padTop(4.0F);
         var0.row();
         return;
      }

      final JsonValue var2f = var2x;
      Runnable var7 = () -> {
         var0.clear();
         fillPlans(var0, var1, var2);
      };
      int varPlanIdx = 0;

      for (JsonValue var8 = var2f.child; var8 != null; var8 = var8.next) {
         if (!var8.isObject()) {
            continue;
         }

         final JsonValue var9 = var8;
         varPlanIdx++;
         final int planIdx = varPlanIdx - 1;   // planCosts 里与这条方案对应的下标
         Table var10 = new Table();
         var10.left();
         var10.add("[lightgray]方案 #" + varPlanIdx + ":[/]").left().padRight(8.0F);
         var10.add("单位 unit（制造出的单位 id）:").left().padRight(6.0F);
         TextField var11 = new TextField(var9.getString("unit", ""));
         var11.setMessageText("如 dagger / mace");
         var11.setMaxLength(40);
         var11.changed(() -> setField(var9, "unit", var11.getText().trim()));
         var10.add(var11).width(160.0F).height(34.0F).padRight(4.0F);
         // 「选」按钮：arc 的 setText 是程序化赋值，默认不发 ChangeEvent（programmaticChangeEvents=false），
         // 原来只 setText 不改 json → 选完单位按保存，json 里还是旧值，重开就"重置"了。这里直接写 json。
         pickButton(var10, "选", "Pick", "units", v -> {
            var11.setText(v);
            var11.change();   // 手动发一次 ChangeEvent，让上面的 changed 回调把值写进 json
            setField(var9, "unit", v);
         });
         B.button(var10, "删除此方案", "Del Plan", () -> {
            removeChild(var2f, var9);
            removeCostEntry(var1, "planCosts", planIdx);
            var7.run();
         }, 100.0F, 36.0F);
         // 正右后方：这条方案自己的参数集合（耗时 + 材料 + 液体/气体），「▸」展开、「▾」收起
         final String sec = "plan:" + planIdx;
         B.compactButton(var10, sectionOpen(sec) ? "▾ 参数" : "▸ 参数",
            () -> toggleSection(sec, var7), 82.0F, 36.0F);
         var0.add(var10).left().expandX().padBottom(3.0F);
         var0.row();
         if (!sectionOpen(sec)) continue;   // 收起时这条方案只占一行

         Table varPanel = new Table();
         varPanel.left();
         var0.add(varPanel).left().expandX();
         var0.row();
         Table varTimeRow = new Table();
         varTimeRow.left();
         varTimeRow.add("[lightgray]  耗时 time[/] [gray](帧,60=1秒):[/]").left().padRight(6.0F);
         TextField var12 = new TextField(var9.has("time") ? String.valueOf(var9.getFloat("time", 0.0F)) : "");
         var12.setMaxLength(8);
         var12.changed(() -> {
            try {
               double var13 = Double.parseDouble(var12.getText().trim());
               JsonValue var14 = var9.get("time");
               if (var14 != null) {
                  var14.set(var13, null);
               } else {
                  var9.addChild("time", new JsonValue(var13));
               }
            } catch (Exception varEx) {
            }
         });
         varTimeRow.add(var12).width(90.0F).height(34.0F);
         varPanel.add(varTimeRow).left().padBottom(3.0F);
         varPanel.row();
         varPanel.add("[lightgray]  材料 requirements:[/]").left();
         varPanel.row();
         JsonValue var15 = var9.get("requirements");
         if (var15 != null && var15.isArray()) {
            for (JsonValue var16 = var15.child; var16 != null; var16 = var16.next) {
               if (!var16.isObject()) {
                  continue;
               }

               final JsonValue var17 = var16;
               Table var18 = new Table();
               var18.left();
               TextField var19 = new TextField(var17.getString("item", ""));
               var19.setMessageText("物品");
               var19.setMaxLength(30);
               var19.changed(() -> setField(var17, "item", var19.getText().trim()));
               var18.add(var19).width(120.0F).height(32.0F).padRight(4.0F);
               TextField var20 = new TextField(var17.has("amount") ? String.valueOf(var17.getLong("amount", 1L)) : "");
               var20.setMaxLength(8);
               var20.changed(() -> {
                  try {
                     long var21 = Long.parseLong(var20.getText().trim());
                     JsonValue var22 = var17.get("amount");
                     if (var22 != null) {
                        var22.set(var21, null);
                     } else {
                        var17.addChild("amount", new JsonValue(var21));
                     }
                  } catch (Exception varEx) {
                  }
               });
               var18.add(var20).width(80.0F).height(32.0F).padRight(4.0F);
               B.button(var18, "删除", "Del", () -> {
                  removeChild(var15, var17);
                  var7.run();
               }, 70.0F, 32.0F).padRight(4.0F);
               varPanel.add(var18).left().padLeft(16.0F).padBottom(2.0F);
               varPanel.row();
            }
         }

         B.button(varPanel, "+ 添加材料", "Add Item", () -> {
            JsonValue var23 = var9.get("requirements");
            if (var23 == null || !var23.isArray()) {
               var23 = new JsonValue(ValueType.array);
               var9.addChild("requirements", var23);
            }

            JsonValue var24 = new JsonValue(ValueType.object);
            var24.addChild("item", new JsonValue(""));
            var24.addChild("amount", new JsonValue(1L));
            var23.addChild(var24);
            var7.run();
         }, 130.0F, 36.0F).padLeft(16.0F).padBottom(4.0F);
         varPanel.row();
         // 加法：这条方案自己的液体/气体消耗（固体已由上面的 requirements 负责，由引擎原生扣料）
         renderRecipeCost(varPanel, var1, "planCosts", planIdx, false, var7);
      }

      B.button(var0, "+ 添加生产方案", "Add Plan", () -> {
         JsonValue var25 = new JsonValue(ValueType.object);
         var25.addChild("unit", new JsonValue("dagger"));
         var25.addChild("time", new JsonValue(400.0D));
         JsonValue var26 = new JsonValue(ValueType.array);
         JsonValue var27 = new JsonValue(ValueType.object);
         var27.addChild("item", new JsonValue("copper"));
         var27.addChild("amount", new JsonValue(1L));
         var26.addChild(var27);
         var25.addChild("requirements", var26);
         var2f.addChild(var25);
         costEntry(var1, "planCosts", arrSize(var2f) - 1);   // 同步补一条空消耗，保持同序
         openSections.add("plan:" + (arrSize(var2f) - 1));  // 新加的这条直接展开，省得再点一次
         var7.run();
      }, 150.0F, 44.0F).padTop(4.0F);
      var0.row();
   }

   private static void save(
      JsonValue var0,
      List<ParamEditorUI.FieldEdit> var1,
      List<ParamEditorUI.ReqRow> var2,
      List<TextField> var3,
      List<TextField> var5,
      Path var6,
      boolean var7,
      ParamEditorUI.ConsRow var8,
      List<ParamEditorUI.ConsItemRow> var9,
      List<ParamEditorUI.ConsItemRow> var10,
      List<ParamEditorUI.ConsItemRow> var11,
      TextField var12
   ) {
      updateConsumes(var0, var8, var9, var10, var11);
      if (var12 != null) {
         String var13 = var12.getText().trim();
         if (!var13.isEmpty()) {
            try {
               float var14 = Float.parseFloat(var13);
               if (var14 > 0.0F) {
                  var0.remove("shootDuration");
                  var0.addChild("shootDuration", new JsonValue((double)var14));
                  String var15 = var0.getString("type", "");
                  if (var15.endsWith("ItemTurret") || var15.endsWith("PowerTurret") || var15.endsWith("LiquidTurret") || var15.endsWith("LaserTurret")) {
                     var0.remove("type");
                     var0.addChild("type", new JsonValue("LaserTurret"));
                  }
               }
            } catch (Exception var36) {
            }
         } else {
            var0.remove("shootDuration");
         }
      }

      for (ParamEditorUI.FieldEdit var39 : var1) {
         applyOneEdit(var0, var39);
      }
      // 11/27 天气：attrs 是嵌套对象（FieldEdit 只写根键），这里把环境属性 + brightness 折算的 light 重建一次
      applyWeatherExtras(var0);

      JsonValue var38 = var0.get("requirements");
      if (var38 != null) {
         JsonValue var40 = new JsonValue(ValueType.array);

         for (ParamEditorUI.ReqRow var46 : var2) {
            String var17 = var46.item.getText().trim();
            if (!var17.isEmpty()) {
               long var18 = 1L;

               try {
                  var18 = Long.parseLong(var46.amount.getText().trim());
               } catch (Exception var31) {
               }

               if (var7) {
                  JsonValue var20 = new JsonValue(ValueType.object);
                  var20.addChild("item", new JsonValue(var17));
                  var20.addChild("amount", new JsonValue(var18));
                  var40.addChild(var20);
               } else {
                  JsonValue var63 = new JsonValue(ValueType.array);
                  var63.addChild(new JsonValue(var17));
                  var63.addChild(new JsonValue(var18));
                  var40.addChild(var63);
               }
            }
         }

         // 修复：原写法 var38.remove("requirements") 中的 var38 本身就是 requirements 节点，
         // remove(String) 只找「当前节点的子节点」，这行什么也删不掉；随后 addChild 把新数组
         // 追加到末尾，json 里出现两个 requirements 键，而 get(name) 只返回第一个 → 编辑后重读永远是旧值。
         // 用 removeAll 从根节点清干净（同时治愈历史上已积累的重复键）。
         removeAll(var0, "requirements");
         var0.addChild("requirements", var40);
      }

      JsonValue var41 = var0.get("research");
      if (var41 != null) {
         ArrayList<String> var44 = new ArrayList<>();

         for (TextField var51 : var3) {
            String var56 = var51.getText().trim();
            if (!var56.isEmpty()) {
               var44.add(var56);
            }
         }

         // 修复：同上，必须从根节点清掉所有旧的 research 键，否则每次保存都会追加重复键。
         removeAll(var0, "research");
         if (var44.size() <= 1) {
            var0.addChild("research", new JsonValue(var44.isEmpty() ? "" : (String)var44.get(0)));
         } else {
            JsonValue var48 = new JsonValue(ValueType.array);

            for (String var57 : var44) {
               var48.addChild(new JsonValue(var57));
            }

            var0.addChild("research", var48);
         }
      }

      // 11/15：engines[] 的写回已移到贴图页引擎喷口区（save 前由 ContentPreviewUI.applyEngineEdit 统一写入），
      // 这里不再用参数页的旧行数据覆盖它，避免「参数页保存把贴图页结果清空」。

      JsonValue var50 = var0.get("treadRects");
      if (var50 != null && var5 != null && !var5.isEmpty()) {
         JsonValue var54 = new JsonValue(ValueType.array);

         for (byte var59 = 0; var59 + 3 < var5.size(); var59 += 4) {
            String var61 = ((TextField)var5.get(var59)).getText().trim();
            String var65 = ((TextField)var5.get(var59 + 1)).getText().trim();
            String var68 = ((TextField)var5.get(var59 + 2)).getText().trim();
            String var70 = ((TextField)var5.get(var59 + 3)).getText().trim();
            if (!var61.isEmpty() || !var65.isEmpty() || !var68.isEmpty() || !var70.isEmpty()) {
               float var23 = num(var61, 0.0F);
               float var24 = num(var65, 0.0F);
               float var25 = num(var68, 8.0F);
               float var26 = num(var70, 8.0F);
               JsonValue var27 = new JsonValue(ValueType.object);
               var27.addChild("x", new JsonValue((double)var23));
               var27.addChild("y", new JsonValue((double)var24));
               var27.addChild("width", new JsonValue((double)var25));
               var27.addChild("height", new JsonValue((double)var26));
               var54.addChild(var27);
            }
         }

         var0.remove("treadRects");
         var0.addChild("treadRects", var54);
      }

      try {
         try {
            JsonValue var55 = var0.get("_shootTypeFile");
            if (var55 != null && var55.isString() && !var55.asString().isEmpty()) {
               Path var60 = null;
               Path var62 = var6.getParent();

               for (int var66 = 0; var66 < 6 && var62 != null; var66++) {
                  if (Files.isRegularFile(var62.resolve("mod.hjson"))) {
                     var60 = var62;
                     break;
                  }

                  var62 = var62.getParent();
               }

               if (var60 != null) {
                  Path var67 = var60.resolve("moddata").resolve("bullets").resolve(var55.asString() + ".json");
                  if (Files.isRegularFile(var67)) {
                     JsonValue var69 = new JsonReader().parse(new String(Files.readAllBytes(var67), StandardCharsets.UTF_8));
                     if (var69 != null && var69.isObject()) {
                        var0.remove("shootType");
                        var0.addChild("shootType", var69);
                     }
                  } else {
                     Vars.ui.showInfo("子弹文件不存在，shootType 未刷新: " + var55.asString());
                  }
               }
            }
         } catch (Throwable var34) {
         }

         // 11/9 加成方块：保存时补齐 -top 顶图。
         // 三效合一块同时拥有三段字段，绝不能走 syncBuffType 的「非当前类型字段搬走」逻辑，
         // 否则护盾/治愈/加速的参数会被互相清掉，只剩一种效果。
         try {
            String bt = var0.getString("type", "");
            if (isTripleBuff(bt) || bt.equals("ForceProjector") || bt.equals("MendProjector") || bt.equals("OverdriveProjector")) {
               if (!isTripleBuff(bt)) {
                  syncBuffType(var0, bt, var6);
               }
               Path proot = projectRootOf(var6);
               if (proot != null) {
                  String bname = var6.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                  String bsub = var6.getParent() != null ? var6.getParent().getFileName().toString() : "";
                  PaintUI.ensureBuffTop(proot, bsub, bname, isTripleBuff(bt) ? "ForceProjector" : bt);
               }
            }
         } catch (Throwable ignored) {
         }

         // 11/25 经济系列：参数页改完液体配方（消耗 liquids / 产出 outputLiquids）后，
         // 保存时按最新配方重建工厂的「液态显示」层（DrawLiquidTile，照原版冷却液工厂的 drawer 做法）。
         // 只处理 crafter 系方块，其他类型 json 原样返回。
         // 11/26 按「显示液体」开关处理（开关存 moddata/display，由方块 json 路径反查）。
         try {
            LiquidDisplayFix.ensure(var0, LiquidDisplayFix.isEnabledForJson(var6));
         } catch (Throwable ignored) {
         }

         Files.write(var6, var0.toJson(OutputType.json).getBytes(StandardCharsets.UTF_8));
         // 11/17 显示名称：落 bundles/bundle.properties（与 json 分开，不影响内名/文件名/引用）
         writeDispName(var6);
      } catch (Exception var35) {
         Vars.ui.showInfo("失败: " + var35);
      }
   }

   private static void confirmExit(
      BaseDialog var0,
      JsonValue var1,
      List<ParamEditorUI.FieldEdit> var2,
      List<ParamEditorUI.ReqRow> var3,
      List<TextField> var4,
      List<TextField> var6,
      Path var7,
      boolean var8,
      ParamEditorUI.ConsRow var9,
      List<ParamEditorUI.ConsItemRow> var10,
      List<ParamEditorUI.ConsItemRow> var11,
      List<ParamEditorUI.ConsItemRow> var12,
      TextField var13
   ) {
      BaseDialog var14 = new BaseDialog("是否保存修改？");
      var14.cont.add("返回前是否保存本次修改？").pad(8.0F);
      var14.cont.row();
      B.button(var14.cont, "保存并返回", "Save & Back", () -> {
         save(var1, var2, var3, var4, var6, var7, var8, var9, var10, var11, var12, var13);
         var14.hide();
         var0.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      B.button(var14.cont, "不保存返回", "Discard", () -> {
         var14.hide();
         var0.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      var14.cont.row();
      B.button(var14.cont, "取消", "Cancel", () -> var14.hide(), 100.0F, 48.0F).pad(8.0F);
      var14.show();
   }

   private static void fullEdit(Path var0, String var1) {
      BaseDialog var2 = new BaseDialog("完整编辑 - " + var0.getFileName());
      TextArea var3 = new TextArea(var1);
      var2.cont.add(var3).width(UIUtil.fitW(520.0F)).height(UIUtil.fitH(420.0F));
      var2.cont.row();
      B.button(var2.cont, "保存", "Save", () -> {
         try {
            Files.write(var0, var3.getText().getBytes(StandardCharsets.UTF_8));
            var2.hide();
         } catch (Exception var4) {
            Vars.ui.showInfo("失败: " + var4);
         }
      }, 100.0F, 48.0F).padTop(10.0F);
      var2.addCloseButton();
      var2.show();
   }

   /**
    * 彻底移除根节点下所有同名子节点。
    * 依据（javap + 探针核实）：JsonValue.remove(String) 内部用 get(name) 只定位「第一个」匹配项，
    * 因此当 json 里已存在多个同名键时，调用一次只会删掉一个，旧值仍排在前面被 get() 读到。
    * 保存前必须清干净，否则历史脏数据会让编辑持续失效。
    */
   private static void removeAll(JsonValue var0, String var1) {
      while (var0.get(var1) != null) {
         var0.remove(var1);
      }
   }

   private static float num(String var0, float var1) {
      try {
         return var0 != null && !var0.trim().isEmpty() ? Float.parseFloat(var0.trim()) : var1;
      } catch (Exception var3) {
         return var1;
      }
   }

   private static final class ConsItemRow {
      TextField item;
      TextField amount;
      /** 11/14：item / liquid / gas —— 只用于界面（占位、图标、「选」候选集合）；写哪个键由所属列表决定。 */
      String kind;
   }

   /** 11/14 产出液体/气体的一行（outputLiquids 的一条）。 */
   private static final class OutLiquidRow {
      TextField name;
      TextField amount;
   }

   private static final class ConsRow {
      TextField power;
      /** 11/13 电池：consumes.powerBuffered（储电容量）。与 power 互斥（引擎按 buffered 建 ConsumePower）。 */
      TextField powerBuffered;
      /** 11/14：消耗液体/气体改成多行（与产出液体同格式），保存时写成 consumes.liquids 数组。 */
      final List<ParamEditorUI.OutLiquidRow> liquids = new ArrayList();
      TextField coolAmt;
      TextField coolOpt;
      TextField coolBoost;
   }

   private static final class FieldEdit {
      String name;
      TextField tf;
      boolean isBool;
      boolean isLong;
      boolean isDouble;
      /** 输入框留空时用这个值兜底写入（null = 沿用旧行为：删除该字段）。护盾旋转角用 "0"。 */
      String emptyAs;
      /** 输入框里的数字单位是「秒」，写盘时 ×60 换成引擎的帧（天气 duration / statusDuration）。 */
      boolean seconds;
   }

   private static final class ReqRow {
      TextField item;
      TextField amount;
   }
}
