package fox.ryukkun_.vividmotion.media;

import java.nio.ByteBuffer;

/** Nearest-color mapping without error diffusion. */
public class NearestDither implements DitherAlgorithm {
    @Override
    public byte[] encode(ByteBuffer abgr, int width, int height, int rowStridePadding, ColorPaletteLut lut) {
        byte[] result = new byte[width * height];
        abgr.rewind();

        int index = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (abgr.get() == 0) {
                    result[index] = 0;
                    abgr.position(abgr.position() + 3);
                } else {
                    int b = abgr.get() & 0xff;
                    int g = abgr.get() & 0xff;
                    int r = abgr.get() & 0xff;
                    result[index] = lut.fixedIndexToMapByte(lut.lookupFixedIndex(r, g, b));
                }
                index++;
            }
            if (rowStridePadding > 0) {
                abgr.position(abgr.position() + rowStridePadding);
            }
        }
        return result;
    }
}
