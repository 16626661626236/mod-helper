package newtest;

import arc.Core;
import arc.Events;
import arc.input.KeyCode;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Unit;
import mindustry.type.UnitType;
import mindustry.type.Weapon;

/**
 * 兵工厂「暂停出货」开关的快捷键（11/15 新增，纯加法，与既有弹药/武器功能零冲突）。
 *
 * 用户在武器行右侧填的那一格「快捷键」，会随武器写进单位 json（字段名 hotkey）。
 * 它是一个**开关**：触发一次暂停，再触发一次恢复（不是一次性动作）。
 * 运行时两种触发方式，翻转的是同一个开关 {@link ArmoryWeapon#holdSpawn}：
 *   · 桌面：每帧轮询 Core.input.keyTap(KeyCode) —— 按下这个键就翻转一次；
 *   · 手机版（没有物理键盘）：游戏内聊天框里发一条**内容完全等于该快捷键**的消息 → 翻转。
 *     用户 11/15 明确："不能只看话中是否存在此字，而是一段话只能有这一串字符"，随后又要求"区分大小写"——
 *     所以这里做的是**整条消息全等比较**（去掉首尾空白后逐字符相同，不忽略大小写），
 *     包含关系、大小写不同（q 与 Q）一律不认。不拦截、不修改聊天内容。
 *
 * 开关的语义（用户原话："禁止……武器在最后生成单位（不直接阻止制造）"）：
 *   制造速率、制造进度、制造特效全部照常跑完，只在"这一件造完了、要把单位放进世界"的最后一步扣住，
 *   然后从 0 开始造下一件（= 造废品）。范围见 {@link ArmoryWeapon#spawnHeld}。
 */
public class ArmoryHotkey {
   private static boolean installed;
   /** 当前场上兵工厂武器登记的快捷键（每 30 帧从实际在场的单位重新收集，改了 json 也不用重开）。 */
   private static final Seq<String> keys = new Seq<>();
   private static float rescanTimer;

   /** 幂等安装：兵工厂武器每次 setup 都会调，但只装一次。 */
   public static void install() {
      if (installed) return;
      installed = true;
      Events.run(EventType.Trigger.update, ArmoryHotkey::update);
      Events.on(EventType.PlayerChatEvent.class, e -> {
         if (e == null || e.message == null || e.player == null) return;
         // 只认本机玩家：别人的发言不该动我的开关（单机/联机都不会被外人误触）
         if (Vars.player != null && e.player != Vars.player) return;
         if (matches(e.message)) toggle();
      });
   }

   /** 桌面端：每帧轮询已登记的快捷键，按下即翻转。 */
   public static void update() {
      if (Vars.state == null || !Vars.state.isGame()) return;
      if ((rescanTimer -= Time.delta) <= 0f) {
         rescanTimer = 30f;
         rescan();
      }
      if (Core.input == null || keys.isEmpty()) return;
      for (String k : keys) {
         KeyCode code = toKeyCode(k);
         if (code != null && Core.input.keyTap(code)) {
            toggle();
            break;
         }
      }
   }

   /**
    * 从内容表收集所有兵工厂武器登记的 hotkey（不依赖单位是否已经在场，提前按键也能生效）。
    * 每 30 帧重扫一次，所以改了 json、换了地图，也不需要重启游戏。
    */
   public static void rescan() {
      keys.clear();
      try {
         if (Vars.content == null) return;
         for (UnitType t : Vars.content.units()) {
            if (t == null || t.weapons == null) continue;
            for (Weapon w : t.weapons) {
               if (!(w instanceof ArmoryWeapon)) continue;
               String k = normalize(((ArmoryWeapon) w).hotkey);
               if (!k.isEmpty() && !containsKey(k)) keys.add(k);
            }
         }
      } catch (Throwable ignored) {
         // 内容表正在加载/重建时可能短暂不可遍历，下一轮再收
      }
   }

   private static boolean containsKey(String k) {
      for (String s : keys) {
         // 区分大小写：q 和 Q 是两个不同的快捷键，各自都要能登记
         if (s.equals(k)) return true;
      }
      return false;
   }

   /** 翻转「暂停出货」开关，并在屏幕上提示（中英双语）。 */
   public static void toggle() {
      ArmoryWeapon.holdSpawn = !ArmoryWeapon.holdSpawn;
      try {
         if (Vars.ui != null) {
            Vars.ui.showInfoFade(ArmoryWeapon.holdSpawn
               ? "兵工厂：暂停出货（制造照常继续） / Armory: spawn paused (crafting continues)"
               : "兵工厂：恢复出货 / Armory: spawn resumed");
         }
      } catch (Throwable ignored) {
         // UI 未就绪（服务器/加载期）时只翻开关，不提示
      }
   }

   /**
    * 聊天消息是否命中快捷键（用户要求：不能"只看话里有没有这个字"，必须是"一段话只有这一串字符"，
    * 而且要**区分大小写**）。
    * 所以这里是**整条消息全等**比较：trim 后（去首尾空白）与某个已登记的快捷键逐字符完全相同；
    * 大小写不同（q ≠ Q）、多一个字、多一个符号、夹在句子中间，一律不触发。
    */
   public static boolean matches(String message) {
      String m = normalize(message);
      if (m.isEmpty()) return false;
      for (String k : keys) {
         if (k.equals(m)) return true;
      }
      return false;
   }

   /** 快捷键字符/键名 → arc 的 KeyCode；认不出来就返回 null（不报错、不影响其它功能）。 */
   public static KeyCode toKeyCode(String raw) {
      String k = normalize(raw);
      if (k.isEmpty()) return null;
      if (k.length() > 1) {
         try {
            return KeyCode.valueOf(k.toLowerCase());
         } catch (Throwable ignored) {
            return null;
         }
      }
      char c = Character.toLowerCase(k.charAt(0));
      if (c >= 'a' && c <= 'z') {
         try {
            return KeyCode.valueOf(String.valueOf(c));
         } catch (Throwable ignored) {
            return null;
         }
      }
      if (c >= '0' && c <= '9') {
         try {
            return KeyCode.valueOf("num" + c);
         } catch (Throwable ignored) {
            return null;
         }
      }
      String named = switch (c) {
         case ' ' -> "space";
         case ',' -> "comma";
         case '.' -> "period";
         case '/' -> "slash";
         case '\\' -> "backslash";
         case ';' -> "semicolon";
         case '\'' -> "apostrophe";
         case '[' -> "leftBracket";
         case ']' -> "rightBracket";
         case '-' -> "minus";
         case '=' -> "equals";
         case '`' -> "grave";
         default -> null;
      };
      if (named == null) return null;
      try {
         return KeyCode.valueOf(named);
      } catch (Throwable ignored) {
         return null;
      }
   }

   /** 统一口径：去掉首尾空白；空值为 ""。 */
   public static String normalize(String raw) {
      return raw == null ? "" : raw.trim();
   }
}
