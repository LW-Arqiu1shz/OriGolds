package cn.arqiuowo.origolds.mixin;

import cn.arqiuowo.origolds.HitCooldowns;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 多重射击：箭矢间隔角度减半（10° → 5°），同一次射出的射弹带齐射编号，只按第一发扣耐久。 */
@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileWeaponItemMixin {
    @ModifyExpressionValue(method = "shoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processProjectileSpread(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;F)F"))
    private float origolds$halveSpread(float spread) {
        return spread * 0.5F;
    }

    @Inject(method = "shoot", at = @At("HEAD"))
    private void origolds$beginVolley(ServerLevel level, LivingEntity shooter, InteractionHand hand, ItemStack weapon,
            List<ItemStack> projectiles, float power, float uncertainty, boolean isCrit, @Nullable LivingEntity target,
            CallbackInfo ci) {
        HitCooldowns.beginVolley(projectiles.size());
        ORIGOLDS$PAID.set(false);
    }

    private static final ThreadLocal<Boolean> ORIGOLDS$PAID = ThreadLocal.withInitial(() -> false);

    @ModifyExpressionValue(method = "shoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ProjectileWeaponItem;getDurabilityUse(Lnet/minecraft/world/item/ItemStack;)I"))
    private int origolds$payOnce(int cost) {
        if (ORIGOLDS$PAID.get()) return 0;
        ORIGOLDS$PAID.set(true);
        return cost;
    }

    @Inject(method = "shoot", at = @At("RETURN"))
    private void origolds$endVolley(CallbackInfo ci) {
        HitCooldowns.endVolley();
    }
}
