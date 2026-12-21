package ru.purpir.client.screen;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import ru.purpir.block.entity.EnrichmentRecipe;
import ru.purpir.screen.EnrichmentScreenHandler;

import java.util.List;

import static ru.purpir.client.render.EnrichmentTableRenderer.slotColor;

public class EnrichmentScreen extends HandledScreen<EnrichmentScreenHandler> {
    private EnrichmentRecipe selectedRecipe;
    private List<ItemStack> hints = List.of();

    public EnrichmentScreen(EnrichmentScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        backgroundHeight = 224;
        playerInventoryTitleY = 130;
    }

    @Override
    protected void drawBackground(DrawContext g, float delta, int mouseX, int mouseY) {
        g.fill(x, y, x + backgroundWidth, y + backgroundHeight, 0xff110f1c);
        g.fill(x + 1, y + 1, x + 175, y + 223, 0xffbb8750);
        g.fillGradient(x + 2, y + 2, x + 174, y + 222, 0xff28314e, 0xff15192c);
        g.fillGradient(x + 5, y + 17, x + 171, y + 126, 0xff0d1528, 0xff19253c);
        int cx = x + 88, cy = y + 65;
        double time = Util.getMeasuringTimeMs() / 1000.0;
        boolean done = handler.finished();
        boolean active = handler.elapsed() > 0 && !done;
        var recipe = active ? null : handler.preview((long) (time / 2));
        if (recipe != selectedRecipe) {
            selectedRecipe = recipe;
            hints = recipe == null ? List.of() : recipe.inputs().stream().map(ItemStack::new).toList();
        }

        // Thin etched orbit connecting the four sockets.
        for (int i = 0; i < 96; i++) {
            double angle = i * Math.PI / 48;
            int px = cx + (int) Math.round(46 * Math.cos(angle));
            int py = cy + (int) Math.round(36 * Math.sin(angle));
            int r = i % 12 == 0 ? 1 : 0;
            g.fill(px - r, py - r, px + r + 1, py + r + 1, r > 0 ? 0xffb68d5d : 0xff405173);
        }
        for (int i = 1; i < EnrichmentRecipe.SIZE; i++) {
            var slot = handler.getSlot(i);
            beam(g, cx, cy, slot.x - 80, slot.y - 57, slotColor(i), time, active);
        }
        if (active || done) {
            for (int i = 0; i < 8; i++) {
                double angle = time * 1.4 + i * Math.PI / 4;
                int px = cx + (int) Math.round(17 * Math.cos(angle));
                int py = cy + (int) Math.round(17 * Math.sin(angle));
                g.fill(px - 1, py - 1, px + 1, py + 1, i % 2 == 0 ? 0xffffdf93 : 0xff75fffe);
            }
        }
        for (var slot : handler.slots) {
            int sx = x + slot.x, sy = y + slot.y;
            if (slot.id < EnrichmentRecipe.SIZE) {
                int border = slot.id == 0 ? 4 : 2;
                g.fill(sx - border, sy - border, sx + 16 + border, sy + 16 + border, slotColor(slot.id));
            }
            g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xff0a0f1f);
            g.fillGradient(sx, sy, sx + 16, sy + 16, 0xff29344b, 0xff43506a);
            if (slot.id > 0 && slot.id < hints.size() && !slot.hasStack()) {
                g.drawItem(hints.get(slot.id), sx, sy);
                g.fill(sx, sy, sx + 16, sy + 16, 0xb61d263f);
            }
        }
    }

    private static void beam(DrawContext g, int cx, int cy, int dx, int dy, int color, double time, boolean active) {
        int length = Math.abs(dx + dy);
        int ux = Integer.signum(dx), uy = Integer.signum(dy);
        int rgb = color & 0xffffff;
        for (int d = 12; d <= length - 10; d++) {
            int px = cx + ux * d, py = cy + uy * d;
            if (!active) {
                g.fill(px, py, px + 1, py + 1, 0xff526182);
                continue;
            }
            double pulse = (1 + Math.cos(d * 0.39 + time * 7)) / 2;
            int glow = (int) (34 + pulse * 48);
            int w = 3 + (int) (pulse * 2);
            g.fill(px - w * Math.abs(uy), py - w * Math.abs(ux),
                px + w * Math.abs(uy) + 1, py + w * Math.abs(ux) + 1, glow << 24 | rgb);
            g.fill(px - Math.abs(uy), py - Math.abs(ux), px + Math.abs(uy) + 1, py + Math.abs(ux) + 1, color);
            g.fill(px, py, px + 1, py + 1, 0xffffffff);
            if (pulse > 0.99) g.fill(px - 1, py - 1, px + 2, py + 2, 0xffffffff);
        }
    }

    @Override
    protected void drawForeground(DrawContext g, int mouseX, int mouseY) {
        g.drawCenteredTextWithShadow(textRenderer, title, 88, 6, 0xffffdf9b);
        int percent = handler.finished() ? 100 : handler.elapsed() * 100 / EnrichmentRecipe.TICKS;
        Text status = !handler.getSlot(0).hasStack()
            ? Text.translatable("gui.caveborn.enrichment_table.insert")
            : Text.literal(percent + "%");
        g.drawCenteredTextWithShadow(textRenderer, status, 88, 115, 0xff8afff5);
        g.drawText(textRenderer, playerInventoryTitle, playerInventoryTitleX, playerInventoryTitleY, 0xffd5deef, false);
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        drawMouseoverTooltip(g, mouseX, mouseY);
        if (focusedSlot != null && focusedSlot.id > 0 && !focusedSlot.hasStack()
                && focusedSlot.id < hints.size() && handler.getCursorStack().isEmpty()) {
            g.drawTooltip(textRenderer, hints.get(focusedSlot.id).getName(), mouseX, mouseY);
        }
    }
}
