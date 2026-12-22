package ru.purpir.factory;

import net.minecraft.block.*;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.*;
import net.minecraft.world.StructureWorldAccess;
import java.util.SplittableRandom;

import static net.minecraft.block.Blocks.*;
import static ru.purpir.factory.FactoryControls.*;

final class FactoryHall {
    static final BlockState LADDER = Blocks.LADDER.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH);
    private final StructureWorldAccess world;
    private final BlockPos origin;
    private final BlockBox clip;
    private final SplittableRandom layout;

    FactoryHall(StructureWorldAccess world, BlockPos origin, BlockBox clip) {
        this.world = world;
        this.origin = origin;
        this.clip = clip;
        layout = new SplittableRandom(world.getSeed() ^ origin.asLong());
    }

    private void put(int x,int y,int z,BlockState state) {
        var p = origin.add(x,y,z);
        if (clip.contains(p)) world.setBlockState(p,state,Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
    }
    private void put(int x,int y,int z,Block block) { put(x,y,z,block.getDefaultState()); }
    private void fill(int x,int y,int z,int x2,int y2,int z2,Block b) {
        int left=Math.max(x,clip.getMinX()-origin.getX()), right=Math.min(x2,clip.getMaxX()-origin.getX());
        int back=Math.max(z,clip.getMinZ()-origin.getZ()), front=Math.min(z2,clip.getMaxZ()-origin.getZ());
        for (int i=left; i<=right; i++) for (int k=back; k<=front; k++) for (int j=y; j<=y2; j++) put(i,j,k,b);
    }

    void build(int approach) {
        var plan=new FactoryPlan(world.getSeed(),origin);
        // Resolve the complete layout in the same order for every chunk of the hall.
        fill(-15,-10,-15,15,0,15,DEEPSLATE_TILES);
        fill(-14,-9,-14,14,-2,14,AIR);
        fill(-15,1,-15,15,13,15,AIR);
        for (int x=-15; x<=15; x++) for (int z=-15; z<=15; z++) {
            int r = Math.max(Math.abs(x),Math.abs(z));
            if (r < 15) {
                put(x,-10,z,r==12 || r==4 ? YELLOW_TERRACOTTA : POLISHED_DEEPSLATE);
                if (r == 13 && (x+z)%4 == 0) put(x,-1,z,SEA_LANTERN);
                if (r == 4 && (x+z)%4 == 0 || r==0) put(x,-1,z,OCHRE_FROGLIGHT);
                if (r == 4 && (x==0 || z==0)) put(x,-10,z,OCHRE_FROGLIGHT);
            }
            if (r==14) {
                int t = Math.abs(x)==14 ? z : x;
                boolean pier = t%5==0 || Math.abs(t)==14;
                for (int y=1; y<=9; y++) {
                    if (z==14 && Math.abs(x)<=2 && y<=5) continue;
                    Block material = pier ? POLISHED_BASALT : y<=2 ? DEEPSLATE_BRICKS :
                        y>=4 && y<=7 && Math.abs(t)%5!=1 ? (layout.nextInt(7)==0 ? AIR : GRAY_STAINED_GLASS)
                        : layout.nextInt(8)==0 ? GRANITE : BRICKS;
                    put(x,y,z,material);
                }
            }
            if (r==15) put(x,0,z,CRACKED_DEEPSLATE_BRICKS);
            else put(x,0,z,layout.nextInt(8)==0 ? CRACKED_STONE_BRICKS : SMOOTH_STONE);
            int roof = switch(plan.style) {
                case 1 -> 10 + (Math.abs(x)<=5 ? 4 : 0);
                case 2 -> 10 + Math.floorMod(x+15,6)/2;
                case 3 -> 10 + Math.max(0,(14-Math.abs(z))/3);
                default -> 10 + Math.max(0,(14-Math.abs(x))/4);
            };
            if(plan.style==1 && Math.abs(x)==5) fill(x,10,z,x,13,z,GRAY_STAINED_GLASS);
            if(plan.style==2 && Math.floorMod(x+15,6)==5) put(x,11,z,GRAY_STAINED_GLASS);
            if (Math.abs(z)==14 || Math.abs(x)==14) fill(x,10,z,x,roof,z,BRICKS);
            if (layout.nextInt(19)!=0 || Math.abs(x)<9 || r>=14)
                put(x,roof,z,Math.abs(x)==2 ? GRAY_STAINED_GLASS :
                    layout.nextInt(4)==0 ? WAXED_OXIDIZED_CUT_COPPER : WAXED_WEATHERED_CUT_COPPER);
        }
        // Open loading bay with a stepped apron and hazard stripes.
        for (int z=14; z<=21; z++) {
            int h = Math.round(approach * Math.max(0,z-16)/5f);
            fill(-3,h+1,z,3,h+5,z,AIR);
            fill(-3,-7,z,3,h,z,STONE_BRICKS);
            for (int x=-3; x<=3; x++) put(x,h,z,z==14 ? stripe(x) : SMOOTH_STONE);
            if (z>15) for (int x : new int[]{-3,3}) put(x,h+1,z,DEEPSLATE_TILE_SLAB);
        }
        fill(-4,6,14,4,6,16,WAXED_WEATHERED_CUT_COPPER);
        for (int x=-4; x<=4; x++) put(x,6,16,stripe(x));
        for (int x : new int[]{-4,4}) {
            fill(x,0,15,x,5,15,POLISHED_BASALT);
            put(x,4,16,OCHRE_FROGLIGHT);
        }
        for (int x=-2;x<=2;x++) for (int y=7;y<=11;y++) {
            int radius=x*x+(y-9)*(y-9);
            if (radius<=5) put(x,y,15,radius==0 ? CHISELED_COPPER :
                radius<=2 ? COPPER_GRATE : POLISHED_BLACKSTONE_BRICKS);
        }
        for (int z : new int[]{-10,-5,0,5,10}) {
            fill(-14,9,z,14,9,z,DEEPSLATE_TILE_SLAB);
            for (int x : new int[]{-6,6}) {
                fill(x,7,z,x,8,z,IRON_CHAIN);
                put(x,6,z,SHROOMLIGHT);
            }
        }
        for (int side : new int[]{-1,1}) {
            // Ruined stacks, horizontal steam headers and furnaces along the back wall.
            int cx = side*11;
            int top = layout.nextInt(17,24);
            fill(cx-1,1,-12,cx+1,top,-10,BRICKS);
            for (int y=3; y<=top; y+=5) fill(cx-1,y,-12,cx+1,y,-10,POLISHED_BLACKSTONE_BRICKS);
            fill(cx,2,-11,cx,top,-11,AIR);
            put(cx,top,-10,AIR);
            for (int i=1; i<=10; i++) {
                put(i*side,4,-11,i%3==0 ? WAXED_OXIDIZED_COPPER : WAXED_EXPOSED_COPPER);
                put(i*side,1,-12,BLAST_FURNACE.getDefaultState().with(Properties.HORIZONTAL_FACING,Direction.SOUTH));
                put(i*side,2,-12,DEEPSLATE_BRICKS);
                if (i%3==0) fill(i*side,2,-11,i*side,3,-11,WAXED_OXIDIZED_COPPER);
            }
            for (int z=-8; z<=10; z++) {
                if (z==0) put(cx,-1,z,REDSTONE_BLOCK);
                put(cx,0,z,ru.purpir.block.ModBlocks.CONVEYOR.getDefaultState().with(Properties.ENABLED,true).with(Properties.HORIZONTAL_FACING,
                    side==1 ? Direction.NORTH : Direction.SOUTH));
                if (z%4==0) {
                    fill(side*13,1,z,side*13,3,z,CHISELED_COPPER);
                    put(side*12,1,z,COBWEB);
                }
            }
            // Breakable cover in the pit, clear lanes to each repair pad.
            for (int z : new int[]{-7,7}) {
                fill(side*7,-9,z,side*7,-5,z,TUFF_BRICKS);
                put(side*7,-7,z,CHISELED_COPPER);
                put(side*10,-10,z,SEA_LANTERN);
                put(side*7,-2,z,SEA_LANTERN);
            }
            for (int i=-12; i<=12; i+=4) {
                fill(side*14,-9,i,side*14,-2,i,POLISHED_BASALT);
                put(side*14,-6,i,OCHRE_FROGLIGHT);
                fill(i,-9,side*14,i,-2,side*14,POLISHED_BASALT);
                put(i,-6,side*14,OCHRE_FROGLIGHT);
            }
        }
        for (int i=-2; i<=2; i++) {
            put(i,0,SHAFT+1,stripe(i));
            put(i,0,SHAFT-1,stripe(i));
        }
        fill(0,-9,SHAFT+1,0,0,SHAFT+1,POLISHED_DEEPSLATE);
        for (int y=-9; y<0; y++) put(0,y,SHAFT,LADDER);
        put(0,0,SHAFT,HATCH.block);
        put(0,-9,-6,POLISHED_BASALT);
        put(0,-8,-6,STARTER.block);
        productionLine(plan.style);
        new FactoryWings(world,plan,clip).build();
    }

    private void productionLine(int style) {
        switch(style) {
            case 0 -> { // Rail-mounted bridge crane with a suspended pallet
                for(int x:new int[]{-8,8}) {
                    for(int z:new int[]{-6,5}) fill(x,1,z,x,7,z,POLISHED_BASALT);
                    fill(x,7,-9,x,7,8,YELLOW_TERRACOTTA);
                    fill(x,8,-9,x,8,8,DEEPSLATE_TILE_SLAB);
                }
                for(int x=-8;x<=8;x++) put(x,7,-2,stripe(x));
                fill(-2,6,-3,2,6,-1,YELLOW_CONCRETE);
                for(int x:new int[]{-1,1}) fill(x,4,-2,x,5,-2,IRON_CHAIN);
                fill(-1,3,-3,1,3,-1,DARK_OAK_SLAB);
                fill(-1,4,-3,1,4,-3,STRIPPED_SPRUCE_LOG);
            }
            case 1 -> { // Water treatment works with an elevated cistern
                for(int x:new int[]{-4,4}) for(int z:new int[]{-4,4})
                    fill(x,1,z,x,16,z,POLISHED_BASALT);
                for(int x=-6;x<=6;x++) for(int z=-6;z<=6;z++) {
                    int r=x*x+z*z;
                    if(r>40) continue;
                    put(x,16,z,DEEPSLATE_TILES);
                    put(x,22,z,WAXED_OXIDIZED_CUT_COPPER);
                    if(r>=28) for(int h=17;h<=21;h++)
                        put(x,h,z,h==19 ? POLISHED_BLACKSTONE_BRICKS : WAXED_WEATHERED_CUT_COPPER);
                    else fill(x,17,z,x,21,z,WATER);
                }
                for(int side:new int[]{-1,1}) {
                    fill(side*5,0,-6,side*5,0,4,CYAN_STAINED_GLASS);
                    fill(side*5,-1,-6,side*5,-1,4,SEA_LANTERN);
                    fill(side*5,1,-6,side*5,7,-6,WAXED_WEATHERED_CUT_COPPER);
                }
            }
            case 2 -> { // Smelter: three crucibles and a guarded pouring channel
                for(int x:new int[]{-6,0,6}) {
                    fill(x-2,1,-6,x+2,3,-2,POLISHED_BLACKSTONE_BRICKS);
                    fill(x-1,3,-5,x+1,3,-3,MAGMA_BLOCK);
                    fill(x-1,2,-2,x+1,2,-2,SHROOMLIGHT);
                    fill(x-1,5,-5,x+1,6,-3,DEEPSLATE_TILES);
                    fill(x,7,-4,x,17,-4,BRICKS);
                    put(x,18,-4,CHISELED_TUFF);
                }
                fill(-8,0,0,8,0,0,ORANGE_STAINED_GLASS);
                fill(-8,-1,0,8,-1,0,SHROOMLIGHT);
            }
            case 3 -> { // Turbine gallery with a pair of tall induction coils
                for(int x:new int[]{-6,6}) {
                    for(int h=1;h<=8;h++) {
                        int r=h%2==0 ? 2 : 1;
                        fill(x-r,h,-r,x+r,h,r,h%2==0 ? WAXED_EXPOSED_CUT_COPPER : SEA_LANTERN);
                    }
                    fill(x,9,0,x,17,0,POLISHED_BASALT);
                    for(int h=18;h<=22;h++) {
                        int width=h%2==0 ? 2 : 0;
                        fill(x-width,h,-width,x+width,h,width,h%2==0 ? COPPER_GRATE : SEA_LANTERN);
                    }
                    put(x,23,0,END_ROD);
                }
            }
        }
    }

    private Block stripe(int i) { return i%2==0 ? YELLOW_CONCRETE : BLACK_CONCRETE; }

}
