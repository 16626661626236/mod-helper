package newtest;

public class ModState {
   public String name = "myMod";
   public String displayName = "myMod";
   public String author = "me";
   public String main = "";
   public String description = "";
   public String version = "1.0";
   public String minGameVersion = "160.5";
   public boolean prefixName = false;
   // 11/1：是否在进入游戏（ClientLoadEvent）后弹出 description 简介弹窗。
   // true 时打包自动注入 newtest.ModIntroMain 并写 mod.hjson main；false 保持纯内容 mod。
   public boolean showIntro = false;
   /** 工具侧视图状态（存 mods.json，不进单位 json、不影响进游戏表现）：
    *  腿贴图预览的上下位移，格式 "单位名=像素;单位名=像素"（11/24 用户：拖到的位置要能保存）。 */
   public String legView = "";
   /** 单腿预览「贴图按段长缩放（正好铺满）」玩家选项（工具态，存 mods.json；默认勾上）。 */
   public boolean legTexScale = true;

   public String prefixed(String var1) {
      if (var1 == null) {
         return null;
      }
      if (!this.prefixName || this.name == null || this.name.isEmpty()) {
         return var1;
      }
      // 11/25 修「重命名一次就双前缀」：doRename 用 prefixed(输入框文本) 拼新文件名，而重命名对话框的默认值
      //   正是已经带前缀的旧名 —— 直接点确定就会拼成 111111111-111111111-xxx。这里对已带前缀的名字原样返回。
      String var2 = this.name + "-";
      return var1.startsWith(var2) ? var1 : var2 + var1;
   }
}
