package io.github.wbmjunior.apothicdifficulty.scaling;

import java.util.HashMap;
import java.util.Map;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.difficulty.DifficultyManager;
import io.github.wbmjunior.apothicdifficulty.expr.Expr;
import io.github.wbmjunior.apothicdifficulty.power.Expressions;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import io.github.wbmjunior.apothicdifficulty.tier.MobTier;
import io.github.wbmjunior.apothicdifficulty.tier.TierClassifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;

/** Classifies a mob, then applies the scaling rules for its tier. */
public final class MobScaler {

    private static Expr promotionChance;
    private static String promotionSource;

    /**
     * Scales a mob for the difficulty at its position.
     *
     * @return the difficulty applied, or NaN if the mob was left alone
     */
    public static double scale(Mob mob) {
        if (!ADConfig.ENABLED.get()) return Double.NaN;
        if (!(mob.level() instanceof ServerLevel level)) return Double.NaN;
        if (!ADConfig.SCALE_PEACEFUL.get() && isPeaceful(mob)) return Double.NaN;
        // Already scaled under the current generation: leave it alone. If the generation
        // has moved on, this mob predates a tuning change and is re-scaled from scratch.
        int generation = ADConfig.SCALING_GENERATION.get();
        boolean scaled = mob.hasData(ADAttachments.MOB_LEVEL_TYPE)
                && !Double.isNaN(mob.getData(ADAttachments.MOB_LEVEL_TYPE));
        if (scaled) {
            if (mob.getData(ADAttachments.MOB_GENERATION_TYPE) == generation) {
                return Double.NaN;
            }
            ScalingCleanup.clear(mob);
        }

        DifficultyManager.Context context = DifficultyManager.context(level, mob.position());
        if (context.isEmpty()) return Double.NaN;

        MobTier tier = TierClassifier.classify(mob);
        tier = maybePromote(mob, tier, context.level());

        applyAt(mob, tier, context);
        return context.level();
    }

    /**
     * The composition lever: at higher difficulty an ordinary mob occasionally arrives a tier
     * above itself. Changing what shows up keeps a world dangerous far more cheaply than
     * inflating every stat block does.
     */
    private static MobTier maybePromote(Mob mob, MobTier tier, double level) {
        String source = ADConfig.PROMOTION_CHANCE.get();
        if (source == null || source.isBlank()) return tier;
        if (promotionChance == null || !source.equals(promotionSource)) {
            try {
                promotionChance = Expr.parse(source);
                promotionSource = source;
            } catch (Expr.ExprException e) {
                ApothicDifficulty.LOGGER.warn("Bad promotionChance expression: {}", e.getMessage());
                return tier;
            }
        }
        Map<String, Double> vars = new HashMap<>();
        vars.put("level", level);
        double chance = promotionChance.eval(vars);
        if (chance > 0 && mob.getRandom().nextDouble() < chance) {
            MobTier promoted = tier.promoted();
            if (promoted != tier && ADConfig.LOG_EVALUATIONS.get()) {
                ApothicDifficulty.LOGGER.info("Promoted {} from {} to {}",
                        TierClassifier.describe(mob), tier.id(), promoted.id());
            }
            return promoted;
        }
        return tier;
    }

    /** Applies a tier's rules, healing the mob to its new maximum. */
    public static void applyAt(LivingEntity mob, MobTier tier, DifficultyManager.Context context) {
        int applied = 0;
        for (ScalingRule rule : Expressions.get().rulesFor(tier)) {
            if (rule.apply(mob, context.vars())) applied++;
        }
        mob.setHealth(Math.min(mob.getHealth() <= 0 ? mob.getMaxHealth() : mob.getHealth(), mob.getMaxHealth()));
        if (mob.getHealth() <= 0 || mob.getHealth() > mob.getMaxHealth()) {
            mob.setHealth(mob.getMaxHealth());
        }
        mob.setData(ADAttachments.MOB_LEVEL_TYPE, context.level());
        mob.setData(ADAttachments.MOB_TIER_TYPE, tier.id());
        mob.setData(ADAttachments.MOB_GENERATION_TYPE, ADConfig.SCALING_GENERATION.get());

        if (ADConfig.LOG_EVALUATIONS.get()) {
            ApothicDifficulty.LOGGER.info("Scaled {} as {} at level {} ({} modifiers, {} HP, {} dmg)",
                    TierClassifier.describe(mob), tier.id(),
                    Math.round(context.level() * 10) / 10.0, applied,
                    Math.round(mob.getMaxHealth()),
                    Math.round(mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)));
        }
    }

    /** Forces a mob to be re-scaled, discarding whatever it was given before. */
    public static boolean rescale(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) return false;
        if (!ADConfig.SCALE_PEACEFUL.get() && isPeaceful(mob)) return false;
        DifficultyManager.Context context = DifficultyManager.context(level, mob.position());
        if (context.isEmpty()) return false;
        ScalingCleanup.clear(mob);
        MobTier tier = TierClassifier.classify(mob);
        applyAt(mob, tier, context);
        return true;
    }

    private static boolean isPeaceful(Entity entity) {
        return entity.getType().getCategory() != MobCategory.MONSTER;
    }

    private MobScaler() {}
}
