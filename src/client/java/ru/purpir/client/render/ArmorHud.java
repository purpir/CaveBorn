package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.sound.SoundEvents;
import ru.purpir.client.SolarPointsClientState;
import ru.purpir.event.SolarArmor;
import ru.purpir.event.SolarAvatar;
import ru.purpir.solar.ArmorFeedback;
import ru.purpir.solar.ArmorFeedback.Gauges;
import ru.purpir.solar.ArmorFeedback.Trigger;
import ru.purpir.solar.ArmorSet;

import java.util.EnumMap;

import static ru.purpir.solar.ArmorSet.*;

public final class ArmorHud {
    private static final ArmorSet[] SETS = ArmorSet.values();
    private static final EnumMap<ArmorSet, ItemStack> ICONS = new EnumMap<>(ArmorSet.class);
    private static final int PAPER = 0xfffff6e1;
    private static Trigger last;
    private static long activated;
    private static final String PREFIX = "hud.caveborn.armor.";
    private record Meter(Text label, double fill, int segments) {}

    static int color(ArmorSet set) {
        return switch (set) {
            case LEATHER -> 0xff8affbb;
            case COPPER -> 0xff50e7f2;
            case CHAINMAIL -> 0xffc7a2ff;
            case IRON -> 0xffa7d2ff;
            case GOLDEN -> 0xffffde58;
            case DIAMOND -> 0xff61ffed;
            case NETHERITE -> 0xffff7954;
            case BRONZE -> 0xffffb552;
            case NETHERITE_TITANIUM -> 0xffffce66;
        };
    }

    public static void register() {
        for (var set : SETS) ICONS.put(set, new ItemStack(set.pieces.get(1)));
        HudRenderCallback.EVENT.register((g, ticks) -> render(g, ticks.getTickProgress(false)));
    }

    static void pulse(Trigger kind, long time) {
        last = kind;
        activated = time;
        var sound = switch (kind) {
            case BASTION -> SoundEvents.ITEM_SHIELD_BLOCK.value();
            case DODGE, DOUBLE -> SoundEvents.ENTITY_ENDERMAN_TELEPORT;
            case SHARD -> SoundEvents.BLOCK_GLASS_BREAK;
            case HARVEST -> SoundEvents.BLOCK_AMETHYST_BLOCK_HIT;
            case MINER, ZENITH -> SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE;
            default -> null;
        };
        if (sound != null) MinecraftClient.getInstance().player.playSound(sound, .32f, 1.4f);
    }

    static void reset() { last = null; }

    private static Text label(String id, Object... args) {
        return Text.translatable(PREFIX + id, args);
    }

    private static Meter meter(PlayerEntity player, ArmorSet set, int count, Gauges data, double now) {
        if (count < 4) {
            Text hint = set == GOLDEN && count >= 2 ? label("gold", data.hits(), SolarPointsClientState.getPoints())
                : Text.translatable(set.key + (count == 1 ? ".1" : ".2"));
            return new Meter(hint, count / 4d, 4);
        }
        double active = data.activeUntil() - now;
        double wait = data.readyAt() - now;
        if (active > 0) {
            int duration = switch (set) {
                case CHAINMAIL -> 60;
                case IRON -> 200;
                case GOLDEN -> 160;
                case NETHERITE -> 120;
                case NETHERITE_TITANIUM -> SolarAvatar.DURATION;
                default -> 1;
            };
            return new Meter(label("active", Text.translatable(set.key + ".4"), seconds(active)), active/duration, 1);
        }
        if (wait > 0) {
            int duration = switch (set) {
                case COPPER -> 240;
                case CHAINMAIL -> 300;
                case IRON -> 900;
                case GOLDEN -> 1200;
                case DIAMOND -> 300;
                case NETHERITE -> 3600;
                case NETHERITE_TITANIUM -> SolarAvatar.COOLDOWN;
                default -> 1;
            };
            Text cooldown = switch (set) {
                case DIAMOND -> label("restore", player.getAttachedOrElse(SolarArmor.SHARDS, 0), seconds(wait));
                case COPPER -> label("charging", data.charges(), seconds(wait));
                default -> label("wait", seconds(wait));
            };
            return new Meter(cooldown, 1 - wait/duration, 1);
        }
        return switch (set) {
            case LEATHER -> {
                boolean jumped = player.getAttachedOrElse(SolarArmor.AIR_JUMP, false);
                yield new Meter(label(jumped ? "glide" : "jump"), jumped ? 0 : 1, 1);
            }
            case COPPER -> new Meter(label("charges", data.charges()), data.charges()/5d, 5);
            case GOLDEN -> new Meter(label("gold", data.hits(), SolarPointsClientState.getPoints()), data.hits()/3d, 3);
            case DIAMOND -> {
                int shards = player.getAttachedOrElse(SolarArmor.SHARDS, 0);
                yield new Meter(label("shards", shards), shards/3d, 3);
            }
            case BRONZE -> new Meter(label("souls", data.souls(), data.miners()), data.souls()/5d, 5);
            case NETHERITE_TITANIUM -> {
                int rage = player.getAttachedOrElse(SolarAvatar.RAGE, 0);
                yield new Meter(Text.translatable("hud.caveborn.rage", rage), rage/100d, 10);
            }
            default -> new Meter(label("ready", Text.translatable(set.key + ".4")), 1, 1);
        };
    }

    private static long seconds(double time) { return (long)Math.ceil(time / 20); }

    private static void line(DrawContext g, Text text, int x, int y, int width, int color) {
        var font = MinecraftClient.getInstance().textRenderer;
        float size = Math.min(1, (float)width / Math.max(1, font.getWidth(text)));
        var m = g.getMatrices();
        m.pushMatrix();
        m.translate(x, y + (1-size)*4);
        m.scale(size, size);
        g.drawTextWithShadow(font, text, 0, 0, color);
        m.popMatrix();
    }

    // Mirror three plumes at each edge, leaving the crosshair and hotbar clear.
    private static void wings(DrawContext g, double now, double remaining, float scale) {
        var m = g.getMatrices();
        float fade = (float)Math.min(1, remaining / 10);
        for (int side = -1; side <= 1; side += 2) {
            m.pushMatrix();
            m.translate(side == 1 ? 0 : g.getScaledWindowWidth(), g.getScaledWindowHeight() * .52f);
            m.scale(scale, scale);
            for (int i = 0; i < 3; i++) {
                float beat = (float)Math.sin(now * .14 - i * .65);
                m.pushMatrix();
                m.translate(-side * (2 + 23 * (1-fade)), i * 19 - 12 + beat * 3);
                float angle = -.94f + i * .45f + beat * .07f;
                m.rotate(side == 1 ? angle : (float)Math.PI - angle);
                int reach = (int)(62 - i * 10 + beat * 3);
                for (int j = 0; j < 3; j++) {
                    int length = reach - j * 9;
                    g.fill(0, -6, length, 6, 0x24ffb420);
                    for (int k = 0; k < 5; k++) {
                        int x = length * k / 5;
                        int right = length * (k+1) / 5;
                        g.fill(x, k-5, right, 5-k, 0xaaffad21);
                        g.fill(x, k-5, right, 0, 0xbaffde6b);
                    }
                    g.fill(0, -1, length, 1, 0xe6fffedb);
                    m.rotate(.14f * side);
                }
                m.popMatrix();
            }
            for (int i=0; i<7; i++) {
                double phase = (now * .022 + i * .618) % 1;
                int x = side * (int)(10 + (i*23 % 48) + Math.sin(phase*6)*4);
                int y = (int)(56 - phase*122);
                int glow = ((int)(240 * Math.sin(phase*Math.PI) * fade) << 24) | 0xffe994;
                g.fill(x-1,y-4,x+1,y+4,glow);
                g.fill(x-3,y-1,x+3,y+1,glow);
            }
            m.popMatrix();
        }
    }

    private static void render(DrawContext g, float delta) {
        var client = MinecraftClient.getInstance();
        var player = client.player;
        if (player == null || !player.isAlive() || player.isSpectator() || client.options.hudHidden
                || client.currentScreen != null && !(client.currentScreen instanceof ChatScreen)) return;
        double now = player.getEntityWorld().getTime() + delta;
        var data = player.getAttachedOrElse(ArmorFeedback.GAUGES, Gauges.EMPTY);
        float age = (float)(now - activated);
        if (age >= 32 || age < 0 || last != null && last.set.count(player) == 0) last = null;
        if (last != null && age < 10) {
            int edge = (color(last.set) & 0xffffff) | (int)(68 * (1-age/10)) << 24;
            int w = g.getScaledWindowWidth(), h = g.getScaledWindowHeight();
            g.fillGradient(0, 0, w, h/6, edge, edge & 0xffffff);
            g.fillGradient(0, h-h/6, w, h, edge & 0xffffff, edge);
        }
        float scale = scale(g);
        if (client.options.getPerspective().isFirstPerson() && data.activeUntil() > now
                && NETHERITE_TITANIUM.full(player)) wings(g, now, data.activeUntil() - now, scale);
        int[] counts = new int[SETS.length];
        int rows = 0;
        for (var set : SETS) {
            if ((counts[set.ordinal()] = set.count(player)) > 0) rows++;
        }
        if (rows == 0) return;
        var box = bounds(g, rows);
        int row = 0;
        for (var set : SETS) {
            int count = counts[set.ordinal()];
            if (count == 0) continue;
            panel(g, box, row++, set, count, meter(player, set, count, data, now),
                last != null && last.set == set && age < 7);
        }
        if (last != null) notification(g, box, last, age);
    }

    private static float scale(DrawContext g) {
        return Math.min(1f, Math.min(g.getScaledWindowWidth()/490f, g.getScaledWindowHeight()/285f));
    }

    private static HudPart.Box bounds(DrawContext g, int rows) {
        float scale = scale(g);
        int margin = Math.round(8 * scale);
        return HudPart.ARMOR.place(g, margin, margin, (int)Math.ceil(160 * scale), (int)Math.ceil((37 * rows - 3) * scale));
    }

    static HudPart.Box preview(DrawContext g, boolean notification) {
        var box = bounds(g, 1);
        if (notification) return notification(g, box, Trigger.SHARD, 8);
        panel(g, box, 0, DIAMOND, 4, new Meter(label("shards", 2), 2/3d, 3), false);
        return box;
    }

    private static void panel(DrawContext g, HudPart.Box box, int row, ArmorSet set, int count,
                              Meter meter, boolean flash) {
        var m = g.getMatrices();
        box.push(g);
        m.scale(scale(g), scale(g));
        m.translate(-8, 0);
        int y = row * 37;
        int accent = color(set);
        int right = 8 + 160;
        // Cut corners and a single luminous edge keep the meter legible over sky or stone.
        g.fill(10, y, right-2, y+34, 0xe111101e);
        g.fill(8, y+2, 10, y+32, accent);
        g.fill(right-2, y+2, right, y+32, 0xe111101e);
        g.fill(10, y, right-2, y+1, flash ? PAPER : (accent & 0xffffff) | 0x90000000);
        g.fill(10, y+33, right-2, y+34, 0xff0a0813);
        int tint = (accent & 0xffffff) | (flash ? 0x99000000 : 0x33000000);
        g.fillGradient(11, y+1, right-2, y+32, tint, accent & 0xffffff);
        g.fill(14, y+6, 34, y+26, 0xdd0c0b15);
        g.fill(16, y+5, 32, y+6, accent);
        g.fill(16, y+26, 32, y+27, accent);
        g.drawItem(ICONS.get(set), 16, y+8);
        var font = MinecraftClient.getInstance().textRenderer;
        line(g, Text.translatable(set.key), 39, y+5, right-66, PAPER);
        g.drawTextWithShadow(font, count + "/4", right-23, y+5, accent);
        line(g, meter.label, 39, y+16, right-45, accent);
        int length = right-45;
        int filled = (int)Math.round(length * Math.clamp(meter.fill, 0, 1));
        g.fill(39, y+27, right-6, y+30, 0xff514957);
        if (filled > 0) {
            g.fill(39, y+27, 39+filled, y+30, accent);
            g.fill(39, y+27, 39+filled, y+28, 0x88ffffff);
            if (filled < length) g.fill(38+filled, y+26, 39+filled, y+31, PAPER);
        }
        for (int i=1; i<meter.segments; i++) {
            int x = 39 + length*i/meter.segments;
            g.fill(x, y+27, x+2, y+30, 0xff161324);
        }
        m.popMatrix();
    }

    private static HudPart.Box notification(DrawContext g, HudPart.Box armor, Trigger trigger, float age) {
        var text = Text.translatable(trigger.key);
        var font = MinecraftClient.getInstance().textRenderer;
        float scale = scale(g);
        int width = font.getWidth(text) + 16;
        int height = (int)Math.ceil(15 * scale);
        int y = armor.y() + armor.height() + 3;
        if (y + height > g.getScaledWindowHeight()) y = armor.y() - height - 3;
        var box = HudPart.PULSE.place(g, armor.x(), y, (int)Math.ceil(width * scale), height);
        var m = g.getMatrices();
        m.pushMatrix();
        scale *= box.scale();
        int slide = (int)(8 * scale * Math.max(0, 1-age/5));
        m.translate(Math.min(box.x() + slide, g.getScaledWindowWidth() - box.width()), box.y());
        m.scale(scale, scale);
        int opacity = (int)(255 * Math.min(1, (32-age)/8));
        g.fill(0, 0, width, 15, (opacity*3/4 << 24) | 0x100e19);
        g.fill(0, 0, 3, 15, opacity << 24 | (color(trigger.set)&0xffffff));
        g.drawTextWithShadow(font, text, 8, 4, opacity << 24 | 0xfff3cf);
        m.popMatrix();
        return box;
    }
}
