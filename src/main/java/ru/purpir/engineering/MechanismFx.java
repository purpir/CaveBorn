package ru.purpir.engineering;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.*;
import net.minecraft.util.math.Vec3d;

/** A shot is resolved by the server. Clients only build the geometry between the resolved points. */
public record MechanismFx(int effect,Vec3d start,Vec3d end) implements CustomPayload {
    public enum Kind { CHARGE, RAIL, ARC, HOLD, THROW, LINK, PUNCH, ROUND, VENT, SAW, SLAM, HEAL }
    public static final Id<MechanismFx> ID=new Id<>(Identifier.of("caveborn","mechanism_fx"));
    public static final PacketCodec<RegistryByteBuf,MechanismFx> CODEC=PacketCodec.tuple(
        PacketCodecs.VAR_INT,MechanismFx::effect,Vec3d.PACKET_CODEC,MechanismFx::start,
        Vec3d.PACKET_CODEC,MechanismFx::end,MechanismFx::new);
    @Override public Id<MechanismFx> getId() { return ID; }

    public static Vec3d muzzle(ServerPlayerEntity p) {
        var aim=p.getRotationVector();
        int hand=(p.getMainArm()==Arm.RIGHT ? 1 : -1)*(p.getActiveHand()==Hand.OFF_HAND ? -1 : 1);
        var side=Vec3d.fromPolar(0,p.getYaw()+90).multiply(hand);
        var down=side.crossProduct(aim).multiply(-hand);
        return p.getEyePos().add(aim.multiply(1.05)).add(side.multiply(.32)).add(down.multiply(.24));
    }
    public static void send(ServerWorld world,Kind kind,Vec3d a,Vec3d b) {
        var packet=new MechanismFx(kind.ordinal(),a,b);
        for(var viewer:world.getPlayers()) {
            if ((viewer.squaredDistanceTo(a)<80*80 || viewer.squaredDistanceTo(b)<80*80)
                    && ServerPlayNetworking.canSend(viewer,ID)) ServerPlayNetworking.send(viewer,packet);
        }
    }
}
