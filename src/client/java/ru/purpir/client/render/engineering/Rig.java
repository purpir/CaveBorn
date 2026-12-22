package ru.purpir.client.render.engineering;

import net.minecraft.client.model.*;
import net.minecraft.client.render.*;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Rigid assemblies, measured in sixteenths. Each swatch is 128x64 texels. */
final class Rig {
    private static final Identifier SKIN=Identifier.of("caveborn","textures/entity/engineering.png");
    static final int BLACK=0, DARK=1, BLUE=2, STEEL=3, SILVER=4, EDGE=5, RUST=6, COPPER=7,
        BRASS=8, GOLD=9, CREAM=10, LEATHER=11, WRAP=12, TEAL=13, ICE=14, WHITE=15,
        INDIGO=16, PURPLE=17, LILAC=18, NAVY=19, ARC=20, SKY=21, RED=22, FIRE=23, YELLOW=24;
    private final ModelPart body,glow;
    private Rig(ModelPart body,ModelPart glow) { this.body=body; this.glow=glow; }

    void draw(MatrixStack m,OrderedRenderCommandQueue q,int light,int overlay,boolean glint,int outline) {
        var layer=RenderLayer.getEntityCutoutNoCull(SKIN);
        if (body!=null) {
            q.submitModelPart(body,m,layer,light,overlay,null,false,false,-1,null,outline);
            if(glint) q.getBatchingQueue(1).submitModelPart(body,m,RenderLayer.getArmorEntityGlint(),light,overlay,null);
        }
        if (glow!=null) q.submitModelPart(glow,m,layer,LightmapTextureManager.MAX_LIGHT_COORDINATE,
            overlay,null,false,false,-1,null,outline);
    }

    static final class Builder {
        private final ModelData body=new ModelData(),lights=new ModelData();
        private int count,lit;

        void b(int color,double x,double y,double z,double w,double h,double d) {
            part(color,x,y,z,w,h,d,0,0,0,false);
        }
        void l(int color,double x,double y,double z,double w,double h,double d) {
            part(color,x,y,z,w,h,d,0,0,0,true);
        }
        void tilt(int color,double x,double y,double z,double w,double h,double d,double pitch) {
            part(color,x,y,z,w,h,d,pitch,0,0,false);
        }
        void part(int color,double x,double y,double z,double w,double h,double d,double rx,double ry,double rz,boolean glow) {
            var root=(glow ? lights : body).getRoot();
            int id=glow ? lit++ : count++;
            var box=ModelPartBuilder.create().uv(color%8*128+1+id%7,color/8*64+1+id%11)
                .cuboid((float)(-w/2),(float)(-h/2),(float)(-d/2),(float)w,(float)h,(float)d);
            root.addChild("p"+id,box,ModelTransform.of((float)x,(float)y,(float)z,(float)rx,(float)ry,(float)rz));
        }
        // Recessed bands around the bore. The centre stays open.
        void ring(int color,double y,double z,double radius,double width,double depth,boolean glow) {
            for(int i=0;i<12;i++) {
                double a=i*Math.PI/6;
                part(color,-Math.sin(a)*radius,y+Math.cos(a)*radius,z,(radius+width*.5)*.54,width,depth,0,0,a,glow);
            }
        }
        void hub(int color,double x,double y,double z,double radius,double width) {
            for(int i=0;i<4;i++) part(color,x,y,z,width,2*radius,.83*radius,i*Math.PI/4,0,0,false);
        }
        Rig bake() { return new Rig(model(body,count),model(lights,lit)); }
        private ModelPart model(ModelData data,int n) {
            return n==0 ? null : TexturedModelData.of(data,1024,256).createModel();
        }
    }
}
