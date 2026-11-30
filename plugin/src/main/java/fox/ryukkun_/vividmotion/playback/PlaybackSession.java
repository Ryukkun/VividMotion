package fox.ryukkun_.vividmotion.playback;

import fox.ryukkun_.MapPacket;
import fox.ryukkun_.vividmotion.config.PluginConfig;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlaybackSession implements AutoCloseable {
    private static final boolean TRIM_PAYLOAD = !MCVersion.isOlderThan(MCVersion.v1_16_R3);
    private static final int FULL_UPDATE_INTERVAL_SECONDS = 10;

    private final Plugin plugin;
    private final PluginConfig config;
    private final Screen screen;
    private final ViewerTracker viewerTracker;
    private final FrameChunkReader reader;
    private final DirtyRect[][][] diffCache;
    private final int staggeredTilesPerTick;

    private final byte[][] bufferA;
    private final byte[][] bufferB;
    private boolean useBufferA = true;
    private boolean hasPreviousFrame = false;

    private double frameCursor = 0.0;
    private long playTickCounter = 0L;
    private Map<UUID, Set<Integer>> previousVisibleByViewer = Collections.emptyMap();
    private final Map<UUID, Set<Integer>> deferredTilesByViewer = new HashMap<>();
    private volatile boolean locationDiscoveryRequested = false;
    private int staggerCursor = 0;

    public PlaybackSession(Plugin plugin, PluginConfig config, Screen screen, ViewerTracker viewerTracker) {
        this.plugin = plugin;
        this.config = config;
        this.screen = screen;
        this.viewerTracker = viewerTracker;
        ScreenMetadata meta = screen.getMetadata();
        int tileCount = meta.mapIds.length;
        this.reader = new FrameChunkReader(screen.getDirectory(), tileCount);
        this.diffCache = new DirtyRect[Math.max(1, meta.frameCount)][][];
        this.bufferA = new byte[tileCount][128 * 128];
        this.bufferB = new byte[tileCount][128 * 128];

        int fullCycleFrames = Math.max(1, (int) Math.round(meta.effectiveFrameRate() * FULL_UPDATE_INTERVAL_SECONDS));
        this.staggeredTilesPerTick = Math.max(1, (tileCount + fullCycleFrames - 1) / fullCycleFrames);
    }

    public void tick() {
        if (!screen.isActive()) {
            return;
        }
        ScreenMetadata meta = screen.getMetadata();
        if (meta.frameCount <= 0) {
            return;
        }

        Map<UUID, Set<Integer>> visibleByViewer = viewerTracker.getVisibleMapIdsByViewer(meta.mapIds);
        if (visibleByViewer.isEmpty()) {
            previousVisibleByViewer = Collections.emptyMap();
            deferredTilesByViewer.clear();
            return;
        }

        try {
            if (screen.isPausing()) {
                tickPaused(meta, visibleByViewer);
            } else {
                tickPlaying(meta, visibleByViewer);
            }
            previousVisibleByViewer = visibleByViewer;
            deferredTilesByViewer.keySet().retainAll(visibleByViewer.keySet());
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to read frame for screen '" + meta.name + "': " + e.getMessage());
        }
    }

    private void tickPaused(ScreenMetadata meta, Map<UUID, Set<Integer>> visibleByViewer) throws IOException {
        int currentIndex = normalizeFrameIndex((int) frameCursor, meta.frameCount);
        byte[][] frameTiles = null;
        List<PacketSender.CompiledPacket> fullPackets = null;

        for (Map.Entry<UUID, Set<Integer>> entry : visibleByViewer.entrySet()) {
            UUID uuid = entry.getKey();
            Set<Integer> visibleIds = entry.getValue();
            Set<Integer> prevIds = previousVisibleByViewer.getOrDefault(uuid, Collections.emptySet());
            if (prevIds.containsAll(visibleIds)) {
                continue;
            }
            if (frameTiles == null) {
                frameTiles = useBufferA ? bufferA : bufferB;
                reader.readFrameInto(currentIndex, frameTiles);
                fullPackets = compileFullPackets(meta.mapIds, frameTiles);
            }
            List<PacketSender.CompiledPacket> toSend = new ArrayList<>();
            for (PacketSender.CompiledPacket pkt : fullPackets) {
                if (visibleIds.contains(pkt.mapId) && !prevIds.contains(pkt.mapId)) {
                    toSend.add(pkt);
                }
            }
            sendCompiledToPlayer(uuid, toSend);
        }
    }

    private void tickPlaying(ScreenMetadata meta, Map<UUID, Set<Integer>> visibleByViewer) throws IOException {
        playTickCounter++;
        double step = meta.videoFrameRate / meta.effectiveFrameRate();
        double nextCursor = frameCursor + step;
        if (nextCursor >= meta.frameCount) {
            nextCursor %= meta.frameCount;
        }
        int targetFrame = normalizeFrameIndex((int) nextCursor, meta.frameCount);

        byte[][] currentTiles = useBufferA ? bufferA : bufferB;
        byte[][] previousTiles = useBufferA ? bufferB : bufferA;
        reader.readFrameInto(targetFrame, currentTiles);
        useBufferA = !useBufferA;
        frameCursor = nextCursor;

        DirtyRect[][] rects = diffCache[targetFrame];
        if (rects == null && hasPreviousFrame) {
            rects = FrameDiffCalculator.computeAll(previousTiles, currentTiles, config.getMinChangedPixels(), TRIM_PAYLOAD);
            diffCache[targetFrame] = rects;
        }
        hasPreviousFrame = true;

        if (rects != null && !viewerTracker.getDebugViewers().isEmpty()) {
            showDebugParticles(rects, meta.mapIds);
        }

        // Lazy-discover screen frame coordinates once if loaded from disk without placement event.
        ViewerPose.ScreenLocation screenCenter = viewerTracker.getScreenCenter(meta.mapIds);
        if (screenCenter == null && !locationDiscoveryRequested) {
            discoverScreenLocations(meta.mapIds, visibleByViewer.keySet());
        }

        int tileCount = meta.mapIds.length;
        boolean[] refreshTile = new boolean[tileCount];
        for (int i = 0; i < staggeredTilesPerTick; i++) {
            refreshTile[(staggerCursor + i) % tileCount] = true;
        }
        staggerCursor = (staggerCursor + staggeredTilesPerTick) % tileCount;

        boolean viewCulling = config.isViewCullingEnabled();
        boolean distanceLod = config.isDistanceLodEnabled();
        int maxBytesPerTick = config.getMaxBytesPerTickPerPlayer();

        Map<Integer, List<PacketSender.CompiledPacket>> diffPacketsByMapId = null;
        Map<Integer, PacketSender.CompiledPacket> fullPacketByMapId = null;

        for (Map.Entry<UUID, Set<Integer>> entry : visibleByViewer.entrySet()) {
            UUID uuid = entry.getKey();
            Set<Integer> visibleIds = entry.getValue();
            Set<Integer> prevIds = previousVisibleByViewer.getOrDefault(uuid, Collections.emptySet());
            Set<Integer> prevDeferred = deferredTilesByViewer.getOrDefault(uuid, Collections.emptySet());

            int stride = ViewerPose.evaluateFrameStride(
                    viewerTracker.getPlayerPose(uuid), screenCenter, viewCulling, distanceLod
            );
            if (stride == 0 || (stride > 1 && (playTickCounter % stride != 0))) {
                // Record changed tiles so the viewer catches up cleanly on their next active tick.
                if (rects != null) {
                    Set<Integer> deferred = deferredTilesByViewer.computeIfAbsent(uuid, k -> new HashSet<>());
                    for (int tileIdx = 0; tileIdx < tileCount; tileIdx++) {
                        if (rects[tileIdx] != null && rects[tileIdx].length > 0 && visibleIds.contains(meta.mapIds[tileIdx])) {
                            deferred.add(tileIdx);
                        }
                    }
                }
                continue;
            }

            if (rects != null && diffPacketsByMapId == null) {
                diffPacketsByMapId = compileDiffPacketsByMapId(meta.mapIds, rects, currentTiles);
            }

            List<BandwidthBudgetSelector.TileCandidate<PacketSender.CompiledPacket>> candidates = new ArrayList<>();
            for (int tileIdx = 0; tileIdx < tileCount; tileIdx++) {
                int mapId = meta.mapIds[tileIdx];
                if (!visibleIds.contains(mapId)) {
                    continue;
                }
                boolean isInitial = !prevIds.contains(mapId);
                boolean needsFull = (diffPacketsByMapId == null)
                        || refreshTile[tileIdx]
                        || isInitial
                        || prevDeferred.contains(tileIdx);

                if (needsFull) {
                    if (fullPacketByMapId == null) {
                        fullPacketByMapId = compileFullPacketsMap(meta.mapIds, currentTiles);
                    }
                    PacketSender.CompiledPacket fullPkt = fullPacketByMapId.get(mapId);
                    candidates.add(new BandwidthBudgetSelector.TileCandidate<>(
                            tileIdx, Collections.singletonList(fullPkt), fullPkt.payloadBytes, isInitial
                    ));
                } else {
                    List<PacketSender.CompiledPacket> tileDiffs = diffPacketsByMapId.get(mapId);
                    if (tileDiffs != null && !tileDiffs.isEmpty()) {
                        int bytes = 0;
                        for (PacketSender.CompiledPacket p : tileDiffs) {
                            bytes += p.payloadBytes;
                        }
                        candidates.add(new BandwidthBudgetSelector.TileCandidate<>(
                                tileIdx, tileDiffs, bytes, false
                        ));
                    }
                }
            }

            BandwidthBudgetSelector.SelectionResult<PacketSender.CompiledPacket> selection =
                    BandwidthBudgetSelector.select(candidates, prevDeferred, maxBytesPerTick);
            if (selection.deferredTiles.isEmpty()) {
                deferredTilesByViewer.remove(uuid);
            } else {
                deferredTilesByViewer.put(uuid, selection.deferredTiles);
            }
            sendCompiledToPlayer(uuid, selection.selectedPackets);
        }
    }

    private void discoverScreenLocations(int[] mapIds, Set<UUID> viewerIds) {
        locationDiscoveryRequested = true;
        List<UUID> snapshot = new ArrayList<>(viewerIds);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (UUID uuid : snapshot) {
                Player player = Bukkit.getPlayer(uuid);
                if (player == null || !player.isOnline()) {
                    continue;
                }
                for (Entity entity : player.getNearbyEntities(48.0, 48.0, 48.0)) {
                    if (!(entity instanceof ItemFrame)) {
                        continue;
                    }
                    Integer mapId = ScreenItemNBT.getMapId(((ItemFrame) entity).getItem());
                    if (mapId != null && findMapIndex(mapIds, mapId) >= 0) {
                        viewerTracker.recordMapLocation(mapId, entity.getLocation());
                    }
                }
            }
        });
    }

    private static Map<Integer, List<PacketSender.CompiledPacket>> compileDiffPacketsByMapId(
            int[] mapIds,
            DirtyRect[][] rectsByTile,
            byte[][] pixelData
    ) {
        Map<Integer, List<PacketSender.CompiledPacket>> byMapId = new HashMap<>();
        List<MapPacket> raw = new ArrayList<>();
        for (int i = 0; i < rectsByTile.length; i++) {
            DirtyRect[] tileRects = rectsByTile[i];
            if (tileRects == null || tileRects.length == 0) {
                continue;
            }
            for (DirtyRect rect : tileRects) {
                MapPacket pkt = rect.toMapPacket(mapIds[i], pixelData[i], TRIM_PAYLOAD);
                if (pkt != null) {
                    raw.add(pkt);
                }
            }
        }
        for (PacketSender.CompiledPacket compiled : PacketSender.compilePackets(raw)) {
            byMapId.computeIfAbsent(compiled.mapId, k -> new ArrayList<>(2)).add(compiled);
        }
        return byMapId;
    }

    private static List<PacketSender.CompiledPacket> compileFullPackets(int[] mapIds, byte[][] pixelData) {
        List<MapPacket> raw = new ArrayList<>(mapIds.length);
        for (int i = 0; i < mapIds.length; i++) {
            raw.add(new MapPacket(mapIds[i], pixelData[i]));
        }
        return PacketSender.compilePackets(raw);
    }

    private static Map<Integer, PacketSender.CompiledPacket> compileFullPacketsMap(int[] mapIds, byte[][] pixelData) {
        List<PacketSender.CompiledPacket> compiled = compileFullPackets(mapIds, pixelData);
        Map<Integer, PacketSender.CompiledPacket> byMapId = new HashMap<>(compiled.size());
        for (PacketSender.CompiledPacket pkt : compiled) {
            byMapId.put(pkt.mapId, pkt);
        }
        return byMapId;
    }

    private static void sendCompiledToPlayer(UUID uuid, List<PacketSender.CompiledPacket> packets) {
        if (packets.isEmpty()) {
            return;
        }
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) {
            PacketSender.sendCompiled(player, packets);
        }
    }

    private static int normalizeFrameIndex(int index, int frameCount) {
        int mod = index % frameCount;
        return mod < 0 ? mod + frameCount : mod;
    }

    private void showDebugParticles(DirtyRect[][] rectsByTile, int[] mapIds) {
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
                    if (tileIdx < 0 || tileIdx >= rectsByTile.length) {
                        continue;
                    }
                    DirtyRect[] tileRects = rectsByTile[tileIdx];
                    if (tileRects == null || tileRects.length == 0) {
                        continue;
                    }
                    LocationUtil lu = new LocationUtil(itemFrame.getLocation(), itemFrame.getRotation());
                    for (DirtyRect rect : tileRects) {
                        if (rect.noChange) {
                            continue;
                        }
                        Location start = lu.clone().addLocalCoordinate(1.0 / 128 * (rect.startX - 64), -1.0 / 128 * (rect.startY - 64), 0.1);
                        Location end = lu.clone().addLocalCoordinate(1.0 / 128 * (rect.endX - 64), -1.0 / 128 * (rect.endY - 64), 0.1);
                        ParticleManager.spawnSquare(start, end, player, Particle.REDSTONE, 0, 255, 0);
                    }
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
