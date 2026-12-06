import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

/** TEST ONLY: copies a jar with the 'final' flag removed from net/totemmc/TotemCore so MockBukkit can proxy it. */
public class UnfinalTotemCore {
   public static void main(String[] a) throws Exception {
      try (ZipFile zf = new ZipFile(a[0]); var zo = new ZipOutputStream(Files.newOutputStream(Path.of(a[1])))) {
         for (var e : Collections.list(zf.entries())) {
            byte[] d = zf.getInputStream(e).readAllBytes();
            if (e.getName().equals("net/totemmc/TotemCore.class")) {
               ClassReader cr = new ClassReader(d);
               ClassWriter cw = new ClassWriter(cr, 0);
               cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                  @Override public void visit(int v, int acc, String n, String s, String sup, String[] i) { super.visit(v, acc & ~Opcodes.ACC_FINAL, n, s, sup, i); }
               }, 0);
               d = cw.toByteArray();
            }
            zo.putNextEntry(new ZipEntry(e.getName())); zo.write(d); zo.closeEntry();
         }
      }
   }
}
