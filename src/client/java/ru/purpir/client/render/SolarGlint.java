package ru.purpir.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Identifier;
import ru.purpir.Caveborn;

public final class SolarGlint {
    public static final RenderStateDataKey<Boolean> INFUSED = RenderStateDataKey.create();

    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder(
            RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
        .withLocation(Identifier.of(Caveborn.MOD_ID, "pipeline/solar_glint"))
        .withVertexShader("core/glint")
        .withFragmentShader(Identifier.of(Caveborn.MOD_ID, "core/solar_glint"))
        .withSampler("Sampler0")
        .withDepthWrite(false)
        .withCull(false)
        .withDepthTestFunction(DepthTestFunction.EQUAL_DEPTH_TEST)
        .withBlend(BlendFunction.GLINT)
        .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
        .build());

    public static final RenderLayer ITEM = layer("solar_glint", RenderPhase.GLINT_TEXTURING, false);
    public static final RenderLayer TRANSLUCENT = layer("solar_glint_translucent", RenderPhase.GLINT_TEXTURING, true);
    public static final RenderLayer ENTITY = layer("solar_entity_glint", RenderPhase.ENTITY_GLINT_TEXTURING, false);

    private SolarGlint() {}

    private static RenderLayer layer(String name, RenderPhase.Texturing texturing, boolean translucent) {
        var phases = RenderLayer.MultiPhaseParameters.builder()
            .texture(new RenderPhase.Texture(ItemRenderer.ITEM_ENCHANTMENT_GLINT, false))
            .texturing(texturing);
        if (translucent) phases.target(RenderPhase.ITEM_ENTITY_TARGET);
        return RenderLayer.of(name, 1536, PIPELINE, phases.build(false));
    }

    public static RenderLayer forLayer(RenderLayer vanilla) {
        if (vanilla == RenderLayer.getGlint()) return ITEM;
        if (vanilla == RenderLayer.getGlintTranslucent()) return TRANSLUCENT;
        if (vanilla == RenderLayer.getEntityGlint()) return ENTITY;
        return null;
    }
}
