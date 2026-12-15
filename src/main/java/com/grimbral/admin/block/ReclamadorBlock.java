package com.grimbral.admin.block;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.mission.MissionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class ReclamadorBlock extends Block {
    public ReclamadorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        BlockPos top = pos.above();
        if (level.getBlockState(top).isAir()) {
            level.setBlockAndUpdate(top, this.defaultBlockState());
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            if (stack.is(AdminGrimbralMod.KI_MISSION)) {
                MissionManager mm = MissionManager.get(sp.level().getServer());
                NonNullList<ItemStack> rewards = mm.getClaimed(sp.getUUID());
                boolean hasItem = false;
                for (ItemStack r : rewards) {
                    if (!r.isEmpty()) {
                        hasItem = true;
                        break;
                    }
                }

                if (hasItem) {
                    stack.shrink(1);
                    SimpleContainer c = new SimpleContainer(27);
                    for (int i = 0; i < 27; i++) c.setItem(i, rewards.get(i).copy());

                    sp.openMenu(new SimpleMenuProvider(
                            (syncId, inv, pe) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, c, 3) {
                                @Override
                                public void removed(Player closingPlayer) {
                                    super.removed(closingPlayer);
                                    if (closingPlayer instanceof ServerPlayer csp) {
                                        NonNullList<ItemStack> rem = NonNullList.withSize(27, ItemStack.EMPTY);
                                        for (int i = 0; i < 27; i++) rem.set(i, c.getItem(i).copy());
                                        MissionManager.get(csp.level().getServer()).setClaimed(csp.getUUID(), rem);
                                    }
                                }
                            },
                            Component.literal("RECOMPENSA DE MISIÓN")
                    ));
                    level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0F, 1.1F);
                } else {
                    sp.sendSystemMessage(Component.literal("No tienes recompensas pendientes de reclamar.").withStyle(ChatFormatting.YELLOW));
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }
}