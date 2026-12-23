package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.client.render.Sandstorm;

@Mixin(FogRenderer.class)
abstract class SandstormFogMixin {
    @Inject(method = "applyFog(Lnet/minecraft/client/render/Camera;IZLnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"))
    private void caveborn$sandFog(Camera camera, int distance, boolean thick, RenderTickCounter ticks,
            float darkness, ClientWorld world, CallbackInfoReturnable<Vector4f> cir,
            @Local FogData fog, @Local Vector4f color) {
        Sandstorm.applyFog(world, camera, ticks.getTickProgress(false), fog, color);
    }
}
