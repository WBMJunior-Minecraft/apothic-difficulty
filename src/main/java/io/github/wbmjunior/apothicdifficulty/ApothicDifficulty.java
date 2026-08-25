package io.github.wbmjunior.apothicdifficulty;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.wbmjunior.apothicdifficulty.command.ADCommand;
import io.github.wbmjunior.apothicdifficulty.registry.ADAttachments;
import io.github.wbmjunior.apothicdifficulty.registry.ADItems;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Difficulty scaling driven by what players actually have equipped.
 *
 * <p>Because every gear mod worth the name applies its bonuses as attribute modifiers,
 * reading a player's live attributes captures affixes, gems, curios, jewellery and relics
 * without knowing anything about the mods that added them.
 */
@Mod(ApothicDifficulty.MOD_ID)
public final class ApothicDifficulty {

    public static final String MOD_ID = "apothicdifficulty";
    public static final Logger LOGGER = LoggerFactory.getLogger("Apothic Difficulty");

    public ApothicDifficulty(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, ADConfig.SPEC);
        ADAttachments.register(modBus);
        ADItems.register(modBus);
        modBus.addListener(ADEvents::onConfigLoad);
        modBus.addListener(ADEvents::onConfigReload);
        NeoForge.EVENT_BUS.register(ADEvents.class);
        NeoForge.EVENT_BUS.register(ADCommand.class);
    }
}
