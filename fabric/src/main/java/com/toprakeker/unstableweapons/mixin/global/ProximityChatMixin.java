package com.toprakeker.unstableweapons.mixin.global;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.toprakeker.unstableweapons.global.ProximityMessages;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SentMessage;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Proximity messages: player chat (also /say and /me run by a player) skips recipients out of range; join lines
 * only reach players near the joining player.
 */
@Mixin(PlayerManager.class)
public abstract class ProximityChatMixin {

    @WrapOperation(method = "broadcast(Lnet/minecraft/network/message/SignedMessage;Ljava/util/function/Predicate;Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/network/message/MessageType$Parameters;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerPlayerEntity;sendChatMessage(Lnet/minecraft/network/message/SentMessage;ZLnet/minecraft/network/message/MessageType$Parameters;)V"))
    private void uw$proximityChat(ServerPlayerEntity recipient, SentMessage message, boolean filterMaskEnabled,
                                 MessageType.Parameters params, Operation<Void> original,
                                 @Local(argsOnly = true) ServerPlayerEntity sender) {
        if (ProximityMessages.reaches(sender, recipient)) original.call(recipient, message, filterMaskEnabled, params);
    }

    @WrapOperation(method = "onPlayerConnect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/PlayerManager;broadcast(Lnet/minecraft/text/Text;Z)V"))
    private void uw$proximityJoin(PlayerManager self, Text text, boolean overlay, Operation<Void> original,
                                  @Local(argsOnly = true) ServerPlayerEntity player) {
        if (!ProximityMessages.enabled()) original.call(self, text, overlay);
        else ProximityMessages.broadcastNear(self, player, text, overlay);
    }
}
