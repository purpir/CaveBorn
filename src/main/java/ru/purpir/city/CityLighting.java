package ru.purpir.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.WorldAccess;
import ru.purpir.city.CityPlan.District;

import static net.minecraft.block.Blocks.*;
import static ru.purpir.city.CityPlan.District.*;

/** A single floor-relative lighting plan for generation, old saves and the power switches. */
final class CityLighting {
    // A switch never dirties chunks that don't have lamps on its circuit.
    record Circuits(int connected,int lit) {
        static final Codec<Circuits> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.INT.fieldOf("connected").forGetter(Circuits::connected),
            Codec.INT.fieldOf("lit").forGetter(Circuits::lit)
        ).apply(i,Circuits::new));
    }

    private static final int[] SIDES={-1,1};
    private final WorldAccess world;
    private final CityPlan plan;
    private final int minX,minZ,power,changed;
    private final boolean installing;
    private int connected;

    private CityLighting(WorldAccess world,CityPlan plan,ChunkPos chunk,Circuits previous,int power) {
        this.world=world;
        this.plan=plan;
        this.minX=chunk.getStartX()-plan.center.getX();
        this.minZ=chunk.getStartZ()-plan.center.getZ();
        this.power=power;
        installing=previous==null;
        connected=installing?0:previous.connected;
        changed=installing?0:(previous.lit^power)&connected;
    }

    static void generate(StructureWorldAccess world,BlockBox clip,CityPlan plan) {
        var chunk=world.getChunk(clip.getMinX()>>4,clip.getMinZ()>>4);
        chunk.setAttached(CityEvents.LIGHTS,new CityLighting(world,plan,chunk.getPos(),null,0).layout());
    }

    // Only consult already loaded chunks. A chunk that missed a switch catches up on arrival.
    static void sync(ServerWorld world,CityPlan plan,int power) {
        int x=plan.center.getX(),z=plan.center.getZ(),r=plan.radius;
        for(int cx=(x-r)>>4;cx<=(x+r)>>4;cx++) for(int cz=(z-r)>>4;cz<=(z+r)>>4;cz++) {
            var chunk=world.getChunkManager().getWorldChunk(cx,cz);
            if(chunk==null) continue;
            Circuits previous=chunk.getAttached(CityEvents.LIGHTS);
            if(previous!=null && previous.lit==(power&previous.connected)) continue;
            chunk.setAttached(CityEvents.LIGHTS,new CityLighting(world,plan,chunk.getPos(),previous,power).layout());
        }
    }

    private boolean inside(int x,int z) {
        return x>=minX && x<minX+16 && z>=minZ && z<minZ+16;
    }

    // A null circuit assigns a street fixture to the nearest district. Only the initial
    // installation may replace the original material. Never rebuild a broken lamp.
    private void lamp(int x,int y,int z,District circuit,Block original) {
        if(!inside(x,z)) return;
        BlockPos pos=plan.center.add(x,y,z);
        if(circuit==null) {
            circuit=plan.nearest(pos);
            // Avenues continue beneath buildings. Leave the switch and seal indicators alone.
            if(y==0 && circuit!=PLAZA) {
                var at=plan.at(circuit);
                if(Math.abs(pos.getX()-at.getX())<=15 && Math.abs(pos.getZ()-at.getZ())<=13) return;
            }
        }
        int bit=CityEvents.circuit(circuit);
        if(!installing && (changed&bit)==0) return;
        boolean on=(power&bit)!=0;
        var state=world.getBlockState(pos);
        if(state.isOf(WAXED_COPPER_BULB)) {
            connected|=bit;
            if(state.get(Properties.LIT)==on) return;
        } else {
            if(!installing || !state.isOf(original)) return;
            connected|=bit;
            state=WAXED_COPPER_BULB.getDefaultState();
        }
        world.setBlockState(pos,state.with(Properties.LIT,on),Block.NOTIFY_LISTENERS);
    }

    private Circuits layout() {
        int p=plan.pitch,t=plan.track;
        cavern();
        for(int s:SIDES) {
            int mid=s*(p/2);
            for(int n=-1;n<=1;n++) {
                int v=n*p;
                for(int edge:SIDES) {
                    for(int end:SIDES) lamp(mid+end*5,3,v+edge*4,PLAZA,LANTERN);
                    for(int k=-3;k<=3;k+=3) {
                        // Old western bridges have a copper road border across the southern deck.
                        if(installing && mid<0 && edge>0)
                            lamp(mid+k,0,v+3,PLAZA,WAXED_EXPOSED_CUT_COPPER);
                        lamp(mid+k,0,v+edge*3,PLAZA,DARK_OAK_PLANKS);
                    }
                    cottage(v+10*edge,0,mid,null);
                }
                for(int k=19;k<p-16;k+=12) {
                    lamp(v+4,5,k*s,null,SHROOMLIGHT);
                    if(Math.abs(k*s-mid)>5) lamp(k*s,5,v+4,null,SHROOMLIGHT);
                }
                // Copper borders on both sides of the six main avenues.
                for(int k=-t+5;k<t-2;k+=9) {
                    if(Math.abs(Math.abs(k)-p/2)>5) lamp(k,0,v+3*s,null,WAXED_EXPOSED_CUT_COPPER);
                    lamp(v+3*s,0,k,null,WAXED_EXPOSED_CUT_COPPER);
                }
            }
            for(int k=-t+3;k<t;k+=8) {
                lamp(k,0,s*(t+1),STATION,DARK_OAK_PLANKS);
                lamp(s*(t+1),0,k,STATION,DARK_OAK_PLANKS);
            }
            for(int k=-12;k<=12;k+=6) {
                lamp(k,12,s*16,PLAZA,DARK_OAK_PLANKS);
                if(k!=0) lamp(s*16,12,k,PLAZA,DARK_OAK_PLANKS);
            }
            for(int a:SIDES) {
                lamp(7*s,5,7*a,PLAZA,SHROOMLIGHT);
                lamp(2*s,1,2*a,PLAZA,POLISHED_DEEPSLATE);
                cottage(10*s,12,10*a,PLAZA);
            }
        }
        for(int k=-6;k<=6;k+=6) lamp(k,0,t-3,STATION,DARK_OAK_PLANKS);
        lamp(0,13,3,PLAZA,SHROOMLIGHT);
        for(int z=24;z<p-10;z+=7) lamp(0,-12,z,MINE,SEA_LANTERN);
        for(int x=-18;x<=18;x+=9) for(int z=-18;z<=18;z+=9)
            if(Math.abs(x)==18 || Math.abs(z)==18) lamp(x,-7,z+1,MINE,SHROOMLIGHT);
        for(var site:plan.sites.entrySet()) {
            var offset=site.getValue().subtract(plan.center);
            district(site.getKey(),offset.getX(),offset.getY(),offset.getZ());
        }
        return new Circuits(connected,connected&power);
    }

    private void cottage(int x,int y,int z,District d) {
        lamp(x,y+4,z-4,d,SHROOMLIGHT);
        for(int s:SIDES) lamp(x+3*s,y+2,z+5,d,LANTERN);
    }

    private void district(District d,int x,int y,int z) {
        if(x+15<minX || x-15>=minX+16 || z+13<minZ || z-13>=minZ+16) return;
        for(int s:SIDES) {
            for(int a:SIDES) lamp(x+5*s,y+4,z+10*a,d,WAXED_COPPER_BULB);
            if(d==MINE || d==PLAZA) continue;
            lamp(x+5*s,5,z+13,d,SHROOMLIGHT);
            if(d==HOUSING) {
                for(int a:SIDES) cottage(x+7*s,0,z+6*a,d);
                for(int k=-10;k<=10;k+=5) lamp(x+12*s,10,z+k,d,SHROOMLIGHT);
            } else {
                for(int a:SIDES) {
                    lamp(x+7*s,7,z+6*a,d,SHROOMLIGHT);
                    lamp(x+4*s,0,z+5*a,d,POLISHED_BLACKSTONE_BRICKS);
                    lamp(x+10*s,4,z+10*a,d,POLISHED_BLACKSTONE_BRICKS);
                }
                lamp(x+12*s,7,z,d,POLISHED_BLACKSTONE_BRICKS);
            }
        }
    }

    private void cavern() {
        int p=plan.pitch;
        for(int x=minX;x<minX+16;x++) for(int z=minZ;z<minZ+16;z++) {
            int n=CityBuilder.noiseAt(plan.center.getX()+x,plan.center.getZ()+z);
            if(plan.radius-Math.max(Math.abs(x),Math.abs(z))<3+n%3) continue;
            // Keep a few high emergency lights. They don't reach the streets.
            if(n%137==3 && n%4!=0) lamp(x,CityBuilder.ceiling(x,z,n)-4,z,null,SHROOMLIGHT);
            int depth=plan.waterDepth(x,z);
            int canal=Math.abs(Math.abs(x)-p/2);
            if(depth>0) {
                if((canal==0 && z%8==0) || (depth==6 && (x-22)%8==0 && (z+18)%8==0))
                    lamp(x,-depth,z,PLAZA,DEEPSLATE);
                continue;
            }
            boolean lakeSide=(x==18 || x==p-14) && z<=-14 && z>=-p+13;
            boolean lakeEnd=(z==-14 || z==-p+13) && x>18 && x<p-14;
            if(canal==5 || lakeSide || lakeEnd) {
                int along=lakeEnd?x:z;
                if(along%8==0) lamp(x,-2,z,PLAZA,DEEPSLATE);
                if(Math.floorMod(along,8)==4) lamp(x,0,z,PLAZA,CityBuilder.pavement(n));
                if(Math.floorMod(along,16)==8) {
                    if(installing) quayPost(x,z,n);
                    lamp(x,2,z,PLAZA,WAXED_COPPER_BULB);
                }
            } else if(x%11==0 && z%11==0 && Math.max(Math.abs(x),Math.abs(z))<plan.track-1) {
                lamp(x,0,z,null,CityBuilder.pavement(n));
            }
        }
    }

    private void quayPost(int x,int z,int n) {
        var base=plan.center.add(x,0,z);
        if(!world.getBlockState(base).isOf(CityBuilder.pavement(n))
                || !world.isAir(base.up()) || !world.isAir(base.up(2)) || !world.isAir(base.up(3))) return;
        world.setBlockState(base.up(),CHISELED_DEEPSLATE.getDefaultState(),Block.NOTIFY_LISTENERS);
        world.setBlockState(base.up(2),WAXED_COPPER_BULB.getDefaultState(),Block.NOTIFY_LISTENERS);
        world.setBlockState(base.up(3),DARK_OAK_SLAB.getDefaultState(),Block.NOTIFY_LISTENERS);
    }
}
