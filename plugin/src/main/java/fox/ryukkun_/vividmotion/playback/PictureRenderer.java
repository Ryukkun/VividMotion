package fox.ryukkun_.vividmotion.playback;

import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PictureRenderer extends MapRenderer {
    private final byte[] pixelData;
    private final Set<UUID> renderedPlayers = ConcurrentHashMap.newKeySet();

    public PictureRenderer(byte[] pixelData) {
        this.pixelData = pixelData;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void render(MapView mapView, MapCanvas mapCanvas, Player player) {
        if (renderedPlayers.add(player.getUniqueId())) {
            for (int y = 0; y < 128; y++) {
                int rowOffset = y * 128;
                for (int x = 0; x < 128; x++) {
                    mapCanvas.setPixel(x, y, pixelData[rowOffset + x]);
                }
            }
        }
    }
}
