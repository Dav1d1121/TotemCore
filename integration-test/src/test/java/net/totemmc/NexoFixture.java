package net.totemmc;

import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.items.ItemBuilder;
import java.io.InputStream;
import java.util.Map;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.persistence.PersistentDataType;

/** Seeds Nexo's real {@link NexoItems} registry from the converted Nexo item files supplied by TotemMC. */
final class NexoFixture {
   private NexoFixture() {
   }

   /** Gives Nexo's static state a (never-enabled) plugin shell so item classes initialise; only getName() is needed. */
   static void shell() throws Exception {
      java.lang.reflect.Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
      uf.setAccessible(true);
      sun.misc.Unsafe u = (sun.misc.Unsafe)uf.get(null);
      com.nexomc.nexo.NexoPlugin shell = (com.nexomc.nexo.NexoPlugin)u.allocateInstance(com.nexomc.nexo.NexoPlugin.class);
      java.lang.reflect.Field d = org.bukkit.plugin.java.JavaPlugin.class.getDeclaredField("description");
      d.setAccessible(true);
      org.bukkit.plugin.PluginDescriptionFile pdf = new org.bukkit.plugin.PluginDescriptionFile("Nexo", "1.30", "com.nexomc.nexo.NexoPlugin");
      d.set(shell, pdf);
      java.lang.reflect.Field m = org.bukkit.plugin.java.JavaPlugin.class.getDeclaredField("pluginMeta");
      m.setAccessible(true);
      m.set(shell, pdf);
      java.lang.reflect.Field en = org.bukkit.plugin.java.JavaPlugin.class.getDeclaredField("isEnabled");
      en.setAccessible(true);
      en.set(shell, true);
      java.lang.reflect.Field n = com.nexomc.nexo.NexoPlugin.class.getDeclaredField("nexo");
      n.setAccessible(true);
      n.set(null, shell);
      // Nexo reads its real settings.yml (the one converted for TotemMC) from this folder.
      java.io.File dir = java.nio.file.Files.createTempDirectory("nexo-it").toFile();
      try (InputStream in = NexoFixture.class.getResourceAsStream("/nexo/settings.yml")) {
         java.nio.file.Files.write(new java.io.File(dir, "settings.yml").toPath(), in.readAllBytes());
      }
      java.lang.reflect.Field df = com.nexomc.nexo.configs.Settings.class.getDeclaredField("dataFolder");
      df.setAccessible(true);
      df.set(null, dir);
   }

   static void clear() {
      NexoItems.INSTANCE.getItemNames$com_nexomc_core().clear();
      NexoItems.INSTANCE.getEntries$com_nexomc_core().clear();
   }

   static void load(String resource) throws Exception {
      try (InputStream in = NexoFixture.class.getResourceAsStream("/nexo/" + resource)) {
         YamlConfiguration yml = new YamlConfiguration();
         yml.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
         for (String id : yml.getKeys(false)) {
            register(id, yml.getConfigurationSection(id));
         }
      }
   }

   static void register(String id, ConfigurationSection s) {
      Material mat = Material.valueOf(s.getString("material"));
      ItemBuilder b = new ItemBuilder(mat);
      String model = s.getString("Pack.model");
      if (model != null) {
         b.setItemModel(Key.key(model));
      }

      if (s.contains("Pack.custom_model_data")) {
         b.customModelData(s.getInt("Pack.custom_model_data"));
      }

      b.customTag(NexoItems.INSTANCE.getITEM_ID(), PersistentDataType.STRING, id);
      NexoItems.INSTANCE.getItemNames$com_nexomc_core().add(id);
      NexoItems.INSTANCE.getEntries$com_nexomc_core().put(id, b);
   }
}
