package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.*;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;
import ru.purpir.element.reactions.ElementalReaction;
import ru.purpir.element.reactions.Moonlight;
import ru.purpir.element.reactions.ElementalReaction.Effect;
import ru.purpir.element.reactions.ElementalReaction.Kind;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.WeakHashMap;

public final class ReactionRenderer {
    private static final RenderLayer FROST = RenderLayer.getEntityTranslucentEmissive(
        Identifier.ofVanilla("textures/block/packed_ice.png"));
    private static final RenderLayer GLOW = RenderLayer.getEntityTranslucentEmissive(
        Identifier.ofVanilla("textures/block/snow.png"));
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final WeakHashMap<LivingEntity, LivingEntityRenderState> STATUES = new WeakHashMap<>();

    private record Frame(Effect effect, float elapsed, float strikeAge, LivingEntityRenderState statue,
                         float moonAge, float blastAge, boolean rooted, boolean lunar) {}
    private record Part(MatrixStack.Entry transform, ModelPart.Cuboid box, float weight, int side) {}

    private ReactionRenderer() {}

    public static void extract(LivingEntity entity, LivingEntityRenderState state, float delta) {
        Effect effect = ElementalReaction.effect(entity);
        long now = entity.getEntityWorld().getTime();
        Long moon = entity.getAttached(Moonlight.SINCE);
        boolean shard = ElementalReaction.encased(entity);
        if (shard) effect = new Effect(Kind.FREEZE, entity.getAttached(Moonlight.FROZEN_UNTIL) - 40, 0, -1, 0);
        if (effect == null || effect.kind() != Kind.FREEZE) STATUES.remove(entity);
        if (effect == null && moon == null || state.invisible || !entity.isAlive()) return;
        LivingEntityRenderState statue = null;
        if (effect != null && effect.kind() == Kind.FREEZE) {
            // Keep the entire species-specific pose, including wings, tails and attack animations.
            statue = STATUES.get(entity);
            if (statue == null || statue.getDataOrDefault(FRAME, null).effect.start() != effect.start()) {
                state.hurt = false;
                statue = state;
                STATUES.put(entity, state);
            }
        }
        Long blast = entity.getAttached(Moonlight.COLLAPSE);
        Frame frame = new Frame(effect, effect == null ? 0 : now - effect.start() + delta,
            effect == null || effect.strike() < 0 ? Float.MAX_VALUE : now - effect.strike() + delta, statue,
            moon == null ? -1 : Math.max(0, now - moon + delta),
            blast == null ? Float.MAX_VALUE : now - blast + delta, Moonlight.rooted(entity), moon != null || shard);
        state.setData(FRAME, frame);
        // Keep the pose still while the moon, stars and fractures continue to move.
        if (statue != null && statue != state) statue.setData(FRAME, frame);
    }

    public static LivingEntityRenderState pose(LivingEntityRenderState state) {
        Frame frame = state.getDataOrDefault(FRAME, null);
        return frame != null && frame.statue != null ? frame.statue : state;
    }

    public static void bubbles(LivingEntityRenderState state, MatrixStack matrices,
                               OrderedRenderCommandQueue queue, CameraRenderState camera) {
        Frame frame = state.getDataOrDefault(FRAME, null);
        if (frame == null || state.squaredDistanceToCamera > 40 * 40) return;
        boolean boiling = frame.effect != null && frame.effect.kind() == Kind.BOILING;
        if (frame.moonAge >= 0) LunarRenderer.render(state, matrices, queue, camera, frame.moonAge,
            frame.blastAge, boiling, frame.rooted);
        if (!boiling) return;
        queue.submitCustom(matrices, GLOW, (entry, out) -> {
            for (int i = 0; i < 17; i++) {
                float t = (frame.elapsed * .043f + i * .38197f) % 1;
                float angle = i * 2.4f + t * .45f + MathHelper.sin(i + t * 9) * .09f;
                float radius = state.width * (.48f + t * .16f);
                var bubble = entry.copy();
                bubble.translate(radius * MathHelper.cos(angle), state.height * (.07f + t * .86f + i % 4 * .069f),
                    radius * MathHelper.sin(angle));
                bubble.rotate(camera.orientation);
                float size = (.038f + .015f * (i % 4)) * MathHelper.sin(t * MathHelper.PI);
                if (frame.lunar) size *= 1.32f;
                bubble.scale(size, size, size);
                for (int j = 0; j < 8; j++) {
                    float a = j * MathHelper.TAU / 8, b = (j + 1) * MathHelper.TAU / 8;
                    int rim = j == 2 ? 0xffffffff : j < 4 ? 0xb9acffff : 0xb9ffb65c;
                    if (frame.lunar && j != 2) rim = j < 4 ? 0xffe6d9ff : 0xf49b58ff;
                    int water = frame.lunar ? 0xb28243fb : 0x4072cdff;
                    vertex(out, bubble, MathHelper.cos(a), MathHelper.sin(a), 0, rim);
                    vertex(out, bubble, MathHelper.cos(b), MathHelper.sin(b), 0, rim);
                    vertex(out, bubble, MathHelper.cos(b) * .7f, MathHelper.sin(b) * .7f, 0, water);
                    vertex(out, bubble, MathHelper.cos(a) * .7f, MathHelper.sin(a) * .7f, 0, water);
                }
            }
        });
    }

    public static void render(EntityModel<LivingEntityRenderState> model, LivingEntityRenderState state,
                              MatrixStack matrices, OrderedRenderCommandQueue queue) {
        Frame frame = state.getDataOrDefault(FRAME, null);
        if (frame == null || frame.effect == null || state.squaredDistanceToCamera > 64 * 64) return;
        Kind kind = frame.effect.kind();
        if (kind == Kind.BOILING || kind == Kind.CHILL) return;
        boolean opening = frame.strikeAge < 10 && frame.effect.spent() > 0;
        int count = kind == Kind.BLOOM ? (opening ? frame.effect.spent() : frame.effect.buds()) : 5;
        if (count == 0) return;

        model.setAngles(state);
        var parts = new ArrayList<Part>();
        var root = model.getRootPart();
        root.forEachCuboid(matrices, (transform, path, index, box) -> {
            if (!visible(root, path)) return;
            float volume = (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
            if (volume > 0 || kind == Kind.FREEZE) {
                float priority = path.endsWith("/body") || path.endsWith("/torso") ? 4 : 1;
                int side = path.contains("left") || path.endsWith("_l") ? 1 :
                    path.contains("right") || path.endsWith("_r") ? -1 : 0;
                parts.add(new Part(transform.copy(), box, volume * priority, side));
            }
        });
        if (parts.isEmpty()) return;
        if (kind == Kind.FREEZE) {
            queue.submitCustom(matrices, FROST, (entry, vertices) -> {
                for (Part part : parts) ice(vertices, part, frame.lunar);
            });
            // Draw the fine veins after the translucent shell, regardless of texture batching order.
            if (frame.lunar) queue.getBatchingQueue(1).submitCustom(matrices, GLOW, (entry, vertices) -> {
                int i = 0;
                for (Part part : parts) {
                    if (part.weight > 14 && i < 16) fractures(vertices, part, frame.elapsed, i++);
                }
            });
            return;
        }
        parts.sort(Comparator.comparingDouble(Part::weight).reversed());
        for (int i = 0; i < count; i++) {
            Part part = parts.get(i % parts.size());
            var box = part.box;
            matrices.push();
            matrices.peek().copy(part.transform);
            // Grow from the front and sides of the largest articulated segments.
            float side = part.side != 0 ? part.side : i == 0 ? 0 : (i % 2 == 0 ? 1 : -1);
            float x = MathHelper.lerp(i >= 5 ? .5f - side * .27f : .5f + side * .34f, box.minX, box.maxX);
            float y = MathHelper.lerp(i == 0 ? .4f : i <= 2 ? .24f : i >= 5 ? .52f : .68f, box.minY, box.maxY);
            matrices.translate(x / 16, y / 16, box.minZ / 16);
            matrices.multiply(new Quaternionf().rotationY(-side * .72f).rotateX(-.48f).rotateZ(i * 1.7f));
            float size = Math.clamp((box.maxX - box.minX + box.maxY - box.minY) / 17f, .64f, 1.45f);
            matrices.scale(size, size, size);
            int slot = i;
            queue.submitCustom(matrices, GLOW, (entry, vertices) -> {
                if (kind == Kind.BLOOM) flower(vertices, entry, frame, slot, opening);
                else thorns(vertices, entry, frame, slot);
            });
            matrices.pop();
        }
    }

    private static boolean visible(ModelPart root, String path) {
        // forEachCuboid visits even parts hidden by a model variant.
        ModelPart part = root;
        for (String name : path.split("/")) {
            if (name.isEmpty()) continue;
            if (!part.visible || !part.hasChild(name)) return false;
            part = part.getChild(name);
        }
        return part.visible && !part.hidden;
    }

    private static void ice(VertexConsumer out, Part part, boolean lunar) {
        for (var face : part.box.sides) {
            var normal = face.direction();
            for (int i = 0; i < 4; i++) {
                var point = face.vertices()[i];
                int color = i == 0 ? 0xf6ffffff : i == 2 ? 0xb07eddff : 0xdaaaffff;
                if (lunar) color = i == 0 ? 0xfff2fbff : i == 2 ? 0xe16e56ec : 0xd895baff;
                // Expand from the center so the adjacent faces still meet at every edge.
                var box = part.box;
                out.vertex(part.transform, point.worldX() + Math.copySign(.012f, point.x() - (box.minX + box.maxX) / 2),
                    point.worldY() + Math.copySign(.012f, point.y() - (box.minY + box.maxY) / 2),
                    point.worldZ() + Math.copySign(.012f, point.z() - (box.minZ + box.maxZ) / 2))
                    .color(color).texture(i == 0 || i == 3 ? 0 : 1, i < 2 ? 0 : 1)
                    .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                    .normal(part.transform, normal.x(), normal.y(), normal.z());
            }
        }
    }

    private static void fractures(VertexConsumer out, Part part, float time, int seed) {
        var box = part.box;
        // Draw the cracks on the four vertical faces in local coordinates, including moving limbs.
        for (int face = 0; face < 4; face++) {
            var m = part.transform.copy();
            m.translate((box.minX + box.maxX) / 32, box.minY / 16, (box.minZ + box.maxZ) / 32);
            m.rotate(new Quaternionf().rotationY(face * MathHelper.HALF_PI));
            float w = (face % 2 == 0 ? box.maxX - box.minX : box.maxZ - box.minZ) / 16;
            float depth = (face % 2 == 0 ? box.maxZ - box.minZ : box.maxX - box.minX) / 16;
            float h = (box.maxY - box.minY) / 16;
            if (w < .08f || h < .08f) continue;
            m.translate(0, 0, -depth * .5f - .016f);
            float phase = seed * 1.65f + face * 3;
            float x = w * .28f * MathHelper.sin(phase);
            for (int j = 0; j < 5; j++) {
                float y = h * j / 5;
                float next = w * .32f * MathHelper.sin(phase + (j + 1) * 2.45f);
                float r = .009f + .004f * MathHelper.sin(time * .16f - j + phase);
                vertex(out, m, x - r, y, 0, 0xffb9ecff);
                vertex(out, m, x + r, y, 0, 0xffffffff);
                vertex(out, m, next + r, y + h / 5, 0, 0xfff8fdff);
                vertex(out, m, next - r, y + h / 5, 0, 0xbeb9dfff);
                x = next;
            }
            float t = (time * .012f + phase) % 1;
            m.translate(.31f * w * MathHelper.sin(phase + t * 5), (1 - t) * h, -.003f);
            LunarRenderer.star(out, m, Math.min(.064f, w * .21f) * MathHelper.sin(t * MathHelper.PI));
        }
    }

    private static void flower(VertexConsumer out, MatrixStack.Entry m, Frame frame, int slot, boolean opening) {
        float open = opening ? Math.clamp(frame.strikeAge / 8, 0, 1) : 0;
        boolean lunar = frame.lunar;
        float growth = opening || slot < frame.effect.buds() - 1 ? 1 : Math.clamp((frame.elapsed + 2) / 9, .06f, 1);
        float pulse = MathHelper.sin(frame.elapsed * .19f + slot) * .007f;
        m.scale(growth, growth, growth);
        m.rotate(new Quaternionf().rotationZ(frame.elapsed * .018f));
        if (lunar) crystal(out, m, .039f, .02f, -.18f, -.24f, 0xff291338, 0xff66278a, 0xffac62ec);
        else crystal(out, m, .039f, .02f, -.18f, -.24f, 0xff311526, 0xff712425, 0xfff45c13);
        m.translate(0, 0, -.09f);
        for (int i = 0; i < 2; i++) {
            var leaf = m.copy();
            leaf.rotate(new Quaternionf().rotationY(i == 0 ? 1.03f : -1.03f));
            if (lunar) crystal(out, leaf, .046f, 0, -.09f, -.18f, 0xff311047, 0xff722391, 0xffdaa6ff);
            else crystal(out, leaf, .046f, 0, -.09f, -.18f, 0xff3d1926, 0xff993010, 0xffffb025);
        }
        m.translate(0, 0, -.105f);
        for (int i = 0; i < 6; i++) {
            m.rotate(new Quaternionf().rotationZ(MathHelper.PI / 3));
            float radius = .124f + pulse + .19f * open;
            float tip = .095f + open * .38f;
            float drop = open * open * .24f;
            int edge = i % 2 == 0 ? 0xffff4012 : 0xffde192e;
            if (lunar) edge = i % 2 == 0 ? 0xffe50039 : 0xff99043a;
            // Each petal folds around the core, then flies out on impact.
            vertex(out, m, -.018f, drop, 0, 0xffbc1932);
            vertex(out, m, -.059f, radius + drop, -.1f, edge);
            vertex(out, m, 0, tip + drop, -.21f + open * .17f, lunar ? 0xffff90af : 0xffffed61);
            vertex(out, m, .059f, radius + drop, -.1f, lunar ? 0xffef073f : 0xffff8614);
        }
        if (lunar) {
            crystal(out, m, .073f + pulse, 0, -.16f, -.27f, 0xffd64b83, 0xfff6caff, 0xffffffff);
            m.translate(0, 0, -.265f);
            LunarRenderer.star(out, m, .082f + pulse);
        } else crystal(out, m, .064f + pulse, 0, -.12f, -.24f, 0xffff3e16, 0xffffa512, 0xffffff9e);
    }

    private static void thorns(VertexConsumer out, MatrixStack.Entry m, Frame frame, int slot) {
        float strike = Math.clamp(frame.strikeAge / 4, 0, 1);
        float plunge = MathHelper.sin(strike * MathHelper.HALF_PI);
        float regrow = Math.clamp((frame.strikeAge - 5) / 9, 0, 1);
        float length = (.31f + slot % 2 * .09f) * (.44f + .56f * regrow);
        if (frame.lunar) {
            int stacks = frame.effect.stacks();
            boolean bursting = frame.effect.spent() == 5 && frame.strikeAge < 10;
            if (slot < stacks || bursting) {
                var spear = m.copy();
                float flash = bursting ? frame.strikeAge / 10 : 0;
                float arrival = slot == stacks - 1 || bursting ? .74f * (1 - plunge) : 0;
                spear.translate(.068f, -.03f, -.10f - arrival - flash * .94f);
                spear.rotate(new Quaternionf().rotationY(.42f + flash).rotateX(-.39f));
                spear.scale(1 - flash, 1 - flash, 1 - flash);
                int mid = bursting ? 0xffffffff : 0xff673fff + stacks * 0x001d2500;
                crystal(out, spear, .085f, .25f, -.26f, -.59f, 0xff5d30b4, mid, 0xffffffff);
                spear.translate(0, 0, -.59f);
                LunarRenderer.star(out, spear, .037f + .015f * stacks);
            }
            crystal(out, m, .093f, .045f, -.067f, -length, 0xff302081, 0xff885aff, 0xfff2eeff);
            m.rotate(new Quaternionf().rotationY(-.74f));
            crystal(out, m, .055f, .015f, -.057f, -length * .7f, 0xff532597, 0xffad6aff, 0xffd3faff);
            return;
        }
        if (frame.strikeAge < 7) {
            var spear = m.copy();
            spear.translate(0, 0, -.86f + 1.07f * plunge);
            crystal(out, spear, .09f, -.59f, -.39f, .07f, 0xff3ab9ef, 0xffafffff, 0xffffffff);
        }
        crystal(out, m, .108f, .045f, -.067f, -length, 0xff266ab4, 0xff50f6ff, 0xfff0ffff);
        m.rotate(new Quaternionf().rotationY(.73f));
        crystal(out, m, .051f, .015f, -.057f, -length * .7f, 0xff0d635d, 0xff54edcd, 0xffcbfff8);
        m.rotate(new Quaternionf().rotationY(-1.38f));
        crystal(out, m, .043f, .015f, -.03f, -length * .48f, 0xff3270b5, 0xff8fdcff, 0xffffffff);
    }

    static void crystal(VertexConsumer out, MatrixStack.Entry m, float r, float base, float shoulder,
                                float tip, int root, int mid, int highlight) {
        for (int i = 0; i < 5; i++) {
            float a = i * MathHelper.TAU / 5, b = (i + 1) * MathHelper.TAU / 5;
            vertex(out, m, 0, 0, base, root);
            vertex(out, m, r * MathHelper.cos(a), r * MathHelper.sin(a), shoulder, i == 1 ? highlight : mid);
            vertex(out, m, 0, 0, tip, highlight);
            vertex(out, m, r * MathHelper.cos(b), r * MathHelper.sin(b), shoulder, i % 2 == 0 ? root : mid);
        }
    }

    static void vertex(VertexConsumer out, MatrixStack.Entry m, float x, float y, float z, int color) {
        out.vertex(m, x, y, z).color(color).texture(.5f, .5f).overlay(OverlayTexture.DEFAULT_UV)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(m, 0, 0, -1);
    }
}
