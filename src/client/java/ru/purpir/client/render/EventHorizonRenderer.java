package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import ru.purpir.event.EventHorizon;

import java.util.ArrayList;
import java.util.List;

public final class EventHorizonRenderer {
    private record Field(Vec3d position, Quaternionf facing, float age, float scale) {}
    private static final RenderStateDataKey<List<Field>> FIELDS = RenderStateDataKey.create();

    private EventHorizonRenderer() {}

    public static void register() {
        WorldRenderEvents.END_EXTRACTION.register(EventHorizonRenderer::extract);
        WorldRenderEvents.AFTER_ENTITIES.register(EventHorizonRenderer::render);
    }

    private static void extract(WorldExtractionContext context) {
        var camera = context.camera();
        List<Field> fields = new ArrayList<>();
        for (var player : context.world().getPlayers()) {
            var field = player.getAttached(EventHorizon.ACTIVE);
            if (field == null) continue;
            float age = context.world().getTime() - field.start() + context.tickCounter().getTickProgress(false);
            Vec3d position = field.center().subtract(camera.getPos());
            if (age <= 0 || age >= EventHorizon.DURATION || position.lengthSquared() > 96 * 96) continue;
            float scale = Math.min(1, Math.min(age / 6, (EventHorizon.DURATION - age) / 10));
            // A player passing through the field should still be able to see the fight.
            scale *= (float) Math.clamp((position.length() - 0.35) / 1.3, 0, 1);
            if (scale > 0) fields.add(new Field(position, new Quaternionf(camera.getRotation()), age, scale));
        }
        context.worldState().setData(FIELDS, fields);
    }

    private static void render(WorldRenderContext context) {
        for (Field field : context.worldState().getDataOrDefault(FIELDS, List.of())) {
            MatrixStack matrices = context.matrices();
            VertexConsumer vertices = context.consumers().getBuffer(RenderLayer.getDebugQuads());
            matrices.push();
            matrices.translate(field.position);
            matrices.multiply(field.facing);
            matrices.scale(field.scale, field.scale, field.scale);
            var face = matrices.peek();
            ring(vertices, face, 0, 0.46f, 0xff020009, 0xff090117);
            ring(vertices, face, 0.46f, 0.49f, 0xffa455ff, 0xfffffaff);
            ring(vertices, face, 0.49f, 0.54f, 0xfffcd4ff, 0xe89948ff);
            ring(vertices, face, 0.54f, 0.88f, 0xa9772af2, 0x00310589);

            // The inclined disk passes in front of the core on one side and behind it on the other.
            matrices.multiply(RotationAxis.POSITIVE_Z.rotation(0.25f + 0.08f * (float) Math.sin(field.age * 0.06)));
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(1.34f));
            var disk = matrices.peek();
            ring(vertices, disk, 0.58f, 0.77f, 0x006a1feb, 0xf8e2afff);
            ring(vertices, disk, 0.77f, 1.73f, 0xeea263ff, 0x00330998);
            for (int i = 0; i < 9; i++) {
                float radius = 0.67f + i * 0.105f;
                double start = i * 2.4 + field.age * 0.18 / radius;
                arc(vertices, disk, radius, radius + 0.055f, i % 3 == 0 ? 0xffffe0a0 : 0xffefcbff,
                    0x408d32f5, start, 1.1 + (i % 4) * 0.41);
            }
            matrices.pop();
        }
    }

    private static void ring(VertexConsumer vertices, MatrixStack.Entry entry, float inner, float outer, int a, int b) {
        arc(vertices, entry, inner, outer, a, b, 0, Math.TAU);
    }

    private static void arc(VertexConsumer vertices, MatrixStack.Entry entry, float inner, float outer,
                            int a, int b, double start, double span) {
        int steps = (int) Math.ceil(span * 9);
        float x = (float) Math.cos(start), y = (float) Math.sin(start);
        for (int i = 1; i <= steps; i++) {
            double angle = start + span * i / steps;
            float nx = (float) Math.cos(angle), ny = (float) Math.sin(angle);
            vertices.vertex(entry, inner * x, inner * y, 0).color(a);
            vertices.vertex(entry, outer * x, outer * y, 0).color(b);
            vertices.vertex(entry, outer * nx, outer * ny, 0).color(b);
            vertices.vertex(entry, inner * nx, inner * ny, 0).color(a);
            x = nx;
            y = ny;
        }
    }
}
