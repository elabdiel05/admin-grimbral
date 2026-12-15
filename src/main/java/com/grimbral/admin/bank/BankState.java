package com.grimbral.admin.bank;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class BankState extends SavedData {
    private final Map<UUID, Long> goldBalance = new HashMap<>();
    private final Map<UUID, Long> purpleBalance = new HashMap<>();
    private final Map<UUID, Long> blackBalance = new HashMap<>();
    private final Map<UUID, Long> casinoBalance = new HashMap<>();

    public static BankState get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new Factory<>(BankState::new, BankState::load, null),
                "grimbral_bank"
        );
    }

    public long getBalance(UUID player, String type) {
        return switch (type) {
            case "gold" -> goldBalance.getOrDefault(player, 0L);
            case "purple" -> purpleBalance.getOrDefault(player, 0L);
            case "black" -> blackBalance.getOrDefault(player, 0L);
            case "casino" -> casinoBalance.getOrDefault(player, 0L);
            default -> 0L;
        };
    }

    public void setBalance(UUID player, String type, long amount) {
        long val = Math.max(0, amount);
        switch (type) {
            case "gold" -> goldBalance.put(player, val);
            case "purple" -> purpleBalance.put(player, val);
            case "black" -> blackBalance.put(player, val);
            case "casino" -> casinoBalance.put(player, val);
        }
        setDirty();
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

    public static BankState load(CompoundTag nbt, HolderLookup.Provider provider) {
        BankState state = new BankState();
        CompoundTag g = nbt.getCompound("Gold");
        for (String k : g.getAllKeys()) state.goldBalance.put(UUID.fromString(k), g.getLong(k));
        CompoundTag p = nbt.getCompound("Purple");
        for (String k : p.getAllKeys()) state.purpleBalance.put(UUID.fromString(k), p.getLong(k));
        CompoundTag b = nbt.getCompound("Black");
        for (String k : b.getAllKeys()) state.blackBalance.put(UUID.fromString(k), b.getLong(k));
        CompoundTag c = nbt.getCompound("Casino");
        for (String k : c.getAllKeys()) state.casinoBalance.put(UUID.fromString(k), c.getLong(k));
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag nbt, HolderLookup.Provider provider) {
        CompoundTag g = new CompoundTag();
        goldBalance.forEach((k, v) -> g.putLong(k.toString(), v));
        nbt.put("Gold", g);
        CompoundTag p = new CompoundTag();
        purpleBalance.forEach((k, v) -> p.putLong(k.toString(), v));
        nbt.put("Purple", p);
        CompoundTag b = new CompoundTag();
        blackBalance.forEach((k, v) -> b.putLong(k.toString(), v));
        nbt.put("Black", b);
        CompoundTag c = new CompoundTag();
        casinoBalance.forEach((k, v) -> c.putLong(k.toString(), v));
        nbt.put("Casino", c);
        return nbt;
    }
}