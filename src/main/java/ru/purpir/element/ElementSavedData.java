package ru.purpir.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;
import ru.purpir.element.elements.MoonElement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class ElementSavedData extends PersistentState {
    private static final String NAME = "caveborn_elements";
    private static final int PAIR_SIZE = 2;

    private final Map<UUID, List<ElementInstance>> elements = new HashMap<>();

    public static final Codec<ElementSavedData> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            Codec.unboundedMap(
                Codec.STRING.xmap(UUID::fromString, UUID::toString),
                ElementInstance.CODEC.listOf()
            ).fieldOf("elements").forGetter(data -> data.elements)
        ).apply(instance, ElementSavedData::new)
    );

    public static final PersistentStateType<ElementSavedData> TYPE = new PersistentStateType<>(
        NAME,
        context -> new ElementSavedData(),
        context -> CODEC,
        null
    );

    public ElementSavedData() {
    }

    private ElementSavedData(Map<UUID, List<ElementInstance>> elements) {
        for (Map.Entry<UUID, List<ElementInstance>> entry : elements.entrySet()) {
            List<ElementInstance> cleaned = new ArrayList<>();
            for (ElementInstance inst : entry.getValue()) {
                if (inst.remainingTicks() > 0 && cleaned.stream().noneMatch(e -> e.element() == inst.element())
                    && (inst.element() == MoonElement.INSTANCE || pairSize(cleaned) < PAIR_SIZE)) {
                    cleaned.add(inst);
                }
            }
            if (!cleaned.isEmpty()) {
                this.elements.put(entry.getKey(), cleaned);
            }
        }
    }

    public static ElementSavedData get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    public void addElement(Entity entity, Element element, int seconds) {
        addElement(entity, element, seconds, null);
    }

    private static long pairSize(List<ElementInstance> list) {
        return list.stream().filter(e -> e.element() != MoonElement.INSTANCE).count();
    }

    public void addSwordHit(Entity entity, Element element) {
        apply(entity, element, 3, null, ElementDuration.SWORD_HIT);
    }

    public void addSwordSkill(Entity entity, Element element, int seconds) {
        apply(entity, element, seconds, null, ElementDuration.ADD);
    }

    public void addElement(Entity entity, Element element, int seconds, Entity source) {
        apply(entity, element, seconds, source, ElementDuration.REFRESH);
    }

    private void apply(Entity entity, Element element, int seconds, Entity source, ElementDuration rule) {
        if (seconds <= 0) return;
        int ticks = (int) Math.min(Integer.MAX_VALUE, seconds * 20L);
        boolean moon = element == MoonElement.INSTANCE;
        Optional<UUID> owner = moon && source != null ? Optional.of(source.getUuid()) : Optional.empty();
        UUID uuid = entity.getUuid();
        List<ElementInstance> list = elements.computeIfAbsent(uuid, k -> new ArrayList<>());

        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).element() == element) {
                int remaining = list.get(i).remainingTicks();
                int newTicks = (moon ? ElementDuration.ADD : rule).combine(remaining, ticks);
                if (newTicks == remaining && !moon) return;
                list.set(i, new ElementInstance(element, newTicks, owner));
                syncTimers(entity);
                markDirty();
                return;
            }
        }

        if (!moon && pairSize(list) >= PAIR_SIZE) {
            list.remove(list.getFirst().element() == MoonElement.INSTANCE ? 1 : 0);
        }
        list.add(new ElementInstance(element, ticks, owner));
        syncTimers(entity);
        markDirty();
    }

    public void removeElement(Entity entity, Element element) {
        UUID uuid = entity.getUuid();
        List<ElementInstance> list = elements.get(uuid);
        if (list == null || list.isEmpty()) {
            return;
        }

        list.removeIf(e -> e.element() == element);
        syncTimers(entity);
        if (list.isEmpty()) {
            elements.remove(uuid);
        }
        markDirty();
    }

    public void clearEntity(Entity entity) {
        UUID uuid = entity.getUuid();
        if (elements.remove(uuid) != null) {
            syncTimers(entity);
            markDirty();
        }
    }

    public void syncTimers(Entity entity) {
        List<Long> timers = new ArrayList<>();
        for (var instance : getElements(entity)) {
            int id = ru.purpir.event.ElementalSword.ELEMENTS.indexOf(instance.element());
            if (id >= 0) timers.add((entity.getEntityWorld().getTime() + instance.remainingTicks()) * 8 + id);
        }
        if (timers.isEmpty()) entity.removeAttached(ru.purpir.event.ElementalSword.TIMERS);
        else entity.setAttached(ru.purpir.event.ElementalSword.TIMERS, timers);
    }

    public List<ElementInstance> getElements(Entity entity) {
        return elements.getOrDefault(entity.getUuid(), List.of());
    }

    public Set<UUID> getAllEntityUuids() {
        return elements.keySet();
    }

    public boolean hasElement(Entity entity, Element element) {
        List<ElementInstance> list = elements.get(entity.getUuid());
        if (list == null) {
            return false;
        }
        return list.stream().anyMatch(e -> e.element() == element);
    }

    public void tick() {
        boolean changed = false;
        Iterator<Map.Entry<UUID, List<ElementInstance>>> iterator = elements.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, List<ElementInstance>> entry = iterator.next();
            List<ElementInstance> list = entry.getValue();
            List<ElementInstance> updated = new ArrayList<>();

            for (ElementInstance instance : list) {
                if (instance.remainingTicks() <= 1) {
                    changed = true;
                    continue;
                }
                updated.add(new ElementInstance(instance.element(), instance.remainingTicks() - 1, instance.source()));
                changed = true;
            }

            if (updated.isEmpty()) {
                iterator.remove();
            } else {
                entry.setValue(updated);
            }
        }

        if (changed) {
            markDirty();
        }
    }
}
