package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.world.VolcanoProtectionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class GrimbralDropBlockEntity extends BlockEntity implements Container, MenuProvider {
    private static final int CONTAINER_SIZE = 27;

    private DropLootConfig.Tier tier = DropLootConfig.Tier.COMMON;
    private boolean initialized = false;
    private boolean landingFinished = false;
    private boolean volcanoGenerated = false;
    private boolean countdownActive = false;
    private int ticksRemaining = 0;
    private int selfDestructTicks = -1;
    private int activeViewers = 0;
    private final List<ItemStack> items = net.minecraft.core.NonNullList.withSize(CONTAINER_SIZE, ItemStack.EMPTY);

    public GrimbralDropBlockEntity(BlockPos pos, BlockState state) {
        super(AdminGrimbralMod.DROP_BLOCK_ENTITY, pos, state);
    }

    public void prepareSetup(DropLootConfig.Tier tier) {
        this.tier = tier;
        this.initialized = true;
        this.landingFinished = false;
        this.volcanoGenerated = false;
        this.countdownActive = false;
        this.selfDestructTicks = -1;
        this.ticksRemaining = DropLootConfig.getSequenceTicks();
        this.items.clear();
        List<ItemStack> loot = DropLootConfig.buildLoot(tier);
        for (int i = 0; i < Math.min(loot.size(), CONTAINER_SIZE); i++) {
            this.items.set(i, loot.get(i));
        }
        setChanged();
    }

    public void startSequence(ServerLevel level) {
        this.countdownActive = true;
        this.ticksRemaining = DropLootConfig.getSequenceTicks();
        setChanged();
        broadcastToNearby(level, Component.literal("[Suministro " + tier.name() + "] Impacto inminente en "
                + (ticksRemaining / 20) + "s en X:" + worldPosition.getX() + " Z:" + worldPosition.getZ())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }

    public boolean isLandingFinished() {
        return landingFinished;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, GrimbralDropBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;

        if (!be.initialized) {
            be.prepareSetup(DropLootConfig.Tier.COMMON);
        }

        // Fase 1: Descenso / caída orbital
        if (be.countdownActive && !be.landingFinished) {
            if (be.ticksRemaining > 0) {
                if (be.ticksRemaining % 10 == 0) {
                    serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5,
                            8, 0.4, 1.5, 0.4, 0.02);
                    serverLevel.sendParticles(ParticleTypes.FLAME,
                            pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                            6, 0.3, 0.4, 0.3, 0.03);
                }
                if (be.ticksRemaining % 20 == 0 && be.ticksRemaining <= 100) {
                    serverLevel.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 1.0F, 1.5F);
                }
                be.ticksRemaining--;
                be.setChanged();
            } else {
                be.landingFinished = true;
                be.countdownActive = false;
                be.setChanged();
                serverLevel.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.5F, 0.7F);
                serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                        pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        2, 0.5, 0.5, 0.5, 0.0);
                be.broadcastToNearby(serverLevel, Component.literal("[Suministro " + be.tier.name() + "] ¡El suministro ha aterrizado y ya se puede abrir!")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            }
            return;
        }

        // Fase 2: Autodestrucción de 1 minuto tras abrir/cerrar
        if (be.selfDestructTicks > 0) {
            if (be.selfDestructTicks % 20 == 0) {
                int secLeft = be.selfDestructTicks / 20;
                float pitch = secLeft <= 10 ? 1.8F : 1.1F;
                serverLevel.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 1.2F, pitch);
                if (secLeft == 30 || secLeft == 15 || secLeft <= 10) {
                    be.broadcastToNearby(serverLevel, Component.literal("[ALERTA VOLCÁNICA] Autodestrucción en " + secLeft + "s...")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                }
            }
            if (be.selfDestructTicks % 5 == 0) {
                serverLevel.sendParticles(ParticleTypes.LAVA,
                        pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                        4, 0.5, 0.3, 0.5, 0.05);
            }
            be.selfDestructTicks--;
            be.setChanged();
        } else if (be.selfDestructTicks == 0) {
            be.selfDestructTicks = -1;
            be.detonateAndCreateCrater(serverLevel);
        }
    }

    public void onChestOpened(ServerLevel level, Player player) {
        if (!volcanoGenerated) {
            volcanoGenerated = true;
            generateTierVolcano(level);
            setChanged();
        }
    }

    public void onChestClosed(ServerLevel level, Player player) {
        if (selfDestructTicks < 0) {
            selfDestructTicks = 20 * 60; // 1 minuto
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 1.0F, 1.4F);
            broadcastToNearby(level, Component.literal("[PELIGRO] ¡El núcleo del volcán " + tier.name() + " se ha activado! Explotará en 60 segundos.")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }
    }

    /**
     * Genera un volcán único según el tier (COMMON, EPIC, CURSED) con relieve orgánico y obstáculos.
     */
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

        // Registrar zona protegida contra pico de jugadores no-OP
        VolcanoProtectionManager.protectZone(level, center, maxRadius + 4, peakHeight + 12, craterDepth + 8);

        for (int dx = -maxRadius - 3; dx <= maxRadius + 3; dx++) {
            for (int dz = -maxRadius - 3; dz <= maxRadius + 3; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                double angle = Math.atan2(dz, dx);

                // Deformación orgánica del perímetro para evitar círculos perfectos
                double organicOffset = Math.sin(angle * 3.0 + phaseA) * (maxRadius * 0.10)
                        + Math.cos(angle * 5.0 + phaseB) * (maxRadius * 0.06);
                double effectiveRadius = maxRadius + organicOffset;

                if (dist > effectiveRadius + 2.5) continue;

                BlockPos colBase = center.offset(dx, 0, dz);

                // Foso perimetral de lava exclusivo del tier CURSED para dificultar acceso
                if (tier == DropLootConfig.Tier.CURSED && dist >= effectiveRadius - 1.5 && dist <= effectiveRadius + 2.2) {
                    // Dejar 2 puentes estrechos de obsidiana quebrada para poder cruzar con riesgo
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

                // Perfil vertical según distancia al centro
                int surfaceY;
                boolean insideCrater = dist < craterRadius + Math.sin(angle * 4.0 + phaseB) * 1.2;

                if (insideCrater) {
                    // Plataforma central alrededor del cofre
                    double t = dist / Math.max(1.0, craterRadius);
                    surfaceY = (int) Math.round(-craterDepth * (1.0 - t * 0.6));
                    if (dist <= 2.2) surfaceY = -1; // Base firme bajo el cofre
                } else {
                    double slopeT = (dist - craterRadius) / Math.max(1.0, (effectiveRadius - craterRadius));
                    slopeT = Math.max(0.0, Math.min(1.0, slopeT));
                    // CURSED tiene paredes más empinadas y escarpadas cerca de la cima
                    double curve = tier == DropLootConfig.Tier.CURSED
                            ? Math.pow(1.0 - slopeT, 0.72)
                            : (1.0 - slopeT);
                    double ridgeNoise = Math.sin(angle * 6.0 + dist * 0.4 + phaseA) * (tier == DropLootConfig.Tier.COMMON ? 0.6 : 1.5);
                    surfaceY = (int) Math.round(curve * peakHeight + ridgeNoise);
                }

                // Rellenar columna desde -6 hasta surfaceY
                for (int y = -6; y <= surfaceY; y++) {
                    BlockPos target = colBase.offset(0, y, 0);
                    if (target.equals(center)) continue;
                    BlockState block = pickVolcanoBlock(rand, tier, y, surfaceY, dist, effectiveRadius, angle, phaseA, insideCrater);
                    level.setBlock(target, block, 2);
                }

                // Limpiar aire por encima de la superficie del volcán
                for (int y = surfaceY + 1; y <= peakHeight + 10; y++) {
                    BlockPos above = colBase.offset(0, y, 0);
                    if (above.equals(center)) continue;
                    if (!level.getBlockState(above).isAir()) {
                        level.setBlock(above, Blocks.AIR.defaultBlockState(), 2);
                    }
                }

                // Fuego azul decorativo y peligroso en terrazas del tier CURSED
                if (tier == DropLootConfig.Tier.CURSED && !insideCrater && surfaceY > 4 && rand.nextInt(14) == 0) {
                    BlockPos firePos = colBase.offset(0, surfaceY + 1, 0);
                    if (!firePos.equals(center)) {
                        level.setBlock(colBase.offset(0, surfaceY, 0), Blocks.SOUL_SOIL.defaultBlockState(), 2);
                        level.setBlock(firePos, Blocks.SOUL_FIRE.defaultBlockState(), 2);
                    }
                }
            }
        }

        // Generar columnas/espinas naturales en EPIC y CURSED para dificultar el ascenso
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

        // Asegurar que el bloque del cofre siga intacto y visible en el centro
        Block dropBlock = switch (tier) {
            case COMMON -> AdminGrimbralMod.DROP_COMMON_BLOCK;
            case EPIC -> AdminGrimbralMod.DROP_EPIC_BLOCK;
            case CURSED -> AdminGrimbralMod.DROP_CURSED_BLOCK;
        };
        level.setBlock(center, dropBlock.defaultBlockState(), 3);
        level.playSound(null, center, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.BLOCKS, 2.0F, 0.6F);
    }

    private BlockState pickVolcanoBlock(RandomSource rand, DropLootConfig.Tier tier, int y, int surfaceY,
                                        double dist, double effectiveRadius, double angle, double phase, boolean insideCrater) {
        boolean isTop = (y == surfaceY);
        double riverWave = Math.sin(angle * (tier == DropLootConfig.Tier.CURSED ? 5.0 : 3.0) + phase);

        // Ríos de lava bajando por las grietas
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

    /**
     * Detona el suministro, elimina el volcán y esculpe un cráter natural realista (sin patrón de ajedrez).
     */
    private void detonateAndCreateCrater(ServerLevel level) {
        RandomSource rand = level.getRandom();
        BlockPos center = this.worldPosition;
        double phaseA = rand.nextDouble() * Math.PI * 2.0;
        double phaseB = rand.nextDouble() * Math.PI * 2.0;

        VolcanoProtectionManager.unprotectZone(level, center);

        int craterRadius = switch (tier) {
            case COMMON -> 14;
            case EPIC -> 22;
            case CURSED -> 32;
        };
        int maxDepth = switch (tier) {
            case COMMON -> 6;
            case EPIC -> 10;
            case CURSED -> 14;
        };
        int clearHeight = switch (tier) {
            case COMMON -> 14;
            case EPIC -> 24;
            case CURSED -> 36;
        };

        // Limpiar el cofre primero
        level.setBlock(center, Blocks.AIR.defaultBlockState(), 3);

        for (int dx = -craterRadius - 4; dx <= craterRadius + 4; dx++) {
            for (int dz = -craterRadius - 4; dz <= craterRadius + 4; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                double angle = Math.atan2(dz, dx);

                // Borde irregular del cráter
                double edgeNoise = Math.sin(angle * 3.0 + phaseA) * (craterRadius * 0.14)
                        + Math.cos(angle * 7.0 + phaseB) * (craterRadius * 0.08);
                double effectiveR = craterRadius + edgeNoise;

                if (dist > effectiveR + 3.0) continue;

                BlockPos col = center.offset(dx, 0, dz);

                if (dist <= effectiveR) {
                    // Profundidad parabólica irregular
                    double norm = dist / Math.max(1.0, effectiveR);
                    double depthNoise = Math.sin(dx * 0.35 + phaseA) * 1.4 + Math.cos(dz * 0.35 + phaseB) * 1.4;
                    int holeFloorY = (int) Math.round(-maxDepth * (1.0 - norm * norm) + depthNoise);
                    // Evitar perforar por debajo de minY + 5
                    int minSafeY = level.getMinY() + 5 - center.getY();
                    holeFloorY = Math.max(minSafeY, holeFloorY);

                    // Vaciar el volcán y excavar el cráter
                    for (int y = holeFloorY + 1; y <= clearHeight; y++) {
                        BlockPos p = col.offset(0, y, 0);
                        if (!level.getBlockState(p).isAir()) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }

                    // Revestir el suelo del cráter con roca quemada y magma natural (sin patrón repetitivo)
                    for (int layer = 0; layer < 3; layer++) {
                        BlockPos floorPos = col.offset(0, holeFloorY - layer, 0);
                        if (floorPos.getY() <= level.getMinY() + 1) continue;
                        BlockState crust = pickCraterCrust(rand, layer == 0, norm);
                        level.setBlock(floorPos, crust, 2);
                    }
                } else {
                    // Anillo exterior de escombros quemados alrededor del cráter
                    for (int y = 1; y <= clearHeight; y++) {
                        BlockPos p = col.offset(0, y, 0);
                        if (!level.getBlockState(p).isAir()) {
                            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                    if (rand.nextInt(3) != 0) {
                        BlockPos rimPos = col.offset(0, 0, 0);
                        level.setBlock(rimPos, pickCraterCrust(rand, true, 1.0), 2);
                    }
                }
            }
        }

        level.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4.0F, 0.5F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5,
                8, 4.0, 2.0, 4.0, 0.0);
        broadcastToNearby(level, Component.literal("[Suministro " + tier.name() + "] ¡El volcán ha colapsado dejando un cráter humeante!")
                .withStyle(ChatFormatting.GOLD));
    }

    private BlockState pickCraterCrust(RandomSource rand, boolean surface, double normDist) {
        if (surface && normDist < 0.35 && rand.nextInt(5) == 0) {
            return Blocks.LAVA.defaultBlockState();
        }
        int r = rand.nextInt(20);
        if (r < 5) return Blocks.BLACKSTONE.defaultBlockState();
        if (r < 9) return Blocks.BASALT.defaultBlockState();
        if (r < 12) return Blocks.OBSIDIAN.defaultBlockState();
        if (r < 15) return Blocks.COARSE_DIRT.defaultBlockState();
        if (r < 18) return Blocks.GRAVEL.defaultBlockState();
        return Blocks.MAGMA_BLOCK.defaultBlockState();
    }

    private void broadcastToNearby(ServerLevel level, Component msg) {
        AABB box = new AABB(worldPosition).inflate(128.0);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            player.sendSystemMessage(msg);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Tier", tier.name());
        output.putBoolean("Initialized", initialized);
        output.putBoolean("LandingFinished", landingFinished);
        output.putBoolean("VolcanoGenerated", volcanoGenerated);
        output.putBoolean("CountdownActive", countdownActive);
        output.putInt("TicksRemaining", ticksRemaining);
        output.putInt("SelfDestructTicks", selfDestructTicks);
        ContainerHelper.saveAllItems(output, (net.minecraft.core.NonNullList<ItemStack>) items);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String t = input.getStringOr("Tier", "COMMON");
        try { this.tier = DropLootConfig.Tier.valueOf(t); } catch (Exception e) { this.tier = DropLootConfig.Tier.COMMON; }
        this.initialized = input.getBooleanOr("Initialized", false);
        this.landingFinished = input.getBooleanOr("LandingFinished", false);
        this.volcanoGenerated = input.getBooleanOr("VolcanoGenerated", false);
        this.countdownActive = input.getBooleanOr("CountdownActive", false);
        this.ticksRemaining = input.getIntOr("TicksRemaining", 0);
        this.selfDestructTicks = input.getIntOr("SelfDestructTicks", -1);
        ContainerHelper.loadAllItems(input, (net.minecraft.core.NonNullList<ItemStack>) items);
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
        if (this.level instanceof ServerLevel serverLevel) {
            if (this.activeViewers == 0) {
                this.onChestOpened(serverLevel, player);
            }
            this.activeViewers++;
        }
        return new ChestMenu(MenuType.GENERIC_9x3, syncId, playerInventory, this, 3) {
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