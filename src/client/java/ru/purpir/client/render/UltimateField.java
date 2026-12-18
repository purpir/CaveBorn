package ru.purpir.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import static java.lang.Math.*;

/** Each field uses a single atlas for the floor, animated surfaces, and airborne fragments. */
record UltimateField(MatrixStack.Entry pose, VertexConsumer out, Vec3d center, double age, double duration) {
    private static final RenderLayer VOLCANO = layer("volcano_heart");
    private static final RenderLayer ZERO = layer("absolute_zero");
    private static final RenderLayer FOREST = layer("forest_awakening");
    private static final int SIDES = 64;

    private static RenderLayer layer(String name) {
        return RenderLayer.getEntityTranslucent(Identifier.of("caveborn","textures/entity/"+name+".png"));
    }

    static RenderLayer layer(int skill) {
        return switch (skill) {
            case 2 -> VOLCANO;
            case 8 -> ZERO;
            case 11,18 -> FOREST;
            default -> null;
        };
    }

    void draw(int skill) {
        if (age<=0 || age>=duration+14) return;
        switch (skill) {
            case 2 -> volcano();
            case 8 -> glacier();
            case 11 -> forest();
            case 18 -> bind();
        }
    }

    private void vertex(Vec3d p,double u,double v,double alpha) {
        double fade=clamp((p.lengthSquared()-.18)*.92,0,1);
        out.vertex(pose,(float)p.x,(float)p.y,(float)p.z)
            .color(255,255,255,(int)(255*fade*clamp(alpha,0,1)))
            .texture((float)(u/256),(float)(v/384)).overlay(OverlayTexture.DEFAULT_UV)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(0,1,0);
    }

    private static double ease(double x) {
        x=clamp(x,0,1);
        return x*x*(3-2*x);
    }

    private static Vec3d polar(Vec3d p,double a,double r,double h) {
        return p.add(cos(a)*r,h,sin(a)*r);
    }

    private static Vec3d tangent(double angle,double width) {
        return new Vec3d(-sin(angle)*width,0,cos(angle)*width);
    }

    // UVs in atlas pixels. First edge is the base, second edge the tip.
    private void panel(Vec3d a,Vec3d b,Vec3d c,Vec3d d,double left,double right,double bottom,double top,double alpha) {
        vertex(a,left,bottom,alpha);
        vertex(b,right,bottom,alpha);
        vertex(c,right,top,alpha);
        vertex(d,left,top,alpha);
    }

    private void tile(int id,Vec3d a,Vec3d b,Vec3d c,Vec3d d,double alpha) {
        double u=128.5+(id%2)*64, v=256.5+(id/2)*64;
        panel(a,b,c,d,u,u+63,v+63,v,alpha);
    }

    private void sprite(int id,Vec3d p,double w,double h,double spin,double alpha) {
        if(w<.005 || alpha<.04) return;
        Vec3d u=new Vec3d(p.z,0,-p.x).normalize();
        Vec3d v=p.crossProduct(u).normalize();
        Vec3d right=u.multiply(w*cos(spin)).add(v.multiply(w*sin(spin)));
        Vec3d up=v.multiply(h*cos(spin)).subtract(u.multiply(h*sin(spin)));
        tile(id,p.subtract(right).subtract(up),p.add(right).subtract(up),p.add(right).add(up),p.subtract(right).add(up),alpha);
    }

    // Reveal the ground in place, keeping individual fractures, leaves and runes fixed in the world.
    private void ground(double radius,double front,double alpha) {
        if(front<=0 || alpha<=0) return;
        double previous=0;
        for(int j=1;j<=7;j++) {
            double next=min(front,j/7.);
            double u=1,v=0;
            for(int i=1;i<=SIDES;i++) {
                double x=cos(TAU*i/SIDES), z=sin(TAU*i/SIDES);
                floorVertex(radius,previous,u,v,alpha);
                floorVertex(radius,previous,x,z,alpha);
                floorVertex(radius,next,x,z,alpha);
                floorVertex(radius,next,u,v,alpha);
                u=x; v=z;
            }
            if(next>=front) break;
            previous=next;
        }
    }

    private void floorVertex(double radius,double r,double x,double z,double opacity) {
        vertex(center.add(x*r*radius,.047,z*r*radius),128+127.5*r*x,128+127.5*r*z,opacity);
    }

    private void ripple(double radius,double width,double height,double opacity) {
        if (radius<=.05 || opacity<=.05) return;
        Vec3d inside=null,outside=null;
        for(int i=0;i<=SIDES;i++) {
            double angle=TAU*i/SIDES;
            Vec3d inner=polar(center,angle,max(0,radius-width),.075);
            Vec3d outer=polar(center,angle,radius,height+.09);
            if(i>0) {
                double u=192.5+(i-1)%8*7.875;
                panel(inside,inner,outer,outside,u,u+7.875,383.5,320.5,opacity);
            }
            inside=inner; outside=outer;
        }
    }

    private void volcano() {
        double burst=age-duration;
        double reveal=ease(age/16), cooling=1-ease((burst-3)/11);
        ground(7,reveal,(.80+.20*ease(age/18))*cooling);
        if(burst<0) ripple(7*reveal,.85,.22,.94);
        else ripple(8*ease(burst/11),1.9,.55,1-ease((burst-8)/6));
        for(int i=0;i<12;i++) {
            double a=TAU*i/12;
            double distance=i%2==0 ? 5.85 : 3.78;
            Vec3d vent=polar(center,a,distance,.04);
            double fuse=ease((age-distance*1.78)/7);
            double flash=fuse*cooling;
            if(flash<=0) continue;
            sprite(1,vent.add(0,.14,0),1.42,.51,0,flash);
            double q=clamp((burst-.65*(i%3))/12,0,1);
            double power=sin(PI*pow(q,.73));
            double h=.76*fuse*cooling+power*(3.25+1.68*cos(i*2.7));
            if(h>.05) jet(vent,a,h,power,flash);
            // Separate arcs for chunks of crust and drifting embers.
            for(int j=0;j<7;j++) {
                double t=(age*.081+i*.387+j*.142)%1;
                Vec3d p=polar(vent,a+j*2.4,.15+t*.76,(.64+h)*t);
                double size=(.08+.11*power)*sin(PI*t);
                sprite(1,p,size,size*1.65,.21,flash);
                if(j>=3 || burst<=0) continue;
                double flight=burst/14;
                Vec3d rock=polar(vent,a+j*2.4,flight*(1.9+j*.56),
                    (2.1+1.2*sin(i+j)+j*.39)*4*flight*(1-flight));
                double w=(.14+.07*cos(i+j))*cooling;
                sprite(0,rock,w,w*1.21,i+burst*.32,1);
            }
        }
    }

    private void jet(Vec3d base,double angle,double height,double power,double opacity) {
        Vec3d[] last=new Vec3d[9];
        for(int j=0;j<=5;j++) {
            double u=j/5., v=383.5-127*u;
            double width=(.39+.46*power)*(1.12-.94*sqrt(u)+.11*sin(10*u-age*.52+angle));
            Vec3d p=polar(base,angle+u*.36,u*u*power*.88,u*height);
            Vec3d left=null,corner=null;
            for(int i=0;i<=8;i++) {
                double a=TAU*i/8+angle+u*.84+age*.068;
                Vec3d next=polar(p,a,width*(1+.12*cos(3*a+u*5)),0);
                if(i>0 && j>0) {
                    double x=.5+127*i/8.;
                    panel(corner,last[i],next,left,x-127./8,x,v+127./5,v,opacity);
                }
                corner=last[i];
                last[i]=left=next;
            }
        }
        sprite(2,base.add(0,height*.4,0),.38+.15*power,height*.48,0,opacity);
    }

    private void glacier() {
        double burst=age-duration, melt=1-ease(burst/13);
        double reach=ease(age/11);
        ground(8,reach,melt);
        if(age<14) ripple(8*reach,.84,.5,1-ease((age-10)/4));
        if(burst>=0) ripple(8*ease(burst/10),1.3,1.02,melt);
        for(int i=0;i<12;i++) {
            double a=TAU*i/12;
            boolean tall=i%2==0;
            Vec3d base=polar(center,a,tall ? 6.44 : 5.01,.01);
            double growth=ease((age-4-i%3)/10)*(1-ease(burst/3));
            double height=(tall ? 3.87 : 1.95)*growth;
            if(growth>.01) {
                prism(base,a,height,.57*growth,.19);
                for(int j : new int[]{-1,1})
                    prism(polar(base,a+j*PI/2,.42,0),a+j*1.27,height*.67,.33*growth,.54);
                double flash=ease((age-duration+9)/9);
                sprite(1,polar(base,a,.19*height,height),.48+flash,.48+flash,a,.5+flash);
                if(flash>0) sprite(2,base.add(0,height*.68,0),.53,.53,-age*.042,flash);
            }
            for(int j=0;j<9;j++) {
                double drift=(age*.021+i*.374+j*.23)%1;
                double angle=a+j*2.4;
                if(burst<0) {
                    Vec3d p=polar(center,a+j*.059,2+(j*.769+i*.31)%5.6,drift*2.67);
                    double w=(j%3==0 ? .145 : .072)*sin(PI*drift);
                    sprite(j%3==0 ? 2 : 1,p,w,w,angle+age*.06,reach);
                } else {
                    double t=burst/14;
                    Vec3d p=polar(base,angle,(.9+j*.35)*t,
                        (.5+j*.29)*(tall ? 1 : .68)+t*(4.6+sin(i+j)*2-7*t));
                    if(p.y<=center.y) continue;
                    double w=(.12+.053*cos(j+i))*(1-t*t);
                    sprite(0,p,w,w*1.87,a+burst*.24+j,melt);
                    if(j%2==0) sprite(1,p,w*2.8,w*2.8,angle,melt);
                }
            }
        }
    }

    private void prism(Vec3d base,double angle,double h,double w,double lean) {
        Vec3d shoulder=polar(base,angle,h*.65*lean,h*.65);
        Vec3d tip=polar(base,angle,h*lean,h);
        Vec3d foot=null,joint=null;
        for(int j=0;j<=6;j++) {
            double a=angle+TAU*j/6;
            Vec3d b=polar(base,a,w*.74,0);
            Vec3d m=polar(shoulder,a,w,h*.068*cos(a));
            if(j>0) {
                double u=((j-1)%4)*32+.5;
                panel(foot,b,m,joint,u,u+31,383.5,289,.94);
                panel(joint,m,tip,tip,u,u+31,289,256.5,.96);
            }
            foot=b; joint=m;
        }
    }

    private void forest() {
        double reveal=ease(age/16), fade=1-ease((age-duration)/14);
        double beat=age-40*max(1,round(age/40));
        double spike=ease((beat+6)/6)*(1-ease(beat/8));
        ground(9,reveal,.92*fade);
        if(age<19) ripple(9*reveal,.97,.51,1-ease((age-15)/4));
        if(beat>0) ripple(9*ease(beat/12),1.64,.62,1-ease((beat-8)/5));
        for(int i=0;i<9;i++) {
            double a=TAU*i/9;
            Vec3d prev=polar(center,a,.7,.01);
            for(int j=2;j<=16;j++) {
                double u=j/16.;
                if(u>reveal) break;
                double dir=a+.48*u+.22*sin(u*7);
                double y=.07+fade*(.16+.2*sin(u*14)+.51*pow(u,3));
                Vec3d p=polar(center,dir,8.52*u,y);
                branch(prev,p,dir,(.21-.11*u)*fade,(.20-.11*u)*fade,j);
                if(j%2==0) leaf(p,dir+(j%4==0 ? 1.4 : -1.4),.62*fade,.42*fade);
                prev=p;
            }
        }
        for(int i=0;i<42;i++) {
            double a=i*2.399963, r=8.53*sqrt((i+.6)/42);
            double size=ease((age-1.6*r)/7)*fade;
            if(size<=0) continue;
            Vec3d base=polar(center,a,r,.04);
            double h=(.38+.28*(1+sin(i*4.3)))*size;
            Vec3d bud=polar(base,a+.18*age,.065*size,h);
            branch(base,bud,a,.052*size,.036*size,i);
            leaf(base,a,.57*size,.25*size);
            leaf(base,a+2.7,.49*size,.33*size);
            blossom(bud,a,(.43+.135*cos(i))*size*(1+.29*spike));
            double rise=(age*.015+i*.618)%1;
            Vec3d mote=polar(bud,age*.064+i,.48,rise*2);
            sprite(1,mote,.19,.19,a,sin(PI*rise)*size);
            if(spike>0) {
                Vec3d start=polar(base,a+PI,.38,0);
                Vec3d bend=polar(start,a+.5,.21,spike*.83);
                Vec3d tip=polar(bend,a-.55,.37,spike*(.98+.43*cos(i)));
                branch(start,bend,a,.23*spike,.153*spike,i);
                branch(bend,tip,a,.153*spike,0,i+1);
                sprite(1,tip,.28,.28,a,spike);
            }
            if(age>duration) {
                double q=(age-duration)/14;
                Vec3d petal=polar(bud,a+q*2,q*1.6,3*q*(1-q)+q);
                sprite(0,petal,.11,.21,a+q*6,fade);
            }
        }
    }

    private void blossom(Vec3d p,double phase,double size) {
        for(int j=0;j<10;j++) {
            double angle=phase+j*TAU/5+(j<5 ? 0 : PI/5);
            double lift=j<5 ? .47 : .99;
            Vec3d tip=polar(p,angle,size*(j<5 ? 1 : .61),size*lift);
            Vec3d side=tangent(angle,size*(j<5 ? .58 : .39));
            tile(0,p.subtract(side),p.add(side),tip.add(side),tip.subtract(side),1);
        }
        sprite(1,p.add(0,size*.47,0),size*.86,size*.86,phase,1);
    }

    private void leaf(Vec3d base,double angle,double length,double lift) {
        Vec3d side=tangent(angle,length*.33);
        Vec3d tip=polar(base,angle,length,lift);
        tile(2,base.subtract(side),base.add(side),tip.add(side),tip.subtract(side),1);
    }

    private void branch(Vec3d start,Vec3d end,double a,double r,double s,int seed) {
        Vec3d side=tangent(a,1);
        Vec3d top=side.crossProduct(end.subtract(start)).normalize();
        Vec3d last=null,prev=null;
        for(int j=0;j<=4;j++) {
            Vec3d normal=switch(j) {
                case 0,4 -> side;
                case 1 -> top;
                case 2 -> side.multiply(-1);
                default -> top.multiply(-1);
            };
            Vec3d p=start.add(normal.multiply(r)), q=end.add(normal.multiply(s));
            if(j>0) {
                double u=((j+seed)%4)*32+.5;
                panel(last,p,q,prev,u,u+31,383.5,256.5,1);
            }
            last=p; prev=q;
        }
    }

    // Follow each rooted target independently of the caster's field.
    private void bind() {
        double growth=ease(age/7)*(1-ease((age-duration+5)/5));
        if(growth<=0) return;
        for(int j=0;j<3;j++) {
            Vec3d prev=polar(center,j*TAU/3,1,.04);
            for(int i=1;i<=16;i++) {
                double angle=j*TAU/3+i*.303;
                Vec3d p=polar(center,angle,.44+.61*exp(-i*.5),growth*i*.083);
                branch(prev,p,angle+PI/2,.095*growth,.087*growth,i);
                if(i%4==0) leaf(p,angle,.33*growth,.22*growth);
                prev=p;
            }
        }
    }
}
