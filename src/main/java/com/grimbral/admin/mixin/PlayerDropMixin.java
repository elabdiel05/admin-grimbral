package com.grimbral.admin.mixin;

import com.grimbral.admin.util.RoleplayerItemHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public class PlayerDropMixin {
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void preventRoleplayerDrop(ItemStack stack, boolean dropAround, boolean includeThrowerName, CallbackInfoReturnable<ItemEntity> cir) {
        if (RoleplayerItemHelper.isRoleplayerLocked(stack)) {
            ServerPlayer self = (ServerPlayer) (Object) this;
            self.getInventory().add(stack.copy());
            self.sendOverlayMessage(Component.literal("No puedes tirar objetos entregados por /roleplayer.").withStyle(ChatFormatting.RED));
            cir.setReturnValue(null);
        }
    }
}