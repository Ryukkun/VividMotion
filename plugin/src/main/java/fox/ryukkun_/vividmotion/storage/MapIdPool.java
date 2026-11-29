package fox.ryukkun_.vividmotion.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * Tracks map IDs freed by deleted screens and reuses them for newly created screens.
 */
public class MapIdPool {
    private static final String FILE_NAME = "reusable_map_ids.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<Integer>>() {}.getType();

    private final Path poolFile;
    private final Deque<Integer> availableIds = new ArrayDeque<>();

    public MapIdPool(Path mapDataRoot) {
        this.poolFile = mapDataRoot.resolve(FILE_NAME);
    }

    public synchronized void load() throws IOException {
        availableIds.clear();
        if (!Files.exists(poolFile)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(poolFile, StandardCharsets.UTF_8)) {
            List<Integer> loaded = GSON.fromJson(reader, LIST_TYPE);
            if (loaded != null) {
                availableIds.addAll(loaded);
            }
        }
    }

    public synchronized int[] allocate(int count, IntSupplier freshIdSupplier) throws IOException {
        int[] result = new int[count];
        boolean modified = false;
        for (int i = 0; i < count; i++) {
            Integer reused = availableIds.pollFirst();
            if (reused != null) {
                result[i] = reused;
                modified = true;
            } else {
                result[i] = freshIdSupplier.getAsInt();
            }
        }
        if (modified) {
            save();
        }
        return result;
    }

    public synchronized void release(int[] mapIds) throws IOException {
        if (mapIds == null || mapIds.length == 0) {
            return;
        }
        for (int id : mapIds) {
            availableIds.addLast(id);
        }
        save();
    }

    public synchronized int availableCount() {
        return availableIds.size();
    }

    private void save() throws IOException {
        Files.createDirectories(poolFile.getParent());
        try (Writer writer = Files.newBufferedWriter(poolFile, StandardCharsets.UTF_8)) {
            GSON.toJson(new ArrayList<>(availableIds), writer);
        }
    }
}
