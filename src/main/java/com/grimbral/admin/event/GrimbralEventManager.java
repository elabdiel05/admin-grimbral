package com.grimbral.admin.event;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.block.GrimbralDropBlockEntity;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.network.GrimbralNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

public class GrimbralEventManager {
    public enum EventType {
        NONE, CACERIA, LLUVIA_DROPS
    }

    private static EventType activeEvent = EventType.NONE;
    private static int remainingTicks = 0;
    private static ServerLevel eventLevel = null;

    // --- CACERIA ---
    private static UUID preyUuid = null;
    private static String preyName = "";
    private static final List<ItemStack> caceriaRewards = new ArrayList<>();
    private static boolean rewardDelivered = false;

    // --- LLUVIA DE DROPS ---
    private static final Queue<PendingDrop> pendingDrops = new ArrayDeque<>();
    private static int dropDelayTicks = 0;

    private record PendingDrop(BlockPos pos, DropLootConfig.Tier tier) {}

    public static EventType getActiveEvent() {
        return activeEvent;
    }

    public static boolean isPrey(ServerPlayer player) {
        return activeEvent == EventType.CACERIA && preyUuid != null && preyUuid.equals(player.getUUID());
    }

    public static String getStatusText() {
        if (activeEvent == EventType.NONE) return "No hay ningún evento activo.";
        int sec = remainingTicks / 20;
        return switch (activeEvent) {
            case CACERIA -> "CACERÍA contra " + preyName + " (" + sec + "s restantes)";
            case LLUVIA_DROPS -> "LLUVIA DE DROPS (" + pendingDrops.size() + " impactos pendientes)";
            default -> "Evento activo";
        };
    }

    public static void openCaceriaRewardSetup(ServerPlayer admin, ServerLevel level, ServerPlayer prey, int minutes) {
        SimpleContainer chestContainer = new SimpleContainer(27);
        admin.openMenu(new SimpleMenuProvider(
                (syncId, playerInventory, playerEntity) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, playerInventory, chestContainer, 3) {
                    @Override
                    public void removed(Player p) {
                        super.removed(p);
                        if (p instanceof ServerPlayer sp && !sp.level().isClientSide()) {
                            List<ItemStack> items = new ArrayList<>();
                            for (int i = 0; i < chestContainer.getContainerSize(); i++) {
                                ItemStack st = chestContainer.getItem(i);
                                if (!st.isEmpty()) {
                                    items.add(st.copy());
                                }
                            }
                            if (items.isEmpty()) {
                                sp.sendSystemMessage(Component.literal("Cacería cancelada: no colocaste ningún premio en el cofre.").withStyle(ChatFormatting.YELLOW));
                                return;
                            }
                            ServerPlayer currentPrey = level.getServer().getPlayerList().getPlayer(prey.getUUID());
                            if (currentPrey == null || !currentPrey.isAlive()) {
                                sp.sendSystemMessage(Component.literal("El jugador objetivo ya no está disponible.").withStyle(ChatFormatting.RED));
                                for (ItemStack refund : items) {
                                    if (!sp.getInventory().add(refund)) sp.drop(refund, false);
                                }
                                return;
                            }
                            startCaceriaWithRewards(level, currentPrey, minutes, items);
                        }
                    }
                },
                Component.literal("Premio de Cacería — Cierra para iniciar")
        ));
    }

    public static void startCaceriaWithRewards(ServerLevel level, ServerPlayer prey, int minutes, List<ItemStack> rewards) {
        stopEvent(level.getServer(), false);
        activeEvent = EventType.CACERIA;
        eventLevel = level;
        remainingTicks = minutes * 60 * 20;
        preyUuid = prey.getUUID();
        preyName = prey.getName().getString();
        rewardDelivered = false;
        caceriaRewards.clear();
        for (ItemStack r : rewards) caceriaRewards.add(r.copy());

        // Forzar Supervivencia ANTES de equipar el kit para evitar que el inventario Creativo sobreescriba slots
        if (prey.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) {
            prey.setGameMode(GameType.SURVIVAL);
        }

        applyCogidoKit(prey, level);
        prey.addEffect(new MobEffectInstance(MobEffects.GLOWING, remainingTicks + 40, 0, false, false));
        prey.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, remainingTicks + 40, 2, false, false));
        prey.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 2, false, false));
        prey.setHealth(prey.getMaxHealth());

        cinematicPulse(level, 1.4F, 35, SoundEvents.ENDER_DRAGON_GROWL, 0.65F);
        broadcastOverlay(level.getServer(), Component.literal("⚔ CACERÍA INICIADA — PRESA: " + preyName.toUpperCase() + " ⚔")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        prey.sendOverlayMessage(Component.literal("¡ERES EL CAZADO! Sobrevive " + minutes + " min — No puedes botar tu kit.")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
    }

    private static void applyCogidoKit(ServerPlayer player, ServerLevel level) {
        Inventory inv = player.getInventory();
        inv.clearContent();

        Registry<Enchantment> enchReg = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);

        // Armadura de Netherite: ARMADURA DEL COGIDO
        ItemStack helmet = makeCogidoItem(Items.NETHERITE_HELMET, 1, "ARMADURA DEL COGIDO");
        addEnch(helmet, enchReg, Enchantments.PROTECTION, 4);
        addEnch(helmet, enchReg, Enchantments.RESPIRATION, 3);
        addEnch(helmet, enchReg, Enchantments.AQUA_AFFINITY, 1);
        addEnch(helmet, enchReg, Enchantments.UNBREAKING, 3);

        ItemStack chest = makeCogidoItem(Items.NETHERITE_CHESTPLATE, 1, "ARMADURA DEL COGIDO");
        addEnch(chest, enchReg, Enchantments.PROTECTION, 4);
        addEnch(chest, enchReg, Enchantments.UNBREAKING, 3);

        ItemStack legs = makeCogidoItem(Items.NETHERITE_LEGGINGS, 1, "ARMADURA DEL COGIDO");
        addEnch(legs, enchReg, Enchantments.PROTECTION, 4);
        addEnch(legs, enchReg, Enchantments.SWIFT_SNEAK, 3);
        addEnch(legs, enchReg, Enchantments.UNBREAKING, 3);

        ItemStack boots = makeCogidoItem(Items.NETHERITE_BOOTS, 1, "ARMADURA DEL COGIDO");
        addEnch(boots, enchReg, Enchantments.PROTECTION, 4);
        addEnch(boots, enchReg, Enchantments.FEATHER_FALLING, 4);
        addEnch(boots, enchReg, Enchantments.SOUL_SPEED, 3);
        addEnch(boots, enchReg, Enchantments.UNBREAKING, 3);

        // Escudo en Offhand: ESCUDO DEL COGIDO con Durabilidad V
        ItemStack shield = makeCogidoItem(Items.SHIELD, 1, "ESCUDO DEL COGIDO");
        addEnch(shield, enchReg, Enchantments.UNBREAKING, 5);

        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.setItemSlot(EquipmentSlot.LEGS, legs);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        player.setItemSlot(EquipmentSlot.OFFHAND, shield);

        // Hotbar (slots 0 al 8)
        inv.setItem(0, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(1, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(2, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(3, makeCogidoItem(Items.ENDER_PEARL, 16, "BOLAS DEL COGIDO"));
        inv.setItem(4, makeCogidoItem(Items.WIND_CHARGE, 64, "CARGA DEL COGIDO"));
        inv.setItem(5, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));
        inv.setItem(6, makeCogidoItem(Items.WATER_BUCKET, 1, "CUBO DEL COGIDO"));
        inv.setItem(7, makeCogidoItem(Items.GOLDEN_APPLE, 64, "MANZANA DEL COGIDO"));
        inv.setItem(8, makeCogidoItem(Items.ENCHANTED_GOLDEN_APPLE, 16, "MANZANA DEL COGIDO"));

        // Fila superior del inventario (slots 9 al 17)
        inv.setItem(9, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(10, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(11, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(12, makeCogidoItem(Items.ENDER_PEARL, 16, "BOLAS DEL COGIDO"));
        inv.setItem(13, makeCogidoItem(Items.WIND_CHARGE, 64, "CARGA DEL COGIDO"));
        inv.setItem(14, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));
        inv.setItem(15, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));
        inv.setItem(16, makeCogidoItem(Items.GOLDEN_CARROT, 16, "ZANAHORIA DEL COGIDO"));
        inv.setItem(17, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));

        // Fila media del inventario (slots 18 al 26)
        inv.setItem(18, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(19, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(20, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(21, makeCogidoItem(Items.ENDER_PEARL, 16, "BOLAS DEL COGIDO"));
        inv.setItem(22, makeCogidoItem(Items.WIND_CHARGE, 64, "CARGA DEL COGIDO"));
        inv.setItem(23, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));
        inv.setItem(24, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));
        inv.setItem(25, makeCogidoItem(Items.GOLDEN_CARROT, 64, "ZANAHORIA DEL COGIDO"));
        inv.setItem(26, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));

        // Fila inferior del inventario (slots 27 al 35)
        inv.setItem(27, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(28, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(29, makeCogidoPotion(Potions.STRONG_HEALING, "CURA DEL COGIDO"));
        inv.setItem(30, makeCogidoItem(Items.ENDER_PEARL, 16, "BOLAS DEL COGIDO"));
        inv.setItem(31, makeCogidoItem(Items.WIND_CHARGE, 64, "CARGA DEL COGIDO"));
        inv.setItem(32, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));
        inv.setItem(33, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));
        inv.setItem(34, makeCogidoItem(Items.ENCHANTED_GOLDEN_APPLE, 16, "MANZANA DEL COGIDO"));
        inv.setItem(35, makeCogidoPotion(Potions.STRONG_SWIFTNESS, "VELOCIDAD DEL COGIDO"));

        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
    }

    private static ItemStack makeCogidoItem(Item item, int count, String name) {
        ItemStack stack = new ItemStack(item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("GrimbralCaceriaKit", true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static ItemStack makeCogidoPotion(Holder<net.minecraft.world.item.alchemy.Potion> potion, String name) {
        ItemStack stack = PotionContents.createItemStack(Items.SPLASH_POTION, potion);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("GrimbralCaceriaKit", true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static void addEnch(ItemStack stack, Registry<Enchantment> reg, ResourceKey<Enchantment> key, int level) {
        reg.get(key).ifPresent(holder -> stack.enchant(holder, level));
    }

    public static boolean isCaceriaKitItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBooleanOr("GrimbralCaceriaKit", false);
    }

    public static void clearCaceriaKitItems(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isCaceriaKitItem(player.getInventory().getItem(i))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
    }

    public static void onPlayerDeath(ServerPlayer deadPlayer, DamageSource source) {
        if (activeEvent != EventType.CACERIA || preyUuid == null || !preyUuid.equals(deadPlayer.getUUID())) {
            return;
        }
        clearCaceriaKitItems(deadPlayer);
        if (!rewardDelivered) {
            rewardDelivered = true;
            ServerPlayer killer = null;
            if (source.getEntity() instanceof ServerPlayer sp && !sp.getUUID().equals(deadPlayer.getUUID())) {
                killer = sp;
            } else if (deadPlayer.getKillCredit() instanceof ServerPlayer sp && !sp.getUUID().equals(deadPlayer.getUUID())) {
                killer = sp;
            }

            MinecraftServer server = deadPlayer.level().getServer();
            if (killer != null) {
                for (ItemStack reward : caceriaRewards) {
                    ItemStack copy = reward.copy();
                    if (!killer.getInventory().add(copy)) {
                        killer.drop(copy, false);
                    }
                }
                killer.sendSystemMessage(Component.literal("¡Has recibido el premio de la cacería directamente en tu inventario!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                cinematicPulse(eventLevel, 1.5F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.9F);
                broadcastOverlay(server, Component.literal("☠ ¡" + killer.getName().getString().toUpperCase() + " CAZÓ A " + preyName.toUpperCase() + " Y SE LLEVÓ EL PREMIO! ☠")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            } else {
                cinematicPulse(eventLevel, 1.5F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.9F);
                broadcastOverlay(server, Component.literal("☠ ¡EL CAZADO (" + preyName + ") HA MUERTO! ☠")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            }
            stopEvent(server, false);
        }
    }

    public static void startLluviaDrops(ServerLevel level, BlockPos center, int count, DropLootConfig.Tier tier, int radius) {
        stopEvent(level.getServer(), false);
        activeEvent = EventType.LLUVIA_DROPS;
        eventLevel = level;
        pendingDrops.clear();
        dropDelayTicks = 10;
        remainingTicks = (count * 50) + 100;

        RandomSource r = level.getRandom();
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i / count) + (r.nextDouble() * 0.6);
            double dist = 18.0 + r.nextDouble() * Math.max(20.0, radius);
            int x = (int) Math.round(center.getX() + Math.cos(angle) * dist);
            int z = (int) Math.round(center.getZ() + Math.sin(angle) * dist);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            pendingDrops.add(new PendingDrop(new BlockPos(x, y, z), tier));
        }

        cinematicPulse(level, 1.5F, 40, SoundEvents.WITHER_SPAWN, 0.7F);
        broadcastOverlay(level.getServer(), Component.literal("☄ ¡LLUVIA DE " + count + " SUMINISTROS [" + tier.name() + "] EN CAMINO! ☄")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }

    public static void stopEvent(MinecraftServer server, boolean announce) {
        if (activeEvent == EventType.NONE) return;

        if (eventLevel != null) {
            for (ServerPlayer p : eventLevel.players()) {
                p.removeEffect(MobEffects.GLOWING);
                p.removeEffect(MobEffects.HEALTH_BOOST);
                clearCaceriaKitItems(p);
            }
        }

        if (announce && server != null) {
            broadcastOverlay(server, Component.literal("■ EVENTO FINALIZADO ■").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD));
        }

        activeEvent = EventType.NONE;
        remainingTicks = 0;
        preyUuid = null;
        caceriaRewards.clear();
        rewardDelivered = false;
        pendingDrops.clear();
        eventLevel = null;
    }

    public static void tick(MinecraftServer server) {
        if (activeEvent == EventType.NONE || eventLevel == null) return;

        if (remainingTicks <= 0) {
            finishEventByTimeout(server);
            return;
        }
        remainingTicks--;

        switch (activeEvent) {
            case CACERIA -> tickCaceria(server);
            case LLUVIA_DROPS -> tickLluviaDrops(server);
            default -> {}
        }
    }

    private static void tickCaceria(MinecraftServer server) {
        ServerPlayer prey = server.getPlayerList().getPlayer(preyUuid);
        if (prey == null || !prey.isAlive()) {
            if (prey != null) clearCaceriaKitItems(prey);
            if (!rewardDelivered) {
                cinematicPulse(eventLevel, 1.5F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.9F);
                broadcastOverlay(server, Component.literal("☠ ¡LA PRESA (" + preyName + ") HA CAÍDO! ☠")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            }
            stopEvent(server, false);
            return;
        }

        // Evitar que el cazado meta items del kit en cofres/barriles/tolvas
        if (prey.containerMenu != prey.inventoryMenu) {
            for (int i = 0; i < prey.containerMenu.slots.size(); i++) {
                var slot = prey.containerMenu.slots.get(i);
                if (slot.container != prey.getInventory() && isCaceriaKitItem(slot.getItem())) {
                    ItemStack stolen = slot.getItem().copy();
                    slot.set(ItemStack.EMPTY);
                    prey.getInventory().add(stolen);
                }
            }
        }

        if (remainingTicks % 40 == 0) {
            prey.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false));
        }

        if (remainingTicks % 80 == 0) {
            BlockPos pPos = prey.blockPosition();
            for (int y = pPos.getY() + 2; y < Math.min(eventLevel.getMaxY() - 2, pPos.getY() + 75); y += 3) {
                eventLevel.sendParticles(ParticleTypes.CRIMSON_SPORE, pPos.getX() + 0.5, y, pPos.getZ() + 0.5, 4, 0.3, 0.5, 0.3, 0.01);
            }
            eventLevel.playSound(null, pPos, AdminGrimbralMod.SOUND_SPECTRAL_PULSE, SoundSource.PLAYERS, 2.5F, 0.85F);

            int secLeft = remainingTicks / 20;
            Component tracker = Component.literal("🎯 PRESA [" + preyName + "] ➔ ")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(Component.literal("X:" + pPos.getX() + " Y:" + pPos.getY() + " Z:" + pPos.getZ())
                            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                    .append(Component.literal(" (" + secLeft + "s)").withStyle(ChatFormatting.GRAY));

            for (ServerPlayer sp : eventLevel.players()) {
                if (!sp.getUUID().equals(preyUuid)) {
                    sp.sendOverlayMessage(tracker);
                } else {
                    sp.sendOverlayMessage(Component.literal("⏳ Sobrevive: " + secLeft + "s restantes")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                }
            }
        }
    }

    private static void tickLluviaDrops(MinecraftServer server) {
        if (pendingDrops.isEmpty()) {
            stopEvent(server, false);
            return;
        }
        if (dropDelayTicks > 0) {
            dropDelayTicks--;
            return;
        }
        dropDelayTicks = 50;
        PendingDrop next = pendingDrops.poll();
        if (next != null) {
            Block dropBlock = switch (next.tier()) {
                case COMMON -> AdminGrimbralMod.DROP_COMMON_BLOCK;
                case EPIC -> AdminGrimbralMod.DROP_EPIC_BLOCK;
                case CURSED -> AdminGrimbralMod.DROP_CURSED_BLOCK;
            };
            eventLevel.setBlockAndUpdate(next.pos(), dropBlock.defaultBlockState());
            if (eventLevel.getBlockEntity(next.pos()) instanceof GrimbralDropBlockEntity be) {
                be.prepareSetup(next.tier());
                be.fillDefaultLoot();
                be.startSequence(eventLevel);
            }
        }
    }

    private static void finishEventByTimeout(MinecraftServer server) {
        if (activeEvent == EventType.CACERIA) {
            ServerPlayer prey = server.getPlayerList().getPlayer(preyUuid);
            if (prey != null) clearCaceriaKitItems(prey);
            cinematicPulse(eventLevel, 1.5F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.9F);
            broadcastOverlay(server, Component.literal("🏆 ¡LA PRESA (" + preyName + ") SOBREVIVIÓ LA CACERÍA! 🏆")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        stopEvent(server, false);
    }

    private static void cinematicPulse(ServerLevel level, float shake, int durationTicks, net.minecraft.sounds.SoundEvent sound, float pitch) {
        for (ServerPlayer p : level.players()) {
            GrimbralNetworking.sendShake(p, shake, durationTicks);
            level.playSound(null, p.blockPosition(), sound, SoundSource.MASTER, 1.2F, pitch);
        }
    }

    private static void broadcastOverlay(MinecraftServer server, Component msg) {
        if (server == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.sendOverlayMessage(msg);
        }
    }
}