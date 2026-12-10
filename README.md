# ValkyriaTwilight

Development foundation for Valkyria Twilight Zone. **Not ready for deployment.** Entry is deliberately disabled. CI builds test artifacts only; no production release yet.

Paper 1.21.11–26.3, native Java plugin, no resource pack or MythicMobs. Supply a dedicated world separately. Circular radii default to 100/300/550/900/1300 blocks; rings 1–2 PvE, 3–4 PvPvE. All are configurable.

Implemented: configuration defaults for geometry, spawn density, eight mob definitions, abilities and difficulty; pure ring classification with unit tests; build workflow; status command.

Outstanding: protection and combat integration, entry/extraction, portal persistence, mob engine, abilities, loot and backpack API, statistics, admin GUIs, season/Discord hooks, live tests. Bosses and Traveler deferred.

Loot contract: one guaranteed reward per normal kill, two elite rolls; killing blow owns reward. Worn Backpack-enchanted chestplate routes backpack first, then inventory, then public ground overflow. Without active enchantment, inventory then public ground overflow. No discarded rewards. Death drops entire inventory and backpack contents. No ownership protection on ground drops.

Baseline world protection listeners added (building, buckets, fishing, flight/gliding, chorus fruit, ender chest, natural spawning, terrain damage, ring targeting and PvP boundaries). Teleports remain blocked while entry is closed. Combat-tag/faction checks, exhaustive command and damage-source protection, death and evacuation remain outstanding. Do not deploy on a live world.

Added independent validated starter vanilla loot tables and main-thread reward delivery with immediate public overflow. Backpack adapter and live death-event wiring are not implemented yet; custom signed rewards must come from their owning plugins.

Native mob engine added behind development.mob-testing (false by default). Tracks spawned mobs, scales stats, selects ring-eligible types, applies caps, checks surface locations, suppresses vanilla rewards, delivers configured loot and XP for direct killing blows. Backpack adapter is currently inventory-only. Ability execution, exact local cap enforcement across overlapping players, strict spawn-distance enforcement for every pack member, equipment, restart cleanup, and runtime verification remain outstanding. Do not enable on production.

Mob abilities and scaled equipment added in development mode. Eight ability implementations, elite potency/cooldown, priest exclusions and heal lockout, rage, sorcerer warning, and shared local cap checks are present. Ability timing/telegraphs, assassin dash and strike, projectile damage and vanilla AI interference need live testing; custom mob potion loadouts and restart cleanup remain outstanding. No production release.

Development travel and portal services added: CombatTag service lookup, combat-boundary restrictions, authorized teleport path, entry warmup/cooldown, sanctuary extraction, persisted portal locations and timed rotation with safe surface checks. Staff-only test entry requires development.travel-testing: true and configured entry/exit. Random rotation currently samples loaded chunks only; structure exclusion, holograms, full world coverage, death respawn and complete integration tests remain outstanding. No production deployment.

Twilight now calls the existing ValkyriaBackpacks service depositWorn method when present. The updated Backpack plugin is required for automatic collection; older versions fall back to inventory then public ground overflow. Unexpected uncertain persistence errors are logged rather than blindly retrying a reward. Backpack death handling and live verification remain outstanding.

Death policy, Backpack drain integration, Factions membership protection, sanctuary damage protection, command allowlist, continuous flight restrictions, ring announcements/actionbar, mob clearing and online evacuation added. Respawn uses configured outside exit (fallback first non-Twilight world); actual Core spawn hook, exact combat logout integration, command alias checks and offline evacuation still need verification. Development-only access remains gated.

SQLite statistics use a dedicated single writer, WAL and transactional seasonal/lifetime counter increments. Added /twilight stats [lifetime], /twilight top [metric] [lifetime], and /twilight info. Records mob/ring/elite kills, player kills, deaths, extractions and time. Rare rewards await signed reward integration. Seasonal reset storage operation exists but is not yet connected to Seasons. Paper loads the JDBC runtime library; server dependency resolution and live integration are untested.

Native inventory menus: /twilight loot (read-only), /vtz loot (eight tables, paginated entries, add held item with metadata, edit weights and quantities, enable/disable, shift-confirm delete), /vtz mobs (numeric and boolean stats), /vtz portals (list, rotate, add/remove permanent locations), /vtz debug. Loot edits rebuild live tables and remove tracked mobs to avoid stale reward tables. Mob changes apply to future mobs; existing abilities read live config. GUI changes require live testing; equipment editing, full reload, signed-reward validation and production opening remain outstanding.

Added closed-zone validated reload, ring radius editor /vtz rings, /vtz setcenter, portal holograms and evacuation on reconnect. Geometry changes invalidate random portals and remove out-of-ring permanent portals. World name changes require restart. /vtz enable deliberately refuses public opening until required integrations/tests pass. Reconnect evacuation is deferred until login rather than rewriting offline player data; unloaded-chunk random rotation remains outstanding.

Native spawner and crate-key reward factories are supported via verified service interfaces. Configure `factory: spawner` with entity `id` and `spawner-stack`, or `factory: crate-key` with a real key ID; do not enable invalid IDs. Factory rewards currently create templates during config validation; unique-per-item issuance semantics still need integration testing. `rare: true` enables server announcement, logging, seasonal/lifetime rare counter and Discord publication through the configured logical `events` route. GUI supports toggling rarity. Discord close notifications implemented; opening remains gated. Items/Enchants/Withdraw/Boosters do not yet have verified compatible item factories in Twilight. Seasons event timing and Core spawn still outstanding.
