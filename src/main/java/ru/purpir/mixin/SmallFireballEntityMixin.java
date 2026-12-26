package ru.purpir.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.projectile.AbstractFireballEntity;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.event.SolarArsenal;
import ru.purpir.event.SolarNova;

@Mixin(SmallFireballEntity.class)
public abstract class SmallFireballEntityMixin extends AbstractFireballEntity {
    protected SmallFireballEntityMixin(EntityType<? extends AbstractFireballEntity> type, World world) { super(type, world); }

    @Override
    protected ParticleEffect getParticleType() {
        return hasAttached(SolarArsenal.FRAGMENT) ? null : super.getParticleType();
    }

    @Override
    public void tick() {
        Boolean fragment = getAttached(SolarArsenal.FRAGMENT);
        if (fragment != null && age >= (fragment ? 22 : 80)) discard();
        else super.tick();
    }

    @Override
    protected boolean canHit(Entity other) {
        if (hasAttached(SolarArsenal.FRAGMENT) && (other == getOwner() || other.hasAttached(SolarArsenal.FRAGMENT))) return false;
        return super.canHit(other);
    }

    @Inject(method = "onCollision", at = @At("HEAD"), cancellable = true)
    private void caveborn$burst(HitResult hit, CallbackInfo ci) {
        if (!hasAttached(SolarArsenal.FRAGMENT)) return;
        if (getEntityWorld() instanceof ServerWorld server) {
            SolarNova.impact(server, (SmallFireballEntity) (Object) this, hit);
            discard();
        }
        ci.cancel();
    }
}
