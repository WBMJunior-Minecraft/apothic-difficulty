package io.github.wbmjunior.apothicdifficulty.refinement;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.expr.Expr;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * One {@code item_id = attribute_id = OPERATION = expression} line from {@code [refinements]}.
 *
 * <p>The expression is evaluated in {@code count} — how many of that heart the player has
 * consumed — and yields the <em>total</em> bonus rather than the step, which is what lets a
 * pack write diminishing returns or a ceiling as arithmetic instead of as another config
 * field: {@code 0.5 * MIN(count, 20)} stops at ten armour, {@code 20 * (1 - POW(0.97, count))}
 * approaches twenty and never reaches it.
 *
 * <p>A heart whose next step would add nothing is refused at the point of use, so an
 * exhausted line never quietly eats the item.
 */
public final class Refinement {

    /** Below this, one more heart is treated as adding nothing at all. */
    private static final double EPSILON = 1.0e-9;

    private final String id;
    private final ResourceLocation attributeId;
    private final AttributeModifier.Operation operation;
    private final Expr expression;
    private final ResourceLocation modifierId;

    private boolean resolved;
    private Holder<Attribute> holder;

    private Refinement(String id, ResourceLocation attributeId,
                       AttributeModifier.Operation operation, Expr expression) {
        this.id = id;
        this.attributeId = attributeId;
        this.operation = operation;
        this.expression = expression;
        this.modifierId = ResourceLocation.fromNamespaceAndPath(
                ApothicDifficulty.MOD_ID, RefinementManager.MODIFIER_PREFIX + id);
    }

    /** Parses {@code item_id = attribute_id = OPERATION = expression}. */
    public static Optional<Refinement> parse(String line) {
        // Limit 4 so that the expression keeps every '=' it contains: '>=' and '==' are
        // operators, and splitting them apart would corrupt the formula.
        String[] parts = line.split("=", 4);
        if (parts.length < 4) {
            ApothicDifficulty.LOGGER.warn("Ignoring malformed refinement: '{}'", line);
            return Optional.empty();
        }
        String id = parts[0].trim().toLowerCase(Locale.ROOT);
        ResourceLocation attributeId = ResourceLocation.tryParse(parts[1].trim());
        if (id.isEmpty() || attributeId == null) {
            ApothicDifficulty.LOGGER.warn("Ignoring malformed refinement: '{}'", line);
            return Optional.empty();
        }
        AttributeModifier.Operation operation;
        try {
            operation = AttributeModifier.Operation.valueOf(parts[2].trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            ApothicDifficulty.LOGGER.warn("Bad operation '{}' in refinement '{}' (expected ADD_VALUE, "
                    + "ADD_MULTIPLIED_BASE or ADD_MULTIPLIED_TOTAL)", parts[2].trim(), line);
            return Optional.empty();
        }
        try {
            return Optional.of(new Refinement(id, attributeId, operation, Expr.parse(parts[3].trim())));
        } catch (Expr.ExprException e) {
            ApothicDifficulty.LOGGER.warn("Bad expression in refinement '{}': {}", line, e.getMessage());
            return Optional.empty();
        }
    }

    public String id() {
        return id;
    }

    public ResourceLocation attributeId() {
        return attributeId;
    }

    public AttributeModifier.Operation operation() {
        return operation;
    }

    public ResourceLocation modifierId() {
        return modifierId;
    }

    /**
     * The attribute this refinement feeds, or null when it is not registered.
     *
     * <p>Resolution is lazy for the same reason the player bindings are: the registry is not
     * populated when configs load, and a line naming an attribute from an absent mod has to
     * degrade quietly rather than break everything around it.
     */
    @SuppressWarnings("unchecked")
    public Holder<Attribute> attribute() {
        if (!resolved) {
            holder = (Holder<Attribute>) (Holder<?>) BuiltInRegistries.ATTRIBUTE
                    .getHolder(attributeId).orElse(null);
            resolved = true;
            if (holder == null) {
                ApothicDifficulty.LOGGER.info("Refinement '{}' names unregistered attribute '{}'; "
                        + "the item will refuse to be used", id, attributeId);
            }
        }
        return holder;
    }

    /** The total bonus once {@code count} hearts have been taken. */
    public double totalFor(int count) {
        Map<String, Double> vars = new HashMap<>();
        vars.put("count", (double) count);
        return expression.eval(vars);
    }

    /** What the next heart would add on top of what the player already has. */
    public double stepFrom(int count) {
        return totalFor(count + 1) - totalFor(count);
    }

    /** True when another heart of this kind would change nothing. */
    public boolean isExhausted(int count) {
        return Math.abs(stepFrom(count)) < EPSILON;
    }

    /**
     * Writes the bonus for {@code count} onto the entity, replacing any earlier one.
     *
     * <p>The modifier is permanent — saved into the player's own attribute data — because
     * vanilla restores attributes before it restores health when a player loads. A transient
     * modifier applied later would arrive after the game had already clamped a forty-heart
     * player down to twenty.
     */
    public boolean apply(LivingEntity entity, int count) {
        Holder<Attribute> attribute = attribute();
        if (attribute == null) return false;
        AttributeInstance instance =
                entity.getAttributes().hasAttribute(attribute) ? entity.getAttribute(attribute) : null;
        if (instance == null) return false;

        AttributeModifier existing = instance.getModifier(modifierId);
        if (existing != null) {
            instance.removeModifier(existing);
        }
        double amount = count <= 0 ? 0 : totalFor(count);
        if (amount == 0 || !Double.isFinite(amount)) return false;

        instance.addPermanentModifier(new AttributeModifier(modifierId, amount, operation));
        return true;
    }
}
