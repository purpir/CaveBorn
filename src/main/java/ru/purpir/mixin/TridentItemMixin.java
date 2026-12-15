package ru.purpir.mixin;

import net.minecraft.item.ItemStack;
import net.minecraft.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import ru.purpir.enchantment.SolarAwakening;

@Mixin(TridentItem.class)
public class TridentItemMixin {
    @ModifyArgs(
        method = "onStoppedUsing",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/projectile/ProjectileEntity;spawnWithVelocity(Lnet/minecraft/entity/projectile/ProjectileEntity$ProjectileCreator;Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/LivingEntity;FFF)Lnet/minecraft/entity/projectile/ProjectileEntity;"
        )
    )
    private void caveborn$boostSolarTridentThrow(Args args) {
        // This is the split projectile stack. The player's hand may already be empty.
        ItemStack thrown = args.get(2);
        if (!SolarAwakening.supports(thrown)) {
            return;
        }

        int rank = SolarAwakening.rank(thrown);
        float speed = args.get(5);
        args.set(5, speed * (rank == 3 ? 2.5F : rank > 0 ? 1.5F : 1.25F));
        if (rank == 3) {
            float divergence = args.get(6);
            args.set(6, divergence / 3.0F);
        }
    }
}
