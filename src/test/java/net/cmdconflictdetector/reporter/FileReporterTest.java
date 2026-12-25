package net.cmdconflictdetector.reporter;

import com.google.gson.JsonParser;
import net.cmdconflictdetector.model.CommandEntry;
import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ConflictType;
import net.cmdconflictdetector.model.PluginDeclarations;
import net.cmdconflictdetector.model.ScanReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileReporterTest {

    private static ScanReport sample() {
        var entries = List.of(
                new CommandEntry("home", "home", "", "EssentialsX", true, false),
                new CommandEntry("mymod:home", "home", "mymod", "MyMod", true, false));
        var decl = new PluginDeclarations("MyMod", Map.of("home", Set.of("h")));
        var conflicts = List.of(new ConflictRecord("home", "EssentialsX", "MyMod",
                ConflictType.SHADOWED_PLUGIN_COMMAND, "WARN",
                "commands.yml (Paper): \"home\": {command: \"mymod:home\"}"));
        return new ScanReport(Instant.parse("2026-12-25T12:00:00Z"), entries,
                Map.of("MyMod", decl), conflicts);
    }

    @Test
    void markdownContainsTableAndSummary(@TempDir Path dir) throws Exception {
        Path out = FileReporter.write(dir, sample(), List.of("md")).get(0);
        String md = Files.readString(out);
        assertEquals("report-latest.md", out.getFileName().toString());
        assertTrue(md.contains("# CmdConflictDetector"));
        assertTrue(md.contains("| `home` | EssentialsX | MyMod | SHADOWED_PLUGIN_COMMAND | WARN |"));
        assertTrue(md.contains("commands.yml"));
        assertTrue(md.contains("## Summary by type"));
    }

    @Test
    void jsonIsStructuredAndParses(@TempDir Path dir) throws Exception {
        Path out = FileReporter.write(dir, sample(), List.of("json")).get(0);
        var root = JsonParser.parseString(Files.readString(out)).getAsJsonObject();
        assertEquals(2, root.get("scanned_entries").getAsInt());
        var conflicts = root.getAsJsonArray("conflicts");
        assertEquals(1, conflicts.size());
        assertEquals("EssentialsX", conflicts.get(0).getAsJsonObject().get("active_owner").getAsString());
        assertTrue(root.getAsJsonObject("counts_by_type").get("SHADOWED_PLUGIN_COMMAND").getAsLong() == 1);
    }

    @Test
    void csvHasHeaderAndRow(@TempDir Path dir) throws Exception {
        Path out = FileReporter.write(dir, sample(), List.of("csv")).get(0);
        List<String> lines = Files.readAllLines(out);
        assertEquals("command,active_owner,shadowed_owner,type,severity,hint", lines.get(0));
        assertTrue(lines.get(1).startsWith("home,EssentialsX,MyMod,SHADOWED_PLUGIN_COMMAND,WARN,"));
    }

    @Test
    void unknownFormatIsIgnored(@TempDir Path dir) throws Exception {
        var written = FileReporter.write(dir, sample(), List.of("xml"));
        assertTrue(written.isEmpty());
    }
}
