package fox.ryukkun_.vividmotion.playback;

import fox.ryukkun_.MapPacket;
import fox.ryukkun_.vividmotion.platform.LocationUtil;
import fox.ryukkun_.vividmotion.platform.MCVersion;
import fox.ryukkun_.vividmotion.platform.PacketSender;
import fox.ryukkun_.vividmotion.platform.ParticleManager;
import fox.ryukkun_.vividmotion.platform.ScreenItemNBT;
import fox.ryukkun_.vividmotion.screen.Screen;
import fox.ryukkun_.vividmotion.storage.FrameChunkReader;
import fox.ryukkun_.vividmotion.storage.ScreenMetadata;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class PlaybackSession implements AutoCloseable {
    private static final boolean TRIM_PAYLOAD = !MCVersion.isOlderThan(MCVersion.v1_16_R3);
    private static final int FULL_UPDATE_INTERVAL_SECONDS = 10;

    private final Plugin plugin;
    private final Screen screen;
    private final ViewerTracker viewerTracker;
    private final FrameChunkReader reader;
    private final DirtyRect[][] diffCache;
    private final int fullUpdateIntervalFrames;

    private double frameCursor = 0.0;
    private byte[][] lastFrame;
    private Set<UUID> previousViewers = new HashSet<>();
    private int ticksSinceFullUpdate = 0;

    public PlaybackSession(Plugin plugin, Screen screen, ViewerTracker viewerTracker) {
        this.plugin = plugin;
        this.screen = screen;
        this.viewerTracker = viewerTracker;
        ScreenMetadata meta = screen.getMetadata();
        this.reader = new FrameChunkReader(screen.getDirectory(), meta.mapIds.length);
        this.diffCache = new DirtyRect[Math.max(1, meta.frameCount)][];
        this.fullUpdateIntervalFrames = Math.max(1, (int) Math.round(meta.effectiveFrameRate() * FULL_UPDATE_INTERVAL_SECONDS));
    }

    public void tick() {
        if (!screen.isActive()) {
            return;
        }
        ScreenMetadata meta = screen.getMetadata();
        if (meta.frameCount <= 0) {
            return;
        }

        Set<UUID> activeViewers = viewerTracker.getActiveViewers(meta.mapIds);
        if (activeViewers.isEmpty()) {
            // Pause I/O and diff calculation while nobody is watching this screen.
            previousViewers = activeViewers;
            return;
        }

        try {
            if (screen.isPausing()) {
                tickPaused(meta, activeViewers);
            } else {
                tickPlaying(meta, activeViewers);
            }
            previousViewers = activeViewers;
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to read frame for screen '" + meta.name + "': " + e.getMessage());
        }
    }

    private void tickPaused(ScreenMetadata meta, Set<UUID> activeViewers) throws IOException {
        int currentIndex = normalizeFrameIndex((int) frameCursor, meta.frameCount);
        byte[][] frameTiles = null;
        for (UUID uuid : activeViewers) {
            if (!previousViewers.contains(uuid)) {
                if (frameTiles == null) {
                    frameTiles = reader.readFrame(currentIndex);
                }
                sendFullFrame(uuid, meta.mapIds, frameTiles);
            }
        }
    }

    private void tickPlaying(ScreenMetadata meta, Set<UUID> activeViewers) throws IOException {
        double step = meta.videoFrameRate / meta.effectiveFrameRate();
        double nextCursor = frameCursor + step;
        if (nextCursor >= meta.frameCount) {
            nextCursor %= meta.frameCount;
        }
        int targetFrame = normalizeFrameIndex((int) nextCursor, meta.frameCount);
        byte[][] pixelData = reader.readFrame(targetFrame);
        frameCursor = nextCursor;

        DirtyRect[] rects = diffCache[targetFrame];
        if (rects == null && lastFrame != null) {
            rects = FrameDiffCalculator.computeAll(lastFrame, pixelData);
            diffCache[targetFrame] = rects;
        }
        lastFrame = pixelData;

        if (rects != null && !viewerTracker.getDebugViewers().isEmpty()) {
            showDebugParticles(rects, meta.mapIds);
        }

        boolean forceFullUpdate = ticksSinceFullUpdate >= fullUpdateIntervalFrames;
        if (forceFullUpdate) {
            ticksSinceFullUpdate = 0;
        } else {
            ticksSinceFullUpdate++;
        }

        List<MapPacket> sharedDiffPackets = null;
        for (UUID uuid : activeViewers) {
            if (!forceFullUpdate && rects != null && previousViewers.contains(uuid)) {
                if (sharedDiffPackets == null) {
                    sharedDiffPackets = buildDiffPackets(meta.mapIds, rects, pixelData);
                }
                sendPackets(uuid, sharedDiffPackets);
            } else {
                sendFullFrame(uuid, meta.mapIds, pixelData);
            }
        }
    }

    private static int normalizeFrameIndex(int index, int frameCount) {
        int mod = index % frameCount;
        return mod < 0 ? mod + frameCount : mod;
    }

    private static List<MapPacket> buildDiffPackets(int[] mapIds, DirtyRect[] rects, byte[][] pixelData) {
        List<MapPacket> packets = new ArrayList<>();
        for (int i = 0; i < rects.length; i++) {
            MapPacket pkt = rects[i].toMapPacket(mapIds[i], pixelData[i], TRIM_PAYLOAD);
            if (pkt != null) {
                packets.add(pkt);
            }
        }
        return packets;
    }

    private static void sendFullFrame(UUID uuid, int[] mapIds, byte[][] pixelData) {
        List<MapPacket> packets = new ArrayList<>(mapIds.length);
        for (int i = 0; i < mapIds.length; i++) {
            packets.add(new MapPacket(mapIds[i], pixelData[i]));
        }
        sendPackets(uuid, packets);
    }

    private static void sendPackets(UUID uuid, List<MapPacket> packets) {
        if (packets.isEmpty()) {
            return;
        }
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) {
            PacketSender.sendPacket(player, packets);
        }
    }

    private void showDebugParticles(DirtyRect[] rects, int[] mapIds) {
        List<UUID> targets = new ArrayList<>(viewerTracker.getDebugViewers());
        if (targets.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (UUID uuid : targets) {
                Player player = Bukkit.getPlayer(uuid);
                if (player == null || !player.isOnline()) {
                    continue;
                }
                for (Entity entity : player.getNearbyEntities(15.0, 15.0, 15.0)) {
                    if (!(entity instanceof ItemFrame)) {
                        continue;
                    }
                    ItemFrame itemFrame = (ItemFrame) entity;
                    ItemStack is = itemFrame.getItem();
                    if (is == null || is.getType() != Material.MAP) {
                        continue;
                    }
                    Integer mapId = ScreenItemNBT.getMapId(is);
                    if (mapId == null) {
                        continue;
                    }
                    int tileIdx = findMapIndex(mapIds, mapId);
                    if (tileIdx < 0 || tileIdx >= rects.length) {
                        continue;
                    }
                    DirtyRect rect = rects[tileIdx];
                    if (rect.noChange) {
                        continue;
                    }
                    LocationUtil lu = new LocationUtil(itemFrame.getLocation(), itemFrame.getRotation());
                    Location start = lu.clone().addLocalCoordinate(1.0 / 128 * (rect.startX - 64), -1.0 / 128 * (rect.startY - 64), 0.1);
                    Location end = lu.clone().addLocalCoordinate(1.0 / 128 * (rect.endX - 64), -1.0 / 128 * (rect.endY - 64), 0.1);
                    ParticleManager.spawnSquare(start, end, player, Particle.REDSTONE, 0, 255, 0);
                }
            }
        });
    }

    private static int findMapIndex(int[] mapIds, int targetId) {
        for (int i = 0; i < mapIds.length; i++) {
            if (mapIds[i] == targetId) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void close() {
        try {
            reader.close();
        } catch (IOException ignored) {
        }
    }
}
