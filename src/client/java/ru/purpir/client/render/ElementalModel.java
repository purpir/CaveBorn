package ru.purpir.client.render;

import com.mojang.serialization.MapCodec;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import net.minecraft.client.render.item.model.special.SpecialModelTypes;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ru.purpir.event.ElementalSword;
import java.util.Set;
import static java.lang.Math.*;

public final class ElementalModel implements SpecialModelRenderer<Long> {
    public record Unbaked() implements SpecialModelRenderer.Unbaked {
        static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());
        public MapCodec<Unbaked> getCodec() { return CODEC; }
        public SpecialModelRenderer<?> bake(BakeContext context) { return new ElementalModel(); }
    }

    public static void register() {
        SpecialModelTypes.ID_MAPPER.put(Identifier.of("caveborn","elemental_sword"),Unbaked.CODEC);
    }

    public Long getData(ItemStack stack) { return stack.getOrDefault(ElementalSword.MODEL,0L); }
    public void collectVertices(Set<Vector3f> points) {
        for (float x : new float[]{.22f,.78f}) for (float z : new float[]{.39f,.61f}) {
            points.add(new Vector3f(x,-.18f,z));
            points.add(new Vector3f(x,1.22f,z));
        }
    }

    public void render(Long info, ItemDisplayContext mode, MatrixStack matrices, OrderedRenderCommandQueue queue,
                       int light, int overlay, boolean glint, int outline) {
        var client = MinecraftClient.getInstance();
        double time = client.world == null ? 0 : client.world.getTime()+(double)client.getRenderTickCounter().getTickProgress(false);
        double age = info < 16 ? 16 : clamp(time-(info>>4),0,16);
        int form = (int)(age<6 ? info>>2 : info)&3;
        matrices.push();
        matrices.translate(.5,.27,.5);
        if (mode.isFirstPerson() && client.player != null) {
            var state=client.player.getAttachedOrElse(ElementalSword.STATE,ElementalSword.DEFAULT);
            int ult=state.get(ElementalSword.FORM).intValue()*3+2;
            double cast=time-state.get(ult)+20*ElementalSword.COOLDOWN[ult];
            if (cast>=0 && cast<16) {
                double motion=sin(PI*cast/16);
                matrices.translate(0,(ult==8 ? .2 : -.34)*motion,0);
                matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotation(
                    (float)((ult==8 ? -.48 : ult==5 ? .68 : 2.92)*motion)));
            }
        }
        matrices.scale(.05f,.05f,.05f);
        queue.submitCustom(matrices,Facet.LAYER,(entry,out) -> draw(new Facet(entry,out),time,age,form,glint));
        matrices.pop();
    }

    private static Vec3d at(double x,double y) { return new Vec3d(x,y,0); }
    private static final int GOLD = 0xffffdc85, BRASS = 0xff93513a, NIGHT = 0xff231936, STEEL = 0xff615375;
    static final int[] EDGE = {0xffffe580,0xffafffff,0xffefffff,0xffefff9a};
    static final int[] MID = {0xffff5621,0xff14deda,0xff70bcff,0xff95ef3c};
    static final int[] DARK = {0xff9b1824,0xff1448ad,0xff4541ab,0xff08644b};

    private static void draw(Facet f,double t,double age,int n,boolean glint) {
        int edge=EDGE[n], color=MID[n], low=DARK[n];
        f.rod(at(0,-7.3),at(0,-1),.59,.66,STEEL,NIGHT);
        for(int i=0;i<6;i++) {
            double y=-7+i;
            f.rod(at(0,y),at(0,y+.34),.69,.67,i%3==0 ? GOLD : 0xffa66251,BRASS);
        }
        f.gem(at(0,-7.75),1.04,1.47,GOLD,BRASS);
        f.gem(new Vec3d(0,-7.8,.53),.53,.81,edge,low);
        f.rod(at(0,-2.25),at(0,-1.3),.87,1.34,GOLD,BRASS);
        for (int s : new int[]{-1,1}) {
            Vec3d elbow=at(s*3.1,-.38);
            f.rod(at(0,-1.25),elbow,1.02,.77,STEEL,NIGHT);
            f.rod(elbow,at(s*5.45,2.4),.84,0,GOLD,BRASS);
            f.rod(elbow,at(s*4.4,-1.56),.59,0,edge,low);
            f.rod(at(s*1.7,-.85),at(s*2.82,1.85),.52,0,GOLD,BRASS);
            f.gem(at(s*3.8,1.86+.25*sin(t*.12+s)),.38,.84,edge,color);
            for (int face : new int[]{-1,1}) {
                f.rod(new Vec3d(0,-1.45,face*.76),new Vec3d(s*3.25,-.32,face*.57),.22,.13,GOLD,color);
                f.rod(new Vec3d(s*2,.24,face*.28),new Vec3d(s*1.02,2.1,face*.32),.22,.13,edge,BRASS);
            }
        }
        double spin=t*.042+age*PI/8;
        Vec3d u=new Vec3d(cos(spin),0,sin(spin)), v=new Vec3d(-sin(spin),0,cos(spin));
        Vec3d gem=at(0,.52+.1*sin(t*.17));
        f.tube(gem.add(0,-1.58,0),gem,u,v,0,1.26,color,low);
        f.tube(gem,gem.add(0,1.58,0),u,v,1.26,0,0xffffffff,edge);
        double growth=age<6 ? 1-age/6 : clamp((age-6)/8,0,1);
        if (growth>.01) blade(f,n,t,growth);
        if (age<16) {
            double flare=sin(PI*age/16);
            for(int i=0;i<25;i++) {
                double a=i*2.4+age*.25, r=(2+i%4)*flare;
                f.gem(new Vec3d(cos(a)*r,1+(i%13)*(age<6 ? 1-age/12 : age/16),sin(a)*r),
                    .23*flare,.67*flare,edge,color);
            }
        }
        double y=age<16 ? 2+15*growth : 2+(t*(glint ? .51 : .24))%24;
        if(n!=0 && n!=2 && y<17) for(int s : new int[]{-1,1})
            f.rod(new Vec3d(-1.6,y-.5,s*.9),new Vec3d(1.6,y+.5,s*.9),.02,.18,0xddffffff,edge);
    }

    // Profiles are measured from the floating jewel, with a continuous cutting edge on both sides.
    private static final double[] FLAME = {.63,1.22,1.71,1.82,1.63,1.35,1.26,1.39,1.55,
        1.53,1.35,1.19,1.12,1.01,.71,.37,0};
    private static final double[] GLACIER = {.45,1.03,1.55,1.64,1.52,1.36,1.32,1.28,1.24,
        1.20,1.16,1.12,1.08,1.04,.93,.49,0};

    private static Vec3d section(int i, int side, int face, boolean fire, double t, double growth,
                                 double offset, double depth) {
        double w = (fire ? FLAME : GLACIER)[i];
        double bend = fire ? .42*sin(i*.79) + .075*sin(i*.92-t*.14)*sin(i*PI/16) : 0;
        return new Vec3d(bend+side*offset*w,2+i*growth,face*depth*w);
    }

    private static int mix(int a, int b, double amount) {
        int value = 0xff000000;
        for (int shift=0; shift<=16; shift+=8) {
            int channel=a>>shift & 255;
            value |= (channel+(int)(((b>>shift & 255)-channel)*amount))<<shift;
        }
        return value;
    }

    private static void forgedBlade(Facet f,boolean fire,double t,double k) {
        for (int face : new int[]{-1,1}) for (int side : new int[]{-1,1}) {
            boolean lit=side==face;
            Vec3d ridge=null, vein=null, shoulder=null, bevel=null, edge=null;
            int hot=0, glimmer=0, core=0;
            for (int i=0;i<=16;i++) {
                if (!fire && i!=0 && i!=2 && i!=3 && i!=6 && i!=11 && i!=14 && i!=16) continue;
                double flow=.5+.5*cos(i*.93-t*.19);
                double inner = fire ? .17+.12*flow : .075;
                Vec3d a=section(i,side,face,fire,t,k,0,.57);
                Vec3d b=section(i,side,face,fire,t,k,inner,.48);
                Vec3d c=section(i,side,face,fire,t,k,fire ? .48+.07*sin(i*1.5+side) : .45+.19*cos(i*1.13),.38);
                Vec3d d=section(i,side,face,fire,t,k,.81,.19);
                Vec3d e=section(i,side,face,fire,t,k,1,0);
                int heat=fire ? mix(0xffff6b0d,0xfffff8a6,flow) : mix(0xff5beaff,0xffffffff,flow);
                int innerLight=fire ? mix(0xffb21810,0xffff5a03,flow)
                    : mix(lit ? 0xff116dc1 : 0xff313a9b,lit ? 0xff76efff : 0xff288fee,flow);
                int shine=fire ? mix(0xffff4a09,0xffffdd60,flow) : mix(0xff75b9ff,0xfff6ffff,flow);
                if (i>0) {
                    f.quad(ridge,vein,b,a,hot,heat);
                    f.quad(vein,shoulder,c,b,core,innerLight);
                    if (fire) {
                        int dark=lit ? 0xff58172a : 0xff2b1732;
                        f.quad(shoulder,bevel,d,c,dark,i%4==0 ? 0xff991f21 : dark);
                    } else {
                        // Alternating cuts catch the light independently on a straight crystal blade.
                        int shade=lit ? 0xff299de7 : 0xff474cc3;
                        int flash=lit ? 0xffadfbff : 0xff679dff;
                        f.quad(shoulder,bevel,d,d,shade,flash);
                        f.quad(shoulder,d,c,c,flash,shade);
                    }
                    f.quad(bevel,edge,e,d,glimmer,shine);
                    if (fire && (i+side)%5==0 && i<14) {
                        Vec3d cut=c.add(0,0,.035*face);
                        f.rod(cut,bevel.add(0,0,.03*face),.062,.018,heat,shine);
                    }
                } else {
                    f.quad(a,c,e,at(0,2),heat,shine);
                }
                ridge=a; vein=b; shoulder=c; bevel=d; edge=e;
                hot=heat; glimmer=shine; core=innerLight;
            }
        }
        for (int side : new int[]{-1,1}) {
            if (fire) {
                for (int i=0;i<3;i++) {
                    int h=2+4*i+(side>0 ? 1 : 0);
                    Vec3d foot=section(h,side,1,true,t,k,.72,0);
                    Vec3d knee=foot.add(side*(.89-.1*i),1.25*k,0);
                    Vec3d crest=knee.add(side*.34,.84*k,0);
                    Vec3d tip=crest.add(side*(-.21+.23*cos(t*.18+i)),(1.22+.42*sin(t*.23+i+side))*k,0);
                    f.rod(foot,knee,.36,.33,0xffff7e0f,0xffd3210c);
                    f.rod(knee,crest,.33,.23,0xffffbc25,0xffff4507);
                    f.rod(crest,tip,.23,0,0xffffed89,0xffff880e);
                }
            } else {
                Vec3d center=new Vec3d(0,2+5.9*k,side*.84);
                for(int j=0;j<6;j++) {
                    double a=j*PI/3;
                    Vec3d p=center.add(.79*sin(a),1.38*k*cos(a),0);
                    f.rod(center,p,.115,0,0xffffffff,0xff7fffff);
                    f.rod(p,center.add(.45*sin(a+PI/3),.79*k*cos(a+PI/3),0),.044,.044,0xffbfffff,0xff65cdff);
                }
                f.gem(center,.25,.41*k,0xffffffff,0xff8affff);
                for(int j=0;j<2;j++) {
                    Vec3d base=at(.62*side,2+(j*.94)*k);
                    Vec3d joint=at(side*(1.9+.3*j),2+(1.6+j*1.33)*k);
                    Vec3d tip=at(side*(2.98-.48*j),2+(3.87+j*2.88)*k);
                    f.rod(base,joint,.16,.49,0xff8df5ff,0xff5066cc);
                    f.rod(joint,tip,.49,0,0xffe6ffff,0xff57affc);
                }
            }
        }
        for (int i=0;i<12;i++) {
            double u=(i*.618+t*(fire ? .022 : .007))%1;
            double radius=sin(PI*u)*.12;
            double spin=i*2.4+t*.052;
            Vec3d p=new Vec3d(2.34*cos(spin),2+u*16*k,1.32*sin(spin));
            if(fire) f.rod(p,p.add(.13*sin(spin),radius*5,0),radius,0,0xffffea6c,0xffff510f);
            else {
                f.gem(p,radius,2.1*radius,0xffffffff,0xff92faff);
                if(i%3==0) f.rod(p.add(-2*radius,0,0),p.add(2*radius,0,0),.02,.02,0xffecffff,0xff8bdeff);
            }
        }
    }

    private static void blade(Facet f,int n,double t,double k) {
        if (n==0 || n==2) {
            forgedBlade(f,n==0,t,k);
            return;
        }
        int edge=EDGE[n], color=MID[n];
        Vec3d root=at(0,2);
        Vec3d prev=root;
        double width=.78;
        for(int i=1;i<=16;i++) {
            double q=i/16., y=2+16*q*k;
            double x=switch(n) {
                case 1 -> .57*sin(q*7-t*.09)*sin(q*PI);
                case 3 -> 3*q*q-1.6*q;
                default -> 0;
            };
            Vec3d tip=at(x,y);
            double w=i<4 ? .85+.3*i : 1.8*(1-pow(q,3));
            f.tube(prev,tip,new Vec3d(1,0,0),new Vec3d(0,0,.68),width,w,
                n==1 ? 0xbd41e8ff : 0xff98552e, n==1 ? 0xb01a6ddb : 0xff432537);
            for(int s : new int[]{-1,1}) {
                f.rod(prev.add(s*width,0,0),tip.add(s*w,0,0),.16,i==16 ? 0 : .16,edge,color);
                double a = .15*sin(i+t*.15);
                Vec3d base=prev.add(0,0,s*width*.78), peak=tip.add(a,0,s*w*.78);
                f.rod(base,peak,.21,i==16 ? 0 : .21,color,edge);
                if (i%4==0 && i<15) {
                    for(int dir : new int[]{-1,1}) {
                        Vec3d corner=base.add(dir*.64,.22*k,0);
                        f.rod(base.add(0,-.55*k,0),corner,.07,.11,edge,color);
                        f.rod(corner,peak.add(0,.35*k,0),.11,.03,edge,color);
                    }
                    f.gem(base.add(0,.18*k,s*.1),.22,.36*k,0xffffffff,edge);
                }
            }
            if (n==3) {
                double a=i*.89;
                f.rod(prev.add(cos(a-.89)*width,0,sin(a-.89)*width*.8),
                    tip.add(cos(a)*w,0,sin(a)*w*.8),.25,.25,color,DARK[n]);
                if (i%4==0 && i<14) {
                    int s=i==8 ? -1 : 1;
                    f.rod(tip.add(s*w*.8,0,0),tip.add(s*(w+1.6),2*k,0),.66,0,edge,DARK[n]);
                    for(int j=0;j<5;j++) f.gem(tip.add(s*w+.38*cos(j*1.257),.38*sin(j*1.257),.4),.27,.33,0xffffefac,0xffff6479);
                }
            }
            prev=tip;
            width=w;
        }
        for(int i=0;i<7;i++) {
            double a=t*.075+i*2.4, q=(i/7.+t*.012)%1;
            f.gem(new Vec3d(2.5*cos(a),2+q*15*k,sin(a)*1.5),.17,.23+.24*sin(q*PI),edge,color);
        }
    }
}
