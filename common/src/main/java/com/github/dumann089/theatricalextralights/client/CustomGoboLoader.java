package com.github.dumann089.theatricalextralights.client;

import com.github.dumann089.theatricalextralights.net.ModNetworking;
import com.github.dumann089.theatricalextralights.util.GoboFileManager;
import com.github.dumann089.theatricalextralights.util.GoboFileRules;
import com.github.dumann089.theatricalextralights.util.GoboTransfer;
import com.mojang.blaze3d.platform.NativeImage;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class CustomGoboLoader {

    private static final Map<String, ResourceLocation> LOADED_GOBOS =
            new HashMap<>();

    private static final Map<ResourceLocation, NativeImage> LOADED_IMAGES =
            new HashMap<>();

    private static final Set<String> REQUESTED_GOBOS =
            new HashSet<>();

    public static ResourceLocation getOrCreateCustomGobo(
            String fileName
    ) {

        if (fileName == null || fileName.isEmpty()) {
            return null;
        }

        if (LOADED_GOBOS.containsKey(fileName)) {
            return LOADED_GOBOS.get(fileName);
        }

        Path localPath =
                GoboFileRules.resolve(
                        GoboFileManager.getLocalConfigDir().toPath(),
                        fileName
                );

        if (localPath == null) {
            return null;
        }

        File localFile = localPath.toFile();

        if (localFile.exists()) {

            try (InputStream stream =
                         new FileInputStream(localFile)) {

                return registerImageToRAM(
                        fileName,
                        NativeImage.read(stream)
                );

            } catch (Exception e) {

                e.printStackTrace();
            }
        }

        if (!REQUESTED_GOBOS.contains(fileName)) {

            FriendlyByteBuf buf =
                    new FriendlyByteBuf(
                            Unpooled.buffer()
                    );

            buf.writeUtf(fileName);

            NetworkManager.sendToServer(
                    ModNetworking.REQUEST_GOBO,
                    buf
            );

            REQUESTED_GOBOS.add(fileName);
        }

        return null;
    }

    /** The file that the server is sending. */
    private static final GoboTransfer DOWNLOAD = new GoboTransfer();

    /** Keeps a piece and returns the whole file with the last one, null before that or when it is refused. */
    public static byte[] collectChunk(String fileName, int totalChunks, int chunkIndex, byte[] chunkData) {
        if (!GoboFileRules.isValidName(fileName)) {
            DOWNLOAD.clear();
            return null;
        }
        return DOWNLOAD.accept(fileName, totalChunks, chunkIndex, chunkData);
    }

    public static void receiveBytesFromServer(
            String fileName,
            byte[] data
    ) {

        // An older gobo may be another kind of image with a .png name: only a PNG can be judged here.
        if (GoboFileRules.hasPngSignature(data) && !GoboFileRules.isPng(data)) {
            LOADED_GOBOS.put(fileName, null);
            return;
        }

        try (ByteArrayInputStream stream =
                     new ByteArrayInputStream(data)) {

            registerImageToRAM(
                    fileName,
                    NativeImage.read(stream)
            );

        } catch (Exception e) {

            e.printStackTrace();

            LOADED_GOBOS.put(
                    fileName,
                    null
            );
        }
    }

    private static ResourceLocation registerImageToRAM(
            String fileName,
            NativeImage img
    ) {

        DynamicTexture tex =
                new DynamicTexture(img);

        String cleanName =
                fileName
                        .toLowerCase()
                        .replace(".png", "")
                        .replaceAll(
                                "[^a-z0-9_.-]",
                                "_"
                        );

        ResourceLocation rl =
                new ResourceLocation(
                        "theatricalextralights",
                        "custom_gobo_" + cleanName
                );

        Minecraft.getInstance()
                .getTextureManager()
                .register(
                        rl,
                        tex
                );

        LOADED_GOBOS.put(
                fileName,
                rl
        );

        /*
         * IMPORTANTE:
         * Guardamos la misma imagen asociada
         * al ResourceLocation.
         */
        LOADED_IMAGES.put(
                rl,
                img
        );

        return rl;
    }

    public static NativeImage getImage(
            ResourceLocation location
    ) {

        return LOADED_IMAGES.get(location);
    }

    public static boolean isCustomGobo(
            ResourceLocation location
    ) {

        return location != null &&
                LOADED_IMAGES.containsKey(location);
    }

    public static void clearCache() {

        LOADED_GOBOS.clear();
        LOADED_IMAGES.clear();
        REQUESTED_GOBOS.clear();
        DOWNLOAD.clear();
    }
}