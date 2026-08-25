package io.github.wbmjunior.apothicdifficulty.difficulty;

import java.util.List;
import java.util.Map;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.power.Expressions;
import io.github.wbmjunior.apothicdifficulty.power.PlayerPower;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Computes the difficulty that applies at a position, from the players near it. */
public final class DifficultyManager {

    /**
     * The difficulty at a point, together with the player numbers behind it.
     *
     * <p>Elite and boss rules size themselves against the player rather than against the
     * clock, so they need more than the single difficulty figure — the weighted offence and
     * effective health travel with it.
     */
    public record Context(double level, Map<String, Double> vars) {
        public boolean isEmpty() {
            return Double.isNaN(level);
        }
    }

    /**
     * Local difficulty at a position.
     *
     * <p>Nearby players are combined with an inverse-distance weighting, so the closest
     * player dominates without a distant one counting for nothing.
     */
    public static double localDifficulty(ServerLevel level, Vec3 pos) {
        return context(level, pos).level();
    }

    /** Full context: the difficulty plus the player numbers that produced it. */
    public static Context context(ServerLevel level, Vec3 pos) {
        double radius = ADConfig.SEARCH_RADIUS.get();
        List<ServerPlayer> players = level.getPlayers(p ->
                !p.isSpectator() && p.position().distanceToSqr(pos) <= radius * radius);

        double weightedDifficulty = 0;
        double weightedPower = 0;
        double weightedOffense = 0;
        double weightedDefense = 0;
        double weightedEffectiveHealth = 0;
        double totalWeight = 0;
        double nearest = Double.MAX_VALUE;

        for (ServerPlayer player : players) {
            double distance = Math.sqrt(player.position().distanceToSqr(pos));
            nearest = Math.min(nearest, distance);
            double weight = 1.0 / (1.0 + distance / 16.0);
            PlayerPower.Snapshot snap = PlayerPower.of(player);
            weightedDifficulty += snap.difficulty() * weight;
            weightedPower += snap.power() * weight;
            weightedOffense += snap.offense() * weight;
            weightedDefense += snap.defense() * weight;
            weightedEffectiveHealth += snap.effectiveHealth() * weight;
            totalWeight += weight;
        }
        if (totalWeight <= 0) {
            // Nobody in range: the caller leaves the mob alone.
            return new Context(Double.NaN, Map.of());
        }

        BlockPos spawn = level.getSharedSpawnPos();
        double dx = pos.x - spawn.getX();
        double dz = pos.z - spawn.getZ();

        Map<String, Double> vars = Expressions.newVars();
        vars.put("player_difficulty", weightedDifficulty / totalWeight);
        vars.put("power", weightedPower / totalWeight);
        vars.put("local_players", (double) players.size());
        vars.put("nearest_player", nearest);
        vars.put("distance_from_spawn", Math.sqrt(dx * dx + dz * dz));
        vars.put("depth_below_64", Math.max(0, 64 - pos.y));
        vars.put("y", pos.y);
        vars.put("vanilla_difficulty", (double) level.getDifficulty().getId());
        vars.put("difficulty_multiplier", multiplierFor(level));
        vars.put("moon_phase", (double) level.getMoonPhase());
        vars.put("day_time", (double) (level.getDayTime() % 24000L));
        vars.put("world_day", (double) (level.getDayTime() / 24000L));

        double value = clamp(Expressions.get().localDifficulty(vars));

        vars.put("level", value);
        vars.put("player_offense", weightedOffense / totalWeight);
        vars.put("player_defense", weightedDefense / totalWeight);
        vars.put("player_effective_health", weightedEffectiveHealth / totalWeight);
        vars.put("player_power", weightedPower / totalWeight);
        return new Context(value, vars);
    }

    /** The configured multiplier for this world's difficulty setting. */
    public static double multiplierFor(ServerLevel level) {
        String name = level.getDifficulty().getSerializedName().toLowerCase(java.util.Locale.ROOT);
        for (String line : ADConfig.DIFFICULTY_MULTIPLIERS.get()) {
            String[] parts = line.split("=", 2);
            if (parts.length < 2) continue;
            if (!parts[0].trim().toLowerCase(java.util.Locale.ROOT).equals(name)) continue;
            try {
                return Double.parseDouble(parts[1].trim());
            } catch (NumberFormatException e) {
                return 1.0;
            }
        }
        return 1.0;
    }

    public static double clamp(double value) {
        double min = ADConfig.MIN_DIFFICULTY.get();
        double max = ADConfig.MAX_DIFFICULTY.get();
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private DifficultyManager() {}
}
