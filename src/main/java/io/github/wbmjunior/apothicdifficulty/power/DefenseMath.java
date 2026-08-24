package io.github.wbmjunior.apothicdifficulty.power;

import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Applied defence: what a player's gear is actually worth against an incoming hit.
 *
 * <p>The armour <em>attribute</em> is not damage reduction. Vanilla mitigation depends on
 * armour and toughness together and on the size of the hit — twenty armour points shed a far
 * smaller share of a big hit than of a small one — and protection enchantments, resistance
 * and absorption all apply afterwards. This runs the real {@link CombatRules} maths against a
 * reference hit so expressions can talk about mitigation and effective health directly
 * instead of approximating from raw armour.
 */
public final class DefenseMath {

    /**
     * Adds applied-defence variables for a player.
     *
     * <p>Provides {@code armor_value}, {@code armor_mitigation}, {@code protection_mitigation},
     * {@code resistance_mitigation}, {@code total_mitigation}, {@code absorption},
     * {@code effective_health} and {@code damage_taken} (from the reference hit).
     */
    public static void contribute(Map<String, Double> vars, ServerPlayer player, double referenceHit) {
        ServerLevel level = player.serverLevel();
        DamageSource source = level.damageSources().generic();

        float ref = (float) Math.max(1.0, referenceHit);
        float armor = (float) player.getAttributeValue(Attributes.ARMOR);
        float toughness = (float) player.getAttributeValue(Attributes.ARMOR_TOUGHNESS);

        // Armour + toughness, using the game's own curve.
        float afterArmor = CombatRules.getDamageAfterAbsorb(player, ref, source, armor, toughness);

        // Protection-family enchantments.
        float protPoints = 0f;
        try {
            protPoints = EnchantmentHelperCompat.damageProtection(level, player, source);
        } catch (Throwable ignored) {
            // Enchantment lookup is best-effort; mitigation from armour still applies.
        }
        float afterProt = CombatRules.getDamageAfterMagicAbsorb(afterArmor, protPoints);

        // Resistance.
        double resistance = 0;
        MobEffectInstance effect = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (effect != null) {
            resistance = Math.min(1.0, 0.2 * (effect.getAmplifier() + 1));
        }
        double afterResist = afterProt * (1 - resistance);

        double armorMit = 1 - (afterArmor / ref);
        double protMit = afterArmor > 0 ? 1 - (afterProt / afterArmor) : 0;
        double totalMit = Math.min(0.99, 1 - (afterResist / ref));

        double health = player.getMaxHealth() + player.getAbsorptionAmount();
        double effectiveHealth = health / Math.max(0.01, 1 - totalMit);

        vars.put("armor_value", (double) armor);
        vars.put("armor_mitigation", armorMit);
        vars.put("protection_mitigation", protMit);
        vars.put("resistance_mitigation", resistance);
        vars.put("total_mitigation", totalMit);
        vars.put("absorption", (double) player.getAbsorptionAmount());
        vars.put("effective_health", effectiveHealth);
        vars.put("damage_taken", afterResist);
        vars.put("reference_hit", (double) ref);
    }

    /** Isolates the enchantment call so a signature change degrades instead of crashing. */
    private static final class EnchantmentHelperCompat {
        static float damageProtection(ServerLevel level, ServerPlayer player, DamageSource source) {
            return net.minecraft.world.item.enchantment.EnchantmentHelper
                    .getDamageProtection(level, player, source);
        }
    }

    private DefenseMath() {}
}
