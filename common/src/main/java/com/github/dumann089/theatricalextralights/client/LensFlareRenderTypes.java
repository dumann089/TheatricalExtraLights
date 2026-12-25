package com.github.dumann089.theatricalextralights.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Render types do lens flare: textura com alpha, blend aditivo (SRC_ALPHA, ONE), com depth test (oculto por blocos, entidades e qualquer coisa à frente)
 * (a oclusão é decidida por raycast em {@link LensFlareCompat}) e sem OutputState customizado,
 * para continuar desenhando no alvo que estiver ligado — o alvo do bloom do Shimmer, ou o
 * framebuffer principal quando o Shimmer não está presente.
 */
public final class LensFlareRenderTypes {
    private LensFlareRenderTypes() {}

    public static final ResourceLocation FLARE_TEXTURE =
            new ResourceLocation("theatricalextralights", "textures/misc/lens_flare.png");
    public static final ResourceLocation CORE_TEXTURE =
            new ResourceLocation("theatricalextralights", "textures/misc/lens_core.png");

    /** Estrela de 8 raios. */
    public static final RenderType FLARE = create("theatricalextralights_lens_flare", FLARE_TEXTURE);
    /** Miolo branco: disco radial suave. */
    public static final RenderType CORE = create("theatricalextralights_lens_core", CORE_TEXTURE);

    private static RenderType create(String name, ResourceLocation texture) {
        return RenderType.create(
                name,
                DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorTexShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false))
                        .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );
    }
}
