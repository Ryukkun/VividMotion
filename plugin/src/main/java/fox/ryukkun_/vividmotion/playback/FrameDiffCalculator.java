package fox.ryukkun_.vividmotion.playback;

public final class FrameDiffCalculator {
    private static final int TILE_SIZE = 128;

    private FrameDiffCalculator() {}

    public static DirtyRect[] computeAll(byte[][] oldTiles, byte[][] newTiles) {
        DirtyRect[] result = new DirtyRect[oldTiles.length];
        for (int i = 0; i < oldTiles.length; i++) {
            result[i] = compute(oldTiles[i], newTiles[i]);
        }
        return result;
    }

    public static DirtyRect compute(byte[] oldTile, byte[] newTile) {
        int sX = TILE_SIZE;
        int sY = TILE_SIZE;
        int fX = -1;
        int fY = -1;

        int index = 0;
        for (int y = 0; y < TILE_SIZE; y++) {
            for (int x = 0; x < TILE_SIZE; x++) {
                if (oldTile[index] != newTile[index]) {
                    if (x < sX) sX = x;
                    if (y < sY) sY = y;
                    if (x > fX) fX = x;
                    if (y > fY) fY = y;
                }
                index++;
            }
        }
        if (sX == TILE_SIZE) {
            return DirtyRect.UNCHANGED;
        }
        return new DirtyRect(sX, sY, fX, fY);
    }
}
