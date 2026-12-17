package ru.purpir.client.screen.widget;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import ru.purpir.client.screen.BestiaryScreen;
import ru.purpir.item.ModItems;

public final class BestiaryButton extends ButtonWidget {
    private final ItemStack icon = ModItems.BESTIARY.getDefaultStack();

    public BestiaryButton(int size, PressAction onPress) {
        super(0, 0, size, size, ModItems.BESTIARY.getName(), onPress, DEFAULT_NARRATION_SUPPLIER);
        setTooltip(Tooltip.of(getMessage()));
    }

    @Override
    public void drawMessage(DrawContext context, TextRenderer textRenderer, int color) {
        context.drawItem(icon, getX() + (getWidth() - 16) / 2, getY() + (getHeight() - 16) / 2);
        BestiaryScreen.drawRewardDot(context, getRight() - 7, getY() + 2);
    }
}
