package io.github.wbmjunior.apothicdifficulty.power;

import java.util.Map;

import dev.shadowsoffire.apothic_attributes.api.ALCombatRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import io.github.wbmjunior.apothicdifficulty.ADConfig;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Applied defence: what a player's gear is actually worth against an incoming hit.
 *
 * <p>The armour <em>attribute</em> is not damage reduction. Mitigation depends on armour and
 * toughness together and on the size of the hit, and protection, resistance and absorption
 * all apply afterwards.
 *
 * <p>The maths is deferred to {@link ALCombatRules} rather than to vanilla's
 * {@code CombatRules}, because Apothic Attributes <em>replaces</em> the armour and protection
 * formulas with its own configurable expressions and folds in its pierce and shred
 * attributes. Vanilla's version would give an answer that no longer matches what the game
 * does, and would silently drift further apart the moment a pack edits those expressions.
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

        // Solve for the hit size self-consistently.
        //
        // Mitigation is not a property of the player alone: armour sheds a far smaller share
        // of a large hit than of a small one. Measuring against a fixed reference therefore
        // answers the wrong question, and answers it in the dangerous direction — a small
        // reference reports high mitigation, inflates effective health, and the scaling rules
        // then size mob damage from that inflated figure. The bigger hits that follow are
        // mitigated far less than assumed, so a well-armoured player takes drastically more
        // than the maths predicted, and every point of health makes it worse.
        //
        // Instead, find the fixed point: the hit a player will actually face is a fraction of
        // their own effective health, and their mitigation must be measured at that size. A
        // few damped iterations converge quickly and remove the feedback entirely.
        float ref = (float) Math.max(1.0, referenceHit);
        double fraction = ADConfig.EXPECTED_HIT_FRACTION.get();
        int iterations = ADConfig.MITIGATION_ITERATIONS.get();
        for (int i = 0; i < iterations; i++) {
            double mitigated = mitigate(player, source, level, ref);
            double effective = (player.getMaxHealth() + player.getAbsorptionAmount())
                    / Math.max(0.01, mitigated / ref);
            double target = fraction * effective;
            ref = (float) Math.max(1.0, ref + 0.5 * (target - ref));
        }
        // Filtered, so an item whose whole purpose is to debuff the wearer cannot make
        // them register as weak and earn gentler mobs.
        float armor = (float) ModifierFilter.valueExcludingIgnored(player, Attributes.ARMOR);
        float toughness = (float) ModifierFilter.valueExcludingIgnored(player, Attributes.ARMOR_TOUGHNESS);

        // Armour and toughness, through Apothic Attributes' own (configurable) curve.
        float afterArmor = ALCombatRules.getDamageAfterArmor(player, source, ref, armor, toughness);

        // Protection-family enchantments, likewise.
        float protPoints = EnchantmentHelper.getDamageProtection(level, player, source);
        float afterProt = ALCombatRules.getDamageAfterProtection(player, source, afterArmor, protPoints);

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

    /** Damage surviving armour, protection and resistance for a hit of this size. */
    private static double mitigate(ServerPlayer player, DamageSource source, ServerLevel level, float hit) {
        float armor = (float) ModifierFilter.valueExcludingIgnored(player, Attributes.ARMOR);
        float toughness = (float) ModifierFilter.valueExcludingIgnored(player, Attributes.ARMOR_TOUGHNESS);
        float afterArmor = ALCombatRules.getDamageAfterArmor(player, source, hit, armor, toughness);
        float protPoints = EnchantmentHelper.getDamageProtection(level, player, source);
        float afterProt = ALCombatRules.getDamageAfterProtection(player, source, afterArmor, protPoints);
        MobEffectInstance effect = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        double resistance = effect == null ? 0 : Math.min(1.0, 0.2 * (effect.getAmplifier() + 1));
        return afterProt * (1 - resistance);
    }

    private DefenseMath() {}
}
