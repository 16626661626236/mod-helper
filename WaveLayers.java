package newtest;

import arc.Core;
import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Texture;
import arc.graphics.gl.Shader;
import arc.struct.ObjectMap;
import arc.util.Log;
import arc.util.Time;
import mindustry.Vars;
import mindustry.graphics.CacheLayer;
import mindustry.graphics.Shaders;
import mindustry.world.Block;

/**
 * 自造水面波浪层：**轮廓直接用引擎自己的 frag 原文**，只把里面的颜色常量换成 uniform。
 *
 * <p>11/14 重做（用户要求「先把原版冷却液的噪声轮廓复制粘贴过来，再做颜色插入」）：
 * 以前是把 cryofluid.frag 的公式手抄成 Java 字符串常量 —— 抄写必然走样，而且只有一份，
 * 于是「冷却液用上了水的轮廓」这类问题无法自证。现在改成：
 * <ol>
 *   <li>运行时读引擎自己的 {@code shaders/<形态>.frag}（{@link Shaders#getShaderFi}）；</li>
 *   <li>{@link #transform} 只做两件事：去掉 arc 会抛 ArcRuntimeException 的 {@code #ifdef GL_ES} 段；
 *       把 {@code #define S1 vec3(...)/100.0} 这类**颜色常量**换成 {@code uniform vec3 u_s1;} + 一条别名宏
 *       {@code #define S1 u_s1}（别名必须有：正文里的 S1/S2 是原版原文，宏没了就是未声明标识符，着色器编译不过）；</li>
 *   <li>其余字符（噪声公式、NSCALE、阈值、UV 位移、乘算）一个不改 ⇒ 轮廓与原版逐字节相同。</li>
 * </ol>
 * 于是每个形态都拿到**它自己**的噪声轮廓：cryofluid 的 abs(sin)+sin 波、slag 的 UV 位移、
 * arkycite 的 abs(noise-0.5)*7 处理链，各是各的，且都可调色（{@code u_s1..u_s3}）。
 *
 * <p>11/14 二次根因（浪形变成「原版水的」的真正原因）：建层时**在内容加载期（Block.load）就 new Shader**。
 * 那一刻 arc 的 GL 还没准备好接受新 GL 对象——证据是 {@code saves\last_log.txt} 里
 * {@code Failed to compile shader: } 后面**一个字符的驱动日志都没有**：arc 的 Shader 只有在
 * {@code glCreateShader()}/{@code glCreateProgram()} 返回 0 时 log 才会是空的（透视源码 Shader.loadShader：
 * 编译失败至少会带 "Fragment shader:" 前缀），也就是说那一次根本没有拿到 GL 句柄，与 GLSL 文本无关。
 * 所以编译被推迟到本层第一次 {@code begin()}（FloorRenderer 正在画地面的那一帧，GL 必然可用）；
 * 而且**编译失败绝不再换层**：以前 catch 后把 cacheLayer 换成 {@code CacheLayer.water} 保配色，
 * 代价是浪形直接变成原版水的——那正是用户报的现象。现在失败就借该形态自己的原版 shader
 * （{@code Shaders.cryofluid} 等）继续画：形永远是用户选的那一形态，只有两档浪线色回到引擎常量。
 *
 * <p>只有原版 frag 里**有色常量**的形态才需要自造层（cryofluid / slag / arkycite）。
 * water / mud / tar 的色差是「贴图 ×系数」算出来的（没有色常量），底色本身由烘焙瓦片决定，
 * 用引擎层就已是原版外观，多套一层只会多一处走样；space 要 u_stars 星空贴图，也不接管。
 *
 * <p>驱动方式与引擎 {@code Shaders.SurfaceShader.apply()} 逐项一致：
 * u_campos=(camera.position - camera.size/2)、u_resolution=camera.size、u_time=Time.time、
 * u_noise=sprites/noise.png（linear+repeat，绑 unit 1）、u_texture=effectBuffer（unit 0）。
 */
public class WaveLayers {

    /** 与引擎 {@code shaders/screenspace.vert} 原文一致（自定义层只能用 String 构造，故内置一份）。 */
    static final String VERT =
        "attribute vec4 a_position;\n" +
        "attribute vec2 a_texCoord0;\n" +
        "\n" +
        "varying vec2 v_texCoords;\n" +
        "\n" +
        "void main(){\n" +
        "    v_texCoords = a_texCoord0;\n" +
        "    gl_Position = a_position;\n" +
        "}\n";

    /** 需要自造层的形态：原版 frag 里写死了颜色常量，不接管就永远改不动那几档色。 */
    public static final String[] SELF_STYLES = {"cryofluid", "slag", "arkycite"};

    /** 变换结果：源码 + 颜色常量个数 + 每个常量是不是 vec4（arkycite 的 S1 带 alpha）。 */
    public static class Frag {
        public final String text;
        public final int count;
        public final boolean[] vec4;

        Frag(String text, int count, boolean[] vec4) {
            this.text = text;
            this.count = count;
            this.vec4 = vec4;
        }
    }

    /**
     * 纯函数（SPT 直接调它做逐字节比对）：引擎 frag 原文 → 可编译的「同轮廓 + 颜色走 uniform」源码。
     * 不做任何公式改动，只删 GL_ES 段、把 {@code #define S<n> vecN(...)} 换成 uniform 声明。
     */
    public static Frag transform(String src) {
        if (src == null || src.isEmpty()) {
            return null;
        }
        // ① arc/graphics/gl/Shader.preprocess 见到 "#ifdef GL_ES" 或 "#version" 会直接抛异常
        //    （桌面端精度声明由 arc 自己按 #define HIGHP 注入），所以这一段必须在这里剥掉。
        StringBuilder noGles = new StringBuilder();
        boolean inGles = false;
        for (String line : src.split("\n", -1)) {
            String t = line.trim();
            if (!inGles && t.equals("#ifdef GL_ES")) {
                inGles = true;
                continue;
            }
            if (inGles) {
                if (t.equals("#endif")) {
                    inGles = false;
                }
                continue;
            }
            if (t.startsWith("#version")) {
                continue;
            }
            noGles.append(line).append('\n');
        }
        // ② 颜色常量 → uniform。只动 "#define S<1..4> vecN(...)" 这一种行，别的一律原样保留。
        StringBuilder out = new StringBuilder();
        boolean[] v4 = new boolean[4];
        int count = 0;
        for (String line : noGles.toString().split("\n", -1)) {
            String t = line.trim();
            if (t.startsWith("#define S") && t.length() > 10) {
                char d = t.charAt(9);
                if (d >= '1' && d <= '4') {
                    int idx = d - '1';
                    boolean isV4 = t.contains("vec4");
                    v4[idx] = isV4;
                    count = Math.max(count, idx + 1);
                    out.append("uniform ").append(isV4 ? "vec4" : "vec3").append(" u_s").append(d).append(";\n");
                    // 宏名必须留一条别名：函数体里还写着 color.rgb = S1 / S2（那是原版正文，一个字符不改），
                    // 只把 #define 换成 uniform 的话，S1/S2 就变成**未声明标识符** ⇒ 着色器 100% 编译失败，
                    // 随后被 catch 降级到 CacheLayer.water ⇒ 屏幕上看到的是「原版水的浪形」，而不是所选形态的轮廓。
                    // （11/14 现场日志正是这条：Failed to compile shader: → 降级到 water 层）
                    out.append("#define S").append(d).append(" u_s").append(d).append("\n");
                    continue;
                }
            }
            out.append(line).append('\n');
        }
        return new Frag(out.toString(), count, v4);
    }

    /** 读引擎自己的 frag 原文（失败返回 null ⇒ 调用方降级，不会拿半截源码去编译）。 */
    public static String readVanilla(String style) {
        try {
            Fi fi = Shaders.getShaderFi(style + ".frag");
            if (fi == null || !fi.exists()) {
                Log.err("[WaveLayers] 读不到原版 frag: @.frag", style);
                return null;
            }
            return fi.readString();
        } catch (Throwable t) {
            Log.err("[WaveLayers] 读原版 frag 失败: @.frag (@)", style, t.toString());
            return null;
        }
    }

    /** 带 N 个颜色 uniform 的着色器（N 由该形态 frag 里的 S 常量个数决定）。 */
    public static class WaveShader extends Shader {
        public final String style;
        public final int count;
        final boolean[] vec4;
        public Color[] colors;
        Texture noise;
        boolean noiseTried;

        WaveShader(String style, Frag f, Color[] colors) {
            super(VERT, f.text);
            this.style = style;
            this.count = f.count;
            this.vec4 = f.vec4;
            this.colors = colors;
        }

        void grabNoise() {
            if (noiseTried || noise != null) {
                return;
            }
            try {
                noise = Core.assets.get("sprites/noise.png", Texture.class);
            } catch (Throwable ignored) {
                noise = null;
            }
            if (noise == null) {
                return;   // 还没加载完，下一帧再取（不能置 noiseTried，否则永久没噪声）
            }
            try {
                // 与引擎 Shaders.SurfaceShader.loadNoise() 完全一致：linear + repeat。
                // 少了 repeat，coords/NSCALE 一旦 >1 就整屏采到同一个边缘像素，浪线会整片铺满。
                noise.setFilter(Texture.TextureFilter.linear);
                noise.setWrap(Texture.TextureWrap.repeat);
            } catch (Throwable ignored) {
            }
            noiseTried = true;
        }

        @Override
        public void apply() {
            if (noise == null) {
                grabNoise();
            }
            // 与引擎 SurfaceShader.apply() 逐项一致
            setUniformf("u_campos", Core.camera.position.x - Core.camera.width / 2f,
                Core.camera.position.y - Core.camera.height / 2f);
            setUniformf("u_resolution", Core.camera.width, Core.camera.height);
            setUniformf("u_time", Time.time);
            for (int i = 0; i < count && i < 4; i++) {
                String u = "u_s" + (i + 1);
                if (!hasUniform(u)) {
                    continue;
                }
                Color c = colors != null && i < colors.length && colors[i] != null ? colors[i] : Color.white;
                if (vec4[i]) {
                    setUniformf(u, c.r, c.g, c.b, c.a);
                } else {
                    setUniformf(u, c.r, c.g, c.b);
                }
            }
            if (hasUniform("u_noise")) {
                if (noise != null) {
                    noise.bind(1);
                }
                try {
                    Vars.renderer.effectBuffer.getTexture().bind(0);   // 引擎也这么做：u_texture 就是 effectBuffer
                } catch (Throwable ignored) {
                }
                setUniformi("u_noise", 1);
            }
        }
    }

    /**
     * 自造层：**shader 在渲染期才编译**（见类注释 11/14 二次根因）。
     *
     * <p>{@code begin()} 是 FloorRenderer 真正要画这一层时调的（帧内，GL 上下文必然可用），
     * 所以在这里做一次性编译；成功了就一直用自己的 shader（颜色走 uniform），
     * 失败了就换成该形态的原版 shader（{@link #engineShader}）——浪形不变，只是浪线色回到引擎常量，
     * 绝不会像以前那样被换成 water 层、把形也换掉。
     */
    public static class WaveLayer extends CacheLayer.ShaderLayer {
        public final String style;
        /** 该形态的 frag 变换结果（颜色档数、vec4 标记、源码）。 */
        final Frag frag;
        public Color[] colors;
        /** 编译成功后的自造 shader；null = 还没编译或已降级到原版 shader。 */
        public WaveShader wave;
        boolean tried;

        WaveLayer(String style, Frag frag, Color[] colors) {
            super(null, true);   // 先不挂 shader：内容加载期不碰 GL
            this.style = style;
            this.frag = frag;
            this.colors = colors;
        }

        /** 一次性编译（只在渲染期被 begin() 触发；失败也只试一次，不会每帧重试）。 */
        void ensure() {
            if (tried || this.shader != null) {
                return;
            }
            tried = true;
            try {
                WaveShader w = new WaveShader(style, frag, colors);
                this.wave = w;
                this.shader = w;
                Log.info("[WaveLayers] 自造波浪层已生效: style=@ (颜色档=@)", style, frag.count);
            } catch (Throwable t) {
                this.shader = engineShader(style);   // 形不变：借这个形态自己的原版 shader
                Log.err("[WaveLayers] 自造层编译失败，改用 @ 的原版 shader（浪形不变，浪线色回到引擎常量）"
                    + " 原因=@", style, t.toString());
            }
        }

        @Override
        public void begin() {
            ensure();
            super.begin();
        }
    }

    /** 该形态在引擎里的现成 shader：自造 shader 编译失败时兜底，保证浪形仍是这一形态自己的。 */
    static Shader engineShader(String style) {
        if (style == null) {
            return null;
        }
        switch (style) {
            case "cryofluid": return Shaders.cryofluid;
            case "slag": return Shaders.slag;
            case "arkycite": return Shaders.arkycite;
            case "water": return Shaders.water;
            case "mud": return Shaders.mud;
            case "tar": return Shaders.tar;
            case "space": return Shaders.space;
            default: return null;
        }
    }

    static final ObjectMap<String, WaveLayer> layers = new ObjectMap<>();

    public static boolean isSelfStyle(String style) {
        if (style == null) {
            return false;
        }
        for (String s : SELF_STYLES) {
            if (s.equals(style)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 该内容的层（按内容名缓存）。**这里不做任何 GL 操作**：只读 frag、变换、登记层，
     * 真正的编译推迟到 {@link WaveLayer#begin()}（渲染期）。
     * 返回 null 只在「形态不需要自造层」或「frag 读不到/没有色常量」两种情况——都是数据问题，不是 GL 问题。
     */
    public static WaveLayer get(String key, String style, Color[] colors) {
        if (!isSelfStyle(style)) {
            return null;
        }
        WaveLayer exists = layers.get(key);
        if (exists != null && style.equals(exists.style)) {
            exists.colors = colors;
            if (exists.wave != null) {
                exists.wave.colors = colors;   // shader 自己持有一份引用，必须同步，否则改色不生效
            }
            return exists;
        }
        Frag f = transform(readVanilla(style));
        if (f == null || f.count == 0) {
            Log.warn("[WaveLayers] @ 的 frag 里没有颜色常量，不必自造层（保留引擎层）", style);
            return null;
        }
        WaveLayer layer = new WaveLayer(style, f, colors);
        CacheLayer.addLast(layer);
        layers.put(key, layer);
        Log.info("[WaveLayers] 自造波浪层已登记（shader 首次绘制时编译）: @ (style=@, 颜色档=@)", key, style, f.count);
        return layer;
    }

    /** 把一个自绘水面块的 cacheLayer 指到它自己的层（轮廓按它声明的形态取）。 */
    public static void bind(AnimWaterFloor floor) {
        if (floor == null) {
            return;
        }
        String style = floor.cacheStyle;
        if (style == null || style.isEmpty()) {
            style = AnimWaterFloor.cacheLayerName(floor.cacheLayer);
        }
        // 原版没有色常量的形态（water/mud/tar/space）：引擎层就是原版外观，不必接管。
        if (!isSelfStyle(style)) {
            return;
        }
        WaveLayer layer = get(floor.name, style, new Color[]{floor.waveBright, floor.waveHi, floor.waveS3});
        if (layer != null) {
            floor.cacheLayer = layer;
        }
        // 绝不把层改成 CacheLayer.water：层 = 浪形，改层就是改形。
        // 自造 shader 万一编译不出来，由 WaveLayer.ensure() 换成该形态的原版 shader 兜底，形仍是用户选的那个。
    }

    /**
     * GL 就绪后调用（ClientLoadEvent）：把所有自绘水面块绑到各自的自造层。
     * 必须在任何世界加载之前完成 —— 地面网格按 layer.id 分组，层数组由 FloorRenderer.reload() 重建。
     */
    public static void bindAll() {
        if (Vars.content == null) {
            return;
        }
        for (Block block : Vars.content.blocks()) {
            if (block instanceof AnimWaterFloor) {
                bind((AnimWaterFloor) block);
            }
        }
        if (!layers.isEmpty() && Vars.world != null && Vars.world.tiles != null) {
            try {
                Vars.renderer.blocks.floor.reload();
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean hasCustom() {
        return !layers.isEmpty();
    }
}
