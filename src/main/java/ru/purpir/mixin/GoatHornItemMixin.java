package ru.purpir.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.GoatHornItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarHornAbility;

@Mixin(GoatHornItem.class)
public class GoatHornItemMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void caveborn$checkSolarHorn(World world, PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        ItemStack stack = player.getStackInHand(hand);
        if (!SolarInfusionSystem.isInfused(stack)) return;
        if (player.isSpectator() || player.getItemCooldownManager().isCoolingDown(stack)
                || world instanceof ServerWorld && SolarHornAbility.restoreCooldown(player)) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    // Preserve the instrument sound, its actual use duration, game event and statistics.
    @ModifyArgs(method = "use", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/player/ItemCooldownManager;set(Lnet/minecraft/item/ItemStack;I)V"))
    private void caveborn$solarHornCooldown(Args args) {
        if (SolarInfusionSystem.isInfused(args.get(0))) args.set(1, SolarHornAbility.COOLDOWN);
    }

    @Inject(method = "use", at = @At("RETURN"))
    private void caveborn$solarHornWave(World world, PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        ItemStack stack = player.getStackInHand(hand);
        if (world instanceof ServerWorld server && cir.getReturnValue().isAccepted() && SolarInfusionSystem.isInfused(stack)) {
            SolarHornAbility.cast(server, player, stack);
        }
    }
}
