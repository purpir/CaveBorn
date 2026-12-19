package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import ru.purpir.client.render.FireflyParticles;
import ru.purpir.entity.CaveFireflyEntity;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

@Mixin(CaveFireflyEntity.class)
abstract class FireflyEmitterMixin implements FireflyParticles.Emitter {
    // The particle manager can evict particles before their natural lifetime ends.
    @Unique private final Set<BillboardParticle> caveborn$lights = Collections.newSetFromMap(new WeakHashMap<>());
    @Unique private BlockPos caveborn$lightPos;

    @Override
    public Set<BillboardParticle> caveborn$lights() {
        return caveborn$lights;
    }

    @WrapMethod(method = "spawnGlowParticles", remap = false)
    private void caveborn$trackLights(Operation<Void> original) {
        var swarm = (CaveFireflyEntity) (Object) this;
        caveborn$updateLight(swarm.isAlive() ? swarm.getBlockPos() : null);
        FireflyParticles.collect(this, () -> original.call());
    }

    @Override
    public void caveborn$updateLight(BlockPos pos) {
        var swarm = (CaveFireflyEntity) (Object) this;
        var provider = swarm.getEntityWorld().getChunkManager().getLightingProvider().get(LightType.BLOCK);
        if (!(provider instanceof FireflyParticles.Lighting light)) return;
        if (pos != null && pos.equals(caveborn$lightPos)) {
            // A server light packet can replace the client section while a swarm hovers.
            if (swarm.age % 10 == 0 && light.getLightLevel(pos) < FireflyParticles.Lighting.LEVEL) {
                light.checkBlock(pos);
            }
            return;
        }
        light.caveborn$moveLight(caveborn$lightPos, pos);
        caveborn$lightPos = pos;
    }
}
