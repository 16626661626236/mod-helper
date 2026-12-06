package newtest;

import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.TextureRegion;
import arc.util.Log;
import arc.util.Time;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.world.blocks.distribution.MassDriver;
import mindustry.world.blocks.distribution.MassDriver.MassDriverBuild;

/**
 * 动画版 MassDriver（运行时动态渲染，多贴图分层动画）。
 * 复用 AnimWall 的纯函数求值 / 绘制逻辑（预览=游玩同源）。
 * 继承原生 MassDriver，仅重写 buildType 与 Build.draw()：保留原方块全部功能
 * （物品收发 / 链接 / 旋转头 …），叠加多贴图分层动画。
 *
 * 【11/12 内建底座并入分贴图】用户要求「-base 并入多贴图编辑中，作为分贴图的一部分」：
 * 编辑器侧把 -base 登记成一条 builtin=base 的 texLayer（见 ContentPreviewUI.ensureBuiltinMassDriverLayers），
 * 运行时这条层由 AnimWall 按 layer 数值绘制。为避免「原生底座 + 合成层底座」双层叠加，
 * 且保证底座在原生旋转头【之下】（原版 MassDriver.draw() 先画 base 再画 region@Layer.turret）：
 *   · 检测到 spec 含 builtin=base 时，把 this.baseRegion 临时换成 1x1 透明贴图（只在这一帧），
 *     super.draw() 因此不画原生底座；
 *   · 在 super.draw()【之前】先调 AnimWall.drawBelowBody() 把合成底座画在 block 层（z 低于 Layer.turret），
 *     super.draw() 随后在 Layer.turret 画旋转头 ⇒ 底座在头之下，与原版顺序一致；
 *   · super.draw()【之后】再调 AnimWall.drawAboveBody() 画主体之上的用户层（含被改到 >=0 的底座）。
 * 临时替换在同一帧内 try/finally 还原，方块实例仍可安全复用。
 * spec 里没有内建底座层时（老内容、没打开过编辑器的 json）完全走原版路径：原生画底座+主体，
 * 合成层叠在主体之后，行为与之前逐字一致 ⇒ 零回归。
 */
public class AnimMassDriver extends MassDriver {
    /** 运行时动画描述（与 AnimWall.animSpec 同格式），由 AnimEditUI 编辑/打包写入 */
    public String animSpec = "";

    /**
     * 【11/24 物品传输】接收后向相邻方块输出的速度（物品/秒）。
     * 默认 10 = 原版钛传送带（titanium-conveyor，引擎 displayedSpeed 就是 10 物品/秒），
     * 参数页「接收传输速度(物品/秒)」可直接编辑；≤0 时完全不按速率外倒。
     */
    public float transferSpeed = 10f;

    /** 原版钛传送带的吞吐基准（物品/秒），只作为 transferSpeed 的缺省依据与文档常量。 */
    public static final float TITANIUM_CONVEYOR_SPEED = 10f;

    /**
     * 纯函数：把「物品/秒」折算成每帧的吐出配额（Build.dumpAccumulate 与离线单测共用同一算式）。
     * delta=1（60fps）时，10 物品/秒 = 每帧 +1/6 ⇒ 6 帧吐出 1 件，正好 10 件/秒。
     */
    public static float transferAccumulate(float accum, float delta, float itemsPerSecond) {
        return accum + delta * itemsPerSecond / 60f;
    }

    private AnimWall.Spec spec = new AnimWall.Spec();
    private boolean specDone;

    public AnimMassDriver(String name) {
        super(name);
        this.drawDisabled = false;
        // 强制动态绘制（与 AnimWall 一致）
        this.buildType = () -> new AnimMassDriverBuild();
    }

    @Override
    public void init() {
        super.init();
        this.drawCached = false;
        this.drawDynamic = true;
        this.drawDisabled = false;
        this.buildType = () -> new AnimMassDriverBuild();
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
            Log.err("[AnimMassDriver] animSpec 解析失败", t);
        }
    }

    /** 1x1 全透明 region，仅用于临时屏蔽 MassDriver.draw() 里的 Draw.rect(baseRegion)。 */
    private static TextureRegion blankRegion;
    private static TextureRegion blankRegion() {
        if (blankRegion == null) {
            try {
                Pixmap p = new Pixmap(1, 1);
                p.fill(0);   // RGBA 全 0 = 透明，画上去等于没画
                blankRegion = new TextureRegion(new Texture(p));
                p.dispose();
            } catch (Throwable t) {
                Log.err("[AnimMassDriver] 透明贴图创建失败", t);
                return null;
            }
        }
        return blankRegion;
    }

    /** spec 里是否存在内建底座层（决定走「先画合成底座再 super.draw」路径还是原版路径）。 */
    private static boolean specHasBuiltinBase(AnimWall.Spec sp) {
        if (sp == null || sp.layers == null) return false;
        for (AnimWall.Layer l : sp.layers) {
            if (l != null && AnimWall.BUILTIN_BASE.equals(l.builtin)) return true;
        }
        return false;
    }

    public class AnimMassDriverBuild extends MassDriverBuild {
        /** 首次绘制时刻（每个方块各自从头播） */
        public float animStart = -1f;

        /**
         * 【11/24 物品传输】原版 MassDriverBuild.acceptItem 是
         * `items.total() < itemCapacity && linkValid()`：没配链接的方块连传送带送来的物品都收不下，
         * 这就是「接收台收不到东西」的根因。这里只保留容量判断，让每个质量驱动器都能当接收站；
         * 能不能发射仍由 link 决定（与原版一致，收发能力不互斥）。
         */
        @Override
        public boolean acceptItem(Building source, Item item) {
            return items.total() < AnimMassDriver.this.itemCapacity;
        }

        /**
         * 【11/24 物品传输】原版 dumpAccumulate 每帧吐 1 件（≈60 物品/秒，比钛传送带快 6 倍）。
         * 改为按 transferSpeed（物品/秒）限速：配额够了才吐 1 件；无处可倒时保留 1 个配额、
         * 下帧重试（不丢物品、不空转）。原版只在 idle/accepting 状态才会走到这里，
         * 无链接的接收台正好一直处于 idle。
         */
        @Override
        public boolean dumpAccumulate() {
            return dumpAccumulate(null);
        }

        @Override
        public boolean dumpAccumulate(Item item) {
            float rate = AnimMassDriver.this.transferSpeed;
            if (rate <= 0f) return false;
            dumpAccum = AnimMassDriver.transferAccumulate(dumpAccum, delta(), rate);
            boolean res = false;
            while (dumpAccum >= 1f) {
                if (!dump(item)) {
                    dumpAccum = 1f;   // 没有可接收的邻居：配额封顶，下帧再试
                    break;
                }
                dumpAccum -= 1f;
                res = true;
            }
            return res;
        }

        @Override
        public void draw() {
            ensureSpec();
            int ticks = 0;
            if (animStart < 0f) animStart = Time.time;
            ticks = AnimWall.animTicks(Time.time, animStart);

            // 若合成层 spec 含有内建底座层：临时把原生 baseRegion 换成 1x1 透明贴图，
            // 让底座改由 AnimWall.drawBelowBody 在原生主体之前按 layer 唯一绘制
            // （与编辑器预览同源），避免「原生底座 + 合成层底座」双层叠加、且保证底座在主体之下。
            boolean suppressBase = specHasBuiltinBase(spec);
            TextureRegion savedBase = null;
            TextureRegion blank = suppressBase ? blankRegion() : null;
            if (suppressBase && blank != null && AnimMassDriver.this.baseRegion != null) {
                savedBase = AnimMassDriver.this.baseRegion;
                AnimMassDriver.this.baseRegion = blank;
                AnimWall.drawBelowBody(this, spec, ticks); // 主体之下的层（含底座）先画（z=block 层）
            }
            try {
                super.draw();  // 原生画主体(region@Layer.turret)；底座已被换成透明，不画
            } finally {
                if (savedBase != null) AnimMassDriver.this.baseRegion = savedBase;
            }
            if (suppressBase) {
                AnimWall.drawAboveBody(this, spec, ticks);  // 主体之上的层（用户层 / 被改到 >=0 的底座）
            } else {
                AnimWall.drawAll(this, spec, ticks, false);  // 旧路径：原生画底座+主体，合成层叠在主体之后
            }
        }
    }
}
