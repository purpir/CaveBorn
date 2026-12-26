package ru.purpir.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.entity.state.FishingBobberEntityState;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.util.math.Vec3d;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarArsenal;
import ru.purpir.event.SolarCastVisual;
import ru.purpir.event.SolarEye;
import ru.purpir.event.SolarHornAbility;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

public final class SolarCastRenderer extends GoldenLight {
    public static final RenderStateDataKey<Vec3d> CHAIN_OFFSET = RenderStateDataKey.create();
    private static final RenderLayer LIGHT = layer("solar_cast", DepthTestFunction.LEQUAL_DEPTH_TEST);
    private static final Vec3d UP = new Vec3d(0, 1, 0), Z = new Vec3d(0, 0, 1);
    private static final RenderLayer BLOOM = layer("solar_bloom", DepthTestFunction.LEQUAL_DEPTH_TEST, BlendFunction.LIGHTNING);
    private static final int ICE = 0x65eaff, EMBER = 0xff4310, HONEY = 0xffcb51, PEARL = 0xfff9cd;
    private enum Shape { HORN, NOVA, BEAM, MARK, CHAIN, SNOW, FIRE, EMBER }
    private record Frame(Shape shape, Vec3d pos, Vec3d axis, double age) {}
    private static final RenderStateDataKey<List<Frame>> FRAMES = RenderStateDataKey.create();

    public static void register() {
        WorldRenderEvents.END_EXTRACTION.register(SolarCastRenderer::extract);
        WorldRenderEvents.AFTER_ENTITIES.register(SolarCastRenderer::render);
    }

    private static void extract(WorldExtractionContext ctx) {
        var world = ctx.world();
        float delta = ctx.tickCounter().getTickProgress(false);
        Vec3d camera = ctx.camera().getPos();
        double now = world.getTime() + delta;
        var frames = new ArrayList<Frame>();
        for (var cast : SolarCastVisual.active(world)) {
            double age = now - cast.start();
            if (age < 0 || age >= cast.duration() || cast.origin().squaredDistanceTo(camera) > 128 * 128) continue;
            Shape shape = switch (cast.kind()) {
                case HORN -> Shape.HORN;
                case NOVA -> Shape.NOVA;
                case BEAM -> Shape.BEAM;
                case FLINT -> null;
            };
            if (shape != null) frames.add(new Frame(shape, cast.origin().subtract(camera), Vec3d.ZERO, age));
        }
        for (var player : world.getPlayers()) {
            Integer id = player.getAttached(SolarEye.MARK);
            if (id == null) continue;
            var target = world.getEntityById(id);
            if (target != null) frames.add(new Frame(Shape.MARK,
                target.getLerpedPos(delta).subtract(camera).add(0, target.getHeight() * .55, 0), Vec3d.ZERO, now));
        }
        for (var state : ctx.worldState().entityRenderStates) {
            if (!(state instanceof FishingBobberEntityState hook)) continue;
            Vec3d offset = hook.getData(CHAIN_OFFSET);
            if (offset == null) continue;
            Vec3d p = new Vec3d(hook.x, hook.y + .25, hook.z).subtract(camera);
            frames.add(new Frame(Shape.CHAIN, p, p.add(offset), now));
        }
        for (var e : world.getEntities()) {
            if (!(e instanceof SnowballEntity || e instanceof SmallFireballEntity)
                    || e.squaredDistanceTo(camera) > 96 * 96) continue;
            Vec3d p = e.getLerpedPos(delta).subtract(camera).add(0, .12, 0);
            if (e instanceof SnowballEntity snow && SolarInfusionSystem.isInfused(snow.getStack())) {
                frames.add(new Frame(Shape.SNOW, p, e.getVelocity().normalize(), e.age + delta));
            } else if (e instanceof SmallFireballEntity && e.hasAttached(SolarArsenal.FRAGMENT)) {
                frames.add(new Frame(e.getAttachedOrElse(SolarArsenal.FRAGMENT, false) ? Shape.EMBER : Shape.FIRE,
                    p, e.getVelocity().normalize(), e.age + delta));
            }
        }
        ctx.worldState().setData(FRAMES, frames);
    }

    private static void render(WorldRenderContext ctx) {
        var frames = ctx.worldState().getDataOrDefault(FRAMES, List.of());
        if (frames.isEmpty()) return;
        // Lay down warm colour first so the additive light also reads against a bright sky.
        var color = new SolarCastRenderer(ctx.consumers().getBuffer(LIGHT), ctx.matrices().peek());
        for (Frame f : frames) color.body(f);
        var light = new SolarCastRenderer(ctx.consumers().getBuffer(BLOOM), ctx.matrices().peek());
        for (Frame f : frames) {
            switch (f.shape) {
                case HORN -> light.wave(f.pos, f.age);
                case NOVA -> light.nova(f.pos, f.age);
                case MARK -> light.sigil(f.pos, f.age, false);
                case BEAM -> light.column(f.pos, f.age);
                case CHAIN -> light.cable(f.pos, f.axis, f.age, false);
                default -> light.comet(f);
            }
        }
    }

    private SolarCastRenderer(VertexConsumer out, MatrixStack.Entry matrix) { super(out, matrix); }

    private static Vec3d radial(double a) { return new Vec3d(cos(a), 0, sin(a)); }

    private static Vec3d tangent(Vec3d v) {
        return v.crossProduct(abs(v.y) > .95 ? Z : UP).normalize();
    }

    private static double phase(double seed) { return seed - floor(seed); }
    private static double unit(double v) { return max(0, min(1, v)); }

    // Feather both edges of a ribbon. Neighbouring spans share their end widths.
    private void ribbon(Vec3d a, Vec3d b, Vec3d u, Vec3d v, int color, double start, double end) {
        vertex(a, color, start);
        vertex(b, color, end);
        vertex(b.add(v), color, 0);
        vertex(a.add(u), color, 0);
        vertex(a, color, start);
        vertex(b, color, end);
        vertex(b.subtract(v), color, 0);
        vertex(a.subtract(u), color, 0);
    }

    private void streak(Vec3d a, Vec3d b, double width, int color, double alpha) {
        Vec3d side = a.crossProduct(b).normalize().multiply(width);
        ribbon(a, b, side, side.multiply(.2), color, alpha, 0);
    }

    private void halo(Vec3d p, double size, int color, double alpha) {
        if (alpha <= 0 || size <= 0) return;
        Vec3d x = tangent(p.normalize()).multiply(size), y = p.normalize().crossProduct(x);
        Vec3d prev = p.add(x);
        for (int i = 1; i <= 16; i++) {
            double a = TAU * i / 16;
            Vec3d next = p.add(x.multiply(cos(a))).add(y.multiply(sin(a)));
            strip(p, p, prev, next, color, alpha, 0);
            prev = next;
        }
    }

    private void flare(Vec3d p, double size, int color, double alpha) {
        halo(p, size, color, alpha * .24);
        halo(p, size * .42, color, alpha * .54);
        halo(p, size * .15, PEARL, alpha);
        Vec3d x = tangent(p.normalize()).multiply(size);
        ribbon(p.subtract(x), p, Vec3d.ZERO, UP.multiply(size * .038), color, 0, alpha * .7);
        ribbon(p, p.add(x), UP.multiply(size * .038), Vec3d.ZERO, color, alpha * .7, 0);
    }

    // Small diamonds trail a tapered streak. Keep a minimum angular size at a distance.
    private void mote(Vec3d p, Vec3d tail, double size, int color, double alpha) {
        if (alpha < .02 || p.lengthSquared() < .18) return;
        double w = min(p.length() * .009, max(size, p.length() * .00165));
        Vec3d side = p.crossProduct(tail).normalize().multiply(w);
        Vec3d tip = tail.normalize().multiply(w * 1.6);
        vertex(p.subtract(tip), WHITE, alpha);
        vertex(p.add(side), color, alpha);
        vertex(p.add(tip), WHITE, alpha);
        vertex(p.subtract(side), color, alpha);
        ribbon(p, p.add(tail), side.multiply(1.6), Vec3d.ZERO, color, alpha * .86, 0);
    }

    private void body(Frame f) {
        Vec3d p = f.pos;
        double age = f.age;
        switch (f.shape) {
            case HORN -> {
                double r = SolarHornAbility.RADIUS * unit(age / SolarHornAbility.TRAVEL);
                shell(p, r, age, unit((25 - age) / 10), GOLD);
            }
            case NOVA -> {
                double fade = unit((16 - age) / 10);
                shell(p, 5.5 * unit(age / 6), age, fade, EMBER);
                halo(p, 5.2 * fade, 0xff2909, .88 * fade);
            }
            case BEAM -> {
                double fade = unit((24 - age) / 14);
                Vec3d side = tangent(p.normalize());
                ribbon(p, p.add(0, 96, 0), side.multiply(2.5 * fade), side.multiply(1.25 * fade), AMBER, .88 * fade, fade * .4);
            }
            case CHAIN -> cable(p, f.axis, age, true);
            case MARK -> sigil(p, age, true);
            default -> {
                double size = size(f);
                halo(p, size * 2.4, f.shape == Shape.SNOW ? 0x199eff : 0xf33b08, .95);
                halo(p, size * 1.2, f.shape == Shape.SNOW ? ICE : AMBER, 1);
            }
        }
    }

    // A rippling shell. Grazing angles catch the light; a viewer inside sees a faint veil.
    private void shell(Vec3d center, double r, double age, double fade, int color) {
        if (r < .1) return;
        int n = center.lengthSquared() > 45 * 45 ? 32 : 72;
        Vec3d[] row = new Vec3d[n + 1];
        double[] opacity = new double[n + 1];
        for (int j = -12; j <= 12; j++) {
            double lat = PI * j / 24;
            Vec3d left = null, aboveLeft = null;
            double leftAlpha = 0, aboveAlpha = 0;
            for (int i = 0; i <= n; i++) {
                double a = TAU * i / n;
                Vec3d normal = radial(a).multiply(cos(lat)).add(0, sin(lat), 0);
                double noise = sin(a * 7 + lat * 6 + age * .28) * sin(lat * 9 - age * .43 + a * 3);
                Vec3d p = center.add(normal.multiply(r * (1 + .014 * noise * cos(lat))));
                double rim = 1 - abs(normal.dotProduct(p.normalize()));
                double alpha = fade * (.022 + .68 * pow(rim, 3) + .09 * pow(.5 + .5 * noise, 4));
                if (i > 0 && j > -12) {
                    vertex(aboveLeft, color, aboveAlpha);
                    vertex(row[i], color, opacity[i]);
                    vertex(p, color, alpha);
                    vertex(left, color, leftAlpha);
                }
                aboveLeft = row[i];
                aboveAlpha = opacity[i];
                row[i] = left = p;
                opacity[i] = leftAlpha = alpha;
            }
        }
    }

    private void wave(Vec3d center, double age) {
        double r = SolarHornAbility.RADIUS * unit(age / SolarHornAbility.TRAVEL);
        double fade = unit((25 - age) / 10);
        if (r < .1) return;
        // Interference of two travelling waves along the leading edge, then a soft echo.
        for (int k = 0; k < 3; k++) {
            Vec3d prev = null, width = null;
            double prevAlpha = 0;
            for (int i = 0; i <= 144; i++) {
                double a = TAU * i / 144;
                double pulse = .5 + .5 * sin(a * 9 - age * .61 + sin(5 * a + age * .29));
                double lift = sin(a * 6 + age * .41 + k) * .22 + sin(a * 11 - age * .35 + 2 * k) * .09;
                double h = -.46 + lift + k * .11;
                Vec3d p = center.add(radial(a).multiply(r * (1 - k * .038))).add(0, h, 0);
                Vec3d edge = UP.multiply((.46 + .74 * pulse) * (1 - .18 * k));
                double alpha = fade * (.46 + .48 * pulse) / (k + 1);
                if (prev != null) {
                    ribbon(prev, p, width, edge, AMBER, prevAlpha, alpha);
                    ribbon(prev, p, UP.multiply(.095), UP.multiply(.095), HONEY, prevAlpha, alpha);
                }
                prev = p;
                width = edge;
                prevAlpha = alpha;
            }
        }
        // Short curved wavelets race up the shell and break into golden dust.
        for (int i = 0; i < 44; i++) {
            double start = i * 2.39996 + age * .028;
            double lat = phase(i * .618 + age * .026) * 1.48;
            Vec3d prev = null;
            double last = 0;
            for (int j = 0; j <= 12; j++) {
                double t = j / 12.;
                double a = start + t * (.19 + .52 * phase(i * .328));
                double b = lat + .065 * sin(a * 6 + i + age * .23) - .07;
                Vec3d p = center.add(radial(a).multiply(r * cos(b))).add(0, r * sin(b), 0);
                double light = sin(t * PI) * fade * (1 - lat / 1.5);
                if (prev != null) {
                    Vec3d side = p.crossProduct(prev).normalize();
                    ribbon(prev, p, side.multiply(.24), side.multiply(.24), GOLD, last * .34, light * .34);
                    ribbon(prev, p, side.multiply(.04), side.multiply(.04), PEARL, last * .76, light * .76);
                }
                prev = p;
                last = light;
            }
        }
        for (int i = 0; i < 320; i++) {
            double t = phase(i * .71832 + age * .043);
            double a = i * 2.39996 + .08 * t;
            double lift = t * t * (1 + phase(i * .4317) * 3.3);
            Vec3d dir = radial(a);
            Vec3d p = center.add(dir.multiply(r * (1 - .14 * t))).add(0, lift - .8, 0);
            mote(p, dir.multiply(-.42).add(0, -.2 - lift * .14, 0), .017 + .04 * (1 - t), HONEY, fade * sin(PI * t));
            if (i % 11 == 0) flare(p, .42, GOLD, fade * sin(PI * t));
        }
    }

    private void nova(Vec3d p, double age) {
        double t = age / 16, flash = exp(-age * .18);
        double r = 5.5 * unit(age / 6);
        flare(p, 3 + 6 * flash, AMBER, unit(1.45 - t * 1.45));
        // Stratified directions on a sphere, each hot fragment cools and slows independently.
        for (int i = 0; i < 250; i++) {
            double y = 2 * (i + .5) / 250 - 1;
            Vec3d dir = radial(i * 2.399963).multiply(sqrt(1 - y * y)).add(0, y, 0);
            double distance = (.35 + phase(i * .31207)) * (1 - exp(-age * .19)) * 5.6;
            Vec3d head = p.add(dir.multiply(distance)).add(0, .4 * t - 1.4 * t * t, 0);
            double fade = unit((1 - t) * (1 + phase(i * .217) * 2));
            Vec3d tail = dir.multiply(-(.12 + 1.6 * flash)).add(0, .2 * t, 0);
            mote(head, tail, .016 + .04 * flash, i % 4 == 0 ? GOLD : AMBER, fade);
            if (i % 5 == 0) {
                streak(head, head.add(tail.multiply(2)), .12 + .25 * flash, EMBER, .61 * fade);
                flare(head, .34 + .55 * flash, EMBER, fade);
            }
            if (i % 3 == 0) halo(p.add(dir.multiply(r * .85)), 1.6 * (1 - t), EMBER, .33 * fade);
        }
    }

    private void sigil(Vec3d p, double age, boolean base) {
        Vec3d facing = p.normalize(), x = tangent(facing), y = facing.crossProduct(x);
        Vec3d center = p.subtract(facing.multiply(min(1.25, p.length() * .45)));
        // A broken solar disk leaves the target visible through the scope.
        for (int i = 0; i < 4; i++) {
            double a = i * PI / 2 + age * .056;
            Vec3d axis = x.multiply(cos(a)).add(y.multiply(sin(a)));
            Vec3d jewel = center.add(axis.multiply(.61));
            if (!base) {
                flare(jewel, .19, GOLD, .93);
                streak(jewel, center.add(axis.multiply(.32)), .05, WHITE, 1);
            }
            Vec3d prev = jewel;
            for (int j = 1; j <= 20; j++) {
                double b = a + j * PI / 40;
                Vec3d dir = x.multiply(cos(b)).add(y.multiply(sin(b)));
                Vec3d next = center.add(dir.multiply(.61));
                double w = (base ? .071 : .033) * sin(PI * (j - .5) / 20);
                ribbon(prev, next, prev.subtract(center).multiply(w), dir.multiply(w * .61), base ? AMBER : HONEY, .96, .96);
                prev = next;
            }
        }
    }

    private void column(Vec3d p, double age) {
        double fade = unit((24 - age) / 14), flash = exp(-age * .2);
        Vec3d sky = p.add(0, 96, 0), side = tangent(p.normalize());
        for (int i = 0; i < 4; i++) {
            double width = (3.3 + flash * 3) * pow(.42, i) * fade;
            ribbon(p, sky, side.multiply(width), side.multiply(width * .65),
                i == 0 ? EMBER : i == 1 ? GOLD : PEARL, fade, .8 * fade);
        }
        flare(p.add(0, .35, 0), 5.5 * fade, GOLD, fade);
        for (int i = 0; i < 24; i++) {
            double a = i * 2.39996 + age * .03;
            Vec3d dir = radial(a);
            double h = 6 + 26 * phase(i * .76132);
            double offset = (.45 + 1.8 * phase(i * .4591)) * fade;
            Vec3d foot = p.add(dir.multiply(offset));
            Vec3d top = p.add(dir.multiply(offset * .58)).add(0, h, 0);
            double f = (.35 + .26 * sin(i * 4 + age * .52)) * fade;
            streak(foot, top, .19, AMBER, f);
            streak(foot, top, .036, PEARL, f);
        }
        for (int i = 0; i < 210; i++) {
            double t = phase(i * .73123 + age * (.017 + .017 * phase(i * .353)));
            Vec3d dir = radial(i * 2.39996 + .8 * t);
            double r = (1 + 2.2 * phase(i * .1181)) * (1 - t * .6);
            Vec3d pos = p.add(dir.multiply(r)).add(0, 14 * t * t, 0);
            mote(pos, dir.multiply(.08).add(0, -.18 - .85 * t, 0), .032 * (1 - t), HONEY, fade * (1 - t));
            if (i % 12 == 0) flare(pos, .35, GOLD, fade * (1 - t));
        }
    }

    private static Vec3d cablePos(Vec3d tip, Vec3d hand, double t, double sag) {
        return tip.lerp(hand, t).add(0, -sag * sin(PI * t), 0);
    }

    private void cable(Vec3d tip, Vec3d hand, double age, boolean base) {
        Vec3d axis = hand.subtract(tip).normalize();
        Vec3d x = tangent(axis), y = axis.crossProduct(x);
        double length = tip.distanceTo(hand);
        double sag = min(.78, length * .034);
        int n = (int) clamp(length * 10, 36, 192);
        Vec3d prev = tip;
        for (int j = 1; j <= n; j++) {
            double t = (double) j / n;
            Vec3d next = cablePos(tip, hand, t, sag);
            Vec3d u = prev.crossProduct(next).normalize();
            double w = min(1, next.length() * .45);
            Vec3d side = u.multiply(w * (base ? .104 : .041));
            ribbon(prev, next, side, side, base ? EMBER : PEARL, .95, .95);
            if (!base) {
                ribbon(prev, next, side.multiply(4.5), side.multiply(4.5), AMBER, .56, .56);
                if (j % 2 == 0) {
                    double a = phase(j * .761 + age * .066);
                    Vec3d pos = next.add(x.multiply(.11 * w * sin(j * 7.21))).add(0, w * a * .34, 0);
                    mote(pos, axis.multiply(.14 * w).add(0, -.075 * w, 0), .014 * w, GOLD, sin(a * PI));
                }
            }
            prev = next;
        }
        if (base) return;
        // Two streams of molten light twist around the cable, with pulses flowing to the hook.
        for (int strand = 0; strand < 2; strand++) {
            prev = tip;
            for (int j = 1; j <= n; j++) {
                double t = (double) j / n;
                double a = t * min(length * 4, 90) + .56 * age + strand * PI;
                Vec3d mid = cablePos(tip, hand, t, sag);
                double w = min(1, mid.length() * .38);
                double radius = (.087 + .024 * sin(2 * a)) * w * unit((1 - t) * 12);
                Vec3d next = mid.add(x.multiply(radius * cos(a))).add(y.multiply(radius * sin(a)));
                Vec3d side = prev.crossProduct(next).normalize().multiply(.038 * w);
                ribbon(prev, next, side, side, strand == 0 ? GOLD : EMBER, .93, .93);
                prev = next;
            }
        }
        flare(tip, .66, GOLD, 1);
        for (int i = 0; i < 3; i++) {
            Vec3d pulse = cablePos(tip, hand, phase(i / 3. - age * .033), sag);
            flare(pulse, min(.42, pulse.length() * .085), GOLD, .9);
        }
    }

    private static double size(Frame f) { return f.shape == Shape.FIRE ? .72 : f.shape == Shape.SNOW ? .24 : .185; }

    private void comet(Frame f) {
        boolean snow = f.shape == Shape.SNOW;
        double size = size(f);
        // Keep the tail out of the first-person camera on launch.
        double length = min(f.age * (snow ? 2.6 : 1.35), 1.65 + 5.4 * size);
        if (f.pos.dotProduct(f.axis) > 0) length = min(length, max(.05, f.pos.length() - 1.1));
        Vec3d axis = f.axis, side = tangent(axis), up = axis.crossProduct(side);
        int tint = snow ? ICE : AMBER;
        Vec3d head = f.pos.subtract(axis.multiply(min(.28, size * .5)));
        flare(head, size * 2.1, tint, 1);
        if (snow) {
            for (int i = 0; i < 5; i++) {
                double a = TAU * i / 5 + f.age * .35;
                Vec3d glint = head.add(side.multiply(.28 * cos(a))).add(up.multiply(.28 * sin(a)));
                flare(glint, .13, HONEY, .95);
            }
        }
        halo(head, size, snow ? ICE : GOLD, .98);
        int strands = f.shape == Shape.EMBER ? 2 : 7;
        for (int k = 0; k < strands; k++) {
            Vec3d prev = head, prevWidth = Vec3d.ZERO;
            for (int j = 1; j <= 24; j++) {
                double t = j / 24.;
                double a = k * 2.39996 + f.age * .24 - t * 2.1;
                double r = size * (.36 + .42 * phase(k * .57)) * sqrt(1 - t) * unit(t * 11);
                Vec3d next = head.subtract(axis.multiply(t * length)).add(side.multiply(r * cos(a)))
                    .add(up.multiply(r * sin(a))).add(0, .12 * sin(7 * t + f.age * .36 + k) * t, 0);
                Vec3d width = prev.crossProduct(next).normalize().multiply(size * (1 - t) * (k < 3 ? .63 : .13));
                ribbon(prev, next, prevWidth, width, k == 4 ? HONEY : tint, .75 * (1 - t), .75 * (1 - t));
                prev = next;
                prevWidth = width;
            }
        }
        for (int i = 0; i < strands * 6; i++) {
            double t = phase(i * .6327 + f.age * .11);
            double a = i * 2.39996;
            double radius = size * (1.1 + t * 1.45) * (.4 + .6 * phase(i * .291));
            Vec3d dir = side.multiply(cos(a)).add(up.multiply(sin(a)));
            Vec3d point = head.add(dir.multiply(radius)).subtract(axis.multiply(t * length));
            mote(point, axis.multiply(-.42).add(dir.multiply(.095)), size * .055, i % 3 == 0 ? GOLD : tint, 1 - t);
        }
    }
}
