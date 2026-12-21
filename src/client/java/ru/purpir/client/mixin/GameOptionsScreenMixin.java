package ru.purpir.client.mixin;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.DirectionalLayoutWidget;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ru.purpir.client.screen.HudEditorScreen;

@Mixin(GameOptionsScreen.class)
abstract class GameOptionsScreenMixin extends Screen {
    protected GameOptionsScreenMixin(Text title) {
        super(title);
    }

    @ModifyArg(method = "initFooter", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/widget/ThreePartsLayoutWidget;addFooter(Lnet/minecraft/client/gui/widget/Widget;)Lnet/minecraft/client/gui/widget/Widget;"))
    private Widget caveborn$addHudEditor(Widget widget) {
        if (!((Screen) this instanceof VideoOptionsScreen) || !(widget instanceof ButtonWidget done)) return widget;
        var row = DirectionalLayoutWidget.horizontal().spacing(10);
        row.add(ButtonWidget.builder(Text.translatable("options.caveborn.interface"),
            button -> client.setScreen(new HudEditorScreen(this))).width(150).build());
        done.setWidth(150);
        row.add(done);
        return row;
    }
}
