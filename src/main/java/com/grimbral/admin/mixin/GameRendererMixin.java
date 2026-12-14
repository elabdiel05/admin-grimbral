package com.grimbral.admin.mixin;

import com.grimbral.admin.client.AdminGrimbralClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    private static final Random SHAKE_RAND = new Random();

    @Inject(method = "bobView", at = @At("TAIL"))
    private void applyGrimbralShake(CameraRenderState cameraState, PoseStack poseStack, CallbackInfo ci) {
        if (AdminGrimbralClient.shakeTicks > 0 && AdminGrimbralClient.shakeIntensity > 0.0F) {
            float power = AdminGrimbralClient.shakeIntensity * 1.4F;
            float rx = (SHAKE_RAND.nextFloat() - 0.5F) * power;
            float rz = (SHAKE_RAND.nextFloat() - 0.5F) * power;
            poseStack.mulPose(Axis.XP.rotationDegrees(rx));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
        }
    }
}