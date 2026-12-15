package ru.purpir.block.entity;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import ru.purpir.block.LaserTransmitterBlock;
import ru.purpir.block.LaserTransmitterMode;

public class LaserTransmitterBlockEntity extends BlockEntity {
    private long lastBeamTick = Long.MIN_VALUE;

    public LaserTransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LASER_TRANSMITTER, pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, LaserTransmitterBlockEntity entity) {
        if (!(world instanceof ServerWorld serverWorld)) return;
        Direction facing = state.get(LaserTransmitterBlock.FACING);
        if (state.get(LaserTransmitterBlock.MODE) == LaserTransmitterMode.OUTPUT) {
            if (entity.lastBeamTick != serverWorld.getTime()) setPower(serverWorld, pos, state, 0);
            return;
        }

        int power = LaserTransmitterBlock.readInputPower(serverWorld, pos, facing);
        setPower(serverWorld, pos, state, power);
        if (power <= 0) return;

        int remaining = power;
        for (int distance = 1; distance <= 32 && remaining > 0; distance++) {
            BlockPos targetPos = pos.offset(facing, distance);
            BlockState targetState = serverWorld.getBlockState(targetPos);
            if (targetState.getBlock() instanceof LaserTransmitterBlock) {
                if (LaserTransmitterBlock.acceptsBeam(targetState, facing)) {
                    if (serverWorld.getBlockEntity(targetPos) instanceof LaserTransmitterBlockEntity target) {
                        target.receiveBeam(serverWorld, targetPos, targetState, remaining - 1);
                    }
                }
                break;
            }
            if (targetState.isAir()) continue;
            if (LaserTransmitterBlock.isPassThrough(targetState)) {
                remaining--;
                continue;
            }
            break;
        }
    }

    private static void setPower(ServerWorld world, BlockPos pos, BlockState state, int power) {
        power = Math.max(0, Math.min(15, power));
        if (state.get(LaserTransmitterBlock.POWER) != power) {
            world.setBlockState(pos, state.with(LaserTransmitterBlock.POWER, power), 3);
            world.updateNeighborsAlways(pos, state.getBlock(), null);
        }
    }

    private void receiveBeam(ServerWorld world, BlockPos pos, BlockState state, int power) {
        lastBeamTick = world.getTime();
        setPower(world, pos, state, power);
    }
}
