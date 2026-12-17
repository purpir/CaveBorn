package ru.purpir.client.mixin;

import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.DirectionalLayoutWidget;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import ru.purpir.client.screen.BestiaryScreen;
import ru.purpir.client.screen.widget.BestiaryButton;

@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
    @Shadow @Final private static Text OPTIONS_TEXT;

    protected GameMenuScreenMixin(Text title) {
        super(title);
    }

    @ModifyArg(method = "initWidgets", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/widget/GridWidget$Adder;add(Lnet/minecraft/client/gui/widget/Widget;)Lnet/minecraft/client/gui/widget/Widget;"))
    private Widget caveborn$addBestiaryButton(Widget widget) {
        if (!(widget instanceof ButtonWidget options) || !OPTIONS_TEXT.equals(options.getMessage())) {
            return widget;
        }

        // Keep both buttons in the original grid cell so the menu positions them together.
        int gap = 4;
        int size = options.getHeight();
        DirectionalLayoutWidget row = DirectionalLayoutWidget.horizontal().spacing(gap);
        options.setWidth(options.getWidth() - size - gap);
        row.add(options);
        row.add(new BestiaryButton(size, button -> client.setScreen(new BestiaryScreen(this))));
        return row;
    }
}
