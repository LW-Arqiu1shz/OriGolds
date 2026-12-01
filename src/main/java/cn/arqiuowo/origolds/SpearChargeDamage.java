package cn.arqiuowo.origolds;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * 长矛冲锋伤害：力量、虚弱、附魔都当作「攻击力」的一部分，随冲锋一起放大。
 *
 * <p>原版冲锋伤害 = 攻击力<b>基础值</b> + 冲锋速度加成（见 {@code KineticWeapon#damageEntities}），
 * 附魔加成在这之后平直加上，力量、虚弱完全不算。本模组改成：</p>
 *
 * <pre>冲锋伤害 = 原版冲锋伤害（不含附魔） × (武器攻击力 + 状态效果加成 + 附魔加成) ÷ 武器攻击力</pre>
 *
 * <p>没有力量、附魔时和原版一样。最后照常再乘镀金倍率（见 {@code OrigoldsEvents#onLivingDamagePre}）。</p>
 */
public final class SpearChargeDamage {
    private SpearChargeDamage() {
    }

    /** 实体当前是否正在用长矛冲锋（举着带冲锋组件的物品）。 */
    public static boolean isCharging(LivingEntity entity) {
        return entity.isUsingItem() && entity.getUseItem().has(DataComponents.KINETIC_WEAPON);
    }

    /**
     * 算出要交给 {@code stabAttack} 的伤害。原版 {@code stabAttack} 之后还会自己加一次附魔加成，
     * 所以这里返回的是「目标总伤害 - 附魔加成」。返回值小于等于 0 表示这一下不该造成伤害。
     */
    public static float chargeDamage(LivingEntity attacker, EquipmentSlot slot, Entity target, float chargeDamage) {
        if (!(attacker.level() instanceof ServerLevel serverLevel)) {
            return chargeDamage;
        }
        float effectBonus = effectAttackBonus(attacker);
        ItemStack weapon = attacker.getItemBySlot(slot);
        DamageSource source = weapon.getDamageSource(attacker, () -> attacker instanceof Player player
                ? attacker.damageSources().playerAttack(player)
                : attacker.damageSources().mobAttack(attacker));
        float enchantBonus = EnchantmentHelper.modifyDamage(serverLevel, weapon, target, source, chargeDamage) - chargeDamage;

        // 武器攻击力（不含状态效果）：玩家空手是 1，拿着长矛是 1 + 长矛的攻击力加成。
        float weaponAttack = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE) - effectBonus;
        float total = weaponAttack > 0.0F
                ? chargeDamage * (weaponAttack + effectBonus + enchantBonus) / weaponAttack
                : chargeDamage + effectBonus + enchantBonus;
        return total <= 0.0F ? 0.0F : total - enchantBonus;
    }

    /** 状态效果让攻击力（从基础值算起）变化了多少，按原版属性的三种运算方式计算。 */
    static float effectAttackBonus(LivingEntity entity) {
        AttributeInstance attackDamage = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackDamage == null || entity.getActiveEffects().isEmpty()) {
            return 0.0F;
        }
        double[] sums = {0.0D, 0.0D, 1.0D}; // 加值、乘基础值、乘总值
        for (MobEffectInstance effect : entity.getActiveEffects()) {
            effect.getEffect().value().createModifiers(effect.getAmplifier(), (attribute, modifier) -> {
                // 只算真的挂在实体身上的修饰符，避免把已被移除或被别的模组替换掉的算进去。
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
}
