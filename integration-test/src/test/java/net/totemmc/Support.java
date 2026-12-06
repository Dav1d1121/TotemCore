package net.totemmc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

final class Support {
   static final NamespacedKey TOTEM = new NamespacedKey("totemmc", "totem");
   static final NamespacedKey NEXO_ID = new NamespacedKey("nexo", "id");
   /** totem key -> expected Nexo id (from the supplied converted Nexo config). */
   static final java.util.Map<String, String> EXPECTED = java.util.Map.of(
      "bloom", "emerald_bloom_totem", "titan", "titan_totem", "skyward", "skyward_totem", "spirit", "spirit_totem",
      "gale", "thunder_totem", "fury", "fury_totem", "shadow", "shadow_totem", "glacier", "glacier_totem",
      "tide", "tide_totem", "ember", "ember_totem");

   static final class Log extends Handler {
      final List<String> lines = new ArrayList<>();

      @Override public void publish(LogRecord r) { lines.add(r.getLevel() + ": " + r.getMessage()); }
      @Override public void flush() { }
      @Override public void close() { }
      boolean has(String part) { return lines.stream().anyMatch(l -> l.contains(part)); }
      long count(String part) { return lines.stream().filter(l -> l.contains(part)).count(); }
   }

   static ServerMock server() {
      return MockBukkit.mock(new TestServer());
   }

   static Log capture(TotemCore core) {
      Log l = new Log();
      core.getLogger().addHandler(l);
      return l;
   }

   /** What an ItemsAdder-era player-owned powered totem looks like after PoweredTotems.create(): tagged, named, lored, enchanted, with progression-style PDC. */
   static ItemStack legacyTotem(String key, int amount) {
      ItemStack s = new ItemStack(Material.TOTEM_OF_UNDYING, amount);
      ItemMeta m = s.getItemMeta();
      m.setDisplayName("§aLegacy " + key + " Totem");
      m.setLore(List.of("§7lore line", "§8Cooldown: 90s"));
      m.addEnchant(Enchantment.UNBREAKING, 3, true);
      m.getPersistentDataContainer().set(TOTEM, PersistentDataType.STRING, key);
      m.getPersistentDataContainer().set(new NamespacedKey("totemmc", "owner"), PersistentDataType.STRING, UUID.nameUUIDFromBytes(key.getBytes()).toString());
      m.getPersistentDataContainer().set(new NamespacedKey("totemmc", "level"), PersistentDataType.INTEGER, 7);
      m.getPersistentDataContainer().set(new NamespacedKey("totemmc", "xp"), PersistentDataType.LONG, 12345L);
      s.setItemMeta(m);
      return s;
   }
}
