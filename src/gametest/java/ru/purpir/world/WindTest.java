package ru.purpir.world;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.FillBiomeCommand;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.biome.BiomeKeys;
import ru.purpir.entity.ModEntities;
import ru.purpir.entity.TumbleweedEntity;

public class WindTest {
    @GameTest
    public void naturalTurns(TestContext context) {
        var random = Random.create(10751L);
        WindShift shift = WindShift.initial(random, 0, false);
        int sharp = 0, clockwise = 0, thunderSharp = 0;
        for (int i = 0; i < 200; i++) {
            boolean thunder = i >= 100;
            long now = shift.next();
            if (shift.update(random, now - 1, shift.thunder()) != shift)
                throw new AssertionError("Prevailing wind changed early");
            WindShift turn = shift.update(random, now, thunder);
            if (Math.abs(MathHelper.wrapDegrees(shift.yaw(now) - turn.yaw(now))) > 0.001f)
                throw new AssertionError("Direction jumped when scheduling a turn");
            long end = turn.start() + turn.duration();
            long hold = turn.next() - end;
            if (thunder ? hold < 900 || hold > 2400 : hold < 6000 || hold > 36000)
                throw new AssertionError("Unexpected hold duration " + hold);
            if (turn.duration() <= 100) {
                if (thunder) thunderSharp++;
                else sharp++;
            } else if (turn.duration() < 400 || turn.duration() > 1800) {
                throw new AssertionError("Invalid gradual turn duration");
            }
            if (turn.degrees() > 0) clockwise++;
            float travelled = 0;
            for (long t = turn.start(); t < end; t++) {
                float step = MathHelper.wrapDegrees(turn.yaw(t + 1) - turn.yaw(t));
                if (Math.abs(step) > (turn.duration() <= 100 ? 14 : 0.7f))
                    throw new AssertionError("Wind jumped by " + step + " degrees in one tick");
                travelled += step;
            }
            if (Math.abs(travelled - turn.degrees()) > 26.01f)
                throw new AssertionError("Unexpected rotation across compass boundary");
            shift = turn;
        }
        if (sharp == 0 || sharp == 100 || thunderSharp <= sharp || clockwise == 0 || clockwise == 200)
            throw new AssertionError("Missing turn type or direction");
        context.complete();
    }

    @GameTest
    public void thunderDuringTurn(TestContext context) {
        var random = Random.create(443L);
        WindShift slow = new WindShift(170, 90, 0, 900, 12000, false);
        WindShift thunder = slow.update(random, 450, true);
        if (!thunder.thunder() || thunder.start() >= 900 || thunder.yaw(450) != slow.yaw(450))
            throw new AssertionError("Thunder did not start from the current direction");
        long end = thunder.start() + thunder.duration();
        WindShift clear = thunder.update(random, thunder.start() + 1, false);
        if (clear.thunder() || clear.next() < end + 6000 || clear.yaw(end) != thunder.yaw(end))
            throw new AssertionError("Clearing weather interrupted an ongoing turn");
        context.complete();
    }

    @GameTest
    public void windCommand(TestContext context) throws CommandSyntaxException {
        var world = context.getWorld();
        var source = world.getServer().getCommandSource();
        var dispatcher = source.getDispatcher();
        var root = dispatcher.getRoot().getChild("caveborn");
        if (root.canUse(source.withLevel(1))) throw new AssertionError("Wind must require operator permissions");
        int previous = Wind.setting(world);
        float strength = Wind.multiplier(world);
        float rain = world.getRainGradient(1);
        try {
            world.setRainGradient(1);
            dispatcher.execute("caveborn wind auto", source);
            dispatcher.execute("caveborn wind set east", source);
            if (Wind.openAir(world, false).push(1).x < 0.7) throw new AssertionError("Expected east (+X)");
            dispatcher.execute("caveborn wind get", source);
            if (Wind.setting(world) != 90) throw new AssertionError("Query changed wind");
            double normal = Wind.openAir(world, true).speed();
            dispatcher.execute("caveborn wind strength 2.5", source);
            dispatcher.execute("caveborn wind speed", source);
            var faster = Wind.openAir(world, true);
            if (Math.abs(faster.speed() - normal * 2.5) > 1e-5
                    || Math.abs(faster.velocity().x * 20 - faster.speed()) > 1e-4)
                throw new AssertionError("Wind speed and sand velocity disagree");
            for (String invalid : java.util.List.of("-1", "3.01")) {
                try {
                    dispatcher.execute("caveborn wind strength " + invalid, source);
                    throw new AssertionError("Accepted invalid multiplier " + invalid);
                } catch (CommandSyntaxException expected) {
                    if (Wind.multiplier(world) != 2.5f) throw new AssertionError("Bad command changed wind");
                }
            }
            dispatcher.execute("caveborn wind set 315", source);
            var northwest = Wind.openAir(world, true);
            if (Wind.multiplier(world) != 2.5f) throw new AssertionError("Lost strength on direction change");
            if (northwest.bearing() != 315 || northwest.push(1).x >= 0 || northwest.push(1).z >= 0)
                throw new AssertionError("Expected northwest in storm");
            dispatcher.execute("caveborn wind set 360", source);
            if (Wind.openAir(world, false).push(1).z > -0.7) throw new AssertionError("Expected north (-Z)");
            dispatcher.execute("caveborn wind stop", source);
            dispatcher.execute("caveborn wind", source);
            if (Wind.openAir(world, true).sandstorm() || Wind.openAir(world, false).strength() != 0)
                throw new AssertionError("Wind or storm still active");
            dispatcher.execute("caveborn wind strength 0.5", source);
            if (Wind.openAir(world, true).speed() != normal * 0.5) throw new AssertionError("Could not resume wind");
            dispatcher.execute("caveborn wind strength 0", source);
            if (Wind.openAir(world, true).speed() != 0) throw new AssertionError("Expected zero speed");
            dispatcher.execute("caveborn wind auto", source);
            if (Wind.setting(world) != Wind.AUTO || Wind.multiplier(world) != 1 || !Wind.openAir(world, true).sandstorm())
                throw new AssertionError("Automatic wind did not resume");
        } finally {
            world.setRainGradient(rain);
            Wind.setMultiplier(world, strength);
            Wind.set(world, previous);
        }
        context.complete();
    }

    @GameTest
    public void stormRamp(TestContext context) {
        var world = context.getWorld();
        float rain = world.getRainGradient(1);
        try {
            double previous = 0;
            for (int tick = 0; tick <= 200; tick++) {
                world.setRainGradient(1 - Math.abs(100 - tick) / 100f);
                var wind = Wind.openAir(world, true);
                double pressure = wind.stormPush(1).length();
                if (wind.sandstorm() != (tick > 0 && tick < 200) || Wind.openAir(world, false).sandstorm())
                    throw new AssertionError("Wrong storm bounds at " + tick);
                if (tick > 0 && (tick <= 100 ? pressure <= previous : pressure >= previous))
                    throw new AssertionError("Storm pressure reversed at " + tick);
                if (Math.abs(pressure - previous) > 0.08)
                    throw new AssertionError("Abrupt pressure change at " + tick);
                previous = pressure;
            }
        } finally {
            world.setRainGradient(rain);
        }
        context.complete();
    }

    @GameTest
    public void directionalShelter(TestContext context) {
        var world = context.getWorld();
        var pos = context.getAbsolutePos(new BlockPos(2, 54, 2));
        var eye = pos.toBottomCenterPos().add(0, 1.62, 0);
        var wall = pos.west();
        int previous = Wind.setting(world);
        try {
            Wind.set(world, 90);
            double full = Wind.at(world, eye).strength();
            for (var b : BlockPos.iterate(wall.north(3), wall.south(3).up()))
                world.setBlockState(b, Blocks.STONE.getDefaultState());
            if (full == 0 || Wind.at(world, eye).strength() != 0 || Wind.at(world, pos).strength() != 0)
                throw new AssertionError("Close wall did not stop wind");
            if (Wind.at(world, eye.add(0, 0.6, 0)).strength() != full)
                throw new AssertionError("Shelter extended over the wall");
            double partial = Wind.at(world, eye.add(3, 0, 0)).strength();
            if (partial <= 0 || partial >= full || Wind.at(world, eye.add(9, 0, 0)).strength() != full)
                throw new AssertionError("Wrong shelter falloff");
            double edge = Wind.at(world, eye.add(0, 0, 3.45)).strength();
            if (edge <= 0 || edge >= full) throw new AssertionError("Expected airflow around edge");
            Wind.set(world, 270);
            if (Wind.at(world, eye).strength() != full) throw new AssertionError("Wall downwind blocked air");
            Wind.set(world, 180);
            if (Wind.at(world, eye).strength() != full) throw new AssertionError("Parallel wall blocked air");
            Wind.set(world, 135);
            if (Wind.at(world, eye).strength() != 0) throw new AssertionError("Missed diagonal shelter");
            Wind.set(world, 90);
            world.removeBlock(wall.up(), false);
            if (Wind.at(world, eye).strength() != full) throw new AssertionError("Wind did not pass through opening");
        } finally {
            for (var b : BlockPos.iterate(wall.north(3), wall.south(3).up())) world.removeBlock(b, false);
            Wind.set(world, previous);
        }
        context.complete();
    }

    @GameTest
    public void stormAndShelter(TestContext context) {
        var world = context.getWorld();
        var pos = context.getAbsolutePos(new BlockPos(2, 45, 2));
        var biomes = world.getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        var oldBiome = world.getBiome(pos);
        int previous = Wind.setting(world);
        float rain = world.getRainGradient(1);
        try {
            Wind.set(world, 90);
            for (var key : java.util.List.of(BiomeKeys.DESERT, BiomeKeys.BADLANDS, BiomeKeys.PLAINS)) {
                FillBiomeCommand.fillBiome(world, pos.add(-6, -6, -6), pos.add(6, 6, 6), biomes.getOrThrow(key));
                if (!world.getBiome(pos).matchesKey(key)) throw new AssertionError("Wrong test biome");
                world.setRainGradient(0);
                var calm = Wind.at(world, pos);
                if (calm.sandstorm()) throw new AssertionError("Storm in clear weather");
                world.setRainGradient(1);
                var gust = Wind.at(world, pos);
                checkDrift(context, pos, gust);
                if (gust.sandstorm() != (key != BiomeKeys.PLAINS)) throw new AssertionError("Wrong weather for " + key);
                if (gust.strength() <= calm.strength()) throw new AssertionError("Wind did not strengthen");
                if (gust.sandstorm()) {
                    var type = key == BiomeKeys.DESERT ? ModEntities.TUMBLEWEED : ModEntities.RED_TUMBLEWEED;
                    var weed = new TumbleweedEntity(type, world);
                    weed.refreshPositionAndAngles(pos.toBottomCenterPos(), gust.yaw() + 180, 0);
                    weed.tick();
                    if (weed.getVelocity().dotProduct(gust.push(1).normalize()) < 0.3 * calm.strength())
                        throw new AssertionError("Tumbleweed did not accelerate downwind");
                    var arrow = new ArrowEntity(EntityType.ARROW, world);
                    arrow.setPosition(pos.toCenterPos());
                    arrow.setVelocity(0, 0.5, 0);
                    arrow.tick();
                    if (arrow.getVelocity().dotProduct(gust.push(1)) <= 0)
                        throw new AssertionError("Arrow did not drift downwind");
                }
                world.setBlockState(pos.up(3), Blocks.GLASS.getDefaultState());
                var sheltered = Wind.at(world, pos);
                checkDrift(context, pos, sheltered);
                if (sheltered.sandstorm() || sheltered.strength() != 0) throw new AssertionError("Wind under roof");
                world.removeBlock(pos.up(3), false);
                world.setBlockState(pos.west(), Blocks.GLASS.getDefaultState());
                var behindWall = Wind.at(world, pos);
                if (behindWall.strength() != 0) throw new AssertionError("Glass did not block wind in " + key);
                checkDrift(context, pos, behindWall);
                world.removeBlock(pos.west(), false);
            }
        } finally {
            Wind.set(world, previous);
            world.removeBlock(pos.west(), false);
            world.setRainGradient(rain);
            world.removeBlock(pos.up(3), false);
            FillBiomeCommand.fillBiome(world, pos.add(-6, -6, -6), pos.add(6, 6, 6), oldBiome);
        }
        context.complete();
    }

    private static void checkDrift(TestContext context, BlockPos pos, Wind wind) {
        var world = context.getWorld();
        var pig = EntityType.PIG.create(world, SpawnReason.COMMAND);
        pig.setPosition(pos.toBottomCenterPos());
        pig.setOnGround(true);
        pig.tickMovement();
        var item = new ItemEntity(world, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
            new ItemStack(Items.STICK), 0, 0, 0);
        item.setOnGround(true);
        item.tick();
        for (Vec3d velocity : java.util.List.of(pig.getVelocity(), item.getVelocity())) {
            if (wind.sandstorm() ? velocity.dotProduct(wind.push(1)) <= 0 : velocity.horizontalLengthSquared() > 1e-8)
                throw new AssertionError("Unexpected drift " + velocity + " in " + wind);
        }
    }
}
