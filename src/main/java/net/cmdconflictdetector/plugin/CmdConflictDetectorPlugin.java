package net.cmdconflictdetector.plugin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.cmdconflictdetector.analyzer.AnalyzerOptions;
import net.cmdconflictdetector.analyzer.ConflictAnalyzer;
import net.cmdconflictdetector.model.CommandEntry;
import net.cmdconflictdetector.model.CommandTable;
import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ConflictType;
import net.cmdconflictdetector.model.ScanReport;
import net.cmdconflictdetector.reporter.DiffResult;
import net.cmdconflictdetector.reporter.DiffEngine;
import net.cmdconflictdetector.reporter.FileReporter;
import net.cmdconflictdetector.scanner.CommandMapScanner;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * CmdConflictDetector — scans the server's command map, resolves ownership
 * of every command/alias and reports who shadows whom, with exports and
 * diffs against the previous scan.
 */
public final class CmdConflictDetectorPlugin extends JavaPlugin implements Listener {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private CommandMapScanner scanner;
    private ConflictAnalyzer analyzer;
    private ScanReport lastReport;
    private DiffResult lastDiff = new DiffResult(List.of(), List.of());

    @Override
    public void onEnable() {
        saveDefaultConfig();
        scanner = new CommandMapScanner(getLogger());
        rebuildAnalyzer();
        getServer().getPluginManager().registerEvents(this, this);
        CmdConflictsCommand executor = new CmdConflictsCommand(this);
        PluginCommand command = getCommand("cmdconflicts");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        if (getConfig().getBoolean("scan-on-startup", true)) {
            // Command map is read live: an initial scan right after load covers
            // everything registered during plugin enable.
            getServer().getPluginManager().registerEvents(new Listener() {
                @EventHandler
                public void onServerLoad(ServerLoadEvent event) {
                    runDelayed(1L);
                    int seconds = getConfig().getInt("delayed-rescan-seconds", 10);
                    if (seconds > 0) {
                        runDelayed(seconds * 20L);
                    }
                }
            }, this);
        }
        getLogger().info("CmdConflictDetector enabled - /cmdconflicts scan to audit the command map");
    }

    private void runDelayed(long delayTicks) {
        getServer().getScheduler().runTaskLater(this, this::scan, delayTicks);
    }

    /** Full scan: command map -> analyzer -> reports -> diff -> warnings. */
    public ScanReport scan() {
        long start = System.currentTimeMillis();
        var table = scanner.scan(new ArrayList<>(Arrays.asList(
                Bukkit.getPluginManager().getPlugins())));
        List<CommandEntry> entries = table.all();
        List<ConflictRecord> conflicts = analyzer.analyze(table);
        ScanReport report = new ScanReport(java.time.Instant.now(), entries,
                table.declarations(), conflicts);
        if (!shouldPersist(entries)) {
            // Paper fills the command map asynchronously: the scan scheduled 1
            // tick after ServerLoadEvent can legitimately see zero entries.
            // Skip reports and the snapshot so the diff is not polluted.
            getLogger().info("command map empty - report/snapshot skipped (server still loading?)");
            return report;
        }
        lastReport = report;
        lastDiff = DiffEngine.of(loadSnapshot(), conflicts);
        saveSnapshot(conflicts);
        writeReports(report);
        long elapsed = System.currentTimeMillis() - start;

        getLogger().info(String.format("scan done in %d ms: %d command-map entries, %d conflicts "
                        + "(new: %d, resolved: %d)", elapsed, report.totalCommands(),
                conflicts.size(), lastDiff.added().size(), lastDiff.resolved().size()));
        if (getConfig().getBoolean("warn-in-console-on-conflicts", true)) {
            for (ConflictRecord c : conflicts) {
                if ("WARN".equals(c.severity()) || "ERROR".equals(c.severity())) {
                    getLogger().warning("[" + c.type() + "] '" + c.command() + "': active="
                            + c.activeOwner() + ", shadowed=" + c.shadowedOwner());
                }
            }
        }
        return report;
    }

    /**
     * True when the scan is worth persisting: an empty command map means the
     * server is still loading, so nothing should overwrite reports/snapshot.
     */
    static boolean shouldPersist(List<CommandEntry> entries) {
        return entries != null && !entries.isEmpty();
    }

    private void writeReports(ScanReport report) {
        try {
            List<String> formats = getConfig().getStringList("formats");
            if (formats.isEmpty()) {
                formats = List.of("md", "json");
            }
            var written = FileReporter.write(reportsDir(), report, formats);
            written.forEach(p -> getLogger().info("report written: " + p));
        } catch (IOException e) {
            getLogger().warning("could not write reports: " + e.getMessage());
        }
    }

    public Path reportsDir() {
        return getDataFolder().toPath().toAbsolutePath().resolve("reports");
    }

    public AnalyzerOptions analyzerOptions() {
        return AnalyzerOptions.of(
                getConfig().getStringList("ignored-commands"),
                getConfig().getStringList("allowed-overrides"),
                getConfig().getBoolean("include-vanilla-overrides", true),
                getConfig().getString("vanilla-override-severity", "INFO"));
    }

    public void rebuildAnalyzer() {
        this.analyzer = new ConflictAnalyzer(analyzerOptions());
    }

    // ----------------------------------------------------------- snapshot IO

    private Path snapshotFile() {
        return getDataFolder().toPath().toAbsolutePath().resolve("snapshot.json");
    }

    private void saveSnapshot(List<ConflictRecord> conflicts) {
        try {
            JsonArray arr = new JsonArray();
            for (ConflictRecord c : conflicts) {
                JsonObject o = new JsonObject();
                o.addProperty("command", c.command());
                o.addProperty("active_owner", c.activeOwner());
                o.addProperty("shadowed_owner", c.shadowedOwner());
                o.addProperty("type", c.type().name());
                o.addProperty("severity", c.severity());
                o.addProperty("hint", c.hint());
                arr.add(o);
            }
            JsonObject root = new JsonObject();
            root.addProperty("scanned_at", java.time.Instant.now().toString());
            root.add("conflicts", arr);
            Files.writeString(snapshotFile(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            getLogger().warning("could not save snapshot: " + e.getMessage());
        }
    }

    private List<ConflictRecord> loadSnapshot() {
        Path file = snapshotFile();
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            List<ConflictRecord> out = new ArrayList<>();
            for (var e : root.getAsJsonArray("conflicts")) {
                JsonObject o = e.getAsJsonObject();
                out.add(new ConflictRecord(
                        o.get("command").getAsString(),
                        o.get("active_owner").getAsString(),
                        o.get("shadowed_owner").getAsString(),
                        ConflictType.valueOf(o.get("type").getAsString()),
                        o.get("severity").getAsString(),
                        o.has("hint") ? o.get("hint").getAsString() : ""));
            }
            return out;
        } catch (Exception e) {
            getLogger().warning("could not load snapshot: " + e.getMessage());
            return List.of();
        }
    }

    // -------------------------------------------------------------- accessors

    public ScanReport lastReport() {
        return lastReport;
    }

    public DiffResult lastDiff() {
        return lastDiff;
    }

    /** Re-applies config-derived options after /cmdconflicts reload. */
    public void reloadConfiguration() {
        reloadConfig();
        rebuildAnalyzer();
    }
}
