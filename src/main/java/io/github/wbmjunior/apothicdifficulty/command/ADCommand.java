package io.github.wbmjunior.apothicdifficulty.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.diagnostic.DamageProbe;
import io.github.wbmjunior.apothicdifficulty.difficulty.DifficultyManager;
import io.github.wbmjunior.apothicdifficulty.power.Expressions;
import io.github.wbmjunior.apothicdifficulty.power.PlayerPower;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /apothicdifficulty} — inspect what the mod thinks is going on.
 *
 * <p>The lookups are readable by anyone. Difficulty here is derived from a player's own
 * gear, so letting them see the derivation is the difference between a system that feels
 * responsive and one that feels capricious. Only {@code reload}, which changes server
 * state, is restricted.
 */
public final class ADCommand {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        // Open to everyone: the lookups are read-only and answer the question players
        // actually have, which is why the mobs around them are as hard as they are. A
        // difficulty system that cannot be inspected just looks arbitrary.
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("apothicdifficulty");

        root.then(Commands.literal("here").executes(ctx -> {
            CommandSourceStack src = ctx.getSource();
            double level = DifficultyManager.localDifficulty(src.getLevel(), src.getPosition());
            src.sendSuccess(() -> Component.literal(Double.isNaN(level)
                    ? "No players in range; mobs here are left unscaled."
                    : String.format("Local difficulty here: %.1f", level)), false);
            return 1;
        }));

        root.then(Commands.literal("player")
                .then(Commands.argument("target", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                    PlayerPower.Snapshot snap = PlayerPower.of(target);
                    CommandSourceStack src = ctx.getSource();
                    // Report the local figure alongside the personal one. The world's
                    // difficulty setting only enters at the local stage, so showing just the
                    // player number makes the setting look like it does nothing.
                    double local = DifficultyManager.localDifficulty(target.serverLevel(), target.position());
                    double multiplier = DifficultyManager.multiplierFor(target.serverLevel());
                    String setting = target.serverLevel().getDifficulty().getSerializedName();
                    src.sendSuccess(() -> Component.literal(String.format(
                            "%s — offense %.2f, defense %.2f, power %.2f",
                            target.getGameProfile().getName(), snap.offense(), snap.defense(), snap.power())), false);
                    src.sendSuccess(() -> Component.literal(String.format(
                            "  player difficulty %.1f (accrued %.2f) — before the world setting",
                            snap.difficulty(), target.getData(ADAttachments.ACCRUED_TYPE))), false);
                    src.sendSuccess(() -> Component.literal(String.format(
                            "  local difficulty %.1f here — %s x%.2f applied, this is what mobs use",
                            local, setting, multiplier)), false);
                    // The permanent track is folded into the numbers above rather than shown
                    // beside them, so spell out what is behind that share of the total.
                    String refined = describeRefinements(target);
                    if (refined != null) {
                        src.sendSuccess(() -> Component.literal("  refined: " + refined), false);
                    }
                    return 1;
                })));

        // Diagnostic: shows every attribute modifier on a player, with ids, so the
        // exclusion and adjustment lists can be written against what is really there.
        root.then(Commands.literal("modifiers")
                .then(Commands.argument("target", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
                    CommandSourceStack src = ctx.getSource();
                    int[] shown = {0};
                    for (var attribute : net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE) {
                        var holder = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE
                                .wrapAsHolder(attribute);
                        if (!target.getAttributes().hasAttribute(holder)) continue;
                        var lines = io.github.wbmjunior.apothicdifficulty.power.ModifierFilter
                                .describeModifiers(target, holder);
                        if (lines.isEmpty()) continue;
                        var id = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getKey(attribute);
                        src.sendSuccess(() -> Component.literal("§e" + id), false);
                        for (String line : lines) {
                            shown[0]++;
                            src.sendSuccess(() -> Component.literal("  §7" + line), false);
                        }
                    }
                    src.sendSuccess(() -> Component.literal(shown[0] + " modifier(s) total"), false);
                    return 1;
                })));

        // Rescale: discard existing scaling nearby and redo it under current settings.
        root.then(Commands.literal("rescale")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("radius", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(1, 512))
                        .executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            double radius = com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(ctx, "radius");
                            var pos = src.getPosition();
                            int done = 0;
                            for (var entity : src.getLevel().getEntities( (net.minecraft.world.entity.Entity) null,
                                    new net.minecraft.world.phys.AABB(pos.x-radius, pos.y-radius, pos.z-radius,
                                            pos.x+radius, pos.y+radius, pos.z+radius),
                                    e -> e instanceof net.minecraft.world.entity.Mob)) {
                                if (io.github.wbmjunior.apothicdifficulty.scaling.MobScaler
                                        .rescale((net.minecraft.world.entity.Mob) entity)) done++;
                            }
                            final int count = done;
                            src.sendSuccess(() -> Component.literal("Re-scaled " + count + " mob(s)."), true);
                            return 1;
                        })));

        // Reload stays restricted: it recompiles server-side state and is the one
        // subcommand here that changes anything.
        // Reading back a hit you just took is the one diagnostic a player cannot get any
        // other way: the mob's attack_damage attribute is visible, but what multiplied it
        // on the way in is not.
        root.then(Commands.literal("lasthit")
                .executes(ctx -> reportHits(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> reportHits(ctx.getSource(), EntityArgument.getPlayer(ctx, "target")))));

        root.then(Commands.literal("reload")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> {
            Expressions.reload();
            ctx.getSource().sendSuccess(() -> Component.literal("Apothic Difficulty expressions reloaded."), true);
            return 1;
        }));

        event.getDispatcher().register(root);
        ApothicDifficulty.LOGGER.debug("Registered /apothicdifficulty");
    }

    /** Hearts taken so far, or null when the player has none. */
    /**
     * Prints the recorded hits newest first. The line that matters is the middle one: if
     * "after other mods" differs from "raw", something outside this mod is multiplying the
     * attack, and the ratio names how much.
     */
    private static int reportHits(CommandSourceStack src, ServerPlayer target) {
        var hits = DamageProbe.recent(target.getUUID());
        if (hits.isEmpty()) {
            src.sendSuccess(() -> Component.literal(
                    target.getGameProfile().getName() + " has taken no damage since the server started."), false);
            return 0;
        }
        src.sendSuccess(() -> Component.literal(
                "Last " + hits.size() + " hits on " + target.getGameProfile().getName() + ":"), false);
        int n = 0;
        for (DamageProbe.Hit hit : hits) {
            final int index = ++n;
            src.sendSuccess(() -> Component.literal(String.format(
                    "  %d. %s (%s)", index, hit.attacker(), hit.damageType())), false);
            src.sendSuccess(() -> Component.literal(String.format(
                    "     raw %.2f -> after other mods %.2f (x%.2f) -> dealt %.2f",
                    hit.raw(), hit.afterOtherMods(), hit.inflation(), hit.finalDamage())), false);
            src.sendSuccess(() -> Component.literal(String.format(
                    "     mitigated: armor %.2f, enchants %.2f, effects %.2f, absorption %.2f, innate %.2f",
                    hit.armor(), hit.enchantments(), hit.mobEffects(),
                    hit.absorption(), hit.innateResistance())), false);
            src.sendSuccess(() -> Component.literal(String.format(
                    "     health %.1f -> %.1f", hit.healthBefore(), hit.healthAfter())), false);
        }
        return 1;
    }

    private static String describeRefinements(ServerPlayer player) {
        var counts = io.github.wbmjunior.apothicdifficulty.refinement.RefinementManager.countsOf(player);
        if (counts.isEmpty()) return null;
        return counts.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + " x" + entry.getValue())
                .reduce((a, b) -> a + ", " + b)
                .orElse(null);
    }

    private ADCommand() {}
}
