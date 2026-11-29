package fox.ryukkun_.vividmotion.media;

import org.bukkit.map.MapPalette;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 3D color lookup table for mapping RGB values (including dithering overshoot)
 * to Minecraft MapPalette byte indices in O(1) time.
 */
public class ColorPaletteLut {
    public static final int DIV = 4;
    public static final int DIV_SHIFT = Integer.numberOfTrailingZeros(DIV);
    public static final int ROW_DIF = 128;
    public static final int ONE_SIDE_DIF = ROW_DIF / 2;
    public static final int DIV_ONE_SIDE_DIF = ONE_SIDE_DIF / DIV;
    public static final int MIN_COLOR = -ONE_SIDE_DIF;
    public static final int MAX_COLOR = 255 + ONE_SIDE_DIF;
    public static final int DIV_ROW = 256 / DIV + (ROW_DIF / DIV);
    public static final int DIV_ROW2 = DIV_ROW * DIV_ROW;
    public static final int DIV_ROW3 = DIV_ROW2 * DIV_ROW;

    private final short[] allColors;
    private final short[] fixedColors;
    private final short[] lut;

    public ColorPaletteLut(short[] allColors) {
        if (allColors.length < 4 * 3) {
            throw new IllegalArgumentException("Palette must contain at least 4 transparent colors plus opaque entries.");
        }
        this.allColors = Arrays.copyOf(allColors, allColors.length);
        this.fixedColors = Arrays.copyOfRange(allColors, 4 * 3, allColors.length);
        this.lut = buildLut(this.fixedColors);
    }

    /** Builds the default palette LUT asynchronously using Bukkit's MapPalette. */
    public static CompletableFuture<ColorPaletteLut> createDefaultAsync() {
        return CompletableFuture.supplyAsync(() -> new ColorPaletteLut(loadBukkitPalette()));
    }

    @SuppressWarnings("deprecation")
    private static short[] loadBukkitPalette() {
        List<Short> res = new ArrayList<>();
        try {
            for (byte i = 0; i != -1; i++) {
                Color col = MapPalette.getColor(i);
                res.add((short) col.getRed());
                res.add((short) col.getGreen());
                res.add((short) col.getBlue());
            }
        } catch (Exception ignored) {
            // MapPalette.getColor throws IndexOutOfBoundsException past the last valid color index.
        }
        short[] arr = new short[res.size()];
        for (int i = 0; i < res.size(); i++) {
            arr[i] = res.get(i);
        }
        return arr;
    }

    private static short[] buildLut(short[] fixedColors) {
        short[] table = new short[DIV_ROW3];
        for (int r = 0; r < DIV_ROW; r++) {
            int rr = r * DIV - ONE_SIDE_DIF;
            for (int g = 0; g < DIV_ROW; g++) {
                int gg = g * DIV - ONE_SIDE_DIF;
                for (int b = 0; b < DIV_ROW; b++) {
                    int bb = b * DIV - ONE_SIDE_DIF;
                    table[r + (g * DIV_ROW) + (b * DIV_ROW2)] = findNearestIndex(rr, gg, bb, fixedColors);
                }
            }
        }
        return table;
    }

    /** Looks up the quantized opaque palette index (0-based into fixedColors). */
    public short lookupFixedIndex(int r, int g, int b) {
        int rc = clamp(r);
        int gc = clamp(g);
        int bc = clamp(b);
        int idx = ((rc >> DIV_SHIFT) + DIV_ONE_SIDE_DIF)
                + (((gc >> DIV_SHIFT) + DIV_ONE_SIDE_DIF) * DIV_ROW)
                + (((bc >> DIV_SHIFT) + DIV_ONE_SIDE_DIF) * DIV_ROW2);
        return lut[idx];
    }

    public byte fixedIndexToMapByte(short fixedIndex) {
        return (byte) (fixedIndex + 4);
    }

    public int fixedRed(short fixedIndex) {
        return fixedColors[fixedIndex * 3];
    }

    public int fixedGreen(short fixedIndex) {
        return fixedColors[fixedIndex * 3 + 1];
    }

    public int fixedBlue(short fixedIndex) {
        return fixedColors[fixedIndex * 3 + 2];
    }

    public byte findNearestMapColor(int r, int g, int b) {
        return (byte) findNearestIndex(r, g, b, allColors);
    }

    public static int clamp(int value) {
        return Math.min(MAX_COLOR, Math.max(MIN_COLOR, value));
    }

    private static short findNearestIndex(int r, int g, int b, short[] palette) {
        int bestDist = Integer.MAX_VALUE;
        int offset = 0;
        short bestIndex = 0;
        short count = (short) (palette.length / 3);

        for (short i = 0; i < count; i++) {
            int dr = palette[offset++] - r;
            int dg = palette[offset++] - g;
            int db = palette[offset++] - b;
            int dist = dr * dr + dg * dg + db * db;
            if (dist < bestDist) {
                bestDist = dist;
                bestIndex = i;
            }
        }
        return bestIndex;
    }
}
