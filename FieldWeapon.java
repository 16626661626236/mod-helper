package newtest;

import arc.func.Cons;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.struct.IntFloatMap;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.Bullet;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.StatusEffect;
import mindustry.type.Weapon;

/**
 * 随身场域武器。一把武器可携带多个场（fieldSpecs），每个场独立：
 * 形状/边数/半径/旋转/XY 偏移 + 独立 盾值、治愈每秒%、加速倍率、状态。
 *
 * 单位护盾按“每个单位 × 每个场”记独立盾池（IntFloatMap），破盾后 5 秒恢复。
 * 加速用 statusSpeed + statusReloadMultiplier 的动态状态条目（Statusc），离开场后速度/射速还原为 1；
 * 场内单位的治愈量与其场域盾回充按同一加速倍率提速。
 */
public class FieldWeapon extends Weapon {

    // ---------------- 老字段（兼容历史 json） ----------------
    public int fieldShape = 0;
    public int fieldSides = 6;
    public float fieldRotation = 0f;
    public float fieldRadius = 60f;

    public boolean enableField = true;
    /** 老 json 里没有这个键时也按盾场生成：空场只会画一圈没有作用的轮廓。 */
    public boolean enableShield = true;
    public boolean enableHeal = false;
    public float healPercent = 2f;
    public boolean enableSpeed = false;
    public boolean enableStatus = false;
    public String fieldStatus = "";
    public float fieldStatusDuration = 120f;
    public int fieldStatusTarget = 1;

    /** 新数据：每个元素一个场的紧凑记录，默认空数组（ContentParser 不接受 null）。 */
    public String[] fieldSpecs = new String[0];
    /** true = fieldSpecs 是编辑器写的（空数组表示零场）；false = 没写过，回退老字段。 */
    public boolean fieldSpecsSet = false;

    private transient Seq<FieldSpec> fields;
    private transient IntFloatMap[] shBuildup;
    private transient IntFloatMap[] shBreak;
    /** 逐单位 × 逐场的命中闪光（0~1），与原版 ForceFieldAbility.alpha 同义：命中置 1，每帧减 Time.delta/10。 */
    private transient IntFloatMap[] shFlash;
    private transient IntFloatMap speedApplied;
    /** 逐单位当前的加速倍率（与 speedUnits 同步维护）：采矿补进度用。 */
    private transient IntFloatMap speedBoostById;
    private transient Seq<Unit> speedUnits;
    private transient float speedTimer;
    /** 采矿补进度去重：武器实例被同型号多单位共用，同一帧只补一次。 */
    private transient long mineStamp = -1L;
    private int pruneCounter = 0;

    public static FieldWeapon paramWeapon;
    public static Unit paramUnit;
    public static int paramIndex;

    public static final Cons<Bullet> fieldConsumer = bullet -> {
        FieldWeapon w = paramWeapon;
        Unit u = paramUnit;
        if (w == null || u == null) return;
        w.shieldHit(u, paramIndex, bullet);
    };

    public FieldWeapon() {
        super();
    }

    public FieldWeapon(String name) {
        super(name);
    }

    private void ensureFields() {
        if (fields != null) return;
        fields = new Seq<>();
        if (fieldSpecsSet || (fieldSpecs != null && fieldSpecs.length > 0)) {
            for (String s : fieldSpecs) {
                FieldSpec f = FieldSpec.parse(s);
                if (f != null && f.anyVisible()) fields.add(f);
            }
        } else {
            FieldSpec legacy = FieldSpec.of(fieldShape, fieldSides, fieldRadius, fieldRotation, 0f, 0f,
                enableShield, 700f, enableHeal, healPercent, enableSpeed, 1.5f,
                enableStatus, fieldStatus, fieldStatusDuration / 60f, fieldStatusTarget);
            // 武器场默认作用单位；老武器 json 没有 target 字段时也按单位处理。
            legacy.healTarget = 1;
            legacy.speedTarget = 1;
            // 老字段全关的武器不再生成「只画一圈轮廓、没有任何作用」的空场
            if (legacy.anyEffect()) fields.add(legacy);
        }
        int n = fields.size;
        shBuildup = new IntFloatMap[n];
        shBreak = new IntFloatMap[n];
        shFlash = new IntFloatMap[n];
        for (int i = 0; i < n; i++) {
            shBuildup[i] = new IntFloatMap();
            shBreak[i] = new IntFloatMap();
            shFlash[i] = new IntFloatMap();
        }
        speedApplied = new IntFloatMap();
        speedBoostById = new IntFloatMap();
        speedUnits = new Seq<>();
    }

    private void shieldHit(Unit unit, int index, Bullet bullet) {
        if (index < 0 || index >= fields.size) return;
        FieldSpec f = fields.get(index);
        if (!f.shield || shBreak[index].get(unit.id, 0f) > 0f) return;
        if (bullet.team == unit.team || !bullet.type.absorbable || bullet.absorbed) return;

        float cx = unit.x + f.offsetX, cy = unit.y + f.offsetY;
        if (!f.inside(cx, cy, bullet.x, bullet.y)) return;

        float damage = bullet.type.shieldDamage(bullet);
        float buildup = shBuildup[index].get(unit.id, 0f);
        if (buildup + damage <= f.shieldHealth) {
            shBuildup[index].put(unit.id, buildup + damage);
            // 整壳命中闪光：与原版 paramField.alpha = 1.0f 同义（打在盾上就让整圈壳闪白）。
            shFlash[index].put(unit.id, 1f);
            bullet.absorb();
            if (buildup + damage >= f.shieldHealth) {
                shBreak[index].put(unit.id, 5f);
            }
        }
    }

    private float shieldFraction(Unit unit) {
        float max = 0f, cur = 0f;
        for (int i = 0; i < fields.size; i++) {
            FieldSpec f = fields.get(i);
            if (!f.shield) continue;
            max += f.shieldHealth;
            if (shBreak[i].get(unit.id, 0f) <= 0f) {
                cur += Mathf.clamp(f.shieldHealth - shBuildup[i].get(unit.id, 0f), 0f, f.shieldHealth);
            }
        }
        return max <= 0f ? 0f : cur / max;
    }

    /** 兼容旧调用：用老单场字段（fieldShape/fieldSides/fieldRadius/fieldRotation）判定一个形状。 */
    public boolean isInside(float cx, float cy, float r, float px, float py) {
        FieldSpec f = FieldSpec.of(fieldShape, fieldSides, r, fieldRotation, 0f, 0f,
            false, 1f, false, 0f, false, 1f, false, "", 0f, 0);
        return f.inside(cx, cy, px, py);
    }

    @Override
    public void update(Unit unit, WeaponMount mount) {
        super.update(unit, mount);
        ensureFields();
        if (!enableField || unit == null || !unit.isValid() || fields.size == 0) {
            // 关场 / 空场时把此前加过的速度、射速倍率还回去，避免加成残留（射速残留会永久生效）。
            restoreUnitSpeed();
            return;
        }

        // 本单位处在「作用对象含单位」的加速场里时，盾池回充也按同一倍率提速（治愈同口径，见 healField）。
        float selfBoost = speedBoostAt(unit, unit);

        // 盾池恢复 / 破盾计时（每个单位只结算自己的那份）
        for (int i = 0; i < fields.size; i++) {
            FieldSpec f = fields.get(i);
            if (!f.shield) continue;
            float br = shBreak[i].get(unit.id, 0f);
            if (br > 0f) {
                br -= Time.delta / 60f;
                if (br <= 0f) {
                    br = 0f;
                    shBuildup[i].put(unit.id, 0f);
                }
                shBreak[i].put(unit.id, br);
            } else {
                float bu = shBuildup[i].get(unit.id, 0f);
                if (bu > 0f) {
                    bu -= f.shieldHealth * 0.10f * selfBoost * Time.delta / 60f;
                    shBuildup[i].put(unit.id, Math.max(0f, bu));
                }
            }
            // 命中闪光衰减：与原版 ForceFieldAbility.update 的 alpha -= Time.delta/10.0f 同一条式。
            float fl = shFlash[i].get(unit.id, 0f);
            if (fl > 0f) shFlash[i].put(unit.id, Math.max(0f, fl - Time.delta / 10f));
        }

        for (int i = 0; i < fields.size; i++) {
            FieldSpec f = fields.get(i);
            float cx = unit.x + f.offsetX, cy = unit.y + f.offsetY;

            if (f.shield && shBreak[i].get(unit.id, 0f) <= 0f) {
                paramWeapon = this;
                paramUnit = unit;
                paramIndex = i;
                Groups.bullet.intersect(cx - f.radius, cy - f.radius, f.radius * 2f, f.radius * 2f, fieldConsumer);
            }

            if (f.heal) healField(f, unit);
            if (f.speed) speedField(f, unit);

            if (f.status) {
                StatusEffect effect = f.effect();
                if (effect != null) {
                    int target = f.statusTarget;
                    Groups.unit.intersect(cx - f.radius, cy - f.radius, f.radius * 2f, f.radius * 2f, u -> {
                        if (u == null || !u.isValid()) return;
                        if (!f.inside(cx, cy, u.x, u.y)) return;
                        boolean enemy = u.team != unit.team;
                        if (target == 0 && !enemy) return;
                        if (target == 1 && enemy) return;
                        u.apply(effect, f.statusDuration * 60f);
                    });
                }
            }
        }

        boolean unitSpeedNeeded = false;
        for (FieldSpec f : fields) {
            if (f.speed && (f.speedTarget == 1 || f.speedTarget == 2)) {
                unitSpeedNeeded = true;
                break;
            }
        }
        if (unitSpeedNeeded) {
            speedTimer -= Time.delta;
            if (speedTimer <= 0f) {
                applyUnitSpeed(unit);
                speedTimer = 15f;
            }
        } else {
            restoreUnitSpeed();
        }

        // 采矿加速：原版采矿速率只吃 type.mineSpeed（同型号共享），这里按帧给被加速单位补 mineTimer 进度，
        // 等效于在该单位身上叠加一份独立采矿速度，不影响同型号其它单位。
        // 同一帧只补一次：武器实例被同型号多单位共用，update 会按单位数量重复进来。
        if (speedUnits.size > 0 && Vars.state != null && mineStamp != Vars.state.updateId) {
            mineStamp = Vars.state.updateId;
            for (Unit u : speedUnits) mineBoost(u, speedBoostById.get(u.id, 1f));
        }

        paramWeapon = null;
        paramUnit = null;

        if (++pruneCounter >= 120) {
            pruneCounter = 0;
            for (int i = 0; i < fields.size; i++) {
                if (shBuildup[i].size > 4096) shBuildup[i].clear();
                if (shBreak[i].size > 4096) shBreak[i].clear();
                if (shFlash[i].size > 4096) shFlash[i].clear();
            }
            if (speedApplied.size > 4096) speedApplied.clear();
        }
    }

    void healField(FieldSpec f, Unit unit) {
        float cx = unit.x + f.offsetX, cy = unit.y + f.offsetY;
        float amount = f.healPercent / 100f * Time.delta / 60f;
        // 治愈血量：每秒固定 HP（与百分比叠加）
        float flat = f.healAmount * Time.delta / 60f;
        if (f.healTarget == 0 || f.healTarget == 2) {
            Vars.indexer.eachBlock(unit.team, cx, cy, f.radius,
                b -> b.damaged() && !b.isHealSuppressed() && f.inside(cx, cy, b.x, b.y),
                b -> {
                    b.heal(b.maxHealth() * amount + flat);
                    b.recentlyHealed();
                });
        }
        if (f.healTarget == 1 || f.healTarget == 2) {
            Groups.unit.intersect(cx - f.radius, cy - f.radius, f.radius * 2f, f.radius * 2f, u -> {
                if (u == null || !u.isValid() || u.team != unit.team || u.health >= u.maxHealth()) return;
                if (!f.inside(cx, cy, u.x, u.y)) return;
                u.heal((u.maxHealth() * amount + flat) * speedBoostAt(unit, u));
            });
        }
    }

    void speedField(FieldSpec f, Unit unit) {
        if (f.speedTarget != 0 && f.speedTarget != 2) return;
        float cx = unit.x + f.offsetX, cy = unit.y + f.offsetY;
        Vars.indexer.eachBlock(unit.team, cx, cy, f.radius,
            b -> b.block.canOverdrive && f.inside(cx, cy, b.x, b.y),
            b -> b.applyBoost(f.speedBoost, 90f));
    }

    void restoreUnitSpeed() {
        for (Unit u : speedUnits) {
            if (u == null || !u.isValid()) continue;
            float base = u.type.speed * 60f / 8f;
            if (base > 0.001f) u.statusSpeed(base);
            // 射速与速度写的是同一个动态状态条目：只还原速度会让射速加成永久留在单位身上。
            u.statusReloadMultiplier(1f);
            // 建造/维修同样写在动态条目；buildSpeed=0 的战斗单位不能写（除以 0 会进 Infinity）。
            if (u.type.buildSpeed > 0f) u.statusBuildSpeed(u.type.buildSpeed);
        }
        speedUnits.clear();
        speedBoostById.clear();
    }

    void applyUnitSpeed(Unit center) {
        restoreUnitSpeed();
        float extent = maxFieldExtent();
        if (extent <= 1f) return;
        Groups.unit.intersect(center.x - extent, center.y - extent, extent * 2f, extent * 2f, u -> {
            if (u == null || !u.isValid() || u.team != center.team) return;
            float boost = speedBoostAt(center, u);
            float base = u.type.speed * 60f / 8f;
            if (boost > 1.001f && base > 0.001f) {
                u.statusSpeed(base * boost);
                // 加速同步作用到武器装填：原版 Weapon.update 用 unit.reloadMultiplier 消耗 mount.reload，>1 即更快。
                u.statusReloadMultiplier(boost);
                // 建造/维修方块：原版没有「建造速度」字段，只有 statusBuildSpeed（入参是目标 buildSpeed，内部再除 type.buildSpeed）。
                if (u.type.buildSpeed > 0f) u.statusBuildSpeed(u.type.buildSpeed * boost);
                speedUnits.add(u);
                speedBoostById.put(u.id, boost);
            }
        });
    }

    float maxFieldExtent() {
        float max = 0f;
        for (FieldSpec f : fields) {
            max = Math.max(max, f.radius + Math.max(Math.abs(f.offsetX), Math.abs(f.offsetY)));
        }
        return max;
    }

    /** 目标单位落在几个「作用对象含单位」的加速场里，返回其中最大倍率（不在场内 = 1）。
     *  场中心按施法单位（caster）换算：场随施法者移动，不是以目标为中心。 */
    float speedBoostAt(Unit caster, Unit target) {
        if (caster == null || target == null) return 1f;
        float boost = 1f;
        for (FieldSpec f : fields) {
            if (!f.speed || (f.speedTarget != 1 && f.speedTarget != 2)) continue;
            if (f.inside(caster.x + f.offsetX, caster.y + f.offsetY, target.x, target.y)) {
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

    @Override
    public void draw(Unit unit, WeaponMount mount) {
        float z = Draw.z();
        super.draw(unit, mount);
        if (!enableField || unit == null) return;
        ensureFields();
        if (fields.size == 0) return;

        for (int i = 0; i < fields.size; i++) {
            FieldSpec f = fields.get(i);
            // 波浪由我们自己按世界坐标位移场画（线段→波浪线），不能让 shield.frag 再抖一次：后处理窗口是
            // [Layer.shields-1, Layer.shields+1) = [124,126)，细线必须画在 shellZ(false)=126.5（窗口之后）。
            Draw.z(FieldSpec.shellZ(false));
            float cx = unit.x + f.offsetX, cy = unit.y + f.offsetY;
            boolean shieldOn = f.shield && shBreak[i].get(unit.id, 0f) <= 0f;
            // 一个场只画一条轮廓：空场（盾关、也没治愈/加速/状态）什么都不画；
            // 有盾 → 场域只填底 + 盾壳一条线；只有其它效果 → 场域轮廓一条线。
            boolean effective = f.heal || f.speed || f.status || shieldOn;
            if (!effective) continue;
            if (shieldOn) {
                FieldSpec.drawFill(cx, cy, f.radius, f.rotation, f.shape, f.sides,
                    f.colorR(), f.colorG(), f.colorB(), 0.08f, f.shieldCurve);
                // 颜色照原版 ForceFieldAbility.draw：base = unit.type.shieldColor(unit)（默认就是队伍色），
                // 命中闪光（shFlash 0~1）时向白色插值 —— 与原版 Draw.color(shieldColor, Color.white, clamp(alpha)) 同一句。
                Draw.color(unit.type.shieldColor(unit), Color.white, Mathf.clamp(shFlash[i].get(unit.id, 0f)));
                Lines.stroke(1.5f);
                // 盾壳外形：开=每条直边弯成波浪线（顶点不动、形状不变），关=直边折线；命中判定仍按 f.shape
                if (f.shieldCurve) {
                    FieldSpec.strokeWave(cx, cy, cx, cy, f.radius, f.rotation, f.shape, f.sides, 1f);
                } else {
                    FieldSpec.strokeShell(cx, cy, f.radius, f.rotation, f.shape, f.sides, false);
                }
            } else {
                FieldSpec.drawShape(cx, cy, f.radius, f.rotation, f.shape, f.sides,
                    f.colorR(), f.colorG(), f.colorB(), 0.08f, 0.45f, f.shieldCurve);
            }
        }
        Draw.z(z);
        Draw.reset();
    }
}
