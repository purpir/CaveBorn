package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import ru.purpir.solar.ArmorFeedback;
import ru.purpir.solar.ArmorSet;

import java.util.WeakHashMap;

import static java.lang.Math.*;

/** A pair of feathered wings anchored just below the wearer's shoulders. */
final class WandererWings {
    // Analytic critically damped motion in player ticks. Reversing mid-stroke preserves
    // both position and velocity. Sampling more frames never changes the trajectory.
    record Fold(double start, double position, double velocity, boolean open) {
        double at(double age) {
            double dt = max(0, age - start);
            double target = open ? 1 : 0;
            double offset = position - target;
            double rate = open ? .49 : .39;
            return target + (offset + (velocity + rate * offset) * dt) * exp(-rate * dt);
        }

        Fold reverse(double age) {
            double dt = max(0, age - start);
            double rate = open ? .49 : .39;
            double slope = velocity + rate * (position - (open ? 1 : 0));
            return new Fold(age, at(age), (velocity - rate * slope * dt) * exp(-rate * dt), !open);
        }
    }

    private static final WeakHashMap<PlayerEntity, Fold> FOLDS = new WeakHashMap<>();

    static void register() {
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> FOLDS.clear());
        ClientTickEvents.END_WORLD_TICK.register(world -> {
            for (var player : world.getPlayers()) {
                if (!ArmorSet.LEATHER.full(player)) {
                    FOLDS.remove(player);
                    continue;
                }
                boolean open = player.getAttachedOrElse(ArmorFeedback.AURA, 0) > 0;
                var fold = FOLDS.get(player);
                if (fold == null) FOLDS.put(player, new Fold(player.age, 0, 0, open));
                else if (fold.open != open) FOLDS.put(player, fold.reverse(player.age));
            }
        });
    }

    static double spread(PlayerEntity player, double age) {
        var fold = FOLDS.get(player);
        return fold == null ? 0 : fold.at(age);
    }

    // Each row describes a flight feather, from the shoulder to the wingtip.
    // Folded tip (x,y) and extended tip (x,y), in the player's local frame.
    private static final double[][] TIPS = {
        {.20,-.60, .34,-.53}, {.26,-.77, .54,-.58}, {.34,-.89, .77,-.57},
        {.44,-.98, 1.03,-.52}, {.54,-.92, 1.28,-.43}, {.64,-.83, 1.53,-.30},
        {.73,-.71, 1.76,-.13}, {.81,-.56, 1.96,.07}, {.85,-.37, 2.11,.31},
        {.85,-.16, 2.22,.58}, {.81,.04, 2.28,.88}
    };

    static void draw(Facet f, double time, double spread) {
        Vec3d across = new Vec3d(1, 0, 0);
        Vec3d rear = new Vec3d(0, 0, -1);
        Vec3d root = rear.multiply(.255);
        double beat = sin(time * .105) * .065 * spread + sin(time * .065) * .012;
        for (int side = -1; side <= 1; side += 2) {
            Vec3d out = across.multiply(side);
            Vec3d last = null;
            for (int i = 0; i < TIPS.length; i++) {
                double u = i / (TIPS.length - 1d);
                double[] tip = TIPS[i];
                double x = tip[0] + (tip[2] - tip[0]) * spread;
                double y = tip[1] + (tip[3] - tip[1]) * spread + beat * x;
                double shoulder = .09 + u * (.51 + .79 * spread);
                double rise = .015 + sin(u * 1.92) * (.36 + .23 * spread) + shoulder * beat;
                Vec3d base = root.add(out.multiply(shoulder)).add(0, rise, 0).add(rear.multiply(.11 * u));
                Vec3d end = root.add(out.multiply(x)).add(0, y, 0).add(rear.multiply(.22 + .18 * spread * u));
                if (last != null) {
                    Vec3d edge = base.subtract(last).normalize().multiply(.016);
                    f.rod(last.subtract(edge), base.add(edge), .059, .059, 0xfffff6ce, 0xffedc583);
                }
                last = base;
                double breadth = .098 + spread * .079;
                // Overlapping coverts conceal the bases of the longer flight feathers.
                feather(f, base, end, out, rear, breadth, 0xffecfff8, 0xff74c6ae);
                Vec3d middle = base.lerp(end, .60).add(out.multiply(.043));
                feather(f, base.add(rear.multiply(.05)), middle.add(rear.multiply(.08)),
                    out, rear, breadth * .84, 0xfffffff1, 0xffa4dccd);
                Vec3d top = base.lerp(end, .31).add(out.multiply(.035));
                feather(f, base.add(rear.multiply(.092)), top.add(rear.multiply(.14)),
                    out, rear, breadth * .69, 0xfffff8da, 0xffedc583);
            }
        }
    }

    private static void feather(Facet f, Vec3d root, Vec3d tip, Vec3d out, Vec3d rear,
                                double width, int light, int shade) {
        Vec3d axis = tip.subtract(root);
        Vec3d normal = out.multiply(-axis.y).add(0, axis.dotProduct(out), 0).normalize();
        Vec3d ridge = root.lerp(tip, .54).add(normal.multiply(.32 * width));
        // Mirroring the span reverses the winding. Keep the lit face on the same side.
        Vec3d depth = rear.multiply(.33 * out.crossProduct(rear).y);
        f.tube(root, ridge, normal, depth, width * .58, width, light, shade);
        Vec3d taper = ridge.lerp(tip, .63);
        f.tube(ridge, taper, normal, depth, width, width * .58, light, shade);
        f.tube(taper, tip, normal, depth, width * .58, 0, light, shade);
    }
}
