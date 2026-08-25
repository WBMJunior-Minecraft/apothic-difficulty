package io.github.wbmjunior.apothicdifficulty.refinement;

import java.util.EnumMap;
import java.util.Map;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import io.github.wbmjunior.apothicdifficulty.registry.ADItems;
import io.github.wbmjunior.apothicdifficulty.tier.MobTier;
import io.github.wbmjunior.apothicdifficulty.tier.TierClassifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/**
 * Where heart shards come from.
 *
 * <p>Rates are set per tier rather than per mob, which means they follow the same
 * classification the scaling does: the harder something was to kill, the better it pays. A
 * pack that reclassifies a mob has moved its drop rate at the same time, and one that adds a
 * hundred new monsters has already covered them all.
 */
public final class ShardDrops {

    private record Drop(double chance, int count) {}

    private static volatile Map<MobTier, Drop> drops = new EnumMap<>(MobTier.class);
    private static volatile boolean loaded = false;

    /** Reparses {@code tier = chance = count} lines. */
    public static void reload() {
        Map<MobTier, Drop> parsed = new EnumMap<>(MobTier.class);
        for (String line : ADConfig.SHARD_DROPS.get()) {
            String[] parts = line.split("=");
            if (parts.length < 2) {
                ApothicDifficulty.LOGGER.warn("Ignoring malformed shard drop: '{}'", line);
                continue;
            }
            MobTier tier = MobTier.byId(parts[0]);
            if (tier == null) {
                ApothicDifficulty.LOGGER.warn("Unknown tier in shard drop '{}'", line);
                continue;
            }
            try {
                double chance = Double.parseDouble(parts[1].trim());
                int count = parts.length >= 3 ? Integer.parseInt(parts[2].trim()) : 1;
                parsed.put(tier, new Drop(chance, Math.max(0, count)));
            } catch (NumberFormatException e) {
                ApothicDifficulty.LOGGER.warn("Bad number in shard drop '{}'", line);
            }
        }
        drops = parsed;
        loaded = true;
    }

    /** Adds shards to a mob's loot, if its tier pays and the roll lands. */
    public static void onLivingDrops(LivingDropsEvent event) {
        if (!ADConfig.ENABLED.get() || !ADConfig.REFINEMENTS_ENABLED.get()) return;

        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide() || dead instanceof Player) return;
        // Only things that were a threat. Scaling leaves passive mobs alone by default and
        // shards should not be farmable off a cow pen either way.
        if (dead.getType().getCategory() != MobCategory.MONSTER) return;
        if (ADConfig.SHARD_DROPS_NEED_PLAYER_KILL.get()
                && !(event.getSource().getEntity() instanceof Player)) {
            return;
        }

        if (!loaded) reload();
        Drop drop = drops.get(tierFor(dead));
        if (drop == null || drop.count() <= 0 || drop.chance() <= 0) return;
        if (dead.getRandom().nextDouble() >= drop.chance()) return;

        ItemStack stack = new ItemStack(ADItems.HEART_SHARD.get(), drop.count());
        event.getDrops().add(new ItemEntity(dead.level(),
                dead.getX(), dead.getY() + 0.5, dead.getZ(), stack));
    }

    /**
     * What the kill was worth: the mob's own classification, raised to the tier it was
     * actually scaled as if that was higher.
     *
     * <p>Classifying afresh rather than reading the tier baked in at spawn is what keeps the
     * economy honest. Classification comes from base health and damage, which scaling never
     * touches, so a mob that spawned unattended — a farm running with the player outside the
     * search radius, an AFK'd spawner room — is intrinsically the same tier as one that
     * spawned in your face, and pays the same. There is no rate to be won by keeping your
     * distance.
     *
     * <p>The promotion case is the one that needs the stored tier: a common that arrived as
     * an elite fought as an elite, and nothing in its base stats records that. Taking the
     * higher of the two pays for the fight that actually happened, while leaving an unscaled
     * boss on boss rates rather than on the attachment's "common" default.
     */
    private static MobTier tierFor(LivingEntity dead) {
        MobTier tier = TierClassifier.classify(dead);
        if (!dead.hasData(ADAttachments.MOB_LEVEL_TYPE)
                || Double.isNaN(dead.getData(ADAttachments.MOB_LEVEL_TYPE))) {
            return tier;
        }
        MobTier scaled = MobTier.byId(dead.getData(ADAttachments.MOB_TIER_TYPE));
        return scaled != null && scaled.ordinal() > tier.ordinal() ? scaled : tier;
    }

    private ShardDrops() {}
}
