package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.area.AreaManager;
import com.grimbral.admin.auction.AuctionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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

public class ExhibidorBlock extends Block implements EntityBlock {
    public ExhibidorBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ExhibidorBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.is(AdminGrimbralMod.JUDGE_HAMMER)) {
            return InteractionResult.PASS; // Lo maneja JudgeHammerItem
        }
        return handleInteract(level, pos, player, hand);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        return handleInteract(level, pos, player, InteractionHand.MAIN_HAND);
    }

    private InteractionResult handleInteract(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.SUCCESS;
        }
        if (!AreaManager.isAdmin(sp)) {
            sp.sendOverlayMessage(Component.literal("Solo un administrador puede manipular el Exhibidor.").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        if (AuctionManager.isActive()) {
            sp.sendOverlayMessage(Component.literal("Cierra la subasta actual con el Martillo antes de cambiar el objeto.").withStyle(ChatFormatting.YELLOW));
            return InteractionResult.FAIL;
        }
        if (level.getBlockEntity(pos) instanceof ExhibidorBlockEntity be) {
            ItemStack current = be.getDisplayedItem();
            ItemStack inHand = sp.getItemInHand(hand);

            if (!current.isEmpty()) {
                if (!sp.getInventory().add(current.copy())) {
                    sp.drop(current.copy(), false);
                }
                be.setDisplayedItem(ItemStack.EMPTY);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
            }

            if (!inHand.isEmpty()) {
                ItemStack toDisplay = inHand.copy();
                if (!sp.isCreative()) {
                    inHand.setCount(0);
                }
                be.setDisplayedItem(toDisplay);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.1F);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof ExhibidorBlockEntity be) {
            if (!be.getDisplayedItem().isEmpty() && !player.isCreative()) {
                Block.popResource(level, pos, be.getDisplayedItem().copy());
            }
            be.removeDisplayEntity(sl);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == AdminGrimbralMod.EXHIBIDOR_BLOCK_ENTITY
                ? (lvl, p, st, be) -> ExhibidorBlockEntity.tick(lvl, p, st, (ExhibidorBlockEntity) be)
                : null;
    }
}