package com.grimbral.admin.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class CarryHarnessItem extends Item {
    public CarryHarnessItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand) {
        if (!user.level().isClientSide()) {
            if (entity.isPassenger() && entity.getVehicle() == user) {
                dismountPassenger(user, entity);
            } else if (!user.isVehicle()) {
                entity.startRiding(user, true);
                syncPassengers(user);
                user.level().playSound(null, user.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                user.displayClientMessage(Component.literal("Cargando a " + entity.getName().getString()).withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (!level.isClientSide() && user.isVehicle()) {
            Entity passenger = user.getFirstPassenger();
            if (passenger != null) {
                dismountPassenger(user, passenger);
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    private void dismountPassenger(Player carrier, Entity passenger) {
        passenger.stopRiding();
        syncPassengers(carrier);
        carrier.level().playSound(null, carrier.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1.0F, 0.7F);
        carrier.displayClientMessage(Component.literal("Has bajado a " + passenger.getName().getString()).withStyle(ChatFormatting.YELLOW), true);
    }

    private void syncPassengers(Player carrier) {
        if (carrier instanceof ServerPlayer sp) {
            sp.connection.send(new ClientboundSetPassengersPacket(sp));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Clic derecho en jugador: Lo sienta encima tuyo").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.literal("Clic derecho al aire: Lo baja").withStyle(ChatFormatting.DARK_GRAY));
    }
}