package net.cmdconflictdetector.reporter;

import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ConflictType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DiffEngineTest {

    private static ConflictRecord rec(String cmd, String loser, String winner) {
        return new ConflictRecord(cmd, winner, loser, ConflictType.SHADOWED_PLUGIN_COMMAND,
                "WARN", "");
    }

    @Test
    void newConflictsDetected() {
        var prev = List.of(rec("home", "EssentialsX", "MyMod"));
        var cur = List.of(rec("home", "EssentialsX", "MyMod"), rec("warp", "EssentialsX", "BetterWarps"));
        var diff = DiffEngine.of(prev, cur);
        assertEquals(1, diff.added().size());
        assertEquals("warp", diff.added().get(0).command());
        assertEquals(0, diff.resolved().size());
    }

    @Test
    void resolvedConflictsDetected() {
        var prev = List.of(rec("home", "EssentialsX", "MyMod"), rec("warp", "EssentialsX", "BetterWarps"));
        var cur = List.of(rec("home", "EssentialsX", "MyMod"));
        var diff = DiffEngine.of(prev, cur);
        assertEquals(0, diff.added().size());
        assertEquals(1, diff.resolved().size());
        assertEquals("warp", diff.resolved().get(0).command());
    }

    @Test
    void winnerChangeCountsAsNewAndResolved() {
        var prev = List.of(rec("home", "EssentialsX", "MyMod"));
        var cur = List.of(rec("home", "EssentialsX", "OtherMod"));
        var diff = DiffEngine.of(prev, cur);
        assertEquals(1, diff.added().size());
        assertEquals(1, diff.resolved().size());
    }

    @Test
    void identicalScansProduceEmptyDiff() {
        var prev = List.of(rec("home", "EssentialsX", "MyMod"));
        var diff = DiffEngine.of(prev, prev);
        assertEquals(0, diff.added().size());
        assertEquals(0, diff.resolved().size());
    }
}
