package fox.ryukkun_.vividmotion.media;

public class FFprobeResult {
    public final int width;
    public final int height;
    public final double frameRate;
    public final int estimatedTotalFrames;
    public final boolean stillImage;

    public FFprobeResult(int width, int height, double frameRate, int estimatedTotalFrames, boolean stillImage) {
        this.width = width;
        this.height = height;
        this.frameRate = frameRate;
        this.estimatedTotalFrames = estimatedTotalFrames;
        this.stillImage = stillImage;
    }
}
