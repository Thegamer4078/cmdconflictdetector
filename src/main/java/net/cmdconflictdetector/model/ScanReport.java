package net.cmdconflictdetector.model;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Full result of one scan: command map snapshot, declarations, conflicts. */
public record ScanReport(Instant scannedAt, List<CommandEntry> entries,
                         Map<String, PluginDeclarations> declarations,
                         List<ConflictRecord> conflicts) {

    public Map<ConflictType, Long> countsByType() {
        Map<ConflictType, Long> counts = new EnumMap<>(ConflictType.class);
        for (ConflictType t : ConflictType.values()) {
            counts.put(t, 0L);
        }
        for (ConflictRecord c : conflicts) {
            counts.merge(c.type(), 1L, Long::sum);
        }
        return counts;
    }

    /** Conflicts per losing plugin (who is getting shadowed). */
    public Map<String, Long> countsByLoser() {
        Map<String, Long> counts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ConflictRecord c : conflicts) {
            counts.merge(c.shadowedOwner(), 1L, Long::sum);
        }
        return counts;
    }

    public long totalCommands() {
        return entries.size();
    }
}
