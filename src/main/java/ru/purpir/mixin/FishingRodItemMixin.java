package ru.purpir.mixin;

import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.FishingRodItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarArsenal;

@Mixin(FishingRodItem.class)
public class FishingRodItemMixin {
    @ModifyArgs(method = "use", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/entity/projectile/ProjectileEntity;spawn(Lnet/minecraft/entity/projectile/ProjectileEntity;Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/item/ItemStack;)Lnet/minecraft/entity/projectile/ProjectileEntity;"))
    private void caveborn$launch(Args args) {
        if (!SolarInfusionSystem.isInfused(args.get(2))) return;
        FishingBobberEntity hook = args.get(0);
        hook.setAttached(SolarArsenal.HARPOON, true);
        hook.setVelocity(hook.getVelocity().multiply(2));
    }
}
