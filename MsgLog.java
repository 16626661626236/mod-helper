package newtest;

import java.util.ArrayList;
import java.util.List;

/**
 * 12/3(20) 用户要求：把「弹药已覆盖」这类弹窗并入「消息测试」，只做临时显示，退出重进就消失。
 * <p>
 * 只放内存、不落盘：{@link MakerUI#show()} 每次进入制作助手先清空，所以关掉助手再进来就没有了；
 * 同一次进入期间，从详情页进到弹药编辑再回来仍能看到刚记下的消息。
 */
public class MsgLog {
   private static final List<String> lines = new ArrayList<>();

   /** 追加一条消息（空串忽略）。 */
   static void add(String line) {
      if (line == null) return;
      String text = line.trim();
      if (text.isEmpty()) return;
      lines.add(text);
   }

   /** 当前消息的副本（顺序 = 追加顺序）。 */
   static List<String> list() {
      return new ArrayList<>(lines);
   }

   static void clear() {
      lines.clear();
   }
}
