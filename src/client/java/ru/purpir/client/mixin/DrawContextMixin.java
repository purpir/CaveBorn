package ru.purpir.client.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Util;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.purpir.enchantment.SolarAwakening;

@Mixin(DrawContext.class)
public abstract class DrawContextMixin {
    @Unique private static final int[][] caveborn$bolts = {
        {4, 3, 2, 1, 0, 3, 3, 2, 1, 0, 4, 3, 2, 2, 1, 0},
        {2, 2, 1, 0, 4, 3, 2, 1, 1, 0, 0, 3, 2, 2, 1, 2},
        {5, 4, 3, 2, 1, 0, 0, 4, 3, 2, 1, 0, 3, 2, 1, 0}
    };

    @Inject(method = "drawItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/world/World;Lnet/minecraft/item/ItemStack;III)V",
        at = @At("HEAD"))
    private void caveborn$drawAwakening(LivingEntity entity, World world, ItemStack stack, int x, int y, int seed,
                                        CallbackInfo ci) {
        int rank = SolarAwakening.rank(stack);
        if (rank == 0) {
            return;
        }

        DrawContext context = (DrawContext) (Object) this;
        long time = Util.getMeasuringTimeMs() + seed * 31L;
        int pulse = (int) (10 * Math.sin(time * 0.005));
        int color = rank == 1 ? 0xffc235 : rank == 2 ? 0x42ebff : 0xb169ff;
        for (int i = 0; i < 4; i++) {
            int glow = ((16 + rank * 6 + pulse) << 24) | color;
            context.fill(x + i, y + 3 - i, x + 16 - i, y + 13 + i, glow);
        }

        if (rank >= 2) {
            int frame = (int) (time / (rank == 2 ? 180 : 105));
            caveborn$bolt(context, x, y, frame, rank == 3, false);
            caveborn$bolt(context, x, y, frame + 4, rank == 3, true);
        }
    }

    @Unique
    private static void caveborn$bolt(DrawContext context, int x, int y, int frame, boolean strong, boolean mirror) {
        int[] path = caveborn$bolts[Math.floorMod(frame, caveborn$bolts.length)];
        int start = strong ? 0 : (frame & 7);
        int height = strong ? 16 : 8;
        int halo = strong ? 0x88895cff : 0x663af4ff;
        int core = strong ? 0xfffff5bc : 0xd5c2ffff;
        for (int i = 0; i < height; i++) {
            int edge = path[start + i];
            int previous = i == 0 ? edge : path[start + i - 1];
            int px = x + (mirror ? 15 - edge : edge);
            int py = y + start + i;
            int width = edge - previous > 1 ? edge - previous + 1 : 1;
            int left = mirror ? px : px - width + 1;
            context.fill(left - 1, py, left + width + 1, py + 1, halo);
            context.fill(left, py, left + width, py + 1, core);
        }
    }
}
