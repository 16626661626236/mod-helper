package newtest;

import arc.graphics.Color;
import mindustry.world.blocks.environment.OreBlock;

/**
 * 11/18 用户要求：每个矿物【各自拥有颜色】。
 *
 * 引擎事实（CFR 反编译实证）：
 *   · OreBlock.init() → setup(itemDrop) 里执行 mapColor.set(ore.color)，
 *     所以矿物的小地图底色 / 挖掘色永远是【掉落物品】的颜色 —— 两个矿都掉 copper 就必然同色，
 *     而且 json 里写 mapColor 也没用（init 阶段会被物品色覆盖）。
 *   · 小地图取色：MinimapRenderer.colorFor → MapIO.colorFor(...)：overlay 是 OverlayFloor 且 useColor
 *     ⇒ 直接返回 overlay.mapColor。
 *
 * 因此这里给 OreBlock 加一个【本矿自己的】颜色字段 oreColor：
 *   · 加载时 ContentParser 会把这个 Color 字段按 json 的 "oreColor" 赋好；
 *   · init() 先跑父类（拿到 itemDrop / 默认 mapColor），再把自己的 oreColor 覆盖到 mapColor 上；
 *   · 不写 oreColor（或留空）时行为与原版 OreBlock 完全一致（仍跟随掉落物品色）。
 *
 * 只影响小地图矿格色这一处；钻机压在矿上的斑 / 钻矿粒子走的是 Drill 里的 returnItem.color（物品色），
 * 仍跟随掉落物品 —— 这是引擎决定的，不在这里伪造。
 */
public class ColorOreBlock extends OreBlock {
    /** 本矿自己的颜色（json 键 "oreColor"）；null = 跟随掉落物品色（原版行为）。 */
    public Color oreColor = null;

    public ColorOreBlock(String name) {
        super(name);
    }

    @Override
    public void init() {
        super.init();
        if (this.oreColor != null) {
            this.mapColor.set(this.oreColor);
        }
    }
}
