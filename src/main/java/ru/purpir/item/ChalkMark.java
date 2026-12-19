package ru.purpir.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import ru.purpir.Caveborn;

import java.util.ArrayList;
import java.util.List;

public record ChalkMark(BlockPos pos, Direction face, Direction up, int symbol, int color, boolean glow) {
    private static final SoundEvent DRAW = registerSound("chalk_draw");
    private static final SoundEvent ERASE = registerSound("chalk_erase");

    private static final Codec<List<ChalkMark>> CODEC = RecordCodecBuilder.<ChalkMark>create(instance -> instance.group(
        BlockPos.CODEC.fieldOf("pos").forGetter(ChalkMark::pos),
        Direction.CODEC.fieldOf("face").forGetter(ChalkMark::face),
        Direction.CODEC.fieldOf("up").forGetter(ChalkMark::up),
        Codec.intRange(0, MinersChalkItem.SYMBOLS - 1).fieldOf("symbol").forGetter(ChalkMark::symbol),
        Codec.INT.fieldOf("color").forGetter(ChalkMark::color),
        Codec.BOOL.fieldOf("glow").forGetter(ChalkMark::glow)
    ).apply(instance, ChalkMark::new)).listOf();

    private static final AttachmentType<List<ChalkMark>> MARKS = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "chalk_marks"), builder -> builder.persistent(CODEC)
            .syncWith(PacketCodecs.codec(CODEC), AttachmentSyncPredicate.all()));

    public static List<ChalkMark> get(WorldChunk chunk) {
        return chunk.getAttachedOrElse(MARKS, List.of());
    }

    private static void save(WorldChunk chunk, List<ChalkMark> marks) {
        if (marks.isEmpty()) chunk.removeAttached(MARKS);
        else chunk.setAttached(MARKS, List.copyOf(marks));
    }

    private static SoundEvent registerSound(String name) {
        var id = Identifier.of(Caveborn.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    static void register() {
        UseBlockCallback.EVENT.register(ChalkMark::onUse);
    }

    private static ActionResult onUse(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        var stack = player.getStackInHand(hand);
        boolean erase = stack.isOf(Items.WET_SPONGE);
        if ((!erase && !stack.isOf(ModItems.MINERS_CHALK)) || player.isSpectator()) return ActionResult.PASS;
        if (!erase && player.isSneaking()) return world.isClient() ? ActionResult.PASS : ActionResult.FAIL;

        var pos = hit.getBlockPos();
        var face = hit.getSide();
        var chunk = world.getWorldChunk(pos);
        var marks = get(chunk);
        ChalkMark previous = null;
        for (var mark : marks) {
            if (mark.pos.equals(pos) && mark.face == face) {
                previous = mark;
                break;
            }
        }
        if (erase && previous == null) return ActionResult.PASS;
        if (!player.canModifyBlocks() || !world.canEntityModifyAt(player, pos)
                || !player.canInteractWithBlockAt(pos, 0) || !world.getWorldBorder().contains(pos)
                || !chunk.getBlockState(pos).isSideSolidFullSquare(world, pos, face)) return ActionResult.FAIL;
        if (world.isClient()) return ActionResult.SUCCESS;

        var changed = new ArrayList<>(marks);
        changed.remove(previous);
        if (!erase) {
            Direction up = switch (face) {
                case UP -> player.getHorizontalFacing();
                case DOWN -> player.getHorizontalFacing().getOpposite();
                default -> Direction.UP;
            };
            var next = new ChalkMark(pos.toImmutable(), face, up, stack.getOrDefault(MinersChalkItem.SYMBOL, 0),
                MinersChalkItem.color(stack), stack.getOrDefault(MinersChalkItem.GLOW, false));
            if (next.equals(previous)) return ActionResult.FAIL;
            changed.add(next);
            if (!player.isCreative()) stack.damage(1, player, hand);
        }
        save(chunk, changed);
        world.playSound(null, pos, erase ? ERASE : DRAW, SoundCategory.BLOCKS, 0.8F, 1.0F);
        return ActionResult.SUCCESS;
    }

    public static void onBlockChanged(WorldChunk chunk, BlockPos pos, BlockState old, BlockState state) {
        var marks = chunk.getAttached(MARKS);
        if (marks == null) return;
        List<ChalkMark> changed = null;
        for (var mark : marks) {
            if (mark.pos.equals(pos) && (!old.isOf(state.getBlock())
                    || !state.isSideSolidFullSquare(chunk, pos, mark.face))) {
                if (changed == null) changed = new ArrayList<>(marks);
                changed.remove(mark);
            }
        }
        if (changed != null) save(chunk, changed);
    }
}
