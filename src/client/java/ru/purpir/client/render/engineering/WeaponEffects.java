package ru.purpir.client.render.engineering;

import com.mojang.blaze3d.pipeline.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.*;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import ru.purpir.engineering.MechanismFx;
import ru.purpir.engineering.MechanismFx.Kind;

import java.util.*;
import static java.lang.Math.*;

/** All shots are short world-space meshes. Positions passed to the draw code are camera relative. */
public final class WeaponEffects {
    private static final RenderPipeline PIPE=RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(Identifier.of("caveborn","pipeline/mechanical_light"))
            .withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(false).build());
    private static final RenderLayer LAYER=RenderLayer.of("mechanical_light",131072,PIPE,
        RenderLayer.MultiPhaseParameters.builder().build(false));
    private record Shot(Kind kind,Vec3d a,Vec3d b,long time,int ticks) {}
    private record Frame(Kind kind,Vec3d a,Vec3d b,double t,double age) {}
    private static final ArrayDeque<Shot> SHOTS=new ArrayDeque<>();
    private static final RenderStateDataKey<List<Frame>> FRAMES=RenderStateDataKey.create();
    private static final Vec3d UP=new Vec3d(0,1,0),X=new Vec3d(1,0,0),Z=new Vec3d(0,0,1);
    private static final int CYAN=0x13dfff, BLUE=0x3162ff, VIOLET=0x9a42ff, GOLD=0xffac20, RED=0xff5019,
        WHITE=0xfaffff, GREEN=0x26ffb3;
    private static final double TAU=2*PI;

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MechanismFx.ID,(packet,ctx)->{
            if(packet.effect()<0 || packet.effect()>=Kind.values().length) return;
            var kind=Kind.values()[packet.effect()];
            int ticks=switch(kind) {
                case SLAM,HEAL -> 17;
                case HOLD,ROUND -> 4;
                case RAIL,LINK,THROW -> 11;
                case VENT -> 13;
                default -> 8;
            };
            if(SHOTS.size()>=96) SHOTS.removeFirst();
            SHOTS.addLast(new Shot(kind,packet.start(),packet.end(),ctx.player().getEntityWorld().getTime(),ticks));
        });
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc,w)->SHOTS.clear());
        WorldRenderEvents.END_EXTRACTION.register(WeaponEffects::extract);
        WorldRenderEvents.AFTER_ENTITIES.register(ctx->{
            var frames=ctx.worldState().getDataOrDefault(FRAMES,List.of());
            if(frames.isEmpty()) return;
            var brush=new WeaponEffects(ctx.consumers().getBuffer(LAYER),ctx.matrices().peek());
            for(var f:frames) brush.draw(f);
        });
    }

    private static void extract(WorldExtractionContext ctx) {
        long now=ctx.world().getTime();
        SHOTS.removeIf(s->now-s.time>=s.ticks || s.time>now+1);
        var frames=new ArrayList<Frame>(SHOTS.size());
        var cam=ctx.camera().getPos();
        double sub=ctx.tickCounter().getTickProgress(false);
        for(var s:SHOTS) {
            double age=max(0,now-s.time+sub);
            frames.add(new Frame(s.kind,s.a.subtract(cam),s.b.subtract(cam),min(1,age/s.ticks),age));
        }
        ctx.worldState().setData(FRAMES,frames);
    }

    private final VertexConsumer out;
    private final MatrixStack.Entry matrix;
    private WeaponEffects(VertexConsumer out,MatrixStack.Entry matrix) { this.out=out;this.matrix=matrix; }

    private void vertex(Vec3d v,int color,double alpha) {
        out.vertex(matrix,(float)v.x,(float)v.y,(float)v.z).color(color|((int)(255*clamp(alpha,0,1))<<24));
    }
    private void strip(Vec3d a,Vec3d b,Vec3d c,Vec3d d,int color,double inner,double outer) {
        vertex(a,color,inner);vertex(b,color,inner);vertex(c,color,outer);vertex(d,color,outer);
    }
    private static Vec3d side(Vec3d axis) {
        return axis.crossProduct(abs(axis.y)>.96 ? X : UP).normalize();
    }
    private static Vec3d polar(Vec3d x,Vec3d y,double angle,double radius) {
        return x.multiply(cos(angle)*radius).add(y.multiply(sin(angle)*radius));
    }

    // Soft edges and a hot narrow filament. Line width is in world units.
    private void beam(Vec3d a,Vec3d b,double width,int rgb,double opacity) {
        var axis=b.subtract(a);
        if(axis.lengthSquared()<1e-8) return;
        var n=axis.crossProduct(a).normalize();
        if(n.lengthSquared()<.1)n=side(axis.normalize());
        var v=n.multiply(width);
        var u=v.multiply(3.9);
        strip(a,b,b.add(u),a.add(u),rgb,.56*opacity,0);
        strip(a,b,b.subtract(u),a.subtract(u),rgb,.56*opacity,0);
        strip(a.add(v),b.add(v),b.subtract(v),a.subtract(v),rgb,opacity,opacity);
        v=v.multiply(.38);
        strip(a.add(v),b.add(v),b.subtract(v),a.subtract(v),WHITE,opacity,opacity);
    }
    private void ring(Vec3d center,Vec3d x,Vec3d y,double radius,double width,int rgb,double opacity) {
        band(center,x,y,radius,width,rgb,opacity,0,TAU);
    }
    private void band(Vec3d center,Vec3d x,Vec3d y,double radius,double width,int rgb,double opacity,double start,double arc) {
        int n=max(5,(int)(arc*min(11,4+radius*2)));
        double inner=max(0,radius-width);
        var a=center.add(polar(x,y,start,inner));
        var b=center.add(polar(x,y,start,radius));
        for(int i=1;i<=n;i++) {
            double angle=start+arc*i/n;
            var c=center.add(polar(x,y,angle,inner));
            var d=center.add(polar(x,y,angle,radius));
            strip(a,c,d,b,rgb,width>radius*.16 ? 0 : opacity*.7,opacity);
            a=c;b=d;
        }
    }
    private void flash(Vec3d c,double size,int rgb,double opacity) {
        Vec3d x=side(c.normalize()),y=x.crossProduct(c.normalize());
        for(int i=0;i<24;i++) {
            var a=c.add(polar(x,y,i*TAU/24,size));
            var b=c.add(polar(x,y,(i+1)*TAU/24,size));
            strip(c,c,a,b,rgb,opacity*.84,0);
        }
        for(int i=0;i<8;i++) {
            double angle=i*TAU/8+.17;
            var w=polar(x,y,angle+PI/2,size*.077);
            var tip=c.add(polar(x,y,angle,size*(i%2==0?1:.5)));
            strip(c.add(w),c.subtract(w),tip,tip,WHITE,opacity,0);
        }
    }

    private void draw(Frame f) {
        var a=f.a;var b=f.b;
        var delta=b.subtract(a);
        if(delta.lengthSquared()<.00001)return;
        var axis=delta.normalize();
        var u=side(axis);var v=axis.crossProduct(u);
        double t=f.t, fade=1-t*t, age=f.age;
        switch(f.kind) {
            case RAIL -> {
                beam(a,b,.064*fade,CYAN,fade);
                beam(a,b,.022*fade,WHITE,fade);
                spiral(a,b,u,v,1.8*age,.125+.09*t,CYAN,fade);
                spiral(a,b,u,v,PI+1.8*age,.125+.09*t,BLUE,fade);
                for(int i=0;i<5;i++) {
                    var c=a.lerp(b,(i+.16+.63*t)/5);
                    double r=.13+t*.64+i*.035;
                    ring(c,u,v,r,r*.44,BLUE,fade*.65);
                    ring(c,u,v,r,.026,CYAN,fade);
                }
                flash(b.subtract(axis.multiply(.08)),1.42*fade,CYAN,fade);
            }
            case ARC -> {
                var rng=new Random(31+(int)(age*1.6));
                int n=(int)clamp(delta.length()*3,9,65);
                var prev=a;
                for(int i=1;i<=n;i++) {
                    double p=i/(double)n;
                    var pt=a.lerp(b,p).add(polar(u,v,rng.nextDouble()*TAU,sin(p*PI)*(.1+rng.nextDouble()*.34)));
                    beam(prev,pt,.052*fade,BLUE,fade);
                    beam(prev,pt,.022*fade,CYAN,fade);
                    if (i%4==2) {
                        var e=pt.add(polar(u,v,rng.nextDouble()*TAU,.56));
                        beam(pt,e,.024,BLUE,fade);
                        beam(e,e.add(axis.multiply(.42)).add(u.multiply(.24)),.015,CYAN,fade);
                    }
                    prev=pt;
                }
                flash(b,.92,BLUE,fade);
            }
            case ROUND -> {
                beam(a,b,.014,GOLD,.38*fade);
                beam(a.lerp(b,max(0,t-.4)),a.lerp(b,min(1,t+.4)),.033,GOLD,fade);
                flash(a,.28*fade,RED,fade);flash(b,.32,GOLD,fade);
            }
            case LINK -> {
                double reach=min(1,min(t*4,(1-t)*2.6));
                var tip=a.lerp(b,reach);
                int n=min(48,(int)(a.distanceTo(tip)/.32));
                for(int i=0;i<n;i++) {
                    var c=a.lerp(tip,(i+.5)/n);
                    var cross=(i%2==0?u:v).multiply(.096);
                    var length=axis.multiply(.185);
                    var p=c.add(cross);var q=c.subtract(cross);
                    for(int s:new int[]{-1,1}) {
                        var off=length.multiply(s);
                        beam(c.add(off),p,.029,i%2==0?GOLD:0x97aaba,fade);
                        beam(c.add(off),q,.029,i%2==0?GOLD:0x97aaba,fade);
                    }
                }
                flash(tip,.42,GOLD,fade);
            }
            case SLAM -> {
                double r=5*(1-pow(1-t,3));
                ring(a,X,Z,r,r*.28,RED,fade*.88);
                ring(a,X,Z,r,.096,GOLD,fade);
                ring(a,X,Z,.78*r,.039,0xffe6a8,fade);
                for(int i=0;i<24;i++) {
                    double angle=i*TAU/24;
                    var dir=polar(X,Z,angle,1);
                    var mid=a.add(dir.multiply(.84*r));
                    var end=a.add(dir.multiply(r)).add(0,sin(t*PI)*(.21+.26*(i%4)),0);
                    var side=dir.crossProduct(UP).multiply(.24);
                    strip(mid.add(side),mid.subtract(side),end,end,RED,fade*.85,0);
                    beam(mid,end,.032,GOLD,fade);
                }
            }
            case HOLD,THROW,HEAL -> {
                boolean heal=f.kind==Kind.HEAL;
                int color=heal?GREEN:VIOLET;
                double direction=f.kind==Kind.HOLD ? -1 : 1;
                for(int i=0;i<3;i++) spiral(a,b,u,v,i*TAU/3+direction*age*.57,.21,color,fade);
                var c=f.kind==Kind.THROW ? a.lerp(b,1-pow(1-t,3)) : b;
                double r=heal?.52:.74;
                for(int j=0;j<3;j++) {
                    var e=polar(v,axis,j*PI/3+age*.12,1);
                    band(c,u,e,r,.051,color,fade,age*.22+j,4.9);
                }
                flash(c,.56,color,.64*fade);
            }
            case CHARGE,PUNCH,VENT -> {
                boolean charge=f.kind==Kind.CHARGE;
                int color=charge ? CYAN : f.kind==Kind.PUNCH ? GOLD : 0x9db7c7;
                for(int i=0;i<3;i++) {
                    double p=clamp(t*1.5-i*.205,0,1);
                    double r=charge ? .26*(1-p) : .15+.64*p;
                    if(p>0 && p<1)ring(a.lerp(b,charge?.12:p),u,v,r,r*.16,color,fade);
                }
                if (!charge) flash(b,.59,color,fade);
            }
            case SAW -> {
                var c=b.subtract(axis.multiply(.04));
                flash(c,.36,GOLD,fade);
                for(int i=0;i<17;i++) {
                    var d=polar(X,Z,i*2.39,.38+(i%5)*.24).add(0,.52+(i%4)*.36,0);
                    var tip=c.add(d.multiply(t)).add(0,-t*t*1.4,0);
                    beam(tip,tip.subtract(d.multiply(.18)),.018, i%2==0?RED:GOLD,fade);
                }
            }
        }
    }

    private void spiral(Vec3d a,Vec3d b,Vec3d u,Vec3d v,double angle,double radius,int color,double fade) {
        double turns=clamp(a.distanceTo(b)*.57,1,7);
        int n=(int)(turns*14);
        var prev=a;
        for(int i=1;i<=n;i++) {
            double p=(double)i/n;
            var c=a.lerp(b,p).add(polar(u,v,angle+TAU*p*turns,radius*sin(p*PI)));
            beam(prev,c,.013,color,fade);
            prev=c;
        }
    }
}
