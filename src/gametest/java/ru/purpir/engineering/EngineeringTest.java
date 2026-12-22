package ru.purpir.engineering;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.item.*;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.util.math.BlockPos;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import ru.purpir.item.ModItems;
import java.util.*;
import static ru.purpir.engineering.Engineering.*;

public class EngineeringTest {
    private static void check(boolean ok,String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    @GameTest public void loot(TestContext ctx) {
        Map<Item,Integer> counts=new HashMap<>();
        for (int i=0;i<PRIZE_WEIGHT;i++) counts.merge(prize(i),1,Integer::sum);
        check(counts.equals(Map.of(SAW,30,RAIL,20,CRYSTAL,25)),"loot weights");
        Random rng=Random.create(7);
        Set<Integer> gears=new HashSet<>(),ingots=new HashSet<>();
        for (int i=0;i<1000;i++) {
            var loot=rewards(rng);
            check(loot.size()==4 && loot.get(0).isOf(CORE) && loot.get(0).getCount()==1,"core");
            check(loot.get(1).isOf(GEAR) && loot.get(2).isOf(ModItems.TITANIUM_INGOT),"resources");
            check(counts.containsKey(loot.get(3).getItem()) && loot.get(3).getCount()==1,"bonus");
            gears.add(loot.get(1).getCount());
            ingots.add(loot.get(2).getCount());
        }
        check(gears.equals(Set.of(4,5,6,7,8)) && ingots.equals(Set.of(3,4)),"ranges");
        ctx.complete();
    }

    @GameTest public void gravityImpact(TestContext ctx) {
        var world=ctx.getWorld();
        var player=ctx.createMockCreativeServerPlayerInWorld();
        var target=EntityType.IRON_GOLEM.create(world,SpawnReason.COMMAND);
        target.refreshPositionAfterTeleport(ctx.getAbsolutePos(new BlockPos(0,20,0)).toBottomCenterPos());
        world.spawnEntity(target);
        var weapon=new ItemStack(GRAVITY);
        GravityThrows.launch(player,target,weapon);
        target.horizontalCollision=true;
        GravityThrows.tick(player);
        check(target.getHealth()==100,"stale collision on launch");
        player.age+=3;
        GravityThrows.tick(player);
        check(target.getHealth()==84,"wall impact missed");
        GravityThrows.tick(player);
        check(target.getHealth()==84,"duplicate impact");
        target.discard();
        ctx.complete();
    }

    @GameTest public void bench(TestContext ctx) {
        var p=ctx.createMockPlayer(GameMode.SURVIVAL);
        var inv=p.getInventory();
        var menu=new BenchHandler(1,inv);
        for (int i=0;i<PLANS.size();i++) {
            inv.clear();
            var plan=PLANS.get(i);
            check(!menu.onButtonClick(p,i),"free crafting");
            int slot=0;
            for (var part:plan.parts()) inv.setStack(slot++,part.stack());
            check(menu.count(GEAR)==(plan.result() instanceof MechanicalWeapon ? 4 : 1),"gear cost "+i);
            if (plan.result() instanceof MechanicalWeapon) {
                var gears=inv.getStack(inv.getSlotWithStack(new ItemStack(GEAR)));
                gears.decrement(1);
                check(!menu.onButtonClick(p,i) && menu.count(GEAR)==3 && menu.count(CORE)==1,"short on gears "+i);
                gears.increment(1);
            }
            inv.getStack(slot-1).decrement(1);
            check(!menu.onButtonClick(p,i) && menu.count(plan.parts().getFirst().item())==1,"partial consumption");
            inv.setStack(slot-1,plan.parts().getLast().stack());
            check(menu.onButtonClick(p,i) && menu.count(plan.result())==1 && menu.count(GEAR)==0
                && !menu.onButtonClick(p,i),"recipe "+i);
        }
        for (Item item:ITEMS) if (item instanceof MechanicalWeapon) {
            inv.clear();
            inv.setStack(0,new ItemStack(item));
            menu.quickMove(p,28);
            check(menu.weapon().isOf(item) && !menu.onButtonClick(p,10),"socket");
            for (int i=0;i<4;i++) {
                inv.setStack(i+1,new ItemStack(MODULES.get(i)));
                check(menu.onButtonClick(p,10+i) && installed(menu.weapon())==MODULES.get(i),"install");
                check(!menu.onButtonClick(p,10+i) && menu.count(MODULES.get(i))==0,"duplicate");
            }
            check(menu.onButtonClick(p,14) && !menu.onButtonClick(p,14) && installed(menu.weapon())==null,"remove");
            for (var module:MODULES) check(menu.count(module)==1,"missing module");
            menu.quickMove(p,0);
            check(menu.count(item)==1 && menu.weapon().isEmpty(),"return weapon");
        }
        ctx.complete();
    }
}
