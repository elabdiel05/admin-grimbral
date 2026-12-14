package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.network.GrimbralNetworking;
import com.grimbral.admin.world.VolcanoProtectionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class GrimbralDropBlockEntity extends RandomizableContainerBlockEntity {
    private static final int VOLCANO_RADIUS = 24;
    private static final int VOLCANO_HEIGHT = 13;
    private static final int VOLCANO_DEPTH = 4;

    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
    private int ticksElapsed = 0;
    private int totalTicks = 240;
    private boolean preparing = true;
    private boolean unlocked = false;
    private boolean selfDestructArmed = false;
    private int selfDestructTicks = 1200; // 1 minuto exacto (60 * 20)
    private DropLootConfig.Tier tier = DropLootConfig.Tier.COMMON;

    public GrimbralDropBlockEntity(BlockPos pos, BlockState state) {
        super(AdminGrimbralMod.DROP_BLOCK_ENTITY, pos, state);
        if (state.getBlock() instanceof GrimbralDropBlock dropBlock) {
            this.tier = dropBlock.getTier();
        }
    }

    public void prepareSetup(DropLootConfig.Tier tier) {
        this.tier = tier;
        this.preparing = true;
        this.unlocked = false;
        this.selfDestructArmed = false;
        this.ticksElapsed = 0;
        setChanged();
    }

    public void onMenuClosed() {
        if (!(level instanceof ServerLevel sl)) return;
        if (this.preparing) {
            startSequence(sl);
        } else if (this.unlocked && !this.selfDestructArmed) {
            // Al abrir y cerrar el cofre desbloqueado, inicia cuenta regresiva de 1 minuto para explosión
            this.selfDestructArmed = true;
            this.selfDestructTicks = 1200;
            sl.playSound(null, worldPosition, SoundEvents.TNT_PRIMED, SoundSource.MASTER, 2.5F, 0.7F);
            for (ServerPlayer p : sl.players()) {
                if (p.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) <= 45 * 45) {
                    p.sendSystemMessage(Component.literal("[ALERTA] ¡El volcán colapsará en 1 minuto! ¡Salgan del cráter!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                }
            }
            setChanged();
        }
    }

    public void startSequence(ServerLevel level) {
        this.preparing = false;
        this.totalTicks = DropLootConfig.getSequenceTicks();
        this.ticksElapsed = 0;
        this.unlocked = false;
        this.selfDestructArmed = false;

        boolean hasCustomItems = false;
        for (ItemStack s : items) {
            if (!s.isEmpty()) {
                hasCustomItems = true;
                break;
            }
        }
        if (!hasCustomItems) {
            fillRandomizedDefaultLoot(level.getRandom());
        }

        String tierLabel = switch (tier) {
            case COMMON -> "COMÚN";
            case EPIC -> "ÉPICO";
            case CURSED -> "MALDITO";
        };

        Component announcement = Component.literal("")
                .append(Component.literal("[GRIMBRAL DROP] ").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD))
                .append(Component.literal("Un volcán gigante ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(tierLabel).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                .append(Component.literal(" ha surgido en ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(worldPosition.getX() + ", " + worldPosition.getY() + ", " + worldPosition.getZ()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));

        level.getServer().getPlayerList().broadcastSystemMessage(announcement, false);
        level.playSound(null, worldPosition, AdminGrimbralMod.SOUND_DROP_RUMBLE, SoundSource.MASTER, 2.5F, 0.85F);

        buildGiantVolcanoAntiLag(level);
        VolcanoProtectionManager.registerZone(level, worldPosition, VOLCANO_RADIUS + 1, worldPosition.getY() - VOLCANO_DEPTH - 1, worldPosition.getY() + VOLCANO_HEIGHT + 4);
        strikeAround(level, 6);
        shakeNearby(level, 1.6F, totalTicks);
        setChanged();
    }

    private void fillRandomizedDefaultLoot(RandomSource rand) {
        List<ItemStack> defaults = DropLootConfig.buildLoot(tier);
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 27; i++) slots.add(i);
        Collections.shuffle(slots, new java.util.Random(rand.nextLong()));

        int idx = 0;
        for (ItemStack stack : defaults) {
            int remaining = stack.getCount();
            while (remaining > 0 && idx < slots.size()) {
                int split = remaining > 2 ? 1 + rand.nextInt(Math.max(1, remaining / 2)) : remaining;
                ItemStack piece = stack.copy();
                piece.setCount(split);
                items.set(slots.get(idx++), piece);
                remaining -= split;
            }
        }
    }

    // Construcción optimizada con flag=2 (sin recálculo de luz/vecinos por bloque = cero lag)
    private void buildGiantVolcanoAntiLag(ServerLevel level) {
        RandomSource rand = level.getRandom();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int cx = worldPosition.getX();
        int cy = worldPosition.getY();
        int cz = worldPosition.getZ();

        for (int dx = -VOLCANO_RADIUS; dx <= VOLCANO_RADIUS; dx++) {
            for (int dz = -VOLCANO_RADIUS; dz <= VOLCANO_RADIUS; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > VOLCANO_RADIUS) continue;

                // Pedestal central del cofre (radio <= 2.2)
                if (dist <= 2.2) {
                    for (int y = 0; y <= VOLCANO_HEIGHT + 4; y++) {
                        if (dx == 0 && dz == 0 && y == 0) continue;
                        cursor.set(cx + dx, cy + y, cz + dz);
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                    }
                    cursor.set(cx + dx, cy - 1, cz + dz);
                    level.setBlock(cursor, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
                    for (int y = -2; y >= -VOLCANO_DEPTH; y--) {
                        cursor.set(cx + dx, cy + y, cz + dz);
                        level.setBlock(cursor, Blocks.OBSIDIAN.defaultBlockState(), 2);
                    }
                    continue;
                }

                // Anillo de lava ardiente rodeando el pedestal (radio 2.2 a 6.5)
                if (dist <= 6.5) {
                    for (int y = 0; y <= VOLCANO_HEIGHT + 4; y++) {
                        cursor.set(cx + dx, cy + y, cz + dz);
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                    }
                    cursor.set(cx + dx, cy - 1, cz + dz);
                    level.setBlock(cursor, Blocks.LAVA.defaultBlockState(), 2);
                    for (int y = -2; y >= -VOLCANO_DEPTH; y--) {
                        cursor.set(cx + dx, cy + y, cz + dz);
                        level.setBlock(cursor, Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
                    }
                    continue;
                }

                // Montaña volcánica masiva (radio 6.5 a 24)
                double norm = (dist - 6.5) / (VOLCANO_RADIUS - 6.5);
                double ridge = Math.sin(norm * Math.PI);
                int jitter = rand.nextInt(3) - 1;
                int topY = Math.max(0, (int) Math.round(ridge * VOLCANO_HEIGHT) + jitter);

                for (int y = -VOLCANO_DEPTH; y <= topY; y++) {
                    cursor.set(cx + dx, cy + y, cz + dz);
                    if (y == topY && dist < 11.5 && rand.nextFloat() < 0.12F) {
                        // Vetas de lava estáticas en la boca del cráter (sin tickear fluidos en masa)
                        level.setBlock(cursor, Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
                    } else {
                        int pick = rand.nextInt(6);
                        BlockState mat = switch (pick) {
                            case 0, 1 -> Blocks.BLACKSTONE.defaultBlockState();
                            case 2 -> Blocks.BASALT.defaultBlockState();
                            case 3 -> Blocks.MAGMA_BLOCK.defaultBlockState();
                            case 4 -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
                            default -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
                        };
                        level.setBlock(cursor, mat, 2);
                    }
                }

                // Despejar aire encima y poner llamas en la cima
                for (int y = topY + 1; y <= topY + 5; y++) {
                    cursor.set(cx + dx, cy + y, cz + dz);
                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                }
                if (rand.nextFloat() < 0.14F && topY >= 3) {
                    cursor.set(cx + dx, cy + topY + 1, cz + dz);
                    level.setBlock(cursor, Blocks.FIRE.defaultBlockState(), 2);
                }
            }
        }
    }

    private void detonateAndEraseVolcano(ServerLevel level) {
        VolcanoProtectionManager.unregisterZone(worldPosition);
        items.clear(); // Desaparece todo el loot restante del cofre

        int cx = worldPosition.getX();
        int cy = worldPosition.getY();
        int cz = worldPosition.getZ();

        // Explosión visual y sonora contenida en el centro (sin romper bloques fuera del volcán)
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.MASTER, 4.0F, 0.65F);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx + 0.5, cy + 2.0, cz + 0.5, 8, 6.0, 3.0, 6.0, 0.1);
        level.sendParticles(ParticleTypes.LAVA, cx + 0.5, cy + 2.0, cz + 0.5, 80, 10.0, 4.0, 10.0, 0.2);
        shakeNearby(level, 3.0F, 45);

        // Dañar entidades que no escaparon del cráter
        for (ServerPlayer p : level.players()) {
            double dSq = p.distanceToSqr(cx + 0.5, cy + 0.5, cz + 0.5);
            if (dSq <= VOLCANO_RADIUS * VOLCANO_RADIUS) {
                float dmg = (float) Math.max(6.0, 26.0 - Math.sqrt(dSq));
                p.hurtServer(level, level.damageSources().explosion(null, null), dmg);
            }
        }

        // Borrar por completo el volcán y dejar un cráter hueco limpio (radio 24)
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -VOLCANO_RADIUS; dx <= VOLCANO_RADIUS; dx++) {
            for (int dz = -VOLCANO_RADIUS; dz <= VOLCANO_RADIUS; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > VOLCANO_RADIUS) continue;

                // Profundidad del hueco final (más hondo en el centro, suave en los bordes)
                double bowl = 1.0 - (dist / VOLCANO_RADIUS);
                int craterBottom = -(int) Math.round(bowl * (VOLCANO_DEPTH + 2));

                for (int y = VOLCANO_HEIGHT + 6; y >= craterBottom; y--) {
                    cursor.set(cx + dx, cy + y, cz + dz);
                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                }

                // Suelo quemado en el fondo del hueco
                cursor.set(cx + dx, cy + craterBottom - 1, cz + dz);
                if (!level.getBlockState(cursor).isAir()) {
                    level.setBlock(cursor, (dx + dz) % 2 == 0 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState(), 2);
                }
            }
        }
    }

    private void strikeAround(ServerLevel level, int count) {
        RandomSource rand = level.getRandom();
        for (int i = 0; i < count; i++) {
            double angle = rand.nextDouble() * Math.PI * 2;
            double dist = 4.0 + rand.nextDouble() * (VOLCANO_RADIUS - 5.0);
            double lx = worldPosition.getX() + 0.5 + Math.cos(angle) * dist;
            double lz = worldPosition.getZ() + 0.5 + Math.sin(angle) * dist;
            LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
            if (bolt != null) {
                bolt.setVisualOnly(true);
                bolt.snapTo(lx, worldPosition.getY() + 3.0, lz);
                level.addFreshEntity(bolt);
            }
        }
    }

    private void shakeNearby(ServerLevel level, float intensity, int durationTicks) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) <= 64 * 64) {
                GrimbralNetworking.sendShake(p, intensity, durationTicks);
            }
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, GrimbralDropBlockEntity be) {
        if (!(level instanceof ServerLevel sl) || be.preparing) return;

        // Fase 1: Desbloqueo del volcán
        if (!be.unlocked) {
            be.ticksElapsed++;
            if (be.ticksElapsed % 5 == 0) {
                sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 4.0, pos.getZ() + 0.5, 6, 5.0, 2.0, 5.0, 0.04);
                sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 4, 4.0, 1.0, 4.0, 0.05);
            }
            if (be.ticksElapsed % 25 == 0) {
                be.strikeAround(sl, 3);
            }
            if (be.ticksElapsed == be.totalTicks / 2) {
                sl.playSound(null, pos, AdminGrimbralMod.SOUND_DROP_SCREAM, SoundSource.MASTER, 2.2F, 0.9F);
            }
            if (be.ticksElapsed >= be.totalTicks) {
                be.finishUnlock(sl);
            }
            return;
        }

        // Fase 2: Cuenta regresiva de 1 minuto después de abrir y cerrar el cofre
        if (be.selfDestructArmed) {
            be.selfDestructTicks--;

            // Sonido de alarma audible cerca del drop cada segundo (y más rápido en los últimos 10s)
            boolean playBeep = (be.selfDestructTicks > 200 && be.selfDestructTicks % 20 == 0)
                    || (be.selfDestructTicks <= 200 && be.selfDestructTicks > 0 && be.selfDestructTicks % 10 == 0);

            if (playBeep) {
                float pitch = be.selfDestructTicks <= 200 ? 1.6F : 1.0F;
                sl.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.MASTER, 2.2F, pitch);
                sl.playSound(null, pos, SoundEvents.WARDEN_HEARTBEAT, SoundSource.MASTER, 2.0F, pitch);

                int secsLeft = Math.max(1, be.selfDestructTicks / 20);
                for (ServerPlayer p : sl.players()) {
                    if (p.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) <= 45 * 45) {
                        p.sendOverlayMessage(Component.literal("¡DETONACIÓN DEL VOLCÁN EN " + secsLeft + "s!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                    }
                }
            }

            if (be.selfDestructTicks <= 0) {
                be.detonateAndEraseVolcano(sl);
            }
        }
    }

    private void finishUnlock(ServerLevel level) {
        this.unlocked = true;
        strikeAround(level, 8);
        level.playSound(null, worldPosition, AdminGrimbralMod.SOUND_DROP_OPEN, SoundSource.MASTER, 2.5F, 0.8F);
        shakeNearby(level, 2.2F, 35);

        if (tier == DropLootConfig.Tier.CURSED) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) <= 30 * 30) {
                    p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 180, 0));
                }
            }
        }
        setChanged();
    }

    public boolean isPreparing() { return preparing; }
    public boolean isUnlocked() { return unlocked; }
    public int getRemainingTicks() { return Math.max(0, totalTicks - ticksElapsed); }

    @Override
    protected Component getDefaultName() {
        String label = switch (tier) {
            case COMMON -> "COMÚN";
            case EPIC -> "ÉPICO";
            case CURSED -> "MALDITO";
        };
        return Component.literal("Suministro Grimbral [" + label + "]");
    }

    @Override
    protected NonNullList<ItemStack> getItems() { return items; }

    @Override
    protected void setItems(NonNullList<ItemStack> items) { this.items = items; }

    @Override
    protected AbstractContainerMenu createMenu(int syncId, Inventory playerInventory) {
        return new ChestMenu(MenuType.GENERIC_9x3, syncId, playerInventory, this, 3) {
            @Override
            public void removed(Player player) {
                super.removed(player);
                GrimbralDropBlockEntity.this.onMenuClosed();
            }
        };
    }

    @Override
    public int getContainerSize() { return 27; }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("ticksElapsed", ticksElapsed);
        output.putInt("totalTicks", totalTicks);
        output.putBoolean("preparing", preparing);
        output.putBoolean("unlocked", unlocked);
        output.putBoolean("selfDestructArmed", selfDestructArmed);
        output.putInt("selfDestructTicks", selfDestructTicks);
        output.putString("tier", tier.name());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(27, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        ticksElapsed = input.getIntOr("ticksElapsed", 0);
        totalTicks = input.getIntOr("totalTicks", 240);
        preparing = input.getBooleanOr("preparing", false);
        unlocked = input.getBooleanOr("unlocked", false);
        selfDestructArmed = input.getBooleanOr("selfDestructArmed", false);
        selfDestructTicks = input.getIntOr("selfDestructTicks", 1200);
        try { tier = DropLootConfig.Tier.valueOf(input.getStringOr("tier", "COMMON")); } catch (Exception ignored) {}
    }
}