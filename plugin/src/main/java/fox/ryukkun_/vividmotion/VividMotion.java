package fox.ryukkun_.vividmotion;

import fox.ryukkun_.MapGetter;
import fox.ryukkun_.MapUtil_1_12_R1;
import fox.ryukkun_.MapUtil_1_13_R2;
import fox.ryukkun_.vividmotion.command.ScreenCommand;
import fox.ryukkun_.vividmotion.command.VividMotionCommand;
import fox.ryukkun_.vividmotion.config.PluginConfig;
import fox.ryukkun_.vividmotion.listener.ScreenBreakListener;
import fox.ryukkun_.vividmotion.listener.ScreenInteractListener;
import fox.ryukkun_.vividmotion.listener.ScreenItemSelectListener;
import fox.ryukkun_.vividmotion.listener.ScreenPlacementListener;
import fox.ryukkun_.vividmotion.media.FFmpegMediaSource;
import fox.ryukkun_.vividmotion.media.MinecraftPalette;
import fox.ryukkun_.vividmotion.platform.MCVersion;
import fox.ryukkun_.vividmotion.playback.PlaybackScheduler;
import fox.ryukkun_.vividmotion.playback.ViewerTracker;
import fox.ryukkun_.vividmotion.screen.Screen;
import fox.ryukkun_.vividmotion.screen.ScreenImportService;
import fox.ryukkun_.vividmotion.screen.ScreenPlacementService;
import fox.ryukkun_.vividmotion.screen.ScreenRegistry;
import fox.ryukkun_.vividmotion.storage.MapIdPool;
import fox.ryukkun_.vividmotion.storage.MetadataStore;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public final class VividMotion extends JavaPlugin {
    private ScreenRegistry registry;
    private MetadataStore metadataStore;
    private ScreenImportService importService;

    @Override
    public void onEnable() {
        MCVersion.init(getLogger());

        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();

        PluginConfig config = new PluginConfig(this);
        Path mapDataRoot = getDataFolder().toPath().resolve("MapData");
        Path palettePng = getDataFolder().toPath().resolve("palette.png");
        try {
            Files.createDirectories(mapDataRoot);
        } catch (IOException e) {
            getLogger().warning("Failed to create MapData directory: " + e.getMessage());
        }

        MinecraftPalette palette = MinecraftPalette.loadFromBukkit();
        try {
            palette.writePalettePng(palettePng);
        } catch (IOException e) {
            getLogger().warning("Failed to write palette.png: " + e.getMessage());
        }

        MapGetter mapGetter = createMapGetter();
        this.registry = new ScreenRegistry();
        this.metadataStore = new MetadataStore();
        MapIdPool mapIdPool = new MapIdPool(mapDataRoot);
        try {
            mapIdPool.load();
        } catch (IOException e) {
            getLogger().warning("Failed to load reusable_map_ids.json: " + e.getMessage());
        }

        ViewerTracker viewerTracker = new ViewerTracker();
        PlaybackScheduler playbackScheduler = new PlaybackScheduler(this, config, viewerTracker);
        ScreenPlacementService placementService = new ScreenPlacementService(this);
        this.importService = new ScreenImportService(
                this, mapDataRoot, config, mapGetter, registry,
                metadataStore, mapIdPool, viewerTracker, playbackScheduler, palettePng, palette
        );
        this.importService.loadExistingScreens();

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new ScreenPlacementListener(registry, viewerTracker), this);
        pm.registerEvents(new ScreenItemSelectListener(this, registry, placementService), this);
        pm.registerEvents(new ScreenBreakListener(registry), this);
        if (!MCVersion.isNewerThan(MCVersion.v1_16_R1)) {
            pm.registerEvents(new ScreenInteractListener(), this);
        }

        registerCommand("screen", new ScreenCommand(registry, importService, placementService));
        registerCommand("vividmotion", new VividMotionCommand(config, viewerTracker, palette));

        CompletableFuture.runAsync(() -> checkExternalFfmpeg(config));
    }

    private void checkExternalFfmpeg(PluginConfig config) {
        String ffmpeg = config.getFfmpegPath();
        String ffprobe = config.getFfprobePath();
        if (!FFmpegMediaSource.isExecutableAvailable(ffmpeg)) {
            getLogger().warning("外部 ffmpeg が見つかりませんでした (" + ffmpeg + ")。PATH を通すか config.yml の ffmpegPath を設定してください。");
        }
        if (!FFmpegMediaSource.isExecutableAvailable(ffprobe)) {
            getLogger().warning("外部 ffprobe が見つかりませんでした (" + ffprobe + ")。PATH を通すか config.yml の ffprobePath を設定してください。");
        }
    }

    @Override
    public void onDisable() {
        if (importService != null) {
            importService.shutdown();
        }
        if (registry != null && metadataStore != null) {
            for (Screen screen : registry.all()) {
                if (screen.getMetadata().frameCount > 0) {
                    try {
                        metadataStore.save(screen.getDirectory(), screen.getMetadata());
                    } catch (IOException e) {
                        getLogger().warning("Failed to save metadata for '" + screen.getName() + "': " + e.getMessage());
                    }
                }
            }
        }
    }

    private void registerCommand(String name, TabExecutor executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }

    private static MapGetter createMapGetter() {
        if (MCVersion.isNewerThan(MCVersion.v1_13_R2)) {
            return new MapUtil_1_13_R2();
        }
        return new MapUtil_1_12_R1();
    }
}
