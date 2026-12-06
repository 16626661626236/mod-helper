package newtest;

import arc.scene.ui.Image;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.CheckBox;
import arc.scene.ui.layout.Table;
import arc.scene.style.TextureRegionDrawable;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.files.Fi;
import mindustry.ui.dialogs.BaseDialog;

import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

public class HjsonEditorUI {
   // 11/1 mod 图标：游戏只认工程根目录 icon.png（Mods 加载图标：root.child("icon.png") → 回退 preview.png），
   // mod.hjson 里没有任何图标字段，所以这里直接把 png 复制为 <工程>/icon.png，不写 hjson。
   public static void show(ModState var0, Runnable var1) {
      BaseDialog var2 = new BaseDialog("编辑 mod 简介 - " + var0.name);
      Table var3 = var2.cont;
      var3.defaults().pad(3.0F);
      TextField var4 = field(var3, "工程名(name)", var0.name);
      var3.row();
      TextField var5 = field(var3, "显示名(displayName)", var0.displayName);
      var3.row();
      TextField var6 = field(var3, "作者(author)", var0.author);
      var3.row();
      TextField var7 = field(var3, "版本号(version)", var0.version);
      var3.row();
      TextField var8 = field(var3, "入口类(main)", var0.main);
      var3.row();
      TextField var9 = field(var3, "最低游戏版本", var0.minGameVersion);
      var3.row();
      TextField var10 = field(var3, "描述(description)", var0.description);
      var3.row();
      // 11/1：简介弹窗开关。勾选后打包自动注入 ModIntroMain，进入游戏弹 description；
      // 游玩时弹窗内可勾"下次不再显示"按版本记忆。
      CheckBox introCheck = new CheckBox("开始游戏后弹出简介弹窗");
      introCheck.setChecked(var0.showIntro);
      var3.add(introCheck).left().padBottom(4.0F).colspan(2);
      var3.row();
      // mod图标：预览 + 选择图片（写 <工程>/icon.png）+ 清除
      Table iconRow = new Table();
      iconRow.add("mod图标(icon.png)").left().width(190.0F);
      final Image[] iconPrev = {new Image()};
      iconRow.add(iconPrev[0]).size(40.0F).padRight(6.0F);
      TextButton pickBtn = new TextButton("选择图片");
      pickBtn.clicked(() -> FilePick.pickFile("选择 mod 图标（正方形 png）", new String[]{"*.png"}, "PNG 图片", srcPath -> {
         if (srcPath == null || srcPath.trim().isEmpty()) return;
         try {
            Path root = ModManager.projectRoot(var0);
            Files.createDirectories(root);
            Files.copy(Paths.get(srcPath), root.resolve("icon.png"), StandardCopyOption.REPLACE_EXISTING);
            refreshIconPreview(iconPrev[0], root);
         } catch (Exception ignored) {
         }
      }));
      iconRow.add(pickBtn).padRight(6.0F);
      TextButton delBtn = new TextButton("清除");
      delBtn.clicked(() -> {
         try {
            Path root = ModManager.projectRoot(var0);
            Files.deleteIfExists(root.resolve("icon.png"));
            refreshIconPreview(iconPrev[0], root);
         } catch (Exception ignored) {
         }
      });
      iconRow.add(delBtn);
      var3.add(iconRow).left().colspan(2);
      refreshIconPreview(iconPrev[0], ModManager.projectRoot(var0));
      var3.row();
      B.button(var3, "保存", "Save", () -> saveValues(var0, introCheck, var4, var5, var6, var7, var8, var9, var10), 100.0F, 48.0F).padTop(10.0F);
      var3.row();
      B.button(var3, "保存并返回", "Save & Back", () -> {
         saveValues(var0, introCheck, var4, var5, var6, var7, var8, var9, var10);
         var2.hide();
         if (var1 != null) {
            var1.run();
         }
      }, 155.0F, 48.0F).padTop(8.0F);
      B.button(var3, "返回", "Back", () -> confirmExit(var2, var0, introCheck, var1, var4, var5, var6, var7, var8, var9, var10), 95.0F, 48.0F)
         .padTop(8.0F);
      var2.show();
   }

   private static Texture iconPrevTex; // 预览纹理缓存：换图/重开时释放上一张，避免每次刷新泄漏

   private static void refreshIconPreview(Image prev, Path root) {
      prev.setDrawable((TextureRegionDrawable) null); // 先断开引用再释放旧纹理，否则渲染旧 drawable 会崩
      if (iconPrevTex != null) {
         iconPrevTex.dispose();
         iconPrevTex = null;
      }
      try {
         // 游戏读图标的顺序：icon.png 优先 → 回退 preview.png（Mods.loadIcon），
         // 编辑器预览也按同样顺序，避免"游戏能显示但预览框空白"的错觉。
         Path p = root.resolve("icon.png");
         if (!Files.exists(p)) {
            p = root.resolve("preview.png");
         }
         if (Files.exists(p)) {
            Texture t = new Texture(new Fi(p.toString()));
            iconPrevTex = t;
            prev.setDrawable(new TextureRegionDrawable(new TextureRegion(t)));
            prev.setColor(1, 1, 1, 1);
            return;
         }
      } catch (Exception ignored) {
      }
      prev.setColor(1, 1, 1, 0.4f);
   }

   private static void saveValues(
      ModState var0,
      CheckBox introCheck,
      TextField var1,
      TextField var2,
      TextField var3,
      TextField var4,
      TextField var5,
      TextField var6,
      TextField var7
   ) {
      var0.name = var1.getText().trim();
      var0.displayName = var2.getText().trim();
      var0.author = var3.getText().trim();
      var0.version = var4.getText().trim();
      var0.main = var5.getText().trim();
      var0.minGameVersion = var6.getText().trim();
      var0.description = var7.getText().trim();
      var0.showIntro = introCheck.isChecked();
      ModManager.save();

      try {
         ModMaker.generateSkeleton(var0);
      } catch (Exception var12) {
      }
   }

   private static void confirmExit(BaseDialog var0, ModState var1, CheckBox introCheck, Runnable var2, TextField... var4) {
      BaseDialog var5 = new BaseDialog("是否保存修改?");
      var5.cont.add("返回前是否保存本次修改?").pad(8.0F);
      var5.cont.row();
      B.button(var5.cont, "保存并返回", "Save & Back", () -> {
         if (var4.length >= 7) {
            saveValues(var1, introCheck, var4[0], var4[1], var4[2], var4[3], var4[4], var4[5], var4[6]);
         }

         var5.hide();
         var0.hide();
         if (var2 != null) {
            var2.run();
         }
      }, 145.0F, 48.0F).pad(8.0F);
      B.button(var5.cont, "不保存返回", "Discard", () -> {
         var5.hide();
         var0.hide();
      }, 145.0F, 48.0F).pad(8.0F);
      var5.cont.row();
      B.button(var5.cont, "取消", "Cancel", () -> var5.hide(), 100.0F, 48.0F).pad(8.0F);
      var5.show();
   }

   private static TextField field(Table var0, String var1, String var2) {
      var0.add(var1).left().width(190.0F);
      TextField var3 = new TextField(var2);
      var0.add(var3).width(220.0F);
      return var3;
   }
}
