package ru.purpir.client.render;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.BatchingRenderCommandQueue;
import net.minecraft.client.render.command.ModelCommandRenderer.CrumblingOverlayCommand;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.item.ItemRenderState.Glint;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;

import java.util.List;

/** Reuse the item's transformed geometry for a separate, depth-matched solar pass. */
public final class SolarGlintQueue extends OrderedRenderCommandQueueImpl {
    private final OrderedRenderCommandQueueImpl target;

    public SolarGlintQueue(OrderedRenderCommandQueueImpl target) {
        this.target = target;
    }

    @Override
    public BatchingRenderCommandQueue getBatchingQueue(int order) {
        return target.getBatchingQueue(order);
    }

    @Override
    public void submitItem(MatrixStack matrices, ItemDisplayContext context, int light, int overlay, int outline,
                           int[] tints, List<BakedQuad> quads, RenderLayer layer, Glint glint) {
        target.submitItem(matrices, context, light, overlay, outline, tints, quads, layer, Glint.NONE);
        if (glint != Glint.NONE) {
            RenderLayer vanilla = ItemRenderer.getGlintRenderLayers(layer, true, true).getLast();
            target.submitItem(matrices, context, light, overlay, 0, tints, quads, SolarGlint.forLayer(vanilla), Glint.NONE);
        }
    }

    // Tridents and plain shields use model parts. A patterned shield uses a whole model for its face.
    @Override
    public void submitModelPart(ModelPart part, MatrixStack matrices, RenderLayer layer, int light, int overlay,
                                Sprite sprite, boolean sheeted, boolean glint, int color,
                                CrumblingOverlayCommand crumbling, int outline) {
        target.submitModelPart(part, matrices, layer, light, overlay, sprite, sheeted, false, color, crumbling, outline);
        if (glint) {
            target.submitModelPart(part, matrices, sheeted ? SolarGlint.ITEM : SolarGlint.ENTITY, light, overlay,
                sprite, sheeted, false, color, null, 0);
        }
    }

    @Override
    public <S> void submitModel(Model<? super S> model, S state, MatrixStack matrices, RenderLayer layer,
                                int light, int overlay, int color, Sprite sprite, int outline,
                                CrumblingOverlayCommand crumbling) {
        RenderLayer solar = SolarGlint.forLayer(layer);
        target.submitModel(model, state, matrices, solar != null ? solar : layer, light, overlay, color, sprite, outline, crumbling);
    }
}
