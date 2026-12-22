package ru.purpir.factory;

import net.minecraft.block.*;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import java.util.ArrayDeque;
import java.util.function.Function;

import static ru.purpir.factory.FactoryControls.*;

final class Workshop {
    static final IntProperty SYMBOL=IntProperty.of("symbol",0,72);
    static final IntProperty SLOT=IntProperty.of("room",0,19);
    static Block tile, console, passage, pilot;

    static void register() {
        tile=block("factory_tile",Tile::new);
        console=block("factory_console",Console::new);
        passage=block("factory_passage",Passage::new);
        pilot=block("factory_pilot",Pilot::new);
    }
    private static Block block(String id,Function<AbstractBlock.Settings,Block> maker) {
        var key=RegistryKey.of(RegistryKeys.BLOCK,Identifier.of("caveborn",id));
        return Registry.register(Registries.BLOCK,key,maker.apply(AbstractBlock.Settings.create().registryKey(key)
            .strength(-1,3600000).dropsNothing().pistonBehavior(PistonBehavior.BLOCK)
            .luminance(s->s.contains(Properties.LIT) && s.get(Properties.LIT) ? 14 : s.contains(SYMBOL) ? 11 : 2)));
    }

    private static final class Passage extends Block {
        Passage(Settings settings) { super(settings); }
        @Override protected ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,BlockHitResult hit) {
            if(world instanceof ServerWorld w) {
                var queue=new ArrayDeque<BlockPos>();
                queue.add(pos);
                while(!queue.isEmpty()) {
                    var p=queue.remove();
                    if(!w.getBlockState(p).isOf(this)) continue;
                    w.removeBlock(p,false);
                    w.spawnParticles(ParticleTypes.POOF,p.getX()+.5,p.getY()+.5,p.getZ()+.5,4,.2,.3,.2,.01);
                    for(var dir:net.minecraft.util.math.Direction.values()) queue.add(p.offset(dir));
                }
                w.playSound(null,pos,SoundEvents.BLOCK_PISTON_CONTRACT,SoundCategory.BLOCKS,1,.6f);
            }
            return ActionResult.SUCCESS;
        }
    }

    private static final class Tile extends Block {
        Tile(Settings s) { super(s); }
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) { b.add(SYMBOL); }
        @Override protected ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,BlockHitResult hit) {
            if(player instanceof ServerPlayerEntity p) interact(p,pos,false);
            return ActionResult.SUCCESS;
        }
        @Override public void onSteppedOn(World world,BlockPos pos,BlockState state,Entity entity) {
            int id=state.get(SYMBOL);
            if(entity instanceof ServerPlayerEntity p && !p.isSpectator() &&
                (id==Board.START || id==Board.EMPTY || id==Board.FINISH)) interact(p,pos,true);
        }
    }

    static class Pilot extends Block {
        Pilot(Settings s) { super(s); setDefaultState(getDefaultState().with(Properties.LIT,false)); }
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) { b.add(Properties.LIT); }
    }

    private static final class Console extends Pilot {
        Console(Settings s) { super(s); }
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) {
            super.appendProperties(b); b.add(SLOT);
        }
        @Override protected ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,BlockHitResult hit) {
            if(player instanceof ServerPlayerEntity p) {
                var room=at(p.getEntityWorld(),pos.north(5));
                if(room==null) return ActionResult.PASS;
                if(state.get(Properties.LIT)) room.progress(p);
                else {
                    if(player.isSneaking()) room.reset();
                    var key=room.plan.tasks.get(room.slot).id;
                    player.sendMessage(Text.translatable("bestiary.caveborn.topic.trial_"+key).formatted(Formatting.GOLD)
                        .append(Text.literal("  ")).append(Text.translatable("bestiary.caveborn.text.trial_"+key).formatted(Formatting.WHITE)),false);
                }
            }
            return ActionResult.SUCCESS;
        }
        @Override protected void scheduledTick(BlockState state,ServerWorld w,BlockPos pos,Random random) {
            var room=at(w,pos.north(5));
            if(room==null || state.get(Properties.LIT)) return;
            var board=room.read();
            if(board.playing()) {
                board.pulse(board.tiles[Board.at(0,2)]-58);
                room.write(board);
            }
        }
    }

    private final ServerWorld world;
    private final FactoryPlan plan;
    private final int slot;
    private final BlockPos center;
    private Workshop(ServerWorld world,FactoryPlan plan,int slot) {
        this.world=world; this.plan=plan; this.slot=slot; this.center=plan.room(slot);
    }

    static Workshop at(ServerWorld world,BlockPos center) {
        var state=world.getBlockState(center.south(5));
        if(!state.isOf(console)) return null;
        int slot=state.get(SLOT);
        var plan=new FactoryPlan(world.getSeed(),center.subtract(FactoryPlan.offset(slot)));
        return plan.tasks.containsKey(slot) ? new Workshop(world,plan,slot) : null;
    }

    // Workshop centres lie at multiples of 16. The upper and lower floors have independent consoles.
    private static void interact(ServerPlayerEntity player,BlockPos pos,boolean walking) {
        var w=player.getEntityWorld();
        BlockPos center=new BlockPos((pos.getX()+8)&~15,pos.getY(),(pos.getZ()+8)&~15);
        var state=w.getBlockState(center.south(5));
        if(!state.isOf(console) || state.get(Properties.LIT)) return;
        var room=at(w,center);
        if(room==null || walking!=(room.plan.tasks.get(room.slot)==Trial.BRIDGE)) return;
        var board=room.read();
        int i=Board.at(pos.getX()-center.getX(),pos.getZ()-center.getZ());
        if(i<0 || i>=121 || board.tiles[i]<0) return;
        board.play(i,player.isSneaking(),walking);
        if("mine".equals(board.message)) {
            w.spawnParticles(ParticleTypes.EXPLOSION,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,1,0,0,0,0);
            room.reset();
        } else room.write(board);
        if(!walking) click(w,pos);
        if(board.won) room.complete(player);
        else if("guess".equals(board.message)) {
            StringBuilder guess=new StringBuilder();
            for(int j=-3;j<=3;j+=2) guess.append(board.tiles[Board.at(j,0)]);
            player.sendMessage(Text.translatable("factory.caveborn.guess",guess.toString(),
                board.tiles[Board.at(-1,-2)],board.tiles[Board.at(2,-2)]),false);
        } else if(board.message!=null) player.sendMessage(Text.translatable("factory.caveborn."+board.message),true);
    }

    private Board read() {
        var board=plan.board(slot);
        for(int i=0;i<121;i++) if(board.tiles[i]>=0) {
            var s=world.getBlockState(center.add(Board.x(i),0,Board.z(i)));
            if(s.isOf(tile)) board.tiles[i]=s.get(SYMBOL);
        }
        return board;
    }
    private void write(Board board) {
        for(int i=0;i<121;i++) if(board.tiles[i]>=0) {
            var pos=center.add(Board.x(i),0,Board.z(i));
            var state=tile.getDefaultState().with(SYMBOL,board.tiles[i]);
            if(world.getBlockState(pos)!=state) world.setBlockState(pos,state,Block.NOTIFY_LISTENERS);
        }
        if(board.type==Trial.LASER) {
            board.trace();
            for(int i:board.ray) world.spawnParticles(ParticleTypes.END_ROD,center.getX()+Board.x(i)+.5,
                center.getY()+1.2,center.getZ()+Board.z(i)+.5,6,.12,.02,.12,.005);
        }
        if(board.playing()) world.scheduleBlockTick(center.south(5),console,5);
        if(board.note>=0) world.playSound(null,center,SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(),SoundCategory.BLOCKS,2,
            .6f+board.note*.23f);
    }

    void reset() {
        if(plan.tasks.get(slot)==Trial.FREIGHT) {
            new FactoryWings(world,plan,net.minecraft.util.math.BlockBox.create(center.add(-4,-1,-4),center.add(4,1,4))).freight(slot);
        } else write(plan.board(slot));
    }

    static int solved(ServerWorld w,FactoryPlan plan) {
        int count=0;
        for(int slot:plan.trials) {
            var state=w.getBlockState(plan.room(slot).south(5));
            if(state.isOf(console) && state.get(Properties.LIT)) count++;
        }
        return count;
    }

    private void progress(PlayerEntity player) {
        player.sendMessage(Text.translatable("factory.caveborn.progress",solved(world,plan),plan.trials.size()),true);
    }

    void complete(PlayerEntity player) {
        var pos=center.south(5);
        world.setBlockState(pos,world.getBlockState(pos).with(Properties.LIT,true));
        var lamp=plan.hub.add(plan.trials.indexOf(slot)*2-3,0,6);
        world.setBlockState(lamp,pilot.getDefaultState().with(Properties.LIT,true));
        world.playSound(null,pos,SoundEvents.BLOCK_BEACON_ACTIVATE,SoundCategory.BLOCKS,1,1.3f);
        if(solved(world,plan)==plan.trials.size()) {
            FactoryControls.open(world,plan.hub);
            player.sendMessage(Text.translatable("factory.caveborn.open"),true);
        } else progress(player);
    }
}
