package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.*;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import ru.purpir.event.ElementalSword;
import ru.purpir.event.ElementalSword.Fx;
import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;
import static ru.purpir.client.render.ElementalModel.*;

public final class ElementalEffects {
    private record Cast(Fx packet,long time) {}
    private record Frame(int id,Vec3d a,Vec3d b,double age,int duration,int count) {}
    private static final List<Cast> CASTS = new ArrayList<>();
    private static final RenderStateDataKey<List<Frame>> FRAMES = RenderStateDataKey.create();
    private static final Vec3d UP = new Vec3d(0,1,0);

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Fx.ID,(fx,ctx) -> {
            var world=ctx.player().getEntityWorld();
            if(fx.skill()==5 || fx.skill()==2 || fx.skill()==8 || fx.skill()==11) {
                // Resolve the visual ground once at cast time, independently of server targeting.
                var hit=world.raycast(new RaycastContext(fx.from(),fx.from().add(0,-2.5,0),
                    RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.ANY,ctx.player()));
                Vec3d floor=hit.getType()==HitResult.Type.MISS ? fx.from().add(0,fx.skill()==5 ? -.7 : -.25,0) : hit.getPos();
                fx=new Fx(fx.skill(),floor,fx.to(),fx.entity(),fx.duration());
            }
            CASTS.add(new Cast(fx,world.getTime()));
        });
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc,w) -> CASTS.clear());
        ClientTickEvents.END_WORLD_TICK.register(w ->
            CASTS.removeIf(c -> w.getTime()-c.time > c.packet.duration()+14));
        WorldRenderEvents.END_EXTRACTION.register(ElementalEffects::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(ctx -> {
            var frames = ctx.worldState().getDataOrDefault(FRAMES,List.of());
            boolean basic=false;
            for (Frame frame : frames) {
                if(frame.id==5) {
                    ctx.commandQueue().submitCustom(ctx.matrices(),OceanEye.LAYER,(entry,out) ->
                        new OceanEye(entry,out,frame.a,frame.age,frame.duration).draw());
                } else {
                    var layer=UltimateField.layer(frame.id);
                    if (layer==null) basic=true;
                    else ctx.commandQueue().submitCustom(ctx.matrices(),layer,(entry,out) ->
                        new UltimateField(entry,out,frame.a,frame.age,frame.duration).draw(frame.id));
                }
            }
            if (basic) ctx.commandQueue().submitCustom(ctx.matrices(),Facet.LAYER,(entry,out) -> {
                Facet f = new Facet(entry,out);
                for (Frame frame : frames) if(frame.id!=5 && UltimateField.layer(frame.id)==null) draw(f,frame);
            });
        });
    }

    private static void extract(WorldExtractionContext ctx) {
        var world = ctx.world();
        float partial = ctx.tickCounter().getTickProgress(false);
        var camera = ctx.camera().getPos();
        List<Frame> frames = new ArrayList<>();
        ctx.worldState().setData(FRAMES,frames);
        for (var c : CASTS) {
            var fx = c.packet;
            int id = fx.skill();
            double age = world.getTime()-c.time+partial;
            Vec3d a=fx.from(), b=fx.to();
            if (age<0 || a.squaredDistanceTo(camera)>80*80) continue;
            var target = world.getEntityById(fx.entity());
            if (id==7) continue; // shields are drawn from synchronized charges below
            if (id==9 || id==10 || id==4 || id>=12 && id<=15 || id==18) {
                if (target==null || !target.isAlive()) continue;
                Vec3d pos=target.getLerpedPos(partial);
                if (id==9) b=pos.add(0,target.getHeight()*.5,0);
                if (id==10) a=pos.add(0,target.getHeight()+.28,0);
                if (id==4 && age>6 && target.getAttachedOrElse(ElementalSword.RECALL,0L)<=world.getTime()) continue;
                if (id>=12 && id<=15 || id==18) a=pos;
            }
            frames.add(new Frame(id,a.subtract(camera),b.subtract(camera),age,fx.duration(),0));
        }
        for (var player : world.getPlayers()) {
            int n=player.getAttachedOrElse(ElementalSword.SHIELD,0);
            if (n>0) frames.add(new Frame(7,player.getLerpedPos(partial).subtract(camera),Vec3d.ZERO,
                world.getTime()%10000+partial,160,n));
        }
    }

    private static Vec3d orbit(Vec3d p,double angle,double radius,double height) {
        return p.add(cos(angle)*radius,height,sin(angle)*radius);
    }
    private static int alpha(int color,double a) {
        return color & 0xffffff | (int)(255*clamp(a,0,1))<<24;
    }

    private static void ring(Facet f,Vec3d p,double r,double width,int color,double phase) {
        for(int i=0;i<64;i++) {
            double a=phase+i*TAU/64,b=a+TAU/64;
            f.quad(orbit(p,a,r,0),orbit(p,b,r,0),orbit(p,b,r-width,0),orbit(p,a,r-width,0),color,color&0xffffff);
            if(i%8==0) f.gem(orbit(p,a,r,.02),.085,.15,color,color);
        }
    }

    private static void bloom(Facet f,Vec3d p,double size,double phase) {
        for(int j=0;j<6;j++) {
            double a=phase+j*TAU/6;
            f.rod(p,orbit(p,a,size,size*.45),size*.36,0,0xfffff79c,j%2==0 ? 0xffff8290 : 0xffffba67);
        }
        f.gem(p,size*.25,size*.57,0xffffffff,0xffffc241);
    }

    private static void burst(Facet f,Vec3d p,double age,int n,double radius,int count) {
        double q=age/14;
        if(q<0 || q>=1) return;
        for(int i=0;i<count;i++) {
            double a=i*2.4,r=radius*(.25+.75*(i%9)/8)*(2*q-q*q);
            Vec3d tip=orbit(p,a,r,(1+i%5)*q*2.1-5*q*q);
            f.rod(tip,orbit(tip,a,.24*(1-q),.32*(1-q)),.065*(1-q),0,EDGE[n],MID[n]);
        }
    }

    private static void draw(Facet f,Frame frame) {
        int id=frame.id;
        Vec3d a=frame.a,b=frame.b;
        double t=frame.age, end=frame.duration, q=min(1,t/end);
        if(t>end && id!=7) {
            if(id==10) burst(f,a,t-end,3,1,44);
            else if(id==0 || id==3 || id==6 || id==16) burst(f,b,t-end,id==16 ? 2 : id/3,1.3,12);
            return;
        }
        switch(id) {
            case 0,3,6,16 -> {
                Vec3d axis=b.subtract(a).normalize(), side=axis.crossProduct(UP).normalize(), p=a.lerp(b,q);
                if(id==6 || id==16) {
                    f.rod(p.subtract(axis.multiply(2)),p.subtract(axis.multiply(.75)),0,.19,EDGE[2],MID[2]);
                    f.rod(p.subtract(axis.multiply(.75)),p,.19,0,EDGE[2],DARK[2]);
                    for(int j=-1;j<=1;j++) f.rod(p.subtract(axis.multiply(.6)),p.subtract(axis.multiply(3))
                        .add(side.multiply(j*.22)),.054,0,MID[2],EDGE[2]);
                } else for(int i=-18;i<18;i++) {
                    double u=i/18., v=(i+1)/18., width=id==0 ? 1.8 : 2.5;
                    Vec3d l=p.add(side.multiply(width*u)).subtract(axis.multiply(u*u*1.1));
                    Vec3d r=p.add(side.multiply(width*v)).subtract(axis.multiply(v*v*1.1));
                    if(id==0) {
                        f.rod(l,r,.045,.045,EDGE[0],MID[0]);
                        f.quad(l,r,r.subtract(axis.multiply(.87*(1-v*v))),l.subtract(axis.multiply(.87*(1-u*u))),0xffff952c,0x11ff2114);
                    } else {
                        Vec3d crest=l.add(0,.48+.16*sin(i*.75+t),0), next=r.add(0,.48+.16*sin((i+1)*.75+t),0);
                        f.quad(crest,next,r.add(0,-.64,0),l.add(0,-.64,0),0xdd67f6ff,0x552247cf);
                        f.rod(crest,next,.06,.06,EDGE[1],MID[1]);
                        if(i%3==0) f.gem(crest.add(0,.23,0),.044,.1,EDGE[1],MID[1]);
                    }
                }
            }
            case 1,4,17 -> {
                int n=id==1 ? 0 : 1;
                if(t<8) for(int j=0;j<6;j++) {
                    double y=.07+j*.23;
                    f.rod(a.add(0,y,0),b.add(0,y,0),.07*(1-t/8),.025,EDGE[n],MID[n]);
                }
                if(id==1) for(int j=0;j<28;j++) {
                    Vec3d p=orbit(a.lerp(b,j/28.),j*2.4,.31,-.18);
                    f.rod(p,p.add(.13,(.68+.37*sin(t*.4+j))*min(1,(end-t)/8),0),.2,0,0xeaff9621,0xbaff2b0b);
                }
                if(id==4) {
                    a=a.add(0,.76+.12*sin(t*.2),0);
                    f.gem(a,.29,.45,EDGE[1],MID[1]);
                    for(int j=0;j<20;j++) f.gem(orbit(a,j*TAU/20+t*.09,.53,.27*sin(j*TAU/20)),.044,.063,EDGE[1],MID[1]);
                }
            }
            case 7 -> {
                for(int i=0;i<frame.count;i++) {
                    double angle=t*.065+i*TAU/3;
                    Vec3d p=orbit(a,angle,1.27,1+.17*sin(t*.17+i));
                    f.gem(p,.19,.53,EDGE[2],MID[2]);
                    for(int j=1;j<=6;j++) f.gem(orbit(a,angle-j*.07,1.27,p.y-a.y),.048,.13/j,EDGE[2],DARK[2]);
                }
            }
            case 9 -> {
                Vec3d prev=a;
                for(int j=1;j<=24;j++) {
                    double u=j/24.;
                    Vec3d next=orbit(a.lerp(b,u),j*.61+t*.38,.15*sin(PI*u),0);
                    f.rod(prev,next,.066,.066,MID[3],DARK[3]);
                    if(j%3==0) f.rod(next,orbit(next,j,.21,.23),.08,0,0xffffa69c,0xffcf395e);
                    prev=next;
                }
            }
            case 10 -> {
                Vec3d p=a.add(0,.1*sin(t*.09),0);
                f.gem(p,.12,.21,EDGE[3],MID[3]);
                bloom(f,p,.09+.4*q,t*.04);
            }
            case 12,13,14,15 -> {
                int n=id-12;
                ring(f,a.add(0,.11,0),q*2,.24,alpha(MID[n],1-q),t*.09);
                for(int j=0;j<20;j++) {
                    Vec3d p=orbit(a,j*2.4+t*.19,1.35-.57*q,2.35*q+j%3*.15);
                    f.gem(p,.068*sin(PI*q),.21*sin(PI*q),EDGE[n],MID[n]);
                }
            }
            case 19 -> {
                ring(f,a,5*q,.35,alpha(EDGE[3],1-q),0);
                burst(f,a,t,3,5,32);
            }
        }
    }
}
