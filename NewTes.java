package newtest;

import arc.ApplicationListener;
import arc.Core;
import arc.Events;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.struct.StringMap;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.UnlockEvent;
import mindustry.game.Schematic;
import mindustry.mod.Mod;
import mindustry.world.Block;
import mindustry.world.blocks.storage.CoreBlock;

public class NewTes extends Mod {
   public NewTes() {
      LiquidFloorIconFix.install();
      // 11/20：本次会话内才研究解锁的核心，解锁瞬间补登记发射蓝图（启动时按持久标记登记过一次）。
      Events.on(UnlockEvent.class, e -> {
         if (e.content instanceof ModCoreBlock && e.content instanceof CoreBlock) {
            try {
               registerCore((CoreBlock) e.content);
            } catch (Throwable ignored) {
            }
         }
      });
      Events.on(ClientLoadEvent.class, var1 -> {
         // 11/20：发射界面只认「蓝图里含哪个核心」，本 Mod 核心没有蓝图就永远回落到原版 core-shard 蓝图。
         // 先补分组，再挂 UI，保证进发射界面时数据已就绪。
         registerCoreLoadouts();
         Vars.ui.menufrag.addButton("Mod 制作助手", () -> MakerUI.show());
         // GL 就绪后把「自造水面波浪层」建起来并绑到各水面内容（形状仿 cryofluid、四档颜色全可控）。
         // 必须早于任何世界加载：地面网格按 CacheLayer.id 分组，层数变了要由 FloorRenderer.reload() 重建。
         try {
            WaveLayers.bindAll();
         } catch (Throwable ignored) {
         }
         SptUiProbe.maybeRun();
         Core.app.addListener(new ApplicationListener() {
            @Override
            public void update() {
               try {
                  AnimEffectUI.tick();
               } catch (Throwable var4) {
               }

               try {
                  CustomEffectUI.tick();
               } catch (Throwable var3) {
               }

               // 天气的世界亮度：每帧兜底还原被外部清掉的天气所占用的引擎光照（rules.lighting / ambientLight.a）。
               try {
                  ModWeather.tickLighting();
               } catch (Throwable var5) {
               }

               try {
                  UIUtil.checkClipped();
               } catch (Throwable var2) {
               }
            }
         });
      });
   }

   /** 11/12：内容解析前把两类桥替换成几何修正版，多格桥不再朝一侧倾斜。 */
   @Override
   public void loadContent() {
      BridgeGeometry.install();
   }

   /**
    * 11/20 发射核心：Mindustry 的发射界面（LaunchLoadoutDialog）不从「所有 CoreBlock」取核心，
    * 而是从 Schematics.loadouts 这个「蓝图 → 核心方块」分组里挑；内置分组只有原版 4 张蓝图
    * （Loadouts.basicShard / basicFoundation / basicNucleus / basicBastion）。
    * 本 Mod 核心没有按核心分组 → Universe.getLoadout(core) 返回 null → 界面回落到 basicShard：
    * 预览显示的是原版 core-shard 蓝图（需求 copper×1000 lead×800），
    * 发射落地时 placeLaunchLoadout 放的也是这张蓝图的 core-shard，所以「发射核心不存在」。
    * 这里给每个本 Mod 核心注册一张「只有核心本体」的蓝图，分组存在后界面能选中它、
    * 需求等于该核心自己的 requirements、落地放的就是该核心。
    *
    * 两个约束（11/20 二改、三改）：
    * 1) 只登记「已解锁」的核心：界面 pane 只按 size 过滤、不看解锁状态，
    *    全注册会把没研究的核心也列进发射列表。判定用持久标记 alwaysUnlocked / settings`.
    *    <name>-unlocked`（unlockedNow() 在启动非战役时恒为 true，不能用来过滤）。
    * 2) 缩略图锚点照原版 basicShard：宽高 = size、核心 tile 在中心格（size3→(1,1)）。
    *    引擎画的是 Draw.rect(region, drawx, drawy) 且 drawx = tile*8 + offset，
    *    不是方块几何中心；buffer = (宽+2)*32、变换 (世界像素+12)*4。
    *    此前按「几何中心 = tile + size/2」推的 size+1 方案是错的，会把核心顶到左下角。
    */
   public static void registerCoreLoadouts() {
      if (Vars.schematics == null || Vars.content == null) return;
      for (Block b : Vars.content.blocks()) {
         if (!(b instanceof ModCoreBlock) || !(b instanceof CoreBlock)) continue;
         registerCore((CoreBlock) b);
      }
   }

   /** 单个核心的发射蓝图登记（幂等；玩家自存过同核心蓝图则跳过）。 */
   public static void registerCore(CoreBlock core) {
      if (Vars.schematics == null) return;
      if (!core.alwaysUnlocked && !Core.settings.getBool(core.name + "-unlocked", false)) return;
      ObjectMap<CoreBlock, Seq<Schematic>> map = Vars.schematics.getLoadouts();
      Seq<Schematic> existing = map.get(core);
      if (existing != null && existing.any()) return;
      // 缩略图锚点是「绘制中心」而不是方块几何中心：Block.drawDefaultPlanRegion 走
      // Draw.rect(region, plan.drawx(), plan.drawy())，而 BuildPlan.drawx() = x*8 + block.offset
      // （offset = ((size+1)%2*8)/2：size3=0、size4=4、size5=0）。
      // 缩略图 buffer = (宽+2)*32，绘制变换 (世界像素 + 12) * 4，要居中就得满足
      // (tile*8 + offset + 12) * 4 == (宽+2) * 16。取宽高 = size（与原版 basicShard 相同），
      // 反解 tile = (4*size - 4 - offset) / 8：size3→1、size4→1、size5→2，正是原版各蓝图的核心 tile。
      int tile = (int) ((4 * core.size - 4 - core.offset) / 8f);
      Schematic s = new Schematic(Seq.with(new Schematic.Stile(core, tile, tile, null, (byte) 0)),
            new StringMap(), core.size, core.size);
      s.tags.put("name", core.name + "-launch");
      map.put(core, Seq.with(s));
   }
}
