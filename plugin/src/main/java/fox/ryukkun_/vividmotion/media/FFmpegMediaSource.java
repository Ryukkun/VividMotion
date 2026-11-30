package fox.ryukkun_.vividmotion.media;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Decodes and dithers media inputs directly into Minecraft map palette indices
 * by running an external {@code ffmpeg} process with {@code paletteuse} and {@code pal8} rawvideo output.
 */
public class FFmpegMediaSource implements AutoCloseable {
    public static final int PAL8_TRAILING_PALETTE_BYTES = 256 * 4;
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
    private final byte[] trailingPaletteBytes = new byte[PAL8_TRAILING_PALETTE_BYTES];
    private final MinecraftPalette minecraftPalette;
    private byte[] indexRemapTable;

    private FFmpegMediaSource(
            Process process,
            int width,
            int height,
            double outputFrameRate,
            int estimatedTotalFrames,
            MinecraftPalette minecraftPalette
    ) {
        this.process = process;
        this.stdout = process.getInputStream();
        this.stderrBuffer = new ByteArrayOutputStream();
        this.stderrThread = new Thread(this::drainStderr, "VividMotion-FFmpegErr");
        this.stderrThread.setDaemon(true);
        this.stderrThread.start();

        this.width = width;
        this.height = height;
        this.frameRate = outputFrameRate;
        this.estimatedTotalFrames = estimatedTotalFrames;
        this.frameBytes = new byte[width * height];
        this.minecraftPalette = minecraftPalette;
    }

    public static FFmpegMediaSource open(
            String rawInput,
            double targetFps,
            EncodeType encodeType,
            Path palettePng,
            MinecraftPalette minecraftPalette,
            String ffmpegPath,
            String ffprobePath
    ) throws IOException {
        return open(rawInput, targetFps, encodeType, palettePng, minecraftPalette, null, null, false, ffmpegPath, ffprobePath);
    }

    public static FFmpegMediaSource open(
            String rawInput,
            double targetFps,
            EncodeType encodeType,
            Path palettePng,
            MinecraftPalette minecraftPalette,
            Integer maxTileWidth,
            Integer maxTileHeight,
            boolean denoise,
            String ffmpegPath,
            String ffprobePath
    ) throws IOException {
        String normalized = normalizeInput(rawInput);
        FFprobeResult probe = FFprobeRunner.probe(ffprobePath, normalized);

        int outWidth = probe.width;
        int outHeight = probe.height;
        boolean resize = maxTileWidth != null && maxTileHeight != null && maxTileWidth > 0 && maxTileHeight > 0;
        if (resize) {
            int maxW = maxTileWidth * 128;
            int maxH = maxTileHeight * 128;
            double scale = Math.min((double) maxW / probe.width, (double) maxH / probe.height);
            outWidth = Math.max(1, (int) Math.round(probe.width * scale));
            outHeight = Math.max(1, (int) Math.round(probe.height * scale));
        }

        boolean applyFpsFilter = !probe.stillImage && targetFps > 0.0 && targetFps < probe.frameRate;
        double outputFps = applyFpsFilter ? targetFps : probe.frameRate;
        int estimatedOutFrames = (probe.estimatedTotalFrames > 0 && applyFpsFilter)
                ? Math.max(1, (int) Math.round(probe.estimatedTotalFrames * (targetFps / probe.frameRate)))
                : probe.estimatedTotalFrames;

        StringBuilder filterChain = new StringBuilder("[0:v]");
        boolean hasFilter = false;
        if (applyFpsFilter) {
            filterChain.append(String.format(Locale.US, "fps=%.4f", targetFps));
            hasFilter = true;
        }
        if (resize) {
            if (hasFilter) filterChain.append(',');
            filterChain.append("scale=").append(outWidth).append(':').append(outHeight).append(":flags=lanczos");
            hasFilter = true;
        }
        if (denoise && !probe.stillImage) {
            if (hasFilter) filterChain.append(',');
            filterChain.append("hqdn3d=1.5:1.5:3:3");
            hasFilter = true;
        }
        if (hasFilter) {
            filterChain.append(',');
        }
        filterChain.append("format=rgba[v];[v][1:v]paletteuse=").append(encodeType.getPaletteuseArgs());

        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegPath);
        cmd.add("-hide_banner");
        cmd.add("-loglevel");
        cmd.add("error");
        cmd.add("-i");
        cmd.add(normalized);
        cmd.add("-i");
        cmd.add(palettePng.toAbsolutePath().toString());
        cmd.add("-filter_complex");
        cmd.add(filterChain.toString());
        cmd.add("-f");
        cmd.add("rawvideo");
        cmd.add("-pix_fmt");
        cmd.add("pal8");
        cmd.add("pipe:1");

        Process process;
        try {
            process = new ProcessBuilder(cmd).start();
        } catch (IOException e) {
            throw new IOException("ffmpeg を起動できませんでした (" + ffmpegPath + "): " + e.getMessage(), e);
        }
        return new FFmpegMediaSource(process, outWidth, outHeight, outputFps, estimatedOutFrames, minecraftPalette);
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

    /** Reads the next pal8 frame and remaps FFmpeg palette indices to Minecraft map bytes, or {@code null} on EOF. */
    public byte[] readFrame() throws IOException {
        if (!readPal8Frame(stdout, frameBytes, trailingPaletteBytes)) {
            checkProcessExit();
            return null;
        }
        if (indexRemapTable == null) {
            indexRemapTable = minecraftPalette.buildRemapTable(trailingPaletteBytes);
        }
        byte[] mapped = new byte[frameBytes.length];
        for (int i = 0; i < frameBytes.length; i++) {
            mapped[i] = indexRemapTable[frameBytes[i] & 0xff];
        }
        return mapped;
    }

    static boolean readPal8Frame(InputStream in, byte[] pixelDst, byte[] paletteDst) throws IOException {
        int offset = 0;
        while (offset < pixelDst.length) {
            int read = in.read(pixelDst, offset, pixelDst.length - offset);
            if (read < 0) {
                if (offset == 0) {
                    return false;
                }
                throw new EOFException("Unexpected truncated pal8 frame (" + offset + "/" + pixelDst.length + " bytes).");
            }
            offset += read;
        }

        // FFmpeg rawvideo pal8 appends a 256-entry BGRA palette (1024 bytes) after each frame's pixels.
        int palOffset = 0;
        while (palOffset < paletteDst.length) {
            int read = in.read(paletteDst, palOffset, paletteDst.length - palOffset);
            if (read < 0) {
                throw new EOFException("Unexpected EOF while reading pal8 trailing palette (" + palOffset + "/" + paletteDst.length + " bytes).");
            }
            palOffset += read;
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
