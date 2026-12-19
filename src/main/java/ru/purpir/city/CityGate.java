package ru.purpir.city;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.*;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/** The motor's block state persists the travel and direction across chunk unloads. */
public final class CityGate extends CityNode.ControlBlock implements BlockEntityProvider {
    public static final int SPEED = 8; // ticks per block
    public static final int TRAVEL = 5 * SPEED;
    private static final int LEGACY = TRAVEL + 1;
    public static final IntProperty STEP = IntProperty.of("lift", 0, 6 * SPEED);
    public static final BooleanProperty RISING = BooleanProperty.of("rising");
    public enum Layout {
        EAST(5, 5, 5, 1, -3, Blocks.IRON_BARS.getDefaultState().with(Properties.NORTH,true).with(Properties.SOUTH,true)),
        HALL(13, 6, 12, -6, -2, Blocks.IRON_BARS.getDefaultState().with(Properties.WEST,true).with(Properties.EAST,true));

        public final int width, height, x, z, travel, trackHeight;
        public final BlockState bars;

        Layout(int width, int height, int trackHeight, int x, int z, BlockState bars) {
            this.width = width;
            this.height = height;
            this.travel = height * SPEED;
            this.trackHeight = trackHeight;
            this.x = x;
            this.z = z;
            this.bars = bars;
        }

        public BlockPos cell(BlockPos motor, int column, int row) {
            return this == EAST ? motor.add(x, row, z + column) : motor.add(x + column, row, z);
        }

        boolean loaded(ServerWorld world, BlockPos motor) {
            return world.isRegionLoaded(cell(motor, 0, 0), cell(motor, width - 1, trackHeight - 1));
        }
    }

    public static Layout layout(BlockState state) {
        return state.isOf(CityNode.GATE.block) ? Layout.HALL : Layout.EAST;
    }
    public static BlockEntityType<Motor> motorType;
    private static Block movingBars;

    CityGate(CityNode node, Settings settings) {
        super(node, settings);
        setDefaultState(getDefaultState().with(STEP, node == CityNode.DOOR ? LEGACY : 0).with(RISING, false));
    }

    static void register() {
        var key = RegistryKey.of(RegistryKeys.BLOCK, Identifier.of("caveborn", "moving_bars"));
        movingBars = Registry.register(Registries.BLOCK, key, new MovingBars(Settings.create().registryKey(key)
            .nonOpaque().dropsNothing().strength(-1, 3600000).pistonBehavior(PistonBehavior.BLOCK)));
        motorType = Registry.register(Registries.BLOCK_ENTITY_TYPE, Identifier.of("caveborn", "city_door"),
            FabricBlockEntityTypeBuilder.create(Motor::new, CityNode.DOOR.block, CityNode.GATE.block).build());
    }

    public static final class Motor extends BlockEntity {
        // Each bit represents an original row, counted from the floor. Keep the pattern
        // while the east gate is stowed so closing it cannot regenerate mined iron.
        private int[] columns;
        Motor(BlockPos pos, BlockState state) {
            super(motorType, pos, state);
            Layout gate = layout(state);
            columns = new int[gate.width];
            java.util.Arrays.fill(columns, (1 << gate.height) - 1);
        }
        public int column(int i) { return columns[i]; }
        @Override protected void readData(ReadView view) {
            super.readData(view);
            view.getOptionalIntArray("Bars").filter(a -> a.length == columns.length).ifPresent(a -> columns = a);
        }
        @Override protected void writeData(WriteView view) {
            super.writeData(view);
            view.putIntArray("Bars", columns);
        }
        @Override public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
            return createNbt(registries);
        }
        @Override public BlockEntityUpdateS2CPacket toUpdatePacket() {
            return BlockEntityUpdateS2CPacket.create(this);
        }
    }

    @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new Motor(pos, state);
    }

    @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(STEP, RISING);
    }

    public static boolean moving(BlockState state) {
        int step = state.get(STEP);
        Layout gate = layout(state);
        return !(gate == Layout.EAST && step == LEGACY) && step != (state.get(RISING) ? gate.travel : 0);
    }

    public static boolean chainColumn(int i) { return i == 1 || i == 6 || i == 11; }

    // Flood from every surviving top attachment. A horizontal bridge can support a broken column.
    static int[] attached(ServerWorld world, BlockPos pos, Layout gate) {
        int[] present = new int[gate.width], connected = new int[gate.width];
        for (int i = 0; i < gate.width; i++) {
            for (int y = 0; y < gate.height; y++) {
                BlockState block = world.getBlockState(gate.cell(pos, i, y));
                if (block.isOf(Blocks.IRON_BARS) && block.getFluidState().isEmpty()) present[i] |= 1 << y;
            }
            connected[i] = present[i] & (1 << (gate.height - 1));
        }
        boolean changed;
        do {
            changed = false;
            for (int i = 0; i < gate.width; i++) {
                int bits = connected[i];
                int adjacent = (bits << 1) | (bits >> 1);
                if (i > 0) adjacent |= connected[i-1];
                if (i+1 < gate.width) adjacent |= connected[i+1];
                connected[i] |= adjacent & present[i];
                changed |= bits != connected[i];
            }
        } while (changed);
        return connected;
    }

    static boolean raiseHall(ServerWorld world, BlockPos hall) {
        BlockPos motor = hall.add(0, 1, 8);
        var state = world.getBlockState(motor);
        if (!state.isOf(CityNode.GATE.block)) return false;
        if (state.get(RISING)) return true;
        if (!Layout.HALL.loaded(world, motor)) {
            world.scheduleBlockTick(motor, state.getBlock(), 5);
            return false;
        }
        return start(world, motor, state, true);
    }

    static boolean toggle(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!Layout.EAST.loaded(world, pos)) return false;
        if (moving(state)) return true;
        int step = state.get(STEP);
        boolean opening = step == 0;
        if (step == LEGACY) {
            // Old powered districts removed all bars without storing the position.
            for (BlockPos cell : BlockPos.iterate(Layout.EAST.cell(pos,0,0), Layout.EAST.cell(pos,4,4)))
                if (world.getBlockState(cell).isOf(Blocks.IRON_BARS)) opening = true;
        }
        return start(world, pos, state, opening);
    }

    private static boolean start(ServerWorld world, BlockPos pos, BlockState state, boolean opening) {
        Layout gate = layout(state);
        if (world.getBlockEntity(pos) == null) world.addBlockEntity(new Motor(pos, state));
        if (!(world.getBlockEntity(pos) instanceof Motor motor)) return false;
        int[] bars = opening ? attached(world, pos, gate) : motor.columns;
        boolean any = false;
        for (int i = 0; i < gate.width; i++) {
            if (bars[i] == 0) continue;
            any = true;
            for (int y = Integer.numberOfTrailingZeros(bars[i]); y < gate.trackHeight; y++) {
                BlockState current = world.getBlockState(gate.cell(pos, i, y));
                if (current.isAir() || (opening && (bars[i] & (1 << y)) != 0)) continue;
                if (gate == Layout.HALL && y >= gate.height && chainColumn(i) && current.isOf(Blocks.IRON_CHAIN)) continue;
                return false;
            }
        }
        if (!any || (!opening && occupied(world, pos, bars, 0))) return false;
        motor.columns = bars;
        motor.markDirty();
        advance(world, pos, state, opening ? 0 : gate.travel, opening, bars);
        world.playSound(null, pos, opening ? SoundEvents.BLOCK_PISTON_CONTRACT : SoundEvents.BLOCK_PISTON_EXTEND,
            SoundCategory.BLOCKS, 0.8f, 0.7f);
        return true;
    }

    private static boolean occupied(ServerWorld world, BlockPos pos, int[] bars, int step) {
        for (int i = 0; i < bars.length; i++) {
            if (bars[i] == 0) continue;
            double low = Integer.numberOfTrailingZeros(bars[i]) + step / (double) SPEED;
            if (low >= Layout.EAST.height) continue;
            Box swept = new Box(7/16., low, 0, 9/16., Layout.EAST.height, 1).offset(Layout.EAST.cell(pos,i,0));
            if (!world.getEntitiesByClass(LivingEntity.class, swept, e -> e.isAlive() && !e.isSpectator()).isEmpty()) return true;
        }
        return false;
    }

    @Override protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        if (node == CityNode.GATE && !state.get(RISING)) {
            raiseHall(world, pos.add(0, -1, -8));
            return;
        }
        if (!moving(state) || !(world.getBlockEntity(pos) instanceof Motor motor)) return;
        if (!layout(state).loaded(world, pos)) {
            world.scheduleBlockTick(pos, this, 5);
            return;
        }
        int step = state.get(STEP);
        boolean rising = state.get(RISING);
        if (!rising && occupied(world, pos, motor.columns, step - 1)) rising = true;
        advance(world, pos, state, Math.min(layout(state).travel, step + (rising ? 1 : -1)), rising, motor.columns);
    }

    private static void advance(ServerWorld world, BlockPos pos, BlockState previous, int step, boolean rising, int[] bars) {
        BlockState next = previous.with(STEP, step).with(RISING, rising);
        boolean moving = moving(next);
        Layout gate = layout(previous);
        boolean starting = !moving(previous);
        BlockState part = movingBars.getDefaultState().with(MovingBars.ACROSS_X, gate == Layout.HALL);
        for (int i = 0; i < gate.width; i++) {
            int bits = bars[i];
            if (bits == 0) continue;
            int shifted = bits << (step / SPEED);
            for (int y = Integer.numberOfTrailingZeros(bits); y < gate.trackHeight; y++) {
                BlockPos cell = gate.cell(pos, i, y);
                BlockState current = world.getBlockState(cell);
                if (!starting && !current.isOf(movingBars)) continue;
                boolean upper = (shifted & (1 << y)) != 0;
                boolean lower = ((shifted << 1) & (1 << y)) != 0;
                BlockState target;
                if (!moving) target = upper ? gate.bars : Blocks.AIR.getDefaultState();
                else {
                    // A hole has two moving edges. Values above SPEED fill only the
                    // bottom of a cell as the bar from the row below enters it.
                    int fraction = step % SPEED;
                    int gap = upper ? (lower ? 0 : fraction) : SPEED + (lower ? fraction : 0);
                    target = part.with(MovingBars.GAP, gap);
                }
                if (current != target) world.setBlockState(cell, target, Block.NOTIFY_LISTENERS);
            }
        }
        if (!moving) {
            for (int i = 0; i < gate.width; i++) for (int y = 0; y < gate.trackHeight; y++) {
                BlockPos cell = gate.cell(pos, i, y);
                BlockState current = world.getBlockState(cell);
                if (current.isOf(Blocks.IRON_BARS))
                    world.setBlockState(cell, Block.postProcessState(current, world, cell), Block.NOTIFY_LISTENERS);
            }
        }
        world.setBlockState(pos, next, Block.NOTIFY_LISTENERS);
        if (moving) {
            world.scheduleBlockTick(pos, next.getBlock(), 1);
            if (step % SPEED == SPEED / 2)
                world.playSound(null, pos, SoundEvents.BLOCK_CHAIN_HIT, SoundCategory.BLOCKS, 0.8f, rising ? 1f : 0.8f);
        } else {
            world.playSound(null, pos, rising ? SoundEvents.BLOCK_IRON_DOOR_OPEN : SoundEvents.BLOCK_IRON_DOOR_CLOSE,
                SoundCategory.BLOCKS, 0.9f, 0.75f);
        }
    }

    @Override protected void onStateReplaced(BlockState state, ServerWorld world, BlockPos pos, boolean moved) {
        if (moving(state)) {
            Layout gate = layout(state);
            for (BlockPos cell : BlockPos.iterate(gate.cell(pos, 0, 0), gate.cell(pos, gate.width - 1, gate.trackHeight - 1))) {
                if (world.getBlockState(cell).isOf(movingBars)) world.removeBlock(cell, false);
            }
        }
        super.onStateReplaced(state, world, pos, moved);
    }

    /** Reserve the opening during travel, with collision only where the bars actually are. */
    private static final class MovingBars extends Block {
        static final IntProperty GAP = IntProperty.of("gap", 0, SPEED * 2 - 1);
        static final BooleanProperty ACROSS_X = BooleanProperty.of("across_x");
        MovingBars(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(ACROSS_X, false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) { builder.add(GAP, ACROSS_X); }
        @Override protected BlockRenderType getRenderType(BlockState state) { return BlockRenderType.INVISIBLE; }
        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView view, BlockPos pos, ShapeContext ctx) {
            int gap = state.get(GAP);
            if (gap == SPEED) return VoxelShapes.empty();
            double low = gap > SPEED ? 0 : 16.0 * gap / SPEED;
            double high = gap > SPEED ? 16.0 * (gap - SPEED) / SPEED : 16;
            return state.get(ACROSS_X) ? createCuboidShape(0, low, 7, 16, high, 9) : createCuboidShape(7, low, 0, 9, high, 16);
        }
    }
}
