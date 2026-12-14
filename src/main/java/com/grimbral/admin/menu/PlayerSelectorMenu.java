package com.grimbral.admin.menu;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PlayerSelectorMenu extends ChestMenu {
    private final List<UUID> slotTargets = new ArrayList<>();

    public PlayerSelectorMenu(int syncId, Inventory playerInv, ServerPlayer viewer) {
        super(MenuType.GENERIC_9x3, syncId, playerInv, new SimpleContainer(27), 3);
        List<ServerPlayer> online = viewer.level().getServer().getPlayerList().getPlayers();

        int slot = 0;
        for (ServerPlayer target : online) {
            if (slot >= 27) break;
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(target.getGameProfile()));
            head.set(DataComponents.CUSTOM_NAME, Component.literal(target.getName().getString()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            head.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Clic Izquierdo: Ir hacia este jugador").withStyle(ChatFormatting.AQUA),
                    Component.literal("Clic Derecho: Traer jugador hacia ti").withStyle(ChatFormatting.LIGHT_PURPLE)
            )));
            getContainer().setItem(slot, head);
            slotTargets.add(target.getUUID());
            slot++;
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < slotTargets.size() && player instanceof ServerPlayer sp) {
            UUID targetId = slotTargets.get(slotId);
            ServerPlayer target = sp.level().getServer().getPlayerList().getPlayer(targetId);
            if (target != null && target != sp) {
                if (button == 1) {
                    // Traer jugador hacia el admin
                    ServerLevel dest = (ServerLevel) sp.level();
                    target.teleportTo(dest, sp.getX(), sp.getY(), sp.getZ(), java.util.Set.of(), sp.getYRot(), sp.getXRot(), false);
                    dest.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.1F);
                    sp.sendOverlayMessage(Component.literal("Invocaste a " + target.getName().getString()).withStyle(ChatFormatting.LIGHT_PURPLE));
                } else {
                    // Ir hacia el jugador
                    ServerLevel dest = (ServerLevel) target.level();
                    sp.teleportTo(dest, target.getX(), target.getY(), target.getZ(), java.util.Set.of(), target.getYRot(), target.getXRot(), false);
                    dest.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                    sp.sendOverlayMessage(Component.literal("Teletransportado a " + target.getName().getString()).withStyle(ChatFormatting.AQUA));
                }
            } else if (target == sp) {
                sp.sendOverlayMessage(Component.literal("Ese eres tú mismo.").withStyle(ChatFormatting.GRAY));
            }
            sp.closeContainer();
            return;
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}