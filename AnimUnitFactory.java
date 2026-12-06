package newtest;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.scene.ui.Image;
import arc.scene.ui.layout.Table;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.Nullable;
import arc.util.Scaling;
import arc.util.Strings;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.Effect;
import mindustry.gen.Building;
import mindustry.gen.Icon;
import mindustry.gen.Unit;
import mindustry.game.EventType;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.type.LiquidStack;
import mindustry.type.UnitType;
import mindustry.ui.Bar;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.blocks.ItemSelection;
import mindustry.world.blocks.payloads.Payload;
import mindustry.world.blocks.payloads.UnitPayload;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.blocks.units.UnitFactory.UnitFactoryBuild;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;
import mindustry.world.meta.StatValues;

/**
 * 动画版 UnitFactory（运行时动态渲染，多贴图分层动画）。
 * 复用 AnimWall 的纯函数求值 / 绘制逻辑（预览=游玩同源）。
 * 继承原生 UnitFactory，仅重写 buildType 与 Build.draw()：保留原方块全部功能
 * （发电 / 钻探 / 运输 / 产兵 …），叠加多贴图分层动画。
 *
 * 11/18：一台方块同时做【制造】和【升级】，编辑器里两套参数同页编辑：
 *   · 制造 = 原版 plans（unit / time / requirements），逻辑完全沿用 UnitFactory.updateTile；
 *   · 升级 = 原版重构机的 constructTime + upgrades(Seq&lt;UnitType[]&gt;，元素 [旧单位, 新单位])。
 *     引擎事实：这两样是 Reconstructor 才有的字段，UnitFactory 没有；本类自己声明同名同类型的
 *     public 字段，ContentParser 就能从 json 里读，工具参数页也能当普通字段编辑。
 *     引擎真正缺的是流水线：UnitFactory$UnitFactoryBuild.acceptPayload 恒 return false（:340-342），
 *     且 payload 槽只有一个、updateTile 每 tick 无条件 moveOutPayload() 往外推。acceptPayload 是
 *     Build 的虚方法，子类覆写即可让单位送进来；输入槽只能自己加（本类 inPayload）。
 *   规则：送进来的单位必须是 upgrades 里某个配方的「旧单位」，凑齐 constructTime 后原地变成该配方的
 *   「新单位」（写进 payload 槽，照常从建造朝向推出）。upgrades 没写时退回扫引擎里所有重构机的升级链，
 *   保持「制造厂也能吃前置单位」的旧行为。没有送单位时，制造行为与原版完全一致。
 */
public class AnimUnitFactory extends UnitFactory {
    /** 运行时动画描述（与 AnimWall.animSpec 同格式），由 AnimEditUI 编辑/打包写入 */
    public String animSpec = "";

    /** 升级配方：[[旧单位, 新单位], ...]（与 Reconstructor.upgrades 完全同构，引擎可直接解析） */
    public Seq<UnitType[]> upgrades = new Seq<>();
    /** 升级耗时（帧，60帧=1秒） */
    public float constructTime = 120f;

    /**
     * 每份配方自己的消耗（与 plans / upgrades 同序；越界或没写 = 这条配方没有额外消耗）。
     * 引擎事实：原版只有 plans[].requirements（固体，制造完成时一次性扣）；升级配方根本没有消耗字段，
     * 制造也没有液体/气体消耗。所以这里自己补：固体用 items，液体/气体用 liquids
     * （Mindustry 里"气体"就是液体的一种，走同一套 LiquidStack）。
     */
    public static class RecipeCost {
        public ItemStack[] items = new ItemStack[0];
        public LiquidStack[] liquids = new LiquidStack[0];
        /** 这条配方自己的耗时（帧，60帧=1秒）。0 = 用全局 constructTime。
         *  只有升级配方用得上（制造方案的耗时写在各条 plans[].time 里）。 */
        public float time = 0f;
    }

    /** 制造方案每条的消耗（与 plans 同序）：只用 liquids —— 固体仍由引擎原生的 plans[].requirements 负责 */
    public Seq<RecipeCost> planCosts = new Seq<>();
    /** 升级配方每条的消耗（与 upgrades 同序）：items（固体）+ liquids（液体/气体） */
    public Seq<RecipeCost> upgradeCosts = new Seq<>();

    private AnimWall.Spec spec = new AnimWall.Spec();
    private boolean specDone;

    // 注意：引擎 content 加载后会校验 public/protected 字段不能为 null（报 "'pairCache' is missing!"），
    // 所以这里必须给初值，不能用 null 当"未构建"标记。
    private ObjectMap<UnitType, UnitType> pairCache = new ObjectMap<>();
    private int pairCacheSize = -1;
    private boolean pairsBuilt;

    public AnimUnitFactory(String name) {
        super(name);
        this.drawDisabled = false;
        // 配方级液体/气体消耗要有地方存 → 开液体存储（默认 40，可在参数页改 liquidCapacity）
        this.hasLiquids = true;
        this.liquidCapacity = 40f;
        // 强制动态绘制（与 AnimWall 一致）
        this.buildType = () -> new AnimUnitFactoryBuild();
    }

    /** 第 i 条制造方案的消耗（s == null 有额外消耗时才非空） */
    public @Nullable RecipeCost planCostOf(int i) {
        if (planCosts == null || i < 0 || i >= planCosts.size) return null;
        return planCosts.get(i);
    }

    /** 旧单位所在升级配方的序号（没有返回 -1） */
    public int upgradeIndexOf(UnitType from) {
        if (from == null || upgrades == null) return -1;
        for (int i = 0; i < upgrades.size; i++) {
            UnitType[] p = upgrades.get(i);
            if (p != null && p.length >= 2 && p[0] == from) return i;
        }
        return -1;
    }

    /** 第 i 条升级配方的消耗 */
    public @Nullable RecipeCost upgradeCostOf(int i) {
        if (upgradeCosts == null || i < 0 || i >= upgradeCosts.size) return null;
        return upgradeCosts.get(i);
    }

    /** 第 i 条升级配方的耗时（帧）：这条自己在 upgradeCosts[i].time 里配了就用自己的（各条互不影响），
     *  没配（0 / 越界）才退回全局 constructTime */
    public float upgradeTimeOf(int i) {
        RecipeCost c = upgradeCostOf(i);
        return c != null && c.time > 0f ? c.time : Math.max(1f, constructTime);
    }

    /** 升级配方里是不是点名要这种固体（原版 acceptItem 只认 plans[currentPlan].requirements，升级要的料会被拒收） */
    public boolean usesItem(Item item) {
        if (item == null || upgradeCosts == null) return false;
        for (RecipeCost c : upgradeCosts) {
            if (c == null || c.items == null) continue;
            for (ItemStack st : c.items) if (st != null && st.item == item) return true;
        }
        return false;
    }

    /** 有没有任何配方点名液体/气体（有才开液罐，见 init） */
    public boolean needsLiquid() {
        if (planCosts != null) {
            for (RecipeCost c : planCosts) if (c != null && c.liquids != null && c.liquids.length > 0) return true;
        }
        if (upgradeCosts != null) {
            for (RecipeCost c : upgradeCosts) if (c != null && c.liquids != null && c.liquids.length > 0) return true;
        }
        return false;
    }

    /** 有没有任何「配方级消耗」（详情页据此决定要不要画消耗那一段） */
    public boolean hasRecipeCost() {
        if (planCosts != null) {
            for (RecipeCost c : planCosts) if (c != null && c.liquids != null && c.liquids.length > 0) return true;
        }
        if (upgradeCosts != null) {
            for (RecipeCost c : upgradeCosts) {
                if (c == null) continue;
                if (c.items != null && c.items.length > 0) return true;
                if (c.liquids != null && c.liquids.length > 0) return true;
            }
        }
        return false;
    }

    /** 升级配方的固体消耗也要能存得下（原版只按 plans 算容量，升级要的料会存不下） */
    @Override
    public void initCapacities() {
        super.initCapacities();
        if (upgradeCosts != null) {
            for (RecipeCost c : upgradeCosts) {
                if (c == null || c.items == null) continue;
                for (ItemStack st : c.items) {
                    if (st == null || st.item == null || st.item.id >= capacities.length) continue;
                    capacities[st.item.id] = Math.max(capacities[st.item.id], st.amount * 2);
                    itemCapacity = Math.max(itemCapacity, st.amount * 2);
                }
            }
        }
    }

    @Override
    public void init() {
        // 只有真有配方点名液体/气体时才开液罐：否则游戏里会给方块多画一条空的「液体」栏，看着像"要喂液体"
        boolean needLiquid = needsLiquid();
        this.hasLiquids = needLiquid;
        if (needLiquid) {
            if (this.liquidCapacity <= 0f) this.liquidCapacity = 40f;
        } else {
            this.liquidCapacity = 0f;
        }
        super.init();
        this.drawCached = false;
        this.drawDynamic = true;
        this.drawDisabled = false;
        this.buildType = () -> new AnimUnitFactoryBuild();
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
            Log.err("[AnimUnitFactory] animSpec 解析失败", t);
        }
    }

    // ---------------- 升级配方表 ----------------

    /** 本方块自己的「旧单位 → 新单位」表；upgrades 为空时退回引擎里所有重构机的升级链。 */
    public ObjectMap<UnitType, UnitType> upgradePairs() {
        int sz = upgrades == null ? 0 : upgrades.size;
        if (pairsBuilt && pairCacheSize == sz) return pairCache;
        ObjectMap<UnitType, UnitType> m = new ObjectMap<>();
        try {
            if (sz > 0) {
                for (UnitType[] pair : upgrades) {
                    if (pair != null && pair.length >= 2 && pair[0] != null && pair[1] != null) m.put(pair[0], pair[1]);
                }
            } else {
                for (Block b : Vars.content.blocks()) {
                    if (!(b instanceof Reconstructor)) continue;
                    for (UnitType[] pair : ((Reconstructor) b).upgrades) {
                        if (pair != null && pair.length >= 2 && pair[0] != null && pair[1] != null) m.put(pair[0], pair[1]);
                    }
                }
            }
        } catch (Throwable t) {
            Log.err("[AnimUnitFactory] 升级配方表构建失败", t);
        }
        pairCache = m;
        pairCacheSize = sz;
        pairsBuilt = true;
        return m;
    }

    /** 旧单位 → 新单位（不在配方里返回 null，等于这台厂不收它） */
    public @Nullable UnitType upgradeTargetOf(UnitType from) {
        return from == null ? null : upgradePairs().get(from);
    }

    private static ObjectMap<UnitType, UnitType> upFromCache;

    /** 反向查：升级目标 to 的前置单位（编辑器/测试用，扫引擎里所有重构机的 upgrades）。 */
    public static @Nullable UnitType upgradeSourceOf(UnitType to) {
        if (to == null) return null;
        ObjectMap<UnitType, UnitType> m = upFromCache;
        if (m == null) {
            m = new ObjectMap<>();
            try {
                for (Block b : Vars.content.blocks()) {
                    if (!(b instanceof Reconstructor)) continue;
                    for (UnitType[] pair : ((Reconstructor) b).upgrades) {
                        if (pair != null && pair.length >= 2 && pair[0] != null && pair[1] != null) m.put(pair[1], pair[0]);
                    }
                }
            } catch (Throwable t) {
                Log.err("[AnimUnitFactory] 前置单位表构建失败", t);
            }
            upFromCache = m;   // content 在 init 之后不再变化，空表也缓存，避免每帧重扫
        }
        return m.get(to);
    }

    // ---------------- 游玩界面的「加法」：把重构机那一套也显示出来 ----------------

    /**
     * 详情页：原版只画「输出：制造方案」，这里把重构机的「生产时间 + 输出：旧单位 → 新单位」也加进去
     * （完全照 Reconstructor.setStats 的写法，只是同页并列，不替换制造那一段）。
     */
    @Override
    public void setStats() {
        super.setStats();   // UnitFactory：输出（制造方案 plans）
        if (upgrades == null || upgrades.isEmpty()) return;   // 没配升级配方就保持原版样子
        stats.add(Stat.productionTime, constructTime / 60f, StatUnit.seconds);
        stats.add(Stat.output, table -> {
            table.row();
            for (int i = 0; i < upgrades.size; i++) {
                UnitType[] pair = upgrades.get(i);
                if (pair == null || pair.length < 2 || pair[0] == null || pair[1] == null) continue;
                if (!pair[0].unlockedNow() || !pair[1].unlockedNow()) continue;
                table.table(Styles.grayPanel, t -> {
                    t.left();
                    t.image(pair[0].uiIcon).size(40f).pad(10f).left().scaling(Scaling.fit)
                        .with(img -> StatValues.withTooltip(img, pair[0]));
                    t.table(info -> {
                        info.add(pair[0].localizedName).left();
                        info.row();
                    }).pad(10f).left();
                }).fill().padTop(5f).padBottom(5f);
                table.table(Styles.grayPanel, t -> t.image(Icon.right).color(Pal.darkishGray).size(40f).pad(10f))
                    .fill().padTop(5f).padBottom(5f);
                table.table(Styles.grayPanel, t -> {
                    t.left();
                    t.image(pair[1].uiIcon).size(40f).pad(10f).right().scaling(Scaling.fit)
                        .with(img -> StatValues.withTooltip(img, pair[1]));
                    t.table(info -> {
                        info.add(pair[1].localizedName).right();
                        info.row();
                    }).pad(10f).right();
                }).fill().padTop(5f).padBottom(5f);
                table.row();
                // 这条升级配方自己的消耗：跟在这条配方下面，不单独占「输入」栏
                appendCost(table, upgradeCostOf(i));
            }
            // 制造方案的液体/气体（原版那行只画固体 requirements，液体/气体引擎完全不显示）
            for (int i = 0; i < plans.size; i++) {
                RecipeCost c = planCostOf(i);
                if (c == null || c.liquids == null || c.liquids.length == 0) continue;
                UnitFactory.UnitPlan plan = plans.get(i);
                final int pIdx = i;
                table.table(Styles.black6, t -> {
                    t.left();
                    t.add("[lightgray]液体/气体[/]").left().padLeft(6f);
                    if (plans.get(pIdx).unit != null) t.add(plans.get(pIdx).unit.localizedName).left().padLeft(6f).padRight(6f);
                    for (LiquidStack st : c.liquids) {
                        if (st == null || st.liquid == null) continue;
                        t.image(st.liquid.uiIcon).size(26f).scaling(Scaling.fit).padLeft(6f)
                            .with(img -> StatValues.withTooltip(img, st.liquid));
                        t.add(Strings.autoFixed(st.amount, 1)).padLeft(2f);
                    }
                }).fill().padTop(2f).padBottom(2f);
                table.row();
            }
        });
    }

    /** 把一条配方自己的消耗（固体 / 液体·气体）画成一行小字；没配就什么都不画 */
    private void appendCost(Table table, @Nullable RecipeCost c) {
        if (c == null) return;
        boolean anyItems = c.items != null && c.items.length > 0;
        boolean anyLiquids = c.liquids != null && c.liquids.length > 0;
        if (!anyItems && !anyLiquids) return;
        table.table(Styles.black6, t -> {
            t.left();
            t.add("[lightgray]消耗[/]").left().padLeft(6f);
            if (anyItems) for (ItemStack st : c.items) {
                if (st == null || st.item == null) continue;
                t.image(st.item.uiIcon).size(26f).scaling(Scaling.fit).padLeft(6f)
                    .with(img -> StatValues.withTooltip(img, st.item));
                t.add(String.valueOf(st.amount)).padLeft(2f);
            }
            if (anyLiquids) for (LiquidStack st : c.liquids) {
                if (st == null || st.liquid == null) continue;
                t.image(st.liquid.uiIcon).size(26f).scaling(Scaling.fit).padLeft(6f)
                    .with(img -> StatValues.withTooltip(img, st.liquid));
                t.add(Strings.autoFixed(st.amount, 1)).padLeft(2f);
            }
        }).fill().padBottom(4f);
        table.row();
    }

    /** 状态条：原版那几条（生命/电力/物品/制造进度/单位）之外，再加一条「升级进度」。 */
    @Override
    public void setBars() {
        super.setBars();
        addBar("upgrade", e -> new Bar(
            () -> Core.bundle.format("bar.progress",
                Strings.autoFixed(Mathf.clamp(e instanceof AnimUnitFactoryBuild
                    ? ((AnimUnitFactoryBuild) e).upProgress / ((AnimUnitFactoryBuild) e).upgradeNeed() : 0f) * 100f, 0)),
            () -> Pal.accent,
            () -> Mathf.clamp(e instanceof AnimUnitFactoryBuild
                ? ((AnimUnitFactoryBuild) e).upProgress / ((AnimUnitFactoryBuild) e).upgradeNeed() : 0f)));
    }

    public class AnimUnitFactoryBuild extends UnitFactoryBuild {
        /** 首次绘制时刻（每个方块各自从头播） */
        public float animStart = -1f;

        /** 送进来的待升级单位（独立于 payload 产物槽，否则会被原版 moveOutPayload 推出去） */
        public @Nullable UnitPayload inPayload;
        /** 升级进度（0..constructTime） */
        public float upProgress;
        /**
         * 升级「构造光效」自己的推进量（Drawf.construct 的 alpha / time 两个入参）。
         * 不借用 super 的 speedScl / time：那两个是制造线的口径，制造停摆时会被原版 lerp 回 0，
         * 升级光效就会跟着一起灭；各用各的才互不干扰。
         */
        public float upAnimScl, upAnimTime;

        /**
         * 面板只留「造什么单位」——不再画那排【出厂单位的命令】。
         * 引擎事实（UnitFactory.buildConfiguration，反编译 UnitFactory.java :299-337）：
         *   原版在「生产单位选择表」下面还会再画一排命令图标（unit.commands：move / enterPayload /
         *   repair / rebuild / assist / loadUnits / unloadPayload …）。装载、卸载、建造、协助是支援型
         *   （飞行辅助）单位才有的命令，而且它只是给「造出来的单位」预设默认命令，并不会让单位进入方块。
         * 所以这里照抄选择表那一段，命令图标一律不画。
         */
        @Override
        public void buildConfiguration(Table table) {
            Seq<UnitType> units = new Seq<>();
            for (UnitFactory.UnitPlan plan : AnimUnitFactory.this.plans) {
                // 不再按 unlockedNow() 过滤：五级单位在战役里没研究时会被藏掉，选都选不到。
                // 项目自己的制造厂只管「json 里写了什么」，封禁的才跳过。
                if (plan.unit != null && !plan.unit.isBanned()) {
                    units.add(plan.unit);
                }
            }
            if (!units.isEmpty()) {
                ItemSelection.buildTable(AnimUnitFactory.this, table, units,
                    () -> currentPlan == -1 ? null : AnimUnitFactory.this.plans.get(currentPlan).unit,
                    unit -> configure(AnimUnitFactory.this.plans.indexOf(u -> u.unit == unit)),
                    AnimUnitFactory.this.selectionRows, AnimUnitFactory.this.selectionColumns);
            } else {
                table.table(Styles.black3, t -> t.add("@none").color(Color.lightGray));
            }
            // 加法：同一个面板里再列一行「升级配方」（旧单位 → 新单位，只读，点它不改变任何设置）
            if (upgrades != null && !upgrades.isEmpty()) {
                try {
                    table.row();
                    Table up = new Table();
                    up.left();
                    up.add("[lightgray]升级[/]").padRight(6f);
                    for (UnitType[] pair : upgrades) {
                        if (pair == null || pair.length < 2 || pair[0] == null || pair[1] == null) continue;
                        Image from = up.image(pair[0].uiIcon).size(32f).scaling(Scaling.fit).padRight(2f).get();
                        StatValues.withTooltip(from, pair[0]);
                        up.image(Icon.right).color(Pal.darkishGray).size(22f).padRight(2f);
                        Image to = up.image(pair[1].uiIcon).size(32f).scaling(Scaling.fit).padRight(10f).get();
                        StatValues.withTooltip(to, pair[1]);
                    }
                    table.add(up).left().padTop(4f);
                } catch (Throwable t) {
                    Log.err("[AnimUnitFactory] 面板升级配方渲染失败", t);
                }
            }
        }

        // ---------------- 升级（吃前置单位） ----------------

        @Override
        public boolean acceptPayload(Building source, Payload payload) {
            if (!(payload instanceof UnitPayload) || this.inPayload != null) return false;
            Unit u = ((UnitPayload) payload).unit;
            UnitType target = AnimUnitFactory.this.upgradeTargetOf(u == null ? null : u.type);
            if (target == null || target.isBanned()) return false;
            // 引擎侧没有任何「单位容量 / payload 尺寸 / 队伍上限」拦这里：
            // PayloadBlockBuild.acceptPayload 只查 payload==null；Units.canCreate 只被 RTS AI 用；
            // payload.size()(=hitSize) 不参与判收。原版这里也不查解锁（Reconstructor 只查 hasUpgrade）。
            // 之前多写的 unlockedNowHost() 会把没解锁的五级单位挡在外面，已去掉。
            return true;
        }

        /**
         * 「接受单位」入口 —— 引擎里它不是一个面板按钮，而是「点方块把单位塞进去」这条路：
         *   InputHandler/CommandAI 走 canControlSelect → onControlSelect（原版 UnitFactory 恒 false，所以点了没反应）。
         * 这里照 Reconstructor 的样子放开：只要它在升级配方里就能被点进来。
         */
        @Override
        public boolean acceptUnitPayload(Unit unit) {
            if (unit == null || this.inPayload != null) return false;
            UnitType target = AnimUnitFactory.this.upgradeTargetOf(unit.type);
            return target != null && !target.isBanned();
        }

        /**
         * 「能不能把单位塞进来」——原版 PayloadBlockBuild.canControlSelect 的条件里有两条是死结：
         *   `unit.spawnedByCore` 直接拒收（核心造出来的单位全被挡，五级单位基本都是从核心出的）；
         *   位置判定：非腿式地面单位要 `within(方块中心, 8*size*0.7 + hitSize/2)`，
         *   腿式单位（`allowLegStep`，reign 就是）必须 `unit.tileOn().build == this` ——
         *   即必须站在方块自己那一格上，而方块是实心的，腿式单位根本站不上去 → 永远 false；
         *   飞行单位 `isGrounded()` 为 false，同样永远 false。
         * 这里照旧保留「有产物槽/输入槽就不收、必须在这条升级配方的旧单位里」，位置放宽成"贴着方块一圈"，
         * 核心造出来的、腿式、飞行单位都能被点进来 / 被 enterPayload 命令走进来。
         */
        @Override
        public boolean canControlSelect(Unit unit) {
            if (unit == null || unit.dead() || unit.team != this.team) return false;
            // 只拦输入槽（一台在等就不收第二台）；产物槽被制造单位占着不该挡入口 ——
            // 制造线较快时产物槽几乎常满，按原写法点方块永远收不进来（表现为「无法升级」）
            if (this.inPayload != null) return false;
            if (!acceptUnitPayload(unit)) return false;
            float sizePx = AnimUnitFactory.this.size * 8f;
            return unit.within(this, sizePx / 2f + Math.max(unit.hitSize, sizePx) / 2f + 12f);
        }

        /**
         * 点方块投送：原版 PayloadBlockBuild.onControlSelect 会把单位塞进【产物槽】(payload)，
         * 而制造厂的产物槽每帧 moveOutPayload 往外推 —— 塞进去马上被推出来，等于白点。
         * 所以这里改塞进独立输入槽 inPayload（与 payload 投送路径 handlePayload 同一套）。
         */
        @Override
        public void onControlSelect(Unit player) {
            if (!acceptUnitPayload(player)) return;
            handleUnitPayload(player, p -> {
                this.inPayload = (UnitPayload) p;
                // 朝向口径按引擎：payload/unit 的 rotation 就是单位「真实朝向」，等于出厂方向 rotdeg()；
                // 图标绘制时再 -90（UnitPayload.draw / Drawf.construct 都这么减），所以这里绝不能先减掉 90。
                this.inPayload.set(this.x, this.y, rotdeg());
                this.upProgress = 0f;
                this.upAnimScl = this.upAnimTime = 0f;   // 每台新进来的单位从 0 起播光效
            });
        }

        /** 引擎每条投送路径都是先 acceptPayload 再 handlePayload（PayloadUnit / CommandAI / InputHandler / PayloadConveyor），
         *  这里把能收的前置单位存进独立输入槽；其余一律走原版（原版对制造厂是拒收）。 */
        @Override
        public void handlePayload(Building source, Payload payload) {
            if (payload instanceof UnitPayload && acceptPayload(source, payload)) {
                inPayload = (UnitPayload) payload;
                inPayload.set(this.x, this.y, rotdeg());
                upProgress = 0f;
                upAnimScl = upAnimTime = 0f;   // 同上
                return;
            }
            super.handlePayload(source, payload);
        }

        /**
         * 原版 acceptItem 的判据是「当前制造方案 requirements 里点了名，且没到 getMaximumAccepted」：
         * 升级配方配的固体（upgradeCosts.items）原版一律拒收 → 罐车/传送带送不进来 → 这条配方永远凑不齐料。
         * 这里做加法：原版收了就收；原版不收的，只要某条升级配方点名要它，也照常收（容量已由 initCapacities 放大）。
         */
        @Override
        public boolean acceptItem(Building source, Item item) {
            if (super.acceptItem(source, item)) return true;
            return AnimUnitFactory.this.usesItem(item) && this.items.get(item) < this.getMaximumAccepted(item);
        }

        /** 只有配方里点名的液体/气体才收（原版 acceptLiquid 只看 consumes 里静态声明过的液体） */
        @Override
        public boolean acceptLiquid(Building source, Liquid liquid) {
            if (!block.hasLiquids || liquid == null) return false;
            if (AnimUnitFactory.this.planCosts != null) {
                for (RecipeCost c : AnimUnitFactory.this.planCosts) if (usesLiquid(c, liquid)) return true;
            }
            if (AnimUnitFactory.this.upgradeCosts != null) {
                for (RecipeCost c : AnimUnitFactory.this.upgradeCosts) if (usesLiquid(c, liquid)) return true;
            }
            return false;
        }

        boolean usesLiquid(RecipeCost c, Liquid liquid) {
            if (c == null || c.liquids == null) return false;
            for (LiquidStack st : c.liquids) if (st != null && st.liquid == liquid) return true;
            return false;
        }

        /** 这条配方的料齐不齐（固体按整份、液体/气体按整份算） */
        boolean canPay(RecipeCost c) {
            if (c == null) return true;
            if (c.items != null) for (ItemStack st : c.items) {
                if (st == null || st.item == null) continue;
                if (items.get(st.item) < st.amount) return false;
            }
            if (c.liquids != null) for (LiquidStack st : c.liquids) {
                if (st == null || st.liquid == null) continue;
                if (liquids.get(st.liquid) < st.amount) return false;
            }
            return true;
        }

        void pay(RecipeCost c) {
            if (c == null) return;
            if (c.items != null) for (ItemStack st : c.items) {
                if (st != null && st.item != null) items.remove(st.item, st.amount);
            }
            if (c.liquids != null) for (LiquidStack st : c.liquids) {
                if (st != null && st.liquid != null) liquids.remove(st.liquid, st.amount);
            }
        }

        /** 输入槽里有单位在等升级时，也要向电网报「要用电」：否则 updateConsumption 把 efficiency 按 0 算，
         *  升级进度（按 power.status 推进）永远起不来。 */
        @Override
        public boolean shouldConsume() {
            if (inPayload != null) return this.enabled && this.team.activateUnitFactories();
            return super.shouldConsume();
        }

        /** 当前这条升级配方要用的耗时（帧）：按输入槽里那台单位查到它自己的配方；没单位时退回全局 */
        public float upgradeNeed() {
            Unit in = inPayload == null ? null : inPayload.unit;
            if (in == null) return Math.max(1f, AnimUnitFactory.this.constructTime);
            return AnimUnitFactory.this.upgradeTimeOf(AnimUnitFactory.this.upgradeIndexOf(in.type));
        }

        @Override
        public void updateTile() {
            // 制造：原版逻辑不动；但这条制造方案若配了液体/气体，就「料齐才推进」
            RecipeCost planCost = AnimUnitFactory.this.planCostOf(currentPlan);
            boolean planReady = canPay(planCost);
            float eff = this.efficiency;
            float p0 = this.progress;
            // UnitFactory 只看 efficiency > 0 决定进度涨不涨：料不齐 或 输入槽里有单位在等升级，就先不造新单位
            // （否则制造线会把唯一的产物槽长期占满，升级产物永远腾不出位置）
            if (!planReady || inPayload != null) this.efficiency = 0f;
            super.updateTile();
            this.efficiency = eff;
            // progress 被 %= 回绕 = 这一帧刚造出一台 → 这时才扣料（与原版扣固体材料的时机一致）
            if (planCost != null && planReady && this.progress < p0) pay(planCost);
            if (inPayload == null) return;

            // 每帧把它摆正：位置钉在方块中心，朝向钉在出厂方向 rotdeg()。
            // （投送进来的 payload 可能还带着上一步的位置/角度，靠这一行自动纠正，和出厂单位一致）
            if (inPayload.unit != null) inPayload.set(this.x, this.y, rotdeg());

            Unit in = inPayload.unit;
            UnitType target = AnimUnitFactory.this.upgradeTargetOf(in == null ? null : in.type);
            if (target == null || inPayload.isDead()) {
                dropInput();      // 配方被改 / 单位失效：放回地面，不吞
                return;
            }

            float need = upgradeNeed();
            // 这条升级配方自己的消耗（固体+液体/气体）：没配就是 null，行为与原来完全一样
            RecipeCost upCost = AnimUnitFactory.this.upgradeCostOf(
                AnimUnitFactory.this.upgradeIndexOf(in == null ? null : in.type));
            // 升级不再借用制造口径的 efficiency（它含「产物槽空 / 方案料齐 / 有方案」这些条件，
            // 产物槽被占时就会把它锁成 0，升级永远不涨）；改成原版重构机同口径：
            // 通电就按电力满足度推进，没配电力（consPower 为 null）就恒为 1。
            float upSpeed = (this.enabled && this.team.activateUnitFactories())
                ? (this.block.hasPower && this.block.consPower != null ? this.power.status : 1f) : 0f;
            if (upSpeed > 0f && upProgress < need && canPay(upCost)) {
                upProgress += upSpeed * this.delta() * Vars.state.rules.unitBuildSpeed(this.team);
            }
            // 升级光效自己推进（原版 Reconstructor 是 progress 涨 + speedScl/time 一起涨，光效才会转）
            boolean upWorking = upSpeed > 0f && upProgress < need;
            upAnimScl = Mathf.lerpDelta(upAnimScl, Mathf.num(upWorking), 0.05f);
            upAnimTime += this.delta() * upAnimScl * Vars.state.rules.unitBuildSpeed(this.team);
            // 产物槽被占就等它自己走：super.updateTile 里的 moveOutPayload 每帧在推进外送。
            // 绝不能 payVector.setZero() + dumpPayload() 去抢槽 —— 那会把外送进度清零，
            // 再把产物拽回方块实心中心，dump() 必然失败 → 每帧重置 → 永远出不去、progress 每帧被清 0。
            if (upProgress >= need && this.payload == null) {
                pay(upCost);          // 升级完成才扣这条配方的料
                Unit unit = target.create(this.team);
                if (unit.isCommandable()) {
                    if (this.commandPos != null) unit.command().commandPosition(this.commandPos);
                    unit.command().command(this.command == null && unit.type.defaultCommand != null
                        ? unit.type.defaultCommand : this.command);
                }
                AnimUnitFactory.this.createSound.at(this, 1f + Mathf.range(0.06f), AnimUnitFactory.this.createSoundVolume);
                // 原版 Reconstructor 完成时的两下特效（原来只放了音效，震屏与烟尘都缺）
                Effect.shake(2f, 3f, this);
                Fx.producesmoke.at(this);
                this.payload = new UnitPayload(unit);
                this.payVector.setZero();
                this.payRotation = rotdeg();   // 产物一出现就朝向出厂方向，别等外送时才转（否则和制造中的朝向不一致）
                upProgress = 0f;
                finishInput();
                Events.fire(new EventType.UnitCreateEvent(unit, this));
            }
            upProgress = Mathf.clamp(upProgress, 0f, need);
        }

        void finishInput() {
            try {
                if (inPayload != null && inPayload.unit != null) inPayload.unit.remove();
                if (inPayload != null) inPayload.set(x, y, rotdeg());
            } catch (Throwable t) {
                Log.err("[AnimUnitFactory] 消耗输入单位失败", t);
            }
            inPayload = null;
        }

        void dropInput() {
            try {
                inPayload.set(x, y, rotdeg());
                inPayload.dump();
            } catch (Throwable t) {
                Log.err("[AnimUnitFactory] 放回输入单位失败", t);
            }
            inPayload = null;
        }

        @Override
        public void onRemoved() {
            super.onRemoved();
            dropInput();
        }

        @Override
        public void onDestroyed() {
            if (inPayload != null) {
                try { inPayload.destroyed(); } catch (Throwable ignored) {}
                inPayload = null;
            }
            super.onDestroyed();
        }

        /** 存档带上输入槽与升级进度（旧档 revision 更小时按缺省读，不读多余字节） */
        @Override
        public byte version() {
            return 5;
        }

        @Override
        public void write(Writes write) {
            super.write(write);
            write.f(upProgress);
            Payload.write(inPayload, write);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            if (revision >= 5) {
                upProgress = read.f();
                Payload p = Payload.read(read);
                inPayload = p instanceof UnitPayload ? (UnitPayload) p : null;
            } else if (revision >= 4) {
                Payload p = Payload.read(read);
                inPayload = p instanceof UnitPayload ? (UnitPayload) p : null;
            }
            if (inPayload != null) inPayload.set(x, y, rotdeg());
        }

        @Override
        public void draw() {
            // 先画原生方块（保留钻探 / 运输 / 炮塔等原生渲染），再叠加多贴图分层动画
            super.draw();
            if (inPayload != null) {
                // 等升级的那台前置单位就摆在方块中心（和重构机一样，按进度淡）
                float frac = Mathf.clamp(upProgress / upgradeNeed());
                float rot = inPayload.rotation() - 90f;
                Draw.z(35.05f);
                Draw.alpha(0.55f + 0.45f * (1f - frac));
                Draw.rect(inPayload.unit.type.fullIcon, this.x, this.y, rot);
                Draw.reset();
                // 原版 Reconstructor 的「构造光效」（跟着进度转的着色进度环）：原来整段缺失，只画了张半透明图标
                UnitType upTo = AnimUnitFactory.this.upgradeTargetOf(inPayload.unit == null ? null : inPayload.unit.type);
                if (upTo != null) {
                    Draw.draw(35.1f, () -> Drawf.construct(this, upTo, rot, frac, upAnimScl, upAnimTime));
                }
            }
            ensureSpec();
            int ticks = 0;
            if (animStart < 0f) animStart = Time.time;
            ticks = AnimWall.animTicks(Time.time, animStart);
            AnimWall.drawAll(this, spec, ticks, false);
        }
    }
}
