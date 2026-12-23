package ru.purpir.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WeatherRendering;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.world.Wind;

@Mixin(WeatherRendering.class)
abstract class WindWeatherMixin {
    @Unique private final Long2FloatOpenHashMap caveborn$exposure = new Long2FloatOpenHashMap();
    @Unique private long caveborn$sampleTick;
    @Unique private Wind caveborn$wind;
    @Unique private Vec3d caveborn$flow = Vec3d.ZERO;
    @Unique private Vec3d caveborn$slope = Vec3d.ZERO;

    @Inject(method = "renderPrecipitation", at = @At("HEAD"))
    private void caveborn$sample(CallbackInfo ci) {
        var world = MinecraftClient.getInstance().world;
        caveborn$wind = world == null ? null : Wind.openAir(world, false);
        caveborn$flow = world == null ? Vec3d.ZERO : caveborn$wind.push(0.13);
        if (world != null && caveborn$sampleTick != world.getTime()) {
            caveborn$sampleTick = world.getTime();
            caveborn$exposure.clear();
        }
    }

    // Sample once per column per tick, so rain outside a sheltered viewpoint still slants.
    @Inject(method = "renderPieces", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/render/VertexConsumer;vertex(FFF)Lnet/minecraft/client/render/VertexConsumer;"))
    private void caveborn$column(CallbackInfo ci, @Local WeatherRendering.Piece piece,
                                 @Local(argsOnly = true) Vec3d eye) {
        caveborn$slope = caveborn$flow;
        if (caveborn$flow == Vec3d.ZERO) return;
        int y = Math.max(piece.bottomY(), (int)Math.floor(eye.y));
        long key = BlockPos.asLong(piece.x(), y, piece.z());
        float factor = caveborn$exposure.getOrDefault(key, -1f);
        if (factor < 0) {
            Vec3d point = new Vec3d(piece.x() + 0.5, y + 0.5, piece.z() + 0.5);
            factor = caveborn$wind.exposure(MinecraftClient.getInstance().world, point);
            caveborn$exposure.put(key, factor);
        }
        if (factor < 1) caveborn$slope = caveborn$flow.multiply(factor);
    }

    // Shear the rain and snow sheets upwind around eye level.
    @WrapOperation(method = "renderPieces", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/VertexConsumer;vertex(FFF)Lnet/minecraft/client/render/VertexConsumer;"))
    private VertexConsumer caveborn$slant(VertexConsumer vertices, float x, float y, float z,
                                          Operation<VertexConsumer> original) {
        return original.call(vertices, x - y * (float) caveborn$slope.x, y, z - y * (float) caveborn$slope.z);
    }
}
