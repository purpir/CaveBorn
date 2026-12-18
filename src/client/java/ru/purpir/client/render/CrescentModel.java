package ru.purpir.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** A closed crescent with an octagonal cross section tapering to both tips. */
final class CrescentModel {
    static final RenderLayer LAYER = RenderLayer.getEntitySolid(Identifier.ofVanilla("textures/block/snow.png"));
    private static final int SEGMENTS = 12;
    private static final int[] COLORS = {
        0xffacb9ff, 0xfffffaff, 0xffe6e5ff, 0xff9383e4,
        0xff9383e4, 0xffe6e5ff, 0xfffffaff, 0xffacb9ff
    };
    private static final List<Face> FACES = build();

    private CrescentModel() {}

    private record Face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f normal, int color) {
        void emit(VertexConsumer out, MatrixStack.Entry m, Vector3f point) {
            out.vertex(m, point.x, point.y, point.z).color(color).texture(.5f, .5f)
                .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(m, normal.x, normal.y, normal.z);
        }
    }

    private static List<Face> build() {
        var faces = new ArrayList<Face>(SEGMENTS * COLORS.length);
        Vector3f[] previous = section(-1);
        for (int i = 1; i <= SEGMENTS; i++) {
            Vector3f[] next = section(2.0 * i / SEGMENTS - 1);
            for (int j = 0; j < COLORS.length; j++) {
                int k = (j + 1) % COLORS.length;
                // Diagonals also give a valid normal where two corners meet at a tip.
                var normal = new Vector3f(next[k]).sub(previous[j])
                    .cross(new Vector3f(previous[k]).sub(next[j])).normalize();
                faces.add(new Face(previous[j], next[j], next[k], previous[k], normal, COLORS[j]));
            }
            previous = next;
        }
        return List.copyOf(faces);
    }

    private static Vector3f[] section(double t) {
        // The inner semicircle joins the outer arc at x = 0.6, y = ±0.8.
        double angle = t * Math.acos(-.6);
        float x = .2f - (float) Math.cos(angle);
        float y = -(float) Math.sin(angle);
        float dx = .8f - .8f * (float) Math.cos(t * Math.PI / 2) - x;
        float dy = -.8f * (float) Math.sin(t * Math.PI / 2) - y;
        float depth = .46f * (float) Math.hypot(dx, dy);
        var points = new Vector3f[COLORS.length];
        for (int i = 0; i < points.length; i++) {
            double a = Math.TAU * i / points.length;
            float across = .5f - .5f * (float) Math.cos(a);
            points[i] = new Vector3f(x + dx * across, y + dy * across, depth * (float) Math.sin(a));
        }
        return points;
    }

    static void draw(MatrixStack.Entry m, VertexConsumer out) {
        for (Face face : FACES) {
            face.emit(out, m, face.a);
            face.emit(out, m, face.b);
            face.emit(out, m, face.c);
            face.emit(out, m, face.d);
        }
    }
}
