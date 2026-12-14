package com.grimbral.admin.network;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.state.GrimbralServerState;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

public class GrimbralNetworking {

    public record ShakePayload(float intensity, int durationTicks) implements CustomPacketPayload {
        public static final Type<ShakePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AdminGrimbralMod.MOD_ID, "shake"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShakePayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, ShakePayload::intensity,
                ByteBufCodecs.VAR_INT, ShakePayload::durationTicks,
                ShakePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record SyncVisibilityPayload(List<String> spectralUuids, Map<String, String> disguisedMap) implements CustomPacketPayload {
        public static final Type<SyncVisibilityPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AdminGrimbralMod.MOD_ID, "sync_vis"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncVisibilityPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), SyncVisibilityPayload::spectralUuids,
                ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8), SyncVisibilityPayload::disguisedMap,
                SyncVisibilityPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.playS2C().register(ShakePayload.TYPE, ShakePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SyncVisibilityPayload.TYPE, SyncVisibilityPayload.CODEC);
    }

    public static void registerServerReceivers() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            GrimbralServerState state = GrimbralServerState.get(server);
            sendSync(handler.getPlayer(), state);
        });
    }

    public static void sendShake(ServerPlayer player, float intensity, int durationTicks) {
        ServerPlayNetworking.send(player, new ShakePayload(intensity, durationTicks));
    }

    public static void syncAll(MinecraftServer server, GrimbralServerState state) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            sendSync(p, state);
        }
    }

    private static void sendSync(ServerPlayer player, GrimbralServerState state) {
        List<String> specs = state.getSpectralPlayers().stream().map(UUID::toString).toList();
        Map<String, String> disgs = new HashMap<>();
        state.getDisguisedPlayers().forEach((k, v) -> disgs.put(k.toString(), v));
        ServerPlayNetworking.send(player, new SyncVisibilityPayload(specs, disgs));
    }
}