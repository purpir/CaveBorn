package ru.purpir.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class WingMotionTest {
    private static class Capture extends OrderedRenderCommandQueueImpl {
        Matrix4f transform;
        @Override public void submitCustom(MatrixStack matrices, RenderLayer layer, Custom draw) {
            if (layer == Facet.LAYER) transform = new Matrix4f(matrices.peek().getPositionMatrix());
        }
    }

    public static void run(MinecraftClient client) {
        var player = client.player;
        var renderer = (PlayerEntityRenderer<?>)client.getEntityRenderDispatcher().getRenderer(player);
        var state = (PlayerEntityRenderState)client.getEntityRenderDispatcher().getAndUpdateRenderState(player, .25f);
        state.displayName = null;
        state.handSwingProgress = 0;
        state.limbSwingAmplitude = 1;
        var previous = new Vector3f();
        float max = 0;
        // Submit real player render commands at 120 fps across the angle wrap, with a running gait.
        for (int i = 0; i <= 120; i++) {
            state.bodyYaw = 120 + i;
            if (state.bodyYaw > 180) state.bodyYaw -= 360;
            state.age = player.age + i / 6f;
            state.limbSwingAnimationProgress = i / 6f;
            var queue = new Capture();
            renderer.render(state, new MatrixStack(), queue, new CameraRenderState());
            if (queue.transform == null) throw new AssertionError("missing wings");
            var tip = queue.transform.transformPosition(new Vector3f(2.28f, .88f, -.65f));
            float step = tip.distance(previous);
            if (i > 0) {
                if (step < .03 || step > .05) throw new AssertionError("discontinuous wing turn " + step);
                max = Math.max(max, step);
            }
            previous = tip;
        }
        System.out.println("ARMOR PASS 121 moving wing poses, max turn step " + max);
        var opening = new WandererWings.Fold(0, 0, 0, true);
        for (int fps : new int[]{30, 60, 120, 144}) {
            double frame = 20d / fps;
            for (double landing = frame; landing < 15; landing += frame) {
                var closing = opening.reverse(landing);
                double h = .00001;
                double before = (opening.at(landing) - opening.at(landing-h)) / h;
                double after = (closing.at(landing+h) - closing.at(landing)) / h;
                if (Math.abs(before - after) > .00001 ||
                    Math.abs(opening.at(landing) - closing.at(landing)) > 1e-8)
                    throw new AssertionError("jump at early landing");
                for (double t = landing; t < landing+35; t += frame) {
                    if (closing.at(t) < 0 || closing.at(t) > 1 ||
                        Math.abs(closing.at(t+frame)-closing.at(t)) > .19*frame)
                        throw new AssertionError("uneven fold");
                }
            }
        }
        System.out.println("ARMOR PASS early landing continuity at 30/60/120/144 fps");
    }
}
