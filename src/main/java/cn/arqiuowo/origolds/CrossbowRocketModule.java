package cn.arqiuowo.origolds;

import cn.arqiuowo.origolds.mixin.FireworkRocketAccessor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 玩家用弩（任何 {@link CrossbowItem}，含附属模组的钩爪弩炮）射出的烟花火箭：
 * <ul>
 *   <li>伤害按弩的面板算：提示框里的「射弹伤害」{@link GildingUtil#CROSSBOW_PROJECTILE_DAMAGE}，
 *       镀金按镀金倍率折算；发射瞬间人在空中时算远程暴击（×{@link RangedCriticalModule#AIR_CRIT_MULTIPLIER}）。
 *       烟花自己的爆炸伤害不再使用；</li>
 *   <li>飞行速度按烟花的飞行时间：1 / 2 / 3 分别为每秒 32 / 40 / 48 格；</li>
 *   <li>被直接命中的生物吃满伤害。没有烟火之星时只伤一个目标：直接命中的生物，撞到方块时则是
 *       5 格内最近的一个；带烟火之星时另对 5 格内其他生物造成溅射（随距离衰减，不伤发射者）；</li>
 *   <li>烟火之星超过 1 个时，每多 1 个，对每个受伤的目标追加一次 {@value #EXTRA_STAR_HIT} 倍伤害。
 *       追加伤害无视无敌帧、不击退；这一发是多重射击里后来命中同一目标的，追加伤害也减半（{@link HitCooldowns#bonusHit}）；</li>
 *   <li>爆炸特效的火花消散速度为普通烟花的 4 倍（{@link FireworkFade}）；</li>
 *   <li>不再按飞行时间爆炸：只在撞到会挡住它的方块或可攻击的生物时爆炸，
 *       穿过其他实体；飞出 128 格还没撞到东西就熄灭消失。</li>
 * </ul>
 *
 * <p>数据写在烟花持久化数据的 {@value #TAG} 复合标签里，存档重进后仍然有效；附属模组也通过它对接：</p>
 * <ul>
 *   <li>本模组发射时写 {@code Damage}（面板伤害，含镀金、不含暴击）、{@code AirCrit}、{@code X/Y/Z}（发射点）；</li>
 *   <li>附属模组可追加 {@code DamageMultiplier}（默认 1）、{@code CritBonus}（默认 0），爆炸时才读取：
 *       最终伤害 = Damage × DamageMultiplier × (AirCrit ? 1.5 + CritBonus : 1)；</li>
 *   <li>爆炸时、移除前写 {@code Exploded}：{@code X/Y/Z}、{@code HitBlock}，命中生物时还有 {@code Target}（UUID）。
 *       飞满 128 格熄灭的不写。</li>
 * </ul>
 */
public final class CrossbowRocketModule {
    public static final String TAG = "origolds_crossbow_rocket";
    private static final double MAX_DISTANCE = 128.0D;
    private static final double SPLASH_RADIUS = 5.0D;
    private static final float EXTRA_STAR_HIT = 0.05F;

    private CrossbowRocketModule() {
    }

    /** 本模组接管的弩射烟花：伤害里已经含镀金，伤害结算时不要再乘一次。 */
    public static boolean isCrossbowRocket(Entity entity) {
        return entity instanceof FireworkRocketEntity && entity.getPersistentData().contains(TAG);
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof FireworkRocketEntity rocket)) {
            return;
        }
        if (rocket.getPersistentData().contains(TAG) || !rocket.isShotAtAngle()
                || ((FireworkRocketAccessor) rocket).origolds$getLife() != 0
                || !(rocket.getOwner() instanceof Player player)) {
            return;
        }
        ItemStack weapon = player.getMainHandItem().getItem() instanceof CrossbowItem
                ? player.getMainHandItem() : player.getOffhandItem();
        if (!(weapon.getItem() instanceof CrossbowItem)) {
            return;
        }
        double damage = GildingUtil.CROSSBOW_PROJECTILE_DAMAGE;
        int level = GildingUtil.getLevel(weapon);
        if (level > 0 && GildingUtil.isEligible(weapon)) {
            damage = GildingUtil.scaledAttackDamage(damage, level);
        }
        CompoundTag data = new CompoundTag();
        data.putFloat("Damage", (float) damage);
        // 远程暴击与箭矢同一判定：发射瞬间离地、非骑乘、不在水中、不在攀爬。
        data.putBoolean("AirCrit", !player.onGround() && !player.isPassenger()
                && !player.isInWater() && !player.onClimbable());
        data.putDouble("X", rocket.getX());
        data.putDouble("Y", rocket.getY());
        data.putDouble("Z", rocket.getZ());
        rocket.getPersistentData().put(TAG, data);
        ((FireworkRocketAccessor) rocket).origolds$setLifetime(Integer.MAX_VALUE);
        // 飞行时间 1 / 2 / 3 → 每秒 32 / 40 / 48 格（原版弩射烟花固定每秒 32 格）。
        Fireworks fireworks = rocket.getItem().get(DataComponents.FIREWORKS);
        int flight = Mth.clamp(fireworks == null ? 1 : fireworks.flightDuration(), 1, 3);
        Vec3 motion = rocket.getDeltaMovement();
        if (motion.lengthSqr() > 1.0E-7D) {
            rocket.setDeltaMovement(motion.normalize().scale((32.0D + 8.0D * (flight - 1)) / 20.0D));
        }
    }

    private static CompoundTag data(Entity entity) {
        return isCrossbowRocket(entity) ? entity.getPersistentData().getCompoundOrEmpty(TAG) : null;
    }

    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof FireworkRocketEntity rocket) || !rocket.isAlive()
                || !(rocket.level() instanceof ServerLevel level)) {
            return;
        }
        CompoundTag data = data(rocket);
        if (data == null) {
            return;
        }
        Vec3 start = new Vec3(data.getDoubleOr("X", rocket.getX()), data.getDoubleOr("Y", rocket.getY()), data.getDoubleOr("Z", rocket.getZ()));
        if (rocket.position().distanceToSqr(start) > MAX_DISTANCE * MAX_DISTANCE) {
            level.sendParticles(ParticleTypes.SMOKE, rocket.getX(), rocket.getY(), rocket.getZ(), 8, 0.1, 0.1, 0.1, 0.02);
            level.playSound(null, rocket.getX(), rocket.getY(), rocket.getZ(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.NEUTRAL, 0.5F, 1.6F);
            rocket.discard();
        }
    }

    public static void onImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof FireworkRocketEntity rocket)
                || !(rocket.level() instanceof ServerLevel level)) {
            return;
        }
        CompoundTag data = data(rocket);
        if (data == null) {
            return;
        }
        HitResult hit = event.getRayTraceResult();
        Entity direct = null;
        if (hit instanceof EntityHitResult entityHit) {
            direct = entityHit.getEntity();
            Entity body = direct instanceof PartEntity<?> part ? part.getParent() : direct;
            if (!(body instanceof LivingEntity living) || !living.isAttackable() || !living.isAlive()) {
                // 不是可攻击的生物（掉落物、矿车等）：穿过去
                event.setCanceled(true);
                return;
            }
        } else if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        event.setCanceled(true);
        explode(level, rocket, data, direct, hit.getLocation());
    }

    private static void explode(ServerLevel level, FireworkRocketEntity rocket, CompoundTag data, Entity direct, Vec3 at) {
        // 附属模组在发射后追加的倍率，到爆炸时才读。
        float damage = data.getFloatOr("Damage", (float) GildingUtil.CROSSBOW_PROJECTILE_DAMAGE) * data.getFloatOr("DamageMultiplier", 1.0F);
        if (data.getBooleanOr("AirCrit", false)) {
            damage *= (float) RangedCriticalModule.AIR_CRIT_MULTIPLIER + data.getFloatOr("CritBonus", 0.0F);
        }
        level.broadcastEntityEvent(rocket, FireworkFade.EXPLODE_EVENT);
        rocket.gameEvent(GameEvent.EXPLODE, rocket.getOwner());
        Entity owner = rocket.getOwner();
        DamageSource source = rocket.damageSources().fireworks(rocket, owner);
        Entity directBody = direct instanceof PartEntity<?> part ? part.getParent() : direct;
        Fireworks fireworks = rocket.getItem().get(DataComponents.FIREWORKS);
        int stars = fireworks == null ? 0 : fireworks.explosions().size();
        int extraHits = Math.max(0, stars - 1);
        if (direct != null) {
            hit(level, rocket, direct, directBody, source, damage, extraHits);
        }
        if (stars > 0 || direct == null) {
            // 有烟火之星：范围内每个生物；没有：撞到方块时只伤最近的一个。
            Vec3 center = rocket.position();
            LivingEntity nearest = null;
            double nearestDistance = Double.MAX_VALUE;
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                    rocket.getBoundingBox().inflate(SPLASH_RADIUS))) {
                double distance = rocket.distanceToSqr(target);
                if (target == directBody || target == owner || !target.isAlive() || distance > SPLASH_RADIUS * SPLASH_RADIUS
                        || (stars == 0 && distance >= nearestDistance)) {
                    continue;
                }
                boolean visible = false;
                for (int step = 0; step < 2 && !visible; step++) {
                    Vec3 to = new Vec3(target.getX(), target.getY(0.5 * step), target.getZ());
                    visible = level.clip(new ClipContext(center, to, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, rocket)).getType() == HitResult.Type.MISS;
                }
                if (!visible) {
                    continue;
                }
                if (stars == 0) {
                    nearest = target;
                    nearestDistance = distance;
                } else {
                    hit(level, rocket, target, target, source, splash(damage, rocket, target), extraHits);
                }
            }
            if (nearest != null) {
                hit(level, rocket, nearest, nearest, source, splash(damage, rocket, nearest), 0);
            }
        }
        // 给附属模组（钩爪弩炮）用：爆炸位置和主目标。
        Vec3 position = direct == null ? at : rocket.position();
        CompoundTag exploded = new CompoundTag();
        exploded.putDouble("X", position.x);
        exploded.putDouble("Y", position.y);
        exploded.putDouble("Z", position.z);
        exploded.putBoolean("HitBlock", direct == null);
        if (directBody instanceof LivingEntity living) {
            exploded.store("Target", net.minecraft.core.UUIDUtil.CODEC, living.getUUID());
        }
        data.put("Exploded", exploded);
        rocket.getPersistentData().put(TAG, data);
        rocket.discard();
    }

    private static float splash(float damage, FireworkRocketEntity rocket, LivingEntity target) {
        return damage * (float) Math.sqrt(Math.max(0.0D, SPLASH_RADIUS - rocket.distanceTo(target)) / SPLASH_RADIUS);
    }

    /** 一次命中，加上多出来的烟火之星的追加伤害（不击退）。 */
    private static void hit(ServerLevel level, FireworkRocketEntity rocket, Entity target, Entity body, DamageSource source,
            float damage, int extraHits) {
        boolean halve = body instanceof LivingEntity living && HitCooldowns.isVolleyRepeat(living, rocket);
        if (!target.hurtServer(level, source, damage) || extraHits <= 0) {
            return;
        }
        Vec3 motion = body.getDeltaMovement();
        float extra = damage * EXTRA_STAR_HIT;
        for (int i = 0; i < extraHits && body.isAlive(); i++) {
            HitCooldowns.bonusHit(halve, () -> target.hurtServer(level, source, extra));
        }
        body.setDeltaMovement(motion);
    }
}
