package ru.purpir.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.Caveborn;

import static java.lang.Math.*;

/** Shared amber glow and eight-point glints for the solar key and altar. */
abstract class GoldenLight {
    static final int GOLD = 0xffb32b, AMBER = 0xff6812, WHITE = 0xfffce5;
    private final VertexConsumer out;
    private final MatrixStack.Entry matrix;

    GoldenLight(VertexConsumer out, MatrixStack.Entry matrix) {
        this.out = out;
        this.matrix = matrix;
    }

    static RenderLayer layer(String name, DepthTestFunction depth) {
        return layer(name, depth, BlendFunction.TRANSLUCENT);
    }

    static RenderLayer layer(String name, DepthTestFunction depth, BlendFunction blend) {
        var pipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(Identifier.of(Caveborn.MOD_ID, "pipeline/" + name))
            .withBlend(blend).withCull(false).withDepthWrite(false)
            .withDepthTestFunction(depth).build());
        return RenderLayer.of(name, 65536, pipeline, RenderLayer.MultiPhaseParameters.builder().build(false));
    }

    final void spark(Vec3d center, double size, double angle, double fade) {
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

    final void strip(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, double inner, double outer) {
        vertex(a, rgb, inner);
        vertex(b, rgb, inner);
        vertex(c, rgb, outer);
        vertex(d, rgb, outer);
    }

    final void vertex(Vec3d p, int rgb, double alpha) {
        out.vertex(matrix, (float)p.x, (float)p.y, (float)p.z).color(rgb | (int)(alpha * 255) << 24);
    }
}
