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
import net.minecraft.world.inventory.ContainerInput;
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

        ItemStack cDown = new ItemStack(Items.REDSTONE);
        cDown.set(DataComponents.CUSTOM_NAME, Component.literal("▼ Bajar cantidad (-10)").withStyle(ChatFormatting.RED));
        container.setItem(10, cDown);

        ItemStack cInfo = new ItemStack(Items.PAPER);
        cInfo.set(DataComponents.CUSTOM_NAME, Component.literal("Cantidad: " + amount).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        container.setItem(11, cInfo);

        ItemStack cUp = new ItemStack(Items.EMERALD);
        cUp.set(DataComponents.CUSTOM_NAME, Component.literal("▲ Subir cantidad (+10)").withStyle(ChatFormatting.GREEN));
        container.setItem(12, cUp);

        ItemStack hDown = new ItemStack(Items.REDSTONE);
        hDown.set(DataComponents.CUSTOM_NAME, Component.literal("▼ Bajar duración (-1h)").withStyle(ChatFormatting.RED));
        container.setItem(14, hDown);

        ItemStack hInfo = new ItemStack(Items.CLOCK);
        hInfo.set(DataComponents.CUSTOM_NAME, Component.literal("Duración: " + hours + " horas").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        container.setItem(15, hInfo);

        ItemStack hUp = new ItemStack(Items.EMERALD);
        hUp.set(DataComponents.CUSTOM_NAME, Component.literal("▲ Subir duración (+1h)").withStyle(ChatFormatting.GREEN));
        container.setItem(16, hUp);

        ItemStack btnReward = new ItemStack(Items.CHEST_MINECART);
        btnReward.set(DataComponents.CUSTOM_NAME, Component.literal("★ CONFIGURAR RECOMPENSA Y LANZAR (Cofre 27)").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        container.setItem(22, btnReward);

        admin.openMenu(new SimpleMenuProvider(
                (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, container, 3) {
                    @Override
                    public void clicked(int slotId, int button, ContainerInput inputType, Player p) {
                        if (!(p instanceof ServerPlayer sp)) return;
                        if (slotId == 0) { openCreator(sp, "crear", amount, hours, targetId); return; }
                        if (slotId == 1) { openCreator(sp, "matar", amount, hours, targetId); return; }
                        if (slotId == 2) { openCreator(sp, "minar", amount, hours, targetId); return; }
                        if (slotId == 3) { openCreator(sp, "obtener", amount, hours, targetId); return; }
                        if (slotId == 5) { openActiveMissions(sp); return; }

                        if (slotId == 10) { openCreator(sp, type, Math.max(1, amount - 10), hours, targetId); return; }
                        if (slotId == 12) { openCreator(sp, type, amount + 10, hours, targetId); return; }
                        if (slotId == 14) { openCreator(sp, type, amount, Math.max(1, hours - 1), targetId); return; }
                        if (slotId == 16) { openCreator(sp, type, amount, hours + 1, targetId); return; }

                        if (slotId == 22) {
                            openRewardSetup(sp, type, amount, hours, targetId);
                        }
                    }

                    @Override
                    public ItemStack quickMoveStack(Player p, int index) {
                        return ItemStack.EMPTY;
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
                        if (!(p instanceof ServerPlayer sp)) return;
                        NonNullList<ItemStack> r = NonNullList.withSize(27, ItemStack.EMPTY);
                        boolean hasAny = false;
                        for (int i = 0; i < 27; i++) {
                            ItemStack item = c.getItem(i).copy();
                            if (!item.isEmpty()) hasAny = true;
                            r.set(i, item);
                        }
                        if (!hasAny) {
                            sp.sendSystemMessage(Component.literal("No puedes lanzar una misión sin recompensa en el cofre.").withStyle(ChatFormatting.RED));
                            return;
                        }

                        MissionManager.Mission m = new MissionManager.Mission();
                        m.name = "Misión: " + type.toUpperCase() + " " + amount;
                        m.type = type;
                        m.targetId = targetId.isEmpty() ? "zombie" : targetId;
                        m.requiredCount = amount;
                        m.durationHours = hours;
                        m.expiryTime = sp.level().getGameTime() + (hours * 72000L);
                        m.rewards = r;

                        MissionManager.get(sp.level().getServer()).addMission(m);
                        sp.sendSystemMessage(Component.literal("¡Misión configurada y lanzada!").withStyle(ChatFormatting.GREEN));
                        sp.level().playSound(null, sp.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0F, 1.1F);
                    }
                },
                Component.literal("Coloca Recompensa — Cierra para lanzar")
        ));
    }

    public static void openActiveMissions(ServerPlayer admin) {
        SimpleContainer c = new SimpleContainer(27);
        MissionManager mm = MissionManager.get(admin.level().getServer());
        long now = admin.level().getGameTime();
        int idx = 0;
        for (MissionManager.Mission m : mm.getActiveMissions()) {
            if (m.expiryTime > now) {
                ItemStack item = new ItemStack(Items.PAPER);
                item.set(DataComponents.CUSTOM_NAME, Component.literal(m.name + " (Clic izq: Editar Premio | Clic der: Cancelar)")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
                c.setItem(idx++, item);
                if (idx >= 27) break;
            }
        }

        admin.openMenu(new SimpleMenuProvider(
                (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, c, 3) {
                    @Override
                    public void clicked(int slotId, int button, ContainerInput inputType, Player p) {
                        if (!(p instanceof ServerPlayer sp)) return;
                        if (slotId >= 0 && slotId < mm.getActiveMissions().size()) {
                            MissionManager.Mission m = mm.getActiveMissions().get(slotId);
                            if (button == 1) {
                                mm.getActiveMissions().remove(m);
                                sp.sendSystemMessage(Component.literal("Misión cancelada y eliminada.").withStyle(ChatFormatting.RED));
                                sp.level().playSound(null, sp.blockPosition(), SoundEvents.ANVIL_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
                                sp.closeContainer();
                            } else {
                                openEditReward(sp, m);
                            }
                        }
                    }

                    @Override
                    public ItemStack quickMoveStack(Player p, int index) {
                        return ItemStack.EMPTY;
                    }
                },
                Component.literal("MISIONES ACTIVAS")
        ));
    }

    public static void openEditReward(ServerPlayer admin, MissionManager.Mission mission) {
        SimpleContainer c = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) c.setItem(i, mission.rewards.get(i).copy());
        admin.openMenu(new SimpleMenuProvider(
                (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, c, 3) {
                    @Override
                    public void removed(Player p) {
                        super.removed(p);
                        for (int i = 0; i < 27; i++) mission.rewards.set(i, c.getItem(i).copy());
                        p.sendSystemMessage(Component.literal("Recompensa de misión actualizada.").withStyle(ChatFormatting.GREEN));
                    }
                },
                Component.literal("Editando Recompensa")
        ));
    }
}