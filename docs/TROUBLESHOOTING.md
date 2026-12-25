# Troubleshooting & known limits

## The scan shows fewer commands than expected

- **Brigadier-only registrations.** Since 1.13 vanilla commands live in
  Brigadier. Paper mirrors them into the Bukkit command map under
  `minecraft:` keys, which CmdConflictDetector reads. Pure-Brigadier custom
  nodes (registered by some libs directly into the dispatcher, outside the
  Bukkit map) are **not** visible to any Bukkit plugin API — a future
  version may inspect the Brigadier tree reflectively (roadmap).
- **Commodore parsing.** Plugins using Commodore install *argument parsers*
  on top of existing Bukkit commands; the command itself is still one entry.
  CmdConflictDetector reports command/alias ownership, not argument-level
  tab-completion conflicts.
- **Late registrations.** Plugins that register commands after
  `ServerLoadEvent` (or on first use via injection) are caught by the
  delayed re-scan (`delayed-rescan-seconds`) or by running
  `/cmdconflicts scan` manually. If a plugin registers *and unregisters*
  between the two passes, the diff will show it as appearing/resolving.
- **Empty first scan.** Paper fills the command map asynchronously, so the
  scan scheduled right after `ServerLoadEvent` can see zero entries. In that
  case nothing is written (`command map empty` info in the console, no
  report files, `snapshot.json` untouched) and the delayed re-scan or a
  manual `/cmdconflicts scan` persists normally.

## Ownership resolution

- Owner resolution order: `PluginIdentifiableCommand` → `minecraft:` namespace
  → `bukkit:` namespace → unique fallback prefix → `UNKNOWN`.
- Bukkit's own commands (plugins, version, reload, …) are registered with the
  `bukkit:` fallback prefix, so they resolve to `BUKKIT`, not `UNKNOWN`.
- `UNKNOWN` entries usually mean dynamic injection (script bridges, proxy
  utilities, bytecode-patched plugins). Check `/cmdconflicts check <name>`.

## plugin.yml / paper-plugin.yml declarations

- Declarations are read from the legacy `PluginDescriptionFile`
  (`getDescription()`), which covers classic `plugin.yml` plugins.
- Plugins using the new **`paper-plugin.yml`** format may not expose their
  command declarations through that API; for those, ownership still works
  (registration-level) but "declared but shadowed" attribution may be
  unavailable. Watch the console for `no parsable description` debug notes.
- Plugins that **build commands in code** (no plugin.yml `commands:` section)
  are still fully detected at registration level; they simply have no
  "declared" list to attribute shadowing against.

## Bytecode patching & exotic cases

- Plugins that patch other plugins' bytecode or replace command objects at
  runtime can defeat the ownership model (the object identity changes).
  These show up as `UNOWNED_OR_DYNAMIC` or as ownership changes in the
  **diff** — which is exactly what you want to notice.
- Reflection-based *renaming* of existing commands (some router plugins)
  changes the map between scans; check `/cmdconflicts diff`.
- If `knownCommands` becomes unreachable in a future Paper version, the
  scanner degrades to 0 entries with a console warning — it will never
  crash the server. In that case, open an issue with your server version.

## Conflicts that are actually fine

- Every vanilla override (`VANILLA_OVERRIDE`) is intentional in many setups
  (e.g. EssentialsX taking `/msg`). Use `vanilla-override-severity: INFO`
  (default) or add the pair to `allowed-overrides`.
- Namespaced keys (`plugin:command`) are normal, not conflicts: they exist
  for every plugin command. Only the *unqualified* key routing matters.
