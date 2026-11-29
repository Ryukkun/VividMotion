package fox.ryukkun_.vividmotion.command;

import fox.ryukkun_.vividmotion.platform.MCLogger;
import fox.ryukkun_.vividmotion.screen.Screen;
import fox.ryukkun_.vividmotion.screen.ScreenImportService;
import fox.ryukkun_.vividmotion.screen.ScreenPlacementService;
import fox.ryukkun_.vividmotion.screen.ScreenRegistry;
import fox.ryukkun_.vividmotion.storage.ScreenMetadata;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public class ScreenCommand extends SubCommandRouter {
    private final ScreenRegistry registry;
    private final ScreenImportService importService;
    private final ScreenPlacementService placementService;

    public ScreenCommand(
            ScreenRegistry registry,
            ScreenImportService importService,
            ScreenPlacementService placementService
    ) {
        this.registry = registry;
        this.importService = importService;
        this.placementService = placementService;

        register("create", new CreateCommand());
        register("place", new AcquireCommand(true));
        register("give", new AcquireCommand(false));
        register("delete", new DeleteCommand());
        register("pause", new PauseCommand(true));
        register("resume", new PauseCommand(false));
        register("list", new ListCommand());
        register("info", new InfoCommand());
    }

    private List<String> completeScreenNames(String prefix) {
        List<String> result = new ArrayList<>();
        for (String name : registry.names()) {
            if (prefix.isEmpty() || name.startsWith(prefix)) {
                result.add(name);
            }
        }
        return result;
    }

    private static String joinInputArgs(String[] args, int startIndex) {
        if (args.length - startIndex >= 2) {
            return String.join(" ", Arrays.copyOfRange(args, startIndex, args.length));
        }
        return args[startIndex];
    }

    private class CreateCommand implements SubCommand {
        @Override
        public String usage() {
            return "create <name> <URL|Path>";
        }

        @Override
        public String description() {
            return "画像・動画から新しいスクリーンを作成";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 2) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "使い方: /" + rootLabel + " " + usage());
                return true;
            }
            String name = args[0];
            if (registry.contains(name)) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "スクリーン '" + name + "' は既に存在します。");
                return true;
            }
            World world;
            if (sender instanceof Player) {
                world = ((Player) sender).getWorld();
            } else if (sender instanceof BlockCommandSender) {
                world = ((BlockCommandSender) sender).getBlock().getWorld();
            } else {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "Player または CommandBlock から実行してください。");
                return true;
            }
            String input = joinInputArgs(args, 1);
            importService.importAsync(name, input, world, sender, null);
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            if (args.length == 2) {
                return Collections.singletonList("<URL|Path>");
            }
            return Collections.emptyList();
        }
    }

    private class AcquireCommand implements SubCommand {
        private final boolean placerItem;

        AcquireCommand(boolean placerItem) {
            this.placerItem = placerItem;
        }

        @Override
        public String usage() {
            return (placerItem ? "place" : "give") + " <name> [URL|Path]";
        }

        @Override
        public String description() {
            return placerItem
                    ? "スクリーン設置用アイテムを取得（URL指定で同時作成）"
                    : "スクリーンの地図アイテム一式を取得（URL指定で同時作成）";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (!(sender instanceof Player)) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "このコマンドはプレイヤーのみ実行できます。");
                return true;
            }
            Player player = (Player) sender;
            if (args.length < 1) {
                MCLogger.sendMessage(player, MCLogger.Level.Error, "使い方: /" + rootLabel + " " + usage());
                return true;
            }

            String name = args[0];
            Consumer<Screen> deliver = screen -> {
                if (placerItem) {
                    placementService.givePlacerItem(player, screen, true);
                    MCLogger.sendMessage(player, MCLogger.Level.Success, "スクリーン '" + screen.getName() + "' の設置アイテムを付与しました。");
                } else {
                    placementService.giveMapChests(player, screen);
                    MCLogger.sendMessage(player, MCLogger.Level.Success, "スクリーン '" + screen.getName() + "' の地図アイテムを付与しました。");
                }
            };

            if (args.length == 1) {
                Screen screen = registry.findByName(name);
                if (screen == null) {
                    MCLogger.sendMessage(player, MCLogger.Level.Error, "スクリーン '" + name + "' が見つかりません。");
                    return true;
                }
                deliver.accept(screen);
                return true;
            }

            if (registry.contains(name)) {
                MCLogger.sendMessage(player, MCLogger.Level.Error, "スクリーン '" + name + "' は既に存在します。");
                return true;
            }
            String input = joinInputArgs(args, 1);
            importService.importAsync(name, input, player.getWorld(), player, deliver);
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            if (args.length == 1) {
                return completeScreenNames(args[0]);
            }
            if (args.length == 2) {
                return Collections.singletonList("<URL|Path>");
            }
            return Collections.emptyList();
        }
    }

    private class DeleteCommand implements SubCommand {
        @Override
        public String usage() {
            return "delete <name>";
        }

        @Override
        public String description() {
            return "スクリーンを削除して地図IDを再利用プールへ返却";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "削除対象のスクリーン名を指定してください。");
                return true;
            }
            String name = args[0];
            try {
                if (importService.deleteScreen(name)) {
                    MCLogger.sendMessage(sender, MCLogger.Level.Success, "スクリーン '" + name + "' を削除しました。");
                } else {
                    MCLogger.sendMessage(sender, MCLogger.Level.Error, "スクリーン '" + name + "' が見つかりません。");
                }
            } catch (IOException e) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "削除中にエラーが発生しました: " + e.getMessage());
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? completeScreenNames(args[0]) : Collections.emptyList();
        }
    }

    private class PauseCommand implements SubCommand {
        private final boolean pause;

        PauseCommand(boolean pause) {
            this.pause = pause;
        }

        @Override
        public String usage() {
            return (pause ? "pause" : "resume") + " <name>";
        }

        @Override
        public String description() {
            return pause ? "動画スクリーンの再生を一時停止" : "動画スクリーンの再生を再開";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "使い方: /" + rootLabel + " " + usage());
                return true;
            }
            Screen screen = registry.findByName(args[0]);
            if (screen == null) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "スクリーン '" + args[0] + "' が見つかりません。");
                return true;
            }
            screen.setPausing(pause);
            MCLogger.sendMessage(sender, MCLogger.Level.Success,
                    "スクリーン '" + screen.getName() + "' を" + (pause ? "一時停止" : "再生") + "しました。");
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? completeScreenNames(args[0]) : Collections.emptyList();
        }
    }

    private class ListCommand implements SubCommand {
        @Override
        public String usage() {
            return "list";
        }

        @Override
        public String description() {
            return "登録されているスクリーン一覧を表示";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            Collection<Screen> all = registry.all();
            if (all.isEmpty()) {
                MCLogger.sendMessage(sender, MCLogger.Level.Info, "登録されているスクリーンはありません。");
                return true;
            }
            sender.sendMessage(ChatColor.GOLD + "=== スクリーン一覧 (" + all.size() + "件) ===");
            for (Screen screen : all) {
                ScreenMetadata m = screen.getMetadata();
                String kind = m.isPicture ? "画像" : String.format("動画 %.1fFPS", m.effectiveFrameRate());
                String state = m.isPicture ? "" : (m.isPausing ? ChatColor.YELLOW + " [一時停止]" : ChatColor.GREEN + " [再生中]");
                sender.sendMessage(ChatColor.AQUA + "- " + m.name
                        + ChatColor.GRAY + " (" + m.width + "x" + m.height + ", " + m.mapWidth + "x" + m.mapHeight + "枚, " + kind + ")"
                        + state);
            }
            return true;
        }
    }

    private class InfoCommand implements SubCommand {
        @Override
        public String usage() {
            return "info <name>";
        }

        @Override
        public String description() {
            return "スクリーンの詳細情報を表示";
        }

        @Override
        public boolean execute(CommandSender sender, String rootLabel, String[] args) {
            if (args.length < 1) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "使い方: /" + rootLabel + " " + usage());
                return true;
            }
            Screen screen = registry.findByName(args[0]);
            if (screen == null) {
                MCLogger.sendMessage(sender, MCLogger.Level.Error, "スクリーン '" + args[0] + "' が見つかりません。");
                return true;
            }
            ScreenMetadata m = screen.getMetadata();
            sender.sendMessage(ChatColor.GOLD + "=== Screen: " + m.name + " ===");
            sender.sendMessage(ChatColor.GRAY + "種別: " + ChatColor.WHITE + (m.isPicture ? "画像" : "動画 (" + m.frameCount + "フレーム)"));
            sender.sendMessage(ChatColor.GRAY + "解像度: " + ChatColor.WHITE + m.width + "x" + m.height + " (" + m.mapWidth + "x" + m.mapHeight + " タイル)");
            if (!m.isPicture) {
                sender.sendMessage(ChatColor.GRAY + "FPS: " + ChatColor.WHITE + String.format("%.2f", m.effectiveFrameRate()));
                sender.sendMessage(ChatColor.GRAY + "状態: " + (m.isPausing ? ChatColor.YELLOW + "一時停止" : ChatColor.GREEN + "再生中"));
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String[] args) {
            return args.length == 1 ? completeScreenNames(args[0]) : Collections.emptyList();
        }
    }
}
