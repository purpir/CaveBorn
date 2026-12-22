package ru.purpir.engineering;

import net.minecraft.entity.*;
import net.minecraft.entity.damage.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.item.consume.UseAction;
import static ru.purpir.engineering.MechanismFx.*;
import net.minecraft.registry.*;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import ru.purpir.component.ModComponents;
import ru.purpir.event.BladeDanceHandler;
import ru.purpir.factory.*;
import ru.purpir.item.ModItems;

import java.util.*;
import static ru.purpir.engineering.Engineering.*;

public final class MechanicalWeapon extends Item {
    private static final int DURATION=72000;
    private static final RegistryKey<DamageType> HIT=damageType("mechanical"), AP=damageType("piercing");
    private static RegistryKey<DamageType> damageType(String name) {
        return RegistryKey.of(RegistryKeys.DAMAGE_TYPE,Identifier.of("caveborn",name));
    }

    public MechanicalWeapon(Settings settings) { super(settings); }
    @Override public int getMaxUseTime(ItemStack stack,LivingEntity user) { return DURATION; }
    @Override public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }
    private int charge(ItemStack stack) {
        int base=this==RAIL ? 30 : this==FIST ? 18 : this==HAMMER ? 12 : 8;
        return installed(stack)==SPEED ? base*2/3 : base;
    }
    private static void cooldown(PlayerEntity p,ItemStack stack,int ticks) {
        p.getItemCooldownManager().set(stack,installed(stack)==COOLING ? ticks*2/3 : ticks);
    }
    @Override public ActionResult use(World world,PlayerEntity p,Hand hand) {
        var stack=p.getStackInHand(hand);
        if (p.getItemCooldownManager().isCoolingDown(stack)) return ActionResult.FAIL;
        if (this==MINI && !ammo(p,false)) {
            if (!world.isClient()) p.sendMessage(Text.translatable("engineering.caveborn.ammo"),true);
            return ActionResult.FAIL;
        }
        p.setCurrentHand(hand);
        return ActionResult.CONSUME;
    }

    @Override public void usageTick(World world,LivingEntity user,ItemStack stack,int remaining) {
        if (!(user instanceof ServerPlayerEntity p) || !(world instanceof ServerWorld w)) return;
        int time=DURATION-remaining;
        if (this==SAW || this==MINI) {
            int delay=(this==MINI ? 4 : 5)-(installed(stack)==SPEED ? 1 : 0);
            if (time%delay!=0) return;
            if (this==SAW) saw(w,p,stack);
            else fireRound(w,p,stack);
            return;
        }
        if (this==GRAVITY && time>=charge(stack)) {
            var target=aim(p,15).first();
            if (movable(target)) {
                Vec3d anchor=p.getEyePos().add(p.getRotationVector().multiply(2.6));
                Vec3d delta=anchor.subtract(center(target));
                push(target,delta.multiply(Math.min(.45,1.35/Math.max(.1,delta.length()))));
                if (time%3==0) send(w,Kind.HOLD,muzzle(p),center(target));
            }
        }
        if (time==charge(stack)) {
            sound(p,SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,1.65f);
            send(w,Kind.CHARGE,muzzle(p),muzzle(p).add(p.getRotationVector()));
        }
    }

    @Override public boolean onStoppedUsing(ItemStack stack,World world,LivingEntity user,int remaining) {
        if (this==SAW && user instanceof ServerPlayerEntity player) cooldown(player,stack,12);
        if (this==MINI || this==SAW || DURATION-remaining<charge(stack)) return false;
        if (!(user instanceof ServerPlayerEntity p) || !(world instanceof ServerWorld w)) return true;
        if (p.getItemCooldownManager().isCoolingDown(stack)) return false;
        if (this==HAMMER) {
            if (!p.isOnGround()) return false;
            for (var target:w.getEntitiesByClass(LivingEntity.class,p.getBoundingBox().expand(5,2,5),
                    e -> eligible(p,e) && e.squaredDistanceTo(p)<=25 && p.canSee(e))) {
                if (hit(p,stack,target,24) && movable(target))
                    push(target,target.getEntityPos().subtract(p.getEntityPos()).normalize().multiply(.5).add(0,1.05,0));
            }
            send(w,Kind.SLAM,p.getEntityPos().add(0,.08,0),muzzle(p));
            sound(p,SoundEvents.ENTITY_GENERIC_EXPLODE.value(),.75f);
            cooldown(p,stack,58);
        } else if (this==RAIL) {
            var ray=aim(p,64);
            for (var e:ray.targets) hit(p,stack,e,34);
            send(w,Kind.RAIL,muzzle(p),ray.end);
            sound(p,SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, .55f);
            cooldown(p,stack,44);
        } else if (this==TESLA) {
            arc(p,stack);
            cooldown(p,stack,36);
        } else {
            var ray=aim(p,this==FIST ? 4 : 15);
            var target=ray.first();
            send(w,this==CHAIN ? Kind.LINK : this==FIST ? Kind.PUNCH : Kind.THROW,
                muzzle(p),this==GRAVITY ? ray.end : target==null ? ray.end : center(target));
            if (target!=null) {
                if (this==CHAIN) {
                    if (hit(p,stack,target,24) && movable(target)) {
                        Vec3d back=p.getEntityPos().subtract(target.getEntityPos());
                        push(target,back.normalize().multiply(Math.min(2.2,back.length()*.23)).add(0,.35,0));
                    }
                } else if (this==FIST) {
                    if (hit(p,stack,target,30) && movable(target)) push(target,p.getRotationVector().multiply(2.3).add(0,.55,0));
                } else if (hit(p,stack,target,16) && movable(target)) {
                    push(target,p.getRotationVector().multiply(2.4).add(0,.32,0));
                    GravityThrows.launch(p,target,stack);
                }
            }
            sound(p,this==CHAIN ? SoundEvents.BLOCK_CHAIN_BREAK : SoundEvents.ENTITY_IRON_GOLEM_ATTACK,1.1f);
            cooldown(p,stack,this==FIST ? 32 : 26);
        }
        return true;
    }

    private static boolean ammo(PlayerEntity player,boolean consume) {
        if (player.isCreative()) return true;
        var inv=player.getInventory();
        for (int i=0;i<36;i++) {
            if (inv.getStack(i).isOf(ModItems.TITANIUM_NUGGET)) {
                if (consume) inv.removeStack(i,1);
                return true;
            }
        }
        return false;
    }

    private static void fireRound(ServerWorld w,ServerPlayerEntity p,ItemStack stack) {
        if (!ammo(p,true)) {
            p.sendMessage(Text.translatable("engineering.caveborn.ammo"),true);
            p.stopUsingItem();
            return;
        }
        var ray=aim(p,40);
        var target=ray.first();
        if (target!=null) hit(p,stack,target,24);
        send(w,Kind.ROUND,muzzle(p),target==null ? ray.end : center(target));
        sound(p,SoundEvents.ITEM_CROSSBOW_SHOOT,1.7f);
        // Heat is a cooling deadline, so stowing or swapping the gun cannot reset it.
        long now=w.getTime();
        long heat=Math.max(0,stack.getOrDefault(ModComponents.HEAT_UNTIL,0L)-now)+(installed(stack)==COOLING ? 7 : 9);
        if (heat>=104) {
            stack.remove(ModComponents.HEAT_UNTIL);
            p.stopUsingItem();
            cooldown(p,stack,70);
            sound(p,SoundEvents.BLOCK_FIRE_EXTINGUISH,.8f);
            send(w,Kind.VENT,muzzle(p),muzzle(p).add(0,.85,0));
            p.sendMessage(Text.translatable("engineering.caveborn.hot"),true);
        } else {
            stack.set(ModComponents.HEAT_UNTIL,now+heat);
            p.sendMessage(Text.translatable("engineering.caveborn.heat",heat*100/104),true);
        }
    }

    private static void saw(ServerWorld w,ServerPlayerEntity p,ItemStack stack) {
        var ray=aim(p,4);
        var target=ray.first();
        if (target!=null || ray.block.getType()==HitResult.Type.BLOCK)
            send(w,Kind.SAW,muzzle(p),target!=null ? center(target) : ray.end);
        if (target!=null) hit(p,stack,target,7);
        else if (ray.block.getType()==HitResult.Type.BLOCK) {
            var pos=ray.block.getBlockPos();
            if (w.getBlockState(pos).isIn(BlockTags.LOGS) && p.canModifyAt(w,pos) && p.canInteractWithBlockAt(pos,0))
                p.interactionManager.tryBreakBlock(pos);
        }
        sound(p,SoundEvents.BLOCK_GRINDSTONE_USE,1.75f);
    }

    private static void arc(ServerPlayerEntity p,ItemStack stack) {
        var w=p.getEntityWorld();
        var ray=aim(p,22);
        var target=ray.first();
        var from=muzzle(p);
        if (target==null) send(w,Kind.ARC,from,ray.end);
        Set<LivingEntity> seen=new HashSet<>();
        for (int i=0;i<5 && target!=null;i++) {
            seen.add(target);
            var here=center(target);
            send(w,Kind.ARC,from,here);
            hit(p,stack,target,16-i*2);
            from=here;
            var previous=target;
            target=w.getEntitiesByClass(LivingEntity.class,previous.getBoundingBox().expand(6),
                    e -> !seen.contains(e) && eligible(p,e) && previous.squaredDistanceTo(e)<=36 && previous.canSee(e))
                .stream().min(Comparator.comparingDouble(e->previous.squaredDistanceTo(e))).orElse(null);
        }
        sound(p,SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT,1.55f);
    }

    private record Ray(BlockHitResult block,Vec3d end,List<LivingEntity> targets) {
        LivingEntity first() { return targets.isEmpty() ? null : targets.getFirst(); }
    }
    private static Ray aim(ServerPlayerEntity p,int range) {
        var w=p.getEntityWorld();
        Vec3d from=p.getEyePos();
        var block=w.raycast(new RaycastContext(from,from.add(p.getRotationVector().multiply(range)),
            RaycastContext.ShapeType.COLLIDER,RaycastContext.FluidHandling.NONE,p));
        Vec3d end=block.getPos();
        var entities=w.getEntitiesByClass(LivingEntity.class,new Box(from,end).expand(.25),e -> {
            var box=e.getBoundingBox().expand(.14);
            return eligible(p,e) && (box.contains(from) || box.raycast(from,end).isPresent());
        });
        entities.sort(Comparator.comparingDouble(e->e.getBoundingBox().squaredMagnitude(from)));
        return new Ray(block,end,entities);
    }

    static boolean eligible(ServerPlayerEntity p,LivingEntity target) {
        return target.isAlive() && target.isAttackable() && BladeDanceHandler.eligible(p,target)
            && !(target instanceof RepairCrystal node && node.isPersonal())
            && (!(target instanceof ServerPlayerEntity) || p.getEntityWorld().getServer().isPvpEnabled());
    }
    static boolean movable(LivingEntity e) {
        return e!=null && !(e instanceof RepairCrystal || e instanceof WarMachine);
    }
    static void push(LivingEntity e,Vec3d motion) {
        e.setVelocity(motion);
        e.velocityModified=true;
    }
    static boolean hit(ServerPlayerEntity p,ItemStack stack,LivingEntity e,float amount) {
        var world=p.getEntityWorld();
        Item module=installed(stack);
        var type=world.getRegistryManager().getOrThrow(RegistryKeys.DAMAGE_TYPE).getOrThrow(module==PIERCE ? AP : HIT);
        return e.damage(world,new DamageSource(type,p),module==POWER ? amount*1.25f : amount);
    }
    private static Vec3d center(Entity e) { return e.getBoundingBox().getCenter(); }
    private static void sound(ServerPlayerEntity p,SoundEvent sound,float pitch) {
        p.getEntityWorld().playSound(null,p.getBlockPos(),sound,SoundCategory.PLAYERS,.85f,pitch);
    }
}
