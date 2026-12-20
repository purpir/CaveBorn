package ru.purpir.client.city;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.util.Identifier;
import ru.purpir.entity.SolarPhantom;

final class DoubleRenderer extends MobEntityRenderer<SolarPhantom, PlayerEntityRenderState, PlayerEntityModel> {
    DoubleRenderer(EntityRendererFactory.Context context) {
        super(context, new PlayerEntityModel(context.getPart(EntityModelLayers.PLAYER), false), .2f);
    }

    @Override public PlayerEntityRenderState createRenderState() { return new PlayerEntityRenderState(); }

    @Override public Identifier getTexture(PlayerEntityRenderState state) {
        return state.skinTextures.body().texturePath();
    }

    @Override protected int getMixColor(PlayerEntityRenderState state) { return 0x99a7edff; }

    @Override protected RenderLayer getRenderLayer(PlayerEntityRenderState state, boolean visible, boolean translucent, boolean outline) {
        return RenderLayer.getEntityTranslucent(getTexture(state));
    }

    @Override public void updateRenderState(SolarPhantom mob, PlayerEntityRenderState state, float delta) {
        super.updateRenderState(mob, state, delta);
        var source = mob.getEntityWorld().getEntityById(mob.ownerId());
        var player = source instanceof AbstractClientPlayerEntity owner ? owner : MinecraftClient.getInstance().player;
        if (player != null) state.skinTextures = player.getSkin();
        state.hatVisible = state.jacketVisible = state.leftPantsLegVisible = state.rightPantsLegVisible = true;
        state.leftSleeveVisible = state.rightSleeveVisible = true;
    }
}
