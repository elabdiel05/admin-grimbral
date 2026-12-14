package com.grimbral.admin.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class HealWandItem extends Item {
    public HealWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand) {
        if (!user.level().isClientSide()) {
            restore(entity, user);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (!level.isClientSide() && user.isShiftKeyDown()) {
            restore(user, user);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private void restore(LivingEntity target, Player healer) {
        target.setHealth(target.getMaxHealth());
        if (target instanceof Player p) {
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(10.0F);
            p.displayClientMessage(Component.literal("Tu vida y energía han sido restauradas.").withStyle(ChatFormatting.GREEN), true);
        }
        if (target.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 1.2, target.getZ(), 12, 0.4, 0.5, 0.4, 0.05);
            sl.playSound(null, target.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.5F);
        }
        healer.displayClientMessage(Component.literal("Curado: " + target.getName().getString() + " (sin reset de efectos)").withStyle(ChatFormatting.AQUA), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Clic derecho en entidad: Curar 100% y comida").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.literal("Mantiene intactos sus efectos activos").withStyle(ChatFormatting.DARK_GREEN));
    }
}