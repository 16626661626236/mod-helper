package newtest;

import arc.files.Fi;
import arc.func.Cons;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.scene.style.BaseDrawable;
import arc.scene.ui.Button;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonWriter.OutputType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import mindustry.Vars;
import mindustry.ctype.UnlockableContent;
import mindustry.mod.Mods.LoadedMod;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.type.Weather;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.world.Block;

public class ContentUI {
   private static BaseDialog dialog;
   private static ModFolder folder;
   private static ModState mod;
   private static Table listTable;
   private static Table listHost;
   private static final Map<Path, Texture> texCache = new HashMap<>();
   private static Path copyFrom;
   private static byte[] copyData;

   /** 打开下级界面（如贴图音频动画）时，暂时隐藏本内容库浏览器，避免两层对话框叠加。 */
   public static void hideDialog() {
      if (dialog != null) {
         dialog.hide();
      }
   }

   /** 从下级界面返回时，重新显示被隐藏的内容库浏览器（内容仍在内存，不会重建）。 */
   public static void showDialog() {
      if (dialog != null) {
         dialog.show();
      }
   }

   /**
    * 11/15 用户要求：模板按钮上"（）里的补充说明"不占版面，统一搬到「帮助」。
    * 这里把成对括号（半角/全角）连同里面的字一起去掉，只留类型名；没括号的原样返回。
    * 用循环而不是正则，避免不同括号混用时漏掉外层。
    */
   static String stripParen(String var0) {
      if (var0 == null) return "";
      String var1 = var0.replace('（', '(').replace('）', ')');
      StringBuilder var2 = new StringBuilder();
      int var3 = 0;
      for (int var4 = 0; var4 < var1.length(); var4++) {
         char var5 = var1.charAt(var4);
         if (var5 == '(') {
            var3++;
         } else if (var5 == ')') {
            // 括号已配平的就跳出；孤立的右括号也一起丢掉，免得按钮上残留一个 ")"
            if (var3 > 0) var3--;
         } else if (var3 == 0) {
            var2.append(var5);
         }
      }
      return var2.toString().replaceAll("\\s+", " ").trim();
   }

   /**
    * 11/15 弹药页「帮助」：原本散落在按钮上的补充说明（被重复的标题、英文字幕、各按钮到底干什么、
    * 以及兵工厂这套新概念的用法）统一放进这个对话框，页面上按钮只留一行中文。
    * 纯文案，不读工程状态，不会因为 mod 内容变化而出错。
    */
   static void showAmmoHelp() {
      BaseDialog var0 = new BaseDialog("帮助 · 弹药");
      var0.setBackground(mindustry.ui.Styles.black);
      Label var1 = new Label(AMMO_HELP_TEXT);
      var1.setWrap(true);
      var1.setAlignment(arc.util.Align.left);
      ScrollPane var2 = new ScrollPane(var1);
      var2.setScrollingDisabled(true, false);
      var0.cont.add(var2).width(UIUtil.fitW(660.0F)).height(UIUtil.fitH(460.0F)).pad(10.0F);
      var0.cont.row();
      B.button(var0.cont, "关闭", "Close", var0::hide, 120.0F, 44.0F).pad(8.0F);
      var0.show();
   }

   /** 弹药页帮助正文（见 showAmmoHelp）。包内可见 = 供 devtools 断言"说明确实搬进了帮助"。 */
   static final String AMMO_HELP_TEXT =
      "[white]这个页面在干什么[]\n"
      + "content/bullets 下的每个 json = 一种弹药（子弹/射线/火焰/鱼雷/兵工厂…）。左侧列表是文件，上面是新建模板。\n\n"
      + "[white]上方按钮[]\n"
      + "· 刷新 —— 重新扫盘：把磁盘上新增/改动的 json 与贴图重新读一遍，界面按现状重画。\n"
      + "· 打包到 mods —— 先做工程检查，再把本 mod 打成 jar 放进游戏 mods，[orange]要重启游戏才加载新 jar[]。\n"
      + "· 生成新内容 —— 选一个模板、[orange]输入名字[](重名会自动加(1)) 建出 json。模板按钮上的括号说明都搬到了这里，对照如下：\n"
      + "    闪电类 LightningBulletType —— 原版闪电弹：引擎程序绘制，无贴图。\n"
      + "    波浪折线（周期菱形光迹·厄兆）—— 菱形光迹可换色、相邻不重叠；换色改 trailColor，别填 pointEffect。\n"
      + "      菱形间距改「视觉尺寸 → 菱形间距」（pointEffectSpace，4~80）；它同时决定菱形大小（总长 0.84×间距），所以永远不会叠在一起。\n"
      + "    火焰射线（空子弹·可调粒子密度/颜色）—— 不是弹丸：speed=0、按 length 判定伤害，粒子密度与三色可调。\n"
      + "    鱼雷弹药（追踪/水下·潜螺）—— 追踪 + 只在液体里存在、撞陆地销毁，可带溅射。\n"
      + "    兵工厂（只产兵·无贴图；速率=武器行装填帧数）—— 见本文最后一段。\n\n"
      + "[white]每行的按钮[]\n"
      + "· 编辑弹药 —— 改这一发弹药的类型与参数（弹丸 / 射线 / 火焰 / 液体 / 闪电 / 兵工厂…）。\n"
      + "· 贴图音频动画 —— 贴图、多贴图合成层、动画、音效；[lightgray]只有弹丸类才有贴图行，程序绘制的（射线/激光/火焰/液体/闪电）没有。[]\n"
      + "· 复制 / 重命名 / 删除 —— 文件级操作。重命名会同步改贴图文件名与引用，不会把图丢掉。\n"
      + "· 保存 / 保存并返回 —— 写盘后[orange]自动把新数据覆盖进已经引用这颗弹药的炮塔/单位[]（炮塔 ammoTableBullets、\n"
      + "    弹药行、weaponBullets、单位 weapons 等游玩真正读取的键），并把「更新至<炮塔/单位显名>的<武器名>」\n"
      + "    记到工程详情页的[orange]「消息测试」[]——只临时显示，退出制作助手重进就清空。\n"
      + "· ← 返回 —— 回上一级内容页（会问是否顺便打包）。\n\n"
      + "[white]兵工厂（11/14 新增，原「产兵弹」；11/15 定性为「贴图为空的单位制造厂」）[]\n"
      + "它不算弹药，是[orange]一件照抄单位制造厂功能的武器[]：不是方块，挂在单位的 weapons[] 上，\n"
      + "按制造速率把指定单位造在炮口。[orange]不消耗任何资源[]（没有物品/电力消耗，因为它是武器不是方块）。\n"
      + "[orange]建造速率（11/15 补）：武器行勾兵工厂后填「生成间隔(秒)」[]—— 填 1 就是每 1 秒造 1 台、\n"
      + "    填 2 就是每 2 秒 1 台（1 秒 = 60 帧，工具自动换算成武器 reload 字段）；留空则默认 1 秒 1 台。\n"
      + "[orange]快捷键（11/15 新增）：武器行右侧「快捷键」填一个键或一串字符（如 q、stop）[]——\n"
      + "    它是一个开关：触发一次暂停、再触发一次恢复。\n"
      + "    桌面：游玩时按下这个键（单个键名）；手机版：在聊天里发一条[orange]内容完全等于这串字符[]的消息\n"
      + "    （整条消息只能有这串字符，[orange]且区分大小写[]；多一点字/符号、大小写不同都不触发）。\n"
      + "    触发后只暂停本队所有兵工厂的[orange]最后出货[]这一步（制造过程、制造特效照常走完）。\n"
      + "· [orange]它不是射击武器，不用开火、不用瞄目标（11/15）[]：单位一生成，这把武器就开始按速率产兵，\n"
      + "    不需要敌人、不需要目标、射界内什么都没有也照样造（不会打空，也不会等目标出现）。\n"
      + "    实现靠武器节点的 alwaysShooting: true（引擎每帧强制「要开火」，从而绕过射界/朝向判定）；\n"
      + "    你在武器编辑器点保存时工具会自动写进 weapons[]，打包/同步时还会再兜底补一遍，不用手填。\n"
      + "· [orange]一开始就在制造，但造出一个单位需要时间（11/15 最终定性）[]：开火 = 动工，每动工一次就开始制造\n"
      + "    一件，制造时间 = 弹药 json 的 buildTime（默认 20 帧 ≈ 0.33 秒），这段时间画的就是制造过程动画，\n"
      + "    造满 buildTime 那件单位才出现在炮口。[orange]不是当帧出货[]，也[orange]不是排队等资源/等目标[] ——\n"
      + "    真正的「工厂」语义：出生即动工、每 reload 帧开一件、每件要 buildTime 帧才下线。\n"
      + "· 兵工厂武器[orange]不使用「自转向」[]：保存时会自动删掉 rotate（它没有目标可转，留着只会让炮口乱指）。\n"
      + "    弹药类型改回普通弹丸时，工具会自动撤掉 alwaysShooting 与 controllable，避免残留成「永久自动开火」。\n"
      + "· [orange]不接受指令（11/15 防崩修复）[]：保存时给武器写 controllable: false —— 玩家操控单位时它不跟随\n"
      + "    鼠标瞄准、不接开火指令，只按自己的节奏产兵；同时[orange]自动删掉 continuous[]。\n"
      + "    这条是崩溃根因：continuous: true 的武器开火后，引擎在 Weapon.handleBullet 里往「空子弹」写 aimX，\n"
      + "    直接 NullPointer 崩游戏（日志：Cannot assign field \"aimX\" because \"bullet\" is null）。\n"
      + "    兵工厂子弹类本身也做了兜底：开火时一定返回一颗只用于画制造动画的载体子弹，不会再给引擎 null。\n"
      + "· [orange]制造过程动画（11/15 新增）[]：制造一件的这段时间里，炮口会画和单位制造厂一样的建造动画\n"
      + "    （Drawf.construct 建造圈 + 被造单位的图标），进度跟着制造时间走，动画走完单位同时出场。\n"
      + "· 参数只有一个：[orange]制造单位[]（spawnUnit，填单位短名，如 flying-copy）。\n"
      + "· [orange]制造单位怎么填（11/15 新增）[]：内容名或短名都行（引擎先试「mod名-值」再试原值）。\n"
      + "    名字[orange]必须真实存在[]：写错（例如 regin）会让游戏加载整个 mod 时抛 IllegalArgument:\n"
      + "    No unit found with name 'xxx' —— 表现是整包 mod 加载失败，而不是「造不出兵」。\n"
      + "    名字框右边有「[orange]选单位[]」按钮：清单覆盖[orange]全部单位[] —— 本工程 content/units（含尚未加载的新单位）、\n"
      + "    原版全部单位、以及所有已加载 mod 的单位，按来源分组并标出数量；点一下直接填好；\n"
      + "    框下面还有实时校验：✓ 单位存在 / ✗ 找不到该单位（mod 会加载失败）。\n"
      + "· [orange]制造速率[]不在弹药面板里，而在武器行的「制造速率(帧)」框（就是原来的 weapon.reload）：\n"
      + "    60 帧 = 每秒 1 个；120 = 每 2 秒 1 个；数字越大造得越慢。\n"
      + "· 没有弹体贴图：填了制造单位后，开火时引擎不会画出真的弹丸（原版 BulletType.create() 的 spawnUnit 分支\n"
      + "    干脆不出子弹）。现在的做法是给引擎一颗「载体子弹」——不碰撞、零伤害、无声、无尾迹，只负责画制造动画，\n"
      + "    所以本类型仍然不显示贴图/前后色/weave 等行；武器本身没有贴图，也就什么都不画。\n"
      + "· 原版同概念范例：天灾 anthicus / 遏止 quell / 悲怆 disrupt（弹体本身就是单位）；\n"
      + "    纯粹的「按速率造兵」则是引擎能力 UnitSpawnAbility（spawnTime=制造速率，draw 用被造单位的图标画建造圈）。\n\n"
      + "[white]11/15 新增：单位武器行直接勾「兵工厂」（推荐入口）[]\n"
      + "这是[orange]纯加法[]的新入口：单位页 → 武器行 → 勾「兵工厂 Armory」→ 填「制造单位」→ 保存。\n"
      + "勾上后这件武器写成 [orange]type: newtest.ArmoryWeapon + spawnUnit[]（没有 bullet、没有贴图、不耗资源），\n"
      + "单位一出生/一进场就按同一行的「制造速率(帧)」连续造兵；[orange]原弹药页的兵工厂、以及所有普通武器写法一个都没删[]，\n"
      + "不勾选时保存出来的 json 与以前完全一致。";

   public static void show(ModFolder var0, ModState var1) {
      folder = var0;
      mod = var1;
      dialog = new BaseDialog(folder.name());
      // 11/14：内容库列表页也改纯黑不透明底。默认半透明底会让背后的工程页文字透上来，
      // 与新页面文字叠在一起（用户报的「文字重合」）。用引擎自带 Drawable，不新建纹理、无失败分支。
      dialog.setBackground(mindustry.ui.Styles.black);
      Table var2 = dialog.cont;
      var2.defaults().pad(4.0F);
      ArrayList<UIUtil.Btn> var3 = new ArrayList<>();
      if (folder.importLabel() != null) {
         ModFolder var4 = folder;
         var3.add(UIUtil.btn(folder.importLabel(), 200.0F, 44.0F, () -> ImportUI.importFor(var4, mod)));
      }

      if (folder instanceof SoundFolder) {
         var3.add(UIUtil.btn("地图绑定音乐", 150.0F, 44.0F, () -> MusicBindUI.show(mod, false)));
         var3.add(UIUtil.btn("行星绑定音乐", 150.0F, 44.0F, () -> MusicBindUI.show(mod, true)));
      }

      if (folder instanceof SoundEffectsFolder) {
         var3.add(UIUtil.btn("音效绑定", 150.0F, 44.0F, () -> SoundBindUI.show(mod)));
      }

      // 11/15 用户要求：弹药页按钮上一堆"用处低的补充阐述"（标签被重复当副标题、英文字幕）白占版面，
      //   改为单行按钮，说明全部收进下面这个「帮助」对话框（只对弹药页生效，其它内容页保持原样）。
      boolean varCompact = folder instanceof BulletFolder;
      if (varCompact) {
         var3.add(UIUtil.btn("帮助", 110.0F, 48.0F, ContentUI::showAmmoHelp));
      }
      var3.add(UIUtil.btn("刷新", 120.0F, 48.0F, ContentUI::refresh));
      var3.add(UIUtil.btn("打包到 mods", 190.0F, 48.0F, () -> ProjectCheckUI.packWithCheck(mod)));
      UIUtil.buttonRows(var2, 8.0F, varCompact, var3.toArray(new UIUtil.Btn[0]));
      var2.row();
      ContentTemplate[] var10 = folder.templates();
      if (var10.length > 0) {
         // 11/15 弹药页：这句的括号说明（输入名字/重名加(1)）也搬进「帮助」，标题只留四个字
         var2.add(varCompact ? "生成新内容:" : "生成新内容(输入名字，重名自动加(1)):").left().padTop(4.0F).padBottom(4.0F);
         var2.row();
         if (var10.length > 5) {
            Table var5 = new Table();
            ScrollPane var6 = new ScrollPane(var5);
            var6.setScrollingDisabled(false, false);
            boolean var4x = folder instanceof BlockFolder;
            // 11/13：方块页由 3 列变 4 列（经济拆成 经济1/经济2）⇒ 列宽 218×4 = 872，滚动区放宽到 880
            // 小窗口用 fitW 夹到可用宽（横向滚动已开启，不会把对话框顶出屏幕）
            var2.add(var6).width(var4x ? UIUtil.fitW(880.0F) : UIUtil.fitW(360.0F)).height(UIUtil.fitH(220.0F)).padTop(2.0F).padBottom(2.0F);
            var2.row();
            TextField var7 = new TextField("");
            var7.setMessageText("搜索模板...");
            var2.add(var7).width(320.0F);
            var2.row();
            Runnable var8 = () -> {
               var5.clear();
               String var3x = var7.getText().trim().toLowerCase();
               if (var4x) {
                  // 方块类：四大部分（战斗 / 经济1 / 经济2 / 环境）四列展示，同界面内，列顶部对齐
                  // 11/13 用户要求：经济内容太多，平均拆成 经济1/经济2，故 3 列变 4 列
                  var5.add(buildTemplateColumn("战斗 Combat", ((BlockFolder)folder).combatTemplates(), var3x)).pad(4.0F).top();
                  var5.add(buildTemplateColumn("经济1 Economy 1", ((BlockFolder)folder).economyTemplates1(), var3x)).pad(4.0F).top();
                  var5.add(buildTemplateColumn("经济2 Economy 2", ((BlockFolder)folder).economyTemplates2(), var3x)).pad(4.0F).top();
                  var5.add(buildTemplateColumn("环境 Environment", ((BlockFolder)folder).environmentTemplates(), var3x)).pad(4.0F).top();
               } else {
                  for (ContentTemplate var7x : var10) {
                     String var8x = var7x.name() + (folder instanceof ScriptFolder ? "（示例）" : "");
                     // 11/15 弹药页：模板按钮只留名字，括号内的补充说明在「帮助」里有（用户要求）
                     if (varCompact) var8x = stripParen(var8x);
                     if (var3x.isEmpty() || var7x.name().toLowerCase().contains(var3x)) {
                        var5.button(var8x, () -> generateContent(var7x)).size(320.0F, 42.0F).padBottom(2.0F);
                        var5.row();
                     }
                  }

                  if (var5.getChildren().size == 0) {
                     var5.add("（无匹配模板）").left().pad(4.0F);
                  }
               }
            };
            var7.changed(() -> var8.run());
            var8.run();
         } else {
            for (ContentTemplate var14 : var10) {
               String var9 = var14.name() + (folder instanceof ScriptFolder ? "（示例）" : "");
               if (varCompact) var9 = stripParen(var9);
               var2.button(var9, () -> generateContent(var14)).size(280.0F, 44.0F).padBottom(2.0F);
               var2.row();
            }
         }
      }

      listHost = new Table();
      var2.add(listHost).width(700.0F).padTop(6.0F).padBottom(6.0F);
      var2.row();
      var2.row();
      B.button(var2, "← 返回", "Back", () -> {
         BaseDialog var0x = new BaseDialog("打包到 mods？");
         var0x.cont.add("是否将 Mod \"" + mod.name + "\" 打包到 mods？").pad(8.0F);
         var0x.cont.row();
         B.button(var0x.cont, "打包并返回", "Package & Back", () -> {
            var0x.hide();
            dialog.hide();
            ProjectCheckUI.packWithCheck(mod);
         }, 160.0F, 46.0F).pad(8.0F);
         var0x.cont.row();
         B.button(var0x.cont, "直接返回", "Back Only", () -> {
            var0x.hide();
            dialog.hide();
         }, 120.0F, 46.0F).pad(8.0F);
         var0x.show();
      }, 150.0F, 48.0F).padTop(10.0F);
      dialog.show();
      refresh();
   }

   // 方块模板三列布局：构建单列（列头 + 匹配模板按钮；按钮两行显示：中文名 / 英文名）
   private static Table buildTemplateColumn(String var0, ContentTemplate[] var1, String var2) {
      Table var3 = new Table();
      Label var4 = new Label(var0);
      var4.setFontScale(1.3F);
      var4.setColor(Color.yellow);
      var3.add(var4).left().padBottom(4.0F);
      var3.row();
      boolean var5 = false;

      for (ContentTemplate var6 : var1) {
         String var7 = var6.name();
         if (var2.isEmpty() || var7.toLowerCase().contains(var2)) {
            String[] var8 = var7.split(" ", 2);
            var3.button(c -> {
               Label var10 = c.add(var8[0]).center().get();
               var10.setFontScale(1.0F);
               c.row();
               if (var8.length > 1) {
                  Label var11 = c.add(var8[1]).center().width(200.0F).get();
                  var11.setFontScale(0.8F);
                  var11.setColor(Color.lightGray);
                  var11.setWrap(true);
               }
            }, () -> generateContent(var6)).size(210.0F, 50.0F).padBottom(2.0F);
            var3.row();
            var5 = true;
         }
      }

      if (!var5) {
         var3.add("（无匹配）").left().pad(4.0F);
      }
      return var3;
   }

   private static String ensureMainTexField(String var0, String var1, String var2) {
      return var0;
   }

   private static void genPlaceholderTex(ModState var0, String var1) {
      try {
         Path var2 = ModManager.projectRoot(var0).resolve("sprites");
         Files.createDirectories(var2);
         Path var3 = var2.resolve(var1 + ".png");
         if (Files.exists(var3) && var3.toFile().length() > 200L) {
            return;
         }

         byte var4 = 32;
         Pixmap var5 = new Pixmap(var4, var4);
         float var6 = (float)(Math.abs(var1.hashCode()) % 360) / 360.0F;
         int var7 = new Color().fromHsv(var6, 0.65F, 0.75F).rgba8888();
         var5.drawRect(0, 0, var4, var4, var7);
         int var8 = Color.white.rgba8888();
         var5.drawRect(0, 0, var4, 2, var8);
         var5.drawRect(0, var4 - 2, var4, 2, var8);
         var5.drawRect(0, 0, 2, var4, var8);
         var5.drawRect(var4 - 2, 0, 2, var4, var8);
         PixmapIO.writePng(new Fi(var3.toFile()), var5);
         var5.dispose();
      } catch (Exception var9) {
      }
   }

   // 生成示例贴图：弹丸类弹药 = 原版初始弹药贴图（尖刀射出的子弹）；程序绘制类不生成主体图；
   // 其它内容优先从原版 atlas 提取代表性贴图，失败才回退白框
   private static void genSampleTex(ContentTemplate var0, ModState var1, String var2) {
      // 11/4：弹药目录下 BulletTypeTemplate 才走本分流。弹丸类(有真实 sprite)需要一张可用的主体贴图，
      //       原来是 genPlaceholderTex 造的 32×32 白框空图（用户反馈"仍旧生成的这一张主体图"），
      //       现改为原版初始弹药贴图；激光/液体/闪电等由游戏程序绘制，导入贴图无意义，干脆不生成。
      if (var0 instanceof BulletTypeTemplate) {
         if (ContentPreviewUI.isBallBulletType(((BulletTypeTemplate)var0).type())) {
            ContentPreviewUI.writeInitialBulletSprite(var1, var2);
         }
         return;
      }
      // 11/9 加成方块：底座贴图按「当前 type」取原版（护盾/治愈/加速各自的底座），
      // 否则治愈/加速方块永远顶着护盾的底座图，看起来"只有护盾"。
      if (var0.autoGenerateBuffTop()) {
         String sub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
         String bt = "ForceProjector";
         try {
            Path jp = folder.dir(ModManager.projectRoot(var1)).resolve(var2 + ".json");
            bt = new JsonReader().parse(Files.readString(jp, StandardCharsets.UTF_8)).getString("type", "ForceProjector");
         } catch (Throwable ignored) {
         }
         String baseRegion = buffBaseRegion(bt);
         if (baseRegion == null || !PaintUI.importVanillaToProject(baseRegion, var1, 0, 0, sub, var2)) {
            genPlaceholderTex(var1, var2);
         }
         PaintUI.ensureBuffTop(ModManager.projectRoot(var1), sub, var2, bt);
         return;
      }
      String region = var0.vanillaRegion();
      // 11/13 水导管：原版没有单独主体图，主体 = 多张原版 region 按「自底向顶」合成
      // （等同于原版 Conduit.icons() 的 conduit-bottom + topRegions[0]）。
      // 必须在单张导入之前处理，否则只会写出那块 conduit-bottom 灰底板。
      if (var0.vanillaMainParts() != null && var0.vanillaMainParts().length > 0) {
         if (ContentPreviewUI.writeCompositeMainTex(var1, var0.spriteSubDir(), var2, var0.vanillaMainParts())) {
            return;
         }
      }
      // 11/8 矿物：引擎按 variants 取 <name>1/2/3，只有一张 <name>.png 等于两种图都缺；
      // 这里一次生成整套透明矿脉变体（含图标兜底 <name>.png），不再走「复制一张墙图」的老路。
      if (var0.autoGenerateOreParts()) {
         int n = ContentPreviewUI.generateOreParts(ModManager.projectRoot(var1), var0.spriteSubDir(), var2, region, 3);
         if (n > 0) {
            return;
         }
      }
      if (region != null && !region.isEmpty()) {
         String subDir = var0.spriteSubDir();
         if (PaintUI.importVanillaToProject(region, var1, 0, 0, subDir, var2)) {
            generateUnitSubParts(var0, var1, var2);
            return;
         }
      }
      genPlaceholderTex(var1, var2);
      generateUnitSubParts(var0, var1, var2);
   }

   /**
    * 11/14 单位分贴图：把模板声明的原版 region 逐个复制成 &lt;名字&gt;&lt;后缀&gt;.png。
    * 引擎按文件名找槽位（UnitType.load：-leg / -leg-base / -foot / -joint / -joint-base），
    * 只生成主体图时腿/脚/关节全是空 region ⇒ 进图只有身体没有腿。
    * 只写模板声明的后缀，不覆盖同名文件之外的任何东西；单个失败不影响其它槽位。
    */
   private static void generateUnitSubParts(ContentTemplate var0, ModState var1, String var2) {
      String[] var3 = var0.vanillaSubParts();
      if (var3 == null || var3.length < 2) {
         return;
      }

      String var4 = var0.spriteSubDir();

      for (int var5 = 0; var5 + 1 < var3.length; var5 += 2) {
         try {
            PaintUI.importVanillaToProject(var3[var5 + 1], var1, 0, 0, var4, var2 + var3[var5]);
         } catch (Throwable ignored) {
         }
      }
   }

   /** 加成方块按 type 取原版底座贴图名（护盾/治愈/加速三个原版投影器）。 */
   static String buffBaseRegion(String var0) {
      if ("MendProjector".equals(var0)) {
         return "mend-projector";
      } else if ("OverdriveProjector".equals(var0)) {
         return "overdrive-projector";
      }
      return "force-projector";
   }

   private static void generateContent(ContentTemplate var0) {
      String var1 = var0.fileName().replaceFirst("\\.[^.]+$", "");
      promptInput("生成" + var0.name() + "（输入名字）", var1, var1x -> {
         if (var1x.isEmpty()) {
            Vars.ui.showInfo("名字不能为空");
         } else if (!mod.prefixName && nameTaken(mod, var1x)) {
            confirmPrefixDialog(var1x, () -> doGenerate(var0, var1x));
         } else {
            doGenerate(var0, var1x);
         }
      });
   }

   /**
    * 从模板示例 json 里读方块占地 size（默认 1）。
    * 底座贴图必须 = size×32 px（引擎按原始像素绘制，1px=0.25 世界单位），所以这里决定底座尺寸。
    */
   private static int turretSizeOf(ContentTemplate var0) {
      try {
         arc.util.serialization.JsonValue v = new arc.util.serialization.JsonReader().parse(var0.sampleJson());
         return Math.max(1, v.getInt("size", 1));
      } catch (Exception e) {
         return 1;
      }
   }

   private static void doGenerate(ContentTemplate var0, String var1) {
      try {
         // 输出目录：模板可覆盖（液体/气体虽挂在"物品"下，但实际落到 content/liquids）
         String var2sub = var0.outSubDir();
         Path var2 = var2sub != null ? ModManager.projectRoot(mod).resolve(var2sub) : folder.dir(ModManager.projectRoot(mod));
         Files.createDirectories(var2);
         String var3 = var0.fileName().substring(var0.fileName().lastIndexOf(46));
         String var4 = mod.prefixed(var1) + var3;
         Path var5 = uniqueFile(var2, var4, null);
         if (!var5.getFileName().toString().equals(var4)) {
            Vars.ui.showInfo("已存在 " + var4 + "，自动改为 " + var5.getFileName());
         }

         String var6 = var5.getFileName().toString().replaceFirst("\\.[^.]+$", "");
         if (var0 instanceof ScriptTemplate var7) {
            String var8 = BlockEditorUI.generateWithBlocks(
               var6, var7.eventId(), var7.eventParams(), var7.conditionsIds(), var7.conditionsParams(), var7.actionsIds(), var7.actionsParams()
            );
            Files.write(var5, var8.getBytes(StandardCharsets.UTF_8));
            ScriptFolder.afterScriptSaved(var5);
         } else {
            String var10 = ContentJson.setRootName(var0.sampleJson(), var6);
            if (ContentJson.getRootName(var10) == null) {
               var10 = ContentJson.setRootField(var10, "name", var6);
            }

            var10 = ensureMainTexField(var10, var6, folder.subDir());
            // 11/25 经济系列：模板自带液体配方时（如工厂 water→cryofluid），新建即带「液态显示」层
            // （DrawLiquidTile 按配方逐种液体铺，照原版冷却液工厂的 drawer 做法）。
            // 无液体配方时原样返回：不写任何键、不动示例 json 里的注释。
            var10 = LiquidDisplayFix.ensureJson(var10);
            // 11/7 用户要求「让底座贴图并入新建的分贴图。包括炮管及镜像，也是分贴图的一个」：
            // 新建炮塔时就把 底座 / 炮管 / 镜像 三条内建分贴图记录写进 texLayers，
            // 打开编辑器后它们直接出现在「多贴图（合成层）」列表里，默认层级 -1 / +1 / +1 且可改。
            // 贴图文件紧接着由 generateTurretParts 生成，故这里两个 exists 都传 true。
            if (var0.autoGenerateTurretParts()) {
               JsonValue genRoot = new JsonReader().parse(var10);
               ContentPreviewUI.ensureBuiltinTurretLayers(genRoot, var6, true, true);
               // 11/29 炮塔图标：默认图标 = 原版 duo 整块图标（generateTurretParts 会写 <name>-full.png），
               // fullOverride 指到它，游戏内 loadIcon 才不会被引擎合成的「大底座+小炮身」顶掉。
               ContentPreviewUI.ensureTurretIconOverride(genRoot, mod.name, var6);
               var10 = genRoot.toJson(OutputType.json);
            }
            // 11/13 水导管：10 张引擎瓦片（<name>-bottom-0..4 / <name>-top-0..4）并入「多贴图（合成层）」。
            // 与炮塔底座/炮管同一条路线（内建层 = 引擎原生槽位文件，行内按钮与自建分贴图完全同源；
            // 删除意图由 removedBuiltins 记住，重开不会被补回）。
            if (var0.autoGenerateConduitTiles()) {
               JsonValue cdtRoot = new JsonReader().parse(var10);
               ContentPreviewUI.ensureBuiltinConduitLayers(cdtRoot, var6);
               var10 = cdtRoot.toJson(OutputType.json);
            }
            Files.write(var5, var10.getBytes(StandardCharsets.UTF_8));
            // 11/13 环境类（自然地面 Floor / 自然地板 Prop / 自然石墙 StaticWall / 装饰巨石 StaticProp / 蒸汽口 SteamVent）：
            // 新建即按原版贴图族生成 <名字>1..N 变体 + <名字> 图标（引擎 Block.load 只认 <名字>1..N；
            // <名字>.png 负责 loadIcon→uiIcon，缺了会被地图编辑器的 isFound(uiIcon) 整块过滤）。
            // 必须放在 genSampleTex 之前：genSampleTex 会无条件覆盖写一张 <名字>.png，而环境类真正参与绘制的是变体图。
            boolean envVariants = var0.autoGenerateVariantTex();
            if (envVariants) {
               try {
                  JsonValue evRoot = new JsonReader().parse(var10);
                  String evSub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
                  ContentPreviewUI.ensureEnvVariantTex(ModManager.projectRoot(mod), evSub, var6, evRoot);
               } catch (Throwable ignored) {
               }
            }
            // 只有需要贴图的内容才生成示例贴图；液体/气体只用颜色，不生成贴图
            if (var0.needsTexture() && !envVariants) {
               genSampleTex(var0, mod, var6);
            }
            // 11/18 单位模板：weapons[] 里的每门武器补一张全透明画布 png（只补缺、不覆盖、只写工程副本）。
            // 有 region 才"显现"：游戏内不再画 atlas error 白框，武器面板的「武器贴图」有文件可预览/可写回，
            // 用户可在这张空画布上自己画或导入。主体图上原版画的枪不动（不擦除、不裁切）。
            if (var0.needsTexture()) {
               try {
                  JsonValue wpRoot = new JsonReader().parse(var10);
                  ContentPreviewUI.ensureWeaponPlaceholderSprites(ModManager.projectRoot(mod), var0.spriteSubDir(), var6, wpRoot);
               } catch (Throwable ignored) {
               }
            }
            // 11/13 水面方块：按 color 生成 <name>1..N 水面瓦片 + <name> 图标。
            // 引擎 Floor 只画 atlas region、不认 json 的 color（日志实证 Unknown field 'color' for class 'Floor'）：
            // 缺贴图 = 进图 error 花板，且 uiIcon 落 error 会被地图编辑器整块过滤掉（方块列表里根本不出现）。
            if (var0.autoGenerateWaterTex()) {
               try {
                  JsonValue wfRoot = new JsonReader().parse(var10);
                  String wfSub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
                  ContentPreviewUI.ensureWaterFloorTex(ModManager.projectRoot(mod), wfSub, var6, wfRoot);
               } catch (Throwable ignored) {
               }
            }
            // 11/13 经济系列：电池的顶图 <name>-top.png（Battery.checkDrawDefault 的 DrawRegion("-top")，
            // 缺图时 DrawRegion 会把 atlas 的 error 贴图画到方块上）。
            if (var0.autoGenerateBatteryTop()) {
               try {
                  // 原版 battery-top 是 1×1（32px）的顶图；size≠1 时尺寸不匹配，宁可不生成也不画错图。
                  int sz = 1;
                  try {
                     sz = new arc.util.serialization.JsonReader().parse(var0.sampleJson()).getInt("size", 1);
                  } catch (Throwable ignored2) {
                  }
                  if (sz == 1) {
                     String sub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
                     PaintUI.ensureBatteryTop(ModManager.projectRoot(mod), sub, var6);
                  }
               } catch (Exception ignored) {
               }
            }
            // 11/12 经济系列：按 type 整套生成引擎固定贴图槽位（塑钢传送带 5 状态图 / 传送带桥 3 部件图）。
            // 只补缺、不覆盖；打开旧内容时 ContentPreviewUI 还会自愈一次。
            try {
               String sub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
               // 解析成 JsonValue 再取其 type：LiquidBridge 两族（bridge-conduit / phase-conduit）
               // 需要按内容 json 区分贴图来源，只按 type 会把相织布版拉成普通导管桥的图。
               JsonValue tpRoot = new JsonReader().parse(var10);
               String tp = tpRoot.getString("type", "");
               ContentPreviewUI.ensureSpriteGroup(mod, sub, var6, tp, tpRoot);
               // 11/12：保证新建的默认贴图连边框都完整（含主体图），纯白覆盖按原版精确还原。
               ContentPreviewUI.repairVanillaWhiteOverlay(mod, sub, var6, tp, tpRoot);
            } catch (Throwable ignored) {
            }
            // 连带生成底座 -base.png 与炮管 -top.png（镜像份不另生成文件，由 Y 轴翻转得出）。
            // 两者都是引擎 DrawTurret.load() 认的原生 region 名，文件名本身无需写进 json。
            if (var0.autoGenerateTurretParts()) {
               try {
                  int size = turretSizeOf(var0);
                  ContentPreviewUI.generateTurretParts(ModManager.projectRoot(mod), folder.subDir(), var6, size);
               } catch (Exception ignored) {
               }
            }
            // 11/8 钻头：整套贴图组一起生成（主体 + -rotator + -top + -rim）。
            // 引擎按文件名找这 4 个槽位，缺一个就画 atlas 的 48×48 "error" 贴图 ⇒ 用户看到的「贴图显示不完整」。
            if (var0.autoGenerateDrillParts()) {
               try {
                  String sub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
                  ContentPreviewUI.generateDrillParts(ModManager.projectRoot(mod), sub, var6,
                        var0.vanillaRegion(), var10.contains("\"drawRim\": true"));
               } catch (Exception ignored) {
               }
            }
            // 11/8 矿物：三变体一起生成（<name>1/2/3 = 原版透明矿脉图），并补图标 <name>.png。
            if (var0.autoGenerateOreParts()) {
               try {
                  String sub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
                  ContentPreviewUI.generateOreParts(ModManager.projectRoot(mod), sub, var6,
                        var0.vanillaRegion(), 3);
               } catch (Exception ignored) {
               }
            }
            // 11/9 加成方块：生成与「当前 type」对应的原版顶图 <name>-top.png
            // （加速方块靠它画旋转特效、护盾方块靠它画受击闪光；缺图 → 特效为空 / error 方块）
            if (var0.autoGenerateBuffTop()) {
               try {
                  String sub = var0.spriteSubDir() != null ? var0.spriteSubDir() : folder.subDir();
                  String bt = "ForceProjector";
                  try {
                     bt = new JsonReader().parse(var10).getString("type", "ForceProjector");
                  } catch (Throwable ignored) {
                  }
                  PaintUI.ensureBuffTop(ModManager.projectRoot(mod), sub, var6, bt);
               } catch (Exception ignored) {
               }
            }
         }

         refresh();
      } catch (Exception var9) {
         Vars.ui.showInfo("失败: " + var9);
      }
   }

   private static void renameFile(Path var0) {
      String var1 = var0.getFileName().toString();
      String var2 = var1.replaceFirst("\\.[^.]+$", "");
      String var3 = var1.substring(var2.length());
      promptInput("重命名 " + var1, var2, var3x -> {
         if (!var3x.isEmpty()) {
            if (!mod.prefixName && nameTaken(mod, var3x)) {
               confirmPrefixDialog(var3x, () -> doRename(var0, var2, var3, var3x));
            } else {
               doRename(var0, var2, var3, var3x);
            }
         }
      });
   }

   private static void doRename(Path var0, String var1, String var2, String var3) {
      try {
         Path var4 = var0.getParent();
         String var5 = mod.prefixed(var3) + var2;
         Path var6 = uniqueFile(var4, var5, var0);
         if (!var6.equals(var0)) {
            if (!var6.getFileName().toString().equals(var5)) {
               Vars.ui.showInfo("已存在 " + var5 + "，自动改为 " + var6.getFileName());
            }

            Files.move(var0, var6);
            String var7 = var6.getFileName().toString().replaceFirst("\\.[^.]+$", "");
            if (var2.toLowerCase().endsWith(".json")) {
               setNameInJson(var6, var7);
            }

            Path var8 = ModManager.projectRoot(mod);
            int var9 = renameSprites(var8, var1, var7);
            int var10 = replaceRefs(var8, var1, var7, var6);
            Vars.ui.showInfo("已重命名 " + var1 + " → " + var7 + "（贴图 " + var9 + " 个，引用 " + var10 + " 处）");
            refresh();
         }
      } catch (Exception var11) {
         Vars.ui.showInfo("失败: " + var11);
      }
   }

   private static boolean nameTaken(ModState var0, String var1) {
      LoadedMod var2 = loadedMod(var0);

      for (Block var4 : Vars.content.blocks()) {
         if (var4.name.equals(var1) && isForeign(var4, var2)) {
            return true;
         }
      }

      for (UnitType var10 : Vars.content.units()) {
         if (var10.name.equals(var1) && isForeign(var10, var2)) {
            return true;
         }
      }

      for (Item var11 : Vars.content.items()) {
         if (var11.name.equals(var1) && isForeign(var11, var2)) {
            return true;
         }
      }

      for (Liquid var12 : Vars.content.liquids()) {
         if (var12.name.equals(var1) && isForeign(var12, var2)) {
            return true;
         }
      }

      for (Weather var13 : Vars.content.weathers()) {
         if (var13.name.equals(var1) && isForeign(var13, var2)) {
            return true;
         }
      }

      for (StatusEffect var14 : Vars.content.statusEffects()) {
         if (var14.name.equals(var1) && isForeign(var14, var2)) {
            return true;
         }
      }

      return false;
   }

   private static LoadedMod loadedMod(ModState var0) {
      for (LoadedMod var2 : Vars.mods.list()) {
         try {
            if (var2.meta != null && var0.name.equals(var2.meta.name)) {
               return var2;
            }
         } catch (Exception var4) {
         }
      }

      return null;
   }

   private static boolean isForeign(UnlockableContent var0, LoadedMod var1) {
      return var0.minfo != null && var0.minfo.mod != null ? var0.minfo.mod != var1 : true;
   }

   private static void confirmPrefixDialog(String var0, Runnable var1) {
      BaseDialog var2 = new BaseDialog("检测到重名");
      var2.cont.add("检测到 '" + var0 + "' 与游戏已加载的内容重名，可能冲突。").wrap().width(420.0F).pad(8.0F);
      var2.cont.row();
      var2.cont.add("是否为本 mod 开启重名前缀（name 加「内名-」前缀）自动改名？").wrap().width(420.0F).pad(6.0F);
      var2.cont.row();
      B.button(var2.cont, "开启并改名", "Enable & Rename", () -> {
         mod.prefixName = true;
         ModManager.save();
         var2.hide();
         var1.run();
      }, 155.0F, 48.0F).pad(6.0F);
      B.button(var2.cont, "保持原名", "Keep", () -> var2.hide(), 120.0F, 48.0F).pad(6.0F);
      var2.show();
   }

   private static int renameSprites(Path var0, String var1, String var2) {
      int var3 = 0;

      try (Stream<Path> var4 = Files.walk(var0)) {
         for (Path var6 : var4.filter(var0x -> Files.isRegularFile(var0x)).toList()) {
            String var7 = var6.getFileName().toString();
            if ((var7.startsWith(var1 + ".") || var7.startsWith(var1 + "-")) && (var7.toLowerCase().endsWith(".png") || var7.toLowerCase().endsWith(".jpg"))) {
               String var8 = var7.replaceFirst(Pattern.quote(var1), var2);

               try {
                  Files.move(var6, var6.resolveSibling(var8));
                  var3++;
               } catch (Exception var11) {
               }
            }
         }
      } catch (Exception var13) {
      }

      return var3;
   }

   private static int replaceRefs(Path var0, String var1, String var2, Path var3) {
      String var4 = "(?<![A-Za-z0-9_])" + Pattern.quote(var1) + "(?![A-Za-z0-9_])";
      String var5 = "\"type\"\\s*:\\s*\"" + Pattern.quote(var2) + "\"";
      String var6 = "\"type\":\"flying\"";
      int var7 = 0;

      try (Stream<Path> var8 = Files.walk(var0)) {
         for (Path var10 : var8.filter(var0x -> Files.isRegularFile(var0x)).toList()) {
            if (var3 == null || !var10.toAbsolutePath().equals(var3.toAbsolutePath())) {
               String var11 = var10.getFileName().toString().toLowerCase();
               if (var11.endsWith(".json") || var11.endsWith(".js") || var11.endsWith(".hjson") || var11.endsWith(".properties")) {
                  try {
                     String var12 = Files.readString(var10, StandardCharsets.UTF_8);
                     Matcher var13 = Pattern.compile(
                           "\"(type|category|status|armor|drive|targetAir|targetGround|targetFlying|mountType|shootSound|deathSound|rotateSound|loopSound|selectSound|hitEffect|despawnEffect|shootEffect|smokeEffect|trailEffect|ejectEffect|facing|rotate|squareSprite|underBullets|fillTile|solid|rotatef|drag|accel|engineColor|engineColorInner|trailColor|useEngineElevation|faceTarget|canBoost|mirror|shape|blend|color|heatColor|trailScl)\"\\s*:\\s*\"([^\"]+)\""
                        )
                        .matcher(var12);
                     StringBuilder var14 = new StringBuilder();

                     int var15;
                     for (var15 = 0; var13.find(); var15 = var13.end()) {
                        var14.append(var12, var15, var13.start()).append("__KEEP_" + var13.group(1) + "_" + var13.group(2) + "__");
                     }

                     var14.append(var12.substring(var15));
                     String var16 = var14.toString();
                     String var17 = var16.replaceAll(var4, var2);
                     var17 = var17.replaceAll("__KEEP_([^_]+)_([^_]+)__", "\"$1\":\"$2\"");
                     if (!var17.equals(var12)) {
                        Files.write(var10, var17.getBytes(StandardCharsets.UTF_8));
                        var7++;
                     }
                  } catch (Exception var19) {
                  }
               }
            }
         }
      } catch (Exception var21) {
      }

      return var7;
   }

   private static Path uniqueFile(Path var0, String var1, Path var2) {
      Path var3 = var0.resolve(var1);
      if (Files.exists(var3) && !var3.equals(var2)) {
         String var4 = var1.replaceFirst("\\.[^.]+$", "");
         String var5 = var1.substring(var4.length());
         int var6 = 1;

         while (true) {
            Path var7 = var0.resolve(var4 + "-" + var6 + var5);
            if (!Files.exists(var7) || var7.equals(var2)) {
               return var7;
            }

            var6++;
         }
      } else {
         return var3;
      }
   }

   private static String replaceName(String var0, String var1) {
      return ContentJson.setRootName(var0, var1);
   }

   private static void setNameInJson(Path var0, String var1) {
      try {
         String var2 = Files.readString(var0, StandardCharsets.UTF_8);
         Files.write(var0, replaceName(var2, var1).getBytes(StandardCharsets.UTF_8));
      } catch (Exception var3) {
      }
   }

   private static void promptInput(String var0, String var1, Cons<String> var2) {
      BaseDialog var3 = new BaseDialog(var0);
      TextField var4 = new TextField(var1);
      var3.cont.add(var4).width(260.0F);
      var3.cont.row();
      B.button(var3.cont, "确定", "OK", () -> {
         var3.hide();
         var2.get(var4.getText());
      }, 90.0F, 48.0F).pad(8.0F);
      B.button(var3.cont, "取消", "Cancel", () -> var3.hide(), 90.0F, 48.0F).pad(8.0F);
      var3.show();
   }

   public static void refresh() {
      listHost.clear();
      // 11/29 显名：列表改显示显名（见 ContentNames），刷新时重建「模板→按钮名」缓存
      ContentNames.clearCache();
      disposeTexCache();
      Path root = ModManager.projectRoot(mod);
      // 液体/气体无贴图文件，按当前 color 补/刷新按主色整体调色的图标（游戏内不再显示 ohno）
      ensureFluidIcons(root);
      ArrayList<Path> var1 = new ArrayList<>();
      // 额外目录：例如「物品」界面要把 content/liquids 里的液体/气体一并展示，
      // 但液体/气体物理上必须落在 content/liquids 才能被游戏当液体加载（不改变存储路径）。
      for (String var3x : folder.extraSubDirs()) {
         Path var4x = root.resolve(var3x);
         if (Files.isDirectory(var4x)) {
            try (Stream<Path> var5x = Files.list(var4x)) {
               var5x.filter(Files::isRegularFile).forEach(var1::add);
            } catch (IOException var6x) {
            }
         }
      }

      Path var0 = folder.dir(root);
      if (Files.isDirectory(var0)) {
         try (Stream<Path> var2 = Files.list(var0)) {
            var2.filter(var0x -> Files.isRegularFile(var0x)).forEach(var1::add);
         } catch (IOException var7) {
         }
      }

      var1.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase()));
      // 11/18：原版物品改色生成的 patch（无 type 的 content/&lt;类&gt;/&lt;名&gt;.json）不是新建内容，列表里不占一行
      var1.removeIf(ParamEditorUI::isVanillaPatch);
      // 11/30 炮塔分类：与方块共用 content/blocks，只列本页该列的内容（默认全部列出，炮塔页只列炮塔）
      var1.removeIf(p -> !folder.accept(p));

      if (copyFrom != null) {
         Table var8 = listHost.table().get();
         // 12/04（用户要求）：「可粘贴」这行也按显名显示，和其它行一致，不再铺内名/文件名
         var8.add("可粘贴: " + ContentNames.labelFor(mod, copyFrom)).left().width(220.0F).padRight(10.0F);
         B.button(var8, "粘贴", "Paste", ContentUI::pasteHere, 90.0F, 48.0F);
         listHost.row();
      }

      if (var1.size() > 5) {
         TextField var9 = new TextField("");
         var9.setMessageText("搜索文件...");
         listHost.add(var9).width(600.0F).padBottom(2.0F);
         listHost.row();
         listTable = new Table();
         ScrollPane var3 = new ScrollPane(listTable);
         var3.setScrollingDisabled(false, false);
         listHost.add(var3).width(UIUtil.fitW(690.0F)).height(UIUtil.fitH(280.0F));
         renderFiles(var1, var9.getText());
         var9.changed(() -> {
            listTable.clear();
            renderFiles(var1, var9.getText());
         });
      } else {
         listTable = new Table();
         listHost.add(listTable);
         renderFiles(var1, "");
      }
   }

   private static void disposeTexCache() {
      try {
         for (Texture var1 : texCache.values()) {
            if (var1 != null) {
               var1.dispose();
            }
         }
      } catch (Throwable var2) {
      }

      texCache.clear();
   }

   public static String[] fileTexButtonLabel(String var0, String var1) {
      if (var0 != null && var0.contains("units")) {
         // 11/20 二改：场域编辑已并入引擎/尾焰页，按钮文案同步体现
         return new String[]{"引擎/尾焰/场域", "Engine / Flame / Field"};
      } else {
         if (var1 != null) {
            try {
               Matcher var2 = Pattern.compile("\"type\"\\s*:\\s*\"([^\"]+)\"").matcher(var1);
               if (var2.find()) {
                  String var2t = var2.group(1).toLowerCase();
                  if (var2t.contains("turret")) {
                     return new String[]{"武器贴图音频", "Weapon Tex & Audio"};
                  }
                  // 11/20 二改：加成方块的场域在此页编辑，文案带出场域
                  if (var2t.contains("triplebuffprojector")) {
                     return new String[]{"贴图音频动画场域", "Tex Anim / Field"};
                  }
               }
            } catch (Exception var3) {
            }
         }

         return new String[]{"贴图音频动画", "Tex Anim"};
      }
   }

   static String readJsonText(Path var0) {
      try {
         return Files.readString(var0, StandardCharsets.UTF_8);
      } catch (Exception var2) {
         return null;
      }
   }

   /**
    * 液体/气体的「显示图标」：没有贴图文件，直接按主体颜色 color 画一颗液滴。
    * 所有液体/气体共用同一外形，只有颜色不同；暗边、主体、高光全部由 color 派生，
    * 不掺固定的白/灰，从而实现"根据主体颜色把显示贴图整体调色至主体颜色"。
    */
   private static Table fluidColorIcon(String var0) {
      Color var1 = Color.white;
      try {
         if (var0 != null && !var0.isEmpty()) {
            var1 = Color.valueOf(var0);
         }
      } catch (Throwable var5) {
      }

      final Color var2 = var1;
      Table var3 = new Table();
      var3.setBackground(new BaseDrawable() {
         @Override
         public void draw(float varX, float varY, float varW, float varH) {
            float r = Math.min(varW, varH) / 2.0F;
            float cx = varX + varW / 2.0F;
            float cy = varY + varH / 2.0F;
            // 暗边：主体色压暗，仍是同一色相
            Draw.color(var2.r * 0.55F, var2.g * 0.55F, var2.b * 0.55F, 1.0F);
            Fill.circle(cx, cy, r);
            // 主体：整颗都是主体颜色
            Draw.color(var2, 1.0F);
            Fill.circle(cx, cy, r * 0.84F);
            // 高光：主体色提亮（不是固定白色），保持整体色调
            Draw.color(
               var2.r + (1.0F - var2.r) * 0.5F,
               var2.g + (1.0F - var2.g) * 0.5F,
               var2.b + (1.0F - var2.b) * 0.5F,
               0.85F
            );
            Fill.circle(cx - r * 0.26F, cy + r * 0.28F, r * 0.2F);
            Draw.reset();
         }
      });
      return var3;
   }

   /**
    * 液体/气体在游戏内的图标：引擎 UnlockableContent.loadIcon() 按内容名去 atlas 找 sprite，
    * 而 Liquid 没有 createIcons() 自动生成图标的逻辑（Item 才有），找不到就一路回退到 "ohno"。
    * 所以这里按 json 的 color 生成一张统一外形（与 fluidColorIcon 相同的暗边/主体/高光三层圆）、
    * 整体随主色调色的 png 到 sprites/<内容名>.png，打包后游戏内即可正常显示。
    * 用户仍不需要编辑贴图：颜色是唯一输入，改色后刷新列表或重新打包会自动重绘。
    */
   private static final Map<String, String> fluidIconCache = new HashMap<>();

   /** 打包/刷新兜底：为工程内所有液体/气体补图标或按新颜色重绘，返回实际写入数。 */
   public static int ensureFluidIcons(Path root) {
      Path dir = root.resolve("content/liquids");
      if (!Files.isDirectory(dir)) {
         return 0;
      }

      int n = 0;
      try (Stream<Path> s = Files.list(dir)) {
         for (Path p : s.filter(f -> Files.isRegularFile(f)
            && f.getFileName().toString().toLowerCase().endsWith(".json")).toList()) {
            if (ensureFluidIcon(root, p)) {
               n++;
            }
         }
      } catch (IOException ignored) {
      }
      return n;
   }

   public static boolean ensureFluidIcon(Path root, Path jsonFile) {
      try {
         String name = jsonFile.getFileName().toString().replaceFirst("\\.[^.]+$", "");
         if (name.isEmpty()) {
            return false;
         }

         JsonValue j = new JsonReader().parse(Files.readString(jsonFile, StandardCharsets.UTF_8));
         String hex = j == null ? "ffffff" : j.getString("color", "ffffff").trim();
         Color base = Color.white.cpy();
         try {
            base = Color.valueOf(hex);
         } catch (Throwable ignored) {
         }

         Path sprites = root.resolve("sprites");
         Files.createDirectories(sprites);
         Path png = sprites.resolve(name + ".png");
         String key = png.toAbsolutePath().toString();
         // 幂等：颜色没变且文件还在就不重复写盘
         if (hex.equals(fluidIconCache.get(key)) && Files.isRegularFile(png)) {
            return false;
         }

         Color dark = new Color(base.r * 0.55F, base.g * 0.55F, base.b * 0.55F, 1.0F);
         Color hi = new Color(
            base.r + (1.0F - base.r) * 0.5F,
            base.g + (1.0F - base.g) * 0.5F,
            base.b + (1.0F - base.b) * 0.5F,
            1.0F
         );
         int size = 32;
         float cx = size / 2.0F - 0.5F;
         float cy = size / 2.0F - 0.5F;
         float r = size / 2.0F - 1.0F;
         float hx = cx - r * 0.26F;
         float hy = cy - r * 0.28F;   // Pixmap y 向下，与 UI 里 cy + r*0.28 的左上高光对应
         Pixmap pm = new Pixmap(size, size);
         for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
               float dx = x - cx;
               float dy = y - cy;
               float d = (float)Math.sqrt(dx * dx + dy * dy);
               if (d > r) {
                  continue;   // 透明背景
               }

               Color c = d > r * 0.84F ? dark : base;
               float hd = (float)Math.sqrt((x - hx) * (x - hx) + (y - hy) * (y - hy));
               if (d <= r * 0.84F && hd <= r * 0.2F) {
                  // 高光在 UI 里是 0.85 alpha 覆盖，这里直接算出混合结果
                  c = new Color(
                     base.r * 0.15F + hi.r * 0.85F,
                     base.g * 0.15F + hi.g * 0.85F,
                     base.b * 0.15F + hi.b * 0.85F,
                     1.0F
                  );
               }
               pm.set(x, y, c.rgba8888());
            }
         }

         PixmapIO.writePng(new Fi(png.toFile()), pm);
         pm.dispose();
         fluidIconCache.put(key, hex);
         return true;
      } catch (Exception ignored) {
         return false;
      }
   }

   /**
    * 列表行图标解析：优先「图标框选」生成的 sprites/&lt;名字&gt;-full.png（游戏内 loadIcon() 也用它），
    * 其次按子目录 / 根目录找主体贴图。
    * 单位贴图实际落在 sprites/ 根目录而不是 sprites/units/，物品也只有 layer 贴图在 sprites/items/，
    * 旧代码只查 sprites/&lt;子目录&gt;/&lt;名字&gt;.png，导致单位、物品列表常年空白。
    */
   static Path customIcon(Path root, String subDir, String name) {
      Path sprites = root.resolve("sprites");
      Path[] candidates = {
         sprites.resolve(name + "-full.png"),
         sprites.resolve(subDir).resolve(name + "-full.png")
      };
      for (Path p : candidates) {
         if (Files.isRegularFile(p)) {
            return p;
         }
      }
      return null;
   }

   static Path rowIcon(Path root, String subDir, String name) {
      Path custom = customIcon(root, subDir, name);
      if (custom != null) {
         return custom;
      }
      Path sprites = root.resolve("sprites");
      Path[] candidates = {
         sprites.resolve(subDir).resolve(name + ".png"),
         sprites.resolve(name + ".png")
      };
      for (Path p : candidates) {
         if (Files.isRegularFile(p)) {
            return p;
         }
      }
      return null;
   }

   private static void renderFiles(List<Path> var0, String var1) {
      listTable.clear();
      String var2 = var1.trim().toLowerCase();
      boolean var3 = false;

      for (Path var5 : var0) {
         // 11/29 显名：左侧那一列显示显名（没设过显示名称时 = 上方生成按钮上的名称），
         // 搜索框同时匹配内名与显名（看到什么就能搜什么）。
         String varDisp = ContentNames.labelFor(mod, var5);
         if (var2.isEmpty()
               || var5.getFileName().toString().toLowerCase().contains(var2)
               || varDisp.toLowerCase().contains(var2)) {
            var3 = true;
            Table var6 = listTable.table().get();
            String var7 = var5.getFileName().toString().toLowerCase();
            if (var7.endsWith(".png") || var7.endsWith(".jpg") || var7.endsWith(".jpeg")) {
               Texture var8 = texCache.get(var5);
               if (var8 == null && Files.isRegularFile(var5)) {
                  try {
                     var8 = new Texture(new Fi(var5.toFile()));
                     texCache.put(var5, var8);
                  } catch (Exception var15) {
                  }
               }

               if (var8 != null) {
                  var6.add(new Image(new TextureRegion(var8))).size(32.0F, 32.0F).padRight(6.0F);
               }
            }

            String var16 = var5.getFileName().toString();
            // 液体/气体：物理上没有贴图，列表里改用「统一外形 + 按主体颜色整体调色」的显示图标。
            // 外形一致（同一个液滴形），只有颜色不同；整颗图标（暗边/主体/高光）都由 color 派生，
            // 不含固定的白/灰部件，即"整体调色至主体颜色"。
            boolean varFluidFile = var5.getParent() != null
               && var5.getParent().toString().replace('\\', '/').contains("content/liquids")
               && var16.endsWith(".json");
            String varFluidColor = null;
            if (varFluidFile) {
               try {
                  JsonValue varFj = new JsonReader().parse(Files.readString(var5, StandardCharsets.UTF_8));
                  varFluidColor = varFj.getString("color", "ffffff");
               } catch (Exception varFe) {
               }
            }

            if (var16.endsWith(".json")) {
               String var9 = var16.replaceFirst("\\.json$", "");
               String var10 = folder.name().replace('\\', '/');
               int var11 = var10.lastIndexOf(47);
               var10 = var11 >= 0 ? var10.substring(var11 + 1) : var10;

               // 框选生成的自定义图标优先（sprites/<名字>-full.png）；它同时也是游戏内 loadIcon() 的图标。
               // 液体/气体没有主体贴图，只有真正框选过才用 png，否则保留原来的按主色自绘液滴。
               Path var12 = varFluidFile
                  ? customIcon(ModManager.projectRoot(mod), var10.trim(), var9)
                  : rowIcon(ModManager.projectRoot(mod), var10.trim(), var9);
               // 11/30 弹药页：射线/液体/火焰/闪电/产兵这些由游戏程序绘制的弹药没有贴图
               //（工程里的同名 png 是 1px 透明占位），图标改按弹药种类默认生成；
               // 有真实像素的自定义图标仍然优先（不吞掉用户框选过的图标）。
               TextureRegion varKindIcon = null;
               if (folder.name().contains("弹药")) {
                  try {
                     JsonValue varAkj = new JsonReader().parse(Files.readString(var5, StandardCharsets.UTF_8));
                     String varAkt = varAkj.getString("type", "BasicBulletType");
                     if (!ContentPreviewUI.isBallBulletType(varAkt)
                        && (var12 == null || !AmmoKindIcon.hasVisiblePixels(var12))) {
                        varKindIcon = AmmoKindIcon.region(varAkt);
                     }
                  } catch (Throwable varAke) {
                  }
               }
               if (varKindIcon != null) {
                  var6.add(new Image(varKindIcon)).size(32.0F, 32.0F).padRight(6.0F);
               } else if (var12 != null) {
                  try {
                     Texture var13 = texCache.get(var12);
                     if (var13 == null) {
                        var13 = new Texture(new Fi(var12.toFile()));
                        texCache.put(var12, var13);
                     }
                     var6.add(new Image(new TextureRegion(var13))).size(32.0F, 32.0F).padRight(6.0F);
                  } catch (Exception var14) {
                     var6.add().size(38.0F, 32.0F);
                  }
               } else if (varFluidFile) {
                  var6.add(fluidColorIcon(varFluidColor)).size(32.0F, 32.0F).padRight(6.0F);
               } else {
                  var6.add().size(38.0F, 32.0F);
               }
            }

            // 11/29 显名：行首文字 = 显名（内容文件）或原文件名（贴图/音频等非内容文件）
            String var20 = varDisp;
            // 三类内容在「物品」混合列表里都带类型提示；液体/气体注明无贴图（仅颜色），固体注明有贴图。
            if (varFluidFile) {
               boolean var21 = false;
               try {
                  arc.util.serialization.JsonValue var22 = new JsonReader().parse(Files.readString(var5, StandardCharsets.UTF_8));
                  if (var22.has("gas")) {
                     var21 = var22.getBoolean("gas");
                  }
               } catch (Exception var23) {
               }
               var20 = (var21 ? "[气体] " : "[液体] ") + varDisp;
            } else if (var16.endsWith(".json")
               && var5.getParent() != null
               && var5.getParent().toString().replace('\\', '/').contains("content/items")) {
               // 固体物品也加类型提示，与 [液体]/[气体] 对应；固体有贴图，液体/气体没有贴图只用颜色。
               var20 = "[固体] " + varDisp;
            }

            var6.add(var20).left().width(230.0F).ellipsis(true).padRight(12.0F);
            String var17 = var5.getFileName().toString().toLowerCase();
            if (var17.endsWith(".json") || var17.endsWith(".hjson")) {
               if (folder.name().contains("弹药")) {
                  // 11/15 弹药页：单行按钮（英文字幕那行删掉，说明收进「帮助」）
                  // 12/04：保存并返回后回刷本页 —— 显名/内名改完立刻按新值重建，不留旧名字那一行
                  B.compactButton(var6, "编辑弹药", () -> AmmoEditorUI.edit(var5, null, "shootType", mod, ContentUI::refresh), 125.0F, 48.0F).padRight(8.0F);
               } else {
                  B.button(var6, "编辑参数", "Edit Params", () -> ParamEditorUI.show(var5, folder.name(), mod), 125.0F, 48.0F).padRight(8.0F);
               }

               String[] var19 = fileTexButtonLabel(folder.name(), readJsonText(var5));
               // 文案超过 6 个汉字时按字数加宽，避免「贴图音频动画场域」被裁；其余按钮宽度不变
               int varCjk = 0;
               for (char varCh : var19[0].toCharArray()) {
                  if (varCh > '\u2e80') {
                     varCjk++;
                  }
               }
               float varW = varCjk > 6 ? 120.0F + (varCjk - 6) * 18.0F : 120.0F;
               if (folder.name().contains("弹药")) {
                  B.compactButton(var6, var19[0], () -> ContentPreviewUI.show(var5, mod, folder.name(), ContentUI::refresh), 120.0F, 48.0F).padRight(8.0F);
               } else {
                  B.button(var6, var19[0], var19[1], () -> ContentPreviewUI.show(var5, mod, folder.name(), ContentUI::refresh), varW, 48.0F).padRight(8.0F);
               }
               // 动画编辑按钮已迁移到"贴图音频动画"界面的每个独立贴图行（单贴图动画编辑），此独立入口删除
               if (folder.name().contains("units")) {
                  B.button(var6, "武器", "Weapons", () -> AmmoEditorUI.edit(var5, null, "weapons", mod), 80.0F, 48.0F).padRight(8.0F);
               }
            } else if (var17.endsWith(".js")) {
               B.button(var6, "简易编辑", "Simple Edit", () -> BlockEditorUI.show(var5, mod), 140.0F, 48.0F).padRight(8.0F);
               B.button(var6, "编辑", "Edit", () -> TextEditorUI.show(var5), 85.0F, 48.0F).padRight(8.0F);
            } else if (var17.endsWith(".properties") || var17.endsWith(".txt") || var17.endsWith(".md")) {
               B.button(var6, "编辑", "Edit", () -> TextEditorUI.show(var5), 85.0F, 48.0F).padRight(8.0F);
            }

            if (folder instanceof SpriteFolder || folder instanceof SoundFolder) {
               B.button(var6, "应用", "Apply", () -> ApplyToContentUI.apply(var5, folder, mod, ContentUI::refresh), 90.0F, 48.0F).padRight(8.0F);
            }

            if (folder.name().contains("弹药")) {
               // 11/15 弹药页：复制/重命名/删除 也用单行按钮
               B.compactButton(var6, "复制", () -> copyFile(var5), 66.0F, 48.0F).padRight(8.0F);
               B.compactButton(var6, "重命名", () -> renameFile(var5), 90.0F, 48.0F).padRight(8.0F);
               B.compactButton(var6, "删除", () -> confirmDelete(var5), 75.0F, 48.0F);
            } else {
               B.button(var6, "复制", "Copy", () -> copyFile(var5), 66.0F, 48.0F).padRight(8.0F);
               B.button(var6, "重命名", "Rename", () -> renameFile(var5), 90.0F, 48.0F).padRight(8.0F);
               B.button(var6, "删除", "Delete", () -> confirmDelete(var5), 75.0F, 48.0F);
            }
            listTable.row();
         }
      }

      if (!var3) {
         listTable.add(var2.isEmpty() ? folder.emptyLabel() : "（无匹配文件）").left().pad(6.0F);
      }
   }

   private static void copyFile(Path var0) {
      try {
         copyFrom = var0;
         copyData = Files.readAllBytes(var0);
         Vars.ui.showInfo("已复制 " + var0.getFileName());
         // 12/02 复制后立即刷新：否则「可粘贴」行要等下次刷新才出现，看着像粘贴没反应
         refresh();
      } catch (Exception var2) {
         Vars.ui.showInfo("复制失败: " + var2);
      }
   }

   private static void pasteHere() {
      if (copyFrom != null && copyData != null) {
         Path var0 = folder.dir(ModManager.projectRoot(mod));

         try {
            Files.createDirectories(var0);
            String var1 = copyFrom.getFileName().toString();
            String var2 = var1.replaceFirst("\\.[^.]+$", "");
            String var3 = var1.substring(var2.length());
            Path var4 = uniqueFile(var0, var2 + "-copy" + var3, null);
            Files.write(var4, copyData);
            if (var3.toLowerCase().endsWith(".json")) {
               setNameInJson(var4, var4.getFileName().toString().replaceFirst("\\.[^.]+$", ""));
            }
            // 12/04（用户要求）：副本沿用源内容「当前的显名」，只在后面加复制后缀，不再落回模板默认名
            copyDisplayName(copyFrom, var4);

            Vars.ui.showInfo("已粘贴为 " + var4.getFileName());
            refresh();
         } catch (Exception var5) {
            Vars.ui.showInfo("粘贴失败: " + var5);
         }
      }
   }

   /**
    * 12/04（用户要求）：复制内容时把源内容「当前的显名」一并带到副本上，只在末尾加复制后缀
    * （与文件名同一串：-copy / -copy-1），不再让副本回落成模板默认名。
    * 只处理落在内容目录里的 json；贴图 / 音频等非内容文件不动。
    * 源内容没设过显名（列表上显示的就是模板默认名）时不写键：副本按默认名+后缀显示，行为与以前一致。
    */
   private static void copyDisplayName(Path src, Path dst) {
      try {
         if (src == null || dst == null) return;
         if (!dst.getFileName().toString().toLowerCase().endsWith(".json")) return;
         String ctype = ContentNames.ctypeOf(dst);
         if (ctype == null) return;
         String srcName = ContentNames.stored(mod, src);
         if (srcName == null || srcName.isEmpty()) return;
         String srcStem = ContentNames.stemOf(src);
         String dstStem = ContentNames.stemOf(dst);
         // 副本文件名 = 源主干 + 复制后缀（-copy / -copy-1…），同一串后缀接到显名后面
         String suffix = dstStem.length() > srcStem.length() && dstStem.startsWith(srcStem)
            ? dstStem.substring(srcStem.length())
            : "";
         Path root = ModManager.projectRoot(mod);
         String key = ctype + "." + ParamEditorUI.engineContentId(mod, dst) + ".name";
         ParamEditorUI.writeBundleValue(ParamEditorUI.bundleFileOf(root), key, srcName + suffix);
      } catch (Throwable ignored) {
      }
   }

   private static void confirmDelete(Path var0) {
      BaseDialog var1 = new BaseDialog("确认删除");
      var1.cont.add("确定要删除 " + var0.getFileName() + " 吗？此操作不可撤销。").pad(8.0F);
      var1.cont.row();
      B.button(var1.cont, "确认删除", "Confirm Delete", () -> {
         try {
            deleteContentFiles(var0);
            var1.hide();
            refresh();
         } catch (Exception var3) {
            Vars.ui.showInfo("失败: " + var3);
         }
      }, 140.0F, 48.0F).pad(8.0F);
      B.button(var1.cont, "取消", "Cancel", () -> var1.hide(), 90.0F, 48.0F).pad(8.0F);
      var1.show();
   }

   private static void deleteContentFiles(Path var0) throws IOException {
      String var1 = var0.getFileName().toString().replaceFirst("\\.[^.]+$", "");
      Path var2 = ModManager.projectRoot(mod);
      Files.deleteIfExists(var0);
      Path var3 = var2.resolve("sprites");
      if (Files.isDirectory(var3)) {
         try (Stream var4 = Files.walk(var3)) {
            Iterator var5 = var4.iterator();

            while (var5.hasNext()) {
               Path var6 = (Path)var5.next();
               if (Files.isRegularFile(var6)) {
                  String var7 = var6.getFileName().toString();
                  if (isContentAssetName(var7, var1)) {
                     Files.deleteIfExists(var6);
                  }
               }
            }
         } catch (Exception var17) {
         }
      }

      deleteIfExist(var2.resolve("moddata").resolve("paint").resolve(var1 + ".paint.json"));
      // 11/26 液态显示开关（moddata/display/<名>.json）跟着内容一起删，避免同名重建时继承了旧的开关状态
      deleteIfExist(var2.resolve("moddata").resolve("display").resolve(var1 + ".json"));
      Path var18 = var2.resolve("moddata").resolve("block");
      if (Files.isDirectory(var18)) {
         try (Stream<Path> var19 = Files.walk(var18)) {
            Iterator var21 = var19.iterator();

            while (var21.hasNext()) {
               Path var22 = (Path)var21.next();
               if (Files.isRegularFile(var22) && var22.getFileName().toString().startsWith(var1)) {
                  Files.deleteIfExists(var22);
               }
            }
         } catch (Exception var15) {
         }
      }

      deleteIfExist(var2.resolve("scripts").resolve(var1 + ".js"));
      deleteIfExist(var2.resolve("scripts").resolve(var1 + ".blocks.json"));
      if (Files.isDirectory(var3)) {
         try (Stream<Path> var20 = Files.walk(var3)) {
            var20.sorted(Comparator.reverseOrder()).filter(var0x -> Files.isDirectory(var0x)).forEach(var0x -> {
               try (Stream var1x = Files.list(var0x)) {
                  if (!var1x.findFirst().isPresent()) {
                     Files.deleteIfExists(var0x);
                  }
               } catch (Exception var6x) {
               }
            });
         } catch (Exception var13) {
         }
      }
   }

   /**
    * 纯函数：这个文件名是不是属于内容 {@code contentName} 的贴图（含变体与伴随文件）。
    *
    * 修复「删掉内容后变体贴图还在、重建同名内容旧图复原」：
    * 旧判定只认 {@code <名字>.png} 与 {@code <名字>-xxx.png}，而引擎的变体约定是
    * {@code <名字>1 / <名字>2 / <名字>3}.png（{@code Floor.icons()} 先取 {@code <名字>}，没有才退 {@code <名字>1}；
    * {@code OreBlock} 的 {@code variants} 就是 {@code <名字>1..N}）—— 名字与数字之间没有 '-'，
    * 于是三张变体一张都没被删；画布的伴随文件 {@code <名字>1.png.orig}（变换底图）、
    * {@code <名字>1.png.bak-*}（备份）也因为「扩展名必须是 png/jpg 结尾」被漏掉。
    * 结果：重建同名内容时 {@code writeEnvTile} 只补缺不覆盖 → 旧变体图原样回来，看着像"复原"。
    *
    * 判定（取第一个 '.' 之前的主名 stem，因此 {@code x.png.orig} / {@code x.png.bak-*} 也能命中）：
    * <pre>
    *   stem == 名字                 → 命中（主体贴图及其伴随文件）
    *   stem == 名字 + 纯数字        → 命中（变体 1..N，含 {@code -1} 与 {@code 1} 两种写法）
    *   stem 以 名字 + "-" 开头      → 命中（-edge / -full / -top / -item / -1 等分部件）
    * </pre>
    * 文件必须带图片后缀（png/jpg/jpeg，允许双后缀），避免误删同前缀的 json/脚本。
    */
   public static boolean isContentAssetName(String fileName, String contentName) {
      if (fileName == null || contentName == null || contentName.isEmpty()) {
         return false;
      }
      String lower = fileName.toLowerCase();
      if (!(lower.contains(".png") || lower.contains(".jpg") || lower.contains(".jpeg"))) {
         return false;
      }
      int dot = fileName.indexOf('.');
      String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
      if (stem.equals(contentName)) {
         return true;
      }
      if (stem.startsWith(contentName + "-")) {
         return true;
      }
      if (!stem.startsWith(contentName)) {
         return false;
      }
      return stem.substring(contentName.length()).matches("\\d+");
   }

   private static void deleteIfExist(Path var0) {
      try {
         Files.deleteIfExists(var0);
      } catch (Exception var2) {
      }
   }
}
