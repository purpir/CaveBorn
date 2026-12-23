package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.VacuumiteArrow;
import ru.purpir.item.ModItems;
import ru.purpir.world.Wind;

@Mixin(PersistentProjectileEntity.class)
public abstract class PersistentProjectileEntityMixin {

    @Shadow public abstract ItemStack getWeaponStack();
    @Shadow public abstract ItemStack getItemStack();
    @Shadow protected abstract boolean isInGround();

    // The weapon stack is server-only. Clients need the same gravity and drag for flight prediction.
    @Unique private static final TrackedData<Boolean> CAVEBORN$SOLAR_BOLT =
        DataTracker.registerData(PersistentProjectileEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    @Unique private double caveborn$distance;
    @Unique private int caveborn$solarBrokenBlocks;

    @Inject(method = "initDataTracker", at = @At("TAIL"))
    private void caveborn$initSolarBolt(DataTracker.Builder builder, CallbackInfo ci) {
        builder.add(CAVEBORN$SOLAR_BOLT, false);
    }

    @Unique
    private boolean caveborn$isSolarBolt() {
        return ((PersistentProjectileEntity) (Object) this).getDataTracker().get(CAVEBORN$SOLAR_BOLT);
    }

    @Unique
    private boolean caveborn$fromSolarCrossbow() {
        ItemStack weapon = getWeaponStack();
        return weapon != null && weapon.isOf(Items.CROSSBOW) && SolarInfusionSystem.isInfused(weapon);
    }

    @ModifyArgs(method = "setVelocity(DDDFF)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/projectile/ProjectileEntity;setVelocity(DDDFF)V"))
    private void caveborn$launchSolarBolt(Args args) {
        if (caveborn$fromSolarCrossbow()) {
            ((PersistentProjectileEntity) (Object) this).getDataTracker().set(CAVEBORN$SOLAR_BOLT, true);
            float speed = args.get(3);
            args.set(3, speed * 2.5F);
            args.set(4, 0.0F);
        }
    }

    // The first drag call is for water. Only change the second one, for air.
    @ModifyArg(method = "tick", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lnet/minecraft/entity/projectile/PersistentProjectileEntity;applyDrag(F)V"))
    private float caveborn$solarAirDrag(float drag) {
        return caveborn$isSolarBolt() ? 0.999F : drag;
    }

    @ModifyReturnValue(method = "getGravity", at = @At("RETURN"))
    private double caveborn$solarGravity(double gravity) {
        // At 7.875 blocks/tick and 0.999 air drag this drops one block over 100.
        return caveborn$isSolarBolt() ? 0.01333 : gravity;
    }

    @ModifyArg(method = "applyCollision", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/projectile/PersistentProjectileEntity;setPosition(Lnet/minecraft/util/math/Vec3d;)V"))
    private Vec3d caveborn$measureFlight(Vec3d end) {
        PersistentProjectileEntity arrow = (PersistentProjectileEntity) (Object) this;
        if (caveborn$isSolarBolt() && !arrow.getEntityWorld().isClient()) {
            // Count each segment up to the actual hit, including piercing hits within one tick.
            caveborn$distance += arrow.getEntityPos().distanceTo(end);
        }
        return end;
    }

    @Inject(method = "writeCustomData", at = @At("TAIL"))
    private void caveborn$writeFlight(WriteView view, CallbackInfo ci) {
        if (caveborn$isSolarBolt()) {
            view.putDouble("caveborn:bolt_distance", caveborn$distance);
        }
        if (caveborn$solarBrokenBlocks > 0) {
            view.putInt("caveborn:broken_blocks", caveborn$solarBrokenBlocks);
        }
    }

    @Inject(method = "readCustomData", at = @At("TAIL"))
    private void caveborn$readFlight(ReadView view, CallbackInfo ci) {
        caveborn$solarBrokenBlocks = view.getInt("caveborn:broken_blocks", 0);
        double savedDistance = view.getDouble("caveborn:bolt_distance", -1.0);
        caveborn$distance = Math.max(0.0, savedDistance);
        ((PersistentProjectileEntity) (Object) this).getDataTracker().set(CAVEBORN$SOLAR_BOLT,
            savedDistance >= 0.0 && !isInGround() && caveborn$fromSolarCrossbow());
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void caveborn$guideArrow(CallbackInfo ci) {
        var arrow = (PersistentProjectileEntity) (Object) this;
        if ((arrow.getType() == EntityType.ARROW || arrow.getType() == EntityType.SPECTRAL_ARROW)
                && !isInGround() && !arrow.isTouchingWater() && !arrow.isNoClip()) {
            Wind wind = Wind.at(arrow.getEntityWorld(), arrow.getEntityPos());
            if (wind.strength() > 0) arrow.addVelocity(wind.push(0.0015));
        }
        ItemStack weapon = getWeaponStack();
        if (weapon != null && weapon.isOf(ModItems.VACUUMITE_BOW) && !isInGround()) {
            VacuumiteArrow.steer(arrow);
        }
    }

    @ModifyArg(method = "onEntityHit", index = 1, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/Entity;sidedDamage(Lnet/minecraft/entity/damage/DamageSource;F)Z"))
    private float caveborn$solarBoltDamage(float vanillaDamage) {
        if (!caveborn$isSolarBolt()) {
            return vanillaDamage;
        }
        ItemStack ammo = getItemStack();
        float ammoBonus = ammo.isOf(Items.ARROW) && SolarInfusionSystem.isInfused(ammo) ? 2.0F : 0.0F;
        return 5.0F + ammoBonus + 2.0F * (int) (caveborn$distance / 5.0);
    }

    // Use vanilla's five-second ignition, including its rollback for blocked hits.
    @ModifyExpressionValue(method = "onEntityHit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/projectile/PersistentProjectileEntity;isOnFire()Z"))
    private boolean caveborn$igniteSolarBoltTarget(boolean burning) {
        return burning || caveborn$isSolarBolt();
    }

    @Inject(method = "onEntityHit", at = @At("RETURN"))
    private void caveborn$finishSolarBolt(EntityHitResult hit, CallbackInfo ci) {
        PersistentProjectileEntity arrow = (PersistentProjectileEntity) (Object) this;
        if (caveborn$isSolarBolt() && arrow.isRemoved()) {
            caveborn$summonLightning(arrow.getEntityWorld(), hit.getPos());
        }
    }

    @Inject(method = "onEntityHit", at = @At("TAIL"))
    private void caveborn$applySolarArrowHit(EntityHitResult entityHitResult, CallbackInfo ci) {
        if (caveborn$isSolarBolt()) {
            return;
        }
        ItemStack weaponStack = getWeaponStack();
        if (weaponStack != null && weaponStack.isOf(Items.BOW) && SolarInfusionSystem.isInfused(weaponStack) &&
                entityHitResult.getEntity() instanceof LivingEntity target) {
            target.setOnFireFor(5.0F);
        }

        ItemStack arrowStack = getItemStack();
        if ((arrowStack.isOf(Items.ARROW) || arrowStack.isOf(Items.SPECTRAL_ARROW)) &&
                SolarInfusionSystem.isInfused(arrowStack) && entityHitResult.getEntity() instanceof LivingEntity target) {
            caveborn$summonLightning(target.getEntityWorld(), target.getEntityPos());
        }
    }

    @Inject(method = "onBlockHit", at = @At("HEAD"), cancellable = true)
    private void caveborn$breakBlockWithSolarArrow(BlockHitResult hitResult, CallbackInfo ci) {
        ItemStack arrowStack = getItemStack();
        PersistentProjectileEntity projectile = (PersistentProjectileEntity) (Object) this;
        World world = projectile.getEntityWorld();

        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        boolean solarBolt = caveborn$isSolarBolt();
        if (!solarBolt && !(arrowStack.isOf(Items.SPECTRAL_ARROW) && SolarInfusionSystem.isInfused(arrowStack))) {
            return;
        }
        int limit = solarBolt ? (int) (caveborn$distance / 20.0) : 2;
        if (caveborn$solarBrokenBlocks >= limit) {
            return;
        }

        BlockPos pos = hitResult.getBlockPos();
        BlockState state = world.getBlockState(pos);
        float hardness = state.getHardness(world, pos);

        if (hardness < 0.0F || hardness > 1.5F || state.isAir()) {
            return;
        }

        if (serverWorld.breakBlock(pos, true, projectile.getOwner())) {
            caveborn$solarBrokenBlocks++;
            if (!solarBolt) {
                projectile.setPosition(projectile.getEntityPos().add(projectile.getVelocity().normalize().multiply(0.25)));
            }
            ci.cancel();
        }
    }

    @Inject(method = "onBlockHit", at = @At("TAIL"))
    private void caveborn$landSolarBolt(BlockHitResult hit, CallbackInfo ci) {
        PersistentProjectileEntity arrow = (PersistentProjectileEntity) (Object) this;
        if (caveborn$isSolarBolt() && arrow.getEntityWorld() instanceof ServerWorld world) {
            arrow.getDataTracker().set(CAVEBORN$SOLAR_BOLT, false);
            caveborn$summonLightning(world, hit.getPos());
        }
    }

    @Unique
    private static void caveborn$summonLightning(World world, Vec3d pos) {
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }

        LightningEntity lightning = EntityType.LIGHTNING_BOLT.create(serverWorld, SpawnReason.TRIGGERED);
        if (lightning != null) {
            lightning.refreshPositionAfterTeleport(pos.x, pos.y, pos.z);
            serverWorld.spawnEntity(lightning);
        }
    }
}
