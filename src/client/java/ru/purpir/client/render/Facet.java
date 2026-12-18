package ru.purpir.client.render;

import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** Four-sided tapered prisms with a bright edge and a shaded back. */
record Facet(MatrixStack.Entry entry, VertexConsumer out) {
    static final RenderLayer LAYER = RenderLayer.getEntityTranslucent(
        Identifier.of("caveborn","textures/gui/elemental/white.png"));

    void vertex(Vec3d v, int color) {
        out.vertex(entry,(float)v.x,(float)v.y,(float)v.z).color(color).texture(.5f,.5f)
            .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
            .normal(0,1,0);
    }

    void quad(Vec3d a,Vec3d b,Vec3d c,Vec3d d,int from,int to) {
        vertex(d,to); vertex(c,to); vertex(b,from); vertex(a,from);
    }

    void rod(Vec3d a,Vec3d b,double r,double s,int bright,int dark) {
        Vec3d axis = b.subtract(a).normalize();
        Vec3d side = Math.abs(axis.z) < .98 ? new Vec3d(axis.y,-axis.x,0).normalize() : new Vec3d(1,0,0);
        tube(a,b,side,side.crossProduct(axis).multiply(.68),r,s,bright,dark);
    }

    void tube(Vec3d a,Vec3d b,Vec3d u,Vec3d v,double r,double s,int bright,int dark) {
        Vec3d x=u.multiply(r), z=v.multiply(r), y=u.multiply(s), w=v.multiply(s);
        Vec3d a0=a.add(x), a1=a.add(z), a2=a.subtract(x), a3=a.subtract(z);
        Vec3d b0=b.add(y), b1=b.add(w), b2=b.subtract(y), b3=b.subtract(w);
        quad(a0,a1,b1,b0,dark,dark);
        quad(a1,a2,b2,b1,bright,bright);
        quad(a2,a3,b3,b2,dark,dark);
        quad(a3,a0,b0,b3,bright,bright);
        if (r>0) quad(a3,a2,a1,a0,dark,dark);
        if (s>0) quad(b0,b1,b2,b3,bright,bright);
    }

    void gem(Vec3d center,double width,double height,int light,int dark) {
        rod(center.add(0,-height,0),center,0,width,light,dark);
        rod(center,center.add(0,height,0),width,0,light,dark);
    }
}
