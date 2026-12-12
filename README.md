# ValkyriaTwilight

Native Paper Factions extraction zone with PvE and PvPvE rings, weighted rewards, seasonal statistics and suite integrations.

## Download

[Download ValkyriaTwilight_1.21.11-26.3.jar](https://github.com/FiveSOCE/Valkyria-Twilight/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaTwilight_1.21.11-26.3.jar)

[Release page](https://github.com/FiveSOCE/Valkyria-Twilight/releases/tag/valkyria-modern-1.21.11-26.3) · [Build status](https://github.com/FiveSOCE/Valkyria-Twilight/actions/workflows/build.yml)

The link is populated by successful main-branch CI. This is a staging/prerelease JAR, not a live-certified production build. Public entry is closed by default.

## Requirements and dependencies

- Paper 1.21.11 (Java 21) or Paper 26.3 (Java 25); compatibility compiled against both endpoints. Intermediate versions require validation.
- Dedicated loaded, fully imported or pregenerated map, safe sanctuary, and outside extraction location. No map included; no automatic world import.
- Writable plugin data directory, SQLite JDBC 3.49.1.0 (Paper library resolver; repository access at first startup), backups and sufficient CPU/memory for mob population.
- Required opening services: [Core](https://github.com/FiveSOCE/Valkyria-Core), [Factions](https://github.com/FiveSOCE/Valkyria-Factions), [CombatTag](https://github.com/FiveSOCE/Valkyria-Combat-tag) with combat logging enabled, [Backpacks](https://github.com/FiveSOCE/Valkyria-Backpacks) with offline drain API. Use matching updated builds.
- Soft dependencies / suite policy: ValkyriaCombat, ValkyriaFly, ValkyriaJellylegs, ValkyriaStaff, LuckPerms. Install and test their existing gameplay/permission behaviour.
- Optional reward providers: ValkyriaItems, ValkyriaEnchantments, ValkyriaSpawners, ValkyriaCrates, ValkyriaWithdraw, ValkyriaBoosters. Required if corresponding factory configured. Use updated native factories.
- Optional lifecycle and notifications: ValkyriaSeasons (matching TWILIGHT reset target), ValkyriaDiscord (configured logical route). No MythicMobs, Citizens, or resource pack required.

## Setup

1. Install matching dependencies and JAR; start the server, keep closed.
2. Import and load map using server tooling. Set `world: twilight` in config or run `/vtz setworld <loaded-world>` from outside the selected world, while both worlds empty and zone closed.
3. Add the selected world to `excluded-worlds` in `plugins/ValkyriaFactions/config.yml`, then reload Factions. Grant trusted setup staff bypass permission. Stand at centre and run `/vtz setcenter`, select the floating sanctuary cuboid with WorldEdit/FAWE and run `/vtz setsafezone`, then stand in sanctuary and run `/vtz setspawn`. Set outside extraction with `/vtz setexit` or configure Core `shared-spawn`. Explicit exit overrides Core.
4. Configure ring radii, loot tables and structure exclusions. Run /vtz rotateportals and /vtz debug.
5. On isolated staging server use development.travel-testing and development.mob-testing as needed (reload via restart; /vtz reload disables test flags). Test the checklist below.
6. Close the zone, set production.live-tests-approved: true only after actual staging tests; restart or reload while closed; console /vtz enable. Public entry is conditional on required services and valid locations. Never bypass approval on a live server.

## Gameplay

| Zone | Radius (blocks) | Rules |
|---|---:|---|
| Sanctuary | Separate 3D cuboid above Ring 1 | No combat |
| Ring 1 | 0–75 | PvE |
| Ring 2 | 75–150 | PvPvE |
| Ring 3 | 150–250 | PvPvE |

Three horizontal gameplay rings with configurable centre/radii. The floating sanctuary is a separate cuboid; terrain underneath remains Ring 1. Initial drop into Ring 1 has one-use fall protection and returning to the sanctuary from below is blocked. Entry free, 5s warmup, 30s cooldown, movement/damage cancellation, combat-tag restriction. Extract via sanctuary or portal; successful portal extraction clears combat tag. Flight/gliding blocked; block editing, fishing, chorus fruit, terrain explosions, ender chest access and unapproved commands restricted. Ender pearls are blocked throughout Twilight. Faction membership, chat, management, power regeneration and death power loss remain active; territory commands and protections are disabled by Factions. Same faction friendly fire prevented. Existing suite cooldowns and combat restrictions still apply. Staff bypass is privileged. Death drops inventory, armour, offhand and linked backpack contents, clears retained XP and respawns outside. Combat logout uses CombatTag escrow and recovery journal; interrupted transactions require staff reconciliation, not automatic replay.

## Mobs and rewards

| Mob | Earliest ring | Base HP | Damage | Speed | XP | Ability |
|---|---:|---:|---:|---:|---:|---|
| Warrior | 1 | 40 | 6 | .23 | 35 | Weakness |
| Archer | 1 | 30 | 5 | .25 | 20 | Arrow volley |
| Stalker | 1 | 25 | 5 | .32 | 15 | Slowness |
| Assassin | 2 | 30 | 9 | .35 | 30 | Dash strike |
| Guardian | 2 | 100 | 10 | .18 | 40 | Slam/knockback |
| Priest | 3 | 40 | 4 | .23 | 35 | Nearby mob healing |
| Sorcerer | 3 | 50 | 8 | .23 | 40 | Delayed blast |
| Berserker | 3 | 80 | 12 | .28 | 50 | Low-health rage |

Default pack 4; global cap 150; local caps 24/24/30; attempts every 5s; distances 9–28, despawn 75; elite chances 2/8/20%. Per-ring/elite scaling, custom equipment and permanent potion effects. Normal one roll, elite two rolls by default, final player-attributed hit only; no vanilla equipment drops. Six independent normal/elite tables. Empty/disabled table suppresses corresponding spawn. Default tables contain expanded vanilla loot. Ring health multipliers are 1/4/10, elite 2x. Use /vtz importloot preview then /vtz importloot confirm while closed and empty to append bundled vanilla rewards and native unopened runes, money notes, XP vouchers, spawners, keys and boosters. Existing entries are preserved and unavailable providers skipped. A configuration backup is created before confirmation. Reward delivery active backpack → inventory → public ground. Rare rewards broadcast, log, count and publish Discord notification.

Shift-click an item from your inventory in an administrative loot table, or use Add held item, to open an item snapshot draft. Edit weight, minimum/maximum quantity and rare announcement, then Save reward. The original item is not consumed. Snapshots preserve the complete ItemStack, including custom enchantments and plugin metadata; reward rolls clone the snapshot and apply the configured quantity. Items with unique identifiers or externally stored state may not support safe duplication; use native factories for those when fresh issuance is required. Native factories remain optional and require weight > 0 and min/max = 1.

| factory | Fields | Rings |
|---|---|---|
| spawner | id (entity), spawner-stack | 1–3 |
| rune | id, level | 1–3 |
| unopened-rune | level (1–3) | 1–3 |
| money-note | value | 1–3 |
| xp-voucher | value (native XP levels) | 1–3 |
| custom-item | id | 2–3 |
| crate-key | id | 2–3 |
| booster | id (channel), multiplier, seconds | 3 |

Example: `{factory: booster, id: xp, multiplier: 2.0, seconds: 1800, weight: 0.1, min: 1, max: 1, rare: true}`. Use actual provider IDs. Rank/perk vouchers excluded from custom item factory. Loot GUI supports item snapshots and optional native factories via private intercepted chat input, weight/quantity/rarity edits, pagination and toggles. Factory issuance failure is logged, not silently replaced with counterfeit items.

## Portals

Six random portals (two per ring), rotate every 1800s, warning 60s; permanent admin portals additional. Holograms/particles, coordinates, instant extraction. Existing chunks only; bounded synchronous loads (default 16, max 32), no new terrain generation. Structure material heuristic and explicit rectangular exclusion regions; imported structures require manual exclusions for reliable avoidance. Rotation preserves old set on failure. World changes clear old portal and sanctuary locations; recreate them. Benchmark chunk loads on host.

## Commands and permissions

Player commands: /twilight (alias /tz), /twilight leave, /twilight info, /twilight portals, /twilight loot, /twilight stats [lifetime], /twilight top [metric] [lifetime]. All require `valkyriatwilight.use` (default true). Metrics: mob_kills, ring_1_kills, ring_2_kills, ring_3_kills, elite_kills, player_kills, deaths, extractions, time_seconds, rare_rewards.

Admin root `valkyriatwilight.admin` (default op) grants child permissions below. Root permission is required even when individual nodes are granted; GUI checks root. `valkyriatwilight.bypass` defaults false.

| Command | Permission | Purpose |
|---|---|---|
| /vtz status | valkyriatwilight.admin.status | Display state and tracked mob count. |
| /vtz reload | valkyriatwilight.admin.reload | Reload configuration while closed and empty. |
| /vtz rings | valkyriatwilight.admin.rings | Open radius editor. |
| /vtz setcenter | valkyriatwilight.admin.setcenter | Set centre at your position; closed zone. |
| /vtz enable | valkyriatwilight.admin.enable | Console only; requires staging approval and healthy services. |
| /vtz disable | valkyriatwilight.admin.disable | Close and evacuate online players. |
| /vtz evacuate | valkyriatwilight.admin.evacuate | Close and evacuate online players. |
| /vtz killmobs | valkyriatwilight.admin.killmobs | Remove tracked mobs. |
| /vtz rotateportals | valkyriatwilight.admin.rotateportals | Rotate random portals; preserve previous set on failure. |
| /vtz portals | valkyriatwilight.admin.portals | Portal administration GUI (console lists coordinates). |
| /vtz debug | valkyriatwilight.admin.debug | Integration diagnostics. |
| /vtz importloot preview/confirm | valkyriatwilight.admin.importloot | Append expanded loot preset while closed and empty. |
| /vtz loot | valkyriatwilight.admin.loot | Edit six loot tables and factory rewards. |
| /vtz mobs | valkyriatwilight.admin.mobs | Edit mob stats, equipment and effects. |
| /vtz setsafezone | valkyriatwilight.admin.setsafezone | Define the floating sanctuary from a WorldEdit/FAWE cuboid. |
| /vtz setspawn | valkyriatwilight.admin.setspawn | Set sanctuary spawn at your position. |
| /vtz setexit | valkyriatwilight.admin.setexit | Set outside extraction location. |
| /vtz addportal | valkyriatwilight.admin.addportal | Add permanent portal at your position. |
| /vtz removeportal | valkyriatwilight.admin.removeportal | Remove nearby permanent portal. |
| /vtz spawnmob | valkyriatwilight.admin.spawnmob | <type> [elite] — spawn near administrator in valid ring. |
| /vtz setworld | valkyriatwilight.admin.setworld | <loaded-world> — select empty world; closed zone. |

## Configuration and persistence

- config.yml: world, centre, radii, sanctuary, entry, exit, portals, spawning, rings, elite, mobs, loot, production/development gates, discord.route, messages, gui-titles, gui-text.
- Per-ring equipment: mobs.<type>.equipment.<ring>.<slot> (material or AIR; helmet/chestplate/leggings/boots/main-hand/off-hand). Effects: mobs.<type>.effects rows type (namespaced potion effect) and amplifier 0–10. Changes affect new mobs.
- GUI titles support {title}, {mob}, {ring}; button text supports {name}, {lore}. Dynamic gameplay templates include {seconds}, {player}, {reward}, {ring}, {elite}, {x}, {y}, {z}. Some internal diagnostics and reward display text remain fixed.
- statistics.db (WAL): seasonal/lifetime counters, reset journal; portals.yml: persisted random/permanent coordinates. Back up with server stopped.
- Season end closes/evacuates online players; reconnect evacuation occurs on login. Matching Seasons coordinator resets seasonal stats and random portals before world restoration, preserves lifetime and configs. Core audit tracks administrative actions and rare rewards. Discord logical route defaults events; open/close/rare only.

## Staging acceptance checklist (not yet certified)

- Both Paper versions start with matching dependencies; inspect logs and /vtz debug.
- World selection, boundaries, all teleport paths, flight restrictions, PvP/teammate protection, commands and aliases.
- Every mob/ability, elite roll, all factory rewards, full backpack/inventory overflow, legitimate death and keepInventory interaction.
- Logout survive, kill, timeout, restart, duplicate backpack IDs, failed persistence, staff recovery, XP and statistics; confirm no duplicated drops. Never replay ambiguous transactions blindly.
- Portal rotation on empty imported world, structure exclusions, persistence and failure recovery; benchmark chunk loads.
- Seasonal reset with escrow outstanding, restart, preserve lifetime and permanent data; do not restore worlds while unresolved escrow remains.
- Load test up to configured 250 mobs and measure MSPT/TPS, memory and database backlog.
- Approve public entry only after all tests pass. Bosses, Traveler NPC and central hub intentionally deferred.

## Build

`gradle clean test build` (Java 21, Gradle 8.10). CI compiles both Paper API endpoints and publishes prerelease asset after successful tests. Source: [config.yml](src/main/resources/config.yml), [plugin.yml](src/main/resources/plugin.yml).
