package net.totemmc;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

class DescriptorTest {
   static PluginDescriptionFile read(String jar) throws Exception {
      try (ZipFile z = new ZipFile(jar); InputStream in = z.getInputStream(z.getEntry("plugin.yml"))) {
         return new PluginDescriptionFile(in);
      }
   }

   @Test void permissionDeclarationIsValidAndNexoIsTheSoftDependency() throws Exception {
      org.mockbukkit.mockbukkit.MockBukkit.mock(new TestServer());
      try {
         PluginDescriptionFile d = read(System.getProperty("totemcore.jar"));
         Set<String> names = d.getPermissions().stream().map(Permission::getName).collect(Collectors.toSet());
         Permission p = d.getPermissions().stream().filter(x -> x.getName().equals("totemmc.adminpanel.commands")).findFirst().orElseThrow();
         assertEquals(PermissionDefault.OP, p.getDefault());
         assertEquals("Admin panel commands access", p.getDescription());
         assertTrue(d.getSoftDepend().contains("Nexo"));
         assertFalse(d.getSoftDepend().contains("ItemsAdder"));
         assertFalse(d.getDepend().contains("ItemsAdder"));
         assertEquals("1.24.5-unified", d.getVersion());
         assertEquals("1.21.11", d.getAPIVersion());

         String orig = System.getProperty("original.jar");
         Assumptions.assumeTrue(orig != null && new java.io.File(orig).isFile());
         PluginDescriptionFile o = read(orig);
         Set<String> oldNames = o.getPermissions().stream().map(Permission::getName).collect(Collectors.toSet());
         // The only node that disappears is the bogus "totemui" permission created by the corrupted block; nothing is renamed.
         assertEquals(Set.of("totemui"), oldNames.stream().filter(n -> !names.contains(n)).collect(Collectors.toSet()));
         // ...and the node that could not load before (null data) is now registered.
         assertEquals(Set.of("totemmc.adminpanel.commands"), names.stream().filter(n -> !oldNames.contains(n)).collect(Collectors.toSet()));
         // every other permission keeps its default exactly
         for (Permission np : d.getPermissions()) {
            if (np.getName().equals("totemmc.adminpanel.commands")) continue;
            Permission op = o.getPermissions().stream().filter(x -> x.getName().equals(np.getName())).findFirst().orElseThrow();
            assertEquals(op.getDefault(), np.getDefault(), np.getName());
            assertEquals(op.getChildren(), np.getChildren(), np.getName());
         }
         assertEquals(o.getCommands().keySet(), d.getCommands().keySet(), "commands unchanged");
      } finally {
         org.mockbukkit.mockbukkit.MockBukkit.unmock();
      }
   }
}
