package ru.purpir.world;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import ru.purpir.Caveborn;

/** Wind points downwind. Only changes to the turn schedule need to be synced. */
public record Wind(float yaw, double strength, float storm) {
    private static final Wind STILL = new Wind(0, 0, 0);
    public static final int AUTO = -2;
    public static final int STOP = -1;
    public static final float MAX_MULTIPLIER = 3;
    private static final double BLOCKS_PER_TICK = 0.38;
    // Absent for natural wind. Otherwise store calm or a clockwise compass bearing from north.
    private static final AttachmentType<Integer> BEARING = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "wind_bearing"), builder -> builder.persistent(Codec.intRange(STOP, 359))
            .syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    private static final AttachmentType<Float> MULTIPLIER = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "wind_strength"), builder -> builder.persistent(Codec.floatRange(0, MAX_MULTIPLIER))
            .syncWith(PacketCodecs.FLOAT, AttachmentSyncPredicate.all()));
    private static final AttachmentType<WindShift> SHIFT = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "wind_shift"), builder -> builder.persistent(WindShift.CODEC)
            .syncWith(PacketCodecs.codec(WindShift.CODEC), AttachmentSyncPredicate.all()));

    public static void initialize() {
        ServerTickEvents.START_WORLD_TICK.register(world -> {
            if (world.getRegistryKey() != World.OVERWORLD || setting(world) != AUTO) return;
            WindShift current = world.getAttached(SHIFT);
            WindShift next = current == null
                ? WindShift.initial(world.random, world.getTime(), world.isThundering())
                : current.update(world.random, world.getTime(), world.isThundering());
            if (next != current) world.setAttached(SHIFT, next);
        });
    }

    public static int setting(World world) {
        return world.getAttachedOrElse(BEARING, AUTO);
    }

    public static void set(ServerWorld world, int bearing) {
        if (bearing == AUTO) world.removeAttached(BEARING);
        else world.setAttached(BEARING, bearing);
    }

    public static float multiplier(World world) {
        return world.getAttachedOrElse(MULTIPLIER, 1f);
    }

    public static void setMultiplier(ServerWorld world, float value) {
        if (value == 0) {
            set(world, STOP);
            return;
        }
        if (value == 1) world.removeAttached(MULTIPLIER);
        else world.setAttached(MULTIPLIER, value);
        if (setting(world) == STOP) set(world, AUTO);
    }

    public int bearing() {
        return Math.floorMod(Math.round(yaw) + 180, 360);
    }

    public static boolean desert(World world, BlockPos pos) {
        var biome = world.getBiome(pos);
        return biome.matchesKey(BiomeKeys.DESERT) || biome.isIn(BiomeTags.IS_BADLANDS);
    }

    public static boolean exposed(World world, BlockPos pos) {
        return world.getRegistryKey() == World.OVERWORLD && world.isChunkLoaded(pos)
            && world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos) <= pos.getY();
    }

    public static Wind at(World world, BlockPos pos) {
        return at(world, pos.toCenterPos());
    }

    public static Wind at(World world, Vec3d point) {
        return sample(world, point, false);
    }

    // Mobs and dropped items only feel sandstorms. Avoid casting rays for every mob in the rain.
    public static Wind stormAt(World world, Vec3d point) {
        return sample(world, point, true);
    }

    private static Wind sample(World world, Vec3d point, boolean stormOnly) {
        BlockPos pos = BlockPos.ofFloored(point);
        if (!exposed(world, pos)) return STILL;
        boolean dusty = world.getRainGradient(1) > 0 && desert(world, pos);
        if (stormOnly && !dusty) return STILL;
        Wind wind = openAir(world, dusty);
        float exposure = wind.exposure(world, point);
        if (exposure == 0) return STILL;
        return exposure == 1 ? wind : new Wind(wind.yaw, wind.strength * exposure, wind.storm);
    }

    /** Horizontal shelter for a point already known to be open to the sky. */
    public float exposure(World world, Vec3d point) {
        return strength == 0 ? 0 : WindShelter.exposure(world, point, yaw);
    }

    public static Wind openAir(World world, boolean desert) {
        if (world.getRegistryKey() != World.OVERWORLD) return STILL;
        int bearing = setting(world);
        if (bearing == STOP) return STILL;
        long time = world.getTime();
        WindShift shift = world.getAttached(SHIFT);
        float yaw = bearing == AUTO ? (shift == null ? 0 : shift.yaw(time)) : bearing - 180;
        double gust = 1 + 0.16 * Math.sin(time * 0.054) + 0.09 * Math.sin(time * 0.129);
        // Vanilla ramps rain over 100 ticks. isRaining() cuts both ends off at a threshold.
        float rain = world.getRainGradient(1);
        float storm = desert ? rain * rain * (3 - 2 * rain) : 0;
        double boost = desert ? storm * 1.15 : rain * 0.42;
        return new Wind(yaw, multiplier(world) * gust * (1 + boost), storm);
    }

    public boolean sandstorm() {
        return storm > 0;
    }

    public Vec3d stormPush(double scale) {
        return push(scale * storm);
    }

    public double speed() {
        return strength * BLOCKS_PER_TICK * 20;
    }

    public Vec3d velocity() {
        return push(BLOCKS_PER_TICK);
    }

    public Vec3d push(double scale) {
        return strength == 0 ? Vec3d.ZERO : Vec3d.fromPolar(0, yaw).multiply(scale * strength);
    }
}
