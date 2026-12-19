package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.FireflyParticle;
import net.minecraft.client.particle.GlowParticle;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.client.render.FireflyParticles;

@Mixin({FireflyParticle.class, GlowParticle.class})
abstract class FireflyParticleMixin extends BillboardParticle implements FireflyParticles.Light {
    @Unique private boolean caveborn$swarmLight;

    protected FireflyParticleMixin(ClientWorld world, double x, double y, double z, Sprite sprite) {
        super(world, x, y, z, sprite);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void caveborn$recordLight(CallbackInfo ci) {
        caveborn$swarmLight = FireflyParticles.record(this);
    }

    @ModifyReturnValue(method = "getBrightness", at = @At("RETURN"))
    private int caveborn$emissiveLight(int original) {
        return caveborn$swarmLight ? LightmapTextureManager.MAX_LIGHT_COORDINATE : original;
    }

    @Override
    public Vec3d caveborn$visiblePosition(float tick) {
        if (!isAlive() || alpha <= 0) return null;
        return new Vec3d(MathHelper.lerp(tick, lastX, x), MathHelper.lerp(tick, lastY, y),
            MathHelper.lerp(tick, lastZ, z));
    }
}
