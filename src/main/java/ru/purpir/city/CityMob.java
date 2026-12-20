package ru.purpir.city;

import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.*;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.*;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import ru.purpir.item.ModItems;
import ru.purpir.event.BloodMoon;
import static ru.purpir.city.CitizenKind.*;

public final class CityMob extends PathAwareEntity {
    public final CitizenKind kind;
    BlockPos home;
    // All mobs have an AI home, but only city encounters participate in progression.
    boolean citySpawn;
    private final ServerBossBar bar;
    private int charm, combat, phase;
    private BlockPos impact;

    public CityMob(EntityType<? extends CityMob> type,World world,CitizenKind kind) {
        super(type,world);
        this.kind=kind;
        bar=kind.boss() && !world.isClient()?new ServerBossBar(getDisplayName(),
            kind==MINER_KING?BossBar.Color.PURPLE:BossBar.Color.YELLOW,BossBar.Style.NOTCHED_10):null;
        goalSelector.add(0,new SwimGoal(this));
        if(!kind.friendly()) {
            goalSelector.add(2,new MeleeAttackGoal(this,1.05,true));
            targetSelector.add(1,new ActiveTargetGoal<>(this,PlayerEntity.class,true,
                (e,w)->charm==0 && w.getDifficulty()!=Difficulty.PEACEFUL && !afraid(w)));
            if(kind==RUST_AUTOMATON) targetSelector.add(2,new ActiveTargetGoal<>(this,CityMob.class,true,
                (e,w)->charm>0 && e instanceof CityMob m && !m.kind.friendly() && m.charm==0));
        }
        goalSelector.add(5,new WanderAroundFarGoal(this,.75));
        goalSelector.add(6,new LookAtEntityGoal(this,PlayerEntity.class,9));
        goalSelector.add(7,new LookAroundGoal(this));
    }

    private boolean afraid(ServerWorld world) {
        return kind==CAVE_STALKER && world.getLightLevel(getBlockPos())>=10;
    }

    @Override public boolean isClimbing() {
        return kind==GEAR_SPIDER && horizontalCollision || super.isClimbing();
    }

    @Override protected void writeCustomData(WriteView view) {
        super.writeCustomData(view);
        if(home!=null) view.putLong("CityHome",home.asLong());
        view.putBoolean("CitySpawn",citySpawn);
        view.putInt("Charm",charm);
    }
    @Override protected void readCustomData(ReadView view) {
        super.readCustomData(view);
        var savedHome=view.getOptionalLong("CityHome");
        // Mobs from pre-egg saves only stored CityHome.
        citySpawn=view.getBoolean("CitySpawn",savedHome.isPresent());
        home=BlockPos.fromLong(savedHome.orElse(getBlockPos().asLong()));
        charm=view.getInt("Charm",0);
        setInvisible(false);
    }
    @Override public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        if(bar!=null) bar.addPlayer(player);
    }
    @Override public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        if(bar!=null) bar.removePlayer(player);
    }
    @Override protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        if(home==null) home=getBlockPos();
        if(bar!=null) {
            bar.setPercent(MathHelper.clamp(getHealth()/getMaxHealth(),0,1));
            bar.setVisible(getTarget()!=null);
        }
        if(!kind.friendly() && world.getDifficulty()==Difficulty.PEACEFUL) {
            setTarget(null);
            getNavigation().stop();
            return;
        }
        if(charm>0) {
            if(--charm==0) setTarget(null);
            else if(age%10==0) world.spawnParticles(ParticleTypes.HAPPY_VILLAGER,getX(),getBodyY(.8),getZ(),2,.4,.3,.4,0);
        }
        if(!home.isWithinDistance(getBlockPos(),kind.boss()?16:28)) {
            setTarget(null);
            refreshPositionAfterTeleport(home.toBottomCenterPos());
            getNavigation().stop();
        }
        LivingEntity victim=getTarget();
        if(kind==CAVE_STALKER) {
            setInvisible(world.getLightLevel(getBlockPos())<=4 && (victim==null || distanceTo(victim)>3));
            if(afraid(world)) {
                if(victim!=null) {
                    Vec3d away=getEntityPos().subtract(victim.getEntityPos()).normalize().multiply(7);
                    getNavigation().startMovingTo(getX()+away.x,getY(),getZ()+away.z,1.3);
                }
                setTarget(null);
                return;
            }
        }
        if(victim==null || !victim.isAlive()) {
            combat=0;
            impact=null;
            if(kind==DEEP_BORER) setInvisible(false);
            return;
        }
        combat++;
        boolean grief=world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING);
        switch(kind) {
            case LOST_MINER -> {
                if(grief && combat%35==0 && horizontalCollision)
                    chip(world,getBlockPos().offset(getHorizontalFacing()).up());
            }
            case POWDER_MINER -> {
                if(combat%90==15 && distanceTo(victim)>4 && distanceTo(victim)<15 && canSee(victim)) {
                    if(grief) {
                        TntEntity charge=new TntEntity(world,getX(),getEyeY(),getZ(),this);
                        charge.setFuse(44);
                        charge.setVelocity(victim.getEntityPos().subtract(getEntityPos()).multiply(.068).add(0,.22,0));
                        world.spawnEntity(charge);
                    } else blast(world,victim.getBlockPos(),3,5);
                }
            }
            case WAREHOUSE_WARDEN -> {
                if(combat%200==40) call(world,RUST_AUTOMATON,2);
                if(combat%90==70) warn(world,getBlockPos(),6);
                if(combat%90==0) blast(world,getBlockPos(),6,10);
            }
            case MAD_ENGINEER -> {
                if(combat%160==10) call(world,GEAR_SPIDER,3);
                if(combat%20==0) for(int x:new int[]{-5,5}) {
                    BlockPos cell=home.add(x,0,-2);
                    if(world.getBlockState(cell).isOf(Blocks.REDSTONE_LAMP)) {
                        heal(3);
                        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK,cell.getX()+.5,cell.getY()+1,cell.getZ()+.5,9,.35,.4,.35,.04);
                    }
                }
                if(combat%70==48) {
                    impact=victim.getBlockPos();
                    warn(world,impact,3);
                }
                if(combat%70==0 && impact!=null) {
                    blast(world,impact,3,11);
                    for(int x:new int[]{-3,3}) for(int z:new int[]{-3,3}) blast(world,home.add(x,0,z+2),2,7);
                }
            }
            case DEEP_BORER -> {
                if(combat%110==80) {
                    impact=victim.getBlockPos();
                    setInvisible(true);
                    warn(world,impact,4);
                }
                if(isInvisible()) {
                    getNavigation().stop();
                    world.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,getX(),getY(),getZ(),2,.7,.1,.7,.015);
                    if(combat%110==0 && impact!=null) {
                        setInvisible(false);
                        if(home.isWithinDistance(impact,13)) {
                            if(grief) collapse(world,impact);
                            if(world.isSpaceEmpty(this,getBoundingBox().offset(impact.toBottomCenterPos().subtract(getEntityPos()))))
                                refreshPositionAfterTeleport(impact.toBottomCenterPos());
                            blast(world,impact,5,16);
                        }
                    }
                }
            }
            case MINER_KING -> king(world,victim,grief);
            default -> {}
        }
    }

    public int kingPhase() {
        float hp = BloodMoon.boosted(this) ? getHealth() / BloodMoon.HEALTH_MULTIPLIER : getHealth();
        return hp > 666 ? 1 : hp > 333 ? 2 : 3;
    }

    private void king(ServerWorld world,LivingEntity victim,boolean grief) {
        int next=kingPhase();
        if(next!=phase) {
            phase=next;
            getAttributeInstance(EntityAttributes.MOVEMENT_SPEED).setBaseValue(phase==1?.24:.34);
            getAttributeInstance(EntityAttributes.ARMOR).setBaseValue(phase==1?5:16);
            bar.setName(getDisplayName().copy().append("  "+new String[]{"","I","II","III"}[phase]));
            playSound(SoundEvents.BLOCK_ANVIL_LAND,1,.6f);
        }
        if(combat%210==35) call(world,LOST_MINER,3);
        if(combat%85==55) {
            impact=victim.getBlockPos();
            warn(world,impact,4);
            world.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.FALLING_DUST,Blocks.DEEPSLATE.getDefaultState()),impact.getX(),impact.getY()+5,impact.getZ(),40,2,.6,2,.01);
        }
        if(combat%85==0 && impact!=null) {
            if(phase>=2 && grief) collapse(world,impact);
            blast(world,impact,4,phase==1?11:16);
        }
        if(phase==3 && combat%100<40 && combat%4==0) {
            world.spawnParticles(ParticleTypes.REVERSE_PORTAL,getX(),getY()+2,getZ(),80,4,2,4,.12);
            for(ServerPlayerEntity p:world.getPlayers()) if(valid(p) && distanceTo(p)<14) {
                p.addVelocity(getEntityPos().subtract(p.getEntityPos()).normalize().multiply(.47).add(0,.12,0));
                p.velocityModified=true;
            }
        }
    }

    private boolean valid(PlayerEntity p) { return !p.isCreative() && !p.isSpectator() && p.isAlive(); }
    private void call(ServerWorld world,CitizenKind ally,int count) {
        if(world.getEntitiesByClass(CityMob.class,getBoundingBox().expand(20),m->m.kind==ally).size()>=count) return;
        for(int i=0;i<count;i++) {
            BlockPos pos=home.add(i*3-3,0,3);
            if(world.isAir(pos) && world.isAir(pos.up())) ally.spawn(world,pos,citySpawn);
        }
    }
    private void warn(ServerWorld world,BlockPos center,int r) {
        playSound(SoundEvents.BLOCK_ANVIL_PLACE,.7f,.6f);
        for(double a=0;a<6.28;a+=.12)
            world.spawnParticles(ParticleTypes.FLAME,center.getX()+.5+Math.cos(a)*r,center.getY()+.25,
                center.getZ()+.5+Math.sin(a)*r,2,.04,.05,.04,.01);
    }
    private void blast(ServerWorld world,BlockPos center,int radius,int damage) {
        world.spawnParticles(ParticleTypes.EXPLOSION,center.getX()+.5,center.getY()+1,center.getZ()+.5,7,1,.25,1,.05);
        playSound(SoundEvents.ENTITY_GENERIC_EXPLODE.value(),1,.8f);
        for(ServerPlayerEntity p:world.getPlayers()) if(valid(p) && center.isWithinDistance(p.getBlockPos(),radius)) {
            p.damage(world,getDamageSources().mobAttack(this),damage);
            p.addVelocity(p.getEntityPos().subtract(center.toBottomCenterPos()).normalize().multiply(.8).add(0,.46,0));
            p.velocityModified=true;
        }
    }
    private void collapse(ServerWorld world,BlockPos center) {
        for(int i=0;i<18;i++) chip(world,center.add(random.nextInt(7)-3,random.nextInt(5)-1,random.nextInt(7)-3));
    }
    private void chip(ServerWorld world,BlockPos pos) {
        var s=world.getBlockState(pos);
        if(s.isOf(Blocks.DEEPSLATE_BRICKS) || s.isOf(Blocks.TUFF) || s.isOf(Blocks.DARK_OAK_PLANKS)
            || s.isOf(Blocks.POLISHED_BASALT) || s.isOf(Blocks.COBBLED_DEEPSLATE) || s.isOf(Blocks.DEEPSLATE))
            world.breakBlock(pos,false,this);
    }
    @Override public void onDeath(DamageSource source) {
        if(deathTime==0 && getEntityWorld() instanceof ServerWorld world) {
            if(kind==BLIGHTED_MINER) {
                var cloud=new AreaEffectCloudEntity(world,getX(),getY(),getZ());
                cloud.setRadius(3.5f);
                cloud.setDuration(140);
                cloud.addEffect(new StatusEffectInstance(StatusEffects.POISON,100,1));
                world.spawnEntity(cloud);
            }
            if(kind.boss()) CityEvents.killed(world,this);
            else if(!kind.friendly()) dropStack(world,new ItemStack(kind==RUST_AUTOMATON || kind==GEAR_SPIDER?
                Items.COPPER_INGOT:Items.IRON_NUGGET,1+random.nextInt(3)));
        }
        super.onDeath(source);
    }

    @Override protected ActionResult interactMob(PlayerEntity user,Hand hand) {
        if(kind==RUST_AUTOMATON && user.getEquippedStack(EquipmentSlot.HEAD).isOf(CityGear.CROWN)) {
            if(!user.getEntityWorld().isClient()) {
                setTarget(null);
                charm=20*45;
                user.sendMessage(Text.translatable("city.caveborn.charm"),true);
            }
            return ActionResult.SUCCESS;
        }
        if(!kind.friendly()) return ActionResult.PASS;
        if(!user.getEntityWorld().isClient()) switch(kind) {
            case MINER_RESIDENT -> trade(user,hand,Items.COAL,12,ModItems.BRONZE_INGOT,3);
            case CITY_TRADER -> trade(user,hand,Items.EMERALD,6,CityGear.PACK,1);
            case CITY_SMITH -> trade(user,hand,ModItems.BRONZE_INGOT,6,CityGear.PICK,1);
            case CITY_ENGINEER -> trade(user,hand,ModItems.VACUUMITE_INGOT,2,CityGear.HELMET,1);
            default -> {}
        }
        return ActionResult.SUCCESS;
    }
    private void trade(PlayerEntity p,Hand hand,Item input,int price,Item output,int count) {
        ItemStack held=p.getStackInHand(hand);
        if(held.isOf(input) && held.getCount()>=price) {
            held.decrementUnlessCreative(price,p);
            p.giveOrDropStack(new ItemStack(output,count));
            playSound(SoundEvents.ENTITY_VILLAGER_YES,1,1);
        } else p.sendMessage(Text.translatable("city.caveborn.trade",price,input.getName(),count,output.getName()),true);
    }
}
