package io.github.wbmjunior.apothicdifficulty.power;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;

/**
 * One {@code variable = attribute_id = fallback} binding from the config, resolved
 * against the attribute registry.
 *
 * <p>Resolution is lazy and cached: the registry is not populated when configs load,
 * and an attribute belonging to an absent mod must degrade to its fallback rather
 * than break the whole expression.
 */
public final class AttributeBinding {

    private final String variable;
    private final ResourceLocation attributeId;
    private final double fallback;

    private boolean resolved;
    private Holder<Attribute> holder;

    private AttributeBinding(String variable, ResourceLocation attributeId, double fallback) {
        this.variable = variable;
        this.attributeId = attributeId;
        this.fallback = fallback;
    }

    public String variable() {
        return variable;
    }

    /** Parses {@code name = namespace:path} or {@code name = namespace:path = fallback}. */
    public static Optional<AttributeBinding> parse(String line) {
        String[] parts = line.split("=");
        if (parts.length < 2) {
            ApothicDifficulty.LOGGER.warn("Ignoring malformed attribute binding: '{}'", line);
            return Optional.empty();
        }
        String variable = parts[0].trim().toLowerCase(Locale.ROOT);
        String id = parts[1].trim();
        double fallback = 0.0;
        if (parts.length >= 3) {
            try {
                fallback = Double.parseDouble(parts[2].trim());
            } catch (NumberFormatException e) {
                ApothicDifficulty.LOGGER.warn("Bad fallback in binding '{}', using 0", line);
            }
        }
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (variable.isEmpty() || rl == null) {
            ApothicDifficulty.LOGGER.warn("Ignoring malformed attribute binding: '{}'", line);
            return Optional.empty();
        }
        return Optional.of(new AttributeBinding(variable, rl, fallback));
    }

    public static List<AttributeBinding> parseAll(List<? extends String> lines) {
        List<AttributeBinding> out = new ArrayList<>();
        for (String line : lines) {
            parse(line).ifPresent(out::add);
        }
        return out;
    }

    /**
     * Current value of this attribute on the entity, or the fallback when the attribute
     * is not registered or the entity does not have it.
     */
    public double valueFor(LivingEntity entity) {
        if (!resolved) {
            holder = BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).map(h -> (Holder<Attribute>) h).orElse(null);
            resolved = true;
            if (holder == null) {
                ApothicDifficulty.LOGGER.info("Attribute '{}' is not registered; '{}' will use fallback {}",
                        attributeId, variable, fallback);
            }
        }
        if (holder == null || !entity.getAttributes().hasAttribute(holder)) {
            return fallback;
        }
        return ModifierFilter.valueExcludingIgnored(entity, holder);
    }
}
