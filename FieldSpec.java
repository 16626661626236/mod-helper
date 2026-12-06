package newtest;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.scene.ui.layout.Scl;
import arc.struct.FloatSeq;
import arc.util.Time;
import arc.util.serialization.JsonValue;
import mindustry.Vars;
import mindustry.graphics.Layer;
import mindustry.type.StatusEffect;

/**
 * 场域的单场定义。方块（TripleBuffProjector）与武器（FieldWeapon）共用同一份数据。
 *
 * 序列化方式：java 字段里只放 String[]（fieldSpecs），每个元素是一条
 * "k=v;k=v" 的紧凑记录。ContentParser 对 String[] 是原生支持的，
 * 这样不依赖自定义对象的反射解析，生成到别的 mod 里也能稳定读出来。
 */
public class FieldSpec {

    public static final float TILE = 8f;

    public int shape = 1;          // 0=圆 1=正多边形 2=方形
    public int sides = 6;          // 3..12
    public float radius = 110f;    // 世界像素
    public float rotation = 0f;    // 度
    public float offsetX = 0f;     // 相对方块/单位中心的像素偏移
    public float offsetY = 0f;

    /** 默认就是盾场：空场（零效果）在游戏里只会画一圈没有作用的轮廓，等于自带一个无意义场。 */
    public boolean shield = true;
    public float shieldHealth = 700f;
    /** 轮廓外形开关：true=圆弧（圆），false=直边（方→方形，圆/多边→按边数正多边形）。
     *  场域轮廓与盾壳轮廓都受它控制；命中判定仍按 shape。 */
    public boolean shieldCurve = false;

    public boolean heal = false;
    public float healPercent = 3f; // 每秒回复最大生命的百分比
    /** 治愈血量：每秒固定回复的 HP（与 healPercent 叠加：最大生命×百分比 + 这个固定值）。 */
    public float healAmount = 0f;
    /** 0=方块 1=单位 2=两者都治。默认跟随内容：方块场治方块，武器场治单位。 */
    public int healTarget = 0;

    public boolean speed = false;
    public float speedBoost = 1.5f; // 1.5 = +50%
    /** 0=方块 1=单位 2=两者都加速。默认跟随内容：方块场加速方块，武器场加速单位。 */
    public int speedTarget = 0;

    public boolean status = false;
    public String statusName = "";
    public float statusDuration = 5f; // 秒
    public int statusTarget = 0;      // 0=敌方 1=友方 2=全部

    /** 运行时缓存，不写进 json。 */
    private transient StatusEffect cachedEffect;

    public FieldSpec() {
    }

    public static FieldSpec defaults(float radiusTiles) {
        return defaults(radiusTiles, 0);
    }

    /** radiusTiles + 默认作用对象（0=方块 1=单位），治愈/加速都先跟随内容类型。 */
    public static FieldSpec defaults(float radiusTiles, int defaultTarget) {
        FieldSpec f = new FieldSpec();
        f.radius = Math.max(8f, radiusTiles * TILE);
        f.healTarget = clampTarget(defaultTarget);
        f.speedTarget = clampTarget(defaultTarget);
        return f;
    }

    public static FieldSpec of(int shape, int sides, float radius, float rotation, float offsetX, float offsetY,
                               boolean shield, float shieldHealth,
                               boolean heal, float healPercent,
                               boolean speed, float speedBoost,
                               boolean status, String statusName, float statusDuration, int statusTarget) {
        FieldSpec f = new FieldSpec();
        f.shape = clampShape(shape);
        f.sides = clampSides(sides);
        f.radius = Math.max(0f, radius);
        f.rotation = rotation;
        f.offsetX = offsetX;
        f.offsetY = offsetY;
        f.shield = shield;
        f.shieldHealth = Math.max(1f, shieldHealth);
        f.heal = heal;
        f.healPercent = Math.max(0f, healPercent);
        f.speed = speed;
        f.speedBoost = Math.max(0f, speedBoost);
        f.status = status;
        f.statusName = statusName == null ? "" : statusName;
        f.statusDuration = Math.max(0f, statusDuration);
        f.statusTarget = statusTarget < 0 ? 0 : (statusTarget > 2 ? 2 : statusTarget);
        return f;
    }

    public static int clampTarget(int v) {
        return v < 0 ? 0 : (v > 2 ? 2 : v);
    }

    /** 老方块 json（单个场）→ FieldSpec，用于历史内容兼容。 */
    public static FieldSpec fromBlockJson(JsonValue root) {
        int sides = root.getInt("fieldSides", root.getInt("sides", 6));
        FieldSpec f = of(root.getInt("fieldShape", 1), sides,
            root.getFloat("radius", 110f),
            root.getFloat("fieldRotation", root.getFloat("shieldRotation", 0f)),
            0f, 0f,
            root.getBoolean("enableShield", true), root.getFloat("shieldHealth", 700f),
            root.getBoolean("enableMend", true), root.getFloat("healPercent", 3f),
            root.getBoolean("enableOverdrive", true), root.getFloat("speedBoost", 1.5f),
            root.getBoolean("enableStatus", false), root.getString("fieldStatus", ""),
            root.getFloat("fieldStatusDuration", 300f) / 60f, root.getInt("fieldStatusTarget", 0));
        f.healTarget = clampTarget(root.getInt("healTarget", 0));
        f.speedTarget = clampTarget(root.getInt("speedTarget", 0));
        return f;
    }

    /** 老武器 json（单场）→ FieldSpec。 */
    public static FieldSpec fromWeaponJson(JsonValue w) {
        int sides = w.getInt("fieldSides", w.getInt("sides", 6));
        FieldSpec f = of(w.getInt("fieldShape", 0), sides,
            w.getFloat("fieldRadius", 60f), w.getFloat("fieldRotation", 0f),
            0f, 0f,
            w.getBoolean("enableShield", true), 700f,
            w.getBoolean("enableHeal", false), w.getFloat("healPercent", 2f),
            w.getBoolean("enableSpeed", false), w.getFloat("speedBoost", 1.5f),
            w.getBoolean("enableStatus", false), w.getString("fieldStatus", ""),
            w.getFloat("fieldStatusDuration", 120f) / 60f, w.getInt("fieldStatusTarget", 1));
        f.healTarget = clampTarget(w.getInt("healTarget", 1));
        f.speedTarget = clampTarget(w.getInt("speedTarget", 1));
        return f;
    }

    public boolean anyEffect() {
        return shield || heal || speed || status;
    }

    /** 场是否在运行时应被保留：只看几何（半径>0.5）。
     *  11/20 修复：旧版要求 anyEffect()，导致「只画形状、不勾任何效果」的场在加载时被丢弃、
     *  进图后 FieldAbility/TripleBuffProjector 直接过滤掉，表现为「编辑页能看见、游戏里不显示、重开页面也丢」。 */
    public boolean anyVisible() {
        return radius > 0.5f;
    }

    public int clampedSides() {
        return clampSides(sides);
    }

    public boolean inside(float cx, float cy, float px, float py) {
        return insideRadius(shape, sides, rotation, radius, cx, cy, px, py);
    }

    public static boolean insideRadius(int shape, int sides, float rotation, float radius,
                                       float cx, float cy, float px, float py) {
        if (radius <= 0.5f) return false;
        float dx = px - cx, dy = py - cy;

        if (shape == 0) return dx * dx + dy * dy <= radius * radius;

        if (shape == 2) {
            float r = -rotation * Mathf.degRad;
            float cos = Mathf.cos(r), sin = Mathf.sin(r);
            float lx = dx * cos - dy * sin;
            float ly = dx * sin + dy * cos;
            return Math.abs(lx) <= radius && Math.abs(ly) <= radius;
        }

        int n = clampSides(sides);
        float apothem = radius * Mathf.cos(Mathf.pi / n);
        float rot = rotation * Mathf.degRad;
        for (int i = 0; i < n; i++) {
            float ang = rot + (i + 0.5f) * Mathf.pi * 2f / n;
            if (dx * Mathf.cos(ang) + dy * Mathf.sin(ang) > apothem + 0.001f) return false;
        }
        return true;
    }

    public StatusEffect effect() {
        String name = statusName == null ? "" : statusName.trim();
        if (name.isEmpty()) return null;
        if (cachedEffect != null && cachedEffect.name.equals(name)) return cachedEffect;
        for (StatusEffect e : Vars.content.statusEffects()) {
            if (e.name.equals(name)) {
                cachedEffect = e;
                return e;
            }
        }
        return null;
    }

    public float colorR() {
        float sum = 0f, n = 0f;
        if (shield) { sum += 0.35f; n++; }
        if (heal) { sum += 0.45f; n++; }
        if (speed) { sum += 1.00f; n++; }
        if (status) { sum += 0.78f; n++; }
        return n == 0f ? 0.85f : sum / n;
    }

    public float colorG() {
        float sum = 0f, n = 0f;
        if (shield) { sum += 0.72f; n++; }
        if (heal) { sum += 0.95f; n++; }
        if (speed) { sum += 0.66f; n++; }
        if (status) { sum += 0.56f; n++; }
        return n == 0f ? 0.85f : sum / n;
    }

    public float colorB() {
        float sum = 0f, n = 0f;
        if (shield) { sum += 1.00f; n++; }
        if (heal) { sum += 0.55f; n++; }
        if (speed) { sum += 0.32f; n++; }
        if (status) { sum += 1.00f; n++; }
        return n == 0f ? 0.85f : sum / n;
    }

    public String encode() {
        StringBuilder b = new StringBuilder(96);
        b.append("shape=").append(shape)
            .append(";sides=").append(sides)
            .append(";r=").append(num(radius))
            .append(";rot=").append(num(rotation))
            .append(";x=").append(num(offsetX))
            .append(";y=").append(num(offsetY))
            .append(";sh=").append(shield ? 1 : 0)
            .append(";shh=").append(num(shieldHealth))
            .append(";shc=").append(shieldCurve ? 1 : 0)
            .append(";he=").append(heal ? 1 : 0)
            .append(";hp=").append(num(healPercent))
            .append(";ha=").append(num(healAmount))
            .append(";ht=").append(healTarget)
            .append(";sp=").append(speed ? 1 : 0)
            .append(";sb=").append(num(speedBoost))
            .append(";spt=").append(speedTarget)
            .append(";st=").append(status ? 1 : 0)
            .append(";sn=").append(clean(statusName))
            .append(";sd=").append(num(statusDuration))
            .append(";stt=").append(statusTarget);
        return b.toString();
    }

    public static FieldSpec parse(String spec) {
        if (spec == null) return null;
        String s = spec.trim();
        if (s.isEmpty()) return null;

        FieldSpec f = new FieldSpec();
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String k = part.substring(0, eq).trim();
            String v = part.substring(eq + 1).trim();
            try {
                switch (k) {
                    case "shape" -> f.shape = clampShape(Integer.parseInt(v));
                    case "sides" -> f.sides = clampSides(Integer.parseInt(v));
                    case "r" -> f.radius = Math.max(0f, Float.parseFloat(v));
                    case "rot" -> f.rotation = Float.parseFloat(v);
                    case "x" -> f.offsetX = Float.parseFloat(v);
                    case "y" -> f.offsetY = Float.parseFloat(v);
                    case "sh" -> f.shield = parseInt(v) != 0;
                    case "shh" -> f.shieldHealth = Math.max(1f, Float.parseFloat(v));
                    case "shc" -> f.shieldCurve = parseInt(v) != 0;
                    case "he" -> f.heal = parseInt(v) != 0;
                    case "hp" -> f.healPercent = Math.max(0f, Float.parseFloat(v));
                    case "ha" -> f.healAmount = Math.max(0f, Float.parseFloat(v));
                    case "ht" -> f.healTarget = clampTarget(parseInt(v));
                    case "sp" -> f.speed = parseInt(v) != 0;
                    case "sb" -> f.speedBoost = Math.max(0f, Float.parseFloat(v));
                    case "spt" -> f.speedTarget = clampTarget(parseInt(v));
                    case "st" -> f.status = parseInt(v) != 0;
                    case "sn" -> f.statusName = v;
                    case "sd" -> f.statusDuration = Math.max(0f, Float.parseFloat(v));
                    case "stt" -> f.statusTarget = Math.max(0, Math.min(2, parseInt(v)));
                    default -> {
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return f;
    }

    public static int clampShape(int v) {
        return v < 0 ? 0 : (v > 2 ? 2 : v);
    }

    public static int clampSides(int v) {
        return v < 3 ? 3 : (v > 12 ? 12 : v);
    }

    private static int parseInt(String v) {
        try {
            return Integer.parseInt(v);
        } catch (Exception e) {
            return (int) Float.parseFloat(v);
        }
    }

    private static String clean(String v) {
        if (v == null) return "";
        return v.replace(';', '_').replace('=', '_').trim();
    }

    private static String num(float v) {
        if (Math.abs(v - Math.round(v)) < 0.0001f) return Integer.toString(Math.round(v));
        return Float.toString(Mathf.round(v * 100f) / 100f);
    }

    /** 供运行时（单位场 / 武器场）用的形状绘制。坐标/半径都是世界像素。
     *  fill 按 shape（命中判定用的就是它）；轮廓按 curve 二选一：开=直边弯成波浪线（strokeWave），
     *  关=strokeShell 的直边折线。几何本身（圆=真圆、方=方形、多边=按边数）两边完全一样。 */
    public static void drawShape(float x, float y, float radius, float rotation, int shape, int sides,
                                 float cr, float cg, float cb, float fillAlpha, float lineAlpha, boolean curve) {
        if (radius <= 0.5f) return;
        Draw.color(cr, cg, cb, fillAlpha);
        if (shape == 0) {
            Fill.circle(x, y, radius);
        } else if (shape == 2) {
            Fill.square(x, y, radius, rotation);
        } else {
            Fill.poly(x, y, clampSides(sides), radius, rotation);
        }

        if (lineAlpha > 0f) {
            Draw.color(cr, cg, cb, lineAlpha);
            Lines.stroke(1.4f);
            if (curve) {
                strokeWave(x, y, x, y, radius, rotation, shape, sides, 1f);
            } else {
                strokeShell(x, y, radius, rotation, shape, sides, false);
            }
        }
        Draw.reset();
    }

    /** 只画场域填充、不描边。有盾壳的场用它：盾壳已经在同一半径描一条线，
     *  场域再描一条就会叠成双线 ⇒ 轮廓看起来比设定的线宽粗（实测 1.4+1.5 叠出一条粗边）。
     *  填充只按 shape：波浪只作用在轮廓线上（strokeWave），填充边界不参与波浪，几何不需要也不应该鼓包。 */
    public static void drawFill(float x, float y, float radius, float rotation, int shape, int sides,
                                float cr, float cg, float cb, float fillAlpha, boolean curve) {
        if (radius <= 0.5f) return;
        Draw.color(cr, cg, cb, fillAlpha);
        if (shape == 0) {
            Fill.circle(x, y, radius);
        } else if (shape == 2) {
            Fill.square(x, y, radius, rotation);
        } else {
            Fill.poly(x, y, clampSides(sides), radius, rotation);
        }
        Draw.reset();
    }

    /** 原版 shaders/shield.frag 的波浪参数，单位是**世界像素**（1 格 = 8 世界像素），不是屏幕像素：
     *  Shaders.ShieldShader.apply() 把 u_texsize 设成 Core.camera.width/height（世界单位），
     *  所以 frag 里的 coords = T*u_texsize + u_offset 就是世界坐标，位移 /u_texsize 就是 1 世界像素。
     *  波长 2π×3 ≈ 18.85 世界像素（≈2.36 格）、每轴位移 1 世界像素（≈0.125 格）、相位 u_time/20。
     *  要塞(unit.oct) 的 ForceFieldAbility(140, 4, 7000, 480, sides=8, rotation=0) 用的就是这套参数。 */
    public static final float WAVE_LAMBDA_DIV = 3.0f, WAVE_DISPLACE = 1.0f, WAVE_TIME_DIV = 20.0f;

    /** 波浪相位，与 ShieldShader 逐项一致：u_time = Time.time / Scl.scl(1)，frag 里再除以 20。
     *  Scl 在极早期（UI 还没初始化）可能拿不到 Core.graphics，此时按 1.0 处理，不影响正常游玩。 */
    public static float waveTime() {
        float div = WAVE_TIME_DIV;
        try {
            div *= Math.max(0.01f, Scl.scl(1f));
        } catch (Throwable ignored) {
        }
        return Time.time / div;
    }

    /** 盾壳层。波浪走 125 层进 shield.frag 后处理；直边必须落在后处理窗口**之外**自己画。
     *  窗口不是「125±0.001」：Renderer 调的是 Draw.drawRange(125.0f, 1.0f, …)，而
     *  arc 的 drawRange(z, range) = Draw.draw(z-range, begin) + Draw.draw(z+range, end)，
     *  所以窗口是 **[124, 126)**。以前用 Layer.shields - 0.5f（124.5）想躲后处理，其实正落在窗口里：
     *  细线被 shield.frag 压成 ALPHA=0.18 再抖成波浪，直线壳看起来成了「双层波浪线」（用户 11/21 现象）。
     *  这里把直边放到 126.5（窗口之后，blit 之后），永不沾波浪。 */
    public static float shellZ(boolean curve) {
        return curve ? Layer.shields : Layer.shields + 1.5f;
    }

    /** 「直边 → 波浪线」的唯一实现（画布预览 / 单位场 / 武器场共用）：
     *  按原版 shield.frag 的世界坐标位移场，把每条**直边**采样后逐点位移。
     *  线段两端仍在原顶点上（顶点不移动），所以外形永远是 圆 / 方形 / 按边数的正多边形，
     *  只可能把直边弯成波浪线，不可能鼓成圆 —— 波浪不是圆，这里没有任何圆弧。
     *  outX/outY = 输出坐标系里的图形中心；worldCx/worldCy = 该中心对应的世界坐标
     *  （画布预览没有世界位置，传 0,0，只影响相位不影响波长/振幅；游戏内传场的真实中心坐标）；
     *  outScale = 输出单位 / 世界单位（游戏内 1；画布预览 = 画布像素每世界像素，即画布 disp）。 */
    public static void strokeWave(float outX, float outY, float worldCx, float worldCy,
                                  float radius, float rotation, int shape, int sides, float outScale) {
        if (radius <= 0.5f || outScale <= 0f) return;
        float[] pts = sampleShape(radius, rotation, shape, sides);
        if (pts.length < 6) return;
        float t = waveTime();

        Lines.beginLine();
        for (int i = 0; i < pts.length; i += 2) {
            wavePoint(outX, outY, worldCx, worldCy, pts[i], pts[i + 1], t, outScale);
        }
        Lines.endLine(true);
    }

    /** 纯函数（SPT 直接调，不碰 GL）：把外形离散成「沿直边按 2 世界像素采样」的点，x/y 交替返回，
     *  坐标是**相对场中心**的本地世界像素。多边形每条边的起点就是顶点（顶点一定在数组里），
     *  相邻两点之间的折线就是原来的直边 —— 没有任何圆弧、没有任何外鼓。
     *  圆=按周长采样（仍是圆周上的点）；方=Lines.square(rad,rot)=poly(4,rad,rot-45) 的四条边；
     *  多边=Lines.poly(rad,rotation) 的 n 条边。 */
    public static float[] sampleShape(float radius, float rotation, int shape, int sides) {
        if (radius <= 0.5f) return new float[0];
        // 采样步长 2 世界像素：波长 18.85 ⇒ 每波约 9.4 个点，既平滑又不会把点数炸掉。
        float stepWorld = 2f;
        int n;
        float perimeter;
        if (shape == 0) {
            n = 0;                                        // 圆：整圈按周长采样（见下）
            perimeter = Mathf.pi * 2f * radius;
        } else if (shape == 2) {
            n = 4;
            perimeter = 4f * radius * 1.4142136f;
        } else {
            n = clampSides(sides);
            perimeter = n * 2f * radius * Mathf.sin(Mathf.pi / n);
        }
        // 点数上限：半径顶格 80 格（640 世界像素）也只约 4000 点，不会撑爆折线缓冲。
        stepWorld = Math.max(stepWorld, perimeter <= 0f ? stepWorld : perimeter / 4000f);

        FloatSeq seq = new FloatSeq(64);
        if (shape == 0) {
            int seg = Math.max(24, (int)Math.ceil(perimeter / stepWorld));
            for (int i = 0; i < seg; i++) {
                float a = 360f * (float)i / (float)seg;    // 与 Lines.circle → Lines.poly 同起点（角度 0）
                seq.add(Mathf.cosDeg(a) * radius, Mathf.sinDeg(a) * radius);
            }
        } else {
            // 与 Lines.poly / Lines.square 同一套顶点角：顶点在半径 radius 上，边是两点之间的直线段
            float base = shape == 2 ? rotation - 45f : rotation;
            for (int e = 0; e < n; e++) {
                float a0 = base + 360f * (float)e / (float)n;
                float a1 = base + 360f * (float)(e + 1) / (float)n;
                float x0 = Mathf.cosDeg(a0) * radius, y0 = Mathf.sinDeg(a0) * radius;
                float x1 = Mathf.cosDeg(a1) * radius, y1 = Mathf.sinDeg(a1) * radius;
                int k = Math.max(2, (int)Math.ceil(Mathf.dst(x0, y0, x1, y1) / stepWorld));
                for (int s = 0; s < k; s++) {
                    float f = (float)s / (float)k;         // 端点由下一条边的首点接上（endLine(true) 闭合）
                    seq.add(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f);
                }
            }
        }
        return seq.toArray();
    }

    /** 单个点：先取世界坐标，再套 shield.frag 的位移场 T += vec2(sin(wy/3+t), sin(wx/3+t)) / u_texsize
     *  （每个轴 1 世界像素，交叉取样），最后按 outScale 映射回输出坐标系。
     *  frag 里是「采样位移」，屏幕上看到的形状位移与它反号，这里按看到的方向取负。 */
    private static void wavePoint(float outX, float outY, float worldCx, float worldCy,
                                  float lx, float ly, float t, float outScale) {
        float wx = worldCx + lx, wy = worldCy + ly;
        float dx = -Mathf.sin(wy / WAVE_LAMBDA_DIV + t) * WAVE_DISPLACE;
        float dy = -Mathf.sin(wx / WAVE_LAMBDA_DIV + t) * WAVE_DISPLACE;
        Lines.linePoint(outX + (lx + dx) * outScale, outY + (ly + dy) * outScale);
    }

    /** 直边外形的唯一实现：画布预览 / 单位场 / 武器场 / 方块盾壳的「直线段」都走这里。
     *  外形只由 shape 决定（圆=真圆、方=方形、多边=按边数正多边形）。
     *  curve 只为兼容老调用签名保留，不参与外形；要波浪请用 strokeWave（直边弯成波浪线）。 */
    public static void strokeShell(float x, float y, float radius, float rotation, int shape, int sides, boolean curve) {
        if (radius <= 0.5f) return;
        if (shape == 0) {
            Lines.circle(x, y, radius);
            return;
        }
        if (shape == 2) {
            Lines.square(x, y, radius, rotation);
            return;
        }
        Lines.poly(x, y, clampSides(sides), radius, rotation);
    }

    /** 与 strokeShell 同口径的填充（方块盾壳开“动画护盾”时只填不描边，用这个保证外形一致）。 */
    public static void fillShell(float x, float y, float radius, float rotation, int shape, int sides, boolean curve) {
        if (radius <= 0.5f) return;
        if (shape == 0) {
            Fill.circle(x, y, radius);
            return;
        }
        if (shape == 2) {
            Fill.square(x, y, radius, rotation);
            return;
        }
        Fill.poly(x, y, clampSides(sides), radius, rotation);
    }

    public static Color effectColor(boolean shield, boolean heal, boolean speed, boolean status) {
        float r = 0f, g = 0f, b = 0f, n = 0f;
        if (shield) { r += 0.35f; g += 0.72f; b += 1f; n++; }
        if (heal) { r += 0.45f; g += 0.95f; b += 0.55f; n++; }
        if (speed) { r += 1f; g += 0.66f; b += 0.32f; n++; }
        if (status) { r += 0.78f; g += 0.56f; b += 1f; n++; }
        return new Color(n == 0 ? 0.85f : r / n, n == 0 ? 0.85f : g / n, n == 0 ? 0.85f : b / n, 1f);
    }
}
