package ru.purpir.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.SimpleFramebufferFactory;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.util.ObjectAllocator;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import ru.purpir.Caveborn;
import ru.purpir.event.TimeStop;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;

public final class TimeStopRenderer {
    public interface FrozenParticle {
        boolean caveborn$pause();
    }

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.POST_EFFECT_PROCESSOR_SNIPPET)
            .withLocation(Identifier.of(Caveborn.MOD_ID, "pipeline/time_stop"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(Identifier.of(Caveborn.MOD_ID, "core/time_stop"))
            .withSampler("Scene").withSampler("Depth")
            .withUniform("TimeStopData", UniformType.UNIFORM_BUFFER).build());

    private static final class Ripple {
        boolean inside;
        float crossed = -20;
        float burst = -1;
    }

    private final Map<TimeStop, Ripple> ripples = new HashMap<>();

    public void clear() {
        ripples.clear();
    }

    public void render(ObjectAllocator pool, Vec3d eye, Matrix4f view, Matrix4f projection, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        var active = TimeStop.fields(client.world);
        if (active.isEmpty() && ripples.isEmpty()) return;
        for (TimeStop field : active) ripples.computeIfAbsent(field, key -> new Ripple());

        Matrix4f inverse = new Matrix4f(projection).mul(view);
        var frustum = new FrustumIntersection(inverse);
        inverse.invert();
        float scale = client.options.getDistortionEffectScale().getValue().floatValue();
        var iterator = ripples.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            TimeStop field = entry.getKey();
            Ripple fx = entry.getValue();
            float age = client.world.getTime() - field.start() + delta;
            if (fx.burst < 0 && !active.contains(field)) fx.burst = age;
            float burst = fx.burst < 0 ? 0 : (age - fx.burst) / 10f;
            if (burst >= 1) {
                iterator.remove();
                continue;
            }

            // Trigger crossings from the player, even when the third-person camera is outside.
            boolean inside = client.player.getBoundingBox().getCenter().squaredDistanceTo(field.center())
                <= TimeStop.RADIUS * TimeStop.RADIUS;
            if (fx.inside != inside) {
                fx.inside = inside;
                fx.crossed = age;
            }
            float pulse = Math.max(0, 1 - (age - fx.crossed) / 13f);
            Vec3d center = field.center().subtract(eye);
            if (pulse == 0 && !frustum.testSphere((float) center.x, (float) center.y, (float) center.z, 11)) continue;
            draw(pool, client.getFramebuffer(), inverse, center, age, pulse, burst, scale);
        }
    }

    private static void draw(ObjectAllocator pool, Framebuffer main, Matrix4f inverse, Vec3d center,
                             float age, float pulse, float burst, float scale) {
        int width = main.textureWidth, height = main.textureHeight;
        var factory = new SimpleFramebufferFactory(width, height, false, 0);
        Framebuffer copy = pool.acquire(factory);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var device = RenderSystem.getDevice();
            var encoder = device.createCommandEncoder();
            encoder.copyTextureToTexture(main.getColorAttachment(), copy.getColorAttachment(),
                0, 0, 0, 0, 0, width, height);
            var data = stack.malloc(96);
            inverse.get(0, data);
            data.position(64);
            data.putFloat((float) center.x).putFloat((float) center.y).putFloat((float) center.z).putFloat((float) TimeStop.RADIUS);
            data.putFloat(age / 20f).putFloat(pulse).putFloat(burst).putFloat(scale).flip();
            try (var uniform = device.createBuffer(() -> "Time stop", GpuBuffer.USAGE_UNIFORM, data);
                 var pass = encoder.createRenderPass(() -> "Time stop", main.getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(PIPELINE);
                pass.bindSampler("Scene", copy.getColorAttachmentView());
                pass.bindSampler("Depth", main.getDepthAttachmentView());
                pass.setUniform("TimeStopData", uniform);
                pass.draw(0, 3);
            }
        } finally {
            pool.release(factory, copy);
        }
    }
}
