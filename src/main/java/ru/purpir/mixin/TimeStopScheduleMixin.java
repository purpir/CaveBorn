package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.tick.OrderedTick;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.purpir.event.TimeStop;

@Mixin(WorldAccess.class)
interface TimeStopScheduleMixin {
    // Both overloads, with and without explicit priority. New timers start on thaw.
    @ModifyReturnValue(method = "createOrderedTick", at = @At("RETURN"))
    private <T> OrderedTick<T> caveborn$delayNewTick(OrderedTick<T> tick) {
        if (!(this instanceof ServerWorld world)) return tick;
        int delay = TimeStop.remaining(world, tick.pos());
        return delay == 0 ? tick : new OrderedTick<>(tick.type(), tick.pos(),
            tick.triggerTick() + delay, tick.priority(), tick.subTickOrder());
    }
}
