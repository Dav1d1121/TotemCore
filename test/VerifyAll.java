import java.io.File;
import java.net.*;
import java.util.*;
import java.util.zip.*;

/** Links (bytecode-verifies) and initialises every net/totemmc class of a jar. Prints "OK n" or the failing classes. */
public class VerifyAll {
   public static void main(String[] a) throws Exception {
      List<URL> urls = new ArrayList<>();
      for (String p : a[1].split(File.pathSeparator)) {
         if (!p.isBlank()) urls.add(new File(p).toURI().toURL());
      }
      URLClassLoader l = new URLClassLoader(urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader());
      List<String> names = new ArrayList<>();
      try (ZipFile z = new ZipFile(a[0])) {
         for (var e : Collections.list(z.entries())) {
            String n = e.getName();
            if ((n.startsWith("net/totemmc/") || n.startsWith("com/totemmc/") || n.startsWith("com/totemsmp/") || n.startsWith("com/velociiity/")) && n.endsWith(".class")) names.add(n.replace('/', '.').substring(0, n.length() - 6));
         }
      }
      Collections.sort(names);
      int ok = 0; List<String> bad = new ArrayList<>();
      for (String n : names) {
         try { Class.forName(n, true, l); ok++; }
         catch (ExceptionInInitializerError e) { ok++; }   // linked fine; static init needs a server
         catch (Throwable t) { bad.add(n + " :: " + t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()).split("\n")[0]); }
      }
      System.out.println("OK " + ok + "/" + names.size());
      bad.forEach(b -> System.out.println("FAIL " + b));
   }
}
