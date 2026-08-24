package io.github.wbmjunior.apothicdifficulty.scaling;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.difficulty.DifficultyManager;
import io.github.wbmjunior.apothicdifficulty.power.Expressions;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;

/** Applies the configured scaling rules to a mob. */
public final class MobScaler {

    /**
     * Scales a mob for the difficulty at its position.
     *
     * @return the difficulty applied, or NaN if the mob was left alone
     */
    public static double scale(Mob mob) {
        if (!ADConfig.ENABLED.get()) return Double.NaN;
        if (!(mob.level() instanceof ServerLevel level)) return Double.NaN;
        if (!ADConfig.SCALE_PEACEFUL.get() && isPeaceful(mob)) return Double.NaN;
        if (mob.hasData(ADAttachments.MOB_LEVEL_TYPE)
                && !Double.isNaN(mob.getData(ADAttachments.MOB_LEVEL_TYPE))) {
            return Double.NaN; // already scaled, and the value persists across reloads
        }

        double level0 = DifficultyManager.localDifficulty(level, mob.position());
        if (Double.isNaN(level0)) return Double.NaN;

        applyAt(mob, level0);
        return level0;
    }

    /** Applies every rule at an explicit difficulty, healing the mob to its new maximum. */
    public static void applyAt(LivingEntity mob, double level) {
        int applied = 0;
        for (ScalingRule rule : Expressions.get().scalingRules()) {
            if (rule.apply(mob, level)) applied++;
        }
        mob.setHealth(mob.getMaxHealth());
        mob.setData(ADAttachments.MOB_LEVEL_TYPE, level);

        if (ADConfig.LOG_EVALUATIONS.get()) {
            ApothicDifficulty.LOGGER.info("Scaled {} to level {} ({} modifiers)",
                    mob.getType().getDescriptionId(), Math.round(level * 10) / 10.0, applied);
        }
    }

    private static boolean isPeaceful(Entity entity) {
        MobCategory category = entity.getType().getCategory();
        return category != MobCategory.MONSTER;
    }

    private MobScaler() {}
}
