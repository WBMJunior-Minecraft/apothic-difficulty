package io.github.wbmjunior.apothicdifficulty.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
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

/** {@code /apothicdifficulty} — inspect what the mod thinks is going on. */
public final class ADCommand {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("apothicdifficulty")
                .requires(source -> source.hasPermission(2));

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
                    src.sendSuccess(() -> Component.literal(String.format(
                            "%s — offense %.2f, defense %.2f, power %.2f, difficulty %.1f (accrued %.2f)",
                            target.getGameProfile().getName(), snap.offense(), snap.defense(),
                            snap.power(), snap.difficulty(),
                            target.getData(ADAttachments.ACCRUED_TYPE))), false);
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

        root.then(Commands.literal("reload").executes(ctx -> {
            Expressions.reload();
            ctx.getSource().sendSuccess(() -> Component.literal("Apothic Difficulty expressions reloaded."), true);
            return 1;
        }));

        event.getDispatcher().register(root);
        ApothicDifficulty.LOGGER.debug("Registered /apothicdifficulty");
    }

    private ADCommand() {}
}
