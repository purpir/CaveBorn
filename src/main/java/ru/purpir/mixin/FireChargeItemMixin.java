package ru.purpir.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.FireChargeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarNova;

@Mixin(FireChargeItem.class)
public abstract class FireChargeItemMixin extends Item {
    protected FireChargeItemMixin(Settings settings) { super(settings); }

    @Inject(method = "useOnBlock", at = @At("HEAD"), cancellable = true)
    private void caveborn$launchInsteadOfIgniting(ItemUsageContext context, CallbackInfoReturnable<ActionResult> cir) {
        if (SolarInfusionSystem.isInfused(context.getStack())) cir.setReturnValue(ActionResult.PASS);
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        var stack = player.getStackInHand(hand);
        if (!SolarInfusionSystem.isInfused(stack)) return super.use(world, player, hand);
        if (player.isSpectator() || player.getItemCooldownManager().isCoolingDown(stack)) return ActionResult.FAIL;
        if (world instanceof ServerWorld server) SolarNova.launch(server, player, stack);
        return ActionResult.SUCCESS;
    }
}
