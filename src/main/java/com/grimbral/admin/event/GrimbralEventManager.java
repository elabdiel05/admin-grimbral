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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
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
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class GrimbralEventManager {
    public enum EventType {
        NONE, CACERIA, LLUVIA_DROPS, PURGA, ZONA, NUCLEO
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

    // --- PURGA ---
    private static final Map<UUID, Vec3> lastPositions = new HashMap<>();
    private static final Map<UUID, Integer> campTicks = new HashMap<>();

    // --- REY DE LA COLINA (ZONA) ---
    private static BlockPos zoneCenter = null;
    private static int zoneRadius = 10;
    private static final Map<UUID, Integer> zonePoints = new HashMap<>();

    // --- NUCLEO INESTABLE (PAPA CALIENTE) ---
    private static UUID carrierUuid = null;
    private static int fuseTicks = 0;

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
            case PURGA -> "LA PURGA (" + sec + "s restantes)";
            case ZONA -> "REY DE LA COLINA en X:" + zoneCenter.getX() + " Z:" + zoneCenter.getZ() + " (" + sec + "s)";
            case NUCLEO -> "NÚCLEO INESTABLE (" + sec + "s totales | detonación en " + (fuseTicks / 20) + "s)";
            default -> "Evento activo";
        };
    }

    // =========================================================================
    // 1. COFRE INTERACTIVO Y KIT DEL COGIDO PARA CACERIA
    // =========================================================================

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

        // Hotbar (slots 0 al 8) exactos a las capturas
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

    // =========================================================================
    // 2. OTROS EVENTOS
    // =========================================================================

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

    public static void startPurga(ServerLevel level, int minutes) {
        stopEvent(level.getServer(), false);
        activeEvent = EventType.PURGA;
        eventLevel = level;
        remainingTicks = minutes * 60 * 20;
        lastPositions.clear();
        campTicks.clear();

        MinecraftServer srv = level.getServer();
        srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "time set midnight");
        srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "gamerule pvp true");
        srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "gamerule doDaylightCycle false");

        cinematicPulse(level, 1.6F, 45, SoundEvents.WITHER_SPAWN, 0.55F);
        broadcastOverlay(level.getServer(), Component.literal("☠ LA PURGA HA COMENZADO (" + minutes + " MIN) — NO TE ESCONDAS ☠")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    public static void startZona(ServerLevel level, BlockPos center, int radius, int minutes) {
        stopEvent(level.getServer(), false);
        activeEvent = EventType.ZONA;
        eventLevel = level;
        zoneCenter = center;
        zoneRadius = Math.max(4, radius);
        remainingTicks = minutes * 60 * 20;
        zonePoints.clear();

        spawnVisualLightning(level, center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        cinematicPulse(level, 1.3F, 30, SoundEvents.BEACON_ACTIVATE, 0.85F);
        broadcastOverlay(level.getServer(), Component.literal("⚑ ZONA MALDITA ACTIVA EN X:" + center.getX() + " Z:" + center.getZ() + " ⚑")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
    }

    public static boolean startNucleo(ServerLevel level, int minutes) {
        List<ServerPlayer> candidates = getSurvivalPlayers(level);
        if (candidates.isEmpty()) return false;

        stopEvent(level.getServer(), false);
        activeEvent = EventType.NUCLEO;
        eventLevel = level;
        remainingTicks = minutes * 60 * 20;

        ServerPlayer first = candidates.get(level.getRandom().nextInt(candidates.size()));
        assignNucleoTo(level, first, 25 * 20);

        cinematicPulse(level, 1.4F, 35, AdminGrimbralMod.SOUND_SIREN_ALARM, 1.0F);
        broadcastOverlay(level.getServer(), Component.literal("☢ NÚCLEO INESTABLE ACTIVO — ¡PÁSALO GOLPEANDO! ☢")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        return true;
    }

    public static void stopEvent(MinecraftServer server, boolean announce) {
        if (activeEvent == EventType.NONE) return;

        if (eventLevel != null) {
            if (activeEvent == EventType.PURGA) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule doDaylightCycle true");
            }
            for (ServerPlayer p : eventLevel.players()) {
                p.removeEffect(MobEffects.GLOWING);
                p.removeEffect(MobEffects.HEALTH_BOOST);
                clearNucleoItems(p);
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
        lastPositions.clear();
        campTicks.clear();
        zoneCenter = null;
        zonePoints.clear();
        carrierUuid = null;
        fuseTicks = 0;
        eventLevel = null;
    }

    // =========================================================================
    // 3. TICK CENTRAL DEL EVENTO
    // =========================================================================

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
            case PURGA -> tickPurga(server);
            case ZONA -> tickZona(server);
            case NUCLEO -> tickNucleo(server);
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

        // Mantener glowing siempre activo
        if (remainingTicks % 40 == 0) {
            prey.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false));
        }

        // Cada 4 segundos: haz rojo al cielo y coordenadas exactas en ActionBar a los cazadores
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

    private static void tickPurga(MinecraftServer server) {
        if (remainingTicks % 20 != 0) return;
        int secLeft = remainingTicks / 20;

        for (ServerPlayer p : getSurvivalPlayers(eventLevel)) {
            Vec3 current = p.position();
            Vec3 prev = lastPositions.put(p.getUUID(), current);
            int stuck = campTicks.getOrDefault(p.getUUID(), 0);

            boolean underground = p.blockPosition().getY() < 52 && !eventLevel.canSeeSky(p.blockPosition());
            boolean barelyMoved = prev != null && prev.distanceToSqr(current) < 1.2;

            if (underground || barelyMoved) {
                stuck += 20;
            } else {
                stuck = Math.max(0, stuck - 40);
            }
            campTicks.put(p.getUUID(), stuck);

            if (stuck >= 500) {
                campTicks.put(p.getUUID(), 0);
                p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, true));
                eventLevel.playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 2.0F, 0.8F);
                p.sendOverlayMessage(Component.literal("👁 ¡EL MIEDO TE DELATÓ! REVELADO POR 10s 👁").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            } else if (secLeft % 15 == 0 && !eventLevel.canSeeSky(p.blockPosition())) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
            }

            if (secLeft % 5 == 0) {
                p.sendOverlayMessage(Component.literal("☠ PURGA ACTIVA — " + secLeft + "s restantes ☠").withStyle(ChatFormatting.RED));
            }
        }
    }

    private static void tickZona(MinecraftServer server) {
        if (zoneCenter == null) return;

        if (remainingTicks % 5 == 0) {
            for (int i = 0; i < 24; i++) {
                double a = (Math.PI * 2.0 * i) / 24.0;
                double px = zoneCenter.getX() + 0.5 + Math.cos(a) * zoneRadius;
                double pz = zoneCenter.getZ() + 0.5 + Math.sin(a) * zoneRadius;
                eventLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, zoneCenter.getY() + 0.3, pz, 1, 0, 0.05, 0, 0.01);
            }
            eventLevel.sendParticles(ParticleTypes.END_ROD, zoneCenter.getX() + 0.5, zoneCenter.getY() + 2.0, zoneCenter.getZ() + 0.5, 3, 0.1, 3.0, 0.1, 0.01);
        }

        if (remainingTicks % 240 == 0) {
            RandomSource r = eventLevel.getRandom();
            double a = r.nextDouble() * Math.PI * 2.0;
            double d = r.nextDouble() * (zoneRadius * 0.75);
            spawnVisualLightning(eventLevel, zoneCenter.getX() + Math.cos(a) * d, zoneCenter.getY(), zoneCenter.getZ() + Math.sin(a) * d);
            cinematicPulse(eventLevel, 0.9F, 20, SoundEvents.TRIDENT_THUNDER.value(), 0.8F);
        }

        if (remainingTicks % 20 == 0) {
            List<ServerPlayer> inside = new ArrayList<>();
            double rSq = zoneRadius * zoneRadius;
            for (ServerPlayer p : getSurvivalPlayers(eventLevel)) {
                double dx = p.getX() - (zoneCenter.getX() + 0.5);
                double dz = p.getZ() - (zoneCenter.getZ() + 0.5);
                if ((dx * dx + dz * dz) <= rSq && Math.abs(p.getY() - zoneCenter.getY()) <= 5.0) {
                    inside.add(p);
                }
            }

            int secLeft = remainingTicks / 20;
            if (inside.size() == 1) {
                ServerPlayer holder = inside.get(0);
                int pts = zonePoints.getOrDefault(holder.getUUID(), 0) + 1;
                zonePoints.put(holder.getUUID(), pts);
                eventLevel.playSound(null, zoneCenter, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 1.2F, 1.35F);
                broadcastOverlay(server, Component.literal("⚑ DOMINANDO: " + holder.getName().getString() + " (" + pts + " pts) — " + secLeft + "s")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            } else if (inside.size() > 1) {
                broadcastOverlay(server, Component.literal("⚔ ZONA EN DISPUTA (" + inside.size() + " jugadores) — " + secLeft + "s")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            } else {
                broadcastOverlay(server, Component.literal("⚑ ZONA LIBRE en X:" + zoneCenter.getX() + " Z:" + zoneCenter.getZ() + " — " + secLeft + "s")
                        .withStyle(ChatFormatting.AQUA));
            }
        }
    }

    private static void tickNucleo(MinecraftServer server) {
        List<ServerPlayer> alive = getSurvivalPlayers(eventLevel);
        if (alive.size() <= 1) {
            String winner = alive.isEmpty() ? "Nadie" : alive.get(0).getName().getString();
            cinematicPulse(eventLevel, 1.4F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F);
            broadcastOverlay(server, Component.literal("🏆 ¡GANADOR DEL NÚCLEO: " + winner.toUpperCase() + "! 🏆")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            stopEvent(server, false);
            return;
        }

        ServerPlayer carrier = carrierUuid != null ? server.getPlayerList().getPlayer(carrierUuid) : null;
        if (carrier == null || !carrier.isAlive() || carrier.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) {
            ServerPlayer next = alive.get(eventLevel.getRandom().nextInt(alive.size()));
            assignNucleoTo(eventLevel, next, 22 * 20);
            return;
        }

        fuseTicks--;
        if (fuseTicks % 20 == 0) {
            int sec = fuseTicks / 20;
            carrier.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
            carrier.addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 0, false, false));

            float pitch = sec <= 5 ? 1.45F : (sec <= 10 ? 1.15F : 0.9F);
            eventLevel.playSound(null, carrier.blockPosition(), AdminGrimbralMod.SOUND_SIREN_ALARM, SoundSource.PLAYERS, 2.5F, pitch);

            if (sec <= 5) {
                GrimbralNetworking.sendShake(carrier, 1.1F, 18);
            }

            broadcastOverlay(server, Component.literal("☢ NÚCLEO EN: " + carrier.getName().getString() + " — DETONA EN " + sec + "s ☢")
                    .withStyle(sec <= 5 ? ChatFormatting.DARK_RED : ChatFormatting.RED, ChatFormatting.BOLD));
        }

        if (fuseTicks <= 0) {
            BlockPos boomPos = carrier.blockPosition();
            clearNucleoItems(carrier);
            carrier.removeEffect(MobEffects.GLOWING);

            spawnVisualLightning(eventLevel, boomPos.getX() + 0.5, boomPos.getY(), boomPos.getZ() + 0.5);
            cinematicPulse(eventLevel, 2.0F, 45, SoundEvents.GENERIC_EXPLODE.value(), 0.5F);
            eventLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boomPos.getX() + 0.5, boomPos.getY() + 1.0, boomPos.getZ() + 0.5, 4, 1.5, 1.0, 1.5, 0.0);
            carrier.hurt(eventLevel.damageSources().explosion(null, null), 9999.0F);

            List<ServerPlayer> survivors = getSurvivalPlayers(eventLevel);
            if (survivors.size() > 1) {
                ServerPlayer next = survivors.get(eventLevel.getRandom().nextInt(survivors.size()));
                assignNucleoTo(eventLevel, next, 22 * 20);
            }
        }
    }

    // =========================================================================
    // 4. HOOKS DE NUCLEO Y FIN POR TIEMPO
    // =========================================================================

    public static void onPlayerAttackPlayer(ServerPlayer attacker, ServerPlayer target) {
        if (activeEvent != EventType.NUCLEO || eventLevel == null) return;
        if (carrierUuid != null && carrierUuid.equals(attacker.getUUID())) {
            clearNucleoItems(attacker);
            attacker.removeEffect(MobEffects.GLOWING);
            assignNucleoTo(eventLevel, target, Math.max(fuseTicks, 8 * 20));
            eventLevel.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 2.0F, 1.4F);
            GrimbralNetworking.sendShake(target, 1.2F, 20);
        }
    }

    public static boolean isNucleoItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBooleanOr("GrimbralNucleo", false);
    }

    private static void assignNucleoTo(ServerLevel level, ServerPlayer target, int ticks) {
        carrierUuid = target.getUUID();
        fuseTicks = ticks;

        ItemStack core = new ItemStack(Items.NETHER_STAR);
        core.set(DataComponents.CUSTOM_NAME, Component.literal("☢ NÚCLEO INESTABLE (¡GOLPEA A ALGUIEN!) ☢")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("GrimbralNucleo", true);
        core.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        if (!target.getInventory().add(core)) {
            target.setItemSlot(EquipmentSlot.OFFHAND, core);
        }
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks + 40, 0, false, false));
        target.sendOverlayMessage(Component.literal("☢ ¡TIENES EL NÚCLEO! GOLPEA A OTRO JUGADOR ☢")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }

    private static void clearNucleoItems(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isNucleoItem(player.getInventory().getItem(i))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
    }

    private static void finishEventByTimeout(MinecraftServer server) {
        switch (activeEvent) {
            case CACERIA -> {
                ServerPlayer prey = server.getPlayerList().getPlayer(preyUuid);
                if (prey != null) clearCaceriaKitItems(prey);
                cinematicPulse(eventLevel, 1.5F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.9F);
                broadcastOverlay(server, Component.literal("🏆 ¡LA PRESA (" + preyName + ") SOBREVIVIÓ LA CACERÍA! 🏆")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
            case PURGA -> {
                cinematicPulse(eventLevel, 1.4F, 30, SoundEvents.BEACON_DEACTIVATE, 0.8F);
                broadcastOverlay(server, Component.literal("☀ LA PURGA HA TERMINADO — AMANECE DE NUEVO ☀")
                        .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
            }
            case ZONA -> {
                UUID bestId = null;
                int bestPts = -1;
                for (Map.Entry<UUID, Integer> entry : zonePoints.entrySet()) {
                    if (entry.getValue() > bestPts) {
                        bestPts = entry.getValue();
                        bestId = entry.getKey();
                    }
                }
                ServerPlayer winner = bestId != null ? server.getPlayerList().getPlayer(bestId) : null;
                String winName = winner != null ? winner.getName().getString() : "Nadie";
                cinematicPulse(eventLevel, 1.5F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F);
                broadcastOverlay(server, Component.literal("👑 REY DE LA COLINA: " + winName + " (" + Math.max(0, bestPts) + " pts) 👑")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
            case NUCLEO -> {
                List<ServerPlayer> alive = getSurvivalPlayers(eventLevel);
                String winName = alive.isEmpty() ? "Nadie" : alive.get(0).getName().getString();
                broadcastOverlay(server, Component.literal("🏆 TIEMPO AGOTADO — SOBREVIVIENTE: " + winName + " 🏆")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
            default -> {}
        }
        stopEvent(server, false);
    }

    // =========================================================================
    // 5. UTILIDADES CINEMATICAS
    // =========================================================================

    private static List<ServerPlayer> getSurvivalPlayers(ServerLevel level) {
        List<ServerPlayer> list = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.isAlive() && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL) {
                list.add(p);
            }
        }
        return list;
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

    private static void spawnVisualLightning(ServerLevel level, double x, double y, double z) {
        EntityType<?> boltType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("lightning_bolt"));
        LightningBolt bolt = boltType != null ? (LightningBolt) boltType.create(level, EntitySpawnReason.EVENT) : null;
        if (bolt != null) {
            bolt.setPos(x, y, z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }
}