package com.github.dumann089.theatricalextralights.fabric;

import com.github.dumann089.theatricalextralights.TheatricalExtraLightsClient;
import com.github.dumann089.theatricalextralights.client.ConfettiCannonItemRenderer;
import com.github.dumann089.theatricalextralights.client.LensRenderTypes;
import com.github.dumann089.theatricalextralights.client.ModShaders;
import com.github.dumann089.theatricalextralights.client.firework.DetachedPyroSparks;
import com.github.dumann089.theatricalextralights.client.firework.FireworkRocketLateRender;
import com.github.dumann089.theatricalextralights.client.model.ConfettiCannonModel;
import com.github.dumann089.theatricalextralights.items.Items;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.imabad.theatrical.TheatricalClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

public class TheatricalExtraLightsClientFabric implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(
                ConfettiCannonModel.LAYER_LOCATION,
                ConfettiCannonModel::createBodyLayer
        );

        TheatricalExtraLightsClient.init();
        registerConfettiCannonItemRenderer();

        FollowspotCameraFabric.init();
        SettingsCommandFabric.init();

        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            Minecraft minecraft = Minecraft.getInstance();

            if (minecraft.level == null) {
                return;
            }

            TheatricalClient.renderWorldLast(
                    context.matrixStack(),
                    context.projectionMatrix(),
                    context.camera(),
                    context.tickDelta()
            );

            var buffers = minecraft.renderBuffers().bufferSource();

            DetachedPyroSparks.render(
                    context.matrixStack(),
                    buffers,
                    context.camera(),
                    context.tickDelta()
            );

            FireworkRocketLateRender.render(
                    context.matrixStack(),
                    buffers,
                    context.camera(),
                    context.tickDelta(),
                    context.frustum()
            );

            buffers.endBatch(LensRenderTypes.FLAME);

            buffers.endBatch(LensRenderTypes.LENS);
        });

        // O público é opaco: entra na cena antes de beams, lasers e lens flares.
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
                com.github.dumann089.theatricalextralights.client.crowd.gpu.CrowdGpu.render(
                        context.matrixStack(), context.projectionMatrix(), context.camera()));

        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, hitResult) -> {
            // antes da cópia de profundidade, para o raymarch parar no público
            com.github.dumann089.theatricalextralights.client.crowd.CrowdBatch.flush(
                    Minecraft.getInstance().renderBuffers().bufferSource());

            boolean raymarch = com.github.dumann089.theatricalextralights.config.TheatricalExtraLightsConfig.isRaymarchEngine()
                    && ModShaders.canUseRaymarch();
            boolean laser = com.github.dumann089.theatricalextralights.client.render.laser.LaserRaymarchRenderer.isAvailable();
            if (raymarch || laser) {
                // Geometrie opaque dans la profondeur, pas les quads de faisceau 2D.
                com.github.dumann089.theatricalextralights.client.render.beam.raymarch.SceneDepthCopy
                        .flushOpaqueAndCapture(Minecraft.getInstance().renderBuffers().bufferSource());
            }

            return true;
        });

        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(
                    new ResourceLocation(
                            "theatricalextralights",
                            "gobo_projector"
                    ),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.goboProjectorShader = shader
            );

            context.register(
                    new ResourceLocation(
                            "theatricalextralights",
                            "volumetric_beam"
                    ),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.volumetricBeamShader = shader
            );

            context.register(
                    new ResourceLocation(
                            "theatricalextralights",
                            "beam_raymarch"
                    ),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.beamRaymarchShader = shader
            );

            context.register(
                    new ResourceLocation("theatricalextralights", "beam_texture_cone"),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.beamTextureConeShader = shader
            );

            context.register(
                    new ResourceLocation(
                            "theatricalextralights",
                            "laser_raymarch"
                    ),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.laserRaymarchShader = shader
            );

            context.register(
                    new ResourceLocation(
                            "theatricalextralights",
                            "glow_disc"
                    ),
                    DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    shader -> ModShaders.glowDiscShader = shader
            );

            context.register(
                    new ResourceLocation("theatricalextralights", "flame_volume"),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.flameVolumeShader = shader
            );

            context.register(
                    new ResourceLocation("theatricalextralights", "flame_heat"),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.flameHeatShader = shader
            );

            context.register(
                    new ResourceLocation("theatricalextralights", "co2_plume"),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    shader -> ModShaders.co2PlumeShader = shader
            );
        });
    }

    private void registerConfettiCannonItemRenderer() {
        BuiltinItemRendererRegistry.INSTANCE.register(
                Items.CONFETTI_CANNON.get(),
                (stack, displayContext, poseStack, buffer, packedLight, packedOverlay) ->
                        getConfettiCannonItemRenderer().renderByItem(
                                stack,
                                displayContext,
                                poseStack,
                                buffer,
                                packedLight,
                                packedOverlay
                        )
        );
    }

    private ConfettiCannonItemRenderer confettiCannonItemRenderer;

    private ConfettiCannonItemRenderer getConfettiCannonItemRenderer() {
        if (confettiCannonItemRenderer == null) {
            Minecraft minecraft = Minecraft.getInstance();

            confettiCannonItemRenderer = new ConfettiCannonItemRenderer(
                    minecraft.getBlockEntityRenderDispatcher(),
                    minecraft.getEntityModels()
            );
        }

        return confettiCannonItemRenderer;
    }
}