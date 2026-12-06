package net.totemmc;

import static org.junit.jupiter.api.Assertions.*;

import com.nexomc.nexo.fonts.FontManager;
import com.nexomc.nexo.glyphs.Glyph;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

/** Spirit Guardian rendering (patched GuardianAppearance) and menu backgrounds (patched MenuTheme.background) with Nexo present. */
class GuardianAndMenuTest {
   static final Key DEFAULT = Key.key("minecraft:default");
   ServerMock server;
   TotemCore core;

   @BeforeAll static void shell() throws Exception {
      Support.server();
      try {
      NexoFixture.shell();
      var lf = org.bukkit.plugin.java.JavaPlugin.class.getDeclaredField("loader"); lf.setAccessible(true);
      lf.set(com.nexomc.nexo.NexoPlugin.instance(), new org.bukkit.plugin.java.JavaPluginLoader(org.bukkit.Bukkit.getServer()));
      // The production settings.yml says shift_font: nexo:shift. For this class, simulate the supported config instead.
      var f = com.nexomc.nexo.configs.Settings.class.getDeclaredField("dataFolder"); f.setAccessible(true);
      java.io.File settings = new java.io.File((java.io.File)f.get(null), "settings.yml");
      java.nio.file.Files.writeString(settings.toPath(), java.nio.file.Files.readString(settings.toPath()).replace("shift_font: nexo:shift", "shift_font: minecraft:default"));
      var fm = com.nexomc.nexo.NexoPlugin.class.getDeclaredField("fontManager$delegate");
      fm.setAccessible(true);
      FontManager mgr = new FontManager();
      mgr.registerGlyph(new Glyph("chest_54", DEFAULT, Key.key("totemgui:gui/chest_54"), 13, 256, ""));
      mgr.registerGlyph(new Glyph("totemgui_main_27", DEFAULT, Key.key("totemgui:gui/main_27"), 13, 256, ""));
      mgr.registerGlyph(new Glyph("wrongfont_9", Key.key("nexo:default"), Key.key("totemgui:gui/x"), 13, 256, ""));
      fm.set(com.nexomc.nexo.NexoPlugin.instance(), kotlin.LazyKt.lazyOf(mgr));
      } finally {
         MockBukkit.unmock();
      }
   }

   @BeforeEach void up() throws Exception {
      server = Support.server();
      NexoFixture.clear();
      NexoFixture.load("totem_master.yml");
      MockBukkit.createMockPlugin("Nexo");
      core = MockBukkit.load(TotemCore.class);
      NexoContent.menuOffset(-8);
   }

   @AfterEach void down() { MockBukkit.unmock(); }

   @Test void backgroundIsShiftPlusGlyph_inTheSameWayItemsAdderProducedIt() {
      String shift = com.nexomc.nexo.glyphs.Shift.INSTANCE.of(-8);
      assertEquals(shift + "", NexoContent.background("chest_54"));
      assertEquals(shift + "", NexoContent.background("main_27"), "totemgui_ prefix is also tried");
      NexoContent.menuOffset(0);
      assertEquals("", NexoContent.background("chest_54"), "offset baked into the texture: no shift needed");
   }

   @Test void missingGlyphOrUnusableFontGivesPlainMenu_notAnError() {
      assertNull(NexoContent.background("nothing_6"));
      assertNull(NexoContent.background("wrongfont_9"));
   }

   /** Invokes the ASM-patched GuardianAppearance.item() (the only guardian method that changed). */
   private static org.bukkit.inventory.ItemStack item(GuardianAppearance a) throws Exception {
      var m = GuardianAppearance.class.getDeclaredMethod("item");
      m.setAccessible(true);
      return (org.bukkit.inventory.ItemStack)m.invoke(a);
   }

   @Test void patchedGuardianItemMethodReturnsTheNexoModel_andNullForVanillaFallback() throws Exception {
      var settings = new YamlConfiguration();
      settings.set("npc-model.item", "totemmaster:totem_master_npc");
      GuardianAppearance a = new GuardianAppearance(core, settings);

      var npc = item(a);
      assertNotNull(npc);
      assertEquals(Material.PAPER, npc.getType());
      assertEquals("totem_master_npc", npc.getItemMeta().getPersistentDataContainer().get(Support.NEXO_ID, PersistentDataType.STRING));

      NexoFixture.clear();                                    // Nexo reload window / model removed
      assertNull(item(a), "null => refresh() removes the display and restores the vanilla armour-stand look");
      NexoFixture.load("totem_master.yml");                   // reload finished
      assertNotNull(item(a), "recovers by itself on the next periodic refresh");

      settings.set("npc-model.enabled", false);
      assertNull(item(a));
   }
}
