package ru.purpir.client.screen;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import ru.purpir.client.render.HudPart;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

public final class HudEditorScreen extends Screen {
    private static final Identifier BACKGROUND = Identifier.of("caveborn", "textures/gui/hud_background.png");
    private static final int GRID = 8;
    private static final int HELP_WIDTH = 278, HELP_HEIGHT = 75;
    private static final Text WHEEL = Text.translatable("screen.caveborn.interface.wheel");
    private static final Text SIZE = Text.translatable("screen.caveborn.interface.size");
    private static final Text LEFT = Text.translatable("screen.caveborn.interface.left");
    private static final Text RIGHT = Text.translatable("screen.caveborn.interface.right");
    private static final Text FREE = Text.translatable("screen.caveborn.interface.free");
    private static final Text EXIT = Text.translatable("screen.caveborn.interface.exit");
    private static final Text DRAG = Text.translatable("screen.caveborn.interface.drag");
    private static final Text RESET = Text.translatable("screen.caveborn.interface.reset");

    private final Screen parent;
    private final List<HudPart> order = new ArrayList<>(List.of(HudPart.values()));
    private final EnumMap<HudPart, HudPart.Box> boxes = new EnumMap<>(HudPart.class);
    private HudPart dragging;
    private HudPart scrollTarget;
    private double scrollRemainder;
    private ButtonWidget resetAll;
    private double grabX, grabY;

    public HudEditorScreen(Screen parent) {
        super(Text.translatable("screen.caveborn.interface"));
        this.parent = parent;
    }

    @Override protected void init() {
        dragging = null;
        scrollTarget = null;
        boxes.clear();
        resetAll = addDrawableChild(new ButtonWidget(0, 0, 94, 16,
                Text.translatable("screen.caveborn.interface.reset_all"), button -> resetLayout(),
                narration -> narration.get()) {
            @Override protected void renderWidget(DrawContext g, int mouseX, int mouseY, float delta) {
                int x = getX(), y = getY();
                int gold = isSelected() ? 0xffffe39d : 0xffe6b961;
                g.fill(x, y, getRight(), getBottom(), isSelected() ? 0xff805527 : 0xff392b20);
                g.drawStrokedRectangle(x, y, getWidth(), getHeight(), gold);
                g.fill(x+2, y+2, x+15, y+14, gold);
                g.drawText(textRenderer, "R", x+6, y+4, 0xff211710, false);
                g.drawCenteredTextWithShadow(textRenderer, getMessage(), x+54, y+4, 0xffffe7b5);
            }
        });
    }

    private void resetLayout() {
        if (dragging != null) return;
        for (var part : HudPart.values()) part.reset();
        scrollTarget = null;
        boxes.clear();
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_R && input.modifiers() == 0) {
            resetLayout();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override public void renderBackground(DrawContext g, int mouseX, int mouseY, float delta) {
        // Cover the viewport without stretching the original screenshot.
        int w = Math.max(width, (int)Math.ceil(height * 16.0 / 9));
        int h = Math.max(height, (int)Math.ceil(width * 9.0 / 16));
        g.drawTexture(RenderPipelines.GUI_TEXTURED, BACKGROUND, (width-w)/2, (height-h)/2,
            0, 0, w, h, 1920, 1080, 1920, 1080);
        if (dragging != null && !client.isShiftPressed()) {
            for (int x = 0; x < width; x += GRID) g.fill(x, 0, x+1, height, 0x28fff2cc);
            for (int y = 0; y < height; y += GRID) g.fill(0, y, width, y+1, 0x28fff2cc);
        }
    }

    @Override public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        for (var part : order) {
            var box = part.preview(g);
            boxes.put(part, box);
            g.drawStrokedRectangle(box.x()-1, box.y()-1, box.width()+2, box.height()+2, 0x7afff4d8);
        }
        var active = dragging != null ? dragging : hit(mouseX, mouseY);
        resetAll.visible = dragging == null && drawHelp(g, active);
        if (active != null) {
            var box = boxes.get(active);
            int color = dragging != null && client.isShiftPressed() ? 0xff73f5df : 0xffffcc66;
            g.drawStrokedRectangle(box.x(), box.y(), box.width(), box.height(), color);
            if (!resetAll.visible && dragging == null) {
                int cx = Math.clamp(box.x() + box.width()/2, 16, width - 16);
                int y = box.y() >= 15 ? box.y()-14 : box.y()+box.height()+2;
                g.fill(cx-16, y, cx+16, y+12, 0xee100f16);
                g.drawCenteredTextWithShadow(textRenderer, box.percent()+"%", cx, y+2, color);
            }
        }
        super.render(g, mouseX, mouseY, delta);
    }

    private boolean drawHelp(DrawContext g, HudPart hovered) {
        int x = (width - HELP_WIDTH) / 2;
        int y = height / 3 - HELP_HEIGHT / 2;
        // Move the entire control panel together, including the reset action.
        if (!clearOfPanels(x, y, HELP_WIDTH, HELP_HEIGHT)) {
            y = 4;
            while (y + HELP_HEIGHT <= height - 4 && !clearOfPanels(x, y, HELP_WIDTH, HELP_HEIGHT)) y++;
            if (y + HELP_HEIGHT > height - 4) {
                // In a crowded layout reveal the underlying HUD as the pointer reaches it.
                if (hovered != null) return false;
                int buttonX = x + HELP_WIDTH - resetAll.getWidth() - 6;
                y = 4;
                while (y + HELP_HEIGHT <= height - 4
                        && !clearOfPanels(buttonX, y+5, resetAll.getWidth(), resetAll.getHeight())) y++;
                if (y + HELP_HEIGHT > height - 4) return false;
            }
        }
        int right = x + HELP_WIDTH;
        g.fill(x, y, right, y+HELP_HEIGHT, 0xe8100f16);
        g.fill(x, y, right, y+1, 0xffe6b961);
        g.drawTextWithShadow(textRenderer, hovered == null ? title : hovered.label(), x+9, y+9, 0xffffda8a);
        resetAll.setPosition(right-resetAll.getWidth()-6, y+5);
        g.fill(x+8, y+24, right-8, y+25, 0x66e6b961);
        hint(g, x+9, y+29, 42, LEFT, DRAG);
        hint(g, x+9, y+44, 42, RIGHT, RESET);
        hint(g, x+9, y+59, 42, WHEEL, SIZE);
        hint(g, x+136, y+29, 32, Text.literal("Shift"), FREE);
        hint(g, x+136, y+44, 32, Text.literal("Esc"), EXIT);
        if (hovered != null) {
            int percent = boxes.get(hovered).percent();
            int fill = 94 * (percent - HudPart.MIN_PERCENT) / (HudPart.MAX_PERCENT - HudPart.MIN_PERCENT);
            g.fill(x+136, y+64, x+230, y+67, 0xff514957);
            g.fill(x+136, y+64, x+136+fill, y+67, 0xffe6b961);
            g.drawCenteredTextWithShadow(textRenderer, percent+"%", x+253, y+61, 0xffffda8a);
        }
        return true;
    }

    private void hint(DrawContext g, int x, int y, int keyWidth, Text key, Text action) {
        g.fill(x, y, x+keyWidth, y+12, 0xff3a3536);
        g.fill(x, y+11, x+keyWidth, y+12, 0xff877460);
        g.drawCenteredTextWithShadow(textRenderer, key, x+keyWidth/2, y+2, 0xffffe0a1);
        g.drawTextWithShadow(textRenderer, action, x+keyWidth+5, y+2, 0xfff5f0e9);
    }

    private boolean clearOfPanels(int x, int y, int w, int h) {
        for (var box : boxes.values()) {
            if (box.x() < x + w + 4 && box.x() + box.width() > x - 4
                    && box.y() < y + h + 4 && box.y() + box.height() > y - 4) return false;
        }
        return true;
    }

    private HudPart hit(double x, double y) {
        for (var part : order.reversed()) {
            var box = boxes.get(part);
            if (box != null && box.contains(x, y)) return part;
        }
        return null;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (dragging != null || vertical == 0) return false;
        var part = hit(x, y);
        if (part != scrollTarget || scrollRemainder * vertical < 0) scrollRemainder = 0;
        scrollTarget = part;
        if (part == null) return false;
        scrollRemainder += vertical;
        int steps = (int)scrollRemainder;
        scrollRemainder -= steps;
        if (steps != 0) {
            boxes.put(part, part.resize(boxes.get(part), x, y, steps, width, height));
            order.remove(part);
            order.add(part);
        }
        return true;
    }

    @Override public boolean mouseClicked(Click click, boolean twice) {
        if (dragging != null) return false;
        scrollTarget = null;
        if (super.mouseClicked(click, twice)) return true;
        var part = hit(click.x(), click.y());
        if (part == null) return false;
        if (click.button() == 1) {
            part.reset();
            return true;
        }
        if (click.button() != 0) return false;
        dragging = part;
        grabX = click.x() - boxes.get(part).x();
        grabY = click.y() - boxes.get(part).y();
        order.remove(part);
        order.add(part);
        return true;
    }

    @Override public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging == null || click.button() != 0) return false;
        var box = boxes.get(dragging);
        int step = client.isShiftPressed() ? 1 : GRID;
        int x = (int)Math.round((click.x() - grabX) / step) * step;
        int y = (int)Math.round((click.y() - grabY) / step) * step;
        dragging.move(x, y, width - box.width(), height - box.height());
        return true;
    }

    @Override public boolean mouseReleased(Click click) {
        if (dragging == null || click.button() != 0) return super.mouseReleased(click);
        dragging = null;
        return true;
    }

    @Override public void removed() {
        HudPart.save();
    }

    @Override public void close() {
        client.setScreen(parent);
    }
}
