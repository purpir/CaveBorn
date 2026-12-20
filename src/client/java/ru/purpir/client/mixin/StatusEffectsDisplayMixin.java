package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.StatusEffectsDisplay;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StatusEffectsDisplay.class)
abstract class StatusEffectsDisplayMixin {
    @Unique private static final int TEXT_OFFSET = 28;
    @Unique private static final int RIGHT_PADDING = 6;
    @Unique private static final int BORDER = 4;

    @Shadow @Final private HandledScreen<?> parent;

    @Shadow
    private Text getStatusEffectDescription(StatusEffectInstance effect) {
        throw new AssertionError();
    }

    @WrapOperation(method = "drawStatusEffectBackgrounds", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void caveborn$fitBackground(DrawContext context, RenderPipeline pipeline, Identifier texture,
                                        int x, int y, int width, int height, Operation<Void> original,
                                        @Local StatusEffectInstance effect) {
        int nameWidth = parent.getTextRenderer().getWidth(getStatusEffectDescription(effect));
        int targetWidth = Math.min(TEXT_OFFSET + nameWidth + RIGHT_PADDING, context.getScaledWindowWidth() - x);
        if (targetWidth <= width) {
            original.call(context, pipeline, texture, x, y, width, height);
            return;
        }

        // Repeat only the flat middle of the sprite so the corners stay pixel-perfect.
        int left = width - BORDER;
        context.drawGuiTexture(pipeline, texture, width, height, 0, 0, x, y, left, height);
        int remaining = targetWidth - left;
        while (remaining > width - BORDER) {
            int middle = width - 2 * BORDER;
            context.drawGuiTexture(pipeline, texture, width, height, BORDER, 0, x + left, y, middle, height);
            left += middle;
            remaining -= middle;
        }
        context.drawGuiTexture(pipeline, texture, width, height, width - remaining, 0, x + left, y, remaining, height);
    }

    @WrapOperation(method = "drawStatusEffectDescriptions", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;III)V"))
    private void caveborn$fitName(DrawContext context, TextRenderer renderer, Text name, int x, int y, int color,
                                  Operation<Void> original) {
        int available = context.getScaledWindowWidth() - x - RIGHT_PADDING;
        int width = renderer.getWidth(name);
        if (width <= available) {
            original.call(context, renderer, name, x, y, color);
            return;
        }

        float scale = (float) available / width;
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y + renderer.fontHeight * (1 - scale) / 2);
        matrices.scale(scale, scale);
        original.call(context, renderer, name, 0, 0, color);
        matrices.popMatrix();
    }
}
