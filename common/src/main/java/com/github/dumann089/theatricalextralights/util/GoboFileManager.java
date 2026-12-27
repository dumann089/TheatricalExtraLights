package com.github.dumann089.theatricalextralights.util;

import dev.architectury.platform.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class GoboFileManager {

    // --- CARPETA LOCAL (config/gobos) ---
    public static File getLocalConfigDir() {
        Path configPath = Platform.getConfigFolder();
        File dir = configPath.resolve("gobos").toFile();
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static byte[] readLocalGobo(String fileName) {
        return read(getLocalConfigDir().toPath(), fileName);
    }

    // --- CARPETA DEL MUNDO (Aislada por servidor) ---
    public static File getServerWorldDir(MinecraftServer server) {
        if (server == null) return null;
        Path worldPath = server.getWorldPath(LevelResource.ROOT);
        File dir = worldPath.resolve("theatrical_gobos").toFile();
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /** Returns false, and writes nothing, when the name or the content is refused. */
    public static boolean saveToServerWorld(MinecraftServer server, String fileName, byte[] data) {
        File dir = getServerWorldDir(server);
        return dir != null && write(dir.toPath(), fileName, data);
    }

    public static byte[] readFromServerWorld(MinecraftServer server, String fileName) {
        File dir = getServerWorldDir(server);
        return dir == null ? new byte[0] : read(dir.toPath(), fileName);
    }

    static boolean write(Path dir, String fileName, byte[] data) {
        Path file = GoboFileRules.resolve(dir, fileName);
        if (file == null || !GoboFileRules.isPng(data)) return false;
        try {
            Files.write(file, data);
            return true;
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }

    static byte[] read(Path dir, String fileName) {
        Path file = GoboFileRules.resolve(dir, fileName);
        if (file == null || !Files.isRegularFile(file)) return new byte[0];
        try {
            if (Files.size(file) <= GoboFileRules.MAX_FILE_BYTES) return Files.readAllBytes(file);
        } catch (IOException e) { e.printStackTrace(); }
        return new byte[0];
    }
}