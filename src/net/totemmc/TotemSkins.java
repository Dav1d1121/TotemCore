package net.totemmc;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Totem appearance provider. Nexo is the supported content provider; nothing here requires ItemsAdder.
 * Totem identity is still TotemCore's own PDC (see PoweredTotems/TotemCore); this class only supplies the skin and,
 * as a fallback for totems that carry no TotemCore tag, recognises them by Nexo id or (legacy) item model.
 */
final class TotemSkins {
   /** Default Nexo item id per totem key (note: key "gale" is the Thunder totem). */
   static final Map<String, String> DEFAULTS = Map.ofEntries(
      Map.entry("spirit", "spirit_totem"),
      Map.entry("ember", "ember_totem"),
      Map.entry("glacier", "glacier_totem"),
      Map.entry("gale", "thunder_totem"),
      Map.entry("tide", "tide_totem"),
      Map.entry("bloom", "emerald_bloom_totem"),
      Map.entry("titan", "titan_totem"),
      Map.entry("shadow", "shadow_totem"),
      Map.entry("fury", "fury_totem"),
      Map.entry("skyward", "skyward_totem"),
      Map.entry("purity", "purity_totem")
   );
   /** custom_model_data the ItemsAdder-era items carried; only used as a last-resort identification of untagged totems. */
   private static final Map<String, Integer> LEGACY_MODEL_DATA = Map.of(
      "bloom", 10000, "titan", 10001, "skyward", 10002, "spirit", 10003, "gale", 10004,
      "fury", 10005, "shadow", 10006, "glacier", 10007, "tide", 10008, "ember", 10009
   );
   private final TotemCore core;
   private final File file;
   private YamlConfiguration config;
   private final Set<String> warned = new HashSet<>();

   TotemSkins(TotemCore core) {
      this.core = core;
      this.file = new File(core.getDataFolder(), "totem-skins.yml");
      if (!this.file.exists()) {
         core.saveResource("totem-skins.yml", false);
      }

      this.config = YamlConfiguration.loadConfiguration(this.file);
      NexoContent.menuOffset(this.config.getInt("menu.background-offset", -8));
      if (Bukkit.getPluginManager().getPlugin("Nexo") != null) {
         try {
            Bukkit.getPluginManager().registerEvents(new NexoHook(() -> Bukkit.getScheduler().runTask(core, this::contentLoaded)), core);
         } catch (LinkageError e) {
            core.getLogger().warning("Nexo found but its API is not compatible; totems use vanilla appearance: " + e);
         }
         // Nexo may already have finished loading before we were enabled; check once the server is up.
         Bukkit.getScheduler().runTask(core, this::contentLoaded);
      } else {
         core.getLogger().info("Nexo not installed: totems use the vanilla appearance.");
      }
   }

   /** Called on startup and after every Nexo item (re)load. Idempotent. */
   void contentLoaded() {
      if (!this.nexo() || !this.anyAvailable()) {
         return;
      }

      this.warned.clear();
      this.migrateConfig();
      NexoContent.migrateMastery(this.core);
      List<String> missing = new ArrayList<>();
      for (String key : DEFAULTS.keySet()) {
         if (!this.available(key)) {
            missing.add(key);
         }
      }

      this.core.getLogger().info("Nexo totem skins: " + (DEFAULTS.size() - missing.size()) + "/" + DEFAULTS.size() + " resolved"
         + (missing.isEmpty() ? "" : "; no Nexo item for " + missing + " (vanilla appearance until the item exists)"));
   }

   private void migrateConfig() {
      try {
         ConfigMigrator.Result r = ConfigMigrator.migrate(
            this.file, "items", null,
            v -> this.firstExisting(NexoIds.expand(v)),
            NexoIds::legacyNamespaced,
            line -> line.startsWith("# ItemsAdder registry IDs") ? "# Nexo item ids (bare ids, no namespace), not resource-pack model paths. Restart or /nexo reload after edits." : line
         );
         if (r.modified()) {
            this.config = YamlConfiguration.loadConfiguration(this.file);
            this.core.getLogger().info("Migrated totem-skins.yml to Nexo ids (backup: " + r.backup().getName() + "): " + r.changed());
         }

         if (!r.unresolved().isEmpty()) {
            this.core.getLogger().warning("totem-skins.yml entries with no matching Nexo item (left unchanged): " + r.unresolved());
         }
      } catch (IOException | RuntimeException e) {
         this.core.getLogger().warning("Could not migrate totem-skins.yml (runtime id translation still applies): " + e);
      }
   }

   private String firstExisting(List<String> ids) {
      for (String id : ids) {
         try {
            if (NexoBridge.exists(id)) {
               return id;
            }
         } catch (LinkageError e) {
            return null;
         }
      }

      return null;
   }

   private boolean nexo() {
      return NexoBridge.present();
   }

   private boolean anyAvailable() {
      try {
         for (String key : DEFAULTS.keySet()) {
            if (this.available(key)) {
               return true;
            }
         }
      } catch (LinkageError e) {
         return false;
      }

      return false;
   }

   /** Candidate Nexo ids for a totem key, in preference order: admin config, built-in default, bare key. */
   private List<String> candidates(String key) {
      LinkedHashSet<String> out = new LinkedHashSet<>();
      String configured = this.config.getString("items." + key);
      if (configured != null && !configured.isBlank()) {
         out.addAll(NexoIds.expand(configured));
      }

      String def = DEFAULTS.get(key);
      if (def != null) {
         out.add(def);
      }

      out.add(key);
      return List.copyOf(out);
   }

   /** The Nexo id this totem key currently resolves to, or null when Nexo has no such item. */
   String resolve(String key) {
      if (!this.nexo()) {
         return null;
      }

      try {
         for (String id : this.candidates(key)) {
            if (NexoBridge.exists(id)) {
               return id;
            }
         }
      } catch (LinkageError e) {
         this.warn("api", "Nexo API unavailable: " + e.getClass().getSimpleName());
      }

      return null;
   }

   boolean available(String key) {
      return this.resolve(key) != null;
   }

   String identify(ItemStack item) {
      if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) {
         return null;
      }

      if (this.nexo()) {
         try {
            String id = NexoBridge.idOf(item);
            if (id != null) {
               for (String key : DEFAULTS.keySet()) {
                  if (this.candidates(key).contains(id)) {
                     return key;
                  }
               }
            }
         } catch (LinkageError e) {
            this.warn("api", "Nexo API unavailable: " + e.getClass().getSimpleName());
         }
      }

      return this.config.getBoolean("legacy.identify-by-model", true) ? this.legacy(item) : null;
   }

   /** Recognises untagged ItemsAdder-era totems without needing ItemsAdder: by resource-pack item model, then by legacy model data. */
   private String legacy(ItemStack item) {
      if (!item.hasItemMeta()) {
         return null;
      }

      ItemMeta meta = item.getItemMeta();
      NamespacedKey model = meta.hasItemModel() ? meta.getItemModel() : null;
      if (model != null) {
         for (Map.Entry<String, String> e : DEFAULTS.entrySet()) {
            String path = model.getKey();
            if ("totemmc".equals(model.getNamespace()) && (path.equals(e.getValue()) || path.equals("item/" + e.getValue()))) {
               return e.getKey();
            }
         }
      }

      if (meta.hasCustomModelDataComponent()) {
         List<Float> floats = meta.getCustomModelDataComponent().getFloats();
         if (floats.size() == 1) {
            for (Map.Entry<String, Integer> e : LEGACY_MODEL_DATA.entrySet()) {
               if (floats.get(0) == (float)e.getValue().intValue()) {
                  return e.getKey();
               }
            }
         }
      }

      return null;
   }

   ItemStack create(String key) {
      if (!this.nexo()) {
         return new ItemStack(Material.TOTEM_OF_UNDYING);
      }

      try {
         for (String id : this.candidates(key)) {
            ItemStack stack = NexoBridge.create(id);
            if (stack != null) {
               if (stack.getType() == Material.TOTEM_OF_UNDYING) {
                  this.warned.remove(key);
                  return stack;
               }

               this.warn(key + ":type", "Nexo item '" + id + "' is " + stack.getType() + ", not TOTEM_OF_UNDYING; ignoring it.");
            }
         }

         this.warn(key, "No Nexo item for totem '" + key + "'. Expected one of " + this.candidates(key) + "; using vanilla until available.");
      } catch (LinkageError e) {
         this.warn("api", "Nexo API unavailable: " + e.getClass().getSimpleName());
      }

      return new ItemStack(Material.TOTEM_OF_UNDYING);
   }

   private void warn(String key, String message) {
      if (this.warned.add(key)) {
         this.core.getLogger().warning(message);
      }
   }

   /**
    * Re-skins an existing totem from a freshly created Nexo item (model, model data and item PDC). Name, lore,
    * enchantments, amount and TotemCore's own tags are untouched. Does nothing when no Nexo skin is available, so a
    * missing/reloading Nexo or a not-yet-made skin (Purity) never strips an existing appearance.
    */
   ItemStack repair(ItemStack item, String key) {
      if (!this.available(key)) {
         return item;
      }

      ItemStack fresh = this.create(key);
      ItemMeta from = fresh.getItemMeta();
      ItemMeta to = item.getItemMeta();
      to.setItemModel(from.getItemModel());
      to.setCustomModelDataComponent(from.hasCustomModelDataComponent() ? from.getCustomModelDataComponent() : null);
      from.getPersistentDataContainer().copyTo(to.getPersistentDataContainer(), true);
      ItemStack out = item.clone();
      out.setItemMeta(to);
      return out;
   }
}
