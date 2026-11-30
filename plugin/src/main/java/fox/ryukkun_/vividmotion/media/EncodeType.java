package fox.ryukkun_.vividmotion.media;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public enum EncodeType {
    BAYER("bayer", "dither=bayer:bayer_scale=3"),
    SIERRA_LITE("sierra_lite", "dither=sierra2_4a"),
    FLOYD_STEINBERG("floyd_steinberg", "dither=floyd_steinberg"),
    SIERRA("sierra", "dither=sierra2"),
    HECKBERT("heckbert", "dither=heckbert"),
    NONE("none", "dither=none");

    private final String displayName;
    private final String paletteuseArgs;

    EncodeType(String displayName, String paletteuseArgs) {
        this.displayName = displayName;
        this.paletteuseArgs = paletteuseArgs;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPaletteuseArgs() {
        return paletteuseArgs;
    }

    public static EncodeType fromString(String value) {
        if (value == null) {
            throw new IllegalArgumentException("EncodeType cannot be null.");
        }
        String trimmed = value.trim();
        for (EncodeType type : values()) {
            if (type.displayName.equalsIgnoreCase(trimmed) || type.name().equalsIgnoreCase(trimmed)) {
                return type;
            }
        }
        throw new IllegalArgumentException("一致するEncodeTypeが見つかりませんでした: " + value);
    }

    public static List<String> displayNames() {
        return Arrays.stream(values())
                .map(EncodeType::getDisplayName)
                .collect(Collectors.toList());
    }
}
