package io.github.wbmjunior.apothicdifficulty.power;

import java.util.ArrayList;
import java.util.List;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * Extra difficulty for players carrying something that is supposed to make life harder.
 *
 * <p>Excluding a curse item's debuffs from the power maths stops it granting easier mobs, but
 * on its own that only makes it neutral. These adjustments finish the job: the item raises
 * difficulty, which is what it was put in the game to do.
 */
public final class CurseAdjustments {

    private record Adjustment(String pattern, double amount) {}

    private static List<Adjustment> adjustments = List.of();
    private static List<String> lastRaw = null;

    private static List<Adjustment> adjustments() {
        List<String> raw = new ArrayList<>(ADConfig.CURSE_ADJUSTMENTS.get());
        if (!raw.equals(lastRaw)) {
            List<Adjustment> parsed = new ArrayList<>();
            for (String line : raw) {
                String[] parts = line.split("=", 2);
                if (parts.length < 2) {
                    ApothicDifficulty.LOGGER.warn("Ignoring malformed curse adjustment: '{}'", line);
                    continue;
                }
                try {
                    parsed.add(new Adjustment(parts[0].trim().toLowerCase(java.util.Locale.ROOT),
                            Double.parseDouble(parts[1].trim())));
                } catch (NumberFormatException e) {
                    ApothicDifficulty.LOGGER.warn("Bad amount in curse adjustment: '{}'", line);
                }
            }
            adjustments = parsed;
            lastRaw = raw;
        }
        return adjustments;
    }

    /**
     * Total adjustment for a player.
     *
     * <p>Each pattern counts at most once however many attributes it touches, so an item that
     * debuffs several stats is not charged several times over.
     */
    public static double totalFor(LivingEntity entity) {
        List<Adjustment> list = adjustments();
        if (list.isEmpty()) return 0;

        List<String> present = new ArrayList<>();
        for (Attribute attribute : BuiltInRegistries.ATTRIBUTE) {
            var holder = BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
            if (!entity.getAttributes().hasAttribute(holder)) continue;
            AttributeInstance instance = entity.getAttribute(holder);
            if (instance == null) continue;
            for (AttributeModifier modifier : instance.getModifiers()) {
                ResourceLocation id = modifier.id();
                if (id != null) present.add(id.toString().toLowerCase(java.util.Locale.ROOT));
            }
        }

        double total = 0;
        for (Adjustment adjustment : list) {
            for (String id : present) {
                if (ModifierFilter.matchesPattern(id, adjustment.pattern())) {
                    total += adjustment.amount();
                    break;
                }
            }
        }
        return total;
    }

    private CurseAdjustments() {}
}
