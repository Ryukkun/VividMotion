package fox.ryukkun_.vividmotion.platform;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.map.MapView;

import java.lang.reflect.Field;

public final class MapManager {
    private static Field worldMapF;
    private static Field colorF;

    static {
        try {
            Class<?> craftMapViewClass = MCVersion.craftBukkitClass("map.CraftMapView");
            worldMapF = craftMapViewClass.getDeclaredField("worldMap");
            worldMapF.setAccessible(true);

            Class<?> worldMapClass = resolveWorldMapClass();
            colorF = Reflection.findField(worldMapClass, byte[].class);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static Class<?> resolveWorldMapClass() throws ClassNotFoundException {
        try {
            return Class.forName("net.minecraft.world.level.saveddata.maps.MapItemSavedData");
        } catch (ClassNotFoundException ignored) {
            return MCVersion.isNewerThan(MCVersion.v1_17_R1)
                    ? Class.forName("net.minecraft.world.level.saveddata.maps.WorldMap")
                    : MCVersion.nmsClass("WorldMap");
        }
    }

    private MapManager() {}

    public static ScreenItemNBT getNewMapItemNBT(int mapId) {
        ScreenItemNBT nbtManager = new ScreenItemNBT(new ItemStack(Material.MAP));
        nbtManager.setMapId(mapId);
        nbtManager.setScreenItemType(ScreenItemNBT.ItemType.SCREEN_MAP);
        return nbtManager;
    }

    public static void setColor(MapView mapView, byte[] pixelData) {
        try {
            colorF.set(worldMapF.get(mapView), pixelData);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
