package ru.purpir.city;

import net.minecraft.block.*;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.RailShape;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import net.minecraft.util.math.*;
import net.minecraft.world.StructureWorldAccess;
import ru.purpir.block.ModBlocks;
import ru.purpir.item.ModItems;

import static net.minecraft.block.Blocks.*;
import static ru.purpir.city.CityPlan.District.*;
import ru.purpir.city.CityPlan.District;

/** All blueprints are in floor-relative coordinates. Never query or write outside the current chunk. */
final class CityBuilder {
    private static final Block WALL=DEEPSLATE_BRICKS, TRIM=POLISHED_BLACKSTONE_BRICKS, WOOD=DARK_OAK_PLANKS;
    private static final Block COPPER=WAXED_EXPOSED_CUT_COPPER, TEAL=WAXED_OXIDIZED_CUT_COPPER;
    private final StructureWorldAccess world;
    private final BlockBox clip;
    private final CityPlan plan;
    private final int top;
    private final BlockPos.Mutable cursor=new BlockPos.Mutable();
    private int ox,oy,oz;

    CityBuilder(StructureWorldAccess world,BlockBox box,BlockBox clip) {
        this.world=world;
        this.clip=clip;
        plan=new CityPlan(box);
        top=box.getMaxY()-CityPlan.FLOOR;
    }

    private void origin(BlockPos p) { ox=p.getX(); oy=p.getY(); oz=p.getZ(); }
    private boolean near(int x,int z,int half) {
        return clip.intersectsXZ(ox+x-half,oz+z-half,ox+x+half,oz+z+half);
    }
    private void put(int x,int y,int z,Block b) { put(x,y,z,b.getDefaultState()); }
    private void put(int x,int y,int z,BlockState state) {
        if (clip.contains(ox+x,oy+y,oz+z)) world.setBlockState(cursor.set(ox+x,oy+y,oz+z),state,Block.NOTIFY_LISTENERS);
    }
    private void fill(int x,int y,int z,int X,int Y,int Z,Block b) {
        fill(x,y,z,X,Y,Z,b.getDefaultState());
    }
    private void fill(int x,int y,int z,int X,int Y,int Z,BlockState state) {
        int left=Math.max(x+ox,clip.getMinX()), right=Math.min(X+ox,clip.getMaxX());
        int back=Math.max(z+oz,clip.getMinZ()), front=Math.min(Z+oz,clip.getMaxZ());
        if (left>right || back>front) return;
        for(int i=left;i<=right;i++) for(int k=back;k<=front;k++) for(int j=y+oy;j<=Y+oy;j++)
            world.setBlockState(cursor.set(i,j,k),state,Block.NOTIFY_LISTENERS);
    }
    private void rim(int x,int y,int z,int X,int Y,int Z,Block b) {
        fill(x,y,z,x,Y,Z,b);
        fill(X,y,z,X,Y,Z,b);
        fill(x+1,y,z,X-1,Y,z,b);
        fill(x+1,y,Z,X-1,Y,Z,b);
    }
    private void ladder(int x,int y,int z,int end) {
        fill(x,y,z-1,x,end,z-1,STRIPPED_DARK_OAK_LOG);
        for(int h=y;h<=end;h++) put(x,h,z,LADDER.getDefaultState().with(LadderBlock.FACING,Direction.SOUTH));
    }
    private void sign(int x,int y,int z,Text a,Text b,Text c) {
        if (!near(x,z,0)) return;
        put(x,y,z,SPRUCE_SIGN);
        if (world.getBlockEntity(cursor) instanceof SignBlockEntity s) {
            var text=new SignText().withColor(DyeColor.YELLOW).withGlowing(true)
                .withMessage(0,a).withMessage(1,b).withMessage(2,c);
            // Generation runs before the sign has a live world for listener updates.
            var data=new net.minecraft.nbt.NbtCompound();
            data.put("front_text",SignText.CODEC,text);
            data.put("back_text",SignText.CODEC,text);
            data.putBoolean("is_waxed",true);
            s.read(net.minecraft.storage.NbtReadView.create(net.minecraft.util.ErrorReporter.EMPTY,world.getRegistryManager(),data));
        }
    }

    void build() {
        origin(plan.center);
        cavern();
        roads();
        floodedTunnel();
        if (near(0,0,24)) {
            mine();
            plaza();
            shaft();
        }
        for (var site:plan.sites.entrySet()) {
            if (site.getKey()==PLAZA || site.getKey()==MINE) continue;
            origin(site.getValue());
            if (near(0,0,18)) district(site.getKey());
        }
        origin(plan.center);
        railway();
        CityLighting.generate(world,clip,plan);
    }

    private int noise(int x,int z) {
        return noiseAt(x+ox,z+oz);
    }

    static int noiseAt(int x,int z) {
        long a=x*341873128712L+z*132897987541L;
        a=(a^(a>>>13))*0x5deece66dL;
        return (int)(a^(a>>>25)) & 0x7fffffff;
    }

    static int ceiling(int x,int z,int n) {
        return 22+(int)(1.7*Math.sin(x*.17)*Math.cos(z*.13))+n%2;
    }

    static Block pavement(int n) {
        return n%11==0?COBBLED_DEEPSLATE:n%5==0?TUFF_BRICKS:POLISHED_TUFF;
    }

    private void cavern() {
        int r=plan.radius;
        for(int x=Math.max(-r,clip.getMinX()-ox);x<=Math.min(r,clip.getMaxX()-ox);x++) {
            for(int z=Math.max(-r,clip.getMinZ()-oz);z<=Math.min(r,clip.getMaxZ()-oz);z++) {
                int n=noise(x,z);
                int edge=r-Math.max(Math.abs(x),Math.abs(z));
                int ceiling=ceiling(x,z,n);
                if (edge < 3 + n%3) {
                    fill(x,-2,z,x,24,z,n%5==1?TUFF:DEEPSLATE);
                    continue;
                }
                int depth=plan.waterDepth(x,z);
                fill(x,-depth-2,z,x,0,z,DEEPSLATE);
                if(depth>0) fill(x,-depth+1,z,x,-1,z,WATER);
                put(x,0,z,depth==0?pavement(n):AIR);
                fill(x,1,z,x,ceiling,z,AIR);
                fill(x,ceiling+1,z,x,25,z,DEEPSLATE);
                if(n%37==1) {
                    int length=2+n%4;
                    fill(x,ceiling-length,z,x,ceiling,z,DRIPSTONE_BLOCK);
                    put(x,ceiling-length-1,z,POINTED_DRIPSTONE.getDefaultState()
                        .with(PointedDripstoneBlock.VERTICAL_DIRECTION,Direction.DOWN));
                }
                if(n%137==3) {
                    fill(x,ceiling-3,z,x,ceiling,z,IRON_CHAIN);
                    put(x,ceiling-4,z,SHROOMLIGHT);
                }
                if(n%43==0 && depth==0) {
                    put(x,0,z,MOSS_BLOCK);
                    put(x,1,z,n%2==0?MOSS_CARPET:AZALEA);
                }
                if(n%101==1 && depth==0) fill(x,1,z,x,1+n%3,z,MOSSY_COBBLESTONE);
            }
        }
    }

    private void roads() {
        int p=plan.pitch, t=plan.track;
        for(int n=-1;n<=1;n++) {
            int v=n*p;
            fill(v-3,0,-t,v+3,0,t,STONE_BRICKS);
            fill(v-3,1,-t,v+3,4,t,AIR);
            fill(-t,0,v-3,t,0,v+3,STONE_BRICKS);
            fill(-t,1,v-3,t,4,v+3,AIR);
            for (int s : new int[]{-1,1}) {
                fill(v+3*s,0,-t,v+3*s,0,t,COPPER);
                fill(-t,0,v+3*s,t,0,v+3*s,COPPER);
            }
            // Finish both road borders before laying either bridge deck.
            for (int s : new int[]{-1,1}) {
                int mid=s*(p/2);
                bridge(mid,v);
                for(int k=19;k<p-16;k+=12) {
                    post(v+4,k*s);
                    if (Math.abs(k*s-mid)>5) post(k*s,v+4);
                }
                for (int a:new int[]{-1,1}) {
                    int x=v+10*a,z=mid;
                    if (near(x,z,9)) cottage(x,0,z,Ruin.street(noise(x,z)));
                }
            }
        }
        // Suspended gallery around the central market, with independent upper dwellings.
        for(int s:new int[]{-1,1}) {
            fill(-22,12,16*s-1,22,12,16*s+1,WOOD);
            fill(16*s-1,12,-16,16*s+1,12,16,WOOD);
            for(int k=-16;k<=16;k+=8) {
                fill(k,13,17*s,k,24,17*s,IRON_CHAIN);
                fill(17*s,13,k,17*s,24,k,IRON_CHAIN);
            }
            for (int a:new int[]{-1,1}) {
                cottage(a*10,12,s*10,Ruin.NONE);
                fill(a*10-1,12,10*s-6,a*10+1,12,10*s+6,WOOD);
            }
            ladder(16*s,1,1,12);
        }
    }
    private void bridge(int x, int z) {
        fill(x-5,0,z-4,x+5,0,z+4,WOOD);
        // The two ends touch solid log pillars. Neighbour chunks may not exist yet.
        BlockState rail=DARK_OAK_FENCE.getDefaultState().with(Properties.WEST,true).with(Properties.EAST,true);
        for (int edge : new int[]{z-4,z+4}) {
            for (int i=x-4;i<=x+4;i++) put(i,1,edge,rail);
            for (int end : new int[]{x-5,x+5}) {
                fill(end,-4,edge,end,2,edge,DARK_OAK_LOG);
                put(end,3,edge,WAXED_COPPER_BULB);
                put(end,4,edge,DARK_OAK_SLAB);
            }
        }
    }

    private void post(int x,int z) {
        put(x,1,z,CHISELED_DEEPSLATE);
        fill(x,2,z,x,4,z,DARK_OAK_FENCE);
        put(x,5,z,SHROOMLIGHT);
        put(x,6,z,DARK_OAK_SLAB);
    }

    // Each entry is the first broken roof tile in a row, moving from the north eave inward.
    // The local X axis points towards the damaged side. Profiles cross chunk seams unchanged.
    private enum Ruin {
        NONE, HOLE(6,4,2,2,3), PARTIAL(3,2,2,1,3,4), COLLAPSE(1,1,0,-1,1,2,4);

        final int[] edge;
        Ruin(int... edge) { this.edge=edge; }

        static Ruin street(int seed) {
            if(seed%5!=0) return NONE;
            return switch(seed/7%3) {
                case 0 -> HOLE;
                case 1 -> PARTIAL;
                default -> COLLAPSE;
            };
        }
    }

    private void cottage(int x,int y,int z,Ruin ruin) {
        fill(x-5,y,z-5,x+5,y,z+5,WOOD);
        fill(x-4,y+1,z-4,x+4,y+6,z+4,AIR);
        rim(x-4,y+1,z-4,x+4,y+4,z+4,SPRUCE_PLANKS);
        for(int s:new int[]{-1,1}) {
            fill(x+4*s,y+2,z-1,x+4*s,y+3,z+1,ORANGE_STAINED_GLASS);
            for(int t:new int[]{-1,1}) {
                fill(x+4*s,y+1,z+4*t,x+4*s,y+5,z+4*t,DARK_OAK_LOG);
                if(y>0) fill(x+4*s,y+6,z+4*t,x+4*s,24,z+4*t,IRON_CHAIN);
            }
        }
        int seed=noise(x,z);
        Block roof=seed%3==1?COPPER:TEAL;
        for(int i=0;i<4;i++) {
            fill(x-5+i,y+5+i,z-5,x+5-i,y+5+i,z+5,i%2==0?roof:PRISMARINE_BRICKS);
        }
        fill(x-2,y+2,z-4,x+2,y+3,z-4,ORANGE_STAINED_GLASS);
        put(x,y+3,z-4,DARK_OAK_LOG);
        put(x,y+4,z-4,SHROOMLIGHT);
        for(int side:new int[]{-1,1}) {
            fill(x+side*4,y+1,z-2,x+side*4,y+1,z+2,STRIPPED_DARK_OAK_LOG);
            put(x+side*3,y+1,z+5,DARK_OAK_FENCE);
            put(x+side*3,y+2,z+5,LANTERN);
        }
        fill(x-1,y+1,z+4,x+1,y+3,z+4,AIR);
        put(x-2,y+2,z+4,GLASS);
        put(x-3,y+1,z-3,CRAFTING_TABLE);
        put(x+3,y+1,z-3,FURNACE);
        put(x+3,y+1,z,BARREL);
        put(x+3,y+2,z,LANTERN);
        fill(x-3,y+1,z,x-3,y+1,z+2,RED_WOOL);
        if(ruin!=Ruin.NONE) {
            collapse(x,y,z,ruin,(seed&128)==0?1:-1,roof);
        } else if (seed%4==0) put(x-3,y+1,z+3,ModBlocks.LOCKED_MINER_CRATE);
    }

    private static BlockState stairs(Block block,Direction highSide) {
        return block.getDefaultState().with(StairsBlock.FACING,highSide);
    }

    private void collapse(int x,int y,int z,Ruin ruin,int side,Block roof) {
        Block tile=roof==TEAL?WAXED_OXIDIZED_CUT_COPPER_SLAB:WAXED_EXPOSED_CUT_COPPER_SLAB;
        Block tilted=roof==TEAL?WAXED_OXIDIZED_CUT_COPPER_STAIRS:WAXED_EXPOSED_CUT_COPPER_STAIRS;
        Direction inward=side>0?Direction.WEST:Direction.EAST;
        BlockState timber=STRIPPED_SPRUCE_LOG.getDefaultState().with(Properties.AXIS,Direction.Axis.X);
        BlockState rafter=DARK_OAK_LOG.getDefaultState().with(Properties.AXIS,Direction.Axis.Z);

        // Cut through the stepped roof. Leave chipped, sloping tiles on the supported lip.
        for(int row=0;row<ruin.edge.length;row++) {
            int dz=row-5, edge=ruin.edge[row];
            int last=ruin==Ruin.HOLE?3:5;
            if(edge>last) continue;
            // The ridge runs the full length of the building, right up to the gable.
            for(int u=edge;u<=last;u++)
                fill(x+side*u,y+5,z+dz,x+side*u,y+Math.min(8,10-Math.abs(u)),z+dz,AIR);
            int lip=x+side*(edge-1);
            int top=Math.min(8,10-Math.abs(edge-1));
            if(top>=7 && row%3!=1) {
                put(lip,y+top,z+dz,AIR);
                top--;
            }
            Block slab=top%2==1?tile:PRISMARINE_BRICK_SLAB;
            Block slope=top%2==1?tilted:PRISMARINE_BRICK_STAIRS;
            put(lip,y+top,z+dz,row%2==0?slab.getDefaultState():stairs(slope,inward));
            if(top>=7 && row%2==1) put(lip,y+6,z+dz,timber);
        }

        // A snapped joist above the broken window and fallen roofing directly below it.
        put(x+side*2,y+3,z-4,AIR);
        put(x+side*2,y+1,z-2,stairs(tilted,Direction.NORTH));
        put(x+side,y+1,z-2,SPRUCE_SLAB);
        put(x+side*3,y+1,z-1,PRISMARINE_BRICK_SLAB);
        put(x+side*2,y+1,z,MOSS_CARPET);
        if(ruin==Ruin.HOLE) {
            put(x+side*2,y+5,z-3,rafter);
            put(x+side*2,y+4,z-3,COBWEB);
            put(x+side*3,y+1,z-2,tile);
            return;
        }

        boolean heavy=ruin==Ruin.COLLAPSE;
        int corner=x+side*4;
        fill(corner,y+(heavy?2:3),z-4,corner,y+4,z-4,AIR);
        fill(corner,y+2,z-3,corner,y+4,heavy?z:z-1,AIR);
        fill(x+side*3,y+2,z-4,x+side*3,y+4,z-4,AIR);
        fill(x+side*2,y+2,z-4,x+side*2,y+4,z-4,AIR);
        if(heavy) put(x+side,y+3,z-4,AIR);
        put(corner,y+2,z-2,stairs(SPRUCE_STAIRS,Direction.SOUTH));
        put(x+side*2,y+2,z-4,SPRUCE_SLAB);
        // The ends of both beams still run back into intact walls.
        for(int u=1;u<=(heavy?1:2);u++) put(x+side*u,y+4,z-4,timber);
        for(int dz=heavy?0:-1;dz<=2;dz++) put(corner,y+4,z+dz,rafter);
        for(int u=ruin.edge[3];u<=2;u++) put(x+side*u,y+5,z-2,timber);
        put(x+side,y+6,z-2,tile);
        put(x+side*2,y+4,z-2,COBWEB);
        put(corner,y+3,z+(heavy?0:-1),COBWEB);

        // The fallen beam projects through the breach, resting on the buried furniture.
        put(x+side*2,y+1,z-3,roof);
        put(x+side*3,y+1,z-2,PRISMARINE_BRICKS);
        put(x+side*3,y+2,z-2,stairs(tilted,Direction.NORTH));
        for(int u=2;u<=(heavy?4:3);u++) put(x+side*u,y+2,z-3,timber);
        put(x+side*3,y+1,z-5,stairs(tilted,inward.getOpposite()));
        put(x+side,y+1,z-5,SPRUCE_SLAB);
        put(x+side*5,y+1,z-2,tile);
        if(heavy) {
            put(x+side*3,y+1,z-3,stairs(SPRUCE_STAIRS,inward));
            put(x+side*3,y+1,z-4,PRISMARINE_BRICKS);
            put(x+side*3,y+2,z-4,tile);
            put(x+side*2,y+1,z-5,MOSS_CARPET);
            put(x+side*5,y+1,z-3,stairs(DARK_OAK_STAIRS,inward));
            put(x+side*5,y+1,z,MOSS_CARPET);
            put(x+side,y+5,z-4,stairs(SPRUCE_STAIRS,inward));
            scatter(x+side*2,y+1,z-6,tile);
            scatter(x+side*4,y+1,z-6,SPRUCE_TRAPDOOR);
        }
    }

    private void scatter(int x,int y,int z,Block block) {
        if(!near(x,z,0)) return;
        var pos=new BlockPos(ox+x,oy+y,oz+z);
        if(world.isAir(pos) && world.getBlockState(pos.down()).isSolidBlock(world,pos.down())) put(x,y,z,block);
    }

    private void plaza() {
        for(int i=0;i<3;i++) rim(-12+i,0,-12+i,12-i,0,12-i,i==1?TEAL:TRIM);
        fill(-3,1,-3,3,1,3,POLISHED_DEEPSLATE);
        rim(-3,2,-3,3,2,3,COPPER);
        fill(-2,2,-2,2,2,2,WATER);
        fill(-1,2,-1,1,4,1,CHISELED_DEEPSLATE);
        for(int s:new int[]{-1,1}) {
            fill(s,5,0,s,7,0,TRIM);
            fill(2*s,8,0,2*s,10,0,COPPER);
            post(s*7,-7);
            post(s*7,7);
        }
        fill(-1,8,-1,1,10,1,TEAL);
        fill(-1,11,-1,1,13,1,CHISELED_TUFF);
        fill(-2,13,-2,2,13,2,COPPER);
        put(0,13,3,SHROOMLIGHT);
        fill(3,6,0,3,13,0,STRIPPED_SPRUCE_LOG);
        fill(1,14,0,5,14,0,IRON_BLOCK);
        put(5,13,0,IRON_BLOCK);
        // Nine inlaid tiles form a compass-oriented map. Right click for coordinates.
        for (var e: plan.sites.entrySet()) {
            if (e.getKey()==MINE) continue;
            int x=(e.getValue().getX()-ox)/plan.pitch,z=(e.getValue().getZ()-oz)/plan.pitch;
            put(x,1,7+z,e.getKey()==PLAZA?CityNode.MAP.block:e.getKey().boss()!=null?RED_GLAZED_TERRACOTTA:CYAN_GLAZED_TERRACOTTA);
        }
        put(0,2,7,CityNode.MAP.block);
        put(-6,1,0,CityNode.RESTORE.block);
        put(6,1,0,CityNode.LIFT.block);
        fill(5,12,-1,16,12,1,WOOD);
        put(6,12,0,CityNode.LIFT.block);
        ladder(-6,-11,5,0);
        put(-7,1,5,CityNode.LIFT.block);
        sign(-8,1,5,Text.literal("↓"),Text.translatable(MINE.key()),Text.literal("↓"));
        for(int x:new int[]{-5,5}) for(int z:new int[]{-10,10}) {
            fill(x,5,z,x,12,z,IRON_CHAIN);
            put(x,4,z,WAXED_COPPER_BULB);
        }
    }

    private void shaft() {
        if(top<=25 || !near(5,5,3)) return;
        rim(4,1,4,6,top-5,6,WALL);
        fill(5,1,5,5,top,5,AIR);
        ladder(5,1,5,top-5);
        rim(3,top-6,3,7,top-6,7,WOOD);
        for(int x:new int[]{3,7}) for(int z:new int[]{3,7}) fill(x,top-5,z,x,top-1,z,DARK_OAK_LOG);
        fill(3,top-1,3,7,top-1,7,TEAL);
        fill(4,top,4,6,top,6,COPPER);
        put(4,1,5,AIR);
        put(4,2,5,AIR);
        put(5,top-2,5,SHROOMLIGHT);
        put(5,top-5,6,AIR);
        put(5,top-4,6,AIR);
        sign(5,top-5,7,Text.literal("◆"),Text.translatable("city.caveborn.title"),Text.literal("↓"));
    }

    private void floodedTunnel() {
        int end=plan.pitch-8;
        fill(-3,-13,20,3,-7,end,TUFF_BRICKS);
        fill(-2,-11,22,2,-9,end-1,WATER);
        for(int z=24;z<end-2;z+=7) {
            for(int s:new int[]{-2,2}) fill(s,-11,z,s,-9,z,DARK_OAK_LOG);
            fill(-2,-8,z,2,-8,z,DARK_OAK_LOG);
            put(0,-12,z,SEA_LANTERN);
        }
        put(0,-11,end-1,ModBlocks.LOCKED_MINER_CRATE);
    }

    // The glass sits flush with the south wall. The door retains water even when open.
    static BlockState tunnelEntrance(int x,int y) {
        if(x!=0 || y==-9) return GLASS.getDefaultState();
        return WAXED_OXIDIZED_COPPER_DOOR.getDefaultState().with(DoorBlock.FACING,Direction.SOUTH)
            .with(DoorBlock.HALF,y==-11?DoubleBlockHalf.LOWER:DoubleBlockHalf.UPPER);
    }

    static Block pillarOre(int worldX,int worldZ) {
        return noiseAt(worldX,worldZ)%2==0?ModBlocks.VACUUMITE_ORE:ModBlocks.DEEPSLATE_TITANIUM_ORE;
    }

    private void mine() {
        fill(-21,-14,-21,21,-12,21,DEEPSLATE);
        rim(-21,-12,-21,21,-2,21,TUFF);
        fill(-20,-11,-20,20,-2,20,AIR);
        // Only the north-east corner overlaps the lake. Preserve headroom elsewhere.
        fill(19,-2,-20,20,-2,-15,DEEPSLATE);
        for(int x=-18;x<=18;x+=9) for(int z=-18;z<=18;z+=9) {
            if(Math.abs(x)<12 && Math.abs(z)<12) continue;
            fill(x-1,-11,z-1,x+1,-2,z+1,DEEPSLATE_BRICKS);
            fill(x-1,-8,z-1,x+1,-8,z+1,TEAL);
            put(x,-7,z+1,SHROOMLIGHT);
            put(x,-10,z+1,pillarOre(ox+x,oz+z));
        }
        fill(-20,-12,12,20,-12,16,WATER);
        fill(-2,-12,11,2,-12,17,WOOD);
        for(int x=-2;x<=2;x++) for(int y=-11;y<=-9;y++) put(x,y,21,tunnelEntrance(x,y));
        put(0,-11,8,CityNode.SUMMON.block);
        put(-7,-11,5,CityNode.LIFT.block);
        for(int x:new int[]{-5,5}) for(int z:new int[]{-10,10}) {
            fill(x,-7,z,x,-1,z,IRON_CHAIN);
            put(x,-8,z,WAXED_COPPER_BULB);
        }
        stash(-8,-11,8,MINE);
    }

    private void district(District d) {
        Block accent=switch(d) {
            case POWER, LAB -> TEAL;
            case HALL -> WAXED_CUT_COPPER;
            case BARRACKS -> RED_NETHER_BRICKS;
            case STATION -> DARK_PRISMARINE;
            default -> COPPER;
        };
        fill(-15,0,-13,15,0,13,WALL);
        fill(-14,1,-13,14,16,13,AIR);
        for(int i=-12;i<=12;i+=4) fill(i,0,-12,i,0,12,TRIM);
        for(int s:new int[]{-1,1}) {
            post(5*s,13);
            fill(13*s,1,-10,13*s,12,-10,accent);
            fill(13*s,1,10,13*s,12,10,accent);
            for(int z=-10;z<=10;z+=5) {
                fill(12*s,1,z,12*s,12,z,DARK_OAK_LOG);
                fill(12*s,10,z,12*s,10,z,SHROOMLIGHT);
            }
        }
        if(d==HOUSING) {
            for(int s:new int[]{-1,1}) for(int t:new int[]{-1,1})
                cottage(s*7,0,t*6,t<0 && s<0?Ruin.COLLAPSE:Ruin.NONE);
            // The district's tall lamp posts pass through the eaves and support their own lights.
            for(int s:new int[]{-1,1}) for(int z=-10;z<=10;z+=5) put(12*s,5,z,DARK_OAK_LOG);
            ladder(-12,1,0,7);
            fill(-11,-4,-1,-5,-1,4,AIR);
            fill(-12,-5,-2,-4,-5,5,WOOD);
            rim(-12,-5,-2,-4,-1,5,WALL);
            ladder(-9,-4,1,0);
            put(-6,-4,2,ModBlocks.LOCKED_MINER_CRATE);
            put(-10,-4,3,LANTERN);
            for(int x:new int[]{-5,5}) for(int z:new int[]{-10,10}) put(x,4,z,WAXED_COPPER_BULB);
        } else {
            rim(-12,1,-10,12,9,10,d==STATION?AIR:WALL);
            for(int s:new int[]{-1,1}) {
                for(int k=-10;k<=10;k+=5) {
                    fill(12*s,1,k,12*s,11,k,TRIM);
                    fill(k,1,10*s,k,11,10*s,TRIM);
                    if(k<10 && d!=STATION) {
                        fill(k+1,4,10*s,k+4,7,10*s,ORANGE_STAINED_GLASS);
                        fill(12*s,4,k+1,12*s,7,k+4,CYAN_STAINED_GLASS);
                    }
                }
                fill(-2,1,s*10,2,5,s*10,AIR);
                fill(s*12,1,-2,s*12,5,2,AIR);
                fill(-2,6,s*10,2,6,s*10,accent);
                fill(12*s,6,-2,12*s,6,2,accent);
                for (int a:new int[]{-1,1}) {
                    fill(7*s,8,6*a,7*s,13,6*a,IRON_CHAIN);
                    put(7*s,7,6*a,SHROOMLIGHT);
                    put(5*s,4,10*a,WAXED_COPPER_BULB);
                }
            }
            rim(-13,9,-11,13,10,11,accent);
            for(int i=0;i<5;i++) {
                int width=14-i*2;
                rim(-width,11+i,-12+i*2,width,11+i,12-i*2,i%2==1?TRIM:accent);
                rim(-width+1,11+i,-11+i*2,width-1,11+i,11-i*2,i%2==1?TRIM:accent);
            }
            fill(-5,15,-3,5,15,3,TINTED_GLASS);
            for(int i=-9;i<=9;i+=6) fill(i,10,-10,i,10,10,DARK_OAK_LOG);
            if (d==FOUNDRY || d==POWER) for(int s:new int[]{-1,1}) {
                fill(s*8-1,10,-6,s*8+1,19,-4,BRICKS);
                rim(s*8-2,18,-7,s*8+2,18,-3,TRIM);
                put(s*8,19,-5,CAMPFIRE);
            }
            furnish(d);
        }
        stash(-4,1,12,d);
        sign(4,1,12,Text.literal("— ◆ —"), Text.translatable(d.key()), Text.literal("— ◆ —"));
        if (d.boss()!=null) put(0,1,8,d==HALL?CityNode.GATE.block:CityNode.SUMMON.block);
        if(d!=HALL && d!=STATION && d!=HOUSING) {
            // Both ends meet solid walls, even when the opening crosses a chunk boundary.
            fill(12,1,-2,12,5,2,CityGate.Layout.EAST.bars);
            put(11,1,1,CityNode.DOOR.block.getDefaultState().with(CityGate.STEP,0));
        }
    }

    @FunctionalInterface
    interface RigPlacement {
        void place(int x, int y, int z, Block block, Block old);
    }

    // Keep the entire six-block pocket between the two guides free of roof beams.
    static void hallRig(RigPlacement place) {
        for (int side : new int[]{-1,1}) {
            for (int x=7; x<=11; x++) for (int y=1; y<=6; y++) {
                Block block = x<=9 ? POLISHED_BASALT : WALL;
                place.place(side*x,y,6,y==6 ? COPPER : block,IRON_BARS);
            }
            place.place(3*side,10,6,AIR,DARK_OAK_LOG);
            for (int z : new int[]{5,7}) for (int y=7; y<=12; y++)
                place.place(side*6,y,z,y==7 || y==12 ? COPPER : TRIM,AIR);
        }
        for (int x=-6; x<=6; x++) {
            boolean pulley=CityGate.chainColumn(x+6);
            place.place(x,13,6,pulley ? CHISELED_COPPER : TRIM,AIR);
            if (pulley) {
                for (int y=7; y<=12; y++) place.place(x,y,6,IRON_CHAIN,AIR);
                for (int z : new int[]{5,7}) {
                    place.place(x,13,z,CHISELED_COPPER,AIR);
                    place.place(x,12,z,OCHRE_FROGLIGHT,AIR);
                }
            }
        }
    }

    private void furnish(District d) {
        switch(d) {
            case POWER -> {
                fill(-3,1,-7,3,7,-4,CHISELED_COPPER);
                fill(-2,2,-4,2,5,-4,PRISMARINE_BRICKS);
                put(0,3,-4,SEA_LANTERN);
                put(0,1,-3,CityNode.GENERATOR.block);
                for(int i=0;i<8;i++) {
                    int x=i*2-7;
                    put(x,1,3,CityNode.BREAKER.block);
                    put(x,0,3,WAXED_COPPER_BULB);
                    sign(x,2,3,Text.literal(Integer.toString(i+1)),
                        Text.translatable(CityEvents.CIRCUITS.get(i).key()),Text.literal("◆"));
                }
            }
            case HALL -> {
                fill(-2,1,-9,2,1,-6,QUARTZ_BRICKS);
                fill(-2,2,-9,2,6,-9,GILDED_BLACKSTONE);
                fill(-1,2,-8,1,3,-7,RED_WOOL);
                fill(-1,1,-5,1,1,7,RED_CARPET);
                for(int s:new int[]{-1,1}) {
                    fill(s*2,2,-8,s*2,4,-7,COPPER);
                    for(int i=-6;i<=6;i+=6) {
                        fill(8*s-1,1,i-1,8*s+1,10,i+1,POLISHED_BASALT);
                        fill(8*s-1,6,i-1,8*s+1,6,i+1,COPPER);
                    }
                }
                fill(-12,1,-2,-12,5,2,WALL);
                fill(12,1,-2,12,5,2,WALL);
                fill(-2,1,-10,2,5,-10,WALL);
                hallRig((x,y,z,block,old) -> put(x,y,z,block));
                fill(-6,1,6,6,6,6,CityGate.Layout.HALL.bars);
                for(int k=-1;k<=1;k++) {
                    put(k*2,1,9,CityNode.SOCKET.block);
                    put(k*2,0,9,WAXED_COPPER_BULB);
                }
                put(0,2,-7,CityNode.TREASURE.block);
            }
            case LAB -> {
                for(int s:new int[]{-1,1}) for(int i=-6;i<=6;i+=6) {
                    int x=8*s;
                    fill(x-1,1,i-1,x+1,1,i+1,IRON_BLOCK);
                    fill(x-1,2,i-1,x+1,5,i+1,LIME_STAINED_GLASS);
                    fill(x,2,i,x,4,i,SLIME_BLOCK);
                    put(x,5,i,SEA_LANTERN);
                    put(x,1,i+2,BREWING_STAND);
                    put(x,1,i-2,BOOKSHELF);
                }
                for(int x:new int[]{-5,5}) put(x,1,-4,REDSTONE_LAMP);
                for(int x:new int[]{-3,3}) for(int z:new int[]{-3,3}) put(x,0,z,MAGMA_BLOCK);
            }
            case WAREHOUSE -> {
                for(int x:new int[]{-9,-6,6,9}) for(int z=-8;z<=6;z+=4) {
                    fill(x,1,z,x+1,2+noise(x,z)%3,z+1,SPRUCE_PLANKS);
                    put(x,1,z+2,BARREL);
                }
                put(0,1,-8,CityNode.VAULT.block);
                put(-8,1,8,ModBlocks.LOCKED_MINER_CRATE);
                put(9,1,8,ModBlocks.LOCKED_MINER_CRATE);
            }
            case BARRACKS -> {
                for(int s:new int[]{-1,1}) for(int z=-8;z<=8;z+=4) {
                    fill(s*7-1,1,z,s*7+1,1,z+1,RED_WOOL);
                    put(s*9,1,z,BARREL);
                    put(s*6,2,z,DARK_OAK_SLAB);
                }
                put(0,1,-6,SMITHING_TABLE);
                put(1,1,-6,ANVIL);
                put(-1,1,-6,GRINDSTONE);
                put(0,1,6,ModBlocks.LOCKED_MINER_CRATE);
            }
            case FOUNDRY -> {
                for(int s:new int[]{-1,1}) {
                    fill(-9,1,6*s,9,3,6*s,BRICKS);
                    for(int x=-8;x<=8;x+=4) {
                        put(x,2,6*s,BLAST_FURNACE);
                        put(x,4,6*s,CAMPFIRE);
                    }
                }
                fill(-8,0,-1,8,0,1,POLISHED_BLACKSTONE);
                for(int x=-8;x<=8;x+=2) put(x,0,0,IRON_BLOCK);
                put(-9,1,0,CityNode.CRUSHER.block);
                put(9,1,0,BARREL);
            }
            case STATION -> {
                for(int x:new int[]{-7,7}) {
                    fill(x-2,1,-5,x+2,1,-5,SPRUCE_STAIRS);
                    fill(x-2,1,4,x+2,1,4,SPRUCE_STAIRS);
                    put(x,1,7,CityNode.MAP.block);
                }
                fill(-4,1,12,4,6,12,AIR);
                fill(-5,0,11,5,0,17,WOOD);
            }
            default -> {}
        }
    }

    private void stash(int x,int y,int z,District d) {
        if(!near(x,z,0)) return;
        put(x,y,z,BARREL);
        if(world.getBlockEntity(cursor) instanceof Inventory inv) {
            inv.setStack(0,CityGear.journal(d));
            inv.setStack(2,new ItemStack(ModItems.RUSTED_MINER_KEY));
            inv.setStack(4,new ItemStack(Items.BREAD,5));
            inv.setStack(6,new ItemStack(ModItems.BRONZE_INGOT,2));
            inv.setStack(8,new ItemStack(Items.TORCH,12));
            if(d==HOUSING || d==BARRACKS || d==FOUNDRY || d==STATION)
                inv.setStack(12,new ItemStack(CityGear.FUSE));
            if(d==BARRACKS) inv.setStack(15,new ItemStack(CityGear.BOOTS));
            if(d==HOUSING) inv.setStack(15,new ItemStack(CityGear.PACK));
            if(d==STATION) {
                inv.setStack(15,new ItemStack(CityGear.HELMET));
                inv.setStack(16,new ItemStack(Items.MINECART));
            }
            if(d==LAB) inv.setStack(13,new ItemStack(ModItems.VACUUMITE_INGOT));
            if(d==POWER) inv.setStack(13,new ItemStack(CityGear.PICK));
            inv.markDirty();
        }
    }

    private void railway() {
        int t=plan.track;
        for(int s:new int[]{-1,1}) {
            fill(-t,0,s*t-1,t,0,s*t+1,WOOD);
            fill(s*t-1,0,-t,s*t+1,0,t,WOOD);
            fill(-t,1,s*t-1,t,3,s*t+1,AIR);
            fill(s*t-1,1,-t,s*t+1,3,t,AIR);
        }
        for(int s:new int[]{-1,1}) {
            for(int i=-t+1;i<t;i++) {
                boolean boost=i%6==0;
                BlockState rail=boost?POWERED_RAIL.getDefaultState():RAIL.getDefaultState();
                put(i,1,s*t,boost?rail.with(PoweredRailBlock.SHAPE,RailShape.EAST_WEST):rail.with(RailBlock.SHAPE,RailShape.EAST_WEST));
                put(s*t,1,i,rail);
                if (boost) {
                    put(i,0,s*t,CHISELED_DEEPSLATE);
                    put(s*t,0,i,CHISELED_DEEPSLATE);
                }
            }
            put(s*t,1,-t,RAIL.getDefaultState().with(RailBlock.SHAPE,s>0?RailShape.SOUTH_WEST:RailShape.SOUTH_EAST));
            put(s*t,1,t,RAIL.getDefaultState().with(RailBlock.SHAPE,s>0?RailShape.NORTH_WEST:RailShape.NORTH_EAST));
            for(int i:new int[]{-plan.pitch,0,plan.pitch}) {
                put(i,1,s*(t-2),CityNode.TRAIN.block);
                put(s*(t-2),1,i,CityNode.TRAIN.block);
            }
        }
        // A two-ended passing loop lets trains pull up to the station platform.
        fill(-10,0,t-5,10,0,t-2,WOOD);
        fill(-10,1,t-5,10,3,t-2,AIR);
        for(int i=-8;i<=8;i++) put(i,1,t-5,i%6==0?
            POWERED_RAIL.getDefaultState().with(PoweredRailBlock.SHAPE,RailShape.EAST_WEST):
            RAIL.getDefaultState().with(RailBlock.SHAPE,RailShape.EAST_WEST));
        for(int s:new int[]{-1,1}) {
            put(s*9,1,t-5,RAIL.getDefaultState().with(RailBlock.SHAPE,s>0?RailShape.SOUTH_WEST:RailShape.SOUTH_EAST));
            fill(s*9,1,t-4,s*9,1,t-1,RAIL);
            put(s*7,1,t-2,CityNode.SWITCH.block);
        }
        put(0,1,t-2,CityNode.TRAIN.block);
    }
}
