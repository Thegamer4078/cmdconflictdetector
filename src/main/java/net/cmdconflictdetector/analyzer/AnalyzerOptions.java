package net.cmdconflictdetector.analyzer;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Analyzer configuration derived from config.yml. */
public record AnalyzerOptions(Set<String> ignoredCommands,
                              List<String> allowedOverrides,   // raw strings: "label=winner" or "loser>winner"
                              boolean includeVanillaOverrides,
                              String vanillaOverrideSeverity) {

    public static AnalyzerOptions of(List<String> ignoredCommands, List<String> allowedOverrides,
                                     boolean includeVanillaOverrides, String vanillaOverrideSeverity) {
        return new AnalyzerOptions(
                Set.copyOf(ignoredCommands.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList()),
                allowedOverrides == null ? List.of() : List.copyOf(allowedOverrides),
                includeVanillaOverrides,
                vanillaOverrideSeverity == null ? "INFO" : vanillaOverrideSeverity.toUpperCase(Locale.ROOT));
    }

    public boolean isIgnored(String label) {
        return ignoredCommands.contains(label.toLowerCase(Locale.ROOT));
    }

    /** True when the (command, winner) or (loser, winner) pair is explicitly allowed. */
    public boolean isAllowed(String label, String activeOwner, String shadowedOwner) {
        for (String raw : allowedOverrides) {
            String entry = raw.trim();
            if (entry.contains("=")) {
                String[] parts = entry.split("=", 2);
                if (parts[0].trim().equalsIgnoreCase(label)
                        && parts[1].trim().equalsIgnoreCase(activeOwner)) {
                    return true;
                }
            } else if (entry.contains(">")) {
                String[] parts = entry.split(">", 2);
                if (parts[0].trim().equalsIgnoreCase(shadowedOwner)
                        && parts[1].trim().equalsIgnoreCase(activeOwner)) {
                    return true;
                }
            }
        }
        return false;
    }
}
