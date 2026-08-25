package io.github.wbmjunior.apothicdifficulty.power;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * Reads attribute values while ignoring chosen modifiers.
 *
 * <p>This exists because power-based scaling has a blind spot: items that exist to make the
 * game <em>harder</em> often work by applying negative modifiers. The Ring of Seven Curses,
 * for instance, debuffs armour and toughness. Read naively, a cursed player looks weaker, so
 * the mobs around them get easier — precisely inverting what the item is for.
 *
 * <p>Excluding those modifiers means such a player is measured on the strength they actually
 * brought, and the curse stays a cost rather than becoming a discount.
 */
public final class ModifierFilter {

    private static List<String> patterns = List.of();
    private static List<String> lastRaw = null;
    private static List<String> negativeScope = List.of();
    private static List<String> lastNegativeRaw = null;

    /** Glob patterns from config, recompiled when the list changes. */
    private static List<String> patterns() {
        List<String> raw = new ArrayList<>(ADConfig.IGNORED_MODIFIERS.get());
        if (!raw.equals(lastRaw)) {
            List<String> compiled = new ArrayList<>();
            for (String s : raw) {
                String trimmed = s.trim().toLowerCase(Locale.ROOT);
                if (!trimmed.isEmpty()) compiled.add(trimmed);
            }
            patterns = compiled;
            lastRaw = raw;
        }
        return patterns;
    }

    /** Attributes on which negative modifiers are disregarded. */
    private static List<String> negativeScope() {
        List<String> raw = new ArrayList<>(ADConfig.IGNORE_NEGATIVES_ON.get());
        if (!raw.equals(lastNegativeRaw)) {
            List<String> compiled = new ArrayList<>();
            for (String s : raw) {
                String trimmed = s.trim().toLowerCase(Locale.ROOT);
                if (!trimmed.isEmpty()) compiled.add(trimmed);
            }
            negativeScope = compiled;
            lastNegativeRaw = raw;
        }
        return negativeScope;
    }

    private static boolean ignoresNegatives(Holder<Attribute> attribute) {
        List<String> scope = negativeScope();
        if (scope.isEmpty()) return false;
        ResourceLocation id = BuiltInRegistries.ATTRIBUTE.getKey(attribute.value());
        if (id == null) return false;
        String s = id.toString().toLowerCase(Locale.ROOT);
        for (String pattern : scope) {
            if (matches(s, pattern)) return true;
        }
        return false;
    }

    /** True if a modifier id matches any configured pattern ({@code *} wildcards allowed). */
    public static boolean isIgnored(ResourceLocation id) {
        if (id == null) return false;
        String s = id.toString().toLowerCase(Locale.ROOT);
        for (String pattern : patterns()) {
            if (matches(s, pattern)) return true;
        }
        return false;
    }

    /** Exposed so other components can reuse the same globbing. */
    public static boolean matchesPattern(String value, String pattern) {
        return matches(value, pattern);
    }

    private static boolean matches(String value, String pattern) {
        if (pattern.indexOf('*') < 0) return value.equals(pattern);
        String[] parts = pattern.split("\\*", -1);
        int index = 0;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) continue;
            int found = value.indexOf(part, index);
            if (found < 0) return false;
            if (i == 0 && !pattern.startsWith("*") && found != 0) return false;
            index = found + part.length();
        }
        return pattern.endsWith("*") || value.length() == index;
    }

    /**
     * The value of an attribute with ignored modifiers left out.
     *
     * <p>Mirrors vanilla's own order of operations: additions first, then multiplications
     * against that subtotal, then multiplications against the running total.
     */
    public static double valueExcludingIgnored(LivingEntity entity, Holder<Attribute> attribute) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) return 0;
        boolean dropNegatives = ignoresNegatives(attribute);
        if (patterns().isEmpty() && !dropNegatives) return instance.getValue();

        // getModifiers(Operation) is not public, so group the full set ourselves.
        List<AttributeModifier> kept = new ArrayList<>();
        for (AttributeModifier modifier : instance.getModifiers()) {
            if (isIgnored(modifier.id())) continue;
            if (dropNegatives && modifier.amount() < 0) continue;
            kept.add(modifier);
        }

        double value = instance.getBaseValue();
        for (AttributeModifier modifier : kept) {
            if (modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                value += modifier.amount();
            }
        }
        double subtotal = value;
        for (AttributeModifier modifier : kept) {
            if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                subtotal += value * modifier.amount();
            }
        }
        for (AttributeModifier modifier : kept) {
            if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                subtotal *= 1.0 + modifier.amount();
            }
        }
        return attribute.value().sanitizeValue(subtotal);
    }

    /** Every modifier on an entity, for the diagnostic command. */
    public static List<String> describeModifiers(LivingEntity entity, Holder<Attribute> attribute) {
        List<String> out = new ArrayList<>();
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) return out;
        boolean dropNegatives = ignoresNegatives(attribute);
        for (AttributeModifier modifier : instance.getModifiers()) {
            String why = "";
            if (isIgnored(modifier.id())) {
                why = "  [ignored: id]";
            } else if (dropNegatives && modifier.amount() < 0) {
                why = "  [ignored: negative]";
            }
            out.add(String.format("%s %s%.3f %s%s",
                    modifier.id(),
                    modifier.amount() >= 0 ? "+" : "",
                    modifier.amount(),
                    modifier.operation().name(),
                    why));
        }
        return out;
    }

    private ModifierFilter() {}
}
