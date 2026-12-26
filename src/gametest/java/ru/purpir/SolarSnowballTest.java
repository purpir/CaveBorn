package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SnowballItem;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.item.ModItems;

public class SolarSnowballTest {
    private static ItemStack infused() {
        var normal = new ItemStack(Items.SNOWBALL, 2);
        var crystal = new ItemStack(ModItems.SOLAR_CRYSTAL);
        if (!SolarInfusionSystem.canInfuse(normal, crystal)) throw new AssertionError("Snowball cannot be infused");
        var solar = SolarInfusionSystem.infuseSword(normal, crystal);
        if (!SolarInfusionSystem.isInfused(solar) || SolarInfusionSystem.isInfused(normal)
                || solar.getCount() != normal.getCount() || SolarInfusionSystem.canInfuse(solar, crystal)
                || !SolarInfusionSystem.hasDedicatedInfusionContent(solar)
                || SolarInfusionSystem.getAdditionalDamage(solar) != 0.0F) {
            throw new AssertionError("Incorrect snowball infusion");
        }
        return solar;
    }

    @GameTest
    public void handThrow(TestContext context) {
        var world = context.getWorld();
        var player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setPosition(context.getAbsolute(new Vec3d(0.5, 20.0, 0.5)));
        player.setYaw(0);
        player.setPitch(0);
        player.setStackInHand(Hand.MAIN_HAND, infused());
        Items.SNOWBALL.use(world, player, Hand.MAIN_HAND);

        var snowballs = world.getEntitiesByClass(SnowballEntity.class,
                Box.of(player.getEyePos(), 2.0, 2.0, 2.0), ball -> true);
        if (snowballs.size() != 1 || player.getStackInHand(Hand.MAIN_HAND).getCount() != 1) {
            throw new AssertionError("Throw should launch one snowball and use one item");
        }
        var solar = snowballs.getFirst();
        if (!SolarInfusionSystem.isInfused(solar.getStack())
                || Math.abs(solar.getVelocity().length() - SnowballItem.POWER * 2.0) > 1e-6
                || Math.abs(solar.getVelocity().x) > 1e-6 || Math.abs(solar.getVelocity().y) > 1e-6) {
            throw new AssertionError("Solar hand throw should fly straight at double launch speed: " + solar.getVelocity());
        }

        // Ordinary projectiles and normal gravity must stay unchanged.
        var normal = new SnowballEntity(world, solar.getX(), solar.getY(), solar.getZ(), new ItemStack(Items.SNOWBALL));
        normal.setVelocity(1, 0, 0, SnowballItem.POWER, 0);
        if (Math.abs(normal.getVelocity().length() - SnowballItem.POWER) > 1e-6
                || Math.abs(normal.getFinalGravity() - 0.03) > 1e-6
                || Math.abs(solar.getFinalGravity() - normal.getFinalGravity() * 0.5) > 1e-6) {
            throw new AssertionError("Incorrect speed or gravity");
        }
        solar.discard();
        context.complete();
    }

    @GameTest
    public void ignition(TestContext context) {
        hitTarget(context, EntityType.PIG, new ItemStack(Items.SNOWBALL), 1.5, 0.0F, false);
        hitTarget(context, EntityType.PIG, infused(), 3.5, 2.0F, true);
        // Keep the vanilla blaze weakness and apply only one hit; blazes cannot burn.
        hitTarget(context, EntityType.BLAZE, new ItemStack(Items.SNOWBALL), 1.5, 3.0F, false);
        hitTarget(context, EntityType.BLAZE, infused(), 3.5, 5.0F, false);
        context.complete();
    }

    private static void hitTarget(TestContext context, EntityType<? extends LivingEntity> type,
                                  ItemStack stack, double z, float expectedDamage, boolean burns) {
        var world = context.getWorld();
        var target = context.spawnEntity(type, new Vec3d(3.5, 20.0, z));
        float initialHealth = target.getHealth();
        var origin = target.getEntityPos().add(-2, 0.5, 0);
        var ball = new SnowballEntity(world, origin.x, origin.y, origin.z, stack);
        ball.setVelocity(1, 0, 0, SnowballItem.POWER, 0);
        if (!world.spawnEntity(ball)) throw new AssertionError("Snowball spawn failed");
        for (int tick = 0; tick < 4 && !ball.isRemoved(); tick++) ball.tick();
        float damage = initialHealth - target.getHealth();
        if (!ball.isRemoved() || Math.abs(damage - expectedDamage) > 1e-6
                || (burns ? target.getFireTicks() != 100 : target.getFireTicks() > 0)) {
            throw new AssertionError("Incorrect snowball hit: " + type + ", damage=" + damage
                    + " (expected " + expectedDamage + "), fire=" + target.getFireTicks());
        }
        target.discard();
    }
}
