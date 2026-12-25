package net.cmdconflictdetector.reporter;

import net.cmdconflictdetector.model.ConflictRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Compares two scans: conflicts that appeared vs conflicts resolved.
 * Matching is by dedup key (command|winner|loser|type).
 */
public final class DiffEngine {

    private DiffEngine() {
    }

    public static DiffResult of(List<ConflictRecord> previous, List<ConflictRecord> current) {
        Set<String> prevKeys = keys(previous);
        Set<String> curKeys = keys(current);
        List<ConflictRecord> added = new ArrayList<>();
        List<ConflictRecord> resolved = new ArrayList<>();
        for (ConflictRecord c : current) {
            if (!prevKeys.contains(c.dedupKey())) {
                added.add(c);
            }
        }
        for (ConflictRecord c : previous) {
            if (!curKeys.contains(c.dedupKey())) {
                resolved.add(c);
            }
        }
        return new DiffResult(List.copyOf(added), List.copyOf(resolved));
    }

    private static Set<String> keys(List<ConflictRecord> list) {
        return list.stream().map(ConflictRecord::dedupKey).collect(Collectors.toSet());
    }
}
