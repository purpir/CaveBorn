package ru.purpir.client.city;

import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.*;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.entity.EquipmentSlot;
import ru.purpir.city.CityGear;

import static ru.purpir.client.city.CityRenderer.material;

final class MinerHeadgear {
    // Material tiles in the miners' atlas, shared with the city inhabitants.
    private static final int IRON=1, STEEL=3, BRONZE=9, AMBER=10, GOLD=11, HIGHLIGHT=12,
        LENS=20, VIOLET=22, GEM=23;

    static void register() {
        ModelPart helmet=helmet(), crown=crown();
        ModelPart lens=bake(material(ModelPartBuilder.create(),LENS).cuboid(-1,-8.5f,-6.5f,2,2,.5f));
        ArmorRenderer.register((matrices,queue,stack,state,slot,light,model)->{
            if(slot!=EquipmentSlot.HEAD) return;
            boolean lamp=stack.isOf(CityGear.HELMET);
            ModelPart headgear=lamp?helmet:crown;
            model.setAngles(state);
            matrices.push();
            model.head.applyTransform(matrices);
            RenderLayer layer=RenderLayer.getArmorCutoutNoCull(CityRenderer.SKIN);
            queue.submitModelPart(headgear,matrices,layer,light,OverlayTexture.DEFAULT_UV,null,
                false,false,-1,null,state.outlineColor);
            if(lamp) queue.submitModelPart(lens,matrices,layer,LightmapTextureManager.MAX_LIGHT_COORDINATE,
                OverlayTexture.DEFAULT_UV,null,false,false,-1,null,state.outlineColor);
            if(stack.hasGlint()) queue.getBatchingQueue(1).submitModelPart(headgear,matrices,
                RenderLayer.getArmorEntityGlint(),light,OverlayTexture.DEFAULT_UV,null);
            matrices.pop();
        },CityGear.HELMET,CityGear.CROWN);
    }

    private static ModelPart bake(ModelPartBuilder boxes) {
        ModelData data=new ModelData();
        data.getRoot().addChild("headgear",boxes,ModelTransform.NONE);
        return TexturedModelData.of(data,1024,256).createModel().getChild("headgear");
    }

    // The head spans Y -8..0. Keep the brim above the eyes, with extra depth only at the back.
    private static ModelPart helmet() {
        var b=ModelPartBuilder.create();
        material(b,AMBER).cuboid(-4.75f,-8.75f,-4.75f,9.5f,2.5f,9.5f);
        material(b,GOLD).cuboid(-4,-9.5f,-4,8,1,8);
        material(b,AMBER).cuboid(-1,-10,-4,2,.5f,8);
        material(b,BRONZE).cuboid(-4.7f,-6.25f,4,9.4f,2,.7f);
        material(b,IRON).cuboid(-4.85f,-7.25f,-4.85f,9.7f,1,9.7f);
        material(b,GOLD).cuboid(-5.1f,-6.25f,-6,10.2f,.75f,11);
        for(int s:new int[]{-1,1}) {
            material(b,STEEL).cuboid(s*4.9f-.25f,-7.5f,-2,.5f,1.5f,1.5f);
            material(b,GOLD).cuboid(s*2.5f-.25f,-9.75f,-3,.5f,.25f,6);
        }
        material(b,IRON).cuboid(-1.75f,-9.25f,-5.75f,3.5f,3,1.25f);
        material(b,STEEL).cuboid(-1.5f,-9,-6.125f,3,2.75f,.375f);
        return bake(b);
    }

    private static ModelPart crown() {
        var b=ModelPartBuilder.create();
        // Hollow band with a raised point on each face and shorter corner posts.
        for(int s:new int[]{-1,1}) {
            material(b,GOLD).cuboid(-5,-8.5f,s*4.5f-.5f,10,1.25f,1)
                .cuboid(s*4.5f-.5f,-8.5f,-4,1,1.25f,8);
            material(b,AMBER).cuboid(-5.1f,-7.25f,s*4.6f-.5f,10.2f,.5f,1)
                .cuboid(s*4.6f-.5f,-7.25f,-4.1f,1,.5f,8.2f);
            material(b,GOLD).cuboid(-1.5f,-9.5f,s*4.5f-.5f,3,1,1)
                .cuboid(-.75f,-11,s*4.5f-.5f,1.5f,1.5f,1)
                .cuboid(s*4.5f-.5f,-10,-1,1,1.5f,2);
            for(int t:new int[]{-1,1}) {
                material(b,AMBER).cuboid(s*4.25f-.75f,-10,t*4.25f-.75f,1.5f,1.5f,1.5f);
                material(b,HIGHLIGHT).cuboid(s*4.25f-.75f,-10.5f,t*4.25f-.75f,1.5f,.5f,1.5f);
            }
        }
        material(b,VIOLET).cuboid(-1.25f,-9.25f,-5.5f,2.5f,2,.5f);
        material(b,GEM).cuboid(-.75f,-9,-5.75f,1.5f,1.5f,.25f);
        material(b,HIGHLIGHT).cuboid(0,-8.9f,-5.85f,.5f,.5f,.1f);
        return bake(b);
    }
}
