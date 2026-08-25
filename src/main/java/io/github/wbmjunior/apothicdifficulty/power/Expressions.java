package io.github.wbmjunior.apothicdifficulty.power;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.expr.Expr;
import io.github.wbmjunior.apothicdifficulty.scaling.ScalingLimit;
import io.github.wbmjunior.apothicdifficulty.scaling.ScalingRule;
import net.minecraft.resources.ResourceLocation;

/**
 * Holds the parsed form of everything in the config.
 *
 * <p>Expressions are compiled once when the config loads and reused for every evaluation.
 * A malformed expression falls back to a safe constant and logs, rather than throwing on
 * every mob spawn.
 */
public final class Expressions {

    private static volatile Expressions current = null;

    private final Expr offense;
    private final Expr defense;
    private final Expr power;
    private final Expr playerDifficulty;
    private final Expr localDifficulty;
    private final Expr accrual;
    private final List<AttributeBinding> bindings;
    private final List<ScalingRule> scalingRules;
    private final Map<ScalingLimit.Key, ScalingLimit> limits;

    private Expressions(Expr offense, Expr defense, Expr power, Expr playerDifficulty,
                        Expr localDifficulty, Expr accrual,
                        List<AttributeBinding> bindings, List<ScalingRule> scalingRules,
                        Map<ScalingLimit.Key, ScalingLimit> limits) {
        this.offense = offense;
        this.defense = defense;
        this.power = power;
        this.playerDifficulty = playerDifficulty;
        this.localDifficulty = localDifficulty;
        this.accrual = accrual;
        this.bindings = bindings;
        this.scalingRules = scalingRules;
        this.limits = limits;
    }

    /** Recompiles from the current config values. Called on config load and reload. */
    public static void reload() {
        List<AttributeBinding> bindings = AttributeBinding.parseAll(ADConfig.BINDINGS.get());
        List<ScalingRule> rules = new ArrayList<>();
        for (String line : ADConfig.MOB_SCALING.get()) {
            ScalingRule.parse(line).ifPresent(rules::add);
        }
        current = new Expressions(
                compile(ADConfig.OFFENSE_EXPRESSION.get(), "offense", "1"),
                compile(ADConfig.DEFENSE_EXPRESSION.get(), "defense", "1"),
                compile(ADConfig.POWER_EXPRESSION.get(), "power", "1"),
                compile(ADConfig.PLAYER_DIFFICULTY_EXPRESSION.get(), "playerDifficulty", "0"),
                compile(ADConfig.LOCAL_DIFFICULTY_EXPRESSION.get(), "localDifficulty", "0"),
                compile(ADConfig.ACCRUAL_EXPRESSION.get(), "accrual", "accrued"),
                bindings, rules, ScalingLimit.parseAll(ADConfig.SCALING_LIMITS.get()));
        io.github.wbmjunior.apothicdifficulty.tier.TierClassifier.reload();
        io.github.wbmjunior.apothicdifficulty.refinement.RefinementManager.reload();
        ApothicDifficulty.LOGGER.info("Loaded {} attribute bindings and {} mob scaling rules",
                bindings.size(), rules.size());
    }

    private static Expr compile(String source, String name, String fallback) {
        try {
            return Expr.parse(source);
        } catch (Expr.ExprException e) {
            ApothicDifficulty.LOGGER.error("Could not parse '{}' expression ({}); falling back to '{}'",
                    name, e.getMessage(), fallback);
            try {
                return Expr.parse(fallback);
            } catch (Expr.ExprException fatal) {
                throw new IllegalStateException("fallback expression failed to parse", fatal);
            }
        }
    }

    public static Expressions get() {
        Expressions e = current;
        if (e == null) {
            reload();
            e = current;
        }
        return e;
    }

    public List<AttributeBinding> bindings() {
        return bindings;
    }

    public List<ScalingRule> scalingRules() {
        return scalingRules;
    }

    /** The ceiling for a tier's attribute, or null when it is uncapped. */
    public ScalingLimit limitFor(io.github.wbmjunior.apothicdifficulty.tier.MobTier tier,
                                 ResourceLocation attributeId) {
        return limits.get(new ScalingLimit.Key(tier, attributeId));
    }

    /** Every rule that applies to a tier. */
    public List<ScalingRule> rulesFor(io.github.wbmjunior.apothicdifficulty.tier.MobTier tier) {
        List<ScalingRule> out = new ArrayList<>();
        for (ScalingRule rule : scalingRules) {
            if (rule.tier() == tier) out.add(rule);
        }
        return out;
    }

    public double offense(Map<String, Double> vars) {
        return offense.eval(vars);
    }

    public double defense(Map<String, Double> vars) {
        return defense.eval(vars);
    }

    public double power(Map<String, Double> vars) {
        return power.eval(vars);
    }

    public double playerDifficulty(Map<String, Double> vars) {
        return playerDifficulty.eval(vars);
    }

    public double localDifficulty(Map<String, Double> vars) {
        return localDifficulty.eval(vars);
    }

    public double accrual(Map<String, Double> vars) {
        return accrual.eval(vars);
    }

    public static Map<String, Double> newVars() {
        return new HashMap<>();
    }
}
