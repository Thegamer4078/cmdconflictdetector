package net.cmdconflictdetector.scanner;

import net.cmdconflictdetector.model.CommandEntry;
import net.cmdconflictdetector.model.CommandTable;
import net.cmdconflictdetector.model.PluginDeclarations;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;

/**
 * Builds a {@link CommandTable} from the live server.
 *
 * <p>Access strategy (each step degrades gracefully, never crashes):
 * command map via Paper {@code Server#getCommandMap()}, falling back to
 * reflection on the server instance; knownCommands via
 * {@code CommandMap#getKnownCommands()} falling back to the
 * {@code knownCommands} field. Ownership is resolved per command object
 * (PluginIdentifiableCommand, minecraft:/bukkit: namespaces, fallback
 * prefix, VanillaCommand), then applied to every key.</p>
 */
public final class CommandMapScanner {

    private final Logger logger;

    public CommandMapScanner(Logger logger) {
        this.logger = logger;
    }

    public CommandTable scan(List<Plugin> plugins) {
        CommandTable table = new CommandTable();

        CommandMap commandMap = findCommandMap();
        Map<String, Command> known = commandMap == null ? Map.of() : findKnownCommands(commandMap);

        // pass 1: group keys by command object, resolve owner per object
        Map<Command, List<String>> keysByCommand = new LinkedHashMap<>();
        for (Map.Entry<String, Command> e : known.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) {
                continue; // transient null entries while the map is being filled
            }
            keysByCommand.computeIfAbsent(e.getValue(), k -> new ArrayList<>()).add(e.getKey());
        }
        Map<Command, String> owners = new HashMap<>();
        for (Map.Entry<Command, List<String>> e : keysByCommand.entrySet()) {
            owners.put(e.getKey(), resolveOwner(e.getValue(), e.getKey()));
        }

        // pass 2: build entries, marking the active one per key.
        // The live map can change between passes (async Brigadier sync): be defensive.
        for (Map.Entry<String, Command> e : known.entrySet()) {
            String key = e.getKey();
            Command cmd = e.getValue();
            if (key == null || cmd == null) {
                continue;
            }
            String[] parts = splitKey(key);
            String namespace = parts[0];
            String label = parts[1];
            boolean active = isActive(commandMap, key, cmd);
            String owner = owners.getOrDefault(cmd, CommandEntry.UNKNOWN);
            boolean vanilla = namespace.equalsIgnoreCase("minecraft")
                    || owner.equals(CommandEntry.MINECRAFT);
            table.add(new CommandEntry(key.toLowerCase(Locale.ROOT), label, namespace,
                    owner, active, vanilla));
        }
        if (commandMap == null) {
            logger.warning("command map unavailable: scanned 0 entries (see docs/TROUBLESHOOTING.md)");
        } else if (known.isEmpty()) {
            // Paper fills the map asynchronously: empty right after ServerLoadEvent is normal.
            logger.info("command map empty (server still loading?)");
        }

        // pass 3: declared commands from plugin descriptions
        for (Plugin plugin : plugins) {
            PluginDeclarations decl = readDeclarations(plugin);
            if (decl != null) {
                table.addDeclarations(decl);
            } else {
                logger.fine("no parsable description for plugin " + plugin.getName());
            }
        }
        return table;
    }

    // ------------------------------------------------------------- command map

    private CommandMap findCommandMap() {
        try {
            var server = org.bukkit.Bukkit.getServer();
            var method = server.getClass().getMethod("getCommandMap");
            return (CommandMap) method.invoke(server);
        } catch (Throwable primary) {
            try {
                Field field = org.bukkit.Bukkit.getServer().getClass().getDeclaredField("commandMap");
                field.setAccessible(true);
                return (CommandMap) field.get(org.bukkit.Bukkit.getServer());
            } catch (Throwable fallback) {
                logger.warning("cannot access the command map: " + fallback.getClass().getSimpleName());
                return null;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Command> findKnownCommands(CommandMap commandMap) {
        try {
            var method = commandMap.getClass().getMethod("getKnownCommands");
            return (Map<String, Command>) method.invoke(commandMap);
        } catch (Throwable primary) {
            try {
                Field field = commandMap.getClass().getDeclaredField("knownCommands");
                field.setAccessible(true);
                return (Map<String, Command>) field.get(commandMap);
            } catch (Throwable fallback) {
                logger.warning("cannot read knownCommands: " + fallback.getClass().getSimpleName());
                return Map.of();
            }
        }
    }

    private boolean isActive(CommandMap commandMap, String key, Command cmd) {
        try {
            return commandMap != null && commandMap.getCommand(key) == cmd;
        } catch (Throwable t) {
            return !key.contains(":"); // best effort: unqualified keys are usually active
        }
    }

    // ---------------------------------------------------------------- owner

    private String resolveOwner(List<String> keys, Command cmd) {
        for (String key : keys) {
            if (cmd instanceof PluginIdentifiableCommand pic) {
                return pic.getPlugin().getName();
            }
        }
        Set<String> namespaces = new TreeSet<>();
        for (String key : keys) {
            String ns = splitKey(key)[0];
            if (!ns.isEmpty()) {
                namespaces.add(ns.toLowerCase(Locale.ROOT));
            }
        }
        if (namespaces.contains("minecraft")) {
            return CommandEntry.MINECRAFT;
        }
        if (namespaces.contains("bukkit")) {
            return CommandEntry.BUKKIT;
        }
        if (namespaces.size() == 1) {
            String only = namespaces.iterator().next();
            if (only.matches("[a-z0-9_-]+")) {
                return only;
            }
        }
        return CommandEntry.UNKNOWN;
    }

    /** Splits "namespace:label" into [namespace, label]; unqualified -> ["", label]. */
    static String[] splitKey(String key) {
        int colon = key.indexOf(':');
        if (colon < 0) {
            return new String[]{"", key.toLowerCase(Locale.ROOT)};
        }
        return new String[]{key.substring(0, colon), key.substring(colon + 1).toLowerCase(Locale.ROOT)};
    }

    // ---------------------------------------------------------- declarations

    private PluginDeclarations readDeclarations(Plugin plugin) {
        try {
            var description = plugin.getDescription();
            Map<String, Map<String, Object>> commands = description.getCommands();
            if (commands == null || commands.isEmpty()) {
                return new PluginDeclarations(plugin.getName(), Map.of());
            }
            Map<String, Set<String>> parsed = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, Object>> e : commands.entrySet()) {
                String primary = e.getKey().toLowerCase(Locale.ROOT);
                Set<String> aliases = new TreeSet<>();
                Object raw = e.getValue() == null ? null : e.getValue().get("aliases");
                if (raw instanceof String s) {
                    aliases.add(s.toLowerCase(Locale.ROOT));
                } else if (raw instanceof List<?> list) {
                    for (Object o : list) {
                        aliases.add(String.valueOf(o).toLowerCase(Locale.ROOT));
                    }
                }
                parsed.put(primary, aliases);
            }
            return new PluginDeclarations(plugin.getName(), parsed);
        } catch (Throwable t) {
            // paper-plugin.yml plugins or exotic loaders may not expose a legacy description
            return null;
        }
    }
}
