package fox.ryukkun_.vividmotion.screen;

import de.tr7zw.changeme.nbtapi.NBT;
import de.tr7zw.changeme.nbtapi.iface.ReadWriteNBT;
import de.tr7zw.changeme.nbtapi.iface.ReadWriteNBTCompoundList;
import fox.ryukkun_.vividmotion.platform.LocationUtil;
import fox.ryukkun_.vividmotion.platform.MCVersion;
import fox.ryukkun_.vividmotion.platform.MapManager;
import fox.ryukkun_.vividmotion.platform.ParticleManager;
import fox.ryukkun_.vividmotion.platform.ScreenItemNBT;
import fox.ryukkun_.vividmotion.storage.ScreenMetadata;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ScreenPlacementService {
    public static final boolean SUPPORTS_FLOOR_CEILING = MCVersion.isNewerThan(MCVersion.v1_13_R1);

    private final Plugin plugin;
    private final Map<UUID, String> activePreviews = new ConcurrentHashMap<>();

    public ScreenPlacementService(Plugin plugin) {
        this.plugin = plugin;
    }

    public void givePlacerItem(Player player, Screen screen, boolean startPreview) {
        ItemStack item = ScreenItemNBT.createScreenPlacerItem(screen.getName());
        PlayerInventory inv = player.getInventory();
        if (inv.getItemInMainHand().getType() == Material.AIR) {
            inv.setItemInMainHand(item);
        } else {
            inv.addItem(item);
        }
        if (startPreview) {
            startPreview(player, screen);
        }
    }

    public void giveMapChests(Player player, Screen screen) {
        int[] mapIds = screen.getMetadata().mapIds;
        int chestNumber = 1;
        ReadWriteNBT chestNbt = null;
        ReadWriteNBTCompoundList chestItems = null;
        List<ItemStack> chests = new ArrayList<>();

        for (int i = 0; i < mapIds.length; i++) {
            int slot = i % 27;
            if (slot == 0) {
                ItemStack chest = new ItemStack(Material.CHEST);
                ItemMeta meta = chest.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName("Maps " + chestNumber++);
                    meta.setLore(Collections.singletonList("(+NBT)"));
                    meta.addEnchant(Enchantment.ARROW_DAMAGE, 0, false);
                    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                    chest.setItemMeta(meta);
                }
                chestNbt = NBT.itemStackToNBT(chest);
                chestItems = chestNbt.getOrCreateCompound("tag")
                        .getOrCreateCompound("BlockEntityTag")
                        .getCompoundList("Items");
            }
            ReadWriteNBT mapNbt = MapManager.getNewMapItemNBT(mapIds[i]).nbt;
            mapNbt.setByte("Slot", (byte) slot);
            mapNbt.setByte("Count", (byte) 1);
            chestItems.addCompound().mergeCompound(mapNbt);

            if (slot == 26 || i + 1 == mapIds.length) {
                chests.add(NBT.itemStackFromNBT(chestNbt));
            }
        }
        player.getInventory().addItem(chests.toArray(new ItemStack[0]));
    }

    public void startPreview(Player player, Screen screen) {
        UUID uuid = player.getUniqueId();
        String current = activePreviews.get(uuid);
        if (screen.getName().equals(current)) {
            return;
        }
        activePreviews.put(uuid, screen.getName());
        new PreviewTask(player, screen).runTaskTimer(plugin, 0L, 1L);
    }

    public static boolean canPlace(Screen screen, PlacementDirection face) {
        ScreenMetadata meta = screen.getMetadata();
        for (int y = 0; y < meta.mapHeight; y++) {
            for (int x = 0; x < meta.mapWidth; x++) {
                int ry = y - meta.mapHeight / 2;
                int rx = x - meta.mapWidth / 2;

                Location base = face.targetBlock.getLocation().add(0.5, 0.5, 0.5);
                base.setPitch(face.pitch);
                base.setYaw(face.yaw);
                LocationUtil lu = new LocationUtil(base, 0.0);
                Location backing = lu.addLocalCoordinate(rx, ry, 0.0);
                Location front = lu.addLocalCoordinate(0.0, 0.0, 1.0);

                if (backing.getBlock().isEmpty() || backing.getBlock().isLiquid() || !front.getBlock().isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    private class PreviewTask extends BukkitRunnable {
        private final Player player;
        private final Screen screen;

        PreviewTask(Player player, Screen screen) {
            this.player = player;
            this.screen = screen;
        }

        private void stop() {
            activePreviews.remove(player.getUniqueId(), screen.getName());
            cancel();
        }

        @Override
        public void run() {
            ItemStack item = player.getInventory().getItemInMainHand();
            if (!player.isOnline()
                    || !ScreenItemNBT.isScreenPlacer(item)
                    || !screen.getName().equals(ScreenItemNBT.getScreenName(item))) {
                stop();
                return;
            }

            PlacementDirection face = new PlacementDirection(player);
            if (face.yaw == null || face.pitch == null) {
                return;
            }
            if (!SUPPORTS_FLOOR_CEILING && face.pitch != 0.0F) {
                return;
            }

            ScreenMetadata meta = screen.getMetadata();
            double minY = -(double) (meta.mapHeight / 2) - 0.4;
            double minX = -(double) (meta.mapWidth / 2) - 0.4;
            double maxY = meta.mapHeight - (double) (meta.mapHeight / 2) - 1 + 0.4;
            double maxX = meta.mapWidth - (double) (meta.mapWidth / 2) - 1 + 0.4;

            Location center = face.targetBlock.getLocation().add(0.5, 0.5, 0.5);
            center.setYaw(face.yaw);
            center.setPitch(face.pitch);
            LocationUtil lu = new LocationUtil(center, 0.0);
            lu.addLocalCoordinate(0, 0, 0.6);

            Location start = lu.clone().addLocalCoordinate(minX, minY, 0);
            Location end = lu.clone().addLocalCoordinate(maxX, maxY, 0);

            if (canPlace(screen, face)) {
                ParticleManager.spawnSquare(end, start, player, Particle.REDSTONE, 0, 255, 0);
            } else {
                ParticleManager.spawnSquare(end, start, player, Particle.REDSTONE, 255, 0, 0);
            }
        }
    }

    public static class PlacementDirection {
        public Float yaw;
        public Float pitch;
        public Block targetBlock;

        public PlacementDirection(Player player) {
            List<Block> blocks = getTargetBlocks(player);
            if (blocks == null || blocks.size() < 2) {
                return;
            }
            targetBlock = blocks.get(1);
            Block adjacent = blocks.get(0);
            if (targetBlock.isEmpty() || targetBlock.isLiquid()) {
                return;
            }

            pitch = 0.0F;
            BlockFace bf = targetBlock.getFace(adjacent);
            if (bf == BlockFace.UP) {
                pitch = -90.0F;
                yaw = snapYaw(player);
            } else if (bf == BlockFace.DOWN) {
                pitch = 90.0F;
                yaw = snapYaw(player);
            } else if (bf == BlockFace.NORTH) {
                yaw = 180.0F;
            } else if (bf == BlockFace.SOUTH) {
                yaw = 0.0F;
            } else if (bf == BlockFace.WEST) {
                yaw = 90.0F;
            } else if (bf == BlockFace.EAST) {
                yaw = -90.0F;
            }
        }

        private static List<Block> getTargetBlocks(Player p) {
            if (p.getGameMode() == GameMode.SURVIVAL) {
                return p.getLastTwoTargetBlocks(null, 4);
            }
            if (p.getGameMode() == GameMode.CREATIVE) {
                return p.getLastTwoTargetBlocks(null, 5);
            }
            return null;
        }

        private static float snapYaw(Player p) {
            float rotation = p.getLocation().getYaw() % 360.0F;
            if (rotation < 0.0F) {
                rotation += 360.0F;
            }
            if (rotation < 45.0F) return 180.0F;
            if (rotation < 135.0F) return -90.0F;
            if (rotation < 225.0F) return 0.0F;
            if (rotation < 315.0F) return 90.0F;
            return 180.0F;
        }
    }
}
