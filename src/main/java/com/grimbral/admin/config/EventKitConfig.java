package com.grimbral.admin.config;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

public class EventKitConfig {
    public record KitData(
            ItemStack head,
            ItemStack chest,
            ItemStack legs,
            ItemStack feet,
            ItemStack offhand,
            List<ItemStack> inventory
    ) {
        public void applyTo(ServerPlayer player) {
            player.getInventory().clearContent();
            player.setItemSlot(EquipmentSlot.HEAD, head.copy());
            player.setItemSlot(EquipmentSlot.CHEST, chest.copy());
            player.setItemSlot(EquipmentSlot.LEGS, legs.copy());
            player.setItemSlot(EquipmentSlot.FEET, feet.copy());
            player.setItemSlot(EquipmentSlot.OFFHAND, offhand.copy());
            for (ItemStack item : inventory) {
                if (!item.isEmpty()) {
                    player.getInventory().add(item.copy());
                }
            }
            player.containerMenu.broadcastChanges();
        }
    }

    private static final Map<String, KitData> KITS = new LinkedHashMap<>();

    static {
        registerDefaults();
    }

    private static void registerDefaults() {
        KITS.put("asesino", new KitData(
                new ItemStack(Items.NETHERITE_HELMET),
                new ItemStack(Items.ELYTRA),
                new ItemStack(Items.NETHERITE_LEGGINGS),
                new ItemStack(Items.NETHERITE_BOOTS),
                new ItemStack(Items.TOTEM_OF_UNDYING),
                List.of(
                        new ItemStack(Items.NETHERITE_SWORD),
                        new ItemStack(Items.FIREWORK_ROCKET, 32),
                        new ItemStack(Items.GOLDEN_APPLE, 12),
                        new ItemStack(Items.ENDER_PEARL, 16),
                        new ItemStack(Items.COOKED_BEEF, 32)
                )
        ));

        KITS.put("tanque", new KitData(
                new ItemStack(Items.NETHERITE_HELMET),
                new ItemStack(Items.NETHERITE_CHESTPLATE),
                new ItemStack(Items.NETHERITE_LEGGINGS),
                new ItemStack(Items.NETHERITE_BOOTS),
                new ItemStack(Items.SHIELD),
                List.of(
                        new ItemStack(Items.NETHERITE_AXE),
                        new ItemStack(Items.NETHERITE_SWORD),
                        new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2),
                        new ItemStack(Items.GOLDEN_APPLE, 16),
                        new ItemStack(Items.TOTEM_OF_UNDYING, 2),
                        new ItemStack(Items.COOKED_BEEF, 32)
                )
        ));

        KITS.put("arquero", new KitData(
                new ItemStack(Items.DIAMOND_HELMET),
                new ItemStack(Items.DIAMOND_CHESTPLATE),
                new ItemStack(Items.DIAMOND_LEGGINGS),
                new ItemStack(Items.DIAMOND_BOOTS),
                new ItemStack(Items.TOTEM_OF_UNDYING),
                List.of(
                        new ItemStack(Items.BOW),
                        new ItemStack(Items.CROSSBOW),
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.ARROW, 64),
                        new ItemStack(Items.ARROW, 64),
                        new ItemStack(Items.GOLDEN_APPLE, 10),
                        new ItemStack(Items.ENDER_PEARL, 8),
                        new ItemStack(Items.COOKED_BEEF, 32)
                )
        ));

        KITS.put("titan", new KitData(
                new ItemStack(Items.NETHERITE_HELMET),
                new ItemStack(Items.NETHERITE_CHESTPLATE),
                new ItemStack(Items.NETHERITE_LEGGINGS),
                new ItemStack(Items.NETHERITE_BOOTS),
                new ItemStack(Items.TOTEM_OF_UNDYING),
                List.of(
                        new ItemStack(Items.NETHERITE_SWORD),
                        new ItemStack(Items.MACE),
                        new ItemStack(Items.WIND_CHARGE, 32),
                        new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 3),
                        new ItemStack(Items.GOLDEN_APPLE, 20),
                        new ItemStack(Items.ENDER_PEARL, 16),
                        new ItemStack(Items.COOKED_BEEF, 64)
                )
        ));
    }

    public static void saveFromPlayer(String name, ServerPlayer source) {
        List<ItemStack> invCopy = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            ItemStack s = source.getInventory().getItem(i);
            if (!s.isEmpty()) invCopy.add(s.copy());
        }
        KITS.put(name.toLowerCase(Locale.ROOT), new KitData(
                source.getItemBySlot(EquipmentSlot.HEAD).copy(),
                source.getItemBySlot(EquipmentSlot.CHEST).copy(),
                source.getItemBySlot(EquipmentSlot.LEGS).copy(),
                source.getItemBySlot(EquipmentSlot.FEET).copy(),
                source.getItemBySlot(EquipmentSlot.OFFHAND).copy(),
                invCopy
        ));
    }

    public static KitData getKit(String name) {
        return KITS.get(name.toLowerCase(Locale.ROOT));
    }

    public static Set<String> getKitNames() {
        return Collections.unmodifiableSet(KITS.keySet());
    }
}