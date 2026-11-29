package fox.ryukkun_.vividmotion.media;

import java.nio.ByteBuffer;

public interface DitherAlgorithm {
    /**
     * Converts an ABGR image buffer into Minecraft map palette bytes.
     *
     * @param abgr             ABGR byte buffer positioned arbitrarily (will be rewound)
     * @param width            image width in pixels
     * @param height           image height in pixels
     * @param rowStridePadding extra padding bytes at the end of each row
     * @param lut              color lookup table
     * @return map palette byte array of length {@code width * height}
     */
    byte[] encode(ByteBuffer abgr, int width, int height, int rowStridePadding, ColorPaletteLut lut);
}
