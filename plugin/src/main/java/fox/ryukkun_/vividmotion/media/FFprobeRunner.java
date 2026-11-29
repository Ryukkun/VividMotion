package fox.ryukkun_.vividmotion.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class FFprobeRunner {
    private static final long PROBE_TIMEOUT_SECONDS = 30L;

    private FFprobeRunner() {}

    public static FFprobeResult probe(String ffprobePath, String input) throws IOException {
        List<String> cmd = Arrays.asList(
                ffprobePath,
                "-v", "error",
                "-select_streams", "v:0",
                "-show_entries", "stream=width,height,r_frame_rate,avg_frame_rate,nb_frames",
                "-show_entries", "format=duration,format_name",
                "-of", "json",
                input
        );

        Process process;
        try {
            process = new ProcessBuilder(cmd).start();
        } catch (IOException e) {
            throw new IOException("ffprobe を起動できませんでした (" + ffprobePath + "): " + e.getMessage(), e);
        }

        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        Thread errReader = new Thread(() -> drain(process.getErrorStream(), errBuf), "VividMotion-FFprobeErr");
        errReader.setDaemon(true);
        errReader.start();

        String stdout;
        try {
            stdout = readAllUtf8(process.getInputStream());
            if (!process.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("ffprobe がタイムアウトしました。");
            }
            errReader.join(1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new IOException("ffprobe の実行が中断されました。", e);
        }

        if (process.exitValue() != 0) {
            String err = errBuf.toString("UTF-8").trim();
            throw new IOException("ffprobe エラー: " + (err.isEmpty() ? "exit=" + process.exitValue() : err));
        }

        return parseJson(stdout);
    }

    public static FFprobeResult parseJson(String json) throws IOException {
        try {
            JsonObject root = new JsonParser().parse(json).getAsJsonObject();
            JsonArray streams = root.getAsJsonArray("streams");
            if (streams == null || streams.size() == 0) {
                throw new IOException("映像ストリームが見つかりませんでした。");
            }

            JsonObject stream = streams.get(0).getAsJsonObject();
            int width = stream.has("width") ? stream.get("width").getAsInt() : 0;
            int height = stream.has("height") ? stream.get("height").getAsInt() : 0;
            if (width <= 0 || height <= 0) {
                throw new IOException("有効な解像度を取得できませんでした。");
            }

            double fps = parseFraction(getString(stream, "avg_frame_rate"));
            if (fps <= 0.0) {
                fps = parseFraction(getString(stream, "r_frame_rate"));
            }
            if (fps <= 0.0) {
                fps = 10.0;
            }

            int nbFrames = parseIntOrZero(getString(stream, "nb_frames"));
            double duration = 0.0;
            String formatName = "";
            if (root.has("format") && root.get("format").isJsonObject()) {
                JsonObject format = root.getAsJsonObject("format");
                duration = parseDoubleOrZero(getString(format, "duration"));
                formatName = getString(format, "format_name");
            }

            boolean stillImage = nbFrames == 1 || isStillImageFormat(formatName);
            int estimatedFrames = nbFrames > 0
                    ? nbFrames
                    : (stillImage ? 1 : (duration > 0.0 ? (int) Math.round(duration * fps) : 0));

            return new FFprobeResult(width, height, fps, estimatedFrames, stillImage);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("ffprobe 出力の解析に失敗しました: " + e.getMessage(), e);
        }
    }

    static double parseFraction(String value) {
        if (value == null || value.trim().isEmpty()) {
            return 0.0;
        }
        String trimmed = value.trim();
        int slash = trimmed.indexOf('/');
        if (slash < 0) {
            return parseDoubleOrZero(trimmed);
        }
        double num = parseDoubleOrZero(trimmed.substring(0, slash));
        double den = parseDoubleOrZero(trimmed.substring(slash + 1));
        if (den <= 0.0) {
            return 0.0;
        }
        return num / den;
    }

    private static boolean isStillImageFormat(String formatName) {
        if (formatName == null) {
            return false;
        }
        String lower = formatName.toLowerCase();
        return lower.contains("image2")
                || lower.endsWith("_pipe")
                || lower.equals("bmp")
                || lower.equals("ico");
    }

    private static String getString(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : "";
    }

    private static int parseIntOrZero(String value) {
        try {
            return (value == null || value.isEmpty() || "N/A".equalsIgnoreCase(value))
                    ? 0 : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double parseDoubleOrZero(String value) {
        try {
            return (value == null || value.isEmpty() || "N/A".equalsIgnoreCase(value))
                    ? 0.0 : Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private static String readAllUtf8(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        drain(in, out);
        return out.toString("UTF-8");
    }

    private static void drain(InputStream in, ByteArrayOutputStream out) {
        byte[] buf = new byte[4096];
        try {
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (out.size() < 64 * 1024) {
                    out.write(buf, 0, n);
                }
            }
        } catch (IOException ignored) {
        }
    }
}
