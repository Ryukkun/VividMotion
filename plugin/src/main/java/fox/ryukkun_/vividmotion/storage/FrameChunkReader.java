package fox.ryukkun_.vividmotion.storage;

import org.xerial.snappy.SnappyInputStream;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Sequential/seekable reader for Snappy-compressed {@code .mapmeta} frame chunks.
 * Guarantees stream closure on chunk switch/rewind and full-length reads/skips.
 */
public class FrameChunkReader implements AutoCloseable {
    private static final int TILE_BYTES = 128 * 128;

    private final Path screenDir;
    private final int tileCount;
    private final int frameBytes;

    private SnappyInputStream currentStream;
    private int currentChunk = -1;
    private int nextExpectedFrame = -1;

    public FrameChunkReader(Path screenDir, int tileCount) {
        this.screenDir = screenDir;
        this.tileCount = tileCount;
        this.frameBytes = TILE_BYTES * tileCount;
    }

    public synchronized byte[][] readFrame(int frameIndex) throws IOException {
        int chunkIndex = frameIndex / FrameChunkWriter.CHUNK_FRAMES;
        int frameInChunk = frameIndex % FrameChunkWriter.CHUNK_FRAMES;

        if (currentStream == null || chunkIndex != currentChunk || frameIndex < nextExpectedFrame) {
            openChunk(chunkIndex, frameInChunk);
        } else if (frameIndex > nextExpectedFrame) {
            long bytesToSkip = (long) (frameIndex - nextExpectedFrame) * frameBytes;
            skipFully(currentStream, bytesToSkip);
        }

        byte[][] tiles = new byte[tileCount][TILE_BYTES];
        for (int i = 0; i < tileCount; i++) {
            readFully(currentStream, tiles[i]);
        }
        nextExpectedFrame = frameIndex + 1;
        return tiles;
    }

    private void openChunk(int chunkIndex, int frameInChunk) throws IOException {
        close();
        Path path = FrameChunkWriter.chunkFile(screenDir, chunkIndex);
        currentStream = new SnappyInputStream(Files.newInputStream(path));
        currentChunk = chunkIndex;
        if (frameInChunk > 0) {
            skipFully(currentStream, (long) frameBytes * frameInChunk);
        }
    }

    private static void readFully(InputStream in, byte[] dst) throws IOException {
        int offset = 0;
        while (offset < dst.length) {
            int read = in.read(dst, offset, dst.length - offset);
            if (read < 0) {
                throw new EOFException("Unexpected end of frame chunk after " + offset + " bytes.");
            }
            offset += read;
        }
    }

    private static void skipFully(InputStream in, long bytes) throws IOException {
        long remaining = bytes;
        byte[] discard = null;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped > 0) {
                remaining -= skipped;
                continue;
            }
            if (discard == null) {
                discard = new byte[4096];
            }
            int read = in.read(discard, 0, (int) Math.min(discard.length, remaining));
            if (read < 0) {
                throw new EOFException("Unexpected end of stream while skipping " + remaining + " bytes.");
            }
            remaining -= read;
        }
    }

    @Override
    public synchronized void close() throws IOException {
        if (currentStream != null) {
            try {
                currentStream.close();
            } finally {
                currentStream = null;
                currentChunk = -1;
                nextExpectedFrame = -1;
            }
        }
    }
}
