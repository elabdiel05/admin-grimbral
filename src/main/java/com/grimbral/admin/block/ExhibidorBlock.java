package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.auction.AuctionManager;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class ExhibidorBlock extends BaseEntityBlock {
    public ExhibidorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(ExhibidorBlock::new);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ExhibidorBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof ExhibidorBlockEntity be)) return InteractionResult.PASS;

        // 1. Martillo de Juez en Creativo -> Inicia o cierra subasta
        if (stack.is(AdminGrimbralMod.JUDGE_HAMMER) && sp.isCreative()) {
            AuctionManager.handleJudgeHammerClick(sp, (ServerLevel) level, pos);
            return InteractionResult.SUCCESS;
        }

        // 2. Shift + Clic derecho en Creativo -> Coloca o retira objeto (si no hay subasta activa)
        if (sp.isShiftKeyDown() && sp.isCreative()) {
            if (AuctionManager.isActive()) {
                sp.sendOverlayMessage(Component.literal("Cierra la subasta antes de retirar el objeto.").withStyle(ChatFormatting.RED));
                return InteractionResult.SUCCESS;
            }
            ItemStack current = be.getDisplayedItem();
            if (current.isEmpty() && !stack.isEmpty()) {
                ItemStack toDisplay = stack.copyWithCount(1);
                stack.shrink(1);
                be.setDisplayedItem(toDisplay);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.1F);
            } else if (!current.isEmpty()) {
                sp.getInventory().add(current.copy());
                be.setDisplayedItem(ItemStack.EMPTY);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 0.9F);
            }
            return InteractionResult.SUCCESS;
        }

        // 3. Clic derecho normal (sin Martillo) -> Vista previa de solo lectura si es Shulker o Saco
        ItemStack displayed = be.getDisplayedItem();
        if (!displayed.isEmpty()) {
            boolean isShulker = displayed.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock;
            boolean isBundle = displayed.getItem() instanceof BundleItem;
            if (isShulker || isBundle) {
                openReadOnlyPreview(sp, displayed, isShulker);
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    private void openReadOnlyPreview(ServerPlayer player, ItemStack containerItem, boolean isShulker) {
        SimpleContainer preview = new SimpleContainer(27);
        if (isShulker) {
            ItemContainerContents contents = containerItem.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
            int idx = 0;
            for (ItemStackTemplate tmpl : contents.nonEmptyItems()) {
                if (idx >= 27) break;
                preview.setItem(idx++, tmpl.create());
            }
        } else {
            BundleContents contents = containerItem.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
            int idx = 0;
            for (ItemStackTemplate tmpl : contents.items()) {
                if (idx >= 27) break;
                preview.setItem(idx++, tmpl.create());
            }
        }

        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, preview, 3) {
                    @Override
                    public void clicked(int slotId, int button, ContainerInput inputType, Player clicker) {
                    }

                    @Override
                    public ItemStack quickMoveStack(Player clicker, int index) {
                        return ItemStack.EMPTY;
                    }
                },
                Component.literal("Inspección: ").append(containerItem.getHoverName())
        ));
    }
}