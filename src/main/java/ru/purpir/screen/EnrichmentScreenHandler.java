package ru.purpir.screen;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import ru.purpir.block.entity.EnrichmentRecipe;

public class EnrichmentScreenHandler extends ScreenHandler {
    private final Inventory inventory;
    private final PropertyDelegate progress;

    public EnrichmentScreenHandler(int syncId, PlayerInventory player) {
        this(syncId, player, new SimpleInventory(EnrichmentRecipe.SIZE), new ArrayPropertyDelegate(1));
    }

    public EnrichmentScreenHandler(int syncId, PlayerInventory player, Inventory inventory, PropertyDelegate progress) {
        super(ModScreenHandlers.ENRICHMENT_TABLE, syncId);
        this.inventory = inventory;
        this.progress = progress;
        addProperties(progress);
        addInput(0, 80, 57);
        addInput(1, 80, 21);
        addInput(2, 126, 57);
        addInput(3, 80, 93);
        addInput(4, 34, 57);
        addPlayerSlots(player, 8, 142);
    }

    private void addInput(int index, int x, int y) {
        addSlot(new Slot(inventory, index, x, y) {
            @Override public boolean canInsert(ItemStack stack) { return EnrichmentRecipe.accepts(inventory, index, stack); }
            @Override public int getMaxItemCount() { return 1; }
        });
    }

    public int elapsed() { return progress.get(0); }
    public EnrichmentRecipe preview(long cycle) { return EnrichmentRecipe.preview(inventory, cycle); }
    public boolean finished() { return elapsed() == EnrichmentRecipe.TICKS && EnrichmentRecipe.isResult(inventory.getStack(0)); }

    @Override
    public boolean canUse(PlayerEntity player) {
        return inventory.canPlayerUse(player);
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int index) {
        Slot slot = getSlot(index);
        ItemStack stack = slot.getStack();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack original = stack.copy();
        boolean moved = index < EnrichmentRecipe.SIZE
            ? insertItem(stack, EnrichmentRecipe.SIZE, slots.size(), true)
            : insertItem(stack, 0, EnrichmentRecipe.SIZE, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setStack(ItemStack.EMPTY);
        else slot.markDirty();
        slot.onTakeItem(player, stack);
        return original;
    }
}
