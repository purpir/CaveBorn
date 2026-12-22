package ru.purpir.engineering;

import net.minecraft.entity.SpawnReason;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Direction;
import ru.purpir.factory.WarMachine;

final class CrystalItem extends Item {
    CrystalItem(Settings settings) { super(settings); }

    @Override public ActionResult useOnBlock(ItemUsageContext ctx) {
        var p=ctx.getPlayer();
        var pos=ctx.getBlockPos().up();
        if (p==null || ctx.getSide()!=Direction.UP
                || !p.canPlaceOn(pos,Direction.UP,ctx.getStack())) return ActionResult.FAIL;
        if (ctx.getWorld() instanceof ServerWorld w) {
            if (!p.canModifyAt(w,pos)) return ActionResult.FAIL;
            var node=WarMachine.CRYSTAL.create(w,SpawnReason.SPAWN_ITEM_USE);
            if (node==null) return ActionResult.FAIL;
            node.place(p,pos);
            if (!w.isSpaceEmpty(node,node.getBoundingBox()) || !w.getOtherEntities(node,node.getBoundingBox()).isEmpty()
                    || !w.spawnEntity(node)) return ActionResult.FAIL;
            ctx.getStack().decrementUnlessCreative(1,p);
        }
        return ActionResult.SUCCESS;
    }
}
