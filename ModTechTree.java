package newtest;

import arc.Core;
import arc.Events;
import arc.files.Fi;
import arc.util.serialization.Json;
import arc.util.Log;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.ctype.UnlockableContent;
import mindustry.game.EventType;
import mindustry.mod.Mod;
import mindustry.mod.Mods.LoadedMod;
import mindustry.mod.Mods.ModMeta;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.content.TechTree;
import mindustry.content.TechTree.TechNode;
import mindustry.ui.dialogs.BaseDialog;
import arc.scene.ui.CheckBox;

/**
 * ModTechTree —— 由「Mod 制作助手」在 modState 含科技树（moddata/techtrees/*.json）时注入到
 * 生成 mod 的 main 类。运行时读取烘焙进 jar 的 techtrees/<id>.json，把科技树真正建进游戏。
 *
 * 自包含约束（与 ModIntroMain 一致）：只能依赖 arc/mindustry 标准库，禁止引用 newtest 其它类
 * （那些类不会一起进用户 jar）。JSON 模型用本类内嵌的 Model / NodeData 反序列化（字段名与
 * TechTreeUI.TechTreeModel 完全一致，由助手 toJson 写出）。
 *
 * 构建策略：直接用 TechNode(parent, content, reqs) 构造并挂到父节点（构造器会自动加入
 * parent.children），绕开 TechTree.node() 的「当前 context」时序问题。自定义树的新根加入
 * TechTree.roots；原版树（serpulo/erekir）挂到对应原版根下。
 *
 * 触发：loadContent() 时若 TechTree.roots 已就绪则立即构建；否则延迟到 ClientLoadEvent
 * （此时原版树、所有内容均已加载）再构建。保证幂等（built 标记）。
 */
public class ModTechTree extends Mod {

    private boolean built = false;

    public ModTechTree() {
        Events.on(EventType.ClientLoadEvent.class, e -> {
            try {
                if (!built) buildAll();
            } catch (Throwable t) {
                Log.err("科技树(ClientLoadEvent)构建失败", t);
            }
            try {
                showIntroIfNeeded();
            } catch (Throwable ignored) {
                // 简介弹窗失败不影响 mod 加载
            }
        });
    }

    @Override
    public void loadContent() {
        // 11/12：桥几何修正注册。必须在任何 return 之前；反射调用以保持本类自包含约束
        // （不引用 newtest 其它类，类缺失时静默跳过，旧版内容 jar 不受影响）。
        try {
            Class.forName("newtest.BridgeGeometry").getMethod("install").invoke(null);
        } catch (Throwable ignored) {
        }
        // 内容加载阶段：若原版树已就绪就立刻建（最贴近原版做法）；否则等 ClientLoadEvent
        if (TechTree.roots == null || TechTree.roots.isEmpty()) return;
        try {
            buildAll();
        } catch (Throwable t) {
            Log.err("科技树(loadContent)构建失败，将延迟到 ClientLoadEvent", t);
        }
    }

    private void buildAll() {
        if (built) return;
        String index = readResource("techtrees/_index.txt");
        if (index == null || index.trim().isEmpty()) {
            built = true;
            return;
        }
        boolean ok = false;
        for (String raw : index.split("\n")) {
            String id = raw.trim();
            if (id.isEmpty()) continue;
            String text = readResource("techtrees/" + id + ".json");
            if (text == null) continue;
            try {
                Model m = new Json().fromJson(Model.class, text);
                if (m != null && !m.vanilla) {
                    buildModel(m);
                    ok = true;
                }
            } catch (Throwable t) {
                Log.err("科技树模型构建失败: " + id, t);
            }
        }
        built = true;
        if (ok) Log.info("已构建科技树 (" + index.split("\n").length + " 棵)");
    }

    private void buildModel(Model m) {
        HashMap<String, NodeData> byId = new HashMap<>();
        for (NodeData n : m.nodes) if (n.id != null) byId.put(n.id, n);

        List<NodeData> roots = new ArrayList<>();
        for (NodeData n : m.nodes) {
            if (n.parentId == null || n.parentId.isEmpty()) roots.add(n);
        }
        if (roots.isEmpty() && !m.nodes.isEmpty()) roots.add(m.nodes.get(0));

        HashMap<String, TechNode> built = new HashMap<>();
        for (NodeData r : roots) {
            TechNode rootTN = buildRoot(m, r);
            if (rootTN != null) {
                built.put(r.id, rootTN);
                buildChildren(rootTN, r, byId, built);
            }
        }
    }

    private TechNode buildRoot(Model m, NodeData r) {
        UnlockableContent content = resolveContent(r.contentRef);
        if (content == null) {
            Log.warn("科技树根节点缺少有效内容引用，跳过整棵树: " + (r.id == null ? "?" : r.id));
            return null;
        }
        ItemStack[] reqs = parseReqs(r.reqs);
        TechNode rootTN;
        if ("serpulo".equals(m.planet) || "erekir".equals(m.planet)) {
            TechNode vroot = findVanillaRoot(m.planet);
            if (vroot != null) {
                rootTN = new TechNode(vroot, content, reqs);
            } else {
                // 原版根未找到（极端情况）：退化为自定义根
                rootTN = new TechNode(null, content, reqs);
                rootTN.planet = serpuloPlanet();
                TechTree.roots.add(rootTN);
            }
        } else {
            // 自定义新树
            rootTN = new TechNode(null, content, reqs);
            rootTN.planet = serpuloPlanet();
            TechTree.roots.add(rootTN);
        }
        return rootTN;
    }

    private void buildChildren(TechNode parentTN, NodeData parent,
                               HashMap<String, NodeData> byId, HashMap<String, TechNode> built) {
        for (NodeData c : byId.values()) {
            if (c.parentId == null || !c.parentId.equals(parent.id)) continue;
            UnlockableContent content = resolveContent(c.contentRef);
            if (content == null) {
                Log.warn("科技树节点缺少有效内容引用，跳过: " + (c.id == null ? "?" : c.id));
                continue;
            }
            ItemStack[] reqs = parseReqs(c.reqs);
            TechNode cn = new TechNode(parentTN, content, reqs);
            built.put(c.id, cn);
            buildChildren(cn, c, byId, built);
        }
    }

    private TechNode findVanillaRoot(String planet) {
        if (TechTree.roots == null) return null;
        for (TechNode n : TechTree.roots) {
            if (n.planet != null && planet.equals(n.planet.name)) return n;
        }
        return null;
    }

    private mindustry.type.Planet serpuloPlanet() {
        TechNode v = findVanillaRoot("serpulo");
        return v != null ? v.planet : null;
    }

    private UnlockableContent resolveContent(String ref) {
        if (ref == null) return null;
        String s = ref.trim();
        if (s.isEmpty()) return null;
        String[] kv = s.split(":", 2);
        String type = kv[0].trim().toLowerCase();
        String name = (kv.length > 1 ? kv[1] : kv[0]).trim();
        ContentType ct;
        switch (type) {
            case "unit": ct = ContentType.unit; break;
            case "item": ct = ContentType.item; break;
            case "liquid": ct = ContentType.liquid; break;
            case "status": ct = ContentType.status; break;
            case "weather": ct = ContentType.weather; break;
            case "planet": ct = ContentType.planet; break;
            default: ct = ContentType.block; break;
        }
        try {
            return (UnlockableContent) Vars.content.getByName(ct, name);
        } catch (Throwable t) {
            Log.warn("科技树内容引用解析失败: " + ref);
            return null;
        }
    }

    private ItemStack[] parseReqs(List<String> reqs) {
        if (reqs == null || reqs.isEmpty()) return new ItemStack[0];
        ArrayList<ItemStack> out = new ArrayList<>();
        for (String r : reqs) {
            String s = r.trim();
            if (s.isEmpty()) continue;
            String[] kv = s.split(":", 2);
            String name = kv[0].trim();
            int amt = kv.length > 1 ? tryParse(kv[1].trim(), 30) : 30;
            try {
                Item item = (Item) Vars.content.getByName(ContentType.item, name);
                if (item == null) {
                    Log.warn("科技树需求物品不存在，跳过该需求: " + name);
                    continue;
                }
                out.add(new ItemStack(item, amt));
            } catch (Throwable t) {
                Log.warn("科技树需求解析失败: " + r);
            }
        }
        return out.toArray(new ItemStack[0]);
    }

    private int tryParse(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Throwable t) {
            return def;
        }
    }

    /** 读取烘焙进 jar 的资源；优先 Core.files.internal，回退到 classloader。 */
    private String readResource(String path) {
        try {
            Fi f = Core.files.internal(path);
            if (f != null && f.exists()) return f.readString();
        } catch (Throwable ignored) {
        }
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(path)) {
            if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 简介弹窗（与 ModIntroMain 行为一致，仅在 description 非空时显示，按 mod+版本记忆）。 */
    private void showIntroIfNeeded() {
        try {
            LoadedMod lm = Vars.mods.getMod(ModTechTree.class);
            if (lm == null) return;
            ModMeta meta = lm.meta;
            String desc = meta.description;
            if (desc == null || desc.trim().isEmpty()) return;
            String seenKey = "mod-" + meta.name + "-introSeen-" + (meta.version == null ? "0" : meta.version);
            if (Core.settings.getBool(seenKey, false)) return;
            String title = (meta.displayName != null && !meta.displayName.isEmpty()) ? meta.displayName : meta.name;
            BaseDialog d = new BaseDialog(title);
            d.cont.add(desc).width(420f).wrap().pad(8f);
            d.cont.row();
            CheckBox noAgain = new CheckBox("下次不再显示");
            d.cont.add(noAgain).padTop(6f);
            d.cont.row();
            d.buttons.defaults().size(200f, 60f);
            d.buttons.button("知道了", () -> {
                if (noAgain.isChecked()) Core.settings.put(seenKey, true);
                d.hide();
            });
            d.show();
        } catch (Throwable ignored) {
        }
    }

    // ---------------- JSON 模型（字段名必须与 TechTreeUI.TechTreeModel 一致） ----------------

    static class Model {
        public String id = "";
        public String displayName = "";
        public String planet = "custom"; // serpulo | erekir | custom
        public boolean vanilla = false;
        public ArrayList<NodeData> nodes = new ArrayList<>();
    }

    static class NodeData {
        public String id = "";
        public String name = "";
        public String contentRef = "";   // 例如 "block:conveyor"
        public String parentId = "";     // 空 = 根节点
        public ArrayList<String> reqs = new ArrayList<>();
        public float x = 0, y = 0;
    }
}
