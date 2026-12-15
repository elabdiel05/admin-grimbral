package com.grimbral.admin.client;

import com.grimbral.admin.AdminGrimbralMod;
import com.grimbral.admin.client.gui.ATMScreen;
import com.grimbral.admin.client.gui.MissionCreatorScreen;
import com.grimbral.admin.network.GrimbralNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public class AdminGrimbralClient implements ClientModInitializer {
    public static final Set<UUID> SPECTRAL_CLIENT = new HashSet<>();
    public static final Map<UUID, String> DISGUISED_CLIENT = new HashMap<>();
    public static float shakeIntensity = 0.0F;
    public static int shakeTicks = 0;

    public static long bankGold = 0L;
    public static long bankPurple = 0L;
    public static long bankBlack = 0L;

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

        ClientPlayNetworking.registerGlobalReceiver(GrimbralNetworking.SyncBankPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                bankGold = payload.gold();
                bankPurple = payload.purple();
                bankBlack = payload.black();
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(GrimbralNetworking.OpenScreenPayload.TYPE, (payload, ctx) -> {
            ctx.client().execute(() -> {
                if ("atm".equals(payload.screenType())) {
                    ctx.client().setScreen(new ATMScreen());
                } else if ("mission".equals(payload.screenType())) {
                    ctx.client().setScreen(new MissionCreatorScreen());
                }
            });
        });

        // HUD compacto arriba a la derecha con las imágenes reales de las monedas KI
        HudRenderCallback.EVENT.register((guiGraphics, tickCounter) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;

            int screenW = mc.getWindow().getGuiScaledWidth();
            int boxW = 118;
            int boxH = 22;
            int x = screenW - boxW - 6;
            int y = 6;

            guiGraphics.fill(x, y, x + boxW, y + boxH, 0xAA0B101B);
            guiGraphics.renderOutline(x, y, boxW, boxH, 0xAA00E5FF);

            // Moneda Negra
            guiGraphics.renderItem(new ItemStack(AdminGrimbralMod.KI_BLACK), x + 4, y + 3);
            guiGraphics.drawString(mc.font, String.valueOf(bankBlack), x + 22, y + 7, 0xFFFFFFFF, true);

            // Moneda Morada
            guiGraphics.renderItem(new ItemStack(AdminGrimbralMod.KI_PURPLE), x + 42, y + 3);
            guiGraphics.drawString(mc.font, String.valueOf(bankPurple), x + 60, y + 7, 0xFFE066FF, true);

            // Moneda Dorada
            guiGraphics.renderItem(new ItemStack(AdminGrimbralMod.KI_GOLD), x + 80, y + 3);
            guiGraphics.drawString(mc.font, String.valueOf(bankGold), x + 98, y + 7, 0xFFFFD700, true);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (shakeTicks > 0) {
                shakeTicks--;
                if (shakeTicks == 0) shakeIntensity = 0.0F;
            }
        });
    }
}