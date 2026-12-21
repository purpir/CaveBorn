package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import ru.purpir.component.ModComponents;
import ru.purpir.solar.BladeDance;
import ru.purpir.solar.BladeDance.Blade;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class BladeDanceRenderer {
    private record Sword(ItemRenderState model, Vec3d position, Quaternionf rotation, float scale) {}
    private static final RenderStateDataKey<List<Sword>> SWORDS = RenderStateDataKey.create();
    private static final Map<Blade, ItemStack> ICONS = new EnumMap<>(Blade.class);

    private BladeDanceRenderer() {}

    public static void register() {
        for (Blade blade : BladeDance.MATERIALS) {
            var stack = new ItemStack(blade.item);
            stack.set(ModComponents.SOLAR_INFUSED, true);
            stack.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            ICONS.put(blade, stack);
        }
        WorldRenderEvents.END_EXTRACTION.register(BladeDanceRenderer::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(BladeDanceRenderer::render);
        HudRenderCallback.EVENT.register((context, ticks) -> hud(context));
    }

    private static void extract(WorldExtractionContext context) {
        var client = MinecraftClient.getInstance();
        var camera = context.camera();
        List<Sword> swords = new ArrayList<>();
        context.worldState().setData(SWORDS, swords);
        if (client.player == null) return;
        float delta = context.tickCounter().getTickProgress(false);
        double now = context.world().getTime() + delta;
        Vec3d view = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
        for (var player : context.world().getPlayers()) {
            if (!player.isAlive() || player.isSpectator() || player.isInvisibleTo(client.player)
                    || player.squaredDistanceTo(camera.getPos()) > 64 * 64) continue;
            var motion = player.getAttached(BladeDance.MOTION);
            boolean volley = motion != null && motion.volley();
            if (!volley && BladeDance.infused(player.getMainHandStack()) == null) continue;
            var blades = volley ? motion.blades() : BladeDance.of(player).blades();
            if (blades.isEmpty()) continue;
            boolean firstPerson = player == client.getCameraEntity() && client.options.getPerspective().isFirstPerson();
            double progress = motion == null ? 0 : Math.clamp((now - motion.start()) / motion.duration(), 0, 1);
            var center = player.getLerpedPos(delta).add(0, player.getHeight() * 0.47, 0);
            for (int i = 0; i < blades.size(); i++) {
                Blade blade = blades.get(i);
                double angle = ((volley ? motion.start() : now) * 0.065) % Math.TAU + i * Math.TAU / blades.size();
                double bob = Math.sin(angle * 2);
                Vec3d pos = center.add(1.28 * Math.cos(angle), 0.14 * bob, 1.28 * Math.sin(angle));
                // World-space banking and local spin are independent of the viewing camera.
                var rotation = new Quaternionf().rotationY((float) -angle).rotateZ(-0.25f + 0.06f * (float) bob).rotateX(-0.16f);
                float spin = (float) ((now * 0.225 + i * 2.34) % Math.TAU);
                float scale = firstPerson ? 0.36f : 0.73f;
                if (motion != null && i < motion.blades().size()) {
                    var target = context.world().getEntityById(motion.target(i));
                    if (target != null) {
                        Vec3d end = target.getLerpedPos(delta).add(0, target.getHeight() * 0.55, 0);
                        double reach = volley ? progress : Math.sin(progress * Math.PI);
                        Vec3d direction;
                        if (blade == Blade.BRONZE && reach > 0.45) {
                            var behind = BladeDance.behind(end, target.getBodyYaw());
                            pos = behind.lerp(end, (reach - 0.45) / 0.55);
                            direction = end.subtract(behind);
                        } else {
                            // Point the tip along the tangent of the existing attack arc.
                            direction = end.subtract(pos).add(0, Math.PI * Math.cos(Math.PI * reach) * 0.65, 0);
                            pos = pos.lerp(end, reach).add(0, Math.sin(Math.PI * reach) * 0.65, 0);
                        }
                        if (direction.lengthSquared() > 1e-6) {
                            Vec3d axis = direction.normalize();
                            var thrust = new Quaternionf().rotationTo(0, 1, 0, (float) axis.x, (float) axis.y, (float) axis.z);
                            rotation.slerp(thrust, (float) Math.min(1, reach * 2.5));
                        }
                        spin += (float) (reach * Math.PI);
                        scale += (float) reach * 0.2f;
                    } else if (volley) continue;
                }
                Vec3d relative = pos.subtract(camera.getPos());
                if (firstPerson) {
                    // Keep the crosshair clear even while looking down through the orbit.
                    double alignment = relative.normalize().dotProduct(view);
                    scale *= (float) Math.clamp((0.995 - alignment) / 0.04, 0, 1);
                    if (scale < 0.04f) continue;
                }
                var model = new ItemRenderState();
                client.getItemModelManager().updateForLivingEntity(model, ICONS.get(blade), ItemDisplayContext.NONE, player);
                // Align the diagonal item with local Y so it spins from grip to tip.
                rotation.rotateY(spin).rotateZ((float) (Math.PI / 4));
                swords.add(new Sword(model, relative, rotation, scale));
            }
        }
    }

    private static void render(WorldRenderContext context) {
        var matrices = context.matrices();
        for (var sword : context.worldState().getDataOrDefault(SWORDS, List.of())) {
            matrices.push();
            matrices.translate(sword.position());
            matrices.multiply(sword.rotation());
            matrices.scale(sword.scale(), sword.scale(), sword.scale());
            sword.model().render(matrices, context.commandQueue(), LightmapTextureManager.MAX_LIGHT_COORDINATE,
                OverlayTexture.DEFAULT_UV, 0);
            matrices.pop();
        }
    }

    private static void hud(DrawContext g) {
        var client = MinecraftClient.getInstance();
        var player = client.player;
        if (player == null || client.options.hudHidden || player.isSpectator()
                || BladeDance.infused(player.getMainHandStack()) == null) return;
        drawHud(g, BladeDance.of(player));
    }

    static HudPart.Box drawHud(DrawContext g, BladeDance state) {
        var client = MinecraftClient.getInstance();
        var box = HudPart.BLADES.place(g, g.getScaledWindowWidth() - 84,
            g.getScaledWindowHeight() - (g.getScaledWindowWidth() < 354 ? 96 : 57), 82, 36);
        box.push(g);
        int x = 0, y = 0;
        boolean ready = state.points() == BladeDance.MAX;
        int gold = ready ? 0xffffe992 : 0xffe6ad46;
        g.fill(x, y, x + 82, y + 36, 0xc0181724);
        for (int i = 0; i < 4; i++) {
            int left = x + 2 + i * 20;
            g.fill(left, y + 2, left + 18, y + 20, 0xff322f39);
            if (i < state.blades().size()) g.drawItem(ICONS.get(state.blades().get(i)), left + 1, y + 3);
            int fill = Math.clamp(state.points() - BladeDance.STEP * i, 0, BladeDance.STEP) * 18 / BladeDance.STEP;
            g.fill(left, y + 20, left + 18, y + 23, 0xff56515a);
            g.fill(left, y + 20, left + fill, y + 23, gold);
        }
        Text label = ready ? Text.translatable("hud.caveborn.blade_dance.ready")
            : Text.translatable("hud.caveborn.blade_dance", state.points());
        g.drawCenteredTextWithShadow(client.textRenderer, label, x + 41, y + 25, ready ? gold : 0xfffff4d2);
        g.getMatrices().popMatrix();
        return box;
    }
}
