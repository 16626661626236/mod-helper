package newtest;

import arc.Core;
import arc.graphics.g2d.TextureRegion;
import arc.util.Log;
import arc.util.Time;
import mindustry.world.blocks.distribution.Conveyor;
import mindustry.world.blocks.distribution.Conveyor.ConveyorBuild;

/**
 * 动画版 Conveyor（运行时动态渲染，多贴图分层动画）。
 * 复用 AnimWall 的纯函数求值 / 绘制逻辑（预览=游玩同源）。
 * 继承原生 Conveyor，仅重写 buildType 与 Build.draw()：保留原方块全部功能
 * （发电 / 钻探 / 运输 / 产兵 …），叠加多贴图分层动画。
 */
public class AnimConveyor extends Conveyor {
    /** 运行时动画描述（与 AnimWall.animSpec 同格式），由 AnimEditUI 编辑/打包写入 */
    public String animSpec = "";

    private AnimWall.Spec spec = new AnimWall.Spec();
    private boolean specDone;

    public AnimConveyor(String name) {
        super(name);
        this.drawDisabled = false;
        // 强制动态绘制（与 AnimWall 一致）
        this.buildType = () -> new AnimConveyorBuild();
    }

    @Override
    public void init() {
        super.init();
        this.drawCached = false;
        this.drawDynamic = true;
        this.drawDisabled = false;
        this.buildType = () -> new AnimConveyorBuild();
        fixRegions();
    }

    @Override
    public void load() {
        super.load();
        spec = new AnimWall.Spec();
        specDone = false;
        fixRegions();
    }

    private void ensureSpec() {
        if (specDone) return;
        specDone = true;
        try {
            spec = AnimWall.parseSpec(AnimWall.modOf(name), animSpec);
        } catch (Throwable t) {
            spec = new AnimWall.Spec();
            Log.err("[AnimConveyor] animSpec 解析失败", t);
        }
    }

    public class AnimConveyorBuild extends ConveyorBuild {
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

    /**
     * 修复「进图 ohnO 贴图 / 没有动画」的根因。
     *
     * 原版 Conveyor 用 {@code @Load(value="@-#1-#2", lengths={7,4})} 把带子帧贴图读进
     * {@code regions[形状0..6][相位0..3]}；draw() 里按 (Time.time*speed*8*timeScale*efficiency)%4
     * 选相位、按 blendbits 选形状 —— 也就是说原版本身就支持「整组帧贴图循环滚动」，
     * 不需要另造一套动画。问题在于：@Load 只按 name-i-j 去图集查图，而 mod 贴图在引擎里
     * 实际注册名带/叠 mod 前缀（见 AnimWall.atlasNameFor 注释：文件名已带前缀时会重复），
     * 名字对不上 → 整张帧矩阵全部落到 ohnO，于是进图只看到错误贴图、也不滚动。
     *
     * 这里用与编辑器/AnimWall 完全同源的「宽松查找」把帧矩阵重建一遍（只补查不到的格，
     * 查得到的保持不动）：name-i-j → name-0-j（同相位直条兜底）→ 主体 name → 保留原值。
     * 修好后 ConveyorBuild.draw() 原生相位动画即可正常滚动，无需重写 draw()。
     */
    private void fixRegions() {
        try {
            // 用反射访问 Conveyor.regions，兼容不同版本（v8 是 TextureRegion[][] 7×4；旧版可能是 TextureRegion[] 5 个），
            // 也让本文件无论目标 jar 的字段具体形态都能编译（直接下标访问会因 1D/2D 不同而编译失败）。
            java.lang.reflect.Field fr = findField(Conveyor.class, "regions");
            if (fr == null) return;
            fr.setAccessible(true);
            Object arr = fr.get(this);
            if (arr == null) return;

            String mod = AnimWall.modOf(name);
            // 主体 region 一并兜底（图标 / 规划图用），避免 ohnO
            if (region == null || !region.found()) {
                TextureRegion r0 = atlasLookup(mod, name);
                if (r0 != null) region = r0;
            }
            TextureRegion base = (region != null && region.found()) ? region : null;

            if (arr instanceof TextureRegion[][]) {
                TextureRegion[][] reg = (TextureRegion[][]) arr;
                for (int i = 0; i < reg.length; i++) {
                    if (reg[i] == null) continue;
                    for (int j = 0; j < reg[i].length; j++) {
                        TextureRegion cur = reg[i][j];
                        if (cur != null && cur.found()) continue;   // 该格已正常，保持原值不动
                        TextureRegion r = atlasLookup(mod, name + "-" + i + "-" + j);
                        if (r == null) r = atlasLookup(mod, name + "-0-" + j);
                        if (r == null) r = base;
                        if (r != null) reg[i][j] = r;   // 只补 ohnO 的格
                    }
                }
            } else if (arr instanceof TextureRegion[]) {
                TextureRegion[] reg = (TextureRegion[]) arr;
                for (int i = 0; i < reg.length; i++) {
                    TextureRegion cur = reg[i];
                    if (cur != null && cur.found()) continue;
                    TextureRegion r = atlasLookup(mod, name + "-" + i + "-0");
                    if (r == null) r = atlasLookup(mod, name + "-0-0");
                    if (r == null) r = base;
                    if (r != null) reg[i] = r;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static java.lang.reflect.Field findField(Class<?> c, String fname) {
        while (c != null) {
            try {
                return c.getDeclaredField(fname);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    /** 宽松图集查找：先走 AnimWall.findRegion（含单段前缀兜底），再试引擎实际注册名（mod- 叠前缀，可能重复）。 */
    private static TextureRegion atlasLookup(String mod, String texName) {
        if (texName == null || texName.isEmpty()) return null;
        TextureRegion r = AnimWall.findRegion(mod, texName);
        if (r != null) return r;
        if (mod != null && !mod.isEmpty()) {
            r = Core.atlas.find(AnimWall.atlasNameFor(mod, texName));
            if (r != null && r.found()) return r;
            r = Core.atlas.find(mod + "-" + texName);
            if (r != null && r.found()) return r;
        }
        return null;
    }
}
