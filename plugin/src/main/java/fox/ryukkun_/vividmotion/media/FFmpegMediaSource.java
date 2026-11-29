package fox.ryukkun_.vividmotion.media;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Decodes media inputs into raw ABGR frames by spawning an external {@code ffmpeg} process.
 */
public class FFmpegMediaSource implements AutoCloseable {
    private static final Pattern URL_PATTERN = Pattern.compile("^https?://.+");

    private final Process process;
    private final InputStream stdout;
    private final ByteArrayOutputStream stderrBuffer;
    private final Thread stderrThread;
    private final int width;
    private final int height;
    private final double frameRate;
    private final int estimatedTotalFrames;
    private final byte[] frameBytes;

    private FFmpegMediaSource(Process process, FFprobeResult probe, double outputFrameRate) {
        this.process = process;
        this.stdout = process.getInputStream();
        this.stderrBuffer = new ByteArrayOutputStream();
        this.stderrThread = new Thread(this::drainStderr, "VividMotion-FFmpegErr");
        this.stderrThread.setDaemon(true);
        this.stderrThread.start();

        this.width = probe.width;
        this.height = probe.height;
        this.frameRate = outputFrameRate;
        this.estimatedTotalFrames = probe.estimatedTotalFrames;
        this.frameBytes = new byte[width * height * 4];
    }

    public static FFmpegMediaSource open(
            String rawInput,
            double targetFps,
            String ffmpegPath,
            String ffprobePath
    ) throws IOException {
        String normalized = normalizeInput(rawInput);
        FFprobeResult probe = FFprobeRunner.probe(ffprobePath, normalized);

        boolean applyFpsFilter = !probe.stillImage && targetFps > 0.0 && targetFps < probe.frameRate;
        double outputFps = applyFpsFilter ? targetFps : probe.frameRate;

        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegPath);
        cmd.add("-hide_banner");
        cmd.add("-loglevel");
        cmd.add("error");
        cmd.add("-i");
        cmd.add(normalized);
        if (applyFpsFilter) {
            cmd.add("-vf");
            cmd.add(String.format(Locale.US, "fps=%.4f", targetFps));
        }
        cmd.add("-f");
        cmd.add("rawvideo");
        cmd.add("-pix_fmt");
        cmd.add("abgr");
        cmd.add("pipe:1");

        Process process;
        try {
            process = new ProcessBuilder(cmd).start();
        } catch (IOException e) {
            throw new IOException("ffmpeg を起動できませんでした (" + ffmpegPath + "): " + e.getMessage(), e);
        }
        return new FFmpegMediaSource(process, probe, outputFps);
    }

    public static String normalizeInput(String rawInput) {
        String path = rawInput.trim();
        if (URL_PATTERN.matcher(path).find()) {
            return path;
        }
        if ((path.startsWith("\"") && path.endsWith("\"")) || (path.startsWith("'") && path.endsWith("'"))) {
            if (path.length() >= 2) {
                path = path.substring(1, path.length() - 1);
            }
        }
        File file = new File(path);
        if (!file.exists() || !file.isFile()) {
            throw new IllegalArgumentException("ファイルが見つかりません: " + path);
        }
        return file.getAbsolutePath();
    }

    public static boolean isExecutableAvailable(String command) {
        try {
            Process p = new ProcessBuilder(command, "-version").start();
            p.getInputStream().close();
            p.getErrorStream().close();
            boolean finished = p.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public double getFrameRate() {
        return frameRate;
    }

    public int getEstimatedTotalFrames() {
        return estimatedTotalFrames;
    }

    /** Reads the next ABGR frame, or returns {@code null} on normal EOF. */
    public ByteBuffer readFrame() throws IOException {
        if (!readExactFrame(stdout, frameBytes)) {
            checkProcessExit();
            return null;
        }
        return ByteBuffer.wrap(frameBytes);
    }

    static boolean readExactFrame(InputStream in, byte[] dst) throws IOException {
        int offset = 0;
        while (offset < dst.length) {
            int read = in.read(dst, offset, dst.length - offset);
            if (read < 0) {
                if (offset == 0) {
                    return false;
                }
                throw new EOFException("Unexpected truncated frame (" + offset + "/" + dst.length + " bytes).");
            }
            offset += read;
        }
        return true;
    }

    private void checkProcessExit() throws IOException {
        try {
            if (process.waitFor(2, TimeUnit.SECONDS)) {
                stderrThread.join(500L);
                if (process.exitValue() != 0) {
                    String err = stderrBuffer.toString("UTF-8").trim();
                    if (!err.isEmpty()) {
                        throw new IOException("ffmpeg エラー: " + err);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void drainStderr() {
        byte[] buf = new byte[4096];
        try (InputStream err = process.getErrorStream()) {
            int n;
            while ((n = err.read(buf)) >= 0) {
                if (stderrBuffer.size() < 16 * 1024) {
                    stderrBuffer.write(buf, 0, n);
                }
            }
        } catch (IOException ignored) {
        }
    }

    @Override
    public void close() {
        try {
            stdout.close();
        } catch (IOException ignored) {
        }
        if (process.isAlive()) {
            process.destroy();
            try {
                if (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }
    }
}
