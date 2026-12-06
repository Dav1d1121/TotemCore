package net.totemmc;

import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.configs.Settings;
import com.nexomc.nexo.glyphs.Glyph;
import com.nexomc.nexo.glyphs.Shift;
import com.nexomc.nexo.NexoPlugin;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

/**
 * The only class that touches the Nexo API directly (no reflection). It is linked lazily: callers must check
 * {@link #present()} first and treat any {@link LinkageError} as "Nexo unavailable", so TotemCore keeps working
 * (with vanilla fallbacks) when Nexo is missing, disabled or an incompatible version.
 */
final class NexoBridge {
   private NexoBridge() {
   }

   /** True when the Nexo plugin is installed and enabled. Safe without Nexo on the classpath. */
   static boolean present() {
      return Bukkit.getPluginManager().isPluginEnabled("Nexo");
   }

   static boolean exists(String id) {
      return id != null && NexoItems.exists(id);
   }

   /** A fresh copy of the Nexo item, or null if the id is unknown. */
   static ItemStack create(String id) {
      if (!exists(id)) {
         return null;
      }
      ItemStack stack = NexoItems.createItem(id);
      return stack == null ? null : stack.clone();
   }

   /** Nexo item id of the stack, or null if it is not a Nexo item. */
   static String idOf(ItemStack stack) {
      return stack == null || stack.getType().isAir() ? null : NexoItems.idFromItem(stack);
   }

   /** Result of looking up a menu-background glyph. {@code text} is null when it cannot be used; {@code problem} says why. */
   record Background(String text, String problem) {
   }

   /**
    * Menu-background title text: a shift of {@code offset} pixels (ItemsAdder's setOffset direction) followed by the glyph.
    * Inventory titles can only be set as legacy strings (no font), so this is only possible when the glyph AND Nexo's
    * shift characters live in {@code minecraft:default}. Returns null when the glyph does not exist.
    */
   static Background glyph(String glyphId, int offset) {
      Glyph glyph = NexoPlugin.instance().fontManager().glyphFromID(glyphId);
      if (glyph == null) {
         return null;
      }

      Key def = Key.key("minecraft:default");
      if (!def.equals(glyph.getFont())) {
         return new Background(null, "glyph '" + glyphId + "' uses font " + glyph.getFont() + "; inventory titles need font: minecraft:default");
      }

      StringBuilder text = new StringBuilder();
      if (offset != 0) {
         if (!def.equals(Settings.SHIFT_FONT.toKey())) {
            return new Background(null, "Nexo shift_font is " + Settings.SHIFT_FONT.toKey() + "; menu backgrounds need shift_font: minecraft:default (or bake the offset into the glyph texture)");
         }

         text.append(Shift.INSTANCE.of(offset));
      }

      for (String row : glyph.getUnicodes()) {
         text.append(row);
      }

      return new Background(text.toString(), null);
   }
}
