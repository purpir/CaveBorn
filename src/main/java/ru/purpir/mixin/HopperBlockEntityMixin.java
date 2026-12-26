package ru.purpir.mixin;

import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.eventaltar.AltarRewards;

@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {
    @Inject(method = "extract(Lnet/minecraft/inventory/Inventory;Lnet/minecraft/entity/ItemEntity;)Z",
        at = @At("HEAD"), cancellable = true)
    private static void caveborn$leaveAltarRewards(Inventory inventory, ItemEntity item, CallbackInfoReturnable<Boolean> cir) {
        if (item.hasAttached(AltarRewards.RECIPIENT)) cir.setReturnValue(false);
    }
}
