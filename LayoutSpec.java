package newtest;

import java.util.ArrayList;
import java.util.List;

public class LayoutSpec {
   public static List<LayoutSpec.Row> rows() {
      ArrayList var0 = new ArrayList();
      var0.add(new LayoutSpec.Row("贴图音频", "主体贴图行(renderMainTex)", 608, 820, "64(预览)+8+110(字段名)+6+150(名字)+6+110(导入原版)+4+80(导入)+4+66(编辑)"));
      var0.add(new LayoutSpec.Row("贴图音频", "钻头后缀行(每行2项)", 576, 820, "2×(40(预览)+8+230(文字)+10(padRight))"));
      var0.add(new LayoutSpec.Row("贴图音频", "钻头按钮行", 660, 820, "230(拼全按钮)+10(padRight)+420(当前参数文字)"));
      var0.add(new LayoutSpec.Row("贴图音频", "钻头说明文字", 700, 820, "wrap().width(700)"));
      var0.add(new LayoutSpec.Row("贴图音频", "炮塔部件行(renderParts)", 590, 820, "部件按钮组估算上限(历史值,多部件自动滚动)"));
      var0.add(new LayoutSpec.Row("参数编辑", "加成按钮行(护盾/治愈/加速)", 288, 620, "3×(90+6(padRight))"));
      var0.add(new LayoutSpec.Row("参数编辑", "加成参数行", 502, 620, "150(适用类型)+6+220(字段名)+6+120(输入框)"));
      var0.add(new LayoutSpec.Row("参数编辑", "加成说明文字", 620, 620, "wrap().width(fitW(620))"));
      var0.add(new LayoutSpec.Row("参数编辑", "液体按钮行1(水/真菌水/石油)", 483, 620, "3×(155+6(padRight))"));
      var0.add(new LayoutSpec.Row("参数编辑", "液体按钮行2(冷却液/熔渣)", 322, 620, "2×(155+6(padRight))"));
      var0.add(new LayoutSpec.Row("积木编辑器", "事件行", 570, 680, "100(标签)+220(监听对象输入框)+150+10(添加/更换)+90(移除)"));
      var0.add(new LayoutSpec.Row("积木编辑器", "豁免行", 240, 680, "CheckBox(约170)+8+说明文字(lightGray,wrap)"));
      var0.add(new LayoutSpec.Row("积木编辑器", "条件/动作行", 590, 680, "130(名字)+8+220(参数)+6+3×70(上移/下移/删除)+padding"));
      var0.add(new LayoutSpec.Row("武器编辑器", "目标条行1(箭头目标4按钮)", 296, 300, "40(标签'目标:')+4×(62+2(padRight))"));
      var0.add(new LayoutSpec.Row("武器编辑器", "目标条行2(圆环旋转+角度)", 206, 300, "112(⟳旋转)+6+30(角°标签)+4+48(角度输入)+4(padRight)"));
      var0.add(new LayoutSpec.Row("武器编辑器", "目标条行3(应用变换+隐藏箭头)", 194, 300, "96(应用变换)+8(padLeft)+~90(隐藏箭头CheckBox)"));
      var0.add(new LayoutSpec.Row("画图编辑器", "图层管理行(缩略图+等级+4按钮)", 550, 620, "34(预览)+6+130(名字)+6+40(等级)+56(输入)+8+4×62(上移/下移/删除/变换)+padding"));
      // 11/13：方块页模板区由 3 列（战斗/经济/环境）变 4 列（战斗/经济1/经济2/环境）
      // 列宽 = 210(按钮) + 2×4(pad) = 218，4 列 872；滚动区宽随之放宽到 880（ContentUI.show）。
      var0.add(new LayoutSpec.Row("内容库方块页", "模板列 4 列(战斗/经济1/经济2/环境)", 872, 880, "4×(210(模板按钮)+2×4(pad)) ≤ 滚动区宽 880"));
      return var0;
   }

   public static List<String> verifyAll() {
      ArrayList var0 = new ArrayList();

      for (LayoutSpec.Row var2 : rows()) {
         if (var2.est > var2.limit) {
            var0.add(var2.ui + "/" + var2.desc + ": 估算 " + var2.est + " > 上限 " + var2.limit + "（" + var2.basis + "）");
         }
      }

      return var0;
   }

   public static class Row {
      public final String ui;
      public final String desc;
      public final String basis;
      public final int est;
      public final int limit;

      public Row(String var1, String var2, int var3, int var4, String var5) {
         this.ui = var1;
         this.desc = var2;
         this.est = var3;
         this.limit = var4;
         this.basis = var5;
      }
   }
}
