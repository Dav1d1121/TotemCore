package net.totemmc;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Line-based, comment-preserving rewrite of single scalar values inside one top-level YAML section. It never
 * re-serialises the file (so comments and unrelated settings are untouched), writes a timestamped backup before the
 * first change, and is idempotent: a second run finds nothing to change and does not touch the file.
 */
final class ConfigMigrator {
   private static final Pattern TOP = Pattern.compile("^([A-Za-z0-9_.-]+):\\s*(#.*)?$");
   private static final Pattern ENTRY = Pattern.compile("^(\\s+)([A-Za-z0-9_.-]+):(\\s*)([\"']?)([^\\s\"'#]+)\\4(\\s*#.*)?$");

   record Result(List<String> changed, List<String> unresolved, File backup) {
      boolean modified() {
         return !changed.isEmpty();
      }
   }

   private ConfigMigrator() {
   }

   /**
    * @param keys   keys to consider inside the section, or null for all
    * @param mapper returns the replacement for a legacy value, or null if it cannot be resolved (left untouched)
    * @param legacy decides whether a value is a legacy one needing migration
    */
   static Result migrate(File file, String section, Set<String> keys, UnaryOperator<String> mapper, java.util.function.Predicate<String> legacy, UnaryOperator<String> commentFix) throws IOException {
      List<String> changed = new ArrayList<>();
      List<String> unresolved = new ArrayList<>();
      if (!file.isFile()) {
         return new Result(changed, unresolved, null);
      }
      String text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
      String eol = text.contains("\r\n") ? "\r\n" : "\n";
      String[] lines = text.split("\r?\n", -1);
      boolean in = false;
      for (int i = 0; i < lines.length; i++) {
         String line = lines[i];
         Matcher top = TOP.matcher(line);
         if (top.matches()) {
            in = top.group(1).equals(section);
            continue;
         }
         if (!line.isEmpty() && !Character.isWhitespace(line.charAt(0)) && !line.startsWith("#")) {
            in = false;
            continue;
         }
         if (!in) {
            continue;
         }
         Matcher m = ENTRY.matcher(line);
         if (!m.matches() || (keys != null && !keys.contains(m.group(2))) || !legacy.test(m.group(5))) {
            continue;
         }
         String replacement = mapper.apply(m.group(5));
         if (replacement == null) {
            unresolved.add(section + "." + m.group(2) + "=" + m.group(5));
            continue;
         }
         lines[i] = m.group(1) + m.group(2) + ":" + m.group(3) + m.group(4) + replacement + m.group(4) + (m.group(6) == null ? "" : m.group(6));
         changed.add(section + "." + m.group(2) + ": " + m.group(5) + " -> " + replacement);
      }
      if (changed.isEmpty()) {
         return new Result(changed, unresolved, null);
      }
      if (commentFix != null) {
         for (int i = 0; i < lines.length; i++) {
            lines[i] = commentFix.apply(lines[i]);
         }
      }
      File backup = new File(file.getParentFile(), file.getName() + ".itemsadder-backup-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
      Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
      File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
      Files.writeString(tmp.toPath(), String.join(eol, lines), StandardCharsets.UTF_8);
      Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
      return new Result(changed, unresolved, backup);
   }
}
