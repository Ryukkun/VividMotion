package fox.ryukkun_.vividmotion.listener;

import fox.ryukkun_.vividmotion.platform.ScreenItemNBT;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;

public class ScreenInteractListener implements Listener {
    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (!(entity instanceof ItemFrame)) {
            return;
        }
        if (event.getPlayer().getGameMode() == GameMode.CREATIVE) {
            return;
        }
        if (ScreenItemNBT.isScreenMap(((ItemFrame) entity).getItem())) {
            event.setCancelled(true);
        }
    }
}
