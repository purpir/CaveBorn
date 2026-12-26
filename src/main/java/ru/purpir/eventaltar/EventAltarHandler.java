package ru.purpir.eventaltar;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.util.Identifier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.block.ModBlocks;
import ru.purpir.multiblock.MultiblockManager;
import ru.purpir.multiblock.MultiblockStructure;
import ru.purpir.network.ModPackets;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class EventAltarHandler {
    private static final int SCAN_INTERVAL_TICKS = 20;
    private static final int SCAN_RADIUS = 6;
    private static final AttachmentType<Set<BlockPos>> KNOWN = AttachmentRegistry.create(
        Identifier.of("caveborn", "loaded_altars"));
    private static final AttachmentType<Interaction> OPEN = AttachmentRegistry.create(
        Identifier.of("caveborn", "altar_interaction"));
    private record Interaction(ServerWorld world, BlockPos origin, BlockPos part, long board) {}

    private EventAltarHandler() {}

    public static void register() {
        AltarRewards.register();
        AltarChallenges.register();
        ServerTickEvents.END_WORLD_TICK.register(EventAltarHandler::tickWorld);
        UseBlockCallback.EVENT.register(EventAltarHandler::onUseBlock);
        ServerPlayNetworking.registerGlobalReceiver(ModPackets.AltarActionPayload.ID,
            (payload, context) -> handleAction(context.player(), payload.data()));
    }

    private static void tickWorld(ServerWorld world) {
        if (world.getTime() % SCAN_INTERVAL_TICKS != 0) return;
        var known = world.getAttachedOrCreate(KNOWN, HashSet::new);
        known.removeIf(origin -> {
            if (!loaded(world, origin)) return true;
            if (isValidAltar(world, origin)) return false;
            unregisterAltar(world, origin);
            return true;
        });
        for (var player : world.getPlayers()) {
            if (player.isSpectator()) continue;
            BlockPos center = player.getBlockPos();
            for (var pos : BlockPos.iterate(center.add(-SCAN_RADIUS, -SCAN_RADIUS, -SCAN_RADIUS),
                    center.add(SCAN_RADIUS, SCAN_RADIUS, SCAN_RADIUS))) {
                if (world.isChunkLoaded(pos) && world.getBlockState(pos).isOf(Blocks.RESPAWN_ANCHOR)
                        && !known.contains(pos) && isValidAltar(world, pos)) {
                    activateAltar(world, pos.toImmutable());
                }
            }
        }
    }

    private static boolean canAccess(ServerPlayerEntity player, ServerWorld world, BlockPos part) {
        return player.isAlive() && !player.isSpectator() && player.getEntityWorld() == world
            && world.getWorldBorder().contains(part) && player.canInteractWithBlockAt(part, 0)
            && world.isChunkLoaded(part);
    }

    private static ActionResult onUseBlock(net.minecraft.entity.player.PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        if (!(world instanceof ServerWorld server) || !(player instanceof ServerPlayerEntity user)
                || !canAccess(user, server, hit.getBlockPos())) return ActionResult.PASS;
        BlockPos origin = findValidAltarOrigin(world, hit.getBlockPos());
        if (origin == null) return ActionResult.PASS;
        activateAltar(server, origin);
        openScreen(user, origin, hit.getBlockPos().toImmutable());
        return ActionResult.SUCCESS;
    }

    public static void activateAltar(ServerWorld world, BlockPos origin) {
        if (!isValidAltar(world, origin)) return;
        world.getAttachedOrCreate(KNOWN, HashSet::new).add(origin.toImmutable());
        var manager = MultiblockManager.getInstance(world);
        var previous = manager.getStructureByOrigin(origin);
        if (previous != null && previous.getBlockState(BlockPos.ORIGIN).isOf(Blocks.RESPAWN_ANCHOR)) return;
        var structure = manager.createStructure(origin.toImmutable());
        addAltarLayer(world, structure, -2);
        addAltarLayer(world, structure, 2);
        addIfPresent(world, structure, BlockPos.ORIGIN.down());
        addIfPresent(world, structure, BlockPos.ORIGIN);
        addIfPresent(world, structure, BlockPos.ORIGIN.up());
        manager.registerStructure(structure);
        strikeLightning(world, origin);
        world.spawnParticles(ParticleTypes.END_ROD, origin.getX() + 0.5, origin.getY() + 1.4, origin.getZ() + 0.5, 70, 1.1, 0.8, 1.1, 0.08);
        world.spawnParticles(ParticleTypes.FIREWORK, origin.getX() + 0.5, origin.getY() + 1.2, origin.getZ() + 0.5, 35, 0.9, 0.55, 0.9, 0.08);
        world.playSound(null, origin, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.BLOCKS, 1.2F, 0.75F);
    }

    public static void forgetAltar(World world, BlockPos origin) {
        if (!(world instanceof ServerWorld server)) return;
        var known = server.getAttached(KNOWN);
        if (known != null) known.remove(origin);
        AltarChallenges.cancelAt(server, origin);
    }

    private static void unregisterAltar(ServerWorld world, BlockPos origin) {
        var manager = MultiblockManager.getInstance(world);
        var structure = manager.getStructureByOrigin(origin);
        if (structure != null && structure.getBlockState(BlockPos.ORIGIN).isOf(Blocks.RESPAWN_ANCHOR)) {
            manager.unregisterStructure(origin);
        }
    }

    private static void addAltarLayer(ServerWorld world, MultiblockStructure structure, int y) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                addIfPresent(world, structure, new BlockPos(x, y, z));
            }
        }
    }

    private static void addIfPresent(ServerWorld world, MultiblockStructure structure, BlockPos relativePos) {
        structure.addBlock(relativePos, world.getBlockState(structure.getOrigin().add(relativePos)));
    }

    private static void handleAction(ServerPlayerEntity player, String payloadData) {
        String[] parts = payloadData.split("\\|");
        if (parts.length < 5) {
            return;
        }

        String action = parts[0];
        BlockPos origin = new BlockPos(parseInt(parts[1]), parseInt(parts[2]), parseInt(parts[3]));
        int arg = parseInt(parts[4]);
        var session = player.getAttached(OPEN);
        if (session == null || !session.origin.equals(origin)) return;
        if (action.equals("close")) {
            player.removeAttached(OPEN);
            return;
        }
        ServerWorld world = session.world;
        if (!canAccess(player, world, session.part) || !isValidAltar(world, origin)) {
            player.removeAttached(OPEN);
            player.sendMessage(net.minecraft.text.Text.translatable("event_altar.caveborn.message.broken"), true);
            return;
        }

        EventAltarSavedData data = EventAltarSavedData.get(world.getServer());
        if (session.board != data.boardId()) {
            openScreen(player, origin, session.part);
            return;
        }
        EventAltarSavedData.QuestState quest = data.getQuest(arg);
        switch (action) {
            case "claim" -> {
                if (quest != null && !quest.completed() && !quest.isClaimed()) {
                    data.replaceQuest(quest.claim(player.getUuid()));
                }
            }
            case "cancel" -> {
                if (quest != null && quest.isClaimedBy(player.getUuid()) && !quest.completed()) {
                    data.replaceQuest(quest.cancel());
                }
            }
            case "finish" -> {
                if (quest != null && quest.isClaimedBy(player.getUuid()) && quest.rewardReady() && !quest.completed()) {
                    int xp = EventAltarQuestPool.xp(quest);
                    data.completeQuest(quest, xp);
                    player.removeAttached(OPEN);
                    ServerPlayNetworking.send(player, new ModPackets.AltarScenePayload("reward"));
                    AltarRewards.deliver(player, world, origin, EventAltarQuestPool.rewards(quest, data.getAltarLevel(), world.random));
                    return;
                }
            }
            case "wave", "defend" -> {
                if (AltarChallenges.start(player, origin, data.getAltarLevel(), action.equals("defend"))) {
                    player.removeAttached(OPEN);
                }
                return;
            }
            default -> { return; }
        }
        openScreen(player, origin, session.part);
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public static void onMobKilled(ServerPlayerEntity player, LivingEntity killed) {
        if (killed instanceof HostileEntity) {
            progressQuest(player, EventAltarQuestPool.TYPE_KILL_HOSTILE, 1);
        }
        if (killed instanceof ZombieEntity ||
            killed.getType() == EntityType.SKELETON ||
            killed.getType() == EntityType.STRAY ||
            killed.getType() == EntityType.HUSK ||
            killed.getType() == EntityType.DROWNED ||
            killed.getType() == EntityType.WITHER_SKELETON) {
            progressQuest(player, EventAltarQuestPool.TYPE_KILL_UNDEAD, 1);
        }
    }

    public static void onBlockBroken(ServerPlayerEntity player, BlockState state) {
        if (state.isOf(Blocks.STONE)) {
            progressQuest(player, EventAltarQuestPool.TYPE_BREAK_STONE, 1);
        }
        if (state.isOf(Blocks.DEEPSLATE)) {
            progressQuest(player, EventAltarQuestPool.TYPE_BREAK_DEEPSLATE, 1);
        }
        if (state.isOf(Blocks.AMETHYST_BLOCK) || state.isOf(Blocks.BUDDING_AMETHYST) || state.isOf(Blocks.AMETHYST_CLUSTER)) {
            progressQuest(player, EventAltarQuestPool.TYPE_BREAK_AMETHYST, 1);
        }
    }

    public static void onSolarItemUsed(ServerPlayerEntity player, ItemStack stack) {
        if (!stack.isEmpty()) {
            progressSolarItemQuest(player, stack, 1);
        }
    }

    private static void progressQuest(ServerPlayerEntity player, int type, int amount) {
        EventAltarSavedData data = EventAltarSavedData.get(((ServerWorld) player.getEntityWorld()).getServer());
        UUID uuid = player.getUuid();
        for (EventAltarSavedData.QuestState quest : new ArrayList<>(data.getQuests())) {
            if (!quest.completed() && quest.type() == type && quest.isClaimedBy(uuid) && !quest.rewardReady()) {
                data.replaceQuest(quest.advance(amount));
                return;
            }
        }
    }

    private static void progressSolarItemQuest(ServerPlayerEntity player, ItemStack stack, int amount) {
        EventAltarSavedData data = EventAltarSavedData.get(((ServerWorld) player.getEntityWorld()).getServer());
        UUID uuid = player.getUuid();
        for (EventAltarSavedData.QuestState rawQuest : new ArrayList<>(data.getQuests())) {
            EventAltarSavedData.QuestState quest = EventAltarQuestPool.ensureSolarUseTarget(rawQuest);
            if (quest != rawQuest) {
                data.replaceQuest(quest);
            }
            if (!quest.completed() && quest.type() == EventAltarQuestPool.TYPE_USE_SOLAR_ITEM &&
                quest.isClaimedBy(uuid) && !quest.rewardReady() && stack.isOf(EventAltarQuestPool.solarUseTarget(quest))) {
                data.replaceQuest(quest.advance(amount));
                return;
            }
        }
    }

    private static void openScreen(ServerPlayerEntity player, BlockPos origin, BlockPos part) {
        ServerWorld world = player.getEntityWorld();
        EventAltarSavedData data = EventAltarSavedData.get(world.getServer());
        player.setAttached(OPEN, new Interaction(world, origin, part, data.boardId()));
        ServerPlayNetworking.send(player, new ModPackets.OpenAltarScreenPayload(encodeScreenData(world, origin, data, player)));
    }

    private static String encodeScreenData(ServerWorld world, BlockPos origin, EventAltarSavedData data, ServerPlayerEntity viewer) {
        StringBuilder builder = new StringBuilder();
        builder.append(origin.getX()).append(';')
            .append(origin.getY()).append(';')
            .append(origin.getZ()).append(';')
            .append(data.getAltarLevel()).append(';')
            .append(data.getAltarXp()).append(';')
            .append(data.getXpForNextLevel()).append(';')
            .append(data.getTotalCompleted()).append(';');
        for (EventAltarSavedData.QuestState quest : data.getQuests()) {
            if (quest.completed()) {
                continue;
            }
            builder.append(quest.id()).append(',')
                .append(quest.type()).append(',')
                .append(quest.rarity()).append(',')
                .append(quest.target()).append(',')
                .append(quest.progress()).append(',')
                .append(quest.targetItem()).append(',')
                .append(quest.isClaimed() ? 1 : 0).append(',')
                .append(quest.isClaimedBy(viewer.getUuid()) ? 1 : 0).append(',')
                .append(quest.rewardReady() ? 1 : 0).append('|');
        }
        builder.append(';')
            .append(data.getBoardRefreshRemainingSeconds()).append(';')
            .append(AltarChallenges.seconds(viewer, false)).append(';')
            .append(AltarChallenges.seconds(viewer, true)).append(';')
            .append(AltarChallenges.activeAt(world, origin) ? 1 : 0);
        return builder.toString();
    }

    private static void strikeLightning(ServerWorld world, BlockPos origin) {
        LightningEntity lightning = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
        if (lightning != null) {
            lightning.refreshPositionAfterTeleport(Vec3d.ofBottomCenter(origin.up()));
            world.spawnEntity(lightning);
        }
    }

    public static BlockPos findValidAltarOrigin(World world, BlockPos part) {
        if (!world.isChunkLoaded(part)) return null;
        var state = world.getBlockState(part);
        if (state.isOf(Blocks.RESPAWN_ANCHOR)) return isValidAltar(world, part) ? part.toImmutable() : null;
        if (isCrimsonWood(world, part)) {
            if (isValidAltar(world, part.up())) return part.up();
            if (isValidAltar(world, part.down())) return part.down();
        }
        if (state.isOf(Blocks.GOLD_BLOCK) || state.isOf(ModBlocks.BRONZE_BLOCK)) {
            for (int dy = -2; dy <= 2; dy += 4) {
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                    var origin = part.add(x, dy, z);
                    if (isValidAltar(world, origin)) return origin;
                }
            }
        }
        return null;
    }

    static boolean loaded(World world, BlockPos origin) {
        return world.isChunkLoaded(origin.add(-1, 0, -1)) && world.isChunkLoaded(origin.add(1, 0, -1))
            && world.isChunkLoaded(origin.add(-1, 0, 1)) && world.isChunkLoaded(origin.add(1, 0, 1));
    }

    public static boolean isValidAltar(World world, BlockPos origin) {
        if (!loaded(world, origin) || !world.getBlockState(origin).isOf(Blocks.RESPAWN_ANCHOR)) {
            return false;
        }

        return isCrimsonWood(world, origin.down())
            && isCrimsonWood(world, origin.up())
            && checkLayer(world, origin, -2)
            && checkLayer(world, origin, 2);
    }

    private static boolean checkLayer(World world, BlockPos origin, int y) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                Block expected = (Math.abs(x) + Math.abs(z) == 1) ? Blocks.GOLD_BLOCK : ModBlocks.BRONZE_BLOCK;
                if (!world.getBlockState(origin.add(x, y, z)).isOf(expected)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isCrimsonWood(World world, BlockPos pos) {
        return world.getBlockState(pos).isOf(Blocks.CRIMSON_STEM)
            || world.getBlockState(pos).isOf(Blocks.CRIMSON_HYPHAE)
            || world.getBlockState(pos).isOf(Blocks.STRIPPED_CRIMSON_STEM)
            || world.getBlockState(pos).isOf(Blocks.STRIPPED_CRIMSON_HYPHAE);
    }
}
