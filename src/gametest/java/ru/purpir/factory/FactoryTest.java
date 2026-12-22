package ru.purpir.factory;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.state.property.Properties;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.*;
import ru.purpir.BlastTest;
import static ru.purpir.factory.FactoryControls.*;

public class FactoryTest {
    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    @GameTest
    public void trialSolutions(TestContext context) {
        BoardTest.main(new String[0]);
        context.complete();
    }

    @GameTest
    public void layouts(TestContext context) {
        var w=context.getWorld();
        var seen=new java.util.HashSet<Trial>();
        for(int i=0;i<1000;i++) {
            var plan=new FactoryPlan(i,BlockPos.ORIGIN);
            check(plan.trials.size()>=3 && plan.trials.size()<=4 && plan.tasks.size()==plan.trials.size(),"trial count");
            check(new java.util.HashSet<>(plan.tasks.values()).size()==plan.tasks.size(),"duplicate trials");
            seen.addAll(plan.tasks.values());
            check(plan.rooms.size()>=9 && plan.secrets.size()>=2,"missing passages");
            var reachable=new java.util.HashSet<>(plan.entrances);
            for(int j=0;j<20;j++) for(int slot:plan.rooms) if(reachable.contains(slot)) {
                if(plan.links.contains(slot)) reachable.add(slot+1);
                if(plan.links.contains(slot-1)) reachable.add(slot-1);
                if(slot<10 && plan.rooms.contains(slot+10)) reachable.add(slot+10);
            }
            check(reachable.containsAll(plan.rooms),"unreachable wing");
        }
        check(seen.size()==15,"missing puzzle type");
        for (int n=0;n<40;n++) {
            var center=context.getAbsolutePos(new BlockPos(96,10+n,176));
            var plan=new FactoryPlan(w.getSeed(),center);
            int slot=plan.trials.getFirst();
            var pos=plan.room(slot);
            var clip=BlockBox.create(pos.add(-4,-1,-4),pos.add(4,1,4));
            new FactoryWings(w,plan,clip).freight(slot);
            var start=pos.add(-3,0,-2);
            check(route(w,start.east(),start.add(6,0,4),2,new java.util.HashSet<>()),"unreachable checkpoint");
            check(dispatch(w,start).equals("delivered"),"valid route failed");
        }
        context.complete();
    }

    @GameTest
    public void power(TestContext context) {
        var w=context.getWorld();
        var c=context.getAbsolutePos(new BlockPos(-144,60,55));
        var belt=ru.purpir.block.ModBlocks.CONVEYOR;
        var input=net.minecraft.recipe.input.CraftingRecipeInput.create(3,3,java.util.List.of(
            Items.LEATHER,Items.LEATHER,Items.LEATHER, Items.IRON_INGOT,Items.REDSTONE,Items.IRON_INGOT,
            Items.COPPER_INGOT,Items.COPPER_INGOT,Items.COPPER_INGOT).stream().map(ItemStack::new).toList());
        var recipe=w.getRecipeManager().getFirstMatch(net.minecraft.recipe.RecipeType.CRAFTING,input,w).orElseThrow();
        var result=recipe.value().craft(input,w.getRegistryManager());
        check(result.isOf(belt.asItem()) && result.getCount()==8,"belt recipe");
        for(int i=0;i<48;i++) w.setBlockState(c.east(i),belt.getDefaultState().with(Properties.HORIZONTAL_FACING,Direction.EAST));
        java.util.function.IntPredicate powered=i->w.getBlockState(c.east(i)).get(Properties.ENABLED);
        ru.purpir.block.ConveyorBlock.refresh(w);
        check(!powered.test(0),"free power");
        w.setBlockState(c.east(8).down(),Blocks.REDSTONE_BLOCK.getDefaultState());
        ru.purpir.block.ConveyorBlock.refresh(w);
        check(powered.test(0) && powered.test(47),"power lost across chunks");
        w.removeBlock(c.east(22),false);
        ru.purpir.block.ConveyorBlock.refresh(w);
        check(powered.test(21) && !powered.test(23),"split");
        w.setBlockState(c.east(22),belt.getDefaultState());
        w.setBlockState(c.east(46).down(),Blocks.REDSTONE_BLOCK.getDefaultState());
        w.removeBlock(c.east(8).down(),false);
        ru.purpir.block.ConveyorBlock.refresh(w);
        check(powered.test(0) && powered.test(22),"secondary source");
        w.removeBlock(c.east(46).down(),false);
        ru.purpir.block.ConveyorBlock.refresh(w);
        check(!powered.test(0) && !powered.test(47),"stale power");
        for(int i=1;i<=5;i++)
            w.setBlockState(c.east(4).south(i),belt.getDefaultState().with(Properties.HORIZONTAL_FACING,Direction.SOUTH));
        w.setBlockState(c.east(4),belt.getDefaultState().with(Properties.HORIZONTAL_FACING,Direction.SOUTH));
        w.setBlockState(c.east(4).south(4).down(),Blocks.REDSTONE_BLOCK.getDefaultState());
        ru.purpir.block.ConveyorBlock.refresh(w);
        check(powered.test(47),"branch disconnected");
        var cargo=new ItemEntity(w,c.getX()+.5,c.getY()+1.1,c.getZ()+.5,new ItemStack(Items.REDSTONE),0,0,0);
        for(int i=0;i<90 && cargo.getZ()<c.getZ()+3;i++) cargo.tick();
        System.out.println("Conveyor corner delivery "+cargo.getEntityPos().subtract(c.toBottomCenterPos()));
        check(cargo.getZ()>=c.getZ()+3 && Math.abs(cargo.getX()-c.getX()-4.5)<.2,"cargo missed turn");
        context.complete();
    }

    @GameTest
    public void workshop(TestContext context) {
        var w = context.getWorld();
        var center = context.getAbsolutePos(new BlockPos(168,55,64));
        var bounds = BlockBox.create(center.add(-32,-10,-32),center.add(32,23,32));
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) w.getChunk(center.add(x*16,0,z*16));
        new FactoryHall(w,center,bounds).build(0);
        var cargo=new ItemEntity(w,center.getX()+11.5,center.getY()+1.1,center.getZ()+.5,
            new ItemStack(Items.COPPER_INGOT),0,0,0);
        for (int i=0;i<20;i++) cargo.tick();
        check(cargo.getZ()<center.getZ()-1,"conveyor failed to carry an item");
        var button = center.add(0,-8,-6);
        var wall = center.add(32,8,2);
        var basement = center.add(32,-9,2);
        BlastTest.register(w,net.minecraft.util.Identifier.of("caveborn","abandoned_factory"),bounds,wall,center);
        check(start(w,button).equals("locked"),"premature activation");
        BlastTest.blast(w,wall,true);
        var plan=new FactoryPlan(w.getSeed(),center);
        var player=context.createMockPlayer(net.minecraft.world.GameMode.SURVIVAL);
        for(int slot:plan.trials) {
            check(w.getBlockState(center.south(SHAFT)).isOf(HATCH.block),"opened too early");
            var room=Workshop.at(w,plan.room(slot));
            check(room!=null,"missing station "+slot);
            room.complete(player);
        }
        check(w.getBlockState(center.south(SHAFT)).isOf(Blocks.LADDER),"shaft did not open");
        w.setBlockState(center.down(9),Blocks.GLASS.getDefaultState());
        check(start(w,button).equals("blocked"),"obstructed spawn");
        BlastTest.blast(w,basement,true);
        var blast = center.down(8).toCenterPos();
        w.createExplosion(null,blast.x,blast.y,blast.z,3,net.minecraft.world.World.ExplosionSourceType.MOB);
        check(w.getBlockState(center.down(9)).isOf(Blocks.GLASS),"mob blast damaged the basement");
        w.removeBlock(center.down(9),false);
        check(start(w,button).equals("awake") && start(w,button).equals("spent"),"starter not single use");
        BlastTest.blast(w,wall,false);
        var room=new Box(center).expand(15);
        var boss=w.getEntitiesByClass(WarMachine.class,room,e->true).getFirst();
        check(boss.getHealth()==1500 && boss.getMaxHealth()==1500,"health "+boss.getHealth());
        boss.setHealth(1300);
        for (int tick=1;tick<900;tick++) boss.repairTick(w);
        check(w.getEntitiesByClass(RepairCrystal.class,room,e->true).isEmpty(),"early crystal");
        boss.repairTick(w);
        var crystal=w.getEntitiesByClass(RepairCrystal.class,room,e->true).getFirst();
        var at=crystal.getEntityPos();
        crystal.move(MovementType.SELF,new Vec3d(1,1,1));
        check(crystal.getHealth()==250 && crystal.getEntityPos().equals(at),"mobile or weak crystal");
        for (int i=0;i<20;i++) boss.repairTick(w);
        check(boss.getHealth()==1308,"unexpected healing rate");
        var saved=NbtWriteView.create(ErrorReporter.EMPTY,w.getRegistryManager());
        boss.writeData(saved);
        var loaded=WarMachine.TYPE.create(w,SpawnReason.LOAD);
        loaded.readData(NbtReadView.create(ErrorReporter.EMPTY,w.getRegistryManager(),saved.getNbt()));
        check(loaded.getHealth()==1308 && loaded.getMaxHealth()==1500,"health lost across reload");
        check(loaded.linked(crystal) && crystal.belongsTo(loaded),"repair link lost across reload");
        float before=boss.getHealth();
        crystal.damage(w,w.getDamageSources().generic(),300);
        for (int i=0;i<20;i++) boss.repairTick(w);
        check(boss.getHealth()==before-50,"feedback or continued healing "+boss.getHealth());
        for (int i=0;i<860;i++) boss.repairTick(w);
        var next=w.getEntitiesByClass(RepairCrystal.class,room,e->e.isAlive()).getFirst();
        check(next!=crystal && boss.linked(next),"no second repair cycle");
        boss.setHealth(49);
        next.damage(w,w.getDamageSources().generic(),300);
        check(!boss.isAlive(),"lethal feedback failed");
        BlastTest.blast(w,basement,false);
        var drops=w.getEntitiesByClass(ItemEntity.class,boss.getBoundingBox().expand(2),e -> true)
            .stream().map(ItemEntity::getStack).toList();
        check(drops.size()==4 && drops.stream().anyMatch(s->s.isOf(ru.purpir.engineering.Engineering.CORE)),
            "unexpected machine drops "+drops);
        boss.discard();
        crystal.discard();
        context.complete();
    }

    static boolean route(net.minecraft.server.world.ServerWorld world, BlockPos p, BlockPos end,
                         int remaining, java.util.Set<BlockPos> visited) {
        if (p.equals(end)) return remaining==0;
        var state=world.getBlockState(p);
        if ((!state.isOf(BELT.block) && !state.isOf(CHECKPOINT.block)) || !visited.add(p)) return false;
        if (state.isOf(CHECKPOINT.block)) remaining--;
        for (var dir:Direction.Type.HORIZONTAL) {
            if (route(world,p.offset(dir),end,remaining,visited)) {
                world.setBlockState(p,state.with(Properties.HORIZONTAL_FACING,dir));
                return true;
            }
        }
        visited.remove(p);
        return false;
    }
}
