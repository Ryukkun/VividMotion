package fox.ryukkun_.vividmotion.media;

import org.bukkit.map.MapPalette;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Holds the Minecraft map color palette and exports a 16x16 RGBA PNG
 * matching exact Minecraft map byte indices (0 = transparent, 4..N = opaque colors)
 * for use with FFmpeg's {@code paletteuse} filter.
 */
public class MinecraftPalette {
    private static final int PALETTE_SIZE = 256;
    private static final int FIRST_OPAQUE_INDEX = 4;

    private final short[] allColors;
    private final int maxValidIndex;

    public MinecraftPalette(short[] allColors) {
        if (allColors.length < (FIRST_OPAQUE_INDEX + 1) * 3) {
            throw new IllegalArgumentException("Palette must contain transparent slots (0..3) and at least one opaque color.");
        }
        this.allColors = Arrays.copyOf(allColors, allColors.length);
        this.maxValidIndex = Math.min(PALETTE_SIZE - 1, (allColors.length / 3) - 1);
    }

    public static MinecraftPalette loadFromBukkit() {
        return new MinecraftPalette(readBukkitPalette());
    }

    @SuppressWarnings("deprecation")
    private static short[] readBukkitPalette() {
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

    public int getMaxValidIndex() {
        return maxValidIndex;
    }

    /** Writes a 16x16 RGBA PNG where pixel (i % 16, i / 16) corresponds to palette index i. */
    public void writePalettePng(Path outputPath) throws IOException {
        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }
        BufferedImage img = buildPaletteImage();
        ImageIO.write(img, "png", outputPath.toFile());
    }

    BufferedImage buildPaletteImage() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int fallbackRgb = opaqueArgb(FIRST_OPAQUE_INDEX);

        for (int idx = 0; idx < PALETTE_SIZE; idx++) {
            int argb;
            if (idx == PALETTE_SIZE - 1) {
                // FFmpeg paletteuse recognizes transparency at the last slot (index 255).
                argb = 0x00000000;
            } else if (idx >= FIRST_OPAQUE_INDEX && idx <= maxValidIndex) {
                argb = opaqueArgb(idx);
            } else {
                // Fill unused slots with a valid opaque color.
                argb = fallbackRgb;
            }
            img.setRGB(idx % 16, idx / 16, argb);
        }
        return img;
    }

    /**
     * Builds a 256-entry remap table translating FFmpeg pal8 output indices (whose order
     * is sorted internally by {@code paletteuse}) back to Minecraft map palette bytes.
     * Each entry in {@code trailingBgraPalette} is 4 bytes in BGRA order.
     */
    public byte[] buildRemapTable(byte[] trailingBgraPalette) {
        byte[] remap = new byte[PALETTE_SIZE];
        for (int i = 0; i < PALETTE_SIZE; i++) {
            int off = i * 4;
            int b = trailingBgraPalette[off] & 0xff;
            int g = trailingBgraPalette[off + 1] & 0xff;
            int r = trailingBgraPalette[off + 2] & 0xff;
            int a = trailingBgraPalette[off + 3] & 0xff;
            remap[i] = (a == 0) ? 0 : findNearestOpaqueMapColor(r, g, b);
        }
        return remap;
    }

    /**
     * Stabilizes temporal noise across consecutive frames by snapping pixels in {@code current}
     * back to {@code previous} when their Euclidean RGB distance squared is within {@code maxDistSq}.
     * Transparent pixels (index 0) are never snapped across opaque boundaries.
     */
    public void stabilizeFrame(byte[] previous, byte[] current, int maxDistSq) {
        if (maxDistSq <= 0 || previous == null || previous.length != current.length) {
            return;
        }
        for (int i = 0; i < current.length; i++) {
            int p = previous[i] & 0xff;
            int c = current[i] & 0xff;
            if (p == c || p == 0 || c == 0) {
                continue;
            }
            if (p > maxValidIndex || c > maxValidIndex) {
                continue;
            }
            int pOff = p * 3;
            int cOff = c * 3;
            int dr = allColors[pOff] - allColors[cOff];
            int dg = allColors[pOff + 1] - allColors[cOff + 1];
            int db = allColors[pOff + 2] - allColors[cOff + 2];
            if (dr * dr + dg * dg + db * db <= maxDistSq) {
                current[i] = (byte) p;
            }
        }
    }

    /** Finds the nearest opaque Minecraft map palette byte (index >= 4). */
    public byte findNearestOpaqueMapColor(int r, int g, int b) {
        int bestDist = Integer.MAX_VALUE;
        int count = allColors.length / 3;
        int bestIndex = FIRST_OPAQUE_INDEX;
        int offset = FIRST_OPAQUE_INDEX * 3;

        for (int i = FIRST_OPAQUE_INDEX; i < count; i++) {
            int dr = allColors[offset++] - r;
            int dg = allColors[offset++] - g;
            int db = allColors[offset++] - b;
            int dist = dr * dr + dg * dg + db * db;
            if (dist < bestDist) {
                bestDist = dist;
                bestIndex = i;
            }
        }
        return (byte) bestIndex;
    }

    private int opaqueArgb(int index) {
        int base = index * 3;
        int r = allColors[base] & 0xff;
        int g = allColors[base + 1] & 0xff;
        int b = allColors[base + 2] & 0xff;
        return (0xff << 24) | (r << 16) | (g << 8) | b;
    }

    /** Finds the nearest Minecraft map palette byte for a given RGB color (used for background padding). */
    public byte findNearestMapColor(int r, int g, int b) {
        int bestDist = Integer.MAX_VALUE;
        int offset = 0;
        int bestIndex = 0;
        int count = allColors.length / 3;

        for (int i = 0; i < count; i++) {
            int dr = allColors[offset++] - r;
            int dg = allColors[offset++] - g;
            int db = allColors[offset++] - b;
            int dist = dr * dr + dg * dg + db * db;
            if (dist < bestDist) {
                bestDist = dist;
                bestIndex = i;
            }
        }
        return (byte) bestIndex;
    }
}
