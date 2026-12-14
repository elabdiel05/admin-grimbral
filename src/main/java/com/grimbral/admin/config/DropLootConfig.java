package com.grimbral.admin.config;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public class DropLootConfig {
    public enum Tier {
        COMMON, EPIC, CURSED
    }

    private static int sequenceSeconds = 12;

    public static void setSequenceSeconds(int seconds) {
        sequenceSeconds = Math.max(3, seconds);
    }

    public static int getSequenceTicks() {
        return sequenceSeconds * 20;
    }

    public static List<ItemStack> buildLoot(Tier tier) {
        List<ItemStack> list = new ArrayList<>();
        switch (tier) {
            case COMMON -> {
                list.add(new ItemStack(Items.GOLDEN_APPLE, 4));
                list.add(new ItemStack(Items.IRON_BLOCK, 6));
                list.add(new ItemStack(Items.ENDER_PEARL, 8));
                list.add(new ItemStack(Items.EXPERIENCE_BOTTLE, 32));
            }
            case EPIC -> {
                list.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2));
                list.add(new ItemStack(Items.DIAMOND_BLOCK, 4));
                list.add(new ItemStack(Items.TOTEM_OF_UNDYING, 1));
                list.add(new ItemStack(Items.NETHERITE_INGOT, 2));
            }
            case CURSED -> {
                list.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 4));
                list.add(new ItemStack(Items.NETHERITE_BLOCK, 2));
                list.add(new ItemStack(Items.TOTEM_OF_UNDYING, 2));
                list.add(new ItemStack(Items.ECHO_SHARD, 12));
            }
        }
        return list;
    }
}