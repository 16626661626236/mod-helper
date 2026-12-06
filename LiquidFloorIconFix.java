package newtest;

import arc.Core;
import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.type.Liquid;
import mindustry.world.Block;
import mindustry.world.blocks.environment.Floor;

/**
 * 11/13 无贴图液体地面的编辑器图标兜底。
 *
 * 引擎实证（CFR 反编译 Mindustry.jar v160.5）：
 *  - 地图编辑器方块面板 MapEditorDialog.rebuildBlockSelection 遍历 Vars.content.blocks()，
 *    过滤条件之一是 Core.atlas.isFound(block.uiIcon)；图标回退到 error 区域即被跳过、不在面板显示。
 *  - UnlockableContent.loadIcon()：fullIcon / uiIcon 按 名字-贴图/名字1 多级 find 回退，
 *    无对应 sprite 时最终落到 error 区域；编辑器按钮直接读 block.uiIcon 字段，不走 getDisplayIcon。
 *  - Floor.getDisplayIcon() 在 liquidDrop != null 时本就回退 liquidDrop.uiIcon，
 *    但只用于游玩内图标，编辑器面板不调用该方法。
 *
 * 注意：TextureAtlas.isFound(region) 仅判断 region != error，当 uiIcon 为 null 时返回 true，
 * 因此缺失判定必须同时覆盖「uiIcon == null」与「!isFound」两种情况，空图标才会被兜底。
 *
 * 本补丁：内容初始化完成（ContentInitEvent）后，对「有 liquidDrop 但自身图标缺失（null/error）」
 * 的 Floor，把 uiIcon/fullIcon 回退为关联液体的图标（与 Floor.getDisplayIcon 同一兜底语义）。
 * 仅补编辑器/面板图标，不生成贴图、不改地形渲染；地形仍由 cacheLayer 着色器 + 主色决定。
 * 已有自身贴图的方块图标命中图集，直接跳过，不受影响。
 */
public final class LiquidFloorIconFix {

    private LiquidFloorIconFix() {}

    /** 由 mod 主类构造期注册；ContentInitEvent 在内容 init/postInit 全部完成后才触发。 */
    public static void install() {
        Events.on(EventType.ContentInitEvent.class, e -> apply());
    }

    private static void apply() {
        try {
            if (Vars.content == null || Core.atlas == null) return;
            for (Block block : Vars.content.blocks()) {
                if (!(block instanceof Floor floor)) continue;
                Liquid drop = floor.liquidDrop;
                if (drop == null) continue;
                boolean uiMissing = block.uiIcon == null || !Core.atlas.isFound(block.uiIcon);
                if (!uiMissing) continue;
                if (!Core.atlas.isFound(drop.uiIcon)) continue;
                block.uiIcon = drop.uiIcon;
                if (block.fullIcon == null || !Core.atlas.isFound(block.fullIcon)) {
                    block.fullIcon = drop.uiIcon;
                }
            }
        } catch (Throwable ignored) {
            // 兜底补丁不允许影响主流程：单个方块异常跳过即可。
        }
    }
}
