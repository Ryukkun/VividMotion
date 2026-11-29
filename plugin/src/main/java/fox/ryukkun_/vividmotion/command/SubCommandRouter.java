package fox.ryukkun_.vividmotion.command;

import fox.ryukkun_.vividmotion.platform.MCLogger;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public abstract class SubCommandRouter implements TabExecutor {
    private final Map<String, SubCommand> subCommands = new LinkedHashMap<>();

    protected void register(String name, SubCommand handler) {
        subCommands.put(name.toLowerCase(), handler);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            sendHelp(sender, label);
            return true;
        }

        SubCommand handler = subCommands.get(args[0].toLowerCase());
        if (handler == null) {
            MCLogger.sendMessage(sender, MCLogger.Level.Error, "不明なサブコマンドです: " + args[0]);
            sendHelp(sender, label);
            return true;
        }

        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        return handler.execute(sender, label, subArgs);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> matches = new ArrayList<>();
            String prefix = args[0].toLowerCase();
            for (String key : subCommands.keySet()) {
                if (prefix.isEmpty() || key.startsWith(prefix)) {
                    matches.add(key);
                }
            }
            if ("help".startsWith(prefix)) {
                matches.add("help");
            }
            return matches;
        }

        SubCommand handler = subCommands.get(args[0].toLowerCase());
        if (handler == null) {
            return Collections.emptyList();
        }
        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);
        return handler.tabComplete(sender, subArgs);
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(ChatColor.GOLD + "=== /" + label + " コマンド一覧 ===");
        for (Map.Entry<String, SubCommand> entry : subCommands.entrySet()) {
            SubCommand cmd = entry.getValue();
            sender.sendMessage(ChatColor.AQUA + "/" + label + " " + cmd.usage()
                    + ChatColor.GRAY + " - " + ChatColor.WHITE + cmd.description());
        }
    }

    public interface SubCommand {
        String usage();

        String description();

        boolean execute(CommandSender sender, String rootLabel, String[] args);

        default List<String> tabComplete(CommandSender sender, String[] args) {
            return Collections.emptyList();
        }
    }
}
