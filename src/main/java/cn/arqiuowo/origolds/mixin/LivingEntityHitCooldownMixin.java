package cn.arqiuowo.origolds.mixin;

import cn.arqiuowo.origolds.HitCooldowns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 独立无敌帧：受伤前后交给 {@link HitCooldowns}。 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHitCooldownMixin implements HitCooldowns.Access {
    @Shadow
    protected float lastHurt;

    @Unique
    private HitCooldowns.State origolds$hitState;

    @Inject(method = "hurtServer", at = @At("HEAD"))
    private void origolds$hurtHead(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        HitCooldowns.onHurtHead((LivingEntity) (Object) this, source);
    }

    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void origolds$hurtReturn(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        HitCooldowns.onHurtReturn((LivingEntity) (Object) this, cir.getReturnValueZ());
    }

    @Override
    public int origolds$getCooldown() {
        return ((LivingEntity) (Object) this).damageCooldownTime;
    }

    @Override
    public void origolds$setCooldown(int ticks) {
        ((LivingEntity) (Object) this).damageCooldownTime = ticks;
    }

    @Override
    public float origolds$getLastHurt() {
        return this.lastHurt;
    }

    @Override
    public void origolds$setLastHurt(float amount) {
        this.lastHurt = amount;
    }

    @Override
    public HitCooldowns.State origolds$hitState() {
        if (this.origolds$hitState == null) {
            this.origolds$hitState = new HitCooldowns.State();
        }
        return this.origolds$hitState;
    }
}
