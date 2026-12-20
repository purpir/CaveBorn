package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.event.SolarAvatar;
import ru.purpir.solar.ArmorSet;

public final class SolarWings extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final RenderLayer LIGHT = RenderLayer.getEntityTranslucentEmissive(
        Identifier.of("caveborn", "textures/gui/elemental/white.png"));
    private record Pose(double time, double opening) {}

    private SolarWings(PlayerEntityRenderer<?> renderer) {
        super(renderer);
    }

    public static void register() {
        WandererWings.register();
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) helper.register(new SolarWings(player));
        });
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float headYaw, float headPitch) {
        var world = MinecraftClient.getInstance().world;
        if (world == null || state.invisible || state.spectator ||
            !(world.getEntityById(state.id) instanceof PlayerEntity player) || !player.isAlive()) return;
        boolean leather = ArmorSet.LEATHER.full(player);
        if (leather && (player.isInSwimmingPose() || player.isSleeping())) return;
        double age = state.age;
        double left = player.getAttachedOrElse(SolarAvatar.UNTIL, 0L) - world.getTime() - (age - player.age);
        if (!leather && left <= 0) return;

        // Vanilla already interpolated the body yaw, movement, crouch and attack pose.
        // Work in torso coordinates so the roots move with the chestplate on every frame.
        matrices.push();
        getContextModel().body.applyTransform(matrices);
        matrices.translate(0, leather ? .10 : .21, 0);
        matrices.scale(1, -1, -1);
        if (leather) {
            double spread = WandererWings.spread(player, age);
            queue.submitCustom(matrices, Facet.LAYER,
                (entry, out) -> WandererWings.draw(new Facet(entry, out), age, spread));
        } else {
            matrices.translate(0, 0, -.28);
            double progress = Math.clamp(Math.min(SolarAvatar.DURATION - left, left) / 7, 0, 1);
            var pose = new Pose(age, progress * progress * (3 - 2 * progress));
            queue.submitCustom(matrices, LIGHT, (entry, out) -> draw(new Facet(entry, out), pose));
        }
        matrices.pop();
    }

    private static void draw(Facet f, Pose p) {
        f.gem(Vec3d.ZERO, .15, .31, 0xfffff8b8, 0xffff930c);
        for (int side = -1; side <= 1; side += 2) {
            for (int row = 0; row < 3; row++) {
                double beat = Math.sin(p.time * .18 - row * .56);
                Vec3d root = new Vec3d(side * .10, .18 - row * .18, 0);
                double angle = .84 - row * .68 + .065 * beat;
                double length = (row == 0 ? 1.94 : row == 1 ? 1.75 : 1.24) * p.opening;
                Vec3d axis = new Vec3d(side * Math.cos(angle), Math.sin(angle), -.19 + beat * .11);
                Vec3d up = new Vec3d(-side * Math.sin(angle), Math.cos(angle), 0);
                Vec3d depth = axis.crossProduct(up).multiply(.36);
                Vec3d joint = root.add(axis.multiply(length * .51)).add(up.multiply(.14));
                f.rod(root, joint, .052, .09, 0xfffff9c2, 0xffffad14);
                // Each feather narrows from a raised spine into a translucent tip.
                for (int i = 0; i < 7; i++) {
                    double t = i / 6d;
                    Vec3d base = root.lerp(joint, 1 - t * .86);
                    Vec3d tip = root.add(axis.multiply(length * (1 - .52 * t)))
                        .add(up.multiply((.22 - .65 * t) * p.opening)).add(0, 0, -.09 * t);
                    Vec3d ridge = base.lerp(tip, .43).add(up.multiply(.055));
                    f.tube(base, ridge, up, depth, .027, .088, 0xfffff4a1, 0xffffa31a);
                    f.tube(ridge, tip, up, depth, .088, 0, 0xfaffed83, 0xe6ffac12);
                    Vec3d edge = ridge.add(0, 0, -.033);
                    f.rod(edge, tip, .016, 0, 0xfffffdda, 0xffffda54);
                }
            }
        }
    }

}
