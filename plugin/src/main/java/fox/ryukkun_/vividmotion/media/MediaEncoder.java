package fox.ryukkun_.vividmotion.media;

import org.bytedeco.javacv.Frame;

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

    public static byte[] encode(Frame frame, EncodeType encodeType, ColorPaletteLut lut) {
        int width = frame.imageWidth;
        int height = frame.imageHeight;
        ByteBuffer buffer = (ByteBuffer) frame.image[0];
        int rowStridePadding = (frame.image[0].limit() - height * width * 4) / height;
        return algorithmFor(encodeType).encode(buffer, width, height, rowStridePadding, lut);
    }
}
