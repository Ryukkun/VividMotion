package fox.ryukkun_.vividmotion.playback;

/**
 * Immutable snapshots of player view pose and screen location for thread-safe
 * view-frustum culling and distance-based FPS LOD evaluation.
 */
public final class ViewerPose {
    public final String worldName;
    public final double x;
    public final double y;
    public final double z;
    public final double dirX;
    public final double dirY;
    public final double dirZ;

    public ViewerPose(String worldName, double x, double y, double z, double dirX, double dirY, double dirZ) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.dirX = dirX;
        this.dirY = dirY;
        this.dirZ = dirZ;
    }

    public static final class ScreenLocation {
        public final String worldName;
        public final double x;
        public final double y;
        public final double z;

        public ScreenLocation(String worldName, double x, double y, double z) {
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /**
     * Evaluates how often frames should be sent to a viewer:
     * {@code 0} = culled (facing away), {@code 1} = full FPS, {@code 2} = half FPS, {@code 4} = quarter FPS.
     */
    public static int evaluateFrameStride(
            ViewerPose pose,
            ScreenLocation screen,
            boolean viewCulling,
            boolean distanceLod
    ) {
        if (pose == null || screen == null || !pose.worldName.equals(screen.worldName)) {
            return 1;
        }
        double dx = screen.x - pose.x;
        double dy = screen.y - pose.y;
        double dz = screen.z - pose.z;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (viewCulling && distSq > 4.0) {
            double invLen = 1.0 / Math.sqrt(distSq);
            double dot = (dx * invLen) * pose.dirX + (dy * invLen) * pose.dirY + (dz * invLen) * pose.dirZ;
            if (dot < -0.2) {
                return 0;
            }
        }

        if (!distanceLod) {
            return 1;
        }
        if (distSq <= 16.0 * 16.0) {
            return 1;
        }
        if (distSq <= 32.0 * 32.0) {
            return 2;
        }
        return 4;
    }
}
