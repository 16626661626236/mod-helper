package newtest;

import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.Jval;
import arc.util.serialization.JsonWriter.OutputType;

public final class ContentJson {
   private ContentJson() {
   }

   public static String setRootName(String var0, String var1) {
      try {
         JsonValue var2 = new JsonReader().parse(IOUtil.stripBom(var0));
         if (var2 != null && var2.isObject()) {
            if (var2.has("name")) {
               var2.get("name").set(var1);
            } else {
               var2.addChild("name", new JsonValue(var1));
            }

            return var2.toJson(OutputType.json);
         } else {
            return var0;
         }
      } catch (Throwable var3) {
         return var0;
      }
   }

   public static String getRootName(String var0) {
      try {
         JsonValue var1 = new JsonReader().parse(IOUtil.stripBom(var0));
         return var1 != null && var1.isObject() && var1.has("name") ? var1.getString("name", null) : null;
      } catch (Throwable var2) {
         return null;
      }
   }

   public static String setRootField(String var0, String var1, String var2) {
      try {
         JsonValue var3 = new JsonReader().parse(IOUtil.stripBom(var0));
         if (var3 != null && var3.isObject()) {
            if (var3.has(var1)) {
               var3.get(var1).set(var2);
            } else {
               var3.addChild(var1, new JsonValue(var2));
            }

            return var3.toJson(OutputType.json);
         } else {
            return var0;
         }
      } catch (Throwable var4) {
         return var0;
      }
   }

   public static boolean isValidObject(String var0) {
      try {
         Jval var1 = Jval.read(IOUtil.stripBom(var0));
         return var1 != null && var1.isObject();
      } catch (Throwable var2) {
         return false;
      }
   }

   public static boolean same(String var0, String var1) {
      return var0 == null ? var1 == null : var0.equals(var1);
   }

   // 11/1 数值精度：arc JsonValue 只存 double，float 提升后序列化出长尾（2.02f→"2.0199999809265137"）；
   // 写 json 前调用：把数值叶子按 float 最短表示 round-trip（工具内数值均为 float 语义，读回无损，文件干净）
   //
   // 11/28 修正（用户报「数值框里显示的是字段名 lightMul / lightSta」的根因）：
   //   arc JsonValue.set(double value, String stringValue) 会把 stringValue 一起存进这个数值叶子，
   //   而 asString() 对 doubleValue 是 `stringValue != null ? stringValue : Double.toString(...)`
   //   ⇒ 旧代码把 n.name 当 stringValue 传，等于让【每个数值叶子的"字符串形式" = 字段名】，
   //     于是所有走 root.getString(key, def) 显示数值的输入框全变成字段名（getFloat/getInt 不受影响，
   //     所以只有部分控件中招）；用 minimal/hjson 输出类型落盘时还会把裸字段名写进 json。
   //   这里必须传 null（清掉原始文本），数值本身不受影响：asString 退回 Double.toString，读回仍是同一个数。
   public static void cleanNumTree(JsonValue root) {
      for (JsonValue n = root.child; n != null; n = n.next) {
         if (n.child != null) {
            cleanNumTree(n);
         } else if (n.isDouble()) {
            n.set(Double.parseDouble(Float.toString((float) n.asDouble())), null);
         }
      }
   }
}
