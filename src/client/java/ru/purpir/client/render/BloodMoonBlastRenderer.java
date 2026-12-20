package ru.purpir.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import ru.purpir.Caveborn;
import ru.purpir.event.BloodMoonBlast;

import java.util.ArrayList;
import java.util.List;

import static net.minecraft.util.math.MathHelper.*;

/** Only the explosion origin, tick and radius are sent by the server. */
final class BloodMoonBlastRenderer {
    private record Frame(Vec3d offset, Quaternionf camera, float age, float radius) {}
    private static final RenderStateDataKey<List<Frame>> FRAMES = RenderStateDataKey.create();
    // Test against terrain without letting transparent halos cut holes in one another.
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(Identifier.of(Caveborn.MOD_ID, "pipeline/blood_moon_blast"))
            .withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(false).build());
    private static final RenderLayer LAYER = RenderLayer.of("blood_moon_blast", 65536, PIPELINE,
        RenderLayer.MultiPhaseParameters.builder().build(false));

    static void register() {
        WorldRenderEvents.END_EXTRACTION.register(BloodMoonBlastRenderer::extract);
        WorldRenderEvents.AFTER_ENTITIES.register(BloodMoonBlastRenderer::render);
    }

    private static void extract(WorldExtractionContext context) {
        var clouds = BloodMoonBlast.clouds(context.world());
        if (clouds.isEmpty()) return;
        var frames = new ArrayList<Frame>();
        var camera = context.camera();
        for (var cloud : clouds) {
            Vec3d offset = cloud.center().subtract(camera.getPos());
            float age = context.world().getTime() - cloud.start() + context.tickCounter().getTickProgress(false);
            if (offset.lengthSquared() < 96 * 96 && age >= 0 && age < BloodMoonBlast.DURATION)
                frames.add(new Frame(offset, new Quaternionf(camera.getRotation()), age, cloud.radius()));
        }
        context.worldState().setData(FRAMES, frames);
    }

    private static void render(WorldRenderContext context) {
        for (Frame f : context.worldState().getDataOrDefault(FRAMES, List.of())) {
            var out = context.consumers().getBuffer(LAYER);
            var base = context.matrices().peek().copy();
            base.translate((float)f.offset.x, (float)f.offset.y, (float)f.offset.z);
            // Work in units of one cloud radius. A charged blast has the same silhouette.
            base.scale(f.radius, f.radius, f.radius);
            float fade = Math.min(1, (BloodMoonBlast.DURATION - f.age) / 18);
            if (f.age < 24) burst(out, base, f);
            float growth = Math.min(1, f.age / 10);
            var ground = base.copy();
            ground.translate(0, .027f, 0);
            ground.rotate(new Quaternionf().rotationX(HALF_PI));
            band(out, ground, .82f, 1, 0x00b00024, 0x68ff082b, fade, 0, TAU);
            band(out, ground, .991f, 1, 0xffffb16a, 0xbfff133a, fade, 0, TAU);
            for (int i = 0; i < 3; i++) {
                var plane = base.copy();
                plane.rotate(new Quaternionf().rotationY(i * TAU / 3 + f.age * .014f).rotateX(1.17f));
                float a = i * 2.4f + f.age * .047f;
                band(out, plane, .91f, .99f, 0x00b00024, 0x82ff1831, fade, a, 2.45f);
                band(out, plane, .987f, .995f, 0xffff9771, 0xaaff2244, fade, a, 2.45f);
            }
            embers(out, base, f, fade * growth);
            moon(out, base, f, fade * growth);
        }
    }

    private static void burst(VertexConsumer out, MatrixStack.Entry base, Frame f) {
        float progress = f.age / 24;
        float radius = 1 - (1 - progress) * (1 - progress);
        float fade = 1 - progress;
        var wave = base.copy();
        wave.translate(0, .04f + .2f * progress, 0);
        wave.rotate(new Quaternionf().rotationX(HALF_PI));
        band(out, wave, .56f * radius, 1.15f * radius, 0x00960021, 0xe4ff2239, fade, 0, TAU);
        band(out, wave, 1.15f * radius, 1.19f * radius, 0xfffff9c4, 0xffff5432, fade, 0, TAU);
        // A fan of molten fragments thrown upwards, with trails along their trajectories.
        for (int i = 0; i < 52; i++) {
            var ray = base.copy();
            float a = i * 2.4f;
            float reach = .55f + .51f * (i * .3183f % 1);
            float height = .15f + (i * .75488f % 1);
            ray.rotate(new Quaternionf().rotationY(a));
            float tail = Math.max(0, radius - .34f);
            float y = height * radius - progress * progress * .65f;
            float ty = height * tail - Math.max(0, progress - .19f) * progress * .65f;
            int light = tint(0xffffb577, fade);
            out.vertex(ray, tail * reach, ty, 0).color(0x00ff122d);
            out.vertex(ray, radius * reach, y - .009f, 0).color(light);
            out.vertex(ray, radius * reach, y + .009f, 0).color(light);
            out.vertex(ray, tail * reach, ty + .04f, 0).color(0x00ff122d);
        }
    }

    private static void moon(VertexConsumer out, MatrixStack.Entry base, Frame f, float fade) {
        float y = .18f + .13f * Math.min(f.age / 23, 1) + .019f * sin(f.age * .08f);
        // Fade the disc when walking through it, leaving the edge of the danger zone visible.
        fade *= (float)Math.clamp((f.offset.add(0, y * f.radius, 0).length() / f.radius - .16) * 3, 0, 1);
        if (fade <= 0) return;
        var face = base.copy();
        face.translate(0, y, 0);
        face.rotate(f.camera);
        float size = .146f + .006f * sin(f.age * .16f) + .09f * Math.max(0, 1 - f.age / 18);
        face.scale(size, size, size);
        band(out, face, 1, 2.35f, 0xb4ff0026, 0x00760016, fade, 0, TAU);
        band(out, face, 1, 1.24f, 0xfaff5530, 0x00ff1533, fade, 0, TAU);
        band(out, face, 0, .94f, 0xff300619, 0xffc40824, fade, 0, TAU);
        band(out, face, .94f, 1, 0xffed1421, 0xffffd383, fade, 0, TAU);
        // Asymmetric molten limb and dark lunar seas.
        face.translate(-.11f, .09f, .02f);
        band(out, face, 0, .83f, 0xff300619, 0x70580013, fade, 0, TAU);
        for (int i = 0; i < 10; i++) {
            var crater = face.copy();
            float a = i * 2.4f, r = .23f + .46f * (i * .38f % 1);
            crater.translate(r * cos(a), r * sin(a), .02f);
            band(out, crater, 0, .09f + .045f * (i % 3), 0x990c0312, 0x3030000c, fade, 0, TAU);
        }
        for (int i = 0; i < 4; i++) {
            float a = f.age * .025f + i * HALF_PI;
            band(out, face, 1.39f, 1.414f, 0xffffab65, 0x9fff163e, fade, a, 1.18f);
        }
    }

    private static void embers(VertexConsumer out, MatrixStack.Entry base, Frame f, float fade) {
        int count = f.offset.lengthSquared() < 48 * 48 ? 164 : 48;
        for (int i = 0; i < count; i++) {
            float t = (i * .75488f + f.age * (.009f + i % 5 * .0018f)) % 1;
            float a = i * 2.4f + t * 1.3f + f.age * .013f;
            float y = -.64f + t * 1.46f;
            float r = sqrt(1 - y * y) * (.17f + .82f * (i * .4142f % 1));
            float x = r * cos(a), z = r * sin(a);
            // Keep nearby sparks small even if the viewer stands inside a charged blast.
            float distance = (float)f.offset.squaredDistanceTo(-x * f.radius, -y * f.radius, -z * f.radius);
            float near = Math.min(1, sqrt(distance) / (.88f * f.radius));
            if (near < .12f) continue;
            var point = base.copy();
            point.translate(x, y, z);
            point.rotate(f.camera);
            float light = fade * sin(PI * t) * near;
            if (i % 3 == 0) {
                band(out, point, 0, .21f * near, 0x55ff0029, 0x00550022, light, 0, TAU);
            }
            float size = near * (.003f + .009f * light * (.65f + .35f * sin(f.age * .19f + i)));
            int core = tint(i % 3 == 0 ? 0xffffcd86 : 0xffff2c45, light);
            if (i % 7 == 0) {
                out.vertex(point, -4 * size, 0, 0).color(0x00ff3a23);
                out.vertex(point, 0, .55f * size, 0).color(core);
                out.vertex(point, 4 * size, 0, 0).color(0x00ff3a23);
                out.vertex(point, 0, -.55f * size, 0).color(core);
            }
            out.vertex(point, -size, 0, 0).color(core);
            out.vertex(point, 0, size * 1.9f, 0).color(core);
            out.vertex(point, size, 0, 0).color(core);
            out.vertex(point, 0, -size * 3, 0).color(0x00ff1428);
        }
    }

    private static int tint(int color, float fade) {
        return (int)((color >>> 24) * fade) << 24 | (color & 0xffffff);
    }

    private static void band(VertexConsumer out, MatrixStack.Entry m, float inner, float outer,
                             int from, int to, float fade, float start, float span) {
        int steps = outer < .25f ? 10 : (int)Math.ceil(span * 9);
        int c1 = tint(from, fade), c2 = tint(to, fade);
        float x = cos(start), y = sin(start);
        for (int i = 1; i <= steps; i++) {
            float a = start + span * i / steps, nx = cos(a), ny = sin(a);
            out.vertex(m, inner * x, inner * y, 0).color(c1);
            out.vertex(m, outer * x, outer * y, 0).color(c2);
            out.vertex(m, outer * nx, outer * ny, 0).color(c2);
            out.vertex(m, inner * nx, inner * ny, 0).color(c1);
            x = nx; y = ny;
        }
    }
}
