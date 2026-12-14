package com.grimbral.admin.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.grimbral.admin.AdminGrimbralMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class DropLootConfig {
    public enum Tier { COMMON, EPIC, CURSED }

    public static class LootEntry {
        public String item;
        public int count;
        public LootEntry(String item, int count) { this.item = item; this.count = count; }
    }

    public static class ConfigData {
        public int sequenceSeconds = 12;
        public Map<String, List<LootEntry>> tiers = new LinkedHashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("admin_grimbral_drops.json");
    private static ConfigData data = new ConfigData();

    public static void load() {
        if (Files.exists(CONFIG_PATH)) {
            try {
                data = GSON.fromJson(Files.readString(CONFIG_PATH), ConfigData.class);
                if (data != null && data.tiers != null) return;
            } catch (Exception e) {
                AdminGrimbralMod.LOGGER.error("Error leyendo admin_grimbral_drops.json, regenerando...", e);
            }
        }
        data = new ConfigData();
        data.tiers.put("COMMON", List.of(
                new LootEntry("minecraft:golden_apple", 4),
                new LootEntry("minecraft:iron_block", 6),
                new LootEntry("minecraft:ender_pearl", 8),
                new LootEntry("minecraft:experience_bottle", 32)
        ));
        data.tiers.put("EPIC", List.of(
                new LootEntry("minecraft:enchanted_golden_apple", 2),
                new LootEntry("minecraft:diamond_block", 4),
                new LootEntry("minecraft:totem_of_undying", 1),
                new LootEntry("minecraft:netherite_ingot", 2)
        ));
        data.tiers.put("CURSED", List.of(
                new LootEntry("minecraft:enchanted_golden_apple", 4),
                new LootEntry("minecraft:netherite_block", 2),
                new LootEntry("minecraft:totem_of_undying", 2),
                new LootEntry("minecraft:echo_shard", 12)
        ));
        save();
    }

    public static void save() {
        try {
            Files.writeString(CONFIG_PATH, GSON.toJson(data));
        } catch (IOException e) {
            AdminGrimbralMod.LOGGER.error("No se pudo guardar admin_grimbral_drops.json", e);
        }
    }

    public static int getSequenceTicks() {
        return Math.max(3, data.sequenceSeconds) * 20;
    }

    public static void setTierLoot(Tier tier, List<ItemStack> stacks) {
        List<LootEntry> entries = new ArrayList<>();
        for (ItemStack s : stacks) {
            if (!s.isEmpty()) {
                entries.add(new LootEntry(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount()));
            }
        }
        data.tiers.put(tier.name(), entries);
        save();
    }

    public static List<ItemStack> buildLoot(Tier tier) {
        List<ItemStack> out = new ArrayList<>();
        List<LootEntry> list = data.tiers.getOrDefault(tier.name(), List.of());
        for (LootEntry e : list) {
            ResourceLocation rl = ResourceLocation.tryParse(e.item);
            if (rl != null) {
                Item item = BuiltInRegistries.ITEM.getValue(rl);
                if (item != Items.AIR) {
                    out.add(new ItemStack(item, Math.max(1, e.count)));
                }
            }
        }
        return out;
    }
}