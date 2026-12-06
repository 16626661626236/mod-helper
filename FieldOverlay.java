package newtest;

import arc.func.Intc;
import arc.func.Intp;
import arc.func.Prov;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.scene.Element;
import arc.scene.event.ClickListener;
import arc.scene.event.InputEvent;
import arc.scene.event.Touchable;
import arc.struct.Seq;

/**
 * 直接画在主体预览画布上的场域叠加层。
 * 读取实时 spec 列表，所以编辑器里改半径/偏移/旋转/效果时下一帧就更新，不需要重建贴图。
 * 点击场域圆环可选中该场；不新增任何按钮。
 */
public class FieldOverlay extends Element {

    public final Prov<Seq<FieldSpec>> supplier;
    public final Intp selected;
    public final float scale;
    public final float cx;
    public final float cy;
    public Intc onSelect;

    public FieldOverlay(Prov<Seq<FieldSpec>> supplier, float scale, float cx, float cy) {
        this(supplier, null, scale, cx, cy);
    }

    public FieldOverlay(Prov<Seq<FieldSpec>> supplier, Intp selected, float scale, float cx, float cy) {
        this.supplier = supplier;
        this.selected = selected;
        this.scale = scale;
        this.cx = cx;
        this.cy = cy;
        this.touchable = Touchable.disabled;
        setSize(cx * 2f, cy * 2f);
        addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent e, float x, float y) {
                int i = pick(x, y);
                if (i >= 0 && onSelect != null) onSelect.get(i);
            }
        });
    }

    /** 由父界面接管点击选中；不传或传 null 时恢复纯绘制层，不抢画布点击。 */
    public void setOnSelect(Intc cb) {
        this.onSelect = cb;
        this.touchable = cb == null ? Touchable.disabled : Touchable.enabled;
    }

    private int pick(float px, float py) {
        Seq<FieldSpec> specs = supplier == null ? null : supplier.get();
        if (specs == null) return -1;
        for (int i = specs.size - 1; i >= 0; i--) {
            FieldSpec f = specs.get(i);
            if (f == null || f.radius <= 0.5f) continue;
            // 只认中心点：点场域中心的小圆点选中，避免整块场域盖住武器/贴图的点击。
            float fx = cx + f.offsetX * scale;
            float fy = cy + f.offsetY * scale;
            float dx = px - fx, dy = py - fy;
            if (dx * dx + dy * dy <= 144f) return i;
        }
        return -1;
    }

    @Override
    public Element hit(float px, float py, boolean visible) {
        if (!visible || onSelect == null || pick(px, py) < 0) return null;
        return this;
    }

    /** 这个场是否"有意义"：盾/治愈/加速/状态任一项开启。四项全关就是空场，不画任何轮廓。 */
    private static boolean meaningful(FieldSpec f) {
        return f.shield || f.heal || f.speed || f.status;
    }

    /** 一个场只画一条轮廓：选中=金色，有盾=盾壳色，只有其它效果=效果色。宽度统一 1.5，避免叠线显厚。 */
    private void rim(FieldSpec f, float x, float y, float r, boolean selectedHere) {
        if (selectedHere) Draw.color(1f, 0.83f, 0.5f, 0.95f);
        else if (f.shield) Draw.color(0.55f, 0.78f, 1f, 0.9f);
        else Draw.color(f.colorR(), f.colorG(), f.colorB(), 0.72f);
        Lines.stroke(1.5f);
        // 画布是自绘 GUI，拿不到 effectBuffer；波浪按原版 shield.frag 的**世界坐标**位移场自己画：
        // 振幅 1 世界像素、波长 2π×3 世界像素，再按画布 disp(=scale) 映射成画布像素 ⇒ 与游戏内同外观。
        // 顶点不动，形状仍是圆/方/正多边形，直边只是被弯成波浪线（不会鼓成圆）。
        if (f.shieldCurve) {
            FieldSpec.strokeWave(x, y, 0f, 0f, f.radius, f.rotation, f.shape, f.sides, scale);
        } else {
            FieldSpec.strokeShell(x, y, r, f.rotation, f.shape, f.sides, false);
        }
    }

    @Override
    public void draw() {
        Seq<FieldSpec> specs = supplier == null ? null : supplier.get();
        if (specs == null || specs.size == 0) return;
        int sel = selected == null ? -1 : selected.get();

        // 1) 底填充：只有"有意义"的场才填
        for (int i = 0; i < specs.size; i++) {
            FieldSpec f = specs.get(i);
            if (f == null || f.radius <= 0.5f || !meaningful(f)) continue;
            FieldSpec.drawFill(cx + f.offsetX * scale, cy + f.offsetY * scale,
                f.radius * scale, f.rotation, f.shape, f.sides,
                f.colorR(), f.colorG(), f.colorB(), 0.10f, f.shieldCurve);
        }

        // 2) 每个场一条轮廓；选中的那条最后画，避免被别的场盖住
        int selIdx = (sel >= 0 && sel < specs.size) ? sel : -1;
        for (int i = 0; i < specs.size; i++) {
            FieldSpec f = specs.get(i);
            if (f == null || f.radius <= 0.5f || !meaningful(f) || i == selIdx) continue;
            rim(f, cx + f.offsetX * scale, cy + f.offsetY * scale, f.radius * scale, false);
        }
        if (selIdx >= 0) {
            FieldSpec f = specs.get(selIdx);
            if (f != null && f.radius > 0.5f && meaningful(f)) {
                rim(f, cx + f.offsetX * scale, cy + f.offsetY * scale, f.radius * scale, true);
            }
        }

        // 3) 中心点 + 半径线：空场不画轮廓，只留中心点方便点选
        for (int i = 0; i < specs.size; i++) {
            FieldSpec f = specs.get(i);
            if (f == null || f.radius <= 0.5f) continue;
            float x = cx + f.offsetX * scale;
            float y = cy + f.offsetY * scale;
            float r = f.radius * scale;
            boolean show = meaningful(f) || i == selIdx;
            Draw.color(f.colorR(), f.colorG(), f.colorB(), show ? 0.85f : 0.45f);
            Lines.stroke(1f);
            Fill.circle(x, y, 2f);
            Lines.line(x, y, x + r, y);
        }
        Draw.reset();
    }
}
