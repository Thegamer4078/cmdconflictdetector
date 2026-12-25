package net.cmdconflictdetector.reporter;

import net.cmdconflictdetector.model.ConflictRecord;

import java.util.List;

/** Result of comparing two scans. */
public record DiffResult(List<ConflictRecord> added, List<ConflictRecord> resolved) {
}
