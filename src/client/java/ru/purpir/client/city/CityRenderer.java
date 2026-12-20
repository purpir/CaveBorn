package ru.purpir.client.city;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.*;
import net.minecraft.client.render.entity.*;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ru.purpir.city.CitizenKind;
import ru.purpir.city.CityMob;
import ru.purpir.entity.ModEntities;
import ru.purpir.entity.SolarPhantom;
import net.minecraft.client.render.RenderLayer;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class CityRenderer extends MobEntityRenderer<CityMob, CityRenderer.Pose, CityRenderer.Rig> {
    static final Identifier SKIN = Identifier.of("caveborn","textures/entity/miners_city.png");
    static ModelPartBuilder material(ModelPartBuilder builder,int index) {
        return builder.uv((index%8)*128+1,(index/8)*64+1);
    }
    private record Joint(float[] pivot, float[][] boxes) {}
    private static class Library extends HashMap<String, Map<String,Joint>> {}
    private final float scale;

    public static void register() {
        MinerHeadgear.register();
        Library library;
        try (var file = new InputStreamReader(Objects.requireNonNull(CityRenderer.class.getResourceAsStream(
                "/assets/caveborn/miners_city.json")), StandardCharsets.UTF_8)) {
            library = new Gson().fromJson(file, Library.class);
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Cannot read city models", ex);
        }
        EntityRendererRegistry.register(ModEntities.SOLAR_MINER,
            ctx -> new PhantomRenderer(ctx, library.get("lost_miner"), 0xbfffd750));
        EntityRendererRegistry.register(ModEntities.SOLAR_DOUBLE, DoubleRenderer::new);
        for (CitizenKind kind : CitizenKind.values()) {
            Map<String, Joint> joints = Objects.requireNonNull(library.get(kind.id), kind.id);
            EntityRendererRegistry.register(kind.type, ctx -> new CityRenderer(ctx, kind, joints));
        }
    }

    private static final class PhantomRenderer extends MobEntityRenderer<SolarPhantom, Pose, Rig> {
        private final int tint;
        PhantomRenderer(EntityRendererFactory.Context ctx, Map<String,Joint> joints, int tint) {
            super(ctx, new Rig(joints), .2f);
            this.tint = tint;
        }
        @Override public Pose createRenderState() { return new Pose(); }
        @Override public Identifier getTexture(Pose pose) { return SKIN; }
        @Override protected int getMixColor(Pose pose) { return tint; }
        @Override protected RenderLayer getRenderLayer(Pose pose, boolean visible, boolean translucent, boolean outline) {
            return RenderLayer.getEntityTranslucent(SKIN);
        }
        @Override public void updateRenderState(SolarPhantom mob, Pose pose, float delta) {
            super.updateRenderState(mob, pose, delta);
            pose.swing = mob.getHandSwingProgress(delta);
        }
    }

    private CityRenderer(EntityRendererFactory.Context ctx, CitizenKind kind, Map<String,Joint> joints) {
        super(ctx, new Rig(joints), kind.width * .62f);
        this.scale=kind.scale;
    }

    @Override public Pose createRenderState() { return new Pose(); }
    @Override public Identifier getTexture(Pose state) { return SKIN; }
    @Override protected void scale(Pose pose, MatrixStack matrices) { matrices.scale(scale,scale,scale); }

    @Override public void updateRenderState(CityMob mob, Pose pose, float delta) {
        super.updateRenderState(mob,pose,delta);
        pose.swing = mob.getHandSwingProgress(delta);
        pose.enraged = mob.kind == CitizenKind.MINER_KING && mob.kingPhase() == 3;
    }

    static final class Pose extends LivingEntityRenderState {
        float swing;
        boolean enraged;
    }

    static final class Rig extends EntityModel<Pose> {
        final Map<String,ModelPart> joints = new LinkedHashMap<>();
        Rig(Map<String,Joint> source) {
            super(bake(source));
            source.keySet().forEach(name -> joints.put(name,getRootPart().getChild(name)));
        }
        private static ModelPart bake(Map<String,Joint> source) {
            ModelData data = new ModelData();
            source.forEach((name,part) -> {
                var b = ModelPartBuilder.create();
                for (float[] box : part.boxes) {
                    int mat=(int) box[6];
                    material(b,mat).cuboid(box[0],box[1],box[2],box[3],box[4],box[5]);
                }
                float[] p=part.pivot;
                data.getRoot().addChild(name,b,ModelTransform.origin(p[0],p[1],p[2]));
            });
            return TexturedModelData.of(data,1024,256).createModel();
        }
        @Override public void setAngles(Pose s) {
            super.setAngles(s);
            float step = s.limbSwingAnimationProgress * .68f;
            float walk = MathHelper.cos(step) * Math.min(s.limbSwingAmplitude,1);
            float hit = MathHelper.sin(s.swing * MathHelper.PI);
            boolean worm = joints.containsKey("ring0");
            joints.forEach((name,p) -> {
                switch (name) {
                    case "head" -> {
                        if (worm) p.roll = s.age * .34f;
                        else {
                            p.yaw = s.relativeHeadYaw * MathHelper.RADIANS_PER_DEGREE;
                            p.pitch = s.pitch * MathHelper.RADIANS_PER_DEGREE;
                        }
                    }
                    case "arm_l" -> p.pitch = -walk - (s.enraged ? 1 : .12f) + .05f*MathHelper.sin(s.age*.09f);
                    case "arm_r" -> p.pitch = walk - 2.2f*hit - (s.enraged ? 1 : .12f);
                    case "leg_l" -> p.pitch = walk;
                    case "leg_r" -> p.pitch = -walk;
                    default -> {
                        if (name.startsWith("ring")) {
                            int i=name.charAt(4)-'0';
                            p.originY += 1.4f*MathHelper.sin(s.age*.23f-i);
                            p.yaw=.13f*MathHelper.cos(s.age*.23f-i);
                        } else if (name.startsWith("foot")) {
                            int i=name.charAt(4)-'0';
                            float phase = step + ((i + i/2)%2)*MathHelper.PI;
                            p.yaw=(i%2==0?1:-1)*MathHelper.sin(phase)*s.limbSwingAmplitude*.6f;
                            p.originY-=Math.max(0,MathHelper.cos(phase))*s.limbSwingAmplitude*3;
                        }
                    }
                }
            });
        }
    }
}
