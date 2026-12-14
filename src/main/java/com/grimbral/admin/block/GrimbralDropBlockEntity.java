package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.config.DropLootConfig;
import com.grimbral.admin.network.GrimbralNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
    private int ticksElapsed = 0;
    private int totalTicks = 240;
    private boolean preparing = true;
    private boolean unlocked = false;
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
        this.ticksElapsed = 0;
        setChanged();
    }

    public void onMenuClosed() {
        if (this.preparing && level instanceof ServerLevel sl) {
            startSequence(sl);
        }
    }

    public void startSequence(ServerLevel level) {
        this.preparing = false;
        this.totalTicks = DropLootConfig.getSequenceTicks();
        this.ticksElapsed = 0;
        this.unlocked = false;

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
                .append(Component.literal("Un cráter volcánico ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(tierLabel).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                .append(Component.literal(" ha emergido en ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(worldPosition.getX() + ", " + worldPosition.getY() + ", " + worldPosition.getZ()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));

        level.getServer().getPlayerList().broadcastSystemMessage(announcement, false);
        level.playSound(null, worldPosition, AdminGrimbralMod.SOUND_DROP_RUMBLE, SoundSource.MASTER, 2.5F, 0.85F);

        buildVolcanoCrater(level);
        strikeAround(level, 4);
        shakeNearby(level, 1.5F, totalTicks);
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

    private void buildVolcanoCrater(ServerLevel level) {
        RandomSource rand = level.getRandom();
        int radius = 11;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > radius) continue;

                // Pedestal seguro para el cofre (radio <= 1.5)
                if (dist <= 1.5) {
                    if (dx != 0 || dz != 0) {
                        level.setBlockAndUpdate(worldPosition.offset(dx, 0, dz), Blocks.AIR.defaultBlockState());
                    }
                    level.setBlockAndUpdate(worldPosition.offset(dx, -1, dz), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                    level.setBlockAndUpdate(worldPosition.offset(dx, -2, dz), Blocks.OBSIDIAN.defaultBlockState());
                    continue;
                }

                // Foso de lava protegiendo el cofre (radio 1.5 a 4.2)
                if (dist <= 4.2) {
                    for (int y = 0; y <= 5; y++) {
                        level.setBlockAndUpdate(worldPosition.offset(dx, y, dz), Blocks.AIR.defaultBlockState());
                    }
                    level.setBlockAndUpdate(worldPosition.offset(dx, -1, dz), Blocks.LAVA.defaultBlockState());
                    level.setBlockAndUpdate(worldPosition.offset(dx, -2, dz), Blocks.MAGMA_BLOCK.defaultBlockState());
                    continue;
                }

                // Cono volcánico elevado alrededor (radio 4.2 a 11)
                double norm = (dist - 4.2) / (radius - 4.2);
                int rimHeight = (int) Math.round(Math.sin(norm * Math.PI) * 5.0) + rand.nextInt(2);

                for (int y = -2; y <= rimHeight; y++) {
                    BlockPos p = worldPosition.offset(dx, y, dz);
                    if (y == rimHeight && rand.nextFloat() < 0.14F && dist < 8.5) {
                        level.setBlockAndUpdate(p, Blocks.LAVA.defaultBlockState());
                    } else {
                        int r = rand.nextInt(5);
                        BlockState volBlock = switch (r) {
                            case 0 -> Blocks.BLACKSTONE.defaultBlockState();
                            case 1 -> Blocks.MAGMA_BLOCK.defaultBlockState();
                            case 2 -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
                            case 3 -> Blocks.BASALT.defaultBlockState();
                            default -> Blocks.NETHERRACK.defaultBlockState();
                        };
                        level.setBlockAndUpdate(p, volBlock);
                    }
                }

                // Limpiar encima del borde y poner fuego/telarañas esporádicas
                for (int y = rimHeight + 1; y <= rimHeight + 6; y++) {
                    level.setBlockAndUpdate(worldPosition.offset(dx, y, dz), Blocks.AIR.defaultBlockState());
                }
                BlockPos topAbove = worldPosition.offset(dx, rimHeight + 1, dz);
                BlockState belowTop = level.getBlockState(worldPosition.offset(dx, rimHeight, dz));
                if (!belowTop.is(Blocks.LAVA) && rand.nextFloat() < 0.18F) {
                    level.setBlockAndUpdate(topAbove, Blocks.FIRE.defaultBlockState());
                }
            }
        }
    }

    private void strikeAround(ServerLevel level, int count) {
        RandomSource rand = level.getRandom();
        for (int i = 0; i < count; i++) {
            double angle = rand.nextDouble() * Math.PI * 2;
            double dist = 3.0 + rand.nextDouble() * 8.0;
            double lx = worldPosition.getX() + 0.5 + Math.cos(angle) * dist;
            double lz = worldPosition.getZ() + 0.5 + Math.sin(angle) * dist;
            LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
            if (bolt != null) {
                bolt.setVisualOnly(true);
                bolt.snapTo(lx, worldPosition.getY() + 1.0, lz);
                level.addFreshEntity(bolt);
            }
        }
    }

    private void shakeNearby(ServerLevel level, float intensity, int durationTicks) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) <= 56 * 56) {
                GrimbralNetworking.sendShake(p, intensity, durationTicks);
            }
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, GrimbralDropBlockEntity be) {
        if (!(level instanceof ServerLevel sl) || be.preparing || be.unlocked) return;

        be.ticksElapsed++;
        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 5, 2.5, 1.2, 2.5, 0.04);
        sl.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 4, 3.0, 0.5, 3.0, 0.05);

        if (be.ticksElapsed % 25 == 0) {
            be.strikeAround(sl, 2);
        }

        if (be.ticksElapsed == be.totalTicks / 2) {
            sl.playSound(null, pos, AdminGrimbralMod.SOUND_DROP_SCREAM, SoundSource.MASTER, 2.2F, 0.9F);
        }

        if (be.ticksElapsed >= be.totalTicks) {
            be.finishUnlock(sl);
        }
    }

    private void finishUnlock(ServerLevel level) {
        this.unlocked = true;
        strikeAround(level, 6);

        level.playSound(null, worldPosition, AdminGrimbralMod.SOUND_DROP_OPEN, SoundSource.MASTER, 2.5F, 0.8F);
        shakeNearby(level, 2.2F, 35);

        if (tier == DropLootConfig.Tier.CURSED) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) <= 24 * 24) {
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
        return new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x3, syncId, playerInventory, this, 3) {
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
        try { tier = DropLootConfig.Tier.valueOf(input.getStringOr("tier", "COMMON")); } catch (Exception ignored) {}
    }
}