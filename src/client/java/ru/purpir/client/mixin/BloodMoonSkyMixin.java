package ru.purpir.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.SkyRendering;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.purpir.event.BloodMoon;

@Mixin(SkyRendering.class)
public class BloodMoonSkyMixin {
    @ModifyVariable(method = "renderMoon", at = @At("HEAD"), argsOnly = true)
    private int caveborn$fullMoon(int phase) {
        return BloodMoon.active(MinecraftClient.getInstance().world) ? 0 : phase;
    }

    @ModifyArg(method = "renderMoon", index = 1, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gl/DynamicUniforms;write(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;F)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private Vector4fc caveborn$redMoon(Vector4fc color) {
        return BloodMoon.active(MinecraftClient.getInstance().world)
            ? new Vector4f(1, .085f, .055f, color.w()) : color;
    }
}
