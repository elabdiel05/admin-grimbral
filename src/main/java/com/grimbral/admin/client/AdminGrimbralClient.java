package com.grimbral.admin.client;

import com.grimbral.admin.network.GrimbralNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import java.util.*;

public class AdminGrimbralClient implements ClientModInitializer {
    public static final Set<UUID> SPECTRAL_CLIENT = new HashSet<>();
    public static final Map<UUID, String> DISGUISED_CLIENT = new HashMap<>();
    public static float shakeIntensity = 0.0F;
    public static int shakeTicks = 0;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(GrimbralNetworking.ShakePayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                shakeIntensity = payload.intensity();
                shakeTicks = payload.durationTicks();
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GrimbralNetworking.SyncVisibilityPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                SPECTRAL_CLIENT.clear();
                for (String s : payload.spectralUuids()) SPECTRAL_CLIENT.add(UUID.fromString(s));
                DISGUISED_CLIENT.clear();
                payload.disguisedMap().forEach((k, v) -> DISGUISED_CLIENT.put(UUID.fromString(k), v));
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (shakeTicks > 0) {
                shakeTicks--;
                if (shakeTicks == 0) shakeIntensity = 0.0F;
            }
        });
    }
}