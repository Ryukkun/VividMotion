package fox.ryukkun_.vividmotion.playback;

import fox.ryukkun_.vividmotion.config.PluginConfig;
import fox.ryukkun_.vividmotion.screen.Screen;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public class PlaybackScheduler {
    private final Plugin plugin;
    private final PluginConfig config;
    private final ViewerTracker viewerTracker;
    private final ScheduledExecutorService executor;
    private final ConcurrentHashMap<String, ScheduledEntry> sessions = new ConcurrentHashMap<>();

    public PlaybackScheduler(Plugin plugin, PluginConfig config, ViewerTracker viewerTracker) {
        this.plugin = plugin;
        this.config = config;
        this.viewerTracker = viewerTracker;
        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        this.executor = Executors.newScheduledThreadPool(threads, r -> {
            Thread t = new Thread(r, "VividMotion-Playback");
            t.setDaemon(true);
            return t;
        });
    }

    public void start(Screen screen) {
        stop(screen.getName());
        double fps = Math.max(0.1, screen.getMetadata().effectiveFrameRate());
        long periodMs = Math.max(10L, Math.round(1000.0 / fps));
        PlaybackSession session = new PlaybackSession(plugin, config, screen, viewerTracker);
        ScheduledFuture<?> future = executor.scheduleAtFixedRate(session::tick, 0L, periodMs, TimeUnit.MILLISECONDS);
        sessions.put(screen.getName(), new ScheduledEntry(session, future));
    }

    public void stop(String screenName) {
        ScheduledEntry entry = sessions.remove(screenName);
        if (entry != null) {
            entry.future.cancel(false);
            entry.session.close();
        }
    }

    public void shutdown() {
        for (String name : sessions.keySet()) {
            stop(name);
        }
        executor.shutdownNow();
    }

    private static class ScheduledEntry {
        final PlaybackSession session;
        final ScheduledFuture<?> future;

        ScheduledEntry(PlaybackSession session, ScheduledFuture<?> future) {
            this.session = session;
            this.future = future;
        }
    }
}
