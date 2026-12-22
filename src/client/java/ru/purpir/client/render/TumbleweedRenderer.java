package ru.purpir.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;
import ru.purpir.entity.ModEntities;
import ru.purpir.entity.TumbleweedEntity;

public final class TumbleweedRenderer extends EntityRenderer<TumbleweedEntity, TumbleweedRenderer.State> {
    private static final RenderLayer LAYER = RenderLayer.getEntitySolid(
        Identifier.of("caveborn", "textures/gui/elemental/white.png"));
    private static final TumbleweedModel GOLD = new TumbleweedModel(73,
        0xff79451f, 0xffae6d31, 0xffd5974e, 0xffedbd71, 0xffffdf93);
    private static final TumbleweedModel RED = new TumbleweedModel(142,
        0xff68211a, 0xffa53320, 0xffce4926, 0xffef6735, 0xffffac58);

    public static final class State extends EntityRenderState {
        final Quaternionf rotation = new Quaternionf();
        TumbleweedModel model;
    }

    public TumbleweedRenderer(EntityRendererFactory.Context context) {
        super(context);
        shadowRadius = 0.34f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(TumbleweedEntity entity, State state, float tickProgress) {
        super.updateRenderState(entity, state, tickProgress);
        state.model = entity.getType() == ModEntities.RED_TUMBLEWEED ? RED : GOLD;
        entity.interpolateRotation(tickProgress, state.rotation);
        state.rotation.rotateY(entity.getId() * 2.4f);
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera) {
        matrices.push();
        matrices.translate(0, state.height * 0.5f, 0);
        matrices.multiply(state.rotation);
        queue.submitCustom(matrices, LAYER, (entry, vertices) ->
            state.model.draw(entry, vertices, state.light, state.squaredDistanceToCamera < 18 * 18));
        matrices.pop();
        super.render(state, matrices, queue, camera);
    }
}
