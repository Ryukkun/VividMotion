package fox.ryukkun_.vividmotion.listener;

import fox.ryukkun_.vividmotion.platform.ScreenItemNBT;
import fox.ryukkun_.vividmotion.screen.Screen;
import fox.ryukkun_.vividmotion.screen.ScreenPlacementService;
import fox.ryukkun_.vividmotion.screen.ScreenRegistry;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

public class ScreenItemSelectListener implements Listener {
    private final Plugin plugin;
    private final ScreenRegistry registry;
    private final ScreenPlacementService placementService;

    public ScreenItemSelectListener(
            Plugin plugin,
            ScreenRegistry registry,
            ScreenPlacementService placementService
    ) {
        this.plugin = plugin;
        this.registry = registry;
        this.placementService = placementService;
    }

    @EventHandler
    public void onPlayerItemChange(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            ItemStack item = player.getInventory().getItemInMainHand();
            if (!ScreenItemNBT.isScreenPlacer(item)) {
                return;
            }
            Screen screen = registry.findByName(ScreenItemNBT.getScreenName(item));
            if (screen != null) {
                placementService.startPreview(player, screen);
            }
        }, 1L);
    }
}
