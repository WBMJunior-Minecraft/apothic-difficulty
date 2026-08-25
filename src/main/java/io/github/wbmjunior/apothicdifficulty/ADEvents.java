package io.github.wbmjunior.apothicdifficulty;

import io.github.wbmjunior.apothicdifficulty.diagnostic.DamageProbe;
import io.github.wbmjunior.apothicdifficulty.power.Expressions;
import io.github.wbmjunior.apothicdifficulty.power.PlayerPower;
import io.github.wbmjunior.apothicdifficulty.refinement.RefinementManager;
import io.github.wbmjunior.apothicdifficulty.refinement.ShardDrops;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import io.github.wbmjunior.apothicdifficulty.scaling.MobScaler;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Game-bus hooks: scale mobs as they enter the world, advance accruals once a second, and
 * keep each player's refinement bonuses attached to them across logins and deaths.
 */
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
     * Damage bookkeeping for {@code /apothicdifficulty lasthit}.
     *
     * <p>LOWEST priority is the whole point of the incoming hook: it has to observe the
     * amount after every other mod has had its say, so that the gap between that and the
     * attack's original amount attributes the inflation to other mods rather than to us.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageProbe.onIncoming(event);
    }

    @SubscribeEvent
    public static void onDamageTaken(LivingDamageEvent.Post event) {
        DamageProbe.onPost(event);
    }

    /** Heart shards, rolled against the tier the mob was scaled as. */
    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        ShardDrops.onLivingDrops(event);
    }

    /**
     * Refinement bonuses are rebuilt from the stored counts on login rather than trusted
     * from the save, so that a config edit reaches players who were offline when it happened.
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RefinementManager.reconcile(player);
        }
    }

    /**
     * Respawning builds a fresh player and copies only base attribute values across, which
     * drops every modifier — so the bonuses have to be laid back on here, for a death and for
     * the trip home from the End alike.
     *
     * <p>Health is settled afterwards on purpose. Vanilla has already clamped it against a
     * maximum that did not yet include these hearts, so a player who returned from the End on
     * thirty-eight would otherwise arrive on twenty.
     */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.setData(ADAttachments.REFINEMENTS_TYPE,
                event.getOriginal().getData(ADAttachments.REFINEMENTS_TYPE));
        RefinementManager.reconcile(player);
        player.setHealth(event.isWasDeath()
                ? player.getMaxHealth()
                : Math.min(event.getOriginal().getHealth(), player.getMaxHealth()));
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

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        DamageProbe.forget(event.getEntity().getUUID());
    }

    private ADEvents() {}
}
