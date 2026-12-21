package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import ru.purpir.client.SolarPointsClientState;
import ru.purpir.enchantment.SolarInfusionSystem;
import ru.purpir.item.ModItems;

public class SolarPointsHud {
    private static final int WIDTH = 82;
    private static final int HEIGHT = 16;

    public static void register() {
        HudRenderCallback.EVENT.register((context, tickCounter) -> render(context));
    }

    private static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || !isHoldingSolarIndicatorItem()) {
            return;
        }

        draw(context, SolarPointsClientState.getPoints());
    }

    static HudPart.Box draw(DrawContext context, int points) {
        var client = MinecraftClient.getInstance();
        var box = HudPart.SOLAR.place(context, 2, context.getScaledWindowHeight() - HEIGHT - 2, WIDTH, HEIGHT);
        box.push(context);
        int x = 0, y = 0;
        int fillWidth = (WIDTH - 4) * points / 100;

        context.fill(x, y, x + WIDTH, y + HEIGHT, 0xaa08090d);
        context.fill(x + 1, y + 1, x + WIDTH - 1, y + HEIGHT - 1, 0xff1a1d25);
        context.fill(x + 2, y + 2, x + WIDTH - 2, y + HEIGHT - 2, 0xff30333b);
        context.fill(x + 2, y + 2, x + 2 + fillWidth, y + HEIGHT - 2, 0xfff4d45f);
        context.fill(x + 2, y + 2, x + 2 + fillWidth, y + 6, 0xfffff0a8);

        String text = points + "/100";
        int textX = x + (WIDTH - client.textRenderer.getWidth(text)) / 2;
        int textY = y + 4;
        context.drawText(client.textRenderer, text, textX + 1, textY + 1, 0xaa000000, false);
        context.drawText(client.textRenderer, text, textX, textY, 0xffffffff, false);
        context.getMatrices().popMatrix();
        return box;
    }

    static boolean isHoldingSolarIndicatorItem() {
        MinecraftClient client = MinecraftClient.getInstance();
        return ru.purpir.solar.ArmorSet.GOLDEN.count(client.player) > 0 || ru.purpir.solar.ArmorSet.BRONZE.count(client.player) >= 2 ||
            hasSolarIndicator(client.player.getStackInHand(Hand.MAIN_HAND)) ||
            hasSolarIndicator(client.player.getStackInHand(Hand.OFF_HAND));
    }

    private static boolean hasSolarIndicator(ItemStack stack) {
        return (stack.isOf(ModItems.VACUUMITE_SWORD) || stack.isOf(ModItems.BRONZE_AXE) || stack.isOf(ModItems.ZINC_KNIFE)) &&
            SolarInfusionSystem.isInfused(stack);
    }
}
