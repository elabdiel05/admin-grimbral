package com.grimbral.admin.state;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.network.GrimbralNetworking;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.*;

public class GrimbralServerState extends SavedData {
    private final Set<UUID> spectralPlayers = new HashSet<>();
    private final Map<UUID, String> disguisedPlayers = new HashMap<>();
    private final Set<String> lockedBlocks = new HashSet<>();

    public static final Codec<GrimbralServerState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().optionalFieldOf("spectral", List.of()).forGetter(s -> s.spectralPlayers.stream().map(UUID::toString).toList()),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("disguised", Map.of()).forGetter(s -> {
                Map<String, String> m = new HashMap<>();
                s.disguisedPlayers.forEach((k, v) -> m.put(k.toString(), v));
                return m;
            }),
            Codec.STRING.listOf().optionalFieldOf("locks", List.of()).forGetter(s -> new ArrayList<>(s.lockedBlocks))
    ).apply(instance, (specs, disgs, locks) -> {
        GrimbralServerState state = new GrimbralServerState();
        specs.forEach(u -> state.spectralPlayers.add(UUID.fromString(u)));
        disgs.forEach((k, v) -> state.disguisedPlayers.put(UUID.fromString(k), v));
        state.lockedBlocks.addAll(locks);
        return state;
    }));

    public static final SavedDataType<GrimbralServerState> TYPE = new SavedDataType<>(
            AdminGrimbralMod.id("state"),
            GrimbralServerState::new,
            CODEC,
            null
    );

    public static GrimbralServerState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean toggleSpectral(UUID uuid, MinecraftServer server) {
        boolean active;
        if (spectralPlayers.contains(uuid)) {
            spectralPlayers.remove(uuid);
            active = false;
        } else {
            spectralPlayers.add(uuid);
            active = true;
        }
        setDirty();
        GrimbralNetworking.syncAll(server, this);
        return active;
    }

    public boolean isSpectral(UUID uuid) {
        return spectralPlayers.contains(uuid);
    }

    public Set<UUID> getSpectralPlayers() {
        return Collections.unmodifiableSet(spectralPlayers);
    }

    public void setDisguise(UUID uuid, String alias, MinecraftServer server) {
        if (alias == null || alias.isEmpty()) {
            disguisedPlayers.remove(uuid);
        } else {
            disguisedPlayers.put(uuid, alias);
        }
        setDirty();
        GrimbralNetworking.syncAll(server, this);
    }

    public String getDisguise(UUID uuid) {
        return disguisedPlayers.get(uuid);
    }

    public Map<UUID, String> getDisguisedPlayers() {
        return Collections.unmodifiableMap(disguisedPlayers);
    }

    public void lock(String key) {
        lockedBlocks.add(key);
        setDirty();
    }

    public void unlock(String key) {
        lockedBlocks.remove(key);
        setDirty();
    }

    public boolean isLocked(String key) {
        return lockedBlocks.contains(key);
    }
}