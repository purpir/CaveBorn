package ru.purpir.factory;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.boss.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.projectile.*;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import ru.purpir.engineering.Engineering;
import java.util.UUID;

public final class WarMachine extends PathAwareEntity {
    public static final Identifier HULL = Identifier.of("caveborn","machine_hull");
    public static EntityType<WarMachine> TYPE;
    public static EntityType<RepairCrystal> CRYSTAL;
    private static final int PERIOD = 45 * 20;
    private final ServerBossBar bar;
    private BlockPos home;
    private UUID crystal;
    private int combat, nextRepair = PERIOD;
    private Vec3d charge;

    static void register() {
        var key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of("caveborn","war_machine"));
        TYPE = Registry.register(Registries.ENTITY_TYPE,key,
            EntityType.Builder.create(WarMachine::new,SpawnGroup.MISC).dimensions(3.4f,3.2f).makeFireImmune().build(key));
        FabricDefaultAttributeRegistry.register(TYPE, createMobAttributes()
            .add(EntityAttributes.MAX_HEALTH,1000).add(EntityAttributes.ARMOR,12)
            .add(EntityAttributes.KNOCKBACK_RESISTANCE,1).add(EntityAttributes.MOVEMENT_SPEED,.24));
        var crystalKey = RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of("caveborn","repair_crystal"));
        CRYSTAL = Registry.register(Registries.ENTITY_TYPE,crystalKey,
            EntityType.Builder.create(RepairCrystal::new,SpawnGroup.MISC).dimensions(1.35f,2.4f).makeFireImmune().build(crystalKey));
        FabricDefaultAttributeRegistry.register(CRYSTAL, createMobAttributes()
            .add(EntityAttributes.MAX_HEALTH,250).add(EntityAttributes.KNOCKBACK_RESISTANCE,1)
            .add(EntityAttributes.MOVEMENT_SPEED,0));
    }

    private WarMachine(EntityType<? extends WarMachine> type, World world) {
        super(type,world);
        // Only this modifier opts in to the higher health cap, including client-side book portraits.
        getAttributeInstance(EntityAttributes.MAX_HEALTH).addPersistentModifier(
            new EntityAttributeModifier(HULL,500,EntityAttributeModifier.Operation.ADD_VALUE));
        setHealth(getMaxHealth());
        setPersistent();
        bar = world.isClient() ? null : new ServerBossBar(getDisplayName(),BossBar.Color.RED,BossBar.Style.NOTCHED_10);
    }

    static boolean spawn(ServerWorld world, BlockPos home) {
        var machine = TYPE.create(world,SpawnReason.STRUCTURE);
        if (machine == null) return false;
        machine.home = home.toImmutable();
        machine.refreshPositionAfterTeleport(home.toBottomCenterPos());
        if (!world.isSpaceEmpty(machine,machine.getBoundingBox()) || !world.spawnEntity(machine)) return false;
        machine.playSound(SoundEvents.ENTITY_IRON_GOLEM_REPAIR,3,.5f);
        return true;
    }

    @Override protected void writeCustomData(WriteView v) {
        super.writeCustomData(v);
        if (home!=null) v.putLong("Arena",home.asLong());
        if (crystal!=null) v.put("Repair",Uuids.CODEC,crystal);
        v.putInt("NextRepair",nextRepair);
    }
    @Override protected void readCustomData(ReadView v) {
        super.readCustomData(v);
        // A newly summoned entity may not have been positioned yet.
        home = v.getOptionalLong("Arena").map(BlockPos::fromLong).orElse(null);
        crystal = v.read("Repair",Uuids.CODEC).orElse(null);
        nextRepair = v.getInt("NextRepair",PERIOD);
    }
    @Override public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        if (bar!=null) bar.addPlayer(player);
    }
    @Override public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        if (bar!=null) bar.removePlayer(player);
    }

    private boolean inside(BlockPos p) {
        return Math.abs(p.getX()-home.getX())<=13 && Math.abs(p.getZ()-home.getZ())<=13
            && p.getY()>=home.getY() && p.getY()<home.getY()+8;
    }

    @Override protected void mobTick(ServerWorld w) {
        super.mobTick(w);
        if (home==null) home = getBlockPos();
        if (!inside(getBlockPos())) refreshPositionAfterTeleport(home.toBottomCenterPos());
        bar.setPercent(getHealth()/getMaxHealth());
        ServerPlayerEntity target = null;
        for (var p : w.getPlayers()) {
            if (!p.isAlive() || p.isCreative() || p.isSpectator() || !inside(p.getBlockPos())) continue;
            if (target==null || squaredDistanceTo(p)<squaredDistanceTo(target)) target=p;
        }
        if (w.getDifficulty()==Difficulty.PEACEFUL) target=null;
        bar.setVisible(target!=null);
        if (target==null) {
            combat=0;
            charge=null;
            setVelocity(0,getVelocity().y,0);
            return;
        }
        repairTick(w);
        Vec3d aim = target.getEntityPos().subtract(getEntityPos()).multiply(1,0,1).normalize();
        int t = combat%140;
        if (t==86) {
            charge=aim;
            playSound(SoundEvents.ENTITY_RAVAGER_ROAR,2,.75f);
        }
        boolean warning = charge!=null && t>=86 && t<110;
        boolean ramming = charge!=null && t>=110 && t<129;
        Vec3d dir = warning || ramming ? charge : aim;
        float heading = (float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
        setYaw(heading);
        setBodyYaw(heading);
        setHeadYaw(heading);
        if (warning && t%3==0) for (int i=2;i<=16;i++) {
            var point = getEntityPos().add(dir.multiply(i));
            if (!inside(BlockPos.ofFloored(point))) break;
            w.spawnParticles(ParticleTypes.FLAME,point.x,point.y+.2,point.z,2,.2,.04,.2,0);
        }
        if (t==25 || t==37 || t==49) fire(w,target);
        Vec3d drive = dir.multiply(warning ? 0 : ramming ? .82 : .21);
        if (w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING) && !warning)
            clearPath(w,dir.multiply(ramming ? 1 : .45));
        setVelocity(drive.x,getVelocity().y,drive.z);
        if (ramming || combat%10==0) for (var p : w.getPlayers()) {
            if (p.isCreative() || p.isSpectator() || !inside(p.getBlockPos()) ||
                !getBoundingBox().expand(.95,.1,.95).intersects(p.getBoundingBox())) continue;
            if (p.damage(w,getDamageSources().mobAttack(this),ramming ? 25 : 12)) {
                playSound(SoundEvents.BLOCK_GRINDSTONE_USE,1,1.4f);
                w.spawnParticles(ParticleTypes.CRIT,p.getX(),p.getY()+1,p.getZ(),16,.4,.4,.4,.1);
                if (ramming) p.takeKnockback(1.8,-dir.x,-dir.z);
            }
        }
    }

    private void fire(ServerWorld w, ServerPlayerEntity target) {
        var bolt = new ArrowEntity(w,this,new ItemStack(Items.ARROW),null);
        bolt.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        var line = target.getEyePos().subtract(bolt.getEntityPos());
        bolt.setVelocity(line.x,line.y+line.horizontalLength()*.035,line.z,2.6f,1);
        bolt.setDamage(5);
        w.spawnEntity(bolt);
        playSound(SoundEvents.ITEM_CROSSBOW_SHOOT,2,.6f);
    }

    private void clearPath(ServerWorld w, Vec3d offset) {
        for (var p : BlockPos.iterate(getBoundingBox().offset(offset))) {
            if (!inside(p) || p.getX()==home.getX() && p.getZ()>=home.getZ()+9 && p.getZ()<=home.getZ()+10) continue;
            var state = w.getBlockState(p);
            if (state.isAir() || state.hasBlockEntity() || state.isOf(Blocks.LADDER)) continue;
            float hardness = state.getHardness(w,p);
            if (hardness>=0 && hardness<=50 && !state.getCollisionShape(w,p).isEmpty()) w.breakBlock(p,false,this);
        }
    }

    void repairTick(ServerWorld w) {
        combat++;
        if (crystal!=null && w.getEntity(crystal) instanceof RepairCrystal node && node.isAlive() && node.belongsTo(this)) {
            if (combat%20==0) heal(8);
            if (combat%4==0) {
                var from = node.getEntityPos().add(0,1.5,0);
                var delta = getEntityPos().add(0,1.6,0).subtract(from);
                for (int i=0;i<20;i++) {
                    var p = from.add(delta.multiply(i/20.0));
                    w.spawnParticles(ParticleTypes.WAX_OFF,p.x,p.y,p.z,1,.04,.04,.04,0);
                }
            }
        }
        if (--nextRepair>0) return;
        nextRepair=PERIOD;
        if (crystal!=null && w.getEntity(crystal) instanceof RepairCrystal active && active.isAlive()) return;
        int first = random.nextInt(4);
        for (int i=0;i<4;i++) {
            int pad = (first+i)%4;
            BlockPos pos = home.add((pad&1)==0 ? -10 : 10,0,pad<2 ? -7 : 7);
            var node = CRYSTAL.create(w,SpawnReason.MOB_SUMMONED);
            if (node==null) return;
            node.bind(this,pos);
            if (!w.isSpaceEmpty(node,node.getBoundingBox()) || !w.spawnEntity(node)) continue;
            crystal=node.getUuid();
            node.playSound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,3,.7f);
            return;
        }
        nextRepair=20;
    }

    boolean linked(RepairCrystal node) { return node.getUuid().equals(crystal); }

    void feedback(RepairCrystal node, DamageSource source) {
        if (!linked(node) || !isAlive()) return;
        crystal=null;
        // Fixed feedback bypasses armor and the invulnerability window from the last hit.
        setHealth(getHealth()-50);
        playSound(SoundEvents.ENTITY_IRON_GOLEM_DAMAGE,2,.6f);
        if (getHealth()<=0) onDeath(source);
    }

    @Override public void onDeath(DamageSource source) {
        if (deathTime==0 && getEntityWorld() instanceof ServerWorld w) {
            bar.clearPlayers();
            if (crystal!=null && w.getEntity(crystal) instanceof RepairCrystal node) node.discard();
            if (w.getGameRules().getBoolean(GameRules.DO_MOB_LOOT)) {
                for (var reward : Engineering.rewards(getRandom())) dropStack(w, reward);
            }
        }
        super.onDeath(source);
    }
}
