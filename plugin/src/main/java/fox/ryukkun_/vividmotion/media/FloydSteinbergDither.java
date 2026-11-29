package fox.ryukkun_.vividmotion.media;

import java.nio.ByteBuffer;

/** 2D Floyd-Steinberg error diffusion dithering. */
public class FloydSteinbergDither implements DitherAlgorithm {
    @Override
    public byte[] encode(ByteBuffer abgr, int width, int height, int rowStridePadding, ColorPaletteLut lut) {
        byte[] result = new byte[width * height];
        short[] difPixel = new short[width * height * 3];
        abgr.rewind();

        int index = 0;
        for (int y = 0; y < height; y++) {
            boolean hasUnder = y + 1 < height;
            for (int x = 0; x < width; x++) {
                if (abgr.get() == 0) {
                    result[index] = 0;
                    abgr.position(abgr.position() + 3);
                } else {
                    int idx3 = index * 3;
                    int b = ColorPaletteLut.clamp((abgr.get() & 0xff) + difPixel[idx3 + 2]);
                    int g = ColorPaletteLut.clamp((abgr.get() & 0xff) + difPixel[idx3 + 1]);
                    int r = ColorPaletteLut.clamp((abgr.get() & 0xff) + difPixel[idx3]);

                    short colorIndex = lut.lookupFixedIndex(r, g, b);
                    result[index] = lut.fixedIndexToMapByte(colorIndex);

                    int errR = (r - lut.fixedRed(colorIndex)) >> 4;
                    int errG = (g - lut.fixedGreen(colorIndex)) >> 4;
                    int errB = (b - lut.fixedBlue(colorIndex)) >> 4;

                    boolean hasRight = x + 1 < width;
                    boolean hasLeft = x > 0;

                    if (hasRight) {
                        addError(difPixel, (index + 1) * 3, errR * 7, errG * 7, errB * 7);
                    }
                    if (hasUnder) {
                        if (hasRight) {
                            addError(difPixel, (index + width + 1) * 3, errR, errG, errB);
                        }
                        if (hasLeft) {
                            addError(difPixel, (index + width - 1) * 3, errR * 3, errG * 3, errB * 3);
                        }
                        addError(difPixel, (index + width) * 3, errR * 5, errG * 5, errB * 5);
                    }
                }
                index++;
            }
            if (rowStridePadding > 0) {
                abgr.position(abgr.position() + rowStridePadding);
            }
        }
        return result;
    }

    private static void addError(short[] difPixel, int offset, int errR, int errG, int errB) {
        difPixel[offset] += (short) errR;
        difPixel[offset + 1] += (short) errG;
        difPixel[offset + 2] += (short) errB;
    }
}
