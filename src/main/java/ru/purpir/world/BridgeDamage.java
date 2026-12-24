package ru.purpir.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;

/** Reshapes a validated plan before any blocks are written. Rows follow the curved deck. */
final class BridgeDamage {
    private static final int[] SIDES = {-1, 1};
    private final StructureWorldAccess world;
    private final Map<BlockPos, BlockState> plan;
    private final BlockPos[] rows;
    private final Direction along, across;
    private final BridgeTimber wood;
    private final int waterY, span, pier, impact;
    private final Random random;

    BridgeDamage(StructureWorldAccess world, Map<BlockPos, BlockState> plan, BlockPos[] rows,
                 Direction along, BridgeTimber wood, int waterY, Random random) {
        this.world = world;
        this.plan = plan;
        this.rows = rows;
        this.wood = wood;
        this.waterY = waterY;
        this.random = random;
        span = rows.length - 1;
        pier = span / 4;
        if (random.nextBoolean()) {
            for (int i = 0; i < rows.length / 2; i++) {
                var tmp = rows[i];
                rows[i] = rows[span - i];
                rows[span - i] = tmp;
            }
            along = along.getOpposite();
        }
        this.along = along;
        across = random.nextBoolean() ? along.rotateYClockwise() : along.rotateYCounterclockwise();
        impact = random.nextBetween(pier + 2, span - pier - 2);
    }

    private BlockPos at(int row, int lane) {
        return rows[row].offset(across, lane);
    }

    void apply(BridgeVariant variant) {
        switch (variant) {
            case INTACT -> { return; }
            case MISSING_LANTERNS -> {
                snapPost(0, 1);
                if (span >= 22) snapPost(random.nextBoolean() ? pier : span - pier, -1);
                else if (random.nextBoolean()) snapPost(span, -1);
            }
            case BROKEN_RAIL -> railGap(impact, 1, random.nextBetween(2, 4));
            case EXPOSED_SIDES -> {
                railGap(pier, 1, pier + 1);
                railGap(span - pier, -1, pier + 2);
                railGap(impact, random.nextBoolean() ? 1 : -1, 3);
            }
            case MISSING_PLANKS -> {
                hole(impact, random.nextBetween(0, 1));
                hole(random.nextBetween(1, pier), -1);
            }
            case ROTTEN_CENTER -> {
                for (int i = impact - 2; i <= impact + 2; i++) {
                    int lane = random.nextBetween(-1, 1);
                    if (i == impact || random.nextInt(3) == 0) cut(i, 0);
                    else splinter(i, 0, along);
                    splinter(i, lane, across);
                }
                weather();
            }
            case CRUMBLED_EDGE -> {
                int length = random.nextBetween(2, pier);
                for (int i = pier - 1; i <= pier + length; i++) {
                    cut(i, 2);
                    var rim = at(i, 1);
                    cut(i, 1);
                    if (i == pier) continue;
                    // The unsupported side drops away from the crown of the road.
                    if (free(rim.down())) {
                        plan.put(rim.down(), timber(wood.log, along));
                        if (i != pier + 1) plan.put(rim, wood.stairs.getDefaultState()
                            .with(StairsBlock.FACING, across.getOpposite()));
                    }
                }
                debris(pier, pier + length);
            }
            case NARROW_BEAM -> {
                for (int i = pier + 1; i < span - pier; i++) {
                    for (int side : SIDES) {
                        cut(i, side * 2);
                        if (i == impact || random.nextInt(3) != 0) cut(i, side);
                        else splinter(i, side, side > 0 ? across.getOpposite() : across);
                    }
                    plan.put(at(i, 0), timber(wood.beam, along));
                }
                // Tie each change of height or direction into the next length of beam.
                for (int i = pier; i < span - pier; i++) {
                    var a = rows[i];
                    var b = rows[i + 1];
                    var joint = a.offset(along);
                    if (a.getY() > b.getY()) joint = b.offset(along.getOpposite());
                    if (free(joint)) plan.put(joint, timber(wood.log, along));
                    if (a.getY() != b.getY()) {
                        var brace = (a.getY() > b.getY() ? a : b).down();
                        if (free(brace)) plan.put(brace, timber(wood.log, across));
                    }
                }
            }
            case SPLIT_DECK -> fracture(impact, impact + 1, 0);
            case DIAGONAL_BREAK -> fracture(impact - 1, impact + 1, 1);
            case TWIN_BREAKS -> {
                fracture(1, pier - 1, 0);
                fracture(span - pier + 1, span - 1, 0);
            }
            case COLLAPSED_SPAN -> {
                fracture(pier + 1, span - pier - 1, 0);
                sag(pier, 0, random.nextBetween(2, pier));
            }
            case HALF_BRIDGE -> {
                fracture(impact, span - 1, 0);
                snapPost(span, 1);
                sag(impact - 1, -1, 3);
            }
            case RUINED -> {
                for (int i = 0; i <= span; i++) {
                    for (int lane = -2; lane <= 2; lane++) cut(i, lane);
                }
                weather();
                debris(1, span - 1);
            }
            case BURNED -> burn();
            case FALLEN_TREE -> fallenTree();
            case OVERGROWN -> {
                railGap(impact, 1, pier);
                snapPost(0, -1);
                hole(impact, 1);
                weather();
                for (int side : SIDES) {
                    int root = random.nextBetween(2, span - 3);
                    for (int i = root - 1; i <= root + 2; i++) {
                        var edge = at(i, side * 2);
                        if (!plan.containsKey(edge)) continue;
                        var vine = edge.offset(across, side);
                        int length = random.nextBetween(1, 3);
                        for (int k = 0; k < length && vine.getY() > waterY && free(vine); k++) {
                            plan.put(vine, wood.leaves.getDefaultState().with(LeavesBlock.PERSISTENT, true));
                            vine = vine.down();
                        }
                        var moss = at(i, side);
                        if (plan.containsKey(moss) && !plan.get(moss).isOf(wood.slab) && free(moss.up())) {
                            plan.put(moss.up(), Blocks.MOSS_CARPET.getDefaultState());
                        }
                    }
                }
            }
        }
        removeDetachedPieces();
    }

    private static BlockState timber(Block block, Direction direction) {
        return block.getDefaultState().with(PillarBlock.AXIS, direction.getAxis());
    }

    private void snapPost(int row, int side) {
        var post = at(row, 2 * side);
        plan.remove(post.up(2));
        plan.remove(post.up());
        plan.put(post, timber(wood.beam, Direction.UP));
        int step = row < span / 2 ? 1 : -1;
        railGap(row + step, side, random.nextBetween(1, 2));
    }

    private void railGap(int center, int side, int length) {
        int first = Math.max(1, center - random.nextInt(length));
        for (int i = first; i < Math.min(span, first + length); i++) {
            for (int lane = 2; lane <= 3; lane++) {
                var edge = at(i, lane * side);
                var rail = plan.get(edge.up());
                if (rail == null || !rail.isOf(wood.fence)) continue;
                plan.remove(edge.up());
                if (random.nextBoolean()) splinter(i, lane * side, i < center ? along.getOpposite() : along);
            }
        }
    }

    private void hole(int row, int lane) {
        cut(row, lane);
        splinter(row - 1, lane, along.getOpposite());
        splinter(row + 1, lane, along);
        splinter(row, lane == 0 ? 1 : 0, lane > 0 ? across.getOpposite() : across);
    }

    private void splinter(int row, int lane, Direction intactSide) {
        var pos = at(row, lane);
        if (!plan.containsKey(pos) || plan.containsKey(pos.up())) return;
        plan.put(pos, random.nextInt(3) == 0 ? wood.slab.getDefaultState()
            : wood.stairs.getDefaultState().with(StairsBlock.FACING, intactSide));
    }

    // Cut through slab backing and braces as well as the visible surface. Leave uneven piles.
    private void cut(int row, int lane) {
        var pos = at(row, lane);
        if (Math.abs(lane) == 2) {
            var corner = at(row, lane > 0 ? 3 : -3);
            plan.remove(corner.up());
            plan.remove(corner);
            plan.remove(corner.down());
            plan.remove(pos.up(2));
            plan.remove(pos.up());
            if (row == pier || row == span - pier || row == 0 || row == span) {
                int top = Math.min(pos.getY() - 1, waterY + random.nextBetween(0, 1));
                for (var p = pos; p.getY() > top; p = p.down()) plan.remove(p);
                return;
            }
        }
        plan.remove(pos);
        if (row != 0 && row != span) plan.remove(pos.down());
    }

    private void fracture(int first, int last, int skew) {
        // When the approaches fail, keep both piers under the isolated middle span.
        int min = first > span - pier ? span - pier + 1 : 1;
        int max = last < pier ? pier - 1 : span - 1;
        for (int lane = -2; lane <= 2; lane++) {
            int offset = skew * lane;
            int start = Math.clamp(first + offset + random.nextBetween(-1, 1), min, max);
            int end = Math.clamp(last + offset + random.nextBetween(-1, 1), start, max);
            for (int i = start; i <= end; i++) cut(i, lane);
            if (Math.abs(lane) == 2) {
                railGap(start - 1, Integer.signum(lane), 2);
                railGap(end + 1, Integer.signum(lane), 2);
            } else {
                splinter(start - 1, lane, along.getOpposite());
                splinter(end + 1, lane, along);
            }
        }
        debris(first, last);
    }

    // A broken stringer hangs from its last sound joist. Stagger the planks across it.
    private void sag(int anchor, int lane, int length) {
        while (anchor > 0 && !plan.containsKey(at(anchor, lane))) anchor--;
        while (anchor < span && plan.containsKey(at(anchor + 1, lane))) anchor++;
        var hinge = at(anchor, lane);
        var end = hinge;
        for (int i = 0; i < length && end.getY() > waterY + 1; i++) {
            var below = end.down();
            var next = below.offset(along);
            if (!free(next)) break;
            if (free(below)) plan.put(below, timber(wood.log, along));
            if (!plan.containsKey(below)) break;
            plan.put(next, timber(wood.beam, along));
            for (int side : SIDES) {
                var board = next.offset(across, side);
                if (free(board) && (i == 0 || random.nextBoolean())) {
                    plan.put(board, wood.stairs.getDefaultState().with(StairsBlock.FACING, along.getOpposite()));
                }
            }
            end = next;
        }
    }

    private boolean free(BlockPos pos) {
        return !plan.containsKey(pos) && world.isValidForSetBlock(pos) && world.getBlockState(pos).isAir();
    }

    // River current carries the fragments to one side. Preserve ice, and waterlog submerged slabs.
    private void debris(int first, int last) {
        int count = 2 + (last - first) / 4;
        for (int i = 0; i < count; i++) {
            var pos = at(random.nextBetween(first, last), random.nextBetween(0, 4)).withY(waterY);
            int length = i == 0 ? random.nextBetween(2, 3) : 1;
            for (int j = 0; j < length; j++, pos = pos.offset(across)) {
                if (!world.isValidForSetBlock(pos) || plan.containsKey(pos) || !free(pos.up())) break;
                var surface = world.getBlockState(pos);
                if (surface.isOf(Blocks.ICE)) {
                    plan.put(pos.up(), wood.slab.getDefaultState());
                } else if (surface.isOf(Blocks.WATER)) {
                    plan.put(pos, length > 1 ? timber(wood.log, across) : wood.slab.getDefaultState()
                        .with(SlabBlock.TYPE, SlabType.TOP).with(SlabBlock.WATERLOGGED, true));
                }
            }
        }
    }

    private void burn() {
        fracture(impact - 1, impact, 0);
        // Darken the rim, with a few charred ends further out. Never place live fire.
        for (int i = Math.max(1, impact - 4); i <= Math.min(span - 1, impact + 4); i++) {
            for (int lane = -2; lane <= 2; lane++) {
                var pos = at(i, lane);
                var state = plan.get(pos);
                if (state == null || Math.abs(i - impact) > random.nextBetween(2, 4)) continue;
                if (state.contains(PillarBlock.AXIS)) {
                    plan.put(pos, Blocks.BASALT.getDefaultState().with(PillarBlock.AXIS, state.get(PillarBlock.AXIS)));
                } else if (state.isOf(wood.stairs)) {
                    plan.put(pos, Blocks.BLACKSTONE_STAIRS.getDefaultState().with(StairsBlock.FACING, state.get(StairsBlock.FACING)));
                } else {
                    plan.put(pos, (state.isOf(wood.slab) ? Blocks.DARK_OAK_SLAB : Blocks.DARK_OAK_PLANKS).getDefaultState());
                }
                if (Math.abs(lane) == 2) {
                    plan.remove(pos.up());
                    plan.remove(pos.up(2));
                }
            }
        }
        var end = at(impact - 2, 0);
        if (plan.containsKey(end)) plan.put(end, timber(Blocks.BASALT, along));
    }

    private void fallenTree() {
        // The trunk rests on the crushed side beams, with its crown hanging over the river.
        int row = random.nextBetween(1, pier - 1);
        for (int side : SIDES) {
            railGap(row, side, random.nextBetween(2, 4));
            plan.remove(at(row, side * 2).up());
            plan.remove(at(row, side * 3).up());
        }
        cut(row, 1);
        splinter(row + 1, 1, along);
        var trunk = timber(wood.log, across);
        var leaves = wood.leaves.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        var tip = at(row, 0).up();
        int baseLength = random.nextBetween(3, 5);
        for (int lane = -1; lane >= -baseLength; lane--) {
            var pos = at(row, lane).up();
            if (!free(pos)) break;
            plan.put(pos, trunk);
        }
        int reach = random.nextBetween(4, 6);
        for (int lane = 0; lane <= reach; lane++) {
            var pos = at(row, lane).up();
            if (!free(pos)) break;
            plan.put(pos, trunk);
            tip = pos;
        }
        var branch = tip.offset(along);
        if (free(branch)) plan.put(branch, timber(wood.log, along));
        var fork = tip.offset(across.getOpposite(), 2);
        if (free(fork.up())) plan.put(fork.up(), wood.log.getDefaultState());
        for (var base : new BlockPos[]{tip, branch, tip.offset(across.getOpposite()), fork.up()}) {
            if (!plan.containsKey(base)) continue;
            for (var direction : Direction.values()) {
                var pos = base.offset(direction);
                if (free(pos) && (direction == Direction.UP || random.nextInt(3) != 0)) plan.put(pos, leaves);
            }
        }
    }

    private void weather() {
        plan.replaceAll((pos, state) -> state.isOf(Blocks.COBBLESTONE) && random.nextInt(4) != 0
            ? Blocks.MOSSY_COBBLESTONE.getDefaultState() : state);
        for (int row = 0; row <= span; row++) {
            for (int side : SIDES) {
                var edge = at(row, 2 * side);
                var state = plan.get(edge);
                if (state == null) continue;
                var top = plan.get(edge.up());
                if (top != null && top.isOf(wood.fence) && random.nextInt(3) != 0) plan.remove(edge.up());
                if (free(edge.up()) && !state.isOf(wood.slab) && !state.isOf(wood.stairs)) {
                    plan.put(edge.up(), Blocks.MOSS_CARPET.getDefaultState());
                }
                if (free(edge.down()) && random.nextBoolean() && !state.isOf(wood.stairs)) {
                    plan.put(edge.down(), Blocks.HANGING_ROOTS.getDefaultState());
                }
            }
        }
    }

    // A bend can separate a torn handrail or board from the rest of the span.
    // Flood from the stone abutments, surviving piles and debris resting on water or ice.
    private void removeDetachedPieces() {
        var connected = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        plan.forEach((pos, state) -> {
            if (pos.getY() <= waterY || state.isOf(Blocks.COBBLESTONE) || state.isOf(Blocks.MOSSY_COBBLESTONE)
                    || (pos.getY() == waterY + 1 && world.getBlockState(pos.down()).isOf(Blocks.ICE))) {
                connected.add(pos);
                queue.add(pos);
            }
        });
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            for (var direction : Direction.values()) {
                var next = pos.offset(direction);
                if (plan.containsKey(next) && connected.add(next)) queue.add(next);
            }
        }
        plan.keySet().retainAll(connected);
    }
}
