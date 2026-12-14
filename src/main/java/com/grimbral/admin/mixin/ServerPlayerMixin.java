package com.grimbral.admin.mixin;

import com.grimbral.admin.state.GrimbralServerState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public class ServerPlayerMixin {
    @Inject(method = "getTabListDisplayName", at = @At("HEAD"), cancellable = true)
    private void hideFromTabList(CallbackInfoReturnable<Component> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (!(self.level() instanceof ServerLevel sl)) return;
        GrimbralServerState state = GrimbralServerState.get(sl.getServer());
        if (state.isSpectral(self.getUUID())) {
            cir.setReturnValue(Component.empty());
            return;
        }
        String alias = state.getDisguise(self.getUUID());
        if (alias != null) {
            cir.setReturnValue(Component.literal(alias));
        }
    }
}