package ru.purpir.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import ru.purpir.event.ElementalSword;
import ru.purpir.item.ModItems;
import java.util.List;
import java.util.Locale;

public final class ElementalHud {
    public static final int[] TINT = {0xffff9756,0xff38efed,0xff99cfff,0xffaff866,0xffd69aff};
    private static final String[] KEYS = {"Z","X","C"};
    private static final String[] NAMES = {"slash","rush","volcano","tide","return","maelstrom",
        "spear","guard","zero","whip","seed","forest"};
    public static Identifier icon(int i) {
        return Identifier.of("caveborn","textures/gui/elemental/"+NAMES[i]+".png");
    }
    private static Identifier sign(int i) {
        return Identifier.of("caveborn","textures/element/"+ElementalSword.ELEMENTS.get(i).getId()+".png");
    }
    public static void register() {
        HudRenderCallback.EVENT.register((g,ticks) -> {
            var mc = MinecraftClient.getInstance();
            var p = mc.player;
            if (mc.options.hudHidden || p == null || p.isSpectator() || !p.getMainHandStack().isOf(ModItems.ELEMENTAL_SWORD)) return;
            var state = p.getAttachedOrElse(ElementalSword.STATE,ElementalSword.DEFAULT);
            double now = p.getEntityWorld().getTime()+ticks.getTickProgress(false);
            int form = state.get(ElementalSword.FORM).intValue();
            double change = state.get(ElementalSword.SWITCH) - now;
            forms(g, form, change, !p.getStatusEffects().isEmpty());
            skills(g, form, change, state, now, p.getAttachedOrElse(ElementalSword.RECALL,0L),
                SolarPointsHud.isHoldingSolarIndicatorItem());
        });
    }

    static HudPart.Box forms(DrawContext g, int form, double change, boolean effects) {
        var mc = MinecraftClient.getInstance();
        var box = HudPart.FORMS.place(g, g.getScaledWindowWidth()-110, effects ? 53 : 3, 106, 49);
        box.push(g);
        int x = 3, y = 3;
        int accent = TINT[form];
        g.fill(x-3,y-3,x+103,y+46,0xbd090d1c);
        for (int i=0; i<4; i++) {
            int left = x+i*25, size = form == i ? 20 : 16;
            if (form == i) {
                g.fill(left,y-2,left+25,y+30,0x443b5660);
                g.fill(left+1,y-2,left+24,y-1,accent);
            }
            g.drawTexture(RenderPipelines.GUI_TEXTURED,sign(i),left+12-size/2,y+9-size/2,0,0,size,size,16,16,16,16);
            if (form != i && change>0) g.fill(left,y-1,left+24,y+19,0x99080e1e);
            g.drawCenteredTextWithShadow(mc.textRenderer,""+(i+1),left+12,y+21,form==i ? accent : 0xffc7cfdf);
        }
        g.fill(x,y+31,x+(int)(100*Math.clamp(1-change/300,0,1)),y+32,accent);
        g.drawCenteredTextWithShadow(mc.textRenderer,change>0 ? "Alt  ·  "+time((long)Math.ceil(change)) : "Alt + 1–4",x+50,y+35,accent);
        g.getMatrices().popMatrix();
        return box;
    }

    static HudPart.Box skills(DrawContext g, int form, double change, List<Long> state,
                              double now, long recallUntil, boolean solar) {
        var mc = MinecraftClient.getInstance();
        int accent = TINT[form];
        int bottomMargin = g.getScaledWindowWidth() < 420 ? 86 : solar ? 77 : 57;
        var box = HudPart.SKILLS.place(g, 7, g.getScaledWindowHeight()-bottomMargin, 106, 42);
        box.push(g);
        int maxSlide = (int)((g.getScaledWindowHeight() - box.y() - box.height()) / box.scale());
        for (int i=0; i<3; i++) {
            int slot = form*3+i;
            long until = state.get(slot);
            double left = until-now;
            double recall = slot == 4 ? recallUntil-now : 0;
            int a = 37*i, b = Math.min(maxSlide, (int)(Math.clamp((change-286+i*2)/14,0,1)*9));
            g.drawTexture(RenderPipelines.GUI_TEXTURED,icon(slot),a,b,0,0,32,32,32,32);
            if (left>0 && recall<=0) {
                shade(g,a,b,left/(ElementalSword.COOLDOWN[slot]*20));
                g.drawCenteredTextWithShadow(mc.textRenderer,seconds(left),a+16,b+12,0xffffffff);
            } else if (recall>0 || (until>0 && left>-6) || (change<=0 && change>-6)) {
                g.fill(a+3,b+3,a+29,b+29,0x55ffffff);
                if (recall>0) g.drawCenteredTextWithShadow(mc.textRenderer,"↩ "+(int)Math.ceil(recall/20),a+16,b+12,accent);
            }
            g.fill(a+9,b+30,a+23,b+42,0xe9121424);
            g.fill(a+10,b+41,a+22,b+42,accent);
            g.drawCenteredTextWithShadow(mc.textRenderer,KEYS[i],a+16,b+32,accent);
        }
        g.getMatrices().popMatrix();
        return box;
    }

    private static String seconds(double ticks) {
        return ticks>100 ? Long.toString((long)Math.ceil(ticks/20)) : String.format(Locale.ROOT,"%.1f",Math.ceil(ticks/2)/10);
    }

    // One contiguous run per side of the centre on each scan line.
    private static void shade(DrawContext g,int x,int y,double fraction) {
        double angle = Math.TAU * (1-fraction);
        for (int row=-13; row<13; row++) {
            int run = -1;
            for (int col=-13; col<=13; col++) {
                double a = Math.atan2(col+.5,-row-.5);
                boolean dark = col<13 && (a<0 ? a+Math.TAU : a) >= angle;
                if (dark && run<0) run = col+13;
                if (!dark && run>=0) {
                    g.fill(x+3+run,y+16+row,x+16+col,y+17+row,0xb4090c19);
                    run = -1;
                }
            }
        }
    }

    public static void timers(DrawContext g,LivingEntity target) {
        var timers = target.getAttached(ElementalSword.TIMERS);
        if (timers != null) timers(g, timers, target.getEntityWorld().getTime());
    }

    public static HudPart.Box health(DrawContext g, String hp) {
        var font = MinecraftClient.getInstance().textRenderer;
        int width = font.getWidth(hp);
        var box = HudPart.HEALTH.place(g, (g.getScaledWindowWidth()-width)/2,
            g.getScaledWindowHeight()/2+16, width, font.fontHeight);
        box.push(g);
        g.drawTextWithShadow(font, hp, 0, 0, 0xffff7676);
        g.getMatrices().popMatrix();
        return box;
    }

    static HudPart.Box timers(DrawContext g, List<Long> timers, long now) {
        var font = MinecraftClient.getInstance().textRenderer;
        int width = 0;
        for (long t : timers) if (t/8 > now) width += 21 + font.getWidth(time(t/8-now));
        if (width==0) return null;
        var box = HudPart.TIMERS.place(g, (g.getScaledWindowWidth()-width)/2-2,
            g.getScaledWindowHeight()/2+27, width, 15);
        box.push(g);
        int x = 2, y = 1;
        g.fill(x-2,y-1,x+width-2,y+14,0xa5080a1a);
        for (long t : timers) if (t/8 > now) {
            int id = (int)(t%8);
            String label = time(t/8-now);
            g.drawTexture(RenderPipelines.GUI_TEXTURED,sign(id),x,y,0,0,13,13,16,16,16,16);
            g.drawTextWithShadow(font,label,x+14,y+3,TINT[id]);
            x += 21 + font.getWidth(label);
        }
        g.getMatrices().popMatrix();
        return box;
    }

    private static String time(long ticks) {
        return Text.translatable("hud.caveborn.seconds",(ticks+19)/20).getString();
    }
}
