package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkStatus;
import ru.purpir.Caveborn;
import ru.purpir.item.ChalkMark;

public final class ChalkRenderer {
    public static final Identifier ATLAS = Identifier.of(Caveborn.MOD_ID, "textures/misc/chalk.png");
    private static final RenderLayer LAYER = RenderLayer.getEntityCutout(ATLAS);
    private static final int RANGE = 48;

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ChalkRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        var client = MinecraftClient.getInstance();
        var world = client.world;
        if (world == null) return;
        Vec3d eye = client.gameRenderer.getCamera().getPos();
        var camera = BlockPos.ofFloored(eye);
        VertexConsumer vertices = null;
        for (int x = (camera.getX() - RANGE) >> 4; x <= (camera.getX() + RANGE) >> 4; x++) {
            for (int z = (camera.getZ() - RANGE) >> 4; z <= (camera.getZ() + RANGE) >> 4; z++) {
                var chunk = world.getChunkManager().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (var mark : ChalkMark.get(chunk)) {
                    Vec3d normal = mark.face().getDoubleVector();
                    Vec3d center = mark.pos().toCenterPos().subtract(eye).add(normal.multiply(0.502));
                    if (center.lengthSquared() > RANGE * RANGE || center.dotProduct(normal) >= 0) continue;
                    int light = mark.glow() ? LightmapTextureManager.MAX_LIGHT_COORDINATE
                        : WorldRenderer.getLightmapCoordinates(world, mark.pos().offset(mark.face()));
                    if (vertices == null) vertices = context.consumers().getBuffer(LAYER);
                    draw(vertices, context.matrices().peek(), mark, center, normal, light);
                }
            }
        }
    }

    private static void draw(VertexConsumer vertices, MatrixStack.Entry entry, ChalkMark mark,
                             Vec3d center, Vec3d normal, int light) {
        Vec3d up = mark.up().getDoubleVector().multiply(0.44);
        Vec3d right = up.crossProduct(normal);
        float u = (mark.symbol() % 8) / 8f;
        float v = (mark.symbol() / 8) / 4f;
        int color = 0xFF000000 | mark.color();
        vertex(vertices, entry, center.add(up).subtract(right), u, v, color, normal, light);
        vertex(vertices, entry, center.subtract(up).subtract(right), u, v + 0.25f, color, normal, light);
        vertex(vertices, entry, center.subtract(up).add(right), u + 0.125f, v + 0.25f, color, normal, light);
        vertex(vertices, entry, center.add(up).add(right), u + 0.125f, v, color, normal, light);
    }

    private static void vertex(VertexConsumer vertices, MatrixStack.Entry entry, Vec3d point, float u, float v,
                               int color, Vec3d normal, int light) {
        vertices.vertex(entry, (float) point.x, (float) point.y, (float) point.z).color(color).texture(u, v)
            .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
