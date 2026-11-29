package fox.ryukkun_.vividmotion.storage;

public class ScreenMetadata {
    public int schemaVersion = 1;
    public String name;
    public int width;
    public int height;
    public int mapWidth;
    public int mapHeight;
    public int[] mapIds;
    public byte backgroundColor;
    public double videoFrameRate;
    public double playbackFrameRate;
    public int frameCount;
    public boolean isPicture;
    public boolean isPausing;

    public ScreenMetadata() {}

    public ScreenMetadata(
            String name,
            int width,
            int height,
            int mapWidth,
            int mapHeight,
            int[] mapIds,
            byte backgroundColor,
            double videoFrameRate,
            double playbackFrameRate,
            int frameCount,
            boolean isPicture,
            boolean isPausing
    ) {
        this.name = name;
        this.width = width;
        this.height = height;
        this.mapWidth = mapWidth;
        this.mapHeight = mapHeight;
        this.mapIds = mapIds;
        this.backgroundColor = backgroundColor;
        this.videoFrameRate = videoFrameRate;
        this.playbackFrameRate = playbackFrameRate;
        this.frameCount = frameCount;
        this.isPicture = isPicture;
        this.isPausing = isPausing;
    }

    public double effectiveFrameRate() {
        return Math.min(playbackFrameRate, videoFrameRate);
    }
}
