package io.github.wbmjunior.apothicdifficulty.power;

import java.util.Map;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import net.minecraft.server.level.ServerPlayer;

/**
 * Computes a player's offence/defence/power scores from their live attributes.
 *
 * <p>Walking every binding is cheap but not free, and mob spawns are frequent, so results
 * are cached on the player and refreshed on the configured interval.
 */
public final class PlayerPower {

    /** Snapshot of one player's derived numbers. */
    public record Snapshot(double offense, double defense, double power, double difficulty,
                           double effectiveHealth, long tick) {}

    /** Returns a cached snapshot, recomputing if it has expired. */
    public static Snapshot of(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Snapshot cached = player.getData(ADAttachments.POWER_CACHE_TYPE);
        if (cached != null && now - cached.tick() < ADConfig.REFRESH_TICKS.get() && now >= cached.tick()) {
            return cached;
        }
        Snapshot fresh = compute(player, now);
        player.setData(ADAttachments.POWER_CACHE_TYPE, fresh);
        return fresh;
    }

    private static Snapshot compute(ServerPlayer player, long now) {
        Expressions ex = Expressions.get();
        Map<String, Double> vars = Expressions.newVars();
        for (AttributeBinding binding : ex.bindings()) {
            vars.put(binding.variable(), binding.valueFor(player));
        }

        DefenseMath.contribute(vars, player, ADConfig.REFERENCE_HIT.get());

        double offense = ex.offense(vars);
        double defense = ex.defense(vars);
        vars.put("offense", offense);
        vars.put("defense", defense);

        double power = ex.power(vars);
        vars.put("power", power);

        vars.put("accrued", player.getData(ADAttachments.ACCRUED_TYPE));
        vars.put("health", (double) player.getHealth());
        vars.put("y", player.getY());
        vars.put("distance_from_spawn", horizontalDistanceFromSpawn(player));
        vars.put("depth_below_64", Math.max(0, 64 - player.getY()));

        double difficulty = ex.playerDifficulty(vars) + CurseAdjustments.totalFor(player);

        if (ADConfig.LOG_EVALUATIONS.get()) {
            ApothicDifficulty.LOGGER.info("{}: offense={} defense={} power={} difficulty={}",
                    player.getGameProfile().getName(),
                    round(offense), round(defense), round(power), round(difficulty));
        }
        return new Snapshot(offense, defense, power, difficulty,
                vars.getOrDefault("effective_health", 20.0), now);
    }

    /** Advances the stored accumulator. Called once per second per player. */
    public static void tickAccrual(ServerPlayer player) {
        Expressions ex = Expressions.get();
        Snapshot snap = of(player);
        Map<String, Double> vars = Expressions.newVars();
        vars.put("accrued", player.getData(ADAttachments.ACCRUED_TYPE));
        vars.put("power", snap.power());
        vars.put("offense", snap.offense());
        vars.put("defense", snap.defense());
        vars.put("health", (double) player.getHealth());
        vars.put("y", player.getY());

        double next = ex.accrual(vars);
        next = Math.max(ADConfig.ACCRUAL_MIN.get(), Math.min(ADConfig.ACCRUAL_MAX.get(), next));
        player.setData(ADAttachments.ACCRUED_TYPE, next);
    }

    public static double horizontalDistanceFromSpawn(ServerPlayer player) {
        var spawn = player.serverLevel().getSharedSpawnPos();
        double dx = player.getX() - spawn.getX();
        double dz = player.getZ() - spawn.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private PlayerPower() {}
}
