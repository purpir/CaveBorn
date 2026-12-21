package ru.purpir.client.render;

import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ru.purpir.block.entity.EnrichmentTableBlockEntity;

public final class EnrichmentTableRenderer implements BlockEntityRenderer<EnrichmentTableBlockEntity, EnrichmentTableRenderer.State> {
    private static final RenderLayer LIGHT = RenderLayer.getEntityTranslucentEmissive(
        Identifier.of("caveborn", "textures/gui/elemental/white.png"));
    private static final int[] COLORS = {0xfff9d690, 0xff57edef, 0xffffbb49, 0xffc7bcff, 0xffff5369};
    private final ItemModelManager models;

    public EnrichmentTableRenderer(BlockEntityRendererFactory.Context context) {
        models = context.itemModelManager();
    }

    public static int slotColor(int slot) { return COLORS[slot]; }

    public static final class State extends BlockEntityRenderState {
        final ItemRenderState item = new ItemRenderState();
        double time;
    }

    @Override public State createRenderState() { return new State(); }
    @Override public int getRenderDistance() { return 32; }

    @Override
    public void updateRenderState(EnrichmentTableBlockEntity table, State state, float delta, Vec3d camera,
                                  ModelCommandRenderer.CrumblingOverlayCommand overlay) {
        BlockEntityRenderer.super.updateRenderState(table, state, delta, camera, overlay);
        var world = table.getWorld();
        if (world == null || table.displayStack().isEmpty()) {
            state.item.clear();
            return;
        }
        state.time = world.getTime() + (double) delta;
        models.clearAndUpdate(state.item, table.displayStack(), ItemDisplayContext.NONE, world, null, 0);
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera) {
        if (state.item.isEmpty()) return;
        double time = state.time;
        double height = .46 + .035 * Math.sin(time * .11);
        matrices.push();
        matrices.translate(.5, 1, .5);
        queue.submitCustom(matrices, LIGHT, (entry, out) -> beams(new Facet(entry, out), time, height));
        matrices.translate(0, height, 0);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) (time * 1.8 % 360)));
        matrices.scale(.46f, .46f, .46f);
        state.item.render(matrices, queue, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0);
        matrices.pop();
    }

    private static void beams(Facet light, double time, double height) {
        Vec3d focus = new Vec3d(0, height - .14, 0);
        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 2;
            Vec3d origin = new Vec3d(.39 * Math.sin(angle), .045, -.39 * Math.cos(angle));
            int color = slotColor(i + 1);
            int halo = (color & 0x00ffffff) | 0x38000000;
            light.gem(origin, .042, .045, 0xffffffff, color);
            light.rod(origin, focus, .037, .025, halo, halo);
            light.rod(origin, focus, .012, .008, color, 0xfff9fcff);

            double pulse = (time / 19 + i * .25) % 1;
            Vec3d spark = origin.lerp(focus, pulse);
            light.gem(spark, .023, .034, 0xffffffff, color);

            // Motes spiral upward and fade away above the floating item.
            double phase = (time / 40 + i * .25) % 1;
            double turn = angle + time * .052;
            double radius = .28 + .06 * Math.sin(phase * Math.PI);
            double size = .021 * Math.sin(phase * Math.PI);
            light.gem(new Vec3d(radius * Math.cos(turn), .12 + phase * .69, radius * Math.sin(turn)),
                size, size * 1.7, 0xffffffff, color);
        }
        light.gem(focus, .04, .055, 0xffffffff, slotColor(0));
    }
}
