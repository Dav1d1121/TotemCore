package net.totemmc;

import static org.junit.jupiter.api.Assertions.*;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.RegisteredListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

/** SignedVelocity compatibility: TotemCore must no longer register any legacy AsyncPlayerChatEvent listener. */
class ChatListenersTest {
   ServerMock server;
   TotemCore core;

   @BeforeEach void up() { server = Support.server(); core = MockBukkit.load(TotemCore.class); }
   @AfterEach void down() { MockBukkit.unmock(); }

   private static boolean totemCode(RegisteredListener l) {
      String n = l.getListener().getClass().getName();
      return n.startsWith("net.totemmc.") || n.startsWith("com.totemmc.") || n.startsWith("com.velociiity.") || n.startsWith("com.totemsmp.");
   }

   @Test void noLegacyChatListenerRemains_andModernOnesAreRegistered() {
      var legacy = java.util.Arrays.stream(AsyncPlayerChatEvent.getHandlerList().getRegisteredListeners()).filter(ChatListenersTest::totemCode).map(l -> l.getListener().getClass().getName()).toList();
      assertEquals(java.util.List.of(), legacy, "TotemMC-owned legacy AsyncPlayerChatEvent listeners");
      var modern = java.util.Arrays.stream(AsyncChatEvent.getHandlerList().getRegisteredListeners()).filter(ChatListenersTest::totemCode).map(l -> l.getListener().getClass().getName()).sorted().toList();
      assertTrue(modern.containsAll(java.util.List.of("com.totemmc.clans.TotemClans", "net.totemmc.KitEditor", "net.totemmc.StaffEssentials")), "migrated handlers registered on the modern event: " + modern);
   }

   @Test void migratedHandlersKeepTheirAnnotationAndPriority() throws Exception {
      for (String cn : new String[]{"net.totemmc.KitEditor", "net.totemmc.owner.OwnerPanel", "net.totemmc.StaffEssentials", "com.totemmc.clans.TotemClans", "com.totemmc.skills.AdminEditor"}) {
         String mn = cn.endsWith("TotemClans") ? "chatInput" : cn.endsWith("AdminEditor") ? "onChat" : "chat";
         Method m = Class.forName(cn).getMethod(mn, AsyncChatEvent.class);
         EventHandler eh = m.getAnnotation(EventHandler.class);
         assertNotNull(eh, cn);
         assertNotNull(eh.priority(), cn);
         assertThrows(NoSuchMethodException.class, () -> Class.forName(cn).getMethod(mn, AsyncPlayerChatEvent.class));
      }
   }

   private AsyncChatEvent chat(Player p, String text) {
      return new AsyncChatEvent(true, p, Set.of(p), (source, name, msg, viewer) -> msg, Component.text(text), Component.text(text), null);
   }

   /** Chat is fired off the main thread, exactly as Paper does. */
   private void async(AsyncChatEvent e) throws Exception {
      Throwable[] failure = {null};
      Thread t = new Thread(() -> server.getPluginManager().callEvent(e));
      t.setUncaughtExceptionHandler((th, ex) -> failure[0] = ex);
      t.start();
      t.join();
      assertNull(failure[0], "chat handler must not throw: " + failure[0]);
   }

   @Test void staffEssentialsPendingPromptConsumesTheMessageOnlyForThatPlayer() throws Exception {
      Player editing = server.addPlayer("Editor");
      Player other = server.addPlayer("Chatter");
      var f = StaffEssentials.class.getDeclaredField("pending");
      f.setAccessible(true);
      var se = TotemCore.class.getDeclaredField("staffEssentials");
      se.setAccessible(true);
      StaffEssentials staff = (StaffEssentials)se.get(core);
      @SuppressWarnings("unchecked") var pending = (java.util.Map<UUID, String>)f.get(staff);
      pending.put(editing.getUniqueId(), "title");

      AsyncChatEvent normal = chat(other, "hello world");
      async(normal);
      assertFalse(normal.isCancelled(), "ordinary chat is untouched");

      AsyncChatEvent prompt = chat(editing, "cancel");
      async(prompt);
      assertTrue(prompt.isCancelled(), "pending editor input is swallowed, not broadcast");
   }
}
