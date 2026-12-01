package cn.arqiuowo.origolds;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 远程空中暴击模块：玩家<b>发射瞬间</b>若处于空中，该箭命中时造成 150% 伤害。
 *
 * <p>判定在箭矢进入世界的服务端 tick 完成（玩家拉弓到 {@code addFreshEntity}
 * 同 tick 同步），此刻玩家的 {@code onGround()} 即发射瞬间的状态。「处于空中」的
 * 语义与原版近战暴击的跳跃攻击对齐（但更宽松）：离地、非骑乘、不在水中、不在攀爬。
 * 跳起、下落、鞘翼滑翔与创造飞行均算空中；骑马射箭、游泳、爬梯子不算。</p>
 *
 * <p>标记写入箭实体的持久化数据，随存档保存——蓄力中途落地不丢暴击，
 * 射出的箭跨区块加载后命中依然结算。</p>
 *
 * <p>倍率以<b>乘法</b>作用于 {@link LivingIncomingDamageEvent} 结算链末端：
 * 原版伤害浮动与随机暴击、力量等附魔、本模组镀金倍率、附属模组（origolds_ar）
 * 的攻击力/暴击伤害词条全部照常生效，与本暴击相互叠加、互不覆盖。本模块
 * <b>不改动</b>弓/弩的基础伤害结算（伤害浮动移除功能已按需求删除）。</p>
 *
 * <p>玩家投出的三叉戟额外吃力量、虚弱：投出瞬间记下状态效果对攻击力的加减，
 * 命中时加到伤害上（和近战一样平直加，之后照常吃空中暴击和镀金倍率）。</p>
 *
 * <p>三叉戟命中后同一刻劈下的闪电（「三叉戟强无敌」的引雷）也跟着放大：
 * 闪电伤害 × (8 + 力量/虚弱) ÷ 8 × 三叉戟的攻击力百分比加成 × 镀金倍率，不吃暴击。</p>
 *
 * <p>所有结算只作用于<b>玩家射出</b>的箭矢；骷髅、掠夺者、发射器等非玩家来源
 * 仍走原版。</p>
 */
public final class RangedCriticalModule {
    /** 远程空中暴击的伤害倍率：发射瞬间玩家处于空中时命中伤害 ×1.5。 */
    public static final double AIR_CRIT_MULTIPLIER = 1.5D;

    /** 箭实体持久化数据：发射瞬间玩家是否处于空中（本模组远程暴击标记）。 */
    private static final String AIR_CRIT_KEY = "origolds_air_critical";
    /** 低于该速度视为世界加载还原的旧箭矢，而非本 tick 刚射出的新箭。 */
    private static final double MIN_LAUNCH_SPEED = 1.0E-4D;
    /** 三叉戟实体持久化数据：投出瞬间力量、虚弱让攻击力变化了多少。 */
    private static final String EFFECT_BONUS_KEY = "origolds_effect_bonus";
    /** 原版投掷三叉戟的基础伤害，用来把力量换算成比例。 */
    private static final float THROWN_TRIDENT_DAMAGE = 8.0F;
    /** 刚刚被玩家投出的三叉戟命中的目标，供同一刻落下的引雷闪电使用。 */
    private static final ThreadLocal<TridentHit> LAST_TRIDENT_HIT = new ThreadLocal<>();

    private record TridentHit(int targetId, long gameTime, float effectBonus, ItemStack weapon) {
    }

    private RangedCriticalModule() {
    }

    /**
     * 箭矢进入世界的瞬间：若发射玩家处于空中，打上远程暴击标记。
     *
     * <p>初速大于阈值用来区分「刚射出」与「区块加载还原的旧箭」——还原实体
     * 不带运动数据，速度为 0，不重新判定，沿用存档里已有的标记。</p>
     */
    public static void onArrowSpawned(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        if (!(arrow.getOwner() instanceof Player player)) {
            return;
        }
        if (arrow.getDeltaMovement().length() <= MIN_LAUNCH_SPEED) {
            return;
        }
        if (isAirborne(player)) {
            arrow.getPersistentData().putBoolean(AIR_CRIT_KEY, true);
        }
        if (arrow instanceof ThrownTrident) {
            float effectBonus = effectAttackBonus(player);
            if (effectBonus != 0.0F) {
                arrow.getPersistentData().putFloat(EFFECT_BONUS_KEY, effectBonus);
            }
        }
    }

    /**
     * 「处于空中」的判定：离地、非骑乘、不在水中、不在攀爬。
     */
    private static boolean isAirborne(Player player) {
        return !player.onGround()
                && !player.isPassenger()
                && !player.isInWater()
                && !player.onClimbable();
    }

    /**
     * 玩家箭矢命中结算：发射瞬间玩家处于空中 → 命中伤害 ×1.5。
     *
     * <p>乘法直接作用在 {@code event.getAmount()} 上：附属 origolds_ar 在同一事件里
     * 按「弓暴击箭 / 弩箭」条件追加的暴击伤害词条倍率与注册武器的攻击力加成都会
     * 原样保留，并与本暴击相互叠加。</p>
     */
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getSource().is(DamageTypes.LIGHTNING_BOLT)) {
            scaleChanneledBolt(event);
            return;
        }
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        // 只对玩家射出的箭启用；骷髅满蓄力弓、掠夺者弩等怪物箭矢保持原版结算。
        if (!(arrow.getOwner() instanceof Player)) {
            return;
        }
        // 三叉戟：先加力量、虚弱（算作基础伤害），再乘空中暴击。
        float effectBonus = arrow instanceof ThrownTrident ? arrow.getPersistentData().getFloat(EFFECT_BONUS_KEY) : 0.0F;
        if (arrow instanceof ThrownTrident) {
            ItemStack weapon = arrow.getWeaponItem();
            LAST_TRIDENT_HIT.set(new TridentHit(event.getEntity().getId(), event.getEntity().level().getGameTime(),
                    effectBonus, weapon == null ? ItemStack.EMPTY : weapon.copy()));
        }
        if (effectBonus != 0.0F) {
            event.setAmount(Math.max(0.0F, event.getAmount() + effectBonus));
        }
        if (arrow.getPersistentData().getBoolean(AIR_CRIT_KEY)) {
            event.setAmount(event.getAmount() * (float) AIR_CRIT_MULTIPLIER);
        }
    }

    /** 状态效果让攻击力（从基础值算起）变化了多少，按原版属性的三种运算方式计算。 */
    private static float effectAttackBonus(LivingEntity entity) {
        AttributeInstance attackDamage = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackDamage == null || entity.getActiveEffects().isEmpty()) {
            return 0.0F;
        }
        double[] sums = {0.0D, 0.0D, 1.0D}; // 加值、乘基础值、乘总值
        for (MobEffectInstance effect : entity.getActiveEffects()) {
            effect.getEffect().value().createModifiers(effect.getAmplifier(), (attribute, modifier) -> {
                // 只算真的挂在实体身上的修饰符。
                if (attribute.value() != Attributes.ATTACK_DAMAGE.value() || attackDamage.getModifier(modifier.id()) == null) {
                    return;
                }
                if (modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                    sums[0] += modifier.amount();
                } else if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                    sums[1] += modifier.amount();
                } else {
                    sums[2] *= 1.0D + modifier.amount();
                }
            });
        }
        double base = attackDamage.getBaseValue();
        double added = base + sums[0];
        double result = (added + added * sums[1]) * sums[2];
        return (float) (result - base);
    }

    /** 三叉戟命中后同一刻打到同一目标的闪电：按力量、攻击力百分比加成和镀金倍率放大。 */
    private static void scaleChanneledBolt(LivingIncomingDamageEvent event) {
        TridentHit hit = LAST_TRIDENT_HIT.get();
        if (hit == null) {
            return;
        }
        if (hit.targetId() != event.getEntity().getId()
                || hit.gameTime() != event.getEntity().level().getGameTime()) {
            if (hit.gameTime() != event.getEntity().level().getGameTime()) {
                LAST_TRIDENT_HIT.remove();
            }
            return;
        }
        LAST_TRIDENT_HIT.remove();
        float multiplier = Math.max(0.0F, (THROWN_TRIDENT_DAMAGE + hit.effectBonus()) / THROWN_TRIDENT_DAMAGE);
        ItemStack weapon = hit.weapon();
        if (!weapon.isEmpty()) {
            multiplier *= attackPercentMultiplier(weapon);
            if (GildingUtil.isEligible(weapon)) {
                multiplier *= (float) GildingUtil.gildingDamageMultiplier(GildingUtil.getLevel(weapon));
            }
        }
        if (multiplier != 1.0F) {
            event.setAmount(event.getAmount() * multiplier);
        }
    }

    /** 武器自身攻击力上的百分比加成（例如古金极锻的攻击力词条）。 */
    private static float attackPercentMultiplier(ItemStack weapon) {
        double[] parts = {0.0D, 1.0D}; // 乘基础值之和、乘总值之积
        weapon.getAttributeModifiers().forEach(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.value() != Attributes.ATTACK_DAMAGE.value()) {
                return;
            }
            if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                parts[0] += modifier.amount();
            } else if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                parts[1] *= 1.0D + modifier.amount();
            }
        });
        return (float) ((1.0D + parts[0]) * parts[1]);
    }
}
