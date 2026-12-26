package ru.purpir.mixin;

import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarArsenal;

@Mixin(ItemCooldownManager.class)
public class SolarCooldownGroupMixin {
    // A USE_COOLDOWN component would start the timer even on a cast without a catch.
    @Inject(method = "getGroup", at = @At("HEAD"), cancellable = true)
    private void caveborn$solarGroup(ItemStack stack, CallbackInfoReturnable<Identifier> cir) {
        var group = SolarArsenal.COOLDOWNS.get(stack.getItem());
        if (group != null && SolarInfusionSystem.isInfused(stack)) cir.setReturnValue(group);
    }
}
