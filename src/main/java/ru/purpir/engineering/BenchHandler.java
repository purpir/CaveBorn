package ru.purpir.engineering;

import net.minecraft.entity.player.*;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.*;
import net.minecraft.screen.*;
import net.minecraft.screen.slot.Slot;
import net.minecraft.sound.*;
import ru.purpir.block.ModBlocks;
import ru.purpir.component.ModComponents;
import static ru.purpir.engineering.Engineering.*;

public class BenchHandler extends ScreenHandler {
    public static final int INSTALL=10, REMOVE=14;
    private final ScreenHandlerContext context;
    private final SimpleInventory socket=new SimpleInventory(1);
    private final PlayerInventory inventory;

    public BenchHandler(int id,PlayerInventory inv) { this(id,inv,ScreenHandlerContext.EMPTY); }
    public BenchHandler(int id,PlayerInventory inv,ScreenHandlerContext context) {
        super(BENCH,id);
        inventory=inv;
        this.context=context;
        addSlot(new Slot(socket,0,203,144) {
            @Override public boolean canInsert(ItemStack stack) { return stack.getItem() instanceof MechanicalWeapon; }
        });
        addPlayerSlots(inv,10,132);
    }
    public ItemStack weapon() { return getSlot(0).getStack(); }
    @Override public boolean canUse(PlayerEntity player) {
        return canUse(context,player,ModBlocks.ENGINEERING_BENCH);
    }
    @Override public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        context.run((world,pos) -> dropInventory(player,socket));
    }
    @Override public ItemStack quickMove(PlayerEntity player,int index) {
        Slot slot=getSlot(index);
        ItemStack stack=slot.getStack(),original=stack.copy();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        boolean moved=index==0 ? insertItem(stack,1,37,true) : insertItem(stack,0,1,false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setStack(ItemStack.EMPTY);
        else slot.markDirty();
        slot.onTakeItem(player,stack);
        return original;
    }

    public int count(Item item) {
        int n=0;
        for (int i=0;i<36;i++) {
            var stack=inventory.getStack(i);
            if (stack.isOf(item)) n+=stack.getCount();
        }
        return n;
    }
    public boolean available(Plan plan) {
        return plan.parts().stream().allMatch(p -> count(p.item())>=p.count());
    }
    private void consume(Item item,int amount) {
        for (int i=0;i<36 && amount>0;i++) {
            if (inventory.getStack(i).isOf(item)) amount-=inventory.removeStack(i,amount).getCount();
        }
    }

    @Override public boolean onButtonClick(PlayerEntity player,int id) {
        if (player!=inventory.player || player.isSpectator() || !canUse(player) || id<0 || id>REMOVE) return false;
        if (id<PLANS.size()) {
            Plan plan=PLANS.get(id);
            if (!available(plan)) return false;
            for (var p:plan.parts()) consume(p.item(),p.count());
            inventory.offerOrDrop(new ItemStack(plan.result()));
        } else {
            var weapon=weapon();
            if (!(weapon.getItem() instanceof MechanicalWeapon)) return false;
            Item old=installed(weapon);
            if (id==REMOVE) {
                if (old==null) return false;
                weapon.remove(ModComponents.WEAPON_MODULE);
            } else {
                var module=MODULES.get(id-INSTALL);
                if (module==old || count(module)==0) return false;
                consume(module,1);
                weapon.set(ModComponents.WEAPON_MODULE,id-INSTALL);
            }
            if (old!=null) inventory.offerOrDrop(new ItemStack(old));
            socket.markDirty();
        }
        context.run((world,pos) -> world.playSound(null,pos,SoundEvents.BLOCK_SMITHING_TABLE_USE,SoundCategory.BLOCKS,.7f,1.15f));
        sendContentUpdates();
        return true;
    }
}
