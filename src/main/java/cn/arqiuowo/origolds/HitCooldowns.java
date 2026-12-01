package cn.arqiuowo.origolds;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 独立无敌帧与多重射击。
 * <ul>
 *   <li>原版受伤后的 0.5 秒无敌帧是所有伤害共用的。这里改成按「伤害类型 + 造成伤害的玩家」分开：
 *       不同玩家、不同类型（普攻、箭、着火、岩浆……）的伤害互不吞掉；同一玩家的同类伤害仍按原版规则。
 *       非玩家来源（生物、环境）的同类伤害照旧共用。</li>
 *   <li>多重射击（一次射出多发）的每发射弹都带同一个齐射编号 {@value #VOLLEY_KEY}。
 *       同一次齐射的射弹（含弩射烟花的爆炸）可以无视无敌帧连续命中同一目标，
 *       但目标已被这次齐射命中过时，后来的伤害 ×{@value #VOLLEY_REPEAT_MULTIPLIER}，也不刷新无敌帧。</li>
 *   <li>追加伤害（{@link #bonusHit}，例如弩射烟花多出来的烟火之星）同样无视无敌帧、不刷新无敌帧；
 *       是否减半跟着造成它的那一发射弹：那一发是齐射里后来命中的，追加伤害也减半。</li>
 * </ul>
 *
 * <p>实现：实体字段里只放「当前占用者」那一类的无敌帧，其它类各自记在 {@link State} 里；
 * 只有原版会挡住这次伤害、而挡住它的是别的类时，才临时换成这一类自己的无敌帧来判定。
 * 其它模组「先清零无敌帧再造成伤害」的写法照常生效。</p>
 */
public final class HitCooldowns {
    public static final String VOLLEY_KEY = "origolds_volley";
    private static final long VOLLEY_MEMORY_TICKS = 100L;
    private static final float VOLLEY_REPEAT_MULTIPLIER = 0.5F;
    /** 原版：无敌帧剩余超过 10 刻才会挡伤害。 */
    private static final int COOLDOWN_BLOCK_THRESHOLD = 10;
    private static final ThreadLocal<Long> SHOOTING_VOLLEY = new ThreadLocal<>();
    /** 下一次伤害是追加伤害；值表示是否减半。 */
    private static final ThreadLocal<Boolean> BONUS_HIT = new ThreadLocal<>();
    private static final ThreadLocal<ArrayDeque<Frame>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);

    private HitCooldowns() {
    }

    /** 由 LivingEntity 的 mixin 实现。 */
    public interface Access {
        int origolds$getCooldown();

        void origolds$setCooldown(int ticks);

        float origolds$getLastHurt();

        void origolds$setLastHurt(float amount);

        State origolds$hitState();
    }

    public static final class State {
        /** 实体字段里那份无敌帧属于哪一类；null 表示不知道（按原版处理）。 */
        private String owner;
        private final Map<String, Bucket> buckets = new HashMap<>();
        private final Map<Long, Long> volleys = new HashMap<>();
    }

    private static final class Bucket {
        private long expiresAt;
        private float lastHurt;
    }

    private static final class Frame {
        private final LivingEntity entity;
        private boolean active;
        private long now;
        private String key;
        private int before;
        private float beforeLastHurt;
        private String beforeOwner;
        private int loaded;
        private float loadedLastHurt;
        private boolean intervened;
        private boolean repeat;
        private boolean halve;
        private long volley;

        private Frame(LivingEntity entity) {
            this.entity = entity;
        }
    }

    private static String keyOf(DamageSource source) {
        String type = source.typeHolder().getRegisteredName();
        return source.getEntity() instanceof Player player ? type + "|" + player.getUUID() : type;
    }

    public static void onHurtHead(LivingEntity self, DamageSource source) {
        ArrayDeque<Frame> frames = FRAMES.get();
        if (frames.size() > 64) {
            frames.clear();
        }
        Frame frame = new Frame(self);
        frames.push(frame);
        if (!(self.level() instanceof ServerLevel level) || !(self instanceof Access access)) {
            return;
        }
        State state = access.origolds$hitState();
        long now = level.getGameTime();
        frame.active = true;
        frame.now = now;
        frame.key = keyOf(source);
        frame.before = access.origolds$getCooldown();
        frame.beforeLastHurt = access.origolds$getLastHurt();
        frame.beforeOwner = state.owner;
        state.buckets.values().removeIf(bucket -> bucket.expiresAt <= now);
        state.volleys.values().removeIf(expiresAt -> expiresAt <= now);

        Entity direct = source.getDirectEntity();
        frame.volley = volleyOf(direct);
        Boolean bonusHalve = BONUS_HIT.get();
        if (bonusHalve != null) {
            // 追加伤害：无视无敌帧，按造成它的射弹决定是否减半，结束后把无敌帧原样放回。
            BONUS_HIT.remove();
            frame.repeat = true;
            frame.halve = bonusHalve;
            access.origolds$setCooldown(0);
        } else if (frame.volley != 0L && state.volleys.containsKey(frame.volley)) {
            // 同一次齐射的后续命中：无视无敌帧，伤害减半（见 onIncomingDamage），结束后把无敌帧原样放回。
            frame.repeat = true;
            frame.halve = true;
            access.origolds$setCooldown(0);
        } else if (frame.before > COOLDOWN_BLOCK_THRESHOLD && state.owner != null && !state.owner.equals(frame.key)) {
            // 挡住这次伤害的是别的类：换成这一类自己的无敌帧来判定。
            frame.intervened = true;
            Bucket own = state.buckets.get(frame.key);
            if (own != null) {
                access.origolds$setCooldown((int) Math.min(Integer.MAX_VALUE, own.expiresAt - now));
                access.origolds$setLastHurt(own.lastHurt);
            } else {
                access.origolds$setCooldown(0);
            }
        }
        frame.loaded = access.origolds$getCooldown();
        frame.loadedLastHurt = access.origolds$getLastHurt();
    }

    public static void onHurtReturn(LivingEntity self, boolean success) {
        ArrayDeque<Frame> frames = FRAMES.get();
        Frame frame = null;
        while (!frames.isEmpty()) {
            Frame top = frames.pop();
            if (top.entity == self) {
                frame = top;
                break;
            }
        }
        if (frame == null || !frame.active || !(self instanceof Access access)) {
            return;
        }
        State state = access.origolds$hitState();
        if (success && frame.volley != 0L) {
            state.volleys.put(frame.volley, frame.now + VOLLEY_MEMORY_TICKS);
        }
        if (frame.repeat) {
            restore(access, state, frame);
            return;
        }
        boolean changed = access.origolds$getCooldown() != frame.loaded
                || access.origolds$getLastHurt() != frame.loadedLastHurt;
        if (!changed) {
            if (frame.intervened) {
                restore(access, state, frame);
            }
            return;
        }
        // 这一类刷新了无敌帧：记下来，并成为实体字段的占用者。
        Bucket bucket = state.buckets.computeIfAbsent(frame.key, key -> new Bucket());
        bucket.expiresAt = frame.now + access.origolds$getCooldown();
        bucket.lastHurt = access.origolds$getLastHurt();
        state.owner = frame.key;
    }

    private static void restore(Access access, State state, Frame frame) {
        access.origolds$setCooldown(frame.before);
        access.origolds$setLastHurt(frame.beforeLastHurt);
        state.owner = frame.beforeOwner;
    }

    /** 最后一步：同一次齐射的后续命中伤害减半。 */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        Frame top = FRAMES.get().peek();
        if (top != null && top.halve && top.entity == event.getEntity()) {
            event.setAmount(event.getAmount() * VOLLEY_REPEAT_MULTIPLIER);
        }
    }

    private static long volleyOf(Entity direct) {
        return direct == null ? 0L : direct.getPersistentData().getLongOr(VOLLEY_KEY, 0L);
    }

    /** 这一发射弹打到 target 会不会算齐射里的后续命中（伤害减半）。要在造成伤害之前问。 */
    public static boolean isVolleyRepeat(LivingEntity target, Entity direct) {
        long volley = volleyOf(direct);
        if (volley == 0L || !(target instanceof Access access) || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        Long expiresAt = access.origolds$hitState().volleys.get(volley);
        return expiresAt != null && expiresAt > level.getGameTime();
    }

    /** 在 hit 里造成的下一次伤害算作追加伤害：无视无敌帧、不刷新无敌帧，halve 时伤害减半。 */
    public static boolean bonusHit(boolean halve, java.util.function.BooleanSupplier hit) {
        BONUS_HIT.set(halve);
        try {
            return hit.getAsBoolean();
        } finally {
            BONUS_HIT.remove();
        }
    }

    /** ProjectileWeaponItem.shoot 开头调用：一次射出多发时开一个齐射编号。 */
    public static void beginVolley(int projectileCount) {
        if (projectileCount > 1) {
            long id;
            do {
                id = ThreadLocalRandom.current().nextLong();
            } while (id == 0L);
            SHOOTING_VOLLEY.set(id);
        } else {
            SHOOTING_VOLLEY.remove();
        }
    }

    public static void endVolley() {
        SHOOTING_VOLLEY.remove();
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        Long volley = SHOOTING_VOLLEY.get();
        if (volley != null && !event.getLevel().isClientSide() && event.getEntity() instanceof Projectile projectile) {
            projectile.getPersistentData().putLong(VOLLEY_KEY, volley);
        }
    }
}
