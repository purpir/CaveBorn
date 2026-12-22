package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.loot.context.LootWorldContext;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.entity.EnrichmentRecipe;
import ru.purpir.block.entity.EnrichmentTableBlockEntity;
import ru.purpir.item.ModItems;

import java.util.List;

public class EnrichmentTableTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    @GameTest
    public void zombieLoot(TestContext context) {
        checkLoot(context, EntityType.ZOMBIE, ModItems.ZOMBIE_PARTICLE, Items.ROTTEN_FLESH);
    }

    @GameTest
    public void skeletonLoot(TestContext context) {
        checkLoot(context, EntityType.SKELETON, ModItems.SKELETON_PARTICLE, Items.BONE);
    }

    private static void checkLoot(TestContext context, EntityType<?> type, Item particle, Item common) {
        var world = context.getWorld();
        var player = context.createMockPlayer(GameMode.SURVIVAL);
        var mob = type.create(world, SpawnReason.TRIGGERED);
        var loot = world.getServer().getReloadableRegistries().getLootTable(type.getLootTableKey().orElseThrow());
        var builder = new LootWorldContext.Builder(world)
            .add(LootContextParameters.THIS_ENTITY, mob)
            .add(LootContextParameters.ORIGIN, mob.getEntityPos())
            .add(LootContextParameters.DAMAGE_SOURCE, world.getDamageSources().playerAttack(player));
        var uncredited = builder.build(LootContextTypes.ENTITY);
        var random = Random.create(747);
        for (int i = 0; i < 1000; i++) {
            for (var drop : loot.generateLoot(uncredited, random)) {
                check(!drop.isOf(particle), "Particle without player credit");
            }
        }
        var credited = builder.add(LootContextParameters.LAST_DAMAGE_PLAYER, player)
            .add(LootContextParameters.ATTACKING_ENTITY, player).build(LootContextTypes.ENTITY);
        var looting = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.LOOTING);
        for (int level = 0; level <= 3; level++) {
            var sword = new ItemStack(ModItems.NETHERITE_TITANIUM_SWORD);
            if (level > 0) sword.addEnchantment(looting, level);
            player.setStackInHand(Hand.MAIN_HAND, sword);
            int particles = 0;
            int commonDrops = 0;
            for (int i = 0; i < 10_000; i++) {
                for (var drop : loot.generateLoot(credited, random)) {
                    if (drop.isOf(particle)) particles += drop.getCount();
                    if (drop.isOf(common)) commonDrops += drop.getCount();
                }
            }
            int expected = 100 * (level + 1);
            check(Math.abs(particles - expected) < 60 && commonDrops > 0,
                "Unexpected drops for " + type + " with Looting " + level + ": " + particles);
        }
        context.complete();
    }

    @GameTest
    public void spawnEggHints(TestContext context) {
        var inventory = new SimpleInventory(EnrichmentRecipe.SIZE);
        check(EnrichmentRecipe.preview(inventory, 0) == null, "Empty table selected a recipe");
        inventory.setStack(0, new ItemStack(Items.STONE));
        check(EnrichmentRecipe.preview(inventory, 0) == null, "Unknown item selected a recipe");
        inventory.setStack(0, new ItemStack(ModItems.ENRICHED_EGG_SHELL));
        check(EnrichmentRecipe.preview(inventory, 0).output() == Items.ZOMBIE_SPAWN_EGG, "Zombie preview");
        check(EnrichmentRecipe.preview(inventory, 1).output() == Items.SKELETON_SPAWN_EGG, "Skeleton preview");
        inventory.setStack(4, new ItemStack(ModItems.SKELETON_PARTICLE));
        check(EnrichmentRecipe.preview(inventory, 0).output() == Items.SKELETON_SPAWN_EGG, "Particle selects recipe");
        check(!EnrichmentRecipe.accepts(inventory, 1, new ItemStack(ModItems.ZOMBIE_ELEMENT)), "Mixed elements");
        inventory.setStack(4, ItemStack.EMPTY);
        inventory.setStack(1, new ItemStack(ModItems.ZOMBIE_ELEMENT));
        check(EnrichmentRecipe.preview(inventory, 1).output() == Items.ZOMBIE_SPAWN_EGG, "Element selects recipe");
        check(!EnrichmentRecipe.accepts(inventory, 2, new ItemStack(ModItems.SKELETON_PARTICLE)), "Mixed particles");
        check(EnrichmentRecipe.find(inventory) == null, "Incomplete recipe must not start");
        context.complete();
    }

    private static CraftingRecipeInput elementGrid(Item particle, Item drop, Item dye, Item corner, Item center) {
        return CraftingRecipeInput.create(3, 3, List.of(
            corner, particle, corner,
            drop, center, ModItems.ENRICHED_CRYSTAL_DUST,
            corner, dye, corner
        ).stream().map(ItemStack::new).toList());
    }

    private static ItemStack craftElement(TestContext context, Item particle, Item drop, Item dye, Item expected) {
        var world = context.getWorld();
        var shard = Items.AMETHYST_SHARD;
        var sand = Items.SOUL_SAND;
        var coreParts = CraftingRecipeInput.create(3, 3, List.of(
            shard, sand, shard,
            sand, Items.GHAST_TEAR, sand,
            shard, sand, shard
        ).stream().map(ItemStack::new).toList());
        var coreRecipe = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, coreParts, world).orElseThrow();
        var core = coreRecipe.value().craft(coreParts, world.getRegistryManager());
        check(core.isOf(ModItems.SOUL_CORE) && core.getCount() == 1, "Expected one soul core");

        var ingot = ModItems.TITANIUM_INGOT;
        var withoutCore = elementGrid(particle, drop, dye, ingot, Items.AIR);
        check(world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, withoutCore, world).isEmpty(),
            "Crafted without a soul core: " + expected);
        var withoutTitanium = elementGrid(particle, drop, dye, Items.AIR, core.getItem());
        check(world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, withoutTitanium, world).isEmpty(),
            "Crafted without titanium: " + expected);
        var parts = elementGrid(particle, drop, dye, ingot, core.getItem());
        var recipe = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, parts, world).orElseThrow();
        var element = recipe.value().craft(parts, world.getRegistryManager());
        check(element.isOf(expected) && element.getCount() == 1, "Expected one " + expected);
        return element;
    }

    @GameTest
    public void skeletonEgg(TestContext context) {
        var world = context.getWorld();
        var element = craftElement(context, ModItems.SKELETON_PARTICLE, Items.BONE, Items.WHITE_DYE, ModItems.SKELETON_ELEMENT);

        var pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        var state = ModBlocks.ENRICHMENT_TABLE.getDefaultState();
        world.setBlockState(pos, state);
        var table = (EnrichmentTableBlockEntity) world.getBlockEntity(pos);
        for (int i = 2; i < 5; i++) {
            var particle = new ItemStack(ModItems.SKELETON_PARTICLE);
            check(table.isValid(i, particle), "Skeleton particle before base");
            table.setStack(i, particle);
        }
        table.setStack(0, new ItemStack(ModItems.ENRICHED_EGG_SHELL));
        check(table.isValid(1, element), "Skeleton element in top slot");
        table.setStack(1, element);
        for (int i = 0; i < 1799; i++) EnrichmentTableBlockEntity.tick(world, pos, state, table);
        check(table.displayStack().isOf(ModItems.ENRICHED_EGG_SHELL), "Skeleton cycle ended early");
        EnrichmentTableBlockEntity.tick(world, pos, state, table);
        var egg = table.getStack(0);
        check(egg.isOf(Items.SKELETON_SPAWN_EGG) && egg.getCount() == 1, "Vanilla skeleton spawn egg");
        check(table.canExtract(0, egg, Direction.DOWN) && table.displayStack().isEmpty(), "Finished skeleton egg");
        for (int i = 1; i < 5; i++) check(table.getStack(i).isEmpty(), "Leftover skeleton ingredient " + i);
        context.complete();
    }

    @GameTest
    public void enrichShell(TestContext context) {
        var world = context.getWorld();
        var input = CraftingRecipeInput.create(3, 3, List.of(
            Items.GOLD_INGOT, ModItems.ENRICHED_CRYSTAL_DUST, Items.GOLD_INGOT,
            Items.AIR, Items.CRAFTING_TABLE, Items.AIR,
            Items.OBSIDIAN, Items.OBSIDIAN, Items.OBSIDIAN
        ).stream().map(ItemStack::new).toList());
        var recipe = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, input, world).orElseThrow();
        check(recipe.value().craft(input, world.getRegistryManager()).isOf(ModBlocks.ENRICHMENT_TABLE.asItem()), "Table recipe");

        var pos = context.getAbsolutePos(new BlockPos(1, 1, 1));
        var state = ModBlocks.ENRICHMENT_TABLE.getDefaultState();
        world.setBlockState(pos, state);
        var table = (EnrichmentTableBlockEntity) world.getBlockEntity(pos);
        check(!table.isValid(2, new ItemStack(Items.GLOWSTONE)), "Glowstone blocks must be rejected");
        var ingredients = List.of(ModItems.EGG_SHELL, ModItems.ENRICHED_CRYSTAL_DUST, Items.GLOWSTONE_DUST, Items.SUGAR, Items.REDSTONE);
        for (int i = 0; i < ingredients.size(); i++) {
            var stack = new ItemStack(ingredients.get(i));
            check(table.isValid(i, stack) && table.getMaxCount(stack) == 1, "Slot " + i);
            table.setStack(i, stack);
        }
        check(EnrichmentRecipe.preview(table, 0).inputs().equals(ingredients), "Wrong ingredient hints");
        for (int i = 0; i < 50; i++) EnrichmentTableBlockEntity.tick(world, pos, state, table);
        check(table.displayStack().isOf(ModItems.EGG_SHELL), "Active table must show the input");
        var sugar = table.removeStack(3, 1);
        EnrichmentTableBlockEntity.tick(world, pos, state, table);
        check(table.displayStack().isEmpty(), "Interrupted table must stop rendering");
        table.setStack(3, sugar);
        for (int i = 0; i < 900; i++) EnrichmentTableBlockEntity.tick(world, pos, state, table);

        var data = table.createNbtWithIdentifyingData(world.getRegistryManager());
        var restored = (EnrichmentTableBlockEntity) BlockEntity.createFromNbt(pos, state, data, world.getRegistryManager());
        check(restored.displayStack().isOf(ModItems.EGG_SHELL), "Reloaded table must resume rendering");
        for (int i = 0; i < 899; i++) EnrichmentTableBlockEntity.tick(world, pos, state, restored);
        for (int i = 0; i < ingredients.size(); i++) {
            check(restored.getStack(i).isOf(ingredients.get(i)), "Ingredient consumed early in slot " + i);
        }
        EnrichmentTableBlockEntity.tick(world, pos, state, restored);
        var shell = restored.getStack(0);
        check(restored.displayStack().isEmpty(), "Finished table must stop rendering");
        check(shell.isOf(ModItems.ENRICHED_EGG_SHELL) && !shell.hasGlint() && shell.getCount() == 1, "Animated shell without enchantment glint");
        check(restored.canExtract(0, shell, Direction.DOWN), "Finished shell should be extractable");
        for (int i = 1; i < ingredients.size(); i++) check(restored.getStack(i).isEmpty(), "Unused ingredient " + i);

        var element = craftElement(context, ModItems.ZOMBIE_PARTICLE, Items.ROTTEN_FLESH, Items.BLUE_DYE, ModItems.ZOMBIE_ELEMENT);
        check(restored.isValid(1, element), "Element in top slot");
        restored.setStack(1, element);
        check(!restored.canExtract(0, shell, Direction.DOWN), "Hopper extracted a recipe input");
        for (int i = 2; i < 5; i++) {
            var particle = new ItemStack(ModItems.ZOMBIE_PARTICLE);
            check(restored.isValid(i, particle), "Particle slot " + i);
            restored.setStack(i, particle);
        }
        for (int i = 0; i < 1799; i++) EnrichmentTableBlockEntity.tick(world, pos, state, restored);
        check(restored.displayStack().isOf(ModItems.ENRICHED_EGG_SHELL), "Second cycle must run in full");
        EnrichmentTableBlockEntity.tick(world, pos, state, restored);
        var egg = restored.getStack(0);
        check(egg.isOf(Items.ZOMBIE_SPAWN_EGG) && egg.getCount() == 1, "Vanilla zombie spawn egg");
        check(restored.canExtract(0, egg, Direction.DOWN) && restored.displayStack().isEmpty(), "Finished egg");
        for (int i = 1; i < 5; i++) check(restored.getStack(i).isEmpty(), "Leftover zombie ingredient " + i);
        context.complete();
    }
}
