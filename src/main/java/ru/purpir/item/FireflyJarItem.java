package ru.purpir.item;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Bucketable;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.entity.ModEntities;

public final class FireflyJarItem extends Item {
    public FireflyJarItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        if (player.isSpectator()) return ActionResult.PASS;
        if (!(world instanceof ServerWorld server)) return ActionResult.SUCCESS;

        var swarm = ModEntities.CAVE_FIREFLY.create(server, SpawnReason.BUCKET);
        if (swarm == null) return ActionResult.FAIL;
        var hit = player.raycast(1.5, 1, false);
        Vec3d center = hit.getPos();
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            center = center.add(Vec3d.of(block.getSide().getVector()).multiply(swarm.getWidth() / 2 + 0.01));
        }
        swarm.refreshPositionAndAngles(center.add(0, -swarm.getHeight() / 2, 0), player.getYaw(), 0);
        if (!world.isInBuildLimit(swarm.getBlockPos()) || !world.getWorldBorder().contains(swarm.getBlockPos())
                || !world.isSpaceEmpty(swarm) || world.containsFluid(swarm.getBoundingBox())) return ActionResult.FAIL;

        ItemStack jar = player.getStackInHand(hand);
        var data = jar.get(DataComponentTypes.BUCKET_ENTITY_DATA);
        if (data != null) Bucketable.copyDataFromNbt(swarm, data.copyNbt());
        swarm.setCustomName(jar.get(DataComponentTypes.CUSTOM_NAME));
        swarm.setPersistent();
        if (!server.spawnEntity(swarm)) return ActionResult.FAIL;

        swarm.playSound(SoundEvents.ITEM_BOTTLE_EMPTY, 0.7f, 1.4f);
        return ActionResult.SUCCESS.withNewHandStack(new ItemStack(ModItems.JAR));
    }
}
