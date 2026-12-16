package ru.purpir.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MaceItem;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.ability.MaceAbility;

@Mixin(MaceItem.class)
public class MaceItemMixin {
    @Inject(method = "postHit", at = @At("TAIL"))
    private void caveborn$awakenedHit(ItemStack stack, LivingEntity target, LivingEntity attacker, CallbackInfo ci) {
        if (attacker instanceof ServerPlayerEntity player) {
            MaceAbility.onHit(player, stack, target);
        }
    }
}
