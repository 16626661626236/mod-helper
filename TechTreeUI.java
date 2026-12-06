package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.scene.Element;
import arc.input.KeyCode;
import arc.scene.event.ClickListener;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.Image;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import mindustry.ui.dialogs.BaseDialog;
import arc.scene.ui.layout.WidgetGroup;
import arc.struct.Seq;
import arc.util.serialization.Json;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mindustry.content.TechTree;
import mindustry.content.TechTree.TechNode;
import mindustry.ctype.ContentType;
import mindustry.ctype.UnlockableContent;
import mindustry.type.ItemStack;
import mindustry.ui.Fonts;
import mindustry.Vars;

/**
 * TechTreeUI —— 「科技树」编辑助手（截图3 的按钮入口 + 截图2 切换/新建 + 截图1 高保真实时预览）。
 *
 * 设计要点（新增/重写部分）：
 *  - 预览画布手动绘制（节点图标 + 连线 + 边框 + 星球背景），直接读运行时 TechTree.roots，
 *    因此天然具备"完成状态"：节点按 content.unlocked() 着色（已解锁=绿、未解锁=红、无内容=灰、
 *    自定义=青），并显示游戏真实科技树（含本 mod 经 research 字段挂上的节点）。
 *  - 平移：拖拽；缩放：滚轮 / +/- 按钮（以光标为锚点）。塞普罗 / 埃里克尔两棵树顶部可切换。
 *  - 点击任意节点 → 弹菜单，可选「在 mod 内已编辑的方块 / 单位内容文件」挂为该节点子节点：
 *    在其 json 写 research=父节点内容名（游戏自动建节点），并即时在运行时树中挂 TechNode（去重）。
 *  - 兼容旧逻辑：自定义星球树（planet=custom）仍用 JSON 模型（TechTreeModel）存储并由 ModTechTree
 *    注入（见 ModTechTree）。本文件仅引用其模型类，不破坏 ModMaker.bakeTechTrees 的解析。
 */
public class TechTreeUI {

    // ===================== 数据模型（自定义星球树；保留以兼容 ModMaker.bakeTechTrees） =====================

    public static class TechTreeNodeData {
        public String id = "";
        public String name = "";
        public String contentRef = "";   // 例如 "block:conveyor"；空表示纯占位节点
        public String parentId = "";     // 空 = 根节点
        public ArrayList<String> reqs = new ArrayList<>(); // "copper:30"
        public float x = 0, y = 0;       // 由布局计算，持久化以记住手动摆放
    }

    public static class TechTreeModel {
        public String id = "";
        public String displayName = "";
        public String planet = "custom"; // serpulo | erekir | custom
        public boolean vanilla = false;
        public ArrayList<TechTreeNodeData> nodes = new ArrayList<>();
    }

    // ===================== 持久化（自定义星球树；存入被编辑 Mod 工程内） =====================

    private static Path dir(ModState mod) {
        return ModManager.projectRoot(mod).resolve("moddata").resolve("techtrees");
    }

    private static List<TechTreeModel> listCustom(ModState mod) {
        List<TechTreeModel> out = new ArrayList<>();
        Path d = dir(mod);
        if (!Files.isDirectory(d)) return out;
        try (var s = Files.list(d)) {
            s.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                try {
                    TechTreeModel m = new Json().fromJson(TechTreeModel.class, IOUtil.readUtf8(p));
                    if (m != null && !m.vanilla) out.add(m);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void saveOne(ModState mod, TechTreeModel m) throws Exception {
        Path d = dir(mod);
        Files.createDirectories(d);
        Path p = d.resolve(IOUtil.safeName(m.id.isEmpty() ? m.displayName : m.id) + ".json");
        IOUtil.writeUtf8(p, new Json().toJson(m, TechTreeModel.class));
    }

    private static void deleteCustom(ModState mod, TechTreeModel m) {
        try {
            Path d = dir(mod);
            Path p = d.resolve(IOUtil.safeName(m.id.isEmpty() ? m.displayName : m.id) + ".json");
            Files.deleteIfExists(p);
        } catch (Exception ignored) {
        }
    }

    // ===================== 入口：管理 / 切换界面（截图3 按钮 + 截图2） =====================

    public static void show(ModState mod) {
        BaseDialog d = new BaseDialog("科技树");
        Table t = d.cont;
        t.defaults().pad(4.0F);

        // 原版科技树（两棵）—— 截图2 风格：卡片式切换预览
        t.add("[orange]原版科技树（高保真实时预览，含完成状态）[]").left().padTop(4.0F);
        t.row();

        // 收集已加载的原版星球根节点
        List<TechNode> vanillaRoots = new ArrayList<>();
        if (TechTree.roots != null) {
            for (TechNode r : TechTree.roots) {
                if (r.planet != null) vanillaRoots.add(r);
            }
        }
        // 状态行：明确告知当前 TechTree.roots 是否已加载（用于诊断“点不动”）
        if (vanillaRoots.isEmpty()) {
            t.add("[gray]（当前运行时科技树尚未加载：TechTree.roots 为空。若已进入主菜单仍为空，请重启游戏；点击下方卡片会给出操作提示）[]")
                    .left().wrap().width(560.0F).pad(2.0F);
        } else {
            t.add("[gray]（运行时科技树已加载，点击卡片进入预览/编辑）[]").left().pad(2.0F);
        }
        t.row();

        // 始终显示原版卡片（即使 roots 暂未加载也提供入口，避免“点不到按钮没反应”）
        Table cards = new Table();
        List<String[]> planetCards = new ArrayList<>();
        for (TechNode r : vanillaRoots) {
            String nm = r.content == null ? (r.name == null ? "?" : r.name)
                    : (r.content.localizedName != null ? r.content.localizedName : r.content.name);
            String pl = r.planet == null ? "?" : r.planet.name;
            planetCards.add(new String[]{nm, pl});
        }
        if (planetCards.isEmpty()) {
            // 兜底：固定两个原版星球，保证入口始终存在
            planetCards.add(new String[]{"塞普罗", "serpulo"});
            planetCards.add(new String[]{"埃里克尔", "erekir"});
        }
        for (String[] pc : planetCards) {
            B.button(cards, pc[0] + " (" + pc[1] + ")", "Preview", () -> previewVanillaModel(mod, pc[1]), 200.0F, 50.0F).padRight(8.0F);
        }
        B.button(cards, "自定义", "Custom", () -> customTreeDialog(mod), 200.0F, 50.0F).padRight(8.0F);
        t.add(cards).left();
        t.row();

        // 自定义科技树入口见上方“自定义”卡片（customTreeDialog）

        d.addCloseButton();
        d.show();
    }

    /** 自定义科技树管理：新建（独立新树，planet=custom）+ 已有列表（预览/编辑、删除）。 */
    private static void customTreeDialog(ModState mod) {
        BaseDialog d = new BaseDialog("自定义科技树");
        Table t = d.cont;
        t.defaults().pad(4.0F);
        t.add("[orange]新建自定义科技树（独立新树，planet=custom）[]").left().padTop(4.0F);
        t.row();
        TextField nameF = new TextField("");
        nameF.setMessageText("科技树名称");
        t.add(nameF).width(260.0F);
        t.row();
        UIUtil.buttonRows(t, 8.0F,
                UIUtil.btn("新建", 120.0F, 44.0F, () -> {
                    String nm = nameF.getText().trim();
                    if (nm.isEmpty()) {
                        Vars.ui.showInfo("请先填写科技树名称");
                        return;
                    }
                    TechTreeModel m = new TechTreeModel();
                    m.id = IOUtil.safeName(nm);
                    m.displayName = nm;
                    m.planet = "custom";
                    m.vanilla = false;
                    try {
                        saveOne(mod, m);
                    } catch (Exception ex) {
                        Vars.ui.showInfo("创建失败: " + ex);
                        return;
                    }
                    d.hide();
                    previewCustom(m, mod);
                }),
                UIUtil.btn("刷新", 120.0F, 44.0F, () -> customTreeDialog(mod))
        );
        t.row();
        t.add("[orange]已有自定义科技树[]").left().padTop(8.0F);
        t.row();
        List<TechTreeModel> customs = listCustom(mod);
        if (customs.isEmpty()) {
            t.add("[gray]（暂无，先在上方新建）[]").left().pad(4.0F);
            t.row();
        } else {
            for (TechTreeModel m : customs) {
                Table row = new Table();
                row.add(m.displayName + " (" + m.planet + ", " + m.nodes.size() + " 节点)").left()
                        .width(260.0F).padRight(8.0F);
                B.button(row, "预览/编辑", "Edit", () -> {
                    d.hide();
                    previewCustom(m, mod);
                }, 150.0F, 44.0F).padRight(6.0F);
                B.button(row, "删除", "Delete", () -> {
                    BaseDialog cf = new BaseDialog("删除科技树？");
                    cf.cont.add("确定删除 \"" + m.displayName + "\" ？").pad(8.0F);
                    cf.cont.row();
                    B.button(cf.cont, "删除", "Delete", () -> {
                        deleteCustom(mod, m);
                        cf.hide();
                        customTreeDialog(mod);
                    }, 130.0F, 44.0F).pad(6.0F);
                    B.button(cf.cont, "取消", "Cancel", cf::hide, 130.0F, 44.0F).pad(6.0F);
                    cf.addCloseButton();
                    cf.show();
                }, 120.0F, 44.0F);
                t.add(row).left();
                t.row();
            }
        }
        d.addCloseButton();
        d.show();
    }

    // ===================== 高保真实时预览画布（截图1） =====================

    static class PNode {
        String id, label, parentId, contentRef;
        UnlockableContent content;
        boolean unlocked;
        boolean isCustom;
        boolean added;          // 新增节点（将加载进原版）
        int depth;
        float x, y;
        List<PNode> children = new ArrayList<>();
    }

    static class TechTreeCanvas extends WidgetGroup {
        float spacingX = 116.0F, spacingY = 66.0F;
        float baseNode = 52.0F;
        Map<String, PNode> byId = new HashMap<>();
        List<PNode> all = new ArrayList<>();
        List<float[]> edges = new ArrayList<>();
        /** 稳定布局缓存：id -> [x,y]。原地刷新时复用，已有节点不因增删而跳动。 */
        Map<String, float[]> posCache = new HashMap<>();
        float maxX = 0, maxY = 0;
        float panX = 0, panY = 0;
        float zoom = 1.0F;
        float cursorY = 0;
        int W = 720, H = 420;
        String planetName = "";
        arc.func.Cons<PNode> onPick;
        // 输入状态
        float lastDownX, lastDownY, downX, downY;
        boolean dragging = false;
        long downTime = 0;

        void build(String planetName, List<PNode> nodes, arc.func.Cons<PNode> onPick) {
            build(planetName, nodes, onPick, false);
        }

        /**
         * keepView=true 表示"原地实时刷新"：复用已有节点坐标与当前 pan/zoom，
         * 不重开对话框、不重置当前位置；只有新出现的节点才分配空位。
         */
        void build(String planetName, List<PNode> nodes, arc.func.Cons<PNode> onPick, boolean keepView) {
            clearChildren();
            float oldPanX = panX, oldPanY = panY, oldZoom = zoom;
            this.planetName = planetName;
            this.onPick = onPick;
            byId.clear();
            all = nodes;
            edges.clear();
            for (PNode p : nodes) {
                p.children.clear();
                byId.put(p.id, p);
            }
            for (PNode p : nodes) {
                if (p.parentId != null && !p.parentId.isEmpty()) {
                    PNode par = byId.get(p.parentId);
                    if (par != null) par.children.add(p);
                }
            }

            boolean keep = keepView && !posCache.isEmpty();
            Map<String, float[]> oldCache = new HashMap<>(posCache);
            posCache.clear();
            if (keep) {
                List<PNode> fresh = new ArrayList<>();
                for (PNode p : nodes) {
                    float[] xy = oldCache.get(p.id);
                    if (xy != null) {
                        p.x = xy[0];
                        p.y = xy[1];
                        posCache.put(p.id, xy);
                    } else {
                        fresh.add(p);
                    }
                }
                for (PNode p : fresh) {
                    PNode par = p.parentId == null ? null : byId.get(p.parentId);
                    p.x = par != null ? par.x + spacingX : 60.0F;
                    p.y = freeY(p.x, par != null ? par.y : 50.0F);
                    posCache.put(p.id, new float[]{p.x, p.y});
                }
            } else {
                List<PNode> roots = new ArrayList<>();
                for (PNode p : nodes) {
                    if (p.parentId == null || p.parentId.isEmpty()) roots.add(p);
                }
                if (roots.isEmpty() && !nodes.isEmpty()) roots.add(nodes.get(0));
                cursorY = 0;
                maxX = 0;
                maxY = 0;
                for (PNode r : roots) layout(r, 0);
                for (PNode p : nodes) posCache.put(p.id, new float[]{p.x, p.y});
            }

            maxX = 0;
            maxY = 0;
            for (PNode p : nodes) {
                maxX = Math.max(maxX, p.x);
                maxY = Math.max(maxY, p.y);
            }
            // 计算连线（父子）：布局完成后再取坐标
            for (PNode p : nodes) {
                if (p.parentId != null && !p.parentId.isEmpty()) {
                    PNode par = byId.get(p.parentId);
                    if (par != null) {
                        float flag = (p.unlocked || p.isCustom || p.added) ? 1.0F : 0.0F;
                        edges.add(new float[]{par.x, par.y, p.x, p.y, flag});
                    }
                }
            }
            if (keep) {
                panX = oldPanX;
                panY = oldPanY;
                zoom = oldZoom;
            } else {
                // 首次打开才居中整个树
                float cx = maxX / 2.0F;
                float cy = maxY / 2.0F;
                panX = W / 2.0F - cx * zoom;
                panY = H / 2.0F - cy * zoom;
            }
        }

        /** 在指定列上找一个不与已有节点重叠的 y（优先父节点附近）。 */
        private float freeY(float x, float preferY) {
            float y = preferY;
            for (int i = 0; i < 256; i++) {
                boolean clash = false;
                for (float[] xy : posCache.values()) {
                    if (Math.abs(xy[0] - x) < spacingX * 0.5F && Math.abs(xy[1] - y) < spacingY * 0.8F) {
                        clash = true;
                        break;
                    }
                }
                if (!clash) return y;
                y += spacingY;
            }
            return y;
        }

        void layout(PNode n, int depth) {
            n.depth = depth;
            n.x = depth * spacingX + 60.0F;
            if (n.children.isEmpty()) {
                n.y = cursorY * spacingY + 50.0F;
                cursorY += 1.0F;
            } else {
                for (PNode c : n.children) layout(c, depth + 1);
                PNode first = n.children.get(0);
                PNode last = n.children.get(n.children.size() - 1);
                n.y = (first.y + last.y) / 2.0F;
            }
            maxX = Math.max(maxX, n.x);
            maxY = Math.max(maxY, n.y);
        }

        void setZoom(float z, float anchorX, float anchorY) {
            z = Math.max(0.25F, Math.min(3.0F, z));
            // 保持锚点下的布局坐标不动
            float lx = (anchorX - panX) / zoom;
            float ly = (anchorY - panY) / zoom;
            zoom = z;
            panX = anchorX - lx * zoom;
            panY = anchorY - ly * zoom;
        }

        @Override
        public void draw() {
            // 背景：半透明黑色，与对话框界面背景一致
            TextureRegion bg = safeRegion("white");
            Draw.color(0.0F, 0.0F, 0.0F, 0.45F);
            if (bg != null) Draw.rect(bg, W / 2.0F, H / 2.0F, W, H);
            Draw.alpha(1.0F);
            // 星球背景
            TextureRegion planet = safeRegion("planet-" + planetName);
            if (planet != null && planet.found()) {
                Draw.color(Color.white);
                Draw.alpha(0.28F);
                Draw.rect(planet, W / 2.0F, H / 2.0F, W, H);
                Draw.alpha(1.0F);
            }
            Draw.reset();

            // 连线（底层）
            for (float[] e : edges) {
                float x1 = panX + e[0] * zoom, y1 = panY + e[1] * zoom;
                float x2 = panX + e[2] * zoom, y2 = panY + e[3] * zoom;
                boolean childUnlocked = e.length > 4 && e[4] > 0.5F;
                Lines.stroke(2.0F, childUnlocked ? Color.valueOf("7cc576") : Color.valueOf("566072"));
                Lines.line(x1, y1, x2, y2);
            }
            Draw.reset();

            // 节点
            for (PNode n : all) {
                float cx = panX + n.x * zoom;
                float cy = panY + n.y * zoom;
                float s = baseNode * zoom;
                // 边框色
                Color border;
                if (n.added) border = Color.valueOf("e6b34a");      // 金：新增(将加载进原版)
                else if (n.isCustom) border = Color.valueOf("4fc3f7");
                else if (n.content == null) border = Color.valueOf("888888");
                else if (n.unlocked) border = Color.valueOf("7cc576");
                else border = Color.valueOf("e64a4a");
                // 外框
                Draw.color(border);
                if (bg != null) Draw.rect(bg, cx, cy, s + 6.0F, s + 6.0F);
                // 内底
                Draw.color(Color.valueOf("23232c"));
                if (bg != null) Draw.rect(bg, cx, cy, s, s);
                Draw.reset();
                // 图标
                TextureRegion icon = n.content != null ? n.content.uiIcon : null;
                if (icon != null && icon.found()) {
                    Draw.color(n.unlocked || n.isCustom || n.added ? Color.white : Color.valueOf("9aa0a6"));
                    Draw.rect(icon, cx, cy, s * 0.78F, s * 0.78F);
                    Draw.reset();
                } else {
                    Draw.color(border);
                    if (bg != null) Draw.rect(bg, cx, cy, s * 0.5F, s * 0.5F);
                    Draw.reset();
                }
                // 标签
                String lbl = n.label == null ? "" : n.label;
                if (!lbl.isEmpty()) {
                    Draw.color(Color.white);
                    float fs = Math.max(0.5F, zoom);
                    Fonts.def.draw(lbl, cx - (lbl.length() * 4.0F * fs), cy + s / 2.0F + 4.0F);
                    Draw.reset();
                }
            }

            super.draw();
        }

        private TextureRegion safeRegion(String name) {
            try {
                return Core.atlas.find(name);
            } catch (Throwable t) {
                return null;
            }
        }

        PNode hitNode(float localX, float localY) {
            float lx = (localX - panX) / zoom;
            float ly = (localY - panY) / zoom;
            float s = baseNode;
            for (PNode n : all) {
                if (Math.abs(lx - n.x) <= s / 2.0F && Math.abs(ly - n.y) <= s / 2.0F) return n;
            }
            return null;
        }

        {
            touchable = Touchable.enabled;
            addListener(new InputListener() {
                @Override
                public boolean touchDown(InputEvent ev, float x, float y, int pointer, KeyCode btn) {
                    lastDownX = x; lastDownY = y; downX = x; downY = y;
                    dragging = false;
                    downTime = System.currentTimeMillis();
                    ev.stop();
                    return true;
                }

                @Override
                public void touchDragged(InputEvent ev, float x, float y, int pointer) {
                    float dx = x - lastDownX;
                    float dy = y - lastDownY;
                    if (Math.abs(x - downX) > 3.0F || Math.abs(y - downY) > 3.0F) dragging = true;
                    panX += dx;
                    panY += dy;
                    lastDownX = x; lastDownY = y;
                }

                @Override
                public void touchUp(InputEvent ev, float x, float y, int pointer, KeyCode btn) {
                    if (!dragging) {
                        PNode n = hitNode(x, y);
                        if (n != null && onPick != null) onPick.get(n);
                    }
                }

                @Override
                public boolean scrolled(InputEvent ev, float x, float y, float amountX, float amountY) {
                    setZoom(zoom * (amountY > 0 ? 0.9F : 1.1F), x, y);
                    return true;
                }
            });
        }
    }

    // ===================== 原版科技树：生成"副本模型"后编辑（不直接绑定运行时树） =====================
    //
    // 设计：打开编辑器时把运行时原版树"生成一份副本"存为 JSON（moddata/techtrees/vanilla-<planet>.json），
    // 之后编辑器只操作这份模型，不再直接读运行时树；新增节点标记 added=true，导出时写 research=父节点
    // 加载进原版。这样不进入游戏也能编辑，且编辑状态可持久化。

    private static Path vanillaPath(ModState mod, String planet) {
        return ModManager.projectRoot(mod).resolve("moddata").resolve("techtrees").resolve("vanilla-" + planet + ".json");
    }

    public static class VanillaNodeData {
        public String contentName = "";   // 节点唯一标识：原版内容名，或新增节点的注册名
        public String parentName = "";    // 父节点 contentName（"" 表示根）
        public ArrayList<String> reqs = new ArrayList<>();
        public boolean added = false;     // true = 用户新增（将加载进原版）
        public String contentRef = "";    // 新增节点：block:xxx / unit:xxx（mod 内容注册名）
    }

    public static class VanillaModel {
        public String planet = "";
        public ArrayList<VanillaNodeData> nodes = new ArrayList<>();
    }

    private static VanillaModel loadVanillaModel(ModState mod, String planet) {
        Path p = vanillaPath(mod, planet);
        if (Files.exists(p)) {
            try {
                VanillaModel m = new Json().fromJson(VanillaModel.class, IOUtil.readUtf8(p));
                if (m != null) return m;
            } catch (Exception ignored) { }
        }
        return null;
    }

    private static void saveVanillaModel(ModState mod, String planet, VanillaModel m) throws Exception {
        Path d = ModManager.projectRoot(mod).resolve("moddata").resolve("techtrees");
        Files.createDirectories(d);
        IOUtil.writeUtf8(vanillaPath(mod, planet), new Json().toJson(m, VanillaModel.class));
    }

    /** 从运行时原版树生成副本模型（保留已新增节点）。需要科技树已加载。 */
    private static VanillaModel generateVanillaModel(ModState mod, String planetName) {
        if (TechTree.roots == null || TechTree.roots.isEmpty()) return null;
        TechNode chosen = null;
        for (TechNode r : TechTree.roots) {
            if (r.planet != null && planetName.equals(r.planet.name)) { chosen = r; break; }
        }
        if (chosen == null) chosen = TechTree.roots.first();
        VanillaModel existing = loadVanillaModel(mod, planetName);
        VanillaModel m = new VanillaModel();
        m.planet = planetName;
        collectVanilla(chosen, m, "");
        // 统一：Mod 内容文件里已有 research 参数的节点，一律标为可编辑（金色边框）。
        // 反过来，已删除（research 被清除）的 Mod 节点，即便游戏未重启、运行时树里还残留，也不再采回副本。
        List<ContentFile> allMod = listModContent(mod);
        String modPrefix = (mod != null && mod.name != null && !mod.name.isEmpty()) ? mod.name + "-" : "";
        Map<String, String> reparent = new HashMap<>();
        List<VanillaNodeData> collected = new ArrayList<>(m.nodes);
        m.nodes.clear();
        for (VanillaNodeData nd : collected) {
            boolean looksMod = !modPrefix.isEmpty() && nd.contentName != null && nd.contentName.startsWith(modPrefix);
            ContentFile cf = looksMod ? matchContentFile(nd.contentName, allMod) : null;
            if (cf == null) {
                m.nodes.add(nd);
            } else if (!readResearch(cf).isEmpty()) {
                nd.added = true;
                nd.contentRef = cf.kind + ":" + cf.registered;
                m.nodes.add(nd);
            } else {
                reparent.put(nd.contentName, nd.parentName == null ? "" : nd.parentName);
            }
        }
        for (VanillaNodeData nd : m.nodes) {
            if (nd.parentName != null && reparent.containsKey(nd.parentName)) nd.parentName = reparent.get(nd.parentName);
        }
        // 保留副本里已新增、但运行时树尚未出现的节点；名称归一化去重，避免同一节点出现两份
        if (existing != null) {
            for (VanillaNodeData nd : existing.nodes) {
                if (!nd.added) continue;
                boolean dup = false;
                for (VanillaNodeData x : m.nodes) {
                    if (sameNodeName(x.contentName, nd.contentName)) { dup = true; break; }
                }
                if (!dup) m.nodes.add(nd);
            }
        }
        return m;
    }

    private static boolean sameNodeName(String a, String b) {
        if (a == null || b == null) return false;
        if (a.equals(b)) return true;
        return a.length() >= 4 && b.length() >= 4 && (a.endsWith("-" + b) || b.endsWith("-" + a));
    }

    private static void collectVanilla(TechNode node, VanillaModel m, String parentName) {
        VanillaNodeData nd = new VanillaNodeData();
        nd.contentName = node.content == null ? ("root_" + System.identityHashCode(node)) : node.content.name;
        nd.parentName = parentName;
        if (node.requirements != null) {
            for (ItemStack is : node.requirements) nd.reqs.add((is.item == null ? "?" : is.item.name) + ":" + is.amount);
        }
        m.nodes.add(nd);
        if (node.children != null) {
            for (TechNode c : node.children) collectVanilla(c, m, nd.contentName);
        }
    }

    // 当前打开的预览画布：导入/删除节点后原地实时刷新，不重开对话框、不重置位置。
    private static TechTreeCanvas activeCanvas;
    private static ModState activeMod;
    private static String activePlanet;

    /** mod 内已存在 research 参数的内容文件 —— 这些节点在科技树预览里也必须显示为可编辑（金色边框）。 */
    private static List<ContentFile> modContentWithResearch(ModState mod) {
        List<ContentFile> out = new ArrayList<>();
        for (ContentFile cf : listModContent(mod)) {
            if (!readResearch(cf).isEmpty()) out.add(cf);
        }
        return out;
    }

    /** 按节点 contentName 匹配 mod 内容文件（容错游戏注册名的单/双前缀差异）。 */
    private static ContentFile matchContentFile(String contentName, List<ContentFile> files) {
        if (contentName == null || contentName.isEmpty()) return null;
        for (ContentFile cf : files) if (matchesContent(contentName, cf)) return cf;
        return null;
    }

    private static boolean matchesContent(String contentName, ContentFile cf) {
        if (contentName == null || contentName.isEmpty() || cf == null) return false;
        String a = cf.name, b = cf.registered;
        if (contentName.equals(a) || contentName.equals(b)) return true;
        if (a != null && a.length() >= 4 && (contentName.endsWith("-" + a) || a.endsWith("-" + contentName))) return true;
        return b != null && b.length() >= 4 && (contentName.endsWith("-" + b) || b.endsWith("-" + contentName));
    }

    /**
     * 构建预览节点。核心：把「Mod 内容文件里已有 research 参数」与「预览中的节点标记」统一 ——
     * 只要参数存在，副本里对应节点一律标为 added(金色/可编辑)，并回填 contentRef，保证两处状态一致。
     */
    private static List<PNode> buildVanillaNodes(ModState mod, String planetName) {
        VanillaModel m = loadVanillaModel(mod, planetName);
        List<PNode> nodes = new ArrayList<>();
        if (m == null) return nodes;
        List<ContentFile> editable = modContentWithResearch(mod);
        boolean changed = false;
        // 反向同步：内容文件里已有 research 参数、但副本里还没有节点（例如在方块编辑器里直接加的），
        // 自动补一个金色可编辑节点，保证「参数状况」与「预览状况」完全一致。
        for (ContentFile cf : editable) {
            String parent = readResearch(cf);
            if (parent.isEmpty()) continue;
            boolean exists = false;
            for (VanillaNodeData nd : m.nodes) {
                if (matchesContent(nd.contentName, cf)) { exists = true; break; }
            }
            if (exists) continue;
            VanillaNodeData nd = new VanillaNodeData();
            nd.contentName = cf.registered;
            nd.parentName = parent;
            nd.added = true;
            nd.contentRef = cf.kind + ":" + cf.registered;
            m.nodes.add(nd);
            changed = true;
        }
        for (VanillaNodeData nd : m.nodes) {
            PNode p = new PNode();
            p.id = nd.contentName;
            p.parentId = nd.parentName;
            p.contentRef = nd.contentRef;
            p.isCustom = false;
            ContentFile cf = matchContentFile(nd.contentName, editable);
            if (cf != null) {
                if (!nd.added) { nd.added = true; changed = true; }
                if (nd.contentRef == null || nd.contentRef.isEmpty()) {
                    nd.contentRef = cf.kind + ":" + cf.registered;
                    changed = true;
                }
            }
            p.added = nd.added;
            String ref = (nd.added && nd.contentRef != null && !nd.contentRef.isEmpty()) ? nd.contentRef : nd.contentName;
            UnlockableContent uc = resolveContent(ref);
            if (uc == null && cf != null) uc = resolveContentLoose(cf.kind, cf.registered, mod);
            if (uc == null) uc = resolveContent(nd.contentName);
            if (uc != null) {
                p.content = uc;
                p.unlocked = uc.unlocked();
                p.label = uc.localizedName != null ? uc.localizedName : uc.name;
            } else {
                p.label = nd.contentName;
            }
            nodes.add(p);
        }
        if (changed) {
            try { saveVanillaModel(mod, planetName, m); } catch (Exception ignored) { }
        }
        return nodes;
    }

    /** 原地实时刷新：重建节点数据但保留布局坐标与 pan/zoom（当前位置不变）。 */
    private static void refreshActive() {
        if (activeCanvas == null || activeMod == null || activePlanet == null) return;
        final ModState cm = activeMod;
        final String cp = activePlanet;
        List<PNode> nodes = buildVanillaNodes(cm, cp);
        activeCanvas.build(cp, nodes, p -> vanillaNodeMenu(p, cm, cp), true);
    }

    private static void previewVanillaModel(ModState mod, String planetName) {
        VanillaModel m = loadVanillaModel(mod, planetName);
        boolean generated = false;
        if (m == null) {
            m = generateVanillaModel(mod, planetName);
            if (m == null) {
                BaseDialog warn = new BaseDialog("提示");
                warn.cont.add("[orange]运行时科技树尚未加载，请先进入主菜单让游戏初始化科技树；首次打开本界面会自动“生成原版副本”。[]").wrap().width(380.0F).pad(8.0F);
                warn.addCloseButton();
                warn.show();
                return;
            }
            try { saveVanillaModel(mod, planetName, m); generated = true; } catch (Exception ex) { Vars.ui.showInfo("保存副本失败: " + ex); }
        }

        // 构建节点时统一「参数状态」与「预览状态」：有 research 的 mod 内容一律金色可编辑
        List<PNode> nodes = buildVanillaNodes(mod, planetName);
        int editableCount = 0;
        for (PNode p : nodes) if (p.added) editableCount++;

        TechTreeCanvas canvas = new TechTreeCanvas();
        canvas.W = (int) (Core.graphics.getWidth() - 16.0F);
        canvas.H = (int) (Core.graphics.getHeight() - 130.0F);
        canvas.setSize(canvas.W, canvas.H);

        BaseDialog d = new BaseDialog("科技树(副本): " + planetName + (generated ? " [已生成副本]" : ""));
        Table t = d.cont;
        t.defaults().pad(4.0F);

        Table top = new Table();
        top.add("星球:").padRight(6.0F);
        if (TechTree.roots != null) {
            for (TechNode r : TechTree.roots) {
                if (r.planet == null) continue;
                final String pl = r.planet.name;
                String nm = r.content == null ? pl : (r.content.localizedName != null ? r.content.localizedName : r.content.name);
                arc.scene.ui.Button b = new arc.scene.ui.Button();
                b.add(nm);
                b.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent ev, float x, float y) {
                        d.hide();
                        previewVanillaModel(mod, pl);
                    }
                });
                top.add(b).padRight(6.0F).size(120.0F, 40.0F);
            }
        }
        top.add().growX();
        B.button(top, "−", "Zoom-", () -> canvas.setZoom(canvas.zoom * 0.85F, canvas.W / 2.0F, canvas.H / 2.0F), 44.0F, 40.0F).padRight(4.0F);
        B.button(top, "+", "Zoom+", () -> canvas.setZoom(canvas.zoom * 1.18F, canvas.W / 2.0F, canvas.H / 2.0F), 44.0F, 40.0F);
        B.button(top, "生成/刷新副本", "Refresh", () -> {
            VanillaModel gm = generateVanillaModel(mod, planetName);
            if (gm == null) { Vars.ui.showInfo("科技树未加载，请先进主菜单"); return; }
            try { saveVanillaModel(mod, planetName, gm); } catch (Exception ex) { Vars.ui.showInfo("保存失败: " + ex); return; }
            // 原地刷新，不重开对话框、保持当前位置
            refreshActive();
        }, 150.0F, 40.0F).padLeft(8.0F);
        B.button(top, "导出到原版", "Export", () -> exportVanillaToResearch(mod, planetName), 130.0F, 40.0F);
        t.add(top).left().fillX();
        t.row();

        Table clip = new Table();
        clip.setClip(true);
        clip.add(canvas).size(canvas.W, canvas.H);
        t.add(clip).size(canvas.W, canvas.H);
        t.row();

        t.add("[gray]绿=已解锁 红=未解锁 灰=无内容 [gold]金=可编辑(Mod 内容 / research 参数，共 " + editableCount + " 个)[] · 拖拽平移 · 滚轮缩放 · 点节点挂/删除子节点 · 改动实时刷新且保持当前位置[]").left().padTop(2.0F);
        t.row();
        B.button(t, "← 返回", "Back", d::hide, 160.0F, 46.0F).padTop(8.0F);
        d.addCloseButton();

        canvas.build(planetName, nodes, p -> vanillaNodeMenu(p, mod, planetName));
        activeCanvas = canvas;
        activeMod = mod;
        activePlanet = planetName;
        d.show();
    }

    private static UnlockableContent resolveContent(String ref) {
        if (ref == null || ref.isEmpty()) return null;
        try {
            String[] kv = ref.split(":", 2);
            String type = kv[0].trim().toLowerCase();
            String nm = (kv.length > 1 ? kv[1] : kv[0]).trim();
            ContentType ct;
            switch (type) {
                case "item": ct = ContentType.item; break;
                case "liquid": ct = ContentType.liquid; break;
                case "unit": ct = ContentType.unit; break;
                case "block": default: ct = ContentType.block; break;
            }
            return (UnlockableContent) Vars.content.getByName(ct, nm);
        } catch (Throwable ignored) { return null; }
    }

    private static void vanillaNodeMenu(PNode p, ModState mod, String planetName) {
        BaseDialog d = new BaseDialog("节点: " + p.label);
        Table t = d.cont;
        t.defaults().pad(4.0F);
        t.add("[orange]" + p.label + "[]").left();
        t.row();
        String status = p.added
                ? "[gold]可编辑（Mod 内容，research 参数已在内容文件中）[]"
                : (p.content == null ? "（无内容）" : (p.unlocked ? "[green]已解锁[]" : "[red]未解锁[]"));
        t.add("状态: " + status).left();
        t.row();
        t.add("标识: [gray]" + p.id + "[]").left().wrap().width(440.0F);
        t.row();

        Table row = new Table();
        B.button(row, "挂子节点（选已有内容）", "Add", () -> {
            d.hide();
            addNodeFromContent(p, mod, planetName, p.id);
        }, 240.0F, 48.0F).padRight(6.0F);
        if (p.added) {
            B.button(row, "删除此节点（清除 research）", "Delete", () -> {
                d.hide();
                removeAddedNode(p, mod, planetName);
            }, 250.0F, 48.0F).padRight(6.0F);
        }
        B.button(row, "关闭", "Close", d::hide, 120.0F, 48.0F);
        t.add(row).left();
        d.addCloseButton();
        d.show();
    }

    /** 删除可编辑节点：清除内容文件里的 research 参数 + 从副本移除（子节点上提），然后原地实时刷新。 */
    private static void removeAddedNode(PNode p, ModState mod, String planetName) {
        VanillaModel m = loadVanillaModel(mod, planetName);
        if (m == null) { refreshActive(); return; }
        VanillaNodeData target = null;
        for (VanillaNodeData nd : m.nodes) {
            if (nd.contentName.equals(p.id)) { target = nd; break; }
        }
        if (target == null) { refreshActive(); return; }

        // 1) 清 research：不清的话刷新/重启后节点又会回来，看起来就像"重置"
        ContentFile cf = null;
        if (target.contentRef != null && !target.contentRef.isEmpty()) cf = findContentFile(mod, target.contentRef);
        if (cf == null) cf = matchContentFile(target.contentName, listModContent(mod));
        if (cf != null) clearResearch(cf);

        // 2) 从副本移除；其子节点上提到被删节点的父节点，避免断链
        String parent = target.parentName;
        m.nodes.remove(target);
        for (VanillaNodeData nd : m.nodes) {
            if (nd.parentName != null && nd.parentName.equals(target.contentName)) {
                nd.parentName = parent == null ? "" : parent;
            }
        }
        try { saveVanillaModel(mod, planetName, m); }
        catch (Exception ex) { Vars.ui.showInfo("保存副本失败: " + ex); }
        // 3) 原地刷新：不重开对话框、保持当前位置
        refreshActive();
    }

    private static void exportVanillaToResearch(ModState mod, String planetName) {
        VanillaModel m = loadVanillaModel(mod, planetName);
        if (m == null) { Vars.ui.showInfo("尚未生成原版副本"); return; }
        int ok = 0;
        for (VanillaNodeData nd : m.nodes) {
            if (!nd.added || nd.contentRef.isEmpty()) continue;
            ContentFile cf = findContentFile(mod, nd.contentRef);
            if (cf == null) continue;
            writeResearch(cf, nd.parentName);
            ok++;
        }
        Vars.ui.showInfo("已将 " + ok + " 个新增节点写入 research（重启后加载进原版科技树）");
    }

    private static ContentFile findContentFile(ModState mod, String contentRef) {
        List<ContentFile> all = listModContent(mod);
        for (ContentFile cf : all) {
            if ((cf.kind + ":" + cf.registered).equals(contentRef)) return cf;
        }
        // 容错：统一标记后 contentRef 可能是运行时注册名（单/双前缀差异）
        if (contentRef != null && contentRef.contains(":")) {
            return matchContentFile(contentRef.substring(contentRef.indexOf(':') + 1), all);
        }
        return null;
    }

    private static void writeResearch(ContentFile cf, String parentName) {
        try {
            String existing = readResearch(cf);
            if (!existing.isEmpty()) {
                if (!existing.equals(parentName)) {
                    Vars.ui.showInfo("内容 " + cf.name + " 已有 research=" + existing + "，未覆盖");
                }
                return;
            }
            String text = IOUtil.readUtf8(cf.file);
            if (text == null) return;
            JsonValue jv = new JsonReader().parse(text);
            if (jv == null) return;
            jv.addChild("research", new JsonValue(parentName));
            IOUtil.writeUtf8(cf.file, jv.toString());
        } catch (Exception ex) {
            Vars.ui.showInfo("写入 research 失败: " + ex);
        }
    }

    /** 列出 mod 工程里已编辑的内容文件（方块 / 单位）。 */
    private static List<ContentFile> listModContent(ModState mod) {
        List<ContentFile> out = new ArrayList<>();
        Path root = ModManager.projectRoot(mod);
        String prefix = mod.prefixName ? mod.name + "-" : "";
        for (String sub : new String[]{"blocks", "units"}) {
            Path dir = root.resolve("content").resolve(sub);
            if (!Files.isDirectory(dir)) continue;
            try (var s = Files.list(dir)) {
                for (Path f : s.filter(p -> p.toString().endsWith(".json")).toList()) {
                    try {
                        String text = IOUtil.readUtf8(f);
                        if (text == null) continue;
                        JsonValue jv = new JsonReader().parse(text);
                        if (jv == null) continue;
                        String name = jv.getString("name", null);
                        if (name == null) continue;
                        ContentFile cf = new ContentFile();
                        cf.name = name;
                        cf.registered = prefix + name;
                        cf.kind = sub.equals("units") ? "unit" : "block";
                        cf.file = f;
                        out.add(cf);
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    static class ContentFile {
        String name, registered, kind;
        Path file;
    }

    private static void addNodeFromContent(PNode parent, ModState mod, String planetName, String parentContentName) {
        List<ContentFile> blocks = new ArrayList<>();
        List<ContentFile> units = new ArrayList<>();
        for (ContentFile cf : listModContent(mod)) {
            if ("unit".equals(cf.kind)) units.add(cf); else blocks.add(cf);
        }
        BaseDialog d = new BaseDialog("挂子节点到: " + parent.label);
        Table t = d.cont;
        t.defaults().pad(4.0F);
        float colW = Math.min(440.0F, (Core.graphics.getWidth() - 60.0F) / 2.0F);
        t.add("[gray]选择 mod 内已编辑的内容文件（相框图标 + 名称），写入 research=" + parentContentName
                + "（重启后加载进原版）。[]\n[gray]橙色「已挂」= 该内容已有 research，改挂会把节点从原位置移走（游戏一个内容只允许一个节点）。[]")
                .wrap().width(colW * 2.0F + 20.0F).left();
        t.row();

        Table cols = new Table();
        cols.add(columnContent("方块", blocks, parent, mod, planetName, parentContentName, colW, d)).growX().top();
        cols.add(columnContent("单位", units, parent, mod, planetName, parentContentName, colW, d)).growX().top();
        t.add(cols).fillX();
        t.row();
        B.button(t, "取消", "Cancel", d::hide, 140.0F, 44.0F).padTop(6.0F);
        d.addCloseButton();
        d.show();
    }

    private static Table columnContent(String title, List<ContentFile> list, PNode parent, ModState mod, String planetName, String parentContentName, float colW, BaseDialog d) {
        Table col = new Table();
        col.defaults().left().padBottom(3.0F);
        col.add("[orange]" + title + " (" + list.size() + ")[]").left().padBottom(4.0F).row();
        if (list.isEmpty()) {
            col.add("[gray]（无）[]").left().pad(4.0F).row();
        } else {
            for (ContentFile cf : list) {
                final ContentFile f = cf;
                final String existing = readResearch(cf);
                col.add(contentButton(mod, cf, existing, parentContentName, () -> {
                    if (!existing.isEmpty() && !existing.equals(parentContentName)) {
                        confirmReattach(f, existing, parentContentName, () -> {
                            d.hide();
                            attachContent(parent, mod, planetName, parentContentName, f, true);
                        });
                    } else {
                        d.hide();
                        attachContent(parent, mod, planetName, parentContentName, f, false);
                    }
                })).width(colW);
                col.row();
            }
        }
        return col;
    }

    /** 构建「相框(内容图标) + 名称 + 已挂标记」按钮。 */
    private static arc.scene.ui.Button contentButton(ModState mod, ContentFile cf, String existing, String parentContentName, Runnable action) {
        arc.scene.ui.Button b = new arc.scene.ui.Button();
        UnlockableContent uc = resolveContentLoose(cf.kind, cf.registered, mod);
        b.add(iconFrame(uc)).size(36.0F).padRight(8.0F);
        String label = cf.name;
        if (!existing.isEmpty()) {
            label += existing.equals(parentContentName)
                    ? " [green]（已挂此节点）[]"
                    : " [orange]（已挂: " + existing + "）[]";
        }
        b.add(label).left().growX();
        b.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent ev, float x, float y) {
                action.run();
            }
        });
        return b;
    }

    /** 相框：深色方框背景 + 内容 uiIcon；找不到内容时显示灰色占位。 */
    private static Table iconFrame(UnlockableContent uc) {
        Table frame = new Table();
        TextureRegion white = Core.atlas.find("white");
        if (white != null && white.found()) {
            frame.background(new TextureRegionDrawable(white).tint(Color.valueOf("303038")));
        }
        if (uc != null && uc.uiIcon != null && uc.uiIcon.found()) {
            frame.add(new Image(uc.uiIcon)).size(28.0F);
        } else {
            frame.add("[gray]?[]").size(28.0F);
        }
        return frame;
    }

    /** 容错解析内容：游戏注册名 = mod名 + "-" + json.name，可能与工具算出的 registered 不一致。 */
    private static UnlockableContent resolveContentLoose(String kind, String name, ModState mod) {
        ContentType ct = "unit".equals(kind) ? ContentType.unit : ContentType.block;
        String prefix = (mod != null && mod.name != null && !mod.name.isEmpty()) ? mod.name + "-" : "";
        String stripped = (!prefix.isEmpty() && name.startsWith(prefix)) ? name.substring(prefix.length()) : name;
        String[] candidates = {prefix + name, name, stripped, prefix + stripped};
        for (String c : candidates) {
            UnlockableContent uc = tryGet(ct, c);
            if (uc != null) return uc;
        }
        try {
            Seq<?> all = Vars.content.getBy(ct);
            for (Object o : all) {
                if (!(o instanceof UnlockableContent)) continue;
                UnlockableContent u = (UnlockableContent) o;
                if (u.name == null) continue;
                if (u.name.equals(name) || u.name.endsWith("-" + name) || u.name.equals(stripped)) return u;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static UnlockableContent tryGet(ContentType ct, String nm) {
        if (nm == null || nm.isEmpty()) return null;
        try {
            Object o = Vars.content.getByName(ct, nm);
            return o instanceof UnlockableContent ? (UnlockableContent) o : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 读取内容文件现有 research（字符串或 {parent:...} 对象）。 */
    private static String readResearch(ContentFile cf) {
        try {
            String text = IOUtil.readUtf8(cf.file);
            if (text == null) return "";
            JsonValue jv = new JsonReader().parse(text);
            if (jv == null || !jv.has("research")) return "";
            JsonValue r = jv.get("research");
            if (r == null) return "";
            return r.isString() ? r.asString() : r.getString("parent", "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** 强制写入/覆盖 research（用于用户确认「改挂」后）。 */
    private static void setResearch(ContentFile cf, String parentName) {
        try {
            String text = IOUtil.readUtf8(cf.file);
            if (text == null) return;
            JsonValue jv = new JsonReader().parse(text);
            if (jv == null) return;
            clearResearchFields(jv);
            jv.addChild("research", new JsonValue(parentName));
            IOUtil.writeUtf8(cf.file, jv.toString());
        } catch (Exception ex) {
            Vars.ui.showInfo("写入 research 失败: " + ex);
        }
    }

    /** 清除内容文件里所有 research 字段（编辑器可能写出多条同名参数）。 */
    private static void clearResearch(ContentFile cf) {
        try {
            String text = IOUtil.readUtf8(cf.file);
            if (text == null) return;
            JsonValue jv = new JsonReader().parse(text);
            if (jv == null) return;
            if (!clearResearchFields(jv)) return;
            IOUtil.writeUtf8(cf.file, jv.toString());
        } catch (Exception ex) {
            Vars.ui.showInfo("清除 research 失败: " + ex);
        }
    }

    private static boolean clearResearchFields(JsonValue jv) {
        boolean any = false;
        for (int i = 0; i < 64 && jv.has("research"); i++) {
            jv.remove("research");
            any = true;
        }
        return any;
    }

    /** 改挂确认：一个 UnlockableContent 只能有一个 TechNode，覆盖会把节点从原位置移走。 */
    private static void confirmReattach(ContentFile cf, String oldParent, String newParent, Runnable onYes) {
        BaseDialog d = new BaseDialog("改挂会移动节点");
        d.cont.add("[orange]" + cf.name + "[] 已有 research=[accent]" + oldParent + "[]").wrap().width(430.0F).left().pad(6.0F);
        d.cont.row();
        d.cont.add("[gray]游戏里一个内容只能有一个科技节点。继续会把 research 改为 [accent]" + newParent
                + "[]，节点从原位置移到新父节点下（不会崩溃，但原位置不再显示）。[]").wrap().width(430.0F).left().pad(6.0F);
        d.cont.row();
        UIUtil.buttonRows(d.cont, 8.0F,
                UIUtil.btn("改挂到 " + newParent, 220.0F, 46.0F, () -> {
                    d.hide();
                    onYes.run();
                }),
                UIUtil.btn("取消", 120.0F, 46.0F, d::hide));
        d.addCloseButton();
        d.show();
    }

    private static void attachContent(PNode parent, ModState mod, String planetName, String parentContentName, ContentFile cf, boolean force) {
        // 1) 加入/更新副本模型（持久化，便于离线编辑与去重）
        try {
            VanillaModel m = loadVanillaModel(mod, planetName);
            if (m == null) m = generateVanillaModel(mod, planetName);
            if (m != null) {
                VanillaNodeData hit = null;
                // 统一后，运行时树里已有的 mod 节点名可能是双前缀，按名称归一化查找，避免重复节点
                for (VanillaNodeData x : m.nodes) {
                    String xn = x.contentName == null ? "" : x.contentName;
                    if (xn.equals(cf.registered)
                            || (cf.name != null && cf.name.length() >= 4 && xn.endsWith("-" + cf.name))
                            || (x.contentRef != null && x.contentRef.equals(cf.kind + ":" + cf.registered))) {
                        hit = x;
                        break;
                    }
                }
                if (hit != null) {
                    // 改挂：只更新父节点，保留原 id，节点位置不会变
                    hit.parentName = parentContentName;
                    hit.added = true;
                    if (hit.contentRef == null || hit.contentRef.isEmpty()) hit.contentRef = cf.kind + ":" + cf.registered;
                } else {
                    VanillaNodeData nd = new VanillaNodeData();
                    nd.contentName = cf.registered;
                    nd.parentName = parentContentName;
                    nd.added = true;
                    nd.contentRef = cf.kind + ":" + cf.registered;
                    m.nodes.add(nd);
                }
                saveVanillaModel(mod, planetName, m);
            }
        } catch (Exception ex) {
            Vars.ui.showInfo("保存副本失败: " + ex);
        }
        // 2) 写入 research（重启后加载进原版）；force=用户已确认改挂，允许覆盖
        if (force) setResearch(cf, parentContentName); else writeResearch(cf, parentContentName);
        // 3) 原地实时刷新：不重开对话框、不重置当前位置
        refreshActive();
    }

    // ===================== 自定义星球树预览/编辑（保留兼容） =====================

    private static void previewCustom(TechTreeModel m, ModState mod) {
        List<PNode> nodes = new ArrayList<>();
        for (TechTreeNodeData nd : m.nodes) {
            PNode p = new PNode();
            p.id = nd.id;
            p.parentId = nd.parentId;
            p.label = nd.name.isEmpty() ? nd.id : nd.name;
            p.contentRef = nd.contentRef;
            p.isCustom = true;
            // 尝试解析已存在内容（显示图标/解锁态）
            if (nd.contentRef != null && !nd.contentRef.isEmpty()) {
                String[] kv = nd.contentRef.split(":", 2);
                String type = kv[0].trim().toLowerCase();
                String nm = (kv.length > 1 ? kv[1] : kv[0]).trim();
                ContentType ct;
                switch (type) {
                    case "unit": ct = ContentType.unit; break;
                    case "item": ct = ContentType.item; break;
                    case "liquid": ct = ContentType.liquid; break;
                    default: ct = ContentType.block; break;
                }
                try {
                    UnlockableContent uc = (UnlockableContent) Vars.content.getByName(ct, nm);
                    if (uc != null) { p.content = uc; p.unlocked = uc.unlocked(); }
                } catch (Throwable ignored) {
                }
            }
            nodes.add(p);
        }
        TechTreeCanvas canvas = new TechTreeCanvas();
        canvas.W = (int) (Core.graphics.getWidth() - 16.0F);
        canvas.H = (int) (Core.graphics.getHeight() - 130.0F);
        canvas.setSize(canvas.W, canvas.H);

        BaseDialog d = new BaseDialog("科技树: " + m.displayName);
        Table t = d.cont;
        t.defaults().pad(4.0F);
        Table clip = new Table();
        clip.setClip(true);
        clip.add(canvas).size(canvas.W, canvas.H);
        t.add(clip).size(canvas.W, canvas.H);
        t.row();
        UIUtil.buttonRows(t, 8.0F,
                UIUtil.btn("添加根节点", 150.0F, 46.0F, () -> addNodeDialog(m, mod, "", () -> previewCustom(m, mod))),
                UIUtil.btn("保存", 120.0F, 46.0F, () -> {
                    try {
                        saveOne(mod, m);
                        Vars.ui.showInfo("已保存");
                    } catch (Exception ex) {
                        Vars.ui.showInfo("保存失败: " + ex);
                    }
                }),
                UIUtil.btn("← 返回", 160.0F, 46.0F, () -> show(mod))
        );
        d.addCloseButton();
        canvas.build(m.id, nodes, p -> nodeMenu(m, mod, p));
        d.show();
    }

    private static void nodeMenu(TechTreeModel m, ModState mod, PNode p) {
        BaseDialog d = new BaseDialog("节点: " + p.label);
        Table t = d.cont;
        t.defaults().pad(4.0F);
        t.add("引用: " + (p.contentRef == null || p.contentRef.isEmpty() ? "（无 / 纯占位）" : p.contentRef)).left().wrap().width(360.0F);
        t.row();
        B.button(t, "添加子节点", "Add Child", () -> {
            d.hide();
            addNodeDialog(m, mod, p.id, () -> previewCustom(m, mod));
        }, 200.0F, 46.0F).padBottom(6.0F);
        t.row();
        B.button(t, "删除此节点", "Delete", () -> {
            m.nodes.removeIf(n -> n.id.equals(p.id));
            for (TechTreeNodeData n : m.nodes) if (n.parentId != null && n.parentId.equals(p.id)) n.parentId = "";
            try { saveOne(mod, m); } catch (Exception ignored) { }
            d.hide();
            previewCustom(m, mod);
        }, 200.0F, 46.0F).padBottom(6.0F);
        t.row();
        B.button(t, "关闭", "Close", d::hide, 140.0F, 44.0F);
        d.addCloseButton();
        d.show();
    }

    private static void addNodeDialog(TechTreeModel m, ModState mod, String parentId, Runnable onDone) {
        BaseDialog d = new BaseDialog("添加节点");
        Table t = d.cont;
        t.defaults().pad(4.0F);
        TextField nameF = new TextField("");
        nameF.setMessageText("节点名称");
        t.add("名称:").left();
        t.row();
        t.add(nameF).width(280.0F);
        t.row();
        TextField refF = new TextField("");
        refF.setMessageText("内容引用（可选，如 block:conveyor）");
        t.add("引用:").left();
        t.row();
        t.add(refF).width(320.0F);
        t.row();
        TextField reqF = new TextField("");
        reqF.setMessageText("需求（可选，铜:30,铅:20）");
        t.add("需求:").left();
        t.row();
        t.add(reqF).width(320.0F);
        t.row();
        B.button(t, "确定", "OK", () -> {
            String nm = nameF.getText().trim();
            if (nm.isEmpty()) {
                Vars.ui.showInfo("请填写名称");
                return;
            }
            TechTreeNodeData nd = new TechTreeNodeData();
            nd.id = IOUtil.safeName(nm) + "_" + m.nodes.size();
            nd.name = nm;
            nd.contentRef = refF.getText().trim();
            nd.parentId = parentId == null ? "" : parentId;
            for (String s : reqF.getText().split(",")) {
                String r = s.trim();
                if (!r.isEmpty()) nd.reqs.add(r);
            }
            m.nodes.add(nd);
            try {
                saveOne(mod, m);
            } catch (Exception ex) {
                Vars.ui.showInfo("保存失败: " + ex);
                return;
            }
            d.hide();
            onDone.run();
        }, 140.0F, 46.0F).padTop(6.0F);
        B.button(t, "取消", "Cancel", d::hide, 140.0F, 46.0F).padTop(6.0F);
        d.addCloseButton();
        d.show();
    }

    private static String reqText(TechNode node) {
        if (node == null || node.requirements == null || node.requirements.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (ItemStack is : node.requirements) {
            sb.append(is.item == null ? "?" : is.item.name).append(":").append(is.amount).append("  ");
        }
        return sb.toString().trim();
    }
}
