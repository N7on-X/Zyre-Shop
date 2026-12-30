package io.github.n7onx.astershop.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Carries a server over from the plugin's old name. */
public final class Migration {
    private Migration() {}

    /**
     * Copies the old plugin's folder the first time this plugin starts. The old folder is left alone.
     *
     * @return false if the plugin must not start, because it would work on the same data as the old one
     *     or start without the old data
     */
    public static boolean from(JavaPlugin plugin, String oldName) {
        if (Bukkit.getPluginManager().getPlugin(oldName) != null) {
            plugin.getLogger().severe(plugin.getName() + " replaces " + oldName + ". Delete the old "
                    + oldName + " jar and restart.");
            return false;
        }
        Path target = plugin.getDataFolder().toPath();
        Path source = target.resolveSibling(oldName);
        if (Files.exists(target) || !Files.isDirectory(source)) return true;
        Path temp = target.resolveSibling(plugin.getName() + ".migrating");
        try (Stream<Path> files = Files.walk(source)) {
            for (Path file : files.toList()) {
                Path to = temp.resolve(source.relativize(file).toString());
                if (Files.isDirectory(file)) Files.createDirectories(to);
                else Files.copy(file, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(temp, target);
            plugin.getLogger().info("Copied settings and data from plugins/" + oldName + ".");
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not copy plugins/" + oldName + ": " + e);
            return false;
        }
    }
}
