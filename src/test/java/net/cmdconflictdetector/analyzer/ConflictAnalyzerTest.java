package net.cmdconflictdetector.analyzer;

import net.cmdconflictdetector.model.CommandEntry;
import net.cmdconflictdetector.model.CommandTable;
import net.cmdconflictdetector.model.ConflictRecord;
import net.cmdconflictdetector.model.ConflictType;
import net.cmdconflictdetector.model.PluginDeclarations;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConflictAnalyzerTest {

    private static CommandEntry entry(String key, String owner, boolean active) {
        String[] parts = key.contains(":")
                ? new String[]{key.substring(0, key.indexOf(':')), key.substring(key.indexOf(':') + 1)}
                : new String[]{"", key};
        boolean vanilla = parts[0].equals("minecraft") || parts[0].equals("bukkit");
        return new CommandEntry(key.toLowerCase(), parts[1], parts[0], owner, active, vanilla);
    }

    private static CommandTable scenario() {
        CommandTable t = new CommandTable();
        // MyMod declares /home (primary, alias /h) but EssentialsX wins both keys
        t.add(entry("home", "EssentialsX", true));
        t.add(entry("essentials:home", "EssentialsX", true));
        t.add(entry("mymod:home", "MyMod", true));
        t.add(entry("h", "MyMod", true));
        t.add(entry("mymod:h", "MyMod", true));
        // plugin overrides vanilla /give
        t.add(entry("give", "MyMod", true));
        t.add(entry("minecraft:give", "MINECRAFT", true));
        // unqualified multi-owner label with a third plugin
        t.add(entry("warp", "BetterWarps", true));
        t.add(entry("essentials:warp", "EssentialsX", true));
        // ambiguous label: nobody declared it, two distinct owners in the map
        t.add(entry("zone", "UNKNOWN", true));
        t.add(entry("announcer:zone", "Announcer", true));
        // unowned dynamic command
        t.add(entry("runtimex", "UNKNOWN", true));
        // clean plugin command, no conflict
        t.add(entry("rconguard", "RconGuard", true));
        t.add(entry("rconguard:status", "RconGuard", true));

        t.addDeclarations(new PluginDeclarations("MyMod",
                Map.of("home", Set.of("h"))));
        t.addDeclarations(new PluginDeclarations("EssentialsX",
                Map.of("home", Set.of("h"), "warp", Set.of())));
        return t;
    }

    private static List<ConflictRecord> analyze() {
        return new ConflictAnalyzer(AnalyzerOptions.of(List.of(), List.of(), true, "INFO"))
                .analyze(scenario());
    }

    private static List<ConflictRecord> find(List<ConflictRecord> list, ConflictType type, String label) {
        Predicate<ConflictRecord> labelOk = label == null ? c -> true
                : c -> c.command().equalsIgnoreCase(label);
        return list.stream().filter(c -> c.type() == type).filter(labelOk).toList();
    }

    @Test
    void shadowedPrimaryCommandDetected() {
        List<ConflictRecord> hits = find(analyze(), ConflictType.SHADOWED_PLUGIN_COMMAND, "home");
        assertEquals(1, hits.size());
        assertEquals("EssentialsX", hits.get(0).activeOwner());
        assertEquals("MyMod", hits.get(0).shadowedOwner());
        assertEquals("WARN", hits.get(0).severity());
    }

    @Test
    void aliasCollisionDetected() {
        List<ConflictRecord> hits = find(analyze(), ConflictType.ALIAS_COLLISION, "h");
        assertEquals(1, hits.size());
        assertEquals("MyMod", hits.get(0).activeOwner());
        assertEquals("EssentialsX", hits.get(0).shadowedOwner());
    }

    @Test
    void vanillaOverrideDetected() {
        List<ConflictRecord> hits = find(analyze(), ConflictType.VANILLA_OVERRIDE, "give");
        assertEquals(1, hits.size());
        assertEquals("MyMod", hits.get(0).activeOwner());
        assertEquals("MINECRAFT", hits.get(0).shadowedOwner());
        assertEquals("INFO", hits.get(0).severity());
    }

    @Test
    void vanillaOverrideSeverityConfigurable() {
        var opts = AnalyzerOptions.of(List.of(), List.of(), true, "WARN");
        List<ConflictRecord> hits = find(new ConflictAnalyzer(opts).analyze(scenario()),
                ConflictType.VANILLA_OVERRIDE, "give");
        assertEquals("WARN", hits.get(0).severity());
    }

    @Test
    void ambiguousLabelDetected() {
        List<ConflictRecord> hits = find(analyze(),
                ConflictType.DUPLICATE_PREFIX_OR_AMBIGUOUS, "zone");
        assertEquals(1, hits.size());
        // typing /zone resolves to the exact-key entry (UNKNOWN owner)
        assertEquals("UNKNOWN", hits.get(0).activeOwner());
        assertEquals("Announcer", hits.get(0).shadowedOwner());
    }

    @Test
    void declaredShadowedLabelIsNotDuplicatedAsAmbiguous() {
        List<ConflictRecord> hits = find(analyze(),
                ConflictType.DUPLICATE_PREFIX_OR_AMBIGUOUS, "warp");
        assertEquals(0, hits.size());
        List<ConflictRecord> shadowed = find(analyze(), ConflictType.SHADOWED_PLUGIN_COMMAND, "warp");
        assertEquals(1, shadowed.size());
        assertEquals("EssentialsX", shadowed.get(0).shadowedOwner());
    }

    @Test
    void unownedCommandDetected() {
        List<ConflictRecord> hits = find(analyze(), ConflictType.UNOWNED_OR_DYNAMIC, "runtimex");
        assertEquals(1, hits.size());
        assertEquals("UNKNOWN", hits.get(0).activeOwner());
    }

    @Test
    void cleanPluginCommandsNotReported() {
        assertTrue(analyze().stream().noneMatch(c -> c.command().equals("rconguard")));
    }

    @Test
    void ignoredCommandsAreSkipped() {
        var opts = AnalyzerOptions.of(List.of("home", "give"), List.of(), true, "INFO");
        List<ConflictRecord> out = new ConflictAnalyzer(opts).analyze(scenario());
        assertTrue(out.stream().noneMatch(c -> c.command().equals("home")));
        assertTrue(out.stream().noneMatch(c -> c.command().equals("give")));
    }

    @Test
    void allowedOverridesFilterConflicts() {
        var byPair = AnalyzerOptions.of(List.of(), List.of("MyMod>EssentialsX"), true, "INFO");
        List<ConflictRecord> out = new ConflictAnalyzer(byPair).analyze(scenario());
        assertTrue(out.stream().noneMatch(c -> c.command().equals("home")));

        var byWinner = AnalyzerOptions.of(List.of(), List.of("h=MyMod"), true, "INFO");
        out = new ConflictAnalyzer(byWinner).analyze(scenario());
        assertTrue(out.stream().noneMatch(c -> c.command().equals("h")));
    }

    @Test
    void vanillaOverrideToggle() {
        var opts = AnalyzerOptions.of(List.of(), List.of(), false, "INFO");
        assertTrue(new ConflictAnalyzer(opts).analyze(scenario())
                .stream().noneMatch(c -> c.type() == ConflictType.VANILLA_OVERRIDE));
    }

    @Test
    void resolutionHintSuggestsCommandsYml() {
        List<ConflictRecord> hits = find(analyze(), ConflictType.SHADOWED_PLUGIN_COMMAND, "home");
        assertTrue(hits.get(0).hint().contains("commands.yml"));
        assertTrue(hits.get(0).hint().contains("mymod:home"));
    }
}
