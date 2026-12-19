package ru.purpir.client.screen;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import ru.purpir.client.render.ChalkRenderer;
import ru.purpir.item.MinersChalkItem;
import ru.purpir.item.ModItems;

public final class ChalkScreen extends Screen {
    private final Hand hand;
    private final int selected;

    private ChalkScreen(Hand hand, int selected) {
        super(Text.translatable("screen.caveborn.chalk"));
        this.hand = hand;
        this.selected = selected;
    }

    public static void register() {
        UseItemCallback.EVENT.register(ChalkScreen::open);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> open(player, world, hand));
    }

    private static ActionResult open(PlayerEntity player, World world, Hand hand) {
        var stack = player.getStackInHand(hand);
        if (!world.isClient() || player.isSpectator() || !player.isSneaking() || !stack.isOf(ModItems.MINERS_CHALK)) {
            return ActionResult.PASS;
        }
        MinecraftClient.getInstance().setScreen(new ChalkScreen(hand, stack.getOrDefault(MinersChalkItem.SYMBOL, 0)));
        return ActionResult.FAIL; // Local selection only. Don't send a block interaction.
    }

    @Override public boolean shouldPause() { return false; }

    private static double angle(int i) {
        return 2 * Math.PI * (i < 8 ? i / 8.0 : (i - 8) / 17.0);
    }

    private int x(int i) { return width / 2 + (int) Math.round(Math.sin(angle(i)) * (i < 8 ? 44 : 84)); }
    private int y(int i) { return height / 2 - (int) Math.round(Math.cos(angle(i)) * (i < 8 ? 44 : 84)); }

    private int hovered(double mx, double my) {
        for (int i = 0; i < MinersChalkItem.SYMBOLS; i++) {
            if (Math.abs(mx - x(i)) <= 11 && Math.abs(my - y(i)) <= 11) return i;
        }
        return -1;
    }

    @Override public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        int hover = hovered(mouseX, mouseY);
        int cx = width / 2, cy = height / 2;
        g.drawCenteredTextWithShadow(textRenderer, title, cx, cy - 114, 0xFFFFE6B0);
        for (int i = 0; i < MinersChalkItem.SYMBOLS; i++) {
            int x = x(i), y = y(i);
            int edge = i == hover ? 0xFFFFCA66 : i == selected ? 0xFF75E2CB : 0xFF6C7376;
            g.fill(x - 11, y - 11, x + 11, y + 11, edge);
            g.fill(x - 10, y - 10, x + 10, y + 10, i == hover ? 0xFF73512C : 0xFF202730);
            icon(g, i, x, y, 20, 0xFFFFFFFF);
        }
        int preview = hover == -1 ? selected : hover;
        g.fill(cx - 18, cy - 18, cx + 18, cy + 18, 0xDB37434C);
        icon(g, preview, cx, cy, 32, 0xFF000000 | MinersChalkItem.color(client.player.getStackInHand(hand)));
        g.drawCenteredTextWithShadow(textRenderer, Text.translatable("screen.caveborn.chalk." + preview),
            cx, cy + 105, 0xFFFFFFFF);
    }

    private static void icon(DrawContext g, int i, int x, int y, int size, int tint) {
        g.drawTexture(RenderPipelines.GUI_TEXTURED, ChalkRenderer.ATLAS, x - size / 2, y - size / 2,
            i % 8 * 32, i / 8 * 32, size, size, 32, 32, 256, 128, tint);
    }

    @Override public boolean mouseClicked(Click click, boolean twice) {
        int choice = hovered(click.x(), click.y());
        if (choice < 0 || click.button() > 1) return super.mouseClicked(click, twice);
        ClientPlayNetworking.send(new MinersChalkItem.Select(hand == Hand.OFF_HAND, choice));
        close();
        return true;
    }
}
