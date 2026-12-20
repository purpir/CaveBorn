package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.city.CitizenKind;
import ru.purpir.city.CityMob;
import ru.purpir.effect.ModStatusEffects;
import ru.purpir.event.BloodMoon;
import ru.purpir.event.BloodMoonBlast;

public final class BloodMoonRenderer {
    private static final RenderStateDataKey<Boolean> EYES = RenderStateDataKey.create();
    private static final RenderStateDataKey<CitizenKind> CITY = RenderStateDataKey.create();
    private static final RenderLayer GLOW = RenderLayer.getEntityTranslucentEmissive(
        Identifier.ofVanilla("textures/block/snow.png"));

    private BloodMoonRenderer() {}

    public static void register() {
        BloodMoonBlastRenderer.register();
        HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR,
            Identifier.of(Caveborn.MOD_ID, "blood_moon_curse"), (draw, ticks) -> border(draw));
    }

    private static void border(DrawContext draw) {
        var client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        var curse = client.player.getStatusEffect(ModStatusEffects.BLOOD_MOON_CURSE);
        if (curse == null) return;
        int w = draw.getScaledWindowWidth(), h = draw.getScaledWindowHeight();
        int size = Math.max(8, Math.min(w, h) / 10);
        float fade = curse.isInfinite() ? 1 : Math.min(1, curse.getDuration() / 10f);
        if (fade < 1) {
            var pos = client.player.getBoundingBox().getCenter();
            for (var cloud : BloodMoonBlast.clouds(client.player.getEntityWorld())) {
                if (cloud.contains(pos)) fade = 1;
            }
        }
        int clear = 0x00da0017, red = clear | ((int)(155 * fade) << 24);
        draw.fillGradient(0, 0, w, size, red, clear);
        draw.fillGradient(0, h - size, w, h, clear, red);
        var matrices = draw.getMatrices();
        matrices.pushMatrix();
        matrices.translate(w, 0).rotate((float)Math.PI / 2);
        draw.fillGradient(0, 0, h, size, red, clear);
        draw.fillGradient(0, w - size, h, w, clear, red);
        matrices.popMatrix();
    }

    public static void extract(LivingEntity entity, LivingEntityRenderState state) {
        state.setData(EYES, BloodMoon.active(entity.getEntityWorld()) && !state.invisible
            && entity.isAlive() && BloodMoon.boosted(entity));
        if (entity instanceof CityMob citizen) state.setData(CITY, citizen.kind);
    }

    public static void eyes(EntityModel<LivingEntityRenderState> model, LivingEntityRenderState state,
                            MatrixStack matrices, OrderedRenderCommandQueue queue) {
        if (!state.getDataOrDefault(EYES, false) || state.squaredDistanceToCamera > 64 * 64) return;
        model.setAngles(state);
        var face = new Face();
        model.getRootPart().forEachCuboid(matrices, face::consider);
        if (face.box == null) return;
        queue.getBatchingQueue(2).submitCustom(matrices, GLOW,
            (entry, out) -> face.draw(out, state.entityType, state.getDataOrDefault(CITY, null)));
    }

    // Keep the model's actual pose, including head turns, baby scaling and nested parts.
    private static final class Face {
        MatrixStack.Entry transform;
        ModelPart.Cuboid box;
        float score;

        void consider(MatrixStack.Entry entry, String path, int index, ModelPart.Cuboid part) {
            boolean head = path.endsWith("/head") || path.endsWith("/center_head");
            boolean eye = path.endsWith("/eye");
            if (!head && !eye && !path.endsWith("/body") && !path.endsWith("/cube")
                && !path.endsWith("/inside_cube") && !path.endsWith("/segment0")) return;
            float volume = (part.maxX - part.minX) * (part.maxY - part.minY) * (part.maxZ - part.minZ);
            float priority = eye ? Float.MAX_VALUE : volume > 0 && head ? 100000 + volume : volume;
            if (priority <= score) return;
            score = priority;
            box = part;
            transform = entry.copy();
        }

        void draw(VertexConsumer out, EntityType<?> type, CitizenKind city) {
            float width = box.maxX - box.minX, height = box.maxY - box.minY;
            float x = (box.minX + box.maxX) / 2, z = box.minZ - .07f;
            float y = box.minY + height * .5625f, offset = width * .25f;
            float halfW = width * .125f, halfH = height * .0625f;
            if (type == EntityType.CREEPER || type == EntityType.SKELETON || type == EntityType.STRAY
                || type == EntityType.BOGGED || type == EntityType.WITHER_SKELETON) {
                y = box.minY + height * (type == EntityType.CREEPER ? .375f : .5f);
                halfH = height * .125f;
            } else if (type == EntityType.ENDERMAN) {
                offset = 2.5f;
                halfW = 1.5f;
            } else if (type == EntityType.SLIME || type == EntityType.MAGMA_CUBE) {
                y = 19; z = -4.06f; offset = 2.25f; halfW = halfH = 1;
            } else if (type == EntityType.GUARDIAN || type == EntityType.ELDER_GUARDIAN) {
                y = (box.minY + box.maxY) / 2; offset = 0; halfW = halfH = 1;
            } else if (city == CitizenKind.GEAR_SPIDER) {
                y = -8; z = -8.6f; offset = 2; halfW = 1.75f; halfH = 1;
            } else if (city == CitizenKind.DEEP_BORER) {
                y = -2; z = -11.6f;
            } else if (city == CitizenKind.CAVE_STALKER) {
                y = -4; z = -6.6f; halfW = 1.5f;
            } else if (city != null) {
                y = -4; z = -4.95f; halfH = .75f;
            }
            transform.scale(1 / 16f, 1 / 16f, 1 / 16f);
            for (int side = -1; side <= 1; side += 2) {
                float cx = x + offset * side;
                quad(out, cx, y, z, halfW, halfH, 0xffe60012);
                quad(out, cx, y, z - .02f, halfW * .42f, halfH * .72f, 0xffff6950);
                if (offset == 0) break;
            }
        }

        void quad(VertexConsumer out, float x, float y, float z, float w, float h, int color) {
            ReactionRenderer.vertex(out, transform, x - w, y - h, z, color);
            ReactionRenderer.vertex(out, transform, x - w, y + h, z, color);
            ReactionRenderer.vertex(out, transform, x + w, y + h, z, color);
            ReactionRenderer.vertex(out, transform, x + w, y - h, z, color);
        }
    }
}
