package ru.purpir.block.entity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.LockableContainerBlockEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import ru.purpir.screen.EnrichmentScreenHandler;

public class EnrichmentTableBlockEntity extends LockableContainerBlockEntity implements SidedInventory {
    private static final int[] SLOTS = {0, 1, 2, 3, 4};
    private DefaultedList<ItemStack> stacks = DefaultedList.ofSize(EnrichmentRecipe.SIZE, ItemStack.EMPTY);
    private final ArrayPropertyDelegate progress = new ArrayPropertyDelegate(1);
    private ItemStack display = ItemStack.EMPTY;

    public EnrichmentTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ENRICHMENT_TABLE, pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, EnrichmentTableBlockEntity table) {
        int elapsed = table.progress.get(0);
        // A finished shell can stay in the center as the input for the next operation.
        if (elapsed == EnrichmentRecipe.TICKS && EnrichmentRecipe.isResult(table.getStack(0))) return;
        var recipe = EnrichmentRecipe.find(table);
        if (recipe != null) {
            if (++elapsed >= EnrichmentRecipe.TICKS) {
                for (int i = 1; i < table.size(); i++) table.stacks.set(i, ItemStack.EMPTY);
                table.stacks.set(0, new ItemStack(recipe.output()));
                world.playSound(null, pos, SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.BLOCKS, 0.8f, 1.25f);
            }
            table.progress.set(0, elapsed);
            table.markDirty();
        } else if (elapsed != 0) {
            table.progress.set(0, 0);
            table.markDirty();
        }
        var visible = table.active() ? table.getStack(0) : ItemStack.EMPTY;
        if (table.display.getItem() != visible.getItem()) {
            table.display = visible.isEmpty() ? ItemStack.EMPTY : visible.getItem().getDefaultStack();
            world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
        }
    }

    public ItemStack displayStack() { return display; }

    private boolean active() {
        return progress.get(0) > 0 && progress.get(0) < EnrichmentRecipe.TICKS;
    }

    // Send only the visible item, including when a player enters an already active chunk.
    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        var data = new NbtCompound();
        data.put("display", ItemStack.OPTIONAL_CODEC, registries.getOps(NbtOps.INSTANCE), display);
        return data;
    }

    @Override
    public BlockEntityUpdateS2CPacket toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override protected Text getContainerName() { return getCachedState().getBlock().getName(); }
    @Override protected DefaultedList<ItemStack> getHeldStacks() { return stacks; }
    @Override protected void setHeldStacks(DefaultedList<ItemStack> stacks) { this.stacks = stacks; }
    @Override public int size() { return EnrichmentRecipe.SIZE; }
    @Override public int getMaxCountPerStack() { return 1; }

    @Override
    public void setStack(int slot, ItemStack stack) {
        // A direct swap can change the recipe between two server ticks.
        if (!ItemStack.areItemsAndComponentsEqual(getStack(slot), stack)) progress.set(0, 0);
        super.setStack(slot, stack);
    }

    @Override public int[] getAvailableSlots(Direction side) { return SLOTS; }
    @Override public boolean isValid(int slot, ItemStack stack) { return EnrichmentRecipe.accepts(this, slot, stack); }
    @Override public boolean canInsert(int slot, ItemStack stack, Direction side) { return isValid(slot, stack); }
    @Override public boolean canExtract(int slot, ItemStack stack, Direction side) {
        return slot == 0 && progress.get(0) == EnrichmentRecipe.TICKS && EnrichmentRecipe.isResult(stack);
    }

    @Override
    protected ScreenHandler createScreenHandler(int syncId, PlayerInventory inventory) {
        return new EnrichmentScreenHandler(syncId, inventory, this, progress);
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        var visible = view.read("display", ItemStack.OPTIONAL_CODEC);
        if (visible.isPresent()) {
            display = visible.get();
            return;
        }
        Inventories.readData(view, stacks);
        progress.set(0, view.getInt("progress", 0));
        display = active() ? getStack(0).getItem().getDefaultStack() : ItemStack.EMPTY;
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        Inventories.writeData(view, stacks);
        view.putInt("progress", progress.get(0));
    }
}
