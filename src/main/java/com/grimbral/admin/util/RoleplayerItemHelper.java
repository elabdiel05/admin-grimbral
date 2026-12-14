package com.grimbral.admin.util;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

public class RoleplayerItemHelper {
    public static final String LOCKED_KEY = "grimbral_roleplayer_locked";

    public static ItemStack makeRoleplayerLocked(ItemStack stack) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(LOCKED_KEY, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Objeto de Roleplayer (No dropeable)").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC)
        )));
        return stack;
    }

    public static boolean isRoleplayerLocked(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        return data.copyTag().getBooleanOr(LOCKED_KEY, false);
    }
}