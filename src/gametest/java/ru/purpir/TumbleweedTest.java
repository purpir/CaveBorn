package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Items;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import ru.purpir.entity.ModEntities;
import ru.purpir.entity.TumbleweedEntity;

public class TumbleweedTest {
    private static TumbleweedEntity spawn(TestContext context, int height) {
        return spawn(context, height, ModEntities.TUMBLEWEED);
    }

    private static TumbleweedEntity spawn(TestContext context, int height, EntityType<TumbleweedEntity> type) {
        var world = context.getWorld();
        // Use a runway above the test structure so its roof cannot interrupt a long fall.
        var start = context.getAbsolutePos(new BlockPos(2, 20, 1));
        for (int z = 0; z < 6; z++) {
            world.setBlockState(start.south(z).down(), Blocks.SANDSTONE.getDefaultState());
        }
        var weed = new TumbleweedEntity(type, world);
        weed.refreshPositionAndAngles(start.up(height).toBottomCenterPos(), 0, 0);
        if (!world.spawnEntity(weed)) throw new AssertionError("Tumbleweed spawn failed");
        return weed;
    }

    private static void checkDrops(TestContext context, TumbleweedEntity weed) {
        if (!weed.isRemoved()) throw new AssertionError("Tumbleweed did not break");
        var drops = context.getWorld().getEntitiesByClass(ItemEntity.class, weed.getBoundingBox().expand(1),
            item -> item.getStack().isOf(Items.STICK));
        if (drops.size() != 1 || drops.getFirst().getStack().getCount() < 1 || drops.getFirst().getStack().getCount() > 4)
            throw new AssertionError("Expected one stack of 1–4 sticks");
        context.complete();
    }

    @GameTest
    public void rollAndHit(TestContext context) {
        var weed = spawn(context, 0);
        double start = weed.getZ();
        for (int i = 0; i < 10; i++) weed.tick();
        if (!weed.canHit() || weed.getZ() <= start + 1) throw new AssertionError("Cannot hit a rolling tumbleweed");
        var player = context.createMockPlayer(GameMode.SURVIVAL);
        player.attack(weed);
        player.attack(weed);
        checkDrops(context, weed);
    }

    @GameTest
    public void water(TestContext context) {
        var weed = spawn(context, 0, ModEntities.RED_TUMBLEWEED);
        context.getWorld().setBlockState(weed.getBlockPos().south(), Blocks.WATER.getDefaultState());
        for (int i = 0; i < 10 && weed.isAlive(); i++) weed.tick();
        checkDrops(context, weed);
    }

    @GameTest
    public void fallThreshold(TestContext context) {
        checkFallThreshold(context, ModEntities.TUMBLEWEED);
    }

    @GameTest
    public void redFallThreshold(TestContext context) {
        checkFallThreshold(context, ModEntities.RED_TUMBLEWEED);
    }

    private static void checkFallThreshold(TestContext context, EntityType<TumbleweedEntity> type) {
        var low = spawn(context, 4, type);
        var high = spawn(context, 5, type);
        boolean landed = false;
        for (int i = 0; i < 25; i++) {
            if (low.isAlive()) low.tick();
            landed |= low.isOnGround();
            if (high.isAlive()) high.tick();
        }
        if (!low.isAlive() || !landed) throw new AssertionError("Should survive a four-block fall");
        low.discard();
        checkDrops(context, high);
    }

    @GameTest
    public void rollOverLedge(TestContext context) {
        var weed = spawn(context, 0, ModEntities.RED_TUMBLEWEED);
        var start = weed.getBlockPos();
        for (int z = 2; z < 6; z++) {
            context.getWorld().setBlockState(start.south(z), Blocks.RED_SAND.getDefaultState());
        }
        boolean airborne = false;
        for (int i = 0; i < 21; i++) {
            double y = weed.getY();
            weed.tick();
            if (weed.getY() - y > 0.4) throw new AssertionError("Snapped to the top of the ledge");
            airborne |= weed.getY() > start.getY() + 1.05;
        }
        if (!airborne || weed.getY() < start.getY() + 1 || weed.getZ() < start.getZ() + 2.5)
            throw new AssertionError("Did not clear the ledge");
        context.createMockPlayer(GameMode.SURVIVAL).attack(weed);
        checkDrops(context, weed);
    }
}
