package ru.purpir.element.reactions;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;
import ru.purpir.element.elements.MoonElement;
import ru.purpir.element.ElementSavedData;
import ru.purpir.network.ModPackets;

import java.util.*;

public class ReactionManager {
    private static final Map<String, Reaction> REGISTRY = new LinkedHashMap<>();
    // Two element slots allow exactly one pair. Deactivate the previous pair before applying the next.
    private static final Map<UUID, Reaction> activeReactions = new HashMap<>();
    private static final Map<Integer, ReactionChain> chains = new HashMap<>();
    private static final Map<UUID, Integer> entityToChain = new HashMap<>();
    private record Edge(Entity from, Entity to) {}
    private static final List<Edge> edges = new ArrayList<>();
    private static boolean linksDirty;
    private static boolean processingChainDamage = false;
    private static final Set<UUID> moonlit = new HashSet<>();
    private static final AttachmentType<Long> NEXT_PULSE = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "next_web_pulse"));
    private static boolean chainsChanged;
    private static int nextChainId = 0;
    private static int tickCounter = 0;
    private static final int CHAIN_UPDATE_INTERVAL = 20;

    public static void register(Reaction reaction) {
        REGISTRY.put(reaction.getId(), reaction);
    }

    public static Reaction byId(String id) {
        return REGISTRY.get(id);
    }

    public static void registerEvents() {
        // Evaluate the final tick of a pair before ElementTickHandler decrements both durations.
        ServerTickEvents.END_SERVER_TICK.register(ReactionManager::tick);
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            deactivate(entity);
            if (moonlit.remove(entity.getUuid())) entity.removeAttached(Moonlight.SINCE);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> deathPulse(entity));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            moonlit.clear();
            activeReactions.clear();
            clearAllChains();
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (source.getSource() instanceof LivingEntity attacker && ElementalReaction.frozen(attacker)) return false;
            if (amount > 0 && ru.purpir.event.ElementalSword.blocked(entity, source)) return false;
            // /kill sends Float.MAX_VALUE. Only the death pulse should reach other members.
            if (amount > 0 && !source.isOf(DamageTypes.GENERIC_KILL)) shareDamage(entity, source, amount);
            return true;
        });
    }

    private static void tick(MinecraftServer server) {
        tickCounter++;

        ElementSavedData data = ElementSavedData.get(server);
        Set<UUID> candidates = new HashSet<>(data.getAllEntityUuids());
        candidates.addAll(activeReactions.keySet()); // also clean up when both elements expired together
        candidates.addAll(moonlit);
        for (UUID uuid : candidates) {
            Entity entity = findEntity(server, uuid);
            if (entity != null) updateEntityReactions(entity, data);
        }

        if (chainsChanged || tickCounter % CHAIN_UPDATE_INTERVAL == 0) {
            chainsChanged = false;
            updateChains(server);
        }
        if (linksDirty) {
            linksDirty = false;
            syncChains(server);
        }
    }

    private static void updateEntityReactions(Entity entity, ElementSavedData data) {
        UUID uuid = entity.getUuid();
        Reaction next = null;
        boolean moon = entity.isAlive() && data.hasElement(entity, MoonElement.INSTANCE);
        if (entity.isAlive() && data.getElements(entity).size() == (moon ? 3 : 2)) {
            for (Reaction reaction : REGISTRY.values()) {
                var pair = reaction.getRequiredElements();
                if (data.hasElement(entity, pair.getFirst()) && data.hasElement(entity, pair.getLast())) {
                    next = reaction;
                    break;
                }
            }
        }
        boolean pairChanged = activeReactions.get(uuid) != next;
        boolean moonChanged = moon ? moonlit.add(uuid) : moonlit.remove(uuid);
        if (pairChanged) deactivate(entity);
        if (moonChanged || pairChanged) {
            Moonlight.update(entity, moon, pairChanged, next);
            if (next == RootBindingReaction.INSTANCE) chainsChanged = true;
        }
        if (next == null) return;
        if (pairChanged) {
            activeReactions.put(uuid, next);
            next.onActivate(entity);
        } else {
            if (moonChanged && next instanceof ElementalReaction effect) effect.moonChanged(entity, moon);
            next.tick(entity);
        }
    }

    private static void deactivate(Entity entity) {
        Reaction previous = activeReactions.remove(entity.getUuid());
        if (previous != null) previous.onDeactivate(entity);
    }

    private static void updateChains(MinecraftServer server) {
        List<Entity> candidates = new ArrayList<>();
        for (var entry : activeReactions.entrySet()) {
            if (entry.getValue() != RootBindingReaction.INSTANCE) continue;
            Entity entity = findEntity(server, entry.getKey());
            if (entity != null && entity.isAlive()) candidates.add(entity);
        }
        // Start at Moon carriers so that the extended range also reaches ordinary neighbours.
        candidates.sort(Comparator.comparing((Entity e) -> !Moonlight.active(e)).thenComparingInt(Entity::getId));
        clearAllChains();
        for (Entity first : candidates) {
            if (entityToChain.containsKey(first.getUuid())) continue;
            ReactionChain chain = new ReactionChain(nextChainId++, Moonlight.active(first));
            chains.put(chain.getId(), chain);
            Queue<Entity> queue = new ArrayDeque<>();
            join(chain, first, queue);
            while (!queue.isEmpty() && !chain.full()) {
                Entity current = queue.remove();
                for (Entity other : candidates) {
                    if (entityToChain.containsKey(other.getUuid()) || current.getEntityWorld() != other.getEntityWorld()
                        || current.squaredDistanceTo(other) > chain.range() * chain.range()) continue;
                    join(chain, other, queue);
                    edges.add(new Edge(current, other));
                    if (chain.full()) break;
                }
            }
        }
        linksDirty = true;
    }

    private static void join(ReactionChain chain, Entity entity, Queue<Entity> queue) {
        chain.addEntity(entity.getUuid());
        entityToChain.put(entity.getUuid(), chain.getId());
        queue.add(entity);
        if (chain.lunar()) {
            if (!entity.hasAttached(Moonlight.WEB)) entity.setAttached(Moonlight.WEB, -1L);
        } else if (entity.hasAttached(Moonlight.WEB)) entity.removeAttached(Moonlight.WEB);
    }

    private static void deathPulse(LivingEntity dead) {
        ReactionChain chain = chains.get(entityToChain.get(dead.getUuid()));
        if (chain == null || !chain.lunar() || !(dead.getEntityWorld() instanceof ServerWorld world)) return;
        long now = world.getTime();
        List<LivingEntity> survivors = new ArrayList<>();
        for (UUID id : chain.getEntityUuids()) {
            if (world.getEntity(id) instanceof LivingEntity member) {
                if (member.getAttachedOrElse(NEXT_PULSE, 0L) > now) return;
                if (member != dead && member.isAlive()) survivors.add(member);
            }
        }
        // Stamp every member before damage. Deaths caused by the pulse cannot start a cascade.
        for (var member : survivors) {
            member.setAttached(NEXT_PULSE, now + 20);
            member.setAttached(Moonlight.WEB, now);
        }
        linksDirty = true;
        boolean previous = processingChainDamage;
        processingChainDamage = true;
        try {
            for (var member : survivors) {
                ((ElementalReaction.PeriodicDamage) member).caveborn$periodicDamage(world, member.getMaxHealth() * .05f);
            }
        } finally {
            processingChainDamage = previous;
        }
    }

    private static void shareDamage(LivingEntity entity, DamageSource source, float amount) {
        if (processingChainDamage) return;

        Integer chainId = entityToChain.get(entity.getUuid());
        if (chainId == null) return;

        ReactionChain chain = chains.get(chainId);
        if (chain == null) return;

        float sharedDamage = amount * (chain.lunar() ? .75f : .50f);
        if (sharedDamage <= 0) return;

        processingChainDamage = true;
        try {
            ServerWorld world = (ServerWorld) entity.getEntityWorld();
            if (chain.lunar()) {
                entity.setAttached(Moonlight.WEB, world.getTime());
                linksDirty = true;
            }
            for (UUID memberUuid : List.copyOf(chain.getEntityUuids())) {
                if (memberUuid.equals(entity.getUuid())) continue;

                Entity member = findEntity(entity.getEntityWorld().getServer(), memberUuid);
                if (member instanceof LivingEntity living && member.isAlive()) {
                    if (chain.lunar()) living.setAttached(Moonlight.WEB, world.getTime());
                    living.damage(world, source, sharedDamage);
                }
            }
        } finally {
            processingChainDamage = false;
        }
    }

    public static void removeEntityFromChains(UUID uuid) {
        chainsChanged = true;
        Integer chainId = entityToChain.remove(uuid);
        if (chainId != null) {
            ReactionChain chain = chains.get(chainId);
            if (chain != null) {
                chain.removeEntity(uuid);
                if (chain.isEmpty()) {
                    chains.remove(chainId);
                }
            }
        }
    }

    private static Entity findEntity(MinecraftServer server, UUID uuid) {
        for (ServerWorld world : server.getWorlds()) {
            Entity entity = world.getEntity(uuid);
            if (entity != null) return entity;
        }
        return null;
    }

    private static void clearAllChains() {
        chains.clear();
        entityToChain.clear();
        edges.clear();
    }

    // At most one snapshot per tick. The renderer skips missing endpoints even if tracking
    // changes between sending the snapshot and drawing the frame.
    private static void syncChains(MinecraftServer server) {
        Map<Entity, Set<ServerPlayerEntity>> viewers = new HashMap<>();
        Map<ServerPlayerEntity, List<ModPackets.RootLink>> visible = new HashMap<>();
        for (Edge edge : edges) {
            Entity from = edge.from(), to = edge.to();
            if (!from.isAlive() || !to.isAlive() || from.getEntityWorld() != to.getEntityWorld()) continue;
            var first = viewers.computeIfAbsent(from, ReactionManager::viewersOf);
            var second = viewers.computeIfAbsent(to, ReactionManager::viewersOf);
            Long pulse = from.getAttached(Moonlight.WEB);
            var link = new ModPackets.RootLink(from.getId(), to.getId(), pulse != null,
                pulse == null ? 0 : Math.max(0, pulse));
            for (var player : first) {
                if (second.contains(player)) visible.computeIfAbsent(player, p -> new ArrayList<>()).add(link);
            }
        }
        for (var player : server.getPlayerManager().getPlayerList()) {
            ServerPlayNetworking.send(player, new ModPackets.RootBindingChainsPayload(visible.getOrDefault(player, List.of())));
        }
    }

    private static Set<ServerPlayerEntity> viewersOf(Entity entity) {
        Set<ServerPlayerEntity> players = new HashSet<>(PlayerLookup.tracking(entity));
        if (entity instanceof ServerPlayerEntity player) players.add(player);
        return players;
    }
}
