package ru.purpir.client.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Baked, tapered stems with forked shoots and clusters of dry seeds. */
final class TumbleweedModel {
    private record Face(Vec3d a, Vec3d b, Vec3d c, Vec3d d, Vec3d normal, int color) {}
    private final List<Face> stems = new ArrayList<>();
    private final List<Face> details = new ArrayList<>();

    TumbleweedModel(long seed, int root, int bark, int straw, int tip, int grain) {
        var random = new Random(seed);
        int count = 23;
        for (int i = 0; i < count; i++) {
            // Spread the crowns over the ball, twisting each stem in its own plane.
            double y = (i + 0.5) * 2 / count - 1;
            double radius = Math.sqrt(1 - y * y);
            double angle = i * Math.PI * (3 - Math.sqrt(5));
            Vec3d out = new Vec3d(radius * Math.cos(angle), y, radius * Math.sin(angle));
            Vec3d side = new Vec3d(-Math.sin(angle), 0, Math.cos(angle));
            double twist = random.nextDouble() * Math.PI * 2;
            Vec3d along = side.multiply(Math.cos(twist)).add(out.crossProduct(side).multiply(Math.sin(twist)));
            Vec3d across = out.crossProduct(along);
            double reach = 0.36 + random.nextDouble() * 0.07;
            Vec3d from = new Vec3d(0, -0.15, 0);
            for (int j = 1; j <= 7; j++) {
                double t = j / 7.0;
                double curl = (t - 0.68) * 2.7;
                Vec3d to = out.multiply(reach * Math.cos(curl)).add(along.multiply(reach * Math.sin(curl)))
                    .multiply(Math.min(1, t * 1.8)).add(across.multiply(random.nextDouble() * 0.055 - 0.027));
                double width = 0.023 - 0.014 * t;
                branch(stems, from, to, width, width - 0.004, j < 3 ? root : j < 5 ? bark : straw);
                if (j == 2 || j == 3) {
                    Vec3d fork = from.lerp(to, 0.5).add(across.multiply(j == 2 ? 0.16 : -0.15));
                    Vec3d shoot = fork.add(along.multiply(0.13)).add(out.multiply(0.06));
                    branch(details, from, fork, 0.012, 0.009, bark);
                    branch(details, fork, shoot, 0.009, 0.003, straw);
                    branch(details, fork, shoot.add(across.multiply(0.11)), 0.008, 0.002, tip);
                }
                if (j >= 3 && j <= 6) {
                    Vec3d direction = across.multiply(j % 2 == 0 ? 1 : -1)
                        .add(along.multiply(random.nextDouble() - 0.4)).normalize();
                    Vec3d elbow = to.add(direction.multiply(0.13)).normalize().multiply(reach);
                    Vec3d end = elbow.add(direction.multiply(0.13)).add(along.multiply(0.09))
                        .normalize().multiply(0.36 + random.nextDouble() * 0.10);
                    int shade = random.nextBoolean() ? straw : tip;
                    branch(stems, to, elbow, 0.013, 0.010, j == 3 ? bark : straw);
                    branch(stems, elbow, end, 0.010, 0.004, shade);
                    Vec3d spur = elbow.add(along.multiply(-0.10)).add(direction.multiply(0.05));
                    branch(details, elbow, spur, 0.008, 0.002, shade);
                    if (random.nextBoolean()) {
                        Vec3d neck = end.lerp(elbow, 0.32);
                        branch(details, neck, end.add(out.multiply(0.045)), 0.016, 0.002, grain);
                        branch(details, neck, end.add(along.multiply(-0.042)), 0.012, 0.002, tip);
                        branch(details, spur, spur.add(out.multiply(0.055)), 0.010, 0.002, grain);
                    }
                }
                from = to;
            }
        }
    }

    // Triangular prisms keep the twigs visible edge-on. Bake their normals once for world lighting.
    private static void branch(List<Face> faces, Vec3d a, Vec3d b, double base, double tip, int color) {
        Vec3d axis = b.subtract(a).normalize();
        Vec3d u = axis.crossProduct(Math.abs(axis.y) < 0.95 ? new Vec3d(0, 1, 0) : new Vec3d(1, 0, 0)).normalize();
        Vec3d v = axis.crossProduct(u).multiply(Math.sqrt(3) / 2);
        Vec3d[] corners = {u, u.multiply(-0.5).add(v), u.multiply(-0.5).subtract(v)};
        for (int i = 0; i < 3; i++) {
            Vec3d p = corners[i], q = corners[(i + 1) % 3];
            faces.add(new Face(a.add(p.multiply(base)), a.add(q.multiply(base)),
                b.add(q.multiply(tip)), b.add(p.multiply(tip)), p.add(q).normalize(), color));
        }
    }

    void draw(MatrixStack.Entry entry, VertexConsumer out, int light, boolean close) {
        draw(stems, entry, out, light);
        if (close) draw(details, entry, out, light);
    }

    private static void draw(List<Face> faces, MatrixStack.Entry entry, VertexConsumer out, int light) {
        for (Face face : faces) {
            vertex(entry, out, face.a, face, light);
            vertex(entry, out, face.b, face, light);
            vertex(entry, out, face.c, face, light);
            vertex(entry, out, face.d, face, light);
        }
    }

    private static void vertex(MatrixStack.Entry entry, VertexConsumer out, Vec3d point, Face face, int light) {
        out.vertex(entry, (float) point.x, (float) point.y, (float) point.z).color(face.color).texture(0.5f, 0.5f)
            .overlay(OverlayTexture.DEFAULT_UV).light(light)
            .normal(entry, (float) face.normal.x, (float) face.normal.y, (float) face.normal.z);
    }
}
