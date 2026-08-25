package io.github.wbmjunior.apothicdifficulty.scaling;

import java.util.ArrayList;
import java.util.List;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * Strips every modifier this mod has previously applied to an entity.
 *
 * <p>Needed because re-scaling is not simply scaling again. A mob may now classify into a
 * different tier than it did before, and the old tier's rules may have touched attributes
 * the new one never mentions — those modifiers would otherwise linger with nothing left to
 * overwrite them. Clearing wholesale by id prefix avoids depending on which rules happen to
 * be configured at either moment.
 */
public final class ScalingCleanup {

    private static final String PREFIX = "scaling/";

    /** Removes our modifiers from every attribute. Returns how many were cleared. */
    public static int clear(LivingEntity entity) {
        int removed = 0;
        for (Attribute attribute : BuiltInRegistries.ATTRIBUTE) {
            Holder<Attribute> holder = BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
            if (!entity.getAttributes().hasAttribute(holder)) continue;
            AttributeInstance instance = entity.getAttribute(holder);
            if (instance == null) continue;

            List<AttributeModifier> ours = new ArrayList<>();
            for (AttributeModifier modifier : instance.getModifiers()) {
                ResourceLocation id = modifier.id();
                if (id != null
                        && ApothicDifficulty.MOD_ID.equals(id.getNamespace())
                        && id.getPath().startsWith(PREFIX)) {
                    ours.add(modifier);
                }
            }
            for (AttributeModifier modifier : ours) {
                instance.removeModifier(modifier);
                removed++;
            }
        }
        return removed;
    }

    private ScalingCleanup() {}
}
