package ru.purpir.client.render;

import net.minecraft.client.render.*;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;

import static net.minecraft.util.math.MathHelper.*;
import static ru.purpir.client.render.ReactionRenderer.vertex;

/** World-space effects, independent of the model's pose and the client's particle density. */
final class LunarRenderer {
    static final RenderLayer LIGHT = RenderLayer.getEntityTranslucentEmissive(
        Identifier.ofVanilla("textures/block/snow.png"));

    private LunarRenderer() {}

    static void render(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                       CameraRenderState camera, float time, float blast, boolean boiling, boolean rooted) {
        boolean charging = blast >= -40 && blast < 0;
        float size = charging ? .20f - .0085f * blast : .225f;
        float clearance = .22f + clamp((state.height - 1.8f) * .18f, 0f, .2f);
        float height = state.height + size + clearance + .045f * sin(time * .105f);
        matrices.push();
        matrices.translate(0, height, 0);
        matrices.multiply(new Quaternionf().rotationY(time * .045f)
            .rotateX(.24f * sin(time * .061f)).rotateZ(.58f + .1f * sin(time * .048f)));
        matrices.scale(size, size, size);
        queue.submitCustom(matrices, CrescentModel.LAYER, CrescentModel::draw);
        matrices.pop();
        queue.submitCustom(matrices, LIGHT, (entry, out) -> {
            var halo = entry.copy();
            halo.translate(0, height, 0);
            halo.rotate(camera.orientation);
            float orbit = size * 1.34f;
            disc(out, halo, size * 1.6f, charging ? 0xdfefe6ff : 0x98936bff, 0x006a36ff);
            if (charging) {
                disc(out, halo, size * .82f, 0xffffffff, 0xb7bd9aff);
                for (int i = 0; i < 3; i++) {
                    var path = entry.copy();
                    path.translate(0, height, 0);
                    path.rotate(new Quaternionf().rotationY(time * .06f + i * TAU / 3).rotateX(.8f));
                    ring(out, path, orbit, .022f, 0xfffcf8ff, 0x88af78ff);
                }
            }
            for (int i = 0; i < 4; i++) {
                float a = time * .056f + i * HALF_PI;
                var point = entry.copy();
                point.translate(orbit * cos(a), height + orbit * .45f * sin(a + .7f), orbit * sin(a));
                point.rotate(camera.orientation);
                star(out, point, .036f + .017f * sin(time * .17f + i * 1.7f));
            }
            if (time < 13 || blast >= 0 && blast < 14) {
                boolean shock = blast >= 0 && blast < 14;
                float t = clamp((shock ? blast : time) / 14, 0, 1);
                var wave = entry.copy();
                wave.translate(0, shock ? .72f : state.height * t, 0);
                float r = shock ? .32f + 4f * t : state.width * .62f + .25f;
                int alpha = (int) (255 * (1 - t * t)) << 24;
                ring(out, wave, r, shock ? .15f : .042f, alpha | 0xffffff, alpha | 0x9c5eff);
                if (shock) ring(out, wave, r * .86f, .046f, alpha | 0xb298ff, alpha | 0xf3eeff);
            }
            if (boiling || rooted) {
                var base = entry.copy();
                base.translate(0, .04f, 0);
                float r = state.width * .6f + .16f;
                for (int i = 0; i < 2; i++) {
                    float t = (time * .04f + .5f * i) % 1;
                    int alpha = (int) (215 * (1 - t)) << 24;
                    ring(out, base, r * (.6f + .5f * t), .075f, alpha | 0x9752ff, alpha | 0xf9eaff);
                }
                if (rooted) for (int i = 0; i < 10; i++) {
                    var shard = base.copy();
                    float a = i * TAU / 10;
                    shard.translate(r * cos(a), 0, r * sin(a));
                    shard.rotate(new Quaternionf().rotationY(-a).rotateX(HALF_PI).rotateY(.34f));
                    ReactionRenderer.crystal(out, shard, .12f, .08f, -.08f, -.41f - .12f * (i % 2),
                        0xff5124a1, 0xffaa73ff, 0xfffbf4ff);
                }
            }
        });
    }

    private static void disc(VertexConsumer out, MatrixStack.Entry m, float r, int inner, int outer) {
        for (int i = 0; i < 24; i++) {
            float a = i * TAU / 24, b = (i + 1) * TAU / 24;
            vertex(out, m, 0, 0, -.024f, inner);
            vertex(out, m, r * cos(a), r * sin(a), -.024f, outer);
            vertex(out, m, r * cos(b), r * sin(b), -.024f, outer);
            vertex(out, m, 0, 0, -.024f, inner);
        }
    }

    private static void ring(VertexConsumer out, MatrixStack.Entry m, float r, float width, int inner, int outer) {
        for (int i = 0; i < 48; i++) {
            float a = i * TAU / 48, b = (i + 1) * TAU / 48;
            vertex(out, m, (r - width) * cos(a), 0, (r - width) * sin(a), inner);
            vertex(out, m, r * cos(a), 0, r * sin(a), outer);
            vertex(out, m, r * cos(b), 0, r * sin(b), outer);
            vertex(out, m, (r - width) * cos(b), 0, (r - width) * sin(b), inner);
        }
    }

    static void star(VertexConsumer out, MatrixStack.Entry m, float size) {
        for (int j = 0; j < 4; j++) {
            float a = j * HALF_PI, b = a + HALF_PI;
            vertex(out, m, 0, 0, 0, 0xffffffff);
            vertex(out, m, size * cos(a), size * sin(a), 0, 0xffe6ceff);
            vertex(out, m, size * .31f * cos(a + PI / 4), size * .31f * sin(a + PI / 4), 0, 0xffffffff);
            vertex(out, m, size * cos(b), size * sin(b), 0, 0xffe6ceff);
        }
    }
}
