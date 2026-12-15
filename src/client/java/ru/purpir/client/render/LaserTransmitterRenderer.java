package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ru.purpir.Caveborn;
import ru.purpir.block.LaserTransmitterBlock;
import ru.purpir.block.LaserTransmitterMode;

public final class LaserTransmitterRenderer {
    private static final Identifier TEXTURE = Identifier.of(Caveborn.MOD_ID, "textures/entity/laser_beam.png");
    private static final RenderLayer LAYER = RenderLayer.getEntityCutoutNoCull(TEXTURE);
    private static final double HALF_WIDTH = 0.12D;

    private LaserTransmitterRenderer() {}

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(LaserTransmitterRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;

        Camera camera = client.gameRenderer.getCamera();
        Vec3d cameraPos = camera.getPos();
        VertexConsumer vertices = context.consumers().getBuffer(LAYER);
        MatrixStack.Entry entry = context.matrices().peek();
        BlockPos center = client.player.getBlockPos();

        for (int y = -8; y <= 8; y++) {
            for (int z = -32; z <= 32; z++) {
                for (int x = -32; x <= 32; x++) {
                    BlockPos pos = center.add(x, y, z);
                    var state = client.world.getBlockState(pos);
                    if (!(state.getBlock() instanceof LaserTransmitterBlock)
                        || state.get(LaserTransmitterBlock.MODE) != LaserTransmitterMode.INPUT
                        || state.get(LaserTransmitterBlock.POWER) <= 0) continue;

                    int distance = findConnection(client, pos, state.get(LaserTransmitterBlock.FACING), state.get(LaserTransmitterBlock.POWER));
                    if (distance > 0) {
                        drawBeam(vertices, entry, cameraPos, pos, state.get(LaserTransmitterBlock.FACING), distance);
                    }
                }
            }
        }
    }

    private static int findConnection(MinecraftClient client, BlockPos pos, Direction facing, int power) {
        int remaining = power;
        for (int distance = 1; distance <= 32 && remaining > 0; distance++) {
            BlockPos target = pos.offset(facing, distance);
            var targetState = client.world.getBlockState(target);
            if (targetState.getBlock() instanceof LaserTransmitterBlock) {
                return LaserTransmitterBlock.acceptsBeam(targetState, facing) ? distance : 0;
            }
            if (targetState.isAir()) continue;
            if (LaserTransmitterBlock.isPassThrough(targetState)) {
                remaining--;
                continue;
            }
            return 0;
        }
        return 0;
    }

    private static void drawBeam(VertexConsumer vertices, MatrixStack.Entry entry, Vec3d cameraPos,
                                 BlockPos pos, Direction facing, int distance) {
        Vec3d along = new Vec3d(facing.getOffsetX(), facing.getOffsetY(), facing.getOffsetZ());
        Vec3d start = Vec3d.ofCenter(pos).add(along.multiply(0.48D));
        Vec3d end = Vec3d.ofCenter(pos.offset(facing, distance)).subtract(along.multiply(0.48D));
        Vec3d reference = Math.abs(along.y) > 0.5D ? new Vec3d(1.0D, 0.0D, 0.0D) : new Vec3d(0.0D, 1.0D, 0.0D);
        Vec3d side = along.crossProduct(reference);
        side = side.normalize().multiply(HALF_WIDTH);
        Vec3d cross = along.crossProduct(side).normalize().multiply(HALF_WIDTH);
        cubeBeam(vertices, entry, cameraPos, start, end, side, cross);
    }

    private static void cubeBeam(VertexConsumer vertices, MatrixStack.Entry entry, Vec3d cameraPos,
                                 Vec3d start, Vec3d end, Vec3d side, Vec3d cross) {
        face(vertices, entry, cameraPos, start.add(side).add(cross), start.subtract(side).add(cross),
            end.subtract(side).add(cross), end.add(side).add(cross));
        face(vertices, entry, cameraPos, start.add(side).subtract(cross), end.add(side).subtract(cross),
            end.subtract(side).subtract(cross), start.subtract(side).subtract(cross));
        face(vertices, entry, cameraPos, start.add(side).add(cross), start.add(side).subtract(cross),
            end.add(side).subtract(cross), end.add(side).add(cross));
        face(vertices, entry, cameraPos, start.subtract(side).add(cross), end.subtract(side).add(cross),
            end.subtract(side).subtract(cross), start.subtract(side).subtract(cross));
        face(vertices, entry, cameraPos, start.add(side).add(cross), start.add(side).subtract(cross),
            start.subtract(side).subtract(cross), start.subtract(side).add(cross));
        face(vertices, entry, cameraPos, end.add(side).add(cross), end.subtract(side).add(cross),
            end.subtract(side).subtract(cross), end.add(side).subtract(cross));
    }

    private static void face(VertexConsumer vertices, MatrixStack.Entry entry, Vec3d cameraPos,
                             Vec3d p1, Vec3d p2, Vec3d p3, Vec3d p4) {
        vertex(vertices, entry, p1.subtract(cameraPos), 0.0F, 0.0F);
        vertex(vertices, entry, p2.subtract(cameraPos), 1.0F, 0.0F);
        vertex(vertices, entry, p3.subtract(cameraPos), 1.0F, 1.0F);
        vertex(vertices, entry, p4.subtract(cameraPos), 0.0F, 1.0F);
    }

    private static void vertex(VertexConsumer vertices, MatrixStack.Entry entry, Vec3d pos, float u, float v) {
        vertices.vertex(entry, (float) pos.x, (float) pos.y, (float) pos.z)
            .color(255, 255, 255, 255)
            .texture(u, v)
            .overlay(OverlayTexture.DEFAULT_UV)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
            .normal(entry, 0.0F, 1.0F, 0.0F);
    }
}
