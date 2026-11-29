package fox.ryukkun_.vividmotion.screen;

import fox.ryukkun_.vividmotion.storage.ScreenMetadata;

import java.nio.file.Path;

public class Screen {
    private final ScreenMetadata metadata;
    private final Path directory;
    private volatile boolean active = true;

    public Screen(ScreenMetadata metadata, Path directory) {
        this.metadata = metadata;
        this.directory = directory;
    }

    public ScreenMetadata getMetadata() {
        return metadata;
    }

    public Path getDirectory() {
        return directory;
    }

    public String getName() {
        return metadata.name;
    }

    public boolean isPausing() {
        return metadata.isPausing;
    }

    public void setPausing(boolean pausing) {
        metadata.isPausing = pausing;
    }

    public boolean isActive() {
        return active;
    }

    public void deactivate() {
        this.active = false;
    }
}
