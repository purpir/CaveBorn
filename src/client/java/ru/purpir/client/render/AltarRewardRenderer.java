package ru.purpir.client.render;

import com.mojang.blaze3d.platform.DepthTestFunction;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import ru.purpir.eventaltar.AltarFlight;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

public final class AltarRewardRenderer extends GoldenLight {
    private static final RenderLayer LAYER = layer("altar_reward", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private record Burst(AltarFlight arc, long start) {}
    private record Frame(AltarFlight arc, double age) {}
    private static final ArrayDeque<Burst> BURSTS = new ArrayDeque<>();
    private static final RenderStateDataKey<List<Frame>> FRAMES = RenderStateDataKey.create();

    private AltarRewardRenderer(VertexConsumer out, MatrixStack.Entry matrix) {
        super(out, matrix);
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(AltarFlight.ID, (arc, ctx) -> {
            if (arc.ticks() < 0 || arc.ticks() > 20) return;
            if (BURSTS.size() >= 32) BURSTS.removeFirst();
            BURSTS.add(new Burst(arc, ctx.player().getEntityWorld().getTime()));
        });
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> BURSTS.clear());
        WorldRenderEvents.END_EXTRACTION.register(ctx -> {
            long now = ctx.world().getTime();
            BURSTS.removeIf(b -> now - b.start >= b.arc.ticks() + 16 || b.start > now + 1);
            if (BURSTS.isEmpty()) return;
            var frames = new ArrayList<Frame>();
            var eye = ctx.camera().getPos();
            float delta = ctx.tickCounter().getTickProgress(false);
            for (var b : BURSTS) {
                var arc = b.arc;
                var local = new AltarFlight(arc.start().subtract(eye), arc.end().subtract(eye), arc.ticks());
                frames.add(new Frame(local, max(0, now - b.start + delta)));
            }
            ctx.worldState().setData(FRAMES, frames);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            var frames = ctx.worldState().getDataOrDefault(FRAMES, List.of());
            if (frames.isEmpty()) return;
            var fx = new AltarRewardRenderer(ctx.consumers().getBuffer(LAYER), ctx.matrices().peek());
            for (var frame : frames) fx.draw(frame.arc, frame.age);
        });
    }

    private void draw(AltarFlight arc, double age) {
        if (arc.ticks() > 0) {
            var right = arc.end().subtract(arc.start()).crossProduct(UP).normalize();
            var center = arc.start().add(0, .22, 0);
            if (age < 16) seal(center, right, age);
            // Two counterposed curls of stardust trace the same ballistic arc as the items.
            for (int i = 0; i < 32; i++) {
                double delay = i * .24;
                double time = age - delay;
                if (time < 0 || time > arc.ticks()) continue;
                double angle = time * .63 + delay * .33 + (i % 2) * PI;
                double width = .17 + delay * .027 + .11 * sin(PI * time / arc.ticks());
                var pos = arc.point(time).add(0, .23, 0).add(polar(right, UP, angle, width));
                double fade = (1 - delay / 8) * min(1, pos.lengthSquared() * 1.6);
                if (i % 5 == 0) spark(pos, .10 * sqrt(fade), angle, fade);
                else mote(pos, .052, angle, fade);
            }
        }
        double t = (age - arc.ticks()) / 16;
        if (t < 0 || t >= 1) return;
        // A low crown around the recipient leaves the first-person view clear.
        for (int i = 0; i < 28; i++) {
            double a = i * 2.39996 + t * .45;
            double radius = (.45 + (i % 5) * .095) * (1 - pow(1 - t, 3));
            var pos = arc.end().add(cos(a) * radius, t * (1.3 + .24 * (i % 4)) - 1.18 * t * t, sin(a) * radius);
            if (i % 4 == 0) spark(pos, .085, a, 1 - t);
            else mote(pos, .065, a, 1 - t);
        }
    }

    private void seal(Vec3d center, Vec3d right, double age) {
        double fade = min(1, (16 - age) / 9);
        double radius = .22 + .44 * (1 - exp(-age * .48));
        spark(center, .55 * exp(-age * .18) + .11, age * .13, fade);
        for (int i = 0; i < 48; i++) {
            double a = TAU * i / 48 + age * .042;
            double b = a + TAU / 48;
            var u = polar(right, UP, a, 1);
            var v = polar(right, UP, b, 1);
            var p = center.add(u.multiply(radius));
            var q = center.add(v.multiply(radius));
            strip(p, q, q.add(v.multiply(.082)), p.add(u.multiply(.082)), AMBER, .65 * fade, 0);
            strip(p, q, q.subtract(v.multiply(.018)), p.subtract(u.multiply(.018)), GOLD, fade, .8 * fade);
            if (i % 6 == 0) spark(p, i % 12 == 0 ? .175 : .105, a, fade);
            else if (i % 2 == 0) {
                var fleck = center.add(u.multiply(radius + age * (.025 + .011 * (i % 5))));
                mote(fleck, .077, a, fade);
            }
        }
    }

    private void mote(Vec3d center, double radius, double angle, double fade) {
        Vec3d normal = center.normalize();
        Vec3d right = normal.crossProduct(abs(normal.y) > .95 ? new Vec3d(1, 0, 0) : UP).normalize();
        Vec3d tip = polar(right, normal.crossProduct(right), angle, radius * sqrt(fade));
        Vec3d side = normal.crossProduct(tip).multiply(.42);
        vertex(center.add(tip), WHITE, fade);
        vertex(center.add(side), GOLD, fade);
        vertex(center.subtract(tip), AMBER, fade * .4);
        vertex(center.subtract(side), GOLD, fade);
    }

    private static Vec3d polar(Vec3d x, Vec3d y, double a, double r) {
        return x.multiply(cos(a) * r).add(y.multiply(sin(a) * r));
    }
}
