package newtest;

import arc.util.Log;
import arc.util.Time;
import mindustry.world.blocks.liquid.LiquidBridge;
import mindustry.world.blocks.liquid.LiquidBridge.LiquidBridgeBuild;

/**
 * 动画版 LiquidBridge（运行时动态渲染，多贴图分层动画）。
 * 仿 AnimItemBridge：复用 AnimWall 的纯函数求值 / 绘制逻辑（预览=游玩同源）。
 * 继承原生 LiquidBridge（而非 ItemBridge），仅重写 buildType 与 Build.draw()：
 * 保留液体桥全部功能（运液 / 耗电 / 运输 …），叠加多贴图分层动画。
 * 相织布水导管桥（LiquidBridge）借此并入「多贴图（合成层）编辑器」——与相织布桥(ItemBridge)→AnimItemBridge 同路。
 */
public class AnimLiquidBridge extends LiquidBridge {
    /** 运行时动画描述（与 AnimWall.animSpec 同格式），由 AnimEditUI 编辑/打包写入 */
    public String animSpec = "";

    private AnimWall.Spec spec = new AnimWall.Spec();
    private boolean specDone;

    public AnimLiquidBridge(String name) {
        super(name);
        // 强制动态绘制（与 AnimWall / AnimItemBridge 一致）
        this.buildType = () -> new AnimLiquidBridgeBuild();
    }

    @Override
    public void init() {
        super.init();
        this.drawCached = false;
        this.drawDynamic = true;
        this.drawDisabled = false;
        this.buildType = () -> new AnimLiquidBridgeBuild();
    }

    @Override
    public void load() {
        super.load();
        spec = new AnimWall.Spec();
        specDone = false;
    }

    private void ensureSpec() {
        if (specDone) return;
        specDone = true;
        try {
            spec = AnimWall.parseSpec(AnimWall.modOf(name), animSpec);
        } catch (Throwable t) {
            spec = new AnimWall.Spec();
            Log.err("[AnimLiquidBridge] animSpec 解析失败", t);
        }
    }

    public class AnimLiquidBridgeBuild extends LiquidBridgeBuild {
        /** 首次绘制时刻（每个方块各自从头播） */
        public float animStart = -1f;

        @Override
        public void draw() {
            // 先画原生方块（保留运液 / 耗电 / 运输等原生渲染），再叠加多贴图分层动画
            super.draw();
            ensureSpec();
            int ticks = 0;
            if (animStart < 0f) animStart = Time.time;
            ticks = AnimWall.animTicks(Time.time, animStart);
            AnimWall.drawAll(this, spec, ticks, false);
        }
    }
}
