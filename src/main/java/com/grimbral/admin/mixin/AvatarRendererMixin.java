package com.grimbral.admin.mixin;

import com.grimbral.admin.client.AdminGrimbralClient;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin<AvatarlikeEntity extends Avatar & ClientAvatarEntity> {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void applySpectralAndAlias(AvatarlikeEntity entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        if (AdminGrimbralClient.SPECTRAL_CLIENT.contains(entity.getUUID())) {
            state.nameTag = null;
            state.isInvisible = true;
            state.isInvisibleToPlayer = true;
            state.shadowRadius = 0.0F;
            state.headEquipment = ItemStack.EMPTY;
            state.chestEquipment = ItemStack.EMPTY;
            state.legsEquipment = ItemStack.EMPTY;
            state.feetEquipment = ItemStack.EMPTY;
            state.leftHandItemStack = ItemStack.EMPTY;
            state.rightHandItemStack = ItemStack.EMPTY;
        } else if (AdminGrimbralClient.DISGUISED_CLIENT.containsKey(entity.getUUID())) {
            state.nameTag = Component.literal(AdminGrimbralClient.DISGUISED_CLIENT.get(entity.getUUID()));
        }
    }
}