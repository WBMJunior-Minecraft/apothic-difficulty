package io.github.wbmjunior.apothicdifficulty.registry;

import java.util.List;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import io.github.wbmjunior.apothicdifficulty.refinement.RefinedHeartItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The refinement items.
 *
 * <p>The four hearts differ only in which {@code [refinements]} line they carry; what each one
 * actually grants lives in the config, so the set here is fixed while the rewards are not.
 * Which material refines which heart is decided by the recipes rather than by this class.
 */
public final class ADItems {

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(ApothicDifficulty.MOD_ID);

    /** Prised off scaled mobs; the currency the whole track is paid for in. */
    public static final DeferredItem<Item> HEART_SHARD = ITEMS.registerSimpleItem(
            "heart_shard", new Item.Properties().rarity(Rarity.UNCOMMON));

    /** Shards reassembled: inert until a smithing table refines it into one of the four. */
    public static final DeferredItem<Item> DORMANT_HEART = ITEMS.registerSimpleItem(
            "dormant_heart", new Item.Properties().rarity(Rarity.RARE).stacksTo(16));

    public static final DeferredItem<RefinedHeartItem> HEART_OF_VITALITY = heart("heart_of_vitality");
    public static final DeferredItem<RefinedHeartItem> HEART_OF_MIGHT = heart("heart_of_might");
    public static final DeferredItem<RefinedHeartItem> HEART_OF_WARDING = heart("heart_of_warding");
    public static final DeferredItem<RefinedHeartItem> HEART_OF_VAMPIRISM = heart("heart_of_vampirism");

    private static DeferredItem<RefinedHeartItem> heart(String name) {
        return ITEMS.registerItem(name, properties -> new RefinedHeartItem(name, properties),
                new Item.Properties()
                        .rarity(Rarity.EPIC)
                        .stacksTo(16)
                        .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener(ADItems::onBuildCreativeTabs);
    }

    /**
     * Listed under ingredients rather than behind a tab of its own: six items do not justify
     * another tab, and this is where anyone hunting for a crafting component looks first.
     */
    private static void onBuildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.INGREDIENTS) return;
        for (DeferredItem<? extends Item> item : List.of(HEART_SHARD, DORMANT_HEART,
                HEART_OF_VITALITY, HEART_OF_MIGHT, HEART_OF_WARDING, HEART_OF_VAMPIRISM)) {
            event.accept(item);
        }
    }

    private ADItems() {}
}
