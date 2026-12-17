package com.github.dumann089.theatricalextralights.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.imabad.theatrical.compat.ModCompat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.util.HashMap;
import java.util.Map;

import static net.minecraft.client.renderer.RenderStateShard.CULL;

public class ModShaders {
    public static ShaderInstance goboProjectorShader;
    public static ShaderInstance volumetricBeamShader;
    public static ShaderInstance beamRaymarchShader;
    public static ShaderInstance laserRaymarchShader;
    public static ShaderInstance glowDiscShader;
    public static ShaderInstance flameVolumeShader;
    public static ShaderInstance flameHeatShader;
    public static ShaderInstance co2PlumeShader;
    public static ShaderInstance beamTextureConeShader;

    public static float configDensity = 0.15f;
    public static float configMaxAlpha = 0.25f;
    public static float currentFixtureIntensity = 1.0f;

    public static final RenderStateShard.ShaderStateShard GOBO_SHADER_STATE =
            new RenderStateShard.ShaderStateShard(() -> goboProjectorShader);

    public static final RenderStateShard.ShaderStateShard VOLUMETRIC_SHADER_STATE =
            new RenderStateShard.ShaderStateShard(() -> volumetricBeamShader);

    public static final RenderStateShard.ShaderStateShard RAYMARCH_SHADER_STATE =
            new RenderStateShard.ShaderStateShard(() -> beamRaymarchShader);

    public static final RenderStateShard.ShaderStateShard LASER_SHADER_STATE =
            new RenderStateShard.ShaderStateShard(() -> laserRaymarchShader);

    public static final RenderStateShard.ShaderStateShard CO2_PLUME_SHADER_STATE =
            new RenderStateShard.ShaderStateShard(() -> co2PlumeShader);

    public static final RenderStateShard.ShaderStateShard TEXTURE_CONE_SHADER_STATE =
            new RenderStateShard.ShaderStateShard(() -> beamTextureConeShader);


    public static boolean canUseTextureCone() {
        return beamTextureConeShader != null && !isIrisShaderpackActive();
    }


    protected static final RenderStateShard.CullStateShard FRONT_CULL = new RenderStateShard.CullStateShard(true) {
        @Override
        public void setupRenderState() {
            super.setupRenderState();
            org.lwjgl.opengl.GL11.glCullFace(org.lwjgl.opengl.GL11.GL_FRONT);
        }

        @Override
        public void clearRenderState() {
            org.lwjgl.opengl.GL11.glCullFace(org.lwjgl.opengl.GL11.GL_BACK);
            super.clearRenderState();
        }
    };


    /** Alpha premultiplie : la fumee couvre ce qui est derriere elle. */
    public static final RenderStateShard.TransparencyStateShard PREMULTIPLIED_TRANSPARENCY =
            new RenderStateShard.TransparencyStateShard("premultiplied_transparency", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(
                        GlStateManager.SourceFactor.ONE,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
                );
            }, () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    public static final RenderStateShard.TransparencyStateShard ADDITIVE_TRANSPARENCY =
            new RenderStateShard.TransparencyStateShard("additive_transparency", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(
                        GlStateManager.SourceFactor.SRC_ALPHA,
                        GlStateManager.DestFactor.ONE
                );
            }, () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    /**
     * Normal "over" alpha blending (dest*(1-a) + src*a), used only for the gobo projector.
     * ADDITIVE_TRANSPARENCY above just adds colour on top of whatever is already on screen, so in a
     * pitch-black room a fully-open gobo pixel (alpha ~1) only ever reaches LightColor*GoboBrightness -
     * it never actually overwrites the dark destination. DECAL_TRANSPARENCY instead replaces the
     * destination in proportion to alpha, so a fully-open gobo pixel (alpha -> 1) becomes exactly
     * LightColor, i.e. the surface reads as fully, brightly lit in the gobo's colour and shape, the
     * same way a real profile spot overpowers whatever a wall looked like before it was lit.
     */
    public static final RenderStateShard.TransparencyStateShard DECAL_TRANSPARENCY =
            new RenderStateShard.TransparencyStateShard("gobo_decal_transparency", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(
                        GlStateManager.SourceFactor.SRC_ALPHA,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
                );
            }, () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    public static final RenderStateShard.TransparencyStateShard PURE_ADDITIVE_TRANSPARENCY =
            new RenderStateShard.TransparencyStateShard("pure_additive_transparency", () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(
                        GlStateManager.SourceFactor.ONE,
                        GlStateManager.DestFactor.ONE
                );
            }, () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    public static final RenderStateShard.TexturingStateShard CLAMP_TEXTURING =
            new RenderStateShard.TexturingStateShard("clamp_texturing", () -> {
                RenderSystem.texParameter(
                        GL11.GL_TEXTURE_2D,
                        GL11.GL_TEXTURE_WRAP_S,
                        GL12.GL_CLAMP_TO_EDGE
                );
                RenderSystem.texParameter(
                        GL11.GL_TEXTURE_2D,
                        GL11.GL_TEXTURE_WRAP_T,
                        GL12.GL_CLAMP_TO_EDGE
                );
            }, () -> {
                RenderSystem.texParameter(
                        GL11.GL_TEXTURE_2D,
                        GL11.GL_TEXTURE_WRAP_S,
                        GL11.GL_REPEAT
                );
                RenderSystem.texParameter(
                        GL11.GL_TEXTURE_2D,
                        GL11.GL_TEXTURE_WRAP_T,
                        GL11.GL_REPEAT
                );
            });

    private static final Map<ResourceLocation, RenderType> RENDER_TYPE_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> VOLUMETRIC_TYPE_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> VOLUMETRIC_FALLBACK_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> GOBO_FALLBACK_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> RAYMARCH_TYPE_CACHE = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> TEXTURE_CONE_TYPE_CACHE = new HashMap<>();

    public static boolean isIrisShaderpackActive() {
        return IrisCompat.isShadersActive();
    }

    public static boolean canUseRaymarch() {
        boolean textureCone = com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.isTextureConeEngine();

        ShaderInstance shader = textureCone
                ? beamTextureConeShader
                : beamRaymarchShader;

        return shader != null && !isIrisShaderpackActive();
    }

    public static RenderType getTextureConeRenderType(ResourceLocation texture) {
        return TEXTURE_CONE_TYPE_CACHE.computeIfAbsent(texture, tex -> {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(TEXTURE_CONE_SHADER_STATE)
                    .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                    .setTransparencyState(PURE_ADDITIVE_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setCullState(FRONT_CULL) // <-- Cambiado de CULL a FRONT_CULL
                    .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false);

            return RenderType.create(
                    "beam_texture_cone",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    65536,
                    false,
                    true,
                    state
            );
        });
    }

    /** Le laser realiste partage les prerequis du raymarch : shader charge, pas d'Iris. */
    /**
     * Disques de lueur en un quad ({@code glow_disc}) : hors shaderpack seulement, Iris remplace
     * les shaders core et le chemin maille d'origine reste celui qu'il sait dessiner.
     */
    /** Flammes en volume : shader charge et pas de shaderpack (Iris remplace les shaders core). */
    public static boolean canUseFlames() {
        return flameVolumeShader != null && !isIrisShaderpackActive();
    }

    public static boolean canUseGlowDisc() {
        return glowDiscShader != null && !isIrisShaderpackActive();
    }

    public static boolean canUseLaserRaymarch() {
        return laserRaymarchShader != null && !isIrisShaderpackActive();
    }

    /** Le panache CO2 volumetrique partage les prerequis du raymarch : shader charge, pas d'Iris. */
    public static boolean canUseCo2Plume() {
        return co2PlumeShader != null && !isIrisShaderpackActive();
    }

    private static RenderType co2PlumeRenderType;

    /** Passe ecran du panache CO2 : premultiplie, profondeur lue dans le shader, boite proxy avec culling. */
    public static RenderType getCo2PlumeRenderType() {
        if (co2PlumeRenderType == null) {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(CO2_PLUME_SHADER_STATE)
                    .setTextureState(RenderStateShard.NO_TEXTURE)
                    .setTransparencyState(PREMULTIPLIED_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setCullState(CULL)
                    .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false);
            co2PlumeRenderType = RenderType.create(
                    "co2_plume",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    state
            );
        }
        return co2PlumeRenderType;
    }

    public static void updateRaymarchConfig() {
        if (beamRaymarchShader == null) {
            return;
        }

        configDensity = com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getVolumetricBeamDensity();
        configMaxAlpha = com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getVolumetricBeamMaxAlpha();

        ShaderInstance shader = beamRaymarchShader;

        if (shader.getUniform("Density") != null) {
            shader.getUniform("Density").set(configDensity);
        }

        if (shader.getUniform("MaxAlpha") != null) {
            shader.getUniform("MaxAlpha").set(configMaxAlpha);
        }

        if (shader.getUniform("Anisotropy") != null) {
            shader.getUniform("Anisotropy").set(
                    com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getRaymarchAnisotropy()
            );
        }

        if (shader.getUniform("DustAmount") != null) {
            shader.getUniform("DustAmount").set(
                    com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getRaymarchDustAmount()
            );
        }

        if (shader.getUniform("RaymarchSteps") != null) {
            shader.getUniform("RaymarchSteps").set(
                    com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getRaymarchSteps()
            );
        }

        if (shader.getUniform("MaxBeamsPerFrame") != null) {
            shader.getUniform("MaxBeamsPerFrame").set(
                    com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getRaymarchMaxBeamsPerFrame()
            );
        }

        if (shader.getUniform("BeamDistance") != null) {
            shader.getUniform("BeamDistance").set(
                    com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getVolumetricBeamDistance()
            );
        }

        if (shader.getUniform("Brightness") != null) {
            shader.getUniform("Brightness").set(
                    com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getVolumetricBeamBrightness()
            );
        }

        if (shader.getUniform("FadeLength") != null) {
            shader.getUniform("FadeLength").set(
                    com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.getVolumetricBeamFadeLength()
            );
        }
    }

    private static RenderType laserRaymarchRenderType;

    /**
     * Passe ecran du laser : additive pure, sans test de profondeur (l'occlusion vient du depth
     * copie dans le shader), sans culling (le quad est emis en coordonnees ecran).
     */
    public static RenderType getLaserRaymarchRenderType() {
        if (laserRaymarchRenderType == null) {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(LASER_SHADER_STATE)
                    .setTextureState(RenderStateShard.NO_TEXTURE)
                    .setTransparencyState(PURE_ADDITIVE_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false);
            laserRaymarchRenderType = RenderType.create(
                    "laser_raymarch",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    state
            );
        }
        return laserRaymarchRenderType;
    }

    public static RenderType getRaymarchRenderType(ResourceLocation texture) {
        return RAYMARCH_TYPE_CACHE.computeIfAbsent(texture, tex -> {
            RenderType.CompositeState state = RenderType.CompositeState.builder()
                    .setShaderState(RAYMARCH_SHADER_STATE)
                    .setTextureState(
                            new RenderStateShard.TextureStateShard(
                                    tex,
                                    false,
                                    false
                            )
                    )
                    .setTransparencyState(PURE_ADDITIVE_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setCullState(CULL)
                    .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false);

            return RenderType.create(
                    "beam_raymarch",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    65536,
                    false,
                    true,
                    state
            );
        });
    }

    /**
     * El gobo usa un ShaderInstance propio. Con Oculus Unlocked instalado en Forge 1.20.1,
     * ese shader puede ejecutarse aunque haya un shaderpack activo; por eso no se debe
     * cambiar al shader beacon solo por detectar Iris/Oculus.
     *
     * En Fabric/Iris sin una capa equivalente, este modo no garantiza compatibilidad.
     */
    public static RenderType getGoboRenderType(ResourceLocation texture) {
        if (ModCompat.SHIMMER) {
            return getGoboFallbackRenderType(texture);
        }

        return RENDER_TYPE_CACHE.computeIfAbsent(texture, tex -> {
            RenderType.CompositeState state =
                    RenderType.CompositeState.builder()
                            .setShaderState(GOBO_SHADER_STATE)
                            .setTextureState(
                                    new RenderStateShard.TextureStateShard(
                                            tex,
                                            false,
                                            false
                                    )
                            )
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                            .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false);

            return RenderType.create(
                    "gobo_projector",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    65536,
                    false,
                    true,
                    state
            );
        });
    }

    public static RenderType getGoboFallbackRenderType(ResourceLocation texture) {
        return GOBO_FALLBACK_CACHE.computeIfAbsent(texture, tex -> {
            RenderType.CompositeState state =
                    RenderType.CompositeState.builder()
                            .setShaderState(
                                    RenderStateShard.RENDERTYPE_BEACON_BEAM_SHADER
                            )
                            .setTextureState(
                                    new RenderStateShard.TextureStateShard(
                                            tex,
                                            false,
                                            false
                                    )
                            )
                            .setTexturingState(CLAMP_TEXTURING)
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setDepthTestState(
                                    new RenderStateShard.DepthTestStateShard(
                                            "lequal_depth",
                                            515
                                    )
                            )
                            .setCullState(
                                    new RenderStateShard.CullStateShard(false)
                            )
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false);

            return RenderType.create(
                    "gobo_projector_fallback",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    state
            );
        });
    }

    public static RenderType getVolumetricRenderType(ResourceLocation texture) {
        if (ModCompat.SHIMMER || isIrisShaderpackActive()) {
            return getVolumetricFallbackRenderType(texture);
        }

        return VOLUMETRIC_TYPE_CACHE.computeIfAbsent(texture, tex -> {
            RenderType.CompositeState state =
                    RenderType.CompositeState.builder()
                            .setShaderState(VOLUMETRIC_SHADER_STATE)
                            .setTextureState(
                                    new RenderStateShard.TextureStateShard(
                                            tex,
                                            false,
                                            false
                                    )
                            )
                            .setTexturingState(CLAMP_TEXTURING)
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setDepthTestState(
                                    new RenderStateShard.DepthTestStateShard(
                                            "lequal_depth",
                                            515
                                    )
                            )
                            .setCullState(
                                    new RenderStateShard.CullStateShard(false)
                            )
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false);

            return RenderType.create(
                    "volumetric_beam",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    65536,
                    false,
                    true,
                    state
            );
        });
    }

    public static RenderType getVolumetricFallbackRenderType(ResourceLocation texture) {
        return VOLUMETRIC_FALLBACK_CACHE.computeIfAbsent(texture, tex -> {
            RenderType.CompositeState state =
                    RenderType.CompositeState.builder()
                            .setShaderState(
                                    RenderStateShard.RENDERTYPE_BEACON_BEAM_SHADER
                            )
                            .setTextureState(
                                    new RenderStateShard.TextureStateShard(
                                            tex,
                                            false,
                                            false
                                    )
                            )
                            .setTexturingState(CLAMP_TEXTURING)
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setDepthTestState(
                                    new RenderStateShard.DepthTestStateShard(
                                            "lequal_depth",
                                            515
                                    )
                            )
                            .setCullState(
                                    new RenderStateShard.CullStateShard(false)
                            )
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false);

            return RenderType.create(
                    "volumetric_beam_fallback",
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    65536,
                    false,
                    true,
                    state
            );
        });
    }
}