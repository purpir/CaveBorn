package ru.purpir.event;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import ru.purpir.Caveborn;
import ru.purpir.block.LockedMinerCrateBlock;
import ru.purpir.block.entity.LockedMinerCrateBlockEntity;
import ru.purpir.block.ModBlocks;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.item.ModItems;

public final class SolarRustedMinerKeyHandler {
    private static final int SEARCH_RADIUS = 500;
    private static final int COOLDOWN_TICKS = 100;
    public static final int SPARK_TICK = 20;
    public static final int RETURN_TICK = 42;
    public static final int ANSWER_TICK = 60;

    public record Call(Vec3d origin, long start, boolean right) {}
    public static final AttachmentType<Call> ACTIVE = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "miner_key_call"), builder -> builder.syncWith(PacketCodec.tuple(
            Vec3d.PACKET_CODEC, Call::origin, PacketCodecs.VAR_LONG, Call::start,
            PacketCodecs.BOOLEAN, Call::right, Call::new), AttachmentSyncPredicate.all()));

    private SolarRustedMinerKeyHandler() {
    }

    public static void register() {
        UseItemCallback.EVENT.register(SolarRustedMinerKeyHandler::onUseItem);
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) ->
            player.removeAttached(ACTIVE));
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (var player : world.getPlayers()) {
                Call call = player.getAttached(ACTIVE);
                if (call == null) continue;
                long age = world.getTime() - call.start();
                if (!player.isAlive() || player.isSpectator()) {
                    player.removeAttached(ACTIVE);
                } else if (age >= ANSWER_TICK) {
                    player.removeAttached(ACTIVE);
                    answer(world, player);
                } else if (age == SPARK_TICK) {
                    world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
                        SoundCategory.PLAYERS, 0.8F, 1.8F);
                }
            }
        });
    }

    // Offset from the eye so the column doesn't pass through the first-person camera.
    public static Vec3d handPosition(PlayerEntity player, float delta, boolean right) {
        float yaw = player.getYaw(delta);
        return player.getLerpedPos(delta).add(0, player.getEyeY() - player.getY() - 0.44, 0)
            .add(Vec3d.fromPolar(0, yaw).multiply(0.72))
            .add(Vec3d.fromPolar(0, yaw + 90).multiply(right ? 0.32 : -0.32));
    }

    private static ActionResult onUseItem(PlayerEntity player, net.minecraft.world.World world, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (!stack.isOf(ModItems.RUSTED_MINER_KEY) || !SolarInfusionSystem.isInfused(stack)) {
            return ActionResult.PASS;
        }

        if (world.isClient()) {
            return ActionResult.SUCCESS;
        }

        if (!(player instanceof ServerPlayerEntity serverPlayer) || !(world instanceof ServerWorld serverWorld)) {
            return ActionResult.FAIL;
        }

        if (player.getItemCooldownManager().isCoolingDown(stack)) {
            return ActionResult.FAIL;
        }

        // Use the dimension's clock so weather and cave lighting never block a daytime search.
        long time = serverWorld.getDimension().fixedTime().orElse(serverWorld.getTimeOfDay());
        int tick = Math.floorMod(time, 24_000);
        if (tick >= 13_000 && tick < 23_000) {
            player.sendMessage(Text.translatable("ability.caveborn.rusted_key.night"), true);
            return ActionResult.FAIL;
        }

        boolean right = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        Vec3d origin = handPosition(player, 1, right);
        player.setAttached(ACTIVE, new Call(origin, world.getTime(), right));
        player.getItemCooldownManager().set(stack, COOLDOWN_TICKS);
        serverWorld.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.9F, 1.35F);
        serverWorld.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.55F, 0.65F);
        damageKey(serverWorld, serverPlayer, stack);
        return ActionResult.SUCCESS;
    }

    private static void answer(ServerWorld world, ServerPlayerEntity player) {
        BlockPos cratePos = findNearestLockedCrate(world, player.getBlockPos());
        if (cratePos == null) {
            player.sendMessage(Text.translatable("ability.caveborn.rusted_key.not_found"), true);
        } else {
            int distance = (int) Math.ceil(Math.sqrt(player.getBlockPos().getSquaredDistance(cratePos)));
            player.sendMessage(Text.translatable("ability.caveborn.rusted_key.distance", distance), true);
        }
        world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_HIT,
            SoundCategory.PLAYERS, 0.9F, cratePos == null ? 0.75F : 1.55F);
    }

    private static BlockPos findNearestLockedCrate(ServerWorld world, BlockPos origin) {
        int radiusChunks = (SEARCH_RADIUS + 15) / 16;
        ChunkPos centerChunk = new ChunkPos(origin);
        BlockPos nearest = null;
        double nearestDistance = SEARCH_RADIUS * SEARCH_RADIUS;

        for (int chunkX = centerChunk.x - radiusChunks; chunkX <= centerChunk.x + radiusChunks; chunkX++) {
            for (int chunkZ = centerChunk.z - radiusChunks; chunkZ <= centerChunk.z + radiusChunks; chunkZ++) {
                Chunk chunk = world.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (!(chunk instanceof WorldChunk worldChunk)) {
                    continue;
                }

                for (BlockEntity blockEntity : worldChunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof LockedMinerCrateBlockEntity)) {
                        continue;
                    }

                    BlockPos pos = blockEntity.getPos();
                    double distance = origin.getSquaredDistance(pos);
                    if (distance >= nearestDistance) {
                        continue;
                    }

                    BlockState state = world.getBlockState(pos);
                    if (state.isOf(ModBlocks.LOCKED_MINER_CRATE) && state.get(LockedMinerCrateBlock.LOCKED)) {
                        nearest = pos.toImmutable();
                        nearestDistance = distance;
                    }
                }
            }
        }

        if (nearest != null) {
            return nearest;
        }

        for (BlockPos pos : BlockPos.iterateOutwards(origin, 32, 32, 32)) {
            BlockState state = world.getBlockState(pos);
            if (state.isOf(ModBlocks.LOCKED_MINER_CRATE) && state.get(LockedMinerCrateBlock.LOCKED)) {
                return pos.toImmutable();
            }
        }

        return null;
    }

    private static void damageKey(ServerWorld world, ServerPlayerEntity player, ItemStack stack) {
        if (player.isCreative()) {
            return;
        }

        boolean willBreak = stack.getDamage() >= stack.getMaxDamage() - 1;
        stack.damage(1, player, player.getPreferredEquipmentSlot(stack));
        if (willBreak) {
            LightningEntity lightning = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
            if (lightning != null) {
                lightning.refreshPositionAfterTeleport(Vec3d.ofBottomCenter(player.getBlockPos()));
                world.spawnEntity(lightning);
            }
        }
    }
}
