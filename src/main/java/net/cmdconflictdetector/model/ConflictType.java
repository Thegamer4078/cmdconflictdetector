package net.cmdconflictdetector.model;

/** Types of command/alias conflicts detected by the analyzer. */
public enum ConflictType {
    /** Plugin B took control of the primary command X that belonged to plugin A. */
    SHADOWED_PLUGIN_COMMAND,
    /** Alias Y points to a different plugin than the primary command X. */
    ALIAS_COLLISION,
    /** A plugin overrides a vanilla/Bukkit/Paper command. */
    VANILLA_OVERRIDE,
    /** Multiple owners registered under the same base label (ambiguous routing). */
    DUPLICATE_PREFIX_OR_AMBIGUOUS,
    /** Command registered without a clear owner (script, datapack bridge, injection). */
    UNOWNED_OR_DYNAMIC
}
