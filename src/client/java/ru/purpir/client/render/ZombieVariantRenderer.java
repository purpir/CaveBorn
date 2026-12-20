package ru.purpir.client.render;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ZombieEntityRenderer;
import net.minecraft.client.render.entity.state.ZombieEntityRenderState;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;

public class ZombieVariantRenderer extends ZombieEntityRenderer {
    private final Identifier texture;

    public ZombieVariantRenderer(EntityRendererFactory.Context context, String name) {
        super(context);
        texture = Identifier.of(Caveborn.MOD_ID, "textures/entity/" + name + ".png");
    }

    @Override
    public Identifier getTexture(ZombieEntityRenderState state) {
        return texture;
    }
}
