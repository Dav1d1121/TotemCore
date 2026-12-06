package net.totemmc;

import com.nexomc.nexo.api.events.NexoItemsLoadedEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Fires on every Nexo item (re)load: startup and "/nexo reload". Only instantiated when Nexo is installed. */
final class NexoHook implements Listener {
   private final Runnable onLoaded;

   NexoHook(Runnable onLoaded) {
      this.onLoaded = onLoaded;
   }

   @EventHandler
   public void loaded(NexoItemsLoadedEvent event) {
      this.onLoaded.run();
   }
}
