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
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;

public class GrimbralDropBlockEntity extends RandomizableContainerBlockEntity {
    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
    private int ticksElapsed = 0;
    private int totalTicks = 240;
    private boolean unlocked = false;
    private DropLootConfig.Tier tier = DropLootConfig.Tier.COMMON;

    public GrimbralDropBlockEntity(BlockPos pos, BlockState state) {
        super(AdminGrimbralMod.DROP_BLOCK_ENTITY, pos, state);
        if (state.getBlock() instanceof GrimbralDropBlock dropBlock) {
            this.tier = dropBlock.getTier();
        }
    }

    public void startSequence(ServerLevel level, DropLootConfig.Tier tier) {
        this.tier = tier;
        this.totalTicks = DropLootConfig.getSequenceTicks();
        this.ticksElapsed = 0;
        this.unlocked = false;

        String tierLabel = switch (tier) {
            case COMMON -> "COMÚN";
            case EPIC -> "ÉPICO";
            case CURSED -> "MALDITO";
        };

        Component announcement = Component.literal("")
                .append(Component.literal("[GRIMBRAL DROP] ").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD))
                .append(Component.literal("Un suministro ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(tierLabel).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                .append(Component.literal(" ha caído en ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(worldPosition.getX() + ", " + worldPosition.getY() + ", " + worldPosition.getZ()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));

        level.getServer().getPlayerList().broadcastSystemMessage(announcement, false);
        level.playSound(null, worldPosition, AdminGrimbralMod.SOUND_DROP_RUMBLE, SoundSource.MASTER, 2.5F, 0.85F);

        corruptTerrain(level);
        shakeNearby(level, 1.35F, totalTicks);
        setChanged();
    }

    private void corruptTerrain(ServerLevel level) {
        RandomSource rand = level.getRandom();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx == 0 && dz == 0) continue;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > 4.2) continue;

                BlockPos ground = worldPosition.offset(dx, -1, dz);
                BlockState gState = level.getBlockState(ground);
                if (!gState.isAir() && gState.getDestroySpeed(level, ground) >= 0) {
                    int roll = rand.nextInt(4);
                    BlockState corrupt = switch (roll) {
                        case 0 -> Blocks.SCULK.defaultBlockState();
                        case 1 -> Blocks.BLACKSTONE.defaultBlockState();
                        case 2 -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
                        default -> Blocks.SOUL_SOIL.defaultBlockState();
                    };
                    level.setBlockAndUpdate(ground, corrupt);
                }

                BlockPos above = worldPosition.offset(dx, 0, dz);
                if (level.getBlockState(above).isAir() && rand.nextFloat() < 0.35F) {
                    level.setBlockAndUpdate(above, Blocks.COBWEB.defaultBlockState());
                }
            }
        }
    }

    private void shakeNearby(ServerLevel level, float intensity, int durationTicks) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) <= 48 * 48) {
                GrimbralNetworking.sendShake(p, intensity, durationTicks);
            }
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, GrimbralDropBlockEntity be) {
        if (!(level instanceof ServerLevel sl) || be.unlocked) return;

        be.ticksElapsed++;
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 6, 1.8, 0.8, 1.8, 0.02);
        sl.sendParticles(ParticleTypes.SCULK_SOUL, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 3, 0.6, 0.5, 0.6, 0.03);

        if (be.ticksElapsed == be.totalTicks / 2) {
            sl.playSound(null, pos, AdminGrimbralMod.SOUND_DROP_SCREAM, SoundSource.MASTER, 2.2F, 0.9F);
        }

        if (be.ticksElapsed >= be.totalTicks) {
            be.finishUnlock(sl);
        }
    }

    private void finishUnlock(ServerLevel level) {
        this.unlocked = true;
        List<ItemStack> loot = DropLootConfig.buildLoot(tier);
        for (int i = 0; i < Math.min(loot.size(), items.size()); i++) {
            items.set(i, loot.get(i));
        }

        LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.setVisualOnly(true);
            bolt.snapTo(worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5);
            level.addFreshEntity(bolt);
        }

        level.playSound(null, worldPosition, AdminGrimbralMod.SOUND_DROP_OPEN, SoundSource.MASTER, 2.5F, 0.8F);
        shakeNearby(level, 2.0F, 30);

        if (tier == DropLootConfig.Tier.CURSED) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()) <= 20 * 20) {
                    p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0));
                }
            }
        }
        setChanged();
    }

    public boolean isUnlocked() { return unlocked; }
    public int getRemainingTicks() { return Math.max(0, totalTicks - ticksElapsed); }

    @Override
    protected Component getDefaultName() {
        return Component.literal("Suministro Grimbral [" + tier.name() + "]");
    }

    @Override
    protected NonNullList<ItemStack> getItems() { return items; }

    @Override
    protected void setItems(NonNullList<ItemStack> items) { this.items = items; }

    @Override
    protected AbstractContainerMenu createMenu(int syncId, Inventory playerInventory) {
        return ChestMenu.threeRows(syncId, playerInventory, this);
    }

    @Override
    public int getContainerSize() { return 27; }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("ticksElapsed", ticksElapsed);
        output.putInt("totalTicks", totalTicks);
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
        unlocked = input.getBooleanOr("unlocked", false);
        try { tier = DropLootConfig.Tier.valueOf(input.getStringOr("tier", "COMMON")); } catch (Exception ignored) {}
    }
}