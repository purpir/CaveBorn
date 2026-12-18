package ru.purpir.client.mixin;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.event.ElementalSword;
import ru.purpir.item.ModItems;

@Mixin(Keyboard.class)
public class ElementalKeysMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void caveborn$blade(long window, int action, KeyInput key, CallbackInfo ci) {
        var client = MinecraftClient.getInstance();
        if (window != client.getWindow().getHandle() || client.currentScreen != null || client.player == null
            || action == GLFW.GLFW_RELEASE || !client.isWindowFocused() || client.player.isSpectator()
            || !client.player.getMainHandStack().isOf(ModItems.ELEMENTAL_SWORD)) return;
        int button = key.key();
        boolean alt = (key.modifiers() & GLFW.GLFW_MOD_ALT) != 0;
        int code = alt && button >= GLFW.GLFW_KEY_1 && button <= GLFW.GLFW_KEY_4 ? button - GLFW.GLFW_KEY_1
            : switch (button) {
                case GLFW.GLFW_KEY_Z -> 4;
                case GLFW.GLFW_KEY_X -> 5;
                case GLFW.GLFW_KEY_C -> 6;
                default -> -1;
            };
        if (code < 0 || !ClientPlayNetworking.canSend(ElementalSword.Input.ID)) return;
        if (action == GLFW.GLFW_PRESS) ClientPlayNetworking.send(new ElementalSword.Input(code));
        ci.cancel();
    }
}
