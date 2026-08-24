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
     * Local difficulty at a position.
     *
     * <p>Nearby players are combined with an inverse-distance weighting, so the closest
     * player dominates without a distant one counting for nothing.
     */
    public static double localDifficulty(ServerLevel level, Vec3 pos) {
        double radius = ADConfig.SEARCH_RADIUS.get();
        List<ServerPlayer> players = level.getPlayers(p ->
                !p.isSpectator() && p.position().distanceToSqr(pos) <= radius * radius);

        double weightedDifficulty = 0;
        double weightedPower = 0;
        double totalWeight = 0;
        double nearest = Double.MAX_VALUE;

        for (ServerPlayer player : players) {
            double distance = Math.sqrt(player.position().distanceToSqr(pos));
            nearest = Math.min(nearest, distance);
            double weight = 1.0 / (1.0 + distance / 16.0);
            PlayerPower.Snapshot snap = PlayerPower.of(player);
            weightedDifficulty += snap.difficulty() * weight;
            weightedPower += snap.power() * weight;
            totalWeight += weight;
        }
        if (totalWeight <= 0) {
            return Double.NaN; // nobody in range: caller leaves the mob alone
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
        vars.put("moon_phase", (double) level.getMoonPhase());
        vars.put("day_time", (double) (level.getDayTime() % 24000L));
        vars.put("world_day", (double) (level.getDayTime() / 24000L));

        double value = Expressions.get().localDifficulty(vars);
        return clamp(value);
    }

    public static double clamp(double value) {
        double min = ADConfig.MIN_DIFFICULTY.get();
        double max = ADConfig.MAX_DIFFICULTY.get();
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private DifficultyManager() {}
}
