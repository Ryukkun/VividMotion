package fox.ryukkun_.vividmotion.storage;

import org.xerial.snappy.SnappyOutputStream;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class FrameChunkWriter implements AutoCloseable {
    public static final int CHUNK_FRAMES = 50;

    private final Path screenDir;
    private SnappyOutputStream currentStream;
    private int frameCount = 0;

    public FrameChunkWriter(Path screenDir) throws IOException {
        this.screenDir = screenDir;
        Files.createDirectories(screenDir);
    }

    public static Path chunkFile(Path screenDir, int chunkIndex) {
        return screenDir.resolve(chunkIndex + ".mapmeta");
    }

    public void writeFrame(byte[][] tiles) throws IOException {
        if (frameCount % CHUNK_FRAMES == 0) {
            closeCurrentStream();
            Path path = chunkFile(screenDir, frameCount / CHUNK_FRAMES);
            currentStream = new SnappyOutputStream(Files.newOutputStream(path));
        }
        for (byte[] tile : tiles) {
            currentStream.write(tile);
        }
        frameCount++;
    }

    public int getFrameCount() {
        return frameCount;
    }

    private void closeCurrentStream() throws IOException {
        if (currentStream != null) {
            currentStream.close();
            currentStream = null;
        }
    }

    @Override
    public void close() throws IOException {
        closeCurrentStream();
    }
}
