package fox.ryukkun_.vividmotion.playback;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active viewers per map ID, viewer poses, screen locations, and debug subscribers.
 */
public class ViewerTracker {
    private static final long VIEWER_TTL_MS = 10_000L;

    private final ConcurrentHashMap<Integer, ConcurrentHashMap<UUID, Long>> lastSeenByMapId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, ViewerPose> playerPoses = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, ViewerPose.ScreenLocation> mapLocations = new ConcurrentHashMap<>();
    private final Set<UUID> debugViewers = ConcurrentHashMap.newKeySet();

    public void recordView(int mapId, Player player) {
        UUID playerId = player.getUniqueId();
        lastSeenByMapId
                .computeIfAbsent(mapId, k -> new ConcurrentHashMap<>())
                .put(playerId, System.currentTimeMillis());

        Location eye = player.getEyeLocation();
        if (eye.getWorld() != null) {
            Vector dir = eye.getDirection();
            playerPoses.put(playerId, new ViewerPose(
                    eye.getWorld().getName(),
                    eye.getX(), eye.getY(), eye.getZ(),
                    dir.getX(), dir.getY(), dir.getZ()
            ));
        }
    }

    public void recordMapLocation(int mapId, Location location) {
        if (location != null && location.getWorld() != null) {
            mapLocations.put(mapId, new ViewerPose.ScreenLocation(
                    location.getWorld().getName(),
                    location.getX(), location.getY(), location.getZ()
            ));
        }
    }

    public ViewerPose getPlayerPose(UUID playerId) {
        return playerPoses.get(playerId);
    }

    public ViewerPose.ScreenLocation getScreenCenter(int[] mapIds) {
        double sx = 0;
        double sy = 0;
        double sz = 0;
        String world = null;
        int count = 0;
        for (int mapId : mapIds) {
            ViewerPose.ScreenLocation loc = mapLocations.get(mapId);
            if (loc != null) {
                if (world == null) {
                    world = loc.worldName;
                }
                if (world.equals(loc.worldName)) {
                    sx += loc.x;
                    sy += loc.y;
                    sz += loc.z;
                    count++;
                }
            }
        }
        if (count == 0) {
            return null;
        }
        return new ViewerPose.ScreenLocation(world, sx / count, sy / count, sz / count);
    }

    /** Returns all player UUIDs actively viewing any tile in {@code mapIds}. */
    public Set<UUID> getActiveViewers(int[] mapIds) {
        return getVisibleMapIdsByViewer(mapIds).keySet();
    }

    /** Returns a map of active viewer UUID -> set of visible map IDs from {@code mapIds}. */
    public Map<UUID, Set<Integer>> getVisibleMapIdsByViewer(int[] mapIds) {
        Map<UUID, Set<Integer>> result = new HashMap<>();
        long now = System.currentTimeMillis();
        for (int mapId : mapIds) {
            ConcurrentHashMap<UUID, Long> map = lastSeenByMapId.get(mapId);
            if (map == null || map.isEmpty()) {
                continue;
            }
            for (Map.Entry<UUID, Long> entry : map.entrySet()) {
                if (now - entry.getValue() < VIEWER_TTL_MS) {
                    result.computeIfAbsent(entry.getKey(), k -> new HashSet<>()).add(mapId);
                } else {
                    map.remove(entry.getKey(), entry.getValue());
                }
            }
        }
        return result;
    }

    public boolean toggleDebugViewer(UUID playerId) {
        if (debugViewers.remove(playerId)) {
            return false;
        }
        debugViewers.add(playerId);
        return true;
    }

    public Set<UUID> getDebugViewers() {
        return debugViewers;
    }

    public MapRenderer createDetector() {
        return new MapDetector(this);
    }

    private static class MapDetector extends MapRenderer {
        private final ViewerTracker tracker;

        private MapDetector(ViewerTracker tracker) {
            this.tracker = tracker;
        }

        @Override
        public void render(MapView mapView, MapCanvas mapCanvas, Player player) {
            tracker.recordView(mapView.getId(), player);
        }
    }
}
