package ru.purpir.client.render;

import net.minecraft.block.Blocks;
import net.minecraft.client.render.*;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ru.purpir.city.CityGate;
import ru.purpir.city.CityGate.Layout;

import java.util.WeakHashMap;

public final class CityGateRenderer implements BlockEntityRenderer<CityGate.Motor, CityGateRenderer.State> {
    private final BlockRenderManager models;
    private final WeakHashMap<CityGate.Motor, Motion> motions = new WeakHashMap<>();

    public CityGateRenderer(BlockEntityRendererFactory.Context context) {
        models = context.renderManager();
    }

    // Advance on the client clock. A late server packet must not rewind the gate every tick.
    private static final class Motion {
        private double time = Double.NaN;
        private float step;
        private boolean rising;

        float sample(double now, int serverStep, boolean up, int travel) {
            double elapsed = now - time;
            if (Double.isNaN(time) || elapsed < 0 || elapsed > 4 || rising != up) {
                step = serverStep;
            } else {
                int direction = up ? 1 : -1;
                // The server reports whole ticks. Keep a steady speed throughout that tick,
                // then correct only the drift outside it, without stepping backwards.
                float remaining = (serverStep - step) * direction;
                float error = remaining - (float)elapsed;
                float drift = error - Math.clamp(error, -1, 0);
                double rate = Math.clamp(1 + drift * .2, .75, 1.25);
                step += direction * Math.min(elapsed * rate, Math.max(0, remaining + 2));
            }
            rising = up;
            time = now;
            float distance = Math.clamp(step, 0, travel);
            // Ease through the first and last two ticks without shifting the rest of the stroke.
            float edge = Math.min(distance, travel - distance);
            if (edge < 2) {
                float t = edge / 2;
                float eased = edge * t * (2 - t);
                distance = distance < 2 ? eased : travel - eased;
            }
            return distance / CityGate.SPEED;
        }
    }

    public static final class State extends BlockEntityRenderState {
        float lift;
        Layout layout;
        Sprite bars;
        final int[] lights = new int[Layout.HALL.trackHeight * Layout.HALL.width];
        final int[] columns = new int[Layout.HALL.width];
    }

    @Override public State createRenderState() { return new State(); }
    @Override public boolean rendersOutsideBoundingBox() { return true; }

    @Override public void updateRenderState(CityGate.Motor motor, State state, float delta, Vec3d camera,
                                             ModelCommandRenderer.CrumblingOverlayCommand overlay) {
        BlockEntityRenderer.super.updateRenderState(motor, state, delta, camera, overlay);
        var world = motor.getWorld();
        if (!CityGate.moving(state.blockState) || world == null) {
            motions.remove(motor);
            state.layout = null;
            return;
        }
        Layout gate = state.layout = CityGate.layout(state.blockState);
        state.bars = models.getModel(gate.bars).particleSprite();
        state.lift = motions.computeIfAbsent(motor, key -> new Motion()).sample(world.getTime() + (double)delta,
            state.blockState.get(CityGate.STEP), state.blockState.get(CityGate.RISING), gate.travel);
        for (int i = 0; i < gate.width; i++) {
            state.columns[i] = motor.column(i);
            for (int y = (int)state.lift; y < gate.trackHeight; y++) {
                var pos = gate.cell(motor.getPos(), i, y);
                state.lights[y * gate.width + i] = WorldRenderer.getLightmapCoordinates(world, pos);
            }
        }
    }

    @Override public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                 CameraRenderState camera) {
        Layout gate = state.layout;
        if (gate == null || state.lift >= gate.height) return;
        matrices.push();
        if (gate == Layout.EAST) {
            matrices.translate(gate.x + .5, 0, gate.z + gate.width);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90));
        } else {
            // The lifting chains wind into the three pulleys as the panel rises past the guides.
            for (int i = 0; i < gate.width; i++) {
                if (!CityGate.chainColumn(i) || state.columns[i] == 0) continue;
                for (float y = gate.height + state.lift; y < gate.trackHeight; y++) {
                    matrices.push();
                    matrices.translate(gate.x + i, y, gate.z);
                    matrices.scale(1, Math.min(1, gate.trackHeight - y), 1);
                    queue.submitBlock(matrices, Blocks.IRON_CHAIN.getDefaultState(),
                        state.lights[(int)y * gate.width + i], OverlayTexture.DEFAULT_UV, 0);
                    matrices.pop();
                }
            }
            matrices.translate(gate.x, 0, gate.z + .5);
        }
        queue.submitCustom(matrices, RenderLayer.getEntityCutoutNoCull(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE),
            (entry, out) -> draw(entry, out, state));
        matrices.pop();
    }

    // A continuous two-sided grille, without the end caps of individually rendered block models.
    private static void draw(MatrixStack.Entry entry, VertexConsumer out, State state) {
        Sprite sprite = state.bars;
        int width = state.layout.width;
        for (int row = 0; row < state.layout.height && row + state.lift < state.layout.trackHeight; row++) {
            float bottom = row + state.lift;
            float top = Math.min(state.layout.trackHeight, bottom + 1);
            float v = sprite.getFrameV(1 - (top - bottom));
            for (int x = 0; x < width; x++) {
                int column = state.layout == Layout.EAST ? width - 1 - x : x;
                if ((state.columns[column] & (1 << row)) == 0) continue;
                int light = state.lights[(int)bottom * width + column];
                vertex(entry, out, x, bottom, 0, sprite.getMinU(), sprite.getMaxV(), light);
                vertex(entry, out, x+1, bottom, 0, sprite.getMaxU(), sprite.getMaxV(), light);
                vertex(entry, out, x+1, top, 0, sprite.getMaxU(), v, light);
                vertex(entry, out, x, top, 0, sprite.getMinU(), v, light);
                // One horizontal edge per row. The top row is clipped at the lintel.
                float edge = 1/16f;
                vertex(entry, out, x, bottom, -edge, sprite.getFrameU(.5f-edge), sprite.getMinV(), light);
                vertex(entry, out, x, bottom, edge, sprite.getFrameU(.5f+edge), sprite.getMinV(), light);
                vertex(entry, out, x+1, bottom, edge, sprite.getFrameU(.5f+edge), sprite.getMaxV(), light);
                vertex(entry, out, x+1, bottom, -edge, sprite.getFrameU(.5f-edge), sprite.getMaxV(), light);
                if (state.layout == Layout.HALL && (x == 0 || x == width - 1)) {
                    // Finish each outer edge against the column, never between moving columns.
                    float side = x == 0 ? 0 : width;
                    vertex(entry, out, side, bottom, -edge, sprite.getFrameU(.5f-edge), sprite.getMaxV(), light);
                    vertex(entry, out, side, bottom, edge, sprite.getFrameU(.5f+edge), sprite.getMaxV(), light);
                    vertex(entry, out, side, top, edge, sprite.getFrameU(.5f+edge), v, light);
                    vertex(entry, out, side, top, -edge, sprite.getFrameU(.5f-edge), v, light);
                }
            }
        }
    }

    private static void vertex(MatrixStack.Entry entry, VertexConsumer out, float x, float y, float z,
                               float u, float v, int light) {
        out.vertex(entry, x, y, z).color(-1).texture(u, v).overlay(OverlayTexture.DEFAULT_UV)
            .light(light).normal(entry, 0, z == 0 ? 0 : 1, z == 0 ? 1 : 0);
    }
}
