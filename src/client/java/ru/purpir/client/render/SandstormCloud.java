package ru.purpir.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.BiomeKeys;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import ru.purpir.Caveborn;

import java.util.OptionalInt;
import java.util.Random;

/** The shader integrates airborne dust between the camera and the nearest visible surface. */
final class SandstormCloud {
    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.POST_EFFECT_PROCESSOR_SNIPPET)
            .withLocation(Identifier.of(Caveborn.MOD_ID, "pipeline/sandstorm_volume"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(Identifier.of(Caveborn.MOD_ID, "core/sandstorm_volume"))
            .withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false)
            .withSampler("Depth").withSampler("Terrain")
            .withUniform("Storm", UniformType.UNIFORM_BUFFER).build());

    // Two world-aligned height/biome maps and a wrapping noise tile share one upload.
    private static final int NEAR = 64, FAR = 80, NOISE = 128;
    private static final int[] coverage = new int[FAR * FAR], blurred = new int[FAR * FAR];
    private static NativeImageBackedTexture terrain;
    private static Vec3d last = Vec3d.ZERO, drift = Vec3d.ZERO;
    private static int cx, cz, refresh, bottom, top;
    private static boolean nearby, active;

    static void clear() {
        if (terrain != null) terrain.close();
        terrain = null;
        refresh = 0;
        active = nearby = false;
        last = drift = Vec3d.ZERO;
    }

    static boolean nearby() {
        return nearby;
    }

    static void tick(ClientWorld world, BlockPos eye, Vec3d flow, boolean outside) {
        last = drift;
        drift = drift.add(flow.multiply(0.35));
        if (!outside) {
            active = false;
            refresh = 0;
            return;
        }
        if (--refresh > 0 && Math.abs(eye.getX() - cx) < 6 && Math.abs(eye.getZ() - cz) < 6) return;
        if (terrain == null) {
            terrain = new NativeImageBackedTexture("CaveBorn storm terrain", NEAR + FAR, FAR + NOISE + 1, false);
            terrain.setFilter(true, false);
            var noise = new Random(712345);
            int[] tile = noise.ints(NOISE * NOISE, 0, 256).toArray();
            // Store adjacent Z slices in RG for a trilinear noise lookup in one texture fetch.
            for (int z = 0; z <= NOISE; z++) for (int x = 0; x <= NOISE; x++) {
                int value = tile[(z % NOISE) * NOISE + x % NOISE];
                int next = tile[((z + 17) % NOISE) * NOISE + (x + 37) % NOISE];
                terrain.getImage().setColorArgb(x, FAR + z, 0xff000000 | value << 16 | next << 8);
            }
        }
        cx = eye.getX() & ~3;
        cz = eye.getZ() & ~3;
        bottom = Integer.MAX_VALUE;
        top = Integer.MIN_VALUE;
        sample(world, terrain.getImage(), 0, NEAR, 1);
        nearby = top >= bottom && eye.getY() >= bottom - 6 && eye.getY() < top + 18;
        sample(world, terrain.getImage(), NEAR, FAR, 4);
        active = top >= bottom;
        refresh = active ? 5 : 12;
        if (active) terrain.upload();
    }

    private static void sample(ClientWorld world, NativeImage image, int offset, int width, int step) {
        var pos = new BlockPos.Mutable();
        for (int z = 0; z < width; z++) for (int x = 0; x < width; x++) {
            pos.set(cx + (x - width / 2) * step + step / 2, 0, cz + (z - width / 2) * step + step / 2);
            int y = world.isChunkLoaded(pos) ? world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos)
                : world.getBottomY();
            int mask = 0;
            if (y > world.getBottomY()) {
                var biome = world.getBiome(pos.setY(y + 1));
                if (biome.isIn(BiomeTags.IS_BADLANDS)) mask = 0xff0000;
                else if (biome.matchesKey(BiomeKeys.DESERT)) mask = 0xff;
                if (mask != 0) {
                    if (!world.getFluidState(pos.setY(y - 1)).isEmpty()) mask &= 0x7f007f;
                    bottom = Math.min(bottom, y);
                    top = Math.max(top, y);
                }
            }
            // RG stores height in two bytes so interpolation is linear even above Y=191.
            int height = y - world.getBottomY();
            coverage[z * width + x] = mask;
            image.setColorArgb(offset + x, z, (height & 255) << 16 | (height & 0xff00));
        }
        // Blend sand colours and shorelines across the biome boundary without blurring
        // the height of roofs. Each colour has 16 bits of space during convolution.
        int radius = step == 1 ? 3 : 1;
        blur(coverage, blurred, width, radius, 1);
        blur(blurred, coverage, width, radius, width);
        for (int z = 0; z < width; z++) for (int x = 0; x < width; x++) {
            int dust = coverage[z * width + x];
            int height = image.getColorArgb(offset + x, z);
            image.setColorArgb(offset + x, z, height | (dust & 255) | ((dust & 0xff0000) << 8));
        }
    }

    private static void blur(int[] source, int[] dest, int width, int radius, int stride) {
        int shift = radius == 3 ? 4 : 2;
        for (int row = 0; row < width; row++) {
            int base = stride == 1 ? row * width : row;
            for (int i = 0; i < width; i++) {
                int sum = 0;
                for (int d = -radius; d <= radius; d++)
                    sum += (radius + 1 - Math.abs(d)) * source[base + Math.clamp(i + d, 0, width - 1) * stride];
                dest[base + i * stride] = (sum >>> shift) & 0xff00ff;
            }
        }
    }

    static void render(Framebuffer main, Matrix4f view, Matrix4f projection, Vec3d eye, float delta,
                       int floor, float light, float density) {
        if (!active || density <= 0 || eye.y < bottom - 160 || eye.y > top + 192) return;
        var device = RenderSystem.getDevice();
        Vec3d moving = eye.subtract(last.lerp(drift, delta));
        try (var stack = MemoryStack.stackPush()) {
            var data = stack.malloc(112);
            new Matrix4f(projection).mul(view).invert().get(0, data);
            data.position(64);
            data.putFloat((float)(eye.x - cx)).putFloat((float)(eye.y - floor)).putFloat((float)(eye.z - cz)).putFloat(density);
            data.putFloat((float)(moving.x % 2048)).putFloat((float)(moving.z % 2048)).putFloat(light).putFloat(0);
            data.putFloat((float)(bottom - eye.y - 1.5)).putFloat((float)(top + 35 - eye.y)).putFloat(0).putFloat(0).flip();
            try (var uniform = device.createBuffer(() -> "Sandstorm volume", GpuBuffer.USAGE_UNIFORM, data);
                 var pass = device.createCommandEncoder().createRenderPass(() -> "Sandstorm volume",
                     main.getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(PIPELINE);
                pass.bindSampler("Depth", main.getDepthAttachmentView());
                pass.bindSampler("Terrain", terrain.getGlTextureView());
                pass.setUniform("Storm", uniform);
                pass.draw(0, 3);
            }
        }
    }
}
