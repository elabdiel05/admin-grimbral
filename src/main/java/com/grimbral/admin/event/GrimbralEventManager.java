package com.grimbral.admin.event;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.block.GrimbralDropBlockEntity;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.config.EventKitConfig;
import com.grimbral.admin.network.GrimbralNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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

    // --- CACERÍA ---
    private static UUID preyUuid = null;
    private static String preyName = "";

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

    // --- NÚCLEO INESTABLE (PAPA CALIENTE) ---
    private static UUID carrierUuid = null;
    private static int fuseTicks = 0;

    public static EventType getActiveEvent() {
        return activeEvent;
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
    // 1. INICIADORES DE EVENTOS
    // =========================================================================

    public static boolean startCaceria(ServerLevel level, ServerPlayer prey, String kitName, int minutes) {
        EventKitConfig.KitData kit = EventKitConfig.getKit(kitName);
        if (kit == null) return false;

        stopEvent(level.getServer(), false);
        activeEvent = EventType.CACERIA;
        eventLevel = level;
        remainingTicks = minutes * 60 * 20;
        preyUuid = prey.getUUID();
        preyName = prey.getName().getString();

        kit.applyTo(prey);
        prey.setHealth(prey.getMaxHealth());
        prey.addEffect(new MobEffectInstance(MobEffects.GLOWING, remainingTicks + 40, 0, false, false));
        prey.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, remainingTicks + 40, 2, false, false));
        prey.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 2, false, false));
        prey.setHealth(prey.getMaxHealth());

        cinematicPulse(level, 1.4F, 35, SoundEvents.ENDER_DRAGON_GROWL, 0.65F);
        broadcastOverlay(level.getServer(), Component.literal("⚔ CACERÍA INICIADA — PRESA: " + preyName.toUpperCase() + " ⚔")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        prey.sendOverlayMessage(Component.literal("¡ERES LA PRESA! Sobrevive " + minutes + " min con el kit [" + kitName + "]")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        return true;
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
            }
        }

        if (announce && server != null) {
            broadcastOverlay(server, Component.literal("■ EVENTO FINALIZADO ■").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD));
        }

        activeEvent = EventType.NONE;
        remainingTicks = 0;
        preyUuid = null;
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
    // 2. TICK CENTRAL DEL EVENTO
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
            cinematicPulse(eventLevel, 1.5F, 35, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.9F);
            broadcastOverlay(server, Component.literal("☠ ¡LA PRESA (" + preyName + ") HA CAÍDO! ☠")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            stopEvent(server, false);
            return;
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
        dropDelayTicks = 50; // Un impacto cada 2.5 segundos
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

            // Si pasa más de 25 segundos escondido/quieto, lo delata con Glowing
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

        // Partículas del anillo y pilar central
        if (remainingTicks % 5 == 0) {
            for (int i = 0; i < 24; i++) {
                double a = (Math.PI * 2.0 * i) / 24.0;
                double px = zoneCenter.getX() + 0.5 + Math.cos(a) * zoneRadius;
                double pz = zoneCenter.getZ() + 0.5 + Math.sin(a) * zoneRadius;
                eventLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, zoneCenter.getY() + 0.3, pz, 1, 0, 0.05, 0, 0.01);
            }
            eventLevel.sendParticles(ParticleTypes.END_ROD, zoneCenter.getX() + 0.5, zoneCenter.getY() + 2.0, zoneCenter.getZ() + 0.5, 3, 0.1, 3.0, 0.1, 0.01);
        }

        // Rayo y temblor caótico dentro de la zona cada 12s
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

            // Detonación dramática del portador
            spawnVisualLightning(eventLevel, boomPos.getX() + 0.5, boomPos.getY(), boomPos.getZ() + 0.5);
            cinematicPulse(eventLevel, 2.0F, 45, SoundEvents.GENERIC_EXPLODE.value(), 0.5F);
            eventLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boomPos.getX() + 0.5, boomPos.getY() + 1.0, boomPos.getZ() + 0.5, 4, 1.5, 1.0, 1.5, 0.0);
            carrier.hurt(eventLevel.damageSources().explosion(null, null), 9999.0F);

            // Pasar el núcleo a otro sobreviviente
            List<ServerPlayer> survivors = getSurvivalPlayers(eventLevel);
            if (survivors.size() > 1) {
                ServerPlayer next = survivors.get(eventLevel.getRandom().nextInt(survivors.size()));
                assignNucleoTo(eventLevel, next, 22 * 20);
            }
        }
    }

    // =========================================================================
    // 3. HOOKS DE COMBATE / INVENTARIO (NÚCLEO Y CACERÍA)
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
            target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, core);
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
    // 4. UTILIDADES CINEMÁTICAS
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