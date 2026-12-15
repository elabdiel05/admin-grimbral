package com.grimbral.admin.item;

import com.grimbral.admin.area.AreaManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

public class AreaWandItem extends Item {
    public AreaWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public boolean canDestroyBlock(ItemStack stack, BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.LivingEntity miner) {
        if (!level.isClientSide() && miner instanceof ServerPlayer sp && AreaManager.isAdmin(sp)) {
            AreaManager.setPos1(sp, pos);
        }
        return false;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!context.getLevel().isClientSide() && context.getPlayer() instanceof ServerPlayer sp && AreaManager.isAdmin(sp)) {
            AreaManager.setPos2(sp, context.getClickedPos());
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Clic Izq. bloque: Punto 1").withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.literal("Clic Der. bloque: Punto 2").withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.literal("Luego usa /evento area iniciar").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}