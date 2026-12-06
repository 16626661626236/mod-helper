package newtest;

import arc.graphics.g2d.Draw;
import mindustry.graphics.Layer;
import arc.util.Log;
import arc.util.Time;
import mindustry.world.blocks.production.Drill;
import mindustry.world.blocks.production.Drill.DrillBuild;

/**
 * 动画版 Drill（运行时动态渲染，多贴图分层动画）。
 * 复用 AnimWall 的纯函数求值 / 绘制逻辑（预览=游玩同源）。
 * 继承原生 Drill，仅重写 buildType 与 Build.draw()：保留原方块全部功能
 * （发电 / 钻探 / 运输 / 产兵 …），叠加多贴图分层动画。
 *
 * 11/8：钻头原生 4 个部件（rotator/top/rim/item）并入「多贴图（合成层）」——
 * 登记为带 builtin 标记的内建分贴图层，拥有与炮管一致的 x/y/sx/sy/rot/层级/动画 编辑自由度。
 * 运行时：若 animSpec 含有钻头内建层，本类只画主体+裂纹（省略 4 部件），改由 AnimWall.drawAll
 * 按分贴图层绘制，并保留钻头原生动态行为（旋转钻头持续旋转、外延发热加热发光、矿物图标仅开采中显示）；
 * 若无钻头内建层（老内容/未登记）则走原生 super.draw()，零回归。
 */
public class AnimDrill extends Drill {
    /** 运行时动画描述（与 AnimWall.animSpec 同格式），由 AnimEditUI 编辑/打包写入 */
    public String animSpec = "";

    private AnimWall.Spec spec = new AnimWall.Spec();
    private boolean specDone;

    public AnimDrill(String name) {
        super(name);
        this.drawDisabled = false;
        // 强制动态绘制（与 AnimWall 一致）
        this.buildType = () -> new AnimDrillBuild();
    }

    @Override
    public void init() {
        super.init();
        this.drawCached = false;
        this.drawDynamic = true;
        this.drawDisabled = false;
        this.buildType = () -> new AnimDrillBuild();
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
            Log.err("[AnimDrill] animSpec 解析失败", t);
        }
    }

    public class AnimDrillBuild extends DrillBuild {
        /** 首次绘制时刻（每个方块各自从头播） */
        public float animStart = -1f;

        @Override
        public void draw() {
            ensureSpec();
            int ticks = 0;
            if (animStart < 0f) animStart = Time.time;
            ticks = AnimWall.animTicks(Time.time, animStart);
            // 没有钻头内建分贴图层（老内容/未登记/删除光了）⇒ 走原生绘制，零回归
            if (!AnimWall.hasDrillBuiltinLayers(spec)) {
                super.draw();
                return;
            }
            // 主体 + 裂纹（原生 Drill.draw 行为，但省略 4 个部件；
            // 部件改由 AnimWall 按分贴图层绘制，保留钻头原生旋转/发热/采矿动态）。
            Draw.reset();
            Draw.rect(region, x, y);
            Draw.z(Layer.blockCracks);
            drawDefaultCracks();
            Draw.z(Layer.blockAfterCracks);
            AnimWall.drawAll(this, spec, ticks, false);
        }
    }
}
