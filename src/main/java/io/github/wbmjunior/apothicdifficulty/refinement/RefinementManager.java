package io.github.wbmjunior.apothicdifficulty.refinement;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The permanent half of progression: stat gains a player keeps.
 *
 * <p>Everything the rest of this mod measures is worn or wielded, and can therefore be taken
 * off. Refinements are the opposite — a slow, additive track that only ever goes up, paid for
 * in shards prised off the mobs that were scaled against you. They deliberately feed the same
 * attribute maths as gear does, so a heavily refined player reads as a stronger player and the
 * world answers accordingly; a pack that would rather they did not can exclude them with
 * {@code ignoredModifiers = ["apothicdifficulty:refinement/*"]}.
 *
 * <p>The stored counts are the single source of truth. Modifiers are rebuilt from them on
 * every login and every respawn rather than trusted from the save, so a config edit takes
 * effect everywhere and a stale modifier cannot outlive the line that created it.
 */
public final class RefinementManager {

    /** Path prefix shared by every modifier this class owns. */
    static final String MODIFIER_PREFIX = "refinement/";

    private static volatile Map<String, Refinement> refinements = Map.of();

    /** Reparses the refinement rules, then brings every online player back in line. */
    public static void reload() {
        Map<String, Refinement> parsed = new LinkedHashMap<>();
        for (String line : ADConfig.REFINEMENTS.get()) {
            Refinement.parse(line).ifPresent(r -> parsed.put(r.id(), r));
        }
        refinements = parsed;
        ShardDrops.reload();
        ApothicDifficulty.LOGGER.info("Loaded {} refinements", parsed.size());

        // Editing the config file in place fires this from the config watcher thread, so the
        // part that touches live players is handed back to the thread that owns them.
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            server.execute(() -> {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    reconcile(player);
                }
            });
        }
    }

    /** The rule behind an item id, or null when the config no longer defines one. */
    public static Refinement get(String id) {
        return refinements.get(id);
    }

    public static Collection<Refinement> all() {
        return refinements.values();
    }

    public static Map<String, Integer> countsOf(Player player) {
        return player.getData(ADAttachments.REFINEMENTS_TYPE);
    }

    public static int countOf(Player player, String id) {
        return countsOf(player).getOrDefault(id, 0);
    }

    /**
     * Records one more heart of the given kind and applies it.
     *
     * @return the player's new total for that refinement
     */
    public static int consume(ServerPlayer player, Refinement refinement) {
        int next = countOf(player, refinement.id()) + 1;
        Map<String, Integer> counts = new HashMap<>(countsOf(player));
        counts.put(refinement.id(), next);
        player.setData(ADAttachments.REFINEMENTS_TYPE, counts);
        refinement.apply(player, next);
        return next;
    }

    /**
     * Rebuilds every refinement modifier on a player from their stored counts.
     *
     * <p>Health is captured and put back afterwards. Rewriting the max-health modifier makes
     * the game clamp current health to whatever the maximum is at that instant, and a player
     * who logs in on forty hearts should not be charged twenty of them for the privilege.
     */
    public static void reconcile(ServerPlayer player) {
        float health = player.getHealth();
        clear(player);
        Map<String, Integer> counts = countsOf(player);
        for (Refinement refinement : refinements.values()) {
            int count = counts.getOrDefault(refinement.id(), 0);
            if (count > 0) refinement.apply(player, count);
        }
        if (health > 0) {
            player.setHealth(Math.min(health, player.getMaxHealth()));
        }
    }

    /**
     * Strips every modifier this class owns, wherever it landed.
     *
     * <p>Done by scanning rather than by consulting the config, so that a refinement removed
     * or repointed at another attribute does not leave its old bonus stranded on the player
     * with nothing left to clean it up.
     */
    @SuppressWarnings("unchecked")
    private static void clear(LivingEntity entity) {
        for (Attribute attribute : BuiltInRegistries.ATTRIBUTE) {
            Holder<Attribute> holder = (Holder<Attribute>) (Holder<?>)
                    BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
            if (!entity.getAttributes().hasAttribute(holder)) continue;
            AttributeInstance instance = entity.getAttribute(holder);
            if (instance == null) continue;
            List<AttributeModifier> ours = new ArrayList<>();
            for (AttributeModifier modifier : instance.getModifiers()) {
                if (isOurs(modifier.id())) ours.add(modifier);
            }
            for (AttributeModifier modifier : ours) {
                instance.removeModifier(modifier);
            }
        }
    }

    private static boolean isOurs(ResourceLocation id) {
        return id != null
                && ApothicDifficulty.MOD_ID.equals(id.getNamespace())
                && id.getPath().startsWith(MODIFIER_PREFIX);
    }

    private RefinementManager() {}
}
