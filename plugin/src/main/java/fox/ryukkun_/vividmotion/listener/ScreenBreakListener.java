package fox.ryukkun_.vividmotion.listener;

import fox.ryukkun_.vividmotion.platform.LocationUtil;
import fox.ryukkun_.vividmotion.platform.MCVersion;
import fox.ryukkun_.vividmotion.platform.ScreenItemNBT;
import fox.ryukkun_.vividmotion.screen.Screen;
import fox.ryukkun_.vividmotion.screen.ScreenRegistry;
import fox.ryukkun_.vividmotion.storage.ScreenMetadata;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.inventory.ItemStack;

public class ScreenBreakListener implements Listener {
    private final ScreenRegistry registry;

    public ScreenBreakListener(ScreenRegistry registry) {
        this.registry = registry;
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (ScreenItemNBT.isScreenPlacer(event.getPlayer().getInventory().getItemInMainHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHangingBreakByEntity(HangingBreakByEntityEvent event) {
        if (!MCVersion.isNewerThan(MCVersion.v1_16_R1)) {
            return;
        }
        event.setCancelled(removeScreenFrames(event.getEntity(), event.getRemover()));
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        event.setCancelled(removeScreenFrames(event.getEntity(), event.getDamager()));
    }

    private boolean removeScreenFrames(Entity entity, Entity damager) {
        if (!(damager instanceof Player) || !(entity instanceof ItemFrame)) {
            return false;
        }
        ItemStack hand = ((Player) damager).getInventory().getItemInMainHand();
        if (!ScreenItemNBT.isScreenPlacer(hand)) {
            return false;
        }

        ItemStack frameItem = ((ItemFrame) entity).getItem();
        Integer mapId = ScreenItemNBT.getMapId(frameItem);
        if (mapId == null) {
            return false;
        }

        Screen screen = registry.findByMapId(mapId);
        if (screen == null) {
            return false;
        }
        ScreenMetadata meta = screen.getMetadata();
        int tileIndex = findTileIndex(meta.mapIds, mapId);
        if (tileIndex < 0) {
            return false;
        }

        LocationUtil base = new LocationUtil(entity.getLocation(), ((ItemFrame) entity).getRotation());
        base.addLocalCoordinate(-(tileIndex % meta.mapWidth), tileIndex / meta.mapWidth, 0);

        int idx = 0;
        for (int y = 0; y < meta.mapHeight; y++) {
            for (int x = 0; x < meta.mapWidth; x++) {
                Location loc = base.clone().addLocalCoordinate(x, -y, 0);
                int targetMapId = meta.mapIds[idx++];
                for (Entity near : loc.getWorld().getNearbyEntities(loc, 0.01, 0.01, 0.01)) {
                    if (!(near instanceof ItemFrame)) {
                        continue;
                    }
                    ItemStack item = ((ItemFrame) near).getItem();
                    if (item.getType() != Material.MAP) {
                        continue;
                    }
                    Integer nearMapId = ScreenItemNBT.getMapId(item);
                    if (nearMapId != null && nearMapId == targetMapId) {
                        near.remove();
                        break;
                    }
                }
            }
        }
        return true;
    }

    private static int findTileIndex(int[] mapIds, int targetId) {
        for (int i = 0; i < mapIds.length; i++) {
            if (mapIds[i] == targetId) {
                return i;
            }
        }
        return -1;
    }
}
