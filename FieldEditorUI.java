package newtest;

import arc.graphics.Color;
import arc.math.Mathf;
import arc.scene.event.ClickListener;
import arc.scene.event.InputEvent;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.ui.Styles;
import mindustry.ui.dialogs.BaseDialog;

import java.util.function.Consumer;

/**
 * 场域编辑器（方块页与武器页共用）。
 * - 多场：+ / 删除；每场独立形状、半径、旋转、XY 偏移、盾/愈/速/态参数；
 * - 收起：占空间大，默认折叠，只在标题行显示场数量/最大半径；
 * - 选中：点主预览场域中心点选中，不新增按钮；选中后复用画布已有箭头/旋转手柄调整。
 * - 预览不在这里画：由主预览画布上的 FieldOverlay 叠加。
 */
public class FieldEditorUI {

    public interface Model {
        Seq<FieldSpec> specs();
        boolean enabled();
        void enabled(boolean v);
        void changed();
        float defaultRadiusTiles();
        /** 0=方块 1=单位；新建场时治愈/加速默认作用对象跟随内容类型。 */
        default int defaultTarget() {
            return 0;
        }
        /** 场域是否叠在主预览画布上（方块页 true；单位页没有场域叠加层，提示文案随之改写）。 */
        default boolean previewsOnCanvas() {
            return true;
        }
        /** 选中/取消场时同步清掉图层或武器贴图的独立选中，保证全局只有一套选中状态。 */
        default void fieldSelected(int index) {
        }
    }

    public final Table table = new Table();
    private final Model model;
    private boolean collapsed = true;
    public int selectedIndex = -1;

    public FieldEditorUI(Model model) {
        this.model = model;
        table.left();
        rebuild();
    }

    public void reload() {
        rebuild();
    }

    public void changed() {
        model.changed();
    }

    /** 唯一入口：选中/取消某个场，并同步清掉图层/武器贴图的独立选中。 */
    public void select(int index) {
        selectedIndex = index;
        model.fieldSelected(index);
        rebuild();
    }

    public void setCollapsed(boolean v) {
        collapsed = v;
        rebuild();
    }

    private void rebuild() {
        table.clearChildren();
        table.left();

        Seq<FieldSpec> specs = model.specs();
        if (specs == null) {
            specs = new Seq<>();
            // Model 的实现必须返回稳定引用；null 只用于防御，不写回。
        }
        final Seq<FieldSpec> addTarget = specs;
        if (specs.size == 0) selectedIndex = -1;
        if (selectedIndex >= specs.size) selectedIndex = -1;
        if (selectedIndex < -1) selectedIndex = -1;

        Table head = new Table();
        head.left();
        head.add("[gold]场域 Field[]").left().padRight(8f);

        TextButton on = new TextButton("总开关  " + (model.enabled() ? "开" : "关"), Styles.flatBordert);
        on.getLabel().setColor(model.enabled() ? ContentPreviewUI.PV_GOLD : ContentPreviewUI.PV_GRAY);
        on.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                model.enabled(!model.enabled());
                model.changed();
                rebuild();
            }
        });
        head.add(on).width(100f).height(30f).padRight(4f);

        TextButton fold = new TextButton(collapsed ? "展开编辑" : "收起", Styles.flatBordert);
        fold.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                collapsed = !collapsed;
                rebuild();
            }
        });
        head.add(fold).width(78f).height(30f).padRight(4f);

        TextButton add = new TextButton("+ 场", Styles.flatBordert);
        add.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                addTarget.add(FieldSpec.defaults(model.defaultRadiusTiles(), model.defaultTarget()));
                collapsed = false;
                model.changed();
                select(addTarget.size - 1);
            }
        });
        head.add(add).width(58f).height(30f);
        // 说明一律收进「?」帮助弹窗：界面上只留短标题 + 控件，避免长文字把整页撑宽（页面变宽后主预览会被挤偏）
        head.add(helpButton()).width(26f).height(30f).padLeft(4f);

        if (collapsed) {
            float maxR = 0f;
            for (FieldSpec f : specs) if (f != null) maxR = Math.max(maxR, f.radius);
            Label sum = new Label(specs.size + " 个场 · 最大半径 " + fmt(maxR / FieldSpec.TILE) + " 格",
                Styles.defaultLabel);
            sum.setColor(Color.lightGray);
            head.add(sum).left().padLeft(8f);
        }

        table.add(head).left().growX();
        table.row();

        if (!collapsed) {
            if (specs.size == 0) {
                Label empty = new Label("还没有场，点「+ 场」", Styles.defaultLabel);
                empty.setColor(Color.lightGray);
                table.add(empty).left().padTop(3f);
                table.row();
            } else {
                table.add(selectionStatus(specs)).left().growX().padTop(3f);
                table.row();
            }

            for (int i = 0; i < specs.size; i++) {
                FieldSpec spec = specs.get(i);
                if (spec == null) continue;
                card(spec, i);
            }
        }
    }

    private Table selectionStatus(Seq<FieldSpec> specs) {
        Table bar = new Table();
        bar.left();
        if (selectedIndex < 0 || selectedIndex >= specs.size) {
            Label hint = new Label("[lightgray]点「选中」或中心圆点选场[]", Styles.defaultLabel);
            bar.add(hint).left();
            return bar;
        }
        FieldSpec sel = specs.get(selectedIndex);

        Label title = new Label("已选中 #" + (selectedIndex + 1), Styles.defaultLabel);
        title.setColor(ContentPreviewUI.PV_GOLD);
        bar.add(title).left().padRight(6f);

        Label now = new Label("偏移 " + fmt(sel.offsetX / FieldSpec.TILE) + "," + fmt(sel.offsetY / FieldSpec.TILE)
            + " 格 ｜ 旋转 " + fmt(sel.rotation) + "°", Styles.defaultLabel);
        now.setColor(Color.lightGray);
        bar.add(now).left();
        return bar;
    }

    private void card(FieldSpec spec, int index) {
        Table card = new Table();
        card.left();
        card.setBackground(null);

        Table r1 = new Table();
        r1.left();
        Label dot = new Label("●", Styles.defaultLabel);
        dot.setColor(FieldSpec.effectColor(spec.shield, spec.heal, spec.speed, spec.status));
        r1.add(dot).left().padRight(1f);
        r1.add("#" + (index + 1)).left().width(28f).padRight(4f);

        TextButton select = new TextButton(selectedIndex == index ? "已选" : "选中", Styles.flatBordert);
        select.getLabel().setColor(selectedIndex == index ? ContentPreviewUI.PV_GOLD : Color.lightGray);
        select.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                if (selectedIndex == index) {
                    select(-1);
                } else {
                    select(index);
                }
            }
        });
        r1.add(select).width(50f).height(28f).padRight(3f);

        String[] shapeNames = {"圆", "多边", "方"};
        for (int s = 0; s < 3; s++) {
            final int si = s;
            TextButton b = new TextButton(shapeNames[s], Styles.flatBordert);
            b.getLabel().setColor(spec.shape == s ? ContentPreviewUI.PV_GOLD : ContentPreviewUI.PV_GRAY);
            b.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent e, float x, float y) {
                    spec.shape = si;
                    model.changed();
                    rebuild();
                }
            });
            r1.add(b).width(42f).height(28f).padRight(2f);
        }

        // 复制/粘贴场域参数：把一个场的全部参数（形状/边数/半径/旋转/偏移/盾愈速态）带到另一个场。
        // 两页共用同一编辑器 → 单位场与加成方块场都能用（场与场之间、页面与页面之间互抄）。
        TextButton copyB = new TextButton("复制", Styles.flatBordert);
        copyB.getLabel().setColor(Color.sky);
        copyB.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                copiedSpec = spec.encode();
                Vars.ui.showInfoToast("已复制第 " + (index + 1) + " 个场的参数", 2.0F);
            }
        });
        r1.add(copyB).width(50f).height(28f).padRight(2f);

        TextButton pasteB = new TextButton("粘贴", Styles.flatBordert);
        pasteB.getLabel().setColor(copiedSpec == null ? ContentPreviewUI.PV_GRAY : Color.sky);
        pasteB.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                if (copiedSpec == null) {
                    Vars.ui.showInfoToast("先点某个场的「复制」，再点这里粘贴", 2.5F);
                    return;
                }
                FieldSpec src = FieldSpec.parse(copiedSpec);
                if (src == null) {
                    Vars.ui.showInfoToast("复制内容解析失败，请重新复制", 2.5F);
                    return;
                }
                copyInto(spec, src);
                model.changed();
                rebuild();
                Vars.ui.showInfoToast("已粘贴到第 " + (index + 1) + " 个场", 2.0F);
            }
        });
        r1.add(pasteB).width(50f).height(28f).padRight(2f);

        TextButton del = new TextButton("删", Styles.flatBordert);        del.getLabel().setColor(new Color(1f, 0.55f, 0.55f, 1f));
        del.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                Vars.ui.showConfirm("删除场域", "确定删除第 " + (index + 1) + " 个场？", () -> {
                    model.specs().remove(spec, true);
                    model.changed();
                    rebuild();
                });
            }
        });
        r1.add(del).width(44f).height(28f);
        card.add(r1).left().growX();
        card.row();

        Table r2 = new Table();
        r2.left();
        r2.add("边数").left().padRight(2f).color(Color.lightGray);
        TextField sideF = intField(String.valueOf(spec.sides), "3-12", 40f, v -> {
            spec.sides = FieldSpec.clampSides(v);
            model.changed();
        });
        sideF.setDisabled(spec.shape != 1);
        if (spec.shape != 1) sideF.setMessageText("仅多边形");
        r2.add(sideF).width(40f).height(28f).padRight(3f);

        r2.add("半径(格)").left().padRight(2f).color(Color.lightGray);
        r2.add(numField(fmt(spec.radius / FieldSpec.TILE), "如13.75", 56f, 0.5f, 80f,
            v -> spec.radius = v * FieldSpec.TILE)).width(56f).height(28f).padRight(3f);

        r2.add("旋转°").left().padRight(2f).color(Color.lightGray);
        TextField rotF = numField(fmt(spec.rotation), "0", 46f, -360f, 360f, v -> spec.rotation = v);
        rotF.setDisabled(spec.shape == 0);
        if (spec.shape == 0) rotF.setMessageText("圆形无方向");
        r2.add(rotF).width(46f).height(28f).padRight(3f);

        r2.add("X偏移(格)").left().padRight(2f).color(Color.lightGray);
        r2.add(numField(fmt(spec.offsetX / FieldSpec.TILE), "0", 52f, -64f, 64f,
            v -> spec.offsetX = v * FieldSpec.TILE)).width(52f).height(28f).padRight(3f);

        r2.add("Y偏移(格)").left().padRight(2f).color(Color.lightGray);
        r2.add(numField(fmt(spec.offsetY / FieldSpec.TILE), "0", 52f, -64f, 64f,
            v -> spec.offsetY = v * FieldSpec.TILE)).width(52f).height(28f);
        card.add(r2).left().growX();
        card.row();

        // 这四行只按内容宽度排布（不加 growX）：否则 arc 会把多余宽度平摊到各列，
        // 控件之间被拉开空隙（用户 11/21 截图：盾和波浪线两个按钮隔了一整行）。
        // 每个输入框的格子都显式给 width：TextField 的 prefWidth 远大于设定宽度，只设 f.setWidth 不设格子会把整行撑开。
        card.add(effectShield(spec)).left().padTop(2f);
        card.row();
        card.add(effectHeal(spec)).left().padTop(1f);
        card.row();
        card.add(effectSpeed(spec)).left().padTop(1f);
        card.row();
        card.add(effectStatus(spec)).left().padTop(1f);
        card.row();
        card.add().height(3f);
        card.row();

        table.add(card).left().growX().padTop(4f).padBottom(1f);
        table.row();
    }

    private Table effectShield(FieldSpec spec) {
        Table row = new Table();
        row.left();
        row.add(toggle("盾", spec.shield, v -> spec.shield = v)).width(62f).height(30f).padRight(3f);
        // 护盾外形：开=每条直边弯成波浪线（顶点不动、形状不变），关=直边折线；详细参数见「?」帮助。
        // 11/20 用户口径：这个开关常驻（盾关时也必须看得见）；11/21 用户口径：按钮文字只留「波浪线」。
        row.add(toggle("波浪线", spec.shieldCurve, v -> spec.shieldCurve = v)).width(88f).height(30f);
        if (spec.shield) {
            row.add("盾值").left().padLeft(4f).padRight(2f).color(Color.lightGray);
            row.add(numField(fmt(spec.shieldHealth), "如700", 64f, 1f, 100000f,
                v -> spec.shieldHealth = v)).width(64f).height(28f);
        }
        return row;
    }

    private Table effectHeal(FieldSpec spec) {
        Table row = new Table();
        row.left();
        row.add(toggle("愈", spec.heal, v -> spec.heal = v)).width(62f).height(30f).padRight(3f);
        if (spec.heal) {
            row.add("每秒%").left().padRight(2f).color(Color.lightGray);
            row.add(numField(fmt(spec.healPercent), "如3", 48f, 0f, 100f,
                v -> spec.healPercent = v)).width(48f).height(28f).padRight(4f);
            // 治愈血量：固定 HP/秒，与上面百分比叠加（最大生命×% + 这个数）。
            row.add("血量").left().padRight(2f).color(Color.lightGray);
            row.add(numField(fmt(spec.healAmount), "如20/秒", 64f, 0f, 10000f,
                v -> spec.healAmount = v)).width(64f).height(28f).padRight(4f);
            row.add("目标").left().padRight(2f).color(Color.lightGray);
            targetButtons(row, spec, false);
        }
        return row;
    }

    private Table effectSpeed(FieldSpec spec) {
        Table row = new Table();
        row.left();
        row.add(toggle("速", spec.speed, v -> spec.speed = v)).width(62f).height(30f).padRight(3f);
        if (spec.speed) {
            row.add("倍率").left().padRight(2f).color(Color.lightGray);
            row.add(numField(fmt(spec.speedBoost), "1.5=+50%", 52f, 0.1f, 10f,
                v -> spec.speedBoost = v)).width(52f).height(28f).padRight(4f);
            row.add("目标").left().padRight(2f).color(Color.lightGray);
            targetButtons(row, spec, true);
        }
        return row;
    }

    private Table effectStatus(FieldSpec spec) {
        Table row = new Table();
        row.left();
        row.add(toggle("态", spec.status, v -> spec.status = v)).width(62f).height(30f).padRight(3f);
        if (!spec.status) {
            return row;
        }
        row.add("状态名").left().padRight(2f).color(Color.lightGray);
        TextField name = new TextField(spec.statusName == null ? "" : spec.statusName);
        name.setMaxLength(40);
        name.setMessageText("如 burning / slow");
        name.changed(() -> {
            spec.statusName = name.getText().trim();
            model.changed();
        });
        row.add(name).width(140f).height(28f).padRight(4f);

        row.add("秒").left().padRight(2f).color(Color.lightGray);
        row.add(numField(fmt(spec.statusDuration), "如5", 44f, 0f, 120f,
            v -> spec.statusDuration = v)).width(44f).height(28f).padRight(4f);

        row.add("对象").left().padRight(2f).color(Color.lightGray);
        String[] targetNames = {"敌方", "友方", "全部"};
        TextButton[] targetBtns = new TextButton[3];
        for (int t = 0; t < 3; t++) {
            final int ti = t;
            TextButton b = new TextButton(targetNames[t], Styles.flatBordert);
            b.getLabel().setColor(spec.statusTarget == t ? ContentPreviewUI.PV_GOLD : ContentPreviewUI.PV_GRAY);
            b.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent e, float x, float y) {
                    spec.statusTarget = ti;
                    for (int k = 0; k < 3; k++) {
                        targetBtns[k].getLabel().setColor(k == ti ? ContentPreviewUI.PV_GOLD : ContentPreviewUI.PV_GRAY);
                    }
                    model.changed();
                }
            });
            targetBtns[t] = b;
            row.add(b).width(46f).height(28f).padRight(2f);
        }
        return row;
    }

    /** 治愈/加速目标：方块 / 单位 / 全部（不互斥，选“全部”两者都生效）。 */
    private void targetButtons(Table row, FieldSpec spec, boolean speed) {
        String[] names = {"方块", "单位", "全部"};
        TextButton[] btns = new TextButton[3];
        int current = speed ? spec.speedTarget : spec.healTarget;
        for (int t = 0; t < 3; t++) {
            final int ti = t;
            TextButton b = new TextButton(names[t], Styles.flatBordert);
            b.getLabel().setColor(current == t ? ContentPreviewUI.PV_GOLD : ContentPreviewUI.PV_GRAY);
            b.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent e, float x, float y) {
                    if (speed) spec.speedTarget = ti; else spec.healTarget = ti;
                    for (int k = 0; k < 3; k++) {
                        btns[k].getLabel().setColor(k == ti ? ContentPreviewUI.PV_GOLD : ContentPreviewUI.PV_GRAY);
                    }
                    model.changed();
                }
            });
            btns[t] = b;
            row.add(b).width(46f).height(28f).padRight(2f);
        }
    }

    /** 场域说明统一收进这里：界面上不再铺任何说明文字（长文字会把整页撑宽 ⇒ 主预览被挤偏）。 */
    private TextButton helpButton() {
        TextButton b = new TextButton("?", Styles.flatBordert);
        b.getLabel().setColor(Color.lightGray);
        b.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                showFieldHelp();
            }
        });
        return b;
    }

    private void showFieldHelp() {
        BaseDialog d = new BaseDialog("场域说明");
        Table inner = new Table();
        inner.defaults().pad(2f).left();
        String[] lines = new String[]{
            "[gold]基本[]",
            "预览直接叠在主预览贴图上；1 格 = 8 像素；半径 / X 偏移 / Y 偏移 / 旋转只对选中的场生效。",
            model.previewsOnCanvas()
                ? "选中：点场卡片「选中」或主预览里场域中心的圆点，再用画布已有的箭头移动、圆弧手柄旋转；再点一次「已选」或同一个中心点就取消，箭头回到贴图层。"
                : "选中：点场卡片「选中」；单位页不叠场域预览，X/Y 偏移与旋转直接在下方的输入框里改，数值生效。",
            "一个场只有一条轮廓：有盾时画盾壳，没有盾时画其它效果的轮廓；盾 / 愈 / 速 / 态全关的空场不画轮廓。",
            "复制 / 粘贴：把一个场的全部参数（形状 / 边数 / 半径 / 旋转 / 偏移 / 盾愈速态）带到另一个场，跨页面也能用；删 = 移除该场。",
            "",
            "[gold]盾[]",
            "按盾值独立吸收子弹（可吸收的弹丸才吃盾），盾值被打空进入冷却、冷却结束再恢复。",
            "波浪线：把每条直边弯成波浪线 —— 顶点不动、形状不变（圆仍是圆、正多边形仍是正多边形），参数与要塞护盾同一套：振幅 1 世界像素 = 1/8 格，波长 2π×3 ≈ 18.85 世界像素 ≈ 2.36 格。关 = 直边折线。画布预览与游戏内用同一条实现。",
            "",
            "[gold]愈 / 速[]",
            "愈：按「每秒 %」×目标最大生命 再加「血量」固定值回血，两项叠加。",
            "速：倍率 1.5 = +50%。",
            "目标：方块页默认治疗 / 加速方块，单位页默认治疗 / 加速单位，可改成方块 / 单位 / 全部（选「全部」两者都生效）。",
            "",
            "[gold]态[]",
            "对场内目标施加状态效果：状态名填原版状态或本 Mod 已编辑的状态（如 burning / slow），秒 = 持续时间，对象 = 敌方 / 友方 / 全部。"
        };
        for (String s : lines) {
            inner.add(s).left().wrap().width(UIUtil.fitW(560f));
            inner.row();
        }
        ScrollPane sp = new ScrollPane(inner);
        d.cont.add(sp).grow();
        d.addCloseButton();
        d.show();
    }

    private TextButton toggle(String name, boolean on, Consumer<Boolean> setter) {
        TextButton b = new TextButton(name + (on ? " 开" : " 关"), Styles.flatBordert);
        b.getLabel().setColor(on ? ContentPreviewUI.PV_GOLD : ContentPreviewUI.PV_GRAY);
        b.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                setter.accept(!on);
                model.changed();
                rebuild();
            }
        });
        return b;
    }

    private TextField numField(String value, String hint, float width, float min, float max, Consumer<Float> setter) {
        TextField f = new TextField(value == null ? "" : value);
        f.setMaxLength(10);
        f.setMessageText(hint);
        f.changed(() -> {
            String s = f.getText().trim();
            if (s.isEmpty() || s.equals("-") || s.equals("+") || s.equals(".") || s.equals("-.")) return;
            try {
                float v = Float.parseFloat(s);
                if (Float.isNaN(v) || Float.isInfinite(v)) return;
                v = Mathf.clamp(v, min, max);
                setter.accept(v);
                model.changed();
            } catch (Exception ignored) {
            }
        });
        f.setWidth(width);
        return f;
    }

    private TextField intField(String value, String hint, float width, Consumer<Integer> setter) {
        TextField f = new TextField(value == null ? "" : value);
        f.setMaxLength(2);
        f.setMessageText(hint);
        f.changed(() -> {
            try {
                int v = Integer.parseInt(f.getText().trim());
                setter.accept(v);
                model.changed();
            } catch (Exception ignored) {
            }
        });
        f.setWidth(width);
        return f;
    }

    private static String fmt(float v) {
        if (Math.abs(v - Math.round(v)) < 0.001f) return Integer.toString(Math.round(v));
        return Float.toString(Mathf.round(v * 100f) / 100f);
    }

    /** 「复制」暂存的场参数（编码串，与 json 里的 fieldSpecs 元素同一格式）；跨页面共用。 */
    private static String copiedSpec = null;

    /** 把一个场的全部参数覆盖到另一个场（复制/粘贴用；不新增字段，只搬值）。 */
    private static void copyInto(FieldSpec d, FieldSpec s) {
        d.shape = s.shape;
        d.sides = s.sides;
        d.radius = s.radius;
        d.rotation = s.rotation;
        d.offsetX = s.offsetX;
        d.offsetY = s.offsetY;
        d.shield = s.shield;
        d.shieldHealth = s.shieldHealth;
        d.shieldCurve = s.shieldCurve;
        d.heal = s.heal;
        d.healPercent = s.healPercent;
        d.healAmount = s.healAmount;
        d.healTarget = s.healTarget;
        d.speed = s.speed;
        d.speedBoost = s.speedBoost;
        d.speedTarget = s.speedTarget;
        d.status = s.status;
        d.statusName = s.statusName;
        d.statusDuration = s.statusDuration;
        d.statusTarget = s.statusTarget;
    }
}
