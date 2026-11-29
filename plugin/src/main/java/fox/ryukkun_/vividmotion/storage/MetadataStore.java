package fox.ryukkun_.vividmotion.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class MetadataStore {
    public static final String FILE_NAME = "screen.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public void save(Path screenDir, ScreenMetadata metadata) throws IOException {
        Files.createDirectories(screenDir);
        Path target = screenDir.resolve(FILE_NAME);
        try (Writer writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            GSON.toJson(metadata, writer);
        }
    }

    public ScreenMetadata load(Path jsonFile) throws IOException {
        try (Reader reader = Files.newBufferedReader(jsonFile, StandardCharsets.UTF_8)) {
            ScreenMetadata meta = GSON.fromJson(reader, ScreenMetadata.class);
            if (meta == null || meta.name == null || meta.mapIds == null) {
                throw new IOException("Invalid screen metadata: " + jsonFile);
            }
            return meta;
        }
    }
}
