package baritonegui.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Captures Baritone's chat output on Minecraft 26.x (Mojang mappings). */
@Mixin(ChatComponent.class)
public class ChatHudMixin {

    @Inject(method = "addClientSystemMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), require = 0)
    private void baritonegui$onClientSystem(Component message, CallbackInfo ci) {
        capture(message);
    }

    @Inject(method = "addServerSystemMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), require = 0)
    private void baritonegui$onServerSystem(Component message, CallbackInfo ci) {
        capture(message);
    }

    private static void capture(Component message) {
        if (message == null) return;
        String s = message.getString();
        if (s != null && s.contains("[Baritone]")) {
            baritonegui.ChatCapture.onBaritoneMessage(s);
        }
    }
}
