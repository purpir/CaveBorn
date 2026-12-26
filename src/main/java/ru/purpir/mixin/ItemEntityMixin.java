package ru.purpir.mixin;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.component.ModComponents;
import ru.purpir.world.Wind;
import ru.purpir.eventaltar.AltarRewards;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    
    @Shadow
    public abstract ItemStack getStack();

    @Inject(method = "tick", at = @At("HEAD"))
    private void caveborn$blowLooseItems(CallbackInfo ci) {
        ItemEntity item = (ItemEntity) (Object) this;
        if (item.hasAttached(AltarRewards.RECIPIENT)) {
            AltarRewards.slowOnArrival(item);
            return;
        }
        if (item.getEntityWorld().getRainGradient(1) <= 0 || item.isTouchingWater() || item.isInLava()
                || item.hasVehicle() || item.hasNoGravity()) return;
        Wind wind = Wind.stormAt(item.getEntityWorld(), item.getBoundingBox().getCenter());
        if (wind.sandstorm()) item.addVelocity(wind.stormPush(item.isOnGround() ? 0.011 : 0.0025));
    }
    
    @Inject(method = "onPlayerCollision", at = @At("HEAD"))
    private void onPickup(PlayerEntity player, CallbackInfo ci) {
        ItemStack stack = this.getStack();
        // Очищаем компонент времени экспозиции при подборе
        if (stack.contains(ModComponents.SUN_EXPOSURE_TIME)) {
            stack.remove(ModComponents.SUN_EXPOSURE_TIME);
        }
    }
}
