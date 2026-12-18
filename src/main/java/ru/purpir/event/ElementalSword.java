package ru.purpir.event;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.component.ComponentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import ru.purpir.element.Element;
import ru.purpir.element.ElementSavedData;
import ru.purpir.element.elements.*;
import ru.purpir.element.reactions.ElementalReaction;
import ru.purpir.item.ModItems;

import java.util.*;

public final class ElementalSword {
    public static final List<Element> ELEMENTS = List.of(FireElement.INSTANCE, WaterElement.INSTANCE,
        IceElement.INSTANCE, GrassElement.INSTANCE, MoonElement.INSTANCE);
    public static final int[] COOLDOWN = {5,12,35, 5,14,32, 6,15,40, 5,16,35, 15};
    public static final int SWITCH = 12, FORM = 13;
    public static final List<Long> DEFAULT = Collections.nCopies(14, 0L);
    private static Identifier id(String path) { return Identifier.of("caveborn", path); }

    // Only the visual transition belongs to the stack. Swapping swords cannot reset any cooldown.
    public static final ComponentType<Long> MODEL = Registry.register(Registries.DATA_COMPONENT_TYPE,
        id("blade_form"), ComponentType.<Long>builder().codec(Codec.LONG).build());
    public static final AttachmentType<List<Long>> STATE = AttachmentRegistry.create(id("blade_state"),
        b -> b.persistent(Codec.LONG.listOf(14,14)).copyOnDeath()
            .syncWith(PacketCodecs.VAR_LONG.collect(PacketCodecs.toList(14)), AttachmentSyncPredicate.targetOnly()));
    public static final AttachmentType<List<Long>> TIMERS = AttachmentRegistry.create(id("element_timers"),
        b -> b.syncWith(PacketCodecs.VAR_LONG.collect(PacketCodecs.toList(3)), (e,p) -> p.hasPermissionLevel(2)));
    public static final AttachmentType<Long> RECALL = time("water_recall");
    private static final AttachmentType<Long> ROOT = time("forest_root");
    public static final AttachmentType<Integer> SHIELD = AttachmentRegistry.create(id("ice_guard"),
        b -> b.syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    private static final AttachmentType<Combat> ACTIVE = AttachmentRegistry.create(id("blade_casts"));
    private static AttachmentType<Long> time(String name) {
        return AttachmentRegistry.create(id(name), b -> b.syncWith(PacketCodecs.VAR_LONG, AttachmentSyncPredicate.all()));
    }

    public record Input(int key) implements CustomPayload {
        public static final Id<Input> ID = new Id<>(id("blade_input"));
        static final PacketCodec<RegistryByteBuf,Input> CODEC = PacketCodec.tuple(PacketCodecs.VAR_INT, Input::key, Input::new);
        public Id<Input> getId() { return ID; }
    }

    public record Fx(int skill, Vec3d from, Vec3d to, int entity, int duration) implements CustomPayload {
        public static final Id<Fx> ID = new Id<>(id("blade_fx"));
        static final PacketCodec<RegistryByteBuf,Fx> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, Fx::skill, Vec3d.PACKET_CODEC, Fx::from, Vec3d.PACKET_CODEC, Fx::to,
            PacketCodecs.VAR_INT, Fx::entity, PacketCodecs.VAR_INT, Fx::duration, Fx::new);
        public Id<Fx> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Input.ID, Input.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.ID, Fx.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Input.ID, (msg, ctx) -> input(ctx.player(), msg.key));
        ServerEntityEvents.ENTITY_LOAD.register((e,w) -> {
            if (e instanceof LivingEntity) ElementSavedData.get(w.getServer()).syncTimers(e);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p,from,to) -> clear(p));
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            for (var p : w.getPlayers()) {
                Combat combat = p.getAttached(ACTIVE);
                if (combat != null) {
                    if (p.isAlive() && !p.isSpectator()) combat.tick(p);
                    else clear(p);
                }
                var item = p.getMainHandStack();
                if (item.isOf(ModItems.ELEMENTAL_SWORD)) {
                    long form = p.getAttachedOrElse(STATE, DEFAULT).get(FORM);
                    if ((item.getOrDefault(MODEL,0L) & 3) != form) item.set(MODEL, form);
                }
            }
        });
    }

    private static void clear(ServerPlayerEntity p) {
        p.removeAttached(ACTIVE);
        p.removeAttached(SHIELD);
        p.removeAttached(RECALL);
    }

    public static boolean rooted(LivingEntity e) {
        return e.getAttachedOrElse(ROOT,0L) > e.getEntityWorld().getTime();
    }

    private static boolean canTarget(ServerPlayerEntity p, LivingEntity target) {
        // Tamed mounts don't extend TameableEntity, so they need their own check.
        return !(target instanceof AbstractHorseEntity horse && horse.isTame())
            && BladeDanceHandler.eligible(p, target);
    }

    public static void hit(ServerPlayerEntity p, LivingEntity target) {
        if (!canTarget(p,target)) return;
        var state = p.getAttachedOrElse(STATE, DEFAULT);
        if (target.isAlive()) data(p).addSwordHit(target, ELEMENTS.get(state.get(FORM).intValue()));
        var combat = p.getAttached(ACTIVE);
        if (combat != null && target == combat.seed && combat.heals < 8 && p.getEntityWorld().getTime() < combat.seedEnd) {
            combat.heals++;
            p.heal(1);
            p.getEntityWorld().spawnParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(),p.getY()+1,p.getZ(),6,.3,.4,.3,0);
        }
    }

    private static void input(ServerPlayerEntity p, int key) {
        var item = p.getMainHandStack();
        if (key < 0 || key > 6 || !item.isOf(ModItems.ELEMENTAL_SWORD) || p.isSpectator()
            || !p.isAlive() || p.isUsingItem() || ElementalReaction.frozen(p) || BladeEffects.stunned(p)) return;
        var w = p.getEntityWorld();
        long now = w.getTime();
        var state = new ArrayList<>(p.getAttachedOrElse(STATE, DEFAULT));
        int form = state.get(FORM).intValue();
        int slot = key < 4 ? SWITCH : form*3 + key-4;
        Combat c = p.getAttached(ACTIVE);
        if (slot == 4 && c != null && now < p.getAttachedOrElse(RECALL,0L)) {
            if (!safe(p,c.anchor) || p.hasVehicle() || rooted(p) || ru.purpir.element.reactions.Moonlight.rooted(p)) return;
            fx(p, 17, p.getEntityPos(), c.anchor, p, 8);
            p.requestTeleport(c.anchor.x,c.anchor.y,c.anchor.z);
            p.fallDistance=0;
            p.removeAttached(RECALL);
            p.heal(4);
            p.extinguish();
            sound(w,c.anchor,SoundEvents.ENTITY_PLAYER_SPLASH,1.3f);
            return;
        }
        if (now < state.get(slot)) return;
        if (slot == SWITCH) {
            if (key == form) return;
            state.set(FORM,(long) key);
            item.set(MODEL, now*16 + form*4 + key);
            fx(p,12+key,p.getEntityPos(),p.getEntityPos(),p,16);
            sound(w,p.getEntityPos(),tone(key),1.35f);
            sound(w,p.getEntityPos(),SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,.8f);
        } else {
            if (c == null) c = new Combat();
            if (!c.cast(p,slot,now)) return;
            p.setAttached(ACTIVE,c);
            p.swingHand(net.minecraft.util.Hand.MAIN_HAND,true);
            sound(w,p.getEntityPos(),tone(form),slot%3 == 2 ? .6f : 1.15f);
        }
        state.set(slot,now + 20L*COOLDOWN[slot]);
        p.setAttached(STATE,List.copyOf(state));
    }

    private static SoundEvent tone(int form) {
        return switch(form) {
            case 0 -> SoundEvents.ITEM_FIRECHARGE_USE;
            case 1 -> SoundEvents.ENTITY_PLAYER_SPLASH;
            case 2 -> SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK;
            default -> SoundEvents.BLOCK_AZALEA_LEAVES_BREAK;
        };
    }

    private static void sound(ServerWorld w, Vec3d at, SoundEvent sound, float pitch) {
        w.playSound(null, BlockPos.ofFloored(at), sound, SoundCategory.PLAYERS, .85f,pitch);
    }

    private static void fx(ServerPlayerEntity p, int skill, Vec3d from, Vec3d to, LivingEntity e, int duration) {
        var packet = new Fx(skill,from,to,e.getId(),duration);
        for (var viewer : PlayerLookup.around(p.getEntityWorld(),from,72)) ServerPlayNetworking.send(viewer,packet);
    }

    private static ElementSavedData data(ServerPlayerEntity p) {
        return ElementSavedData.get(p.getEntityWorld().getServer());
    }

    private static boolean safe(ServerPlayerEntity p, Vec3d dest) {
        var box = p.getBoundingBox().offset(dest.subtract(p.getEntityPos()));
        var w = p.getEntityWorld();
        return w.isChunkLoaded(BlockPos.ofFloored(dest)) && w.getWorldBorder().contains(box)
            && w.isSpaceEmpty(p,box) && w.isInBuildLimit(BlockPos.ofFloored(dest));
    }

    private static void strike(ServerPlayerEntity p, LivingEntity e, int form, int seconds, float damage) {
        if (seconds > 0) data(p).addSwordSkill(e,ELEMENTS.get(form),seconds);
        if (damage >= 4) {
            var particle = switch(form) {
                case 0 -> ParticleTypes.FLAME;
                case 1 -> ParticleTypes.SPLASH;
                case 2 -> ParticleTypes.SNOWFLAKE;
                default -> ParticleTypes.HAPPY_VILLAGER;
            };
            p.getEntityWorld().spawnParticles(particle,e.getX(),e.getBodyY(.56),e.getZ(),10,.35,.4,.35,.06);
        }
        if (damage > 0) {
            var w = p.getEntityWorld();
            ((ElementalReaction.PeriodicDamage)e).caveborn$spellDamage(w,w.getDamageSources().indirectMagic(p,p),damage);
        }
    }

    private static List<LivingEntity> around(ServerPlayerEntity p, Vec3d pos, double r) {
        var w = p.getEntityWorld();
        return w.getEntitiesByClass(LivingEntity.class, Box.of(pos,2*r,2*r,2*r), e ->
            e.isAlive() && e.getBoundingBox().squaredMagnitude(pos) <= r*r && canTarget(p,e)
            && w.raycast(new RaycastContext(pos,e.getBoundingBox().getCenter(),RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,p)).getType() == HitResult.Type.MISS);
    }

    private static void push(LivingEntity e, Vec3d v) {
        e.setVelocity(v);
        e.velocityModified = true;
    }

    public static boolean blocked(LivingEntity e, DamageSource source) {
        if (!(e instanceof ServerPlayerEntity p) || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Combat c = p.getAttached(ACTIVE);
        if (c == null) return false;
        long now = p.getEntityWorld().getTime();
        if (now < c.immune) return true;
        int n = p.getAttachedOrElse(SHIELD,0);
        if (n <= 0 || now >= c.guardEnd || !(source.getAttacker() instanceof LivingEntity attacker)
            || attacker == p || source.isOf(net.minecraft.entity.damage.DamageTypes.INDIRECT_MAGIC)) return false;
        p.setAttached(SHIELD,n-1);
        sound(p.getEntityWorld(),p.getEntityPos(),SoundEvents.BLOCK_GLASS_BREAK,1.4f);
        if (attacker.isAlive() && canTarget(p,attacker) && p.canSee(attacker)) {
            fx(p,16,p.getEyePos(),attacker.getBoundingBox().getCenter(),attacker,6);
            strike(p,attacker,2,8,4);
        }
        return true;
    }

    private record Field(int skill, Vec3d start, Vec3d end, long born, int duration, Set<UUID> hits) {
        // Pulses keep dealing damage. Only the first contact per target adds element time.
        private void contact(ServerPlayerEntity p, LivingEntity e, int seconds, float damage) {
            boolean first = hits.add(e.getUuid());
            if (first || damage > 0) strike(p,e,skill / 3,first ? seconds : 0,damage);
        }

        void pulse(ServerPlayerEntity p, int age) {
            var w = p.getEntityWorld();
            switch (skill) {
                case 0,3,6 -> {
                    Vec3d step = end.subtract(start).multiply(1.0/duration);
                    Vec3d at = start.add(step.multiply(age-.5));
                    double width = skill == 3 ? 2.5 : skill == 0 ? 1.8 : .32;
                    var targets = around(p,at,width+step.length());
                    targets.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(start)));
                    Vec3d right = step.crossProduct(new Vec3d(0,1,0)).normalize().multiply(width);
                    for (var e : targets) {
                        if (skill == 6 && hits.size() >= 3) break;
                        var box = e.getBoundingBox().expand(.25,.32,.25);
                        boolean touch = false;
                        for (int i = -4; i <= 4 && !touch; i++) {
                            Vec3d point = at.add(right.multiply(i/4.0));
                            touch = box.contains(point) || box.raycast(point.subtract(step.multiply(.5)),point.add(step.multiply(.5))).isPresent();
                        }
                        if (!touch || !hits.add(e.getUuid())) continue;
                        if (skill == 0) {
                            strike(p,e,0,8,8);
                            e.setOnFireFor(3);
                        } else if (skill == 3) {
                            strike(p,e,1,10,5);
                            e.extinguish();
                            push(e,step.normalize().multiply(1.2).add(0,.27,0));
                        } else {
                            strike(p,e,2,9,9);
                            slow(e,60,35);
                        }
                    }
                }
                case 1 -> {
                    if (age % 20 != 0) return;
                    Vec3d line = end.subtract(start);
                    for (var e : around(p,start.lerp(end,.5),line.length()/2+1.5)) {
                        double t = Math.clamp(e.getEntityPos().subtract(start).dotProduct(line)/line.lengthSquared(),0,1);
                        if (e.getBoundingBox().squaredMagnitude(start.lerp(end,t)) <= 1) contact(p,e,10,2);
                    }
                }
                case 2 -> {
                    if (age != 20) return;
                    sound(w,start,SoundEvents.ENTITY_GENERIC_EXPLODE.value(),.75f);
                    for (var e : around(p,start,7)) {
                        strike(p,e,0,15,data(p).hasElement(e, FireElement.INSTANCE) ? 22 : 16);
                        push(e,new Vec3d(0,.86,0));
                        w.spawnParticles(ParticleTypes.LAVA,e.getX(),e.getY(),e.getZ(),12,.35,.3,.35,0);
                    }
                }
                case 5 -> {
                    for (var e : around(p,start,7)) {
                        Vec3d delta = start.subtract(e.getBoundingBox().getCenter());
                        push(e,age == duration ? new Vec3d(0,1,0)
                            : e.getVelocity().multiply(.56).add(delta.normalize().multiply(Math.min(.27,delta.length()*.18))));
                        contact(p,e,12,age%20 == 0 ? 2 : 0);
                    }
                    if (age == duration) sound(w,start,SoundEvents.ENTITY_PLAYER_SPLASH,.5f);
                }
                case 8 -> {
                    if (age == 1) for (var e : around(p,start,8)) {
                        contact(p,e,18,0);
                        slow(e,100,70);
                    }
                    if (age == 40) {
                        sound(w,start,SoundEvents.BLOCK_GLASS_BREAK,.65f);
                        for (var e : around(p,start,8)) {
                            contact(p,e,18,14);
                            w.spawnParticles(ParticleTypes.SNOWFLAKE,e.getX(),e.getY()+1,e.getZ(),32,.6,.7,.6,.08);
                        }
                    }
                }
                case 11 -> {
                    if (age == 1) for (var e : around(p,start,9)) {
                        contact(p,e,18,0);
                        e.setAttached(ROOT,w.getTime()+40);
                        fx(p,18,e.getEntityPos(),e.getEntityPos(),e,40);
                    }
                    if (age % 40 == 0) {
                        for (var e : around(p,start,9)) contact(p,e,18,3);
                        if (p.squaredDistanceTo(start) <= 81) p.heal(1);
                        sound(w,start,SoundEvents.BLOCK_AZALEA_LEAVES_BREAK,.7f);
                    }
                }
            }
        }
    }

    private static void slow(LivingEntity e, int duration, int percent) {
        // Vanilla Slowness changes speed in 15% steps. Use a temporary modifier for exact values.
        var attr = e.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.MOVEMENT_SPEED);
        if (attr == null) return;
        var key = id("frost_" + percent);
        attr.removeModifier(key);
        attr.addTemporaryModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(key, -percent/100.0,
            net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        e.setAttached(percent == 35 ? CHILL : FROST,e.getEntityWorld().getTime()+duration);
    }

    private static final AttachmentType<Long> CHILL = AttachmentRegistry.create(id("spear_slow"));
    private static final AttachmentType<Long> FROST = AttachmentRegistry.create(id("zero_slow"));
    public static void expireSlow(LivingEntity e) {
        if (e.getEntityWorld().isClient()) return;
        expire(e,CHILL,35);
        expire(e,FROST,70);
    }

    private static void expire(LivingEntity e, AttachmentType<Long> key, int percent) {
        Long until = e.getAttached(key);
        if (until == null || until > e.getEntityWorld().getTime()) return;
        var attr = e.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.MOVEMENT_SPEED);
        if (attr != null) attr.removeModifier(id("frost_"+percent));
        e.removeAttached(key);
    }

    private static final class Combat {
        final List<Field> fields = new ArrayList<>();
        Vec3d anchor;
        long immune, guardEnd, seedEnd, pullEnd;
        LivingEntity seed, pull;
        int heals;

        boolean cast(ServerPlayerEntity p, int skill, long now) {
            Vec3d pos = p.getEntityPos(), eye = p.getEyePos(), start = pos.add(0,.25,0), end = start;
            int duration;
            LivingEntity target = p;
            Set<UUID> hits = new HashSet<>();
            switch (skill) {
                case 0,3,6 -> {
                    int range = skill == 0 ? 12 : skill == 3 ? 10 : 24;
                    start = skill == 3 ? pos.add(0,.6,0) : eye;
                    Vec3d dir = skill == 3 ? Vec3d.fromPolar(0,p.getYaw()) : p.getRotationVec(1);
                    end = p.getEntityWorld().raycast(new RaycastContext(start,start.add(dir.multiply(range)),
                        RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p)).getPos();
                    duration = Math.max(1,(int)Math.ceil(end.distanceTo(start)/(skill == 6 ? 2.4 : 1.1)));
                }
                case 1,4 -> {
                    if (p.hasVehicle() || rooted(p) || ru.purpir.element.reactions.Moonlight.rooted(p)) return false;
                    Vec3d dir = skill == 1 ? Vec3d.fromPolar(0,p.getYaw()) : p.getRotationVec(1);
                    for (int i=1; i <= (skill == 1 ? 32 : 36); i++) {
                        Vec3d dest = pos.add(dir.multiply(i*.25));
                        if (!safe(p,dest) && dir.y<0 && p.isOnGround())
                            dest = new Vec3d(dest.x,pos.y,dest.z);
                        if (!safe(p,dest)) break;
                        end = dest.add(0,.25,0);
                    }
                    if (end.distanceTo(start) < .5) return false;
                    if (skill == 1) immune = now+5;
                    else {
                        p.extinguish();
                        anchor = pos;
                        p.setAttached(RECALL,now+80);
                    }
                    Vec3d path = end.subtract(start);
                    for (var e : around(p,start.lerp(end,.5),path.length()/2+1.5)) {
                        if (e.getBoundingBox().expand(.75,1,.75).raycast(start,end).isPresent()
                            || e.getBoundingBox().expand(.75).contains(start)) {
                            hits.add(e.getUuid());
                            strike(p,e,skill/3,skill == 1 ? 10 : 8,skill == 1 ? 6 : 0);
                        }
                    }
                    p.requestTeleport(end.x,end.y-.25,end.z);
                    if (skill == 4) p.fallDistance = 0;
                    duration = 80;
                }
                case 2 -> duration = 20;
                case 5 -> {
                    start = EventHorizon.aim(p,16,ElementalSword::canTarget);
                    if (start == null) return false;
                    end = start;
                    duration = 120;
                }
                case 7 -> {
                    guardEnd = now+160;
                    p.setAttached(SHIELD,3);
                    duration = 160;
                }
                case 8 -> duration = 40;
                case 9,10 -> {
                    Vec3d ray = p.raycast(14,1,false).getPos();
                    var hit = ProjectileUtil.raycast(p,eye,ray,p.getBoundingBox().stretch(ray.subtract(eye)).expand(1),
                        e -> e instanceof LivingEntity living && e.isAlive() && canTarget(p,living),
                        eye.squaredDistanceTo(ray));
                    if (hit == null) return false;
                    target = (LivingEntity)hit.getEntity();
                    start = eye.add(0,-.35,0);
                    end = target.getBoundingBox().getCenter();
                    if (skill == 9) {
                        boolean boss = ElementalReaction.boss(target);
                        strike(p,target,3,10,boss ? 9 : 5);
                        if (!boss) {
                            pull = target;
                            pullEnd = now+14;
                        }
                        duration = 14;
                    } else {
                        seed = target;
                        seedEnd = now+160;
                        heals = 0;
                        strike(p,target,3,12,0);
                        duration = 160;
                    }
                }
                case 11 -> duration = 160;
                default -> throw new IllegalArgumentException();
            }
            if (skill != 4 && skill != 7 && skill != 9 && skill != 10)
                fields.add(new Field(skill,start,end,now,duration,hits));
            fx(p,skill,start,end,target,duration);
            return true;
        }

        void tick(ServerPlayerEntity p) {
            long now = p.getEntityWorld().getTime();
            if (now >= guardEnd && p.hasAttached(SHIELD)) p.removeAttached(SHIELD);
            if (now >= p.getAttachedOrElse(RECALL,Long.MAX_VALUE)) p.removeAttached(RECALL);
            if (pull != null) {
                Vec3d delta = p.getEntityPos().subtract(pull.getEntityPos());
                if (now >= pullEnd || !pull.isAlive() || pull.getEntityWorld() != p.getEntityWorld()
                    || delta.length() < 1.8 || delta.length() > 18 || !canTarget(p,pull) || !p.canSee(pull)) pull = null;
                else push(pull,delta.normalize().multiply(Math.min(1.1,delta.length()*.3)).add(0,.11,0));
            }
            if (seed != null) {
                if (now >= seedEnd || seed.getEntityWorld() != p.getEntityWorld()) seed = null;
                else if (seed.isDead()) {
                    Vec3d at = seed.getBoundingBox().getCenter();
                    for (var e : around(p,at,5)) strike(p,e,3,8,0);
                    fx(p,19,at,at,seed,16);
                    seed = null;
                } else if (seed.isRemoved()) seed = null;
            }
            fields.removeIf(f -> {
                int age = (int)(now-f.born);
                if (age > 0 && age <= f.duration) f.pulse(p,age);
                return age >= f.duration;
            });
            if (fields.isEmpty() && seed == null && pull == null && !p.hasAttached(SHIELD) && !p.hasAttached(RECALL))
                p.removeAttached(ACTIVE);
        }
    }
}
