package com.grimbral.admin.mixin;

import com.grimbral.admin.client.AdminGrimbralClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState> {

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void updateDisguisedName(T entity, S state, float partialTick, CallbackInfo ci) {
        if (entity instanceof Player player && state instanceof PlayerRenderState pState) {
            if (AdminGrimbralClient.SPECTRAL_CLIENT.contains(player.getUUID())) {
                pState.nameTag = null;
            } else if (AdminGrimbralClient.DISGUISED_CLIENT.containsKey(player.getUUID())) {
                pState.nameTag = Component.literal(AdminGrimbralClient.DISGUISED_CLIENT.get(player.getUUID()));
            }
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void cancelSpectralRender(S state, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, CallbackInfo ci) {
        if (state instanceof PlayerRenderState pState) {
            if (pState.nameTag == null && !AdminGrimbralClient.SPECTRAL_CLIENT.isEmpty() && state.isInvisible) {
                ci.cancel();
            }
        }
    }
}