package newtest;

import arc.util.Log;
import arc.util.Time;
import mindustry.world.blocks.storage.CoreBlock.CoreBuild;

/**
 * 动画版 CoreBlock（运行时动态渲染，多贴图分层动画）。
 * 复用 AnimWall 的纯函数求值 / 绘制逻辑（预览=游玩同源）。
 * 继承 ModCoreBlock（本 Mod 核心标签类，摆放时不受任何核心占地 / 类型限制：canPlaceOn 不比边长、
 * canReplace 除地图级特权方块与不可破坏地形外一律可替换、bounds 用目标格现有建筑的真实包围盒），
 * 保留原方块全部功能（发电 / 钻探 / 运输 / 产兵 …），叠加多贴图分层动画。
 */
public class AnimCoreBlock extends ModCoreBlock {
    /** 运行时动画描述（与 AnimWall.animSpec 同格式），由 AnimEditUI 编辑/打包写入 */
    public String animSpec = "";

    private AnimWall.Spec spec = new AnimWall.Spec();
    private boolean specDone;

    public AnimCoreBlock(String name) {
        super(name);
        this.drawDisabled = false;
        // 强制动态绘制（与 AnimWall 一致）
        this.buildType = () -> new AnimCoreBlockBuild();
    }

    @Override
    public void init() {
        super.init();
        this.drawCached = false;
        this.drawDynamic = true;
        this.drawDisabled = false;
        this.buildType = () -> new AnimCoreBlockBuild();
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
            Log.err("[AnimCoreBlock] animSpec 解析失败", t);
        }
    }

    public class AnimCoreBlockBuild extends CoreBuild {
        /** 首次绘制时刻（每个方块各自从头播） */
        public float animStart = -1f;

        @Override
        public void draw() {
            // 先画原生方块（保留钻探 / 运输 / 炮塔等原生渲染），再叠加多贴图分层动画
            super.draw();
            ensureSpec();
            int ticks = 0;
            if (animStart < 0f) animStart = Time.time;
            ticks = AnimWall.animTicks(Time.time, animStart);
            AnimWall.drawAll(this, spec, ticks, false);
        }
    }
}
