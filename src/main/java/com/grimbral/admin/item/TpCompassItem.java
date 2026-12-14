package com.grimbral.admin.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class TpCompassItem extends Item {
    public TpCompassItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (!level.isClientSide() && user instanceof ServerPlayer admin && level instanceof ServerLevel serverLevel) {
            List<ServerPlayer> targets = serverLevel.getServer().getPlayerList().getPlayers().stream()
                    .filter(p -> !p.getUUID().equals(admin.getUUID()) && !p.isSpectator())
                    .sorted(Comparator.comparing(p -> p.getName().getString()))
                    .toList();

            if (targets.isEmpty()) {
                admin.displayClientMessage(Component.literal("No hay otros jugadores conectados.").withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }

            ServerPlayer target = targets.stream()
                    .filter(p -> admin.hasLineOfSight(p) && admin.distanceTo(p) < 64.0)
                    .min(Comparator.comparingDouble(admin::distanceTo))
                    .orElse(targets.get((int) ((level.getGameTime() / 20) % targets.size())));

            if (admin.isShiftKeyDown()) {
                target.teleportTo(serverLevel, admin.getX(), admin.getY(), admin.getZ(), Set.of(), admin.getYRot(), admin.getXRot(), false);
                serverLevel.playSound(null, admin.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.8F);
                admin.displayClientMessage(Component.literal("Has traído a " + target.getName().getString()).withStyle(ChatFormatting.DARK_PURPLE), true);
            } else {
                ServerLevel targetLevel = target.serverLevel();
                admin.teleportTo(targetLevel, target.getX(), target.getY(), target.getZ(), Set.of(), target.getYRot(), target.getXRot(), false);
                targetLevel.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.2F);
                admin.displayClientMessage(Component.literal("Teletransportado hacia " + target.getName().getString()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Clic derecho: Ir hacia jugador").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.literal("Shift + Clic derecho: Traer jugador").withStyle(ChatFormatting.DARK_GRAY));
    }
}