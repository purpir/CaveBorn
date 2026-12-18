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
import ru.purpir.block.MapleBlocks;
import ru.purpir.block.ModBlocks;
import ru.purpir.block.entity.CrusherBlockEntity.CrushingRecipe;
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
        results.values().forEach(pages -> pages.sort(Comparator.comparingInt(BestiaryRecipes::order)));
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
        add(new Page(station, station.getName(), columns,
            slots.stream().map(slot -> slot.getStacks(parameters)).toList(), result, note), mod);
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
