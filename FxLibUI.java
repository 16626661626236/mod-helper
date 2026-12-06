package newtest;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.geom.Position;
import arc.math.geom.Rect;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.event.Touchable;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.struct.Seq;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.UnitTypes;
import mindustry.entities.Effect;
import mindustry.entities.LegDestroyData;
import mindustry.entities.abilities.Ability;
import mindustry.entities.abilities.ForceFieldAbility;
import mindustry.entities.abilities.ShieldArcAbility;
import mindustry.game.Team;
import mindustry.gen.Unit;
import mindustry.graphics.Trail;
import mindustry.world.Block;
import mindustry.world.blocks.units.UnitAssembler;
import mindustry.ui.dialogs.BaseDialog;

/**
 * 原版特效浏览（「特效」页 → 查看原版特效）。
 *
 * 说明：
 *  1. Mindustry 的特效是代码（mindustry.content.Fx 的静态 Effect 字段），不是 content json，
 *     所以「查看原版特效」= 反射列出 Fx 的 Effect 字段，按名字归类 + 实机渲染预览。
 *  2. 预览是「原样渲染同一个 Effect 对象」：直接调 Effect.render(EffectContainer)，
 *     与游戏内 EffectState 每帧调的是同一个方法（Effect.render(int,Color,...) 也是它），
 *     不会出现"预览和游戏里不是一个东西"的情况。
 *  3. 归类只用字段名做筛选标签（category 纯函数），不参与任何游戏逻辑，也不改任何内容。
 */
public final class FxLibUI {
   public static final String[] CATS = {"全部", "开火射击", "命中冲击", "爆炸", "烟雾气流", "单位", "方块建造", "状态光环", "其它"};

   private static BaseDialog dialog;
   private static FxPreview preview;
   private static Label nameLabel;
   private static Label tipLabel;
   private static Table listTable;
   private static String cat = "全部";
   private static String query = "";
   private static List<Field> cachedFields;
   /** 11/18：编辑页「预览」用的小窗（与「查看原版特效」列表页互不干扰，各用各的静态引用）。 */
   private static BaseDialog previewDialog;
   private static FxPreview previewBox;
   private static Label previewName;
   private static Map<String, Effect> nameMap;
   /**
    * 11/18：原版 Fx 里有 26 个特效的 renderer 开头就做 `if (!(e.data instanceof X)) return`，
    * 预览时 data 传 null → 直接 return，一帧都不画（表现为"这个特效不能显示"）。
    * 这里按名字给它们配一份最小可用的预览数据（纯内存对象，不写任何内容文件、不进世界）。
    */
   public static final String[] DATA_DEPENDENT = {
      "blockCrash", "chainEmp", "chainLightning", "coreBuildBlock", "debugLine", "debugRect", "dropItem",
      "healBlockFull", "itemTransfer", "legDestroy", "lightning", "lancerLaserShootSmoke", "payloadDeposit",
      "pointBeam", "regenSuppressSeek", "shieldBreak", "arcShieldBreak", "unitAssemble", "unitControl",
      "unitDespawn", "unitShieldBreak", "unitSpawn", "unitSpirit", "unitWreck", "trailFade", "upgradeCore"
   };
   private static Map<Effect, String> fxNames;
   private static final Map<Effect, Object> previewData = new IdentityHashMap<>();

   private FxLibUI() {
   }

   public static void show() {
      dialog = new BaseDialog("原版特效");
      Table root = dialog.cont;
      root.defaults().pad(3.0F);
      root.add("原版特效按用途归类，点「预览」在左上角逐帧播放（渲染的就是游戏里的同一个 Effect 对象）。")
         .width(UIUtil.fitW(720.0F))
         .wrap()
         .left()
         .color(Color.lightGray)
         .row();

      Table top = new Table();
      preview = new FxPreview();
      top.add(preview).size(180.0F, 180.0F).padRight(10.0F);
      Table info = new Table();
      info.defaults().pad(2.0F);
      nameLabel = info.add("（未选择）").left().width(UIUtil.fitW(420.0F)).get();
      nameLabel.setFontScale(1.15F);
      nameLabel.setColor(Color.yellow);
      info.row();
      tipLabel = info.add("点右侧列表里的「预览」开始播放。").left().width(UIUtil.fitW(420.0F)).wrap().get();
      tipLabel.setColor(Color.lightGray);
      info.row();
      B.button(info, "停止", "Stop", () -> {
         if (preview != null) {
            preview.fx = null;
         }
         if (nameLabel != null) {
            nameLabel.setText("（未选择）");
         }
         if (tipLabel != null) {
            tipLabel.setText("已停止。");
         }
      }, 90.0F, 40.0F).padTop(6.0F);
      top.add(info).left().top();
      root.add(top).left().padBottom(6.0F).row();

      Table catRow = new Table();
      final TextButton[] catBtns = new TextButton[CATS.length];
      for (int i = 0; i < CATS.length; i++) {
         final String c = CATS[i];
         TextButton b = catRow.button(c, () -> {
            cat = c;
            for (int k = 0; k < catBtns.length; k++) {
               catBtns[k].setChecked(CATS[k].equals(cat));
            }
            renderList();
         }).size(108.0F, 40.0F).padRight(4.0F).get();
         catBtns[i] = b;
         b.setChecked(i == 0);
         if ((i + 1) % 5 == 0) {
            catRow.row();
         }
      }
      root.add(catRow).left().row();

      TextField search = new TextField("");
      search.setMessageText("搜索特效名（如 shoot / hit / explosion / mine ...）");
      search.changed(() -> {
         query = search.getText() == null ? "" : search.getText().trim().toLowerCase();
         renderList();
      });
      root.add(search).width(UIUtil.fitW(420.0F)).padTop(4.0F).left().row();

      listTable = new Table();
      ScrollPane pane = new ScrollPane(listTable);
      pane.setScrollingDisabled(false, false);
      root.add(pane).width(UIUtil.fitW(740.0F)).height(UIUtil.fitH(300.0F)).padTop(4.0F).row();

      dialog.addCloseButton();
      dialog.hidden(() -> {
         if (preview != null) {
            preview.fx = null;
         }
      });
      dialog.show();
      renderList();
   }

   /** 纯函数：原版特效字段名 → 归类标签。仅用于浏览筛选。 */
   public static String category(String name) {
      if (name == null) {
         return "其它";
      }
      String n = name.toLowerCase();
      // 1. 开火/弹壳：shoot*、*Shoot*、casing*
      if (n.contains("shoot") || n.contains("casing")) {
         return "开火射击";
      }
      // 2. 爆炸：explosion*、*Bomb*、blast*
      if (n.contains("explosion") || n.contains("bomb") || n.contains("blast")) {
         return "爆炸";
      }
      // 3. 方块/建造/交互：block*、build*、place*、break*、door*、tap*、pulverize*、mine*、payload*、teleport*、rotate*、conveyor*
      if (n.contains("block") || n.contains("build") || n.contains("place") || n.contains("break") || n.contains("door")
         || n.contains("tap") || n.contains("pulverize") || n.contains("mine") || n.contains("payload")
         || n.contains("teleport") || n.contains("rotate") || n.contains("conveyor")) {
         return "方块建造";
      }
      // 4. 命中/冲击：hit*、shockwave*、impact*、shieldBreak*、squareWave*
      if (n.startsWith("hit") || n.contains("shockwave") || n.contains("impact") || n.contains("shieldbreak") || n.contains("squarewave")) {
         return "命中冲击";
      }
      // 5. 烟雾/汽尘：smoke*、steam*、vapor*、cloud*、dust*、splat*
      if (n.contains("smoke") || n.contains("steam") || n.contains("vapor") || n.contains("cloud") || n.contains("dust") || n.contains("splat")) {
         return "烟雾气流";
      }
      // 6. 单位：unit*、mech*、walker*、leg*
      if (n.contains("unit") || n.contains("mech") || n.contains("walker") || n.startsWith("leg")) {
         return "单位";
      }
      // 7. 状态/光环：heal*、shield*、overdrive*、overclock*、regen*、wave*、electric*、freez*、sap*、muddy、oily、wet、spore、burn
      if (n.contains("heal") || n.contains("shield") || n.contains("overdrive") || n.contains("overclock")
         || n.contains("regen") || n.contains("wave") || n.contains("electric") || n.contains("freez")
         || n.contains("sap") || n.contains("muddy") || n.contains("oily") || n.contains("wet")
         || n.contains("spore") || n.contains("burn")) {
         return "状态光环";
      }
      return "其它";
   }

   /** 原版 Fx 的 Effect 静态字段（按名字排序，缓存一次）。 */
   static synchronized List<Field> fields() {
      if (cachedFields == null) {
         List<Field> out = new ArrayList<>();
         try {
            for (Field f : Fx.class.getFields()) {
               if (Modifier.isStatic(f.getModifiers()) && f.getType() == Effect.class) {
                  out.add(f);
               }
            }
         } catch (Throwable ignored) {
         }
         Collections.sort(out, (a, b) -> a.getName().compareTo(b.getName()));
         cachedFields = out;
      }
      return cachedFields;
   }

   static Effect effectOf(Field f) {
      try {
         Object o = f.get(null);
         return o instanceof Effect ? (Effect)o : null;
      } catch (Throwable e) {
         return null;
      }
   }

   static void renderList() {
      if (listTable == null) {
         return;
      }
      listTable.clear();
      int shown = 0;
      for (Field f : fields()) {
         String name = f.getName();
         if (!cat.equals("全部") && !category(name).equals(cat)) {
            continue;
         }
         if (!query.isEmpty() && !name.toLowerCase().contains(query)) {
            continue;
         }
         Effect fx = effectOf(f);
         if (fx == null) {
            continue;
         }
         Table row = listTable.table().get();
         row.add(name).left().width(240.0F).padRight(10.0F);
         row.add(category(name)).left().width(88.0F).padRight(10.0F).color(Color.lightGray);
         B.button(row, "预览", "Preview", () -> select(name, fx), 96.0F, 38.0F);
         listTable.row();
         shown++;
      }
      if (shown == 0) {
         listTable.add("（无匹配特效）").left().pad(6.0F);
      }
   }

   static void select(String name, Effect fx) {
      if (preview != null) {
         preview.fx = fx;
      }
      if (nameLabel != null) {
         nameLabel.setText(name);
      }
      if (tipLabel != null) {
         tipLabel.setText("生命期 " + Math.round(fx.lifetime) + " 帧（约 " + Math.round(fx.lifetime * 16.7F) + " 毫秒），循环播放。");
      }
   }

   /** 编辑页「预览」用：按名字取原版特效（Fx 的静态 Effect），大小写不敏感兜底。 */
   public static Effect byName(String name) {
      String n = name == null ? "" : name.trim();
      if (n.isEmpty() || n.equalsIgnoreCase("none") || n.equalsIgnoreCase("null")) {
         return null;
      }
      if (nameMap == null) {
         Map<String, Effect> m = new LinkedHashMap<>();
         for (Field f : fields()) {
            Effect e = effectOf(f);
            if (e != null) {
               m.put(f.getName(), e);
            }
         }
         nameMap = m;
      }
      Effect e = nameMap.get(n);
      if (e != null) {
         return e;
      }
      for (Map.Entry<String, Effect> en : nameMap.entrySet()) {
         if (en.getKey().equalsIgnoreCase(n)) {
            return en.getValue();
         }
      }
      return null;
   }

   /**
    * 编辑页「预览」按钮的统一入口：小窗实时播放指定特效。
    * 兼容点：空值 / none / null / 找不到的名字只弹提示，不抛异常、不改任何内容文件，
    * 也不依赖「查看原版特效」列表页是否打开（各用各的静态引用）。
    */
   public static void previewByName(String name) {
      if (Vars.ui == null) {
         return;
      }
      String n = name == null ? "" : name.trim();
      Effect fx = byName(n);
      if (fx == null) {
         Vars.ui.showInfoToast(n.isEmpty() ? "这里还没填特效名" : ("未找到特效: " + n), 2.5F);
         return;
      }
      try {
         if (previewDialog == null) {
            buildPreviewDialog();
         }
         if (previewName != null) {
            previewName.setText(n + "（生命期 " + Math.round(fx.lifetime) + " 帧，循环播放）");
         }
         if (previewBox != null) {
            previewBox.fx = fx;
         }
         previewDialog.show();
      } catch (Throwable e) {
         Vars.ui.showInfo("特效预览失败: " + e);
      }
   }

   private static void buildPreviewDialog() {
      previewDialog = new BaseDialog("特效预览");
      Table c = previewDialog.cont;
      c.defaults().pad(4.0F);
      previewBox = new FxPreview();
      c.add(previewBox).size(200.0F, 200.0F).row();
      previewName = c.add("（未选择）").left().get();
      previewName.setColor(Color.yellow);
      c.row();
      B.button(c, "停止", "Stop", () -> {
         if (previewBox != null) {
            previewBox.fx = null;
         }
      }, 96.0F, 40.0F).row();
      previewDialog.addCloseButton();
      previewDialog.hidden(() -> {
         if (previewBox != null) {
            previewBox.fx = null;
         }
      });
   }

   /** 特效对象 → Fx 字段名（用于判断需不需要预览数据）。 */
   static String fieldNameOf(Effect fx) {
      if (fx == null) {
         return null;
      }
      if (fxNames == null) {
         Map<Effect, String> m = new IdentityHashMap<>();
         for (Field f : fields()) {
            Effect e = effectOf(f);
            if (e != null && !m.containsKey(e)) {
               m.put(e, f.getName());
            }
         }
         fxNames = m;
      }
      return fxNames.get(fx);
   }

   static boolean needsData(Effect fx) {
      String n = fieldNameOf(fx);
      if (n == null) {
         return false;
      }
      for (String s : DATA_DEPENDENT) {
         if (s.equals(n)) {
            return true;
         }
      }
      return false;
   }

   /**
    * 按特效名造出它需要的外部数据；中心坐标用于让光束/矩形/轨迹落在预览框里。
    * 造不出（类型不支持）返回 null，调用方按"无数据"处理，不抛异常。
    */
   public static Object previewDataFor(String name, float centerX, float centerY) {
      if (name == null) {
         return null;
      }
      switch (name) {
         case "blockCrash":
         case "coreBuildBlock":
         case "upgradeCore":
         case "healBlockFull":
            return Blocks.router;
         case "trailFade":
            return new Trail(10);
         case "unitSpawn":
         case "unitAssemble":
            return UnitTypes.dagger;
         case "unitControl":
         case "unitDespawn":
         case "unitShieldBreak":
            return makeUnit(centerX, centerY, false);
         case "arcShieldBreak":
            return makeUnit(centerX, centerY, true);
         case "unitSpirit":
         case "itemTransfer":
         case "pointBeam":
         case "regenSuppressSeek":
         case "chainLightning":
         case "chainEmp":
            return new PreviewPos(centerX + 45.0F, centerY - 25.0F);
         case "payloadDeposit":
            return new UnitAssembler.YeetData(new Vec2(centerX + 45.0F, centerY - 25.0F), Items.copper);
         case "unitWreck":
            return regionOf("router");
         case "dropItem":
            return Items.copper;
         case "shieldBreak": {
            ForceFieldAbility a = new ForceFieldAbility(46.0F, 8.0F, 400.0F, 300.0F);
            a.sides = 8;
            a.rotation = 0.0F;
            return a;
         }
         case "legDestroy":
            return new LegDestroyData(
               new Vec2(centerX - 30.0F, centerY + 22.0F),
               new Vec2(centerX + 30.0F, centerY - 22.0F),
               regionOf("router")
            );
         case "lightning": {
            Seq<Vec2> s = new Seq<>();
            s.add(new Vec2(centerX - 42.0F, centerY - 20.0F));
            s.add(new Vec2(centerX + 4.0F, centerY + 12.0F));
            s.add(new Vec2(centerX + 46.0F, centerY - 24.0F));
            return s;
         }
         case "debugLine":
            return new Vec2[] {new Vec2(centerX - 42.0F, centerY + 20.0F), new Vec2(centerX + 42.0F, centerY - 20.0F)};
         case "debugRect":
            return new Rect(centerX - 40.0F, centerY - 28.0F, 80.0F, 56.0F);
         case "lancerLaserShootSmoke":
            return 70.0F;
         default:
            return null;
      }
   }

   /** 缓存 + 每帧把数据里的坐标同步到当前预览中心（元素移动/缩放后仍贴合）。 */
   static Object dataOf(Effect fx, float centerX, float centerY) {
      if (fx == null) {
         return null;
      }
      Object data = previewData.get(fx);
      if (data == null) {
         data = previewDataFor(fieldNameOf(fx), centerX, centerY);
         if (data == null) {
            return null;
         }
         previewData.put(fx, data);
      }
      syncData(data, centerX, centerY);
      return data;
   }

   static void syncData(Object data, float centerX, float centerY) {
      if (data == null) {
         return;
      }
      try {
         if (data instanceof PreviewPos) {
            ((PreviewPos)data).set(centerX + 45.0F, centerY - 25.0F);
         } else if (data instanceof Unit) {
            Unit u = (Unit)data;
            u.x = centerX;
            u.y = centerY;
         } else if (data instanceof Rect) {
            ((Rect)data).set(centerX - 40.0F, centerY - 28.0F, 80.0F, 56.0F);
         } else if (data instanceof Trail) {
            Trail t = (Trail)data;
            for (int i = 0; i < 10; i++) {
               t.update(centerX - 60.0F + i * 13.0F, centerY + (i % 2 == 0 ? 6.0F : -6.0F));
            }
         } else if (data instanceof Vec2[]) {
            Vec2[] v = (Vec2[])data;
            if (v.length >= 2) {
               v[0].set(centerX - 42.0F, centerY + 20.0F);
               v[1].set(centerX + 42.0F, centerY - 20.0F);
            }
         } else if (data instanceof Seq) {
            Seq<?> s = (Seq<?>)data;
            if (s.size >= 3 && s.get(0) instanceof Vec2) {
               ((Vec2)s.get(0)).set(centerX - 42.0F, centerY - 20.0F);
               ((Vec2)s.get(1)).set(centerX + 4.0F, centerY + 12.0F);
               ((Vec2)s.get(2)).set(centerX + 46.0F, centerY - 24.0F);
            }
         } else if (data instanceof UnitAssembler.YeetData) {
            ((UnitAssembler.YeetData)data).target.set(centerX + 45.0F, centerY - 25.0F);
         }
      } catch (Throwable ignored) {
      }
   }

   /** 预览用的「脱战」单位（create 出来不 add 进世界、不参与逻辑），只给需要 Unit 数据的特效当取值载体。 */
   private static Unit makeUnit(float centerX, float centerY, boolean withShieldArc) {
      try {
         Unit u = UnitTypes.dagger.create(Vars.player != null ? Vars.player.team() : Team.sharded);
         if (u == null) {
            return null;
         }
         u.x = centerX;
         u.y = centerY;
         u.rotation = 0.0F;
         if (u.hitSize <= 0.0F) {
            u.hitSize = UnitTypes.dagger.hitSize;
         }
         if (withShieldArc) {
            ShieldArcAbility ab = new ShieldArcAbility();
            ab.radius = 34.0F;
            ab.width = 6.0F;
            ab.angle = 100.0F;
            ab.angleOffset = 40.0F;
            ab.x = 0.0F;
            ab.y = 0.0F;
            u.abilities = new Ability[] {ab};
         }
         return u;
      } catch (Throwable t) {
         return null;
      }
   }

   private static TextureRegion regionOf(String name) {
      try {
         if (Core.atlas == null) {
            return null;
         }
         TextureRegion r = Core.atlas.find(name);
         return r != null ? r : Core.atlas.find("white");
      } catch (Throwable t) {
         return null;
      }
   }

   static class PreviewPos implements Position {
      float x;
      float y;

      PreviewPos(float x, float y) {
         this.x = x;
         this.y = y;
      }

      void set(float x, float y) {
         this.x = x;
         this.y = y;
      }

      @Override
      public float getX() {
         return this.x;
      }

      @Override
      public float getY() {
         return this.y;
      }
   }

   /** 预览画布：每帧调 Effect.render(...)，坐标取本元素中心。 */
   static class FxPreview extends Element {
      Effect fx;

      FxPreview() {
         this.touchable = Touchable.disabled;
      }

      @Override
      public void draw() {
         if (fx == null || Vars.headless) {
            return;
         }
         try {
            float life = fx.lifetime > 0.0F ? fx.lifetime : 1.0F;
            float t = Time.time % life;
            float cx = this.x + this.width / 2.0F;
            float cy = this.y + this.height / 2.0F;
            Object data = dataOf(fx, cx, cy);
            Effect.EffectContainer c = new Effect.EffectContainer();
            c.set(fx.id, Color.white, t, life, 0.0F, cx, cy, data);
            Draw.blend();
            Draw.reset();
            fx.render(c);
         } catch (Throwable ignored) {
         } finally {
            try {
               Draw.blend();
               Draw.reset();
            } catch (Throwable ignored) {
            }
         }
      }
   }
}
