package cn.arqiuowo.origolds.mixin.client;

import cn.arqiuowo.origolds.FireworkFade;
import net.minecraft.client.particle.FireworkParticles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 弩射烟花的爆炸：更新时打开 {@link FireworkFade#ticking}，让这次生成的火花快速消散。 */
@Mixin(FireworkParticles.Starter.class)
public abstract class FireworkStarterMixin {
    @Unique
    private boolean origolds$fast;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void origolds$markFast(CallbackInfo ci) {
        this.origolds$fast = FireworkFade.creating;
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
