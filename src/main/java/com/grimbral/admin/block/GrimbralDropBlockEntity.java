package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.network.GrimbralNetworking;
import com.grimbral.admin.world.VolcanoProtectionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class GrimbralDropBlockEntity extends BlockEntity implements Container, MenuProvider {
    private static final int CONTAINER_SIZE = 27;

    private DropLootConfig.Tier tier = DropLootConfig.Tier.COMMON;
    private boolean initialized = false;
    private boolean preparing = true;
    private boolean unlocked = false;
    private boolean volcanoGenerated = false;
    private boolean lootedGlowTriggered = false;
    private int remainingTicks = 0;
    private int selfDestructTicks = -1;
    private int activeViewers = 0;
    private final NonNullList<ItemStack> items = NonNullList.withSize(CONTAINER_SIZE, ItemStack.EMPTY);

    public GrimbralDropBlockEntity(BlockPos pos, BlockState state) {
        super(AdminGrimbralMod.DROP_BLOCK_ENTITY, pos, state);
    }

    public void prepareSetup(DropLootConfig.Tier tier) {
        this.tier = tier;
        this.initialized = true;
        this.preparing = true;
        this.unlocked = false;
        this.volcanoGenerated = false;
        this.lootedGlowTriggered = false;
        this.selfDestructTicks = -1;
        this.remainingTicks = DropLootConfig.getSequenceTicks();
        this.items.clear();
        setChanged();
    }

    public void fillDefaultLoot() {
        this.items.clear();
        List<ItemStack> loot = DropLootConfig.buildLoot(tier);
        for (int i = 0; i < Math.min(loot.size(), CONTAINER_SIZE); i++) {
            this.items.set(i, loot.get(i));
        }
        setChanged();
    }

    public void startSequence(ServerLevel level) {
        this.preparing = false;
        this.unlocked = false;
        this.remainingTicks = DropLootConfig.getSequenceTicks();
        if (!this.volcanoGenerated) {
            this.volcanoGenerated = true;
            generateTierVolcano(level);
        }
        setChanged();

        // 1. Haz de impacto desde el cielo (y + 80 hasta el drop)
        spawnSkyImpactBeam(level);

        // 2. Anuncio global con coordenadas aproximadas (+-35 bloques)
        broadcastApproxCoords(level);

        spawnVisualLightning(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5);
        shakeNearby(level, 1.3F, 45, 96.0);
        overlayNearby(level, Component.literal("VOLCÁN " + tier.name() + " ACTIVO — SELLO EN " + (remainingTicks / 20) + "s")
                .withStyle(ChatFormatting.GOLD), 96.0);
    }

    private void spawnSkyImpactBeam(ServerLevel level) {
        double cx = worldPosition.getX() + 0.5;
        double cz = worldPosition.getZ() + 0.5;
        int startY = worldPosition.getY() + 1;
        int endY = Math.min(level.getMaxY() - 2, worldPosition.getY() + 85);

        ParticleOptions beamParticle = switch (tier) {
            case COMMON -> ParticleTypes.FLAME;
            case EPIC -> ParticleTypes.END_ROD;
            case CURSED -> ParticleTypes.SOUL_FIRE_FLAME;
        };

        for (int y = startY; y <= endY; y += 2) {
            level.sendParticles(beamParticle, cx, y, cz, 6, 0.35, 0.4, 0.35, 0.02);
            if (y % 6 == 0) {
                level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, cx, y, cz, 3, 0.45, 0.5, 0.45, 0.01);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, startY + 0.5, cz, 2, 0.4, 0.4, 0.4, 0.0);
        level.playSound(null, worldPosition, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.BLOCKS, 4.0F, 0.55F);
    }

    private void broadcastApproxCoords(ServerLevel level) {
        RandomSource r = level.getRandom();
        int approxX = worldPosition.getX() + r.nextIntBetweenInclusive(-35, 35);
        int approxZ = worldPosition.getZ() + r.nextIntBetweenInclusive(-35, 35);

        ChatFormatting tierColor = switch (tier) {
            case COMMON -> ChatFormatting.GOLD;
            case EPIC -> ChatFormatting.LIGHT_PURPLE;
            case CURSED -> ChatFormatting.DARK_RED;
        };

        Component announcement = Component.literal("☄ ")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                .append(Component.literal("SUMINISTRO [" + tier.name() + "] ").withStyle(tierColor, ChatFormatting.BOLD))
                .append(Component.literal("impactó cerca de ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("X: " + approxX + ", Z: " + approxZ).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                .append(Component.literal(" (±35m)").withStyle(ChatFormatting.DARK_GRAY));

        if (level.getServer() != null) {
            level.getServer().getPlayerList().broadcastSystemMessage(announcement, false);
        }
    }

    public boolean isPreparing() {
        return preparing;
    }

    public boolean isUnlocked() {
        return unlocked;
    }

    public int getRemainingTicks() {
        return remainingTicks;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, GrimbralDropBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;

        if (!be.initialized) {
            be.prepareSetup(DropLootConfig.Tier.COMMON);
            be.fillDefaultLoot();
            be.startSequence(serverLevel);
        }

        if (be.preparing) return;

        // Ambiente volcánico activo mientras dure el evento (ceniza + géiseres)
        be.tickVolcanicAtmosphere(serverLevel);

        // Fase 1: Espera con rayos, columna de energía y temblor de cámara
        if (!be.unlocked) {
            if (be.remainingTicks > 0) {
                ParticleOptions auraParticle = switch (be.tier) {
                    case COMMON -> ParticleTypes.FLAME;
                    case EPIC -> ParticleTypes.END_ROD;
                    case CURSED -> ParticleTypes.SOUL_FIRE_FLAME;
                };

                // Columna visible desde lejos + anillo giratorio alrededor del suministro
                if (be.remainingTicks % 4 == 0) {
                    double angle = (be.remainingTicks * 0.25);
                    double rx = Math.cos(angle) * 1.4;
                    double rz = Math.sin(angle) * 1.4;
                    serverLevel.sendParticles(auraParticle,
                            pos.getX() + 0.5 + rx, pos.getY() + 0.8, pos.getZ() + 0.5 + rz,
                            3, 0.05, 0.2, 0.05, 0.01);
                    serverLevel.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                            pos.getX() + 0.5, pos.getY() + 1.8, pos.getZ() + 0.5,
                            2, 0.25, 2.5, 0.25, 0.03);
                }

                // Rayos periódicos alrededor del cráter y pulso sísmico durante la espera
                if (be.remainingTicks % 35 == 0) {
                    RandomSource r = serverLevel.getRandom();
                    double la = r.nextDouble() * Math.PI * 2.0;
                    double lr = 5.0 + r.nextDouble() * 10.0;
                    double lx = pos.getX() + 0.5 + Math.cos(la) * lr;
                    double lz = pos.getZ() + 0.5 + Math.sin(la) * lr;
                    be.spawnVisualLightning(serverLevel, lx, pos.getY() + 4.0, lz);
                    be.shakeNearby(serverLevel, 0.55F, 18, 80.0);
                    serverLevel.playSound(null, pos, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 2.0F, 0.7F);
                }

                // Pitidos finales del sello
                if (be.remainingTicks % 20 == 0) {
                    int sec = be.remainingTicks / 20;
                    if (sec <= 5) {
                        serverLevel.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 1.8F, 1.2F + (5 - sec) * 0.15F);
                        be.shakeNearby(serverLevel, 0.75F, 15, 80.0);
                    }
                    be.overlayNearby(serverLevel, Component.literal("Sello volcánico: " + sec + "s")
                            .withStyle(ChatFormatting.YELLOW), 72.0);
                }

                be.remainingTicks--;
                be.setChanged();
            } else {
                be.unlocked = true;
                be.setChanged();
                be.triggerUnlockShockwave(serverLevel);
            }
            return;
        }

        // Fase 2: Autodestrucción de 1 minuto (overlay discreto + sirena + voz)
        if (be.selfDestructTicks > 0) {
            if (be.selfDestructTicks % 20 == 0) {
                int secLeft = be.selfDestructTicks / 20;

                ChatFormatting color = secLeft <= 10 ? ChatFormatting.DARK_RED : (secLeft <= 15 ? ChatFormatting.RED : ChatFormatting.GOLD);
                be.overlayNearby(serverLevel, Component.literal("⚠ Autodestrucción en " + secLeft + "s ⚠").withStyle(color), 96.0);

                if (secLeft <= 15) {
                    serverLevel.playSound(null, pos, AdminGrimbralMod.SOUND_SIREN_ALARM, SoundSource.BLOCKS, 3.5F, secLeft <= 5 ? 1.15F : 1.0F);
                }

                SoundEvent voiceCue = switch (secLeft) {
                    case 15 -> AdminGrimbralMod.SOUND_VOICE_15S;
                    case 10 -> AdminGrimbralMod.SOUND_VOICE_10;
                    case 9 -> AdminGrimbralMod.SOUND_VOICE_9;
                    case 8 -> AdminGrimbralMod.SOUND_VOICE_8;
                    case 7 -> AdminGrimbralMod.SOUND_VOICE_7;
                    case 6 -> AdminGrimbralMod.SOUND_VOICE_6;
                    case 5 -> AdminGrimbralMod.SOUND_VOICE_5;
                    case 4 -> AdminGrimbralMod.SOUND_VOICE_4;
                    case 3 -> AdminGrimbralMod.SOUND_VOICE_3;
                    case 2 -> AdminGrimbralMod.SOUND_VOICE_2;
                    case 1 -> AdminGrimbralMod.SOUND_VOICE_1;
                    default -> null;
                };
                if (voiceCue != null) {
                    serverLevel.playSound(null, pos, voiceCue, SoundSource.VOICE, 4.5F, 1.0F);
                }

                if (secLeft <= 10) {
                    float shakeIntensity = 0.45F + ((10 - secLeft) * 0.11F);
                    be.shakeNearby(serverLevel, shakeIntensity, 22, 96.0);
                    if (secLeft % 3 == 0) {
                        RandomSource r = serverLevel.getRandom();
                        double a = r.nextDouble() * Math.PI * 2.0;
                        double dist = 4.0 + r.nextDouble() * 12.0;
                        be.spawnVisualLightning(serverLevel, pos.getX() + 0.5 + Math.cos(a) * dist, pos.getY() + 3.0, pos.getZ() + 0.5 + Math.sin(a) * dist);
                    }
                }
            }

            if (be.selfDestructTicks % 4 == 0) {
                serverLevel.sendParticles(ParticleTypes.LAVA,
                        pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                        5, 0.6, 0.4, 0.6, 0.06);
                serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE,
                        pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5,
                        4, 0.5, 0.8, 0.5, 0.04);
            }
            be.selfDestructTicks--;
            be.setChanged();
        } else if (be.selfDestructTicks == 0) {
            be.selfDestructTicks = -1;
            be.detonateAndCreateCrater(serverLevel);
        }
    }

    /**
     * Lluvia de ceniza ambiental y géiseres de vapor/lava en las laderas del volcán.
     */
    private void tickVolcanicAtmosphere(ServerLevel level) {
        long gameTime = level.getGameTime();
        RandomSource rand = level.getRandom();

        // Lluvia de ceniza ligera cada 5 ticks (bajo costo, cubre todo el volcán)
        if (gameTime % 5 == 0) {
            double radius = switch (tier) {
                case COMMON -> 14.0;
                case EPIC -> 22.0;
                case CURSED -> 30.0;
            };
            level.sendParticles(ParticleTypes.ASH,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 8.0, worldPosition.getZ() + 0.5,
                    18, radius * 0.55, 6.0, radius * 0.55, 0.01);
            if (tier != DropLootConfig.Tier.COMMON) {
                level.sendParticles(ParticleTypes.WHITE_ASH,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 7.0, worldPosition.getZ() + 0.5,
                        8, radius * 0.45, 5.0, radius * 0.45, 0.01);
            }
        }

        // Géiseres de vapor/lava cada 3.5 segundos (70 ticks) en la ladera
        int geyserInterval = tier == DropLootConfig.Tier.CURSED ? 55 : 75;
        if (gameTime % geyserInterval == 0) {
            double minR = 4.5;
            double maxR = switch (tier) {
                case COMMON -> 11.0;
                case EPIC -> 18.0;
                case CURSED -> 26.0;
            };
            double angle = rand.nextDouble() * Math.PI * 2.0;
            double dist = minR + rand.nextDouble() * (maxR - minR);
            int gx = (int) Math.round(worldPosition.getX() + Math.cos(angle) * dist);
            int gz = (int) Math.round(worldPosition.getZ() + Math.sin(angle) * dist);

            // Buscar la superficie real de la ladera en (gx, gz)
            int surfaceY = worldPosition.getY();
            for (int y = worldPosition.getY() + 26; y >= worldPosition.getY() - 8; y--) {
                BlockPos check = new BlockPos(gx, y, gz);
                if (!level.getBlockState(check).isAir()) {
                    surfaceY = y + 1;
                    break;
                }
            }

            double px = gx + 0.5;
            double pz = gz + 0.5;
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, px, surfaceY + 0.3, pz, 14, 0.25, 1.8, 0.25, 0.08);
            level.sendParticles(ParticleTypes.LAVA, px, surfaceY + 0.4, pz, 8, 0.3, 1.2, 0.3, 0.12);
            level.playSound(null, new BlockPos(gx, surfaceY, gz), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.4F, 0.75F);

            // Impulsar hacia arriba a cualquier jugador que pase justo encima del géiser
            AABB geyserBox = new AABB(px - 1.4, surfaceY - 0.5, pz - 1.4, px + 1.4, surfaceY + 3.0, pz + 1.4);
            for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, geyserBox)) {
                Vec3 vel = player.getDeltaMovement();
                player.setDeltaMovement(vel.x * 1.15, 0.92, vel.z * 1.15);
                player.hurtMarked = true;
                player.igniteForSeconds(2);
            }
        }
    }

    /**
     * Onda expansiva al desbloquearse el drop para evitar que lo campeen pegados al bloque.
     */
    private void triggerUnlockShockwave(ServerLevel level) {
        double cx = worldPosition.getX() + 0.5;
        double cy = worldPosition.getY() + 0.5;
        double cz = worldPosition.getZ() + 0.5;

        spawnVisualLightning(level, cx, worldPosition.getY() + 1.0, cz);
        shakeNearby(level, 1.4F, 35, 96.0);
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3.0F, 0.65F);
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2.5F, 1.1F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, worldPosition.getY() + 1.0, cz, 2, 0.5, 0.5, 0.5, 0.0);
        level.sendParticles(ParticleTypes.FLAME, cx, cy + 0.5, cz, 45, 1.8, 0.6, 1.8, 0.18);

        // Empuje radial a jugadores en un radio de 6.5 bloques
        AABB pushBox = new AABB(worldPosition).inflate(6.5);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, pushBox)) {
            Vec3 diff = player.position().subtract(cx, cy, cz);
            double horizDist = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
            double nx = horizDist > 0.05 ? diff.x / horizDist : (level.getRandom().nextBoolean() ? 1.0 : -1.0);
            double nz = horizDist > 0.05 ? diff.z / horizDist : 0.5;
            double strength = Math.max(0.75, 1.55 - (horizDist * 0.12));

            player.setDeltaMovement(nx * strength, 0.52, nz * strength);
            player.hurtMarked = true;
            player.igniteForSeconds(2);
            player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 60, 0, false, false));
        }

        overlayNearby(level, Component.literal("¡SUMINISTRO DESBLOQUEADO!")
                .withStyle(ChatFormatting.GREEN), 96.0);
    }

    /**
     * En drops CURSED, marca con Glowing por 30s al primer jugador que saque botín.
     */
    private void applyCursedGreedMark(Player player) {
        if (this.tier != DropLootConfig.Tier.CURSED || this.lootedGlowTriggered) return;
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (!(this.level instanceof ServerLevel serverLevel)) return;

        this.lootedGlowTriggered = true;
        setChanged();

        serverPlayer.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * 30, 0, false, true));
        serverLevel.playSound(null, serverPlayer.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 1.8F, 0.85F);
        serverPlayer.sendOverlayMessage(Component.literal("👁 ¡LA CODICIA TE HA MARCADO POR 30s! 👁").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        overlayNearby(serverLevel, Component.literal("👁 " + serverPlayer.getName().getString() + " tomó el botín maldito 👁").withStyle(ChatFormatting.RED), 96.0);
    }

    public void onChestClosed(ServerLevel level, Player player) {
        if (this.preparing) {
            this.startSequence(level);
            return;
        }
        if (this.unlocked && this.selfDestructTicks < 0) {
            this.selfDestructTicks = 20 * 60; // 1 minuto
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 2.0F, 1.3F);
            shakeNearby(level, 0.9F, 25, 96.0);
            overlayNearby(level, Component.literal("⚠ Núcleo inestable — 60s para detonación ⚠").withStyle(ChatFormatting.RED), 96.0);
        }
    }

    private void spawnVisualLightning(ServerLevel level, double x, double y, double z) {
        EntityType<?> boltType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("lightning_bolt"));
        LightningBolt bolt = boltType != null ? (LightningBolt) boltType.create(level, EntitySpawnReason.EVENT) : null;
        if (bolt != null) {
            bolt.setPos(x, y, z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    private void shakeNearby(ServerLevel level, float intensity, int durationTicks, double radius) {
        AABB box = new AABB(worldPosition).inflate(radius);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            GrimbralNetworking.sendShake(player, intensity, durationTicks);
        }
    }

    private void overlayNearby(ServerLevel level, Component msg, double radius) {
        AABB box = new AABB(worldPosition).inflate(radius);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            player.sendOverlayMessage(msg);
        }
    }

    private void generateTierVolcano(ServerLevel level) {
        RandomSource rand = level.getRandom();
        BlockPos center = this.worldPosition;
        double phaseA = rand.nextDouble() * Math.PI * 2.0;
        double phaseB = rand.nextDouble() * Math.PI * 2.0;

        int maxRadius = switch (tier) {
            case COMMON -> 15;
            case EPIC -> 24;
            case CURSED -> 35;
        };
        int peakHeight = switch (tier) {
            case COMMON -> 6;
            case EPIC -> 14;
            case CURSED -> 24;
        };
        int craterRadius = switch (tier) {
            case COMMON -> 4;
            case EPIC -> 6;
            case CURSED -> 8;
        };
        int craterDepth = switch (tier) {
            case COMMON -> 2;
            case EPIC -> 5;
            case CURSED -> 8;
        };

        VolcanoProtectionManager.registerZone(
                level,
                center,
                maxRadius + 4,
                center.getY() - craterDepth - 8,
                center.getY() + peakHeight + 12
        );

        for (int dx = -maxRadius - 3; dx <= maxRadius + 3; dx++) {
            for (int dz = -maxRadius - 3; dz <= maxRadius + 3; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                double angle = Math.atan2(dz, dx);

                double organicOffset = Math.sin(angle * 3.0 + phaseA) * (maxRadius * 0.10)
                        + Math.cos(angle * 5.0 + phaseB) * (maxRadius * 0.06);
                double effectiveRadius = maxRadius + organicOffset;

                if (dist > effectiveRadius + 2.5) continue;

                BlockPos colBase = center.offset(dx, 0, dz);

                if (tier == DropLootConfig.Tier.CURSED && dist >= effectiveRadius - 1.5 && dist <= effectiveRadius + 2.2) {
                    double bridgeWave = Math.abs(Math.sin(angle * 1.0 + phaseA));
                    if (bridgeWave > 0.14) {
                        for (int y = -2; y <= 0; y++) {
                            BlockPos p = colBase.offset(0, y, 0);
                            if (!p.equals(center)) {
                                level.setBlock(p, y < 0 ? Blocks.LAVA.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                        continue;
                    }
                }

                if (dist > effectiveRadius) continue;

                int surfaceY;
                boolean insideCrater = dist < craterRadius + Math.sin(angle * 4.0 + phaseB) * 1.2;

                if (insideCrater) {
                    double t = dist / Math.max(1.0, craterRadius);
                    surfaceY = (int) Math.round(-craterDepth * (1.0 - t * 0.6));
                    if (dist <= 2.2) surfaceY = -1;
                } else {
                    double slopeT = (dist - craterRadius) / Math.max(1.0, (effectiveRadius - craterRadius));
                    slopeT = Math.max(0.0, Math.min(1.0, slopeT));
                    double curve = tier == DropLootConfig.Tier.CURSED
                            ? Math.pow(1.0 - slopeT, 0.72)
                            : (1.0 - slopeT);
                    double ridgeNoise = Math.sin(angle * 6.0 + dist * 0.4 + phaseA) * (tier == DropLootConfig.Tier.COMMON ? 0.6 : 1.5);
                    surfaceY = (int) Math.round(curve * peakHeight + ridgeNoise);
                }

                for (int y = -6; y <= surfaceY; y++) {
                    BlockPos target = colBase.offset(0, y, 0);
                    if (target.equals(center)) continue;
                    BlockState block = pickVolcanoBlock(rand, tier, y, surfaceY, dist, effectiveRadius, angle, phaseA, insideCrater);
                    level.setBlock(target, block, 2);
                }

                for (int y = surfaceY + 1; y <= peakHeight + 10; y++) {
                    BlockPos above = colBase.offset(0, y, 0);
                    if (above.equals(center)) continue;
                    if (!level.getBlockState(above).isAir()) {
                        level.setBlock(above, Blocks.AIR.defaultBlockState(), 2);
                    }
                }

                if (tier == DropLootConfig.Tier.CURSED && !insideCrater && surfaceY > 4 && rand.nextInt(14) == 0) {
                    BlockPos firePos = colBase.offset(0, surfaceY + 1, 0);
                    if (!firePos.equals(center)) {
                        level.setBlock(colBase.offset(0, surfaceY, 0), Blocks.SOUL_SOIL.defaultBlockState(), 2);
                        level.setBlock(firePos, Blocks.SOUL_FIRE.defaultBlockState(), 2);
                    }
                }
            }
        }

        if (tier != DropLootConfig.Tier.COMMON) {
            int spireCount = tier == DropLootConfig.Tier.CURSED ? 8 : 4;
            for (int i = 0; i < spireCount; i++) {
                double a = (Math.PI * 2.0 * i / spireCount) + phaseA;
                double r = craterRadius + (maxRadius - craterRadius) * (tier == DropLootConfig.Tier.CURSED ? 0.35 : 0.55);
                int sx = (int) Math.round(Math.cos(a) * r);
                int sz = (int) Math.round(Math.sin(a) * r);
                int spireH = tier == DropLootConfig.Tier.CURSED ? (peakHeight + 7) : (peakHeight + 3);
                for (int y = 0; y <= spireH; y++) {
                    int rad = y > spireH - 3 ? 1 : 2;
                    for (int ox = -rad; ox <= rad; ox++) {
                        for (int oz = -rad; oz <= rad; oz++) {
                            if (ox * ox + oz * oz <= rad * rad) {
                                BlockPos spPos = center.offset(sx + ox, y, sz + oz);
                                if (!spPos.equals(center)) {
                                    BlockState spireMat = tier == DropLootConfig.Tier.CURSED
                                            ? (rand.nextBoolean() ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState())
                                            : Blocks.BASALT.defaultBlockState();
                                    level.setBlock(spPos, spireMat, 2);
                                }
                            }
                        }
                    }
                }
            }
        }

        Block dropBlock = switch (tier) {
            case COMMON -> AdminGrimbralMod.DROP_COMMON_BLOCK;
            case EPIC -> AdminGrimbralMod.DROP_EPIC_BLOCK;
            case CURSED -> AdminGrimbralMod.DROP_CURSED_BLOCK;
        };
        level.setBlock(center, dropBlock.defaultBlockState(), 3);
        level.playSound(null, center, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.BLOCKS, 2.5F, 0.55F);
    }

    private BlockState pickVolcanoBlock(RandomSource rand, DropLootConfig.Tier tier, int y, int surfaceY,
                                        double dist, double effectiveRadius, double angle, double phase, boolean insideCrater) {
        boolean isTop = (y == surfaceY);
        double riverWave = Math.sin(angle * (tier == DropLootConfig.Tier.CURSED ? 5.0 : 3.0) + phase);

        if (isTop && !insideCrater && dist > 3.5 && riverWave > 0.86) {
            return Blocks.LAVA.defaultBlockState();
        }
        if (isTop && insideCrater && dist > 2.6 && rand.nextInt(4) == 0) {
            return Blocks.LAVA.defaultBlockState();
        }

        return switch (tier) {
            case COMMON -> {
                if (isTop && riverWave > 0.72 && rand.nextInt(3) == 0) yield Blocks.MAGMA_BLOCK.defaultBlockState();
                int r = rand.nextInt(10);
                if (r < 4) yield Blocks.TUFF.defaultBlockState();
                if (r < 7) yield Blocks.ANDESITE.defaultBlockState();
                if (r < 9) yield Blocks.COBBLESTONE.defaultBlockState();
                yield Blocks.GRAVEL.defaultBlockState();
            }
            case EPIC -> {
                if (isTop && riverWave > 0.68 && rand.nextInt(2) == 0) yield Blocks.MAGMA_BLOCK.defaultBlockState();
                int r = rand.nextInt(12);
                if (r < 5) yield Blocks.BASALT.defaultBlockState();
                if (r < 9) yield Blocks.BLACKSTONE.defaultBlockState();
                if (r < 11) yield Blocks.GILDED_BLACKSTONE.defaultBlockState();
                yield Blocks.MAGMA_BLOCK.defaultBlockState();
            }
            case CURSED -> {
                if (isTop && riverWave > 0.62) yield Blocks.MAGMA_BLOCK.defaultBlockState();
                int r = rand.nextInt(14);
                if (r < 5) yield Blocks.OBSIDIAN.defaultBlockState();
                if (r < 8) yield Blocks.CRYING_OBSIDIAN.defaultBlockState();
                if (r < 11) yield Blocks.POLISHED_BLACKSTONE.defaultBlockState();
                if (r < 13) yield Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
                yield Blocks.MAGMA_BLOCK.defaultBlockState();
            }
        };
    }

    private void detonateAndCreateCrater(ServerLevel level) {
        RandomSource rand = level.getRandom();
        BlockPos center = this.worldPosition;
        double phaseA = rand.nextDouble() * Math.PI * 2.0;
        double phaseB = rand.nextDouble() * Math.PI * 2.0;

        VolcanoProtectionManager.unregisterZone(center);

        int craterRadius = switch (tier) {
            case COMMON -> 15;
            case EPIC -> 23;
            case CURSED -> 33;
        };
        int maxDepth = switch (tier) {
            case COMMON -> 9;
            case EPIC -> 16;
            case CURSED -> 24;
        };
        int clearHeight = switch (tier) {
            case COMMON -> 18;
            case EPIC -> 28;
            case CURSED -> 40;
        };
        int lavaPoolLevel = -maxDepth + (tier == DropLootConfig.Tier.CURSED ? 5 : (tier == DropLootConfig.Tier.EPIC ? 3 : 2));

        level.setBlock(center, Blocks.AIR.defaultBlockState(), 3);

        int totalScan = craterRadius + 7;
        for (int dx = -totalScan; dx <= totalScan; dx++) {
            for (int dz = -totalScan; dz <= totalScan; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                double angle = Math.atan2(dz, dx);

                double lobeNoise = Math.sin(angle * 3.0 + phaseA) * (craterRadius * 0.16)
                        + Math.cos(angle * 5.0 + phaseB) * (craterRadius * 0.10)
                        + Math.sin(angle * 9.0 + phaseA * 1.7) * (craterRadius * 0.05);
                double effectiveR = craterRadius + lobeNoise;

                if (dist > effectiveR + 6.0) continue;

                BlockPos col = center.offset(dx, 0, dz);

                if (dist <= effectiveR) {
                    double norm = dist / Math.max(1.0, effectiveR);
                    double bowl = Math.pow(1.0 - Math.pow(norm, 1.65), 0.85);
                    double terrace = Math.floor(bowl * 5.0) / 5.0;
                    double blendedDepth = (bowl * 0.65 + terrace * 0.35);
                    double fractureNoise = Math.sin(dx * 0.45 + phaseA) * 1.6 + Math.cos(dz * 0.45 + phaseB) * 1.6;

                    int holeFloorY = (int) Math.round(-maxDepth * blendedDepth + fractureNoise);
                    int minSafeY = level.getMinY() + 6 - center.getY();
                    holeFloorY = Math.max(minSafeY, holeFloorY);

                    for (int y = holeFloorY + 1; y <= clearHeight; y++) {
                        BlockPos p = col.offset(0, y, 0);
                        if (y <= lavaPoolLevel && norm < 0.48) {
                            level.setBlock(p, Blocks.LAVA.defaultBlockState(), 2);
                        } else if (!level.getBlockState(p).isAir()) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }

                    for (int layer = 0; layer < 3; layer++) {
                        BlockPos floorPos = col.offset(0, holeFloorY - layer, 0);
                        if (floorPos.getY() <= level.getMinY() + 2) continue;
                        BlockState crust = pickCraterWallBlock(rand, tier, layer == 0, norm, angle, phaseA);
                        level.setBlock(floorPos, crust, 2);
                    }

                    if (tier == DropLootConfig.Tier.CURSED && norm > 0.25 && norm < 0.75 && rand.nextInt(45) == 0) {
                        int stumpH = 2 + rand.nextInt(4);
                        for (int sy = 1; sy <= stumpH; sy++) {
                            level.setBlock(col.offset(0, holeFloorY + sy, 0),
                                    rand.nextBoolean() ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
                        }
                    }
                } else {
                    double rimT = 1.0 - ((dist - effectiveR) / 6.0);
                    double rimWave = Math.sin(angle * 6.0 + phaseB) * 1.2 + Math.cos(dx * 0.5) * 0.8;
                    int rimHeight = (int) Math.round(rimT * (tier == DropLootConfig.Tier.CURSED ? 4.5 : 2.8) + rimWave);

                    for (int y = 1; y <= clearHeight; y++) {
                        BlockPos p = col.offset(0, y, 0);
                        if (y <= rimHeight) {
                            level.setBlock(p, pickCraterWallBlock(rand, tier, y == rimHeight, 1.0, angle, phaseB), 2);
                        } else if (!level.getBlockState(p).isAir()) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }

                    if (rimHeight >= 0) {
                        level.setBlock(col, pickCraterWallBlock(rand, tier, rimHeight == 0, 1.0, angle, phaseA), 2);
                    }

                    if (rimHeight > 0 && rand.nextInt(14) == 0) {
                        BlockState fire = tier == DropLootConfig.Tier.CURSED ? Blocks.SOUL_FIRE.defaultBlockState() : Blocks.FIRE.defaultBlockState();
                        level.setBlock(col.offset(0, rimHeight + 1, 0), fire, 2);
                    }
                }
            }
        }

        spawnVisualLightning(level, center.getX() + 0.5, center.getY() - 2.0, center.getZ() + 0.5);
        for (int i = 0; i < 4; i++) {
            double a = (Math.PI / 2.0) * i + phaseA;
            spawnVisualLightning(level, center.getX() + Math.cos(a) * (craterRadius * 0.55), center.getY(), center.getZ() + Math.sin(a) * (craterRadius * 0.55));
        }

        shakeNearby(level, 2.2F, 55, 112.0);
        level.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4.5F, 0.45F);
        level.playSound(null, center, AdminGrimbralMod.SOUND_VOICE_EXPLODED, SoundSource.VOICE, 4.5F, 1.0F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5,
                12, 5.0, 3.0, 5.0, 0.0);
        level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                center.getX() + 0.5, center.getY() - 2.0, center.getZ() + 0.5,
                45, 6.0, 4.0, 6.0, 0.04);
        overlayNearby(level, Component.literal("💥 DROP EXPLOTADO 💥").withStyle(ChatFormatting.DARK_RED), 112.0);
    }

    private BlockState pickCraterWallBlock(RandomSource rand, DropLootConfig.Tier tier, boolean surface, double normDist, double angle, double phase) {
        double vein = Math.sin(angle * 7.0 + normDist * 8.0 + phase);
        if (surface && vein > 0.78 && rand.nextInt(3) == 0) {
            return Blocks.MAGMA_BLOCK.defaultBlockState();
        }
        int r = rand.nextInt(20);
        if (tier == DropLootConfig.Tier.CURSED) {
            if (r < 6) return Blocks.OBSIDIAN.defaultBlockState();
            if (r < 11) return Blocks.BLACKSTONE.defaultBlockState();
            if (r < 15) return Blocks.BASALT.defaultBlockState();
            if (r < 18) return Blocks.CRYING_OBSIDIAN.defaultBlockState();
            return Blocks.MAGMA_BLOCK.defaultBlockState();
        }
        if (r < 6) return Blocks.BLACKSTONE.defaultBlockState();
        if (r < 11) return Blocks.BASALT.defaultBlockState();
        if (r < 15) return Blocks.TUFF.defaultBlockState();
        if (r < 18) return Blocks.COARSE_DIRT.defaultBlockState();
        return Blocks.GRAVEL.defaultBlockState();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Tier", tier.name());
        output.putBoolean("Initialized", initialized);
        output.putBoolean("Preparing", preparing);
        output.putBoolean("Unlocked", unlocked);
        output.putBoolean("VolcanoGenerated", volcanoGenerated);
        output.putBoolean("LootedGlowTriggered", lootedGlowTriggered);
        output.putInt("RemainingTicks", remainingTicks);
        output.putInt("SelfDestructTicks", selfDestructTicks);
        ContainerHelper.saveAllItems(output, items);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String t = input.getStringOr("Tier", "COMMON");
        try { this.tier = DropLootConfig.Tier.valueOf(t); } catch (Exception e) { this.tier = DropLootConfig.Tier.COMMON; }
        this.initialized = input.getBooleanOr("Initialized", false);
        this.preparing = input.getBooleanOr("Preparing", true);
        this.unlocked = input.getBooleanOr("Unlocked", false);
        this.volcanoGenerated = input.getBooleanOr("VolcanoGenerated", false);
        this.lootedGlowTriggered = input.getBooleanOr("LootedGlowTriggered", false);
        this.remainingTicks = input.getIntOr("RemainingTicks", 0);
        this.selfDestructTicks = input.getIntOr("SelfDestructTicks", -1);
        ContainerHelper.loadAllItems(input, items);
    }

    @Override
    public int getContainerSize() { return CONTAINER_SIZE; }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) if (!stack.isEmpty()) return false;
        return true;
    }

    @Override
    public ItemStack getItem(int slot) { return items.get(slot); }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack result = ContainerHelper.removeItem(items, slot, amount);
        if (!result.isEmpty()) setChanged();
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (stack.getCount() > getMaxStackSize()) stack.setCount(getMaxStackSize());
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }

    @Override
    public void clearContent() { items.clear(); setChanged(); }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.admin_grimbral.drop_" + tier.name().toLowerCase());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory playerInventory, Player player) {
        if (this.level instanceof ServerLevel) {
            this.activeViewers++;
        }
        return new ChestMenu(MenuType.GENERIC_9x3, syncId, playerInventory, this, 3) {
            @Override
            public ItemStack quickMoveStack(Player quickPlayer, int index) {
                ItemStack moved = super.quickMoveStack(quickPlayer, index);
                if (!moved.isEmpty() && index < CONTAINER_SIZE) {
                    GrimbralDropBlockEntity.this.applyCursedGreedMark(quickPlayer);
                }
                return moved;
            }

            @Override
            public void clicked(int slotId, int button, net.minecraft.world.inventory.ClickType clickType, Player clickPlayer) {
                ItemStack before = (slotId >= 0 && slotId < CONTAINER_SIZE) ? getSlot(slotId).getItem().copy() : ItemStack.EMPTY;
                super.clicked(slotId, button, clickType, clickPlayer);
                if (!before.isEmpty() && slotId >= 0 && slotId < CONTAINER_SIZE) {
                    ItemStack after = getSlot(slotId).getItem();
                    if (after.isEmpty() || after.getCount() < before.getCount()) {
                        GrimbralDropBlockEntity.this.applyCursedGreedMark(clickPlayer);
                    }
                }
            }

            @Override
            public void removed(Player closingPlayer) {
                super.removed(closingPlayer);
                if (GrimbralDropBlockEntity.this.level instanceof ServerLevel serverLevel) {
                    GrimbralDropBlockEntity.this.activeViewers = Math.max(0, GrimbralDropBlockEntity.this.activeViewers - 1);
                    if (GrimbralDropBlockEntity.this.activeViewers == 0) {
                        GrimbralDropBlockEntity.this.onChestClosed(serverLevel, closingPlayer);
                    }
                }
            }
        };
    }
}