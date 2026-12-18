package ru.purpir.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.tick.ScheduledTickView;
import ru.purpir.item.ModItems;

public final class CookingPotBlock extends Block {
    private static final MapCodec<CookingPotBlock> CODEC = createCodec(CookingPotBlock::new);
    public static final int BOTTLES = 3;
    public static final int SUGAR = 6;
    public static final int COOK_SECONDS = 20;

    // One saved stage per ingredient, then one per second, then one per remaining serving.
    private static final int MIX = BOTTLES + SUGAR;
    private static final int BOIL = MIX + 1;
    private static final int READY = BOIL + COOK_SECONDS;
    private static final int END = READY + BOTTLES;
    public static final IntProperty STAGE = IntProperty.of("stage", 0, END - 1);
    private static final EnumProperty<Heat> HEAT = EnumProperty.of("heat", Heat.class);
    private static final VoxelShape SHAPE = VoxelShapes.union(
        createCuboidShape(2, 0, 2, 14, 9, 14),
        createCuboidShape(0, 6, 6, 16, 8, 10));

    private enum Heat implements StringIdentifiable {
        NONE, COLD, LIT;

        static Heat from(BlockState below) {
            if (CampfireBlock.isLitCampfire(below)) return LIT;
            return below.isIn(BlockTags.CAMPFIRES) ? COLD : NONE;
        }

        @Override
        public String asString() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public CookingPotBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(STAGE, 0).with(HEAT, Heat.NONE));
    }

    @Override
    protected MapCodec<CookingPotBlock> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(STAGE, HEAT);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext context) {
        return getDefaultState().with(HEAT, Heat.from(context.getWorld().getBlockState(context.getBlockPos().down())));
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, WorldView world, ScheduledTickView ticks,
            BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, Random random) {
        if (direction != Direction.DOWN) return state;
        Heat heat = Heat.from(neighbor);
        if (heat == Heat.LIT && state.get(HEAT) != Heat.LIT && cooking(state.get(STAGE))) {
            ticks.scheduleBlockTick(pos, this, 20);
        }
        return state.with(HEAT, heat);
    }

    private static boolean cooking(int stage) {
        return stage >= BOIL && stage < READY;
    }

    private static boolean canStir(ItemStack stack) {
        return stack.isOf(Items.STICK) || stack.isOf(Items.BAMBOO)
            || stack.isIn(ItemTags.SHOVELS) || stack.isIn(ItemTags.HOES);
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos,
                                         PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world instanceof ServerWorld server) {
            int stage = state.get(STAGE);
            SoundEvent sound;
            if (stage < BOTTLES && stack.isOf(ModItems.MAPLE_SAP)) {
                player.setStackInHand(hand, ItemUsage.exchangeStack(stack, player, new ItemStack(Items.GLASS_BOTTLE)));
                stage++;
                sound = SoundEvents.ITEM_BOTTLE_EMPTY;
            } else if (stage >= BOTTLES && stage < MIX && stack.isOf(Items.SUGAR)) {
                stack.decrementUnlessCreative(1, player);
                stage++;
                sound = SoundEvents.BLOCK_SAND_PLACE;
            } else if (stage == MIX && canStir(stack) && state.get(HEAT) == Heat.LIT) {
                stage = BOIL;
                server.scheduleBlockTick(pos, this, 20);
                server.spawnParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    8, 0.16, 0.03, 0.16, 0.05);
                sound = SoundEvents.ENTITY_FISHING_BOBBER_SPLASH;
            } else if (stage >= READY && stack.isOf(Items.GLASS_BOTTLE)) {
                player.setStackInHand(hand, ItemUsage.exchangeStack(stack, player, new ItemStack(ModItems.MAPLE_SYRUP)));
                stage = stage + 1 == END ? 0 : stage + 1;
                sound = SoundEvents.ITEM_BOTTLE_FILL;
            } else {
                player.sendMessage(status(state), true);
                return ActionResult.SUCCESS;
            }
            BlockState next = state.with(STAGE, stage);
            server.setBlockState(pos, next, NOTIFY_LISTENERS);
            server.playSound(null, pos, sound, SoundCategory.BLOCKS, 0.7f, 1.0f);
            player.sendMessage(status(next), true);
        }
        return ActionResult.SUCCESS;
    }

    private static Text status(BlockState state) {
        int stage = state.get(STAGE);
        if (stage < BOTTLES) return Text.translatable("pot.caveborn.sap", stage, BOTTLES);
        if (stage < MIX) return Text.translatable("pot.caveborn.sugar", stage - BOTTLES, SUGAR);
        if (stage >= READY) return Text.translatable("pot.caveborn.ready", END - stage);
        if (state.get(HEAT) != Heat.LIT) return Text.translatable("pot.caveborn.fire");
        if (stage == MIX) return Text.translatable("pot.caveborn.stir");
        return Text.translatable("pot.caveborn.boiling", READY - stage);
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        int stage = state.get(STAGE);
        if (!cooking(stage) || !CampfireBlock.isLitCampfire(world.getBlockState(pos.down()))) return;
        world.setBlockState(pos, state.with(STAGE, stage + 1), NOTIFY_LISTENERS);
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        if (stage + 1 == READY) {
            world.spawnParticles(ParticleTypes.CLOUD, x, y, z, 5, 0.1, 0.04, 0.1, 0.025);
            world.playSound(null, pos, SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.BLOCKS, 0.8f, 1.4f);
        } else {
            world.spawnParticles(ParticleTypes.BUBBLE_POP, x, y, z, 5, 0.12, 0.02, 0.12, 0.025);
            world.playSound(null, pos, SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP,
                SoundCategory.BLOCKS, 0.55f, 0.7f + random.nextFloat() * 0.45f);
            world.scheduleBlockTick(pos, this, 20);
        }
    }

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (state.get(HEAT) != Heat.LIT || !cooking(state.get(STAGE))) return;
        double x = pos.getX() + 0.22 + random.nextDouble() * 0.56;
        double z = pos.getZ() + 0.22 + random.nextDouble() * 0.56;
        world.addParticleClient(ParticleTypes.CLOUD, x, pos.getY() + 0.55, z, 0, 0.045, 0);
        world.addParticleClient(ParticleTypes.BUBBLE_POP, x, pos.getY() + 0.5, z, 0, 0.02, 0);
    }
}
