package ru.purpir.client.screen;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.*;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.entity.ModEntities;
import ru.purpir.event.SolarArmor;
import ru.purpir.event.SolarAvatar;
import ru.purpir.item.ModItems;
import ru.purpir.solar.ArmorSet;
import ru.purpir.solar.ArmorFeedback;
import ru.purpir.solar.SolarPointBank;

import static ru.purpir.solar.ArmorSet.*;

// Run with gradlew -I tools/solar_armor/test.gradle runClient in the disposable armor profile.
public class ArmorTest implements FabricClientGameTest {
    private ServerPlayerEntity player;
    private ServerWorld world;
    private final EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("ARMOR PASS " + name);
    }

    private ItemStack infuse(Item item) {
        return SolarInfusionSystem.infuseSword(new ItemStack(item), new ItemStack(ModItems.SOLAR_CRYSTAL));
    }

    private void equip(ArmorSet set, int count) {
        for (int i = 0; i < 4; i++) player.equipStack(slots[i], i < count ? infuse(set.pieces.get(i)) : ItemStack.EMPTY);
    }

    private ZombieEntity zombie() {
        var mob = EntityType.ZOMBIE.create(world, SpawnReason.TRIGGERED);
        mob.setAiDisabled(true);
        mob.setPosition(player.getX()+2, player.getY(), player.getZ());
        mob.setSilent(true);
        world.spawnEntity(mob);
        return mob;
    }

    private void hit(ZombieEntity enemy, float amount) {
        player.timeUntilRegen = 0;
        player.damage(world, world.getDamageSources().mobAttack(enemy), amount);
    }

    private void combat() {
        for (var set : ArmorSet.values()) {
            for (int i = 0; i <= 4; i++) {
                equip(set, i);
                if (set.count(player) != i) throw new AssertionError(set + " " + i);
            }
            player.equipStack(slots[3], new ItemStack(set.pieces.get(3)));
            check(set.count(player) == 3, set + " counts only infused pieces");
        }
        check(infuse(Items.ELYTRA).isEmpty() && infuse(Items.TURTLE_HELMET).isEmpty(), "excluded gear");
        var anvil = new net.minecraft.screen.AnvilScreenHandler(1, player.getInventory());
        anvil.getSlot(0).setStack(new ItemStack(Items.DIAMOND_HELMET));
        anvil.getSlot(1).setStack(new ItemStack(ModItems.SOLAR_CRYSTAL));
        anvil.updateResult();
        check(SolarInfusionSystem.isInfused(anvil.getSlot(2).getStack()) && anvil.getLevelCost() == 5, "anvil infusion");
        var enemy = zombie();
        equip(GOLDEN, 2);
        SolarPointBank.reset(player);
        for (int i = 0; i < 3; i++) {
            enemy.timeUntilRegen = 0;
            player.attack(enemy);
        }
        check(SolarPointBank.getPoints(player) == 5, "third hit");
        SolarPointBank.addPoints(player, 20);
        check(SolarPointBank.getPoints(player) == 32, "gold 35%");
        check(SolarArmor.remaining(player, world.getTime()+1200,1200) == 1080, "gold cooldown");
        equip(GOLDEN, 4);
        SolarPointBank.addPoints(player, 100);
        check(SolarPointBank.trySpendPoints(player, 70) && SolarPointBank.getPoints(player) == 100, "zenith");
        equip(DIAMOND, 4);
        enemy.setHealth(20);
        player.setHealth(20);
        for (int i = 0; i < 3; i++) hit(enemy, 4);
        check(player.getHealth() == 20 && enemy.getHealth() < 5, "three shards");
        enemy.setHealth(20);
        equip(DIAMOND, 3);
        equip(DIAMOND, 4);
        hit(enemy, 6);
        check(player.getHealth() < 20 && enemy.getHealth() < 20, "reflect, no refill on swap");
        equip(COPPER, 4);
        var second = zombie();
        for (int i = 0; i < 5; i++) hit(enemy, 1);
        check(second.getHealth() <= 13, "chain lightning");
        equip(CHAINMAIL, 4);
        boolean healed = false;
        for (int i = 0; i < 300 && !healed; i++) {
            player.setHealth(10);
            hit(second, 1);
            healed = player.getHealth() == 14;
        }
        check(healed, "dodge heals four");
        check(player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.INVISIBILITY), "invisibility effect");
        check(!world.getEntitiesByType(ModEntities.SOLAR_DOUBLE,
            player.getBoundingBox().expand(5), e -> true).isEmpty(), "dodge, heal and decoy");
        equip(NETHERITE, 4);
        player.setHealth(20);
        player.damage(world, world.getDamageSources().lava(), 8);
        check(player.getHealth() == 20, "fire immunity");
        player.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        hit(second, 500);
        check(player.getHealth() == 2 && player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING), "rebirth before totem");
        player.clearStatusEffects();
        equip(IRON, 4);
        player.setHealth(6);
    }

    private void book(ClientGameTestContext context, String section, String id) {
        context.runOnClient(mc -> {
            try {
                var screen = new BestiaryScreen();
                mc.setScreen(screen);
                var field = BestiaryScreen.class.getDeclaredField("catalog");
                field.setAccessible(true);
                var catalog = (BestiaryCatalog) field.get(screen);
                var entry = catalog.chapters.get(section).stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
                var open = BestiaryScreen.class.getDeclaredMethod("open", String.class, BestiaryCatalog.Entry.class, boolean.class);
                open.setAccessible(true);
                open.invoke(screen, section, entry, false);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        context.waitTicks(4);
        System.out.println("ARMOR IMAGE " + context.takeScreenshot(id));
        context.runOnClient(mc -> mc.setScreen(null));
    }

    @Override public void runTest(ClientGameTestContext context) {
        context.runOnClient(mc -> {
            mc.getLanguageManager().setLanguage("ru_ru");
            mc.getLanguageManager().reload(mc.getResourceManager());
            mc.options.getGuiScale().setValue(2);
            mc.onResolutionChanged();
        });
        try (var game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(b -> {
                b.setSeed("583217"); b.setGenerateStructures(false); b.setDifficulty(Difficulty.NORMAL);
            }).create()) {
            var server = game.getServer();
            context.waitTicks(18);
            server.runOnServer(s -> {
                player = s.getPlayerManager().getPlayerList().getFirst();
                world = player.getEntityWorld();
                player.changeGameMode(GameMode.SURVIVAL);
                combat();
            });
            context.waitTicks(6);
            context.runOnClient(mc -> {
                check(mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY).activeUntil() > mc.world.getTime(), "bastion sync");
                mc.getToastManager().clear();
                mc.inGameHud.getChatHud().clear(false);
            });
            context.waitTicks(2);
            context.takeScreenshot("bastion");
            server.runOnServer(s -> {
                check(player.getAbsorptionAmount() == 12, "bastion");
                check(!SolarArmor.free(player) && SolarPointBank.getPoints(player) == 100, "removing gold retains points");
                equip(DIAMOND, 2);
                for (int i = 2; i < 4; i++) player.equipStack(slots[i], infuse(LEATHER.pieces.get(i)));
            });
            context.waitTicks(6);
            context.takeScreenshot("mixed");
            server.runOnServer(s -> {
                check(player.getAbsorptionAmount() == 0, "remove bastion");
                check(player.getArmor() == 14, "diamond without bonus, mixed set " + player.getArmor());
                check(player.getAttributeValue(EntityAttributes.MOVEMENT_SPEED) > .11, "leather +12%");
                equip(BRONZE, 4);
            });
            context.waitTicks(6);
            server.runOnServer(s -> {
                check(player.getArmor() == 20, "bronze without bonus");
                var enemy = zombie();
                SolarPointBank.reset(player);
                player.setHealth(10);
                enemy.damage(world, world.getDamageSources().playerAttack(player), 100);
                check(player.getHealth() == 12 && SolarPointBank.getPoints(player) == 3, "soul harvest");
                player.attack(zombie());
                check(world.getEntitiesByType(ModEntities.SOLAR_MINER, player.getBoundingBox().expand(5),
                    e -> e.getMaxHealth() == 20 && e.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) == 5).size() == 1, "summoned miner");
            });
            context.waitTicks(8);
            context.runOnClient(mc -> {
                mc.getToastManager().clear();
                mc.inGameHud.getChatHud().clear(false);
            });
            context.waitTicks(2);
            context.runOnClient(mc -> check(mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY).miners() == 1, "miner sync"));
            context.takeScreenshot("resonance");
            book(context, "solar", BRONZE.key);
            book(context, "solar", GOLDEN.key);
            book(context, "solar", NETHERITE.key);
            book(context, "solar", NETHERITE_TITANIUM.key);
            book(context, "creatures", "solar_miner");
            book(context, "creatures", "solar_double");
            context.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screen.Screen(net.minecraft.text.Text.empty()) {
                @Override public void render(net.minecraft.client.gui.DrawContext g, int x, int y, float tick) {
                    g.drawItemTooltip(textRenderer, mc.player.getEquippedStack(EquipmentSlot.CHEST), 210, 170);
                }
            }));
            context.waitTicks(4);
            context.takeScreenshot("tooltip");
            context.runOnClient(mc -> mc.setScreen(null));
            server.runOnServer(s -> {
                for (var mob : world.getEntitiesByClass(ZombieEntity.class, player.getBoundingBox().expand(20), e -> true)) mob.discard();
                player.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                player.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                equip(LEATHER, 4);
                SolarPointBank.reset(player);
            });
            context.runOnClient(mc -> {
                mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
                mc.player.setPitch(25);
                mc.player.setBodyYaw(mc.player.getYaw());
                mc.getToastManager().clear();
                mc.inGameHud.getChatHud().clear(false);
            });
            context.waitTicks(36);
            context.takeScreenshot("wings-folded");
            context.runOnClient(mc -> mc.player.setPitch(8));
            server.runOnServer(s -> {
                player.requestTeleport(player.getX(), player.getY() + 10, player.getZ());
            });
            context.waitTicks(8);
            context.runOnClient(mc -> mc.options.jumpKey.setPressed(true));
            context.waitTicks(5);
            server.runOnServer(s -> {
                check(player.getAttachedOrElse(SolarArmor.AIR_JUMP, false), "air jump");
                check(SolarPointBank.getPoints(player) == 0, "jump without points");
            });
            context.waitTicks(17);
            context.takeScreenshot("wings-open");
            context.runOnClient(ru.purpir.client.render.WingMotionTest::run);
            context.runOnClient(mc -> {
                check(mc.player.getAttachedOrElse(ArmorFeedback.AURA, 0) == 1, "wings extended");
                check(!mc.player.isOnGround() && mc.player.getVelocity().y >= -.11 && mc.player.getVelocity().y < 0, "glide");
                mc.options.jumpKey.setPressed(false);
            });
            context.waitTicks(34);
            context.runOnClient(mc -> {
                check(mc.player.getAttachedOrElse(ArmorFeedback.AURA, 0) == 0, "wings folded after landing");
                mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
            });
            server.runOnServer(s -> {
                player.setHealth(20);
                player.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                player.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                equip(NETHERITE, 1);
            });
            context.waitTicks(4);
            server.runOnServer(s -> {
                check(player.getArmor() == 3, "one netherite helmet");
                equip(NETHERITE, 2);
            });
            context.waitTicks(4);
            server.runOnServer(s -> {
                check(player.getArmor() == 14, "netherite +3 at 2/4");
                equip(NETHERITE, 4);
            });
            context.waitTicks(4);
            server.runOnServer(s -> {
                check(player.getArmor() == 23, "netherite +3 at 4/4");
                equip(NETHERITE_TITANIUM, 1);
            });
            context.waitTicks(4);
            server.runOnServer(s -> {
                check(Math.abs(player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) - 7*1.05) < .001, "alloy +5%");
                equip(NETHERITE_TITANIUM, 2);
            });
            context.waitTicks(4);
            server.runOnServer(s -> {
                check(Math.abs(player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) - 7*1.12) < .001, "alloy +12%");
                check(Math.abs(player.getAttributeValue(EntityAttributes.ATTACK_SPEED) - 1.6*1.10) < .001, "alloy +10% speed");
                equip(NETHERITE_TITANIUM, 3);
                player.equipStack(EquipmentSlot.FEET, new ItemStack(ModItems.NETHERITE_TITANIUM_BOOTS));
            });
            context.waitTicks(4);
            server.runOnServer(s -> {
                check(player.getArmor() == 30, "alloy at vanilla cap without full infusion");
                var enemy = zombie();
                player.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(100);
                player.setHealth(100);
                hit(enemy, 98);
                float normal = 100 - player.getHealth();
                player.setHealth(100);
                equip(NETHERITE_TITANIUM, 4);
                check(player.getArmor() == 34, "alloy +4 past the cap");
                hit(enemy, 98);
                float infused = 100 - player.getHealth();
                check(infused > 0 && infused < normal, "heavy hit damage " + normal + " -> " + infused);
                player.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(20);
                player.setHealth(20);
                enemy.discard();
            });
            context.waitTicks(6);
            server.runOnServer(s -> {
                var target = zombie();
                target.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(200);
                target.setHealth(200);
                for (int i = 0; i < 10; i++) {
                    if (i == 9) check(player.getAttachedOrElse(SolarAvatar.RAGE, 0) == 90, "nine hits");
                    target.timeUntilRegen = 0;
                    player.attack(target);
                }
                check(player.getAttachedOrElse(SolarAvatar.UNTIL, 0L) == world.getTime()+300, "15 second Avatar");
                check(player.getAttachedOrElse(SolarAvatar.READY, 0L) == world.getTime()+2100, "90 second cooldown after Avatar");
                check(Math.abs(player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE)-7*1.35)<.001, "avatar damage");
                check(Math.abs(player.getAttributeValue(EntityAttributes.ATTACK_SPEED)-2)<.001, "avatar speed");
                var witness = zombie();
                for (int i = 0; i < 3; i++) {
                    if (i == 2) check(witness.getHealth() == 20, "no early blast");
                    target.timeUntilRegen = 0;
                    player.attack(target);
                }
                check(witness.getHealth() < 20, "third hit blast");
            });
            context.runOnClient(mc -> {
                mc.getToastManager().clear();
                mc.inGameHud.getChatHud().clear(false);
                mc.player.setPitch(6);
            });
            context.waitTicks(6);
            context.takeScreenshot("avatar-view");
            context.waitTicks(6);
            server.runOnServer(s -> {
                check(!world.getEntitiesByClass(ZombieEntity.class, player.getBoundingBox().expand(4),
                    e -> e.hasStatusEffect(ru.purpir.effect.ModStatusEffects.SOLAR_BURN)).isEmpty(), "solar burn");
                for (var mob : world.getEntitiesByClass(ZombieEntity.class, player.getBoundingBox().expand(20), e -> true)) mob.discard();
            });
            context.runOnClient(mc -> {
                mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
                mc.player.setPitch(19);
                mc.getToastManager().clear();
                mc.inGameHud.getChatHud().clear(false);
            });
            context.waitTicks(12);
            context.takeScreenshot("avatar");
            context.runOnClient(mc -> {
                mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
                mc.player.setPitch(5);
            });
            context.waitTicks(42);
            context.takeScreenshot("sun");
            context.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            server.runOnServer(s -> equip(NETHERITE_TITANIUM, 3));
            context.waitTicks(4);
            server.runOnServer(s -> {
                check(!player.hasAttached(SolarAvatar.UNTIL) && player.getArmor() == 30, "avatar and armor removed");
                check(Math.abs(player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE)-7*1.12)<.001, "three pieces retain tier two");
                equip(NETHERITE_TITANIUM, 4);
                SolarArmor.hit(player, zombie());
                check(!player.hasAttached(SolarAvatar.RAGE), "swapping gear preserves cooldown");
            });
            context.waitTicks(6);
            context.takeScreenshot("recharge");
            server.runOnServer(s -> {
                for (var mob : world.getEntitiesByClass(ZombieEntity.class, player.getBoundingBox().expand(20), e -> true)) mob.discard();
                equip(BRONZE, 4);
                for (int i=0; i<4; i++) zombie().damage(world, world.getDamageSources().playerAttack(player), 100);
            });
            context.waitTicks(23);
            context.runOnClient(mc -> {
                check(mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY).souls() == 4, "soul sync");
                mc.player.setPitch(14);
            });
            context.waitTicks(2);
            context.takeScreenshot("souls");
            server.runOnServer(s -> {
                equip(COPPER, 4);
                var mob = zombie();
                for (int i=0; i<3; i++) hit(mob, 1);
            });
            context.waitTicks(22);
            context.runOnClient(mc -> check(mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY).charges() == 3, "charge sync"));
            context.takeScreenshot("storm");
            server.runOnServer(s -> {
                for (var mob : world.getEntitiesByClass(ZombieEntity.class, player.getBoundingBox().expand(20), e -> true)) mob.discard();
                var forward = net.minecraft.util.math.Vec3d.fromPolar(0, player.getYaw());
                var right = forward.rotateY((float)Math.PI / 2);
                for (int i = -1; i <= 1; i++) {
                    var mob = zombie();
                    mob.setPosition(player.getEntityPos().add(forward.multiply(3+i)).add(right.multiply(2*i)));
                    mob.setNoGravity(true);
                    mob.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                }
            });
            context.waitTicks(8);
            server.runOnServer(s -> {
                var enemies = world.getEntitiesByClass(ZombieEntity.class, player.getBoundingBox().expand(6), e -> e.isAlive());
                hit(enemies.getFirst(), 1);
                hit(enemies.getFirst(), 1);
                check(enemies.size() >= 3 && enemies.stream().filter(e -> e.getHealth() < 20).count() >= 3, "chain hits three enemies");
            });
            context.waitTicks(3);
            context.takeScreenshot("lightning");
            context.runOnClient(mc -> {
                var gauges = mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY);
                check(gauges.charges() == 0 && gauges.readyAt() > mc.world.getTime(), "discharge cooldown");
            });
            server.runOnServer(s -> {
                equip(DIAMOND, 4);
                player.setHealth(20);
            });
            context.waitTicks(18);
            context.runOnClient(mc -> check(mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY).readyAt() > mc.world.getTime(), "orbit timer sync"));
            context.takeScreenshot("shards");
            server.runOnServer(s -> equip(GOLDEN, 4));
            context.waitTicks(22);
            context.takeScreenshot("gold");
            server.runOnServer(s -> equip(GOLDEN, 0));
            context.waitTicks(5);
            context.runOnClient(mc -> check(!mc.player.hasAttached(ArmorFeedback.GAUGES), "gauges cleared"));

            server.runOnServer(s -> {
                player.setHealth(20);
                equip(DIAMOND, 4);
                s.getCommandManager().parseAndExecute(player.getCommandSource().withLevel(2), "caveborn clearcooldown");
                check(!player.hasAttached(SolarAvatar.READY), "command clears unequipped Avatar");
            });
            context.waitTicks(4);
            context.runOnClient(mc -> check(mc.player.getAttachedOrElse(SolarArmor.SHARDS, 0) == 3
                && !mc.player.hasAttached(ArmorFeedback.GAUGES), "command restores diamond shards and clears HUD timer"));
            for (var set : new ArmorSet[]{COPPER, CHAINMAIL, IRON, NETHERITE, NETHERITE_TITANIUM}) {
                server.runOnServer(s -> equip(set, 4));
                context.waitTicks(4);
                context.runOnClient(mc -> check(mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY)
                    .readyAt() == 0, "command clears " + set));
            }
            server.runOnServer(s -> {
                equip(GOLDEN, 4);
                SolarPointBank.addPoints(player, 100);
            });
            context.waitTicks(6);
            server.runOnServer(s -> check(SolarArmor.free(player) && SolarPointBank.trySpendPoints(player, 70)
                && SolarPointBank.getPoints(player) == 100, "command allows Zenith again"));
            context.waitTicks(160);
            server.runOnServer(s -> {
                check(!SolarArmor.free(player) && SolarPointBank.getPoints(player) == 100, "Zenith expires with full points");
                check(SolarPointBank.trySpendPoints(player, 70) && SolarPointBank.getPoints(player) == 30, "paid abilities after Zenith");
            });
            context.waitTicks(4);
            context.runOnClient(mc -> check(ru.purpir.client.SolarPointsClientState.getPoints() == 30, "points sync after Zenith"));
            server.runOnServer(s -> {
                SolarPointBank.addPoints(player, 100);
                check(!SolarArmor.free(player), "Zenith still cooling down");
                s.getCommandManager().parseAndExecute(player.getCommandSource().withLevel(2), "caveborn clearcooldown");
            });
            context.waitTicks(5);
            server.runOnServer(s -> {
                var before = player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY);
                check(SolarArmor.free(player) && before.readyAt() > world.getTime(), "command reactivates ready Zenith at cap");
                s.getCommandManager().parseAndExecute(player.getCommandSource().withLevel(2), "caveborn clearcooldown");
            });
            context.waitTicks(4);
            context.runOnClient(mc -> {
                var gauges = mc.player.getAttachedOrElse(ArmorFeedback.GAUGES, ArmorFeedback.Gauges.EMPTY);
                check(gauges.activeUntil() > mc.world.getTime() && gauges.readyAt() == 0, "command preserves active Zenith");
            });
        }
    }
}
