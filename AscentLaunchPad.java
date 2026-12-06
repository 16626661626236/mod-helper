package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Interp;
import arc.math.Mathf;
import mindustry.content.Fx;
import mindustry.entities.Effect;
import mindustry.type.ItemStack;
import mindustry.world.blocks.campaign.LaunchPad;

/**
 * 11/25 发射台（Launch Pad）的 mod 运行时类：把「发射物升空动画」做成可编辑的三项——
 *  1) 发射物贴图：仍走方块自己的 &lt;name&gt;-pod（贴图页「吊舱 / 发射物贴图」那一条，BlockSpriteGroups.LAUNCH_PAD），
 *     升空全程都用它（见 {@link AscentPayload#pod}），不再受脚下方块是否还是发射台影响；
 *  2) 升空火焰颜色：{@link #flameColor}，替换原版写死的 Pal.engine（"ffbb64"）；
 *  3) 烟效颜色：{@link #smokeColor}，按它现场构造一枚与原版 Fx.rocketSmoke 同寿命同半径公式的烟效。
 * <p>
 * 只覆盖 {@code updateTile()}（照抄原版 LaunchPad.updateTile 的四步，仅把 LaunchPayload 换成 AscentPayload
 * 并把三个参数塞进去），其余（acceptItem / 进度灯 / 液体填充 / 配置目的区块 / 存档字段）全部继承原版。
 * 原版 LaunchPayload 不再生成，所以不会出现两套火焰叠加。
 * <p>
 * 引擎事实（CFR 反编译 LaunchPad.java:158）：原版发射条件是
 * {@code launchCounter += edelta(); if(launchCounter >= launchTime && items.total() >= itemCapacity)}
 * ⇒ 装满且计时到点才 consume + 播 padLaunch + 生成载荷；这里保持逐字一致。
 */
public class AscentLaunchPad extends LaunchPad {
    /** 升空火焰颜色（原版 Pal.engine = "ffbb64"）。参数页可直接改。 */
    public Color flameColor = Color.valueOf("ffbb64");
    /** 上升烟效颜色（原版 Fx.rocketSmoke 用的 Color.gray = 0x7f7f7f）。参数页可直接改。 */
    public Color smokeColor = Color.valueOf("7f7f7f");
    /**
     * 由 smokeColor 现场构造的烟效。必须在字段声明处就建好（不能留空到 init）：
     * 引擎 ContentLoader 会对每个内容的 public 字段做 checkNulls，'ascentSmoke ... cannot be null' 会直接
     * 让内容加载报错（11/25 实测 [E] Error loading content）。lambda 里读的是运行时的 smokeColor，
     * 所以改色不需要重建这个 Effect，重载内容即可生效。
     * 公式与原版 Fx.rocketSmoke 完全一致（寿命 120、alpha = clamp(fout*1.6 - pow3In(progress)*1.2)、
     * 半径 = 1 + 6*progress - fin*2），只把 Draw.color(Color.gray) 换成方块自己的 smokeColor。
     */
    public Effect ascentSmoke = new Effect(120f, e -> drawSmokePuff(smokeColor, e.x, e.y, e.rotation, e.fin(), 1f));

    /**
     * 单团升空烟的绘制公式（原版 {@code Fx.rocketSmoke} 第 341~343 行逐字）：{@code launchProgress} 是这团烟放出
     * 那一刻的升空进度（Effect 的 rotation 参数），{@code fin} 是这团烟自己的寿命进度。运行时 Effect 与工具页预览共用。
     * <p>
     * @param s 像素缩放（运行时 1；预览画布按尺寸缩小，只缩尺寸不缩公式）
     */
    public static void drawSmokePuff(Color color, float x, float y, float launchProgress, float fin, float s) {
        float radius = smokeRadius(launchProgress, fin);
        if (radius <= 0f) return;   // 原版此处的半径会算到 ≤0，那是零面积/反向多边形，等同看不见
        Draw.color(color);
        Draw.alpha(smokeAlpha(launchProgress, fin));
        Fill.circle(x, y, radius * s);
    }

    /** 原版 Fx.rocketSmoke：alpha = clamp(fout*1.6 - pow3In(rotation)*1.2)。 */
    public static float smokeAlpha(float launchProgress, float fin) {
        return Mathf.clamp((1f - fin) * 1.6f - Interp.pow3In.apply(launchProgress) * 1.2f);
    }

    /** 原版 Fx.rocketSmoke：半径 = 1 + 6*rotation - fin*2。 */
    public static float smokeRadius(float launchProgress, float fin) {
        return 1f + 6f * launchProgress - fin * 2f;
    }

    public AscentLaunchPad(String name) {
        super(name);
        this.buildType = () -> new AscentLaunchPadBuild();
    }

    @Override
    public void init() {
        super.init();
        this.buildType = () -> new AscentLaunchPadBuild();
    }

    public class AscentLaunchPadBuild extends LaunchPadBuild {
        @Override
        public void updateTile() {
            launchCounter += edelta();
            if (launchCounter >= launchTime && items.total() >= itemCapacity) {
                consume();
                launchSound.at(x, y, 1f + Mathf.range(launchSoundPitchRand));

                AscentPayload pay = new AscentPayload();
                items.each((item, amount) -> pay.stacks.add(new ItemStack(item, amount)));
                pay.set(this);
                pay.lifetime(120f);
                pay.team(team);
                pay.pod = podRegion;
                pay.flame = flameColor;
                pay.smokeFx = ascentSmoke;
                pay.add();

                Fx.launchPod.at(this);
                items.clear();
                Effect.shake(3f, 3f, this);
                launchCounter = 0f;
            }
        }
    }
}
