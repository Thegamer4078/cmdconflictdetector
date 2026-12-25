package net.cmdconflictdetector.reporter;

import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ConflictType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TableRendererTest {

    private static ConflictRecord rec(String cmd) {
        return new ConflictRecord(cmd, "Winner", "Loser",
                ConflictType.SHADOWED_PLUGIN_COMMAND, "WARN", "hint");
    }

    @Test
    void pageHeaderAndColumnsPresent() {
        var lines = TableRenderer.renderPage(List.of(rec("home")), 1, 8);
        assertTrue(lines.get(0).startsWith("+"));
        assertTrue(lines.stream().anyMatch(l -> l.contains("Comando/Alias")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("home")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("SHADOWED")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("page 1/1")));
    }

    @Test
    void paginationSplitsRows() {
        List<ConflictRecord> ten = List.of(rec("c1"), rec("c2"), rec("c3"), rec("c4"), rec("c5"));
        assertEquals(2, TableRenderer.pageCount(5, 3));
        var page1 = TableRenderer.renderPage(ten, 1, 3);
        var page2 = TableRenderer.renderPage(ten, 2, 3);
        assertTrue(page1.stream().anyMatch(l -> l.contains("c1")));
        assertTrue(page1.stream().noneMatch(l -> l.contains("c4")));
        assertTrue(page2.stream().anyMatch(l -> l.contains("c4")));
        assertTrue(page2.stream().anyMatch(l -> l.contains("page 2/2")));
    }

    @Test
    void outOfRangePageClamps() {
        var lines = TableRenderer.renderPage(List.of(rec("home")), 99, 8);
        assertTrue(lines.stream().anyMatch(l -> l.contains("page 1/1")));
    }

    @Test
    void columnsAreAligned() {
        var lines = TableRenderer.renderPage(List.of(rec("very-long-command-name")), 1, 8);
        int width = lines.get(0).length();
        assertTrue(lines.stream().allMatch(l -> l.length() == width || l.startsWith("  page")));
    }
}
