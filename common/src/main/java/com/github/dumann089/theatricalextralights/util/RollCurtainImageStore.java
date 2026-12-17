
package com.github.dumann089.theatricalextralights.util;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.regex.Pattern;

public final class RollCurtainImageStore {
    public static final int MAX_IMAGE_BYTES = 32 * 1024 * 1024;

    private static final Pattern VALID_NAME =
            Pattern.compile("[A-Za-z0-9_.-]{1,128}\\.png");

    private RollCurtainImageStore() {
    }

    public static boolean isValidName(String filename) {
        return filename != null && VALID_NAME.matcher(filename).matches();
    }

    public static Path getDirectory(MinecraftServer server) throws IOException {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT).normalize();
        Path directory = worldRoot.resolve("theatrical_roll_curtains").normalize();

        if (!directory.startsWith(worldRoot)) {
            throw new IOException("Invalid curtain image directory");
        }

        Files.createDirectories(directory);
        return directory;
    }

    private static Path resolve(MinecraftServer server, String filename) throws IOException {
        if (!isValidName(filename)) {
            throw new IOException("Invalid curtain image filename");
        }

        Path directory = getDirectory(server);
        Path file = directory.resolve(filename).normalize();

        if (!file.startsWith(directory)) {
            throw new IOException("Invalid curtain image path");
        }

        return file;
    }

    public static boolean save(MinecraftServer server, String filename, byte[] data) {
        if (server == null
                || data == null
                || data.length < 8
                || data.length > MAX_IMAGE_BYTES
                || !isValidPng(data)) {
            return false;
        }

        Path temporaryFile = null;

        try {
            Path destination = resolve(server, filename);
            temporaryFile = destination.resolveSibling(filename + ".tmp");

            Files.write(
                    temporaryFile,
                    data,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            );

            try {
                Files.move(
                        temporaryFile,
                        destination,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(
                        temporaryFile,
                        destination,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

            return true;
        } catch (IOException exception) {
            if (temporaryFile != null) {
                try {
                    Files.deleteIfExists(temporaryFile);
                } catch (IOException ignored) {
                }
            }

            return false;
        }
    }

    public static byte[] read(MinecraftServer server, String filename) {
        if (server == null || !isValidName(filename)) {
            return new byte[0];
        }

        try {
            Path file = resolve(server, filename);

            if (!Files.isRegularFile(file)) {
                return new byte[0];
            }

            long size = Files.size(file);

            if (size < 8 || size > MAX_IMAGE_BYTES) {
                return new byte[0];
            }

            byte[] data = Files.readAllBytes(file);
            return isValidPng(data) ? data : new byte[0];
        } catch (IOException exception) {
            return new byte[0];
        }
    }

    public static boolean exists(MinecraftServer server, String filename) {
        if (server == null || !isValidName(filename)) {
            return false;
        }

        try {
            return Files.isRegularFile(resolve(server, filename));
        } catch (IOException exception) {
            return false;
        }
    }

    private static boolean isValidPng(byte[] data) {
        return data != null
                && data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A;
    }
}
