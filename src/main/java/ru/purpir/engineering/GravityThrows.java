package ru.purpir.engineering;

import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import java.util.*;
import static ru.purpir.engineering.MechanicalWeapon.*;

/** Keep the weapon's module until the thrown mob collides or the throw expires. */
final class GravityThrows {
    private record Throw(UUID id, ItemStack weapon, int launchedAt) {}
    private static final Map<ServerPlayerEntity,List<Throw>> ACTIVE=new WeakHashMap<>();

    static void launch(ServerPlayerEntity p,LivingEntity target,ItemStack weapon) {
        ACTIVE.computeIfAbsent(p,k->new ArrayList<>()).add(new Throw(target.getUuid(),weapon.copy(),p.age));
    }

    static void tick(ServerPlayerEntity p) {
        var pending=ACTIVE.get(p);
        if (pending==null) return;
        if (!p.isAlive() || p.isSpectator()) { ACTIVE.remove(p); return; }
        var world=p.getEntityWorld();
        pending.removeIf(t -> {
            int elapsed=p.age-t.launchedAt;
            if (elapsed>14 || !(world.getEntity(t.id) instanceof LivingEntity e) || !e.isAlive()) return true;
            if (elapsed<1) return false;
            for (var victim:world.getEntitiesByClass(LivingEntity.class,e.getBoundingBox().expand(.65),
                    other -> other!=e && eligible(p,other) && e.canSee(other))) {
                hit(p,t.weapon,victim,18);
                hit(p,t.weapon,e,12);
                return true;
            }
            if (!e.horizontalCollision) return false;
            hit(p,t.weapon,e,16);
            return true;
        });
        if (pending.isEmpty()) ACTIVE.remove(p);
    }
}
