package fox.ryukkun_.vividmotion.playback;

import fox.ryukkun_.MapPacket;

public class DirtyRect {
    public static final DirtyRect UNCHANGED = new DirtyRect(-1, -1, -1, -1, true);

    public final int startX;
    public final int startY;
    public final int endX;
    public final int endY;
    public final boolean noChange;

    public DirtyRect(int startX, int startY, int endX, int endY) {
        this(startX, startY, endX, endY, false);
    }

    private DirtyRect(int startX, int startY, int endX, int endY, boolean noChange) {
        this.startX = startX;
        this.startY = startY;
        this.endX = endX;
        this.endY = endY;
        this.noChange = noChange;
    }

    public int area() {
        return noChange ? 0 : (endX + 1 - startX) * (endY + 1 - startY);
    }

    public MapPacket toMapPacket(int mapId, byte[] tileColors, boolean trimPayload) {
        if (noChange) {
            return null;
        }
        int width = endX + 1 - startX;
        int height = endY + 1 - startY;
        byte[] payload = trimPayload ? trim(tileColors, startX, startY, endX, endY) : tileColors;
        return new MapPacket(mapId, payload, startX, startY, width, height);
    }

    private static byte[] trim(byte[] color, int sX, int sY, int fX, int fY) {
        int dX = fX + 1 - sX;
        int dY = fY + 1 - sY;
        byte[] result = new byte[dX * dY];
        int index = 0;
        for (int y = sY; y <= fY; y++) {
            int rowOffset = y * 128;
            for (int x = sX; x <= fX; x++) {
                result[index++] = color[rowOffset + x];
            }
        }
        return result;
    }
}
