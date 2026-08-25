package io.github.wbmjunior.apothicdifficulty.registry;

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

    /** Difficulty a mob was scaled at; saved so reloaded mobs are not scaled twice. */
    public static final Supplier<AttachmentType<Double>> MOB_LEVEL_TYPE = TYPES.register(
            "mob_level", () -> AttachmentType.builder(() -> Double.NaN).serialize(Codec.DOUBLE).build());

    /** The tier a mob was scaled as; kept for commands and debugging. */
    public static final Supplier<AttachmentType<String>> MOB_TIER_TYPE = TYPES.register(
            "mob_tier", () -> AttachmentType.builder(() -> "common").serialize(Codec.STRING).build());

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    private ADAttachments() {}
}
