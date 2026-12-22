package ru.purpir.client.city;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.*;
import net.minecraft.client.render.entity.*;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.util.Identifier;
import ru.purpir.factory.WarMachine;

public final class MachineRenderer<T extends PathAwareEntity>
        extends MobEntityRenderer<T,LivingEntityRenderState,MachineRenderer.Rig> {
    public static void register() {
        EntityRendererRegistry.register(WarMachine.TYPE,ctx -> new MachineRenderer<>(ctx,false));
        EntityRendererRegistry.register(WarMachine.CRYSTAL,ctx -> new MachineRenderer<>(ctx,true));
    }

    private MachineRenderer(EntityRendererFactory.Context ctx, boolean crystal) {
        super(ctx,new Rig(crystal),crystal ? .6f : 1.65f);
    }

    @Override public LivingEntityRenderState createRenderState() { return new LivingEntityRenderState(); }
    @Override public Identifier getTexture(LivingEntityRenderState state) { return CityRenderer.SKIN; }

    static class Rig extends EntityModel<LivingEntityRenderState> {
        private final boolean crystal;
        Rig(boolean crystal) {
            super(bake(crystal));
            this.crystal = crystal;
        }

        private static void box(ModelPartBuilder b,int color,float x,float y,float z,float w,float h,float d) {
            CityRenderer.material(b,color).cuboid(x,y,z,w,h,d);
        }

        private static ModelPart bake(boolean crystal) {
            var data = new ModelData();
            var root = data.getRoot();
            var base = ModelPartBuilder.create();
            if (crystal) {
                box(base,1,-11,19,-11,22,5,22);
                box(base,17,-9,16,-9,18,3,18);
                box(base,20,-7,15,-7,14,1,14);
                for (int x : new int[]{-1,1}) for (int z : new int[]{-1,1}) {
                    box(base,3,x*8-2,7,z*8-2,4,13,4);
                    box(base,11,x*8-2,6,z*8-2,4,3,4);
                }
                var core = ModelPartBuilder.create();
                for (int i=-3;i<=3;i++) {
                    int r=7-2*Math.abs(i);
                    box(core,19,-r,3*i-1.5f,-r,r*2,3,r*2);
                    box(core,20,-r-.1f,3*i-1.5f,-r-.1f,2,3,2);
                }
                root.addChild("core",core,ModelTransform.origin(0,0,0));
            } else {
                // Tracked chassis, slotted exhausts and paired cutting wheels.
                box(base,2,-17,0,-18,34,19,37);
                box(base,9,-20,-5,-19,40,9,38);
                box(base,1,-17,-8,-16,34,4,32);
                for (int s : new int[]{-1,1}) {
                    int x=s*20;
                    box(base,0,x-6,7,-20,12,16,40);
                    box(base,2,x-7,10,-18,14,10,36);
                    for (int z=-18;z<=18;z+=6) {
                        box(base,3,x-6,5,z-2,12,3,4);
                        box(base,3,x-6,21,z-2,12,3,4);
                        box(base,9,x+s*7-1,13,z-2,2,5,4);
                    }
                    box(base,10,x-7,0,-22,14,5,44);
                    box(base,1,x-5,8,-22,10,5,3);
                    box(base,11,x-4,9,-23,8,2,1);
                    box(base,2,s*16-3,-20,10,6,20,6);
                    box(base,1,s*16-4,-22,9,8,4,8);
                    box(base,3,s*16-2,-23,11,4,1,4);
                    var saw = ModelPartBuilder.create();
                    box(saw,4,-2,-9,-9,4,18,18);
                    box(saw,2,-3,-5,-5,6,10,10);
                    box(saw,11,-4,-2,-2,8,4,4);
                    for (int sign : new int[]{-1,1}) for (int j=-6;j<=6;j+=6) {
                        box(saw,5,-1.5f,sign*10-2,j-1.5f,3,4,3);
                        box(saw,5,-1.5f,j-1.5f,sign*10-2,3,3,4);
                    }
                    root.addChild("saw"+s,saw,ModelTransform.origin(s*10,10,-22));
                }
                var tower = ModelPartBuilder.create();
                box(tower,3,-14,-13,-12,28,14,24);
                box(tower,9,-15,-15,-13,30,4,26);
                box(tower,1,-13,-10,-13,26,6,2);
                box(tower,14,-10,-9,-14,20,4,1);
                box(tower,12,-3,-9,-15,6,4,1);
                box(tower,2,-5,-5,-27,10,8,17);
                box(tower,10,-6,-6,-30,12,10,5);
                box(tower,0,-4,-4,-31,8,6,2);
                box(tower,14,-3,-17,-3,6,2,6);
                root.addChild("tower",tower,ModelTransform.origin(0,-8,0));
            }
            root.addChild("base",base,ModelTransform.NONE);
            return TexturedModelData.of(data,1024,256).createModel();
        }

        @Override public void setAngles(LivingEntityRenderState pose) {
            super.setAngles(pose);
            if (crystal) {
                var core = getRootPart().getChild("core");
                core.yaw = pose.age*.045f;
                core.originY = (float)Math.sin(pose.age*.1f)*1.5f;
            } else {
                getRootPart().getChild("tower").yaw = pose.relativeHeadYaw*.0174533f;
                getRootPart().getChild("saw1").pitch = pose.age*.43f;
                getRootPart().getChild("saw-1").pitch = pose.age*.43f;
            }
        }
    }
}
