package ru.purpir.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.FlintAndSteelItem;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarCastVisual;
import ru.purpir.eventaltar.EventAltarHandler;

@Mixin(FlintAndSteelItem.class)
public class FlintAndSteelItemMixin {
    // Only extend the vanilla fire-placement branch. Campfires, candles and normal flint keep their usual behavior.
    @WrapOperation(method = "useOnBlock", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;I)Z"))
    private boolean caveborn$solarFireLine(World world, BlockPos first, BlockState fire, int flags,
                                           Operation<Boolean> original, ItemUsageContext context) {
        boolean placed = original.call(world, first, fire, flags);
        if (!placed || !(world instanceof ServerWorld server) || !SolarInfusionSystem.isInfused(context.getStack())
                || !(world.getBlockState(first).getBlock() instanceof AbstractFireBlock)) return placed;
        PlayerEntity player = context.getPlayer();
        if (player == null || player.isSpectator() || !player.canModifyAt(server, first)) return placed;
        if (player instanceof ServerPlayerEntity caster) EventAltarHandler.onSolarItemUsed(caster, context.getStack());
        Direction direction = context.getHorizontalPlayerFacing();
        if (context.getSide().getAxis().isHorizontal() && direction.getAxis() == context.getSide().getAxis()) {
            direction = context.getSide().rotateYClockwise();
        }
        // Vanilla decides whether these fire blocks spread and burn nearby blocks.
        int length = 0;
        for (int i = 0; i < 7; i++) {
            BlockPos pos = first.offset(direction, i);
            if (i > 0) {
                if (!server.isInBuildLimit(pos) || !server.getWorldBorder().contains(pos)
                        || !server.isChunkLoaded(pos) || !player.canModifyAt(server, pos)
                        || !player.canPlaceOn(pos, context.getSide(), context.getStack())
                        || !server.getBlockState(pos).isAir()) break;
                BlockState state = AbstractFireBlock.getState(server, pos);
                if (!state.canPlaceAt(server, pos) || !server.setBlockState(pos, state, flags)) break;
                server.emitGameEvent(player, GameEvent.BLOCK_PLACE, pos);
            }
            length++;
        }
        SolarCastVisual.flint(server, first, direction, length);
        return placed;
    }
}
