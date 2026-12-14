package com.grimbral.admin.item;

import com.grimbral.admin.menu.PlayerSelectorMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class TpCompassItem extends Item {
    public TpCompassItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            sp.openMenu(new SimpleMenuProvider(
                    (syncId, inv, p) -> new PlayerSelectorMenu(syncId, inv, sp),
                    Component.literal("Jugadores Conectados").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)
            ));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Clic derecho: Abre menú con cabezas de jugadores").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.accept(Component.literal("Permite ir hacia ellos o invocarlos").withStyle(ChatFormatting.GRAY));
    }
}