package ru.purpir.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import static java.lang.Math.*;

/** The surface, breakers and spray share one atlas and render pass. Coordinates are camera relative. */
record OceanEye(MatrixStack.Entry pose, VertexConsumer out, Vec3d center, double age, double duration) {
    static final RenderLayer LAYER = RenderLayer.getEntityTranslucent(
        Identifier.of("caveborn","textures/entity/ocean_eye.png"));
    private static final int SIDES = 64;
    private static final int RINGS = 12;

    private void vertex(Vec3d p, double u, double v, double alpha) {
        // Fade close to the camera so a player standing inside a breaker can still see the fight.
        double near = clamp((p.lengthSquared()-.09)*1.4,0,1);
        out.vertex(pose,(float)p.x,(float)p.y,(float)p.z)
            .color(255,255,255,(int)(255*near*clamp(alpha,0,1)))
            .texture((float)(u/256),(float)(v/256)).overlay(OverlayTexture.DEFAULT_UV)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(0,1,0);
    }

    private Vec3d polar(double a,double r,double h) {
        return center.add(cos(a)*r,h,sin(a)*r);
    }

    private static double ease(double x) {
        x=clamp(x,0,1);
        return x*x*(3-2*x);
    }

    void draw() {
        double remaining=duration-age;
        if (remaining>0 && age>0) {
            double swell=ease(age/11);
            double closing=ease(remaining/13);
            double size=swell*(.12+.88*closing);
            double phase=age*.069+1.6*(1-closing);
            surface(size,phase,swell*ease(remaining/4));
            for(int i=0;i<7;i++) {
                double offset=i*TAU/7;
                double cycle=(age*.023+i*.618034)%1;
                double strength=sin(PI*cycle)*size;
                if (strength<.04) continue;
                // Each crest travels around the eye and falls inward as it breaks.
                double r=(6.55-cycle*4.85)*size;
                double height=(.88+.37*cos(offset))*strength;
                double start=offset+phase+cycle*.66;
                breaker(start,r,height,size);
                for(int j=0;j<7;j++) {
                    double step=(age*.073+j*.386+i*.214)%1;
                    double a=start+.52+j*.099+.27*step;
                    double h=.18+height*(.84+(2.6+sin(j*3.46))*step*(1-step)-.35*step);
                    spray(polar(a,r-(step*.83+j*.077)*size,h),(.028+.034*strength)*sin(PI*step),j==2);
                }
            }
        } else if (remaining<=0) release(-remaining/14);
    }

    private void surface(double size,double phase,double opacity) {
        Vec3d[] last=new Vec3d[SIDES+1];
        for(int j=0;j<=RINGS;j++) {
            double r=j/(double)RINGS;
            double v=.5+127*r;
            double swell=sin(PI*r);
            Vec3d left=null,corner=null;
            for(int i=0;i<=SIDES;i++) {
                double a=TAU*i/SIDES+phase+.62*(1-r)*(1-r);
                double ripple=sin(a*4-r*9-age*.23)+.48*cos(a*7+r*6-age*.18);
                double h=.055+size*swell*(.39+.135*ripple);
                Vec3d p=polar(a,r*7*size,h);
                if (j>0 && i>0) {
                    double u=256.0*i/SIDES;
                    vertex(corner,u-256.0/SIDES,v-127.0/RINGS,opacity);
                    vertex(last[i],u,v-127.0/RINGS,opacity);
                    vertex(p,u,v,opacity);
                    vertex(left,u-256.0/SIDES,v,opacity);
                }
                corner=last[i];
                last[i]=left=p;
            }
        }
    }

    // Fold the lip towards the eye to give the wave thickness when seen from ground level.
    private void breaker(double start,double radius,double height,double size) {
        Vec3d bottom=null,back=null,lip=null;
        for(int j=0;j<=18;j++) {
            double q=j/18., a=start+q*1.47;
            double r=radius+(.44-q*.99)*size;
            double h=height*sin(PI*q)*(.88+.18*sin(12*q+start));
            Vec3d foot=polar(a,r+.46*size,.04);
            Vec3d shoulder=polar(a,r+.1*size,.21*size+.78*h);
            Vec3d curl=polar(a+.052*h,r-.32*h,.24*size+1.24*h);
            if(j>0) {
                double u=.5+255*q;
                strip(bottom,foot,shoulder,back,u,207.5,160,height*1.45);
                strip(back,shoulder,curl,lip,u,160,128.5,height*1.45);
            }
            bottom=foot; back=shoulder; lip=curl;
        }
    }

    private void strip(Vec3d a,Vec3d b,Vec3d c,Vec3d d,double u,double v,double top,double fade) {
        double prev=u-255./18;
        vertex(a,prev,v,fade);
        vertex(b,u,v,fade);
        vertex(c,u,top,fade);
        vertex(d,prev,top,fade);
    }

    private void spray(Vec3d p,double radius,boolean star) {
        if(radius<.008) return;
        Vec3d right=new Vec3d(p.z,0,-p.x).normalize().multiply(radius);
        Vec3d up=p.crossProduct(right).normalize().multiply(radius*(star ? 1 : 1.48));
        double u=star ? 16.5 : .5;
        vertex(p.subtract(right).add(up),u,208.5,1);
        vertex(p.add(right).add(up),u+15,208.5,1);
        vertex(p.add(right).subtract(up),u+15,223.5,1);
        vertex(p.subtract(right).subtract(up),u,223.5,1);
    }

    private void release(double q) {
        if(q>=1) return;
        // A low wash spreads back out from the impact, fading behind the foam.
        double wash=1+6*q*(2-q);
        Vec3d inner=null,outer=null;
        for(int i=0;i<=SIDES;i++) {
            double a=TAU*i/SIDES;
            Vec3d p=polar(a,.35,.06);
            Vec3d rim=polar(a,wash,.10+.045*cos(6*a+q*7));
            if(i>0) {
                double u=256.0*i/SIDES,prev=256.0*(i-1)/SIDES;
                vertex(inner,prev,67,0);
                vertex(p,u,67,0);
                vertex(rim,u,127.5,1-q);
                vertex(outer,prev,127.5,1-q);
            }
            inner=p; outer=rim;
        }
        double height=4.2*sin(PI*pow(q,.67));
        double radius=.68+q*2.6;
        for(int i=0;i<5;i++) {
            Vec3d foot=null,top=null;
            for(int j=0;j<=18;j++) {
                double u=j/18., a=TAU*(i+u)/5+q;
                Vec3d base=polar(a,.38+q,.06);
                Vec3d crest=polar(a+.32,radius,height*(.45+.53*sin(PI*u)+.13*sin(3*a)));
                if(j>0) strip(foot,base,crest,top,.5+255*u,207.5,128.5,1-q*q);
                foot=base; top=crest;
            }
        }
        for(int i=0;i<70;i++) {
            double r=(1.6+i%11*.5)*q;
            double h=(3+i%7*.4+.55*cos(i*1.76))*4*q*(1-q);
            spray(polar(i*2.4,r,h),.083*(1-q*q),i%6==0);
        }
    }
}
