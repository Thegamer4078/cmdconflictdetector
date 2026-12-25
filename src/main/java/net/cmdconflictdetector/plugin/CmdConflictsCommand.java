package net.cmdconflictdetector.plugin;

import net.cmdconflictdetector.model.CommandEntry;
import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ScanReport;
import net.cmdconflictdetector.reporter.DiffResult;
import net.cmdconflictdetector.reporter.FileReporter;
import net.cmdconflictdetector.reporter.TableRenderer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /cmdconflicts <scan|list|check|diff|export|reload> */
public final class CmdConflictsCommand implements TabExecutor {

    private final CmdConflictDetectorPlugin plugin;

    public CmdConflictsCommand(CmdConflictDetectorPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String @NotNull [] args) {
        if (args.length == 0) {
            usage(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "scan" -> scan(sender);
            case "list" -> list(sender, args);
            case "check" -> check(sender, args);
            case "diff" -> diff(sender);
            case "export" -> export(sender, args);
            case "reload" -> {
                plugin.reloadConfiguration();
                sender.sendMessage("§a[CmdConflictDetector] configuration reloaded");
            }
            default -> usage(sender);
        }
        return true;
    }

    private void usage(CommandSender sender) {
        sender.sendMessage("§b[CmdConflictDetector] §f/" + "cmdconflicts <scan|list|check|diff|export|reload>");
        sender.sendMessage("§7  scan                 - full scan + reports");
        sender.sendMessage("§7  list [plugin|all] [page] - show conflicts table");
        sender.sendMessage("§7  check <command|alias> - who owns it, who shadows it");
        sender.sendMessage("§7  diff                 - changes vs previous scan");
        sender.sendMessage("§7  export <md|json|csv> - write report file");
        sender.sendMessage("§7  reload               - reload config.yml");
    }

    private void scan(CommandSender sender) {
        sender.sendMessage("§7[CmdConflictDetector] scanning the command map...");
        ScanReport report = plugin.scan();
        boolean inGame = sender instanceof org.bukkit.entity.Player;
        int per = plugin.getConfig().getInt("table-page-size", 8);
        sender.sendMessage("§b[CmdConflictDetector] §f" + report.totalCommands()
                + " entries scanned, §e" + report.conflicts().size() + " conflicts");
        if (report.conflicts().isEmpty()) {
            sender.sendMessage("§aNo conflicts found.");
            return;
        }
        if (inGame) {
            for (String line : TableRenderer.renderPage(report.conflicts(), 1, per)) {
                sender.sendMessage(colorize(line));
            }
            sender.sendMessage("§7use /cmdconflicts list [plugin] [page] for more");
        } else {
            for (String line : TableRenderer.renderPage(report.conflicts(), 1, Integer.MAX_VALUE)) {
                sender.sendMessage(colorize(line));
            }
        }
    }

    private void list(CommandSender sender, String[] args) {
        ScanReport report = requireReport(sender);
        if (report == null) {
            return;
        }
        List<ConflictRecord> conflicts = report.conflicts();
        String filter = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "all";
        if (!filter.equals("all")) {
            conflicts = conflicts.stream()
                    .filter(c -> c.shadowedOwner().equalsIgnoreCase(filter)
                            || c.activeOwner().equalsIgnoreCase(filter))
                    .toList();
            if (conflicts.isEmpty()) {
                sender.sendMessage("§a[CmdConflictDetector] no conflicts involving '" + filter + "'");
                return;
            }
        }
        int per = plugin.getConfig().getInt("table-page-size", 8);
        int page = args.length >= 3 ? parsePage(args[2]) : 1;
        for (String line : TableRenderer.renderPage(conflicts, page, per)) {
            sender.sendMessage(colorize(line));
        }
    }

    private void check(CommandSender sender, String[] args) {
        ScanReport report = requireReport(sender);
        if (report == null || args.length < 2) {
            sender.sendMessage("§c[CmdConflictDetector] usage: /cmdconflicts check <command|alias>");
            return;
        }
        String label = args[1].toLowerCase(Locale.ROOT);
        List<CommandEntry> entries = new ArrayList<>();
        for (CommandEntry e : report.entries()) {
            if (e.label().equals(label)) {
                entries.add(e);
            }
        }
        if (entries.isEmpty()) {
            sender.sendMessage("§e[CmdConflictDetector] '" + label + "' is not registered in the command map");
            return;
        }
        sender.sendMessage("§b[CmdConflictDetector] §f'" + label + "' - " + entries.size()
                + " registration(s):");
        for (CommandEntry e : entries) {
            sender.sendMessage((e.active() ? "§a[A] " : "§7[S] ") + e.key()
                    + " §7owner=" + e.owner() + (e.vanilla() ? " §8(vanilla)" : ""));
        }
        sender.sendMessage("§7declared by:");
        report.declarations().values().stream()
                .filter(d -> d.declares(label))
                .forEach(d -> sender.sendMessage("  §f- " + d.plugin()
                        + (label.equals(d.primaryOf(label)) ? " §7(primary)" : " §7(alias)")));
        sender.sendMessage("§7conflicts involving '" + label + "':");
        boolean any = false;
        for (ConflictRecord c : report.conflicts()) {
            if (c.command().equalsIgnoreCase(label)) {
                any = true;
                sender.sendMessage("  §e[" + c.type() + "] §factive=" + c.activeOwner()
                        + " §7shadowed=" + c.shadowedOwner());
                if (!c.hint().isBlank()) {
                    sender.sendMessage("  §8hint: " + c.hint());
                }
            }
        }
        if (!any) {
            sender.sendMessage("  §anone");
        }
    }

    private void diff(CommandSender sender) {
        ScanReport report = requireReport(sender);
        if (report == null) {
            return;
        }
        DiffResult diff = plugin.lastDiff();
        sender.sendMessage("§b[CmdConflictDetector] §fdiff vs previous scan:");
        sender.sendMessage("§a+ new conflicts: " + diff.added().size());
        for (ConflictRecord c : diff.added()) {
            sender.sendMessage("  §a+ [" + c.type() + "] '" + c.command() + "' "
                    + c.shadowedOwner() + " -> " + c.activeOwner());
        }
        sender.sendMessage("§c- resolved conflicts: " + diff.resolved().size());
        for (ConflictRecord c : diff.resolved()) {
            sender.sendMessage("  §c- [" + c.type() + "] '" + c.command() + "' "
                    + c.shadowedOwner() + " -> " + c.activeOwner());
        }
        if (diff.added().isEmpty() && diff.resolved().isEmpty()) {
            sender.sendMessage("§anothing changed since the last scan");
        }
    }

    private void export(CommandSender sender, String[] args) {
        ScanReport report = requireReport(sender);
        if (report == null) {
            return;
        }
        String format = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "md";
        try {
            var written = FileReporter.write(plugin.reportsDir(), report, List.of(format));
            written.forEach(p -> sender.sendMessage("§a[CmdConflictDetector] written: " + p));
        } catch (IOException | IllegalArgumentException e) {
            sender.sendMessage("§c[CmdConflictDetector] export failed: " + e.getMessage());
        }
    }

    private int parsePage(String s) {
        try {
            return Math.max(1, Integer.parseInt(s));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private ScanReport requireReport(CommandSender sender) {
        ScanReport report = plugin.lastReport();
        if (report == null) {
            sender.sendMessage("§e[CmdConflictDetector] no scan yet - run /cmdconflicts scan first");
        }
        return report;
    }

    private String colorize(String line) {
        return line.startsWith("  page") ? "§8" + line : line;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, String @NotNull [] args) {
        if (args.length == 1) {
            List<String> subs = List.of("scan", "list", "check", "diff", "export", "reload");
            List<String> out = new ArrayList<>();
            for (String s : subs) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("export")) {
            return List.of("md", "json", "csv");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("list")) {
            List<String> out = new ArrayList<>(List.of("all"));
            if (plugin.lastReport() != null) {
                for (var e : plugin.lastReport().countsByLoser().keySet()) {
                    out.add(e);
                }
            }
            return out;
        }
        return List.of();
    }
}
