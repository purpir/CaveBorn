package ru.purpir.client;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import ru.purpir.solar.ArmorSet;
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
                var set = ArmorSet.of(stack);
                if (set != null) {
                    var player = MinecraftClient.getInstance().player;
                    int count = set.count(player);
                    int line = 2;
                    lines.add(line++, Text.literal("☀ ").append(Text.translatable(set.key))
                        .append(" [" + count + "/4]").formatted(Formatting.GOLD));
                    for (int level : new int[]{1, 2, 4}) {
                        boolean active = count >= level;
                        lines.add(line++, Text.literal((active ? " ✔" : " ✖") + " [" + level + "] ")
                            .append(Text.translatable(set.key + "." + level))
                            .formatted(active ? Formatting.GREEN : Formatting.GRAY));
                    }
                    for (int i = 0; i < 4; i++) {
                        boolean worn = set.worn(player, i);
                        lines.add(line++, Text.literal(worn ? " ◆ " : " ◇ ").append(set.pieces.get(i).getName())
                            .formatted(worn ? Formatting.AQUA : Formatting.DARK_GRAY));
                    }
                }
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
