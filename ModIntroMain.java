package newtest;

import arc.Core;
import arc.Events;
import arc.scene.ui.CheckBox;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.mod.Mod;
import mindustry.mod.Mods.LoadedMod;
import mindustry.mod.Mods.ModMeta;
import mindustry.ui.dialogs.BaseDialog;

/**
 * ModIntroMain —— 由「Mod 制作助手」在 modState.showIntro=true 时注入到生成 mod 的 main 类。
 *
 * 行为：
 *   ClientLoadEvent（主菜单加载完成）时，若本 mod 的 description 非空，
 *   且 Core.settings 未记录「该 mod@该版本 已见过简介」，则弹一个 BaseDialog 显示简介。
 *   对话框里带「下次不再显示」复选框；勾选后写 settings，同版本不再弹。
 *
 * 注意：本类会被打包进用户 mod 的 jar，必须自包含——只能依赖 arc/mindustry 标准库，
 * 不能引用 newtest 包下其他类（那些类不会一起被复制进用户 jar）。
 */
public class ModIntroMain extends Mod {

    public ModIntroMain() {
        Events.on(ClientLoadEvent.class, e -> {
            try {
                LoadedMod lm = Vars.mods.getMod(ModIntroMain.class);
                if (lm == null) return;
                ModMeta meta = lm.meta;
                String desc = meta.description;
                if (desc == null || desc.trim().isEmpty()) return;

                // 按 mod 名 + 版本记忆：版本号变了会重新弹一次（让用户看到更新说明）
                String seenKey = "mod-" + meta.name + "-introSeen-"
                    + (meta.version == null ? "0" : meta.version);
                if (Core.settings.getBool(seenKey, false)) return;

                String title = (meta.displayName != null && !meta.displayName.isEmpty())
                    ? meta.displayName : meta.name;

                BaseDialog d = new BaseDialog(title);
                d.cont.add(desc).width(420f).wrap().pad(8f);
                d.cont.row();
                CheckBox noAgain = new CheckBox("下次不再显示");
                d.cont.add(noAgain).padTop(6f);
                d.cont.row();

                d.buttons.defaults().size(200f, 60f);
                d.buttons.button("知道了", () -> {
                    if (noAgain.isChecked()) {
                        Core.settings.put(seenKey, true);
                    }
                    d.hide();
                });
                d.show();
            } catch (Throwable ignored) {
                // 简介弹窗失败不影响 mod 正常加载
            }
        });
    }

    /** 11/12：内容解析前注册桥几何修正（反射调用，保持本类自包含）。 */
    @Override
    public void loadContent() {
        try {
            Class.forName("newtest.BridgeGeometry").getMethod("install").invoke(null);
        } catch (Throwable ignored) {
        }
    }
}
