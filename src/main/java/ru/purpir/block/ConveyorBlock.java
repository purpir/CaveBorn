package ru.purpir.block;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.*;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraft.world.block.WireOrientation;
import java.util.*;

public class ConveyorBlock extends Block {
    // Recompute each changed connected component once, including both halves of a cut.
    private static final Map<ServerWorld,Set<BlockPos>> dirty = new WeakHashMap<>();

    public ConveyorBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(Properties.ENABLED,false).with(Properties.HORIZONTAL_FACING,Direction.NORTH));
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(ConveyorBlock::refresh);
        // Chunk boundaries can divide a powered line while its other end is unloaded.
        ServerChunkEvents.CHUNK_LOAD.register((w,chunk)->{
            var at=chunk.getPos();
            int y=w.getBottomY();
            for (var section:chunk.getSectionArray()) {
                if (section.hasAny(s -> s.getBlock() instanceof ConveyorBlock)) {
                    for (int i=0;i<4096;i++) {
                        int dx=i&15, dy=i>>8, dz=(i>>4)&15;
                        if (section.getBlockState(dx,dy,dz).getBlock() instanceof ConveyorBlock)
                            enqueue(w,new BlockPos(at.getStartX()+dx,y+dy,at.getStartZ()+dz));
                    }
                }
                y+=16;
            }
        });
    }

    private static void enqueue(ServerWorld w,BlockPos pos) {
        dirty.computeIfAbsent(w,k->new HashSet<>()).add(pos.toImmutable());
    }

    public static void refresh(ServerWorld w) {
        var pending=dirty.remove(w);
        if (pending==null) return;
        var queue=new ArrayDeque<BlockPos>();
        var members=new ArrayList<BlockPos>();
        var seen=new HashSet<BlockPos>();
        for (var seed:pending) {
            if (!seen.add(seed)) continue;
            boolean live=false;
            members.clear();
            queue.add(seed);
            while (!queue.isEmpty()) {
                BlockPos p=queue.remove();
                if (!w.isChunkLoaded(p) || !(w.getBlockState(p).getBlock() instanceof ConveyorBlock)) continue;
                members.add(p);
                live |= w.isReceivingRedstonePower(p);
                for (var dir:Direction.Type.HORIZONTAL) {
                    var q=p.offset(dir);
                    if (seen.add(q)) queue.add(q);
                }
            }
            for (var p:members) {
                var state=w.getBlockState(p);
                if (state.get(Properties.ENABLED)!=live)
                    w.setBlockState(p,state.with(Properties.ENABLED,live),Block.NOTIFY_LISTENERS);
            }
        }
    }

    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING,Properties.ENABLED);
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(Properties.HORIZONTAL_FACING,ctx.getHorizontalPlayerFacing());
    }
    @Override protected void neighborUpdate(BlockState state,World world,BlockPos pos,Block source,WireOrientation orientation,boolean moved) {
        if (world instanceof ServerWorld w) enqueue(w,pos);
    }
    @Override protected void onBlockAdded(BlockState state,World world,BlockPos pos,BlockState old,boolean moved) {
        if (!old.isOf(this) && world instanceof ServerWorld w) enqueue(w,pos);
    }
    @Override protected void onStateReplaced(BlockState state,ServerWorld w,BlockPos pos,boolean moved) {
        for (var d:Direction.Type.HORIZONTAL) enqueue(w,pos.offset(d));
    }

    @Override public void onSteppedOn(World world,BlockPos pos,BlockState state,Entity entity) {
        if (!state.get(Properties.ENABLED) || entity.isSneaking()) return;
        var d=state.get(Properties.HORIZONTAL_FACING);
        var v=entity.getVelocity();
        if (entity instanceof ItemEntity) {
            // Centre loose items through corners instead of flinging them off the outside edge.
            double dx=pos.getX()+.5-entity.getX(), dz=pos.getZ()+.5-entity.getZ();
            entity.setVelocity(d.getOffsetX()==0 ? dx*.45 : d.getOffsetX()*.19,v.y,
                d.getOffsetZ()==0 ? dz*.45 : d.getOffsetZ()*.19);
        } else entity.setVelocity(v.x*.65+d.getOffsetX()*.115,v.y,v.z*.65+d.getOffsetZ()*.115);
    }

    @Override protected ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,BlockHitResult hit) {
        // Let builders extend a line or attach a lever without turning the existing segment.
        if (this==ModBlocks.CONVEYOR && player.getMainHandStack().getItem() instanceof net.minecraft.item.BlockItem)
            return ActionResult.PASS;
        if (world instanceof ServerWorld w) {
            var d=state.get(Properties.HORIZONTAL_FACING);
            w.setBlockState(pos,state.with(Properties.HORIZONTAL_FACING,
                player.isSneaking() ? d.rotateYCounterclockwise() : d.rotateYClockwise()));
            w.playSound(null,pos,SoundEvents.BLOCK_COPPER_BULB_TURN_ON,SoundCategory.BLOCKS,1,1);
        }
        return ActionResult.SUCCESS;
    }
}
