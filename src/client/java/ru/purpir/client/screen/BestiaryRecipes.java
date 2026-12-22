package ru.purpir.client.screen;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.display.*;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.context.ContextParameterMap;
import ru.purpir.Caveborn;
import ru.purpir.block.CookingPotBlock;
import ru.purpir.item.ModItems;
import ru.purpir.block.MapleBlocks;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.entity.CrusherBlockEntity.CrushingRecipe;
import ru.purpir.block.entity.EnrichmentRecipe;
import ru.purpir.city.CityGear;

import java.util.*;

/** Built when the book opens, from this server's recipes, independent of recipe unlocks. */
final class BestiaryRecipes {
    record Page(ItemStack station, Text label, int columns, List<List<ItemStack>> inputs, ItemStack result, Text note) {
        ItemStack sample() {
            return inputs.stream().flatMap(Collection::stream).filter(s -> !s.isEmpty()).findFirst().orElse(station);
        }
    }

    private final Map<Item, List<Page>> results = new LinkedHashMap<>();
    private final Map<Item, List<Page>> uses = new HashMap<>();
    final Set<Item> outputs = new LinkedHashSet<>();

    BestiaryRecipes(ClientWorld world) {
        var parameters = SlotDisplayContexts.createParameters(world);
        var entries = world.getRecipeManager().getSynchronizedRecipes().recipes();
        entries.stream().sorted(Comparator.comparing(e -> e.id().getValue())).forEach(entry -> {
            boolean mod = Caveborn.MOD_ID.equals(entry.id().getValue().getNamespace());
            for (var display : entry.value().getDisplays()) {
                if (display.isEnabled(world.getEnabledFeatures())) read(display, parameters, mod);
            }
        });
        addStripping(MapleBlocks.LOG.asItem(), MapleBlocks.STRIPPED_LOG.asItem());
        addStripping(MapleBlocks.WOOD.asItem(), MapleBlocks.STRIPPED_WOOD.asItem());
        addMapleRecipes();
        for (var plan : ru.purpir.engineering.Engineering.PLANS) {
            var station = new ItemStack(ModBlocks.ENGINEERING_BENCH);
            var inputs = plan.parts().stream().map(part -> List.of(part.stack())).toList();
            var page = new Page(station,station.getName(),3,inputs,new ItemStack(plan.result()),
                Text.translatable("engineering.caveborn.hint"));
            add(page,true);
            uses.computeIfAbsent(station.getItem(),key -> new ArrayList<>()).add(page);
        }
        add(new Page(ItemStack.EMPTY, Text.translatable("bestiary.caveborn.catching_fireflies"), 1,
            List.of(List.of(new ItemStack(ModItems.JAR))), new ItemStack(ModItems.FIREFLY_JAR),
            Text.translatable("bestiary.caveborn.catching_fireflies_hint")), true);
        for (var recipe : EnrichmentRecipe.ALL) {
            var station = new ItemStack(ModBlocks.ENRICHMENT_TABLE);
            var inputs = recipe.inputs().stream().map(item -> List.of(new ItemStack(item))).toList();
            var page = new Page(station, station.getName(), 3, List.of(
                List.of(), inputs.get(1), List.of(),
                inputs.get(4), inputs.get(0), inputs.get(2),
                List.of(), inputs.get(3), List.of()),
                new ItemStack(recipe.output()), Text.translatable("bestiary.caveborn.enrichment_hint", EnrichmentRecipe.TICKS / 20));
            add(page, true);
            uses.computeIfAbsent(station.getItem(), key -> new ArrayList<>()).add(page);
        }
        for (var recipe : CrushingRecipe.ALL) {
            var station = new ItemStack(ModBlocks.CRUSHER);
            add(new Page(station, station.getName(), 1, List.of(List.of(new ItemStack(recipe.input()))),
                new ItemStack(recipe.output()), Text.translatable("bestiary.caveborn.yield",
                    recipe.minCount(), recipe.maxCount(), recipe.time() / 20)), true);
        }
        CityGear.FOUNDRY_RECIPES.forEach((input, output) ->
            add(new Page(ItemStack.EMPTY, Text.translatable("bestiary.caveborn.foundry"), 1,
                List.of(List.of(new ItemStack(input))), new ItemStack(output, CityGear.FOUNDRY_YIELD),
                Text.translatable("bestiary.caveborn.foundry_hint")), true));
        var crystal = new ItemStack(ModItems.SOLAR_CRYSTAL);
        for (var set : ru.purpir.solar.ArmorSet.values()) {
            for (var piece : set.pieces) {
                var base = new ItemStack(piece);
                var result = ru.purpir.enchantment.SolarInfusionSystem.infuseSword(base, crystal);
                add(new Page(new ItemStack(Items.ANVIL), Text.translatable("bestiary.caveborn.infusion_cost"), 2,
                    List.of(List.of(base), List.of(crystal)), result, Text.translatable(set.key)), true);
            }
        }
        results.values().forEach(pages -> pages.sort(Comparator.comparingInt(BestiaryRecipes::order)));
    }

    private void addMapleRecipes() {
        var tap = new Page(new ItemStack(ModItems.ZINC_KNIFE), Text.translatable("bestiary.caveborn.tapping"), 2,
            List.of(List.of(new ItemStack(MapleBlocks.LOG)), List.of(new ItemStack(Items.GLASS_BOTTLE))),
            new ItemStack(ModItems.MAPLE_SAP), Text.translatable("bestiary.caveborn.tapping_hint"));
        add(tap, true);
        uses.computeIfAbsent(ModItems.ZINC_KNIFE, key -> new ArrayList<>()).add(tap);

        var pot = new ItemStack(ModBlocks.COOKING_POT);
        var simmer = new Page(pot, pot.getName(), 2,
            List.of(List.of(new ItemStack(ModItems.MAPLE_SAP, CookingPotBlock.BOTTLES)),
                List.of(new ItemStack(Items.SUGAR, CookingPotBlock.SUGAR))),
            new ItemStack(ModItems.MAPLE_SYRUP, CookingPotBlock.BOTTLES),
            Text.translatable("bestiary.caveborn.simmer_hint", CookingPotBlock.COOK_SECONDS));
        add(simmer, true);
        uses.computeIfAbsent(pot.getItem(), key -> new ArrayList<>()).add(simmer);
    }

    private void addStripping(Item input, Item output) {
        add(new Page(new ItemStack(Items.IRON_AXE), Text.translatable("bestiary.caveborn.stripping"), 1,
            List.of(List.of(new ItemStack(input))), new ItemStack(output),
            Text.translatable("bestiary.caveborn.stripping_hint")), true);
    }

    private static int order(Page page) {
        if (page.station.isOf(Items.CRAFTING_TABLE)) return page.result.getCount() > 1 ? 0 : 1;
        if (page.station.isOf(Items.FURNACE) || page.station.isOf(Items.BLAST_FURNACE)) {
            int order = page.station.isOf(Items.FURNACE) ? 2 : 4;
            return Registries.ITEM.getId(page.sample().getItem()).getPath().startsWith("raw_") ? order : order + 1;
        }
        return 6;
    }

    private void read(RecipeDisplay display, ContextParameterMap parameters, boolean mod) {
        List<SlotDisplay> slots;
        int columns;
        Text note = Text.empty();
        switch (display) {
            case ShapedCraftingRecipeDisplay shaped -> {
                columns = shaped.width();
                slots = shaped.ingredients();
            }
            case ShapelessCraftingRecipeDisplay free -> {
                columns = 3;
                slots = free.ingredients();
                note = Text.translatable("bestiary.caveborn.shapeless");
            }
            case FurnaceRecipeDisplay furnace -> {
                columns = 1;
                slots = List.of(furnace.ingredient());
                note = Text.translatable("bestiary.caveborn.duration", furnace.duration() / 20f, furnace.experience());
            }
            case StonecutterRecipeDisplay stone -> {
                columns = 1;
                slots = List.of(stone.input());
            }
            case SmithingRecipeDisplay smithing -> {
                columns = 3;
                slots = List.of(smithing.template(), smithing.base(), smithing.addition());
            }
            default -> { return; }
        }
        var result = display.result().getFirst(parameters);
        if (result.isEmpty()) return;
        var station = display.craftingStation().getFirst(parameters);
        var inputs = slots.stream().map(slot -> slot.getStacks(parameters)).toList();
        // Show the two-row pot pattern with its iron base along the bottom of the grid.
        if (result.isOf(ModBlocks.COOKING_POT.asItem()) && columns == 3 && inputs.size() == 6) {
            inputs = new ArrayList<>(inputs);
            inputs.addAll(0, Collections.nCopies(3, List.of()));
        }
        add(new Page(station, station.getName(), columns, inputs, result, note), mod);
    }

    private void add(Page page, boolean mod) {
        Item item = page.result.getItem();
        results.computeIfAbsent(item, key -> new ArrayList<>()).add(page);
        if (!mod) return;
        outputs.add(item);
        page.inputs.stream().flatMap(Collection::stream).map(ItemStack::getItem).distinct()
            .filter(input -> input != Items.AIR)
            .forEach(input -> uses.computeIfAbsent(input, key -> new ArrayList<>()).add(page));
    }

    List<Page> pages(Item item, boolean usages) {
        return (usages ? uses : results).getOrDefault(item, List.of());
    }
}
