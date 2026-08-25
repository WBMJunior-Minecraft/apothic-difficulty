package io.github.wbmjunior.apothicdifficulty.scaling;

import java.util.Map;
import java.util.Optional;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.expr.Expr;
import io.github.wbmjunior.apothicdifficulty.tier.MobTier;
import io.github.wbmjunior.apothicdifficulty.util.BaseStats;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * One {@code attribute_id = OPERATION = expression} line from {@code [mob_scaling]}.
 *
 * <p>Attribute ids resolve lazily against the registry; a rule naming an attribute from an
 * absent mod is skipped rather than treated as an error, which is what lets the default
 * list mention attributes the user may not have installed.
 */
public final class ScalingRule {

    private final MobTier tier;
    private final ResourceLocation attributeId;
    private final AttributeModifier.Operation operation;
    private final Expr expression;
    private final ResourceLocation modifierId;

    private boolean resolved;
    private Holder<Attribute> holder;

    private ScalingRule(MobTier tier, ResourceLocation attributeId,
                        AttributeModifier.Operation operation, Expr expression) {
        this.tier = tier;
        this.attributeId = attributeId;
        this.operation = operation;
        this.expression = expression;
        this.modifierId = ResourceLocation.fromNamespaceAndPath(
                ApothicDifficulty.MOD_ID,
                "scaling/" + attributeId.getNamespace() + "/" + attributeId.getPath().replace('.', '_'));
    }

    /** Parses {@code tier = attribute_id = OPERATION = expression}. */
    public static Optional<ScalingRule> parse(String line) {
        String[] parts = line.split("=", 4);
        if (parts.length < 4) {
            ApothicDifficulty.LOGGER.warn("Ignoring malformed mob scaling rule: '{}'", line);
            return Optional.empty();
        }
        MobTier tier = MobTier.byId(parts[0]);
        if (tier == null) {
            ApothicDifficulty.LOGGER.warn("Unknown tier '{}' in rule '{}'", parts[0].trim(), line);
            return Optional.empty();
        }
        ResourceLocation id = ResourceLocation.tryParse(parts[1].trim());
        if (id == null) {
            ApothicDifficulty.LOGGER.warn("Bad attribute id in mob scaling rule: '{}'", line);
            return Optional.empty();
        }
        AttributeModifier.Operation op;
        try {
            op = AttributeModifier.Operation.valueOf(parts[2].trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            ApothicDifficulty.LOGGER.warn("Bad operation '{}' in rule '{}' (expected ADD_VALUE, "
                    + "ADD_MULTIPLIED_BASE or ADD_MULTIPLIED_TOTAL)", parts[2].trim(), line);
            return Optional.empty();
        }
        try {
            return Optional.of(new ScalingRule(tier, id, op, Expr.parse(parts[3].trim())));
        } catch (Expr.ExprException e) {
            ApothicDifficulty.LOGGER.warn("Bad expression in rule '{}': {}", line, e.getMessage());
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    private Holder<Attribute> holder() {
        if (!resolved) {
            holder = (Holder<Attribute>) (Holder<?>) BuiltInRegistries.ATTRIBUTE
                    .getHolder(attributeId).orElse(null);
            resolved = true;
            if (holder == null) {
                ApothicDifficulty.LOGGER.info("Mob scaling skips unregistered attribute '{}'", attributeId);
            }
        }
        return holder;
    }

    /**
     * Applies this rule to a mob. Returns true if a modifier was added.
     *
     * <p>Existing modifiers with our id are removed first so that re-application (a mob
     * loaded from disk, or a difficulty re-evaluation) replaces rather than stacks.
     */
    public boolean apply(LivingEntity mob, Map<String, Double> context) {
        Holder<Attribute> h = holder();
        if (h == null) return false;
        AttributeInstance instance = mob.getAttributes().hasAttribute(h) ? mob.getAttribute(h) : null;
        if (instance == null) return false;

        Map<String, Double> vars = new java.util.HashMap<>(context);
        // Canonical values throughout: a ceiling expressed as a multiple of base is no
        // ceiling at all if base has already been inflated by whatever rolled this mob.
        double canonicalBase = BaseStats.of(mob, holder(), instance.getBaseValue());
        vars.put("base_value", canonicalBase);
        vars.put("current_base", instance.getBaseValue());
        vars.put("base_health", BaseStats.of(mob, net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 20));
        vars.put("base_damage", BaseStats.of(mob, net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, 0));
        double amount = expression.eval(vars);

        ScalingLimit limit = io.github.wbmjunior.apothicdifficulty.power.Expressions.get()
                .limitFor(tier, attributeId);
        if (limit != null) {
            amount = limit.clamp(amount, canonicalBase);
        }

        AttributeModifier existing = instance.getModifier(modifierId);
        if (existing != null) {
            instance.removeModifier(existing);
        }
        if (amount == 0) return false;

        instance.addPermanentModifier(new AttributeModifier(modifierId, amount, operation));
        return true;
    }

    public ResourceLocation attributeId() {
        return attributeId;
    }

    public MobTier tier() {
        return tier;
    }


}
