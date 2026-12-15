package com.grimbral.admin.bank;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class BankState {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("admin_grimbral_bank.json");
    private static BankState INSTANCE;

    public Map<String, Long> goldBalance = new HashMap<>();
    public Map<String, Long> purpleBalance = new HashMap<>();
    public Map<String, Long> blackBalance = new HashMap<>();
    public Map<String, Long> casinoBalance = new HashMap<>();

    public static synchronized BankState get(MinecraftServer server) {
        if (INSTANCE == null) {
            INSTANCE = load();
        }
        return INSTANCE;
    }

    private static BankState load() {
        try {
            if (Files.exists(FILE)) {
                BankState loaded = GSON.fromJson(Files.readString(FILE), BankState.class);
                if (loaded != null) {
                    if (loaded.goldBalance == null) loaded.goldBalance = new HashMap<>();
                    if (loaded.purpleBalance == null) loaded.purpleBalance = new HashMap<>();
                    if (loaded.blackBalance == null) loaded.blackBalance = new HashMap<>();
                    if (loaded.casinoBalance == null) loaded.casinoBalance = new HashMap<>();
                    return loaded;
                }
            }
        } catch (Exception ignored) {}
        return new BankState();
    }

    public synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (Exception ignored) {}
    }

    public long getBalance(UUID player, String type) {
        String key = player.toString();
        return switch (type) {
            case "gold" -> goldBalance.getOrDefault(key, 0L);
            case "purple" -> purpleBalance.getOrDefault(key, 0L);
            case "black" -> blackBalance.getOrDefault(key, 0L);
            case "casino" -> casinoBalance.getOrDefault(key, 0L);
            default -> 0L;
        };
    }

    public void setBalance(UUID player, String type, long amount) {
        String key = player.toString();
        long val = Math.max(0L, amount);
        switch (type) {
            case "gold" -> goldBalance.put(key, val);
            case "purple" -> purpleBalance.put(key, val);
            case "black" -> blackBalance.put(key, val);
            case "casino" -> casinoBalance.put(key, val);
        }
        save();
    }

    public void addBalance(UUID player, String type, long amount) {
        setBalance(player, type, getBalance(player, type) + amount);
    }

    public boolean removeBalance(UUID player, String type, long amount) {
        long cur = getBalance(player, type);
        if (cur < amount) return false;
        setBalance(player, type, cur - amount);
        return true;
    }

    public long getTotalKiValue(UUID player) {
        return getBalance(player, "gold") + (getBalance(player, "purple") * 100L) + (getBalance(player, "black") * 1000L);
    }
}