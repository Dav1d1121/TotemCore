package net.totemmc;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/** Nexo-backed content for the Spirit Guardian model and menu backgrounds. Entry points are called from patched classes. */
public final class NexoContent {
   static final String DEFAULT_NPC = "totem_master_npc";
   /** The converter produced two identical items for the ItemsAdder id totemmaster:totem_master_npc. */
   private static final List<String> NPC_ALIASES = List.of("totem_master_npc", "totemmaster_totem_master_npc");
   private static volatile int menuOffset = -8;
   private static final Set<String> warned = new HashSet<>();

   private NexoContent() {
   }

   /** Pixel shift applied before menu background glyphs (ItemsAdder used -8; 0 = offset baked into the texture). */
   static void menuOffset(int offset) {
      menuOffset = Math.max(-512, Math.min(512, offset));
   }

   /** Guardian model item, or null to fall back to the vanilla armour-stand look. Never throws. */
   public static ItemStack guardianItem(TotemCore core, YamlConfiguration settings) {
      if (!settings.getBoolean("npc-model.enabled", true) || !NexoBridge.present()) {
         return null;
      }

      try {
         LinkedHashSet<String> ids = new LinkedHashSet<>(NexoIds.expand(settings.getString("npc-model.item", DEFAULT_NPC)));
         ids.addAll(NPC_ALIASES);
         for (String id : ids) {
            ItemStack stack = NexoBridge.create(id);
            if (stack != null) {
               warned.remove("npc");
               return stack;
            }
         }

         warnOnce(core, "npc", "Guardian model: no Nexo item among " + ids + "; using the vanilla appearance until it exists.");
      } catch (LinkageError | RuntimeException e) {
         warnOnce(core, "npc-api", "Guardian model unavailable; using vanilla appearance: " + e.getClass().getSimpleName());
      }

      return null;
   }

   /** Menu background title text for "<panel>_<rows>", or null (menu then keeps its normal title). Never throws. */
   public static String background(String name) {
      if (!NexoBridge.present()) {
         return null;
      }

      try {
         for (String id : List.of("totemgui_" + name, name)) {
            NexoBridge.Background bg = NexoBridge.glyph(id, menuOffset);
            if (bg != null) {
               if (bg.text() == null && warned.add("glyph:" + id)) {
                  java.util.logging.Logger.getLogger("TotemCore").warning("Menu background unavailable: " + bg.problem());
               }

               return bg.text();
            }
         }
      } catch (LinkageError | RuntimeException e) {
         return null;
      }

      return null;
   }

   /** Rewrites mastery.yml npc-model.item to a Nexo id once Nexo has loaded (backup first, comments preserved). */
   static void migrateMastery(TotemCore core) {
      if (!NexoBridge.present()) {
         return;
      }

      try {
         File file = new File(core.getDataFolder(), "mastery.yml");
         ConfigMigrator.Result r = ConfigMigrator.migrate(
            file, "npc-model", Set.of("item"),
            v -> {
               for (String id : NexoIds.expand(v)) {
                  if (NexoBridge.exists(id)) {
                     return id;
                  }
               }

               return null;
            },
            NexoIds::legacyNamespaced,
            line -> line.startsWith("# Stationary ItemsAdder model") ? "# Stationary Nexo model (Nexo item id). Missing pack/plugin retains the vanilla NPC." : line
         );
         if (r.modified()) {
            core.getLogger().info("Migrated mastery.yml npc-model.item to Nexo (backup: " + r.backup().getName() + "): " + r.changed());
         }

         if (!r.unresolved().isEmpty()) {
            core.getLogger().warning("mastery.yml entries with no matching Nexo item (left unchanged, aliases still tried): " + r.unresolved());
         }
      } catch (IOException | LinkageError | RuntimeException e) {
         core.getLogger().warning("Could not migrate mastery.yml: " + e);
      }
   }

   private static void warnOnce(TotemCore core, String key, String message) {
      if (warned.add(key)) {
         core.getLogger().warning(message);
      }
   }
}
