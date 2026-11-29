package fox.ryukkun_.vividmotion.media;

/**
 * Splits a full-frame map-palette byte array into 128x128 map tiles,
 * centering the image and padding borders with {@code backgroundColor}.
 */
public final class MapTileSplitter {
    public static final int TILE_SIZE = 128;

    private MapTileSplitter() {}

    public static byte[][] split(
            byte[] pixels,
            int width,
            int height,
            int mapWidth,
            int mapHeight,
            byte backgroundColor
    ) {
        int widthDiff = (mapWidth * TILE_SIZE - width) / 2;
        int heightDiff = (mapHeight * TILE_SIZE - height) / 2;
        byte[][] maps = new byte[mapWidth * mapHeight][TILE_SIZE * TILE_SIZE];

        int yLimit = mapHeight * TILE_SIZE;
        int xLimit = mapWidth * TILE_SIZE;
        for (int y = 0; y < yLimit; y++) {
            int tileY = y / TILE_SIZE;
            int pixelYInTile = y % TILE_SIZE;
            int srcY = y - heightDiff;
            boolean yInBounds = srcY >= 0 && srcY < height;

            for (int x = 0; x < xLimit; x++) {
                int tileIndex = tileY * mapWidth + (x / TILE_SIZE);
                int pixelIndex = pixelYInTile * TILE_SIZE + (x % TILE_SIZE);
                int srcX = x - widthDiff;
                boolean inBounds = yInBounds && srcX >= 0 && srcX < width;
                maps[tileIndex][pixelIndex] = inBounds ? pixels[srcY * width + srcX] : backgroundColor;
            }
        }
        return maps;
    }
}
