package ru.purpir.factory;

import net.minecraft.block.*;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.*;
import net.minecraft.world.StructureWorldAccess;
import ru.purpir.block.ModBlocks;
import java.util.SplittableRandom;

import static net.minecraft.block.Blocks.*;
import static ru.purpir.factory.FactoryControls.*;

final class FactoryWings {
    private static final Block[] WALLS={BRICKS, TUFF_BRICKS, DEEPSLATE_BRICKS, STONE_BRICKS};
    private static final Block[] ROOFS={WAXED_OXIDIZED_CUT_COPPER, DARK_PRISMARINE, POLISHED_BLACKSTONE_BRICKS, RED_NETHER_BRICKS};
    private final StructureWorldAccess world;
    private final FactoryPlan plan;
    private final BlockBox clip;
    private BlockPos origin;

    FactoryWings(StructureWorldAccess w,FactoryPlan plan,BlockBox clip) {
        this.world=w; this.plan=plan; this.clip=clip;
    }
    private void put(int x,int y,int z,BlockState s) {
        BlockPos p=origin.add(x,y,z);
        if(clip.contains(p)) world.setBlockState(p,s,Block.NOTIFY_LISTENERS|Block.FORCE_STATE);
    }
    private void put(int x,int y,int z,Block block) { put(x,y,z,block.getDefaultState()); }
    private void fill(int x,int y,int z,int u,int v,int t,Block block) {
        int left=Math.max(x,clip.getMinX()-origin.getX()),right=Math.min(u,clip.getMaxX()-origin.getX());
        int back=Math.max(z,clip.getMinZ()-origin.getZ()),front=Math.min(t,clip.getMaxZ()-origin.getZ());
        if(left>right || back>front) return;
        for(int i=left;i<=right;i++) for(int k=back;k<=front;k++) for(int j=y;j<=v;j++) put(i,j,k,block);
    }

    void build() {
        for(int slot:plan.rooms) {
            origin=plan.room(slot);
            if(!clip.intersectsXZ(origin.getX()-8,origin.getZ()-8,origin.getX()+8,origin.getZ()+8)) continue;
            shell(slot);
            details(slot);
            if(plan.tasks.containsKey(slot)) trial(slot);
            else furnish(slot);
        }
        // Cut doorways after both of their rooms have been generated, regardless of chunk order.
        for(int slot:plan.rooms) {
            origin=plan.room(slot);
            if(plan.links.contains(slot)) {
                BlockPos diff=plan.room(slot+1).subtract(origin);
                door(Integer.signum(diff.getX()),Integer.signum(diff.getZ()),plan.secrets.contains(slot),false);
            }
            if(plan.entrances.contains(slot)) {
                int dx=Math.abs(FactoryPlan.X[slot])==24 ? -Integer.signum(FactoryPlan.X[slot]) : 0;
                door(dx,dx==0 ? 1 : 0,plan.secrets.contains(20+slot),true);
            }
            if(slot<10 && plan.rooms.contains(slot+10)) {
                fill(-6,1,7,-6,10,7,POLISHED_BASALT);
                for(int y=1;y<=10;y++) put(-6,y,6,FactoryHall.LADDER);
                put(-6,0,6,YELLOW_CONCRETE);
                put(-5,9,6,YELLOW_CONCRETE);
            }
        }
        origin=plan.hub;
        for(int i=0;i<plan.trials.size();i++) put(i*2-3,0,6,Workshop.pilot);
    }

    private void shell(int slot) {
        var random=new SplittableRandom(plan.key(slot));
        int height=plan.rooms.contains(slot+10) ? 9 : random.nextInt(7,11);
        boolean pitched=random.nextBoolean() && !plan.rooms.contains(slot+10);
        if(slot<10) fill(-8,-10,-8,8,-1,8,DEEPSLATE_BRICKS);
        fill(-8,0,-8,8,0,8,POLISHED_ANDESITE);
        fill(-7,1,-7,7,height+2,7,AIR);
        for(int i=-8;i<=8;i++) for(int j=-8;j<=8;j++) {
            int roof=height+(pitched ? (8-Math.abs(i))/3 : 0);
            if(Math.abs(i)==8 || Math.abs(j)==8) {
                int t=Math.abs(i)==8 ? Math.abs(j) : Math.abs(i);
                for(int y=1;y<roof;y++) {
                    Block wall=t==0 || t==4 || t==8 ? POLISHED_BASALT : y<=2 ? DEEPSLATE_TILES :
                        y>=4 && y<=5 ? (random.nextInt(9)==0 ? AIR : GRAY_STAINED_GLASS)
                        : WALLS[plan.style];
                    put(i,y,j,wall);
                }
            }
            put(i,roof,j,Math.abs(i)==2 && Math.abs(j)<6 ? TINTED_GLASS : ROOFS[plan.style]);
            if(Math.max(Math.abs(i),Math.abs(j))==6)
                put(i,0,j,(i+j)%3==0 ? CRACKED_STONE_BRICKS : DEEPSLATE_TILES);
        }
        if(!plan.rooms.contains(slot+10) && random.nextBoolean()) {
            int top=height+random.nextInt(2,5);
            fill(4,height,4,6,top,6,WAXED_EXPOSED_CUT_COPPER);
            fill(4,top,4,6,top,6,DEEPSLATE_BRICKS);
            put(5,top,5,BLACK_CONCRETE);
        }
    }

    private void details(int slot) {
        for(int side:new int[]{-1,1}) {
            fill(side*5,6,-7,side*5,6,7,POLISHED_BLACKSTONE_SLAB);
            for(int z:new int[]{-4,4}) {
                put(side*5,5,z,IRON_CHAIN);
                put(side*5,4,z,plan.style%2==0 ? SHROOMLIGHT : SEA_LANTERN);
            }
            fill(side*7,1,-7,side*7,3,-7,CHISELED_COPPER);
            put(side*6,1,-7,COBWEB);
            put(side*6,1,7,COBWEB);
        }
        if(slot<10 && plan.rooms.contains(slot+10)) put(-6,1,7,POLISHED_BASALT);
    }

    private void door(int dx,int dz,boolean secret,boolean hub) {
        int last=hub ? 12 : 9;
        for(int dist=7;dist<=last;dist++) for(int k=-2;k<=2;k++) {
            int x=dx*dist+dz*k, z=dz*dist+dx*k;
            if(dist==8 || hub && dist<=10) put(x,0,z,Math.abs(k)==2 ? BLACK_CONCRETE : SMOOTH_STONE);
            for(int h=1;h<=4;h++) {
                Block b=AIR;
                if(dist==8) {
                    if(Math.abs(k)==2 || h==4) b=secret ? WAXED_OXIDIZED_CUT_COPPER : POLISHED_BASALT;
                    else if(secret) b=Workshop.passage;
                }
                put(x,h,z,b);
            }
            if(dist==8 && k==0) put(x,4,z,secret ? CHISELED_COPPER : OCHRE_FROGLIGHT);
        }
    }

    private void furnish(int slot) {
        int archive=plan.archives.indexOf(slot);
        int theme=(int)Math.floorMod(plan.key(slot)>>>32,7);
        switch(theme) {
            case 0 -> { // Boiler room
                for(int x:new int[]{-4,4}) {
                    fill(x-1,1,-3,x+1,4,3,WAXED_EXPOSED_COPPER);
                    for(int z=-3;z<=3;z+=3) {
                        fill(x-1,3,z,x+1,3,z,DEEPSLATE_TILES);
                        put(x,5,z,COPPER_GRATE);
                        put(x-Integer.signum(x),1,z,BLAST_FURNACE);
                    }
                }
            }
            case 1 -> { // Records
                for(int x:new int[]{-5,-2,2,5}) {
                    fill(x,1,-4,x,3,1,BOOKSHELF);
                    put(x,1,2,LECTERN);
                    put(x,4,-3,COBWEB);
                }
            }
            case 2 -> { // Coolant pools
                for(int x:new int[]{-4,4}) {
                    fill(x-1,0,-4,x+1,0,4,WAXED_OXIDIZED_COPPER);
                    fill(x,-1,-3,x,-1,3,SEA_LANTERN);
                    fill(x,0,-3,x,0,3,WATER);
                    fill(x,1,-4,x,5,-4,IRON_BLOCK);
                }
            }
            case 3 -> { // Loading dock
                for(int z:new int[]{-3,3}) {
                    for(int i=-5;i<=5;i++) put(i,0,z,ModBlocks.CONVEYOR.getDefaultState()
                        .with(Properties.HORIZONTAL_FACING,z<0 ? Direction.WEST : Direction.EAST).with(Properties.ENABLED,true));
                    put(0,-1,z,REDSTONE_BLOCK);
                    fill(-6,1,z,-6,2,z,HAY_BLOCK); put(6,1,z,COMPOSTER);
                }
            }
            case 4 -> {
                for(int x:new int[]{-4,4}) for(int z:new int[]{-4,0,4}) {
                    put(x,1,z,SMITHING_TABLE); put(x,2,z,CHIPPED_ANVIL);
                    put(x-1,1,z,CRAFTING_TABLE);
                }
            }
            case 5 -> {
                for(int x:new int[]{-3,3}) {
                    fill(x-1,1,-3,x+1,4,-1,CYAN_STAINED_GLASS);
                    fill(x,1,-2,x,4,-2,SEA_LANTERN);
                    fill(x-1,5,-3,x+1,5,-1,POLISHED_ANDESITE);
                    put(x,1,2,BREWING_STAND); put(x,0,2,CHISELED_COPPER);
                }
            }
            default -> {
                for(int i=-4;i<=4;i+=2) {
                    fill(-5,1,i,-3,1,i,DARK_OAK_SLAB);
                    fill(3,1,i,5,1,i,DARK_OAK_SLAB);
                    put(-6,1,i,JUKEBOX);
                }
            }
        }
        var barrel=origin.add(6,1,6);
        put(6,1,6,BARREL);
        if(clip.contains(barrel) && world.getBlockEntity(barrel) instanceof Inventory inv) {
            inv.setStack(4,new ItemStack(Items.COPPER_INGOT,2+theme));
            inv.setStack(11,new ItemStack(Items.REDSTONE,3));
            if(slot>=10) inv.setStack(16,new ItemStack(Items.IRON_INGOT,3));
        }
        if(archive>=0) {
            // Large colour-coded number on a plinth, away from the travel lanes.
            fill(-1,1,3,1,2,3,DEEPSLATE_TILES);
            put(-1,2,3,Workshop.tile.getDefaultState().with(Workshop.SYMBOL,Board.RED+archive));
            put(0,2,3,Workshop.tile.getDefaultState().with(Workshop.SYMBOL,plan.digit(archive)));
            put(1,2,3,Workshop.tile.getDefaultState().with(Workshop.SYMBOL,Board.RED+archive));
        }
    }

    private void trial(int slot) {
        Trial type=plan.tasks.get(slot);
        for(int x=-5;x<=5;x++) {
            put(x,0,5,x%2==0 ? YELLOW_CONCRETE : BLACK_CONCRETE);
            put(x,0,-6,DEEPSLATE_TILES);
        }
        // A suspended gantry and machinery specific to each work area.
        Block device=switch(type) {
            case FREIGHT, FORKLIFT -> PISTON;
            case LASER, ICE -> SEA_LANTERN;
            case ECHO -> NOTE_BLOCK;
            case CIRCUIT, SWITCHBOARD -> COPPER_BULB;
            case ARCHIVE, SAFE -> CHISELED_BOOKSHELF;
            case MINES, BRIDGE -> CRACKED_DEEPSLATE_TILES;
            case TOWERS, SLIDER -> CHISELED_TUFF;
            case LOOM -> LOOM;
            case SCALES -> ANVIL;
        };
        for(int x:new int[]{-6,6}) for(int z:new int[]{-4,4}) {
            put(x,1,z,POLISHED_BASALT); put(x,2,z,device); put(x,3,z,IRON_CHAIN);
        }
        for(int side:new int[]{-1,1}) {
            for(int i=-4;i<=4;i++) {
                if(Math.abs(i)<2) continue;
                int x=side*6;
                switch(type) {
                    case ICE -> {
                        put(x,0,i,BLUE_ICE);
                        fill(x+side,1,i,x+side,Math.abs(i),i,PACKED_ICE);
                    }
                    case LASER -> {
                        fill(x+side,1,i,x+side,3,i,RED_STAINED_GLASS);
                        put(x+side,4,i,SEA_LANTERN);
                    }
                    case CIRCUIT, SCALES -> {
                        fill(i,1,side*7,i,2,side*7,CHISELED_COPPER);
                        put(i,3,side*7,WAXED_OXIDIZED_CUT_COPPER);
                    }
                    case ARCHIVE, SAFE, LOOM -> {
                        fill(x+side,1,i,x+side,3,i,type==Trial.ARCHIVE ? BOOKSHELF :
                            type==Trial.SAFE ? POLISHED_BLACKSTONE_BRICKS : STRIPPED_DARK_OAK_LOG);
                        put(x+side,4,i,COPPER_GRATE);
                    }
                    case BRIDGE, MINES -> {
                        put(i,0,side*6,i%2==0 ? YELLOW_CONCRETE : BLACK_CONCRETE);
                        put(side*6,0,i,i%2==0 ? YELLOW_CONCRETE : BLACK_CONCRETE);
                    }
                    default -> put(x+side,1,i,device);
                }
            }
        }
        put(0,0,5,Workshop.console.getDefaultState().with(Workshop.SLOT,slot));
        if(type==Trial.FREIGHT) freight(slot);
        else {
            var board=plan.board(slot);
            for(int i=0;i<121;i++) if(board.tiles[i]>=0)
                put(Board.x(i),0,Board.z(i),Workshop.tile.getDefaultState().with(Workshop.SYMBOL,board.tiles[i]));
        }
    }

    void freight(int slot) {
        origin=plan.room(slot);
        var layout=new SplittableRandom(plan.key(slot));
        put(-2,-1,-2,REDSTONE_BLOCK);
        put(-3,0,-2,DISPATCH.block);
        put(3,0,2,RECEIVER.block);
        // Reserve a winding route, varying its turns and orientation. Leave gaps only outside it.
        int[] turns = {0,layout.nextInt(2,5),layout.nextInt(2),layout.nextInt(3,5),layout.nextInt(3),4};
        boolean transpose = layout.nextBoolean();
        int[] route = new int[25];
        int length = 0;
        for (int row=0; row<5; row++) {
            for (int col=turns[row];;col+=row%2==0 ? 1 : -1) {
                route[length++] = transpose ? col*5+row : row*5+col;
                if (col==turns[row+1]) break;
            }
        }
        int a = route[layout.nextInt(2,length/2)], b = route[layout.nextInt(length/2+1,length-1)];
        boolean[] reserved = new boolean[25];
        for (int i=0;i<length;i++) reserved[route[i]]=true;
        for (int i=0; i<25; i++) {
            if (!reserved[i] && layout.nextInt(3)!=0) {
                put(-2+i%5,0,-2+i/5,CHISELED_COPPER);
                continue;
            }
            var part = i==a || i==b ? CHECKPOINT : BELT;
            var direction = i==24 ? Direction.NORTH : Direction.fromHorizontalQuarterTurns(layout.nextInt(4));
            put(-2+i%5,0,-2+i/5,part.block.getDefaultState().with(Properties.HORIZONTAL_FACING,direction).with(Properties.ENABLED,true));
        }

    }
}
