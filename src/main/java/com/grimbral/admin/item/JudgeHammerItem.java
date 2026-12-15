package com.grimbral.admin.item;

import com.grimbral.admin.area.AreaManager;
import com.grimbral.admin.auction.AuctionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;

import java.util.function.Consumer;

public class JudgeHammerItem extends Item {
    public JudgeHammerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!context.getLevel().isClientSide()
                && context.getLevel() instanceof ServerLevel sl
                && context.getPlayer() instanceof ServerPlayer sp
                && AreaManager.isAdmin(sp)) {
            if (AuctionManager.handleJudgeHammerClick(sp, sl, context.getClickedPos())) {
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("1er clic en Exhibidor: Inicia subasta").withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.literal("2do clic en Exhibidor: Cierra y vende").withStyle(ChatFormatting.GREEN));
        tooltip.accept(Component.literal("Mínimo actual: " + AuctionManager.getMinimumBid() + " KI").withStyle(ChatFormatting.AQUA));
    }
}