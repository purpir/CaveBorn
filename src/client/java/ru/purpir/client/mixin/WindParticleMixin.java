package ru.purpir.client.mixin;

import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.CampfireSmokeParticle;
import net.minecraft.client.particle.LeavesParticle;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.world.Wind;

@Mixin({LeavesParticle.class, CampfireSmokeParticle.class})
abstract class WindParticleMixin extends BillboardParticle {
    protected WindParticleMixin(ClientWorld world, double x, double y, double z, Sprite sprite) {
        super(world, x, y, z, sprite);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void caveborn$carry(CallbackInfo ci) {
        if (onGround || !isAlive()) return;
        var wind = Wind.at(world, new Vec3d(x, y, z));
        if (wind.strength() == 0) return;
        double drift = (Object) this instanceof LeavesParticle ? 0.065 : Math.min(age * 0.002, 0.055);
        var shift = wind.push(drift);
        move(shift.x, 0, shift.z);
    }
}
