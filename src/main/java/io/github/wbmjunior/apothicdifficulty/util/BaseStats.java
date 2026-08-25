package io.github.wbmjunior.apothicdifficulty.util;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

/**
 * The stats an entity type has by definition, as opposed to whatever this particular
 * instance has been built into.
 *
 * <p>This distinction matters more than it first appears. Other mods raise a mob's *base*
 * attribute values rather than layering modifiers on top — Apotheosis does exactly this when
 * it rolls an affixed rare — so by the time a mob reaches us, {@code getBaseValue()} may
 * already describe something far beefier than the type it belongs to.
 *
 * <p>Reading that inflated figure is doubly damaging. It misleads tier classification, so an
 * affixed skeleton is mistaken for an elite and scaled against the player instead of against
 * its own modest ceiling. And it inflates the ceilings themselves, since those are expressed
 * as multiples of base: three times a boosted base is no ceiling at all.
 *
 * <p>Anchoring to the type's definition keeps a skeleton a skeleton however it was rolled,
 * and leaves the other mod's work intact on top rather than compounding with it.
 */
public final class BaseStats {

    /**
     * The type's canonical base value for an attribute.
     *
     * <p>Falls back to the instance's own base when a type has no registered defaults, which
     * is the safest available answer rather than a guess.
     */
    public static double of(LivingEntity entity, Holder<Attribute> attribute, double fallback) {
        EntityType<?> type = entity.getType();
        if (DefaultAttributes.hasSupplier(type)) {
            try {
                @SuppressWarnings("unchecked")
                AttributeSupplier supplier = DefaultAttributes.getSupplier(
                        (EntityType<? extends LivingEntity>) type);
                if (supplier.hasAttribute(attribute)) {
                    return supplier.getBaseValue(attribute);
                }
            } catch (Exception ignored) {
                // Fall through to the instance value below.
            }
        }
        AttributeInstance instance = entity.getAttribute(attribute);
        return instance == null ? fallback : instance.getBaseValue();
    }

    private BaseStats() {}
}
