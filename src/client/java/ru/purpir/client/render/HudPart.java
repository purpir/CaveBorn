package ru.purpir.client.render;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import ru.purpir.Caveborn;
import ru.purpir.event.ElementalSword;
import ru.purpir.solar.BladeDance;
import ru.purpir.solar.BladeDance.Blade;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public enum HudPart {
    ARMOR, PULSE, FORMS, SKILLS, BLADES, SOLAR, SPEED, HEALTH, TIMERS;

    public static final int MIN_PERCENT = 50, MAX_PERCENT = 200;

    public record Box(int x, int y, int baseWidth, int baseHeight, int percent) {
        public int width() { return scaled(baseWidth, percent); }
        public int height() { return scaled(baseHeight, percent); }
        float scale() { return percent / 100f; }

        void push(DrawContext g) {
            var matrices = g.getMatrices();
            matrices.pushMatrix();
            matrices.translate(x, y);
            matrices.scale(scale(), scale());
        }

        public boolean contains(double mx, double my) {
            return mx >= x && mx < x + width() && my >= y && my < y + height();
        }
    }

    private static int scaled(int length, int percent) {
        return Math.ceilDiv(length * percent, 100);
    }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("caveborn-hud.properties");
    private static boolean dirty;

    // Fractions of the available travel keep an edge-aligned panel on that edge across GUI scales.
    private record Position(double x, double y, int percent) {}
    private Position position;

    private int percent() { return position == null ? 100 : position.percent; }

    public Text label() {
        return Text.translatable("screen.caveborn.interface." + name().toLowerCase(Locale.ROOT));
    }

    public Box preview(DrawContext g) {
        return switch (this) {
            case ARMOR, PULSE -> ArmorHud.preview(g, this == PULSE);
            case FORMS -> ElementalHud.forms(g, 0, -10, false);
            case SKILLS -> ElementalHud.skills(g, 0, -10, ElementalSword.DEFAULT, 10, 0, true);
            case BLADES -> BladeDanceRenderer.drawHud(g, new BladeDance(82, List.of(Blade.GOLD, Blade.DIAMOND, Blade.BRONZE)));
            case SOLAR -> SolarPointsHud.draw(g, 72);
            case SPEED -> MinecartSpeedHud.draw(g, 24);
            case HEALTH -> ElementalHud.health(g, "♥ 16.0 / 20.0");
            case TIMERS -> ElementalHud.timers(g, List.of(8L * 80, 8L * 120 + 2), 0);
        };
    }

    Box place(DrawContext g, int defaultX, int defaultY, int width, int height) {
        int screenW = g.getScaledWindowWidth(), screenH = g.getScaledWindowHeight();
        int size = Math.min(percent(), Math.min(screenW * 100 / width, screenH * 100 / height));
        int maxX = screenW - scaled(width, size);
        int maxY = screenH - scaled(height, size);
        int x = position == null ? Math.clamp(defaultX, 0, maxX) : (int)Math.round(position.x * maxX);
        int y = position == null ? Math.clamp(defaultY, 0, maxY) : (int)Math.round(position.y * maxY);
        return new Box(x, y, width, height, size);
    }

    public void move(int x, int y, int travelX, int travelY) {
        setLayout(x, y, travelX, travelY, percent());
    }

    public Box resize(Box box, double mouseX, double mouseY, int steps, int screenW, int screenH) {
        int limit = Math.min(MAX_PERCENT, Math.min(screenW * 100 / box.baseWidth, screenH * 100 / box.baseHeight));
        int size = Math.clamp(box.percent + 10L * steps, Math.min(MIN_PERCENT, limit), limit);
        if (size == box.percent) return box;
        int travelX = screenW - scaled(box.baseWidth, size);
        int travelY = screenH - scaled(box.baseHeight, size);
        // Keep the point under the cursor stationary, including on successive wheel events.
        double ratio = (double)size / box.percent;
        int x = anchor(mouseX, box.x, ratio, screenW - travelX, travelX);
        int y = anchor(mouseY, box.y, ratio, screenH - travelY, travelY);
        setLayout(x, y, travelX, travelY, size);
        return new Box(x, y, box.baseWidth, box.baseHeight, size);
    }

    private static int anchor(double cursor, int origin, double ratio, int length, int travel) {
        int pixel = (int)cursor;
        return Math.clamp(Math.round(cursor - (cursor - origin) * ratio),
            Math.max(0, pixel - length + 1), Math.min(travel, pixel));
    }

    private void setLayout(int x, int y, int travelX, int travelY, int size) {
        position = new Position(Math.clamp(x / (double)Math.max(1, travelX), 0, 1),
            Math.clamp(y / (double)Math.max(1, travelY), 0, 1), size);
        dirty = true;
    }

    public void reset() {
        position = null;
        dirty = true;
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        var props = new Properties();
        try (var reader = Files.newBufferedReader(FILE)) {
            props.load(reader);
            for (var part : values()) {
                String value = props.getProperty(part.name());
                if (value == null) continue;
                String[] xy = value.split(",");
                if (xy.length != 2 && xy.length != 3) continue;
                try {
                    double x = Double.parseDouble(xy[0]), y = Double.parseDouble(xy[1]);
                    int size = xy.length == 2 ? 100 : Math.clamp(Integer.parseInt(xy[2]), MIN_PERCENT, MAX_PERCENT);
                    if (x >= 0 && x <= 1 && y >= 0 && y <= 1) part.position = new Position(x, y, size);
                } catch (NumberFormatException ignored) {
                    Caveborn.LOGGER.warn("Invalid HUD position for {}", part);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            Caveborn.LOGGER.warn("Cannot read {}", FILE, e);
        }
    }

    public static void save() {
        if (!dirty) return;
        var props = new Properties();
        for (var part : values()) {
            var p = part.position;
            if (p != null) props.setProperty(part.name(), p.x + "," + p.y + "," + p.percent);
        }
        try (var writer = Files.newBufferedWriter(FILE)) {
            props.store(writer, "CaveBorn HUD");
            dirty = false;
        } catch (IOException e) {
            Caveborn.LOGGER.warn("Cannot write {}", FILE, e);
        }
    }
}
