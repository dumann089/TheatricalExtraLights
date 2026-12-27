
package com.github.dumann089.theatricalextralights.client;

import com.github.dumann089.theatricalextralights.blockentities.RollCurtainBlockEntity;
import com.github.dumann089.theatricalextralights.net.RollCurtainNetwork;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class RollCurtainTextureCache {
    private static final int MAX_DIMENSION = 8192;
    private static final long MAX_IMAGE_PIXELS = 32_000_000L;
    private static final long REQUEST_RETRY_MS = 10_000L;

    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();
    private static final Map<String, Float> IMAGE_ASPECTS = new HashMap<>();
    private static final Map<String, Long> REQUESTED_AT = new HashMap<>();

    private static ClientLevel cachedLevel;

    private RollCurtainTextureCache() {
    }

    private static void checkWorld() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel currentLevel = minecraft.level;

        if (currentLevel == cachedLevel) {
            return;
        }

        for (ResourceLocation texture : TEXTURES.values()) {
            minecraft.getTextureManager().release(texture);
        }

        TEXTURES.clear();
        IMAGE_ASPECTS.clear();
        REQUESTED_AT.clear();

        RollCurtainNetwork.clearClientDownloads();
        cachedLevel = currentLevel;
    }

    public static ResourceLocation getOrRequest(
            String filename,
            net.minecraft.core.BlockPos pos
    ) {
        checkWorld();

        if (!RollCurtainBlockEntity.isValidImageName(filename)) {
            return null;
        }

        ResourceLocation texture = TEXTURES.get(filename);

        if (texture != null) {
            return texture;
        }

        long now = System.currentTimeMillis();
        Long lastRequested = REQUESTED_AT.get(filename);

        if (lastRequested == null || now - lastRequested >= REQUEST_RETRY_MS) {
            REQUESTED_AT.put(filename, now);
            RollCurtainNetwork.requestImage(pos, filename);
        }

        return null;
    }

    public static float getAspect(String filename) {
        checkWorld();
        return IMAGE_ASPECTS.getOrDefault(filename, 1.0F);
    }

    /** A piece of the image has arrived: no need to ask again while the others follow. */
    public static void markReceiving(String filename) {
        REQUESTED_AT.put(filename, System.currentTimeMillis());
    }

    public static void markRequestFailed(String filename) {
        checkWorld();

        if (filename != null) {
            REQUESTED_AT.put(filename, System.currentTimeMillis());
        }
    }

    public static void acceptImage(String filename, byte[] data) {
        checkWorld();

        if (Minecraft.getInstance().level == null
                || !RollCurtainBlockEntity.isValidImageName(filename)
                || data == null
                || data.length < 8
                || data.length > RollCurtainNetwork.MAX_IMAGE_BYTES) {
            markRequestFailed(filename);
            return;
        }

        NativeImage image;

        try {
            image = NativeImage.read(new ByteArrayInputStream(data));
        } catch (IOException | RuntimeException exception) {
            markRequestFailed(filename);
            return;
        }

        int imageWidth = image.getWidth();
        int imageHeight = image.getHeight();

        long pixelCount = (long) imageWidth * imageHeight;

        if (imageWidth <= 0
                || imageHeight <= 0
                || imageWidth > MAX_DIMENSION
                || imageHeight > MAX_DIMENSION
                || pixelCount > MAX_IMAGE_PIXELS) {
            image.close();
            markRequestFailed(filename);
            return;
        }

        ResourceLocation id = new ResourceLocation(
                "theatricalextralights",
                "roll_curtain/" + filename.toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9_.-]", "_")
        );

        Minecraft minecraft = Minecraft.getInstance();

        ResourceLocation oldTexture = TEXTURES.remove(filename);

        if (oldTexture != null) {
            minecraft.getTextureManager().release(oldTexture);
        }

        DynamicTexture dynamicTexture = new DynamicTexture(image);

        minecraft.getTextureManager().register(id, dynamicTexture);
        dynamicTexture.setFilter(true, false);

        TEXTURES.put(filename, id);
        IMAGE_ASPECTS.put(filename, imageWidth / (float) imageHeight);
        REQUESTED_AT.remove(filename);
    }
}
