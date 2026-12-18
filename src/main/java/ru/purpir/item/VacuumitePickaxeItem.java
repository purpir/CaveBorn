package ru.purpir.item;

import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

public final class VacuumitePickaxeItem extends Item {
    private static final double RANGE = 12.0;
    private static final int COOLDOWN_TICKS = 10;

    public VacuumitePickaxeItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        if (hand != Hand.MAIN_HAND || user.isSpectator()) return ActionResult.PASS;
        ItemStack tool = user.getMainHandStack();
        if (user.getItemCooldownManager().isCoolingDown(tool)) return ActionResult.PASS;
        Vec3d eye = user.getEyePos();
        Vec3d end = eye.add(user.getRotationVector().multiply(RANGE));
        BlockHitResult hit = world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE,
            RaycastContext.FluidHandling.NONE, user));
        if (hit.getType() != HitResult.Type.BLOCK) return ActionResult.PASS;

        BlockPos pos = hit.getBlockPos();
        BlockState state = world.getBlockState(pos);
        if (state.getHardness(world, pos) < 0 || !user.canHarvest(state)) return ActionResult.PASS;
        if (world.isClient()) return ActionResult.SUCCESS;
        if (!(user instanceof ServerPlayerEntity player) || !mine(player, pos)) return ActionResult.FAIL;

        if (!tool.isEmpty()) player.getItemCooldownManager().set(tool, COOLDOWN_TICKS);
        var point = hit.getPos();
        player.getEntityWorld().spawnParticles(ParticleTypes.REVERSE_PORTAL,
            point.x, point.y, point.z, 12, 0.22, 0.22, 0.22, 0.04);
        return ActionResult.SUCCESS;
    }

    public static boolean mine(ServerPlayerEntity player, BlockPos pos) {
        ServerWorld world = player.getEntityWorld();
        return world.getWorldBorder().contains(pos) && world.canEntityModifyAt(player, pos)
            && player.interactionManager.tryBreakBlock(pos);
    }
}
