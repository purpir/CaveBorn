package ru.purpir.element.reactions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class ReactionChain {
    private final boolean lunar;
    private final int id;
    private final List<UUID> entityUuids = new ArrayList<>();

    public ReactionChain(int id, boolean lunar) {
        this.id = id;
        this.lunar = lunar;
    }

    public boolean lunar() { return lunar; }
    public int range() { return lunar ? 15 : 10; }
    public boolean full() { return size() >= (lunar ? 15 : 10); }

    public int getId() {
        return id;
    }

    public List<UUID> getEntityUuids() {
        return Collections.unmodifiableList(entityUuids);
    }

    public int size() {
        return entityUuids.size();
    }

    public boolean contains(UUID uuid) {
        return entityUuids.contains(uuid);
    }

    public boolean addEntity(UUID uuid) {
        if (full() || entityUuids.contains(uuid)) {
            return false;
        }
        entityUuids.add(uuid);
        return true;
    }

    public boolean removeEntity(UUID uuid) {
        return entityUuids.remove(uuid);
    }

    public boolean isEmpty() {
        return entityUuids.isEmpty();
    }
}
