package fox.ryukkun_.vividmotion.media;

import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;

import java.io.File;
import java.net.URL;
import java.util.regex.Pattern;

public class FFmpegMediaSource implements AutoCloseable {
    private static final Pattern URL_PATTERN = Pattern.compile("^https?://.+");

    private final FFmpegFrameGrabber grabber;
    private final int width;
    private final int height;
    private final double frameRate;
    private final int estimatedTotalFrames;

    private FFmpegMediaSource(FFmpegFrameGrabber grabber) throws FFmpegFrameGrabber.Exception {
        this.grabber = grabber;
        avutil.av_log_set_level(avutil.AV_LOG_QUIET);
        this.grabber.setPixelFormat(avutil.AV_PIX_FMT_ABGR);
        this.grabber.start();
        this.width = this.grabber.getImageWidth();
        this.height = this.grabber.getImageHeight();
        double fps = this.grabber.getFrameRate();
        this.frameRate = (fps > 0 && !Double.isNaN(fps) && !Double.isInfinite(fps)) ? fps : 10.0;
        this.estimatedTotalFrames = Math.max(0, this.grabber.getLengthInFrames());
    }

    public static FFmpegMediaSource open(String rawInput) throws Exception {
        String path = rawInput.trim();
        if (URL_PATTERN.matcher(path).find()) {
            return new FFmpegMediaSource(new FFmpegFrameGrabber(new URL(path)));
        }
        if ((path.startsWith("\"") && path.endsWith("\"")) || (path.startsWith("'") && path.endsWith("'"))) {
            if (path.length() >= 2) {
                path = path.substring(1, path.length() - 1);
            }
        }
        File file = new File(path);
        if (!file.exists() || !file.isFile()) {
            throw new IllegalArgumentException("ファイルが見つかりません: " + path);
        }
        return new FFmpegMediaSource(new FFmpegFrameGrabber(file));
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public double getFrameRate() {
        return frameRate;
    }

    public int getEstimatedTotalFrames() {
        return estimatedTotalFrames;
    }

    public Frame readFrame() {
        try {
            Frame f = grabber.grabImage();
            if (f == null || f.image == null) {
                return null;
            }
            return f;
        } catch (FFmpegFrameGrabber.Exception e) {
            return null;
        }
    }

    @Override
    public void close() {
        try {
            grabber.close();
        } catch (Exception ignored) {
        }
    }
}
