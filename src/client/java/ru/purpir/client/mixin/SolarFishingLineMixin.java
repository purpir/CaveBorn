package ru.purpir.client.mixin;

import net.minecraft.client.render.entity.FishingBobberEntityRenderer;
import net.minecraft.client.render.entity.state.FishingBobberEntityState;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.client.render.SolarCastRenderer;
import ru.purpir.event.SolarArsenal;

@Mixin(FishingBobberEntityRenderer.class)
public class SolarFishingLineMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/projectile/FishingBobberEntity;Lnet/minecraft/client/render/entity/state/FishingBobberEntityState;F)V",
        at = @At("TAIL"))
    private void caveborn$replaceLine(FishingBobberEntity hook, FishingBobberEntityState state, float delta, CallbackInfo ci) {
        if (!hook.hasAttached(SolarArsenal.HARPOON)) return;
        // Keep the vanilla rod tip, including swing, perspective and FOV corrections.
        state.setData(SolarCastRenderer.CHAIN_OFFSET, state.pos);
        state.pos = Vec3d.ZERO;
    }
}
