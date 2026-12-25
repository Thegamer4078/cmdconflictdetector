package net.cmdconflictdetector.model;

/**
 * One entry of the server's command map.
 *
 * @param key       the registration key as found in knownCommands (e.g. "tp",
 *                  "essentials:tp", "minecraft:give")
 * @param label     base label without namespace (e.g. "tp")
 * @param namespace prefix before ':' or "" when unqualified
 * @param owner     resolved owner: plugin name, "MINECRAFT", "BUKKIT" or "UNKNOWN"
 * @param active    true when typing this key actually dispatches THIS entry
 *                  (getCommand(key) resolves to it)
 * @param vanilla   true when the entry comes from the vanilla/Bukkit registry
 */
public record CommandEntry(String key, String label, String namespace, String owner,
                           boolean active, boolean vanilla) {

    public static final String MINECRAFT = "MINECRAFT";
    public static final String BUKKIT = "BUKKIT";
    public static final String UNKNOWN = "UNKNOWN";

    public boolean isPluginOwned() {
        return !owner.equals(MINECRAFT) && !owner.equals(BUKKIT) && !owner.equals(UNKNOWN);
    }
}
