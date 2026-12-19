package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.purpir.client.SolarZincKnifeClientCombo;
import ru.purpir.client.render.FireflyParticles;
import ru.purpir.item.ModItems;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @Shadow
    public ClientPlayerEntity player;

    @Shadow
    public HitResult crosshairTarget;

    // Let vanilla send the normal entity interaction, without enlarging the target for attacks.
    @WrapMethod(method = "doItemUse")
    private void caveborn$aimJarAtGlow(Operation<Void> original) {
        if (player == null || crosshairTarget == null || !player.isHolding(ModItems.JAR)) {
            original.call();
            return;
        }
        HitResult saved = crosshairTarget;
        float tick = MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false);
        crosshairTarget = FireflyParticles.targetGlow(player, saved, tick);
        try {
            original.call();
        } finally {
            crosshairTarget = saved;
        }
    }

    @Redirect(
        method = "doAttack",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;swingHand(Lnet/minecraft/util/Hand;)V"
        )
    )
    private void caveborn$useOffhandSwingForSecondZincKnifeHit(ClientPlayerEntity player, Hand hand) {
        if (this.player == player && SolarZincKnifeClientCombo.shouldSwingOffhand(player, this.crosshairTarget)) {
            player.swingHand(Hand.OFF_HAND);
            return;
        }

        player.swingHand(hand);
    }
}
