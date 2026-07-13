package fun.zyremc.shop;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class ZyreShopPlugin extends JavaPlugin {
    private EconomyBridge economy;
    private ShopManager shopManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResourceIfMissing("shops.yml");
        saveResourceIfMissing("gui.yml");

        economy = new EconomyBridge(this);
        if (!economy.hook() && getConfig().getBoolean("settings.require-vault", true)) {
            getLogger().severe("Vault or a Vault-compatible economy provider was not found. Disabling ZyreShop.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        shopManager = new ShopManager(this, economy);
        shopManager.reload();

        ShopCommand shop = new ShopCommand(this, shopManager);
        register("shop", shop);
        register("sellall", shop);
        register("zyreshop", shop);

        Bukkit.getPluginManager().registerEvents(new ShopListener(this, shopManager), this);
        getLogger().info("ZyreShop enabled on " + Bukkit.getVersion() + ". Loaded " + shopManager.getItemCount() + " shop items.");
    }

    private void register(String name, ShopCommand executor) {
        PluginCommand command = getCommand(name);
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    public void reloadPlugin() {
        reloadConfig();
        economy.hook();
        shopManager.reload();
    }

    private void saveResourceIfMissing(String name) {
        File target = new File(getDataFolder(), name);
        if (!target.exists()) saveResource(name, false);
    }
}
