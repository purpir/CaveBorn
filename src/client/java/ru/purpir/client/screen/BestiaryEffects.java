package ru.purpir.client.screen;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import ru.purpir.Caveborn;

/** Book portraits for creatures represented by particles or a billboard in the world. */
final class BestiaryEffects {
    private static final Identifier RIFT = Identifier.of(Caveborn.MOD_ID, "textures/block/chaos_rift.png");
    private static final Identifier FLAME = Identifier.ofVanilla("textures/particle/soul_fire_flame.png");
    private static final Identifier GLOW = Identifier.ofVanilla("textures/particle/glow.png");

    static void draw(DrawContext g, String id, int x, int y) {
        double t = Util.getMeasuringTimeMs() / 1000.0;
        if (id.equals("rift")) {
            sprite(g, RIFT, x, y, 86, 0xffffffff);
            return;
        }

        // A dark inset keeps pale particles visible against the parchment.
        g.fill(x - 69, y - 41, x + 69, y + 41, 0xff653b26);
        g.fill(x - 68, y - 40, x + 68, y + 40, 0xffe6b866);
        g.fillGradient(x - 66, y - 38, x + 66, y + 38, 0xff111722, 0xff24403d);
        if (id.equals("soul")) {
            int cy = y + (int)(3 * Math.sin(t * 2));
            sprite(g, FLAME, x, cy, 48, 0xffffffff);
            for (int i = 0; i < 7; i++) {
                double phase = t * 0.45 + i / 7.0;
                int dx = (int)(Math.cos(i * 2.4 + t) * 29);
                int dy = 27 - (int)((phase % 1) * 54);
                sprite(g, GLOW, x + dx, y + dy, 8, 0xcc9cffff);
            }
        } else {
            for (int i = 0; i < 13; i++) {
                double phase = i * 2.4;
                double radius = Math.sqrt(i / 12.0);
                int px = x + (int)(47 * radius * Math.cos(phase) + 5 * Math.sin(t + i));
                int py = y + (int)(24 * radius * Math.sin(phase) + 4 * Math.cos(t * 1.4 + i));
                int r = 1 + (int)Math.round(1 + Math.sin(t * 2.5 + phase));
                g.fill(px - r - 2, py - r - 2, px + r + 2, py + r + 2, 0x28caff53);
                g.fill(px - r, py - r, px + r, py + r, 0xcdf4ff79);
                g.fill(px - 1, py - 1, px + 1, py + 1, 0xffffffeb);
            }
        }
    }

    private static void sprite(DrawContext g, Identifier texture, int x, int y, int size, int color) {
        g.drawTexture(RenderPipelines.GUI_TEXTURED, texture, x - size / 2, y - size / 2,
            0, 0, size, size, size, size, color);
    }
}
