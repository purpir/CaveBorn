package ru.purpir.eventaltar;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.test.TestContext;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import ru.purpir.block.ModBlocks;

import java.util.List;

public class ChallengeTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    @GameTest(maxTicks = 55)
    public void rewardDelivery(TestContext context) {
        var world = context.getWorld();
        var owner = context.createMockCreativeServerPlayerInWorld();
        var stranger = context.createMockPlayer(GameMode.SURVIVAL);
        var origin = context.getAbsolutePos(new BlockPos(1, 25, 1));
        var spot = origin.east(4).down();
        var area = new Box(origin).expand(6);
        // Leave the bridge one block wide to catch stacks that would land over the edge.
        for (int x = 0; x <= 6; x++) world.setBlockState(origin.east(x).down(2), Blocks.STONE.getDefaultState());
        world.setBlockState(origin, Blocks.RESPAWN_ANCHOR.getDefaultState());
        world.setBlockState(origin.up(), Blocks.CRIMSON_STEM.getDefaultState());
        world.setBlockState(origin.down(), Blocks.CRIMSON_STEM.getDefaultState());
        world.setBlockState(origin.east().up(2), Blocks.GOLD_BLOCK.getDefaultState());
        owner.changeGameMode(GameMode.SURVIVAL);
        owner.requestTeleport(spot.getX() + .5, spot.getY(), spot.getZ() + .5);
        var prize = List.of(new ItemStack(Items.DIAMOND, 5));
        AltarRewards.deliver(owner, world, origin, List.of(prize.getFirst(), new ItemStack(Items.EMERALD),
            new ItemStack(Items.GOLD_INGOT)));
        var drops = world.getEntitiesByClass(ItemEntity.class, area, e -> e.hasAttached(AltarRewards.RECIPIENT));
        check(drops.size() == 3 && owner.getInventory().count(Items.DIAMOND) == 0, "No physical reward");
        check(drops.stream().map(e -> e.getVelocity().z).distinct().count() == 3, "No spread");
        var drop = drops.stream().filter(e -> e.getStack().isOf(Items.DIAMOND)).findFirst().orElseThrow();
        check(drop.getVelocity().x > 0 && drop.getX() < origin.getX() + 2, "Wrong launch direction");
        check(!HopperBlockEntity.extract(new SimpleInventory(5), drop), "Hopper stole reward");
        context.waitAndRun(5, () -> {
            check(drop.isAlive() && drop.getX() > origin.getX() + 2, "Flight blocked");
            drop.resetPickupDelay();
            drop.onPlayerCollision(stranger);
            check(drop.isAlive() && stranger.getInventory().count(Items.DIAMOND) == 0, "Stolen reward");
        });
        context.waitAndRun(22, () -> {
            for (var item : drops) {
                if (item.isAlive() && item.squaredDistanceTo(owner) < 1) item.onPlayerCollision(owner);
            }
            check(owner.getInventory().count(Items.EMERALD) == 1 && owner.getInventory().count(Items.GOLD_INGOT) == 1,
                "Side drops missed owner");
            check(owner.getInventory().count(Items.DIAMOND) == 5 && drop.isRemoved(), "Missed owner");
            world.setBlockState(origin.east(), Blocks.STONE.getDefaultState());
            AltarRewards.deliver(owner, world, origin, prize);
            check(owner.getInventory().count(Items.DIAMOND) == 10, "Blocked path lost reward");
            for (int i = 0; i < 36; i++) owner.getInventory().setStack(i, new ItemStack(Items.STONE, 64));
            AltarRewards.deliver(owner, world, origin, prize);
            var overflow = world.getEntitiesByClass(ItemEntity.class, area, e -> e.hasAttached(AltarRewards.RECIPIENT));
            check(overflow.size() == 1 && overflow.getFirst().squaredDistanceTo(owner) < 1, "Missing overflow");
            overflow.getFirst().onPlayerCollision(stranger);
            check(overflow.getFirst().isAlive() && overflow.getFirst().getStack().getCount() == 5, "Unprotected overflow");
            context.complete();
        });
    }

    private static boolean liveEnemy(MobEntity mob) {
        return mob.isAlive() && mob.hasAttached(AltarChallenges.SUMMONED);
    }

    @GameTest(maxTicks = 590)
    public void challengeLifecycle(TestContext context) {
        var world = context.getWorld();
        var player = context.createMockCreativeServerPlayerInWorld();
        var origin = context.getAbsolutePos(new BlockPos(1, 50, 1));
        var arena = new Box(origin).expand(20);
        for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
            world.setBlockState(origin.add(x, -2, z), Blocks.STONE.getDefaultState());
            world.setBlockState(origin.add(x, 10, z), Blocks.STONE.getDefaultState());
        }
        for (int dy : new int[]{-2, 2}) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                world.setBlockState(origin.add(x, dy, z), (Math.abs(x) + Math.abs(z) == 1
                    ? Blocks.GOLD_BLOCK : ModBlocks.BRONZE_BLOCK).getDefaultState());
            }
        }
        world.setBlockState(origin, Blocks.RESPAWN_ANCHOR.getDefaultState());
        world.setBlockState(origin.up(), Blocks.CRIMSON_STEM.getDefaultState());
        world.setBlockState(origin.down(), Blocks.CRIMSON_STEM.getDefaultState());
        var initial = world.getDifficulty();
        world.getServer().setDifficulty(Difficulty.PEACEFUL, true);
        check(!AltarChallenges.start(player, origin, 2, false), "Peaceful accepted");
        check(AltarChallenges.seconds(player, false) == 0, "Failed attempt spent cooldown");
        world.getServer().setDifficulty(Difficulty.NORMAL, true);
        check(AltarChallenges.start(player, origin, 2, false), "Wave rejected");
        check(AltarChallenges.seconds(player, false) == 120, "Missing cooldown");
        context.waitAndRun(190, () ->
            check(world.getEntitiesByClass(MobEntity.class, arena, ChallengeTest::liveEnemy).isEmpty(), "Early wave"));
        context.waitAndRun(202, () -> {
            var enemies = world.getEntitiesByClass(MobEntity.class, arena, ChallengeTest::liveEnemy);
            check(!enemies.isEmpty(), "No wave");
            var first = enemies.getFirst();
            check(first.isGlowing() && first.isPersistent() && first.getMaxHealth() == 23 && first.getHealth() == 23, "Enemy stats");
            var saved = NbtWriteView.create(ErrorReporter.EMPTY, world.getRegistryManager());
            first.saveData(saved);
            first.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            enemies.stream().skip(1).forEach(m -> m.kill(world));
            context.waitAndRun(110, () -> {
                check(AltarChallenges.activeAt(world, origin), "Unloaded enemy ended fight");
                check(world.getEntitiesByClass(MobEntity.class, arena, ChallengeTest::liveEnemy).isEmpty(), "False victory");
                var loaded = EntityType.loadEntityWithPassengers(saved.getNbt(), world, SpawnReason.LOAD, e -> e);
                check(loaded != null && world.spawnEntity(loaded), "Reload failed");
                context.waitAndRun(3, () -> {
                    check(loaded.isAlive(), "Reloaded enemy lost");
                    world.removeBlock(origin.down(), false);
                    context.waitAndRun(3, () ->
                        check(!AltarChallenges.activeAt(world, origin) && loaded.isRemoved(), "Cleanup failed"));
                });
            });
        });
        context.waitAndRun(325, () -> {
            world.setBlockState(origin.down(), Blocks.CRIMSON_STEM.getDefaultState());
            check(!AltarChallenges.start(player, origin, 2, false), "Ignored wave cooldown");
            check(AltarChallenges.start(player, origin, 2, true), "Defense rejected");
        });
        context.waitAndRun(415, () ->
            check(world.getEntitiesByClass(MobEntity.class, arena, ChallengeTest::liveEnemy).isEmpty(), "Early defense"));
        for (int tick : new int[]{430, 538}) {
            context.waitAndRun(tick, () -> {
                var enemies = world.getEntitiesByClass(MobEntity.class, arena, ChallengeTest::liveEnemy);
                check(!enemies.isEmpty(), "Missing defense wave");
                enemies.forEach(m -> m.kill(world));
            });
        }
        context.waitAndRun(545, () -> {
            world.getServer().setDifficulty(initial, true);
            check(!AltarChallenges.activeAt(world, origin), "Defense never ended");
            check(player.getInventory().count(Items.DIAMOND) >= 11, "Defense reward lost");
            context.complete();
        });
    }
}
