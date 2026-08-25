package io.github.wbmjunior.apothicdifficulty;

import io.github.wbmjunior.apothicdifficulty.power.Expressions;
import io.github.wbmjunior.apothicdifficulty.power.PlayerPower;
import io.github.wbmjunior.apothicdifficulty.scaling.MobScaler;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Game-bus hooks: scale mobs as they enter the world, advance accruals once a second. */
public final class ADEvents {

    private static int tickCounter = 0;

    /**
     * Mobs are scaled on join rather than on spawn so that every path is covered —
     * natural spawns, spawners, eggs, and summons alike.
     */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof net.minecraft.world.entity.Mob mob) {
            MobScaler.scale(mob);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!ADConfig.ENABLED.get()) return;
        if (++tickCounter < 20) return;
        tickCounter = 0;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PlayerPower.tickAccrual(player);
        }
    }

    /**
     * Recompile expressions whenever the config is loaded or edited in place.
     *
     * <p>Deliberately not annotated: these take mod-bus events, while this class is
     * registered on the game bus. They are wired up explicitly in the mod constructor.
     */
    public static void onConfigLoad(net.neoforged.fml.event.config.ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == ADConfig.SPEC) Expressions.reload();
    }

    public static void onConfigReload(net.neoforged.fml.event.config.ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == ADConfig.SPEC) Expressions.reload();
    }

    private ADEvents() {}
}
