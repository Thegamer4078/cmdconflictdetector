package net.cmdconflictdetector.plugin;

import net.cmdconflictdetector.model.CommandEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An empty command map means Paper is still filling it asynchronously:
 * such a scan must not persist reports or overwrite snapshot.json.
 */
class CmdConflictDetectorPluginScanPersistenceTest {

    private static CommandEntry entry(String key) {
        return new CommandEntry(key, key, "", "SomePlugin", true, false);
    }

    @Test
    void emptyEntriesAreNotPersisted() {
        assertFalse(CmdConflictDetectorPlugin.shouldPersist(List.of()));
    }

    @Test
    void nullEntriesAreNotPersisted() {
        assertFalse(CmdConflictDetectorPlugin.shouldPersist(null));
    }

    @Test
    void populatedEntriesArePersisted() {
        assertTrue(CmdConflictDetectorPlugin.shouldPersist(List.of(entry("home"))));
    }
}
