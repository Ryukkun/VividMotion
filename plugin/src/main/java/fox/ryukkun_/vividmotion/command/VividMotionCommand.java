package fox.ryukkun_.vividmotion.command;

import fox.ryukkun_.vividmotion.config.PluginConfig;
import fox.ryukkun_.vividmotion.media.EncodeType;
import fox.ryukkun_.vividmotion.media.MinecraftPalette;
import fox.ryukkun_.vividmotion.platform.MCLogger;
import fox.ryukkun_.vividmotion.playback.ViewerTracker;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class VividMotionCommand extends SubCommandRouter {
    private final PluginConfig config;
    private final ViewerTracker viewerTracker;
    private final MinecraftPalette palette;

    public VividMotionCommand(
            PluginConfig config,
            ViewerTracker viewerTracker,
            MinecraftPalette palette
    ) {
        this.config = config;
        this.viewerTracker = viewerTracker;
        this.palette = palette;

        register("fps", new FpsCommand());
        register("map-encode", new MapEncodeCommand());
        register("background", new BackgroundCommand());
        register("color-snap", new ColorSnapCommand());
        register("min-changed-pixels", new MinChangedPixelsCommand());
        register("max-bytes", new MaxBytesCommand());
        register("view-culling", new ToggleCommand("view-culling", "視線カリング（背を向けた人への送信停止）", config::isViewCullingEnabled, config::setViewCullingEnabled));
        register("distance-lod", new ToggleCommand("distance-lod", "距離LOD（遠距離プレイヤーのFPS自動間引き）", config::isDistanceLodEnabled, config::setDistanceLodEnabled));
        register("denoise", new ToggleCommand("denoise", "インポート時の軽量ノイズ除去(hqdn3d)", config::isDenoiseEnabled, config::setDenoiseEnabled));
        register("show-screen-updates", new ShowUpdatesCommand());
        register("reload", new ReloadCommand());
    }

    private class FpsCommand implements SubCommand {
        @Override
        public String usage() {
            return "fps <0.1~20.0>";
        }

        @Override
        public String description() {
            return "新規作成動画のデフォルトFPSを設定";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                MCLogger.sendMessage(sender, MCLogger.Level.Info, "現在のFPS設定: " + config.getFps());
                return true;
            }
            try {
                double fps = Double.parseDouble(args[0]);
                config.setFps(fps);
                MCLogger.sendMessage(sender, MCLogger.Level.Success, "FPSを '" + fps + "' に設定しました。");
            } catch (NumberFormatException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "数値を入力してください。");
            } catch (IllegalArgumentException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, e.getMessage());
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? Arrays.asList("5", "10", "15", "20") : Collections.emptyList();
        }
    }

    private class MapEncodeCommand implements SubCommand {
        @Override
        public String usage() {
            return "map-encode <bayer|sierra_lite|floyd_steinberg|sierra|heckbert|none>";
        }

        @Override
        public String description() {
            return "色変換アルゴリズムを設定";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                MCLogger.sendMessage(sender, MCLogger.Level.Info, "現在のmapEncode: " + config.getEncodeType().getDisplayName());
                return true;
            }
            try {
                EncodeType type = EncodeType.fromString(args[0]);
                config.setEncodeType(type);
                MCLogger.sendMessage(sender, MCLogger.Level.Success, "mapEncodeを '" + type.getDisplayName() + "' に設定しました。");
            } catch (IllegalArgumentException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, e.getMessage());
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            if (args.length != 1) {
                return Collections.emptyList();
            }
            List<String> matches = new ArrayList<>();
            for (String name : EncodeType.displayNames()) {
                if (args[0].isEmpty() || name.startsWith(args[0])) {
                    matches.add(name);
                }
            }
            return matches;
        }
    }

    private class BackgroundCommand implements SubCommand {
        @Override
        public String usage() {
            return "background <transparent|#RRGGBB|r g b>";
        }

        @Override
        public String description() {
            return "新規スクリーンの余白背景色を設定";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length == 0) {
                int current = Byte.toUnsignedInt(config.getBackgroundColor());
                MCLogger.sendMessage(sender, MCLogger.Level.Info, "現在の背景色パレットID: " + current + (current == 0 ? " (透明)" : ""));
                return true;
            }

            if (args.length == 1 && "transparent".equalsIgnoreCase(args[0])) {
                config.setBackgroundColor((byte) 0);
                MCLogger.sendMessage(sender, MCLogger.Level.Success, "背景色を 透明 (0) に設定しました。");
                return true;
            }

            try {
                int r, g, b;
                if (args.length == 1 && args[0].startsWith("#") && args[0].length() == 7) {
                    int rgb = Integer.parseInt(args[0].substring(1), 16);
                    r = (rgb >> 16) & 0xff;
                    g = (rgb >> 8) & 0xff;
                    b = rgb & 0xff;
                } else if (args.length == 3) {
                    r = clampByte(Integer.parseInt(args[0]));
                    g = clampByte(Integer.parseInt(args[1]));
                    b = clampByte(Integer.parseInt(args[2]));
                } else {
                    MCLogger.sendMessage(sender, MCLogger.Level.Error, "使い方: /" + rootLabel + " " + usage());
                    return true;
                }
                byte mapColor = palette.findNearestMapColor(r, g, b);
                config.setBackgroundColor(mapColor);
                MCLogger.sendMessage(sender, MCLogger.Level.Success,
                        String.format("背景色を RGB(%d, %d, %d) -> パレットID %d に設定しました。", r, g, b, Byte.toUnsignedInt(mapColor)));
            } catch (NumberFormatException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "色指定が正しくありません。");
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            if (args.length == 1) {
                return Arrays.asList("transparent", "#000000", "#FFFFFF");
            }
            return Collections.emptyList();
        }

        private int clampByte(int value) {
            return Math.max(0, Math.min(255, value));
        }
    }

    private class ColorSnapCommand implements SubCommand {
        @Override
        public String usage() {
            return "color-snap <0~255>";
        }

        @Override
        public String description() {
            return "インポート時の色差スナップ閾値を設定（0で無効）";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                MCLogger.sendMessage(sender, MCLogger.Level.Info, "現在の colorSnapThreshold: " + config.getColorSnapThreshold());
                return true;
            }
            try {
                int v = Integer.parseInt(args[0]);
                config.setColorSnapThreshold(v);
                MCLogger.sendMessage(sender, MCLogger.Level.Success, "colorSnapThreshold を " + v + (v == 0 ? " (無効)" : "") + " に設定しました。");
            } catch (NumberFormatException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "整数を入力してください。");
            } catch (IllegalArgumentException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, e.getMessage());
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? Arrays.asList("0", "10", "18", "25") : Collections.emptyList();
        }
    }

    private class MinChangedPixelsCommand implements SubCommand {
        @Override
        public String usage() {
            return "min-changed-pixels <0~>";
        }

        @Override
        public String description() {
            return "ノイズとして無視する1タイルあたりの最小変化ピクセル数";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                MCLogger.sendMessage(sender, MCLogger.Level.Info, "現在の minChangedPixels: " + config.getMinChangedPixels());
                return true;
            }
            try {
                int v = Integer.parseInt(args[0]);
                config.setMinChangedPixels(v);
                MCLogger.sendMessage(sender, MCLogger.Level.Success, "minChangedPixels を " + v + (v == 0 ? " (無効)" : "px") + " に設定しました。");
            } catch (NumberFormatException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "整数を入力してください。");
            } catch (IllegalArgumentException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, e.getMessage());
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? Arrays.asList("0", "4", "8", "16") : Collections.emptyList();
        }
    }

    private class MaxBytesCommand implements SubCommand {
        @Override
        public String usage() {
            return "max-bytes <bytes|128kb|0>";
        }

        @Override
        public String description() {
            return "1フレーム・1プレイヤーあたりの送信上限（0で無制限）";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                int current = config.getMaxBytesPerTickPerPlayer();
                MCLogger.sendMessage(sender, MCLogger.Level.Info,
                        "現在の送信上限: " + (current == 0 ? "無制限 (0)" : current + " bytes (" + (current / 1024) + "KB)"));
                return true;
            }
            try {
                String raw = args[0].trim().toLowerCase();
                int bytes;
                if (raw.endsWith("kb")) {
                    bytes = Integer.parseInt(raw.substring(0, raw.length() - 2)) * 1024;
                } else {
                    bytes = Integer.parseInt(raw);
                }
                config.setMaxBytesPerTickPerPlayer(bytes);
                MCLogger.sendMessage(sender, MCLogger.Level.Success,
                        "1フレームあたりの送信上限を " + (bytes == 0 ? "無制限 (0)" : bytes + " bytes (" + (bytes / 1024) + "KB)") + " に設定しました。");
            } catch (NumberFormatException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "数値または '128kb' の形式で入力してください。");
            } catch (IllegalArgumentException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, e.getMessage());
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? Arrays.asList("64kb", "128kb", "256kb", "0") : Collections.emptyList();
        }
    }

    private class ToggleCommand implements SubCommand {
        private final String name;
        private final String desc;
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;

        ToggleCommand(String name, String desc, BooleanSupplier getter, Consumer<Boolean> setter) {
            this.name = name;
            this.desc = desc;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public String usage() {
            return name + " [on|off]";
        }

        @Override
        public String description() {
            return desc;
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            boolean next;
            if (args.length == 0) {
                next = !getter.getAsBoolean();
            } else if ("on".equalsIgnoreCase(args[0]) || "true".equalsIgnoreCase(args[0])) {
                next = true;
            } else if ("off".equalsIgnoreCase(args[0]) || "false".equalsIgnoreCase(args[0])) {
                next = false;
            } else {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "使い方: /" + rootLabel + " " + usage());
                return true;
            }
            setter.accept(next);
            MCLogger.sendMessage(sender, MCLogger.Level.Success, name + " >> " + (next ? "オン" : "オフ"));
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? Arrays.asList("on", "off") : Collections.emptyList();
        }
    }

    private class ShowUpdatesCommand implements SubCommand {
        @Override
        public String usage() {
            return "show-screen-updates";
        }

        @Override
        public String description() {
            return "更新領域のデバッグパーティクル表示を切り替え";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (!(sender instanceof Player)) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "このコマンドはプレイヤーのみ実行できます。");
                return true;
            }
            boolean enabled = viewerTracker.toggleDebugViewer(((Player) sender).getUniqueId());
            MCLogger.sendMessage(sender, MCLogger.Level.Success,
                    "表示面の更新を表示 >> " + (enabled ? "オン" : "オフ"));
            return true;
        }
    }

    private class ReloadCommand implements SubCommand {
        @Override
        public String usage() {
            return "reload";
        }

        @Override
        public String description() {
            return "config.yml を再読み込み";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            config.reload();
            MCLogger.sendMessage(sender, MCLogger.Level.Success, "Config Reloaded");
            return true;
        }
    }
}
