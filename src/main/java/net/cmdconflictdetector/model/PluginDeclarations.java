package net.cmdconflictdetector.model;

import java.util.Map;
import java.util.Set;

/**
 * Commands a plugin DECLARES in its plugin.yml / paper-plugin.yml:
 * primary label -> aliases. Used to attribute shadowing even when the
 * loser is no longer reachable from the command map.
 *
 * @param plugin   plugin name
 * @param commands primary label -> declared aliases (all lowercased)
 */
public record PluginDeclarations(String plugin, Map<String, Set<String>> commands) {

    /** True when {@code label} is a declared primary command or alias of this plugin. */
    public boolean declares(String label) {
        String l = label.toLowerCase();
        if (commands.containsKey(l)) {
            return true;
        }
        for (Set<String> aliases : commands.values()) {
            if (aliases.contains(l)) {
                return true;
            }
        }
        return false;
    }

    /** Primary label owning {@code label}, or null if label is not declared. */
    public String primaryOf(String label) {
        String l = label.toLowerCase();
        if (commands.containsKey(l)) {
            return l;
        }
        for (Map.Entry<String, Set<String>> e : commands.entrySet()) {
            if (e.getValue().contains(l)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** All declared labels (primaries + aliases). */
    public Set<String> allLabels() {
        var out = new java.util.HashSet<String>(commands.keySet());
        commands.values().forEach(out::addAll);
        return out;
    }
}
