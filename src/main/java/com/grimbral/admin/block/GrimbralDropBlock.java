package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.config.DropLootConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class GrimbralDropBlock extends Block implements EntityBlock {
    private final DropLootConfig.Tier tier;

    public GrimbralDropBlock(Properties properties, DropLootConfig.Tier tier) {
        super(properties);
        this.tier = tier;
    }

    public DropLootConfig.Tier getTier() {
        return tier;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GrimbralDropBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof GrimbralDropBlockEntity be) {
            be.startSequence(sl, tier);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof GrimbralDropBlockEntity be) {
            if (!be.isUnlocked()) {
                int secs = Math.max(1, be.getRemainingTicks() / 20);
                player.sendOverlayMessage(Component.literal("El sello oscuro aún no cede... (" + secs + "s)").withStyle(ChatFormatting.DARK_RED));
                return InteractionResult.SUCCESS;
            }
            player.openMenu(be);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.CONSUME;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == AdminGrimbralMod.DROP_BLOCK_ENTITY
                ? (lvl, p, st, be) -> GrimbralDropBlockEntity.tick(lvl, p, st, (GrimbralDropBlockEntity) be)
                : null;
    }
}