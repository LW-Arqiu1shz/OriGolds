package cn.arqiuowo.origolds.mixin.client;

import cn.arqiuowo.origolds.FireworkFade;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 弩射烟花的火花：寿命除以 {@link FireworkFade#SPEED}；它生成的拖尾火花也一样。 */
@Mixin(targets = "net.minecraft.client.particle.FireworkParticles$SparkParticle")
public abstract class FireworkSparkMixin {
    @Unique
    private boolean origolds$fast;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void origolds$shorten(CallbackInfo ci) {
        if (FireworkFade.ticking) {
            this.origolds$fast = true;
            Particle self = (Particle) (Object) this;
            self.setLifetime(Math.max(1, self.getLifetime() / FireworkFade.SPEED));
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void origolds$tickHead(CallbackInfo ci) {
        FireworkFade.ticking = this.origolds$fast;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void origolds$tickReturn(CallbackInfo ci) {
        FireworkFade.ticking = false;
    }
}
