import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;
import org.objectweb.asm.*;

/**
 * Builds the Nexo-migrated TotemCore jar from the original jar. Only the classes listed below change:
 *  - GuardianAppearance.item()        -> body replaced by NexoContent.guardianItem(core, settings)
 *  - MenuTheme.background(String)     -> body replaced by NexoContent.background(name)
 *  - PoweredTotems                    -> lore string "ItemsAdder supported" -> "Nexo supported"
 *  - KitEditor/OwnerPanel/StaffEssentials/TotemClans/AdminEditor chat handlers: AsyncPlayerChatEvent -> AsyncChatEvent (Paper's modern event)
 *  - TotemSkins + new Nexo* classes   -> taken from the compiled sources in src/
 *  - plugin.yml, mastery.yml, totem-skins.yml (bundled defaults) -> taken from patches/
 * Everything else is copied byte-for-byte.
 */
public class Patcher {
   static final String NC = "net/totemmc/NexoContent";
   static final String OLD_EVT = "org/bukkit/event/player/AsyncPlayerChatEvent";
   static final String NEW_EVT = "io/papermc/paper/event/player/AsyncChatEvent";

   public static void main(String[] a) throws Exception {
      Path in = Path.of(a[0]), classes = Path.of(a[1]), patches = Path.of(a[2]), out = Path.of(a[3]);
      Map<String, byte[]> replace = new LinkedHashMap<>();
      try (var s = Files.walk(classes)) {
         for (Path p : (Iterable<Path>)s.filter(Files::isRegularFile)::iterator) {
            replace.put(classes.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
         }
      }
      for (String f : List.of("plugin.yml", "mastery.yml", "totem-skins.yml")) {
         replace.put(f, Files.readAllBytes(patches.resolve(f)));
      }

      Set<String> written = new HashSet<>();
      try (ZipFile zf = new ZipFile(in.toFile()); var zo = new ZipOutputStream(Files.newOutputStream(out))) {
         for (var e : Collections.list(zf.entries())) {
            byte[] data = zf.getInputStream(e).readAllBytes();
            String n = e.getName();
            if (replace.containsKey(n)) {
               data = replace.get(n);
            } else {
               data = transform(n, data);
            }
            put(zo, n, data, e.isDirectory());
            written.add(n);
         }
         for (var e : replace.entrySet()) {
            if (!written.contains(e.getKey())) {
               put(zo, e.getKey(), e.getValue(), false);
            }
         }
      }
      System.out.println("wrote " + out);
   }

   static void put(ZipOutputStream zo, String n, byte[] d, boolean dir) throws IOException {
      ZipEntry z = new ZipEntry(n);
      z.setTime(0);
      zo.putNextEntry(z);
      if (!dir) {
         zo.write(d);
      }
      zo.closeEntry();
   }

   static byte[] transform(String name, byte[] data) {
      return switch (name) {
         case "net/totemmc/GuardianAppearance.class" -> replaceBody(data, "item", "()Lorg/bukkit/inventory/ItemStack;", mv -> {
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitFieldInsn(Opcodes.GETFIELD, "net/totemmc/GuardianAppearance", "core", "Lnet/totemmc/TotemCore;");
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitFieldInsn(Opcodes.GETFIELD, "net/totemmc/GuardianAppearance", "settings", "Lorg/bukkit/configuration/file/YamlConfiguration;");
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, NC, "guardianItem", "(Lnet/totemmc/TotemCore;Lorg/bukkit/configuration/file/YamlConfiguration;)Lorg/bukkit/inventory/ItemStack;", false);
            mv.visitInsn(Opcodes.ARETURN);
         }, 2, 1);
         case "net/totemmc/MenuTheme.class" -> replaceBody(data, "background", "(Ljava/lang/String;)Ljava/lang/String;", mv -> {
            mv.visitVarInsn(Opcodes.ALOAD, 0);
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, NC, "background", "(Ljava/lang/String;)Ljava/lang/String;", false);
            mv.visitInsn(Opcodes.ARETURN);
         }, 1, 1);
         case "net/totemmc/PoweredTotems.class" -> ldc(data, "&7Custom skins: &fItemsAdder supported", "&7Custom skins: &fNexo supported");
         case "net/totemmc/KitEditor.class", "net/totemmc/owner/OwnerPanel.class", "net/totemmc/StaffEssentials.class",
            "com/totemmc/clans/TotemClans.class", "com/totemmc/skills/AdminEditor.class" -> chat(data);
         default -> data;
      };
   }

   interface Body {
      void emit(MethodVisitor mv);
   }

   static byte[] replaceBody(byte[] data, String mName, String mDesc, Body body, int maxStack, int maxLocals) {
      ClassReader cr = new ClassReader(data);
      ClassWriter cw = new ClassWriter(cr, 0);
      boolean[] hit = {false};
      cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
         @Override
         public MethodVisitor visitMethod(int acc, String n, String d, String sig, String[] ex) {
            MethodVisitor mv = super.visitMethod(acc, n, d, sig, ex);
            if (!n.equals(mName) || !d.equals(mDesc)) {
               return mv;
            }
            hit[0] = true;
            mv.visitCode();
            body.emit(mv);
            mv.visitMaxs(maxStack, maxLocals);
            mv.visitEnd();
            return new MethodVisitor(Opcodes.ASM9) { };
         }
      }, 0);
      if (!hit[0]) {
         throw new IllegalStateException("method not found: " + mName + mDesc);
      }
      return cw.toByteArray();
   }

   static byte[] ldc(byte[] data, String from, String to) {
      ClassReader cr = new ClassReader(data);
      ClassWriter cw = new ClassWriter(cr, 0);
      int[] n = {0};
      cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
         @Override
         public MethodVisitor visitMethod(int acc, String nm, String d, String sig, String[] ex) {
            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, nm, d, sig, ex)) {
               @Override
               public void visitLdcInsn(Object v) {
                  if (from.equals(v)) {
                     n[0]++;
                     v = to;
                  }
                  super.visitLdcInsn(v);
               }
            };
         }
      }, 0);
      if (n[0] != 1) {
         throw new IllegalStateException("expected exactly 1 occurrence of constant, found " + n[0]);
      }
      return cw.toByteArray();
   }

   /**
    * Legacy AsyncPlayerChatEvent -> Paper's AsyncChatEvent. ClassRemapper rewrites every type reference consistently
    * (method descriptors, lambda handles, invokedynamic call sites, frames, locals); the only API difference used by
    * these classes, getMessage(), becomes message() serialised to plain text. Any other legacy-only call aborts the build.
    */
   static byte[] chat(byte[] data) {
      ClassReader cr = new ClassReader(data);
      ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS); // fresh constant pool: no stale legacy references
      int[] handlers = {0};
      ClassVisitor fix = new ClassVisitor(Opcodes.ASM9, cw) {
         @Override
         public MethodVisitor visitMethod(int acc, String n, String d, String sig, String[] ex) {
            if (d.equals("(L" + NEW_EVT + ";)V")) {
               handlers[0]++;
            }
            return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, n, d, sig, ex)) {
               @Override
               public void visitMethodInsn(int op, String owner, String nm, String desc, boolean itf) {
                  if (!owner.equals(NEW_EVT)) {
                     super.visitMethodInsn(op, owner, nm, desc, itf);
                  } else if (nm.equals("getMessage") && desc.equals("()Ljava/lang/String;")) {
                     super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, NEW_EVT, "message", "()Lnet/kyori/adventure/text/Component;", false);
                     super.visitMethodInsn(Opcodes.INVOKESTATIC, "net/kyori/adventure/text/serializer/plain/PlainTextComponentSerializer", "plainText", "()Lnet/kyori/adventure/text/serializer/plain/PlainTextComponentSerializer;", true);
                     super.visitInsn(Opcodes.SWAP);
                     super.visitMethodInsn(Opcodes.INVOKEINTERFACE, "net/kyori/adventure/text/serializer/plain/PlainTextComponentSerializer", "serialize", "(Lnet/kyori/adventure/text/Component;)Ljava/lang/String;", true);
                  } else if ((nm.equals("getPlayer") && desc.equals("()Lorg/bukkit/entity/Player;")) || (nm.equals("setCancelled") && desc.equals("(Z)V"))) {
                     super.visitMethodInsn(op, owner, nm, desc, itf);
                  } else {
                     throw new IllegalStateException("unhandled legacy chat event call: " + nm + desc);
                  }
               }
            };
         }
      };
      cr.accept(new org.objectweb.asm.commons.ClassRemapper(fix, new org.objectweb.asm.commons.Remapper() {
         @Override
         public String map(String internalName) {
            return OLD_EVT.equals(internalName) ? NEW_EVT : internalName;
         }
      }), 0);
      if (handlers[0] < 1) {
         throw new IllegalStateException("no legacy chat handler found");
      }
      byte[] out = cw.toByteArray();
      if (new String(out, java.nio.charset.StandardCharsets.ISO_8859_1).contains("AsyncPlayerChatEvent")) {
         { String t = new String(out, java.nio.charset.StandardCharsets.ISO_8859_1); int i = t.indexOf("AsyncPlayerChatEvent"); throw new IllegalStateException("legacy chat event still referenced: ..." + t.substring(Math.max(0, i - 60), Math.min(t.length(), i + 40)).replaceAll("[^\\x20-\\x7e]", ".")); }
      }
      return out;
   }
}
