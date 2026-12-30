package io.github.n7onx.astershop;

import io.github.n7onx.astershop.util.Migration;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.Objects;

public final class AsterShop extends JavaPlugin {
    private ShopManager manager;

    @Override
    public void onEnable() {
        if (!Migration.from(this, "ZyreShop")) {
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        saveDefaultConfig();
        for (String name : List.of("shops.yml", "gui.yml")) {
            if (!new File(getDataFolder(), name).exists()) saveResource(name, false);
        }
        EconomyBridge economy = new EconomyBridge();
        manager = new ShopManager(this, economy);
        manager.reload();
        ShopCommand executor = new ShopCommand(this, manager);
        for (String name : List.of("shop", "sellall", "sellhand", "sellgui", "worth", "astershop")) {
            PluginCommand command = Objects.requireNonNull(getCommand(name));
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        Bukkit.getPluginManager().registerEvents(new ShopListener(this, manager), this);
        getLogger().info("Loaded " + manager.getItemCount() + " items.");
        Bukkit.getScheduler().runTask(this, () -> {
            if (!economy.available()) getLogger().severe("No economy found. Install an economy plugin such as AsterEconomy.");
        });
    }

    @Override
    public void onDisable() {
        if (manager != null) manager.closeMenus();
    }

    void reloadPlugin() {
        manager.closeMenus();
        reloadConfig();
        manager.reload();
    }
}
