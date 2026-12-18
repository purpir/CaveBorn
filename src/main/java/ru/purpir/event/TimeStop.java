package ru.purpir.event;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.block.WireOrientation;
import net.minecraft.world.tick.BasicTickScheduler;
import net.minecraft.world.tick.ChunkTickScheduler;
import net.minecraft.world.tick.OrderedTick;
import ru.purpir.Caveborn;
import ru.purpir.api.SolarInfusionApi;
import ru.purpir.config.SolarAbilityConfig;
import ru.purpir.eventaltar.EventAltarHandler;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record TimeStop(Vec3d center, long start) {
    public static final double RADIUS = 7.5;
    public static final int DURATION = 15 * 20;
    private static final int COOLDOWN = 180 * 20;
    private static final Codec<TimeStop> CODEC = RecordCodecBuilder.create(i -> i.group(
        Vec3d.CODEC.fieldOf("center").forGetter(TimeStop::center),
        Codec.LONG.fieldOf("start").forGetter(TimeStop::start)).apply(i, TimeStop::new));
    private static final AttachmentType<List<TimeStop>> FIELDS = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "time_stops"), b -> b.persistent(CODEC.listOf()).syncWith(
            PacketCodec.tuple(Vec3d.PACKET_CODEC, TimeStop::center, PacketCodecs.VAR_LONG, TimeStop::start,
                TimeStop::new).collect(PacketCodecs.toList()), AttachmentSyncPredicate.all()));
    private static final AttachmentType<Long> READY = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "clock_ready"), b -> b.persistent(Codec.LONG).copyOnDeath());

    private record Update(BlockPos pos, Block source, WireOrientation orientation, boolean notifyNeighbors) {
        private static final Codec<Update> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(Update::pos),
            Registries.BLOCK.getCodec().fieldOf("source").forGetter(Update::source),
            Codec.INT.fieldOf("orientation").forGetter(u -> u.orientation == null ? -1 : u.orientation.ordinal()),
            Codec.BOOL.fieldOf("notifyNeighbors").forGetter(Update::notifyNeighbors)
        ).apply(i, (pos, source, id, notifyNeighbors) ->
            new Update(pos, source, id < 0 ? null : WireOrientation.fromOrdinal(id), notifyNeighbors)));
    }

    private static final AttachmentType<Set<Update>> UPDATES = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "paused_neighbors"), b -> b.persistent(
            Update.CODEC.listOf().xmap(LinkedHashSet::new, List::copyOf)));

    public static boolean deferNeighbor(World world, BlockPos pos, Block source, WireOrientation orientation, boolean notifyNeighbors) {
        if (!(world instanceof ServerWorld) || remaining(world, pos) == 0) return false;
        var updates = world.getAttached(UPDATES);
        if (updates == null) {
            updates = new LinkedHashSet<>();
            world.setAttached(UPDATES, updates);
        }
        updates.add(new Update(pos.toImmutable(), source, orientation, notifyNeighbors));
        return true;
    }

    public static void register() {
        SolarInfusionApi.registerInfusable(Items.CLOCK);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> restoreCooldown(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> restoreCooldown(player));
        UseItemCallback.EVENT.register((player, world, hand) -> {
            var stack = player.getStackInHand(hand);
            if (player.isSpectator() || !stack.isOf(Items.CLOCK) || !SolarInfusionApi.isInfused(stack))
                return ActionResult.PASS;
            if (player.getItemCooldownManager().isCoolingDown(stack)) return ActionResult.FAIL;
            if (player instanceof ServerPlayerEntity caster) {
                if (!SolarAbilityConfig.getInstance().isAbilityEnabled("clock")) {
                    player.sendMessage(Text.translatable("ability.caveborn.disabled"), true);
                    return ActionResult.FAIL;
                }
                if (restoreCooldown(caster)) return ActionResult.FAIL;
                player.setAttached(READY, world.getTime() + COOLDOWN);
                player.getItemCooldownManager().set(Items.CLOCK.getDefaultStack(), COOLDOWN);
                new TimeStop(player.getBoundingBox().getCenter(), world.getTime()).open(caster.getEntityWorld());
                EventAltarHandler.onSolarItemUsed(caster, stack);
                stack.decrementUnlessCreative(1, caster);
            }
            return ActionResult.SUCCESS;
        });
        ServerTickEvents.END_WORLD_TICK.register(TimeStop::expire);
    }

    public static void clearCooldown(ServerPlayerEntity player) {
        player.removeAttached(READY);
    }

    private static boolean restoreCooldown(ServerPlayerEntity player) {
        long left = player.getAttachedOrElse(READY, 0L) - player.getEntityWorld().getTime();
        if (left <= 0) return false;
        player.getItemCooldownManager().set(Items.CLOCK.getDefaultStack(), (int) left);
        return true;
    }

    public static List<TimeStop> fields(World world) {
        return world.getAttachedOrElse(FIELDS, List.of());
    }

    public static boolean frozen(Entity entity) {
        if (entity instanceof PlayerEntity) return false;
        var pos = entity.getEntityPos();
        return frozen(entity.getEntityWorld(), pos.x, pos.y, pos.z);
    }

    public static boolean frozen(World world, double x, double y, double z) {
        var fields = fields(world);
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).center.squaredDistanceTo(x, y, z) <= RADIUS * RADIUS) return true;
        }
        return false;
    }

    public static int remaining(World world, BlockPos pos) {
        long end = 0;
        var fields = fields(world);
        for (int i = 0; i < fields.size(); i++) {
            var field = fields.get(i);
            if (field.contains(pos)) end = Math.max(end, field.start + DURATION);
        }
        // The last frozen tick runs before END_WORLD_TICK removes the field.
        return end == 0 ? 0 : (int) Math.max(1, end - world.getTime());
    }

    private boolean contains(BlockPos pos) {
        return center.squaredDistanceTo(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= RADIUS * RADIUS;
    }

    private void open(ServerWorld world) {
        // Shift queued ticks once, preserving delays and redstone priority across overlapping fields.
        for (int x = MathHelper.floor(center.x - RADIUS) >> 4; x <= MathHelper.floor(center.x + RADIUS) >> 4; x++) {
            for (int z = MathHelper.floor(center.z - RADIUS) >> 4; z <= MathHelper.floor(center.z + RADIUS) >> 4; z++) {
                var chunk = world.getChunkManager().getWorldChunk(x, z);
                if (chunk == null) continue;
                delay(world, chunk.getBlockTickScheduler());
                delay(world, chunk.getFluidTickScheduler());
            }
        }
        var active = new ArrayList<>(fields(world));
        active.add(this);
        world.setAttached(FIELDS, List.copyOf(active));
        world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_BEACON_DEACTIVATE,
            SoundCategory.PLAYERS, 1.8f, .65f);
        world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
            SoundCategory.PLAYERS, 2f, .55f);
    }

    private <T> void delay(ServerWorld world, BasicTickScheduler<T> scheduler) {
        if (!(scheduler instanceof ChunkTickScheduler<T> queue)) return;
        var paused = queue.getQueueAsStream().filter(t -> contains(t.pos())).toList();
        if (paused.isEmpty()) return;
        queue.removeTicksIf(t -> contains(t.pos()));
        for (var t : paused) {
            long time = t.triggerTick() + DURATION - remaining(world, t.pos());
            queue.scheduleTick(new OrderedTick<>(t.type(), t.pos(), time, t.priority(), t.subTickOrder()));
        }
    }

    private static void expire(ServerWorld world) {
        var active = fields(world);
        // Fields are appended in start order and all have the same lifetime.
        if (active.isEmpty() || world.getTime() - active.getFirst().start < DURATION) return;
        var keep = new ArrayList<TimeStop>();
        for (var field : active) {
            if (world.getTime() - field.start < DURATION) keep.add(field);
            else field.burst(world);
        }
        world.setAttached(FIELDS, List.copyOf(keep));
        // Replay against current states. Updates in another sphere will be queued again.
        var updates = world.removeAttached(UPDATES);
        if (updates != null) {
            for (var u : updates) {
                world.updateNeighbor(world.getBlockState(u.pos), u.pos, u.source, u.orientation, u.notifyNeighbors);
            }
        }
    }

    private void burst(ServerWorld world) {
        world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_GLASS_BREAK,
            SoundCategory.PLAYERS, 2f, .6f);
        world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK,
            SoundCategory.PLAYERS, 2f, 1.3f);
        world.spawnParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 80, 3, 3, 3, .18);
    }
}
