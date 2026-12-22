package ru.purpir.factory;

import net.minecraft.entity.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.*;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import java.util.UUID;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.*;
import net.minecraft.item.ItemStack;
import ru.purpir.engineering.Engineering;

public final class RepairCrystal extends PathAwareEntity {
    private UUID owner;
    private UUID playerOwner;
    private int missingTicks;

    RepairCrystal(EntityType<? extends RepairCrystal> type, World world) {
        super(type,world);
        setPersistent();
        setNoGravity(true);
    }

    void bind(WarMachine machine, BlockPos pos) {
        owner = machine.getUuid();
        refreshPositionAfterTeleport(pos.toBottomCenterPos());
    }
    boolean belongsTo(WarMachine machine) { return machine.getUuid().equals(owner); }

    public boolean isPersonal() { return playerOwner!=null; }
    public void place(PlayerEntity player, BlockPos pos) {
        playerOwner=player.getUuid();
        refreshPositionAfterTeleport(pos.toBottomCenterPos());
    }

    @Override protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (!player.getUuid().equals(playerOwner) || !player.getStackInHand(hand).isEmpty() || !isAlive())
            return super.interactMob(player,hand);
        if (!getEntityWorld().isClient()) {
            discard();
            if (!player.isCreative()) player.getInventory().offerOrDrop(new ItemStack(Engineering.CRYSTAL));
        }
        return ActionResult.SUCCESS;
    }

    @Override public boolean isPushable() { return false; }
    @Override public void move(MovementType type, Vec3d motion) { setVelocity(Vec3d.ZERO); }

    @Override protected void mobTick(ServerWorld w) {
        if (playerOwner!=null && age%20==0 && w.getPlayerByUuid(playerOwner) instanceof PlayerEntity player
                && player.isAlive() && !player.isSpectator() && squaredDistanceTo(player)<=64 && player.getHealth()<player.getMaxHealth()) {
            player.heal(2);
            ru.purpir.engineering.MechanismFx.send(w,ru.purpir.engineering.MechanismFx.Kind.HEAL,
                getEntityPos().add(0,1.35,0),player.getEntityPos().add(0,.7,0));
        }
        if (owner==null) return;
        if (w.getEntity(owner) instanceof WarMachine machine) {
            missingTicks=0;
            if (!machine.isAlive() || !machine.linked(this)) discard();
        } else if (++missingTicks>200) discard();
    }

    @Override protected void writeCustomData(WriteView v) {
        super.writeCustomData(v);
        if (owner!=null) v.put("Machine",Uuids.CODEC,owner);
        if (playerOwner!=null) v.put("PlayerOwner",Uuids.CODEC,playerOwner);
    }
    @Override protected void readCustomData(ReadView v) {
        super.readCustomData(v);
        owner=v.read("Machine",Uuids.CODEC).orElse(null);
        playerOwner=v.read("PlayerOwner",Uuids.CODEC).orElse(null);
    }
    @Override public void onDeath(DamageSource source) {
        if (owner!=null && getEntityWorld() instanceof ServerWorld w && w.getEntity(owner) instanceof WarMachine machine)
            machine.feedback(this,source);
        super.onDeath(source);
    }
}
