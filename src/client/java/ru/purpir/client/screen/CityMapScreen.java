package ru.purpir.client.screen;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import ru.purpir.Caveborn;
import ru.purpir.city.CityPlan.District;
import ru.purpir.network.ModPackets.OpenCityMapPayload;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static ru.purpir.city.CityPlan.District.*;

/** A survey pinned at the plaza and station. All coordinates here are in paper units. */
public final class CityMapScreen extends Screen {
    private static final Identifier PAPER = Identifier.of(Caveborn.MOD_ID, "textures/gui/city_parchment.png");
    private static final Identifier ART = Identifier.of(Caveborn.MOD_ID, "textures/gui/city_symbols.png");
    private static final int W = 500, H = 310;
    private static final int INK = 0xff3d2316, RED = 0xff8a261b, GREEN = 0xff124f47;
    private static final int HERE = 0, POWERED = 1, CLEARED = 2, SKULL = 3, CLOSE = 4;
    private static final int MARGIN_X = 414;

    private record Site(District district, int x, int y) {}
    private final OpenCityMapPayload map;
    private final List<Site> sites = new ArrayList<>();
    private District here, pinned, hover;
    private float scale, left, top;

    public CityMapScreen(OpenCityMapPayload map) {
        super(Text.translatable("city.caveborn.title"));
        this.map = map;
        BlockPos center = map.at(PLAZA);
        // North is -Z. The mine shares the plaza's X/Z and has its own cutaway.
        for (District district : District.values()) {
            if (district == MINE) continue;
            BlockPos pos = map.at(district);
            sites.add(new Site(district, 182 + Integer.compare(pos.getX(), center.getX()) * 100,
                82 + (1 + Integer.compare(pos.getZ(), center.getZ())) * 74));
        }
        sites.sort(Comparator.comparingInt(Site::y).thenComparingInt(Site::x));
        sites.add(new Site(MINE, MARGIN_X, 232));
    }

    @Override protected void init() {
        scale = Math.min((width - 8f) / W, (height - 8f) / H);
        left = (width - W * scale) / 2;
        top = (height - H * scale) / 2;
        here = nearestDistrict();
        if (pinned == null) pinned = here;
        hover = null;
    }

    private District nearestDistrict() {
        if (client == null || client.player == null) return PLAZA;
        BlockPos player = client.player.getBlockPos();
        return sites.stream().map(Site::district)
            .min(Comparator.comparingDouble(d -> map.at(d).getSquaredDistance(player))).orElse(PLAZA);
    }

    @Override public void tick() {
        if (client == null || client.player == null || !client.player.isAlive()) {
            close();
            return;
        }
        here = nearestDistrict();
    }

    @Override public boolean shouldPause() { return false; }

    private static Text label(String key) { return Text.translatable("city.caveborn.map." + key); }
    private static Text name(District d) { return Text.translatable(d.key()); }
    private District selected() { return hover != null ? hover : pinned; }

    @Override public Text getNarratedTitle() {
        District d = selected();
        if (d == null) return title;
        var description = title.copy().append(" • ").append(name(d)).append(" • ").append(coordinates(d))
            .append(" • ").append(status(d));
        if (d.boss() != null) description.append(" • ").append(label(map.defeated(d) ? "defeated" : "alive"));
        return description.append(" • ").append(Text.translatable(d.key() + ".note"));
    }

    @Override public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x900e0804);
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(left, top);
        matrices.scale(scale, scale);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, PAPER, 0, 0, 0, 0, W, H, W, H);
        centered(ctx, title, 182, 28, 118, 1.5f, INK);
        if (overSeal(mouseX, mouseY)) symbol(ctx, CLOSE, 476, 24, 19);
        for (Site site : sites) drawSite(ctx, site);
        legend(ctx);
        notes(ctx, selected());
        matrices.popMatrix();
    }

    private static void sprite(DrawContext ctx, int u, int v, int sw, int sh, int x, int y, int w, int h) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ART, x, y, u, v, w, h, sw, sh, 184, 336);
    }

    private static void symbol(DrawContext ctx, int symbol, int x, int y, int size) {
        sprite(ctx, 92 + symbol * 18, 294, 18, 20, x - size / 2, y - size / 2, size, size);
    }

    private void drawSite(DrawContext ctx, Site site) {
        District d = site.district();
        int x = site.x(), y = site.y();
        // Atlas order matches the district drawings in tools/miners_city/MapArt.java.
        int i = d.ordinal();
        sprite(ctx, (i % 2) * 92, (i / 2) * 56, 92, 56, x - 46, y - 32, 92, 56);
        if (d == selected()) sprite(ctx, 0, 280, 92, 56, x - 46, y - 31, 92, 56);
        if (d == here) symbol(ctx, HERE, x - 29, y - 13, 19);
        if (d.boss() != null) symbol(ctx, map.defeated(d) ? CLEARED : SKULL, x + 31, y - 16, 17);
        if (map.powered(d)) symbol(ctx, POWERED, x + 32, y + 7, 15);
        Text caption = name(d);
        int size = Math.min(93, textRenderer.getWidth(caption) + 15);
        sprite(ctx, 92, 280, 92, 14, x - size / 2, y + 17, size, 14);
        centered(ctx, caption, x, y + 24, 87, 1, map.powered(d) ? GREEN : INK);
    }

    private Text coordinates(District d) {
        BlockPos p = map.at(d);
        return Text.literal("X " + p.getX() + "   Y " + p.getY() + "   Z " + p.getZ());
    }

    private Text status(District d) {
        return label(map.powered(d) ? "powered" : "off");
    }

    private void notes(DrawContext ctx, District d) {
        centered(ctx, label("north"), MARGIN_X, 20, 10, .9f, RED);
        centered(ctx, label("west"), 382, 48, 10, 1, INK);
        centered(ctx, label("east"), 446, 48, 10, 1, INK);
        centered(ctx, name(d), MARGIN_X, 90, 116, 1.25f, RED);
        centered(ctx, coordinates(d), MARGIN_X, 104, 119, .96f, INK);
        centered(ctx, status(d), MARGIN_X, d.boss() == null ? 123 : 117, 115, 1, map.powered(d) ? GREEN : INK);
        if (d.boss() != null) {
            centered(ctx, label(map.defeated(d) ? "defeated" : "alive"), MARGIN_X, 130, 116, 1,
                map.defeated(d) ? GREEN : RED);
        }
        var lines = textRenderer.wrapLines(Text.translatable(d.key() + ".note"), 115);
        int lineHeight = textRenderer.fontHeight + 1;
        int y = 169 - lines.size() * lineHeight / 2;
        for (var line : lines) {
            ctx.drawText(textRenderer, line, MARGIN_X - textRenderer.getWidth(line) / 2, y, INK, false);
            y += lineHeight;
        }
        centered(ctx, label("below"), MARGIN_X, 275, 117, 1, RED);
    }

    private void legend(DrawContext ctx) {
        String[] keys = {"here", "powered", "defeated", "alive"};
        for (int i = 0; i < keys.length; i++) {
            int x = 68 + 76 * i;
            symbol(ctx, i, x - 32, 287, 12);
            centered(ctx, label(keys[i]), x + 5, 287, 61, .92f, INK);
        }
    }

    private void centered(DrawContext ctx, Text text, int x, int y, int maxWidth, float size, int color) {
        int length = textRenderer.getWidth(text);
        if (length == 0) return;
        float factor = Math.min(size, (float)maxWidth / length);
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(factor, factor);
        ctx.drawText(textRenderer, text, -length / 2, -textRenderer.fontHeight / 2, color, false);
        matrices.popMatrix();
    }

    private District districtAt(double mouseX, double mouseY) {
        double x = (mouseX - left) / scale, y = (mouseY - top) / scale;
        for (Site site : sites) {
            if (Math.abs(x - site.x()) <= 45 && Math.abs(y - site.y()) <= 32) return site.district();
        }
        return null;
    }

    private boolean overSeal(double x, double y) {
        return Math.hypot((x - left) / scale - 476, (y - top) / scale - 24) <= 12;
    }

    @Override public void mouseMoved(double mouseX, double mouseY) {
        hover = districtAt(mouseX, mouseY);
    }

    @Override public boolean mouseClicked(Click click, boolean doubleClick) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (overSeal(click.x(), click.y())) {
                close();
                return true;
            }
            District d = districtAt(click.x(), click.y());
            if (d != null) {
                pinned = d;
                hover = d;
                return true;
            }
        }
        return super.mouseClicked(click, doubleClick);
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_TAB) {
            int step = (input.modifiers() & GLFW.GLFW_MOD_SHIFT) == 0 ? 1 : -1;
            for (int i = 0; i < sites.size(); i++) {
                if (sites.get(i).district() == selected()) {
                    pinned = sites.get(Math.floorMod(i + step, sites.size())).district();
                    hover = null;
                    break;
                }
            }
            return true;
        }
        return super.keyPressed(input);
    }
}
