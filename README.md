# CmdConflictDetector

**Command & alias conflict detector for Minecraft servers** (Paper / Purpur / Spigot, Java 21+).

Scans the server's **entire command map** — every command and alias registered by every plugin (plus vanilla/Bukkit/Brigadier entries, including late registrations) — resolves **who owns what**, detects **who is shadowing whom**, and produces a clean table for console, in-game and exported files (Markdown / JSON / CSV), with a **diff** against the previous scan.

```text
+---------------------+--------------------+--------------------------+----------+---------+
| Comando/Alias       | Attivo (Vincitore) | Sovrascritto (Perdente)  | Tipo     | Gravita |
+---------------------+--------------------+--------------------------+----------+---------+
| lp                  | ConflictDemo       | LuckPerms                | SHADOWED | WARN    |
| perms               | ConflictDemo       | LuckPerms                | ALIAS    | WARN    |
| give                | ConflictDemo       | MINECRAFT                | VANILLA  | INFO    |
+---------------------+--------------------+--------------------------+----------+---------+
  page 1/1 - 3 conflicts total
```

## Why

Two plugins register `/home`, `/tp` or `/msg` and suddenly one command "stops working" — or worse, a *different* plugin answers. In Bukkit the last registration wins and the loser becomes invisible (reachable only via `plugin:command`). CmdConflictDetector makes all of that visible:

- **SHADOWED_PLUGIN_COMMAND** — plugin B took control of plugin A's primary command
- **ALIAS_COLLISION** — an alias points to a different plugin than the primary
- **VANILLA_OVERRIDE** — a plugin overrides a vanilla/Bukkit/Paper command (severity configurable: INFO/WARN)
- **DUPLICATE_PREFIX_OR_AMBIGUOUS** — same base label registered by multiple owners
- **UNOWNED_OR_DYNAMIC** — commands with no resolvable owner (script/bridge injection)

## How it works

```text
ServerLoadEvent ──► CommandMapScanner
                      │  Paper Server#getCommandMap()  (fallback: reflection)
                      │  getKnownCommands()            (fallback: knownCommands field)
                      │  ownership: PluginIdentifiableCommand, minecraft:/bukkit: namespaces,
                      │               fallback prefixes, declared plugin.yml commands
                      ▼
                CommandTable (pure model, unit-tested)
                      ▼
                ConflictAnalyzer ──► allowlist / ignored commands / severity policy
                      ▼
     ScanReport ──► console + in-game tables ──► reports/report-latest.{md,json,csv}
                      │
                      └► DiffEngine ──► new / resolved conflicts vs previous snapshot
```

The model + analyzer are **pure Java** (no Bukkit imports) — the whole detection logic is covered by unit tests without a server.

## Commands (`/cmdconflicts`, alias `/cmdconf`)

| Command | Description |
|---|---|
| `/cmdconflicts scan` | Full scan, writes reports, shows the table |
| `/cmdconflicts list [plugin\|all] [page]` | Filtered conflict table (paginated in-game) |
| `/cmdconflicts check <command\|alias>` | Everything about one label: registrations, owners, declared-by, conflicts, hint |
| `/cmdconflicts diff` | New vs resolved conflicts since the previous scan |
| `/cmdconflicts export <md\|json\|csv>` | Write a report file on demand |
| `/cmdconflicts reload` | Reload `config.yml` |

Permission: `cmdconflictdetector.admin` (default: op).

## Example Markdown report

```markdown
## Conflicts

| Comando/Alias | Attivo (Vincitore) | Sovrascritto (Perdente) | Tipo | Gravità |
|---|---|---|---|---|
| `lp` | ConflictDemo | LuckPerms | SHADOWED_PLUGIN_COMMAND | WARN |
| `perms` | ConflictDemo | LuckPerms | ALIAS_COLLISION | WARN |
| `give` | ConflictDemo | MINECRAFT | VANILLA_OVERRIDE | INFO |

## Resolution hints

- **`lp`** (LuckPerms → ConflictDemo): commands.yml (Paper): "lp": {command: "luckperms:lp"} forces the LuckPerms version
- **`give`** (MINECRAFT → ConflictDemo): documented override; restore with commands.yml: "give": {command: "minecraft:give"}
```

## Configuration

[`config.yml`](src/main/resources/config.yml), fully commented:

```yaml
scan-on-startup: true
delayed-rescan-seconds: 10     # catch late/injected registrations
warn-in-console-on-conflicts: true
include-vanilla-overrides: true
vanilla-override-severity: INFO
formats: [md, json, csv]
ignored-commands: []
allowed-overrides: []          # "home=essentials" or "EssentialsX>LuckPerms"
table-page-size: 8
```

Reports go to `plugins/CmdConflictDetector/reports/` (`report-latest.md/.json/.csv`) and a `snapshot.json` is kept for the diff.

## Installation

1. Requires **Java 21** (Paper 1.20.5+/1.21.x).
2. Drop `CmdConflictDetector-1.0.0.jar` into `plugins/`.
3. Restart — the scan runs after `ServerLoadEvent` (+ a delayed second pass), or run `/cmdconflicts scan`.

## Known limits

See [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) for Brigadier/Commodore internals, plugins that patch bytecode, and what the tool can and cannot see.

## Building from source

```bash
git clone https://github.com/cmdconflictdetector/cmdconflictdetector.git
cd cmdconflictdetector
mvn package     # -> target/CmdConflictDetector-1.0.0.jar (Java 21)
mvn test        # 24 unit tests (analyzer, diff, tables, reports)
```

## Roadmap

- [ ] `/cmdconflicts watch` — notify on every new registration at runtime
- [ ] Web dashboard from `report-latest.json`
- [ ] Brigadier tree inspection for sub-argument conflicts

## License

[MIT](LICENSE)
