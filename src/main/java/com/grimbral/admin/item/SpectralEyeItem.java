package com.grimbral.admin.item;

import com.grimbral.admin.state.GrimbralServerState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class SpectralEyeItem extends Item {
    public SpectralEyeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            GrimbralServerState state = GrimbralServerState.get(sp.getServer());
            boolean active = state.toggleSpectral(sp.getUUID(), sp.getServer());
            if (active) {
                sp.setSilent(true);
                sp.displayClientMessage(Component.literal("Ojo Espectral ACTIVADO: Invisibilidad absoluta.").withStyle(ChatFormatting.DARK_AQUA), true);
                level.playSound(null, sp.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 0.6F);
            } else {
                sp.removeEffect(MobEffects.INVISIBILITY);
                sp.setSilent(false);
                sp.displayClientMessage(Component.literal("Ojo Espectral DESACTIVADO.").withStyle(ChatFormatting.GRAY), true);
                level.playSound(null, sp.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.8F, 1.2F);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Oculta modelo, armadura, ítems, partículas y pasos").withStyle(ChatFormatting.GRAY));
    }
}