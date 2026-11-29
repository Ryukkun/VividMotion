package fox.ryukkun_.vividmotion.media;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public enum EncodeType {
    EDM("誤差拡散"),
    EDM_Mk3("誤差拡散.Mk3"),
    NEAREST("近似");

    private final String displayName;

    EncodeType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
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
