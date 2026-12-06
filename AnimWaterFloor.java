package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.graphics.CacheLayer;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.Floor;

/**
 * 多色水面地面：颜色全部来自 json 字段，轮廓由自造波浪层（{@link WaveLayers}）按**该形态自己的原版 frag**绘制。
 *
 * <p>为什么要这个类：引擎地面是烘焙网格，贴图本身不会逐帧播放；而 json 的 {@code cacheLayer}
 * 只能反射引擎内建层，那几层的 frag 会把波浪色写成常量。所以本类在 {@code load()} 里记下
 * json 声明的形态名，等 GL 就绪后由 {@code WaveLayers.bindAll()} 把 {@code cacheLayer}
 * 换成「本内容自己的自造层」——轮廓取自该形态的原版 frag 原文，写死的色常量换成 uniform。
 *
 * <p>每个形态的**可调颜色档数不一样**（由原版 frag 里的色常量个数决定）：
 * <ul>
 *   <li>cryofluid：S1/S2 两档 ⇒ 底色 + 2 = 3 种颜色（对应 json 的 color / waveBright / waveHi）；</li>
 *   <li>slag：S1/S2 ⇒ 3 种（同上三个字段）；</li>
 *   <li>arkycite：S1(vec4)/S2/S3 ⇒ 4 种（多一个 waveS3）；</li>
 *   <li>water / mud / tar / space：原版 frag 没有色常量（明暗是「贴图×系数」算的），只用底色。</li>
 * </ul>
 * 字段名与面板严格一致（ContentParser 按同名字段从 json 取值，缺的用默认值）：
 * {@code color} / {@code waveBright}（S1）/ {@code waveHi}（S2）/ {@code waveS3}（S3）/
 * {@code waveFrames}（帧数）/ {@code waveFrameTime}（每帧秒数）。
 * {@code waveDark} 是旧字段，已无任何渲染作用，保留只为兼容老 json。
 */
public class AnimWaterFloor extends Floor {

    /** ① 底色（水面主体，即瓦片底色） */
    public Color color = Color.valueOf("a8d9ff");
    /** 旧字段（② 暗波纹）：原版 frag 没有这一档，已不参与渲染，仅兼容老 json。 */
    public Color waveDark = Color.valueOf("68869e");
    /** S1（cryofluid=浅蓝 #87d4ed / slag=#ff993f / arkycite=最暗下限色） */
    public Color waveBright = Color.valueOf("c6ffff");
    /** S2（cryofluid=更浅蓝 #ade5f7 / slag=#ffed7d / arkycite=#84a94f） */
    public Color waveHi = Color.valueOf("ffffff");
    /** S3（只有 arkycite 用：高光 #d2dd76） */
    public Color waveS3 = Color.valueOf("d2dd76");

    /** 动画帧数（2..32）：工具按这个数值烘 <name>-w11..wFF 帧图。 */
    public int waveFrames = 8;
    /** 每帧显示多少秒（越小越快）。 */
    public float waveFrameTime = 0.16f;

    /** [帧][变体]；null = 缺帧图，退回 Floor 原生静态变体，绝不画 error 花板。 */
    protected TextureRegion[][] animRegions;

    /** json 声明的波浪形态名（load() 时从引擎层反查；之后 cacheLayer 会被换成自造层）。 */
    public String cacheStyle = "";

    public AnimWaterFloor(String name) {
        super(name);
    }

    /** 引擎层对象 → 名字，用于给自造层挑轮廓参数。 */
    static String cacheLayerName(CacheLayer layer) {
        if (layer == CacheLayer.water) {
            return "water";
        }
        if (layer == CacheLayer.cryofluid) {
            return "cryofluid";
        }
        if (layer == CacheLayer.slag) {
            return "slag";
        }
        if (layer == CacheLayer.arkycite) {
            return "arkycite";
        }
        if (layer == CacheLayer.space) {
            return "space";
        }
        if (layer == CacheLayer.tar) {
            return "tar";
        }
        if (layer == CacheLayer.mud) {
            return "mud";
        }
        if (layer == CacheLayer.normal) {
            return "normal";
        }
        return "";
    }

    @Override
    public void load() {
        if (cacheStyle.isEmpty()) {
            cacheStyle = cacheLayerName(cacheLayer);
        }
        super.load();
        // 在 load() 里登记「本内容自己的自造波浪层」，而不是等 ClientLoadEvent —— 避开类加载器陷阱：
        // 打包后本类和 WaveLayers 都在**用户 mod 的** jar 里，若由 166test 里的同名类去 instanceof 判断，
        // 两边 Class 对象不同，永远为 false。
        // 注意：这里**不碰 GL**。WaveLayers.bind() 只登记层（CacheLayer.addLast），不 new Shader；
        // 真正的 shader 编译推迟到该层第一次 begin()（渲染期）。以前就是在这一步 new Shader，
        // glCreateShader 拿到 0（空日志失败）后 catch 里把 cacheLayer 换成 CacheLayer.water ——
        // 于是「选冷却液却看到原版水的浪形」。
        try {
            WaveLayers.bind(this);
        } catch (Throwable ignored) {
        }
        int frames = Mathf.clamp(waveFrames, 2, 32);
        int variantsN = Math.max(1, variants);
        TextureRegion[][] tmp = new TextureRegion[frames][variantsN];
        for (int f = 0; f < frames; f++) {
            for (int v = 0; v < variantsN; v++) {
                String region = name + "-w" + (f + 1) + (v + 1);
                if (!Core.atlas.has(region)) {
                    animRegions = null;
                    return;
                }
                tmp[f][v] = Core.atlas.find(region);
            }
        }
        animRegions = tmp;
    }

    /** 当前帧号：用全局时钟取模，同一帧内所有瓦片同步，不会各跳各的。 */
    protected int currentFrame() {
        int frames = animRegions == null ? 1 : animRegions.length;
        float ft = Math.max(0.016f, waveFrameTime);
        int f = (int) ((Time.time / 1000.0f) / ft);
        return ((f % frames) + frames) % frames;
    }

    @Override
    public void drawMain(Tile tile) {
        TextureRegion[][] ar = animRegions;
        if (ar != null && ar.length > 0) {
            TextureRegion[] row = ar[currentFrame()];
            if (row != null && row.length > 0) {
                Draw.rect(row[variant(tile.x, tile.y, row.length)], tile.worldx(), tile.worldy());
                Draw.alpha(1.0f);
                return;
            }
        }
        super.drawMain(tile);
    }
}
