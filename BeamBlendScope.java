package newtest;

import arc.graphics.Blending;
import arc.graphics.GL20;
import arc.graphics.g2d.Draw;

/**
 * 12/5(8) 混合作用域：把「非普通混合」的绘制关进一个自带边界的域里，与叠加画法并行共存。
 *
 * 为什么可以有这个东西（arc 源码事实，不是设想）：
 *   · Draw.blend(b) 只是 Core.batch.setBlending(b)；SpriteBatch 覆写了它，只记字段、不 flush。
 *   · 排序开启时，每次 draw 都把「当时的 blending」抄进自己的 DrawRequest；
 *     flushRequests() 逐条 super.setBlending(req.blending) 再提交（SpriteBatch.java:279-286，
 *     Batch.setBlending 在值变化时自己 flush）⇒ 混合是**请求级**的：
 *     ZERO、ONE、normal 在同一帧、同一批次里本来就可以共存，各画各的，互不污染。
 *   · 排序关闭时没有 request，整块 flush 共用最后一次设的值 ⇒ 这时必须自己 flush 卡边界。
 *
 * 为什么必须做成「作用域」而不是散落的 Draw.blend()：
 *   12/5 之前那次「射击一次整张地图被叠0取代」，不是 ZERO 本身有罪，而是有人设了 ZERO 之后
 *   没还回去 —— 后续每一个 quad 入队时都把 req.blending 记成 ZERO，于是整屏被覆盖。
 *   所以能力该保留，泄漏必须结构性堵死：enter() 记下原值，close() 无条件 flush→还原→apply，
 *   即使半路抛异常（try-with-resources）也一定退出。
 *
 * 约束（来自 API 可见性）：Batch.setSort/setBlending 是 protected，模组侧查不到当前排序状态，
 *   所以这里不猜模式，一律 flush 卡边界 —— 两种模式下都成立，代价只是多一次批次切分。
 *
 * 用法：
 *   try (BeamBlendScope.Scope s = BeamBlendScope.enter(BeamBlendScope.REPLACE)) {
 *      ... 需要「层内覆盖」语义的绘制 ...
 *   }
 *   进入时若本来就是目标混合，enter() 不做任何事（不 flush、不切换、不 apply）。
 */
public final class BeamBlendScope {

   /** 叠0：dst = src。层内覆盖语义，只能在本作用域内使用；出了作用域没有任何残留。 */
   public static final Blending REPLACE = new Blending(GL20.GL_ONE, GL20.GL_ZERO);

   /** 叠1（加法）：与引擎 Drawing.additive 同一对象，这里只是给调用点一个统一入口。 */
   public static final Blending ADDITIVE = Blending.additive;

   /**
    * 12/5(9) 「低一级加工」用的覆盖混合：RGB 走 dst = src（层内覆盖，颜色精确、不被 alpha 稀释），
    * alpha 单独走标准累积（ONE, ONE_MINUS_SRC_ALPHA）。
    *
    * 为什么必须把 alpha 拆出来：{@code Blending(int,int)} 会把 srcAlpha/srcAlpha 一起设成 (ONE, ZERO)
    * （Blending.java:26-30），于是这一笔连目标 alpha 也覆盖成 1。放在自己的层里还没关系，
    * 一旦这层要合成回画面，alpha 全是 1 ⇒ 整层变成"全覆盖"，又回到「整张地图被叠0取代」。
    * 上一条「会不会冲突」里第 7 条说的就是这件事，这里用四参数把它从结构上拆开。
    *
    * 用法：只在私有层（离屏缓冲 / 独立的 z 槽）里用；不要直接对主帧缓冲用。
    */
   public static final Blending LAYER_REPLACE = new Blending(GL20.GL_ONE, GL20.GL_ZERO,
      GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);

   /** 「低一级加工」里叠放加法光晕：RGB 加法，alpha 仍按标准累积（不会被加爆成整层不透明）。 */
   public static final Blending LAYER_ADD = new Blending(GL20.GL_SRC_ALPHA, GL20.GL_ONE,
      GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);

   private BeamBlendScope() {
   }

   public static Scope enter(Blending target) {
      Blending prev = Draw.getBlend();
      if (target == null || prev == target) {
         // 已经处于目标混合：不接管、不 flush，零开销
         return new Scope(prev, false);
      }
      // 先把别人的顶点按他们自己的 blending 提交掉，再切换；否则这一批会一起被改混合
      Draw.flush();
      Draw.blend(target);
      return new Scope(prev, true);
   }

   public static final class Scope implements AutoCloseable {
      private final Blending prev;
      private final boolean locked;

      private Scope(Blending prev, boolean locked) {
         this.prev = prev;
         this.locked = locked;
      }

      public boolean locked() {
         return this.locked;
      }

      /** 无条件还原：字段 + GPU 状态双还原，异常路径同样会走到。 */
      @Override
      public void close() {
         if (!this.locked) {
            return;
         }
         // 把自己这批顶点按当前混合提交掉，再还原；否则还原后的值会污染已入队的顶点
         Draw.flush();
         Draw.blend(this.prev);
         this.prev.apply();
      }
   }
}
