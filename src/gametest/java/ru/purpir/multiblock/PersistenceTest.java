package ru.purpir.multiblock;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.Box;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtOps;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import ru.purpir.block.CrusherBlock;
import ru.purpir.block.CrusherPart;
import ru.purpir.block.LockedMinerCrateBlock;
import ru.purpir.block.ModBlocks;
import ru.purpir.eventaltar.EventAltarHandler;
import ru.purpir.eventaltar.EventAltarSavedData;
import ru.purpir.util.WallManager;

import java.util.UUID;

public class PersistenceTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    @GameTest
    public void copperHarvest(TestContext context) {
        var copper = new ItemStack(Items.COPPER_PICKAXE);
        for (var block : new Block[]{ModBlocks.TITANIUM_ORE, ModBlocks.DEEPSLATE_TITANIUM_ORE,
                ModBlocks.BRONZE_ORE, ModBlocks.DEEPSLATE_COBALT_ORE, ModBlocks.NETHERITE_TITANIUM_BLOCK}) {
            check(!copper.isSuitableFor(block.getDefaultState()), "Copper mined " + block);
        }
        check(copper.isSuitableFor(ModBlocks.ZINC_ORE.getDefaultState()), "Copper should mine zinc");
        check(new ItemStack(Items.NETHERITE_PICKAXE).isSuitableFor(ModBlocks.TITANIUM_ORE.getDefaultState()), "Titanium");
        context.complete();
    }

    @GameTest
    public void crateDrop(TestContext context) {
        var world = context.getWorld();
        var pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        var player = context.createMockPlayer(GameMode.SURVIVAL);
        var silk = new ItemStack(Items.DIAMOND_PICKAXE);
        silk.addEnchantment(world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT)
            .getOrThrow(Enchantments.SILK_TOUCH), 1);
        for (boolean locked : new boolean[]{true, false}) {
            var state = ModBlocks.LOCKED_MINER_CRATE.getDefaultState().with(LockedMinerCrateBlock.LOCKED, locked);
            world.setBlockState(pos, state);
            var crate = world.getBlockEntity(pos);
            if (!locked) ((Inventory) crate).setStack(0, new ItemStack(Items.DIAMOND, 3));
            for (var tool : new ItemStack[]{ItemStack.EMPTY, new ItemStack(Items.DIAMOND_PICKAXE), silk}) {
                check(Block.getDroppedStacks(state, world, pos, crate, player, tool).isEmpty(), "Crate dropped loot");
            }
            state.getBlock().onBreak(world, pos, state, player);
            world.removeBlock(pos, false);
            var items = world.getEntitiesByClass(ItemEntity.class, new Box(pos), e -> true);
            check(locked ? items.isEmpty() : items.size() == 1 && items.getFirst().getStack().isOf(Items.DIAMOND)
                && items.getFirst().getStack().getCount() == 3, "Unexpected crate contents");
        }
        context.complete();
    }

    @GameTest
    public void structureRoundTrip(TestContext context) {
        var world = context.getWorld();
        var manager = MultiblockManager.getInstance(world);
        var origin = context.getAbsolutePos(new BlockPos(1, 1, 1));
        var state = ModBlocks.CRUSHER.getDefaultState().with(CrusherBlock.FACING, Direction.WEST)
            .with(CrusherBlock.PART, CrusherPart.TOP_LEFT);
        var structure = manager.createStructure(origin);
        structure.addBlock(BlockPos.ORIGIN, ModBlocks.CRUSHER.getDefaultState().with(CrusherBlock.FACING, Direction.WEST));
        structure.addBlock(BlockPos.ORIGIN.up(), state);
        manager.registerStructure(structure);
        var ops = world.getRegistryManager().getOps(NbtOps.INSTANCE);
        var codec = MultiblockSavedData.CODEC;
        var saved = codec.encodeStart(ops, MultiblockSavedData.get(world)).getOrThrow();
        var restored = codec.parse(ops, saved).getOrThrow();
        check(restored.manager.getStructureAt(origin.up()).getBlockState(BlockPos.ORIGIN.up()) == state, "Part lost");
        var nether = MultiblockManager.getInstance(world.getServer().getWorld(net.minecraft.world.World.NETHER));
        check(!nether.isPartOfStructure(origin), "Dimensions mixed");
        manager.unregisterStructure(origin);
        check(!MultiblockSavedData.get(world).manager.isPartOfStructure(origin.up()), "Deleted structure resurrected");
        context.complete();
    }

    @GameTest
    public void altarFootprintAndQuest(TestContext context) {
        var world = context.getWorld();
        var origin = context.getAbsolutePos(new BlockPos(2, 2, 2));
        for (int dy : new int[]{-2, 2}) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                world.setBlockState(origin.add(x, dy, z), (Math.abs(x) + Math.abs(z) == 1
                    ? Blocks.GOLD_BLOCK : ModBlocks.BRONZE_BLOCK).getDefaultState());
            }
        }
        world.setBlockState(origin, Blocks.RESPAWN_ANCHOR.getDefaultState());
        world.setBlockState(origin.up(), Blocks.CRIMSON_STEM.getDefaultState());
        world.setBlockState(origin.down(), Blocks.CRIMSON_STEM.getDefaultState());
        world.setBlockState(origin.east(), Blocks.CHEST.getDefaultState());
        check(EventAltarHandler.findValidAltarOrigin(world, origin.east()) == null, "Neighbor intercepted");
        check(origin.equals(EventAltarHandler.findValidAltarOrigin(world, origin.add(1, -2, 1))), "Missing corner");
        check(origin.equals(EventAltarHandler.findValidAltarOrigin(world, origin.up())), "Missing stem");
        world.removeBlock(origin.down(), false);
        check(!EventAltarHandler.isValidAltar(world, origin), "Broken altar accepted");
        var quest = new EventAltarSavedData.QuestState(0, 0, 0, 5, 0, "", "", false, false);
        var canceled = quest.claim(UUID.randomUUID()).advance(4).cancel();
        check(canceled.progress() == 0 && !canceled.isClaimed() && !canceled.rewardReady(), "Inherited quest");
        var legacy = new EventAltarSavedData.QuestState(0, 0, 0, 5, 5, "", "", true, false);
        check(!legacy.claim(UUID.randomUUID()).rewardReady(), "Free reward from legacy quest");
        context.complete();
    }

    @GameTest
    public void savedPoints(TestContext context) {
        var world = context.getWorld();
        var player = context.createMockCreativeServerPlayerInWorld();
        var registries = world.getRegistryManager();
        var out = net.minecraft.storage.NbtWriteView.create(net.minecraft.util.ErrorReporter.EMPTY, registries);
        ru.purpir.solar.SolarPointBank.awardFixed(player, 37);
        player.writeData(out);
        ru.purpir.solar.SolarPointBank.reset(player);
        check(ru.purpir.solar.SolarPointBank.getPoints(player) == 0, "Point reset failed");
        player.readData(net.minecraft.storage.NbtReadView.create(net.minecraft.util.ErrorReporter.EMPTY, registries, out.getNbt()));
        check(ru.purpir.solar.SolarPointBank.getPoints(player) == 37, "Points missing from player data");
        context.complete();
    }

    @GameTest(maxTicks = 40)
    public void timedWall(TestContext context) {
        var world = context.getWorld();
        var player = context.createMockPlayer(GameMode.SURVIVAL);
        var pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        player.refreshPositionAndAngles(pos.toBottomCenterPos(), 0, 0);
        var wall = pos.offset(player.getHorizontalFacing(), 2);
        world.setBlockState(wall, Blocks.AIR.getDefaultState());
        WallManager.createFromPlayerLook(player, world, Blocks.STONE.getDefaultState(), 1, 1, 1, true, 1, false);
        check(!WallManager.canBreak(world, wall), "Wall unprotected");
        context.waitAndRun(22, () -> {
            check(world.getBlockState(wall).isAir() && WallManager.canBreak(world, wall), "Expired wall");
            context.complete();
        });
    }
}
