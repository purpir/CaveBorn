package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.item.*;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.event.SolarArmor;
import ru.purpir.event.SolarArsenal;
import ru.purpir.event.SolarEye;
import ru.purpir.event.SolarHornAbility;
import ru.purpir.item.ModItems;
import ru.purpir.solar.ArmorSet;

public class SolarArsenalTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static ItemStack infused(ItemStack stack) {
        var result = SolarInfusionSystem.infuseSword(stack, new ItemStack(ModItems.SOLAR_CRYSTAL));
        check(!result.isEmpty() && SolarInfusionSystem.isInfused(result)
            && SolarInfusionSystem.hasDedicatedInfusionContent(result)
            && SolarInfusionSystem.getAdditionalDamage(result) == 0, "Invalid infusion for " + stack);
        return result;
    }

    private static ServerPlayerEntity player(TestContext context, int y) {
        var player = context.createMockCreativeServerPlayerInWorld();
        player.changeGameMode(GameMode.SURVIVAL);
        player.refreshPositionAfterTeleport(context.getAbsolute(new Vec3d(.5, y, .5)));
        player.setNoGravity(true);
        player.setYaw(0);
        player.setHeadYaw(0);
        player.setPitch(0);
        return player;
    }

    private static void verifyReset(ServerPlayerEntity player, ItemStack stack, int ticks) {
        var cooldowns = player.getItemCooldownManager();
        check(!cooldowns.isCoolingDown(stack.getItem().getDefaultStack()) || stack.isOf(Items.GOAT_HORN),
            "Solar cooldown blocked the vanilla item");
        cooldowns.update();
        check(Math.abs(cooldowns.getCooldownProgress(stack, 0) - (ticks - 1f) / ticks) < 1e-5, "Wrong cooldown on " + stack);
        player.clearActiveItem();
        player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        var source = player.getCommandSource().withLevel(4);
        try {
            source.getDispatcher().execute("caveborn clearcooldown", source);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        check(!cooldowns.isCoolingDown(stack) && !SolarHornAbility.restoreCooldown(player), "Cooldown survived reset");
    }

    @GameTest
    public void horn(TestContext context) {
        var world = context.getWorld();
        var player = player(context, 70);
        var instrument = world.getRegistryManager().getOrThrow(RegistryKeys.INSTRUMENT).getOrThrow(Instruments.PONDER_GOAT_HORN);
        var ordinary = GoatHornItem.getStackForInstrument(Items.GOAT_HORN, instrument);
        var solar = infused(ordinary);
        check(infused(new ItemStack(Items.GOAT_HORN)).contains(DataComponentTypes.INSTRUMENT)
            && solar.get(DataComponentTypes.INSTRUMENT).equals(ordinary.get(DataComponentTypes.INSTRUMENT)), "Lost horn instrument");
        var enemy = context.spawnEntity(EntityType.SPIDER, new Vec3d(4.5, 70, .5));
        var high = context.spawnEntity(EntityType.SPIDER, new Vec3d(.5, 79, .5));
        var distant = context.spawnEntity(EntityType.SPIDER, new Vec3d(11.5, 80, .5));
        var animal = context.spawnEntity(EntityType.PIG, new Vec3d(3.5, 70, .5));
        for (var mob : java.util.List.of(enemy, high, distant, animal)) {
            mob.setNoGravity(true);
            mob.setAiDisabled(true);
        }
        var edge = player.getBlockPos().east(12);
        world.setBlockState(edge.down(), Blocks.STONE.getDefaultState());
        player.setStackInHand(Hand.MAIN_HAND, ordinary);
        check(ordinary.use(world, player, Hand.MAIN_HAND).isAccepted() && !player.getItemCooldownManager().isCoolingDown(solar), "Ordinary horn");
        player.clearActiveItem();
        player.setStackInHand(Hand.MAIN_HAND, solar);
        check(solar.use(world, player, Hand.MAIN_HAND).isAccepted(), "Solar horn");
        check(!Items.GOAT_HORN.use(world, player, Hand.MAIN_HAND).isAccepted(), "Horn cooldown bypass");
        verifyReset(player, infused(ordinary), 1200);
        context.waitAndRun(7, () -> {
            check(enemy.getHealth() == enemy.getMaxHealth() - 10 && enemy.isOnFire() && enemy.getVelocity().x > 0, "Wave damage or knockback");
            check(high.getHealth() == high.getMaxHealth() && world.isAir(edge), "Wave arrived too soon");
        });
        context.waitAndRun(17, () -> {
            check(high.isOnFire() && distant.getHealth() == distant.getMaxHealth() && !animal.isOnFire(), "Wrong sphere");
            check(world.getBlockState(edge).isOf(Blocks.FIRE), "Missing fire ring");
            world.setBlockState(edge, Blocks.AIR.getDefaultState());
            world.setBlockState(edge.down(), Blocks.AIR.getDefaultState());
            for (var mob : java.util.List.of(enemy, high, distant, animal)) mob.discard();
            context.complete();
        });
    }

    @GameTest
    public void supernova(TestContext context) {
        var world = context.getWorld();
        var owner = player(context, 90);
        var charge = infused(new ItemStack(Items.FIRE_CHARGE));
        owner.setStackInHand(Hand.MAIN_HAND, charge);
        var wall = owner.getBlockPos().south(5).up();
        world.setBlockState(wall, Blocks.STONE.getDefaultState());
        var enemy = context.spawnEntity(EntityType.SPIDER, new Vec3d(3.5, 90, 4.5));
        check(charge.use(world, owner, Hand.MAIN_HAND).isAccepted() && charge.isEmpty(), "Charge consumption");
        verifyReset(owner, infused(new ItemStack(Items.FIRE_CHARGE)), 100);
        var area = new Box(wall).expand(8);
        var ball = world.getEntitiesByClass(SmallFireballEntity.class, area, e -> e.hasAttached(SolarArsenal.FRAGMENT)).getFirst();
        for (int i = 0; i < 6 && ball.isAlive(); i++) ball.tick();
        var fragments = world.getEntitiesByClass(SmallFireballEntity.class, area, e -> e.getAttachedOrElse(SolarArsenal.FRAGMENT, false));
        check(fragments.size() == 8 && enemy.getHealth() == enemy.getMaxHealth() - 12 && enemy.isOnFire(), "Nova failed");
        check(world.getBlockState(wall).isOf(Blocks.STONE), "Nova broke terrain");
        fragments.forEach(e -> e.discard());
        world.setBlockState(wall, Blocks.AIR.getDefaultState());
        enemy.discard();
        context.complete();
    }

    @GameTest
    public void harpoon(TestContext context) {
        var world = context.getWorld();
        var owner = player(context, 110);
        var rod = infused(new ItemStack(Items.FISHING_ROD));
        owner.setStackInHand(Hand.MAIN_HAND, rod);
        var wall = owner.getBlockPos().south(6).up();
        world.setBlockState(wall, Blocks.STONE.getDefaultState());
        rod.use(world, owner, Hand.MAIN_HAND);
        var hook = owner.fishHook;
        check(hook.getVelocity().length() > 2 && !owner.getItemCooldownManager().isCoolingDown(rod), "Harpoon launch");
        for (int i = 0; i < 6; i++) hook.tick();
        rod.use(world, owner, Hand.MAIN_HAND);
        check(owner.getVelocity().z > 1, "Grapple failed");
        verifyReset(owner, rod, 200);
        owner.setVelocity(Vec3d.ZERO);
        world.setBlockState(wall, Blocks.AIR.getDefaultState());
        var enemy = context.spawnEntity(EntityType.SPIDER, new Vec3d(.5, 111, 5.5));
        owner.setStackInHand(Hand.MAIN_HAND, rod);
        rod.use(world, owner, Hand.MAIN_HAND);
        for (int i = 0; i < 4; i++) owner.fishHook.tick();
        rod.use(world, owner, Hand.MAIN_HAND);
        check(enemy.getHealth() == enemy.getMaxHealth() - 6 && enemy.getFireTicks() == 80 && enemy.getVelocity().z < 0, "Harpoon hit");
        enemy.discard();
        context.complete();
    }

    private static void holdAim(TestContext context, ServerPlayerEntity owner, ItemStack scope) {
        scope.use(context.getWorld(), owner, Hand.MAIN_HAND);
        // LivingEntity.getRotationVec reads head yaw independently of body yaw.
        context.runAtEveryTick(() -> {
            owner.setYaw(0);
            owner.setHeadYaw(0);
            owner.setPitch(0);
        });
    }

    @GameTest(setupTicks = 130, maxTicks = 120)
    public void noSun(TestContext context) {
        var world = context.getWorld();
        long time = world.getTimeOfDay();
        float rain = world.getRainGradient(1);
        var owner = player(context, 145);
        var scope = infused(new ItemStack(Items.SPYGLASS));
        owner.setStackInHand(Hand.MAIN_HAND, scope);
        var enemy = context.spawnEntity(EntityType.SPIDER, new Vec3d(.5, 146, 9.5));
        enemy.setAiDisabled(true);
        enemy.setNoGravity(true);
        world.setTimeOfDay(18000);
        holdAim(context, owner, scope);
        context.waitAndRun(45, () -> {
            world.setTimeOfDay(6000);
            world.setRainGradient(1);
            check(!owner.hasAttached(SolarEye.MARK) && !owner.getItemCooldownManager().isCoolingDown(scope), "Night lock");
        });
        context.waitAndRun(90, () -> {
            world.setTimeOfDay(time + 90);
            world.setRainGradient(rain);
            check(!owner.hasAttached(SolarEye.MARK) && !owner.getItemCooldownManager().isCoolingDown(scope)
                && enemy.getHealth() == enemy.getMaxHealth(), "Rain lock");
            owner.clearActiveItem();
            enemy.discard();
            context.complete();
        });
    }

    @GameTest
    public void stowedArmorReset(TestContext context) {
        var owner = player(context, 160);
        var attacker = context.spawnEntity(EntityType.SPIDER, new Vec3d(.5, 160, 4.5));
        var slots = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) owner.equipStack(slots[i], infused(new ItemStack(ArmorSet.DIAMOND.pieces.get(i))));
        check(SolarArmor.block(context.getWorld(), owner, owner.getDamageSources().mobAttack(attacker)), "No shard consumed");
        context.waitAndRun(2, () -> {
            check(owner.getAttachedOrElse(SolarArmor.SHARDS, 0) == 2, "Wrong shard count");
            var helmet = owner.getEquippedStack(EquipmentSlot.HEAD);
            owner.equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
            var rod = infused(new ItemStack(Items.FISHING_ROD));
            owner.getItemCooldownManager().set(rod, 200);
            verifyReset(owner, rod, 200);
            owner.equipStack(EquipmentSlot.HEAD, helmet);
        });
        context.waitAndRun(4, () -> {
            check(owner.getAttachedOrElse(SolarArmor.SHARDS, 0) == 3, "Missing shard after reset");
            attacker.discard();
            context.complete();
        });
    }

    @GameTest(maxTicks = 100)
    public void eye(TestContext context) {
        var world = context.getWorld();
        world.setTimeOfDay(6000);
        world.setRainGradient(0);
        var owner = player(context, 130);
        var scope = infused(new ItemStack(Items.SPYGLASS));
        owner.setStackInHand(Hand.MAIN_HAND, scope);
        var enemy = context.spawnEntity(EntityType.SPIDER, new Vec3d(.5, 131, 9.5));
        enemy.setAiDisabled(true);
        enemy.setNoGravity(true);
        enemy.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(40);
        enemy.setHealth(40);
        var nearby = context.spawnEntity(EntityType.SPIDER, new Vec3d(2.5, 131, 9.5));
        nearby.setAiDisabled(true);
        nearby.setNoGravity(true);
        holdAim(context, owner, scope);
        context.waitAndRun(39, () -> check(!owner.hasAttached(SolarEye.MARK), "Early lock"));
        context.waitAndRun(41, () -> {
            check(owner.hasAttached(SolarEye.MARK), "Target not marked " + owner.getActiveItem()
                + " " + owner.getEyePos() + " " + enemy.getEntityPos() + " alive=" + enemy.isAlive()
                + " day=" + world.getTimeOfDay() + " rain=" + world.isRaining() + " dir=" + owner.getRotationVec(1));
            verifyReset(owner, scope, 600);
        });
        context.waitAndRun(63, () -> {
            check(enemy.getHealth() == 20 && nearby.getHealth() == nearby.getMaxHealth() - 8
                && !owner.hasAttached(SolarEye.MARK), "Wrong beam after lowering scope");
            enemy.discard();
            nearby.discard();
            context.complete();
        });
    }
}
