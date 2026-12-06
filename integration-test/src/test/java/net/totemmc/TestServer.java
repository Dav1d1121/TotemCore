package net.totemmc;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.material.MaterialData;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.util.UnsafeValuesMock;

/** MockBukkit does not implement legacy-material conversion (Material.isBlock on LEGACY_*). Map legacy to AIR for tests. */
public class TestServer extends ServerMock {
   private final UnsafeValuesMock unsafe = new UnsafeValuesMock() {
      @Override public Material fromLegacy(Material m) { return Material.AIR; }
      @Override public Material fromLegacy(MaterialData d) { return Material.AIR; }
      @Override public Material fromLegacy(MaterialData d, boolean b) { return Material.AIR; }
      @Override public BlockData fromLegacy(Material m, byte b) { return Material.AIR.createBlockData(); }
   };

   @Override
   public UnsafeValuesMock getUnsafe() {
      return unsafe;
   }
}
