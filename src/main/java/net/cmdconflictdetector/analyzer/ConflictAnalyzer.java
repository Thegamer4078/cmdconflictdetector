package net.cmdconflictdetector.analyzer;

import net.cmdconflictdetector.model.CommandEntry;
import net.cmdconflictdetector.model.CommandTable;
import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ConflictType;
import net.cmdconflictdetector.model.PluginDeclarations;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure conflict detection over a {@link CommandTable}.
 *
 * <p>Detection passes: (1) declared primary/alias labels shadowed by another
 * owner; (2) plugin-over-vanilla overrides; (3) ambiguous multi-owner labels;
 * (4) unowned active commands. Allowlist and ignored commands are applied
 * last.</p>
 */
public final class ConflictAnalyzer {

    /** Well-known vanilla/Bukkit/Paper labels (base labels, lowercased). */
    public static final Set<String> VANILLA_LABELS = Set.of(
            "give", "tp", "teleport", "kill", "gamemode", "gamemoderule", "help", "me", "msg", "tell",
            "w", "list", "seed", "stop", "whitelist", "ban", "ban-ip", "banlist", "pardon", "pardon-ip",
            "op", "deop", "kick", "time", "weather", "save-all", "save-on", "save-off", "say",
            "effect", "clear", "defaultgamemode", "difficulty", "enchant", "experience", "xp",
            "fill", "gamerule", "locate", "particle", "playsound", "recipe", "replaceitem",
            "scoreboard", "setworldspawn", "spawnpoint", "spreadplayers", "summon", "trigger",
            "worldborder", "plugins", "version", "ver", "about", "reload", "tps", "timings",
            "ping", "setmaxplayers", "spectate", "rotate", "transfer", "test");

    private final AnalyzerOptions opts;

    public ConflictAnalyzer(AnalyzerOptions opts) {
        this.opts = opts;
    }

    public List<ConflictRecord> analyze(CommandTable table) {
        List<ConflictRecord> out = new ArrayList<>();
        Set<String> coveredLabels = new HashSet<>();

        // 1) declared commands shadowed by another owner
        for (PluginDeclarations decl : table.declarations().values()) {
            for (String label : decl.allLabels()) {
                if (opts.isIgnored(label)) {
                    continue;
                }
                CommandEntry active = table.activeForLabel(label);
                if (active == null || active.owner().equalsIgnoreCase(decl.plugin())) {
                    continue;
                }
                if (!active.isPluginOwned() && !isVanillaOverrideCandidate(label, active)) {
                    continue;
                }
                String normalized = label.toLowerCase(Locale.ROOT);
                coveredLabels.add(normalized); // covered even when allowlisted
                if (opts.isAllowed(label, active.owner(), decl.plugin())) {
                    continue;
                }
                ConflictType type = label.equals(decl.primaryOf(label))
                        ? ConflictType.SHADOWED_PLUGIN_COMMAND
                        : ConflictType.ALIAS_COLLISION;
                out.add(new ConflictRecord(
                        label,
                        active.owner(),
                        decl.plugin(),
                        type,
                        "WARN",
                        resolutionHint(table, label, decl.plugin())));
            }
        }

        // 2) plugin overrides of vanilla/Bukkit commands (labels not covered above)
        if (opts.includeVanillaOverrides()) {
            for (CommandEntry e : table.all()) {
                if (!e.active() || !e.isPluginOwned() || !isVanillaOverrideCandidate(e.label(), e)) {
                    continue;
                }
                String label = e.label().toLowerCase(Locale.ROOT);
                if (opts.isIgnored(label) || coveredLabels.contains(label)) {
                    continue;
                }
                coveredLabels.add(label); // covered even when allowlisted
                if (opts.isAllowed(label, e.owner(), CommandEntry.MINECRAFT)
                        || opts.isAllowed(label, e.owner(), CommandEntry.BUKKIT)) {
                    continue;
                }
                out.add(new ConflictRecord(
                        label,
                        e.owner(),
                        VANILLA_LABELS.contains(label) ? CommandEntry.MINECRAFT : CommandEntry.BUKKIT,
                        ConflictType.VANILLA_OVERRIDE,
                        opts.vanillaOverrideSeverity(),
                        "documented override; to restore the vanilla behaviour use commands.yml "
                                + "with \"" + label + "\": {command: \"minecraft:" + label + "\"}"));
            }
        }

        // 3) ambiguous labels: multiple distinct owners registered under one base label
        for (CommandEntry e : table.all()) {
            String label = e.label().toLowerCase(Locale.ROOT);
            if (coveredLabels.contains(label) || opts.isIgnored(label)) {
                continue;
            }
            List<CommandEntry> variants = table.forLabel(label);
            Set<String> owners = new HashSet<>();
            for (CommandEntry v : variants) {
                owners.add(v.owner());
            }
            if (owners.size() > 1) {
                String winner = e.owner();
                String loser = owners.stream()
                        .filter(o -> !o.equalsIgnoreCase(winner))
                        .sorted()
                        .findFirst()
                        .orElse(CommandEntry.UNKNOWN);
                if (opts.isAllowed(label, winner, loser)) {
                    continue;
                }
                out.add(new ConflictRecord(label, winner, loser,
                        ConflictType.DUPLICATE_PREFIX_OR_AMBIGUOUS, "INFO",
                        resolutionHint(table, label, loser)));
                coveredLabels.add(label);
            }
        }

        // 4) unowned active commands (no PluginIdentifiableCommand, no namespace owner)
        Set<String> reportedUnowned = new HashSet<>();
        for (CommandEntry e : table.all()) {
            if (e.active() && e.owner().equals(CommandEntry.UNKNOWN)
                    && !opts.isIgnored(e.label().toLowerCase(Locale.ROOT))
                    && reportedUnowned.add(e.label().toLowerCase(Locale.ROOT))) {
                out.add(new ConflictRecord(e.label(), CommandEntry.UNKNOWN, "-",
                        ConflictType.UNOWNED_OR_DYNAMIC, "INFO",
                        "no owner resolvable: inspect the plugins that inject commands dynamically"));
            }
        }

        return out;
    }

    private boolean isVanillaOverrideCandidate(String label, CommandEntry active) {
        String l = label.toLowerCase(Locale.ROOT);
        return VANILLA_LABELS.contains(l)
                || active.namespace().equalsIgnoreCase("minecraft")
                || active.namespace().equalsIgnoreCase("bukkit");
    }

    /** Suggests the Paper commands.yml snippet to force the loser's namespace. */
    private String resolutionHint(CommandTable table, String label, String loserPlugin) {
        String prefix = null;
        for (CommandEntry e : table.forLabel(label)) {
            if (e.owner().equalsIgnoreCase(loserPlugin) && !e.namespace().isEmpty()) {
                prefix = e.namespace();
                break;
            }
        }
        if (prefix == null) {
            prefix = loserPlugin.toLowerCase(Locale.ROOT).replace(' ', '_');
        }
        return "commands.yml (Paper): \"" + label + "\": {command: \"" + prefix + ":" + label
                + "\"} forces the " + loserPlugin + " version";
    }
}
