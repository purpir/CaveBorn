package ru.purpir.city;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.*;
import net.minecraft.block.enums.RailShape;
import net.minecraft.entity.*;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import ru.purpir.city.CityPlan.District;
import ru.purpir.item.ModItems;
import ru.purpir.network.ModPackets;
import java.util.*;

import static ru.purpir.city.CityPlan.District.*;
import static ru.purpir.city.CitizenKind.*;
import static ru.purpir.city.CityGear.*;

final class CityEvents {
    static final List<District> CIRCUITS=List.of(STATION,PLAZA,FOUNDRY,WAREHOUSE,BARRACKS,LAB,HALL,HOUSING);
    private static final List<District> TRIALS=List.of(WAREHOUSE,LAB,MINE,HALL);
    private static final List<Item> SEALS=List.of(WARDEN_SEAL,ENGINEER_SEAL,BORER_SEAL);
    // Bits 0..7 are the breakers. Other, independent ranges record encounters and one-time rewards.
    private static final long REPAIRED=1L<<8, RESTORED=1L<<9, VAULT_OPEN=1L<<10, CLAIMED=1L<<11,
        SOCKET=1L<<12, ALL_SEALS=7*SOCKET, DEAD=1L<<16, PATROL=1L<<20, AWAKENED=1L<<30;
    private static final long FIRST_BRIDGE=1L<<40, ALL_BRIDGES=63*FIRST_BRIDGE;
    private static final long MINE_SEALED=1L<<46, FIRST_GRILLE=1L<<47, PILLAR_REPAIRED=1L<<53;
    private static final long HALL_RIG=1L<<54, WARDEN_SUMMONED=1L<<55;
    private static final List<District> GRILLES=List.of(FOUNDRY,WAREHOUSE,BARRACKS,LAB,POWER,HALL);
    private static final AttachmentType<Map<String,Long>> LEDGER=AttachmentRegistry.create(
        Identifier.of("caveborn","miners_cities"),b->b.persistent(Codec.unboundedMap(Codec.STRING,Codec.LONG)));
    private static final AttachmentType<Long> MUSIC_TIME=AttachmentRegistry.create(Identifier.of("caveborn","city_music"));
    static final AttachmentType<CityLighting.Circuits> LIGHTS=AttachmentRegistry.create(
        Identifier.of("caveborn","city_lights"),b->b.persistent(CityLighting.Circuits.CODEC));
    private static final long LIGHT_MASK=REPAIRED|255L;
    private static final SoundEvent MUSIC=sound("last_shift"), SIREN=sound("generator_alarm");
    private static SoundEvent sound(String path) {
        Identifier id=Identifier.of("caveborn",path);
        return Registry.register(Registries.SOUND_EVENT,id,SoundEvent.of(id));
    }
    private static long flags(ServerWorld w,CityPlan plan) {
        return w.getAttachedOrElse(LEDGER,Map.of()).getOrDefault(Long.toString(plan.center.asLong()),0L);
    }
    private static void save(ServerWorld w,CityPlan plan,long value) {
        var copy=new HashMap<>(w.getAttachedOrElse(LEDGER,Map.of()));
        String key=Long.toString(plan.center.asLong());
        long changed=copy.getOrDefault(key,0L)^value;
        copy.put(key,value);
        w.setAttached(LEDGER,Map.copyOf(copy));
        if((changed&LIGHT_MASK)!=0) CityLighting.sync(w,plan,(int)(value&LIGHT_MASK));
    }
    static int circuit(District d) {
        return d==POWER ? (int)REPAIRED : 1<<CIRCUITS.indexOf(d==MINE?PLAZA:d);
    }
    private static boolean power(long flags,District d) {
        return (flags&circuit(d))!=0;
    }
    private static boolean dead(long flags,District d) {
        return d.boss()!=null && (flags&(DEAD<<TRIALS.indexOf(d)))!=0;
    }
    static boolean warehouseProtected(ServerWorld w,CityPlan plan) {
        long state=flags(w,plan);
        if ((state&WARDEN_SUMMONED)!=0 || dead(state,WAREHOUSE)) return false;
        // A fight may already be in progress in a world saved before the summon flag existed.
        var at=plan.at(WAREHOUSE);
        if (w.getEntitiesByClass(CityMob.class,new Box(at).expand(24),
                m->m.citySpawn && m.kind==WAREHOUSE_WARDEN && m.isAlive()).isEmpty()) return true;
        save(w,plan,state|WARDEN_SUMMONED);
        return false;
    }
    private static Text msg(String key,Object...args) { return Text.translatable("city.caveborn."+key,args); }
    private static void tell(ServerPlayerEntity p,String key,Object...args) { p.sendMessage(msg(key,args),false); }
    private static boolean pay(ServerPlayerEntity p,Item item,int count) {
        ItemStack held=p.getMainHandStack();
        if(!held.isOf(item) || held.getCount()<count) {
            tell(p,"need",count,item.getName());
            return false;
        }
        held.decrementUnlessCreative(count,p);
        return true;
    }
    private static boolean live(ServerWorld w,BlockPos pos) { return w.isChunkLoaded(ChunkPos.toLong(pos)); }
    static void use(ServerPlayerEntity p,BlockPos pos,CityNode node) {
        ServerWorld w=p.getEntityWorld();
        CityPlan plan=CityPlan.find(w,pos);
        if(plan==null || p.isSpectator()) return;
        District d=plan.nearest(pos);
        BlockPos at=plan.at(d);
        long state=flags(w,plan);
        boolean active=power(state,d);
        switch(node) {
            case MAP -> {
                List<BlockPos> sites = new ArrayList<>();
                int powered = 0, defeated = 0;
                for (District district : District.values()) {
                    sites.add(plan.at(district).up());
                    if (power(state, district)) powered |= 1 << district.ordinal();
                    if (dead(state, district)) defeated |= 1 << district.ordinal();
                }
                ServerPlayNetworking.send(p, new ModPackets.OpenCityMapPayload(sites, powered, defeated));
            }
            case GENERATOR -> {
                if((state&REPAIRED)!=0) tell(p,"ready");
                else if(pay(p,FUSE,3)) {
                    save(w,plan,state|REPAIRED);
                    w.playSound(null,pos,SIREN,SoundCategory.BLOCKS,2,1);
                    tell(p,"ready");
                }
            }
            case BREAKER -> {
                if((state&REPAIRED)==0) { tell(p,"offline"); return; }
                int index=(pos.getX()-at.getX()+7)/2;
                if(index<0 || index>=CIRCUITS.size()) return;
                District circuit=CIRCUITS.get(index);
                state^=1L<<index;
                save(w,plan,state);
                light(w,pos.down(),power(state,circuit));
                tell(p,power(state,circuit)?"on":"off",Text.translatable(circuit.key()));
                w.playSound(null,pos,SoundEvents.BLOCK_LEVER_CLICK,SoundCategory.BLOCKS,1,1);
            }
            case LIFT -> {
                if(!active) { tell(p,"power_needed",Text.translatable(PLAZA.key())); return; }
                BlockPos dest=pos.getX()<plan.center.getX()?plan.center.add(-8,d==MINE?1:-11,4):
                    plan.center.add(7,pos.getY()>CityPlan.FLOOR+4?1:13,0);
                if(w.isSpaceEmpty(p,p.getBoundingBox().offset(dest.toBottomCenterPos().subtract(p.getEntityPos())))) {
                    p.requestTeleport(dest.getX()+.5,dest.getY(),dest.getZ()+.5);
                    p.fallDistance=0;
                } else tell(p,"blocked");
            }
            case TRAIN -> {
                if(!power(state,STATION)) { tell(p,"power_needed",Text.translatable(STATION.key())); return; }
                train(w,plan,pos,p);
            }
            case SWITCH -> {
                if(!power(state,STATION)) { tell(p,"power_needed",Text.translatable(STATION.key())); return; }
                boolean siding=w.getBlockState(at.add(-9,1,18)).getOrEmpty(RailBlock.SHAPE)
                    .orElse(RailShape.NORTH_WEST)==RailShape.EAST_WEST;
                for(int s:new int[]{-1,1}) {
                    var junction=at.add(s*9,1,18);
                    var turn=s<0?RailShape.NORTH_WEST:RailShape.NORTH_EAST;
                    if(w.getBlockState(junction).isOf(Blocks.RAIL)) w.setBlockState(junction,Blocks.RAIL.getDefaultState()
                        .with(RailBlock.SHAPE,siding?turn:RailShape.EAST_WEST),Block.NOTIFY_LISTENERS);
                }
                tell(p,siding?"siding":"ring");
            }
            case DOOR -> {
                if(!active && d==POWER) tell(p,"offline");
                else if(!active) tell(p,"power_needed",Text.translatable(d.key()));
                else if(pos.equals(at.add(11,1,1)) && !CityGate.toggle(w,pos)) tell(p,"gate_blocked");
            }
            case CRUSHER -> {
                if(!active) { tell(p,"power_needed",Text.translatable(d.key())); return; }
                Item raw=p.getMainHandStack().getItem();
                Item out=FOUNDRY_RECIPES.get(raw);
                if(out==null) { tell(p,"ore"); return; }
                pay(p,raw,1);
                var result=new ItemEntity(w,pos.getX()+1.5,pos.getY()+.2,pos.getZ()+.5,new ItemStack(out,FOUNDRY_YIELD));
                result.setPickupDelay(140);
                result.setVelocity(.35,0,0);
                w.spawnEntity(result);
                w.playSound(null,pos,SoundEvents.BLOCK_ANVIL_USE,SoundCategory.BLOCKS,.6f,.7f);
            }
            case VAULT -> {
                if((state&VAULT_OPEN)!=0) tell(p,"empty");
                else if(pay(p,VAULT_KEY,1)) {
                    save(w,plan,state|VAULT_OPEN);
                    p.giveOrDropStack(new ItemStack(PICK));
                    p.giveOrDropStack(new ItemStack(ModItems.VACUUMITE_INGOT,6));
                    p.giveOrDropStack(new ItemStack(Items.DIAMOND,5));
                }
            }
            case SOCKET -> {
                int i=(pos.getX()-at.getX()+2)/2;
                if(i<0 || i>=3) return;
                long bit=SOCKET<<i;
                if((state&bit)!=0) tell(p,"fitted");
                else if(!dead(state,TRIALS.get(i))) tell(p,"trial",Text.translatable(TRIALS.get(i).key()));
                else if(pay(p,SEALS.get(i),1)) {
                    save(w,plan,state|bit);
                    light(w,pos.down(),true);
                    tell(p,"count",Long.bitCount((state|bit)&ALL_SEALS));
                    if(((state|bit)&ALL_SEALS)==ALL_SEALS && !CityGate.raiseHall(w,at)) tell(p,"gate_blocked");
                }
            }
            case GATE, SUMMON -> {
                if(dead(state,d)) {
                    if(d!=HALL && (state&(SOCKET<<TRIALS.indexOf(d)))==0) {
                        if(pay(p,Items.GOLD_INGOT,4)) p.giveOrDropStack(new ItemStack(SEALS.get(TRIALS.indexOf(d))));
                    } else tell(p,"defeated");
                    return;
                }
                if(d==HALL) {
                    if((state&ALL_SEALS)!=ALL_SEALS) { tell(p,"locked"); return; }
                    if(!CityGate.raiseHall(w,at)) tell(p,"gate_blocked");
                }
                if(w.getDifficulty()==Difficulty.PEACEFUL) { tell(p,"peaceful"); return; }
                if(!w.getEntitiesByClass(CityMob.class,new Box(at).expand(24),
                    m->m.citySpawn && m.kind==d.boss() && m.isAlive()).isEmpty()) return;
                if(d.boss().spawn(w,at.add(0,1,-2))!=null) {
                    if(d==WAREHOUSE) save(w,plan,state|WARDEN_SUMMONED);
                    w.playSound(null,pos,SIREN,SoundCategory.HOSTILE,1,.75f);
                }
            }
            case TREASURE -> {
                if(!dead(state,HALL)) tell(p,"king_needed");
                else if((state&CLAIMED)!=0) tell(p,"empty");
                else {
                    save(w,plan,state|CLAIMED);
                    p.giveOrDropStack(new ItemStack(ROYAL_PICKAXE));
                    p.giveOrDropStack(new ItemStack(CROWN));
                    p.giveOrDropStack(new ItemStack(ANCIENT_CRYSTAL,2));
                    tell(p,"rebuild");
                }
            }
            case RESTORE -> {
                if(!dead(state,HALL)) tell(p,"king_needed");
                else if((state&RESTORED)!=0) tell(p,"restored");
                else if(pay(p,ANCIENT_CRYSTAL,1)) {
                    save(w,plan,state|RESTORED|REPAIRED|255L);
                    int x=-6;
                    for(var k:List.of(MINER_RESIDENT,CITY_TRADER,CITY_SMITH,CITY_ENGINEER)) {
                        k.spawn(w,plan.center.add(x,1,-7));
                        x+=4;
                    }
                    tell(p,"restored");
                }
            }
        }
    }

    static void killed(ServerWorld w,CityMob mob) {
        if(!mob.citySpawn) return;
        CityPlan plan=CityPlan.find(w,mob.home==null?mob.getBlockPos():mob.home);
        if(plan==null) return;
        District d=plan.nearest(mob.home==null?mob.getBlockPos():mob.home);
        long state=flags(w,plan);
        if(d.boss()!=mob.kind || dead(state,d)) return;
        int i=TRIALS.indexOf(d);
        save(w,plan,state|(DEAD<<i));
        if(i<3) {
            mob.dropStack(w,new ItemStack(SEALS.get(i)));
            mob.dropStack(w,new ItemStack(List.of(VAULT_KEY,BLUEPRINT,CORE).get(i)));
        }
        for(var p:w.getPlayers()) if(plan.center.isWithinDistance(p.getBlockPos(),plan.radius*1.5))
            tell(p,d==HALL?"victory":"seal_drop",Text.translatable(d.key()));
    }

    private static void light(ServerWorld w,BlockPos pos,boolean on) {
        if(!live(w,pos)) return;
        var s=w.getBlockState(pos);
        if(s.isOf(Blocks.WAXED_COPPER_BULB) && s.get(Properties.LIT)!=on)
            w.setBlockState(pos,s.with(Properties.LIT,on),Block.NOTIFY_LISTENERS);
    }

    private static void rail(ServerWorld w,BlockPos pos,boolean on) {
        if(!live(w,pos)) return;
        var s=w.getBlockState(pos);
        if(s.isOf(Blocks.POWERED_RAIL) && s.get(Properties.POWERED)!=on)
            w.setBlockState(pos,s.with(Properties.POWERED,on),Block.NOTIFY_LISTENERS);
    }
    private static void railPower(ServerWorld w,CityPlan plan,boolean on) {
        int t=plan.track;
        for(int x=-6;x<=6;x+=6) rail(w,plan.center.add(x,1,t-5),on);
        for(int k=-t/6*6;k<t;k+=6) for(int s:new int[]{-1,1}) {
            rail(w,plan.center.add(k,1,s*t),on);
            rail(w,plan.center.add(s*t,1,k),on);
        }
    }
    private static void train(ServerWorld w,CityPlan plan,BlockPos booth,ServerPlayerEntity p) {
        int x=booth.getX()-plan.center.getX(), z=booth.getZ()-plan.center.getZ();
        boolean alongX=Math.abs(z)>Math.abs(x);
        BlockPos at=booth.add(alongX?0:2*Integer.signum(x),0,alongX?2*Integer.signum(z):0);
        if(!live(w,at) || !(w.getBlockState(at).getBlock() instanceof AbstractRailBlock)) return;
        if(!w.getEntitiesByClass(MinecartEntity.class,new Box(at).expand(p==null?32:1),c->true).isEmpty()) return;
        MinecartEntity cart=new MinecartEntity(EntityType.MINECART,w);
        cart.setPosition(at.getX()+.5,at.getY()+.1,at.getZ()+.5);
        double speed=p!=null && p.isSneaking()?-.4:.4;
        cart.setVelocity(alongX?speed:0,0,alongX?0:speed);
        cart.addCommandTag("caveborn_city_train");
        if(w.spawnEntity(cart) && p!=null) p.startRiding(cart);
    }

    private static void conveyor(ServerWorld w,BlockPos at) {
        BlockPos output=at.add(9,1,0);
        if(!live(w,output)) return;
        for(var item:w.getEntitiesByClass(ItemEntity.class,new Box(at.up()).expand(8.9,.45,.9),Entity::isAlive)) {
            if(item.getX()<output.getX()-.45) { item.setVelocity(.64,0,0); continue; }
            if(!(w.getBlockEntity(output) instanceof Inventory inv)) continue;
            var stack=item.getStack();
            for(int i=0;i<inv.size();i++) {
                ItemStack slot=inv.getStack(i);
                if(slot.isEmpty()) {
                    inv.setStack(i,stack.copy());
                    item.discard();
                    inv.markDirty();
                    break;
                }
                if(ItemStack.areItemsAndComponentsEqual(slot,stack) && slot.getCount()+stack.getCount()<=slot.getMaxCount()) {
                    slot.increment(stack.getCount());
                    inv.markDirty();
                    item.discard();
                    break;
                }
            }
        }
    }
    private static void patrol(ServerWorld w,CityPlan plan,District d,BlockPos at,long state) {
        if(w.getDifficulty()==Difficulty.PEACEFUL || !live(w,at)) return;
        long bit=PATROL<<d.ordinal();
        if((state&bit)==0) {
            CitizenKind[] group=switch(d) {
                case PLAZA -> new CitizenKind[]{LOST_MINER,GEAR_SPIDER};
                case WAREHOUSE -> new CitizenKind[]{RUST_AUTOMATON,LOST_MINER};
                case BARRACKS,FOUNDRY -> new CitizenKind[]{LOST_MINER,POWDER_MINER};
                case LAB,MINE -> new CitizenKind[]{BLIGHTED_MINER,GEAR_SPIDER,CAVE_STALKER};
                case HOUSING,STATION -> new CitizenKind[]{CAVE_STALKER,LOST_MINER};
                case POWER -> new CitizenKind[]{GEAR_SPIDER,BLIGHTED_MINER};
                default -> new CitizenKind[0];
            };
            for(int i=0;i<group.length;i++) {
                BlockPos spawn=at.add(i*4-4,1,-1);
                if(!w.isAir(spawn) || !w.isAir(spawn.up())) spawn=at.add(i*4-4,1,-3);
                if(w.isAir(spawn) && w.isAir(spawn.up())) group[i].spawn(w,spawn);
            }
            state|=bit;
            save(w,plan,state);
        }
        long wake=AWAKENED<<d.ordinal();
        if(power(state,d) && (state&wake)==0 && (d==LAB || d==WAREHOUSE || d==POWER || d==FOUNDRY)) {
            RUST_AUTOMATON.spawn(w,at.add(2,1,1));
            w.playSound(null,at,SIREN,SoundCategory.BLOCKS,.7f,1.15f);
            save(w,plan,state|wake);
        }
    }
    // Older cities saved disconnected fence states. Let vanilla re-evaluate only existing
    // fences once per bridge, after the whole span and its immediate neighbours are loaded.
    private static long reconnectBridges(ServerWorld world, CityPlan plan, long state) {
        if ((state & ALL_BRIDGES) == ALL_BRIDGES) return state;
        long updated = state;
        for (int i = 0; i < 6; i++) {
            long bit = FIRST_BRIDGE << i;
            if ((updated & bit) != 0) continue;
            int x = (i % 2 == 0 ? -1 : 1) * (plan.pitch / 2);
            BlockPos mid = plan.center.add(x, 1, (i / 2 - 1) * plan.pitch);
            if (!live(world,mid.add(-6,0,-5)) || !live(world,mid.add(6,0,-5))
                || !live(world,mid.add(-6,0,5)) || !live(world,mid.add(6,0,5))) continue;
            for (int z : new int[]{-4,4}) for (int dx = -5; dx <= 5; dx++) {
                BlockPos pos = mid.add(dx,0,z);
                BlockState fence = world.getBlockState(pos);
                if (!fence.isOf(Blocks.DARK_OAK_FENCE)) continue;
                BlockState connected = Block.postProcessState(fence,world,pos);
                if (fence != connected) world.setBlockState(pos,connected,Block.NOTIFY_LISTENERS);
            }
            updated |= bit;
        }
        if (updated != state) save(world,plan,updated);
        return updated;
    }

    // Only migrate an intact old window. Never clear a player's replacement blocks.
    private static void moveWindow(ServerWorld world,BlockPos center) {
        for(int x=-2;x<=2;x++) for(int y=-11;y<=-9;y++) {
            BlockPos old=center.add(x,y,19);
            boolean opening=x==0 && y<-9;
            if(!opening && !world.getBlockState(old).isOf(Blocks.GLASS)) return;
            for(int z=opening?0:1;z<=2;z++) {
                var state=world.getBlockState(old.south(z));
                if(!state.isAir() && !state.isOf(Blocks.WATER)) return;
            }
        }
        for(int x=-2;x<=2;x++) for(int y=-11;y<=-9;y++)
            world.setBlockState(center.add(x,y,21),CityBuilder.tunnelEntrance(x,y),Block.NOTIFY_LISTENERS);
        for(BlockPos pos:BlockPos.iterate(center.add(-2,-11,19),center.add(2,-9,20)))
            world.setBlockState(pos,Blocks.AIR.getDefaultState(),Block.NOTIFY_ALL);
    }

    // The first window migration left the bottom three rows of the pillar hollow.
    // Check the original backing and leave any player-placed blocks alone.
    private static void repairPillar(ServerWorld world,BlockPos center) {
        if(!world.getBlockState(center.add(0,-11,21)).isOf(Blocks.WAXED_OXIDIZED_COPPER_DOOR)) return;
        BlockPos face=center.add(0,-10,19);
        for(BlockPos pos:BlockPos.iterate(face.add(-1,-1,0),face.add(1,1,0))) {
            if(!world.isAir(pos) || !world.getBlockState(pos.north()).isOf(Blocks.DEEPSLATE_BRICKS)) continue;
            Block block=pos.equals(face)?CityBuilder.pillarOre(center.getX(),center.getZ()+18):Blocks.DEEPSLATE_BRICKS;
            world.setBlockState(pos,block.getDefaultState(),Block.NOTIFY_ALL);
        }
    }

    private static void sealLake(ServerWorld world,BlockPos center) {
        for(BlockPos pos:BlockPos.iterate(center.add(19,-2,-20),center.add(20,-2,-15))) {
            var state=world.getBlockState(pos);
            if((state.isAir() || state.isOf(Blocks.WATER)) && world.getBlockState(pos.up()).isOf(Blocks.WATER))
                world.setBlockState(pos,Blocks.DEEPSLATE.getDefaultState(),Block.NOTIFY_ALL);
        }
    }

    private static long repairCity(ServerWorld world,CityPlan plan,long state) {
        long updated=state;
        if((state&MINE_SEALED)==0 && live(world,plan.center.add(0,0,21)) && live(world,plan.center.add(20,0,-20))) {
            moveWindow(world,plan.center);
            sealLake(world,plan.center);
            updated|=MINE_SEALED;
        }
        if((updated&MINE_SEALED)!=0 && (updated&PILLAR_REPAIRED)==0 && live(world,plan.center.add(0,0,19))) {
            Box face=new Box(plan.center.add(-1,-11,19)).stretch(2,2,0);
            if(world.getEntitiesByClass(LivingEntity.class,face,e->!e.isSpectator()).isEmpty()) {
                repairPillar(world,plan.center);
                updated|=PILLAR_REPAIRED;
            }
        }
        BlockPos hall=plan.at(HALL);
        if((updated&HALL_RIG)==0 && world.isRegionLoaded(hall.add(-11,1,5),hall.add(11,13,8))) {
            // Only retrofit the old blueprint. Never replace a rebuilt column or refill a mined gap.
            if(world.getBlockState(hall.add(8,3,6)).isOf(Blocks.IRON_BARS)
                || world.getBlockState(hall.add(-8,3,6)).isOf(Blocks.IRON_BARS)) {
                CityBuilder.hallRig((x,y,z,block,old)->{
                    BlockPos cell=hall.add(x,y,z);
                    BlockState current=world.getBlockState(cell);
                    if(current.isOf(old) || old==Blocks.AIR && current.isAir())
                        world.setBlockState(cell,block.getDefaultState(),Block.NOTIFY_LISTENERS);
                });
                if((state&ALL_SEALS)==ALL_SEALS) {
                    BlockPos motor=hall.add(0,1,8);
                    if(world.getBlockState(motor).isOf(CityNode.GATE.block)) {
                        world.setBlockState(motor,CityNode.GATE.block.getDefaultState(),Block.NOTIFY_LISTENERS);
                        CityGate.raiseHall(world,hall);
                    }
                }
            }
            updated|=HALL_RIG;
        }
        for(int i=0;i<GRILLES.size();i++) {
            long bit=FIRST_GRILLE<<i;
            if((state&bit)!=0) continue;
            District d=GRILLES.get(i);
            BlockPos at=plan.at(d);
            BlockPos start=d==HALL?at.add(-6,1,6):at.add(12,1,-2);
            BlockPos end=d==HALL?at.add(6,6,6):at.add(12,5,2);
            if(!world.isRegionLoaded(start.add(-1,0,-1),end.add(1,0,1))) continue;
            for(BlockPos pos:BlockPos.iterate(start,end)) {
                var bars=world.getBlockState(pos);
                if(!bars.isOf(Blocks.IRON_BARS)) continue;
                var connected=Block.postProcessState(bars,world,pos);
                if(bars!=connected) world.setBlockState(pos,connected,Block.NOTIFY_LISTENERS);
            }
            updated|=bit;
        }
        if(updated!=state) save(world,plan,updated);
        return updated;
    }

    private static void update(ServerWorld w,ServerPlayerEntity player,CityPlan plan,District d,long state) {
        BlockPos at=plan.at(d);
        boolean active=power(state,d), restored=(state&RESTORED)!=0;
        if(d==FOUNDRY && active) conveyor(w,at);
        if(w.getTime()%20!=0) return;
        state = reconnectBridges(w,plan,state);
        state = repairCity(w,plan,state);
        if(!player.isSpectator() && at.isWithinDistance(player.getBlockPos(),21) && !restored)
            patrol(w,plan,d,at,state);
        if(restored && !player.isSpectator()) {
            for(CityMob m:w.getEntitiesByClass(CityMob.class,player.getBoundingBox().expand(42),
                mob->mob.citySpawn && !mob.kind.friendly() && mob.home!=null && mob.home.getY()>=CityPlan.FLOOR-14
                    && mob.home.getY()<=CityPlan.FLOOR+23 && Math.abs(plan.center.getX()-mob.home.getX())<=plan.radius
                    && Math.abs(plan.center.getZ()-mob.home.getZ())<=plan.radius)) m.discard();
        }
        if(d==POWER) for(int i=0;i<8;i++) light(w,at.add(i*2-7,0,3),power(state,CIRCUITS.get(i)));
        int dist=Math.max(Math.abs(player.getBlockX()-plan.center.getX()),Math.abs(player.getBlockZ()-plan.center.getZ()));
        if(plan.track-dist<40) {
            railPower(w,plan,power(state,STATION));
            for(var cart:w.getEntitiesByClass(MinecartEntity.class,player.getBoundingBox().expand(60),
                    c->c.getCommandTags().contains("caveborn_city_train") && !c.hasPassengers()))
                if(cart.age>700 || cart.getVelocity().lengthSquared()<.0001 && cart.age>120) cart.discard();
            if(power(state,STATION) && d==STATION && w.getTime()%600==0)
                train(w,plan,plan.center.add(0,1,plan.track-2),null);
        }
        if(!restored && w.random.nextInt(14)==0) {
            BlockPos site=player.getBlockPos().add(w.random.nextBetween(-8,8),2,w.random.nextBetween(-8,8));
            w.playSound(null,site,w.random.nextBoolean()?SoundEvents.BLOCK_DEEPSLATE_BREAK:SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE,
                SoundCategory.AMBIENT,1,.6f);
            w.spawnParticles(ParticleTypes.ASH,site.getX(),site.getY(),site.getZ(),30,1,1,1,.02);
            if(w.random.nextInt(4)==0 && w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) {
                BlockPos ceiling=site.withY(CityPlan.FLOOR+18);
                for(int y=0;y<8;y++) if(w.getBlockState(ceiling.up(y)).isOf(Blocks.DRIPSTONE_BLOCK)) {
                    var rock=FallingBlockEntity.spawnFromBlock(w,ceiling.up(y),Blocks.GRAVEL.getDefaultState());
                    rock.setHurtEntities(1,8);
                    break;
                }
            }
        }
    }

    static void register() {
        ServerTickEvents.END_WORLD_TICK.register(w->{
            Set<BlockPos> updated=new HashSet<>();
            Set<BlockPos> litCities=new HashSet<>();
            for(ServerPlayerEntity p:w.getPlayers()) {
                CityGear.tick(p);
                if(w.getTime()%5!=0) continue;
                CityPlan plan=CityPlan.find(w,p.getBlockPos());
                if(plan==null) continue;
                if(w.getTime()>=p.getAttachedOrElse(MUSIC_TIME,0L)) {
                    p.playSoundToPlayer(MUSIC,SoundCategory.MUSIC,.7f,1);
                    p.setAttached(MUSIC_TIME,w.getTime()+2400);
                    tell(p,"welcome",plan.center.getX(),plan.center.getZ()+7);
                }
                District d=plan.nearest(p.getBlockPos());
                if(w.getTime()%10==0 && p.raycast(5,0,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {
                    Block block=w.getBlockState(hit.getBlockPos()).getBlock();
                    for(var n:CityNode.values()) if(block==n.block) p.sendMessage(block.getName(),true);
                }
                if(updated.add(plan.at(d))) {
                    long state=flags(w,plan);
                    if(w.getTime()%20==0 && litCities.add(plan.center))
                        CityLighting.sync(w,plan,(int)(state&LIGHT_MASK));
                    update(w,p,plan,d,state);
                }
            }
        });
    }
}
