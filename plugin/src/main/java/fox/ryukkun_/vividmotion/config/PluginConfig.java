package fox.ryukkun_.vividmotion.config;

import fox.ryukkun_.vividmotion.media.EncodeType;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;
import java.nio.file.Paths;

public class PluginConfig {
    private static final double DEFAULT_FPS = 10.0;
    private static final EncodeType DEFAULT_ENCODE = EncodeType.BAYER;
    private static final byte DEFAULT_BACKGROUND = 0;
    private static final int DEFAULT_MIN_CHANGED_PIXELS = 4;
    private static final boolean DEFAULT_DENOISE = false;
    private static final String DEFAULT_FFMPEG_PATH = "ffmpeg";
    private static final String DEFAULT_FFPROBE_PATH = "ffprobe";

    private final Plugin plugin;

    public PluginConfig(Plugin plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration raw() {
        return plugin.getConfig();
    }

    public double getFps() {
        double fps = raw().getDouble("fps", DEFAULT_FPS);
        if (fps <= 0.0 || fps > 20.0) {
            return DEFAULT_FPS;
        }
        return fps;
    }

    public void setFps(double fps) {
        if (fps <= 0.0 || fps > 20.0) {
            throw new IllegalArgumentException("FPSは 0.0 より大きく 20.0 以下である必要があります。");
        }
        raw().set("fps", fps);
        save();
    }

    public EncodeType getEncodeType() {
        String value = raw().getString("mapEncode");
        if (value == null) {
            return DEFAULT_ENCODE;
        }
        try {
            return EncodeType.fromString(value);
        } catch (IllegalArgumentException e) {
            return DEFAULT_ENCODE;
        }
    }

    public void setEncodeType(EncodeType encodeType) {
        raw().set("mapEncode", encodeType.getDisplayName());
        save();
    }

    public byte getBackgroundColor() {
        return (byte) raw().getInt("backgroundColor", DEFAULT_BACKGROUND);
    }

    public void setBackgroundColor(byte color) {
        raw().set("backgroundColor", Byte.toUnsignedInt(color));
        save();
    }

    public int getMinChangedPixels() {
        return Math.max(0, raw().getInt("minChangedPixels", DEFAULT_MIN_CHANGED_PIXELS));
    }

    public boolean isDenoiseEnabled() {
        return raw().getBoolean("denoise", DEFAULT_DENOISE);
    }

    public String getFfmpegPath() {
        String value = raw().getString("ffmpegPath", DEFAULT_FFMPEG_PATH);
        return (value == null || value.trim().isEmpty()) ? DEFAULT_FFMPEG_PATH : value.trim();
    }

    public String getFfprobePath() {
        String value = raw().getString("ffprobePath");
        if (value != null && !value.trim().isEmpty()) {
            return value.trim();
        }
        String ffmpeg = getFfmpegPath();
        if (!DEFAULT_FFMPEG_PATH.equals(ffmpeg)) {
            Path p = Paths.get(ffmpeg);
            if (p.getParent() != null) {
                String name = p.getFileName().toString().toLowerCase().endsWith(".exe") ? "ffprobe.exe" : "ffprobe";
                return p.getParent().resolve(name).toString();
            }
        }
        return DEFAULT_FFPROBE_PATH;
    }

    public void reload() {
        plugin.reloadConfig();
    }

    public void save() {
        plugin.saveConfig();
    }
}
