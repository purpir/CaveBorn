package ru.purpir.client.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ru.purpir.client.render.TimeStopRenderer;
import ru.purpir.event.TimeStop;

@Mixin(Particle.class)
abstract class TimeStopParticleMixin implements TimeStopRenderer.FrozenParticle {
    @Shadow @Final protected ClientWorld world;
    @Shadow protected double x, y, z, lastX, lastY, lastZ;

    @Override
    public boolean caveborn$pause() {
        if (!TimeStop.frozen(world, x, y, z)) return false;
        lastX = x;
        lastY = y;
        lastZ = z;
        return true;
    }
}
