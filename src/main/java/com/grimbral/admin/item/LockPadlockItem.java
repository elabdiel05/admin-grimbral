package com.grimbral.admin.item;

import com.grimbral.admin.state.GrimbralServerState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;

import java.util.function.Consumer;

public class LockPadlockItem extends Item {
    public LockPadlockItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide() || !(level instanceof ServerLevel sl)) return InteractionResult.CONSUME;
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        if (level.getBlockEntity(pos) instanceof BaseContainerBlockEntity) {
            GrimbralServerState state = GrimbralServerState.get(sl.getServer());
            String key = level.dimension().identifier() + "@" + pos.asLong();
            if (!state.isLocked(key)) {
                state.lock(key);
                if (player != null && !player.getAbilities().instabuild) {
                    context.getItemInHand().shrink(1);
                }
                level.playSound(null, pos, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 0.7F);
                if (player != null) {
                    player.sendOverlayMessage(Component.literal("Cofre sellado con Candado Sombrío.").withStyle(ChatFormatting.DARK_RED));
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Clic derecho en un cofre: Lo sella con llave").withStyle(ChatFormatting.GRAY));
    }
}