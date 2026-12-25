package com.github.dumann089.theatricalextralights.client.forge;

import com.github.dumann089.theatricalextralights.TheatricalExtraLightsClient;
import com.github.dumann089.theatricalextralights.client.ConfettiCannonClientSetup;
import com.github.dumann089.theatricalextralights.client.ModKeybinds;
import com.github.dumann089.theatricalextralights.client.ModShaders;
import com.github.dumann089.theatricalextralights.client.gui.ExtraLightsSettingsScreen;
import com.github.dumann089.theatricalextralights.client.render.beam.raymarch.SceneDepthCopy;
import com.github.dumann089.theatricalextralights.client.render.laser.LaserRaymarchRenderer;
import com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;
import com.github.dumann089.theatricalextralights.client.entities.BroadcastCameraEntityRenderer;
import com.github.dumann089.theatricalextralights.client.entities.JibCameraEntityRenderer;
import com.github.dumann089.theatricalextralights.client.entities.ShoulderCameraEntityRenderer;
import com.github.dumann089.theatricalextralights.client.entities.FireworkRocketRenderer;
import com.github.dumann089.theatricalextralights.entities.ModEntities;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.io.IOException;

/**
 * Glue de cliente para Forge.
 *
 * <p>Esta clase toca eventos que sólo existen en el cliente (por ejemplo
 * {@link RegisterParticleProvidersEvent}, cuyo constructor referencia
 * {@code ParticleEngine}), así que NO debe cargarse en un servidor dedicado:
 * el RuntimeDistCleaner de Forge lanzaría
 * "Attempted to load class ... for invalid dist DEDICATED_SERVER" y el mod
 * fallaría al construirse. Sólo se referencia desde
 * {@code TheatricalExtraLightsForge} dentro de una comprobación de dist.
 *
 * <p>C'est le seul point d'entree client Forge : pas de seconde classe annotee
 * {@code @Mod.EventBusSubscriber}, sinon {@link TheatricalExtraLightsClient#init()} tourne deux
 * fois (raccourcis, recepteurs reseau et DAC Ether Dream enregistres en double).
 */
public final class TheatricalExtraLightsForgeClient {

    private TheatricalExtraLightsForgeClient() {
    }

    public static void register(IEventBus modEventBus) {
        // Avant RegisterKeyMappingsEvent : Architectury met la touche en file pour l'evenement au
        // lieu de l'enregistrer apres coup avec un avertissement.
        ModKeybinds.register();
        modEventBus.addListener(TheatricalExtraLightsForgeClient::clientSetup);

        // RegisterClientCommandsEvent et RenderLevelStageEvent sont diffuses sur le bus Forge,
        // pas sur le bus du mod.
        MinecraftForge.EVENT_BUS.addListener(SettingsCommandForge::register);
        MinecraftForge.EVENT_BUS.addListener(TheatricalExtraLightsForgeClient::onRenderLevelStage);

        // Registramos el evento para cargar nuestros Shaders de GPU
        modEventBus.addListener(TheatricalExtraLightsForgeClient::registerShaders);

        // Registro nativo Forge del renderer del firework
        modEventBus.addListener(TheatricalExtraLightsForgeClient::registerEntityRenderers);
        modEventBus.addListener(TheatricalExtraLightsForgeClient::registerLayerDefinitions);
        modEventBus.addListener(TheatricalExtraLightsForgeClient::registerParticleProviders);
    }

    private static void registerParticleProviders(final RegisterParticleProvidersEvent event) {
        ModParticleClientImpl.registerForgeProviders(event);
    }

    private static void registerLayerDefinitions(final EntityRenderersEvent.RegisterLayerDefinitions event) {
        ConfettiCannonClientSetup.registerModelLayer(event::registerLayerDefinition);
    }

    private static void registerEntityRenderers(final EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.FIREWORK_ROCKET.get(), FireworkRocketRenderer::new);
        // Tem que ser aqui: no Forge este evento dispara antes do FMLClientSetupEvent (onde roda
        // TheatricalExtraLightsClient.init()), então o registro do Architectury chegaria tarde.
        event.registerEntityRenderer(ModEntities.BROADCAST_CAMERA.get(), BroadcastCameraEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.JIB_CAMERA.get(), JibCameraEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.SHOULDER_CAMERA.get(), ShoulderCameraEntityRenderer::new);
    }


    private static void clientSetup(final FMLClientSetupEvent event) {
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (minecraft, parent) -> new ExtraLightsSettingsScreen(parent))
        );

        event.enqueueWork(() -> {
            TheatricalExtraLightsClient.init();
        });
    }


    /**
     * Copie la profondeur juste apres les block entities, avant le translucide et les particules,
     * pour les moteurs raymarch (faisceaux et laser). Pendant de BEFORE_BLOCK_OUTLINE cote Fabric.
     */
    private static void onRenderLevelStage(final RenderLevelStageEvent event) {

        // O público é opaco: entra na cena junto das entidades, ANTES de beams, lasers e lens flares.
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpu.render(
                    event.getPoseStack(), event.getProjectionMatrix(), event.getCamera());
            return;
        }

        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }

        // antes da cópia de profundidade, para o raymarch parar no público
        com.github.dumann089.theatricalextralights.client.crowd.CrowdBatch.flush(
                Minecraft.getInstance().renderBuffers().bufferSource());

        boolean raymarch = TheatricalExtraLightsConfig.isRaymarchEngine()
                && ModShaders.canUseRaymarch();

        boolean laser =
                LaserRaymarchRenderer.isAvailable();

        if (!raymarch && !laser) {
            return;
        }

        SceneDepthCopy.flushOpaqueAndCapture(
                Minecraft.getInstance().renderBuffers().bufferSource()
        );
    }

    private static void registerShaders(final RegisterShadersEvent event) {
        try {
            // 1. Shader Original del Gobo Projector
            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation("theatricalextralights", "gobo_projector"),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.goboProjectorShader = shader
            );

            // 2. NUEVO: Shader del Volumetric Beam
            // IMPORTANTE: Utiliza POSITION_COLOR_TEX porque enviamos coordenadas UV
            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation("theatricalextralights", "volumetric_beam"),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.volumetricBeamShader = shader
            );

            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation("theatricalextralights", "beam_raymarch"),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.beamRaymarchShader = shader
            );


            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation("theatricalextralights", "beam_texture_cone"),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.beamTextureConeShader = shader
            );

            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation(
                                    "theatricalextralights",
                                    "laser_raymarch"
                            ),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.laserRaymarchShader = shader
            );

            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation(
                                    "theatricalextralights",
                                    "glow_disc"
                            ),
                            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP
                    ),
                    shader -> ModShaders.glowDiscShader = shader
            );

            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation("theatricalextralights", "flame_volume"),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.flameVolumeShader = shader
            );

            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation("theatricalextralights", "flame_heat"),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.flameHeatShader = shader
            );
            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            new ResourceLocation("theatricalextralights", "co2_plume"),
                            DefaultVertexFormat.POSITION_COLOR_TEX
                    ),
                    shader -> ModShaders.co2PlumeShader = shader
            );
        } catch (IOException e) {
            throw new RuntimeException("Error cargando los shaders para Theatrical Extra Lights", e);
        }
    }
}
