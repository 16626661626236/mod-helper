package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Interp;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.entities.Effect;
import mindustry.gen.LaunchPayload;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;

/**
 * 11/25 「发射物升空动画」的自绘飞行体：<b>逐行照抄原版 mindustry.gen.LaunchPayload 的
 * draw()/update()/时间推进</b>，只把两处写死的东西换成发射台给的参数、把贴图来源固定成方块自己的吊舱。
 * <p>
 * 为什么必须自绘（原版做不到的实证，来自 CFR 反编译 _game_src）：
 *  · 火焰颜色：LaunchPayload.draw 第 378~383 行写死 {@code Draw.color(Pal.engine)}（Pal.engine = "ffbb64"），
 *    光晕 Fill.light 与 4 片火舌 Drawf.tri 都用它，没有任何字段可调；
 *  · 烟效颜色：update() 里固定调 {@code Fx.rocketSmoke}，而 Fx.rocketSmoke 内部就是 {@code Draw.color(Color.gray)}，
 *    全局共享的 Effect 实例，改色会污染所有发射台；
 *  · 发射物贴图：draw() 用 {@code blockOn().podRegion}，一旦 blockOn 不是发射台就回退 {@code Core.atlas.find("launchpod")}。
 *    本类直接持有发射台的 podRegion（&lt;name&gt;-pod），整段升空都用它，不再受脚下方块影响。
 * <p>
 * 其余一律与原版逐字一致：Draw.z(110.001/129/116)、alpha = fout(pow5Out)、scale = (1-alpha)*1.3+1、
 * 旋转 = fin()*(130+randomSeedRange(id,50))、位移 Interp.pow2In/30 与 pow5In/100、影子 pow3In/250 + 0.22 黑、
 * 烟效间隔 4 - fin()*2 的秒数、寿命 120 帧、结束走原版 remove()（战役导出物品的逻辑全在父类里）。
 * <p>
 * serialize() 覆写成 false：原版 LaunchPayload 是 {@code serialize()=true}、classId=15、靠 EntityMapping 写存档；
 * 本类是 mod 自己的类、没进映射表，声明不参与存档即可完全避开存档写入路径（升空只有 2 秒，不进存档无副作用）。
 */
public class AscentPayload extends LaunchPayload {
    /** 升空动画用的发射物贴图（由发射台传入 &lt;name&gt;-pod；为空时退回原版 launchpod，仅防御）。 */
    public TextureRegion pod;
    /** 升空火焰颜色（由发射台传入 flameColor；为空时退回原版 Pal.engine）。 */
    public Color flame;
    /** 上升烟效（由发射台按 smokeColor 现场构造；为空则不冒烟，其余照常）。 */
    public Effect smokeFx;

    @Override
    public boolean serialize() {
        return false;
    }

    @Override
    public void draw() {
        TextureRegion region = pod == null ? Core.atlas.find("launchpod") : pod;
        drawAscent(cx(), cy(), fin(), Mathf.randomSeedRange(id(), 50f), 1f, true, false, region,
            flame == null ? Pal.engine : flame);
    }

    /**
     * 升空动画本体（11/25）：把原版 {@code LaunchPayload.draw()} 的算式抽成静态方法 + 下面一组静态算式，
     * 运行时 {@link #draw()} 与工具「贴图音频动画」页的预览画布调的都是同一份 —— 预览不允许另抄一套近似。
     * <p>
     * 与原版逐字一致：alpha = fout(pow5Out)、scale = (1-alpha)*1.3+1、rad = 0.2+fslope(fin)、
     * 光晕 25*(rad+scale-1)、火舌 6 宽 × 40*(rad+scale-1) 长、吊舱按 region.scl()*scale 缩放并转
     * fin*(130+randSeedRange(id,50)) 度、影子 225° / pow3In(fin)*250 / 0.22 黑。
     * <p>
     * @param s       像素缩放（运行时固定 1；预览画布按尺寸缩小，只缩尺寸不缩时间）
     * @param withZ   是否设 Draw.z（游戏内必须设；UI 场景里设了会把预览排到面板底下）
     * @param uiOrder UI 里没有 z 分层，影子得先画（游戏内是 z=116 压在吊舱下面）
     */
    public static void drawAscent(float cx, float cy, float fin, float rotSeed, float s, boolean withZ, boolean uiOrder,
                                  TextureRegion region, Color flameC) {
        float alpha = animAlpha(fin);
        float scale = animScale(alpha);
        float rotation = animRotation(fin, rotSeed);
        float rad = animRad(fin);
        float sc = scale * region.scl();
        float rw = region.width * sc * s;
        float rh = region.height * sc * s;
        Tmp.v1.trns(225f, shadowDist(fin) * s);

        if (uiOrder) {
            Draw.color(0f, 0f, 0f, 0.22f * alpha);
            Draw.rect(region, cx + Tmp.v1.x, cy + Tmp.v1.y, rw, rh, rotation);
        }

        if (withZ) Draw.z(110.001f);
        Draw.color(flameC);
        Fill.light(cx, cy, 10, glowRadius(rad, scale) * s, Tmp.c2.set(flameC).a(alpha), Tmp.c1.set(flameC).a(0f));
        Draw.alpha(alpha);
        for (int i = 0; i < 4; i++) {
            Drawf.tri(cx, cy, 6f * s, triLength(rad, scale) * s, i * 90f + rotation);
        }
        Draw.color();

        if (withZ) Draw.z(129f);
        Draw.alpha(alpha);
        Draw.rect(region, cx, cy, rw, rh, rotation);

        if (!uiOrder) {
            if (withZ) Draw.z(116f);
            Draw.color(0f, 0f, 0f, 0.22f * alpha);
            Draw.rect(region, cx + Tmp.v1.x, cy + Tmp.v1.y, rw, rh, rotation);
        }
        Draw.reset();
    }

    /** 原版 draw 第 372 行：alpha = fout(pow5Out)（= pow5Out(1-fin)，pow5Out 对称，数值完全相同）。 */
    public static float animAlpha(float fin) {
        return Interp.pow5Out.apply(1f - fin);
    }

    /** 原版 draw 第 373 行：scale = (1-alpha)*1.3+1。 */
    public static float animScale(float alpha) {
        return (1f - alpha) * 1.3f + 1f;
    }

    /** 原版 draw 第 379 行：rad = 0.2 + fslope()，fslope() = Mathf.slope(fin) = 1-|fin-0.5|*2。 */
    public static float animRad(float fin) {
        return 0.2f + Mathf.slope(fin);
    }

    /** 原版 draw 第 376 行：rotation = fin * (130 + randomSeedRange(id, 50))。 */
    public static float animRotation(float fin, float rotSeed) {
        return fin * (130f + rotSeed);
    }

    /** 原版第 376 行的随机项：Mathf.randomSeedRange(id(), 50)。 */
    public static float rotationSeed(int id) {
        return Mathf.randomSeedRange(id, 50f);
    }

    /** 原版 draw 第 380 行光晕半径：25 * (rad + scale - 1)。 */
    public static float glowRadius(float rad, float scale) {
        return 25f * (rad + scale - 1f);
    }

    /** 原版 draw 第 383 行火舌长度：40 * (rad + scale - 1)（宽固定 6）。 */
    public static float triLength(float rad, float scale) {
        return 40f * (rad + scale - 1f);
    }

    /** 原版 draw 第 399 行影子位移距离：fin(pow3In) * 250，方向 225°。 */
    public static float shadowDist(float fin) {
        return Interp.pow3In.apply(fin) * 250f;
    }

    /** 原版 cx()：x + fin(pow2In) * (12 + randomSeedRange(id+3, 4))——返回相对方块中心的位移。 */
    public static float offsetX(float fin, int id) {
        return Interp.pow2In.apply(fin) * (12f + Mathf.randomSeedRange(id + 3, 4f));
    }

    /** 原版 cy()：y + fin(pow5In) * (100 + randomSeedRange(id+2, 30))——返回相对方块中心的位移（向上为负）。 */
    public static float offsetY(float fin, int id) {
        return Interp.pow5In.apply(fin) * (100f + Mathf.randomSeedRange(id + 2, 30f));
    }

    /** 烟效放出节奏（原版 update 第 456 行）：距上次 >= 4 - fin*2 秒才冒一团。 */
    public static float smokeInterval(float fin) {
        return 4f - fin * 2f;
    }

    @Override
    public void update() {
        float r = 3f;
        if (in.get(4f - fin() * 2f) && smokeFx != null) {
            smokeFx.at(cx() + Mathf.range(r), cy() + Mathf.range(r), fin());
        }
        time = Math.min(time + Time.delta, lifetime);
        if (time >= lifetime) {
            remove();
        }
    }
}
