# TotemCore 1.24.4-unified — ItemsAdder → Nexo audit (phase 1)

Status: **audit complete; Nexo migration implemented and tested against a mocked server + the real Nexo 1.30 API classes. NOT yet run on a real Paper server.** See `DELIVERABLES.md` for everything else.

> Correction to the first revision of this audit: its ItemsAdder grep only searched `net/` and the bundled configs and missed `com/totemmc/**`, `com/totemsmp/**`, `com/velociiity/**`. The sweep was repeated over the whole JAR (excluding SQL drivers): ItemsAdder references exist **only** in the four classes and three config files listed below. The same blind spot hid two extra legacy chat handlers (`TotemClans.chatInput`, `AdminEditor.onChat`), now migrated too (5 classes in total).

## 0. Source situation
Only the compiled JAR was supplied (no `.java`). Plan: decompile (Vineflower) only the affected classes, change them,
recompile against the original JAR, and patch those classes back in. All other classes stay byte-identical.
Decompiled copies are working material only; the original source remains the authority.

## 1. ItemsAdder surface (complete — grep over all 156 classes + all bundled yml/properties)
| Where | What | Notes |
|---|---|---|
| `TotemSkins` | reflection on `CustomStack.byItemStack/getInstance/getNamespacedID/getItemStack`; `isPluginEnabled("ItemsAdder")` | candidates tried: `items.<id>` from totem-skins.yml, `totemmc:<default>`, `totemmc:<id>` |
| `GuardianAppearance` | reflection on `CustomStack.getInstance(npc-model.item)` → ItemDisplay | falls back to vanilla armor-stand look when null |
| `MenuTheme.background()` | reflection on `FontImageWrapper("totemgui:<panel>_<rows>")`, `setOffset(-8)`, `getString()` | Title = `"§f" + glyph`. Only used when `hasResourcePack()` |
| `PoweredTotems` | lore text "Custom skins: ItemsAdder supported" only | cosmetic; no API use |
| `plugin.yml` | `softdepend: ItemsAdder` | |
| `totem-skins.yml`, `mastery.yml` | `totemmc:*_totem` IDs, `totemmaster:totem_master_npc` | |
No ItemsAdder commands, placeholders, listeners, events or NBT keys are referenced by TotemCore.

Not ItemsAdder API but pack-dependent: `MenuTheme` sets `item_model = totemgui:<icon>` on menu items — a resource-pack
namespace. Works only if the converted Nexo pack still ships the `totemgui` namespace models (needs verification).

## 2. Totem identity & legacy migration (key finding)
* Identity is **TotemCore's own PDC** `totemmc:totem` (STRING) for powered totems, `spirit` BYTE key for the Spirit totem.
  `PoweredTotems.identify()` reads PDC first; ItemsAdder is only a fallback for totems *without* the tag.
  ⇒ PDC-tagged legacy totems keep working with ItemsAdder removed. Ownership/level/XP live in the SQL/data.yml, not on the item.
* `TotemCore.pulse()` already calls `TotemSkins.repair()` on each online player's inventory, ender chest, open top
  inventory and cursor. `repair()` copies `item_model`, custom-model-data component and PDC from a freshly created skin
  item onto the existing stack; name, lore, enchants, amount and TotemCore PDC are untouched, and it is a no-op if already
  equal ⇒ **idempotent, non-destructive appearance migration happens automatically once `create()` returns Nexo items.**
* Gaps to handle: (a) untagged legacy totems that relied on ItemsAdder `byItemStack` (needs a provider-free fallback, e.g. match
  `item_model` `totemmc:<id>`); (b) stale ItemsAdder PDC/NBT left on migrated items (`repair` overwrites but never removes);
  (c) items in placed containers, offline players' data, shulkers and dropped items are only reached lazily
  (container when opened by a player, offline players on next login). Needs documented procedure.
* `repair()` copies *all* PDC from the fresh item with overwrite=true: with Nexo this stamps `nexo:id`, which is the desired result.

## 3. Totem ID mapping (code defaults → Nexo)
Config key → Nexo ID: spirit→spirit_totem, ember→ember_totem, glacier→glacier_totem, **gale→thunder_totem**,
tide→tide_totem, bloom→emerald_bloom_totem, titan→titan_totem, shadow→shadow_totem, fury→fury_totem,
skyward→skyward_totem, **purity→purity_totem (does not exist in converted content)**.
Namespaces (`totemmc:`) disappear in Nexo; all IDs are bare.

### Purity
Not obsolete: it is a fully implemented totem (`PoweredTotems.Totem.PURITY`, power-engine case, `powers.yml` enabled,
`mastery.yml` market price 80 shards). Today it silently falls back to a plain vanilla Totem of Undying (one log warning).
Classification: **missing resource-pack content** (unfinished art). Not substituted or removed; needs your decision.

## 4. Spirit Guardian
Config `mastery.yml: npc-model.item: totemmaster:totem_master_npc`. In Nexo this must become a bare ID, and which of
`totem_master_npc` / `totemmaster_totem_master_npc` is the *real* NPC model depends on which duplicate the converter kept
— needs the converted Nexo item file. The ItemDisplay is non-persistent (`setPersistent(false)`) and re-created on refresh,
so restart persistence is not item-provider dependent.

## 5. Permission error (FIXED)
`plugin.yml` had a stray copy of the `/totemui` command block pasted *inside* `permissions`, right after
`totemmc.adminpanel.commands:`, leaving that node with null data (your "Data cannot be null") and creating a bogus
permission node named `totemui`. Fix: `totemmc.adminpanel.commands` now has `default: op` + its description, matching its 20
sibling `totemmc.adminpanel.*` nodes (the displaced lines were evidently its own). Verified with Bukkit's real
`PluginDescriptionFile`: original fails in `Permission.loadPermissions`; fixed loads (117 permissions).
Effects to be aware of:
1. `totemmc.adminpanel.commands` is now registered with `default: op` — previously unregistered (so ops did **not** get it
   unless granted). This is the declared intent but is a small widening for OPs; use `default: false` if you want it strictly
   explicit. LuckPerms grants are unaffected either way.
2. The bogus `totemui` permission node (default op) no longer exists. Nothing in the code checks it; the `/totemui` command
   has no permission requirement. Only a LuckPerms entry literally named `totemui` would be affected (none expected).

## 6. Chat listeners
`AsyncPlayerChatEvent` (legacy) in `KitEditor`, `OwnerPanel`, `StaffEssentials`; the rest already use `AsyncChatEvent`.
All three only intercept a message when that player has a pending prompt (cancel + hand off to main thread), so migrating to
`AsyncChatEvent` (+ `PlainTextComponentSerializer`) is mechanical and low risk, but touches large classes — planned as a
separate, tested step.

## 7. Newly confirmed from the supplied Nexo config
* Totem ids/CMD match the task table exactly (`emerald_bloom_totem`=10000 … `ember_totem`=10009). `purity_totem` does not exist.
* `totem_master_npc` and `totemmaster_totem_master_npc` are identical PAPER items (model `totemmaster:npc/totem_master`); either works. The *furniture* `totem_master` (namespace `totemmc_npc`, the one with the unsupported `fixed_rotation`) is **not** referenced by TotemCore, which uses a plain `ItemDisplay`.
* **There is no `totemgui` namespace anywhere in the converted Nexo items, glyphs or pack.** The menu backgrounds (`totemgui:<panel>_<rows>` glyphs) and menu icon models (`item_model totemgui:<icon>`) were never converted. Menus therefore render with their normal vanilla titles/icons (same graceful fallback as when ItemsAdder is absent) until those assets are supplied.
* Your Nexo `settings.yml` has `shift_font: nexo:shift`. Inventory titles cannot carry a font, so the old `-8` offset only works with `shift_font: minecraft:default`, or with the offset baked into the glyph texture and `menu.background-offset: 0`.
