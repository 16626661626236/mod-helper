package newtest;

import arc.files.Fi;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.scene.ui.Dialog;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.struct.Seq;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.mod.Mods;
import mindustry.mod.Mods.LoadedMod;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.ui.dialogs.BaseDialog;

public class MakerUI {
   private static ModState selected;

   public static void show() {
      ModManager.load();
      // 12/3(20) 用户要求：「消息测试」只做临时显示 —— 每次重新进入制作助手先清空，退出重进就消失
      MsgLog.clear();
      showList();
   }

   private static void showList() {
      BaseDialog var0 = new BaseDialog("Mod 制作助手");
      Table var1 = var0.cont;
      var1.defaults().pad(4.0F);
      var1.add("已记忆的 Mod:").left().padBottom(6.0F);
      var1.row();
      List<ModState> var2 = ModManager.list();
      if (var2.size() > 5) {
         TextField var3 = new TextField("");
         var3.setMessageText("搜索 Mod...");
         var1.add(var3).width(420.0F).padBottom(2.0F);
         var1.row();
         Table var4 = new Table();
         ScrollPane var5 = new ScrollPane(var4);
         var5.setScrollingDisabled(false, false);
         var1.add(var5).width(UIUtil.fitW(520.0F)).height(UIUtil.fitH(260.0F));
         var1.row();
         Runnable var6 = () -> {
            var4.clear();
            String var4x = var3.getText().trim().toLowerCase();

            for (ModState var6x : var2) {
               if (var4x.isEmpty() || var6x.name.toLowerCase().contains(var4x)) {
                  Table var7 = var4.table().get();
                  var7.add(var6x.name).left().width(160.0F).padRight(14.0F);
                  B.button(var7, "编辑", "Edit", () -> {
                     selected = var6x;
                     var0.hide();
                     showDetail();
                  }, 95.0F, 48.0F).padRight(10.0F);
                  B.button(var7, "删除", "Delete", () -> confirmDelete(var6x, var0), 90.0F, 48.0F);
                  var4.row();
               }
            }

            if (var4.getChildren().size == 0) {
               var4.add("（无匹配 Mod）").left().pad(6.0F);
            }
         };
         var3.changed(() -> var6.run());
         var6.run();
      } else {
         for (ModState var8 : var2) {
            Table var9 = var1.table().get();
            var9.add(var8.name).left().width(160.0F).padRight(14.0F);
            B.button(var9, "编辑", "Edit", () -> {
               selected = var8;
               var0.hide();
               showDetail();
            }, 95.0F, 48.0F).padRight(10.0F);
            B.button(var9, "删除", "Delete", () -> confirmDelete(var8, var0), 90.0F, 48.0F);
            var1.row();
         }
      }

      B.button(var1, "新建 Mod", "New Mod", () -> {
         var0.hide();
         newNameDialog();
      }, 160.0F, 52.0F).padTop(12.0F);
      var1.row();
      B.button(
            var1,
            "调试武器",
            "Debug Weapon",
            () -> {
               StringBuilder var0x = new StringBuilder();

               try {
                  Field var1x = Mods.class.getDeclaredField("mods");
                  var1x.setAccessible(true);

                  for (LoadedMod var4x : (Seq<LoadedMod>)var1x.get(Vars.mods)) {
                     var0x.append("mod=")
                        .append(var4x.name)
                        .append(" state=")
                        .append(var4x.state)
                        .append(" 错误=")
                        .append(var4x.erroredContent.size)
                        .append("\n");

                     for (Content var6x : var4x.erroredContent) {
                        var0x.append("  错误: ").append(var6x.toString()).append("\n");
                     }

                     if (var4x.name.contains("111111111") || var4x.name.contains("11111111")) {
                        for (UnitType var15 : Vars.content.units()) {
                           if (var15.name.startsWith("111111111-") || var15.name.equals("mech") || var15.name.equals("flying")) {
                              var0x.append("  单位: ").append(var15.name).append(" weapons=").append(var15.weapons.size).append("\n");
                           }
                        }
                     }
                  }

                  int var11 = 0;

                  for (UnitType var14 : Vars.content.units()) {
                     if (var14.name.endsWith("-mech") || var14.name.endsWith("-flying")) {
                        var11++;
                        var0x.append(var14.name).append(" weapons.size=").append(var14.weapons.size).append("\n");

                        for (Weapon var7 : var14.weapons) {
                           var0x.append("  weapon=")
                              .append(var7.name)
                              .append(" region.found=")
                              .append(var7.region.found())
                              .append(" region=")
                              .append(var7.region.width)
                              .append("x")
                              .append(var7.region.height)
                              .append(" x=")
                              .append(var7.x)
                              .append(" y=")
                              .append(var7.y)
                              .append(" mirror=")
                              .append(var7.mirror)
                              .append(" top=")
                              .append(var7.top)
                              .append(" shootY=")
                              .append(var7.shootY)
                              .append("\n");
                        }
                     }
                  }

                  if (var11 == 0) {
                     var0x.append("content.units() 无 -mech/-flying 单位\n");
                  }
               } catch (Exception var8x) {
                  var0x.append("异常: ").append(var8x);
               }

               Dialog var9x = new Dialog("");
               ScrollPane var10 = new ScrollPane(new Label(var0x.toString()));
               var9x.cont.add(var10).width(UIUtil.fitW(600.0F)).height(UIUtil.fitH(400.0F)).pad(10.0F).row();
               B.button(var9x.buttons, "关闭", "Close", var9x::hide, 100.0F, 44.0F);
               var9x.show();
            },
            140.0F,
            52.0F
         )
         .padTop(12.0F);
      var1.row();
      B.button(var1, "← 返回", "Back", () -> {
         ModState var1x = selected;
         if (var1x != null) {
            BaseDialog var2x = new BaseDialog("打包到 mods？");
            var2x.cont.add("是否将 Mod \"" + var1x.name + "\" 打包到 mods？").pad(8.0F);
            var2x.cont.row();
            B.button(var2x.cont, "打包并返回", "Package & Back", () -> {
               var2x.hide();
               var0.hide();
               ProjectCheckUI.packWithCheck(var1x);
            }, 160.0F, 46.0F).pad(8.0F);
            var2x.cont.row();
            B.button(var2x.cont, "直接返回", "Back Only", () -> {
               var2x.hide();
               var0.hide();
            }, 120.0F, 46.0F).pad(8.0F);
            var2x.show();
         } else {
            var0.hide();
         }
      }, 150.0F, 48.0F).padTop(10.0F);
      var0.show();
   }

   private static void confirmDelete(ModState var0, BaseDialog var1) {
      BaseDialog var2 = new BaseDialog("确认删除 Mod");
      var2.cont.add("删除 Mod \"" + var0.name + "\"？\n将同时删除其工程文件夹（含全部内容），不可恢复。").pad(8.0F);
      var2.cont.row();
      B.button(var2.cont, "确认删除", "Delete", () -> {
         ModManager.remove(var0);
         var2.hide();
         var1.hide();
         show();
      }, 140.0F, 46.0F).pad(8.0F);
      var2.cont.row();
      B.button(var2.cont, "取消", "Cancel", () -> var2.hide(), 90.0F, 46.0F).pad(8.0F);
      var2.show();
   }

   private static void newNameDialog() {
      BaseDialog var0 = new BaseDialog("新建 Mod");
      var0.cont.add("工程名:").left().padRight(8.0F);
      TextField var1 = new TextField("");
      var0.cont.add(var1).width(220.0F);
      var0.cont.row();
      B.button(var0.cont, "创建并生成框架", "Create & Generate", () -> {
         String var2 = var1.getText().trim();
         if (!var2.isEmpty()) {
            ModState var3 = ModManager.add(var2);

            try {
               ModMaker.generateSkeleton(var3);
               Vars.ui.showInfo("已创建并生成框架: " + var2);
            } catch (Exception var5) {
               Vars.ui.showInfo("骨架生成失败: " + var5);
            }

            var0.hide();
            show();
         }
      }, 200.0F, 52.0F).padTop(10.0F);
      var0.addCloseButton();
      var0.show();
   }

   private static void showDetail() {
      BaseDialog var0 = new BaseDialog("Mod: " + selected.name);
      Table var1 = var0.cont;
      var1.defaults().pad(4.0F);
      var1.add("工程位置: " + ModManager.projectRoot(selected)).left().wrap().width(UIUtil.fitW(430.0F)).padBottom(6.0F);
      var1.row();
      UIUtil.buttonRows(
         var1,
         10.0F,
         UIUtil.btn("编辑 mod 简介", "Edit Mod Info", 210.0F, 52.0F, () -> HjsonEditorUI.show(selected, () -> {
            })),
         UIUtil.btn("词典", "Dictionary", 140.0F, 52.0F, () -> DictionaryUI.show(var0x -> {
            })),
         // 11/16 夜 用户要求隐藏按钮「工程自检」（只隐藏入口，ProjectCheckUI 与打包前自检逻辑保留）
         // UIUtil.btn("工程自检", 140.0F, 52.0F, () -> ProjectCheckUI.show(selected)),
         // 11/16 夜 用户要求隐藏按钮「复刻原版内容」（VanillaCopyUI 类保留）
         // UIUtil.btn("复刻原版内容", 210.0F, 52.0F, () -> VanillaCopyUI.show(selected)),
         UIUtil.btn("打包到 mods", "Pack to Mods", 190.0F, 52.0F, () -> ProjectCheckUI.packWithCheck(selected)),
         // 11/16 夜 用户要求隐藏按钮「图画制作」（drawFxDialog / 画布入口代码保留）
         // UIUtil.btn("图画制作", 200.0F, 52.0F, () -> drawFxDialog()),
         // 11/18 用户要求：原「动画/特效制作」改名为「特效」（页内新增「查看原版特效」），
         //   并在上方新增「音效」「贴图」两个浏览入口（只做预览/分类，不改原有编辑入口）
         UIUtil.btn("特效", "Effects", 150.0F, 52.0F, () -> AnimEffectUI.show(selected)),
         UIUtil.btn("音效", "Sounds", 150.0F, 52.0F, () -> SoundLibUI.show(selected)),
         UIUtil.btn("贴图", "Sprites", 150.0F, 52.0F, () -> SpriteLibUI.show(selected)),
         // 11/16 夜 用户要求隐藏按钮「自制特效」（CustomEffectUI 类与导出 JS 链路保留）
         // UIUtil.btn("自制特效", 170.0F, 52.0F, () -> CustomEffectUI.show(selected)),
         UIUtil.btn("科技树", "Tech Tree", 150.0F, 52.0F, () -> TechTreeUI.show(selected)),
         // 12/3(20) 用户要求：新增「消息测试」按钮，弹药保存后「更新至…」这类提示改为记到这里，临时显示
         UIUtil.btn("消息测试", "Message Test", 150.0F, 52.0F, () -> showMessageTest())
      );
      var1.row();
      var1.add("文件夹:").left().padBottom(4.0F);
      var1.row();
      ModFolder[] var2 = ModMaker.folders();
      // 11/16 夜 用户要求隐藏「脚本 scripts」文件夹入口的按钮行（天气 11/27 恢复显示）。
      // 11/28 用户要求：物品已经包括液体 —— 物品页（ItemFolder）本来就把 content/liquids 纳入展示，
      //   模板也带液体/气体，所以「液体 content/liquids」这一行同样只做显示过滤，不删类、不动落盘路径。
      // 只做显示过滤：文件夹本身、模板、生成/管理逻辑、ModMaker.folders() 全部保留
      // （其它路径如 ContentUI/SptUiProbe 仍按 subDir 找得到它们）。
      int var2n = 0;
      ModFolder[] var2f = new ModFolder[var2.length];
      for (ModFolder f : var2) {
         String sub = f.subDir();
         if ("scripts".equals(sub) || "content/liquids".equals(sub)) continue;
         var2f[var2n++] = f;
      }
      final ModFolder[] var2s = java.util.Arrays.copyOf(var2f, var2n);
      if (var2s.length > 5) {
         TextField var3 = new TextField("");
         var3.setMessageText("搜索文件夹...");
         var1.add(var3).width(400.0F).padBottom(2.0F);
         var1.row();
         Table var4 = new Table();
         ScrollPane var5 = new ScrollPane(var4);
         var5.setScrollingDisabled(false, false);
         var1.add(var5).width(UIUtil.fitW(640.0F)).height(UIUtil.fitH(240.0F));
         var1.row();
         Runnable var6 = () -> {
            var4.clear();
            String var4x = var3.getText().trim().toLowerCase();

            for (ModFolder var8 : var2s) {
               if (var4x.isEmpty() || var8.name().toLowerCase().contains(var4x)) {
                  addFolderRow(var4, var8, var0);
                  var4.row();
               }
            }

            if (var4.getChildren().size == 0) {
               var4.add("（无匹配文件夹）").left().pad(6.0F);
            }
         };
         var3.changed(() -> var6.run());
         var6.run();
      } else {
         for (ModFolder var10 : var2s) {
            addFolderRow(var1, var10, var0);
            var1.row();
         }
      }

      B.button(var1, "← 返回列表", "Back to List", () -> {
         var0.hide();
         show();
      }, 150.0F, 52.0F).padTop(10.0F);
      var0.addCloseButton();
      var0.show();
   }

   /**
    * 12/3(20) 用户要求：新增「消息测试」页。弹药保存后的「更新至<显名>的<武器名>」等提示
    * 不再直接弹窗，统一记在这里；内容只在内存里，退出制作助手（{@link #show()}）就清空。
    */
   private static void showMessageTest() {
      BaseDialog var0 = new BaseDialog("消息测试");
      Table var1 = var0.cont;
      var1.defaults().pad(4.0F).left();
      List<String> var2 = MsgLog.list();
      if (var2.isEmpty()) {
         var1.add("（暂无消息）").left().pad(8.0F).row();
      } else {
         Table var3 = new Table();
         var3.top().left();
         for (String var6 : var2) {
            var3.add(var6).left().wrap().width(UIUtil.fitW(780.0F)).padBottom(3.0F).row();
         }
         ScrollPane var4 = new ScrollPane(var3);
         var4.setScrollingDisabled(true, false);
         var1.add(var4).width(UIUtil.fitW(820.0F)).height(UIUtil.fitH(360.0F)).row();
      }

      B.button(var1, "清空", "Clear", () -> {
         MsgLog.clear();
         var0.hide();
         showMessageTest();
      }, 110.0F, 46.0F).pad(6.0F);
      B.button(var1, "关闭", "Close", var0::hide, 110.0F, 46.0F).pad(6.0F);
      var0.show();
   }

   private static void addFolderRow(Table var0, ModFolder var1, BaseDialog var2) {
      Table var3 = var0.table().get();
      var3.add(var1.name()).left().width(210.0F).padRight(16.0F);
      if (var1.templates().length > 0 || var1.importLabel() != null) {
         B.button(var3, "管理内容", "Manage", () -> ContentUI.show(var1, selected), 145.0F, 48.0F).padRight(14.0F);
      }

      if (var1.sampleName() != null) {
         B.button(var3, "生成模板", "Generate", () -> {
            try {
               var1.createSample(ModManager.projectRoot(selected));
               // 自动附带动画贴图：传送带/钻头模板本来就存在（无需手动导入）
               java.nio.file.Path pr = ModManager.projectRoot(selected);
               for (ContentTemplate t : var1.templates()) {
                  AnimEditUI.ensureVanillaSprites(selected, var1.dir(pr).resolve(t.fileName()));
               }
               Vars.ui.showInfo("已生成模板 " + var1.subDir());
            } catch (Exception var2x) {
               Vars.ui.showInfo("失败: " + var2x);
            }
         }, 135.0F, 48.0F);
      }
   }

   private static void drawFxDialog() {
      BaseDialog var0 = new BaseDialog("图画制作");
      var0.cont.add("选择功能：").left().padBottom(8.0F);
      var0.cont.row();
      B.button(var0.cont, "画图（新建独立贴图画布）", "Draw", () -> {
         var0.hide();
         newCanvasDialog();
      }, 300.0F, 52.0F);
      var0.addCloseButton();
      var0.show();
   }

   private static void newCanvasDialog() {
      BaseDialog var0 = new BaseDialog("新建画布");
      var0.cont.add("贴图名（sprites/ 下文件名，如 myart）:").left().padBottom(4.0F);
      var0.cont.row();
      TextField var1 = new TextField("");
      var0.cont.add(var1).width(240.0F);
      var0.cont.row();
      B.button(var0.cont, "创建并打开画图", "Create & Draw", () -> {
         String var2 = var1.getText().trim();
         if (!var2.isEmpty()) {
            try {
               Path var3 = ModManager.projectRoot(selected).resolve("sprites");
               Files.createDirectories(var3);
               Path var4 = var3.resolve(var2 + ".png");
               if (!Files.exists(var4)) {
                  Pixmap var5 = new Pixmap(96, 96);
                  PixmapIO.writePng(new Fi(var4.toFile()), var5);
                  var5.dispose();
               }

               PaintUI.showGeneric(selected, var2, () -> {
               });
               var0.hide();
            } catch (Exception var6) {
               Vars.ui.showInfo("创建画布失败: " + var6);
            }
         }
      }, 260.0F, 52.0F).padTop(8.0F);
      var0.addCloseButton();
      var0.show();
   }
}
