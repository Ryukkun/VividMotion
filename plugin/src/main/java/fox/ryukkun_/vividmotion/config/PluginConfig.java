package fox.ryukkun_.vividmotion.config;

import fox.ryukkun_.vividmotion.media.EncodeType;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

public class PluginConfig {
    private static final double DEFAULT_FPS = 10.0;
    private static final EncodeType DEFAULT_ENCODE = EncodeType.EDM_Mk3;
    private static final byte DEFAULT_BACKGROUND = 0;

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

    public void reload() {
        plugin.reloadConfig();
    }

    public void save() {
        plugin.saveConfig();
    }
}
