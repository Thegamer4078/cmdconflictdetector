<div align="center">

# 🧭 CmdConflictDetector

**Command & alias conflict detector for Minecraft servers**

Two plugins register `/home`, `/tp` or `/msg` — and suddenly one command
"stops working". CmdConflictDetector shows exactly **who shadows whom**, with
reports and diffs.

[![Build](https://github.com/Thegamer4078/cmdconflictdetector/actions/workflows/build.yml/badge.svg)](https://github.com/Thegamer4078/cmdconflictdetector/actions/workflows/build.yml)
![License](https://img.shields.io/badge/license-MIT-blue)
![Java](https://img.shields.io/badge/Java-21-orange)
![Minecraft](https://img.shields.io/badge/Paper%2FPurpur%2FSpigot-1.20.5%2B-green)
![Tests](https://img.shields.io/badge/tests-27%20passing-brightgreen)

</div>

---

## 🤔 What is this?

In Bukkit, **the last plugin to register a command wins** — and the loser
becomes invisible (reachable only via `plugin:command`, if you even know the
prefix). Players report "the command doesn't work"; nobody knows which plugin
took it.

CmdConflictDetector scans the **entire command map** — every command and alias
from every plugin, plus vanilla/Bukkit/Brigadier entries, including late
registrations — and resolves **who owns what**:

```text
+---------------------+--------------------+-------------------------+-----------+---------+
| Comando/Alias       | Attivo (Vincitore) | Sovrascritto (Perdente) | Tipo      | Gravita |
+---------------------+--------------------+-------------------------+-----------+---------+
| lp                  | ConflictDemo       | LuckPerms               | SHADOWED  | WARN    |
| perms               | LuckPerms          | ConflictDemo            | ALIAS     | WARN    |
| tps                 | spigot             | MINECRAFT               | VANILLA   | INFO    |
| give                | ConflictDemo       | MINECRAFT               | VANILLA   | INFO    |
| help                | UNKNOWN            | BUKKIT                  | AMBIGUOUS | INFO    |
| spark               | UNKNOWN            | paper                   | UNOWNED   | INFO    |
+---------------------+--------------------+-------------------------+-----------+---------+
  page 1/1 - 6 conflicts total
```

> 💡 **Every shadowed command comes with the exact `commands.yml` snippet** to
> force the namespace you actually want.

## ✨ Conflict types

| Type | Meaning | How to fix |
|---|---|---|
| 🥷 `SHADOWED_PLUGIN_COMMAND` | plugin B took control of plugin A's **primary** command | `commands.yml` snippet in the report |
| 🏷️ `ALIAS_COLLISION` | an **alias** points to a different plugin than the primary | same |
| 🧱 `VANILLA_OVERRIDE` | a plugin overrides a vanilla/Bukkit command (`give`, `help`, …) | often intentional — document it or restore with `minecraft:` |
| 🌀 `DUPLICATE_PREFIX_OR_AMBIGUOUS` | same label registered by multiple owners | decide the winner via `commands.yml` |
| 👻 `UNOWNED_OR_DYNAMIC` | no resolvable owner (script bridges, injected commands) | inspect the injecting plugin |

## 📦 Installation tutorial

### Requirements

| | |
|---|---|
| Server | Paper / Purpur / Spigot **1.20.5+** (api-version 1.21) |
| Java | **21+** |
| Dependencies | none |

### Step-by-step

**1 — Get the jar**

- ⬇️ [Actions tab](https://github.com/Thegamer4078/cmdconflictdetector/actions)
  → latest **Build** run → `CmdConflictDetector-jar` artifact, or
  `mvn package` from source.

**2 — Drop it in `plugins/` and restart**

```text
your-server/
└── plugins/
    └── CmdConflictDetector-1.0.0.jar
```

**3 — Wait for the automatic scans**

```text
[02:44:32] [CmdConflictDetector] report written: plugins/CmdConflictDetector/reports/report-latest.md
[02:44:32] [CmdConflictDetector] scan done in 136 ms: 220 command-map entries, 9 conflicts
```

The scan runs right after `ServerLoadEvent`, plus a **delayed second scan**
(default 10 s) to catch plugins that register commands late. You can always
re-run manually.

**4 — Read the reports**

Everything lands in `plugins/CmdConflictDetector/reports/`:
`report-latest.md` (paste into Discord/GitHub), `.json` (CI/dashboards),
`.csv` (Excel/Sheets).

## ⌨️ Commands

All commands require `cmdconflictdetector.admin` (default: **op**).
Alias: `/cmdconf`.

### `/cmdconflicts scan`

Full scan + writes reports + prints the table.

### `/cmdconflicts list [plugin|all] [page]`

Conflict table, optionally filtered by plugin involved (winner or loser) and
paginated in-game (default 8 rows per page).

```text
/cmdconflicts list LuckPerms
+---------------------+--------------------+-------------------------+-----------+---------+
| lp                  | ConflictDemo       | LuckPerms               | SHADOWED  | WARN    |
+---------------------+--------------------+-------------------------+-----------+---------+
```

### `/cmdconflicts check <command|alias>` 🔍

**The most useful command**: everything about one label in one place.

```text
/cmdconflicts check lp
[CmdConflictDetector] 'lp' - 3 registration(s):
[A] luckperms:lp owner=LuckPerms
[A] conflictdemo:lp owner=ConflictDemo
[A] lp owner=ConflictDemo
declared by:
  - ConflictDemo (primary)
  - LuckPerms (alias)
conflicts involving 'lp':
  [ALIAS_COLLISION] active=ConflictDemo shadowed=LuckPerms
  hint: commands.yml (Paper): "lp": {command: "luckperms:lp"} forces the LuckPerms version
```

Legend: `[A]` = active (what players get when typing it) · `[S]` = shadowed.

### `/cmdconflicts diff`

What changed since the previous scan — perfect right after installing or
updating a plugin:

```text
[CmdConflictDetector] diff vs previous scan:
+ new conflicts: 1
  + [SHADOWED_PLUGIN_COMMAND] 'warp' EssentialsX -> BetterWarps
- resolved conflicts: 2
```

### `/cmdconflicts export <md|json|csv>`

Write a report file on demand (same as the automatic export).

### `/cmdconflicts reload`

Reload `config.yml` after edits.

## ⚙️ Configuration

`plugins/CmdConflictDetector/config.yml`:

```yaml
scan-on-startup: true           # scan right after ServerLoadEvent
delayed-rescan-seconds: 10      # second pass for late registrations
warn-in-console-on-conflicts: true

include-vanilla-overrides: true
vanilla-override-severity: INFO # INFO or WARN

formats: [md, json, csv]        # what gets written to reports/

ignored-commands: []            # never reported, e.g. ["help"]

allowed-overrides: []           # legitimize known-good takeovers:
                                #   - "home=essentials"        (label=winner)
                                #   - "EssentialsX>LuckPerms"  (loser>winner)

table-page-size: 8              # rows per page in-game
```

> 💡 **Allowlist tip**: a `loser>winner` entry documents that "when X loses
> its command to Y, that's intentional" — ideal after a deliberate migration.

## 🧠 How it works

```mermaid
flowchart TD
    A[ServerLoadEvent + delayed rescan] --> B[CommandMapScanner]
    B -->|Paper getCommandMap + getKnownCommands, reflection fallback| C[CommandTable]
    B --> D[plugin.yml declared commands per plugin]
    C --> E{ConflictAnalyzer - pure, unit-tested}
    D --> E
    E --> F[SHADOWED · ALIAS · VANILLA · AMBIGUOUS · UNOWNED]
    F --> G[allowlist + ignored commands]
    G --> H[ScanReport]
    H --> I[console / chat tables]
    H --> J[report-latest.md / .json / .csv]
    H --> K[DiffEngine vs snapshot.json]
```

The model + analyzer are **pure Java** (no Bukkit imports) — the entire
detection logic is covered by unit tests without a server.

## ❓ FAQ

<details>
<summary><b>How do I fix a shadowed command?</b></summary>

Paper's `commands.yml` can force a namespace. The report generates the exact
snippet, e.g. to restore LuckPerms' `/lp`:

```yaml
commands:
  lp:
    command: "luckperms:lp"
```
</details>

<details>
<summary><b>Are vanilla overrides bad?</b></summary>

Not necessarily — EssentialsX taking `/msg` is normal. That's why
`VANILLA_OVERRIDE` defaults to INFO and is configurable. What matters is that
it's <b>documented</b> — which is exactly what the report does.
</details>

<details>
<summary><b>Why do I see UNKNOWN owners?</b></summary>

Commands registered without a resolvable owner (script bridges, proxy
utilities, bytecode-patched plugins). Use `/cmdconflicts check <name>` to
inspect, and see [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) for the
Brigadier/Commodore internals.
</details>

## 🛠 Building from source

```bash
git clone https://github.com/Thegamer4078/cmdconflictdetector.git
cd cmdconflictdetector
mvn package     # -> target/CmdConflictDetector-1.0.0.jar (Java 21)
mvn test        # 27 unit tests
```

## 🗺 Roadmap

- [ ] `/cmdconflicts watch` — notify on every runtime registration
- [ ] Web dashboard from `report-latest.json`
- [ ] Brigadier tree inspection for sub-argument conflicts

## 🤝 Family

| Plugin | Role |
|---|---|
| 🛡️ [PermsGuard](https://github.com/Thegamer4078/permsguard) | audits *what permissions exist* |
| 🔒 [RconGuard](https://github.com/Thegamer4078/rconguard) | guards *who can send commands* |
| 🧭 **CmdConflictDetector** (this repo) | detects *command/alias conflicts* |

## 📄 License

[MIT](LICENSE)
