package net.totemmc;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

/** Neither Nexo nor ItemsAdder installed: TotemCore must start and legacy totems must keep working. */
class WithoutNexoTest {
   TotemCore core;

   @BeforeEach void up() { Support.server(); core = MockBukkit.load(TotemCore.class); }
   @AfterEach void down() { MockBukkit.unmock(); }

   @Test void startsWithoutAnyContentProvider() {
      assertTrue(core.isEnabled());
      assertNull(org.bukkit.Bukkit.getPluginManager().getPlugin("Nexo"));
      assertNull(org.bukkit.Bukkit.getPluginManager().getPlugin("ItemsAdder"));
   }

   @Test void everyTotemCanStillBeCreatedAsVanillaTotem() {
      for (String k : new String[]{"spirit", "ember", "glacier", "gale", "tide", "bloom", "titan", "shadow", "fury", "skyward", "purity"}) {
         ItemStack s = core.masteryTotem(k);
         assertEquals(Material.TOTEM_OF_UNDYING, s.getType(), k);
         assertEquals(k.equals("spirit") ? null : k, s.getItemMeta().getPersistentDataContainer().get(Support.TOTEM, org.bukkit.persistence.PersistentDataType.STRING), k);
      }
   }

   @Test void taggedLegacyTotemsAreStillIdentifiedByTheirOwnMetadata() {
      for (String k : Support.EXPECTED.keySet()) {
         if (!k.equals("spirit")) assertEquals(k, core.totemType(Support.legacyTotem(k, 1)), k);
      }
   }

   @Test void repairIsANoOpWhenThereIsNoProvider_soExistingAppearanceIsNeverStripped() {
      ItemStack s = Support.legacyTotem("ember", 2);
      ItemMeta m = s.getItemMeta();
      m.setItemModel(new NamespacedKey("totemmc", "ember_totem"));
      s.setItemMeta(m);
      ItemStack out = core.skins().repair(s, "ember");
      assertEquals(s, out);
      assertEquals(new NamespacedKey("totemmc", "ember_totem"), out.getItemMeta().getItemModel());
   }

   @Test void untaggedLegacyTotemRecognisedByOldModelWithoutItemsAdder() {
      ItemStack s = new ItemStack(Material.TOTEM_OF_UNDYING);
      ItemMeta m = s.getItemMeta();
      m.setItemModel(new NamespacedKey("totemmc", "item/thunder_totem"));
      s.setItemMeta(m);
      assertEquals("gale", core.skins().identify(s));

      ItemStack byCmd = new ItemStack(Material.TOTEM_OF_UNDYING);
      ItemMeta m2 = byCmd.getItemMeta();
      var cmd = m2.getCustomModelDataComponent();
      cmd.setFloats(java.util.List.of(10009f));
      m2.setCustomModelDataComponent(cmd);
      byCmd.setItemMeta(m2);
      assertEquals("ember", core.skins().identify(byCmd));
   }

   @Test void plainOrUnrelatedTotemsAreNotIdentified() {
      assertNull(core.skins().identify(new ItemStack(Material.TOTEM_OF_UNDYING)));
      assertNull(core.skins().identify(new ItemStack(Material.DIAMOND)));
      assertNull(core.skins().identify(null));
      ItemStack other = new ItemStack(Material.TOTEM_OF_UNDYING);
      ItemMeta m = other.getItemMeta();
      m.setItemModel(new NamespacedKey("someoneelse", "thunder_totem"));
      other.setItemMeta(m);
      assertNull(core.skins().identify(other));
   }

   @Test void guardianAndMenuFallBackGracefully() {
      var settings = new org.bukkit.configuration.file.YamlConfiguration();
      assertNull(NexoContent.guardianItem(core, settings));
      assertNull(NexoContent.background("main_54"));
   }

   @Test void noNexoOrItemsAdderClassesRequiredAtRuntime() throws Exception {
      // every plugin class referencing a provider must be linkable here; guardians/menus above already executed their paths.
      for (String c : new String[]{"net.totemmc.TotemSkins", "net.totemmc.NexoContent", "net.totemmc.MenuTheme", "net.totemmc.GuardianAppearance", "net.totemmc.NexoBridge", "net.totemmc.NexoHook"}) {
         assertNotNull(Class.forName(c));
      }
      assertThrows(ClassNotFoundException.class, () -> Class.forName("dev.lone.itemsadder.api.CustomStack"));
   }
}
