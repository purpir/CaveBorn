package ru.purpir.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.Caveborn;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;
import static ru.purpir.event.SolarRustedMinerKeyHandler.*;

public final class MinerKeyRenderer {
    private static final double HEIGHT = 256;
    private static final int GOLD = 0xffb32b, AMBER = 0xff6812, WHITE = 0xfffce5;
    private static final RenderLayer LOCAL = layer("miner_key_local", DepthTestFunction.NO_DEPTH_TEST);
    private static final RenderLayer REMOTE = layer("miner_key", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private record Frame(Vec3d hand, Vec3d sky, double age, boolean local) {}
    private static final RenderStateDataKey<List<Frame>> FRAMES = RenderStateDataKey.create();

    private static RenderLayer layer(String name, DepthTestFunction depth) {
        var pipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(Identifier.of(Caveborn.MOD_ID, "pipeline/" + name))
            .withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(false)
            .withDepthTestFunction(depth).build());
        return RenderLayer.of(name, 65536, pipeline, RenderLayer.MultiPhaseParameters.builder().build(false));
    }

    public static void register() {
        WorldRenderEvents.END_EXTRACTION.register(MinerKeyRenderer::extract);
        WorldRenderEvents.AFTER_ENTITIES.register(MinerKeyRenderer::render);
    }

    private static void extract(WorldExtractionContext ctx) {
        var frames = new ArrayList<Frame>();
        Vec3d camera = ctx.camera().getPos();
        float delta = ctx.tickCounter().getTickProgress(false);
        for (var player : ctx.world().getPlayers()) {
            Call call = player.getAttached(ACTIVE);
            if (call == null || !player.isAlive()) continue;
            double age = ctx.world().getTime() - call.start() + delta;
            if (age < 0 || age >= ANSWER_TICK) continue;
            Vec3d hand = age < RETURN_TICK ? call.origin() : handPosition(player, delta, call.right());
            Vec3d sky = call.origin().add(0, HEIGHT, 0);
            frames.add(new Frame(hand.subtract(camera), sky.subtract(camera), age,
                player == MinecraftClient.getInstance().player));
        }
        ctx.worldState().setData(FRAMES, frames);
    }

    private static void render(WorldRenderContext ctx) {
        for (Frame frame : ctx.worldState().getDataOrDefault(FRAMES, List.of())) {
            // Only the caster sees the signal through a cave ceiling.
            var buffer = ctx.consumers().getBuffer(frame.local ? LOCAL : REMOTE);
            var matrix = ctx.matrices().peek().copy();
            if (frame.local) {
                // Preserve angular size while keeping the spark inside short view distances.
                matrix.scale(.25f, .25f, .25f);
            }
            new MinerKeyRenderer(buffer, matrix).draw(frame);
        }
    }

    private final VertexConsumer out;
    private final MatrixStack.Entry matrix;

    private MinerKeyRenderer(VertexConsumer out, MatrixStack.Entry matrix) {
        this.out = out;
        this.matrix = matrix;
    }

    private void draw(Frame f) {
        boolean returning = f.age >= RETURN_TICK;
        double t = returning ? (ANSWER_TICK - f.age) / (ANSWER_TICK - RETURN_TICK) : min(1, f.age / SPARK_TICK);
        // Give the first few blocks as much screen time as the distant part of the flight.
        double height = returning ? 1.25 * t + (HEIGHT - 1.25) * pow(t, 6) : expm1(log1p(HEIGHT) * t);
        Vec3d head = f.hand.lerp(f.sky, height / HEIGHT);
        double fade = returning ? min(1, (f.age - RETURN_TICK) / 2) : min(1, (SPARK_TICK + 6 - f.age) / 6);
        if (fade > 0) {
            Vec3d tail = returning ? f.sky : f.hand;
            beam(tail, head, fade, f.age);
            double size = min(.16 + height * .028, head.length() * .14);
            spark(head, size, f.age * .13, fade);
        }
        if (f.age >= SPARK_TICK && !returning) {
            double age = f.age - SPARK_TICK;
            double glow = min(1, age / 3) * min(1, (RETURN_TICK - f.age) / 7);
            double size = (19 + 2 * sin(age * .63) + 10 * exp(-age * .25)) * sqrt(glow);
            spark(f.sky, size, age * .045, glow);
        }
    }

    private void beam(Vec3d a, Vec3d b, double fade, double age) {
        Vec3d side = a.crossProduct(b).normalize();
        if (side.lengthSquared() < .5) return;
        // A narrow white filament, gold edge and two soft bands of light.
        Vec3d u = side.multiply(.016 + a.length() * .0016);
        Vec3d v = side.multiply(.016 + b.length() * .0016);
        for (int sign = -1; sign <= 1; sign += 2) {
            strip(a, b, b.add(v.multiply(sign * 8)), a.add(u.multiply(sign * 8)), AMBER, .32 * fade, 0);
            strip(a, b, b.add(v.multiply(sign * 3)), a.add(u.multiply(sign * 3)), GOLD, .8 * fade, 0);
        }
        strip(a.add(u), b.add(v), b.subtract(v), a.subtract(u), GOLD, fade, fade);
        u = u.multiply(.45);
        v = v.multiply(.45);
        strip(a.add(u), b.add(v), b.subtract(v), a.subtract(u), WHITE, fade, fade);

        // Distribute the motes logarithmically so they stay visible close to the key.
        Vec3d axis = b.subtract(a).normalize();
        boolean rising = age < RETURN_TICK;
        double length = a.distanceTo(b);
        for (int i = 0; i < 48; i++) {
            double t = (i * .618034 + age * .023) % 1;
            double distance = expm1(log1p(HEIGHT) * (rising ? t : 1 - t));
            if (distance > length) continue;
            double scale = 1 + .065 * distance;
            double offset = (.055 + .12 * (i * .4142 % 1)) * sin(i * 2.4 + age * .13);
            Vec3d center = (rising ? a : b).add(axis.multiply(rising ? distance : -distance))
                .add(side.multiply(scale * offset));
            Vec3d w = side.multiply(.006 * scale);
            Vec3d h = axis.multiply(.036 * scale);
            double light = fade * min(1, (length - distance) * 3);
            vertex(center.subtract(h), GOLD, 0);
            vertex(center.add(w), WHITE, light);
            vertex(center.add(h), GOLD, light);
            vertex(center.subtract(w), WHITE, light);
        }
    }

    private void spark(Vec3d center, double size, double angle, double fade) {
        Vec3d normal = center.normalize();
        Vec3d x = normal.crossProduct(abs(normal.y) > .95 ? new Vec3d(0, 0, 1) : new Vec3d(0, 1, 0)).normalize();
        Vec3d y = normal.crossProduct(x);
        for (int i = 0; i < 32; i++) {
            double a = angle + TAU * i / 32;
            Vec3d dir = x.multiply(cos(a)).add(y.multiply(sin(a)));
            Vec3d next = x.multiply(cos(a + TAU / 32)).add(y.multiply(sin(a + TAU / 32)));
            strip(center, center, center.add(dir.multiply(size)), center.add(next.multiply(size)), AMBER, .8 * fade, 0);
            strip(center, center, center.add(dir.multiply(size * .38)), center.add(next.multiply(size * .38)), GOLD, fade, 0);
            if (i % 4 == 0) {
                Vec3d tip = center.add(dir.multiply(size * (i % 8 == 0 ? 1.25 : .55)));
                Vec3d side = normal.crossProduct(dir).multiply(size * .085);
                strip(center.add(side), center.subtract(side), tip, tip, WHITE, fade, 0);
            }
        }
    }

    private void strip(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, double inner, double outer) {
        vertex(a, rgb, inner);
        vertex(b, rgb, inner);
        vertex(c, rgb, outer);
        vertex(d, rgb, outer);
    }

    private void vertex(Vec3d p, int rgb, double alpha) {
        out.vertex(matrix, (float)p.x, (float)p.y, (float)p.z).color(rgb | (int)(alpha * 255) << 24);
    }
}
