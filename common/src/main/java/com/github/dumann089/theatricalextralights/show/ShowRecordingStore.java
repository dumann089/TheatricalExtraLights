
package com.github.dumann089.theatricalextralights.show;

import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

@Environment(EnvType.CLIENT)
public final class ShowRecordingStore {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String EXTENSION = ".telshow";

    private ShowRecordingStore() {
    }

    public static Path directory() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config")
                .resolve("theatricalextralights")
                .resolve("shows");
    }

    public static List<ShowRecording> list() {
        List<ShowRecording> result = new ArrayList<>();
        Path dir = directory();

        if (!Files.isDirectory(dir)) return result;

        try (Stream<Path> paths = Files.list(dir)) {
            for (Path path : (Iterable<Path>) paths::iterator) {
                String fileName = path.getFileName().toString();

                if (!isSafeFileName(fileName)) continue;

                ShowRecording recording = load(fileName);

                if (recording != null) {
                    result.add(recording);
                }
            }
        } catch (IOException e) {
            LOGGER.error("Could not list shows", e);
        }

        result.sort(Comparator.comparing(
                show -> show.name.toLowerCase(Locale.ROOT)
        ));

        return result;
    }

    public static void save(ShowRecording recording) throws IOException {
        if (recording == null || !recording.isValid()) {
            throw new IOException("Invalid show recording");
        }

        Path dir = directory();
        Files.createDirectories(dir);

        String fileName = recording.fileName;

        if (!isSafeFileName(fileName)) {
            String base = sanitize(recording.name);
            fileName = base + EXTENSION;

            int suffix = 2;

            while (Files.exists(dir.resolve(fileName))) {
                fileName = base + "-" + suffix++ + EXTENSION;
            }
        }

        byte[] data = recording.toCompressedBytes();

        if (data.length > ShowRecording.MAX_COMPRESSED_BYTES) {
            throw new IOException("Show is too large");
        }

        Path target = dir.resolve(fileName);
        Path temporary = dir.resolve(fileName + ".tmp");

        try {
            Files.write(temporary, data);

            try {
                Files.move(
                        temporary,
                        target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(
                        temporary,
                        target,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

            recording.fileName = fileName;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static ShowRecording load(String fileName) {
        if (!isSafeFileName(fileName)) return null;

        Path file = directory().resolve(fileName);

        if (!Files.isRegularFile(file)) return null;

        try {
            long size = Files.size(file);

            if (size <= 0 || size > ShowRecording.MAX_COMPRESSED_BYTES) {
                return null;
            }

            ShowRecording recording = ShowRecording.fromCompressedBytes(
                    Files.readAllBytes(file)
            );

            if (recording != null) {
                recording.fileName = fileName;
            }

            return recording;
        } catch (Exception e) {
            LOGGER.warn("Could not load show {}", fileName, e);
            return null;
        }
    }

    public static boolean rename(String fileName, String newName) {
        if (!isSafeFileName(fileName) || newName == null || newName.isBlank()) {
            return false;
        }

        String clean = sanitize(newName);

        if (clean.length() > 48) {
            clean = clean.substring(0, 48).trim();
        }

        ShowRecording recording = load(fileName);

        if (recording == null) return false;

        recording.name = clean;

        try {
            save(recording);
            return true;
        } catch (IOException e) {
            LOGGER.error("Could not rename show {}", fileName, e);
            return false;
        }
    }

    public static void delete(String fileName) {
        if (!isSafeFileName(fileName)) return;

        try {
            Files.deleteIfExists(directory().resolve(fileName));
        } catch (IOException e) {
            LOGGER.error("Could not delete show {}", fileName, e);
        }
    }

    public static void openDirectory() {
        try {
            Path dir = directory();
            Files.createDirectories(dir);
            Util.getPlatform().openFile(dir.toFile());
        } catch (Exception e) {
            LOGGER.error("Could not open show directory", e);
        }
    }

    private static boolean isSafeFileName(String fileName) {
        return fileName != null
                && fileName.endsWith(EXTENSION)
                && !fileName.contains("/")
                && !fileName.contains("\\")
                && fileName.length() <= 100;
    }

    private static String sanitize(String name) {
        String clean = name == null ? "" : name.trim();
        clean = clean.replaceAll("[^A-Za-z0-9 _.-]", "_");
        clean = clean.replaceAll("\\s+", " ").trim();

        if (clean.isBlank()) clean = "Show";
        if (clean.length() > 48) clean = clean.substring(0, 48).trim();

        return clean;
    }
}