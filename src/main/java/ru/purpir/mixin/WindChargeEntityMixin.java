package ru.purpir.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.AbstractWindChargeEntity;
import net.minecraft.entity.projectile.WindChargeEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.ability.MaceAbility;
import ru.purpir.config.SolarAbilityConfig;
import ru.purpir.enchantment.SolarInfusionSystem;

@Mixin(WindChargeEntity.class)
public abstract class WindChargeEntityMixin extends AbstractWindChargeEntity {
    @Unique
    private boolean caveborn$solarInfused;

    protected WindChargeEntityMixin(EntityType<? extends AbstractWindChargeEntity> type, World world) {
        super(type, world);
    }
    
    @Inject(method = "<init>(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/world/World;DDD)V", at = @At("RETURN"))
    private void onPlayerConstruct(PlayerEntity player, World world, double x, double y, double z, CallbackInfo ci) {
        ItemStack mainHand = player.getMainHandStack();
        caveborn$solarInfused = mainHand.isOf(Items.WIND_CHARGE) && SolarInfusionSystem.isInfused(mainHand)
            || MaceAbility.hasInfusedWindCharge(player);
    }

    @Override
    protected boolean canHit(Entity entity) {
        return !(entity == getOwner() && hasAttached(MaceAbility.BOUNCES_LEFT)) && super.canHit(entity);
    }

    @Override
    protected void onCollision(HitResult hit) {
        // AbstractWindChargeEntity discards the projectile after onBlockHit, so intercept before both.
        if (hit instanceof BlockHitResult block && getEntityWorld() instanceof ServerWorld) {
            int bounces = getAttachedOrElse(MaceAbility.BOUNCES_LEFT, 0);
            if (bounces > 0) {
                Vec3d normal = Vec3d.of(block.getSide().getVector());
                Vec3d velocity = getVelocity();
                setPosition(block.getPos().add(normal.multiply(0.02)));
                setVelocity(velocity.subtract(normal.multiply(2 * velocity.dotProduct(normal))));
                velocityDirty = true;
                setAttached(MaceAbility.BOUNCES_LEFT, bounces - 1);
                // Use the same blast and gust as the final hit without discarding the charge.
                createExplosion(block.getPos().add(normal.multiply(0.25)));
                return;
            }
        }
        super.onCollision(hit);
    }

    @Inject(method = "createExplosion", at = @At("HEAD"))
    private void onSolarWindChargeExplosion(Vec3d pos, CallbackInfo ci) {
        if (!(getEntityWorld() instanceof ServerWorld world)) return;
        if (hasAttached(MaceAbility.BOUNCES_LEFT)) {
            // Exclude the owner and replace the offhand's damaging blast, retaining the vanilla gust.
            world.createExplosion(getOwner(), pos.x, pos.y, pos.z, MaceAbility.CHARGE_POWER, World.ExplosionSourceType.TNT);
        } else if (caveborn$solarInfused && SolarAbilityConfig.getInstance().isAbilityEnabled("wind_charge")) {
            world.createExplosion(this, pos.x, pos.y, pos.z, 2.0F, World.ExplosionSourceType.MOB);
        }
    }
}
