package fox.ryukkun_.vividmotion.playback;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Selects tile updates within a per-tick per-player byte budget, prioritizing
 * initial full frames, previously deferred tiles, and largest visual changes.
 */
public final class BandwidthBudgetSelector {
    private BandwidthBudgetSelector() {}

    public static final class TileCandidate<T> {
        public final int tileIndex;
        public final List<T> packets;
        public final int payloadBytes;
        public final boolean initialFull;

        public TileCandidate(int tileIndex, List<T> packets, int payloadBytes, boolean initialFull) {
            this.tileIndex = tileIndex;
            this.packets = packets;
            this.payloadBytes = payloadBytes;
            this.initialFull = initialFull;
        }
    }

    public static final class SelectionResult<T> {
        public final List<T> selectedPackets;
        public final Set<Integer> deferredTiles;

        public SelectionResult(List<T> selectedPackets, Set<Integer> deferredTiles) {
            this.selectedPackets = selectedPackets;
            this.deferredTiles = deferredTiles;
        }
    }

    public static <T> SelectionResult<T> select(
            List<TileCandidate<T>> candidates,
            Set<Integer> previouslyDeferred,
            int maxBytesPerTick
    ) {
        if (candidates.isEmpty()) {
            return new SelectionResult<>(Collections.emptyList(), Collections.emptySet());
        }
        if (maxBytesPerTick <= 0) {
            List<T> all = new ArrayList<>();
            for (TileCandidate<T> c : candidates) {
                all.addAll(c.packets);
            }
            return new SelectionResult<>(all, Collections.emptySet());
        }

        List<TileCandidate<T>> sorted = new ArrayList<>(candidates);
        sorted.sort((a, b) -> {
            if (a.initialFull != b.initialFull) {
                return a.initialFull ? -1 : 1;
            }
            boolean aDef = previouslyDeferred.contains(a.tileIndex);
            boolean bDef = previouslyDeferred.contains(b.tileIndex);
            if (aDef != bDef) {
                return aDef ? -1 : 1;
            }
            return Integer.compare(b.payloadBytes, a.payloadBytes);
        });

        List<T> selected = new ArrayList<>();
        Set<Integer> nextDeferred = new HashSet<>();
        int usedBytes = 0;

        for (int i = 0; i < sorted.size(); i++) {
            TileCandidate<T> c = sorted.get(i);
            if (i == 0 || usedBytes + c.payloadBytes <= maxBytesPerTick) {
                selected.addAll(c.packets);
                usedBytes += c.payloadBytes;
            } else {
                nextDeferred.add(c.tileIndex);
            }
        }
        return new SelectionResult<>(selected, nextDeferred);
    }
}
