package ru.purpir.client.render.engineering;

import com.mojang.serialization.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.model.special.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;
import ru.purpir.component.ModComponents;
import java.util.*;

import static ru.purpir.engineering.Engineering.*;

public final class WeaponRenderer implements SpecialModelRenderer<WeaponRenderer.State> {
    record State(Item item,int module) {}
    public record Spec(boolean running) implements SpecialModelRenderer.Unbaked {
        static final MapCodec<Spec> CODEC=Codec.BOOL.optionalFieldOf("running",false).xmap(Spec::new,Spec::running);
        @Override public MapCodec<Spec> getCodec() { return CODEC; }
        @Override public SpecialModelRenderer<?> bake(BakeContext context) { return new WeaponRenderer(running); }
    }

    private static final Map<Item,WeaponParts> MODELS=new IdentityHashMap<>();
    private static final Rig[] CHIPS=new Rig[4];
    private final boolean running;
    private WeaponRenderer(boolean running) { this.running=running; }

    public static void register() {
        SpecialModelTypes.ID_MAPPER.put(Identifier.of("caveborn","mechanism"),Spec.CODEC);
        for(Item item:ITEMS) MODELS.put(item,new WeaponParts(item));
        for(int i=0;i<4;i++) {
            var b=new Rig.Builder();
            b.b(Rig.BLACK,0,0,0,2.65,2.5,1);
            b.l(new int[]{Rig.ICE,Rig.FIRE,Rig.YELLOW,Rig.LILAC}[i],0,0,.54,1.8,1.6,.38);
            CHIPS[i]=b.bake();
        }
    }

    @Override public State getData(ItemStack stack) {
        return new State(stack.getItem(),stack.getOrDefault(ModComponents.WEAPON_MODULE,-1));
    }
    @Override public void collectVertices(Set<Vector3f> vertices) {
        for(int x=0;x<=1;x++)for(int y=0;y<=1;y++)for(int z=0;z<=1;z++) vertices.add(new Vector3f(x,y,z));
    }

    @Override public void render(State state,ItemDisplayContext view,MatrixStack m,OrderedRenderCommandQueue q,
                                 int light,int overlay,boolean glint,int outline) {
        if (state==null) return;
        var item=state.item;
        var model=MODELS.get(item);
        if (model==null) return;
        var mc=MinecraftClient.getInstance();
        float t=mc.world==null ? 0 : mc.world.getTime()%3600+mc.getRenderTickCounter().getTickProgress(false);
        boolean melee=item==HAMMER || item==CHAIN;
        boolean longGun=item==RAIL || item==MINI;
        boolean fp=view.isFirstPerson(),left=view.isLeftHand();
        boolean third=view==ItemDisplayContext.THIRD_PERSON_LEFT_HAND || view==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        boolean active=running && (fp || third);
        int hand=left ? -1 : 1;
        m.push();
        m.translate(.5,.5,.5);
        boolean part=item==CORE || item==GEAR || MODULES.contains(item);
        if (part) {
            if(fp)m.translate(-hand*.11,.14,0);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(hand*(fp ? 27 : 15)));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(fp ? -18 : 0));
            float scale=fp ? .47f : .65f;
            m.scale(scale,scale,scale);
        } else if (fp) {
            float vibration=active && (item==SAW || item==MINI) ? .009f*(float)Math.sin(t*4) : 0;
            float recoil=0;
            if (!active && mc.player!=null && item!=CRYSTAL && item!=SAW && item!=MINI) {
                var held=mc.player.getMainHandStack();
                if (!held.isOf(item)) held=mc.player.getOffHandStack();
                if (held.isOf(item)) {
                    float remaining=mc.player.getItemCooldownManager().getCooldownProgress(held,
                        mc.getRenderTickCounter().getTickProgress(false));
                    recoil=(float)Math.pow(remaining,10);
                }
            }
            m.translate(hand*(melee ? -.07 : -.15),melee ? -.02 : .015+vibration,longGun ? -.07 : 0);
            m.translate(0,0,(melee || item==FIST ? -.32 : .095)*recoil);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((melee ? -68 : 7)*recoil));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(hand*(melee ? 37 : 12)));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(melee ? (active ? 9 : -24) : active ? 5 : 1));
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(hand*(melee ? -9 : -6)));
            float scale=item==HAMMER ? .46f : melee ? .54f : longGun ? .46f : item==FIST ? .74f : .52f;
            m.scale(scale,scale,scale);
        } else if (third) {
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(melee ? -15 : active ? 71 : 32));
            m.scale(.79f,.79f,.79f);
        } else {
            float k=item==CRYSTAL ? .76f : item==FIST ? .79f : melee ? .43f : longGun ? .435f : .52f;
            if (view==ItemDisplayContext.GROUND) k*=.63f;
            m.scale(k,k,k);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(melee ? -34 : item==CRYSTAL ? 0 : 25));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(18));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-65));
            if (melee) m.translate(0,-.43,0);
            else if (item!=CRYSTAL) m.translate(0,item==FIST ? 0 : -.19,item==FIST ? .14 : .51);
        }
        model.frame.draw(m,q,light,overlay,glint,outline);
        if (state.module>=0) {
            m.push();
            if(item==HAMMER) m.translate(0,.94,.71);
            else if(item==CHAIN) m.translate(0,.4,.34);
            else if(item==FIST) m.translate(0,0,.43);
            else m.translate(0,.25,longGun ? .67 : .28);
            CHIPS[state.module].draw(m,q,light,overlay,false,outline);
            m.pop();
        }
        m.translate(0,model.y/16,model.z/16);
        if(item==CORE)m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(t*2));
        if(item==MINI && active) m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(t*24));
        if(item==SAW && active) m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t*31));
        if(item==RAIL && active) m.translate(0,0,-.42*(t%8)/8);
        if(item==FIST && active) m.translate(0,0,.09);
        if(melee && active) m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t*13));
        if((fp || third) && (item==TESLA || item==GRAVITY || item==CRYSTAL)) {
            m.multiply((item==CRYSTAL ? RotationAxis.POSITIVE_Y : RotationAxis.POSITIVE_Z).rotationDegrees(t*(active ? 14 : 2)));
            if(item==CRYSTAL) m.translate(0,.04*Math.sin(t*.12),0);
        }
        if(item!=RAIL || active) model.moving.draw(m,q,light,overlay,glint,outline);
        m.pop();
    }
}
