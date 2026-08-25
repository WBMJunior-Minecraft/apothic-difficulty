package io.github.wbmjunior.apothicdifficulty.tier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import io.github.wbmjunior.apothicdifficulty.util.BaseStats;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Works out which {@link MobTier} an entity belongs to.
 *
 * <p>Classification is primarily automatic, from the mob's own base health and damage. A mod
 * that ships a 400-health monster has already told us what it is, and reading that costs
 * nothing and covers every mod without anybody maintaining a list. Explicit overrides by
 * entity id or tag take precedence for the cases where the stat line lies — a mob that is
 * mechanically a boss but statistically unremarkable, or vice versa.
 */
public final class TierClassifier {

    private record Threshold(MobTier tier, double minHealth, double minDamage) {}

    private record Override(MobTier tier, ResourceLocation entityId, TagKey<EntityType<?>> tag) {}

    private static List<Threshold> thresholds = List.of();
    private static List<Override> overrides = List.of();

    /** Reparses the tier rules from config. */
    public static void reload() {
        List<Threshold> parsedThresholds = new ArrayList<>();
        for (String line : ADConfig.TIER_THRESHOLDS.get()) {
            String[] parts = line.split("=");
            if (parts.length < 3) {
                ApothicDifficulty.LOGGER.warn("Ignoring malformed tier threshold: '{}'", line);
                continue;
            }
            MobTier tier = MobTier.byId(parts[0]);
            if (tier == null) {
                ApothicDifficulty.LOGGER.warn("Unknown tier in '{}'", line);
                continue;
            }
            try {
                parsedThresholds.add(new Threshold(tier,
                        Double.parseDouble(parts[1].trim()), Double.parseDouble(parts[2].trim())));
            } catch (NumberFormatException e) {
                ApothicDifficulty.LOGGER.warn("Bad number in tier threshold '{}'", line);
            }
        }
        parsedThresholds.sort((a, b) -> Integer.compare(b.tier().ordinal(), a.tier().ordinal()));
        thresholds = parsedThresholds;

        List<Override> parsedOverrides = new ArrayList<>();
        for (String line : ADConfig.TIER_OVERRIDES.get()) {
            String[] parts = line.split("=", 2);
            if (parts.length < 2) {
                ApothicDifficulty.LOGGER.warn("Ignoring malformed tier override: '{}'", line);
                continue;
            }
            MobTier tier = MobTier.byId(parts[0]);
            String target = parts[1].trim();
            if (tier == null || target.isEmpty()) {
                ApothicDifficulty.LOGGER.warn("Ignoring malformed tier override: '{}'", line);
                continue;
            }
            if (target.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(target.substring(1));
                if (tagId == null) {
                    ApothicDifficulty.LOGGER.warn("Bad tag in tier override: '{}'", line);
                    continue;
                }
                parsedOverrides.add(new Override(tier, null,
                        TagKey.create(BuiltInRegistries.ENTITY_TYPE.key(), tagId)));
            } else {
                ResourceLocation id = ResourceLocation.tryParse(target);
                if (id == null) {
                    ApothicDifficulty.LOGGER.warn("Bad entity id in tier override: '{}'", line);
                    continue;
                }
                parsedOverrides.add(new Override(tier, id, null));
            }
        }
        overrides = parsedOverrides;
        ApothicDifficulty.LOGGER.info("Loaded {} tier thresholds and {} overrides",
                thresholds.size(), overrides.size());
    }

    /** Classifies an entity, explicit overrides first, then base stats. */
    public static MobTier classify(LivingEntity entity) {
        if (thresholds.isEmpty() && overrides.isEmpty()) reload();

        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        for (Override override : overrides) {
            if (override.entityId() != null && override.entityId().equals(id)) {
                return override.tier();
            }
            if (override.tag() != null && entity.getType().is(override.tag())) {
                return override.tier();
            }
        }

        // Deliberately the type's own definition. Mods that roll rare variants raise the
        // instance's base values, and reading those would promote an affixed skeleton to
        // elite and then scale it against the player on top of the boost it already has.
        double health = BaseStats.of(entity, Attributes.MAX_HEALTH, 20);
        double damage = BaseStats.of(entity, Attributes.ATTACK_DAMAGE, 0);
        for (Threshold threshold : thresholds) {
            if (health >= threshold.minHealth() && damage >= threshold.minDamage()) {
                return threshold.tier();
            }
        }
        return MobTier.COMMON;
    }

    private static double baseValue(LivingEntity entity,
                                    net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                    double fallback) {
        if (!entity.getAttributes().hasAttribute(attribute)) return fallback;
        var instance = entity.getAttribute(attribute);
        return instance == null ? fallback : instance.getBaseValue();
    }

    /** Human-readable name for command output. */
    public static String describe(Entity entity) {
        return entity.getType().getDescriptionId().toLowerCase(Locale.ROOT);
    }

    private TierClassifier() {}
}
