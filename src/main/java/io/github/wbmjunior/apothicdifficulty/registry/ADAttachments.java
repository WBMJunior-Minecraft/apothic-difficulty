package io.github.wbmjunior.apothicdifficulty.registry;

import java.util.Map;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.power.PlayerPower;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Data attached to players and mobs. */
public final class ADAttachments {

    public static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ApothicDifficulty.MOD_ID);

    /**
     * Persistent per-player accumulator referenced by expressions as {@code accrued}.
     *
     * <p>Copied on death: it represents time invested in the world, which dying does not
     * undo. Without this a death silently resets the value, and on a server where deaths are
     * routine it would never accumulate at all.
     */
    public static final Supplier<AttachmentType<Double>> ACCRUED_TYPE = TYPES.register(
            "accrued", () -> AttachmentType.builder(() -> 0.0)
                    .serialize(Codec.DOUBLE)
                    .copyOnDeath()
                    .build());

    /** Transient cache of a player's derived scores; never saved. */
    public static final Supplier<AttachmentType<PlayerPower.Snapshot>> POWER_CACHE_TYPE = TYPES.register(
            "power_cache", () -> AttachmentType.<PlayerPower.Snapshot>builder(() -> null).build());

    /**
     * How many of each refinement a player has taken, keyed by item id.
     *
     * <p>This is the record of the permanent track, and it is the only record: the attribute
     * modifiers themselves are rebuilt from these numbers whenever a player loads or
     * respawns. Copied on death for the same reason the accumulator is — hearts already
     * spent are not refunded, and dying should not undo them either.
     */
    public static final Supplier<AttachmentType<Map<String, Integer>>> REFINEMENTS_TYPE = TYPES.register(
            "refinements", () -> AttachmentType.<Map<String, Integer>>builder(Map::of)
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.INT), map -> !map.isEmpty())
                    .copyOnDeath()
                    .build());

    /** Difficulty a mob was scaled at; saved so reloaded mobs are not scaled twice. */
    public static final Supplier<AttachmentType<Double>> MOB_LEVEL_TYPE = TYPES.register(
            "mob_level", () -> AttachmentType.builder(() -> Double.NaN).serialize(Codec.DOUBLE).build());

    /** The tier a mob was scaled as; kept for commands and debugging. */
    public static final Supplier<AttachmentType<String>> MOB_TIER_TYPE = TYPES.register(
            "mob_tier", () -> AttachmentType.builder(() -> "common").serialize(Codec.STRING).build());

    /**
     * The scaling generation a mob was last scaled under.
     *
     * <p>Mobs are scaled once and then left alone, which is cheap but means a mob outlives
     * the settings that shaped it — a tuning change or a bug fix reaches new spawns only,
     * while everything already in the world keeps whatever it was given. Stamping the
     * generation lets a config bump invalidate the old population instead of stranding it.
     */
    public static final Supplier<AttachmentType<Integer>> MOB_GENERATION_TYPE = TYPES.register(
            "mob_generation", () -> AttachmentType.builder(() -> -1).serialize(Codec.INT).build());

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    private ADAttachments() {}
}
