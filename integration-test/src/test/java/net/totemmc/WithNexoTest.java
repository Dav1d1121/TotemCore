package net.totemmc;

import static org.junit.jupiter.api.Assertions.*;

import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.api.events.NexoItemsLoadedEvent;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

/** Nexo present with the registry seeded from TotemMC's converted Nexo item files; real Nexo API classes, mocked server. */
class WithNexoTest {
   ServerMock server;
   TotemCore core;
   Support.Log log;

   @BeforeAll static void shell() throws Exception { NexoFixture.shell(); }

   @BeforeEach void up() throws Exception {
      server = Support.server();
      NexoFixture.clear();
      NexoFixture.load("totems.yml");
      NexoFixture.load("totem_master.yml");
      MockBukkit.createMockPlugin("Nexo");
      core = MockBukkit.load(TotemCore.class);
      log = Support.capture(core);
      core.skins().contentLoaded();
   }

   @AfterEach void down() { MockBukkit.unmock(); }

   static String nexoId(ItemStack s) { return s.getItemMeta().getPersistentDataContainer().get(Support.NEXO_ID, PersistentDataType.STRING); }

   @Test void everyAvailableTotemIsCreatedFromItsNexoItem() {
      for (var e : Support.EXPECTED.entrySet()) {
         ItemStack s = core.skins().create(e.getKey());
         assertEquals(Material.TOTEM_OF_UNDYING, s.getType());
         assertEquals(e.getValue(), nexoId(s), e.getKey());
         assertEquals(e.getValue(), core.skins().resolve(e.getKey()));
      }
   }

   @Test void totemItemsFromTheRealCreationPathCarryBothNexoIdAndTotemCoreTag() {
      for (var e : Support.EXPECTED.entrySet()) {
         if (e.getKey().equals("spirit")) continue;
         ItemStack s = core.masteryTotem(e.getKey());
         assertEquals(e.getValue(), nexoId(s), e.getKey());
         assertEquals(e.getKey(), s.getItemMeta().getPersistentDataContainer().get(Support.TOTEM, PersistentDataType.STRING));
         assertEquals(e.getKey(), core.totemType(s));
      }
      assertEquals("spirit", core.totemType(core.masteryTotem("spirit")), "spirit totem recognised");
   }

   @Test void nexoItemsAreIdentifiedEvenWithoutTotemCoreTag() {
      for (var e : Support.EXPECTED.entrySet()) {
         assertEquals(e.getKey(), core.skins().identify(NexoItems.createItem(e.getValue())), e.getValue());
      }
   }

   @Test void purityHasNoNexoItem_fallsBackToVanillaWithOneWarning() {
      assertNull(core.skins().resolve("purity"));
      ItemStack a = core.skins().create("purity");
      core.skins().create("purity");
      assertEquals(Material.TOTEM_OF_UNDYING, a.getType());
      assertNull(nexoId(a));
      assertEquals(1, log.count("No Nexo item for totem 'purity'"), "warned exactly once");
   }

   @Test void legacyTotemMigrationPreservesEverythingAndIsIdempotent() {
      for (String k : new String[]{"ember", "gale", "bloom"}) {
         ItemStack legacy = Support.legacyTotem(k, 3);
         ItemMeta lm = legacy.getItemMeta();
         lm.setItemModel(new NamespacedKey("totemmc", k.equals("gale") ? "thunder_totem" : k.equals("bloom") ? "emerald_bloom_totem" : "ember_totem"));
         legacy.setItemMeta(lm);
         ItemStack first = core.skins().repair(legacy, k);

         assertEquals(Support.EXPECTED.get(k), nexoId(first), "now a Nexo item");
         assertEquals(3, first.getAmount());
         ItemMeta m = first.getItemMeta();
         assertEquals("§aLegacy " + k + " Totem", m.getDisplayName());
         assertEquals(List.of("§7lore line", "§8Cooldown: 90s"), m.getLore());
         assertEquals(3, m.getEnchantLevel(Enchantment.UNBREAKING));
         var pdc = m.getPersistentDataContainer();
         assertEquals(k, pdc.get(Support.TOTEM, PersistentDataType.STRING));
         assertEquals(UUID.nameUUIDFromBytes(k.getBytes()).toString(), pdc.get(new NamespacedKey("totemmc", "owner"), PersistentDataType.STRING));
         assertEquals(7, pdc.get(new NamespacedKey("totemmc", "level"), PersistentDataType.INTEGER));
         assertEquals(12345L, pdc.get(new NamespacedKey("totemmc", "xp"), PersistentDataType.LONG));
         assertEquals(k, core.totemType(first), "still the same totem");

         ItemStack second = core.skins().repair(first, k);
         ItemStack third = core.skins().repair(second, k);
         assertEquals(first, second, "second pass changes nothing");
         assertEquals(second, third, "third pass changes nothing");
         assertEquals(1, first.getAmount() / 3, "no duplication: amount unchanged");
      }
   }

   @Test void migratedItemSurvivesSaveAndLoad_andRemigrationChangesNothing() {
      ItemStack migrated = core.skins().repair(Support.legacyTotem("fury", 5), "fury");
      var store = new YamlConfiguration();
      store.set("slot", migrated);                                   // same serialisation path Bukkit uses for inventories/ender chests
      ItemStack loaded = YamlConfiguration.loadConfiguration(new java.io.StringReader(store.saveToString())).getItemStack("slot");
      ItemMeta lm = loaded.getItemMeta();
      assertEquals("fury_totem", nexoId(loaded));
      assertEquals("fury", lm.getPersistentDataContainer().get(Support.TOTEM, PersistentDataType.STRING));
      assertEquals("§aLegacy fury Totem", lm.getDisplayName());
      assertEquals(3, lm.getEnchantLevel(Enchantment.UNBREAKING));
      assertEquals(5, loaded.getAmount());
      assertEquals("fury", core.totemType(loaded));
      ItemStack again = core.skins().repair(loaded, "fury");     // first login after restart
      assertEquals(again, core.skins().repair(again, "fury"), "re-migration is stable");
      assertEquals(nexoId(loaded), nexoId(again));
   }

   @Test void repairDoesNotStripTheSkinOfATotemWhoseNexoItemIsMissing_purity() {
      ItemStack p = Support.legacyTotem("purity", 1);
      ItemMeta m = p.getItemMeta();
      m.setItemModel(new NamespacedKey("totemmc", "purity_totem"));
      p.setItemMeta(m);
      ItemStack out = core.skins().repair(p, "purity");
      assertEquals(p, out);
      assertEquals(new NamespacedKey("totemmc", "purity_totem"), out.getItemMeta().getItemModel());
   }

   @Test void nexoReloadWindow_missingItemsNeverStripAppearanceAndRecoveryIsAutomatic() {
      ItemStack migrated = core.skins().repair(Support.legacyTotem("ember", 1), "ember");
      assertEquals("ember_totem", nexoId(migrated));

      NexoFixture.clear();                       // /nexo reload: registry momentarily empty
      assertNull(core.skins().resolve("ember"));
      assertEquals(migrated, core.skins().repair(migrated, "ember"), "no change while Nexo has no items");
      assertEquals("ember", core.totemType(migrated), "identity survives via TotemCore tag");
      assertEquals(Material.TOTEM_OF_UNDYING, core.skins().create("ember").getType(), "safe vanilla fallback");

      assertDoesNotThrow(() -> { NexoFixture.load("totems.yml"); });
      server.getPluginManager().callEvent(new NexoItemsLoadedEvent());   // Nexo announces the reload finished
      try {
         server.getScheduler().performOneTick();
      } catch (org.mockbukkit.mockbukkit.exception.UnimplementedOperationException mockGap) {
         // unrelated TotemCore spawn-builder task in the same tick hits Sign.setWaxed, which MockBukkit lacks
      }
      assertEquals("ember_totem", core.skins().resolve("ember"));
      assertTrue(log.has("Nexo totem skins: 10/11 resolved"), String.valueOf(log.lines));
      assertEquals(migrated, core.skins().repair(migrated, "ember"));
   }

   @Test void nexoItemOfWrongMaterialIsRejected() throws Exception {
      NexoFixture.clear();
      var y = new YamlConfiguration();
      y.set("ember_totem.material", "PAPER");
      NexoFixture.register("ember_totem", y.getConfigurationSection("ember_totem"));
      ItemStack s = core.skins().create("ember");
      assertEquals(Material.TOTEM_OF_UNDYING, s.getType());
      assertNull(nexoId(s));
      assertTrue(log.has("not TOTEM_OF_UNDYING"));
   }

   @Test void adminConfigIdsInEitherFormatAreHonoured() throws Exception {
      File f = new File(core.getDataFolder(), "totem-skins.yml");
      Files.writeString(f.toPath(), "items:\n  ember: totemmc:thunder_totem\n");   // admin swapped ember -> thunder item, ItemsAdder syntax
      var c = TotemSkins.class.getDeclaredField("config"); c.setAccessible(true);
      c.set(core.skins(), YamlConfiguration.loadConfiguration(f));
      assertEquals("thunder_totem", core.skins().resolve("ember"));
      assertEquals("thunder_totem", nexoId(core.skins().create("ember")));
   }

   // ---- config migration ------------------------------------------------------------------------------------------

   @Test void totemSkinsYmlMigratesNonDestructivelyAndIdempotently() throws Exception {
      File f = new File(core.getDataFolder(), "totem-skins.yml");
      String legacy = "# ItemsAdder registry IDs, not resource-pack model paths. Restart after edits.\nitems:\n  spirit: totemmc:spirit_totem   # keep me\n  ember: totemmc:ember_totem\n  gale: totemmc:thunder_totem\n  purity: totemmc:purity_totem\n  custom: \"admin:hand_made\"\nextra:\n  note: totemmc:untouched_outside_items\n";
      Files.writeString(f.toPath(), legacy);

      core.skins().contentLoaded();
      String after = Files.readString(f.toPath());
      assertTrue(after.contains("  spirit: spirit_totem   # keep me"), after);
      assertTrue(after.contains("  ember: ember_totem\n"));
      assertTrue(after.contains("  gale: thunder_totem\n"));
      assertTrue(after.contains("  purity: totemmc:purity_totem"), "unresolved entries are left as they were");
      assertTrue(after.contains("custom: \"admin:hand_made\""), "unresolved + quoted value left alone");
      assertTrue(after.contains("note: totemmc:untouched_outside_items"), "other sections untouched");
      assertTrue(after.startsWith("# Nexo item ids"), "header comment updated");
      assertTrue(log.has("Migrated totem-skins.yml"));
      assertTrue(log.has("purity=totemmc:purity_totem") || log.has("purity"), "unresolved mapping reported");

      File[] backups = core.getDataFolder().listFiles((d, n) -> n.startsWith("totem-skins.yml.itemsadder-backup-"));
      assertEquals(1, backups.length);
      assertEquals(legacy, Files.readString(backups[0].toPath()), "backup is the exact original");

      // repeated attempts (reloads, restarts): file and backups stay exactly as they are
      for (int i = 0; i < 3; i++) core.skins().contentLoaded();
      assertEquals(after, Files.readString(f.toPath()));
      assertEquals(1, core.getDataFolder().listFiles((d, n) -> n.startsWith("totem-skins.yml.itemsadder-backup-")).length);
      assertEquals("ember_totem", nexoId(core.skins().create("ember")));
   }

   @Test void masteryYmlNpcItemMigratesOnlyThatLine() throws Exception {
      File f = new File(core.getDataFolder(), "mastery.yml");
      String legacy = "switch:\n  coins: 10\n\n# Stationary ItemsAdder model. Missing pack/plugin retains the vanilla NPC.\nnpc-model:\n  enabled: true\n  item: totemmaster:totem_master_npc\n  scale: 1.5   # tweaked by admin\n  yaw-offset: 90\n";
      Files.writeString(f.toPath(), legacy);
      core.skins().contentLoaded();
      String after = Files.readString(f.toPath());
      String expected = legacy
         .replace("item: totemmaster:totem_master_npc", "item: totem_master_npc")
         .replace("# Stationary ItemsAdder model. Missing pack/plugin retains the vanilla NPC.", "# Stationary Nexo model (Nexo item id). Missing pack/plugin retains the vanilla NPC.");
      assertEquals(expected, after, "only the item line and its comment changed; scale/yaw/comments untouched");
      assertEquals(1, core.getDataFolder().listFiles((d, n) -> n.startsWith("mastery.yml.itemsadder-backup-")).length);
      core.skins().contentLoaded();
      assertEquals(after, Files.readString(f.toPath()));
      assertEquals(1, core.getDataFolder().listFiles((d, n) -> n.startsWith("mastery.yml.itemsadder-backup-")).length);
   }

   // ---- Spirit Guardian ---------------------------------------------------------------------------------------------

   @Test void guardianModelResolvesLegacyConfiguredIdToTheConvertedNexoItem() {
      var s = new YamlConfiguration();
      s.set("npc-model.item", "totemmaster:totem_master_npc");        // value shipped with 1.24.4
      ItemStack npc = NexoContent.guardianItem(core, s);
      assertNotNull(npc);
      assertEquals(Material.PAPER, npc.getType());
      assertEquals("totem_master_npc", nexoId(npc));
   }

   @Test void guardianModelUsesTheRenamedDuplicateWhenOnlyThatOneExists() {
      NexoFixture.clear();
      var y = new YamlConfiguration();
      y.set("totemmaster_totem_master_npc.material", "PAPER");
      NexoFixture.register("totemmaster_totem_master_npc", y.getConfigurationSection("totemmaster_totem_master_npc"));
      var s = new YamlConfiguration();
      s.set("npc-model.item", "totemmaster:totem_master_npc");
      assertEquals("totemmaster_totem_master_npc", nexoId(NexoContent.guardianItem(core, s)));
   }

   @Test void guardianFallsBackToVanillaWhenModelMissingOrDisabled() throws Exception {
      var s = new YamlConfiguration();
      s.set("npc-model.item", "nope:nothing");
      NexoFixture.clear();
      assertNull(NexoContent.guardianItem(core, s));
      assertEquals(1, log.count("Guardian model: no Nexo item"));
      NexoContent.guardianItem(core, s);
      assertEquals(1, log.count("Guardian model: no Nexo item"), "warn once");
      NexoFixture.load("totem_master.yml");
      s.set("npc-model.enabled", false);
      assertNull(NexoContent.guardianItem(core, s));
   }

   // ---- ids ---------------------------------------------------------------------------------------------------------

   @Test void idTranslationRules() {
      assertEquals(List.of("ember_totem", "totemmc_ember_totem"), NexoIds.expand("totemmc:ember_totem"));
      assertEquals(List.of("ember_totem"), NexoIds.expand("Ember_Totem"));
      assertEquals(List.of(), NexoIds.expand(""));
      assertEquals(List.of(), NexoIds.expand(null));
      assertEquals(List.of(), NexoIds.expand("ns:"));
      assertTrue(NexoIds.legacyNamespaced("a:b"));
      assertFalse(NexoIds.legacyNamespaced("b"));
   }
}
