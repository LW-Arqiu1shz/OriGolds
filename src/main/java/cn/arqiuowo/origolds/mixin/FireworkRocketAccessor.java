package cn.arqiuowo.origolds.mixin;

import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 弩射出的烟花不按飞行时间爆炸：需要读 life、改 lifetime。 */
@Mixin(FireworkRocketEntity.class)
public interface FireworkRocketAccessor {
    @Accessor("life")
    int origolds$getLife();

    @Accessor("lifetime")
    void origolds$setLifetime(int lifetime);
}
