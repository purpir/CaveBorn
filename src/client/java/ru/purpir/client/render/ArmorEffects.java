package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.event.SolarArmor;
import ru.purpir.event.SolarAvatar;
import ru.purpir.solar.ArmorFeedback;
import ru.purpir.solar.ArmorFeedback.Pulse;
import ru.purpir.solar.ArmorFeedback.Trigger;
import ru.purpir.solar.ArmorSet;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;
import static ru.purpir.client.render.ArmorHud.color;

public final class ArmorEffects {
    private static final RenderLayer LIGHT = RenderLayer.getEntityTranslucentEmissive(
        Identifier.of("caveborn", "textures/gui/elemental/white.png"));
    private static final int CORE = 0xfffffbe0;
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private record Flash(Pulse pulse, long start) {}
    private record Wave(Trigger kind, Vec3d a, Vec3d b, double age) {}
    private record Aura(ArmorSet set, Vec3d feet, double time, int power, boolean first, double height) {}
    private record Frame(List<Aura> auras, List<Wave> waves) {}
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final List<Flash> FLASHES = new ArrayList<>();

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Pulse.ID, (pulse, ctx) -> {
            long now = ctx.player().getEntityWorld().getTime();
            if (pulse.owner() == ctx.player().getId()) ArmorHud.pulse(pulse.trigger(), now);
            if (FLASHES.size() >= 96) FLASHES.removeFirst();
            FLASHES.add(new Flash(pulse, now));
        });
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> {
            FLASHES.clear();
            ArmorHud.reset();
        });
        ClientTickEvents.END_WORLD_TICK.register(w -> FLASHES.removeIf(e -> w.getTime() - e.start >= 20));
        WorldRenderEvents.END_EXTRACTION.register(ArmorEffects::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(ctx -> {
            var frame = ctx.worldState().getData(FRAME);
            if (frame == null || frame.auras.isEmpty() && frame.waves.isEmpty()) return;
            ctx.commandQueue().submitCustom(ctx.matrices(), LIGHT, (entry, out) -> {
                var f = new Facet(entry, out);
                for (Aura p : frame.auras) aura(f, p);
                for (Wave w : frame.waves) wave(f, w);
            });
        });
    }

    private static void extract(WorldExtractionContext ctx) {
        var client = MinecraftClient.getInstance();
        Vec3d camera = ctx.camera().getPos();
        double now = ctx.world().getTime() + ctx.tickCounter().getTickProgress(false);
        var frame = new Frame(new ArrayList<>(), new ArrayList<>());
        ctx.worldState().setData(FRAME, frame);
        for (var flash : FLASHES) {
            var packet = flash.pulse;
            double age = now - flash.start;
            if (age < 0 || age >= 20 || packet.from().squaredDistanceTo(camera) > 64*64) continue;
            frame.waves.add(new Wave(packet.trigger(), packet.from().subtract(camera), packet.to().subtract(camera), age));
        }
        for (var player : ctx.world().getPlayers()) {
            if (!player.isAlive() || player.isSpectator() || player.isInvisible() || player.squaredDistanceTo(camera) > 40*40) continue;
            var set = ArmorSet.of(player.getEquippedStack(EquipmentSlot.HEAD));
            if (set == null || set == ArmorSet.LEATHER || !set.full(player)) continue;
            boolean first = player == client.getCameraEntity() && client.options.getPerspective().isFirstPerson();
            int power = switch (set) {
                case DIAMOND -> player.getAttachedOrElse(SolarArmor.SHARDS, 0);
                case NETHERITE_TITANIUM -> player.getAttachedOrElse(SolarAvatar.UNTIL, 0L) > now ? 1 : 0;
                default -> player.getAttachedOrElse(ArmorFeedback.AURA, 0);
            };
            float delta = ctx.tickCounter().getTickProgress(false);
            Vec3d origin = player.getLerpedPos(delta).subtract(camera);
            frame.auras.add(new Aura(set, origin, now, power, first, player.getHeight()));
        }
    }

    private static int alpha(int color, double opacity) {
        return color & 0xffffff | (int)(255 * clamp(opacity, 0, 1)) << 24;
    }

    private static Vec3d offset(Vec3d center, double angle, double radius, double y) {
        return center.add(cos(angle)*radius, y, sin(angle)*radius);
    }

    private static void arc(Facet f, Vec3d center, double radius, double start, double span, double width, int color) {
        int n = max(3, (int)ceil(abs(span) * 6));
        Vec3d a = offset(center, start, radius, 0);
        for (int i=1; i<=n; i++) {
            Vec3d b = offset(center, start + span*i/n, radius, 0);
            f.rod(a, b, width, width, color, color);
            a = b;
        }
    }

    private static void aura(Facet f, Aura p) {
        Vec3d base = p.feet.add(0, .085, 0);
        double t = p.time;
        int c = color(p.set);
        // Keep the wearer's line of sight clear. The orbit sits below eye height in first person.
        double h = p.first ? .46 : p.height * .55;
        switch (p.set) {
            case COPPER -> {
                for (int i=0; i<5; i++) {
                    double a = t*.052 + TAU*i/5;
                    Vec3d v = offset(base, a, .79, h+.085*sin(2*a));
                    f.gem(v, .065, .135, i < p.power ? CORE : 0xffef9455, i < p.power ? c : 0xffa7542b);
                    if (i < p.power) lightning(f, v, offset(base, a+.78, .8, h), t+i, .011);
                }
            }
            case CHAINMAIL -> {
                for (int i=0; i<3; i++) {
                    double a = t*.075 + TAU*i/3;
                    for (int k=0; k<6; k++) {
                        double z = (6-k)/6d;
                        Vec3d v = offset(base, a-k*.12, .68, h*.76+.23*sin(a-k*.12));
                        f.gem(v, .048*z, .12*z, alpha(0xffe6f4ff,z*.85), alpha(c,z*.68));
                    }
                }
            }
            case IRON -> {
                boolean fortress = p.power > 0;
                int n = fortress ? 8 : 3;
                for (int i=0; i<n; i++) {
                    double a = t*.026 + TAU*i/n;
                    Vec3d o = offset(base, a, fortress ? 1.17 : .68, fortress ? .75 : h*.73);
                    Vec3d x = new Vec3d(-sin(a), 0, cos(a)).multiply(fortress ? .37 : .115);
                    double height = fortress ? .52 : .16;
                    Vec3d left = o.subtract(x), right = o.add(x), top = o.add(0,height*.78,0), bottom = o.add(0,-height,0);
                    var rim = new Vec3d[]{top, left.add(0,height*.48,0), left.add(0,-height*.4,0),
                        bottom, right.add(0,-height*.4,0), right.add(0,height*.48,0)};
                    for (int j=0; j<rim.length; j++) {
                        Vec3d a1 = rim[j], b1 = rim[(j+1)%rim.length];
                        f.rod(a1,b1,.015,.015,CORE,c);
                        f.quad(o,o,a1,b1,alpha(c,.08),alpha(c,.54));
                    }
                    f.gem(o, height*.18, height*.38, CORE, c);
                }
            }
            case GOLDEN, NETHERITE_TITANIUM -> {
                double r = p.power > 0 ? .83 : .46;
                Vec3d center = base.add(0,p.height+.17+.04*sin(t*.12),0);
                if (!p.first) arc(f, center, r, 0, TAU, .02, c);
                for (int i=0; !p.first && i<12; i++) {
                    double a = i*TAU/12 + t*.035;
                    double len = i%2 == 0 ? .27 : .13;
                    f.rod(offset(center,a,r,0),offset(center,a,r+len,len*.46),.055,0,CORE,c);
                }
                if (p.power > 0) {
                    for (int i=0; i<4; i++) {
                        arc(f, base, 1.2, i*PI/2 - t*.042, 1.3, .021, c);
                        f.gem(offset(base,i*PI/2 - t*.042,1.2,.09),.065,.16,CORE,c);
                    }
                }
            }
            case DIAMOND, BRONZE -> {
                boolean crystal = p.set == ArmorSet.DIAMOND;
                for (int i=0; i<p.power; i++) {
                    double a = t*.082 + TAU*i/p.power;
                    Vec3d v = offset(base, a, .98, h+.14*sin(2*a));
                    f.gem(v, .115, crystal ? .24 : .154, CORE, c);
                    f.gem(v, .138, crystal ? .28 : .20, alpha(c,.35), alpha(c,.18));
                    for (int j=1; j<=6; j++) {
                        double angle = a - .084*j;
                        double k = 1 - j/7d;
                        Vec3d tail = offset(base,angle,.98,h+.14*sin(2*angle)+(crystal ? 0 : .055*j));
                        f.gem(tail,.055*k,.082*k,alpha(c,k),alpha(c,.55*k));
                    }
                }
                if (p.power == 0) for (int i=0; i<3; i++)
                    arc(f, base, .58, t*.048+i*TAU/3, 1.3, .013, alpha(c,.65));
            }
            case NETHERITE -> {
                for (int i=0; i<15; i++) {
                    double cycle = (t*.035+i*.618)%1;
                    double a = i*TAU/15 + t*.027;
                    double k = (1-cycle) * (p.power > 0 ? 2 : 1);
                    Vec3d v = offset(base,a,.57+.2*cycle,cycle*(p.power>0 ? 1.27 : .59));
                    f.rod(v, v.add(0,.15*k,0),.049*k,0,0xffffbf46,c);
                }
                for (int i=0; i<4; i++) arc(f,base,.65,t*.045+i*PI/2,1.19,.018,c);
            }
        }
    }

    private static void lightning(Facet f, Vec3d a, Vec3d b, double time, double width) {
        double length = a.distanceTo(b);
        int n = clamp((int)(length * 4), 4, 32);
        Vec3d prev = a;
        Vec3d side = b.subtract(a).normalize().crossProduct(UP);
        for (int i=1; i<=n; i++) {
            double phase = floor(time*.7)*11 + i*31.7;
            double d = min(.24,length*.14);
            Vec3d v = i == n ? b : a.lerp(b, (double)i/n).add(side.multiply(d*cos(phase*1.72))).add(0,d*sin(phase),0);
            f.rod(prev,v,width*2.7,width*2.7,0x444cefff,0x553281ff);
            f.rod(prev,v,width,width,0xffffffff,0xff5effff);
            prev = v;
        }
    }

    private static void wave(Facet f, Wave w) {
        double age = w.age;
        int color = color(w.kind.set);
        Vec3d a = w.a, b = w.b;
        switch (w.kind) {
            case DISCHARGE, SPARK -> {
                if (age < 9) lightning(f,a,b,age,.046*(1-age/10));
            }
            case REFLECT, SHARD, POINTS, HARVEST -> {
                double t = min(age/11,1);
                boolean inbound = w.kind == Trigger.POINTS || w.kind == Trigger.HARVEST;
                if (inbound && b.length() < .4) b = b.add(0,-.7,0);
                if (t < 1) {
                    Vec3d last = null;
                    for (int i=0; i<8; i++) {
                        double k = max(0,t-i*.046);
                        Vec3d v = a.lerp(b,k).add(0,.62*sin(PI*k),0);
                        if (last == null) f.gem(v,.11,.21,CORE,color);
                        else f.rod(last,v,.046*(1-i*.1),.036*(1-i*.1),CORE,color);
                        last = v;
                    }
                } else {
                    double r = (age-11)/9;
                    for (int i=0; i<9; i++) {
                        Vec3d v = offset(b, i*TAU/9, .62*r, r*.4*sin(i*7));
                        f.gem(v,.05*(1-r),.16*(1-r),CORE,color);
                    }
                }
            }
            default -> {
                double u = age/20, k = 1-u;
                double maxRadius = switch (w.kind) {
                    case REBIRTH -> 5;
                    case BLAST -> 3;
                    case ZENITH, AVATAR -> 2.8;
                    default -> 1.65;
                };
                double r = .3 + maxRadius*(1-k*k*k);
                Vec3d o = (w.kind == Trigger.BLAST ? b : a).add(0,.14+.23*u,0);
                arc(f,o,r,0,TAU,.046*k,alpha(color,k));
                for (int i=0; i<12; i++) {
                    double angle = i*TAU/12 + u*.72;
                    double length = (i%2 == 0 ? 1.8 : .9)*k;
                    Vec3d v = offset(o, angle, r*.78, u*.44);
                    f.rod(v,offset(o,angle+.12,r,length),.074*k,0,alpha(CORE,k),alpha(color,k));
                    f.gem(offset(o,angle,r-.14,0),.09*k,.22*k,CORE,alpha(color,k));
                }
            }
        }
    }
}
