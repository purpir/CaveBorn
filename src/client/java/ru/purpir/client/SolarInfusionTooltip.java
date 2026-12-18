package ru.purpir.client;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import ru.purpir.enchantment.SolarAwakening;
import ru.purpir.enchantment.SolarInfusionSystem;

public class SolarInfusionTooltip {
    
    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (SolarInfusionSystem.isInfused(stack)) {
                lines.add(1, Text.translatable("tooltip.caveborn.solar_infused")
                    .formatted(Formatting.GOLD, Formatting.ITALIC));
                if (stack.isOf(Items.CLOCK)) {
                    lines.add(2, Text.translatable("tooltip.caveborn.time_stop").formatted(Formatting.AQUA));
                }
                int rank = SolarAwakening.rank(stack);
                if (rank > 0) {
                    lines.add(2, Text.translatable("tooltip.caveborn.solar_awakening", SolarAwakening.numeral(rank))
                        .formatted(rank == 1 ? Formatting.YELLOW : rank == 2 ? Formatting.AQUA : Formatting.LIGHT_PURPLE));
                }
            }
        });
    }
}
