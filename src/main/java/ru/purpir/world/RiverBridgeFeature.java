package ru.purpir.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FenceBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.WorldView;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class RiverBridgeFeature extends Feature<DefaultFeatureConfig> {
    private static final int MIN_SPAN = 11;
    private static final int MAX_SPAN = 35;
    private static final int MAX_DEPTH = 12;
    private static final int CHANNEL_LENGTH = 16;
    private static final int CHANNEL_RADIUS = 2;
    private static final int[] SAMPLES = {0, -5, 5};
    private static final int[] SIDES = {-1, 1};

    private final BridgeVariant variant;

    RiverBridgeFeature(BridgeVariant variant) {
        super(DefaultFeatureConfig.CODEC);
        this.variant = variant;
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
        var world = context.getWorld();
        var chunk = new ChunkPos(context.getOrigin());
        return tryCrossing(world, chunk, world.getSeaLevel() - 1, context.getRandom());
    }

    boolean tryCrossing(StructureWorldAccess world, ChunkPos chunk, int waterY, Random random) {
        var center = chunk.getCenterAtY(waterY);
        List<Crossing> crossings = new ArrayList<>();
        for (Direction along : List.of(Direction.EAST, Direction.SOUTH)) {
            for (int offset : SAMPLES) {
                var line = center.offset(along.rotateYClockwise(), offset);
                for (int sample : SAMPLES) {
                    var samplePos = line.offset(along, sample);
                    if (!isRiverWater(world, samplePos)) continue;
                    var crossing = findCrossing(world, chunk, samplePos, along);
                    if (crossing != null) crossings.add(crossing);
                    break;
                }
            }
        }

        // Prefer a crossing perpendicular to the current. Try the other bend before giving up.
        crossings.sort(Comparator.comparingInt(Crossing::span));
        int bend = random.nextBoolean() ? 1 : -1;
        for (Crossing crossing : crossings) {
            var wood = BridgeTimber.atBanks(world, chunk, crossing.start, crossing.end, crossing.along);
            if (crossing.build(world, wood, bend, variant, random)
                    || crossing.build(world, wood, -bend, variant, random)) return true;
        }
        return false;
    }

    private static Crossing findCrossing(WorldView world, ChunkPos chunk, BlockPos pos, Direction along) {
        var start = bank(world, chunk, pos, along.getOpposite());
        var end = bank(world, chunk, pos, along);
        if (start == null || end == null || Math.abs(start.getY() - end.getY()) > 1) return null;
        int span = start.withY(end.getY()).getManhattanDistance(end);
        if (span < MIN_SPAN || span > MAX_SPAN) return null;
        var origin = start.withY(pos.getY());
        if (!isRiverWater(world, origin.offset(along, span / 2))) return null;
        for (int side : SIDES) {
            if (!channelContinues(world, origin, along, span, side)) return null;
        }
        return new Crossing(start, end, along, span, pos.getY());
    }

    // Two dry endpoints can belong to one bank around an inlet. Trace a continuous
    // five-block channel in both directions, allowing the river to bend one block per row.
    private static boolean channelContinues(WorldView world, BlockPos origin, Direction along, int span, int side) {
        Direction across = along.rotateYClockwise();
        int center = span / 2;
        for (int distance = 1; distance <= CHANNEL_LENGTH; distance++) {
            var row = origin.offset(across, side * distance);
            if (!water(world.getBlockState(row.offset(along, center - CHANNEL_RADIUS)))) center++;
            else if (!water(world.getBlockState(row.offset(along, center + CHANNEL_RADIUS)))) center--;
            if (center <= CHANNEL_RADIUS || center >= span - CHANNEL_RADIUS) return false;
            for (int i = center - CHANNEL_RADIUS; i <= center + CHANNEL_RADIUS; i++) {
                if (!water(world.getBlockState(row.offset(along, i)))) return false;
            }
        }
        var far = origin.offset(across, side * CHANNEL_LENGTH).offset(along, center);
        return world.getBiome(far).isIn(BiomeTags.IS_RIVER);
    }

    private static boolean water(BlockState state) {
        return state.isOf(Blocks.WATER) || state.isOf(Blocks.ICE)
            || state.isOf(Blocks.SEAGRASS) || state.isOf(Blocks.TALL_SEAGRASS);
    }

    private static boolean isRiverWater(WorldView world, BlockPos pos) {
        return water(world.getBlockState(pos)) && world.getBiome(pos).isIn(BiomeTags.IS_RIVER);
    }

    private static boolean ground(BlockState state) {
        return state.isIn(BlockTags.DIRT) || state.isIn(BlockTags.SAND) || state.isIn(BlockTags.BASE_STONE_OVERWORLD)
            || state.isIn(BlockTags.BADLANDS_TERRACOTTA) || state.isOf(Blocks.GRAVEL) || state.isOf(Blocks.CLAY)
            || state.isOf(Blocks.SNOW_BLOCK) || state.isOf(Blocks.SANDSTONE);
    }

    private static boolean clear(BlockState state) {
        return state.isAir() || (state.isReplaceable() && state.getFluidState().isEmpty() && !state.isOf(Blocks.POWDER_SNOW));
    }

    private static BlockPos bank(WorldView world, ChunkPos chunk, BlockPos water, Direction direction) {
        // Keep both the bridge and its approaches in the writable 3x3 chunk area.
        for (int distance = 1; distance < MAX_SPAN; distance++) {
            var shore = water.offset(direction, distance);
            if (chunk.getChebyshevDistance(new ChunkPos(shore.offset(direction))) > 1) break;
            var state = world.getBlockState(shore);
            if (water(state)) continue;
            if (!ground(state)) return null;
            while (shore.getY() < water.getY() + 3 && ground(world.getBlockState(shore.up()))) {
                shore = shore.up();
            }
            return clear(world.getBlockState(shore.up())) ? shore : null;
        }
        return null;
    }

    private record Crossing(BlockPos start, BlockPos end, Direction along, int span, int waterY) {
        // Heights are in half blocks above the top face of Y=0. Cap each ramp at one slab per step.
        private int height(int i) {
            int from = start.getY() * 2 + 1, to = end.getY() * 2 + 1;
            int crest = Math.max(from, to) + (span >= 24 ? 6 : 5);
            double t = 2.0 * i / span - 1;
            int arch = crest - (int) Math.round((crest - (t < 0 ? from : to)) * t * t);
            return Math.min(arch, Math.min(from + i, to + span - i));
        }

        private int deckY(int i) {
            return Math.floorDiv(height(i) + 1, 2);
        }

        private int shift(int i, int bend) {
            double curve = Math.sin(Math.PI * i / span);
            return bend * (int) Math.round(Math.clamp(span / 8, 1, 3) * curve * curve);
        }

        private boolean build(StructureWorldAccess world, BridgeTimber wood, int bend, BridgeVariant variant, Random random) {
            // Validate the entire footprint, including submerged footings, before writing any blocks.
            Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
            Direction across = along.rotateYClockwise();
            var rows = new BlockPos[span + 1];
            if (!approach(world, plan, start, along.getOpposite()) || !approach(world, plan, end, along)) return false;
            for (int i = 0; i <= span; i++) {
                int offset = shift(i, bend);
                var row = start.offset(along, i).offset(across, offset).withY(deckY(i));
                rows[i] = row;
                if (i > 0 && i < span && !water(world.getBlockState(row.withY(waterY)))) return false;
                boolean landing = i == 0 || i == span;
                boolean pier = i == span / 4 || i == span - span / 4;
                boolean slab = (height(i) & 1) != 0;
                BlockState deck = (slab ? wood.slab : wood.planks).getDefaultState();
                if (pier && !slab) deck = wood.beam.getDefaultState().with(PillarBlock.AXIS, across.getAxis());
                for (int lane = -1; lane <= 1; lane++) {
                    var pos = row.offset(across, lane);
                    if (!clear(world.getBlockState(pos.up())) || !clear(world.getBlockState(pos.up(2)))) return false;
                    plan.put(pos, deck);
                    if (landing) {
                        plan.put(pos.down(), Blocks.COBBLESTONE.getDefaultState());
                    } else if ((slab || pier) && pos.getY() > waterY + 1 && clear(world.getBlockState(pos.down()))) {
                        plan.put(pos.down(), pier ? wood.log.getDefaultState().with(PillarBlock.AXIS, across.getAxis())
                            : wood.planks.getDefaultState());
                    }
                }

                for (int side : SIDES) {
                    var edge = row.offset(across, 2 * side);
                    if (landing || pier) {
                        if (!support(world, plan, edge, wood, i)) return false;
                        plan.put(edge.up(), wood.log.getDefaultState());
                        plan.put(edge.up(2), (landing || span >= 22 ? Blocks.LANTERN : wood.slab).getDefaultState());
                    } else {
                        rail(plan, edge, wood);
                    }
                    // Connect the outside corner of the railing where the path moves sideways.
                    if ((i > 0 && shift(i - 1, bend) == offset + side)
                            || (i < span && shift(i + 1, bend) == offset + side)) {
                        rail(plan, edge.offset(across, side), wood);
                    }
                }
            }
            // Validate the intact footprint first so a gap never makes an obstructed crossing eligible.
            if (!fits(world, plan)) return false;
            if (variant != BridgeVariant.INTACT) {
                new BridgeDamage(world, plan, rows, along, wood, waterY, random).apply(variant);
                if (!fits(world, plan)) return false;
            }
            place(world, plan, wood);
            return true;
        }

        // A three-wide stone sill keeps the last step clear of trees on uneven banks.
        private boolean approach(WorldView world, Map<BlockPos, BlockState> plan, BlockPos shore, Direction out) {
            var exit = shore.offset(out);
            if (ground(world.getBlockState(exit.up()))) exit = exit.up();
            if (!ground(world.getBlockState(exit))) return false;
            for (int lane = -1; lane <= 1; lane++) {
                var pos = exit.offset(out.rotateYClockwise(), lane);
                if (!clear(world.getBlockState(pos.up())) || !clear(world.getBlockState(pos.up(2)))) return false;
                if (!ground(world.getBlockState(pos)) && !ground(world.getBlockState(pos.down()))) return false;
                plan.put(pos, (lane == 0 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE).getDefaultState());
            }
            return true;
        }

        private boolean fits(StructureWorldAccess world, Map<BlockPos, BlockState> plan) {
            for (var entry : plan.entrySet()) {
                var pos = entry.getKey();
                if (!world.isValidForSetBlock(pos)) return false;
                var state = world.getBlockState(pos);
                var block = entry.getValue();
                boolean foundation = block.isOf(Blocks.COBBLESTONE) || block.isOf(Blocks.MOSSY_COBBLESTONE);
                if (!clear(state) && !(pos.getY() <= waterY && water(state)) && !(foundation && ground(state))) return false;
            }
            return true;
        }

        private void place(StructureWorldAccess world, Map<BlockPos, BlockState> plan, BridgeTimber wood) {
            for (var entry : plan.entrySet()) {
                var pos = entry.getKey();
                var fence = entry.getValue();
                if (fence.isOf(wood.fence)) {
                    for (Direction dir : Direction.Type.HORIZONTAL) {
                        var neighbour = plan.get(pos.offset(dir));
                        if (neighbour != null && (neighbour.isOf(wood.fence) || neighbour.isOf(wood.log) || neighbour.isOf(wood.beam))) {
                            fence = fence.with(FenceBlock.FACING_PROPERTIES.get(dir), true);
                        }
                    }
                    entry.setValue(fence);
                }
            }
            plan.forEach((pos, state) -> world.setBlockState(pos, state, Block.NOTIFY_LISTENERS));
        }

        private void rail(Map<BlockPos, BlockState> plan, BlockPos edge, BridgeTimber wood) {
            plan.put(edge, wood.beam.getDefaultState().with(PillarBlock.AXIS, along.getAxis()));
            plan.put(edge.up(), wood.fence.getDefaultState());
        }

        private boolean support(WorldView world, Map<BlockPos, BlockState> plan, BlockPos edge, BridgeTimber wood, int i) {
            var foot = edge.down();
            while (!ground(world.getBlockState(foot))) {
                if (foot.getY() <= waterY - MAX_DEPTH) return false;
                foot = foot.down();
            }
            for (var p = foot.up(); p.getY() <= edge.getY(); p = p.up()) {
                var block = p.getY() <= waterY && p.getY() == foot.getY() + 1 ? Blocks.COBBLESTONE : wood.log;
                plan.put(p, block.getDefaultState());
            }
            // Fit each brace to the underside of the next row, even on a slope.
            for (int step : SIDES) {
                if (i + step < 0 || i + step > span) continue;
                var brace = edge.offset(along, step).withY(deckY(i + step) - 1);
                if (brace.getY() > waterY && clear(world.getBlockState(brace))) {
                    plan.putIfAbsent(brace, wood.stairs.getDefaultState().with(StairsBlock.HALF, BlockHalf.TOP)
                        .with(StairsBlock.FACING, step < 0 ? along : along.getOpposite()));
                }
            }
            return true;
        }
    }
}
