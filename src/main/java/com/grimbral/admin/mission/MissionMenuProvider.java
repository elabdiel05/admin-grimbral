package com.grimbral.admin.mission;

import com.grimbral.admin.AdminGrimbralMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class MissionMenuProvider {
    public static void openCreator(ServerPlayer admin, String type, int amount, int hours, String targetId) {
        SimpleContainer container = new SimpleContainer(27);

        ItemStack tCrear = new ItemStack(Items.CRAFTING_TABLE);
        tCrear.set(DataComponents.CUSTOM_NAME, Component.literal("▶ CREAR").withStyle(type.equals("crear") ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(0, tCrear);

        ItemStack tMatar = new ItemStack(Items.NETHERITE_SWORD);
        tMatar.set(DataComponents.CUSTOM_NAME, Component.literal("▶ MATAR").withStyle(type.equals("matar") ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(1, tMatar);

        ItemStack tMinar = new ItemStack(Items.NETHERITE_PICKAXE);
        tMinar.set(DataComponents.CUSTOM_NAME, Component.literal("▶ MINAR").withStyle(type.equals("minar") ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(2, tMinar);

        ItemStack tObtener = new ItemStack(Items.CHEST);
        tObtener.set(DataComponents.CUSTOM_NAME, Component.literal("▶ OBTENER").withStyle(type.equals("obtener") ? ChatFormatting.GREEN : ChatFormatting.GRAY, ChatFormatting.BOLD));
        container.setItem(3, tObtener);

        ItemStack tActivas = new ItemStack(Items.COMPASS);
        tActivas.set(DataComponents.CUSTOM_NAME, Component.literal("▶ VER MISIONES ACTIVAS").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        container.setItem(5, tActivas);

        // Control de Cantidad
        ItemStack cDown = new ItemStack(Items.REDSTONE);
        cDown.set(DataComponents.CUSTOM_NAME, Component.literal("▼ Bajar cantidad (-10)").withStyle(ChatFormatting.RED));
        container.setItem(10, cDown);

        ItemStack cInfo = new ItemStack(Items.PAPER);
        cInfo.set(DataComponents.CUSTOM_NAME, Component.literal("Cantidad: " + amount).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        container.setItem(11, cInfo);

        ItemStack cUp = new ItemStack(Items.EMERALD);
        cUp.set(DataComponents.CUSTOM_NAME, Component.literal("▲ Subir cantidad (+10)").withStyle(ChatFormatting.GREEN));
        container.setItem(12, cUp);

        // Control de Horas
        ItemStack hDown = new ItemStack(Items.REDSTONE);
        hDown.set(DataComponents.CUSTOM_NAME, Component.literal("▼ Bajar duración (-1h)").withStyle(ChatFormatting.RED));
        container.setItem(14, hDown);

        ItemStack hInfo = new ItemStack(Items.CLOCK);
        hInfo.set(DataComponents.CUSTOM_NAME, Component.literal("Duración: " + hours + " horas").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        container.setItem(15, hInfo);

        ItemStack hUp = new ItemStack(Items.EMERALD);
        hUp.set(DataComponents.CUSTOM_NAME, Component.literal("▲ Subir duración (+1h)").withStyle(ChatFormatting.GREEN));
        container.setItem(16, hUp);

        // Botón Recompensa y Lanzar
        ItemStack btnReward = new ItemStack(Items.CHEST_MINECART);
        btnReward.set(DataComponents.CUSTOM_NAME, Component.literal("★ CONFIGURAR RECOMPENSA (Cofre 27)").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        container.setItem(21, btnReward);

        ItemStack btnLaunch = new ItemStack(Items.LIGHTNING_ROD);
        btnLaunch.set(DataComponents.CUSTOM_NAME, Component.literal("⚡ LANZAR MISIÓN GENERAL").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
        container.setItem(23, btnLaunch);

        admin.openMenu(new SimpleMenuProvider(
                (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, container, 3) {
                    @Override
                    public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType clickType, Player p) {
                        ServerPlayer sp = (ServerPlayer) p;
                        if (slotId == 0) { openCreator(sp, "crear", amount, hours, targetId); return; }
                        if (slotId == 1) { openCreator(sp, "matar", amount, hours, targetId); return; }
                        if (slotId == 2) { openCreator(sp, "minar", amount, hours, targetId); return; }
                        if (slotId == 3) { openCreator(sp, "obtener", amount, hours, targetId); return; }

                        if (slotId == 5) {
                            openActiveMissions(sp);
                            return;
                        }

                        if (slotId == 10) { openCreator(sp, type, Math.max(1, amount - 10), hours, targetId); return; }
                        if (slotId == 12) { openCreator(sp, type, amount + 10, hours, targetId); return; }
                        if (slotId == 14) { openCreator(sp, type, amount, Math.max(1, hours - 1), targetId); return; }
                        if (slotId == 16) { openCreator(sp, type, amount, hours + 1, targetId); return; }

                        if (slotId == 21) {
                            openRewardSetup(sp, type, amount, hours, targetId);
                            return;
                        }

                        if (slotId == 23) {
                            // Lanzar con recompensa por defecto si no se abrió antes
                            MissionManager.Mission m = new MissionManager.Mission();
                            m.name = "Misión: " + type.toUpperCase() + " " + amount;
                            m.type = type;
                            m.targetId = targetId.isEmpty() ? "zombie" : targetId;
                            m.requiredCount = amount;
                            m.durationHours = hours;
                            m.expiryTime = sp.server.getGameTime() + (hours * 72000L);
                            m.rewards.set(0, new ItemStack(AdminGrimbralMod.KI_GOLD, 50));
                            MissionManager.get(sp.server).addMission(m);
                            sp.sendSystemMessage(Component.literal("¡Misión lanzada con éxito!").withStyle(ChatFormatting.GREEN));
                            sp.level().playSound(null, sp.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.0F, 1.2F);
                            sp.closeContainer();
                        }
                    }
                },
                Component.literal("CREADOR DE MISIONES")
        ));
    }

    public static void openRewardSetup(ServerPlayer admin, String type, int amount, int hours, String targetId) {
        SimpleContainer c = new SimpleContainer(27);
        admin.openMenu(new SimpleMenuProvider(
                (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, c, 3) {
                    @Override
                    public void removed(Player p) {
                        super.removed(p);
                        ServerPlayer sp = (ServerPlayer) p;
                        NonNullList<ItemStack> r = NonNullList.withSize(27, ItemStack.EMPTY);
                        for (int i = 0; i < 27; i++) r.set(i, c.getItem(i).copy());

                        MissionManager.Mission m = new MissionManager.Mission();
                        m.name = "Misión: " + type.toUpperCase() + " " + amount;
                        m.type = type;
                        m.targetId = targetId.isEmpty() ? "zombie" : targetId;
                        m.requiredCount = amount;
                        m.durationHours = hours;
                        m.expiryTime = sp.server.getGameTime() + (hours * 72000L);
                        m.rewards = r;

                        MissionManager.get(sp.server).addMission(m);
                        sp.sendSystemMessage(Component.literal("¡Misión configurada y lanzada!").withStyle(ChatFormatting.GREEN));
                        sp.level().playSound(null, sp.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0F, 1.1F);
                    }
                },
                Component.literal("Coloca Recompensa — Cierra para lanzar")
        ));
    }

    public static void openActiveMissions(ServerPlayer admin) {
        SimpleContainer c = new SimpleContainer(27);
        MissionManager mm = MissionManager.get(admin.server);
        int idx = 0;
        for (MissionManager.Mission m : mm.getActiveMissions()) {
            if (m.expiryTime > admin.server.getGameTime()) {
                ItemStack item = new ItemStack(Items.PAPER);
                item.set(DataComponents.CUSTOM_NAME, Component.literal(m.name).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
                c.setItem(idx++, item);
                if (idx >= 27) break;
            }
        }

        admin.openMenu(new SimpleMenuProvider(
                (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, c, 3) {
                    @Override
                    public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType clickType, Player p) {
                        if (slotId >= 0 && slotId < mm.getActiveMissions().size()) {
                            MissionManager.Mission m = mm.getActiveMissions().get(slotId);
                            // Cancelar
                            mm.getActiveMissions().remove(m);
                            mm.setDirty();
                            p.sendSystemMessage(Component.literal("Misión cancelada y eliminada.").withStyle(ChatFormatting.RED));
                            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
                            p.closeContainer();
                        }
                    }
                },
                Component.literal("MISIONES ACTIVAS — Clic para Cancelar")
        ));
    }
}