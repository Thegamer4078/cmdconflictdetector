package net.cmdconflictdetector.model;

/**
 * One detected conflict.
 *
 * @param command      the command/alias in conflict (base label)
 * @param activeOwner  owner currently reachable when typing the command
 * @param shadowedOwner owner that declared/registered it but lost
 * @param type         conflict classification
 * @param severity     "ERROR" | "WARN" | "INFO"
 * @param hint         practical resolution hint (e.g. commands.yml snippet)
 */
public record ConflictRecord(String command, String activeOwner, String shadowedOwner,
                             ConflictType type, String severity, String hint) {

    public String dedupKey() {
        return command + "|" + activeOwner + "|" + shadowedOwner + "|" + type;
    }
}
