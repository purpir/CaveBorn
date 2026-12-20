package ru.purpir.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;
import ru.purpir.block.ModBlocks;
import ru.purpir.component.ModComponents;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A partial rope is linked to a coil. Only a fully deployed rope stores the item itself. */
public final class RopeState extends PersistentState {
    private record Rope(GlobalPos top, int length, ItemStack stored) {
        static final Codec<Rope> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.fieldOf("top").forGetter(Rope::top),
            Codec.intRange(1, CaveRopeItem.LENGTH).fieldOf("length").forGetter(Rope::length),
            ItemStack.OPTIONAL_CODEC.fieldOf("stored").forGetter(Rope::stored)
        ).apply(i, Rope::new));

        GlobalPos segment(int offset) {
            return GlobalPos.create(top.dimension(), top.pos().down(offset));
        }
    }

    private static final Codec<RopeState> CODEC = Codec.unboundedMap(Uuids.STRING_CODEC, Rope.CODEC)
        .fieldOf("ropes").xmap(RopeState::new, state -> state.ropes).codec();
    private static final PersistentStateType<RopeState> TYPE = new PersistentStateType<>(
        "caveborn_ropes", context -> new RopeState(Map.of()), context -> CODEC, null);

    private final Map<UUID, Rope> ropes;
    private final Map<GlobalPos, UUID> segments = new HashMap<>();

    private RopeState(Map<UUID, Rope> saved) {
        ropes = new HashMap<>(saved);
        saved.forEach((id, rope) -> {
            for (int i = 0; i < rope.length; i++) segments.put(rope.segment(i), id);
        });
    }

    public static RopeState get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    boolean matches(ServerWorld world, BlockPos pos, UUID id) {
        return id != null && id.equals(segments.get(GlobalPos.create(world.getRegistryKey(), pos)));
    }

    BlockPos next(UUID id) {
        Rope rope = ropes.get(id);
        return rope == null || rope.length >= CaveRopeItem.LENGTH ? null : rope.top.pos().down(rope.length);
    }

    void addSegment(ServerWorld world, BlockPos pos, ItemStack stack) {
        UUID id = stack.get(ModComponents.ROPE_ID);
        GlobalPos segment = GlobalPos.create(world.getRegistryKey(), pos.toImmutable());
        if (id == null) {
            id = UUID.randomUUID();
            stack.set(ModComponents.ROPE_ID, id);
        }
        Rope previous = ropes.get(id);
        int length = previous == null ? 1 : previous.length + 1;
        ItemStack stored = ItemStack.EMPTY;
        if (length == CaveRopeItem.LENGTH) {
            stored = stack.split(1);
            restore(stored);
        } else {
            stack.setDamage(length);
        }
        ropes.put(id, new Rope(previous == null ? segment : previous.top, length, stored));
        segments.put(segment, id);
        markDirty();
    }

    // A linked spool can be in a chest, dropped, or held by an offline player when detached.
    void reconcile(ItemStack stack, UUID id) {
        Rope rope = ropes.get(id);
        if (rope == null) restore(stack);
        else if (stack.getDamage() != rope.length) stack.setDamage(rope.length);
    }

    private static void restore(ItemStack stack) {
        stack.remove(ModComponents.ROPE_ID);
        stack.setDamage(0);
    }

    public void detach(ServerWorld world, BlockPos broken, PlayerEntity player) {
        UUID id = segments.get(GlobalPos.create(world.getRegistryKey(), broken));
        if (id == null) return;
        Rope rope = ropes.remove(id);
        // Unlink first. Removing the rest fires the same block replacement callback.
        for (int i = 0; i < rope.length; i++) segments.remove(rope.segment(i));
        markDirty();
        for (int i = 0; i < rope.length; i++) {
            BlockPos pos = rope.top.pos().down(i);
            if (!pos.equals(broken) && world.getBlockState(pos).isOf(ModBlocks.CAVE_ROPE)) {
                world.removeBlock(pos, false);
            }
        }

        if (!rope.stored.isEmpty()) {
            if (player == null) Block.dropStack(world, broken, rope.stored);
            else player.getInventory().offerOrDrop(rope.stored);
        } else if (player != null) {
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.size(); slot++) {
                ItemStack stack = inventory.getStack(slot);
                if (id.equals(stack.get(ModComponents.ROPE_ID))) {
                    restore(stack);
                    break;
                }
            }
        }
    }
}
