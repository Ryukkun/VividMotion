package fox.ryukkun_.vividmotion.listener;

import de.tr7zw.changeme.nbtapi.NBTEntity;
import fox.ryukkun_.vividmotion.platform.LocationUtil;
import fox.ryukkun_.vividmotion.platform.MCLogger;
import fox.ryukkun_.vividmotion.platform.MapManager;
import fox.ryukkun_.vividmotion.platform.ScreenItemNBT;
import fox.ryukkun_.vividmotion.playback.ViewerTracker;
import fox.ryukkun_.vividmotion.screen.Screen;
import fox.ryukkun_.vividmotion.screen.ScreenPlacementService;
import fox.ryukkun_.vividmotion.screen.ScreenRegistry;
import fox.ryukkun_.vividmotion.storage.ScreenMetadata;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Rotation;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class ScreenPlacementListener implements Listener {
    private static final Method SET_VISIBLE_METHOD = findItemFrameBooleanMethod("setVisible");
    private static final Method SET_FIXED_METHOD = findItemFrameBooleanMethod("setFixed");
    private final ScreenRegistry registry;
    private final ViewerTracker viewerTracker;

    public ScreenPlacementListener(ScreenRegistry registry, ViewerTracker viewerTracker) {
        this.registry = registry;
        this.viewerTracker = viewerTracker;
    }

    @EventHandler
    public void onHangingPlace(HangingPlaceEvent event) {
        Player player = event.getPlayer();
        if (player == null || event.getEntity().getType() != EntityType.ITEM_FRAME) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() != Material.ITEM_FRAME || !ScreenItemNBT.isScreenPlacer(hand)) {
            return;
        }

        Screen screen = registry.findByName(ScreenItemNBT.getScreenName(hand));
        if (screen == null) {
            return;
        }

        ScreenPlacementService.PlacementDirection face = new ScreenPlacementService.PlacementDirection(player);
        if (face.pitch == null || (!ScreenPlacementService.SUPPORTS_FLOOR_CEILING && face.pitch != 0.0F)) {
            event.setCancelled(true);
            return;
        }
        if (!ScreenPlacementService.canPlace(screen, face)) {
            event.setCancelled(true);
            return;
        }

        BlockFace frameFace = resolveBlockFace(face.yaw, face.pitch);
        if (frameFace == null) {
            event.setCancelled(true);
            return;
        }

        Location anchor = face.targetBlock.getLocation().add(0.5, 0.5, 0.5);
        anchor.setYaw(face.yaw);
        anchor.setPitch(face.pitch);
        LocationUtil lu = new LocationUtil(anchor, 0);
        event.getEntity().remove();

        ScreenMetadata meta = screen.getMetadata();
        List<ItemFrame> spawned = new ArrayList<>(meta.mapIds.length);
        int idx = 0;
        try {
            for (int y = 0; y < meta.mapHeight; y++) {
                for (int x = 0; x < meta.mapWidth; x++) {
                    int ry = (meta.mapHeight - meta.mapHeight / 2) - 1 - y;
                    int rx = x - meta.mapWidth / 2;

                    Location loc = lu.clone().addLocalCoordinate(rx, ry, 1);
                    loc.setX(loc.getBlockX());
                    loc.setY(loc.getBlockY());
                    loc.setZ(loc.getBlockZ());

                    ItemFrame frame = (ItemFrame) player.getWorld().spawnEntity(loc, EntityType.ITEM_FRAME);
                    frame.setFacingDirection(frameFace, true);
                    spawned.add(frame);
                    applyRotation(frame, face.yaw, face.pitch);
                    int mapId = meta.mapIds[idx++];
                    frame.setItem(MapManager.getNewMapItemNBT(mapId).toItemStack());
                    applyFrameProtection(frame);
                    viewerTracker.recordMapLocation(mapId, loc);
                }
            }
        } catch (Throwable e) {
            MCLogger.sendMessage(player, MCLogger.Level.Error, "設置に失敗しました: " + e.getMessage());
            event.setCancelled(true);
            for (ItemFrame frame : spawned) {
                frame.remove();
            }
        }
    }

    private static void applyFrameProtection(ItemFrame frame) {
        if (SET_VISIBLE_METHOD != null && SET_FIXED_METHOD != null) {
            try {
                frame.setInvulnerable(true);
                SET_VISIBLE_METHOD.invoke(frame, false);
                SET_FIXED_METHOD.invoke(frame, true);
                return;
            } catch (Exception ignored) {
            }
        }
        NBTEntity frameNbt = new NBTEntity(frame);
        frameNbt.setByte("Invulnerable", (byte) 1);
        frameNbt.setByte("Invisible", (byte) 1);
        frameNbt.setByte("Fixed", (byte) 1);
    }

    private static Method findItemFrameBooleanMethod(String name) {
        try {
            return ItemFrame.class.getMethod(name, boolean.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static BlockFace resolveBlockFace(float yaw, float pitch) {
        if (pitch == 90.0F) return BlockFace.DOWN;
        if (pitch == -90.0F) return BlockFace.UP;
        if (yaw == 180.0F) return BlockFace.NORTH;
        if (yaw == -90.0F) return BlockFace.EAST;
        if (yaw == 90.0F) return BlockFace.WEST;
        if (yaw == 0.0F) return BlockFace.SOUTH;
        return null;
    }

    private static void applyRotation(ItemFrame frame, float yaw, float pitch) {
        if (pitch == -90.0F) {
            if (yaw == -90.0F) frame.setRotation(Rotation.COUNTER_CLOCKWISE_45);
            else if (yaw == 180.0F) frame.setRotation(Rotation.CLOCKWISE);
            else if (yaw == 90.0F) frame.setRotation(Rotation.CLOCKWISE_45);
        } else if (pitch == 90.0F) {
            if (yaw == 90.0F) frame.setRotation(Rotation.COUNTER_CLOCKWISE_45);
            else if (yaw == 180.0F) frame.setRotation(Rotation.CLOCKWISE);
            else if (yaw == -90.0F) frame.setRotation(Rotation.CLOCKWISE_45);
        }
    }
}
