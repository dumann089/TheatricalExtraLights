package com.github.dumann089.theatricalextralights.util;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a gobo file may be called and contain. The same rules hold on the server and on the client, for reading and
 * for writing: a name that comes from the network never reaches the disk without {@link #resolve}.
 */
public final class GoboFileRules {

    public static final int MAX_NAME_LENGTH = 255;
    public static final int MAX_FILE_BYTES = 16 * 1024 * 1024;
    public static final int CHUNK_BYTES = 20000;
    public static final int MAX_CHUNKS = (MAX_FILE_BYTES + CHUNK_BYTES - 1) / CHUNK_BYTES;
    public static final int MAX_SIDE = 8192;

    private static final String EXTENSION = ".png";

    /** Windows keeps these names for devices, whatever follows the first dot. */
    private static final Pattern DEVICE =
            Pattern.compile("CON|PRN|AUX|NUL|CONIN\\$|CONOUT\\$|(COM|LPT)[0-9\u00B9\u00B2\u00B3]");

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private GoboFileRules() {
    }

    /** A plain file name ending in .png. Accents, spaces and capitals are fine. */
    public static boolean isValidName(String name) {
        if (name == null || name.length() > MAX_NAME_LENGTH) {
            return false;
        }
        int stem = name.length() - EXTENSION.length();
        if (stem < 1 || !name.regionMatches(true, stem, EXTENSION, 0, EXTENSION.length())
                || name.substring(0, stem).isBlank() || name.contains("..")) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '/' || c == '\\' || c == ':' || Character.isISOControl(c)) {
                return false;
            }
        }
        String device = name.substring(0, name.indexOf('.')).stripTrailing().toUpperCase(Locale.ROOT);
        return !DEVICE.matcher(device).matches();
    }

    /** The file of that name directly inside the directory, or null when the name is refused. */
    public static Path resolve(Path directory, String name) {
        if (directory == null || !isValidName(name)) {
            return null;
        }
        try {
            Path root = directory.toAbsolutePath().normalize();
            Path file = root.resolve(name).normalize();
            return root.equals(file.getParent()) ? file : null;
        } catch (InvalidPathException e) {
            return null; // a character that this file system does not know
        }
    }

    public static boolean hasPngSignature(byte[] data) {
        if (data == null || data.length < SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < SIGNATURE.length; i++) {
            if (data[i] != SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    /** A PNG of a reasonable size, judged by its header. */
    public static boolean isPng(byte[] data) {
        if (!hasPngSignature(data) || data.length < 33 || data.length > MAX_FILE_BYTES
                || readInt(data, 8) != 13
                || data[12] != 'I' || data[13] != 'H' || data[14] != 'D' || data[15] != 'R') {
            return false;
        }
        int width = readInt(data, 16);
        int height = readInt(data, 20);
        return width > 0 && width <= MAX_SIDE && height > 0 && height <= MAX_SIDE;
    }

    private static int readInt(byte[] data, int at) {
        return (data[at] & 0xFF) << 24 | (data[at + 1] & 0xFF) << 16 | (data[at + 2] & 0xFF) << 8 | data[at + 3] & 0xFF;
    }
}
