package fox.ryukkun_.vividmotion.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class ScreenRegistry {
    private final ConcurrentHashMap<String, Screen> byName = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Screen> byMapId = new ConcurrentHashMap<>();

    public boolean contains(String name) {
        return byName.containsKey(name);
    }

    public void register(Screen screen) {
        byName.put(screen.getName(), screen);
        for (int mapId : screen.getMetadata().mapIds) {
            byMapId.put(mapId, screen);
        }
    }

    public Screen unregister(String name) {
        Screen removed = byName.remove(name);
        if (removed != null) {
            removed.deactivate();
            for (int mapId : removed.getMetadata().mapIds) {
                byMapId.remove(mapId, removed);
            }
        }
        return removed;
    }

    public Screen findByName(String name) {
        return byName.get(name);
    }

    public Screen findByMapId(int mapId) {
        return byMapId.get(mapId);
    }

    public Collection<Screen> all() {
        return Collections.unmodifiableCollection(byName.values());
    }

    public List<String> names() {
        return new ArrayList<>(byName.keySet());
    }
}
