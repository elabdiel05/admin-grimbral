package com.grimbral.admin.auction;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.bank.BankState;
import com.grimbral.admin.block.ExhibidorBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;

public class AuctionManager {
    private static boolean active = false;
    private static ResourceKey<Level> exhibidorDim = null;
    private static BlockPos exhibidorPos = null;
    private static ItemStack auctionedItem = ItemStack.EMPTY;

    private static int minimumBid = 1;
    private static int currentBid = 0;
    private static UUID highestBidderUuid = null;
    private static String highestBidderName = null;

    public static void setMinimumBid(int min) {
        minimumBid = Math.max(1, min);
    }

    public static int getMinimumBid() {
        return minimumBid;
    }

    public static boolean isActive() {
        return active;
    }

    public static synchronized boolean handleJudgeHammerClick(ServerPlayer admin, ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof ExhibidorBlockEntity be)) {
            return false;
        }

        if (active) {
            if (exhibidorPos != null && !exhibidorPos.equals(pos)) {
                admin.sendSystemMessage(Component.literal("Ya hay una subasta activa en otro Exhibidor. Ciérrala primero.")
                        .withStyle(ChatFormatting.RED));
                return true;
            }
            closeAuction(level, pos);
            return true;
        }

        ItemStack displayStack = be.getDisplayedItem();
        if (displayStack.isEmpty()) {
            admin.sendSystemMessage(Component.literal("Coloca primero un objeto en el Exhibidor antes de usar el Martillo.")
                    .withStyle(ChatFormatting.RED));
            return true;
        }

        active = true;
        exhibidorDim = level.dimension();
        exhibidorPos = pos.immutable();
        auctionedItem = displayStack.copy();
        currentBid = 0;
        highestBidderUuid = null;
        highestBidderName = null;

        level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 2.0F, 1.1F);
        MinecraftServer server = level.getServer();
        if (server != null) {
            Component itemName = auctionedItem.getHoverName().copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("🔨 SUBASTA INICIADA: ")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                            .append(itemName)
                            .append(Component.literal(" (x" + auctionedItem.getCount() + ")").withStyle(ChatFormatting.YELLOW))
                            .append(Component.literal(" — Iniciamos con " + minimumBid + " KI")
                                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)),
                    false
            );
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("Escribe únicamente un número en el chat para pujar (ej: " + minimumBid + ")")
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                    false
            );
        }
        return true;
    }

    private static void closeAuction(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 2.5F, 0.9F);

        if (server != null) {
            if (highestBidderName != null && currentBid >= minimumBid) {
                server.getPlayerList().broadcastSystemMessage(
                        Component.literal("🔨 ¡VENDIDO A " + highestBidderName.toUpperCase() + " POR " + currentBid + " KI! 🔨")
                                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                        false
                );
                for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                    sp.sendOverlayMessage(Component.literal("VENDIDO A " + highestBidderName + " POR " + currentBid + " KI")
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
                }
            } else {
                server.getPlayerList().broadcastSystemMessage(
                        Component.literal("🔨 Subasta cerrada sin pujas válidas.")
                                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD),
                        false
                );
            }
        }

        active = false;
        exhibidorDim = null;
        exhibidorPos = null;
        auctionedItem = ItemStack.EMPTY;
        currentBid = 0;
        highestBidderUuid = null;
        highestBidderName = null;
    }

    public static long getPlayerTotalKi(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        long bankTotal = (server != null) ? BankState.get(server).getTotalKiValue(player.getUUID()) : 0L;
        long invTotal = 0L;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.is(AdminGrimbralMod.KI_GOLD)) invTotal += st.getCount();
            else if (st.is(AdminGrimbralMod.KI_PURPLE)) invTotal += st.getCount() * 100L;
            else if (st.is(AdminGrimbralMod.KI_BLACK)) invTotal += st.getCount() * 1000L;
        }
        return bankTotal + invTotal;
    }

    public static synchronized boolean tryProcessChatBid(ServerPlayer bidder, String rawMessage) {
        if (!active) return false;
        String trimmed = rawMessage.trim();
        if (!trimmed.matches("\\d+")) {
            return false;
        }

        int bid;
        try {
            bid = Integer.parseInt(trimmed);
        } catch (NumberFormatException e) {
            return true;
        }

        int required = (highestBidderUuid == null) ? minimumBid : (currentBid + 1);
        if (bid < required) {
            bidder.sendSystemMessage(Component.literal("Tu puja debe ser de al menos " + required + " KI.")
                    .withStyle(ChatFormatting.RED));
            return true;
        }

        long available = getPlayerTotalKi(bidder);
        if (!bidder.isCreative() && available < bid) {
            bidder.sendSystemMessage(Component.literal("Fondos insuficientes: solo tienes " + available + " KI entre inventario y banco.")
                    .withStyle(ChatFormatting.RED));
            return true;
        }

        currentBid = bid;
        highestBidderUuid = bidder.getUUID();
        highestBidderName = bidder.getName().getString();

        MinecraftServer server = bidder.level().getServer();
        if (server != null) {
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("Puja " + highestBidderName + " a " + currentBid + " KI")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    false
            );
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                sp.sendOverlayMessage(Component.literal("Puja " + highestBidderName + " a " + currentBid + " KI")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
        return true;
    }

    public static void forceStop(MinecraftServer server) {
        active = false;
        exhibidorDim = null;
        exhibidorPos = null;
        auctionedItem = ItemStack.EMPTY;
        currentBid = 0;
        highestBidderUuid = null;
        highestBidderName = null;
    }
}