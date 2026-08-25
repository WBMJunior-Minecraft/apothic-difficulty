package io.github.wbmjunior.apothicdifficulty.diagnostic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Records how a hit on a player was actually built, so that a surprising death can be
 * read off rather than reconstructed.
 *
 * <p>The reason this exists: in a pack this size a mob's {@code attack_damage} attribute
 * is only the first term. Other mods multiply the incoming figure before mitigation is
 * ever computed, and nothing in the vanilla tooling shows that step. Comparing
 * {@link LivingIncomingDamageEvent#getOriginalAmount()} (what the attack started as)
 * against {@link LivingIncomingDamageEvent#getAmount()} read at the very end of the
 * listener chain isolates exactly how much other mods inflated it, and separates that
 * from our own scaling, which lands earlier as an attribute modifier.
 *
 * <p>Nothing is written to the log. Hits are kept in a short in-memory ring per player
 * and printed only when asked for, so this costs a few floats per hit and no disk churn.
 */
public final class DamageProbe {

    /** Enough to cover the burst that killed you without holding a session's worth. */
    private static final int KEEP = 8;

    public record Hit(
            String attacker,
            String damageType,
            float raw,
            float afterOtherMods,
            float finalDamage,
            float armor,
            float enchantments,
            float mobEffects,
            float absorption,
            float innateResistance,
            float healthBefore,
            float healthAfter) {

        /** How much the incoming figure was multiplied before any mitigation applied. */
        public float inflation() {
            return raw <= 0.0F ? 1.0F : afterOtherMods / raw;
        }
    }

    private static final Map<UUID, Deque<Hit>> HISTORY = new HashMap<>();
    /** raw, afterOtherMods, healthBefore — carried from the incoming event to the post event. */
    private static final Map<UUID, float[]> PENDING = new HashMap<>();

    /**
     * Registered at the lowest priority so every other mod's incoming listener has already
     * run; {@code getAmount()} here is the figure mitigation will actually be applied to.
     */
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        PENDING.put(player.getUUID(), new float[] {
                event.getOriginalAmount(), event.getAmount(), player.getHealth() });
    }

    public static void onPost(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;

        float[] pending = PENDING.remove(player.getUUID());
        // A hit can reach the post event without our incoming listener having seen it if
        // another mod cancelled and re-fired it; fall back to what the post event knows.
        float raw = pending != null ? pending[0] : event.getOriginalDamage();
        float afterMods = pending != null ? pending[1] : event.getOriginalDamage();
        float before = pending != null ? pending[2] : player.getHealth() + event.getNewDamage();

        Entity source = event.getSource().getEntity();
        String attacker = source == null
                ? "(no entity)"
                : source.getName().getString() + " [" + source.getType().builtInRegistryHolder().key().location() + "]";

        Hit hit = new Hit(
                attacker,
                event.getSource().typeHolder().getRegisteredName(),
                raw,
                afterMods,
                event.getNewDamage(),
                event.getReduction(Reduction.ARMOR),
                event.getReduction(Reduction.ENCHANTMENTS),
                event.getReduction(Reduction.MOB_EFFECTS),
                event.getReduction(Reduction.ABSORPTION),
                event.getReduction(Reduction.INNATE_RESISTANCE),
                before,
                player.getHealth());

        Deque<Hit> ring = HISTORY.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
        ring.addFirst(hit);
        while (ring.size() > KEEP) ring.removeLast();
    }

    /** Most recent first. */
    public static List<Hit> recent(UUID player) {
        Deque<Hit> ring = HISTORY.get(player);
        return ring == null ? List.of() : new ArrayList<>(ring);
    }

    /** Dropped on logout so a long-running server does not accumulate dead players. */
    public static void forget(UUID player) {
        HISTORY.remove(player);
        PENDING.remove(player);
    }

    private DamageProbe() {}
}
