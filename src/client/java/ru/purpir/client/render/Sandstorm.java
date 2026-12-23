package ru.purpir.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import ru.purpir.Caveborn;
import ru.purpir.world.Wind;

import java.util.ArrayList;
import java.util.List;

public final class Sandstorm {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(Identifier.of(Caveborn.MOD_ID, "pipeline/sandstorm"))
            .withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).withCull(true).build());
    private static final RenderLayer LAYER = RenderLayer.of("caveborn_sand", 262144, PIPELINE,
        RenderLayer.MultiPhaseParameters.builder().build(false));
    private static final List<Grain> grains = new ArrayList<>();
    private static float previousStorm, storm, previous, intensity, red;
    private static float visibility = 9;
    private static int soundDelay;

    public static void clear() {
        previousStorm = storm = previous = intensity = red = 0;
        visibility = 9;
        soundDelay = 0;
        grains.clear();
        SandstormCloud.clear();
    }

    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null || client.player == null || client.isPaused()) return;
        Camera camera = client.gameRenderer.getCamera();
        if (!camera.isReady()) return;
        Wind wind = Wind.openAir(world, true);
        if (!wind.sandstorm() || camera.getSubmersionType() != CameraSubmersionType.NONE) {
            clear();
            return;
        }
        previousStorm = storm;
        storm = wind.storm();
        previous = intensity;
        Vec3d focus = camera.getFocusedEntity().getEyePos();
        BlockPos pos = BlockPos.ofFloored(focus);
        int height = pos.getY() - world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos);
        float local = height < 0 || height >= 18 || !Wind.desert(world, pos) ? 0
            : storm * Math.min(1, (18 - height) / 12f) * wind.exposure(world, focus);
        if (local > 0) {
            boolean badlands = world.getBiome(pos).isIn(BiomeTags.IS_BADLANDS);
            red = MathHelper.lerp(intensity == 0 ? 1 : 0.12f, red, badlands ? 1f : 0f);
            intensity = Math.min(local, intensity + 0.055f);
            if (intensity > 0.05f && --soundDelay <= 0) {
                world.playSoundClient(SoundEvents.BLOCK_SAND_IDLE, SoundCategory.WEATHER, 0.85f * intensity, 0.82f);
                soundDelay = 80 + world.random.nextInt(50);
            }
        } else {
            intensity = 0;
        }
        visibility = MathHelper.lerp(0.1f, visibility, MathHelper.clamp(13f - (float)wind.strength() * 2f, 6f, 12f));
        Vec3d eye = camera.getPos();
        Vec3d flow = wind.velocity();
        SandstormCloud.tick(world, camera.getBlockPos(), flow, previous < previousStorm || intensity < storm);
        if (intensity == 0 && !SandstormCloud.nearby()) {
            grains.clear();
            return;
        }
        grains.removeIf(g -> !g.advance(world, client.player, eye, flow));
        int limit = switch (client.options.getParticles().getValue()) {
            case MINIMAL -> 180;
            case DECREASED -> 680;
            default -> 1450;
        };
        // Seed grains upwind. A faster wind also clears the volume more quickly.
        int count = Math.min(limit - grains.size(), Math.round(limit * storm * (0.055f + (float)flow.length() * 0.09f)));
        var random = world.random;
        Vec3d upwind = flow.normalize().multiply(-Math.min(4, flow.length() * 6));
        double radius = intensity == 0 ? 12 : 7;
        for (int i = 0; i < count; i++) {
            Vec3d origin = eye.add(upwind).add((random.nextDouble() * 2 - 1) * radius,
                random.nextDouble() * 6 - 1.8, (random.nextDouble() * 2 - 1) * radius);
            BlockPos block = BlockPos.ofFloored(origin);
            if (Wind.exposed(world, block) && Wind.desert(world, block) && world.isAir(block)
                    && random.nextFloat() < wind.exposure(world, origin))
                grains.add(new Grain(origin, random, world.getBiome(block).isIn(BiomeTags.IS_BADLANDS)));
        }
    }

    private static final class Grain {
        Vec3d last, pos;
        final float size, shade, speed, spin;
        final int lifetime;
        final boolean badlands;
        int age;
        double lift;

        Grain(Vec3d origin, Random random, boolean badlands) {
            this.badlands = badlands;
            last = pos = origin;
            size = 0.004f + random.nextFloat() * 0.011f;
            shade = 0.58f + random.nextFloat() * 0.6f;
            speed = 0.76f + random.nextFloat() * 0.47f;
            spin = random.nextFloat() * 1.2f - 0.6f;
            lift = random.nextDouble() * 0.2 - 0.06;
            lifetime = 14 + random.nextInt(14);
        }

        boolean advance(ClientWorld world, Entity viewer, Vec3d eye, Vec3d flow) {
            if (++age >= lifetime || pos.squaredDistanceTo(eye) > 256) return false;
            last = pos;
            lift -= 0.013;
            Vec3d next = pos.add(flow.x * speed, lift, flow.z * speed);
            // Trace the entire step, even when a gust crosses several blocks in a tick.
            var hit = world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.ANY, viewer));
            if (hit.getType() != HitResult.Type.MISS) {
                if (hit.getSide() != Direction.UP || !world.getFluidState(hit.getBlockPos()).isEmpty()) return false;
                next = hit.getPos().add(0, size, 0);
                lift = 0.045 + size * 4;
            }
            pos = next;
            BlockPos block = BlockPos.ofFloored(pos);
            return Wind.exposed(world, block) && Wind.desert(world, block);
        }
    }

    private static float light(ClientWorld world, float delta) {
        return MathHelper.clamp(world.getSkyBrightness(delta) * 1.45f, 0.19f, 1f);
    }

    public static void applyFog(ClientWorld world, Camera camera, float delta, FogData fog, Vector4f color) {
        float amount = MathHelper.lerp(delta, previous, intensity);
        if (amount <= 0 || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        if (camera.getFocusedEntity() instanceof LivingEntity entity &&
                (entity.hasStatusEffect(StatusEffects.BLINDNESS) || entity.hasStatusEffect(StatusEffects.DARKNESS))) return;
        float light = light(world, delta);
        color.lerp(new Vector4f(0.9f * light, (0.73f - red * 0.24f) * light, (0.48f - red * 0.22f) * light, 1), amount);
        float end = visibility / amount;
        if (end < fog.environmentalEnd) {
            fog.environmentalStart = 0.8f / amount;
            fog.environmentalEnd = end;
        }
        fog.skyEnd = Math.min(fog.skyEnd, end);
        fog.cloudEnd = Math.min(fog.cloudEnd, end);
    }

    // Composite after translucent terrain, including the water surface, but before the held item.
    public static void render(Camera camera, Matrix4f view, Matrix4f projection, float delta) {
        var client = MinecraftClient.getInstance();
        if (client.world == null || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        // Split the same dust budget between local fog and the visible storm outside shelter.
        float weather = MathHelper.lerp(delta, previousStorm, storm);
        float exterior = weather - MathHelper.lerp(delta, previous, intensity);
        float light = light(client.world, delta);
        SandstormCloud.render(client.getFramebuffer(), view, projection, camera.getPos(), delta,
            client.world.getBottomY(), light, exterior * 1.15f / visibility);
        // Draw near grains against scene depth after the haze so distant dust cannot hide them.
        if (grains.isEmpty()) return;
        Vec3d eye = camera.getPos();
        Vec3d forward = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
        float range = MathHelper.lerp(intensity, 15, visibility);
        var consumers = client.getBufferBuilders().getEntityVertexConsumers();
        var out = consumers.getBuffer(LAYER);
        var matrix = new Matrix4f();
        for (var grain : grains) {
            Vec3d offset = grain.last.lerp(grain.pos, delta).subtract(eye);
            if (offset.dotProduct(forward) < 0) continue;
            double distance = offset.length();
            if (distance < 0.3 || distance >= range) continue;
            float age = grain.age + delta;
            float fade = weather * Math.min(1, Math.min(age, grain.lifetime - age) * 0.5f);
            fade *= (float)Math.min(1, Math.min((distance - 0.3) * 2, (range - distance) * 0.23));
            Vec3d step = grain.pos.subtract(grain.last);
            float length = grain.size + Math.min(0.032f, (float)step.horizontalLength() * Math.abs(grain.spin) * 0.05f);
            matrix.set(view).translate((float)offset.x, (float)offset.y, (float)offset.z)
                .rotateY((float)Math.atan2(step.x, step.z)).rotateZ(grain.spin * age)
                .scale(grain.size, grain.size * 0.78f, length);
            for (int face = 0; face < FACES.length; face++) {
                float value = SHADE[face] * light * grain.shade;
                int r = Math.min(255, (int)(255 * value));
                int green = (int)((grain.badlands ? 136 : 208) * value);
                int blue = (int)((grain.badlands ? 60 : 133) * value);
                for (int corner : FACES[face]) {
                    out.vertex(matrix, (corner & 1) == 0 ? -1 : 1, (corner & 2) == 0 ? -1 : 1,
                        (corner & 4) == 0 ? -1 : 1).color(r, green, blue, (int)(235 * fade));
                }
            }
        }
        consumers.draw(LAYER);
    }

    // Corner bits encode the signs of X, Y and Z. Wind stretches the local Z axis.
    private static final int[][] FACES = {
        {2, 6, 7, 3}, {0, 1, 5, 4}, {1, 3, 7, 5}, {0, 4, 6, 2}, {4, 5, 7, 6}, {0, 2, 3, 1}
    };
    private static final float[] SHADE = {1, 0.55f, 0.88f, 0.70f, 0.79f, 0.63f};

}
