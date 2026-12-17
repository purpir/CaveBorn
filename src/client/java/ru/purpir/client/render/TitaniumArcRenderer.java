package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.Caveborn;
import ru.purpir.network.ModPackets.TitaniumArcPayload;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class TitaniumArcRenderer {
    private static final RenderLayer LAYER = RenderLayer.getEntityTranslucentEmissive(
        Identifier.of(Caveborn.MOD_ID, "textures/entity/titanium_arc.png"));
    private static final int FRAMES = 4;
    private static final int DURATION = FRAMES * 2;
    private record Link(int from, int to) {}
    private record Arc(Vec3d start, Vec3d end, Vec3d side, int frame, int alpha) {}
    private static final Map<Link, Long> FLASHES = new HashMap<>();
    private static final RenderStateDataKey<List<Arc>> ARCS = RenderStateDataKey.create();

    private TitaniumArcRenderer() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(TitaniumArcPayload.ID, (payload, context) -> {
            long now = context.player().getEntityWorld().getTime();
            var targets = payload.targets();
            for (int i = 1; i < targets.size(); i++) {
                // Multiple blades can hit the same pair on the same tick. Draw just one flash.
                int a = targets.get(i - 1), b = targets.get(i);
                FLASHES.put(new Link(Math.min(a, b), Math.max(a, b)), now);
            }
        });
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> FLASHES.clear());
        ClientTickEvents.END_WORLD_TICK.register(world -> FLASHES.values().removeIf(t -> world.getTime() - t >= DURATION));
        WorldRenderEvents.END_EXTRACTION.register(TitaniumArcRenderer::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(TitaniumArcRenderer::render);
    }

    private static void extract(WorldExtractionContext context) {
        var world = context.world();
        var camera = context.camera().getPos();
        float delta = context.tickCounter().getTickProgress(false);
        List<Arc> arcs = new ArrayList<>(FLASHES.size());
        context.worldState().setData(ARCS, arcs);
        for (var entry : FLASHES.entrySet()) {
            Link link = entry.getKey();
            float age = world.getTime() - entry.getValue() + delta;
            if (age < 0 || age >= DURATION) continue;
            Entity from = world.getEntityById(link.from), to = world.getEntityById(link.to);
            if (from == null || to == null) continue;
            Vec3d start = from.getLerpedPos(delta).add(0, from.getHeight() * 0.56, 0).subtract(camera);
            Vec3d end = to.getLerpedPos(delta).add(0, to.getHeight() * 0.56, 0).subtract(camera);
            Vec3d axis = end.subtract(start);
            double length = axis.length();
            if (length < 0.05 || length > 10) continue;
            // Face the viewer while keeping the two centerline endpoints attached to the mobs.
            Vec3d side = axis.crossProduct(start).normalize();
            double width = Math.clamp(length * 0.175, 0.32, 0.73);
            int frame = Math.floorMod(link.from + (int) (age / 2), FRAMES);
            float fade = Math.min(1, (DURATION - age) / 3);
            arcs.add(new Arc(start, end, side.multiply(width), frame, (int) (255 * fade)));
        }
    }

    private static void render(WorldRenderContext context) {
        for (Arc arc : context.worldState().getDataOrDefault(ARCS, List.of())) {
            context.commandQueue().submitCustom(context.matrices(), LAYER, (entry, buffer) -> {
                float top = (float) arc.frame / FRAMES, bottom = (float) (arc.frame + 1) / FRAMES;
                vertex(entry, buffer, arc.start.add(arc.side), 0, top, arc.alpha);
                vertex(entry, buffer, arc.start.subtract(arc.side), 0, bottom, arc.alpha);
                vertex(entry, buffer, arc.end.subtract(arc.side), 1, bottom, arc.alpha);
                vertex(entry, buffer, arc.end.add(arc.side), 1, top, arc.alpha);
            });
        }
    }

    private static void vertex(MatrixStack.Entry entry, VertexConsumer buffer, Vec3d pos, float u, float v, int alpha) {
        buffer.vertex(entry, (float) pos.x, (float) pos.y, (float) pos.z)
            .color(255, 255, 255, alpha).texture(u, v).overlay(OverlayTexture.DEFAULT_UV)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(entry, 0, 0, 1);
    }
}
