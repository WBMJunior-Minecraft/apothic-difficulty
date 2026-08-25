package io.github.wbmjunior.apothicdifficulty.refinement;

import java.util.List;

import io.github.wbmjunior.apothicdifficulty.ADConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * A heart that is spent to buy a permanent stat.
 *
 * <p>The item knows only which {@code [refinements]} line it belongs to; what that line grants
 * is config, so retuning the reward — or pointing a heart at a different attribute entirely —
 * never means touching the item, the model or the recipe.
 */
public class RefinedHeartItem extends Item {

    private final String refinementId;

    public RefinedHeartItem(String refinementId, Properties properties) {
        super(properties);
        this.refinementId = refinementId;
    }

    public String refinementId() {
        return refinementId;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer server)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        if (!ADConfig.ENABLED.get() || !ADConfig.REFINEMENTS_ENABLED.get()) {
            return refuse(server, stack, "message.apothicdifficulty.refinement_disabled");
        }
        Refinement refinement = RefinementManager.get(refinementId);
        if (refinement == null || refinement.attribute() == null) {
            return refuse(server, stack, "message.apothicdifficulty.refinement_unavailable");
        }
        int count = RefinementManager.countOf(server, refinementId);
        if (refinement.isExhausted(count)) {
            return refuse(server, stack, "message.apothicdifficulty.refinement_exhausted");
        }

        float maxHealthBefore = server.getMaxHealth();
        int total = RefinementManager.consume(server, refinement);

        // Arriving at a larger maximum on the same number of hearts would read as a penalty,
        // so the gain is handed over filled rather than empty.
        float grown = server.getMaxHealth() - maxHealthBefore;
        if (grown > 0) server.heal(grown);

        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.getCooldowns().addCooldown(this, 20);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
        server.serverLevel().sendParticles(ParticleTypes.HEART,
                player.getX(), player.getY() + 1.2, player.getZ(), 12, 0.5, 0.5, 0.5, 0.0);

        server.displayClientMessage(Component.translatable("message.apothicdifficulty.refined",
                attributeName(refinement), total).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return InteractionResultHolder.success(stack);
    }

    private static InteractionResultHolder<ItemStack> refuse(ServerPlayer player, ItemStack stack, String key) {
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        // Server config, so this is only populated once a world is open; at the title screen
        // there is nothing to read and nothing worth saying.
        if (!ADConfig.SPEC.isLoaded()) return;
        Refinement refinement = RefinementManager.get(refinementId);
        if (refinement == null || refinement.attribute() == null) {
            tooltip.add(Component.translatable("tooltip.apothicdifficulty.unavailable")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        tooltip.add(Component.translatable("tooltip.apothicdifficulty.grants",
                        format(refinement, refinement.stepFrom(0)), attributeName(refinement))
                .withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.translatable("tooltip.apothicdifficulty.permanent")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component attributeName(Refinement refinement) {
        Holder<Attribute> attribute = refinement.attribute();
        return attribute == null
                ? Component.literal(refinement.attributeId().toString())
                : Component.translatable(attribute.value().getDescriptionId());
    }

    /** {@code +2}, or {@code +5%} for the multiplying operations. */
    private static String format(Refinement refinement, double amount) {
        if (refinement.operation() == AttributeModifier.Operation.ADD_VALUE) {
            return number(amount);
        }
        return number(amount * 100) + "%";
    }

    private static String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0e-6) {
            return String.format("%+d", Math.round(value));
        }
        String text = String.format("%+.2f", value);
        while (text.endsWith("0")) text = text.substring(0, text.length() - 1);
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }
}
