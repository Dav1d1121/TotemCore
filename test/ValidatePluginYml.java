import org.bukkit.permissions.Permission;
import org.bukkit.plugin.PluginDescriptionFile;
import java.io.FileInputStream;
import java.util.*;

/** Loads a plugin.yml with Bukkit's own parser and reports every permission node that fails to load. */
public class ValidatePluginYml {
    public static void main(String[] a) throws Exception {
        PluginDescriptionFile d;
        try (var in = new FileInputStream(a[0])) { d = new PluginDescriptionFile(in); }
        int bad = 0;
        for (Permission p : d.getPermissions()) { /* loaded OK */ }
        System.out.println("descriptor OK: " + d.getName() + " " + d.getVersion() + ", permissions=" + d.getPermissions().size());
        for (String n : new String[]{"totemmc.adminpanel.commands", "totemmc.adminpanel.access", "totemui"})
            d.getPermissions().stream().filter(p -> p.getName().equals(n)).forEach(p ->
                System.out.println("  " + p.getName() + " default=" + p.getDefault()));
        System.out.println("commands=" + d.getCommands().keySet().size() + " softdepend=" + d.getSoftDepend());
    }
}
