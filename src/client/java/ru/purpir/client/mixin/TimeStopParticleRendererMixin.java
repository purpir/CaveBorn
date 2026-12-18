package ru.purpir.client.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.client.render.TimeStopRenderer;

@Mixin(ParticleRenderer.class)
abstract class TimeStopParticleRendererMixin {
    @Inject(method = "tickParticle", at = @At("HEAD"), cancellable = true)
    private void caveborn$freeze(Particle particle, CallbackInfo ci) {
        if (((TimeStopRenderer.FrozenParticle) particle).caveborn$pause()) ci.cancel();
    }
}
