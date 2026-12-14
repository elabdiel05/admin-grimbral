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

public class MasterKeyItem extends Item {
    public MasterKeyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide() || !(level instanceof ServerLevel sl)) return InteractionResult.CONSUME;
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        BlockPos pos = context.getClickedPos();
        GrimbralServerState state = GrimbralServerState.get(sl.getServer());
        String key = level.dimension().identifier() + "@" + pos.asLong();

        if (player.isShiftKeyDown() && state.isLocked(key)) {
            state.unlock(key);
            level.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.0F, 1.3F);
            player.sendOverlayMessage(Component.literal("Cerradura retirada definitivamente.").withStyle(ChatFormatting.GOLD));
            return InteractionResult.SUCCESS;
        }

        if (level.getBlockEntity(pos) instanceof BaseContainerBlockEntity container) {
            player.openMenu(container);
            level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0F, 0.9F);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Clic derecho: Abre cualquier cofre cerrado con llave").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.literal("Shift + Clic derecho: Quita el candado").withStyle(ChatFormatting.DARK_GRAY));
    }
}