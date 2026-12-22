package ru.purpir.client.screen;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import ru.purpir.engineering.BenchHandler;

import static ru.purpir.engineering.Engineering.*;

public final class BenchScreen extends HandledScreen<BenchHandler> {
    private static final int GOLD=0xffffc572, MINT=0xff72edd2, INK=0xff0c151d, PALE=0xffdae8ea;
    private int selected;
    private Text hint;
    private int mx,my;

    public BenchScreen(BenchHandler handler,PlayerInventory inv,Text title) {
        super(handler,inv,title);
        backgroundWidth=250;
        backgroundHeight=216;
    }
    private static Text label(String id) { return Text.translatable("engineering.caveborn."+id); }
    private boolean over(int left,int top,int width,int height) {
        return mx>=left && mx<left+width && my>=top && my<top+height;
    }
    private void panel(DrawContext g,int left,int top,int width,int height,int border,int color) {
        g.fill(x+left,y+top,x+left+width,y+top+height,border);
        g.fill(x+left+1,y+top+1,x+left+width-1,y+top+height-1,color);
    }
    private void button(DrawContext g,int left,int top,int width,String key,boolean active) {
        boolean hover=over(left,top,width,18);
        panel(g,left,top,width,18,active ? hover ? 0xffffffff : MINT : 0xff455560,
            active ? hover ? 0xff32746c : 0xff1a4946 : 0xff25313d);
        g.drawCenteredTextWithShadow(textRenderer,label(key),x+left+width/2,y+top+5,active ? 0xffffffff : 0xff9aa9ae);
    }

    private boolean canInstall() {
        var item=PLANS.get(selected).result();
        return MODULES.contains(item) && !handler.weapon().isEmpty() && installed(handler.weapon())!=item && handler.count(item)>0;
    }
    @Override protected void drawBackground(DrawContext g,float delta,int mouseX,int mouseY) {
        mx=mouseX-x;
        my=mouseY-y;
        hint=null;
        panel(g,0,0,250,216,INK,0xffa26d48);
        g.fillGradient(x+2,y+2,x+248,y+214,0xff253744,0xff111e2a);
        g.drawCenteredTextWithShadow(textRenderer,title,x+125,y+7,GOLD);
        for (int i=0;i<PLANS.size();i++) {
            var result=PLANS.get(i).result();
            int left=8+i*23+(i>=6 ? 6 : 0);
            boolean hover=over(left,21,21,21);
            panel(g,left,21,21,21,hover ? -1 : i==selected ? GOLD : i>=6 ? 0xff47867f : 0xff536c7c,
                i==selected ? 0xff634634 : INK);
            g.drawItem(new ItemStack(result),x+left+3,y+24);
            if (hover) hint=result.getName();
        }
        var recipe=PLANS.get(selected);
        panel(g,7,46,236,66,0xff435868,INK);
        g.drawCenteredTextWithShadow(textRenderer,recipe.result().getName(),x+125,y+50,PALE);
        int left=125-recipe.parts().size()*18;
        for (var part:recipe.parts()) {
            int amount=handler.count(part.item());
            g.drawItem(part.stack(),x+left+10,y+61);
            g.drawCenteredTextWithShadow(textRenderer,Math.min(amount,99)+"/"+part.count(),x+left+18,y+79,
                amount>=part.count() ? MINT : 0xffff907f);
            if (over(left,60,36,28)) hint=part.item().getName();
            left+=36;
        }
        boolean upgrade=MODULES.contains(recipe.result());
        button(g,upgrade ? 16 : 72,90,106,"craft",handler.available(recipe));
        if (upgrade) {
            button(g,128,90,106,"install",canInstall());
            if (over(128,90,106,18)) hint=label("install_hint");
        }
        g.drawText(textRenderer,playerInventoryTitle,x+10,y+118,PALE,false);
        g.drawCenteredTextWithShadow(textRenderer,label("weapon"),x+211,y+118,GOLD);
        for (var slot:handler.slots) panel(g,slot.x-1,slot.y-1,18,18,slot.id==0 ? GOLD : 0xff465765,INK);
        var module=installed(handler.weapon());
        if (handler.weapon().isEmpty() && over(198,138,26,26)) hint=label("install_hint");
        g.drawCenteredTextWithShadow(textRenderer,"↓",x+211,y+132,MINT);
        if (module!=null) {
            g.drawItem(new ItemStack(module),x+203,y+166);
            if (over(202,165,18,18)) hint=module.getName();
        } else g.drawCenteredTextWithShadow(textRenderer,label("empty"),x+211,y+171,0xff97acba);
        button(g,181,189,60,"remove",module!=null);
    }

    @Override protected void drawForeground(DrawContext g,int mouseX,int mouseY) {}
    @Override public void render(DrawContext g,int mouseX,int mouseY,float delta) {
        super.render(g,mouseX,mouseY,delta);
        drawMouseoverTooltip(g,mouseX,mouseY);
        if (hint!=null && handler.getCursorStack().isEmpty()) g.drawTooltip(textRenderer,hint,mouseX,mouseY);
    }
    @Override public boolean mouseClicked(Click click,boolean twice) {
        mx=(int)click.x()-x;
        my=(int)click.y()-y;
        if (click.button()==0 && handler.getCursorStack().isEmpty()) {
            for (int i=0;i<PLANS.size();i++) {
                if (over(8+i*23+(i>=6 ? 6 : 0),21,21,21)) { selected=i; return true; }
            }
            var plan=PLANS.get(selected);
            boolean upgrade=MODULES.contains(plan.result());
            int id=-1;
            if (over(upgrade ? 16 : 72,90,106,18) && handler.available(plan)) id=selected;
            if (over(128,90,106,18) && canInstall()) id=BenchHandler.INSTALL+MODULES.indexOf(plan.result());
            if (over(181,189,60,18) && installed(handler.weapon())!=null) id=BenchHandler.REMOVE;
            if (id>=0) {
                client.interactionManager.clickButton(handler.syncId,id);
                return true;
            }
        }
        return super.mouseClicked(click,twice);
    }
}
