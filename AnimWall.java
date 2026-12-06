package newtest;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Log;
import arc.util.Time;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.blocks.production.Drill;

/**
 * 动画墙（运行时动态渲染版）。
 *
 * 设计要点（11/1 v2，替换掉旧的"扁平 layer* 字段 + 单轨位移"版本）：
 *  1. 预览/游玩同源：本类里的 animState/evalDim/kfVal/easeVal/easePos/trackEndVal
 *     与 AnimEditUI 里的同名函数**逐字一致**（SimPlayTest 逐帧比对两者输出）。
 *  2. 纯函数驱动：不烘焙帧图、不换 block.region。每帧按 Time 求值出
 *     (mx,my,sx,sy,rot,r,g,b,a)，直接画"主体 + 每个 texLayer + 每层的 parts"，
 *     所以层飞出画布也不会被裁剪（旧 bake 方案的固有限制）。
 *  3. 数据来自 block json 的 animSpec 字符串（String 字段，ContentParser 直接赋值，
 *     不会产生 "Unknown field"），由 AnimEditUI 保存时 / 打包时写入。
 *  4. 循环按 json 的 loop：pingpong=正反往复、hold=停末帧、reset/缺省=回到第 0 帧；
 *     condition 不影响"是否播放"（编辑器预览本来就不看 condition，恒播；运行时按同样规则恒播），
 *     只作为将来事件触发的标记保留在 spec 里。
 *  5. 状态按帧预计算成表（frameCount<=4096），draw 里只做数组查表，零分配。
 */
public class AnimWall extends Wall {
    /** 运行时动画描述：{"baseAnim":{...},"layers":[{"tex","x","y","sx","sy","rot","alpha","anim":{...}}]} */
    public String animSpec = "";

    /** 1 贴图像素 = 8/32 世界单位（1 格 = 32px = 8unit） */
    public static final float PX = 0.25f;

    // ======================= 统一层级轴（浮点，数值越大越靠上/后绘制）=======================
    // 用户要求：层级分级直接看作"数值大小比较"，不限于正整数 —— 于是能在两级之间自由插入小数
    // （如 0.5），也能用负数表示"在主体之下"。
    // 三个锚点取【原版实测位置】（javap + Mindustry.jar 源码双重核实，不是推测）：
    //   LVL_BASE   = -1.0  底座：引擎 DrawTurret.draw() 最先画 base（<name>-base，找不到回退 block-<size>），
    //                        固定不旋转 ⇒ 永远在最底。
    //   LVL_BODY   =  0.0  主体：block.region（内容名.png）。
    //   LVL_BARREL =  1.0  炮管：引擎 DrawTurret.drawTurret() 在 region 之后画 top（<name>-top）
    //                        ⇒ 原版顺序就是 底座 → 主体 → 炮管（炮管在主体之上）。
    // 合成层 texLayers[i].layer 由用户自填浮点，按同一数值排序绘制。
    // 预览画布 / 烘焙合成 / 运行时 animSpec 三处同源 ⇒ 预览=游玩同源。
    public static final float LVL_BASE = -1.0f;
    public static final float LVL_BODY = 0.0f;
    public static final float LVL_BARREL = 1.0f;
    /**
     * spec 里没有 layer 字段时的缺省层级 = 炮管之上。
     * 旧版写出的 spec 完全没有 layer（那时层级只存在于编辑器预览，运行时根本不读），
     * 旧内容在运行时是"所有层都画在最后（主体与炮管之上）"⇒ 缺省取炮管之上才与旧行为一致。
     */
    public static final float LVL_DEFAULT = 2.0f;

    // ======================= 内建分贴图（11/7 用户要求：底座/炮管/镜像并入分贴图列表）=======================
    // 这三条原本是引擎 DrawTurret 的固定槽位（<name>-base / <name>-top）与镜像参数，
    // 在编辑器里散落在「底座（固定）」独立行和「生成炮管」按钮里，不够直观。
    // 现在把它们登记成 texLayers 里的普通记录（带 builtin 标记），统一进分贴图列表：
    //   - 默认层级就是统一层级轴上的原版锚点（底座 -1 / 炮管 +1 / 镜像 +1），但【可以再改】；
    //   - 运行时按同一个 layer 数值排序绘制 ⇒ 改层级真实生效，预览=游玩同源；
    //   - 只有存在 builtin 记录的炮塔才切到统一绘制路径；旧内容完全走原版槽位，零回归。
    public static final String BUILTIN_BASE = "base";
    public static final String BUILTIN_BARREL = "barrel";
    public static final String BUILTIN_MIRROR = "mirror";

    // ======================= 钻头内建分贴图（11/8 用户要求：旋转钻头/顶部覆盖/外延发热/矿物图标 并入分贴图列表）=======================
    // 钻头原生按文件名自动加载 5 个槽位：主体 <名>.png + -rotator / -top / -rim / -item（见 Drill.java ContentRegions.loadRegions）。
    // 这 4 张原本散在「钻头贴图组」独立行里、只能整体导入/编辑，没有分贴图的位置/缩放/旋转/层级/动画自由度。
    // 现在登记成 texLayers 里的普通记录（带 builtin 标记），与炮塔底座/炮管统一进「多贴图（合成层）」列表，
    // 用户可像炮管一样自由改 x/y/sx/sy/rot/层级，甚至给每个部件单独做动画。
    // 运行时 AnimWall.drawAll 检测到钻头内建层时，按钻头的原生动态行为绘制（保持与游戏原版一致）：
    //   · rotator：持续旋转 timeDrilled * rotateSpeed（与 Drawf.spinSprite 同式），停下时角度冻结；
    //   · rim：加法混合 + heatColor，冷机保留底光 RIM_IDLE_ALPHA，开采中按 warmup 脉动增强到 1；
    //   · item：dominantItem != null（脚底下有矿）时画，并着矿物色；
    //   · top：静态覆盖。
    // 4 个部件层级锚点取【原版 Drill.draw() 实测顺序】（region 主体=0，之后依次 rim→rotator→top→item）：
    public static final String BUILTIN_ROTATOR = "rotator";
    public static final String BUILTIN_TOP = "top";
    public static final String BUILTIN_RIM = "rim";
    public static final String BUILTIN_ITEM = "item";
    public static final float LVL_DRILL_RIM = 0.1f;
    public static final float LVL_DRILL_ROTATOR = 0.2f;
    public static final float LVL_DRILL_TOP = 0.3f;
    public static final float LVL_DRILL_ITEM = 0.4f;
    /**
     * 外延发热的「冷机底光」：不开采时也保留这层加法混合微光。
     * 完全按原版「warmup≈0 不画」会把用户自己摆的 rim 分贴图变成「进图看不见」，
     * 编辑器静态预览也失去可编辑外观；开采中再按 warmup 脉动增强到 1。
     * 预览（ContentPreviewUI.tickDrillMining）与运行时共用这一常量 ⇒ 预览=游玩同源。
     */
    public static final float RIM_IDLE_ALPHA = 0.4f;
    /**
     * 外延发热的 heatColor 混合强度：0=只用贴图原色，1=完全乘 heatColor。
     * 原版 rim 贴图是灰白色，所以引擎直接 {@code Draw.color(heatColor)} 压色；
     * 而这里的 rim 是用户自己画的（通常自带黄橙渐变），全量乘会把黄色压成纯红，
     * 取 0.5 只「加暖」不压死原色。预览与运行时共用，保证同源。
     */
    public static final float RIM_HEAT_MIX = 0.5f;

    /** heatColor 分量 → 实际用于乘法的系数（向白色插值 RIM_HEAT_MIX 比例）。 */
    public static float rimHeatMix(float heat) {
        return (1f - RIM_HEAT_MIX) + RIM_HEAT_MIX * heat;
    }

    // ======================= 分贴图乘法着色 tint（11/7 晚）=======================
    // 官方 spriting 文档实证：原版 duo 炮塔「光源在右、阴影在左」，两根炮管是同一形状的
    // 明暗两色 —— 左炮管暗铜 #8F665B、右炮管亮铜 #C9A58F（atlas 实测 #C8A58F）。
    // 11/7 早先只复制了左炮管再水平翻转 ⇒ 右炮管也是暗铜，用户反馈「炮管武器颜色不正确，
    // 不是原版双管的武器」。修法：源贴图改用原版【右炮管】（亮铜），镜像层翻转成左炮管后
    // 再乘一个「暗铜/亮铜」的着色系数 ⇒ 一根亮、一根暗，与原版 duo 完全一致，且仍只存一张源贴图。
    // tint 是【乘法系数】而不是绝对颜色：白色(ffffff)或空串=不着色；每个通道 0~255 表示
    // 乘以 n/255，能保留用户自己画进贴图里的明暗层次。
    public static final String DEFAULT_MIRROR_TINT = "b69ea2";

    /** 解析 tint（"rrggbb" / "#rrggbb" / "r,g,b" 浮点）；非法或空串返回白色=不着色。 */
    public static float[] parseTint(String s) {
        float[] white = {1f, 1f, 1f};
        if (s == null) return white;
        String v = s.trim();
        if (v.isEmpty()) return white;
        try {
            String hex = v.startsWith("#") ? v.substring(1) : v;
            if (hex.length() == 6) {
                int r = Integer.parseInt(hex.substring(0, 2), 16);
                int g = Integer.parseInt(hex.substring(2, 4), 16);
                int b = Integer.parseInt(hex.substring(4, 6), 16);
                return new float[]{r / 255f, g / 255f, b / 255f};
            }
            String[] ps = v.split(",");
            if (ps.length == 3) {
                return new float[]{Float.parseFloat(ps[0].trim()),
                        Float.parseFloat(ps[1].trim()), Float.parseFloat(ps[2].trim())};
            }
        } catch (Throwable ignored) {
        }
        return white;
    }

    // 注意：ContentParser.checkNullFields 会遍历本类所有非静态字段要求非 null
    // （json 里没写也要有默认值，否则 "xxx.spec cannot be null" 直接加载失败）→ 这里必须初始化
    private Spec spec = new Spec();
    private boolean specDone;

    public AnimWall(String name) {
        super(name);
        this.drawCached = false;
        this.drawDisabled = false;
    }

    @Override
    public void init() {
        super.init();
        // Wall.init() 会强制 drawCached=true / drawDynamic=false（见 _re_tf Wall.java）
        this.drawCached = false;
        this.drawDynamic = true;
        this.drawDisabled = false;
    }

    @Override
    public void load() {
        super.load();
        // atlas 在 content load 前已打包完；这里只重置缓存，真正解析放到首次 draw（lazy）
        spec = new Spec();
        specDone = false;
    }

    // ======================= 运行时段 =======================

    static class Anim {
        JsonValue json;
        int frames = 1;
        float step = 1f;
        String loop = "reset";
        boolean auto = true;
        float[][] st;

        float[] state(int f) {
            if (st != null) {
                if (f < 0) f = 0;
                if (f >= st.length) f = st.length - 1;
                return st[f];
            }
            return animState(json, f);
        }
    }

    static class Layer {
        TextureRegion region;
        float x, y, sx = 1f, sy = 1f, rot, alpha = 1f;
        /**
         * 统一层级轴的数值（浮点，数值越大越靠上/后绘制）：
         * 底座 -1 / 主体 0 / 炮管 +1（合成层由用户自填任意小数，负数=主体之下）。
         * 以前 spec 里没有这个字段，运行时按数组顺序画 ⇒ 编辑器里的"层级"在游玩中完全无效。
         */
        float layer = 0f;
        /** 内建分贴图标记：""=用户自建层，base/barrel/mirror=引擎槽位并入的层（见 BUILTIN_*）。 */
        String builtin = "";
        /** 关于 Y 轴（垂直中轴）左右翻转：镜像分贴图复用炮管贴图，不另生成文件。 */
        boolean mirror;
        /** 固定层：不随炮塔旋转（底座原版行为）。 */
        boolean fixed;
        /** 混合模式："add"=加法混合（钻头外延发热 rim 用，做出发光感）；空串=普通混合。 */
        String blend = "";
        /** 乘法着色（缺省 1,1,1 = 原色）；镜像炮管用来还原原版 duo 的暗/亮双色。 */
        float tintR = 1f, tintG = 1f, tintB = 1f;
        Anim anim;
        TextureRegion stain; // 11/1 点染叠加层（同尺寸，只画"圆与贴图交集"内的目标色）
        TextureRegion stainFrom; // 11/1 点染起点色蒙版（圆内整块刷起点色，再叠目标色衰减层）
        Layer[] parts = new Layer[0];
    }

    static class Spec {
        Layer base;
        Layer[] layers = new Layer[0];
    }

    // ======================= 解析 =======================

    private void ensureSpec() {
        if (specDone) return;
        specDone = true;
        try {
            spec = parseSpec(modOf(name), animSpec);
        } catch (Throwable t) {
            spec = new Spec();
            Log.err("[AnimWall] animSpec 解析失败 @", t);
        }
    }

    static Spec parseSpec(String modName, String s) {
        Spec sp = new Spec();
        if (s == null || s.trim().isEmpty()) return sp;
        JsonValue root = new JsonReader().parse(s);
        if (root == null) return sp;

        JsonValue ba = root.get("baseAnim");
        if (ba != null && ba.child != null) {
            Layer b = new Layer();
            b.anim = compile(ba);
            b.stain = findRegion(modName, root.getString("baseStain", ""));
            b.stainFrom = findRegion(modName, root.getString("baseStainFrom", ""));
            sp.base = b;
        }

        JsonValue arr = root.get("layers");
        if (arr != null) {
            java.util.List<Layer> out = new java.util.ArrayList<>();
            for (JsonValue o : arr) {
                Layer l = new Layer();
                l.region = findRegion(modName, o.getString("tex", ""));
                if (l.region == null) continue;
                l.x = o.getFloat("x", 0f);
                l.y = o.getFloat("y", 0f);
                l.sx = o.getFloat("sx", 1f);
                l.sy = o.getFloat("sy", 1f);
                l.rot = o.getFloat("rot", 0f);
                l.alpha = o.getFloat("alpha", 1f);
                // 层级（统一层级轴，浮点数值大小直接比较）
                l.layer = o.getFloat("layer", LVL_DEFAULT);
                // 内建分贴图：底座 / 炮管 / 镜像。mirror 复用同一张 -top 贴图，
                // 在 region 副本上做 Y 轴（垂直中轴）左右翻转，绝不改 atlas 里的共享 region。
                l.builtin = o.getString("builtin", "");
                l.mirror = o.getBoolean("mirror", false);
                l.fixed = o.getBoolean("fixed", false);
                l.blend = o.getString("blend", "");
                float[] tint = parseTint(o.getString("tint", ""));
                l.tintR = tint[0]; l.tintG = tint[1]; l.tintB = tint[2];
                if (l.mirror) {
                    TextureRegion flipped = new TextureRegion(l.region);
                    flipped.flip(true, false);
                    l.region = flipped;
                }
                l.stain = findRegion(modName, o.getString("stain", ""));
                l.stainFrom = findRegion(modName, o.getString("stainFrom", ""));
                JsonValue an = o.get("anim");
                if (an != null && an.child != null) l.anim = compile(an);
                // parts 挂在动画节点里（texAnim.<贴图>.parts），与编辑器一致
                JsonValue pv = an == null ? null : an.get("parts");
                if (pv != null) {
                    java.util.List<Layer> ps = new java.util.ArrayList<>();
                    for (JsonValue p : pv) {
                        String nm = p.getString("name", "");
                        if (nm.isEmpty()) continue;
                        Layer lp = new Layer();
                        lp.region = findRegion(modName, nm);
                        if (lp.region == null) continue;
                        lp.x = p.getFloat("x", 0f);
                        lp.y = p.getFloat("y", 0f);
                        lp.sx = p.getFloat("sx", 1f);
                        lp.sy = p.getFloat("sy", 1f);
                        lp.rot = p.getFloat("rot", 0f);
                        lp.alpha = p.getFloat("alpha", 1f);
                        ps.add(lp);
                    }
                    l.parts = ps.toArray(new Layer[0]);
                }
                out.add(l);
            }
            // 按层级升序（浮点数值大小直接比较，负数=主体之下）；同层级保持数组原序（稳定排序）
            // ⇒ 运行时绘制顺序与编辑器预览完全一致（预览也按 layer 升序）。
            out.sort((a, b) -> Float.compare(a.layer, b.layer));
            sp.layers = out.toArray(new Layer[0]);
        }
        return sp;
    }

    /**
     * atlas 名解析。写进 spec 的名字已按 Mods.java:383 的规则算好
     * （modName + "-" + 文件名，文件名已带 mod 前缀时会重复，这是引擎真实行为）；
     * 这里再兜底试几种历史写法，避免旧数据（contentName+texName）整层消失。
     */
    static TextureRegion findRegion(String modName, String name) {
        if (name == null || name.isEmpty()) return null;
        TextureRegion r = Core.atlas.find(name);
        if (r.found()) return r;

        if (modName == null) modName = "";

        if (!modName.isEmpty() && !name.startsWith(modName + "-")) {
            r = Core.atlas.find(modName + "-" + name);
            if (r.found()) return r;
        }

        int h = name.indexOf('-');
        if (h > 0 && h < name.length() - 1) {
            // 旧数据 shape：contentName + "-" + texName（多一段），按最后一次 "-" 前缀试
            String tail = name.substring(h + 1);
            r = Core.atlas.find(tail);
            if (r.found()) return r;
        }
        return null;
    }

    static String modOf(String contentName) {
        int h = contentName == null ? -1 : contentName.indexOf('-');
        return h > 0 ? contentName.substring(0, h) : "";
    }

    /**
     * atlas region 名规则（_re_tf/mindustry/mod/Mods.java:382 的真实行为）：
     * 注册名 = modName + "-" + sprites 下文件名；文件名本身已带 "modName-" 前缀时不再叠。
     * 编辑器写 spec 与运行时兜底查找都走这一个函数，避免两处规则漂移。
     */
    public static String atlasNameFor(String modName, String texName) {
        if (texName == null || texName.isEmpty()) return "";
        if (modName == null || modName.isEmpty()) return texName;
        int hyphen = texName.indexOf('-');
        boolean already = hyphen >= 0 && hyphen < texName.length() - 1
                && texName.substring(hyphen + 1).startsWith(modName + "-");
        return (already ? "" : modName + "-") + texName;
    }

    static Anim compile(JsonValue j) {
        Anim a = new Anim();
        a.json = j;
        a.frames = Math.max(1, j.getInt("frameCount", 4));
        a.step = Math.max(1f, j.getFloat("frameStep", 1f));
        a.loop = j.getString("loop", "reset");
        // condition 不参与"是否播放"：编辑器预览（texAnimState）从不看 condition，恒播；
        // 运行时要与预览一致就也恒播，否则设了条件的动画会永远停在帧 0（看起来又像"不显示"）。
        // condition 原样留在 spec 里，作为将来"按键/点击/速度超阈值"真正事件触发的标记。
        a.auto = true;
        if (a.frames <= 4096) {
            a.st = new float[a.frames][];
            for (int f = 0; f < a.frames; f++) {
                a.st[f] = animState(j, f);
            }
        }
        return a;
    }

    /**
     * 已播放 tick 数。Time.time 本身就是 tick 单位（60fps 时每秒 +60），所以这里只做相减，
     * 不允许出现任何 ×60 / ÷60 —— 乘 60 会让动画快 60 倍（旧版 bug）。
     */
    public static int animTicks(float now, float start) {
        int t = (int) (now - start);
        return t < 0 ? 0 : t;
    }

    /** 帧索引：按 loop 决定播到末帧之后怎么走（pingpong 正反往复 / hold 停末帧 / 其它回到 0） */
    public static int frameFor(String loop, int frames, float step, int ticks) {
        int fc = Math.max(1, frames);
        if (fc == 1) return 0;
        int f = (int) (Math.max(0, ticks) / Math.max(1f, step));
        if (loop == null) loop = "reset";
        switch (loop) {
            case "hold":
            case "hold-reverse":
                // hold-reverse: 正向播到末帧后保持（与 hold 相同）；
                // 反向复原由炮塔/单位运行时在停火时驱动，墙体无开火概念所以等同 hold
                if (f > fc - 1) f = fc - 1;
                break;
            case "pingpong": {
                int c = 2 * (fc - 1);
                f = f % c;
                if (f >= fc) f = c - f;
                break;
            }
            default:
                f = f % fc;
                break;
        }
        if (f < 0) f = 0;
        if (f > fc - 1) f = fc - 1;
        return f;
    }

    // ======================= 绘制 =======================

    public class AnimWallBuild extends WallBuild {
        /** 首次绘制时刻（每个方块各自从头播，因此 hold 也能成立） */
        public float animStart = -1f;

        @Override
        public void draw() {
            ensureSpec();
            int ticks = 0;
            if (animStart < 0f) animStart = Time.time;
            // Time.time 单位是逻辑 tick（60fps 每秒 +60），绝不再乘 60（旧版 bug）。
            // 墙：drawBase=true 自己画主体贴图；其余方块在 AnimXBuild.draw() 里先 super.draw() 再叠加层。
            ticks = animTicks(Time.time, animStart);
            AnimWall.drawAll(this, spec, ticks, true);
        }
    }

    /**
     * 预览参数 → 世界绘制参数 {px, py, w, h, rot}。
     * 规则：编辑器 y 向下 / 世界 y 向上（取反）；1 贴图像素 = 0.25 世界单位（1 格=32px=8unit）；
     * 预览里 setRotation(+) 是屏幕顺时针，世界 CCW 为正 → 取负。
     */
    public static float[] worldXform(float x, float y, float bx, float by, float bsx, float bsy, float brot,
                                     float mx, float my, float sx, float sy, float rot, int tw, int th) {
        float px = x + (bx + mx) * PX;
        float py = y - (by + my) * PX;
        float w = tw * PX * bsx * sx;
        float h = th * PX * bsy * sy;
        return new float[]{px, py, w, h, -(brot + rot)};
    }

    // ======================= 钻头内建层运行时状态（预览=游玩同源） =======================
    // 钻头内建层（rotator/top/rim/item）绘制时需要钻头的运行时状态：
    // spinSprite 的旋转角、rim 的加热透明度、item 是否开采中着色。预览时 b 不是真正的 DrillBuild，
    // curDrillState 为 null ⇒ 走普通绘制（静态、恒播放动画），与「编辑器预览不看 condition 恒播」一致。

    /** 一次 drawAll 期间当前方块的钻头状态；非钻头或预览时为 null。 */
    static DrillState curDrillState = null;

    static class DrillState {
        float warmup;
        float timeDrilled;
        float rotateSpeed;
        boolean drawSpinSprite;
        boolean drawRim;
        boolean drawMineItem;
        float heatR, heatG, heatB;
        Item dominantItem;
        float[] itemTint;
    }

    /** 从真正的钻头 build 取运行时状态（字段均为 public，跨包可访问）。 */
    static DrillState drillStateOf(Drill.DrillBuild b) {
        DrillState d = new DrillState();
        d.warmup = b.warmup;
        d.timeDrilled = b.timeDrilled;
        Drill blk = (Drill) b.block;
        d.rotateSpeed = blk.rotateSpeed;
        d.drawSpinSprite = blk.drawSpinSprite;
        d.drawRim = blk.drawRim;
        d.drawMineItem = blk.drawMineItem;
        d.heatR = blk.heatColor.r;
        d.heatG = blk.heatColor.g;
        d.heatB = blk.heatColor.b;
        d.dominantItem = b.dominantItem;
        if (b.dominantItem != null) {
            d.itemTint = new float[]{b.dominantItem.color.r, b.dominantItem.color.g, b.dominantItem.color.b};
        }
        return d;
    }

    /** 是否为钻头内建层（rotator/top/rim/item）。 */
    public static boolean isDrillBuiltin(Layer l) {
        if (l == null) return false;
        return l.builtin.equals(BUILTIN_ROTATOR) || l.builtin.equals(BUILTIN_TOP)
            || l.builtin.equals(BUILTIN_RIM) || l.builtin.equals(BUILTIN_ITEM);
    }

    /** spec 是否含有任意钻头内建层（用于 AnimDrill 决定是否接管原生 4 部件绘制）。 */
    public static boolean hasDrillBuiltinLayers(Spec spec) {
        if (spec == null || spec.layers == null) return false;
        for (Layer l : spec.layers) {
            if (isDrillBuiltin(l)) return true;
        }
        return false;
    }

    /** 钻头专属动画条件是否满足（"开始挖掘"/"挖掘的条件"）。预览/非钻头恒真（与现有 condition 不门控一致）。 */
    static boolean drillCondSatisfied(String cond, DrillState ds) {
        if (ds == null) return true;
        if ("开始挖掘".equals(cond)) return ds.warmup > 0.02f;            // 钻头开始挖掘（升温/钻探中）
        if ("挖掘的条件".equals(cond)) return ds.dominantItem != null && ds.warmup > 0.02f; // 确在开采某矿物
        return true;
    }

    // ======================= 共享绘制（所有动画子类复用，预览=游玩同源） =======================

    /**
     * 把 Spec 画到世界：drawBase=true 时先画主体贴图（带 baseAnim 或静态），再逐层画 texLayers + parts + 点染。
     * drawBase=false 时只画层（主体已由调用方 super.draw() 画出，用于保留原生方块渲染的方块类）。
     *
     * 【统一层级轴】层级 < LVL_BODY(0) 的层画在主体之下（底座与主体之间），
     * 其余画在主体之上；段内按层级升序（parseSpec 已排好）。与炮塔链、编辑器预览同源。
     */
    /**
     * 把 Spec 画到世界：drawBase=true 时先画主体贴图（带 baseAnim 或静态），再逐层画 texLayers + parts + 点染。
     * drawBase=false 时只画层（主体已由调用方 super.draw() 画出，用于保留原生方块渲染的方块类）。
     *
     * 【统一层级轴】层级 < LVL_BODY(0) 的层画在主体之下（底座与主体之间），
     * 其余画在主体之上；段内按层级升序（parseSpec 已排好）。与炮塔链、编辑器预览同源。
     * 内部拆成 drawBelowBody / drawAboveBody 两段，供需要在原生主体【之前】绘制底座的块
     * （如质量驱动器：先画合成底座，再 super.draw 原生旋转头，保证底座在头之下，z 顺序与原版一致）。
     */
    public static void drawAll(Building b, Spec spec, int ticks, boolean drawBase) {
        if (spec == null) return;
        // 钻头内建层需要方块的运行时状态；预览（非钻头 build）/ 其它方块为 null ⇒ 走普通绘制。
        DrillState prev = curDrillState;
        curDrillState = (b instanceof Drill.DrillBuild) ? drillStateOf((Drill.DrillBuild) b) : null;
        try {
            drawBelowBody(b, spec, ticks);
            if (drawBase) {
                if (spec.base != null && spec.base.anim != null) {
                    drawLayer(b, b.block.region, 0f, 0f, 1f, 1f, 0f, 1f, spec.base.anim, spec.base.stain, spec.base.stainFrom, ticks,
                            spec.base.tintR, spec.base.tintG, spec.base.tintB, false);
                } else {
                    Draw.rect(b.block.region, b.x, b.y);
                }
            }
            drawAboveBody(b, spec, ticks);
        } finally {
            curDrillState = prev;
        }
    }

    /** 画主体之下的合成层（层级 < LVL_BODY）。可独立调用：如质量驱动器先画合成底座，再 super.draw 原生主体。 */
    public static void drawBelowBody(Building b, Spec spec, int ticks) {
        if (spec == null || spec.layers == null) return;
        DrillState prev = curDrillState;
        curDrillState = (b instanceof Drill.DrillBuild) ? drillStateOf((Drill.DrillBuild) b) : null;
        try {
            for (Layer l : spec.layers) {
                if (l.layer >= LVL_BODY) continue;
                drawLayerWithParts(b, l, ticks);
            }
        } finally {
            curDrillState = prev;
        }
    }

    /** 画主体之上的合成层（层级 >= LVL_BODY）。可独立调用：如质量驱动器 super.draw 原生主体之后再画上层。 */
    public static void drawAboveBody(Building b, Spec spec, int ticks) {
        if (spec == null || spec.layers == null) return;
        DrillState prev = curDrillState;
        curDrillState = (b instanceof Drill.DrillBuild) ? drillStateOf((Drill.DrillBuild) b) : null;
        try {
            for (Layer l : spec.layers) {
                if (l.layer < LVL_BODY) continue;
                drawLayerWithParts(b, l, ticks);
            }
        } finally {
            curDrillState = prev;
        }
    }

    /** 画一层及其 parts（parts 挂在层的动画节点里，与编辑器一致）。 */
    private static void drawLayerWithParts(Building b, Layer l, int ticks) {
        // 钻头内建层：交由 drawDrillLayer 叠加原生动态行为（旋转/发热/采矿）
        if (isDrillBuiltin(l) && curDrillState != null) {
            drawDrillLayer(b, l, ticks, curDrillState);
            return;
        }
        drawLayer(b, l.region, l.x, l.y, l.sx, l.sy, l.rot, l.alpha, l.anim, l.stain, l.stainFrom, ticks,
                l.tintR, l.tintG, l.tintB, "add".equals(l.blend));
        for (Layer p : l.parts) {
            drawLayer(b, p.region, l.x + p.x, l.y + p.y, l.sx * p.sx, l.sy * p.sy,
                    l.rot + p.rot, l.alpha * p.alpha, null, null, null, ticks,
                    p.tintR, p.tintG, p.tintB, false);
        }
    }

    static void drawLayer(Building b, TextureRegion tr, float bx, float by, float bsx, float bsy, float brot, float balpha,
                       Anim anim, TextureRegion stain, TextureRegion stainFrom, int ticks,
                       float tintR, float tintG, float tintB, boolean additive) {
        if (tr == null || !tr.found()) return;
        float mx = 0f, my = 0f, sx = 1f, sy = 1f, rot = 0f, cr = 1f, cg = 1f, cb = 1f, ca = 1f;
        if (anim != null) {
            int f = anim.auto ? frameFor(anim.loop, anim.frames, anim.step, ticks) : 0;
            float[] st = anim.state(f);
            mx = st[0];
            my = st[1];
            sx = st[2];
            sy = st[3];
            rot = st[4];
            cr = st[5];
            cg = st[6];
            cb = st[7];
            ca = st[8];
        }
        // 编辑器坐标 y 向下 → 世界 y 向上取反；1 贴图像素 = 0.25 世界单位
        float[] xf = worldXform(b.x, b.y, bx, by, bsx, bsy, brot,
                mx, my, sx, sy, rot, tr.width, tr.height);
        if (xf[2] <= 0f || xf[3] <= 0f) return;
        if (stain != null && stain.found()) {
            // 11/1 点染：主体只画本色；若配了起点色，先把"圆内"整块刷成起点色，再叠目标色衰减层
            // -> 圆内=起点色→终点色按距离过渡，圆外=原图原色（与整体变色区分）
            if (additive) Draw.blend(Blending.additive);
            Draw.color(tintR, tintG, tintB, ca * balpha);
            Draw.rect(tr, xf[0], xf[1], xf[2], xf[3], xf[4]);
            if (stainFrom != null && stainFrom.found()) {
                Draw.color(tintR, tintG, tintB, ca * balpha);
                Draw.rect(stainFrom, xf[0], xf[1], xf[2], xf[3], xf[4]);
            }
            Draw.color(cr * tintR, cg * tintG, cb * tintB, ca * balpha);
            Draw.rect(stain, xf[0], xf[1], xf[2], xf[3], xf[4]);
            if (additive) Draw.blend();
        } else {
            if (additive) Draw.blend(Blending.additive);
            Draw.color(cr * tintR, cg * tintG, cb * tintB, ca * balpha);
            Draw.rect(tr, xf[0], xf[1], xf[2], xf[3], xf[4]);
            if (additive) Draw.blend();
        }
        Draw.color(1f, 1f, 1f, 1f);
    }

    /**
     * 钻头内建层绘制：在层记录的基础变换（x/y/sx/sy/rot/层级/动画）之上，叠加钻头原版动态行为。
     *
     * 【11/8 三修：进图看不到钻头部件】以前把 drawSpinSprite / drawRim / drawMineItem 当成「是否绘制」的门，
     * 而这三键在新生成钻头里默认全是 false（原版 Drill 只把 drawRim 当绘制门，drawSpinSprite 只切换
     * spinSprite/rect 两种画法，drawMineItem 才是矿物图标的门），于是进图只剩底板 + top。
     * 现在 4 个部件已由用户「多贴图（合成层）」接管，绘制不再受这三键门控 —— 原版 Drill.draw() 的真实规则：
     *   · rotator：无论如何都画，转角 = timeDrilled * rotateSpeed（timeDrilled 只在开采时累积 ⇒ 停下时角度冻结）；
     *   · rim：加法混合发光，冷机保留底光 RIM_IDLE_ALPHA，开采中按 warmup 脉动增强到 1；
     *   · item：dominantItem == null（脚底下没矿）不画，否则着矿物色；
     *   · top：静态覆盖，永远画。
     */
    private static void drawDrillLayer(Building b, Layer l, int ticks, DrillState ds) {
        switch (l.builtin) {
            case BUILTIN_ROTATOR:
                // 原版两条分支（spinSprite / rect）都会转，差别只是贴图采样方式 ⇒ 这里统一按转角绘制。
                drawLayer(b, l.region, l.x, l.y, l.sx, l.sy, l.rot + ds.timeDrilled * ds.rotateSpeed,
                        l.alpha, l.anim, l.stain, l.stainFrom, ticks, l.tintR, l.tintG, l.tintB, "add".equals(l.blend));
                break;
            case BUILTIN_RIM: {
                // 原版：alpha = warmup * 0.6 * (0.7 + |sin(Time.time, 3, 0.3)|)，加法混合 + heatColor。
                // 11/8：外延发热已经是用户自己摆的分贴图，冷机时整块不画等于「贴图丢了」（用户反馈），
                // 因此保留一层固定的底光 RIM_IDLE_ALPHA，开采中再按 warmup 脉动增强。
                // 编辑器预览用同一公式（ContentPreviewUI.tickDrillMining），保证预览=游玩同源。
                float sA = 0.3f;
                float pulse = 1f - sA + Mathf.absin(Time.time, 3f, sA);      // 0.7 .. 1.3
                float a = l.alpha * Mathf.clamp(RIM_IDLE_ALPHA + (1f - RIM_IDLE_ALPHA) * ds.warmup * pulse, 0f, 1f);
                drawLayer(b, l.region, l.x, l.y, l.sx, l.sy, l.rot, a, l.anim, l.stain, l.stainFrom, ticks,
                        rimHeatMix(ds.heatR) * l.tintR, rimHeatMix(ds.heatG) * l.tintG, rimHeatMix(ds.heatB) * l.tintB, true);
                break;
            }
            case BUILTIN_ITEM: {
                if (ds.dominantItem == null) return;
                float r = ds.itemTint == null ? l.tintR : ds.itemTint[0];
                float g = ds.itemTint == null ? l.tintG : ds.itemTint[1];
                float bl = ds.itemTint == null ? l.tintB : ds.itemTint[2];
                drawLayer(b, l.region, l.x, l.y, l.sx, l.sy, l.rot, l.alpha, l.anim, l.stain, l.stainFrom, ticks,
                        r, g, bl, "add".equals(l.blend));
                break;
            }
            case BUILTIN_TOP:
            default:
                drawLayer(b, l.region, l.x, l.y, l.sx, l.sy, l.rot, l.alpha, l.anim, l.stain, l.stainFrom, ticks,
                        l.tintR, l.tintG, l.tintB, "add".equals(l.blend));
                break;
        }
    }

    // ======================= 求值（与 AnimEditUI 同源，逐字对齐） =======================

    /** 逐帧动画状态 {mx,my,sx,sy,rot,r,g,b,a} —— 与 AnimEditUI.texAnimState 完全一致 */
    public static float[] animState(JsonValue anim, int f) {
        float[] st = {0f, 0f, 1f, 1f, 0f, 1f, 1f, 1f, 1f};
        if (anim == null) return st;
        JsonValue kfs = anim.get("kf");
        // arc JsonValue.size 不随 addChild 更新（链表维护），用 child 判断非空
        boolean hasKf = kfs != null && kfs.child != null;
        if (hasKf) {
            st[0] = kfVal(kfs, f, "mx", 0f);
            st[1] = kfVal(kfs, f, "my", 0f);
            st[2] = kfVal(kfs, f, "sx", 1f);
            st[3] = kfVal(kfs, f, "sy", 1f);
            st[4] = kfVal(kfs, f, "rot", 0f);
            st[5] = kfVal(kfs, f, "r", 1f);
            st[6] = kfVal(kfs, f, "g", 1f);
            st[7] = kfVal(kfs, f, "b", 1f);
            st[8] = kfVal(kfs, f, "a", 1f);
        }
        if (!hasKf) {
            JsonValue tracks = anim.get("tracks");
            if (tracks != null) {
                int fc = Math.max(anim.getInt("frameCount", 4), 2);
                evalDim(tracks, fc, f, "x", "endX", 0f, 0, st);
                evalDim(tracks, fc, f, "y", "endY", 0f, 1, st);
                evalDim(tracks, fc, f, "sx", "endSx", 1f, 2, st);
                evalDim(tracks, fc, f, "sy", "endSy", 1f, 3, st);
                evalDim(tracks, fc, f, "rot", "endRot", 0f, 4, st);
                evalDim(tracks, fc, f, "r", "endR", 1f, 5, st);
                evalDim(tracks, fc, f, "g", "endG", 1f, 6, st);
                evalDim(tracks, fc, f, "b", "endB", 1f, 7, st);
                evalDim(tracks, fc, f, "a", "endA", 1f, 8, st);
            }
        }
        return st;
    }

    static boolean dimBelongs(String tp, String dim) {
        if (tp.equals("move")) {
            return dim.equals("x") || dim.equals("y");
        } else if (tp.equals("scale")) {
            return dim.equals("sx") || dim.equals("sy");
        } else if (tp.equals("rotate")) {
            return dim.equals("rot");
        } else if (tp.equals("color")) {
            return dim.equals("r") || dim.equals("g") || dim.equals("b") || dim.equals("a");
        }
        return false;
    }

    static boolean trackAffectsDim(JsonValue tr, String dim, String endKey) {
        if (tr.get(endKey) != null) return true;
        if (tr.get("amount") == null) return false;
        String tp = tr.getString("type", "move");
        if (tp.equals("move")) {
            if (tr.get("dirAng") != null) return dim.equals("x") || dim.equals("y");
            String d = tr.getString("dir", "right");
            if (dim.equals("x")) return d.equals("right") || d.equals("left");
            if (dim.equals("y")) return d.equals("up") || d.equals("down");
            return false;
        }
        if (tp.equals("scale")) return dim.equals("sx") || dim.equals("sy");
        if (tp.equals("rotate")) return dim.equals("rot");
        return false;
    }

    static float trackEndVal(JsonValue tr, String endKey, float def) {
        if (tr.get(endKey) != null) return tr.getFloat(endKey, def);
        if (tr.get("amount") == null) return def;
        float amt = Math.max(Math.abs(tr.getFloat("amount", 1f)), 0.001f);
        String tp = tr.getString("type", "move");
        if (tp.equals("move")) {
            if (tr.get("dirAng") != null) {
                float rad = (float) Math.toRadians(tr.getFloat("dirAng", 0f));
                if (endKey.equals("endX")) return amt * (float) Math.cos(rad);
                if (endKey.equals("endY")) return amt * (float) Math.sin(rad);
                return def;
            }
            String d = tr.getString("dir", "right");
            if (endKey.equals("endX")) return d.equals("right") ? amt : (d.equals("left") ? -amt : def);
            if (endKey.equals("endY")) return d.equals("down") ? amt : (d.equals("up") ? -amt : def);
            return def;
        }
        if (tp.equals("scale")) {
            String d = tr.getString("dir", "in");
            return def * (d.equals("in") ? amt : 1f / amt);
        }
        if (tp.equals("rotate")) {
            return tr.getString("dir", "cw").equals("cw") ? amt : -amt;
        }
        return def;
    }

    static void evalDim(JsonValue tracks, int fc, int f, String dim, String endKey, float def, int idx, float[] st) {
        java.util.ArrayList<JsonValue> segs = new java.util.ArrayList<>();
        for (JsonValue tr : tracks) {
            if (!tr.getBoolean("enabled", false)) continue;
            // 钻头专属条件（开始挖掘/挖掘的条件）门控：条件不满足时该动作本维度不生效（预览恒真，见 drillCondSatisfied）
            String cond = tr.getString("condition", "");
            if (!cond.isEmpty() && !drillCondSatisfied(cond, curDrillState)) continue;
            String tp = tr.getString("type", "move");
            if (dimBelongs(tp, dim)) segs.add(tr);
        }
        if (segs.isEmpty()) return;

        boolean hasTarget = false;
        for (JsonValue s : segs) {
            if (s.get("targetFrame") != null || s.get("startFrame") != null) {
                hasTarget = true;
                break;
            }
        }

        if (!hasTarget) {
            // 旧行为：每轨独立（速度*f + 0.5*加速度*f² → 目的值 → 循环）
            for (JsonValue tr : segs) {
                if (!trackAffectsDim(tr, dim, endKey)) continue;
                String loop = tr.getString("loop", "pingpong");
                float speed = tr.getFloat("speed", 1f), accel = tr.getFloat("accel", 0f);
                float endVal = trackEndVal(tr, endKey, def);
                float raw = easeVal(def, Math.abs(endVal), speed, accel, f, loop);
                st[idx] = (dim.equals("rot") && tr.getString("dir", "cw").equals("ccw")) ? -raw : raw;
            }
            return;
        }

        // 串联：按 (起始帧, 目的帧) 排序；每轨区间 [startFrame, targetFrame]，起点值=前驱目的值
        for (int i = 1; i < segs.size(); i++) {
            JsonValue a = segs.get(i - 1), b = segs.get(i);
            int sa = a.getInt("startFrame", 0), sb = b.getInt("startFrame", 0);
            int ta = a.getInt("targetFrame", fc - 1), tb = b.getInt("targetFrame", fc - 1);
            if (sb < sa || (sb == sa && tb < ta)) {
                segs.set(i - 1, b);
                segs.set(i, a);
                i = 1;
            }
        }
        float startVal = def;
        for (JsonValue tr : segs) {
            if (!trackAffectsDim(tr, dim, endKey)) continue;
            int startF = tr.getInt("startFrame", 0);
            int endF = tr.getInt("targetFrame", fc - 1);
            if (endF < startF) endF = startF;
            if (endF > fc - 1) endF = fc - 1;
            float endVal = trackEndVal(tr, endKey, def);
            if (dim.equals("rot")) {
                endVal = tr.getString("dir", "cw").equals("ccw") ? -Math.abs(endVal) : Math.abs(endVal);
            }
            if (f < startF) {
                st[idx] = startVal;
                return;
            }
            if (f <= endF) {
                int len = endF - startF;
                float t = len <= 0 ? 1f : (float) (f - startF) / (float) len;
                float speed = tr.getFloat("speed", 1f), accel = tr.getFloat("accel", 0f);
                float pos = easePos(t, len, speed, accel, tr.getString("loop", "pingpong"));
                pos = easeCurve(pos, tr.getString("ease", "linear")); // 11/1：变色速率曲线（与帧率无关，预览=游玩同源）
                st[idx] = startVal + (endVal - startVal) * pos;
                return;
            }
            startVal = endVal;
        }
        st[idx] = startVal;
    }

    /** 11/1：插值速率曲线（0..1 -> 0..1，两端必达）：linear=线性；quad=y=x²（先慢后快）；sqrt=y=√x（先快后慢） */
    static float easeCurve(float pos, String mode) {
        if (pos <= 0f) return 0f;
        if (pos >= 1f) return 1f;
        if ("quad".equals(mode)) return pos * pos;
        if ("sqrt".equals(mode)) return (float) Math.sqrt(pos);
        return pos;
    }

    /** 段内归一化 0..1：位移=speed*(t*len)+0.5*accel*(t*len)²，按段末位移归一（段末必达目的值） */
    static float easePos(float t, int len, float speed, float accel, String loop) {
        float L = len;
        float maxRaw = speed * L + 0.5f * accel * L * L;
        float raw = speed * t * L + 0.5f * accel * t * L * t * L;
        float pos = maxRaw == 0f ? t : raw / maxRaw;
        if (pos < 0f) pos = 0f;
        if (pos > 1f) pos = 1f;
        return pos;
    }

    /** 便捷关键帧求值：速度逐帧线性 + 加速度（0.5*a*f²），到终点后按循环 */
    static float easeVal(float start, float end, float speed, float accel, int f, String loop) {
        float total = end - start;
        if (total == 0f) return start;
        float t = speed * f + 0.5f * accel * f * f;
        float p = t / total;
        if (loop.equals("pingpong")) {
            p = 1f - Math.abs((p % 2f) - 1f);
        } else if (loop.equals("hold")) {
            if (p > 1f) p = 1f;
            else if (p < 0f) p = 0f;
        } else {
            p = p % 1f;
            if (p < 0f) p += 1f;
        }
        return start + total * p;
    }

    static float kfVal(JsonValue kfs, int f, String key, float def) {
        JsonValue before = null, after = null;
        for (JsonValue k : kfs) {
            int kf = k.getInt("f", -1);
            if (kf < 0) continue;
            if (kf <= f && (before == null || kf > before.getInt("f", -1))) before = k;
            if (kf >= f && (after == null || kf < after.getInt("f", -1))) after = k;
        }
        if (before == null && after == null) return def;
        if (before == null) return after.getFloat(key, def);
        if (after == null) return before.getFloat(key, def);
        if (before == after) return before.getFloat(key, def);
        int f0 = before.getInt("f", 0), f1 = after.getInt("f", 0);
        float v0 = before.getFloat(key, def), v1 = after.getFloat(key, def);
        if (f1 == f0) return v1;
        return v0 + (v1 - v0) * (f - f0) / (f1 - f0);
    }
}
