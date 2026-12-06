package net.totemmc;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Translates ItemsAdder-style identifiers (namespace:id) into candidate Nexo item ids. Pure logic, no Bukkit/Nexo. */
final class NexoIds {
   private NexoIds() {
   }

   /**
    * Nexo ids are bare. The ItemsAdder converter drops the namespace, or prefixes it ("namespace_id") only when the
    * same id exists in several namespaces. Candidates are returned in preference order.
    */
   static List<String> expand(String configured) {
      Set<String> out = new LinkedHashSet<>();
      if (configured != null) {
         String raw = configured.trim().toLowerCase(Locale.ROOT);
         if (!raw.isEmpty()) {
            int colon = raw.indexOf(':');
            if (colon < 0) {
               out.add(raw);
            } else {
               String ns = raw.substring(0, colon);
               String id = raw.substring(colon + 1);
               if (!id.isEmpty()) {
                  out.add(id);
                  out.add(ns + "_" + id);
               }
            }
         }
      }
      return List.copyOf(out);
   }

   static boolean legacyNamespaced(String value) {
      return value != null && value.indexOf(':') > 0;
   }
}
