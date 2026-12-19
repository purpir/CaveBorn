package ru.purpir.client.render;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ZombieEntityRenderer;
import net.minecraft.client.render.entity.state.ZombieEntityRenderState;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;

public class FrostwalkerRenderer extends ZombieEntityRenderer {
    private static final Identifier TEXTURE = Identifier.of(Caveborn.MOD_ID, "textures/entity/frostwalker.png");

    public FrostwalkerRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public Identifier getTexture(ZombieEntityRenderState state) {
        return TEXTURE;
    }
}
