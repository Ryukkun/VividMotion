package fox.ryukkun_.vividmotion.playback;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Computes minimal dirty rectangles for 128x128 map tiles, supporting
 * noise-threshold skipping and cost-based horizontal strip splitting.
 */
public final class FrameDiffCalculator {
    private static final int TILE_SIZE = 128;
    private static final int STRIP_HEIGHT = 16;
    private static final int STRIP_COUNT = TILE_SIZE / STRIP_HEIGHT;
    private static final int PACKET_OVERHEAD_BYTES = 25;

    private FrameDiffCalculator() {}

    public static DirtyRect[][] computeAll(
            byte[][] oldTiles,
            byte[][] newTiles,
            int minChangedPixels,
            boolean allowMultiRect
    ) {
        DirtyRect[][] result = new DirtyRect[oldTiles.length][];
        for (int i = 0; i < oldTiles.length; i++) {
            result[i] = compute(oldTiles[i], newTiles[i], minChangedPixels, allowMultiRect);
        }
        return result;
    }

    public static DirtyRect[] compute(byte[] oldTile, byte[] newTile) {
        return compute(oldTile, newTile, 0, true);
    }

    public static DirtyRect[] compute(
            byte[] oldTile,
            byte[] newTile,
            int minChangedPixels,
            boolean allowMultiRect
    ) {
        if (Arrays.equals(oldTile, newTile)) {
            return new DirtyRect[0];
        }

        int totalChanged = 0;
        int globalSX = TILE_SIZE;
        int globalSY = TILE_SIZE;
        int globalFX = -1;
        int globalFY = -1;

        List<DirtyRect> stripRects = allowMultiRect ? new ArrayList<>(STRIP_COUNT) : null;

        int index = 0;
        for (int strip = 0; strip < STRIP_COUNT; strip++) {
            int stripStartY = strip * STRIP_HEIGHT;
            int stripEndY = stripStartY + STRIP_HEIGHT;
            int sX = TILE_SIZE;
            int sY = TILE_SIZE;
            int fX = -1;
            int fY = -1;

            for (int y = stripStartY; y < stripEndY; y++) {
                for (int x = 0; x < TILE_SIZE; x++) {
                    if (oldTile[index] != newTile[index]) {
                        totalChanged++;
                        if (x < sX) sX = x;
                        if (y < sY) sY = y;
                        if (x > fX) fX = x;
                        if (y > fY) fY = y;
                    }
                    index++;
                }
            }

            if (fX >= 0) {
                if (sX < globalSX) globalSX = sX;
                if (sY < globalSY) globalSY = sY;
                if (fX > globalFX) globalFX = fX;
                if (fY > globalFY) globalFY = fY;
                if (stripRects != null) {
                    stripRects.add(new DirtyRect(sX, sY, fX, fY));
                }
            }
        }

        if (totalChanged <= minChangedPixels || globalFX < 0) {
            return new DirtyRect[0];
        }

        DirtyRect single = new DirtyRect(globalSX, globalSY, globalFX, globalFY);
        if (!allowMultiRect || stripRects.size() <= 1) {
            return new DirtyRect[]{single};
        }

        List<DirtyRect> merged = mergeAdjacentIfCheaper(stripRects);
        int multiCost = 0;
        for (DirtyRect r : merged) {
            multiCost += r.area() + PACKET_OVERHEAD_BYTES;
        }
        int singleCost = single.area() + PACKET_OVERHEAD_BYTES;
        if (multiCost < singleCost) {
            return merged.toArray(new DirtyRect[0]);
        }
        return new DirtyRect[]{single};
    }

    private static List<DirtyRect> mergeAdjacentIfCheaper(List<DirtyRect> rects) {
        List<DirtyRect> out = new ArrayList<>(rects.size());
        DirtyRect current = rects.get(0);
        for (int i = 1; i < rects.size(); i++) {
            DirtyRect next = rects.get(i);
            int mSX = Math.min(current.startX, next.startX);
            int mSY = Math.min(current.startY, next.startY);
            int mFX = Math.max(current.endX, next.endX);
            int mFY = Math.max(current.endY, next.endY);
            int mergedCost = (mFX + 1 - mSX) * (mFY + 1 - mSY) + PACKET_OVERHEAD_BYTES;
            int separateCost = current.area() + next.area() + PACKET_OVERHEAD_BYTES * 2;
            if (mergedCost <= separateCost) {
                current = new DirtyRect(mSX, mSY, mFX, mFY);
            } else {
                out.add(current);
                current = next;
            }
        }
        out.add(current);
        return out;
    }
}
