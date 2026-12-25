package net.cmdconflictdetector.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure, Bukkit-free snapshot of the command map used by the analyzer.
 * Built by the scanner; constructible directly in unit tests.
 */
public final class CommandTable {

    private final Map<String, CommandEntry> byKey = new LinkedHashMap<>();
    private final Map<String, PluginDeclarations> declarations = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public void add(CommandEntry entry) {
        byKey.put(entry.key().toLowerCase(Locale.ROOT), entry);
    }

    public void addDeclarations(PluginDeclarations decl) {
        declarations.put(decl.plugin(), decl);
    }

    public CommandEntry forKey(String key) {
        return byKey.get(key.toLowerCase(Locale.ROOT));
    }

    public List<CommandEntry> all() {
        return List.copyOf(byKey.values());
    }

    /** All entries sharing the same base label, ordered with the exact-key entry first. */
    public List<CommandEntry> forLabel(String label) {
        String l = label.toLowerCase(Locale.ROOT);
        List<CommandEntry> out = new ArrayList<>();
        CommandEntry exact = byKey.get(l);
        if (exact != null) {
            out.add(exact);
        }
        for (CommandEntry e : byKey.values()) {
            if (!e.key().equals(l) && e.label().equals(l)) {
                out.add(e);
            }
        }
        return Collections.unmodifiableList(out);
    }

    /** Entry active when the user types {@code label} (exact unqualified key), or null. */
    public CommandEntry activeForLabel(String label) {
        CommandEntry e = byKey.get(label.toLowerCase(Locale.ROOT));
        return (e != null && e.active()) ? e : null;
    }

    public Map<String, PluginDeclarations> declarations() {
        return Collections.unmodifiableMap(declarations);
    }

    public boolean declarationsAvailable(String plugin) {
        return declarations.containsKey(plugin);
    }
}
