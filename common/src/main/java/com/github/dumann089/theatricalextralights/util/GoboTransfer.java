package com.github.dumann089.theatricalextralights.util;

import java.io.ByteArrayOutputStream;

/**
 * One gobo file on its way, received in pieces. The pieces of a file arrive in order, one file after the other, so
 * the first piece always starts afresh and a piece that does not follow drops the transfer. Nothing is reserved
 * from the announced size: the memory used is what has really arrived.
 */
public final class GoboTransfer {

    private String key;
    private int totalChunks;
    private int nextChunk;
    private ByteArrayOutputStream data;

    /** Adds a piece. Returns the whole file with the last one, null before that or when the piece is refused. */
    public byte[] accept(String key, int totalChunks, int chunkIndex, byte[] chunk) {
        if (totalChunks < 1 || totalChunks > GoboFileRules.MAX_CHUNKS
                || chunkIndex < 0 || chunkIndex >= totalChunks
                || chunk.length == 0 || chunk.length > GoboFileRules.CHUNK_BYTES) {
            clear();
            return null;
        }
        if (chunkIndex == 0) {
            this.key = key;
            this.totalChunks = totalChunks;
            this.nextChunk = 0;
            this.data = new ByteArrayOutputStream(chunk.length);
        } else if (data == null || !key.equals(this.key) || totalChunks != this.totalChunks || chunkIndex != nextChunk) {
            clear();
            return null;
        }
        if (data.size() + chunk.length > GoboFileRules.MAX_FILE_BYTES) {
            clear();
            return null;
        }
        data.write(chunk, 0, chunk.length);
        nextChunk++;
        if (nextChunk < totalChunks) {
            return null;
        }
        byte[] whole = data.toByteArray();
        clear();
        return whole;
    }

    public void clear() {
        key = null;
        data = null;
        totalChunks = 0;
        nextChunk = 0;
    }
}
