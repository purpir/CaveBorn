package ru.purpir.entity;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.PositionInterpolator;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import org.joml.Quaternionf;

public final class TumbleweedEntity extends Entity {
    private static final int LIFETIME = 90 * 20;
    private static final int SPAWN_INTERVAL = 5 * 20;
    private static final int NEARBY_LIMIT = 4;
    private static final DustParticleEffect SAND_DUST = new DustParticleEffect(0xe4c98a, 0.48f);
    private static final DustParticleEffect RED_DUST = new DustParticleEffect(0xce763e, 0.48f);
    private final PositionInterpolator interpolator = new PositionInterpolator(this, 2);
    private final Quaternionf rotation = new Quaternionf();
    private final Quaternionf previousRotation = new Quaternionf();
    private double fallStart = Double.NaN;
    private int gustTicks = 16 + random.nextInt(20);
    private double windSpeed = 0.16;
    private int hopCooldown = 20;

    public TumbleweedEntity(EntityType<? extends TumbleweedEntity> type, World world) {
        super(type, world);
    }

    static void trySpawn(ServerWorld world) {
        if (world.getRegistryKey() != World.OVERWORLD || world.getTime() % SPAWN_INTERVAL != 0
                || !world.getGameRules().getBoolean(GameRules.DO_MOB_SPAWNING)) return;

        // Start upwind. Nearby tumbleweeds share a prevailing wind without aiming at the player.
        float yaw = (float) (world.getTime() % 24000 * 0.015 + 45 * Math.sin(world.getTime() * 0.001));
        for (var player : world.getPlayers()) {
            if (player.isSpectator() || !player.isAlive() || !world.random.nextBoolean()) continue;
            if (world.getEntitiesByClass(TumbleweedEntity.class, player.getBoundingBox().expand(48),
                    Entity::isAlive).size() >= NEARBY_LIMIT) continue;
            spawnUpwind(world, player.getEntityPos(), yaw);
        }
    }

    private static void spawnUpwind(ServerWorld world, Vec3d origin, float yaw) {
        // Retry unsuitable terrain without spawning more than one per successful roll.
        for (int attempt = 0; attempt < 4; attempt++) {
            float approach = yaw + world.random.nextFloat() * 70 - 35;
            Vec3d offset = Vec3d.fromPolar(0, approach).multiply(14 + world.random.nextInt(12));
            BlockPos column = BlockPos.ofFloored(origin.subtract(offset));
            if (!world.isChunkLoaded(column) || !world.getWorldBorder().contains(column)) continue;
            BlockPos pos = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, column);
            if (Math.abs(pos.getY() - origin.y) > 12 || !world.isAir(pos)) continue;
            var biome = world.getBiome(pos);
            var surface = world.getBlockState(pos.down());
            boolean red = biome.isIn(BiomeTags.IS_BADLANDS);
            if (red) {
                if (!surface.isOf(Blocks.RED_SAND) && !surface.isIn(BlockTags.BADLANDS_TERRACOTTA)) continue;
            } else if (!biome.matchesKey(BiomeKeys.DESERT) || !surface.isOf(Blocks.SAND)) continue;

            var weed = new TumbleweedEntity(red ? ModEntities.RED_TUMBLEWEED : ModEntities.TUMBLEWEED, world);
            weed.refreshPositionAndAngles(pos.toBottomCenterPos(), yaw + world.random.nextFloat() * 16 - 8, 0);
            weed.windSpeed = 0.11 + world.random.nextDouble() * 0.10;
            if (world.isSpaceEmpty(weed) && world.spawnEntity(weed)) return;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getEntityWorld() instanceof ServerWorld world)) {
            tickRolling();
            return;
        }
        if (isTouchingWater()) {
            breakApart(world);
            return;
        }
        if (age >= LIFETIME) {
            discard();
            return;
        }

        if (--gustTicks <= 0) {
            gustTicks = 24 + random.nextInt(52);
            windSpeed = 0.06 + random.nextDouble() * 0.22;
            setYaw(getYaw() + random.nextFloat() * 64 - 32);
        }
        Vec3d wind = Vec3d.fromPolar(0, getYaw()).multiply(windSpeed);
        Vec3d velocity = getVelocity();
        Vec3d drift = velocity.horizontalLengthSquared() < 1.0e-6 ? wind
            : velocity.lerp(wind, isOnGround() ? 0.095 : 0.045);
        double dy = Math.max(-1.5, velocity.y - 0.05);
        if (hopCooldown > 0) hopCooldown--;
        if (isOnGround()) {
            // Lift before reaching a ledge so the whole arc is visible.
            var ahead = getBoundingBox().offset(drift.x * 5, 0, drift.z * 5);
            if (!world.isSpaceEmpty(this, ahead) && world.isSpaceEmpty(this, ahead.offset(0, 1, 0))) {
                dy = 0.34;
            } else if (hopCooldown == 0 && drift.horizontalLength() > 0.14 && random.nextInt(18) == 0) {
                dy = 0.10 + random.nextDouble() * 0.08;
                hopCooldown = 15 + random.nextInt(25);
            }
        }

        if (isOnGround() || Double.isNaN(fallStart) || getY() > fallStart) fallStart = getY();
        Vec3d movement = new Vec3d(drift.x, dy, drift.z);
        setVelocity(movement);
        move(MovementType.SELF, movement);
        tickBlockCollision();
        if (isOnGround() && fallStart - getY() >= 5) {
            breakApart(world);
            return;
        }
        if (horizontalCollision) {
            // Minecraft zeroes only the blocked components. Keep the momentum along the wall.
            Vec3d after = getVelocity();
            double x = after.x == 0 ? -0.55 * drift.x : after.x;
            double z = after.z == 0 ? -0.55 * drift.z : after.z;
            setVelocity(x, after.y, z);
            setYaw((float) Math.toDegrees(Math.atan2(-x, z)));
        }
        if (isOnGround() && dy < -0.12) {
            world.playSound(null, getBlockPos(), SoundEvents.BLOCK_GRASS_STEP, SoundCategory.BLOCKS,
                0.32f, 0.85f + random.nextFloat() * 0.35f);
            if (dy < -0.25) setVelocity(getVelocity().add(0, Math.min(0.19, -dy * 0.43), 0));
        }
    }

    private void tickRolling() {
        Vec3d before = getEntityPos();
        interpolator.tick();
        Vec3d travel = getEntityPos().subtract(before);
        previousRotation.set(rotation);
        double distance = travel.horizontalLength();
        if (distance < 1.0e-5) return;
        // World-space rolling axis = up × displacement. A turn must not reset the orientation.
        float angle = (float) (distance * 2 / getHeight());
        rotation.premul(new Quaternionf().rotationAxis(angle, (float) (travel.z / distance), 0,
            (float) (-travel.x / distance))).normalize();
        if (distance > 0.12 && random.nextInt(5) == 0) {
            var ground = getSteppingBlockState();
            if (ground.isIn(BlockTags.SAND)) {
                var dust = ground.isOf(Blocks.RED_SAND) ? RED_DUST : SAND_DUST;
                getEntityWorld().addParticleClient(dust, getX() - travel.x, getY() + 0.04, getZ() - travel.z,
                    -travel.x * 0.25, 0.04, -travel.z * 0.25);
            }
        }
    }

    public void interpolateRotation(float progress, Quaternionf result) {
        previousRotation.slerp(rotation, progress, result);
    }

    @Override
    protected MoveEffect getMoveEffect() {
        return MoveEffect.NONE;
    }

    @Override
    public PositionInterpolator getInterpolator() {
        return interpolator;
    }

    @Override
    public boolean canHit() {
        return isAlive();
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (isRemoved() || isAlwaysInvulnerableTo(source)) return false;
        breakApart(world);
        return true;
    }

    private void breakApart(ServerWorld world) {
        if (isRemoved()) return;
        world.playSound(null, getBlockPos(), SoundEvents.BLOCK_GRASS_BREAK, SoundCategory.BLOCKS, 0.9f, 0.8f);
        world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.DEAD_BUSH.getDefaultState()),
            getX(), getBodyY(0.5), getZ(), 16, 0.22, 0.22, 0.22, 0.06);
        if (world.getGameRules().getBoolean(GameRules.DO_ENTITY_DROPS)) {
            dropStack(world, new ItemStack(Items.STICK, 1 + random.nextInt(4)));
        }
        discard();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {}

    @Override
    protected void readCustomData(ReadView view) {}

    @Override
    protected void writeCustomData(WriteView view) {}
}
