package newtest;

import arc.func.Cons;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.struct.IntFloatMap;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.gen.Bullet;
import mindustry.gen.Groups;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.logic.LAccess;
import mindustry.logic.Ranged;
import mindustry.type.StatusEffect;
import mindustry.ui.Bar;
import mindustry.world.blocks.defense.ForceProjector;
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

/**
 * 场域方块。一个方块可以带任意多个场（fieldSpecs），每个场独立：
 * 形状/边数/半径/旋转/XY 偏移，以及独立的 护盾值、治愈每秒%、加速倍率、状态。
 * 多个场同时生效，重叠区域的效果叠加。
 *
 * 加速：方块侧走原版 applyBoost（overdrive 效率，炮塔装填/生产一并提速）；
 *       单位侧除移动速度外还写 statusReloadMultiplier（武器射速），
 *       被加速单位的治愈量按同一倍率提速。方块自身的治愈与盾回充维持原样。
 *
 * fieldSpecs 是 String[]（ContentParser 原生支持），老的单场 json 字段保留作兼容回退。
 */
public class TripleBuffProjector extends ForceProjector {

    // ---------------- 老字段（兼容历史 json / 模板校验） ----------------
    public float reload = 250f;
    public float range = 60f;
    public float healPercent = 12f;
    public float phaseBoost = 12f;
    public float phaseRangeBoost = 50f;
    public float useTime = 400f;
    public Color baseColor = Color.valueOf("84f491");
    public Color phaseColor = Color.valueOf("baf7c7");
    public float mendSoundVolume = 0.5f;

    public float speedBoost = 1.5f;
    public float speedBoostPhase = 0.75f;
    public boolean hasBoost = true;
    public Color boostColor = Color.valueOf("feb380");
    public Color boostPhaseColor = Color.valueOf("ffd59e");

    public int fieldShape = 1;
    public int fieldSides = 0;
    public float fieldRotation;
    public boolean useShieldRotation = true;

    public boolean enableStatus = false;
    public String fieldStatus = "";
    public float fieldStatusDuration = 300f;
    public int fieldStatusTarget = 0;

    public boolean enableField = true;
    public boolean enableShield = true;
    public boolean enableMend = true;
    public boolean enableOverdrive = true;

    /** 新数据：每个元素是一个场的紧凑记录，见 FieldSpec.encode/parse。默认空数组（ContentParser 不接受 null）。 */
    public String[] fieldSpecs = new String[0];
    /** true = fieldSpecs 是编辑器写的（空数组表示零场）；false = 没写过，回退老字段。 */
    public boolean fieldSpecsSet = false;

    /** 解析后的场；init() 里生成，不参与 json。 */
    public transient Seq<FieldSpec> fields = new Seq<>();

    public TripleBuffProjector(String name) {
        super(name);
        this.solid = true;
        this.update = true;
        this.group = BlockGroup.projectors;
        this.hasPower = true;
        this.emitLight = true;
        this.lightRadius = 50f;
        this.suppressable = true;
        this.canOverdrive = false;
        this.flags = EnumSet.of(BlockFlag.shield, BlockFlag.blockRepair);
        // 场参数各自独立，不再用相织布做统一“效率”倍率。
        this.itemConsumer = null;
    }

    @Override
    public void init() {
        super.init();
        rebuildFields();
        this.updateClipRadius(maxFieldExtent() + 4f);
    }

    public void rebuildFields() {
        fields.clear();
        if (fieldSpecsSet || (fieldSpecs != null && fieldSpecs.length > 0)) {
            for (String s : fieldSpecs) {
                FieldSpec f = FieldSpec.parse(s);
                if (f != null && f.anyVisible()) fields.add(f);
            }
        } else {
            FieldSpec f = FieldSpec.of(fieldShape,
                fieldSides >= 3 ? fieldSides : sides,
                radius, fieldRotationDeg(), 0f, 0f,
                enableShield, shieldHealth,
                enableMend, healPercent,
                enableOverdrive, speedBoost,
                enableStatus, fieldStatus, fieldStatusDuration / 60f, fieldStatusTarget);
            // 老字段全关的方块不再生成「只画一圈轮廓、没有任何作用」的空场
            if (f.anyEffect()) fields.add(f);
        }
    }

    public int fieldSideCount() {
        return fieldSides >= 3 ? fieldSides : Math.max(3, sides);
    }

    public float fieldRotationDeg() {
        return fieldRotation != 0f ? fieldRotation : (useShieldRotation ? shieldRotation : 0f);
    }

    public float maxFieldExtent() {
        float max = 0f;
        for (FieldSpec f : fields) {
            max = Math.max(max, f.radius + Math.max(Math.abs(f.offsetX), Math.abs(f.offsetY)));
        }
        return max <= 0f ? this.radius : max;
    }

    /** 老接口保留：单场判定（按老字段 fieldShape/fieldSides/fieldRotation 动态判定）。 */
    public boolean isInsideField(float cx, float cy, float r, float px, float py) {
        FieldSpec f = FieldSpec.of(fieldShape, fieldSideCount(), r, fieldRotationDeg(), 0f, 0f,
            false, 1f, false, 0f, false, 1f, false, "", 0f, 0);
        return f.inside(cx, cy, px, py);
    }

    public StatusEffect resolveStatus() {
        String name = fieldStatus == null ? "" : fieldStatus.trim();
        if (name.isEmpty()) return null;
        for (StatusEffect effect : Vars.content.statusEffects()) {
            if (effect.name.equals(name)) return effect;
        }
        return null;
    }

    @Override
    public void setStats() {
        super.setStats();
        this.stats.add(Stat.repairTime, (int)(100f / Math.max(1f, this.healPercent) * this.reload / 60f), StatUnit.seconds);
        this.stats.add(Stat.range, maxFieldExtent() / 8f, StatUnit.blocks);
        this.stats.add(Stat.speedIncrease, "+" + (int)(this.speedBoost * 100f - 100f) + "%", new Object[0]);
    }

    @Override
    public void setBars() {
        super.setBars();
        this.addBar("shield", (TripleBuffBuild e) -> new Bar("stat.shieldhealth", Pal.accent, e::shieldFraction).blink(Color.white));
    }

    @Override
    public void drawPlace(int x, int y, int rotation, boolean valid) {
        float wx = (float) (x * 8) + this.offset;
        float wy = (float) (y * 8) + this.offset;
        this.drawPotentialLinks(x, y);
        this.drawOverlay(wx, wy, rotation);
        rebuildFields();
        Draw.color(Pal.gray);
        Lines.stroke(3f);
        for (FieldSpec f : fields) {
            outline(f, wx + f.offsetX, wy + f.offsetY, f.radius);
        }
        Draw.color(Vars.player.team().color);
        Lines.stroke(1f);
        for (FieldSpec f : fields) {
            outline(f, wx + f.offsetX, wy + f.offsetY, f.radius);
        }
        Draw.color();
    }

    @Override
    public boolean outputsItems() {
        return false;
    }

    public float realBoost(float phaseHeat, float efficiency) {
        return (this.speedBoost + (this.hasBoost ? phaseHeat * this.speedBoostPhase : 0f)) * efficiency;
    }

    private void outline(FieldSpec f, float x, float y, float r) {
        // 场域轮廓与盾壳同口径：开=圆弧，关=直边（圆/多边按边数取正多边形）
        FieldSpec.strokeShell(x, y, r, f.rotation, f.shape, f.sides, f.shieldCurve);
    }

    /** 护盾壳体的绘制：与 FieldAbility / FieldWeapon / FieldOverlay 共用 FieldSpec.strokeShell/fillShell，
     *  开=圆弧，关=直边（圆与多边都按边数取正多边形），保证四处口径一致、开关一定可见。
     *  只影响画法，不影响 shieldConsumer / deflectBullets 的形状判定。 */
    private void fillShieldShape(FieldSpec f, float x, float y, float r, boolean filled) {
        if (filled) {
            FieldSpec.fillShell(x, y, r, f.rotation, f.shape, f.sides, f.shieldCurve);
        } else {
            FieldSpec.strokeShell(x, y, r, f.rotation, f.shape, f.sides, f.shieldCurve);
        }
    }

    /** deflectBullets 的静态上下文：entity + 当前场下标。 */
    public static TripleBuffBuild paramEntity;
    public static int paramIndex;
    public static final Cons<Bullet> shieldConsumer = bullet -> {
        TripleBuffBuild e = paramEntity;
        if (e == null) return;
        int i = paramIndex;
        if (i < 0 || i >= e.block().fields.size) return;
        FieldSpec f = e.block().fields.get(i);
        if (!f.shield || e.shBroken[i] || e.shRadscl[i] <= 0.001f) return;
        if (bullet.team == e.team || !bullet.type.absorbable || bullet.absorbed) return;

        float cx = e.x + f.offsetX, cy = e.y + f.offsetY;
        if (!f.inside(cx, cy, bullet.x, bullet.y)) return;

        float damage = bullet.type.shieldDamage(bullet);
        if (e.shBuildup[i] + damage <= f.shieldHealth) {
            e.shBuildup[i] += damage;
            e.shHit[i] = 1f;
            bullet.absorb();
            e.block().hitSound.at(bullet.x, bullet.y, 1f + Mathf.range(0.1f), e.block().hitSoundVolume);
            e.block().absorbEffect.at(bullet.x, bullet.y);
            if (e.shBuildup[i] >= f.shieldHealth) e.breakField(i);
        }
    };

    public class TripleBuffBuild extends ForceBuild implements Ranged {
        public float heat;
        public float charge;
        public float smoothEfficiency;
        public boolean healedAny;

        float[] shBuildup;
        float[] shRadscl;
        float[] shWarmup;
        float[] shHit;
        boolean[] shBroken;
        float[] speedTimer;
        float[] statusTimer;
        float unitSpeedTimer;
        boolean unitSpeedActive;
        Seq<Unit> boostedUnits = new Seq<>();
        /** 逐单位当前的加速倍率（与 boostedUnits 同步维护）：采矿补进度用。 */
        IntFloatMap boostById = new IntFloatMap();

        public TripleBuffBuild() {
            this.charge = Mathf.random(TripleBuffProjector.this.reload);
            ensureState();
        }

        TripleBuffProjector block() {
            return TripleBuffProjector.this;
        }

        void ensureState() {
            int n = TripleBuffProjector.this.fields.size;
            if (shBuildup != null && shBuildup.length == n) return;
            shBuildup = new float[n];
            shRadscl = new float[n];
            shWarmup = new float[n];
            shHit = new float[n];
            shBroken = new boolean[n];
            speedTimer = new float[n];
            statusTimer = new float[n];
            for (int i = 0; i < n; i++) {
                shBroken[i] = TripleBuffProjector.this.fields.get(i).shield;
            }
        }

        @Override
        public float range() {
            return TripleBuffProjector.this.maxFieldExtent();
        }

        public float fieldRadius() {
            return TripleBuffProjector.this.maxFieldExtent();
        }

        @Override
        public float realRadius() {
            float max = 0f;
            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                if (f.shield && !shBroken[i]) {
                    max = Math.max(max, f.radius * shRadscl[i]);
                }
            }
            return max;
        }

        boolean anyActiveShield() {
            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                if (f.shield && !shBroken[i] && f.radius * shRadscl[i] > 1f) return true;
            }
            return false;
        }

        float shieldFraction() {
            float max = 0f, cur = 0f;
            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                if (!f.shield) continue;
                max += f.shieldHealth;
                if (!shBroken[i]) cur += Mathf.clamp(f.shieldHealth - shBuildup[i], 0f, f.shieldHealth);
            }
            return max <= 0f ? 0f : cur / max;
        }

        @Override
        public void updateTile() {
            ensureState();
            boolean fieldOn = TripleBuffProjector.this.enableField && TripleBuffProjector.this.fields.size > 0;
            this.smoothEfficiency = Mathf.lerpDelta(this.smoothEfficiency, this.efficiency, 0.08f);
            this.heat = Mathf.lerpDelta(this.heat, fieldOn && this.efficiency > 0f && !this.checkSuppression() ? 1f : 0f, 0.08f);
            this.charge += this.heat * this.delta();

            if (!fieldOn) {
                for (int i = 0; i < shBroken.length; i++) {
                    shBroken[i] = true;
                    shRadscl[i] = 0f;
                    shWarmup[i] = 0f;
                    shHit[i] = 0f;
                }
                // 关场时把加在单位身上的速度/射速还原，避免加成残留（射速残留会永久生效）。
                if (unitSpeedActive) {
                    restoreUnitSpeed();
                    unitSpeedActive = false;
                }
                return;
            }

            boolean work = this.efficiency > 0.0001f && !this.checkSuppression();

            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                shHit[i] = Mathf.lerpDelta(shHit[i], 0f, 0.08f);

                // ---- 护盾：每个场独立的盾值/冷却/破盾 ----
                if (f.shield) {
                    float eff = work ? this.efficiency : 0f;
                    shWarmup[i] = Mathf.lerpDelta(shWarmup[i], eff, 0.10f);
                    shRadscl[i] = Mathf.lerpDelta(shRadscl[i], shBroken[i] ? 0f : shWarmup[i], 0.05f);
                    if (shBuildup[i] > 0f) {
                        float scale = shBroken[i]
                            ? TripleBuffProjector.this.cooldownBrokenBase
                            : TripleBuffProjector.this.cooldownNormal;
                        shBuildup[i] -= this.delta() * scale;
                        if (shBuildup[i] < 0f) shBuildup[i] = 0f;
                    }
                    if (shBroken[i] && shBuildup[i] <= 0f) {
                        shBroken[i] = false;
                    }
                } else {
                    shBroken[i] = true;
                    shRadscl[i] = 0f;
                }

                if (!work || !f.anyEffect()) continue;

                if (f.heal) healField(f, i);
                if (f.speed) {
                    speedTimer[i] -= this.delta();
                    if (speedTimer[i] <= 0f) {
                        speedField(f);
                        speedTimer[i] = 60f;
                    }
                }
                if (f.status) {
                    statusTimer[i] -= this.delta();
                    if (statusTimer[i] <= 0f) {
                        statusField(f);
                        statusTimer[i] = 30f;
                    }
                }
            }

            boolean unitSpeedNeeded = false;
            for (FieldSpec f : TripleBuffProjector.this.fields) {
                if (f.speed && (f.speedTarget == 1 || f.speedTarget == 2)) {
                    unitSpeedNeeded = true;
                    break;
                }
            }
            if (work && unitSpeedNeeded) {
                unitSpeedTimer -= this.delta();
                if (unitSpeedTimer <= 0f) {
                    applyUnitSpeed();
                    unitSpeedTimer = 15f;
                }
                unitSpeedActive = true;
            } else if (unitSpeedActive) {
                restoreUnitSpeed();
                unitSpeedActive = false;
            }

            // 采矿加速：原版采矿速率只吃 type.mineSpeed（同型号共享），按帧给被加速单位补 mineTimer 进度，
            // 等效于在该单位身上叠加一份独立采矿速度，不影响同型号其它单位。
            for (Unit u : boostedUnits) mineBoost(u, boostById.get(u.id, 1f));

            this.deflectBullets();
        }

        void restoreUnitSpeed() {
            for (Unit u : boostedUnits) {
                if (u == null || !u.isValid()) continue;
                float base = u.type.speed * 60f / 8f;
                if (base > 0.001f) u.statusSpeed(base);
                // 射速与速度写的是同一个动态状态条目：只还原速度会让射速加成永久留在单位身上。
                u.statusReloadMultiplier(1f);
                // 建造/维修同样写在动态条目；buildSpeed=0 的战斗单位不能写（除以 0 会进 Infinity）。
                if (u.type.buildSpeed > 0f) u.statusBuildSpeed(u.type.buildSpeed);
            }
            boostedUnits.clear();
            boostById.clear();
        }

        /** 方块场加速单位：按所有“作用对象含单位”的加速场取最大倍率，15 帧重算一次。 */
        void applyUnitSpeed() {
            restoreUnitSpeed();
            float extent = TripleBuffProjector.this.maxFieldExtent();
            if (extent <= 1f) return;
            Groups.unit.intersect(this.x - extent, this.y - extent, extent * 2f, extent * 2f, u -> {
                if (u == null || !u.isValid() || u.team != this.team) return;
                float boost = speedBoostAt(u);
                float base = u.type.speed * 60f / 8f;
                if (boost > 1.001f && base > 0.001f) {
                    u.statusSpeed(base * boost);
                    // 加速同步作用到武器装填：原版 Weapon.update 用 unit.reloadMultiplier 消耗 mount.reload，>1 即更快。
                    u.statusReloadMultiplier(boost);
                    // 建造/维修方块：原版没有「建造速度」字段，只有 statusBuildSpeed（入参是目标 buildSpeed，内部再除 type.buildSpeed）。
                    if (u.type.buildSpeed > 0f) u.statusBuildSpeed(u.type.buildSpeed * boost);
                    boostedUnits.add(u);
                    boostById.put(u.id, boost);
                }
            });
        }

        /** 目标单位落在几个「作用对象含单位」的加速场里，返回其中最大倍率（不在场内 = 1）。
         *  场中心按方块自身换算：场挂在方块上，不是以目标为中心。 */
        float speedBoostAt(Unit target) {
            if (target == null) return 1f;
            float boost = 1f;
            for (FieldSpec f : TripleBuffProjector.this.fields) {
                if (!f.speed || (f.speedTarget != 1 && f.speedTarget != 2)) continue;
                if (f.inside(this.x + f.offsetX, this.y + f.offsetY, target.x, target.y)) {
                    boost = Math.max(boost, f.speedBoost);
                }
            }
            return boost;
        }

        /** 采矿加速：按帧补 mineTimer，等效于在 type.mineSpeed 之上叠加一份独立倍率（不改 type，不影响同型号）。 */
        void mineBoost(Unit u, float boost) {
            if (boost <= 1.001f || u == null || !u.isValid() || !u.mining() || u.mineTile == null) return;
            if (Vars.net.client() && !u.isLocal()) return;
            if (!u.validMine(u.mineTile) || u.getMineResult(u.mineTile) == null) return;
            u.mineTimer += (boost - 1f) * Time.delta * u.type.mineSpeed * Vars.state.rules.unitMineSpeed(u.team);
        }

        void healField(FieldSpec f, int index) {
            float cx = this.x + f.offsetX, cy = this.y + f.offsetY;
            final float perTick = f.healPercent / 100f * Time.delta / 60f;
            // 治愈血量：每秒固定 HP（与百分比叠加）
            final float flatTick = f.healAmount * Time.delta / 60f;
            final boolean[] healed = {false};
            if (f.healTarget == 0 || f.healTarget == 2) {
                Vars.indexer.eachBlock(this.team, cx, cy, f.radius,
                    b -> b.damaged() && !b.isHealSuppressed() && f.inside(cx, cy, b.x, b.y),
                    b -> {
                        b.heal(b.maxHealth() * perTick + flatTick);
                        b.recentlyHealed();
                        healed[0] = true;
                    });
            }
            if (f.healTarget == 1 || f.healTarget == 2) {
                Groups.unit.intersect(cx - f.radius, cy - f.radius, f.radius * 2f, f.radius * 2f, u -> {
                    if (u == null || !u.isValid() || u.team != this.team || u.health >= u.maxHealth()) return;
                    if (!f.inside(cx, cy, u.x, u.y)) return;
                    u.heal((u.maxHealth() * perTick + flatTick) * speedBoostAt(u));
                    healed[0] = true;
                });
            }
            if (healed[0] && Mathf.chanceDelta(0.08f)) {
                Fx.healBlockFull.at(cx, cy, f.radius / 8f, TripleBuffProjector.this.baseColor, this.block);
                Sounds.healWave.at(this, 1f + Mathf.range(0.1f), TripleBuffProjector.this.mendSoundVolume);
            }
        }

        void speedField(FieldSpec f) {
            if (f.speedTarget != 0 && f.speedTarget != 2) return;
            float cx = this.x + f.offsetX, cy = this.y + f.offsetY;
            Vars.indexer.eachBlock(this.team, cx, cy, f.radius,
                b -> b.block.canOverdrive && f.inside(cx, cy, b.x, b.y),
                b -> b.applyBoost(f.speedBoost, 90f));
        }

        void statusField(FieldSpec f) {
            StatusEffect effect = f.effect();
            if (effect == null) return;
            float cx = this.x + f.offsetX, cy = this.y + f.offsetY;
            int target = f.statusTarget;
            Groups.unit.intersect(cx - f.radius, cy - f.radius, f.radius * 2f, f.radius * 2f, u -> {
                if (u == null || !u.isValid()) return;
                if (!f.inside(cx, cy, u.x, u.y)) return;
                boolean enemy = u.team != this.team;
                if (target == 0 && !enemy) return;
                if (target == 1 && enemy) return;
                u.apply(effect, f.statusDuration * 60f);
            });
        }

        void breakField(int i) {
            FieldSpec f = TripleBuffProjector.this.fields.get(i);
            shBroken[i] = true;
            shBuildup[i] = f.shieldHealth;
            shHit[i] = 1f;
            if (TripleBuffProjector.this.shieldBreakEffect != null) {
                TripleBuffProjector.this.shieldBreakEffect.at(this.x + f.offsetX, this.y + f.offsetY,
                    f.radius, this.team.color, TripleBuffProjector.this);
            }
        }

        @Override
        public boolean shouldAmbientSound() {
            return anyActiveShield();
        }

        @Override
        public void deflectBullets() {
            if (!TripleBuffProjector.this.enableField) return;
            ensureState();
            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                if (!f.shield || shBroken[i] || shRadscl[i] <= 0.001f) continue;
                float cx = this.x + f.offsetX, cy = this.y + f.offsetY;
                float r = f.radius * shRadscl[i];
                if (r <= 0.5f) continue;
                paramEntity = this;
                paramIndex = i;
                Groups.bullet.intersect(cx - r, cy - r, r * 2f, r * 2f, shieldConsumer);
            }
            paramEntity = null;
        }

        @Override
        public boolean absorbExplosion(float ex, float ey, float damage) {
            if (!TripleBuffProjector.this.enableField) return false;
            ensureState();
            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                if (!f.shield || shBroken[i]) continue;
                float cx = this.x + f.offsetX, cy = this.y + f.offsetY;
                if (!f.inside(cx, cy, ex, ey)) continue;
                TripleBuffProjector.this.absorbEffect.at(ex, ey);
                shHit[i] = 1f;
                shBuildup[i] += damage * TripleBuffProjector.this.crashDamageMultiplier;
                if (shBuildup[i] >= f.shieldHealth) breakField(i);
                return true;
            }
            return false;
        }

        @Override
        public double sense(LAccess sensor) {
            if (sensor == LAccess.shield) return shieldFraction() * 100d;
            if (sensor == LAccess.progress) return Mathf.clamp(this.charge / TripleBuffProjector.this.reload);
            return super.sense(sensor);
        }

        @Override
        public void drawSelect() {
            if (!TripleBuffProjector.this.enableField) return;
            Draw.color(TripleBuffProjector.this.baseColor);
            Lines.stroke(1.5f);
            Draw.alpha(0.55f);
            for (FieldSpec f : TripleBuffProjector.this.fields) {
                // 空场（盾/愈/速/态全关）不画轮廓，避免出现一圈没有作用的线
                if (!f.anyEffect()) continue;
                outline(f, this.x + f.offsetX, this.y + f.offsetY, f.radius);
            }
            Draw.reset();
        }

        @Override
        public void drawShield() {
            if (!TripleBuffProjector.this.enableField) return;
            ensureState();
            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                if (!f.shield || shBroken[i]) continue;
                float r = f.radius * shRadscl[i];
                if (r <= 0.5f) continue;
                Draw.color(this.team.color, Color.white, Mathf.clamp(shHit[i]));
                // 外形只由「波浪线」开关决定，不能被全局「动画护盾」设置挟持：全局默认开着，若把直线也放到 125 层，
                // shield.frag 会把实心填充的边缘抖成波浪，游玩里直线/波浪就分不出来（用户 11/21 报的现象）。
                // 开=125 层实心填充进 shield.frag（原版 ForceField 同款波浪）；关=124.5 层直边折线，
                // 内部按 frag 的 ALPHA=0.18 半透明、边缘画实线轮廓 —— 两种模式只有「边是直的还是波浪的」不同，不再互串。
                if (Vars.renderer.animateShields && f.shieldCurve) {
                    Draw.z(FieldSpec.shellZ(true) + 0.001f * shHit[i]);
                    fillShieldShape(f, this.x + f.offsetX, this.y + f.offsetY, r, true);
                } else {
                    Draw.z(FieldSpec.shellZ(false));
                    Lines.stroke(1.5f);
                    Draw.alpha(0.18f);
                    fillShieldShape(f, this.x + f.offsetX, this.y + f.offsetY, r, true);
                    Draw.alpha(1f);
                    fillShieldShape(f, this.x + f.offsetX, this.y + f.offsetY, r, false);
                }
            }
            Draw.reset();
        }

        @Override
        public void draw() {
            super.draw();
            if (!TripleBuffProjector.this.enableField || this.heat <= 0.01f) return;
            ensureState();
            float wave = 1f - Time.time / 100f % 1f;
            Lines.stroke(1.5f);
            for (int i = 0; i < TripleBuffProjector.this.fields.size; i++) {
                FieldSpec f = TripleBuffProjector.this.fields.get(i);
                // 方块盾壳是实心填充（原版 ForceField 同款），波浪由 125 层 shield.frag 后处理给出；
                // 这里画的是愈/速/态的效果环 —— 细线，绝不能进 125 层（后处理只认 α>0.9 的实心，
                // 细线会被压成 ALPHA=0.18 的糊斑并抖成波浪，等于把「波浪线」开关的效果漏到环上）。
                Draw.z(FieldSpec.shellZ(false));
                float cx = this.x + f.offsetX, cy = this.y + f.offsetY;
                // 盾/治愈/加速/状态只给这个场"意义"：四项全关是空场，什么都不画（否则就是一圈没有作用的轮廓）
                // 有盾壳时壳就是这一条轮廓：加速/状态的环与盾壳同半径，再画会叠成一条粗线（一个场只能有一条轮廓）
                boolean shellLine = f.shield && !shBroken[i];
                if (f.heal) {
                    Draw.color(TripleBuffProjector.this.baseColor);
                    Draw.alpha(this.heat * 0.32f);
                    outline(f, cx, cy, Math.min(1f + (1f - wave) * f.radius, f.radius));
                }
                if (f.speed && !shellLine) {
                    Draw.color(TripleBuffProjector.this.boostColor);
                    Draw.alpha(this.heat * 0.30f);
                    outline(f, cx, cy, f.radius);
                }
                if (f.status && !shellLine) {
                    Draw.color(FieldSpec.effectColor(false, false, false, true));
                    Draw.alpha(this.heat * 0.26f);
                    outline(f, cx, cy, f.radius);
                }
            }
            Draw.reset();
        }

        @Override
        public void drawLight() {
            Drawf.light(this.x, this.y, Math.max(TripleBuffProjector.this.lightRadius, TripleBuffProjector.this.maxFieldExtent() * this.smoothEfficiency),
                TripleBuffProjector.this.baseColor, 0.7f * this.smoothEfficiency);
        }

        @Override
        public void write(Writes write) {
            super.write(write);
            write.f(this.heat);
            write.f(this.charge);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            this.heat = read.f();
            this.charge = read.f();
        }
    }
}
