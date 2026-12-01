package cn.arqiuowo.origolds.mixin;

import cn.arqiuowo.origolds.SpearChargeDamage;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.KineticWeapon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 长矛冲锋伤害：力量、虚弱、附魔随冲锋一起放大（所有长矛，玩家和生物都算），见 {@link SpearChargeDamage}。 */
@Mixin(KineticWeapon.class)
public abstract class SpearChargeMixin {
    @WrapOperation(method = "damageEntities",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;stabAttack(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/Entity;FZZZ)Z"))
    private boolean origolds$chargeWithEffects(LivingEntity attacker, EquipmentSlot slot, Entity target,
            float damage, boolean dealsDamage, boolean dealsKnockback, boolean dismounts,
            Operation<Boolean> original) {
        float adjusted = SpearChargeDamage.chargeDamage(attacker, slot, target, damage);
        return original.call(attacker, slot, target, adjusted, dealsDamage && adjusted > 0.0F,
                dealsKnockback, dismounts);
    }
}
