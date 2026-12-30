package io.github.n7onx.astershop;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class ShopListener implements Listener {
    private final AsterShop plugin;
    private final ShopManager manager;

    ShopListener(AsterShop plugin, ShopManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        MenuSession session = manager.getSession(player);
        if (session == null || !event.getView().getTopInventory().equals(session.inventory)) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= session.inventory.getSize()) return;
        manager.handleClick(player, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        MenuSession session = manager.getSession(player);
        if (session != null && event.getView().getTopInventory().equals(session.inventory)) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (event.getInventory().getHolder(false) instanceof SellMenu) {
            manager.sellContents(player, event.getInventory());
            return;
        }
        MenuSession closing = manager.getSession(player);
        if (closing == null || closing.inventory != event.getInventory()) return;
        // Going to another menu also fires a close event. Checking a tick later keeps the new menu's session.
        Bukkit.getScheduler().runTask(plugin, () -> {
            MenuSession current = manager.getSession(player);
            if (current != null && current.inventory == closing.inventory) manager.removeSession(player);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        manager.forget(event.getPlayer());
    }
}
