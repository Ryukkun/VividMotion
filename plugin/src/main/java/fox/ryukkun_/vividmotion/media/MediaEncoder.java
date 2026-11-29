package fox.ryukkun_.vividmotion.media;

import java.nio.ByteBuffer;
import java.util.EnumMap;
import java.util.Map;

public final class MediaEncoder {
    private static final Map<EncodeType, DitherAlgorithm> ALGORITHMS = new EnumMap<>(EncodeType.class);

    static {
        ALGORITHMS.put(EncodeType.EDM, new FloydSteinbergDither());
        ALGORITHMS.put(EncodeType.EDM_Mk3, new LineDiffusionDither());
        ALGORITHMS.put(EncodeType.NEAREST, new NearestDither());
    }

    private MediaEncoder() {}

    public static DitherAlgorithm algorithmFor(EncodeType encodeType) {
        return ALGORITHMS.getOrDefault(encodeType, ALGORITHMS.get(EncodeType.EDM_Mk3));
    }

    public static byte[] encode(ByteBuffer abgr, int width, int height, EncodeType encodeType, ColorPaletteLut lut) {
        return algorithmFor(encodeType).encode(abgr, width, height, 0, lut);
    }
}
