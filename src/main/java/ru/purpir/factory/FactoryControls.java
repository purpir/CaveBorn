package ru.purpir.factory;

import net.minecraft.block.*;
import net.minecraft.block.piston.PistonBehavior;
import ru.purpir.block.ConveyorBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import java.util.*;

enum FactoryControls {
    BELT, CHECKPOINT, DISPATCH, RECEIVER, CONTACT, DIAGONAL, HATCH, STARTER;

    Block block;
    static final int SHAFT = 9;

    static void register() {
        Workshop.register();
        for (var part : values()) {
            var id = Identifier.of("caveborn", "factory_" + part.name().toLowerCase(Locale.ROOT));
            var key = RegistryKey.of(RegistryKeys.BLOCK, id);
            var settings = AbstractBlock.Settings.create().registryKey(key).strength(-1, 3600000)
                .dropsNothing().pistonBehavior(PistonBehavior.BLOCK)
                .luminance(s -> s.contains(Properties.LIT) && s.get(Properties.LIT) ? 14 : 4);
            part.block = Registry.register(Registries.BLOCK, key,
                part == BELT || part == CHECKPOINT ? new Belt(settings) : new Panel(part, settings));
        }
    }

    private static class Belt extends ConveyorBlock {
        Belt(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(Properties.POWERED,false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder);
            builder.add(Properties.POWERED);
        }
        @Override protected void scheduledTick(BlockState state, ServerWorld w, BlockPos pos,
                                               net.minecraft.util.math.random.Random random) {
            w.setBlockState(pos,state.cycle(Properties.POWERED),Block.NOTIFY_LISTENERS);
            if (!state.get(Properties.POWERED)) {
                w.scheduleBlockTick(pos,this,3);
                w.spawnParticles(ParticleTypes.ELECTRIC_SPARK,pos.getX()+.5,pos.getY()+1.2,pos.getZ()+.5,4,.1,.1,.1,.01);
            }
        }
    }

    private static class Panel extends Block {
        private final FactoryControls kind;
        Panel(FactoryControls kind, Settings settings) {
            super(settings);
            this.kind = kind;
            setDefaultState(getDefaultState().with(Properties.LIT, false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.LIT);
        }
        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
            if (world instanceof ServerWorld w) {
                if (kind==DISPATCH) {
                    var room=Workshop.at(w,pos.add(3,0,2));
                    if (room!=null) {
                        if (w.getBlockState(pos.add(3,0,7)).get(Properties.LIT)) {
                            player.sendMessage(Text.translatable("factory.caveborn.received"),true);
                            return ActionResult.SUCCESS;
                        }
                        String status=dispatch(w,pos);
                        if (status.equals("delivered")) room.complete(player);
                        else player.sendMessage(Text.translatable("factory.caveborn."+status),true);
                        return ActionResult.SUCCESS;
                    }
                }
                if(kind==HATCH && modern(w,pos.north(SHAFT))) {
                    var plan=new FactoryPlan(w.getSeed(),pos.north(SHAFT));
                    player.sendMessage(Text.translatable("factory.caveborn.progress",Workshop.solved(w,plan),plan.trials.size()),true);
                    return ActionResult.SUCCESS;
                }
                String message = switch (kind) {
                    case DISPATCH -> dispatch(w, pos);
                    case RECEIVER -> state.get(Properties.LIT) ? "received" : "route";
                    case CONTACT, DIAGONAL -> toggle(w, pos, kind);
                    case HATCH -> "locked";
                    case STARTER -> start(w, pos);
                    default -> throw new IllegalStateException();
                };
                player.sendMessage(Text.translatable("factory.caveborn." + message), true);
            }
            return ActionResult.SUCCESS;
        }
    }

    static void click(ServerWorld world, BlockPos pos) {
        world.playSound(null, pos, SoundEvents.BLOCK_COPPER_BULB_TURN_ON, SoundCategory.BLOCKS, 1, 1);
    }

    // Older factories have just two fixed controls, without the workshop pilot lights.
    private static boolean modern(ServerWorld w,BlockPos hub) {
        return w.getBlockState(hub.add(-3,0,6)).isOf(Workshop.pilot);
    }
    static String dispatch(ServerWorld w, BlockPos start) {
        BlockPos exit = start.add(6,0,4);
        if (!w.getBlockState(exit).isOf(RECEIVER.block)) return "route";
        BlockPos center = start.add(9,0,2);
        boolean workshop=Workshop.at(w,start.add(3,0,2))!=null;
        if (w.getBlockState(exit).get(Properties.LIT)) return allLit(w,center) ? "open" : "delivered";
        Set<BlockPos> visited = new HashSet<>();
        BlockPos at = start.east();
        int passed = 0;
        while (!at.equals(exit)) {
            var state = w.getBlockState(at);
            if (!(state.getBlock() instanceof Belt) || !visited.add(at)) {
                w.spawnParticles(ParticleTypes.SMOKE,at.getX()+.5,at.getY()+1.3,at.getZ()+.5,15,.1,.2,.1,.01);
                return "route";
            }
            if (!state.get(Properties.ENABLED) && workshop) return "off";
            if (state.isOf(CHECKPOINT.block)) passed++;
            w.scheduleBlockTick(at,state.getBlock(),visited.size()*3);
            at = at.offset(state.get(Properties.HORIZONTAL_FACING));
        }
        if (passed != 2) return "skipped";
        w.setBlockState(exit, w.getBlockState(exit).with(Properties.LIT,true));
        click(w, exit);
        return unlock(w,center) ? "open" : "delivered";
    }

    static String toggle(ServerWorld w, BlockPos pos, FactoryControls kind) {
        var corner = pos;
        for (int i=0; i<2 && w.getBlockState(corner.west()).isOf(kind.block); i++) corner = corner.west();
        for (int i=0; i<2 && w.getBlockState(corner.north()).isOf(kind.block); i++) corner = corner.north();
        BlockPos center = corner.add(-4,0,1);
        if (allLit(w,center)) return w.getBlockState(center.south(SHAFT)).isOf(HATCH.block) ? "powered" : "open";
        int index = pos.getX()-corner.getX() + 3*(pos.getZ()-corner.getZ());
        int change = Board.mask(index,kind == DIAGONAL);
        for (int i=0; i<9; i++) if ((change & 1 << i) != 0) {
            var p = corner.add(i%3,0,i/3);
            var s = w.getBlockState(p);
            if (s.isOf(kind.block)) w.setBlockState(p,s.cycle(Properties.LIT));
        }
        click(w,pos);
        if (!allLit(w,center)) return kind == DIAGONAL ? "diagonal" : "cross";
        return unlock(w,center) ? "open" : "powered";
    }

    private static boolean allLit(ServerWorld w, BlockPos center) {
        for (int i=0; i<9; i++) {
            var s = w.getBlockState(center.add(4+i%3,0,-1+i/3));
            if (!(s.isOf(CONTACT.block) || s.isOf(DIAGONAL.block)) || !s.get(Properties.LIT)) return false;
        }
        return true;
    }

    private static boolean unlock(ServerWorld w, BlockPos center) {
        var receiver = w.getBlockState(center.add(-3,0,2));
        var hatch = center.south(SHAFT);
        if (!receiver.isOf(RECEIVER.block) || !receiver.get(Properties.LIT) || !allLit(w,center)
                || !w.getBlockState(hatch).isOf(HATCH.block)) return false;
        open(w,center);
        return true;
    }

    static void open(ServerWorld w,BlockPos center) {
        BlockPos hatch=center.south(SHAFT);
        w.setBlockState(hatch, FactoryHall.LADDER);
        w.playSound(null,hatch,SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN,SoundCategory.BLOCKS,3,.6f);
    }

    static String start(ServerWorld w, BlockPos pos) {
        var state = w.getBlockState(pos);
        if (state.get(Properties.LIT)) return "spent";
        BlockPos center = pos.add(0,8,6);
        if (w.getBlockState(center.south(SHAFT)).isOf(HATCH.block)) return "locked";
        if (modern(w,center)) {
            var plan=new FactoryPlan(w.getSeed(),center);
            if (Workshop.solved(w,plan)!=plan.trials.size()) return "locked";
        } else {
            var receiver=w.getBlockState(center.add(-3,0,2));
            if (!receiver.isOf(RECEIVER.block) || !receiver.get(Properties.LIT) || !allLit(w,center)) return "locked";
        }
        if (!WarMachine.spawn(w, center.down(9))) return "blocked";
        w.setBlockState(pos,state.with(Properties.LIT,true));
        return "awake";
    }
}
