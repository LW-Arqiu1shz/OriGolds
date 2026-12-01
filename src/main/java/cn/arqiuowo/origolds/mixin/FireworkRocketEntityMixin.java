package cn.arqiuowo.origolds.mixin;

import cn.arqiuowo.origolds.FireworkFade;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 弩射烟花的爆炸事件：按原版 17 播放，期间标记为快速消散。 */
@Mixin(FireworkRocketEntity.class)
public abstract class FireworkRocketEntityMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
    private void origolds$fastExplosion(byte id, CallbackInfo ci) {
        if (id != FireworkFade.EXPLODE_EVENT) {
            return;
        }
        ci.cancel();
        FireworkFade.creating = true;
        try {
            ((FireworkRocketEntity) (Object) this).handleEntityEvent((byte) 17);
        } finally {
            FireworkFade.creating = false;
        }
    }
}
