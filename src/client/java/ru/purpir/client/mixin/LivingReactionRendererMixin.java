package ru.purpir.client.mixin;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.client.render.ReactionRenderer;
import ru.purpir.client.render.BloodMoonRenderer;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingReactionRendererMixin {
    private static final String CAVEBORN_RENDER = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;"
        + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
        + "Lnet/minecraft/client/render/state/CameraRenderState;)V";
    @Shadow protected EntityModel<LivingEntityRenderState> model;

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V",
        at = @At("TAIL"))
    private void caveborn$extract(LivingEntity entity, LivingEntityRenderState state, float delta, CallbackInfo ci) {
        ReactionRenderer.extract(entity, state, delta);
        BloodMoonRenderer.extract(entity, ReactionRenderer.pose(state));
    }

    @ModifyVariable(method = CAVEBORN_RENDER, at = @At("HEAD"), argsOnly = true)
    private LivingEntityRenderState caveborn$pose(LivingEntityRenderState state) {
        return ReactionRenderer.pose(state);
    }

    @Inject(method = CAVEBORN_RENDER, at = @At("HEAD"))
    private void caveborn$bubbles(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                  CameraRenderState camera, CallbackInfo ci) {
        ReactionRenderer.bubbles(state, matrices, queue, camera);
    }

    @Inject(method = CAVEBORN_RENDER,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;pop()V"))
    private void caveborn$render(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                 CameraRenderState camera, CallbackInfo ci) {
        ReactionRenderer.render(model, state, matrices, queue);
        BloodMoonRenderer.eyes(model, state, matrices, queue);
    }
}
