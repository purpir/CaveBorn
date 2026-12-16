package ru.purpir.ability;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.enchantment.EnchantmentEffectContext;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.enchantment.effect.EnchantmentEffectTarget;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.WindChargeEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ru.purpir.Caveborn;
import ru.purpir.component.CooldownComponent;
import ru.purpir.component.ModComponents;
import ru.purpir.config.SolarAbilityConfig;
import ru.purpir.enchantment.SolarAwakening;
import ru.purpir.enchantment.SolarInfusionSystem;

import java.util.ArrayList;
import java.util.List;

public class MaceAbility implements SwordAbility {
    private static final String ABILITY_NAME = "mace";
    private static final int SECOND_SHOT_DELAY_TICKS = 20;
    private static final int STORM_COOLDOWN_TICKS = 30 * 20;
    private static final int LIGHTNING_INTERVAL_TICKS = 4;
    // Match the trident's TNT volume scaling.
    public static final float CHARGE_POWER = (float) (4.0 * Math.cbrt(3.0));
    private static final float STORM_POWER = (float) (4.0 * Math.cbrt(5.0));
    // Every marked shot explodes on impact. Zero means it can no longer bounce.
    public static final AttachmentType<Integer> BOUNCES_LEFT = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "mace_bounces_left"), builder -> builder.persistent(Codec.intRange(0, 3)));
    private static final AttachmentType<Long> STORM_READY = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "mace_storm_ready"), builder -> builder.persistent(Codec.LONG).copyOnDeath());
    private static final AttachmentType<List<ScheduledAction>> ACTIONS = AttachmentRegistry.create(
        Identifier.of(Caveborn.MOD_ID, "mace_actions"));

    public static void registerTicker() {
        ServerTickEvents.END_WORLD_TICK.register(MaceAbility::tickWorld);
    }
    
    @Override
    public boolean canUse(ItemStack stack) {
        return stack.isOf(Items.MACE) && SolarInfusionSystem.isInfused(stack);
    }
    
    @Override
    public boolean tryUse(PlayerEntity player, World world, ItemStack stack) {
        if (!canUse(stack) || !(world instanceof ServerWorld serverWorld)) {
            return false;
        }
        
        if (!SolarAbilityConfig.getInstance().isAbilityEnabled(getAbilityName())) {
            player.sendMessage(Text.translatable("ability.caveborn.disabled").formatted(Formatting.RED), true);
            return false;
        }
        
        long currentTime = world.getTime();
        int rank = SolarAwakening.rank(stack);
        int cooldownTicks = switch (rank) {
            case 3 -> 6;
            case 1, 2 -> 10;
            default -> 20;
        };
        CooldownComponent cooldown = stack.get(ModComponents.ABILITY_COOLDOWN);
        if (cooldown != null && cooldown.isOnCooldown(currentTime, cooldownTicks)) {
            long remainingTicks = cooldown.getRemainingCooldown(currentTime, cooldownTicks);
            double remainingSeconds = remainingTicks / 20.0;
            player.sendMessage(Text.translatable("ability.caveborn.cooldown", String.format("%.1f", remainingSeconds)).formatted(Formatting.RED), true);
            return false;
        }
        
        fireWindCharge(player, serverWorld, rank);

        // При солнечном заряде ветра во второй руке второй выстрел не расходует предмет.
        if (hasInfusedWindCharge(player)) {
            schedule(serverWorld, SECOND_SHOT_DELAY_TICKS, () -> {
                if (player.isAlive() && player.getEntityWorld() == serverWorld) {
                    fireWindCharge(player, serverWorld, rank);
                }
            });
        }
        
        stack.set(ModComponents.ABILITY_COOLDOWN, new CooldownComponent(currentTime));
        
        return true;
    }

    public static boolean hasInfusedWindCharge(PlayerEntity player) {
        ItemStack stack = player.getOffHandStack();
        return stack.isOf(Items.WIND_CHARGE) && SolarInfusionSystem.isInfused(stack);
    }

    private static void fireWindCharge(PlayerEntity player, ServerWorld world, int rank) {
        Vec3d lookVec = player.getRotationVec(1.0F);
        Vec3d spawnPos = player.getEyePos().add(lookVec.multiply(0.5));

        // Конструктор с игроком сохраняет владельца и позволяет солнечной инфузии
        // заряда корректно обработать взрыв.
        WindChargeEntity windCharge = new WindChargeEntity(
            player, world, spawnPos.x, spawnPos.y, spawnPos.z
        );
        if (rank >= 2) {
            windCharge.setAttached(BOUNCES_LEFT, rank == 3 ? 3 : 0);
        }
        windCharge.setVelocity(lookVec.multiply(1.5));
        world.spawnEntity(windCharge);
        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_BREEZE_SHOOT,
            SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    public static void onHit(ServerPlayerEntity player, ItemStack stack, LivingEntity target) {
        int rank = SolarAwakening.rank(stack);
        if (rank == 0 || !SolarAbilityConfig.getInstance().isAbilityEnabled(ABILITY_NAME)) {
            return;
        }

        target.setOnFireFor(5.0F);
        if (rank < 2) {
            return;
        }

        ServerWorld world = player.getEntityWorld();
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 4), player);
        if (MaceItem.shouldDealAdditionalDamage(player)) {
            var burst = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.WIND_BURST);
            if (EnchantmentHelper.getLevel(burst, stack) == 0) {
                burst.value().onTargetDamaged(world, 1, new EnchantmentEffectContext(stack, EquipmentSlot.MAINHAND, player),
                    EnchantmentEffectTarget.ATTACKER, target, world.getDamageSources().maceSmash(player));
            }
        }

        Vec3d impact = target.getEntityPos();
        if (rank == 3 && player.isSneaking()) {
            tryStorm(world, player, target, impact);
        }
        // The normal bolt doubles as the first of the five storm strikes.
        strike(world, player, target, impact);
    }

    private static void tryStorm(ServerWorld world, ServerPlayerEntity player, LivingEntity target, Vec3d impact) {
        long remaining = player.getAttachedOrElse(STORM_READY, 0L) - world.getTime();
        if (remaining > 0) {
            player.sendMessage(Text.translatable("message.caveborn.mace.cooldown", (remaining + 19) / 20), true);
            return;
        }
        player.setAttached(STORM_READY, world.getTime() + STORM_COOLDOWN_TICKS);
        world.createExplosion(player, impact.x, impact.y, impact.z, STORM_POWER, World.ExplosionSourceType.TNT);
        for (int i = 1; i < 5; i++) {
            schedule(world, i * LIGHTNING_INTERVAL_TICKS, () -> strike(world, player, target, impact));
        }
    }

    private static void strike(ServerWorld world, ServerPlayerEntity player, LivingEntity target, Vec3d impact) {
        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
        if (bolt == null) return;

        boolean sameWorld = target.getEntityWorld() == world;
        bolt.refreshPositionAfterTeleport(sameWorld ? target.getEntityPos() : impact);
        bolt.setChanneler(player);
        // Apply vanilla lightning once to the target, without hitting the nearby wielder.
        bolt.setCosmetic(true);
        world.spawnEntity(bolt);
        if (sameWorld && target.isAlive()) {
            // A melee hit or the preceding bolt would otherwise suppress the next strike.
            target.timeUntilRegen = 0;
            target.onStruckByLightning(world, bolt);
        }
    }

    private static void schedule(ServerWorld world, int delay, Runnable action) {
        world.getAttachedOrCreate(ACTIONS, ArrayList::new).add(new ScheduledAction(world.getTime() + delay, action));
    }

    private static void tickWorld(ServerWorld world) {
        List<ScheduledAction> actions = world.getAttached(ACTIONS);
        if (actions == null) return;
        actions.removeIf(scheduled -> {
            if (world.getTime() < scheduled.at()) return false;
            scheduled.action().run();
            return true;
        });
        if (actions.isEmpty()) world.removeAttached(ACTIONS);
    }

    private record ScheduledAction(long at, Runnable action) {}
    
    @Override
    public String getAbilityName() {
        return ABILITY_NAME;
    }
}
