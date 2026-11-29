package fox.ryukkun_.vividmotion.media;

import java.nio.ByteBuffer;
import java.util.Random;

/** Fast 1D horizontal error diffusion with per-line jitter (formerly EDM_Mk3). */
public class LineDiffusionDither implements DitherAlgorithm {
    @Override
    public byte[] encode(ByteBuffer abgr, int width, int height, int rowStridePadding, ColorPaletteLut lut) {
        byte[] result = new byte[width * height];
        int[] diff = new int[3];
        Random random = new Random(1717);
        abgr.rewind();

        int index = 0;
        for (int y = 0; y < height; y++) {
            boolean firstOpaqueInRow = false;
            diff[0] = diff[1] = diff[2] = 0;

            for (int x = 0; x < width; x++) {
                if (abgr.get() == 0) {
                    result[index] = 0;
                    diff[0] = diff[1] = diff[2] = 0;
                    abgr.position(abgr.position() + 3);
                } else {
                    if (!firstOpaqueInRow) {
                        firstOpaqueInRow = true;
                        diff[0] = random.nextInt(40) - 20;
                        diff[1] = random.nextInt(40) - 20;
                        diff[2] = random.nextInt(40) - 20;
                    }

                    int b = ColorPaletteLut.clamp((abgr.get() & 0xff) + diff[2]);
                    int g = ColorPaletteLut.clamp((abgr.get() & 0xff) + diff[1]);
                    int r = ColorPaletteLut.clamp((abgr.get() & 0xff) + diff[0]);

                    short colorIndex = lut.lookupFixedIndex(r, g, b);
                    result[index] = lut.fixedIndexToMapByte(colorIndex);

                    diff[0] = r - lut.fixedRed(colorIndex);
                    diff[1] = g - lut.fixedGreen(colorIndex);
                    diff[2] = b - lut.fixedBlue(colorIndex);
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
