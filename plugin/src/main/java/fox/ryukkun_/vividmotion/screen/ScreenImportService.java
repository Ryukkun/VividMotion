package fox.ryukkun_.vividmotion.screen;

import fox.ryukkun_.MapGetter;
import fox.ryukkun_.MapPacket;
import fox.ryukkun_.vividmotion.config.PluginConfig;
import fox.ryukkun_.vividmotion.media.EncodeType;
import fox.ryukkun_.vividmotion.media.FFmpegMediaSource;
import fox.ryukkun_.vividmotion.media.MapTileSplitter;
import fox.ryukkun_.vividmotion.media.MinecraftPalette;
import fox.ryukkun_.vividmotion.platform.MCLogger;
import fox.ryukkun_.vividmotion.platform.MapManager;
import fox.ryukkun_.vividmotion.platform.PacketSender;
import fox.ryukkun_.vividmotion.playback.PictureRenderer;
import fox.ryukkun_.vividmotion.playback.PlaybackScheduler;
import fox.ryukkun_.vividmotion.playback.ViewerTracker;
import fox.ryukkun_.vividmotion.storage.FrameChunkReader;
import fox.ryukkun_.vividmotion.storage.FrameChunkWriter;
import fox.ryukkun_.vividmotion.storage.MapIdPool;
import fox.ryukkun_.vividmotion.storage.MetadataStore;
import fox.ryukkun_.vividmotion.storage.ScreenMetadata;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Stream;

public class ScreenImportService {
    private final Plugin plugin;
    private final Path mapDataRoot;
    private final PluginConfig config;
    private final MapGetter mapGetter;
    private final ScreenRegistry registry;
    private final MetadataStore metadataStore;
    private final MapIdPool mapIdPool;
    private final ViewerTracker viewerTracker;
    private final PlaybackScheduler playbackScheduler;
    private final Path palettePng;
    private final MinecraftPalette palette;
    private final ExecutorService importExecutor;

    public ScreenImportService(
            Plugin plugin,
            Path mapDataRoot,
            PluginConfig config,
            MapGetter mapGetter,
            ScreenRegistry registry,
            MetadataStore metadataStore,
            MapIdPool mapIdPool,
            ViewerTracker viewerTracker,
            PlaybackScheduler playbackScheduler,
            Path palettePng,
            MinecraftPalette palette
    ) {
        this.plugin = plugin;
        this.mapDataRoot = mapDataRoot;
        this.config = config;
        this.mapGetter = mapGetter;
        this.registry = registry;
        this.metadataStore = metadataStore;
        this.mapIdPool = mapIdPool;
        this.viewerTracker = viewerTracker;
        this.playbackScheduler = playbackScheduler;
        this.palettePng = palettePng;
        this.palette = palette;
        this.importExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "VividMotion-Import");
            t.setDaemon(true);
            return t;
        });
    }

    public void loadExistingScreens() {
        if (!Files.isDirectory(mapDataRoot)) {
            return;
        }
        try (Stream<Path> dirs = Files.list(mapDataRoot)) {
            dirs.filter(Files::isDirectory).forEach(dir -> {
                Path metaFile = dir.resolve(MetadataStore.FILE_NAME);
                if (!Files.isRegularFile(metaFile)) {
                    return;
                }
                try {
                    ScreenMetadata meta = metadataStore.load(metaFile);
                    Screen screen = new Screen(meta, dir);
                    registry.register(screen);
                    attachRenderersOnMainThread(screen);
                } catch (Exception e) {
                    plugin.getLogger().warning("Failed to load screen from " + metaFile + ": " + e.getMessage());
                }
            });
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to scan MapData directory: " + e.getMessage());
        }
    }

    public void importAsync(
            String name,
            String input,
            World world,
            CommandSender requester,
            Consumer<Screen> onPreparedOnMainThread
    ) {
        importAsync(name, input, null, null, world, requester, onPreparedOnMainThread);
    }

    public void importAsync(
            String name,
            String input,
            Integer maxTileWidth,
            Integer maxTileHeight,
            World world,
            CommandSender requester,
            Consumer<Screen> onPreparedOnMainThread
    ) {
        MCLogger.sendMessage(requester, MCLogger.Level.Info, "スクリーン '" + name + "' の読み込みを開始します...");
        importExecutor.submit(() -> {
            FFmpegMediaSource source = null;
            try {
                final double targetFps = config.getFps();
                final EncodeType encodeType = config.getEncodeType();
                final byte bgColor = config.getBackgroundColor();
                source = FFmpegMediaSource.open(
                        input, targetFps, encodeType, palettePng, palette,
                        maxTileWidth, maxTileHeight, config.isDenoiseEnabled(),
                        config.getFfmpegPath(), config.getFfprobePath()
                );
                final FFmpegMediaSource openedSource = source;
                final int width = openedSource.getWidth();
                final int height = openedSource.getHeight();
                final double videoFps = openedSource.getFrameRate();
                final int mapWidth = (width + 127) / 128;
                final int mapHeight = (height + 127) / 128;
                final Path screenDir = mapDataRoot.resolve(name);

                CompletableFuture<Screen> screenFuture = new CompletableFuture<>();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    try {
                        int tileCount = mapWidth * mapHeight;
                        int[] mapIds = mapIdPool.allocate(tileCount, () -> createBlankMap(world));
                        for (int mapId : mapIds) {
                            MapView view = mapGetter.getMap(mapId);
                            resetMapView(view);
                            view.addRenderer(viewerTracker.createDetector());
                        }
                        ScreenMetadata meta = new ScreenMetadata(
                                name, width, height, mapWidth, mapHeight, mapIds,
                                bgColor, videoFps, targetFps, 0, false, false
                        );
                        Screen screen = new Screen(meta, screenDir);
                        registry.register(screen);
                        if (onPreparedOnMainThread != null) {
                            onPreparedOnMainThread.accept(screen);
                        }
                        screenFuture.complete(screen);
                    } catch (Exception e) {
                        screenFuture.completeExceptionally(e);
                    }
                });

                Screen screen = screenFuture.join();
                convertAndStore(screen, openedSource, targetFps, requester);
            } catch (Throwable e) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Screen import failed for '" + name + "'", e);
                MCLogger.syncSendMessage(plugin, requester, MCLogger.Level.Error, "読み込みに失敗しました: " + e.getMessage());
                if (source != null) {
                    source.close();
                }
            }
        });
    }

    private void convertAndStore(
            Screen screen,
            FFmpegMediaSource source,
            double targetFps,
            CommandSender requester
    ) {
        ScreenMetadata meta = screen.getMetadata();
        double videoFps = source.getFrameRate();
        int snapThresholdSq = config.getColorSnapThresholdSq();
        byte[] previousEncoded = null;
        int frameCount = 0;
        long lastProgressNotify = 0L;
        int estimatedTotal = source.getEstimatedTotalFrames();

        try (FFmpegMediaSource autoCloseSource = source;
             FrameChunkWriter writer = new FrameChunkWriter(screen.getDirectory())) {
            while (screen.isActive() && plugin.isEnabled()) {
                byte[] encoded = autoCloseSource.readFrame();
                if (encoded == null) {
                    break;
                }
                if (previousEncoded != null && snapThresholdSq > 0) {
                    palette.stabilizeFrame(previousEncoded, encoded, snapThresholdSq);
                }
                previousEncoded = encoded;

                byte[][] tiles = MapTileSplitter.split(
                        encoded, meta.width, meta.height, meta.mapWidth, meta.mapHeight, meta.backgroundColor
                );
                writer.writeFrame(tiles);
                frameCount++;

                long now = System.currentTimeMillis();
                if (now - lastProgressNotify >= 1000L) {
                    lastProgressNotify = now;
                    sendPreviewTiles(meta.mapIds, tiles);
                    notifyProgress(requester, meta.name, frameCount, estimatedTotal, videoFps, targetFps);
                }
            }
        } catch (IOException e) {
            MCLogger.syncSendMessage(plugin, requester, MCLogger.Level.Error, "変換データの保存・読み込みに失敗しました: " + e.getMessage());
            return;
        }

        if (!screen.isActive() || !plugin.isEnabled()) {
            return;
        }

        meta.frameCount = frameCount;
        meta.isPicture = (frameCount == 1);
        if (targetFps < videoFps) {
            meta.videoFrameRate = targetFps;
        }

        try {
            metadataStore.save(screen.getDirectory(), meta);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save screen.json for '" + meta.name + "': " + e.getMessage());
        }

        finalizeScreenOnMainThread(screen, requester);
    }

    private void finalizeScreenOnMainThread(Screen screen, CommandSender requester) {
        ScreenMetadata meta = screen.getMetadata();
        if (meta.frameCount <= 0) {
            MCLogger.syncSendMessage(plugin, requester, MCLogger.Level.Error, "有効なフレームが1枚も読み込めませんでした。");
            return;
        }

        byte[][] firstFrame;
        try (FrameChunkReader reader = new FrameChunkReader(screen.getDirectory(), meta.mapIds.length)) {
            firstFrame = reader.readFrame(0);
        } catch (IOException e) {
            MCLogger.syncSendMessage(plugin, requester, MCLogger.Level.Error, "変換後のフレーム読み込みに失敗しました: " + e.getMessage());
            return;
        }

        if (meta.isPicture) {
            try {
                Files.deleteIfExists(FrameChunkWriter.chunkFile(screen.getDirectory(), 0));
            } catch (IOException ignored) {
            }
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!screen.isActive()) {
                return;
            }
            for (int i = 0; i < meta.mapIds.length; i++) {
                MapView view = mapGetter.getMap(meta.mapIds[i]);
                resetMapView(view);
                MapManager.setColor(view, firstFrame[i]);
                if (meta.isPicture) {
                    view.addRenderer(new PictureRenderer(firstFrame[i]));
                }
            }
            if (!meta.isPicture) {
                mapGetter.getMap(meta.mapIds[0]).addRenderer(viewerTracker.createDetector());
                for (int i = 1; i < meta.mapIds.length; i++) {
                    mapGetter.getMap(meta.mapIds[i]).addRenderer(viewerTracker.createDetector());
                }
                playbackScheduler.start(screen);
            }
            String kind = meta.isPicture ? "画像" : ("動画 (" + meta.frameCount + "フレーム)");
            MCLogger.sendMessage(requester, MCLogger.Level.Success,
                    "スクリーン '" + meta.name + "' [" + kind + "] の準備が完了しました！ /screen place " + meta.name + " で設置できます。");
        });
    }

    private void attachRenderersOnMainThread(Screen screen) {
        ScreenMetadata meta = screen.getMetadata();
        if (meta.isPicture) {
            return;
        }
        for (int mapId : meta.mapIds) {
            MapView view = mapGetter.getMap(mapId);
            resetMapView(view);
            view.addRenderer(viewerTracker.createDetector());
        }
        playbackScheduler.start(screen);
    }

    public boolean deleteScreen(String name) throws IOException {
        playbackScheduler.stop(name);
        Screen removed = registry.unregister(name);
        if (removed == null) {
            return false;
        }
        mapIdPool.release(removed.getMetadata().mapIds);
        deleteDirectoryRecursively(removed.getDirectory());
        return true;
    }

    private static void deleteDirectoryRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(File::delete);
        }
    }

    public void shutdown() {
        importExecutor.shutdownNow();
        playbackScheduler.shutdown();
    }

    private void sendPreviewTiles(int[] mapIds, byte[][] tiles) {
        Set<UUID> viewers = viewerTracker.getActiveViewers(mapIds);
        if (viewers.isEmpty()) {
            return;
        }
        List<MapPacket> packets = new ArrayList<>(mapIds.length);
        for (int i = 0; i < mapIds.length; i++) {
            packets.add(new MapPacket(mapIds[i], tiles[i]));
        }
        for (UUID uuid : viewers) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                PacketSender.sendPacket(player, packets);
            }
        }
    }

    private void notifyProgress(CommandSender requester, String name, int current, int total, double videoFps, double targetFps) {
        if (!(requester instanceof Player)) {
            return;
        }
        Player player = (Player) requester;
        String text;
        if (total > 0) {
            int expectedOut = Math.max(current, total);
            int percent = Math.min(99, (int) Math.round(current * 100.0 / expectedOut));
            text = ChatColor.AQUA + "変換中 [" + name + "]: " + ChatColor.WHITE + percent + "% (" + current + "/" + expectedOut + "フレーム)";
        } else {
            text = ChatColor.AQUA + "変換中 [" + name + "]: " + ChatColor.WHITE + current + "フレーム処理済み";
        }
        MCLogger.sendActionBar(plugin, player, text);
    }

    private static int createBlankMap(World world) {
        MapView view = Bukkit.createMap(world);
        resetMapView(view);
        return view.getId();
    }

    private static void resetMapView(MapView view) {
        view.setCenterX(Integer.MAX_VALUE);
        view.setCenterZ(Integer.MAX_VALUE);
        view.setScale(MapView.Scale.FARTHEST);
        for (MapRenderer renderer : new ArrayList<>(view.getRenderers())) {
            view.removeRenderer(renderer);
        }
    }
}
