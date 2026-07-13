package fun.zyremc.shop;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class ShopCommand implements CommandExecutor, TabCompleter {
    private final ZyreShopPlugin plugin;
    private final ShopManager manager;

    ShopCommand(ZyreShopPlugin plugin, ShopManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        if (name.equals("zyreshop")) {
            if (!sender.hasPermission("zyreshop.admin")) { sender.sendMessage(Chat.color("&cNo permission.")); return true; }
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                plugin.reloadPlugin();
                sender.sendMessage(Chat.color(plugin.getConfig().getString("messages.prefix", "") + plugin.getConfig().getString("messages.reloaded", "&aReloaded.")));
            } else sender.sendMessage(Chat.color("&bZyreShop &7v" + plugin.getDescription().getVersion() + " &8| &f/zyreshop reload"));
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage(Chat.color(plugin.getConfig().getString("messages.players-only", "&cPlayers only.")));
            return true;
        }
        Player player = (Player) sender;
        if (!manager.economyAvailable()) { manager.message(player, "economy-missing"); return true; }

        if (name.equals("sellall")) {
            if (!player.hasPermission("zyreshop.sellall")) { manager.message(player, "no-permission"); return true; }
            manager.sellAll(player, args.length > 0 ? args[0] : null);
            return true;
        }

        if (!player.hasPermission("zyreshop.use")) { manager.message(player, "no-permission"); return true; }
        if (args.length == 0) manager.openCategories(player);
        else if (!manager.openCategory(player, args[0], 0)) manager.message(player, "category-missing");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("zyreshop") && args.length == 1) return Collections.singletonList("reload");
        if (command.getName().equalsIgnoreCase("shop") && args.length == 1) return new ArrayList<String>(manager.getCategoryIds());
        return Collections.emptyList();
    }
}
