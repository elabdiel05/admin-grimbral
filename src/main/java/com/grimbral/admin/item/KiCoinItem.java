package com.grimbral.admin.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

public class KiCoinItem extends Item {
    private final int value;
    private final ChatFormatting accentColor;

    public KiCoinItem(Properties properties, int value, ChatFormatting accentColor) {
        super(properties);
        this.value = value;
        this.accentColor = accentColor;
    }

    public int getValue() {
        return value;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Valor: " + value + " KI").withStyle(accentColor, ChatFormatting.BOLD));
        tooltip.accept(Component.literal("Moneda oficial del abismo Grimbral").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}