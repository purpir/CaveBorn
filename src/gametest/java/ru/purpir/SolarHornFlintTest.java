package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.GoatHornItem;
import net.minecraft.item.Instruments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import ru.purpir.effect.ModStatusEffects;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarHornAbility;
import ru.purpir.item.ModItems;

public class SolarHornFlintTest {
    private static ItemStack infused(ItemStack stack) {
        var result = SolarInfusionSystem.infuseSword(stack, new ItemStack(ModItems.SOLAR_CRYSTAL));
        if (result.isEmpty() || !SolarInfusionSystem.isInfused(result)
                || !SolarInfusionSystem.hasDedicatedInfusionContent(result)
                || SolarInfusionSystem.getAdditionalDamage(result) != 0.0F) {
            throw new AssertionError("Invalid infusion for " + stack);
        }
        return result;
    }

    @GameTest
    public void horn(TestContext context) throws Exception {
        var world = context.getWorld();
        var player = context.createMockCreativeServerPlayerInWorld();
        player.changeGameMode(GameMode.SURVIVAL);
        player.refreshPositionAfterTeleport(context.getAbsolute(new Vec3d(0.5, 40, 0.5)));
        var instrument = world.getRegistryManager().getOrThrow(RegistryKeys.INSTRUMENT)
            .getOrThrow(Instruments.PONDER_GOAT_HORN);
        var ordinary = GoatHornItem.getStackForInstrument(Items.GOAT_HORN, instrument);
        var solar = infused(ordinary);
        var bareHorn = infused(new ItemStack(Items.GOAT_HORN));
        if (bareHorn.get(net.minecraft.component.DataComponentTypes.INSTRUMENT) == null
                || !solar.get(net.minecraft.component.DataComponentTypes.INSTRUMENT)
                    .equals(ordinary.get(net.minecraft.component.DataComponentTypes.INSTRUMENT))) {
            throw new AssertionError("Infused creative horn missing instrument or survival instrument changed");
        }
        var enemy = context.spawnEntity(EntityType.SPIDER, new Vec3d(4.5, 40, 0.5));
        var distant = context.spawnEntity(EntityType.SPIDER, new Vec3d(14.5, 40, 0.5));
        var animal = context.spawnEntity(EntityType.PIG, new Vec3d(3.5, 40, 0.5));
        var speed = enemy.getAttributeValue(EntityAttributes.MOVEMENT_SPEED);
        float startHealth = enemy.getHealth();
        player.setStackInHand(Hand.MAIN_HAND, ordinary);
        if (!Items.GOAT_HORN.use(world, player, Hand.MAIN_HAND).isAccepted()
                || enemy.getHealth() != startHealth || player.getItemCooldownManager().isCoolingDown(solar)) {
            throw new AssertionError("Ordinary horn behavior changed");
        }
        player.clearActiveItem();
        player.setStackInHand(Hand.MAIN_HAND, solar);
        if (!Items.GOAT_HORN.use(world, player, Hand.MAIN_HAND).isAccepted()) {
            throw new AssertionError("Solar horn use failed");
        }
        if (Math.abs(enemy.getHealth() - (startHealth - 10)) > 1e-5
                || !enemy.hasStatusEffect(StatusEffects.BLINDNESS) || !enemy.hasStatusEffect(ModStatusEffects.CHILL)
                || enemy.getStatusEffect(StatusEffects.BLINDNESS).getDuration() != 100
                || enemy.getStatusEffect(ModStatusEffects.CHILL).getDuration() != 100
                || Math.abs(enemy.getAttributeValue(EntityAttributes.MOVEMENT_SPEED) - speed * 0.5) > 1e-5
                || enemy.getFireTicks() != 100 || distant.getHealth() != distant.getMaxHealth()
                || animal.getHealth() != animal.getMaxHealth() || player.getFireTicks() > 0) {
            throw new AssertionError("Incorrect horn damage/status/scope: " + enemy.getHealth());
        }
        enemy.setTarget(player);
        if (enemy.getTarget() != null) throw new AssertionError("Dazed mob can still target");
        player.clearActiveItem();
        var replacement = infused(ordinary);
        if (!player.getItemCooldownManager().isCoolingDown(replacement)
                || Items.GOAT_HORN.use(world, player, Hand.MAIN_HAND).isAccepted()) {
            throw new AssertionError("Solar cooldown can be bypassed");
        }
        player.getItemCooldownManager().update();
        if (Math.abs(player.getItemCooldownManager().getCooldownProgress(replacement, 0)
                - 1199.0F / 1200.0F) > 1e-5) throw new AssertionError("Cooldown is not 60 seconds");
        // Verify reset also clears the player's solar cooldown while the horn is stowed.
        player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        world.getServer().getCommandSource().getDispatcher().execute("caveborn clearcooldown",
            player.getCommandSource().withLevel(4));
        if (player.getItemCooldownManager().isCoolingDown(replacement)
                || SolarHornAbility.restoreCooldown(player)) throw new AssertionError("Horn cooldown was not cleared");
        if (!enemy.hasStatusEffect(StatusEffects.BLINDNESS) || !enemy.hasStatusEffect(ModStatusEffects.CHILL)) {
            throw new AssertionError("Cooldown reset removed active effects");
        }
        enemy.discard();
        distant.discard();
        animal.discard();
        context.complete();
    }

    @GameTest
    public void flint(TestContext context) {
        var world = context.getWorld();
        var player = context.createMockCreativeServerPlayerInWorld();
        player.changeGameMode(GameMode.SURVIVAL);
        var fireRule = world.getGameRules().get(GameRules.DO_FIRE_TICK);
        boolean previous = fireRule.get();
        try {
            fireRule.set(true, world.getServer());
            var start = context.getAbsolutePos(new BlockPos(1, 60, 1));
            verifyFlint(context, player, new ItemStack(Items.FLINT_AND_STEEL), start, 1);
            verifyFlint(context, player, infused(new ItemStack(Items.FLINT_AND_STEEL)), start.east(3), 7);
            fireRule.set(false, world.getServer());
            verifyFlint(context, player, infused(new ItemStack(Items.FLINT_AND_STEEL)), start.east(6), 7);
        } finally {
            fireRule.set(previous, world.getServer());
        }
        context.complete();
    }

    private static void verifyFlint(TestContext context, net.minecraft.server.network.ServerPlayerEntity player,
                                    ItemStack stack, BlockPos start, int count) {
        var world = context.getWorld();
        // Clear isolated fixtures at the end so fire never reaches other tests.
        for (int i = 0; i < 8; i++) {
            world.setBlockState(start.south(i), Blocks.OAK_PLANKS.getDefaultState());
            world.setBlockState(start.south(i).up(), Blocks.AIR.getDefaultState());
        }
        player.refreshPositionAfterTeleport(start.north().up().toBottomCenterPos());
        player.setYaw(0);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        var hit = new BlockHitResult(start.toCenterPos().add(0, 0.5, 0), Direction.UP, start, false);
        try {
            if (!Items.FLINT_AND_STEEL.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted()
                    || stack.getDamage() != 1) throw new AssertionError("Flint use or durability failed");
            for (int i = 0; i < 8; i++) {
                if (world.getBlockState(start.south(i).up()).isOf(Blocks.FIRE) != (i < count)
                        || !world.getBlockState(start.south(i)).isOf(Blocks.OAK_PLANKS)) {
                    throw new AssertionError("Wrong fire line at position " + i + " expected " + count);
                }
            }
        } finally {
            for (int i = 0; i < 8; i++) {
                world.setBlockState(start.south(i).up(), Blocks.AIR.getDefaultState());
                world.setBlockState(start.south(i), Blocks.AIR.getDefaultState());
            }
        }
    }
}
