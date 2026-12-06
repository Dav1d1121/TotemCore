# TotemCore 1.24.5-unified — Nexo migration deliverables

**Not deployed. Not run on a real Paper server.** Everything below was verified with a mocked Paper server (MockBukkit) running the real Nexo 1.30 API classes, plus bytecode verification. Read §10 before production.

## 1. JAR
`dist/TotemCore-1.24.5-nexo.jar` (not committed; build with `scripts/build.sh`, sha256 in the final report). Paper 1.21.11, Java 21 (`--release 21`), no new runtime dependency (Nexo is a soft dependency, linked lazily). Built from the original 1.24.4 JAR: **1825 of 1837 original entries are byte-identical**; 12 changed, 7 added, 0 removed.

No original source was supplied, so the change is applied as: new classes compiled from `src/`, plus a bytecode patcher (`tools/Patcher.java`, ASM) that edits only the named methods. `scripts/build.sh <orig jar> <nexo jar> <out> <libs>` reproduces it.

## 2. Configuration
Fresh installs get updated defaults (`totem-skins.yml`, `mastery.yml`). Existing servers are migrated automatically (§6 of this doc). `totem-skins.yml` gained two optional keys: `legacy.identify-by-model` (default true) and `menu.background-offset` (default -8).

## 3. Changelog
* Nexo is the content provider. `TotemSkins` rewritten on the Nexo API (`NexoItems.exists/createItem/idFromItem`), through one isolated class (`NexoBridge`); no reflection, no NMS.
* Initialises after Nexo has registered items: listens to `NexoItemsLoadedEvent` (startup and every `/nexo reload`) and also checks once at server start-up.
* `repair()` no longer touches a totem when no Nexo skin is available (missing Nexo, reload window, Purity) — previously it would have stripped the appearance.
* Untagged legacy totems recognised without ItemsAdder (old item model `totemmc:<id>` / `totemmc:item/<id>`, or legacy model data 10000–10009); switch: `legacy.identify-by-model`.
* Spirit Guardian model from Nexo (`npc-model.item`; legacy `totemmaster:totem_master_npc` translated, both converter duplicates accepted).
* Menu backgrounds via Nexo glyphs + `Shift` (see §10 limits).
* Config auto-migration with timestamped backup, comment-preserving, idempotent.
* **Fix:** `totemmc.adminpanel.commands` permission declaration (plugin.yml corruption).
* **Chat:** five legacy `AsyncPlayerChatEvent` handlers (`KitEditor`, `OwnerPanel`, `StaffEssentials`, `TotemClans`, `AdminEditor`) moved to Paper's `AsyncChatEvent`; message text via `PlainTextComponentSerializer`. No `AsyncPlayerChatEvent` reference remains in TotemCore. Priorities/annotations unchanged.
* plugin.yml: `softdepend` ItemsAdder → Nexo; version 1.24.5-unified. Lore text "ItemsAdder supported" → "Nexo supported".

## 4. Removed / replaced ItemsAdder integrations
| Was | Now |
|---|---|
| `TotemSkins`: reflection on `CustomStack` | `NexoBridge` (direct API) |
| `GuardianAppearance.item()`: `CustomStack.getInstance` | `NexoContent.guardianItem` (ASM-redirected) |
| `MenuTheme.background()`: `FontImageWrapper` | `NexoContent.background` (ASM-redirected) |
| `PoweredTotems` lore text | text only |
| plugin.yml `softdepend: ItemsAdder` | `Nexo` |
| totem-skins.yml / mastery.yml namespaced ids | bare Nexo ids (auto-migrated) |
No ItemsAdder code is retained, not even as optional legacy code. Legacy items are migrated by TotemCore's own metadata and model keys, so ItemsAdder never needs to be installed.

## 5. Final item mapping (verified against the supplied Nexo config)
| totem key | Nexo id | legacy CMD |
|---|---|---|
| bloom | emerald_bloom_totem | 10000 |
| titan | titan_totem | 10001 |
| skyward | skyward_totem | 10002 |
| spirit | spirit_totem | 10003 |
| gale (Thunder) | thunder_totem | 10004 |
| fury | fury_totem | 10005 |
| shadow | shadow_totem | 10006 |
| glacier | glacier_totem | 10007 |
| tide | tide_totem | 10008 |
| ember | ember_totem | 10009 |
| purity | **none** (vanilla fallback, one log warning) | — |
Guardian: `npc-model.item: totem_master_npc` (alias `totemmaster_totem_master_npc` also tried; identical items).
**Purity** is a complete, enabled feature (power engine, powers.yml, mastery market) with no art: classified *missing resource-pack content*. Not removed, not substituted. Decision needed: supply `purity_totem` in Nexo (then it is picked up automatically on the next `/nexo reload`).

## 6. Legacy item migration
* Identity is TotemCore's own PDC (`totemmc:totem`, Spirit's byte key). It is untouched, so every tagged legacy totem keeps working immediately, even before re-skinning. Ownership, level, XP, cooldown data live in TotemCore storage / item PDC and are never rewritten.
* Appearance migration is the existing `pulse()` → `repair()` mechanism, now Nexo-backed: item model, model data and Nexo's PDC are copied from a fresh Nexo item. Name, lore, enchants, amount and all TotemCore PDC are preserved. Idempotent (no change when already equal; tested 3 consecutive passes, plus save/load).
* Covered automatically: online players' inventories, ender chests, cursor, any container a player has open. Offline players migrate at next login.
* **Not covered:** items in placed containers nobody opens, dropped items, items inside shulkers/bundles. They still work (tagged) but keep the old item model, which does not exist in the converted pack (`totemmc:item/<id>` + CMD is what Nexo uses) so they may render as missing-texture until opened/picked up and held by an online player. Procedure: let players log in for a few days, open high-value containers once, or run a Nexo-side update. A bulk offline/world rewrite tool was **not** built (no safe way to do that without the original source and a real server).
* Stale ItemsAdder data in the item's `custom_data` (the `itemsadder` compound) is not removable via the Bukkit PDC API and is left in place; it is inert.
* Untagged totems (e.g. given via `/iaget`) are recognised by old model/CMD only; I could not inspect a real ItemsAdder 4.0.18 item, so **sample one with `/data get entity @s SelectedItem` before deploying** and tell me if its `item_model` differs from `totemmc:<id>`.

## 7. GUI / glyphs
Rank glyphs/prefixes untouched. See audit §7: `totemgui` backgrounds/icons do not exist in the converted pack; supply the original ItemsAdder `totemgui` content (or its Nexo conversion) with glyph ids `<panel>_<rows>` (e.g. `main_54`; `totemgui_` prefix also tried) and models under namespace `totemgui`. Menu behaviour with missing glyphs is the normal vanilla menu, logged once.

## 8. Permissions
Modified: `totemmc.adminpanel.commands` — now valid, `default: op`, description "Admin panel commands access" (was null → load error). Removed: bogus node `totemui` (an artefact of the corruption; nothing checked it). New: none. All other 116 nodes and all 105 commands identical (tested against the original descriptor). Decision for you: previously `commands` was unregistered so ops did not get it by default; `default: op` matches its 20 siblings. If you want it strictly explicit use `default: false`.

## 9. Install
1. Back up `plugins/TotemCore/` (esp. `totem-skins.yml`, `mastery.yml`) and the database.
2. Stop Survival. Put `TotemCore-1.24.5-nexo.jar` in `plugins/` replacing 1.24.4 (keep the old jar elsewhere). Nexo 1.30 installed and loaded; ItemsAdder may stay or be removed.
3. Start. Expect log lines `Nexo totem skins: 10/11 resolved; no Nexo item for [purity]` and `Migrated totem-skins.yml…` / `Migrated mastery.yml…` once; backups `*.itemsadder-backup-<timestamp>` appear next to them.
4. Verify: `/totemmc` give/shop a totem, hold one, check the Spirit Guardian, open `/menu`.
5. Remove ItemsAdder only after step 4 on a staging copy.

## 10. Rollback
Stop server → restore the 1.24.4 jar → restore `totem-skins.yml`/`mastery.yml` from the `*.itemsadder-backup-*` files (or your backup). Database and item PDC are not altered by this release, except that re-skinned items now also carry Nexo's `nexo:id` tag, which 1.24.4 ignores; re-skinned items will show the Nexo model instead of the ItemsAdder one if ItemsAdder is re-installed (re-skinned back automatically only if ItemsAdder items exist again, which 1.24.4 does via its own repair).

## 11. Unresolved issues / limitations
1. **No real-server test.** The sandbox's policy blocked downloading/running a Paper server (it requires accepting Mojang's EULA, which is yours to do). Verified instead: MockBukkit + real Nexo 1.30 API classes + bytecode verification. Not verified: actual Nexo startup/pack generation, real rendering, real ItemsAdder-era items, Geyser/Floodgate, LuckPerms, PlaceholderAPI, SQL under load, SignedVelocity, restart persistence on disk, spawn of the guardian `ItemDisplay`.
2. `totemgui` menu assets missing (above). With `shift_font: nexo:shift` and offset -8, backgrounds stay disabled (warning logged) — set `shift_font: minecraft:default` (network-wide Nexo change: your call) or bake the offset into the texture and use `menu.background-offset: 0`.
3. Purity art missing.
4. Placed/offline/dropped legacy totems migrate lazily (§6). Untagged-totem recognition is heuristic.
5. Chat migration: signature and bytecode verified for all 5; behaviour exercised for `StaffEssentials` only.
6. Everything else (powers, mastery, economy, clans, rewards, StaffEssentials, NexoProxy, LuckPerms, TAB, Bedrock gameplay) is unchanged code and was only smoke-tested via full plugin enable.
7. Decompile/patch workflow: reproducible, but a future clean source rebuild should port `src/` and `tools/Patcher.java` into the real codebase.
8. Paper 26.x: not tested; only API calls used are stable Paper/Nexo ones.

## 12. ItemsAdder is no longer required at runtime — confirmed
Test `WithoutNexoTest` loads the whole plugin with neither Nexo nor ItemsAdder present (no missing-class errors; vanilla fallbacks) and asserts `dev.lone.itemsadder` is not on the classpath. Every plugin class links with and without Nexo on the classpath (216/216 minus the same 3 PlaceholderAPI classes that also fail in the original).

## Tests (`scripts/run-tests.sh`, `integration-test/`)
31 tests, 0 failures, 0 skipped: `WithoutNexoTest` 8, `WithNexoTest` 16, `GuardianAndMenuTest` 3, `ChatListenersTest` 3, `DescriptorTest` 1. They cover: full plugin enable; all 10 totems created/identified from real Nexo item ids; Purity fallback + single warning; legacy totem migration preserving name/lore/enchant/amount/owner/level/xp, idempotent over 3 passes and across save/load; Nexo reload window (no stripping, auto-recovery via `NexoItemsLoadedEvent`); wrong-material Nexo item; admin-configured ids; config migration (comments, unresolved entries, quoted values, other sections untouched, backup byte-exact, 3 repeat runs change nothing); guardian id translation + both duplicates + fallback; glyph backgrounds (shift direction, offset 0, wrong font, missing glyph); no legacy chat listener registered, real async chat dispatch, descriptor diff vs original. Test-only shims for MockBukkit gaps are in `integration-test/src/test/java/org/mockbukkit/**` and `TestServer`.
The tests caught two defects in my own work during development (a bad invokestatic in the chat transform; two chat handlers I had initially missed); both fixed.
