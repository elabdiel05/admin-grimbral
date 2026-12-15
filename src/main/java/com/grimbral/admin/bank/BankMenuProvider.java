package com.grimbral.admin.bank;

import com.grimbral.admin.AdminGrimbralMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

public class BankMenuProvider {
    public static void openATM(ServerPlayer player, int tab, int goldW, int purpW, int blkW, int casW) {
        MinecraftServer server = player.level().getServer();
        BankState state = BankState.get(server);
        long gold = state.getBalance(player.getUUID(), "gold");
        long purp = state.getBalance(player.getUUID(), "purple");
        long blk = state.getBalance(player.getUUID(), "black");
        long cas = state.getBalance(player.getUUID(), "casino");

        SimpleContainer container = new SimpleContainer(27);

        ItemStack header = new ItemStack(Items.NETHER_STAR);
        header.set(DataComponents.CUSTOM_NAME, Component.literal("SALDO: " + blk + "⬛ | " + purp + "🟪 | " + gold + "🟨 | " + cas + "🟧")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        container.setItem(4, header);

        ItemStack btnIng = new ItemStack(Items.HOPPER);
        btnIng.set(DataComponents.CUSTOM_NAME, Component.literal("▶ INGRESAR DINERO").withStyle(tab == 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(1, btnIng);

        ItemStack btnRet = new ItemStack(Items.DISPENSER);
        btnRet.set(DataComponents.CUSTOM_NAME, Component.literal("▶ SACAR DINERO").withStyle(tab == 1 ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(2, btnRet);

        ItemStack btnConv = new ItemStack(Items.CRAFTER);
        btnConv.set(DataComponents.CUSTOM_NAME, Component.literal("▶ CONVERTIR DIVISAS").withStyle(tab == 2 ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(6, btnConv);

        ItemStack btnTrans = new ItemStack(Items.PLAYER_HEAD);
        btnTrans.set(DataComponents.CUSTOM_NAME, Component.literal("▶ TRANSFERIR").withStyle(tab == 3 ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(7, btnTrans);

        if (tab == 0) {
            ItemStack slotHint = new ItemStack(Items.LIGHT_GRAY_STAINED_GLASS_PANE);
            slotHint.set(DataComponents.CUSTOM_NAME, Component.literal("Coloca tus monedas KI aquí para ingresarlas").withStyle(ChatFormatting.AQUA));
            container.setItem(12, slotHint);
            container.setItem(13, ItemStack.EMPTY);
            container.setItem(14, slotHint);
        } else if (tab == 1) {
            addWithdrawControl(container, 10, AdminGrimbralMod.KI_BLACK, blkW, "Negras");
            addWithdrawControl(container, 12, AdminGrimbralMod.KI_PURPLE, purpW, "Moradas");
            addWithdrawControl(container, 14, AdminGrimbralMod.KI_GOLD, goldW, "Doradas");
            addWithdrawControl(container, 16, AdminGrimbralMod.KI_CASINO, casW, "Casino");

            ItemStack confirm = new ItemStack(Items.EMERALD_BLOCK);
            confirm.set(DataComponents.CUSTOM_NAME, Component.literal("CONFIRMAR RETIRO").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            container.setItem(22, confirm);
        } else if (tab == 2) {
            addConv(container, 10, "100 Doradas ➔ 1 Morada", Items.GOLD_BLOCK);
            addConv(container, 11, "1 Morada ➔ 100 Doradas", Items.AMETHYST_BLOCK);
            addConv(container, 12, "100 Moradas ➔ 1 Negra", Items.NETHERITE_BLOCK);
            addConv(container, 13, "1 Negra ➔ 10 Moradas", Items.OBSIDIAN);
            addConv(container, 14, "1 Negra ➔ 1000 Doradas", Items.RAW_GOLD_BLOCK);
            addConv(container, 15, "1 Dorada ➔ 5 Casino", Items.COPPER_BLOCK);
            addConv(container, 16, "1 Morada ➔ 500 Casino", Items.REDSTONE_BLOCK);
        } else if (tab == 3 && server != null) {
            int slotIdx = 10;
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                if (sp != player && sp.gameMode.getGameModeForPlayer() == GameType.SURVIVAL) {
                    ItemStack head = new ItemStack(Items.PLAYER_HEAD);
                    head.set(DataComponents.CUSTOM_NAME, Component.literal("Transferir 10 Doradas a: " + sp.getName().getString()).withStyle(ChatFormatting.YELLOW));
                    container.setItem(slotIdx++, head);
                    if (slotIdx >= 17) break;
                }
            }
        }

        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, container, 3) {
                    @Override
                    public void clicked(int slotId, int button, ContainerInput inputType, Player p) {
                        if (slotId < 0 || slotId >= 27) {
                            super.clicked(slotId, button, inputType, p);
                            return;
                        }
                        if (!(p instanceof ServerPlayer sp)) return;
                        MinecraftServer srv = sp.level().getServer();
                        BankState bs = BankState.get(srv);

                        if (slotId == 1) { openATM(sp, 0, 0, 0, 0, 0); return; }
                        if (slotId == 2) { openATM(sp, 1, 0, 0, 0, 0); return; }
                        if (slotId == 6) { openATM(sp, 2, 0, 0, 0, 0); return; }
                        if (slotId == 7) { openATM(sp, 3, 0, 0, 0, 0); return; }

                        if (tab == 0 && slotId == 13) {
                            super.clicked(slotId, button, inputType, p);
                            ItemStack dep = container.getItem(13);
                            if (!dep.isEmpty()) {
                                String type = null;
                                if (dep.is(AdminGrimbralMod.KI_GOLD)) type = "gold";
                                else if (dep.is(AdminGrimbralMod.KI_PURPLE)) type = "purple";
                                else if (dep.is(AdminGrimbralMod.KI_BLACK)) type = "black";
                                else if (dep.is(AdminGrimbralMod.KI_CASINO)) type = "casino";

                                if (type != null) {
                                    bs.addBalance(sp.getUUID(), type, dep.getCount());
                                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                                    container.setItem(13, ItemStack.EMPTY);
                                    openATM(sp, 0, 0, 0, 0, 0);
                                }
                            }
                            return;
                        }

                        if (tab == 1) {
                            if (slotId == 1) { openATM(sp, 1, goldW, purpW, Math.max(0, blkW - 1), casW); return; }
                            if (slotId == 19) { openATM(sp, 1, goldW, purpW, (int) Math.min(blk, blkW + 1), casW); return; }
                            if (slotId == 3) { openATM(sp, 1, goldW, Math.max(0, purpW - 1), blkW, casW); return; }
                            if (slotId == 21) { openATM(sp, 1, goldW, (int) Math.min(purp, purpW + 1), blkW, casW); return; }
                            if (slotId == 5) { openATM(sp, 1, Math.max(0, goldW - 1), purpW, blkW, casW); return; }
                            if (slotId == 23) { openATM(sp, 1, (int) Math.min(gold, goldW + 1), purpW, blkW, casW); return; }
                            if (slotId == 7) { openATM(sp, 1, goldW, purpW, blkW, Math.max(0, casW - 1)); return; }
                            if (slotId == 25) { openATM(sp, 1, goldW, purpW, blkW, (int) Math.min(cas, casW + 1)); return; }

                            if (slotId == 22) {
                                if (blkW > 0 && bs.removeBalance(sp.getUUID(), "black", blkW)) sp.getInventory().add(new ItemStack(AdminGrimbralMod.KI_BLACK, blkW));
                                if (purpW > 0 && bs.removeBalance(sp.getUUID(), "purple", purpW)) sp.getInventory().add(new ItemStack(AdminGrimbralMod.KI_PURPLE, purpW));
                                if (goldW > 0 && bs.removeBalance(sp.getUUID(), "gold", goldW)) sp.getInventory().add(new ItemStack(AdminGrimbralMod.KI_GOLD, goldW));
                                if (casW > 0 && bs.removeBalance(sp.getUUID(), "casino", casW)) sp.getInventory().add(new ItemStack(AdminGrimbralMod.KI_CASINO, casW));
                                sp.level().playSound(null, sp.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0F, 1.0F);
                                openATM(sp, 1, 0, 0, 0, 0);
                                return;
                            }
                        }

                        if (tab == 2) {
                            if (slotId == 10 && bs.removeBalance(sp.getUUID(), "gold", 100)) { bs.addBalance(sp.getUUID(), "purple", 1); sound(sp); }
                            if (slotId == 11 && bs.removeBalance(sp.getUUID(), "purple", 1)) { bs.addBalance(sp.getUUID(), "gold", 100); sound(sp); }
                            if (slotId == 12 && bs.removeBalance(sp.getUUID(), "purple", 100)) { bs.addBalance(sp.getUUID(), "black", 1); sound(sp); }
                            if (slotId == 13 && bs.removeBalance(sp.getUUID(), "black", 1)) { bs.addBalance(sp.getUUID(), "purple", 10); sound(sp); }
                            if (slotId == 14 && bs.removeBalance(sp.getUUID(), "black", 1)) { bs.addBalance(sp.getUUID(), "gold", 1000); sound(sp); }
                            if (slotId == 15 && bs.removeBalance(sp.getUUID(), "gold", 1)) { bs.addBalance(sp.getUUID(), "casino", 5); sound(sp); }
                            if (slotId == 16 && bs.removeBalance(sp.getUUID(), "purple", 1)) { bs.addBalance(sp.getUUID(), "casino", 500); sound(sp); }
                            openATM(sp, 2, 0, 0, 0, 0);
                            return;
                        }

                        if (tab == 3 && slotId >= 10 && slotId < 17 && srv != null) {
                            ItemStack targetHead = container.getItem(slotId);
                            if (!targetHead.isEmpty()) {
                                String name = targetHead.getHoverName().getString().replace("Transferir 10 Doradas a: ", "");
                                ServerPlayer target = srv.getPlayerList().getPlayerByName(name);
                                if (target != null && bs.removeBalance(sp.getUUID(), "gold", 10)) {
                                    bs.addBalance(target.getUUID(), "gold", 10);
                                    sp.sendSystemMessage(Component.literal("Transferiste 10 KI Doradas a " + name).withStyle(ChatFormatting.GREEN));
                                    target.sendSystemMessage(Component.literal("Recibiste 10 KI Doradas de " + sp.getName().getString()).withStyle(ChatFormatting.GOLD));
                                    sound(sp);
                                    sound(target);
                                    openATM(sp, 3, 0, 0, 0, 0);
                                }
                            }
                        }
                    }

                    @Override
                    public ItemStack quickMoveStack(Player p, int index) {
                        return ItemStack.EMPTY;
                    }

                    private void sound(ServerPlayer sp) {
                        sp.level().playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0F, 1.3F);
                    }
                },
                Component.literal("BANCO GRIMBRAL — ATM")
        ));
    }

    private static void addWithdrawControl(SimpleContainer c, int slot, Item item, int current, String name) {
        ItemStack down = new ItemStack(Items.ARROW);
        down.set(DataComponents.CUSTOM_NAME, Component.literal("▼ Bajar cantidad (-1)").withStyle(ChatFormatting.RED));
        c.setItem(slot - 9, down);

        ItemStack info = new ItemStack(item);
        info.set(DataComponents.CUSTOM_NAME, Component.literal("Retirar " + name + ": " + current).withStyle(ChatFormatting.GOLD));
        c.setItem(slot, info);

        ItemStack up = new ItemStack(Items.ARROW);
        up.set(DataComponents.CUSTOM_NAME, Component.literal("▲ Subir cantidad (+1)").withStyle(ChatFormatting.GREEN));
        c.setItem(slot + 9, up);
    }

    private static void addConv(SimpleContainer c, int slot, String text, Item icon) {
        ItemStack item = new ItemStack(icon);
        item.set(DataComponents.CUSTOM_NAME, Component.literal(text).withStyle(ChatFormatting.AQUA));
        c.setItem(slot, item);
    }
}