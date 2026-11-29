package fox.ryukkun_.vividmotion.platform;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class MCLogger {

    private static final String ERROR_PREFIX = ChatColor.DARK_RED + "V" + ChatColor.RED + "ivid"
            + ChatColor.DARK_RED + "M" + ChatColor.RED + "otion "
            + ChatColor.DARK_RED + ">> " + ChatColor.RED;

    private static final String WARNING_PREFIX = ChatColor.GOLD + "V" + ChatColor.YELLOW + "ivid"
            + ChatColor.GOLD + "M" + ChatColor.YELLOW + "otion "
            + ChatColor.GOLD + ">> " + ChatColor.YELLOW;

    private static final String SUCCESS_PREFIX = ChatColor.DARK_GREEN + "V" + ChatColor.GREEN + "ivid"
            + ChatColor.DARK_GREEN + "M" + ChatColor.GREEN + "otion "
            + ChatColor.DARK_GREEN + ">> " + ChatColor.GREEN;

    private static final String INFO_PREFIX = ChatColor.DARK_AQUA + "V" + ChatColor.AQUA + "ivid"
            + ChatColor.DARK_AQUA + "M" + ChatColor.AQUA + "otion "
            + ChatColor.DARK_AQUA + ">> " + ChatColor.WHITE;

    private MCLogger() {}

    public static void sendMessage(CommandSender sender, Level level, String text) {
        sender.sendMessage(format(text, level));
    }

    public static void syncSendMessage(Plugin plugin, CommandSender sender, Level level, String text) {
        if (Bukkit.isPrimaryThread()) {
            sendMessage(sender, level, text);
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> sendMessage(sender, level, text));
        }
    }

    public static void sendActionBar(Plugin plugin, Player player, String text) {
        Runnable task = () -> {
            if (player.isOnline()) {
                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(text));
            }
        };
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    private static String format(String text, Level level) {
        switch (level) {
            case Error:
                return ERROR_PREFIX + text;
            case Warning:
                return WARNING_PREFIX + text;
            case Success:
                return SUCCESS_PREFIX + text;
            default:
                return INFO_PREFIX + text;
        }
    }

    public enum Level {
        Error, Warning, Success, Info
    }
}
