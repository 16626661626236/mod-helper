package newtest;

import arc.math.geom.Rect;
import mindustry.Vars;
import mindustry.game.Team;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.Cliff;
import mindustry.world.blocks.environment.StaticWall;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * 本 Mod 核心（标签类）。
 *
 * 原版「核心盖核心」有三条尺寸/类型判据，本类各接管：
 *
 * 1) CoreBlock.canPlaceOn 末步 「目标必须是核心 && this.size > 目标.size」
 *    —— 同尺寸 / 更小 / 目标不是核心一律拒；本类这一条不再判断，
 *    只保留资源与核心区地面（requiresCoreZone 开关）这两条真实条件。
 *
 * 2) Block.canReplace 里的 replaceable / 同尺寸 / 同 BlockGroup 判据
 *    —— 核心天然 replaceable=false，任何方块都盖不上去；本类除了地图级特权方块
 *    （privileged 的 world-processor 一族）和地形物件（StaticWall / Cliff），其余一律放行（含同型号）。
 *
 * 3) Build.validPlaceIgnoreUnits 里的几何闸：type.bounds ⊇ check.block.bounds
 *    —— 只认 Block.bounds，canReplace 绕不过去（那条只决定 ConstructBuild 分支）。
 *    本类的 bounds 在「待建核心覆盖的格上已有建筑」时返回【自身真实占地 ∪ 这些建筑真实占地】的并集，
 *    于是「包含」天然成立：任意尺寸、任意错位、任意建筑都能盖上去。
 *
 * 以下原版限制一条都没破，仍由引擎自己判定：
 *  · 地面 placeableOn / 深水 floating / requiresWater / placeableLiquid
 *  · 暗度 ignoreBuildDarkness、staticFog、derelict、敌方领地 interactable
 *  · 放置范围、敌人核心重叠、isOverPlacementLimit、单位重叠
 *  · 非核心区地面（requiresCoreZone 打开时）、建造材料（requirements + core 库存）
 *
 * bounds 不是伪造尺寸：空地与建成之后都走 super，真实占地仍是 size*8，
 * 贴图、碰撞 hitbox、寻路邻接、容量、放置预览框全部不受影响
 * （预览与裁剪用的是 size*8 / drawx / drawy，不读 bounds）。
 */
public class ModCoreBlock extends CoreBlock {

    public ModCoreBlock(String name) {
        super(name);
    }

    @Override
    public boolean canReplace(Block other) {
        if (other == null) {
            return false;
        }
        // 地图级特权方块（world-processor / world-cell / world-message / world-switch）不碰
        if (other.privileged) {
            return false;
        }
        // 地图地形（石头墙 StaticWall / 悬崖 Cliff）不碰：那是地形不是建筑
        if (other instanceof StaticWall || other instanceof Cliff) {
            return false;
        }
        // 其余一律可替换：核心（含原版 replaceable=false 的核心）、任意占地大小、任意 BlockGroup，
        // 同型号也放行（原版靠 replaceable=false 连自己都盖不上，实测卡点在 Build 第 216 行）
        return true;
    }

    @Override
    public boolean canPlaceOn(Tile tile, Team team, int rotation) {
        if (tile == null) {
            return false;
        }
        if (Vars.state.isEditor() || Vars.state.rules.coreBuildAndConfig) {
            return true;
        }
        CoreBlock.CoreBuild core = team.core();
        tile.getLinkedTilesAs(this, tempTiles);
        if (!tempTiles.contains(o -> !o.floor().allowCorePlacement || o.block() instanceof CoreBlock)) {
            return true;
        }
        if (core == null || (!Vars.state.rules.infiniteResources
            && !core.items.has(requirements, Vars.state.rules.buildCostMultiplier))) {
            return false;
        }
        // 与 vanille 的差别只有「不再要求目标是核心、也不再比较边长」这两处；
        // 核心区地面这一条仍按原版 requiresCoreZone 开关走：
        //   本 Mod 核心 json 里 requiresCoreZone=false，所以普通地面（沙地 / 野地）上也能直接建，
        //   若某个核心实例把它设成 true，就仍要求覆盖格整体是可放核心的核心区地面（原版同一条）。
        // 地面 placeableOn / 深水 / 暗度 / 敌我 / 范围 / 单位重叠这些判据都在引擎
        // Build.validPlaceIgnoreUnits 第 215/227 行，不在这里，仍未放开。
        return !requiresCoreZone || tempTiles.allMatch(o -> o.floor().allowCorePlacement);
    }

    /**
     * 放置几何闸豁免（Build.validPlaceIgnoreUnits 里的 type.bounds ⊇ check.block.bounds）。
     *
     * 返回【自身真实占地 ∪ 覆盖格内所有建筑真实占地】的并集：
     *   - 目标格上已有核心 / 建筑时，并集必然包含它 → 任意尺寸、任意错位都放行；
     *   - 只盖到邻块一部分（锚点格是空地、边角压在别的多格建筑上）时同样成立；
     *   - 覆盖格全是空地时退回 super 的真实矩形 → 空地仍按原版几何判据。
     *
     * 没有伪造 this.size：贴图、碰撞 hitbox、寻路邻接、容量、放置预览框全部按 size*8 走，不读 bounds。
     * 已建成的本核心被当作「旧方块」查询时（CoreBlock.onRemoved / Logic.checkOverlappingPlans /
     * 放置计划裁剪），并集退化为它自己的真矩形，行为与原版一致。
     */
    @Override
    public Rect bounds(int x, int y, Rect rect) {
        Rect real = super.bounds(x, y, rect);
        if (Vars.world == null) {
            return real;
        }
        int off = -(size - 1) / 2;
        float minX = real.x, minY = real.y, maxX = real.x + real.width, maxY = real.y + real.height;
        boolean any = false;
        for (int dx = 0; dx < size; dx++) {
            for (int dy = 0; dy < size; dy++) {
                Tile t = Vars.world.tile(x + off + dx, y + off + dy);
                if (t == null || t.build == null) {
                    continue;
                }
                Block existing = t.block();
                float exCx = t.centerX() * 8f + existing.offset; // 该格所属建筑的中心（与 Block.bounds 同口径）
                float exCy = t.centerY() * 8f + existing.offset;
                float exS = existing.size * 8f;
                minX = Math.min(minX, exCx - exS * 0.5f);
                minY = Math.min(minY, exCy - exS * 0.5f);
                maxX = Math.max(maxX, exCx + exS * 0.5f);
                maxY = Math.max(maxY, exCy + exS * 0.5f);
                any = true;
            }
        }
        if (any) {
            real.set(minX, minY, maxX - minX, maxY - minY);
        }
        return real;
    }
}
