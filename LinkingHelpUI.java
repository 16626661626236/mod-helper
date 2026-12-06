package newtest;

import arc.scene.ui.ScrollPane;
import arc.scene.ui.layout.Table;
import mindustry.ui.dialogs.BaseDialog;

public class LinkingHelpUI {
   public static void show() {
      BaseDialog var0 = new BaseDialog("贴图 / 音频 与内容连接");
      var0.cont.add("让导入的贴图、声音被内容引用的规则：").left().padBottom(8.0F);
      var0.cont.row();
      Table var1 = new Table();
      add(var1, "[#ffd580]一、贴图（sprites 目录，按内容的 name 自动引用）[]");
      add(var1, "• 方块/墙/炮塔：sprites/blocks/<name>.png");
      add(var1, "  大墙多层：<name>-full / -edge / -bottom / -top .png");
      add(var1, "  炮塔发热：<name>-heat.png；后座：<name>-recoil.png");
      add(var1, "• 地面/飞行单位：sprites/units/<name>.png");
      add(var1, "  腿：<name>-leg.png；武器：<name>-gun.png；引擎：<name>-engine.png");
      add(var1, "  飞行喷射：<name>-jet.png；光束：<name>-beam.png；机械尾：<name>-tail.png");
      add(var1, "• 物品：sprites/items/<name>.png");
      add(var1, "• 液体：sprites/liquids/<name>.png");
      add(var1, "• 覆盖原版：sprites-override/ 下放与原版相同路径的 png");
      add(var1, "[#ffd580]二、音频（sounds，引用）[]");
      add(var1, "• 炮塔/方块射击音：json 里加 \"shootSound\": \"shoot\"（用原版音效名）");
      add(var1, "• 自定义音频：把 .ogg 放进 sounds/ 目录，json 写 \"shootSound\": \"你的名字\"");
      add(var1, "• 常用原版音效：shoot / shootBig / pew / none / drill / place / breakBlock / craft");
      add(var1, "[#ffd580]三、动画（让贴图动起来）[]");
      add(var1, "• 帧动画：贴图命名为 <名>-1.png、<名>-2.png…<名>-N.png，json 加 \"frames\": N → 循环播放");
      add(var1, "• 旋转动画：json 加 \"rotate\": true → 贴图随方向旋转（传送带/炮塔底座）");
      add(var1, "• 贴图变体：json 加 \"variants\": N + 贴图 <名>-1/-2/-3.png → 同种方块随机换皮");
      add(var1, "• 炮塔发热：<名>-heat.png（开火变红）；单位部件 -leg(腿摆动)/-gun(后座)/-engine(喷射) 自动动");
      add(var1, "[#ffd580]四、使用步骤[]");
      add(var1, "1. 先在 content/blocks 等生成内容，记下它的 name");
      add(var1, "2. 到 sprites 的“管理内容”导入图片，文件名改成 <name>.png 放到对应子目录");
      add(var1, "3. 到方块/单位 json 里填 shootSound 等字段，自定义音频 .ogg 放 sounds/");
      add(var1, "4. 打包到 mods 目录 → 游戏导入模组 → 重开生效");
      add(var1, "[#ffd580]五、举个例子[]");
      add(var1, "例1·给“我的墙”配图：在 content/blocks 生成时名字输入 mywall → 得到 mywall.json");
      add(var1, "  再把墙的图片改成 mywall.png，放进 sprites/blocks/ → 游戏里就是它的贴图");
      add(var1, "例2·给单位配图：单位名输入 unitX → 放 sprites/units/unitX.png、unitX-leg.png(腿)、unitX-gun.png(武器)");
      add(var1, "例3·给炮塔配射击音：在 turret.json 里把 \"shootSound\" 填 \"shoot\"（用原版声）");
      add(var1, "  想自配音效：把 boom.ogg 放进 sounds/，再把 \"shootSound\" 填 \"boom\"");
      add(var1, "例4·覆盖原版贴图：把和原版同名同路径的 png 放进 sprites-override/，如 blocks/conveyor.png 覆盖传送带");
      ScrollPane var2 = new ScrollPane(var1);
      var2.setScrollingDisabled(false, false);
      var0.cont.add(var2).width(UIUtil.fitW(560.0F)).height(UIUtil.fitH(420.0F));
      var0.addCloseButton();
      var0.show();
   }

   private static void add(Table var0, String var1) {
      var0.add(var1).left().width(540.0F).wrap().padBottom(4.0F);
      var0.row();
   }
}
