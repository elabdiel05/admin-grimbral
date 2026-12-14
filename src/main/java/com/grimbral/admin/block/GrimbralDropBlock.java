package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.config.DropLootConfig;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class GrimbralDropBlock extends BaseEntityBlock {
    public static final MapCodec<GrimbralDropBlock> CODEC = simpleCodec(p -> new GrimbralDropBlock(p, DropLootConfig.Tier.COMMON));
    private final DropLootConfig.Tier tier;

    public GrimbralDropBlock(Properties properties, DropLootConfig.Tier tier) {
        super(properties);
        this.tier = tier;
    }

    public DropLootConfig.Tier getTier() {
        return tier;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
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
        return level.isClientSide() ? null : createTickerHelper(type, AdminGrimbralMod.DROP_BLOCK_ENTITY, GrimbralDropBlockEntity::tick);
    }
}