package ru.purpir.mixin;

import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ru.purpir.event.BloodMoon;
import ru.purpir.event.BloodMoonBlast;

@Mixin(CreeperEntity.class)
public class CreeperEntityMixin {
    @ModifyArg(method = "explode", index = 4, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/world/ServerWorld;createExplosion(Lnet/minecraft/entity/Entity;DDDFLnet/minecraft/world/World$ExplosionSourceType;)V"))
    private float caveborn$bloodMoonBlast(float power) {
        var creeper = (CreeperEntity) (Object) this;
        if (power <= 0 || !(creeper.getEntityWorld() instanceof ServerWorld world)
                || !BloodMoon.active(world) || !BloodMoon.boosted(creeper)) return power;
        BloodMoonBlast.spawn(world, creeper);
        return power * 3;
    }
}
