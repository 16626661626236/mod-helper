package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.util.Tmp;
import mindustry.content.Fx;
import mindustry.entities.Effect;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.world.blocks.campaign.LandingPad;
import mindustry.world.blocks.liquid.LiquidBlock;

/**
 * 11/25 接收台（Landing Pad）的 mod 运行时类。三件事：
 * <ol>
 *   <li><b>物品传出效率</b>（{@code transferSpeed}）：只覆盖 {@code dumpAccumulate}，把原版「一帧 1 件 ≈ 60/s」
 *       按 {@code transferSpeed}（物品/秒）限速，默认 10 = 原版钛传送带。见 {@link AnimMassDriver}。</li>
 *   <li><b>降落动画是 mod 自创的一套</b>（原版没有这套动作）：不再照抄原版 {@code LandingPadBuild.draw} 的
 *       「与升空镜像」算式，而是本类自己的一套 —— 从高空竖直砸下、边落边放大并旋转 1.5 圈、下喷三道尾焰、
 *       地面影子随高度收缩、落地前炸开一圈冲击光。算式全部收在下面的静态方法里，
 *       工具「贴图音频动画」页的降落预览调的是同一份（不另抄近似）。</li>
 *   <li><b>动画参数归接收台自己</b>（用户口径「哪个发射接收哪个」）：{@code flameColor} / {@code smokeColor} /
 *       本体 {@code -pod} 都是本方块自己的字段，<b>不再</b>从发射台 {@link AscentLaunchPad} 同步 ——
 *       两边各用各的一套，互不影响。</li>
 * </ol>
 * 玩法一律沿用原版：落货（{@code items.set(arriving, itemCapacity)}）、按 {@code consumeLiquidAmount} 扣液、
 * {@code produced} / {@code handleItemImport}、{@code landEffect} / {@code landSound}、cooldown 残影分支全不动。
 * <p>
 * 11/25 bug 复现（纯代码，见 SimPlayTest 的 LP18）：非战役地图里原版判定是
 * {@code config != null && (isFake() || 战役导入节奏...) && cooldown<=0 && efficiency>0 && items.total()==0}
 * —— {@code isFake()}（非战役 / 非默认队）会短路掉整条导入节奏，于是<b>方块一放下就立刻落一整批</b>。
 * 这里在 {@code updateTile()} 前面加一道 {@code firstLandDelay}：落地前先空转一个 {@code cooldownTime}，
 * 期间临时把 config 清空以屏蔽原版那条落货判定（不动 cooldown，避免多出残影）。
 */
public class TransferLandingPad extends LandingPad {
    /**
     * 物品传出效率（物品/秒）。默认 10 = 原版钛传送带；参数页「物品传出效率(物品/秒)」可直接改。
     * ≤0 表示不按速率外送（完全不倒货，物品留在方块里）。
     */
    public float transferSpeed = AnimMassDriver.TITANIUM_CONVEYOR_SPEED;

    /** 降落推进光 / 下喷尾焰的颜色。默认 Pal.engine（ffbb64）；接收台自己的参数，不再跟发射台联动。 */
    public Color flameColor = Color.valueOf("ffbb64");

    /** 冷却蒸汽的烟色端。默认 bfbfbf = 原版 Color.lightGray（渐变另一端仍是 Pal.water 冷却蓝）。接收台自己的参数。 */
    public Color smokeColor = Color.valueOf("bfbfbf");

    /**
     * 冷却蒸汽：与 {@code Fx.steamCoolSmoke} 同一算式（寿命 35、4 股、randLenVectors 7、2.8 半径、
     * fin(pow2Out) 上色、fout(pow3Out) 透明度），唯一差别是烟色端取 {@code smokeColor}。
     * 就地构造（不能留空，否则内容加载的 checkNulls 会报 missing）。
     */
    public Effect descentSteam = new Effect(35f, e -> {
        Draw.color(Pal.water, TransferLandingPad.this.smokeColor, e.fin(Interp.pow2Out));
        Draw.alpha(e.fout(Interp.pow3Out));
        Angles.randLenVectors(e.id, 4, e.finpow() * 7f, e.rotation, 30f, (x, y) ->
            Fill.circle(e.x + x, e.y + y, Math.max(e.fout(), Math.min(1f, e.fin() * 8f)) * 2.8f));
    });

    public TransferLandingPad(String name) {
        super(name);
        this.buildType = () -> new TransferLandingPadBuild();
    }

    @Override
    public void init() {
        super.init();
        this.buildType = () -> new TransferLandingPadBuild();
        // 「外在编辑」（参数页换特效）优先：只有用户没换过（还是原版 steamCoolSmoke）时，
        // 才把冷却特效换成同算式、按 smokeColor 上色的版本，让烟效颜色真正生效。
        if (this.coolingEffect == Fx.steamCoolSmoke) {
            this.coolingEffect = this.descentSteam;
        }
    }

    // ---- 降落动画的算式（mod 自定；运行时 draw 与工具页预览共用这一份） ----

    /** 距地高度：240×(1-fin)²，末段减速（砸到地面那一刻速度归零）。 */
    public static float dropHeight(float fin) {
        float fout = 1f - fin;
        return 240f * fout * fout;
    }

    /** 自转：从 540° 转到 0（一圈半），落地时正对画面。 */
    public static float spin(float fin) {
        return (1f - fin) * 540f;
    }

    /** 推进光张开度：0→1，落地前最亮最宽。 */
    public static float open(float fin) {
        return Mathf.clamp(fin * 1.6f);
    }

    /** 整体透明度：0.25→1，越接近落地越实。 */
    public static float alpha(float fin) {
        return Mathf.clamp(0.25f + fin * 1.2f);
    }

    /** 吊舱缩放：0.7→1（由小放大，与升空由 1 放大到 2.3 相反）。 */
    public static float podScale(float fin) {
        return 0.7f + 0.3f * fin;
    }

    /** 落地冲击光的进度：0.82 之后才开始，0→1。 */
    public static float impact(float fin) {
        return Mathf.clamp((fin - 0.82f) / 0.18f);
    }

    /**
     * 降落动画本体：{@code gx,gy} 是落地基准点（=方块中心），吊舱自己按 {@link #dropHeight} 悬在上方。
     *
     * @param s       像素缩放（运行时 1；预览画布按尺寸缩小）
     * @param withZ   是否设 Draw.z（游戏内要；UI 里设了会把预览排到面板下面）
     * @param uiOrder UI 没有 z 分层 ⇒ 影子/尾焰要在吊舱之前画
     */
    public static void drawDescent(float gx, float gy, float fin, float s, boolean withZ, boolean uiOrder,
                                   TextureRegion region, Color flameC) {
        if (region == null) return;
        float a = alpha(fin);
        float op = open(fin);
        float pick = impact(fin);
        float px = gx;
        float py = gy - dropHeight(fin) * s;
        float sc = podScale(fin) * region.scl();
        float rw = region.width * sc * s;
        float rh = region.height * sc * s;

        // 地面影子：固定在落点上，随高度收缩变淡
        if (uiOrder) {
            Draw.color(0f, 0f, 0f, 0.26f * a * (0.4f + 0.6f * fin));
            Draw.rect(region, gx, gy, rw * (1f - 0.45f * (1f - fin)), rh * (1f - 0.45f * (1f - fin)), 0f);
        }

        // 下喷尾焰：三道（升空是四片），在吊舱下方
        if (withZ) Draw.z(110.001f);
        Draw.color(flameC);
        Fill.light(px, py - 10f * s, 8, 30f * op * s, Tmp.c2.set(flameC).a(a), Tmp.c1.set(flameC).a(0f));
        Draw.alpha(a);
        for (int i = -1; i <= 1; i++) {
            Drawf.tri(px, py - 8f * s, 5f * s, 46f * op * s, 270f + i * 34f);
        }
        Draw.color();

        // 吊舱
        if (withZ) Draw.z(129f);
        Draw.alpha(a);
        Draw.rect(region, px, py, rw, rh, spin(fin));

        if (!uiOrder) {
            Draw.color(0f, 0f, 0f, 0.26f * a * (0.4f + 0.6f * fin));
            Draw.rect(region, gx, gy, rw * (1f - 0.45f * (1f - fin)), rh * (1f - 0.45f * (1f - fin)), 0f);
        }

        // 落地冲击光
        if (pick > 0f) {
            if (withZ) Draw.z(110.001f);
            Draw.color(flameC);
            Draw.alpha((1f - pick) * 0.75f);
            Fill.circle(gx, gy, (10f + 52f * pick) * s);
        }
        Draw.reset();
    }

    public class TransferLandingPadBuild extends LandingPad.LandingPadBuild {
        /** 首次放置后的空转计时：<0 表示还没初始化（用 cooldownTime 起算）。 */
        private float firstLandDelay = -1f;

        @Override
        public void updateTile() {
            if (this.firstLandDelay < 0f) {
                this.firstLandDelay = TransferLandingPad.this.cooldownTime;
            }
            if (this.firstLandDelay > 0f) {
                this.firstLandDelay -= delta();
                // 原版落货判定的第一个条件就是 config != null：空转期间临时清掉即可屏蔽掉那一次「放下就落」。
                Item held = this.config;
                this.config = null;
                super.updateTile();
                this.config = held;
                return;
            }
            super.updateTile();
        }

        @Override
        public void draw() {
            if (TransferLandingPad.this.consumeLiquid != null) {
                Draw.color(TransferLandingPad.this.bottomColor);
                Fill.square(this.x, this.y, (float) (TransferLandingPad.this.size * 8) / 2.0f - TransferLandingPad.this.liquidPad);
                Draw.color();
                LiquidBlock.drawTiledFrames(this.block.size, this.x, this.y,
                    TransferLandingPad.this.liquidPad, TransferLandingPad.this.liquidPad,
                    TransferLandingPad.this.liquidPad, TransferLandingPad.this.liquidPad,
                    TransferLandingPad.this.consumeLiquid,
                    this.liquids.get(TransferLandingPad.this.consumeLiquid) / TransferLandingPad.this.liquidCapacity);
            }
            super.draw();
            if (this.arriving != null) {
                drawDescent(this.x, this.y, Mathf.clamp(this.arrivingTimer), 1f, true, false,
                    TransferLandingPad.this.podRegion, TransferLandingPad.this.flameColor);
            } else if (this.cooldown > 0.0f) {
                Drawf.shadow(this.x, this.y, (float) (TransferLandingPad.this.size * 8), this.cooldown);
                Draw.alpha(this.cooldown);
                Draw.mixcol(Pal.accent, 1.0f - this.cooldown);
                Draw.rect(TransferLandingPad.this.podRegion, this.x, this.y);
            }
            Draw.reset();
        }

        @Override
        public boolean dumpAccumulate() {
            return dumpAccumulate(null);
        }

        /**
         * 与 {@link AnimMassDriver} 的限速外送同一算式：原版每帧 1 件改成每 (60/transferSpeed) 帧 1 件。
         * 只有配额攒够 1 件才真正 dump；dump 失败（邻居不收）时把配额压回 1，避免越攒越多后一次性爆发。
         */
        @Override
        public boolean dumpAccumulate(Item item) {
            float rate = TransferLandingPad.this.transferSpeed;
            if (rate <= 0f) return false;
            dumpAccum = AnimMassDriver.transferAccumulate(dumpAccum, delta(), rate);
            boolean res = false;
            while (dumpAccum >= 1f) {
                if (!dump(item)) {
                    dumpAccum = 1f;
                    break;
                }
                dumpAccum -= 1f;
                res = true;
            }
            return res;
        }
    }
}
